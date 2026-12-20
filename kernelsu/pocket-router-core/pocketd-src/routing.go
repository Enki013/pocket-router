package main

import (
	"context"
	"fmt"
	"net"
	"regexp"
	"sort"
	"strconv"
	"strings"
)

const (
	portFwdNATChain     = "PR_PF_DNAT"
	portFwdFilterChain  = "PR_PF_FWD"
	staticRouteTable    = "192"
	staticRouteRulePref = "20400"
	maxPortForwards     = 32
	maxStaticRoutes     = 32
)

var (
	dhcpLeaseMACPattern  = regexp.MustCompile(`hwAddr:\s*([0-9a-fA-F:]{17})`)
	dhcpLeaseIPPattern   = regexp.MustCompile(`netAddr:\s*([0-9.]+)/`)
	dhcpLeaseHostPattern = regexp.MustCompile(`hostname:\s*([^,\s]+)`)
)

// PortForwardRule, dış arayüzden gelen trafiği bir LAN cihazına (IP veya MAC) yönlendirir.
type PortForwardRule struct {
	Enabled         bool   `json:"enabled"`
	Name            string `json:"name,omitempty"`
	Protocol        string `json:"protocol"` // "tcp" | "udp" | "both"
	ExternalPort    int    `json:"externalPort"`
	TargetIP        string `json:"targetIp,omitempty"`
	TargetMAC       string `json:"targetMac,omitempty"`
	TargetPort      int    `json:"targetPort"`
	SourceInterface string `json:"sourceInterface,omitempty"`
}

// StaticRouteRule, hotspot alt ağından çıkan trafik için özel yönlendirme tablosu (192) kuralıdır.
type StaticRouteRule struct {
	Enabled     bool   `json:"enabled"`
	Name        string `json:"name,omitempty"`
	Destination string `json:"destination"` // IPv4 CIDR (ör. 192.168.10.0/24)
	Gateway     string `json:"gateway,omitempty"`
	Interface   string `json:"interface,omitempty"`
}

// DHCPLeaseInfo, Android network_stack DHCP sunucusunun verdiği aktif kira kaydıdır.
type DHCPLeaseInfo struct {
	MAC      string `json:"mac"`
	IPv4     string `json:"ipv4"`
	Hostname string `json:"hostname,omitempty"`
}

func trimRuleName(raw string) string {
	s := strings.TrimSpace(raw)
	if len(s) > 40 {
		s = s[:40]
	}
	return s
}

func normalizePortForwards(rules []PortForwardRule) ([]PortForwardRule, error) {
	if len(rules) > maxPortForwards {
		return nil, fmt.Errorf("too many port forward rules (max %d)", maxPortForwards)
	}
	var out []PortForwardRule
	for _, r := range rules {
		proto := strings.ToLower(strings.TrimSpace(r.Protocol))
		if proto == "" {
			proto = "tcp"
		}
		if proto != "tcp" && proto != "udp" && proto != "both" {
			return nil, fmt.Errorf("invalid port forward protocol %q", r.Protocol)
		}
		if r.ExternalPort < 1 || r.ExternalPort > 65535 {
			return nil, fmt.Errorf("invalid external port %d", r.ExternalPort)
		}
		targetPort := r.TargetPort
		if targetPort == 0 {
			targetPort = r.ExternalPort
		}
		if targetPort < 1 || targetPort > 65535 {
			return nil, fmt.Errorf("invalid target port %d", r.TargetPort)
		}
		targetIP := strings.TrimSpace(r.TargetIP)
		if targetIP != "" {
			ip := net.ParseIP(targetIP)
			if ip == nil || ip.To4() == nil || ip.IsUnspecified() || ip.IsLoopback() || ip.IsMulticast() {
				return nil, fmt.Errorf("invalid target IPv4 %q", r.TargetIP)
			}
			targetIP = ip.To4().String()
		}
		targetMAC := strings.ToLower(strings.TrimSpace(r.TargetMAC))
		if targetMAC != "" && !macPattern.MatchString(targetMAC) {
			return nil, fmt.Errorf("invalid target MAC %q", r.TargetMAC)
		}
		if targetIP == "" && targetMAC == "" {
			return nil, fmt.Errorf("port forward rule requires targetIp or targetMac")
		}
		srcIface := strings.TrimSpace(r.SourceInterface)
		if srcIface != "" && !ifacePattern.MatchString(srcIface) {
			return nil, fmt.Errorf("invalid source interface %q", r.SourceInterface)
		}
		out = append(out, PortForwardRule{
			Enabled:         r.Enabled,
			Name:            trimRuleName(r.Name),
			Protocol:        proto,
			ExternalPort:    r.ExternalPort,
			TargetIP:        targetIP,
			TargetMAC:       targetMAC,
			TargetPort:      targetPort,
			SourceInterface: srcIface,
		})
	}
	return out, nil
}

func normalizeStaticRoutes(rules []StaticRouteRule) ([]StaticRouteRule, error) {
	if len(rules) > maxStaticRoutes {
		return nil, fmt.Errorf("too many static route rules (max %d)", maxStaticRoutes)
	}
	var out []StaticRouteRule
	for _, r := range rules {
		dest := strings.TrimSpace(r.Destination)
		_, ipNet, err := net.ParseCIDR(dest)
		if err != nil || ipNet == nil || ipNet.IP.To4() == nil {
			return nil, fmt.Errorf("invalid static route CIDR %q", r.Destination)
		}
		ones, _ := ipNet.Mask.Size()
		if ones == 0 {
			return nil, fmt.Errorf("default route 0.0.0.0/0 is not allowed in static routes")
		}
		gw := strings.TrimSpace(r.Gateway)
		if gw != "" {
			ip := net.ParseIP(gw)
			if ip == nil || ip.To4() == nil || ip.IsUnspecified() || ip.IsMulticast() {
				return nil, fmt.Errorf("invalid static route gateway %q", r.Gateway)
			}
			gw = ip.To4().String()
		}
		iface := strings.TrimSpace(r.Interface)
		if iface != "" && !ifacePattern.MatchString(iface) {
			return nil, fmt.Errorf("invalid static route interface %q", r.Interface)
		}
		if gw == "" && iface == "" {
			return nil, fmt.Errorf("static route %s requires gateway or interface", ipNet.String())
		}
		out = append(out, StaticRouteRule{
			Enabled:     r.Enabled,
			Name:        trimRuleName(r.Name),
			Destination: ipNet.String(),
			Gateway:     gw,
			Interface:   iface,
		})
	}
	return out, nil
}

func parseDHCPLeases(output string) []DHCPLeaseInfo {
	byMAC := map[string]DHCPLeaseInfo{}
	for _, line := range strings.Split(output, "\n") {
		if !strings.Contains(line, ".DHCP.Repository") || !strings.Contains(line, "hwAddr:") || !strings.Contains(line, "netAddr:") {
			continue
		}
		mMatch := dhcpLeaseMACPattern.FindStringSubmatch(line)
		iMatch := dhcpLeaseIPPattern.FindStringSubmatch(line)
		if len(mMatch) != 2 || len(iMatch) != 2 {
			continue
		}
		mac := strings.ToLower(mMatch[1])
		ip := net.ParseIP(iMatch[1])
		if !macPattern.MatchString(mac) || ip == nil || ip.To4() == nil {
			continue
		}
		host := ""
		if hMatch := dhcpLeaseHostPattern.FindStringSubmatch(line); len(hMatch) == 2 {
			cand := strings.TrimSpace(hMatch[1])
			if cand != "" && !strings.EqualFold(cand, "null") {
				host = cand
			}
		}
		byMAC[mac] = DHCPLeaseInfo{
			MAC:      mac,
			IPv4:     ip.To4().String(),
			Hostname: host,
		}
	}
	if len(byMAC) == 0 {
		return nil
	}
	macs := make([]string, 0, len(byMAC))
	for mac := range byMAC {
		macs = append(macs, mac)
	}
	sort.Strings(macs)
	out := make([]DHCPLeaseInfo, 0, len(macs))
	for _, mac := range macs {
		out = append(out, byMAC[mac])
	}
	return out
}

func (e *Engine) discoverDHCPLeases(ctx context.Context) []DHCPLeaseInfo {
	out, err := e.run(ctx, "dumpsys", "network_stack")
	if err != nil {
		return nil
	}
	return parseDHCPLeases(out)
}

func (e *Engine) ensurePreroutingChain(ctx context.Context, tool, table, chain string, rules [][]string) error {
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
	wantJump := "-A PREROUTING -j " + chain
	output, _ := e.run(ctx, tool, "-t", table, "-S", "PREROUTING")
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
		delRule := strings.TrimSpace(strings.Replace(trimmed, "-A PREROUTING", "-D PREROUTING", 1))
		fields := strings.Fields(delRule)
		if len(fields) >= 3 {
			_, _ = e.run(ctx, tool, append([]string{"-t", table}, fields...)...)
		}
	}
	if !hasJump {
		if _, err := e.run(ctx, tool, "-t", table, "-I", "PREROUTING", "-j", chain); err != nil {
			return err
		}
	}
	return nil
}

func (e *Engine) clearPortForwards(ctx context.Context) {
	e.removeChain(ctx, "iptables", "nat", portFwdNATChain, "PREROUTING")
	e.removeChain(ctx, "iptables", "filter", portFwdFilterChain, "FORWARD")
}

func (e *Engine) syncPortForwards(ctx context.Context, hotspotIface string, rules []PortForwardRule, macToIP map[string]string) (int, error) {
	var natRules, fwdRules [][]string
	seenReturnIP := map[string]bool{}
	applied := 0

	for _, r := range rules {
		if !r.Enabled {
			continue
		}
		targetIP := ""
		if r.TargetMAC != "" {
			targetIP = macToIP[r.TargetMAC]
		}
		if targetIP == "" {
			targetIP = r.TargetIP
		}
		if targetIP == "" {
			continue
		}
		var srcMatch []string
		if r.SourceInterface != "" {
			srcMatch = []string{"-i", r.SourceInterface}
		} else {
			srcMatch = []string{"!", "-i", hotspotIface}
		}
		extPort := strconv.Itoa(r.ExternalPort)
		intPort := strconv.Itoa(r.TargetPort)
		protos := []string{r.Protocol}
		if r.Protocol == "both" {
			protos = []string{"tcp", "udp"}
		}
		for _, proto := range protos {
			nat := append([]string{}, srcMatch...)
			nat = append(nat, "-p", proto, "--dport", extPort, "-j", "DNAT", "--to-destination", targetIP+":"+intPort)
			natRules = append(natRules, nat)

			fwd := append([]string{}, srcMatch...)
			fwd = append(fwd, "-o", hotspotIface, "-d", targetIP, "-p", proto, "--dport", intPort, "-j", "ACCEPT")
			fwdRules = append(fwdRules, fwd)
		}
		if !seenReturnIP[targetIP] {
			seenReturnIP[targetIP] = true
			fwdRules = append(fwdRules, []string{"-i", hotspotIface, "-s", targetIP, "-m", "state", "--state", "RELATED,ESTABLISHED", "-j", "ACCEPT"})
		}
		applied++
	}

	if applied == 0 {
		e.clearPortForwards(ctx)
		return 0, nil
	}
	if err := e.ensurePreroutingChain(ctx, "iptables", "nat", portFwdNATChain, natRules); err != nil {
		return 0, fmt.Errorf("PR_PF_DNAT: %w", err)
	}
	if err := e.ensureForwardChainBeforeTether(ctx, "iptables", portFwdFilterChain, fwdRules); err != nil {
		return 0, fmt.Errorf("PR_PF_FWD: %w", err)
	}
	return applied, nil
}

func (e *Engine) deleteStaticRouteIPRules(ctx context.Context) {
	for attempt := 0; attempt < 16; attempt++ {
		out, err := e.run(ctx, "ip", "-4", "rule", "show")
		if err != nil {
			break
		}
		found := false
		for _, line := range strings.Split(out, "\n") {
			if strings.HasPrefix(strings.TrimSpace(line), staticRouteRulePref+":") {
				found = true
				break
			}
		}
		if !found {
			break
		}
		if _, delErr := e.run(ctx, "ip", "-4", "rule", "del", "pref", staticRouteRulePref); delErr != nil {
			break
		}
	}
}

func (e *Engine) clearStaticRoutes(ctx context.Context) {
	e.deleteStaticRouteIPRules(ctx)
	_, _ = e.run(ctx, "ip", "-4", "route", "flush", "table", staticRouteTable)
}

func (e *Engine) syncStaticRoutes(ctx context.Context, hotspotIface string, rules []StaticRouteRule) (int, error) {
	e.clearStaticRoutes(ctx)
	applied := 0
	for _, r := range rules {
		if !r.Enabled {
			continue
		}
		args := []string{"-4", "route", "replace", r.Destination}
		if r.Gateway != "" {
			args = append(args, "via", r.Gateway)
		}
		if r.Interface != "" {
			args = append(args, "dev", r.Interface)
		}
		args = append(args, "table", staticRouteTable)
		if _, err := e.run(ctx, "ip", args...); err != nil {
			return applied, fmt.Errorf("static route %s: %w", r.Destination, err)
		}
		applied++
	}
	if applied > 0 {
		if _, err := e.run(ctx, "ip", "-4", "rule", "add", "pref", staticRouteRulePref, "iif", hotspotIface, "lookup", staticRouteTable); err != nil {
			return applied, fmt.Errorf("static route rule: %w", err)
		}
	}
	return applied, nil
}
