package main

import (
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"time"
)

const (
	hotspotConfigFile        = "hotspot.json"
	hotspotBootStateFile     = "hotspot_boot_state.json"
	hotspotLockFile          = "hotspot.lock"
	defaultHotspotBootDelay  = 8
	maxHotspotBootDelay      = 120
	defaultBootIDPath        = "/proc/sys/kernel/random/boot_id"
	tetherHelperTimeout      = 12 * time.Second
	bootCompletedMaxPolls    = 60
	hotspotStartVerifyPolls  = 6
	hotspotToggleVerifyPolls = 5
)

var defaultHotspotBootBackoffs = []time.Duration{
	0,
	5 * time.Second,
	10 * time.Second,
	15 * time.Second,
	20 * time.Second,
}

// HotspotBootConfig is persisted at /data/adb/pocket-router/hotspot.json (mode 0600)
// so Core-only hotspot settings remain isolated from the Android app's network.json writes.
type HotspotBootConfig struct {
	AutoStartOnBoot bool `json:"autoStartOnBoot"`
	DelaySeconds    int  `json:"delaySeconds"`
}

// HotspotBootState tracks the once-per-boot hotspot auto-start outcome.
type HotspotBootState struct {
	BootID          string `json:"bootId"`
	Done            bool   `json:"done"`
	Result          string `json:"result,omitempty"` // "started" | "already_on" | "failed" | "enabled_post_boot" | "manual_stop"
	Attempts        int    `json:"attempts,omitempty"`
	Interface       string `json:"interface,omitempty"`
	LastError       string `json:"lastError,omitempty"`
	TimestampMillis int64  `json:"timestampMillis,omitempty"`
}

// HotspotBootSnapshot combines persisted config, helper availability, and last boot outcome.
type HotspotBootSnapshot struct {
	AutoStartOnBoot bool              `json:"autoStartOnBoot"`
	DelaySeconds    int               `json:"delaySeconds"`
	HelperAvailable bool              `json:"helperAvailable"`
	LastBoot        *HotspotBootState `json:"lastBoot,omitempty"`
}

// HotspotBootConfigRequest allows partial updates to hotspot.json.
type HotspotBootConfigRequest struct {
	AutoStartOnBoot *bool `json:"autoStartOnBoot,omitempty"`
	DelaySeconds    *int  `json:"delaySeconds,omitempty"`
}

func defaultHotspotBootConfig() HotspotBootConfig {
	return HotspotBootConfig{
		AutoStartOnBoot: false,
		DelaySeconds:    defaultHotspotBootDelay,
	}
}

func normalizeHotspotBootConfig(cfg HotspotBootConfig) HotspotBootConfig {
	if cfg.DelaySeconds < 0 {
		cfg.DelaySeconds = 0
	} else if cfg.DelaySeconds > maxHotspotBootDelay {
		cfg.DelaySeconds = maxHotspotBootDelay
	}
	return cfg
}

func hotspotConfigPath(base string) string {
	return filepath.Join(base, hotspotConfigFile)
}

func hotspotBootStatePath(base string) string {
	return filepath.Join(base, hotspotBootStateFile)
}

// withHotspotStoreLock serializes hotspot.json and hotspot_boot_state.json
// read-modify-write sequences both across goroutines (sharedStoreMu) and across
// separate processes (flock on hotspot.lock, e.g. daemon vs offline CLI fallback).
func withHotspotStoreLock(base string, fn func() error) error {
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()

	if err := os.MkdirAll(base, 0700); err != nil {
		return err
	}
	lockPath := filepath.Join(base, hotspotLockFile)
	f, err := os.OpenFile(lockPath, os.O_CREATE|os.O_RDWR, 0600)
	if err != nil {
		return err
	}
	defer f.Close()
	_ = f.Chmod(0600)
	if err := syscall.Flock(int(f.Fd()), syscall.LOCK_EX); err != nil {
		return err
	}
	defer func() { _ = syscall.Flock(int(f.Fd()), syscall.LOCK_UN) }()
	return fn()
}

func loadHotspotBootConfigUnlocked(base string) HotspotBootConfig {
	data, err := os.ReadFile(hotspotConfigPath(base))
	if err != nil {
		return defaultHotspotBootConfig()
	}
	cfg := defaultHotspotBootConfig()
	if err := json.Unmarshal(data, &cfg); err != nil {
		return defaultHotspotBootConfig()
	}
	return normalizeHotspotBootConfig(cfg)
}

func writeHotspotBootConfigUnlocked(base string, cfg HotspotBootConfig) error {
	cfg = normalizeHotspotBootConfig(cfg)
	data, err := json.MarshalIndent(cfg, "", "  ")
	if err != nil {
		return err
	}
	return atomicWrite(hotspotConfigPath(base), string(data)+"\n", 0600)
}

func loadHotspotBootStateUnlocked(base string) *HotspotBootState {
	data, err := os.ReadFile(hotspotBootStatePath(base))
	if err != nil {
		return nil
	}
	var st HotspotBootState
	if err := json.Unmarshal(data, &st); err != nil {
		return nil
	}
	if st.BootID == "" && st.Result == "" {
		return nil
	}
	return &st
}

func writeHotspotBootStateUnlocked(base string, st HotspotBootState) error {
	if st.TimestampMillis == 0 {
		st.TimestampMillis = time.Now().UnixMilli()
	}
	data, err := json.MarshalIndent(st, "", "  ")
	if err != nil {
		return err
	}
	return atomicWrite(hotspotBootStatePath(base), string(data)+"\n", 0600)
}

func loadHotspotBootConfig(base string) HotspotBootConfig {
	var cfg HotspotBootConfig
	if err := withHotspotStoreLock(base, func() error {
		cfg = loadHotspotBootConfigUnlocked(base)
		return nil
	}); err != nil {
		return loadHotspotBootConfigUnlocked(base)
	}
	return cfg
}

func writeHotspotBootConfig(base string, cfg HotspotBootConfig) error {
	return withHotspotStoreLock(base, func() error {
		return writeHotspotBootConfigUnlocked(base, cfg)
	})
}

func loadHotspotBootState(base string) *HotspotBootState {
	var st *HotspotBootState
	if err := withHotspotStoreLock(base, func() error {
		st = loadHotspotBootStateUnlocked(base)
		return nil
	}); err != nil {
		return loadHotspotBootStateUnlocked(base)
	}
	return st
}

func writeHotspotBootState(base string, st HotspotBootState) error {
	return withHotspotStoreLock(base, func() error {
		return writeHotspotBootStateUnlocked(base, st)
	})
}

func readBootIDAt(path string) string {
	if strings.TrimSpace(path) == "" {
		path = defaultBootIDPath
	}
	data, err := os.ReadFile(path)
	if err != nil {
		return ""
	}
	return strings.TrimSpace(string(data))
}

func tetherHelperPath(moduleDir string) string {
	return filepath.Join(moduleDir, "bin", "pocket_tether.dex")
}

func hotspotHelperExists(moduleDir string) bool {
	if strings.TrimSpace(moduleDir) == "" {
		return false
	}
	st, err := os.Stat(tetherHelperPath(moduleDir))
	return err == nil && st.Mode().IsRegular() && st.Size() > 0
}

// markEnabledPostBootLocked persists the same-boot guard while the caller holds
// withHotspotStoreLock. It returns an error when boot_id is unavailable or the
// marker cannot be persisted so enable callers never commit an unguarded config.
func markEnabledPostBootLocked(base, bootIDPath string) error {
	bootID := readBootIDAt(bootIDPath)
	if bootID == "" {
		return fmt.Errorf("cannot read kernel boot_id")
	}
	cur := loadHotspotBootStateUnlocked(base)
	if cur != nil && cur.BootID == bootID && cur.Done {
		return nil
	}
	return writeHotspotBootStateUnlocked(base, HotspotBootState{
		BootID:          bootID,
		Done:            true,
		Result:          "enabled_post_boot",
		TimestampMillis: time.Now().UnixMilli(),
	})
}

// updateHotspotBootConfigOffline atomically merges a partial request under the
// cross-process flock, persisting the same-boot guard before enabling auto-start.
func updateHotspotBootConfigOffline(base, module, bootIDPath string, req HotspotBootConfigRequest) (HotspotBootSnapshot, error) {
	var savedCfg HotspotBootConfig
	var savedState *HotspotBootState
	err := withHotspotStoreLock(base, func() error {
		cfg := loadHotspotBootConfigUnlocked(base)
		enabling := false
		if req.AutoStartOnBoot != nil {
			enabling = *req.AutoStartOnBoot
			cfg.AutoStartOnBoot = *req.AutoStartOnBoot
		}
		if req.DelaySeconds != nil {
			cfg.DelaySeconds = *req.DelaySeconds
		}
		cfg = normalizeHotspotBootConfig(cfg)
		if enabling && cfg.AutoStartOnBoot {
			if err := markEnabledPostBootLocked(base, bootIDPath); err != nil {
				return fmt.Errorf("persist same-boot guard: %w", err)
			}
		}
		if err := writeHotspotBootConfigUnlocked(base, cfg); err != nil {
			return err
		}
		savedCfg = cfg
		savedState = loadHotspotBootStateUnlocked(base)
		return nil
	})
	if err != nil {
		return HotspotBootSnapshot{
			AutoStartOnBoot: savedCfg.AutoStartOnBoot,
			DelaySeconds:    savedCfg.DelaySeconds,
			HelperAvailable: hotspotHelperExists(module),
			LastBoot:        savedState,
		}, err
	}
	return HotspotBootSnapshot{
		AutoStartOnBoot: savedCfg.AutoStartOnBoot,
		DelaySeconds:    savedCfg.DelaySeconds,
		HelperAvailable: hotspotHelperExists(module),
		LastBoot:        savedState,
	}, nil
}

func isWifiHotspotIface(name string) bool {
	lower := strings.ToLower(strings.TrimSpace(name))
	if lower == "" {
		return false
	}
	for _, reject := range []string{"rndis", "usb", "ncm", "bt-pan", "bnep", "eth"} {
		if strings.HasPrefix(lower, reject) {
			return false
		}
	}
	for _, prefix := range []string{"ap", "wlan", "swlan", "softap", "sap"} {
		if strings.HasPrefix(lower, prefix) {
			return true
		}
	}
	return false
}

// discoverWifiHotspotState distinguishes observation errors (dumpsys failures)
// from a confirmed inactive Wi-Fi hotspot, and ignores non-Wi-Fi tethers (USB/BT).
func (e *Engine) discoverWifiHotspotState(ctx context.Context) (string, string, error) {
	output, err := e.run(ctx, "dumpsys", "tethering")
	if err != nil {
		return "", "", err
	}
	matches := tetheredInterfacePattern.FindAllStringSubmatch(output, -1)
	for _, m := range matches {
		if len(m) != 2 {
			continue
		}
		iface := m[1]
		if !ifacePattern.MatchString(iface) || !isWifiHotspotIface(iface) {
			continue
		}
		if _, linkErr := e.run(ctx, "ip", "link", "show", "dev", iface); linkErr != nil {
			continue
		}
		return iface, output, nil
	}
	return "", output, nil
}

func (e *Engine) readBootID() string {
	return readBootIDAt(e.bootIDPath)
}

func (e *Engine) hotspotHelperAvailable() bool {
	return hotspotHelperExists(e.module)
}

func (e *Engine) hotspotBootSnapshot() HotspotBootSnapshot {
	cfg := loadHotspotBootConfig(e.base)
	return HotspotBootSnapshot{
		AutoStartOnBoot: cfg.AutoStartOnBoot,
		DelaySeconds:    cfg.DelaySeconds,
		HelperAvailable: e.hotspotHelperAvailable(),
		LastBoot:        loadHotspotBootState(e.base),
	}
}

func (e *Engine) cancelBootHotspot() {
	e.hotspotBootCancelMu.Lock()
	cancel := e.hotspotBootCancel
	e.hotspotBootCancelMu.Unlock()
	if cancel != nil {
		cancel()
	}
}

func (e *Engine) recordManualHotspotStop() {
	e.cancelBootHotspot()
	bootID := e.readBootID()
	if bootID == "" {
		return
	}
	if err := writeHotspotBootState(e.base, HotspotBootState{
		BootID:          bootID,
		Done:            true,
		Result:          "manual_stop",
		TimestampMillis: time.Now().UnixMilli(),
	}); err != nil {
		logf("hotspot manual stop marker write failed: %v", err)
	}
}

func (e *Engine) updateHotspotBootConfig(req HotspotBootConfigRequest, source, lang string) (HotspotBootSnapshot, error) {
	snap, err := updateHotspotBootConfigOffline(e.base, e.module, e.bootIDPath, req)
	if err != nil {
		return snap, err
	}
	if !snap.AutoStartOnBoot {
		e.cancelBootHotspot()
	}
	action := trMsg(lang, "Hotspot boot auto-start", "Hotspot açılışta başlatma", "热点开机自启")
	var detail string
	if snap.AutoStartOnBoot {
		detail = trMsg(
			lang,
			fmt.Sprintf("Enabled (delay %ds)", snap.DelaySeconds),
			fmt.Sprintf("Etkinleştirildi (gecikme %d sn)", snap.DelaySeconds),
			fmt.Sprintf("已启用（延迟 %d 秒）", snap.DelaySeconds),
		)
	} else {
		detail = trMsg(lang, "Disabled", "Devre dışı bırakıldı", "已停用")
	}
	e.recordAudit(source, action, detail, true)
	if e.webPanel != nil {
		e.webPanel.BumpMutation()
	}
	return snap, nil
}

func (e *Engine) saveHotspotBootConfig(cfg HotspotBootConfig, source, lang string) (HotspotBootSnapshot, error) {
	en := cfg.AutoStartOnBoot
	delay := cfg.DelaySeconds
	return e.updateHotspotBootConfig(HotspotBootConfigRequest{
		AutoStartOnBoot: &en,
		DelaySeconds:    &delay,
	}, source, lang)
}

func (e *Engine) execTetherHelper(ctx context.Context, action string) error {
	dexPath := tetherHelperPath(e.module)
	st, err := os.Stat(dexPath)
	if err != nil || !st.Mode().IsRegular() || st.Size() == 0 {
		return fmt.Errorf("pocket_tether.dex missing at %s", dexPath)
	}
	appProc := "/system/bin/app_process64"
	if _, err := os.Stat(appProc); err != nil {
		appProc = "/system/bin/app_process"
		if _, err2 := os.Stat(appProc); err2 != nil {
			return fmt.Errorf("app_process binary not found")
		}
	}

	hCtx, cancel := context.WithTimeout(ctx, tetherHelperTimeout)
	defer cancel()

	cmd := exec.CommandContext(hCtx, appProc, "/system/bin", "PocketTether", action)
	env := make([]string, 0, len(os.Environ())+1)
	for _, entry := range os.Environ() {
		if strings.HasPrefix(entry, "CLASSPATH=") {
			continue
		}
		env = append(env, entry)
	}
	env = append(env, "CLASSPATH="+dexPath)
	cmd.Env = env

	out, err := cmd.CombinedOutput()
	lines := strings.Split(strings.TrimSpace(string(out)), "\n")
	lastLine := ""
	for i := len(lines) - 1; i >= 0; i-- {
		if s := strings.TrimSpace(lines[i]); s != "" {
			lastLine = s
			break
		}
	}
	if err != nil {
		if lastLine != "" {
			return fmt.Errorf("tether helper %s failed: %s (%v)", action, lastLine, err)
		}
		return fmt.Errorf("tether helper %s failed: %w", action, err)
	}
	if lastLine != "OK" {
		if lastLine == "" {
			lastLine = "empty output"
		}
		return fmt.Errorf("tether helper %s returned %s", action, lastLine)
	}
	return nil
}

func (e *Engine) controlHotspotTethering(ctx context.Context, action string) error {
	if action != "start" && action != "stop" {
		return fmt.Errorf("invalid hotspot action %q", action)
	}
	e.hotspotCtrlMu.Lock()
	defer e.hotspotCtrlMu.Unlock()
	if e.runTetherHelperFn != nil {
		return e.runTetherHelperFn(ctx, action)
	}
	return e.execTetherHelper(ctx, action)
}

func (e *Engine) controlHotspotTetheringIfGen(ctx context.Context, action string, gen uint64) (bool, error) {
	if action != "start" && action != "stop" {
		return false, fmt.Errorf("invalid hotspot action %q", action)
	}
	e.hotspotCtrlMu.Lock()
	defer e.hotspotCtrlMu.Unlock()
	if e.hotspotToggleGen.Load() != gen {
		return false, nil
	}
	if e.runTetherHelperFn != nil {
		return true, e.runTetherHelperFn(ctx, action)
	}
	return true, e.execTetherHelper(ctx, action)
}

func (e *Engine) bootAutoStartAllowed(bootID string) bool {
	if bootID == "" {
		return false
	}
	allowed := false
	err := withHotspotStoreLock(e.base, func() error {
		cfg := loadHotspotBootConfigUnlocked(e.base)
		if !cfg.AutoStartOnBoot {
			return nil
		}
		st := loadHotspotBootStateUnlocked(e.base)
		if st != nil && st.BootID == bootID && st.Done {
			return nil
		}
		allowed = true
		return nil
	})
	if err != nil {
		logf("hotspot boot allowance check failed: %v", err)
		return false
	}
	return allowed
}

// controlHotspotBootStart checks auto-start eligibility and current-boot Done
// markers under hotspotCtrlMu immediately before executing the helper so a
// concurrent disable or manual stop cannot be raced by a pending boot worker.
func (e *Engine) controlHotspotBootStart(ctx context.Context, bootID string) (bool, error) {
	e.hotspotCtrlMu.Lock()
	defer e.hotspotCtrlMu.Unlock()
	if ctx.Err() != nil || !e.bootAutoStartAllowed(bootID) {
		return false, nil
	}
	if e.runTetherHelperFn != nil {
		return true, e.runTetherHelperFn(ctx, "start")
	}
	return true, e.execTetherHelper(ctx, "start")
}

// waitHotspotState polls Wi-Fi hotspot state via discoverWifiHotspotState.
// An observation error is never treated as a confirmed inactive hotspot.
func (e *Engine) waitHotspotState(ctx context.Context, wantActive bool, polls int) (string, bool, error) {
	if polls < 1 {
		polls = 1
	}
	interval := e.hotspotVerifyPollInterval
	if interval <= 0 {
		interval = time.Second
	}
	var lastErr error
	var lastIface string
	for i := 0; i < polls; i++ {
		iface, _, obsErr := e.discoverWifiHotspotState(ctx)
		if obsErr == nil {
			lastErr = nil
			lastIface = iface
			if (iface != "") == wantActive {
				return iface, true, nil
			}
		} else {
			lastErr = obsErr
		}
		if i+1 < polls && !waitCtxOrDuration(ctx, interval) {
			break
		}
	}
	return lastIface, false, lastErr
}

// executeHotspotToggle handles manual start/stop/restart requests consistently
// for both the loopback control API and the Web Panel API.
func (e *Engine) executeHotspotToggle(ctx context.Context, rawAction, source, lang string) (int, map[string]any) {
	action := strings.ToLower(strings.TrimSpace(rawAction))
	if action != "start" && action != "stop" && action != "restart" {
		return http.StatusBadRequest, map[string]any{
			"ok":    false,
			"error": trMsg(lang, "Invalid action (use start, stop, or restart).", "Geçersiz işlem (start, stop veya restart kullanın).", "操作无效（请使用 start、stop 或 restart）。"),
		}
	}
	gen := e.hotspotToggleGen.Add(1)

	invalidatePanelCaches := func() {
		if e.webPanel != nil {
			e.webPanel.InvalidateScanCache()
			e.webPanel.rateMu.Lock()
			e.webPanel.lastHSInfoAt = time.Time{}
			e.webPanel.rateMu.Unlock()
			e.webPanel.BumpMutation()
		}
	}

	if action == "restart" {
		// Detach from the HTTP request context and give the start leg its own
		// fresh timeout budget so stalled status reads after stop cannot prevent
		// the recovery start from running.
		stopTimeout := e.hotspotRestartStopTimeout
		if stopTimeout <= 0 {
			stopTimeout = 10 * time.Second
		}
		stopCtx, stopCancel := context.WithTimeout(context.Background(), stopTimeout)
		defer stopCancel()

		stopped, stopErr := e.controlHotspotTetheringIfGen(stopCtx, "stop", gen)
		if !stopped {
			e.recordAudit(source, "Hotspot restart", "Restart aborted: superseded by newer request.", false)
			invalidatePanelCaches()
			return http.StatusConflict, map[string]any{
				"ok":         false,
				"superseded": true,
				"action":     action,
				"error":      trMsg(lang, "Hotspot restart was superseded by a newer action.", "Hotspot yeniden başlatma daha yeni bir işlemle iptal edildi.", "热点重启已被更新的操作取代。"),
			}
		}
		_, wentDown, _ := e.waitHotspotState(stopCtx, false, hotspotToggleVerifyPolls)

		startTimeout := e.hotspotRestartStartTimeout
		if startTimeout <= 0 {
			startTimeout = 15 * time.Second
		}
		startCtx, startCancel := context.WithTimeout(context.Background(), startTimeout)
		defer startCancel()

		if e.hotspotToggleGen.Load() == gen {
			waitCtxOrDuration(startCtx, 450*time.Millisecond)
		}

		started, err := e.controlHotspotTetheringIfGen(startCtx, "start", gen)
		if !started {
			e.recordAudit(source, "Hotspot restart", "Restart aborted: superseded by newer request.", false)
			invalidatePanelCaches()
			return http.StatusConflict, map[string]any{
				"ok":         false,
				"superseded": true,
				"action":     action,
				"error":      trMsg(lang, "Hotspot restart was superseded by a newer action.", "Hotspot yeniden başlatma daha yeni bir işlemle iptal edildi.", "热点重启已被更新的操作取代。"),
			}
		}
		if err != nil {
			e.recordAudit(source, "Hotspot restart", err.Error(), false)
			invalidatePanelCaches()
			e.triggerAsyncReconcile(10 * time.Second)
			return http.StatusInternalServerError, map[string]any{
				"ok":     false,
				"action": action,
				"error":  err.Error(),
			}
		}
		hsIf, reached, _ := e.waitHotspotState(startCtx, true, hotspotToggleVerifyPolls)
		active := hsIf != ""
		invalidatePanelCaches()
		e.triggerAsyncReconcile(10 * time.Second)
		if stopErr != nil && !wentDown {
			errMsg := fmt.Sprintf("stop failed before restart: %v", stopErr)
			e.recordAudit(source, "Hotspot restart", errMsg, false)
			return http.StatusInternalServerError, map[string]any{
				"ok":        false,
				"verified":  false,
				"action":    action,
				"active":    active,
				"interface": hsIf,
				"error":     errMsg,
			}
		}
		if reached && active {
			msg := trMsg(lang, "Hotspot restarted.", "Hotspot yeniden başlatıldı.", "热点已重启。")
			if !wentDown {
				msg = trMsg(lang, "Restart requested; hotspot is active (stop could not be verified).", "Yeniden başlatma istendi; hotspot etkin (durdurma doğrulanamadı).", "已请求重启；热点处于活动状态（无法验证停止阶段）。")
			}
			e.recordAudit(source, "Hotspot restart", msg, true)
			return http.StatusOK, map[string]any{
				"ok":        true,
				"verified":  wentDown,
				"action":    action,
				"active":    true,
				"interface": hsIf,
				"message":   msg,
			}
		}
		msg := trMsg(lang, "Restart requested; hotspot is coming back up.", "Yeniden başlatma istendi; hotspot tekrar açılıyor.", "已请求重启，热点正在重新开启。")
		e.recordAudit(source, "Hotspot restart", msg, true)
		return http.StatusOK, map[string]any{
			"ok":        true,
			"verified":  false,
			"pending":   true,
			"action":    action,
			"active":    false,
			"interface": "",
			"message":   msg,
		}
	}

	if err := e.controlHotspotTethering(ctx, action); err != nil {
		e.recordAudit(source, "Hotspot "+action, err.Error(), false)
		return http.StatusInternalServerError, map[string]any{
			"ok":     false,
			"action": action,
			"error":  err.Error(),
		}
	}

	wantActive := action == "start"
	hsIf, reached, obsErr := e.waitHotspotState(ctx, wantActive, hotspotToggleVerifyPolls)
	active := hsIf != ""

	invalidatePanelCaches()
	e.triggerAsyncReconcile(10 * time.Second)

	if action == "start" {
		if reached && active {
			msg := trMsg(lang, "Hotspot started.", "Hotspot başlatıldı.", "热点已启动。")
			e.recordAudit(source, "Hotspot start", msg, true)
			return http.StatusOK, map[string]any{
				"ok":        true,
				"verified":  true,
				"action":    action,
				"active":    true,
				"interface": hsIf,
				"message":   msg,
			}
		}
		msg := trMsg(lang, "Start requested; hotspot is still coming up.", "Başlatma istendi; hotspot henüz açılıyor.", "已请求启动，热点正在开启。")
		e.recordAudit(source, "Hotspot start", msg, true)
		return http.StatusOK, map[string]any{
			"ok":        true,
			"verified":  false,
			"pending":   true,
			"action":    action,
			"active":    false,
			"interface": "",
			"message":   msg,
		}
	}

	if reached && !active {
		e.recordManualHotspotStop()
		msg := trMsg(lang, "Hotspot stopped.", "Hotspot durduruldu.", "热点已停止。")
		e.recordAudit(source, "Hotspot stop", msg, true)
		return http.StatusOK, map[string]any{
			"ok":        true,
			"verified":  true,
			"action":    action,
			"active":    false,
			"interface": "",
			"message":   msg,
		}
	}

	var errMsg string
	if obsErr != nil {
		errMsg = trMsg(lang, "Stop requested, but hotspot state could not be verified.", "Durdurma istendi ancak hotspot durumu doğrulanamadı.", "已请求停止，但无法验证热点状态。")
	} else {
		errMsg = trMsg(lang, "Stop requested, but hotspot is still active.", "Durdurma istendi ancak hotspot hâlâ açık.", "已请求停止，但热点仍处于开启状态。")
	}
	e.recordAudit(source, "Hotspot stop", errMsg, false)
	return http.StatusGatewayTimeout, map[string]any{
		"ok":        false,
		"verified":  false,
		"action":    action,
		"active":    active,
		"interface": hsIf,
		"error":     errMsg,
	}
}

func waitCtxOrDuration(ctx context.Context, d time.Duration) bool {
	if d <= 0 {
		return ctx.Err() == nil
	}
	timer := time.NewTimer(d)
	defer timer.Stop()
	select {
	case <-ctx.Done():
		return false
	case <-timer.C:
		return true
	}
}

func (e *Engine) persistBootOutcome(st HotspotBootState) {
	if err := writeHotspotBootState(e.base, st); err != nil {
		logf("hotspot boot state write failed (%s): %v", st.Result, err)
	}
}

func (e *Engine) runBootHotspotAutoStart(parentCtx context.Context) {
	ctx, cancel := context.WithCancel(parentCtx)
	e.hotspotBootCancelMu.Lock()
	e.hotspotBootCancel = cancel
	e.hotspotBootCancelMu.Unlock()
	defer func() {
		cancel()
		e.hotspotBootCancelMu.Lock()
		e.hotspotBootCancel = nil
		e.hotspotBootCancelMu.Unlock()
	}()

	cfg := loadHotspotBootConfig(e.base)
	if !cfg.AutoStartOnBoot {
		return
	}
	bootID := e.readBootID()
	if bootID == "" || !e.bootAutoStartAllowed(bootID) {
		return
	}

	pollInterval := e.hotspotBootPollInterval
	if pollInterval <= 0 {
		pollInterval = 2 * time.Second
	}
	bootCompleted := false
	for i := 0; i < bootCompletedMaxPolls; i++ {
		out, err := e.run(ctx, "/system/bin/getprop", "sys.boot_completed")
		if err == nil && strings.TrimSpace(out) == "1" {
			bootCompleted = true
			break
		}
		if !waitCtxOrDuration(ctx, pollInterval) {
			return
		}
	}
	if !bootCompleted {
		logf("hotspot boot auto-start skipped: sys.boot_completed did not reach 1")
		return
	}

	if cfg.DelaySeconds > 0 {
		if !waitCtxOrDuration(ctx, time.Duration(cfg.DelaySeconds)*time.Second) {
			return
		}
	}

	if !e.bootAutoStartAllowed(bootID) {
		return
	}
	if iface, _, obsErr := e.discoverWifiHotspotState(ctx); obsErr == nil && iface != "" {
		e.persistBootOutcome(HotspotBootState{
			BootID:          bootID,
			Done:            true,
			Result:          "already_on",
			Interface:       iface,
			TimestampMillis: time.Now().UnixMilli(),
		})
		if e.webPanel != nil {
			e.webPanel.BumpMutation()
		}
		return
	}

	backoffs := e.hotspotBootBackoffs
	if len(backoffs) == 0 {
		backoffs = defaultHotspotBootBackoffs
	}

	lastErr := ""
	attempts := 0
	for i, delay := range backoffs {
		if delay > 0 && !waitCtxOrDuration(ctx, delay) {
			return
		}
		if !e.bootAutoStartAllowed(bootID) {
			return
		}
		if iface, _, obsErr := e.discoverWifiHotspotState(ctx); obsErr == nil && iface != "" {
			e.persistBootOutcome(HotspotBootState{
				BootID:          bootID,
				Done:            true,
				Result:          "already_on",
				Attempts:        attempts,
				Interface:       iface,
				TimestampMillis: time.Now().UnixMilli(),
			})
			if e.webPanel != nil {
				e.webPanel.BumpMutation()
			}
			return
		}

		attempts = i + 1
		started, err := e.controlHotspotBootStart(ctx, bootID)
		if !started {
			return
		}
		if err != nil {
			lastErr = err.Error()
			logf("hotspot boot auto-start attempt %d/%d failed: %v", attempts, len(backoffs), err)
			continue
		}

		iface, ok, obsErr := e.waitHotspotState(ctx, true, hotspotStartVerifyPolls)
		if ok && iface != "" {
			e.persistBootOutcome(HotspotBootState{
				BootID:          bootID,
				Done:            true,
				Result:          "started",
				Attempts:        attempts,
				Interface:       iface,
				TimestampMillis: time.Now().UnixMilli(),
			})
			e.recordAudit("Core", "Auto-start hotspot", fmt.Sprintf("Hotspot started on boot (%s)", iface), true)
			if e.webPanel != nil {
				e.webPanel.InvalidateScanCache()
				e.webPanel.BumpMutation()
			}
			e.triggerAsyncReconcile(10 * time.Second)
			return
		}
		if obsErr != nil {
			lastErr = "hotspot state observation failed: " + obsErr.Error()
		} else {
			lastErr = "Wi-Fi hotspot interface did not come up after start"
		}
		logf("hotspot boot auto-start attempt %d/%d: %s", attempts, len(backoffs), lastErr)
	}

	if ctx.Err() != nil || !e.bootAutoStartAllowed(bootID) {
		return
	}
	if lastErr == "" {
		lastErr = "unknown error"
	}
	e.persistBootOutcome(HotspotBootState{
		BootID:          bootID,
		Done:            true,
		Result:          "failed",
		Attempts:        attempts,
		LastError:       lastErr,
		TimestampMillis: time.Now().UnixMilli(),
	})
	logf("hotspot boot auto-start failed after %d attempts: %s", attempts, lastErr)
	e.recordAudit("Core", "Auto-start hotspot", fmt.Sprintf("Failed after %d attempts: %s", attempts, lastErr), false)
	if e.webPanel != nil {
		e.webPanel.BumpMutation()
	}
}
