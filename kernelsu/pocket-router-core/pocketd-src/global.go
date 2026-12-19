package main

// Bu dosya, hotspot geneline uygulanan ortak politika alanlarını ve kullanım
// geçmişi (saatlik/günlük) kırılımını tutan yardımcıları içerir. Cihaz başına
// politika dosyaları (clients/*.conf) aynen korunur; toplam değerler ayrı
// dosyalarda saklanır.

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"sort"
	"strconv"
	"strings"
	"time"
)

// GlobalPolicy, tüm hotspot istemcileri için geçerli ortak kota ayarlarıdır.
// Toplam hız sınırı için cihaz başına tc kuralları kullanılmaya devam eder;
// bu yapı yalnızca ortak kota sayacını ve eşiği taşır.
type GlobalPolicy struct {
	Quota     int64  `json:"quotaBytes"`
	Period    string `json:"period"`
	Action    string `json:"action"`
	StartDate string `json:"startDate,omitempty"`
	EndDate   string `json:"endDate,omitempty"`
	Enabled   bool   `json:"enabled"`
}

func defaultGlobalPolicy() GlobalPolicy {
	return GlobalPolicy{Period: "monthly", Action: "block"}
}

// parseGlobalPolicy, `global.conf` dosya biçimini okur:
//
//	enabled|quotaBytes|period|action|startDate|endDate
func parseGlobalPolicy(line string) (GlobalPolicy, error) {
	policy := defaultGlobalPolicy()
	trimmed := strings.TrimSpace(line)
	if trimmed == "" {
		return policy, nil
	}
	fields := strings.Split(trimmed, "|")
	if len(fields) != 6 {
		return GlobalPolicy{}, fmt.Errorf("global policy must contain 6 fields")
	}
	if fields[0] != "0" && fields[0] != "1" {
		return GlobalPolicy{}, fmt.Errorf("invalid global policy enabled flag")
	}
	quota, err := strconv.ParseInt(fields[1], 10, 64)
	if err != nil || quota < 0 {
		return GlobalPolicy{}, fmt.Errorf("invalid global quota")
	}
	period := fields[2]
	switch period {
	case "total", "daily", "weekly", "monthly", "custom":
	default:
		return GlobalPolicy{}, fmt.Errorf("invalid global quota period")
	}
	action := fields[3]
	if action != "block" && action != "warn" {
		return GlobalPolicy{}, fmt.Errorf("invalid global quota action")
	}
	startDate, endDate := fields[4], fields[5]
	if period == "custom" {
		start, startErr := time.Parse("2006-01-02", startDate)
		end, endErr := time.Parse("2006-01-02", endDate)
		if startErr != nil || endErr != nil || start.After(end) {
			return GlobalPolicy{}, fmt.Errorf("invalid global custom quota date range")
		}
	} else {
		startDate, endDate = "", ""
	}
	policy.Enabled = fields[0] == "1"
	policy.Quota = quota
	policy.Period = period
	policy.Action = action
	policy.StartDate = startDate
	policy.EndDate = endDate
	return policy, nil
}

func (p GlobalPolicy) line() string {
	enabled := "0"
	if p.Enabled {
		enabled = "1"
	}
	return strings.Join([]string{
		enabled,
		strconv.FormatInt(p.Quota, 10),
		p.Period,
		p.Action,
		p.StartDate,
		p.EndDate,
	}, "|")
}

// globalPolicyPath, ortak politika dosyasının yoludur.
func globalPolicyPath(base string) string {
	return filepath.Join(base, "global.conf")
}

// globalStatePath, ortak kota sayacının kalıcı durumudur.
func globalStatePath(base string) string {
	return filepath.Join(base, "global.state")
}

// loadGlobalPolicy, ortak politikayı diskten okur. Dosya yoksa kapalı bir
// politika döner; bozuk dosya da kapalı kabul edilir, çünkü yanlış bir kota
// tüm cihazları engelleyebilirdi.
func loadGlobalPolicy(base string) GlobalPolicy {
	data, err := os.ReadFile(globalPolicyPath(base))
	if err != nil {
		return defaultGlobalPolicy()
	}
	policy, parseErr := parseGlobalPolicy(string(data))
	if parseErr != nil {
		logf("skip invalid global policy: %v", parseErr)
		return defaultGlobalPolicy()
	}
	return policy
}

func writeGlobalPolicy(base string, policy GlobalPolicy) error {
	return atomicWrite(globalPolicyPath(base), policy.line()+"\n", 0600)
}

// globalState, ortak kota sayacının kalıcı durumudur. `global.state` biçimi:
//
//	download upload periodKey status periodBase [prevIfaceDown prevIfaceUp source]
//
// İlk beş alan Kotlin tarafıyla paylaşılır; son üç alan arayüz sayacı (/proc/net/dev)
// üzerinden kesintisiz fark hesabı için daemon tarafından tutulur.
type globalState struct {
	Down          int64
	Up            int64
	PeriodKey     string
	Exhausted     bool
	PeriodBase    int64
	PrevIfaceDown int64
	PrevIfaceUp   int64
	Source        string
}

// loadGlobalState, ortak kota sayacını okur. Dosya yoksa ok=false döner.
func loadGlobalState(base string) (state globalState, ok bool) {
	data, err := os.ReadFile(globalStatePath(base))
	if err != nil {
		return globalState{}, false
	}
	fields := strings.Fields(string(data))
	if len(fields) > 0 {
		state.Down = fixCounter(fields[0])
	}
	if len(fields) > 1 {
		state.Up = fixCounter(fields[1])
	}
	if len(fields) > 2 && fields[2] != "-" {
		state.PeriodKey = fields[2]
	}
	if len(fields) > 3 {
		state.Exhausted = fields[3] == "exhausted"
	}
	if len(fields) > 4 {
		state.PeriodBase = fixCounter(fields[4])
	}
	if len(fields) > 5 {
		state.PrevIfaceDown = fixCounter(fields[5])
	}
	if len(fields) > 6 {
		state.PrevIfaceUp = fixCounter(fields[6])
	}
	if len(fields) > 7 && fields[7] != "-" {
		state.Source = fields[7]
	}
	return state, true
}

func writeGlobalState(base string, state globalState) error {
	status := "active"
	if state.Exhausted {
		status = "exhausted"
	}
	key := state.PeriodKey
	if key == "" {
		key = "-"
	}
	source := state.Source
	if source == "" {
		source = "-"
	}
	return atomicWrite(
		globalStatePath(base),
		fmt.Sprintf("%d %d %s %s %d %d %d %s\n", state.Down, state.Up, key, status, state.PeriodBase, state.PrevIfaceDown, state.PrevIfaceUp, source),
		0600,
	)
}

// readHotspotNetDev, `/proc/net/dev` içinden hotspot arayüzünün toplam indirme
// (istemciye giden = tx_bytes) ve yükleme (istemciden gelen = rx_bytes) baytını
// okur. Böylece bireysel tc kuralı olmayan istemciler ve IPv6 trafiği de ortak
// kotaya ve kullanım geçmişine dahil edilir.
func readHotspotNetDev(path, iface string) (down, up int64, ok bool) {
	if path == "" || iface == "" || !ifacePattern.MatchString(iface) {
		return 0, 0, false
	}
	data, err := os.ReadFile(path)
	if err != nil {
		return 0, 0, false
	}
	prefix := iface + ":"
	for _, line := range strings.Split(string(data), "\n") {
		trimmed := strings.TrimSpace(line)
		if !strings.HasPrefix(trimmed, prefix) {
			continue
		}
		fields := strings.Fields(strings.TrimSpace(strings.TrimPrefix(trimmed, prefix)))
		if len(fields) < 9 {
			return 0, 0, false
		}
		rxBytes := fixCounter(fields[0])
		txBytes := fixCounter(fields[8])
		return txBytes, rxBytes, true
	}
	return 0, 0, false
}

func sumProfileStates(profiles []string) (totalDown, totalUp int64) {
	for _, path := range profiles {
		data, err := os.ReadFile(strings.TrimSuffix(path, ".conf") + ".state")
		if err != nil {
			continue
		}
		state := parseQuotaState(string(data))
		totalDown = saturatingAdd(totalDown, state.Downloaded)
		totalUp = saturatingAdd(totalUp, state.Uploaded)
	}
	return totalDown, totalUp
}

// monotonicDelta, toplam sayaçtaki artışı döndürür. Toplam azaldıysa (ör. bir
// cihaz profili silindi veya yedekten geri yüklendi) artış sıfır sayılır;
// aksi halde geçmişe sahte bir sıçrama yazılırdı.
func monotonicDelta(current, previous int64) int64 {
	if current > previous {
		return current - previous
	}
	return 0
}

// usageSample, kullanım geçmişinde tek bir kova (saatlik veya günlük) tutar.
type usageSample struct {
	Key      string `json:"key"`
	Download int64  `json:"downloadBytes"`
	Upload   int64  `json:"uploadBytes"`
}

type usageHistory struct {
	Hourly []usageSample `json:"hourly"`
	Daily  []usageSample `json:"daily"`
}

// historyPath, kullanım geçmişi dosyasının yoludur.
func historyPath(base string) string {
	return filepath.Join(base, "usage_history.json")
}

func loadUsageHistory(base string) usageHistory {
	history := usageHistory{}
	data, err := os.ReadFile(historyPath(base))
	if err != nil {
		return history
	}
	if unmarshalErr := json.Unmarshal(data, &history); unmarshalErr != nil {
		logf("skip invalid usage history: %v", unmarshalErr)
		return usageHistory{}
	}
	return history
}

func writeUsageHistory(base string, history usageHistory) error {
	data, err := json.Marshal(history)
	if err != nil {
		return err
	}
	return atomicWrite(historyPath(base), string(data)+"\n", 0600)
}

// addUsageDelta, geçmişe saatlik ve günlük toplam artışını ekler. Kovalar
// en fazla maxHourlyHours saat ve maxDailyDays gün tutulur.
func addUsageDelta(history usageHistory, now time.Time, downloadDelta, uploadDelta int64) usageHistory {
	if downloadDelta == 0 && uploadDelta == 0 {
		return history
	}
	hourKey := now.Format("2006-01-02 15")
	dayKey := now.Format("2006-01-02")
	history.Hourly = bumpBucket(history.Hourly, hourKey, downloadDelta, uploadDelta, 24)
	history.Daily = bumpBucket(history.Daily, dayKey, downloadDelta, uploadDelta, 30)
	return history
}

func bumpBucket(samples []usageSample, key string, downloadDelta, uploadDelta int64, maxEntries int) []usageSample {
	for i := range samples {
		if samples[i].Key == key {
			samples[i].Download = saturatingAdd(samples[i].Download, downloadDelta)
			samples[i].Upload = saturatingAdd(samples[i].Upload, uploadDelta)
			return samples
		}
	}
	samples = append(samples, usageSample{Key: key, Download: downloadDelta, Upload: uploadDelta})
	sort.Slice(samples, func(i, j int) bool { return samples[i].Key < samples[j].Key })
	if len(samples) > maxEntries {
		samples = samples[len(samples)-maxEntries:]
	}
	return samples
}

// globalPeriodKey, ortak kota için geçerli dönem anahtarını ve özel kotanın
// aktif olup olmadığını döndürür.
func globalPeriodKey(ctx context.Context, policy GlobalPolicy, now time.Time) (string, bool, error) {
	switch policy.Period {
	case "total":
		return "total", true, nil
	case "daily":
		return now.Format("2006-01-02"), true, nil
	case "weekly":
		year, week := now.ISOWeek()
		return fmt.Sprintf("%04d-W%02d", year, week), true, nil
	case "monthly":
		return now.Format("2006-01"), true, nil
	case "custom":
		return customQuotaPeriodKey(policy.StartDate, policy.EndDate, now.Format("2006-01-02"))
	}
	return "", false, fmt.Errorf("unsupported global quota period %q", policy.Period)
}

// evaluateGlobalPolicy, tüm istemcilerin toplam kullanımını kaydeder ve ortak
// kotaya göre değerlendirir. Hotspot arayüzü aktifken `/proc/net/dev` sayacı
// esas alınır (böylece bireysel tc kuralı olmayan cihazlar ve IPv6 trafiği de
// sayılır); arayüz sayacı okunamadığında istemci `.state` dosyalarına düşer.
func (e *Engine) evaluateGlobalPolicy(ctx context.Context, hotspotInterface string, profiles []string) {
	previous, hasPrevious := loadGlobalState(e.base)
	now := time.Now()

	var (
		totalDown     int64
		totalUp       int64
		downDelta     int64
		upDelta       int64
		prevIfaceDown int64
		prevIfaceUp   int64
		source        string
		recordHistory bool
	)

	if ifaceDown, ifaceUp, ok := readHotspotNetDev(e.netDevPath, hotspotInterface); ok {
		source = "netdev:" + hotspotInterface
		prevIfaceDown = ifaceDown
		prevIfaceUp = ifaceUp
		if hasPrevious && previous.Source == source {
			downDelta = counterDelta(ifaceDown, previous.PrevIfaceDown)
			upDelta = counterDelta(ifaceUp, previous.PrevIfaceUp)
			totalDown = saturatingAdd(previous.Down, downDelta)
			totalUp = saturatingAdd(previous.Up, upDelta)
			recordHistory = true
		} else if hasPrevious {
			totalDown = previous.Down
			totalUp = previous.Up
		} else {
			totalDown, totalUp = sumProfileStates(profiles)
		}
	} else if hotspotInterface == "" && hasPrevious && strings.HasPrefix(previous.Source, "netdev:") {
		// Hotspot geçici olarak kapandıysa birikmiş toplamı koru ve arayüz
		// yeniden açıldığında 0'dan itibaren fark alabilmek için tabanı sıfırla.
		totalDown = previous.Down
		totalUp = previous.Up
		source = previous.Source
	} else {
		source = "profiles"
		totalDown, totalUp = sumProfileStates(profiles)
		if hasPrevious && (previous.Source == "" || previous.Source == "profiles") {
			downDelta = monotonicDelta(totalDown, previous.Down)
			upDelta = monotonicDelta(totalUp, previous.Up)
			recordHistory = true
		}
	}

	if recordHistory && (downDelta > 0 || upDelta > 0) {
		history := addUsageDelta(loadUsageHistory(e.base), now, downDelta, upDelta)
		if err := writeUsageHistory(e.base, history); err != nil {
			logf("write usage history: %v", err)
		}
	}

	totalUsed := saturatingAdd(totalDown, totalUp)
	next := globalState{
		Down:          totalDown,
		Up:            totalUp,
		PeriodKey:     previous.PeriodKey,
		Exhausted:     previous.Exhausted,
		PeriodBase:    previous.PeriodBase,
		PrevIfaceDown: prevIfaceDown,
		PrevIfaceUp:   prevIfaceUp,
		Source:        source,
	}
	if previousUsed := saturatingAdd(previous.Down, previous.Up); hasPrevious && totalUsed < previousUsed {
		next.PeriodBase = maxInt64(0, next.PeriodBase-(previousUsed-totalUsed))
	}
	defer func() {
		if err := writeGlobalState(e.base, next); err != nil {
			logf("write global state: %v", err)
		}
	}()

	policy := loadGlobalPolicy(e.base)
	if !policy.Enabled || policy.Quota <= 0 {
		e.removeGlobalBlock(ctx)
		next.PeriodKey, next.PeriodBase, next.Exhausted = "", 0, false
		return
	}
	if hotspotInterface == "" || !ifacePattern.MatchString(hotspotInterface) {
		return
	}
	key, active, err := globalPeriodKey(ctx, policy, now)
	if err != nil {
		logf("read global quota period: %v", err)
		return
	}
	if key != next.PeriodKey {
		if policy.Period == "total" {
			next.PeriodBase = 0
		} else {
			next.PeriodBase = totalUsed
		}
		next.PeriodKey = key
	}
	used := maxInt64(0, totalUsed-next.PeriodBase)
	exhausted := active && used >= policy.Quota
	if exhausted && policy.Action == "block" {
		if err := e.installGlobalBlock(ctx, hotspotInterface); err != nil {
			logf("install global quota block: %v", err)
		}
	} else {
		e.removeGlobalBlock(ctx)
	}
	next.Exhausted = exhausted
}

// globalBlockChain, ortak kota engelinin zincir adıdır.
const globalBlockChain = "PR_GLOBAL_QUOTA"

// installGlobalBlock, hotspot arayüzünden geçen IPv4 ve IPv6 yönlendirilmiş
// trafiği (hem yükleme hem indirme yönünde) düşüren ortak kuralı idempotent
// biçimde kurar. Kurallar zaten yerindeyse zincire dokunmaz; böylece her
// döngüde paket sızıntısı veya `-N` çakışması oluşmaz.
func (e *Engine) installGlobalBlock(ctx context.Context, iface string) error {
	inJump := "-A FORWARD -i " + iface + " -j " + globalBlockChain
	outJump := "-A FORWARD -o " + iface + " -j " + globalBlockChain
	dropRule := "-A " + globalBlockChain + " -j DROP"

	for _, tool := range []string{"iptables", "ip6tables"} {
		chainOut, chainErr := e.run(ctx, tool, "-t", "filter", "-S", globalBlockChain)
		if chainErr != nil || !strings.Contains(chainOut, dropRule) {
			_, _ = e.run(ctx, tool, "-t", "filter", "-N", globalBlockChain)
			if _, err := e.run(ctx, tool, "-t", "filter", "-F", globalBlockChain); err != nil {
				if tool == "iptables" {
					return err
				}
				continue
			}
			if _, err := e.run(ctx, tool, "-t", "filter", "-A", globalBlockChain, "-j", "DROP"); err != nil {
				if tool == "iptables" {
					return err
				}
				continue
			}
		}
		forwardOut, _ := e.run(ctx, tool, "-t", "filter", "-S", "FORWARD")
		if !strings.Contains(forwardOut, inJump) {
			if _, err := e.run(ctx, tool, "-t", "filter", "-I", "FORWARD", "-i", iface, "-j", globalBlockChain); err != nil && tool == "iptables" {
				return err
			}
		}
		if !strings.Contains(forwardOut, outJump) {
			if _, err := e.run(ctx, tool, "-t", "filter", "-I", "FORWARD", "-o", iface, "-j", globalBlockChain); err != nil && tool == "iptables" {
				return err
			}
		}
	}
	return nil
}

// removeGlobalBlock, ortak kota engelini kaldırır. Zincir yoksa gereksiz
// alt süreç çağrısı yapmadan çıkar.
func (e *Engine) removeGlobalBlock(ctx context.Context) {
	for _, tool := range []string{"iptables", "ip6tables"} {
		if _, err := e.run(ctx, tool, "-t", "filter", "-S", globalBlockChain); err != nil {
			continue
		}
		output, _ := e.run(ctx, tool, "-t", "filter", "-S", "FORWARD")
		for _, line := range strings.Split(output, "\n") {
			if !strings.Contains(line, "-j "+globalBlockChain) {
				continue
			}
			rule := strings.TrimSpace(strings.Replace(line, "-A FORWARD", "-D FORWARD", 1))
			fields := strings.Fields(rule)
			if len(fields) < 3 {
				continue
			}
			_, _ = e.run(ctx, tool, append([]string{"-t", "filter"}, fields...)...)
		}
		_, _ = e.run(ctx, tool, "-t", "filter", "-F", globalBlockChain)
		_, _ = e.run(ctx, tool, "-t", "filter", "-X", globalBlockChain)
	}
}
