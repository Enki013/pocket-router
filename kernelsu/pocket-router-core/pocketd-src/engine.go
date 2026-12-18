package main

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io/fs"
	"math"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"strconv"
	"strings"
	"time"
)

var tetheredInterfacePattern = regexp.MustCompile(`(?m)^\s*([a-zA-Z0-9_.-]{1,15})\s+-\s+TetheredState\b`)

// staleProfileLockAge, bir profil kilidinin bayat sayılması için geçmesi gereken
// süredir. Tek bir profil senkronizasyonu saniyelerle ölçülür; bu süreden uzun
// yaşayan kilit, sahibi ölmüş bir süreçten kalmıştır.
const staleProfileLockAge = 90 * time.Second

// staleLockRemovable, kilit dizininin sahibi ölmüş bir süreçten kaldığını bildirir.
// pocketd SIGKILL ile öldürülür veya cihaz sert kapanırsa dizin geride kalır ve
// aksi halde o profil sonsuza kadar senkronize edilmez.
func staleLockRemovable(lock string) bool {
	info, err := os.Stat(lock)
	if err != nil || !info.IsDir() {
		return false
	}
	return time.Since(info.ModTime()) > staleProfileLockAge
}

type commandRunner interface {
	Run(context.Context, string, ...string) (string, error)
}

type policyRuntimeStatus struct {
	MAC              string `json:"mac"`
	State            string `json:"state"`
	Interface        string `json:"interface"`
	LastSyncAtMillis int64  `json:"lastSyncAtMillis"`
	LastError        string `json:"lastError,omitempty"`
}

type systemRunner struct{}

func (systemRunner) Run(ctx context.Context, name string, args ...string) (string, error) {
	executable := name
	switch name {
	case "tc", "ip":
		executable = "/system/bin/" + name
	case "dumpsys":
		executable = "/system/bin/dumpsys"
	}
	cmd := exec.CommandContext(ctx, executable, args...)
	output, err := cmd.CombinedOutput()
	return string(output), err
}

type Engine struct {
	base       string
	module     string
	runner     commandRunner
	ttlHash    string
	ttlChecked bool
	ttlCaps    ttlCapabilities
	// Yardımcı sürümü dosya değişmedikçe sabittir; her tick'te yeniden
	// yürütmemek için yol/boyut/mtime ile birlikte önbelleklenir.
	helperVersionCached bool
	helperVersionValue  int
	helperVersionPath   string
	helperVersionSize   int64
	helperVersionMod    time.Time
}

func newEngine(base, module string) *Engine {
	return &Engine{base: base, module: module, runner: systemRunner{}}
}

func (e *Engine) run(ctx context.Context, name string, args ...string) (string, error) {
	ctx, cancel := context.WithTimeout(ctx, 8*time.Second)
	defer cancel()
	return e.runner.Run(ctx, name, args...)
}

func (e *Engine) runOnce(ctx context.Context) {
	if err := os.MkdirAll(filepath.Join(e.base, "clients"), 0700); err != nil {
		logf("create clients directory: %v", err)
		return
	}
	hotspotInterface := e.discoverHotspotInterface(ctx)
	e.syncTTL(ctx, hotspotInterface)
	profiles, err := filepath.Glob(filepath.Join(e.base, "clients", "*.conf"))
	if err != nil {
		logf("list client profiles: %v", err)
		return
	}
	for _, path := range profiles {
		if err := ctx.Err(); err != nil {
			return
		}
		e.processProfile(ctx, path, hotspotInterface)
	}
}

func (e *Engine) discoverHotspotInterface(ctx context.Context) string {
	output, err := e.run(ctx, "dumpsys", "tethering")
	if err != nil {
		return ""
	}
	iface := tetheredInterfacePattern.FindStringSubmatch(output)
	if len(iface) != 2 || !ifacePattern.MatchString(iface[1]) {
		return ""
	}
	if _, err := e.run(ctx, "ip", "link", "show", "dev", iface[1]); err != nil {
		return ""
	}
	return iface[1]
}

func (e *Engine) processProfile(ctx context.Context, path, hotspotInterface string) {
	lock := strings.TrimSuffix(path, ".conf") + ".lock"
	if err := os.Mkdir(lock, 0700); err != nil {
		if !staleLockRemovable(lock) {
			return
		}
		if removeErr := os.RemoveAll(lock); removeErr != nil {
			logf("clear stale profile lock %s: %v", lock, removeErr)
			return
		}
		if err := os.Mkdir(lock, 0700); err != nil {
			return
		}
	}
	defer os.Remove(lock)

	profile := Profile{}
	status := policyRuntimeStatus{
		MAC:   strings.TrimSuffix(filepath.Base(path), ".conf"),
		State: "syncing",
	}
	setStatus := func(state, message string) {
		status.State = state
		status.Interface = profile.Interface
		status.LastError = message
	}
	defer func() {
		if status.State == "syncing" {
			setStatus("failed", "Policy synchronization stopped before completion.")
		}
		status.LastSyncAtMillis = time.Now().UnixMilli()
		if err := writePolicyStatus(strings.TrimSuffix(path, ".conf")+".status.json", status); err != nil {
			logf("write policy status for %s: %v", status.MAC, err)
		}
	}()

	data, err := os.ReadFile(path)
	if err != nil {
		setStatus("failed", err.Error())
		return
	}
	profile, err = parseProfile(string(data))
	if err != nil {
		logf("skip invalid profile %s: %v", filepath.Base(path), err)
		setStatus("failed", err.Error())
		return
	}
	if hotspotInterface == "" {
		setStatus("waiting", "Android tethering has no active hotspot interface.")
		return
	}
	if !ifacePattern.MatchString(hotspotInterface) {
		setStatus("failed", "Invalid active hotspot interface name.")
		return
	}
	interfaceChanged := profile.Interface != hotspotInterface
	profile.Interface = hotspotInterface
	status.MAC = profile.MAC
	status.Interface = profile.Interface
	signature := profile.line()
	signaturePath := strings.TrimSuffix(path, ".conf") + ".policy"
	previousSignature, _ := os.ReadFile(signaturePath)
	signatureChanged := strings.TrimSpace(string(previousSignature)) != signature
	if signatureChanged {
		if oldProfile, parseErr := parseProfile(string(previousSignature)); parseErr == nil {
			if oldProfile.Interface != profile.Interface || oldProfile.Preference != profile.Preference {
				e.deleteOwnedFilters(ctx, oldProfile)
			}
			e.cleanupLegacyFilters(ctx, oldProfile)
		}
		e.cleanupLegacyFilters(ctx, profile)
	}
	if _, err := e.run(ctx, "ip", "link", "show", "dev", profile.Interface); err != nil {
		setStatus("waiting", fmt.Sprintf("Hotspot interface %s is not active.", profile.Interface))
		return
	}
	if profile.Quota == 0 && profile.DownMbps == 0 && profile.UpMbps == 0 && !profile.Blocked {
		e.deleteOwnedFilters(ctx, profile)
		_ = atomicWrite(signaturePath, signature+"\n", 0600)
		setStatus("disabled", "")
		return
	}
	qdisc, err := e.run(ctx, "tc", "qdisc", "show", "dev", profile.Interface)
	if err != nil {
		setStatus("failed", fmt.Sprintf("Read clsact qdisc: %v", err))
		return
	}
	if !strings.Contains(qdisc, "clsact") {
		if _, addErr := e.run(ctx, "tc", "qdisc", "add", "dev", profile.Interface, "clsact"); addErr != nil {
			setStatus("failed", fmt.Sprintf("Create clsact qdisc: %v", addErr))
			return
		}
		qdisc, err = e.run(ctx, "tc", "qdisc", "show", "dev", profile.Interface)
		if err != nil || !strings.Contains(qdisc, "clsact") {
			setStatus("failed", "clsact qdisc is unavailable on the hotspot interface.")
			return
		}
	}
	if interfaceChanged {
		if err := atomicWrite(path, profile.line()+"\n", 0600); err != nil {
			setStatus("failed", fmt.Sprintf("Update hotspot interface in profile: %v", err))
			return
		}
	}

	nowKey, customQuotaActive, err := periodKey(ctx, profile)
	if err != nil {
		logf("read current period for %s: %v", filepath.Base(path), err)
		setStatus("failed", fmt.Sprintf("Read quota period: %v", err))
		return
	}
	statePath := strings.TrimSuffix(path, ".conf") + ".state"
	stateData, err := os.ReadFile(statePath)
	if err != nil && !errors.Is(err, fs.ErrNotExist) {
		setStatus("failed", fmt.Sprintf("Read quota state: %v", err))
		return
	}
	state := parseQuotaState(string(stateData))
	if len(strings.Fields(string(stateData))) == 0 {
		state.PeriodKey = nowKey
	}
	if state.PeriodKey == "" {
		state.PeriodKey = nowKey
	}

	underQuota := profile.Quota == 0 || maxInt64(0, state.Downloaded+state.Uploaded-state.PeriodBase) < profile.Quota
	if profile.Period == "custom" {
		if customQuotaActive && state.PeriodKey != nowKey {
			state.PeriodBase = saturatingAdd(state.Downloaded, state.Uploaded)
			state.Status = "active"
			underQuota = true
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference))
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "egress", "pref", strconv.Itoa(profile.Preference))
		}
		if !customQuotaActive {
			state.Status = "active"
			underQuota = true
		}
		state.PeriodKey = nowKey
	} else if profile.Period != "total" && state.PeriodKey != nowKey {
		state.PeriodBase = saturatingAdd(state.Downloaded, state.Uploaded)
		state.PeriodKey = nowKey
		state.Status = "active"
		underQuota = true
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference))
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "egress", "pref", strconv.Itoa(profile.Preference))
	}

	up1, up2, down1, down2 := macMatches(profile.MAC)
	ingress, _ := e.run(ctx, "tc", "filter", "show", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference), "protocol", "ip")
	egress, _ := e.run(ctx, "tc", "filter", "show", "dev", profile.Interface, "egress", "pref", strconv.Itoa(profile.Preference), "protocol", "ip")
	if signatureChanged {
		if filterOwned(ingress) {
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference))
		}
		if filterOwned(egress) {
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "egress", "pref", strconv.Itoa(profile.Preference))
		}
		ingress, egress = "", ""
	}

	if profile.Blocked || state.Status == "exhausted" && profile.Action == "block" {
		if !profile.Blocked && state.Status == "exhausted" && underQuota {
			state.Status = "active"
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference))
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "egress", "pref", strconv.Itoa(profile.Preference))
			ingress, egress = "", ""
		} else {
			if !filterMatches(ingress, up1, up2) || !strings.Contains(ingress, "drop/drop") {
				if err := e.installDropFilter(ctx, "ingress", profile, "src"); err != nil {
					setStatus("failed", fmt.Sprintf("Install upload block: %v", err))
					return
				}
			}
			if !filterMatches(egress, down1, down2) || !strings.Contains(egress, "drop/drop") {
				if err := e.installDropFilter(ctx, "egress", profile, "dst"); err != nil {
					setStatus("failed", fmt.Sprintf("Install download block: %v", err))
					return
				}
			}
			_ = atomicWrite(signaturePath, signature+"\n", 0600)
			setStatus("applied", "")
			return
		}
	}

	if strings.Contains(ingress, "drop/drop") || strings.Contains(egress, "drop/drop") {
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference))
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "egress", "pref", strconv.Itoa(profile.Preference))
		ingress, egress = "", ""
	}

	if strings.TrimSpace(ingress) == "" && strings.TrimSpace(egress) == "" {
		if err := e.installRateFilter(ctx, "ingress", "src", profile, profile.UpMbps); err != nil {
			setStatus("failed", fmt.Sprintf("Install upload filter: %v", err))
			return
		}
		if err := e.installRateFilter(ctx, "egress", "dst", profile, profile.DownMbps); err != nil {
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference))
			setStatus("failed", fmt.Sprintf("Install download filter: %v", err))
			return
		}
	} else if !filterMatches(ingress, up1, up2) || !filterMatches(egress, down1, down2) {
		ingressOurs := strings.Contains(ingress, "::52")
		egressOurs := strings.Contains(egress, "::52")
		if (strings.TrimSpace(ingress) == "" || ingressOurs) && (strings.TrimSpace(egress) == "" || egressOurs) {
			if strings.TrimSpace(ingress) != "" {
				_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference))
			}
			if strings.TrimSpace(egress) != "" {
				_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "egress", "pref", strconv.Itoa(profile.Preference))
			}
		}
		setStatus("failed", "TC preference is occupied by a rule not owned by Pocket Router.")
		return
	}

	inNow, inOK := filterCounter(ctx, e, profile, "ingress", up1)
	outNow, outOK := filterCounter(ctx, e, profile, "egress", down1)
	if !inOK || !outOK {
		setStatus("applied", "Traffic counters are unavailable; quota accounting may be incomplete.")
		return
	}
	state.Uploaded = saturatingAdd(state.Uploaded, counterDelta(inNow, state.PreviousUp))
	state.Downloaded = saturatingAdd(state.Downloaded, counterDelta(outNow, state.PreviousDown))
	state.PreviousUp = inNow
	state.PreviousDown = outNow
	used := maxInt64(0, state.Downloaded+state.Uploaded-state.PeriodBase)
	if profile.Quota > 0 && used >= profile.Quota && (profile.Period != "custom" || customQuotaActive) {
		state.Status = "exhausted"
	} else {
		state.Status = "active"
	}
	if state.PeriodKey == "" {
		state.PeriodKey = nowKey
	}
	if stateErr := atomicWrite(statePath, state.line()+"\n", 0600); stateErr != nil {
		logf("write state %s: %v", filepath.Base(statePath), stateErr)
		setStatus("failed", fmt.Sprintf("Write quota state: %v", stateErr))
		return
	}
	_ = atomicWrite(signaturePath, signature+"\n", 0600)
	if state.Status == "exhausted" && profile.Action == "block" {
		if err := e.installDropFilter(ctx, "ingress", profile, "src"); err != nil {
			setStatus("failed", fmt.Sprintf("Install upload quota block: %v", err))
			return
		}
		if err := e.installDropFilter(ctx, "egress", profile, "dst"); err != nil {
			setStatus("failed", fmt.Sprintf("Install download quota block: %v", err))
			return
		}
	}
	setStatus("applied", "")
}

func filterOwned(output string) bool {
	lower := strings.ToLower(output)
	return strings.Contains(lower, "::52") || strings.Contains(lower, "handle 0x5052")
}

func (e *Engine) deleteOwnedFilters(ctx context.Context, profile Profile) {
	for _, direction := range []string{"ingress", "egress"} {
		output, _ := e.run(ctx, "tc", "filter", "show", "dev", profile.Interface, direction, "pref", strconv.Itoa(profile.Preference), "protocol", "ip")
		if filterOwned(output) {
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, direction, "pref", strconv.Itoa(profile.Preference))
		}
	}
}

func (e *Engine) cleanupLegacyFilters(ctx context.Context, profile Profile) {
	parts := strings.Split(profile.IPv4, ".")
	if len(parts) != 4 {
		return
	}
	host, err := strconv.Atoi(parts[3])
	if err != nil {
		return
	}
	clientHex := fmt.Sprintf("%02x%02x%02x%02x", mustByte(parts[0]), mustByte(parts[1]), mustByte(parts[2]), mustByte(parts[3]))
	preferences := uniqueSorted([]int{1, 45000 + host, 46000 + host})
	for _, preference := range preferences {
		for _, direction := range []string{"ingress", "egress"} {
			offset := "16"
			if direction == "ingress" {
				offset = "12"
			}
			output, _ := e.run(ctx, "tc", "filter", "show", "dev", profile.Interface, direction, "pref", strconv.Itoa(preference), "protocol", "ip")
			if strings.Contains(strings.ToLower(output), "match "+clientHex+"/ffffffff at "+offset) {
				_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, direction, "pref", strconv.Itoa(preference))
			}
		}
	}
}

func mustByte(value string) uint8 {
	n, _ := strconv.ParseUint(value, 10, 8)
	return uint8(n)
}

func (e *Engine) installDropFilter(ctx context.Context, direction string, profile Profile, macDirection string) error {
	_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, direction, "pref", strconv.Itoa(profile.Preference))
	_, err := e.run(ctx, "tc", "filter", "add", "dev", profile.Interface, direction, "protocol", "ip", "pref", strconv.Itoa(profile.Preference), "handle", "0x5052", "u32", "match", "ether", macDirection, profile.MAC, "action", "police", "rate", "1kbit", "burst", "1", "conform-exceed", "drop/drop")
	if err != nil {
		logf("install block filter for %s: %v", profile.MAC, err)
	}
	return err
}

func (e *Engine) installRateFilter(ctx context.Context, direction, macDirection string, profile Profile, mbps int64) error {
	args := []string{"filter", "add", "dev", profile.Interface, direction, "protocol", "ip", "pref", strconv.Itoa(profile.Preference), "handle", "0x5052", "u32", "match", "ether", macDirection, profile.MAC, "action", "police", "rate"}
	if mbps > 0 {
		args = append(args, strconv.FormatInt(mbps, 10)+"mbit", "burst", "128kb", "drop")
	} else {
		args = append(args, "1mbit", "burst", "128kb", "conform-exceed", "ok/ok")
	}
	_, err := e.run(ctx, "tc", args...)
	if err != nil {
		logf("install %s rate filter for %s: %v", direction, profile.MAC, err)
	}
	return err
}

func filterCounter(ctx context.Context, e *Engine, profile Profile, direction, match string) (int64, bool) {
	output, err := e.run(ctx, "tc", "-s", "filter", "show", "dev", profile.Interface, direction, "pref", strconv.Itoa(profile.Preference), "protocol", "ip")
	if err != nil {
		return 0, false
	}
	return parseFilterCounter(output, match)
}

var sentBytesPattern = regexp.MustCompile(`Sent ([0-9]+) bytes`)

func parseFilterCounter(output, match string) (int64, bool) {
	found := false
	for _, line := range strings.Split(output, "\n") {
		if strings.Contains(strings.ToLower(line), strings.ToLower(match)) {
			found = true
		}
		if found {
			if values := sentBytesPattern.FindStringSubmatch(line); len(values) == 2 {
				n, err := strconv.ParseInt(values[1], 10, 64)
				return n, err == nil
			}
		}
	}
	return 0, false
}

func filterMatches(output, first, second string) bool {
	output = strings.ToLower(output)
	return strings.Contains(output, strings.ToLower(first)) && strings.Contains(output, strings.ToLower(second))
}

func macMatches(mac string) (up1, up2, down1, down2 string) {
	parts := strings.Split(mac, ":")
	bytes := make([]string, len(parts))
	for i, part := range parts {
		bytes[i] = strings.ToLower(part)
	}
	return "match " + strings.Join(bytes[:4], "") + "/ffffffff at -8",
		"match " + strings.Join(bytes[4:], "") + "0000/ffff0000 at -4",
		"match 0000" + strings.Join(bytes[:2], "") + "/0000ffff at -16",
		"match " + strings.Join(bytes[2:], "") + "/ffffffff at -12"
}

func periodKey(ctx context.Context, profile Profile) (string, bool, error) {
	if profile.Period == "total" {
		return "total", true, nil
	}
	format := map[string]string{"daily": "+%Y-%m-%d", "weekly": "+%G-W%V", "monthly": "+%Y-%m", "custom": "+%Y-%m-%d"}[profile.Period]
	if format == "" {
		return "", false, fmt.Errorf("unsupported period %q", profile.Period)
	}
	// Android's date command follows the device timezone, unlike Go's static TZ defaults.
	output, err := exec.CommandContext(ctx, "date", format).Output()
	if err != nil {
		return "", false, err
	}
	today := strings.TrimSpace(string(output))
	if profile.Period == "custom" {
		return customQuotaPeriodKey(profile.PeriodStartDate, profile.PeriodEndDate, today)
	}
	return today, true, nil
}

func customQuotaPeriodKey(startDate, endDate, today string) (string, bool, error) {
	if _, err := time.Parse("2006-01-02", startDate); err != nil {
		return "", false, fmt.Errorf("invalid custom quota start date")
	}
	if _, err := time.Parse("2006-01-02", endDate); err != nil || startDate > endDate {
		return "", false, fmt.Errorf("invalid custom quota end date")
	}
	phase := "active"
	if today < startDate {
		phase = "pending"
	} else if today > endDate {
		phase = "expired"
	}
	return "custom:" + startDate + ":" + endDate + ":" + phase, phase == "active", nil
}

func counterDelta(current, previous int64) int64 {
	if current >= previous {
		return current - previous
	}
	return current
}

func saturatingAdd(a, b int64) int64 {
	if b > 0 && a > math.MaxInt64-b {
		return math.MaxInt64
	}
	if b < 0 && a < math.MinInt64-b {
		return math.MinInt64
	}
	return a + b
}

func maxInt64(a, b int64) int64 {
	if a > b {
		return a
	}
	return b
}

func atomicWrite(path, contents string, mode fs.FileMode) error {
	tmp := path + ".pocketd.tmp"
	if err := os.WriteFile(tmp, []byte(contents), mode); err != nil {
		return err
	}
	if err := os.Chmod(tmp, mode); err != nil {
		_ = os.Remove(tmp)
		return err
	}
	if err := os.Rename(tmp, path); err != nil {
		_ = os.Remove(tmp)
		return err
	}
	return nil
}

func writePolicyStatus(path string, status policyRuntimeStatus) error {
	data, err := json.Marshal(status)
	if err != nil {
		return err
	}
	return atomicWrite(path, string(data)+"\n", 0600)
}

func logf(format string, values ...any) {
	fmt.Fprintf(os.Stderr, "pocketd: "+format+"\n", values...)
}
