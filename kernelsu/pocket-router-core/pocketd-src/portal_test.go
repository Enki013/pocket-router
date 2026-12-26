package main

import (
	"net/http"
	"net/http/httptest"
	"net/url"
	"strings"
	"testing"
	"time"
)

func TestNormalizePortalConfigAndVoucherGen(t *testing.T) {
	code := generateVoucherCode()
	if !voucherCodePattern.MatchString(code) || len(code) != 9 || code[4] != '-' {
		t.Fatalf("unexpected voucher code: %q", code)
	}
	cfg, err := normalizePortalConfig(PortalConfig{
		Enabled:        true,
		Mode:           "both",
		Title:          "Test",
		SessionMinutes: 120,
		BypassMACs:     []string{"AA:BB:CC:DD:EE:01", "aa:bb:cc:dd:ee:01"},
		Vouchers: []PortalVoucher{
			{Code: "test-1234", Label: "Misafir", DurationMinutes: 30, MaxUses: 2, Enabled: true},
		},
	})
	if err != nil {
		t.Fatalf("normalizePortalConfig: %v", err)
	}
	if len(cfg.BypassMACs) != 1 || cfg.BypassMACs[0] != "aa:bb:cc:dd:ee:01" {
		t.Fatalf("unexpected bypass: %+v", cfg.BypassMACs)
	}
	if len(cfg.Vouchers) != 1 || cfg.Vouchers[0].Code != "TEST-1234" {
		t.Fatalf("unexpected vouchers: %+v", cfg.Vouchers)
	}

	nat := buildPortalNATRules("10.65.176.16", nil, cfg.BypassMACs)
	if len(nat) != 3 || !strings.Contains(strings.Join(nat[2], " "), "10.65.176.16:8088") {
		t.Fatalf("unexpected NAT rules: %+v", nat)
	}
	v4, v6 := buildPortalFwdRules(cfg.BypassMACs, true)
	if len(v4) < 5 || len(v6) < 6 {
		t.Fatalf("unexpected FWD rules: v4=%d v6=%d", len(v4), len(v6))
	}
}

func TestPortalServerVoucherFlowAndExpiry(t *testing.T) {
	now := time.Unix(1700000000, 0)
	ps := newPortalServer(t.TempDir())
	ps.nowFn = func() time.Time { return now }
	ps.hotspotIP = "10.65.176.16"
	ps.ipToMAC = map[string]string{"10.65.176.50": "aa:bb:cc:dd:ee:50"}
	ps.arpLookupFn = func(string) string { return "" }
	ps.cfg = PortalConfig{
		Enabled:        true,
		Mode:           "voucher",
		Title:          "Guest <Net>",
		Message:        "Enter code",
		SessionMinutes: 60,
		Vouchers: []PortalVoucher{
			{Code: "ABCD-EFGH", DurationMinutes: 10, MaxUses: 1, Enabled: true},
		},
	}

	h := ps.Handler()

	// 1) Unauthorized captive probe -> 302 to /portal
	req := httptest.NewRequest(http.MethodGet, "http://connectivitycheck.gstatic.com/generate_204", nil)
	req.RemoteAddr = "10.65.176.50:12345"
	rr := httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusFound || !strings.Contains(rr.Header().Get("Location"), "/portal") {
		t.Fatalf("expected 302 to /portal, got %d loc=%q", rr.Code, rr.Header().Get("Location"))
	}

	// 2) Portal page escapes HTML title
	req = httptest.NewRequest(http.MethodGet, "http://10.65.176.16:8088/portal", nil)
	req.RemoteAddr = "10.65.176.50:12345"
	rr = httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK || !strings.Contains(rr.Body.String(), "Guest &lt;Net&gt;") {
		t.Fatalf("unexpected portal page: %d", rr.Code)
	}

	// 3) Bad voucher -> 403
	form := url.Values{"code": {"WRONG"}}
	req = httptest.NewRequest(http.MethodPost, "http://10.65.176.16:8088/portal/auth", strings.NewReader(form.Encode()))
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.RemoteAddr = "10.65.176.50:12345"
	rr = httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusForbidden {
		t.Fatalf("expected 403 for bad voucher, got %d", rr.Code)
	}

	// 4) Valid voucher -> 200 and authorizes MAC
	form = url.Values{"code": {"abcd-efgh"}}
	req = httptest.NewRequest(http.MethodPost, "http://10.65.176.16:8088/portal/auth", strings.NewReader(form.Encode()))
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.RemoteAddr = "10.65.176.50:12345"
	rr = httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("expected 200 for valid voucher, got %d", rr.Code)
	}

	// 5) Reusing exhausted voucher -> 403
	rr = httptest.NewRecorder()
	req = httptest.NewRequest(http.MethodPost, "http://10.65.176.16:8088/portal/auth", strings.NewReader(form.Encode()))
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.RemoteAddr = "10.65.176.50:12345"
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusForbidden {
		t.Fatalf("expected 403 for exhausted voucher, got %d", rr.Code)
	}

	// 6) Authorized probe -> 204
	req = httptest.NewRequest(http.MethodGet, "http://connectivitycheck.gstatic.com/generate_204", nil)
	req.RemoteAddr = "10.65.176.50:12345"
	rr = httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusNoContent {
		t.Fatalf("expected 204 for authorized client, got %d", rr.Code)
	}

	// 7) Expiry clears session
	now = now.Add(11 * time.Minute)
	if auth := ps.AuthorizedMACs(now.Unix()); len(auth) != 0 {
		t.Fatalf("expected expired session cleared, got %+v", auth)
	}
}

func TestPortalLocalizationToggleAndFormLang(t *testing.T) {
	ps := newPortalServer(t.TempDir())
	ps.ipToMAC = map[string]string{"10.65.176.50": "aa:bb:cc:dd:ee:50"}
	ps.arpLookupFn = func(string) string { return "" }
	ps.cfg = PortalConfig{
		Enabled:        true,
		Mode:           "both",
		Title:          defaultPortalTitleTR, // old persisted Turkish default should still localize
		Message:        defaultPortalMessageTR,
		SessionMinutes: 60,
	}
	h := ps.Handler()

	// English default renders EN title, button, and lang toggle
	req := httptest.NewRequest(http.MethodGet, "http://10.65.176.16:8088/portal", nil)
	req.RemoteAddr = "10.65.176.50:12345"
	rr := httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	bodyEN := rr.Body.String()
	if !strings.Contains(bodyEN, `<html lang="en">`) ||
		!strings.Contains(bodyEN, "Guest Wi-Fi Access") ||
		!strings.Contains(bodyEN, "Connect with code") ||
		!strings.Contains(bodyEN, `?lang=tr`) {
		t.Fatalf("unexpected EN portal HTML: %s", bodyEN)
	}

	// Turkish query param renders TR title, button, and lang toggle
	req = httptest.NewRequest(http.MethodGet, "http://10.65.176.16:8088/portal?lang=tr", nil)
	req.RemoteAddr = "10.65.176.50:12345"
	rr = httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	bodyTR := rr.Body.String()
	if !strings.Contains(bodyTR, `<html lang="tr">`) ||
		!strings.Contains(bodyTR, "Misafir Wi-Fi Erişimi") ||
		!strings.Contains(bodyTR, "Kod ile bağlan") ||
		!strings.Contains(bodyTR, `?lang=en`) {
		t.Fatalf("unexpected TR portal HTML: %s", bodyTR)
	}

	// Form submission preserves lang=tr in error response
	form := url.Values{"lang": {"tr"}, "code": {"BAD"}}
	req = httptest.NewRequest(http.MethodPost, "http://10.65.176.16:8088/portal/auth", strings.NewReader(form.Encode()))
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.RemoteAddr = "10.65.176.50:12345"
	rr = httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusForbidden || !strings.Contains(rr.Body.String(), "Geçersiz erişim kodu.") {
		t.Fatalf("expected TR error message, got %d %s", rr.Code, rr.Body.String())
	}

	// Form submission preserves lang=en in error response
	form = url.Values{"lang": {"en"}, "code": {"BAD"}}
	req = httptest.NewRequest(http.MethodPost, "http://10.65.176.16:8088/portal/auth", strings.NewReader(form.Encode()))
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req.RemoteAddr = "10.65.176.50:12345"
	rr = httptest.NewRecorder()
	h.ServeHTTP(rr, req)
	if rr.Code != http.StatusForbidden || !strings.Contains(rr.Body.String(), "Invalid access code.") {
		t.Fatalf("expected EN error message, got %d %s", rr.Code, rr.Body.String())
	}
}

func TestLocalizePortalCopyChineseDefaults(t *testing.T) {
	title, msg := localizePortalCopy("en", defaultPortalTitleZH, defaultPortalMessageZH)
	if title != defaultPortalTitleEN || msg != defaultPortalMessageEN {
		t.Fatalf("expected EN defaults for stored ZH copy, got %q / %q", title, msg)
	}
	title, msg = localizePortalCopy("tr", defaultPortalTitleZH, defaultPortalMessageZH)
	if title != defaultPortalTitleTR || msg != defaultPortalMessageTR {
		t.Fatalf("expected TR defaults for stored ZH copy, got %q / %q", title, msg)
	}
	title, msg = localizePortalCopy("zh", defaultPortalTitleEN, defaultPortalMessageEN)
	if title != defaultPortalTitleZH || msg != defaultPortalMessageZH {
		t.Fatalf("expected ZH defaults for stored EN copy, got %q / %q", title, msg)
	}
	title, msg = localizePortalCopy("en", "My Custom Lobby", "Welcome guests")
	if title != "My Custom Lobby" || msg != "Welcome guests" {
		t.Fatalf("custom portal copy should be preserved, got %q / %q", title, msg)
	}
}

func TestPortalServerSyncBindsHotspotIPOnly(t *testing.T) {
	ps := newPortalServer(t.TempDir())
	defer ps.Stop()

	cfg := PortalConfig{Enabled: true, Mode: "clickthrough", SessionMinutes: 60}

	// No hotspot IP -> must not bind a wildcard listener.
	active, err := ps.Sync(cfg, "", nil)
	if err != nil || active {
		t.Fatalf("expected inactive with empty hotspotIP, got active=%v err=%v", active, err)
	}
	if ps.boundAddr != "" {
		t.Fatalf("expected empty boundAddr, got %q", ps.boundAddr)
	}

	// Loopback hotspot IP -> binds strictly to 127.0.0.1:8088, not 0.0.0.0:8088.
	active, err = ps.Sync(cfg, "127.0.0.1", nil)
	if err != nil || !active {
		t.Fatalf("expected active on 127.0.0.1, got active=%v err=%v", active, err)
	}
	if ps.boundAddr != "127.0.0.1:8088" {
		t.Fatalf("expected boundAddr=127.0.0.1:8088, got %q", ps.boundAddr)
	}

	// Stop clears boundAddr cleanly.
	ps.Stop()
	if ps.boundAddr != "" || ps.server != nil || ps.listener != nil {
		t.Fatalf("expected cleared listener state after Stop, got addr=%q", ps.boundAddr)
	}
}
