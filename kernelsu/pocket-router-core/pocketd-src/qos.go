package main

import (
	"context"
	"fmt"
	"net"
	"os"
	"path/filepath"
	"sort"
	"strings"
)

const qosChain = "PR_QOS"

// QoSClientRule, bir istemci MAC adresi için öncelik sınıfıdır.
type QoSClientRule struct {
	MAC      string `json:"mac"`
	Priority string `json:"priority"` // "high" | "normal" | "low"
}

// QoSConfig, hotspot genelindeki DSCP öncelik profilini, trafik şekillendirme
// (HTB/CAKE/police) ve cihaz bazlı öncelik istisnalarını tutar.
type QoSConfig struct {
	Enabled         bool            `json:"enabled"`
	Profile         string          `json:"profile,omitempty"`         // "balanced" | "gaming" | "streaming" | "work"
	FairQueue       bool            `json:"fairQueue"`
	ShaperMode      string          `json:"shaperMode,omitempty"`      // "auto" | "htb" | "cake" | "police"
	TotalDownMbps   int64           `json:"totalDownMbps,omitempty"`   // 0..1000
	TotalUpMbps     int64           `json:"totalUpMbps,omitempty"`     // 0..1000
	MinGuaranteePct int             `json:"minGuaranteePct,omitempty"` // 10..100 (varsayılan 40)
	Clients         []QoSClientRule `json:"clients,omitempty"`
}

func defaultQoSConfig() QoSConfig {
	return QoSConfig{
		Profile:         "balanced",
		FairQueue:       true,
		ShaperMode:      "auto",
		MinGuaranteePct: 40,
	}
}

func normalizeQoSConfig(cfg QoSConfig) (QoSConfig, error) {
	profile := strings.ToLower(strings.TrimSpace(cfg.Profile))
	if profile == "" {
		profile = "balanced"
	}
	switch profile {
	case "balanced", "gaming", "streaming", "work":
	default:
		return QoSConfig{}, fmt.Errorf("invalid QoS profile %q", cfg.Profile)
	}

	shaperMode := strings.ToLower(strings.TrimSpace(cfg.ShaperMode))
	if shaperMode == "" {
		shaperMode = "auto"
	}
	switch shaperMode {
	case "auto", "htb", "cake", "police":
	default:
		return QoSConfig{}, fmt.Errorf("invalid QoS shaperMode %q", cfg.ShaperMode)
	}

	if cfg.TotalDownMbps < 0 || cfg.TotalDownMbps > 1000 {
		return QoSConfig{}, fmt.Errorf("invalid QoS totalDownMbps %d", cfg.TotalDownMbps)
	}
	if cfg.TotalUpMbps < 0 || cfg.TotalUpMbps > 1000 {
		return QoSConfig{}, fmt.Errorf("invalid QoS totalUpMbps %d", cfg.TotalUpMbps)
	}

	minPct := cfg.MinGuaranteePct
	if minPct == 0 {
		minPct = 40
	} else if minPct < 10 {
		minPct = 10
	} else if minPct > 100 {
		minPct = 100
	}

	out := QoSConfig{
		Enabled:         cfg.Enabled,
		Profile:         profile,
		FairQueue:       cfg.FairQueue,
		ShaperMode:      shaperMode,
		TotalDownMbps:   cfg.TotalDownMbps,
		TotalUpMbps:     cfg.TotalUpMbps,
		MinGuaranteePct: minPct,
	}
	seenMAC := map[string]struct{}{}
	for _, entry := range cfg.Clients {
		mac := strings.ToLower(strings.TrimSpace(entry.MAC))
		if !macPattern.MatchString(mac) {
			return QoSConfig{}, fmt.Errorf("invalid QoS client MAC %q", entry.MAC)
		}
		if _, dup := seenMAC[mac]; dup {
			continue
		}
		seenMAC[mac] = struct{}{}
		prio := strings.ToLower(strings.TrimSpace(entry.Priority))
		switch prio {
		case "normal", "":
			continue
		case "high", "low":
			out.Clients = append(out.Clients, QoSClientRule{MAC: mac, Priority: prio})
		default:
			return QoSConfig{}, fmt.Errorf("invalid QoS client priority %q", entry.Priority)
		}
	}
	sort.Slice(out.Clients, func(i, j int) bool { return out.Clients[i].MAC < out.Clients[j].MAC })
	return out, nil
}

func buildQoSRules(iface string, cfg QoSConfig, macToIP map[string]string) (v4Rules [][]string, v6Rules [][]string) {
	// Cihaz bazlı öncelik kuralları her zaman profil kurallarından önce çalışır.
	for _, client := range cfg.Clients {
		dscp := ""
		switch client.Priority {
		case "high":
			dscp = "EF"
		case "low":
			dscp = "CS1"
		default:
			continue
		}
		v4Rules = append(v4Rules,
			[]string{"-i", iface, "-m", "mac", "--mac-source", client.MAC, "-j", "DSCP", "--set-dscp-class", dscp},
			[]string{"-i", iface, "-m", "mac", "--mac-source", client.MAC, "-j", "RETURN"},
		)
		v6Rules = append(v6Rules,
			[]string{"-i", iface, "-m", "mac", "--mac-source", client.MAC, "-j", "DSCP", "--set-dscp-class", dscp},
			[]string{"-i", iface, "-m", "mac", "--mac-source", client.MAC, "-j", "RETURN"},
		)
		if ipStr, ok := macToIP[client.MAC]; ok {
			if parsed := net.ParseIP(ipStr); parsed != nil && parsed.To4() != nil {
				v4Rules = append(v4Rules,
					[]string{"-o", iface, "-d", parsed.To4().String(), "-j", "DSCP", "--set-dscp-class", dscp},
					[]string{"-o", iface, "-d", parsed.To4().String(), "-j", "RETURN"},
				)
			}
		}
	}

	if !cfg.Enabled {
		return v4Rules, v6Rules
	}

	addBoth := func(args ...string) {
		v4Rules = append(v4Rules, args)
		v6Rules = append(v6Rules, args)
	}
	addPortPair := func(proto, portRange, dscp string) {
		addBoth("-p", proto, "--dport", portRange, "-j", "DSCP", "--set-dscp-class", dscp)
		addBoth("-p", proto, "--sport", portRange, "-j", "DSCP", "--set-dscp-class", dscp)
	}

	// Tüm profillerde DNS trafiği düşük gecikmeli EF sınıfında işaretlenir.
	addPortPair("udp", "53", "EF")
	addPortPair("tcp", "53", "EF")

	switch cfg.Profile {
	case "gaming":
		v4Rules = append(v4Rules, []string{"-p", "icmp", "-j", "DSCP", "--set-dscp-class", "EF"})
		v6Rules = append(v6Rules, []string{"-p", "icmpv6", "-j", "DSCP", "--set-dscp-class", "EF"})
		addBoth("-p", "udp", "-m", "length", "--length", "0:512", "-j", "DSCP", "--set-dscp-class", "EF")
		addBoth("-p", "tcp", "-m", "length", "--length", "0:128", "-j", "DSCP", "--set-dscp-class", "EF")
		addBoth("-p", "tcp", "-m", "length", "--length", "1200:1500", "-j", "DSCP", "--set-dscp-class", "CS1")
	case "streaming":
		addPortPair("tcp", "443", "AF41")
		addPortPair("udp", "443", "AF41")
		addPortPair("tcp", "1935", "AF41")
		addBoth("-p", "tcp", "-m", "length", "--length", "1200:1500", "-j", "DSCP", "--set-dscp-class", "CS1")
	case "work":
		addPortPair("udp", "3478:3481", "EF")
		addPortPair("udp", "8801:8810", "EF")
		addPortPair("udp", "19302:19309", "EF")
		addPortPair("tcp", "22", "AF31")
		addPortPair("tcp", "3389", "AF31")
		addPortPair("tcp", "443", "AF21")
	default: // "balanced"
		addPortPair("udp", "3478:3481", "EF")
		addPortPair("udp", "5004", "EF")
		addPortPair("udp", "5060:5061", "EF")
		addBoth("-p", "tcp", "-m", "length", "--length", "0:128", "-j", "DSCP", "--set-dscp-class", "AF21")
	}

	return v4Rules, v6Rules
}

func (e *Engine) ensureBidirectionalChain(ctx context.Context, tool, table, chain, hook, iface string, rules [][]string) error {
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
	wantIn := "-A " + hook + " -i " + iface + " -j " + chain
	wantOut := "-A " + hook + " -o " + iface + " -j " + chain
	output, _ := e.run(ctx, tool, "-t", table, "-S", hook)
	hasIn, hasOut := false, false
	for _, line := range strings.Split(output, "\n") {
		trimmed := strings.TrimSpace(line)
		if !strings.Contains(trimmed, "-j "+chain) {
			continue
		}
		if trimmed == wantIn {
			hasIn = true
			continue
		}
		if trimmed == wantOut {
			hasOut = true
			continue
		}
		delRule := strings.TrimSpace(strings.Replace(trimmed, "-A "+hook, "-D "+hook, 1))
		fields := strings.Fields(delRule)
		if len(fields) >= 3 {
			_, _ = e.run(ctx, tool, append([]string{"-t", table}, fields...)...)
		}
	}
	if !hasIn {
		if _, err := e.run(ctx, tool, "-t", table, "-I", hook, "-i", iface, "-j", chain); err != nil {
			return err
		}
	}
	if !hasOut {
		if _, err := e.run(ctx, tool, "-t", table, "-I", hook, "-o", iface, "-j", chain); err != nil {
			return err
		}
	}
	return nil
}

func (e *Engine) discoverClientIPs(ctx context.Context, iface string) map[string]string {
	result := map[string]string{}
	if output, err := e.run(ctx, "ip", "-4", "neigh", "show", "dev", iface); err == nil {
		for _, line := range strings.Split(output, "\n") {
			fields := strings.Fields(line)
			if len(fields) < 3 {
				continue
			}
			ip := net.ParseIP(fields[0])
			if ip == nil || ip.To4() == nil {
				continue
			}
			for i := 0; i < len(fields)-1; i++ {
				if fields[i] == "lladdr" {
					mac := strings.ToLower(fields[i+1])
					if macPattern.MatchString(mac) {
						result[mac] = ip.To4().String()
					}
					break
				}
			}
		}
	}
	if profiles, err := filepath.Glob(filepath.Join(e.base, "clients", "*.conf")); err == nil {
		for _, path := range profiles {
			data, err := os.ReadFile(path)
			if err != nil {
				continue
			}
			parts := strings.Split(strings.TrimSpace(string(data)), "|")
			if len(parts) < 3 {
				continue
			}
			mac := strings.ToLower(strings.TrimSpace(parts[2]))
			if !macPattern.MatchString(mac) {
				continue
			}
			if _, exists := result[mac]; exists {
				continue
			}
			if ip := net.ParseIP(strings.TrimSpace(parts[1])); ip != nil && ip.To4() != nil {
				result[mac] = ip.To4().String()
			}
		}
	}
	return result
}

func isHexToken(s string) bool {
	if s == "" {
		return false
	}
	for _, ch := range s {
		if !((ch >= '0' && ch <= '9') || (ch >= 'a' && ch <= 'f') || (ch >= 'A' && ch <= 'F')) {
			return false
		}
	}
	return true
}

func isDigits(s string) bool {
	if s == "" {
		return false
	}
	for _, ch := range s {
		if ch < '0' || ch > '9' {
			return false
		}
	}
	return true
}

func parseMQParents(tcOutput string) (parents []string, qdiscByParent map[string]string, rootQdisc string, rootHandle string) {
	qdiscByParent = map[string]string{}
	for _, line := range strings.Split(tcOutput, "\n") {
		fields := strings.Fields(line)
		if len(fields) < 4 || fields[0] != "qdisc" {
			continue
		}
		qdisc := fields[1]
		if qdisc == "clsact" || qdisc == "ingress" {
			continue
		}
		isRoot := false
		parent := ""
		for i := 2; i < len(fields); i++ {
			if fields[i] == "root" {
				isRoot = true
			} else if fields[i] == "parent" && i+1 < len(fields) {
				parent = fields[i+1]
			}
		}
		if isRoot {
			rootQdisc = qdisc
			rootHandle = fields[2]
			continue
		}
		if strings.HasPrefix(parent, "ffff:") || !strings.Contains(parent, ":") {
			continue
		}
		major, minor, _ := strings.Cut(parent, ":")
		if (major == "" || isHexToken(major)) && isDigits(minor) {
			parents = append(parents, parent)
			qdiscByParent[parent] = qdisc
		}
	}
	sort.Strings(parents)
	return parents, qdiscByParent, rootQdisc, rootHandle
}

func (e *Engine) syncFairQueue(ctx context.Context, iface string, enable bool) (bool, error) {
	output, err := e.run(ctx, "tc", "qdisc", "show", "dev", iface)
	if err != nil {
		return false, err
	}
	parents, qdiscByParent, rootQdisc, rootHandle := parseMQParents(output)
	if enable {
		if rootQdisc == "mq" {
			if rootHandle == "0:" || rootHandle == "" {
				if _, err := e.run(ctx, "tc", "qdisc", "replace", "dev", iface, "root", "handle", "1:", "mq"); err != nil {
					return false, err
				}
				output, err = e.run(ctx, "tc", "qdisc", "show", "dev", iface)
				if err != nil {
					return false, err
				}
				parents, qdiscByParent, rootQdisc, rootHandle = parseMQParents(output)
			}
			for _, parent := range parents {
				if qdiscByParent[parent] == "fq_codel" {
					continue
				}
				if _, err := e.run(ctx, "tc", "qdisc", "replace", "dev", iface, "parent", parent, "fq_codel"); err != nil {
					return false, err
				}
			}
			return len(parents) > 0, nil
		}
		if rootQdisc != "" && rootQdisc != "fq_codel" {
			if _, err := e.run(ctx, "tc", "qdisc", "replace", "dev", iface, "root", "fq_codel"); err != nil {
				return false, err
			}
		}
		return rootQdisc != "", nil
	}

	if rootQdisc == "mq" && len(parents) > 0 {
		for _, parent := range parents {
			if qdiscByParent[parent] != "fq_codel" {
				continue
			}
			if _, err := e.run(ctx, "tc", "qdisc", "replace", "dev", iface, "parent", parent, "pfifo_fast"); err != nil {
				return false, err
			}
		}
		return false, nil
	}
	if rootQdisc == "fq_codel" {
		if _, err := e.run(ctx, "tc", "qdisc", "replace", "dev", iface, "root", "pfifo_fast"); err != nil {
			return false, err
		}
	}
	return false, nil
}
