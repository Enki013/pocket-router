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

type fakeRunner struct {
	calls           [][]string
	qdiscMissing    bool
	tetheringOutput string
}

type reconcileTestRunner func(context.Context, string, ...string) (string, error)

func (f reconcileTestRunner) Run(ctx context.Context, name string, args ...string) (string, error) {
	return f(ctx, name, args...)
}

func TestReconcileLockWaitRespectsCancellation(t *testing.T) {
	e := newEngine(t.TempDir(), t.TempDir())
	e.runSlot <- struct{}{}
	defer func() { <-e.runSlot }()

	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Millisecond)
	defer cancel()
	done := make(chan struct{})
	go func() {
		defer close(done)
		e.runOnce(ctx)
	}()

	select {
	case <-done:
		if ctx.Err() == nil {
			t.Fatal("reconciliation returned before cancellation")
		}
	case <-time.After(time.Second):
		t.Fatal("reconciliation waited for the lock after its context expired")
	}
}

func TestReconcileKeepsServicesWhenDiscoveryIsCanceled(t *testing.T) {
	e := newEngine(t.TempDir(), t.TempDir())
	defer e.stopL2Guard()
	e.dnsProxy.running = true
	e.dhcpServer.running = true
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	e.runner = reconcileTestRunner(func(ctx context.Context, name string, args ...string) (string, error) {
		if name == "dumpsys" && len(args) == 1 && args[0] == "tethering" {
			cancel()
			return "", ctx.Err()
		}
		return "", nil
	})

	e.runOnce(ctx)

	if !e.dnsProxy.running || !e.dhcpServer.running {
		t.Fatal("canceled discovery stopped hotspot services")
	}
}

func TestNetworkReconcileKeepsServicesWhenAddressDiscoveryIsCanceled(t *testing.T) {
	e := newEngine(t.TempDir(), t.TempDir())
	cfg := defaultNetworkConfig()
	cfg.DNS.Filter.Enabled = true
	cfg.DHCP.Enabled = true
	cfg.DHCP.Mode = "full"
	if err := writeNetworkConfig(e.base, cfg); err != nil {
		t.Fatal(err)
	}
	e.dnsProxy.running = true
	e.dhcpServer.running = true
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	e.runner = reconcileTestRunner(func(ctx context.Context, name string, args ...string) (string, error) {
		if name == "ip" && strings.Join(args, " ") == "-o -4 addr show dev ap0" {
			cancel()
			return "", ctx.Err()
		}
		return "", nil
	})

	e.syncNetworkPolicy(ctx, "ap0")

	if ctx.Err() == nil {
		t.Fatal("address discovery was not reached")
	}
	if !e.dnsProxy.running || !e.dhcpServer.running {
		t.Fatal("canceled address discovery stopped hotspot services")
	}
}

func (f *fakeRunner) Run(_ context.Context, name string, args ...string) (string, error) {
	call := append([]string{name}, args...)
	f.calls = append(f.calls, call)
	if name == "dumpsys" && len(args) == 1 && args[0] == "tethering" {
		return f.tetheringOutput, nil
	}
	if name == "tc" && len(args) > 1 && args[0] == "qdisc" {
		if args[1] == "add" && len(args) > 4 && args[4] == "clsact" {
			f.qdiscMissing = false
		}
		if args[1] == "show" && f.qdiscMissing {
			return "", nil
		}
		return "qdisc clsact ffff: parent ffff:fff1", nil
	}
	if name == "tc" && len(args) > 1 && args[0] == "-s" {
		if containsArg(args, "ingress") {
			return "match aabbccdd/ffffffff at -8\n Sent 500 bytes 5 pkt", nil
		}
		return "match 0000aabb/0000ffff at -16\n Sent 200 bytes 2 pkt", nil
	}
	return "", nil
}

func containsArg(args []string, expected string) bool {
	for _, arg := range args {
		if arg == expected {
			return true
		}
	}
	return false
}

func TestMACMatches(t *testing.T) {
	up1, up2, down1, down2 := macMatches("aa:bb:cc:dd:ee:ff")
	want := []string{
		"match aabbccdd/ffffffff at -8",
		"match eeff0000/ffff0000 at -4",
		"match 0000aabb/0000ffff at -16",
		"match ccddeeff/ffffffff at -12",
	}
	got := []string{up1, up2, down1, down2}
	for i := range want {
		if got[i] != want[i] {
			t.Errorf("mac match %d = %q, want %q", i, got[i], want[i])
		}
	}
}

func TestParseFilterCounter(t *testing.T) {
	output := `filter protocol ip pref 1200 u32 chain 0
  match aabbccdd/ffffffff at -8
  match eeff0000/ffff0000 at -4
  action order 1: police rate 10Mbit burst 128Kb
  Sent 123456 bytes 123 pkt (dropped 3, overlimits 2)`
	got, ok := parseFilterCounter(output, "match aabbccdd/ffffffff at -8")
	if !ok || got != 123456 {
		t.Fatalf("counter = %d, ok = %v", got, ok)
	}
}

func TestCounterDeltaAndSaturatingAdd(t *testing.T) {
	if got := counterDelta(10, 15); got != 10 {
		t.Fatalf("counter reset delta = %d", got)
	}
	if got := counterDelta(20, 15); got != 5 {
		t.Fatalf("counter delta = %d", got)
	}
	if got := saturatingAdd(int64(^uint64(0)>>1), 1); got != int64(^uint64(0)>>1) {
		t.Fatalf("saturating add overflowed: %d", got)
	}
}

func TestNoPolicyProfileInstallsPassThroughCounters(t *testing.T) {
	base := t.TempDir()
	clients := filepath.Join(base, "clients")
	if err := os.MkdirAll(clients, 0700); err != nil {
		t.Fatal(err)
	}
	profilePath := filepath.Join(clients, "aa-bb-cc-dd-ee-ff.conf")
	profile := "ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|0|0|0|1200|0|total|block\n"
	if err := os.WriteFile(profilePath, []byte(profile), 0600); err != nil {
		t.Fatal(err)
	}
	runner := &fakeRunner{}
	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.processProfile(context.Background(), profilePath, "ap0", readDeviceTime(context.Background()))

	var addedPassThrough bool
	for _, call := range runner.calls {
		if len(call) >= 8 && strings.Join(call[:5], " ") == "tc filter add dev ap0" &&
			containsArg(call, "conform-exceed") && containsArg(call, "ok/ok") {
			addedPassThrough = true
			break
		}
	}
	if !addedPassThrough {
		t.Fatalf("no pass-through filter installed: %v", runner.calls)
	}
	statusData, err := os.ReadFile(filepath.Join(clients, "aa-bb-cc-dd-ee-ff.status.json"))
	if err != nil {
		t.Fatal(err)
	}
	var status policyRuntimeStatus
	if err := json.Unmarshal(statusData, &status); err != nil {
		t.Fatal(err)
	}
	if status.State != "applied" {
		t.Fatalf("state = %q, want applied", status.State)
	}
}

func TestTTLRuleArguments(t *testing.T) {
	cases := []struct {
		name    string
		ipv6    bool
		backend string
		value   int
		want    []string
	}{
		{
			name:    "ipv4 nfqueue",
			backend: "nfqueue",
			value:   65,
			want:    []string{"-j", "NFQUEUE", "--queue-num", "60065", "--queue-bypass"},
		},
		{
			name:    "ipv6 nfqueue uses separate queue range",
			ipv6:    true,
			backend: "nfqueue",
			value:   65,
			want:    []string{"-j", "NFQUEUE", "--queue-num", "60321", "--queue-bypass"},
		},
		{
			name:    "ipv4 native target",
			backend: "native",
			value:   65,
			want:    []string{"-j", "TTL", "--ttl-set", "65"},
		},
		{
			// IPv6 requires the HL target; the TTL target does not exist in ip6tables.
			name:    "ipv6 native target uses HL",
			ipv6:    true,
			backend: "native",
			value:   65,
			want:    []string{"-j", "HL", "--hl-set", "65"},
		},
	}
	for _, test := range cases {
		got := ttlActionArgs(test.ipv6, test.backend, test.value)
		if len(got) != len(test.want) {
			t.Fatalf("%s: args = %v, want %v", test.name, got, test.want)
		}
		for i := range test.want {
			if got[i] != test.want[i] {
				t.Fatalf("%s: args = %v, want %v", test.name, got, test.want)
			}
		}
	}
}

func TestTTLQueueNumbersStayInFamilyRanges(t *testing.T) {
	if queueBase+255 >= queueV6Base {
		t.Fatalf("ipv4 range %d..%d overlaps ipv6 base %d",
			queueBase+1, queueBase+255, queueV6Base)
	}
	if queueV6Base+255 > 65535 {
		t.Fatalf("ipv6 queue range %d..%d exceeds the 16-bit queue limit",
			queueV6Base, queueV6Base+255)
	}
	for value := 1; value <= 255; value++ {
		v4 := ttlQueueNumber(false, value)
		v6 := ttlQueueNumber(true, value)
		if v4 == v6 {
			t.Fatalf("value %d maps both families to queue %d", value, v4)
		}
		if !ttlQueueFamilyKnown(v4) || !ttlQueueFamilyKnown(v6) {
			t.Fatalf("value %d produced an unknown queue range (v4=%d v6=%d)", value, v4, v6)
		}
	}
	if ttlQueueFamilyKnown(queueBase) || ttlQueueFamilyKnown(queueV6Base) {
		t.Fatal("a family base queue must not be addressable as a target value")
	}
}

func TestStaleProfileLockIsRecovered(t *testing.T) {
	base := t.TempDir()
	clients := filepath.Join(base, "clients")
	if err := os.MkdirAll(clients, 0700); err != nil {
		t.Fatal(err)
	}
	profilePath := filepath.Join(clients, "aa-bb-cc-dd-ee-ff.conf")
	profile := "ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|10|5|700|1200|0|total|block\n"
	if err := os.WriteFile(profilePath, []byte(profile), 0600); err != nil {
		t.Fatal(err)
	}
	lock := filepath.Join(clients, "aa-bb-cc-dd-ee-ff.lock")
	if err := os.Mkdir(lock, 0700); err != nil {
		t.Fatal(err)
	}
	// Lock left behind when pocketd is killed with SIGKILL: no owner, older than threshold.
	old := time.Now().Add(-10 * time.Minute)
	if err := os.Chtimes(lock, old, old); err != nil {
		t.Fatal(err)
	}
	engine := newEngine(base, t.TempDir())
	engine.runner = &fakeRunner{qdiscMissing: true}
	engine.processProfile(context.Background(), profilePath, "ap0", readDeviceTime(context.Background()))

	if _, err := os.Stat(lock); !os.IsNotExist(err) {
		t.Fatalf("stale lock was not released: %v", err)
	}
	statusData, err := os.ReadFile(filepath.Join(clients, "aa-bb-cc-dd-ee-ff.status.json"))
	if err != nil {
		t.Fatalf("profile was not synchronised after stale lock recovery: %v", err)
	}
	var status policyRuntimeStatus
	if err := json.Unmarshal(statusData, &status); err != nil {
		t.Fatal(err)
	}
	if status.State != "applied" {
		t.Fatalf("state = %q, want applied", status.State)
	}
}

func TestFreshProfileLockStillBlocksConcurrentSync(t *testing.T) {
	base := t.TempDir()
	clients := filepath.Join(base, "clients")
	if err := os.MkdirAll(clients, 0700); err != nil {
		t.Fatal(err)
	}
	profilePath := filepath.Join(clients, "aa-bb-cc-dd-ee-ff.conf")
	profile := "ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|10|5|700|1200|0|total|block\n"
	if err := os.WriteFile(profilePath, []byte(profile), 0600); err != nil {
		t.Fatal(err)
	}
	// An active sync lock is fresh and must not be reclaimed.
	lock := filepath.Join(clients, "aa-bb-cc-dd-ee-ff.lock")
	if err := os.Mkdir(lock, 0700); err != nil {
		t.Fatal(err)
	}
	engine := newEngine(base, t.TempDir())
	engine.runner = &fakeRunner{}
	engine.processProfile(context.Background(), profilePath, "ap0", readDeviceTime(context.Background()))

	if _, err := os.Stat(lock); err != nil {
		t.Fatalf("fresh lock should have been left alone: %v", err)
	}
	if _, err := os.Stat(filepath.Join(clients, "aa-bb-cc-dd-ee-ff.status.json")); !os.IsNotExist(err) {
		t.Fatal("a locked profile must not be synchronised")
	}
}

func TestHelperQueueFamilySplitting(t *testing.T) {
	if !requiresV6Queues([]int{60065, 60321}) {
		t.Fatal("ipv6 queue was not detected")
	}
	if requiresV6Queues([]int{60065, 60128}) {
		t.Fatal("ipv4-only queue list reported as needing ipv6")
	}
	ipv4Only := ipv4QueuesOnly([]int{60065, 60128, 60321, 60450})
	want := []int{60065, 60128}
	if len(ipv4Only) != len(want) {
		t.Fatalf("ipv4QueuesOnly = %v, want %v", ipv4Only, want)
	}
	for i := range want {
		if ipv4Only[i] != want[i] {
			t.Fatalf("ipv4QueuesOnly = %v, want %v", ipv4Only, want)
		}
	}
}

func TestQueueFamiliesReportsServedFamilies(t *testing.T) {
	both := queueFamilies([]int{60065, 60321})
	if !both.ipv4 || !both.ipv6 {
		t.Fatalf("both families expected, got %+v", both)
	}
	onlyV4 := queueFamilies([]int{60065})
	if !onlyV4.ipv4 || onlyV4.ipv6 {
		t.Fatalf("only ipv4 expected, got %+v", onlyV4)
	}
	none := queueFamilies(nil)
	if none.ipv4 || none.ipv6 {
		t.Fatalf("no families expected, got %+v", none)
	}
}

func TestProfileTickPersistsCountersAndBlocksAtQuota(t *testing.T) {
	base := t.TempDir()
	clients := filepath.Join(base, "clients")
	if err := os.MkdirAll(clients, 0700); err != nil {
		t.Fatal(err)
	}
	profilePath := filepath.Join(clients, "aa-bb-cc-dd-ee-ff.conf")
	profile := "ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|10|5|700|1200|0|total|block\n"
	if err := os.WriteFile(profilePath, []byte(profile), 0600); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(clients, "aa-bb-cc-dd-ee-ff.state"), []byte("0 0 0 0 active 0 total\n"), 0600); err != nil {
		t.Fatal(err)
	}
	runner := &fakeRunner{qdiscMissing: true}
	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.processProfile(context.Background(), profilePath, "ap0", readDeviceTime(context.Background()))

	stateData, err := os.ReadFile(filepath.Join(clients, "aa-bb-cc-dd-ee-ff.state"))
	if err != nil {
		t.Fatal(err)
	}
	state := strings.TrimSpace(string(stateData))
	wantState := "200 500 200 500 exhausted 0 total"
	if state != wantState {
		t.Fatalf("state = %q, want %q", state, wantState)
	}
	statusData, err := os.ReadFile(filepath.Join(clients, "aa-bb-cc-dd-ee-ff.status.json"))
	if err != nil {
		t.Fatal(err)
	}
	var status policyRuntimeStatus
	if err := json.Unmarshal(statusData, &status); err != nil {
		t.Fatal(err)
	}
	if status.State != "applied" || status.LastSyncAtMillis <= 0 || status.LastError != "" {
		t.Fatalf("unexpected policy status: %+v", status)
	}
	dropAdds := 0
	for _, call := range runner.calls {
		if strings.Join(call, " ") != "" && containsArg(call, "drop/drop") && containsArg(call, "add") {
			dropAdds++
		}
	}
	if dropAdds != 4 {
		t.Fatalf("installed %d drop filters (expected 2 IPv4 + 2 IPv6), want 4; calls: %s", dropAdds, fmt.Sprint(runner.calls))
	}
	if !hasCall(runner.calls, "tc", "qdisc", "add", "dev", "ap0", "clsact") {
		t.Fatal("pocketd did not add clsact for an active profile")
	}
}

func TestRunOnceMigratesProfileToActiveHotspotInterface(t *testing.T) {
	base := t.TempDir()
	clients := filepath.Join(base, "clients")
	if err := os.MkdirAll(clients, 0700); err != nil {
		t.Fatal(err)
	}
	profilePath := filepath.Join(clients, "aa-bb-cc-dd-ee-ff.conf")
	profile := "ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|10|0|0|1200|0|total|block\n"
	if err := os.WriteFile(profilePath, []byte(profile), 0600); err != nil {
		t.Fatal(err)
	}
	runner := &fakeRunner{tetheringOutput: "wlan1 - TetheredState\n"}
	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.runOnce(context.Background())

	updated, err := os.ReadFile(profilePath)
	if err != nil {
		t.Fatal(err)
	}
	if !strings.HasPrefix(string(updated), "wlan1|") {
		t.Fatalf("profile interface was not migrated: %s", updated)
	}
	installedOnNewInterface := false
	for _, call := range runner.calls {
		if len(call) >= 5 && strings.Join(call[:5], " ") == "tc filter add dev wlan1" {
			installedOnNewInterface = true
			break
		}
	}
	if !installedOnNewInterface {
		t.Fatalf("rules were not applied to discovered interface: %v", runner.calls)
	}
}

func TestPeriodChangeSetsNewBaseAndPreservesTotals(t *testing.T) {
	base := t.TempDir()
	clients := filepath.Join(base, "clients")
	if err := os.MkdirAll(clients, 0700); err != nil {
		t.Fatal(err)
	}
	profilePath := filepath.Join(clients, "aa-bb-cc-dd-ee-ff.conf")
	profile := "ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|10|5|1000|1200|0|daily|warn\n"
	if err := os.WriteFile(profilePath, []byte(profile), 0600); err != nil {
		t.Fatal(err)
	}
	statePath := filepath.Join(clients, "aa-bb-cc-dd-ee-ff.state")
	if err := os.WriteFile(statePath, []byte("500 500 500 500 active 0 2020-01-01\n"), 0600); err != nil {
		t.Fatal(err)
	}
	runner := &fakeRunner{}
	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.processProfile(context.Background(), profilePath, "ap0", readDeviceTime(context.Background()))

	stateData, err := os.ReadFile(statePath)
	if err != nil {
		t.Fatal(err)
	}
	state := parseQuotaState(string(stateData))
	if state.Downloaded != 700 || state.Uploaded != 500 || state.PeriodBase != 1000 || state.PeriodKey == "2020-01-01" || state.Status != "active" {
		t.Fatalf("period rollover lost totals or failed to reset usage: %+v", state)
	}
}

func TestCustomQuotaWindowBoundaries(t *testing.T) {
	cases := []struct {
		today  string
		phase  string
		active bool
	}{
		{today: "2026-12-17", phase: "pending", active: false},
		{today: "2026-12-18", phase: "active", active: true},
		{today: "2026-12-24", phase: "active", active: true},
		{today: "2026-12-31", phase: "active", active: true},
		{today: "2027-01-01", phase: "expired", active: false},
	}
	for _, test := range cases {
		key, active, err := customQuotaPeriodKey("2026-12-18", "2026-12-31", test.today)
		if err != nil {
			t.Fatalf("date %s: %v", test.today, err)
		}
		if active != test.active || !strings.HasSuffix(key, ":"+test.phase) {
			t.Errorf("date %s: got key=%q active=%v, want phase=%s active=%v", test.today, key, active, test.phase, test.active)
		}
	}
}

func hasCall(calls [][]string, expected ...string) bool {
	for _, call := range calls {
		if len(call) != len(expected) {
			continue
		}
		match := true
		for i := range expected {
			if call[i] != expected[i] {
				match = false
				break
			}
		}
		if match {
			return true
		}
	}
	return false
}

func TestRunOnceAppliesIPv6BlockOnSameTickAsQuotaExhaustion(t *testing.T) {
	base := t.TempDir()
	clientsDir := filepath.Join(base, "clients")
	if err := os.MkdirAll(clientsDir, 0700); err != nil {
		t.Fatal(err)
	}
	mac := "aa:bb:cc:dd:ee:11"
	if err := os.WriteFile(filepath.Join(clientsDir, mac+".conf"),
		[]byte("ap0|10.65.176.55|"+mac+"|0|0|1000|53999|0|daily|block\n"), 0600); err != nil {
		t.Fatal(err)
	}
	// Seed state as "active" with accumulated bytes already above the 1000-byte quota.
	if err := os.WriteFile(filepath.Join(clientsDir, mac+".state"),
		[]byte("2000 0 0 0 active 0 2026-12-21\n"), 0600); err != nil {
		t.Fatal(err)
	}

	runner := &fakeRunner{
		tetheringOutput: "  ap0 - TetheredState\n",
	}
	eng := newEngine(base, base)
	eng.runner = runner
	eng.nowFn = func(context.Context) deviceTime {
		tm := time.Date(2026, 12, 21, 1, 0, 0, 0, time.UTC)
		return deviceTime{Unix: tm.Unix(), Date: "2026-12-21", Hour: "01", Minute: 60, Weekday: 1, ISOWeek: "2026-W52", YearMonth: "2026-12"}
	}

	eng.runOnce(context.Background())

	foundV6Block := false
	for _, call := range runner.calls {
		if len(call) > 0 && call[0] == "ip6tables" && containsArg(call, "PR_BLOCK_MAC") && containsArg(call, mac) && containsArg(call, "DROP") {
			foundV6Block = true
			break
		}
	}
	if !foundV6Block {
		t.Fatalf("expected ip6tables PR_BLOCK_MAC DROP for %s on the same tick as quota exhaustion; calls=%v", mac, runner.calls)
	}
}
