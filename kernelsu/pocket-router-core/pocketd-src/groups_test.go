package main

import (
	"testing"
	"time"
)

func TestNormalizeDeviceGroupsAndGlobalMACDedup(t *testing.T) {
	groups, err := normalizeDeviceGroups([]DeviceGroup{
		{
			ID:          "Kids",
			Name:        "Çocuklar",
			Members:     []string{"AA:BB:CC:DD:EE:02", "aa:bb:cc:dd:ee:01", "aa:bb:cc:dd:ee:01"},
			DownMbps:    5,
			UpMbps:      2,
			DNSMode:     "custom",
			DNSServer:   "1.1.1.3",
			QoSPriority: "low",
		},
		{
			ID:          "guest",
			Name:        "Misafirler",
			Members:     []string{"aa:bb:cc:dd:ee:01", "aa:bb:cc:dd:ee:03"},
			DownMbps:    10,
			UpMbps:      5,
			DNSMode:     "inherit",
			QoSPriority: "normal",
		},
	})
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if len(groups) != 2 {
		t.Fatalf("expected 2 groups, got %d", len(groups))
	}
	if groups[0].ID != "kids" {
		t.Fatalf("expected lowercased id 'kids', got %q", groups[0].ID)
	}
	if len(groups[0].Members) != 2 || groups[0].Members[0] != "aa:bb:cc:dd:ee:01" {
		t.Fatalf("unexpected kids members: %#v", groups[0].Members)
	}
	// aa:bb:cc:dd:ee:01 already belongs to "kids", must be deduped from "guest".
	if len(groups[1].Members) != 1 || groups[1].Members[0] != "aa:bb:cc:dd:ee:03" {
		t.Fatalf("expected cross-group dedup on guest, got %#v", groups[1].Members)
	}

	if _, err := normalizeDeviceGroups([]DeviceGroup{{ID: "bad id!", Name: "x"}}); err == nil {
		t.Fatalf("expected error for invalid group ID")
	}
	if _, err := normalizeDeviceGroups([]DeviceGroup{{ID: "ok", DNSMode: "custom", DNSServer: "not-an-ip"}}); err == nil {
		t.Fatalf("expected error for invalid group custom DNS")
	}
}

func TestEffectiveDNSAndQoSClientsPrecedence(t *testing.T) {
	groups := []DeviceGroup{
		{
			ID:          "kids",
			Members:     []string{"aa:bb:cc:dd:ee:01", "aa:bb:cc:dd:ee:02"},
			DNSMode:     "custom",
			DNSServer:   "1.1.1.3",
			QoSPriority: "low",
		},
	}
	dnsCfg := DNSConfig{
		Clients: []DNSClientRule{
			{MAC: "aa:bb:cc:dd:ee:01", Mode: "bypass"},
		},
	}
	effDNS := effectiveDNSClients(dnsCfg, groups)
	if len(effDNS) != 2 {
		t.Fatalf("expected 2 DNS rules, got %d: %#v", len(effDNS), effDNS)
	}
	if effDNS[0].MAC != "aa:bb:cc:dd:ee:01" || effDNS[0].Mode != "bypass" {
		t.Fatalf("explicit DNS rule should win, got %#v", effDNS[0])
	}
	if effDNS[1].MAC != "aa:bb:cc:dd:ee:02" || effDNS[1].Server != "1.1.1.3" {
		t.Fatalf("group DNS rule should apply, got %#v", effDNS[1])
	}

	qosCfg := QoSConfig{
		Clients: []QoSClientRule{
			{MAC: "aa:bb:cc:dd:ee:01", Priority: "high"},
		},
	}
	effQoS := effectiveQoSClients(qosCfg, groups)
	if len(effQoS) != 2 {
		t.Fatalf("expected 2 QoS rules, got %d: %#v", len(effQoS), effQoS)
	}
	if effQoS[0].Priority != "high" || effQoS[1].Priority != "low" {
		t.Fatalf("unexpected QoS precedence: %#v", effQoS)
	}
}

func TestEffectivePolicyWithGroup(t *testing.T) {
	group := &DeviceGroup{
		ID:       "kids",
		DownMbps: 5,
		UpMbps:   2,
		Schedule: ClientSchedule{
			Enabled:   true,
			Mode:      "block",
			StartTime: "22:00",
			EndTime:   "07:00",
			Days:      "1234567",
		},
	}
	profile := Profile{MAC: "aa:bb:cc:dd:ee:01", DownMbps: 0, UpMbps: 0, Period: "total", Action: "block"}

	dayDT := deviceTimeFromTime(time.Date(2026, 12, 20, 14, 0, 0, 0, time.UTC))
	blocked, down, up, reason := effectivePolicyWithGroup(profile, defaultClientRules(), group, false, dayDT)
	if blocked || down != 5 || up != 2 || reason != "group_limit" {
		t.Fatalf("expected group speed limit (5/2, group_limit), got blocked=%v down=%d up=%d reason=%q", blocked, down, up, reason)
	}

	// Individual speed overrides group speed.
	profileInd := profile
	profileInd.DownMbps = 12
	blocked, down, up, _ = effectivePolicyWithGroup(profileInd, defaultClientRules(), group, false, dayDT)
	if blocked || down != 12 || up != 2 {
		t.Fatalf("expected individual down 12 and group up 2, got %d/%d", down, up)
	}

	// Nighttime triggers group schedule block when client has no individual schedule.
	nightDT := deviceTimeFromTime(time.Date(2026, 12, 20, 23, 30, 0, 0, time.UTC))
	blocked, _, _, reason = effectivePolicyWithGroup(profile, defaultClientRules(), group, false, nightDT)
	if !blocked || reason != "group_schedule_block" {
		t.Fatalf("expected group_schedule_block at night, got blocked=%v reason=%q", blocked, reason)
	}

	// Individual schedule enabled suppresses group schedule.
	indRules := defaultClientRules()
	indRules.Schedule = ClientSchedule{
		Enabled:      true,
		Mode:         "throttle",
		StartTime:    "22:00",
		EndTime:      "07:00",
		Days:         "1234567",
		ThrottleMbps: 1,
	}
	blocked, down, up, reason = effectivePolicyWithGroup(profile, indRules, group, false, nightDT)
	if blocked || down != 1 || up != 1 || reason != "schedule_throttle" {
		t.Fatalf("expected individual schedule throttle to override group block, got blocked=%v %d/%d %q", blocked, down, up, reason)
	}
}
