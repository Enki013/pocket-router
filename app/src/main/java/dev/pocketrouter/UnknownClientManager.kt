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
 * Bilinmeyen istemci politikası: yeni bir MAC ilk kez görüldüğünde bildirim
 * gönderir ve kullanıcı isterse cihazı otomatik olarak engeller. Politika
 * ayrıca Go daemon'ına (`unknown_policy.json`) eşitlenir; böylece uygulama
 * kapalıyken bile yeni cihazlar algılanıp engellenebilir.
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
     * Yeni görülen çevrimiçi cihazları döndürür ve bilinen listeyi günceller.
     * İlk tarama mevcut tüm geçmiş cihazları (`knownBaseline`) tohumlar ve
     * bildirim üretmez; sonrasında ilk kez bağlanan her MAC bildirilir.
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

    /** Yedekten geri yüklenen cihazları bilinen listeye ekler. */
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

    /** Politikanın otomatik engellediği cihazları kaydeder. */
    fun recordAutoBlocked(context: Context, macs: Collection<String>) {
        if (macs.isEmpty()) return
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val current = preferences.getStringSet(KEY_AUTO_BLOCKED, emptySet()).orEmpty()
        preferences.edit().putStringSet(KEY_AUTO_BLOCKED, current + macs.map(String::lowercase)).apply()
    }

    /**
     * Politika tarafından engellenmiş cihazları döndürür ve listeyi temizler.
     * Kullanıcının elle engellediği cihazlar bu listede yoktur.
     */
    fun takeAutoBlocked(context: Context): Set<String> {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val current = preferences.getStringSet(KEY_AUTO_BLOCKED, emptySet()).orEmpty().toSet()
        preferences.edit().remove(KEY_AUTO_BLOCKED).apply()
        return current
    }

    /** Bilinen cihaz listesini unutur; sonraki tarama yeni cihazları yeniden keşfeder. */
    fun resetKnown(context: Context) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .remove(KEY_KNOWN_MACS)
            .putBoolean("seeded", false)
            .apply()
    }

    /** Yeni cihazları cihaz adlarıyla birlikte tek bir bildirimde gösterir. */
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
        val title = if (clients.size == 1) "Yeni cihaz bağlandı" else "${clients.size} yeni cihaz bağlandı"
        val description = clients.joinToString(", ") { client ->
            client.displayName?.takeIf(String::isNotBlank) ?: client.address
        }
        val text = if (blockPolicy) {
            "$description · Bilinmeyen cihaz politikası gereği erişim engellendi."
        } else {
            "$description · Cihazlar sekmesinden inceleyip engelleyebilirsin."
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
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Bilinmeyen cihazlar",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Hotspot ağına yeni bir cihaz bağlandığında bildirir."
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
     * Uygulamadaki bilinmeyen cihaz politikasını ve bilinen MAC listesini
     * daemon'ın okuduğu `unknown_policy.json` dosyasına atomik olarak eşitler.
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

    /** Daemon'ın arka planda yakaladığı yeni cihaz olaylarını bir kez bildirir. */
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
