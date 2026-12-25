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
}

func (f *fakeHotspotRunner) Run(_ context.Context, name string, args ...string) (string, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	if strings.HasSuffix(name, "getprop") && len(args) == 1 && args[0] == "sys.boot_completed" {
		return f.bootCompleted + "\n", nil
	}
	if name == "dumpsys" && len(args) == 1 && args[0] == "tethering" {
		if f.hotspotActive {
			iface := f.hotspotIface
			if iface == "" {
				iface = "ap0"
			}
			return "  " + iface + " - TetheredState - lastError = 0\n", nil
		}
		return "  Upstream wanted: false\n", nil
	}
	if name == "ip" && len(args) >= 4 && args[0] == "link" && args[1] == "show" && args[2] == "dev" {
		if f.hotspotActive && args[3] == f.hotspotIface {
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
