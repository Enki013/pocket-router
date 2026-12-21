package main

import (
	"context"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func TestGlobalPolicyRoundTrip(t *testing.T) {
	input := "1|10737418240|monthly|block||"
	policy, err := parseGlobalPolicy(input)
	if err != nil {
		t.Fatal(err)
	}
	if !policy.Enabled || policy.Quota != 10737418240 || policy.Period != "monthly" || policy.Action != "block" {
		t.Fatalf("unexpected global policy: %+v", policy)
	}
	if got := policy.line(); got != "1|10737418240|monthly|block|||0|0|1" {
		t.Fatalf("round trip changed global policy: got %q", got)
	}
	extended, err := parseGlobalPolicy("1|10737418240|monthly|throttle|||50|20|2")
	if err != nil {
		t.Fatal(err)
	}
	if extended.Action != "throttle" || extended.DownMbps != 50 || extended.UpMbps != 20 || extended.ThrottleMbps != 2 {
		t.Fatalf("unexpected extended global policy: %+v", extended)
	}
	if got := extended.line(); got != "1|10737418240|monthly|throttle|||50|20|2" {
		t.Fatalf("extended round trip mismatch: got %q", got)
	}
}

func TestGlobalCustomPolicyKeepsDates(t *testing.T) {
	policy, err := parseGlobalPolicy("1|1048576|custom|warn|2026-12-01|2026-12-31")
	if err != nil {
		t.Fatal(err)
	}
	if policy.StartDate != "2026-12-01" || policy.EndDate != "2026-12-31" || policy.Action != "warn" {
		t.Fatalf("custom dates were not parsed: %+v", policy)
	}
	if got := policy.line(); got != "1|1048576|custom|warn|2026-12-01|2026-12-31|0|0|1" {
		t.Fatalf("round trip changed custom global policy: got %q", got)
	}
}

func TestRejectInvalidGlobalPolicy(t *testing.T) {
	for _, input := range []string{
		"2|1048576|monthly|block||",
		"1|-5|monthly|block||",
		"1|1048576|yearly|block||",
		"1|1048576|monthly|ignore||",
		"1|1048576|custom|block|2026-12-31|2026-12-01",
		"1|1048576|custom|block||",
		"1|1048576|monthly|block",
	} {
		if _, err := parseGlobalPolicy(input); err == nil {
			t.Errorf("expected invalid global policy to be rejected: %q", input)
		}
	}
}

func TestGlobalPolicyDefaultsToDisabled(t *testing.T) {
	policy, err := parseGlobalPolicy("")
	if err != nil {
		t.Fatal(err)
	}
	if policy.Enabled || policy.Quota != 0 {
		t.Fatalf("empty policy must stay disabled: %+v", policy)
	}
}

func TestLoadGlobalPolicyIgnoresCorruptFile(t *testing.T) {
	base := t.TempDir()
	if err := atomicWrite(globalPolicyPath(base), "garbage|that|is|wrong\n", 0600); err != nil {
		t.Fatal(err)
	}
	policy := loadGlobalPolicy(base)
	if policy.Enabled || policy.Quota != 0 {
		t.Fatalf("corrupt policy must be treated as disabled: %+v", policy)
	}
}

func TestUsageHistoryKeepsHourlyAndDailyBuckets(t *testing.T) {
	base := t.TempDir()
	now := time.Date(2026, 12, 18, 18, 30, 0, 0, time.Local)
	history := loadUsageHistory(base)
	history = addUsageDelta(history, deviceTimeFromTime(now), 100, 50)
	history = addUsageDelta(history, deviceTimeFromTime(now.Add(10*time.Minute)), 100, 50)
	if err := writeUsageHistory(base, history); err != nil {
		t.Fatal(err)
	}

	reloaded := loadUsageHistory(base)
	if len(reloaded.Hourly) != 1 || len(reloaded.Daily) != 1 {
		t.Fatalf("expected one hourly and one daily bucket, got %+v", reloaded)
	}
	if reloaded.Hourly[0].Download != 200 || reloaded.Hourly[0].Upload != 100 {
		t.Fatalf("hourly bucket was not accumulated: %+v", reloaded.Hourly[0])
	}
	if reloaded.Daily[0].Key != "2026-12-18" {
		t.Fatalf("daily key = %q", reloaded.Daily[0].Key)
	}
}

func TestUsageHistoryTrimsOldBuckets(t *testing.T) {
	now := time.Date(2026, 12, 18, 18, 0, 0, 0, time.Local)
	history := usageHistory{}
	for day := 0; day < 40; day++ {
		history = addUsageDelta(history, deviceTimeFromTime(now.AddDate(0, 0, -day)), 1, 1)
	}
	if len(history.Daily) != 30 {
		t.Fatalf("daily buckets = %d, want 30", len(history.Daily))
	}
	if len(history.Hourly) != 24 {
		t.Fatalf("hourly buckets = %d, want 24", len(history.Hourly))
	}
}

func TestGlobalPeriodKeyCoversAllPeriods(t *testing.T) {
	now := time.Date(2026, 12, 18, 18, 0, 0, 0, time.Local)
	cases := []struct {
		policy GlobalPolicy
		want   string
		active bool
	}{
		{GlobalPolicy{Period: "total"}, "total", true},
		{GlobalPolicy{Period: "daily"}, "2026-12-18", true},
		{GlobalPolicy{Period: "weekly"}, "2026-W51", true},
		{GlobalPolicy{Period: "monthly"}, "2026-12", true},
		{GlobalPolicy{Period: "custom", StartDate: "2026-12-01", EndDate: "2026-12-31"}, "custom:2026-12-01:2026-12-31:active", true},
		{GlobalPolicy{Period: "custom", StartDate: "2027-01-01", EndDate: "2027-01-31"}, "custom:2027-01-01:2027-01-31:pending", false},
	}
	for _, test := range cases {
		key, active, err := globalPeriodKey(test.policy, deviceTimeFromTime(now))
		if err != nil {
			t.Fatalf("%s: %v", test.policy.Period, err)
		}
		if key != test.want || active != test.active {
			t.Fatalf("%s: key=%q active=%v, want %q active=%v", test.policy.Period, key, active, test.want, test.active)
		}
	}
}

func TestGlobalQuotaBlockInstalledAndRemoved(t *testing.T) {
	base := t.TempDir()
	if err := os.MkdirAll(filepath.Join(base, "clients"), 0700); err != nil {
		t.Fatal(err)
	}
	profilePath := filepath.Join(base, "clients", "aa-bb-cc-dd-ee-ff.conf")
	if err := atomicWrite(profilePath, "ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|0|0|0|1200|0|total|block\n", 0600); err != nil {
		t.Fatal(err)
	}
	if err := atomicWrite(filepath.Join(base, "clients", "aa-bb-cc-dd-ee-ff.state"), "2000 0 0 0 active 0 total\n", 0600); err != nil {
		t.Fatal(err)
	}
	if err := writeGlobalPolicy(base, GlobalPolicy{Enabled: true, Quota: 1000, Period: "total", Action: "block"}); err != nil {
		t.Fatal(err)
	}

	runner := &fakeRunner{}
	engine := newEngine(base, t.TempDir())
	engine.netDevPath = ""
	engine.runner = runner
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profilePath}, deviceTimeFromTime(time.Now()))

	installed := false
	for _, call := range runner.calls {
		if containsArg(call, "-I") && containsArg(call, globalBlockChain) {
			installed = true
		}
	}
	if !installed {
		t.Fatalf("global quota block was not installed: %v", runner.calls)
	}
	if state, _ := loadGlobalState(base); !state.Exhausted {
		t.Fatal("global state should be marked exhausted after crossing the quota")
	}

	// Block must be removed when the policy is disabled.
	if err := writeGlobalPolicy(base, GlobalPolicy{Enabled: false, Quota: 1000, Period: "total", Action: "block"}); err != nil {
		t.Fatal(err)
	}
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profilePath}, deviceTimeFromTime(time.Now()))
	for _, call := range runner.calls {
		if len(call) >= 5 && call[3] == "-F" && call[4] == globalBlockChain {
			return
		}
	}
	t.Fatalf("global quota block was not flushed after the policy was disabled: %v", runner.calls)
}

func writeTestClient(t *testing.T, base, name, state string) string {
	t.Helper()
	path := filepath.Join(base, "clients", name+".conf")
	if err := os.MkdirAll(filepath.Dir(path), 0700); err != nil {
		t.Fatal(err)
	}
	if err := atomicWrite(path, "ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|0|0|0|1200|0|total|block\n", 0600); err != nil {
		t.Fatal(err)
	}
	if err := atomicWrite(strings.TrimSuffix(path, ".conf")+".state", state+"\n", 0600); err != nil {
		t.Fatal(err)
	}
	return path
}

func TestGlobalPeriodBasePersistsAcrossTicks(t *testing.T) {
	base := t.TempDir()
	profile := writeTestClient(t, base, "aa-bb-cc-dd-ee-ff", "5000 0 0 0 active 0 total")
	if err := writeGlobalPolicy(base, GlobalPolicy{Enabled: true, Quota: 1000, Period: "monthly", Action: "block"}); err != nil {
		t.Fatal(err)
	}
	engine := newEngine(base, t.TempDir())
	engine.netDevPath = ""
	engine.runner = &fakeRunner{}

	// First tick: existing 5000 bytes becomes the period baseline; quota must not trip.
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, deviceTimeFromTime(time.Now()))
	state, ok := loadGlobalState(base)
	if !ok || state.PeriodBase != 5000 || state.Exhausted {
		t.Fatalf("first tick state = %+v", state)
	}
	// Second tick: baseline must hold; a 500-byte increase does not exhaust the quota.
	writeTestClient(t, base, "aa-bb-cc-dd-ee-ff", "5500 0 0 0 active 0 total")
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, deviceTimeFromTime(time.Now()))
	if state, _ = loadGlobalState(base); state.PeriodBase != 5000 || state.Exhausted {
		t.Fatalf("second tick lost the period base: %+v", state)
	}
	// Third tick: quota must exhaust once period usage reaches 1000 bytes.
	writeTestClient(t, base, "aa-bb-cc-dd-ee-ff", "6000 0 0 0 active 0 total")
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, deviceTimeFromTime(time.Now()))
	if state, _ = loadGlobalState(base); !state.Exhausted {
		t.Fatalf("quota should be exhausted after 1000 bytes in the period: %+v", state)
	}
}

func TestUsageHistoryRecordedWhileGlobalPolicyDisabled(t *testing.T) {
	base := t.TempDir()
	profile := writeTestClient(t, base, "aa-bb-cc-dd-ee-ff", "100 50 0 0 active 0 total")
	engine := newEngine(base, t.TempDir())
	engine.netDevPath = ""
	engine.runner = &fakeRunner{}

	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, deviceTimeFromTime(time.Now()))
	if history := loadUsageHistory(base); len(history.Daily) != 0 {
		t.Fatalf("first sample must only set the baseline: %+v", history)
	}
	writeTestClient(t, base, "aa-bb-cc-dd-ee-ff", "300 80 0 0 active 0 total")
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, deviceTimeFromTime(time.Now()))
	history := loadUsageHistory(base)
	if len(history.Daily) != 1 || history.Daily[0].Download != 200 || history.Daily[0].Upload != 30 {
		t.Fatalf("usage history = %+v", history)
	}
	// If the counter decreases (e.g. profile deleted), no bogus delta should be recorded.
	writeTestClient(t, base, "aa-bb-cc-dd-ee-ff", "10 10 0 0 active 0 total")
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, deviceTimeFromTime(time.Now()))
	if history = loadUsageHistory(base); history.Daily[0].Download != 200 || history.Daily[0].Upload != 30 {
		t.Fatalf("counter decrease leaked into history: %+v", history)
	}
}

func writeFakeNetDev(t *testing.T, path string, rxBytes, txBytes int64) {
	t.Helper()
	content := fmt.Sprintf(
		"Inter-|   Receive |  Transmit\n"+
			"gretap0: 999999 0 0 0 0 0 0 0 888888 0 0 0 0 0 0 0\n"+
			"   ap0: %d 10 0 0 0 0 0 0 %d 20 0 0 0 0 0 0\n",
		rxBytes, txBytes,
	)
	if err := os.WriteFile(path, []byte(content), 0600); err != nil {
		t.Fatal(err)
	}
}

func TestNetDevAccountingCountsUnlimitedClientsAndHotspotReset(t *testing.T) {
	base := t.TempDir()
	netDev := filepath.Join(base, "net_dev")
	// Client has no per-device quota/speed; .state remains constant.
	profile := writeTestClient(t, base, "aa-bb-cc-dd-ee-ff", "1000 500 0 0 active 0 total")
	writeFakeNetDev(t, netDev, 4000, 9000)

	engine := newEngine(base, t.TempDir())
	engine.netDevPath = netDev
	engine.runner = &fakeRunner{}
	if err := writeGlobalPolicy(base, GlobalPolicy{Enabled: true, Quota: 1500, Period: "monthly", Action: "warn"}); err != nil {
		t.Fatal(err)
	}

	// First tick: existing ap0 counter is only used as a baseline; no history spike.
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, deviceTimeFromTime(time.Now()))
	state, _ := loadGlobalState(base)
	if state.Down != 1000 || state.Up != 500 || state.PeriodBase != 1500 || state.Exhausted {
		t.Fatalf("seed tick state = %+v", state)
	}

	// Second tick: 800 B download (tx) and 200 B upload (rx) over ap0.
	writeFakeNetDev(t, netDev, 4200, 9800)
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, deviceTimeFromTime(time.Now()))
	state, _ = loadGlobalState(base)
	if state.Down != 1800 || state.Up != 700 || state.Exhausted {
		t.Fatalf("delta tick state = %+v", state)
	}
	history := loadUsageHistory(base)
	if len(history.Daily) != 1 || history.Daily[0].Download != 800 || history.Daily[0].Upload != 200 {
		t.Fatalf("netdev usage history = %+v", history)
	}

	// After hotspot restart the new ap0 counter starts from 0; another 600 B exhausts the 1500 B quota.
	engine.evaluateGlobalPolicy(context.Background(), "", []string{profile}, deviceTimeFromTime(time.Now()))
	writeFakeNetDev(t, netDev, 100, 500)
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, deviceTimeFromTime(time.Now()))
	state, _ = loadGlobalState(base)
	if state.Down != 2300 || state.Up != 800 || !state.Exhausted {
		t.Fatalf("after hotspot restart state = %+v", state)
	}
}

type statefulIptablesRunner struct {
	chains  map[string][]string
	forward map[string][]string
}

func newStatefulIptablesRunner() *statefulIptablesRunner {
	return &statefulIptablesRunner{
		chains:  map[string][]string{},
		forward: map[string][]string{"iptables": {}, "ip6tables": {}},
	}
}

func (s *statefulIptablesRunner) key(tool, chain string) string { return tool + ":" + chain }

func (s *statefulIptablesRunner) Run(_ context.Context, name string, args ...string) (string, error) {
	if (name != "iptables" && name != "ip6tables") || len(args) < 4 || args[0] != "-t" || args[1] != "filter" {
		return "", nil
	}
	op, chain := args[2], args[3]
	k := s.key(name, chain)
	switch op {
	case "-N":
		if _, exists := s.chains[k]; exists {
			return "", fmt.Errorf("iptables: Chain already exists")
		}
		s.chains[k] = []string{}
		return "", nil
	case "-F":
		if _, exists := s.chains[k]; !exists {
			return "", fmt.Errorf("no chain")
		}
		s.chains[k] = []string{}
		return "", nil
	case "-X":
		for _, rule := range s.forward[name] {
			if strings.Contains(rule, "-j "+chain) {
				return "", fmt.Errorf("too many links")
			}
		}
		delete(s.chains, k)
		return "", nil
	case "-A":
		if _, exists := s.chains[k]; !exists {
			return "", fmt.Errorf("no chain")
		}
		rule := "-A " + chain + " " + strings.Join(args[4:], " ")
		s.chains[k] = append(s.chains[k], rule)
		return "", nil
	case "-I":
		if chain == "FORWARD" {
			rule := "-A FORWARD " + strings.Join(args[4:], " ")
			s.forward[name] = append([]string{rule}, s.forward[name]...)
		}
		return "", nil
	case "-D":
		if chain == "FORWARD" {
			target := "-A FORWARD " + strings.Join(args[4:], " ")
			kept := s.forward[name][:0]
			for _, rule := range s.forward[name] {
				if rule != target {
					kept = append(kept, rule)
				}
			}
			s.forward[name] = kept
		}
		return "", nil
	case "-S":
		if chain == "FORWARD" {
			return strings.Join(s.forward[name], "\n"), nil
		}
		rules, exists := s.chains[k]
		if !exists {
			return "", fmt.Errorf("no chain")
		}
		return strings.Join(append([]string{"-N " + chain}, rules...), "\n"), nil
	}
	return "", nil
}

func TestGlobalBlockRemainsActiveAcrossRepeatedTicks(t *testing.T) {
	base := t.TempDir()
	profile := writeTestClient(t, base, "aa-bb-cc-dd-ee-ff", "2000 0 0 0 active 0 total")
	if err := writeGlobalPolicy(base, GlobalPolicy{Enabled: true, Quota: 1000, Period: "total", Action: "block"}); err != nil {
		t.Fatal(err)
	}
	ipt := newStatefulIptablesRunner()
	engine := newEngine(base, t.TempDir())
	engine.netDevPath = ""
	engine.runner = ipt

	// Two consecutive ticks must not empty the chain; DROP must remain in place.
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, deviceTimeFromTime(time.Now()))
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, deviceTimeFromTime(time.Now()))

	for _, tool := range []string{"iptables", "ip6tables"} {
		rules := ipt.chains[ipt.key(tool, globalBlockChain)]
		if len(rules) != 1 || rules[0] != "-A "+globalBlockChain+" -j DROP" {
			t.Fatalf("%s chain lost DROP rule on second tick: %v", tool, rules)
		}
		if len(ipt.forward[tool]) != 2 {
			t.Fatalf("%s FORWARD expected in+out jumps, got: %v", tool, ipt.forward[tool])
		}
	}

	// When policy is disabled, both FORWARD jumps and the chain must be removed.
	if err := writeGlobalPolicy(base, GlobalPolicy{Enabled: false, Quota: 1000, Period: "total", Action: "block"}); err != nil {
		t.Fatal(err)
	}
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, deviceTimeFromTime(time.Now()))
	for _, tool := range []string{"iptables", "ip6tables"} {
		if _, exists := ipt.chains[ipt.key(tool, globalBlockChain)]; exists {
			t.Fatalf("%s chain still exists after disable", tool)
		}
		if len(ipt.forward[tool]) != 0 {
			t.Fatalf("%s FORWARD jumps remain after disable: %v", tool, ipt.forward[tool])
		}
	}
}
