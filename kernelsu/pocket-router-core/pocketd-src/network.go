package main

import (
	"context"
	"encoding/json"
	"fmt"
	"net"
	"os"
	"path/filepath"
	"sort"
	"strconv"
	"strings"
	"time"
)

const (
	dnsNATChain      = "PR_DNS"
	dnsGuardChain    = "PR_DNS_GUARD"
	dhcpPostNATChain = "PR_DHCP_NAT"
	lanForwardChain  = "PR_LAN_FWD"
	lanInputChain    = "PR_LAN_INPUT"
	maxBlockedPorts  = 16
	defaultPanelPort = 8080
)

// DNSClientRule defines a custom DNS or bypass rule for a client MAC address.
type DNSClientRule struct {
	MAC    string `json:"mac"`
	Mode   string `json:"mode"`             // "inherit" | "custom" | "bypass"
	Server string `json:"server,omitempty"` // mode == "custom" iken IPv4
}

// DNSConfig holds hotspot-wide DNS redirection, local filtering, and DoT/IPv6 protection settings.
type DNSConfig struct {
	Enabled bool            `json:"enabled"`
	Server  string          `json:"server,omitempty"`
	Enforce bool            `json:"enforce"`
	Clients []DNSClientRule `json:"clients,omitempty"`
	Filter  DNSFilterConfig `json:"filter,omitempty"`
}

// FirewallConfig configures client isolation and advanced firewall settings.
type FirewallConfig struct {
	ClientIsolation    bool           `json:"clientIsolation"`
	BlockRouterAccess  bool           `json:"blockRouterAccess"`
	BlockIPv6          bool           `json:"blockIpv6"`
	AllowWebPanel      bool           `json:"allowWebPanel"`
	WebPanelPort       int            `json:"webPanelPort"`
	BlockedPorts       []int          `json:"blockedPorts,omitempty"`
	AllowlistMode      bool           `json:"allowlistMode"`
	AllowlistClients   []string       `json:"allowlistClients,omitempty"`
	SynFloodProtection bool           `json:"synFloodProtection"`
	SynRatePerSec      int            `json:"synRatePerSec,omitempty"`
	SynBurst           int            `json:"synBurst,omitempty"`
	Rules              []FirewallRule `json:"rules,omitempty"`
}

// NetworkConfig defines the schema of `/data/adb/pocket-router/network.json`.
type NetworkConfig struct {
	DNS          DNSConfig         `json:"dns"`
	Firewall     FirewallConfig    `json:"firewall"`
	QoS          QoSConfig         `json:"qos"`
	VPN          VPNConfig         `json:"vpn"`
	WAN          WANConfig         `json:"wan"`
	PortForwards []PortForwardRule `json:"portForwards,omitempty"`
	StaticRoutes []StaticRouteRule `json:"staticRoutes,omitempty"`
	Alerts       AlertConfig       `json:"alerts"`
	Groups       []DeviceGroup     `json:"groups,omitempty"`
	DHCP         DHCPConfig        `json:"dhcp"`
	WireGuard    WireGuardConfig   `json:"wireguard"`
	OpenVPN      OpenVPNConfig     `json:"openvpn"`
	Portal       PortalConfig      `json:"portal"`
}

type networkRuntimeStatus struct {
	Interface              string             `json:"interface"`
	DNSApplied             bool               `json:"dnsApplied"`
	DNSEnforceApplied      bool               `json:"dnsEnforceApplied"`
	DNSFilterActive             bool               `json:"dnsFilterActive"`
	DNSFilterPort               int                `json:"dnsFilterPort,omitempty"`
	DNSFilterRulesCount         int                `json:"dnsFilterRulesCount"`
	DNSFilterExternalRulesCount int                `json:"dnsFilterExternalRulesCount"`
	DNSFilterDhcpLanCount       int                `json:"dnsFilterDhcpLanCount"`
	IsolationApplied       bool               `json:"isolationApplied"`
	RouterGuardApplied     bool               `json:"routerGuardApplied"`
	IPv6BlockedApplied     bool               `json:"ipv6BlockedApplied"`
	BlockedPortsCount      int                `json:"blockedPortsCount"`
	FirewallRulesApplied   int                `json:"firewallRulesApplied"`
	AllowlistApplied       bool               `json:"allowlistApplied"`
	SynFloodApplied        bool               `json:"synFloodApplied"`
	GroupsCount            int                `json:"groupsCount"`
	GroupMembersCount      int                `json:"groupMembersCount"`
	QoSApplied             bool               `json:"qosApplied"`
	QoSProfile             string             `json:"qosProfile,omitempty"`
	QoSFairQueueApplied    bool               `json:"qosFairQueueApplied"`
	QoSClientsCount        int                `json:"qosClientsCount"`
	ShaperBackend          string             `json:"shaperBackend,omitempty"`
	ShaperHTBSupported     bool               `json:"shaperHtbSupported"`
	ShaperCAKESupported    bool               `json:"shaperCakeSupported"`
	ShaperActiveClients    int                `json:"shaperActiveClients"`
	VPNApplied             bool               `json:"vpnApplied"`
	VPNInterface           string             `json:"vpnInterface,omitempty"`
	VPNAvailableInterfaces []string           `json:"vpnAvailableInterfaces,omitempty"`
	VPNKillSwitchActive    bool               `json:"vpnKillSwitchActive"`
	VPNClientsCount        int                `json:"vpnClientsCount"`
	WANApplied             bool               `json:"wanApplied"`
	WANMode                string             `json:"wanMode,omitempty"`
	WANInterface           string             `json:"wanInterface,omitempty"`
	WANDefaultInterface    string             `json:"wanDefaultInterface,omitempty"`
	WANAvailable           []WANInterfaceInfo `json:"wanAvailable,omitempty"`
	WANFailoverActive      bool               `json:"wanFailoverActive"`
	WANPrimaryHealthy      bool               `json:"wanPrimaryHealthy"`
	WANLatencyMs           int64              `json:"wanLatencyMs"`
	WANFailCount           int                `json:"wanFailCount"`
	PortForwardsApplied    int                `json:"portForwardsApplied"`
	StaticRoutesApplied    int                `json:"staticRoutesApplied"`
	DHCPLeases             []DHCPLeaseInfo    `json:"dhcpLeases,omitempty"`
	DHCPServerActive       bool               `json:"dhcpServerActive"`
	DHCPMode               string             `json:"dhcpMode,omitempty"`
	DHCPSubnet             string             `json:"dhcpSubnet,omitempty"`
	DHCPGateway            string             `json:"dhcpGateway,omitempty"`
	DHCPPoolRange          string             `json:"dhcpPoolRange,omitempty"`
	DHCPReservationsCount  int                   `json:"dhcpReservationsCount"`
	DHCPManagedLeasesCount int                   `json:"dhcpManagedLeasesCount"`
	WGKernelSupported      bool                  `json:"wgKernelSupported"`
	WGActive               bool                  `json:"wgActive"`
	WGRole                 string                `json:"wgRole,omitempty"`
	WGInterface            string                `json:"wgInterface,omitempty"`
	WGPublicKey            string                `json:"wgPublicKey,omitempty"`
	WGListenPort           int                   `json:"wgListenPort,omitempty"`
	WGPeers                []WGPeerRuntimeStatus `json:"wgPeers,omitempty"`
	OpenVPNBinaryAvailable bool                  `json:"openvpnBinaryAvailable"`
	OpenVPNProfileStored   bool                  `json:"openvpnProfileStored"`
	OpenVPNActive          bool                  `json:"openvpnActive"`
	PortalActive           bool                  `json:"portalActive"`
	PortalPort             int                   `json:"portalPort,omitempty"`
	PortalMode             string                `json:"portalMode,omitempty"`
	PortalSessionsCount    int                   `json:"portalSessionsCount"`
	PortalVouchersCount    int                   `json:"portalVouchersCount"`
	PortalSessions         []PortalSession       `json:"portalSessions,omitempty"`
	PortalVoucherUses      map[string]int        `json:"portalVoucherUses,omitempty"`
	LastError              string                `json:"lastError,omitempty"`
	LastSyncAtMillis       int64              `json:"lastSyncAtMillis"`
}

func defaultNetworkConfig() NetworkConfig {
	return NetworkConfig{
		Firewall: FirewallConfig{
			AllowWebPanel: true,
			WebPanelPort:  defaultPanelPort,
			SynRatePerSec: defaultSynRate,
			SynBurst:      defaultSynBurst,
		},
		QoS:    defaultQoSConfig(),
		VPN:    defaultVPNConfig(),
		WAN:    defaultWANConfig(),
		Alerts:    defaultAlertConfig(),
		DHCP:      defaultDHCPConfig(),
		WireGuard: defaultWireGuardConfig(),
		OpenVPN:   defaultOpenVPNConfig(),
		Portal:    defaultPortalConfig(),
	}
}

func validDNSIPv4(raw string) (string, bool) {
	trimmed := strings.TrimSpace(raw)
	ip := net.ParseIP(trimmed)
	if ip == nil {
		return "", false
	}
	v4 := ip.To4()
	if v4 == nil {
		return "", false
	}
	if v4.IsUnspecified() || v4.IsLoopback() || v4.IsMulticast() || v4.Equal(net.IPv4bcast) {
		return "", false
	}
	return v4.String(), true
}

func normalizeNetworkConfig(cfg NetworkConfig) (NetworkConfig, error) {
	out := NetworkConfig{
		DNS: DNSConfig{
			Enabled: cfg.DNS.Enabled,
			Enforce: cfg.DNS.Enforce,
		},
		Firewall: FirewallConfig{
			ClientIsolation:   cfg.Firewall.ClientIsolation,
			BlockRouterAccess: cfg.Firewall.BlockRouterAccess,
			BlockIPv6:         cfg.Firewall.BlockIPv6,
			AllowWebPanel:     cfg.Firewall.AllowWebPanel,
			WebPanelPort:      cfg.Firewall.WebPanelPort,
		},
	}

	if strings.TrimSpace(cfg.DNS.Server) != "" {
		server, ok := validDNSIPv4(cfg.DNS.Server)
		if !ok {
			return NetworkConfig{}, fmt.Errorf("invalid DNS IPv4 server %q", cfg.DNS.Server)
		}
		out.DNS.Server = server
	}
	if out.DNS.Enabled && out.DNS.Server == "" {
		return NetworkConfig{}, fmt.Errorf("enabled DNS policy requires a valid IPv4 server")
	}
	filterCfg, err := normalizeDNSFilterConfig(cfg.DNS.Filter)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.DNS.Filter = filterCfg

	seenMAC := map[string]struct{}{}
	for _, entry := range cfg.DNS.Clients {
		mac := strings.ToLower(strings.TrimSpace(entry.MAC))
		if !macPattern.MatchString(mac) {
			return NetworkConfig{}, fmt.Errorf("invalid DNS client MAC %q", entry.MAC)
		}
		if _, dup := seenMAC[mac]; dup {
			continue
		}
		seenMAC[mac] = struct{}{}
		switch entry.Mode {
		case "inherit":
			continue
		case "bypass":
			out.DNS.Clients = append(out.DNS.Clients, DNSClientRule{MAC: mac, Mode: "bypass"})
		case "custom":
			server, ok := validDNSIPv4(entry.Server)
			if !ok {
				return NetworkConfig{}, fmt.Errorf("invalid custom DNS server for %s", mac)
			}
			out.DNS.Clients = append(out.DNS.Clients, DNSClientRule{MAC: mac, Mode: "custom", Server: server})
		default:
			return NetworkConfig{}, fmt.Errorf("invalid DNS client mode %q", entry.Mode)
		}
	}
	sort.Slice(out.DNS.Clients, func(i, j int) bool { return out.DNS.Clients[i].MAC < out.DNS.Clients[j].MAC })

	fw, err := normalizeFirewallConfig(cfg.Firewall)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.Firewall = fw

	qos, err := normalizeQoSConfig(cfg.QoS)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.QoS = qos

	vpn, err := normalizeVPNConfig(cfg.VPN)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.VPN = vpn

	wan, err := normalizeWANConfig(cfg.WAN)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.WAN = wan

	pf, err := normalizePortForwards(cfg.PortForwards)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.PortForwards = pf

	sr, err := normalizeStaticRoutes(cfg.StaticRoutes)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.StaticRoutes = sr

	alerts, err := normalizeAlertConfig(cfg.Alerts)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.Alerts = alerts

	groups, err := normalizeDeviceGroups(cfg.Groups)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.Groups = groups

	forcedMembers := map[string]string{}
	for _, g := range out.Groups {
		if !g.ForceSafeSearch {
			continue
		}
		for _, m := range g.Members {
			forcedMembers[m] = g.ID
		}
	}
	for _, c := range out.DNS.Clients {
		if gid, ok := forcedMembers[c.MAC]; ok {
			return NetworkConfig{}, fmt.Errorf("group %s: Force SafeSearch requires members to inherit DNS (%s uses %s)", gid, c.MAC, c.Mode)
		}
	}
	for _, cp := range out.DNS.Filter.ClientPolicies {
		if cp.BypassSafeSearch {
			if gid, ok := forcedMembers[cp.MAC]; ok {
				return NetworkConfig{}, fmt.Errorf("group %s: Force SafeSearch cannot be combined with Bypass SafeSearch on %s", gid, cp.MAC)
			}
		}
	}
	effRoutes := effectiveDNSClients(out.DNS, out.Groups)
	nonInheritRoute := make(map[string]string, len(effRoutes))
	for _, r := range effRoutes {
		nonInheritRoute[r.MAC] = r.Mode
	}
	effFilter := effectiveDNSFilterPolicies(out.DNS.Filter, out.Groups)
	for mac, pol := range effFilter {
		if pol.ForceSafeSearch {
			if mode, routedAway := nonInheritRoute[mac]; routedAway {
				return NetworkConfig{}, fmt.Errorf("Force SafeSearch on %s requires Inherit DNS route (effective DNS mode is %s)", mac, mode)
			}
		}
	}

	dhcp, err := normalizeDHCPConfig(cfg.DHCP)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.DHCP = dhcp

	wgCfg, err := normalizeWireGuardConfig(cfg.WireGuard)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.WireGuard = wgCfg

	ovpnCfg, err := normalizeOpenVPNConfig(cfg.OpenVPN)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.OpenVPN = ovpnCfg

	portalCfg, err := normalizePortalConfig(cfg.Portal)
	if err != nil {
		return NetworkConfig{}, err
	}
	out.Portal = portalCfg

	return out, nil
}

func loadNetworkConfig(base string) (NetworkConfig, error) {
	path := filepath.Join(base, "network.json")
	data, err := os.ReadFile(path)
	if err != nil {
		if os.IsNotExist(err) {
			return defaultNetworkConfig(), nil
		}
		return defaultNetworkConfig(), err
	}
	cfg := defaultNetworkConfig()
	if err := json.Unmarshal(data, &cfg); err != nil {
		return defaultNetworkConfig(), err
	}
	return normalizeNetworkConfig(cfg)
}

func writeNetworkStatus(base string, status networkRuntimeStatus) {
	status.LastSyncAtMillis = time.Now().UnixMilli()
	data, err := json.Marshal(status)
	if err != nil {
		return
	}
	_ = atomicWrite(filepath.Join(base, "network.status.json"), string(data)+"\n", 0600)
}

func (e *Engine) discoverHotspotCIDRs(ctx context.Context, iface string) []string {
	output, err := e.run(ctx, "ip", "-o", "-4", "addr", "show", "dev", iface)
	if err != nil {
		return nil
	}
	var out []string
	seen := map[string]bool{}
	for _, field := range strings.Fields(output) {
		if !strings.Contains(field, "/") {
			continue
		}
		_, ipNet, parseErr := net.ParseCIDR(field)
		if parseErr == nil && ipNet != nil && ipNet.IP.To4() != nil {
			s := ipNet.String()
			if !seen[s] {
				seen[s] = true
				out = append(out, s)
			}
		}
	}
	return out
}

func (e *Engine) discoverHotspotCIDR(ctx context.Context, iface string) string {
	cidrs := e.discoverHotspotCIDRs(ctx, iface)
	if len(cidrs) == 0 {
		return ""
	}
	return cidrs[0]
}

func (e *Engine) cleanupAppliedDHCPSubnet(ctx context.Context) {
	if e.appliedDHCPSub != "" {
		parts := strings.SplitN(e.appliedDHCPSub, "@", 2)
		if len(parts) == 2 {
			_, _ = e.run(ctx, "ip", "-4", "addr", "del", parts[0], "dev", parts[1])
			if _, ipNet, err := net.ParseCIDR(parts[0]); err == nil && ipNet != nil {
				_, _ = e.run(ctx, "ip", "-4", "route", "del", ipNet.String(), "dev", parts[1], "table", parts[1])
			}
		}
		e.appliedDHCPSub = ""
	}
	e.removeChain(ctx, "iptables", "nat", dhcpPostNATChain, "POSTROUTING")
	e.setActiveCustomGatewayIP("")
}

func (e *Engine) removeChain(ctx context.Context, tool, table, chain string, hooks ...string) {
	if _, err := e.run(ctx, tool, "-t", table, "-S", chain); err != nil {
		return
	}
	for _, hook := range hooks {
		output, _ := e.run(ctx, tool, "-t", table, "-S", hook)
		prefix := "-A " + hook
		for _, line := range strings.Split(output, "\n") {
			if !strings.Contains(line, "-j "+chain) {
				continue
			}
			rule := strings.TrimSpace(strings.Replace(line, prefix, "-D "+hook, 1))
			fields := strings.Fields(rule)
			if len(fields) < 3 {
				continue
			}
			_, _ = e.run(ctx, tool, append([]string{"-t", table}, fields...)...)
		}
	}
	_, _ = e.run(ctx, tool, "-t", table, "-F", chain)
	_, _ = e.run(ctx, tool, "-t", table, "-X", chain)
}

func (e *Engine) ensureChainRules(ctx context.Context, tool, table, chain, hook, iface string, rules [][]string) error {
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
	jump := "-A " + hook + " -i " + iface + " -j " + chain
	output, _ := e.run(ctx, tool, "-t", table, "-S", hook)
	hasJump := false
	for _, line := range strings.Split(output, "\n") {
		trimmed := strings.TrimSpace(line)
		if !strings.Contains(trimmed, "-j "+chain) {
			continue
		}
		if trimmed == jump {
			hasJump = true
			continue
		}
		// Remove jumps belonging to the previous hotspot interface.
		delRule := strings.TrimSpace(strings.Replace(trimmed, "-A "+hook, "-D "+hook, 1))
		fields := strings.Fields(delRule)
		if len(fields) >= 3 {
			_, _ = e.run(ctx, tool, append([]string{"-t", table}, fields...)...)
		}
	}
	if !hasJump {
		if _, err := e.run(ctx, tool, "-t", table, "-I", hook, "-i", iface, "-j", chain); err != nil {
			return err
		}
	}
	return nil
}

func (e *Engine) ensureMultiHookChain(ctx context.Context, tool, table, chain string, hooks []string, iface string, rules [][]string) error {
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
	for _, hook := range hooks {
		jump := "-A " + hook + " -i " + iface + " -j " + chain
		output, _ := e.run(ctx, tool, "-t", table, "-S", hook)
		hasJump := false
		for _, line := range strings.Split(output, "\n") {
			trimmed := strings.TrimSpace(line)
			if !strings.Contains(trimmed, "-j "+chain) {
				continue
			}
			if trimmed == jump {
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
			if _, err := e.run(ctx, tool, "-t", table, "-I", hook, "-i", iface, "-j", chain); err != nil {
				return err
			}
		}
	}
	return nil
}

func (e *Engine) networkChainsPresent(ctx context.Context, iface string, wantDNS, wantGuard, wantFwdV4, wantFwdV6, wantInput, wantQoS, wantVPNFwd, wantWANFwd, wantPortFwd, wantPortalNAT, wantPortalFwd, wantDHCPNAT, wantDHCPIn bool) bool {
	if wantDNS {
		out, err := e.run(ctx, "iptables", "-t", "nat", "-S", "PREROUTING")
		if err != nil || !strings.Contains(out, "-A PREROUTING -i "+iface+" -j "+dnsNATChain) {
			return false
		}
	}
	if wantGuard {
		out, err := e.run(ctx, "iptables", "-t", "filter", "-S", "FORWARD")
		if err != nil || !strings.Contains(out, "-A FORWARD -i "+iface+" -j "+dnsGuardChain) {
			return false
		}
	}
	if wantFwdV4 {
		out, err := e.run(ctx, "iptables", "-t", "filter", "-S", "FORWARD")
		if err != nil || !strings.Contains(out, "-A FORWARD -i "+iface+" -j "+lanForwardChain) {
			return false
		}
	}
	if wantFwdV6 {
		out, err := e.run(ctx, "ip6tables", "-t", "filter", "-S", "FORWARD")
		if err != nil || !strings.Contains(out, "-A FORWARD -i "+iface+" -j "+lanForwardChain) {
			return false
		}
	}
	if wantInput {
		out, err := e.run(ctx, "iptables", "-t", "filter", "-S", "INPUT")
		if err != nil || !strings.Contains(out, "-A INPUT -i "+iface+" -j "+lanInputChain) {
			return false
		}
	}
	if wantQoS {
		out, err := e.run(ctx, "iptables", "-t", "mangle", "-S", "FORWARD")
		if err != nil ||
			!strings.Contains(out, "-A FORWARD -i "+iface+" -j "+qosChain) ||
			!strings.Contains(out, "-A FORWARD -o "+iface+" -j "+qosChain) {
			return false
		}
	}
	if wantVPNFwd {
		out, err := e.run(ctx, "iptables", "-t", "filter", "-S", "FORWARD")
		if err != nil || !strings.Contains(out, "-j "+vpnForwardChain) {
			return false
		}
	}
	if wantWANFwd {
		out, err := e.run(ctx, "iptables", "-t", "filter", "-S", "FORWARD")
		if err != nil || !strings.Contains(out, "-j "+wanForwardChain) {
			return false
		}
	}
	if wantPortFwd {
		out, err := e.run(ctx, "iptables", "-t", "nat", "-S", "PREROUTING")
		if err != nil || !strings.Contains(out, "-j "+portFwdNATChain) {
			return false
		}
	}
	if wantPortalNAT {
		outN, errN := e.run(ctx, "iptables", "-t", "nat", "-S", "PREROUTING")
		if errN != nil || !strings.Contains(outN, "-j "+portalNATChain) {
			return false
		}
	}
	if wantPortalFwd {
		outF, errF := e.run(ctx, "iptables", "-t", "filter", "-S", "FORWARD")
		if errF != nil || !strings.Contains(outF, "-j "+portalFwdChain) {
			return false
		}
		if outF6, errF6 := e.run(ctx, "ip6tables", "-t", "filter", "-S", "FORWARD"); errF6 == nil && !strings.Contains(outF6, "-j "+portalFwdChain) {
			return false
		}
	}
	if wantDHCPNAT {
		outP, errP := e.run(ctx, "iptables", "-t", "nat", "-S", "POSTROUTING")
		if errP != nil || !strings.Contains(outP, "-j "+dhcpPostNATChain) {
			return false
		}
	}
	if wantDHCPIn {
		outI, errI := e.run(ctx, "iptables", "-t", "filter", "-S", "INPUT")
		if errI != nil || !strings.Contains(outI, "-A INPUT -i "+iface+" -j "+dhcpInputChain) {
			return false
		}
	}
	return true
}

func (e *Engine) clearAllNetworkChains(ctx context.Context) {
	e.removeChain(ctx, "iptables", "nat", dhcpNATChain, "PREROUTING")
	e.removeChain(ctx, "iptables", "filter", dhcpInputChain, "INPUT")
	if e.dhcpServer != nil {
		e.dhcpServer.Stop()
	}
	e.removeChain(ctx, "iptables", "nat", portalNATChain, "PREROUTING")
	e.removeChain(ctx, "iptables", "filter", portalFwdChain, "FORWARD")
	e.removeChain(ctx, "ip6tables", "filter", portalFwdChain, "FORWARD")
	e.portalFwdSig = ""
	if e.portalServer != nil {
		e.portalServer.Stop()
	}
	e.cleanupAppliedDHCPSubnet(ctx)
	e.removeChain(ctx, "iptables", "nat", dnsNATChain, "PREROUTING")
	e.removeChain(ctx, "iptables", "filter", dnsGuardChain, "FORWARD")
	e.removeChain(ctx, "ip6tables", "filter", dnsGuardChain, "FORWARD", "INPUT")
	e.removeChain(ctx, "iptables", "filter", lanForwardChain, "FORWARD")
	e.removeChain(ctx, "ip6tables", "filter", lanForwardChain, "FORWARD")
	e.removeChain(ctx, "iptables", "filter", synFloodChain, lanForwardChain)
	e.removeChain(ctx, "ip6tables", "filter", synFloodChain, lanForwardChain)
	e.removeChain(ctx, "iptables", "filter", lanInputChain, "INPUT")
	e.removeChain(ctx, "ip6tables", "filter", lanInputChain, "INPUT")
	e.removeChain(ctx, "iptables", "mangle", qosChain, "FORWARD")
	e.removeChain(ctx, "ip6tables", "mangle", qosChain, "FORWARD")
	e.removeChain(ctx, "ip6tables", "filter", clientBlockChain, "FORWARD")
	e.ipv6BlockSig = ""
	e.clearVPNRouting(ctx)
	e.clearWireGuard(ctx)
	e.stopOpenVPN()
	e.clearWANRouting(ctx)
	e.clearPortForwards(ctx)
	e.clearStaticRoutes(ctx)
}

func buildDNSLeases(leases []DHCPLeaseInfo, reservations []DHCPReservation) []DHCPLeaseInfo {
	if len(reservations) == 0 {
		return leases
	}
	out := make([]DHCPLeaseInfo, len(leases), len(leases)+len(reservations))
	copy(out, leases)
	matched := make(map[string]bool, len(leases))
	for _, l := range leases {
		if l.Reserved && l.MAC != "" {
			matched[strings.ToLower(strings.TrimSpace(l.MAC))] = true
		}
	}
	for _, r := range reservations {
		mac := strings.ToLower(strings.TrimSpace(r.MAC))
		host := strings.TrimSpace(r.Hostname)
		if mac == "" || host == "" || matched[mac] {
			continue
		}
		out = append(out, DHCPLeaseInfo{
			MAC:              mac,
			Reserved:         true,
			ReservedHostname: host,
		})
	}
	return out
}

func (e *Engine) syncNetworkPolicy(ctx context.Context, hotspotInterface string, shaperTargetsOpt ...shaperClientTarget) {
	e.syncNetworkPolicyWithOptions(ctx, hotspotInterface, false, shaperTargetsOpt...)
}

func (e *Engine) syncNetworkPolicyWithOptions(ctx context.Context, hotspotInterface string, skipAutoBlocklistRefresh bool, shaperTargetsOpt ...shaperClientTarget) {
	status := networkRuntimeStatus{Interface: hotspotInterface}
	status.WGKernelSupported = e.getWGKernelSupported()
	status.OpenVPNBinaryAvailable = findOpenVPNBinary() != ""
	caps := e.getShaperCapabilities(ctx)
	status.ShaperHTBSupported = caps.HTB
	status.ShaperCAKESupported = caps.CAKE
	cfg, err := loadNetworkConfig(e.base)
	if err != nil {
		logf("skip invalid network policy: %v", err)
		status.LastError = err.Error()
		writeNetworkStatus(e.base, status)
		return
	}

	effDNSClients := effectiveDNSClients(cfg.DNS, cfg.Groups)
	effQoSClients := effectiveQoSClients(cfg.QoS, cfg.Groups)
	status.GroupsCount = len(cfg.Groups)
	status.GroupMembersCount = countGroupMembers(cfg.Groups)

	hasCustomDNS := false
	var bypassMACs []string
	for _, client := range effDNSClients {
		if client.Mode == "custom" {
			hasCustomDNS = true
		} else if client.Mode == "bypass" {
			bypassMACs = append(bypassMACs, client.MAC)
		}
	}
	wantDNS := (cfg.DNS.Enabled && cfg.DNS.Server != "") || cfg.DNS.Filter.Enabled || hasCustomDNS
	wantGuard := cfg.DNS.Enforce && ((cfg.DNS.Enabled && cfg.DNS.Server != "") || cfg.DNS.Filter.Enabled)
	wantFwdV4 := cfg.Firewall.ClientIsolation || len(cfg.Firewall.BlockedPorts) > 0 ||
		cfg.Firewall.AllowlistMode || len(cfg.Firewall.AllowlistClients) > 0 ||
		cfg.Firewall.SynFloodProtection || hasEnabledFirewallRules(cfg.Firewall.Rules)
	wantFwdV6 := wantFwdV4 || cfg.Firewall.BlockIPv6
	wantInput := cfg.Firewall.BlockRouterAccess
	wantQoS := cfg.QoS.Enabled || len(effQoSClients) > 0
	wantVPN := cfg.VPN.Enabled ||
		(cfg.WireGuard.Enabled && cfg.WireGuard.Role == "client" && cfg.WireGuard.AutoRouteHotspot) ||
		(cfg.OpenVPN.Enabled && cfg.OpenVPN.AutoRouteHotspot)
	wantWAN := cfg.WAN.Mode != "" && cfg.WAN.Mode != "auto"
	wantPF := false
	wantPFMAC := false
	for _, pf := range cfg.PortForwards {
		if pf.Enabled {
			wantPF = true
			if pf.TargetMAC != "" {
				wantPFMAC = true
			}
		}
	}
	wantSR := false
	for _, sr := range cfg.StaticRoutes {
		if sr.Enabled {
			wantSR = true
			break
		}
	}
	if e.alerts != nil {
		e.alerts.SetConfig(cfg.Alerts)
	}
	var earlyErrs []string
	wgActive, wgPubKey, wgPeers, wgErr := e.syncWireGuard(ctx, hotspotInterface, cfg.WireGuard)
	if wgErr != nil {
		earlyErrs = append(earlyErrs, "WireGuard: "+wgErr.Error())
	}
	status.WGActive = wgActive
	status.WGPublicKey = wgPubKey
	status.WGPeers = wgPeers
	if cfg.WireGuard.Enabled || wgActive {
		status.WGRole = cfg.WireGuard.Role
		status.WGInterface = cfg.WireGuard.Interface
		status.WGListenPort = cfg.WireGuard.ListenPort
	}
	ovpnActive, ovpnBin, ovpnErr := e.syncOpenVPN(ctx, cfg.OpenVPN)
	status.OpenVPNBinaryAvailable = ovpnBin
	status.OpenVPNProfileStored = hasStoredOpenVPNProfile(e.base)
	status.OpenVPNActive = ovpnActive
	if ovpnErr != nil {
		earlyErrs = append(earlyErrs, "OpenVPN: "+ovpnErr.Error())
	}

	availableVPNs := e.discoverVPNInterfaces(ctx)
	if cfg.WireGuard.Enabled && cfg.WireGuard.Role == "server" && cfg.WireGuard.Interface != "" {
		filtered := availableVPNs[:0]
		for _, v := range availableVPNs {
			if v != cfg.WireGuard.Interface {
				filtered = append(filtered, v)
			}
		}
		availableVPNs = filtered
	}
	status.VPNAvailableInterfaces = availableVPNs
	availableWANs := e.discoverWANInterfaces(ctx, hotspotInterface)
	defaultUpstream := ""
	if hotspotInterface != "" && ifacePattern.MatchString(hotspotInterface) {
		defaultUpstream = e.discoverHotspotUpstreamTable(ctx, hotspotInterface)
	}
	status.WANAvailable = availableWANs
	status.WANDefaultInterface = defaultUpstream
	status.WANMode = cfg.WAN.Mode
	leases := e.discoverDHCPLeases(ctx)
	if e.dhcpServer != nil {
		managed := e.dhcpServer.ActiveLeases()
		if len(managed) > 0 {
			byMAC := map[string]DHCPLeaseInfo{}
			for _, l := range leases {
				byMAC[strings.ToLower(l.MAC)] = l
			}
			for _, ml := range managed {
				byMAC[strings.ToLower(ml.MAC)] = ml
			}
			merged := make([]DHCPLeaseInfo, 0, len(byMAC))
			for _, l := range byMAC {
				merged = append(merged, l)
			}
			sort.Slice(merged, func(i, j int) bool { return merged[i].MAC < merged[j].MAC })
			leases = merged
		}
		status.DHCPManagedLeasesCount = len(managed)
	}
	if len(leases) > 0 {
		resByMAC := make(map[string]DHCPReservation, len(cfg.DHCP.Reservations))
		for _, r := range cfg.DHCP.Reservations {
			resByMAC[strings.ToLower(strings.TrimSpace(r.MAC))] = r
		}
		for i := range leases {
			if r, ok := resByMAC[strings.ToLower(strings.TrimSpace(leases[i].MAC))]; ok && leases[i].IPv4 == r.IPv4 {
				leases[i].Reserved = true
				leases[i].ReservedHostname = strings.TrimSpace(r.Hostname)
				if strings.TrimSpace(leases[i].Hostname) == "" && leases[i].ReservedHostname != "" {
					leases[i].Hostname = leases[i].ReservedHostname
				}
			} else {
				leases[i].Reserved = false
				leases[i].ReservedHostname = ""
			}
		}
	}
	status.DHCPLeases = leases
	status.DHCPMode = cfg.DHCP.Mode
	status.DHCPReservationsCount = len(cfg.DHCP.Reservations)

	if hotspotInterface == "" || !ifacePattern.MatchString(hotspotInterface) {
		e.setActiveWANInterface("")
		if e.dnsProxy != nil {
			e.dnsProxy.Stop()
			e.dnsProxy.SetActiveBlocklists(cfg.DNS.Filter.Blocklists)
			e.dnsProxy.MaybePruneBlocklists(cfg.DNS.Filter.Blocklists)
		}
		if e.dhcpServer != nil {
			e.dhcpServer.Stop()
		}
		e.cleanupAppliedDHCPSubnet(ctx)
		e.removeChain(ctx, "iptables", "nat", dhcpNATChain, "PREROUTING")
		e.removeChain(ctx, "iptables", "filter", dhcpInputChain, "INPUT")
		if e.portalServer != nil && !cfg.Portal.Enabled {
			e.portalServer.Stop()
		}
		e.networkHash = ""
		if !wantDNS && !wantGuard && !wantFwdV4 && !wantFwdV6 && !wantInput && !wantQoS && !wantVPN && !wantWAN && !wantPF && !wantSR && !cfg.WireGuard.Enabled && !cfg.OpenVPN.Enabled && !cfg.Portal.Enabled {
			e.clearAllNetworkChains(ctx)
		}
		if len(earlyErrs) > 0 {
			status.LastError = strings.Join(earlyErrs, "; ")
		}
		writeNetworkStatus(e.base, status)
		return
	}

	var customSubNorm string
	var customSubGW net.IP
	var customSubNet *net.IPNet
	wantDHCP := cfg.DHCP.Enabled && (cfg.DHCP.Mode == "full" || len(cfg.DHCP.Reservations) > 0)
	if wantDHCP && cfg.DHCP.Mode == "full" && cfg.DHCP.CustomSubnet != "" {
		if normSub, subGW, subNet, ok := validHostIPv4CIDR(cfg.DHCP.CustomSubnet); ok {
			customSubNorm = normSub
			customSubGW = subGW
			customSubNet = subNet
		}
	}

	primaryIP := ""
	var primaryNet *net.IPNet
	firstIP := ""
	var firstNet *net.IPNet
	customSubPresent := false
	if cfg.Firewall.ClientIsolation || cfg.DNS.Filter.Enabled || cfg.DHCP.Enabled || cfg.Portal.Enabled || wantSR || customSubNet != nil {
		if out, err := e.run(ctx, "ip", "-o", "-4", "addr", "show", "dev", hotspotInterface); err == nil {
			for _, field := range strings.Fields(out) {
				if strings.Contains(field, "/") {
					if ip, ipNet, perr := net.ParseCIDR(field); perr == nil && ip.To4() != nil {
						ipStr := ip.To4().String()
						if firstIP == "" {
							firstIP = ipStr
							firstNet = ipNet
						}
						if customSubGW != nil && ip.To4().Equal(customSubGW) {
							customSubPresent = true
							continue
						}
						if primaryIP == "" {
							primaryIP = ipStr
							primaryNet = ipNet
						}
					}
				}
			}
		}
	}
	// A canceled lookup does not mean the hotspot lost its address.
	if ctx.Err() != nil {
		return
	}
	if primaryIP == "" && firstIP != "" {
		primaryIP = firstIP
		primaryNet = firstNet
	}

	buildSubnets := func(effNet, priNet *net.IPNet) ([]*net.IPNet, []string) {
		var nets []*net.IPNet
		var cidrs []string
		seen := map[string]bool{}
		for _, n := range []*net.IPNet{effNet, priNet} {
			if n == nil {
				continue
			}
			s := n.String()
			if seen[s] {
				continue
			}
			seen[s] = true
			nets = append(nets, n)
			cidrs = append(cidrs, s)
		}
		return nets, cidrs
	}

	effectiveIP := primaryIP
	effectiveNet := primaryNet
	if customSubGW != nil && customSubNet != nil {
		effectiveIP = customSubGW.String()
		effectiveNet = customSubNet
	}
	allSubnets, allCIDRs := buildSubnets(effectiveNet, primaryNet)
	wantDHCPNAT := customSubNet != nil && defaultUpstream != ""
	wantDHCPIn := wantDHCP && e.dhcpServer != nil
	if customSubGW != nil && primaryIP != "" && effectiveIP != primaryIP {
		wantDNS = true
	}
	var macToIP map[string]string
	ipToMAC := map[string]string{}
	var clientIPSig []string
	if len(effQoSClients) > 0 || (cfg.VPN.Enabled && len(cfg.VPN.Clients) > 0) || wantPFMAC || cfg.DNS.Filter.Enabled || cfg.Portal.Enabled {
		macToIP = e.discoverClientIPs(ctx, hotspotInterface)
		for mac, ip := range macToIP {
			if ip != "" && mac != "" {
				ipToMAC[ip] = strings.ToLower(mac)
			}
		}
		for _, client := range effQoSClients {
			clientIPSig = append(clientIPSig, "q:"+client.MAC+"="+macToIP[client.MAC])
		}
		for _, client := range cfg.VPN.Clients {
			clientIPSig = append(clientIPSig, "v:"+client.MAC+"="+macToIP[client.MAC])
		}
		for _, pf := range cfg.PortForwards {
			if pf.Enabled && pf.TargetMAC != "" {
				clientIPSig = append(clientIPSig, "pf:"+pf.TargetMAC+"="+macToIP[pf.TargetMAC])
			}
		}
	}
	for _, l := range leases {
		if l.IPv4 != "" && l.MAC != "" {
			if _, exists := ipToMAC[l.IPv4]; !exists {
				ipToMAC[l.IPv4] = strings.ToLower(l.MAC)
			}
		}
	}
	if e.dnsProxy != nil && cfg.DNS.Filter.Enabled {
		e.dnsProxy.UpdateClientMap(ipToMAC)
	}
	var wanSig []string
	for _, w := range availableWANs {
		wanSig = append(wanSig, w.Name+"="+w.IPv4+":"+strconv.FormatBool(w.HasDefaultRoute))
	}
	var leaseSig []string
	for _, l := range leases {
		leaseSig = append(leaseSig, l.MAC+"="+l.IPv4+":"+l.Hostname)
	}
	wanTarget, wanFailover, wanPrimaryHealthy, wanLatencyMs, wanFailCount := e.evaluateWANFailover(ctx, cfg.WAN, availableWANs, defaultUpstream, time.Now())
	status.WANFailoverActive = wanFailover
	status.WANPrimaryHealthy = wanPrimaryHealthy
	status.WANLatencyMs = wanLatencyMs
	status.WANFailCount = wanFailCount

	nowEpoch := time.Now().Unix()
	var portalAuthMACs []string
	var portalSessions []PortalSession
	var portalVoucherUses map[string]int
	if e.portalServer != nil {
		if cfg.Portal.Enabled {
			portalAuthMACs = e.portalServer.AuthorizedMACs(nowEpoch)
			portalSessions, portalVoucherUses = e.portalServer.SnapshotSessions(nowEpoch)
		} else {
			_, portalVoucherUses = e.portalServer.SnapshotSessions(nowEpoch)
		}
	}
	status.PortalMode = cfg.Portal.Mode
	status.PortalVouchersCount = len(cfg.Portal.Vouchers)
	status.PortalSessionsCount = len(portalSessions)
	status.PortalSessions = portalSessions
	status.PortalVoucherUses = portalVoucherUses
	wantPortalNAT := cfg.Portal.Enabled && effectiveIP != ""
	wantPortalFwd := cfg.Portal.Enabled

	wantVPNFwd := wantVPN && (len(availableVPNs) > 0 || cfg.VPN.Interface != "" || cfg.VPN.KillSwitch)
	wantWANFwd := wantWAN && (wanTarget != "" || !cfg.WAN.FallbackToAuto)
	var shaperSigParts []string
	for _, st := range shaperTargetsOpt {
		shaperSigParts = append(shaperSigParts, fmt.Sprintf("%s=%d", st.MAC, st.DownMbps))
	}
	sort.Strings(shaperSigParts)
	hotspotIfIndex := lookupInterfaceIndex(hotspotInterface)
	rawJSON, _ := json.Marshal(cfg)
	desiredHash := fmt.Sprintf("%s#%d|%s|%s|%s|%s|%s|%t|%t|%t|%t|%d|%d|%s|%s|%s|%s|%s|%s|%s", hotspotInterface, hotspotIfIndex, primaryIP, effectiveIP, strings.Join(allCIDRs, ","), defaultUpstream, wanTarget, wanFailover, wanPrimaryHealthy, wantDHCPNAT, status.OpenVPNProfileStored, wanLatencyMs, wanFailCount, strings.Join(wanSig, ","), strings.Join(availableVPNs, ","), strings.Join(clientIPSig, ","), strings.Join(leaseSig, ","), strings.Join(shaperSigParts, ","), strings.Join(portalAuthMACs, ","), string(rawJSON))
	if desiredHash == e.networkHash && (customSubGW == nil || customSubPresent) && (e.dnsProxy == nil || e.dnsProxy.MatchesActiveBlocklists(cfg.DNS.Filter.Blocklists)) && e.networkChainsPresent(ctx, hotspotInterface, wantDNS, wantGuard, wantFwdV4, wantFwdV6, wantInput, wantQoS, wantVPNFwd, wantWANFwd, wantPF, wantPortalNAT, wantPortalFwd, wantDHCPNAT, wantDHCPIn) {
		var dnsRulesChanged bool
		var ovpnStoredChanged bool
		var snapStats DNSQueriesResponse
		if prev, readErr := os.ReadFile(filepath.Join(e.base, "network.status.json")); readErr == nil {
			var prevStatus networkRuntimeStatus
			if json.Unmarshal(prev, &prevStatus) == nil && prevStatus.OpenVPNProfileStored != status.OpenVPNProfileStored {
				ovpnStoredChanged = true
			}
		}
		if e.dnsProxy != nil {
			if !skipAutoBlocklistRefresh {
				e.dnsProxy.MaybeRefreshBlocklists(cfg.DNS.Filter)
			}
			if cfg.DNS.Filter.Enabled {
				snapStats = e.dnsProxy.SnapshotQueries()
				if prev, readErr := os.ReadFile(filepath.Join(e.base, "network.status.json")); readErr == nil {
					var prevStatus networkRuntimeStatus
					if json.Unmarshal(prev, &prevStatus) == nil {
						if prevStatus.DNSFilterRulesCount != snapStats.RulesCount ||
							prevStatus.DNSFilterExternalRulesCount != snapStats.ExternalRulesCount ||
							prevStatus.DNSFilterDhcpLanCount != snapStats.DhcpLanCount {
							dnsRulesChanged = true
						}
					}
				}
			}
		}
		if wgActive || ovpnActive || ovpnStoredChanged || len(earlyErrs) > 0 || dnsRulesChanged {
			if len(earlyErrs) > 0 {
				status.LastError = strings.Join(earlyErrs, "; ")
			}
			// Keep previously synced runtime flags accurate while refreshing live WG peer stats and DNS counts.
			if prev, readErr := os.ReadFile(filepath.Join(e.base, "network.status.json")); readErr == nil {
				var prevStatus networkRuntimeStatus
				if json.Unmarshal(prev, &prevStatus) == nil {
					prevStatus.WGKernelSupported = status.WGKernelSupported
					prevStatus.WGActive = status.WGActive
					prevStatus.WGRole = status.WGRole
					prevStatus.WGInterface = status.WGInterface
					prevStatus.WGPublicKey = status.WGPublicKey
					prevStatus.WGListenPort = status.WGListenPort
					prevStatus.WGPeers = status.WGPeers
					prevStatus.OpenVPNBinaryAvailable = status.OpenVPNBinaryAvailable
					prevStatus.OpenVPNProfileStored = status.OpenVPNProfileStored
					prevStatus.OpenVPNActive = status.OpenVPNActive
					if dnsRulesChanged {
						prevStatus.DNSFilterRulesCount = snapStats.RulesCount
						prevStatus.DNSFilterExternalRulesCount = snapStats.ExternalRulesCount
						prevStatus.DNSFilterDhcpLanCount = snapStats.DhcpLanCount
					}
					prevStatus.LastError = status.LastError
					writeNetworkStatus(e.base, prevStatus)
					return
				}
			}
			writeNetworkStatus(e.base, status)
		}
		return
	}

	var errs []string
	errs = append(errs, earlyErrs...)

	// 0) Local DHCP server & optional custom subnet (must run before DNSProxy, Portal, Firewall, and WebPanel)
	prevCustomGW := e.getActiveCustomGatewayIP()
	prevAppliedSub := e.appliedDHCPSub
	customSubActive := false
	wantSubKey := ""
	if wantDHCP && cfg.DHCP.Mode == "full" && customSubNorm != "" {
		wantSubKey = customSubNorm + "@" + hotspotInterface
	}
	if e.appliedDHCPSub != "" && e.appliedDHCPSub != wantSubKey {
		e.cleanupAppliedDHCPSubnet(ctx)
	}
	if wantDHCP {
		dhcpGW := net.ParseIP(primaryIP).To4()
		dhcpNet := primaryNet
		if cfg.DHCP.Mode == "full" && customSubNorm != "" && customSubGW != nil && customSubNet != nil {
			if _, aErr := e.run(ctx, "ip", "-4", "addr", "replace", customSubNorm, "dev", hotspotInterface); aErr != nil {
				errs = append(errs, "DHCP customSubnet: "+aErr.Error())
				e.setActiveCustomGatewayIP("")
				e.removeChain(ctx, "iptables", "nat", dhcpPostNATChain, "POSTROUTING")
				effectiveIP = primaryIP
				effectiveNet = primaryNet
				allSubnets, allCIDRs = buildSubnets(effectiveNet, primaryNet)
			} else {
				e.appliedDHCPSub = wantSubKey
				e.setActiveCustomGatewayIP(customSubGW.String())
				_, _ = e.run(ctx, "ip", "-4", "route", "replace", customSubNet.String(), "dev", hotspotInterface, "proto", "static", "scope", "link", "src", customSubGW.String(), "table", hotspotInterface)
				dhcpGW = customSubGW
				dhcpNet = customSubNet
				effectiveIP = customSubGW.String()
				effectiveNet = customSubNet
				customSubActive = true
				allSubnets, allCIDRs = buildSubnets(effectiveNet, primaryNet)
				if defaultUpstream != "" {
					natRules := [][]string{{"-s", customSubNet.String(), "-o", defaultUpstream, "-j", "MASQUERADE"}}
					if nErr := e.ensurePostroutingChain(ctx, "iptables", "nat", dhcpPostNATChain, natRules); nErr != nil {
						errs = append(errs, "PR_DHCP_NAT: "+nErr.Error())
					}
				} else {
					e.removeChain(ctx, "iptables", "nat", dhcpPostNATChain, "POSTROUTING")
				}
			}
		} else {
			e.setActiveCustomGatewayIP("")
			e.removeChain(ctx, "iptables", "nat", dhcpPostNATChain, "POSTROUTING")
		}
		if e.dhcpServer != nil && dhcpGW != nil && dhcpNet != nil {
			dhcpActive, poolRange, dhcpErr := e.dhcpServer.Sync(cfg.DHCP, hotspotInterface, dhcpGW, dhcpNet)
			if dhcpErr != nil {
				errs = append(errs, "DHCPd: "+dhcpErr.Error())
			} else {
				status.DHCPServerActive = dhcpActive
				status.DHCPGateway = dhcpGW.String()
				status.DHCPSubnet = dhcpNet.String()
				status.DHCPPoolRange = poolRange
			}
		}
		// Always retire legacy NAT REDIRECT chain (0.0.0.0 -> unicast triggers martian_source drops).
		e.removeChain(ctx, "iptables", "nat", dhcpNATChain, "PREROUTING")
		if status.DHCPServerActive {
			var dhcpInRules [][]string
			if cfg.DHCP.Mode == "full" {
				dhcpInRules = append(dhcpInRules, []string{"-p", "udp", "--dport", "67", "-j", "DROP"})
			} else {
				for _, r := range cfg.DHCP.Reservations {
					dhcpInRules = append(dhcpInRules, []string{"-m", "mac", "--mac-source", r.MAC, "-p", "udp", "--dport", "67", "-j", "DROP"})
				}
			}
			if err := e.ensureChainRules(ctx, "iptables", "filter", dhcpInputChain, "INPUT", hotspotInterface, dhcpInRules); err != nil {
				errs = append(errs, "PR_DHCP_IN: "+err.Error())
			}
		} else {
			e.removeChain(ctx, "iptables", "filter", dhcpInputChain, "INPUT")
		}
	} else {
		e.setActiveCustomGatewayIP("")
		e.removeChain(ctx, "iptables", "nat", dhcpPostNATChain, "POSTROUTING")
		if e.dhcpServer != nil {
			e.dhcpServer.Stop()
		}
		e.removeChain(ctx, "iptables", "nat", dhcpNATChain, "PREROUTING")
		e.removeChain(ctx, "iptables", "filter", dhcpInputChain, "INPUT")
	}
	if e.webPanel != nil && (prevCustomGW != e.getActiveCustomGatewayIP() || prevAppliedSub != e.appliedDHCPSub) {
		e.webPanel.Reconcile(hotspotInterface)
	}

	// 0.5) Local DNS proxy / ad-blocker (bound strictly to effectiveIP:5354 + SO_BINDTODEVICE)
	var dnsProxyErr error
	if e.dnsProxy != nil {
		effPolicies := effectiveDNSFilterPolicies(cfg.DNS.Filter, cfg.Groups)
		dnsLeases := buildDNSLeases(leases, cfg.DHCP.Reservations)
		dnsRunning, rulesCount, dnsErr := e.dnsProxy.Sync(cfg.DNS.Filter, cfg.DNS.Server, hotspotInterface, effectiveIP, ipToMAC, dnsLeases, effPolicies)
		dnsProxyErr = dnsErr
		if dnsErr != nil {
			errs = append(errs, "DNSProxy: "+dnsErr.Error())
		} else {
			status.DNSFilterActive = dnsRunning
			if dnsRunning {
				status.DNSFilterPort = localDNSPort
			}
			if !skipAutoBlocklistRefresh {
				e.dnsProxy.MaybeRefreshBlocklists(cfg.DNS.Filter)
			}
			snapStats := e.dnsProxy.SnapshotQueries()
			status.DNSFilterRulesCount = rulesCount
			status.DNSFilterExternalRulesCount = snapStats.ExternalRulesCount
			status.DNSFilterDhcpLanCount = snapStats.DhcpLanCount
		}
	}

	// 0.7) Captive portal HTTP server (:8088) and redirect/filter rules
	if cfg.Portal.Enabled && e.portalServer != nil {
		portalActive, pErr := e.portalServer.Sync(cfg.Portal, effectiveIP, ipToMAC)
		if pErr != nil {
			errs = append(errs, "Portal: "+pErr.Error())
		}
		portalReady := pErr == nil && portalActive
		status.PortalActive = portalReady
		if portalReady {
			status.PortalPort = localPortalPort
			var extraBypass []string
			if primaryIP != "" && primaryIP != effectiveIP {
				extraBypass = append(extraBypass, primaryIP)
			}
			natRules := buildPortalNATRules(effectiveIP, extraBypass, portalAuthMACs)
			if err := e.ensureChainRules(ctx, "iptables", "nat", portalNATChain, "PREROUTING", hotspotInterface, natRules); err != nil {
				errs = append(errs, "PR_PORTAL_NAT: "+err.Error())
			}
		} else {
			// Do not redirect tcp/80 to a closed or mismatched address while the current IP is not bound.
			e.removeChain(ctx, "iptables", "nat", portalNATChain, "PREROUTING")
		}
		// Always keep guest forwarding restrictions active while portal is enabled,
		// skipping redundant flush/repopulate passes when policy and hooks match.
		desiredPortalFwdSig := hotspotInterface + "|" + strings.Join(portalAuthMACs, ",")
		portalFwdUpToDate := e.portalFwdSig == desiredPortalFwdSig
		if portalFwdUpToDate {
			outF4, errF4 := e.run(ctx, "iptables", "-t", "filter", "-S", "FORWARD")
			if errF4 != nil || !strings.Contains(outF4, "-j "+portalFwdChain) {
				portalFwdUpToDate = false
			}
		}
		if portalFwdUpToDate {
			if outF6, errF6 := e.run(ctx, "ip6tables", "-t", "filter", "-S", "FORWARD"); errF6 == nil && !strings.Contains(outF6, "-j "+portalFwdChain) {
				portalFwdUpToDate = false
			}
		}
		if !portalFwdUpToDate {
			v4Fwd, v6Fwd := buildPortalFwdRules(portalAuthMACs, true)
			v4OK := true
			if err := e.ensureChainRules(ctx, "iptables", "filter", portalFwdChain, "FORWARD", hotspotInterface, v4Fwd); err != nil {
				v4Drop, _ := buildPortalFwdRules(portalAuthMACs, false)
				if err2 := e.ensureChainRules(ctx, "iptables", "filter", portalFwdChain, "FORWARD", hotspotInterface, v4Drop); err2 != nil {
					errs = append(errs, "PR_PORTAL_FWD v4: "+err2.Error())
					v4OK = false
				}
			}
			if err := e.ensureChainRules(ctx, "ip6tables", "filter", portalFwdChain, "FORWARD", hotspotInterface, v6Fwd); err != nil {
				_, v6Drop := buildPortalFwdRules(portalAuthMACs, false)
				if err2 := e.ensureChainRules(ctx, "ip6tables", "filter", portalFwdChain, "FORWARD", hotspotInterface, v6Drop); err2 != nil {
					logf("PR_PORTAL_FWD v6: %v", err2)
				}
			}
			if v4OK {
				e.portalFwdSig = desiredPortalFwdSig
			} else {
				e.portalFwdSig = ""
			}
		}
	} else {
		if e.portalServer != nil {
			e.portalServer.Stop()
		}
		e.removeChain(ctx, "iptables", "nat", portalNATChain, "PREROUTING")
		e.removeChain(ctx, "iptables", "filter", portalFwdChain, "FORWARD")
		e.removeChain(ctx, "ip6tables", "filter", portalFwdChain, "FORWARD")
		e.portalFwdSig = ""
	}

	// 1) DNS redirection (PR_DNS / nat PREROUTING)
	if wantDNS {
		var rules [][]string
		for _, client := range effDNSClients {
			if client.Mode == "bypass" {
				rules = append(rules,
					[]string{"-m", "mac", "--mac-source", client.MAC, "-p", "udp", "--dport", "53", "-j", "RETURN"},
					[]string{"-m", "mac", "--mac-source", client.MAC, "-p", "tcp", "--dport", "53", "-j", "RETURN"},
				)
			} else if client.Mode == "custom" {
				rules = append(rules,
					[]string{"-m", "mac", "--mac-source", client.MAC, "-p", "udp", "--dport", "53", "-j", "DNAT", "--to-destination", client.Server + ":53"},
					[]string{"-m", "mac", "--mac-source", client.MAC, "-p", "tcp", "--dport", "53", "-j", "DNAT", "--to-destination", client.Server + ":53"},
				)
			}
		}
		if cfg.DNS.Filter.Enabled && status.DNSFilterActive {
			p := strconv.Itoa(localDNSPort)
			if effectiveIP != "" {
				dest := net.JoinHostPort(effectiveIP, p)
				rules = append(rules,
					[]string{"-p", "udp", "--dport", "53", "-j", "DNAT", "--to-destination", dest},
					[]string{"-p", "tcp", "--dport", "53", "-j", "DNAT", "--to-destination", dest},
				)
			} else {
				rules = append(rules,
					[]string{"-p", "udp", "--dport", "53", "-j", "REDIRECT", "--to-ports", p},
					[]string{"-p", "tcp", "--dport", "53", "-j", "REDIRECT", "--to-ports", p},
				)
			}
		} else if cfg.DNS.Filter.Enabled {
			fallback := cfg.DNS.Server
			if fallback == "" {
				fallback = defaultDNSUpstream
			}
			if dnsProxyErr == nil {
				errs = append(errs, "DNSProxy: inactive; falling back to upstream DNS "+fallback)
			}
			rules = append(rules,
				[]string{"-p", "udp", "--dport", "53", "-j", "DNAT", "--to-destination", fallback + ":53"},
				[]string{"-p", "tcp", "--dport", "53", "-j", "DNAT", "--to-destination", fallback + ":53"},
			)
		} else if cfg.DNS.Enabled && cfg.DNS.Server != "" {
			rules = append(rules,
				[]string{"-p", "udp", "--dport", "53", "-j", "DNAT", "--to-destination", cfg.DNS.Server + ":53"},
				[]string{"-p", "tcp", "--dport", "53", "-j", "DNAT", "--to-destination", cfg.DNS.Server + ":53"},
			)
		} else if customSubActive && primaryIP != "" && effectiveIP != primaryIP {
			// Bridge DNS queries sent to the custom gateway IP onto Android's dnsmasq on primaryIP:53.
			rules = append(rules,
				[]string{"-d", effectiveIP, "-p", "udp", "--dport", "53", "-j", "DNAT", "--to-destination", primaryIP + ":53"},
				[]string{"-d", effectiveIP, "-p", "tcp", "--dport", "53", "-j", "DNAT", "--to-destination", primaryIP + ":53"},
			)
		}
		if len(rules) > 0 {
			if err := e.ensureChainRules(ctx, "iptables", "nat", dnsNATChain, "PREROUTING", hotspotInterface, rules); err != nil {
				errs = append(errs, "PR_DNS: "+err.Error())
			} else {
				status.DNSApplied = true
			}
		} else {
			e.removeChain(ctx, "iptables", "nat", dnsNATChain, "PREROUTING")
		}
	} else {
		e.removeChain(ctx, "iptables", "nat", dnsNATChain, "PREROUTING")
	}

	// 2) DNS koruma (DoT 853 ve IPv6 DNS 53 engeli)
	if wantGuard {
		var v4Rules, v6Rules [][]string
		for _, mac := range bypassMACs {
			v4Rules = append(v4Rules, []string{"-m", "mac", "--mac-source", mac, "-j", "RETURN"})
			v6Rules = append(v6Rules, []string{"-m", "mac", "--mac-source", mac, "-j", "RETURN"})
		}
		v4Rules = append(v4Rules,
			[]string{"-p", "tcp", "--dport", "853", "-j", "DROP"},
			[]string{"-p", "udp", "--dport", "853", "-j", "DROP"},
		)
		v6Rules = append(v6Rules,
			[]string{"-p", "tcp", "--dport", "853", "-j", "DROP"},
			[]string{"-p", "udp", "--dport", "853", "-j", "DROP"},
			[]string{"-p", "udp", "--dport", "53", "-j", "DROP"},
			[]string{"-p", "tcp", "--dport", "53", "-j", "DROP"},
		)
		if err := e.ensureChainRules(ctx, "iptables", "filter", dnsGuardChain, "FORWARD", hotspotInterface, v4Rules); err != nil {
			errs = append(errs, "PR_DNS_GUARD v4: "+err.Error())
		} else {
			status.DNSEnforceApplied = true
		}
		if err := e.ensureMultiHookChain(ctx, "ip6tables", "filter", dnsGuardChain, []string{"FORWARD", "INPUT"}, hotspotInterface, v6Rules); err != nil {
			logf("PR_DNS_GUARD v6: %v", err)
		}
	} else {
		e.removeChain(ctx, "iptables", "filter", dnsGuardChain, "FORWARD")
		e.removeChain(ctx, "ip6tables", "filter", dnsGuardChain, "FORWARD", "INPUT")
	}

	// 3) LAN client isolation, SYN flood, custom rules, allowlist, IPv6, and blocked ports (PR_LAN_FWD)
	synRules, fwV4Rules, fwV6Rules, enabledFWRules := buildFirewallRules(hotspotInterface, allCIDRs, cfg.Firewall)
	if cfg.Firewall.SynFloodProtection {
		if err := e.ensureStandaloneChain(ctx, "iptables", "filter", synFloodChain, synRules); err != nil {
			errs = append(errs, "PR_SYN_FLOOD v4: "+err.Error())
		} else {
			status.SynFloodApplied = true
		}
		if !cfg.Firewall.BlockIPv6 && !cfg.Firewall.AllowlistMode {
			if err := e.ensureStandaloneChain(ctx, "ip6tables", "filter", synFloodChain, synRules); err != nil {
				logf("PR_SYN_FLOOD v6: %v", err)
			}
		}
	}

	if wantFwdV4 {
		if err := e.ensureChainRules(ctx, "iptables", "filter", lanForwardChain, "FORWARD", hotspotInterface, fwV4Rules); err != nil {
			errs = append(errs, "PR_LAN_FWD v4: "+err.Error())
		} else {
			status.IsolationApplied = cfg.Firewall.ClientIsolation
			status.BlockedPortsCount = len(cfg.Firewall.BlockedPorts)
			status.FirewallRulesApplied = enabledFWRules
			status.AllowlistApplied = cfg.Firewall.AllowlistMode || len(cfg.Firewall.AllowlistClients) > 0
		}
	} else {
		e.removeChain(ctx, "iptables", "filter", lanForwardChain, "FORWARD")
	}

	if wantFwdV6 {
		if err := e.ensureChainRules(ctx, "ip6tables", "filter", lanForwardChain, "FORWARD", hotspotInterface, fwV6Rules); err != nil {
			if cfg.Firewall.BlockIPv6 || cfg.Firewall.AllowlistMode {
				errs = append(errs, "PR_LAN_FWD v6: "+err.Error())
			} else {
				logf("PR_LAN_FWD v6: %v", err)
			}
		} else {
			status.IPv6BlockedApplied = cfg.Firewall.BlockIPv6 || cfg.Firewall.AllowlistMode
		}
	} else {
		e.removeChain(ctx, "ip6tables", "filter", lanForwardChain, "FORWARD")
	}

	if !cfg.Firewall.SynFloodProtection {
		e.removeChain(ctx, "iptables", "filter", synFloodChain, lanForwardChain)
		e.removeChain(ctx, "ip6tables", "filter", synFloodChain, lanForwardChain)
	}

	// 4) Local access restriction to the router phone (PR_LAN_INPUT)
	if wantInput {
		v4Rules := [][]string{
			{"-m", "state", "--state", "RELATED,ESTABLISHED", "-j", "ACCEPT"},
			{"-p", "icmp", "-j", "ACCEPT"},
		}
		if status.DHCPServerActive && cfg.DHCP.Mode == "full" {
			v4Rules = append(v4Rules, []string{"-p", "udp", "--dport", "68", "-j", "ACCEPT"})
		} else {
			if status.DHCPServerActive {
				for _, r := range cfg.DHCP.Reservations {
					v4Rules = append(v4Rules, []string{"-m", "mac", "--mac-source", r.MAC, "-p", "udp", "--dport", "67", "-j", "DROP"})
				}
			}
			v4Rules = append(v4Rules, []string{"-p", "udp", "--dport", "67:68", "-j", "ACCEPT"})
		}
		v4Rules = append(v4Rules,
			[]string{"-p", "udp", "--dport", "53", "-j", "ACCEPT"},
			[]string{"-p", "tcp", "--dport", "53", "-j", "ACCEPT"},
		)
		v6Rules := [][]string{
			{"-m", "state", "--state", "RELATED,ESTABLISHED", "-j", "ACCEPT"},
			{"-p", "icmpv6", "-j", "ACCEPT"},
			{"-p", "udp", "--dport", "546:547", "-j", "ACCEPT"},
			{"-p", "udp", "--dport", "53", "-j", "ACCEPT"},
			{"-p", "tcp", "--dport", "53", "-j", "ACCEPT"},
		}
		if status.DNSFilterActive {
			dp := strconv.Itoa(localDNSPort)
			v4Rules = append(v4Rules,
				[]string{"-p", "udp", "--dport", dp, "-j", "ACCEPT"},
				[]string{"-p", "tcp", "--dport", dp, "-j", "ACCEPT"},
			)
		}
		if status.PortalActive {
			v4Rules = append(v4Rules, []string{"-p", "tcp", "--dport", strconv.Itoa(localPortalPort), "-j", "ACCEPT"})
		}
		if cfg.Firewall.AllowWebPanel {
			wp := strconv.Itoa(cfg.Firewall.WebPanelPort)
			v4Rules = append(v4Rules, []string{"-p", "tcp", "--dport", wp, "-j", "ACCEPT"})
			v6Rules = append(v6Rules, []string{"-p", "tcp", "--dport", wp, "-j", "ACCEPT"})
		}
		v4Rules = append(v4Rules, []string{"-j", "DROP"})
		v6Rules = append(v6Rules, []string{"-j", "DROP"})
		if err := e.ensureChainRules(ctx, "iptables", "filter", lanInputChain, "INPUT", hotspotInterface, v4Rules); err != nil {
			errs = append(errs, "PR_LAN_INPUT v4: "+err.Error())
		} else {
			status.RouterGuardApplied = true
		}
		if err := e.ensureChainRules(ctx, "ip6tables", "filter", lanInputChain, "INPUT", hotspotInterface, v6Rules); err != nil {
			logf("PR_LAN_INPUT v6: %v", err)
		}
	} else {
		e.removeChain(ctx, "iptables", "filter", lanInputChain, "INPUT")
		e.removeChain(ctx, "ip6tables", "filter", lanInputChain, "INPUT")
	}

	// 5) QoS priority profiles and per-device priorities (PR_QOS / mangle FORWARD)
	if wantQoS {
		effQoSCfg := cfg.QoS
		effQoSCfg.Clients = effQoSClients
		v4Rules, v6Rules := buildQoSRules(hotspotInterface, effQoSCfg, macToIP)
		if err := e.ensureBidirectionalChain(ctx, "iptables", "mangle", qosChain, "FORWARD", hotspotInterface, v4Rules); err != nil {
			errs = append(errs, "PR_QOS v4: "+err.Error())
		} else {
			status.QoSApplied = true
			if cfg.QoS.Enabled {
				status.QoSProfile = cfg.QoS.Profile
			}
			status.QoSClientsCount = len(effQoSClients)
		}
		if err := e.ensureBidirectionalChain(ctx, "ip6tables", "mangle", qosChain, "FORWARD", hotspotInterface, v6Rules); err != nil {
			logf("PR_QOS v6: %v", err)
		}
	} else {
		e.removeChain(ctx, "iptables", "mangle", qosChain, "FORWARD")
		e.removeChain(ctx, "ip6tables", "mangle", qosChain, "FORWARD")
	}

	shaperBackend, shaperActive, fqApplied, htbMACs, shaperErr := e.syncTrafficShaper(ctx, hotspotInterface, cfg.QoS, effQoSClients, shaperTargetsOpt)
	status.ShaperBackend = shaperBackend
	status.ShaperActiveClients = shaperActive
	e.htbShapedMACs = htbMACs
	if shaperErr != nil {
		errs = append(errs, "Shaper: "+shaperErr.Error())
	} else {
		status.QoSFairQueueApplied = fqApplied
	}

	// 6) VPN tunnel routing (PR_VPN_FWD, PR_VPN_NAT, ip rule + table 190)
	effVPN := cfg.VPN
	if cfg.WireGuard.Enabled && cfg.WireGuard.Role == "client" && cfg.WireGuard.AutoRouteHotspot && wgActive {
		effVPN.Enabled = true
		if effVPN.Interface == "" {
			effVPN.Interface = cfg.WireGuard.Interface
		}
	} else if cfg.OpenVPN.Enabled && cfg.OpenVPN.AutoRouteHotspot && ovpnActive {
		effVPN.Enabled = true
		if effVPN.Interface == "" {
			effVPN.Interface = openvpnIface
		}
	}
	vpnApplied, vpnIface, vpnKillSwitch, vpnErr := e.syncVPNPolicy(ctx, hotspotInterface, effVPN, macToIP, availableVPNs)
	if vpnErr != nil {
		errs = append(errs, vpnErr.Error())
	} else {
		status.VPNApplied = vpnApplied
		status.VPNInterface = vpnIface
		status.VPNKillSwitchActive = vpnKillSwitch
		status.VPNClientsCount = len(cfg.VPN.Clients)
	}

	// 7) WAN upstream selection (PR_WAN_FWD, PR_WAN_NAT, ip rule pref 20700)
	wanApplied, wanIface, wanErr := e.syncWANPolicy(ctx, hotspotInterface, cfg.WAN, availableWANs, defaultUpstream, wanTarget)
	if wanErr != nil {
		errs = append(errs, wanErr.Error())
		e.setActiveWANInterface(defaultUpstream)
	} else {
		status.WANApplied = wanApplied
		status.WANInterface = wanIface
		if wanApplied && wanIface != "" {
			e.setActiveWANInterface(wanIface)
		} else {
			e.setActiveWANInterface(defaultUpstream)
		}
	}

	// 8) Port forwarding (PR_PF_DNAT, PR_PF_FWD) and static routes (table 192, pref 20400)
	var v6Neighbors map[string][]string
	for _, pf := range cfg.PortForwards {
		if pf.Enabled && pf.TargetMAC != "" {
			v6Neighbors = e.discoverClientIPv6s(ctx, hotspotInterface)
			break
		}
	}
	pfApplied, pfErr := e.syncPortForwards(ctx, hotspotInterface, cfg.PortForwards, macToIP, v6Neighbors)
	if pfErr != nil {
		errs = append(errs, pfErr.Error())
	} else {
		status.PortForwardsApplied = pfApplied
	}

	srApplied, srErr := e.syncStaticRoutes(ctx, hotspotInterface, allSubnets, cfg.StaticRoutes)
	if srErr != nil {
		errs = append(errs, srErr.Error())
	} else {
		status.StaticRoutesApplied = srApplied
	}

	if len(errs) > 0 {
		status.LastError = strings.Join(errs, "; ")
		e.networkHash = ""
	} else {
		e.networkHash = desiredHash
	}
	writeNetworkStatus(e.base, status)
}
