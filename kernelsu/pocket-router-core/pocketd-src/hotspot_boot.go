package main

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"time"
)

const (
	hotspotConfigFile        = "hotspot.json"
	hotspotBootStateFile     = "hotspot_boot_state.json"
	defaultHotspotBootDelay  = 8
	maxHotspotBootDelay      = 120
	defaultBootIDPath        = "/proc/sys/kernel/random/boot_id"
	tetherHelperTimeout      = 15 * time.Second
	bootCompletedMaxPolls    = 60
	hotspotStartVerifyPolls  = 6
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
	Result          string `json:"result,omitempty"` // "started" | "already_on" | "failed" | "enabled_post_boot"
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

func loadHotspotBootConfig(base string) HotspotBootConfig {
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	return loadHotspotBootConfigUnlocked(base)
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

func writeHotspotBootConfig(base string, cfg HotspotBootConfig) error {
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	return writeHotspotBootConfigUnlocked(base, cfg)
}

func writeHotspotBootConfigUnlocked(base string, cfg HotspotBootConfig) error {
	cfg = normalizeHotspotBootConfig(cfg)
	data, err := json.MarshalIndent(cfg, "", "  ")
	if err != nil {
		return err
	}
	return atomicWrite(hotspotConfigPath(base), string(data)+"\n", 0600)
}

func loadHotspotBootState(base string) *HotspotBootState {
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	return loadHotspotBootStateUnlocked(base)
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

func writeHotspotBootState(base string, st HotspotBootState) error {
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	return writeHotspotBootStateUnlocked(base, st)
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

func markEnabledPostBootIfNeeded(base, bootIDPath string) {
	bootID := readBootIDAt(bootIDPath)
	if bootID == "" {
		return
	}
	sharedStoreMu.Lock()
	defer sharedStoreMu.Unlock()
	cur := loadHotspotBootStateUnlocked(base)
	if cur != nil && cur.BootID == bootID && cur.Done {
		return
	}
	_ = writeHotspotBootStateUnlocked(base, HotspotBootState{
		BootID:          bootID,
		Done:            true,
		Result:          "enabled_post_boot",
		TimestampMillis: time.Now().UnixMilli(),
	})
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

func (e *Engine) saveHotspotBootConfig(cfg HotspotBootConfig, source, lang string) (HotspotBootSnapshot, error) {
	norm := normalizeHotspotBootConfig(cfg)
	if err := writeHotspotBootConfig(e.base, norm); err != nil {
		return e.hotspotBootSnapshot(), err
	}
	if norm.AutoStartOnBoot {
		markEnabledPostBootIfNeeded(e.base, e.bootIDPath)
	}
	action := trMsg(lang, "Hotspot boot auto-start", "Hotspot açılışta başlatma", "热点开机自启")
	var detail string
	if norm.AutoStartOnBoot {
		detail = trMsg(
			lang,
			fmt.Sprintf("Enabled (delay %ds)", norm.DelaySeconds),
			fmt.Sprintf("Etkinleştirildi (gecikme %d sn)", norm.DelaySeconds),
			fmt.Sprintf("已启用（延迟 %d 秒）", norm.DelaySeconds),
		)
	} else {
		detail = trMsg(lang, "Disabled", "Devre dışı bırakıldı", "已停用")
	}
	e.recordAudit(source, action, detail, true)
	if e.webPanel != nil {
		e.webPanel.BumpMutation()
	}
	return e.hotspotBootSnapshot(), nil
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

func (e *Engine) waitHotspotState(ctx context.Context, wantActive bool, polls int) (string, bool) {
	if polls < 1 {
		polls = 1
	}
	interval := e.hotspotVerifyPollInterval
	if interval <= 0 {
		interval = time.Second
	}
	for i := 0; i < polls; i++ {
		iface, _ := e.discoverHotspotState(ctx)
		active := iface != ""
		if active == wantActive {
			return iface, true
		}
		if i+1 < polls && !waitCtxOrDuration(ctx, interval) {
			return iface, false
		}
	}
	iface, _ := e.discoverHotspotState(ctx)
	return iface, (iface != "") == wantActive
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

func (e *Engine) runBootHotspotAutoStart(ctx context.Context) {
	cfg := loadHotspotBootConfig(e.base)
	if !cfg.AutoStartOnBoot {
		return
	}
	bootID := e.readBootID()
	if bootID == "" {
		return
	}
	if prev := loadHotspotBootState(e.base); prev != nil && prev.BootID == bootID && prev.Done {
		return
	}

	pollInterval := e.hotspotBootPollInterval
	if pollInterval <= 0 {
		pollInterval = 2 * time.Second
	}
	for i := 0; i < bootCompletedMaxPolls; i++ {
		out, err := e.run(ctx, "/system/bin/getprop", "sys.boot_completed")
		if err == nil && strings.TrimSpace(out) == "1" {
			break
		}
		if !waitCtxOrDuration(ctx, pollInterval) {
			return
		}
	}

	if cfg.DelaySeconds > 0 {
		if !waitCtxOrDuration(ctx, time.Duration(cfg.DelaySeconds)*time.Second) {
			return
		}
	}

	if !loadHotspotBootConfig(e.base).AutoStartOnBoot {
		return
	}
	if iface, _ := e.discoverHotspotState(ctx); iface != "" {
		_ = writeHotspotBootState(e.base, HotspotBootState{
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
		if !loadHotspotBootConfig(e.base).AutoStartOnBoot {
			return
		}
		if iface, _ := e.discoverHotspotState(ctx); iface != "" {
			_ = writeHotspotBootState(e.base, HotspotBootState{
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
		if err := e.controlHotspotTethering(ctx, "start"); err != nil {
			lastErr = err.Error()
			logf("hotspot boot auto-start attempt %d/%d failed: %v", attempts, len(backoffs), err)
			continue
		}

		iface, ok := e.waitHotspotState(ctx, true, hotspotStartVerifyPolls)
		if ok && iface != "" {
			_ = writeHotspotBootState(e.base, HotspotBootState{
				BootID:          bootID,
				Done:            true,
				Result:          "started",
				Attempts:        attempts,
				Interface:       iface,
				TimestampMillis: time.Now().UnixMilli(),
			})
			e.recordAudit("Core", "Auto-start hotspot", fmt.Sprintf("Hotspot started on boot (%s)", iface), true)
			if e.webPanel != nil {
				e.webPanel.BumpMutation()
			}
			go e.runOnce(ctx)
			return
		}
		lastErr = "hotspot interface did not come up after start"
		logf("hotspot boot auto-start attempt %d/%d: %s", attempts, len(backoffs), lastErr)
	}

	if ctx.Err() != nil {
		return
	}
	if lastErr == "" {
		lastErr = "unknown error"
	}
	_ = writeHotspotBootState(e.base, HotspotBootState{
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
