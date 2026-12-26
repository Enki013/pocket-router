package main

import (
	"context"
	"crypto/x509"
	"encoding/json"
	"encoding/pem"
	"io"
	"net"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

type fakeDHCPPacketConn struct {
	closed chan struct{}
}

func newFakeDHCPPacketConn() *fakeDHCPPacketConn {
	return &fakeDHCPPacketConn{closed: make(chan struct{})}
}

func (f *fakeDHCPPacketConn) ReadDHCP(_ []byte) ([]byte, *net.UDPAddr, error) {
	<-f.closed
	return nil, nil, io.EOF
}

func (f *fakeDHCPPacketConn) WriteLoopback(_ []byte, _ *net.UDPAddr) error {
	return nil
}

func (f *fakeDHCPPacketConn) Close() error {
	select {
	case <-f.closed:
	default:
		close(f.closed)
	}
	return nil
}

type customSubnetRunner struct {
	*statefulNetRunner
	ipRuleOut       string
	ipNeighOut      string
	addrReplaceCmds []string
	routeTable      map[string]string
}

func (r *customSubnetRunner) Run(ctx context.Context, name string, args ...string) (string, error) {
	if name == "ip" {
		if len(args) >= 3 && args[0] == "-4" && args[1] == "rule" {
			return r.ipRuleOut, nil
		}
		if len(args) >= 3 && args[0] == "-4" && args[1] == "neigh" {
			return r.ipNeighOut, nil
		}
		if len(args) >= 5 && args[0] == "-4" && args[1] == "addr" && args[2] == "replace" {
			r.addrReplaceCmds = append(r.addrReplaceCmds, strings.Join(args, " "))
			return "", nil
		}
		if len(args) >= 5 && args[1] == "route" && args[2] == "replace" {
			for i := 0; i+1 < len(args); i++ {
				if args[i] == "table" {
					if r.routeTable == nil {
						r.routeTable = map[string]string{}
					}
					r.routeTable[args[i+1]] = strings.Join(args[3:], " ")
					break
				}
			}
			return "", nil
		}
	}
	if name == "iptables" && len(args) >= 4 && args[0] == "-t" && args[2] == "-S" && args[3] == "POSTROUTING" {
		tbl := r.ensureTable(name, args[1])
		return strings.Join(tbl["POSTROUTING"], "\n"), nil
	}
	return r.statefulNetRunner.Run(ctx, name, args...)
}

func TestCustomSubnetAdBlockDNATAndDHCPNAT(t *testing.T) {
	base := t.TempDir()
	cfg := NetworkConfig{
		DNS: DNSConfig{
			Enabled: false,
			Enforce: true,
			Filter: DNSFilterConfig{
				Enabled:       true,
				UpstreamMode:  "udp",
				Categories:    []string{"ads"},
				AutoRouterLan: true,
			},
		},
		DHCP: DHCPConfig{
			Enabled:      true,
			Mode:         "full",
			CustomSubnet: "192.168.50.1/24",
			LeaseSeconds: 3600,
		},
		Firewall: FirewallConfig{
			ClientIsolation: true,
		},
		Portal: PortalConfig{
			Enabled: true,
			Mode:    "clickthrough",
		},
		StaticRoutes: []StaticRouteRule{
			{Enabled: true, Destination: "198.51.100.0/24", Gateway: "192.168.50.254"},
		},
	}
	data, _ := json.Marshal(cfg)
	if err := atomicWrite(filepath.Join(base, "network.json"), string(data)+"\n", 0600); err != nil {
		t.Fatal(err)
	}

	runner := &customSubnetRunner{
		statefulNetRunner: newStatefulNetRunner("50: ap0    inet 10.65.176.16/24 brd 10.65.176.255 scope global ap0"),
		ipRuleOut:         "21000:\tfrom all iif ap0 lookup ccmni1\n",
		routeTable:        map[string]string{},
	}
	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.dnsProxy = nil
	engine.dhcpServer = nil
	engine.portalServer = nil

	engine.syncNetworkPolicy(context.Background(), "ap0")

	snap := compileDNSSnapshot(cfg.DNS.Filter, cfg.DNS.Server, "192.168.50.1", nil)
	if got := snap.localMap["router.lan"]; got == nil || got.String() != "192.168.50.1" {
		t.Fatalf("expected router.lan -> 192.168.50.1, got %v", got)
	}
	if got := engine.getActiveCustomGatewayIP(); got != "192.168.50.1" {
		t.Fatalf("expected activeCustomGatewayIP=192.168.50.1, got %q", got)
	}
	if !strings.Contains(strings.Join(runner.tables["iptables:nat"][dhcpPostNATChain], "\n"), "-s 192.168.50.0/24 -o ccmni1 -j MASQUERADE") {
		t.Fatalf("expected PR_DHCP_NAT masquerade for 192.168.50.0/24 via ccmni1, got: %v", runner.tables["iptables:nat"][dhcpPostNATChain])
	}
	fwRules := strings.Join(runner.tables["iptables:filter"][lanForwardChain], "\n")
	if !strings.Contains(fwRules, "-d 192.168.50.0/24 -j DROP") || !strings.Contains(fwRules, "-d 10.65.176.0/24 -j DROP") {
		t.Fatalf("expected client isolation to drop both custom and primary subnets, got:\n%s", fwRules)
	}
	if got := runner.routeTable["192"]; !strings.Contains(got, "198.51.100.0/24 via 192.168.50.254 dev ap0") {
		t.Fatalf("expected static route via custom LAN gateway to infer dev ap0, got: %q", got)
	}
}

func TestCustomSubnetDefaultDNSBridge(t *testing.T) {
	base := t.TempDir()
	cfg := NetworkConfig{
		DNS: DNSConfig{
			Enabled: false,
			Filter:  DNSFilterConfig{Enabled: false},
		},
		DHCP: DHCPConfig{
			Enabled:      true,
			Mode:         "full",
			CustomSubnet: "192.168.50.1/24",
			LeaseSeconds: 3600,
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
	engine.dhcpServer = nil

	engine.syncNetworkPolicy(context.Background(), "ap0")

	dnsRules := strings.Join(runner.tables["iptables:nat"][dnsNATChain], "\n")
	if !strings.Contains(dnsRules, "-d 192.168.50.1 -p udp --dport 53 -j DNAT --to-destination 10.65.176.16:53") {
		t.Fatalf("expected UDP DNS bridge from custom gateway to primaryIP:53, got:\n%s", dnsRules)
	}
	if !strings.Contains(dnsRules, "-d 192.168.50.1 -p tcp --dport 53 -j DNAT --to-destination 10.65.176.16:53") {
		t.Fatalf("expected TCP DNS bridge from custom gateway to primaryIP:53, got:\n%s", dnsRules)
	}
}

func TestCustomSubnetPortalNATBypassesBothAndUsesDNAT(t *testing.T) {
	nat := buildPortalNATRules("192.168.50.1", []string{"10.65.176.16"}, []string{"aa:bb:cc:dd:ee:01"})
	joined := make([]string, len(nat))
	for i, r := range nat {
		joined[i] = strings.Join(r, " ")
	}
	all := strings.Join(joined, "\n")
	if !strings.Contains(all, "-d 192.168.50.1 -j RETURN") {
		t.Fatalf("expected bypass for custom gateway IP, got:\n%s", all)
	}
	if !strings.Contains(all, "-d 10.65.176.16 -j RETURN") {
		t.Fatalf("expected bypass for primary IP, got:\n%s", all)
	}
	if !strings.Contains(all, "-p tcp --dport 80 -j DNAT --to-destination 192.168.50.1:8088") {
		t.Fatalf("expected DNAT to effective gateway:8088, got:\n%s", all)
	}
}

func TestWebPanelMultiEndpointPeerAuthAndTLSSANs(t *testing.T) {
	eps := []hotspotLanEndpoint{
		{InterfaceName: "ap0", IPAddress: "192.168.50.1", PrefixLength: 24},
		{InterfaceName: "ap0", IPAddress: "10.65.176.16", PrefixLength: 24},
	}
	if !isAllowedLanPeerEndpoints("192.168.50.25:51234", eps) {
		t.Fatal("expected custom subnet peer to be allowed")
	}
	if !isAllowedLanPeerEndpoints("10.65.176.42:51234", eps) {
		t.Fatal("expected primary subnet peer to be allowed")
	}
	if !isAllowedLanPeerEndpoints("127.0.0.1:51234", eps) {
		t.Fatal("expected loopback peer to be allowed")
	}
	if isAllowedLanPeerEndpoints("203.0.113.5:51234", eps) {
		t.Fatal("expected external peer to be denied")
	}

	dir := t.TempDir()
	bundle, err := loadOrCreateWebPanelTLS(dir, []string{"192.168.50.1", "10.65.176.16"}, false)
	if err != nil {
		t.Fatalf("loadOrCreateWebPanelTLS: %v", err)
	}
	if !bundle.ipSet["192.168.50.1"] || !bundle.ipSet["10.65.176.16"] {
		t.Fatalf("expected cert SANs for both IPs, got ipSet=%v", bundle.ipSet)
	}
	block, _ := pem.Decode(bundle.certPEM)
	if block == nil {
		t.Fatal("failed to decode cert PEM")
	}
	cert, err := x509.ParseCertificate(block.Bytes)
	if err != nil {
		t.Fatal(err)
	}
	hasRouterLan := false
	for _, dns := range cert.DNSNames {
		if dns == "router.lan" {
			hasRouterLan = true
			break
		}
	}
	if !hasRouterLan {
		t.Fatalf("expected router.lan in cert DNSNames, got %v", cert.DNSNames)
	}

	// Verify upgrading an existing cert when a new custom IP appears.
	bundle2, err := loadOrCreateWebPanelTLS(dir, []string{"192.168.60.1", "10.65.176.16"}, false)
	if err != nil {
		t.Fatalf("TLS upgrade failed: %v", err)
	}
	if !bundle2.ipSet["192.168.60.1"] || !bundle2.ipSet["10.65.176.16"] {
		t.Fatalf("expected upgraded cert SANs for both IPs, got ipSet=%v", bundle2.ipSet)
	}
}

func TestConntrackMatchesMultipleHotspotSubnets(t *testing.T) {
	raw := strings.Join([]string{
		"ipv4     2 tcp      6 431999 ESTABLISHED src=192.168.50.25 dst=1.1.1.1 sport=51000 dport=443 packets=10 bytes=1200 src=1.1.1.1 dst=100.80.1.2 sport=443 dport=51000 packets=20 bytes=9000 [ASSURED]",
		"ipv4     2 tcp      6 431999 ESTABLISHED src=10.65.176.42 dst=8.8.8.8 sport=52000 dport=443 packets=5 bytes=500 src=8.8.8.8 dst=100.80.1.2 sport=443 dport=52000 packets=6 bytes=1500 [ASSURED]",
		"ipv4     2 tcp      6 431999 ESTABLISHED src=203.0.113.9 dst=1.1.1.1 sport=53000 dport=443 packets=1 bytes=60 src=1.1.1.1 dst=203.0.113.9 sport=443 dport=53000 packets=1 bytes=60 [ASSURED]",
	}, "\n")
	_, n1, _ := net.ParseCIDR("192.168.50.0/24")
	_, n2, _ := net.ParseCIDR("10.65.176.0/24")
	ipToMAC := map[string]string{
		"192.168.50.25": "aa:bb:cc:dd:ee:25",
		"10.65.176.42":  "aa:bb:cc:dd:ee:42",
	}
	entries, total := parseConntrackProc(raw, []*net.IPNet{n1, n2}, ipToMAC, "", "")
	if total != 2 || len(entries) != 2 {
		t.Fatalf("expected 2 entries across both subnets, got total=%d entries=%+v", total, entries)
	}
}

func TestDHCPServerRebindsOnIfIndexChange(t *testing.T) {
	srv := newDHCPServer(t.TempDir())
	defer srv.Stop()
	curIdx := 68
	srv.ifaceIndexFn = func(string) int { return curIdx }
	openCount := 0
	srv.openConnFn = func(string) (dhcpPacketConn, error) {
		openCount++
		return newFakeDHCPPacketConn(), nil
	}
	_, subnet, _ := net.ParseCIDR("192.168.50.0/24")
	cfg := DHCPConfig{Enabled: true, Mode: "full", LeaseSeconds: 3600}

	active, _, err := srv.Sync(cfg, "ap0", net.ParseIP("192.168.50.1"), subnet)
	if err != nil {
		t.Fatalf("first DHCP Sync failed: %v", err)
	}
	if !active || srv.boundIfIndex != 68 || openCount != 1 {
		t.Fatalf("expected boundIfIndex=68 active=true openCount=1, got %d %v %d", srv.boundIfIndex, active, openCount)
	}
	firstConn := srv.conn

	curIdx = 69
	active, _, err = srv.Sync(cfg, "ap0", net.ParseIP("192.168.50.1"), subnet)
	if err != nil {
		t.Fatalf("second DHCP Sync failed: %v", err)
	}
	if !active || srv.boundIfIndex != 69 || srv.conn == firstConn || openCount != 2 {
		t.Fatalf("expected rebind on ifindex change (68->69), got idx=%d sameConn=%v openCount=%d", srv.boundIfIndex, srv.conn == firstConn, openCount)
	}
}

func TestSyncNetworkPolicyDHCPInputDropAndRetiresLegacyRedirect(t *testing.T) {
	base := t.TempDir()
	cfg := NetworkConfig{
		DHCP: DHCPConfig{
			Enabled:      true,
			Mode:         "full",
			CustomSubnet: "192.168.50.1/24",
			LeaseSeconds: 3600,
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

	runner := &customSubnetRunner{
		statefulNetRunner: newStatefulNetRunner("50: ap0    inet 10.65.176.16/24 brd 10.65.176.255 scope global ap0"),
		ipRuleOut:         "21000:\tfrom all iif ap0 lookup ccmni1\n",
		routeTable:        map[string]string{},
	}
	// Seed legacy PR_DHCP NAT REDIRECT chain to verify cleanup.
	natTbl := runner.ensureTable("iptables", "nat")
	natTbl[dhcpNATChain] = []string{"-A PR_DHCP -p udp --dport 67 -j REDIRECT --to-ports 6767"}
	natTbl["PREROUTING"] = []string{"-A PREROUTING -i ap0 -j PR_DHCP"}

	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.dnsProxy = nil
	engine.dhcpServer.openConnFn = func(string) (dhcpPacketConn, error) {
		return newFakeDHCPPacketConn(), nil
	}
	defer engine.dhcpServer.Stop()

	engine.syncNetworkPolicy(context.Background(), "ap0")

	if _, exists := runner.tables["iptables:nat"][dhcpNATChain]; exists {
		t.Fatalf("expected legacy PR_DHCP NAT chain removed, got: %v", runner.tables["iptables:nat"][dhcpNATChain])
	}
	dhcpIn := strings.Join(runner.tables["iptables:filter"][dhcpInputChain], "\n")
	if !strings.Contains(dhcpIn, "-p udp --dport 67 -j DROP") {
		t.Fatalf("expected PR_DHCP_IN DROP on udp dport 67, got:\n%s", dhcpIn)
	}
	lanIn := strings.Join(runner.tables["iptables:filter"][lanInputChain], "\n")
	if strings.Contains(lanIn, "--dport 67:68") || strings.Contains(lanIn, "--dport 6767") {
		t.Fatalf("expected PR_LAN_INPUT not to accept dport 67/6767 in full DHCP mode, got:\n%s", lanIn)
	}
	if !strings.Contains(lanIn, "--dport 68 -j ACCEPT") {
		t.Fatalf("expected PR_LAN_INPUT to still allow dport 68, got:\n%s", lanIn)
	}
	if got := runner.routeTable["ap0"]; !strings.Contains(got, "src 192.168.50.1") {
		t.Fatalf("expected custom subnet route in table ap0 to include src 192.168.50.1, got: %q", got)
	}
}

func TestSyncNetworkPolicyTracksPrimaryIPAndMissingSecondary(t *testing.T) {
	base := t.TempDir()
	cfg := NetworkConfig{
		DNS: DNSConfig{
			Enabled: false,
			Filter:  DNSFilterConfig{Enabled: false},
		},
		DHCP: DHCPConfig{
			Enabled:      true,
			Mode:         "full",
			CustomSubnet: "192.168.50.1/24",
			LeaseSeconds: 3600,
		},
	}
	data, _ := json.Marshal(cfg)
	if err := atomicWrite(filepath.Join(base, "network.json"), string(data)+"\n", 0600); err != nil {
		t.Fatal(err)
	}

	runner := &customSubnetRunner{
		statefulNetRunner: newStatefulNetRunner(strings.Join([]string{
			"50: ap0    inet 10.65.176.16/24 brd 10.65.176.255 scope global ap0",
			"50: ap0    inet 192.168.50.1/24 scope global ap0",
		}, "\n")),
		ipRuleOut:  "21000:\tfrom all iif ap0 lookup ccmni1\n",
		routeTable: map[string]string{},
	}
	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.dnsProxy = nil
	engine.dhcpServer = nil

	// 1. Initial sync sets DNS bridge to 10.65.176.16:53.
	engine.syncNetworkPolicy(context.Background(), "ap0")
	dnsRules := strings.Join(runner.tables["iptables:nat"][dnsNATChain], "\n")
	if !strings.Contains(dnsRules, "-d 192.168.50.1 -p udp --dport 53 -j DNAT --to-destination 10.65.176.16:53") {
		t.Fatalf("step 1: expected DNS bridge to 10.65.176.16:53, got:\n%s", dnsRules)
	}

	// 2. Primary IP changes within the same /24 -> must rebuild DNS bridge.
	runner.ipAddr = strings.Join([]string{
		"50: ap0    inet 10.65.176.17/24 brd 10.65.176.255 scope global ap0",
		"50: ap0    inet 192.168.50.1/24 scope global ap0",
	}, "\n")
	engine.syncNetworkPolicy(context.Background(), "ap0")
	dnsRules = strings.Join(runner.tables["iptables:nat"][dnsNATChain], "\n")
	if !strings.Contains(dnsRules, "-d 192.168.50.1 -p udp --dport 53 -j DNAT --to-destination 10.65.176.17:53") {
		t.Fatalf("step 2: expected DNS bridge updated to 10.65.176.17:53, got:\n%s", dnsRules)
	}

	// 3. Secondary custom gateway disappears while primary stays unchanged -> must re-apply ip addr replace.
	beforeReplaces := len(runner.addrReplaceCmds)
	runner.ipAddr = "50: ap0    inet 10.65.176.17/24 brd 10.65.176.255 scope global ap0"
	engine.syncNetworkPolicy(context.Background(), "ap0")
	if len(runner.addrReplaceCmds) <= beforeReplaces {
		t.Fatalf("step 3: expected ip -4 addr replace to restore missing custom gateway, got cmds=%v", runner.addrReplaceCmds)
	}
	lastCmd := runner.addrReplaceCmds[len(runner.addrReplaceCmds)-1]
	if !strings.Contains(lastCmd, "192.168.50.1/24 dev ap0") {
		t.Fatalf("step 3: expected restore of 192.168.50.1/24 dev ap0, got %q", lastCmd)
	}
}

func TestConntrackManagedLeaseDoesNotOverrideLiveClient(t *testing.T) {
	base := t.TempDir()
	engine := newEngine(base, t.TempDir())
	engine.runner = &customSubnetRunner{
		statefulNetRunner: newStatefulNetRunner("50: ap0    inet 10.65.176.16/24 scope global ap0"),
		ipNeighOut:        "192.168.50.25 dev ap0 lladdr bb:bb:bb:bb:bb:bb REACHABLE\n",
	}
	srv := newDHCPServer(base)
	srv.leasesByMAC["aa:aa:aa:aa:aa:aa"] = DHCPManagedLease{
		MAC:            "aa:aa:aa:aa:aa:aa",
		IPv4:           "192.168.50.25",
		Hostname:       "stale-client",
		ExpiresAtEpoch: time.Now().Add(time.Hour).Unix(),
	}
	srv.leasesByMAC["cc:cc:cc:cc:cc:cc"] = DHCPManagedLease{
		MAC:            "cc:cc:cc:cc:cc:cc",
		IPv4:           "192.168.50.30",
		Hostname:       "managed-only",
		ExpiresAtEpoch: time.Now().Add(time.Hour).Unix(),
	}
	engine.dhcpServer = srv

	got := engine.buildConntrackIPToMAC(context.Background(), "ap0")
	if got["192.168.50.25"] != "bb:bb:bb:bb:bb:bb" {
		t.Fatalf("expected live neighbor MAC to win over stale managed lease, got %q", got["192.168.50.25"])
	}
	if got["192.168.50.30"] != "cc:cc:cc:cc:cc:cc" {
		t.Fatalf("expected managed lease fallback for undiscovered IP, got %q", got["192.168.50.30"])
	}
}
