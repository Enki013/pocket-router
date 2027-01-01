package main

import (
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"time"
)

const controlBaseURL = "http://127.0.0.1:47800"

func registerControlRoutes(mux *http.ServeMux, engine *Engine, requireAuth func(http.ResponseWriter, *http.Request) bool) {
	mux.HandleFunc("/api/webpanel/status", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		hsIf, _, obsErr := engine.discoverWifiHotspotState(r.Context())
		if obsErr != nil {
			hsIf, _ = engine.discoverHotspotState(r.Context())
		}
		if engine.webPanel == nil {
			writeAPIJSON(w, http.StatusOK, WebPanelStatusSnapshot{OK: false, Error: "webpanel unavailable"})
			return
		}
		writeAPIJSON(w, http.StatusOK, engine.webPanel.Status(hsIf))
	})

	mux.HandleFunc("/api/device/health", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		writeAPIJSON(w, http.StatusOK, engine.ReadDeviceHealth(r.Context()))
	})

	mux.HandleFunc("/api/hotspot/autostart", func(w http.ResponseWriter, r *http.Request) {
		if !requireAuth(w, r) {
			return
		}
		switch r.Method {
		case http.MethodGet:
			writeAPIJSON(w, http.StatusOK, engine.hotspotBootSnapshot())
		case http.MethodPost:
			var req HotspotBootConfigRequest
			if !decodeJSONBody(w, r, 4096, &req) {
				return
			}
			snap, err := engine.updateHotspotBootConfig(req, "Core", reqLang(r))
			if err != nil {
				writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
				return
			}
			writeAPIJSON(w, http.StatusOK, map[string]any{
				"ok":              true,
				"autoStartOnBoot": snap.AutoStartOnBoot,
				"delaySeconds":    snap.DelaySeconds,
				"helperAvailable": snap.HelperAvailable,
				"lastBoot":        snap.LastBoot,
			})
		default:
			w.Header().Set("Allow", "GET, POST")
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		}
	})

	mux.HandleFunc("/api/hotspot/toggle", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var body struct {
			Action string `json:"action"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		code, resp := engine.executeHotspotToggle(r.Context(), body.Action, "Core", reqLang(r))
		writeAPIJSON(w, code, resp)
	})

	mux.HandleFunc("/api/hotspot/radio", func(w http.ResponseWriter, r *http.Request) {
		if !requireAuth(w, r) {
			return
		}
		switch r.Method {
		case http.MethodGet:
			writeAPIJSON(w, http.StatusOK, map[string]any{
				"ok":       true,
				"override": loadHotspotRadioOverride(engine.base),
			})
		case http.MethodPost:
			var raw map[string]json.RawMessage
			if !decodeJSONBody(w, r, 4096, &raw) {
				return
			}
			code, resp := engine.applyHotspotRadio(r.Context(), raw, "App", reqLang(r))
			writeAPIJSON(w, code, resp)
		default:
			w.Header().Set("Allow", "GET, POST")
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		}
	})

	mux.HandleFunc("/api/webpanel/config", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var req WebPanelConfigRequest
		if !decodeJSONBody(w, r, 16384, &req) {
			return
		}
		if engine.webPanel == nil {
			writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": "webpanel unavailable"})
			return
		}
		hsIf, _ := engine.discoverHotspotState(r.Context())
		snap, err := engine.webPanel.ApplyConfig(req, hsIf)
		if err != nil {
			snap.OK = false
			snap.Error = err.Error()
			writeAPIJSON(w, http.StatusBadRequest, snap)
			return
		}
		writeAPIJSON(w, http.StatusOK, snap)
	})

	mux.HandleFunc("/api/logs", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		lines := 100
		if raw := r.URL.Query().Get("lines"); raw != "" {
			if n, err := strconv.Atoi(raw); err == nil && n > 0 && n <= 400 {
				lines = n
			}
		}
		errBytes, errText := readDaemonErrInfo(engine.base, lines)
		writeAPIJSON(w, http.StatusOK, map[string]any{
			"ok":         true,
			"errBytes":   errBytes,
			"pocketdErr": errText,
			"auditLog":   loadAuditLog(engine.base, 80),
		})
	})

	mux.HandleFunc("/api/logs/clear", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var body struct {
			Target string `json:"target"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 4096)).Decode(&body)
		switch strings.ToLower(strings.TrimSpace(body.Target)) {
		case "err":
			_ = clearDaemonErr(engine.base)
		case "audit":
			clearAuditLog(engine.base)
		default:
			_ = clearDaemonErr(engine.base)
			clearAuditLog(engine.base)
		}
		if engine.webPanel != nil {
			engine.webPanel.BumpMutation()
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "message": "Loglar temizlendi."})
	})

	mux.HandleFunc("/api/audit", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		limit := 60
		if raw := r.URL.Query().Get("limit"); raw != "" {
			if n, err := strconv.Atoi(raw); err == nil && n > 0 && n <= maxAuditEntries {
				limit = n
			}
		}
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "entries": loadAuditLog(engine.base, limit)})
	})

	mux.HandleFunc("/api/audit/record", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if !requireAuth(w, r) {
			return
		}
		var body struct {
			Source  string `json:"source"`
			Action  string `json:"action"`
			Detail  string `json:"detail"`
			Success *bool  `json:"success"`
		}
		if !decodeJSONBody(w, r, 4096, &body) {
			return
		}
		ok := body.Success == nil || *body.Success
		engine.recordAudit(body.Source, body.Action, body.Detail, ok)
		writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true})
	})

	mux.HandleFunc("/api/device-names", func(w http.ResponseWriter, r *http.Request) {
		if !requireAuth(w, r) {
			return
		}
		switch r.Method {
		case http.MethodGet:
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "names": loadDeviceNames(engine.base)})
		case http.MethodPost:
			var body struct {
				MAC     string            `json:"mac"`
				Name    string            `json:"name"`
				Replace map[string]string `json:"replace"`
			}
			if !decodeJSONBody(w, r, 65536, &body) {
				return
			}
			if body.Replace != nil {
				if err := replaceDeviceNames(engine.base, body.Replace); err != nil {
					writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
					return
				}
			} else {
				if err := saveDeviceName(engine.base, body.MAC, body.Name); err != nil {
					writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
					return
				}
			}
			if engine.webPanel != nil {
				engine.webPanel.BumpMutation()
			}
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "names": loadDeviceNames(engine.base)})
		default:
			w.Header().Set("Allow", "GET, POST")
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		}
	})
}

// runCtlCommand executes local CLI actions against the running pocketd loopback API
// (falling back to reading persisted files directly if pocketd is offline).
func runCtlCommand(base, module, cmd string) int {
	tokenBytes, _ := os.ReadFile(filepath.Join(base, "api.token"))
	token := strings.TrimSpace(string(tokenBytes))
	clientTimeout := 4 * time.Second
	switch cmd {
	case "health":
		clientTimeout = time.Second
	case "hotspot-start", "hotspot-stop", "hotspot-restart":
		clientTimeout = 28 * time.Second
	}
	client := &http.Client{Timeout: clientTimeout}

	call := func(method, path string, payload any) (int, []byte, error) {
		var bodyReader io.Reader
		if payload != nil {
			b, err := json.Marshal(payload)
			if err != nil {
				return 0, nil, err
			}
			bodyReader = bytes.NewReader(b)
		}
		req, err := http.NewRequest(method, controlBaseURL+path, bodyReader)
		if err != nil {
			return 0, nil, err
		}
		if token != "" {
			req.Header.Set("X-Pocket-Token", token)
		}
		if payload != nil {
			req.Header.Set("Content-Type", "application/json")
		}
		resp, err := client.Do(req)
		if err != nil {
			return 0, nil, err
		}
		defer resp.Body.Close()
		data, err := io.ReadAll(io.LimitReader(resp.Body, 256*1024))
		return resp.StatusCode, data, err
	}

	printJSON := func(v any) {
		b, _ := json.Marshal(v)
		fmt.Println(string(b))
	}

	switch cmd {
	case "health":
		code, _, err := call(http.MethodGet, "/api/health", nil)
		if err == nil && code == http.StatusOK {
			return 0
		}
		return 1

	case "status":
		code, data, err := call(http.MethodGet, "/api/webpanel/status", nil)
		if err == nil && code == http.StatusOK {
			fmt.Println(strings.TrimSpace(string(data)))
			return 0
		}
		// Offline fallback from persisted config
		cfg := loadWebPanelConfig(base)
		hsCfg := loadHotspotBootConfig(base)
		hsBootResult := ""
		if st := loadHotspotBootState(base); st != nil {
			hsBootResult = st.Result
		}
		scheme := "http"
		if cfg.TLSEnabled {
			scheme = "https"
		}
		preferredIP := ""
		if netCfg, err := loadNetworkConfig(base); err == nil && netCfg.DHCP.Enabled && netCfg.DHCP.Mode == "full" && netCfg.DHCP.CustomSubnet != "" {
			if _, gw, _, ok := validHostIPv4CIDR(netCfg.DHCP.CustomSubnet); ok && gw != nil {
				preferredIP = gw.String()
			}
		}
		var ep *hotspotLanEndpoint
		if eps := findHotspotLanEndpoints("", preferredIP); len(eps) > 0 {
			c := eps[0]
			ep = &c
		}
		snap := WebPanelStatusSnapshot{
			OK:                     false,
			Running:                false,
			Enabled:                cfg.Enabled,
			AutoStart:              cfg.AutoStart,
			AutoStartHotspot:       hsCfg.AutoStartOnBoot,
			HotspotActive:          ep != nil,
			HotspotHelperAvailable: hotspotHelperExists(module),
			HotspotBootResult:      hsBootResult,
			Port:                   cfg.Port,
			TLSEnabled:             cfg.TLSEnabled,
			PasswordConfigured:     cfg.hasPassword(),
			LocalURL:               fmt.Sprintf("%s://127.0.0.1:%d", scheme, cfg.Port),
			Error:                  "pocketd is not running",
		}
		if ep != nil {
			snap.InterfaceName = ep.InterfaceName
			snap.IPAddress = ep.IPAddress
		}
		printJSON(snap)
		return 1

	case "web-on":
		on := true
		code, data, err := call(http.MethodPost, "/api/webpanel/config", WebPanelConfigRequest{Enabled: &on})
		if err != nil {
			printJSON(map[string]any{"ok": false, "error": "pocketd unreachable: " + err.Error()})
			return 1
		}
		fmt.Println(strings.TrimSpace(string(data)))
		if code >= 200 && code < 300 {
			return 0
		}
		return 1

	case "web-off":
		off := false
		code, data, err := call(http.MethodPost, "/api/webpanel/config", WebPanelConfigRequest{Enabled: &off})
		if err != nil {
			// Persist disabled even if daemon is offline
			cfg := loadWebPanelConfig(base)
			cfg.Enabled = false
			_ = writeWebPanelConfig(base, cfg)
			printJSON(map[string]any{"ok": true, "running": false, "enabled": false})
			return 0
		}
		fmt.Println(strings.TrimSpace(string(data)))
		if code >= 200 && code < 300 {
			return 0
		}
		return 1

	case "web-url":
		code, data, err := call(http.MethodGet, "/api/webpanel/status", nil)
		if err != nil || code != http.StatusOK {
			return 1
		}
		var snap WebPanelStatusSnapshot
		if json.Unmarshal(data, &snap) != nil {
			return 1
		}
		if snap.URL != "" {
			fmt.Println(snap.URL)
			return 0
		}
		if snap.LocalURL != "" && snap.Running {
			fmt.Println(snap.LocalURL)
			return 0
		}
		return 1

	case "logs":
		code, data, err := call(http.MethodGet, "/api/logs?lines=120", nil)
		if err == nil && code == http.StatusOK {
			fmt.Println(strings.TrimSpace(string(data)))
			return 0
		}
		errBytes, errText := readDaemonErrInfo(base, 120)
		printJSON(map[string]any{
			"ok":         true,
			"errBytes":   errBytes,
			"pocketdErr": errText,
			"auditLog":   loadAuditLog(base, 80),
		})
		return 0

	case "logs-clear-err", "logs-clear-audit", "logs-clear-all":
		target := strings.TrimPrefix(cmd, "logs-clear-")
		code, data, err := call(http.MethodPost, "/api/logs/clear", map[string]string{"target": target})
		if err == nil && code == http.StatusOK {
			fmt.Println(strings.TrimSpace(string(data)))
			return 0
		}
		if target == "err" || target == "all" {
			_ = clearDaemonErr(base)
		}
		if target == "audit" || target == "all" {
			clearAuditLog(base)
		}
		printJSON(map[string]any{"ok": true, "message": "Loglar temizlendi."})
		return 0

	case "hotspot-autostart-on", "hotspot-autostart-off":
		on := cmd == "hotspot-autostart-on"
		req := HotspotBootConfigRequest{AutoStartOnBoot: &on}
		code, data, err := call(http.MethodPost, "/api/hotspot/autostart", req)
		if err != nil {
			snap, saveErr := updateHotspotBootConfigOffline(base, module, defaultBootIDPath, req)
			if saveErr != nil {
				printJSON(map[string]any{"ok": false, "error": saveErr.Error()})
				return 1
			}
			printJSON(map[string]any{
				"ok":              true,
				"autoStartOnBoot": snap.AutoStartOnBoot,
				"delaySeconds":    snap.DelaySeconds,
				"helperAvailable": snap.HelperAvailable,
				"lastBoot":        snap.LastBoot,
			})
			return 0
		}
		fmt.Println(strings.TrimSpace(string(data)))
		if code >= 200 && code < 300 {
			return 0
		}
		return 1

	case "hotspot-start", "hotspot-stop", "hotspot-restart":
		action := strings.TrimPrefix(cmd, "hotspot-")
		code, data, err := call(http.MethodPost, "/api/hotspot/toggle", map[string]string{"action": action})
		if err != nil {
			printJSON(map[string]any{"ok": false, "error": "pocketd unreachable: " + err.Error()})
			return 1
		}
		fmt.Println(strings.TrimSpace(string(data)))
		if code >= 200 && code < 300 {
			return 0
		}
		return 1

	default:
		printJSON(map[string]any{"ok": false, "error": "Unknown ctl command: " + cmd})
		return 2
	}
}
