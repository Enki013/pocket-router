package main

import (
	"context"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"sync/atomic"
	"testing"
	"time"
)

type fakeHotspotRunner struct {
	mu            sync.Mutex
	bootCompleted string
	hotspotActive bool
	hotspotIface  string
	dumpsysErr    error
	extraTethers  []string
}

func (f *fakeHotspotRunner) Run(_ context.Context, name string, args ...string) (string, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	if strings.HasSuffix(name, "getprop") && len(args) == 1 && args[0] == "sys.boot_completed" {
		return f.bootCompleted + "\n", nil
	}
	if name == "dumpsys" && len(args) == 1 && args[0] == "tethering" {
		if f.dumpsysErr != nil {
			return "", f.dumpsysErr
		}
		var sb strings.Builder
		for _, extra := range f.extraTethers {
			sb.WriteString("  " + extra + " - TetheredState - lastError = 0\n")
		}
		if f.hotspotActive {
			iface := f.hotspotIface
			if iface == "" {
				iface = "ap0"
			}
			sb.WriteString("  " + iface + " - TetheredState - lastError = 0\n")
			return sb.String(), nil
		}
		sb.WriteString("  Upstream wanted: false\n")
		return sb.String(), nil
	}
	if name == "ip" && len(args) >= 4 && args[0] == "link" && args[1] == "show" && args[2] == "dev" {
		target := args[3]
		for _, extra := range f.extraTethers {
			if target == extra {
				return "99: " + extra + ": <BROADCAST,MULTICAST,UP>\n", nil
			}
		}
		if f.hotspotActive && target == f.hotspotIface {
			return "12: " + f.hotspotIface + ": <BROADCAST,MULTICAST,UP>\n", nil
		}
		return "", errors.New("not found")
	}
	return "", nil
}

func newTestHotspotEngine(t *testing.T, bootID string) (*Engine, *fakeHotspotRunner) {
	t.Helper()
	base := t.TempDir()
	mod := t.TempDir()
	binDir := filepath.Join(mod, "bin")
	if err := os.MkdirAll(binDir, 0755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(binDir, "pocket_tether.dex"), []byte("dex"), 0644); err != nil {
		t.Fatal(err)
	}
	bootIDPath := filepath.Join(t.TempDir(), "boot_id")
	if err := os.WriteFile(bootIDPath, []byte(bootID+"\n"), 0600); err != nil {
		t.Fatal(err)
	}
	runner := &fakeHotspotRunner{
		bootCompleted: "1",
		hotspotActive: false,
		hotspotIface:  "ap0",
	}
	e := newEngine(base, mod)
	e.runner = runner
	e.bootIDPath = bootIDPath
	e.hotspotBootBackoffs = []time.Duration{0, time.Millisecond, time.Millisecond}
	e.hotspotBootPollInterval = time.Millisecond
	e.hotspotVerifyPollInterval = time.Millisecond
	t.Cleanup(func() { e.waitBackgroundTasks() })
	return e, runner
}

func TestHotspotBootConfigDefaultsClampingAndPerms(t *testing.T) {
	base := t.TempDir()
	def := loadHotspotBootConfig(base)
	if def.AutoStartOnBoot || def.DelaySeconds != defaultHotspotBootDelay {
		t.Fatalf("unexpected defaults: %+v", def)
	}

	if err := writeHotspotBootConfig(base, HotspotBootConfig{AutoStartOnBoot: true, DelaySeconds: -5}); err != nil {
		t.Fatal(err)
	}
	got := loadHotspotBootConfig(base)
	if !got.AutoStartOnBoot || got.DelaySeconds != 0 {
		t.Fatalf("expected clamped delay 0, got %+v", got)
	}
	st, err := os.Stat(hotspotConfigPath(base))
	if err != nil {
		t.Fatal(err)
	}
	if st.Mode().Perm() != 0600 {
		t.Fatalf("expected 0600 mode, got %o", st.Mode().Perm())
	}

	if err := writeHotspotBootConfig(base, HotspotBootConfig{AutoStartOnBoot: true, DelaySeconds: 999}); err != nil {
		t.Fatal(err)
	}
	got = loadHotspotBootConfig(base)
	if got.DelaySeconds != maxHotspotBootDelay {
		t.Fatalf("expected clamped delay %d, got %d", maxHotspotBootDelay, got.DelaySeconds)
	}
}

func TestHotspotBootAutoStartOncePerBootAndOutcomes(t *testing.T) {
	t.Run("disabled_skips", func(t *testing.T) {
		e, _ := newTestHotspotEngine(t, "boot-1")
		var calls atomic.Int32
		e.runTetherHelperFn = func(context.Context, string) error {
			calls.Add(1)
			return nil
		}
		e.runBootHotspotAutoStart(context.Background())
		if calls.Load() != 0 {
			t.Fatalf("expected 0 helper calls when disabled, got %d", calls.Load())
		}
		if st := loadHotspotBootState(e.base); st != nil {
			t.Fatalf("expected no state written when disabled, got %+v", st)
		}
	})

	t.Run("already_done_same_boot_skips", func(t *testing.T) {
		e, _ := newTestHotspotEngine(t, "boot-2")
		_ = writeHotspotBootConfig(e.base, HotspotBootConfig{AutoStartOnBoot: true, DelaySeconds: 0})
		_ = writeHotspotBootState(e.base, HotspotBootState{BootID: "boot-2", Done: true, Result: "started"})
		var calls atomic.Int32
		e.runTetherHelperFn = func(context.Context, string) error {
			calls.Add(1)
			return nil
		}
		e.runBootHotspotAutoStart(context.Background())
		if calls.Load() != 0 {
			t.Fatalf("expected 0 calls when already done for boot, got %d", calls.Load())
		}
	})

	t.Run("already_on_records_state", func(t *testing.T) {
		e, runner := newTestHotspotEngine(t, "boot-3")
		runner.hotspotActive = true
		_ = writeHotspotBootConfig(e.base, HotspotBootConfig{AutoStartOnBoot: true, DelaySeconds: 0})
		var calls atomic.Int32
		e.runTetherHelperFn = func(context.Context, string) error {
			calls.Add(1)
			return nil
		}
		e.runBootHotspotAutoStart(context.Background())
		if calls.Load() != 0 {
			t.Fatalf("expected 0 calls when already on, got %d", calls.Load())
		}
		st := loadHotspotBootState(e.base)
		if st == nil || !st.Done || st.Result != "already_on" || st.Interface != "ap0" {
			t.Fatalf("unexpected state: %+v", st)
		}
	})

	t.Run("starts_and_confirms", func(t *testing.T) {
		e, runner := newTestHotspotEngine(t, "boot-4")
		_ = writeHotspotBootConfig(e.base, HotspotBootConfig{AutoStartOnBoot: true, DelaySeconds: 0})
		var calls atomic.Int32
		e.runTetherHelperFn = func(_ context.Context, action string) error {
			calls.Add(1)
			if action != "start" {
				t.Errorf("expected start action, got %q", action)
			}
			runner.mu.Lock()
			runner.hotspotActive = true
			runner.mu.Unlock()
			return nil
		}
		e.runBootHotspotAutoStart(context.Background())
		if calls.Load() != 1 {
			t.Fatalf("expected 1 start call, got %d", calls.Load())
		}
		st := loadHotspotBootState(e.base)
		if st == nil || !st.Done || st.Result != "started" || st.Attempts != 1 || st.Interface != "ap0" {
			t.Fatalf("unexpected state: %+v", st)
		}
	})

	t.Run("transient_failure_retries_and_succeeds", func(t *testing.T) {
		e, runner := newTestHotspotEngine(t, "boot-5")
		_ = writeHotspotBootConfig(e.base, HotspotBootConfig{AutoStartOnBoot: true, DelaySeconds: 0})
		var calls atomic.Int32
		e.runTetherHelperFn = func(context.Context, string) error {
			if calls.Add(1) == 1 {
				return errors.New("tethering service not ready")
			}
			runner.mu.Lock()
			runner.hotspotActive = true
			runner.mu.Unlock()
			return nil
		}
		e.runBootHotspotAutoStart(context.Background())
		if calls.Load() != 2 {
			t.Fatalf("expected 2 attempts, got %d", calls.Load())
		}
		st := loadHotspotBootState(e.base)
		if st == nil || !st.Done || st.Result != "started" || st.Attempts != 2 {
			t.Fatalf("unexpected state: %+v", st)
		}
	})

	t.Run("persistent_failure_marks_failed", func(t *testing.T) {
		e, _ := newTestHotspotEngine(t, "boot-6")
		_ = writeHotspotBootConfig(e.base, HotspotBootConfig{AutoStartOnBoot: true, DelaySeconds: 0})
		var calls atomic.Int32
		e.runTetherHelperFn = func(context.Context, string) error {
			calls.Add(1)
			return errors.New("ERROR:14")
		}
		e.runBootHotspotAutoStart(context.Background())
		if calls.Load() != 3 {
			t.Fatalf("expected 3 attempts, got %d", calls.Load())
		}
		st := loadHotspotBootState(e.base)
		if st == nil || !st.Done || st.Result != "failed" || st.Attempts != 3 || !strings.Contains(st.LastError, "ERROR:14") {
			t.Fatalf("unexpected state: %+v", st)
		}
	})

	t.Run("mid_retry_disable_aborts_cleanly", func(t *testing.T) {
		e, _ := newTestHotspotEngine(t, "boot-7")
		_ = writeHotspotBootConfig(e.base, HotspotBootConfig{AutoStartOnBoot: true, DelaySeconds: 0})
		var calls atomic.Int32
		e.runTetherHelperFn = func(context.Context, string) error {
			calls.Add(1)
			_ = writeHotspotBootConfig(e.base, HotspotBootConfig{AutoStartOnBoot: false, DelaySeconds: 0})
			return errors.New("temporary")
		}
		e.runBootHotspotAutoStart(context.Background())
		if calls.Load() != 1 {
			t.Fatalf("expected abort after 1st attempt, got %d calls", calls.Load())
		}
		if st := loadHotspotBootState(e.base); st != nil {
			t.Fatalf("expected no failed state after mid-retry disable, got %+v", st)
		}
	})

	t.Run("enable_post_boot_marks_current_boot_done", func(t *testing.T) {
		e, _ := newTestHotspotEngine(t, "boot-8")
		snap, err := e.saveHotspotBootConfig(HotspotBootConfig{AutoStartOnBoot: true, DelaySeconds: 5}, "Web", "en")
		if err != nil {
			t.Fatal(err)
		}
		if !snap.AutoStartOnBoot || snap.DelaySeconds != 5 || !snap.HelperAvailable {
			t.Fatalf("unexpected snapshot: %+v", snap)
		}
		if snap.LastBoot == nil || snap.LastBoot.BootID != "boot-8" || !snap.LastBoot.Done || snap.LastBoot.Result != "enabled_post_boot" {
			t.Fatalf("unexpected lastBoot: %+v", snap.LastBoot)
		}
		var calls atomic.Int32
		e.runTetherHelperFn = func(context.Context, string) error {
			calls.Add(1)
			return nil
		}
		e.runBootHotspotAutoStart(context.Background())
		if calls.Load() != 0 {
			t.Fatalf("expected post-boot enable not to trigger in same boot, got %d calls", calls.Load())
		}
	})
}

func TestHotspotLoopbackAndWebPanelAPIs(t *testing.T) {
	e, runner := newTestHotspotEngine(t, "boot-api")
	var lastAction string
	e.runTetherHelperFn = func(_ context.Context, action string) error {
		lastAction = action
		runner.mu.Lock()
		runner.hotspotActive = (action == "start")
		runner.mu.Unlock()
		return nil
	}

	token := "loopback-secret"
	h := newAPIHandler(e, token)

	// Loopback GET autostart requires token.
	rr := httptest.NewRecorder()
	h.ServeHTTP(rr, httptest.NewRequest(http.MethodGet, "/api/hotspot/autostart", nil))
	if rr.Code != http.StatusUnauthorized {
		t.Fatalf("expected 401, got %d", rr.Code)
	}

	// Loopback POST autostart saves config and marks post-boot state.
	req := httptest.NewRequest(http.MethodPost, "/api/hotspot/autostart", strings.NewReader(`{"autoStartOnBoot":true,"delaySeconds":15}`))
	req.Header.Set("X-Pocket-Token", token)
	rr = httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("expected 200, got %d: %s", rr.Code, rr.Body.String())
	}
	var autoResp struct {
		OK              bool `json:"ok"`
		AutoStartOnBoot bool `json:"autoStartOnBoot"`
		DelaySeconds    int  `json:"delaySeconds"`
		HelperAvailable bool `json:"helperAvailable"`
	}
	if err := json.Unmarshal(rr.Body.Bytes(), &autoResp); err != nil {
		t.Fatal(err)
	}
	if !autoResp.OK || !autoResp.AutoStartOnBoot || autoResp.DelaySeconds != 15 || !autoResp.HelperAvailable {
		t.Fatalf("unexpected autostart response: %+v", autoResp)
	}

	// Loopback POST toggle invalid action rejected.
	req = httptest.NewRequest(http.MethodPost, "/api/hotspot/toggle", strings.NewReader(`{"action":"reboot"}`))
	req.Header.Set("X-Pocket-Token", token)
	rr = httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusBadRequest {
		t.Fatalf("expected 400 for invalid action, got %d", rr.Code)
	}

	// Loopback POST toggle start/stop works.
	req = httptest.NewRequest(http.MethodPost, "/api/hotspot/toggle", strings.NewReader(`{"action":"start"}`))
	req.Header.Set("X-Pocket-Token", token)
	rr = httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK || lastAction != "start" || !strings.Contains(rr.Body.String(), `"active":true`) {
		t.Fatalf("unexpected toggle start response: %d action=%s body=%s", rr.Code, lastAction, rr.Body.String())
	}

	// Web Panel API: CSRF enforced and endpoints work when authenticated.
	wm := e.webPanel
	salt, hash, err := hashWebPanelPassword("secret123")
	if err != nil {
		t.Fatal(err)
	}
	wm.cfg.PasswordSalt = salt
	wm.cfg.PasswordHash = hash
	wm.sessions["sid-1"] = &webPanelSession{Token: "sid-1", CSRFToken: "csrf-1", LastAccess: time.Now()}
	wh := wm.handler()

	// Missing CSRF must return 403.
	req = httptest.NewRequest(http.MethodPost, "/api/hotspot/toggle", strings.NewReader(`{"action":"stop"}`))
	req.RemoteAddr = "127.0.0.1:50000"
	req.AddCookie(&http.Cookie{Name: "pr_session", Value: "sid-1"})
	rr = httptest.NewRecorder()
	wh.ServeHTTP(rr, req)
	if rr.Code != http.StatusForbidden {
		t.Fatalf("expected 403 without CSRF, got %d", rr.Code)
	}

	// Valid CSRF stops hotspot via Web Panel.
	req = httptest.NewRequest(http.MethodPost, "/api/hotspot/toggle", strings.NewReader(`{"action":"stop"}`))
	req.RemoteAddr = "127.0.0.1:50000"
	req.AddCookie(&http.Cookie{Name: "pr_session", Value: "sid-1"})
	req.Header.Set("X-CSRF-Token", "csrf-1")
	req.Header.Set("X-Lang", "tr")
	rr = httptest.NewRecorder()
	wh.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK || lastAction != "stop" || !strings.Contains(rr.Body.String(), "Hotspot durduruldu.") {
		t.Fatalf("unexpected web toggle stop: %d action=%s body=%s", rr.Code, lastAction, rr.Body.String())
	}

	// Valid CSRF updates autostart via Web Panel.
	req = httptest.NewRequest(http.MethodPost, "/api/hotspot/autostart", strings.NewReader(`{"autoStartOnBoot":false,"delaySeconds":12}`))
	req.RemoteAddr = "127.0.0.1:50000"
	req.AddCookie(&http.Cookie{Name: "pr_session", Value: "sid-1"})
	req.Header.Set("X-CSRF-Token", "csrf-1")
	req.Header.Set("X-Lang", "zh")
	rr = httptest.NewRecorder()
	wh.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK || !strings.Contains(rr.Body.String(), `"autoStartOnBoot":false`) || !strings.Contains(rr.Body.String(), "热点开机自启已停用。") {
		t.Fatalf("unexpected web autostart update: %d body=%s", rr.Code, rr.Body.String())
	}

	// /api/state includes hotspotBoot.
	req = httptest.NewRequest(http.MethodGet, "/api/state", nil)
	req.RemoteAddr = "127.0.0.1:50000"
	req.AddCookie(&http.Cookie{Name: "pr_session", Value: "sid-1"})
	rr = httptest.NewRecorder()
	wh.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK || !strings.Contains(rr.Body.String(), `"hotspotBoot"`) {
		t.Fatalf("expected hotspotBoot in /api/state: %d", rr.Code)
	}
}

func TestHotspotBootReviewHardening(t *testing.T) {
	t.Run("concurrent_partial_updates_preserve_fields", func(t *testing.T) {
		e, _ := newTestHotspotEngine(t, "boot-atomic")
		var wg sync.WaitGroup
		wg.Add(2)
		go func() {
			defer wg.Done()
			on := true
			if _, err := e.updateHotspotBootConfig(HotspotBootConfigRequest{AutoStartOnBoot: &on}, "Core", "en"); err != nil {
				t.Errorf("enable failed: %v", err)
			}
		}()
		go func() {
			defer wg.Done()
			delay := 22
			if _, err := e.updateHotspotBootConfig(HotspotBootConfigRequest{DelaySeconds: &delay}, "Web", "en"); err != nil {
				t.Errorf("delay update failed: %v", err)
			}
		}()
		wg.Wait()
		cfg := loadHotspotBootConfig(e.base)
		if !cfg.AutoStartOnBoot || cfg.DelaySeconds != 22 {
			t.Fatalf("lost concurrent partial update: %+v", cfg)
		}
	})

	t.Run("enable_fails_safely_when_boot_id_missing", func(t *testing.T) {
		e, _ := newTestHotspotEngine(t, "boot-guard-fail")
		e.bootIDPath = filepath.Join(t.TempDir(), "missing_boot_id")
		on := true
		if _, err := e.updateHotspotBootConfig(HotspotBootConfigRequest{AutoStartOnBoot: &on}, "Core", "en"); err == nil {
			t.Fatal("expected error when boot_id is unreadable")
		}
		if cfg := loadHotspotBootConfig(e.base); cfg.AutoStartOnBoot {
			t.Fatalf("expected autoStartOnBoot to remain false when guard write fails, got %+v", cfg)
		}
	})

	t.Run("boot_incomplete_exits_without_starting", func(t *testing.T) {
		e, runner := newTestHotspotEngine(t, "boot-not-complete")
		runner.bootCompleted = "0"
		_ = writeHotspotBootConfig(e.base, HotspotBootConfig{AutoStartOnBoot: true, DelaySeconds: 0})
		var calls atomic.Int32
		e.runTetherHelperFn = func(context.Context, string) error {
			calls.Add(1)
			return nil
		}
		e.runBootHotspotAutoStart(context.Background())
		if calls.Load() != 0 {
			t.Fatalf("expected 0 start calls when boot_completed != 1, got %d", calls.Load())
		}
		if st := loadHotspotBootState(e.base); st != nil {
			t.Fatalf("expected no terminal boot state when boot did not complete, got %+v", st)
		}
	})

	t.Run("usb_tether_ignored_for_wifi_detection", func(t *testing.T) {
		e, runner := newTestHotspotEngine(t, "boot-usb")
		runner.extraTethers = []string{"rndis0"}
		runner.hotspotActive = false
		_ = writeHotspotBootConfig(e.base, HotspotBootConfig{AutoStartOnBoot: true, DelaySeconds: 0})
		var calls atomic.Int32
		e.runTetherHelperFn = func(_ context.Context, action string) error {
			calls.Add(1)
			runner.mu.Lock()
			runner.hotspotActive = true
			runner.mu.Unlock()
			return nil
		}
		e.runBootHotspotAutoStart(context.Background())
		if calls.Load() != 1 {
			t.Fatalf("expected Wi-Fi start despite active rndis0, got %d calls", calls.Load())
		}
		st := loadHotspotBootState(e.base)
		if st == nil || st.Result != "started" || st.Interface != "ap0" {
			t.Fatalf("expected started on ap0, got %+v", st)
		}
	})

	t.Run("dumpsys_failure_does_not_verify_stop", func(t *testing.T) {
		e, runner := newTestHotspotEngine(t, "boot-stop-err")
		runner.dumpsysErr = errors.New("dumpsys unavailable")
		e.runTetherHelperFn = func(context.Context, string) error { return nil }
		code, resp := e.executeHotspotToggle(context.Background(), "stop", "Core", "en")
		if code != http.StatusGatewayTimeout || resp["ok"] != false || resp["verified"] != false {
			t.Fatalf("expected 504 unverified stop on dumpsys failure, got code=%d resp=%+v", code, resp)
		}
		if st := loadHotspotBootState(e.base); st != nil && st.Result == "manual_stop" {
			t.Fatalf("must not persist manual_stop when stop is unverified: %+v", st)
		}
	})

	t.Run("pending_start_reports_pending", func(t *testing.T) {
		e, runner := newTestHotspotEngine(t, "boot-pending-start")
		runner.hotspotActive = false
		e.runTetherHelperFn = func(context.Context, string) error { return nil }
		code, resp := e.executeHotspotToggle(context.Background(), "start", "Core", "en")
		if code != http.StatusOK || resp["ok"] != true || resp["pending"] != true || resp["verified"] != false || resp["active"] != false {
			t.Fatalf("expected pending start response, got code=%d resp=%+v", code, resp)
		}
	})

	t.Run("manual_stop_overrides_pending_boot_worker", func(t *testing.T) {
		e, runner := newTestHotspotEngine(t, "boot-manual-stop")
		_ = writeHotspotBootConfig(e.base, HotspotBootConfig{AutoStartOnBoot: true, DelaySeconds: 0})
		firstAttemptDone := make(chan struct{})
		var calls atomic.Int32
		e.runTetherHelperFn = func(_ context.Context, action string) error {
			if action == "stop" {
				runner.mu.Lock()
				runner.hotspotActive = false
				runner.mu.Unlock()
				return nil
			}
			if calls.Add(1) == 1 {
				close(firstAttemptDone)
				return errors.New("transient")
			}
			return nil
		}
		e.hotspotBootBackoffs = []time.Duration{0, 200 * time.Millisecond, 200 * time.Millisecond}
		done := make(chan struct{})
		go func() {
			e.runBootHotspotAutoStart(context.Background())
			close(done)
		}()
		<-firstAttemptDone
		code, resp := e.executeHotspotToggle(context.Background(), "stop", "Web", "en")
		<-done
		if code != http.StatusOK || resp["ok"] != true {
			t.Fatalf("manual stop failed: %d %+v", code, resp)
		}
		if calls.Load() != 1 {
			t.Fatalf("expected boot worker not to retry after manual stop, got %d start calls", calls.Load())
		}
		st := loadHotspotBootState(e.base)
		if st == nil || !st.Done || st.Result != "manual_stop" {
			t.Fatalf("expected manual_stop boot state, got %+v", st)
		}
	})

	t.Run("restart_stops_and_starts_without_manual_stop_state", func(t *testing.T) {
		e, runner := newTestHotspotEngine(t, "boot-restart")
		runner.hotspotActive = true
		var seq []string
		var seqMu sync.Mutex
		e.runTetherHelperFn = func(_ context.Context, action string) error {
			seqMu.Lock()
			seq = append(seq, action)
			seqMu.Unlock()
			runner.mu.Lock()
			runner.hotspotActive = action == "start"
			runner.mu.Unlock()
			return nil
		}
		// Cancel caller context immediately to simulate Wi-Fi client socket drop during restart.
		canceledCtx, cancel := context.WithCancel(context.Background())
		cancel()
		code, resp := e.executeHotspotToggle(canceledCtx, "restart", "Web", "en")
		if code != http.StatusOK || resp["ok"] != true || resp["verified"] != true || resp["active"] != true {
			t.Fatalf("restart failed: code=%d resp=%+v", code, resp)
		}
		seqMu.Lock()
		gotSeq := append([]string(nil), seq...)
		seqMu.Unlock()
		if len(gotSeq) != 2 || gotSeq[0] != "stop" || gotSeq[1] != "start" {
			t.Fatalf("expected [stop start], got %v", gotSeq)
		}
		if st := loadHotspotBootState(e.base); st != nil && st.Result == "manual_stop" {
			t.Fatalf("restart must not record manual_stop: %+v", st)
		}
	})

	t.Run("restart_superseded_by_stop_aborts_start", func(t *testing.T) {
		e, runner := newTestHotspotEngine(t, "boot-restart-superseded")
		runner.hotspotActive = true
		stopEntered := make(chan struct{})
		releaseStop := make(chan struct{})
		var startCalls atomic.Int32
		e.runTetherHelperFn = func(_ context.Context, action string) error {
			if action == "stop" {
				select {
				case <-stopEntered:
				default:
					close(stopEntered)
					<-releaseStop
				}
				runner.mu.Lock()
				runner.hotspotActive = false
				runner.mu.Unlock()
				return nil
			}
			if action == "start" {
				startCalls.Add(1)
			}
			return nil
		}

		resCh := make(chan struct {
			code int
			resp map[string]any
		}, 1)
		go func() {
			code, resp := e.executeHotspotToggle(context.Background(), "restart", "Web", "en")
			resCh <- struct {
				code int
				resp map[string]any
			}{code, resp}
		}()

		<-stopEntered
		stopDone := make(chan struct {
			code int
			resp map[string]any
		}, 1)
		go func() {
			code, resp := e.executeHotspotToggle(context.Background(), "stop", "Web", "en")
			stopDone <- struct {
				code int
				resp map[string]any
			}{code, resp}
		}()
		// Give the stop request a moment to bump hotspotToggleGen before releasing restart's stop leg.
		time.Sleep(50 * time.Millisecond)
		close(releaseStop)

		restartRes := <-resCh
		stopRes := <-stopDone
		if stopRes.code != http.StatusOK || stopRes.resp["ok"] != true {
			t.Fatalf("stop failed: code=%d resp=%+v", stopRes.code, stopRes.resp)
		}
		if restartRes.code != http.StatusConflict || restartRes.resp["ok"] != false || restartRes.resp["superseded"] != true {
			t.Fatalf("expected superseded 409 conflict, got code=%d resp=%+v", restartRes.code, restartRes.resp)
		}
		if startCalls.Load() != 0 {
			t.Fatalf("expected superseded restart not to call start, got %d calls", startCalls.Load())
		}
	})

	t.Run("restart_superseded_before_stop_aborts_without_stopping", func(t *testing.T) {
		e, runner := newTestHotspotEngine(t, "boot-restart-prestop")
		runner.hotspotActive = true
		var stopCalls atomic.Int32
		var startCalls atomic.Int32
		e.runTetherHelperFn = func(_ context.Context, action string) error {
			if action == "stop" {
				stopCalls.Add(1)
			} else if action == "start" {
				startCalls.Add(1)
			}
			return nil
		}

		// Hold hotspotCtrlMu to simulate an in-flight newer Start when Restart waits to execute its Stop leg.
		e.hotspotCtrlMu.Lock()
		resCh := make(chan struct {
			code int
			resp map[string]any
		}, 1)
		go func() {
			code, resp := e.executeHotspotToggle(context.Background(), "restart", "Web", "en")
			resCh <- struct {
				code int
				resp map[string]any
			}{code, resp}
		}()
		// Wait until Restart increments hotspotToggleGen past 0.
		for e.hotspotToggleGen.Load() == 0 {
			time.Sleep(time.Millisecond)
		}
		// Simulate a newer toggle superseding Restart while hotspotCtrlMu is still held.
		e.hotspotToggleGen.Add(1)
		e.hotspotCtrlMu.Unlock()

		res := <-resCh
		if res.code != http.StatusConflict || res.resp["ok"] != false || res.resp["superseded"] != true {
			t.Fatalf("expected 409 superseded before stop, got code=%d resp=%+v", res.code, res.resp)
		}
		if stopCalls.Load() != 0 || startCalls.Load() != 0 {
			t.Fatalf("expected no stop/start calls for superseded restart, got stop=%d start=%d", stopCalls.Load(), startCalls.Load())
		}
	})

	t.Run("restart_start_leg_gets_fresh_timeout_after_stalled_stop_verify", func(t *testing.T) {
		e, _ := newTestHotspotEngine(t, "boot-restart-stalled-stop")
		e.hotspotRestartStopTimeout = 120 * time.Millisecond
		e.hotspotRestartStartTimeout = 2 * time.Second
		var startCalled atomic.Bool
		var startCtxLive atomic.Bool
		var phase atomic.Int32 // 0 = before/during stop verify (stall), 1 = after start
		e.runner = &stallingHotspotRunner{
			stallWhenZero: &phase,
		}
		e.runTetherHelperFn = func(ctx context.Context, action string) error {
			if action == "start" {
				startCalled.Store(true)
				startCtxLive.Store(ctx.Err() == nil)
				phase.Store(1)
			}
			return nil
		}

		code, resp := e.executeHotspotToggle(context.Background(), "restart", "Web", "en")
		if code != http.StatusOK || resp["ok"] != true || resp["verified"] != false {
			t.Fatalf("expected restart 200 ok with verified=false after stalled stop verify, got code=%d resp=%+v", code, resp)
		}
		if !startCalled.Load() || !startCtxLive.Load() {
			t.Fatalf("expected start leg called with live context, called=%v live=%v", startCalled.Load(), startCtxLive.Load())
		}
	})

	t.Run("restart_stop_error_while_active_returns_error", func(t *testing.T) {
		e, runner := newTestHotspotEngine(t, "boot-restart-stop-err")
		runner.hotspotActive = true
		var startCalled atomic.Bool
		e.runTetherHelperFn = func(_ context.Context, action string) error {
			if action == "stop" {
				return errors.New("stop timed out")
			}
			if action == "start" {
				startCalled.Store(true)
			}
			return nil
		}

		code, resp := e.executeHotspotToggle(context.Background(), "restart", "Web", "en")
		if !startCalled.Load() {
			t.Fatal("expected start leg attempted for recovery after stop error")
		}
		errStr, _ := resp["error"].(string)
		if code != http.StatusInternalServerError || resp["ok"] != false || resp["verified"] != false || !strings.Contains(errStr, "stop timed out") {
			t.Fatalf("expected 500 unverified error containing stop error, got code=%d resp=%+v", code, resp)
		}
	})
}

type stallingHotspotRunner struct {
	stallWhenZero *atomic.Int32
}

func (s *stallingHotspotRunner) Run(ctx context.Context, name string, args ...string) (string, error) {
	if name == "dumpsys" && len(args) == 1 && args[0] == "tethering" {
		if s.stallWhenZero.Load() == 0 {
			<-ctx.Done()
			return "", ctx.Err()
		}
		return "  ap0 - TetheredState - lastError = 0\n", nil
	}
	if name == "ip" && len(args) >= 4 && args[0] == "link" && args[1] == "show" && args[2] == "dev" {
		return "12: ap0: <BROADCAST,MULTICAST,UP>\n", nil
	}
	return "", nil
}
