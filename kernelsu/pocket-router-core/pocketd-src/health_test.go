package main

import (
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
)

func writeHealthFile(t *testing.T, path, content string) {
	t.Helper()
	if err := os.MkdirAll(filepath.Dir(path), 0755); err != nil {
		t.Fatalf("mkdir %s: %v", path, err)
	}
	if err := os.WriteFile(path, []byte(content), 0644); err != nil {
		t.Fatalf("write %s: %v", path, err)
	}
}

func TestHealthBatteryAndThermalSysfs(t *testing.T) {
	root := t.TempDir()
	ps := filepath.Join(root, "power_supply")
	th := filepath.Join(root, "thermal")
	up := filepath.Join(root, "uptime")

	writeHealthFile(t, filepath.Join(ps, "battery", "capacity"), "93\n")
	writeHealthFile(t, filepath.Join(ps, "battery", "status"), "Charging\n")
	writeHealthFile(t, filepath.Join(ps, "battery", "temp"), "351\n")
	writeHealthFile(t, filepath.Join(ps, "battery", "voltage_now"), "4377000\n")
	writeHealthFile(t, filepath.Join(ps, "battery", "current_now"), "-366000\n")
	writeHealthFile(t, filepath.Join(ps, "battery", "health"), "Good\n")
	writeHealthFile(t, filepath.Join(ps, "usb", "online"), "1\n")

	writeHealthFile(t, filepath.Join(th, "thermal_zone0", "type"), "bms\n")
	writeHealthFile(t, filepath.Join(th, "thermal_zone0", "temp"), "35100\n")
	writeHealthFile(t, filepath.Join(th, "thermal_zone1", "type"), "cpu-little-core0\n")
	writeHealthFile(t, filepath.Join(th, "thermal_zone1", "temp"), "46224\n")
	writeHealthFile(t, filepath.Join(th, "thermal_zone2", "type"), "apu-a0\n")
	writeHealthFile(t, filepath.Join(th, "thermal_zone2", "temp"), "-274000\n")
	writeHealthFile(t, filepath.Join(th, "thermal_zone3", "type"), "mtk-slave-charger\n")
	writeHealthFile(t, filepath.Join(th, "thermal_zone3", "temp"), "0\n")
	writeHealthFile(t, up, "12345.67 98765.43\n")

	bat := readBatteryHealthSysfs(ps)
	if !bat.Available || bat.Level != 93 || bat.Status != "charging" || bat.Plugged != "usb" {
		t.Fatalf("unexpected battery: %+v", bat)
	}
	if !bat.HasTemp || bat.TempC != 35.1 || bat.VoltageMv != 4377 || bat.CurrentMa != 366 {
		t.Fatalf("unexpected battery metrics: %+v", bat)
	}

	psDis := filepath.Join(root, "power_supply_dis")
	writeHealthFile(t, filepath.Join(psDis, "battery", "capacity"), "72\n")
	writeHealthFile(t, filepath.Join(psDis, "battery", "status"), "Discharging\n")
	writeHealthFile(t, filepath.Join(psDis, "battery", "current_now"), "420000\n")
	batDis := readBatteryHealthSysfs(psDis)
	if batDis.Status != "discharging" || batDis.CurrentMa != -420 {
		t.Fatalf("expected discharging current -420 mA, got %+v", batDis)
	}

	thermal := readThermalHealthSysfs(th, bat)
	if !thermal.Available || !thermal.HasBattery || thermal.BatteryTempC != 35.1 {
		t.Fatalf("unexpected thermal battery: %+v", thermal)
	}
	if !thermal.HasCpu || thermal.CpuTempC != 46.2 || thermal.Status != "normal" {
		t.Fatalf("unexpected thermal cpu/status: %+v", thermal)
	}
	if got := readUptimeSeconds(up); got != 12345 {
		t.Fatalf("expected uptime 12345, got %d", got)
	}

	cases := []struct {
		name    string
		batTemp float64
		cpuTemp string
		want    string
	}{
		{"warm_cpu", 35.0, "59000", "warm"},
		{"warm_bat", 38.5, "45000", "warm"},
		{"hot_cpu", 35.0, "71000", "hot"},
		{"hot_bat", 42.5, "50000", "hot"},
		{"critical_cpu", 35.0, "82000", "critical"},
		{"critical_bat", 46.5, "50000", "critical"},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			tz := t.TempDir()
			writeHealthFile(t, filepath.Join(tz, "thermal_zone0", "type"), "cpu-big-core7\n")
			writeHealthFile(t, filepath.Join(tz, "thermal_zone0", "temp"), tc.cpuTemp+"\n")
			got := readThermalHealthSysfs(tz, BatteryHealthInfo{Available: true, HasTemp: true, TempC: tc.batTemp})
			if got.Status != tc.want {
				t.Fatalf("%s: expected %s, got %s (%+v)", tc.name, tc.want, got.Status, got)
			}
		})
	}
}

func TestHealthParseTelephonyDualSimLteNsa(t *testing.T) {
	sample := `
  Phone Id=0
    mServiceState={mVoiceRegState=3(POWER_OFF), mDataRegState=3(POWER_OFF), mChannelNumber=-1, mCellBandwidths=[], mOperatorAlphaLong=null, getRilDataRadioTechnology=0(Unknown), isUsingCarrierAggregation=false}
    mSignalStrength=SignalStrength:{mCdma=invalid,mGsm=invalid,mWcdma=invalid,mLte=invalid,mNr=invalid,primary=CellSignalStrengthLte}
    mDataConnectionState=-1
  Phone Id=1
    mServiceState={mVoiceRegState=0(IN_SERVICE), mDataRegState=0(IN_SERVICE), mChannelNumber=6300, mCellBandwidths=[10000, 15000, 15000], mOperatorAlphaLong=vodafone TR, mOperatorAlphaShort=vodafone TR, getRilDataRadioTechnology=14(LTE), isUsingCarrierAggregation=true}
    mSignalStrength=SignalStrength:{mCdma=invalid,mGsm=invalid,mWcdma=invalid,mLte=CellSignalStrengthLte: rssi=-81 rsrp=-96 rsrq=-16 rssnr=-2 cqiTableIndex=1 cqi=0 ta=0 level=4,mNr=invalid,primary=CellSignalStrengthLte}
    mDataConnectionState=2
    mTelephonyDisplayInfo=TelephonyDisplayInfo {network=LTE, overrideNetwork=NR_NSA, isRoaming=false}
    mPhysicalChannelConfigs=[{mConnectionStatus=PrimaryServing,mCellBandwidthDownlinkKhz=10000,mCellBandwidthUplinkKhz=10000,mNetworkType=LTE,mBand=20,mDownlinkChannelNumber=6300}]
  mDefaultPhoneId=1
local logs:
  2026-12-28T00:03:16 - mServiceState={mVoiceRegState=0(IN_SERVICE), mChannelNumber=1899, mOperatorAlphaLong=OLD_CARRIER, mCellBandwidths=[20000]}
  2026-12-28T00:03:17 - mSignalStrength=SignalStrength:{mLte=CellSignalStrengthLte: rsrp=-60 rsrq=-5 rssnr=25 level=4}
`
	cell := parseTelephonyRegistry(sample)
	if !cell.Available || !cell.DataConnected {
		t.Fatalf("expected available & data connected: %+v", cell)
	}
	if cell.Operator != "vodafone TR" {
		t.Fatalf("expected vodafone TR, got %q", cell.Operator)
	}
	if cell.NetworkType != "5G NSA" {
		t.Fatalf("expected 5G NSA, got %q", cell.NetworkType)
	}
	if cell.Band != "B20" || cell.ChannelNumber != 6300 {
		t.Fatalf("expected B20 / 6300 (must ignore local logs 1899), got %s / %d", cell.Band, cell.ChannelNumber)
	}
	if !cell.HasRsrp || cell.RsrpDbm != -96 || !cell.HasRsrq || cell.RsrqDb != -16 || !cell.HasSinr || cell.SinrDb != -2 {
		t.Fatalf("unexpected LTE signal metrics: %+v", cell)
	}
	if cell.BandwidthMhz != 40 {
		t.Fatalf("expected bandwidth 40 MHz, got %d", cell.BandwidthMhz)
	}
	if cell.SignalQuality != "fair" {
		t.Fatalf("expected fair signal quality, got %q", cell.SignalQuality)
	}
}

func TestHealthSignalQualityComposite(t *testing.T) {
	tests := []struct {
		name string
		cell CellularHealthInfo
		want string
	}{
		{
			name: "5G SA strong",
			cell: CellularHealthInfo{HasRsrp: true, RsrpDbm: -82, HasRsrq: true, RsrqDb: -10, HasSinr: true, SinrDb: 18},
			want: "excellent",
		},
		{
			name: "LTE/5G balanced",
			cell: CellularHealthInfo{HasRsrp: true, RsrpDbm: -99, HasRsrq: true, RsrqDb: -11, HasSinr: true, SinrDb: 8},
			want: "good",
		},
		{
			name: "strong RSRP but noisy SINR/RSRQ",
			cell: CellularHealthInfo{HasRsrp: true, RsrpDbm: -82, HasRsrq: true, RsrqDb: -18, HasSinr: true, SinrDb: -3},
			want: "fair",
		},
		{
			name: "weak and noisy",
			cell: CellularHealthInfo{HasRsrp: true, RsrpDbm: -115, HasRsrq: true, RsrqDb: -20, HasSinr: true, SinrDb: -5},
			want: "poor",
		},
		{
			name: "RSSI only weak",
			cell: CellularHealthInfo{HasRssi: true, RssiDbm: -99},
			want: "poor",
		},
		{
			name: "RSSI only good",
			cell: CellularHealthInfo{HasRssi: true, RssiDbm: -72},
			want: "good",
		},
	}
	for _, tc := range tests {
		t.Run(tc.name, func(t *testing.T) {
			if got := mapSignalQuality(tc.cell); got != tc.want {
				t.Fatalf("mapSignalQuality(%+v) = %q, want %q", tc.cell, got, tc.want)
			}
		})
	}
}

func TestHealthParseTelephony5GSA(t *testing.T) {
	sample := `
  Phone Id=0
    mServiceState={mVoiceRegState=0(IN_SERVICE), mDataRegState=0(IN_SERVICE), mChannelNumber=627264, mCellBandwidths=[100000], mOperatorAlphaLong=Test5G, getRilDataRadioTechnology=20(NR), isUsingCarrierAggregation=false}
    mSignalStrength=SignalStrength:{mLte=invalid,mNr=CellSignalStrengthNr: ssRsrp=-82 ssRsrq=-10 ssSinr=18 level=4}
    mDataConnectionState=2
    mTelephonyDisplayInfo=TelephonyDisplayInfo {network=NR, overrideNetwork=NONE, isRoaming=false}
    mPhysicalChannelConfigs=[{mConnectionStatus=PrimaryServing,mCellBandwidthDownlinkKhz=100000,mNetworkType=NR,mBand=78}]
  mDefaultPhoneId=0
`
	cell := parseTelephonyRegistry(sample)
	if !cell.Available || cell.NetworkType != "5G SA" || cell.Band != "n78" || cell.SignalQuality != "excellent" {
		t.Fatalf("unexpected 5G SA result: %+v", cell)
	}
	if !cell.HasRsrp || cell.RsrpDbm != -82 || cell.RsrqDb != -10 || cell.SinrDb != 18 || cell.BandwidthMhz != 100 {
		t.Fatalf("unexpected 5G SA metrics: %+v", cell)
	}
}

func TestHealthEarfcnFallback(t *testing.T) {
	sample := `
  Phone Id=0
    mServiceState={mVoiceRegState=0(IN_SERVICE), mDataRegState=0(IN_SERVICE), mChannelNumber=6300, mOperatorAlphaLong=Carrier, getRilDataRadioTechnology=14(LTE), isUsingCarrierAggregation=false}
    mDataConnectionState=2
  mDefaultPhoneId=0
`
	cell := parseTelephonyRegistry(sample)
	if cell.Band != "B20" {
		t.Fatalf("expected EARFCN 6300 -> B20, got %q (%+v)", cell.Band, cell)
	}
}

type countingHealthRunner struct {
	telephonyCalls atomic.Int32
}

func (r *countingHealthRunner) Run(_ context.Context, name string, args ...string) (string, error) {
	if name == "dumpsys" && len(args) > 0 && args[0] == "telephony.registry" {
		r.telephonyCalls.Add(1)
		return `
  Phone Id=0
    mServiceState={mVoiceRegState=0(IN_SERVICE), mDataRegState=0(IN_SERVICE), mChannelNumber=6300, mOperatorAlphaLong=CachedTel, getRilDataRadioTechnology=14(LTE), isUsingCarrierAggregation=false}
    mSignalStrength=SignalStrength:{mLte=CellSignalStrengthLte: rsrp=-90 rsrq=-12 rssnr=8 level=4}
    mDataConnectionState=2
  mDefaultPhoneId=0
`, nil
	}
	return "", nil
}

func TestHealthControlEndpointAndCache(t *testing.T) {
	root := t.TempDir()
	runner := &countingHealthRunner{}
	e := newEngine(root, root)
	e.runner = runner
	e.powerSupplyPath = filepath.Join(root, "ps")
	e.thermalPath = filepath.Join(root, "th")
	e.uptimePath = filepath.Join(root, "uptime")

	writeHealthFile(t, filepath.Join(e.powerSupplyPath, "battery", "capacity"), "80\n")
	writeHealthFile(t, filepath.Join(e.powerSupplyPath, "battery", "status"), "Discharging\n")
	writeHealthFile(t, filepath.Join(e.powerSupplyPath, "battery", "temp"), "320\n")
	writeHealthFile(t, filepath.Join(e.thermalPath, "thermal_zone0", "type"), "cpu-core0\n")
	writeHealthFile(t, filepath.Join(e.thermalPath, "thermal_zone0", "temp"), "41500\n")
	writeHealthFile(t, e.uptimePath, "3600.0 1000.0\n")

	mux := http.NewServeMux()
	registerControlRoutes(mux, e, func(http.ResponseWriter, *http.Request) bool { return true })

	for i := range 2 {
		req := httptest.NewRequest(http.MethodGet, "/api/device/health", nil)
		rec := httptest.NewRecorder()
		mux.ServeHTTP(rec, req)
		if rec.Code != http.StatusOK {
			t.Fatalf("call %d: expected 200, got %d (%s)", i, rec.Code, rec.Body.String())
		}
		var snap DeviceHealthSnapshot
		if err := json.Unmarshal(rec.Body.Bytes(), &snap); err != nil {
			t.Fatalf("decode: %v", err)
		}
		if !snap.OK || snap.Battery.Level != 80 || snap.Thermal.CpuTempC != 41.5 || snap.Cellular.Operator != "CachedTel" {
			t.Fatalf("unexpected snapshot: %+v", snap)
		}
		if !strings.Contains(rec.Body.String(), `"B20"`) {
			t.Fatalf("expected B20 in JSON response: %s", rec.Body.String())
		}
	}
	if calls := runner.telephonyCalls.Load(); calls != 1 {
		t.Fatalf("expected telephony runner to be called once due to cache, got %d", calls)
	}
}

type batteryFallbackHealthRunner struct{}

func (batteryFallbackHealthRunner) Run(_ context.Context, name string, args ...string) (string, error) {
	if name == "dumpsys" && len(args) > 0 && args[0] == "battery" {
		return "  level: 42\n  status: 3\n  temperature: 50\n  voltage: 3850\n  usb powered: true\n", nil
	}
	return "", nil
}

func TestHealthBatteryTempTenthsAndHasLevelMerge(t *testing.T) {
	// Low battery temperatures in tenths of a degree Celsius must not be misread as °C.
	for _, tc := range []struct {
		raw  float64
		want float64
	}{
		{50, 5.0},
		{100, 10.0},
		{396, 39.6},
	} {
		got, ok := normalizeBatteryTempC(tc.raw)
		if !ok || got != tc.want {
			t.Fatalf("normalizeBatteryTempC(%v) = (%v, %v), want (%v, true)", tc.raw, got, ok, tc.want)
		}
	}

	ps := t.TempDir()
	writeHealthFile(t, filepath.Join(ps, "battery", "status"), "Discharging\n")
	writeHealthFile(t, filepath.Join(ps, "battery", "temp"), "100\n")
	writeHealthFile(t, filepath.Join(ps, "battery", "current_now"), "250000\n")

	sysfsBat := readBatteryHealthSysfs(ps)
	if !sysfsBat.Available || sysfsBat.HasLevel {
		t.Fatalf("expected available without level, got %+v", sysfsBat)
	}
	if !sysfsBat.HasTemp || sysfsBat.TempC != 10.0 {
		t.Fatalf("expected sysfs temp 10.0C, got %+v", sysfsBat)
	}

	e := newEngine(t.TempDir(), t.TempDir())
	e.runner = batteryFallbackHealthRunner{}
	e.powerSupplyPath = ps
	e.thermalPath = filepath.Join(t.TempDir(), "empty_th")
	e.uptimePath = filepath.Join(t.TempDir(), "missing_uptime")
	snap := e.ReadDeviceHealth(context.Background())
	if !snap.Battery.Available || !snap.Battery.HasLevel || snap.Battery.Level != 42 {
		t.Fatalf("expected dumpsys level merge -> 42%%, got %+v", snap.Battery)
	}
	if snap.Battery.CurrentMa != -250 || snap.Battery.TempC != 10.0 {
		t.Fatalf("expected sysfs current/temp preserved during merge, got %+v", snap.Battery)
	}

	// Genuine 0% capacity must report HasLevel=true, Level=0.
	psZero := t.TempDir()
	writeHealthFile(t, filepath.Join(psZero, "battery", "capacity"), "0\n")
	zeroBat := readBatteryHealthSysfs(psZero)
	if !zeroBat.Available || !zeroBat.HasLevel || zeroBat.Level != 0 {
		t.Fatalf("expected genuine 0%% with HasLevel=true, got %+v", zeroBat)
	}

	// Both missing leaves HasLevel=false.
	missingBat := readBatteryHealthSysfs(filepath.Join(t.TempDir(), "no_ps"))
	if missingBat.Available || missingBat.HasLevel {
		t.Fatalf("expected unavailable and HasLevel=false, got %+v", missingBat)
	}
}

func TestHealthParseTelephonyNRSpacedFormat(t *testing.T) {
	sample := `
  Phone Id=0
    mServiceState={mVoiceRegState=0(IN_SERVICE), mDataRegState=0(IN_SERVICE), mChannelNumber=627264, mCellBandwidths=[100000], mOperatorAlphaLong=Spaced5G, getRilDataRadioTechnology=20(NR), isUsingCarrierAggregation=false}
    mSignalStrength=SignalStrength:{mLte=invalid,mNr=CellSignalStrengthNr: ssRsrp = -82 ssRsrq = -11 ssSinr = 18 level = 4}
    mDataConnectionState=2
    mTelephonyDisplayInfo=TelephonyDisplayInfo {network=NR, overrideNetwork=NONE, isRoaming=false}
  mDefaultPhoneId=0
`
	cell := parseTelephonyRegistry(sample)
	if !cell.Available || !cell.HasRsrp || cell.RsrpDbm != -82 || !cell.HasRsrq || cell.RsrqDb != -11 || !cell.HasSinr || cell.SinrDb != 18 || cell.Level != 4 {
		t.Fatalf("unexpected spaced NR metrics: %+v", cell)
	}
}

type batteryStatusMergeRunner struct {
	statusCode string
}

func (r batteryStatusMergeRunner) Run(_ context.Context, name string, args ...string) (string, error) {
	if name == "dumpsys" && len(args) > 0 && args[0] == "battery" {
		return "  level: 55\n  status: " + r.statusCode + "\n", nil
	}
	return "", nil
}

func TestHealthBatteryCurrentNormalizedAfterStatusMerge(t *testing.T) {
	cases := []struct {
		name       string
		rawCurrent string
		dumpStatus string
		wantStatus string
		wantMa     int
	}{
		{"discharging_positive_raw_becomes_negative", "250000", "3", "discharging", -250},
		{"charging_negative_raw_becomes_positive", "-320000", "2", "charging", 320},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			ps := t.TempDir()
			// Omit sysfs status and capacity while keeping temp/current_now so dumpsys supplies status and triggers merge.
			writeHealthFile(t, filepath.Join(ps, "battery", "temp"), "350\n")
			writeHealthFile(t, filepath.Join(ps, "battery", "current_now"), tc.rawCurrent+"\n")
			e := newEngine(t.TempDir(), t.TempDir())
			e.runner = batteryStatusMergeRunner{statusCode: tc.dumpStatus}
			e.powerSupplyPath = ps
			e.thermalPath = filepath.Join(t.TempDir(), "empty_th")
			e.uptimePath = filepath.Join(t.TempDir(), "missing_uptime")
			snap := e.ReadDeviceHealth(context.Background())
			if snap.Battery.Status != tc.wantStatus || snap.Battery.CurrentMa != tc.wantMa {
				t.Fatalf("expected (%s, %d mA), got (%s, %d mA)", tc.wantStatus, tc.wantMa, snap.Battery.Status, snap.Battery.CurrentMa)
			}
		})
	}
}
