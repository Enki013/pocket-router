package main

import (
	"bytes"
	"context"
	"crypto/tls"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

const (
	alertsFileName = "alerts.json"
	maxAlertEvents = 100
)

// AlertConfig configures local event notifications and optional webhooks.
type AlertConfig struct {
	Enabled             bool   `json:"enabled"`
	WebhookURL          string `json:"webhookUrl,omitempty"`
	NotifyQuota80       bool   `json:"notifyQuota80"`
	NotifyQuota100      bool   `json:"notifyQuota100"`
	NotifyUnknownClient bool   `json:"notifyUnknownClient"`
	NotifyWanFailover   bool   `json:"notifyWanFailover"`
}

func defaultAlertConfig() AlertConfig {
	return AlertConfig{
		NotifyQuota80:       true,
		NotifyQuota100:      true,
		NotifyUnknownClient: true,
		NotifyWanFailover:   true,
	}
}

func normalizeAlertConfig(cfg AlertConfig) (AlertConfig, error) {
	url := strings.TrimSpace(cfg.WebhookURL)
	if url != "" && !strings.HasPrefix(url, "https://") && !strings.HasPrefix(url, "http://") {
		return AlertConfig{}, fmt.Errorf("webhookUrl must start with http:// or https://")
	}
	if len(url) > 512 {
		return AlertConfig{}, fmt.Errorf("webhookUrl too long")
	}
	return AlertConfig{
		Enabled:             cfg.Enabled,
		WebhookURL:          url,
		NotifyQuota80:       cfg.NotifyQuota80,
		NotifyQuota100:      cfg.NotifyQuota100,
		NotifyUnknownClient: cfg.NotifyUnknownClient,
		NotifyWanFailover:   cfg.NotifyWanFailover,
	}, nil
}

// AlertEvent records a quota, WAN, or new-device alert entry.
type AlertEvent struct {
	ID              string `json:"id"`
	TimestampMillis int64  `json:"timestampMillis"`
	Kind            string `json:"kind"`     // "quota_80" | "quota_100" | "global_quota_80" | "global_quota_100" | "unknown_client" | "wan_failover" | "wan_recovered"
	Severity        string `json:"severity"` // "info" | "warn" | "error"
	Title           string `json:"title"`
	Message         string `json:"message"`
	Subject         string `json:"subject,omitempty"`
	DedupKey        string `json:"-"`
	WebhookSent     bool   `json:"webhookSent"`
	WebhookError    string `json:"webhookError,omitempty"`
}

type alertsDiskFile struct {
	Dedup   []string     `json:"dedup,omitempty"`
	Entries []AlertEvent `json:"entries"`
}

// AlertManager persists events to disk, deduplicates them, and delivers webhooks.
type AlertManager struct {
	base    string
	mu      sync.Mutex
	cfg     AlertConfig
	entries []AlertEvent
	dedup   map[string]bool
	httpCli *http.Client
}

func newAlertManager(base string) *AlertManager {
	rootCAs := loadAndroidRootCAs()
	m := &AlertManager{
		base:  base,
		cfg:   defaultAlertConfig(),
		dedup: make(map[string]bool),
		httpCli: &http.Client{
			Timeout: 5 * time.Second,
			Transport: &http.Transport{
				TLSClientConfig: &tls.Config{
					RootCAs:    rootCAs,
					MinVersion: tls.VersionTLS12,
				},
			},
		},
	}
	m.load()
	return m
}

func (m *AlertManager) path() string {
	return filepath.Join(m.base, alertsFileName)
}

func (m *AlertManager) load() {
	data, err := os.ReadFile(m.path())
	if err != nil {
		return
	}
	var file alertsDiskFile
	if err := json.Unmarshal(data, &file); err != nil {
		return
	}
	m.entries = file.Entries
	if len(m.entries) > maxAlertEvents {
		m.entries = m.entries[:maxAlertEvents]
	}
	for _, k := range file.Dedup {
		if k != "" {
			m.dedup[k] = true
		}
	}
}

func (m *AlertManager) saveLocked() {
	dedupList := make([]string, 0, len(m.dedup))
	for k := range m.dedup {
		dedupList = append(dedupList, k)
	}
	if len(dedupList) > 256 {
		dedupList = dedupList[len(dedupList)-256:]
	}
	data, err := json.Marshal(alertsDiskFile{
		Dedup:   dedupList,
		Entries: m.entries,
	})
	if err != nil {
		return
	}
	_ = atomicWrite(m.path(), string(data)+"\n", 0600)
}

func (m *AlertManager) SetConfig(cfg AlertConfig) {
	m.mu.Lock()
	m.cfg = cfg
	m.mu.Unlock()
}

func (m *AlertManager) kindEnabledLocked(kind string) bool {
	switch kind {
	case "quota_80", "global_quota_80":
		return m.cfg.NotifyQuota80
	case "quota_100", "global_quota_100":
		return m.cfg.NotifyQuota100
	case "unknown_client":
		return m.cfg.NotifyUnknownClient
	case "wan_failover", "wan_recovered":
		return m.cfg.NotifyWanFailover
	default:
		return true
	}
}

func (m *AlertManager) Emit(kind, severity, title, message, subject, dedupKey string) {
	nowMs := time.Now().UnixMilli()
	m.mu.Lock()
	if !m.kindEnabledLocked(kind) {
		m.mu.Unlock()
		return
	}
	if dedupKey != "" && m.dedup[dedupKey] {
		m.mu.Unlock()
		return
	}
	if dedupKey != "" {
		m.dedup[dedupKey] = true
	}
	ev := AlertEvent{
		ID:              fmt.Sprintf("%d-%s", nowMs, kind),
		TimestampMillis: nowMs,
		Kind:            kind,
		Severity:        severity,
		Title:           title,
		Message:         message,
		Subject:         subject,
		DedupKey:        dedupKey,
	}
	m.entries = append([]AlertEvent{ev}, m.entries...)
	if len(m.entries) > maxAlertEvents {
		m.entries = m.entries[:maxAlertEvents]
	}
	m.saveLocked()
	sendWebhook := m.cfg.Enabled && m.cfg.WebhookURL != ""
	webhookURL := m.cfg.WebhookURL
	m.mu.Unlock()

	if sendWebhook {
		go m.deliverWebhook(ev, webhookURL)
	}
}

func (m *AlertManager) deliverWebhook(ev AlertEvent, targetURL string) {
	err := m.postWebhookPayload(context.Background(), targetURL, ev)
	m.mu.Lock()
	defer m.mu.Unlock()
	for i := range m.entries {
		if m.entries[i].ID == ev.ID {
			if err == nil {
				m.entries[i].WebhookSent = true
				m.entries[i].WebhookError = ""
			} else {
				m.entries[i].WebhookSent = false
				m.entries[i].WebhookError = err.Error()
			}
			m.saveLocked()
			break
		}
	}
}

func (m *AlertManager) postWebhookPayload(ctx context.Context, targetURL string, ev AlertEvent) error {
	summary := fmt.Sprintf("[Pocket Router] %s — %s", ev.Title, ev.Message)
	body, err := json.Marshal(map[string]any{
		"event":           ev.Kind,
		"severity":        ev.Severity,
		"title":           ev.Title,
		"message":         ev.Message,
		"subject":         ev.Subject,
		"timestampMillis": ev.TimestampMillis,
		// Discord / Slack / generic webhook compatibility
		"content": summary,
		"text":    summary,
	})
	if err != nil {
		return err
	}
	reqCtx, cancel := context.WithTimeout(ctx, 5*time.Second)
	defer cancel()
	req, err := http.NewRequestWithContext(reqCtx, http.MethodPost, targetURL, bytes.NewReader(body))
	if err != nil {
		return err
	}
	req.Header.Set("Content-Type", "application/json")
	resp, err := m.httpCli.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 4096))
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		return fmt.Errorf("HTTP %d", resp.StatusCode)
	}
	return nil
}

func (m *AlertManager) TestWebhook(ctx context.Context, rawURL string, lang ...string) error {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	url := strings.TrimSpace(rawURL)
	if url == "" {
		m.mu.Lock()
		url = m.cfg.WebhookURL
		m.mu.Unlock()
	}
	if url == "" {
		return fmt.Errorf("%s", trMsg(l, "webhook URL is required", "webhook URL girilmedi", "必须填写 webhook URL"))
	}
	if !strings.HasPrefix(url, "https://") && !strings.HasPrefix(url, "http://") {
		return fmt.Errorf("%s", trMsg(l, "webhook URL must start with http:// or https://", "webhook URL http:// veya https:// ile başlamalı", "webhook URL 必须以 http:// 或 https:// 开头"))
	}
	ev := AlertEvent{
		ID:              fmt.Sprintf("%d-test", time.Now().UnixMilli()),
		TimestampMillis: time.Now().UnixMilli(),
		Kind:            "test",
		Severity:        "info",
		Title:           trMsg(l, "Test Alert", "Test Bildirimi", "测试告警"),
		Message:         trMsg(l, "Pocket Router webhook connection verified successfully.", "Pocket Router webhook bağlantısı başarıyla doğrulandı.", "Pocket Router webhook 连接验证成功。"),
		Subject:         "webhook",
	}
	return m.postWebhookPayload(ctx, url, ev)
}

func (m *AlertManager) Snapshot() []AlertEvent {
	m.mu.Lock()
	defer m.mu.Unlock()
	out := make([]AlertEvent, len(m.entries))
	copy(out, m.entries)
	return out
}

func (m *AlertManager) Clear() {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.entries = nil
	m.dedup = make(map[string]bool)
	m.saveLocked()
}
