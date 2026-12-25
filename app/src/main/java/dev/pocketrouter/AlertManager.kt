package dev.pocketrouter

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Client for `pocketd` event alerts (`127.0.0.1:47800/api/alerts`) and
 * local Android notification manager (80%/100% quota, WAN failover, recovery).
 */
object AlertManager {
    private const val BASE_URL = "http://127.0.0.1:47800"
    private const val TOKEN_HEADER = "X-Pocket-Token"
    private const val CHANNEL_ID = "pocket_router_alerts"
    private const val PREFS = "pocket_router_alerts_prefs"
    private const val LAST_TS_KEY = "last_notified_alert_ts"

    @Immutable
    data class AlertEvent(
        val id: String,
        val timestampMillis: Long,
        val kind: String,
        val severity: String,
        val title: String,
        val message: String,
        val subject: String,
        val webhookSent: Boolean,
        val webhookError: String,
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("id", id)
            .put("timestampMillis", timestampMillis)
            .put("kind", kind)
            .put("severity", severity)
            .put("title", title)
            .put("message", message)
            .put("subject", subject)
            .put("webhookSent", webhookSent)
            .put("webhookError", webhookError)
    }

    @Immutable
    data class AlertsSnapshot(
        val ok: Boolean,
        val entries: List<AlertEvent> = emptyList(),
        val error: String? = null,
    )

    suspend fun fetch(retryAuth: Boolean = true): AlertsSnapshot = withContext(Dispatchers.IO) {
        val token = ConntrackManager.readToken(forceRefresh = !retryAuth)
            ?: return@withContext AlertsSnapshot(false, error = loc("Could not read pocketd API token.", "pocketd API anahtarı okunamadı.", "无法读取 pocketd API 令牌。"))
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$BASE_URL/api/alerts").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3_000
                readTimeout = 3_000
                setRequestProperty(TOKEN_HEADER, token)
                setRequestProperty("X-Lang", AppLocale.locale().language)
            }
            val code = conn.responseCode
            if (code == 401 && retryAuth) return@withContext fetch(retryAuth = false)
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(body) }.getOrNull()
            if (code !in 200..299 || json == null) {
                return@withContext AlertsSnapshot(false, error = loc("Failed to load alerts (HTTP $code).", "Bildirimler alınamadı (HTTP $code).", "加载告警失败（HTTP $code）。"))
            }
            val list = mutableListOf<AlertEvent>()
            json.optJSONArray("entries")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    list += AlertEvent(
                        id = item.optString("id"),
                        timestampMillis = item.optLong("timestampMillis"),
                        kind = item.optString("kind"),
                        severity = item.optString("severity", "info"),
                        title = item.optString("title"),
                        message = item.optString("message"),
                        subject = item.optString("subject"),
                        webhookSent = item.optBoolean("webhookSent", false),
                        webhookError = item.optString("webhookError"),
                    )
                }
            }
            AlertsSnapshot(ok = true, entries = list)
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            AlertsSnapshot(false, error = loc("Could not reach pocketd: ${err.localizedMessage ?: "error"}", "pocketd erişilemedi: ${err.localizedMessage ?: "hata"}", "无法连接 pocketd：${err.localizedMessage ?: "错误"}"))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun clear(retryAuth: Boolean = true): RateLimitResult = withContext(Dispatchers.IO) {
        val token = ConntrackManager.readToken(forceRefresh = !retryAuth)
            ?: return@withContext RateLimitResult(false, loc("Could not read pocketd API token.", "pocketd API anahtarı okunamadı.", "无法读取 pocketd API 令牌。"))
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$BASE_URL/api/alerts/clear").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 3_000
                readTimeout = 3_000
                setRequestProperty(TOKEN_HEADER, token)
                setRequestProperty("X-Lang", AppLocale.locale().language)
                outputStream.use { it.write("{}".toByteArray(StandardCharsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code == 401 && retryAuth) return@withContext clear(retryAuth = false)
            if (code in 200..299) RateLimitResult(true, loc("Alert history cleared.", "Bildirim geçmişi temizlendi.", "告警历史已清除。"))
            else RateLimitResult(false, loc("Failed to clear alerts (HTTP $code).", "Temizlenemedi (HTTP $code).", "清除告警失败（HTTP $code）。"))
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            RateLimitResult(false, loc("Could not reach pocketd: ${err.localizedMessage ?: "error"}", "pocketd erişilemedi: ${err.localizedMessage ?: "hata"}", "无法连接 pocketd：${err.localizedMessage ?: "错误"}"))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun testWebhook(webhookUrl: String, retryAuth: Boolean = true): RateLimitResult =
        withContext(Dispatchers.IO) {
            val token = ConntrackManager.readToken(forceRefresh = !retryAuth)
                ?: return@withContext RateLimitResult(false, loc("Could not read pocketd API token.", "pocketd API anahtarı okunamadı.", "无法读取 pocketd API 令牌。"))
            val payload = JSONObject()
                .put("webhookUrl", webhookUrl.trim())
                .toString()
                .toByteArray(StandardCharsets.UTF_8)
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$BASE_URL/api/alerts/test").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 5_000
                    readTimeout = 6_000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty(TOKEN_HEADER, token)
                    setRequestProperty("X-Lang", AppLocale.locale().language)
                    outputStream.use { it.write(payload) }
                }
                val code = conn.responseCode
                if (code == 401 && retryAuth) return@withContext testWebhook(webhookUrl, retryAuth = false)
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                val ok = code in 200..299 && json?.optBoolean("ok", false) == true
                val msg = json?.optString("message")?.takeIf(String::isNotBlank)
                    ?: json?.optString("error")?.takeIf(String::isNotBlank)
                    ?: if (ok) loc("Test alert sent.", "Test bildirimi gönderildi.", "测试告警已发送。") else loc("Test failed (HTTP $code).", "Test başarısız (HTTP $code).", "测试失败（HTTP $code）。")
                RateLimitResult(ok, msg)
            } catch (err: CancellationException) {
                throw err
            } catch (err: Exception) {
                RateLimitResult(false, loc("Could not send test alert: ${err.localizedMessage ?: "error"}", "Test gönderilemedi: ${err.localizedMessage ?: "hata"}", "无法发送测试告警：${err.localizedMessage ?: "错误"}"))
            } finally {
                conn?.disconnect()
            }
        }

    fun notifyNewAlerts(context: Context, entries: List<AlertEvent>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val hasBaseline = prefs.contains(LAST_TS_KEY)
        val lastTs = prefs.getLong(LAST_TS_KEY, 0L)
        val newestTs = entries.maxOfOrNull { it.timestampMillis } ?: 0L
        if (!hasBaseline) {
            prefs.edit().putLong(LAST_TS_KEY, newestTs).apply()
            return
        }
        val fresh = entries.filter {
            it.timestampMillis > lastTs && it.kind != "unknown_client" // unknown_client already has its own notifier
        }.sortedBy { it.timestampMillis }
        if (fresh.isEmpty()) return
        prefs.edit().putLong(LAST_TS_KEY, newestTs).apply()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, loc("Router alerts", "Router uyarıları", "路由器告警"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = loc("Quota threshold (80%/100%) and WAN failover notifications", "Kota eşiği (%80/%100) ve WAN failover bildirimleri", "流量配额阈值（80%/100%）和 WAN 故障转移通知")
            },
        )
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fresh.takeLast(3).forEachIndexed { idx, ev ->
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_router_notif)
                .setContentTitle(ev.title)
                .setContentText(ev.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(ev.message))
                .setContentIntent(openIntent)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(9200 + idx, notif)
        }
    }
}
