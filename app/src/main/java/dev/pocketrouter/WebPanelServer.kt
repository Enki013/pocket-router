package dev.pocketrouter

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLServerSocket

data class HotspotLanEndpoint(
    val interfaceName: String,
    val ipAddress: String,
    val prefixLength: Int,
)

private data class WebSession(
    val id: String,
    val csrfToken: String,
    var lastAccessMs: Long,
)

private data class LoginAttemptState(
    var failures: Int = 0,
    var lockedUntilMs: Long = 0L,
)

class WebPanelServer(
    private val context: Context,
    private val endpoint: HotspotLanEndpoint,
    private val port: Int,
    private val onStateMutated: () -> Unit,
    private val tlsBundle: WebPanelTls.TlsBundle? = null,
) {
    private val tlsEnabled: Boolean get() = tlsBundle != null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessions = ConcurrentHashMap<String, WebSession>()
    private val loginAttempts = ConcurrentHashMap<String, LoginAttemptState>()
    private val assetCache = ConcurrentHashMap<String, ByteArray>()
    private val scanMutex = Mutex()
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    @Volatile
    private var lastScanResult: RootScanResult? = null
    @Volatile
    private var lastScanAtMs = 0L
    @Volatile
    private var cachedTtlState: TtlState? = null
    @Volatile
    private var ttlStateFetchedAtMs = 0L
    @Volatile
    private var cachedHotspotInfo: HotspotConfigManager.HotspotInfo? = null
    @Volatile
    private var hotspotInfoFetchedAtMs = 0L
    @Volatile
    private var previousSnapshot: LiveTrafficSnapshot? = null
    @Volatile
    private var cachedHotspotRate: LiveTrafficRate? = null
    @Volatile
    private var cachedWanRate: LiveTrafficRate? = null
    @Volatile
    private var cachedClientRates: Map<String, LiveTrafficRate> = emptyMap()

    fun start() {
        val bindAddress = InetAddress.getByName(endpoint.ipAddress)
        val socket = if (tlsBundle != null) {
            val sslSocket = tlsBundle.sslContext.serverSocketFactory
                .createServerSocket(port, 50, bindAddress) as SSLServerSocket
            val supported = sslSocket.supportedProtocols.toSet()
            val preferred = listOf("TLSv1.3", "TLSv1.2").filter { it in supported }
            if (preferred.isNotEmpty()) {
                sslSocket.enabledProtocols = preferred.toTypedArray()
            }
            sslSocket
        } else {
            ServerSocket(port, 50, bindAddress)
        }
        serverSocket = socket
        acceptJob = scope.launch {
            try {
                refreshScan(force = true)
            } catch (_: Exception) {
            }
            while (isActive && !socket.isClosed) {
                try {
                    val client = socket.accept()
                    launch { handleClient(client) }
                } catch (_: SocketException) {
                    break
                } catch (_: Exception) {
                }
            }
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        acceptJob?.cancel()
        sessions.clear()
        scope.cancel()
    }

    fun invalidateAllSessions() {
        sessions.clear()
    }

    private suspend fun handleClient(socket: Socket) {
        try {
        socket.use { sock ->
            sock.soTimeout = 10_000
            val remoteIp = (sock.inetAddress as? Inet4Address)?.hostAddress
            if (remoteIp == null || !isAllowedLanPeer(sock.inetAddress, endpoint.ipAddress, endpoint.prefixLength)) {
                writeResponse(
                    sock.getOutputStream(),
                    403,
                    "Forbidden",
                    "text/plain; charset=utf-8",
                    "Yalnızca hotspot yerel ağından erişilebilir.".toByteArray(StandardCharsets.UTF_8),
                )
                return
            }

            val request = readHttpRequest(BufferedInputStream(sock.getInputStream())) ?: return
            val out = sock.getOutputStream()

            if (request.method == "GET") {
                val staticAsset = when (request.path) {
                    "/", "/index.html" -> "webpanel/index.html" to "text/html; charset=utf-8"
                    "/app.css" -> "webpanel/app.css" to "text/css; charset=utf-8"
                    "/app.js" -> "webpanel/app.js" to "application/javascript; charset=utf-8"
                    else -> null
                }
                if (staticAsset != null) {
                    val bytes = loadAsset(staticAsset.first)
                    if (bytes != null) {
                        writeResponse(out, 200, "OK", staticAsset.second, bytes)
                    } else {
                        writeResponse(
                            out,
                            404,
                            "Not Found",
                            "text/plain; charset=utf-8",
                            "Web panel kaynağı bulunamadı.".toByteArray(StandardCharsets.UTF_8),
                        )
                    }
                    return
                }
            }

            if (request.method == "GET" && request.path == "/cert.pem" && tlsBundle != null) {
                writeResponse(
                    out,
                    200,
                    "OK",
                    "application/x-pem-file",
                    tlsBundle.pemCertificate.toByteArray(StandardCharsets.UTF_8),
                    extraHeaders = listOf("Content-Disposition: attachment; filename=\"pocket-router.crt\""),
                )
                return
            }

            pruneExpiredSessions()
            val session = resolveSession(request.cookies["pr_session"])

            when {
                request.method == "GET" && request.path == "/api/auth" -> {
                    val json = JSONObject()
                        .put("authenticated", session != null)
                        .put("passwordConfigured", WebPanelAuth.hasPassword(context))
                        .put("csrfToken", session?.csrfToken ?: JSONObject.NULL)
                        .put("hotspotInterface", endpoint.interfaceName)
                        .put("hotspotIp", endpoint.ipAddress)
                        .put("tlsEnabled", tlsEnabled)
                        .put("certFingerprint", tlsBundle?.fingerprintSha256 ?: JSONObject.NULL)
                    writeJson(out, 200, json)
                }

                request.method == "POST" && request.path == "/api/login" -> {
                    handleLogin(out, remoteIp, request.body)
                }

                session == null -> {
                    writeJson(out, 401, JSONObject().put("ok", false).put("error", "Oturum gerekli."))
                }

                request.method == "POST" && !isValidCsrf(session, request.headers["x-csrf-token"]) -> {
                    writeJson(out, 403, JSONObject().put("ok", false).put("error", "CSRF doğrulaması başarısız."))
                }

                request.method == "POST" && request.path == "/api/logout" -> {
                    sessions.remove(session.id)
                    val secFlag = if (tlsEnabled) "; Secure" else ""
                    writeJson(
                        out,
                        200,
                        JSONObject().put("ok", true),
                        extraHeaders = listOf("Set-Cookie: pr_session=; HttpOnly; SameSite=Strict; Path=/; Max-Age=0$secFlag"),
                    )
                }

                request.method == "GET" && request.path == "/api/state" -> {
                    writeJson(out, 200, buildStateJson(forceScan = false))
                }

                request.method == "GET" && request.path == "/api/conntrack" -> {
                    handleConntrackList(out, request.query)
                }

                request.method == "POST" && request.path == "/api/conntrack/kill" -> {
                    handleConntrackKill(out, request.body)
                }

                request.method == "GET" && request.path == "/api/usage.csv" -> {
                    handleUsageCsv(out)
                }

                request.method == "GET" && request.path == "/api/backup" -> {
                    handleExportBackup(out, request.query)
                }

                request.method == "POST" && request.path == "/api/scan" -> {
                    writeJson(out, 200, buildStateJson(forceScan = true))
                }

                request.method == "POST" && request.path == "/api/backup/restore" -> {
                    handleRestoreBackup(out, request.body)
                }

                request.method == "POST" && request.path == "/api/global" -> {
                    handleGlobalPolicy(out, request.body)
                }

                request.method == "POST" && request.path == "/api/network" -> {
                    handleNetworkPolicy(out, request.body)
                }

                request.method == "POST" && request.path == "/api/network/port-forwards" -> {
                    handlePortForwards(out, request.body)
                }

                request.method == "POST" && request.path == "/api/network/static-routes" -> {
                    handleStaticRoutes(out, request.body)
                }

                request.method == "POST" && request.path == "/api/network/groups" -> {
                    handleGroups(out, request.body)
                }

                request.method == "POST" && request.path == "/api/network/dhcp" -> {
                    handleDhcp(out, request.body)
                }

                request.method == "POST" && request.path == "/api/vpn/wg/keygen" -> {
                    handleWgKeygen(out)
                }

                request.method == "POST" && request.path == "/api/network/wireguard" -> {
                    handleWireGuard(out, request.body)
                }

                request.method == "POST" && request.path == "/api/network/openvpn" -> {
                    handleOpenVpn(out, request.body)
                }

                request.method == "POST" && request.path == "/api/network/portal" -> {
                    handlePortal(out, request.body)
                }

                request.method == "POST" && request.path == "/api/portal/session/grant" -> {
                    handlePortalSessionGrant(out, request.body)
                }

                request.method == "POST" && request.path == "/api/portal/session/revoke" -> {
                    handlePortalSessionRevoke(out, request.body)
                }

                request.method == "POST" && request.path == "/api/dns/test" -> {
                    handleDnsTest(out, request.body)
                }

                request.method == "GET" && request.path == "/api/dns/queries" -> {
                    handleDnsQueriesList(out)
                }

                request.method == "POST" && request.path == "/api/dns/queries/clear" -> {
                    handleDnsQueriesClear(out)
                }

                request.method == "GET" && request.path == "/api/alerts" -> {
                    handleAlertsList(out)
                }

                request.method == "POST" && request.path == "/api/alerts/clear" -> {
                    handleAlertsClear(out)
                }

                request.method == "POST" && request.path == "/api/alerts/test" -> {
                    handleAlertsTest(out, request.body)
                }

                request.method == "POST" && request.path == "/api/tools/ping" -> {
                    handleToolPing(out, request.body)
                }

                request.method == "POST" && request.path == "/api/tools/traceroute" -> {
                    handleToolTraceroute(out, request.body)
                }

                request.method == "POST" && request.path == "/api/tools/dns" -> {
                    handleToolDns(out, request.body)
                }

                request.method == "POST" && request.path == "/api/tools/wol" -> {
                    handleToolWol(out, request.body)
                }

                request.method == "POST" && request.path == "/api/unknown-block" -> {
                    handleUnknownBlock(out, request.body)
                }

                request.method == "POST" && request.path == "/api/core/restart" -> {
                    handleCoreRestart(out)
                }

                request.method == "POST" && request.path == "/api/policies/clear-all" -> {
                    handleClearAllPolicies(out)
                }

                request.method == "POST" && request.path == "/api/audit/clear" -> {
                    handleClearAuditLog(out)
                }

                request.method == "POST" && request.path == "/api/client/name" -> {
                    handleSetClientName(out, request.body)
                }

                request.method == "POST" && request.path == "/api/client/block" -> {
                    handleBlockClient(out, request.body)
                }

                request.method == "POST" && request.path == "/api/clients/kick" -> {
                    handleKickClient(out, request.body)
                }

                request.method == "GET" && request.path == "/api/clients/kicks" -> {
                    val kicks = HotspotConfigManager.listActiveL2Kicks()
                    val obj = JSONObject()
                    kicks.forEach { (k, v) -> obj.put(k, v) }
                    writeJson(out, 200, JSONObject().put("ok", true).put("kicks", obj))
                }

                request.method == "POST" && request.path == "/api/hotspot/scan" -> {
                    handleHotspotScan(out)
                }

                request.method == "POST" && request.path == "/api/hotspot/radio" -> {
                    handleHotspotRadio(out, request.body)
                }

                request.method == "POST" && request.path == "/api/client/timed-block" -> {
                    handleTimedBlockClient(out, request.body)
                }

                request.method == "POST" && request.path == "/api/client/schedule" -> {
                    handleClientSchedule(out, request.body)
                }

                request.method == "POST" && request.path == "/api/client/dns" -> {
                    handleClientDns(out, request.body)
                }

                request.method == "POST" && request.path == "/api/client/qos" -> {
                    handleClientQos(out, request.body)
                }

                request.method == "POST" && request.path == "/api/client/vpn" -> {
                    handleClientVpn(out, request.body)
                }

                request.method == "POST" && request.path == "/api/client/group" -> {
                    handleClientGroup(out, request.body)
                }

                request.method == "POST" && request.path == "/api/client/firewall" -> {
                    handleClientFirewall(out, request.body)
                }

                request.method == "POST" && request.path == "/api/client/speed" -> {
                    handleSpeedClient(out, request.body)
                }

                request.method == "POST" && request.path == "/api/client/quota" -> {
                    handleQuotaClient(out, request.body)
                }

                request.method == "POST" && request.path == "/api/client/ttl" -> {
                    handleClientTtl(out, request.body)
                }

                request.method == "POST" && request.path == "/api/ttl/global" -> {
                    handleGlobalTtl(out, request.body)
                }

                else -> {
                    writeJson(out, 404, JSONObject().put("ok", false).put("error", "Bulunamadı."))
                }
            }
        }
        } catch (_: Exception) {
        }
    }

    private fun handleLogin(out: OutputStream, remoteIp: String, body: String) {
        val now = SystemClock.elapsedRealtime()
        val attempt = loginAttempts.computeIfAbsent(remoteIp) { LoginAttemptState() }
        if (attempt.lockedUntilMs > now) {
            val waitSec = ((attempt.lockedUntilMs - now) / 1000L).coerceAtLeast(1L)
            writeJson(
                out,
                429,
                JSONObject().put("ok", false).put("error", "Çok fazla hatalı deneme. $waitSec sn bekle."),
            )
            return
        }
        val json = runCatching { JSONObject(body) }.getOrNull()
        val password = json?.optString("password", "").orEmpty()
        if (!WebPanelAuth.hasPassword(context)) {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Önce telefon uygulamasından yönetici parolası oluştur."))
            return
        }
        if (!WebPanelAuth.verifyPassword(context, password)) {
            attempt.failures += 1
            if (attempt.failures >= 5) {
                attempt.lockedUntilMs = now + 30_000L
                attempt.failures = 0
            }
            writeJson(out, 401, JSONObject().put("ok", false).put("error", "Parola hatalı."))
            return
        }
        loginAttempts.remove(remoteIp)
        val sid = WebPanelAuth.generateToken()
        val csrf = WebPanelAuth.generateToken()
        sessions[sid] = WebSession(sid, csrf, now)
        val secFlag = if (tlsEnabled) "; Secure" else ""
        writeJson(
            out,
            200,
            JSONObject().put("ok", true).put("csrfToken", csrf),
            extraHeaders = listOf("Set-Cookie: pr_session=$sid; HttpOnly; SameSite=Strict; Path=/$secFlag"),
        )
    }

    private suspend fun refreshScan(force: Boolean): RootScanResult = scanMutex.withLock {
        val now = SystemClock.elapsedRealtime()
        val cached = lastScanResult
        if (!force && cached != null && now - lastScanAtMs < CLIENT_SCAN_INTERVAL_MS) {
            return@withLock cached
        }
        val rawScan = RootDiagnostics.scan()
        val scanned = rawScan.copy(
            hotspotClients = mergeKnownDevices(
                context,
                rawScan.hotspotClients,
                discoverySucceeded = rawScan.rootGranted,
            ),
        )
        lastScanResult = scanned
        lastScanAtMs = SystemClock.elapsedRealtime()
        scanned.hotspotInterfaceName?.let { iface ->
            val states = QuotaManager.readAll()
            val savedLimits = loadSavedRateLimits(context)
            val usedPrefs = (savedLimits.values.mapNotNull { it.tcPreference } + states.values.map { it.tcPreference }).toSet()
            QuotaManager.ensureClientProfiles(iface, scanned.hotspotClients.filter { it.isOnline }, usedPrefs)
        }
        scanned
    }

    private suspend fun readCachedTtlState(scan: RootScanResult): TtlState? {
        if (!scan.rootGranted) return null
        val now = SystemClock.elapsedRealtime()
        if (ttlStateFetchedAtMs > 0L && now - ttlStateFetchedAtMs < TTL_STATUS_CACHE_MS) {
            return cachedTtlState
        }
        val refreshed = TtlManager.probeAndReadStatus(
            scan.hotspotInterfaceName ?: endpoint.interfaceName,
            context.applicationInfo.nativeLibraryDir,
        )
        cachedTtlState = refreshed
        ttlStateFetchedAtMs = SystemClock.elapsedRealtime()
        return refreshed
    }

    private suspend fun readCachedHotspotInfo(scan: RootScanResult): HotspotConfigManager.HotspotInfo? {
        if (!scan.rootGranted) return null
        val now = SystemClock.elapsedRealtime()
        if (hotspotInfoFetchedAtMs > 0L && now - hotspotInfoFetchedAtMs < HOTSPOT_INFO_CACHE_MS) {
            return cachedHotspotInfo
        }
        val refreshed = HotspotConfigManager.read(scan.hotspotInterfaceName ?: endpoint.interfaceName)
        cachedHotspotInfo = refreshed
        hotspotInfoFetchedAtMs = SystemClock.elapsedRealtime()
        return refreshed
    }

    private suspend fun buildStateJson(forceScan: Boolean): JSONObject {
        val currentScan = refreshScan(forceScan)

        val live = QuotaManager.readLiveSnapshot(
            currentScan.hotspotInterfaceName ?: endpoint.interfaceName,
            currentScan.upstreamInterfaceName,
        )
        if (live != null) {
            updateRates(live)
        }
        val states = live?.states ?: QuotaManager.readAll()
        val savedLimits = loadSavedRateLimits(context)
        val deviceNames = loadSavedDeviceNames(context)
        val ttlState = readCachedTtlState(currentScan)
        val globalPolicy = if (currentScan.rootGranted) GlobalPolicyManager.read() else null
        val usageHistory = if (currentScan.rootGranted) UsageHistory.read() else null
        val networkState = if (currentScan.rootGranted) NetworkPolicyManager.read() else null
        val hotspotInfo = readCachedHotspotInfo(currentScan)
        val unknownClientBlock = UnknownClientManager.isBlockEnabled(context)
        val activeL2Kicks = if (currentScan.rootGranted) HotspotConfigManager.listActiveL2Kicks() else emptyMap()
        val serverTimeEpoch = System.currentTimeMillis() / 1000L

        val clientsArray = JSONArray()
        currentScan.hotspotClients.forEach { client ->
            val mac = client.mac.lowercase()
            val policy = states[mac]
            val rateLimit = savedLimits[mac] ?: policy?.rateLimit
            val rate = cachedClientRates[mac]
            val traffic = live?.clientTraffic?.get(mac)
            val ttlOverride = ttlState?.clientOverrides?.get(mac) ?: ClientTtlOverride(mac)
            val rules = policy?.rules ?: ClientRules()
            val dnsOverride = networkState?.dns?.clientOverride(mac) ?: NetworkPolicyManager.DnsClientOverride(mac)
            val customName = deviceNames[mac]
            val displayName = customName?.takeIf(String::isNotBlank) ?: client.name?.takeIf(String::isNotBlank)

            clientsArray.put(
                JSONObject()
                    .put("address", client.address)
                    .put("mac", mac)
                    .put("name", client.name ?: JSONObject.NULL)
                    .put("customName", customName ?: JSONObject.NULL)
                    .put("displayName", displayName ?: client.address)
                    .put("isOnline", client.isOnline)
                    .put("presenceKnown", client.isPresenceKnown)
                    .put("firstSeenAtMillis", client.firstSeenAtMillis ?: JSONObject.NULL)
                    .put("lastSeenAtMillis", client.lastSeenAtMillis ?: JSONObject.NULL)
                    .put("tcPreference", rateLimit?.tcPreference ?: policy?.tcPreference ?: TcRateLimiter.allocateTcPreference(mac, emptySet()))
                    .put("policyApplyStatus", policy?.applyStatus ?: "unknown")
                    .put("policyLastError", policy?.applyLastError ?: JSONObject.NULL)
                    .put("policyLastSyncAtMillis", policy?.applyLastSyncAtMillis ?: JSONObject.NULL)
                    .put("blocked", policy?.blocked == true)
                    .put("activeReason", policy?.activeReason.orEmpty())
                    .put("effectiveDownMbps", policy?.effectiveDownMbps ?: 0)
                    .put("effectiveUpMbps", policy?.effectiveUpMbps ?: 0)
                    .put("isTimedBlocked", policy?.isTimedBlocked == true)
                    .put("l2KickUntilEpoch", activeL2Kicks[mac] ?: 0L)
                    .put("rules", rules.toJson())
                    .put(
                        "dnsOverride",
                        JSONObject()
                            .put("mode", dnsOverride.mode.key)
                            .put("server", dnsOverride.server),
                    )
                    .put("qosPriority", (networkState?.qos?.clientPriority(mac) ?: NetworkPolicyManager.QosPriority.NORMAL).key)
                    .put("groupId", networkState?.groupForMac(mac)?.id ?: JSONObject.NULL)
                    .put("groupName", networkState?.groupForMac(mac)?.name ?: JSONObject.NULL)
                    .put("inAllowlist", networkState?.firewall?.allowlistClients?.any { it.equals(mac, ignoreCase = true) } == true)
                    .put("vpnAction", (networkState?.vpn?.clientAction(mac) ?: NetworkPolicyManager.VpnClientAction.INHERIT).key)
                    .put("downloadBytes", policy?.downloadedBytes ?: 0L)
                    .put("uploadBytes", policy?.uploadedBytes ?: 0L)
                    .put("lifetimeUsedBytes", policy?.lifetimeUsedBytes ?: 0L)
                    .put("downloadSpeedBps", rate?.downloadBytesPerSec ?: 0L)
                    .put("uploadSpeedBps", rate?.uploadBytesPerSec ?: 0L)
                    .put("droppedDownPkts", traffic?.downloadDroppedPackets ?: 0L)
                    .put("droppedUpPkts", traffic?.uploadDroppedPackets ?: 0L)
                    .put(
                        "rateLimit",
                        rateLimit?.let {
                            JSONObject()
                                .put("downloadMbps", it.downloadMbps)
                                .put("uploadMbps", it.uploadMbps)
                                .put("tcPreference", it.tcPreference ?: 1000)
                        } ?: JSONObject.NULL,
                    )
                    .put(
                        "quota",
                        policy?.takeIf { it.quotaBytes > 0L }?.let {
                            JSONObject()
                                .put("quotaBytes", it.quotaBytes)
                                .put("periodUsedBytes", it.periodUsedBytes)
                                .put("period", it.quotaPeriod.key)
                                .put("periodLabel", it.quotaPeriod.label)
                                .put("periodKey", it.periodKey)
                                .put("periodStartDate", it.customPeriodStartDate ?: JSONObject.NULL)
                                .put("periodEndDate", it.customPeriodEndDate ?: JSONObject.NULL)
                                .put("action", it.quotaAction.key)
                                .put("actionLabel", it.quotaAction.label)
                                .put("exhausted", it.exhausted)
                        } ?: JSONObject.NULL,
                    )
                    .put(
                        "wifiStation",
                        currentScan.wifiStations[mac]?.let { st ->
                            JSONObject()
                                .put("signalDbm", st.signalDbm ?: JSONObject.NULL)
                                .put("signalLabel", st.signalLabel())
                                .put("txBitrateMbps", st.txBitrateMbps ?: JSONObject.NULL)
                                .put("rxBitrateMbps", st.rxBitrateMbps ?: JSONObject.NULL)
                                .put("connectedSeconds", st.connectedSeconds ?: JSONObject.NULL)
                                .put("duration", st.formatDuration() ?: JSONObject.NULL)
                                .put("summary", st.formatSummary())
                        } ?: JSONObject.NULL,
                    )
                    .put(
                        "ttlOverride",
                        JSONObject()
                            .put("ipv4Mode", ttlOverride.ipv4Mode.key)
                            .put("ipv4Ttl", ttlOverride.ipv4Ttl)
                            .put("ipv6Mode", ttlOverride.ipv6Mode.key)
                            .put("ipv6HopLimit", ttlOverride.ipv6HopLimit)
                            .put("isDefault", ttlOverride.isDefault),
                    ),
            )
        }

        val ttlJson = ttlState?.let { ttl ->
            JSONObject()
                .put("ipv4Enabled", ttl.ipv4Enabled)
                .put("ipv4Ttl", ttl.ipv4Ttl)
                .put("ipv4Active", ttl.ipv4Active)
                .put("ipv6Enabled", ttl.ipv6Enabled)
                .put("ipv6HopLimit", ttl.ipv6HopLimit)
                .put("ipv6Active", ttl.ipv6Active)
                .put("lastError", ttl.lastError ?: JSONObject.NULL)
                .put(
                    "capabilities",
                    ttl.capabilities?.let { caps ->
                        JSONObject()
                            .put("ipv4Supported", caps.ipv4Supported)
                            .put("ipv4Backend", caps.ipv4Backend.label)
                            .put("ipv4Reason", caps.ipv4Reason)
                            .put("ipv6Supported", caps.ipv6Supported)
                            .put("ipv6Backend", caps.ipv6Backend.label)
                            .put("ipv6Reason", caps.ipv6Reason)
                            .put("defaultIpv4Ttl", caps.defaultIpv4Ttl ?: JSONObject.NULL)
                            .put("defaultIpv6HopLimit", caps.defaultIpv6HopLimit ?: JSONObject.NULL)
                    } ?: JSONObject.NULL,
                )
        } ?: JSONObject.NULL

        val globalPolicyJson = globalPolicy?.let { gp ->
            JSONObject()
                .put("enabled", gp.enabled)
                .put("quotaBytes", gp.quotaBytes)
                .put("period", gp.period.key)
                .put("action", gp.action.key)
                .put("startDate", gp.startDate ?: JSONObject.NULL)
                .put("endDate", gp.endDate ?: JSONObject.NULL)
                .put("downMbps", gp.downMbps)
                .put("upMbps", gp.upMbps)
                .put("throttleMbps", gp.throttleMbps)
                .put("usedBytes", gp.usedBytes)
                .put("periodKey", gp.periodKey)
                .put("exhausted", gp.exhausted)
        } ?: JSONObject.NULL

        fun bucketsToJson(buckets: List<UsageHistory.Bucket>): JSONArray = JSONArray().apply {
            buckets.forEach { b ->
                put(
                    JSONObject()
                        .put("key", b.key)
                        .put("downloadBytes", b.downloadBytes)
                        .put("uploadBytes", b.uploadBytes)
                        .put("totalBytes", b.totalBytes),
                )
            }
        }
        val usageHistoryJson = JSONObject()
            .put("hourly", bucketsToJson(usageHistory?.hourly.orEmpty()))
            .put("daily", bucketsToJson(usageHistory?.daily.orEmpty()))

        val networkJson = networkState?.let { net ->
            JSONObject()
                .put("dns", net.dns.toJson())
                .put("firewall", net.firewall.toJson())
                .put("qos", net.qos.toJson())
                .put("vpn", net.vpn.toJson())
                .put("wan", net.wan.toJson())
                .put("portForwards", JSONArray().apply { net.portForwards.forEach { put(it.toJson()) } })
                .put("staticRoutes", JSONArray().apply { net.staticRoutes.forEach { put(it.toJson()) } })
                .put("alerts", net.alerts.toJson())
                .put("groups", JSONArray().apply { net.groups.forEach { put(it.toJson()) } })
                .put("dhcp", net.dhcp.toJson())
                .put("wireguard", net.wireguard.toJson(includeSecrets = false))
                .put("openvpn", net.openvpn.toJson())
                .put("portal", net.portal.toJson())
                .put(
                    "status",
                    JSONObject()
                        .put("interfaceName", net.status.interfaceName)
                        .put("dnsApplied", net.status.dnsApplied)
                        .put("dnsEnforceApplied", net.status.dnsEnforceApplied)
                        .put("dnsFilterActive", net.status.dnsFilterActive)
                        .put("dnsFilterPort", net.status.dnsFilterPort)
                        .put("dnsFilterRulesCount", net.status.dnsFilterRulesCount)
                        .put("isolationApplied", net.status.isolationApplied)
                        .put("routerGuardApplied", net.status.routerGuardApplied)
                        .put("ipv6BlockedApplied", net.status.ipv6BlockedApplied)
                        .put("blockedPortsCount", net.status.blockedPortsCount)
                        .put("firewallRulesApplied", net.status.firewallRulesApplied)
                        .put("allowlistApplied", net.status.allowlistApplied)
                        .put("synFloodApplied", net.status.synFloodApplied)
                        .put("groupsCount", net.status.groupsCount)
                        .put("groupMembersCount", net.status.groupMembersCount)
                        .put("qosApplied", net.status.qosApplied)
                        .put("qosProfile", net.status.qosProfile ?: JSONObject.NULL)
                        .put("qosFairQueueApplied", net.status.qosFairQueueApplied)
                        .put("qosClientsCount", net.status.qosClientsCount)
                        .put("shaperBackend", net.status.shaperBackend ?: JSONObject.NULL)
                        .put("shaperHtbSupported", net.status.shaperHtbSupported)
                        .put("shaperCakeSupported", net.status.shaperCakeSupported)
                        .put("shaperActiveClients", net.status.shaperActiveClients)
                        .put("vpnApplied", net.status.vpnApplied)
                        .put("vpnInterface", net.status.vpnInterface ?: JSONObject.NULL)
                        .put("vpnAvailableInterfaces", JSONArray().apply { net.status.vpnAvailableInterfaces.forEach { put(it) } })
                        .put("vpnKillSwitchActive", net.status.vpnKillSwitchActive)
                        .put("vpnClientsCount", net.status.vpnClientsCount)
                        .put("wanApplied", net.status.wanApplied)
                        .put("wanMode", net.status.wanMode ?: JSONObject.NULL)
                        .put("wanInterface", net.status.wanInterface ?: JSONObject.NULL)
                        .put("wanDefaultInterface", net.status.wanDefaultInterface ?: JSONObject.NULL)
                        .put("wanAvailable", JSONArray().apply { net.status.wanAvailable.forEach { put(it.toJson()) } })
                        .put("wanFailoverActive", net.status.wanFailoverActive)
                        .put("wanPrimaryHealthy", net.status.wanPrimaryHealthy)
                        .put("wanLatencyMs", net.status.wanLatencyMs)
                        .put("wanFailCount", net.status.wanFailCount)
                        .put("portForwardsApplied", net.status.portForwardsApplied)
                        .put("staticRoutesApplied", net.status.staticRoutesApplied)
                        .put("dhcpLeases", JSONArray().apply { net.status.dhcpLeases.forEach { put(it.toJson()) } })
                        .put("dhcpServerActive", net.status.dhcpServerActive)
                        .put("dhcpMode", net.status.dhcpMode ?: JSONObject.NULL)
                        .put("dhcpSubnet", net.status.dhcpSubnet ?: JSONObject.NULL)
                        .put("dhcpGateway", net.status.dhcpGateway ?: JSONObject.NULL)
                        .put("dhcpPoolRange", net.status.dhcpPoolRange ?: JSONObject.NULL)
                        .put("dhcpReservationsCount", net.status.dhcpReservationsCount)
                        .put("dhcpManagedLeasesCount", net.status.dhcpManagedLeasesCount)
                        .put("wgKernelSupported", net.status.wgKernelSupported)
                        .put("wgActive", net.status.wgActive)
                        .put("wgRole", net.status.wgRole ?: JSONObject.NULL)
                        .put("wgInterface", net.status.wgInterface ?: JSONObject.NULL)
                        .put("wgPublicKey", net.status.wgPublicKey ?: JSONObject.NULL)
                        .put("wgListenPort", net.status.wgListenPort)
                        .put("wgPeers", JSONArray().apply { net.status.wgPeers.forEach { put(it.toJson()) } })
                        .put("openvpnBinaryAvailable", net.status.openvpnBinaryAvailable)
                        .put("openvpnActive", net.status.openvpnActive)
                        .put("portalActive", net.status.portalActive)
                        .put("portalPort", net.status.portalPort)
                        .put("portalMode", net.status.portalMode ?: JSONObject.NULL)
                        .put("portalSessionsCount", net.status.portalSessionsCount)
                        .put("portalVouchersCount", net.status.portalVouchersCount)
                        .put("portalSessions", JSONArray().apply { net.status.portalSessions.forEach { put(it.toJson()) } })
                        .put("lastError", net.status.lastError ?: JSONObject.NULL)
                        .put("lastSyncAtMillis", net.status.lastSyncAtMillis),
                )
        } ?: JSONObject.NULL

        val hotspotJson = hotspotInfo?.let { info ->
            JSONObject()
                .put("ssid", info.ssid ?: JSONObject.NULL)
                .put("bandLabel", info.bandLabel)
                .put("channel", info.channel)
                .put("securityLabel", info.securityLabel)
                .put("hiddenSsid", info.hiddenSsid)
                .put("maxClients", info.maxClients)
                .put("apClientIsolation", info.apClientIsolation)
                .put("wifi6Enabled", info.wifi6Enabled)
                .put("supportedFeatures", JSONArray().apply { info.supportedFeatures.forEach { put(it) } })
                .put("activeFreqMhz", info.activeFreqMhz)
                .put("activeChannel", info.activeChannel)
                .put("activeBandwidthLabel", info.activeBandwidthLabel)
                .put("wifiStandardLabel", info.wifiStandardLabel)
                .put("countryCode", info.countryCode)
                .put("allowedSapFreqs", JSONArray().apply { info.allowedSapFreqs.forEach { put(it) } })
        } ?: JSONObject.NULL

        return JSONObject()
            .put("ok", true)
            .put("rootGranted", currentScan.rootGranted)
            .put("scannedAt", currentScan.scannedAt)
            .put("hotspotInterface", currentScan.hotspotInterfaceName ?: endpoint.interfaceName)
            .put("hotspotIp", endpoint.ipAddress)
            .put("upstreamInterface", currentScan.upstreamInterfaceName ?: JSONObject.NULL)
            .put(
                "hotspotTraffic",
                JSONObject()
                    .put("downloadSpeedBps", cachedHotspotRate?.downloadBytesPerSec ?: 0L)
                    .put("uploadSpeedBps", cachedHotspotRate?.uploadBytesPerSec ?: 0L)
                    .put("downloadBytes", live?.hotspotCounters?.downloadBytes ?: 0L)
                    .put("uploadBytes", live?.hotspotCounters?.uploadBytes ?: 0L),
            )
            .put(
                "wanTraffic",
                live?.wanCounters?.let { wan ->
                    JSONObject()
                        .put("downloadSpeedBps", cachedWanRate?.downloadBytesPerSec ?: 0L)
                        .put("uploadSpeedBps", cachedWanRate?.uploadBytesPerSec ?: 0L)
                        .put("downloadBytes", wan.downloadBytes)
                        .put("uploadBytes", wan.uploadBytes)
                } ?: JSONObject.NULL,
            )
            .put("globalPolicy", globalPolicyJson)
            .put("usageHistory", usageHistoryJson)
            .put("network", networkJson)
            .put("hotspot", hotspotJson)
            .put("unknownClientBlock", unknownClientBlock)
            .put(
                "unknownEvents",
                JSONArray().apply {
                    if (currentScan.rootGranted) {
                        UnknownClientManager.readDaemonEvents().recent.forEach { ev ->
                            put(
                                JSONObject()
                                    .put("mac", ev.mac)
                                    .put("ip", ev.ip)
                                    .put("blocked", ev.blocked)
                                    .put("seenAtMillis", ev.seenAtMillis),
                            )
                        }
                    }
                },
            )
            .put(
                "coreModule",
                currentScan.coreModule?.let { cm ->
                    JSONObject()
                        .put("rootManager", cm.rootManager)
                        .put("installed", cm.installed)
                        .put("version", cm.version ?: JSONObject.NULL)
                        .put("versionCode", cm.versionCode)
                        .put("disabled", cm.disabled)
                        .put("updatePending", cm.updatePending)
                        .put("pocketdRunning", cm.pocketdRunning)
                        .put("pocketdPid", cm.pocketdPid ?: JSONObject.NULL)
                        .put("pocketTtlRunning", cm.pocketTtlRunning)
                        .put("errBytes", cm.errBytes)
                } ?: JSONObject.NULL,
            )
            .put("ttl", ttlJson)
            .put(
                "auditLog",
                JSONArray().apply {
                    AuditLogManager.read(context, 30).forEach { entry ->
                        put(
                            JSONObject()
                                .put("timestampMillis", entry.timestampMillis)
                                .put("source", entry.source)
                                .put("action", entry.action)
                                .put("detail", entry.detail)
                                .put("success", entry.success),
                        )
                    }
                },
            )
            .put("pocketdErrTail",
                if (currentScan.rootGranted && (currentScan.coreModule?.errBytes ?: 0L) > 0L) {
                    AuditLogManager.readDaemonErrorTail(20)
                } else {
                    ""
                },
            )
            .put("serverTimeEpoch", serverTimeEpoch)
            .put(
                "activeL2Kicks",
                JSONObject().apply { activeL2Kicks.forEach { (k, v) -> put(k, v) } },
            )
            .put("clients", clientsArray)
    }

    private fun updateRates(snapshot: LiveTrafficSnapshot) {
        val previous = previousSnapshot
        if (previous != null && snapshot.timestampMs > previous.timestampMs) {
            val elapsedMs = (snapshot.timestampMs - previous.timestampMs).coerceAtLeast(1L)
            val rates = snapshot.states.mapValues { (mac, state) ->
                val prevState = previous.states[mac]
                LiveTrafficRate(
                    downloadBytesPerSec = computeRate(state.downloadedBytes, prevState?.downloadedBytes, elapsedMs),
                    uploadBytesPerSec = computeRate(state.uploadedBytes, prevState?.uploadedBytes, elapsedMs),
                )
            }
            cachedClientRates = rates
            cachedHotspotRate = if (snapshot.hotspotCounters != null && previous.hotspotCounters != null) {
                LiveTrafficRate(
                    downloadBytesPerSec = computeRate(snapshot.hotspotCounters.downloadBytes, previous.hotspotCounters.downloadBytes, elapsedMs),
                    uploadBytesPerSec = computeRate(snapshot.hotspotCounters.uploadBytes, previous.hotspotCounters.uploadBytes, elapsedMs),
                )
            } else null
            cachedWanRate = if (snapshot.wanCounters != null && previous.wanCounters != null) {
                LiveTrafficRate(
                    downloadBytesPerSec = computeRate(snapshot.wanCounters.downloadBytes, previous.wanCounters.downloadBytes, elapsedMs),
                    uploadBytesPerSec = computeRate(snapshot.wanCounters.uploadBytes, previous.wanCounters.uploadBytes, elapsedMs),
                )
            } else null
        }
        previousSnapshot = snapshot
    }

    private fun handleSetClientName(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull()
        val mac = json?.optString("mac", "")?.lowercase().orEmpty()
        if (!mac.matches(Regex("[0-9a-f]{2}(:[0-9a-f]{2}){5}"))) {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz MAC adresi."))
            return
        }
        val name = json?.optString("name", "")?.trim()?.takeIf(String::isNotEmpty)?.take(40)
        saveDeviceName(context, mac, name)
        onStateMutated()
        writeJson(out, 200, JSONObject().put("ok", true))
    }

    private suspend fun handleBlockClient(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull()
        val mac = json?.optString("mac", "")?.lowercase().orEmpty()
        val address = json?.optString("address", "").orEmpty()
        val blocked = json?.optBoolean("blocked", false) ?: false
        val iface = lastScanResult?.hotspotInterfaceName ?: endpoint.interfaceName
        val pref = resolvePreference(mac, json?.optInt("tcPreference", 0))
        val result = QuotaManager.setBlocked(iface, address, mac, blocked, pref)
        AuditLogManager.record(context, "Web", if (blocked) "Cihaz engellendi" else "Cihaz engeli kaldırıldı", mac, result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleKickClient(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val mac = json.optString("mac", "").lowercase().trim()
        val cancel = json.optBoolean("cancel", false)
        val result = if (cancel) {
            HotspotConfigManager.cancelKickClientL2(mac)
        } else {
            val durationSeconds = json.optInt("durationSeconds", 60).coerceIn(10, 86400)
            val iface = lastScanResult?.hotspotInterfaceName ?: endpoint.interfaceName
            HotspotConfigManager.kickClientL2(iface, mac, durationSeconds)
        }
        AuditLogManager.record(context, "Web", if (cancel) "L2 uzaklaştırma kaldırıldı" else "Wi-Fi'dan at (L2)", "$mac · ${result.message}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleHotspotScan(out: OutputStream) {
        val report = HotspotConfigManager.scanChannels(triggerFreshScan = true)
        if (report == null) {
            writeJson(out, 500, JSONObject().put("ok", false).put("error", "Kanal taraması yapılamadı."))
            return
        }
        writeJson(out, 200, report.toJson())
    }

    private suspend fun handleHotspotRadio(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val messages = mutableListOf<String>()
        var allOk = true
        if (json.has("band")) {
            val band = if (json.isNull("band")) null else json.optInt("band")
            val res = HotspotConfigManager.setForcedBand(band)
            if (!res.success) allOk = false
            messages += res.message
        }
        if (json.has("freqMhz")) {
            val freq = if (json.isNull("freqMhz")) null else json.optInt("freqMhz")
            val bw = json.optInt("bandwidthMhz", 0)
            val res = HotspotConfigManager.setForcedChannel(freq, bw)
            if (!res.success) allOk = false
            messages += res.message
        }
        val summary = messages.joinToString(" ").ifBlank { "Değişiklik belirtilmedi." }
        AuditLogManager.record(context, "Web", "Hotspot radyo", summary, allOk)
        if (allOk) onStateMutated()
        writeJson(
            out,
            if (allOk) 200 else 400,
            JSONObject().put("ok", allOk).put("message", summary),
        )
    }

    private suspend fun handleSpeedClient(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val mac = json.optString("mac", "").lowercase()
        val address = json.optString("address", "")
        val remove = json.optBoolean("remove", false)
        val iface = lastScanResult?.hotspotInterfaceName ?: endpoint.interfaceName
        val states = QuotaManager.readAll()
        val existing = states[mac]
        val pref = resolvePreference(mac, json.optInt("tcPreference", 0))

        val result = if (remove) {
            val res = if ((existing?.quotaBytes ?: 0L) > 0L) {
                QuotaManager.updateSpeed(mac, address, null)
            } else {
                QuotaManager.clear(iface, address, mac, pref, keepSpeedRule = false)
            }
            if (res.success) clearSavedRateLimit(context, mac)
            res
        } else {
            val down = json.optInt("downloadMbps", 0)
            val up = json.optInt("uploadMbps", 0)
            val config = RateLimitConfig(iface, address, down, up, ruleVersion = 3, macAddress = mac, tcPreference = pref)
            val res = if ((existing?.quotaBytes ?: 0L) > 0L) {
                QuotaManager.updateSpeed(mac, address, config)
            } else {
                QuotaManager.saveSpeedProfile(config)
            }
            if (res.success) saveRateLimit(context, config)
            res
        }
        if (result.success) onStateMutated()
        AuditLogManager.record(context, "Web", "Hız sınırı", "$mac · ${result.message}", result.success)
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleQuotaClient(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val mac = json.optString("mac", "").lowercase()
        val address = json.optString("address", "")
        val op = json.optString("op", "set")
        val iface = lastScanResult?.hotspotInterfaceName ?: endpoint.interfaceName
        val states = QuotaManager.readAll()
        val savedLimits = loadSavedRateLimits(context)
        val existing = states[mac]
        val pref = resolvePreference(mac, json.optInt("tcPreference", 0))

        val result = when (op) {
            "remove" -> {
                val retainSpeed = savedLimits[mac] ?: existing?.rateLimit
                QuotaManager.clear(iface, address, mac, pref, keepSpeedRule = retainSpeed != null, speedLimit = retainSpeed)
            }
            "reset" -> {
                QuotaManager.resetPeriodUsage(iface, address, mac, pref)
            }
            else -> {
                val amount = json.optLong("amount", 0L)
                val unit = json.optString("unit", "GB")
                val bytes = quotaBytes(amount.toString(), unit)
                if (bytes == null) {
                    RateLimitResult(false, "Kota miktarı 1 MB ile 1000 GB arasında olmalı.")
                } else {
                    val period = QuotaPeriod.fromKey(json.optString("period", "daily"))
                    val action = QuotaAction.fromKey(json.optString("action", "block"))
                    val periodStartDate = json.optString("periodStartDate", "").takeIf(String::isNotBlank)
                    val periodEndDate = json.optString("periodEndDate", "").takeIf(String::isNotBlank)
                    val throttleMbps = if (json.has("throttleMbps")) json.optInt("throttleMbps", 1) else (existing?.rules?.throttleMbps ?: 1)
                    if (action == QuotaAction.THROTTLE && throttleMbps !in 1..1000) {
                        RateLimitResult(false, "Kota sonrası hız 1–1000 Mbit/s arasında olmalı.")
                    } else {
                        val speed = savedLimits[mac] ?: existing?.rateLimit
                        val quotaRes = QuotaManager.setQuota(
                            iface,
                            address,
                            mac,
                            bytes,
                            speed,
                            pref,
                            period,
                            action,
                            periodStartDate,
                            periodEndDate,
                        )
                        if (quotaRes.success && (action == QuotaAction.THROTTLE || json.has("throttleMbps"))) {
                            val updatedRules = (existing?.rules ?: ClientRules()).copy(
                                throttleMbps = throttleMbps.coerceIn(1, 1000),
                            )
                            val ruleRes = QuotaManager.saveClientRules(iface, address, mac, pref, updatedRules)
                            if (!ruleRes.success) ruleRes else quotaRes
                        } else {
                            quotaRes
                        }
                    }
                }
            }
        }
        if (result.success) onStateMutated()
        AuditLogManager.record(context, "Web", "Cihaz kotası", "$mac · ${result.message}", result.success)
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleClientTtl(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val override = ClientTtlOverride(
            macAddress = json.optString("mac", "").lowercase(),
            ipv4Mode = ClientTtlMode.fromKey(json.optString("ipv4Mode", "inherit")),
            ipv4Ttl = json.optInt("ipv4Ttl", 65),
            ipv6Mode = ClientTtlMode.fromKey(json.optString("ipv6Mode", "inherit")),
            ipv6HopLimit = json.optInt("ipv6HopLimit", 65),
        )
        val (result, refreshed) = TtlManager.setClientOverride(
            override = override,
            hotspotInterfaceName = lastScanResult?.hotspotInterfaceName ?: endpoint.interfaceName,
            nativeLibraryDir = context.applicationInfo.nativeLibraryDir,
        )
        cachedTtlState = refreshed
        ttlStateFetchedAtMs = SystemClock.elapsedRealtime()
        if (result.success) onStateMutated()
        AuditLogManager.record(context, "Web", "Cihaz TTL", "${override.macAddress} · ${result.message}", result.success)
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleGlobalTtl(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val (result, refreshed) = TtlManager.applyGlobal(
            ipv4Enabled = json.optBoolean("ipv4Enabled", false),
            ipv4Ttl = json.optInt("ipv4Ttl", 65),
            ipv6Enabled = json.optBoolean("ipv6Enabled", false),
            ipv6HopLimit = json.optInt("ipv6HopLimit", 65),
            hotspotInterfaceName = lastScanResult?.hotspotInterfaceName ?: endpoint.interfaceName,
            nativeLibraryDir = context.applicationInfo.nativeLibraryDir,
        )
        cachedTtlState = refreshed
        ttlStateFetchedAtMs = SystemClock.elapsedRealtime()
        if (result.success) onStateMutated()
        AuditLogManager.record(context, "Web", "Genel TTL", result.message, result.success)
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleUsageCsv(out: OutputStream) {
        val snapshot = UsageHistory.read() ?: UsageHistory.Snapshot()
        val states = QuotaManager.readAll()
        val deviceNames = loadSavedDeviceNames(context)
        val csv = UsageHistory.toCsv(snapshot, states, deviceNames)
        val fileName = UsageHistory.defaultFileName()
        writeResponse(
            out,
            200,
            "OK",
            "text/csv; charset=utf-8",
            csv.toByteArray(StandardCharsets.UTF_8),
            extraHeaders = listOf("Content-Disposition: attachment; filename=\"$fileName\""),
        )
    }

    private suspend fun handleExportBackup(out: OutputStream, query: String) {
        val includeCounters = parseQueryParam(query, "counters") != "0"
        val result = BackupManager.export(context, includeCounters)
        val document = result.document
        if (!result.success || document == null) {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", result.message))
            return
        }
        val fileName = BackupManager.defaultFileName()
        writeResponse(
            out,
            200,
            "OK",
            "application/json; charset=utf-8",
            document.toString(2).toByteArray(StandardCharsets.UTF_8),
            extraHeaders = listOf("Content-Disposition: attachment; filename=\"$fileName\""),
        )
    }

    private suspend fun handleRestoreBackup(out: OutputStream, body: String) {
        val document = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz yedek JSON dosyası."))
            return
        }
        val result = BackupManager.restore(context, document)
        if (result.success) {
            ttlStateFetchedAtMs = 0L
            cachedTtlState = null
            onStateMutated()
        }
        AuditLogManager.record(context, "Web", "Yedek geri yükle", result.message, result.success)
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleGlobalPolicy(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val enabled = json.optBoolean("enabled", false)
        val computedQuotaBytes = when {
            json.has("quotaBytes") -> json.optLong("quotaBytes", 0L)
            json.has("quotaGb") -> (json.optDouble("quotaGb", 0.0) * 1_073_741_824.0).toLong()
            json.has("amount") -> quotaBytes(json.optLong("amount", 0L).toString(), json.optString("unit", "GB")) ?: 0L
            else -> 0L
        }
        val period = QuotaPeriod.fromKey(json.optString("period", "monthly"))
        val action = QuotaAction.fromKey(json.optString("action", "block"))
        val startDate = json.optString("startDate", "").takeIf(String::isNotBlank)
        val endDate = json.optString("endDate", "").takeIf(String::isNotBlank)
        val downMbps = json.optInt("downMbps", 0)
        val upMbps = json.optInt("upMbps", 0)
        val throttleMbps = json.optInt("throttleMbps", 1)
        val result = GlobalPolicyManager.save(
            enabled = enabled,
            quotaBytes = computedQuotaBytes,
            period = period,
            action = action,
            startDate = startDate,
            endDate = endDate,
            downMbps = downMbps,
            upMbps = upMbps,
            throttleMbps = throttleMbps,
        )
        if (result.success) onStateMutated()
        AuditLogManager.record(context, "Web", "Ortak politika", result.message, result.success)
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleNetworkPolicy(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val current = NetworkPolicyManager.read() ?: NetworkPolicyManager.NetworkState()
        val dnsJson = json.optJSONObject("dns") ?: JSONObject()
        val fwJson = json.optJSONObject("firewall") ?: JSONObject()
        val blockedPorts = when {
            fwJson.has("blockedPorts") -> {
                val rawArr = fwJson.optJSONArray("blockedPorts")
                if (rawArr != null) {
                    val list = mutableListOf<Int>()
                    for (i in 0 until rawArr.length()) {
                        val p = rawArr.optInt(i, -1)
                        if (p !in 1..65535) {
                            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz port numarası."))
                            return
                        }
                        list += p
                    }
                    list.distinct().sorted()
                } else {
                    NetworkPolicyManager.parsePorts(fwJson.optString("blockedPorts", "")) ?: run {
                        writeJson(out, 400, JSONObject().put("ok", false).put("error", "Engellenen port listesi geçersiz (1–65535, en fazla 16)."))
                        return
                    }
                }
            }
            else -> current.firewall.blockedPorts
        }
        val filter = if (dnsJson.has("filter")) {
            NetworkPolicyManager.parseDnsFilter(dnsJson.optJSONObject("filter"))
        } else {
            current.dns.filter
        }
        val dns = NetworkPolicyManager.DnsPolicy(
            enabled = dnsJson.optBoolean("enabled", current.dns.enabled),
            server = if (dnsJson.has("server")) dnsJson.optString("server", "").trim() else current.dns.server,
            enforce = dnsJson.optBoolean("enforce", current.dns.enforce),
            clients = current.dns.clients,
            filter = filter,
        )
        val fwAllowlistClients = if (fwJson.has("allowlistClients")) {
            val arr = fwJson.optJSONArray("allowlistClients")
            val list = mutableListOf<String>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val m = arr.optString(i, "").lowercase().trim()
                    if (m.isNotEmpty()) list += m
                }
            }
            list.distinct().sorted()
        } else {
            current.firewall.allowlistClients
        }
        val fwRules = if (fwJson.has("rules")) {
            NetworkPolicyManager.parseFirewallRules(fwJson.optJSONArray("rules"))
        } else {
            current.firewall.rules
        }
        val firewall = NetworkPolicyManager.FirewallPolicy(
            clientIsolation = fwJson.optBoolean("clientIsolation", current.firewall.clientIsolation),
            blockRouterAccess = fwJson.optBoolean("blockRouterAccess", current.firewall.blockRouterAccess),
            blockIpv6 = fwJson.optBoolean("blockIpv6", current.firewall.blockIpv6),
            allowWebPanel = fwJson.optBoolean("allowWebPanel", current.firewall.allowWebPanel),
            webPanelPort = port,
            blockedPorts = blockedPorts,
            allowlistMode = fwJson.optBoolean("allowlistMode", current.firewall.allowlistMode),
            allowlistClients = fwAllowlistClients,
            synFloodProtection = fwJson.optBoolean("synFloodProtection", current.firewall.synFloodProtection),
            synRatePerSec = fwJson.optInt("synRatePerSec", current.firewall.synRatePerSec).coerceIn(5, 500),
            synBurst = fwJson.optInt("synBurst", current.firewall.synBurst).coerceIn(10, 1000),
            rules = fwRules,
        )
        val qosJson = json.optJSONObject("qos")
        val qos = if (qosJson != null) {
            NetworkPolicyManager.QosPolicy(
                enabled = qosJson.optBoolean("enabled", current.qos.enabled),
                profile = NetworkPolicyManager.QosProfile.fromKey(qosJson.optString("profile", current.qos.profile.key)),
                fairQueue = qosJson.optBoolean("fairQueue", current.qos.fairQueue),
                shaperMode = NetworkPolicyManager.ShaperMode.fromKey(qosJson.optString("shaperMode", current.qos.shaperMode.key)),
                totalDownMbps = qosJson.optLong("totalDownMbps", current.qos.totalDownMbps).coerceIn(0L, 1000L),
                totalUpMbps = qosJson.optLong("totalUpMbps", current.qos.totalUpMbps).coerceIn(0L, 1000L),
                minGuaranteePct = qosJson.optInt("minGuaranteePct", current.qos.minGuaranteePct).coerceIn(10, 100),
                clients = current.qos.clients,
            )
        } else {
            current.qos
        }
        val vpnJson = json.optJSONObject("vpn")
        val vpn = if (vpnJson != null) {
            NetworkPolicyManager.VpnPolicy(
                enabled = vpnJson.optBoolean("enabled", current.vpn.enabled),
                interfaceName = if (vpnJson.has("interface")) vpnJson.optString("interface", "").trim() else current.vpn.interfaceName,
                mode = NetworkPolicyManager.VpnMode.fromKey(vpnJson.optString("mode", current.vpn.mode.key)),
                killSwitch = vpnJson.optBoolean("killSwitch", current.vpn.killSwitch),
                clients = current.vpn.clients,
            )
        } else {
            current.vpn
        }
        val wanJson = json.optJSONObject("wan")
        val wan = if (wanJson != null) {
            NetworkPolicyManager.WanPolicy(
                mode = NetworkPolicyManager.WanMode.fromKey(wanJson.optString("mode", current.wan.mode.key)),
                interfaceName = if (wanJson.has("interface")) wanJson.optString("interface", "").trim() else current.wan.interfaceName,
                fallbackToAuto = wanJson.optBoolean("fallbackToAuto", current.wan.fallbackToAuto),
                failoverEnabled = wanJson.optBoolean("failoverEnabled", current.wan.failoverEnabled),
                backupMode = NetworkPolicyManager.WanMode.fromKey(wanJson.optString("backupMode", current.wan.backupMode.key)),
                watchdogHost = if (wanJson.has("watchdogHost")) wanJson.optString("watchdogHost", "1.1.1.1").trim() else current.wan.watchdogHost,
                checkIntervalSec = wanJson.optInt("checkIntervalSec", current.wan.checkIntervalSec).coerceIn(5, 120),
                failThreshold = wanJson.optInt("failThreshold", current.wan.failThreshold).coerceIn(1, 10),
            )
        } else {
            current.wan
        }
        val alertsJson = json.optJSONObject("alerts")
        val alerts = if (alertsJson != null) {
            NetworkPolicyManager.AlertPolicy(
                enabled = alertsJson.optBoolean("enabled", current.alerts.enabled),
                webhookUrl = if (alertsJson.has("webhookUrl")) alertsJson.optString("webhookUrl", "").trim() else current.alerts.webhookUrl,
                notifyQuota80 = alertsJson.optBoolean("notifyQuota80", current.alerts.notifyQuota80),
                notifyQuota100 = alertsJson.optBoolean("notifyQuota100", current.alerts.notifyQuota100),
                notifyUnknownClient = alertsJson.optBoolean("notifyUnknownClient", current.alerts.notifyUnknownClient),
                notifyWanFailover = alertsJson.optBoolean("notifyWanFailover", current.alerts.notifyWanFailover),
            )
        } else {
            current.alerts
        }
        val result = NetworkPolicyManager.save(dns, firewall, qos, vpn, wan, current.portForwards, current.staticRoutes, alerts, current.groups, current.dhcp)
        AuditLogManager.record(context, "Web", "Ağ politikası", result.message, result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handlePortForwards(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val rules = NetworkPolicyManager.parsePortForwards(json.optJSONArray("rules"))
        val result = NetworkPolicyManager.savePortForwards(rules)
        AuditLogManager.record(context, "Web", "Port yönlendirme", "${rules.size} kural · ${result.message}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleStaticRoutes(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val rules = NetworkPolicyManager.parseStaticRoutes(json.optJSONArray("rules"))
        val result = NetworkPolicyManager.saveStaticRoutes(rules)
        AuditLogManager.record(context, "Web", "Statik rotalar", "${rules.size} rota · ${result.message}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleDnsTest(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val server = json.optString("server", "").trim()
        val (ok, message) = NetworkPolicyManager.testDnsReachability(server)
        writeJson(out, if (ok) 200 else 400, JSONObject().put("ok", ok).put("message", message))
    }

    private suspend fun handleDnsQueriesList(out: OutputStream) {
        val snap = DnsQueryManager.fetch()
        val names = loadSavedDeviceNames(context)
        val entriesJson = JSONArray().apply {
            snap.entries.forEach { e ->
                val obj = e.toJson()
                val label = names[e.clientMac]
                if (!label.isNullOrBlank()) obj.put("clientName", label)
                put(obj)
            }
        }
        writeJson(
            out,
            if (snap.ok) 200 else 500,
            JSONObject()
                .put("ok", snap.ok)
                .put("running", snap.running)
                .put("listenPort", snap.listenPort)
                .put("upstreamMode", snap.upstreamMode)
                .put("upstreamTarget", snap.upstreamTarget)
                .put("totalQueries", snap.totalQueries)
                .put("blockedQueries", snap.blockedQueries)
                .put("localQueries", snap.localQueries)
                .put("cachedQueries", snap.cachedQueries)
                .put("rulesCount", snap.rulesCount)
                .put("entries", entriesJson)
                .apply { snap.error?.let { put("error", it) } },
        )
    }

    private suspend fun handleDnsQueriesClear(out: OutputStream) {
        val res = DnsQueryManager.clear()
        AuditLogManager.record(context, "Web", "DNS sorgu günlüğü temizleme", res.message, res.success)
        if (res.success) onStateMutated()
        writeJson(
            out,
            if (res.success) 200 else 400,
            JSONObject().put("ok", res.success).put("message", res.message),
        )
    }

    private suspend fun handleAlertsList(out: OutputStream) {
        val snap = AlertManager.fetch()
        val arr = JSONArray().apply { snap.entries.forEach { put(it.toJson()) } }
        writeJson(
            out,
            if (snap.ok) 200 else 500,
            JSONObject().put("ok", snap.ok).put("entries", arr).apply { snap.error?.let { put("error", it) } },
        )
    }

    private suspend fun handleAlertsClear(out: OutputStream) {
        val res = AlertManager.clear()
        AuditLogManager.record(context, "Web", "Bildirim geçmişi temizleme", res.message, res.success)
        if (res.success) onStateMutated()
        writeJson(out, if (res.success) 200 else 400, JSONObject().put("ok", res.success).put("message", res.message))
    }

    private suspend fun handleAlertsTest(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
        val url = json.optString("webhookUrl", "").trim()
        val res = AlertManager.testWebhook(url)
        AuditLogManager.record(context, "Web", "Webhook testi", res.message, res.success)
        writeJson(out, if (res.success) 200 else 400, JSONObject().put("ok", res.success).put("message", res.message))
    }

    private fun writeToolResult(out: OutputStream, res: NetworkToolsManager.ToolResult) {
        writeJson(
            out,
            if (res.ok) 200 else 400,
            JSONObject()
                .put("ok", res.ok)
                .put("title", res.title)
                .put("message", res.summary)
                .put("output", res.output)
                .put("durationMs", res.durationMs),
        )
    }

    private suspend fun handleToolPing(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val host = json.optString("host", "").trim()
        val count = json.optInt("count", 4).coerceIn(1, 5)
        writeToolResult(out, NetworkToolsManager.ping(host, count))
    }

    private suspend fun handleToolTraceroute(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val host = json.optString("host", "").trim()
        val maxHops = json.optInt("maxHops", 12).coerceIn(1, 20)
        writeToolResult(out, NetworkToolsManager.traceroute(host, maxHops))
    }

    private suspend fun handleToolDns(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val host = json.optString("host", "").trim()
        writeToolResult(out, NetworkToolsManager.dnsLookup(host))
    }

    private suspend fun handleToolWol(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val mac = json.optString("mac", "").trim().lowercase()
        val iface = lastScanResult?.hotspotInterfaceName ?: endpoint.interfaceName
        val res = NetworkToolsManager.sendWakeOnLan(mac, iface)
        AuditLogManager.record(context, "Web", "Wake-on-LAN", "$mac · ${res.summary}", res.ok)
        if (res.ok) onStateMutated()
        writeToolResult(out, res)
    }

    private suspend fun handleConntrackList(out: OutputStream, query: String) {
        val mac = query.split('&')
            .firstOrNull { it.startsWith("mac=") }
            ?.substringAfter("mac=")
            ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            ?.trim()
            ?.lowercase()
            ?.takeIf(String::isNotEmpty)
        val snap = ConntrackManager.fetch(clientMac = mac)
        val names = loadSavedDeviceNames(context)
        val entriesJson = JSONArray().apply {
            snap.entries.forEach { entry ->
                val obj = entry.toJson()
                val label = names[entry.clientMac]
                if (!label.isNullOrBlank()) obj.put("clientName", label)
                put(obj)
            }
        }
        writeJson(
            out,
            if (snap.ok) 200 else 500,
            JSONObject()
                .put("ok", snap.ok)
                .put("accountingEnabled", snap.accountingEnabled)
                .put("hotspotInterface", snap.hotspotInterface)
                .put("totalCount", snap.totalCount)
                .put("entries", entriesJson)
                .apply { snap.error?.let { put("error", it) } },
        )
    }

    private suspend fun handleConntrackKill(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val proto = json.optString("protocol", "").trim().lowercase()
        val srcIp = json.optString("srcIp", "").trim()
        val srcPort = json.optInt("srcPort", -1)
        val dstIp = json.optString("dstIp", "").trim()
        val dstPort = json.optInt("dstPort", -1)
        if (proto !in listOf("tcp", "udp", "icmp") || srcIp.isBlank() || dstIp.isBlank() || srcPort !in 0..65535 || dstPort !in 0..65535) {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz bağlantı bilgisi."))
            return
        }
        val res = ConntrackManager.kill(proto, srcIp, srcPort, dstIp, dstPort)
        AuditLogManager.record(context, "Web", "Bağlantı kesme", "${proto.uppercase()} $srcIp:$srcPort → $dstIp:$dstPort · ${res.message}", res.success)
        if (res.success) onStateMutated()
        writeJson(
            out,
            if (res.success) 200 else 400,
            JSONObject().put("ok", res.success).put("message", res.message),
        )
    }

    private suspend fun handleUnknownBlock(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val enabled = json.optBoolean("enabled", false)
        UnknownClientManager.setBlockEnabled(context, enabled)
        val states = QuotaManager.readAll()
        UnknownClientManager.syncDaemonPolicy(context, states.keys)
        var released = 0
        if (!enabled) {
            val iface = lastScanResult?.hotspotInterfaceName ?: endpoint.interfaceName
            val autoBlocked = UnknownClientManager.takeAutoBlocked(context) + UnknownClientManager.takeDaemonAutoBlocked()
            states.values.filter { state ->
                state.blocked && state.macAddress?.lowercase() in autoBlocked
            }.forEach { state ->
                val res = QuotaManager.setBlocked(iface, state.address, state.macAddress.orEmpty(), false, state.tcPreference)
                if (res.success) released++
            }
        }
        onStateMutated()
        AuditLogManager.record(context, "Web", "Bilinmeyen cihaz politikası", if (enabled) "Otomatik engel açıldı" else "Otomatik engel kapatıldı", true)
        val msg = when {
            enabled -> "Bilinmeyen cihazları otomatik engelleme açıldı (arka planda etkin)."
            released > 0 -> "Otomatik engelleme kapatıldı ve $released cihazın erişimi açıldı."
            else -> "Bilinmeyen cihazları otomatik engelleme kapatıldı."
        }
        writeJson(
            out,
            200,
            JSONObject()
                .put("ok", true)
                .put("enabled", enabled)
                .put("released", released)
                .put("message", msg),
        )
    }

    private suspend fun handleCoreRestart(out: OutputStream) {
        val result = QuotaManager.restartCoreDaemon()
        lastScanAtMs = 0L
        AuditLogManager.record(context, "Web", "Core servis yeniden başlatma", result.message, result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleTimedBlockClient(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val mac = json.optString("mac", "").lowercase()
        val address = json.optString("address", "")
        val iface = lastScanResult?.hotspotInterfaceName ?: endpoint.interfaceName
        val pref = resolvePreference(mac, json.optInt("tcPreference", 0))
        val untilEpoch = when {
            json.has("blockUntilEpoch") -> json.optLong("blockUntilEpoch", 0L).coerceAtLeast(0L)
            else -> {
                val minutes = json.optLong("durationMinutes", 0L)
                if (minutes <= 0L) 0L else (System.currentTimeMillis() / 1000L) + minutes.coerceAtMost(7 * 24 * 60L) * 60L
            }
        }
        val result = QuotaManager.setTimedBlock(iface, address, mac, pref, untilEpoch)
        AuditLogManager.record(context, "Web", "Süreli engelleme", "$mac · ${result.message}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject()
                .put("ok", result.success)
                .put("blockUntilEpoch", untilEpoch)
                .put("message", if (result.success) (if (untilEpoch > 0L) "Süreli engel uygulandı." else "Süreli engel kaldırıldı.") else result.message),
        )
    }

    private suspend fun handleClientSchedule(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val mac = json.optString("mac", "").lowercase()
        val address = json.optString("address", "")
        val iface = lastScanResult?.hotspotInterfaceName ?: endpoint.interfaceName
        val pref = resolvePreference(mac, json.optInt("tcPreference", 0))
        val existing = QuotaManager.readAll()[mac]
        val schedule = ClientSchedule(
            enabled = json.optBoolean("enabled", false),
            mode = if (json.optString("mode") == "throttle") "throttle" else "block",
            startTime = json.optString("startTime", "23:00").trim(),
            endTime = json.optString("endTime", "07:00").trim(),
            days = json.optString("days", "1234567").trim(),
            throttleMbps = json.optInt("throttleMbps", 1),
        )
        val rules = (existing?.rules ?: ClientRules()).copy(schedule = schedule)
        val result = QuotaManager.saveClientRules(iface, address, mac, pref, rules)
        AuditLogManager.record(context, "Web", "Zaman planı", "$mac · ${result.message}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", if (result.success) "Zaman planı kaydedildi." else result.message),
        )
    }

    private suspend fun handleClientDns(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val mac = json.optString("mac", "").lowercase()
        val mode = NetworkPolicyManager.DnsClientMode.fromKey(json.optString("mode", "inherit"))
        val server = json.optString("server", "").trim()
        val result = NetworkPolicyManager.setClientDns(NetworkPolicyManager.DnsClientOverride(mac, mode, server))
        AuditLogManager.record(context, "Web", "Cihaz DNS", "$mac · ${mode.label}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleClientQos(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val mac = json.optString("mac", "").lowercase()
        val priority = NetworkPolicyManager.QosPriority.fromKey(json.optString("priority", "normal"))
        val result = NetworkPolicyManager.setClientQos(mac, priority)
        AuditLogManager.record(context, "Web", "Cihaz QoS", "$mac · ${priority.label}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleClientVpn(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val mac = json.optString("mac", "").lowercase()
        val action = NetworkPolicyManager.VpnClientAction.fromKey(json.optString("action", "inherit"))
        val result = NetworkPolicyManager.setClientVpn(mac, action)
        AuditLogManager.record(context, "Web", "Cihaz VPN", "$mac · ${action.label}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleGroups(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val groups = NetworkPolicyManager.parseGroups(json.optJSONArray("groups"))
        val result = NetworkPolicyManager.saveGroups(groups)
        AuditLogManager.record(context, "Web", "Cihaz grupları", "${groups.size} grup · ${result.message}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleDhcp(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val dhcpObj = json.optJSONObject("dhcp") ?: json
        val dhcp = NetworkPolicyManager.parseDhcpPolicy(dhcpObj)
        val result = NetworkPolicyManager.saveDhcp(dhcp)
        AuditLogManager.record(context, "Web", "DHCP ayarları", "${dhcp.reservations.size} rez. · ${result.message}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleWgKeygen(out: OutputStream) {
        val pair = NetworkPolicyManager.generateWireGuardKeypair()
        if (pair == null) {
            writeJson(out, 502, JSONObject().put("ok", false).put("error", "pocketd anahtar üretemedi."))
            return
        }
        writeJson(out, 200, JSONObject().put("ok", true).put("privateKey", pair.first).put("publicKey", pair.second))
    }

    private suspend fun handleWireGuard(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val confText = json.optString("confText", "").trim()
        val (policy, keepKey) = if (confText.isNotEmpty()) {
            val parsed = NetworkPolicyManager.parseWireGuardConf(confText).getOrElse {
                writeJson(out, 400, JSONObject().put("ok", false).put("error", it.message ?: "Geçersiz .conf"))
                return
            }
            parsed.copy(autoRouteHotspot = json.optBoolean("autoRouteHotspot", true)) to false
        } else {
            val wgObj = json.optJSONObject("wireguard") ?: json
            NetworkPolicyManager.parseWireGuardPolicy(wgObj) to json.optBoolean("keepPrivateKey", true)
        }
        val result = NetworkPolicyManager.saveWireGuard(policy, keepExistingKeyIfBlank = keepKey)
        AuditLogManager.record(context, "Web", "WireGuard VPN", "${policy.role.key} · ${policy.peers.size} eş · ${result.message}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleOpenVpn(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val ovpnObj = json.optJSONObject("openvpn") ?: json
        val policy = NetworkPolicyManager.parseOpenVpnPolicy(ovpnObj)
        val raw = json.optString("content", "").takeIf { it.isNotBlank() }
        val result = NetworkPolicyManager.saveOpenVpn(policy, raw)
        AuditLogManager.record(context, "Web", "OpenVPN profili", "${policy.profileName} · ${result.message}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handlePortal(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val portalObj = json.optJSONObject("portal") ?: json
        val portal = NetworkPolicyManager.parsePortalPolicy(portalObj)
        val result = NetworkPolicyManager.savePortal(portal)
        AuditLogManager.record(context, "Web", "Captive Portal", "${portal.mode.key} · ${portal.vouchers.size} kod · ${result.message}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handlePortalSessionGrant(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val mac = json.optString("mac", "").lowercase().trim()
        val dur = json.optInt("durationMinutes", 60)
        val result = NetworkPolicyManager.grantPortalSession(mac, dur)
        AuditLogManager.record(context, "Web", "Portal oturum aç", "$mac · ${dur} dk", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handlePortalSessionRevoke(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val mac = json.optString("mac", "").lowercase().trim()
        val result = NetworkPolicyManager.revokePortalSession(mac)
        AuditLogManager.record(context, "Web", "Portal oturum kes", mac, result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleClientGroup(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val mac = json.optString("mac", "").lowercase().trim()
        val groupId = json.optString("groupId", "").trim().takeIf { it.isNotEmpty() }
        val result = NetworkPolicyManager.setClientGroup(mac, groupId)
        AuditLogManager.record(context, "Web", "Cihaz grubu", "$mac · ${groupId ?: "yok"} · ${result.message}", result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleClientFirewall(out: OutputStream, body: String) {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: run {
            writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz istek."))
            return
        }
        val result = if (json.has("firewall")) {
            val fwObj = json.optJSONObject("firewall") ?: run {
                writeJson(out, 400, JSONObject().put("ok", false).put("error", "Geçersiz firewall verisi."))
                return
            }
            val current = NetworkPolicyManager.read() ?: NetworkPolicyManager.NetworkState()
            val updated = NetworkPolicyManager.parseConfig(JSONObject().put("firewall", fwObj)).firewall
            NetworkPolicyManager.saveFirewall(
                updated.copy(webPanelPort = current.firewall.webPanelPort),
            )
        } else {
            val mac = json.optString("mac", "").lowercase().trim()
            val allowlist = json.optBoolean("allowlist", false)
            NetworkPolicyManager.setClientAllowlist(mac, allowlist)
        }
        AuditLogManager.record(context, "Web", "Güvenlik duvarı", result.message, result.success)
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private suspend fun handleClearAllPolicies(out: OutputStream) {
        val currentScan = refreshScan(force = false)
        val result = PolicyCleanupManager.clearAllPolicies(
            context = context,
            hotspotInterfaceName = currentScan.hotspotInterfaceName,
            nativeLibraryDir = context.applicationInfo.nativeLibraryDir,
            source = "Web",
        )
        cachedTtlState = null
        lastScanAtMs = 0L
        onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 500,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
    }

    private fun handleClearAuditLog(out: OutputStream) {
        AuditLogManager.clear(context)
        onStateMutated()
        writeJson(
            out,
            200,
            JSONObject().put("ok", true).put("message", "Yerel işlem günlüğü temizlendi."),
        )
    }

    private fun parseQueryParam(query: String, name: String): String? {
        if (query.isEmpty()) return null
        return query.split('&').firstNotNullOfOrNull { pair ->
            val key = pair.substringBefore('=')
            if (key == name) pair.substringAfter('=', "") else null
        }
    }

    private suspend fun resolvePreference(mac: String, requested: Int?): Int {
        val states = QuotaManager.readAll()
        val savedLimits = loadSavedRateLimits(context)
        val existing = savedLimits[mac]?.tcPreference ?: states[mac]?.tcPreference
        if (existing != null) return existing
        if (requested != null && requested in 1000..60000) return requested
        val used = (savedLimits.values.mapNotNull { it.tcPreference } + states.values.map { it.tcPreference }).toSet()
        return TcRateLimiter.allocateTcPreference(mac, used)
    }

    private fun loadAsset(path: String): ByteArray? {
        assetCache[path]?.let { return it }
        val bytes = runCatching { context.assets.open(path).use { it.readBytes() } }.getOrNull() ?: return null
        assetCache[path] = bytes
        return bytes
    }

    private fun resolveSession(token: String?): WebSession? {
        if (token.isNullOrBlank()) return null
        val session = sessions[token] ?: return null
        val now = SystemClock.elapsedRealtime()
        if (now - session.lastAccessMs > SESSION_IDLE_TIMEOUT_MS) {
            sessions.remove(token)
            return null
        }
        session.lastAccessMs = now
        return session
    }

    private fun pruneExpiredSessions() {
        val now = SystemClock.elapsedRealtime()
        sessions.entries.removeIf { now - it.value.lastAccessMs > SESSION_IDLE_TIMEOUT_MS }
    }

    private fun isValidCsrf(session: WebSession, token: String?): Boolean {
        if (token.isNullOrBlank() || token.length != session.csrfToken.length) return false
        var diff = 0
        for (i in token.indices) {
            diff = diff or (token[i].code xor session.csrfToken[i].code)
        }
        return diff == 0
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val query: String,
        val headers: Map<String, String>,
        val cookies: Map<String, String>,
        val body: String,
    )

    private fun readHttpRequest(input: BufferedInputStream): HttpRequest? {
        val headerBuf = ByteArrayOutputStream()
        var state = 0
        while (headerBuf.size() < 16_384) {
            val b = input.read()
            if (b == -1) return null
            headerBuf.write(b)
            state = when {
                b == '\r'.code && (state == 0 || state == 2) -> state + 1
                b == '\n'.code && (state == 1 || state == 3) -> state + 1
                else -> 0
            }
            if (state == 4) break
        }
        if (state != 4) return null

        val headerText = headerBuf.toString(StandardCharsets.ISO_8859_1.name())
        val lines = headerText.split("\r\n").filter(String::isNotEmpty)
        val requestParts = lines.firstOrNull()?.split(' ') ?: return null
        if (requestParts.size < 2) return null
        val method = requestParts[0].uppercase()
        val path = requestParts[1].substringBefore('?')
        val query = requestParts[1].substringAfter('?', "")

        val headers = linkedMapOf<String, String>()
        lines.drop(1).forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
        }
        val cookies = linkedMapOf<String, String>()
        headers["cookie"]?.split(';')?.forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                cookies[pair.substring(0, idx).trim()] = pair.substring(idx + 1).trim()
            }
        }

        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 524_288) ?: 0
        val bodyBytes = ByteArray(contentLength)
        var read = 0
        while (read < contentLength) {
            val count = input.read(bodyBytes, read, contentLength - read)
            if (count <= 0) break
            read += count
        }
        val body = String(bodyBytes, 0, read, StandardCharsets.UTF_8)
        return HttpRequest(method, path, query, headers, cookies, body)
    }

    private fun writeJson(
        out: OutputStream,
        code: Int,
        json: JSONObject,
        extraHeaders: List<String> = emptyList(),
    ) {
        val statusText = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            429 -> "Too Many Requests"
            else -> "Error"
        }
        writeResponse(
            out,
            code,
            statusText,
            "application/json; charset=utf-8",
            json.toString().toByteArray(StandardCharsets.UTF_8),
            extraHeaders,
        )
    }

    private fun writeResponse(
        out: OutputStream,
        code: Int,
        status: String,
        contentType: String,
        body: ByteArray,
        extraHeaders: List<String> = emptyList(),
    ) {
        val headerBuilder = StringBuilder()
            .append("HTTP/1.1 ").append(code).append(' ').append(status).append("\r\n")
            .append("Content-Type: ").append(contentType).append("\r\n")
            .append("Content-Length: ").append(body.size).append("\r\n")
            .append("Connection: close\r\n")
            .append("Cache-Control: no-store\r\n")
            .append("X-Content-Type-Options: nosniff\r\n")
            .append("X-Frame-Options: DENY\r\n")
            .append("Content-Security-Policy: default-src 'self' 'unsafe-inline'; img-src 'self' data:\r\n")
        extraHeaders.forEach { headerBuilder.append(it).append("\r\n") }
        headerBuilder.append("\r\n")
        out.write(headerBuilder.toString().toByteArray(StandardCharsets.ISO_8859_1))
        out.write(body)
        out.flush()
    }

    companion object {
        private const val SESSION_IDLE_TIMEOUT_MS = 30 * 60 * 1000L
        private const val CLIENT_SCAN_INTERVAL_MS = 5_000L
        private const val TTL_STATUS_CACHE_MS = 30_000L
        private const val HOTSPOT_INFO_CACHE_MS = 30_000L

        fun findHotspotEndpoint(hotspotInterfaceName: String?): HotspotLanEndpoint? {
            val candidates = if (!hotspotInterfaceName.isNullOrBlank()) {
                listOf(hotspotInterfaceName)
            } else {
                listOf("ap0", "wlan1", "wlan2", "swlan0", "softap0")
            }
            for (name in candidates) {
                val ni = runCatching { NetworkInterface.getByName(name) }.getOrNull() ?: continue
                if (runCatching { !ni.isUp }.getOrDefault(true)) continue
                for (ifAddr in ni.interfaceAddresses) {
                    val addr = ifAddr.address as? Inet4Address ?: continue
                    if (addr.isLoopbackAddress) continue
                    val host = addr.hostAddress ?: continue
                    val prefix = ifAddr.networkPrefixLength.toInt().coerceIn(8, 30)
                    return HotspotLanEndpoint(name, host, prefix)
                }
            }
            return null
        }

        private fun isAllowedLanPeer(remote: InetAddress, hotspotIp: String, prefixLength: Int): Boolean {
            val remoteV4 = remote as? Inet4Address ?: return false
            val localV4 = runCatching { InetAddress.getByName(hotspotIp) as? Inet4Address }.getOrNull() ?: return false
            if (remoteV4.hostAddress == hotspotIp || remoteV4.isLoopbackAddress) return true
            val mask = (-1 shl (32 - prefixLength))
            return (ipv4ToInt(remoteV4) and mask) == (ipv4ToInt(localV4) and mask)
        }

        private fun ipv4ToInt(addr: Inet4Address): Int {
            val b = addr.address
            return ((b[0].toInt() and 0xFF) shl 24) or
                ((b[1].toInt() and 0xFF) shl 16) or
                ((b[2].toInt() and 0xFF) shl 8) or
                (b[3].toInt() and 0xFF)
        }

    }
}
