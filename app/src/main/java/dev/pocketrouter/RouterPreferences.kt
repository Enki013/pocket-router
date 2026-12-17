package dev.pocketrouter

import android.content.Context

private const val RATE_LIMIT_PREFERENCES = "pocket_router_rate_limit"
private const val DEVICE_NAME_PREFERENCES = "pocket_router_device_names"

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
        if (down !in 1..1000 || up !in 1..1000 || pref !in 1000..60000) return@forEach
        saved[mac] = RateLimitConfig(iface, address, down, up, ruleVersion = 3, macAddress = mac, tcPreference = pref)
    }

    if (saved.isEmpty()) {
        val address = preferences.getString("address", null)
        val interfaceName = preferences.getString("interface", null)
        val download = preferences.getInt("download_mbps", 0)
        val upload = preferences.getInt("upload_mbps", 0)
        if (address != null && interfaceName != null && download in 1..1000 && upload in 1..1000) {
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

internal fun formatBytes(bytes: Long): String {
    val megabytes = bytes / (1024.0 * 1024.0)
    return if (megabytes >= 1024.0) "%.2f GB".format(java.util.Locale.ROOT, megabytes / 1024.0)
    else "%.1f MB".format(java.util.Locale.ROOT, megabytes)
}

internal fun formatSpeed(bytesPerSec: Long): String = when {
    bytesPerSec <= 0L -> "0 B/s"
    bytesPerSec < 1024L -> "$bytesPerSec B/s"
    bytesPerSec < 1_048_576L -> "%.1f KB/s".format(java.util.Locale.ROOT, bytesPerSec / 1024.0)
    else -> "%.2f MB/s".format(java.util.Locale.ROOT, bytesPerSec / 1_048_576.0)
}

internal fun computeRate(current: Long, previous: Long?, elapsedMs: Long): Long {
    if (previous == null || current <= previous || elapsedMs <= 0L) return 0L
    return (current - previous) * 1000L / elapsedMs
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
