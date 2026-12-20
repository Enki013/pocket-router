package dev.pocketrouter

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Hotspot geneline uygulanan ortak kota politikasının uygulama tarafındaki
 * okuyucu/yazıcısıdır. Kotayı uygulayan taraf Go daemon'ıdır; bu sınıf
 * `global.conf` dosyasını yazar ve `global.state` dosyasını okur.
 */
object GlobalPolicyManager {
    private const val BASE = "/data/adb/pocket-router"
    private const val MODULE = "/data/adb/modules/pocket_router_core"
    private const val MIN_QUOTA_BYTES = 1_048_576L
    private const val MAX_QUOTA_BYTES = 1_073_741_824_000L

    @Immutable
    data class State(
        val enabled: Boolean = false,
        val quotaBytes: Long = 0L,
        val period: QuotaPeriod = QuotaPeriod.MONTHLY,
        val action: QuotaAction = QuotaAction.BLOCK,
        val startDate: String? = null,
        val endDate: String? = null,
        val downMbps: Int = 0,
        val upMbps: Int = 0,
        val throttleMbps: Int = 1,
        val usedBytes: Long = 0L,
        val periodKey: String = "",
        val exhausted: Boolean = false,
        val lastEvaluatedAtMillis: Long = 0L,
    ) {
        val quotaConfigured: Boolean get() = enabled && quotaBytes > 0L
        val speedLimitConfigured: Boolean get() = downMbps > 0 || upMbps > 0
    }

    suspend fun read(): State? = withContext(Dispatchers.IO) {
        val output = runRootOutput(
            """
            echo __POLICY__
            [ -r '$BASE/global.conf' ] && tr -d '\n' < '$BASE/global.conf' || true
            echo
            echo __STATE__
            [ -r '$BASE/global.state' ] && tr -d '\n' < '$BASE/global.state' || true
            echo
            echo __DONE__
            """.trimIndent(),
        ) ?: return@withContext null
        val policyLine = block(output, "__POLICY__", "__STATE__").trim()
        val stateLine = block(output, "__STATE__", "__DONE__").trim()
        parse(policyLine, stateLine)
    }

    /**
     * Ortak politikayı kaydeder. `enabled=false` çağrısı ortak kotayı kapatır;
     * `downMbps`/`upMbps` ortak hız sınırı kotadan bağımsız çalışır.
     */
    suspend fun save(
        enabled: Boolean,
        quotaBytes: Long,
        period: QuotaPeriod,
        action: QuotaAction,
        startDate: String? = null,
        endDate: String? = null,
        downMbps: Int = 0,
        upMbps: Int = 0,
        throttleMbps: Int = 1,
    ): RateLimitResult = withContext(Dispatchers.IO) {
        if (!moduleReady()) return@withContext RateLimitResult(false, "Pocket Router Core modülü bulunamadı.")
        if (downMbps !in 0..1000 || upMbps !in 0..1000) {
            return@withContext RateLimitResult(false, "Ortak hız sınırı 0–1000 Mbit/s arasında olmalı.")
        }
        if (throttleMbps !in 1..1000) {
            return@withContext RateLimitResult(false, "Kota sonrası hız 1–1000 Mbit/s arasında olmalı.")
        }
        if (enabled) {
            if (quotaBytes !in MIN_QUOTA_BYTES..MAX_QUOTA_BYTES) {
                return@withContext RateLimitResult(false, "Ortak kota 1 MB ile 1000 GB arasında olmalı.")
            }
            if (period == QuotaPeriod.CUSTOM) {
                val start = runCatching { LocalDate.parse(startDate) }.getOrNull()
                val end = runCatching { LocalDate.parse(endDate) }.getOrNull()
                if (start == null || end == null || start.isAfter(end)) {
                    return@withContext RateLimitResult(false, "Özel ortak kota için geçerli başlangıç ve bitiş tarihleri seç.")
                }
            }
        }
        val start = if (period == QuotaPeriod.CUSTOM && enabled) startDate.orEmpty() else ""
        val end = if (period == QuotaPeriod.CUSTOM && enabled) endDate.orEmpty() else ""
        val rule = listOf(
            if (enabled) "1" else "0",
            quotaBytes.coerceAtLeast(0L).toString(),
            period.key,
            action.key,
            start,
            end,
            downMbps.toString(),
            upMbps.toString(),
            throttleMbps.toString(),
        ).joinToString("|")
        val output = runRootOutput(
            """
            set -eu
            printf '%s\n' ${shellQuote(rule)} > '$BASE/global.conf.tmp'
            chmod 600 '$BASE/global.conf.tmp'
            mv '$BASE/global.conf.tmp' '$BASE/global.conf'
            echo __GLOBAL_SAVED__
            """.trimIndent(),
        )
        when {
            output?.contains("__GLOBAL_SAVED__") == true -> RateLimitResult(true, "Ortak kota güncellendi.")
            else -> RateLimitResult(false, "Ortak kota kaydedilemedi.")
        }
    }

    internal fun parse(policyLine: String, stateLine: String): State {
        val policyFields = policyLine.split('|')
        val parsed = if (policyFields.size in setOf(6, 8, 9)) policyFields else emptyList()
        // global.state: "indirme yükleme dönemAnahtarı durum dönemTabanı"
        val stateFields = stateLine.split(Regex("\\s+")).filter(String::isNotBlank)
        val enabled = parsed.getOrNull(0) == "1"
        val down = stateFields.getOrNull(0)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val up = stateFields.getOrNull(1)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val periodBase = stateFields.getOrNull(4)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        return State(
            enabled = enabled,
            quotaBytes = parsed.getOrNull(1)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
            period = parsed.getOrNull(2)?.let(QuotaPeriod::fromKey) ?: QuotaPeriod.MONTHLY,
            action = QuotaAction.fromKey(parsed.getOrNull(3)),
            startDate = parsed.getOrNull(4)?.takeIf(String::isNotBlank),
            endDate = parsed.getOrNull(5)?.takeIf(String::isNotBlank),
            downMbps = parsed.getOrNull(6)?.toIntOrNull()?.coerceIn(0, 1000) ?: 0,
            upMbps = parsed.getOrNull(7)?.toIntOrNull()?.coerceIn(0, 1000) ?: 0,
            throttleMbps = parsed.getOrNull(8)?.toIntOrNull()?.coerceIn(1, 1000) ?: 1,
            usedBytes = if (enabled) (down + up - periodBase).coerceAtLeast(0L) else 0L,
            periodKey = stateFields.getOrNull(2)?.takeIf { it != "-" }.orEmpty(),
            exhausted = enabled && stateFields.getOrNull(3) == "exhausted",
        )
    }


    private fun block(text: String, startMarker: String, endMarker: String): String {
        val start = text.indexOf(startMarker)
        if (start < 0) return ""
        val contentStart = text.indexOf('\n', start).let { if (it < 0) text.length else it + 1 }
        val end = text.indexOf(endMarker, contentStart).let { if (it < 0) text.length else it }
        return text.substring(contentStart, end)
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private fun moduleReady(): Boolean =
        runRootOutput("[ -f '$MODULE/service.sh' ] && echo yes")?.contains("yes") == true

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
