package main

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"sort"
	"strconv"
	"strings"
	"sync/atomic"
	"time"
)

// NFQUEUE numbers encode the target TTL/Hop-Limit value. IPv4 and IPv6 use
// separate ranges so identical values never collide on the same queue.
const (
	queueBase       = 60000
	queueFamilySpan = 256
	queueV6Base     = queueBase + queueFamilySpan
)

func ttlQueueNumber(ipv6 bool, value int) int {
	if ipv6 {
		return queueV6Base + value
	}
	return queueBase + value
}

// ttlQueueFamilyKnown reports whether a queue number seen on the helper command
// line falls within a known address-family range.
func ttlQueueFamilyKnown(queue int) bool {
	return (queue > queueBase && queue <= queueBase+255) ||
		(queue > queueV6Base && queue <= queueV6Base+255)
}

type ttlCapabilities struct {
	ipv4Backend string
	ipv6Backend string
	ipv4Match   bool
	ipv6Match   bool
	macMatch    bool
}

func (e *Engine) syncTTL(ctx context.Context, activeInterface string) {
	confPath := filepath.Join(e.base, "ttl.conf")
	clientsPath := filepath.Join(e.base, "ttl_clients.conf")
	confData, confErr := os.ReadFile(confPath)
	clientsData, clientsErr := os.ReadFile(clientsPath)
	confExists := confErr == nil
	clientsExist := clientsErr == nil
	if confErr != nil && !errors.Is(confErr, os.ErrNotExist) || clientsErr != nil && !errors.Is(clientsErr, os.ErrNotExist) {
		return
	}
	if !confExists && !clientsExist {
		if e.ttlHash != "" {
			e.removeTTLChain(ctx, "iptables", "PR_TTL_FWD")
			e.removeTTLChain(ctx, "ip6tables", "PR_HL_FWD")
			e.stopTTLHelper()
			e.ttlHash = ""
		}
		return
	}

	config, err := parseTTLConfig(string(confData))
	if err != nil {
		logf("skip invalid TTL config: %v", err)
		return
	}
	if activeInterface == "" {
		e.removeTTLChain(ctx, "iptables", "PR_TTL_FWD")
		e.removeTTLChain(ctx, "ip6tables", "PR_HL_FWD")
		e.stopTTLHelper()
		e.ttlHash = ""
		return
	}
	if !ifacePattern.MatchString(activeInterface) {
		return
	}
	if config.Interface != activeInterface || !confExists {
		config.Interface = activeInterface
		v4Enabled, v6Enabled := "0", "0"
		if config.IPv4Enabled {
			v4Enabled = "1"
		}
		if config.IPv6Enabled {
			v6Enabled = "1"
		}
		confData = []byte(strings.Join([]string{
			v4Enabled,
			strconv.Itoa(config.IPv4TTL),
			v6Enabled,
			strconv.Itoa(config.IPv6Hop),
			config.Interface,
		}, "|"))
		if err := atomicWrite(confPath, string(confData)+"\n", 0600); err != nil {
			logf("update TTL hotspot interface: %v", err)
			return
		}
	}
	clients := make([]TTLClient, 0)
	for _, line := range strings.Split(string(clientsData), "\n") {
		if strings.TrimSpace(line) == "" {
			continue
		}
		client, err := parseTTLClient(line)
		if err != nil {
			logf("skip invalid TTL client row: %v", err)
			continue
		}
		clients = append(clients, client)
	}

	hash := sha256.Sum256(append(append([]byte(nil), confData...), clientsData...))
	desiredHash := hex.EncodeToString(hash[:])
	if _, err := e.run(ctx, "ip", "link", "show", "dev", config.Interface); err != nil {
		return
	}

	if !e.ttlChecked {
		caps := e.probeTTLCapabilities(ctx)
		e.capsMu.Lock()
		e.ttlCaps = caps
		e.capsMu.Unlock()
		e.ttlChecked = true
	}
	need4 := config.IPv4Enabled || hasCustomTTL(clients, false)
	need6 := config.IPv6Enabled || hasCustomTTL(clients, true)
	queues := make([]int, 0)
	if need4 && e.ttlCaps.ipv4Backend == "nfqueue" {
		if config.IPv4Enabled {
			queues = append(queues, ttlQueueNumber(false, config.IPv4TTL))
		}
		for _, client := range clients {
			if client.IPv4Mode == "custom" {
				queues = append(queues, ttlQueueNumber(false, client.IPv4TTL))
			}
		}
	}
	if need6 && e.ttlCaps.ipv6Backend == "nfqueue" {
		if config.IPv6Enabled {
			queues = append(queues, ttlQueueNumber(true, config.IPv6Hop))
		}
		for _, client := range clients {
			if client.IPv6Mode == "custom" {
				queues = append(queues, ttlQueueNumber(true, client.IPv6Hop))
			}
		}
	}
	queues = uniqueSorted(queues)
	helperReady := helperQueuesStatus{}
	if len(queues) > 0 {
		helperReady = e.ensureTTLHelper(queues)
	} else {
		e.stopTTLHelper()
	}

	rules4 := need4 && e.ttlCaps.ipv4Backend != ""
	rules6 := need6 && e.ttlCaps.ipv6Backend != ""
	// Do not install the ip6tables rule unless a helper is listening on the queue;
	// otherwise packets pass unmodified via --queue-bypass while the UI claims it
	// is applied. The same rule applies to IPv4 when using the NFQUEUE backend.
	if rules4 && e.ttlCaps.ipv4Backend == "nfqueue" && !helperReady.ipv4 {
		rules4 = false
	}
	if rules6 && e.ttlCaps.ipv6Backend == "nfqueue" && !helperReady.ipv6 {
		rules6 = false
	}
	// Include the active family set in the hash so dropping IPv6 when the helper
	// dies changes the hash, prevents an early return, and removes the stale ip6tables chain.
	stateHash := fmt.Sprintf("%s|v4=%t|v6=%t", desiredHash, rules4, rules6)
	if stateHash == e.ttlHash && e.ttlRulesPresent(ctx, config.Interface, rules4, rules6) {
		return
	}
	if rules4 {
		e.applyTTLFamily(ctx, "iptables", "PR_TTL_FWD", config.Interface, false, config, clients, e.ttlCaps)
	} else {
		e.removeTTLChain(ctx, "iptables", "PR_TTL_FWD")
	}
	if rules6 {
		e.applyTTLFamily(ctx, "ip6tables", "PR_HL_FWD", config.Interface, true, config, clients, e.ttlCaps)
	} else {
		e.removeTTLChain(ctx, "ip6tables", "PR_HL_FWD")
	}
	e.ttlHash = stateHash
}

func (e *Engine) probeTTLCapabilities(ctx context.Context) ttlCapabilities {
	var caps ttlCapabilities
	caps.ipv4Backend, caps.ipv4Match, caps.macMatch = e.probeTTLFamily(ctx, "iptables", "PRD_TTL_PROBE", false)
	caps.ipv6Backend, caps.ipv6Match, _ = e.probeTTLFamily(ctx, "ip6tables", "PRD_HL_PROBE", true)
	return caps
}

func (e *Engine) probeTTLFamily(ctx context.Context, tool, chain string, ipv6 bool) (backend string, match, macMatch bool) {
	_, _ = e.run(ctx, tool, "-t", "mangle", "-F", chain)
	_, _ = e.run(ctx, tool, "-t", "mangle", "-X", chain)
	if _, err := e.run(ctx, tool, "-t", "mangle", "-N", chain); err != nil {
		return "", false, false
	}
	defer func() {
		_, _ = e.run(ctx, tool, "-t", "mangle", "-F", chain)
		_, _ = e.run(ctx, tool, "-t", "mangle", "-X", chain)
	}()

	module, flag := "TTL", "--ttl-set"
	matchModule, matchFlag := "ttl", "--ttl-eq"
	if ipv6 {
		module, flag = "HL", "--hl-set"
		matchModule, matchFlag = "hl", "--hl-eq"
	}
	if _, err := e.run(ctx, tool, "-t", "mangle", "-A", chain, "-j", module, flag, "65"); err == nil {
		backend = "native"
	} else {
		_, _ = e.run(ctx, tool, "-t", "mangle", "-F", chain)
		if _, nfqErr := e.run(ctx, tool, "-t", "mangle", "-A", chain, "-j", "NFQUEUE", "--queue-num", "60999", "--queue-bypass"); nfqErr == nil {
			backend = "nfqueue"
		}
	}
	_, _ = e.run(ctx, tool, "-t", "mangle", "-F", chain)
	matchArgs := []string{"-t", "mangle", "-A", chain, "-m", matchModule, "!", matchFlag, "65", "-j", "ACCEPT"}
	_, matchErr := e.run(ctx, tool, matchArgs...)
	match = matchErr == nil
	_, _ = e.run(ctx, tool, "-t", "mangle", "-F", chain)
	_, macErr := e.run(ctx, tool, "-t", "mangle", "-A", chain, "-m", "mac", "--mac-source", "aa:bb:cc:dd:ee:ff", "-j", "ACCEPT")
	macMatch = macErr == nil
	return backend, match, macMatch
}

func (e *Engine) applyTTLFamily(ctx context.Context, tool, chain, iface string, ipv6 bool, config TTLConfig, clients []TTLClient, caps ttlCapabilities) {
	_, _ = e.run(ctx, tool, "-t", "mangle", "-N", chain)
	if _, err := e.run(ctx, tool, "-t", "mangle", "-F", chain); err != nil {
		logf("flush TTL chain %s: %v", chain, err)
		return
	}
	backend, matchSupported := caps.ipv4Backend, caps.ipv4Match
	if ipv6 {
		backend, matchSupported = caps.ipv6Backend, caps.ipv6Match
	}
	for _, client := range clients {
		mode, value := client.IPv4Mode, client.IPv4TTL
		if ipv6 {
			mode, value = client.IPv6Mode, client.IPv6Hop
		}
		if mode == "bypass" {
			_, _ = e.run(ctx, tool, "-t", "mangle", "-A", chain, "-m", "mac", "--mac-source", client.MAC, "-j", "RETURN")
		} else if mode == "custom" && caps.macMatch {
			args := []string{"-t", "mangle", "-A", chain, "-m", "mac", "--mac-source", client.MAC}
			args = append(args, ttlMatchArgs(ipv6, matchSupported, value)...)
			args = append(args, ttlActionArgs(ipv6, backend, value)...)
			if _, err := e.run(ctx, tool, args...); err != nil {
				logf("install client TTL rule for %s: %v", client.MAC, err)
			}
			_, _ = e.run(ctx, tool, "-t", "mangle", "-A", chain, "-m", "mac", "--mac-source", client.MAC, "-j", "RETURN")
		}
	}
	globalEnabled, globalValue := config.IPv4Enabled, config.IPv4TTL
	if ipv6 {
		globalEnabled, globalValue = config.IPv6Enabled, config.IPv6Hop
	}
	if globalEnabled {
		args := []string{"-t", "mangle", "-A", chain}
		args = append(args, ttlMatchArgs(ipv6, matchSupported, globalValue)...)
		args = append(args, ttlActionArgs(ipv6, backend, globalValue)...)
		if _, err := e.run(ctx, tool, args...); err != nil {
			logf("install global TTL rule for %s: %v", chain, err)
		}
	}
	e.ensureTTLJump(ctx, tool, chain, iface)
}

func ttlMatchArgs(ipv6, supported bool, value int) []string {
	if !supported {
		return nil
	}
	module, flag := "ttl", "--ttl-eq"
	if ipv6 {
		module, flag = "hl", "--hl-eq"
	}
	return []string{"-m", module, "!", flag, strconv.Itoa(value)}
}

func ttlActionArgs(ipv6 bool, backend string, value int) []string {
	if backend == "native" {
		if ipv6 {
			return []string{"-j", "HL", "--hl-set", strconv.Itoa(value)}
		}
		return []string{"-j", "TTL", "--ttl-set", strconv.Itoa(value)}
	}
	return []string{"-j", "NFQUEUE", "--queue-num", strconv.Itoa(ttlQueueNumber(ipv6, value)), "--queue-bypass"}
}

func hasCustomTTL(clients []TTLClient, ipv6 bool) bool {
	for _, client := range clients {
		mode := client.IPv4Mode
		if ipv6 {
			mode = client.IPv6Mode
		}
		if mode == "custom" {
			return true
		}
	}
	return false
}

func (e *Engine) ensureTTLJump(ctx context.Context, tool, chain, iface string) {
	output, _ := e.run(ctx, tool, "-t", "mangle", "-S", "FORWARD")
	wanted := "-A FORWARD -i " + iface + " -j " + chain
	if strings.Contains(output, wanted) {
		return
	}
	e.deleteTTLJumps(ctx, tool, chain)
	if _, err := e.run(ctx, tool, "-t", "mangle", "-A", "FORWARD", "-i", iface, "-j", chain); err != nil {
		logf("attach TTL chain %s: %v", chain, err)
	}
}

func (e *Engine) removeTTLChain(ctx context.Context, tool, chain string) {
	e.deleteTTLJumps(ctx, tool, chain)
	_, _ = e.run(ctx, tool, "-t", "mangle", "-F", chain)
	_, _ = e.run(ctx, tool, "-t", "mangle", "-X", chain)
}

func (e *Engine) deleteTTLJumps(ctx context.Context, tool, chain string) {
	output, err := e.run(ctx, tool, "-t", "mangle", "-S", "FORWARD")
	if err != nil {
		return
	}
	for _, line := range strings.Split(output, "\n") {
		fields := strings.Fields(line)
		if len(fields) < 3 || fields[0] != "-A" || fields[1] != "FORWARD" || !strings.Contains(line, "-j "+chain) {
			continue
		}
		args := append([]string{"-t", "mangle", "-D"}, fields[1:]...)
		_, _ = e.run(ctx, tool, args...)
	}
}

func (e *Engine) ttlRulesPresent(ctx context.Context, iface string, need4, need6 bool) bool {
	if need4 {
		output, err := e.run(ctx, "iptables", "-t", "mangle", "-S", "FORWARD")
		if err != nil || !strings.Contains(output, "-A FORWARD -i "+iface+" -j PR_TTL_FWD") {
			return false
		}
	}
	if need6 {
		output, err := e.run(ctx, "ip6tables", "-t", "mangle", "-S", "FORWARD")
		if err != nil || !strings.Contains(output, "-A FORWARD -i "+iface+" -j PR_HL_FWD") {
			return false
		}
	}
	return true
}

func uniqueSorted(values []int) []int {
	set := make(map[int]struct{}, len(values))
	for _, value := range values {
		set[value] = struct{}{}
	}
	result := make([]int, 0, len(set))
	for value := range set {
		result = append(result, value)
	}
	sort.Ints(result)
	return result
}

func (e *Engine) ttlHelperPath() string {
	path := filepath.Join(e.module, "bin", "pocket_ttl")
	if info, err := os.Stat(path); err == nil && info.Mode().IsRegular() && info.Mode().Perm()&0111 != 0 {
		return path
	}
	return filepath.Join(e.base, "bin", "pocket_ttl")
}

// helperQueuesStatus reports which address families the helper can actually service.
type helperQueuesStatus struct {
	ipv4 bool
	ipv6 bool
}

func (e *Engine) ensureTTLHelper(queues []int) helperQueuesStatus {
	helper := e.ttlHelperPath()
	if info, err := os.Stat(helper); err != nil || info.Mode().Perm()&0111 == 0 {
		logf("NFQUEUE TTL helper is missing or not executable at %s", helper)
		e.stopTTLHelper()
		return helperQueuesStatus{}
	}

	// Older helpers only bind IPv4 queues. Keep IPv4 TTL active and drop IPv6
	// queues so the caller does not install the ip6tables rule; otherwise packets
	// would enter an unlistened queue and pass unmodified via --queue-bypass.
	effective := queues
	if requiresV6Queues(effective) && !e.helperSupportsV6(helper) {
		logf("NFQUEUE TTL helper at %s is version %d or older and cannot serve IPv6 hop-limit queues; IPv6 rules stay inactive until the app ships the updated helper", helper, minimumHelperVersion)
		effective = ipv4QueuesOnly(effective)
	}
	if len(effective) == 0 {
		e.stopTTLHelper()
		return helperQueuesStatus{}
	}

	pidPath := filepath.Join(e.base, "ttl.pid")
	if pid, currentQueues, ok := readTTLHelper(pidPath); ok && equalInts(currentQueues, effective) {
		return queueFamilies(effective)
	} else if ok {
		e.markTTLHelperStopping()
		if process, findErr := os.FindProcess(pid); findErr == nil {
			_ = process.Kill()
		}
	}
	_ = os.Remove(pidPath)

	args := []string{"--pid", pidPath}
	for _, queue := range effective {
		args = append(args, strconv.Itoa(queue))
	}
	cmd := exec.Command(helper, args...)
	cmd.Stdout, cmd.Stderr, cmd.Stdin = nil, nil, nil
	if err := cmd.Start(); err != nil {
		logf("start NFQUEUE TTL helper: %v", err)
		return helperQueuesStatus{}
	}
	stopFlag := &atomic.Bool{}
	e.ttlHelperMu.Lock()
	e.ttlHelperStop = stopFlag
	e.ttlHelperMu.Unlock()
	go func(stopped *atomic.Bool) {
		if err := cmd.Wait(); err != nil && !stopped.Load() {
			logf("NFQUEUE TTL helper exited: %v", err)
		}
	}(stopFlag)
	return queueFamilies(effective)
}

// queueFamilies reports which address families are present in the given queue list.
func queueFamilies(queues []int) helperQueuesStatus {
	status := helperQueuesStatus{}
	for _, queue := range queues {
		if queue > queueBase && queue <= queueBase+255 {
			status.ipv4 = true
		} else if queue > queueV6Base && queue <= queueV6Base+255 {
			status.ipv6 = true
		}
	}
	return status
}

// requiresV6Queues reports whether any queue in the list falls in the IPv6 range.
func requiresV6Queues(queues []int) bool {
	for _, queue := range queues {
		if queue > queueV6Base && queue <= queueV6Base+255 {
			return true
		}
	}
	return false
}

// minimumHelperVersion is the oldest pocket_ttl version compatible with the
// daemon's queue layout. Version 2 introduces separate IPv4/IPv6 queue ranges
// and per-family NFQUEUE binding; older binaries would silently pass IPv6 packets unchanged.
const minimumHelperVersion = 2

// helperSupportsV6 reports whether the helper supports binding IPv6 queues.
// The version is cached per helper path so each 2-second tick does not spawn
// `pocket_ttl --version`.
func (e *Engine) helperSupportsV6(helper string) bool {
	info, err := os.Stat(helper)
	if err != nil {
		return false
	}
	// Re-read the version only when the helper binary changes to avoid spawning
	// --version on every 2-second tick.
	if e.helperVersionCached && e.helperVersionPath == helper &&
		e.helperVersionSize == info.Size() && e.helperVersionMod.Equal(info.ModTime()) {
		return e.helperVersionValue >= minimumHelperVersion
	}
	version, readErr := helperVersion(helper)
	e.helperVersionPath = helper
	e.helperVersionSize = info.Size()
	e.helperVersionMod = info.ModTime()
	if readErr != nil {
		e.helperVersionValue = 0
		e.helperVersionCached = true
		return false
	}
	e.helperVersionValue = version
	e.helperVersionCached = true
	return version >= minimumHelperVersion
}

// ipv4QueuesOnly strips IPv6-range queues from the list.
func ipv4QueuesOnly(queues []int) []int {
	kept := make([]int, 0, len(queues))
	for _, queue := range queues {
		if queue > queueBase && queue <= queueBase+255 {
			kept = append(kept, queue)
		}
	}
	return kept
}

// helperVersion parses the output of `pocket_ttl --version`.
func helperVersion(helper string) (int, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	output, err := exec.CommandContext(ctx, helper, "--version").Output()
	if err != nil {
		return 0, err
	}
	return strconv.Atoi(strings.TrimSpace(string(output)))
}

func (e *Engine) markTTLHelperStopping() {
	e.ttlHelperMu.Lock()
	if e.ttlHelperStop != nil {
		e.ttlHelperStop.Store(true)
		e.ttlHelperStop = nil
	}
	e.ttlHelperMu.Unlock()
}

func (e *Engine) stopTTLHelper() {
	pidPath := filepath.Join(e.base, "ttl.pid")
	if pid, _, ok := readTTLHelper(pidPath); ok {
		e.markTTLHelperStopping()
		if process, err := os.FindProcess(pid); err == nil {
			_ = process.Kill()
		}
	}
	_ = os.Remove(pidPath)
}

func readTTLHelper(pidPath string) (int, []int, bool) {
	data, err := os.ReadFile(pidPath)
	if err != nil {
		return 0, nil, false
	}
	pid, err := strconv.Atoi(strings.TrimSpace(string(data)))
	if err != nil || pid <= 1 {
		return 0, nil, false
	}
	cmdline, err := os.ReadFile(filepath.Join("/proc", strconv.Itoa(pid), "cmdline"))
	if err != nil {
		return 0, nil, false
	}
	args := strings.Split(string(cmdline), "\x00")
	if len(args) == 0 || !strings.Contains(filepath.Base(args[0]), "pocket_ttl") {
		return 0, nil, false
	}
	queues := make([]int, 0)
	for _, arg := range args[1:] {
		queue, parseErr := strconv.Atoi(arg)
		if parseErr != nil {
			continue
		}
		if ttlQueueFamilyKnown(queue) {
			queues = append(queues, queue)
		}
	}
	return pid, uniqueSorted(queues), true
}

func equalInts(a, b []int) bool {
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
