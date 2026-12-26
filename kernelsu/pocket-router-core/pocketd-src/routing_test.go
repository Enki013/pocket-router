package main

import (
	"context"
	"encoding/json"
	"net"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

type routingNetRunner struct {
	*wanNetRunner
	networkStackOut string
}

func newRoutingNetRunner() *routingNetRunner {
	return &routingNetRunner{
		wanNetRunner: newWANNetRunner(),
		networkStackOut: strings.Join([]string{
			"2026-12-20T12:00:00 - [ap0.DHCP.Repository] created lease hwAddr: aa:bb:cc:dd:ee:01, netAddr: 10.52.93.10/24, expTime: 999,hostname: HONOR-Pad-10",
			"2026-12-20T12:05:00 - [ap0.DHCP.Repository] created lease hwAddr: aa:bb:cc:dd:ee:02, netAddr: 10.52.93.20/24, expTime: 999,hostname: null",
		}, "\n"),
	}
}

func (r *routingNetRunner) Run(ctx context.Context, name string, args ...string) (string, error) {
	if name == "dumpsys" && len(args) == 1 && args[0] == "network_stack" {
		return r.networkStackOut, nil
	}
	return r.wanNetRunner.Run(ctx, name, args...)
}

func TestNormalizePortForwardsStaticRoutesAndLeases(t *testing.T) {
	pf, err := normalizePortForwards([]PortForwardRule{
		{Enabled: true, Name: "Web", Protocol: "both", ExternalPort: 8080, TargetMAC: "AA:BB:CC:DD:EE:01"},
	})
	if err != nil || len(pf) != 1 || pf[0].TargetPort != 8080 || pf[0].TargetMAC != "aa:bb:cc:dd:ee:01" {
		t.Fatalf("unexpected port forward: %+v err=%v", pf, err)
	}
	if _, err := normalizePortForwards([]PortForwardRule{{Enabled: true, ExternalPort: 80}}); err == nil {
		t.Fatal("port forward without target IP or MAC must fail")
	}

	sr, err := normalizeStaticRoutes([]StaticRouteRule{
		{Enabled: true, Name: "LAN", Destination: "192.168.50.10/24", Gateway: "192.168.1.1"},
	})
	if err != nil || len(sr) != 1 || sr[0].Destination != "192.168.50.0/24" {
		t.Fatalf("unexpected static route: %+v err=%v", sr, err)
	}
	if _, err := normalizeStaticRoutes([]StaticRouteRule{{Enabled: true, Destination: "0.0.0.0/0", Gateway: "192.168.1.1"}}); err == nil {
		t.Fatal("0.0.0.0/0 static route must be rejected")
	}
	if _, err := normalizeStaticRoutes([]StaticRouteRule{{Enabled: true, Destination: "10.20.0.0/16"}}); err == nil {
		t.Fatal("static route without gateway or interface must fail")
	}

	leases := parseDHCPLeases(newRoutingNetRunner().networkStackOut)
	if len(leases) != 2 || leases[0].Hostname != "HONOR-Pad-10" || leases[1].Hostname != "" {
		t.Fatalf("unexpected leases: %+v", leases)
	}
}

func TestSyncRoutingPortForwardsStaticRoutesAndTeardown(t *testing.T) {
	base := t.TempDir()
	runner := newRoutingNetRunner()
	engine := newEngine(base, t.TempDir())
	engine.runner = runner

	cfg := NetworkConfig{
		Firewall: FirewallConfig{AllowWebPanel: true, WebPanelPort: 8080},
		PortForwards: []PortForwardRule{
			{Enabled: true, Name: "Minecraft", Protocol: "both", ExternalPort: 25565, TargetMAC: "aa:bb:cc:dd:ee:01", TargetPort: 25565},
		},
		StaticRoutes: []StaticRouteRule{
			{Enabled: true, Name: "Office", Destination: "192.168.250.0/24", Interface: "ap0"},
		},
	}
	raw, _ := json.Marshal(cfg)
	if err := os.WriteFile(filepath.Join(base, "network.json"), raw, 0600); err != nil {
		t.Fatal(err)
	}

	engine.syncNetworkPolicy(context.Background(), "ap0")

	natRules := strings.Join(runner.tables["iptables:nat"]["PR_PF_DNAT"], "\n")
	if !strings.Contains(natRules, "-p tcp --dport 25565 -j DNAT --to-destination 10.52.93.10:25565") ||
		!strings.Contains(natRules, "-p udp --dport 25565 -j DNAT --to-destination 10.52.93.10:25565") {
		t.Fatalf("unexpected PR_PF_DNAT rules: %s", natRules)
	}
	fwdOrder := runner.tables["iptables:filter"]["FORWARD"]
	pfIdx, tetherIdx := -1, -1
	for i, line := range fwdOrder {
		if strings.Contains(line, "-j PR_PF_FWD") {
			pfIdx = i
		}
		if strings.Contains(line, "-j tetherctrl_FORWARD") {
			tetherIdx = i
		}
	}
	if pfIdx < 0 || tetherIdx < 0 || pfIdx >= tetherIdx {
		t.Fatalf("PR_PF_FWD must be before tetherctrl_FORWARD: %v", fwdOrder)
	}
	if !strings.Contains(strings.Join(runner.rules, "\n"), "20400:\tiif ap0 lookup 192") {
		t.Fatalf("missing pref 20400 static route rule: %v", runner.rules)
	}
	if !strings.Contains(runner.routeTable["192"], "192.168.250.0/24 dev ap0") {
		t.Fatalf("missing static route in table 192: %+v", runner.routeTable)
	}

	statusRaw, _ := os.ReadFile(filepath.Join(base, "network.status.json"))
	var st networkRuntimeStatus
	_ = json.Unmarshal(statusRaw, &st)
	if st.PortForwardsApplied != 1 || st.StaticRoutesApplied != 1 || len(st.DHCPLeases) != 2 {
		t.Fatalf("unexpected routing status: %+v", st)
	}

	// Teardown
	_ = os.Remove(filepath.Join(base, "network.json"))
	engine.syncNetworkPolicy(context.Background(), "ap0")
	if _, ok := runner.tables["iptables:nat"]["PR_PF_DNAT"]; ok {
		t.Fatal("PR_PF_DNAT must be removed on teardown")
	}
	if _, ok := runner.tables["iptables:filter"]["PR_PF_FWD"]; ok {
		t.Fatal("PR_PF_FWD must be removed on teardown")
	}
	if _, ok := runner.routeTable["192"]; ok {
		t.Fatal("table 192 must be flushed on teardown")
	}
}

func TestSyncStaticRoutesInfersHotspotDevForLANGateway(t *testing.T) {
	runner := newRoutingNetRunner()
	engine := newEngine(t.TempDir(), t.TempDir())
	engine.runner = runner

	_, hsNet, err := net.ParseCIDR("10.47.223.0/24")
	if err != nil {
		t.Fatal(err)
	}
	applied, err := engine.syncStaticRoutes(context.Background(), "ap0", []*net.IPNet{hsNet}, []StaticRouteRule{
		{Enabled: true, Destination: "198.51.100.0/24", Gateway: "10.47.223.2"},
	})
	if err != nil || applied != 1 {
		t.Fatalf("unexpected LAN gateway result: applied=%d err=%v", applied, err)
	}
	if got := runner.routeTable["192"]; !strings.Contains(got, "198.51.100.0/24 via 10.47.223.2 dev ap0") {
		t.Fatalf("expected inferred dev ap0 for LAN gateway, got: %q", got)
	}

	applied, err = engine.syncStaticRoutes(context.Background(), "ap0", []*net.IPNet{hsNet}, []StaticRouteRule{
		{Enabled: true, Destination: "203.0.113.0/24", Gateway: "192.0.2.1"},
	})
	if err != nil || applied != 1 {
		t.Fatalf("unexpected external gateway result: applied=%d err=%v", applied, err)
	}
	if got := runner.routeTable["192"]; !strings.HasPrefix(got, "203.0.113.0/24 via 192.0.2.1") || strings.Contains(got, " dev ") {
		t.Fatalf("expected external gateway route without dev, got: %q", got)
	}
}
