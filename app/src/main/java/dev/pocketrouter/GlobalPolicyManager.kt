package dev.pocketrouter

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * App-side reader/writer for the hotspot-wide shared quota policy.
 * The Go daemon enforces the quota; this object writes `global.conf`
 * and reads `global.state`.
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
     * Saves the shared policy. Setting `enabled=false` disables the shared quota;
     * `downMbps`/`upMbps` shared speed limits operate independently of quota.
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
        if (!moduleReady()) return@withContext RateLimitResult(false, loc("Pocket Router Core module not found.", "Pocket Router Core modülü bulunamadı.", "未找到 Pocket Router Core 模块。"))
        if (downMbps !in 0..1000 || upMbps !in 0..1000) {
            return@withContext RateLimitResult(false, loc("Shared speed limit must be between 0 and 1000 Mbit/s.", "Ortak hız sınırı 0–1000 Mbit/s arasında olmalı.", "共享限速必须在 0 到 1000 Mbit/s 之间。"))
        }
        if (throttleMbps !in 1..1000) {
            return@withContext RateLimitResult(false, loc("Post-quota speed must be between 1 and 1000 Mbit/s.", "Kota sonrası hız 1–1000 Mbit/s arasında olmalı.", "配额用尽后的速率必须在 1 到 1000 Mbit/s 之间。"))
        }
        if (enabled) {
            if (quotaBytes !in MIN_QUOTA_BYTES..MAX_QUOTA_BYTES) {
                return@withContext RateLimitResult(false, loc("Shared quota must be between 1 MB and 1000 GB.", "Ortak kota 1 MB ile 1000 GB arasında olmalı.", "共享配额必须在 1 MB 到 1000 GB 之间。"))
            }
            if (period == QuotaPeriod.CUSTOM) {
                val start = runCatching { LocalDate.parse(startDate) }.getOrNull()
                val end = runCatching { LocalDate.parse(endDate) }.getOrNull()
                if (start == null || end == null || start.isAfter(end)) {
                    return@withContext RateLimitResult(false, loc("Select valid start and end dates for the custom shared quota.", "Özel ortak kota için geçerli başlangıç ve bitiş tarihleri seç.", "请为自定义共享配额选择有效的开始和结束日期。"))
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
            output?.contains("__GLOBAL_SAVED__") == true -> RateLimitResult(true, loc("Shared quota updated.", "Ortak kota güncellendi.", "共享配额已更新。"))
            else -> RateLimitResult(false, loc("Could not save shared quota.", "Ortak kota kaydedilemedi.", "无法保存共享配额。"))
        }
    }

    internal fun parse(policyLine: String, stateLine: String): State {
        val policyFields = policyLine.split('|')
        val parsed = if (policyFields.size in setOf(6, 8, 9)) policyFields else emptyList()
        // global.state: "download upload periodKey status periodBase"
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
