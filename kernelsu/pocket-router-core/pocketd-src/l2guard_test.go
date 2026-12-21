package main

import (
	"context"
	"os/exec"
	"sync"
	"testing"
	"time"
)

func TestParseIwNewStationEvent(t *testing.T) {
	cases := []struct {
		line      string
		wantIface string
		wantMAC   string
		wantOK    bool
	}{
		{
			line:      "ap0 (phy #0): new station 02:a5:9e:c1:4d:99",
			wantIface: "ap0",
			wantMAC:   "02:a5:9e:c1:4d:99",
			wantOK:    true,
		},
		{
			line:      "ap0: new station E6:37:3F:3F:5B:83",
			wantIface: "ap0",
			wantMAC:   "e6:37:3f:3f:5b:83",
			wantOK:    true,
		},
		{
			line:      "ap0 (phy #0): del station 02:a5:9e:c1:4d:99",
			wantOK:    false,
		},
		{
			line:      "ap0 (phy #0): new station not-a-mac",
			wantOK:    false,
		},
		{
			line:   "",
			wantOK: false,
		},
	}
	for _, tc := range cases {
		iface, mac, ok := parseIwNewStationEvent(tc.line)
		if ok != tc.wantOK || iface != tc.wantIface || mac != tc.wantMAC {
			t.Fatalf("parseIwNewStationEvent(%q) = (%q, %q, %v), want (%q, %q, %v)",
				tc.line, iface, mac, ok, tc.wantIface, tc.wantMAC, tc.wantOK)
		}
	}
}

func newTestL2Guard(t *testing.T, base string, nowPtr *time.Time, kicks *[]string, mu *sync.Mutex) *L2Guard {
	t.Helper()
	g := newL2Guard(base, func(_ context.Context, iface, mac string) error {
		mu.Lock()
		*kicks = append(*kicks, iface+":"+mac)
		mu.Unlock()
		return nil
	})
	g.eventCmdFactory = func(context.Context) *exec.Cmd { return nil }
	g.nowFn = func() time.Time { return *nowPtr }
	t.Cleanup(g.Stop)
	return g
}

func TestL2GuardKickClampPersistReloadAndCancel(t *testing.T) {
	base := t.TempDir()
	now := time.Now().Truncate(time.Second)
	var mu sync.Mutex
	var kicks []string

	g := newTestL2Guard(t, base, &now, &kicks, &mu)
	entry, err := g.Kick(context.Background(), "ap0", "02:A5:9E:C1:4D:99", 2)
	if err != nil {
		t.Fatalf("Kick failed: %v", err)
	}
	if entry.RemainingSeconds != minL2KickDurationSec {
		t.Fatalf("expected min clamp %d, got %d", minL2KickDurationSec, entry.RemainingSeconds)
	}
	if entry.MAC != "02:a5:9e:c1:4d:99" || entry.DeauthCount != 1 {
		t.Fatalf("unexpected entry: %+v", entry)
	}

	// Reload from disk in a fresh L2Guard instance
	g2 := newTestL2Guard(t, base, &now, &kicks, &mu)
	snap := g2.Snapshot(now.Unix())
	if len(snap) != 1 || snap[0].MAC != "02:a5:9e:c1:4d:99" || snap[0].UntilEpoch != now.Unix()+minL2KickDurationSec {
		t.Fatalf("unexpected reloaded snapshot: %+v", snap)
	}

	// Cancel removes entry and persists
	if !g2.Cancel("02:a5:9e:c1:4d:99") {
		t.Fatalf("expected Cancel to return true")
	}
	if got := g2.Snapshot(now.Unix()); len(got) != 0 {
		t.Fatalf("expected empty snapshot after cancel, got %+v", got)
	}
	g3 := newTestL2Guard(t, base, &now, &kicks, &mu)
	if got := g3.Snapshot(now.Unix()); len(got) != 0 {
		t.Fatalf("expected empty snapshot after reload, got %+v", got)
	}
}

func TestL2GuardEventCooldownPeriodicRekickAndExpiry(t *testing.T) {
	base := t.TempDir()
	now := time.Unix(1_700_000_000, 0)
	var mu sync.Mutex
	var kicks []string

	g := newTestL2Guard(t, base, &now, &kicks, &mu)
	if _, err := g.Kick(context.Background(), "ap0", "e6:37:3f:3f:5b:83", 60); err != nil {
		t.Fatalf("Kick failed: %v", err)
	}

	// Within cooldown: ignored
	now = now.Add(100 * time.Millisecond)
	g.onNewStationEvent("ap0", "e6:37:3f:3f:5b:83")
	mu.Lock()
	countAfterCooldown := len(kicks)
	mu.Unlock()
	if countAfterCooldown != 1 {
		t.Fatalf("expected cooldown to suppress kick, got %d kicks", countAfterCooldown)
	}

	// After cooldown: immediate event kick
	now = now.Add(300 * time.Millisecond)
	g.onNewStationEvent("ap0", "e6:37:3f:3f:5b:83")
	mu.Lock()
	countAfterEvent := len(kicks)
	mu.Unlock()
	if countAfterEvent != 2 {
		t.Fatalf("expected event kick, got %d kicks", countAfterEvent)
	}

	// Unrelated MAC ignored
	now = now.Add(5 * time.Second)
	g.onNewStationEvent("ap0", "aa:bb:cc:dd:ee:ff")
	mu.Lock()
	countAfterOther := len(kicks)
	mu.Unlock()
	if countAfterOther != 2 {
		t.Fatalf("expected unrelated MAC ignored, got %d kicks", countAfterOther)
	}

	// Periodic safety re-kick after interval
	g.Reconcile(context.Background(), "ap0", now.Unix())
	mu.Lock()
	countAfterPeriodic := len(kicks)
	mu.Unlock()
	if countAfterPeriodic != 3 {
		t.Fatalf("expected periodic safety kick, got %d kicks", countAfterPeriodic)
	}

	// Expiry prunes kick cleanly
	now = now.Add(61 * time.Second)
	g.Reconcile(context.Background(), "ap0", now.Unix())
	if got := g.Snapshot(now.Unix()); len(got) != 0 {
		t.Fatalf("expected expired kick to be pruned, got %+v", got)
	}
}
