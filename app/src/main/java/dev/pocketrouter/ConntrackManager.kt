package dev.pocketrouter

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Client for the `pocketd` local loopback (`127.0.0.1:47800`) conntrack API.
 * Lists active sessions and terminates them in one tap via Linux `NETLINK_NETFILTER`.
 */
object ConntrackManager {
    private const val BASE_URL = "http://127.0.0.1:47800"
    private const val TOKEN_PATH = "/data/adb/pocket-router/api.token"
    private const val TOKEN_HEADER = "X-Pocket-Token"

    @Volatile
    private var cachedToken: String? = null

    @Immutable
    data class LiveConnection(
        val protocol: String,
        val state: String,
        val srcIp: String,
        val srcPort: Int,
        val dstIp: String,
        val dstPort: Int,
        val txBytes: Long,
        val rxBytes: Long,
        val txPackets: Long,
        val rxPackets: Long,
        val ttlSeconds: Int,
        val clientMac: String,
        val assured: Boolean,
    ) {
        val totalBytes: Long
            get() = txBytes + rxBytes

        fun serviceLabel(): String? = when (dstPort) {
            443 -> if (protocol == "udp") "QUIC" else "HTTPS"
            80 -> "HTTP"
            53 -> "DNS"
            853 -> "DoT"
            22 -> "SSH"
            445 -> "SMB"
            3389 -> "RDP"
            5223, 5228 -> "Push"
            1883, 8883 -> "MQTT"
            123 -> "NTP"
            else -> null
        }

        fun toJson(): JSONObject = JSONObject()
            .put("protocol", protocol)
            .put("state", state)
            .put("srcIp", srcIp)
            .put("srcPort", srcPort)
            .put("dstIp", dstIp)
            .put("dstPort", dstPort)
            .put("txBytes", txBytes)
            .put("rxBytes", rxBytes)
            .put("txPackets", txPackets)
            .put("rxPackets", rxPackets)
            .put("ttlSeconds", ttlSeconds)
            .put("clientMac", clientMac)
            .put("assured", assured)
            .apply { serviceLabel()?.let { put("service", it) } }
    }

    @Immutable
    data class ConntrackSnapshot(
        val ok: Boolean,
        val accountingEnabled: Boolean = false,
        val hotspotInterface: String = "",
        val totalCount: Int = 0,
        val entries: List<LiveConnection> = emptyList(),
        val error: String? = null,
    )

    internal fun readToken(forceRefresh: Boolean = false): String? {
        if (!forceRefresh) {
            cachedToken?.takeIf { it.isNotBlank() }?.let { return it }
        }
        val token = runCatching {
            val process = ProcessBuilder("su", "-c", "[ -r '$TOKEN_PATH' ] && cat '$TOKEN_PATH' || true")
                .redirectErrorStream(true)
                .start()
            val out = process.inputStream.bufferedReader().use { it.readText() }.trim()
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return@runCatching null
            }
            out.lineSequence().lastOrNull { it.isNotBlank() }?.trim()
                ?.takeIf { it.matches(Regex("^[0-9a-fA-F]{32,128}$")) }
        }.getOrNull()
        cachedToken = token
        return token
    }

    suspend fun fetch(clientMac: String? = null, retryAuth: Boolean = true): ConntrackSnapshot =
        withContext(Dispatchers.IO) {
            val token = readToken(forceRefresh = !retryAuth)
                ?: return@withContext ConntrackSnapshot(
                    ok = false,
                    error = loc(
                        "Could not read pocketd API token. Check that the Core service is up to date.",
                        "pocketd API anahtarı okunamadı. Core servisi güncel mi kontrol et.",
                        "无法读取 pocketd API 令牌。请检查 Core 服务是否为最新版本。",
                    ),
                )
            val query = clientMac?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let {
                "?mac=${URLEncoder.encode(it, StandardCharsets.UTF_8.name())}"
            }.orEmpty()
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$BASE_URL/api/conntrack$query").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3_000
                    readTimeout = 3_000
                    setRequestProperty(TOKEN_HEADER, token)
                }
                val code = conn.responseCode
                if (code == 401 && retryAuth) {
                    cachedToken = null
                    return@withContext fetch(clientMac, retryAuth = false)
                }
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code !in 200..299 || json == null) {
                    return@withContext ConntrackSnapshot(
                        ok = false,
                        error = json?.optString("error")?.takeIf(String::isNotBlank)
                            ?: loc("Failed to load connection list (HTTP $code).", "Bağlantı listesi alınamadı (HTTP $code).", "加载连接列表失败（HTTP $code）。"),
                    )
                }
                val list = mutableListOf<LiveConnection>()
                json.optJSONArray("entries")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        list += LiveConnection(
                            protocol = item.optString("protocol"),
                            state = item.optString("state"),
                            srcIp = item.optString("srcIp"),
                            srcPort = item.optInt("srcPort"),
                            dstIp = item.optString("dstIp"),
                            dstPort = item.optInt("dstPort"),
                            txBytes = item.optLong("txBytes"),
                            rxBytes = item.optLong("rxBytes"),
                            txPackets = item.optLong("txPackets"),
                            rxPackets = item.optLong("rxPackets"),
                            ttlSeconds = item.optInt("ttlSeconds"),
                            clientMac = item.optString("clientMac").lowercase(),
                            assured = item.optBoolean("assured"),
                        )
                    }
                }
                ConntrackSnapshot(
                    ok = json.optBoolean("ok", true),
                    accountingEnabled = json.optBoolean("accountingEnabled", false),
                    hotspotInterface = json.optString("hotspotInterface"),
                    totalCount = json.optInt("totalCount", list.size),
                    entries = list,
                    error = json.optString("error").takeIf(String::isNotBlank),
                )
            } catch (err: CancellationException) {
                throw err
            } catch (err: Exception) {
                ConntrackSnapshot(
                    ok = false,
                    error = loc(
                        "Could not reach pocketd: ${err.localizedMessage ?: "service may be stopped"}",
                        "pocketd erişilemedi: ${err.localizedMessage ?: "servis kapalı olabilir"}",
                        "无法连接 pocketd：${err.localizedMessage ?: "服务可能已停止"}",
                    ),
                )
            } finally {
                conn?.disconnect()
            }
        }

    suspend fun kill(
        protocol: String,
        srcIp: String,
        srcPort: Int,
        dstIp: String,
        dstPort: Int,
        retryAuth: Boolean = true,
    ): RateLimitResult = withContext(Dispatchers.IO) {
        val token = readToken(forceRefresh = !retryAuth)
            ?: return@withContext RateLimitResult(false, loc("Could not read pocketd API token.", "pocketd API anahtarı okunamadı.", "无法读取 pocketd API 令牌。"))
        val payload = JSONObject()
            .put("protocol", protocol.lowercase())
            .put("srcIp", srcIp.trim())
            .put("srcPort", srcPort)
            .put("dstIp", dstIp.trim())
            .put("dstPort", dstPort)
            .toString()
            .toByteArray(StandardCharsets.UTF_8)
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$BASE_URL/api/conntrack/kill").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 3_000
                readTimeout = 3_000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty(TOKEN_HEADER, token)
                setRequestProperty("X-Lang", AppLocale.locale().language)
                outputStream.use { it.write(payload) }
            }
            val code = conn.responseCode
            if (code == 401 && retryAuth) {
                cachedToken = null
                return@withContext kill(protocol, srcIp, srcPort, dstIp, dstPort, retryAuth = false)
            }
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(body) }.getOrNull()
            val ok = code in 200..299 && (json?.optBoolean("ok", false) == true)
            val msg = json?.optString("message")?.takeIf(String::isNotBlank)
                ?: json?.optString("error")?.takeIf(String::isNotBlank)
                ?: if (ok) loc("Connection terminated.", "Bağlantı sonlandırıldı.", "连接已终止。") else loc("Could not terminate connection (HTTP $code).", "Bağlantı sonlandırılamadı (HTTP $code).", "无法终止连接（HTTP $code）。")
            RateLimitResult(ok, msg)
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            RateLimitResult(false, loc("Could not reach pocketd: ${err.localizedMessage ?: "connection error"}", "pocketd erişilemedi: ${err.localizedMessage ?: "bağlantı hatası"}", "无法连接 pocketd：${err.localizedMessage ?: "连接错误"}"))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun kill(entry: LiveConnection): RateLimitResult =
        kill(entry.protocol, entry.srcIp, entry.srcPort, entry.dstIp, entry.dstPort)
}
