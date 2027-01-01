package main

import (
	"context"
	"crypto/rand"
	"crypto/subtle"
	"encoding/binary"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"slices"
	"sort"
	"strconv"
	"strings"
	"time"
)

const (
	conntrackProcPath = "/proc/net/nf_conntrack"
	conntrackAcctPath = "/proc/sys/net/netfilter/nf_conntrack_acct"
	apiTokenFileName  = "api.token"
	maxConntrackItems = 250

	// Linux netfilter / ctnetlink constants
	netlinkNetfilter  = 12
	nlmsgTypeError    = 0x2
	nlmsgFlagRequest  = 0x1
	nlmsgFlagAck      = 0x4
	nfnlSubsysCT      = 0x1
	ipctnlMsgCTDelete = 0x2
	ctaTupleOrig      = 1
	ctaTupleIP        = 1
	ctaTupleProto     = 2
	ctaIPV4Src        = 1
	ctaIPV4Dst        = 2
	ctaProtoNum       = 1
	ctaProtoSrcPort   = 2
	ctaProtoDstPort   = 3
	nlaNestedFlag     = 0x8000
	nlmsgHeaderLen    = 16
	nfgenmsgHeaderLen = 4
	nlaHeaderLen      = 4
	afInet            = 2
	protoICMP         = 1
	protoTCP          = 6
	protoUDP          = 17
)

var errConntrackNotFound = errors.New("connection entry not found")

// ConntrackEntry represents a single active IPv4 session owned by a hotspot client.
type ConntrackEntry struct {
	Protocol   string `json:"protocol"`
	State      string `json:"state"`
	SrcIP      string `json:"srcIp"`
	SrcPort    int    `json:"srcPort"`
	DstIP      string `json:"dstIp"`
	DstPort    int    `json:"dstPort"`
	TxBytes    int64  `json:"txBytes"`
	RxBytes    int64  `json:"rxBytes"`
	TxPackets  int64  `json:"txPackets"`
	RxPackets  int64  `json:"rxPackets"`
	TTLSeconds int    `json:"ttlSeconds"`
	ClientMAC  string `json:"clientMac,omitempty"`
	Assured    bool   `json:"assured"`
}

// ConntrackResponse is the JSON payload returned by /api/conntrack.
type ConntrackResponse struct {
	OK                bool             `json:"ok"`
	AccountingEnabled bool             `json:"accountingEnabled"`
	HotspotInterface  string           `json:"hotspotInterface,omitempty"`
	TotalCount        int              `json:"totalCount"`
	Entries           []ConntrackEntry `json:"entries"`
	Error             string           `json:"error,omitempty"`
}

type killConntrackRequest struct {
	Protocol string `json:"protocol"`
	SrcIP    string `json:"srcIp"`
	SrcPort  int    `json:"srcPort"`
	DstIP    string `json:"dstIp"`
	DstPort  int    `json:"dstPort"`
}

// ensureConntrackAccounting attempts to write "1" to
// /proc/sys/net/netfilter/nf_conntrack_acct to enable per-flow byte/packet counters.
func ensureConntrackAccounting() bool {
	raw, err := os.ReadFile(conntrackAcctPath)
	if err == nil && strings.TrimSpace(string(raw)) == "1" {
		return true
	}
	if err := os.WriteFile(conntrackAcctPath, []byte("1\n"), 0644); err != nil {
		logf("enable nf_conntrack_acct: %v", err)
		return false
	}
	raw, err = os.ReadFile(conntrackAcctPath)
	return err == nil && strings.TrimSpace(string(raw)) == "1"
}

func isConntrackAccountingEnabled() bool {
	raw, err := os.ReadFile(conntrackAcctPath)
	return err == nil && strings.TrimSpace(string(raw)) == "1"
}

// readOrCreateAPIToken loads the root-only local API token or creates and
// atomically writes a new one to disk (0600).
func readOrCreateAPIToken(base string) string {
	path := filepath.Join(base, apiTokenFileName)
	if raw, err := os.ReadFile(path); err == nil {
		token := strings.TrimSpace(string(raw))
		if len(token) >= 32 {
			_ = os.Chmod(path, 0600)
			return token
		}
	}
	buf := make([]byte, 32)
	if _, err := rand.Read(buf); err != nil {
		logf("generate api token: %v", err)
		return ""
	}
	token := hex.EncodeToString(buf)
	if err := atomicWrite(path, token+"\n", 0600); err != nil {
		logf("write api token: %v", err)
		return ""
	}
	return token
}

func validAPIToken(expected, got string) bool {
	if expected == "" || got == "" {
		return false
	}
	return subtle.ConstantTimeCompare([]byte(expected), []byte(got)) == 1
}

// parseConntrackProc parses Android /proc/net/nf_conntrack lines and returns
// only IPv4 flows initiated by clients within any active hotspot subnet.
func parseConntrackProc(
	raw string,
	hotspotNets []*net.IPNet,
	ipToMAC map[string]string,
	filterMAC string,
	filterIP string,
) ([]ConntrackEntry, int) {
	filterMAC = strings.ToLower(strings.TrimSpace(filterMAC))
	filterIP = strings.TrimSpace(filterIP)

	var entries []ConntrackEntry
	for _, line := range strings.Split(raw, "\n") {
		line = strings.TrimSpace(line)
		if !strings.HasPrefix(line, "ipv4") {
			continue
		}
		fields := strings.Fields(line)
		if len(fields) < 6 {
			continue
		}
		proto := strings.ToLower(fields[2])
		if proto != "tcp" && proto != "udp" && proto != "icmp" {
			continue
		}
		ttl, _ := strconv.Atoi(fields[4])
		idx := 5
		state := ""
		if proto == "tcp" && !strings.Contains(fields[idx], "=") && !strings.HasPrefix(fields[idx], "[") {
			state = fields[idx]
			idx++
		}

		// Read the original (first) and reply (second) tuple fields in order.
		seenSrc := 0
		var origSrc, origDst string
		var origSport, origDport int
		var txPackets, txBytes, rxPackets, rxBytes int64
		assured := false
		unreplied := false

		for i := idx; i < len(fields); i++ {
			tok := fields[i]
			switch tok {
			case "[ASSURED]":
				assured = true
				continue
			case "[UNREPLIED]":
				unreplied = true
				continue
			}
			k, v, ok := strings.Cut(tok, "=")
			if !ok {
				continue
			}
			switch k {
			case "src":
				seenSrc++
				if seenSrc == 1 {
					origSrc = v
				}
			case "dst":
				if seenSrc == 1 && origDst == "" {
					origDst = v
				}
			case "sport":
				if seenSrc == 1 && origSport == 0 {
					origSport, _ = strconv.Atoi(v)
				}
			case "dport":
				if seenSrc == 1 && origDport == 0 {
					origDport, _ = strconv.Atoi(v)
				}
			case "packets":
				val, _ := strconv.ParseInt(v, 10, 64)
				if seenSrc == 1 {
					txPackets = val
				} else if seenSrc >= 2 {
					rxPackets = val
				}
			case "bytes":
				val, _ := strconv.ParseInt(v, 10, 64)
				if seenSrc == 1 {
					txBytes = val
				} else if seenSrc >= 2 {
					rxBytes = val
				}
			}
		}

		if origSrc == "" || origDst == "" {
			continue
		}
		srcIP := net.ParseIP(origSrc)
		if srcIP == nil || srcIP.To4() == nil || srcIP.IsLoopback() {
			continue
		}
		mac := strings.ToLower(ipToMAC[origSrc])
		inHotspot := ipInAnyNet(srcIP, hotspotNets)
		if !inHotspot && mac == "" {
			continue
		}
		if filterMAC != "" && mac != filterMAC {
			continue
		}
		if filterIP != "" && origSrc != filterIP {
			continue
		}
		if state == "" {
			switch {
			case assured:
				state = "ASSURED"
			case unreplied:
				state = "UNREPLIED"
			default:
				state = "ACTIVE"
			}
		}
		entries = append(entries, ConntrackEntry{
			Protocol:   proto,
			State:      state,
			SrcIP:      origSrc,
			SrcPort:    origSport,
			DstIP:      origDst,
			DstPort:    origDport,
			TxBytes:    txBytes,
			RxBytes:    rxBytes,
			TxPackets:  txPackets,
			RxPackets:  rxPackets,
			TTLSeconds: ttl,
			ClientMAC:  mac,
			Assured:    assured,
		})
	}

	sort.Slice(entries, func(i, j int) bool {
		a, b := entries[i], entries[j]
		aRank := conntrackStateRank(a)
		bRank := conntrackStateRank(b)
		if aRank != bRank {
			return aRank > bRank
		}
		aBytes := a.TxBytes + a.RxBytes
		bBytes := b.TxBytes + b.RxBytes
		if aBytes != bBytes {
			return aBytes > bBytes
		}
		if a.TTLSeconds != b.TTLSeconds {
			return a.TTLSeconds > b.TTLSeconds
		}
		if a.DstIP != b.DstIP {
			return a.DstIP < b.DstIP
		}
		return a.DstPort < b.DstPort
	})

	total := len(entries)
	if len(entries) > maxConntrackItems {
		entries = entries[:maxConntrackItems]
	}
	if entries == nil {
		entries = []ConntrackEntry{}
	}
	return entries, total
}

func conntrackStateRank(e ConntrackEntry) int {
	switch {
	case e.State == "ESTABLISHED":
		return 3
	case e.Assured:
		return 2
	case e.State == "SYN_SENT" || e.State == "SYN_RECV":
		return 1
	default:
		return 0
	}
}

func (e *Engine) buildConntrackIPToMAC(ctx context.Context, iface string) map[string]string {
	ipToMAC := map[string]string{}
	if iface != "" {
		for mac, ip := range e.discoverClientIPs(ctx, iface) {
			if ip != "" && mac != "" {
				ipToMAC[ip] = strings.ToLower(mac)
			}
		}
	}
	for _, lease := range e.discoverDHCPLeases(ctx) {
		if lease.IPv4 != "" && lease.MAC != "" {
			if _, exists := ipToMAC[lease.IPv4]; !exists {
				ipToMAC[lease.IPv4] = strings.ToLower(lease.MAC)
			}
		}
	}
	if e.dhcpServer != nil {
		for _, lease := range e.dhcpServer.ActiveLeases() {
			if lease.IPv4 != "" && lease.MAC != "" {
				if _, exists := ipToMAC[lease.IPv4]; !exists {
					ipToMAC[lease.IPv4] = strings.ToLower(lease.MAC)
				}
			}
		}
	}
	return ipToMAC
}

func (e *Engine) listConntrack(ctx context.Context, filterMAC, filterIP string) ConntrackResponse {
	acct := isConntrackAccountingEnabled()
	iface := e.discoverHotspotInterface(ctx)
	var hotspotNets []*net.IPNet

	if iface != "" {
		for _, cidr := range e.discoverHotspotCIDRs(ctx, iface) {
			if _, parsedNet, err := net.ParseCIDR(cidr); err == nil && parsedNet != nil {
				hotspotNets = append(hotspotNets, parsedNet)
			}
		}
	}
	ipToMAC := e.buildConntrackIPToMAC(ctx, iface)

	raw, err := os.ReadFile(conntrackProcPath)
	if err != nil {
		return ConntrackResponse{
			OK:                false,
			AccountingEnabled: acct,
			HotspotInterface:  iface,
			Entries:           []ConntrackEntry{},
			Error:             "failed to read conntrack table: " + err.Error(),
		}
	}
	entries, total := parseConntrackProc(string(raw), hotspotNets, ipToMAC, filterMAC, filterIP)
	return ConntrackResponse{
		OK:                true,
		AccountingEnabled: acct,
		HotspotInterface:  iface,
		TotalCount:        total,
		Entries:           entries,
	}
}

var (
	tetherUpstreamIfacesPattern = regexp.MustCompile(`(?m)Current upstream interface\(s\):\s*\[([^\]]*)\]`)
	bpfTetherOffloadLinePattern = regexp.MustCompile(`(?i)\bprotocol\s+([a-z0-9_]+)\s+pref\s+(\d+)\s+bpf\b`)
)

type bpfOffloadFilter struct {
	Protocol string
	Pref     string
}

// parseTetherUpstreamInterfaces extracts valid upstream interface names from
// `dumpsys tethering` output.
func parseTetherUpstreamInterfaces(tetheringOutput string) []string {
	match := tetherUpstreamIfacesPattern.FindStringSubmatch(tetheringOutput)
	if len(match) < 2 {
		return nil
	}
	var out []string
	for _, part := range strings.Split(match[1], ",") {
		iface := strings.TrimSpace(part)
		if iface != "" && ifacePattern.MatchString(iface) && !slices.Contains(out, iface) {
			out = append(out, iface)
		}
	}
	return out
}

// parseBpfTetherOffloadFilters returns (protocol, pref) pairs for Android TC BPF
// tethering offload filters (tether_upstream / tether_downstream) while leaving
// unrelated bpf and u32 filters untouched.
func parseBpfTetherOffloadFilters(tcOut string) []bpfOffloadFilter {
	var out []bpfOffloadFilter
	var current bpfOffloadFilter
	for _, rawLine := range strings.Split(tcOut, "\n") {
		line := strings.TrimSpace(rawLine)
		if line == "" {
			continue
		}
		lower := strings.ToLower(line)
		if strings.HasPrefix(lower, "filter ") {
			if m := bpfTetherOffloadLinePattern.FindStringSubmatch(line); len(m) == 3 {
				current = bpfOffloadFilter{Protocol: strings.ToLower(m[1]), Pref: m[2]}
			} else {
				current = bpfOffloadFilter{}
				continue
			}
		}
		if current.Protocol == "" {
			continue
		}
		if strings.Contains(lower, "tether_upstream") || strings.Contains(lower, "tether_downstream") {
			if !slices.Contains(out, current) {
				out = append(out, current)
			}
			current = bpfOffloadFilter{}
		}
	}
	return out
}

// disableBpfTetheringOffload removes Android TC BPF tethering offload filters
// from hotspot and upstream ingress hooks so forwarded packets traverse netfilter
// (keeping /proc/net/nf_conntrack counters and pocketd policing accurate) without
// changing system settings.
func (e *Engine) disableBpfTetheringOffload(ctx context.Context, hotspotIface, tetheringOutput string) {
	if hotspotIface == "" {
		return
	}
	candidates := []string{hotspotIface}
	upstreams := parseTetherUpstreamInterfaces(tetheringOutput)
	if len(upstreams) == 0 {
		if fallback := e.discoverHotspotUpstreamTable(ctx, hotspotIface); fallback != "" && ifacePattern.MatchString(fallback) {
			upstreams = []string{fallback}
		}
	}
	for _, up := range upstreams {
		if !slices.Contains(candidates, up) {
			candidates = append(candidates, up)
		}
	}
	for _, iface := range candidates {
		out, err := e.run(ctx, "tc", "filter", "show", "dev", iface, "ingress")
		if err != nil || strings.TrimSpace(out) == "" {
			continue
		}
		for _, f := range parseBpfTetherOffloadFilters(out) {
			if _, delErr := e.run(ctx, "tc", "filter", "del", "dev", iface, "ingress", "protocol", f.Protocol, "pref", f.Pref); delErr != nil {
				logf("remove BPF tether offload filter on %s (%s pref %s): %v", iface, f.Protocol, f.Pref, delErr)
			} else {
				logf("disabled Android BPF tether offload filter on %s (%s pref %s)", iface, f.Protocol, f.Pref)
			}
		}
	}
}

func nlaAlign(n int) int {
	return (n + 3) &^ 3
}

func appendNLA(dst []byte, attrType uint16, payload []byte) []byte {
	nlaLen := nlaHeaderLen + len(payload)
	padded := nlaAlign(nlaLen)
	start := len(dst)
	dst = append(dst, make([]byte, padded)...)
	binary.LittleEndian.PutUint16(dst[start:start+2], uint16(nlaLen))
	binary.LittleEndian.PutUint16(dst[start+2:start+4], attrType)
	copy(dst[start+4:start+nlaLen], payload)
	return dst
}

// buildConntrackDeleteMsg constructs a Linux ctnetlink
// (NFNL_SUBSYS_CTNETLINK / IPCTNL_MSG_CT_DELETE) deletion packet.
func buildConntrackDeleteMsg(proto uint8, srcIP, dstIP net.IP, srcPort, dstPort uint16) ([]byte, error) {
	v4Src := srcIP.To4()
	v4Dst := dstIP.To4()
	if v4Src == nil || v4Dst == nil {
		return nil, fmt.Errorf("invalid IPv4 address")
	}

	var ipAttrs []byte
	ipAttrs = appendNLA(ipAttrs, ctaIPV4Src, v4Src)
	ipAttrs = appendNLA(ipAttrs, ctaIPV4Dst, v4Dst)

	var protoAttrs []byte
	protoAttrs = appendNLA(protoAttrs, ctaProtoNum, []byte{proto})
	if proto == protoTCP || proto == protoUDP {
		var sp, dp [2]byte
		binary.BigEndian.PutUint16(sp[:], srcPort)
		binary.BigEndian.PutUint16(dp[:], dstPort)
		protoAttrs = appendNLA(protoAttrs, ctaProtoSrcPort, sp[:])
		protoAttrs = appendNLA(protoAttrs, ctaProtoDstPort, dp[:])
	}

	var tupleAttrs []byte
	tupleAttrs = appendNLA(tupleAttrs, ctaTupleIP|nlaNestedFlag, ipAttrs)
	tupleAttrs = appendNLA(tupleAttrs, ctaTupleProto|nlaNestedFlag, protoAttrs)

	body := make([]byte, nfgenmsgHeaderLen)
	body[0] = afInet // nfgen_family = AF_INET
	body[1] = 0      // version = NFNETLINK_V0
	binary.BigEndian.PutUint16(body[2:4], 0)
	body = appendNLA(body, ctaTupleOrig|nlaNestedFlag, tupleAttrs)

	msg := make([]byte, nlmsgHeaderLen+len(body))
	binary.LittleEndian.PutUint32(msg[0:4], uint32(len(msg)))
	binary.LittleEndian.PutUint16(msg[4:6], (nfnlSubsysCT<<8)|ipctnlMsgCTDelete)
	binary.LittleEndian.PutUint16(msg[6:8], nlmsgFlagRequest|nlmsgFlagAck)
	binary.LittleEndian.PutUint32(msg[8:12], 1)
	binary.LittleEndian.PutUint32(msg[12:16], 0)
	copy(msg[nlmsgHeaderLen:], body)
	return msg, nil
}

func parseProtoNumber(raw string) (uint8, error) {
	switch strings.ToLower(strings.TrimSpace(raw)) {
	case "tcp":
		return protoTCP, nil
	case "udp":
		return protoUDP, nil
	case "icmp":
		return protoICMP, nil
	default:
		return 0, fmt.Errorf("unsupported protocol %q", raw)
	}
}

func newAPIHandler(engine *Engine, apiToken string) http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("/api/health", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		w.Header().Set("Content-Type", "application/json; charset=utf-8")
		_ = json.NewEncoder(w).Encode(map[string]string{"status": "ok"})
	})

	requireAuth := func(w http.ResponseWriter, r *http.Request) bool {
		if !validAPIToken(apiToken, r.Header.Get("X-Pocket-Token")) {
			writeAPIJSON(w, http.StatusUnauthorized, map[string]any{"ok": false, "error": "unauthorized"})
			return false
		}
		return true
	}

	mux.HandleFunc("/api/conntrack", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		resp := engine.listConntrack(r.Context(), r.URL.Query().Get("mac"), r.URL.Query().Get("ip"))
		code := http.StatusOK
		if !resp.OK {
			code = http.StatusInternalServerError
		}
		writeAPIJSON(w, code, resp)
	})

	mux.HandleFunc("/api/conntrack/kill", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var req killConntrackRequest
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 4096)).Decode(&req); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "invalid JSON body"})
			return
		}
		protoNum, err := parseProtoNumber(req.Protocol)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		srcIP := net.ParseIP(strings.TrimSpace(req.SrcIP))
		dstIP := net.ParseIP(strings.TrimSpace(req.DstIP))
		if srcIP == nil || srcIP.To4() == nil || dstIP == nil || dstIP.To4() == nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "invalid IPv4 address"})
			return
		}
		if req.SrcPort < 0 || req.SrcPort > 65535 || req.DstPort < 0 || req.DstPort > 65535 {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "invalid port"})
			return
		}
		if err := killConntrackEntry(protoNum, srcIP, dstIP, uint16(req.SrcPort), uint16(req.DstPort)); err != nil {
			if errors.Is(err, errConntrackNotFound) {
				writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "notFound": true, "message": trMsg(reqLang(r), "Connection already closed.", "Bağlantı zaten kapandı.", "连接已关闭。")})
				return
			}
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(reqLang(r), "Connection terminated.", "Bağlantı sonlandırıldı.", "连接已终止。")})
	})

	mux.HandleFunc("/api/dns/queries", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		if engine.dnsProxy == nil {
			writeAPIJSON(w, http.StatusOK, DNSQueriesResponse{OK: true, Entries: []DNSQueryEntry{}})
			return
		}
		writeAPIJSON(w, http.StatusOK, engine.dnsProxy.SnapshotQueries())
	})

	mux.HandleFunc("/api/dns/queries/clear", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		if engine.dnsProxy != nil {
			engine.dnsProxy.ClearQueries()
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(reqLang(r), "DNS query log cleared.", "DNS sorgu günlüğü temizlendi.", "DNS 查询日志已清除。")})
	})

	mux.HandleFunc("/api/dns/blocklists", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		if engine.dnsProxy == nil {
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "refreshing": false, "blocklists": []DNSBlocklistStatus{}})
			return
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{
			"ok":         true,
			"refreshing": engine.dnsProxy.IsRefreshingBlocklists(),
			"blocklists": engine.dnsProxy.BlocklistStatuses(),
		})
	})

	mux.HandleFunc("/api/dns/blocklists/refresh", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		lang := reqLang(r)
		if engine.dnsProxy == nil {
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "blocklists": []DNSBlocklistStatus{}, "message": trMsg(lang, "DNS filter unavailable.", "DNS filtresi kullanılamıyor.", "DNS 过滤器不可用。")})
			return
		}
		ctx, cancel := context.WithTimeout(r.Context(), 35*time.Second)
		defer cancel()
		engine.reconcileBeforeBlocklistRefresh(ctx)
		cfg, err := loadNetworkConfig(engine.base)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		statuses, errs := engine.dnsProxy.RefreshBlocklists(ctx, cfg.DNS.Filter, true)
		if len(errs) > 0 {
			engine.recordAudit("Core", trMsg(lang, "Blocklist sync", "Blok listesi eşitleme", "拦截列表同步"), strings.Join(errs, "; "), false)
			writeAPIJSON(w, http.StatusOK, map[string]any{
				"ok":         false,
				"blocklists": statuses,
				"error":      strings.Join(errs, "; "),
			})
			return
		}
		engine.recordAudit("Core", trMsg(lang, "Blocklist sync", "Blok listesi eşitleme", "拦截列表同步"), fmt.Sprintf("%d list(s)", len(statuses)), true)
		writeAPIJSON(w, http.StatusOK, map[string]any{
			"ok":         true,
			"blocklists": statuses,
			"message":    trMsg(lang, "Blocklists updated.", "Blok listeleri güncellendi.", "拦截列表已更新。"),
		})
	})

	mux.HandleFunc("/api/alerts", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var entries []AlertEvent
		if engine.alerts != nil {
			entries = engine.alerts.SnapshotForLang(reqLang(r))
		} else {
			entries = []AlertEvent{}
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "entries": entries})
	})

	mux.HandleFunc("/api/alerts/clear", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		if engine.alerts != nil {
			engine.alerts.Clear()
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(reqLang(r), "Alert history cleared.", "Bildirim geçmişi temizlendi.", "告警历史已清除。")})
	})

	mux.HandleFunc("/api/alerts/test", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var body struct {
			WebhookURL string `json:"webhookUrl"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 4096)).Decode(&body)
		if engine.alerts == nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": "alerts unavailable"})
			return
		}
		lang := reqLang(r)
		if err := engine.alerts.TestWebhook(r.Context(), body.WebhookURL, lang); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Test webhook alert sent.", "Test webhook bildirimi gönderildi.", "测试 webhook 告警已发送。")})
	})

	mux.HandleFunc("/api/dhcp/leases", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		if engine.dhcpServer == nil {
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "leases": []DHCPManagedLease{}})
			return
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "leases": engine.dhcpServer.DetailedLeases()})
	})

	mux.HandleFunc("/api/vpn/wg/keygen", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		priv, pub, err := generateWGKeypair()
		if err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "privateKey": priv, "publicKey": pub})
	})

	mux.HandleFunc("/api/vpn/wg/parse", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var body struct {
			Config string `json:"config"`
		}
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 32768)).Decode(&body); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "invalid json"})
			return
		}
		cfg, err := parseWGConfigText(body.Config)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		pub, _ := deriveWGPublicKey(cfg.PrivateKey)
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "wireguard": cfg, "publicKey": pub})
	})

	mux.HandleFunc("/api/vpn/openvpn/import", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var body struct {
			ProfileName string `json:"profileName"`
			Content     string `json:"content"`
			Delete      bool   `json:"delete"`
		}
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, maxOpenVPNBytes+4096)).Decode(&body); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "invalid json"})
			return
		}
		if body.Delete {
			if err := engine.deleteOpenVPNProfile(r.Context()); err != nil {
				writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
				return
			}
			if engine.webPanel != nil {
				engine.webPanel.BumpMutation()
			}
			engine.triggerAsyncReconcile(10 * time.Second)
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "deleted": true})
			return
		}
		cleaned, remote, proto, port, err := sanitizeOpenVPNProfile(body.Content)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		profilePath := filepath.Join(engine.base, openvpnProfileFile)
		if err := atomicWrite(profilePath, cleaned, 0600); err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		name := strings.TrimSpace(body.ProfileName)
		if len(name) > 64 {
			name = name[:64]
		}
		if engine.webPanel != nil {
			engine.webPanel.BumpMutation()
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{
			"ok":              true,
			"profileName":     name,
			"remote":          remote,
			"proto":           proto,
			"port":            port,
			"profileStored":   true,
			"binaryAvailable": findOpenVPNBinary() != "",
		})
	})

	mux.HandleFunc("/api/vpn/openvpn/delete", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		if err := engine.deleteOpenVPNProfile(r.Context()); err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		engine.recordAudit("App", "OpenVPN profile", "Deleted", true)
		if engine.webPanel != nil {
			engine.webPanel.BumpMutation()
		}
		engine.triggerAsyncReconcile(10 * time.Second)
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "deleted": true})
	})

	mux.HandleFunc("/api/clients/kick", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var body struct {
			MAC             string `json:"mac"`
			Interface       string `json:"interface"`
			DurationSeconds int64  `json:"durationSeconds"`
			Cancel          bool   `json:"cancel"`
		}
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 4096)).Decode(&body); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "invalid json"})
			return
		}
		mac := strings.ToLower(strings.TrimSpace(body.MAC))
		if !macPattern.MatchString(mac) {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "invalid client MAC"})
			return
		}
		if body.Cancel {
			cancelled := false
			if engine.l2Guard != nil {
				cancelled = engine.l2Guard.Cancel(mac)
			}
			lang := reqLang(r)
			msg := trMsg(lang, "No active L2 kick entry found.", "Aktif L2 uzaklaştırma kaydı bulunamadı.", "未找到有效的 L2 踢除记录。")
			if cancelled {
				msg = trMsg(lang, "L2 deauth guard lifted for client.", "İstemcinin L2 uzaklaştırma koruması kaldırıldı.", "已解除该客户端的 L2 去认证保护。")
			}
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "cancelled": cancelled, "message": msg})
			return
		}
		iface := strings.TrimSpace(body.Interface)
		if iface == "" {
			iface, _ = engine.discoverHotspotState(r.Context())
		}
		if engine.l2Guard == nil {
			if err := engine.kickClientL2(r.Context(), iface, mac); err != nil {
				writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
				return
			}
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "mac": mac, "message": trMsg(reqLang(r), "Client disconnected from Wi-Fi (L2 Deauth).", "İstemci Wi-Fi'dan çıkarıldı (L2 Deauth).", "客户端已从 Wi-Fi 断开（L2 去认证）。")})
			return
		}
		entry, err := engine.l2Guard.Kick(r.Context(), iface, mac, body.DurationSeconds)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{
			"ok":               true,
			"mac":              entry.MAC,
			"untilEpoch":       entry.UntilEpoch,
			"remainingSeconds": entry.RemainingSeconds,
			"deauthCount":      entry.DeauthCount,
			"message": trMsg(reqLang(r),
				fmt.Sprintf("Client kept off Wi-Fi for %ds (L2 Deauth Guard).", entry.RemainingSeconds),
				fmt.Sprintf("İstemci %d sn boyunca Wi-Fi'dan uzaklaştırıldı (L2 Deauth Guard).", entry.RemainingSeconds),
				fmt.Sprintf("客户端已禁止连接 Wi-Fi %d 秒（L2 去认证保护）。", entry.RemainingSeconds),
			),
		})
	})

	mux.HandleFunc("/api/clients/kicks", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var kicks []L2KickEntry
		if engine.l2Guard != nil {
			kicks = engine.l2Guard.Snapshot(time.Now().Unix())
		} else {
			kicks = []L2KickEntry{}
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "kicks": kicks})
	})

	mux.HandleFunc("/api/softap/scan", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		resp := engine.scanSoftAPChannels(r.Context())
		if !resp.OK {
			writeAPIJSON(w, http.StatusInternalServerError, resp)
			return
		}
		writeAPIJSON(w, http.StatusOK, resp)
	})

	mux.HandleFunc("/api/portal/sessions", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		if engine.portalServer == nil {
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "sessions": []PortalSession{}, "voucherUses": map[string]int{}})
			return
		}
		sessions, uses := engine.portalServer.SnapshotSessions(time.Now().Unix())
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "sessions": sessions, "voucherUses": uses})
	})

	mux.HandleFunc("/api/portal/voucher/generate", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "code": generateVoucherCode()})
	})

	mux.HandleFunc("/api/portal/session/grant", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var body struct {
			MAC             string `json:"mac"`
			IP              string `json:"ip"`
			DurationMinutes int    `json:"durationMinutes"`
		}
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 4096)).Decode(&body); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "invalid json"})
			return
		}
		if engine.portalServer == nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": "portal unavailable"})
			return
		}
		sess, err := engine.portalServer.GrantSession(body.MAC, body.IP, "ADMIN", body.DurationMinutes, time.Now().Unix())
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "session": sess})
	})

	mux.HandleFunc("/api/portal/session/revoke", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var body struct {
			MAC string `json:"mac"`
		}
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 4096)).Decode(&body); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "invalid json"})
			return
		}
		revoked := engine.portalServer != nil && engine.portalServer.RevokeSession(body.MAC)
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "revoked": revoked})
	})

	registerControlRoutes(mux, engine, requireAuth)
	return mux
}

func writeAPIJSON(w http.ResponseWriter, code int, payload any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(payload)
}
