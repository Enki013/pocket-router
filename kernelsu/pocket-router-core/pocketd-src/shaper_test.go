package main

import (
	"context"
	"strings"
	"testing"
)

func TestResolveShaperBackend(t *testing.T) {
	htbOnly := shaperCapabilities{HTB: true, CAKE: false}
	both := shaperCapabilities{HTB: true, CAKE: true}
	none := shaperCapabilities{}

	if got := resolveShaperBackend("auto", htbOnly, false, 0); got != "police" {
		t.Fatalf("auto without limits should stay police, got %q", got)
	}
	if got := resolveShaperBackend("auto", htbOnly, true, 0); got != "htb" {
		t.Fatalf("auto with client limits and HTB should use htb, got %q", got)
	}
	if got := resolveShaperBackend("auto", htbOnly, false, 50); got != "htb" {
		t.Fatalf("auto with totalDownMbps and HTB should use htb, got %q", got)
	}
	if got := resolveShaperBackend("cake", htbOnly, false, 50); got != "htb" {
		t.Fatalf("cake without kernel support should fall back to htb, got %q", got)
	}
	if got := resolveShaperBackend("cake", both, false, 50); got != "cake" {
		t.Fatalf("cake with kernel support should choose cake, got %q", got)
	}
	if got := resolveShaperBackend("htb", none, true, 50); got != "police" {
		t.Fatalf("htb without kernel support should fall back to police, got %q", got)
	}
	if got := resolveShaperBackend("police", both, true, 50); got != "police" {
		t.Fatalf("explicit police should stay police, got %q", got)
	}
}

func TestComputeHTBRates(t *testing.T) {
	rate, ceil := computeHTBRates(20, 50, 40)
	if rate != 8 || ceil != 20 {
		t.Fatalf("expected 8/20, got %d/%d", rate, ceil)
	}
	rate, ceil = computeHTBRates(80, 50, 50)
	if rate != 25 || ceil != 50 {
		t.Fatalf("expected capped 25/50, got %d/%d", rate, ceil)
	}
	rate, ceil = computeHTBRates(1, 50, 10)
	if rate != 1 || ceil != 1 {
		t.Fatalf("expected minimum 1/1, got %d/%d", rate, ceil)
	}
}

func TestSyncTrafficShaperHTBCommands(t *testing.T) {
	r := &fakeRunner{}
	e := &Engine{
		base:          t.TempDir(),
		runner:        r,
		shaperChecked: true,
		shaperCaps:    shaperCapabilities{HTB: true, CAKE: false},
	}
	cfg := QoSConfig{
		Enabled:         true,
		Profile:         "balanced",
		FairQueue:       true,
		ShaperMode:      "htb",
		TotalDownMbps:   50,
		MinGuaranteePct: 40,
	}
	targets := []shaperClientTarget{
		{MAC: "aa:bb:cc:dd:ee:01", DownMbps: 20, Priority: "high"},
	}
	backend, active, fq, macs, err := e.syncTrafficShaper(context.Background(), "ap0", cfg, nil, targets)
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if backend != "htb" || active != 1 || !fq || !macs["aa:bb:cc:dd:ee:01"] {
		t.Fatalf("unexpected result: backend=%s active=%d fq=%v macs=%v", backend, active, fq, macs)
	}
	var joined []string
	for _, c := range r.calls {
		joined = append(joined, strings.Join(c, " "))
	}
	all := strings.Join(joined, "\n")
	for _, want := range []string{
		"tc qdisc replace dev ap0 root handle 1: htb default 9999 r2q 100",
		"tc class replace dev ap0 parent 1: classid 1:1 htb rate 50mbit ceil 50mbit",
		"tc class replace dev ap0 parent 1:1 classid 1:10 htb rate 8mbit ceil 20mbit prio 1",
		"tc qdisc replace dev ap0 parent 1:10 handle 10: fq_codel",
		"match ether dst aa:bb:cc:dd:ee:01 flowid 1:10",
	} {
		if !strings.Contains(all, want) {
			t.Errorf("missing expected tc command %q in:\n%s", want, all)
		}
	}
}
