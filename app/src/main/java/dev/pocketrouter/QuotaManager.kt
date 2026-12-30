package dev.pocketrouter

import androidx.compose.runtime.Immutable
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.time.LocalDate

@Immutable
data class InterfaceCounters(
    val downloadBytes: Long,
    val uploadBytes: Long,
)

@Immutable
data class LiveTrafficRate(
    val downloadBytesPerSec: Long,
    val uploadBytesPerSec: Long,
)

data class LiveTrafficSnapshot(
    val states: Map<String, QuotaState>,
    val clientTraffic: Map<String, TrafficUsage>,
    val hotspotCounters: InterfaceCounters?,
    val wanCounters: InterfaceCounters?,
    val timestampMs: Long,
)

enum class QuotaPeriod(val key: String) {
    TOTAL("total"),
    DAILY("daily"),
    WEEKLY("weekly"),
    MONTHLY("monthly"),
    CUSTOM("custom");

    val label: String
        get() = when (this) {
            TOTAL -> loc("Total", "Toplam", "总计")
            DAILY -> loc("Daily", "Günlük", "每日")
            WEEKLY -> loc("Weekly", "Haftalık", "每周")
            MONTHLY -> loc("Monthly", "Aylık", "每月")
            CUSTOM -> loc("Custom dates", "Özel tarih", "自定义日期")
        }

    companion object {
        fun fromKey(key: String?): QuotaPeriod = entries.firstOrNull { it.key == key } ?: TOTAL
    }
}

enum class QuotaAction(val key: String) {
    BLOCK("block"),
    THROTTLE("throttle"),
    WARN("warn");

    val label: String
        get() = when (this) {
            BLOCK -> loc("Block internet", "İnterneti kes", "断网")
            THROTTLE -> loc("Throttle speed", "Hızı düşür", "限速")
            WARN -> loc("Warn only", "Yalnızca uyar", "仅警告")
        }

    val shortLabel: String
        get() = when (this) {
            BLOCK -> loc("Block", "Kes", "阻断")
            THROTTLE -> loc("Throttle", "Yavaşlat", "限速")
            WARN -> loc("Warn", "Uyar", "警告")
        }

    companion object {
        fun fromKey(key: String?): QuotaAction = entries.firstOrNull { it.key == key } ?: BLOCK
    }
}

@Immutable
data class ClientSchedule(
    val enabled: Boolean = false,
    val mode: String = "block", // "block" | "throttle"
    val startTime: String = "23:00",
    val endTime: String = "07:00",
    val days: String = "1234567", // 1=Mon .. 7=Sun
    val throttleMbps: Int = 1,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("enabled", enabled)
        .put("mode", if (mode == "throttle") "throttle" else "block")
        .put("startTime", startTime)
        .put("endTime", endTime)
        .put("days", days)
        .put("throttleMbps", throttleMbps.coerceIn(1, 1000))

    companion object {
        private val clockPattern = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")

        fun isValidClock(value: String): Boolean = clockPattern.matches(value.trim())

        fun fromJson(json: JSONObject?): ClientSchedule {
            if (json == null) return ClientSchedule()
            val start = json.optString("startTime", "23:00").takeIf(::isValidClock) ?: "23:00"
            val end = json.optString("endTime", "07:00").takeIf(::isValidClock) ?: "07:00"
            val days = json.optString("days", "1234567").filter { it in '1'..'7' }.toSortedSet().joinToString("")
            val mode = if (json.optString("mode") == "throttle") "throttle" else "block"
            val throttle = json.optInt("throttleMbps", 1).coerceIn(1, 1000)
            return ClientSchedule(
                enabled = json.optBoolean("enabled", false),
                mode = mode,
                startTime = start,
                endTime = end,
                days = days.ifEmpty { "1234567" },
                throttleMbps = throttle,
            )
        }
    }
}

@Immutable
data class ClientRules(
    val throttleMbps: Int = 1,
    val blockUntilEpoch: Long = 0L,
    val schedule: ClientSchedule = ClientSchedule(),
) {
    val isDefault: Boolean
        get() = throttleMbps == 1 && blockUntilEpoch == 0L && !schedule.enabled

    fun toJson(): JSONObject = JSONObject()
        .put("throttleMbps", throttleMbps.coerceIn(1, 1000))
        .put("blockUntilEpoch", blockUntilEpoch.coerceAtLeast(0L))
        .put("schedule", schedule.toJson())

    companion object {
        fun fromJson(json: JSONObject?): ClientRules {
            if (json == null) return ClientRules()
            return ClientRules(
                throttleMbps = json.optInt("throttleMbps", 1).coerceIn(1, 1000),
                blockUntilEpoch = json.optLong("blockUntilEpoch", 0L).coerceAtLeast(0L),
                schedule = ClientSchedule.fromJson(json.optJSONObject("schedule")),
            )
        }
    }
}

@Immutable
data class QuotaState(
    val interfaceName: String,
    val address: String,
    val macAddress: String?,
    val tcPreference: Int,
    val downloadedBytes: Long,
    val uploadedBytes: Long,
    val quotaBytes: Long,
    val exhausted: Boolean,
    val blocked: Boolean = false,
    val quotaPeriod: QuotaPeriod = QuotaPeriod.TOTAL,
    val quotaAction: QuotaAction = QuotaAction.BLOCK,
    val periodBaseBytes: Long = 0L,
    val periodKey: String = "total",
    val customPeriodStartDate: String? = null,
    val customPeriodEndDate: String? = null,
    val applyStatus: String = "unknown",
    val applyLastError: String? = null,
    val applyLastSyncAtMillis: Long? = null,
    val activeReason: String = "",
    val effectiveDownMbps: Int = 0,
    val effectiveUpMbps: Int = 0,
    val rules: ClientRules = ClientRules(),
    val rateLimit: RateLimitConfig?,
) {
    val lifetimeUsedBytes: Long
        get() = downloadedBytes + uploadedBytes

    val periodUsedBytes: Long
        get() = (downloadedBytes + uploadedBytes - periodBaseBytes).coerceAtLeast(0L)

    val isTimedBlocked: Boolean
        get() = rules.blockUntilEpoch > System.currentTimeMillis() / 1000L
}

object QuotaManager {
    private const val BASE = "/data/adb/pocket-router"
    private const val CLIENTS = "$BASE/clients"
    private const val MODULE = "/data/adb/modules/pocket_router_core"
    private const val MINIMUM_MODULE_VERSION_CODE = 16
    private const val MIN_QUOTA_BYTES = 1_048_576L
    private const val MAX_QUOTA_BYTES = 1_073_741_824_000L

    suspend fun readAllOrNull(): Map<String, QuotaState>? = withContext(Dispatchers.IO) {
        val output = runRootOutput(profileListScript()) ?: return@withContext null
        parseProfilesOutput(output).mapValues { it.value.first }
    }

    suspend fun readAll(): Map<String, QuotaState> = readAllOrNull().orEmpty()

    suspend fun readLiveSnapshot(
        hotspotInterfaceName: String?,
        upstreamInterfaceName: String?,
    ): LiveTrafficSnapshot? = withContext(Dispatchers.IO) {
        val validHotspot = hotspotInterfaceName?.takeIf { it.matches(Regex("[a-zA-Z0-9_.-]{1,15}")) }
        val validUpstream = upstreamInterfaceName?.takeIf { it.matches(Regex("[a-zA-Z0-9_.-]{1,15}")) }
        val tcBlock = if (validHotspot != null) {
            """
            echo __TC_INGRESS__
            tc -s filter show dev '$validHotspot' ingress protocol ip 2>/dev/null || true
            echo __TC_EGRESS__
            tc -s filter show dev '$validHotspot' egress protocol ip 2>/dev/null || true
            """.trimIndent()
        } else ""
        val script = """
            echo __PROFILES__
            ${profileListScript()}
            $tcBlock
            echo __NET_DEV__
            cat /proc/net/dev 2>/dev/null || true
        """.trimIndent()
        val output = runRootOutput(script) ?: return@withContext null
        val timestampMs = SystemClock.elapsedRealtime()
        val profilesSection = extractSection(output, "__PROFILES__", listOf("__TC_INGRESS__", "__NET_DEV__"))
        val tcIngress = if (validHotspot != null) extractSection(output, "__TC_INGRESS__", listOf("__TC_EGRESS__", "__NET_DEV__")) else ""
        val tcEgress = if (validHotspot != null) extractSection(output, "__TC_EGRESS__", listOf("__NET_DEV__")) else ""
        val netDevSection = extractSection(output, "__NET_DEV__", emptyList())

        val parsed = parseProfilesOutput(profilesSection)
        val updatedStates = linkedMapOf<String, QuotaState>()
        val clientTraffic = linkedMapOf<String, TrafficUsage>()

        parsed.forEach { (key, triple) ->
            val (state, prevDown, prevUp) = triple
            val mac = state.macAddress
            if (mac == null || validHotspot == null) {
                updatedStates[key] = state
                return@forEach
            }
            val uploadStats = TcRateLimiter.parseActionStats(tcIngress, TcRateLimiter.macMatchLine(mac, source = true))
            val downloadStats = TcRateLimiter.parseActionStats(tcEgress, TcRateLimiter.macMatchLine(mac, source = false))
            val liveDown: Long
            val liveUp: Long
            val isDropping = state.blocked ||
                state.isTimedBlocked ||
                state.activeReason == "timed_block" ||
                state.activeReason == "schedule_block" ||
                (state.exhausted && state.quotaAction == QuotaAction.BLOCK)
            if (!isDropping) {
                val outNow = downloadStats?.first
                val inNow = uploadStats?.first
                val downDelta = if (outNow == null) 0L else if (outNow >= prevDown) outNow - prevDown else outNow
                val upDelta = if (inNow == null) 0L else if (inNow >= prevUp) inNow - prevUp else inNow
                liveDown = state.downloadedBytes + downDelta
                liveUp = state.uploadedBytes + upDelta
            } else {
                liveDown = state.downloadedBytes
                liveUp = state.uploadedBytes
            }
            updatedStates[key] = state.copy(downloadedBytes = liveDown, uploadedBytes = liveUp)
            clientTraffic[key] = TrafficUsage(
                uploadBytes = liveUp,
                downloadBytes = liveDown,
                uploadDroppedPackets = uploadStats?.second ?: 0L,
                downloadDroppedPackets = downloadStats?.second ?: 0L,
            )
        }

        val hotspotCounters = validHotspot?.let { parseNetDevCounters(netDevSection, it, isHotspot = true) }
        val wanCounters = validUpstream?.let { parseNetDevCounters(netDevSection, it, isHotspot = false) }
        LiveTrafficSnapshot(
            states = updatedStates,
            clientTraffic = clientTraffic,
            hotspotCounters = hotspotCounters,
            wanCounters = wanCounters,
            timestampMs = timestampMs,
        )
    }

    private fun profileListScript(): String = """
        for conf in '$CLIENTS'/*.conf; do
          [ -r "${'$'}conf" ] || continue
          mac=${'$'}{conf##*/}; mac=${'$'}{mac%.conf}
          state=${'$'}{conf%.conf}.state
          status=${'$'}{conf%.conf}.status.json
          rules=${'$'}{conf%.conf}.rules.json
          printf 'PROFILE\t%s\t' "${'$'}mac"
          tr -d '\n' < "${'$'}conf"
          printf '\t'
          if [ -r "${'$'}state" ]; then tr -d '\n' < "${'$'}state"; else printf '0 0 0 0 active'; fi
          printf '\t'
          if [ -r "${'$'}status" ]; then tr -d '\n' < "${'$'}status"; else printf '{}'; fi
          printf '\t'
          if [ -r "${'$'}rules" ]; then tr -d '\n' < "${'$'}rules"; else printf '{}'; fi
          printf '\n'
        done
        if [ -r '$BASE/quota.conf' ]; then
          printf 'LEGACY\t'
          tr -d '\n' < '$BASE/quota.conf'
          printf '\t'
          if [ -r '$BASE/quota.state' ]; then tr -d '\n' < '$BASE/quota.state'; else printf '0 0 0 0 active'; fi
          printf '\n'
        fi
    """.trimIndent()

    private fun parseProfilesOutput(output: String): Map<String, Triple<QuotaState, Long, Long>> {
        val profiles = linkedMapOf<String, Triple<QuotaState, Long, Long>>()
        output.lineSequence().filter(String::isNotBlank).forEach { line ->
            val fields = line.split('\t')
            if (fields.firstOrNull() == "LEGACY") {
                parseLegacy(fields.getOrNull(1), fields.getOrNull(2))?.let {
                    profiles["legacy:${it.address}"] = Triple(it, 0L, 0L)
                }
            } else if (fields.firstOrNull() == "PROFILE") {
                parseProfileEntry(fields.getOrNull(1), fields.getOrNull(2), fields.getOrNull(3), fields.getOrNull(4), fields.getOrNull(5))?.let { entry ->
                    profiles[entry.first.macAddress!!.lowercase()] = entry
                }
            }
        }
        return profiles
    }

    private fun extractSection(output: String, startMarker: String, endMarkers: List<String>): String {
        val start = output.indexOf(startMarker)
        if (start < 0) return ""
        val contentStart = output.indexOf('\n', start).let { if (it < 0) output.length else it + 1 }
        val end = endMarkers.map { output.indexOf(it, contentStart) }.filter { it >= 0 }.minOrNull() ?: output.length
        return output.substring(contentStart, end)
    }

    private fun parseNetDevCounters(section: String, interfaceName: String, isHotspot: Boolean): InterfaceCounters? {
        val line = section.lineSequence().firstOrNull { raw ->
            raw.trimStart().startsWith("$interfaceName:")
        } ?: return null
        val fields = line.substringAfter(':').trim().split(Regex("\\s+"))
        val rxBytes = fields.getOrNull(0)?.toLongOrNull() ?: return null
        val txBytes = fields.getOrNull(8)?.toLongOrNull() ?: return null
        return if (isHotspot) {
            InterfaceCounters(downloadBytes = txBytes, uploadBytes = rxBytes)
        } else {
            InterfaceCounters(downloadBytes = rxBytes, uploadBytes = txBytes)
        }
    }

    suspend fun read(): QuotaState? = readAll().values.firstOrNull { it.quotaBytes > 0L }

    suspend fun saveSpeedProfile(rateLimit: RateLimitConfig): RateLimitResult = withContext(Dispatchers.IO) {
        macModuleReadiness()?.let { return@withContext RateLimitResult(false, it) }
        validateRateLimit(rateLimit)?.let { return@withContext RateLimitResult(false, it) }
        val current = readAll()[rateLimit.macAddress!!.lowercase()]
        writeProfile(
            rateLimit,
            quotaBytes = current?.quotaBytes ?: 0L,
        )
    }

    suspend fun setQuota(
        interfaceName: String,
        address: String,
        macAddress: String,
        quotaBytes: Long,
        rateLimit: RateLimitConfig?,
        tcPreference: Int,
        period: QuotaPeriod = QuotaPeriod.TOTAL,
        action: QuotaAction = QuotaAction.BLOCK,
        periodStartDate: String? = null,
        periodEndDate: String? = null,
    ): RateLimitResult = withContext(Dispatchers.IO) {
        validateTarget(interfaceName, address, macAddress, tcPreference)?.let { return@withContext RateLimitResult(false, it) }
        macModuleReadiness()?.let { return@withContext RateLimitResult(false, it) }
        if (quotaBytes !in MIN_QUOTA_BYTES..MAX_QUOTA_BYTES) {
            return@withContext RateLimitResult(false, loc("Quota must be between 1 MB and 1000 GB.", "Kota 1 MB ile 1000 GB arasında olmalı.", "配额必须在 1 MB 到 1000 GB 之间。"))
        }
        if (period == QuotaPeriod.CUSTOM) {
            val start = runCatching { LocalDate.parse(periodStartDate) }.getOrNull()
            val end = runCatching { LocalDate.parse(periodEndDate) }.getOrNull()
            if (start == null || end == null || start.isAfter(end)) {
                return@withContext RateLimitResult(false, loc("Select valid start and end dates for the custom quota.", "Özel kota için geçerli başlangıç ve bitiş tarihleri seç.", "请为自定义配额选择有效的开始和结束日期。"))
            }
        }
        if (rateLimit != null && (rateLimit.interfaceName != interfaceName || !sameClient(rateLimit.macAddress, macAddress))) {
            return@withContext RateLimitResult(false, loc("Speed rule does not match the device receiving the quota.", "Hız kuralı kota tanımlanan cihazla eşleşmiyor.", "限速规则与接收配额的设备不匹配。"))
        }
        val current = readAll()[macAddress.lowercase()]
        val down = rateLimit?.downloadMbps ?: current?.rateLimit?.downloadMbps ?: 0
        val up = rateLimit?.uploadMbps ?: current?.rateLimit?.uploadMbps ?: 0
        if (down !in 0..1000 || up !in 0..1000) {
            return@withContext RateLimitResult(false, loc("Download and upload speed limits are invalid.", "İndirme ve yükleme hız sınırları geçersiz.", "下载和上传限速无效。"))
        }
        val config = rateLimit ?: RateLimitConfig(
            interfaceName = interfaceName,
            address = address,
            downloadMbps = down,
            uploadMbps = up,
            macAddress = macAddress,
            tcPreference = tcPreference,
        )
        writeProfile(
            config.copy(address = address, tcPreference = tcPreference),
            quotaBytes,
            period = period,
            action = action,
            periodStartDate = periodStartDate,
            periodEndDate = periodEndDate,
        )
    }

    suspend fun resetPeriodUsage(
        interfaceName: String,
        address: String,
        macAddress: String,
        tcPreference: Int,
    ): RateLimitResult = withContext(Dispatchers.IO) {
        validateTarget(interfaceName, address, macAddress, tcPreference)?.let { return@withContext RateLimitResult(false, it) }
        macModuleReadiness()?.let { return@withContext RateLimitResult(false, it) }
        val current = readAll()[macAddress.lowercase()]
            ?: return@withContext RateLimitResult(false, loc("Device profile not found.", "Cihaz profili bulunamadı.", "未找到设备配置。"))
        val config = current.rateLimit?.copy(address = address, tcPreference = current.tcPreference) ?: RateLimitConfig(
            interfaceName = interfaceName,
            address = address,
            downloadMbps = 0,
            uploadMbps = 0,
            macAddress = macAddress,
            tcPreference = current.tcPreference,
        )
        writeProfile(config, current.quotaBytes, resetPeriod = true)
    }

    suspend fun updateSpeed(macAddress: String, address: String, rateLimit: RateLimitConfig?): RateLimitResult = withContext(Dispatchers.IO) {
        macModuleReadiness()?.let { return@withContext RateLimitResult(false, it) }
        val current = readAll()[macAddress.lowercase()]
            ?: return@withContext RateLimitResult(false, loc("No active quota found on this device.", "Bu cihazda etkin kota bulunamadı.", "此设备上没有生效的配额。"))
        if (current.quotaBytes <= 0L) return@withContext RateLimitResult(false, loc("No active quota found on this device.", "Bu cihazda etkin kota bulunamadı.", "此设备上没有生效的配额。"))
        if (rateLimit != null && (rateLimit.interfaceName != current.interfaceName || !sameClient(rateLimit.macAddress, macAddress))) {
            return@withContext RateLimitResult(false, loc("Speed rule does not match the device receiving the quota.", "Hız kuralı kota tanımlanan cihazla eşleşmiyor.", "限速规则与接收配额的设备不匹配。"))
        }
        val updated = rateLimit ?: RateLimitConfig(
            interfaceName = current.interfaceName,
            address = address,
            downloadMbps = 0,
            uploadMbps = 0,
            macAddress = macAddress,
            tcPreference = current.tcPreference,
        )
        val config = updated.copy(address = address, tcPreference = current.tcPreference)
        val result = writeProfile(config, current.quotaBytes)
        RateLimitResult(
            result.success,
            if (rateLimit == null) loc("Speed limit removed; quota monitoring continues.", "Hız sınırı kaldırıldı; kota izlemeye devam ediyor.", "限速已移除；配额监控继续。")
            else loc("Speed limit updated; quota monitoring continues.", "Hız sınırı güncellendi; kota izlemeye devam ediyor.", "限速已更新；配额监控继续。"),
        )
    }

    suspend fun bindCurrentQuotaToMac(address: String, macAddress: String, tcPreference: Int): QuotaState? = withContext(Dispatchers.IO) {
        val current = readAll().values.firstOrNull { it.tcPreference == 1 && it.quotaBytes > 0L && it.address == address }
            ?: return@withContext null
        if (validateTarget(current.interfaceName, address, macAddress, tcPreference) != null) return@withContext current
        val config = RateLimitConfig(
            interfaceName = current.interfaceName,
            address = address,
            downloadMbps = current.rateLimit?.downloadMbps ?: 0,
            uploadMbps = current.rateLimit?.uploadMbps ?: 0,
            macAddress = macAddress,
            tcPreference = tcPreference,
        )
        val result = writeProfile(
            config,
            current.quotaBytes,
            carriedState = "${current.downloadedBytes} ${current.uploadedBytes} 0 0 ${if (current.exhausted) "exhausted" else "active"}",
            removeLegacy = true,
        )
        if (result.success) readAll()[macAddress.lowercase()] else current
    }

    suspend fun clear(
        interfaceName: String,
        address: String,
        macAddress: String,
        tcPreference: Int,
        keepSpeedRule: Boolean,
        speedLimit: RateLimitConfig? = null,
    ): RateLimitResult = withContext(Dispatchers.IO) {
        validateTarget(interfaceName, address, macAddress, tcPreference)?.let { return@withContext RateLimitResult(false, it) }
        val current = readAll()[macAddress.lowercase()]
        val retainedSpeed = current?.rateLimit ?: speedLimit
        val baseConfig = if (keepSpeedRule && retainedSpeed != null) {
            retainedSpeed.copy(address = address, tcPreference = tcPreference, macAddress = macAddress)
        } else {
            RateLimitConfig(
                interfaceName = interfaceName,
                address = address,
                downloadMbps = 0,
                uploadMbps = 0,
                macAddress = macAddress,
                tcPreference = tcPreference,
            )
        }
        writeProfile(baseConfig, 0L)
    }

    suspend fun setBlocked(
        interfaceName: String,
        address: String,
        macAddress: String,
        blocked: Boolean,
        tcPreference: Int,
    ): RateLimitResult = withContext(Dispatchers.IO) {
        validateTarget(interfaceName, address, macAddress, tcPreference)?.let { return@withContext RateLimitResult(false, it) }
        macModuleReadiness()?.let { return@withContext RateLimitResult(false, it) }
        val current = readAll()[macAddress.lowercase()]
        val pref = current?.tcPreference ?: tcPreference
        val config = current?.rateLimit?.copy(address = address, tcPreference = pref) ?: RateLimitConfig(
            interfaceName = interfaceName,
            address = address,
            downloadMbps = 0,
            uploadMbps = 0,
            macAddress = macAddress,
            tcPreference = pref,
        )
        val result = writeProfile(config, current?.quotaBytes ?: 0L, blocked = blocked)
        if (result.success && !blocked && (current?.rules?.blockUntilEpoch ?: 0L) > 0L) {
            setTimedBlock(interfaceName, address, macAddress, pref, 0L)
        }
        result
    }

    suspend fun saveClientRules(
        interfaceName: String,
        address: String,
        macAddress: String,
        tcPreference: Int,
        rules: ClientRules,
    ): RateLimitResult = withContext(Dispatchers.IO) {
        validateTarget(interfaceName, address, macAddress, tcPreference)?.let { return@withContext RateLimitResult(false, it) }
        macModuleReadiness()?.let { return@withContext RateLimitResult(false, it) }
        val mac = macAddress.lowercase()
        if (rules.schedule.enabled) {
            if (!ClientSchedule.isValidClock(rules.schedule.startTime) || !ClientSchedule.isValidClock(rules.schedule.endTime)) {
                return@withContext RateLimitResult(false, loc("Start and end times must be in HH:MM format.", "Başlangıç ve bitiş saatleri SS:DD biçiminde olmalı.", "开始和结束时间必须采用 HH:MM 格式。"))
            }
            if (rules.schedule.startTime == rules.schedule.endTime) {
                return@withContext RateLimitResult(false, loc("Start and end times cannot be the same.", "Başlangıç ve bitiş saati aynı olamaz.", "开始和结束时间不能相同。"))
            }
            if (rules.schedule.days.isEmpty()) {
                return@withContext RateLimitResult(false, loc("Select at least one day for the schedule.", "Zaman planı için en az bir gün seç.", "请为计划至少选择一天。"))
            }
        }
        val normalized = rules.copy(
            throttleMbps = rules.throttleMbps.coerceIn(1, 1000),
            blockUntilEpoch = rules.blockUntilEpoch.coerceAtLeast(0L),
            schedule = rules.schedule.copy(
                throttleMbps = rules.schedule.throttleMbps.coerceIn(1, 1000),
                days = rules.schedule.days.filter { it in '1'..'7' }.toSortedSet().joinToString(""),
            ),
        )
        val payload = normalized.toJson().toString()
        val script = """
            set -eu
            if [ ! -f '$MODULE/service.sh' ]; then echo '__MODULE_MISSING__'; exit 2; fi
            mkdir -p '$CLIENTS'
            if [ ! -r '$CLIENTS/$mac.conf' ]; then
              printf '%s|%s|%s|0|0|0|%s|0|total|block\n' '$interfaceName' '$address' '$mac' '$tcPreference' > '$CLIENTS/$mac.conf.tmp'
              printf '0 0 0 0 active 0 total\n' > '$CLIENTS/$mac.state.tmp'
              chmod 600 '$CLIENTS/$mac.conf.tmp' '$CLIENTS/$mac.state.tmp'
              mv '$CLIENTS/$mac.conf.tmp' '$CLIENTS/$mac.conf'
              mv '$CLIENTS/$mac.state.tmp' '$CLIENTS/$mac.state'
            fi
            printf '%s\n' ${shellQuote(payload)} > '$CLIENTS/$mac.rules.json.tmp'
            chmod 600 '$CLIENTS/$mac.rules.json.tmp'
            mv '$CLIENTS/$mac.rules.json.tmp' '$CLIENTS/$mac.rules.json'
            echo '__RULES_SAVED__'
        """.trimIndent()
        root(script, loc("Could not save device rule.", "Cihaz kuralı kaydedilemedi.", "无法保存设备规则。"), "__RULES_SAVED__")
    }

    suspend fun setTimedBlock(
        interfaceName: String,
        address: String,
        macAddress: String,
        tcPreference: Int,
        blockUntilEpoch: Long,
    ): RateLimitResult = withContext(Dispatchers.IO) {
        val current = readAll()[macAddress.lowercase()]
        val existingRules = current?.rules ?: ClientRules()
        saveClientRules(
            interfaceName = interfaceName,
            address = address,
            macAddress = macAddress,
            tcPreference = current?.tcPreference ?: tcPreference,
            rules = existingRules.copy(blockUntilEpoch = blockUntilEpoch.coerceAtLeast(0L)),
        )
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    suspend fun ensureClientProfiles(
        interfaceName: String,
        clients: List<HotspotClient>,
        usedPreferences: Set<Int>,
    ) = withContext(Dispatchers.IO) {
        if (clients.isEmpty() || macModuleReadiness() != null) return@withContext
        if (!interfaceName.matches(Regex("[a-zA-Z0-9_.-]{1,15}"))) return@withContext
        val allocated = usedPreferences.toMutableSet()
        val entries = clients.mapNotNull { client ->
            val mac = client.mac.lowercase()
            val pref = TcRateLimiter.allocateTcPreference(mac, allocated)
            if (validateTarget(interfaceName, client.address, mac, pref) != null) return@mapNotNull null
            allocated += pref
            Triple(mac, client.address, pref)
        }
        if (entries.isEmpty()) return@withContext
        val body = entries.joinToString("\n") { (mac, address, pref) ->
            """
            lock='$CLIENTS/$mac.lock'
            wait_count=0
            while ! mkdir "${'$'}lock" 2>/dev/null; do
              wait_count=${'$'}((wait_count + 1))
              if [ "${'$'}wait_count" -ge 20 ]; then rmdir "${'$'}lock" 2>/dev/null || true; break; fi
              sleep 0.1
            done
            conf='$CLIENTS/$mac.conf'
            state='$CLIENTS/$mac.state'
            if [ ! -r "${'$'}conf" ]; then
              printf '%s|%s|%s|0|0|0|%s|0|total|block\n' '$interfaceName' '$address' '$mac' '$pref' > "${'$'}conf.tmp"
              printf '0 0 0 0 active 0 total\n' > "${'$'}state.tmp"
              chmod 600 "${'$'}conf.tmp" "${'$'}state.tmp"
              mv "${'$'}conf.tmp" "${'$'}conf"
              mv "${'$'}state.tmp" "${'$'}state"
            else
              IFS='|' read -r c_iface c_ip c_mac c_down c_up c_quota c_pref c_blocked c_period c_action < "${'$'}conf" || true
              if [ "${'$'}c_ip" != '$address' ] && [ -n "${'$'}c_mac" ]; then
                printf '%s|%s|%s|%s|%s|%s|%s|%s|%s|%s\n' '$interfaceName' '$address' "${'$'}c_mac" "${'$'}{c_down:-0}" "${'$'}{c_up:-0}" "${'$'}{c_quota:-0}" "${'$'}{c_pref:-$pref}" "${'$'}{c_blocked:-0}" "${'$'}{c_period:-total}" "${'$'}{c_action:-block}" > "${'$'}conf.tmp"
                chmod 600 "${'$'}conf.tmp"
                mv "${'$'}conf.tmp" "${'$'}conf"
              fi
            fi
            rmdir "${'$'}lock" 2>/dev/null || true
            """.trimIndent()
        }
        val script = """
            set -eu
            if [ ! -f '$MODULE/service.sh' ]; then exit 0; fi
            mkdir -p '$CLIENTS'
            $body
            if [ -r '$BASE/quota.pid' ]; then service_pid=$(cat '$BASE/quota.pid' 2>/dev/null); else service_pid=; fi
            if [ -z "${'$'}service_pid" ] || [ ! -r "/proc/${'$'}service_pid/cmdline" ] || ! tr '\000' ' ' < "/proc/${'$'}service_pid/cmdline" | grep -Fq '$MODULE/service.sh'; then
              /system/bin/sh '$MODULE/service.sh' >/dev/null 2>&1 </dev/null &
            fi
        """.trimIndent()
        runRootOutput(script)
    }

    private suspend fun writeProfile(
        config: RateLimitConfig,
        quotaBytes: Long,
        blocked: Boolean? = null,
        period: QuotaPeriod? = null,
        action: QuotaAction? = null,
        resetPeriod: Boolean = false,
        carriedState: String? = null,
        removeLegacy: Boolean = false,
        periodStartDate: String? = null,
        periodEndDate: String? = null,
    ): RateLimitResult {
        val configMac = config.macAddress ?: return RateLimitResult(false, loc("Could not obtain device MAC address.", "Cihaz MAC adresi alınamadı.", "无法获取设备 MAC 地址。"))
        val pref = config.tcPreference ?: TcRateLimiter.allocateTcPreference(configMac, emptySet())
        validateTarget(config.interfaceName, config.address, configMac, pref)?.let { return RateLimitResult(false, it) }
        val speedIsOff = config.downloadMbps == 0 && config.uploadMbps == 0
        if (!speedIsOff && (config.downloadMbps !in 0..1000 || config.uploadMbps !in 0..1000)) {
            return RateLimitResult(false, loc("Speed values must be between 0 and 1000 Mbit/s; 0 means unlimited.", "Hız değerleri 0–1000 Mbit/s arasında olmalı; 0 sınırsızdır.", "速率值必须在 0 到 1000 Mbit/s 之间；0 表示不限速。"))
        }
        if (quotaBytes != 0L && quotaBytes !in MIN_QUOTA_BYTES..MAX_QUOTA_BYTES) {
            return RateLimitResult(false, loc("Invalid quota amount.", "Kota miktarı geçersiz.", "配额数值无效。"))
        }
        val mac = configMac.lowercase()
        val preference = pref
        val uploadMatch = macMatchLine(mac, source = true)
        val downloadMatch = macMatchLine(mac, source = false)
        val legacyDelete = if (removeLegacy) "rm -f '$BASE/quota.conf' '$BASE/quota.state'" else ""
        val blockedExpr = when (blocked) {
            true -> "new_blocked=1"
            false -> "new_blocked=0"
            null -> """
                new_blocked=0
                case "${'$'}{old_blocked:-0}" in 1) new_blocked=1 ;; *) new_blocked=0 ;; esac
            """.trimIndent()
        }
        val periodExpr = if (period != null) {
            "new_period='${period.key}'"
        } else {
            """
            case "${'$'}{old_period:-total}" in total|daily|weekly|monthly|custom) new_period="${'$'}old_period" ;; *) new_period=total ;; esac
            """.trimIndent()
        }
        val periodDatesExpr = if (period == QuotaPeriod.CUSTOM) {
            "new_period_start='$periodStartDate'; new_period_end='$periodEndDate'"
        } else {
            """
            new_period_start="${'$'}{old_period_start:-}"
            new_period_end="${'$'}{old_period_end:-}"
            if [ "${'$'}new_period" != "custom" ]; then new_period_start=; new_period_end=; fi
            """.trimIndent()
        }
        val actionExpr = if (action != null) {
            "new_action='${action.key}'"
        } else {
            """
            case "${'$'}{old_action:-block}" in block|warn|throttle) new_action="${'$'}old_action" ;; *) new_action=block ;; esac
            """.trimIndent()
        }
        val resetPeriodFlag = if (resetPeriod) "1" else "0"
        val stateScript = if (carriedState != null) {
            """
            old_blocked=0; old_period=total; old_action=block
            if [ -r '$CLIENTS/$mac.conf' ]; then
              IFS='|' read -r _ _ _ _ _ _ _ old_blocked old_period old_action old_period_start old_period_end < '$CLIENTS/$mac.conf' || true
            fi
            $blockedExpr
            $periodExpr
            $actionExpr
            $periodDatesExpr
            new_status=${if (carriedState.endsWith("exhausted")) "exhausted" else "active"}
            state_line='$carriedState 0 total'
            """.trimIndent()
        } else {
            """
            old_blocked=0; old_period=total; old_action=block
            if [ -r '$CLIENTS/$mac.conf' ]; then
              IFS='|' read -r _ _ _ _ _ _ _ old_blocked old_period old_action old_period_start old_period_end < '$CLIENTS/$mac.conf' || true
            fi
            case "${'$'}{old_action:-block}" in block|warn|throttle) ;; *) old_action=block ;; esac
            $blockedExpr
            $periodExpr
            $actionExpr
            $periodDatesExpr
            case "${'$'}new_period" in
              daily) now_key=$(date +%Y-%m-%d) ;;
              weekly) now_key=$(date +%G-W%V) ;;
              monthly) now_key=$(date +%Y-%m) ;;
              *) now_key=total ;;
            esac
            cur_down=0; cur_up=0; prev_down=0; prev_up=0; cur_status=active; period_base=0; period_key=""
            if [ -r '$CLIENTS/$mac.state' ]; then
              read -r cur_down cur_up prev_down prev_up cur_status period_base period_key < '$CLIENTS/$mac.state' || true
            fi
                        in_now=0; out_now=0; counters_read=0
            if [ "${'$'}{old_blocked:-0}" != "1" ] && { [ "${'$'}{cur_status:-active}" != "exhausted" ] || [ "${'$'}old_action" = "warn" ] || [ "${'$'}old_action" = "throttle" ]; }; then
              in_now=$(/system/bin/tc -s filter show dev '${config.interfaceName}' ingress pref '$preference' protocol ip 2>/dev/null | awk -v m='$uploadMatch' 'index(${'$'}0,m){found=1} found && /Sent [0-9]+ bytes/{if(match(${'$'}0,/Sent [0-9]+ bytes/)){print substr(${'$'}0,RSTART+5,RLENGTH-11); exit}}')
              out_now=$(/system/bin/tc -s filter show dev '${config.interfaceName}' egress pref '$preference' protocol ip 2>/dev/null | awk -v m='$downloadMatch' 'index(${'$'}0,m){found=1} found && /Sent [0-9]+ bytes/{if(match(${'$'}0,/Sent [0-9]+ bytes/)){print substr(${'$'}0,RSTART+5,RLENGTH-11); exit}}')
              case "${'$'}{in_now:-0}" in ''|*[!0-9]*) in_now=0 ;; esac
              case "${'$'}{out_now:-0}" in ''|*[!0-9]*) out_now=0 ;; esac
                            counters_read=1
            fi
            [ -n "${'$'}period_key" ] || period_key="${'$'}now_key"
            read -r cur_down cur_up period_base period_key new_status prev_down prev_up <<EOF
$(awk -v cd="${'$'}{cur_down:-0}" -v cu="${'$'}{cur_up:-0}" -v pd="${'$'}{prev_down:-0}" -v pu="${'$'}{prev_up:-0}" \
  -v pb="${'$'}{period_base:-0}" -v in_now="${'$'}{in_now:-0}" -v out_now="${'$'}{out_now:-0}" \
    -v read_counters="${'$'}counters_read" -v q='$quotaBytes' -v op="${'$'}{old_period:-total}" -v np="${'$'}new_period" \
  -v pk="${'$'}period_key" -v nk="${'$'}now_key" -v rp='$resetPeriodFlag' '
function fix32(v) {
  v = v + 0
  if (v < 0 && v >= -2147483648) return v + 4294967296
  if (v < 0) return 0
  return v
}
BEGIN {
  cd = fix32(cd); cu = fix32(cu); pd = fix32(pd); pu = fix32(pu); pb = fix32(pb)
  in_now = in_now + 0; out_now = out_now + 0; q = q + 0
  cu = cu + (in_now >= pu ? (in_now - pu) : in_now)
  cd = cd + (out_now >= pd ? (out_now - pd) : out_now)
  if (rp == "1" || (np != "total" && pk != nk)) {
    pb = cd + cu
    pk = nk
  } else if (np == "total") {
    if (op != "total") pb = 0
    pk = "total"
  }
  if (read_counters == "1") { pd = out_now; pu = in_now }
  used = cd + cu - pb
  if (used < 0) used = 0
  st = (q > 0 && used >= q) ? "exhausted" : "active"
  printf "%.0f %.0f %.0f %s %s %.0f %.0f\n", cd, cu, pb, pk, st, pd, pu
}')
EOF
            state_line="${'$'}cur_down ${'$'}cur_up ${'$'}prev_down ${'$'}prev_up ${'$'}new_status ${'$'}period_base ${'$'}period_key"
            """.trimIndent()
        }
        val script = """
            set -eu
            if [ ! -f '$MODULE/service.sh' ]; then echo '__MODULE_MISSING__'; exit 2; fi
            mkdir -p '$CLIENTS'
            lock='$CLIENTS/$mac.lock'
            wait_count=0
            while ! mkdir "${'$'}lock" 2>/dev/null; do
              wait_count=${'$'}((wait_count + 1))
              if [ "${'$'}wait_count" -ge 20 ]; then rmdir "${'$'}lock" 2>/dev/null || true; break; fi
              sleep 0.1
            done
            trap 'rmdir "${'$'}lock" 2>/dev/null || true' EXIT
            $stateScript
            printf '%s|%s|%s|%s|%s|%s|%s|%s|%s|%s|%s|%s\n' '${config.interfaceName}' '${config.address}' '$mac' '${config.downloadMbps}' '${config.uploadMbps}' '$quotaBytes' '$preference' "${'$'}new_blocked" "${'$'}new_period" "${'$'}new_action" "${'$'}new_period_start" "${'$'}new_period_end" > '$CLIENTS/$mac.conf.tmp'
            printf '%s\n' "${'$'}state_line" > '$CLIENTS/$mac.state.tmp'
            chmod 600 '$CLIENTS/$mac.conf.tmp' '$CLIENTS/$mac.state.tmp'
            mv '$CLIENTS/$mac.conf.tmp' '$CLIENTS/$mac.conf'
            mv '$CLIENTS/$mac.state.tmp' '$CLIENTS/$mac.state'
            rmdir "${'$'}lock" 2>/dev/null || true
            $legacyDelete
            if [ -r '$BASE/quota.pid' ]; then service_pid=$(cat '$BASE/quota.pid' 2>/dev/null); else service_pid=; fi
            if [ -z "${'$'}service_pid" ] || [ ! -r "/proc/${'$'}service_pid/cmdline" ] || ! tr '\000' ' ' < "/proc/${'$'}service_pid/cmdline" | grep -Fq '$MODULE/service.sh'; then
              /system/bin/sh '$MODULE/service.sh' >/dev/null 2>&1 </dev/null &
            fi
            echo '__PROFILE_SAVED__'
        """.trimIndent()
        return root(script, loc("Could not save device profile.", "Cihaz profili kaydedilemedi.", "无法保存设备配置。"), "__PROFILE_SAVED__")
    }

    private fun parseProfileEntry(
        macValue: String?,
        configValue: String?,
        stateValue: String?,
        statusValue: String?,
        rulesValue: String? = null,
    ): Triple<QuotaState, Long, Long>? {
        val mac = macValue?.lowercase() ?: return null
        val config = configValue?.split('|') ?: return null
        if (config.size !in 7..12) return null
        val iface = config[0]
        val address = config[1]
        val savedMac = config[2].lowercase()
        val down = config[3].toIntOrNull() ?: return null
        val up = config[4].toIntOrNull() ?: return null
        val quota = config[5].toLongOrNull() ?: return null
        val pref = config[6].toIntOrNull() ?: return null
        val blockedRaw = config.getOrNull(7)
        if (blockedRaw != null && blockedRaw != "0" && blockedRaw != "1") return null
        val blocked = blockedRaw == "1"
        val period = QuotaPeriod.fromKey(config.getOrNull(8))
        val action = QuotaAction.fromKey(config.getOrNull(9))
        val customStart = config.getOrNull(10)?.takeIf(String::isNotBlank)
        val customEnd = config.getOrNull(11)?.takeIf(String::isNotBlank)
        val state = stateValue.orEmpty().trim().split(Regex("\\s+"))
        val runtimeStatus = statusValue?.let { runCatching { JSONObject(it) }.getOrNull() }
        val rulesJson = rulesValue?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (mac != savedMac || validateTarget(iface, address, mac, pref) != null || down !in 0..1000 || up !in 0..1000 || quota < 0L) return null
        if (period == QuotaPeriod.CUSTOM) {
            val start = runCatching { LocalDate.parse(customStart) }.getOrNull() ?: return null
            val end = runCatching { LocalDate.parse(customEnd) }.getOrNull() ?: return null
            if (start.isAfter(end)) return null
        }
        val downloaded = state.getOrNull(0)?.toLongOrNull() ?: 0L
        val uploaded = state.getOrNull(1)?.toLongOrNull() ?: 0L
        val prevDown = state.getOrNull(2)?.toLongOrNull() ?: 0L
        val prevUp = state.getOrNull(3)?.toLongOrNull() ?: 0L
        val periodBase = state.getOrNull(5)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val periodKey = state.getOrNull(6)?.takeIf(String::isNotBlank) ?: period.key
        val quotaState = QuotaState(
            interfaceName = iface,
            address = address,
            macAddress = mac,
            tcPreference = pref,
            downloadedBytes = downloaded,
            uploadedBytes = uploaded,
            quotaBytes = quota,
            exhausted = state.getOrNull(4) == "exhausted",
            blocked = blocked,
            quotaPeriod = period,
            quotaAction = action,
            periodBaseBytes = periodBase,
            periodKey = periodKey,
            customPeriodStartDate = customStart,
            customPeriodEndDate = customEnd,
            applyStatus = runtimeStatus?.optString("state")?.takeIf { it in setOf("syncing", "applied", "waiting", "failed", "disabled") } ?: "unknown",
            applyLastError = runtimeStatus?.optString("lastError")?.takeIf(String::isNotBlank),
            applyLastSyncAtMillis = runtimeStatus?.optLong("lastSyncAtMillis")?.takeIf { it > 0L },
            activeReason = runtimeStatus?.optString("activeReason").orEmpty(),
            effectiveDownMbps = runtimeStatus?.optInt("effectiveDownMbps", 0)?.coerceAtLeast(0) ?: 0,
            effectiveUpMbps = runtimeStatus?.optInt("effectiveUpMbps", 0)?.coerceAtLeast(0) ?: 0,
            rules = ClientRules.fromJson(rulesJson),
            rateLimit = if (down > 0 || up > 0) RateLimitConfig(iface, address, down, up, macAddress = mac, tcPreference = pref) else null,
        )
        return Triple(quotaState, prevDown, prevUp)
    }

    private fun parseLegacy(configValue: String?, stateValue: String?): QuotaState? {
        val config = configValue?.split('|') ?: return null
        val state = stateValue.orEmpty().trim().split(Regex("\\s+"))
        if (config.size !in 5..6 || state.size < 5) return null
        val iface = config[0]
        val address = config[1]
        val mac = if (config.size == 6) config[2].takeIf(String::isNotBlank) else null
        val offset = if (config.size == 6) 3 else 2
        val down = config[offset].toIntOrNull() ?: return null
        val up = config[offset + 1].toIntOrNull() ?: return null
        val quota = config[offset + 2].toLongOrNull() ?: return null
        if (!iface.matches(Regex("[a-zA-Z0-9_.-]{1,15}")) || !address.matches(Regex("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}")) ||
            (mac != null && validateTarget(iface, address, mac) != null) || quota <= 0L) return null
        return QuotaState(
            interfaceName = iface,
            address = address,
            macAddress = mac,
            tcPreference = 1,
            downloadedBytes = state[0].toLongOrNull() ?: 0L,
            uploadedBytes = state[1].toLongOrNull() ?: 0L,
            quotaBytes = quota,
            exhausted = state[4] == "exhausted",
            rateLimit = if (down > 0 && up > 0) RateLimitConfig(iface, address, down, up, ruleVersion = 2, macAddress = mac, tcPreference = 1) else null,
        )
    }

    private fun validateRateLimit(config: RateLimitConfig): String? {
        val mac = config.macAddress ?: return loc("Could not obtain device MAC address.", "Cihaz MAC adresi alınamadı.", "无法获取设备 MAC 地址。")
        val pref = config.tcPreference ?: 1000
        return validateTarget(config.interfaceName, config.address, mac, pref).takeIf { it != null }
            ?: if (config.downloadMbps !in 0..1000 || config.uploadMbps !in 0..1000 || config.downloadMbps == 0 && config.uploadMbps == 0) {
                loc("At least one speed must be between 1 and 1000 Mbit/s; 0 means unlimited.", "Hızlardan en az biri 1–1000 Mbit/s olmalı; 0 sınırsızdır.", "至少一个速率必须在 1 到 1000 Mbit/s 之间；0 表示不限速。")
            } else null
    }

    private fun validateTarget(interfaceName: String, address: String, macAddress: String, tcPreference: Int = 1000): String? {
        if (!interfaceName.matches(Regex("[a-zA-Z0-9_.-]{1,15}"))) return loc("Invalid hotspot interface name.", "Hotspot arayüz adı geçersiz.", "热点接口名称无效。")
        val parts = address.split('.')
        if (parts.size != 4 || parts.any { it.toIntOrNull()?.let { value -> value in 0..255 } != true }) return loc("Invalid device IP address.", "Cihaz IP adresi geçersiz.", "设备 IP 地址无效。")
        if (!macAddress.matches(Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}"))) return loc("Invalid device MAC address.", "Cihaz MAC adresi geçersiz.", "设备 MAC 地址无效。")
        if (tcPreference !in 1000..60000) return loc("Invalid device filter priority.", "Cihaz filtre önceliği geçersiz.", "设备过滤优先级无效。")
        return null
    }

    private fun sameClient(firstMac: String?, secondMac: String): Boolean = firstMac?.equals(secondMac, ignoreCase = true) == true

    suspend fun restartCoreDaemon(): RateLimitResult = withContext(Dispatchers.IO) {
        val script = """
            if [ ! -f '$MODULE/pocketd.sh' ]; then echo '__MODULE_MISSING__'; exit 2; fi
            if [ -e '$MODULE/disable' ]; then echo '__MODULE_DISABLED__'; exit 3; fi
            pkill -x pocketd 2>/dev/null || true
            SUP_OK=0
            if [ -r '$BASE/pocketd.supervisor.pid' ]; then
              OLD=$(cat '$BASE/pocketd.supervisor.pid' 2>/dev/null | tr -d '[:space:]')
              case "${'$'}OLD" in
                ''|*[!0-9]*) ;;
                *)
                  if [ -r "/proc/${'$'}OLD/cmdline" ] && tr '\000' ' ' < "/proc/${'$'}OLD/cmdline" | grep -Fq '$MODULE/pocketd.sh'; then
                    SUP_OK=1
                  fi
                  ;;
              esac
            fi
            if [ "${'$'}SUP_OK" -eq 0 ]; then
              nohup /system/bin/sh '$MODULE/pocketd.sh' </dev/null >/dev/null 2>&1 &
            fi
            I=0
            while [ "${'$'}I" -lt 8 ]; do
              PID=$(pidof pocketd 2>/dev/null | awk '{print $1}' || true)
              if [ -n "${'$'}PID" ]; then
                echo "__RESTART_OK__:${'$'}PID"
                exit 0
              fi
              sleep 0.5
              I=$((I + 1))
            done
            echo '__RESTART_FAIL__'
            exit 1
        """.trimIndent()
        val process = try {
            ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            return@withContext RateLimitResult(false, error.localizedMessage ?: loc("Could not restart Core service.", "Core servisi yeniden başlatılamadı.", "无法重启 Core 服务。"))
        }
        if (!process.waitFor(12, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return@withContext RateLimitResult(false, loc("Core service restart timed out.", "Core servisi yeniden başlatma zaman aşımına uğradı.", "Core 服务重启超时。"))
        }
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val pidMatch = Regex("__RESTART_OK__:(\\d+)").find(output)?.groupValues?.get(1)
        when {
            pidMatch != null && process.exitValue() == 0 ->
                RateLimitResult(true, loc("Core service restarted (PID $pidMatch).", "Core servisi yeniden başlatıldı (PID $pidMatch).", "Core 服务已重启（PID $pidMatch）。"))
            "__MODULE_MISSING__" in output ->
                RateLimitResult(false, loc("Install the Pocket Router Core module (KernelSU/Magisk/APatch) and reboot first.", "Önce Pocket Router Core modülünü (KernelSU/Magisk/APatch) kurup telefonu yeniden başlat.", "请先安装 Pocket Router Core 模块（KernelSU/Magisk/APatch）并重启。"))
            "__MODULE_DISABLED__" in output ->
                RateLimitResult(false, loc("Pocket Router Core module is disabled.", "Pocket Router Core modülü devre dışı.", "Pocket Router Core 模块已停用。"))
            else ->
                RateLimitResult(false, loc("Could not restart Core service. Check pocketd.err.", "Core servisi yeniden başlatılamadı. pocketd.err dosyasını kontrol et.", "无法重启 Core 服务。请检查 pocketd.err。"))
        }
    }

    private fun macModuleReadiness(): String? {
        val status = runRootOutput("cat '$MODULE/module.prop' 2>/dev/null; [ -e '$MODULE/update' ] && echo __REBOOT_PENDING__; [ -e '$MODULE/disable' ] && echo __MODULE_DISABLED__; echo __STATUS_READ__")
            ?: return loc("Could not read Pocket Router Core module.", "Pocket Router Core modülü okunamadı.", "无法读取 Pocket Router Core 模块。")
        val version = Regex("(?m)^versionCode=(\\d+)$").find(status)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return if (version < MINIMUM_MODULE_VERSION_CODE || "__REBOOT_PENDING__" in status || "__MODULE_DISABLED__" in status) {
            loc("Pocket Router Core 0.7.0 or newer is required. Reboot after updating the module.", "Pocket Router Core 0.7.0 veya üzeri gerekli. Modülü güncelledikten sonra telefonu yeniden başlat.", "需要 Pocket Router Core 0.7.0 或更高版本。更新模块后请重启。")
        } else null
    }

    private fun macMatchLine(mac: String, source: Boolean): String {
        val bytes = mac.split(':')
        return if (source) "match ${bytes.take(4).joinToString("")}/ffffffff at -8"
        else "match 0000${bytes[0]}${bytes[1]}/0000ffff at -16"
    }

    private fun ipv4MatchLine(address: String, source: Boolean): String {
        val hex = address.split('.').joinToString("") { it.toInt().toString(16).padStart(2, '0') }
        return "match ${hex}/ffffffff at ${if (source) 12 else 16}"
    }

    private fun runRootOutput(script: String): String? = try {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        if (!process.waitFor(8, TimeUnit.SECONDS)) { process.destroyForcibly(); return null }
        if (process.exitValue() != 0) null else process.inputStream.bufferedReader().use { it.readText() }
    } catch (_: Exception) { null }

    private fun runRoot(script: String, fallback: String, marker: String): RateLimitResult = try {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        if (!process.waitFor(10, TimeUnit.SECONDS)) { process.destroyForcibly(); return RateLimitResult(false, loc("Root command timed out.", "Root komutu zaman aşımına uğradı.", "Root 命令超时。")) }
        val output = process.inputStream.bufferedReader().use { it.readText() }
        when {
            marker in output && process.exitValue() == 0 -> RateLimitResult(true, loc("Device profile updated.", "Cihaz profili güncellendi.", "设备配置已更新。"))
            "__MODULE_MISSING__" in output -> RateLimitResult(false, loc("Install the Pocket Router Core module (KernelSU/Magisk/APatch) and reboot first.", "Önce Pocket Router Core modülünü (KernelSU/Magisk/APatch) kurup telefonu yeniden başlat.", "请先安装 Pocket Router Core 模块（KernelSU/Magisk/APatch）并重启。"))
            else -> RateLimitResult(false, output.lineSequence().lastOrNull(String::isNotBlank) ?: fallback)
        }
    } catch (error: Exception) { RateLimitResult(false, error.localizedMessage ?: fallback) }

    private suspend fun root(script: String, fallback: String, marker: String = "__PROFILE_SAVED__"): RateLimitResult = withContext(Dispatchers.IO) {
        runRoot(script, fallback, marker)
    }
}
