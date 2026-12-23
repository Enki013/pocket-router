package dev.pocketrouter

import android.content.Context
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

    suspend fun fetchStatus(): WebPanelStatus? = withContext(Dispatchers.IO) {
        val (code, json) = request("GET", "/api/webpanel/status", null) ?: return@withContext null
        if (code !in 200..299 || json == null) return@withContext null
        parseStatus(json)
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

    private fun parseStatus(json: JSONObject): WebPanelStatus = WebPanelStatus(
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
    )

    private fun request(method: String, path: String, payload: JSONObject?): Pair<Int, JSONObject?>? {
        var token = ConntrackManager.readToken() ?: return null
        repeat(2) { attempt ->
            val conn = try {
                (URL("$BASE_URL$path").openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    connectTimeout = 2_000
                    readTimeout = 4_000
                    setRequestProperty(TOKEN_HEADER, token)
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
