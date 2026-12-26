package main

import (
	"context"
	"encoding/binary"
	"encoding/json"
	"net"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"testing"
	"time"
)

func buildTestDNSQuery(id uint16, domain string, qtype uint16) []byte {
	msg := make([]byte, 12)
	binary.BigEndian.PutUint16(msg[0:2], id)
	msg[2] = 0x01 // RD=1
	binary.BigEndian.PutUint16(msg[4:6], 1)
	for _, label := range strings.Split(domain, ".") {
		msg = append(msg, byte(len(label)))
		msg = append(msg, label...)
	}
	msg = append(msg, 0x00)
	var qt [4]byte
	binary.BigEndian.PutUint16(qt[0:2], qtype)
	binary.BigEndian.PutUint16(qt[2:4], 1) // IN
	msg = append(msg, qt[:]...)
	return msg
}

func TestDNSProxyParseAndSynthesize(t *testing.T) {
	req := buildTestDNSQuery(0x1234, "ads.doubleclick.net", 1)
	qname, qtype, qclass, qEnd, err := parseDNSQuestion(req)
	if err != nil {
		t.Fatalf("parseDNSQuestion failed: %v", err)
	}
	if qname != "ads.doubleclick.net" || qtype != 1 || qclass != 1 {
		t.Fatalf("unexpected question: %s %d %d", qname, qtype, qclass)
	}

	respA := buildDNSAResponse(req, qEnd, net.IPv4zero, 60)
	if binary.BigEndian.Uint16(respA[0:2]) != 0x1234 || binary.BigEndian.Uint16(respA[6:8]) != 1 {
		t.Fatalf("unexpected A response header")
	}
	if !net.IP(respA[len(respA)-4:]).Equal(net.IPv4zero) {
		t.Fatalf("expected 0.0.0.0 answer IP")
	}

	reqV6 := buildTestDNSQuery(0x5678, "doubleclick.net", 28)
	_, _, _, qEndV6, _ := parseDNSQuestion(reqV6)
	respV6 := buildDNSAAAAResponse(reqV6, qEndV6, net.IPv6zero, 60)
	if binary.BigEndian.Uint16(respV6[6:8]) != 1 || !net.IP(respV6[len(respV6)-16:]).Equal(net.IPv6zero) {
		t.Fatalf("expected :: AAAA answer")
	}
}

func TestDNSProxyBlockingAllowAndLocal(t *testing.T) {
	p := newDNSProxy(t.TempDir())
	cfg, err := normalizeDNSFilterConfig(DNSFilterConfig{
		Enabled:       true,
		UpstreamMode:  "udp",
		Categories:    []string{"ads", "malware"},
		CustomAllow:   []string{"allowed.doubleclick.net"},
		CustomBlock:   []string{"evil.example"},
		LocalRecords:  []LocalDNSRecord{{Domain: "nas.lan", IPv4: "10.65.176.50"}},
		AutoRouterLan: true,
	})
	if err != nil {
		t.Fatalf("normalize failed: %v", err)
	}
	p.snap = compileDNSSnapshot(cfg, "1.1.1.1", "10.65.176.16", map[string]string{"10.65.176.121": "aa:bb:cc:dd:ee:ff"})

	// 1) router.lan -> 10.65.176.16
	rLocal := p.handleQuery(buildTestDNSQuery(1, "router.lan", 1), "10.65.176.121")
	if !net.IP(rLocal[len(rLocal)-4:]).Equal(net.ParseIP("10.65.176.16").To4()) {
		t.Fatalf("router.lan did not resolve to hotspot IP")
	}

	// 2) nas.lan -> 10.65.176.50
	rNas := p.handleQuery(buildTestDNSQuery(2, "nas.lan", 1), "10.65.176.121")
	if !net.IP(rNas[len(rNas)-4:]).Equal(net.ParseIP("10.65.176.50").To4()) {
		t.Fatalf("nas.lan did not resolve to custom local IP")
	}

	// 3) subdomain of ads category blocked
	rAd := p.handleQuery(buildTestDNSQuery(3, "sub.doubleclick.net", 1), "10.65.176.121")
	if !net.IP(rAd[len(rAd)-4:]).Equal(net.IPv4zero) {
		t.Fatalf("sub.doubleclick.net should be blocked to 0.0.0.0")
	}

	// 4) custom blocklist blocked
	rCustom := p.handleQuery(buildTestDNSQuery(4, "evil.example", 1), "10.65.176.121")
	if !net.IP(rCustom[len(rCustom)-4:]).Equal(net.IPv4zero) {
		t.Fatalf("evil.example should be blocked to 0.0.0.0")
	}

	// 5) allowlist overrides category blocklist
	if _, blocked := matchesDomainMap("allowed.doubleclick.net", p.snap.allowMap); !blocked {
		t.Fatalf("allowed.doubleclick.net should match allowMap")
	}

	snap := p.SnapshotQueries()
	if snap.TotalQueries != 4 || snap.BlockedQueries != 2 || snap.LocalQueries != 2 || len(snap.Entries) != 4 {
		t.Fatalf("unexpected query counters: %+v", snap)
	}
	if snap.Entries[0].ClientMAC != "aa:bb:cc:dd:ee:ff" {
		t.Fatalf("expected client MAC in query log, got %+v", snap.Entries[0])
	}
}

func TestSyncNetworkPolicyDNSFilterRedirectAndInputGuard(t *testing.T) {
	base := t.TempDir()
	cfg := NetworkConfig{
		DNS: DNSConfig{
			Enabled: true,
			Server:  "1.1.1.1",
			Enforce: true,
			Filter: DNSFilterConfig{
				Enabled:       true,
				UpstreamMode:  "doh",
				UpstreamURL:   "https://cloudflare-dns.com/dns-query",
				Categories:    []string{"ads"},
				AutoRouterLan: true,
			},
		},
		Firewall: FirewallConfig{
			BlockRouterAccess: true,
			AllowWebPanel:     true,
			WebPanelPort:      8080,
		},
	}
	data, _ := json.Marshal(cfg)
	if err := atomicWrite(filepath.Join(base, "network.json"), string(data)+"\n", 0600); err != nil {
		t.Fatal(err)
	}

	runner := newStatefulNetRunner("50: ap0    inet 10.65.176.16/24 brd 10.65.176.255 scope global ap0")
	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.dnsProxy = nil // when dnsProxy is inactive, PR_DNS must fall back to upstream DNAT instead of blackholing to :5354
	engine.syncNetworkPolicy(context.Background(), "ap0")

	dnsRules := strings.Join(runner.tables["iptables:nat"][dnsNATChain], "\n")
	if strings.Contains(dnsRules, "--to-ports 5354") {
		t.Fatalf("must not redirect to :5354 when dnsProxy is inactive, got: %s", dnsRules)
	}
	if !strings.Contains(dnsRules, "-j DNAT --to-destination 1.1.1.1:53") {
		t.Fatalf("expected fallback DNAT to 1.1.1.1:53 when dnsProxy is inactive, got: %s", dnsRules)
	}
	inputRules := strings.Join(runner.tables["iptables:filter"][lanInputChain], "\n")
	if strings.Contains(inputRules, "--dport 5354 -j ACCEPT") {
		t.Fatalf("must not open port 5354 in PR_LAN_INPUT when dnsProxy is inactive, got: %s", inputRules)
	}
	rawStatus, err := os.ReadFile(filepath.Join(base, "network.status.json"))
	if err != nil {
		t.Fatal(err)
	}
	var st networkRuntimeStatus
	if err := json.Unmarshal(rawStatus, &st); err != nil {
		t.Fatal(err)
	}
	if !st.DNSApplied || !st.DNSEnforceApplied || !st.RouterGuardApplied || st.DNSFilterActive || !strings.Contains(st.LastError, "DNSProxy: inactive") {
		t.Fatalf("unexpected network status: %+v", st)
	}
}

func TestSyncNetworkPolicyAdBlockFallbackWithoutCustomDNS(t *testing.T) {
	base := t.TempDir()
	cfg := NetworkConfig{
		DNS: DNSConfig{
			Enabled: false,
			Server:  "",
			Filter: DNSFilterConfig{
				Enabled:       true,
				UpstreamMode:  "doh",
				UpstreamURL:   "https://cloudflare-dns.com/dns-query",
				Categories:    []string{"ads"},
				AutoRouterLan: true,
			},
		},
	}
	data, _ := json.Marshal(cfg)
	if err := atomicWrite(filepath.Join(base, "network.json"), string(data)+"\n", 0600); err != nil {
		t.Fatal(err)
	}
	runner := newStatefulNetRunner("50: ap0    inet 10.65.176.16/24 brd 10.65.176.255 scope global ap0")
	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.dnsProxy = nil
	engine.syncNetworkPolicy(context.Background(), "ap0")

	dnsRules := strings.Join(runner.tables["iptables:nat"][dnsNATChain], "\n")
	if !strings.Contains(dnsRules, "-j DNAT --to-destination 1.1.1.1:53") {
		t.Fatalf("expected AdBlock fallback DNAT to 1.1.1.1:53, got: %s", dnsRules)
	}
	rawStatus, err := os.ReadFile(filepath.Join(base, "network.status.json"))
	if err != nil {
		t.Fatal(err)
	}
	var st networkRuntimeStatus
	if err := json.Unmarshal(rawStatus, &st); err != nil {
		t.Fatal(err)
	}
	if !st.DNSApplied || st.DNSFilterActive || !strings.Contains(st.LastError, "DNSProxy: inactive") {
		t.Fatalf("unexpected AdBlock fallback status: %+v", st)
	}
}

func TestDNSProxySyncBindsSpecificIPAndAnswersUDP(t *testing.T) {
	probe, err := net.ListenPacket("udp4", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	port := probe.LocalAddr().(*net.UDPAddr).Port
	_ = probe.Close()

	p := newDNSProxy(t.TempDir())
	p.port = port
	defer p.Stop()

	cfg, err := normalizeDNSFilterConfig(DNSFilterConfig{
		Enabled:       true,
		UpstreamMode:  "udp",
		CustomBlock:   []string{"ads.example.test"},
		AutoRouterLan: true,
	})
	if err != nil {
		t.Fatal(err)
	}

	// Empty hotspotIP must NOT bind 0.0.0.0.
	running, _, err := p.Sync(cfg, "1.1.1.1", "ap0", "", nil, nil, nil)
	if err != nil || running {
		t.Fatalf("expected dnsProxy not to run without hotspotIP: running=%v err=%v", running, err)
	}

	// Valid hotspotIP binds strictly to that IP and answers UDP queries.
	running, _, err = p.Sync(cfg, "1.1.1.1", "lo", "127.0.0.1", map[string]string{"127.0.0.1": "aa:bb:cc:dd:ee:ff"}, nil, nil)
	if err != nil || !running {
		t.Fatalf("expected dnsProxy running on 127.0.0.1:%d: running=%v err=%v", port, running, err)
	}
	if got := p.udpConn.LocalAddr().String(); got != net.JoinHostPort("127.0.0.1", strconv.Itoa(port)) {
		t.Fatalf("expected strict IP bind, got %s", got)
	}

	conn, err := net.DialTimeout("udp4", net.JoinHostPort("127.0.0.1", strconv.Itoa(port)), 2*time.Second)
	if err != nil {
		t.Fatal(err)
	}
	defer conn.Close()
	_ = conn.SetDeadline(time.Now().Add(2 * time.Second))

	if _, err := conn.Write(buildTestDNSQuery(0x2222, "router.lan", 1)); err != nil {
		t.Fatal(err)
	}
	buf := make([]byte, 512)
	n, err := conn.Read(buf)
	if err != nil {
		t.Fatal(err)
	}
	if !net.IP(buf[n-4 : n]).Equal(net.ParseIP("127.0.0.1").To4()) {
		t.Fatalf("router.lan expected 127.0.0.1, got %v", net.IP(buf[n-4:n]))
	}

	if _, err := conn.Write(buildTestDNSQuery(0x3333, "ads.example.test", 1)); err != nil {
		t.Fatal(err)
	}
	n, err = conn.Read(buf)
	if err != nil {
		t.Fatal(err)
	}
	if !net.IP(buf[n-4 : n]).Equal(net.IPv4zero) {
		t.Fatalf("ads.example.test expected 0.0.0.0, got %v", net.IP(buf[n-4:n]))
	}
}

func TestDNSProxyRebindsOnIfIndexChange(t *testing.T) {
	probe, err := net.ListenPacket("udp4", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	port := probe.LocalAddr().(*net.UDPAddr).Port
	_ = probe.Close()

	curIdx := 10
	p := newDNSProxy(t.TempDir())
	p.port = port
	p.ifaceIndexFn = func(string) int { return curIdx }
	defer p.Stop()

	cfg, err := normalizeDNSFilterConfig(DNSFilterConfig{
		Enabled:       true,
		UpstreamMode:  "udp",
		AutoRouterLan: true,
	})
	if err != nil {
		t.Fatal(err)
	}
	running, _, err := p.Sync(cfg, "1.1.1.1", "lo", "127.0.0.1", nil, nil, nil)
	if err != nil || !running {
		t.Fatalf("initial sync failed: running=%v err=%v", running, err)
	}
	firstConn := p.udpConn
	firstLn := p.tcpLn

	// Same interface name and IP, unchanged ifindex -> reuse sockets.
	if _, _, err := p.Sync(cfg, "1.1.1.1", "lo", "127.0.0.1", nil, nil, nil); err != nil {
		t.Fatal(err)
	}
	if p.udpConn != firstConn || p.tcpLn != firstLn {
		t.Fatal("expected sockets to be reused when ifindex is unchanged")
	}

	// Same interface name and IP, NEW ifindex -> must rebind both sockets.
	curIdx = 11
	if _, _, err := p.Sync(cfg, "1.1.1.1", "lo", "127.0.0.1", nil, nil, nil); err != nil {
		t.Fatal(err)
	}
	if p.udpConn == firstConn || p.tcpLn == firstLn || p.boundIfIndex != 11 {
		t.Fatalf("expected rebind on ifindex change: sameUDP=%v sameTCP=%v boundIdx=%d", p.udpConn == firstConn, p.tcpLn == firstLn, p.boundIfIndex)
	}
}
