package main

import (
	"context"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
)

const (
	maxDeviceGroups = 16
	maxGroupMembers = 64
)

var groupIDPattern = regexp.MustCompile(`^[a-z0-9_-]{1,32}$`)

// DeviceGroup defines a profile that assigns shared speed limits, schedule,
// DNS policy, and QoS priority to multiple clients.
type DeviceGroup struct {
	ID                 string         `json:"id"`
	Name               string         `json:"name"`
	Members            []string       `json:"members,omitempty"`
	DownMbps           int64          `json:"downMbps,omitempty"`
	UpMbps             int64          `json:"upMbps,omitempty"`
	Schedule           ClientSchedule `json:"schedule,omitempty"`
	DNSMode            string         `json:"dnsMode,omitempty"`     // "inherit" | "custom" | "bypass"
	DNSServer          string         `json:"dnsServer,omitempty"`   // dnsMode == "custom" iken IPv4
	QoSPriority        string         `json:"qosPriority,omitempty"` // "normal" | "high" | "low"
	BypassAdBlock      bool           `json:"bypassAdBlock,omitempty"`
	BypassSafeSearch   bool           `json:"bypassSafeSearch,omitempty"`
	ForceSafeSearch    bool           `json:"forceSafeSearch,omitempty"`
	ExtraCategories    []string       `json:"extraCategories,omitempty"`
	DisabledCategories []string       `json:"disabledCategories,omitempty"`
}

func truncateRunes(s string, max int) string {
	r := []rune(s)
	if len(r) <= max {
		return s
	}
	return string(r[:max])
}

func normalizeDeviceGroups(groups []DeviceGroup) ([]DeviceGroup, error) {
	if len(groups) == 0 {
		return nil, nil
	}
	if len(groups) > maxDeviceGroups {
		groups = groups[:maxDeviceGroups]
	}

	seenID := map[string]struct{}{}
	seenMAC := map[string]struct{}{}
	var out []DeviceGroup

	for _, g := range groups {
		id := strings.ToLower(strings.TrimSpace(g.ID))
		if !groupIDPattern.MatchString(id) {
			return nil, fmt.Errorf("invalid group id %q", g.ID)
		}
		if _, dup := seenID[id]; dup {
			continue
		}
		seenID[id] = struct{}{}

		name := strings.TrimSpace(g.Name)
		if name == "" {
			name = id
		}
		name = truncateRunes(name, 32)

		if g.DownMbps < 0 || g.DownMbps > 1000 {
			return nil, fmt.Errorf("invalid group %s downMbps %d", id, g.DownMbps)
		}
		if g.UpMbps < 0 || g.UpMbps > 1000 {
			return nil, fmt.Errorf("invalid group %s upMbps %d", id, g.UpMbps)
		}

		sched := g.Schedule
		if sched.Mode != "block" && sched.Mode != "throttle" {
			sched.Mode = "block"
		}
		if sched.ThrottleMbps < 1 || sched.ThrottleMbps > 1000 {
			sched.ThrottleMbps = 1
		}
		sched.StartTime = strings.TrimSpace(sched.StartTime)
		sched.EndTime = strings.TrimSpace(sched.EndTime)
		sched.Days = strings.TrimSpace(sched.Days)

		dnsMode := strings.ToLower(strings.TrimSpace(g.DNSMode))
		if dnsMode == "" {
			dnsMode = "inherit"
		}
		dnsServer := ""
		switch dnsMode {
		case "inherit", "bypass":
		case "custom":
			srv, ok := validDNSIPv4(g.DNSServer)
			if !ok {
				return nil, fmt.Errorf("invalid custom DNS server for group %s", id)
			}
			dnsServer = srv
		default:
			return nil, fmt.Errorf("invalid group DNS mode %q", g.DNSMode)
		}
		if g.ForceSafeSearch && dnsMode != "inherit" {
			return nil, fmt.Errorf("group %s: Force SafeSearch requires Inherit DNS mode", id)
		}
		if g.BypassSafeSearch && g.ForceSafeSearch {
			return nil, fmt.Errorf("group %s: cannot combine Bypass SafeSearch and Force SafeSearch", id)
		}

		qosPrio := strings.ToLower(strings.TrimSpace(g.QoSPriority))
		if qosPrio == "" {
			qosPrio = "normal"
		}
		switch qosPrio {
		case "normal", "high", "low":
		default:
			return nil, fmt.Errorf("invalid group QoS priority %q", g.QoSPriority)
		}

		var members []string
		for _, rawMAC := range g.Members {
			mac := strings.ToLower(strings.TrimSpace(rawMAC))
			if !macPattern.MatchString(mac) {
				return nil, fmt.Errorf("invalid member MAC %q in group %s", rawMAC, id)
			}
			if _, dup := seenMAC[mac]; dup {
				continue
			}
			seenMAC[mac] = struct{}{}
			members = append(members, mac)
			if len(members) >= maxGroupMembers {
				break
			}
		}
		sort.Strings(members)

		out = append(out, DeviceGroup{
			ID:                 id,
			Name:               name,
			Members:            members,
			DownMbps:           g.DownMbps,
			UpMbps:             g.UpMbps,
			Schedule:           sched,
			DNSMode:            dnsMode,
			DNSServer:          dnsServer,
			QoSPriority:        qosPrio,
			BypassAdBlock:      g.BypassAdBlock,
			BypassSafeSearch:   g.BypassSafeSearch,
			ForceSafeSearch:    g.ForceSafeSearch,
			ExtraCategories:    normalizeDNSCategories(g.ExtraCategories),
			DisabledCategories: normalizeDNSCategories(g.DisabledCategories),
		})
	}
	return out, nil
}

func groupByMAC(groups []DeviceGroup) map[string]*DeviceGroup {
	result := map[string]*DeviceGroup{}
	for i := range groups {
		for _, mac := range groups[i].Members {
			lmac := strings.ToLower(strings.TrimSpace(mac))
			if _, exists := result[lmac]; !exists {
				result[lmac] = &groups[i]
			}
		}
	}
	return result
}

func countGroupMembers(groups []DeviceGroup) int {
	return len(groupByMAC(groups))
}

// effectiveDNSClients merges explicit per-device DNS rules with group DNS defaults.
// Explicit per-device rules always take precedence over group settings.
func effectiveDNSClients(cfg DNSConfig, groups []DeviceGroup) []DNSClientRule {
	byMAC := map[string]DNSClientRule{}
	for _, c := range cfg.Clients {
		mac := strings.ToLower(strings.TrimSpace(c.MAC))
		if mac == "" || c.Mode == "inherit" {
			continue
		}
		byMAC[mac] = DNSClientRule{MAC: mac, Mode: c.Mode, Server: c.Server}
	}
	for _, g := range groups {
		if g.DNSMode == "" || g.DNSMode == "inherit" {
			continue
		}
		for _, rawMAC := range g.Members {
			mac := strings.ToLower(strings.TrimSpace(rawMAC))
			if _, explicit := byMAC[mac]; explicit {
				continue
			}
			byMAC[mac] = DNSClientRule{MAC: mac, Mode: g.DNSMode, Server: g.DNSServer}
		}
	}
	out := make([]DNSClientRule, 0, len(byMAC))
	for _, rule := range byMAC {
		out = append(out, rule)
	}
	sort.Slice(out, func(i, j int) bool { return out[i].MAC < out[j].MAC })
	return out
}

// effectiveDNSFilterPolicies merges explicit per-device AdBlock/SafeSearch policies
// with group policies. Explicit per-device policies always take precedence.
func effectiveDNSFilterPolicies(filter DNSFilterConfig, groups []DeviceGroup) map[string]DNSClientFilterPolicy {
	out := map[string]DNSClientFilterPolicy{}
	for _, g := range groups {
		if !g.BypassAdBlock && !g.BypassSafeSearch && !g.ForceSafeSearch &&
			len(g.ExtraCategories) == 0 && len(g.DisabledCategories) == 0 {
			continue
		}
		for _, rawMAC := range g.Members {
			mac := strings.ToLower(strings.TrimSpace(rawMAC))
			if mac == "" {
				continue
			}
			out[mac] = DNSClientFilterPolicy{
				MAC:                mac,
				BypassAdBlock:      g.BypassAdBlock,
				BypassSafeSearch:   g.BypassSafeSearch,
				ForceSafeSearch:    g.ForceSafeSearch,
				ExtraCategories:    append([]string(nil), g.ExtraCategories...),
				DisabledCategories: append([]string(nil), g.DisabledCategories...),
			}
		}
	}
	for _, p := range filter.ClientPolicies {
		mac := strings.ToLower(strings.TrimSpace(p.MAC))
		if mac == "" {
			continue
		}
		grp, hasGrp := out[mac]
		forceAB := p.ForceAdBlock
		bypassAB := (p.BypassAdBlock || grp.BypassAdBlock) && !forceAB
		forceSS := p.ForceSafeSearch || grp.ForceSafeSearch
		bypassSS := (p.BypassSafeSearch || grp.BypassSafeSearch) && !forceSS
		var extra, disabled []string
		if hasGrp {
			pDisSet := make(map[string]bool, len(p.DisabledCategories))
			for _, c := range p.DisabledCategories {
				pDisSet[c] = true
			}
			pExtSet := make(map[string]bool, len(p.ExtraCategories))
			for _, c := range p.ExtraCategories {
				pExtSet[c] = true
			}
			extra = append([]string(nil), p.ExtraCategories...)
			for _, c := range grp.ExtraCategories {
				if !pDisSet[c] {
					extra = append(extra, c)
				}
			}
			extra = normalizeDNSCategories(extra)

			disabled = append([]string(nil), p.DisabledCategories...)
			for _, c := range grp.DisabledCategories {
				if !pExtSet[c] {
					disabled = append(disabled, c)
				}
			}
			disabled = normalizeDNSCategories(disabled)
		} else {
			extra = append([]string(nil), p.ExtraCategories...)
			disabled = append([]string(nil), p.DisabledCategories...)
		}
		out[mac] = DNSClientFilterPolicy{
			MAC:                mac,
			BypassAdBlock:      bypassAB,
			ForceAdBlock:       forceAB,
			BypassSafeSearch:   bypassSS,
			ForceSafeSearch:    forceSS,
			ExtraCategories:    extra,
			DisabledCategories: disabled,
		}
	}
	return out
}

// effectiveQoSClients merges explicit per-device QoS rules with group QoS priorities.
// Explicit per-device rules always take precedence over group settings.
func effectiveQoSClients(cfg QoSConfig, groups []DeviceGroup) []QoSClientRule {
	byMAC := map[string]QoSClientRule{}
	for _, c := range cfg.Clients {
		mac := strings.ToLower(strings.TrimSpace(c.MAC))
		if mac == "" || c.Priority == "" || c.Priority == "normal" {
			continue
		}
		byMAC[mac] = QoSClientRule{MAC: mac, Priority: c.Priority}
	}
	for _, g := range groups {
		if g.QoSPriority == "" || g.QoSPriority == "normal" {
			continue
		}
		for _, rawMAC := range g.Members {
			mac := strings.ToLower(strings.TrimSpace(rawMAC))
			if _, explicit := byMAC[mac]; explicit {
				continue
			}
			byMAC[mac] = QoSClientRule{MAC: mac, Priority: g.QoSPriority}
		}
	}
	out := make([]QoSClientRule, 0, len(byMAC))
	for _, rule := range byMAC {
		out = append(out, rule)
	}
	sort.Slice(out, func(i, j int) bool { return out[i].MAC < out[j].MAC })
	return out
}

// ensureGroupMemberProfiles creates minimal clients/<mac>.conf profiles for active
// members of groups that specify speed limits or schedules so engine.processProfile
// can enforce group policies for those clients.
func (e *Engine) ensureGroupMemberProfiles(ctx context.Context, hotspotInterface, tetheringOutput string, groups []DeviceGroup) {
	if hotspotInterface == "" || !ifacePattern.MatchString(hotspotInterface) || len(groups) == 0 {
		return
	}
	needsProfile := map[string]bool{}
	for _, g := range groups {
		if g.DownMbps <= 0 && g.UpMbps <= 0 && !g.Schedule.Enabled {
			continue
		}
		for _, mac := range g.Members {
			needsProfile[strings.ToLower(strings.TrimSpace(mac))] = true
		}
	}
	if len(needsProfile) == 0 {
		return
	}

	activeClients := e.discoverActiveClients(ctx, hotspotInterface, tetheringOutput)
	if len(activeClients) == 0 {
		return
	}

	clientsDir := filepath.Join(e.base, "clients")
	usedPrefs := map[int]bool{}
	existingMACs := map[string]bool{}
	if existingProfiles, err := filepath.Glob(filepath.Join(clientsDir, "*.conf")); err == nil {
		for _, path := range existingProfiles {
			mac := strings.ToLower(strings.TrimSuffix(filepath.Base(path), ".conf"))
			existingMACs[mac] = true
			if raw, readErr := os.ReadFile(path); readErr == nil {
				if prof, parseErr := parseProfile(string(raw)); parseErr == nil && prof.Preference >= 1000 && prof.Preference <= 60000 {
					usedPrefs[prof.Preference] = true
				}
			}
		}
	}

	for _, client := range activeClients {
		if !needsProfile[client.MAC] || existingMACs[client.MAC] {
			continue
		}
		pref := allocateTCPreference(client.MAC, usedPrefs)
		usedPrefs[pref] = true
		existingMACs[client.MAC] = true
		prof := Profile{
			Interface:  hotspotInterface,
			IPv4:       client.IP,
			MAC:        client.MAC,
			Preference: pref,
			Blocked:    false,
			Period:     "total",
			Action:     "block",
		}
		confPath := filepath.Join(clientsDir, client.MAC+".conf")
		statePath := filepath.Join(clientsDir, client.MAC+".state")
		if err := atomicWrite(confPath, prof.line()+"\n", 0600); err != nil {
			logf("write group member profile %s: %v", client.MAC, err)
			continue
		}
		if _, statErr := os.Stat(statePath); os.IsNotExist(statErr) {
			_ = atomicWrite(statePath, "0 0 0 0 active 0 total\n", 0600)
		}
		logf("created profile for group member %s (%s)", client.MAC, client.IP)
	}
}
