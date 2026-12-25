package dev.pocketrouter

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Client for the `pocketd` local DNS proxy (`127.0.0.1:47800/api/dns/queries`) query log.
 */
object DnsQueryManager {
    private const val BASE_URL = "http://127.0.0.1:47800"
    private const val TOKEN_HEADER = "X-Pocket-Token"

    @Immutable
    data class DnsQueryEntry(
        val timestampMillis: Long,
        val clientIp: String,
        val clientMac: String,
        val domain: String,
        val qtype: String,
        val action: String,
        val reason: String,
        val latencyMs: Long,
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("timestampMillis", timestampMillis)
            .put("clientIp", clientIp)
            .put("clientMac", clientMac)
            .put("domain", domain)
            .put("qtype", qtype)
            .put("action", action)
            .put("reason", reason)
            .put("latencyMs", latencyMs)
    }

    @Immutable
    data class DnsQueriesSnapshot(
        val ok: Boolean,
        val running: Boolean = false,
        val listenPort: Int = 0,
        val upstreamMode: String = "",
        val upstreamTarget: String = "",
        val totalQueries: Long = 0L,
        val blockedQueries: Long = 0L,
        val localQueries: Long = 0L,
        val cachedQueries: Long = 0L,
        val rulesCount: Int = 0,
        val entries: List<DnsQueryEntry> = emptyList(),
        val error: String? = null,
    )

    suspend fun fetch(retryAuth: Boolean = true): DnsQueriesSnapshot = withContext(Dispatchers.IO) {
        val token = ConntrackManager.readToken(forceRefresh = !retryAuth)
            ?: return@withContext DnsQueriesSnapshot(
                ok = false,
                error = loc("Could not read pocketd API token.", "pocketd API anahtarı okunamadı.", "无法读取 pocketd API 令牌。"),
            )
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$BASE_URL/api/dns/queries").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3_000
                readTimeout = 3_000
                setRequestProperty(TOKEN_HEADER, token)
            }
            val code = conn.responseCode
            if (code == 401 && retryAuth) {
                return@withContext fetch(retryAuth = false)
            }
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(body) }.getOrNull()
            if (code !in 200..299 || json == null) {
                return@withContext DnsQueriesSnapshot(
                    ok = false,
                    error = loc("Could not fetch DNS query log (HTTP $code).", "DNS sorgu günlüğü alınamadı (HTTP $code).", "无法获取 DNS 查询日志（HTTP $code）。"),
                )
            }
            val list = mutableListOf<DnsQueryEntry>()
            json.optJSONArray("entries")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    list += DnsQueryEntry(
                        timestampMillis = item.optLong("timestampMillis"),
                        clientIp = item.optString("clientIp"),
                        clientMac = item.optString("clientMac").lowercase(),
                        domain = item.optString("domain"),
                        qtype = item.optString("qtype"),
                        action = item.optString("action"),
                        reason = item.optString("reason"),
                        latencyMs = item.optLong("latencyMs"),
                    )
                }
            }
            DnsQueriesSnapshot(
                ok = json.optBoolean("ok", true),
                running = json.optBoolean("running", false),
                listenPort = json.optInt("listenPort", 0),
                upstreamMode = json.optString("upstreamMode"),
                upstreamTarget = json.optString("upstreamTarget"),
                totalQueries = json.optLong("totalQueries", 0L),
                blockedQueries = json.optLong("blockedQueries", 0L),
                localQueries = json.optLong("localQueries", 0L),
                cachedQueries = json.optLong("cachedQueries", 0L),
                rulesCount = json.optInt("rulesCount", 0),
                entries = list,
            )
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            DnsQueriesSnapshot(
                ok = false,
                error = loc("Could not reach pocketd: ${err.localizedMessage ?: "connection error"}", "pocketd erişilemedi: ${err.localizedMessage ?: "bağlantı hatası"}", "无法连接 pocketd：${err.localizedMessage ?: "连接错误"}"),
            )
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun clear(retryAuth: Boolean = true): RateLimitResult = withContext(Dispatchers.IO) {
        val token = ConntrackManager.readToken(forceRefresh = !retryAuth)
            ?: return@withContext RateLimitResult(false, loc("Could not read pocketd API token.", "pocketd API anahtarı okunamadı.", "无法读取 pocketd API 令牌。"))
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$BASE_URL/api/dns/queries/clear").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 3_000
                readTimeout = 3_000
                setRequestProperty(TOKEN_HEADER, token)
                outputStream.use { it.write("{}".toByteArray()) }
            }
            val code = conn.responseCode
            if (code == 401 && retryAuth) {
                return@withContext clear(retryAuth = false)
            }
            if (code in 200..299) RateLimitResult(true, loc("DNS query log cleared.", "DNS sorgu günlüğü temizlendi.", "DNS 查询日志已清除。"))
            else RateLimitResult(false, loc("Could not clear query log (HTTP $code).", "Günlük temizlenemedi (HTTP $code).", "无法清除查询日志（HTTP $code）。"))
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            RateLimitResult(false, loc("Could not reach pocketd: ${err.localizedMessage ?: "connection error"}", "pocketd erişilemedi: ${err.localizedMessage ?: "bağlantı hatası"}", "无法连接 pocketd：${err.localizedMessage ?: "连接错误"}"))
        } finally {
            conn?.disconnect()
        }
    }
}
