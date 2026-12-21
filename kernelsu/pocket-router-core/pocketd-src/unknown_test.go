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

type unknownTestRunner struct {
	tetheringOut string
	neighOut     string
	cmds         []string
}

func (r *unknownTestRunner) Run(_ context.Context, name string, args ...string) (string, error) {
	r.cmds = append(r.cmds, name+" "+strings.Join(args, " "))
	if name == "dumpsys" && len(args) == 1 && args[0] == "tethering" {
		return r.tetheringOut, nil
	}
	if name == "ip" && len(args) >= 3 && args[1] == "neigh" {
		return r.neighOut, nil
	}
	if name == "iptables" && len(args) >= 3 && args[1] == "-S" {
		return "", nil
	}
	return "", nil
}

func TestParseTetheringClientsAndPreference(t *testing.T) {
	out := `
  ap0 - TetheredState
  Client Information:
    client: /10.52.93.10 (AA:BB:CC:DD:EE:01)
    client: /10.52.93.11 (aa:bb:cc:dd:ee:01)
    client: /10.52.93.12 (11:22:33:44:55:66)
`
	clients := parseTetheringClients(out)
	if len(clients) != 2 {
		t.Fatalf("expected 2 unique clients, got %+v", clients)
	}
	if clients[0].MAC != "aa:bb:cc:dd:ee:01" || clients[0].IP != "10.52.93.10" {
		t.Fatalf("unexpected first client: %+v", clients[0])
	}
	used := map[int]bool{}
	p1 := allocateTCPreference("11:22:33:44:55:66", used)
	used[p1] = true
	p2 := allocateTCPreference("11:22:33:44:55:66", used)
	if p1 < 1000 || p1 > 60000 || p2 < 1000 || p2 > 60000 || p1 == p2 {
		t.Fatalf("invalid allocated preferences: p1=%d p2=%d", p1, p2)
	}
}

func TestEvaluateUnknownClientsAutoBlocksAndProtectsExisting(t *testing.T) {
	base := t.TempDir()
	clientsDir := filepath.Join(base, "clients")
	if err := os.MkdirAll(clientsDir, 0700); err != nil {
		t.Fatal(err)
	}
	// Existing profile must be preserved even if absent from knownMacs.
	existing := Profile{Interface: "ap0", IPv4: "10.52.93.20", MAC: "aa:bb:cc:dd:ee:02", Preference: 1500, Period: "total", Action: "block"}
	if err := atomicWrite(filepath.Join(clientsDir, "aa:bb:cc:dd:ee:02.conf"), existing.line()+"\n", 0600); err != nil {
		t.Fatal(err)
	}
	policy := UnknownPolicy{BlockUnknown: true, KnownMacs: []string{"aa:bb:cc:dd:ee:01"}}
	raw, _ := json.Marshal(policy)
	if err := atomicWrite(unknownPolicyPath(base), string(raw)+"\n", 0600); err != nil {
		t.Fatal(err)
	}

	runner := &unknownTestRunner{
		tetheringOut: "ap0 - TetheredState\nclient: /10.52.93.20 (aa:bb:cc:dd:ee:02)\nclient: /10.52.93.77 (11:22:33:44:55:66)\n",
		neighOut:     "10.52.93.88 dev ap0 lladdr 99:88:77:66:55:44 FAILED\n",
	}
	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.nowFn = func(context.Context) deviceTime { return deviceTimeFromTime(time.Unix(1700000000, 0)) }

	engine.runOnce(context.Background())

	// Existing profile must remain unblocked.
	existingData, _ := os.ReadFile(filepath.Join(clientsDir, "aa:bb:cc:dd:ee:02.conf"))
	existingProf, err := parseProfile(string(existingData))
	if err != nil || existingProf.Blocked {
		t.Fatalf("existing profile must remain unblocked: %+v err=%v", existingProf, err)
	}

	// New client must be blocked on the same tick.
	newData, err := os.ReadFile(filepath.Join(clientsDir, "11:22:33:44:55:66.conf"))
	if err != nil {
		t.Fatalf("expected auto-block profile to be created: %v", err)
	}
	newProf, err := parseProfile(string(newData))
	if err != nil || !newProf.Blocked || newProf.IPv4 != "10.52.93.77" {
		t.Fatalf("unexpected auto-blocked profile: %+v err=%v", newProf, err)
	}

	// FAILED neighbor engellenmemeli.
	if _, err := os.Stat(filepath.Join(clientsDir, "99:88:77:66:55:44.conf")); !os.IsNotExist(err) {
		t.Fatal("FAILED neighbor must not be auto-blocked")
	}

	events := loadUnknownEvents(base)
	if len(events.AutoBlocked) != 1 || events.AutoBlocked[0] != "11:22:33:44:55:66" {
		t.Fatalf("unexpected autoBlocked: %+v", events.AutoBlocked)
	}
	if len(events.Recent) != 1 || !events.Recent[0].Blocked {
		t.Fatalf("unexpected recent events: %+v", events.Recent)
	}

	// Once unblocked by the user, the next tick must not block it again.
	newProf.Blocked = false
	_ = atomicWrite(filepath.Join(clientsDir, "11:22:33:44:55:66.conf"), newProf.line()+"\n", 0600)
	engine.runOnce(context.Background())

	afterData, _ := os.ReadFile(filepath.Join(clientsDir, "11:22:33:44:55:66.conf"))
	afterProf, _ := parseProfile(string(afterData))
	if afterProf.Blocked {
		t.Fatal("unblocked client must not be re-blocked on next tick")
	}
	eventsAfter := loadUnknownEvents(base)
	if len(eventsAfter.Recent) != 1 {
		t.Fatalf("expected no duplicate recent event, got %+v", eventsAfter.Recent)
	}
}

func TestEvaluateUnknownClientsNotifyOnly(t *testing.T) {
	base := t.TempDir()
	clientsDir := filepath.Join(base, "clients")
	if err := os.MkdirAll(clientsDir, 0700); err != nil {
		t.Fatal(err)
	}
	policy := UnknownPolicy{BlockUnknown: false}
	raw, _ := json.Marshal(policy)
	if err := atomicWrite(unknownPolicyPath(base), string(raw)+"\n", 0600); err != nil {
		t.Fatal(err)
	}
	runner := &unknownTestRunner{
		tetheringOut: "ap0 - TetheredState\nclient: /10.52.93.99 (22:33:44:55:66:77)\n",
	}
	engine := newEngine(base, t.TempDir())
	engine.runner = runner
	engine.nowFn = func(context.Context) deviceTime { return deviceTimeFromTime(time.Unix(1700000000, 0)) }
	engine.evaluateUnknownClients(context.Background(), "ap0", runner.tetheringOut, deviceTimeFromTime(time.Unix(1700000000, 0)))

	if _, err := os.Stat(filepath.Join(clientsDir, "22:33:44:55:66:77.conf")); !os.IsNotExist(err) {
		t.Fatal("notify-only mode must not create blocked profile")
	}
	events := loadUnknownEvents(base)
	if len(events.Recent) != 1 || events.Recent[0].Blocked || len(events.AutoBlocked) != 0 {
		t.Fatalf("unexpected notify-only events: %+v", events)
	}
}
