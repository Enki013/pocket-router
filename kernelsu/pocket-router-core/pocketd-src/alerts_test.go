package main

import (
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"
)

func TestAlertManagerDedupPersistAndWebhook(t *testing.T) {
	var hits atomic.Int32
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		hits.Add(1)
		var payload map[string]any
		if err := json.NewDecoder(r.Body).Decode(&payload); err != nil {
			http.Error(w, "bad json", http.StatusBadRequest)
			return
		}
		if payload["title"] == nil || payload["content"] == nil {
			http.Error(w, "missing fields", http.StatusBadRequest)
			return
		}
		w.WriteHeader(http.StatusOK)
	}))
	defer srv.Close()

	base := t.TempDir()
	mgr := newAlertManager(base)
	cfg := defaultAlertConfig()
	cfg.Enabled = true
	cfg.WebhookURL = srv.URL
	mgr.SetConfig(cfg)

	mgr.Emit("quota_80", "warn", "Quota 80%", "Test", "aa:bb", "quota_80:aa:bb:2026-12")
	mgr.Emit("quota_80", "warn", "Quota 80%", "Duplicate", "aa:bb", "quota_80:aa:bb:2026-12")

	entries := mgr.Snapshot()
	if len(entries) != 1 {
		t.Fatalf("expected deduplicated 1 entry, got %d", len(entries))
	}

	// Reload from disk
	reloaded := newAlertManager(base)
	if len(reloaded.Snapshot()) != 1 {
		t.Fatalf("expected persisted entry after reload")
	}

	// Synchronous webhook test
	if err := mgr.TestWebhook(context.Background(), srv.URL); err != nil {
		t.Fatalf("TestWebhook failed: %v", err)
	}
	if hits.Load() < 1 {
		t.Fatalf("expected webhook server hit")
	}

	mgr.Clear()
	if len(mgr.Snapshot()) != 0 {
		t.Fatalf("expected cleared alert list")
	}
}

func TestAlertLocalization(t *testing.T) {
	mgr := newAlertManager(t.TempDir())
	mgr.EmitWithParams("quota_80", "warn", "Device Quota Reached 80%",
		"Device aa:bb used 80% of its daily quota.", "aa:bb", "k1",
		map[string]string{"mac": "aa:bb", "period": "daily", "pct": "80"})

	zh := mgr.SnapshotForLang("zh")
	if len(zh) != 1 || zh[0].Title != "设备流量配额已用到 80%" || !strings.Contains(zh[0].Message, "每日配额") {
		t.Fatalf("unexpected zh alert: %+v", zh)
	}
	tr := mgr.SnapshotForLang("tr")
	if tr[0].Title != "Cihaz Kotası %80'e Ulaştı" {
		t.Fatalf("unexpected tr alert title: %q", tr[0].Title)
	}
	en := mgr.SnapshotForLang("en")
	if en[0].Title != "Device Quota Reached 80%" {
		t.Fatalf("unexpected en alert title: %q", en[0].Title)
	}

	// Alerts stored before localization metadata existed remain unchanged.
	mgr.Emit("unknown_client", "warn", "Legacy", "Legacy message", "aa", "k2")
	legacy := mgr.SnapshotForLang("zh")
	if legacy[0].Title != "Legacy" || legacy[0].Message != "Legacy message" {
		t.Fatalf("legacy alert should stay unchanged: %+v", legacy[0])
	}
}
