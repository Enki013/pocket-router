package main

import (
	"cmp"
	"context"
	"fmt"
	"math"
	"os"
	"path/filepath"
	"regexp"
	"slices"
	"strconv"
	"strings"
	"time"
)

const (
	healthFastCacheTTL = 3 * time.Second
	healthCellCacheTTL = 5 * time.Second
)

// BatteryHealthInfo holds battery telemetry read from sysfs (or dumpsys battery fallback).
type BatteryHealthInfo struct {
	Available bool    `json:"available"`
	HasLevel  bool    `json:"hasLevel"`
	Level     int     `json:"level"`
	Status    string  `json:"status"` // "charging" | "discharging" | "full" | "not_charging" | "unknown"
	Plugged   string  `json:"plugged,omitempty"`
	Health    string  `json:"health,omitempty"`
	TempC     float64 `json:"tempC,omitempty"`
	HasTemp   bool    `json:"hasTemp"`
	VoltageMv int     `json:"voltageMv,omitempty"`
	CurrentMa int     `json:"currentMa,omitempty"`
}

// ThermalHealthInfo holds normalized device temperature readings and severity status.
type ThermalHealthInfo struct {
	Available    bool    `json:"available"`
	BatteryTempC float64 `json:"batteryTempC,omitempty"`
	HasBattery   bool    `json:"hasBattery"`
	CpuTempC     float64 `json:"cpuTempC,omitempty"`
	HasCpu       bool    `json:"hasCpu"`
	MaxTempC     float64 `json:"maxTempC,omitempty"`
	MaxZone      string  `json:"maxZone,omitempty"`
	Status       string  `json:"status"` // "normal" | "warm" | "hot" | "critical"
}

// CellularHealthInfo holds active cellular radio, signal strength, and band telemetry.
type CellularHealthInfo struct {
	Available     bool     `json:"available"`
	Operator      string   `json:"operator,omitempty"`
	NetworkType   string   `json:"networkType,omitempty"`
	RawTech       string   `json:"rawTech,omitempty"`
	DataConnected bool     `json:"dataConnected"`
	Roaming       bool     `json:"roaming"`
	Level         int      `json:"level"`
	RsrpDbm       int      `json:"rsrpDbm,omitempty"`
	HasRsrp       bool     `json:"hasRsrp"`
	RsrqDb        int      `json:"rsrqDb,omitempty"`
	HasRsrq       bool     `json:"hasRsrq"`
	SinrDb        int      `json:"sinrDb,omitempty"`
	HasSinr       bool     `json:"hasSinr"`
	RssiDbm       int      `json:"rssiDbm,omitempty"`
	HasRssi       bool     `json:"hasRssi"`
	Band          string   `json:"band,omitempty"`
	Bands         []string `json:"bands,omitempty"`
	BandwidthMhz  int      `json:"bandwidthMhz,omitempty"`
	ChannelNumber int      `json:"channelNumber,omitempty"`
	CarrierAgg    bool     `json:"carrierAgg"`
	SignalQuality string   `json:"signalQuality,omitempty"` // "excellent" | "good" | "fair" | "poor"
}

// DeviceHealthSnapshot aggregates battery, thermal, uptime, and cellular health telemetry.
type DeviceHealthSnapshot struct {
	OK                bool               `json:"ok"`
	CollectedAtMillis int64              `json:"collectedAtMillis"`
	UptimeSeconds     int64              `json:"uptimeSeconds,omitempty"`
	Battery           BatteryHealthInfo  `json:"battery"`
	Thermal           ThermalHealthInfo  `json:"thermal"`
	Cellular          CellularHealthInfo `json:"cellular"`
}

func cloneDeviceHealth(s DeviceHealthSnapshot) DeviceHealthSnapshot {
	if s.Cellular.Bands != nil {
		s.Cellular.Bands = slices.Clone(s.Cellular.Bands)
	}
	return s
}

// ReadDeviceHealth collects cached battery, thermal, uptime, and cellular telemetry.
func (e *Engine) ReadDeviceHealth(ctx context.Context) DeviceHealthSnapshot {
	psPath := cmp.Or(e.powerSupplyPath, "/sys/class/power_supply")
	thPath := cmp.Or(e.thermalPath, "/sys/class/thermal")
	upPath := cmp.Or(e.uptimePath, "/proc/uptime")

	e.healthMu.Lock()
	needFast := e.healthFastAt.IsZero() || time.Since(e.healthFastAt) >= healthFastCacheTTL
	needCell := e.healthCellAt.IsZero() || time.Since(e.healthCellAt) >= healthCellCacheTTL
	cached := cloneDeviceHealth(e.healthCache)
	e.healthMu.Unlock()

	if !needFast && !needCell {
		return cached
	}

	if needFast {
		bat := readBatteryHealthSysfs(psPath)
		if (!bat.Available || !bat.HasLevel) && e.runner != nil {
			fctx, cancel := context.WithTimeout(ctx, 2*time.Second)
			if out, err := e.runner.Run(fctx, "dumpsys", "battery"); err == nil {
				dumpBat := parseDumpsysBattery(out)
				if !bat.Available {
					bat = dumpBat
				} else {
					if !bat.HasLevel && dumpBat.HasLevel {
						bat.Level = dumpBat.Level
						bat.HasLevel = true
					}
					if bat.Status == "unknown" && dumpBat.Status != "unknown" {
						bat.Status = dumpBat.Status
					}
					bat.CurrentMa = normalizeBatteryCurrentMa(bat.CurrentMa, bat.Status)
					if !bat.HasTemp && dumpBat.HasTemp {
						bat.TempC = dumpBat.TempC
						bat.HasTemp = true
					}
					if bat.VoltageMv == 0 && dumpBat.VoltageMv > 0 {
						bat.VoltageMv = dumpBat.VoltageMv
					}
					if bat.Plugged == "" && dumpBat.Plugged != "" {
						bat.Plugged = dumpBat.Plugged
					}
					if bat.Health == "" && dumpBat.Health != "" {
						bat.Health = dumpBat.Health
					}
				}
			}
			cancel()
		}
		th := readThermalHealthSysfs(thPath, bat)
		up := readUptimeSeconds(upPath)

		e.healthMu.Lock()
		e.healthCache.OK = true
		e.healthCache.CollectedAtMillis = time.Now().UnixMilli()
		e.healthCache.UptimeSeconds = up
		e.healthCache.Battery = bat
		e.healthCache.Thermal = th
		e.healthFastAt = time.Now()
		cached = cloneDeviceHealth(e.healthCache)
		e.healthMu.Unlock()
	}

	if needCell && e.runner != nil {
		e.healthCellMu.Lock()
		e.healthMu.Lock()
		stillNeedCell := e.healthCellAt.IsZero() || time.Since(e.healthCellAt) >= healthCellCacheTTL
		e.healthMu.Unlock()

		if stillNeedCell {
			cctx, cancel := context.WithTimeout(ctx, 2*time.Second)
			out, err := e.runner.Run(cctx, "dumpsys", "telephony.registry")
			cancel()
			var cell CellularHealthInfo
			if err == nil {
				cell = parseTelephonyRegistry(out)
			}
			e.healthMu.Lock()
			e.healthCache.OK = true
			e.healthCache.CollectedAtMillis = time.Now().UnixMilli()
			e.healthCache.Cellular = cell
			e.healthCellAt = time.Now()
			cached = cloneDeviceHealth(e.healthCache)
			e.healthMu.Unlock()
		} else {
			e.healthMu.Lock()
			cached = cloneDeviceHealth(e.healthCache)
			e.healthMu.Unlock()
		}
		e.healthCellMu.Unlock()
	}

	return cached
}

func readTrimmedFile(path string) (string, bool) {
	b, err := os.ReadFile(path)
	if err != nil {
		return "", false
	}
	return strings.TrimSpace(string(b)), true
}

func round1(v float64) float64 {
	return math.Round(v*10) / 10
}

func normalizeSysfsTempC(raw float64) (float64, bool) {
	c := raw
	if math.Abs(raw) >= 1000 {
		c = raw / 1000.0
	} else if math.Abs(raw) >= 100 {
		c = raw / 10.0
	}
	if c < -20 || c > 130 {
		return 0, false
	}
	return round1(c), true
}

func normalizeBatteryTempC(raw float64) (float64, bool) {
	c := raw / 10.0
	if math.Abs(raw) >= 10000 {
		c = raw / 1000.0
	}
	c = round1(c)
	if math.IsNaN(c) || math.IsInf(c, 0) || c < -20 || c > 120 {
		return 0, false
	}
	return c, true
}

func normalizeBatteryStatus(raw string) string {
	switch strings.ToLower(strings.TrimSpace(raw)) {
	case "charging", "2":
		return "charging"
	case "discharging", "3":
		return "discharging"
	case "not charging", "not_charging", "4":
		return "not_charging"
	case "full", "5":
		return "full"
	default:
		return "unknown"
	}
}

// normalizeBatteryCurrentMa aligns OEM sign conventions: positive = charging, negative = discharging.
func normalizeBatteryCurrentMa(currentMa int, status string) int {
	if status == "charging" && currentMa < 0 {
		return -currentMa
	}
	if status == "discharging" && currentMa > 0 {
		return -currentMa
	}
	return currentMa
}

func detectPluggedFromSysfs(powerSupplyDir string) string {
	check := func(name string) bool {
		v, ok := readTrimmedFile(filepath.Join(powerSupplyDir, name, "online"))
		return ok && v == "1"
	}
	switch {
	case check("ac") || check("mains") || check("dc"):
		return "ac"
	case check("usb"):
		return "usb"
	case check("wireless"):
		return "wireless"
	default:
		return "none"
	}
}

func readBatteryHealthSysfs(powerSupplyDir string) BatteryHealthInfo {
	var batDir string
	candidate := filepath.Join(powerSupplyDir, "battery")
	if info, err := os.Stat(candidate); err == nil && info.IsDir() {
		batDir = candidate
	} else if entries, err := os.ReadDir(powerSupplyDir); err == nil {
		for _, ent := range entries {
			if !ent.IsDir() && ent.Type()&os.ModeSymlink == 0 {
				continue
			}
			d := filepath.Join(powerSupplyDir, ent.Name())
			if t, ok := readTrimmedFile(filepath.Join(d, "type")); ok && strings.EqualFold(t, "Battery") {
				batDir = d
				break
			}
		}
	}
	if batDir == "" {
		return BatteryHealthInfo{Status: "unknown"}
	}

	var out BatteryHealthInfo
	out.Status = "unknown"
	if capStr, ok := readTrimmedFile(filepath.Join(batDir, "capacity")); ok {
		if n, err := strconv.Atoi(capStr); err == nil && n >= 0 && n <= 100 {
			out.Level = n
			out.HasLevel = true
			out.Available = true
		}
	}
	if st, ok := readTrimmedFile(filepath.Join(batDir, "status")); ok {
		out.Status = normalizeBatteryStatus(st)
		out.Available = true
	}
	if h, ok := readTrimmedFile(filepath.Join(batDir, "health")); ok {
		out.Health = strings.ToLower(strings.TrimSpace(h))
	}
	if tempStr, ok := readTrimmedFile(filepath.Join(batDir, "temp")); ok {
		if raw, err := strconv.ParseFloat(tempStr, 64); err == nil {
			if c, valid := normalizeBatteryTempC(raw); valid && c > 0 && c <= 120 {
				out.TempC = c
				out.HasTemp = true
				out.Available = true
			}
		}
	}
	if vStr, ok := readTrimmedFile(filepath.Join(batDir, "voltage_now")); ok {
		if raw, err := strconv.ParseInt(vStr, 10, 64); err == nil && raw > 0 {
			if raw >= 100000 {
				out.VoltageMv = int(raw / 1000)
			} else {
				out.VoltageMv = int(raw)
			}
		}
	}
	if cStr, ok := readTrimmedFile(filepath.Join(batDir, "current_now")); ok {
		if raw, err := strconv.ParseInt(cStr, 10, 64); err == nil {
			if raw >= 10000 || raw <= -10000 {
				out.CurrentMa = int(raw / 1000)
			} else {
				out.CurrentMa = int(raw)
			}
			out.CurrentMa = normalizeBatteryCurrentMa(out.CurrentMa, out.Status)
		}
	}
	if out.Available {
		out.Plugged = detectPluggedFromSysfs(powerSupplyDir)
	}
	return out
}

func parseDumpsysBattery(out string) BatteryHealthInfo {
	var info BatteryHealthInfo
	info.Status = "unknown"
	var ac, usb, wireless bool
	for _, line := range strings.Split(out, "\n") {
		k, v, ok := strings.Cut(strings.TrimSpace(line), ":")
		if !ok {
			continue
		}
		k = strings.ToLower(strings.TrimSpace(k))
		v = strings.TrimSpace(v)
		switch k {
		case "level":
			if n, err := strconv.Atoi(v); err == nil && n >= 0 && n <= 100 {
				info.Level = n
				info.HasLevel = true
				info.Available = true
			}
		case "status":
			info.Status = normalizeBatteryStatus(v)
			info.Available = true
		case "temperature":
			if raw, err := strconv.ParseFloat(v, 64); err == nil {
				if c, valid := normalizeBatteryTempC(raw); valid && c > 0 && c <= 120 {
					info.TempC = c
					info.HasTemp = true
					info.Available = true
				}
			}
		case "voltage":
			if n, err := strconv.Atoi(v); err == nil && n > 0 {
				info.VoltageMv = n
			}
		case "ac powered":
			ac = strings.EqualFold(v, "true")
		case "usb powered":
			usb = strings.EqualFold(v, "true")
		case "wireless powered":
			wireless = strings.EqualFold(v, "true")
		case "health":
			switch v {
			case "2":
				info.Health = "good"
			case "3":
				info.Health = "overheat"
			case "4":
				info.Health = "dead"
			case "5":
				info.Health = "over voltage"
			case "7":
				info.Health = "cold"
			}
		}
	}
	if info.Available {
		switch {
		case ac:
			info.Plugged = "ac"
		case usb:
			info.Plugged = "usb"
		case wireless:
			info.Plugged = "wireless"
		default:
			info.Plugged = "none"
		}
	}
	return info
}

func isBatteryZoneType(t string) bool {
	return t == "battery" || t == "bms" || t == "batt_therm" || t == "battery_temp" || strings.HasPrefix(t, "batt-")
}

func isCPUZoneType(t string) bool {
	excluded := []string{"gpu", "apu", "charger", "chg", "bms", "batt", "camera", "flash", "wifi", "wlan", "modem", "pa", "usb", "pmic"}
	for _, ex := range excluded {
		if strings.Contains(t, ex) {
			return false
		}
	}
	included := []string{"cpu", "cpuss", "soc", "tsens", "big", "mid", "little", "cluster", "core", "ap_ntc"}
	for _, inc := range included {
		if strings.Contains(t, inc) {
			return true
		}
	}
	return false
}

func readThermalHealthSysfs(thermalDir string, bat BatteryHealthInfo) ThermalHealthInfo {
	th := ThermalHealthInfo{Status: "normal"}
	if bat.HasTemp && bat.TempC > 0 {
		th.BatteryTempC = bat.TempC
		th.HasBattery = true
		th.Available = true
	}

	if entries, err := os.ReadDir(thermalDir); err == nil {
		for _, ent := range entries {
			name := ent.Name()
			if !strings.HasPrefix(name, "thermal_zone") {
				continue
			}
			zDir := filepath.Join(thermalDir, name)
			zTypeRaw, ok := readTrimmedFile(filepath.Join(zDir, "type"))
			if !ok {
				continue
			}
			zTempRaw, ok := readTrimmedFile(filepath.Join(zDir, "temp"))
			if !ok {
				continue
			}
			val, err := strconv.ParseFloat(zTempRaw, 64)
			if err != nil {
				continue
			}
			c, valid := normalizeSysfsTempC(val)
			if !valid || c <= 0 || c > 130.0 {
				continue
			}
			zType := strings.ToLower(strings.TrimSpace(zTypeRaw))
			th.Available = true
			if c > th.MaxTempC {
				th.MaxTempC = c
				th.MaxZone = zTypeRaw
			}
			if !th.HasBattery && isBatteryZoneType(zType) {
				th.BatteryTempC = c
				th.HasBattery = true
			}
			if isCPUZoneType(zType) && (!th.HasCpu || c > th.CpuTempC) {
				th.CpuTempC = c
				th.HasCpu = true
			}
		}
	}

	if th.HasBattery && th.BatteryTempC > th.MaxTempC {
		th.MaxTempC = th.BatteryTempC
		th.MaxZone = "battery"
	}

	switch {
	case (th.HasBattery && th.BatteryTempC >= 46) || (th.HasCpu && th.CpuTempC >= 80):
		th.Status = "critical"
	case (th.HasBattery && th.BatteryTempC >= 42) || (th.HasCpu && th.CpuTempC >= 70):
		th.Status = "hot"
	case (th.HasBattery && th.BatteryTempC >= 38) || (th.HasCpu && th.CpuTempC >= 58):
		th.Status = "warm"
	default:
		th.Status = "normal"
	}
	return th
}

func readUptimeSeconds(uptimePath string) int64 {
	raw, ok := readTrimmedFile(uptimePath)
	if !ok {
		return 0
	}
	first, _, _ := strings.Cut(raw, " ")
	v, err := strconv.ParseFloat(first, 64)
	if err != nil || v < 0 {
		return 0
	}
	return int64(v)
}

var (
	reDefaultPhoneID   = regexp.MustCompile(`mDefaultPhoneId=(-?\d+)`)
	rePhoneIDHeader    = regexp.MustCompile(`^\s*Phone Id=(-?\d+)\s*$`)
	reVoiceRegState    = regexp.MustCompile(`mVoiceRegState=(\d+)`)
	reDataRegState     = regexp.MustCompile(`mDataRegState=(\d+)`)
	reOperatorLong     = regexp.MustCompile(`mOperatorAlphaLong=([^,\}\n]+)`)
	reOperatorShort    = regexp.MustCompile(`mOperatorAlphaShort=([^,\}\n]+)`)
	reRilDataTech      = regexp.MustCompile(`getRilDataRadioTechnology=\d+\(([^)]+)\)`)
	reCarrierAgg       = regexp.MustCompile(`isUsingCarrierAggregation=(true|false)`)
	reChannelNumber    = regexp.MustCompile(`mChannelNumber=(-?\d+)`)
	reCellBandwidths   = regexp.MustCompile(`mCellBandwidths=\[([^\]]*)\]`)
	reRoamingReg       = regexp.MustCompile(`roamingType=([A-Z_]+)`)
	reDataConnState    = regexp.MustCompile(`mDataConnectionState=(-?\d+)`)
	reDisplayNetwork   = regexp.MustCompile(`TelephonyDisplayInfo\s*\{([^}]+)\}`)
	reNRSignal         = regexp.MustCompile(`mNr=CellSignalStrengthNr:\s*([^,\}]+)`)
	reLTESignal        = regexp.MustCompile(`mLte=CellSignalStrengthLte:\s*([^,\}]+)`)
	reWCDMASignal      = regexp.MustCompile(`mWcdma=CellSignalStrengthWcdma:\s*([^,\}]+)`)
	reGSMSignal        = regexp.MustCompile(`mGsm=CellSignalStrengthGsm:\s*([^,\}]+)`)
	reCDMASignal       = regexp.MustCompile(`mCdma=CellSignalStrengthCdma:\s*([^,\}]+)`)
	reSignalKV         = regexp.MustCompile(`([a-zA-Z]+)\s*=\s*(-?\d+)`)
	rePhysChannelBlock = regexp.MustCompile(`\{[^{}]*mConnectionStatus=[^}]*\}`)
	rePhysStatus       = regexp.MustCompile(`mConnectionStatus=([A-Za-z]+)`)
	rePhysBand         = regexp.MustCompile(`mBand=(\d+)`)
	rePhysNetType      = regexp.MustCompile(`mNetworkType=([A-Z0-9_]+)`)
	rePhysBwKhz        = regexp.MustCompile(`mCellBandwidthDownlinkKhz=(\d+)`)
)

func parseValidSignalInt(v string, minVal, maxVal int) (int, bool) {
	n, err := strconv.Atoi(v)
	if err != nil || n == 2147483647 || n == -2147483647 || n < minVal || n > maxVal {
		return 0, false
	}
	return n, true
}

func parseSignalKVMap(segment string) map[string]string {
	out := make(map[string]string)
	for _, m := range reSignalKV.FindAllStringSubmatch(segment, -1) {
		out[strings.ToLower(m[1])] = m[2]
	}
	return out
}

func earfcnToLTEBand(earfcn int) string {
	switch {
	case earfcn >= 0 && earfcn <= 599:
		return "B1"
	case earfcn >= 600 && earfcn <= 1199:
		return "B2"
	case earfcn >= 1200 && earfcn <= 1949:
		return "B3"
	case earfcn >= 1950 && earfcn <= 2399:
		return "B4"
	case earfcn >= 2400 && earfcn <= 2649:
		return "B5"
	case earfcn >= 2750 && earfcn <= 3449:
		return "B7"
	case earfcn >= 3450 && earfcn <= 3799:
		return "B8"
	case earfcn >= 5010 && earfcn <= 5179:
		return "B12"
	case earfcn >= 5180 && earfcn <= 5279:
		return "B13"
	case earfcn >= 6150 && earfcn <= 6449:
		return "B20"
	case earfcn >= 9210 && earfcn <= 9659:
		return "B28"
	case earfcn >= 37750 && earfcn <= 38249:
		return "B38"
	case earfcn >= 38650 && earfcn <= 39649:
		return "B40"
	case earfcn >= 39650 && earfcn <= 41589:
		return "B41"
	case earfcn >= 41590 && earfcn <= 43589:
		return "B42"
	default:
		return ""
	}
}

func mapCellularNetworkType(rawTech, overrideNet string, carrierAgg bool) string {
	ov := strings.ToUpper(strings.TrimSpace(overrideNet))
	rt := strings.ToUpper(strings.TrimSpace(rawTech))
	switch ov {
	case "NR_ADVANCED":
		return "5G+"
	case "NR_NSA", "NR_NSA_MMWAVE":
		return "5G NSA"
	case "LTE_CA":
		return "LTE+"
	}
	switch {
	case rt == "NR":
		return "5G SA"
	case strings.Contains(rt, "LTE"):
		if carrierAgg {
			return "LTE+"
		}
		return "LTE"
	case strings.Contains(rt, "HSPA") || strings.Contains(rt, "UMTS") || strings.Contains(rt, "EVDO") || strings.Contains(rt, "TD_SCDMA"):
		return "3G"
	case strings.Contains(rt, "GSM") || strings.Contains(rt, "EDGE") || strings.Contains(rt, "GPRS") || strings.Contains(rt, "1XRTT"):
		return "2G"
	default:
		return rawTech
	}
}

func scoreRsrp(dbm int) int {
	switch {
	case dbm >= -85:
		return 4
	case dbm >= -98:
		return 3
	case dbm >= -110:
		return 2
	default:
		return 1
	}
}

func scoreRssi(dbm int) int {
	switch {
	case dbm >= -65:
		return 4
	case dbm >= -75:
		return 3
	case dbm >= -85:
		return 2
	default:
		return 1
	}
}

func scoreSinr(db int) int {
	switch {
	case db >= 15:
		return 4
	case db >= 7:
		return 3
	case db >= 0:
		return 2
	default:
		return 1
	}
}

func scoreRsrq(db int) int {
	switch {
	case db >= -10:
		return 4
	case db >= -15:
		return 3
	case db >= -19:
		return 2
	default:
		return 1
	}
}

func mapSignalQuality(cell CellularHealthInfo) string {
	var scores []int
	if cell.HasRsrp {
		scores = append(scores, scoreRsrp(cell.RsrpDbm))
	} else if cell.HasRssi {
		scores = append(scores, scoreRssi(cell.RssiDbm))
	}
	if cell.HasSinr {
		scores = append(scores, scoreSinr(cell.SinrDb))
	}
	if cell.HasRsrq {
		scores = append(scores, scoreRsrq(cell.RsrqDb))
	}

	tier := cell.Level
	if len(scores) > 0 {
		sum := 0
		for _, s := range scores {
			sum += s
		}
		tier = (sum*2 + len(scores)) / (2 * len(scores))
		worst := slices.Min(scores)
		if worst == 1 {
			tier = min(tier, 2)
		} else if worst == 2 {
			tier = min(tier, 3)
		}
	}

	switch tier {
	case 4:
		return "excellent"
	case 3:
		return "good"
	case 2:
		return "fair"
	case 1:
		return "poor"
	default:
		return ""
	}
}

func parsePhoneSlotBlock(block string) (CellularHealthInfo, int) {
	var cell CellularHealthInfo
	var inService bool
	var overrideNet string
	var physBwMhz int
	var sumBwMhz int

	for _, line := range strings.Split(block, "\n") {
		trim := strings.TrimSpace(line)
		switch {
		case strings.HasPrefix(trim, "mServiceState="):
			if m := reVoiceRegState.FindStringSubmatch(trim); m != nil && m[1] == "0" {
				inService = true
			}
			if m := reDataRegState.FindStringSubmatch(trim); m != nil && m[1] == "0" {
				inService = true
			}
			if m := reOperatorLong.FindStringSubmatch(trim); m != nil {
				if op := strings.TrimSpace(m[1]); op != "" && !strings.EqualFold(op, "null") {
					cell.Operator = op
				}
			}
			if cell.Operator == "" {
				if m := reOperatorShort.FindStringSubmatch(trim); m != nil {
					if op := strings.TrimSpace(m[1]); op != "" && !strings.EqualFold(op, "null") {
						cell.Operator = op
					}
				}
			}
			if m := reRilDataTech.FindStringSubmatch(trim); m != nil {
				if t := strings.TrimSpace(m[1]); t != "" && !strings.EqualFold(t, "Unknown") {
					cell.RawTech = t
				}
			}
			if m := reCarrierAgg.FindStringSubmatch(trim); m != nil {
				cell.CarrierAgg = m[1] == "true"
			}
			if m := reChannelNumber.FindStringSubmatch(trim); m != nil {
				if ch, err := strconv.Atoi(m[1]); err == nil && ch >= 0 && ch != 2147483647 {
					cell.ChannelNumber = ch
				}
			}
			if m := reCellBandwidths.FindStringSubmatch(trim); m != nil && strings.TrimSpace(m[1]) != "" {
				totalKhz := 0
				for _, part := range strings.Split(m[1], ",") {
					if khz, err := strconv.Atoi(strings.TrimSpace(part)); err == nil && khz > 0 && khz < 1000000 {
						totalKhz += khz
					}
				}
				if totalKhz > 0 {
					sumBwMhz = totalKhz / 1000
				}
			}
			if m := reRoamingReg.FindStringSubmatch(trim); m != nil && m[1] != "NOT_ROAMING" && m[1] != "UNKNOWN" {
				cell.Roaming = true
			}

		case strings.HasPrefix(trim, "mDataConnectionState="):
			if m := reDataConnState.FindStringSubmatch(trim); m != nil && m[1] == "2" {
				cell.DataConnected = true
			}

		case strings.HasPrefix(trim, "mTelephonyDisplayInfo="):
			if m := reDisplayNetwork.FindStringSubmatch(trim); m != nil {
				for _, tok := range strings.Split(m[1], ",") {
					k, v, ok := strings.Cut(strings.TrimSpace(tok), "=")
					if !ok {
						continue
					}
					switch strings.TrimSpace(k) {
					case "network":
						if cell.RawTech == "" && v != "" && !strings.EqualFold(v, "UNKNOWN") {
							cell.RawTech = v
						}
					case "overrideNetwork":
						if v != "" && !strings.EqualFold(v, "NONE") && !strings.EqualFold(v, "UNKNOWN") {
							overrideNet = v
						}
					case "isRoaming":
						if strings.EqualFold(v, "true") {
							cell.Roaming = true
						}
					}
				}
			}

		case strings.HasPrefix(trim, "mSignalStrength="):
			if m := reNRSignal.FindStringSubmatch(trim); m != nil {
				kv := parseSignalKVMap(m[1])
				if v, ok := parseValidSignalInt(kv["ssrsrp"], -156, -30); ok {
					cell.RsrpDbm = v
					cell.HasRsrp = true
				}
				if v, ok := parseValidSignalInt(kv["ssrsrq"], -43, 20); ok {
					cell.RsrqDb = v
					cell.HasRsrq = true
				}
				if v, ok := parseValidSignalInt(kv["sssinr"], -30, 50); ok {
					cell.SinrDb = v
					cell.HasSinr = true
				}
				if v, ok := parseValidSignalInt(kv["level"], 1, 4); ok && v > cell.Level {
					cell.Level = v
				}
			}
			if !cell.HasRsrp {
				if m := reLTESignal.FindStringSubmatch(trim); m != nil {
					kv := parseSignalKVMap(m[1])
					if v, ok := parseValidSignalInt(kv["rsrp"], -156, -30); ok {
						cell.RsrpDbm = v
						cell.HasRsrp = true
					}
					if v, ok := parseValidSignalInt(kv["rsrq"], -43, 20); ok {
						cell.RsrqDb = v
						cell.HasRsrq = true
					}
					if rawSnr, ok := kv["rssnr"]; ok {
						if n, err := strconv.Atoi(rawSnr); err == nil && n != 2147483647 && n != -2147483647 {
							if (n > 50 || n < -50) && n >= -500 && n <= 500 {
								n = int(math.Round(float64(n) / 10.0))
							}
							if n >= -30 && n <= 50 {
								cell.SinrDb = n
								cell.HasSinr = true
							}
						}
					}
					if v, ok := parseValidSignalInt(kv["rssi"], -140, -20); ok {
						cell.RssiDbm = v
						cell.HasRssi = true
					}
					if v, ok := parseValidSignalInt(kv["level"], 1, 4); ok && v > cell.Level {
						cell.Level = v
					}
				}
			}
			if !cell.HasRsrp && !cell.HasRssi {
				for _, re := range []*regexp.Regexp{reWCDMASignal, reGSMSignal, reCDMASignal} {
					m := re.FindStringSubmatch(trim)
					if m == nil {
						continue
					}
					kv := parseSignalKVMap(m[1])
					for _, key := range []string{"rssi", "dbm"} {
						if v, ok := parseValidSignalInt(kv[key], -140, -20); ok {
							cell.RssiDbm = v
							cell.HasRssi = true
							break
						}
					}
					if v, ok := parseValidSignalInt(kv["level"], 1, 4); ok && v > cell.Level {
						cell.Level = v
					}
					if cell.HasRssi || cell.Level > 0 {
						break
					}
				}
			}

		case strings.HasPrefix(trim, "mPhysicalChannelConfigs="):
			var primaryBands []string
			var secondaryBands []string
			for _, cfg := range rePhysChannelBlock.FindAllString(trim, -1) {
				status := ""
				if m := rePhysStatus.FindStringSubmatch(cfg); m != nil {
					status = m[1]
				}
				netType := ""
				if m := rePhysNetType.FindStringSubmatch(cfg); m != nil {
					netType = m[1]
				}
				if m := rePhysBand.FindStringSubmatch(cfg); m != nil {
					if bNum, err := strconv.Atoi(m[1]); err == nil && bNum > 0 && bNum < 300 {
						prefix := "B"
						if strings.HasPrefix(netType, "NR") {
							prefix = "n"
						}
						label := fmt.Sprintf("%s%d", prefix, bNum)
						if status == "PrimaryServing" {
							if !slices.Contains(primaryBands, label) {
								primaryBands = append(primaryBands, label)
							}
						} else {
							if !slices.Contains(secondaryBands, label) {
								secondaryBands = append(secondaryBands, label)
							}
						}
					}
				}
				if m := rePhysBwKhz.FindStringSubmatch(cfg); m != nil {
					if khz, err := strconv.Atoi(m[1]); err == nil && khz > 0 && khz < 1000000 {
						physBwMhz += khz / 1000
					}
				}
			}
			for _, b := range primaryBands {
				if !slices.Contains(cell.Bands, b) {
					cell.Bands = append(cell.Bands, b)
				}
			}
			for _, b := range secondaryBands {
				if !slices.Contains(cell.Bands, b) {
					cell.Bands = append(cell.Bands, b)
				}
			}
		}
	}

	if len(cell.Bands) > 0 {
		cell.Band = cell.Bands[0]
	} else if cell.ChannelNumber > 0 && (cell.RawTech == "" || strings.Contains(strings.ToUpper(cell.RawTech), "LTE")) {
		if b := earfcnToLTEBand(cell.ChannelNumber); b != "" {
			cell.Band = b
			cell.Bands = []string{b}
		}
	}
	cell.BandwidthMhz = max(physBwMhz, sumBwMhz)
	cell.NetworkType = mapCellularNetworkType(cell.RawTech, overrideNet, cell.CarrierAgg)

	hasValidSignal := cell.HasRsrp || cell.HasRssi || cell.Level > 0
	cell.SignalQuality = mapSignalQuality(cell)
	cell.Available = inService || cell.DataConnected || hasValidSignal || cell.Operator != ""

	score := 0
	if cell.DataConnected {
		score += 100
	}
	if inService {
		score += 50
	}
	if hasValidSignal {
		score += 20
	}
	return cell, score
}

func parseTelephonyRegistry(out string) CellularHealthInfo {
	var liveLines []string
	for _, line := range strings.Split(out, "\n") {
		trim := strings.TrimSpace(line)
		low := strings.ToLower(trim)
		if strings.HasPrefix(low, "local logs:") || strings.HasPrefix(low, "registrations:") {
			break
		}
		liveLines = append(liveLines, line)
	}
	if len(liveLines) == 0 {
		return CellularHealthInfo{}
	}
	live := strings.Join(liveLines, "\n")

	defaultPhoneID := -1
	if m := reDefaultPhoneID.FindStringSubmatch(live); m != nil {
		if n, err := strconv.Atoi(m[1]); err == nil {
			defaultPhoneID = n
		}
	}

	type slot struct {
		id    int
		lines []string
	}
	var slots []slot
	curIdx := -1
	for _, line := range liveLines {
		if m := rePhoneIDHeader.FindStringSubmatch(line); m != nil {
			id, _ := strconv.Atoi(m[1])
			slots = append(slots, slot{id: id})
			curIdx = len(slots) - 1
			continue
		}
		if curIdx >= 0 {
			slots[curIdx].lines = append(slots[curIdx].lines, line)
		}
	}
	if len(slots) == 0 {
		cell, _ := parsePhoneSlotBlock(live)
		return cell
	}

	var best CellularHealthInfo
	bestScore := -1
	for _, s := range slots {
		cell, score := parsePhoneSlotBlock(strings.Join(s.lines, "\n"))
		if s.id == defaultPhoneID && defaultPhoneID >= 0 {
			score += 10
		}
		if !cell.Available {
			continue
		}
		if score > bestScore {
			bestScore = score
			best = cell
		}
	}
	return best
}
