package main

import (
	"reflect"
	"testing"
)

func TestFreqToChannelAndParseAllowedSAP(t *testing.T) {
	ch, band := freqToChannel(2412)
	if ch != 1 || band != "2.4 GHz" {
		t.Fatalf("2412 => %d %s", ch, band)
	}
	ch, band = freqToChannel(2462)
	if ch != 11 || band != "2.4 GHz" {
		t.Fatalf("2462 => %d %s", ch, band)
	}
	ch, band = freqToChannel(5745)
	if ch != 149 || band != "5 GHz" {
		t.Fatalf("5745 => %d %s", ch, band)
	}
	ch, band = freqToChannel(5955)
	if ch != 1 || band != "6 GHz" {
		t.Fatalf("5955 => %d %s", ch, band)
	}

	raw := `Allowed ch in STA mode:
2412 2437
Allowed ch in SAP mode:
2412 2437 2462 5745 5765
Allowed ch in WiFi-Direct GC mode:
2412 2437 5180`
	got := parseAllowedSAPChannels(raw)
	want := []int{2412, 2437, 2462, 5745, 5765}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("parseAllowedSAPChannels got %v want %v", got, want)
	}
}

func TestParseWifiScanAndAnalyzeCongestion(t *testing.T) {
	raw := `    BSSID              Frequency      RSSI           Age(sec)     SSID                                 Flags
  b8:d4:bc:f0:81:a5       2412        -45            1,234        Home_Net                             [WPA2-PSK-CCMP-128][ESS]
  22:ff:87:63:5e:67       2412        -60            1,234        Neighbor 2.4                         [WPA2-PSK-CCMP-128][ESS]
  fc:3f:fc:6e:f2:8f       2437        -72            1,234        Mid_AP                               [ESS]
  fc:3f:fc:6e:f2:90       5745        -50            1,234        Fast_5G                              [WPA2-PSK-CCMP-128][ESS]
`
	entries := parseWifiScanResults(raw)
	if len(entries) != 4 {
		t.Fatalf("expected 4 entries, got %d: %+v", len(entries), entries)
	}
	if entries[0].SSID != "Home_Net" || entries[1].SSID != "Fast_5G" {
		t.Fatalf("unexpected sort/SSID: %+v", entries)
	}

	allowed := []int{2412, 2437, 2462, 5745, 5765}
	channels, best24, best5 := analyzeChannelCongestion(allowed, entries)
	if len(channels) != 5 {
		t.Fatalf("expected 5 channel stats, got %d", len(channels))
	}
	if best24 != 2462 {
		t.Fatalf("expected cleanest 2.4 GHz channel 2462 (ch 11), got %d", best24)
	}
	if best5 != 5765 {
		t.Fatalf("expected cleanest 5 GHz channel 5765 (ch 153), got %d", best5)
	}
}
