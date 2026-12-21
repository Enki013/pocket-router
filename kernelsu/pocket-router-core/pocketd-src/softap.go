package main

import (
	"context"
	"fmt"
	"math"
	"sort"
	"strconv"
	"strings"
)

// WifiScanEntry is a single access point entry parsed from `cmd wifi list-scan-results`.
type WifiScanEntry struct {
	BSSID   string `json:"bssid"`
	FreqMHz int    `json:"freqMhz"`
	Channel int    `json:"channel"`
	Band    string `json:"band"`
	RSSIDbm int    `json:"rssiDbm"`
	SSID    string `json:"ssid"`
}

// ChannelStats summarizes congestion metrics for an allowed SoftAP channel.
type ChannelStats struct {
	FreqMHz       int    `json:"freqMhz"`
	Channel       int    `json:"channel"`
	Band          string `json:"band"`
	APCount       int    `json:"apCount"`
	Score         int    `json:"score"`
	StrongestRSSI int    `json:"strongestRssi"`
}

// SoftAPScanResponse is the JSON payload returned by /api/softap/scan.
type SoftAPScanResponse struct {
	OK           bool            `json:"ok"`
	AllowedFreqs []int           `json:"allowedFreqs"`
	Channels     []ChannelStats  `json:"channels"`
	Best24Freq   int             `json:"best24Freq"`
	Best5Freq    int             `json:"best5Freq"`
	Networks     []WifiScanEntry `json:"networks"`
	Error        string          `json:"error,omitempty"`
}

func freqToChannel(freqMHz int) (int, string) {
	switch {
	case freqMHz >= 2412 && freqMHz <= 2472:
		return (freqMHz - 2407) / 5, "2.4 GHz"
	case freqMHz == 2484:
		return 14, "2.4 GHz"
	case freqMHz >= 5180 && freqMHz <= 5885:
		return (freqMHz - 5000) / 5, "5 GHz"
	case freqMHz >= 5955 && freqMHz <= 7115:
		return (freqMHz - 5950) / 5, "6 GHz"
	default:
		return 0, ""
	}
}

func parseAllowedSAPChannels(raw string) []int {
	lines := strings.Split(raw, "\n")
	inSAP := false
	var freqs []int
	seen := map[int]bool{}
	for _, line := range lines {
		trimmed := strings.TrimSpace(line)
		if strings.HasPrefix(strings.ToLower(trimmed), "allowed ch in sap mode") {
			inSAP = true
			continue
		}
		if inSAP {
			if strings.HasPrefix(strings.ToLower(trimmed), "allowed ch in ") {
				break
			}
			for _, field := range strings.Fields(trimmed) {
				f, err := strconv.Atoi(field)
				if err == nil && f >= 2400 && f <= 7200 && !seen[f] {
					seen[f] = true
					freqs = append(freqs, f)
				}
			}
		}
	}
	sort.Ints(freqs)
	return freqs
}

func parseWifiScanResults(raw string) []WifiScanEntry {
	var out []WifiScanEntry
	seen := map[string]struct{}{}
	for _, line := range strings.Split(raw, "\n") {
		trimmed := strings.TrimSpace(line)
		if trimmed == "" || strings.HasPrefix(strings.ToLower(trimmed), "bssid") {
			continue
		}
		fields := strings.Fields(trimmed)
		if len(fields) < 4 {
			continue
		}
		bssid := strings.ToLower(fields[0])
		if !macPattern.MatchString(bssid) {
			continue
		}
		freq, err := strconv.Atoi(fields[1])
		if err != nil || freq < 2400 || freq > 7200 {
			continue
		}
		rssi, err := strconv.Atoi(fields[2])
		if err != nil || rssi > 0 || rssi < -130 {
			continue
		}
		key := fmt.Sprintf("%s@%d", bssid, freq)
		if _, dup := seen[key]; dup {
			continue
		}
		seen[key] = struct{}{}
		ch, band := freqToChannel(freq)

		ssid := ""
		// Format: BSSID  Frequency  RSSI  Age(sec)  [SSID...]  [Flags]
		if len(fields) >= 5 {
			rest := fields[4:]
			endIdx := len(rest)
			for i, tok := range rest {
				if strings.HasPrefix(tok, "[") {
					endIdx = i
					break
				}
			}
			if endIdx > 0 {
				ssid = strings.TrimSpace(strings.Join(rest[:endIdx], " "))
			}
		}
		out = append(out, WifiScanEntry{
			BSSID:   bssid,
			FreqMHz: freq,
			Channel: ch,
			Band:    band,
			RSSIDbm: rssi,
			SSID:    ssid,
		})
	}
	sort.Slice(out, func(i, j int) bool {
		if out[i].RSSIDbm != out[j].RSSIDbm {
			return out[i].RSSIDbm > out[j].RSSIDbm
		}
		return out[i].FreqMHz < out[j].FreqMHz
	})
	if len(out) > 120 {
		out = out[:120]
	}
	return out
}

func rssiWeight(rssi int) int {
	// Strong APs (-40 dBm) contribute more interference than distant APs (-90 dBm).
	w := 100 + rssi
	if w < 5 {
		w = 5
	}
	if w > 80 {
		w = 80
	}
	return w
}

func analyzeChannelCongestion(allowedFreqs []int, scans []WifiScanEntry) (channels []ChannelStats, best24Freq, best5Freq int) {
	if len(allowedFreqs) == 0 {
		return nil, 0, 0
	}
	channels = make([]ChannelStats, 0, len(allowedFreqs))
	for _, freq := range allowedFreqs {
		ch, band := freqToChannel(freq)
		if ch == 0 {
			continue
		}
		apCount := 0
		score := 0
		strongest := -120
		for _, s := range scans {
			if s.FreqMHz == freq {
				apCount++
				score += rssiWeight(s.RSSIDbm)
				if s.RSSIDbm > strongest {
					strongest = s.RSSIDbm
				}
			} else if band == "2.4 GHz" && s.Band == "2.4 GHz" {
				diff := int(math.Abs(float64(s.Channel - ch)))
				if diff > 0 && diff <= 2 {
					// Adjacent overlapping 2.4 GHz channel interference
					factor := 0.65
					if diff == 2 {
						factor = 0.35
					}
					score += int(float64(rssiWeight(s.RSSIDbm)) * factor)
					if s.RSSIDbm > strongest {
						strongest = s.RSSIDbm
					}
				}
			}
		}
		if apCount == 0 && strongest == -120 {
			strongest = 0
		}
		channels = append(channels, ChannelStats{
			FreqMHz:       freq,
			Channel:       ch,
			Band:          band,
			APCount:       apCount,
			Score:         score,
			StrongestRSSI: strongest,
		})
	}

	// Prefer non-overlapping 2.4 GHz channels (1, 6, 11) when allowed.
	nonOverlap24 := map[int]bool{1: true, 6: true, 11: true}
	best24Score := math.MaxInt
	best24NonOverlap := false
	best5Score := math.MaxInt
	for _, c := range channels {
		switch c.Band {
		case "2.4 GHz":
			isNO := nonOverlap24[c.Channel]
			if best24Freq == 0 ||
				(isNO && !best24NonOverlap) ||
				(isNO == best24NonOverlap && (c.Score < best24Score || (c.Score == best24Score && c.APCount < 100))) {
				best24Freq = c.FreqMHz
				best24Score = c.Score
				best24NonOverlap = isNO
			}
		case "5 GHz":
			if best5Freq == 0 || c.Score < best5Score {
				best5Freq = c.FreqMHz
				best5Score = c.Score
			}
		}
	}
	return channels, best24Freq, best5Freq
}

func (e *Engine) kickClientL2(ctx context.Context, iface, mac string) error {
	iface = strings.TrimSpace(iface)
	mac = strings.ToLower(strings.TrimSpace(mac))
	if !ifacePattern.MatchString(iface) {
		return fmt.Errorf("invalid hotspot interface %q", iface)
	}
	if !macPattern.MatchString(mac) {
		return fmt.Errorf("invalid client MAC %q", mac)
	}
	out, err := e.run(ctx, "/system/bin/iw", "dev", iface, "station", "del", mac, "subtype", "0xC", "reason-code", "5")
	if err != nil {
		fallbackOut, fallbackErr := e.run(ctx, "/system/bin/iw", "dev", iface, "station", "del", mac)
		if fallbackErr != nil {
			detail := strings.TrimSpace(fallbackOut)
			if detail == "" {
				detail = strings.TrimSpace(out)
			}
			if detail != "" {
				return fmt.Errorf("iw station del failed: %s", detail)
			}
			return fmt.Errorf("iw station del failed: %w", fallbackErr)
		}
	}
	return nil
}

func (e *Engine) scanSoftAPChannels(ctx context.Context) SoftAPScanResponse {
	_, _ = e.run(ctx, "/system/bin/cmd", "wifi", "start-scan")
	allowedRaw, allowedErr := e.run(ctx, "/system/bin/cmd", "wifi", "get-allowed-channel", "-b", "7")
	if allowedErr != nil {
		return SoftAPScanResponse{OK: false, Error: allowedErr.Error()}
	}
	scanRaw, scanErr := e.run(ctx, "/system/bin/cmd", "wifi", "list-scan-results")
	if scanErr != nil {
		return SoftAPScanResponse{OK: false, Error: scanErr.Error()}
	}
	allowed := parseAllowedSAPChannels(allowedRaw)
	networks := parseWifiScanResults(scanRaw)
	channels, best24, best5 := analyzeChannelCongestion(allowed, networks)
	return SoftAPScanResponse{
		OK:           true,
		AllowedFreqs: allowed,
		Channels:     channels,
		Best24Freq:   best24,
		Best5Freq:    best5,
		Networks:     networks,
	}
}
