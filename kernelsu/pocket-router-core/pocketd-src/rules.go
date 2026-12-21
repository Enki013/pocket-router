package main

import (
	"context"
	"encoding/json"
	"os"
	"os/exec"
	"strconv"
	"strings"
	"time"
)

// deviceTime represents the current timestamp in the Android device's local timezone.
// Because Go's static TZ defaults do not always track Android timezone changes,
// the `date` command is used when available.
type deviceTime struct {
	Unix      int64
	Date      string // YYYY-MM-DD
	Hour      string // HH (00..23)
	Minute    int    // 0..1439
	Weekday   int    // 1=Pazartesi .. 7=Pazar
	ISOWeek   string // YYYY-Www
	YearMonth string // YYYY-MM
}

func deviceTimeFromTime(now time.Time) deviceTime {
	year, week := now.ISOWeek()
	wd := int(now.Weekday())
	if wd == 0 {
		wd = 7
	}
	return deviceTime{
		Unix:      now.Unix(),
		Date:      now.Format("2006-01-02"),
		Hour:      now.Format("15"),
		Minute:    now.Hour()*60 + now.Minute(),
		Weekday:   wd,
		ISOWeek:   strconv.Itoa(year) + "-W" + twoDigits(week),
		YearMonth: now.Format("2006-01"),
	}
}

func twoDigits(n int) string {
	if n < 10 {
		return "0" + strconv.Itoa(n)
	}
	return strconv.Itoa(n)
}

func readDeviceTime(ctx context.Context) deviceTime {
	output, err := exec.CommandContext(ctx, "date", "+%s|%Y-%m-%d|%H|%M|%u|%G-W%V").Output()
	if err != nil {
		return deviceTimeFromTime(time.Now())
	}
	parts := strings.Split(strings.TrimSpace(string(output)), "|")
	if len(parts) != 6 || len(parts[1]) < 7 {
		return deviceTimeFromTime(time.Now())
	}
	unix, err1 := strconv.ParseInt(parts[0], 10, 64)
	hour, err2 := strconv.Atoi(parts[2])
	min, err3 := strconv.Atoi(parts[3])
	wd, err4 := strconv.Atoi(parts[4])
	if err1 != nil || err2 != nil || err3 != nil || err4 != nil || hour < 0 || hour > 23 || min < 0 || min > 59 || wd < 1 || wd > 7 {
		return deviceTimeFromTime(time.Now())
	}
	return deviceTime{
		Unix:      unix,
		Date:      parts[1],
		Hour:      parts[2],
		Minute:    hour*60 + min,
		Weekday:   wd,
		ISOWeek:   parts[5],
		YearMonth: parts[1][:7],
	}
}

func (e *Engine) now(ctx context.Context) deviceTime {
	if e.nowFn != nil {
		return e.nowFn(ctx)
	}
	return readDeviceTime(ctx)
}

// ClientSchedule defines a daily/weekly time window rule for a device.
type ClientSchedule struct {
	Enabled      bool   `json:"enabled"`
	Mode         string `json:"mode,omitempty"`         // "block" | "throttle"
	StartTime    string `json:"startTime,omitempty"`    // "HH:MM"
	EndTime      string `json:"endTime,omitempty"`      // "HH:MM"
	Days         string `json:"days,omitempty"`         // subset of "1234567" (1=Mon..7=Sun)
	ThrottleMbps int64  `json:"throttleMbps,omitempty"` // 1..1000
}

// ClientRules holds optional extra policy rules stored in clients/<mac>.rules.json
// alongside clients/<mac>.conf.
type ClientRules struct {
	ThrottleMbps    int64          `json:"throttleMbps,omitempty"`    // speed when quota exhausted (1..1000, default 1)
	BlockUntilEpoch int64          `json:"blockUntilEpoch,omitempty"` // UNIX seconds; 0 = none
	Schedule        ClientSchedule `json:"schedule,omitempty"`
}

func defaultClientRules() ClientRules {
	return ClientRules{ThrottleMbps: 1}
}

func normalizeClientRules(rules ClientRules) ClientRules {
	if rules.ThrottleMbps < 1 || rules.ThrottleMbps > 1000 {
		rules.ThrottleMbps = 1
	}
	if rules.BlockUntilEpoch < 0 {
		rules.BlockUntilEpoch = 0
	}
	if rules.Schedule.Mode != "block" && rules.Schedule.Mode != "throttle" {
		rules.Schedule.Mode = "block"
	}
	if rules.Schedule.ThrottleMbps < 1 || rules.Schedule.ThrottleMbps > 1000 {
		rules.Schedule.ThrottleMbps = 1
	}
	return rules
}

func loadClientRules(path string) ClientRules {
	data, err := os.ReadFile(path)
	if err != nil {
		return defaultClientRules()
	}
	rules := defaultClientRules()
	if err := json.Unmarshal(data, &rules); err != nil {
		logf("skip invalid client rules %s: %v", path, err)
		return defaultClientRules()
	}
	return normalizeClientRules(rules)
}

func writeClientRules(path string, rules ClientRules) error {
	rules = normalizeClientRules(rules)
	data, err := json.Marshal(rules)
	if err != nil {
		return err
	}
	return atomicWrite(path, string(data)+"\n", 0600)
}

func parseClockMinute(hhmm string) (int, bool) {
	if len(hhmm) != 5 || hhmm[2] != ':' {
		return 0, false
	}
	h, err1 := strconv.Atoi(hhmm[:2])
	m, err2 := strconv.Atoi(hhmm[3:])
	if err1 != nil || err2 != nil || h < 0 || h > 23 || m < 0 || m > 59 {
		return 0, false
	}
	return h*60 + m, true
}

func prevWeekday(wd int) int {
	if wd <= 1 {
		return 7
	}
	return wd - 1
}

func weekdaySelected(days string, wd int) bool {
	if wd < 1 || wd > 7 {
		return false
	}
	return strings.ContainsRune(days, rune('0'+wd))
}

// scheduleActive reports whether the schedule is active at the given local time.
// Overnight windows (e.g. 23:00–07:00) are supported.
func scheduleActive(s ClientSchedule, dt deviceTime) bool {
	if !s.Enabled || s.Days == "" {
		return false
	}
	startMin, ok1 := parseClockMinute(s.StartTime)
	endMin, ok2 := parseClockMinute(s.EndTime)
	if !ok1 || !ok2 || startMin == endMin {
		return false
	}
	if startMin < endMin {
		return weekdaySelected(s.Days, dt.Weekday) && dt.Minute >= startMin && dt.Minute < endMin
	}
	// Overnight window: evening portion matches today, morning portion matches yesterday.
	if dt.Minute >= startMin {
		return weekdaySelected(s.Days, dt.Weekday)
	}
	if dt.Minute < endMin {
		return weekdaySelected(s.Days, prevWeekday(dt.Weekday))
	}
	return false
}

func capSpeed(current, capMbps int64) int64 {
	if capMbps <= 0 {
		return current
	}
	if current <= 0 || capMbps < current {
		return capMbps
	}
	return current
}

// effectivePolicy combines profile, quota state, timed block, and schedule
// to compute the active block flag and speed limits.
func effectivePolicy(profile Profile, rules ClientRules, exhausted bool, dt deviceTime) (blocked bool, downMbps, upMbps int64, activeReason string) {
	return effectivePolicyWithGroup(profile, rules, nil, exhausted, dt)
}

// effectivePolicyWithGroup merges per-device policy with optional device group
// defaults. Per-device block/schedule/speed rules always take precedence over group settings.
func effectivePolicyWithGroup(profile Profile, rules ClientRules, group *DeviceGroup, exhausted bool, dt deviceTime) (blocked bool, downMbps, upMbps int64, activeReason string) {
	rules = normalizeClientRules(rules)
	timedBlock := rules.BlockUntilEpoch > 0 && dt.Unix < rules.BlockUntilEpoch
	schedOn := scheduleActive(rules.Schedule, dt)
	groupSchedOn := !rules.Schedule.Enabled && group != nil && scheduleActive(group.Schedule, dt)
	quotaHit := exhausted && profile.Quota > 0

	switch {
	case profile.Blocked:
		return true, 0, 0, "manual_block"
	case timedBlock:
		return true, 0, 0, "timed_block"
	case quotaHit && profile.Action == "block":
		return true, 0, 0, "quota_block"
	case schedOn && rules.Schedule.Mode == "block":
		return true, 0, 0, "schedule_block"
	case groupSchedOn && group.Schedule.Mode == "block":
		return true, 0, 0, "group_schedule_block"
	}

	downMbps = profile.DownMbps
	upMbps = profile.UpMbps
	if downMbps == 0 && group != nil && group.DownMbps > 0 {
		downMbps = group.DownMbps
		activeReason = "group_limit"
	}
	if upMbps == 0 && group != nil && group.UpMbps > 0 {
		upMbps = group.UpMbps
		if activeReason == "" {
			activeReason = "group_limit"
		}
	}
	if quotaHit && profile.Action == "throttle" {
		downMbps = capSpeed(downMbps, rules.ThrottleMbps)
		upMbps = capSpeed(upMbps, rules.ThrottleMbps)
		activeReason = "quota_throttle"
	}
	if schedOn && rules.Schedule.Mode == "throttle" {
		downMbps = capSpeed(downMbps, rules.Schedule.ThrottleMbps)
		upMbps = capSpeed(upMbps, rules.Schedule.ThrottleMbps)
		if activeReason == "" || activeReason == "group_limit" {
			activeReason = "schedule_throttle"
		}
	} else if groupSchedOn && group.Schedule.Mode == "throttle" {
		downMbps = capSpeed(downMbps, group.Schedule.ThrottleMbps)
		upMbps = capSpeed(upMbps, group.Schedule.ThrottleMbps)
		if activeReason == "" || activeReason == "group_limit" {
			activeReason = "group_schedule_throttle"
		}
	}
	return false, downMbps, upMbps, activeReason
}
