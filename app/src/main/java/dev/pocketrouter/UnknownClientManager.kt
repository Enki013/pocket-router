package dev.pocketrouter

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.app.Notification
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Unknown client policy: sends a notification when a new MAC is seen for the
 * first time and optionally blocks the device automatically. The policy is also
 * synced to the Go daemon (`unknown_policy.json`) so new devices are detected
 * and blocked even while the app is closed.
 */
object UnknownClientManager {
    private const val BASE = "/data/adb/pocket-router"
    private const val POLICY_PATH = "$BASE/unknown_policy.json"
    private const val EVENTS_PATH = "$BASE/unknown_events.json"
    private const val PREFERENCES = "pocket_router_unknown_clients"
    private const val KEY_BLOCK_ENABLED = "block_unknown"
    private const val KEY_KNOWN_MACS = "known_macs"
    private const val KEY_AUTO_BLOCKED = "auto_blocked_macs"
    private const val KEY_LAST_DAEMON_NOTIF_MS = "last_daemon_notif_ms"
    private const val CHANNEL_ID = "pocket_router_unknown_clients"
    private const val NOTIFICATION_ID_BASE = 4200

    data class DaemonUnknownEvent(
        val mac: String,
        val ip: String,
        val blocked: Boolean,
        val seenAtMillis: Long,
    )

    data class DaemonUnknownEvents(
        val autoBlocked: Set<String> = emptySet(),
        val recent: List<DaemonUnknownEvent> = emptyList(),
    )

    /**
     * Returns newly observed online devices and updates the known list.
     * The first scan seeds all historical devices (`knownBaseline`) without
     * emitting a notification; subsequent scans notify on every new MAC.
     */
    fun trackNewClients(
        context: Context,
        onlineMacs: Collection<String>,
        knownBaseline: Collection<String> = emptyList(),
    ): List<String> {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val normalizedOnline = onlineMacs.map(String::lowercase).filter { MAC.matches(it) }.toSet()
        val normalizedBaseline = knownBaseline.map(String::lowercase).filter { MAC.matches(it) }.toSet()
        val seeded = preferences.getBoolean("seeded", false)
        val previouslyKnown = preferences.getStringSet(KEY_KNOWN_MACS, emptySet()).orEmpty()
        if (!seeded) {
            preferences.edit()
                .putStringSet(KEY_KNOWN_MACS, previouslyKnown + normalizedBaseline + normalizedOnline)
                .putBoolean("seeded", true)
                .apply()
            return emptyList()
        }
        if (normalizedOnline.isEmpty()) return emptyList()
        val newMacs = normalizedOnline.filter { it !in previouslyKnown }.sorted()
        if (newMacs.isNotEmpty()) {
            preferences.edit()
                .putStringSet(KEY_KNOWN_MACS, previouslyKnown + normalizedOnline)
                .apply()
        }
        return newMacs
    }

    /** Adds devices restored from a backup to the known list. */
    fun markKnown(context: Context, macs: Collection<String>) {
        val normalized = macs.map(String::lowercase).filter { MAC.matches(it) }.toSet()
        if (normalized.isEmpty()) return
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val current = preferences.getStringSet(KEY_KNOWN_MACS, emptySet()).orEmpty()
        preferences.edit()
            .putStringSet(KEY_KNOWN_MACS, current + normalized)
            .putBoolean("seeded", true)
            .apply()
    }

    fun isBlockEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getBoolean(KEY_BLOCK_ENABLED, false)

    fun setBlockEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_BLOCK_ENABLED, enabled)
            .apply()
    }

    /** Records devices automatically blocked by policy. */
    fun recordAutoBlocked(context: Context, macs: Collection<String>) {
        if (macs.isEmpty()) return
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val current = preferences.getStringSet(KEY_AUTO_BLOCKED, emptySet()).orEmpty()
        preferences.edit().putStringSet(KEY_AUTO_BLOCKED, current + macs.map(String::lowercase)).apply()
    }

    /** Returns devices recorded as automatically blocked without clearing the set. */
    fun peekAutoBlocked(context: Context): Set<String> =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getStringSet(KEY_AUTO_BLOCKED, emptySet())
            .orEmpty()
            .map(String::lowercase)
            .toSet()

    /** Removes a single MAC from the auto-blocked marker set once manually unblocked. */
    fun clearAutoBlocked(context: Context, mac: String) {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val current = preferences.getStringSet(KEY_AUTO_BLOCKED, emptySet()).orEmpty()
        val norm = mac.lowercase()
        if (norm in current) {
            preferences.edit().putStringSet(KEY_AUTO_BLOCKED, current - norm).apply()
        }
    }

    /**
     * Returns devices automatically blocked by policy and clears the list.
     * Devices manually blocked by the user are not included here.
     */
    fun takeAutoBlocked(context: Context): Set<String> {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val current = preferences.getStringSet(KEY_AUTO_BLOCKED, emptySet()).orEmpty().toSet()
        preferences.edit().remove(KEY_AUTO_BLOCKED).apply()
        return current
    }

    /** Clears the known device list so the next scan re-discovers devices. */
    fun resetKnown(context: Context) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .remove(KEY_KNOWN_MACS)
            .putBoolean("seeded", false)
            .apply()
    }

    /** Shows a single notification listing newly connected devices with their names. */
    fun notifyNewClients(context: Context, clients: List<HotspotClient>) {
        if (clients.isEmpty()) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(context, manager)
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val blockPolicy = isBlockEnabled(context)
        val title = if (clients.size == 1) loc("New device connected", "Yeni cihaz bağlandı", "新设备已连接") else loc("${clients.size} new devices connected", "${clients.size} yeni cihaz bağlandı", "${clients.size} 台新设备已连接")
        val description = clients.joinToString(", ") { client ->
            client.displayName?.takeIf(String::isNotBlank) ?: client.address
        }
        val text = if (blockPolicy) {
            loc(
                "$description · Access blocked by unknown device policy.",
                "$description · Bilinmeyen cihaz politikası gereği erişim engellendi.",
                "$description · 已被未知设备策略阻止访问。",
            )
        } else {
            loc(
                "$description · Review or block it from the Devices tab.",
                "$description · Cihazlar sekmesinden inceleyip engelleyebilirsin.",
                "$description · 请在设备标签页中查看或阻止。",
            )
        }
        if (!manager.areNotificationsEnabled()) return
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_router_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
        runCatching {
            manager.notify(NOTIFICATION_ID_BASE + (clients.first().mac.hashCode() and 0xFF), notification)
        }
    }

    private fun ensureChannel(context: Context, manager: NotificationManager) {
        // Re-create the channel on every notification so a language change also
        // updates its localized name and description.
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                loc("Unknown devices", "Bilinmeyen cihazlar", "未知设备"),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = loc("Notifies when a new device connects to the hotspot network.", "Hotspot ağına yeni bir cihaz bağlandığında bildirir.", "有新设备连接热点网络时通知。")
            },
        )
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private fun runRootOutput(script: String): String? = try {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        if (!process.waitFor(8, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            null
        } else {
            val text = process.inputStream.bufferedReader().use { it.readText() }
            if (process.exitValue() == 0) text else null
        }
    } catch (_: Exception) {
        null
    }

    /**
     * Atomically syncs the unknown device policy and known MAC list to
     * `unknown_policy.json`, which is read by the daemon.
     */
    suspend fun syncDaemonPolicy(
        context: Context,
        extraKnownMacs: Collection<String> = emptyList(),
    ): Boolean = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val localKnown = prefs.getStringSet(KEY_KNOWN_MACS, emptySet()).orEmpty()
        val existingRaw = runRootOutput("[ -r '$POLICY_PATH' ] && tr -d '\\n' < '$POLICY_PATH' || true").orEmpty().trim()
        val daemonKnown = mutableSetOf<String>()
        if (existingRaw.isNotEmpty()) {
            runCatching { JSONObject(existingRaw).optJSONArray("knownMacs") }.getOrNull()?.let { arr ->
                for (i in 0 until arr.length()) {
                    val m = arr.optString(i).lowercase()
                    if (MAC.matches(m)) daemonKnown += m
                }
            }
        }
        val merged = (localKnown + extraKnownMacs + daemonKnown)
            .map(String::lowercase)
            .filter { MAC.matches(it) }
            .toSortedSet()
        if (merged.isNotEmpty()) {
            prefs.edit().putStringSet(KEY_KNOWN_MACS, merged).putBoolean("seeded", true).apply()
        }
        val payload = JSONObject()
            .put("blockUnknown", isBlockEnabled(context))
            .put("knownMacs", JSONArray().apply { merged.forEach { put(it) } })
            .toString()
        val out = runRootOutput(
            """
            set -eu
            mkdir -p '$BASE'
            printf '%s\n' ${shellQuote(payload)} > '$POLICY_PATH.tmp'
            chmod 600 '$POLICY_PATH.tmp'
            mv '$POLICY_PATH.tmp' '$POLICY_PATH'
            echo __UNK_SYNCED__
            """.trimIndent(),
        )
        out?.contains("__UNK_SYNCED__") == true
    }

    suspend fun readDaemonEvents(): DaemonUnknownEvents = withContext(Dispatchers.IO) {
        val raw = runRootOutput("[ -r '$EVENTS_PATH' ] && tr -d '\\n' < '$EVENTS_PATH' || true").orEmpty().trim()
        if (raw.isEmpty()) return@withContext DaemonUnknownEvents()
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return@withContext DaemonUnknownEvents()
        val autoBlocked = mutableSetOf<String>()
        json.optJSONArray("autoBlocked")?.let { arr ->
            for (i in 0 until arr.length()) {
                val m = arr.optString(i).lowercase()
                if (MAC.matches(m)) autoBlocked += m
            }
        }
        val recent = mutableListOf<DaemonUnknownEvent>()
        json.optJSONArray("recent")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val mac = item.optString("mac").lowercase()
                if (!MAC.matches(mac)) continue
                recent += DaemonUnknownEvent(
                    mac = mac,
                    ip = item.optString("ip"),
                    blocked = item.optBoolean("blocked", false),
                    seenAtMillis = item.optLong("seenAtMillis", 0L),
                )
            }
        }
        DaemonUnknownEvents(autoBlocked = autoBlocked, recent = recent)
    }

    suspend fun takeDaemonAutoBlocked(): Set<String> = withContext(Dispatchers.IO) {
        val current = readDaemonEvents()
        if (current.autoBlocked.isEmpty()) return@withContext emptySet()
        val updatedJson = JSONObject()
            .put("autoBlocked", JSONArray())
            .put("recent", JSONArray().apply {
                current.recent.forEach { ev ->
                    put(
                        JSONObject()
                            .put("mac", ev.mac)
                            .put("ip", ev.ip)
                            .put("blocked", ev.blocked)
                            .put("seenAtMillis", ev.seenAtMillis),
                    )
                }
            })
            .toString()
        runRootOutput(
            """
            set -eu
            printf '%s\n' ${shellQuote(updatedJson)} > '$EVENTS_PATH.tmp'
            chmod 600 '$EVENTS_PATH.tmp'
            mv '$EVENTS_PATH.tmp' '$EVENTS_PATH'
            """.trimIndent(),
        )
        current.autoBlocked
    }

    /** Notifies once about new device events detected by the daemon in the background. */
    fun notifyDaemonEvents(
        context: Context,
        events: List<DaemonUnknownEvent>,
        deviceNames: Map<String, String>,
    ) {
        if (events.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val lastMs = prefs.getLong(KEY_LAST_DAEMON_NOTIF_MS, 0L)
        val unseen = events.filter { it.seenAtMillis > lastMs }
        if (unseen.isEmpty()) return
        val maxMs = unseen.maxOf { it.seenAtMillis }
        prefs.edit().putLong(KEY_LAST_DAEMON_NOTIF_MS, maxMs).apply()
        val clients = unseen.map { ev ->
            HotspotClient(
                address = ev.ip.ifBlank { ev.mac },
                mac = ev.mac,
                customName = deviceNames[ev.mac.lowercase()],
            )
        }
        notifyNewClients(context, clients)
    }

    private val MAC = Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")
}
