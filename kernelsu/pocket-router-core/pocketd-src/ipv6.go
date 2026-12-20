package main

import (
	"context"
	"net"
	"sort"
	"strconv"
	"strings"
)

const clientBlockChain = "PR_BLOCK_MAC"

// ipv6PrefFor, IPv4 kural önceliğine (1000..60000) karşılık çakışmayan bir
// IPv6 tc önceliği (60001..64999) üretir.
func ipv6PrefFor(pref int) int {
	offset := pref - 1000
	if offset < 0 {
		offset = 0
	}
	return 60001 + (offset % 4999)
}

func isIPv6Address(raw string) bool {
	ip := net.ParseIP(strings.TrimSpace(raw))
	return ip != nil && ip.To4() == nil && ip.To16() != nil
}

func isIPv6Dest(dest string) bool {
	return strings.Contains(dest, ":")
}

func parseIPv6FilterCounter(output, match string) (int64, bool) {
	if !strings.Contains(strings.ToLower(output), "protocol ipv6") {
		return 0, false
	}
	return parseFilterCounter(output, match)
}

func parseClientIPv6Neighbors(output string) map[string][]string {
	byMAC := map[string][]string{}
	seen := map[string]map[string]bool{}
	for _, line := range strings.Split(output, "\n") {
		fields := strings.Fields(line)
		if len(fields) < 3 {
			continue
		}
		state := strings.ToUpper(fields[len(fields)-1])
		if state == "FAILED" || state == "INCOMPLETE" {
			continue
		}
		ip := net.ParseIP(fields[0])
		if ip == nil || ip.To4() != nil || ip.To16() == nil {
			continue
		}
		mac := ""
		for i := 0; i < len(fields)-1; i++ {
			if fields[i] == "lladdr" {
				cand := strings.ToLower(fields[i+1])
				if macPattern.MatchString(cand) {
					mac = cand
				}
				break
			}
		}
		if mac == "" {
			continue
		}
		addr := ip.String()
		if seen[mac] == nil {
			seen[mac] = map[string]bool{}
		}
		if seen[mac][addr] {
			continue
		}
		seen[mac][addr] = true
		byMAC[mac] = append(byMAC[mac], addr)
	}
	for mac, list := range byMAC {
		sort.Slice(list, func(i, j int) bool {
			li := net.ParseIP(list[i]).IsLinkLocalUnicast()
			lj := net.ParseIP(list[j]).IsLinkLocalUnicast()
			if li != lj {
				return !li // Küresel IPv6 adresleri önce
			}
			return list[i] < list[j]
		})
		byMAC[mac] = list
	}
	return byMAC
}

func (e *Engine) discoverClientIPv6s(ctx context.Context, iface string) map[string][]string {
	if iface == "" || !ifacePattern.MatchString(iface) {
		return nil
	}
	out, err := e.run(ctx, "ip", "-6", "neigh", "show", "dev", iface)
	if err != nil {
		return nil
	}
	return parseClientIPv6Neighbors(out)
}

func (e *Engine) installIPv6DropFilter(ctx context.Context, direction string, profile Profile, macDirection string) {
	v6Pref := strconv.Itoa(ipv6PrefFor(profile.Preference))
	_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, direction, "pref", v6Pref)
	_, _ = e.run(ctx, "tc", "filter", "add", "dev", profile.Interface, direction, "protocol", "ipv6", "pref", v6Pref, "handle", "0x5052", "u32", "match", "ether", macDirection, profile.MAC, "action", "police", "rate", "1kbit", "burst", "1", "conform-exceed", "drop/drop")
}

func (e *Engine) installIPv6RateFilter(ctx context.Context, direction, macDirection string, profile Profile, mbps int64) {
	v6Pref := strconv.Itoa(ipv6PrefFor(profile.Preference))
	args := []string{"filter", "add", "dev", profile.Interface, direction, "protocol", "ipv6", "pref", v6Pref, "handle", "0x5052", "u32", "match", "ether", macDirection, profile.MAC, "action", "police", "rate"}
	if mbps > 0 {
		args = append(args, strconv.FormatInt(mbps, 10)+"mbit", "burst", "128kb", "drop")
	} else {
		args = append(args, "1mbit", "burst", "128kb", "conform-exceed", "ok/ok")
	}
	_, _ = e.run(ctx, "tc", args...)
}

func (e *Engine) syncClientIPv6TC(
	ctx context.Context,
	profile Profile,
	effBlocked bool,
	effDown, effUp int64,
	htbShaped bool,
	sigChanged bool,
) (deltaUp, deltaDown int64) {
	if e.v6PrevCounters == nil {
		e.v6PrevCounters = map[string][2]int64{}
	}
	v6Pref := strconv.Itoa(ipv6PrefFor(profile.Preference))
	up1, up2, down1, down2 := macMatches(profile.MAC)

	inOut, _ := e.run(ctx, "tc", "-s", "filter", "show", "dev", profile.Interface, "ingress", "pref", v6Pref, "protocol", "ipv6")
	outOut, _ := e.run(ctx, "tc", "-s", "filter", "show", "dev", profile.Interface, "egress", "pref", v6Pref, "protocol", "ipv6")

	prev := e.v6PrevCounters[profile.MAC]
	if filterOwned(inOut) && filterOwned(outOut) && !strings.Contains(inOut, "drop/drop") && !strings.Contains(outOut, "drop/drop") {
		if inNow, ok := parseIPv6FilterCounter(inOut, up1); ok {
			deltaUp = counterDelta(inNow, prev[0])
			prev[0] = inNow
		}
		if outNow, ok := parseIPv6FilterCounter(outOut, down1); ok {
			deltaDown = counterDelta(outNow, prev[1])
			prev[1] = outNow
		}
	}

	if sigChanged {
		if filterOwned(inOut) {
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", v6Pref)
		}
		if filterOwned(outOut) {
			_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "egress", "pref", v6Pref)
		}
		inOut, outOut = "", ""
		prev = [2]int64{0, 0}
	}

	if effBlocked {
		if !filterMatches(inOut, up1, up2) || !strings.Contains(inOut, "drop/drop") {
			e.installIPv6DropFilter(ctx, "ingress", profile, "src")
		}
		if !filterMatches(outOut, down1, down2) || !strings.Contains(outOut, "drop/drop") {
			e.installIPv6DropFilter(ctx, "egress", profile, "dst")
		}
		e.v6PrevCounters[profile.MAC] = [2]int64{0, 0}
		return deltaUp, deltaDown
	}

	egressLimit := effDown
	if htbShaped {
		egressLimit = 0 // İndirme yönü HTB ile şekillendirilir; tc police yalnızca sayar.
	}
	if strings.Contains(inOut, "drop/drop") || strings.Contains(outOut, "drop/drop") {
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "ingress", "pref", v6Pref)
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", profile.Interface, "egress", "pref", v6Pref)
		inOut, outOut = "", ""
		prev = [2]int64{0, 0}
	}
	if strings.TrimSpace(inOut) == "" && strings.TrimSpace(outOut) == "" {
		e.installIPv6RateFilter(ctx, "ingress", "src", profile, effUp)
		e.installIPv6RateFilter(ctx, "egress", "dst", profile, egressLimit)
	}
	e.v6PrevCounters[profile.MAC] = prev
	return deltaUp, deltaDown
}

func (e *Engine) syncClientIPv6Blocks(ctx context.Context, iface string, blockedMACs []string) {
	if iface == "" || !ifacePattern.MatchString(iface) {
		return
	}
	normalized := normalizeMACList(blockedMACs)
	if len(normalized) == 0 {
		if e.ipv6BlockSig != "" {
			e.removeChain(ctx, "ip6tables", "filter", clientBlockChain, "FORWARD")
			e.ipv6BlockSig = ""
		}
		return
	}
	v6Neigh := e.discoverClientIPv6s(ctx, iface)
	var rules [][]string
	var sigParts []string
	sigParts = append(sigParts, iface)
	for _, mac := range normalized {
		rules = append(rules, []string{"-i", iface, "-m", "mac", "--mac-source", mac, "-j", "DROP"})
		sigParts = append(sigParts, mac)
		for _, ip6 := range v6Neigh[mac] {
			rules = append(rules, []string{"-o", iface, "-d", ip6, "-j", "DROP"})
			sigParts = append(sigParts, mac+"="+ip6)
		}
	}
	sig := strings.Join(sigParts, ",")
	if sig == e.ipv6BlockSig {
		return
	}
	if err := e.ensureBidirectionalChain(ctx, "ip6tables", "filter", clientBlockChain, "FORWARD", iface, rules); err != nil {
		logf("PR_BLOCK_MAC v6: %v", err)
		e.ipv6BlockSig = ""
		return
	}
	e.ipv6BlockSig = sig
}
