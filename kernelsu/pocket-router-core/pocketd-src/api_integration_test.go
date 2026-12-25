package main

import (
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync"
	"testing"
	"time"
)

type concurrentSafeRunner struct{}

func (concurrentSafeRunner) Run(_ context.Context, name string, args ...string) (string, error) {
	return "", nil
}

func TestLoopbackAPIAlertsAuthAndLocalization(t *testing.T) {
	base := t.TempDir()
	engine := newEngine(base, t.TempDir())
	engine.runner = concurrentSafeRunner{}
	token := "test-loopback-token"
	h := newAPIHandler(engine, token)

	// Missing / wrong token must return 401.
	req := httptest.NewRequest(http.MethodGet, "/api/alerts", nil)
	rr := httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusUnauthorized {
		t.Fatalf("expected 401 without token, got %d", rr.Code)
	}
	req = httptest.NewRequest(http.MethodGet, "/api/alerts", nil)
	req.Header.Set("X-Pocket-Token", "wrong")
	rr = httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusUnauthorized {
		t.Fatalf("expected 401 with wrong token, got %d", rr.Code)
	}

	// Emit alert with localization params and verify EN, TR, ZH via loopback endpoint.
	engine.alerts.EmitWithParams(
		"quota_80",
		"warn",
		"Device Quota at 80%",
		"Device aa:bb:cc:dd:ee:01 used 82% of its daily quota.",
		"aa:bb:cc:dd:ee:01",
		"quota_80:aa:bb:cc:dd:ee:01:2026-12-25",
		map[string]string{"mac": "aa:bb:cc:dd:ee:01", "period": "daily", "pct": "82"},
	)

	cases := []struct {
		lang      string
		wantTitle string
	}{
		{"en", "Device Quota at 80%"},
		{"tr", "Cihaz Kotası %80'e Ulaştı"},
		{"zh", "设备流量配额已用到 80%"},
	}
	for _, tc := range cases {
		req = httptest.NewRequest(http.MethodGet, "/api/alerts", nil)
		req.Header.Set("X-Pocket-Token", token)
		req.Header.Set("X-Lang", tc.lang)
		rr = httptest.NewRecorder()
		h.ServeHTTP(rr, req)
		if rr.Code != http.StatusOK {
			t.Fatalf("lang=%s expected 200, got %d: %s", tc.lang, rr.Code, rr.Body.String())
		}
		var resp struct {
			OK      bool         `json:"ok"`
			Entries []AlertEvent `json:"entries"`
		}
		if err := json.Unmarshal(rr.Body.Bytes(), &resp); err != nil {
			t.Fatalf("lang=%s invalid JSON: %v", tc.lang, err)
		}
		if !resp.OK || len(resp.Entries) != 1 || resp.Entries[0].Title != tc.wantTitle {
			t.Fatalf("lang=%s unexpected alerts: %+v", tc.lang, resp)
		}
	}

	// Verify /api/alerts/clear returns localized message for zh and tr.
	for _, tc := range []struct {
		lang string
		want string
	}{
		{"zh", "告警历史已清除。"},
		{"tr", "Bildirim geçmişi temizlendi."},
	} {
		req = httptest.NewRequest(http.MethodPost, "/api/alerts/clear", strings.NewReader("{}"))
		req.Header.Set("X-Pocket-Token", token)
		req.Header.Set("X-Lang", tc.lang)
		rr = httptest.NewRecorder()
		h.ServeHTTP(rr, req)
		if rr.Code != http.StatusOK || !strings.Contains(rr.Body.String(), tc.want) {
			t.Fatalf("clear lang=%s unexpected response: %d %s", tc.lang, rr.Code, rr.Body.String())
		}
	}

	// Verify /api/clients/kick cancel honors X-Lang.
	for _, tc := range []struct {
		lang string
		want string
	}{
		{"zh", "未找到有效的 L2 踢除记录。"},
		{"tr", "Aktif L2 uzaklaştırma kaydı bulunamadı."},
		{"en", "No active L2 kick entry found."},
	} {
		req = httptest.NewRequest(http.MethodPost, "/api/clients/kick", strings.NewReader(`{"mac":"aa:bb:cc:dd:ee:01","cancel":true}`))
		req.Header.Set("X-Pocket-Token", token)
		req.Header.Set("X-Lang", tc.lang)
		rr = httptest.NewRecorder()
		h.ServeHTTP(rr, req)
		if rr.Code != http.StatusOK || !strings.Contains(rr.Body.String(), tc.want) {
			t.Fatalf("kick cancel lang=%s unexpected response: %d %s", tc.lang, rr.Code, rr.Body.String())
		}
	}
}

func TestRunToolPingInvalidHostLocalization(t *testing.T) {
	ctx := context.Background()
	for _, tc := range []struct {
		lang string
		want string
	}{
		{"en", "Invalid hostname or IP."},
		{"tr", "Geçersiz alan adı veya IP."},
		{"zh", "无效的主机名或 IP。"},
	} {
		res := runToolPing(ctx, "-bad host", 1, tc.lang)
		if res["ok"] != false || res["message"] != tc.want {
			t.Fatalf("lang=%s unexpected ping result: %+v", tc.lang, res)
		}
	}
}

func TestConcurrentRunOnceAndBuildStateRaceFree(t *testing.T) {
	base := t.TempDir()
	engine := newEngine(base, t.TempDir())
	engine.runner = concurrentSafeRunner{}
	wm := engine.webPanel

	var wg sync.WaitGroup
	for i := 0; i < 4; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
			defer cancel()
			for j := 0; j < 5; j++ {
				engine.runOnce(ctx)
			}
		}()
	}
	for i := 0; i < 2; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
			defer cancel()
			for j := 0; j < 5; j++ {
				_ = wm.buildState(ctx, false, "en")
			}
		}()
	}
	wg.Wait()
}
