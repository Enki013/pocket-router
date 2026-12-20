package dev.pocketrouter

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Kullanım geçmişi: daemon'ın tuttuğu saatlik (son 24 saat) ve günlük (son 30
 * gün) trafik kovalarının uygulama tarafındaki okuyucusu ve CSV üreticisi.
 */
object UsageHistory {
    private const val BASE = "/data/adb/pocket-router"

    @Immutable
    data class Bucket(val key: String, val downloadBytes: Long, val uploadBytes: Long) {
        val totalBytes: Long get() = downloadBytes + uploadBytes
    }

    @Immutable
    data class Snapshot(
        val hourly: List<Bucket> = emptyList(),
        val daily: List<Bucket> = emptyList(),
    ) {
        val hasData: Boolean get() = hourly.isNotEmpty() || daily.isNotEmpty()
        val totalBytes: Long get() = daily.sumOf { it.totalBytes }
    }

    suspend fun read(): Snapshot? = withContext(Dispatchers.IO) {
        val raw = runRootOutput("cat '$BASE/usage_history.json' 2>/dev/null") ?: return@withContext null
        parse(raw)
    }

    internal fun parse(raw: String): Snapshot? {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return Snapshot(
            hourly = parseBuckets(json.optJSONArray("hourly")),
            daily = parseBuckets(json.optJSONArray("daily")),
        )
    }

    private fun parseBuckets(array: JSONArray?): List<Bucket> {
        if (array == null) return emptyList()
        val buckets = mutableListOf<Bucket>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val key = item.optString("key").takeIf(String::isNotBlank) ?: continue
            buckets += Bucket(
                key = key,
                downloadBytes = item.optLong("downloadBytes", 0L).coerceAtLeast(0L),
                uploadBytes = item.optLong("uploadBytes", 0L).coerceAtLeast(0L),
            )
        }
        return buckets.sortedBy { it.key }
    }

    /** CSV: her kova için kapsam, anahtar, indirme, yükleme, toplam bayt. */
    fun toCsv(
        snapshot: Snapshot,
        clientStates: Map<String, QuotaState>,
        deviceNames: Map<String, String> = emptyMap(),
    ): String {
        val builder = StringBuilder()
        builder.append("kapsam,anahtar,indirme_bayt,yukleme_bayt,toplam_bayt\n")
        snapshot.hourly.forEach { bucket ->
            builder.append("saatlik,").append(csvField(bucket.key)).append(',')
                .append(bucket.downloadBytes).append(',').append(bucket.uploadBytes).append(',')
                .append(bucket.totalBytes).append('\n')
        }
        snapshot.daily.forEach { bucket ->
            builder.append("gunluk,").append(csvField(bucket.key)).append(',')
                .append(bucket.downloadBytes).append(',').append(bucket.uploadBytes).append(',')
                .append(bucket.totalBytes).append('\n')
        }
        if (clientStates.isNotEmpty()) {
            builder.append('\n')
            builder.append("mac,ad,indirme_bayt,yukleme_bayt,toplam_bayt,kota_bayt,kota_donemi,durum\n")
            clientStates.values.sortedBy { it.macAddress }.forEach { state ->
                val mac = state.macAddress.orEmpty()
                builder.append(csvField(mac)).append(',')
                    .append(csvField(deviceNames[mac.lowercase()].orEmpty())).append(',')
                    .append(state.downloadedBytes).append(',')
                    .append(state.uploadedBytes).append(',')
                    .append(state.lifetimeUsedBytes).append(',')
                    .append(state.quotaBytes).append(',')
                    .append(csvField(state.quotaPeriod.key)).append(',')
                    .append(csvField(if (state.exhausted) "exhausted" else "active")).append('\n')
            }
        }
        return builder.toString()
    }

    fun defaultFileName(prefix: String = "pocket-router-kullanim"): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date())
        return "$prefix-$stamp.csv"
    }

    private fun csvField(value: String): String {
        // Elektronik tablolarda formül olarak yorumlanmasın diye =,+,-,@ ile
        // başlayan kullanıcı metinleri (cihaz adları) tırnak işaretiyle korunur.
        val guarded = if (value.firstOrNull() in setOf('=', '+', '-', '@')) "'$value" else value
        val needsQuotes = guarded.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuotes) return guarded
        return '"' + guarded.replace("\"", "\"\"") + '"'
    }

    private fun runRootOutput(script: String): String? = try {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        if (!process.waitFor(10, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            null
        } else {
            val text = process.inputStream.bufferedReader().use { it.readText() }
            if (process.exitValue() == 0) text else null
        }
    } catch (_: Exception) {
        null
    }
}
