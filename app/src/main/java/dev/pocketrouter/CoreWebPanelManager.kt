package dev.pocketrouter

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

@Immutable
data class WebPanelStatus(
    val running: Boolean = false,
    val enabled: Boolean = false,
    val autoStart: Boolean = false,
    val port: Int = CoreWebPanelManager.DEFAULT_PORT,
    val tlsEnabled: Boolean = false,
    val passwordConfigured: Boolean = false,
    val url: String? = null,
    val localUrl: String? = null,
    val interfaceName: String? = null,
    val ipAddress: String? = null,
    val certFingerprint: String? = null,
    val error: String? = null,
    val mutationRevision: Long = 0L,
    val hotspotActive: Boolean = false,
)

@Immutable
data class HotspotLastBootState(
    val bootId: String = "",
    val done: Boolean = false,
    val result: String = "",
    val attempts: Int = 0,
    val interfaceName: String? = null,
    val lastError: String? = null,
    val timestampMillis: Long = 0L,
)

@Immutable
data class HotspotBootStatus(
    val autoStartOnBoot: Boolean = false,
    val delaySeconds: Int = CoreWebPanelManager.DEFAULT_HOTSPOT_BOOT_DELAY,
    val helperAvailable: Boolean = false,
    val lastBoot: HotspotLastBootState? = null,
    val error: String? = null,
)

@Immutable
data class HotspotToggleResult(
    val ok: Boolean,
    val action: String,
    val active: Boolean = false,
    val pending: Boolean = false,
    val interfaceName: String? = null,
    val message: String? = null,
    val error: String? = null,
)

@Immutable
data class DeviceBatteryHealth(
    val available: Boolean = false,
    val hasLevel: Boolean = false,
    val level: Int = 0,
    val status: String = "unknown",
    val plugged: String = "none",
    val health: String = "",
    val tempC: Double = 0.0,
    val hasTemp: Boolean = false,
    val voltageMv: Int = 0,
    val currentMa: Int = 0,
)

@Immutable
data class DeviceThermalHealth(
    val available: Boolean = false,
    val batteryTempC: Double = 0.0,
    val hasBattery: Boolean = false,
    val cpuTempC: Double = 0.0,
    val hasCpu: Boolean = false,
    val maxTempC: Double = 0.0,
    val maxZone: String = "",
    val status: String = "normal",
)

@Immutable
data class DeviceCellularHealth(
    val available: Boolean = false,
    val operator: String = "",
    val networkType: String = "",
    val rawTech: String = "",
    val dataConnected: Boolean = false,
    val roaming: Boolean = false,
    val level: Int = 0,
    val rsrpDbm: Int = 0,
    val hasRsrp: Boolean = false,
    val rsrqDb: Int = 0,
    val hasRsrq: Boolean = false,
    val sinrDb: Int = 0,
    val hasSinr: Boolean = false,
    val rssiDbm: Int = 0,
    val hasRssi: Boolean = false,
    val band: String = "",
    val bands: List<String> = emptyList(),
    val bandwidthMhz: Int = 0,
    val channelNumber: Int = 0,
    val carrierAgg: Boolean = false,
    val signalQuality: String = "",
)

@Immutable
data class DeviceHealthSnapshot(
    val ok: Boolean = false,
    val collectedAtMillis: Long = 0L,
    val uptimeSeconds: Long = 0L,
    val battery: DeviceBatteryHealth = DeviceBatteryHealth(),
    val thermal: DeviceThermalHealth = DeviceThermalHealth(),
    val cellular: DeviceCellularHealth = DeviceCellularHealth(),
)

/**
 * Manages the embedded Web Admin Panel inside `pocketd` via the `127.0.0.1:47800`
 * loopback API and synchronizes shared device names and the audit log.
 */
object CoreWebPanelManager {
    private const val BASE_URL = "http://127.0.0.1:47800"
    private const val TOKEN_HEADER = "X-Pocket-Token"
    private const val LEGACY_PREFS = "pocket_router_web_panel"
    private const val MIGRATION_FLAG = "migrated_to_core_v1"
    const val DEFAULT_PORT = 8080
    const val DEFAULT_HOTSPOT_BOOT_DELAY = 8
    const val MAX_HOTSPOT_BOOT_DELAY = 120

    suspend fun fetchStatus(): WebPanelStatus? = withContext(Dispatchers.IO) {
        val (code, json) = request("GET", "/api/webpanel/status", null) ?: return@withContext null
        if (code !in 200..299 || json == null) return@withContext null
        parseStatus(json)
    }

    suspend fun fetchDeviceHealth(): DeviceHealthSnapshot? = withContext(Dispatchers.IO) {
        val (code, json) = request("GET", "/api/device/health", null) ?: return@withContext null
        if (code !in 200..299 || json == null) return@withContext null
        parseDeviceHealth(json)
    }

    fun readLocalBatteryFallback(context: Context): DeviceHealthSnapshot? {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) ((level * 100) / scale).coerceIn(0, 100) else return null
        val statusCode = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val status = when (statusCode) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "not_charging"
            else -> "unknown"
        }
        val pluggedCode = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val plugged = when {
            (pluggedCode and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> "ac"
            (pluggedCode and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> "usb"
            (pluggedCode and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> "wireless"
            else -> "none"
        }
        val rawTemp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        val hasTemp = rawTemp in 1..1200
        val tempC = if (hasTemp) rawTemp / 10.0 else 0.0
        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0).coerceAtLeast(0)
        val thStatus = when {
            hasTemp && tempC >= 46.0 -> "critical"
            hasTemp && tempC >= 42.0 -> "hot"
            hasTemp && tempC >= 38.0 -> "warm"
            else -> "normal"
        }
        return DeviceHealthSnapshot(
            ok = true,
            collectedAtMillis = System.currentTimeMillis(),
            uptimeSeconds = SystemClock.elapsedRealtime() / 1000L,
            battery = DeviceBatteryHealth(
                available = true,
                hasLevel = level >= 0,
                level = pct,
                status = status,
                plugged = plugged,
                tempC = tempC,
                hasTemp = hasTemp,
                voltageMv = voltageMv,
            ),
            thermal = DeviceThermalHealth(
                available = hasTemp,
                batteryTempC = tempC,
                hasBattery = hasTemp,
                maxTempC = tempC,
                maxZone = if (hasTemp) "battery" else "",
                status = thStatus,
            ),
        )
    }

    suspend fun updateConfig(
        enabled: Boolean? = null,
        autoStart: Boolean? = null,
        port: Int? = null,
        tlsEnabled: Boolean? = null,
        password: String? = null,
        passwordSalt: String? = null,
        passwordHash: String? = null,
        regenerateCert: Boolean = false,
        invalidateSessions: Boolean = false,
    ): Pair<Boolean, WebPanelStatus> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            enabled?.let { put("enabled", it) }
            autoStart?.let { put("autoStart", it) }
            port?.let { put("port", it) }
            tlsEnabled?.let { put("tlsEnabled", it) }
            password?.let { put("password", it) }
            passwordSalt?.let { put("passwordSalt", it) }
            passwordHash?.let { put("passwordHash", it) }
            if (regenerateCert) put("regenerateCert", true)
            if (invalidateSessions) put("invalidateSessions", true)
        }
        val (code, json) = request("POST", "/api/webpanel/config", payload)
            ?: return@withContext (false to WebPanelStatus(error = loc("Could not reach pocketd service. Make sure the Core module is running.", "pocketd servisine erişilemedi. Core modülünün çalıştığından emin ol.", "无法连接 pocketd 服务。请确保 Core 模块正在运行。")))
        val status = json?.let(::parseStatus) ?: WebPanelStatus(error = loc("Could not read response (HTTP $code).", "Yanıt okunamadı (HTTP $code).", "无法读取响应（HTTP $code）。"))
        (code in 200..299 && (json?.optBoolean("ok", false) == true)) to status
    }

    suspend fun migrateLegacyPrefsIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(MIGRATION_FLAG, false)) return@withContext
        val current = fetchStatus() ?: return@withContext
        val salt = prefs.getString("admin_salt", null)?.takeIf(String::isNotBlank)
        val hash = prefs.getString("admin_hash", null)?.takeIf(String::isNotBlank)
        val port = prefs.getInt("listen_port", DEFAULT_PORT).takeIf { it in 1024..65535 } ?: DEFAULT_PORT
        val autoStart = prefs.getBoolean("auto_start", false)
        val tlsEnabled = prefs.getBoolean("tls_enabled", false)

        val needMigrate = (!current.passwordConfigured && salt != null && hash != null) ||
            (port != DEFAULT_PORT && current.port == DEFAULT_PORT) ||
            (autoStart && !current.autoStart) ||
            (tlsEnabled && !current.tlsEnabled)

        if (needMigrate) {
            val (ok, _) = updateConfig(
                autoStart = if (autoStart) true else null,
                port = if (port != DEFAULT_PORT) port else null,
                tlsEnabled = if (tlsEnabled) true else null,
                passwordSalt = if (!current.passwordConfigured) salt else null,
                passwordHash = if (!current.passwordConfigured) hash else null,
            )
            if (!ok) return@withContext
        }

        // Migrate device names into Core so Web Panel displays them immediately.
        val localNames = loadSavedDeviceNames(context)
        if (localNames.isNotEmpty()) {
            val payload = JSONObject().put("replace", JSONObject().apply {
                localNames.forEach { (mac, name) -> put(mac, name) }
            })
            request("POST", "/api/device-names", payload)
        }
        prefs.edit().putBoolean(MIGRATION_FLAG, true).apply()
    }

    suspend fun syncDeviceName(mac: String, name: String?) = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("mac", mac.lowercase().trim())
            .put("name", name.orEmpty().trim())
        request("POST", "/api/device-names", payload)
    }

    suspend fun fetchDeviceNames(): Map<String, String>? = withContext(Dispatchers.IO) {
        val (code, json) = request("GET", "/api/device-names", null) ?: return@withContext null
        if (code !in 200..299 || json == null) return@withContext null
        val obj = json.optJSONObject("names") ?: return@withContext emptyMap()
        buildMap {
            obj.keys().forEach { key ->
                val v = obj.optString(key).trim()
                if (v.isNotEmpty()) put(key.lowercase(), v)
            }
        }
    }

    suspend fun recordAudit(source: String, action: String, detail: String, success: Boolean) = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("source", source)
            .put("action", action)
            .put("detail", detail)
            .put("success", success)
        request("POST", "/api/audit/record", payload)
    }

    suspend fun fetchAudit(limit: Int = 60): List<AuditLogManager.AuditEntry>? = withContext(Dispatchers.IO) {
        val (code, json) = request("GET", "/api/audit?limit=${limit.coerceIn(1, 120)}", null) ?: return@withContext null
        if (code !in 200..299 || json == null) return@withContext null
        val arr = json.optJSONArray("entries") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                add(
                    AuditLogManager.AuditEntry(
                        timestampMillis = item.optLong("timestampMillis", 0L),
                        source = item.optString("source", "Core"),
                        action = item.optString("action", ""),
                        detail = item.optString("detail", ""),
                        success = item.optBoolean("success", true),
                    ),
                )
            }
        }
    }

    suspend fun clearLogs(target: String = "audit"): Boolean = withContext(Dispatchers.IO) {
        val (code, json) = request("POST", "/api/logs/clear", JSONObject().put("target", target))
            ?: return@withContext false
        code in 200..299 && (json?.optBoolean("ok", false) == true)
    }

    suspend fun fetchHotspotBootStatus(): HotspotBootStatus? = withContext(Dispatchers.IO) {
        val (code, json) = request("GET", "/api/hotspot/autostart", null) ?: return@withContext null
        if (code !in 200..299 || json == null) return@withContext null
        parseHotspotBootStatus(json)
    }

    suspend fun updateHotspotBootConfig(
        autoStartOnBoot: Boolean? = null,
        delaySeconds: Int? = null,
    ): Pair<Boolean, HotspotBootStatus> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            autoStartOnBoot?.let { put("autoStartOnBoot", it) }
            delaySeconds?.let { put("delaySeconds", it.coerceIn(0, MAX_HOTSPOT_BOOT_DELAY)) }
        }
        val (code, json) = request("POST", "/api/hotspot/autostart", payload)
            ?: return@withContext (false to HotspotBootStatus(error = loc("Could not reach pocketd service. Make sure the Core module is running.", "pocketd servisine erişilemedi. Core modülünün çalıştığından emin ol.", "无法连接 pocketd 服务。请确保 Core 模块正在运行。")))
        val status = json?.let(::parseHotspotBootStatus)
            ?: HotspotBootStatus(error = loc("Could not read response (HTTP $code).", "Yanıt okunamadı (HTTP $code).", "无法读取响应（HTTP $code）。"))
        val ok = code in 200..299 && (json?.optBoolean("ok", false) == true)
        ok to status
    }

    suspend fun toggleHotspot(action: String): HotspotToggleResult = withContext(Dispatchers.IO) {
        val normalized = action.trim().lowercase()
        val payload = JSONObject().put("action", normalized)
        val (code, json) = request(
            "POST",
            "/api/hotspot/toggle",
            payload,
            readTimeoutMs = if (normalized == "restart") 30_000 else 20_000,
        )
            ?: return@withContext HotspotToggleResult(
                ok = false,
                action = normalized,
                error = loc("Could not reach pocketd service. Make sure the Core module is running.", "pocketd servisine erişilemedi. Core modülünün çalıştığından emin ol.", "无法连接 pocketd 服务。请确保 Core 模块正在运行。"),
            )
        parseHotspotToggleResult(normalized, code, json)
    }

    internal fun parseStatus(json: JSONObject): WebPanelStatus = WebPanelStatus(
        running = json.optBoolean("running", false),
        enabled = json.optBoolean("enabled", false),
        autoStart = json.optBoolean("autoStart", false),
        port = json.optInt("port", DEFAULT_PORT).takeIf { it in 1024..65535 } ?: DEFAULT_PORT,
        tlsEnabled = json.optBoolean("tlsEnabled", false),
        passwordConfigured = json.optBoolean("passwordConfigured", false),
        url = json.optString("url").takeIf(String::isNotBlank),
        localUrl = json.optString("localUrl").takeIf(String::isNotBlank),
        interfaceName = json.optString("interfaceName").takeIf(String::isNotBlank),
        ipAddress = json.optString("ipAddress").takeIf(String::isNotBlank),
        certFingerprint = json.optString("certFingerprint").takeIf(String::isNotBlank),
        error = json.optString("error").takeIf(String::isNotBlank),
        mutationRevision = json.optLong("mutationRevision", 0L),
        hotspotActive = json.optBoolean("hotspotActive", false),
    )

    internal fun parseHotspotBootStatus(json: JSONObject): HotspotBootStatus {
        val lastObj = json.optJSONObject("lastBoot")
        val lastBoot = lastObj?.let {
            HotspotLastBootState(
                bootId = it.optString("bootId"),
                done = it.optBoolean("done", false),
                result = it.optString("result"),
                attempts = it.optInt("attempts", 0),
                interfaceName = it.optString("interface").takeIf(String::isNotBlank),
                lastError = it.optString("lastError").takeIf(String::isNotBlank),
                timestampMillis = it.optLong("timestampMillis", 0L),
            )
        }
        return HotspotBootStatus(
            autoStartOnBoot = json.optBoolean("autoStartOnBoot", false),
            delaySeconds = json.optInt("delaySeconds", DEFAULT_HOTSPOT_BOOT_DELAY).coerceIn(0, MAX_HOTSPOT_BOOT_DELAY),
            helperAvailable = json.optBoolean("helperAvailable", false),
            lastBoot = lastBoot,
            error = json.optString("error").takeIf(String::isNotBlank),
        )
    }

    internal fun parseHotspotToggleResult(action: String, code: Int, json: JSONObject?): HotspotToggleResult =
        HotspotToggleResult(
            ok = code in 200..299 && (json?.optBoolean("ok", false) == true),
            action = json?.optString("action")?.takeIf(String::isNotBlank) ?: action,
            active = json?.optBoolean("active", false) == true,
            pending = json?.optBoolean("pending", false) == true,
            interfaceName = json?.optString("interface")?.takeIf(String::isNotBlank),
            message = json?.optString("message")?.takeIf(String::isNotBlank),
            error = json?.optString("error")?.takeIf(String::isNotBlank)
                ?: if (code !in 200..299) loc("Request failed (HTTP $code).", "İstek başarısız (HTTP $code).", "请求失败（HTTP $code）。") else null,
        )

    private fun parseDeviceHealth(json: JSONObject): DeviceHealthSnapshot {
        val batObj = json.optJSONObject("battery")
        val thObj = json.optJSONObject("thermal")
        val cellObj = json.optJSONObject("cellular")
        val bandsArr = cellObj?.optJSONArray("bands")
        val bands = buildList {
            if (bandsArr != null) {
                for (i in 0 until bandsArr.length()) {
                    val b = bandsArr.optString(i).trim()
                    if (b.isNotEmpty()) add(b)
                }
            }
        }
        return DeviceHealthSnapshot(
            ok = json.optBoolean("ok", false),
            collectedAtMillis = json.optLong("collectedAtMillis", 0L),
            uptimeSeconds = json.optLong("uptimeSeconds", 0L),
            battery = if (batObj != null) {
                DeviceBatteryHealth(
                    available = batObj.optBoolean("available", false),
                    hasLevel = if (batObj.has("hasLevel")) batObj.optBoolean("hasLevel", false) else batObj.optBoolean("available", false),
                    level = batObj.optInt("level", 0),
                    status = batObj.optString("status", "unknown"),
                    plugged = batObj.optString("plugged", "none"),
                    health = batObj.optString("health", ""),
                    tempC = batObj.optDouble("tempC", 0.0),
                    hasTemp = batObj.optBoolean("hasTemp", false),
                    voltageMv = batObj.optInt("voltageMv", 0),
                    currentMa = batObj.optInt("currentMa", 0),
                )
            } else {
                DeviceBatteryHealth()
            },
            thermal = if (thObj != null) {
                DeviceThermalHealth(
                    available = thObj.optBoolean("available", false),
                    batteryTempC = thObj.optDouble("batteryTempC", 0.0),
                    hasBattery = thObj.optBoolean("hasBattery", false),
                    cpuTempC = thObj.optDouble("cpuTempC", 0.0),
                    hasCpu = thObj.optBoolean("hasCpu", false),
                    maxTempC = thObj.optDouble("maxTempC", 0.0),
                    maxZone = thObj.optString("maxZone", ""),
                    status = thObj.optString("status", "normal"),
                )
            } else {
                DeviceThermalHealth()
            },
            cellular = if (cellObj != null) {
                DeviceCellularHealth(
                    available = cellObj.optBoolean("available", false),
                    operator = cellObj.optString("operator", ""),
                    networkType = cellObj.optString("networkType", ""),
                    rawTech = cellObj.optString("rawTech", ""),
                    dataConnected = cellObj.optBoolean("dataConnected", false),
                    roaming = cellObj.optBoolean("roaming", false),
                    level = cellObj.optInt("level", 0),
                    rsrpDbm = cellObj.optInt("rsrpDbm", 0),
                    hasRsrp = cellObj.optBoolean("hasRsrp", false),
                    rsrqDb = cellObj.optInt("rsrqDb", 0),
                    hasRsrq = cellObj.optBoolean("hasRsrq", false),
                    sinrDb = cellObj.optInt("sinrDb", 0),
                    hasSinr = cellObj.optBoolean("hasSinr", false),
                    rssiDbm = cellObj.optInt("rssiDbm", 0),
                    hasRssi = cellObj.optBoolean("hasRssi", false),
                    band = cellObj.optString("band", ""),
                    bands = bands,
                    bandwidthMhz = cellObj.optInt("bandwidthMhz", 0),
                    channelNumber = cellObj.optInt("channelNumber", 0),
                    carrierAgg = cellObj.optBoolean("carrierAgg", false),
                    signalQuality = cellObj.optString("signalQuality", ""),
                )
            } else {
                DeviceCellularHealth()
            },
        )
    }

    private fun currentLangHeader(): String = when {
        AppLocale.isChinese() -> "zh"
        AppLocale.isTurkish() -> "tr"
        else -> "en"
    }

    private fun request(
        method: String,
        path: String,
        payload: JSONObject?,
        readTimeoutMs: Int = 4_000,
    ): Pair<Int, JSONObject?>? {
        var token = ConntrackManager.readToken() ?: return null
        repeat(2) { attempt ->
            val conn = try {
                (URL("$BASE_URL$path").openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    connectTimeout = 2_000
                    readTimeout = readTimeoutMs
                    setRequestProperty(TOKEN_HEADER, token)
                    setRequestProperty("X-Lang", currentLangHeader())
                    if (payload != null) {
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    }
                }
            } catch (_: Exception) {
                return null
            }
            try {
                if (payload != null) {
                    conn.outputStream.use { it.write(payload.toString().toByteArray(StandardCharsets.UTF_8)) }
                }
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_UNAUTHORIZED && attempt == 0) {
                    token = ConntrackManager.readToken(forceRefresh = true) ?: return null
                    return@repeat
                }
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                val json = raw.takeIf(String::isNotBlank)?.let { runCatching { JSONObject(it) }.getOrNull() }
                return code to json
            } catch (_: Exception) {
                return null
            } finally {
                conn.disconnect()
            }
        }
        return null
    }
}
