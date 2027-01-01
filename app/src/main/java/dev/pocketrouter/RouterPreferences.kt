package dev.pocketrouter

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

private const val RATE_LIMIT_PREFERENCES = "pocket_router_rate_limit"
private const val SPEED_UNIT_KEY = "speed_limit_unit"
private const val DEVICE_NAME_PREFERENCES = "pocket_router_device_names"
private const val DEVICE_PRESENCE_PREFERENCES = "pocket_router_device_presence"
private const val DEVICE_PRESENCE_KEY = "records"
private const val MAX_KNOWN_DEVICES = 500

internal fun parsePresenceName(item: JSONObject): String? {
    if (item.isNull("name")) return null
    val raw = item.optString("name", "").trim()
    return raw.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
}

private data class DevicePresenceRecord(
    val mac: String,
    val address: String,
    val name: String?,
    val firstSeenAtMillis: Long,
    val lastSeenAtMillis: Long,
)

internal fun mergeKnownDevices(
    context: Context,
    discovered: List<HotspotClient>,
    discoverySucceeded: Boolean = true,
    daemonKnown: List<HotspotClient> = emptyList(),
): List<HotspotClient> {
    val preferences = context.getSharedPreferences(DEVICE_PRESENCE_PREFERENCES, Context.MODE_PRIVATE)
    val records = linkedMapOf<String, DevicePresenceRecord>()
    val saved = runCatching { JSONArray(preferences.getString(DEVICE_PRESENCE_KEY, "[]")) }.getOrNull() ?: JSONArray()
    for (index in 0 until saved.length()) {
        val item = saved.optJSONObject(index) ?: continue
        val mac = item.optString("mac").lowercase()
        val address = item.optString("address")
        val lastSeen = item.optLong("lastSeenAtMillis", 0L)
        val firstSeen = item.optLong("firstSeenAtMillis", lastSeen)
        if (!mac.matches(Regex("[0-9a-f]{2}(:[0-9a-f]{2}){5}")) || address.isBlank() || lastSeen <= 0L) continue
        records[mac] = DevicePresenceRecord(mac, address, parsePresenceName(item), firstSeen, lastSeen)
    }

    daemonKnown.forEach { entry ->
        val mac = entry.mac.lowercase()
        val lastSeen = entry.lastSeenAtMillis ?: 0L
        if (!mac.matches(Regex("[0-9a-f]{2}(:[0-9a-f]{2}){5}")) || entry.address.isBlank() || lastSeen <= 0L) return@forEach
        val firstSeen = (entry.firstSeenAtMillis ?: lastSeen).takeIf { it > 0L } ?: lastSeen
        val previous = records[mac]
        if (previous == null) {
            records[mac] = DevicePresenceRecord(mac, entry.address, entry.name, firstSeen, lastSeen)
        } else {
            val mergedFirst = minOf(previous.firstSeenAtMillis, firstSeen)
            val mergedLast = maxOf(previous.lastSeenAtMillis, lastSeen)
            val mergedAddr = if (lastSeen > previous.lastSeenAtMillis) entry.address else previous.address
            records[mac] = DevicePresenceRecord(mac, mergedAddr, previous.name ?: entry.name, mergedFirst, mergedLast)
        }
    }

    val now = System.currentTimeMillis()
    if (discoverySucceeded) discovered.forEach { client ->
        val mac = client.mac.lowercase()
        if (!mac.matches(Regex("[0-9a-f]{2}(:[0-9a-f]{2}){5}")) || client.address.isBlank()) return@forEach
        val previous = records[mac]
        val validName = client.name?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        records[mac] = DevicePresenceRecord(mac, client.address, validName ?: previous?.name, previous?.firstSeenAtMillis ?: now, now)
    }

    val retained = records.values.sortedByDescending { it.lastSeenAtMillis }.take(MAX_KNOWN_DEVICES)
    val json = JSONArray()
    retained.forEach { record ->
        json.put(
            JSONObject()
                .put("mac", record.mac)
                .put("address", record.address)
                .apply { if (record.name != null) put("name", record.name) }
                .put("firstSeenAtMillis", record.firstSeenAtMillis)
                .put("lastSeenAtMillis", record.lastSeenAtMillis),
        )
    }
    preferences.edit().putString(DEVICE_PRESENCE_KEY, json.toString()).apply()

    val currentByMac = discovered.associateBy { it.mac.lowercase() }
    return retained.map { record ->
        val current = currentByMac[record.mac]
        if (current != null) {
            current.copy(
                name = current.name?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) } ?: record.name,
                isOnline = true,
                isPresenceKnown = discoverySucceeded,
                firstSeenAtMillis = record.firstSeenAtMillis,
                lastSeenAtMillis = record.lastSeenAtMillis,
            )
        } else {
            HotspotClient(
                address = record.address,
                mac = record.mac,
                name = record.name,
                isOnline = false,
                isPresenceKnown = discoverySucceeded,
                firstSeenAtMillis = record.firstSeenAtMillis,
                lastSeenAtMillis = record.lastSeenAtMillis,
            )
        }
    }.sortedWith(compareByDescending<HotspotClient> { it.isOnline }.thenByDescending { it.lastSeenAtMillis ?: 0L })
}

internal fun loadSavedDeviceNames(context: Context): Map<String, String> =
    context.getSharedPreferences(DEVICE_NAME_PREFERENCES, Context.MODE_PRIVATE).all
        .mapNotNull { (key, value) ->
            if (!key.startsWith("device_name_") || value !is String || value.isBlank()) return@mapNotNull null
            key.removePrefix("device_name_").lowercase() to value
        }
        .toMap()

internal fun saveDeviceName(context: Context, mac: String, name: String?) {
    val preferences = context.getSharedPreferences(DEVICE_NAME_PREFERENCES, Context.MODE_PRIVATE)
    val key = "device_name_${mac.lowercase()}"
    preferences.edit().apply {
        if (name == null) remove(key) else putString(key, name)
    }.apply()
}

internal fun saveDeviceNames(context: Context, names: Map<String, String>) {
    val preferences = context.getSharedPreferences(DEVICE_NAME_PREFERENCES, Context.MODE_PRIVATE)
    preferences.edit().apply {
        clear()
        names.forEach { (mac, name) -> if (name.isNotBlank()) putString("device_name_${mac.lowercase()}", name) }
    }.apply()
}

internal fun loadSavedRateLimits(context: Context): Map<String, RateLimitConfig> {
    val preferences = context.getSharedPreferences(RATE_LIMIT_PREFERENCES, Context.MODE_PRIVATE)
    val saved = linkedMapOf<String, RateLimitConfig>()
    preferences.all.forEach { (key, value) ->
        if (!key.startsWith("rate_profile_") || value !is String) return@forEach
        val mac = key.removePrefix("rate_profile_").lowercase()
        val fields = value.split('|')
        if (fields.size != 5) return@forEach
        val (iface, address, downValue, upValue, prefValue) = fields
        val down = downValue.toIntOrNull() ?: return@forEach
        val up = upValue.toIntOrNull() ?: return@forEach
        val pref = prefValue.toIntOrNull() ?: return@forEach
        if (down !in 0..1000 || up !in 0..1000 || down == 0 && up == 0 || pref !in 1000..60000) return@forEach
        saved[mac] = RateLimitConfig(iface, address, down, up, ruleVersion = 3, macAddress = mac, tcPreference = pref)
    }

    if (saved.isEmpty()) {
        val address = preferences.getString("address", null)
        val interfaceName = preferences.getString("interface", null)
        val download = preferences.getInt("download_mbps", 0)
        val upload = preferences.getInt("upload_mbps", 0)
        if (address != null && interfaceName != null && download in 0..1000 && upload in 0..1000 && (download > 0 || upload > 0)) {
            val mac = preferences.getString("mac_address", null)
            val ruleVersion = preferences.getInt("rule_version", 1)
            val key = mac?.lowercase() ?: "legacy:$address"
            saved[key] = RateLimitConfig(interfaceName, address, download, upload, ruleVersion, mac)
        }
    }
    return saved
}

internal fun saveRateLimit(context: Context, config: RateLimitConfig) {
    val mac = config.macAddress?.lowercase() ?: return
    val preferences = context.getSharedPreferences(RATE_LIMIT_PREFERENCES, Context.MODE_PRIVATE)
    preferences.edit()
        .putString(
            "rate_profile_$mac",
            "${config.interfaceName}|${config.address}|${config.downloadMbps}|${config.uploadMbps}|${config.tcPreference ?: return}",
        )
        .remove("address")
        .remove("interface")
        .remove("mac_address")
        .remove("download_mbps")
        .remove("upload_mbps")
        .remove("rule_version")
        .apply()
}

internal fun clearSavedRateLimit(context: Context, macAddress: String) {
    context.getSharedPreferences(RATE_LIMIT_PREFERENCES, Context.MODE_PRIVATE).edit()
        .remove("rate_profile_${macAddress.lowercase()}")
        .apply()
}

internal fun clearAllSavedRateLimits(context: Context) {
    context.getSharedPreferences(RATE_LIMIT_PREFERENCES, Context.MODE_PRIVATE).edit()
        .clear()
        .apply()
}

internal fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1_048_576L -> "%.1f KB".format(java.util.Locale.ROOT, bytes / 1024.0)
    bytes < 1_073_741_824L -> "%.1f MB".format(java.util.Locale.ROOT, bytes / 1_048_576.0)
    else -> "%.2f GB".format(java.util.Locale.ROOT, bytes / 1_073_741_824.0)
}

internal fun formatSpeed(bytesPerSec: Long, unit: SpeedUnit = SpeedUnit.MBS): String = when (unit) {
    SpeedUnit.MBS -> when {
        bytesPerSec <= 0L -> "0 B/s"
        bytesPerSec < 1024L -> "$bytesPerSec B/s"
        bytesPerSec < 1_048_576L -> "%.1f KB/s".format(java.util.Locale.ROOT, bytesPerSec / 1024.0)
        else -> "%.2f MB/s".format(java.util.Locale.ROOT, bytesPerSec / 1_048_576.0)
    }
    SpeedUnit.MBPS -> {
        val bitsPerSec = bytesPerSec * 8.0
        when {
            bytesPerSec <= 0L -> "0 bit/s"
            bitsPerSec < 1_000.0 -> "${bitsPerSec.toLong()} bit/s"
            bitsPerSec < 1_000_000.0 -> "%.1f Kbit/s".format(java.util.Locale.ROOT, bitsPerSec / 1_000.0)
            bitsPerSec < 1_000_000_000.0 -> "%.2f Mbit/s".format(java.util.Locale.ROOT, bitsPerSec / 1_000_000.0)
            else -> "%.2f Gbit/s".format(java.util.Locale.ROOT, bitsPerSec / 1_000_000_000.0)
        }
    }
}

internal fun computeRate(current: Long, previous: Long?, elapsedMs: Long): Long {
    if (previous == null || current <= previous || elapsedMs <= 0L) return 0L
    return (current - previous) * 1000L / elapsedMs
}

internal enum class SpeedUnit(val key: String, val label: String) {
    MBPS("mbps", "Mbit/s"),
    MBS("mbs", "MB/s");

    companion object {
        fun fromKey(key: String?): SpeedUnit = entries.firstOrNull { it.key == key } ?: MBPS
    }
}

internal fun loadSpeedUnit(context: Context): SpeedUnit {
    val raw = context.getSharedPreferences(RATE_LIMIT_PREFERENCES, Context.MODE_PRIVATE)
        .getString(SPEED_UNIT_KEY, SpeedUnit.MBPS.key)
    return SpeedUnit.fromKey(raw)
}

internal fun saveSpeedUnit(context: Context, unit: SpeedUnit) {
    context.getSharedPreferences(RATE_LIMIT_PREFERENCES, Context.MODE_PRIVATE).edit()
        .putString(SPEED_UNIT_KEY, unit.key)
        .apply()
}

internal fun formatSpeedLimitInput(mbps: Int, unit: SpeedUnit): String {
    if (mbps <= 0) return "0"
    return when (unit) {
        SpeedUnit.MBPS -> mbps.toString()
        SpeedUnit.MBS -> {
            val formatted = String.format(Locale.US, "%.2f", mbps / 8.0)
            formatted.trimEnd('0').trimEnd('.')
        }
    }
}

internal fun formatSpeedEquivalent(mbps: Int, currentUnit: SpeedUnit): String = when (currentUnit) {
    SpeedUnit.MBPS -> "${formatSpeedLimitInput(mbps, SpeedUnit.MBS)} MB/s"
    SpeedUnit.MBS -> "$mbps Mbit/s"
}

internal fun parseSpeedLimitToMbps(
    raw: String,
    unit: SpeedUnit,
    minMbps: Int = 0,
    maxMbps: Int = 1000,
): Int? {
    val normalized = raw.trim().replace(',', '.')
    if (normalized.isEmpty()) return null
    val mbps = when (unit) {
        SpeedUnit.MBPS -> normalized.toIntOrNull() ?: return null
        SpeedUnit.MBS -> {
            val value = normalized.toDoubleOrNull() ?: return null
            if (!value.isFinite() || value < 0.0) return null
            if (value == 0.0) 0 else (value * 8.0).roundToInt().coerceAtLeast(1)
        }
    }
    return mbps.takeIf { it in minMbps..maxMbps }
}

internal fun quotaBytes(amountText: String, unit: String): Long? {
    val amount = amountText.toLongOrNull()?.takeIf { it > 0 } ?: return null
    val multiplier = when (unit) {
        "MB" -> 1_048_576L
        "GB" -> 1_073_741_824L
        else -> return null
    }
    val bytes = amount * multiplier
    return bytes.takeIf { it in 1_048_576L..1_073_741_824_000L }
}
