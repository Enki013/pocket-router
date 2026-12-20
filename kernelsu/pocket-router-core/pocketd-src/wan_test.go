package main

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

type wanNetRunner struct {
	*vpnNetRunner
	addrs4     string
	netdTables map[string]string
	devRoutes  map[string]string
	pingOk     bool
	pingOut    string
}

func newWANNetRunner() *wanNetRunner {
	return &wanNetRunner{
		vpnNetRunner: newVPNNetRunner(),
		addrs4: strings.Join([]string{
			"1: lo    inet 127.0.0.1/8 scope host lo",
			"16: ccmni2    inet 10.205.188.2/8 scope global ccmni2",
			"37: wlan0    inet 192.168.1.50/24 scope global wlan0",
			"50: ap0    inet 10.52.93.149/24 brd 10.52.93.255 scope global ap0",
			"55: rndis0    inet 192.168.42.10/24 scope global rndis0",
		}, "\n"),
		netdTables: map[string]string{
			"ccmni2": "default via 10.205.188.2 dev ccmni2",
			"wlan0":  "default via 192.168.1.1 dev wlan0",
			"rndis0": "default via 192.168.42.129 dev rndis0",
		},
		devRoutes: map[string]string{},
	}
}

func (r *wanNetRunner) Run(ctx context.Context, name string, args ...string) (string, error) {
	if name == "ip" {
		if len(args) >= 6 && args[0] == "-o" && args[1] == "-4" && args[2] == "addr" && args[3] == "show" && args[4] == "scope" {
			return r.addrs4, nil
		}
		if len(args) >= 5 && args[0] == "-4" && args[1] == "route" && args[2] == "show" && args[3] == "table" {
			return r.netdTables[args[4]], nil
		}
		if len(args) >= 5 && args[0] == "-4" && args[1] == "route" && args[2] == "show" && args[3] == "dev" {
			return r.devRoutes[args[4]], nil
		}
	}
	if name == "ping" {
		if r.pingOk {
			if r.pingOut != "" {
				return r.pingOut, nil
			}
			return "64 bytes from 1.1.1.1: icmp_seq=1 ttl=57 time=24.3 ms", nil
		}
		return "Request timeout", fmt.Errorf("exit status 1")
	}
	return r.vpnNetRunner.Run(ctx, name, args...)
}

func TestNormalizeAndClassifyWAN(t *testing.T) {
	if classifyWANInterface("wlan0") != "wifi" || classifyWANInterface("rndis0") != "usb" || classifyWANInterface("ccmni2") != "cellular" {
		t.Fatal("unexpected WAN classification")
	}
	cfg, err := normalizeWANConfig(WANConfig{})
	if err != nil || cfg.Mode != "auto" {
		t.Fatalf("expected default auto mode, got %+v err=%v", cfg, err)
	}
	if _, err := normalizeWANConfig(WANConfig{Mode: "custom"}); err == nil {
		t.Fatal("custom WAN mode without interface must fail")
	}
	if _, err := normalizeWANConfig(WANConfig{Mode: "satellite"}); err == nil {
		t.Fatal("invalid WAN mode must fail")
	}
}

func TestSyncWANSelectionFallbackAndTeardown(t *testing.T) {
	base := t.TempDir()
	runner := newWANNetRunner()
	engine := newEngine(base, t.TempDir())
	engine.runner = runner

	writeCfg := func(wan WANConfig) {
		cfg := NetworkConfig{
			Firewall: FirewallConfig{AllowWebPanel: true, WebPanelPort: 8080},
			WAN:      wan,
		}
		raw, _ := json.Marshal(cfg)
		if err := os.WriteFile(filepath.Join(base, "network.json"), raw, 0600); err != nil {
			t.Fatal(err)
		}
	}

	// 1) Wi-Fi WAN
	writeCfg(WANConfig{Mode: "wifi", FallbackToAuto: true})
	engine.syncNetworkPolicy(context.Background(), "ap0")
	if !strings.Contains(strings.Join(runner.rules, "\n"), "20700:\tiif ap0 lookup wlan0") {
		t.Fatalf("missing pref 20700 rule for wlan0: %v", runner.rules)
	}
	if !strings.Contains(strings.Join(runner.tables["iptables:nat"]["PR_WAN_NAT"], "\n"), "-o wlan0 -j MASQUERADE") {
		t.Fatal("missing PR_WAN_NAT for wlan0")
	}
	fwd := runner.tables["iptables:filter"]["FORWARD"]
	wanIdx, tetherIdx := -1, -1
	for i, line := range fwd {
		if strings.Contains(line, "-j PR_WAN_FWD") {
			wanIdx = i
		}
		if strings.Contains(line, "-j tetherctrl_FORWARD") {
			tetherIdx = i
		}
	}
	if wanIdx < 0 || tetherIdx < 0 || wanIdx >= tetherIdx {
		t.Fatalf("PR_WAN_FWD must be strictly before tetherctrl_FORWARD: %v", fwd)
	}

	// 2) USB WAN missing with strict mode (no fallback) -> drops hotspot traffic
	runner.addrs4 = "16: ccmni2 inet 10.205.188.2/8 scope global ccmni2\n50: ap0 inet 10.52.93.149/24 scope global ap0"
	delete(runner.netdTables, "rndis0")
	writeCfg(WANConfig{Mode: "usb", FallbackToAuto: false})
	engine.syncNetworkPolicy(context.Background(), "ap0")
	wanFwd := strings.Join(runner.tables["iptables:filter"]["PR_WAN_FWD"], "\n")
	if !strings.Contains(wanFwd, "-i ap0 -j DROP") {
		t.Fatalf("expected strict drop when USB WAN disappears: %s", wanFwd)
	}

	// 3) Fallback enabled -> cleans PR_WAN_FWD & rule 20700
	writeCfg(WANConfig{Mode: "usb", FallbackToAuto: true})
	engine.syncNetworkPolicy(context.Background(), "ap0")
	if _, exists := runner.tables["iptables:filter"]["PR_WAN_FWD"]; exists {
		t.Fatal("PR_WAN_FWD must be removed on fallback")
	}
	if strings.Contains(strings.Join(runner.rules, "\n"), "20700:") {
		t.Fatalf("pref 20700 rule must be removed on fallback: %v", runner.rules)
	}

	// 4) Teardown back to auto
	_ = os.Remove(filepath.Join(base, "network.json"))
	engine.syncNetworkPolicy(context.Background(), "ap0")
	if _, exists := runner.tables["iptables:nat"]["PR_WAN_NAT"]; exists {
		t.Fatal("PR_WAN_NAT must be removed on teardown")
	}
}

func TestWANFailoverAndRecovery(t *testing.T) {
	base := t.TempDir()
	runner := newWANNetRunner()
	runner.pingOk = false
	engine := newEngine(base, t.TempDir())
	engine.runner = runner

	cfg, err := normalizeWANConfig(WANConfig{
		Mode:             "wifi",
		FailoverEnabled:  true,
		BackupMode:       "cellular",
		WatchdogHost:     "1.1.1.1",
		CheckIntervalSec: 10,
		FailThreshold:    2,
	})
	if err != nil {
		t.Fatal(err)
	}
	available := engine.discoverWANInterfaces(context.Background(), "ap0")
	t0 := time.Now()

	// Fail 1 -> still on primary
	target, fo, healthy, _, fails := engine.evaluateWANFailover(context.Background(), cfg, available, "ccmni2", t0)
	if fo || healthy || fails != 1 || target != "wlan0" {
		t.Fatalf("after 1 fail expected wlan0 healthy=false fails=1 fo=false, got target=%s fo=%v healthy=%v fails=%d", target, fo, healthy, fails)
	}
	// Fail 2 -> failover to cellular (ccmni2)
	target, fo, healthy, _, fails = engine.evaluateWANFailover(context.Background(), cfg, available, "ccmni2", t0.Add(15*time.Second))
	if !fo || healthy || fails != 2 || target != "ccmni2" {
		t.Fatalf("after 2 fails expected failover to ccmni2, got target=%s fo=%v healthy=%v fails=%d", target, fo, healthy, fails)
	}

	// Recover after 2 consecutive successes
	runner.pingOk = true
	target, fo, healthy, ms, fails := engine.evaluateWANFailover(context.Background(), cfg, available, "ccmni2", t0.Add(30*time.Second))
	if !fo || !healthy || ms != 24 || fails != 0 || target != "ccmni2" {
		t.Fatalf("after 1 success expected still in failover pending confirmation, got target=%s fo=%v healthy=%v ms=%d", target, fo, healthy, ms)
	}
	target, fo, healthy, ms, _ = engine.evaluateWANFailover(context.Background(), cfg, available, "ccmni2", t0.Add(45*time.Second))
	if fo || !healthy || ms != 24 || target != "wlan0" {
		t.Fatalf("after 2 successes expected failback to wlan0, got target=%s fo=%v healthy=%v ms=%d", target, fo, healthy, ms)
	}

	alerts := engine.alerts.Snapshot()
	if len(alerts) != 2 {
		t.Fatalf("expected 2 alerts (failover + recovered), got %+v", alerts)
	}
}
