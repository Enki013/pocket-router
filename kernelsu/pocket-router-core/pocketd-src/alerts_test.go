package main

import (
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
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
