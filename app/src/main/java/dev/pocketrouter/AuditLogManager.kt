package dev.pocketrouter

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Local audit log storing important policy, quota reset, and recovery actions
 * performed from the app and web panel strictly on-device (`filesDir/audit_log.json`).
 */
object AuditLogManager {
    private const val FILE_NAME = "audit_log.json"
    private const val MAX_ENTRIES = 120
    private const val BASE = "/data/adb/pocket-router"
    private val lock = Any()

    @Immutable
    data class AuditEntry(
        val timestampMillis: Long,
        val source: String,
        val action: String,
        val detail: String,
        val success: Boolean = true,
    )

    fun record(
        context: Context,
        source: String,
        action: String,
        detail: String,
        success: Boolean = true,
    ) {
        val cleanSource = source.trim().take(20).ifEmpty { loc("App", "Uygulama", "应用") }
        val cleanAction = action.trim().take(80).ifEmpty { loc("Action", "İşlem", "操作") }
        val cleanDetail = detail.trim().take(240)
        synchronized(lock) {
            runCatching {
                val file = File(context.filesDir, FILE_NAME)
                val existing = readArrayUnlocked(file)
                existing.put(
                    JSONObject()
                        .put("ts", System.currentTimeMillis())
                        .put("source", cleanSource)
                        .put("action", cleanAction)
                        .put("detail", cleanDetail)
                        .put("success", success),
                )
                val trimmed = JSONArray()
                val startIndex = (existing.length() - MAX_ENTRIES).coerceAtLeast(0)
                for (i in startIndex until existing.length()) {
                    trimmed.put(existing.getJSONObject(i))
                }
                val tmp = File(context.filesDir, "$FILE_NAME.tmp")
                tmp.writeText(trimmed.toString(), Charsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    file.writeText(trimmed.toString(), Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }

    fun read(context: Context, limit: Int = 60): List<AuditEntry> {
        val safeLimit = limit.coerceIn(1, MAX_ENTRIES)
        synchronized(lock) {
            val file = File(context.filesDir, FILE_NAME)
            val array = readArrayUnlocked(file)
            val entries = ArrayList<AuditEntry>(minOf(array.length(), safeLimit))
            for (i in array.length() - 1 downTo 0) {
                if (entries.size >= safeLimit) break
                val obj = array.optJSONObject(i) ?: continue
                entries.add(
                    AuditEntry(
                        timestampMillis = obj.optLong("ts", 0L),
                        source = obj.optString("source", loc("App", "Uygulama", "应用")),
                        action = obj.optString("action", ""),
                        detail = obj.optString("detail", ""),
                        success = obj.optBoolean("success", true),
                    ),
                )
            }
            return entries
        }
    }

    fun clear(context: Context) {
        synchronized(lock) {
            runCatching {
                File(context.filesDir, FILE_NAME).delete()
                File(context.filesDir, "$FILE_NAME.tmp").delete()
            }
        }
    }

    suspend fun readDaemonErrorTail(maxLines: Int = 25): String = withContext(Dispatchers.IO) {
        val lines = maxLines.coerceIn(1, 100)
        runCatching {
            val process = ProcessBuilder(
                "su",
                "-c",
                "[ -s '$BASE/pocketd.err' ] && tail -n $lines '$BASE/pocketd.err' || true",
            ).redirectErrorStream(true).start()
            val text = process.inputStream.bufferedReader().use { it.readText() }
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return@runCatching ""
            }
            if (process.exitValue() == 0) text.trim() else ""
        }.getOrDefault("")
    }

    private fun readArrayUnlocked(file: File): JSONArray {
        if (!file.isFile) return JSONArray()
        return runCatching { JSONArray(file.readText(Charsets.UTF_8)) }.getOrElse { JSONArray() }
    }
}
