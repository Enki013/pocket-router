package main

import (
	"bytes"
	"context"
	"encoding/hex"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"testing"
)

func TestPBKDF2SHA256Vector(t *testing.T) {
	// RFC 7914 / standard PBKDF2-HMAC-SHA256 test vector:
	// password="password", salt="salt", c=1, dkLen=32
	got := pbkdf2SHA256([]byte("password"), []byte("salt"), 1, 32)
	want := "120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b"
	if hex.EncodeToString(got) != want {
		t.Fatalf("pbkdf2SHA256 mismatch: got %x want %s", got, want)
	}
}

func TestIsAllowedLanPeer(t *testing.T) {
	cases := []struct {
		remote string
		hsIP   string
		prefix int
		want   bool
	}{
		{"127.0.0.1:54321", "10.65.176.16", 24, true},
		{"[::1]:54321", "10.65.176.16", 24, true},
		{"10.65.176.121:44444", "10.65.176.16", 24, true},
		{"10.65.176.16:44444", "10.65.176.16", 24, true},
		{"10.65.177.12:44444", "10.65.176.16", 24, false},
		{"192.168.1.5:44444", "10.65.176.16", 24, false},
		{"10.65.176.121:44444", "", 24, false},
		{"invalid", "10.65.176.16", 24, false},
	}
	for _, tc := range cases {
		if got := isAllowedLanPeer(tc.remote, tc.hsIP, tc.prefix); got != tc.want {
			t.Errorf("isAllowedLanPeer(%q, %q, %d) = %v, want %v", tc.remote, tc.hsIP, tc.prefix, got, tc.want)
		}
	}
}

func newTestWebPanelEngine(t *testing.T, dir string) *Engine {
	t.Helper()
	eng := newEngine(dir, dir)
	t.Cleanup(eng.waitBackgroundTasks)
	return eng
}

func TestWebPanelSetupLoginLockoutCSRFAndState(t *testing.T) {
	dir := t.TempDir()
	eng := newTestWebPanelEngine(t, dir)
	wm := eng.webPanel
	handler := wm.handler()

	// 1. /api/auth before setup
	req := httptest.NewRequest(http.MethodGet, "/api/auth", nil)
	req.RemoteAddr = "127.0.0.1:12345"
	rr := httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("GET /api/auth status = %d", rr.Code)
	}
	var authResp map[string]any
	_ = json.Unmarshal(rr.Body.Bytes(), &authResp)
	if authResp["passwordConfigured"] != false || authResp["authenticated"] != false {
		t.Fatalf("unexpected initial auth state: %v", authResp)
	}

	// 2. First-time setup succeeds and issues session cookie + csrfToken
	req = httptest.NewRequest(http.MethodPost, "/api/setup", bytes.NewBufferString(`{"password":"secretpassword"}`))
	req.RemoteAddr = "127.0.0.1:12345"
	rr = httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("POST /api/setup status = %d body=%s", rr.Code, rr.Body.String())
	}
	var setupResp map[string]any
	_ = json.Unmarshal(rr.Body.Bytes(), &setupResp)
	csrf, _ := setupResp["csrfToken"].(string)
	if csrf == "" {
		t.Fatalf("missing csrfToken after setup")
	}
	cookies := rr.Result().Cookies()
	if len(cookies) == 0 {
		t.Fatalf("missing pr_session cookie after setup")
	}

	// 3. Second setup attempt is rejected with 403
	req = httptest.NewRequest(http.MethodPost, "/api/setup", bytes.NewBufferString(`{"password":"anotherpassword"}`))
	req.RemoteAddr = "127.0.0.1:12345"
	rr = httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusForbidden {
		t.Fatalf("second /api/setup expected 403, got %d", rr.Code)
	}

	// 4. GET /api/state succeeds with session cookie
	req = httptest.NewRequest(http.MethodGet, "/api/state", nil)
	req.RemoteAddr = "127.0.0.1:12345"
	req.AddCookie(cookies[0])
	rr = httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("GET /api/state status = %d body=%s", rr.Code, rr.Body.String())
	}
	if !strings.Contains(rr.Body.String(), `"webPanel"`) {
		t.Fatalf("expected webPanel key in /api/state")
	}

	// 5. Mutating POST without CSRF is forbidden
	req = httptest.NewRequest(http.MethodPost, "/api/client/name", bytes.NewBufferString(`{"mac":"aa:bb:cc:dd:ee:ff","name":"Test"}`))
	req.RemoteAddr = "127.0.0.1:12345"
	req.AddCookie(cookies[0])
	rr = httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusForbidden {
		t.Fatalf("POST without CSRF expected 403, got %d", rr.Code)
	}

	// 6. Mutating POST with valid CSRF succeeds
	req = httptest.NewRequest(http.MethodPost, "/api/client/name", bytes.NewBufferString(`{"mac":"aa:bb:cc:dd:ee:ff","name":"Laptop"}`))
	req.RemoteAddr = "127.0.0.1:12345"
	req.Header.Set("X-CSRF-Token", csrf)
	req.AddCookie(cookies[0])
	rr = httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("POST with CSRF status = %d body=%s", rr.Code, rr.Body.String())
	}
	if got := loadDeviceNames(dir)["aa:bb:cc:dd:ee:ff"]; got != "Laptop" {
		t.Fatalf("expected saved name Laptop, got %q", got)
	}

	// 7. Backup export & restore round-trip
	req = httptest.NewRequest(http.MethodGet, "/api/backup?counters=0", nil)
	req.RemoteAddr = "127.0.0.1:12345"
	req.AddCookie(cookies[0])
	rr = httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("GET /api/backup status = %d", rr.Code)
	}
	backupJSON := rr.Body.Bytes()
	_ = saveDeviceName(dir, "aa:bb:cc:dd:ee:ff", "")
	req = httptest.NewRequest(http.MethodPost, "/api/backup/restore", bytes.NewReader(backupJSON))
	req.RemoteAddr = "127.0.0.1:12345"
	req.Header.Set("X-CSRF-Token", csrf)
	req.AddCookie(cookies[0])
	rr = httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("POST /api/backup/restore status = %d body=%s", rr.Code, rr.Body.String())
	}
	if got := loadDeviceNames(dir)["aa:bb:cc:dd:ee:ff"]; got != "Laptop" {
		t.Fatalf("expected restored name Laptop, got %q", got)
	}

	// 7b. Client TTL maps ipv6HopLimit -> IPv6Hop and /api/network accepts string blockedPorts
	req = httptest.NewRequest(http.MethodPost, "/api/client/ttl", bytes.NewBufferString(`{"mac":"aa:bb:cc:dd:ee:ff","ipv4Mode":"custom","ipv4Ttl":64,"ipv6Mode":"custom","ipv6HopLimit":128}`))
	req.RemoteAddr = "127.0.0.1:12345"
	req.Header.Set("X-CSRF-Token", csrf)
	req.AddCookie(cookies[0])
	rr = httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("POST /api/client/ttl status = %d body=%s", rr.Code, rr.Body.String())
	}
	if got := wm.readTTLClientMap()["aa:bb:cc:dd:ee:ff"].IPv6Hop; got != 128 {
		t.Fatalf("expected IPv6Hop=128, got %d", got)
	}

	_ = writeNetworkConfig(dir, NetworkConfig{
		Firewall: FirewallConfig{
			AllowWebPanel:    true,
			WebPanelPort:     8080,
			AllowlistClients: []string{"11:22:33:44:55:66"},
		},
	})
	req = httptest.NewRequest(http.MethodPost, "/api/network", bytes.NewBufferString(`{"firewall":{"clientIsolation":true,"allowWebPanel":true,"blockedPorts":"23, 445"}}`))
	req.RemoteAddr = "127.0.0.1:12345"
	req.Header.Set("X-CSRF-Token", csrf)
	req.AddCookie(cookies[0])
	rr = httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("POST /api/network firewall string ports status = %d body=%s", rr.Code, rr.Body.String())
	}
	nc, _ := loadNetworkConfig(dir)
	if len(nc.Firewall.BlockedPorts) != 2 || nc.Firewall.BlockedPorts[0] != 23 || nc.Firewall.BlockedPorts[1] != 445 {
		t.Fatalf("unexpected blockedPorts: %v", nc.Firewall.BlockedPorts)
	}
	if len(nc.Firewall.AllowlistClients) != 1 || nc.Firewall.AllowlistClients[0] != "11:22:33:44:55:66" {
		t.Fatalf("expected allowlistClients preserved, got %v", nc.Firewall.AllowlistClients)
	}

	// 8. Five wrong login attempts trigger 429 lockout
	for i := 0; i < 5; i++ {
		req = httptest.NewRequest(http.MethodPost, "/api/login", bytes.NewBufferString(`{"password":"wrongpassword"}`))
		req.RemoteAddr = "127.0.0.1:22222"
		rr = httptest.NewRecorder()
		handler.ServeHTTP(rr, req)
		if rr.Code != http.StatusUnauthorized {
			t.Fatalf("attempt %d expected 401, got %d", i+1, rr.Code)
		}
	}
	req = httptest.NewRequest(http.MethodPost, "/api/login", bytes.NewBufferString(`{"password":"secretpassword"}`))
	req.RemoteAddr = "127.0.0.1:22222"
	rr = httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusTooManyRequests {
		t.Fatalf("expected 429 lockout, got %d", rr.Code)
	}
}

func TestWebPanelTLSGeneration(t *testing.T) {
	dir := t.TempDir()
	b, err := loadOrCreateWebPanelTLS(dir, []string{"10.65.176.16"}, false)
	if err != nil {
		t.Fatalf("loadOrCreateWebPanelTLS: %v", err)
	}
	if len(b.certPEM) == 0 || !strings.Contains(b.fingerprint, ":") || !b.ipSet["10.65.176.16"] {
		t.Fatalf("unexpected TLS bundle: fp=%q ipSet=%v", b.fingerprint, b.ipSet)
	}
	b2, err := loadOrCreateWebPanelTLS(dir, []string{"10.65.176.16"}, false)
	if err != nil || b2.fingerprint != b.fingerprint {
		t.Fatalf("expected cached cert with same fingerprint, err=%v", err)
	}
}

func TestControlAPIWebPanelConfigAndLogs(t *testing.T) {
	dir := t.TempDir()
	eng := newTestWebPanelEngine(t, dir)
	token := readOrCreateAPIToken(dir)
	handler := newAPIHandler(eng, token)

	eng.recordAudit("Web", "Test", "detail", true)
	_ = atomicWrite(dir+"/pocketd.err", "sample err line\n", 0644)

	// GET /api/logs
	req := httptest.NewRequest(http.MethodGet, "/api/logs", nil)
	req.Header.Set("X-Pocket-Token", token)
	rr := httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK || !strings.Contains(rr.Body.String(), "sample err line") {
		t.Fatalf("GET /api/logs failed: %d %s", rr.Code, rr.Body.String())
	}

	// POST /api/logs/clear
	req = httptest.NewRequest(http.MethodPost, "/api/logs/clear", bytes.NewBufferString(`{"target":"all"}`))
	req.Header.Set("X-Pocket-Token", token)
	rr = httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("POST /api/logs/clear failed: %d %s", rr.Code, rr.Body.String())
	}
	if sz, _ := readDaemonErrInfo(dir, 10); sz != 0 {
		t.Fatalf("expected cleared pocketd.err, got %d bytes", sz)
	}
	if len(loadAuditLog(dir, 10)) != 0 {
		t.Fatalf("expected cleared audit log")
	}

	// POST /api/webpanel/config sets password + port + autoStart
	req = httptest.NewRequest(http.MethodPost, "/api/webpanel/config", bytes.NewBufferString(`{"autoStart":true,"port":8899,"password":"mynewpassword"}`))
	req.Header.Set("X-Pocket-Token", token)
	rr = httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusOK {
		t.Fatalf("POST /api/webpanel/config failed: %d %s", rr.Code, rr.Body.String())
	}
	cfg := loadWebPanelConfig(dir)
	if !cfg.AutoStart || cfg.Port != 8899 || !verifyWebPanelPassword(cfg, "mynewpassword") {
		t.Fatalf("unexpected persisted webpanel config: %+v", cfg)
	}
}

func TestReqLangPrecedenceAndLocalization(t *testing.T) {
	// 1. Default is "en"
	r := httptest.NewRequest(http.MethodGet, "/api/state", nil)
	if got := reqLang(r); got != "en" {
		t.Fatalf("default reqLang = %q, want en", got)
	}

	// 2. Accept-Language picks "tr"
	r = httptest.NewRequest(http.MethodGet, "/api/state", nil)
	r.Header.Set("Accept-Language", "tr-TR,tr;q=0.9,en;q=0.8")
	if got := reqLang(r); got != "tr" {
		t.Fatalf("Accept-Language reqLang = %q, want tr", got)
	}

	// 3. Query ?lang= overrides Accept-Language
	r = httptest.NewRequest(http.MethodGet, "/api/state?lang=en", nil)
	r.Header.Set("Accept-Language", "tr-TR,tr;q=0.9")
	if got := reqLang(r); got != "en" {
		t.Fatalf("query lang override = %q, want en", got)
	}

	// 4. X-Lang header overrides query param and Accept-Language
	r = httptest.NewRequest(http.MethodGet, "/api/state?lang=en", nil)
	r.Header.Set("Accept-Language", "en-US")
	r.Header.Set("X-Lang", "tr")
	if got := reqLang(r); got != "tr" {
		t.Fatalf("X-Lang override = %q, want tr", got)
	}

	// 5. Verify localized helper labels and HTTP responses (en & tr)
	if got := quotaPeriodLabel("daily", "en"); got != "Daily" {
		t.Fatalf("quotaPeriodLabel(daily, en) = %q", got)
	}
	if got := quotaPeriodLabel("daily", "tr"); got != "Günlük" {
		t.Fatalf("quotaPeriodLabel(daily, tr) = %q", got)
	}
	if got := quotaActionLabel("throttle", "en"); got != "Throttle speed" {
		t.Fatalf("quotaActionLabel(throttle, en) = %q", got)
	}
	if got := quotaActionLabel("throttle", "tr"); got != "Hızı düşür" {
		t.Fatalf("quotaActionLabel(throttle, tr) = %q", got)
	}

	dir := t.TempDir()
	eng := newTestWebPanelEngine(t, dir)
	h := eng.webPanel.handler()

	reqEN := httptest.NewRequest(http.MethodGet, "/api/state", nil)
	reqEN.RemoteAddr = "127.0.0.1:12345"
	reqEN.Header.Set("X-Lang", "en")
	rrEN := httptest.NewRecorder()
	h.ServeHTTP(rrEN, reqEN)
	if rrEN.Code != http.StatusUnauthorized || !strings.Contains(rrEN.Body.String(), "Session required.") {
		t.Fatalf("expected English 401 message, got %d %s", rrEN.Code, rrEN.Body.String())
	}

	reqTR := httptest.NewRequest(http.MethodGet, "/api/state", nil)
	reqTR.RemoteAddr = "127.0.0.1:12345"
	reqTR.Header.Set("X-Lang", "tr")
	rrTR := httptest.NewRecorder()
	h.ServeHTTP(rrTR, reqTR)
	if rrTR.Code != http.StatusUnauthorized || !strings.Contains(rrTR.Body.String(), "Oturum gerekli.") {
		t.Fatalf("expected Turkish 401 message, got %d %s", rrTR.Code, rrTR.Body.String())
	}
}

func TestAttachViewerInfoAndOpenVPNLifecycle(t *testing.T) {
	dir := t.TempDir()
	eng := newTestWebPanelEngine(t, dir)
	wm := eng.webPanel

	// 1. attachViewerInfo resolves online client MAC, ignores offline stale IP, and falls back to DHCP leases
	sampleState := func() map[string]any {
		return map[string]any{
			"clients": []map[string]any{
				{"mac": "AA:BB:CC:DD:EE:01", "address": "192.168.43.10", "isOnline": true},
				{"mac": "AA:BB:CC:DD:EE:02", "address": "192.168.43.20", "isOnline": false},
			},
			"network": map[string]any{
				"status": map[string]any{
					"dhcpLeases": []any{
						map[string]any{"mac": "AA:BB:CC:DD:EE:03", "ipv4": "192.168.43.30"},
					},
				},
			},
		}
	}

	rOnline := httptest.NewRequest(http.MethodGet, "/api/state", nil)
	rOnline.RemoteAddr = "192.168.43.10:51234"
	stOnline := wm.attachViewerInfo(rOnline, sampleState())
	if stOnline["viewerIp"] != "192.168.43.10" || stOnline["viewerMac"] != "aa:bb:cc:dd:ee:01" {
		t.Fatalf("expected online viewer resolution, got ip=%v mac=%v", stOnline["viewerIp"], stOnline["viewerMac"])
	}

	rOffline := httptest.NewRequest(http.MethodGet, "/api/state", nil)
	rOffline.RemoteAddr = "192.168.43.20:51234"
	stOffline := wm.attachViewerInfo(rOffline, sampleState())
	if stOffline["viewerIp"] != "192.168.43.20" || stOffline["viewerMac"] != nil {
		t.Fatalf("expected stale offline client NOT to match viewerMac, got ip=%v mac=%v", stOffline["viewerIp"], stOffline["viewerMac"])
	}

	rLease := httptest.NewRequest(http.MethodGet, "/api/state", nil)
	rLease.RemoteAddr = "192.168.43.30:51234"
	stLease := wm.attachViewerInfo(rLease, sampleState())
	if stLease["viewerIp"] != "192.168.43.30" || stLease["viewerMac"] != "aa:bb:cc:dd:ee:03" {
		t.Fatalf("expected DHCP lease viewerMac fallback, got ip=%v mac=%v", stLease["viewerIp"], stLease["viewerMac"])
	}

	// 2. OpenVPN enable without stored profile is rejected; save -> disable -> delete lifecycle works
	handler := wm.handler()
	reqSetup := httptest.NewRequest(http.MethodPost, "/api/setup", bytes.NewBufferString(`{"password":"secretpassword"}`))
	reqSetup.RemoteAddr = "127.0.0.1:12345"
	rrSetup := httptest.NewRecorder()
	handler.ServeHTTP(rrSetup, reqSetup)
	var setupResp map[string]any
	_ = json.Unmarshal(rrSetup.Body.Bytes(), &setupResp)
	csrf, _ := setupResp["csrfToken"].(string)
	cookie := rrSetup.Result().Cookies()[0]

	postWeb := func(body string) *httptest.ResponseRecorder {
		r := httptest.NewRequest(http.MethodPost, "/api/network/openvpn", bytes.NewBufferString(body))
		r.RemoteAddr = "127.0.0.1:12345"
		r.AddCookie(cookie)
		r.Header.Set("X-CSRF-Token", csrf)
		rr := httptest.NewRecorder()
		handler.ServeHTTP(rr, r)
		return rr
	}

	if rr := postWeb(`{"openvpn":{"enabled":true,"profileName":"missing.ovpn"}}`); rr.Code != http.StatusBadRequest {
		t.Fatalf("expected 400 when enabling OpenVPN without stored profile, got %d %s", rr.Code, rr.Body.String())
	}

	if rr := postWeb(`{"openvpn":{"enabled":false,"profileName":"office.ovpn","autoRouteHotspot":true},"content":"client\nremote vpn.example.com 1194 udp\ndev tun\n"}`); rr.Code != http.StatusOK {
		t.Fatalf("save OpenVPN profile failed: %d %s", rr.Code, rr.Body.String())
	}
	if !hasStoredOpenVPNProfile(dir) {
		t.Fatalf("expected stored OpenVPN profile on disk")
	}

	if rr := postWeb(`{"delete":true}`); rr.Code != http.StatusOK {
		t.Fatalf("delete OpenVPN profile failed: %d %s", rr.Code, rr.Body.String())
	}
	if hasStoredOpenVPNProfile(dir) {
		t.Fatalf("expected OpenVPN profile removed after delete")
	}
	netCfg, _ := loadNetworkConfig(dir)
	if netCfg.OpenVPN.Enabled || netCfg.OpenVPN.ProfileName != "" || netCfg.OpenVPN.Remote != "" {
		t.Fatalf("expected default OpenVPN config after delete, got %+v", netCfg.OpenVPN)
	}
}

func TestHotspotRadioOverridePersistenceAndRestartPending(t *testing.T) {
	dir := t.TempDir()
	ovr := HotspotRadioOverride{
		ForcedBand:         5,
		ForcedFreqMhz:      5745,
		ForcedBandwidthMhz: 80,
	}
	if err := saveHotspotRadioOverride(dir, ovr); err != nil {
		t.Fatalf("saveHotspotRadioOverride failed: %v", err)
	}
	got := loadHotspotRadioOverride(dir)
	if got.ForcedBand != 5 || got.ForcedFreqMhz != 5745 || got.ForcedChannel != 149 || got.ForcedBandwidthMhz != 80 {
		t.Fatalf("unexpected loaded override: %+v", got)
	}

	// Matching live radio => no restart pending
	if computeSoftAPRestartPending(5745, "80 MHz", got) {
		t.Fatalf("expected restartPending=false when live radio matches override")
	}
	// Different live band/frequency => restart pending
	if !computeSoftAPRestartPending(2412, "20 MHz", got) {
		t.Fatalf("expected restartPending=true when live radio is still on 2412 MHz")
	}
	// Different bandwidth => restart pending
	if !computeSoftAPRestartPending(5745, "40 MHz", got) {
		t.Fatalf("expected restartPending=true when live bandwidth is 40 MHz vs forced 80 MHz")
	}
}

func TestWebPanelGlobalQuotaResetAndPortalVoucherUses(t *testing.T) {
	dir := t.TempDir()
	// Pre-populate portal_state.json before newEngine loads it
	_ = atomicWrite(filepath.Join(dir, portalStateFile), `{"sessions":[],"voucherUses":{"TEST-CODE":2}}`+"\n", 0600)
	_ = writeGlobalPolicy(dir, GlobalPolicy{
		Enabled:      true,
		Quota:        10 * 1073741824,
		Period:       "monthly",
		Action:       "block",
		ThrottleMbps: 1,
	})
	_ = writeGlobalState(dir, globalState{
		Down:          8 * 1073741824,
		Up:            4 * 1073741824,
		PeriodKey:     "2026-12",
		Exhausted:     true,
		PeriodBase:    0,
		PrevIfaceDown: 12345,
		PrevIfaceUp:   67890,
		Source:        "netdev:ap0",
	})

	eng := newTestWebPanelEngine(t, dir)
	handler := eng.webPanel.handler()

	reqSetup := httptest.NewRequest(http.MethodPost, "/api/setup", bytes.NewBufferString(`{"password":"secretpassword"}`))
	reqSetup.RemoteAddr = "127.0.0.1:12345"
	rrSetup := httptest.NewRecorder()
	handler.ServeHTTP(rrSetup, reqSetup)
	var setupResp map[string]any
	_ = json.Unmarshal(rrSetup.Body.Bytes(), &setupResp)
	csrf, _ := setupResp["csrfToken"].(string)
	cookie := rrSetup.Result().Cookies()[0]

	reqReset := httptest.NewRequest(http.MethodPost, "/api/global", bytes.NewBufferString(`{"op":"reset"}`))
	reqReset.RemoteAddr = "127.0.0.1:12345"
	reqReset.AddCookie(cookie)
	reqReset.Header.Set("X-CSRF-Token", csrf)
	rrReset := httptest.NewRecorder()
	handler.ServeHTTP(rrReset, reqReset)
	if rrReset.Code != http.StatusOK {
		t.Fatalf("expected 200 on /api/global reset, got %d %s", rrReset.Code, rrReset.Body.String())
	}

	stAfter, ok := loadGlobalState(dir)
	if !ok || stAfter.Exhausted || stAfter.PeriodBase != (12*1073741824) || stAfter.PrevIfaceDown != 12345 || stAfter.PrevIfaceUp != 67890 {
		t.Fatalf("unexpected globalState after reset: %+v", stAfter)
	}

	reqState := httptest.NewRequest(http.MethodGet, "/api/state", nil)
	reqState.RemoteAddr = "127.0.0.1:12345"
	reqState.AddCookie(cookie)
	rrState := httptest.NewRecorder()
	handler.ServeHTTP(rrState, reqState)
	if rrState.Code != http.StatusOK {
		t.Fatalf("expected 200 on /api/state, got %d %s", rrState.Code, rrState.Body.String())
	}
	var stateDoc map[string]any
	if err := json.Unmarshal(rrState.Body.Bytes(), &stateDoc); err != nil {
		t.Fatalf("unmarshal /api/state: %v", err)
	}
	gpMap, ok := stateDoc["globalPolicy"].(map[string]any)
	if !ok {
		t.Fatalf("expected globalPolicy object in /api/state, got %T (%v)", stateDoc["globalPolicy"], stateDoc["globalPolicy"])
	}
	if used, ok := gpMap["usedBytes"].(float64); !ok || used != 0 {
		t.Fatalf("expected usedBytes=0 after reset, got %v (ok=%v)", gpMap["usedBytes"], ok)
	}
	netMap, ok := stateDoc["network"].(map[string]any)
	if !ok {
		t.Fatalf("expected network object in /api/state, got %T", stateDoc["network"])
	}
	nsMap, ok := netMap["status"].(map[string]any)
	if !ok {
		t.Fatalf("expected network.status object in /api/state, got %T", netMap["status"])
	}
	usesMap, ok := nsMap["portalVoucherUses"].(map[string]any)
	if !ok {
		t.Fatalf("expected portalVoucherUses object in /api/state, got %T", nsMap["portalVoucherUses"])
	}
	if gotUses, ok := usesMap["TEST-CODE"].(float64); !ok || gotUses != 2 {
		t.Fatalf("expected portalVoucherUses[TEST-CODE]=2, got %v (ok=%v)", nsMap["portalVoucherUses"], ok)
	}
}

func TestDeleteOpenVPNProfilePreservesConfigOnLoadError(t *testing.T) {
	dir := t.TempDir()
	profilePath := filepath.Join(dir, openvpnProfileFile)
	if err := os.WriteFile(profilePath, []byte("client\nremote vpn.example 1194\n"), 0600); err != nil {
		t.Fatal(err)
	}
	cfgPath := filepath.Join(dir, "network.json")
	raw := `{"firewall":{"blockRouterAccess":true},"openvpn":{"enabled":true,"proto":"invalid-proto"}}`
	if err := os.WriteFile(cfgPath, []byte(raw), 0600); err != nil {
		t.Fatal(err)
	}
	eng := newTestWebPanelEngine(t, dir)
	if err := eng.deleteOpenVPNProfile(context.Background()); err == nil {
		t.Fatal("expected deleteOpenVPNProfile to fail when network.json fails validation")
	}
	if _, err := os.Stat(profilePath); err != nil {
		t.Fatalf("expected %s to remain intact after load error: %v", openvpnProfileFile, err)
	}
	got, err := os.ReadFile(cfgPath)
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(string(got), `"blockRouterAccess":true`) {
		t.Fatalf("expected blockRouterAccess:true preserved in network.json, got %s", string(got))
	}
}

func TestDeleteOpenVPNProfileConcurrentRace(t *testing.T) {
	dir := t.TempDir()
	eng := newTestWebPanelEngine(t, dir)
	var wg sync.WaitGroup
	for range 8 {
		wg.Add(1)
		go func() {
			defer wg.Done()
			_ = eng.deleteOpenVPNProfile(context.Background())
		}()
	}
	wg.Add(1)
	go func() {
		defer wg.Done()
		eng.stopOpenVPN()
	}()
	wg.Wait()
}

type radioRecordingRunner struct {
	mu   sync.Mutex
	cmds []string
}

func (r *radioRecordingRunner) Run(_ context.Context, name string, args ...string) (string, error) {
	r.mu.Lock()
	r.cmds = append(r.cmds, name+" "+strings.Join(args, " "))
	r.mu.Unlock()
	return "", nil
}

func TestApplyHotspotRadioConsistencyAndPersistError(t *testing.T) {
	dir := t.TempDir()
	eng := newTestWebPanelEngine(t, dir)
	rr := &radioRecordingRunner{}
	eng.runner = rr

	// Seed a forced 2.4 GHz channel override.
	if err := saveHotspotRadioOverride(dir, HotspotRadioOverride{
		ForcedFreqMhz: 2437,
		ForcedChannel: 6,
	}); err != nil {
		t.Fatal(err)
	}

	// Setting band=5 without freqMhz must clear the conflicting 2.4 GHz channel override.
	code, resp := eng.applyHotspotRadio(context.Background(), map[string]json.RawMessage{
		"band": json.RawMessage("5"),
	}, "Web", "en")
	if code != http.StatusOK || resp["ok"] != true {
		t.Fatalf("expected 200 ok for band=5, got %d %+v", code, resp)
	}
	ovr := loadHotspotRadioOverride(dir)
	if ovr.ForcedBand != 5 || ovr.ForcedFreqMhz != 0 || ovr.ForcedChannel != 0 {
		t.Fatalf("expected conflicting channel cleared, got %+v", ovr)
	}

	// Setting freqMhz=2437 without band must clear the conflicting 5 GHz band override.
	code, resp = eng.applyHotspotRadio(context.Background(), map[string]json.RawMessage{
		"freqMhz": json.RawMessage("2437"),
	}, "Web", "en")
	if code != http.StatusOK || resp["ok"] != true {
		t.Fatalf("expected 200 ok for freqMhz=2437, got %d %+v", code, resp)
	}
	ovr = loadHotspotRadioOverride(dir)
	if ovr.ForcedBand != 0 || ovr.ForcedFreqMhz != 2437 || ovr.ForcedChannel != 6 {
		t.Fatalf("expected conflicting band cleared, got %+v", ovr)
	}

	// Persistence failure must return 500 with ok=false.
	roDir := filepath.Join(t.TempDir(), "blocked-base")
	if err := os.WriteFile(roDir, []byte("not-a-dir"), 0600); err != nil {
		t.Fatal(err)
	}
	engFail := newTestWebPanelEngine(t, roDir)
	engFail.runner = rr
	code, resp = engFail.applyHotspotRadio(context.Background(), map[string]json.RawMessage{
		"band": json.RawMessage("2"),
	}, "Web", "en")
	if code != http.StatusInternalServerError || resp["ok"] != false {
		t.Fatalf("expected 500 ok=false on persist error, got %d %+v", code, resp)
	}
}

func TestDeleteOpenVPNProfileRemoveErrorPreservesNetworkConfig(t *testing.T) {
	dir := t.TempDir()
	// Make openvpn.ovpn a non-empty directory so os.Remove fails reliably even as root.
	profileDir := filepath.Join(dir, openvpnProfileFile)
	if err := os.MkdirAll(filepath.Join(profileDir, "keep"), 0700); err != nil {
		t.Fatal(err)
	}
	cfgPath := filepath.Join(dir, "network.json")
	raw := `{"openvpn":{"enabled":true,"proto":"udp","port":1194}}`
	if err := os.WriteFile(cfgPath, []byte(raw), 0600); err != nil {
		t.Fatal(err)
	}
	eng := newTestWebPanelEngine(t, dir)
	if err := eng.deleteOpenVPNProfile(context.Background()); err == nil {
		t.Fatal("expected deleteOpenVPNProfile to fail when removing openvpn.ovpn fails")
	}
	got, err := os.ReadFile(cfgPath)
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(string(got), `"enabled":true`) {
		t.Fatalf("expected network.json preserved when remove fails, got %s", string(got))
	}
}

func TestApplyHotspotRadioConcurrentNoConflict(t *testing.T) {
	dir := t.TempDir()
	eng := newTestWebPanelEngine(t, dir)
	eng.runner = &radioRecordingRunner{}

	var wg sync.WaitGroup
	for range 8 {
		wg.Add(2)
		go func() {
			defer wg.Done()
			code, resp := eng.applyHotspotRadio(context.Background(), map[string]json.RawMessage{
				"band": json.RawMessage("5"),
			}, "Web", "en")
			if code != http.StatusOK || resp["ok"] != true {
				t.Errorf("band=5 failed: %d %+v", code, resp)
			}
		}()
		go func() {
			defer wg.Done()
			code, resp := eng.applyHotspotRadio(context.Background(), map[string]json.RawMessage{
				"freqMhz": json.RawMessage("2437"),
			}, "Web", "en")
			if code != http.StatusOK || resp["ok"] != true {
				t.Errorf("freqMhz=2437 failed: %d %+v", code, resp)
			}
		}()
	}
	wg.Wait()

	ovr := loadHotspotRadioOverride(dir)
	if ovr.ForcedBand == 5 && ovr.ForcedFreqMhz == 2437 {
		t.Fatalf("conflicting band and frequency persisted concurrently: %+v", ovr)
	}
}
