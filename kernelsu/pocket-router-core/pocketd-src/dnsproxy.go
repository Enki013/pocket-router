package main

import (
	"bytes"
	"context"
	"crypto/tls"
	"crypto/x509"
	"encoding/binary"
	"encoding/json"
	"fmt"
	"io"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

const (
	localDNSPort       = 5354
	maxDNSQueryLog     = 150
	maxDNSCacheEntries = 512
	maxCustomDomains   = 256
	maxLocalRecords    = 64
	defaultDNSUpstream = "1.1.1.1"
	dnsCacheTTL        = 60 * time.Second
)

var (
	domainLabelPattern = regexp.MustCompile(`^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)*$`)

	dotSNIByIP = map[string]string{
		"1.1.1.1":      "cloudflare-dns.com",
		"1.0.0.1":      "cloudflare-dns.com",
		"8.8.8.8":      "dns.google",
		"8.8.4.4":      "dns.google",
		"9.9.9.9":      "dns.quad9.net",
		"149.112.112.112": "dns.quad9.net",
		"94.140.14.14": "dns.adguard-dns.com",
		"94.140.15.15": "dns.adguard-dns.com",
	}

	dnsCategoryDomains = map[string][]string{
		"ads": {
			"doubleclick.net", "googlesyndication.com", "googleadservices.com",
			"adservice.google.com", "pagead2.googlesyndication.com",
			"ads.facebook.com", "an.facebook.com", "pixel.facebook.com",
			"analytics.tiktok.com", "ads.tiktok.com", "ads-sg.tiktok.com",
			"taboola.com", "outbrain.com", "adnxs.com", "rubiconproject.com",
			"pubmatic.com", "criteo.com", "scorecardresearch.com",
			"hotjar.com", "mixpanel.com", "appsflyer.com", "adjust.com",
			"branch.io", "unityads.unity3d.com", "applovin.com", "vungle.com",
			"chartboost.com", "ironsrc.com", "mopub.com", "amazon-adsystem.com",
			"ads.twitter.com", "ads-api.twitter.com", "adcolony.com",
			"inmobi.com", "fyber.com", "media.net", "openx.net",
			"casalemedia.com", "advertising.com", "quantserve.com",
			"demdex.net", "omtrdc.net", "moatads.com", "adroll.com",
			"revcontent.com", "mgid.com", "propellerads.com", "popads.net",
			"exoclick.com", "yandexadexchange.net", "app-measurement.com",
			"fls-na.amazon.com", "google-analytics.com", "googletagmanager.com",
			"analytics.yahoo.com", "ads.yahoo.com", "ads.linkedin.com",
			"ad.doubleclick.net", "stats.g.doubleclick.net", "tpc.googlesyndication.com",
		},
		"malware": {
			"coinhive.com", "coin-hive.com", "jsecoin.com", "minero.cc",
			"cryptoloot.pro", "webminepool.com", "authedmine.com",
			"ppcoin.org", "cnhv.co", "browsermine.com", "coinimp.com",
			"crypto-loot.com", "hashunited.com", "minemytraffic.com",
			"monerominer.rocks", "webminerpool.com", "deepminer.net",
		},
		"adult": {
			"pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com",
			"redtube.com", "youporn.com", "chaturbate.com", "onlyfans.com",
			"stripchat.com", "bongacams.com", "cam4.com", "livejasmin.com",
			"tube8.com", "spankbang.com", "eporner.com",
		},
		"social": {
			"tiktok.com", "tiktokv.com", "musical.ly", "instagram.com",
			"facebook.com", "fbcdn.net", "twitter.com", "x.com",
			"snapchat.com", "reddit.com", "pinterest.com", "threads.net",
		},
		"gambling": {
			"bet365.com", "1xbet.com", "betway.com", "pokerstars.com",
			"bwin.com", "unibet.com", "draftkings.com", "fanduel.com",
			"nesine.com", "bilyoner.com", "misli.com", "iddaa.com",
			"oley.com", "tuttur.com", "betfair.com",
		},
	}
)

// LocalDNSRecord maps a custom *.lan hostname to an IPv4 address within the hotspot.
type LocalDNSRecord struct {
	Domain string `json:"domain"`
	IPv4   string `json:"ipv4"`
}

// DNSFilterConfig configures the embedded pocketd DNS server and domain blocking layer.
type DNSFilterConfig struct {
	Enabled       bool             `json:"enabled"`
	UpstreamMode  string           `json:"upstreamMode,omitempty"` // "udp" | "dot" | "doh"
	UpstreamURL   string           `json:"upstreamUrl,omitempty"`
	Categories    []string         `json:"categories,omitempty"`
	CustomBlock   []string         `json:"customBlock,omitempty"`
	CustomAllow   []string         `json:"customAllow,omitempty"`
	LocalRecords  []LocalDNSRecord `json:"localRecords,omitempty"`
	AutoRouterLan bool             `json:"autoRouterLan"`
}

// DNSQueryEntry is a single entry in the local DNS query log.
type DNSQueryEntry struct {
	TimestampMillis int64  `json:"timestampMillis"`
	ClientIP        string `json:"clientIp"`
	ClientMAC       string `json:"clientMac,omitempty"`
	Domain          string `json:"domain"`
	QType           string `json:"qtype"`
	Action          string `json:"action"` // "allowed" | "blocked" | "local" | "cached" | "error"
	Reason          string `json:"reason,omitempty"`
	LatencyMs       int64  `json:"latencyMs"`
}

// DNSQueriesResponse is the JSON payload returned by /api/dns/queries.
type DNSQueriesResponse struct {
	OK             bool            `json:"ok"`
	Running        bool            `json:"running"`
	ListenPort     int             `json:"listenPort"`
	UpstreamMode   string          `json:"upstreamMode"`
	UpstreamTarget string          `json:"upstreamTarget"`
	TotalQueries   int64           `json:"totalQueries"`
	BlockedQueries int64           `json:"blockedQueries"`
	LocalQueries   int64           `json:"localQueries"`
	CachedQueries  int64           `json:"cachedQueries"`
	RulesCount     int             `json:"rulesCount"`
	Entries        []DNSQueryEntry `json:"entries"`
}

type dnsCacheEntry struct {
	resp      []byte
	expiresAt time.Time
}

type dnsFilterSnapshot struct {
	enabled        bool
	upstreamMode   string
	upstreamTarget string
	blockMap       map[string]string // domain -> reason ("ads", "malware", "custom", ...)
	allowMap       map[string]string
	localMap       map[string]net.IP
	ipToMAC        map[string]string
	rulesCount     int
}

// DNSProxy is a UDP + TCP RFC 1035 DNS proxy and domain blocker on 0.0.0.0:5354.
type DNSProxy struct {
	mu           sync.RWMutex
	snap         dnsFilterSnapshot
	udpConn      *net.UDPConn
	tcpLn        net.Listener
	boundIP      string
	boundIface   string
	boundIfIndex int
	port         int
	ifaceIndexFn func(string) int
	running      bool
	cacheMu  sync.Mutex
	cache    map[string]dnsCacheEntry
	logMu    sync.Mutex
	logs     []DNSQueryEntry
	rootCAs  *x509.CertPool
	httpCli  *http.Client
	totalQ   atomic.Int64
	blockedQ atomic.Int64
	localQ   atomic.Int64
	cachedQ  atomic.Int64
}

// loadAndroidRootCAs loads Android 14+ Conscrypt APEX and legacy system CA directories
// for Go linux/arm64 (CGO_ENABLED=0) TLS clients.
func loadAndroidRootCAs() *x509.CertPool {
	pool, err := x509.SystemCertPool()
	if err != nil || pool == nil {
		pool = x509.NewCertPool()
	}
	for _, dir := range []string{"/apex/com.android.conscrypt/cacerts", "/system/etc/security/cacerts"} {
		entries, err := os.ReadDir(dir)
		if err != nil {
			continue
		}
		for _, entry := range entries {
			if entry.IsDir() {
				continue
			}
			data, readErr := os.ReadFile(filepath.Join(dir, entry.Name()))
			if readErr != nil || len(data) == 0 {
				continue
			}
			pool.AppendCertsFromPEM(data)
		}
	}
	return pool
}

func newDNSProxy() *DNSProxy {
	rootCAs := loadAndroidRootCAs()
	return &DNSProxy{
		cache:   make(map[string]dnsCacheEntry),
		rootCAs: rootCAs,
		httpCli: &http.Client{
			Timeout: 4 * time.Second,
			Transport: &http.Transport{
				TLSClientConfig: &tls.Config{
					RootCAs:    rootCAs,
					MinVersion: tls.VersionTLS12,
				},
				MaxIdleConns:        16,
				MaxIdleConnsPerHost: 8,
				IdleConnTimeout:     60 * time.Second,
			},
		},
	}
}

func normalizeDomain(raw string) (string, bool) {
	s := strings.ToLower(strings.TrimSpace(raw))
	s = strings.TrimPrefix(s, "*.")
	s = strings.Trim(s, ".")
	if s == "" || len(s) > 253 {
		return "", false
	}
	if !domainLabelPattern.MatchString(s) {
		return "", false
	}
	return s, true
}

func normalizeDNSFilterConfig(cfg DNSFilterConfig) (DNSFilterConfig, error) {
	mode := strings.ToLower(strings.TrimSpace(cfg.UpstreamMode))
	if mode == "" {
		mode = "udp"
	}
	switch mode {
	case "udp", "dot", "doh":
	default:
		return DNSFilterConfig{}, fmt.Errorf("invalid DNS upstreamMode %q", cfg.UpstreamMode)
	}
	upstreamURL := strings.TrimSpace(cfg.UpstreamURL)
	if mode == "doh" && upstreamURL != "" && !strings.HasPrefix(upstreamURL, "https://") {
		return DNSFilterConfig{}, fmt.Errorf("DoH upstream URL must start with https://")
	}

	seenCat := map[string]struct{}{}
	var cats []string
	for _, c := range cfg.Categories {
		key := strings.ToLower(strings.TrimSpace(c))
		if _, ok := dnsCategoryDomains[key]; !ok {
			continue
		}
		if _, dup := seenCat[key]; dup {
			continue
		}
		seenCat[key] = struct{}{}
		cats = append(cats, key)
	}
	sort.Strings(cats)

	dedupeDomains := func(raw []string) []string {
		seen := map[string]struct{}{}
		var out []string
		for _, item := range raw {
			d, ok := normalizeDomain(item)
			if !ok {
				continue
			}
			if _, dup := seen[d]; dup {
				continue
			}
			seen[d] = struct{}{}
			out = append(out, d)
			if len(out) >= maxCustomDomains {
				break
			}
		}
		sort.Strings(out)
		return out
	}

	seenLocal := map[string]struct{}{}
	var locals []LocalDNSRecord
	for _, rec := range cfg.LocalRecords {
		d, ok := normalizeDomain(rec.Domain)
		if !ok {
			continue
		}
		ip, ipOK := validDNSIPv4(rec.IPv4)
		if !ipOK {
			return DNSFilterConfig{}, fmt.Errorf("invalid local DNS record IPv4 %q for %s", rec.IPv4, d)
		}
		if _, dup := seenLocal[d]; dup {
			continue
		}
		seenLocal[d] = struct{}{}
		locals = append(locals, LocalDNSRecord{Domain: d, IPv4: ip})
		if len(locals) >= maxLocalRecords {
			break
		}
	}
	sort.Slice(locals, func(i, j int) bool { return locals[i].Domain < locals[j].Domain })

	return DNSFilterConfig{
		Enabled:       cfg.Enabled,
		UpstreamMode:  mode,
		UpstreamURL:   upstreamURL,
		Categories:    cats,
		CustomBlock:   dedupeDomains(cfg.CustomBlock),
		CustomAllow:   dedupeDomains(cfg.CustomAllow),
		LocalRecords:  locals,
		AutoRouterLan: cfg.AutoRouterLan,
	}, nil
}

func compileDNSSnapshot(cfg DNSFilterConfig, fallbackServer, hotspotIP string, ipToMAC map[string]string) dnsFilterSnapshot {
	blockMap := make(map[string]string)
	for _, cat := range cfg.Categories {
		for _, d := range dnsCategoryDomains[cat] {
			blockMap[d] = cat
		}
	}
	for _, d := range cfg.CustomBlock {
		blockMap[d] = "custom"
	}
	allowMap := make(map[string]string, len(cfg.CustomAllow))
	for _, d := range cfg.CustomAllow {
		allowMap[d] = "allow"
	}
	localMap := make(map[string]net.IP, len(cfg.LocalRecords)+1)
	if cfg.AutoRouterLan && hotspotIP != "" {
		if ip := net.ParseIP(hotspotIP).To4(); ip != nil {
			localMap["router.lan"] = ip
		}
	}
	for _, rec := range cfg.LocalRecords {
		if ip := net.ParseIP(rec.IPv4).To4(); ip != nil {
			localMap[rec.Domain] = ip
		}
	}
	mode := cfg.UpstreamMode
	if mode == "" {
		mode = "udp"
	}
	target := strings.TrimSpace(cfg.UpstreamURL)
	if target == "" {
		switch mode {
		case "doh":
			target = "https://cloudflare-dns.com/dns-query"
		case "dot":
			if fallbackServer != "" {
				target = fallbackServer + ":853"
			} else {
				target = "1.1.1.1:853"
			}
		default:
			if fallbackServer != "" {
				target = fallbackServer
			} else {
				target = defaultDNSUpstream
			}
		}
	}
	macCopy := make(map[string]string, len(ipToMAC))
	for k, v := range ipToMAC {
		macCopy[k] = v
	}
	return dnsFilterSnapshot{
		enabled:        cfg.Enabled,
		upstreamMode:   mode,
		upstreamTarget: target,
		blockMap:       blockMap,
		allowMap:       allowMap,
		localMap:       localMap,
		ipToMAC:        macCopy,
		rulesCount:     len(blockMap) + len(localMap),
	}
}

func lookupInterfaceIndex(iface string) int {
	if iface == "" {
		return 0
	}
	ni, err := net.InterfaceByName(iface)
	if err != nil {
		return 0
	}
	return ni.Index
}

func (p *DNSProxy) lookupIfIndex(iface string) int {
	if p.ifaceIndexFn != nil {
		return p.ifaceIndexFn(iface)
	}
	return lookupInterfaceIndex(iface)
}

func (p *DNSProxy) listenPort() int {
	if p.port > 0 {
		return p.port
	}
	return localDNSPort
}

func (p *DNSProxy) Sync(cfg DNSFilterConfig, fallbackServer, hotspotIface, hotspotIP string, ipToMAC map[string]string) (running bool, rulesCount int, err error) {
	parsedIP := net.ParseIP(strings.TrimSpace(hotspotIP))
	bindIP := ""
	if parsedIP != nil {
		if v4 := parsedIP.To4(); v4 != nil {
			bindIP = v4.String()
		}
	}
	snap := compileDNSSnapshot(cfg, fallbackServer, bindIP, ipToMAC)
	p.mu.Lock()
	p.snap = snap
	if !cfg.Enabled || bindIP == "" {
		p.stopLocked()
		p.mu.Unlock()
		return false, snap.rulesCount, nil
	}
	bindIface := strings.TrimSpace(hotspotIface)
	curIfIndex := p.lookupIfIndex(bindIface)
	if !p.running || p.boundIP != bindIP || p.boundIface != bindIface || p.boundIfIndex != curIfIndex {
		p.stopLocked()
		if startErr := p.startLocked(bindIface, bindIP, curIfIndex); startErr != nil {
			p.mu.Unlock()
			return false, snap.rulesCount, startErr
		}
	}
	running = p.running
	p.mu.Unlock()
	return running, snap.rulesCount, nil
}

func (p *DNSProxy) UpdateClientMap(ipToMAC map[string]string) {
	p.mu.Lock()
	defer p.mu.Unlock()
	macCopy := make(map[string]string, len(ipToMAC))
	for k, v := range ipToMAC {
		macCopy[k] = v
	}
	p.snap.ipToMAC = macCopy
}

func (p *DNSProxy) Stop() {
	p.mu.Lock()
	defer p.mu.Unlock()
	p.stopLocked()
}

func (p *DNSProxy) startLocked(iface, bindIP string, ifIndex int) error {
	addr := net.JoinHostPort(bindIP, strconv.Itoa(p.listenPort()))
	lc := net.ListenConfig{Control: dnsSocketControl(iface)}
	pc, err := lc.ListenPacket(context.Background(), "udp4", addr)
	if err != nil {
		return fmt.Errorf("listen DNS UDP %s: %w", addr, err)
	}
	udpConn, ok := pc.(*net.UDPConn)
	if !ok {
		_ = pc.Close()
		return fmt.Errorf("unexpected packet conn type for %s", addr)
	}
	tcpLn, err := lc.Listen(context.Background(), "tcp4", addr)
	if err != nil {
		_ = udpConn.Close()
		return fmt.Errorf("listen DNS TCP %s: %w", addr, err)
	}
	p.udpConn = udpConn
	p.tcpLn = tcpLn
	p.boundIP = bindIP
	p.boundIface = iface
	p.boundIfIndex = ifIndex
	p.running = true

	go p.serveUDP(udpConn)
	go p.serveTCP(tcpLn)
	return nil
}

func (p *DNSProxy) stopLocked() {
	if p.udpConn != nil {
		_ = p.udpConn.Close()
		p.udpConn = nil
	}
	if p.tcpLn != nil {
		_ = p.tcpLn.Close()
		p.tcpLn = nil
	}
	p.boundIP = ""
	p.boundIface = ""
	p.boundIfIndex = 0
	p.running = false
}

func (p *DNSProxy) serveUDP(conn *net.UDPConn) {
	buf := make([]byte, 4096)
	for {
		n, remote, err := conn.ReadFromUDP(buf)
		if err != nil {
			return
		}
		req := make([]byte, n)
		copy(req, buf[:n])
		go func(payload []byte, peer *net.UDPAddr) {
			resp := p.handleQuery(payload, peer.IP.String())
			if len(resp) > 0 {
				_, _ = conn.WriteToUDP(resp, peer)
			}
		}(req, remote)
	}
}

func (p *DNSProxy) serveTCP(ln net.Listener) {
	for {
		conn, err := ln.Accept()
		if err != nil {
			return
		}
		go func(c net.Conn) {
			defer c.Close()
			_ = c.SetDeadline(time.Now().Add(5 * time.Second))
			var lenBuf [2]byte
			if _, err := io.ReadFull(c, lenBuf[:]); err != nil {
				return
			}
			msgLen := int(binary.BigEndian.Uint16(lenBuf[:]))
			if msgLen < 12 || msgLen > 65535 {
				return
			}
			req := make([]byte, msgLen)
			if _, err := io.ReadFull(c, req); err != nil {
				return
			}
			clientIP := ""
			if tcpAddr, ok := c.RemoteAddr().(*net.TCPAddr); ok {
				clientIP = tcpAddr.IP.String()
			}
			resp := p.handleQuery(req, clientIP)
			if len(resp) == 0 {
				return
			}
			var outLen [2]byte
			binary.BigEndian.PutUint16(outLen[:], uint16(len(resp)))
			_, _ = c.Write(outLen[:])
			_, _ = c.Write(resp)
		}(conn)
	}
}

func (p *DNSProxy) handleQuery(req []byte, clientIP string) []byte {
	start := time.Now()
	domain, qtype, _, qEnd, err := parseDNSQuestion(req)
	if err != nil {
		return nil
	}
	domainLower := strings.ToLower(strings.TrimSuffix(domain, "."))

	p.mu.RLock()
	snap := p.snap
	p.mu.RUnlock()
	clientMAC := snap.ipToMAC[clientIP]
	p.totalQ.Add(1)

	record := func(action, reason string) {
		p.recordQuery(DNSQueryEntry{
			TimestampMillis: time.Now().UnixMilli(),
			ClientIP:        clientIP,
			ClientMAC:       clientMAC,
			Domain:          domainLower,
			QType:           qtypeName(qtype),
			Action:          action,
			Reason:          reason,
			LatencyMs:       time.Since(start).Milliseconds(),
		})
	}

	// 1) Local *.lan / custom records
	if ip, ok := snap.localMap[domainLower]; ok {
		p.localQ.Add(1)
		record("local", ip.String())
		if qtype == 1 { // A
			return buildDNSAResponse(req, qEnd, ip, 60)
		}
		return buildDNSEmptyResponse(req, qEnd, 0) // NOERROR
	}

	// 2) Allowlist check
	_, allowed := matchesDomainMap(domainLower, snap.allowMap)

	// 3) Blocklist check
	if !allowed {
		if reason, blocked := matchesDomainMap(domainLower, snap.blockMap); blocked {
			p.blockedQ.Add(1)
			record("blocked", reason)
			switch qtype {
			case 1: // A -> 0.0.0.0
				return buildDNSAResponse(req, qEnd, net.IPv4zero, 60)
			case 28: // AAAA -> ::
				return buildDNSAAAAResponse(req, qEnd, net.IPv6zero, 60)
			default: // NXDOMAIN
				return buildDNSEmptyResponse(req, qEnd, 3)
			}
		}
	}

	// 4) Cache lookup
	cacheKey := fmt.Sprintf("%s|%d", domainLower, qtype)
	if cached := p.getCache(cacheKey); len(cached) >= 12 {
		out := make([]byte, len(cached))
		copy(out, cached)
		out[0], out[1] = req[0], req[1]
		p.cachedQ.Add(1)
		record("cached", "")
		return out
	}

	// 5) Upstream resolution (UDP / DoT / DoH)
	resp, fwdErr := p.forwardUpstream(req, snap.upstreamMode, snap.upstreamTarget)
	if fwdErr != nil || len(resp) < 12 {
		reason := "timeout"
		if fwdErr != nil {
			reason = fwdErr.Error()
		}
		record("error", reason)
		return buildDNSEmptyResponse(req, qEnd, 2) // SERVFAIL
	}
	p.putCache(cacheKey, resp)
	record("allowed", snap.upstreamMode)
	return resp
}

func (p *DNSProxy) forwardUpstream(req []byte, mode, target string) ([]byte, error) {
	switch mode {
	case "doh":
		return p.forwardDoH(req, target)
	case "dot":
		return p.forwardDoT(req, target)
	default:
		return p.forwardUDP(req, target)
	}
}

func (p *DNSProxy) forwardUDP(req []byte, target string) ([]byte, error) {
	addr := target
	if _, _, err := net.SplitHostPort(addr); err != nil {
		addr = net.JoinHostPort(addr, "53")
	}
	conn, err := net.DialTimeout("udp", addr, 3*time.Second)
	if err != nil {
		return nil, err
	}
	defer conn.Close()
	_ = conn.SetDeadline(time.Now().Add(3 * time.Second))
	if _, err := conn.Write(req); err != nil {
		return nil, err
	}
	buf := make([]byte, 4096)
	n, err := conn.Read(buf)
	if err != nil {
		return nil, err
	}
	resp := buf[:n]
	// Truncated (TC bit) ise TCP ile tekrar dene.
	if n >= 3 && (resp[2]&0x02) != 0 {
		tcpAddr := addr
		if tc, err := net.DialTimeout("tcp", tcpAddr, 3*time.Second); err == nil {
			defer tc.Close()
			_ = tc.SetDeadline(time.Now().Add(3 * time.Second))
			var lb [2]byte
			binary.BigEndian.PutUint16(lb[:], uint16(len(req)))
			if _, err := tc.Write(lb[:]); err == nil {
				if _, err := tc.Write(req); err == nil {
					if _, err := io.ReadFull(tc, lb[:]); err == nil {
						ml := int(binary.BigEndian.Uint16(lb[:]))
						if ml >= 12 && ml <= 65535 {
							out := make([]byte, ml)
							if _, err := io.ReadFull(tc, out); err == nil {
								return out, nil
							}
						}
					}
				}
			}
		}
	}
	out := make([]byte, n)
	copy(out, resp)
	return out, nil
}

func (p *DNSProxy) forwardDoT(req []byte, target string) ([]byte, error) {
	dialAddr := target
	serverName := ""
	if hostPart, sniPart, hasAt := strings.Cut(target, "@"); hasAt {
		dialAddr = hostPart
		serverName = strings.TrimSpace(sniPart)
	}
	host, port, err := net.SplitHostPort(dialAddr)
	if err != nil {
		host = dialAddr
		port = "853"
		dialAddr = net.JoinHostPort(host, port)
	}
	if serverName == "" {
		if mapped, ok := dotSNIByIP[host]; ok {
			serverName = mapped
		} else {
			serverName = host
		}
	}
	dialer := &net.Dialer{Timeout: 3 * time.Second}
	conn, err := tls.DialWithDialer(dialer, "tcp", dialAddr, &tls.Config{
		RootCAs:    p.rootCAs,
		ServerName: serverName,
		MinVersion: tls.VersionTLS12,
	})
	if err != nil {
		return nil, err
	}
	defer conn.Close()
	_ = conn.SetDeadline(time.Now().Add(4 * time.Second))
	var lb [2]byte
	binary.BigEndian.PutUint16(lb[:], uint16(len(req)))
	if _, err := conn.Write(lb[:]); err != nil {
		return nil, err
	}
	if _, err := conn.Write(req); err != nil {
		return nil, err
	}
	if _, err := io.ReadFull(conn, lb[:]); err != nil {
		return nil, err
	}
	ml := int(binary.BigEndian.Uint16(lb[:]))
	if ml < 12 || ml > 65535 {
		return nil, fmt.Errorf("invalid DoT response length %d", ml)
	}
	out := make([]byte, ml)
	if _, err := io.ReadFull(conn, out); err != nil {
		return nil, err
	}
	return out, nil
}

func (p *DNSProxy) forwardDoH(req []byte, endpoint string) ([]byte, error) {
	httpReq, err := http.NewRequest(http.MethodPost, endpoint, bytes.NewReader(req))
	if err != nil {
		return nil, err
	}
	httpReq.Header.Set("Content-Type", "application/dns-message")
	httpReq.Header.Set("Accept", "application/dns-message")
	resp, err := p.httpCli.Do(httpReq)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return nil, fmt.Errorf("DoH HTTP %d", resp.StatusCode)
	}
	body, err := io.ReadAll(io.LimitReader(resp.Body, 65536))
	if err != nil {
		return nil, err
	}
	return body, nil
}

func (p *DNSProxy) getCache(key string) []byte {
	p.cacheMu.Lock()
	defer p.cacheMu.Unlock()
	entry, ok := p.cache[key]
	if !ok {
		return nil
	}
	if time.Now().After(entry.expiresAt) {
		delete(p.cache, key)
		return nil
	}
	return entry.resp
}

func (p *DNSProxy) putCache(key string, resp []byte) {
	if len(resp) < 12 {
		return
	}
	// Cache only NOERROR (rcode == 0) responses.
	if (resp[3] & 0x0F) != 0 {
		return
	}
	p.cacheMu.Lock()
	defer p.cacheMu.Unlock()
	if len(p.cache) >= maxDNSCacheEntries {
		now := time.Now()
		for k, v := range p.cache {
			if now.After(v.expiresAt) {
				delete(p.cache, k)
			}
		}
		if len(p.cache) >= maxDNSCacheEntries {
			for k := range p.cache {
				delete(p.cache, k)
				break
			}
		}
	}
	saved := make([]byte, len(resp))
	copy(saved, resp)
	p.cache[key] = dnsCacheEntry{resp: saved, expiresAt: time.Now().Add(dnsCacheTTL)}
}

func (p *DNSProxy) recordQuery(entry DNSQueryEntry) {
	p.logMu.Lock()
	defer p.logMu.Unlock()
	p.logs = append([]DNSQueryEntry{entry}, p.logs...)
	if len(p.logs) > maxDNSQueryLog {
		p.logs = p.logs[:maxDNSQueryLog]
	}
}

func (p *DNSProxy) SnapshotQueries() DNSQueriesResponse {
	p.mu.RLock()
	running := p.running
	mode := p.snap.upstreamMode
	target := p.snap.upstreamTarget
	rulesCount := p.snap.rulesCount
	p.mu.RUnlock()

	p.logMu.Lock()
	entries := make([]DNSQueryEntry, len(p.logs))
	copy(entries, p.logs)
	p.logMu.Unlock()

	return DNSQueriesResponse{
		OK:             true,
		Running:        running,
		ListenPort:     localDNSPort,
		UpstreamMode:   mode,
		UpstreamTarget: target,
		TotalQueries:   p.totalQ.Load(),
		BlockedQueries: p.blockedQ.Load(),
		LocalQueries:   p.localQ.Load(),
		CachedQueries:  p.cachedQ.Load(),
		RulesCount:     rulesCount,
		Entries:        entries,
	}
}

func (p *DNSProxy) ClearQueries() {
	p.logMu.Lock()
	p.logs = nil
	p.logMu.Unlock()
	p.totalQ.Store(0)
	p.blockedQ.Store(0)
	p.localQ.Store(0)
	p.cachedQ.Store(0)
	p.cacheMu.Lock()
	p.cache = make(map[string]dnsCacheEntry)
	p.cacheMu.Unlock()
}

// matchesDomainMap performs exact and parent-domain (suffix) matching.
func matchesDomainMap(domain string, set map[string]string) (string, bool) {
	cur := strings.ToLower(strings.TrimSuffix(domain, "."))
	for cur != "" {
		if reason, ok := set[cur]; ok {
			return reason, true
		}
		idx := strings.IndexByte(cur, '.')
		if idx < 0 {
			break
		}
		cur = cur[idx+1:]
	}
	return "", false
}

// parseDNSQuestion parses the first question section of an RFC 1035 query packet.
func parseDNSQuestion(msg []byte) (qname string, qtype uint16, qclass uint16, questionEnd int, err error) {
	if len(msg) < 17 {
		return "", 0, 0, 0, fmt.Errorf("short DNS packet")
	}
	qdcount := binary.BigEndian.Uint16(msg[4:6])
	if qdcount == 0 {
		return "", 0, 0, 0, fmt.Errorf("no DNS questions")
	}
	offset := 12
	var labels []string
	for {
		if offset >= len(msg) {
			return "", 0, 0, 0, fmt.Errorf("truncated qname")
		}
		length := int(msg[offset])
		offset++
		if length == 0 {
			break
		}
		if (length & 0xC0) != 0 {
			return "", 0, 0, 0, fmt.Errorf("compressed qname unsupported")
		}
		if offset+length > len(msg) {
			return "", 0, 0, 0, fmt.Errorf("truncated label")
		}
		labels = append(labels, string(msg[offset:offset+length]))
		offset += length
	}
	if offset+4 > len(msg) {
		return "", 0, 0, 0, fmt.Errorf("truncated qtype/qclass")
	}
	qtype = binary.BigEndian.Uint16(msg[offset : offset+2])
	qclass = binary.BigEndian.Uint16(msg[offset+2 : offset+4])
	return strings.Join(labels, "."), qtype, qclass, offset + 4, nil
}

func buildDNSHeader(req []byte, rcode uint8, ancount uint16) []byte {
	hdr := make([]byte, 12)
	hdr[0], hdr[1] = req[0], req[1]
	// QR=1, RD mirrored
	hdr[2] = 0x80 | (req[2] & 0x01)
	// RA=1, RCODE
	hdr[3] = 0x80 | (rcode & 0x0F)
	binary.BigEndian.PutUint16(hdr[4:6], 1)       // QDCOUNT=1
	binary.BigEndian.PutUint16(hdr[6:8], ancount) // ANCOUNT
	return hdr
}

func buildDNSAResponse(req []byte, qEnd int, ip net.IP, ttl uint32) []byte {
	v4 := ip.To4()
	if v4 == nil {
		return buildDNSEmptyResponse(req, qEnd, 0)
	}
	hdr := buildDNSHeader(req, 0, 1)
	ans := make([]byte, 16)
	binary.BigEndian.PutUint16(ans[0:2], 0xC00C) // pointer to question name
	binary.BigEndian.PutUint16(ans[2:4], 1)      // TYPE A
	binary.BigEndian.PutUint16(ans[4:6], 1)      // CLASS IN
	binary.BigEndian.PutUint32(ans[6:10], ttl)
	binary.BigEndian.PutUint16(ans[10:12], 4)
	copy(ans[12:16], v4)
	out := make([]byte, 0, len(hdr)+(qEnd-12)+len(ans))
	out = append(out, hdr...)
	out = append(out, req[12:qEnd]...)
	out = append(out, ans...)
	return out
}

func buildDNSAAAAResponse(req []byte, qEnd int, ip net.IP, ttl uint32) []byte {
	v6 := ip.To16()
	if v6 == nil {
		return buildDNSEmptyResponse(req, qEnd, 0)
	}
	hdr := buildDNSHeader(req, 0, 1)
	ans := make([]byte, 28)
	binary.BigEndian.PutUint16(ans[0:2], 0xC00C)
	binary.BigEndian.PutUint16(ans[2:4], 28) // TYPE AAAA
	binary.BigEndian.PutUint16(ans[4:6], 1)  // CLASS IN
	binary.BigEndian.PutUint32(ans[6:10], ttl)
	binary.BigEndian.PutUint16(ans[10:12], 16)
	copy(ans[12:28], v6)
	out := make([]byte, 0, len(hdr)+(qEnd-12)+len(ans))
	out = append(out, hdr...)
	out = append(out, req[12:qEnd]...)
	out = append(out, ans...)
	return out
}

func buildDNSEmptyResponse(req []byte, qEnd int, rcode uint8) []byte {
	hdr := buildDNSHeader(req, rcode, 0)
	out := make([]byte, 0, len(hdr)+(qEnd-12))
	out = append(out, hdr...)
	out = append(out, req[12:qEnd]...)
	return out
}

func qtypeName(qtype uint16) string {
	switch qtype {
	case 1:
		return "A"
	case 2:
		return "NS"
	case 5:
		return "CNAME"
	case 12:
		return "PTR"
	case 15:
		return "MX"
	case 16:
		return "TXT"
	case 28:
		return "AAAA"
	case 33:
		return "SRV"
	case 64:
		return "SVCB"
	case 65:
		return "HTTPS"
	default:
		return fmt.Sprintf("T%d", qtype)
	}
}

func writeJSONRaw(w http.ResponseWriter, code int, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(v)
}
