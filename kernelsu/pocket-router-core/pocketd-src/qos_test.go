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

type qosNetRunner struct {
	*statefulNetRunner
	rootHandle string
	tcQdiscs   map[string]string // "1:1" -> "pfifo_fast" | "fq_codel"
	neighOut   string
	tcCmds     []string
}

func newQoSNetRunner(ipAddr, neighOut string) *qosNetRunner {
	return &qosNetRunner{
		statefulNetRunner: newStatefulNetRunner(ipAddr),
		rootHandle:        "0:",
		tcQdiscs: map[string]string{
			"1:1": "pfifo_fast",
			"1:2": "pfifo_fast",
			"1:3": "pfifo_fast",
			"1:4": "pfifo_fast",
		},
		neighOut: neighOut,
	}
}

func (r *qosNetRunner) Run(ctx context.Context, name string, args ...string) (string, error) {
	if name == "ip" && len(args) >= 3 && args[1] == "neigh" {
		return r.neighOut, nil
	}
	if name == "tc" && len(args) >= 4 && args[0] == "qdisc" {
		if args[1] == "show" {
			prefix := "1:"
			if r.rootHandle == "0:" {
				prefix = ":"
			}
			lines := []string{
				"qdisc mq " + r.rootHandle + " root",
				"qdisc " + r.tcQdiscs["1:4"] + " 0: parent " + prefix + "4 bands 3",
				"qdisc " + r.tcQdiscs["1:3"] + " 0: parent " + prefix + "3 bands 3",
				"qdisc " + r.tcQdiscs["1:2"] + " 0: parent " + prefix + "2 bands 3",
				"qdisc " + r.tcQdiscs["1:1"] + " 0: parent " + prefix + "1 bands 3",
				"qdisc clsact ffff: parent ffff:fff1",
			}
			return strings.Join(lines, "\n"), nil
		}
		if args[1] == "replace" {
			r.tcCmds = append(r.tcCmds, strings.Join(args, " "))
			if len(args) == 8 && args[4] == "root" && args[5] == "handle" && args[7] == "mq" {
				r.rootHandle = args[6]
				return "", nil
			}
			if len(args) >= 7 && args[4] == "parent" {
				if strings.HasPrefix(args[5], ":") {
					return "", fmt.Errorf("RTNETLINK answers: No such file or directory")
				}
				r.tcQdiscs[args[5]] = args[6]
				return "", nil
			}
		}
	}
	return r.statefulNetRunner.Run(ctx, name, args...)
}

func TestNormalizeQoSConfig(t *testing.T) {
	cfg, err := normalizeQoSConfig(QoSConfig{
		Enabled:   true,
		FairQueue: true,
		Clients: []QoSClientRule{
			{MAC: "FF:EE:DD:CC:BB:AA", Priority: "low"},
			{MAC: "11:22:33:44:55:66", Priority: "normal"},
			{MAC: "AA:BB:CC:DD:EE:FF", Priority: "high"},
			{MAC: "aa:bb:cc:dd:ee:ff", Priority: "low"},
		},
	})
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if cfg.Profile != "balanced" {
		t.Fatalf("expected default profile balanced, got %q", cfg.Profile)
	}
	if len(cfg.Clients) != 2 {
		t.Fatalf("expected 2 non-normal deduped clients, got %+v", cfg.Clients)
	}
	if cfg.Clients[0].MAC != "aa:bb:cc:dd:ee:ff" || cfg.Clients[0].Priority != "high" {
		t.Fatalf("unexpected first client: %+v", cfg.Clients[0])
	}
	if cfg.Clients[1].MAC != "ff:ee:dd:cc:bb:aa" || cfg.Clients[1].Priority != "low" {
		t.Fatalf("unexpected second client: %+v", cfg.Clients[1])
	}

	if _, err := normalizeQoSConfig(QoSConfig{Profile: "turbo"}); err == nil {
		t.Fatal("invalid profile must be rejected")
	}
	if _, err := normalizeQoSConfig(QoSConfig{Clients: []QoSClientRule{{MAC: "aa:bb:cc:dd:ee:ff", Priority: "urgent"}}}); err == nil {
		t.Fatal("invalid priority must be rejected")
	}
}

func TestSyncNetworkPolicyQoSAndTeardown(t *testing.T) {
	base := t.TempDir()
	if err := os.MkdirAll(filepath.Join(base, "clients"), 0700); err != nil {
		t.Fatal(err)
	}
	runner := newQoSNetRunner(
		"50: ap0    inet 10.52.93.149/24 brd 10.52.93.255 scope global ap0",
		"10.52.93.10 dev ap0 lladdr aa:bb:cc:dd:ee:ff REACHABLE\n",
	)
	engine := newEngine(base, t.TempDir())
	engine.runner = runner

	cfg := NetworkConfig{
		Firewall: FirewallConfig{AllowWebPanel: true, WebPanelPort: 8080},
		QoS: QoSConfig{
			Enabled:   true,
			Profile:   "gaming",
			FairQueue: true,
			Clients: []QoSClientRule{
				{MAC: "aa:bb:cc:dd:ee:ff", Priority: "high"},
				{MAC: "11:22:33:44:55:66", Priority: "low"},
			},
		},
	}
	raw, _ := json.Marshal(cfg)
	if err := os.WriteFile(filepath.Join(base, "network.json"), raw, 0600); err != nil {
		t.Fatal(err)
	}

	engine.syncNetworkPolicy(context.Background(), "ap0")

	v4Fwd := strings.Join(runner.tables["iptables:mangle"]["FORWARD"], "\n")
	if !strings.Contains(v4Fwd, "-i ap0 -j PR_QOS") || !strings.Contains(v4Fwd, "-o ap0 -j PR_QOS") {
		t.Fatalf("missing bidirectional v4 PR_QOS jumps: %s", v4Fwd)
	}
	v6Fwd := strings.Join(runner.tables["ip6tables:mangle"]["FORWARD"], "\n")
	if !strings.Contains(v6Fwd, "-i ap0 -j PR_QOS") || !strings.Contains(v6Fwd, "-o ap0 -j PR_QOS") {
		t.Fatalf("missing bidirectional v6 PR_QOS jumps: %s", v6Fwd)
	}

	v4Rules := strings.Join(runner.tables["iptables:mangle"]["PR_QOS"], "\n")
	if !strings.Contains(v4Rules, "--mac-source aa:bb:cc:dd:ee:ff -j DSCP --set-dscp-class EF") {
		t.Fatalf("missing high priority upload rule: %s", v4Rules)
	}
	if !strings.Contains(v4Rules, "-o ap0 -d 10.52.93.10 -j DSCP --set-dscp-class EF") {
		t.Fatalf("missing high priority download rule: %s", v4Rules)
	}
	if !strings.Contains(v4Rules, "--mac-source 11:22:33:44:55:66 -j DSCP --set-dscp-class CS1") {
		t.Fatalf("missing low priority upload rule: %s", v4Rules)
	}
	if !strings.Contains(v4Rules, "--length 1200:1500 -j DSCP --set-dscp-class CS1") {
		t.Fatalf("missing gaming bulk rule: %s", v4Rules)
	}

	if runner.rootHandle != "1:" {
		t.Fatalf("expected mq root handle upgraded to 1:, got %q", runner.rootHandle)
	}
	for _, p := range []string{"1:1", "1:2", "1:3", "1:4"} {
		if runner.tcQdiscs[p] != "fq_codel" {
			t.Fatalf("expected fq_codel on %s, got %q", p, runner.tcQdiscs[p])
		}
	}

	statusBytes, err := os.ReadFile(filepath.Join(base, "network.status.json"))
	if err != nil {
		t.Fatal(err)
	}
	var status networkRuntimeStatus
	if err := json.Unmarshal(statusBytes, &status); err != nil {
		t.Fatal(err)
	}
	if !status.QoSApplied || status.QoSProfile != "gaming" || !status.QoSFairQueueApplied || status.QoSClientsCount != 2 {
		t.Fatalf("unexpected QoS status: %+v", status)
	}

	// Teardown: disable QoS by removing network.json
	if err := os.Remove(filepath.Join(base, "network.json")); err != nil {
		t.Fatal(err)
	}
	engine.syncNetworkPolicy(context.Background(), "ap0")

	if _, exists := runner.tables["iptables:mangle"]["PR_QOS"]; exists {
		t.Fatal("v4 PR_QOS should be removed on teardown")
	}
	if _, exists := runner.tables["ip6tables:mangle"]["PR_QOS"]; exists {
		t.Fatal("v6 PR_QOS should be removed on teardown")
	}
	for _, p := range []string{"1:1", "1:2", "1:3", "1:4"} {
		if runner.tcQdiscs[p] != "pfifo_fast" {
			t.Fatalf("expected pfifo_fast restored on %s, got %q", p, runner.tcQdiscs[p])
		}
	}
}
