package main

import (
	"bufio"
	"context"
	"encoding/json"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"sort"
	"strings"
	"sync"
	"time"
)

const (
	l2KicksFile               = "l2_kicks.json"
	defaultL2KickDurationSec  = 60
	minL2KickDurationSec      = 10
	maxL2KickDurationSec      = 86400
	l2EventCooldown           = 250 * time.Millisecond
	l2PeriodicRekickInterval  = 3 * time.Second
	l2PerKickTimeout          = 4 * time.Second
	l2WatcherRestartBackoff   = 1500 * time.Millisecond
)

var l2BurstOffsets = []time.Duration{
	350 * time.Millisecond,
	1000 * time.Millisecond,
	2200 * time.Millisecond,
}

// L2KickEntry, aktif bir L2 Deauth Guard kaydının API özetidir.
type L2KickEntry struct {
	MAC              string `json:"mac"`
	UntilEpoch       int64  `json:"untilEpoch"`
	RemainingSeconds int64  `json:"remainingSeconds"`
	DeauthCount      int    `json:"deauthCount"`
}

type persistedL2Kick struct {
	MAC         string `json:"mac"`
	UntilEpoch  int64  `json:"untilEpoch"`
	DeauthCount int    `json:"deauthCount,omitempty"`
}

type l2KickState struct {
	mac         string
	untilEpoch  int64
	lastDeauth  time.Time
	deauthCount int
}

// L2Guard, Android framework veya hostapd SELinux kurallarına dokunmadan
// Linux nl80211 (`iw event` + `iw dev <if> station del`) üzerinden istemcileri
// belirli bir süre Wi-Fi'dan uzak tutar.
type L2Guard struct {
	mu              sync.Mutex
	base            string
	kickFn          func(context.Context, string, string) error
	eventCmdFactory func(context.Context) *exec.Cmd
	nowFn           func() time.Time
	iface           string
	kicks           map[string]*l2KickState
	watcherCancel   context.CancelFunc
	watcherRunning  bool
	burstCancels    map[string]context.CancelFunc
}

func newL2Guard(base string, kickFn func(context.Context, string, string) error) *L2Guard {
	g := &L2Guard{
		base:   base,
		kickFn: kickFn,
		eventCmdFactory: func(ctx context.Context) *exec.Cmd {
			return exec.CommandContext(ctx, "/system/bin/iw", "event")
		},
		nowFn:        time.Now,
		kicks:        map[string]*l2KickState{},
		burstCancels: map[string]context.CancelFunc{},
	}
	g.load()
	return g
}

func (g *L2Guard) now() time.Time {
	if g.nowFn != nil {
		return g.nowFn()
	}
	return time.Now()
}

func (g *L2Guard) kicksPath() string {
	return filepath.Join(g.base, l2KicksFile)
}

func (g *L2Guard) load() {
	if g.base == "" {
		return
	}
	data, err := os.ReadFile(g.kicksPath())
	if err != nil {
		return
	}
	var records []persistedL2Kick
	if err := json.Unmarshal(data, &records); err != nil {
		logf("skip invalid %s: %v", l2KicksFile, err)
		return
	}
	nowUnix := g.now().Unix()
	changed := false
	for _, r := range records {
		mac := strings.ToLower(strings.TrimSpace(r.MAC))
		if !macPattern.MatchString(mac) || r.UntilEpoch <= nowUnix {
			changed = true
			continue
		}
		g.kicks[mac] = &l2KickState{
			mac:         mac,
			untilEpoch:  r.UntilEpoch,
			deauthCount: r.DeauthCount,
		}
	}
	if changed {
		g.persistLocked()
	}
}

func (g *L2Guard) persistLocked() {
	if g.base == "" {
		return
	}
	records := make([]persistedL2Kick, 0, len(g.kicks))
	for _, st := range g.kicks {
		records = append(records, persistedL2Kick{
			MAC:         st.mac,
			UntilEpoch:  st.untilEpoch,
			DeauthCount: st.deauthCount,
		})
	}
	sort.Slice(records, func(i, j int) bool { return records[i].MAC < records[j].MAC })
	data, err := json.Marshal(records)
	if err != nil {
		logf("marshal %s: %v", l2KicksFile, err)
		return
	}
	if err := atomicWrite(g.kicksPath(), string(data)+"\n", 0600); err != nil {
		logf("write %s: %v", l2KicksFile, err)
	}
}

func normalizeL2KickDuration(durationSec int64) int64 {
	if durationSec <= 0 {
		return defaultL2KickDurationSec
	}
	if durationSec < minL2KickDurationSec {
		return minL2KickDurationSec
	}
	if durationSec > maxL2KickDurationSec {
		return maxL2KickDurationSec
	}
	return durationSec
}

// parseIwNewStationEvent, `iw event` çıktısındaki `new station <mac>` satırlarını ayrıştırır.
// Örnekler:
//   ap0 (phy #0): new station 02:a5:9e:c1:4d:99
//   ap0: new station 02:a5:9e:c1:4d:99
func parseIwNewStationEvent(line string) (iface, mac string, ok bool) {
	trimmed := strings.TrimSpace(line)
	if trimmed == "" {
		return "", "", false
	}
	lower := strings.ToLower(trimmed)
	idx := strings.Index(lower, "new station ")
	if idx < 0 {
		return "", "", false
	}
	macPart := strings.Fields(lower[idx+len("new station "):])
	if len(macPart) == 0 {
		return "", "", false
	}
	candidateMAC := strings.TrimRight(macPart[0], ",;")
	if !macPattern.MatchString(candidateMAC) {
		return "", "", false
	}
	prefix := strings.TrimSpace(trimmed[:idx])
	if colon := strings.IndexByte(prefix, ':'); colon >= 0 {
		prefix = strings.TrimSpace(prefix[:colon])
	}
	if paren := strings.IndexByte(prefix, '('); paren >= 0 {
		prefix = strings.TrimSpace(prefix[:paren])
	}
	if prefix != "" {
		fields := strings.Fields(prefix)
		if len(fields) > 0 {
			prefix = fields[len(fields)-1]
		}
	}
	if prefix != "" && !ifacePattern.MatchString(prefix) {
		return "", "", false
	}
	return prefix, candidateMAC, true
}

func (g *L2Guard) Kick(ctx context.Context, iface, mac string, durationSec int64) (L2KickEntry, error) {
	iface = strings.TrimSpace(iface)
	mac = strings.ToLower(strings.TrimSpace(mac))
	if !ifacePattern.MatchString(iface) {
		return L2KickEntry{}, fmt.Errorf("invalid hotspot interface %q", iface)
	}
	if !macPattern.MatchString(mac) {
		return L2KickEntry{}, fmt.Errorf("invalid client MAC %q", mac)
	}
	durationSec = normalizeL2KickDuration(durationSec)
	if g.kickFn != nil {
		if err := g.kickFn(ctx, iface, mac); err != nil {
			return L2KickEntry{}, err
		}
	}

	now := g.now()
	nowUnix := now.Unix()
	until := nowUnix + durationSec

	g.mu.Lock()
	g.iface = iface
	st, exists := g.kicks[mac]
	if !exists {
		st = &l2KickState{mac: mac}
		g.kicks[mac] = st
	}
	st.untilEpoch = until
	st.lastDeauth = now
	st.deauthCount++
	entry := L2KickEntry{
		MAC:              st.mac,
		UntilEpoch:       st.untilEpoch,
		RemainingSeconds: st.untilEpoch - nowUnix,
		DeauthCount:      st.deauthCount,
	}
	g.persistLocked()
	g.ensureWatcherLocked()
	g.scheduleBurstLocked(iface, mac)
	g.mu.Unlock()

	return entry, nil
}

func (g *L2Guard) Cancel(mac string) bool {
	mac = strings.ToLower(strings.TrimSpace(mac))
	if !macPattern.MatchString(mac) {
		return false
	}
	g.mu.Lock()
	_, existed := g.kicks[mac]
	if existed {
		delete(g.kicks, mac)
	}
	if cancel, ok := g.burstCancels[mac]; ok {
		cancel()
		delete(g.burstCancels, mac)
	}
	if existed {
		g.persistLocked()
	}
	if len(g.kicks) == 0 {
		g.stopWatcherLocked()
	}
	g.mu.Unlock()
	return existed
}

func (g *L2Guard) Snapshot(nowUnix int64) []L2KickEntry {
	g.mu.Lock()
	defer g.mu.Unlock()
	out := make([]L2KickEntry, 0, len(g.kicks))
	for _, st := range g.kicks {
		if st.untilEpoch <= nowUnix {
			continue
		}
		out = append(out, L2KickEntry{
			MAC:              st.mac,
			UntilEpoch:       st.untilEpoch,
			RemainingSeconds: st.untilEpoch - nowUnix,
			DeauthCount:      st.deauthCount,
		})
	}
	sort.Slice(out, func(i, j int) bool { return out[i].MAC < out[j].MAC })
	return out
}

func (g *L2Guard) Reconcile(ctx context.Context, iface string, nowUnix int64) {
	iface = strings.TrimSpace(iface)
	now := g.now()
	if nowUnix <= 0 {
		nowUnix = now.Unix()
	}

	var toKick []string
	g.mu.Lock()
	g.iface = iface
	changed := false
	for mac, st := range g.kicks {
		if st.untilEpoch <= nowUnix {
			delete(g.kicks, mac)
			if cancel, ok := g.burstCancels[mac]; ok {
				cancel()
				delete(g.burstCancels, mac)
			}
			changed = true
		}
	}
	if changed {
		g.persistLocked()
	}
	if len(g.kicks) == 0 {
		g.stopWatcherLocked()
		g.mu.Unlock()
		return
	}
	if iface != "" && ifacePattern.MatchString(iface) {
		g.ensureWatcherLocked()
		for mac, st := range g.kicks {
			if st.lastDeauth.IsZero() || now.Sub(st.lastDeauth) >= l2PeriodicRekickInterval {
				st.lastDeauth = now
				st.deauthCount++
				toKick = append(toKick, mac)
			}
		}
		if len(toKick) > 0 {
			g.persistLocked()
		}
	}
	g.mu.Unlock()

	if g.kickFn == nil {
		return
	}
	for _, mac := range toKick {
		kickCtx, cancel := context.WithTimeout(ctx, l2PerKickTimeout)
		if err := g.kickFn(kickCtx, iface, mac); err != nil {
			logf("l2guard periodic kick %s on %s: %v", mac, iface, err)
		}
		cancel()
	}
}

func (g *L2Guard) onNewStationEvent(eventIface, mac string) {
	mac = strings.ToLower(strings.TrimSpace(mac))
	now := g.now()
	nowUnix := now.Unix()

	g.mu.Lock()
	st, ok := g.kicks[mac]
	if !ok || st.untilEpoch <= nowUnix {
		g.mu.Unlock()
		return
	}
	targetIface := strings.TrimSpace(eventIface)
	if targetIface == "" {
		targetIface = g.iface
	}
	if targetIface == "" || !ifacePattern.MatchString(targetIface) {
		g.mu.Unlock()
		return
	}
	if !st.lastDeauth.IsZero() && now.Sub(st.lastDeauth) < l2EventCooldown {
		g.mu.Unlock()
		return
	}
	st.lastDeauth = now
	st.deauthCount++
	g.persistLocked()
	kickFn := g.kickFn
	g.mu.Unlock()

	if kickFn != nil {
		kickCtx, cancel := context.WithTimeout(context.Background(), l2PerKickTimeout)
		if err := kickFn(kickCtx, targetIface, mac); err != nil {
			logf("l2guard event kick %s on %s: %v", mac, targetIface, err)
		}
		cancel()
	}
}

func (g *L2Guard) scheduleBurstLocked(iface, mac string) {
	if prev, ok := g.burstCancels[mac]; ok {
		prev()
	}
	bCtx, cancel := context.WithCancel(context.Background())
	g.burstCancels[mac] = cancel
	go func() {
		defer func() {
			g.mu.Lock()
			delete(g.burstCancels, mac)
			g.mu.Unlock()
		}()
		var elapsed time.Duration
		for _, targetOffset := range l2BurstOffsets {
			wait := targetOffset - elapsed
			elapsed = targetOffset
			timer := time.NewTimer(wait)
			select {
			case <-bCtx.Done():
				timer.Stop()
				return
			case <-timer.C:
			}
			now := g.now()
			nowUnix := now.Unix()
			g.mu.Lock()
			st, ok := g.kicks[mac]
			if !ok || st.untilEpoch <= nowUnix {
				g.mu.Unlock()
				return
			}
			if !st.lastDeauth.IsZero() && now.Sub(st.lastDeauth) < l2EventCooldown {
				g.mu.Unlock()
				continue
			}
			targetIface := g.iface
			if targetIface == "" {
				targetIface = iface
			}
			st.lastDeauth = now
			st.deauthCount++
			g.persistLocked()
			kickFn := g.kickFn
			g.mu.Unlock()
			if kickFn != nil && ifacePattern.MatchString(targetIface) {
				kickCtx, kickCancel := context.WithTimeout(bCtx, l2PerKickTimeout)
				if err := kickFn(kickCtx, targetIface, mac); err != nil && bCtx.Err() == nil {
					logf("l2guard burst kick %s on %s: %v", mac, targetIface, err)
				}
				kickCancel()
			}
		}
	}()
}

func (g *L2Guard) ensureWatcherLocked() {
	if g.watcherRunning || g.eventCmdFactory == nil {
		return
	}
	wCtx, cancel := context.WithCancel(context.Background())
	g.watcherCancel = cancel
	g.watcherRunning = true
	go g.runWatcher(wCtx)
}

func (g *L2Guard) stopWatcherLocked() {
	if g.watcherCancel != nil {
		g.watcherCancel()
		g.watcherCancel = nil
	}
	g.watcherRunning = false
}

func (g *L2Guard) runWatcher(ctx context.Context) {
	defer func() {
		g.mu.Lock()
		if ctx.Err() != nil {
			g.watcherRunning = false
			g.watcherCancel = nil
		}
		g.mu.Unlock()
	}()
	for ctx.Err() == nil {
		cmd := g.eventCmdFactory(ctx)
		if cmd == nil {
			return
		}
		stdout, err := cmd.StdoutPipe()
		if err != nil {
			logf("l2guard iw event pipe: %v", err)
			if !sleepCtx(ctx, l2WatcherRestartBackoff) {
				return
			}
			continue
		}
		if err := cmd.Start(); err != nil {
			if ctx.Err() != nil {
				return
			}
			logf("l2guard iw event start: %v", err)
			if !sleepCtx(ctx, l2WatcherRestartBackoff) {
				return
			}
			continue
		}
		scanner := bufio.NewScanner(stdout)
		for scanner.Scan() {
			if ctx.Err() != nil {
				break
			}
			if evIface, mac, ok := parseIwNewStationEvent(scanner.Text()); ok {
				go g.onNewStationEvent(evIface, mac)
			}
		}
		_ = cmd.Wait()
		if ctx.Err() != nil {
			return
		}
		if !sleepCtx(ctx, l2WatcherRestartBackoff) {
			return
		}
	}
}

func sleepCtx(ctx context.Context, d time.Duration) bool {
	timer := time.NewTimer(d)
	defer timer.Stop()
	select {
	case <-ctx.Done():
		return false
	case <-timer.C:
		return true
	}
}

func (g *L2Guard) Stop() {
	g.mu.Lock()
	g.stopWatcherLocked()
	for mac, cancel := range g.burstCancels {
		cancel()
		delete(g.burstCancels, mac)
	}
	g.mu.Unlock()
}
