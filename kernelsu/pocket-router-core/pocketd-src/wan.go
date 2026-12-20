package main

import (
	"context"
	"fmt"
	"net"
	"sort"
	"strings"
)

const (
	wanForwardChain = "PR_WAN_FWD"
	wanNATChain     = "PR_WAN_NAT"
	wanRouteTable   = "191"
	wanRulePref     = "20700"
)

// WANConfig, hotspot trafiğinin çıkacağı internet kaynağı (upstream) seçimidir.
type WANConfig struct {
	Mode           string `json:"mode,omitempty"`      // "auto" | "cellular" | "wifi" | "usb" | "custom"
	Interface      string `json:"interface,omitempty"` // opsiyonel; mode == "custom" iken zorunlu
	FallbackToAuto bool   `json:"fallbackToAuto"`
}

// WANInterfaceInfo, sistemde tespit edilen aday WAN arayüzü özetidir.
type WANInterfaceInfo struct {
	Name            string `json:"name"`
	Kind            string `json:"kind"` // "cellular" | "wifi" | "usb" | "other"
	IPv4            string `json:"ipv4,omitempty"`
	HasDefaultRoute bool   `json:"hasDefaultRoute"`
}

func defaultWANConfig() WANConfig {
	return WANConfig{
		Mode:           "auto",
		FallbackToAuto: true,
	}
}

func classifyWANInterface(name string) string {
	switch {
	case strings.HasPrefix(name, "wlan") || strings.HasPrefix(name, "swlan"):
		return "wifi"
	case strings.HasPrefix(name, "rndis") || strings.HasPrefix(name, "ncm") ||
		strings.HasPrefix(name, "usb") || strings.HasPrefix(name, "eth") || strings.HasPrefix(name, "enx"):
		return "usb"
	case strings.HasPrefix(name, "ccmni") || strings.HasPrefix(name, "rmnet") ||
		strings.HasPrefix(name, "wwan") || strings.HasPrefix(name, "pdp") || strings.HasPrefix(name, "seth_lte"):
		return "cellular"
	default:
		return "other"
	}
}

func normalizeWANConfig(cfg WANConfig) (WANConfig, error) {
	mode := strings.ToLower(strings.TrimSpace(cfg.Mode))
	if mode == "" {
		mode = "auto"
	}
	switch mode {
	case "auto", "cellular", "wifi", "usb", "custom":
	default:
		return WANConfig{}, fmt.Errorf("invalid WAN mode %q", cfg.Mode)
	}
	iface := strings.TrimSpace(cfg.Interface)
	if iface != "" && !ifacePattern.MatchString(iface) {
		return WANConfig{}, fmt.Errorf("invalid WAN interface %q", cfg.Interface)
	}
	if mode == "custom" && iface == "" {
		return WANConfig{}, fmt.Errorf("custom WAN mode requires an interface name")
	}
	return WANConfig{
		Mode:           mode,
		Interface:      iface,
		FallbackToAuto: cfg.FallbackToAuto,
	}, nil
}

func (e *Engine) tableHasDefaultRoute(ctx context.Context, table string) bool {
	out, err := e.run(ctx, "ip", "-4", "route", "show", "table", table)
	if err != nil {
		return false
	}
	return strings.Contains(out, "default ")
}

func (e *Engine) devDefaultRouteArgs(ctx context.Context, dev string) []string {
	out, err := e.run(ctx, "ip", "-4", "route", "show", "dev", dev)
	if err != nil {
		return nil
	}
	for _, line := range strings.Split(out, "\n") {
		trimmed := strings.TrimSpace(line)
		if !strings.HasPrefix(trimmed, "default ") {
			continue
		}
		fields := strings.Fields(trimmed)
		for i := 0; i < len(fields)-1; i++ {
			if fields[i] == "via" {
				if gw := net.ParseIP(fields[i+1]); gw != nil && gw.To4() != nil {
					return []string{"via", gw.To4().String(), "dev", dev}
				}
			}
		}
		return []string{"dev", dev}
	}
	return nil
}

func (e *Engine) discoverWANInterfaces(ctx context.Context, hotspotIface string) []WANInterfaceInfo {
	out, err := e.run(ctx, "ip", "-o", "-4", "addr", "show", "scope", "global")
	if err != nil {
		return nil
	}
	seen := map[string]struct{}{}
	var list []WANInterfaceInfo
	for _, line := range strings.Split(out, "\n") {
		fields := strings.Fields(line)
		if len(fields) < 4 {
			continue
		}
		name := strings.SplitN(fields[1], "@", 2)[0]
		if name == "" || name == "lo" || name == hotspotIface || strings.HasPrefix(name, "dummy") || isVPNInterfaceName(name) {
			continue
		}
		if !ifacePattern.MatchString(name) {
			continue
		}
		if _, dup := seen[name]; dup {
			continue
		}
		seen[name] = struct{}{}
		ipv4 := ""
		for i := 0; i < len(fields)-1; i++ {
			if fields[i] == "inet" {
				ipv4 = strings.SplitN(fields[i+1], "/", 2)[0]
				break
			}
		}
		hasDefault := e.tableHasDefaultRoute(ctx, name) || len(e.devDefaultRouteArgs(ctx, name)) > 0
		list = append(list, WANInterfaceInfo{
			Name:            name,
			Kind:            classifyWANInterface(name),
			IPv4:            ipv4,
			HasDefaultRoute: hasDefault,
		})
	}
	sort.Slice(list, func(i, j int) bool {
		if list[i].HasDefaultRoute != list[j].HasDefaultRoute {
			return list[i].HasDefaultRoute
		}
		return list[i].Name < list[j].Name
	})
	return list
}

func (e *Engine) deleteWANIPRules(ctx context.Context) {
	for attempt := 0; attempt < 16; attempt++ {
		out, err := e.run(ctx, "ip", "-4", "rule", "show")
		if err != nil {
			break
		}
		found := false
		for _, line := range strings.Split(out, "\n") {
			if strings.HasPrefix(strings.TrimSpace(line), wanRulePref+":") {
				found = true
				break
			}
		}
		if !found {
			break
		}
		if _, delErr := e.run(ctx, "ip", "-4", "rule", "del", "pref", wanRulePref); delErr != nil {
			break
		}
	}
}

func (e *Engine) clearWANRouting(ctx context.Context) {
	e.deleteWANIPRules(ctx)
	_, _ = e.run(ctx, "ip", "-4", "route", "flush", "table", wanRouteTable)
	e.removeChain(ctx, "iptables", "nat", wanNATChain, "POSTROUTING")
	e.removeChain(ctx, "iptables", "filter", wanForwardChain, "FORWARD")
	e.removeChain(ctx, "ip6tables", "filter", wanForwardChain, "FORWARD")
}

func selectWANTarget(cfg WANConfig, available []WANInterfaceInfo, defaultUpstream string) string {
	findByName := func(name string) bool {
		for _, item := range available {
			if item.Name == name {
				return true
			}
		}
		return false
	}
	if cfg.Mode == "custom" {
		if cfg.Interface != "" && findByName(cfg.Interface) {
			return cfg.Interface
		}
		return ""
	}
	if cfg.Interface != "" && findByName(cfg.Interface) {
		return cfg.Interface
	}
	if defaultUpstream != "" && classifyWANInterface(defaultUpstream) == cfg.Mode {
		for _, item := range available {
			if item.Name == defaultUpstream && item.HasDefaultRoute {
				return item.Name
			}
		}
	}
	for _, item := range available {
		if item.Kind == cfg.Mode && item.HasDefaultRoute {
			return item.Name
		}
	}
	for _, item := range available {
		if item.Kind == cfg.Mode {
			return item.Name
		}
	}
	return ""
}

func (e *Engine) syncWANPolicy(
	ctx context.Context,
	hotspotIface string,
	cfg WANConfig,
	available []WANInterfaceInfo,
	defaultUpstream string,
) (applied bool, activeIface string, err error) {
	if cfg.Mode == "" || cfg.Mode == "auto" {
		e.clearWANRouting(ctx)
		return false, defaultUpstream, nil
	}

	target := selectWANTarget(cfg, available, defaultUpstream)
	if target == "" {
		e.deleteWANIPRules(ctx)
		_, _ = e.run(ctx, "ip", "-4", "route", "flush", "table", wanRouteTable)
		e.removeChain(ctx, "iptables", "nat", wanNATChain, "POSTROUTING")
		if cfg.FallbackToAuto {
			e.removeChain(ctx, "iptables", "filter", wanForwardChain, "FORWARD")
			e.removeChain(ctx, "ip6tables", "filter", wanForwardChain, "FORWARD")
			return false, defaultUpstream, nil
		}
		dropRules := [][]string{{"-i", hotspotIface, "-j", "DROP"}}
		if fwErr := e.ensureForwardChainBeforeTether(ctx, "iptables", wanForwardChain, dropRules); fwErr != nil {
			return false, "", fmt.Errorf("PR_WAN_FWD v4: %w", fwErr)
		}
		if fw6Err := e.ensureForwardChainBeforeTether(ctx, "ip6tables", wanForwardChain, dropRules); fw6Err != nil {
			logf("PR_WAN_FWD v6: %v", fw6Err)
		}
		return false, "", nil
	}

	lookupTable := target
	if e.tableHasDefaultRoute(ctx, target) {
		_, _ = e.run(ctx, "ip", "-4", "route", "flush", "table", wanRouteTable)
	} else {
		routeArgs := e.devDefaultRouteArgs(ctx, target)
		if len(routeArgs) == 0 {
			routeArgs = []string{"dev", target}
		}
		cmd := append([]string{"-4", "route", "replace", "default"}, routeArgs...)
		cmd = append(cmd, "table", wanRouteTable)
		if _, routeErr := e.run(ctx, "ip", cmd...); routeErr != nil {
			return false, "", fmt.Errorf("wan route table %s: %w", wanRouteTable, routeErr)
		}
		lookupTable = wanRouteTable
	}

	e.deleteWANIPRules(ctx)
	if _, ruleErr := e.run(ctx, "ip", "-4", "rule", "add", "pref", wanRulePref, "iif", hotspotIface, "lookup", lookupTable); ruleErr != nil {
		return false, "", fmt.Errorf("wan ip rule: %w", ruleErr)
	}

	natRules := [][]string{{"-o", target, "-j", "MASQUERADE"}}
	if natErr := e.ensurePostroutingChain(ctx, "iptables", "nat", wanNATChain, natRules); natErr != nil {
		return false, "", fmt.Errorf("PR_WAN_NAT: %w", natErr)
	}

	v4Fwd := [][]string{
		{"-i", target, "-o", hotspotIface, "-m", "state", "--state", "RELATED,ESTABLISHED", "-j", "ACCEPT"},
		{"-i", hotspotIface, "-o", target, "-m", "state", "--state", "INVALID", "-j", "DROP"},
		{"-i", hotspotIface, "-o", target, "-j", "ACCEPT"},
	}
	if fwErr := e.ensureForwardChainBeforeTether(ctx, "iptables", wanForwardChain, v4Fwd); fwErr != nil {
		return false, "", fmt.Errorf("PR_WAN_FWD v4: %w", fwErr)
	}

	if e.interfaceHasGlobalIPv6(ctx, target) {
		v6Fwd := [][]string{
			{"-i", target, "-o", hotspotIface, "-m", "state", "--state", "RELATED,ESTABLISHED", "-j", "ACCEPT"},
			{"-i", hotspotIface, "-o", target, "-j", "ACCEPT"},
		}
		if fw6Err := e.ensureForwardChainBeforeTether(ctx, "ip6tables", wanForwardChain, v6Fwd); fw6Err != nil {
			logf("PR_WAN_FWD v6: %v", fw6Err)
		}
	} else {
		e.removeChain(ctx, "ip6tables", "filter", wanForwardChain, "FORWARD")
	}

	return true, target, nil
}
