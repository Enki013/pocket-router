package dev.pocketrouter

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.app.Notification

/**
 * Bilinmeyen istemci politikası: yeni bir MAC ilk kez görüldüğünde bildirim
 * gönderir ve kullanıcı isterse cihazı otomatik olarak engeller.
 */
object UnknownClientManager {
    private const val PREFERENCES = "pocket_router_unknown_clients"
    private const val KEY_BLOCK_ENABLED = "block_unknown"
    private const val KEY_KNOWN_MACS = "known_macs"
    private const val KEY_AUTO_BLOCKED = "auto_blocked_macs"
    private const val CHANNEL_ID = "pocket_router_unknown_clients"
    private const val NOTIFICATION_ID_BASE = 4200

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

    private val MAC = Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")
}
