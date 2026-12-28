package main

import (
	"bytes"
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/hmac"
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"crypto/tls"
	"crypto/x509"
	"crypto/x509/pkix"
	"embed"
	"encoding/base64"
	"encoding/binary"
	"encoding/hex"
	"encoding/json"
	"encoding/pem"
	"errors"
	"fmt"
	"io/fs"
	"math/big"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

//go:embed webpanel/*
var webPanelAssets embed.FS

const (
	webPanelConfigFile = "webpanel.json"
	webPanelCertFile   = "webpanel_cert.pem"
	webPanelKeyFile    = "webpanel_key.pem"

	webPanelPBKDF2Iters = 100_000
	webPanelKeyBytes    = 32
	webPanelSaltBytes   = 16
	webPanelSessionTTL  = 30 * time.Minute
	webPanelMaxFailures = 5
	webPanelLockoutDur  = 30 * time.Second
)

// WebPanelConfig is persisted at /data/adb/pocket-router/webpanel.json (mode 0600).
type WebPanelConfig struct {
	Enabled      bool   `json:"enabled"`
	AutoStart    bool   `json:"autoStart"`
	Port         int    `json:"port"`
	TLSEnabled   bool   `json:"tlsEnabled"`
	PasswordSalt string `json:"passwordSalt,omitempty"`
	PasswordHash string `json:"passwordHash,omitempty"`
}

func defaultWebPanelConfig() WebPanelConfig {
	return WebPanelConfig{
		Enabled:    false,
		AutoStart:  false,
		Port:       defaultPanelPort,
		TLSEnabled: false,
	}
}

func normalizeWebPanelConfig(cfg WebPanelConfig) WebPanelConfig {
	if cfg.Port < 1024 || cfg.Port > 65535 {
		cfg.Port = defaultPanelPort
	}
	cfg.PasswordSalt = strings.TrimSpace(cfg.PasswordSalt)
	cfg.PasswordHash = strings.TrimSpace(cfg.PasswordHash)
	return cfg
}

func (c WebPanelConfig) hasPassword() bool {
	return c.PasswordSalt != "" && c.PasswordHash != ""
}

func loadWebPanelConfig(base string) WebPanelConfig {
	data, err := os.ReadFile(filepath.Join(base, webPanelConfigFile))
	if err != nil {
		return defaultWebPanelConfig()
	}
	cfg := defaultWebPanelConfig()
	if err := json.Unmarshal(data, &cfg); err != nil {
		logf("skip invalid webpanel config: %v", err)
		return defaultWebPanelConfig()
	}
	return normalizeWebPanelConfig(cfg)
}

func writeWebPanelConfig(base string, cfg WebPanelConfig) error {
	cfg = normalizeWebPanelConfig(cfg)
	data, err := json.MarshalIndent(cfg, "", "  ")
	if err != nil {
		return err
	}
	return atomicWrite(filepath.Join(base, webPanelConfigFile), string(data)+"\n", 0600)
}

// pbkdf2SHA256 implements RFC 2898 PBKDF2 with HMAC-SHA256 using only Go stdlib.
// Output matches Android SecretKeyFactory("PBKDF2WithHmacSHA256") byte-for-byte.
func pbkdf2SHA256(password, salt []byte, iter, keyLen int) []byte {
	hashLen := sha256.Size
	numBlocks := (keyLen + hashLen - 1) / hashLen
	var out []byte
	var buf [4]byte
	for block := 1; block <= numBlocks; block++ {
		mac := hmac.New(sha256.New, password)
		mac.Write(salt)
		binary.BigEndian.PutUint32(buf[:], uint32(block))
		mac.Write(buf[:])
		u := mac.Sum(nil)
		t := make([]byte, len(u))
		copy(t, u)
		for i := 2; i <= iter; i++ {
			mac.Reset()
			mac.Write(u)
			u = mac.Sum(u[:0])
			for j := range t {
				t[j] ^= u[j]
			}
		}
		out = append(out, t...)
	}
	return out[:keyLen]
}

func hashWebPanelPassword(password string, lang ...string) (saltB64, hashB64 string, err error) {
	l := "en"
	if len(lang) > 0 {
		l = lang[0]
	}
	if len(password) < 6 {
		return "", "", fmt.Errorf("%s", trMsg(l, "Password must be at least 6 characters.", "Parola en az 6 karakter olmalı.", "密码至少需要 6 个字符。"))
	}
	if len(password) > 128 {
		return "", "", fmt.Errorf("%s", trMsg(l, "Password must be at most 128 characters.", "Parola en fazla 128 karakter olabilir.", "密码最多 128 个字符。"))
	}
	salt := make([]byte, webPanelSaltBytes)
	if _, err := rand.Read(salt); err != nil {
		return "", "", err
	}
	hash := pbkdf2SHA256([]byte(password), salt, webPanelPBKDF2Iters, webPanelKeyBytes)
	return base64.StdEncoding.EncodeToString(salt), base64.StdEncoding.EncodeToString(hash), nil
}

func verifyWebPanelPassword(cfg WebPanelConfig, candidate string) bool {
	if candidate == "" || len(candidate) > 128 || !cfg.hasPassword() {
		return false
	}
	salt, err := base64.StdEncoding.DecodeString(cfg.PasswordSalt)
	if err != nil || len(salt) == 0 {
		return false
	}
	expected, err := base64.StdEncoding.DecodeString(cfg.PasswordHash)
	if err != nil || len(expected) == 0 {
		return false
	}
	actual := pbkdf2SHA256([]byte(candidate), salt, webPanelPBKDF2Iters, len(expected))
	return subtle.ConstantTimeCompare(actual, expected) == 1
}

func generateRandomToken() string {
	b := make([]byte, 32)
	if _, err := rand.Read(b); err != nil {
		return fmt.Sprintf("%d", time.Now().UnixNano())
	}
	return hex.EncodeToString(b)
}

func formatCertFingerprint(der []byte) string {
	sum := sha256.Sum256(der)
	parts := make([]string, len(sum))
	for i, b := range sum {
		parts[i] = fmt.Sprintf("%02X", b)
	}
	return strings.Join(parts, ":")
}

type webPanelTLSBundle struct {
	cert        tls.Certificate
	certPEM     []byte
	fingerprint string
	ipSet       map[string]bool
}

func loadOrCreateWebPanelTLS(base string, hotspotIPs []string, forceRegenerate bool) (*webPanelTLSBundle, error) {
	certPath := filepath.Join(base, webPanelCertFile)
	keyPath := filepath.Join(base, webPanelKeyFile)

	var normalizedIPs []string
	seenInput := map[string]bool{}
	for _, raw := range hotspotIPs {
		trimmed := strings.TrimSpace(raw)
		if trimmed == "" {
			continue
		}
		if parsed := net.ParseIP(trimmed); parsed != nil {
			if v4 := parsed.To4(); v4 != nil && !seenInput[v4.String()] {
				seenInput[v4.String()] = true
				normalizedIPs = append(normalizedIPs, v4.String())
			}
		}
	}

	if !forceRegenerate {
		if certPEM, err := os.ReadFile(certPath); err == nil {
			if keyPEM, err := os.ReadFile(keyPath); err == nil {
				if pair, err := tls.X509KeyPair(certPEM, keyPEM); err == nil && len(pair.Certificate) > 0 {
					if parsed, err := x509.ParseCertificate(pair.Certificate[0]); err == nil {
						ipSet := map[string]bool{}
						for _, ip := range parsed.IPAddresses {
							ipSet[ip.String()] = true
						}
						dnsSet := map[string]bool{}
						for _, name := range parsed.DNSNames {
							dnsSet[strings.ToLower(name)] = true
						}
						needsHotspotIP := false
						for _, ip := range normalizedIPs {
							if !ipSet[ip] {
								needsHotspotIP = true
								break
							}
						}
						needsRouterLan := !dnsSet["router.lan"]
						stillValid := time.Now().Add(24 * time.Hour).Before(parsed.NotAfter)
						if !needsHotspotIP && !needsRouterLan && stillValid {
							return &webPanelTLSBundle{
								cert:        pair,
								certPEM:     certPEM,
								fingerprint: formatCertFingerprint(parsed.Raw),
								ipSet:       ipSet,
							}, nil
						}
					}
				}
			}
		}
	}

	priv, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if err != nil {
		return nil, fmt.Errorf("generate TLS key: %w", err)
	}
	serialLimit := new(big.Int).Lsh(big.NewInt(1), 128)
	serial, err := rand.Int(rand.Reader, serialLimit)
	if err != nil {
		serial = big.NewInt(time.Now().UnixNano())
	}
	ips := []net.IP{net.ParseIP("127.0.0.1")}
	ipSet := map[string]bool{"127.0.0.1": true}
	for _, ipStr := range normalizedIPs {
		if parsed := net.ParseIP(ipStr); parsed != nil {
			if v4 := parsed.To4(); v4 != nil && !ipSet[v4.String()] {
				ips = append(ips, v4)
				ipSet[v4.String()] = true
			}
		}
	}
	now := time.Now()
	tmpl := x509.Certificate{
		SerialNumber: serial,
		Subject: pkix.Name{
			CommonName:   "Pocket Router Local Panel",
			Organization: []string{"Pocket Router"},
		},
		NotBefore:             now.Add(-1 * time.Hour),
		NotAfter:              now.AddDate(10, 0, 0),
		KeyUsage:              x509.KeyUsageDigitalSignature | x509.KeyUsageKeyEncipherment,
		ExtKeyUsage:           []x509.ExtKeyUsage{x509.ExtKeyUsageServerAuth},
		BasicConstraintsValid: true,
		IPAddresses:           ips,
		DNSNames:              []string{"pocket-router.local", "router.lan", "localhost"},
	}
	der, err := x509.CreateCertificate(rand.Reader, &tmpl, &tmpl, &priv.PublicKey, priv)
	if err != nil {
		return nil, fmt.Errorf("create TLS certificate: %w", err)
	}
	keyDER, err := x509.MarshalPKCS8PrivateKey(priv)
	if err != nil {
		return nil, fmt.Errorf("marshal TLS key: %w", err)
	}
	certPEM := pem.EncodeToMemory(&pem.Block{Type: "CERTIFICATE", Bytes: der})
	keyPEM := pem.EncodeToMemory(&pem.Block{Type: "PRIVATE KEY", Bytes: keyDER})

	if err := atomicWrite(certPath, string(certPEM), 0600); err != nil {
		return nil, err
	}
	if err := atomicWrite(keyPath, string(keyPEM), 0600); err != nil {
		return nil, err
	}
	pair, err := tls.X509KeyPair(certPEM, keyPEM)
	if err != nil {
		return nil, err
	}
	return &webPanelTLSBundle{
		cert:        pair,
		certPEM:     certPEM,
		fingerprint: formatCertFingerprint(der),
		ipSet:       ipSet,
	}, nil
}

func readWebPanelCertFingerprint(base string) string {
	data, err := os.ReadFile(filepath.Join(base, webPanelCertFile))
	if err != nil {
		return ""
	}
	block, _ := pem.Decode(data)
	if block == nil {
		return ""
	}
	return formatCertFingerprint(block.Bytes)
}

type hotspotLanEndpoint struct {
	InterfaceName string
	IPAddress     string
	PrefixLength  int
}

func findHotspotLanEndpoints(preferredIface, preferredIP string) []hotspotLanEndpoint {
	candidates := []string{"ap0", "wlan1", "wlan2", "swlan0", "softap0"}
	if iface := strings.TrimSpace(preferredIface); iface != "" && ifacePattern.MatchString(iface) {
		candidates = append([]string{iface}, candidates...)
	}
	prefIP := strings.TrimSpace(preferredIP)
	seen := map[string]bool{}
	for _, name := range candidates {
		if seen[name] {
			continue
		}
		seen[name] = true
		ni, err := net.InterfaceByName(name)
		if err != nil || ni.Flags&net.FlagUp == 0 {
			continue
		}
		addrs, err := ni.Addrs()
		if err != nil {
			continue
		}
		var eps []hotspotLanEndpoint
		seenIP := map[string]bool{}
		for _, a := range addrs {
			ipNet, ok := a.(*net.IPNet)
			if !ok {
				continue
			}
			v4 := ipNet.IP.To4()
			if v4 == nil || v4.IsLoopback() {
				continue
			}
			ipStr := v4.String()
			if seenIP[ipStr] {
				continue
			}
			seenIP[ipStr] = true
			ones, _ := ipNet.Mask.Size()
			if ones < 8 {
				ones = 8
			} else if ones > 30 {
				ones = 30
			}
			ep := hotspotLanEndpoint{
				InterfaceName: name,
				IPAddress:     ipStr,
				PrefixLength:  ones,
			}
			if prefIP != "" && ipStr == prefIP {
				eps = append([]hotspotLanEndpoint{ep}, eps...)
			} else {
				eps = append(eps, ep)
			}
		}
		if len(eps) > 0 {
			return eps
		}
	}
	return nil
}

func findHotspotLanEndpoint(preferredIface string) *hotspotLanEndpoint {
	eps := findHotspotLanEndpoints(preferredIface, "")
	if len(eps) == 0 {
		return nil
	}
	ep := eps[0]
	return &ep
}

func extractRemoteIP(remoteAddr string) string {
	host, _, err := net.SplitHostPort(remoteAddr)
	if err != nil {
		return strings.Trim(remoteAddr, "[]")
	}
	return host
}

func normalizeViewerIP(remoteAddr string) string {
	raw := strings.TrimSpace(extractRemoteIP(remoteAddr))
	if raw == "" {
		return ""
	}
	parsed := net.ParseIP(raw)
	if parsed == nil {
		return ""
	}
	if v4 := parsed.To4(); v4 != nil {
		return v4.String()
	}
	return parsed.String()
}

func isAllowedLanPeerEndpoints(remoteAddr string, endpoints []hotspotLanEndpoint) bool {
	ipStr := extractRemoteIP(remoteAddr)
	remoteIP := net.ParseIP(ipStr)
	if remoteIP == nil {
		return false
	}
	v4 := remoteIP.To4()
	if v4 == nil {
		return remoteIP.IsLoopback()
	}
	if v4.IsLoopback() {
		return true
	}
	for _, ep := range endpoints {
		if ep.IPAddress == "" {
			continue
		}
		localIP := net.ParseIP(ep.IPAddress).To4()
		if localIP == nil {
			continue
		}
		if v4.Equal(localIP) {
			return true
		}
		prefixLen := ep.PrefixLength
		if prefixLen < 8 || prefixLen > 30 {
			prefixLen = 24
		}
		mask := net.CIDRMask(prefixLen, 32)
		if v4.Mask(mask).Equal(localIP.Mask(mask)) {
			return true
		}
	}
	return false
}

func isAllowedLanPeer(remoteAddr, hotspotIP string, prefixLen int) bool {
	if hotspotIP == "" {
		return isAllowedLanPeerEndpoints(remoteAddr, nil)
	}
	return isAllowedLanPeerEndpoints(remoteAddr, []hotspotLanEndpoint{{
		IPAddress:    hotspotIP,
		PrefixLength: prefixLen,
	}})
}

type webPanelSession struct {
	Token      string
	CSRFToken  string
	LastAccess time.Time
}

type loginAttempt struct {
	Failures    int
	LockedUntil time.Time
}

// WebPanelStatusSnapshot is returned over the loopback control API and -ctl CLI.
type WebPanelStatusSnapshot struct {
	OK                     bool   `json:"ok"`
	Running                bool   `json:"running"`
	Enabled                bool   `json:"enabled"`
	AutoStart              bool   `json:"autoStart"`
	AutoStartHotspot       bool   `json:"autoStartHotspot"`
	HotspotActive          bool   `json:"hotspotActive"`
	HotspotHelperAvailable bool   `json:"hotspotHelperAvailable"`
	HotspotBootResult      string `json:"hotspotBootResult,omitempty"`
	Port                   int    `json:"port"`
	TLSEnabled             bool   `json:"tlsEnabled"`
	PasswordConfigured     bool   `json:"passwordConfigured"`
	URL                    string `json:"url,omitempty"`
	LocalURL               string `json:"localUrl,omitempty"`
	InterfaceName          string `json:"interfaceName,omitempty"`
	IPAddress              string `json:"ipAddress,omitempty"`
	CertFingerprint        string `json:"certFingerprint,omitempty"`
	Error                  string `json:"error,omitempty"`
	MutationRevision       int64  `json:"mutationRevision"`
}

// WebPanelConfigRequest updates persisted Web Panel settings via loopback API.
type WebPanelConfigRequest struct {
	Enabled            *bool   `json:"enabled,omitempty"`
	AutoStart          *bool   `json:"autoStart,omitempty"`
	Port               *int    `json:"port,omitempty"`
	TLSEnabled         *bool   `json:"tlsEnabled,omitempty"`
	Password           *string `json:"password,omitempty"`
	PasswordSalt       *string `json:"passwordSalt,omitempty"`
	PasswordHash       *string `json:"passwordHash,omitempty"`
	RegenerateCert     bool    `json:"regenerateCert,omitempty"`
	InvalidateSessions bool    `json:"invalidateSessions,omitempty"`
}

// WebPanelManager hosts the embedded Web Panel inside pocketd on strict
// loopback + hotspot LAN listeners (never 0.0.0.0 / WAN).
type WebPanelManager struct {
	engine *Engine

	mu              sync.Mutex
	cfg             WebPanelConfig
	server           *http.Server
	localLn          net.Listener
	hotspotLns       map[string]net.Listener
	hotspotEndpoints []hotspotLanEndpoint
	allowedEndpoints []hotspotLanEndpoint
	tlsBundle        *webPanelTLSBundle
	tlsCertPending   bool
	boundPort       int
	boundTLS        bool
	lastError       string
	sessions        map[string]*webPanelSession
	loginAttempts   map[string]*loginAttempt
	mutationRev     atomic.Int64

	// Rate & cache state for /api/state
	rateMu          sync.Mutex
	prevHSBytes     [2]int64
	prevWANBytes    [2]int64
	prevClientBytes map[string][2]int64
	prevSampleAt    time.Time
	cachedHSRate    [2]int64
	cachedWANRate   [2]int64
	cachedHSCnt     [2]int64
	cachedWANCnt    [2]int64
	cachedClientR   map[string][2]int64
	lastHSInfo      map[string]any
	lastHSInfoAt    time.Time
	lastHSInfoIf    string
	lastTTLStatus   map[string]any
	lastTTLStatusAt time.Time
	lastClients     []discoveredClient
	lastClientsAt   time.Time
	lastHSIface     string
	lastWANIface    string
	lastWifiSta     map[string]map[string]any

	assets map[string][]byte
}

func newWebPanelManager(engine *Engine) *WebPanelManager {
	cfg := loadWebPanelConfig(engine.base)
	assets := map[string][]byte{}
	for _, name := range []string{"index.html", "app.css", "i18n.js", "app.js"} {
		if data, err := fs.ReadFile(webPanelAssets, "webpanel/"+name); err == nil {
			assets[name] = data
		} else {
			logf("embedded webpanel asset missing (%s): %v", name, err)
		}
	}
	return &WebPanelManager{
		engine:          engine,
		cfg:             cfg,
		sessions:        map[string]*webPanelSession{},
		loginAttempts:   map[string]*loginAttempt{},
		prevClientBytes: map[string][2]int64{},
		cachedClientR:   map[string][2]int64{},
		lastWifiSta:     map[string]map[string]any{},
		assets:          assets,
	}
}

func (wm *WebPanelManager) ShouldAutoStart() bool {
	wm.mu.Lock()
	defer wm.mu.Unlock()
	return wm.cfg.Enabled || wm.cfg.AutoStart
}

func (wm *WebPanelManager) ActivePort() int {
	wm.mu.Lock()
	defer wm.mu.Unlock()
	if wm.boundPort > 0 {
		return wm.boundPort
	}
	return wm.cfg.Port
}

func (wm *WebPanelManager) BumpMutation() {
	wm.mutationRev.Add(1)
}

func (wm *WebPanelManager) InvalidateScanCache() {
	wm.rateMu.Lock()
	wm.lastClientsAt = time.Time{}
	wm.rateMu.Unlock()
}

func (wm *WebPanelManager) InvalidateSessions() {
	wm.mu.Lock()
	defer wm.mu.Unlock()
	wm.sessions = map[string]*webPanelSession{}
}

func (wm *WebPanelManager) Start(hotspotIface string) error {
	wm.mu.Lock()
	defer wm.mu.Unlock()
	return wm.reconcileLocked(hotspotIface, true)
}

func (wm *WebPanelManager) Stop() {
	wm.mu.Lock()
	defer wm.mu.Unlock()
	wm.stopLocked()
}

func (wm *WebPanelManager) stopLocked() {
	if wm.localLn != nil {
		_ = wm.localLn.Close()
		wm.localLn = nil
	}
	for _, ln := range wm.hotspotLns {
		_ = ln.Close()
	}
	wm.hotspotLns = nil
	if wm.server != nil {
		_ = wm.server.Close()
		wm.server = nil
	}
	wm.hotspotEndpoints = nil
	wm.allowedEndpoints = nil
	wm.tlsBundle = nil
	wm.tlsCertPending = false
	wm.boundPort = 0
	wm.boundTLS = false
}

func (wm *WebPanelManager) primaryHotspotEndpointLocked() *hotspotLanEndpoint {
	if len(wm.hotspotEndpoints) == 0 {
		return nil
	}
	ep := wm.hotspotEndpoints[0]
	return &ep
}

func hotspotEndpointsEqual(a, b []hotspotLanEndpoint) bool {
	if len(a) != len(b) {
		return false
	}
	for i := range a {
		if a[i] != b[i] {
			return false
		}
	}
	return true
}

func endpointIPs(eps []hotspotLanEndpoint) []string {
	if len(eps) == 0 {
		return nil
	}
	ips := make([]string, 0, len(eps))
	for _, ep := range eps {
		if ep.IPAddress != "" {
			ips = append(ips, ep.IPAddress)
		}
	}
	return ips
}

func (wm *WebPanelManager) preferredHotspotIP() string {
	if wm.engine == nil {
		return ""
	}
	return wm.engine.getActiveCustomGatewayIP()
}

func (wm *WebPanelManager) Reconcile(hotspotIface string) {
	wm.mu.Lock()
	defer wm.mu.Unlock()
	if !wm.cfg.Enabled {
		if wm.localLn != nil || len(wm.hotspotLns) > 0 {
			wm.stopLocked()
		}
		return
	}
	if err := wm.reconcileLocked(hotspotIface, false); err != nil {
		wm.lastError = err.Error()
		logf("webpanel reconcile: %v", err)
	}
}

func (wm *WebPanelManager) reconcileLocked(hotspotIface string, forceRestart bool) error {
	eps := findHotspotLanEndpoints(hotspotIface, wm.preferredHotspotIP())
	hsIPs := endpointIPs(eps)

	tlsMissingIP := false
	if wm.cfg.TLSEnabled && len(eps) > 0 {
		if wm.tlsBundle == nil {
			tlsMissingIP = true
		} else {
			for _, ip := range hsIPs {
				if !wm.tlsBundle.ipSet[ip] {
					tlsMissingIP = true
					break
				}
			}
		}
	}
	portChanged := wm.boundPort != wm.cfg.Port
	tlsChanged := wm.boundTLS != wm.cfg.TLSEnabled
	localRunning := wm.localLn != nil
	epChanged := !hotspotEndpointsEqual(wm.hotspotEndpoints, eps) || !hotspotEndpointsEqual(wm.allowedEndpoints, eps) || tlsMissingIP || wm.tlsCertPending

	needFullRestart := forceRestart || !localRunning || portChanged || tlsChanged
	if !needFullRestart && !epChanged {
		return nil
	}

	if needFullRestart {
		wm.stopLocked()
		var bundle *webPanelTLSBundle
		if wm.cfg.TLSEnabled {
			var err error
			bundle, err = loadOrCreateWebPanelTLS(wm.engine.base, hsIPs, false)
			if err != nil {
				wm.lastError = err.Error()
				return err
			}
		}

		localAddr := fmt.Sprintf("127.0.0.1:%d", wm.cfg.Port)
		localRaw, err := net.Listen("tcp", localAddr)
		if err != nil {
			wm.lastError = fmt.Sprintf("Failed to open port %d: %v", wm.cfg.Port, err)
			return fmt.Errorf("%s", wm.lastError)
		}
		var localLn net.Listener = localRaw
		var tlsCfg *tls.Config
		if bundle != nil {
			tlsCfg = &tls.Config{
				Certificates: []tls.Certificate{bundle.cert},
				MinVersion:   tls.VersionTLS12,
			}
			localLn = tls.NewListener(localRaw, tlsCfg)
		}

		srv := &http.Server{
			Handler:           wm.handler(),
			ReadHeaderTimeout: 5 * time.Second,
			ReadTimeout:       30 * time.Second,
			WriteTimeout:      45 * time.Second,
			IdleTimeout:       30 * time.Second,
			TLSConfig:         tlsCfg,
		}
		wm.server = srv
		wm.localLn = localLn
		wm.tlsBundle = bundle
		wm.boundPort = wm.cfg.Port
		wm.boundTLS = wm.cfg.TLSEnabled
		wm.lastError = ""
		go func(s *http.Server, l net.Listener) {
			if err := s.Serve(l); err != nil && !errors.Is(err, http.ErrServerClosed) && !errors.Is(err, net.ErrClosed) {
				logf("webpanel local listener error: %v", err)
			}
		}(srv, localLn)
	}

	// Update hotspot LAN listeners independently if only hotspot state changed.
	if epChanged || needFullRestart {
		var tlsErr string
		if len(eps) > 0 && wm.cfg.TLSEnabled && (tlsMissingIP || wm.tlsCertPending) {
			if bundle, err := loadOrCreateWebPanelTLS(wm.engine.base, hsIPs, true); err == nil {
				wm.tlsBundle = bundle
				wm.tlsCertPending = false
				if wm.server != nil {
					wm.server.TLSConfig = &tls.Config{
						Certificates: []tls.Certificate{bundle.cert},
						MinVersion:   tls.VersionTLS12,
					}
				}
				// Restart cleanly so all listeners serve the updated cert.
				return wm.reconcileLocked(hotspotIface, true)
			} else {
				wm.tlsCertPending = true
				tlsErr = fmt.Sprintf("Hotspot TLS cert update failed: %v", err)
				logf("webpanel TLS regenerate for %v: %v", hsIPs, err)
			}
		}
		if wm.hotspotLns == nil {
			wm.hotspotLns = map[string]net.Listener{}
		}
		desiredIPs := make(map[string]bool, len(eps))
		for _, ep := range eps {
			desiredIPs[ep.IPAddress] = true
		}
		for ip, ln := range wm.hotspotLns {
			if !desiredIPs[ip] {
				_ = ln.Close()
				delete(wm.hotspotLns, ip)
			}
		}
		var bindErrs []string
		var boundEps []hotspotLanEndpoint
		for _, ep := range eps {
			if _, ok := wm.hotspotLns[ep.IPAddress]; ok {
				boundEps = append(boundEps, ep)
				continue
			}
			hsAddr := fmt.Sprintf("%s:%d", ep.IPAddress, wm.cfg.Port)
			hsRaw, err := net.Listen("tcp", hsAddr)
			if err != nil {
				msg := fmt.Sprintf("Hotspot LAN listener failed (%s): %v", hsAddr, err)
				bindErrs = append(bindErrs, msg)
				logf("%s", msg)
				continue
			}
			var hsLn net.Listener = hsRaw
			if wm.tlsBundle != nil {
				hsLn = tls.NewListener(hsRaw, &tls.Config{
					Certificates: []tls.Certificate{wm.tlsBundle.cert},
					MinVersion:   tls.VersionTLS12,
				})
			}
			wm.hotspotLns[ep.IPAddress] = hsLn
			boundEps = append(boundEps, ep)
			go func(s *http.Server, l net.Listener) {
				if err := s.Serve(l); err != nil && !errors.Is(err, http.ErrServerClosed) && !errors.Is(err, net.ErrClosed) {
					logf("webpanel hotspot listener error: %v", err)
				}
			}(wm.server, hsLn)
		}
		wm.allowedEndpoints = eps
		wm.hotspotEndpoints = boundEps
		var allErrs []string
		if tlsErr != "" {
			allErrs = append(allErrs, tlsErr)
		}
		allErrs = append(allErrs, bindErrs...)
		if len(allErrs) > 0 {
			wm.lastError = strings.Join(allErrs, "; ")
		} else if wm.lastError != "" && (strings.Contains(wm.lastError, "Hotspot LAN") || strings.Contains(wm.lastError, "Hotspot TLS")) {
			wm.lastError = ""
		}
	}
	return nil
}

func (wm *WebPanelManager) ApplyConfig(req WebPanelConfigRequest, hotspotIface string) (WebPanelStatusSnapshot, error) {
	wm.mu.Lock()
	cfg := wm.cfg
	oldPort := cfg.Port
	forceRestart := false

	if req.Port != nil {
		if *req.Port < 1024 || *req.Port > 65535 {
			wm.mu.Unlock()
			return wm.Status(hotspotIface), fmt.Errorf("Port must be between 1024 and 65535.")
		}
		if cfg.Port != *req.Port {
			cfg.Port = *req.Port
			forceRestart = true
		}
	}
	if req.AutoStart != nil {
		cfg.AutoStart = *req.AutoStart
	}
	if req.TLSEnabled != nil && cfg.TLSEnabled != *req.TLSEnabled {
		cfg.TLSEnabled = *req.TLSEnabled
		forceRestart = true
	}
	if req.Password != nil && *req.Password != "" {
		salt, hash, err := hashWebPanelPassword(*req.Password)
		if err != nil {
			wm.mu.Unlock()
			return wm.Status(hotspotIface), err
		}
		cfg.PasswordSalt = salt
		cfg.PasswordHash = hash
		wm.sessions = map[string]*webPanelSession{}
	} else if req.PasswordSalt != nil && req.PasswordHash != nil {
		salt := strings.TrimSpace(*req.PasswordSalt)
		hash := strings.TrimSpace(*req.PasswordHash)
		if salt != "" && hash != "" {
			if _, err := base64.StdEncoding.DecodeString(salt); err != nil {
				wm.mu.Unlock()
				return wm.Status(hotspotIface), fmt.Errorf("invalid passwordSalt")
			}
			if _, err := base64.StdEncoding.DecodeString(hash); err != nil {
				wm.mu.Unlock()
				return wm.Status(hotspotIface), fmt.Errorf("invalid passwordHash")
			}
			cfg.PasswordSalt = salt
			cfg.PasswordHash = hash
		}
	}
	if req.InvalidateSessions {
		wm.sessions = map[string]*webPanelSession{}
	}
	if req.Enabled != nil {
		cfg.Enabled = *req.Enabled
	}

	if err := writeWebPanelConfig(wm.engine.base, cfg); err != nil {
		wm.mu.Unlock()
		return wm.Status(hotspotIface), err
	}
	wm.cfg = cfg

	if req.RegenerateCert {
		eps := findHotspotLanEndpoints(hotspotIface, wm.preferredHotspotIP())
		hsIPs := endpointIPs(eps)
		_ = os.Remove(filepath.Join(wm.engine.base, webPanelCertFile))
		_ = os.Remove(filepath.Join(wm.engine.base, webPanelKeyFile))
		if cfg.TLSEnabled || len(hsIPs) > 0 {
			if _, err := loadOrCreateWebPanelTLS(wm.engine.base, hsIPs, true); err != nil {
				wm.mu.Unlock()
				return wm.Status(hotspotIface), err
			}
		}
		forceRestart = true
	}

	var startErr error
	if cfg.Enabled {
		startErr = wm.reconcileLocked(hotspotIface, forceRestart)
	} else {
		wm.stopLocked()
		wm.lastError = ""
	}
	wm.mu.Unlock()

	if cfg.Port != oldPort {
		wm.syncFirewallPort(cfg.Port)
	}
	if startErr != nil {
		return wm.Status(hotspotIface), startErr
	}
	return wm.Status(hotspotIface), nil
}

func (wm *WebPanelManager) syncFirewallPort(port int) {
	if port < 1024 || port > 65535 {
		return
	}
	netCfg, err := loadNetworkConfig(wm.engine.base)
	if err != nil {
		return
	}
	if netCfg.Firewall.WebPanelPort == port {
		return
	}
	netCfg.Firewall.WebPanelPort = port
	_ = writeNetworkConfig(wm.engine.base, netCfg)
}

func (wm *WebPanelManager) Status(hotspotIface string) WebPanelStatusSnapshot {
	wm.mu.Lock()
	defer wm.mu.Unlock()
	scheme := "http"
	if wm.cfg.TLSEnabled {
		scheme = "https"
	}
	running := wm.localLn != nil
	ep := wm.primaryHotspotEndpointLocked()
	if ep == nil {
		if eps := findHotspotLanEndpoints(hotspotIface, wm.preferredHotspotIP()); len(eps) > 0 {
			c := eps[0]
			ep = &c
		}
	}
	fp := ""
	if wm.tlsBundle != nil {
		fp = wm.tlsBundle.fingerprint
	} else {
		fp = readWebPanelCertFingerprint(wm.engine.base)
	}
	hsBoot := wm.engine.hotspotBootSnapshot()
	hsBootResult := ""
	if hsBoot.LastBoot != nil {
		hsBootResult = hsBoot.LastBoot.Result
	}
	snap := WebPanelStatusSnapshot{
		OK:                     true,
		Running:                running,
		Enabled:                wm.cfg.Enabled,
		AutoStart:              wm.cfg.AutoStart,
		AutoStartHotspot:       hsBoot.AutoStartOnBoot,
		HotspotActive:          hotspotIface != "" || ep != nil,
		HotspotHelperAvailable: hsBoot.HelperAvailable,
		HotspotBootResult:      hsBootResult,
		Port:                   wm.cfg.Port,
		TLSEnabled:             wm.cfg.TLSEnabled,
		PasswordConfigured:     cfgHasPassword(wm.cfg),
		LocalURL:               fmt.Sprintf("%s://127.0.0.1:%d", scheme, wm.cfg.Port),
		CertFingerprint:        fp,
		Error:                  wm.lastError,
		MutationRevision:       wm.mutationRev.Load(),
	}
	if ep != nil {
		snap.InterfaceName = ep.InterfaceName
		snap.IPAddress = ep.IPAddress
		if len(wm.hotspotLns) > 0 {
			snap.URL = fmt.Sprintf("%s://%s:%d", scheme, ep.IPAddress, wm.cfg.Port)
		}
	}
	return snap
}

func cfgHasPassword(cfg WebPanelConfig) bool {
	return cfg.hasPassword()
}

func (wm *WebPanelManager) setSecurityHeaders(w http.ResponseWriter) {
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("X-Content-Type-Options", "nosniff")
	w.Header().Set("X-Frame-Options", "DENY")
	w.Header().Set("Content-Security-Policy", "default-src 'self' 'unsafe-inline'; img-src 'self' data:")
}

func (wm *WebPanelManager) resolveSession(r *http.Request) *webPanelSession {
	cookie, err := r.Cookie("pr_session")
	if err != nil || cookie.Value == "" {
		return nil
	}
	wm.mu.Lock()
	defer wm.mu.Unlock()
	now := time.Now()
	for k, s := range wm.sessions {
		if now.Sub(s.LastAccess) > webPanelSessionTTL {
			delete(wm.sessions, k)
		}
	}
	s, ok := wm.sessions[cookie.Value]
	if !ok {
		return nil
	}
	s.LastAccess = now
	return s
}

func (wm *WebPanelManager) validCSRF(s *webPanelSession, token string) bool {
	if s == nil || token == "" || len(token) != len(s.CSRFToken) {
		return false
	}
	return subtle.ConstantTimeCompare([]byte(token), []byte(s.CSRFToken)) == 1
}

func (wm *WebPanelManager) issueSessionCookie(w http.ResponseWriter, tlsEnabled bool) string {
	sid := generateRandomToken()
	csrf := generateRandomToken()
	wm.mu.Lock()
	wm.sessions[sid] = &webPanelSession{
		Token:      sid,
		CSRFToken:  csrf,
		LastAccess: time.Now(),
	}
	wm.mu.Unlock()
	http.SetCookie(w, &http.Cookie{
		Name:     "pr_session",
		Value:    sid,
		Path:     "/",
		HttpOnly: true,
		Secure:   tlsEnabled,
		SameSite: http.SameSiteStrictMode,
	})
	return csrf
}

func (wm *WebPanelManager) handler() http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		wm.setSecurityHeaders(w)

		wm.mu.Lock()
		allowedEps := append([]hotspotLanEndpoint(nil), wm.allowedEndpoints...)
		boundEps := append([]hotspotLanEndpoint(nil), wm.hotspotEndpoints...)
		tlsEnabled := wm.cfg.TLSEnabled
		wm.mu.Unlock()

		hotspotIP := ""
		if len(boundEps) > 0 {
			hotspotIP = boundEps[0].IPAddress
		} else if len(allowedEps) > 0 {
			hotspotIP = allowedEps[0].IPAddress
		}
		if !isAllowedLanPeerEndpoints(r.RemoteAddr, allowedEps) {
			http.Error(w, "forbidden", http.StatusForbidden)
			return
		}

		path := r.URL.Path
		method := r.Method

		// Static assets
		if method == http.MethodGet {
			switch path {
			case "/", "/index.html":
				wm.serveAsset(w, r, "index.html", "text/html; charset=utf-8")
				return
			case "/app.css":
				wm.serveAsset(w, r, "app.css", "text/css; charset=utf-8")
				return
			case "/i18n.js":
				wm.serveAsset(w, r, "i18n.js", "application/javascript; charset=utf-8")
				return
			case "/app.js":
				wm.serveAsset(w, r, "app.js", "application/javascript; charset=utf-8")
				return
			case "/cert.pem":
				wm.mu.Lock()
				var pemBytes []byte
				if wm.tlsBundle != nil {
					pemBytes = append([]byte(nil), wm.tlsBundle.certPEM...)
				}
				wm.mu.Unlock()
				if len(pemBytes) == 0 {
					http.NotFound(w, r)
					return
				}
				w.Header().Set("Content-Type", "application/x-pem-file")
				w.Header().Set("Content-Disposition", `attachment; filename="pocket-router-cert.pem"`)
				w.WriteHeader(http.StatusOK)
				_, _ = w.Write(pemBytes)
				return
			}
		}

		// Public Auth endpoints
		switch {
		case method == http.MethodGet && path == "/api/auth":
			sess := wm.resolveSession(r)
			wm.mu.Lock()
			pwdCfg := wm.cfg.hasPassword()
			ipLabel := hotspotIP
			if ipLabel == "" {
				ipLabel = "127.0.0.1"
			}
			port := wm.cfg.Port
			wm.mu.Unlock()
			resp := map[string]any{
				"authenticated":      sess != nil,
				"passwordConfigured": pwdCfg,
				"hotspotIp":          ipLabel + ":" + strconv.Itoa(port),
				"tlsEnabled":         tlsEnabled,
				"viewerIp":           nullableString(normalizeViewerIP(r.RemoteAddr)),
			}
			if sess != nil {
				resp["csrfToken"] = sess.CSRFToken
			}
			writeAPIJSON(w, http.StatusOK, resp)
			return

		case method == http.MethodPost && path == "/api/setup":
			lang := reqLang(r)
			var body struct {
				Password string `json:"password"`
			}
			if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 4096)).Decode(&body); err != nil {
				writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Invalid request.", "Geçersiz istek.", "请求无效。")})
				return
			}
			wm.mu.Lock()
			if wm.cfg.hasPassword() {
				wm.mu.Unlock()
				writeAPIJSON(w, http.StatusForbidden, map[string]any{"ok": false, "error": trMsg(lang, "Admin password is already set.", "Yönetici parolası zaten ayarlandı.", "管理员密码已设置。")})
				return
			}
			salt, hash, err := hashWebPanelPassword(body.Password, lang)
			if err != nil {
				wm.mu.Unlock()
				writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
				return
			}
			wm.cfg.PasswordSalt = salt
			wm.cfg.PasswordHash = hash
			if err := writeWebPanelConfig(wm.engine.base, wm.cfg); err != nil {
				wm.mu.Unlock()
				writeAPIJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
				return
			}
			tlsOn := wm.cfg.TLSEnabled
			wm.mu.Unlock()
			csrf := wm.issueSessionCookie(w, tlsOn)
			wm.engine.recordAudit("Web", trMsg(lang, "Initial password setup", "İlk parola kurulumu", "初始密码设置"), trMsg(lang, "Admin password created.", "Yönetici parolası oluşturuldu.", "管理员密码已创建。"), true)
			wm.BumpMutation()
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "csrfToken": csrf})
			return

		case method == http.MethodPost && path == "/api/login":
			wm.handleLogin(w, r)
			return

		case method == http.MethodPost && path == "/api/logout":
			if c, err := r.Cookie("pr_session"); err == nil && c.Value != "" {
				wm.mu.Lock()
				delete(wm.sessions, c.Value)
				wm.mu.Unlock()
			}
			http.SetCookie(w, &http.Cookie{
				Name:     "pr_session",
				Value:    "",
				Path:     "/",
				HttpOnly: true,
				Secure:   tlsEnabled,
				SameSite: http.SameSiteStrictMode,
				MaxAge:   -1,
			})
			writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true})
			return
		}

		// Protected API endpoints
		lang := reqLang(r)
		sess := wm.resolveSession(r)
		if sess == nil {
			writeAPIJSON(w, http.StatusUnauthorized, map[string]any{"ok": false, "error": trMsg(lang, "Session required.", "Oturum gerekli.", "需要登录会话。")})
			return
		}
		if method == http.MethodPost && !wm.validCSRF(sess, r.Header.Get("X-CSRF-Token")) {
			writeAPIJSON(w, http.StatusForbidden, map[string]any{"ok": false, "error": trMsg(lang, "CSRF verification failed.", "CSRF doğrulaması başarısız.", "CSRF 验证失败。")})
			return
		}

		wm.dispatchAPI(w, r, sess)
	})
}

func (wm *WebPanelManager) serveAsset(w http.ResponseWriter, r *http.Request, name, contentType string) {
	wm.mu.Lock()
	data, ok := wm.assets[name]
	wm.mu.Unlock()
	if !ok {
		http.NotFound(w, r)
		return
	}
	w.Header().Set("Content-Type", contentType)
	w.WriteHeader(http.StatusOK)
	_, _ = bytes.NewReader(data).WriteTo(w)
}

func (wm *WebPanelManager) handleLogin(w http.ResponseWriter, r *http.Request) {
	lang := reqLang(r)
	remoteIP := extractRemoteIP(r.RemoteAddr)
	now := time.Now()
	wm.mu.Lock()
	att, ok := wm.loginAttempts[remoteIP]
	if !ok {
		att = &loginAttempt{}
		wm.loginAttempts[remoteIP] = att
	}
	if now.Before(att.LockedUntil) {
		waitSec := int(att.LockedUntil.Sub(now).Seconds()) + 1
		wm.mu.Unlock()
		writeAPIJSON(w, http.StatusTooManyRequests, map[string]any{"ok": false, "error": trMsg(lang, fmt.Sprintf("Too many failed attempts. Wait %ds.", waitSec), fmt.Sprintf("Çok fazla hatalı deneme. %d sn bekle.", waitSec), fmt.Sprintf("失败次数过多，请等待 %d 秒。", waitSec))})
		return
	}
	cfg := wm.cfg
	wm.mu.Unlock()

	if !cfg.hasPassword() {
		writeAPIJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": trMsg(lang, "Create an admin password first.", "Önce yönetici parolası oluştur.", "请先创建管理员密码。")})
		return
	}
	var body struct {
		Password string `json:"password"`
	}
	_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 4096)).Decode(&body)
	if !verifyWebPanelPassword(cfg, body.Password) {
		wm.mu.Lock()
		att.Failures++
		if att.Failures >= webPanelMaxFailures {
			att.LockedUntil = now.Add(webPanelLockoutDur)
			att.Failures = 0
		}
		wm.mu.Unlock()
		writeAPIJSON(w, http.StatusUnauthorized, map[string]any{"ok": false, "error": trMsg(lang, "Incorrect password.", "Parola hatalı.", "密码错误。")})
		return
	}
	wm.mu.Lock()
	delete(wm.loginAttempts, remoteIP)
	wm.mu.Unlock()
	csrf := wm.issueSessionCookie(w, cfg.TLSEnabled)
	writeAPIJSON(w, http.StatusOK, map[string]any{"ok": true, "csrfToken": csrf})
}
