package dev.pocketrouter

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

data class RateLimitConfig(
    val interfaceName: String,
    val address: String,
    val downloadMbps: Int,
    val uploadMbps: Int,
    val ruleVersion: Int = 3,
    val macAddress: String? = null,
    val tcPreference: Int? = null,
)

data class RateLimitResult(val success: Boolean, val message: String)

data class TrafficUsage(
    val uploadBytes: Long,
    val downloadBytes: Long,
    val uploadDroppedPackets: Long,
    val downloadDroppedPackets: Long,
)

object TcRateLimiter {
    private const val HANDLE = "0x5052"
    private const val OLD_UPLOAD_PREF_BASE = 45000
    private const val OLD_DOWNLOAD_PREF_BASE = 46000
    private const val ACTIVE_PREF = 1

    suspend fun readUsage(config: RateLimitConfig): TrafficUsage? = withContext(Dispatchers.IO) {
        if (!isValidTarget(config)) {
            return@withContext null
        }
        val uploadMatch = config.macAddress?.let { macMatchLine(it, source = true) } ?: ipMatchLine(config.address, source = true)
        val downloadMatch = config.macAddress?.let { macMatchLine(it, source = false) } ?: ipMatchLine(config.address, source = false)
        val pref = activePreference(config)
        val script = """
            echo __INGRESS__
            tc -s filter show dev '${config.interfaceName}' ingress pref '$pref' protocol ip 2>/dev/null
            echo __EGRESS__
            tc -s filter show dev '${config.interfaceName}' egress pref '$pref' protocol ip 2>/dev/null
        """.trimIndent()
        try {
            val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return@withContext null
            }
            val output = process.inputStream.bufferedReader().use { it.readText() }
            if (process.exitValue() != 0) return@withContext null
            val ingress = output.substringAfter("__INGRESS__").substringBefore("__EGRESS__")
            val egress = output.substringAfter("__EGRESS__", "")
            val upload = parseActionStats(ingress, uploadMatch) ?: return@withContext null
            val download = parseActionStats(egress, downloadMatch) ?: return@withContext null
            TrafficUsage(upload.first, download.first, upload.second, download.second)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun remove(config: RateLimitConfig): RateLimitResult = withContext(Dispatchers.IO) {
        if (!isValidTarget(config)) {
            return@withContext RateLimitResult(false, "Arayüz veya IP adresi geçersiz.")
        }
        val hostPart = config.address.substringAfterLast('.').toInt()
        val oldUploadPref = OLD_UPLOAD_PREF_BASE + hostPart
        val oldDownloadPref = OLD_DOWNLOAD_PREF_BASE + hostPart
        val uploadPref = if (config.ruleVersion >= 3 && config.macAddress != null) activePreference(config)
        else if (config.ruleVersion >= 2) ACTIVE_PREF else oldUploadPref
        val downloadPref = if (config.ruleVersion >= 3 && config.macAddress != null) activePreference(config)
        else if (config.ruleVersion >= 2) ACTIVE_PREF else oldDownloadPref
        val uploadMatch = config.macAddress?.let { macMatchLine(it, source = true) } ?: ipMatchLine(config.address, source = true)
        val downloadMatch = config.macAddress?.let { macMatchLine(it, source = false) } ?: ipMatchLine(config.address, source = false)
        val script = """
            iface='${config.interfaceName}'
            if tc filter show dev "${'$'}iface" ingress pref '$uploadPref' protocol ip 2>/dev/null | grep -Fq '$uploadMatch'; then tc filter del dev "${'$'}iface" ingress pref '$uploadPref' protocol ip u32 2>/dev/null || true; fi
            if tc filter show dev "${'$'}iface" egress pref '$downloadPref' protocol ip 2>/dev/null | grep -Fq '$downloadMatch'; then tc filter del dev "${'$'}iface" egress pref '$downloadPref' protocol ip u32 2>/dev/null || true; fi
            tc filter del dev "${'$'}iface" ingress pref '$oldUploadPref' protocol ip u32 2>/dev/null || true
            tc filter del dev "${'$'}iface" egress pref '$oldDownloadPref' protocol ip u32 2>/dev/null || true
            echo '__REMOVED__'
        """.trimIndent()
        runRoot(script, "Sınır kuralı kaldırılamadı.")
    }

    private fun isValidTarget(config: RateLimitConfig): Boolean =
        config.interfaceName.matches(Regex("[a-zA-Z0-9_.-]{1,15}")) && isIpv4(config.address) &&
                (config.macAddress == null || isMacAddress(config.macAddress))

    private fun isMacAddress(mac: String): Boolean = mac.matches(Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}"))

    private fun activePreference(config: RateLimitConfig): Int = when {
        config.ruleVersion >= 3 && config.macAddress != null -> config.tcPreference ?: stableTcPreference(config.macAddress)
        config.ruleVersion >= 2 -> ACTIVE_PREF
        else -> config.address.substringAfterLast('.').toInt() + OLD_UPLOAD_PREF_BASE
    }

    private fun isIpv4(address: String): Boolean {
        val parts = address.split('.')
        return parts.size == 4 && parts.all { part ->
            part.toIntOrNull()?.let { it in 0..255 } == true && part.isNotEmpty()
        }
    }

    private fun ipMatchLine(address: String, source: Boolean): String {
        val clientHex = address.split('.').joinToString("") { it.toInt().toString(16).padStart(2, '0') }
        return "match ${clientHex}/ffffffff at ${if (source) 12 else 16}"
    }

    internal fun macMatchLine(mac: String, source: Boolean): String {
        val bytes = mac.split(':')
        return if (source) {
            "match ${bytes.take(4).joinToString("")}/ffffffff at -8"
        } else {
            "match 0000${bytes[0]}${bytes[1]}/0000ffff at -16"
        }
    }

    fun allocateTcPreference(macAddress: String, usedPreferences: Set<Int>): Int {
        val rangeStart = 1000
        val rangeSize = 59000
        var candidate = stableTcPreference(macAddress)
        repeat(rangeSize) {
            if (candidate !in usedPreferences) return candidate
            candidate = rangeStart + ((candidate - rangeStart + 1) % rangeSize)
        }
        return candidate
    }

    private fun stableTcPreference(macAddress: String): Int {
        var hash = 0x811c9dc5.toInt()
        macAddress.lowercase().forEach { character ->
            hash = (hash xor character.code) * 0x01000193
        }
        return 1000 + ((hash.toLong() and 0xffffffffL) % 59000L).toInt()
    }

    internal fun parseActionStats(output: String, matchLine: String): Pair<Long, Long>? {
        val lines = output.lineSequence().toList()
        val matchIndex = lines.indexOfFirst { it.contains(matchLine, ignoreCase = true) }
        if (matchIndex < 0) return null
        val actionIndex = (matchIndex until lines.size).firstOrNull { "Action statistics:" in lines[it] } ?: return null
        val statsLine = (actionIndex + 1 until lines.size).asSequence().map { lines[it] }.firstOrNull { "Sent " in it } ?: return null
        val stats = Regex("Sent (\\d+) bytes \\d+ pkt \\(dropped (\\d+),").find(statsLine) ?: return null
        val bytes = stats.groupValues[1].toLongOrNull() ?: return null
        val dropped = stats.groupValues[2].toLongOrNull() ?: return null
        return bytes to dropped
    }

    private fun runRoot(script: String, fallback: String): RateLimitResult {
        return try {
            val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
            val finished = process.waitFor(10, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return RateLimitResult(false, "Root komutu zaman aşımına uğradı.")
            }
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val success = process.exitValue() == 0 && "__REMOVED__" in output
            if (success) RateLimitResult(true, "Sınır kaldırıldı.")
            else {
                val detail = output.lineSequence().lastOrNull { it.isNotBlank() } ?: fallback
                RateLimitResult(false, detail)
            }
        } catch (error: Exception) {
            RateLimitResult(false, error.localizedMessage ?: fallback)
        }
    }
}
