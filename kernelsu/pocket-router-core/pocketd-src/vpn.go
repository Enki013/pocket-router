package main

import (
	"context"
	"fmt"
	"net"
	"sort"
	"strconv"
	"strings"
)

const (
	vpnForwardChain   = "PR_VPN_FWD"
	vpnNATChain       = "PR_VPN_NAT"
	vpnRouteTable     = "190"
	vpnBypassRulePref = "20490"
	vpnMainRulePref   = "20500"
)

// VPNClientRule, bir istemci MAC adresi için VPN yönlendirme kuralıdır.
type VPNClientRule struct {
	MAC    string `json:"mac"`
	Action string `json:"action"` // "inherit" | "vpn" | "bypass"
}

// VPNConfig, hotspot trafiğini aktif bir VPN tünelinden geçirme ayarlarıdır.
type VPNConfig struct {
	Enabled    bool            `json:"enabled"`
	Interface  string          `json:"interface,omitempty"` // boş = otomatik tespit
	Mode       string          `json:"mode,omitempty"`      // "all" | "selected"
	KillSwitch bool            `json:"killSwitch"`
	Clients    []VPNClientRule `json:"clients,omitempty"`
}

func defaultVPNConfig() VPNConfig {
	return VPNConfig{
		Mode: "all",
	}
}

func isVPNInterfaceName(name string) bool {
	if name == "" || name == "tunl0" || !ifacePattern.MatchString(name) {
		return false
	}
	for _, prefix := range []string{"tun", "wg", "tailscale", "ppp", "xfrm", "utun", "vpn"} {
		if strings.HasPrefix(name, prefix) {
			return true
		}
	}
	return false
}

func normalizeVPNConfig(cfg VPNConfig) (VPNConfig, error) {
	mode := strings.ToLower(strings.TrimSpace(cfg.Mode))
	if mode == "" {
		mode = "all"
	}
	if mode != "all" && mode != "selected" {
		return VPNConfig{}, fmt.Errorf("invalid VPN mode %q", cfg.Mode)
	}
	iface := strings.TrimSpace(cfg.Interface)
	if iface != "" && !ifacePattern.MatchString(iface) {
		return VPNConfig{}, fmt.Errorf("invalid VPN interface %q", cfg.Interface)
	}

	out := VPNConfig{
		Enabled:    cfg.Enabled,
		Interface:  iface,
		Mode:       mode,
		KillSwitch: cfg.KillSwitch,
	}
	seenMAC := map[string]struct{}{}
	for _, entry := range cfg.Clients {
		mac := strings.ToLower(strings.TrimSpace(entry.MAC))
		if !macPattern.MatchString(mac) {
			return VPNConfig{}, fmt.Errorf("invalid VPN client MAC %q", entry.MAC)
		}
		if _, dup := seenMAC[mac]; dup {
			continue
		}
		seenMAC[mac] = struct{}{}
		action := strings.ToLower(strings.TrimSpace(entry.Action))
		switch action {
		case "inherit", "":
			continue
		case "vpn", "bypass":
			out.Clients = append(out.Clients, VPNClientRule{MAC: mac, Action: action})
		default:
			return VPNConfig{}, fmt.Errorf("invalid VPN client action %q", entry.Action)
		}
	}
	sort.Slice(out.Clients, func(i, j int) bool { return out.Clients[i].MAC < out.Clients[j].MAC })
	return out, nil
}

func (e *Engine) discoverVPNInterfaces(ctx context.Context) []string {
	output, err := e.run(ctx, "ip", "-o", "link", "show", "up")
	if err != nil {
		return nil
	}
	seen := map[string]struct{}{}
	var out []string
	for _, line := range strings.Split(output, "\n") {
		fields := strings.Fields(line)
		if len(fields) < 2 {
			continue
		}
		name := strings.TrimSuffix(fields[1], ":")
		name = strings.SplitN(name, "@", 2)[0]
		if !isVPNInterfaceName(name) {
			continue
		}
		if _, dup := seen[name]; dup {
			continue
		}
		seen[name] = struct{}{}
		out = append(out, name)
	}
	sort.Strings(out)
	return out
}

func (e *Engine) interfaceHasGlobalIPv6(ctx context.Context, iface string) bool {
	output, err := e.run(ctx, "ip", "-o", "-6", "addr", "show", "dev", iface, "scope", "global")
	if err != nil {
		return false
	}
	return strings.Contains(output, "inet6 ")
}

func (e *Engine) discoverHotspotUpstreamTable(ctx context.Context, hotspotIface string) string {
	output, err := e.run(ctx, "ip", "-4", "rule", "show")
	if err != nil {
		return ""
	}
	for _, line := range strings.Split(output, "\n") {
		trimmed := strings.TrimSpace(line)
		if !strings.Contains(trimmed, "iif "+hotspotIface+" ") || !strings.Contains(trimmed, " lookup ") {
			continue
		}
		prefStr := strings.SplitN(trimmed, ":", 2)[0]
		pref, convErr := strconv.Atoi(strings.TrimSpace(prefStr))
		if convErr != nil || pref < 20900 {
			continue
		}
		fields := strings.Fields(trimmed)
		for i := 0; i < len(fields)-1; i++ {
			if fields[i] == "lookup" {
				table := fields[i+1]
				if table != "" && table != vpnRouteTable && table != "local_network" && table != hotspotIface {
					return table
				}
			}
		}
	}
	return ""
}

func (e *Engine) deleteVPNIPRules(ctx context.Context) {
	for _, pref := range []string{vpnBypassRulePref, vpnMainRulePref} {
		for attempt := 0; attempt < 32; attempt++ {
			output, err := e.run(ctx, "ip", "-4", "rule", "show")
			if err != nil {
				break
			}
			found := false
			for _, line := range strings.Split(output, "\n") {
				trimmed := strings.TrimSpace(line)
				if strings.HasPrefix(trimmed, pref+":") {
					found = true
					break
				}
			}
			if !found {
				break
			}
			if _, delErr := e.run(ctx, "ip", "-4", "rule", "del", "pref", pref); delErr != nil {
				break
			}
		}
	}
}

func (e *Engine) clearVPNRouting(ctx context.Context) {
	e.deleteVPNIPRules(ctx)
	_, _ = e.run(ctx, "ip", "-4", "route", "flush", "table", vpnRouteTable)
	e.removeChain(ctx, "iptables", "nat", vpnNATChain, "POSTROUTING")
	e.removeChain(ctx, "iptables", "filter", vpnForwardChain, "FORWARD")
	e.removeChain(ctx, "ip6tables", "filter", vpnForwardChain, "FORWARD")
}

func (e *Engine) ensurePostroutingChain(ctx context.Context, tool, table, chain string, rules [][]string) error {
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
	wantJump := "-A POSTROUTING -j " + chain
	output, _ := e.run(ctx, tool, "-t", table, "-S", "POSTROUTING")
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
		delRule := strings.TrimSpace(strings.Replace(trimmed, "-A POSTROUTING", "-D POSTROUTING", 1))
		fields := strings.Fields(delRule)
		if len(fields) >= 3 {
			_, _ = e.run(ctx, tool, append([]string{"-t", table}, fields...)...)
		}
	}
	if !hasJump {
		if _, err := e.run(ctx, tool, "-t", table, "-I", "POSTROUTING", "-j", chain); err != nil {
			return err
		}
	}
	return nil
}

// ensureForwardChainBeforeTether, zinciri `tetherctrl_FORWARD` atlamasının hemen
// önüne yerleştirir; böylece PR_BLOCK_MAC / PR_GLOBAL_QUOTA / PR_LAN_FWD / PR_DNS_GUARD
// önce çalışır, PR_VPN_FWD ise tetherctrl_FORWARD'un son DROP kuralından önce işlenir.
func (e *Engine) ensureForwardChainBeforeTether(ctx context.Context, tool, chain string, rules [][]string) error {
	_, _ = e.run(ctx, tool, "-t", "filter", "-N", chain)
	if _, err := e.run(ctx, tool, "-t", "filter", "-F", chain); err != nil {
		return err
	}
	for _, rule := range rules {
		args := append([]string{"-t", "filter", "-A", chain}, rule...)
		if _, err := e.run(ctx, tool, args...); err != nil {
			return err
		}
	}
	output, _ := e.run(ctx, tool, "-t", "filter", "-S", "FORWARD")
	for _, line := range strings.Split(output, "\n") {
		trimmed := strings.TrimSpace(line)
		if strings.Contains(trimmed, "-j "+chain) {
			delRule := strings.TrimSpace(strings.Replace(trimmed, "-A FORWARD", "-D FORWARD", 1))
			fields := strings.Fields(delRule)
			if len(fields) >= 3 {
				_, _ = e.run(ctx, tool, append([]string{"-t", "filter"}, fields...)...)
			}
		}
	}

	// Temizlikten sonra tetherctrl_FORWARD'un 1 tabanlı sırasını bul.
	afterOut, _ := e.run(ctx, tool, "-t", "filter", "-S", "FORWARD")
	ruleIdx := 0
	insertPos := 0
	for _, line := range strings.Split(afterOut, "\n") {
		trimmed := strings.TrimSpace(line)
		if !strings.HasPrefix(trimmed, "-A FORWARD ") {
			continue
		}
		ruleIdx++
		if strings.Contains(trimmed, "-j tetherctrl_FORWARD") {
			insertPos = ruleIdx
			break
		}
	}
	if insertPos > 0 {
		_, err := e.run(ctx, tool, "-t", "filter", "-I", "FORWARD", strconv.Itoa(insertPos), "-j", chain)
		return err
	}
	_, err := e.run(ctx, tool, "-t", "filter", "-A", "FORWARD", "-j", chain)
	return err
}

func (e *Engine) syncVPNPolicy(
	ctx context.Context,
	hotspotIface string,
	cfg VPNConfig,
	macToIP map[string]string,
	availableVPNs []string,
) (applied bool, activeIface string, killSwitchActive bool, err error) {
	if !cfg.Enabled {
		e.clearVPNRouting(ctx)
		return false, "", false, nil
	}

	// Etkin VPN arayüzünü seç.
	if cfg.Interface != "" {
		for _, cand := range availableVPNs {
			if cand == cfg.Interface {
				activeIface = cand
				break
			}
		}
		if activeIface == "" {
			if _, linkErr := e.run(ctx, "ip", "link", "show", "dev", cfg.Interface); linkErr == nil {
				activeIface = cfg.Interface
			}
		}
	} else if len(availableVPNs) > 0 {
		activeIface = availableVPNs[0]
	}

	var bypassMACs, selectedMACs []string
	for _, client := range cfg.Clients {
		if cfg.Mode == "all" && client.Action == "bypass" {
			bypassMACs = append(bypassMACs, client.MAC)
		} else if cfg.Mode == "selected" && client.Action == "vpn" {
			selectedMACs = append(selectedMACs, client.MAC)
		}
	}

	// Durum A: Etkin VPN arayüzü yok.
	if activeIface == "" {
		e.deleteVPNIPRules(ctx)
		_, _ = e.run(ctx, "ip", "-4", "route", "flush", "table", vpnRouteTable)
		e.removeChain(ctx, "iptables", "nat", vpnNATChain, "POSTROUTING")

		if cfg.KillSwitch {
			var dropRules [][]string
			if cfg.Mode == "all" {
				for _, mac := range bypassMACs {
					dropRules = append(dropRules, []string{"-i", hotspotIface, "-m", "mac", "--mac-source", mac, "-j", "RETURN"})
				}
				dropRules = append(dropRules, []string{"-i", hotspotIface, "-j", "DROP"})
			} else {
				for _, mac := range selectedMACs {
					dropRules = append(dropRules, []string{"-i", hotspotIface, "-m", "mac", "--mac-source", mac, "-j", "DROP"})
				}
			}
			if len(dropRules) > 0 {
				if fwErr := e.ensureForwardChainBeforeTether(ctx, "iptables", vpnForwardChain, dropRules); fwErr != nil {
					return false, "", false, fmt.Errorf("PR_VPN_FWD kill-switch v4: %w", fwErr)
				}
				if fw6Err := e.ensureForwardChainBeforeTether(ctx, "ip6tables", vpnForwardChain, dropRules); fw6Err != nil {
					logf("PR_VPN_FWD kill-switch v6: %v", fw6Err)
				}
			} else {
				e.removeChain(ctx, "iptables", "filter", vpnForwardChain, "FORWARD")
				e.removeChain(ctx, "ip6tables", "filter", vpnForwardChain, "FORWARD")
			}
			return false, "", true, nil
		}

		e.removeChain(ctx, "iptables", "filter", vpnForwardChain, "FORWARD")
		e.removeChain(ctx, "ip6tables", "filter", vpnForwardChain, "FORWARD")
		return false, "", false, nil
	}

	// Durum B: Etkin VPN tüneli bulundu.
	if _, routeErr := e.run(ctx, "ip", "-4", "route", "replace", "default", "dev", activeIface, "table", vpnRouteTable); routeErr != nil {
		return false, "", false, fmt.Errorf("vpn route table %s: %w", vpnRouteTable, routeErr)
	}
	e.deleteVPNIPRules(ctx)

	if cfg.Mode == "all" {
		if len(bypassMACs) > 0 {
			upstreamTable := e.discoverHotspotUpstreamTable(ctx, hotspotIface)
			if upstreamTable != "" {
				for _, mac := range bypassMACs {
					ipStr := macToIP[mac]
					if ip := net.ParseIP(ipStr); ip != nil && ip.To4() != nil {
						if _, ruleErr := e.run(ctx, "ip", "-4", "rule", "add", "pref", vpnBypassRulePref, "iif", hotspotIface, "from", ip.To4().String()+"/32", "lookup", upstreamTable); ruleErr != nil {
							logf("vpn bypass rule %s: %v", mac, ruleErr)
						}
					}
				}
			}
		}
		if _, ruleErr := e.run(ctx, "ip", "-4", "rule", "add", "pref", vpnMainRulePref, "iif", hotspotIface, "lookup", vpnRouteTable); ruleErr != nil {
			return false, "", false, fmt.Errorf("vpn ip rule: %w", ruleErr)
		}
	} else {
		for _, mac := range selectedMACs {
			ipStr := macToIP[mac]
			if ip := net.ParseIP(ipStr); ip != nil && ip.To4() != nil {
				if _, ruleErr := e.run(ctx, "ip", "-4", "rule", "add", "pref", vpnMainRulePref, "iif", hotspotIface, "from", ip.To4().String()+"/32", "lookup", vpnRouteTable); ruleErr != nil {
					return false, "", false, fmt.Errorf("vpn client ip rule %s: %w", mac, ruleErr)
				}
			}
		}
	}

	natRules := [][]string{
		{"-o", activeIface, "-j", "MASQUERADE"},
	}
	if natErr := e.ensurePostroutingChain(ctx, "iptables", "nat", vpnNATChain, natRules); natErr != nil {
		return false, "", false, fmt.Errorf("PR_VPN_NAT: %w", natErr)
	}

	v4Fwd := [][]string{
		{"-i", activeIface, "-o", hotspotIface, "-m", "state", "--state", "RELATED,ESTABLISHED", "-j", "ACCEPT"},
		{"-i", hotspotIface, "-o", activeIface, "-m", "state", "--state", "INVALID", "-j", "DROP"},
	}
	if cfg.Mode == "all" {
		for _, mac := range bypassMACs {
			v4Fwd = append(v4Fwd, []string{"-i", hotspotIface, "-o", activeIface, "-m", "mac", "--mac-source", mac, "-j", "DROP"})
		}
		v4Fwd = append(v4Fwd, []string{"-i", hotspotIface, "-o", activeIface, "-j", "ACCEPT"})
	} else {
		for _, mac := range selectedMACs {
			v4Fwd = append(v4Fwd, []string{"-i", hotspotIface, "-o", activeIface, "-m", "mac", "--mac-source", mac, "-j", "ACCEPT"})
		}
	}
	if fwErr := e.ensureForwardChainBeforeTether(ctx, "iptables", vpnForwardChain, v4Fwd); fwErr != nil {
		return false, "", false, fmt.Errorf("PR_VPN_FWD v4: %w", fwErr)
	}

	// IPv6 sızıntı koruması.
	var v6Fwd [][]string
	if e.interfaceHasGlobalIPv6(ctx, activeIface) {
		v6Fwd = [][]string{
			{"-i", activeIface, "-o", hotspotIface, "-m", "state", "--state", "RELATED,ESTABLISHED", "-j", "ACCEPT"},
			{"-i", hotspotIface, "-o", activeIface, "-j", "ACCEPT"},
		}
	} else if cfg.Mode == "all" {
		for _, mac := range bypassMACs {
			v6Fwd = append(v6Fwd, []string{"-i", hotspotIface, "-m", "mac", "--mac-source", mac, "-j", "RETURN"})
		}
		v6Fwd = append(v6Fwd, []string{"-i", hotspotIface, "-j", "DROP"})
	} else {
		for _, mac := range selectedMACs {
			v6Fwd = append(v6Fwd, []string{"-i", hotspotIface, "-m", "mac", "--mac-source", mac, "-j", "DROP"})
		}
	}
	if len(v6Fwd) > 0 {
		if fw6Err := e.ensureForwardChainBeforeTether(ctx, "ip6tables", vpnForwardChain, v6Fwd); fw6Err != nil {
			logf("PR_VPN_FWD v6: %v", fw6Err)
		}
	} else {
		e.removeChain(ctx, "ip6tables", "filter", vpnForwardChain, "FORWARD")
	}

	return true, activeIface, false, nil
}
