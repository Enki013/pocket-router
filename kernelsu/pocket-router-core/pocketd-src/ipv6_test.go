package main

import (
	"reflect"
	"strings"
	"testing"
)

func TestIPv6PrefForRange(t *testing.T) {
	for _, p := range []int{1000, 1200, 5000, 60000} {
		v6 := ipv6PrefFor(p)
		if v6 < 60001 || v6 > 64999 {
			t.Fatalf("ipv6PrefFor(%d) = %d out of 60001..64999", p, v6)
		}
	}
	if ipv6PrefFor(1000) == ipv6PrefFor(1001) {
		t.Fatalf("expected distinct ipv6 prefs for adjacent ipv4 prefs")
	}
}

func TestParseIPv6FilterCounter(t *testing.T) {
	v4Out := "filter protocol ip pref 1200 u32 chain 0\n  match aabbccdd/ffffffff at -8\n  Sent 500 bytes 5 pkt"
	if _, ok := parseIPv6FilterCounter(v4Out, "match aabbccdd/ffffffff at -8"); ok {
		t.Fatalf("must not count IPv4 output as IPv6")
	}
	v6Out := "filter protocol ipv6 pref 60201 u32 chain 0\n  match aabbccdd/ffffffff at -8\n  Sent 900 bytes 9 pkt"
	got, ok := parseIPv6FilterCounter(v6Out, "match aabbccdd/ffffffff at -8")
	if !ok || got != 900 {
		t.Fatalf("expected 900, got %d ok=%v", got, ok)
	}
}

func TestParseClientIPv6Neighbors(t *testing.T) {
	sample := strings.Join([]string{
		"fe80::1 lladdr aa:bb:cc:dd:ee:01 STALE",
		"2001:db8::10 lladdr AA:BB:CC:DD:EE:01 REACHABLE",
		"fe80::2 lladdr aa:bb:cc:dd:ee:02 FAILED",
		"fe80::3 lladdr aa:bb:cc:dd:ee:03 INCOMPLETE",
	}, "\n")
	got := parseClientIPv6Neighbors(sample)
	want := []string{"2001:db8::10", "fe80::1"}
	if !reflect.DeepEqual(got["aa:bb:cc:dd:ee:01"], want) {
		t.Fatalf("got %#v, want %#v", got["aa:bb:cc:dd:ee:01"], want)
	}
	if _, exists := got["aa:bb:cc:dd:ee:02"]; exists {
		t.Fatalf("FAILED neighbor should be skipped")
	}
	if _, exists := got["aa:bb:cc:dd:ee:03"]; exists {
		t.Fatalf("INCOMPLETE neighbor should be skipped")
	}
}

func TestIPv6FirewallAndRoutingValidation(t *testing.T) {
	fw, err := normalizeFirewallConfig(FirewallConfig{
		Rules: []FirewallRule{
			{Enabled: true, Name: "Block v6", Action: "drop", Protocol: "tcp", Dest: "2001:db8:42::/48", Port: "443"},
			{Enabled: true, Name: "Allow icmpv6", Action: "accept", Protocol: "icmpv6"},
		},
	})
	if err != nil {
		t.Fatalf("unexpected firewall error: %v", err)
	}
	_, v4, v6, count := buildFirewallRules("ap0", []string{"10.65.176.0/24"}, fw)
	if count != 2 {
		t.Fatalf("expected 2 enabled rules, got %d", count)
	}
	if len(v4) != 0 {
		t.Fatalf("expected 0 v4 rules for v6-only config, got %#v", v4)
	}
	if len(v6) != 2 {
		t.Fatalf("expected 2 v6 rules, got %#v", v6)
	}
	if !strings.Contains(strings.Join(v6[0], " "), "2001:db8:42::/48") {
		t.Fatalf("expected v6 dest in rule 0, got %#v", v6[0])
	}

	routes, err := normalizeStaticRoutes([]StaticRouteRule{
		{Enabled: true, Name: "v6 net", Destination: "2001:db8:99::/48", Gateway: "fe80::1", Interface: "ap0"},
	})
	if err != nil || len(routes) != 1 {
		t.Fatalf("expected valid v6 static route, got %#v err=%v", routes, err)
	}
	if _, err := normalizeStaticRoutes([]StaticRouteRule{
		{Enabled: true, Destination: "2001:db8:99::/48", Gateway: "10.0.0.1"},
	}); err == nil {
		t.Fatalf("expected error for mixed IPv6 dest / IPv4 gateway")
	}
}
