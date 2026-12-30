package main

import (
	"context"
	"crypto/ecdh"
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"encoding/hex"
	"errors"
	"fmt"
	"net"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
)

const (
	defaultWGInterface = "wgpr0"
	defaultWGPort      = 51820
	defaultWGMTU       = 1420
	maxWGPeers         = 32

	wgSrvInputChain  = "PR_WG_SRV_IN"
	wgSrvFilterChain = "PR_WG_SRV"
	wgSrvNATChain    = "PR_WG_NAT"

	openvpnProfileFile = "openvpn.ovpn"
	openvpnIface       = "tunpr0"
	maxOpenVPNBytes    = 65536
)

// WGPeerConfig represents a WireGuard [Peer] block.
type WGPeerConfig struct {
	Name                string   `json:"name,omitempty"`
	PublicKey           string   `json:"publicKey"`
	PresharedKey        string   `json:"presharedKey,omitempty"`
	Endpoint            string   `json:"endpoint,omitempty"`
	AllowedIPs          []string `json:"allowedIps,omitempty"`
	PersistentKeepalive int      `json:"persistentKeepalive,omitempty"`
}

// WireGuardConfig holds the built-in kernel WireGuard (client or server) configuration.
type WireGuardConfig struct {
	Enabled          bool           `json:"enabled"`
	Role             string         `json:"role,omitempty"` // "client" | "server"
	Interface        string         `json:"interface,omitempty"`
	PrivateKey       string         `json:"privateKey,omitempty"`
	Address          string         `json:"address,omitempty"` // comma-separated IPv4/IPv6 CIDR
	ListenPort       int            `json:"listenPort,omitempty"`
	MTU              int            `json:"mtu,omitempty"`
	DNS              string         `json:"dns,omitempty"`
	AutoRouteHotspot bool           `json:"autoRouteHotspot"`
	Peers            []WGPeerConfig `json:"peers,omitempty"`
}

// WGPeerRuntimeStatus holds safe peer statistics published in network.status.json.
type WGPeerRuntimeStatus struct {
	Name               string   `json:"name,omitempty"`
	PublicKey          string   `json:"publicKey"`
	Endpoint           string   `json:"endpoint,omitempty"`
	AllowedIPs         []string `json:"allowedIps,omitempty"`
	LastHandshakeEpoch int64    `json:"lastHandshakeEpoch"`
	RxBytes            int64    `json:"rxBytes"`
	TxBytes            int64    `json:"txBytes"`
}

// OpenVPNConfig holds metadata for an optional external OpenVPN profile.
type OpenVPNConfig struct {
	Enabled          bool   `json:"enabled"`
	ProfileName      string `json:"profileName,omitempty"`
	Remote           string `json:"remote,omitempty"`
	Proto            string `json:"proto,omitempty"` // "udp" | "tcp"
	Port             int    `json:"port,omitempty"`
	AutoRouteHotspot bool   `json:"autoRouteHotspot"`
}

func defaultWireGuardConfig() WireGuardConfig {
	return WireGuardConfig{
		Role:             "client",
		Interface:        defaultWGInterface,
		ListenPort:       defaultWGPort,
		MTU:              defaultWGMTU,
		AutoRouteHotspot: true,
	}
}

func defaultOpenVPNConfig() OpenVPNConfig {
	return OpenVPNConfig{
		Proto:            "udp",
		Port:             1194,
		AutoRouteHotspot: true,
	}
}

func encodeWGKey32(raw []byte) string {
	return base64.StdEncoding.EncodeToString(raw)
}

func decodeWGKey32(b64 string) ([32]byte, error) {
	var out [32]byte
	trimmed := strings.TrimSpace(b64)
	if trimmed == "" {
		return out, fmt.Errorf("empty WireGuard key")
	}
	raw, err := base64.StdEncoding.DecodeString(trimmed)
	if err != nil {
		return out, fmt.Errorf("invalid base64 WireGuard key: %w", err)
	}
	if len(raw) != 32 {
		return out, fmt.Errorf("WireGuard key must be 32 bytes, got %d", len(raw))
	}
	copy(out[:], raw)
	return out, nil
}

func generateWGKeypair() (privateKeyB64, publicKeyB64 string, err error) {
	priv, err := ecdh.X25519().GenerateKey(rand.Reader)
	if err != nil {
		return "", "", err
	}
	return encodeWGKey32(priv.Bytes()), encodeWGKey32(priv.PublicKey().Bytes()), nil
}

func deriveWGPublicKey(privateKeyB64 string) (string, error) {
	raw, err := decodeWGKey32(privateKeyB64)
	if err != nil {
		return "", err
	}
	priv, err := ecdh.X25519().NewPrivateKey(raw[:])
	if err != nil {
		return "", err
	}
	return encodeWGKey32(priv.PublicKey().Bytes()), nil
}

func splitWGAddressList(raw string) ([]string, error) {
	var out []string
	for _, part := range strings.Split(raw, ",") {
		cidr := strings.TrimSpace(part)
		if cidr == "" {
			continue
		}
		if _, _, err := net.ParseCIDR(cidr); err != nil {
			return nil, fmt.Errorf("invalid CIDR %q", cidr)
		}
		out = append(out, cidr)
	}
	return out, nil
}

func normalizeWireGuardConfig(cfg WireGuardConfig) (WireGuardConfig, error) {
	role := strings.ToLower(strings.TrimSpace(cfg.Role))
	if role == "" {
		role = "client"
	}
	if role != "client" && role != "server" {
		return WireGuardConfig{}, fmt.Errorf("invalid WireGuard role %q", cfg.Role)
	}
	iface := strings.TrimSpace(cfg.Interface)
	if iface == "" {
		iface = defaultWGInterface
	}
	if !ifacePattern.MatchString(iface) {
		return WireGuardConfig{}, fmt.Errorf("invalid WireGuard interface %q", cfg.Interface)
	}
	if cfg.ListenPort < 0 || cfg.ListenPort > 65535 {
		return WireGuardConfig{}, fmt.Errorf("invalid WireGuard listenPort %d", cfg.ListenPort)
	}
	listenPort := cfg.ListenPort
	if role == "server" && listenPort == 0 {
		listenPort = defaultWGPort
	}
	mtu := cfg.MTU
	if mtu != 0 && (mtu < 1280 || mtu > 1500) {
		return WireGuardConfig{}, fmt.Errorf("invalid WireGuard MTU %d (must be 0 or 1280..1500)", mtu)
	}
	privKey := strings.TrimSpace(cfg.PrivateKey)
	if privKey != "" {
		if _, err := decodeWGKey32(privKey); err != nil {
			return WireGuardConfig{}, fmt.Errorf("invalid WireGuard privateKey: %w", err)
		}
	}
	addrs, err := splitWGAddressList(cfg.Address)
	if err != nil {
		return WireGuardConfig{}, fmt.Errorf("invalid WireGuard address: %w", err)
	}
	if cfg.Enabled {
		if privKey == "" {
			return WireGuardConfig{}, fmt.Errorf("enabled WireGuard requires privateKey")
		}
		if len(addrs) == 0 {
			return WireGuardConfig{}, fmt.Errorf("enabled WireGuard requires at least one tunnel address CIDR")
		}
	}
	out := WireGuardConfig{
		Enabled:          cfg.Enabled,
		Role:             role,
		Interface:        iface,
		PrivateKey:       privKey,
		Address:          strings.Join(addrs, ", "),
		ListenPort:       listenPort,
		MTU:              mtu,
		DNS:              strings.TrimSpace(cfg.DNS),
		AutoRouteHotspot: cfg.AutoRouteHotspot,
	}
	seenPub := map[string]struct{}{}
	for i, peer := range cfg.Peers {
		if i >= maxWGPeers {
			break
		}
		pub := strings.TrimSpace(peer.PublicKey)
		if _, err := decodeWGKey32(pub); err != nil {
			return WireGuardConfig{}, fmt.Errorf("peer %d publicKey: %w", i+1, err)
		}
		if _, dup := seenPub[pub]; dup {
			continue
		}
		seenPub[pub] = struct{}{}
		psk := strings.TrimSpace(peer.PresharedKey)
		if psk != "" {
			if _, err := decodeWGKey32(psk); err != nil {
				return WireGuardConfig{}, fmt.Errorf("peer %d presharedKey: %w", i+1, err)
			}
		}
		ep := strings.TrimSpace(peer.Endpoint)
		if ep != "" {
			h, pStr, splitErr := net.SplitHostPort(ep)
			if splitErr != nil || h == "" {
				return WireGuardConfig{}, fmt.Errorf("peer %d invalid endpoint %q", i+1, ep)
			}
			pNum, pErr := strconv.Atoi(pStr)
			if pErr != nil || pNum < 1 || pNum > 65535 {
				return WireGuardConfig{}, fmt.Errorf("peer %d invalid endpoint port %q", i+1, pStr)
			}
		}
		var allowed []string
		for _, aip := range peer.AllowedIPs {
			trimmed := strings.TrimSpace(aip)
			if trimmed == "" {
				continue
			}
			if _, _, err := net.ParseCIDR(trimmed); err != nil {
				return WireGuardConfig{}, fmt.Errorf("peer %d invalid allowedIP %q", i+1, trimmed)
			}
			allowed = append(allowed, trimmed)
		}
		if len(allowed) == 0 && role == "client" {
			allowed = []string{"0.0.0.0/0"}
		}
		keepalive := peer.PersistentKeepalive
		if keepalive < 0 || keepalive > 65535 {
			return WireGuardConfig{}, fmt.Errorf("peer %d invalid persistentKeepalive %d", i+1, keepalive)
		}
		name := strings.TrimSpace(peer.Name)
		if len(name) > 32 {
			name = name[:32]
		}
		out.Peers = append(out.Peers, WGPeerConfig{
			Name:                name,
			PublicKey:           pub,
			PresharedKey:        psk,
			Endpoint:            ep,
			AllowedIPs:          allowed,
			PersistentKeepalive: keepalive,
		})
	}
	return out, nil
}

func normalizeOpenVPNConfig(cfg OpenVPNConfig) (OpenVPNConfig, error) {
	proto := strings.ToLower(strings.TrimSpace(cfg.Proto))
	if proto == "" {
		proto = "udp"
	}
	if proto != "udp" && proto != "tcp" && proto != "udp4" && proto != "tcp4" && proto != "udp6" && proto != "tcp6" {
		return OpenVPNConfig{}, fmt.Errorf("invalid OpenVPN proto %q", cfg.Proto)
	}
	port := cfg.Port
	if port < 0 || port > 65535 {
		return OpenVPNConfig{}, fmt.Errorf("invalid OpenVPN port %d", port)
	}
	if port == 0 {
		port = 1194
	}
	name := strings.TrimSpace(cfg.ProfileName)
	if len(name) > 64 {
		name = name[:64]
	}
	remote := strings.TrimSpace(cfg.Remote)
	if len(remote) > 128 {
		remote = remote[:128]
	}
	return OpenVPNConfig{
		Enabled:          cfg.Enabled,
		ProfileName:      name,
		Remote:           remote,
		Proto:            proto,
		Port:             port,
		AutoRouteHotspot: cfg.AutoRouteHotspot,
	}, nil
}

// parseWGConfigText parses a standard wg-quick `.conf` string into WireGuardConfig.
func parseWGConfigText(raw string) (WireGuardConfig, error) {
	cfg := defaultWireGuardConfig()
	section := ""
	var currentPeer *WGPeerConfig
	var pendingPeerName string
	flushPeer := func() {
		if currentPeer != nil {
			cfg.Peers = append(cfg.Peers, *currentPeer)
			currentPeer = nil
		}
	}
	for _, line := range strings.Split(strings.ReplaceAll(raw, "\r\n", "\n"), "\n") {
		trimmed := strings.TrimSpace(line)
		if trimmed == "" {
			continue
		}
		if strings.HasPrefix(trimmed, "#") || strings.HasPrefix(trimmed, ";") {
			comment := strings.TrimSpace(strings.TrimLeft(trimmed, "#;"))
			if comment != "" && section != "peer" {
				pendingPeerName = comment
				if len(pendingPeerName) > 32 {
					pendingPeerName = pendingPeerName[:32]
				}
			}
			continue
		}
		if strings.HasPrefix(trimmed, "[") && strings.HasSuffix(trimmed, "]") {
			flushPeer()
			section = strings.ToLower(strings.TrimSpace(trimmed[1 : len(trimmed)-1]))
			if section == "peer" {
				currentPeer = &WGPeerConfig{Name: pendingPeerName}
				pendingPeerName = ""
			}
			continue
		}
		eq := strings.IndexByte(trimmed, '=')
		if eq <= 0 {
			continue
		}
		key := strings.ToLower(strings.TrimSpace(trimmed[:eq]))
		val := strings.TrimSpace(trimmed[eq+1:])
		if hashIdx := strings.Index(val, " #"); hashIdx > 0 {
			val = strings.TrimSpace(val[:hashIdx])
		}
		switch section {
		case "interface":
			switch key {
			case "privatekey":
				cfg.PrivateKey = val
			case "address":
				if cfg.Address != "" {
					cfg.Address += ", " + val
				} else {
					cfg.Address = val
				}
			case "listenport":
				p, err := strconv.Atoi(val)
				if err != nil {
					return WireGuardConfig{}, fmt.Errorf("invalid ListenPort %q", val)
				}
				cfg.ListenPort = p
			case "mtu":
				m, err := strconv.Atoi(val)
				if err != nil {
					return WireGuardConfig{}, fmt.Errorf("invalid MTU %q", val)
				}
				cfg.MTU = m
			case "dns":
				cfg.DNS = val
			}
		case "peer":
			if currentPeer == nil {
				continue
			}
			switch key {
			case "publickey":
				currentPeer.PublicKey = val
			case "presharedkey":
				currentPeer.PresharedKey = val
			case "endpoint":
				currentPeer.Endpoint = val
			case "allowedips":
				for _, part := range strings.Split(val, ",") {
					cidr := strings.TrimSpace(part)
					if cidr != "" {
						currentPeer.AllowedIPs = append(currentPeer.AllowedIPs, cidr)
					}
				}
			case "persistentkeepalive":
				if ka, err := strconv.Atoi(val); err == nil {
					currentPeer.PersistentKeepalive = ka
				}
			}
		}
	}
	flushPeer()
	if cfg.PrivateKey == "" {
		return WireGuardConfig{}, fmt.Errorf("missing [Interface] PrivateKey")
	}
	if cfg.Address == "" {
		return WireGuardConfig{}, fmt.Errorf("missing [Interface] Address")
	}
	if cfg.ListenPort == defaultWGPort && cfg.Role == "client" {
		// Client profiles normally omit ListenPort; don't pin 51820 unnecessarily.
		hasListen := strings.Contains(strings.ToLower(raw), "listenport")
		if !hasListen {
			cfg.ListenPort = 0
		}
	}
	cfg.Enabled = true
	return normalizeWireGuardConfig(cfg)
}

func renderWGClientConfig(serverPubKey, serverEndpoint, clientPrivKey, clientAddress, dns, presharedKey string) string {
	var b strings.Builder
	b.WriteString("[Interface]\n")
	b.WriteString("PrivateKey = " + strings.TrimSpace(clientPrivKey) + "\n")
	b.WriteString("Address = " + strings.TrimSpace(clientAddress) + "\n")
	if strings.TrimSpace(dns) != "" {
		b.WriteString("DNS = " + strings.TrimSpace(dns) + "\n")
	}
	b.WriteString("\n[Peer]\n")
	b.WriteString("PublicKey = " + strings.TrimSpace(serverPubKey) + "\n")
	if strings.TrimSpace(presharedKey) != "" {
		b.WriteString("PresharedKey = " + strings.TrimSpace(presharedKey) + "\n")
	}
	b.WriteString("Endpoint = " + strings.TrimSpace(serverEndpoint) + "\n")
	b.WriteString("AllowedIPs = 0.0.0.0/0, ::/0\n")
	b.WriteString("PersistentKeepalive = 25\n")
	return b.String()
}

var blockedOpenVPNDirectives = map[string]bool{
	"up":                    true,
	"down":                  true,
	"route-up":              true,
	"route-pre-down":        true,
	"ipchange":              true,
	"client-connect":        true,
	"client-disconnect":     true,
	"learn-address":         true,
	"auth-user-pass-verify": true,
	"tls-verify":            true,
	"plugin":                true,
	"script-security":       true,
}

func sanitizeOpenVPNProfile(raw string) (cleaned, remote, proto string, port int, err error) {
	if len(raw) == 0 {
		return "", "", "", 0, fmt.Errorf("empty .ovpn profile")
	}
	if len(raw) > maxOpenVPNBytes {
		return "", "", "", 0, fmt.Errorf(".ovpn profile too large (max 64 KiB)")
	}
	proto = "udp"
	port = 1194
	var lines []string
	inXMLBlock := false
	for _, line := range strings.Split(strings.ReplaceAll(raw, "\r\n", "\n"), "\n") {
		trimmed := strings.TrimSpace(line)
		if strings.HasPrefix(trimmed, "<") && !strings.HasPrefix(trimmed, "</") && strings.HasSuffix(trimmed, ">") {
			inXMLBlock = true
			lines = append(lines, line)
			continue
		}
		if strings.HasPrefix(trimmed, "</") && strings.HasSuffix(trimmed, ">") {
			inXMLBlock = false
			lines = append(lines, line)
			continue
		}
		if inXMLBlock || trimmed == "" || strings.HasPrefix(trimmed, "#") || strings.HasPrefix(trimmed, ";") {
			lines = append(lines, line)
			continue
		}
		fields := strings.Fields(trimmed)
		if len(fields) == 0 {
			continue
		}
		dir := strings.ToLower(fields[0])
		if blockedOpenVPNDirectives[dir] {
			continue
		}
		if dir == "remote" && remote == "" && len(fields) >= 2 {
			remote = fields[1]
			if len(fields) >= 3 {
				if p, convErr := strconv.Atoi(fields[2]); convErr == nil && p > 0 && p <= 65535 {
					port = p
				}
			}
			if len(fields) >= 4 {
				proto = strings.ToLower(fields[3])
			}
		} else if dir == "proto" && len(fields) >= 2 {
			proto = strings.ToLower(fields[1])
		} else if dir == "port" && len(fields) >= 2 {
			if p, convErr := strconv.Atoi(fields[1]); convErr == nil && p > 0 && p <= 65535 {
				port = p
			}
		}
		lines = append(lines, line)
	}
	lines = append(lines, "script-security 1")
	return strings.Join(lines, "\n") + "\n", remote, proto, port, nil
}

func (e *Engine) getWGKernelSupported() bool {
	if !e.wgKernelChecked {
		e.wgKernelSupported = probeWGKernelSupport()
		e.wgKernelChecked = true
	}
	return e.wgKernelSupported
}

func (e *Engine) wgConfigSignature(cfg WireGuardConfig, hotspotIface string) string {
	h := sha256.New()
	_, _ = fmt.Fprintf(h, "%t|%s|%s|%d|%s|%d|%d|%s|", cfg.Enabled, cfg.Role, cfg.Interface, len(cfg.PrivateKey), cfg.Address, cfg.ListenPort, cfg.MTU, hotspotIface)
	h.Write([]byte(cfg.PrivateKey))
	for _, p := range cfg.Peers {
		_, _ = fmt.Fprintf(h, "|%s|%s|%s|%s|%d", p.PublicKey, p.PresharedKey, p.Endpoint, strings.Join(p.AllowedIPs, ","), p.PersistentKeepalive)
	}
	return hex.EncodeToString(h.Sum(nil))
}

func (e *Engine) buildWGPeerSpecs(peers []WGPeerConfig) ([]wgPeerNetlinkSpec, error) {
	specs := make([]wgPeerNetlinkSpec, 0, len(peers))
	for _, p := range peers {
		pub, err := decodeWGKey32(p.PublicKey)
		if err != nil {
			return nil, err
		}
		spec := wgPeerNetlinkSpec{
			PublicKey:           pub,
			Endpoint:            p.Endpoint,
			PersistentKeepalive: uint16(p.PersistentKeepalive),
		}
		if p.PresharedKey != "" {
			psk, err := decodeWGKey32(p.PresharedKey)
			if err != nil {
				return nil, err
			}
			spec.HasPresharedKey = true
			spec.PresharedKey = psk
		}
		for _, cidr := range p.AllowedIPs {
			_, ipNet, err := net.ParseCIDR(cidr)
			if err != nil {
				return nil, err
			}
			ones, _ := ipNet.Mask.Size()
			if v4 := ipNet.IP.To4(); v4 != nil {
				spec.AllowedIPs = append(spec.AllowedIPs, wgAllowedIPSpec{
					Family: linuxAFInet,
					IP:     append([]byte(nil), v4...),
					CIDR:   uint8(ones),
				})
			} else if v6 := ipNet.IP.To16(); v6 != nil {
				spec.AllowedIPs = append(spec.AllowedIPs, wgAllowedIPSpec{
					Family: linuxAFInet6,
					IP:     append([]byte(nil), v6...),
					CIDR:   uint8(ones),
				})
			}
		}
		specs = append(specs, spec)
	}
	return specs, nil
}

func (e *Engine) clearWireGuardRules(ctx context.Context) {
	e.removeChain(ctx, "iptables", "filter", wgSrvInputChain, "INPUT")
	e.removeChain(ctx, "iptables", "filter", wgSrvFilterChain, "FORWARD")
	e.removeChain(ctx, "iptables", "nat", wgSrvNATChain, "POSTROUTING")
}

func (e *Engine) clearWireGuard(ctx context.Context) {
	e.clearWireGuardRules(ctx)
	iface := e.appliedWGIface
	if iface == "" {
		iface = defaultWGInterface
	}
	if _, err := e.run(ctx, "ip", "link", "show", "dev", iface); err == nil {
		_, _ = e.run(ctx, "ip", "link", "del", "dev", iface)
	}
	e.appliedWGIface = ""
	e.wgConfigSig = ""
}

func (e *Engine) wgInterfaceUp(ctx context.Context, iface string) bool {
	out, err := e.run(ctx, "ip", "-o", "link", "show", "dev", iface)
	if err != nil {
		return false
	}
	return strings.Contains(out, "UP")
}

func (e *Engine) syncWireGuard(ctx context.Context, hotspotIface string, cfg WireGuardConfig) (active bool, pubKey string, peers []WGPeerRuntimeStatus, err error) {
	if !cfg.Enabled {
		e.clearWireGuard(ctx)
		return false, "", nil, nil
	}
	if !e.getWGKernelSupported() {
		return false, "", nil, fmt.Errorf("kernel WireGuard generic netlink unsupported")
	}
	pubKey, err = deriveWGPublicKey(cfg.PrivateKey)
	if err != nil {
		return false, "", nil, err
	}
	iface := cfg.Interface
	if iface == "" {
		iface = defaultWGInterface
	}
	sig := e.wgConfigSignature(cfg, hotspotIface)
	if sig != e.wgConfigSig || !e.wgInterfaceUp(ctx, iface) {
		if e.appliedWGIface != "" && e.appliedWGIface != iface {
			_, _ = e.run(ctx, "ip", "link", "del", "dev", e.appliedWGIface)
		}
		if _, showErr := e.run(ctx, "ip", "link", "show", "dev", iface); showErr != nil {
			if _, addErr := e.run(ctx, "ip", "link", "add", "dev", iface, "type", "wireguard"); addErr != nil {
				return false, pubKey, nil, fmt.Errorf("create %s: %w", iface, addErr)
			}
		}
		privKey32, err := decodeWGKey32(cfg.PrivateKey)
		if err != nil {
			return false, pubKey, nil, err
		}
		peerSpecs, err := e.buildWGPeerSpecs(cfg.Peers)
		if err != nil {
			return false, pubKey, nil, err
		}
		if err := configureWGDevice(iface, privKey32, uint16(cfg.ListenPort), peerSpecs); err != nil {
			return false, pubKey, nil, fmt.Errorf("configure %s: %w", iface, err)
		}
		_, _ = e.run(ctx, "ip", "addr", "flush", "dev", iface)
		addrs, err := splitWGAddressList(cfg.Address)
		if err != nil {
			return false, pubKey, nil, err
		}
		for _, cidr := range addrs {
			if _, addrErr := e.run(ctx, "ip", "addr", "add", cidr, "dev", iface); addrErr != nil {
				return false, pubKey, nil, fmt.Errorf("assign %s to %s: %w", cidr, iface, addrErr)
			}
		}
		if cfg.MTU > 0 {
			_, _ = e.run(ctx, "ip", "link", "set", "dev", iface, "mtu", strconv.Itoa(cfg.MTU))
		}
		if _, upErr := e.run(ctx, "ip", "link", "set", "dev", iface, "up"); upErr != nil {
			return false, pubKey, nil, fmt.Errorf("bring up %s: %w", iface, upErr)
		}
		if cfg.Role == "server" {
			port := cfg.ListenPort
			if port == 0 {
				port = defaultWGPort
			}
			inRules := [][]string{
				{"-p", "udp", "--dport", strconv.Itoa(port), "-j", "ACCEPT"},
			}
			if inErr := e.ensureHookChainTop(ctx, "iptables", "filter", wgSrvInputChain, "INPUT", inRules); inErr != nil {
				return false, pubKey, nil, fmt.Errorf("PR_WG_SRV_IN: %w", inErr)
			}
			fwdRules := [][]string{
				{"-i", iface, "-j", "ACCEPT"},
				{"-o", iface, "-m", "state", "--state", "RELATED,ESTABLISHED", "-j", "ACCEPT"},
			}
			if fwErr := e.ensureForwardChainBeforeTether(ctx, "iptables", wgSrvFilterChain, fwdRules); fwErr != nil {
				return false, pubKey, nil, fmt.Errorf("PR_WG_SRV: %w", fwErr)
			}
			var natRules [][]string
			for _, cidr := range addrs {
				if ip, ipNet, pErr := net.ParseCIDR(cidr); pErr == nil && ip.To4() != nil {
					natRules = append(natRules, []string{"-s", ipNet.String(), "!", "-o", iface, "-j", "MASQUERADE"})
				}
			}
			if len(natRules) > 0 {
				if natErr := e.ensurePostroutingChain(ctx, "iptables", "nat", wgSrvNATChain, natRules); natErr != nil {
					return false, pubKey, nil, fmt.Errorf("PR_WG_NAT: %w", natErr)
				}
			} else {
				e.removeChain(ctx, "iptables", "nat", wgSrvNATChain, "POSTROUTING")
			}
		} else {
			e.clearWireGuardRules(ctx)
		}
		e.wgConfigSig = sig
		e.appliedWGIface = iface
	}

	reply, readErr := readWGDeviceStatus(iface)
	nameByPub := map[string]string{}
	for _, p := range cfg.Peers {
		nameByPub[p.PublicKey] = p.Name
	}
	if readErr == nil {
		for _, rp := range reply.Peers {
			rp.Name = nameByPub[rp.PublicKey]
			peers = append(peers, rp)
		}
	} else {
		for _, p := range cfg.Peers {
			peers = append(peers, WGPeerRuntimeStatus{
				Name:       p.Name,
				PublicKey:  p.PublicKey,
				Endpoint:   p.Endpoint,
				AllowedIPs: p.AllowedIPs,
			})
		}
	}
	return true, pubKey, peers, nil
}

func (e *Engine) ensureHookChainTop(ctx context.Context, tool, table, chain, hook string, rules [][]string) error {
	_, _ = e.run(ctx, tool, "-t", table, "-N", chain)
	if _, err := e.run(ctx, tool, "-t", table, "-F", chain); err != nil {
		return err
	}
	for _, rule := range rules {
		args := append([]string{"-t", table, "-A", chain}, rule...)
		if _, err := e.run(ctx, tool, args...); err != nil {
			return err
		}
	}
	wantJump := "-A " + hook + " -j " + chain
	output, _ := e.run(ctx, tool, "-t", table, "-S", hook)
	hasJump := false
	for _, line := range strings.Split(output, "\n") {
		trimmed := strings.TrimSpace(line)
		if !strings.Contains(trimmed, "-j "+chain) {
			continue
		}
		if trimmed == wantJump {
			hasJump = true
			continue
		}
		delRule := strings.TrimSpace(strings.Replace(trimmed, "-A "+hook, "-D "+hook, 1))
		fields := strings.Fields(delRule)
		if len(fields) >= 3 {
			_, _ = e.run(ctx, tool, append([]string{"-t", table}, fields...)...)
		}
	}
	if !hasJump {
		if _, err := e.run(ctx, tool, "-t", table, "-I", hook, "-j", chain); err != nil {
			return err
		}
	}
	return nil
}

func findOpenVPNBinary() string {
	for _, cand := range []string{
		"/data/adb/pocket-router/bin/openvpn",
		"/data/adb/modules/pocket_router_core/bin/openvpn",
		"/system/bin/openvpn",
		"/system/xbin/openvpn",
	} {
		if info, err := os.Stat(cand); err == nil && !info.IsDir() && info.Mode()&0111 != 0 {
			return cand
		}
	}
	return ""
}

func hasStoredOpenVPNProfile(base string) bool {
	if strings.TrimSpace(base) == "" {
		return false
	}
	info, err := os.Stat(filepath.Join(base, openvpnProfileFile))
	return err == nil && !info.IsDir() && info.Size() > 0
}

func (e *Engine) deleteOpenVPNProfile(ctx context.Context) error {
	if e.runSlot != nil {
		select {
		case e.runSlot <- struct{}{}:
			defer func() { <-e.runSlot }()
		case <-ctx.Done():
			return ctx.Err()
		}
	}
	netCfg, err := loadNetworkConfig(e.base)
	if err != nil {
		return fmt.Errorf("load network config: %w", err)
	}
	e.stopOpenVPN()
	if err := os.Remove(filepath.Join(e.base, openvpnProfileFile)); err != nil && !errors.Is(err, os.ErrNotExist) {
		return fmt.Errorf("remove %s: %w", openvpnProfileFile, err)
	}
	_ = os.Remove(filepath.Join(e.base, "openvpn.pid"))
	netCfg.OpenVPN = defaultOpenVPNConfig()
	return writeNetworkConfig(e.base, netCfg)
}

func (e *Engine) stopOpenVPN() {
	e.ovpnMu.Lock()
	defer e.ovpnMu.Unlock()
	if e.ovpnCmd != nil && e.ovpnCmd.Process != nil {
		_ = e.ovpnCmd.Process.Kill()
		_, _ = e.ovpnCmd.Process.Wait()
	}
	e.ovpnCmd = nil
	e.ovpnProfileSig = ""
}

func (e *Engine) syncOpenVPN(ctx context.Context, cfg OpenVPNConfig) (active, binAvailable bool, err error) {
	bin := findOpenVPNBinary()
	binAvailable = bin != ""
	if !cfg.Enabled {
		e.stopOpenVPN()
		return false, binAvailable, nil
	}
	if !binAvailable {
		e.stopOpenVPN()
		return false, false, fmt.Errorf("openvpn binary not installed; use native kernel WireGuard")
	}
	profilePath := filepath.Join(e.base, openvpnProfileFile)
	raw, readErr := os.ReadFile(profilePath)
	if readErr != nil {
		e.stopOpenVPN()
		return false, true, fmt.Errorf("missing %s", openvpnProfileFile)
	}
	sum := sha256.Sum256(raw)
	sig := hex.EncodeToString(sum[:])
	e.ovpnMu.Lock()
	running := e.ovpnCmd != nil && e.ovpnCmd.Process != nil && e.ovpnProfileSig == sig
	e.ovpnMu.Unlock()
	if running {
		if _, linkErr := e.run(ctx, "ip", "link", "show", "dev", openvpnIface); linkErr == nil {
			return true, true, nil
		}
	}
	e.stopOpenVPN()
	cmd := exec.Command(bin,
		"--config", profilePath,
		"--dev", openvpnIface,
		"--dev-type", "tun",
		"--script-security", "1",
		"--writepid", filepath.Join(e.base, "openvpn.pid"),
	)
	if startErr := cmd.Start(); startErr != nil {
		return false, true, fmt.Errorf("start openvpn: %w", startErr)
	}
	e.ovpnMu.Lock()
	e.ovpnCmd = cmd
	e.ovpnProfileSig = sig
	e.ovpnMu.Unlock()
	return true, true, nil
}
