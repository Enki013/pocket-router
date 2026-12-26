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
	synFloodChain    = "PR_SYN_FLOOD"
	maxFirewallRules = 64
	defaultSynRate   = 25
	defaultSynBurst  = 50
)

// FirewallRule defines an advanced per-device/destination IP/CIDR/port firewall rule.
type FirewallRule struct {
	Enabled  bool   `json:"enabled"`
	Name     string `json:"name,omitempty"`
	MAC      string `json:"mac,omitempty"`
	Action   string `json:"action"`             // "drop" | "accept"
	Protocol string `json:"protocol,omitempty"` // "any" | "tcp" | "udp" | "both" | "icmp"
	Dest     string `json:"dest,omitempty"`     // IPv4 or IPv4/CIDR (1..32)
	Port     string `json:"port,omitempty"`     // "443" or "8000:8080"
}

func validFirewallDest(raw string) (string, bool) {
	s := strings.TrimSpace(raw)
	if s == "" {
		return "", false
	}
	if strings.Contains(s, "/") {
		ip, ipNet, err := net.ParseCIDR(s)
		if err != nil || ip == nil {
			return "", false
		}
		ones, bits := ipNet.Mask.Size()
		if bits == 32 && ones >= 1 && ones <= 32 {
			return ipNet.String(), true
		}
		if bits == 128 && ones >= 1 && ones <= 128 {
			return ipNet.String(), true
		}
		return "", false
	}
	ip := net.ParseIP(s)
	if ip == nil || ip.IsUnspecified() {
		return "", false
	}
	if v4 := ip.To4(); v4 != nil {
		return v4.String(), true
	}
	return ip.String(), true
}

func validFirewallPortSpec(raw string) (string, bool) {
	s := strings.TrimSpace(raw)
	if s == "" {
		return "", false
	}
	if strings.Contains(s, ":") {
		parts := strings.Split(s, ":")
		if len(parts) != 2 {
			return "", false
		}
		start, err1 := strconv.Atoi(strings.TrimSpace(parts[0]))
		end, err2 := strconv.Atoi(strings.TrimSpace(parts[1]))
		if err1 != nil || err2 != nil || start < 1 || end > 65535 || start > end {
			return "", false
		}
		if start == end {
			return strconv.Itoa(start), true
		}
		return fmt.Sprintf("%d:%d", start, end), true
	}
	p, err := strconv.Atoi(s)
	if err != nil || p < 1 || p > 65535 {
		return "", false
	}
	return strconv.Itoa(p), true
}

func normalizeFirewallConfig(fw FirewallConfig) (FirewallConfig, error) {
	out := FirewallConfig{
		ClientIsolation:    fw.ClientIsolation,
		BlockRouterAccess:  fw.BlockRouterAccess,
		BlockIPv6:          fw.BlockIPv6,
		AllowWebPanel:      fw.AllowWebPanel,
		WebPanelPort:       fw.WebPanelPort,
		AllowlistMode:      fw.AllowlistMode,
		AllowlistClients:   normalizeMACList(fw.AllowlistClients),
		SynFloodProtection: fw.SynFloodProtection,
		SynRatePerSec:      fw.SynRatePerSec,
		SynBurst:           fw.SynBurst,
	}

	if out.WebPanelPort == 0 {
		out.WebPanelPort = defaultPanelPort
	}
	if out.WebPanelPort < 1024 || out.WebPanelPort > 65535 {
		return FirewallConfig{}, fmt.Errorf("invalid web panel port %d", out.WebPanelPort)
	}

	seenPort := map[int]struct{}{}
	for _, port := range fw.BlockedPorts {
		if port < 1 || port > 65535 {
			return FirewallConfig{}, fmt.Errorf("invalid blocked port %d", port)
		}
		if _, dup := seenPort[port]; dup {
			continue
		}
		seenPort[port] = struct{}{}
		out.BlockedPorts = append(out.BlockedPorts, port)
	}
	sort.Ints(out.BlockedPorts)
	if len(out.BlockedPorts) > maxBlockedPorts {
		out.BlockedPorts = out.BlockedPorts[:maxBlockedPorts]
	}

	if out.SynRatePerSec == 0 {
		out.SynRatePerSec = defaultSynRate
	} else if out.SynRatePerSec < 5 {
		out.SynRatePerSec = 5
	} else if out.SynRatePerSec > 500 {
		out.SynRatePerSec = 500
	}

	if out.SynBurst == 0 {
		out.SynBurst = defaultSynBurst
	} else if out.SynBurst < 10 {
		out.SynBurst = 10
	} else if out.SynBurst > 1000 {
		out.SynBurst = 1000
	}

	rules := fw.Rules
	if len(rules) > maxFirewallRules {
		rules = rules[:maxFirewallRules]
	}
	for _, r := range rules {
		name := truncateRunes(strings.TrimSpace(r.Name), 40)
		mac := strings.ToLower(strings.TrimSpace(r.MAC))
		if mac != "" && !macPattern.MatchString(mac) {
			return FirewallConfig{}, fmt.Errorf("invalid firewall rule MAC %q", r.MAC)
		}
		action := strings.ToLower(strings.TrimSpace(r.Action))
		if action != "drop" && action != "accept" {
			return FirewallConfig{}, fmt.Errorf("invalid firewall rule action %q", r.Action)
		}
		proto := strings.ToLower(strings.TrimSpace(r.Protocol))
		if proto == "" {
			proto = "any"
		}
		switch proto {
		case "any", "tcp", "udp", "both", "icmp", "icmpv6":
		default:
			return FirewallConfig{}, fmt.Errorf("invalid firewall rule protocol %q", r.Protocol)
		}
		dest := ""
		if strings.TrimSpace(r.Dest) != "" {
			normDest, ok := validFirewallDest(r.Dest)
			if !ok {
				return FirewallConfig{}, fmt.Errorf("invalid firewall rule destination %q", r.Dest)
			}
			dest = normDest
		}
		portSpec := ""
		if strings.TrimSpace(r.Port) != "" {
			if proto != "tcp" && proto != "udp" && proto != "both" {
				return FirewallConfig{}, fmt.Errorf("firewall rule port requires tcp, udp, or both protocol")
			}
			normPort, ok := validFirewallPortSpec(r.Port)
			if !ok {
				return FirewallConfig{}, fmt.Errorf("invalid firewall rule port %q", r.Port)
			}
			portSpec = normPort
		}
		if mac == "" && dest == "" && portSpec == "" && proto == "any" {
			return FirewallConfig{}, fmt.Errorf("firewall rule must specify at least one selector (MAC, destination, port, or protocol)")
		}
		out.Rules = append(out.Rules, FirewallRule{
			Enabled:  r.Enabled,
			Name:     name,
			MAC:      mac,
			Action:   action,
			Protocol: proto,
			Dest:     dest,
			Port:     portSpec,
		})
	}
	return out, nil
}

func hasEnabledFirewallRules(rules []FirewallRule) bool {
	for _, r := range rules {
		if r.Enabled {
			return true
		}
	}
	return false
}

func buildFirewallRules(iface string, cidrs []string, cfg FirewallConfig) (synRules, v4Rules, v6Rules [][]string, enabledRules int) {
	if cfg.SynFloodProtection {
		rate := cfg.SynRatePerSec
		if rate < 5 || rate > 500 {
			rate = defaultSynRate
		}
		burst := cfg.SynBurst
		if burst < 10 || burst > 1000 {
			burst = defaultSynBurst
		}
		synRules = [][]string{
			{"-m", "limit", "--limit", fmt.Sprintf("%d/sec", rate), "--limit-burst", strconv.Itoa(burst), "-j", "RETURN"},
			{"-j", "DROP"},
		}
	}

	// 1) Client isolation
	if cfg.ClientIsolation {
		v4Rules = append(v4Rules, []string{"-o", iface, "-j", "DROP"})
		seenCIDR := map[string]bool{}
		for _, c := range cidrs {
			trimmed := strings.TrimSpace(c)
			if trimmed == "" || seenCIDR[trimmed] {
				continue
			}
			seenCIDR[trimmed] = true
			v4Rules = append(v4Rules, []string{"-d", trimmed, "-j", "DROP"})
		}
	}

	// 2) SYN flood protection
	if cfg.SynFloodProtection {
		v4Rules = append(v4Rules, []string{"-p", "tcp", "--syn", "-j", synFloodChain})
	}

	// 3) Custom firewall rules (ordered — IPv4)
	for _, r := range cfg.Rules {
		if !r.Enabled {
			continue
		}
		enabledRules++
		if isIPv6Dest(r.Dest) || r.Protocol == "icmpv6" {
			continue
		}
		target := "DROP"
		if r.Action == "accept" {
			target = "RETURN"
		}
		var protos []string
		switch r.Protocol {
		case "both":
			protos = []string{"tcp", "udp"}
		case "", "any":
			protos = []string{""}
		default:
			protos = []string{r.Protocol}
		}
		for _, proto := range protos {
			var rule []string
			if r.MAC != "" {
				rule = append(rule, "-m", "mac", "--mac-source", r.MAC)
			}
			if r.Dest != "" {
				rule = append(rule, "-d", r.Dest)
			}
			if proto != "" {
				rule = append(rule, "-p", proto)
			}
			if r.Port != "" {
				rule = append(rule, "--dport", r.Port)
			}
			rule = append(rule, "-j", target)
			v4Rules = append(v4Rules, rule)
		}
	}

	// 4) Genel engellenen portlar
	for _, port := range cfg.BlockedPorts {
		p := strconv.Itoa(port)
		v4Rules = append(v4Rules,
			[]string{"-p", "tcp", "--dport", p, "-j", "DROP"},
			[]string{"-p", "udp", "--dport", p, "-j", "DROP"},
		)
	}

	// 5) Allowlist mode ("allow listed clients only")
	if cfg.AllowlistMode {
		v4Rules = append(v4Rules,
			[]string{"-p", "udp", "--dport", "53", "-j", "RETURN"},
			[]string{"-p", "tcp", "--dport", "53", "-j", "RETURN"},
			[]string{"-j", "DROP"},
		)
	} else {
		for _, mac := range cfg.AllowlistClients {
			v4Rules = append(v4Rules,
				[]string{"-m", "mac", "--mac-source", mac, "-p", "udp", "--dport", "53", "-j", "RETURN"},
				[]string{"-m", "mac", "--mac-source", mac, "-p", "tcp", "--dport", "53", "-j", "RETURN"},
				[]string{"-m", "mac", "--mac-source", mac, "-j", "DROP"},
			)
		}
	}

	// IPv6 rules (drop all in Allowlist mode to prevent bypassing via IPv6)
	if cfg.BlockIPv6 || cfg.AllowlistMode {
		v6Rules = [][]string{{"-j", "DROP"}}
	} else {
		if cfg.ClientIsolation {
			v6Rules = append(v6Rules,
				[]string{"-o", iface, "-j", "DROP"},
				[]string{"-d", "fc00::/7", "-j", "DROP"},
				[]string{"-d", "fe80::/10", "-j", "DROP"},
			)
		}
		if cfg.SynFloodProtection {
			v6Rules = append(v6Rules, []string{"-p", "tcp", "--syn", "-j", synFloodChain})
		}
		for _, r := range cfg.Rules {
			if !r.Enabled {
				continue
			}
			if r.Dest != "" && !isIPv6Dest(r.Dest) {
				continue
			}
			target := "DROP"
			if r.Action == "accept" {
				target = "RETURN"
			}
			var protos []string
			switch r.Protocol {
			case "both":
				protos = []string{"tcp", "udp"}
			case "icmp":
				protos = []string{"icmpv6"}
			case "", "any":
				protos = []string{""}
			default:
				protos = []string{r.Protocol}
			}
			for _, proto := range protos {
				var rule []string
				if r.MAC != "" {
					rule = append(rule, "-m", "mac", "--mac-source", r.MAC)
				}
				if r.Dest != "" {
					rule = append(rule, "-d", r.Dest)
				}
				if proto != "" {
					rule = append(rule, "-p", proto)
				}
				if r.Port != "" {
					rule = append(rule, "--dport", r.Port)
				}
				rule = append(rule, "-j", target)
				v6Rules = append(v6Rules, rule)
			}
		}
		for _, port := range cfg.BlockedPorts {
			p := strconv.Itoa(port)
			v6Rules = append(v6Rules,
				[]string{"-p", "tcp", "--dport", p, "-j", "DROP"},
				[]string{"-p", "udp", "--dport", p, "-j", "DROP"},
			)
		}
		for _, mac := range cfg.AllowlistClients {
			v6Rules = append(v6Rules,
				[]string{"-m", "mac", "--mac-source", mac, "-p", "udp", "--dport", "53", "-j", "RETURN"},
				[]string{"-m", "mac", "--mac-source", mac, "-p", "tcp", "--dport", "53", "-j", "RETURN"},
				[]string{"-m", "mac", "--mac-source", mac, "-j", "DROP"},
			)
		}
	}

	return synRules, v4Rules, v6Rules, enabledRules
}

func (e *Engine) ensureStandaloneChain(ctx context.Context, tool, table, chain string, rules [][]string) error {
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
	return nil
}
