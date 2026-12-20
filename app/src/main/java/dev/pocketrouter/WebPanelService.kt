package dev.pocketrouter

import androidx.compose.runtime.Immutable
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class WebPanelStatus(
    val running: Boolean = false,
    val url: String? = null,
    val interfaceName: String? = null,
    val ipAddress: String? = null,
    val port: Int = WebPanelAuth.DEFAULT_PORT,
    val tlsEnabled: Boolean = false,
    val certFingerprint: String? = null,
    val error: String? = null,
)

class WebPanelService : Service() {
    private var server: WebPanelServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServer()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_INVALIDATE_SESSIONS -> {
                server?.invalidateAllSessions()
                return START_STICKY
            }
            ACTION_RESTART -> {
                val requestedIface = intent?.getStringExtra(EXTRA_HOTSPOT_IFACE)
                startServer(requestedIface, forceRestart = true)
                return START_STICKY
            }
            else -> {
                val requestedIface = intent?.getStringExtra(EXTRA_HOTSPOT_IFACE)
                startServer(requestedIface, forceRestart = false)
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        stopServer()
        super.onDestroy()
    }

    private fun startServer(requestedIface: String?, forceRestart: Boolean = false) {
        val tlsEnabled = WebPanelAuth.isTlsEnabled(this)
        if (!WebPanelAuth.hasPassword(this)) {
            _status.value = WebPanelStatus(
                running = false,
                port = WebPanelAuth.getPort(this),
                tlsEnabled = tlsEnabled,
                error = "Önce yönetici parolası belirle.",
            )
            stopSelf()
            return
        }
        val endpoint = WebPanelServer.findHotspotEndpoint(requestedIface)
        if (endpoint == null) {
            _status.value = WebPanelStatus(
                running = false,
                port = WebPanelAuth.getPort(this),
                tlsEnabled = tlsEnabled,
                error = "Etkin hotspot LAN IPv4 adresi bulunamadı. Önce hotspot'u aç.",
            )
            stopSelf()
            return
        }
        val port = WebPanelAuth.getPort(this)
        val current = _status.value
        if (!forceRestart && current.running && current.ipAddress == endpoint.ipAddress &&
            current.port == port && current.tlsEnabled == tlsEnabled && server != null
        ) {
            return
        }

        stopServer()
        val scheme = if (tlsEnabled) "https" else "http"
        val url = "$scheme://${endpoint.ipAddress}:$port"
        ensureNotificationChannel()
        val notification = buildNotification(url)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        try {
            val tlsBundle = if (tlsEnabled) {
                WebPanelTls.loadOrCreate(applicationContext, endpoint.ipAddress)
            } else {
                null
            }
            val webServer = WebPanelServer(
                context = applicationContext,
                endpoint = endpoint,
                port = port,
                onStateMutated = { _mutationRevision.value = _mutationRevision.value + 1L },
                tlsBundle = tlsBundle,
            )
            webServer.start()
            server = webServer
            _status.value = WebPanelStatus(
                running = true,
                url = url,
                interfaceName = endpoint.interfaceName,
                ipAddress = endpoint.ipAddress,
                port = port,
                tlsEnabled = tlsEnabled,
                certFingerprint = tlsBundle?.fingerprintSha256,
                error = null,
            )
        } catch (error: Exception) {
            server = null
            _status.value = WebPanelStatus(
                running = false,
                port = port,
                tlsEnabled = tlsEnabled,
                error = error.localizedMessage ?: "Web paneli başlatılamadı.",
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopServer() {
        server?.stop()
        server = null
        _status.value = WebPanelStatus(
            running = false,
            port = WebPanelAuth.getPort(this),
            tlsEnabled = WebPanelAuth.isTlsEnabled(this),
        )
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Yerel Web Yönetim Paneli",
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    private fun buildNotification(url: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WebPanelService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_router_notif)
            .setContentTitle("Yerel Web Paneli etkin")
            .setContentText("Yalnızca hotspot LAN: $url")
            .setContentIntent(openIntent)
            .addAction(Notification.Action.Builder(null, "Durdur", stopIntent).build())
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "pocket_router_web_panel"
        private const val NOTIFICATION_ID = 4041
        private const val ACTION_START = "dev.pocketrouter.action.START_WEB_PANEL"
        private const val ACTION_STOP = "dev.pocketrouter.action.STOP_WEB_PANEL"
        private const val ACTION_INVALIDATE_SESSIONS = "dev.pocketrouter.action.INVALIDATE_SESSIONS"
        private const val ACTION_RESTART = "dev.pocketrouter.action.RESTART_WEB_PANEL"
        private const val EXTRA_HOTSPOT_IFACE = "hotspot_iface"

        private val _status = MutableStateFlow(WebPanelStatus())
        val status: StateFlow<WebPanelStatus> = _status.asStateFlow()

        private val _mutationRevision = MutableStateFlow(0L)
        val mutationRevision: StateFlow<Long> = _mutationRevision.asStateFlow()

        fun start(context: Context, hotspotInterfaceName: String?): Boolean {
            val intent = Intent(context, WebPanelService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_HOTSPOT_IFACE, hotspotInterfaceName)
            return runCatching { context.startForegroundService(intent) }.isSuccess
        }

        fun stop(context: Context) {
            context.startService(Intent(context, WebPanelService::class.java).setAction(ACTION_STOP))
        }

        fun invalidateSessions(context: Context) {
            if (_status.value.running) {
                context.startService(Intent(context, WebPanelService::class.java).setAction(ACTION_INVALIDATE_SESSIONS))
            }
        }

        fun restartIfRunning(context: Context, hotspotInterfaceName: String?): Boolean {
            if (!_status.value.running) return false
            val intent = Intent(context, WebPanelService::class.java)
                .setAction(ACTION_RESTART)
                .putExtra(EXTRA_HOTSPOT_IFACE, hotspotInterfaceName)
            return runCatching { context.startForegroundService(intent) }.isSuccess
        }
    }
}
