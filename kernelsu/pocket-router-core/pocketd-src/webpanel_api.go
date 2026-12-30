package main

import (
	"context"
	"crypto/rand"
	"encoding/binary"
	"encoding/csv"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"sync"
	"time"
)

const (
	deviceNamesFile  = "device_names.json"
	knownDevicesFile = "known_devices.json"
	hotspotRadioFile = "hotspot_radio.json"
	auditLogFile     = "audit_log.json"
	maxKnownDevices  = 500
	maxAuditEntries  = 120
	backupVersion    = 1
)

// HotspotRadioOverride persists operator band/channel overrides across reloads.
type HotspotRadioOverride struct {
	ForcedBand         int   `json:"forcedBand"`
	ForcedFreqMhz      int   `json:"forcedFreqMhz"`
	ForcedChannel      int   `json:"forcedChannel"`
	ForcedBandwidthMhz int   `json:"forcedBandwidthMhz"`
	UpdatedAtMillis    int64 `json:"updatedAtMillis,omitempty"`
}

func loadHotspotRadioOverride(base string) HotspotRadioOverride {
	if strings.TrimSpace(base) == "" {
		return HotspotRadioOverride{}
	}
	data, err := os.ReadFile(filepath.Join(base, hotspotRadioFile))
	if err != nil {
		return HotspotRadioOverride{}
	}
	var cfg HotspotRadioOverride
	if json.Unmarshal(data, &cfg) != nil {
		return HotspotRadioOverride{}
	}
	if cfg.ForcedBand != 2 && cfg.ForcedBand != 5 && cfg.ForcedBand != 6 {
		cfg.ForcedBand = 0
	}
	if cfg.ForcedFreqMhz < 2412 || cfg.ForcedFreqMhz > 7115 {
		cfg.ForcedFreqMhz = 0
		cfg.ForcedChannel = 0
		cfg.ForcedBandwidthMhz = 0
	} else {
		ch, _ := freqToChannel(cfg.ForcedFreqMhz)
		cfg.ForcedChannel = ch
		switch cfg.ForcedBandwidthMhz {
		case 20, 40, 80, 160, 320:
		default:
			cfg.ForcedBandwidthMhz = 0
		}
	}
	return cfg
}

func saveHotspotRadioOverride(base string, cfg HotspotRadioOverride) error {
	if strings.TrimSpace(base) == "" {
		return nil
	}
	cfg.UpdatedAtMillis = time.Now().UnixMilli()
	data, err := json.MarshalIndent(cfg, "", "  ")
	if err != nil {
		return err
	}
	return atomicWrite(filepath.Join(base, hotspotRadioFile), string(data)+"\n", 0600)
}

func bandForFreqMhz(freq int) int {
	switch {
	case freq >= 2400 && freq <= 2500:
		return 2
	case freq >= 5150 && freq <= 5900:
		return 5
	case freq >= 5925 && freq <= 7125:
		return 6
	default:
		return 0
	}
}

func computeSoftAPRestartPending(activeFreq int, activeBwLabel string, ovr HotspotRadioOverride) bool {
	if activeFreq <= 0 {
		return false
	}
	if ovr.ForcedFreqMhz > 0 {
		if activeFreq != ovr.ForcedFreqMhz {
			return true
		}
		if ovr.ForcedBandwidthMhz > 0 && activeBwLabel != "" && activeBwLabel != fmt.Sprintf("%d MHz", ovr.ForcedBandwidthMhz) {
			return true
		}
	}
	if ovr.ForcedBand > 0 {
		if activeBand := bandForFreqMhz(activeFreq); activeBand > 0 && activeBand != ovr.ForcedBand {
			return true
		}
	}
	return false
}

var (
	validHostPattern      = regexp.MustCompile(`^[a-zA-Z0-9._:-]{1,128}$`)
	validSafeLine         = regexp.MustCompile(`^[A-Za-z0-9_.:| -]*$`)
	tetherUpstreamPattern = regexp.MustCompile(`Current upstream interface\(s\):\s*\[([^\]]+)]`)
	sharedStoreMu         sync.Mutex
)

// KnownDevice tracks first/last seen metadata inside Core (works headlessly).
type KnownDevice struct {
	MAC               string `json:"mac"`
	Address           string `json:"address"`
	Name              string `json:"name,omitempty"`
	FirstSeenAtMillis int64  `json:"firstSeenAtMillis"`
	LastSeenAtMillis  int64  `json:"lastSeenAtMillis"`
}

// AuditEntry mirrors AuditLogManager.AuditEntry in JSON.
type AuditEntry struct {
	TimestampMillis int64  `json:"timestampMillis"`
	Source          string `json:"source"`
	Action          string `json:"action"`
	Detail          string `json:"detail"`
	Success         bool   `json:"success"`
}

func writeNetworkConfig(base string, cfg NetworkConfig) error {
	norm, err := normalizeNetworkConfig(cfg)
	if err != nil {
		return err
	}
	data, err := json.MarshalIndent(norm, "", "  ")
	if err != nil {
		return err
	}
	return atomicWrite(filepath.Join(base, "network.json"), string(data)+"\n", 0600)
}

func loadDeviceNames(base string) map[string]string {
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	return loadDeviceNamesUnlocked(base)
}

func loadDeviceNamesUnlocked(base string) map[string]string {
	out := map[string]string{}
	data, err := os.ReadFile(filepath.Join(base, deviceNamesFile))
	if err != nil {
		return out
	}
	var raw map[string]string
	if err := json.Unmarshal(data, &raw); err != nil {
		return out
	}
	for k, v := range raw {
		mac := strings.ToLower(strings.TrimSpace(k))
		name := strings.TrimSpace(v)
		if macPattern.MatchString(mac) && name != "" {
			out[mac] = name
		}
	}
	return out
}

func saveDeviceName(base, mac, name string, lang ...string) error {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	mac = strings.ToLower(strings.TrimSpace(mac))
	if !macPattern.MatchString(mac) {
		return fmt.Errorf("%s", trMsg(l, "Invalid MAC address.", "Geçersiz MAC adresi.", "无效的 MAC 地址。"))
	}
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	names := loadDeviceNamesUnlocked(base)
	clean := strings.TrimSpace(name)
	if len([]rune(clean)) > 40 {
		clean = string([]rune(clean)[:40])
	}
	if clean == "" {
		delete(names, mac)
	} else {
		names[mac] = clean
	}
	data, err := json.MarshalIndent(names, "", "  ")
	if err != nil {
		return err
	}
	return atomicWrite(filepath.Join(base, deviceNamesFile), string(data)+"\n", 0600)
}

func replaceDeviceNames(base string, incoming map[string]string) error {
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	clean := map[string]string{}
	for k, v := range incoming {
		mac := strings.ToLower(strings.TrimSpace(k))
		name := strings.TrimSpace(v)
		if macPattern.MatchString(mac) && name != "" {
			if len([]rune(name)) > 40 {
				name = string([]rune(name)[:40])
			}
			clean[mac] = name
		}
	}
	data, err := json.MarshalIndent(clean, "", "  ")
	if err != nil {
		return err
	}
	return atomicWrite(filepath.Join(base, deviceNamesFile), string(data)+"\n", 0600)
}

func loadKnownDevices(base string) []KnownDevice {
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	return loadKnownDevicesUnlocked(base)
}

func loadKnownDevicesUnlocked(base string) []KnownDevice {
	data, err := os.ReadFile(filepath.Join(base, knownDevicesFile))
	if err != nil {
		return []KnownDevice{}
	}
	var list []KnownDevice
	if err := json.Unmarshal(data, &list); err != nil {
		return []KnownDevice{}
	}
	return list
}

func (e *Engine) updateKnownDevices(hotspotIface string, discovered []discoveredClient) {
	if hotspotIface == "" {
		return
	}
	nowMs := time.Now().UnixMilli()
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	existing := loadKnownDevicesUnlocked(e.base)
	byMAC := map[string]KnownDevice{}
	for _, kd := range existing {
		mac := strings.ToLower(kd.MAC)
		if macPattern.MatchString(mac) && kd.Address != "" && kd.LastSeenAtMillis > 0 {
			kd.MAC = mac
			byMAC[mac] = kd
		}
	}
	changed := false
	for _, c := range discovered {
		mac := strings.ToLower(c.MAC)
		if !macPattern.MatchString(mac) || c.IP == "" {
			continue
		}
		prev, ok := byMAC[mac]
		if !ok {
			byMAC[mac] = KnownDevice{
				MAC:               mac,
				Address:           c.IP,
				FirstSeenAtMillis: nowMs,
				LastSeenAtMillis:  nowMs,
			}
			changed = true
		} else {
			if prev.Address != c.IP || nowMs-prev.LastSeenAtMillis >= 10_000 {
				prev.Address = c.IP
				prev.LastSeenAtMillis = nowMs
				byMAC[mac] = prev
				changed = true
			}
		}
	}
	if !changed {
		return
	}
	list := make([]KnownDevice, 0, len(byMAC))
	for _, kd := range byMAC {
		list = append(list, kd)
	}
	sort.Slice(list, func(i, j int) bool { return list[i].LastSeenAtMillis > list[j].LastSeenAtMillis })
	if len(list) > maxKnownDevices {
		list = list[:maxKnownDevices]
	}
	if data, err := json.Marshal(list); err == nil {
		_ = atomicWrite(filepath.Join(e.base, knownDevicesFile), string(data)+"\n", 0600)
	}
}

func (e *Engine) recordAudit(source, action, detail string, success bool) {
	recordAuditAt(e.base, source, action, detail, success)
}

func recordAuditAt(base, source, action, detail string, success bool) {
	s := strings.TrimSpace(source)
	if s == "" {
		s = "Core"
	}
	if len([]rune(s)) > 20 {
		s = string([]rune(s)[:20])
	}
	a := strings.TrimSpace(action)
	if a == "" {
		a = "Action"
	}
	if len([]rune(a)) > 80 {
		a = string([]rune(a)[:80])
	}
	d := strings.TrimSpace(detail)
	if len([]rune(d)) > 240 {
		d = string([]rune(d)[:240])
	}
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	list := loadAuditLogUnlocked(base)
	list = append(list, AuditEntry{
		TimestampMillis: time.Now().UnixMilli(),
		Source:          s,
		Action:          a,
		Detail:          d,
		Success:         success,
	})
	if len(list) > maxAuditEntries {
		list = list[len(list)-maxAuditEntries:]
	}
	if data, err := json.Marshal(list); err == nil {
		_ = atomicWrite(filepath.Join(base, auditLogFile), string(data)+"\n", 0600)
	}
}

func loadAuditLog(base string, limit int) []AuditEntry {
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	raw := loadAuditLogUnlocked(base)
	if limit <= 0 || limit > maxAuditEntries {
		limit = 60
	}
	out := make([]AuditEntry, 0, min(len(raw), limit))
	for i := len(raw) - 1; i >= 0 && len(out) < limit; i-- {
		out = append(out, raw[i])
	}
	return out
}

func loadAuditLogUnlocked(base string) []AuditEntry {
	data, err := os.ReadFile(filepath.Join(base, auditLogFile))
	if err != nil {
		return []AuditEntry{}
	}
	var list []AuditEntry
	if err := json.Unmarshal(data, &list); err != nil {
		return []AuditEntry{}
	}
	return list
}

func clearAuditLog(base string) {
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	_ = os.Remove(filepath.Join(base, auditLogFile))
}

func readDaemonErrInfo(base string, maxLines int) (int64, string) {
	errPath := filepath.Join(base, "pocketd.err")
	st, err := os.Stat(errPath)
	if err != nil || st.Size() == 0 {
		return 0, ""
	}
	data, err := os.ReadFile(errPath)
	if err != nil {
		return st.Size(), ""
	}
	lines := strings.Split(strings.TrimSpace(string(data)), "\n")
	if maxLines > 0 && len(lines) > maxLines {
		lines = lines[len(lines)-maxLines:]
	}
	return st.Size(), strings.Join(lines, "\n")
}

func clearDaemonErr(base string) error {
	return atomicWrite(filepath.Join(base, "pocketd.err"), "", 0644)
}

func (e *Engine) updateLiveRates(ctx context.Context, hotspotIface, tetheringOutput string) {
	if e.webPanel == nil {
		return
	}
	wm := e.webPanel
	now := time.Now()
	hsDown, hsUp, hsOK := readHotspotNetDev(e.netDevPath, hotspotIface)
	wanIface := e.detectDefaultWANInterface(ctx, hotspotIface, tetheringOutput)
	var wanDown, wanUp int64
	var wanOK bool
	if wanIface != "" && wanIface != hotspotIface {
		wanDown, wanUp, wanOK = readWANNetDev(e.netDevPath, wanIface)
	}

	clientBytes := map[string][2]int64{}
	if files, err := filepath.Glob(filepath.Join(e.base, "clients", "*.state")); err == nil {
		for _, f := range files {
			mac := strings.ToLower(strings.TrimSuffix(filepath.Base(f), ".state"))
			if data, err := os.ReadFile(f); err == nil {
				st := parseQuotaState(string(data))
				clientBytes[mac] = [2]int64{st.Downloaded, st.Uploaded}
			}
		}
	}

	wm.rateMu.Lock()
	defer wm.rateMu.Unlock()
	hsChanged := hotspotIface != wm.lastHSIface
	wanChanged := wanIface != wm.lastWANIface
	if hsChanged {
		wm.prevHSBytes = [2]int64{}
		wm.cachedHSRate = [2]int64{}
		wm.cachedHSCnt = [2]int64{}
	}
	if wanChanged {
		wm.prevWANBytes = [2]int64{}
		wm.cachedWANRate = [2]int64{}
		wm.cachedWANCnt = [2]int64{}
	}
	elapsedMs := now.Sub(wm.prevSampleAt).Milliseconds()
	if !wm.prevSampleAt.IsZero() && elapsedMs > 0 {
		if hsOK && !hsChanged {
			wm.cachedHSRate = [2]int64{
				computeRateBps(hsDown, wm.prevHSBytes[0], elapsedMs),
				computeRateBps(hsUp, wm.prevHSBytes[1], elapsedMs),
			}
		} else if !hsOK {
			wm.cachedHSRate = [2]int64{}
		}
		if wanOK && !wanChanged {
			wm.cachedWANRate = [2]int64{
				computeRateBps(wanDown, wm.prevWANBytes[0], elapsedMs),
				computeRateBps(wanUp, wm.prevWANBytes[1], elapsedMs),
			}
		} else if !wanOK {
			wm.cachedWANRate = [2]int64{}
		}
		for mac, cur := range clientBytes {
			prev, ok := wm.prevClientBytes[mac]
			if ok {
				wm.cachedClientR[mac] = [2]int64{
					computeRateBps(cur[0], prev[0], elapsedMs),
					computeRateBps(cur[1], prev[1], elapsedMs),
				}
			} else {
				wm.cachedClientR[mac] = [2]int64{0, 0}
			}
		}
	}
	if hsOK {
		wm.prevHSBytes = [2]int64{hsDown, hsUp}
		wm.cachedHSCnt = [2]int64{hsDown, hsUp}
	} else if hotspotIface == "" {
		wm.cachedHSCnt = [2]int64{}
	}
	if wanOK {
		wm.prevWANBytes = [2]int64{wanDown, wanUp}
		wm.cachedWANCnt = [2]int64{wanDown, wanUp}
	} else if wanIface == "" {
		wm.cachedWANCnt = [2]int64{}
	}
	wm.prevClientBytes = clientBytes
	wm.prevSampleAt = now
	wm.lastHSIface = hotspotIface
	wm.lastWANIface = wanIface
}

func computeRateBps(current, previous, elapsedMs int64) int64 {
	if current <= previous || elapsedMs <= 0 {
		return 0
	}
	return (current - previous) * 1000 / elapsedMs
}

func readWANNetDev(path, iface string) (down, up int64, ok bool) {
	// For WAN interface, rx = download, tx = upload (opposite of hotspot AP).
	txDown, rxUp, found := readHotspotNetDev(path, iface)
	if !found {
		return 0, 0, false
	}
	return rxUp, txDown, true
}

func isValidWANName(name, hotspotIface string) bool {
	name = strings.TrimSpace(name)
	if name == "" || name == "lo" || name == hotspotIface {
		return false
	}
	if name == "local" || name == "main" || name == "default" || name == "local_network" {
		return false
	}
	if strings.HasPrefix(name, "dummy") || !ifacePattern.MatchString(name) {
		return false
	}
	allDigits := true
	for i := 0; i < len(name); i++ {
		if name[i] < '0' || name[i] > '9' {
			allDigits = false
			break
		}
	}
	return !allDigits
}

func parseTetherUpstreamInterface(tetheringOutput, hotspotIface string) string {
	m := tetherUpstreamPattern.FindStringSubmatch(tetheringOutput)
	if len(m) != 2 {
		return ""
	}
	for _, part := range strings.Split(m[1], ",") {
		cand := strings.TrimSpace(part)
		if isValidWANName(cand, hotspotIface) {
			return cand
		}
	}
	return ""
}

func parseSystemDefaultRuleInterface(ruleOutput, hotspotIface string) string {
	for _, line := range strings.Split(ruleOutput, "\n") {
		trimmed := strings.TrimSpace(line)
		if !strings.Contains(trimmed, "iif lo ") || !strings.Contains(trimmed, " lookup ") {
			continue
		}
		prefStr := strings.SplitN(trimmed, ":", 2)[0]
		pref, convErr := strconv.Atoi(strings.TrimSpace(prefStr))
		if convErr != nil || pref < 29000 {
			continue
		}
		fields := strings.Fields(trimmed)
		for i := 0; i < len(fields)-1; i++ {
			if fields[i] == "lookup" && isValidWANName(fields[i+1], hotspotIface) {
				return fields[i+1]
			}
		}
	}
	return ""
}

func (e *Engine) detectDefaultWANInterface(ctx context.Context, hotspotIface, tetheringOutput string) string {
	if active := e.getActiveWANInterface(); isValidWANName(active, hotspotIface) {
		return active
	}
	if upstream := parseTetherUpstreamInterface(tetheringOutput, hotspotIface); upstream != "" {
		return upstream
	}
	if hotspotIface != "" && ifacePattern.MatchString(hotspotIface) {
		if table := e.discoverHotspotUpstreamTable(ctx, hotspotIface); isValidWANName(table, hotspotIface) {
			return table
		}
	}
	if out, err := e.run(ctx, "ip", "-4", "rule", "show"); err == nil {
		if sysWAN := parseSystemDefaultRuleInterface(out, hotspotIface); sysWAN != "" {
			return sysWAN
		}
	}
	routePath := e.routeFilePath
	if routePath == "" {
		routePath = "/proc/net/route"
	}
	data, err := os.ReadFile(routePath)
	if err != nil {
		return ""
	}
	for _, line := range strings.Split(string(data), "\n")[1:] {
		fields := strings.Fields(line)
		if len(fields) >= 2 && fields[1] == "00000000" && isValidWANName(fields[0], hotspotIface) {
			return fields[0]
		}
	}
	return ""
}

func parseWifiStationDump(raw string, lang ...string) map[string]map[string]any {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	out := map[string]map[string]any{}
	curMAC := ""
	var sig int
	hasSig := false
	var txRate, rxRate float64
	hasTx, hasRx := false, false
	var connSec int64
	hasConn := false

	flush := func() {
		if curMAC == "" || !macPattern.MatchString(curMAC) {
			return
		}
		m := map[string]any{}
		if hasSig {
			m["signalDbm"] = sig
			label := trMsg(l, "Weak", "Zayıf", "弱")
			switch {
			case sig >= -55:
				label = trMsg(l, "Excellent", "Mükemmel", "极佳")
			case sig >= -67:
				label = trMsg(l, "Good", "İyi", "良好")
			case sig >= -78:
				label = trMsg(l, "Fair", "Orta", "一般")
			}
			m["signalLabel"] = label
		}
		if hasTx {
			m["txBitrateMbps"] = txRate
		}
		if hasRx {
			m["rxBitrateMbps"] = rxRate
		}
		if hasConn {
			m["connectedSeconds"] = connSec
			m["duration"] = formatDurationShort(connSec, l)
		}
		parts := []string{}
		if hasSig {
			parts = append(parts, fmt.Sprintf("%d dBm", sig))
		}
		if hasTx {
			parts = append(parts, fmt.Sprintf("%.0f Mbps", txRate))
		}
		if hasConn {
			parts = append(parts, formatDurationShort(connSec, l))
		}
		m["summary"] = strings.Join(parts, " · ")
		out[curMAC] = m
	}

	reSig := regexp.MustCompile(`signal(?:\s+avg)?:\s*(-?\d+)`)
	reTx := regexp.MustCompile(`tx bitrate:\s*([0-9.]+)`)
	reRx := regexp.MustCompile(`rx bitrate:\s*([0-9.]+)`)
	reConn := regexp.MustCompile(`connected time:\s*(\d+)`)

	for _, line := range strings.Split(raw, "\n") {
		trimmed := strings.TrimSpace(line)
		if strings.HasPrefix(trimmed, "Station ") {
			flush()
			fields := strings.Fields(trimmed)
			if len(fields) >= 2 {
				curMAC = strings.ToLower(fields[1])
			} else {
				curMAC = ""
			}
			sig, hasSig = 0, false
			txRate, rxRate, hasTx, hasRx = 0, 0, false, false
			connSec, hasConn = 0, false
			continue
		}
		if curMAC == "" {
			continue
		}
		if !hasSig {
			if m := reSig.FindStringSubmatch(trimmed); len(m) == 2 {
				if v, err := strconv.Atoi(m[1]); err == nil {
					sig, hasSig = v, true
				}
			}
		}
		if m := reTx.FindStringSubmatch(trimmed); len(m) == 2 {
			if v, err := strconv.ParseFloat(m[1], 64); err == nil {
				txRate, hasTx = v, true
			}
		}
		if m := reRx.FindStringSubmatch(trimmed); len(m) == 2 {
			if v, err := strconv.ParseFloat(m[1], 64); err == nil {
				rxRate, hasRx = v, true
			}
		}
		if m := reConn.FindStringSubmatch(trimmed); len(m) == 2 {
			if v, err := strconv.ParseInt(m[1], 10, 64); err == nil {
				connSec, hasConn = v, true
			}
		}
	}
	flush()
	return out
}

func formatDurationShort(sec int64, lang ...string) string {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	if sec < 60 {
		return trMsg(l, fmt.Sprintf("%ds", sec), fmt.Sprintf("%d sn", sec), fmt.Sprintf("%d 秒", sec))
	}
	if sec < 3600 {
		return trMsg(l, fmt.Sprintf("%dm", sec/60), fmt.Sprintf("%d dk", sec/60), fmt.Sprintf("%d 分钟", sec/60))
	}
	h := sec / 3600
	m := (sec % 3600) / 60
	if m == 0 {
		return trMsg(l, fmt.Sprintf("%dh", h), fmt.Sprintf("%d sa", h), fmt.Sprintf("%d 小时", h))
	}
	return trMsg(l, fmt.Sprintf("%dh %dm", h, m), fmt.Sprintf("%d sa %d dk", h, m), fmt.Sprintf("%d 小时 %d 分钟", h, m))
}

func (wm *WebPanelManager) refreshScan(ctx context.Context, force bool) (string, string, []discoveredClient, map[string]map[string]any) {
	wm.rateMu.Lock()
	if !force && !wm.lastClientsAt.IsZero() && time.Since(wm.lastClientsAt) < 5*time.Second {
		hsIf := wm.lastHSIface
		wanIf := wm.lastWANIface
		clients := append([]discoveredClient(nil), wm.lastClients...)
		sta := wm.lastWifiSta
		wm.rateMu.Unlock()
		return hsIf, wanIf, clients, sta
	}
	wm.rateMu.Unlock()

	hsIf, tetherOut := wm.engine.discoverHotspotState(ctx)
	var clients []discoveredClient
	sta := map[string]map[string]any{}
	if hsIf != "" {
		clients = wm.engine.discoverActiveClients(ctx, hsIf, tetherOut)
		wm.engine.updateKnownDevices(hsIf, clients)
		if dumpOut, err := wm.engine.run(ctx, "/system/bin/iw", "dev", hsIf, "station", "dump"); err == nil {
			sta = parseWifiStationDump(dumpOut)
		}
	}
	wanIf := wm.engine.detectDefaultWANInterface(ctx, hsIf, tetherOut)
	wm.rateMu.Lock()
	wm.lastHSIface = hsIf
	wm.lastWANIface = wanIf
	wm.lastClients = clients
	wm.lastClientsAt = time.Now()
	wm.lastWifiSta = sta
	wm.rateMu.Unlock()
	return hsIf, wanIf, clients, sta
}

func (wm *WebPanelManager) readCachedHotspotInfo(ctx context.Context, iface string) map[string]any {
	wm.rateMu.Lock()
	if wm.lastHSInfo != nil && wm.lastHSInfoIf == iface && time.Since(wm.lastHSInfoAt) < 30*time.Second {
		info := wm.lastHSInfo
		wm.rateMu.Unlock()
		return info
	}
	wm.rateMu.Unlock()

	info := readSoftAPInfo(ctx, wm.engine, iface)
	wm.rateMu.Lock()
	wm.lastHSInfo = info
	wm.lastHSInfoIf = iface
	wm.lastHSInfoAt = time.Now()
	wm.rateMu.Unlock()
	return info
}

func readSoftAPInfo(ctx context.Context, e *Engine, iface string) map[string]any {
	var iwOut, featOut, countryOut, allowedOut, runtimeOut, xmlOut string
	if iface != "" && ifacePattern.MatchString(iface) {
		iwOut, _ = e.run(ctx, "/system/bin/iw", "dev", iface, "info")
	}
	featOut, _ = e.run(ctx, "/system/bin/cmd", "wifi", "get-softap-supported-features")
	countryOut, _ = e.run(ctx, "/system/bin/cmd", "wifi", "get-country-code")
	allowedOut, _ = e.run(ctx, "/system/bin/cmd", "wifi", "get-allowed-channel", "-b", "7")
	runtimeOut, _ = e.run(ctx, "dumpsys", "wifi")
	// Never read passphrase/PSK/MAC lines from WifiConfigStoreSoftAp.xml.
	if rawXML, err := os.ReadFile("/data/misc/apexdata/com.android.wifi/WifiConfigStoreSoftAp.xml"); err == nil {
		var safeLines []string
		for _, l := range strings.Split(string(rawXML), "\n") {
			low := strings.ToLower(l)
			if strings.Contains(low, "passphrase") || strings.Contains(low, "macaddress") || strings.Contains(low, "psk") {
				continue
			}
			safeLines = append(safeLines, l)
		}
		xmlOut = strings.Join(safeLines, "\n")
	}

	ssid := ""
	if m := regexp.MustCompile(`(?m)^\s*ssid\s+(.+)$`).FindStringSubmatch(iwOut); len(m) == 2 {
		ssid = strings.TrimSpace(m[1])
	}
	if ssid == "" {
		if m := regexp.MustCompile(`<string name="WifiSsid">(?:&quot;)?(.*?)(?:&quot;)?</string>`).FindStringSubmatch(xmlOut); len(m) == 2 {
			ssid = strings.TrimSpace(m[1])
		}
	}

	bandLabel := trMsg("en", "Auto", "Otomatik", "自动")
	if m := regexp.MustCompile(`<int name="Band" value="(\d+)"`).FindStringSubmatch(xmlOut); len(m) == 2 {
		switch m[1] {
		case "1":
			bandLabel = "2.4 GHz"
		case "2":
			bandLabel = "5 GHz"
		case "3":
			bandLabel = "2.4 + 5 GHz"
		case "4":
			bandLabel = "6 GHz"
		}
	}
	channel := 0
	if m := regexp.MustCompile(`<int name="Channel" value="(\d+)"`).FindStringSubmatch(xmlOut); len(m) == 2 {
		channel, _ = strconv.Atoi(m[1])
	}
	securityLabel := trMsg("en", "Unknown", "Bilinmiyor", "未知")
	if m := regexp.MustCompile(`<int name="SecurityType" value="(\d+)"`).FindStringSubmatch(xmlOut); len(m) == 2 {
		switch m[1] {
		case "0":
			securityLabel = trMsg("en", "Open", "Açık", "开放")
		case "1":
			securityLabel = "WPA2-PSK"
		case "2":
			securityLabel = trMsg("en", "WPA3-SAE Transition", "WPA3-SAE Geçiş", "WPA3-SAE 过渡模式")
		case "3":
			securityLabel = "WPA3-SAE"
		}
	}
	hiddenSSID := strings.Contains(xmlOut, `<boolean name="HiddenSSID" value="true"`)
	maxClients := 0
	if m := regexp.MustCompile(`<int name="MaxNumberOfClients" value="(\d+)"`).FindStringSubmatch(xmlOut); len(m) == 2 {
		maxClients, _ = strconv.Atoi(m[1])
	}
	apIso := strings.Contains(xmlOut, `<boolean name="ClientIsolation" value="true"`)
	wifi6 := strings.Contains(xmlOut, `<boolean name="80211axEnabled" value="true"`)

	features := []string{}
	if strings.Contains(featOut, "wifi_softap_acs_supported") {
		features = append(features, trMsg("en", "Auto channel", "Otomatik kanal", "自动信道"))
	}
	if strings.Contains(featOut, "wifi_softap_wpa3_sae_supported") {
		features = append(features, "WPA3-SAE")
	}
	if strings.Contains(featOut, "wifi_softap_bridged_ap_supported") {
		features = append(features, trMsg("en", "Dual-band bridge", "Çift bant köprü", "双频桥接"))
	}
	if strings.Contains(featOut, "wifi_softap_mlo_supported") {
		features = append(features, "MLO")
	}
	countryCode := ""
	if m := regexp.MustCompile(`=\s*([A-Z0-9]{2})`).FindStringSubmatch(countryOut); len(m) == 2 {
		countryCode = m[1]
	}
	allowedFreqs := parseAllowedSAPChannels(allowedOut)

	activeFreq, activeCh := 0, 0
	bwLabel, stdLabel := "", ""
	for _, line := range strings.Split(runtimeOut, "\n") {
		if !strings.Contains(line, "SoftApInfo{") {
			continue
		}
		if iface != "" && !strings.Contains(line, iface+"=SoftApInfo{") && !strings.Contains(line, "mApInstanceIdentifier= "+iface) {
			continue
		}
		if m := regexp.MustCompile(`frequency=\s*(\d+)`).FindStringSubmatch(line); len(m) == 2 {
			activeFreq, _ = strconv.Atoi(m[1])
		}
		if m := regexp.MustCompile(`bandwidth=\s*(\d+)`).FindStringSubmatch(line); len(m) == 2 {
			switch m[1] {
			case "1", "2":
				bwLabel = "20 MHz"
			case "3":
				bwLabel = "40 MHz"
			case "4", "5":
				bwLabel = "80 MHz"
			case "6":
				bwLabel = "160 MHz"
			case "11":
				bwLabel = "320 MHz"
			}
		}
		if m := regexp.MustCompile(`wifiStandard=\s*(\d+)`).FindStringSubmatch(line); len(m) == 2 {
			switch m[1] {
			case "4":
				stdLabel = "Wi-Fi 4"
			case "5":
				stdLabel = "Wi-Fi 5"
			case "6":
				stdLabel = "Wi-Fi 6"
			case "8":
				stdLabel = "Wi-Fi 7"
			}
		}
		activeCh, _ = freqToChannel(activeFreq)
		break
	}

	ovr := loadHotspotRadioOverride(e.base)
	if ssid == "" && xmlOut == "" && len(features) == 0 && activeFreq == 0 && ovr.ForcedBand == 0 && ovr.ForcedFreqMhz == 0 {
		return nil
	}
	return map[string]any{
		"ssid":                 nullableString(ssid),
		"bandLabel":            bandLabel,
		"channel":              channel,
		"securityLabel":        securityLabel,
		"hiddenSsid":           hiddenSSID,
		"maxClients":           maxClients,
		"apClientIsolation":    apIso,
		"wifi6Enabled":         wifi6,
		"supportedFeatures":    features,
		"activeFreqMhz":        activeFreq,
		"activeChannel":        activeCh,
		"activeBandwidthLabel": bwLabel,
		"wifiStandardLabel":    stdLabel,
		"countryCode":          countryCode,
		"allowedSapFreqs":      allowedFreqs,
		"forcedBand":           ovr.ForcedBand,
		"forcedFreqMhz":        ovr.ForcedFreqMhz,
		"forcedChannel":        ovr.ForcedChannel,
		"forcedBandwidthMhz":   ovr.ForcedBandwidthMhz,
		"restartPending":       computeSoftAPRestartPending(activeFreq, bwLabel, ovr),
	}
}

func nullableString(s string) any {
	if s == "" {
		return nil
	}
	return s
}

func (wm *WebPanelManager) readTTLStateMap(ctx context.Context) map[string]any {
	wm.rateMu.Lock()
	if wm.lastTTLStatus != nil && time.Since(wm.lastTTLStatusAt) < 15*time.Second {
		st := wm.lastTTLStatus
		wm.rateMu.Unlock()
		return st
	}
	wm.rateMu.Unlock()

	cfgData, _ := os.ReadFile(filepath.Join(wm.engine.base, "ttl.conf"))
	cfg, err := parseTTLConfig(string(cfgData))
	if err != nil {
		cfg = TTLConfig{IPv4TTL: 65, IPv6Hop: 65}
	}
	v4Active := false
	v6Active := false
	if out, err := wm.engine.run(ctx, "iptables", "-t", "mangle", "-S", "PR_TTL_FWD"); err == nil && strings.Contains(out, "NFQUEUE") {
		v4Active = true
	} else if out, err := wm.engine.run(ctx, "iptables", "-t", "mangle", "-S", "PR_TTL_FWD"); err == nil && strings.Contains(out, "TTL") {
		v4Active = true
	}
	if out, err := wm.engine.run(ctx, "ip6tables", "-t", "mangle", "-S", "PR_HL_FWD"); err == nil && (strings.Contains(out, "NFQUEUE") || strings.Contains(out, "HL")) {
		v6Active = true
	}
	caps := wm.engine.getTTLCaps()
	st := map[string]any{
		"ipv4Enabled":  cfg.IPv4Enabled,
		"ipv4Ttl":      cfg.IPv4TTL,
		"ipv4Active":   v4Active,
		"ipv6Enabled":  cfg.IPv6Enabled,
		"ipv6HopLimit": cfg.IPv6Hop,
		"ipv6Active":   v6Active,
		"lastError":    nil,
		"capabilities": map[string]any{
			"ipv4Supported": caps.ipv4Backend != "",
			"ipv4Backend":   caps.ipv4Backend,
			"ipv4Reason":    "",
			"ipv6Supported": caps.ipv6Backend != "",
			"ipv6Backend":   caps.ipv6Backend,
			"ipv6Reason":    "",
		},
	}
	wm.rateMu.Lock()
	wm.lastTTLStatus = st
	wm.lastTTLStatusAt = time.Now()
	wm.rateMu.Unlock()
	return st
}

func (wm *WebPanelManager) readTTLClientMap() map[string]TTLClient {
	out := map[string]TTLClient{}
	data, err := os.ReadFile(filepath.Join(wm.engine.base, "ttl_clients.conf"))
	if err != nil {
		return out
	}
	for _, line := range strings.Split(string(data), "\n") {
		if strings.TrimSpace(line) == "" {
			continue
		}
		if c, err := parseTTLClient(line); err == nil {
			out[c.MAC] = c
		}
	}
	return out
}

func (wm *WebPanelManager) writeTTLClientMap(m map[string]TTLClient) error {
	keys := make([]string, 0, len(m))
	for k := range m {
		keys = append(keys, k)
	}
	sort.Strings(keys)
	var b strings.Builder
	for _, k := range keys {
		c := m[k]
		if c.IPv4Mode == "inherit" && c.IPv6Mode == "inherit" {
			continue
		}
		fmt.Fprintf(&b, "%s|%s|%d|%s|%d\n", c.MAC, c.IPv4Mode, c.IPv4TTL, c.IPv6Mode, c.IPv6Hop)
	}
	return atomicWrite(filepath.Join(wm.engine.base, "ttl_clients.conf"), b.String(), 0600)
}

func (wm *WebPanelManager) readProfilesAndStates() (map[string]Profile, map[string]QuotaState, map[string]ClientRules, map[string]policyRuntimeStatus) {
	profiles := map[string]Profile{}
	states := map[string]QuotaState{}
	rules := map[string]ClientRules{}
	statuses := map[string]policyRuntimeStatus{}

	files, _ := filepath.Glob(filepath.Join(wm.engine.base, "clients", "*.conf"))
	for _, f := range files {
		mac := strings.ToLower(strings.TrimSuffix(filepath.Base(f), ".conf"))
		raw, err := os.ReadFile(f)
		if err != nil {
			continue
		}
		p, err := parseProfile(string(raw))
		if err != nil {
			continue
		}
		profiles[mac] = p
		basePath := strings.TrimSuffix(f, ".conf")
		if stData, err := os.ReadFile(basePath + ".state"); err == nil {
			states[mac] = parseQuotaState(string(stData))
		}
		rules[mac] = loadClientRules(basePath + ".rules.json")
		if srData, err := os.ReadFile(basePath + ".status.json"); err == nil {
			var sr policyRuntimeStatus
			if json.Unmarshal(srData, &sr) == nil {
				statuses[mac] = sr
			}
		}
	}
	return profiles, states, rules, statuses
}

func (wm *WebPanelManager) ensureProfileForMAC(mac, address, iface string, reqPref int, lang ...string) (Profile, error) {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	mac = strings.ToLower(strings.TrimSpace(mac))
	if !macPattern.MatchString(mac) {
		return Profile{}, fmt.Errorf("%s", trMsg(l, "Invalid MAC address.", "Geçersiz MAC adresi.", "无效的 MAC 地址。"))
	}
	path := filepath.Join(wm.engine.base, "clients", mac+".conf")
	if raw, err := os.ReadFile(path); err == nil {
		if p, err := parseProfile(string(raw)); err == nil {
			if address != "" && net.ParseIP(address) != nil {
				p.IPv4 = address
			}
			if iface != "" && ifacePattern.MatchString(iface) {
				p.Interface = iface
			}
			return p, nil
		}
	}
	if iface == "" || !ifacePattern.MatchString(iface) {
		iface = "ap0"
	}
	if net.ParseIP(address) == nil {
		address = "0.0.0.0"
	}
	used := map[int]bool{}
	files, _ := filepath.Glob(filepath.Join(wm.engine.base, "clients", "*.conf"))
	for _, f := range files {
		if raw, err := os.ReadFile(f); err == nil {
			if p, err := parseProfile(string(raw)); err == nil {
				used[p.Preference] = true
			}
		}
	}
	pref := reqPref
	if pref < 1000 || pref > 60000 || used[pref] {
		pref = allocateTCPreference(mac, used)
	}
	return Profile{
		Interface:  iface,
		IPv4:       address,
		MAC:        mac,
		Preference: pref,
		Period:     "total",
		Action:     "block",
	}, nil
}

func (wm *WebPanelManager) writeProfile(p Profile) error {
	if err := os.MkdirAll(filepath.Join(wm.engine.base, "clients"), 0700); err != nil {
		return err
	}
	return atomicWrite(filepath.Join(wm.engine.base, "clients", p.MAC+".conf"), p.line()+"\n", 0600)
}

func (wm *WebPanelManager) readCoreModuleMap() map[string]any {
	modProp, _ := os.ReadFile(filepath.Join(wm.engine.module, "module.prop"))
	ver, verCode := "", 0
	for _, line := range strings.Split(string(modProp), "\n") {
		if strings.HasPrefix(line, "version=") {
			ver = strings.TrimSpace(strings.TrimPrefix(line, "version="))
		} else if strings.HasPrefix(line, "versionCode=") {
			verCode, _ = strconv.Atoi(strings.TrimSpace(strings.TrimPrefix(line, "versionCode=")))
		}
	}
	_, disErr := os.Stat(filepath.Join(wm.engine.module, "disable"))
	_, updErr := os.Stat(filepath.Join(wm.engine.module, "update"))
	ttlRunning := false
	if out, err := exec.Command("pidof", "pocket_ttl").Output(); err == nil && strings.TrimSpace(string(out)) != "" {
		ttlRunning = true
	}
	errBytes, _ := readDaemonErrInfo(wm.engine.base, 1)
	rootMgr := detectRootManager()
	return map[string]any{
		"rootManager":      rootMgr,
		"installed":        ver != "" || verCode > 0,
		"version":          nullableString(ver),
		"versionCode":      verCode,
		"disabled":         disErr == nil,
		"updatePending":    updErr == nil,
		"pocketdRunning":   true,
		"pocketdPid":       os.Getpid(),
		"pocketTtlRunning": ttlRunning,
		"errBytes":         errBytes,
	}
}

func detectRootManager() string {
	if out, err := exec.Command("/data/adb/ksud", "-V").Output(); err == nil {
		if v := strings.TrimSpace(string(out)); v != "" {
			return "KernelSU (" + v + ")"
		}
	}
	if out, err := exec.Command("/data/adb/apd", "-V").Output(); err == nil {
		if v := strings.TrimSpace(string(out)); v != "" {
			return "APatch (" + v + ")"
		}
	}
	if out, err := exec.Command("magisk", "-v").Output(); err == nil {
		if v := strings.TrimSpace(string(out)); v != "" {
			return "Magisk (" + v + ")"
		}
	}
	return "Root"
}

func (wm *WebPanelManager) buildState(ctx context.Context, forceScan bool, lang ...string) map[string]any {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	hsIf, wanIf, activeClients, wifiSta := wm.refreshScan(ctx, forceScan)
	var ep *hotspotLanEndpoint
	if eps := findHotspotLanEndpoints(hsIf, wm.preferredHotspotIP()); len(eps) > 0 {
		c := eps[0]
		ep = &c
	}
	hsIP := ""
	if ep != nil {
		hsIP = ep.IPAddress
		if hsIf == "" {
			hsIf = ep.InterfaceName
		}
	}

	profiles, states, rulesMap, statusMap := wm.readProfilesAndStates()
	deviceNames := loadDeviceNames(wm.engine.base)
	known := loadKnownDevices(wm.engine.base)
	ttlClients := wm.readTTLClientMap()
	ttlMap := wm.readTTLStateMap(ctx)
	gp := loadGlobalPolicy(wm.engine.base)
	gs, _ := loadGlobalState(wm.engine.base)
	uh := loadUsageHistory(wm.engine.base)
	netCfg, _ := loadNetworkConfig(wm.engine.base)
	var netStatus map[string]any
	if nsData, err := os.ReadFile(filepath.Join(wm.engine.base, "network.status.json")); err == nil {
		_ = json.Unmarshal(nsData, &netStatus)
	}
	if netStatus == nil {
		netStatus = map[string]any{}
	}
	hsInfo := wm.readCachedHotspotInfo(ctx, hsIf)
	unkPol, _, _ := loadUnknownPolicy(wm.engine.base)
	unkEv := loadUnknownEvents(wm.engine.base)

	nowSec := time.Now().Unix()
	if wm.engine.portalServer != nil {
		liveSessions, liveUses := wm.engine.portalServer.SnapshotSessions(nowSec)
		netStatus["portalVoucherUses"] = liveUses
		if netCfg.Portal.Enabled {
			netStatus["portalSessions"] = liveSessions
			netStatus["portalSessionsCount"] = len(liveSessions)
		}
	}
	activeKicks := map[string]int64{}
	if wm.engine.l2Guard != nil {
		for _, k := range wm.engine.l2Guard.Snapshot(nowSec) {
			activeKicks[k.MAC] = k.UntilEpoch
		}
	}

	activeMap := map[string]discoveredClient{}
	for _, c := range activeClients {
		activeMap[strings.ToLower(c.MAC)] = c
	}
	knownMap := map[string]KnownDevice{}
	for _, k := range known {
		knownMap[strings.ToLower(k.MAC)] = k
	}
	allMACs := map[string]bool{}
	for mac := range activeMap {
		allMACs[mac] = true
	}
	for mac := range knownMap {
		allMACs[mac] = true
	}
	for mac := range profiles {
		allMACs[mac] = true
	}

	wm.rateMu.Lock()
	hsRate := wm.cachedHSRate
	hsCnt := wm.cachedHSCnt
	wanRate := wm.cachedWANRate
	wanCnt := wm.cachedWANCnt
	clientRates := map[string][2]int64{}
	for k, v := range wm.cachedClientR {
		clientRates[k] = v
	}
	wm.rateMu.Unlock()

	groupMap := groupByMAC(netCfg.Groups)
	allowlistSet := map[string]bool{}
	for _, m := range netCfg.Firewall.AllowlistClients {
		allowlistSet[strings.ToLower(m)] = true
	}
	dnsClientMap := map[string]DNSClientRule{}
	for _, d := range netCfg.DNS.Clients {
		dnsClientMap[strings.ToLower(d.MAC)] = d
	}
	qosClientMap := map[string]string{}
	for _, q := range netCfg.QoS.Clients {
		qosClientMap[strings.ToLower(q.MAC)] = q.Priority
	}
	vpnClientMap := map[string]string{}
	for _, v := range netCfg.VPN.Clients {
		vpnClientMap[strings.ToLower(v.MAC)] = v.Action
	}

	dt := wm.engine.now(ctx)
	clientsOut := make([]map[string]any, 0, len(allMACs))
	for mac := range allMACs {
		ac, isOnline := activeMap[mac]
		kd, hasKnown := knownMap[mac]
		prof, hasProf := profiles[mac]
		st := states[mac]
		rules := rulesMap[mac]
		if !hasProf {
			rules = defaultClientRules()
		}
		sr := statusMap[mac]
		addr := ac.IP
		if addr == "" && hasKnown {
			addr = kd.Address
		}
		if addr == "" && hasProf {
			addr = prof.IPv4
		}
		if addr == "" {
			continue
		}
		customName := deviceNames[mac]
		baseName := kd.Name
		displayName := customName
		if displayName == "" {
			displayName = baseName
		}
		if displayName == "" {
			displayName = addr
		}
		pref := prof.Preference
		if pref == 0 {
			pref = allocateTCPreference(mac, nil)
		}
		effBlk, effDown, effUp, effReason := false, int64(0), int64(0), ""
		if hasProf {
			effBlk, effDown, effUp, effReason = effectivePolicyWithGroup(prof, rules, groupMap[mac], st.Status == "exhausted", dt)
		}
		timedBlk := rules.BlockUntilEpoch > nowSec
		cr := clientRates[mac]
		var rlObj any
		if hasProf && (prof.DownMbps > 0 || prof.UpMbps > 0) {
			rlObj = map[string]any{
				"downloadMbps": prof.DownMbps,
				"uploadMbps":   prof.UpMbps,
				"tcPreference": pref,
			}
		}
		var qObj any
		if hasProf && prof.Quota > 0 {
			periodUsed := (st.Downloaded + st.Uploaded) - st.PeriodBase
			if periodUsed < 0 {
				periodUsed = 0
			}
			qObj = map[string]any{
				"quotaBytes":      prof.Quota,
				"periodUsedBytes": periodUsed,
				"period":          prof.Period,
				"periodLabel":     quotaPeriodLabel(prof.Period, l),
				"periodKey":       st.PeriodKey,
				"periodStartDate": nullableString(prof.PeriodStartDate),
				"periodEndDate":   nullableString(prof.PeriodEndDate),
				"action":          prof.Action,
				"actionLabel":     quotaActionLabel(prof.Action, l),
				"exhausted":       st.Status == "exhausted",
			}
		}
		dnsRule := dnsClientMap[mac]
		dnsMode := dnsRule.Mode
		if dnsMode == "" {
			dnsMode = "inherit"
		}
		ttlOvr, hasTTL := ttlClients[mac]
		if !hasTTL {
			ttlOvr = TTLClient{MAC: mac, IPv4Mode: "inherit", IPv4TTL: 65, IPv6Mode: "inherit", IPv6Hop: 65}
		}
		qosP := qosClientMap[mac]
		if qosP == "" {
			qosP = "normal"
		}
		vpnA := vpnClientMap[mac]
		if vpnA == "" {
			vpnA = "inherit"
		}
		var grpID, grpName any
		if g := groupMap[mac]; g != nil {
			grpID = g.ID
			grpName = g.Name
		}
		var firstSeen, lastSeen any
		if hasKnown && kd.FirstSeenAtMillis > 0 {
			firstSeen = kd.FirstSeenAtMillis
		}
		if hasKnown && kd.LastSeenAtMillis > 0 {
			lastSeen = kd.LastSeenAtMillis
		}
		var staObj any
		if s, ok := wifiSta[mac]; ok {
			staCopy := make(map[string]any, len(s))
			for k, v := range s {
				staCopy[k] = v
			}
			if sig, ok := staCopy["signalDbm"].(int); ok {
				label := trMsg(l, "Weak", "Zayıf", "弱")
				switch {
				case sig >= -55:
					label = trMsg(l, "Excellent", "Mükemmel", "极佳")
				case sig >= -67:
					label = trMsg(l, "Good", "İyi", "良好")
				case sig >= -78:
					label = trMsg(l, "Fair", "Orta", "一般")
				}
				staCopy["signalLabel"] = label
			}
			if connSec, ok := staCopy["connectedSeconds"].(int64); ok {
				dur := formatDurationShort(connSec, l)
				staCopy["duration"] = dur
				parts := []string{}
				if sig, ok := staCopy["signalDbm"].(int); ok {
					parts = append(parts, fmt.Sprintf("%d dBm", sig))
				}
				if tx, ok := staCopy["txBitrateMbps"].(float64); ok {
					parts = append(parts, fmt.Sprintf("%.0f Mbps", tx))
				}
				parts = append(parts, dur)
				staCopy["summary"] = strings.Join(parts, " · ")
			}
			staObj = staCopy
		}
		applyStatus := sr.State
		if applyStatus == "" {
			applyStatus = "unknown"
		}
		var syncAt any
		if sr.LastSyncAtMillis > 0 {
			syncAt = sr.LastSyncAtMillis
		}
		clientsOut = append(clientsOut, map[string]any{
			"address":                addr,
			"mac":                    mac,
			"name":                   nullableString(baseName),
			"customName":             nullableString(customName),
			"displayName":            displayName,
			"isOnline":               isOnline,
			"presenceKnown":          true,
			"firstSeenAtMillis":      firstSeen,
			"lastSeenAtMillis":       lastSeen,
			"tcPreference":           pref,
			"policyApplyStatus":      applyStatus,
			"policyLastError":        nullableString(sr.LastError),
			"policyLastSyncAtMillis": syncAt,
			"blocked":                prof.Blocked || effBlk,
			"activeReason":           effReason,
			"effectiveDownMbps":      effDown,
			"effectiveUpMbps":        effUp,
			"isTimedBlocked":         timedBlk,
			"l2KickUntilEpoch":       activeKicks[mac],
			"rules":                  rules,
			"dnsOverride":            map[string]any{"mode": dnsMode, "server": dnsRule.Server},
			"qosPriority":            qosP,
			"groupId":                grpID,
			"groupName":              grpName,
			"inAllowlist":            allowlistSet[mac],
			"vpnAction":              vpnA,
			"downloadBytes":          st.Downloaded,
			"uploadBytes":            st.Uploaded,
			"lifetimeUsedBytes":      st.Downloaded + st.Uploaded,
			"downloadSpeedBps":       cr[0],
			"uploadSpeedBps":         cr[1],
			"droppedDownPkts":        0,
			"droppedUpPkts":          0,
			"rateLimit":              rlObj,
			"quota":                  qObj,
			"wifiStation":            staObj,
			"ttlOverride": map[string]any{
				"ipv4Mode":     ttlOvr.IPv4Mode,
				"ipv4Ttl":      ttlOvr.IPv4TTL,
				"ipv6Mode":     ttlOvr.IPv6Mode,
				"ipv6HopLimit": ttlOvr.IPv6Hop,
				"isDefault":    ttlOvr.IPv4Mode == "inherit" && ttlOvr.IPv6Mode == "inherit",
			},
		})
	}
	sort.Slice(clientsOut, func(i, j int) bool {
		oi, _ := clientsOut[i]["isOnline"].(bool)
		oj, _ := clientsOut[j]["isOnline"].(bool)
		if oi != oj {
			return oi
		}
		li, _ := clientsOut[i]["lastSeenAtMillis"].(int64)
		lj, _ := clientsOut[j]["lastSeenAtMillis"].(int64)
		return li > lj
	})

	// Strip WireGuard secret keys before sending state to browser.
	safeWG := netCfg.WireGuard
	safeWG.PrivateKey = ""
	for i := range safeWG.Peers {
		safeWG.Peers[i].PresharedKey = ""
	}
	netOut := map[string]any{
		"dns":          netCfg.DNS,
		"firewall":     netCfg.Firewall,
		"qos":          netCfg.QoS,
		"vpn":          netCfg.VPN,
		"wan":          netCfg.WAN,
		"portForwards": nonNilSlice(netCfg.PortForwards),
		"staticRoutes": nonNilSlice(netCfg.StaticRoutes),
		"alerts":       netCfg.Alerts,
		"groups":       nonNilSlice(netCfg.Groups),
		"dhcp":         netCfg.DHCP,
		"wireguard":    safeWG,
		"openvpn":      netCfg.OpenVPN,
		"portal":       netCfg.Portal,
		"status":       netStatus,
	}

	gpUsed := (gs.Down + gs.Up) - gs.PeriodBase
	if gpUsed < 0 {
		gpUsed = 0
	}
	gpObj := map[string]any{
		"enabled":      gp.Enabled,
		"quotaBytes":   gp.Quota,
		"period":       gp.Period,
		"action":       gp.Action,
		"startDate":    nullableString(gp.StartDate),
		"endDate":      nullableString(gp.EndDate),
		"downMbps":     gp.DownMbps,
		"upMbps":       gp.UpMbps,
		"throttleMbps": gp.ThrottleMbps,
		"usedBytes":    gpUsed,
		"periodKey":    gs.PeriodKey,
		"exhausted":    gs.Exhausted,
	}

	hourly := make([]map[string]any, 0, len(uh.Hourly))
	for _, b := range uh.Hourly {
		hourly = append(hourly, map[string]any{"key": b.Key, "downloadBytes": b.Download, "uploadBytes": b.Upload, "totalBytes": b.Download + b.Upload})
	}
	daily := make([]map[string]any, 0, len(uh.Daily))
	for _, b := range uh.Daily {
		daily = append(daily, map[string]any{"key": b.Key, "downloadBytes": b.Download, "uploadBytes": b.Upload, "totalBytes": b.Download + b.Upload})
	}

	_, errTail := readDaemonErrInfo(wm.engine.base, 20)
	auditOut := loadAuditLog(wm.engine.base, 30)
	wpSnap := wm.Status(hsIf)

	var wanTraffic any
	if wanIf != "" {
		wanTraffic = map[string]any{
			"downloadSpeedBps": wanRate[0],
			"uploadSpeedBps":   wanRate[1],
			"downloadBytes":    wanCnt[0],
			"uploadBytes":      wanCnt[1],
		}
	}

	return map[string]any{
		"ok":                true,
		"rootGranted":       true,
		"scannedAt":         time.Now().Format("15:04:05"),
		"hotspotInterface":  hsIf,
		"hotspotIp":         hsIP,
		"upstreamInterface": nullableString(wanIf),
		"hotspotTraffic": map[string]any{
			"downloadSpeedBps": hsRate[0],
			"uploadSpeedBps":   hsRate[1],
			"downloadBytes":    hsCnt[0],
			"uploadBytes":      hsCnt[1],
		},
		"wanTraffic":         wanTraffic,
		"globalPolicy":       gpObj,
		"usageHistory":       map[string]any{"hourly": hourly, "daily": daily},
		"network":            netOut,
		"hotspot":            localizeHotspotInfo(hsInfo, l),
		"hotspotBoot":        wm.engine.hotspotBootSnapshot(),
		"deviceHealth":       wm.engine.ReadDeviceHealth(ctx),
		"unknownClientBlock": unkPol.BlockUnknown,
		"unknownEvents":      nonNilSlice(unkEv.Recent),
		"coreModule":         wm.readCoreModuleMap(),
		"webPanel":           wpSnap,
		"ttl":                ttlMap,
		"auditLog":           auditOut,
		"pocketdErrTail":     errTail,
		"serverTimeEpoch":    nowSec,
		"activeL2Kicks":      activeKicks,
		"clients":            clientsOut,
	}
}

func nonNilSlice[T any](s []T) []T {
	if s == nil {
		return []T{}
	}
	return s
}

func localizeHotspotInfo(hs map[string]any, lang string) map[string]any {
	if hs == nil {
		return nil
	}
	if lang != "tr" && lang != "zh" {
		return hs
	}
	labels := map[string]string{
		"Auto":                "Otomatik",
		"Unknown":             "Bilinmiyor",
		"Open":                "Açık",
		"WPA3-SAE Transition": "WPA3-SAE Geçiş",
		"Auto channel":        "Otomatik kanal",
		"Dual-band bridge":    "Çift bant köprü",
	}
	if lang == "zh" {
		labels = map[string]string{
			"Auto":                "自动",
			"Unknown":             "未知",
			"Open":                "开放",
			"WPA3-SAE Transition": "WPA3-SAE 过渡模式",
			"Auto channel":        "自动信道",
			"Dual-band bridge":    "双频桥接",
		}
	}
	out := make(map[string]any, len(hs))
	for k, v := range hs {
		out[k] = v
	}
	if out["bandLabel"] == "Auto" {
		out["bandLabel"] = labels["Auto"]
	}
	switch out["securityLabel"] {
	case "Unknown":
		out["securityLabel"] = labels["Unknown"]
	case "Open":
		out["securityLabel"] = labels["Open"]
	case "WPA3-SAE Transition":
		out["securityLabel"] = labels["WPA3-SAE Transition"]
	}
	if feats, ok := out["supportedFeatures"].([]string); ok {
		translated := make([]string, len(feats))
		for i, f := range feats {
			switch f {
			case "Auto channel":
				translated[i] = labels["Auto channel"]
			case "Dual-band bridge":
				translated[i] = labels["Dual-band bridge"]
			default:
				translated[i] = f
			}
		}
		out["supportedFeatures"] = translated
	}
	return out
}

func quotaPeriodLabel(p string, lang ...string) string {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	switch p {
	case "daily":
		return trMsg(l, "Daily", "Günlük", "每日")
	case "weekly":
		return trMsg(l, "Weekly", "Haftalık", "每周")
	case "monthly":
		return trMsg(l, "Monthly", "Aylık", "每月")
	case "custom":
		return trMsg(l, "Custom dates", "Özel tarih", "自定义日期")
	default:
		return trMsg(l, "Total", "Toplam", "总计")
	}
}

func quotaActionLabel(a string, lang ...string) string {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	switch a {
	case "throttle":
		return trMsg(l, "Throttle speed", "Hızı düşür", "限速")
	case "warn":
		return trMsg(l, "Warn only", "Yalnızca uyar", "仅警告")
	default:
		return trMsg(l, "Block internet", "İnterneti kes", "禁止上网")
	}
}

func (wm *WebPanelManager) triggerApply() {
	wm.BumpMutation()
	wm.engine.triggerAsyncReconcile(15 * time.Second)
}

func decodeJSONBody(w http.ResponseWriter, r *http.Request, maxBytes int64, dst any) bool {
	if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, maxBytes)).Decode(dst); err != nil {
		writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(reqLang(r), "Invalid request.", "Geçersiz istek.", "请求无效。")})
		return false
	}
	return true
}

func (wm *WebPanelManager) attachViewerInfo(r *http.Request, state map[string]any) map[string]any {
	if state == nil {
		return nil
	}
	viewerIP := normalizeViewerIP(r.RemoteAddr)
	state["viewerIp"] = nullableString(viewerIP)
	var viewerMAC string
	if viewerIP != "" && viewerIP != "127.0.0.1" && viewerIP != "::1" {
		if clients, ok := state["clients"].([]map[string]any); ok {
			for _, c := range clients {
				online, _ := c["isOnline"].(bool)
				addr, _ := c["address"].(string)
				mac, _ := c["mac"].(string)
				if online && addr == viewerIP && mac != "" {
					viewerMAC = strings.ToLower(mac)
					break
				}
			}
		}
		if viewerMAC == "" {
			if netMap, ok := state["network"].(map[string]any); ok {
				if stMap, ok := netMap["status"].(map[string]any); ok {
					if leases, ok := stMap["dhcpLeases"].([]any); ok {
						for _, item := range leases {
							if lm, ok := item.(map[string]any); ok {
								lip, _ := lm["ipv4"].(string)
								lmac, _ := lm["mac"].(string)
								if lip == viewerIP && lmac != "" {
									viewerMAC = strings.ToLower(lmac)
									break
								}
							}
						}
					}
				}
			}
		}
	}
	state["viewerMac"] = nullableString(viewerMAC)
	return state
}

func (wm *WebPanelManager) dispatchAPI(w http.ResponseWriter, r *http.Request, _ *webPanelSession) {
	ctx := r.Context()
	lang := reqLang(r)
	path := r.URL.Path
	method := r.Method
	base := wm.engine.base

	switch {
	case method == http.MethodGet && path == "/api/state":
		writeAPIJSON(w, http.StatusOK, wm.attachViewerInfo(r, wm.buildState(ctx, false, lang)))

	case method == http.MethodPost && path == "/api/scan":
		writeAPIJSON(w, http.StatusOK, wm.attachViewerInfo(r, wm.buildState(ctx, true, lang)))

	case method == http.MethodPost && path == "/api/webpanel/password":
		var body struct {
			CurrentPassword string `json:"currentPassword"`
			NewPassword     string `json:"newPassword"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		wm.mu.Lock()
		if wm.cfg.hasPassword() && !verifyWebPanelPassword(wm.cfg, body.CurrentPassword) {
			wm.mu.Unlock()
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Current password is incorrect.", "Mevcut parola hatalı.", "当前密码不正确。")})
			return
		}
		salt, hash, err := hashWebPanelPassword(body.NewPassword, lang)
		if err != nil {
			wm.mu.Unlock()
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.cfg.PasswordSalt = salt
		wm.cfg.PasswordHash = hash
		err = writeWebPanelConfig(base, wm.cfg)
		wm.mu.Unlock()
		if err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Web panel password", "Web paneli parolası", "Web 面板密码"), trMsg(lang, "Password updated.", "Parola güncellendi.", "密码已更新。"), true)
		wm.BumpMutation()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Web panel password updated.", "Web paneli parolası güncellendi.", "Web 面板密码已更新。")})

	case method == http.MethodPost && path == "/api/client/name":
		var body struct {
			MAC  string `json:"mac"`
			Name string `json:"name"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		if err := saveDeviceName(base, body.MAC, body.Name, lang); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.BumpMutation()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true})

	case method == http.MethodPost && path == "/api/client/block":
		var body struct {
			MAC          string `json:"mac"`
			Address      string `json:"address"`
			Blocked      bool   `json:"blocked"`
			TCPreference int    `json:"tcPreference"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		hsIf, _ := wm.engine.discoverHotspotState(ctx)
		p, err := wm.ensureProfileForMAC(body.MAC, body.Address, hsIf, body.TCPreference, lang)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		p.Blocked = body.Blocked
		if err := wm.writeProfile(p); err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		msg := trMsg(lang, "Device unblocked.", "Cihaz engeli kaldırıldı.", "设备已解除封禁。")
		if body.Blocked {
			msg = trMsg(lang, "Device blocked.", "Cihaz engellendi.", "设备已封禁。")
		}
		wm.engine.recordAudit("Web", msg, p.MAC, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": msg})

	case method == http.MethodPost && path == "/api/clients/kick":
		var body struct {
			MAC             string `json:"mac"`
			Interface       string `json:"interface"`
			DurationSeconds int64  `json:"durationSeconds"`
			Cancel          bool   `json:"cancel"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		mac := strings.ToLower(strings.TrimSpace(body.MAC))
		if !macPattern.MatchString(mac) {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Invalid MAC address.", "Geçersiz MAC adresi.", "无效的 MAC 地址。")})
			return
		}
		if body.Cancel {
			cancelled := wm.engine.l2Guard != nil && wm.engine.l2Guard.Cancel(mac)
			msg := trMsg(lang, "No active L2 kick entry found.", "Aktif L2 uzaklaştırma kaydı bulunamadı.", "未找到有效的 L2 踢除记录。")
			if cancelled {
				msg = trMsg(lang, "L2 deauth guard lifted for client.", "İstemcinin L2 uzaklaştırma koruması kaldırıldı.", "已解除该客户端的 L2 去认证保护。")
			}
			wm.engine.recordAudit("Web", trMsg(lang, "L2 kick cancelled", "L2 uzaklaştırma kaldırıldı", "已取消 L2 踢除"), mac, true)
			wm.BumpMutation()
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "cancelled": cancelled, "message": msg})
			return
		}
		iface := strings.TrimSpace(body.Interface)
		if iface == "" {
			iface, _ = wm.engine.discoverHotspotState(ctx)
		}
		entry, err := wm.engine.l2Guard.Kick(ctx, iface, mac, body.DurationSeconds)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		msg := trMsg(lang,
			fmt.Sprintf("Client kept off Wi-Fi for %ds (L2 Deauth Guard).", entry.RemainingSeconds),
			fmt.Sprintf("İstemci %d sn boyunca Wi-Fi'dan uzaklaştırıldı (L2 Deauth Guard).", entry.RemainingSeconds),
			fmt.Sprintf("客户端已禁止连接 Wi-Fi %d 秒（L2 去认证保护）。", entry.RemainingSeconds),
		)
		wm.engine.recordAudit("Web", trMsg(lang, "Kick from Wi-Fi (L2)", "Wi-Fi'dan at (L2)", "从 Wi-Fi 踢除（L2）"), mac+" · "+msg, true)
		wm.BumpMutation()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "mac": entry.MAC, "untilEpoch": entry.UntilEpoch, "remainingSeconds": entry.RemainingSeconds, "message": msg})

	case method == http.MethodGet && path == "/api/clients/kicks":
		var kicks []L2KickEntry
		if wm.engine.l2Guard != nil {
			kicks = wm.engine.l2Guard.Snapshot(time.Now().Unix())
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "kicks": nonNilSlice(kicks)})

	case method == http.MethodPost && path == "/api/client/timed-block":
		var body struct {
			MAC             string `json:"mac"`
			Address         string `json:"address"`
			TCPreference    int    `json:"tcPreference"`
			BlockUntilEpoch *int64 `json:"blockUntilEpoch"`
			DurationMinutes int64  `json:"durationMinutes"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		hsIf, _ := wm.engine.discoverHotspotState(ctx)
		p, err := wm.ensureProfileForMAC(body.MAC, body.Address, hsIf, body.TCPreference, lang)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		if err := wm.writeProfile(p); err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		until := int64(0)
		if body.BlockUntilEpoch != nil {
			if *body.BlockUntilEpoch > 0 {
				until = *body.BlockUntilEpoch
			}
		} else if body.DurationMinutes > 0 {
			m := body.DurationMinutes
			if m > 7*24*60 {
				m = 7 * 24 * 60
			}
			until = time.Now().Unix() + m*60
		}
		rPath := filepath.Join(base, "clients", p.MAC+".rules.json")
		rules := loadClientRules(rPath)
		rules.BlockUntilEpoch = until
		if err := writeClientRules(rPath, rules); err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		msg := trMsg(lang, "Timed block removed.", "Süreli engel kaldırıldı.", "已解除定时封禁。")
		if until > 0 {
			msg = trMsg(lang, "Timed block applied.", "Süreli engel uygulandı.", "已应用定时封禁。")
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Timed block", "Süreli engelleme", "定时封禁"), p.MAC+" · "+msg, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "blockUntilEpoch": until, "message": msg})

	case method == http.MethodPost && path == "/api/client/schedule":
		var body struct {
			MAC          string `json:"mac"`
			Address      string `json:"address"`
			TCPreference int    `json:"tcPreference"`
			Enabled      bool   `json:"enabled"`
			Mode         string `json:"mode"`
			StartTime    string `json:"startTime"`
			EndTime      string `json:"endTime"`
			Days         string `json:"days"`
			ThrottleMbps int64  `json:"throttleMbps"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		hsIf, _ := wm.engine.discoverHotspotState(ctx)
		p, err := wm.ensureProfileForMAC(body.MAC, body.Address, hsIf, body.TCPreference, lang)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		_ = wm.writeProfile(p)
		rPath := filepath.Join(base, "clients", p.MAC+".rules.json")
		rules := loadClientRules(rPath)
		rules.Schedule = ClientSchedule{
			Enabled:      body.Enabled,
			Mode:         body.Mode,
			StartTime:    strings.TrimSpace(body.StartTime),
			EndTime:      strings.TrimSpace(body.EndTime),
			Days:         strings.TrimSpace(body.Days),
			ThrottleMbps: body.ThrottleMbps,
		}
		if err := writeClientRules(rPath, rules); err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Schedule", "Zaman planı", "计划"), p.MAC, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Schedule saved.", "Zaman planı kaydedildi.", "计划已保存。")})

	case method == http.MethodPost && path == "/api/client/speed":
		var body struct {
			MAC          string `json:"mac"`
			Address      string `json:"address"`
			TCPreference int    `json:"tcPreference"`
			DownloadMbps int64  `json:"downloadMbps"`
			UploadMbps   int64  `json:"uploadMbps"`
			Remove       bool   `json:"remove"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		hsIf, _ := wm.engine.discoverHotspotState(ctx)
		p, err := wm.ensureProfileForMAC(body.MAC, body.Address, hsIf, body.TCPreference, lang)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		if body.Remove {
			p.DownMbps = 0
			p.UpMbps = 0
		} else {
			if body.DownloadMbps < 0 || body.DownloadMbps > 1000 || body.UploadMbps < 0 || body.UploadMbps > 1000 {
				writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Speed limit must be between 0 and 1000 Mbit/s.", "Hız sınırı 0–1000 Mbit/s arasında olmalı.", "限速必须在 0 到 1000 Mbit/s 之间。")})
				return
			}
			p.DownMbps = body.DownloadMbps
			p.UpMbps = body.UploadMbps
		}
		if err := wm.writeProfile(p); err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		msg := trMsg(lang, "Speed limit applied.", "Hız sınırı uygulandı.", "限速已应用。")
		if body.Remove || (p.DownMbps == 0 && p.UpMbps == 0) {
			msg = trMsg(lang, "Speed limit removed.", "Hız sınırı kaldırıldı.", "限速已移除。")
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Speed limit", "Hız sınırı", "限速"), p.MAC+" · "+msg, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": msg})

	case method == http.MethodPost && path == "/api/client/quota":
		var body struct {
			MAC             string `json:"mac"`
			Address         string `json:"address"`
			TCPreference    int    `json:"tcPreference"`
			Op              string `json:"op"`
			Amount          int64  `json:"amount"`
			Unit            string `json:"unit"`
			Period          string `json:"period"`
			Action          string `json:"action"`
			PeriodStartDate string `json:"periodStartDate"`
			PeriodEndDate   string `json:"periodEndDate"`
			ThrottleMbps    *int64 `json:"throttleMbps"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		hsIf, _ := wm.engine.discoverHotspotState(ctx)
		p, err := wm.ensureProfileForMAC(body.MAC, body.Address, hsIf, body.TCPreference, lang)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		msg := trMsg(lang, "Quota saved.", "Kota kaydedildi.", "配额已保存。")
		switch body.Op {
		case "remove":
			p.Quota = 0
			p.Period = "total"
			p.Action = "block"
			p.PeriodStartDate = ""
			p.PeriodEndDate = ""
			msg = trMsg(lang, "Quota removed.", "Kota kaldırıldı.", "配额已移除。")
		case "reset":
			stPath := filepath.Join(base, "clients", p.MAC+".state")
			if data, err := os.ReadFile(stPath); err == nil {
				st := parseQuotaState(string(data))
				st.PeriodBase = st.Downloaded + st.Uploaded
				st.Status = "active"
				_ = atomicWrite(stPath, st.line()+"\n", 0600)
			}
			msg = trMsg(lang, "Period usage reset.", "Dönem kullanımı sıfırlandı.", "周期用量已重置。")
		default:
			mult := int64(1073741824)
			if strings.ToUpper(body.Unit) == "MB" {
				mult = 1048576
			}
			bytes := body.Amount * mult
			if body.Amount <= 0 || bytes < 1048576 || bytes > 1073741824000 {
				writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Quota amount must be between 1 MB and 1000 GB.", "Kota miktarı 1 MB ile 1000 GB arasında olmalı.", "配额必须在 1 MB 到 1000 GB 之间。")})
				return
			}
			p.Quota = bytes
			if body.Period != "" {
				p.Period = body.Period
			}
			if body.Action != "" {
				p.Action = body.Action
			}
			p.PeriodStartDate = body.PeriodStartDate
			p.PeriodEndDate = body.PeriodEndDate
			if body.ThrottleMbps != nil && *body.ThrottleMbps >= 1 && *body.ThrottleMbps <= 1000 {
				rPath := filepath.Join(base, "clients", p.MAC+".rules.json")
				rules := loadClientRules(rPath)
				rules.ThrottleMbps = *body.ThrottleMbps
				_ = writeClientRules(rPath, rules)
			}
		}
		if err := wm.writeProfile(p); err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Device quota", "Cihaz kotası", "设备配额"), p.MAC+" · "+msg, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": msg})

	case method == http.MethodPost && path == "/api/client/ttl":
		var req struct {
			MAC          string `json:"mac"`
			IPv4Mode     string `json:"ipv4Mode"`
			IPv4TTL      int    `json:"ipv4Ttl"`
			IPv6Mode     string `json:"ipv6Mode"`
			IPv6HopLimit int    `json:"ipv6HopLimit"`
		}
		if !decodeJSONBody(w, r, 4096, &req) {
			return
		}
		body := TTLClient{
			MAC:      strings.ToLower(strings.TrimSpace(req.MAC)),
			IPv4Mode: req.IPv4Mode,
			IPv4TTL:  req.IPv4TTL,
			IPv6Mode: req.IPv6Mode,
			IPv6Hop:  req.IPv6HopLimit,
		}
		if !macPattern.MatchString(body.MAC) || !validTTLMode(body.IPv4Mode) || !validTTLMode(body.IPv6Mode) {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Invalid TTL rule.", "Geçersiz TTL kuralı.", "无效的 TTL 规则。")})
			return
		}
		if body.IPv4TTL < 1 || body.IPv4TTL > 255 {
			body.IPv4TTL = 65
		}
		if body.IPv6Hop < 1 || body.IPv6Hop > 255 {
			body.IPv6Hop = 65
		}
		m := wm.readTTLClientMap()
		if body.IPv4Mode == "inherit" && body.IPv6Mode == "inherit" {
			delete(m, body.MAC)
		} else {
			m[body.MAC] = body
		}
		if err := wm.writeTTLClientMap(m); err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.invalidateTTLCache()
		wm.engine.recordAudit("Web", trMsg(lang, "Device TTL", "Cihaz TTL", "设备 TTL"), body.MAC, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Device TTL rule saved.", "Cihaz TTL kuralı kaydedildi.", "设备 TTL 规则已保存。")})

	case method == http.MethodPost && path == "/api/ttl/global":
		var body struct {
			IPv4Enabled  bool `json:"ipv4Enabled"`
			IPv4TTL      int  `json:"ipv4Ttl"`
			IPv6Enabled  bool `json:"ipv6Enabled"`
			IPv6HopLimit int  `json:"ipv6HopLimit"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		if body.IPv4TTL < 1 || body.IPv4TTL > 255 {
			body.IPv4TTL = 65
		}
		if body.IPv6HopLimit < 1 || body.IPv6HopLimit > 255 {
			body.IPv6HopLimit = 65
		}
		hsIf, _ := wm.engine.discoverHotspotState(ctx)
		if hsIf == "" {
			hsIf = "ap0"
		}
		v4, v6 := "0", "0"
		if body.IPv4Enabled {
			v4 = "1"
		}
		if body.IPv6Enabled {
			v6 = "1"
		}
		line := fmt.Sprintf("%s|%d|%s|%d|%s\n", v4, body.IPv4TTL, v6, body.IPv6HopLimit, hsIf)
		if err := atomicWrite(filepath.Join(base, "ttl.conf"), line, 0600); err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.invalidateTTLCache()
		wm.engine.recordAudit("Web", trMsg(lang, "Global TTL", "Genel TTL", "全局 TTL"), fmt.Sprintf("v4=%s(%d) v6=%s(%d)", v4, body.IPv4TTL, v6, body.IPv6HopLimit), true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Global TTL settings saved.", "Genel TTL ayarları kaydedildi.", "全局 TTL 设置已保存。")})

	case method == http.MethodPost && path == "/api/global":
		var body struct {
			Op           string   `json:"op"`
			Enabled      bool     `json:"enabled"`
			QuotaBytes   *int64   `json:"quotaBytes"`
			QuotaGB      *float64 `json:"quotaGb"`
			Amount       *int64   `json:"amount"`
			Unit         string   `json:"unit"`
			Period       string   `json:"period"`
			Action       string   `json:"action"`
			StartDate    string   `json:"startDate"`
			EndDate      string   `json:"endDate"`
			DownMbps     int64    `json:"downMbps"`
			UpMbps       int64    `json:"upMbps"`
			ThrottleMbps int64    `json:"throttleMbps"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		if strings.EqualFold(strings.TrimSpace(body.Op), "reset") {
			if wm.engine.runSlot != nil {
				select {
				case wm.engine.runSlot <- struct{}{}:
				case <-ctx.Done():
					writeAPIJSON(w, http.StatusGatewayTimeout, map[string]any{"ok": false, "error": trMsg(lang, "Timed out waiting for policy engine.", "Politika motoru beklenirken zaman aşımı oluştu.", "等待策略引擎超时。")})
					return
				}
			}
			resetErr := resetGlobalQuotaPeriod(base, wm.engine.now(ctx))
			if resetErr == nil {
				wm.engine.removeGlobalBlock(ctx)
			}
			if wm.engine.runSlot != nil {
				<-wm.engine.runSlot
			}
			if resetErr != nil {
				writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": resetErr.Error()})
				return
			}
			wm.engine.recordAudit("Web", trMsg(lang, "Shared quota reset", "Ortak kota sıfırlama", "共享配额重置"), trMsg(lang, "Counter reset", "Sayaç sıfırlandı", "计数已重置"), true)
			wm.triggerApply()
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Shared quota counter reset.", "Ortak kota sayacı sıfırlandı.", "共享配额计数已重置。")})
			return
		}
		qBytes := int64(0)
		switch {
		case body.QuotaBytes != nil:
			qBytes = *body.QuotaBytes
		case body.QuotaGB != nil:
			qBytes = int64(*body.QuotaGB * 1073741824.0)
		case body.Amount != nil:
			mult := int64(1073741824)
			if strings.ToUpper(body.Unit) == "MB" {
				mult = 1048576
			}
			qBytes = *body.Amount * mult
		}
		if body.Period == "" {
			body.Period = "monthly"
		}
		if body.Action == "" {
			body.Action = "block"
		}
		if body.ThrottleMbps < 1 || body.ThrottleMbps > 1000 {
			body.ThrottleMbps = 1
		}
		gp := GlobalPolicy{
			Enabled:      body.Enabled,
			Quota:        qBytes,
			Period:       body.Period,
			Action:       body.Action,
			StartDate:    body.StartDate,
			EndDate:      body.EndDate,
			DownMbps:     body.DownMbps,
			UpMbps:       body.UpMbps,
			ThrottleMbps: body.ThrottleMbps,
		}
		if _, err := parseGlobalPolicy(gp.line()); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		if err := writeGlobalPolicy(base, gp); err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Shared policy", "Ortak politika", "共享策略"), gp.line(), true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Shared policy saved.", "Ortak politika kaydedildi.", "共享策略已保存。")})

	case method == http.MethodPost && path == "/api/client/dns":
		var body DNSClientRule
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		body.MAC = strings.ToLower(strings.TrimSpace(body.MAC))
		netCfg, _ := loadNetworkConfig(base)
		filtered := make([]DNSClientRule, 0, len(netCfg.DNS.Clients)+1)
		for _, c := range netCfg.DNS.Clients {
			if strings.ToLower(c.MAC) != body.MAC {
				filtered = append(filtered, c)
			}
		}
		if body.Mode != "inherit" {
			filtered = append(filtered, body)
		}
		netCfg.DNS.Clients = filtered
		if err := writeNetworkConfig(base, netCfg); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Device DNS", "Cihaz DNS", "设备 DNS"), body.MAC+" · "+body.Mode, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Device DNS saved.", "Cihaz DNS kaydedildi.", "设备 DNS 已保存。")})

	case method == http.MethodPost && path == "/api/client/qos":
		var body struct {
			MAC      string `json:"mac"`
			Priority string `json:"priority"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		mac := strings.ToLower(strings.TrimSpace(body.MAC))
		netCfg, _ := loadNetworkConfig(base)
		filtered := make([]QoSClientRule, 0, len(netCfg.QoS.Clients)+1)
		for _, c := range netCfg.QoS.Clients {
			if strings.ToLower(c.MAC) != mac {
				filtered = append(filtered, c)
			}
		}
		if body.Priority != "" && body.Priority != "normal" {
			filtered = append(filtered, QoSClientRule{MAC: mac, Priority: body.Priority})
		}
		netCfg.QoS.Clients = filtered
		if err := writeNetworkConfig(base, netCfg); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Device QoS", "Cihaz QoS", "设备 QoS"), mac+" · "+body.Priority, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Priority saved.", "Öncelik kaydedildi.", "优先级已保存。")})

	case method == http.MethodPost && path == "/api/client/vpn":
		var body struct {
			MAC    string `json:"mac"`
			Action string `json:"action"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		mac := strings.ToLower(strings.TrimSpace(body.MAC))
		netCfg, _ := loadNetworkConfig(base)
		filtered := make([]VPNClientRule, 0, len(netCfg.VPN.Clients)+1)
		for _, c := range netCfg.VPN.Clients {
			if strings.ToLower(c.MAC) != mac {
				filtered = append(filtered, c)
			}
		}
		if body.Action != "" && body.Action != "inherit" {
			filtered = append(filtered, VPNClientRule{MAC: mac, Action: body.Action})
		}
		netCfg.VPN.Clients = filtered
		if err := writeNetworkConfig(base, netCfg); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Device VPN", "Cihaz VPN", "设备 VPN"), mac+" · "+body.Action, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "VPN policy saved.", "VPN politikası kaydedildi.", "VPN 策略已保存。")})

	case method == http.MethodPost && path == "/api/client/group":
		var body struct {
			MAC     string `json:"mac"`
			GroupID string `json:"groupId"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		mac := strings.ToLower(strings.TrimSpace(body.MAC))
		netCfg, _ := loadNetworkConfig(base)
		for i := range netCfg.Groups {
			next := make([]string, 0, len(netCfg.Groups[i].Members))
			for _, m := range netCfg.Groups[i].Members {
				if strings.ToLower(m) != mac {
					next = append(next, m)
				}
			}
			if body.GroupID != "" && netCfg.Groups[i].ID == body.GroupID {
				next = append(next, mac)
			}
			netCfg.Groups[i].Members = next
		}
		if err := writeNetworkConfig(base, netCfg); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Device group", "Cihaz grubu", "设备分组"), mac+" -> "+body.GroupID, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Group updated.", "Grup güncellendi.", "分组已更新。")})

	case method == http.MethodPost && path == "/api/client/firewall":
		var raw map[string]json.RawMessage
		if !decodeJSONBody(w, r, 65536, &raw) {
			return
		}
		netCfg, _ := loadNetworkConfig(base)
		if fwRaw, hasFW := raw["firewall"]; hasFW {
			fw := netCfg.Firewall
			if err := json.Unmarshal(fwRaw, &fw); err != nil {
				writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
				return
			}
			fw.WebPanelPort = wm.ActivePort()
			netCfg.Firewall = fw
		} else {
			var m struct {
				MAC       string `json:"mac"`
				Allowlist bool   `json:"allowlist"`
			}
			data, _ := json.Marshal(raw)
			_ = json.Unmarshal(data, &m)
			mac := strings.ToLower(strings.TrimSpace(m.MAC))
			next := make([]string, 0, len(netCfg.Firewall.AllowlistClients)+1)
			for _, x := range netCfg.Firewall.AllowlistClients {
				if strings.ToLower(x) != mac {
					next = append(next, x)
				}
			}
			if m.Allowlist && macPattern.MatchString(mac) {
				next = append(next, mac)
			}
			netCfg.Firewall.AllowlistClients = next
		}
		if err := writeNetworkConfig(base, netCfg); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Firewall", "Güvenlik duvarı", "防火墙"), trMsg(lang, "Updated", "Güncellendi", "已更新"), true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Firewall updated.", "Güvenlik duvarı güncellendi.", "防火墙已更新。")})

	case method == http.MethodPost && path == "/api/network":
		wm.handleNetworkUpdate(w, r)

	case method == http.MethodPost && path == "/api/network/port-forwards":
		var body struct {
			Rules []PortForwardRule `json:"rules"`
		}
		if !decodeJSONBody(w, r, 65536, &body) {
			return
		}
		netCfg, _ := loadNetworkConfig(base)
		netCfg.PortForwards = body.Rules
		if err := writeNetworkConfig(base, netCfg); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Port forwarding", "Port yönlendirme", "端口转发"), trMsg(lang, fmt.Sprintf("%d rules", len(body.Rules)), fmt.Sprintf("%d kural", len(body.Rules)), fmt.Sprintf("%d 条规则", len(body.Rules))), true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Port forwarding saved.", "Port yönlendirme kaydedildi.", "端口转发已保存。")})

	case method == http.MethodPost && path == "/api/network/static-routes":
		var body struct {
			Rules []StaticRouteRule `json:"rules"`
		}
		if !decodeJSONBody(w, r, 65536, &body) {
			return
		}
		netCfg, _ := loadNetworkConfig(base)
		netCfg.StaticRoutes = body.Rules
		if err := writeNetworkConfig(base, netCfg); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Static routes", "Statik rotalar", "静态路由"), trMsg(lang, fmt.Sprintf("%d routes", len(body.Rules)), fmt.Sprintf("%d rota", len(body.Rules)), fmt.Sprintf("%d 条路由", len(body.Rules))), true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Static routes saved.", "Statik rotalar kaydedildi.", "静态路由已保存。")})

	case method == http.MethodPost && path == "/api/network/groups":
		var body struct {
			Groups []DeviceGroup `json:"groups"`
		}
		if !decodeJSONBody(w, r, 65536, &body) {
			return
		}
		netCfg, _ := loadNetworkConfig(base)
		netCfg.Groups = body.Groups
		if err := writeNetworkConfig(base, netCfg); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Device groups", "Cihaz grupları", "设备分组"), trMsg(lang, fmt.Sprintf("%d groups", len(body.Groups)), fmt.Sprintf("%d grup", len(body.Groups)), fmt.Sprintf("%d 个分组", len(body.Groups))), true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Groups saved.", "Gruplar kaydedildi.", "分组已保存。")})

	case method == http.MethodPost && path == "/api/network/dhcp":
		var raw map[string]json.RawMessage
		if !decodeJSONBody(w, r, 65536, &raw) {
			return
		}
		netCfg, _ := loadNetworkConfig(base)
		target := netCfg.DHCP
		src := raw["dhcp"]
		if len(src) == 0 {
			src, _ = json.Marshal(raw)
		}
		if err := json.Unmarshal(src, &target); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		netCfg.DHCP = target
		if err := writeNetworkConfig(base, netCfg); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "DHCP settings", "DHCP ayarları", "DHCP 设置"), trMsg(lang, fmt.Sprintf("%d res.", len(target.Reservations)), fmt.Sprintf("%d rez.", len(target.Reservations)), fmt.Sprintf("%d 条保留", len(target.Reservations))), true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "DHCP settings saved.", "DHCP ayarları kaydedildi.", "DHCP 设置已保存。")})

	case method == http.MethodPost && path == "/api/vpn/wg/keygen":
		priv, pub, err := generateWGKeypair()
		if err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "privateKey": priv, "publicKey": pub})

	case method == http.MethodPost && path == "/api/network/wireguard":
		var body struct {
			ConfText         string          `json:"confText"`
			AutoRouteHotspot bool            `json:"autoRouteHotspot"`
			KeepPrivateKey   *bool           `json:"keepPrivateKey"`
			WireGuard        json.RawMessage `json:"wireguard"`
		}
		if !decodeJSONBody(w, r, 65536, &body) {
			return
		}
		netCfg, _ := loadNetworkConfig(base)
		if strings.TrimSpace(body.ConfText) != "" {
			parsed, err := parseWGConfigText(body.ConfText)
			if err != nil {
				writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
				return
			}
			parsed.AutoRouteHotspot = body.AutoRouteHotspot
			netCfg.WireGuard = parsed
		} else {
			wg := netCfg.WireGuard
			if len(body.WireGuard) > 0 {
				if err := json.Unmarshal(body.WireGuard, &wg); err != nil {
					writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
					return
				}
			}
			keep := body.KeepPrivateKey == nil || *body.KeepPrivateKey
			if keep && strings.TrimSpace(wg.PrivateKey) == "" {
				wg.PrivateKey = netCfg.WireGuard.PrivateKey
			}
			netCfg.WireGuard = wg
		}
		if err := writeNetworkConfig(base, netCfg); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", "WireGuard VPN", netCfg.WireGuard.Role, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "WireGuard settings saved.", "WireGuard ayarları kaydedildi.", "WireGuard 设置已保存。")})

	case method == http.MethodPost && path == "/api/network/openvpn":
		var body struct {
			Content string          `json:"content"`
			OpenVPN json.RawMessage `json:"openvpn"`
			Delete  bool            `json:"delete"`
		}
		if !decodeJSONBody(w, r, maxOpenVPNBytes+8192, &body) {
			return
		}
		if body.Delete {
			if err := wm.engine.deleteOpenVPNProfile(r.Context()); err != nil {
				writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
				return
			}
			wm.engine.recordAudit("Web", trMsg(lang, "OpenVPN profile", "OpenVPN profili", "OpenVPN 配置"), trMsg(lang, "Deleted", "Silindi", "已删除"), true)
			wm.triggerApply()
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "OpenVPN profile deleted.", "OpenVPN profili silindi.", "OpenVPN 配置已删除。")})
			return
		}
		netCfg, _ := loadNetworkConfig(base)
		ov := netCfg.OpenVPN
		if len(body.OpenVPN) > 0 {
			if err := json.Unmarshal(body.OpenVPN, &ov); err != nil {
				writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
				return
			}
		}
		if strings.TrimSpace(body.Content) != "" {
			cleaned, remote, proto, port, err := sanitizeOpenVPNProfile(body.Content)
			if err != nil {
				writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
				return
			}
			if err := atomicWrite(filepath.Join(base, openvpnProfileFile), cleaned, 0600); err != nil {
				writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
				return
			}
			ov.Remote = remote
			ov.Proto = proto
			ov.Port = port
		} else if ov.Enabled && !hasStoredOpenVPNProfile(base) {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Import or paste an .ovpn profile first.", "Önce bir .ovpn profili kaydedin.", "请先导入或粘贴 .ovpn 配置文件。")})
			return
		}
		netCfg.OpenVPN = ov
		if err := writeNetworkConfig(base, netCfg); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "OpenVPN profile", "OpenVPN profili", "OpenVPN 配置"), ov.ProfileName, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "OpenVPN settings saved.", "OpenVPN ayarları kaydedildi.", "OpenVPN 设置已保存。")})

	case method == http.MethodPost && path == "/api/network/portal":
		var raw map[string]json.RawMessage
		if !decodeJSONBody(w, r, 65536, &raw) {
			return
		}
		netCfg, _ := loadNetworkConfig(base)
		pt := netCfg.Portal
		src := raw["portal"]
		if len(src) == 0 {
			src, _ = json.Marshal(raw)
		}
		if err := json.Unmarshal(src, &pt); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		netCfg.Portal = pt
		if err := writeNetworkConfig(base, netCfg); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", "Captive Portal", pt.Mode, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Portal settings saved.", "Portal ayarları kaydedildi.", "认证门户设置已保存。")})

	case method == http.MethodPost && path == "/api/portal/session/grant":
		var body struct {
			MAC             string `json:"mac"`
			IP              string `json:"ip"`
			DurationMinutes int    `json:"durationMinutes"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		sess, err := wm.engine.portalServer.GrantSession(body.MAC, body.IP, "ADMIN", body.DurationMinutes, time.Now().Unix())
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Grant portal session", "Portal oturum aç", "授予认证门户会话"), body.MAC, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "session": sess, "message": trMsg(lang, "Portal session granted.", "Portal oturumu açıldı.", "认证门户会话已开启。")})

	case method == http.MethodPost && path == "/api/portal/session/revoke":
		var body struct {
			MAC string `json:"mac"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		revoked := wm.engine.portalServer != nil && wm.engine.portalServer.RevokeSession(body.MAC)
		wm.engine.recordAudit("Web", trMsg(lang, "Revoke portal session", "Portal oturum kes", "撤销认证门户会话"), body.MAC, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "revoked": revoked, "message": trMsg(lang, "Portal session closed.", "Portal oturumu kapatıldı.", "认证门户会话已关闭。")})

	case method == http.MethodGet && path == "/api/conntrack":
		resp := wm.engine.listConntrack(ctx, r.URL.Query().Get("mac"), r.URL.Query().Get("ip"))
		code := http.StatusOK
		if !resp.OK {
			code = http.StatusInternalServerError
		}
		writeAPIJSON(w, code, resp)

	case method == http.MethodPost && path == "/api/conntrack/kill":
		var req killConntrackRequest
		if !decodeJSONBody(w, r, 4096, &req) {
			return
		}
		protoNum, err := parseProtoNumber(req.Protocol)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		srcIP := net.ParseIP(strings.TrimSpace(req.SrcIP))
		dstIP := net.ParseIP(strings.TrimSpace(req.DstIP))
		if srcIP == nil || srcIP.To4() == nil || dstIP == nil || dstIP.To4() == nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Invalid IPv4 address.", "Geçersiz IPv4 adresi.", "无效的 IPv4 地址。")})
			return
		}
		if err := killConntrackEntry(protoNum, srcIP, dstIP, uint16(req.SrcPort), uint16(req.DstPort)); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Connection killed", "Bağlantı kesme", "连接已终止"), fmt.Sprintf("%s %s:%d -> %s:%d", strings.ToUpper(req.Protocol), req.SrcIP, req.SrcPort, req.DstIP, req.DstPort), true)
		wm.BumpMutation()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Connection terminated.", "Bağlantı sonlandırıldı.", "连接已终止。")})

	case method == http.MethodGet && path == "/api/dns/queries":
		if wm.engine.dnsProxy == nil {
			writeAPIJSON(w, http.StatusOK, DNSQueriesResponse{OK: true, Entries: []DNSQueryEntry{}})
			return
		}
		writeAPIJSON(w, http.StatusOK, wm.engine.dnsProxy.SnapshotQueries())

	case method == http.MethodPost && path == "/api/dns/queries/clear":
		if wm.engine.dnsProxy != nil {
			wm.engine.dnsProxy.ClearQueries()
		}
		wm.engine.recordAudit("Web", trMsg(lang, "DNS query log", "DNS sorgu günlüğü", "DNS 查询日志"), trMsg(lang, "Cleared", "Temizlendi", "已清除"), true)
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "DNS query log cleared.", "DNS sorgu günlüğü temizlendi.", "DNS 查询日志已清除。")})

	case method == http.MethodGet && path == "/api/dns/blocklists":
		if wm.engine.dnsProxy == nil {
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "refreshing": false, "blocklists": []DNSBlocklistStatus{}})
			return
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{
			"ok":         true,
			"refreshing": wm.engine.dnsProxy.IsRefreshingBlocklists(),
			"blocklists": wm.engine.dnsProxy.BlocklistStatuses(),
		})

	case method == http.MethodPost && path == "/api/dns/blocklists/refresh":
		if wm.engine.dnsProxy == nil {
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "blocklists": []DNSBlocklistStatus{}, "message": trMsg(lang, "DNS filter unavailable.", "DNS filtresi kullanılamıyor.", "DNS 过滤器不可用。")})
			return
		}
		ctx, cancel := context.WithTimeout(r.Context(), 35*time.Second)
		defer cancel()
		wm.engine.reconcileBeforeBlocklistRefresh(ctx)
		cfg, err := loadNetworkConfig(wm.engine.base)
		if err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		statuses, errs := wm.engine.dnsProxy.RefreshBlocklists(ctx, cfg.DNS.Filter, true)
		wm.BumpMutation()
		if len(errs) > 0 {
			wm.engine.recordAudit("Web", trMsg(lang, "Blocklist sync", "Blok listesi eşitleme", "拦截列表同步"), strings.Join(errs, "; "), false)
			writeAPIJSON(w, http.StatusOK, map[string]any{
				"ok":         false,
				"blocklists": statuses,
				"error":      strings.Join(errs, "; "),
			})
			return
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Blocklist sync", "Blok listesi eşitleme", "拦截列表同步"), fmt.Sprintf("%d list(s)", len(statuses)), true)
		writeAPIJSON(w, http.StatusOK, map[string]any{
			"ok":         true,
			"blocklists": statuses,
			"message":    trMsg(lang, "Blocklists updated.", "Blok listeleri güncellendi.", "拦截列表已更新。"),
		})

	case method == http.MethodPost && path == "/api/dns/test":
		var body struct {
			Server string `json:"server"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		ok, msg := probeDNSServer(body.Server, lang)
		code := http.StatusOK
		if !ok {
			code = http.StatusBadRequest
		}
		writeAPIJSON(w, code, map[string]any{"ok": ok, "message": msg})

	case method == http.MethodGet && path == "/api/alerts":
		entries := []AlertEvent{}
		if wm.engine.alerts != nil {
			entries = wm.engine.alerts.SnapshotForLang(lang)
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "entries": entries})

	case method == http.MethodPost && path == "/api/alerts/clear":
		if wm.engine.alerts != nil {
			wm.engine.alerts.Clear()
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Alert history cleared.", "Bildirim geçmişi temizlendi.", "告警历史已清除。")})

	case method == http.MethodPost && path == "/api/alerts/test":
		var body struct {
			WebhookURL string `json:"webhookUrl"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 4096)).Decode(&body)
		if wm.engine.alerts == nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": "alerts unavailable"})
			return
		}
		if err := wm.engine.alerts.TestWebhook(ctx, body.WebhookURL, lang); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Test webhook alert sent.", "Test webhook bildirimi gönderildi.", "测试 webhook 告警已发送。")})

	case method == http.MethodPost && path == "/api/hotspot/scan":
		resp := wm.engine.scanSoftAPChannels(ctx)
		if !resp.OK {
			writeAPIJSON(w, http.StatusInternalServerError, resp)
			return
		}
		writeAPIJSON(w, http.StatusOK, resp)

	case method == http.MethodPost && path == "/api/hotspot/radio":
		wm.handleHotspotRadio(w, r)

	case method == http.MethodPost && path == "/api/hotspot/autostart":
		var req HotspotBootConfigRequest
		if !decodeJSONBody(w, r, 4096, &req) {
			return
		}
		snap, err := wm.engine.updateHotspotBootConfig(req, "Web", lang)
		if err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		msg := trMsg(lang, "Hotspot boot auto-start disabled.", "Hotspot açılışta otomatik başlatma kapatıldı.", "热点开机自启已停用。")
		if snap.AutoStartOnBoot {
			msg = trMsg(lang, fmt.Sprintf("Hotspot will auto-start on boot (delay %ds).", snap.DelaySeconds), fmt.Sprintf("Hotspot açılışta otomatik başlatılacak (gecikme %d sn).", snap.DelaySeconds), fmt.Sprintf("热点将在开机后自动启动（延迟 %d 秒）。", snap.DelaySeconds))
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{
			"ok":              true,
			"autoStartOnBoot": snap.AutoStartOnBoot,
			"delaySeconds":    snap.DelaySeconds,
			"helperAvailable": snap.HelperAvailable,
			"lastBoot":        snap.LastBoot,
			"message":         msg,
		})

	case method == http.MethodPost && path == "/api/hotspot/toggle":
		var body struct {
			Action string `json:"action"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		code, resp := wm.engine.executeHotspotToggle(ctx, body.Action, "Web", lang)
		writeAPIJSON(w, code, resp)

	case method == http.MethodPost && path == "/api/tools/ping":
		var body struct {
			Host  string `json:"host"`
			Count int    `json:"count"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		writeAPIJSON(w, http.StatusOK, runToolPing(ctx, body.Host, body.Count, lang))

	case method == http.MethodPost && path == "/api/tools/traceroute":
		var body struct {
			Host    string `json:"host"`
			MaxHops int    `json:"maxHops"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		writeAPIJSON(w, http.StatusOK, runToolTraceroute(ctx, body.Host, body.MaxHops, lang))

	case method == http.MethodPost && path == "/api/tools/dns":
		var body struct {
			Host string `json:"host"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		writeAPIJSON(w, http.StatusOK, runToolDNS(ctx, body.Host, lang))

	case method == http.MethodPost && path == "/api/tools/wol":
		var body struct {
			MAC string `json:"mac"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		hsIf, _ := wm.engine.discoverHotspotState(ctx)
		res := runToolWOL(body.MAC, hsIf, lang)
		ok, _ := res["ok"].(bool)
		wm.engine.recordAudit("Web", "Wake-on-LAN", body.MAC, ok)
		writeAPIJSON(w, http.StatusOK, res)

	case method == http.MethodPost && path == "/api/unknown-block":
		var body struct {
			Enabled bool `json:"enabled"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		pol, _, _ := loadUnknownPolicy(base)
		pol.BlockUnknown = body.Enabled
		if len(pol.KnownMacs) == 0 {
			for _, kd := range loadKnownDevices(base) {
				pol.KnownMacs = append(pol.KnownMacs, kd.MAC)
			}
		}
		if data, err := json.Marshal(pol); err == nil {
			_ = atomicWrite(unknownPolicyPath(base), string(data)+"\n", 0600)
		}
		msg := trMsg(lang, "Auto-block for unknown devices disabled.", "Bilinmeyen cihazları otomatik engelleme kapatıldı.", "未知设备自动封禁已停用。")
		if body.Enabled {
			msg = trMsg(lang, "Auto-block for unknown devices enabled.", "Bilinmeyen cihazları otomatik engelleme açıldı.", "未知设备自动封禁已启用。")
		}
		wm.engine.recordAudit("Web", trMsg(lang, "Unknown device policy", "Bilinmeyen cihaz politikası", "未知设备策略"), msg, true)
		wm.triggerApply()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "enabled": body.Enabled, "message": msg})

	case method == http.MethodGet && path == "/api/usage.csv":
		wm.handleUsageCSV(w, r)

	case method == http.MethodGet && path == "/api/backup":
		wm.handleBackupExport(w, r)

	case method == http.MethodPost && path == "/api/backup/restore":
		wm.handleBackupRestore(w, r)

	case method == http.MethodPost && path == "/api/core/restart":
		wm.engine.recordAudit("Web", trMsg(lang, "Core service restart", "Core servis yeniden başlatma", "Core 服务重启"), trMsg(lang, "Restart requested.", "Yeniden başlatma istendi.", "已请求重启。"), true)
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Restarting pocketd…", "pocketd yeniden başlatılıyor…", "正在重启 pocketd…")})
		go func() {
			time.Sleep(250 * time.Millisecond)
			os.Exit(0)
		}()

	case method == http.MethodPost && path == "/api/policies/clear-all":
		wm.handleClearAllPolicies(w, r, ctx)

	case method == http.MethodPost && path == "/api/audit/clear":
		clearAuditLog(base)
		wm.BumpMutation()
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Local action log cleared.", "Yerel işlem günlüğü temizlendi.", "本地操作日志已清除。")})

	default:
		writeAPIJSON(w, http.StatusNotFound, map[string]any{"ok": false, "error": trMsg(lang, "Unknown API path.", "Bilinmeyen API yolu.", "未知 API 路径。")})
	}
}

func (wm *WebPanelManager) invalidateTTLCache() {
	wm.rateMu.Lock()
	wm.lastTTLStatus = nil
	wm.lastTTLStatusAt = time.Time{}
	wm.rateMu.Unlock()
}

func (wm *WebPanelManager) handleNetworkUpdate(w http.ResponseWriter, r *http.Request) {
	lang := reqLang(r)
	var raw map[string]json.RawMessage
	if !decodeJSONBody(w, r, 131072, &raw) {
		return
	}
	base := wm.engine.base
	cfg, _ := loadNetworkConfig(base)
	if v, ok := raw["dns"]; ok {
		prevClients := cfg.DNS.Clients
		prevFilter := cfg.DNS.Filter
		var probe map[string]json.RawMessage
		_ = json.Unmarshal(v, &probe)
		if _, has := probe["clients"]; has {
			cfg.DNS.Clients = nil
		}
		if fRaw, hasFilter := probe["filter"]; hasFilter {
			var fProbe map[string]json.RawMessage
			_ = json.Unmarshal(fRaw, &fProbe)
			if _, has := fProbe["categories"]; has {
				cfg.DNS.Filter.Categories = nil
			}
			if _, has := fProbe["customBlock"]; has {
				cfg.DNS.Filter.CustomBlock = nil
			}
			if _, has := fProbe["customAllow"]; has {
				cfg.DNS.Filter.CustomAllow = nil
			}
			if _, has := fProbe["localRecords"]; has {
				cfg.DNS.Filter.LocalRecords = nil
			}
			if _, has := fProbe["blocklists"]; has {
				cfg.DNS.Filter.Blocklists = nil
			}
			if _, has := fProbe["clientPolicies"]; has {
				cfg.DNS.Filter.ClientPolicies = nil
			}
		}
		if err := json.Unmarshal(v, &cfg.DNS); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		if _, has := probe["clients"]; !has {
			cfg.DNS.Clients = prevClients
		}
		if _, hasFilter := probe["filter"]; !hasFilter {
			cfg.DNS.Filter = prevFilter
		}
	}
	if v, ok := raw["firewall"]; ok {
		prevAllowlist := cfg.Firewall.AllowlistClients
		prevRules := cfg.Firewall.Rules
		var probe map[string]json.RawMessage
		if err := json.Unmarshal(v, &probe); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		parsedPorts := cfg.Firewall.BlockedPorts
		if bpRaw, hasBP := probe["blockedPorts"]; hasBP {
			var portSlice []int
			var portStr string
			if err := json.Unmarshal(bpRaw, &portSlice); err == nil {
				parsedPorts = portSlice
			} else if err := json.Unmarshal(bpRaw, &portStr); err == nil {
				ports := []int{}
				seen := map[int]bool{}
				for _, tok := range strings.FieldsFunc(portStr, func(r rune) bool { return r == ',' || r == ' ' || r == ';' || r == '\t' || r == '\n' }) {
					p, convErr := strconv.Atoi(strings.TrimSpace(tok))
					if convErr != nil || p < 1 || p > 65535 {
						writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Invalid port number: "+tok, "Geçersiz port numarası: "+tok, "无效的端口号："+tok)})
						return
					}
					if !seen[p] {
						seen[p] = true
						ports = append(ports, p)
					}
				}
				sort.Ints(ports)
				parsedPorts = ports
			} else {
				writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Invalid blocked ports list.", "Engellenen port listesi geçersiz.", "无效的已封禁端口列表。")})
				return
			}
			delete(probe, "blockedPorts")
		}
		cleanedFW, _ := json.Marshal(probe)
		if err := json.Unmarshal(cleanedFW, &cfg.Firewall); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		cfg.Firewall.BlockedPorts = parsedPorts
		if _, has := probe["allowlistClients"]; !has {
			cfg.Firewall.AllowlistClients = prevAllowlist
		}
		if _, has := probe["rules"]; !has {
			cfg.Firewall.Rules = prevRules
		}
		cfg.Firewall.WebPanelPort = wm.ActivePort()
	}
	if v, ok := raw["qos"]; ok {
		prevClients := cfg.QoS.Clients
		if err := json.Unmarshal(v, &cfg.QoS); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		var probe map[string]json.RawMessage
		_ = json.Unmarshal(v, &probe)
		if _, has := probe["clients"]; !has {
			cfg.QoS.Clients = prevClients
		}
	}
	if v, ok := raw["vpn"]; ok {
		prevClients := cfg.VPN.Clients
		if err := json.Unmarshal(v, &cfg.VPN); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		var probe map[string]json.RawMessage
		_ = json.Unmarshal(v, &probe)
		if _, has := probe["clients"]; !has {
			cfg.VPN.Clients = prevClients
		}
	}
	if v, ok := raw["wan"]; ok {
		if err := json.Unmarshal(v, &cfg.WAN); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
	}
	if v, ok := raw["alerts"]; ok {
		if err := json.Unmarshal(v, &cfg.Alerts); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
	}
	if err := writeNetworkConfig(base, cfg); err != nil {
		writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
		return
	}
	wm.engine.recordAudit("Web", trMsg(lang, "Network policy", "Ağ politikası", "网络策略"), trMsg(lang, "Saved", "Kaydedildi", "已保存"), true)
	wm.triggerApply()
	writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Network settings saved.", "Ağ ayarları kaydedildi.", "网络设置已保存。")})
}

func freqBandOf(freqMhz int) int {
	switch {
	case freqMhz >= 2412 && freqMhz <= 2484:
		return 2
	case freqMhz >= 5170 && freqMhz <= 5885:
		return 5
	case freqMhz >= 5925 && freqMhz <= 7115:
		return 6
	default:
		return 0
	}
}

func (e *Engine) applyHotspotRadio(ctx context.Context, raw map[string]json.RawMessage, source, lang string) (int, map[string]any) {
	e.hotspotRadioMu.Lock()
	defer e.hotspotRadioMu.Unlock()
	msgs := []string{}
	allOK := true
	persistFailed := false
	changed := false
	ovr := loadHotspotRadioOverride(e.base)
	_, hasBand := raw["band"]
	_, hasFreq := raw["freqMhz"]
	if hasBand {
		v := raw["band"]
		var band *int
		_ = json.Unmarshal(v, &band)
		var args []string
		nextBand := 0
		if band == nil || *band == 0 {
			args = []string{"wifi", "force-softap-band", "disabled"}
		} else if *band == 2 || *band == 5 || *band == 6 {
			args = []string{"wifi", "force-softap-band", "enabled", strconv.Itoa(*band)}
			nextBand = *band
		} else {
			return http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Invalid band (2, 5, or 6).", "Geçersiz bant (2, 5 veya 6).", "无效的频段（2、5 或 6）。")}
		}
		if out, err := e.run(ctx, "/system/bin/cmd", args...); err != nil {
			allOK = false
			msgs = append(msgs, strings.TrimSpace(out))
		} else {
			ovr.ForcedBand = nextBand
			changed = true
			if nextBand > 0 && !hasFreq && ovr.ForcedFreqMhz > 0 && freqBandOf(ovr.ForcedFreqMhz) != nextBand {
				if chOut, chErr := e.run(ctx, "/system/bin/cmd", "wifi", "force-softap-channel", "disabled"); chErr != nil {
					allOK = false
					msgs = append(msgs, strings.TrimSpace(chOut))
				} else {
					ovr.ForcedFreqMhz = 0
					ovr.ForcedChannel = 0
					ovr.ForcedBandwidthMhz = 0
				}
			}
			msgs = append(msgs, trMsg(lang, "Band setting applied. Takes effect when hotspot restarts.", "Bant ayarı uygulandı. Hotspot yeniden açıldığında devreye girer.", "频段设置已应用，热点重启后生效。"))
		}
	}
	if hasFreq {
		v := raw["freqMhz"]
		var freq *int
		_ = json.Unmarshal(v, &freq)
		bw := 0
		if bwRaw, ok := raw["bandwidthMhz"]; ok {
			_ = json.Unmarshal(bwRaw, &bw)
		}
		validBw := 0
		if bw == 20 || bw == 40 || bw == 80 || bw == 160 || bw == 320 {
			validBw = bw
		}
		var args []string
		nextFreq := 0
		if freq == nil || *freq == 0 {
			args = []string{"wifi", "force-softap-channel", "disabled"}
			validBw = 0
		} else if *freq >= 2412 && *freq <= 7115 {
			args = []string{"wifi", "force-softap-channel", "enabled", strconv.Itoa(*freq)}
			nextFreq = *freq
			if validBw > 0 {
				args = append(args, "-w", strconv.Itoa(validBw))
			}
		} else {
			return http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Invalid frequency.", "Geçersiz frekans.", "无效的频率。")}
		}
		if out, err := e.run(ctx, "/system/bin/cmd", args...); err != nil {
			allOK = false
			msgs = append(msgs, strings.TrimSpace(out))
		} else {
			ovr.ForcedFreqMhz = nextFreq
			if nextFreq > 0 {
				ch, _ := freqToChannel(nextFreq)
				ovr.ForcedChannel = ch
				ovr.ForcedBandwidthMhz = validBw
				if !hasBand && ovr.ForcedBand > 0 && freqBandOf(nextFreq) != ovr.ForcedBand {
					if bOut, bErr := e.run(ctx, "/system/bin/cmd", "wifi", "force-softap-band", "disabled"); bErr != nil {
						allOK = false
						msgs = append(msgs, strings.TrimSpace(bOut))
					} else {
						ovr.ForcedBand = 0
					}
				}
			} else {
				ovr.ForcedChannel = 0
				ovr.ForcedBandwidthMhz = 0
			}
			changed = true
			msgs = append(msgs, trMsg(lang, "Channel setting applied. Takes effect when hotspot restarts.", "Kanal ayarı uygulandı. Hotspot yeniden açıldığında devreye girer.", "信道设置已应用，热点重启后生效。"))
		}
	}
	if changed {
		if err := saveHotspotRadioOverride(e.base, ovr); err != nil {
			allOK = false
			persistFailed = true
			msgs = append(msgs, "failed to persist hotspot_radio.json: "+err.Error())
		}
	}
	summary := strings.TrimSpace(strings.Join(msgs, " "))
	if summary == "" {
		summary = trMsg(lang, "No changes specified.", "Değişiklik belirtilmedi.", "未指定任何更改。")
	}
	if e.webPanel != nil {
		e.webPanel.rateMu.Lock()
		e.webPanel.lastHSInfoAt = time.Time{}
		e.webPanel.rateMu.Unlock()
		e.webPanel.BumpMutation()
	}
	e.recordAudit(source, trMsg(lang, "Hotspot radio", "Hotspot radyo", "热点射频"), summary, allOK)
	code := http.StatusOK
	if persistFailed {
		code = http.StatusInternalServerError
	} else if !allOK {
		code = http.StatusBadRequest
	}
	return code, map[string]any{"ok": allOK, "message": summary, "override": ovr}
}

func (wm *WebPanelManager) handleHotspotRadio(w http.ResponseWriter, r *http.Request) {
	var raw map[string]json.RawMessage
	if !decodeJSONBody(w, r, 4096, &raw) {
		return
	}
	code, resp := wm.engine.applyHotspotRadio(r.Context(), raw, "Web", reqLang(r))
	writeAPIJSON(w, code, resp)
}

func (wm *WebPanelManager) handleUsageCSV(w http.ResponseWriter, r *http.Request) {
	lang := reqLang(r)
	uh := loadUsageHistory(wm.engine.base)
	_, states, _, _ := wm.readProfilesAndStates()
	names := loadDeviceNames(wm.engine.base)

	var sb strings.Builder
	cw := csv.NewWriter(&sb)
	if lang == "tr" {
		_ = cw.Write([]string{"kapsam", "anahtar", "indirme_bayt", "yukleme_bayt", "toplam_bayt"})
		for _, b := range uh.Hourly {
			_ = cw.Write([]string{"saatlik", b.Key, strconv.FormatInt(b.Download, 10), strconv.FormatInt(b.Upload, 10), strconv.FormatInt(b.Download+b.Upload, 10)})
		}
		for _, b := range uh.Daily {
			_ = cw.Write([]string{"gunluk", b.Key, strconv.FormatInt(b.Download, 10), strconv.FormatInt(b.Upload, 10), strconv.FormatInt(b.Download+b.Upload, 10)})
		}
	} else if lang == "zh" {
		_ = cw.Write([]string{"范围", "键", "下载字节", "上传字节", "总字节"})
		for _, b := range uh.Hourly {
			_ = cw.Write([]string{"每小时", b.Key, strconv.FormatInt(b.Download, 10), strconv.FormatInt(b.Upload, 10), strconv.FormatInt(b.Download+b.Upload, 10)})
		}
		for _, b := range uh.Daily {
			_ = cw.Write([]string{"每日", b.Key, strconv.FormatInt(b.Download, 10), strconv.FormatInt(b.Upload, 10), strconv.FormatInt(b.Download+b.Upload, 10)})
		}
	} else {
		_ = cw.Write([]string{"scope", "key", "download_bytes", "upload_bytes", "total_bytes"})
		for _, b := range uh.Hourly {
			_ = cw.Write([]string{"hourly", b.Key, strconv.FormatInt(b.Download, 10), strconv.FormatInt(b.Upload, 10), strconv.FormatInt(b.Download+b.Upload, 10)})
		}
		for _, b := range uh.Daily {
			_ = cw.Write([]string{"daily", b.Key, strconv.FormatInt(b.Download, 10), strconv.FormatInt(b.Upload, 10), strconv.FormatInt(b.Download+b.Upload, 10)})
		}
	}
	if len(states) > 0 {
		_ = cw.Write([]string{})
		if lang == "tr" {
			_ = cw.Write([]string{"mac", "ad", "indirme_bayt", "yukleme_bayt", "toplam_bayt"})
		} else if lang == "zh" {
			_ = cw.Write([]string{"mac", "名称", "下载字节", "上传字节", "总字节"})
		} else {
			_ = cw.Write([]string{"mac", "name", "download_bytes", "upload_bytes", "total_bytes"})
		}
		keys := make([]string, 0, len(states))
		for k := range states {
			keys = append(keys, k)
		}
		sort.Strings(keys)
		for _, mac := range keys {
			st := states[mac]
			name := names[mac]
			if len(name) > 0 && strings.ContainsRune("=+-@", rune(name[0])) {
				name = "'" + name
			}
			_ = cw.Write([]string{mac, name, strconv.FormatInt(st.Downloaded, 10), strconv.FormatInt(st.Uploaded, 10), strconv.FormatInt(st.Downloaded+st.Uploaded, 10)})
		}
	}
	cw.Flush()
	fname := trMsg(lang, "pocket-router-usage-", "pocket-router-kullanim-", "pocket-router-usage-") + time.Now().Format("20060102-1504") + ".csv"
	w.Header().Set("Content-Type", "text/csv; charset=utf-8")
	w.Header().Set("Content-Disposition", `attachment; filename="`+fname+`"`)
	w.WriteHeader(http.StatusOK)
	_, _ = io.WriteString(w, sb.String())
}

func (wm *WebPanelManager) handleBackupExport(w http.ResponseWriter, r *http.Request) {
	includeCounters := r.URL.Query().Get("counters") != "0"
	base := wm.engine.base
	doc := map[string]any{
		"version":          backupVersion,
		"includeCounters":  includeCounters,
		"exportedAtMillis": time.Now().UnixMilli(),
	}
	clients := []map[string]any{}
	files, _ := filepath.Glob(filepath.Join(base, "clients", "*.conf"))
	for _, f := range files {
		mac := strings.ToLower(strings.TrimSuffix(filepath.Base(f), ".conf"))
		raw, err := os.ReadFile(f)
		if err != nil {
			continue
		}
		cfgLine := strings.TrimSpace(string(raw))
		if !macPattern.MatchString(mac) || cfgLine == "" {
			continue
		}
		entry := map[string]any{"mac": mac, "config": cfgLine}
		if includeCounters {
			if stData, err := os.ReadFile(strings.TrimSuffix(f, ".conf") + ".state"); err == nil {
				entry["state"] = strings.TrimSpace(string(stData))
			}
		}
		rules := loadClientRules(strings.TrimSuffix(f, ".conf") + ".rules.json")
		if rules.BlockUntilEpoch > 0 || rules.Schedule.Enabled || rules.ThrottleMbps > 1 {
			entry["rules"] = rules
		}
		clients = append(clients, entry)
	}
	doc["clients"] = clients
	doc["deviceNames"] = loadDeviceNames(base)
	unk, _, _ := loadUnknownPolicy(base)
	doc["unknownClientBlock"] = unk.BlockUnknown
	if gp, err := os.ReadFile(globalPolicyPath(base)); err == nil {
		if s := strings.TrimSpace(string(gp)); s != "" {
			doc["globalPolicy"] = s
		}
	}
	if includeCounters {
		if gs, err := os.ReadFile(globalStatePath(base)); err == nil {
			if s := strings.TrimSpace(string(gs)); s != "" {
				doc["globalState"] = s
			}
		}
	}
	if tc, err := os.ReadFile(filepath.Join(base, "ttl.conf")); err == nil {
		if s := strings.TrimSpace(string(tc)); s != "" {
			doc["ttlConfig"] = s
		}
	}
	if tcc, err := os.ReadFile(filepath.Join(base, "ttl_clients.conf")); err == nil {
		rows := []string{}
		for _, l := range strings.Split(string(tcc), "\n") {
			if s := strings.TrimSpace(l); s != "" {
				rows = append(rows, s)
			}
		}
		if len(rows) > 0 {
			doc["ttlClients"] = rows
		}
	}
	if nc, err := loadNetworkConfig(base); err == nil {
		doc["networkPolicy"] = nc
	}
	doc["hotspotAutoStart"] = loadHotspotBootConfig(base)
	data, err := json.MarshalIndent(doc, "", "  ")
	if err != nil {
		writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
		return
	}
	fname := trMsg(reqLang(r), "pocket-router-backup-", "pocket-router-yedek-", "pocket-router-backup-") + time.Now().Format("20060102-1504") + ".json"
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.Header().Set("Content-Disposition", `attachment; filename="`+fname+`"`)
	w.WriteHeader(http.StatusOK)
	_, _ = w.Write(data)
}

func (wm *WebPanelManager) handleBackupRestore(w http.ResponseWriter, r *http.Request) {
	lang := reqLang(r)
	var doc struct {
		Version int `json:"version"`
		Clients []struct {
			MAC    string       `json:"mac"`
			Config string       `json:"config"`
			State  string       `json:"state"`
			Rules  *ClientRules `json:"rules"`
		} `json:"clients"`
		DeviceNames        map[string]string `json:"deviceNames"`
		UnknownClientBlock *bool             `json:"unknownClientBlock"`
		GlobalPolicy       string            `json:"globalPolicy"`
		GlobalState        string            `json:"globalState"`
		TTLConfig          string            `json:"ttlConfig"`
		TTLClients         []string           `json:"ttlClients"`
		NetworkPolicy      *NetworkConfig     `json:"networkPolicy"`
		HotspotAutoStart   *HotspotBootConfig `json:"hotspotAutoStart"`
	}
	if !decodeJSONBody(w, r, 524288, &doc) {
		return
	}
	if doc.Version != backupVersion {
		writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Unsupported backup version.", "Desteklenmeyen yedek sürümü.", "不支持的备份版本。")})
		return
	}
	for _, c := range doc.Clients {
		mac := strings.ToLower(strings.TrimSpace(c.MAC))
		if !macPattern.MatchString(mac) || !validSafeLine.MatchString(c.Config) {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Invalid client profile: "+c.MAC, "Geçersiz istemci profili: "+c.MAC, "无效的客户端配置："+c.MAC)})
			return
		}
		if _, err := parseProfile(c.Config); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
	}
	base := wm.engine.base
	_ = os.MkdirAll(filepath.Join(base, "clients"), 0700)
	for _, c := range doc.Clients {
		mac := strings.ToLower(strings.TrimSpace(c.MAC))
		_ = atomicWrite(filepath.Join(base, "clients", mac+".conf"), strings.TrimSpace(c.Config)+"\n", 0600)
		if s := strings.TrimSpace(c.State); s != "" && validSafeLine.MatchString(s) {
			_ = atomicWrite(filepath.Join(base, "clients", mac+".state"), s+"\n", 0600)
		}
		if c.Rules != nil {
			_ = writeClientRules(filepath.Join(base, "clients", mac+".rules.json"), *c.Rules)
		}
	}
	if doc.DeviceNames != nil {
		_ = replaceDeviceNames(base, doc.DeviceNames)
	}
	if doc.UnknownClientBlock != nil {
		pol, _, _ := loadUnknownPolicy(base)
		pol.BlockUnknown = *doc.UnknownClientBlock
		if data, err := json.Marshal(pol); err == nil {
			_ = atomicWrite(unknownPolicyPath(base), string(data)+"\n", 0600)
		}
	}
	if s := strings.TrimSpace(doc.GlobalPolicy); s != "" && validSafeLine.MatchString(s) {
		_ = atomicWrite(globalPolicyPath(base), s+"\n", 0600)
	}
	if s := strings.TrimSpace(doc.GlobalState); s != "" && validSafeLine.MatchString(s) {
		_ = atomicWrite(globalStatePath(base), s+"\n", 0600)
	}
	if s := strings.TrimSpace(doc.TTLConfig); s != "" && validSafeLine.MatchString(s) {
		_ = atomicWrite(filepath.Join(base, "ttl.conf"), s+"\n", 0600)
	}
	if len(doc.TTLClients) > 0 {
		_ = atomicWrite(filepath.Join(base, "ttl_clients.conf"), strings.Join(doc.TTLClients, "\n")+"\n", 0600)
	}
	if doc.NetworkPolicy != nil {
		np := *doc.NetworkPolicy
		np.Firewall.WebPanelPort = wm.ActivePort()
		if err := writeNetworkConfig(base, np); err != nil {
			writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
	}
	if doc.HotspotAutoStart != nil {
		if _, err := wm.engine.saveHotspotBootConfig(*doc.HotspotAutoStart, "Web", lang); err != nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
	}
	wm.invalidateTTLCache()
	wm.engine.recordAudit("Web", trMsg(lang, "Restore backup", "Yedek geri yükle", "恢复备份"), trMsg(lang, fmt.Sprintf("%d devices", len(doc.Clients)), fmt.Sprintf("%d cihaz", len(doc.Clients)), fmt.Sprintf("%d 台设备", len(doc.Clients))), true)
	wm.triggerApply()
	writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "Backup restored.", "Yedek geri yüklendi.", "备份已恢复。")})
}

func (wm *WebPanelManager) handleClearAllPolicies(w http.ResponseWriter, r *http.Request, _ context.Context) {
	lang := reqLang(r)
	base := wm.engine.base
	files, _ := filepath.Glob(filepath.Join(base, "clients", "*.conf"))
	for _, f := range files {
		raw, err := os.ReadFile(f)
		if err != nil {
			continue
		}
		p, err := parseProfile(string(raw))
		if err != nil {
			continue
		}
		p.DownMbps, p.UpMbps, p.Quota, p.Blocked = 0, 0, 0, false
		p.Period, p.Action, p.PeriodStartDate, p.PeriodEndDate = "total", "block", "", ""
		_ = atomicWrite(f, p.line()+"\n", 0600)
		_ = os.Remove(strings.TrimSuffix(f, ".conf") + ".rules.json")
	}
	_ = writeGlobalPolicy(base, defaultGlobalPolicy())
	defNet := defaultNetworkConfig()
	defNet.Firewall.WebPanelPort = wm.ActivePort()
	_ = writeNetworkConfig(base, defNet)
	_ = os.Remove(filepath.Join(base, "ttl.conf"))
	_ = os.Remove(filepath.Join(base, "ttl_clients.conf"))
	wm.invalidateTTLCache()
	wm.engine.recordAudit("Web", trMsg(lang, "All rules cleared", "Tüm kurallar kaldırıldı", "所有规则已清除"), trMsg(lang, "Emergency recovery executed.", "Acil kurtarma çalıştırıldı.", "已执行紧急恢复。"), true)
	wm.triggerApply()
	writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": trMsg(lang, "All speed, quota, block, and network rules cleared.", "Tüm hız/kota/engel ve ağ kuralları temizlendi.", "所有限速、配额、封禁和网络规则已清除。")})
}

func probeDNSServer(server string, lang ...string) (bool, string) {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	srv, ok := validDNSIPv4(server)
	if !ok {
		return false, trMsg(l, "Invalid IPv4 DNS address.", "Geçersiz IPv4 DNS adresi.", "无效的 IPv4 DNS 地址。")
	}
	start := time.Now()
	var idBytes [2]byte
	_, _ = rand.Read(idBytes[:])
	// Minimal DNS A query for "example.com"
	pkt := make([]byte, 0, 64)
	pkt = append(pkt, idBytes[0], idBytes[1], 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
	pkt = append(pkt, 7, 'e', 'x', 'a', 'm', 'p', 'l', 'e', 3, 'c', 'o', 'm', 0)
	pkt = append(pkt, 0x00, 0x01, 0x00, 0x01)
	conn, err := net.DialTimeout("udp", srv+":53", 2*time.Second)
	if err != nil {
		return false, trMsg(l, fmt.Sprintf("%s unreachable: %v", srv, err), fmt.Sprintf("%s ulaşılamadı: %v", srv, err), fmt.Sprintf("%s 不可达：%v", srv, err))
	}
	defer conn.Close()
	_ = conn.SetDeadline(time.Now().Add(2 * time.Second))
	if _, err := conn.Write(pkt); err != nil {
		return false, trMsg(l, fmt.Sprintf("Failed to send query to %s: %v", srv, err), fmt.Sprintf("%s sorgu gönderilemedi: %v", srv, err), fmt.Sprintf("向 %s 发送查询失败：%v", srv, err))
	}
	resp := make([]byte, 512)
	n, err := conn.Read(resp)
	if err != nil || n < 12 {
		return false, trMsg(l, fmt.Sprintf("%s did not respond.", srv), fmt.Sprintf("%s yanıt vermedi.", srv), fmt.Sprintf("%s 未响应。", srv))
	}
	ms := time.Since(start).Milliseconds()
	return true, trMsg(l, fmt.Sprintf("%s responded (%d ms).", srv, ms), fmt.Sprintf("%s yanıt verdi (%d ms).", srv, ms), fmt.Sprintf("%s 已响应（%d ms）。", srv, ms))
}

func runToolPing(ctx context.Context, host string, count int, lang ...string) map[string]any {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	start := time.Now()
	target := strings.TrimSpace(host)
	if target == "" || strings.HasPrefix(target, "-") || !validHostPattern.MatchString(target) {
		return map[string]any{"ok": false, "title": "Ping", "message": trMsg(l, "Invalid hostname or IP.", "Geçersiz alan adı veya IP.", "无效的主机名或 IP。"), "output": "", "durationMs": 0}
	}
	if count < 1 || count > 5 {
		count = 4
	}
	tctx, cancel := context.WithTimeout(ctx, 12*time.Second)
	defer cancel()
	out, err := exec.CommandContext(tctx, "ping", "-c", strconv.Itoa(count), "-W", "2", target).CombinedOutput()
	ms := time.Since(start).Milliseconds()
	text := strings.TrimSpace(string(out))
	summary := trMsg(l, fmt.Sprintf("%s is reachable (%d ms).", target, ms), fmt.Sprintf("%s erişilebilir (%d ms).", target, ms), fmt.Sprintf("%s 可达（%d ms）。", target, ms))
	if err != nil {
		summary = trMsg(l, fmt.Sprintf("%s did not respond.", target), fmt.Sprintf("%s yanıt vermedi.", target), fmt.Sprintf("%s 未响应。", target))
	}
	if l != "zh" {
		for _, line := range strings.Split(text, "\n") {
			if strings.Contains(line, "packet loss") || strings.Contains(line, "rtt ") || strings.Contains(line, "min/avg") {
				summary = strings.TrimSpace(line)
			}
		}
	}
	return map[string]any{"ok": err == nil, "title": "Ping (" + target + ")", "message": summary, "output": text, "durationMs": ms}
}

func runToolTraceroute(ctx context.Context, host string, maxHops int, lang ...string) map[string]any {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	start := time.Now()
	target := strings.TrimSpace(host)
	if target == "" || strings.HasPrefix(target, "-") || !validHostPattern.MatchString(target) {
		return map[string]any{"ok": false, "title": "Traceroute", "message": trMsg(l, "Invalid hostname or IP.", "Geçersiz alan adı veya IP.", "无效的主机名或 IP。"), "output": "", "durationMs": 0}
	}
	if maxHops < 1 || maxHops > 20 {
		maxHops = 12
	}
	if path, err := exec.LookPath("traceroute"); err == nil {
		tctx, cancel := context.WithTimeout(ctx, 25*time.Second)
		defer cancel()
		out, runErr := exec.CommandContext(tctx, path, "-n", "-m", strconv.Itoa(maxHops), "-w", "2", target).CombinedOutput()
		ms := time.Since(start).Milliseconds()
		return map[string]any{"ok": runErr == nil, "title": "Traceroute (" + target + ")", "message": trMsg(l, fmt.Sprintf("Completed (%d ms).", ms), fmt.Sprintf("Tamamlandı (%d ms).", ms), fmt.Sprintf("已完成（%d ms）。", ms)), "output": strings.TrimSpace(string(out)), "durationMs": ms}
	}
	reHop := regexp.MustCompile(`From\s+([0-9a-fA-F.:]+)`)
	lines := []string{}
	reached := false
	timeouts := 0
	for ttl := 1; ttl <= maxHops; ttl++ {
		tctx, cancel := context.WithTimeout(ctx, 3*time.Second)
		out, runErr := exec.CommandContext(tctx, "ping", "-c", "1", "-W", "1", "-t", strconv.Itoa(ttl), target).CombinedOutput()
		cancel()
		s := string(out)
		if runErr == nil {
			lines = append(lines, trMsg(l, fmt.Sprintf("%2d  %s (target)", ttl, target), fmt.Sprintf("%2d  %s (hedef)", ttl, target), fmt.Sprintf("%2d  %s（目标）", ttl, target)))
			reached = true
			break
		}
		if m := reHop.FindStringSubmatch(s); len(m) == 2 {
			lines = append(lines, fmt.Sprintf("%2d  %s", ttl, m[1]))
			timeouts = 0
		} else {
			lines = append(lines, fmt.Sprintf("%2d  *", ttl))
			timeouts++
			if ttl >= 6 && timeouts >= 3 {
				break
			}
		}
	}
	ms := time.Since(start).Milliseconds()
	summary := trMsg(l, fmt.Sprintf("%d hops probed.", len(lines)), fmt.Sprintf("%d sıçrama denendi.", len(lines)), fmt.Sprintf("已探测 %d 跳。", len(lines)))
	if reached {
		summary = trMsg(l, fmt.Sprintf("Reached target in %d hops.", len(lines)), fmt.Sprintf("%d sıçramada hedefe ulaşıldı.", len(lines)), fmt.Sprintf("经过 %d 跳到达目标。", len(lines)))
	}
	return map[string]any{"ok": len(lines) > 0, "title": "Traceroute (" + target + ")", "message": summary, "output": strings.Join(lines, "\n"), "durationMs": ms}
}

func runToolDNS(ctx context.Context, host string, lang ...string) map[string]any {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	start := time.Now()
	target := strings.TrimSpace(host)
	if target == "" || strings.HasPrefix(target, "-") || !validHostPattern.MatchString(target) {
		return map[string]any{"ok": false, "title": trMsg(l, "DNS Lookup", "DNS Sorgusu", "DNS 查询"), "message": trMsg(l, "Invalid hostname.", "Geçersiz alan adı.", "无效的主机名。"), "output": "", "durationMs": 0}
	}
	tctx, cancel := context.WithTimeout(ctx, 5*time.Second)
	defer cancel()
	addrs, err := net.DefaultResolver.LookupHost(tctx, target)
	ms := time.Since(start).Milliseconds()
	if err != nil {
		return map[string]any{"ok": false, "title": "DNS (" + target + ")", "message": err.Error(), "output": err.Error(), "durationMs": ms}
	}
	var v4, v6 []string
	for _, a := range addrs {
		if strings.Contains(a, ":") {
			v6 = append(v6, a)
		} else {
			v4 = append(v4, a)
		}
	}
	var sb strings.Builder
	fmt.Fprintf(&sb, "%s: %s\n", trMsg(l, "Query", "Sorgu", "查询"), target)
	if len(v4) > 0 {
		fmt.Fprintf(&sb, "IPv4 (A): %s\n", strings.Join(v4, ", "))
	}
	if len(v6) > 0 {
		fmt.Fprintf(&sb, "IPv6 (AAAA): %s\n", strings.Join(v6, ", "))
	}
	fmt.Fprintf(&sb, "%s: %d ms", trMsg(l, "Duration", "Süre", "耗时"), ms)
	return map[string]any{"ok": len(addrs) > 0, "title": "DNS (" + target + ")", "message": trMsg(l, fmt.Sprintf("%d records found (%d ms).", len(addrs), ms), fmt.Sprintf("%d kayıt bulundu (%d ms).", len(addrs), ms), fmt.Sprintf("找到 %d 条记录（%d ms）。", len(addrs), ms)), "output": sb.String(), "durationMs": ms}
}

func runToolWOL(mac, iface string, lang ...string) map[string]any {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	start := time.Now()
	mac = strings.ToLower(strings.TrimSpace(mac))
	if !macPattern.MatchString(mac) {
		return map[string]any{"ok": false, "title": "Wake-on-LAN", "message": trMsg(l, "Invalid MAC address.", "Geçersiz MAC adresi.", "无效的 MAC 地址。"), "output": "", "durationMs": 0}
	}
	macBytes, err := hex.DecodeString(strings.ReplaceAll(mac, ":", ""))
	if err != nil || len(macBytes) != 6 {
		return map[string]any{"ok": false, "title": "Wake-on-LAN", "message": trMsg(l, "Failed to parse MAC address.", "MAC çözümlenemedi.", "无法解析 MAC 地址。"), "output": "", "durationMs": 0}
	}
	pkt := make([]byte, 102)
	for i := 0; i < 6; i++ {
		pkt[i] = 0xFF
	}
	for i := 0; i < 16; i++ {
		copy(pkt[6+i*6:], macBytes)
	}
	targets := []string{"255.255.255.255"}
	if iface != "" {
		if ni, err := net.InterfaceByName(iface); err == nil {
			if addrs, err := ni.Addrs(); err == nil {
				for _, a := range addrs {
					if ipNet, ok := a.(*net.IPNet); ok && ipNet.IP.To4() != nil {
						ip := binary.BigEndian.Uint32(ipNet.IP.To4())
						mask := binary.BigEndian.Uint32(ipNet.Mask)
						bcast := make(net.IP, 4)
						binary.BigEndian.PutUint32(bcast, ip|^mask)
						targets = append([]string{bcast.String()}, targets...)
					}
				}
			}
		}
	}
	sent := []string{}
	for _, dst := range targets {
		for _, port := range []int{9, 7} {
			addr := net.JoinHostPort(dst, strconv.Itoa(port))
			if conn, err := net.Dial("udp4", addr); err == nil {
				if _, wErr := conn.Write(pkt); wErr == nil {
					sent = append(sent, addr)
				}
				_ = conn.Close()
			}
		}
	}
	ms := time.Since(start).Milliseconds()
	if len(sent) == 0 {
		return map[string]any{"ok": false, "title": "Wake-on-LAN", "message": trMsg(l, "Failed to send magic packet.", "Magic packet gönderilemedi.", "发送 Magic packet 失败。"), "output": "", "durationMs": ms}
	}
	return map[string]any{
		"ok":         true,
		"title":      "Wake-on-LAN",
		"message":    trMsg(l, fmt.Sprintf("Wake-on-LAN packet sent for %s.", mac), mac+" için Wake-on-LAN paketi gönderildi.", fmt.Sprintf("已向 %s 发送 Wake-on-LAN 数据包。", mac)),
		"output":     trMsg(l, "Sent: ", "Gönderildi: ", "已发送：") + strings.Join(sent, ", "),
		"durationMs": ms,
	}
}
