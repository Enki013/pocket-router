package main

import (
	"context"
	"fmt"
	"os"
	"path/filepath"
	"testing"
	"time"
)

type fakeWANRuleRunner struct {
	rules string
}

func (f fakeWANRuleRunner) Run(_ context.Context, name string, args ...string) (string, error) {
	if name == "ip" && len(args) >= 3 && args[0] == "-4" && args[1] == "rule" && args[2] == "show" {
		return f.rules, nil
	}
	return "", nil
}

func TestParseTetherUpstreamInterface(t *testing.T) {
	cases := []struct {
		name    string
		output  string
		hotspot string
		want    string
	}{
		{"single_mobile", "  Current upstream interface(s): [ccmni1]\n", "ap0", "ccmni1"},
		{"multiple", "  Current upstream interface(s): [ccmni2, wlan0]\n", "ap0", "ccmni2"},
		{"skips_hotspot_and_dummy", "  Current upstream interface(s): [ap0, dummy0, ccmni1]\n", "ap0", "ccmni1"},
		{"empty", "  Current upstream interface(s): []\n", "ap0", ""},
		{"missing", "  Upstream wanted: false\n", "ap0", ""},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			if got := parseTetherUpstreamInterface(tc.output, tc.hotspot); got != tc.want {
				t.Fatalf("got %q, want %q", got, tc.want)
			}
		})
	}
}

func TestParseSystemDefaultRuleInterface(t *testing.T) {
	rules := `0:	from all lookup local
11000:	from all iif lo oif dummy0 uidrange 0-0 lookup dummy0
21000:	from all iif ap0 lookup ccmni1
29040:	from all fwmark 0x0/0xffff iif lo uidrange 10177-10177 lookup 190
31000:	from all fwmark 0x0/0xffff iif lo lookup ccmni1
32000:	from all unreachable`
	if got := parseSystemDefaultRuleInterface(rules, "ap0"); got != "ccmni1" {
		t.Fatalf("expected ccmni1, got %q", got)
	}
	if got := parseSystemDefaultRuleInterface("31000: from all iif lo lookup dummy0\n", "ap0"); got != "" {
		t.Fatalf("expected dummy0 to be ignored, got %q", got)
	}
}

func TestDetectDefaultWANInterfacePriority(t *testing.T) {
	dir := t.TempDir()
	routeFile := filepath.Join(dir, "route")
	_ = os.WriteFile(routeFile, []byte("Iface\tDestination\tGateway\neth0\t00000000\t0100000A\n"), 0600)

	e := newEngine(dir, t.TempDir())
	e.routeFilePath = routeFile
	e.runner = fakeWANRuleRunner{rules: "21000: from all iif ap0 lookup ccmni2\n31000: from all fwmark 0x0/0xffff iif lo lookup ccmni3\n"}

	// 1. Active WAN override wins.
	e.setActiveWANInterface("wlan0")
	if got := e.detectDefaultWANInterface(context.Background(), "ap0", "Current upstream interface(s): [ccmni1]"); got != "wlan0" {
		t.Fatalf("expected active WAN wlan0, got %q", got)
	}

	// 2. dumpsys tethering upstream wins over ip rule and /proc/net/route.
	e.setActiveWANInterface("")
	if got := e.detectDefaultWANInterface(context.Background(), "ap0", "Current upstream interface(s): [ccmni1]"); got != "ccmni1" {
		t.Fatalf("expected tether upstream ccmni1, got %q", got)
	}

	// 3. ip rule hotspot upstream table wins when dumpsys lacks upstream.
	if got := e.detectDefaultWANInterface(context.Background(), "ap0", ""); got != "ccmni2" {
		t.Fatalf("expected ip rule hotspot upstream ccmni2, got %q", got)
	}

	// 4. System default ip rule wins when hotspot is off.
	if got := e.detectDefaultWANInterface(context.Background(), "", ""); got != "ccmni3" {
		t.Fatalf("expected system default ip rule ccmni3, got %q", got)
	}

	// 5. /proc/net/route fallback when ip rule has no default interface.
	e.runner = fakeWANRuleRunner{rules: "0: from all lookup local\n"}
	if got := e.detectDefaultWANInterface(context.Background(), "", ""); got != "eth0" {
		t.Fatalf("expected /proc/net/route fallback eth0, got %q", got)
	}
}

func TestUpdateLiveRatesAndroidPolicyRoutedWANAndSwitchReset(t *testing.T) {
	dir := t.TempDir()
	netDev := filepath.Join(dir, "net_dev")
	routeFile := filepath.Join(dir, "route")
	// Real Android /proc/net/route has no 00000000 default route.
	_ = os.WriteFile(routeFile, []byte("Iface\tDestination\tGateway\nccmni1\t0000000A\t00000000\nap0\t00DF2F0A\t00000000\n"), 0600)

	writeDev := func(ccmni1Rx, ccmni1Tx, ccmni2Rx, ccmni2Tx int64) {
		body := fmt.Sprintf(
			"Inter-|\n face |\nccmni1: %d 10 0 0 0 0 0 0 %d 5 0 0 0 0 0 0\nccmni2: %d 10 0 0 0 0 0 0 %d 5 0 0 0 0 0 0\n   ap0: 100 1 0 0 0 0 0 0 200 1 0 0 0 0 0 0\n",
			ccmni1Rx, ccmni1Tx, ccmni2Rx, ccmni2Tx,
		)
		if err := os.WriteFile(netDev, []byte(body), 0600); err != nil {
			t.Fatal(err)
		}
	}

	e := newEngine(dir, t.TempDir())
	e.netDevPath = netDev
	e.routeFilePath = routeFile
	e.runner = fakeWANRuleRunner{}

	tether1 := "Current upstream interface(s): [ccmni1]\n"
	writeDev(5_000_000, 1_000_000, 9_000_000, 3_000_000)
	e.updateLiveRates(context.Background(), "ap0", tether1)

	e.webPanel.rateMu.Lock()
	if e.webPanel.lastWANIface != "ccmni1" || e.webPanel.cachedWANCnt != [2]int64{5_000_000, 1_000_000} {
		t.Fatalf("unexpected initial WAN snapshot: iface=%q cnt=%v", e.webPanel.lastWANIface, e.webPanel.cachedWANCnt)
	}
	e.webPanel.prevSampleAt = time.Now().Add(-2 * time.Second)
	e.webPanel.rateMu.Unlock()

	writeDev(5_200_000, 1_040_000, 9_000_000, 3_000_000)
	e.updateLiveRates(context.Background(), "ap0", tether1)

	e.webPanel.rateMu.Lock()
	dl, ul := e.webPanel.cachedWANRate[0], e.webPanel.cachedWANRate[1]
	e.webPanel.rateMu.Unlock()
	if dl < 50_000 || dl > 200_000 || ul < 10_000 || ul > 40_000 {
		t.Fatalf("unexpected WAN rates after 2s delta: dl=%d ul=%d", dl, ul)
	}

	// Switch upstream to ccmni2: rate must reset to 0 (no bogus 9 MB / 2s spike).
	e.webPanel.rateMu.Lock()
	e.webPanel.prevSampleAt = time.Now().Add(-2 * time.Second)
	e.webPanel.rateMu.Unlock()
	tether2 := "Current upstream interface(s): [ccmni2]\n"
	e.updateLiveRates(context.Background(), "ap0", tether2)

	e.webPanel.rateMu.Lock()
	swIface := e.webPanel.lastWANIface
	swRate := e.webPanel.cachedWANRate
	swCnt := e.webPanel.cachedWANCnt
	e.webPanel.rateMu.Unlock()
	if swIface != "ccmni2" || swRate != [2]int64{0, 0} || swCnt != [2]int64{9_000_000, 3_000_000} {
		t.Fatalf("expected clean reset on WAN switch: iface=%q rate=%v cnt=%v", swIface, swRate, swCnt)
	}
}
