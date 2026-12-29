package main

// This file contains hotspot-wide shared policy helpers and hourly/daily usage
// history tracking. Per-device policy files (clients/*.conf) are kept intact;
// aggregate values are stored in separate files.

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"sort"
	"strconv"
	"strings"
	"time"
)

// GlobalPolicy holds shared quota and speed settings for all hotspot clients.
// The shared speed limit can also be enforced when the shared quota is disabled.
type GlobalPolicy struct {
	Quota        int64  `json:"quotaBytes"`
	Period       string `json:"period"`
	Action       string `json:"action"`
	StartDate    string `json:"startDate,omitempty"`
	EndDate      string `json:"endDate,omitempty"`
	Enabled      bool   `json:"enabled"`
	DownMbps     int64  `json:"downMbps"`
	UpMbps       int64  `json:"upMbps"`
	ThrottleMbps int64  `json:"throttleMbps"`
}

func defaultGlobalPolicy() GlobalPolicy {
	return GlobalPolicy{Period: "monthly", Action: "block", ThrottleMbps: 1}
}

// parseGlobalPolicy parses the `global.conf` file format:
//
//	enabled|quotaBytes|period|action|startDate|endDate[|downMbps|upMbps[|throttleMbps]]
func parseGlobalPolicy(line string) (GlobalPolicy, error) {
	policy := defaultGlobalPolicy()
	trimmed := strings.TrimSpace(line)
	if trimmed == "" {
		return policy, nil
	}
	fields := strings.Split(trimmed, "|")
	if len(fields) != 6 && len(fields) != 8 && len(fields) != 9 {
		return GlobalPolicy{}, fmt.Errorf("global policy must contain 6, 8, or 9 fields")
	}
	if fields[0] != "0" && fields[0] != "1" {
		return GlobalPolicy{}, fmt.Errorf("invalid global policy enabled flag")
	}
	quota, err := strconv.ParseInt(fields[1], 10, 64)
	if err != nil || quota < 0 {
		return GlobalPolicy{}, fmt.Errorf("invalid global quota")
	}
	period := fields[2]
	switch period {
	case "total", "daily", "weekly", "monthly", "custom":
	default:
		return GlobalPolicy{}, fmt.Errorf("invalid global quota period")
	}
	action := fields[3]
	if action != "block" && action != "warn" && action != "throttle" {
		return GlobalPolicy{}, fmt.Errorf("invalid global quota action")
	}
	startDate, endDate := fields[4], fields[5]
	if period == "custom" {
		start, startErr := time.Parse("2006-01-02", startDate)
		end, endErr := time.Parse("2006-01-02", endDate)
		if startErr != nil || endErr != nil || start.After(end) {
			return GlobalPolicy{}, fmt.Errorf("invalid global custom quota date range")
		}
	} else {
		startDate, endDate = "", ""
	}
	var downMbps, upMbps int64
	throttleMbps := int64(1)
	if len(fields) >= 8 {
		d, errD := parseBoundedInt(fields[6], 0, 1000)
		u, errU := parseBoundedInt(fields[7], 0, 1000)
		if errD != nil || errU != nil {
			return GlobalPolicy{}, fmt.Errorf("invalid global speed limit")
		}
		downMbps = int64(d)
		upMbps = int64(u)
	}
	if len(fields) == 9 && fields[8] != "" {
		th, errT := parseBoundedInt(fields[8], 0, 1000)
		if errT != nil {
			return GlobalPolicy{}, fmt.Errorf("invalid global throttle speed")
		}
		if th > 0 {
			throttleMbps = int64(th)
		}
	}
	policy.Enabled = fields[0] == "1"
	policy.Quota = quota
	policy.Period = period
	policy.Action = action
	policy.StartDate = startDate
	policy.EndDate = endDate
	policy.DownMbps = downMbps
	policy.UpMbps = upMbps
	policy.ThrottleMbps = throttleMbps
	return policy, nil
}

func (p GlobalPolicy) line() string {
	enabled := "0"
	if p.Enabled {
		enabled = "1"
	}
	throttle := p.ThrottleMbps
	if throttle < 1 || throttle > 1000 {
		throttle = 1
	}
	return strings.Join([]string{
		enabled,
		strconv.FormatInt(p.Quota, 10),
		p.Period,
		p.Action,
		p.StartDate,
		p.EndDate,
		strconv.FormatInt(p.DownMbps, 10),
		strconv.FormatInt(p.UpMbps, 10),
		strconv.FormatInt(throttle, 10),
	}, "|")
}

// globalPolicyPath returns the path to the shared policy file.
func globalPolicyPath(base string) string {
	return filepath.Join(base, "global.conf")
}

// globalStatePath returns the path to the persistent shared quota counter file.
func globalStatePath(base string) string {
	return filepath.Join(base, "global.state")
}

// loadGlobalPolicy reads the shared policy from disk. Missing or corrupt files
// return a disabled policy so a bad quota cannot accidentally block all clients.
func loadGlobalPolicy(base string) GlobalPolicy {
	data, err := os.ReadFile(globalPolicyPath(base))
	if err != nil {
		return defaultGlobalPolicy()
	}
	policy, parseErr := parseGlobalPolicy(string(data))
	if parseErr != nil {
		logf("skip invalid global policy: %v", parseErr)
		return defaultGlobalPolicy()
	}
	return policy
}

func writeGlobalPolicy(base string, policy GlobalPolicy) error {
	return atomicWrite(globalPolicyPath(base), policy.line()+"\n", 0600)
}

// globalState stores the persistent shared quota counter. `global.state` format:
//
//	download upload periodKey status periodBase [prevIfaceDown prevIfaceUp source]
//
// The first five fields are shared with Kotlin; the last three are maintained by
// the daemon for seamless delta accounting via /proc/net/dev interface counters.
type globalState struct {
	Down          int64
	Up            int64
	PeriodKey     string
	Exhausted     bool
	PeriodBase    int64
	PrevIfaceDown int64
	PrevIfaceUp   int64
	Source        string
}

// loadGlobalState reads the shared quota counter. Returns ok=false if the file is missing.
func loadGlobalState(base string) (state globalState, ok bool) {
	data, err := os.ReadFile(globalStatePath(base))
	if err != nil {
		return globalState{}, false
	}
	fields := strings.Fields(string(data))
	if len(fields) > 0 {
		state.Down = fixCounter(fields[0])
	}
	if len(fields) > 1 {
		state.Up = fixCounter(fields[1])
	}
	if len(fields) > 2 && fields[2] != "-" {
		state.PeriodKey = fields[2]
	}
	if len(fields) > 3 {
		state.Exhausted = fields[3] == "exhausted"
	}
	if len(fields) > 4 {
		state.PeriodBase = fixCounter(fields[4])
	}
	if len(fields) > 5 {
		state.PrevIfaceDown = fixCounter(fields[5])
	}
	if len(fields) > 6 {
		state.PrevIfaceUp = fixCounter(fields[6])
	}
	if len(fields) > 7 && fields[7] != "-" {
		state.Source = fields[7]
	}
	return state, true
}

func writeGlobalState(base string, state globalState) error {
	status := "active"
	if state.Exhausted {
		status = "exhausted"
	}
	key := state.PeriodKey
	if key == "" {
		key = "-"
	}
	source := state.Source
	if source == "" {
		source = "-"
	}
	return atomicWrite(
		globalStatePath(base),
		fmt.Sprintf("%d %d %s %s %d %d %d %s\n", state.Down, state.Up, key, status, state.PeriodBase, state.PrevIfaceDown, state.PrevIfaceUp, source),
		0600,
	)
}

func resetGlobalQuotaPeriod(base string, dt deviceTime) error {
	state, _ := loadGlobalState(base)
	policy := loadGlobalPolicy(base)
	if policy.Enabled && policy.Quota > 0 {
		if key, _, err := globalPeriodKey(policy, dt); err == nil && key != "" {
			state.PeriodKey = key
		}
	}
	state.PeriodBase = saturatingAdd(state.Down, state.Up)
	state.Exhausted = false
	return writeGlobalState(base, state)
}

// readHotspotNetDev reads total download (to client = tx_bytes) and upload
// (from client = rx_bytes) bytes for the hotspot interface from `/proc/net/dev`,
// ensuring clients without per-device tc rules and IPv6 traffic are also counted.
func readHotspotNetDev(path, iface string) (down, up int64, ok bool) {
	if path == "" || iface == "" || !ifacePattern.MatchString(iface) {
		return 0, 0, false
	}
	data, err := os.ReadFile(path)
	if err != nil {
		return 0, 0, false
	}
	prefix := iface + ":"
	for _, line := range strings.Split(string(data), "\n") {
		trimmed := strings.TrimSpace(line)
		if !strings.HasPrefix(trimmed, prefix) {
			continue
		}
		fields := strings.Fields(strings.TrimSpace(strings.TrimPrefix(trimmed, prefix)))
		if len(fields) < 9 {
			return 0, 0, false
		}
		rxBytes := fixCounter(fields[0])
		txBytes := fixCounter(fields[8])
		return txBytes, rxBytes, true
	}
	return 0, 0, false
}

func sumProfileStates(profiles []string) (totalDown, totalUp int64) {
	for _, path := range profiles {
		data, err := os.ReadFile(strings.TrimSuffix(path, ".conf") + ".state")
		if err != nil {
			continue
		}
		state := parseQuotaState(string(data))
		totalDown = saturatingAdd(totalDown, state.Downloaded)
		totalUp = saturatingAdd(totalUp, state.Uploaded)
	}
	return totalDown, totalUp
}

// monotonicDelta returns the positive increase in a total counter. If the total
// decreased (e.g. a device profile was removed or a backup restored), returns 0
// so history does not record a bogus spike.
func monotonicDelta(current, previous int64) int64 {
	if current > previous {
		return current - previous
	}
	return 0
}

// usageSample stores a single bucket (hourly or daily) in usage history.
type usageSample struct {
	Key      string `json:"key"`
	Download int64  `json:"downloadBytes"`
	Upload   int64  `json:"uploadBytes"`
}

type usageHistory struct {
	Hourly []usageSample `json:"hourly"`
	Daily  []usageSample `json:"daily"`
}

// historyPath returns the path to the usage history file.
func historyPath(base string) string {
	return filepath.Join(base, "usage_history.json")
}

func loadUsageHistory(base string) usageHistory {
	history := usageHistory{}
	data, err := os.ReadFile(historyPath(base))
	if err != nil {
		return history
	}
	if unmarshalErr := json.Unmarshal(data, &history); unmarshalErr != nil {
		logf("skip invalid usage history: %v", unmarshalErr)
		return usageHistory{}
	}
	return history
}

func writeUsageHistory(base string, history usageHistory) error {
	data, err := json.Marshal(history)
	if err != nil {
		return err
	}
	return atomicWrite(historyPath(base), string(data)+"\n", 0600)
}

// addUsageDelta appends hourly and daily usage deltas in the device's local timezone.
// Buckets are retained for up to 24 hours and 30 days.
func addUsageDelta(history usageHistory, dt deviceTime, downloadDelta, uploadDelta int64) usageHistory {
	if downloadDelta == 0 && uploadDelta == 0 {
		return history
	}
	hourKey := dt.Date + " " + dt.Hour
	dayKey := dt.Date
	history.Hourly = bumpBucket(history.Hourly, hourKey, downloadDelta, uploadDelta, 24)
	history.Daily = bumpBucket(history.Daily, dayKey, downloadDelta, uploadDelta, 30)
	return history
}

func bumpBucket(samples []usageSample, key string, downloadDelta, uploadDelta int64, maxEntries int) []usageSample {
	for i := range samples {
		if samples[i].Key == key {
			samples[i].Download = saturatingAdd(samples[i].Download, downloadDelta)
			samples[i].Upload = saturatingAdd(samples[i].Upload, uploadDelta)
			return samples
		}
	}
	samples = append(samples, usageSample{Key: key, Download: downloadDelta, Upload: uploadDelta})
	sort.Slice(samples, func(i, j int) bool { return samples[i].Key < samples[j].Key })
	if len(samples) > maxEntries {
		samples = samples[len(samples)-maxEntries:]
	}
	return samples
}

// globalPeriodKey returns the current period key for the shared quota and whether
// a custom quota window is active based on the device's local date.
func globalPeriodKey(policy GlobalPolicy, dt deviceTime) (string, bool, error) {
	switch policy.Period {
	case "total":
		return "total", true, nil
	case "daily":
		return dt.Date, true, nil
	case "weekly":
		return dt.ISOWeek, true, nil
	case "monthly":
		return dt.YearMonth, true, nil
	case "custom":
		return customQuotaPeriodKey(policy.StartDate, policy.EndDate, dt.Date)
	}
	return "", false, fmt.Errorf("unsupported global quota period %q", policy.Period)
}

// evaluateGlobalPolicy records aggregate client usage and enforces the shared
// quota and speed limit. Uses `/proc/net/dev` when the hotspot interface is active,
// falling back to per-client `.state` files if unavailable.
func (e *Engine) evaluateGlobalPolicy(ctx context.Context, hotspotInterface string, profiles []string, dt deviceTime) {
	previous, hasPrevious := loadGlobalState(e.base)

	var (
		totalDown     int64
		totalUp       int64
		downDelta     int64
		upDelta       int64
		prevIfaceDown int64
		prevIfaceUp   int64
		source        string
		recordHistory bool
	)

	if ifaceDown, ifaceUp, ok := readHotspotNetDev(e.netDevPath, hotspotInterface); ok {
		source = "netdev:" + hotspotInterface
		prevIfaceDown = ifaceDown
		prevIfaceUp = ifaceUp
		if hasPrevious && previous.Source == source {
			downDelta = counterDelta(ifaceDown, previous.PrevIfaceDown)
			upDelta = counterDelta(ifaceUp, previous.PrevIfaceUp)
			totalDown = saturatingAdd(previous.Down, downDelta)
			totalUp = saturatingAdd(previous.Up, upDelta)
			recordHistory = true
		} else if hasPrevious {
			totalDown = previous.Down
			totalUp = previous.Up
		} else {
			totalDown, totalUp = sumProfileStates(profiles)
		}
	} else if hotspotInterface == "" && hasPrevious && strings.HasPrefix(previous.Source, "netdev:") {
		// If hotspot stopped temporarily, preserve accumulated total and reset the
		// baseline so deltas restart from 0 when the interface comes back up.
		totalDown = previous.Down
		totalUp = previous.Up
		source = previous.Source
	} else {
		source = "profiles"
		totalDown, totalUp = sumProfileStates(profiles)
		if hasPrevious && (previous.Source == "" || previous.Source == "profiles") {
			downDelta = monotonicDelta(totalDown, previous.Down)
			upDelta = monotonicDelta(totalUp, previous.Up)
			recordHistory = true
		}
	}

	if recordHistory && (downDelta > 0 || upDelta > 0) {
		history := addUsageDelta(loadUsageHistory(e.base), dt, downDelta, upDelta)
		if err := writeUsageHistory(e.base, history); err != nil {
			logf("write usage history: %v", err)
		}
	}

	totalUsed := saturatingAdd(totalDown, totalUp)
	next := globalState{
		Down:          totalDown,
		Up:            totalUp,
		PeriodKey:     previous.PeriodKey,
		Exhausted:     previous.Exhausted,
		PeriodBase:    previous.PeriodBase,
		PrevIfaceDown: prevIfaceDown,
		PrevIfaceUp:   prevIfaceUp,
		Source:        source,
	}
	if previousUsed := saturatingAdd(previous.Down, previous.Up); hasPrevious && totalUsed < previousUsed {
		next.PeriodBase = maxInt64(0, next.PeriodBase-(previousUsed-totalUsed))
	}
	defer func() {
		if err := writeGlobalState(e.base, next); err != nil {
			logf("write global state: %v", err)
		}
	}()

	policy := loadGlobalPolicy(e.base)
	effDown, effUp := policy.DownMbps, policy.UpMbps
	if !policy.Enabled || policy.Quota <= 0 {
		e.removeGlobalBlock(ctx)
		next.PeriodKey, next.PeriodBase, next.Exhausted = "", 0, false
		if hotspotInterface != "" && ifacePattern.MatchString(hotspotInterface) {
			e.syncGlobalRateLimit(ctx, hotspotInterface, effDown, effUp)
		}
		return
	}
	if hotspotInterface == "" || !ifacePattern.MatchString(hotspotInterface) {
		return
	}
	key, active, err := globalPeriodKey(policy, dt)
	if err != nil {
		logf("read global quota period: %v", err)
		return
	}
	if key != next.PeriodKey {
		if policy.Period == "total" {
			next.PeriodBase = 0
		} else {
			next.PeriodBase = totalUsed
		}
		next.PeriodKey = key
	}
	used := maxInt64(0, totalUsed-next.PeriodBase)
	if active && policy.Quota > 0 && e.alerts != nil {
		pct := (used * 100) / policy.Quota
		if pct >= 100 {
			e.alerts.EmitWithParams(
				"global_quota_100",
				"error",
				"Shared Hotspot Quota Exhausted",
				fmt.Sprintf("Shared %s quota limit reached (%d%%).", policy.Period, pct),
				"global",
				fmt.Sprintf("global_quota_100:%s", key),
				map[string]string{"period": policy.Period, "pct": strconv.FormatInt(pct, 10)},
			)
		} else if pct >= 80 {
			e.alerts.EmitWithParams(
				"global_quota_80",
				"warn",
				"Shared Hotspot Quota Reached 80%",
				fmt.Sprintf("%d%% of the shared %s quota has been used.", pct, policy.Period),
				"global",
				fmt.Sprintf("global_quota_80:%s", key),
				map[string]string{"period": policy.Period, "pct": strconv.FormatInt(pct, 10)},
			)
		}
	}
	exhausted := active && used >= policy.Quota
	if exhausted && policy.Action == "block" {
		if err := e.installGlobalBlock(ctx, hotspotInterface); err != nil {
			logf("install global quota block: %v", err)
		}
	} else {
		e.removeGlobalBlock(ctx)
	}
	if exhausted && policy.Action == "throttle" {
		effDown = capSpeed(effDown, policy.ThrottleMbps)
		effUp = capSpeed(effUp, policy.ThrottleMbps)
	}
	if netCfg, nErr := loadNetworkConfig(e.base); nErr == nil && netCfg.QoS.TotalUpMbps > 0 {
		effUp = capSpeed(effUp, netCfg.QoS.TotalUpMbps)
	}
	e.syncGlobalRateLimit(ctx, hotspotInterface, effDown, effUp)
	next.Exhausted = exhausted
}

// globalRatePref is the tc priority for the shared aggregate speed limit.
// Per-device rules use 1000..60000, so pref 500 runs before all clients and uses
// `continue` so per-device counters keep updating.
const globalRatePref = 500

func (e *Engine) syncGlobalRateLimit(ctx context.Context, iface string, downMbps, upMbps int64) {
	if iface == "" || !ifacePattern.MatchString(iface) {
		return
	}
	prefStr := strconv.Itoa(globalRatePref)
	if downMbps <= 0 && upMbps <= 0 {
		for _, dir := range []string{"egress", "ingress"} {
			out, _ := e.run(ctx, "tc", "filter", "show", "dev", iface, dir, "pref", prefStr)
			if filterOwned(out) {
				_, _ = e.run(ctx, "tc", "filter", "del", "dev", iface, dir, "pref", prefStr)
			}
		}
		e.globalRateSig = ""
		return
	}

	desiredSig := fmt.Sprintf("%s|%d|%d", iface, downMbps, upMbps)
	showOut, _ := e.run(ctx, "tc", "filter", "show", "dev", iface, "egress", "pref", prefStr)
	if e.globalRateSig == desiredSig && filterOwned(showOut) {
		return
	}

	qdisc, err := e.run(ctx, "tc", "qdisc", "show", "dev", iface)
	if err != nil {
		logf("read clsact qdisc for global rate limit: %v", err)
		return
	}
	if !strings.Contains(qdisc, "clsact") {
		if _, addErr := e.run(ctx, "tc", "qdisc", "add", "dev", iface, "clsact"); addErr != nil {
			logf("create clsact qdisc for global rate limit: %v", addErr)
			return
		}
	}

	// Android iproute2-ss171113 lists egress and ingress hooks together on some kernels,
	// so clear both directions before updating.
	if filterOwned(showOut) {
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", iface, "egress", "pref", prefStr)
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", iface, "ingress", "pref", prefStr)
	}

	allOK := true
	specs := []struct {
		dir  string
		rate int64
	}{
		{"egress", downMbps},
		{"ingress", upMbps},
	}
	for _, spec := range specs {
		if spec.rate <= 0 {
			continue
		}
		_, addErr := e.run(
			ctx, "tc", "filter", "add", "dev", iface, spec.dir,
			"protocol", "all", "pref", prefStr, "handle", "0x5052",
			"u32", "match", "u32", "0", "0",
			"action", "police", "rate", strconv.FormatInt(spec.rate, 10)+"mbit",
			"burst", "256kb", "conform-exceed", "drop/continue",
		)
		if addErr != nil {
			logf("install global %s rate filter: %v", spec.dir, addErr)
			allOK = false
		}
	}
	if allOK {
		e.globalRateSig = desiredSig
	} else {
		e.globalRateSig = ""
	}
}

// globalBlockChain is the iptables chain name for the shared quota block.
const globalBlockChain = "PR_GLOBAL_QUOTA"

// installGlobalBlock idempotently installs the shared rule that drops forwarded
// IPv4 and IPv6 traffic on the hotspot interface in both directions. Leaves the
// chain untouched if rules already match to avoid packet leaks or `-N` races.
func (e *Engine) installGlobalBlock(ctx context.Context, iface string) error {
	inJump := "-A FORWARD -i " + iface + " -j " + globalBlockChain
	outJump := "-A FORWARD -o " + iface + " -j " + globalBlockChain
	dropRule := "-A " + globalBlockChain + " -j DROP"

	for _, tool := range []string{"iptables", "ip6tables"} {
		chainOut, chainErr := e.run(ctx, tool, "-t", "filter", "-S", globalBlockChain)
		if chainErr != nil || !strings.Contains(chainOut, dropRule) {
			_, _ = e.run(ctx, tool, "-t", "filter", "-N", globalBlockChain)
			if _, err := e.run(ctx, tool, "-t", "filter", "-F", globalBlockChain); err != nil {
				if tool == "iptables" {
					return err
				}
				continue
			}
			if _, err := e.run(ctx, tool, "-t", "filter", "-A", globalBlockChain, "-j", "DROP"); err != nil {
				if tool == "iptables" {
					return err
				}
				continue
			}
		}
		forwardOut, _ := e.run(ctx, tool, "-t", "filter", "-S", "FORWARD")
		if !strings.Contains(forwardOut, inJump) {
			if _, err := e.run(ctx, tool, "-t", "filter", "-I", "FORWARD", "-i", iface, "-j", globalBlockChain); err != nil && tool == "iptables" {
				return err
			}
		}
		if !strings.Contains(forwardOut, outJump) {
			if _, err := e.run(ctx, tool, "-t", "filter", "-I", "FORWARD", "-o", iface, "-j", globalBlockChain); err != nil && tool == "iptables" {
				return err
			}
		}
	}
	return nil
}

// removeGlobalBlock removes the shared quota block, returning early without
// unnecessary subprocess calls when the chain does not exist.
func (e *Engine) removeGlobalBlock(ctx context.Context) {
	for _, tool := range []string{"iptables", "ip6tables"} {
		if _, err := e.run(ctx, tool, "-t", "filter", "-S", globalBlockChain); err != nil {
			continue
		}
		output, _ := e.run(ctx, tool, "-t", "filter", "-S", "FORWARD")
		for _, line := range strings.Split(output, "\n") {
			if !strings.Contains(line, "-j "+globalBlockChain) {
				continue
			}
			rule := strings.TrimSpace(strings.Replace(line, "-A FORWARD", "-D FORWARD", 1))
			fields := strings.Fields(rule)
			if len(fields) < 3 {
				continue
			}
			_, _ = e.run(ctx, tool, append([]string{"-t", "filter"}, fields...)...)
		}
		_, _ = e.run(ctx, tool, "-t", "filter", "-F", globalBlockChain)
		_, _ = e.run(ctx, tool, "-t", "filter", "-X", globalBlockChain)
	}
}
