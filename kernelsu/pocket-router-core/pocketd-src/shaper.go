package main

import (
	"compress/gzip"
	"context"
	"fmt"
	"io"
	"os"
	"sort"
	"strconv"
	"strings"
)

const (
	htbDefaultClassMinor = 9999
	htbMaxClientClasses  = 64
)

type shaperCapabilities struct {
	HTB  bool
	CAKE bool
}

type shaperClientTarget struct {
	MAC      string
	DownMbps int64
	Priority string // "high" | "normal" | "low"
}

func parseKernelConfigShaper(configText string) (htb, cake bool) {
	for _, line := range strings.Split(configText, "\n") {
		trimmed := strings.TrimSpace(line)
		switch trimmed {
		case "CONFIG_NET_SCH_HTB=y", "CONFIG_NET_SCH_HTB=m":
			htb = true
		case "CONFIG_NET_SCH_CAKE=y", "CONFIG_NET_SCH_CAKE=m":
			cake = true
		}
	}
	return htb, cake
}

func readProcConfigText() (string, bool) {
	f, err := os.Open("/proc/config.gz")
	if err != nil {
		return "", false
	}
	defer f.Close()
	gr, err := gzip.NewReader(f)
	if err != nil {
		return "", false
	}
	defer gr.Close()
	data, err := io.ReadAll(io.LimitReader(gr, 2<<20))
	if err != nil {
		return "", false
	}
	return string(data), true
}

func (e *Engine) getShaperCapabilities(ctx context.Context) shaperCapabilities {
	if e.shaperChecked {
		return e.shaperCaps
	}
	caps := shaperCapabilities{}
	cfgHTB, cfgCAKE := false, false
	cfgRead := false
	if txt, ok := readProcConfigText(); ok {
		cfgHTB, cfgCAKE = parseKernelConfigShaper(txt)
		cfgRead = true
	}

	htbOut, _ := e.run(ctx, "tc", "qdisc", "add", "dev", "lo", "root", "htb", "help")
	htbLower := strings.ToLower(htbOut)
	tcHTB := strings.Contains(htbLower, "htb") && strings.Contains(htbLower, "default")

	cakeOut, _ := e.run(ctx, "tc", "qdisc", "add", "dev", "lo", "root", "cake", "help")
	cakeLower := strings.ToLower(cakeOut)
	tcCAKE := strings.Contains(cakeLower, "cake") && !strings.Contains(cakeLower, "unknown qdisc")

	if cfgRead {
		caps.HTB = tcHTB && cfgHTB
		caps.CAKE = tcCAKE && cfgCAKE
	} else {
		caps.HTB = tcHTB
		caps.CAKE = tcCAKE
	}

	e.shaperCaps = caps
	e.shaperChecked = true
	return caps
}

func resolveShaperBackend(mode string, caps shaperCapabilities, hasClientDownLimits bool, totalDownMbps int64) string {
	switch strings.ToLower(strings.TrimSpace(mode)) {
	case "police":
		return "police"
	case "cake":
		if caps.CAKE {
			return "cake"
		}
		if caps.HTB {
			return "htb"
		}
		return "police"
	case "htb":
		if caps.HTB {
			return "htb"
		}
		return "police"
	default: // "auto"
		if caps.HTB && (totalDownMbps > 0 || hasClientDownLimits) {
			return "htb"
		}
		return "police"
	}
}

func computeHTBRates(clientCeil, rootCeil int64, minGuaranteePct int) (rateMbps, ceilMbps int64) {
	if minGuaranteePct < 10 {
		minGuaranteePct = 10
	} else if minGuaranteePct > 100 {
		minGuaranteePct = 100
	}
	ceil := clientCeil
	if ceil <= 0 {
		ceil = rootCeil
	}
	if rootCeil > 0 && ceil > rootCeil {
		ceil = rootCeil
	}
	if ceil < 1 {
		ceil = 1
	}
	rate := (ceil * int64(minGuaranteePct)) / 100
	if rate < 1 {
		rate = 1
	}
	if rate > ceil {
		rate = ceil
	}
	return rate, ceil
}

func qosPrioToHTBPrio(prio string) string {
	switch strings.ToLower(strings.TrimSpace(prio)) {
	case "high":
		return "1"
	case "low":
		return "3"
	default:
		return "2"
	}
}

func (e *Engine) restoreDefaultRootQdisc(ctx context.Context, iface string) {
	out, err := e.run(ctx, "tc", "qdisc", "show", "dev", iface)
	if err != nil {
		return
	}
	_, _, rootQdisc, _ := parseMQParents(out)
	if rootQdisc != "htb" && rootQdisc != "cake" {
		return
	}
	if _, repErr := e.run(ctx, "tc", "qdisc", "replace", "dev", iface, "root", "mq"); repErr != nil {
		_, _ = e.run(ctx, "tc", "qdisc", "del", "dev", iface, "root")
	}
}

func (e *Engine) syncTrafficShaper(
	ctx context.Context,
	iface string,
	cfg QoSConfig,
	effQoSClients []QoSClientRule,
	targets []shaperClientTarget,
) (backend string, activeClients int, fqApplied bool, htbMACs map[string]bool, err error) {
	caps := e.getShaperCapabilities(ctx)
	prioByMAC := map[string]string{}
	for _, c := range effQoSClients {
		prioByMAC[strings.ToLower(c.MAC)] = c.Priority
	}

	var activeTargets []shaperClientTarget
	for _, t := range targets {
		mac := strings.ToLower(strings.TrimSpace(t.MAC))
		if !macPattern.MatchString(mac) || t.DownMbps <= 0 {
			continue
		}
		prio := t.Priority
		if prio == "" {
			prio = prioByMAC[mac]
		}
		if prio == "" {
			prio = "normal"
		}
		activeTargets = append(activeTargets, shaperClientTarget{
			MAC:      mac,
			DownMbps: t.DownMbps,
			Priority: prio,
		})
	}
	sort.Slice(activeTargets, func(i, j int) bool { return activeTargets[i].MAC < activeTargets[j].MAC })
	if len(activeTargets) > htbMaxClientClasses {
		activeTargets = activeTargets[:htbMaxClientClasses]
	}

	backend = resolveShaperBackend(cfg.ShaperMode, caps, len(activeTargets) > 0, cfg.TotalDownMbps)
	minPct := cfg.MinGuaranteePct
	if minPct < 10 || minPct > 100 {
		minPct = 40
	}

	if backend == "htb" {
		rootCeil := cfg.TotalDownMbps
		if rootCeil <= 0 {
			rootCeil = 1000
		}
		defRate, defCeil := computeHTBRates(rootCeil, rootCeil, minPct)

		var sigParts []string
		sigParts = append(sigParts, fmt.Sprintf("htb|%s|%d|%d", iface, rootCeil, minPct))
		for _, t := range activeTargets {
			sigParts = append(sigParts, fmt.Sprintf("%s=%d:%s", t.MAC, t.DownMbps, t.Priority))
		}
		sig := strings.Join(sigParts, ",")
		qOut, _ := e.run(ctx, "tc", "qdisc", "show", "dev", iface)
		_, _, curRoot, _ := parseMQParents(qOut)
		if e.shaperSig == sig && curRoot == "htb" {
			macs := map[string]bool{}
			for _, t := range activeTargets {
				macs[t.MAC] = true
			}
			return "htb", len(activeTargets), true, macs, nil
		}

		if _, rErr := e.run(ctx, "tc", "qdisc", "replace", "dev", iface, "root", "handle", "1:", "htb", "default", strconv.Itoa(htbDefaultClassMinor), "r2q", "100"); rErr != nil {
			e.shaperSig = ""
			return "police", 0, false, nil, fmt.Errorf("HTB root qdisc: %w", rErr)
		}
		rootRateStr := strconv.FormatInt(rootCeil, 10) + "mbit"
		if _, cErr := e.run(ctx, "tc", "class", "replace", "dev", iface, "parent", "1:", "classid", "1:1", "htb", "rate", rootRateStr, "ceil", rootRateStr); cErr != nil {
			e.shaperSig = ""
			return "police", 0, false, nil, fmt.Errorf("HTB root class: %w", cErr)
		}
		defClassID := "1:" + strconv.Itoa(htbDefaultClassMinor)
		defRateStr := strconv.FormatInt(defRate, 10) + "mbit"
		defCeilStr := strconv.FormatInt(defCeil, 10) + "mbit"
		if _, cErr := e.run(ctx, "tc", "class", "replace", "dev", iface, "parent", "1:1", "classid", defClassID, "htb", "rate", defRateStr, "ceil", defCeilStr, "prio", "3"); cErr != nil {
			e.shaperSig = ""
			return "police", 0, false, nil, fmt.Errorf("HTB default class: %w", cErr)
		}
		_, _ = e.run(ctx, "tc", "qdisc", "replace", "dev", iface, "parent", defClassID, "handle", strconv.Itoa(htbDefaultClassMinor)+":", "fq_codel")

		// Eski sınıflandırma filtrelerini temizle; aşağıda güncel üyeler yeniden yazılır.
		_, _ = e.run(ctx, "tc", "filter", "del", "dev", iface, "parent", "1:")

		htbMACs = map[string]bool{}
		for idx, t := range activeTargets {
			minor := 10 + idx
			classID := "1:" + strconv.Itoa(minor)
			cRate, cCeil := computeHTBRates(t.DownMbps, rootCeil, minPct)
			cRateStr := strconv.FormatInt(cRate, 10) + "mbit"
			cCeilStr := strconv.FormatInt(cCeil, 10) + "mbit"
			if _, cErr := e.run(ctx, "tc", "class", "replace", "dev", iface, "parent", "1:1", "classid", classID, "htb", "rate", cRateStr, "ceil", cCeilStr, "prio", qosPrioToHTBPrio(t.Priority)); cErr != nil {
				logf("HTB class %s for %s: %v", classID, t.MAC, cErr)
				continue
			}
			_, _ = e.run(ctx, "tc", "qdisc", "replace", "dev", iface, "parent", classID, "handle", strconv.Itoa(minor)+":", "fq_codel")
			if _, fErr := e.run(ctx, "tc", "filter", "add", "dev", iface, "parent", "1:", "protocol", "all", "pref", strconv.Itoa(100+idx), "handle", "0x5052", "u32", "match", "ether", "dst", t.MAC, "flowid", classID); fErr != nil {
				logf("HTB filter %s for %s: %v", classID, t.MAC, fErr)
				continue
			}
			htbMACs[t.MAC] = true
		}

		e.shaperSig = sig
		return "htb", len(htbMACs), true, htbMACs, nil
	}

	if backend == "cake" {
		sig := fmt.Sprintf("cake|%s|%d", iface, cfg.TotalDownMbps)
		qOut, _ := e.run(ctx, "tc", "qdisc", "show", "dev", iface)
		_, _, curRoot, _ := parseMQParents(qOut)
		if e.shaperSig == sig && curRoot == "cake" {
			return "cake", 0, true, nil, nil
		}
		args := []string{"qdisc", "replace", "dev", iface, "root", "cake"}
		if cfg.TotalDownMbps > 0 {
			args = append(args, "bandwidth", strconv.FormatInt(cfg.TotalDownMbps, 10)+"mbit")
		}
		args = append(args, "diffserv4", "dual-dsthost", "nat")
		if _, cErr := e.run(ctx, "tc", args...); cErr != nil {
			e.shaperSig = ""
			return "police", 0, false, nil, fmt.Errorf("CAKE qdisc: %w", cErr)
		}
		e.shaperSig = sig
		return "cake", 0, true, nil, nil
	}

	// Fallback: klasik police + isteğe bağlı fq_codel (mq üzerinde)
	e.restoreDefaultRootQdisc(ctx, iface)
	e.shaperSig = ""
	wantFQ := cfg.Enabled && cfg.FairQueue
	fqApplied, fqErr := e.syncFairQueue(ctx, iface, wantFQ)
	return "police", 0, fqApplied, nil, fqErr
}
