package main

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"testing"
)

type vpnNetRunner struct {
	*statefulNetRunner
	vpnUp       bool
	vpnHasIPv6  bool
	rules       []string
	routeTable  map[string]string
	neighOut    string
	forwardInit []string
}

func newVPNNetRunner() *vpnNetRunner {
	r := &vpnNetRunner{
		statefulNetRunner: newStatefulNetRunner("50: ap0    inet 10.52.93.149/24 brd 10.52.93.255 scope global ap0"),
		vpnUp:             true,
		rules: []string{
			"21000:\tfrom all iif ap0 lookup ccmni2",
		},
		routeTable: map[string]string{},
		neighOut:   "10.52.93.10 dev ap0 lladdr aa:bb:cc:dd:ee:01 REACHABLE\n10.52.93.20 dev ap0 lladdr aa:bb:cc:dd:ee:02 REACHABLE\n",
		forwardInit: []string{
			"-A FORWARD -j oem_fwd",
			"-A FORWARD -j tetherctrl_FORWARD",
		},
	}
	r.ensureTable("iptables", "filter")["FORWARD"] = append([]string{}, r.forwardInit...)
	r.ensureTable("ip6tables", "filter")["FORWARD"] = append([]string{}, r.forwardInit...)
	return r
}

func (r *vpnNetRunner) Run(ctx context.Context, name string, args ...string) (string, error) {
	if name == "ip" {
		if len(args) >= 4 && args[0] == "-o" && args[1] == "link" && args[2] == "show" && args[3] == "up" {
			lines := []string{
				"1: lo: <LOOPBACK,UP> mtu 65536",
				"5: tunl0@NONE: <NOARP> mtu 1480",
				"50: ap0: <BROADCAST,UP> mtu 1500",
			}
			if r.vpnUp {
				lines = append(lines, "60: tun0: <POINTOPOINT,UP> mtu 1400")
			}
			return strings.Join(lines, "\n"), nil
		}
		if len(args) >= 4 && args[0] == "link" && args[1] == "show" && args[2] == "dev" {
			if args[3] == "tun0" && r.vpnUp {
				return "60: tun0: <UP>", nil
			}
			return "", fmt.Errorf("does not exist")
		}
		if len(args) >= 4 && args[0] == "-o" && args[1] == "-6" && args[2] == "addr" {
			if r.vpnHasIPv6 {
				return "60: tun0 inet6 2001:db8::1/64 scope global", nil
			}
			return "", nil
		}
		if len(args) >= 3 && args[1] == "neigh" {
			return r.neighOut, nil
		}
		if len(args) >= 3 && args[0] == "-4" && args[1] == "rule" {
			switch args[2] {
			case "show":
				return strings.Join(r.rules, "\n"), nil
			case "add":
				// pref <p> ...
				r.rules = append(r.rules, args[4]+":\t"+strings.Join(args[5:], " "))
				return "", nil
			case "del":
				target := args[4] + ":"
				kept := r.rules[:0]
				for _, line := range r.rules {
					if strings.HasPrefix(line, target) {
						continue
					}
					kept = append(kept, line)
				}
				r.rules = kept
				return "", nil
			}
		}
		if len(args) >= 5 && args[0] == "-4" && args[1] == "route" {
			switch args[2] {
			case "replace":
				r.routeTable[args[len(args)-1]] = strings.Join(args[3:], " ")
				return "", nil
			case "flush":
				delete(r.routeTable, args[len(args)-1])
				return "", nil
			}
		}
	}
	if (name == "iptables" || name == "ip6tables") && len(args) >= 5 && args[0] == "-t" && args[2] == "-I" {
		if idx, err := strconv.Atoi(args[4]); err == nil && idx >= 1 {
			table, chain := args[1], args[3]
			tbl := r.ensureTable(name, table)
			rule := "-A " + chain + " " + strings.Join(args[5:], " ")
			pos := idx - 1
			if pos > len(tbl[chain]) {
				pos = len(tbl[chain])
			}
			updated := append([]string{}, tbl[chain][:pos]...)
			updated = append(updated, rule)
			updated = append(updated, tbl[chain][pos:]...)
			tbl[chain] = updated
			return "", nil
		}
	}
	return r.statefulNetRunner.Run(ctx, name, args...)
}

func TestNormalizeVPNConfig(t *testing.T) {
	cfg, err := normalizeVPNConfig(VPNConfig{
		Enabled: true,
		Clients: []VPNClientRule{
			{MAC: "AA:BB:CC:DD:EE:02", Action: "bypass"},
			{MAC: "AA:BB:CC:DD:EE:01", Action: "inherit"},
			{MAC: "aa:bb:cc:dd:ee:02", Action: "vpn"},
		},
	})
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if cfg.Mode != "all" || len(cfg.Clients) != 1 || cfg.Clients[0].Action != "bypass" {
		t.Fatalf("unexpected normalized config: %+v", cfg)
	}
	if _, err := normalizeVPNConfig(VPNConfig{Mode: "split"}); err == nil {
		t.Fatal("invalid mode must be rejected")
	}
	if _, err := normalizeVPNConfig(VPNConfig{Clients: []VPNClientRule{{MAC: "aa:bb:cc:dd:ee:01", Action: "drop"}}}); err == nil {
		t.Fatal("invalid client action must be rejected")
	}
	if _, err := normalizeVPNConfig(VPNConfig{Interface: "bad;iface"}); err == nil {
		t.Fatal("invalid interface must be rejected")
	}
}

func TestSyncVPNAllBypassKillSwitchAndTeardown(t *testing.T) {
	base := t.TempDir()
	runner := newVPNNetRunner()
	engine := newEngine(base, t.TempDir())
	engine.runner = runner

	cfg := NetworkConfig{
		Firewall: FirewallConfig{AllowWebPanel: true, WebPanelPort: 8080},
		VPN: VPNConfig{
			Enabled:    true,
			Mode:       "all",
			KillSwitch: true,
			Clients: []VPNClientRule{
				{MAC: "aa:bb:cc:dd:ee:01", Action: "bypass"},
			},
		},
	}
	raw, _ := json.Marshal(cfg)
	if err := os.WriteFile(filepath.Join(base, "network.json"), raw, 0600); err != nil {
		t.Fatal(err)
	}

	// 1) Active tun0
	engine.syncNetworkPolicy(context.Background(), "ap0")
	if !strings.Contains(runner.routeTable["190"], "dev tun0") {
		t.Fatalf("expected default route via tun0 in table 190, got %+v", runner.routeTable)
	}
	rulesText := strings.Join(runner.rules, "\n")
	if !strings.Contains(rulesText, "20490:\tiif ap0 from 10.52.93.10/32 lookup ccmni2") {
		t.Fatalf("missing bypass rule 20490: %s", rulesText)
	}
	if !strings.Contains(rulesText, "20500:\tiif ap0 lookup 190") {
		t.Fatalf("missing main VPN rule 20500: %s", rulesText)
	}
	fwdV4 := runner.tables["iptables:filter"]["FORWARD"]
	vpnPos, tetherPos := -1, -1
	for i, line := range fwdV4 {
		if strings.Contains(line, "-j PR_VPN_FWD") {
			vpnPos = i
		}
		if strings.Contains(line, "-j tetherctrl_FORWARD") {
			tetherPos = i
		}
	}
	if vpnPos < 0 || tetherPos < 0 || vpnPos >= tetherPos {
		t.Fatalf("PR_VPN_FWD must be strictly before tetherctrl_FORWARD: %v", fwdV4)
	}
	natRules := strings.Join(runner.tables["iptables:nat"]["PR_VPN_NAT"], "\n")
	if !strings.Contains(natRules, "-o tun0 -j MASQUERADE") {
		t.Fatalf("missing PR_VPN_NAT masquerade: %s", natRules)
	}

	// 2) tun0 disappears -> kill-switch engages
	runner.vpnUp = false
	engine.syncNetworkPolicy(context.Background(), "ap0")
	if _, ok := runner.routeTable["190"]; ok {
		t.Fatal("table 190 must be flushed when VPN drops")
	}
	ksRules := strings.Join(runner.tables["iptables:filter"]["PR_VPN_FWD"], "\n")
	if !strings.Contains(ksRules, "--mac-source aa:bb:cc:dd:ee:01 -j RETURN") || !strings.Contains(ksRules, "-i ap0 -j DROP") {
		t.Fatalf("unexpected kill-switch rules: %s", ksRules)
	}
	statusData, _ := os.ReadFile(filepath.Join(base, "network.status.json"))
	var st networkRuntimeStatus
	_ = json.Unmarshal(statusData, &st)
	if st.VPNApplied || !st.VPNKillSwitchActive {
		t.Fatalf("expected kill-switch active status, got %+v", st)
	}

	// 3) Teardown
	_ = os.Remove(filepath.Join(base, "network.json"))
	engine.syncNetworkPolicy(context.Background(), "ap0")
	if _, ok := runner.tables["iptables:filter"]["PR_VPN_FWD"]; ok {
		t.Fatal("PR_VPN_FWD should be removed on teardown")
	}
	if _, ok := runner.tables["iptables:nat"]["PR_VPN_NAT"]; ok {
		t.Fatal("PR_VPN_NAT should be removed on teardown")
	}
	for _, rLine := range runner.rules {
		if strings.HasPrefix(rLine, "20490:") || strings.HasPrefix(rLine, "20500:") {
			t.Fatalf("stale VPN ip rule remained: %s", rLine)
		}
	}
}
