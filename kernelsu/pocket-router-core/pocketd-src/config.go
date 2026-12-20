package main

import (
	"fmt"
	"net"
	"regexp"
	"strconv"
	"strings"
	"time"
)

var ifacePattern = regexp.MustCompile(`^[a-zA-Z0-9_.-]{1,15}$`)
var macPattern = regexp.MustCompile(`^[0-9a-fA-F]{2}(:[0-9a-fA-F]{2}){5}$`)

type Profile struct {
	Interface       string
	IPv4            string
	MAC             string
	DownMbps        int64
	UpMbps          int64
	Quota           int64
	Preference      int
	Blocked         bool
	Period          string
	Action          string
	PeriodStartDate string
	PeriodEndDate   string
}

type QuotaState struct {
	Downloaded   int64
	Uploaded     int64
	PreviousDown int64
	PreviousUp   int64
	Status       string
	PeriodBase   int64
	PeriodKey    string
}

type TTLConfig struct {
	IPv4Enabled bool
	IPv4TTL     int
	IPv6Enabled bool
	IPv6Hop     int
	Interface   string
}

type TTLClient struct {
	MAC      string
	IPv4Mode string
	IPv4TTL  int
	IPv6Mode string
	IPv6Hop  int
}

func parseProfile(line string) (Profile, error) {
	fields := strings.Split(strings.TrimSpace(line), "|")
	if len(fields) < 7 || len(fields) > 12 {
		return Profile{}, fmt.Errorf("profile must contain 7 to 12 fields")
	}

	iface := fields[0]
	address := net.ParseIP(fields[1])
	mac := strings.ToLower(fields[2])
	if !ifacePattern.MatchString(iface) || address == nil || address.To4() == nil || !macPattern.MatchString(mac) {
		return Profile{}, fmt.Errorf("invalid interface, IPv4 address, or MAC address")
	}

	down, err := parseBoundedInt(fields[3], 0, 1000)
	if err != nil {
		return Profile{}, fmt.Errorf("invalid download limit: %w", err)
	}
	up, err := parseBoundedInt(fields[4], 0, 1000)
	if err != nil {
		return Profile{}, fmt.Errorf("invalid upload limit: %w", err)
	}
	quota, err := strconv.ParseInt(fields[5], 10, 64)
	if err != nil || quota < 0 {
		return Profile{}, fmt.Errorf("invalid quota")
	}
	pref, err := parseBoundedInt(fields[6], 1000, 60000)
	if err != nil {
		return Profile{}, fmt.Errorf("invalid tc preference: %w", err)
	}

	blocked := false
	period := "total"
	action := "block"
	if len(fields) > 7 && fields[7] != "" {
		if fields[7] != "0" && fields[7] != "1" {
			return Profile{}, fmt.Errorf("invalid blocked flag")
		}
		blocked = fields[7] == "1"
	}
	if len(fields) > 8 && fields[8] != "" {
		period = fields[8]
	}
	if period != "total" && period != "daily" && period != "weekly" && period != "monthly" && period != "custom" {
		return Profile{}, fmt.Errorf("invalid quota period")
	}
	if len(fields) > 9 && fields[9] != "" {
		action = fields[9]
	}
	if action != "block" && action != "warn" && action != "throttle" {
		return Profile{}, fmt.Errorf("invalid quota action")
	}
	startDate, endDate := "", ""
	if period == "custom" {
		if len(fields) != 12 {
			return Profile{}, fmt.Errorf("custom quota needs start and end dates")
		}
		startDate, endDate = fields[10], fields[11]
		start, startErr := time.Parse("2006-01-02", startDate)
		end, endErr := time.Parse("2006-01-02", endDate)
		if startErr != nil || endErr != nil || start.After(end) {
			return Profile{}, fmt.Errorf("invalid custom quota date range")
		}
	}

	return Profile{
		Interface:       iface,
		IPv4:            address.To4().String(),
		MAC:             mac,
		DownMbps:        int64(down),
		UpMbps:          int64(up),
		Quota:           quota,
		Preference:      pref,
		Blocked:         blocked,
		Period:          period,
		Action:          action,
		PeriodStartDate: startDate,
		PeriodEndDate:   endDate,
	}, nil
}

func (p Profile) line() string {
	blocked := "0"
	if p.Blocked {
		blocked = "1"
	}
	fields := []string{
		p.Interface,
		p.IPv4,
		p.MAC,
		strconv.FormatInt(p.DownMbps, 10),
		strconv.FormatInt(p.UpMbps, 10),
		strconv.FormatInt(p.Quota, 10),
		strconv.Itoa(p.Preference),
		blocked,
		p.Period,
		p.Action,
	}
	if p.Period == "custom" {
		fields = append(fields, p.PeriodStartDate, p.PeriodEndDate)
	}
	return strings.Join(fields, "|")
}

func parseQuotaState(line string) QuotaState {
	fields := strings.Fields(line)
	state := QuotaState{Status: "active", PeriodKey: "total"}
	if len(fields) > 0 {
		state.Downloaded = fixCounter(fields[0])
	}
	if len(fields) > 1 {
		state.Uploaded = fixCounter(fields[1])
	}
	if len(fields) > 2 {
		state.PreviousDown = fixCounter(fields[2])
	}
	if len(fields) > 3 {
		state.PreviousUp = fixCounter(fields[3])
	}
	if len(fields) > 4 && (fields[4] == "active" || fields[4] == "exhausted") {
		state.Status = fields[4]
	}
	if len(fields) > 5 {
		state.PeriodBase = fixCounter(fields[5])
	}
	if len(fields) > 6 && fields[6] != "" {
		state.PeriodKey = fields[6]
	}
	return state
}

func (s QuotaState) line() string {
	return fmt.Sprintf("%d %d %d %d %s %d %s", s.Downloaded, s.Uploaded, s.PreviousDown, s.PreviousUp, s.Status, s.PeriodBase, s.PeriodKey)
}

func parseTTLConfig(line string) (TTLConfig, error) {
	config := TTLConfig{IPv4TTL: 65, IPv6Hop: 65}
	if strings.TrimSpace(line) == "" {
		return config, nil
	}
	fields := strings.Split(strings.TrimSpace(line), "|")
	if len(fields) != 5 {
		return TTLConfig{}, fmt.Errorf("TTL config must contain 5 fields")
	}
	if fields[0] != "0" && fields[0] != "1" || fields[2] != "0" && fields[2] != "1" {
		return TTLConfig{}, fmt.Errorf("invalid TTL enabled flag")
	}
	v4, err := parseBoundedInt(fields[1], 1, 255)
	if err != nil {
		return TTLConfig{}, fmt.Errorf("invalid IPv4 TTL: %w", err)
	}
	v6, err := parseBoundedInt(fields[3], 1, 255)
	if err != nil {
		return TTLConfig{}, fmt.Errorf("invalid IPv6 hop limit: %w", err)
	}
	iface := fields[4]
	if iface != "" && !ifacePattern.MatchString(iface) {
		return TTLConfig{}, fmt.Errorf("invalid TTL interface")
	}
	return TTLConfig{IPv4Enabled: fields[0] == "1", IPv4TTL: v4, IPv6Enabled: fields[2] == "1", IPv6Hop: v6, Interface: iface}, nil
}

func parseTTLClient(line string) (TTLClient, error) {
	fields := strings.Split(strings.TrimSpace(line), "|")
	if len(fields) != 5 || !macPattern.MatchString(fields[0]) {
		return TTLClient{}, fmt.Errorf("invalid TTL client row")
	}
	fields[0] = strings.ToLower(fields[0])
	if !validTTLMode(fields[1]) || !validTTLMode(fields[3]) {
		return TTLClient{}, fmt.Errorf("invalid TTL client mode")
	}
	v4, err := parseBoundedInt(fields[2], 1, 255)
	if err != nil {
		return TTLClient{}, fmt.Errorf("invalid client IPv4 TTL: %w", err)
	}
	v6, err := parseBoundedInt(fields[4], 1, 255)
	if err != nil {
		return TTLClient{}, fmt.Errorf("invalid client IPv6 hop limit: %w", err)
	}
	return TTLClient{MAC: fields[0], IPv4Mode: fields[1], IPv4TTL: v4, IPv6Mode: fields[3], IPv6Hop: v6}, nil
}

func validTTLMode(mode string) bool {
	return mode == "inherit" || mode == "custom" || mode == "bypass"
}

func parseBoundedInt(value string, min, max int) (int, error) {
	n, err := strconv.Atoi(value)
	if err != nil || n < min || n > max {
		return 0, fmt.Errorf("value out of range")
	}
	return n, nil
}

func fixCounter(value string) int64 {
	n, err := strconv.ParseInt(value, 10, 64)
	if err != nil {
		return 0
	}
	if n < 0 && n >= -2147483648 {
		return n + 4294967296
	}
	if n < 0 {
		return 0
	}
	return n
}
