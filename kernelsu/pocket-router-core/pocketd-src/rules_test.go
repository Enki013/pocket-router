package main

import (
	"context"
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func TestParseProfileSupportsThrottleAction(t *testing.T) {
	line := "ap0|192.168.43.10|aa:bb:cc:dd:ee:ff|10|5|1048576|12000|0|daily|throttle"
	profile, err := parseProfile(line)
	if err != nil {
		t.Fatalf("parseProfile throttle failed: %v", err)
	}
	if profile.Action != "throttle" || profile.line() != line {
		t.Fatalf("unexpected profile round-trip: %+v (%q)", profile, profile.line())
	}
}

func TestScheduleActiveSameDayAndOvernight(t *testing.T) {
	daytime := ClientSchedule{
		Enabled:   true,
		Mode:      "block",
		StartTime: "09:00",
		EndTime:   "17:30",
		Days:      "12345", // Pzt..Cum
	}
	mon10 := deviceTimeFromTime(time.Date(2026, 12, 21, 10, 0, 0, 0, time.UTC)) // Pzt
	mon1730 := deviceTimeFromTime(time.Date(2026, 12, 21, 17, 30, 0, 0, time.UTC))
	sat10 := deviceTimeFromTime(time.Date(2026, 12, 19, 10, 0, 0, 0, time.UTC)) // Cmt
	if !scheduleActive(daytime, mon10) {
		t.Fatal("Monday 10:00 should be active")
	}
	if scheduleActive(daytime, mon1730) {
		t.Fatal("end time should be exclusive")
	}
	if scheduleActive(daytime, sat10) {
		t.Fatal("Saturday should not match weekday schedule")
	}

	overnight := ClientSchedule{
		Enabled:   true,
		Mode:      "throttle",
		StartTime: "23:00",
		EndTime:   "07:00",
		Days:      "7", // Sunday night only (includes Monday morning 00:00..06:59)
	}
	sun2330 := deviceTimeFromTime(time.Date(2026, 12, 20, 23, 30, 0, 0, time.UTC)) // Sun
	mon0600 := deviceTimeFromTime(time.Date(2026, 12, 21, 6, 0, 0, 0, time.UTC))   // Mon morning
	mon0700 := deviceTimeFromTime(time.Date(2026, 12, 21, 7, 0, 0, 0, time.UTC))
	sun0600 := deviceTimeFromTime(time.Date(2026, 12, 20, 6, 0, 0, 0, time.UTC)) // Spillover from Sat night
	if !scheduleActive(overnight, sun2330) {
		t.Fatal("Sunday 23:30 should be active")
	}
	if !scheduleActive(overnight, mon0600) {
		t.Fatal("Monday 06:00 should be active from Sunday overnight window")
	}
	if scheduleActive(overnight, mon0700) {
		t.Fatal("Monday 07:00 should not be active")
	}
	if scheduleActive(overnight, sun0600) {
		t.Fatal("Sunday 06:00 belongs to Saturday night and must not match")
	}
}

func TestEffectivePolicyPrecedence(t *testing.T) {
	dt := deviceTimeFromTime(time.Date(2026, 12, 21, 23, 30, 0, 0, time.UTC))
	baseProfile := Profile{DownMbps: 10, UpMbps: 5, Quota: 1000, Action: "throttle"}
	rules := ClientRules{
		ThrottleMbps: 2,
		Schedule: ClientSchedule{
			Enabled:      true,
			Mode:         "throttle",
			StartTime:    "23:00",
			EndTime:      "07:00",
			Days:         "1234567",
			ThrottleMbps: 4,
		},
	}

	// Quota + schedule throttling: lowest speed (2 Mbit/s) wins.
	blocked, down, up, reason := effectivePolicy(baseProfile, rules, true, dt)
	if blocked || down != 2 || up != 2 || reason != "quota_throttle" {
		t.Fatalf("got blocked=%v down=%d up=%d reason=%q", blocked, down, up, reason)
	}

	// When quota is not exhausted, only schedule speed applies (4 Mbit/s).
	blocked, down, up, reason = effectivePolicy(baseProfile, rules, false, dt)
	if blocked || down != 4 || up != 4 || reason != "schedule_throttle" {
		t.Fatalf("got blocked=%v down=%d up=%d reason=%q", blocked, down, up, reason)
	}

	// Timed block overrides throttling.
	rules.BlockUntilEpoch = dt.Unix + 60
	blocked, _, _, reason = effectivePolicy(baseProfile, rules, true, dt)
	if !blocked || reason != "timed_block" {
		t.Fatalf("expected timed_block, got blocked=%v reason=%q", blocked, reason)
	}
}

func TestProcessProfileQuotaThrottleAndTimedBlockExpiry(t *testing.T) {
	base := t.TempDir()
	clients := filepath.Join(base, "clients")
	if err := os.MkdirAll(clients, 0700); err != nil {
		t.Fatal(err)
	}
	profilePath := filepath.Join(clients, "aa:bb:cc:dd:ee:ff.conf")
	rulesPath := filepath.Join(clients, "aa:bb:cc:dd:ee:ff.rules.json")
	statePath := filepath.Join(clients, "aa:bb:cc:dd:ee:ff.state")
	statusPath := filepath.Join(clients, "aa:bb:cc:dd:ee:ff.status.json")

	if err := atomicWrite(profilePath, "ap0|192.168.43.10|aa:bb:cc:dd:ee:ff|20|10|500|12000|0|daily|throttle\n", 0600); err != nil {
		t.Fatal(err)
	}
	if err := atomicWrite(statePath, "0 0 0 0 active 0 2026-12-20\n", 0600); err != nil {
		t.Fatal(err)
	}
	if err := writeClientRules(rulesPath, ClientRules{ThrottleMbps: 2}); err != nil {
		t.Fatal(err)
	}

	dt := deviceTimeFromTime(time.Date(2026, 12, 20, 12, 0, 0, 0, time.UTC))
	runner := &fakeRunner{}
	engine := newEngine(base, t.TempDir())
	engine.runner = runner

	// fakeRunner returns 500 + 200 bytes, exhausting the 500-byte quota -> throttle to 2 Mbit/s.
	engine.processProfile(context.Background(), profilePath, "ap0", dt)
	sawThrottle := false
	for _, call := range runner.calls {
		if containsArg(call, "2mbit") && containsArg(call, "police") {
			sawThrottle = true
		}
	}
	if !sawThrottle {
		t.Fatalf("expected 2mbit throttle filter after quota exhaustion: %v", runner.calls)
	}
	rawStatus, err := os.ReadFile(statusPath)
	if err != nil {
		t.Fatal(err)
	}
	var st policyRuntimeStatus
	if err := json.Unmarshal(rawStatus, &st); err != nil {
		t.Fatal(err)
	}
	if st.ActiveReason != "quota_throttle" || st.EffectiveDownMbps != 2 || st.EffectiveUpMbps != 2 {
		t.Fatalf("unexpected status after throttle: %+v", st)
	}

	// Expired timed block should be cleared automatically.
	if err := writeClientRules(rulesPath, ClientRules{ThrottleMbps: 2, BlockUntilEpoch: dt.Unix - 1}); err != nil {
		t.Fatal(err)
	}
	engine.processProfile(context.Background(), profilePath, "ap0", dt)
	if reloaded := loadClientRules(rulesPath); reloaded.BlockUntilEpoch != 0 {
		t.Fatalf("expired timed block was not cleared: %+v", reloaded)
	}
}

func TestSyncGlobalRateLimitAndThrottle(t *testing.T) {
	base := t.TempDir()
	runner := &fakeRunner{}
	engine := newEngine(base, t.TempDir())
	engine.netDevPath = ""
	engine.runner = runner
	dt := deviceTimeFromTime(time.Date(2026, 12, 20, 12, 0, 0, 0, time.UTC))

	// Shared aggregate speed limit must still apply when shared quota is disabled.
	if err := writeGlobalPolicy(base, GlobalPolicy{Enabled: false, Period: "monthly", Action: "block", DownMbps: 40, UpMbps: 15, ThrottleMbps: 2}); err != nil {
		t.Fatal(err)
	}
	engine.evaluateGlobalPolicy(context.Background(), "ap0", nil, dt)
	sawDown, sawUp := false, false
	for _, call := range runner.calls {
		line := strings.Join(call, " ")
		if strings.Contains(line, "egress protocol all pref 500") && strings.Contains(line, "rate 40mbit") && strings.Contains(line, "drop/continue") {
			sawDown = true
		}
		if strings.Contains(line, "ingress protocol all pref 500") && strings.Contains(line, "rate 15mbit") && strings.Contains(line, "drop/continue") {
			sawUp = true
		}
	}
	if !sawDown || !sawUp {
		t.Fatalf("expected global pref 500 filters (40/15), got calls: %v", runner.calls)
	}

	// When shared quota exhausts in throttle mode, speed should drop to 2 Mbit/s.
	profile := writeTestClient(t, base, "aa:bb:cc:dd:ee:ff", "5000 0 0 0 active 0 total")
	if err := writeGlobalPolicy(base, GlobalPolicy{Enabled: true, Quota: 1000, Period: "total", Action: "throttle", DownMbps: 40, UpMbps: 15, ThrottleMbps: 2}); err != nil {
		t.Fatal(err)
	}
	runner.calls = nil
	engine.evaluateGlobalPolicy(context.Background(), "ap0", []string{profile}, dt)
	sawThrottled := false
	for _, call := range runner.calls {
		line := strings.Join(call, " ")
		if strings.Contains(line, "pref 500") && strings.Contains(line, "rate 2mbit") && strings.Contains(line, "drop/continue") {
			sawThrottled = true
		}
	}
	if !sawThrottled {
		t.Fatalf("expected global throttle filter (2mbit), got calls: %v", runner.calls)
	}
}
