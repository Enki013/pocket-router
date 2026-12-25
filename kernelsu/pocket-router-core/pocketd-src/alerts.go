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
	"strconv"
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
	ID              string            `json:"id"`
	TimestampMillis int64             `json:"timestampMillis"`
	Kind            string            `json:"kind"`     // "quota_80" | "quota_100" | "global_quota_80" | "global_quota_100" | "unknown_client" | "wan_failover" | "wan_recovered"
	Severity        string            `json:"severity"` // "info" | "warn" | "error"
	Title           string            `json:"title"`
	Message         string            `json:"message"`
	Subject         string            `json:"subject,omitempty"`
	Params          map[string]string `json:"params,omitempty"`
	DedupKey        string            `json:"-"`
	WebhookSent     bool              `json:"webhookSent"`
	WebhookError    string            `json:"webhookError,omitempty"`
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
	m.EmitWithParams(kind, severity, title, message, subject, dedupKey, nil)
}

// EmitWithParams stores an alert together with structured parameters used to
// render localized titles and messages when the alert feed is requested.
func (m *AlertManager) EmitWithParams(kind, severity, title, message, subject, dedupKey string, params map[string]string) {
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
	var copiedParams map[string]string
	if len(params) > 0 {
		copiedParams = make(map[string]string, len(params))
		for k, v := range params {
			copiedParams[k] = v
		}
	}
	ev := AlertEvent{
		ID:              fmt.Sprintf("%d-%s", nowMs, kind),
		TimestampMillis: nowMs,
		Kind:            kind,
		Severity:        severity,
		Title:           title,
		Message:         message,
		Subject:         subject,
		Params:          copiedParams,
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

// SnapshotForLang returns localized copies of the stored alerts. Stored
// title/message remain the English originals used for webhook delivery.
func (m *AlertManager) SnapshotForLang(lang string) []AlertEvent {
	out := m.Snapshot()
	for i := range out {
		out[i] = localizeAlertEvent(out[i], lang)
	}
	return out
}

func alertParamInt(params map[string]string, key string) int {
	n, _ := strconv.Atoi(params[key])
	return n
}

func alertPeriodLabel(period, lang string) string {
	switch period {
	case "daily":
		return trMsg(lang, "daily", "Günlük", "每日")
	case "weekly":
		return trMsg(lang, "weekly", "Haftalık", "每周")
	case "monthly":
		return trMsg(lang, "monthly", "Aylık", "每月")
	case "custom":
		return trMsg(lang, "custom", "Özel", "自定义")
	case "total":
		return trMsg(lang, "total", "Toplam", "总计")
	default:
		return period
	}
}

func localizeAlertEvent(ev AlertEvent, lang string) AlertEvent {
	if lang != "tr" && lang != "zh" {
		return ev
	}
	p := ev.Params
	if len(p) == 0 {
		return ev
	}
	switch ev.Kind {
	case "quota_100":
		pct := alertParamInt(p, "pct")
		ev.Title = trMsg(lang, ev.Title, "Cihaz Kotası Tükendi", "设备流量配额已用尽")
		ev.Message = trMsg(lang, ev.Message,
			fmt.Sprintf("Cihaz %s, %s kotasını tüketti (%%%d).", p["mac"], alertPeriodLabel(p["period"], lang), pct),
			fmt.Sprintf("设备 %s 的%s配额已用尽（已使用 %d%%）。", p["mac"], alertPeriodLabel(p["period"], lang), pct),
		)
	case "quota_80":
		pct := alertParamInt(p, "pct")
		ev.Title = trMsg(lang, ev.Title, "Cihaz Kotası %80'e Ulaştı", "设备流量配额已用到 80%")
		ev.Message = trMsg(lang, ev.Message,
			fmt.Sprintf("Cihaz %s, %s kotasının %%%d'ini kullandı.", p["mac"], alertPeriodLabel(p["period"], lang), pct),
			fmt.Sprintf("设备 %s 已使用%s配额的 %d%%。", p["mac"], alertPeriodLabel(p["period"], lang), pct),
		)
	case "global_quota_100":
		pct := alertParamInt(p, "pct")
		ev.Title = trMsg(lang, ev.Title, "Paylaşılan Hotspot Kotası Tükendi", "共享热点配额已用尽")
		ev.Message = trMsg(lang, ev.Message,
			fmt.Sprintf("Paylaşılan %s kotası sınırına ulaşıldı (%%%d).", alertPeriodLabel(p["period"], lang), pct),
			fmt.Sprintf("共享%s配额已达到上限（%d%%）。", alertPeriodLabel(p["period"], lang), pct),
		)
	case "global_quota_80":
		pct := alertParamInt(p, "pct")
		ev.Title = trMsg(lang, ev.Title, "Paylaşılan Hotspot Kotası %80'e Ulaştı", "共享热点配额已用到 80%")
		ev.Message = trMsg(lang, ev.Message,
			fmt.Sprintf("Paylaşılan %s kotasının %%%d'i kullanıldı.", alertPeriodLabel(p["period"], lang), pct),
			fmt.Sprintf("共享%s配额已使用 %d%%。", alertPeriodLabel(p["period"], lang), pct),
		)
	case "unknown_client":
		mac, ip := p["mac"], p["ip"]
		if p["blocked"] == "true" {
			ev.Title = trMsg(lang, ev.Title, "Bilinmeyen Cihaz Otomatik Engellendi", "未知设备已自动阻止")
			ev.Message = trMsg(lang, ev.Message,
				fmt.Sprintf("%s (%s) otomatik olarak engellendi.", mac, ip),
				fmt.Sprintf("%s（%s）已被自动阻止。", mac, ip),
			)
		} else {
			ev.Title = trMsg(lang, ev.Title, "Yeni Bilinmeyen Cihaz Bağlandı", "发现新的未知设备")
			ev.Message = trMsg(lang, ev.Message,
				fmt.Sprintf("%s (%s) hotspot ağına katıldı.", mac, ip),
				fmt.Sprintf("%s（%s）已连接到热点网络。", mac, ip),
			)
		}
	case "wan_failover":
		ev.Title = trMsg(lang, ev.Title, "WAN Yedeğe Geçti", "WAN 已切换到备用线路")
		if p["reason"] == "unresponsive" {
			ev.Message = trMsg(lang, ev.Message,
				fmt.Sprintf("%s yanıt vermedi (%d başarısız deneme); yedek: %s", p["primary"], alertParamInt(p, "failures"), p["backup"]),
				fmt.Sprintf("%s 无响应（连续失败 %d 次），已切换到备用线路：%s", p["primary"], alertParamInt(p, "failures"), p["backup"]),
			)
		} else {
			ev.Message = trMsg(lang, ev.Message,
				fmt.Sprintf("Birincil WAN (%s) kullanılamıyor; yedek: %s", p["primary"], p["backup"]),
				fmt.Sprintf("主 WAN（%s）不可用，已切换到备用线路：%s", p["primary"], p["backup"]),
			)
		}
	case "wan_recovered":
		ev.Title = trMsg(lang, ev.Title, "Birincil WAN Geri Döndü", "主 WAN 已恢复")
		ev.Message = trMsg(lang, ev.Message,
			fmt.Sprintf("%s tekrar erişilebilir (%d ms)", p["primary"], alertParamInt(p, "ms")),
			fmt.Sprintf("%s 已恢复连接（%d ms）", p["primary"], alertParamInt(p, "ms")),
		)
	}
	return ev
}

func (m *AlertManager) Clear() {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.entries = nil
	m.dedup = make(map[string]bool)
	m.saveLocked()
}
