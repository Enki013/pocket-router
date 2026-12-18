package main

import "testing"

func TestParseLegacyProfileDefaultsOptionalFields(t *testing.T) {
	profile, err := parseProfile("ap0|192.168.43.2|AA:BB:CC:DD:EE:FF|25|10|1048576|1200")
	if err != nil {
		t.Fatal(err)
	}
	if profile.MAC != "aa:bb:cc:dd:ee:ff" || profile.Period != "total" || profile.Action != "block" || profile.Blocked {
		t.Fatalf("unexpected legacy profile defaults: %+v", profile)
	}
}

func TestProfileRoundTripKeepsPersistedFields(t *testing.T) {
	input := "ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|20|5|1000000|1200|1|weekly|warn"
	profile, err := parseProfile(input)
	if err != nil {
		t.Fatal(err)
	}
	if got := profile.line(); got != input {
		t.Fatalf("round trip changed config: got %q, want %q", got, input)
	}
}

func TestCustomQuotaProfileRoundTrip(t *testing.T) {
	input := "ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|20|0|1000000|1200|0|custom|block|2026-12-18|2026-12-31"
	profile, err := parseProfile(input)
	if err != nil {
		t.Fatal(err)
	}
	if profile.PeriodStartDate != "2026-12-18" || profile.PeriodEndDate != "2026-12-31" {
		t.Fatalf("custom dates were not parsed: %+v", profile)
	}
	if got := profile.line(); got != input {
		t.Fatalf("round trip changed custom config: got %q, want %q", got, input)
	}
}

func TestRejectInvalidCustomQuotaDates(t *testing.T) {
	for _, input := range []string{
		"ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|0|20|1000000|1200|0|custom|block|2026-02-30|2026-12-31",
		"ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|0|20|1000000|1200|0|custom|block|2026-12-31|2026-12-18",
		"ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|0|20|1000000|1200|0|custom|block",
	} {
		if _, err := parseProfile(input); err == nil {
			t.Errorf("expected invalid custom quota profile to be rejected: %q", input)
		}
	}
}

func TestRejectInvalidProfile(t *testing.T) {
	for _, input := range []string{
		"bad iface|192.168.43.2|aa:bb:cc:dd:ee:ff|20|5|1000|1200",
		"ap0|192.168.43.2|not-a-mac|20|5|1000|1200",
		"ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|20|5|1000|999",
		"ap0|192.168.43.2|aa:bb:cc:dd:ee:ff|20|5|1000|1200|0|yearly|block",
	} {
		if _, err := parseProfile(input); err == nil {
			t.Errorf("expected invalid profile to be rejected: %q", input)
		}
	}
}

func TestQuotaStateRoundTrip(t *testing.T) {
	input := "12345 67890 123 456 exhausted 1000 2026-W51"
	state := parseQuotaState(input)
	if got := state.line(); got != input {
		t.Fatalf("round trip changed state: got %q, want %q", got, input)
	}
}

func TestParseTTLFormats(t *testing.T) {
	config, err := parseTTLConfig("1|65|1|65|ap0")
	if err != nil || !config.IPv4Enabled || !config.IPv6Enabled || config.Interface != "ap0" {
		t.Fatalf("unexpected TTL config: %+v, err=%v", config, err)
	}
	client, err := parseTTLClient("AA:BB:CC:DD:EE:FF|custom|64|bypass|63")
	if err != nil || client.MAC != "aa:bb:cc:dd:ee:ff" || client.IPv4TTL != 64 || client.IPv6Mode != "bypass" {
		t.Fatalf("unexpected TTL client: %+v, err=%v", client, err)
	}
}

func TestFixCounterHandlesWrappedKernelCounters(t *testing.T) {
	if got := fixCounter("-1"); got != 4294967295 {
		t.Fatalf("fixCounter(-1) = %d", got)
	}
	if got := fixCounter("-2147483649"); got != 0 {
		t.Fatalf("fixCounter(large negative) = %d", got)
	}
}
