package main

import (
	"context"
	"crypto/rand"
	"encoding/json"
	"errors"
	"fmt"
	"html"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"sync"
	"time"
)

const (
	localPortalPort      = 8088
	portalNATChain       = "PR_PORTAL_NAT"
	portalFwdChain       = "PR_PORTAL_FWD"
	portalStateFile      = "portal_state.json"
	maxPortalVouchers    = 64
	maxPortalBypassMACs  = 64
	maxPortalFailsPerMin = 10
)

var (
	voucherCodePattern = regexp.MustCompile(`^[A-Z0-9-]{4,24}$`)
	voucherAlphabet    = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
)

// PortalVoucher is a time-limited or multi-use access code for guest Wi-Fi.
type PortalVoucher struct {
	Code            string `json:"code"`
	Label           string `json:"label,omitempty"`
	DurationMinutes int    `json:"durationMinutes"`
	MaxUses         int    `json:"maxUses"`
	Enabled         bool   `json:"enabled"`
}

// PortalConfig defines the captive portal configuration in `/data/adb/pocket-router/network.json`.
type PortalConfig struct {
	Enabled        bool            `json:"enabled"`
	Mode           string          `json:"mode,omitempty"` // "clickthrough" | "voucher" | "both"
	Title          string          `json:"title,omitempty"`
	Message        string          `json:"message,omitempty"`
	SessionMinutes int             `json:"sessionMinutes"`
	BypassMACs     []string        `json:"bypassMacs,omitempty"`
	Vouchers       []PortalVoucher `json:"vouchers,omitempty"`
}

// PortalSession represents an authorized guest client session.
type PortalSession struct {
	MAC            string `json:"mac"`
	IP             string `json:"ip,omitempty"`
	VoucherCode    string `json:"voucherCode,omitempty"`
	GrantedAtEpoch int64  `json:"grantedAtEpoch"`
	ExpiresAtEpoch int64  `json:"expiresAtEpoch"`
}

type portalPersistedState struct {
	Sessions    []PortalSession `json:"sessions"`
	VoucherUses map[string]int  `json:"voucherUses"`
}

type portalFailBucket struct {
	count int
	reset time.Time
}

const (
	defaultPortalTitleEN   = "Guest Wi-Fi Access"
	defaultPortalTitleTR   = "Misafir Wi-Fi Erişimi"
	defaultPortalTitleZH   = "访客 Wi-Fi 接入"
	defaultPortalMessageEN = "Accept the terms or enter your access code to continue."
	defaultPortalMessageTR = "Devam etmek için koşulları onaylayın veya erişim kodunuzu girin."
	defaultPortalMessageZH = "请接受条款或输入访问码以继续。"
)

func defaultPortalConfig() PortalConfig {
	return PortalConfig{
		Mode:           "clickthrough",
		Title:          defaultPortalTitleEN,
		Message:        defaultPortalMessageEN,
		SessionMinutes: 60,
	}
}

func normalizePortalConfig(cfg PortalConfig) (PortalConfig, error) {
	mode := strings.ToLower(strings.TrimSpace(cfg.Mode))
	if mode == "" {
		mode = "clickthrough"
	}
	if mode != "clickthrough" && mode != "voucher" && mode != "both" {
		return PortalConfig{}, fmt.Errorf("invalid portal mode %q", cfg.Mode)
	}
	title := strings.TrimSpace(cfg.Title)
	if title == "" {
		title = defaultPortalTitleEN
	}
	if len(title) > 80 {
		title = title[:80]
	}
	msg := strings.TrimSpace(cfg.Message)
	if msg == "" {
		msg = defaultPortalMessageEN
	}
	if len(msg) > 240 {
		msg = msg[:240]
	}
	sessMin := cfg.SessionMinutes
	if sessMin <= 0 {
		sessMin = 60
	}
	if sessMin < 5 {
		sessMin = 5
	}
	if sessMin > 43200 {
		sessMin = 43200
	}

	seenMAC := map[string]struct{}{}
	var bypass []string
	for _, raw := range cfg.BypassMACs {
		mac := strings.ToLower(strings.TrimSpace(raw))
		if !macPattern.MatchString(mac) {
			return PortalConfig{}, fmt.Errorf("invalid portal bypass MAC %q", raw)
		}
		if _, dup := seenMAC[mac]; dup {
			continue
		}
		seenMAC[mac] = struct{}{}
		bypass = append(bypass, mac)
		if len(bypass) >= maxPortalBypassMACs {
			break
		}
	}
	sort.Strings(bypass)

	seenCode := map[string]struct{}{}
	var vouchers []PortalVoucher
	for _, v := range cfg.Vouchers {
		code := strings.ToUpper(strings.TrimSpace(v.Code))
		if !voucherCodePattern.MatchString(code) {
			return PortalConfig{}, fmt.Errorf("invalid voucher code %q", v.Code)
		}
		if _, dup := seenCode[code]; dup {
			continue
		}
		seenCode[code] = struct{}{}
		dur := v.DurationMinutes
		if dur <= 0 {
			dur = sessMin
		}
		if dur < 1 {
			dur = 1
		}
		if dur > 43200 {
			dur = 43200
		}
		maxUses := v.MaxUses
		if maxUses <= 0 {
			maxUses = 1
		}
		if maxUses > 100 {
			maxUses = 100
		}
		label := strings.TrimSpace(v.Label)
		if len(label) > 40 {
			label = label[:40]
		}
		vouchers = append(vouchers, PortalVoucher{
			Code:            code,
			Label:           label,
			DurationMinutes: dur,
			MaxUses:         maxUses,
			Enabled:         v.Enabled,
		})
		if len(vouchers) >= maxPortalVouchers {
			break
		}
	}
	return PortalConfig{
		Enabled:        cfg.Enabled,
		Mode:           mode,
		Title:          title,
		Message:        msg,
		SessionMinutes: sessMin,
		BypassMACs:     bypass,
		Vouchers:       vouchers,
	}, nil
}

func generateVoucherCode() string {
	buf := make([]byte, 8)
	if _, err := rand.Read(buf); err != nil {
		return "PR23-4567"
	}
	var b strings.Builder
	for i, c := range buf {
		if i == 4 {
			b.WriteByte('-')
		}
		b.WriteByte(voucherAlphabet[int(c)%len(voucherAlphabet)])
	}
	return b.String()
}

func buildPortalNATRules(hotspotIP string, extraBypassIPs, authorizedMACs []string) [][]string {
	var rules [][]string
	for _, mac := range authorizedMACs {
		rules = append(rules, []string{"-m", "mac", "--mac-source", mac, "-j", "RETURN"})
	}
	seenIP := map[string]bool{}
	for _, rawIP := range append([]string{hotspotIP}, extraBypassIPs...) {
		ip := strings.TrimSpace(rawIP)
		if ip == "" || seenIP[ip] {
			continue
		}
		seenIP[ip] = true
		rules = append(rules, []string{"-d", ip, "-j", "RETURN"})
	}
	targetIP := strings.TrimSpace(hotspotIP)
	if targetIP != "" {
		rules = append(rules, []string{"-p", "tcp", "--dport", "80", "-j", "DNAT", "--to-destination", net.JoinHostPort(targetIP, strconv.Itoa(localPortalPort))})
	} else {
		rules = append(rules, []string{"-p", "tcp", "--dport", "80", "-j", "REDIRECT", "--to-ports", strconv.Itoa(localPortalPort)})
	}
	return rules
}

func buildPortalFwdRules(authorizedMACs []string, useReject bool) (v4Rules, v6Rules [][]string) {
	for _, mac := range authorizedMACs {
		v4Rules = append(v4Rules, []string{"-m", "mac", "--mac-source", mac, "-j", "RETURN"})
		v6Rules = append(v6Rules, []string{"-m", "mac", "--mac-source", mac, "-j", "RETURN"})
	}
	v4Rules = append(v4Rules,
		[]string{"-p", "udp", "--dport", "67:68", "-j", "RETURN"},
		[]string{"-p", "udp", "--dport", "53", "-j", "RETURN"},
		[]string{"-p", "tcp", "--dport", "53", "-j", "RETURN"},
	)
	v6Rules = append(v6Rules,
		[]string{"-p", "icmpv6", "-j", "RETURN"},
		[]string{"-p", "udp", "--dport", "546:547", "-j", "RETURN"},
		[]string{"-p", "udp", "--dport", "53", "-j", "RETURN"},
		[]string{"-p", "tcp", "--dport", "53", "-j", "RETURN"},
	)
	if useReject {
		v4Rules = append(v4Rules, []string{"-p", "tcp", "--dport", "443", "-j", "REJECT", "--reject-with", "tcp-reset"})
		v6Rules = append(v6Rules, []string{"-p", "tcp", "--dport", "443", "-j", "REJECT", "--reject-with", "tcp-reset"})
	}
	v4Rules = append(v4Rules, []string{"-j", "DROP"})
	v6Rules = append(v6Rules, []string{"-j", "DROP"})
	return v4Rules, v6Rules
}

// PortalServer is a lightweight captive portal HTTP server bound to the hotspot LAN IP on port 8088.
type PortalServer struct {
	mu          sync.Mutex
	base        string
	cfg         PortalConfig
	hotspotIP   string
	boundAddr   string
	ipToMAC     map[string]string
	sessions    map[string]PortalSession
	voucherUses map[string]int
	fails       map[string]portalFailBucket
	server      *http.Server
	listener    net.Listener
	nowFn       func() time.Time
	arpLookupFn func(ip string) string
}

func newPortalServer(base string) *PortalServer {
	ps := &PortalServer{
		base:        base,
		cfg:         defaultPortalConfig(),
		ipToMAC:     map[string]string{},
		sessions:    map[string]PortalSession{},
		voucherUses: map[string]int{},
		fails:       map[string]portalFailBucket{},
		nowFn:       time.Now,
		arpLookupFn: lookupMACFromProcARP,
	}
	ps.loadStateLocked()
	return ps
}

func (ps *PortalServer) statePath() string {
	return filepath.Join(ps.base, portalStateFile)
}

func (ps *PortalServer) loadStateLocked() {
	raw, err := os.ReadFile(ps.statePath())
	if err != nil {
		return
	}
	var st portalPersistedState
	if json.Unmarshal(raw, &st) != nil {
		return
	}
	now := ps.nowFn().Unix()
	for _, s := range st.Sessions {
		mac := strings.ToLower(strings.TrimSpace(s.MAC))
		if macPattern.MatchString(mac) && s.ExpiresAtEpoch > now {
			s.MAC = mac
			ps.sessions[mac] = s
		}
	}
	for code, cnt := range st.VoucherUses {
		if cnt > 0 {
			ps.voucherUses[strings.ToUpper(strings.TrimSpace(code))] = cnt
		}
	}
}

func (ps *PortalServer) saveStateLocked() {
	if ps.base == "" {
		return
	}
	var list []PortalSession
	for _, s := range ps.sessions {
		list = append(list, s)
	}
	sort.Slice(list, func(i, j int) bool { return list[i].MAC < list[j].MAC })
	st := portalPersistedState{
		Sessions:    list,
		VoucherUses: ps.voucherUses,
	}
	data, err := json.Marshal(st)
	if err != nil {
		return
	}
	_ = atomicWrite(ps.statePath(), string(data)+"\n", 0600)
}

func (ps *PortalServer) pruneExpiredLocked(nowEpoch int64) bool {
	changed := false
	for mac, s := range ps.sessions {
		if s.ExpiresAtEpoch <= nowEpoch {
			delete(ps.sessions, mac)
			changed = true
		}
	}
	return changed
}

func (ps *PortalServer) Sync(cfg PortalConfig, hotspotIP string, ipToMAC map[string]string) (bool, error) {
	ps.mu.Lock()
	defer ps.mu.Unlock()
	ps.cfg = cfg
	ps.hotspotIP = hotspotIP
	copied := make(map[string]string, len(ipToMAC))
	for ip, mac := range ipToMAC {
		copied[ip] = strings.ToLower(mac)
	}
	ps.ipToMAC = copied
	if ps.pruneExpiredLocked(ps.nowFn().Unix()) {
		ps.saveStateLocked()
	}
	ip := strings.TrimSpace(hotspotIP)
	if !cfg.Enabled || ip == "" {
		ps.stopLocked()
		return false, nil
	}
	wantAddr := net.JoinHostPort(ip, strconv.Itoa(localPortalPort))
	if ps.server != nil && ps.boundAddr == wantAddr {
		return true, nil
	}
	ln, err := net.Listen("tcp", wantAddr)
	if err != nil {
		// Keep the previous active listener alive if the replacement bind fails.
		return ps.server != nil, err
	}
	if ps.server != nil {
		ps.stopLocked()
	}
	srv := &http.Server{
		Handler:           ps.Handler(),
		ReadHeaderTimeout: 3 * time.Second,
		WriteTimeout:      5 * time.Second,
		IdleTimeout:       15 * time.Second,
	}
	ps.listener = ln
	ps.server = srv
	ps.boundAddr = wantAddr
	go func() {
		if serveErr := srv.Serve(ln); serveErr != nil && !errors.Is(serveErr, http.ErrServerClosed) && !errors.Is(serveErr, net.ErrClosed) {
			logf("portal server stopped: %v", serveErr)
		}
	}()
	return true, nil
}

func (ps *PortalServer) stopLocked() {
	if ps.server != nil {
		ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
		_ = ps.server.Shutdown(ctx)
		cancel()
		ps.server = nil
	}
	if ps.listener != nil {
		_ = ps.listener.Close()
		ps.listener = nil
	}
	ps.boundAddr = ""
}

func (ps *PortalServer) Stop() {
	ps.mu.Lock()
	defer ps.mu.Unlock()
	ps.stopLocked()
}

func (ps *PortalServer) AuthorizedMACs(nowEpoch int64) []string {
	ps.mu.Lock()
	defer ps.mu.Unlock()
	if ps.pruneExpiredLocked(nowEpoch) {
		ps.saveStateLocked()
	}
	seen := map[string]struct{}{}
	var out []string
	for _, m := range ps.cfg.BypassMACs {
		lm := strings.ToLower(m)
		if _, dup := seen[lm]; !dup {
			seen[lm] = struct{}{}
			out = append(out, lm)
		}
	}
	for mac, s := range ps.sessions {
		if s.ExpiresAtEpoch > nowEpoch {
			if _, dup := seen[mac]; !dup {
				seen[mac] = struct{}{}
				out = append(out, mac)
			}
		}
	}
	sort.Strings(out)
	return out
}

func (ps *PortalServer) SnapshotSessions(nowEpoch int64) ([]PortalSession, map[string]int) {
	ps.mu.Lock()
	defer ps.mu.Unlock()
	if ps.pruneExpiredLocked(nowEpoch) {
		ps.saveStateLocked()
	}
	out := make([]PortalSession, 0, len(ps.sessions))
	for _, s := range ps.sessions {
		out = append(out, s)
	}
	sort.Slice(out, func(i, j int) bool { return out[i].ExpiresAtEpoch < out[j].ExpiresAtEpoch })
	uses := make(map[string]int, len(ps.voucherUses))
	for k, v := range ps.voucherUses {
		uses[k] = v
	}
	return out, uses
}

func (ps *PortalServer) GrantSession(mac, ip, voucherCode string, durationMinutes int, nowEpoch int64) (PortalSession, error) {
	lm := strings.ToLower(strings.TrimSpace(mac))
	if !macPattern.MatchString(lm) {
		return PortalSession{}, fmt.Errorf("invalid MAC %q", mac)
	}
	if durationMinutes <= 0 {
		durationMinutes = 60
	}
	if durationMinutes > 43200 {
		durationMinutes = 43200
	}
	ps.mu.Lock()
	defer ps.mu.Unlock()
	sess := PortalSession{
		MAC:            lm,
		IP:             strings.TrimSpace(ip),
		VoucherCode:    strings.ToUpper(strings.TrimSpace(voucherCode)),
		GrantedAtEpoch: nowEpoch,
		ExpiresAtEpoch: nowEpoch + int64(durationMinutes)*60,
	}
	ps.sessions[lm] = sess
	ps.saveStateLocked()
	return sess, nil
}

func (ps *PortalServer) RevokeSession(mac string) bool {
	lm := strings.ToLower(strings.TrimSpace(mac))
	ps.mu.Lock()
	defer ps.mu.Unlock()
	if _, ok := ps.sessions[lm]; !ok {
		return false
	}
	delete(ps.sessions, lm)
	ps.saveStateLocked()
	return true
}

func lookupMACFromProcARP(ip string) string {
	raw, err := os.ReadFile("/proc/net/arp")
	if err != nil {
		return ""
	}
	for _, line := range strings.Split(string(raw), "\n") {
		fields := strings.Fields(line)
		if len(fields) >= 4 && fields[0] == ip {
			mac := strings.ToLower(fields[3])
			if macPattern.MatchString(mac) && mac != "00:00:00:00:00:00" {
				return mac
			}
		}
	}
	return ""
}

func (ps *PortalServer) clientIdentity(r *http.Request) (ip, mac string) {
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err != nil {
		host = r.RemoteAddr
	}
	ip = strings.TrimSpace(host)
	ps.mu.Lock()
	mac = ps.ipToMAC[ip]
	arpFn := ps.arpLookupFn
	ps.mu.Unlock()
	if mac == "" && arpFn != nil {
		mac = arpFn(ip)
	}
	return ip, strings.ToLower(mac)
}

func (ps *PortalServer) isMACAuthorized(mac string, nowEpoch int64) bool {
	if mac == "" {
		return false
	}
	ps.mu.Lock()
	defer ps.mu.Unlock()
	for _, b := range ps.cfg.BypassMACs {
		if strings.EqualFold(b, mac) {
			return true
		}
	}
	if s, ok := ps.sessions[mac]; ok && s.ExpiresAtEpoch > nowEpoch {
		return true
	}
	return false
}

func (ps *PortalServer) allowAuthAttempt(ip string, now time.Time) bool {
	ps.mu.Lock()
	defer ps.mu.Unlock()
	b := ps.fails[ip]
	if now.After(b.reset) {
		return true
	}
	return b.count < maxPortalFailsPerMin
}

func (ps *PortalServer) recordAuthFailure(ip string, now time.Time) {
	ps.mu.Lock()
	defer ps.mu.Unlock()
	b := ps.fails[ip]
	if now.After(b.reset) {
		b = portalFailBucket{count: 0, reset: now.Add(60 * time.Second)}
	}
	b.count++
	ps.fails[ip] = b
}

func (ps *PortalServer) Handler() http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store, no-cache, must-revalidate")
		w.Header().Set("X-Content-Type-Options", "nosniff")
		now := ps.nowFn()
		nowEpoch := now.Unix()
		ip, mac := ps.clientIdentity(r)

		switch r.URL.Path {
		case "/generate_204", "/gen_204":
			if ps.isMACAuthorized(mac, nowEpoch) {
				w.WriteHeader(http.StatusNoContent)
				return
			}
			ps.redirectToPortal(w, r)
			return
		case "/hotspot-detect.html", "/library/test/success.html":
			if ps.isMACAuthorized(mac, nowEpoch) {
				w.Header().Set("Content-Type", "text/html; charset=utf-8")
				_, _ = w.Write([]byte("<HTML><HEAD><TITLE>Success</TITLE></HEAD><BODY>Success</BODY></HTML>"))
				return
			}
			ps.redirectToPortal(w, r)
			return
		case "/connecttest.txt", "/ncsi.txt":
			if ps.isMACAuthorized(mac, nowEpoch) {
				w.Header().Set("Content-Type", "text/plain; charset=utf-8")
				_, _ = w.Write([]byte("Microsoft Connect Test"))
				return
			}
			ps.redirectToPortal(w, r)
			return
		case "/canonical.html", "/success.txt":
			if ps.isMACAuthorized(mac, nowEpoch) {
				w.Header().Set("Content-Type", "text/plain; charset=utf-8")
				_, _ = w.Write([]byte("success\n"))
				return
			}
			ps.redirectToPortal(w, r)
			return
		case "/portal":
			ps.renderPortalPage(w, reqLang(r), ip, mac, "", http.StatusOK)
			return
		case "/portal/auth":
			if r.Method != http.MethodPost {
				http.Redirect(w, r, "/portal?lang="+reqLang(r), http.StatusFound)
				return
			}
			ps.handlePortalAuth(w, r, ip, mac, now)
			return
		default:
			if ps.isMACAuthorized(mac, nowEpoch) {
				ps.renderSuccessPage(w, reqLang(r), 0)
				return
			}
			ps.redirectToPortal(w, r)
		}
	})
}

func (ps *PortalServer) redirectToPortal(w http.ResponseWriter, r *http.Request) {
	ps.mu.Lock()
	hIP := ps.hotspotIP
	ps.mu.Unlock()
	if hIP == "" {
		http.Redirect(w, r, "/portal", http.StatusFound)
		return
	}
	target := fmt.Sprintf("http://%s:%d/portal", hIP, localPortalPort)
	http.Redirect(w, r, target, http.StatusFound)
}

func (ps *PortalServer) handlePortalAuth(w http.ResponseWriter, r *http.Request, ip, mac string, now time.Time) {
	lang := reqLang(r)
	if !ps.allowAuthAttempt(ip, now) {
		ps.renderPortalPage(w, lang, ip, mac, trMsg(lang, "Too many failed attempts. Please wait 1 minute.", "Çok fazla hatalı deneme yapıldı. Lütfen 1 dakika bekleyin.", "失败尝试次数过多，请等待 1 分钟。"), http.StatusTooManyRequests)
		return
	}
	if err := r.ParseForm(); err != nil {
		ps.renderPortalPage(w, lang, ip, mac, trMsg(lang, "Invalid form data.", "Geçersiz form verisi.", "表单数据无效。"), http.StatusBadRequest)
		return
	}
	if v := strings.TrimSpace(r.FormValue("lang")); v != "" {
		lang = normalizeLang(v)
	}
	if !macPattern.MatchString(mac) {
		ps.renderPortalPage(w, lang, ip, mac, trMsg(lang, "Device MAC address could not be verified yet. Please try again in a few seconds.", "Cihaz MAC adresi henüz doğrulanamadı. Lütfen birkaç saniye sonra tekrar deneyin.", "还不能验证设备 MAC 地址，请几秒后重试。"), http.StatusBadRequest)
		return
	}
	action := strings.ToLower(strings.TrimSpace(r.FormValue("action")))
	code := strings.ToUpper(strings.TrimSpace(r.FormValue("code")))

	ps.mu.Lock()
	cfg := ps.cfg
	var grantDur int
	var grantCode string
	var authErr string

	if action == "accept" && (cfg.Mode == "clickthrough" || cfg.Mode == "both") {
		grantDur = cfg.SessionMinutes
	} else if code != "" && (cfg.Mode == "voucher" || cfg.Mode == "both") {
		found := false
		for _, v := range cfg.Vouchers {
			if strings.EqualFold(v.Code, code) {
				found = true
				if !v.Enabled {
					authErr = trMsg(lang, "This access code is disabled.", "Bu erişim kodu devre dışı.", "此访问码已停用。")
				} else if ps.voucherUses[v.Code] >= v.MaxUses {
					authErr = trMsg(lang, "This access code has reached its usage limit.", "Bu erişim kodunun kullanım hakkı dolmuş.", "此访问码已达到使用次数上限。")
				} else {
					grantDur = v.DurationMinutes
					grantCode = v.Code
					ps.voucherUses[v.Code]++
				}
				break
			}
		}
		if !found {
			authErr = trMsg(lang, "Invalid access code.", "Geçersiz erişim kodu.", "访问码无效。")
		}
	} else {
		authErr = trMsg(lang, "Choose a valid access method to continue.", "Devam etmek için geçerli bir erişim yöntemi seçin.", "请选择一种有效的上网方式以继续。")
	}

	if authErr == "" {
		nowEpoch := now.Unix()
		ps.sessions[mac] = PortalSession{
			MAC:            mac,
			IP:             ip,
			VoucherCode:    grantCode,
			GrantedAtEpoch: nowEpoch,
			ExpiresAtEpoch: nowEpoch + int64(grantDur)*60,
		}
		ps.saveStateLocked()
	}
	ps.mu.Unlock()

	if authErr != "" {
		ps.recordAuthFailure(ip, now)
		ps.renderPortalPage(w, lang, ip, mac, authErr, http.StatusForbidden)
		return
	}
	ps.renderSuccessPage(w, lang, grantDur)
}

func localizePortalCopy(lang, rawTitle, rawMsg string) (title, msg string) {
	title = rawTitle
	if title == "" || title == defaultPortalTitleEN || title == defaultPortalTitleTR || title == defaultPortalTitleZH {
		title = trMsg(lang, defaultPortalTitleEN, defaultPortalTitleTR, defaultPortalTitleZH)
	}
	msg = rawMsg
	if msg == "" || msg == defaultPortalMessageEN || msg == defaultPortalMessageTR || msg == defaultPortalMessageZH {
		msg = trMsg(lang, defaultPortalMessageEN, defaultPortalMessageTR, defaultPortalMessageZH)
	}
	return title, msg
}

func (ps *PortalServer) renderPortalPage(w http.ResponseWriter, lang, ip, mac, errMsg string, status int) {
	if lang != "tr" && lang != "zh" {
		lang = "en"
	}
	ps.mu.Lock()
	cfg := ps.cfg
	ps.mu.Unlock()
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.WriteHeader(status)

	title, msg := localizePortalCopy(lang, cfg.Title, cfg.Message)

	var errBlock string
	if errMsg != "" {
		errBlock = `<div class="err">` + html.EscapeString(errMsg) + `</div>`
	}
	authAction := `/portal/auth?lang=` + lang
	var forms strings.Builder
	if cfg.Mode == "voucher" || cfg.Mode == "both" {
		forms.WriteString(`<form method="POST" action="` + authAction + `" class="form">`)
		forms.WriteString(`<input type="hidden" name="lang" value="` + lang + `">`)
		forms.WriteString(`<label for="code">` + html.EscapeString(trMsg(lang, "Guest access code", "Misafir erişim kodu", "访客访问码")) + `</label>`)
		forms.WriteString(`<input id="code" name="code" placeholder="XXXX-XXXX" autocomplete="off" required>`)
		forms.WriteString(`<button type="submit">` + html.EscapeString(trMsg(lang, "Connect with code", "Kod ile bağlan", "使用访问码连接")) + `</button></form>`)
	}
	if cfg.Mode == "clickthrough" || cfg.Mode == "both" {
		forms.WriteString(`<form method="POST" action="` + authAction + `" class="form">`)
		forms.WriteString(`<input type="hidden" name="lang" value="` + lang + `">`)
		forms.WriteString(`<input type="hidden" name="action" value="accept">`)
		forms.WriteString(`<button type="submit" class="sec">` + html.EscapeString(trMsg(lang, "Accept terms and connect", "Koşulları kabul et ve bağlan", "接受条款并连接")) + `</button></form>`)
	}
	idLine := html.EscapeString(ip)
	if mac != "" {
		idLine += " · " + html.EscapeString(mac)
	}
	enCls, trCls, zhCls := "", "", ""
	switch lang {
	case "tr":
		trCls = ` class="active"`
	case "zh":
		zhCls = ` class="active"`
	default:
		enCls = ` class="active"`
	}
	langSwitch := `<nav class="lang-switch" aria-label="Language"><a href="/portal?lang=en"` + enCls + `>EN</a><span>|</span><a href="/portal?lang=tr"` + trCls + `>TR</a><span>|</span><a href="/portal?lang=zh"` + zhCls + `>中文</a></nav>`
	page := `<!doctype html><html lang="` + lang + `"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">` +
		`<title>` + html.EscapeString(title) + `</title>` +
		`<style>body{font-family:system-ui,-apple-system,sans-serif;background:#f4f6f9;color:#111827;margin:0;padding:24px;display:flex;min-height:100vh;align-items:center;justify-content:center;box-sizing:border-box}` +
		`.card{background:#fff;max-width:400px;width:100%;border-radius:20px;padding:28px;box-shadow:0 8px 30px rgba(0,0,0,.08)}` +
		`.lang-switch{display:flex;justify-content:flex-end;gap:6px;font-size:12px;margin:-8px 0 8px;color:#9ca3af}` +
		`.lang-switch a{color:#6b7280;text-decoration:none;font-weight:600}.lang-switch a.active{color:#2563eb}` +
		`h1{font-size:22px;margin:0 0 8px}p{color:#4b5563;font-size:14px;line-height:1.5;margin:0 0 20px}` +
		`.form{display:flex;flex-direction:column;gap:10px;margin-bottom:14px}label{font-size:13px;font-weight:600}` +
		`input{padding:12px 14px;border:1px solid #d1d5db;border-radius:12px;font-size:16px;text-transform:uppercase;letter-spacing:1px}` +
		`button{background:#2563eb;color:#fff;border:0;border-radius:12px;padding:13px;font-size:15px;font-weight:600;cursor:pointer}` +
		`button.sec{background:#111827}.err{background:#fee2e2;color:#991b1b;padding:10px 12px;border-radius:10px;font-size:13px;margin-bottom:14px}` +
		`.meta{margin-top:14px;font-size:12px;color:#6b7280;text-align:center}</style></head>` +
		`<body><main class="card">` + langSwitch + `<h1>` + html.EscapeString(title) + `</h1><p>` + html.EscapeString(msg) + `</p>` +
		errBlock + forms.String() + `<div class="meta">` + idLine + `</div></main></body></html>`
	_, _ = w.Write([]byte(page))
}

func (ps *PortalServer) renderSuccessPage(w http.ResponseWriter, lang string, durationMinutes int) {
	if lang != "tr" && lang != "zh" {
		lang = "en"
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.WriteHeader(http.StatusOK)
	heading := trMsg(lang, "Connected", "Bağlandı", "已连接")
	durText := trMsg(lang, "Your internet access has been approved.", "İnternet erişiminiz onaylandı.", "你的上网权限已获批准。")
	if durationMinutes > 0 {
		durText = trMsg(lang,
			fmt.Sprintf("Your internet access is open for %d minutes.", durationMinutes),
			fmt.Sprintf("İnternet erişiminiz %d dakika boyunca açıldı.", durationMinutes),
			fmt.Sprintf("你的上网权限已开放 %d 分钟。", durationMinutes),
		)
	}
	page := `<!doctype html><html lang="` + lang + `"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">` +
		`<title>` + html.EscapeString(heading) + `</title><style>body{font-family:system-ui,-apple-system,sans-serif;background:#f4f6f9;color:#111827;margin:0;padding:24px;display:flex;min-height:100vh;align-items:center;justify-content:center}` +
		`.card{background:#fff;max-width:380px;width:100%;border-radius:20px;padding:28px;text-align:center;box-shadow:0 8px 30px rgba(0,0,0,.08)}h1{color:#16a34a;margin:0 0 8px}p{color:#4b5563;font-size:14px}</style></head>` +
		`<body><main class="card"><h1>✓ ` + html.EscapeString(heading) + `</h1><p>` + html.EscapeString(durText) + `</p></main></body></html>`
	_, _ = w.Write([]byte(page))
}
