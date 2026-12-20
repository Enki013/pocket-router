package main

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

type statefulNetRunner struct {
	tables map[string]map[string][]string // tableKey ("iptables:nat") -> chain -> rules
	ipAddr string
}

func newStatefulNetRunner(ipAddr string) *statefulNetRunner {
	return &statefulNetRunner{
		tables: map[string]map[string][]string{},
		ipAddr: ipAddr,
	}
}

func (r *statefulNetRunner) ensureTable(tool, table string) map[string][]string {
	k := tool + ":" + table
	if _, ok := r.tables[k]; !ok {
		r.tables[k] = map[string][]string{}
	}
	return r.tables[k]
}

func (r *statefulNetRunner) Run(_ context.Context, name string, args ...string) (string, error) {
	if name == "ip" {
		return r.ipAddr, nil
	}
	if (name != "iptables" && name != "ip6tables") || len(args) < 4 || args[0] != "-t" {
		return "", nil
	}
	table, op, chain := args[1], args[2], args[3]
	tbl := r.ensureTable(name, table)
	switch op {
	case "-N":
		if _, ok := tbl[chain]; ok {
			return "", fmt.Errorf("chain exists")
		}
		tbl[chain] = []string{}
		return "", nil
	case "-F":
		if _, ok := tbl[chain]; !ok {
			return "", fmt.Errorf("no chain")
		}
		tbl[chain] = []string{}
		return "", nil
	case "-X":
		delete(tbl, chain)
		return "", nil
	case "-A":
		if _, ok := tbl[chain]; !ok {
			return "", fmt.Errorf("no chain")
		}
		tbl[chain] = append(tbl[chain], "-A "+chain+" "+strings.Join(args[4:], " "))
		return "", nil
	case "-I":
		rule := "-A " + chain + " " + strings.Join(args[4:], " ")
		tbl[chain] = append([]string{rule}, tbl[chain]...)
		return "", nil
	case "-D":
		target := "-A " + chain + " " + strings.Join(args[4:], " ")
		kept := tbl[chain][:0]
		for _, rule := range tbl[chain] {
			if rule != target {
				kept = append(kept, rule)
			}
		}
		tbl[chain] = kept
		return "", nil
	case "-S":
		if chain == "PREROUTING" || chain == "FORWARD" || chain == "INPUT" {
			return strings.Join(tbl[chain], "\n"), nil
		}
		rules, ok := tbl[chain]
		if !ok {
			return "", fmt.Errorf("no chain")
		}
		return strings.Join(append([]string{"-N " + chain}, rules...), "\n"), nil
	}
	return "", nil
}

func TestNormalizeNetworkConfigValidation(t *testing.T) {
	_, err := normalizeNetworkConfig(NetworkConfig{DNS: DNSConfig{Enabled: true, Server: "127.0.0.1"}})
	if err == nil {
		t.Fatal("loopback DNS server must be rejected")
	}
	_, err = normalizeNetworkConfig(NetworkConfig{DNS: DNSConfig{Enabled: true, Server: ""}})
	if err == nil {
		t.Fatal("enabled DNS without server must be rejected")
	}
	_, err = normalizeNetworkConfig(NetworkConfig{Firewall: FirewallConfig{BlockedPorts: []int{0}}})
	if err == nil {
		t.Fatal("port 0 must be rejected")
	}
	cfg, err := normalizeNetworkConfig(NetworkConfig{
		DNS: DNSConfig{
			Enabled: true,
			Server:  "1.1.1.1",
			Enforce: true,
			Clients: []DNSClientRule{
				{MAC: "AA:BB:CC:DD:EE:FF", Mode: "custom", Server: "9.9.9.9"},
				{MAC: "aa:bb:cc:dd:ee:ff", Mode: "bypass"},
				{MAC: "11:22:33:44:55:66", Mode: "inherit"},
			},
		},
		Firewall: FirewallConfig{
			ClientIsolation:   true,
			BlockRouterAccess: true,
			AllowWebPanel:     true,
			BlockedPorts:      []int{445, 23, 445},
		},
	})
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if len(cfg.DNS.Clients) != 1 || cfg.DNS.Clients[0].Server != "9.9.9.9" {
		t.Fatalf("expected deduplicated custom client rule, got %+v", cfg.DNS.Clients)
	}
	if cfg.Firewall.WebPanelPort != defaultPanelPort || len(cfg.Firewall.BlockedPorts) != 2 || cfg.Firewall.BlockedPorts[0] != 23 {
		t.Fatalf("unexpected normalized firewall config: %+v", cfg.Firewall)
	}
}

func TestSyncNetworkPolicyInstallsAndCleansChains(t *testing.T) {
	base := t.TempDir()
	cfg := NetworkConfig{
		DNS: DNSConfig{
			Enabled: true,
			Server:  "1.1.1.1",
			Enforce: true,
			Clients: []DNSClientRule{
				{MAC: "aa:bb:cc:dd:ee:01", Mode: "custom", Server: "9.9.9.9"},
				{MAC: "aa:bb:cc:dd:ee:02", Mode: "bypass"},
			},
		},
		Firewall: FirewallConfig{
			ClientIsolation:   true,
			BlockRouterAccess: true,
			AllowWebPanel:     true,
			WebPanelPort:      8080,
			BlockedPorts:      []int{23, 445},
		},
	}
	data, _ := json.Marshal(cfg)
	if err := atomicWrite(filepath.Join(base, "network.json"), string(data)+"\n", 0600); err != nil {
		t.Fatal(err)
	}

	runner := newStatefulNetRunner("50: ap0    inet 10.52.93.149/24 brd 10.52.93.255 scope global ap0")
	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.syncNetworkPolicy(context.Background(), "ap0")

	dnsRules := runner.tables["iptables:nat"][dnsNATChain]
	if len(dnsRules) != 6 || !strings.Contains(dnsRules[0], "aa:bb:cc:dd:ee:01") || !strings.Contains(dnsRules[0], "9.9.9.9:53") ||
		!strings.Contains(dnsRules[2], "aa:bb:cc:dd:ee:02") || !strings.Contains(dnsRules[2], "RETURN") ||
		!strings.Contains(dnsRules[4], "1.1.1.1:53") {
		t.Fatalf("unexpected PR_DNS rules: %v", dnsRules)
	}

	guardV6 := runner.tables["ip6tables:filter"][dnsGuardChain]
	if len(guardV6) != 5 || !strings.Contains(guardV6[0], "aa:bb:cc:dd:ee:02") || !strings.Contains(guardV6[4], "--dport 53") {
		t.Fatalf("unexpected PR_DNS_GUARD v6 rules: %v", guardV6)
	}

	fwdV4 := runner.tables["iptables:filter"][lanForwardChain]
	if !strings.Contains(strings.Join(fwdV4, "\n"), "-d 10.52.93.0/24 -j DROP") ||
		!strings.Contains(strings.Join(fwdV4, "\n"), "--dport 445 -j DROP") {
		t.Fatalf("unexpected PR_LAN_FWD v4 rules: %v", fwdV4)
	}

	inputV4 := runner.tables["iptables:filter"][lanInputChain]
	joinedIn := strings.Join(inputV4, "\n")
	if !strings.Contains(joinedIn, "--dport 8080 -j ACCEPT") || inputV4[len(inputV4)-1] != "-A PR_LAN_INPUT -j DROP" {
		t.Fatalf("unexpected PR_LAN_INPUT v4 rules: %v", inputV4)
	}

	rawStatus, err := os.ReadFile(filepath.Join(base, "network.status.json"))
	if err != nil {
		t.Fatal(err)
	}
	var st networkRuntimeStatus
	if err := json.Unmarshal(rawStatus, &st); err != nil {
		t.Fatal(err)
	}
	if !st.DNSApplied || !st.DNSEnforceApplied || !st.IsolationApplied || !st.RouterGuardApplied || st.BlockedPortsCount != 2 || st.LastError != "" {
		t.Fatalf("unexpected network status: %+v", st)
	}

	// network.json silinince tüm PR_* zincirleri ve atlamaları temizlenmeli.
	_ = os.Remove(filepath.Join(base, "network.json"))
	engine.syncNetworkPolicy(context.Background(), "ap0")
	for _, table := range []string{"iptables:nat", "iptables:filter", "ip6tables:filter"} {
		for _, chain := range []string{dnsNATChain, dnsGuardChain, lanForwardChain, lanInputChain} {
			if _, exists := runner.tables[table][chain]; exists {
				t.Fatalf("chain %s still exists in %s after disable", chain, table)
			}
		}
	}
}

func TestSyncNetworkPolicyBlockIPv6Only(t *testing.T) {
	base := t.TempDir()
	cfg := NetworkConfig{
		Firewall: FirewallConfig{
			BlockIPv6:     true,
			AllowWebPanel: true,
			WebPanelPort:  8080,
		},
	}
	data, _ := json.Marshal(cfg)
	if err := atomicWrite(filepath.Join(base, "network.json"), string(data)+"\n", 0600); err != nil {
		t.Fatal(err)
	}

	runner := newStatefulNetRunner("50: ap0    inet 10.52.93.149/24 brd 10.52.93.255 scope global ap0")
	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.syncNetworkPolicy(context.Background(), "ap0")

	if _, exists := runner.tables["iptables:filter"][lanForwardChain]; exists {
		t.Fatalf("did not expect iptables %s when only BlockIPv6 is enabled", lanForwardChain)
	}
	fwdV6 := runner.tables["ip6tables:filter"][lanForwardChain]
	if len(fwdV6) != 1 || fwdV6[0] != "-A PR_LAN_FWD -j DROP" {
		t.Fatalf("expected single IPv6 DROP rule, got %v", fwdV6)
	}
	rawStatus, err := os.ReadFile(filepath.Join(base, "network.status.json"))
	if err != nil {
		t.Fatal(err)
	}
	var st networkRuntimeStatus
	if err := json.Unmarshal(rawStatus, &st); err != nil {
		t.Fatal(err)
	}
	if !st.IPv6BlockedApplied || st.IsolationApplied || st.LastError != "" {
		t.Fatalf("unexpected network status for BlockIPv6: %+v", st)
	}

	cfg.Firewall.BlockIPv6 = false
	data, _ = json.Marshal(cfg)
	if err := atomicWrite(filepath.Join(base, "network.json"), string(data)+"\n", 0600); err != nil {
		t.Fatal(err)
	}
	engine.syncNetworkPolicy(context.Background(), "ap0")
	if _, exists := runner.tables["ip6tables:filter"][lanForwardChain]; exists {
		t.Fatalf("expected ip6tables %s to be removed when BlockIPv6 disabled", lanForwardChain)
	}
}
