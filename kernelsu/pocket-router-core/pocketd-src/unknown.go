package main

import (
	"context"
	"encoding/json"
	"fmt"
	"hash/fnv"
	"net"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
)

var tetheringClientPattern = regexp.MustCompile(`client:\s*/([0-9.]+)\s+\(([0-9a-fA-F:]{17})\)`)

const maxUnknownRecentEvents = 32

// UnknownPolicy is the unknown-device policy shared between the app and daemon.
type UnknownPolicy struct {
	BlockUnknown bool     `json:"blockUnknown"`
	KnownMacs    []string `json:"knownMacs,omitempty"`
}

// UnknownClientEvent records a new MAC address observed by the daemon in the background.
type UnknownClientEvent struct {
	MAC          string `json:"mac"`
	IP           string `json:"ip"`
	Blocked      bool   `json:"blocked"`
	SeenAtMillis int64  `json:"seenAtMillis"`
}

// UnknownEvents stores recently detected and auto-blocked devices tracked by the daemon.
type UnknownEvents struct {
	AutoBlocked []string             `json:"autoBlocked,omitempty"`
	Recent      []UnknownClientEvent `json:"recent,omitempty"`
}

type discoveredClient struct {
	MAC string
	IP  string
}

func unknownPolicyPath(base string) string {
	return filepath.Join(base, "unknown_policy.json")
}

func unknownEventsPath(base string) string {
	return filepath.Join(base, "unknown_events.json")
}

func parseTetheringClients(output string) []discoveredClient {
	seen := map[string]struct{}{}
	var clients []discoveredClient
	for _, match := range tetheringClientPattern.FindAllStringSubmatch(output, -1) {
		ipStr := match[1]
		mac := strings.ToLower(match[2])
		if !macPattern.MatchString(mac) {
			continue
		}
		ip := net.ParseIP(ipStr)
		if ip == nil || ip.To4() == nil {
			continue
		}
		if _, dup := seen[mac]; dup {
			continue
		}
		seen[mac] = struct{}{}
		clients = append(clients, discoveredClient{MAC: mac, IP: ip.To4().String()})
	}
	return clients
}

func (e *Engine) discoverActiveClients(ctx context.Context, iface, tetheringOutput string) []discoveredClient {
	byMAC := map[string]string{}
	for _, c := range parseTetheringClients(tetheringOutput) {
		byMAC[c.MAC] = c.IP
	}
	if neighOut, err := e.run(ctx, "ip", "-4", "neigh", "show", "dev", iface); err == nil {
		for _, line := range strings.Split(neighOut, "\n") {
			fields := strings.Fields(line)
			if len(fields) < 3 {
				continue
			}
			state := strings.ToUpper(fields[len(fields)-1])
			if state == "FAILED" || state == "INCOMPLETE" {
				continue
			}
			ip := net.ParseIP(fields[0])
			if ip == nil || ip.To4() == nil {
				continue
			}
			for i := 0; i < len(fields)-1; i++ {
				if fields[i] == "lladdr" {
					mac := strings.ToLower(fields[i+1])
					if macPattern.MatchString(mac) {
						if _, exists := byMAC[mac]; !exists {
							byMAC[mac] = ip.To4().String()
						}
					}
					break
				}
			}
		}
	}
	macs := make([]string, 0, len(byMAC))
	for mac := range byMAC {
		macs = append(macs, mac)
	}
	sort.Strings(macs)
	clients := make([]discoveredClient, 0, len(macs))
	for _, mac := range macs {
		clients = append(clients, discoveredClient{MAC: mac, IP: byMAC[mac]})
	}
	return clients
}

func loadUnknownPolicy(base string) (UnknownPolicy, bool, error) {
	data, err := os.ReadFile(unknownPolicyPath(base))
	if err != nil {
		if os.IsNotExist(err) {
			return UnknownPolicy{}, false, nil
		}
		return UnknownPolicy{}, false, err
	}
	var raw UnknownPolicy
	if err := json.Unmarshal(data, &raw); err != nil {
		return UnknownPolicy{}, false, err
	}
	return UnknownPolicy{
		BlockUnknown: raw.BlockUnknown,
		KnownMacs:    normalizeMACList(raw.KnownMacs),
	}, true, nil
}

func loadUnknownEvents(base string) UnknownEvents {
	data, err := os.ReadFile(unknownEventsPath(base))
	if err != nil {
		return UnknownEvents{}
	}
	var events UnknownEvents
	if err := json.Unmarshal(data, &events); err != nil {
		return UnknownEvents{}
	}
	events.AutoBlocked = normalizeMACList(events.AutoBlocked)
	return events
}

func normalizeMACList(list []string) []string {
	seen := map[string]struct{}{}
	var out []string
	for _, raw := range list {
		mac := strings.ToLower(strings.TrimSpace(raw))
		if !macPattern.MatchString(mac) {
			continue
		}
		if _, dup := seen[mac]; dup {
			continue
		}
		seen[mac] = struct{}{}
		out = append(out, mac)
	}
	sort.Strings(out)
	return out
}

func allocateTCPreference(mac string, used map[int]bool) int {
	h := fnv.New32a()
	_, _ = h.Write([]byte(strings.ToLower(mac)))
	const basePref = 1000
	const span = 59001 // 1000..60000
	start := int(h.Sum32() % span)
	for offset := 0; offset < span; offset++ {
		cand := basePref + ((start + offset) % span)
		if !used[cand] {
			return cand
		}
	}
	return basePref
}

func (e *Engine) evaluateUnknownClients(ctx context.Context, hotspotInterface, tetheringOutput string, dt deviceTime) {
	if hotspotInterface == "" || !ifacePattern.MatchString(hotspotInterface) {
		return
	}
	policy, exists, err := loadUnknownPolicy(e.base)
	if err != nil {
		logf("skip invalid unknown policy: %v", err)
		return
	}
	if !exists {
		return
	}

	known := map[string]bool{}
	for _, mac := range policy.KnownMacs {
		known[mac] = true
	}
	usedPrefs := map[int]bool{}
	clientsDir := filepath.Join(e.base, "clients")
	if existingProfiles, err := filepath.Glob(filepath.Join(clientsDir, "*.conf")); err == nil {
		for _, path := range existingProfiles {
			mac := strings.ToLower(strings.TrimSuffix(filepath.Base(path), ".conf"))
			if macPattern.MatchString(mac) {
				known[mac] = true
			}
			if raw, readErr := os.ReadFile(path); readErr == nil {
				if prof, parseErr := parseProfile(string(raw)); parseErr == nil && prof.Preference >= 1000 && prof.Preference <= 60000 {
					usedPrefs[prof.Preference] = true
				}
			}
		}
	}

	activeClients := e.discoverActiveClients(ctx, hotspotInterface, tetheringOutput)
	if len(activeClients) == 0 {
		return
	}

	events := loadUnknownEvents(e.base)
	autoBlockedSet := map[string]bool{}
	for _, mac := range events.AutoBlocked {
		autoBlockedSet[mac] = true
	}

	changed := false
	for _, client := range activeClients {
		if known[client.MAC] {
			continue
		}
		known[client.MAC] = true
		policy.KnownMacs = append(policy.KnownMacs, client.MAC)
		changed = true

		blockedNow := false
		if policy.BlockUnknown {
			pref := allocateTCPreference(client.MAC, usedPrefs)
			usedPrefs[pref] = true
			prof := Profile{
				Interface:  hotspotInterface,
				IPv4:       client.IP,
				MAC:        client.MAC,
				Preference: pref,
				Blocked:    true,
				Period:     "total",
				Action:     "block",
			}
			confPath := filepath.Join(clientsDir, client.MAC+".conf")
			statePath := filepath.Join(clientsDir, client.MAC+".state")
			if err := atomicWrite(confPath, prof.line()+"\n", 0600); err != nil {
				logf("write auto-block profile %s: %v", client.MAC, err)
			} else {
				if _, statErr := os.Stat(statePath); os.IsNotExist(statErr) {
					_ = atomicWrite(statePath, "0 0 0 0 active 0 total\n", 0600)
				}
				blockedNow = true
				autoBlockedSet[client.MAC] = true
				logf("auto-blocked unknown client %s (%s)", client.MAC, client.IP)
			}
		}

		events.Recent = append(events.Recent, UnknownClientEvent{
			MAC:          client.MAC,
			IP:           client.IP,
			Blocked:      blockedNow,
			SeenAtMillis: dt.Unix * 1000,
		})
		if e.alerts != nil {
			title := "New Unknown Device Connected"
			msg := fmt.Sprintf("%s (%s) joined the hotspot network.", client.MAC, client.IP)
			sev := "warn"
			if blockedNow {
				title = "Unknown Device Auto-Blocked"
				msg = fmt.Sprintf("%s (%s) was blocked automatically.", client.MAC, client.IP)
				sev = "error"
			}
			blocked := "false"
			if blockedNow {
				blocked = "true"
			}
			e.alerts.EmitWithParams("unknown_client", sev, title, msg, client.MAC, "unknown:"+client.MAC, map[string]string{
				"mac": client.MAC, "ip": client.IP, "blocked": blocked,
			})
		}
	}

	if !changed {
		return
	}

	policy.KnownMacs = normalizeMACList(policy.KnownMacs)
	if data, err := json.Marshal(policy); err == nil {
		_ = atomicWrite(unknownPolicyPath(e.base), string(data)+"\n", 0600)
	}

	events.AutoBlocked = make([]string, 0, len(autoBlockedSet))
	for mac := range autoBlockedSet {
		events.AutoBlocked = append(events.AutoBlocked, mac)
	}
	sort.Strings(events.AutoBlocked)
	if len(events.Recent) > maxUnknownRecentEvents {
		events.Recent = events.Recent[len(events.Recent)-maxUnknownRecentEvents:]
	}
	if data, err := json.Marshal(events); err == nil {
		_ = atomicWrite(unknownEventsPath(e.base), string(data)+"\n", 0600)
	}
}
