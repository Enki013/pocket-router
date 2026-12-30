package dev.pocketrouter

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Provides a summary of the Android SoftAP hotspot configuration (passphrase is only
 * read on-demand when the user opens the Wi-Fi QR dialog), channel scan/congestion analysis,
 * forced band/channel controls, and Wi-Fi layer client kick (L2 Deauth).
 */
object HotspotConfigManager {
    private const val SOFTAP_XML = "/data/misc/apexdata/com.android.wifi/WifiConfigStoreSoftAp.xml"
    private const val LEGACY_SOFTAP_XML = "/data/misc/wifi/WifiConfigStoreSoftAp.xml"
    private val validIfaceRegex = Regex("^[a-zA-Z0-9_.-]{1,15}$")
    private val macRegex = Regex("(?i)^[0-9a-f]{2}(:[0-9a-f]{2}){5}$")
    private val validBandwidths = setOf(0, 20, 40, 80, 160, 320)

    @Immutable
    data class HotspotInfo(
        val ssid: String? = null,
        val bandLabel: String = loc("Unknown", "Bilinmiyor", "未知"),
        val channel: Int = 0,
        val securityLabel: String = loc("Unknown", "Bilinmiyor", "未知"),
        val hiddenSsid: Boolean = false,
        val maxClients: Int = 0,
        val apClientIsolation: Boolean = false,
        val wifi6Enabled: Boolean = false,
        val supportedFeatures: List<String> = emptyList(),
        val activeFreqMhz: Int = 0,
        val activeChannel: Int = 0,
        val activeBandwidthLabel: String = "",
        val wifiStandardLabel: String = "",
        val countryCode: String = "",
        val allowedSapFreqs: List<Int> = emptyList(),
        val forcedBand: Int = 0,
        val forcedFreqMhz: Int = 0,
        val forcedChannel: Int = 0,
        val forcedBandwidthMhz: Int = 0,
        val restartPending: Boolean = false,
    )

    @Immutable
    data class WifiShareQrData(
        val ssid: String,
        val passphrase: String,
        val securityLabel: String,
        val hidden: Boolean,
        val qrPayload: String,
    )

    @Immutable
    data class SoftApRuntime(
        val freqMhz: Int = 0,
        val channel: Int = 0,
        val bandwidthLabel: String = "",
        val wifiStandardLabel: String = "",
    )

    @Immutable
    data class WifiScanEntry(
        val bssid: String,
        val freqMhz: Int,
        val channel: Int,
        val band: String,
        val rssiDbm: Int,
        val ssid: String = "",
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("bssid", bssid)
            .put("freqMhz", freqMhz)
            .put("channel", channel)
            .put("band", band)
            .put("rssiDbm", rssiDbm)
            .put("ssid", ssid)
    }

    @Immutable
    data class ChannelCongestion(
        val freqMhz: Int,
        val channel: Int,
        val band: String,
        val apCount: Int,
        val score: Int,
        val strongestRssi: Int,
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("freqMhz", freqMhz)
            .put("channel", channel)
            .put("band", band)
            .put("apCount", apCount)
            .put("score", score)
            .put("strongestRssi", strongestRssi)
    }

    @Immutable
    data class ChannelScanReport(
        val channels: List<ChannelCongestion> = emptyList(),
        val best24FreqMhz: Int = 0,
        val best5FreqMhz: Int = 0,
        val networks: List<WifiScanEntry> = emptyList(),
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("ok", true)
            .put("best24FreqMhz", best24FreqMhz)
            .put("best5FreqMhz", best5FreqMhz)
            .put("channels", JSONArray().apply { channels.forEach { put(it.toJson()) } })
            .put("networks", JSONArray().apply { networks.forEach { put(it.toJson()) } })
    }

    fun freqToChannel(freqMhz: Int): Pair<Int, String> = when {
        freqMhz in 2412..2472 -> ((freqMhz - 2407) / 5) to "2.4 GHz"
        freqMhz == 2484 -> 14 to "2.4 GHz"
        freqMhz in 5180..5885 -> ((freqMhz - 5000) / 5) to "5 GHz"
        freqMhz in 5955..7115 -> ((freqMhz - 5950) / 5) to "6 GHz"
        else -> 0 to ""
    }

    fun parseAllowedSapChannels(raw: String): List<Int> {
        var inSap = false
        val freqs = linkedSetOf<Int>()
        for (line in raw.lines()) {
            val trimmed = line.trim()
            val lower = trimmed.lowercase()
            if (lower.startsWith("allowed ch in sap mode")) {
                inSap = true
                continue
            }
            if (inSap) {
                if (lower.startsWith("allowed ch in ")) break
                for (tok in trimmed.split(Regex("\\s+"))) {
                    val f = tok.toIntOrNull() ?: continue
                    if (f in 2400..7200) freqs += f
                }
            }
        }
        return freqs.sorted()
    }

    fun parseScanResults(raw: String): List<WifiScanEntry> {
        val out = mutableListOf<WifiScanEntry>()
        val seen = mutableSetOf<String>()
        for (line in raw.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.lowercase().startsWith("bssid")) continue
            val fields = trimmed.split(Regex("\\s+"))
            if (fields.size < 4) continue
            val bssid = fields[0].lowercase()
            if (!macRegex.matches(bssid)) continue
            val freq = fields[1].toIntOrNull() ?: continue
            if (freq !in 2400..7200) continue
            val rssi = fields[2].toIntOrNull() ?: continue
            if (rssi !in -130..0) continue
            if (!seen.add("$bssid@$freq")) continue
            val (ch, band) = freqToChannel(freq)
            var ssid = ""
            if (fields.size >= 5) {
                val rest = fields.subList(4, fields.size)
                val endIdx = rest.indexOfFirst { it.startsWith("[") }.let { if (it < 0) rest.size else it }
                if (endIdx > 0) ssid = rest.subList(0, endIdx).joinToString(" ").trim()
            }
            out += WifiScanEntry(bssid = bssid, freqMhz = freq, channel = ch, band = band, rssiDbm = rssi, ssid = ssid)
        }
        return out.sortedWith(compareByDescending<WifiScanEntry> { it.rssiDbm }.thenBy { it.freqMhz }).take(120)
    }

    private fun rssiWeight(rssi: Int): Int = (100 + rssi).coerceIn(5, 80)

    fun analyzeChannelScan(allowedFreqs: List<Int>, scans: List<WifiScanEntry>): ChannelScanReport {
        val channels = allowedFreqs.mapNotNull { freq ->
            val (ch, band) = freqToChannel(freq)
            if (ch == 0) return@mapNotNull null
            var apCount = 0
            var score = 0
            var strongest = -120
            for (s in scans) {
                if (s.freqMhz == freq) {
                    apCount++
                    score += rssiWeight(s.rssiDbm)
                    if (s.rssiDbm > strongest) strongest = s.rssiDbm
                } else if (band == "2.4 GHz" && s.band == "2.4 GHz") {
                    val diff = abs(s.channel - ch)
                    if (diff in 1..2) {
                        val factor = if (diff == 1) 0.65 else 0.35
                        score += (rssiWeight(s.rssiDbm) * factor).toInt()
                        if (s.rssiDbm > strongest) strongest = s.rssiDbm
                    }
                }
            }
            if (apCount == 0 && strongest == -120) strongest = 0
            ChannelCongestion(freqMhz = freq, channel = ch, band = band, apCount = apCount, score = score, strongestRssi = strongest)
        }

        val nonOverlap24 = setOf(1, 6, 11)
        var best24 = 0
        var best24Score = Int.MAX_VALUE
        var best24No = false
        var best5 = 0
        var best5Score = Int.MAX_VALUE
        for (c in channels) {
            when (c.band) {
                "2.4 GHz" -> {
                    val isNo = c.channel in nonOverlap24
                    if (best24 == 0 || (isNo && !best24No) || (isNo == best24No && c.score < best24Score)) {
                        best24 = c.freqMhz
                        best24Score = c.score
                        best24No = isNo
                    }
                }
                "5 GHz" -> {
                    if (best5 == 0 || c.score < best5Score) {
                        best5 = c.freqMhz
                        best5Score = c.score
                    }
                }
            }
        }
        return ChannelScanReport(channels = channels, best24FreqMhz = best24, best5FreqMhz = best5, networks = scans)
    }

    fun parseSoftApRuntimeInfo(dumpsysOut: String, iface: String?): SoftApRuntime {
        val lines = dumpsysOut.lines().filter { it.contains("SoftApInfo{") }
        val chosen = if (!iface.isNullOrBlank()) {
            lines.firstOrNull { it.contains("$iface=SoftApInfo{") || it.contains("mApInstanceIdentifier= $iface") }
                ?: lines.firstOrNull()
        } else {
            lines.firstOrNull()
        } ?: return SoftApRuntime()
        val freq = Regex("frequency=\\s*(\\d+)").find(chosen)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val bw = Regex("bandwidth=\\s*(\\d+)").find(chosen)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val std = Regex("wifiStandard=\\s*(\\d+)").find(chosen)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val bwLabel = when (bw) {
            1, 2 -> "20 MHz"
            3 -> "40 MHz"
            4, 5 -> "80 MHz"
            6 -> "160 MHz"
            11 -> "320 MHz"
            else -> ""
        }
        val stdLabel = when (std) {
            4 -> "Wi-Fi 4"
            5 -> "Wi-Fi 5"
            6 -> "Wi-Fi 6"
            8 -> "Wi-Fi 7"
            else -> ""
        }
        val (ch, _) = freqToChannel(freq)
        return SoftApRuntime(freqMhz = freq, channel = ch, bandwidthLabel = bwLabel, wifiStandardLabel = stdLabel)
    }

    suspend fun read(interfaceName: String?): HotspotInfo? = withContext(Dispatchers.IO) {
        val validIface = interfaceName?.takeIf { validIfaceRegex.matches(it) }
        val iwBlock = if (validIface != null) "/system/bin/iw dev '$validIface' info 2>/dev/null || true" else ""
        val output = runRootOutput(
            """
            echo __IW__
            $iwBlock
            echo __FEATURES__
            /system/bin/cmd wifi get-softap-supported-features 2>/dev/null || true
            echo __COUNTRY__
            /system/bin/cmd wifi get-country-code 2>/dev/null || true
            echo __ALLOWED__
            /system/bin/cmd wifi get-allowed-channel -b 7 2>/dev/null || true
            echo __RUNTIME__
            /system/bin/dumpsys wifi 2>/dev/null | grep -m 3 'mCurrentSoftApInfoMap {' | grep -Eiv 'pass|psk|key' || true
            echo __XML__
            [ -r '$SOFTAP_XML' ] && grep -Eiv 'Passphrase|MacAddress|psk' '$SOFTAP_XML' || true
            echo __RADIO_OVR__
            [ -r '/data/adb/pocket-router/hotspot_radio.json' ] && cat '/data/adb/pocket-router/hotspot_radio.json' || true
            echo __DONE__
            """.trimIndent(),
        ) ?: return@withContext null

        val iwOut = block(output, "__IW__", "__FEATURES__")
        val featOut = block(output, "__FEATURES__", "__COUNTRY__")
        val countryOut = block(output, "__COUNTRY__", "__ALLOWED__")
        val allowedOut = block(output, "__ALLOWED__", "__RUNTIME__")
        val runtimeOut = block(output, "__RUNTIME__", "__XML__")
        val xmlOut = block(output, "__XML__", "__RADIO_OVR__")
        val radioOvrJson = block(output, "__RADIO_OVR__", "__DONE__").trim()
            .takeIf { it.startsWith("{") }
            ?.let { runCatching { JSONObject(it) }.getOrNull() }

        val iwSsid = Regex("(?m)^\\s*ssid\\s+(.+)$").find(iwOut)?.groupValues?.getOrNull(1)?.trim()
        val xmlSsid = Regex("<string name=\"WifiSsid\">(?:&quot;)?(.*?)(?:&quot;)?</string>")
            .find(xmlOut)?.groupValues?.getOrNull(1)?.trim()
        val ssid = iwSsid?.takeIf(String::isNotBlank) ?: xmlSsid?.takeIf(String::isNotBlank)

        val bandValue = Regex("<int name=\"Band\" value=\"(\\d+)\"").find(xmlOut)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val bandLabel = when (bandValue) {
            1 -> "2.4 GHz"
            2 -> "5 GHz"
            3 -> "2.4 + 5 GHz"
            4 -> "6 GHz"
            else -> loc("Auto", "Otomatik", "自动")
        }
        val channel = Regex("<int name=\"Channel\" value=\"(\\d+)\"").find(xmlOut)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val securityValue = Regex("<int name=\"SecurityType\" value=\"(\\d+)\"").find(xmlOut)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val securityLabel = when (securityValue) {
            0 -> loc("Open", "Açık", "开放")
            1 -> "WPA2-PSK"
            2 -> loc("WPA3-SAE Transition", "WPA3-SAE Geçiş", "WPA3-SAE 过渡")
            3 -> "WPA3-SAE"
            else -> loc("Unknown", "Bilinmiyor", "未知")
        }
        val hiddenSsid = Regex("<boolean name=\"HiddenSSID\" value=\"true\"").containsMatchIn(xmlOut)
        val maxClients = Regex("<int name=\"MaxNumberOfClients\" value=\"(\\d+)\"").find(xmlOut)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val apClientIsolation = Regex("<boolean name=\"ClientIsolation\" value=\"true\"").containsMatchIn(xmlOut)
        val wifi6Enabled = Regex("<boolean name=\"80211axEnabled\" value=\"true\"").containsMatchIn(xmlOut)

        val features = buildList {
            if ("wifi_softap_acs_supported" in featOut) add(loc("Auto channel", "Otomatik kanal", "自动信道"))
            if ("wifi_softap_wpa3_sae_supported" in featOut) add("WPA3-SAE")
            if ("wifi_softap_bridged_ap_supported" in featOut) add(loc("Dual-band bridge", "Çift bant köprü", "双频桥接"))
            if ("wifi_softap_mlo_supported" in featOut) add("MLO")
        }

        val countryCode = Regex("=\\s*([A-Z0-9]{2})").find(countryOut)?.groupValues?.getOrNull(1).orEmpty()
        val allowedFreqs = parseAllowedSapChannels(allowedOut)
        val runtime = parseSoftApRuntimeInfo(runtimeOut, validIface)
        val forcedBand = radioOvrJson?.optInt("forcedBand", 0)?.takeIf { it in setOf(2, 5, 6) } ?: 0
        val forcedFreqMhz = radioOvrJson?.optInt("forcedFreqMhz", 0)?.takeIf { it in 2412..7115 } ?: 0
        val forcedChannel = if (forcedFreqMhz > 0) freqToChannel(forcedFreqMhz).first else 0
        val forcedBandwidthMhz = if (forcedFreqMhz > 0) {
            radioOvrJson?.optInt("forcedBandwidthMhz", 0)?.takeIf { it in setOf(20, 40, 80, 160, 320) } ?: 0
        } else 0
        val activeBand = when (runtime.freqMhz) {
            in 2400..2500 -> 2
            in 5150..5900 -> 5
            in 5925..7125 -> 6
            else -> 0
        }
        val restartPending = runtime.freqMhz > 0 && (
            (forcedFreqMhz > 0 && runtime.freqMhz != forcedFreqMhz) ||
                (forcedFreqMhz > 0 && forcedBandwidthMhz > 0 && runtime.bandwidthLabel.isNotBlank() && runtime.bandwidthLabel != "$forcedBandwidthMhz MHz") ||
                (forcedBand > 0 && activeBand > 0 && activeBand != forcedBand)
            )

        if (ssid == null && xmlOut.isBlank() && features.isEmpty() && runtime.freqMhz == 0 && forcedBand == 0 && forcedFreqMhz == 0) return@withContext null
        HotspotInfo(
            ssid = ssid,
            bandLabel = bandLabel,
            channel = channel,
            securityLabel = securityLabel,
            hiddenSsid = hiddenSsid,
            maxClients = maxClients,
            apClientIsolation = apClientIsolation,
            wifi6Enabled = wifi6Enabled,
            supportedFeatures = features,
            activeFreqMhz = runtime.freqMhz,
            activeChannel = runtime.channel,
            activeBandwidthLabel = runtime.bandwidthLabel,
            wifiStandardLabel = runtime.wifiStandardLabel,
            countryCode = countryCode,
            allowedSapFreqs = allowedFreqs,
            forcedBand = forcedBand,
            forcedFreqMhz = forcedFreqMhz,
            forcedChannel = forcedChannel,
            forcedBandwidthMhz = forcedBandwidthMhz,
            restartPending = restartPending,
        )
    }

    suspend fun scanChannels(triggerFreshScan: Boolean = true): ChannelScanReport? = withContext(Dispatchers.IO) {
        if (triggerFreshScan) {
            runRootOutput("/system/bin/cmd wifi start-scan >/dev/null 2>&1 || true")
            delay(1200L)
        }
        val output = runRootOutput(
            """
            echo __ALLOWED__
            /system/bin/cmd wifi get-allowed-channel -b 7 2>/dev/null || true
            echo __SCAN__
            /system/bin/cmd wifi list-scan-results 2>/dev/null || true
            echo __DONE__
            """.trimIndent(),
        ) ?: return@withContext null
        val allowed = parseAllowedSapChannels(block(output, "__ALLOWED__", "__SCAN__"))
        val scans = parseScanResults(block(output, "__SCAN__", "__DONE__"))
        analyzeChannelScan(allowed, scans)
    }

    private fun postPocketdRadio(payload: JSONObject): Pair<Int, JSONObject?>? {
        var token = ConntrackManager.readToken() ?: return null
        repeat(2) { attempt ->
            val conn = try {
                (URL("$POCKETD_BASE_URL/api/hotspot/radio").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 2000
                    readTimeout = 6000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty(TOKEN_HEADER, token)
                    setRequestProperty("X-Lang", AppLocale.locale().language)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return null
            }
            try {
                conn.outputStream.use { it.write(payload.toString().toByteArray(StandardCharsets.UTF_8)) }
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_UNAUTHORIZED && attempt == 0) {
                    token = ConntrackManager.readToken(forceRefresh = true) ?: return null
                    return@repeat
                }
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                val json = raw.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
                return code to json
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return null
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun freqToBandNumber(freqMhz: Int): Int = when (freqMhz) {
        in 2412..2484 -> 2
        in 5170..5885 -> 5
        in 5925..7115 -> 6
        else -> 0
    }

    private fun readRadioOverrideFallbackJson(): JSONObject {
        val currentRaw = runRootOutput("[ -r '/data/adb/pocket-router/hotspot_radio.json' ] && cat '/data/adb/pocket-router/hotspot_radio.json' || true").orEmpty().trim()
        return currentRaw.takeIf { it.startsWith("{") }?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
    }

    private fun persistRadioOverrideFallback(updateBand: Boolean, band: Int?, updateChannel: Boolean, freqMhz: Int?, bandwidthMhz: Int): Boolean {
        val obj = readRadioOverrideFallbackJson()
        if (updateBand) {
            obj.put("forcedBand", band ?: 0)
            if (band != null && band in setOf(2, 5, 6) && !updateChannel) {
                val existingFreq = obj.optInt("forcedFreqMhz", 0)
                if (existingFreq > 0 && freqToBandNumber(existingFreq) != band) {
                    obj.put("forcedFreqMhz", 0)
                    obj.put("forcedChannel", 0)
                    obj.put("forcedBandwidthMhz", 0)
                }
            }
        }
        if (updateChannel) {
            val f = freqMhz ?: 0
            obj.put("forcedFreqMhz", f)
            obj.put("forcedChannel", if (f > 0) freqToChannel(f).first else 0)
            obj.put("forcedBandwidthMhz", if (f > 0) bandwidthMhz else 0)
            if (f > 0 && !updateBand) {
                val existingBand = obj.optInt("forcedBand", 0)
                if (existingBand > 0 && freqToBandNumber(f) != existingBand) {
                    obj.put("forcedBand", 0)
                }
            }
        }
        obj.put("updatedAtMillis", System.currentTimeMillis())
        val escaped = "'" + obj.toString().replace("'", "'\\''") + "'"
        val res = runRootOutput("mkdir -p /data/adb/pocket-router && printf '%s\\n' $escaped > /data/adb/pocket-router/hotspot_radio.json.tmp && chmod 600 /data/adb/pocket-router/hotspot_radio.json.tmp && mv -f /data/adb/pocket-router/hotspot_radio.json.tmp /data/adb/pocket-router/hotspot_radio.json && echo __OK__")
        return res?.contains("__OK__") == true
    }

    suspend fun setForcedBand(band: Int?): RateLimitResult = withContext(Dispatchers.IO) {
        if (band != null && band !in setOf(2, 5, 6)) {
            return@withContext RateLimitResult(false, loc("Invalid band selection (2, 5, or 6).", "Geçersiz bant seçimi (2, 5 veya 6).", "频段选择无效（2、5 或 6）。"))
        }
        val payload = JSONObject().put("band", band ?: JSONObject.NULL)
        postPocketdRadio(payload)?.let { (code, json) ->
            if (code in 200..299 && json?.optBoolean("ok", false) == true) {
                val msg = json.optString("message").ifBlank {
                    if (band == null) loc("Band override cleared (Auto).", "Bant zorlaması kaldırıldı (Otomatik).", "已清除频段强制（自动）。")
                    else loc("Hotspot band set to $band GHz.", "Hotspot bandı ${band} GHz olarak ayarlandı.", "热点频段已设为 $band GHz。")
                }
                return@withContext RateLimitResult(true, msg)
            }
        }
        val cmd = if (band == null) "/system/bin/cmd wifi force-softap-band disabled" else "/system/bin/cmd wifi force-softap-band enabled $band"
        val out = runRootOutput("$cmd 2>&1 && echo __OK__")
        if (out?.contains("__OK__") == true) {
            if (band != null) {
                val existingFreq = readRadioOverrideFallbackJson().optInt("forcedFreqMhz", 0)
                if (existingFreq > 0 && freqToBandNumber(existingFreq) != band) {
                    val chClear = runRootOutput("/system/bin/cmd wifi force-softap-channel disabled 2>&1 && echo __OK__")
                    if (chClear?.contains("__OK__") != true) {
                        return@withContext RateLimitResult(false, loc("Band set, but failed to clear conflicting channel override.", "Bant ayarlandı ancak çakışan kanal zorlaması kaldırılamadı.", "已设置频段，但清除冲突的信道强制失败。"))
                    }
                }
            }
            if (!persistRadioOverrideFallback(updateBand = true, band = band, updateChannel = false, freqMhz = null, bandwidthMhz = 0)) {
                return@withContext RateLimitResult(false, loc("Radio command applied, but failed to save hotspot_radio.json.", "Radyo komutu uygulandı ancak hotspot_radio.json kaydedilemedi.", "射频命令已应用，但保存 hotspot_radio.json 失败。"))
            }
            val msg = if (band == null) {
                loc(
                    "Band override cleared (Auto). Takes effect after restarting the hotspot.",
                    "Bant zorlaması kaldırıldı (Otomatik). Değişiklik hotspot yeniden açıldığında geçerli olur.",
                    "已清除频段强制（自动）。重启热点后生效。",
                )
            } else {
                loc(
                    "Hotspot band set to $band GHz. Takes effect after toggling the hotspot.",
                    "Hotspot bandı ${band} GHz olarak ayarlandı. Hotspot kapatılıp açıldığında geçerli olur.",
                    "热点频段已设为 $band GHz。开关热点后生效。",
                )
            }
            RateLimitResult(true, msg)
        } else {
            RateLimitResult(false, out?.lineSequence()?.lastOrNull { it.isNotBlank() }?.take(140) ?: loc("Could not set band.", "Bant ayarlanamadı.", "无法设置频段。"))
        }
    }

    suspend fun setForcedChannel(freqMhz: Int?, bandwidthMhz: Int = 0): RateLimitResult = withContext(Dispatchers.IO) {
        if (bandwidthMhz !in validBandwidths) {
            return@withContext RateLimitResult(false, loc("Invalid channel width: $bandwidthMhz MHz", "Geçersiz kanal genişliği: $bandwidthMhz MHz", "信道宽度无效：$bandwidthMhz MHz"))
        }
        if (freqMhz != null && freqMhz !in 2412..7115) {
            return@withContext RateLimitResult(false, loc("Invalid frequency: $freqMhz MHz", "Geçersiz frekans: $freqMhz MHz", "频率无效：$freqMhz MHz"))
        }
        val payload = JSONObject()
            .put("freqMhz", freqMhz ?: JSONObject.NULL)
            .put("bandwidthMhz", if (freqMhz != null) bandwidthMhz else 0)
        postPocketdRadio(payload)?.let { (code, json) ->
            if (code in 200..299 && json?.optBoolean("ok", false) == true) {
                val msg = json.optString("message").ifBlank {
                    loc("Channel override updated.", "Kanal zorlaması güncellendi.", "信道强制已更新。")
                }
                return@withContext RateLimitResult(true, msg)
            }
        }
        val cmd = if (freqMhz == null) {
            "/system/bin/cmd wifi force-softap-channel disabled"
        } else {
            val bwArg = if (bandwidthMhz > 0) " -w $bandwidthMhz" else ""
            "/system/bin/cmd wifi force-softap-channel enabled $freqMhz$bwArg"
        }
        val out = runRootOutput("$cmd 2>&1 && echo __OK__")
        if (out?.contains("__OK__") == true) {
            if (freqMhz != null) {
                val existingBand = readRadioOverrideFallbackJson().optInt("forcedBand", 0)
                if (existingBand > 0 && freqToBandNumber(freqMhz) != existingBand) {
                    val bandClear = runRootOutput("/system/bin/cmd wifi force-softap-band disabled 2>&1 && echo __OK__")
                    if (bandClear?.contains("__OK__") != true) {
                        return@withContext RateLimitResult(false, loc("Channel set, but failed to clear conflicting band override.", "Kanal ayarlandı ancak çakışan bant zorlaması kaldırılamadı.", "已设置信道，但清除冲突的频段强制失败。"))
                    }
                }
            }
            if (!persistRadioOverrideFallback(updateBand = false, band = null, updateChannel = true, freqMhz = freqMhz, bandwidthMhz = bandwidthMhz)) {
                return@withContext RateLimitResult(false, loc("Radio command applied, but failed to save hotspot_radio.json.", "Radyo komutu uygulandı ancak hotspot_radio.json kaydedilemedi.", "射频命令已应用，但保存 hotspot_radio.json 失败。"))
            }
            val msg = if (freqMhz == null) {
                loc(
                    "Channel override cleared (Auto). Takes effect after restarting the hotspot.",
                    "Kanal zorlaması kaldırıldı (Otomatik). Değişiklik hotspot yeniden açıldığında geçerli olur.",
                    "已清除信道强制（自动）。重启热点后生效。",
                )
            } else {
                val (ch, band) = freqToChannel(freqMhz)
                val bwText = if (bandwidthMhz > 0) " · $bandwidthMhz MHz" else ""
                loc(
                    "Channel $ch ($freqMhz MHz, $band$bwText) forced. Takes effect after toggling the hotspot.",
                    "Kanal $ch ($freqMhz MHz, $band$bwText) zorlandı. Hotspot kapatılıp açıldığında geçerli olur.",
                    "已强制信道 $ch（$freqMhz MHz，$band$bwText）。开关热点后生效。",
                )
            }
            RateLimitResult(true, msg)
        } else {
            RateLimitResult(false, out?.lineSequence()?.lastOrNull { it.isNotBlank() }?.take(140) ?: loc("Could not set channel.", "Kanal ayarlanamadı.", "无法设置信道。"))
        }
    }

    private const val POCKETD_BASE_URL = "http://127.0.0.1:47800"
    private const val TOKEN_HEADER = "X-Pocket-Token"

    private fun postPocketdKick(payload: JSONObject): Pair<Int, JSONObject?>? {
        var token = ConntrackManager.readToken() ?: return null
        repeat(2) { attempt ->
            val conn = try {
                (URL("$POCKETD_BASE_URL/api/clients/kick").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 2000
                    readTimeout = 6000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty(TOKEN_HEADER, token)
                    setRequestProperty("X-Lang", AppLocale.locale().language)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return null
            }
            try {
                conn.outputStream.use { it.write(payload.toString().toByteArray(StandardCharsets.UTF_8)) }
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_UNAUTHORIZED && attempt == 0) {
                    token = ConntrackManager.readToken(forceRefresh = true) ?: return null
                    return@repeat
                }
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                val json = raw.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
                return code to json
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return null
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    suspend fun kickClientL2(
        interfaceName: String?,
        macAddress: String,
        durationSeconds: Int = 60,
    ): RateLimitResult = withContext(Dispatchers.IO) {
        val iface = interfaceName?.trim()?.takeIf { validIfaceRegex.matches(it) }
            ?: return@withContext RateLimitResult(false, loc("No active hotspot interface found.", "Aktif hotspot arayüzü bulunamadı.", "未找到活动热点接口。"))
        val mac = macAddress.lowercase().trim()
        if (!macRegex.matches(mac)) {
            return@withContext RateLimitResult(false, loc("Invalid MAC address.", "Geçersiz MAC adresi.", "MAC 地址无效。"))
        }
        val clampedDuration = durationSeconds.coerceIn(10, 86400)
        val payload = JSONObject()
            .put("mac", mac)
            .put("interface", iface)
            .put("durationSeconds", clampedDuration)
        val daemonResponse = postPocketdKick(payload)
        if (daemonResponse != null) {
            val (code, json) = daemonResponse
            if (code in 200..299 && json?.optBoolean("ok", false) == true) {
                val message = json.optString("message")
                    .ifBlank {
                        loc(
                            "Client $mac kicked from Wi-Fi for ${clampedDuration}s (L2 Deauth Guard).",
                            "$mac istemcisi $clampedDuration sn boyunca Wi-Fi'dan uzaklaştırıldı (L2 Deauth Guard).",
                            "客户端 $mac 已从 Wi-Fi 踢出 ${clampedDuration} 秒（L2 Deauth 保护）。",
                        )
                    }
                return@withContext RateLimitResult(true, message)
            }
            val err = json?.optString("error")?.takeIf { it.isNotBlank() }
                ?: json?.optString("message")?.takeIf { it.isNotBlank() }
            if (err != null) {
                return@withContext RateLimitResult(false, err)
            }
        }
        val (ok, output) = runRootResult(
            "/system/bin/iw dev '$iface' station del '$mac' subtype 0xC reason-code 5 2>&1 || /system/bin/iw dev '$iface' station del '$mac' 2>&1",
        )
        if (ok) {
            RateLimitResult(true, loc("Sent one-shot L2 Deauth to $mac (pocketd stopped).", "$mac cihazına tek seferlik L2 Deauth gönderildi (pocketd kapalı).", "已向 $mac 发送一次性 L2 Deauth（pocketd 已停止）。"))
        } else {
            val detail = output.lineSequence().lastOrNull { it.isNotBlank() }?.take(140)
            RateLimitResult(false, detail ?: loc("Could not kick client.", "İstemci çıkarılamadı.", "无法踢出客户端。"))
        }
    }

    suspend fun listActiveL2Kicks(): Map<String, Long> = withContext(Dispatchers.IO) {
        var token = ConntrackManager.readToken() ?: return@withContext emptyMap()
        repeat(2) { attempt ->
            val conn = try {
                (URL("$POCKETD_BASE_URL/api/clients/kicks").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 2000
                    readTimeout = 4000
                    setRequestProperty(TOKEN_HEADER, token)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@withContext emptyMap()
            }
            try {
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_UNAUTHORIZED && attempt == 0) {
                    token = ConntrackManager.readToken(forceRefresh = true) ?: return@withContext emptyMap()
                    return@repeat
                }
                if (code !in 200..299) {
                    return@withContext emptyMap()
                }
                val raw = conn.inputStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull() ?: return@withContext emptyMap()
                val array = json.optJSONArray("kicks") ?: return@withContext emptyMap()
                val nowSec = System.currentTimeMillis() / 1000L
                val result = mutableMapOf<String, Long>()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val mac = item.optString("mac").lowercase().trim()
                    val untilEpoch = item.optLong("untilEpoch", 0L)
                    if (macRegex.matches(mac) && untilEpoch > nowSec) {
                        result[mac] = untilEpoch
                    }
                }
                return@withContext result
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@withContext emptyMap()
            } finally {
                conn.disconnect()
            }
        }
        emptyMap()
    }

    suspend fun cancelKickClientL2(macAddress: String): RateLimitResult = withContext(Dispatchers.IO) {
        val mac = macAddress.lowercase().trim()
        if (!macRegex.matches(mac)) {
            return@withContext RateLimitResult(false, loc("Invalid MAC address.", "Geçersiz MAC adresi.", "MAC 地址无效。"))
        }
        val daemonResponse = postPocketdKick(JSONObject().put("mac", mac).put("cancel", true))
            ?: return@withContext RateLimitResult(false, loc("Could not reach pocketd service.", "pocketd servisine ulaşılamadı.", "无法连接 pocketd 服务。"))
        val (code, json) = daemonResponse
        if (code in 200..299 && json?.optBoolean("ok", false) == true) {
            val message = json.optString("message").ifBlank { loc("L2 kick guard removed.", "L2 uzaklaştırma koruması kaldırıldı.", "已移除 L2 踢出保护。") }
            RateLimitResult(true, message)
        } else {
            val err = json?.optString("error")?.takeIf { it.isNotBlank() } ?: loc("Could not remove L2 kick guard.", "L2 uzaklaştırma kaldırılamadı.", "无法移除 L2 踢出保护。")
            RateLimitResult(false, err)
        }
    }

    internal fun unescapeXmlEntities(raw: String): String {
        if (!raw.contains('&')) return raw
        return Regex("&(#x[0-9a-fA-F]+|#[0-9]+|quot|apos|lt|gt|amp);").replace(raw) { match ->
            when (val token = match.groupValues[1]) {
                "quot" -> "\""
                "apos" -> "'"
                "lt" -> "<"
                "gt" -> ">"
                "amp" -> "&"
                else -> {
                    val codePoint = if (token.startsWith("#x", ignoreCase = true)) {
                        token.substring(2).toIntOrNull(16)
                    } else {
                        token.substring(1).toIntOrNull(10)
                    }
                    if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                        String(Character.toChars(codePoint))
                    } else {
                        match.value
                    }
                }
            }
        }
    }

    internal fun escapeWifiQrField(raw: String): String = buildString(raw.length + 8) {
        for (ch in raw) {
            if (ch == '\\' || ch == ';' || ch == ',' || ch == '"' || ch == ':') {
                append('\\')
            }
            append(ch)
        }
    }

    internal fun parseWifiShareQr(xmlOut: String, fallbackSsid: String? = null): WifiShareQrData? {
        if (xmlOut.isBlank()) return null
        val rawWifiSsid = Regex("<string name=\"WifiSsid\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .find(xmlOut)?.groupValues?.getOrNull(1)
        val rawLegacySsid = Regex("<string name=\"SSID\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .find(xmlOut)?.groupValues?.getOrNull(1)
        val parsedXmlSsid = (rawWifiSsid ?: rawLegacySsid)?.let { raw ->
            val trimmed = raw.trim()
            val unwrapped = if (trimmed.startsWith("&quot;") && trimmed.endsWith("&quot;") && trimmed.length >= 12) {
                trimmed.substring(6, trimmed.length - 6)
            } else if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
                trimmed.substring(1, trimmed.length - 1)
            } else {
                trimmed
            }
            unescapeXmlEntities(unwrapped)
        }
        val ssid = parsedXmlSsid?.takeIf(String::isNotEmpty)
            ?: fallbackSsid?.takeIf(String::isNotEmpty)
            ?: return null

        val rawPass = Regex("<string name=\"(?:Passphrase|PreSharedKey)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .find(xmlOut)?.groupValues?.getOrNull(1)
            ?.let(::unescapeXmlEntities)
            .orEmpty()
        val securityValue = Regex("<int name=\"SecurityType\" value=\"(\\d+)\"")
            .find(xmlOut)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: if (rawPass.isEmpty()) 0 else 1
        val hidden = Regex("<boolean name=\"HiddenSSID\" value=\"true\"").containsMatchIn(xmlOut)

        val isOpen = securityValue == 0 || securityValue == 4
        if (!isOpen && rawPass.isEmpty()) return null

        val securityLabel = when (securityValue) {
            0, 4 -> loc("Open", "Açık", "开放")
            1 -> "WPA2-PSK"
            2 -> loc("WPA2 / WPA3", "WPA2 / WPA3", "WPA2 / WPA3")
            3 -> "WPA3-SAE"
            else -> "WPA2-PSK"
        }
        val qrAuthType = when (securityValue) {
            0, 4 -> "nopass"
            3 -> "SAE"
            else -> "WPA"
        }
        val qrPayload = buildString {
            append("WIFI:T:")
            append(qrAuthType)
            append(";S:")
            append(escapeWifiQrField(ssid))
            append(';')
            if (!isOpen) {
                append("P:")
                append(escapeWifiQrField(rawPass))
                append(';')
            }
            if (hidden) {
                append("H:true;")
            }
            append(';')
        }
        return WifiShareQrData(
            ssid = ssid,
            passphrase = if (isOpen) "" else rawPass,
            securityLabel = securityLabel,
            hidden = hidden,
            qrPayload = qrPayload,
        )
    }

    /**
     * Reads SoftAP SSID, security mode, and passphrase on-demand via root solely
     * to render an in-app Wi-Fi share QR code when explicitly requested by the user.
     */
    suspend fun readWifiShareQr(fallbackSsid: String? = null): WifiShareQrData? = withContext(Dispatchers.IO) {
        val xmlOut = runRootOutput(
            """
            if [ -r '$SOFTAP_XML' ]; then
                cat '$SOFTAP_XML'
            elif [ -r '$LEGACY_SOFTAP_XML' ]; then
                cat '$LEGACY_SOFTAP_XML'
            fi
            """.trimIndent(),
        ).orEmpty()
        parseWifiShareQr(xmlOut, fallbackSsid)
    }

    fun openSystemHotspotSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent("com.android.settings.TETHER_SETTINGS"),
            Intent("android.settings.TETHER_SETTINGS"),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching { context.startActivity(intent) }.isSuccess
            if (launched) return true
        }
        return false
    }

    private fun block(text: String, startMarker: String, endMarker: String): String {
        val start = text.indexOf(startMarker)
        if (start < 0) return ""
        val contentStart = text.indexOf('\n', start).let { if (it < 0) text.length else it + 1 }
        val end = text.indexOf(endMarker, contentStart).let { if (it < 0) text.length else it }
        return text.substring(contentStart, end)
    }

    private fun runRootResult(script: String): Pair<Boolean, String> = try {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        if (!process.waitFor(10, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            false to loc("Root command timed out.", "Root komutu zaman aşımına uğradı.", "Root 命令超时。")
        } else {
            val text = process.inputStream.bufferedReader().use { it.readText() }
            (process.exitValue() == 0) to text
        }
    } catch (e: Exception) {
        false to (e.message ?: loc("Could not run root command.", "Root komutu çalıştırılamadı.", "无法执行 Root 命令。"))
    }

    private fun runRootOutput(script: String): String? {
        val (ok, text) = runRootResult(script)
        return if (ok) text else null
    }
}
