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
	"sync"
	"sync/atomic"
	"time"
)

var tetheredInterfacePattern = regexp.MustCompile(`(?m)^\s*([a-zA-Z0-9_.-]{1,15})\s+-\s+TetheredState\b`)

// staleProfileLockAge is the threshold after which a profile lock is considered stale.
// A single profile sync takes seconds; any lock older than this belongs to a dead process.
const staleProfileLockAge = 90 * time.Second

// staleLockRemovable reports whether a lock directory was left behind by a dead process.
// If pocketd is killed with SIGKILL or the device loses power, the directory remains and
// would otherwise prevent that profile from ever syncing again.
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
	MAC               string `json:"mac"`
	State             string `json:"state"`
	Interface         string `json:"interface"`
	LastSyncAtMillis  int64  `json:"lastSyncAtMillis"`
	LastError         string `json:"lastError,omitempty"`
	ActiveReason      string `json:"activeReason,omitempty"`
	EffectiveDownMbps int64  `json:"effectiveDownMbps,omitempty"`
	EffectiveUpMbps   int64  `json:"effectiveUpMbps,omitempty"`
}

type systemRunner struct{}

func (systemRunner) Run(ctx context.Context, name string, args ...string) (string, error) {
	executable := name
	switch name {
	case "tc", "ip":
		executable = "/system/bin/" + name
	case "dumpsys":
		executable = "/system/bin/dumpsys"
	case "iptables", "ip6tables":
		args = append([]string{"-w", "2"}, args...)
	}
	cmd := exec.CommandContext(ctx, executable, args...)
	output, err := cmd.CombinedOutput()
	return string(output), err
}

type Engine struct {
	base              string
	module            string
	netDevPath        string
	routeFilePath     string
	runner            commandRunner
	dnsProxy          *DNSProxy
	dhcpServer        *DHCPServer
	portalServer      *PortalServer
	alerts            *AlertManager
	l2Guard           *L2Guard
	webPanel          *WebPanelManager
	appliedDHCPSub    string
	wgKernelChecked   bool
	wgKernelSupported bool
	wgConfigSig       string
	appliedWGIface    string
	ovpnMu            sync.Mutex
	ovpnCmd           *exec.Cmd
	ovpnProfileSig    string
	wanWatchdog       wanWatchdogState
	nowFn             func(context.Context) deviceTime
	globalRateSig     string
	networkHash       string
	portalFwdSig      string
	ttlHash           string
	ttlChecked        bool
	ttlCaps           ttlCapabilities
	activeWANIface        string
	activeCustomGatewayIP string
	runSlot               chan struct{}
	capsMu            sync.RWMutex
	shaperChecked     bool
	shaperCaps        shaperCapabilities
	shaperSig         string
	htbShapedMACs     map[string]bool
	v6PrevCounters    map[string][2]int64
	ipv6BlockSig      string
	// Helper version is constant unless the binary changes; cache with path/size/mtime
	// to avoid spawning a subprocess on every tick.
	helperVersionCached bool
	helperVersionValue  int
	helperVersionPath   string
	helperVersionSize   int64
	helperVersionMod    time.Time
	ttlHelperMu               sync.Mutex
	ttlHelperStop             *atomic.Bool
	bootIDPath                string
	hotspotCtrlMu             sync.Mutex
	hotspotRadioMu            sync.Mutex
	hotspotToggleGen          atomic.Uint64
	runTetherHelperFn         func(ctx context.Context, action string) error
	hotspotBootBackoffs       []time.Duration
	hotspotBootPollInterval   time.Duration
	hotspotVerifyPollInterval  time.Duration
	hotspotRestartStopTimeout  time.Duration
	hotspotRestartStartTimeout time.Duration
	hotspotBootCancelMu       sync.Mutex
	hotspotBootCancel         context.CancelFunc
	bgTasks                   sync.WaitGroup
	healthMu                  sync.Mutex
	healthCellMu              sync.Mutex
	healthCache               DeviceHealthSnapshot
	healthFastAt              time.Time
	healthCellAt              time.Time
	powerSupplyPath           string
	thermalPath               string
	uptimePath                string
}

func newEngine(base, module string) *Engine {
	e := &Engine{
		base:            base,
		module:          module,
		netDevPath:      "/proc/net/dev",
		powerSupplyPath: "/sys/class/power_supply",
		thermalPath:     "/sys/class/thermal",
		uptimePath:      "/proc/uptime",
		runner:          systemRunner{},
		dnsProxy:       newDNSProxy(base),
		dhcpServer:     newDHCPServer(base),
		portalServer:   newPortalServer(base),
		alerts:         newAlertManager(base),
		runSlot:        make(chan struct{}, 1),
		htbShapedMACs:  map[string]bool{},
		v6PrevCounters: map[string][2]int64{},
	}
	e.l2Guard = newL2Guard(base, e.kickClientL2)
	e.webPanel = newWebPanelManager(e)
	return e
}

func (e *Engine) stopL2Guard() {
	if e.l2Guard != nil {
		e.l2Guard.Stop()
	}
}

func (e *Engine) run(ctx context.Context, name string, args ...string) (string, error) {
	ctx, cancel := context.WithTimeout(ctx, 8*time.Second)
	defer cancel()
	return e.runner.Run(ctx, name, args...)
}

func (e *Engine) getTTLCaps() ttlCapabilities {
	e.capsMu.RLock()
	defer e.capsMu.RUnlock()
	return e.ttlCaps
}

func (e *Engine) setActiveWANInterface(iface string) {
	e.capsMu.Lock()
	e.activeWANIface = strings.TrimSpace(iface)
	e.capsMu.Unlock()
}

func (e *Engine) getActiveWANInterface() string {
	e.capsMu.RLock()
	defer e.capsMu.RUnlock()
	return e.activeWANIface
}

func (e *Engine) setActiveCustomGatewayIP(ip string) {
	e.capsMu.Lock()
	e.activeCustomGatewayIP = strings.TrimSpace(ip)
	e.capsMu.Unlock()
}

func (e *Engine) getActiveCustomGatewayIP() string {
	e.capsMu.RLock()
	defer e.capsMu.RUnlock()
	return e.activeCustomGatewayIP
}

func (e *Engine) triggerAsyncReconcile(timeout time.Duration) {
	if timeout <= 0 {
		timeout = 10 * time.Second
	}
	e.bgTasks.Add(1)
	go func() {
		defer e.bgTasks.Done()
		bgCtx, cancel := context.WithTimeout(context.Background(), timeout)
		defer cancel()
		e.runOnce(bgCtx)
	}()
}

func (e *Engine) reconcileBeforeBlocklistRefresh(ctx context.Context) {
	if e.dnsProxy == nil {
		return
	}
	cfg, err := loadNetworkConfig(e.base)
	if err != nil {
		return
	}
	if !e.dnsProxy.MatchesActiveBlocklists(cfg.DNS.Filter.Blocklists) {
		syncCtx, cancel := context.WithTimeout(ctx, 15*time.Second)
		defer cancel()
		// Publish the saved sources; the caller owns the download.
		e.reconcile(syncCtx, true)
	}
}

func (e *Engine) waitBackgroundTasks() {
	e.bgTasks.Wait()
}

func (e *Engine) runOnce(ctx context.Context) {
	e.reconcile(ctx, false)
}

func (e *Engine) reconcile(ctx context.Context, skipAutoBlocklistRefresh bool) {
	select {
	case e.runSlot <- struct{}{}:
		defer func() { <-e.runSlot }()
	case <-ctx.Done():
		return
	}
	if ctx.Err() != nil {
		return
	}
	if err := os.MkdirAll(filepath.Join(e.base, "clients"), 0700); err != nil {
		logf("create clients directory: %v", err)
		return
	}
	hotspotInterface, tetheringOutput := e.discoverHotspotState(ctx)
	// Discovery can return an empty interface when a command is canceled.
	if ctx.Err() != nil {
		return
	}
	e.disableBpfTetheringOffload(ctx, hotspotInterface, tetheringOutput)
	e.syncTTL(ctx, hotspotInterface)
	dt := e.now(ctx)
	if e.l2Guard != nil {
		e.l2Guard.Reconcile(ctx, hotspotInterface, dt.Unix)
	}
	if e.webPanel != nil {
		e.webPanel.Reconcile(hotspotInterface)
		if hotspotInterface != "" {
			e.updateKnownDevices(hotspotInterface, e.discoverActiveClients(ctx, hotspotInterface, tetheringOutput))
		}
		e.updateLiveRates(ctx, hotspotInterface, tetheringOutput)
	}
	e.evaluateUnknownClients(ctx, hotspotInterface, tetheringOutput, dt)
	netCfg, _ := loadNetworkConfig(e.base)
	groupMap := groupByMAC(netCfg.Groups)
	e.ensureGroupMemberProfiles(ctx, hotspotInterface, tetheringOutput, netCfg.Groups)
	profiles, err := filepath.Glob(filepath.Join(e.base, "clients", "*.conf"))
	if err != nil {
		logf("list client profiles: %v", err)
		return
	}
	var shaperTargets []shaperClientTarget
	var blockedMACs []string
	for _, path := range profiles {
		raw, readErr := os.ReadFile(path)
		if readErr != nil {
			continue
		}
		prof, parseErr := parseProfile(string(raw))
		if parseErr != nil {
			continue
		}
		rules := loadClientRules(strings.TrimSuffix(path, ".conf") + ".rules.json")
		stateData, _ := os.ReadFile(strings.TrimSuffix(path, ".conf") + ".state")
		st := parseQuotaState(string(stateData))
		effBlk, effD, _, _ := effectivePolicyWithGroup(prof, rules, groupMap[prof.MAC], st.Status == "exhausted", dt)
		if !effBlk && effD > 0 {
			shaperTargets = append(shaperTargets, shaperClientTarget{MAC: prof.MAC, DownMbps: effD})
		}
	}
	e.syncNetworkPolicyWithOptions(ctx, hotspotInterface, skipAutoBlocklistRefresh, shaperTargets...)
	for _, path := range profiles {
		if err := ctx.Err(); err != nil {
			return
		}
		mac := strings.ToLower(strings.TrimSuffix(filepath.Base(path), ".conf"))
		if e.processProfile(ctx, path, hotspotInterface, dt, groupMap[mac]) {
			blockedMACs = append(blockedMACs, mac)
		}
	}
	e.syncClientIPv6Blocks(ctx, hotspotInterface, blockedMACs)
	e.evaluateGlobalPolicy(ctx, hotspotInterface, profiles, dt)
}

func (e *Engine) discoverHotspotState(ctx context.Context) (string, string) {
	output, err := e.run(ctx, "dumpsys", "tethering")
	if err != nil {
		return "", ""
	}
	iface := tetheredInterfacePattern.FindStringSubmatch(output)
	if len(iface) != 2 || !ifacePattern.MatchString(iface[1]) {
		return "", output
	}
	if _, err := e.run(ctx, "ip", "link", "show", "dev", iface[1]); err != nil {
		return "", output
	}
	return iface[1], output
}

func (e *Engine) discoverHotspotInterface(ctx context.Context) string {
	iface, _ := e.discoverHotspotState(ctx)
	return iface
}

func (e *Engine) processProfile(ctx context.Context, path, hotspotInterface string, dt deviceTime, group ...*DeviceGroup) (blocked bool) {
	var clientGroup *DeviceGroup
	if len(group) > 0 {
		clientGroup = group[0]
	}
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

	rulesPath := strings.TrimSuffix(path, ".conf") + ".rules.json"
	rules := loadClientRules(rulesPath)
	if rules.BlockUntilEpoch > 0 && dt.Unix >= rules.BlockUntilEpoch {
		rules.BlockUntilEpoch = 0
		if writeErr := writeClientRules(rulesPath, rules); writeErr != nil {
			logf("clear expired timed block for %s: %v", profile.MAC, writeErr)
		}
	}

	signaturePath := strings.TrimSuffix(path, ".conf") + ".policy"
	previousSignatureBytes, _ := os.ReadFile(signaturePath)
	previousSignatureRaw := strings.TrimSpace(string(previousSignatureBytes))
	previousProfileLine := strings.SplitN(previousSignatureRaw, "|eff=", 2)[0]
	oldProfile, oldErr := parseProfile(previousProfileLine)
	if oldErr == nil && (oldProfile.Interface != profile.Interface || oldProfile.Preference != profile.Preference) {
		e.deleteOwnedFilters(ctx, oldProfile)
		e.cleanupLegacyFilters(ctx, oldProfile)
	}
	if _, err := e.run(ctx, "ip", "link", "show", "dev", profile.Interface); err != nil {
		setStatus("waiting", fmt.Sprintf("Hotspot interface %s is not active.", profile.Interface))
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

	nowKey, customQuotaActive, err := periodKeyForTime(profile, dt)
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
	} else if state.Status == "exhausted" && underQuota {
		state.Status = "active"
	}

	effBlocked, effDown, effUp, activeReason := effectivePolicyWithGroup(profile, rules, clientGroup, state.Status == "exhausted", dt)
	blocked = effBlocked
	signature := fmt.Sprintf("%s|eff=%t,%d,%d", profile.line(), effBlocked, effDown, effUp)
	signatureChanged := previousSignatureRaw != signature
	if signatureChanged {
		e.cleanupLegacyFilters(ctx, profile)
	}

	status.ActiveReason = activeReason
	status.EffectiveDownMbps = effDown
	status.EffectiveUpMbps = effUp

	up1, up2, down1, down2 := macMatches(profile.MAC)
	ingress, _ := e.run(ctx, "tc", "filter", "show", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference), "protocol", "ip")
	egress, _ := e.run(ctx, "tc", "filter", "show", "dev", profile.Interface, "egress", "pref", strconv.Itoa(profile.Preference), "protocol", "ip")

	if signatureChanged {
		// Read existing byte counters before removing the old filter during rate changes
		// (e.g. normal -> throttle) so traffic accounting is not lost.
		if filterOwned(ingress) && filterOwned(egress) && !strings.Contains(ingress, "drop/drop") && !strings.Contains(egress, "drop/drop") {
			if inNow, inOK := filterCounter(ctx, e, profile, "ingress", up1); inOK {
				state.Uploaded = saturatingAdd(state.Uploaded, counterDelta(inNow, state.PreviousUp))
			}
			if outNow, outOK := filterCounter(ctx, e, profile, "egress", down1); outOK {
				state.Downloaded = saturatingAdd(state.Downloaded, counterDelta(outNow, state.PreviousDown))
			}
			state.PreviousUp = 0
			state.PreviousDown = 0
			_ = atomicWrite(statePath, state.line()+"\n", 0600)
		}
		if filterOwned(ingress) {
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference))
		}
		if filterOwned(egress) {
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "egress", "pref", strconv.Itoa(profile.Preference))
		}
		ingress, egress = "", ""
	}

	if effBlocked {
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
		_, _ = e.syncClientIPv6TC(ctx, profile, true, 0, 0, false, signatureChanged)
		_ = atomicWrite(signaturePath, signature+"\n", 0600)
		setStatus("applied", "")
		return
	}

	htbShaped := e.htbShapedMACs != nil && e.htbShapedMACs[profile.MAC]
	egressRate := effDown
	if htbShaped {
		egressRate = 0 // Download is shaped by HTB; tc police only counts without double-policing.
	}
	if strings.Contains(ingress, "drop/drop") || strings.Contains(egress, "drop/drop") {
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference))
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "egress", "pref", strconv.Itoa(profile.Preference))
		ingress, egress = "", ""
	}

	if strings.TrimSpace(ingress) == "" && strings.TrimSpace(egress) == "" {
		if err := e.installRateFilter(ctx, "ingress", "src", profile, effUp); err != nil {
			setStatus("failed", fmt.Sprintf("Install upload filter: %v", err))
			return
		}
		if err := e.installRateFilter(ctx, "egress", "dst", profile, egressRate); err != nil {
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
	v6DeltaUp, v6DeltaDown := e.syncClientIPv6TC(ctx, profile, false, effDown, effUp, htbShaped, signatureChanged)
	state.Uploaded = saturatingAdd(state.Uploaded, saturatingAdd(counterDelta(inNow, state.PreviousUp), v6DeltaUp))
	state.Downloaded = saturatingAdd(state.Downloaded, saturatingAdd(counterDelta(outNow, state.PreviousDown), v6DeltaDown))
	state.PreviousUp = inNow
	state.PreviousDown = outNow
	used := maxInt64(0, state.Downloaded+state.Uploaded-state.PeriodBase)
	if profile.Quota > 0 && (profile.Period != "custom" || customQuotaActive) && e.alerts != nil {
		pct := (used * 100) / profile.Quota
		if pct >= 100 {
			e.alerts.EmitWithParams(
				"quota_100",
				"error",
				"Device Quota Exhausted",
				fmt.Sprintf("Device %s exhausted its %s quota (%d%%).", profile.MAC, profile.Period, pct),
				profile.MAC,
				fmt.Sprintf("quota_100:%s:%s", profile.MAC, nowKey),
				map[string]string{"mac": profile.MAC, "period": profile.Period, "pct": strconv.FormatInt(pct, 10)},
			)
		} else if pct >= 80 {
			e.alerts.EmitWithParams(
				"quota_80",
				"warn",
				"Device Quota Reached 80%",
				fmt.Sprintf("Device %s used %d%% of its %s quota.", profile.MAC, pct, profile.Period),
				profile.MAC,
				fmt.Sprintf("quota_80:%s:%s", profile.MAC, nowKey),
				map[string]string{"mac": profile.MAC, "period": profile.Period, "pct": strconv.FormatInt(pct, 10)},
			)
		}
	}
	if profile.Quota > 0 && used >= profile.Quota && (profile.Period != "custom" || customQuotaActive) {
		state.Status = "exhausted"
	} else {
		state.Status = "active"
	}
	if state.PeriodKey == "" {
		state.PeriodKey = nowKey
	}

	newBlocked, newDown, newUp, newReason := effectivePolicyWithGroup(profile, rules, clientGroup, state.Status == "exhausted", dt)
	blocked = newBlocked
	status.ActiveReason = newReason
	status.EffectiveDownMbps = newDown
	status.EffectiveUpMbps = newUp
	newSignature := fmt.Sprintf("%s|eff=%t,%d,%d", profile.line(), newBlocked, newDown, newUp)

	if newBlocked {
		state.PreviousUp = inNow
		state.PreviousDown = outNow
		if stateErr := atomicWrite(statePath, state.line()+"\n", 0600); stateErr != nil {
			logf("write state %s: %v", filepath.Base(statePath), stateErr)
			setStatus("failed", fmt.Sprintf("Write quota state: %v", stateErr))
			return
		}
		if err := e.installDropFilter(ctx, "ingress", profile, "src"); err != nil {
			setStatus("failed", fmt.Sprintf("Install upload quota block: %v", err))
			return
		}
		if err := e.installDropFilter(ctx, "egress", profile, "dst"); err != nil {
			setStatus("failed", fmt.Sprintf("Install download quota block: %v", err))
			return
		}
		_, _ = e.syncClientIPv6TC(ctx, profile, true, 0, 0, false, true)
		_ = atomicWrite(signaturePath, newSignature+"\n", 0600)
		setStatus("applied", "")
		return
	}

	if newDown != effDown || newUp != effUp {
		// Quota just exhausted and throttling kicked in: counters were already summed
		// above; reset prev values because the new filters start from 0.
		state.PreviousUp = 0
		state.PreviousDown = 0
		if stateErr := atomicWrite(statePath, state.line()+"\n", 0600); stateErr != nil {
			logf("write state %s: %v", filepath.Base(statePath), stateErr)
			setStatus("failed", fmt.Sprintf("Write quota state: %v", stateErr))
			return
		}
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference))
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "egress", "pref", strconv.Itoa(profile.Preference))
		if err := e.installRateFilter(ctx, "ingress", "src", profile, newUp); err != nil {
			setStatus("failed", fmt.Sprintf("Install throttled upload filter: %v", err))
			return
		}
		if err := e.installRateFilter(ctx, "egress", "dst", profile, func() int64 {
			if htbShaped {
				return 0
			}
			return newDown
		}()); err != nil {
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", strconv.Itoa(profile.Preference))
			setStatus("failed", fmt.Sprintf("Install throttled download filter: %v", err))
			return
		}
		_ = atomicWrite(signaturePath, newSignature+"\n", 0600)
		setStatus("applied", "")
		return
	}

	if stateErr := atomicWrite(statePath, state.line()+"\n", 0600); stateErr != nil {
		logf("write state %s: %v", filepath.Base(statePath), stateErr)
		setStatus("failed", fmt.Sprintf("Write quota state: %v", stateErr))
		return
	}
	_ = atomicWrite(signaturePath, newSignature+"\n", 0600)
	setStatus("applied", "")
	return
}

func filterOwned(output string) bool {
	lower := strings.ToLower(output)
	return strings.Contains(lower, "::52") || strings.Contains(lower, "handle 0x5052")
}

func (e *Engine) deleteOwnedFilters(ctx context.Context, profile Profile) {
	v6Pref := strconv.Itoa(ipv6PrefFor(profile.Preference))
	for _, direction := range []string{"ingress", "egress"} {
		output, _ := e.run(ctx, "tc", "filter", "show", "dev", profile.Interface, direction, "pref", strconv.Itoa(profile.Preference), "protocol", "ip")
		if filterOwned(output) {
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, direction, "pref", strconv.Itoa(profile.Preference))
		}
		output6, _ := e.run(ctx, "tc", "filter", "show", "dev", profile.Interface, direction, "pref", v6Pref, "protocol", "ipv6")
		if filterOwned(output6) {
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, direction, "pref", v6Pref)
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

func periodKeyForTime(profile Profile, dt deviceTime) (string, bool, error) {
	switch profile.Period {
	case "total":
		return "total", true, nil
	case "daily":
		return dt.Date, true, nil
	case "weekly":
		return dt.ISOWeek, true, nil
	case "monthly":
		return dt.YearMonth, true, nil
	case "custom":
		return customQuotaPeriodKey(profile.PeriodStartDate, profile.PeriodEndDate, dt.Date)
	}
	return "", false, fmt.Errorf("unsupported period %q", profile.Period)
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
	dir := filepath.Dir(path)
	tmpFile, err := os.CreateTemp(dir, "."+filepath.Base(path)+".*.tmp")
	if err != nil {
		return err
	}
	tmp := tmpFile.Name()
	cleanup := true
	defer func() {
		if cleanup {
			_ = os.Remove(tmp)
		}
	}()
	if _, err := tmpFile.WriteString(contents); err != nil {
		_ = tmpFile.Close()
		return err
	}
	if err := tmpFile.Chmod(mode); err != nil {
		_ = tmpFile.Close()
		return err
	}
	if err := tmpFile.Close(); err != nil {
		return err
	}
	if err := os.Rename(tmp, path); err != nil {
		return err
	}
	cleanup = false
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
