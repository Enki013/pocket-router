package main

import (
	"reflect"
	"testing"
)

func TestNormalizeFirewallConfigValidation(t *testing.T) {
	fw, err := normalizeFirewallConfig(FirewallConfig{
		AllowlistClients:   []string{"AA:BB:CC:DD:EE:02", "aa:bb:cc:dd:ee:01", "aa:bb:cc:dd:ee:02"},
		SynFloodProtection: true,
		SynRatePerSec:      0,
		SynBurst:           0,
		Rules: []FirewallRule{
			{Enabled: true, Name: "Allow HTTPS", MAC: "AA:BB:CC:DD:EE:01", Action: "accept", Protocol: "tcp", Dest: "198.51.100.0/24", Port: "443"},
			{Enabled: true, Name: "Block Range", Action: "drop", Protocol: "both", Port: "8000:8080"},
		},
	})
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if fw.SynRatePerSec != defaultSynRate || fw.SynBurst != defaultSynBurst {
		t.Fatalf("expected default syn rate/burst %d/%d, got %d/%d", defaultSynRate, defaultSynBurst, fw.SynRatePerSec, fw.SynBurst)
	}
	if !reflect.DeepEqual(fw.AllowlistClients, []string{"aa:bb:cc:dd:ee:01", "aa:bb:cc:dd:ee:02"}) {
		t.Fatalf("unexpected allowlistClients: %#v", fw.AllowlistClients)
	}
	if fw.Rules[0].MAC != "aa:bb:cc:dd:ee:01" || fw.Rules[0].Dest != "198.51.100.0/24" {
		t.Fatalf("unexpected rule 0: %#v", fw.Rules[0])
	}

	cases := []struct {
		name string
		rule FirewallRule
	}{
		{"port with any proto", FirewallRule{Enabled: true, Action: "drop", Protocol: "any", Port: "443"}},
		{"port with icmp", FirewallRule{Enabled: true, Action: "drop", Protocol: "icmp", Port: "53"}},
		{"empty selector", FirewallRule{Enabled: true, Action: "drop", Protocol: "any"}},
		{"bad cidr", FirewallRule{Enabled: true, Action: "drop", Dest: "10.0.0.1/99"}},
		{"inverted port range", FirewallRule{Enabled: true, Action: "drop", Protocol: "tcp", Port: "9000:8000"}},
		{"bad action", FirewallRule{Enabled: true, Action: "reject", Protocol: "tcp", Port: "80"}},
	}
	for _, tc := range cases {
		if _, err := normalizeFirewallConfig(FirewallConfig{Rules: []FirewallRule{tc.rule}}); err == nil {
			t.Errorf("expected error for %s", tc.name)
		}
	}
}

func TestBuildFirewallRulesOrderAndAllowlist(t *testing.T) {
	cfg := FirewallConfig{
		ClientIsolation:    true,
		SynFloodProtection: true,
		SynRatePerSec:      30,
		SynBurst:           60,
		AllowlistMode:      true,
		BlockedPorts:       []int{22},
		Rules: []FirewallRule{
			{Enabled: true, Action: "accept", MAC: "aa:bb:cc:dd:ee:01", Protocol: "tcp", Dest: "198.51.100.42", Port: "443"},
			{Enabled: false, Action: "drop", Protocol: "tcp", Port: "80"},
			{Enabled: true, Action: "drop", Protocol: "both", Port: "8000:8080"},
		},
	}
	syn, v4, v6, count := buildFirewallRules("ap0", []string{"10.65.176.0/24"}, cfg)
	if count != 2 {
		t.Fatalf("expected 2 enabled rules, got %d", count)
	}
	if len(syn) != 2 || syn[0][3] != "30/sec" || syn[0][5] != "60" {
		t.Fatalf("unexpected synRules: %#v", syn)
	}
	// Expected v4 order:
	// 0: -o ap0 DROP
	// 1: -d 10.65.176.0/24 DROP
	// 2: -p tcp --syn -j PR_SYN_FLOOD
	// 3: accept rule (mac + dest + tcp 443 -> RETURN)
	// 4: both tcp 8000:8080 -> DROP
	// 5: both udp 8000:8080 -> DROP
	// 6-7: blocked port 22 tcp/udp -> DROP
	// 8-9: allowlist DNS 53 udp/tcp -> RETURN
	// 10: allowlist final -j DROP
	if len(v4) != 11 {
		t.Fatalf("expected 11 v4 rules, got %d: %#v", len(v4), v4)
	}
	if v4[0][1] != "ap0" || v4[2][len(v4[2])-1] != synFloodChain {
		t.Fatalf("unexpected leading v4 rules: %#v", v4[:3])
	}
	if v4[3][len(v4[3])-1] != "RETURN" {
		t.Fatalf("expected accept rule at index 3, got %#v", v4[3])
	}
	if v4[10][0] != "-j" || v4[10][1] != "DROP" {
		t.Fatalf("expected final allowlist DROP, got %#v", v4[10])
	}
	// Global allowlist must drop IPv6 to prevent bypass.
	if len(v6) != 1 || v6[0][1] != "DROP" {
		t.Fatalf("expected IPv6 full DROP in global allowlist mode, got %#v", v6)
	}
}

func TestBuildFirewallRulesPerClientAllowlist(t *testing.T) {
	cfg := FirewallConfig{
		AllowlistClients: []string{"aa:bb:cc:dd:ee:05"},
		Rules: []FirewallRule{
			{Enabled: true, Action: "accept", MAC: "aa:bb:cc:dd:ee:05", Protocol: "tcp", Dest: "198.51.100.10", Port: "443"},
		},
	}
	_, v4, v6, count := buildFirewallRules("ap0", []string{"10.65.176.0/24"}, cfg)
	if count != 1 {
		t.Fatalf("expected 1 enabled rule, got %d", count)
	}
	if len(v4) != 4 {
		t.Fatalf("expected 4 v4 rules (1 accept + 2 dns + 1 drop), got %d: %#v", len(v4), v4)
	}
	if len(v6) != 3 || v6[2][3] != "aa:bb:cc:dd:ee:05" || v6[2][5] != "DROP" {
		t.Fatalf("expected per-client IPv6 DNS allow + DROP, got %#v", v6)
	}
}
