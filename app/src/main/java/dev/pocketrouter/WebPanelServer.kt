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

            if (request.method == "GET" && (request.path == "/" || request.path == "/index.html")) {
                writeResponse(
                    out,
                    200,
                    "OK",
                    "text/html; charset=utf-8",
                    DASHBOARD_HTML.toByteArray(StandardCharsets.UTF_8),
                )
                return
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
            .put(
                "pocketdErrTail",
                if (currentScan.rootGranted && (currentScan.coreModule?.errBytes ?: 0L) > 0L) {
                    AuditLogManager.readDaemonErrorTail(20)
                } else {
                    ""
                },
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
            .append("Content-Security-Policy: default-src 'self' 'unsafe-inline'\r\n")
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

        private val DASHBOARD_HTML = """
<!doctype html>
<html lang="tr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Pocket Router — Yerel Yönetim</title>
<style>
:root{color-scheme:dark light;--bg:#121318;--card:#1b1b21;--card2:#202027;--card3:#2b2a33;--fg:#e4e1e9;--mut:#c8c5d0;--bd:#47454f;--pri:#adc6ff;--pri-fg:#102f68;--ter:#ecb8ce;--sec-c:#3f4759;--sec-fg:#dbe2f9;--err-c:#93000a;--err-fg:#ffdad6;--ok-c:#005322;--ok-fg:#98f6ac;--warn-c:#5c4200;--warn-fg:#ffdea0;--rad:16px;--rad-xl:24px}
@media(prefers-color-scheme:light){:root{--bg:#fdf8ff;--card:#ffffff;--card2:#f3edf7;--card3:#ece6f0;--fg:#1d1b20;--mut:#49454f;--bd:#cac4d0;--pri:#435e9c;--pri-fg:#ffffff;--ter:#984061;--sec-c:#e0e2ec;--sec-fg:#191c23;--err-c:#ffdad6;--err-fg:#410002;--ok-c:#98f6ac;--ok-fg:#00210a;--warn-c:#ffdea0;--warn-fg:#261a00}}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--fg);font:14px/1.5 system-ui,-apple-system,sans-serif;padding:16px}
.wrap{max-width:860px;margin:0 auto;display:flex;flex-direction:column;gap:16px}
.card{background:var(--card);border:1px solid var(--bd);border-radius:var(--rad-xl);padding:20px;display:flex;flex-direction:column;gap:12px}
.row{display:flex;align-items:center;gap:10px;flex-wrap:wrap}.between{justify-content:space-between}.grow{flex:1;min-width:130px}
h1{font-size:22px;font-weight:700;margin:0;color:var(--fg)}h2{font-size:16px;font-weight:600;margin:0;color:var(--fg)}h3{font-size:15px;font-weight:600;margin:0;color:var(--fg)}
.mut{color:var(--mut);font-size:13px}.sm{font-size:12px}
.pill{padding:4px 11px;border-radius:999px;font-size:12px;font-weight:600;background:var(--sec-c);color:var(--sec-fg);display:inline-flex;align-items:center;gap:4px}
.pill.ok{background:var(--ok-c);color:var(--ok-fg)}.pill.err{background:var(--err-c);color:var(--err-fg)}.pill.warn{background:var(--warn-c);color:var(--warn-fg)}
button,a.btn{border:0;border-radius:999px;padding:9px 16px;font:600 13px inherit;cursor:pointer;background:var(--pri);color:var(--pri-fg);transition:opacity .15s;text-decoration:none;display:inline-flex;align-items:center;justify-content:center;gap:6px}
button.tonal,a.btn.tonal{background:var(--sec-c);color:var(--sec-fg)}button.danger{background:var(--err-c);color:var(--err-fg)}
button.sm-btn{padding:6px 12px;font-size:12px}
button.chip{background:var(--card2);color:var(--fg);border:1px solid var(--bd);padding:6px 12px;font-size:12px}
button.chip.active{background:var(--pri);color:var(--pri-fg);border-color:transparent}
button:disabled{opacity:.4;cursor:not-allowed}
input,select,textarea{width:100%;padding:9px 12px;border-radius:12px;border:1px solid var(--bd);background:var(--card2);color:var(--fg);font:14px inherit}
input[type=checkbox]{width:auto;transform:scale(1.1)}
label.chk{display:inline-flex;align-items:center;gap:8px;cursor:pointer;font-size:13px}
.tabs{display:flex;gap:8px;flex-wrap:wrap;background:var(--card);border:1px solid var(--bd);border-radius:999px;padding:6px}
.tabs button{flex:1;min-width:120px;background:transparent;color:var(--mut);padding:9px 12px;font-size:13px}
.tabs button.active{background:var(--sec-c);color:var(--sec-fg)}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(160px,1fr));gap:12px}
.stat{background:var(--card2);border-radius:var(--rad);padding:14px;display:flex;flex-direction:column;gap:4px}
.bar{height:7px;background:var(--card3);border-radius:999px;overflow:hidden;margin:4px 0}
.bar>i{display:block;height:100%;background:var(--pri)}.bar.over>i{background:var(--err-fg)}.bar.up>i{background:var(--ter)}
.client-item{background:var(--card2);border-radius:var(--rad);padding:16px;display:flex;flex-direction:column;gap:12px}
.chart-wrap{background:var(--card2);border-radius:var(--rad);padding:14px;display:flex;flex-direction:column;gap:12px}
.chart-bars{display:flex;align-items:flex-end;gap:3px;height:150px;padding:4px 0 0;border-bottom:1px solid var(--bd)}
.chart-col{flex:1;min-width:6px;height:100%;display:flex;flex-direction:column;justify-content:flex-end;cursor:pointer;border-radius:4px 4px 0 0;padding:0 1px;transition:background .12s}
.chart-col:hover{background:rgba(173,198,255,.12)}.chart-col.sel{background:rgba(173,198,255,.22)}
.seg-dl{background:var(--pri);width:100%;min-height:0}.seg-ul{background:var(--ter);width:100%;border-radius:3px 3px 0 0;min-height:0}
.dot{display:inline-block;width:10px;height:10px;border-radius:3px}.dot.dl{background:var(--pri)}.dot.ul{background:var(--ter)}
.toast{position:fixed;bottom:20px;left:50%;transform:translateX(-50%);background:var(--card3);border:1px solid var(--bd);padding:10px 20px;border-radius:999px;font-size:13px;display:none;z-index:200;box-shadow:0 8px 24px rgba(0,0,0,.35)}
.toast.err{background:var(--err-c);color:var(--err-fg);border-color:transparent}.toast.ok{background:var(--ok-c);color:var(--ok-fg);border-color:transparent}
.modal-overlay{position:fixed;top:0;left:0;right:0;bottom:0;background:rgba(0,0,0,.65);backdrop-filter:blur(4px);display:flex;align-items:center;justify-content:center;padding:16px;z-index:100}
.modal-card{background:var(--card);border:1px solid var(--bd);border-radius:var(--rad-xl);padding:22px;max-width:560px;width:100%;max-height:90vh;overflow-y:auto;display:flex;flex-direction:column;gap:14px;box-shadow:0 12px 36px rgba(0,0,0,.4)}
.modal-header{display:flex;align-items:center;justify-content:space-between;border-bottom:1px solid var(--bd);padding-bottom:12px}
.close-btn{background:transparent;color:var(--mut);font-size:22px;padding:2px 8px;border-radius:8px;line-height:1;border:0;cursor:pointer}
.close-btn:hover{background:var(--card3);color:var(--fg)}
.modal-sec{border-top:1px solid var(--bd);padding-top:12px;display:flex;flex-direction:column;gap:8px}
.modal-sec-title{font-size:12px;font-weight:700;color:var(--mut);text-transform:uppercase;letter-spacing:0.4px}
.day-row{display:flex;gap:6px;flex-wrap:wrap}
.day-lbl{display:inline-flex;align-items:center;gap:4px;background:var(--card2);border:1px solid var(--bd);border-radius:10px;padding:4px 8px;font-size:12px;cursor:pointer}
.divider{height:1px;background:var(--bd);width:100%}
.hr-row{display:flex;flex-direction:column;gap:4px}
</style>
</head>
<body>
<div class="wrap" id="app"><div class="card">Yükleniyor…</div></div>
<div class="toast" id="toast"></div>
<script>
const S={auth:null,csrf:null,data:null,timer:null,manageMac:null,tab:'overview',chartMode:'hourly',chartIdx:null,speedUnit:localStorage.getItem('pr_speed_unit')==='mbs'?'mbs':'mbps',clientQuery:'',clientFilter:'all',netCat:'all',toolRes:null,toolHost:'1.1.1.1',toolMac:'',toolBusy:false,ctData:null,ctProto:'all',ctMac:'',ctQuery:'',ctBusy:false,ctModalMac:null,ctModalData:null,dnsLog:null,dnsLogBusy:false,alertsData:null,alertsBusy:false};
async function loadAlerts(){
  S.alertsBusy=true;render();
  try{S.alertsData=await api('/api/alerts');}catch(e){S.alertsData={ok:false,entries:[],error:e.message};toast(e.message,true);}finally{S.alertsBusy=false;render();}
}
async function clearAlerts(){
  try{const r=await api('/api/alerts/clear',{});toast(r.message||'Temizlendi');await loadAlerts();}catch(e){toast(e.message,true);}
}
async function testWebhook(){
  const url=(g('al_url')?.value||'').trim();
  try{const r=await api('/api/alerts/test',{webhookUrl:url});toast(r.message||'Gönderildi');}catch(e){toast(e.message,true);}
}
function saveAlerts(){
  act('/api/network',{
    alerts:{
      enabled:g('al_en').checked,
      webhookUrl:g('al_url').value.trim(),
      notifyQuota80:g('al_q80').checked,
      notifyQuota100:g('al_q100').checked,
      notifyUnknownClient:g('al_unk').checked,
      notifyWanFailover:g('al_wan').checked
    }
  },'Bildirim ayarları kaydedildi');
}
async function loadDnsLog(){
  S.dnsLogBusy=true;render();
  try{S.dnsLog=await api('/api/dns/queries');}catch(e){S.dnsLog={ok:false,entries:[],error:e.message};toast(e.message,true);}finally{S.dnsLogBusy=false;render();}
}
async function clearDnsLog(){
  try{const r=await api('/api/dns/queries/clear',{});toast(r.message||'Temizlendi');await loadDnsLog();}catch(e){toast(e.message,true);}
}
function parseDomainLines(raw){
  return String(raw||'').split(/[,;\s\n]+/).map(x=>x.trim().toLowerCase().replace(/^\*\./,'').replace(/^\.+|\.+$/g,'')).filter(Boolean);
}
function parseLocalRecordLines(raw){
  return String(raw||'').split('\n').map(l=>l.trim()).filter(Boolean).map(l=>{const p=l.split(/[\s=]+/);return p.length>=2?{domain:p[0].toLowerCase(),ipv4:p[1]}:null;}).filter(Boolean);
}
async function loadConntrack(mac){
  S.ctBusy=true;
  if(mac!==undefined)S.ctMac=mac;
  const q=S.ctMac?'?mac='+encodeURIComponent(S.ctMac):'';
  try{S.ctData=await api('/api/conntrack'+q);}catch(e){S.ctData={ok:false,entries:[],error:e.message};toast(e.message,true);}finally{S.ctBusy=false;render();}
}
async function loadModalConntrack(mac){
  S.ctModalMac=mac;
  try{S.ctModalData=await api('/api/conntrack?mac='+encodeURIComponent(mac));}catch(e){S.ctModalData={ok:false,entries:[],error:e.message};toast(e.message,true);}
  render();
}
async function killConntrack(proto,srcIp,srcPort,dstIp,dstPort,modalMac){
  try{
    const r=await api('/api/conntrack/kill',{protocol:proto,srcIp,srcPort,dstIp,dstPort});
    toast(r.message||'Bağlantı sonlandırıldı');
    if(modalMac)await loadModalConntrack(modalMac);else await loadConntrack();
  }catch(e){toast(e.message,true);}
}
function speedLabel(){return S.speedUnit==='mbs'?'MB/s':'Mbit/s'}
function fromMbps(m){const n=+m||0;if(n<=0)return'0';if(S.speedUnit==='mbs')return(n/8).toFixed(2).replace(/\.?0+$/,'');return String(Math.round(n))}
function toMbps(v,minV){const s=String(v??'').trim().replace(',','.');if(!s)return 0;const n=parseFloat(s);if(!isFinite(n)||n<0)return minV||0;if(S.speedUnit==='mbs'){if(n===0)return minV||0;return Math.min(1000,Math.max(minV||1,Math.round(n*8)))}return Math.min(1000,Math.max(minV||0,Math.round(n)))}
function setSpeedUnit(u){
  if(S.speedUnit===u)return;
  const gDl=g('gp_dl'),gUl=g('gp_ul'),gTh=g('gp_thr'),mDl=g('m_dl'),mUl=g('m_ul');
  const vGDl=gDl?toMbps(gDl.value,0):null,vGUl=gUl?toMbps(gUl.value,0):null,vGTh=gTh?toMbps(gTh.value,1):null;
  const vMDl=mDl&&mDl.value!==''?toMbps(mDl.value,0):null,vMUl=mUl&&mUl.value!==''?toMbps(mUl.value,0):null;
  S.speedUnit=u;try{localStorage.setItem('pr_speed_unit',u)}catch(_){}
  render();
  if(vGDl!==null&&g('gp_dl'))g('gp_dl').value=fromMbps(vGDl);
  if(vGUl!==null&&g('gp_ul'))g('gp_ul').value=fromMbps(vGUl);
  if(vGTh!==null&&g('gp_thr'))g('gp_thr').value=fromMbps(vGTh);
  if(vMDl!==null&&g('m_dl'))g('m_dl').value=fromMbps(vMDl);
  if(vMUl!==null&&g('m_ul'))g('m_ul').value=fromMbps(vMUl);
}
async function runNetTool(kind){
  const host=(g('tl_host')?.value||S.toolHost||'').trim();
  S.toolHost=host;
  if(!host){toast('Önce hedef gir',true);return}
  S.toolBusy=true;S.toolRes={ok:true,title:kind.toUpperCase(),message:'Çalışıyor…',output:'',durationMs:0};render();
  try{
    const r=await api('/api/tools/'+kind,{host});
    S.toolRes=r;
  }catch(e){
    S.toolRes={ok:false,title:kind.toUpperCase(),message:e.message||'Hata',output:'',durationMs:0};
    toast(e.message,true);
  }finally{
    S.toolBusy=false;render();
  }
}
async function sendWol(mac){
  const target=(mac||g('tl_mac')?.value||S.toolMac||'').trim().toLowerCase();
  if(!target){toast('Geçerli MAC adresi gir',true);return}
  S.toolMac=target;
  try{
    const r=await api('/api/tools/wol',{mac:target});
    if(!mac){S.toolRes=r;render()}
    toast(r.message);
  }catch(e){
    if(!mac){S.toolRes={ok:false,title:'Wake-on-LAN',message:e.message,output:'',durationMs:0};render()}
    toast(e.message,true);
  }
}
function esc(v){return String(v??'').replace(/[&<>"']/g,m=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[m]))}
function fmtB(b){const n=b||0;if(n<1024)return n+' B';if(n<1048576)return(n/1024).toFixed(1)+' KB';const m=n/1048576;return m>=1024?(m/1024).toFixed(2)+' GB':m.toFixed(1)+' MB'}
function fmtS(b){if(!b||b<=0)return'0 B/s';if(b<1024)return b+' B/s';if(b<1048576)return(b/1024).toFixed(1)+' KB/s';return(b/1048576).toFixed(2)+' MB/s'}
function toast(msg,isErr){const t=document.getElementById('toast');t.textContent=msg;t.className='toast '+(isErr?'err':'ok');t.style.display='block';clearTimeout(t._id);t._id=setTimeout(()=>t.style.display='none',3500)}
function setTab(t){S.tab=t;render()}
function setNetCat(cat){S.netCat=cat;render()}
function setClientFilter(f){S.clientFilter=f;render()}
function setClientQuery(q){
  S.clientQuery=q;
  const wrap=g('client_list_wrap');
  if(wrap&&S.data){wrap.innerHTML=renderClientCards(S.data.clients||[]);}
}
function clientMatchesFilter(c){
  const q=(S.clientQuery||'').trim().toLowerCase();
  const isBlocked=!!c.blocked||!!c.isTimedBlocked||c.activeReason==='schedule_block'||c.activeReason==='group_schedule_block'||(c.quota&&c.quota.exhausted&&c.quota.action==='block');
  const isLimited=!!c.rateLimit||!!c.quota||!!(c.rules&&c.rules.schedule&&c.rules.schedule.enabled);
  const fOk=S.clientFilter==='all'||(S.clientFilter==='online'&&c.presenceKnown!==false&&c.isOnline)||(S.clientFilter==='blocked'&&isBlocked)||(S.clientFilter==='limited'&&isLimited);
  if(!fOk)return false;
  if(!q)return true;
  return (c.displayName||'').toLowerCase().includes(q)||(c.address||'').toLowerCase().includes(q)||(c.mac||'').toLowerCase().includes(q);
}
function renderClientCards(clients){
  const policyLabels={applied:'Kurallar uygulandı',syncing:'Kurallar uygulanıyor',waiting:'Hotspot arayüzü bekleniyor',failed:'Kurallar uygulanamadı',disabled:'Politika kapalı',unknown:'Uygulama durumu henüz raporlanmadı'};
  const filtered=clients.filter(clientMatchesFilter);
  if(!filtered.length){
    return `<div class="mut" style="padding:16px;text-align:center">Arama veya filtreye uyan cihaz bulunamadı.</div>`;
  }
  return filtered.map(c=>{
    const q=c.quota;const rl=c.rateLimit;const st=clientStatusInfo(c);
    const pct=q?Math.min(100,Math.round((q.periodUsedBytes/q.quotaBytes)*100)):0;
    const customPhase=q&&q.period==='custom'?({pending:'henüz başlamadı',active:'aktif',expired:'süresi doldu'}[q.periodKey.split(':').pop()]||'durum bilinmiyor'):'';
    const periodText=q&&q.period==='custom'?`${'$'}{q.periodStartDate} - ${'$'}{q.periodEndDate} · ${'$'}{customPhase}`:(q?.periodKey||'');
    const effSpeed=(c.effectiveDownMbps>0||c.effectiveUpMbps>0)?`Etkin: ↓ ${'$'}{c.effectiveDownMbps||'∞'} · ↑ ${'$'}{c.effectiveUpMbps||'∞'} Mbit/s`:'';
    const timedUntil=c.isTimedBlocked&&c.rules?.blockUntilEpoch?new Date(c.rules.blockUntilEpoch*1000).toLocaleTimeString():'';
    return `<div class="client-item">
      <div class="row between">
        <div class="grow">
          <h3>${'$'}{esc(c.displayName)}</h3>
          <div class="mut sm">${'$'}{esc(c.address)} · ${'$'}{esc(c.mac)}</div>
          ${'$'}{c.presenceKnown!==false&&!c.isOnline&&c.lastSeenAtMillis?`<div class="mut sm">Son görülme: ${'$'}{esc(new Date(c.lastSeenAtMillis).toLocaleString())}</div>`:''}
          ${'$'}{c.wifiStation&&c.wifiStation.summary?`<div class="mut sm">Wi-Fi: ${'$'}{esc(c.wifiStation.summary)}</div>`:''}
        </div>
        <div class="row">
          <span class="pill ${'$'}{st.cls}">${'$'}{st.label}${'$'}{timedUntil?' ('+esc(timedUntil)+')':''}</span>
          ${'$'}{c.qosPriority==='high'?`<span class="pill ok">Yüksek öncelik</span>`:(c.qosPriority==='low'?`<span class="pill warn">Düşük öncelik</span>`:'')}
          ${'$'}{c.groupName?`<span class="pill">${'$'}{esc(c.groupName)}</span>`:''}
          ${'$'}{c.inAllowlist?`<span class="pill warn">Allowlist</span>`:''}
          ${'$'}{c.vpnAction==='vpn'?`<span class="pill ok">VPN</span>`:(c.vpnAction==='bypass'?`<span class="pill">VPN Muaf</span>`:'')}
          <button class="${'$'}{c.blocked?'':'danger'} sm-btn" onclick="act('/api/client/block',{mac:'${'$'}{esc(c.mac)}',address:'${'$'}{esc(c.address)}',blocked:${'$'}{!c.blocked},tcPreference:${'$'}{c.tcPreference}})">${'$'}{c.blocked?'Erişimi Aç':'İnterneti Kes'}</button>
          <button class="danger sm-btn" onclick="act('/api/clients/kick',{mac:'${'$'}{esc(c.mac)}',durationSeconds:60},'Wi-Fi bağlantısı kesildi (60 sn koruma)')">Wi-Fi At (60 sn)</button>
          <button class="tonal sm-btn" onclick="openManage('${'$'}{esc(c.mac)}')">Cihazı Yönet</button>
        </div>
      </div>
      <div class="grid">
        <div class="stat"><div class="mut">Anlık Hız</div><strong>↓ ${'$'}{fmtS(c.downloadSpeedBps)} · ↑ ${'$'}{fmtS(c.uploadSpeedBps)}</strong></div>
        <div class="stat"><div class="mut">Toplam Kullanım</div><strong>${'$'}{fmtB(c.lifetimeUsedBytes)}</strong><div class="mut sm">↓ ${'$'}{fmtB(c.downloadBytes)} · ↑ ${'$'}{fmtB(c.uploadBytes)}</div></div>
        ${'$'}{rl||effSpeed?`<div class="stat"><div class="mut">Hız Sınırı</div><strong>${'$'}{rl?`↓ ${'$'}{rl.downloadMbps} · ↑ ${'$'}{rl.uploadMbps} Mbit/s`:'Sınırsız'}</strong>${'$'}{effSpeed?`<div class="mut sm">${'$'}{esc(effSpeed)}</div>`:''}</div>`:''}
      </div>
      <div class="mut sm">${'$'}{esc(policyLabels[c.policyApplyStatus]||policyLabels.unknown)}${'$'}{c.policyLastSyncAtMillis?' · Son kontrol '+esc(new Date(c.policyLastSyncAtMillis).toLocaleTimeString()):''}${'$'}{c.dnsOverride&&c.dnsOverride.mode!=='inherit'?' · DNS: '+esc(c.dnsOverride.mode==='bypass'?'Muaf':c.dnsOverride.server):''}${'$'}{c.rules?.schedule?.enabled?' · Planlı: '+esc(c.rules.schedule.startTime+'-'+c.rules.schedule.endTime):''}</div>
      ${'$'}{c.policyLastError?`<div class="mut sm" style="color:var(--err-fg)">${'$'}{esc(c.policyLastError)}</div>`:''}
      ${'$'}{q?`<div>
        <div class="row between sm"><strong>${'$'}{esc(q.periodLabel)} Kota (${'$'}{esc(periodText)})</strong><span class="mut">${'$'}{fmtB(q.periodUsedBytes)} / ${'$'}{fmtB(q.quotaBytes)}</span></div>
        <div class="bar ${'$'}{q.exhausted?'over':''}"><i style="width:${'$'}{pct}%"></i></div>
      </div>`:''}
    </div>`;
  }).join('');
}
function setChartMode(m){S.chartMode=m;S.chartIdx=null;render()}
function selectChartIdx(i){S.chartIdx=i;render()}
function openManage(mac){S.manageMac=mac;render()}
function closeManage(){S.manageMac=null;render()}
function g(id){return document.getElementById(id)}
async function api(url,body){
  const opt=body===undefined?{credentials:'same-origin'}:{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json','X-CSRF-Token':S.csrf||''},body:JSON.stringify(body)};
  const r=await fetch(url,opt);
  const text=await r.text();
  let j={};
  try{j=JSON.parse(text);}catch(_){}
  if(r.status===401&&url!=='/api/login'){S.auth={authenticated:false,passwordConfigured:true};S.data=null;stopPoll();render();throw new Error(j.error||'Oturum sona erdi');}
  if(!r.ok||j.ok===false)throw new Error(j.error||j.message||'İşlem başarısız');
  return j;
}
function stopPoll(){if(S.timer){clearInterval(S.timer);S.timer=null}}
function startPoll(){stopPoll();S.timer=setInterval(()=>{if(S.tab!=='network'&&S.tab!=='system'&&!document.querySelector('input:focus,select:focus,textarea:focus,.modal-overlay'))refresh(false)},2000)}
async function init(){
  try{
    const a=await api('/api/auth');
    S.auth=a;S.csrf=a.csrfToken||null;
    if(a.authenticated){await refresh(false);startPoll()}else render();
  }catch(e){
    S.auth={authenticated:false,passwordConfigured:true};
    render();
    toast(e.message||'Bağlantı kurulamadı',true);
  }
}
async function refresh(scan){
  try{S.data=await api(scan?'/api/scan':'/api/state',scan?{}:undefined);render()}catch(e){if(scan)toast(e.message,true)}
}
async function login(e){
  e.preventDefault();
  const pw=g('pw').value;
  try{
    const r=await api('/api/login',{password:pw});
    S.csrf=r.csrfToken;S.auth.authenticated=true;
    await refresh(false);startPoll();
  }catch(err){toast(err.message,true)}
}
async function logout(){try{await api('/api/logout',{});}catch(_){}S.auth={authenticated:false,passwordConfigured:true};S.data=null;stopPoll();render()}
async function act(url,body,okMsg){try{const r=await api(url,body);toast(r.message||okMsg||'Güncellendi');await refresh(false);return r}catch(e){toast(e.message,true);return null}}
function saveGlobal(){
  const enabled=g('gp_en').checked;
  const period=g('gp_per').value;
  const action=g('gp_act').value;
  const startDate=g('gp_start').value;
  const endDate=g('gp_end').value;
  if(enabled&&period==='custom'&&(!startDate||!endDate||startDate>endDate)){toast('Tarih aralığını kontrol et',true);return}
  act('/api/global',{
    enabled,
    amount:+g('gp_amt').value||0,
    unit:g('gp_unit').value,
    period,
    action,
    startDate,
    endDate,
    downMbps:toMbps(g('gp_dl').value,0),
    upMbps:toMbps(g('gp_ul').value,0),
    throttleMbps:toMbps(g('gp_thr').value,1)
  },'Ortak politika kaydedildi');
}
function saveNetwork(){
  act('/api/network',{
    dns:{
      enabled:g('dns_en').checked,
      server:g('dns_srv').value.trim(),
      enforce:g('dns_enf').checked,
      filter:{
        enabled:g('df_en')?g('df_en').checked:false,
        upstreamMode:g('df_mode')?g('df_mode').value:'udp',
        upstreamUrl:g('df_url')?g('df_url').value.trim():'',
        categories:[...document.querySelectorAll('.df_cat:checked')].map(el=>el.value),
        customBlock:parseDomainLines(g('df_blk')?.value),
        customAllow:parseDomainLines(g('df_alw')?.value),
        localRecords:parseLocalRecordLines(g('df_loc')?.value),
        autoRouterLan:g('df_lan')?g('df_lan').checked:true
      }
    },
    firewall:{
      clientIsolation:g('fw_iso').checked,
      blockRouterAccess:g('fw_rtr').checked,
      blockIpv6:g('fw_v6').checked,
      allowWebPanel:g('fw_web').checked,
      blockedPorts:g('fw_ports').value.trim(),
      allowlistMode:g('fw_alw')?g('fw_alw').checked:false,
      synFloodProtection:g('fw_syn')?g('fw_syn').checked:false,
      synRatePerSec:g('fw_syn_r')?+g('fw_syn_r').value||25:25,
      synBurst:g('fw_syn_b')?+g('fw_syn_b').value||50:50
    },
    qos:{
      enabled:g('qos_en').checked,
      profile:g('qos_prof').value,
      fairQueue:g('qos_fq').checked,
      shaperMode:g('qos_shaper')?g('qos_shaper').value:'auto',
      totalDownMbps:g('qos_td')?+g('qos_td').value||0:0,
      totalUpMbps:g('qos_tu')?+g('qos_tu').value||0:0,
      minGuaranteePct:g('qos_mp')?+g('qos_mp').value||40:40
    },
    vpn:{
      enabled:g('vpn_en').checked,
      interface:g('vpn_if').value,
      mode:g('vpn_mode').value,
      killSwitch:g('vpn_ks').checked
    },
    wan:{
      mode:g('wan_mode').value,
      interface:g('wan_if').value,
      fallbackToAuto:g('wan_fb').checked,
      failoverEnabled:g('wan_fo')?g('wan_fo').checked:false,
      backupMode:g('wan_bk')?g('wan_bk').value:'cellular',
      watchdogHost:g('wan_wh')?g('wan_wh').value.trim():'1.1.1.1',
      checkIntervalSec:g('wan_ci')?+g('wan_ci').value||15:15,
      failThreshold:g('wan_ft')?+g('wan_ft').value||3:3
    }
  },'Ağ politikası kaydedildi');
}
function setDnsPreset(ip){const el=g('dns_srv');if(el)el.value=ip}
async function testDns(){
  const srv=(g('dns_srv')?.value||'').trim();
  if(!srv){toast('Önce DNS sunucusu gir',true);return}
  const out=g('dns_test_out');if(out)out.textContent='Test ediliyor…';
  try{
    const r=await api('/api/dns/test',{server:srv});
    if(out){out.textContent=r.message;out.style.color='var(--ok-fg)'}
    toast(r.message);
  }catch(e){
    if(out){out.textContent=e.message;out.style.color='var(--err-fg)'}
    toast(e.message,true);
  }
}
function saveClientQuota(mac,addr,pref){
  const p=g('m_qp').value,s=g('m_qstart').value,e=g('m_qend').value,a=g('m_qa').value;
  if(p==='custom'&&(!s||!e||s>e)){toast('Tarih aralığını kontrol et',true);return}
  act('/api/client/quota',{
    op:'set',mac,address:addr,tcPreference:pref,
    period:p,periodStartDate:s,periodEndDate:e,action:a,
    amount:+g('m_qm').value||0,unit:g('m_qu').value,
    throttleMbps:+g('m_qthr').value||1
  },'Kota kaydedildi');
}
function saveClientSchedule(mac,addr,pref){
  const days=[...document.querySelectorAll('.m_day:checked')].map(el=>el.value).join('');
  act('/api/client/schedule',{
    mac,address:addr,tcPreference:pref,
    enabled:g('m_sc_en').checked,
    mode:g('m_sc_mode').value,
    startTime:g('m_sc_start').value,
    endTime:g('m_sc_end').value,
    days,
    throttleMbps:+g('m_sc_thr').value||1
  },'Zaman planı kaydedildi');
}
function saveClientDns(mac){
  act('/api/client/dns',{
    mac,
    mode:g('m_dns_m').value,
    server:g('m_dns_s').value.trim()
  },'Cihaz DNS kaydedildi');
}
function saveClientQos(mac){
  act('/api/client/qos',{
    mac,
    priority:g('m_qos_p').value
  },'Cihaz QoS önceliği kaydedildi');
}
function saveClientVpn(mac){
  act('/api/client/vpn',{
    mac,
    action:g('m_vpn_a').value
  },'Cihaz VPN politikası kaydedildi');
}
function saveClientGroup(mac){
  act('/api/client/group',{
    mac,
    groupId:g('m_grp_id').value
  },'Cihaz grubu güncellendi');
}
function toggleClientAllowlist(mac,checked){
  act('/api/client/firewall',{
    mac,
    allowlist:checked
  },checked?'Cihaz allowlist moduna alındı':'Cihaz allowlist modundan çıkarıldı');
}
function addFwRule(){
  const fw=S.data?.network?.firewall||{};
  const list=[...(fw.rules||[])];
  const proto=g('fwr_proto').value;
  const port=(g('fwr_port')?.value||'').trim();
  const dest=(g('fwr_dest')?.value||'').trim();
  const mac=g('fwr_mac').value;
  if(!mac&&!dest&&!port&&proto==='any'){toast('En az bir seçici (cihaz, IP/CIDR, port veya protokol) gir',true);return}
  list.push({enabled:true,name:g('fwr_name').value.trim(),mac,action:g('fwr_act').value,protocol:proto,dest,port:(proto==='tcp'||proto==='udp'||proto==='both')?port:''});
  act('/api/client/firewall',{firewall:{...fw,rules:list}},'Güvenlik duvarı kuralı eklendi');
}
function toggleFwRule(idx){
  const fw=S.data?.network?.firewall||{};
  const list=[...(fw.rules||[])].map((r,i)=>i===idx?{...r,enabled:!r.enabled}:r);
  act('/api/client/firewall',{firewall:{...fw,rules:list}},'Kural güncellendi');
}
function removeFwRule(idx){
  const fw=S.data?.network?.firewall||{};
  const list=[...(fw.rules||[])].filter((_,i)=>i!==idx);
  act('/api/client/firewall',{firewall:{...fw,rules:list}},'Kural silindi');
}
function addGroupTemplate(kind){
  const list=[...(S.data?.network?.groups||[])];
  const tpls={
    cocuklar:{id:'cocuklar',name:'Çocuklar',members:[],downMbps:5,upMbps:2,schedule:{enabled:true,mode:'block',startTime:'22:00',endTime:'07:00',days:'1234567',throttleMbps:1},dnsMode:'custom',dnsServer:'1.1.1.3',qosPriority:'low'},
    misafirler:{id:'misafirler',name:'Misafirler',members:[],downMbps:10,upMbps:5,schedule:{enabled:false,mode:'block',startTime:'22:00',endTime:'07:00',days:'1234567',throttleMbps:1},dnsMode:'inherit',dnsServer:'',qosPriority:'low'},
    is:{id:'is',name:'İş',members:[],downMbps:0,upMbps:0,schedule:{enabled:false,mode:'block',startTime:'22:00',endTime:'07:00',days:'1234567',throttleMbps:1},dnsMode:'custom',dnsServer:'1.1.1.1',qosPriority:'high'}
  };
  const tpl=tpls[kind];
  if(!tpl)return;
  if(list.some(x=>x.id===tpl.id)){toast(tpl.name+' grubu zaten mevcut',true);return}
  list.push(tpl);
  act('/api/network/groups',{groups:list},tpl.name+' grubu eklendi');
}
function addCustomGroup(){
  const name=(g('grp_name')?.value||'').trim();
  if(!name){toast('Grup adı gerekli',true);return}
  const id=name.toLowerCase().replace(/ç/g,'c').replace(/ğ/g,'g').replace(/ı/g,'i').replace(/ö/g,'o').replace(/ş/g,'s').replace(/ü/g,'u').replace(/[^a-z0-9_-]+/g,'-').replace(/^-+|-+$/g,'').slice(0,32)||('grup-'+(Date.now()%10000));
  const members=[...document.querySelectorAll('.grp_m:checked')].map(el=>el.value);
  const dnsMode=g('grp_dns_m').value;
  const dnsServer=(g('grp_dns_s')?.value||'').trim();
  const list=[...(S.data?.network?.groups||[])].map(gr=>({...gr,members:(gr.members||[]).filter(m=>!members.includes(m))})).filter(gr=>gr.id!==id);
  list.push({
    id,name,members,
    downMbps:+g('grp_down').value||0,
    upMbps:+g('grp_up').value||0,
    schedule:{enabled:g('grp_sc_en').checked,mode:g('grp_sc_m').value,startTime:g('grp_sc_s').value||'22:00',endTime:g('grp_sc_e').value||'07:00',days:'1234567',throttleMbps:1},
    dnsMode,dnsServer:dnsMode==='custom'?dnsServer:'',
    qosPriority:g('grp_qos').value
  });
  act('/api/network/groups',{groups:list},name+' grubu kaydedildi');
}
function removeGroup(id){
  const list=[...(S.data?.network?.groups||[])].filter(gr=>gr.id!==id);
  act('/api/network/groups',{groups:list},'Grup silindi');
}
function addPortForward(){
  const list=[...(S.data?.network?.portForwards||[])];
  const ext=+g('pf_ext').value||0;
  const tgt=+g('pf_tgt').value||ext;
  const targetMac=g('pf_mac').value;
  const targetIp=g('pf_ip').value.trim();
  if(!ext||(!targetMac&&!targetIp)){toast('Dış port ve hedef MAC veya IP gerekli',true);return}
  list.push({enabled:true,name:g('pf_name').value.trim(),protocol:g('pf_proto').value,externalPort:ext,targetMac,targetIp,targetPort:tgt,sourceInterface:g('pf_src').value.trim()});
  act('/api/network/port-forwards',{rules:list},'Port yönlendirme eklendi');
}
function togglePortForward(idx){
  const list=[...(S.data?.network?.portForwards||[])].map((r,i)=>i===idx?{...r,enabled:!r.enabled}:r);
  act('/api/network/port-forwards',{rules:list},'Kural güncellendi');
}
function removePortForward(idx){
  const list=[...(S.data?.network?.portForwards||[])].filter((_,i)=>i!==idx);
  act('/api/network/port-forwards',{rules:list},'Kural silindi');
}
function saveDhcp(){
  const cur=S.data?.network?.dhcp||{};
  act('/api/network/dhcp',{
    dhcp:{
      enabled:g('dh_en').checked,
      mode:g('dh_mode').value,
      customSubnet:g('dh_sub').value.trim(),
      poolStart:g('dh_ps').value.trim(),
      poolEnd:g('dh_pe').value.trim(),
      leaseSeconds:+g('dh_ls').value||3600,
      dnsServer:g('dh_dns').value.trim(),
      reservations:cur.reservations||[]
    }
  },'DHCP ayarları kaydedildi');
}
function addDhcpRes(){
  const cur=S.data?.network?.dhcp||{enabled:false,mode:'reservations',reservations:[]};
  const mac=(g('dh_rmac').value||'').trim().toLowerCase();
  const ipv4=(g('dh_rip').value||'').trim();
  const hostname=(g('dh_rhost').value||'').trim();
  if(!mac||!ipv4){toast('MAC ve sabit IPv4 gerekli',true);return}
  const list=[...(cur.reservations||[])].filter(r=>r.mac!==mac&&r.ipv4!==ipv4);
  list.push({mac,ipv4,hostname});
  act('/api/network/dhcp',{dhcp:{...cur,reservations:list}},'DHCP rezervasyonu eklendi');
}
function removeDhcpRes(idx){
  const cur=S.data?.network?.dhcp||{};
  const list=[...(cur.reservations||[])].filter((_,i)=>i!==idx);
  act('/api/network/dhcp',{dhcp:{...cur,reservations:list}},'Rezervasyon silindi');
}
function importWgConf(){
  const confText=(g('wg_conf').value||'').trim();
  if(!confText){toast('.conf içeriğini yapıştır',true);return}
  act('/api/network/wireguard',{confText,autoRouteHotspot:g('wg_auto').checked},'WireGuard .conf içe aktarıldı');
}
function toggleWg(enabled){
  const cur=S.data?.network?.wireguard||{};
  act('/api/network/wireguard',{wireguard:{...cur,enabled,role:g('wg_role').value,address:g('wg_addr').value.trim(),listenPort:+g('wg_port').value||51820,autoRouteHotspot:g('wg_auto').checked},keepPrivateKey:true},enabled?'WireGuard kaydedildi':'WireGuard kapatıldı');
}
async function wgKeygenServer(){
  try{
    const r=await fetch('/api/vpn/wg/keygen',{method:'POST',headers:{'Content-Type':'application/json'},body:'{}'});
    const d=await r.json();
    if(!d.ok){toast(d.error||'Anahtar üretilemedi',true);return}
    const cur=S.data?.network?.wireguard||{};
    act('/api/network/wireguard',{wireguard:{...cur,enabled:true,role:'server',privateKey:d.privateKey,address:g('wg_addr').value.trim()||'10.66.0.1/24',listenPort:+g('wg_port').value||51820},keepPrivateKey:false},'Sunucu anahtar çifti üretildi');
  }catch(e){toast('Hata: '+e.message,true)}
}
async function addWgPeer(){
  const name=(g('wg_pname').value||'').trim()||'İstemci';
  const ip=(g('wg_pip').value||'').trim()||'10.66.0.2/32';
  const ep=(g('wg_ep').value||'').trim()||('<TELEFON_IP>:'+(+g('wg_port').value||51820));
  try{
    const r=await fetch('/api/vpn/wg/keygen',{method:'POST',headers:{'Content-Type':'application/json'},body:'{}'});
    const d=await r.json();
    if(!d.ok){toast(d.error||'Anahtar üretilemedi',true);return}
    const cur=S.data?.network?.wireguard||{};
    const peers=[...(cur.peers||[])];
    peers.push({name,publicKey:d.publicKey,allowedIps:[ip]});
    const srvPub=(S.data?.network?.status?.wgPublicKey)||'<SUNUCU_ACIK_ANAHTARI>';
    const conf=`[Interface]\nPrivateKey = ${'$'}{d.privateKey}\nAddress = ${'$'}{ip}\nDNS = 1.1.1.1\n\n[Peer]\nPublicKey = ${'$'}{srvPub}\nEndpoint = ${'$'}{ep}\nAllowedIPs = 0.0.0.0/0, ::/0\nPersistentKeepalive = 25`;
    await act('/api/network/wireguard',{wireguard:{...cur,role:'server',peers},keepPrivateKey:true},'Eş eklendi');
    const box=g('wg_out');if(box){box.style.display='block';box.value=conf}
  }catch(e){toast('Hata: '+e.message,true)}
}
function removeWgPeer(idx){
  const cur=S.data?.network?.wireguard||{};
  const peers=[...(cur.peers||[])].filter((_,i)=>i!==idx);
  act('/api/network/wireguard',{wireguard:{...cur,peers},keepPrivateKey:true},'Eş silindi');
}
function saveOvpn(){
  const content=(g('ovpn_txt').value||'').trim();
  const profileName=(g('ovpn_name').value||'profile.ovpn').trim();
  if(!content){toast('.ovpn içeriğini yapıştır',true);return}
  act('/api/network/openvpn',{openvpn:{enabled:!!(S.data?.network?.status?.openvpnBinaryAvailable),profileName},content},'.ovpn profili kaydedildi');
}
async function scanHotspotChannels(){
  const box=g('hs_scan_out');
  if(box) box.innerHTML='<div class="mut sm">Kanallar taranıyor…</div>';
  try{
    const r=await fetch('/api/hotspot/scan',{method:'POST',headers:{'Content-Type':'application/json'},body:'{}'});
    const d=await r.json();
    if(!d.ok){if(box)box.innerHTML='<div class="mut sm">Tarama başarısız</div>';toast(d.error||'Tarama başarısız',true);return}
    const bw=+(g('hs_bw')?.value||0);
    const rec=[];
    if(d.best24FreqMhz>0) rec.push(`<button class="chip" onclick="forceHotspotChannel(${'$'}{d.best24FreqMhz},${'$'}{bw})">Önerilen 2.4G: ${'$'}{d.best24FreqMhz} MHz</button>`);
    if(d.best5FreqMhz>0) rec.push(`<button class="chip" onclick="forceHotspotChannel(${'$'}{d.best5FreqMhz},${'$'}{bw})">Önerilen 5G: ${'$'}{d.best5FreqMhz} MHz</button>`);
    const rows=(d.channels||[]).slice().sort((a,b)=>a.score-b.score).slice(0,10).map(c=>`
      <div class="row between sm">
        <span>K${'$'}{c.channel} (${'$'}{esc(c.band)} · ${'$'}{c.freqMhz} MHz) · ${'$'}{c.apCount} ağ${'$'}{c.strongestRssi<0?' · '+c.strongestRssi+' dBm':''}</span>
        <button class="tonal sm-btn" onclick="forceHotspotChannel(${'$'}{c.freqMhz},${'$'}{bw})">Uygula</button>
      </div>`).join('');
    if(box) box.innerHTML=`<div class="row" style="gap:6px;flex-wrap:wrap;margin:6px 0">${'$'}{rec.join('')}</div>${'$'}{rows||'<div class="mut sm">İzinli kanal bulunamadı.</div>'}`;
    toast((d.networks||[]).length+' ağ analiz edildi');
  }catch(e){toast('Hata: '+e.message,true)}
}
function forceHotspotBand(band){
  act('/api/hotspot/radio',{band},'Hotspot bandı ayarlandı (hotspot yeniden açılınca geçerli)');
}
function forceHotspotChannel(freqMhz,bandwidthMhz){
  act('/api/hotspot/radio',{freqMhz,bandwidthMhz:bandwidthMhz||0},'Hotspot kanalı ayarlandı (hotspot yeniden açılınca geçerli)');
}
function savePortal(){
  const cur=S.data?.network?.portal||{};
  act('/api/network/portal',{
    portal:{
      enabled:g('pt_en').checked,
      mode:g('pt_mode').value,
      title:g('pt_title').value.trim(),
      message:g('pt_msg').value.trim(),
      sessionMinutes:+g('pt_dur').value||60,
      bypassMacs:cur.bypassMacs||[],
      vouchers:cur.vouchers||[]
    }
  },'Captive portal kaydedildi');
}
function genPortalVoucher(){
  const cur=S.data?.network?.portal||{enabled:false,mode:'voucher',bypassMacs:[],vouchers:[]};
  const alpha='ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let code='';for(let i=0;i<8;i++){if(i===4)code+='-';code+=alpha[Math.floor(Math.random()*alpha.length)]}
  const label=(g('pt_vlbl').value||'').trim()||'Misafir';
  const durationMinutes=+g('pt_vdur').value||60;
  const maxUses=+g('pt_vmax').value||1;
  const list=[...(cur.vouchers||[]),{code,label,durationMinutes,maxUses,enabled:true}];
  act('/api/network/portal',{portal:{...cur,vouchers:list}},'Kod üretildi: '+code);
}
function removePortalVoucher(code){
  const cur=S.data?.network?.portal||{};
  const list=(cur.vouchers||[]).filter(v=>v.code!==code);
  act('/api/network/portal',{portal:{...cur,vouchers:list}},'Kod silindi');
}
function addStaticRoute(){
  const list=[...(S.data?.network?.staticRoutes||[])];
  const destination=g('sr_dest').value.trim();
  const gateway=g('sr_gw').value.trim();
  const iface=g('sr_if').value.trim();
  if(!destination||(!gateway&&!iface)){toast('Hedef CIDR ve ağ geçidi veya arayüz gerekli',true);return}
  list.push({enabled:true,name:g('sr_name').value.trim(),destination,gateway,interface:iface});
  act('/api/network/static-routes',{rules:list},'Statik rota eklendi');
}
function toggleStaticRoute(idx){
  const list=[...(S.data?.network?.staticRoutes||[])].map((r,i)=>i===idx?{...r,enabled:!r.enabled}:r);
  act('/api/network/static-routes',{rules:list},'Rota güncellendi');
}
function removeStaticRoute(idx){
  const list=[...(S.data?.network?.staticRoutes||[])].filter((_,i)=>i!==idx);
  act('/api/network/static-routes',{rules:list},'Rota silindi');
}
function clearAllPolicies(){
  if(!confirm('Tüm cihaz hız/kota/engel kuralları ve Pocket Router ağ kuralları temizlensin mi? Cihaz adları, web parolası ve kullanım geçmişi korunur.'))return;
  act('/api/policies/clear-all',{},'Tüm kurallar kaldırıldı');
}
function restoreBackup(){
  const input=g('bk_file');
  const file=input&&input.files&&input.files[0];
  if(!file){toast('Önce bir JSON yedek dosyası seç',true);return}
  const reader=new FileReader();
  reader.onload=async()=>{
    try{
      const parsed=JSON.parse(String(reader.result||''));
      await act('/api/backup/restore',parsed,'Yedek geri yüklendi');
    }catch(e){
      toast('Geçersiz JSON dosyası: '+e.message,true);
    }
  };
  reader.onerror=()=>toast('Dosya okunamadı',true);
  reader.readAsText(file);
}
function clientStatusInfo(c){
  const q=c.quota;
  if(c.presenceKnown===false)return{label:'Durum bilinmiyor',cls:''};
  if(!c.isOnline)return{label:'Çevrimdışı',cls:''};
  if(c.blocked)return{label:'Engelli',cls:'err'};
  if(c.isTimedBlocked||c.activeReason==='timed_block')return{label:'Süreli engelli',cls:'err'};
  if(c.activeReason==='schedule_block')return{label:'Zaman engeli',cls:'err'};
  if(q&&q.exhausted&&q.action==='block')return{label:'Kota doldu',cls:'err'};
  if(c.activeReason==='quota_throttle'||(q&&q.exhausted&&q.action==='throttle'))return{label:'Hız düşürüldü',cls:'warn'};
  if(c.activeReason==='schedule_throttle')return{label:'Planlı hız',cls:'warn'};
  if(q&&q.exhausted)return{label:'Kota aşıldı',cls:'warn'};
  return{label:'Bağlı',cls:'ok'};
}
function renderChartHtml(d,clients){
  const hist=d.usageHistory||{hourly:[],daily:[]};
  const buckets=(S.chartMode==='daily'?hist.daily:hist.hourly)||[];
  const slice=S.chartMode==='daily'?buckets.slice(-30):buckets.slice(-24);
  const maxVal=Math.max(1,...slice.map(b=>(b.downloadBytes||0)+(b.uploadBytes||0)));
  const totalDl=slice.reduce((a,b)=>a+(b.downloadBytes||0),0);
  const totalUl=slice.reduce((a,b)=>a+(b.uploadBytes||0),0);
  const peak=slice.reduce((best,b)=>((b.totalBytes||0)>(best?.totalBytes||-1)?b:best),null);
  const selIdx=(S.chartIdx!==null&&S.chartIdx>=0&&S.chartIdx<slice.length)?S.chartIdx:(slice.length>0?slice.length-1:-1);
  const selBucket=selIdx>=0?slice[selIdx]:null;
  const barsHtml=slice.map((b,i)=>{
    const dl=b.downloadBytes||0,ul=b.uploadBytes||0,tot=dl+ul;
    const dlPct=tot>0?Math.max(2,Math.round((dl/maxVal)*100)):0;
    const ulPct=ul>0?Math.max(2,Math.round((ul/maxVal)*100)):0;
    const dlH=Math.min(100,dlPct),ulH=Math.min(100-dlH,ulPct);
    return `<div class="chart-col ${'$'}{i===selIdx?'sel':''}" title="${'$'}{esc(b.key)}: ↓ ${'$'}{fmtB(dl)} ↑ ${'$'}{fmtB(ul)}" onclick="selectChartIdx(${'$'}{i})">
      ${'$'}{ul>0?`<div class="seg-ul" style="height:${'$'}{ulH}%"></div>`:''}
      ${'$'}{dl>0?`<div class="seg-dl" style="height:${'$'}{dlH}%"></div>`:`<div class="seg-dl" style="height:${'$'}{tot>0?0:1}%"></div>`}
    </div>`;
  }).join('');
  const topClients=[...clients].sort((a,b)=>(b.lifetimeUsedBytes||0)-(a.lifetimeUsedBytes||0)).slice(0,5);
  const topMax=Math.max(1,...topClients.map(c=>c.lifetimeUsedBytes||0));
  const topHtml=topClients.map(c=>{
    const pct=Math.max(2,Math.round(((c.lifetimeUsedBytes||0)/topMax)*100));
    return `<div class="hr-row">
      <div class="row between sm"><strong>${'$'}{esc(c.displayName)}</strong><span class="mut">↓ ${'$'}{fmtB(c.downloadBytes)} · ↑ ${'$'}{fmtB(c.uploadBytes)}</span></div>
      <div class="bar"><i style="width:${'$'}{pct}%"></i></div>
    </div>`;
  }).join('')||`<div class="mut">Henüz istemci trafik verisi yok.</div>`;
  return `
  <div class="card">
    <div class="row between">
      <div><h2>Kullanım Grafikleri</h2><div class="mut">Hotspot toplam indirme ve yükleme geçmişi</div></div>
      <div class="row">
        <button class="chip ${'$'}{S.chartMode==='hourly'?'active':''}" onclick="setChartMode('hourly')">Saatlik (24 sa)</button>
        <button class="chip ${'$'}{S.chartMode==='daily'?'active':''}" onclick="setChartMode('daily')">Günlük (30 gün)</button>
        <a class="btn tonal sm-btn" href="/api/usage.csv">CSV İndir</a>
      </div>
    </div>
    ${'$'}{slice.length?`
    <div class="chart-wrap">
      <div class="grid">
        <div class="stat"><div class="mut">Dönem Toplamı</div><strong>${'$'}{fmtB(totalDl+totalUl)}</strong><div class="mut sm">↓ ${'$'}{fmtB(totalDl)} · ↑ ${'$'}{fmtB(totalUl)}</div></div>
        ${'$'}{peak?`<div class="stat"><div class="mut">Zirve Dilim</div><strong>${'$'}{esc(peak.key)}</strong><div class="mut sm">${'$'}{fmtB(peak.totalBytes)}</div></div>`:''}
        ${'$'}{selBucket?`<div class="stat"><div class="mut">Seçili: ${'$'}{esc(selBucket.key)}</div><strong>${'$'}{fmtB(selBucket.totalBytes)}</strong><div class="mut sm">↓ ${'$'}{fmtB(selBucket.downloadBytes)} · ↑ ${'$'}{fmtB(selBucket.uploadBytes)}</div></div>`:''}
      </div>
      <div class="chart-bars">${'$'}{barsHtml}</div>
      <div class="row between sm mut">
        <span>${'$'}{esc(slice[0].key)}</span>
        <span class="row" style="gap:12px"><span><span class="dot dl"></span> İndirme</span><span><span class="dot ul"></span> Yükleme</span></span>
        <span>${'$'}{esc(slice[slice.length-1].key)}</span>
      </div>
    </div>`:`<div class="mut">Kullanım geçmişi için henüz veri yok. Daemon trafik ölçtükçe burada birikir.</div>`}
    <div class="divider"></div>
    <h3>En Çok Kullanan Cihazlar (İlk 5)</h3>
    <div style="display:flex;flex-direction:column;gap:8px">${'$'}{topHtml}</div>
  </div>`;
}
function render(){
  const root=g('app');
  if(!S.auth||!S.auth.authenticated){
    const ip=S.auth?.hotspotIp||'';
    const pwdConfigured=S.auth?S.auth.passwordConfigured:true;
    root.innerHTML=`
    <div style="min-height:80vh;display:flex;align-items:center;justify-content:center">
      <div class="card" style="max-width:380px;width:100%;text-align:center;gap:18px">
        <div>
          <h1>Pocket Router</h1>
          <p class="mut" style="margin:4px 0 0">Hotspot Yerel Yönetim Paneli</p>
          ${'$'}{ip?`<div class="pill" style="margin-top:10px">Ağ Geçidi: ${'$'}{esc(ip)}</div>`:''}
        </div>
        ${'$'}{!pwdConfigured?`
          <div class="pill err" style="padding:12px;border-radius:12px;text-align:left;line-height:1.4">
            <strong>Yönetici Şifresi Yok</strong><br>
            Önce telefon uygulamasından bir yönetim şifresi belirleyin.
          </div>`:
          `<form onsubmit="login(event)" style="display:flex;flex-direction:column;gap:12px;text-align:left">
            <div style="display:flex;flex-direction:column;gap:6px">
              <label style="font-size:12px;font-weight:600;color:var(--mut);text-transform:uppercase;letter-spacing:0.4px" for="pw">Yönetici Şifresi</label>
              <input id="pw" type="password" placeholder="Şifrenizi girin" autocomplete="current-password" required autofocus>
            </div>
            <button type="submit" style="width:100%;margin-top:4px">Oturum Aç</button>
          </form>`}
        <div class="mut sm" style="border-top:1px solid var(--bd);padding-top:12px">
          Yalnızca Hotspot LAN Üzerinden Erişilebilir
        </div>
      </div>
    </div>`;
    return;
  }
  const d=S.data;if(!d){root.innerHTML=`<div class="card">Veriler yükleniyor…</div>`;return}

  const clients=d.clients||[];
  const onlineCount=clients.filter(c=>c.presenceKnown!==false&&c.isOnline).length;
  const offlineCount=clients.filter(c=>c.presenceKnown!==false&&!c.isOnline).length;

  const headerHtml=`
  <div class="card">
    <div class="row between">
      <div>
        <h1>Pocket Router</h1>
        <div class="mut">Hotspot LAN (${'$'}{esc(d.hotspotInterface)} · ${'$'}{esc(d.hotspotIp)}) · Son tarama ${'$'}{esc(d.scannedAt)}</div>
      </div>
      <div class="row">
        ${'$'}{S.auth?.tlsEnabled?`<a class="pill ok" href="/cert.pem" style="text-decoration:none" title="Açık TLS sertifikasını indir">HTTPS (TLS)</a>`:''}
        <button class="tonal" onclick="refresh(true)">Ağı Tara</button>
        <button class="danger" onclick="logout()">Çıkış</button>
      </div>
    </div>
  </div>
  <div class="tabs">
    <button class="${'$'}{S.tab==='overview'?'active':''}" onclick="setTab('overview')">Genel &amp; Grafikler</button>
    <button class="${'$'}{S.tab==='clients'?'active':''}" onclick="setTab('clients')">Cihazlar (${'$'}{onlineCount})</button>
    <button class="${'$'}{S.tab==='network'?'active':''}" onclick="setTab('network')">Ağ &amp; Güvenlik</button>
    <button class="${'$'}{S.tab==='system'?'active':''}" onclick="setTab('system')">Sistem &amp; Yedek</button>
  </div>`;

  let bodyHtml='';

  if(S.tab==='overview'){
    const hs=d.hotspot;
    const gp=d.globalPolicy;
    const gpPct=gp&&gp.enabled&&gp.quotaBytes>0?Math.min(100,Math.round((gp.usedBytes/gp.quotaBytes)*100)):0;
    bodyHtml=`
    <div class="card">
      <div class="grid">
        <div class="stat"><div class="mut">Cihazlar</div><strong>${'$'}{onlineCount} Bağlı · ${'$'}{offlineCount} Çevrimdışı</strong></div>
        <div class="stat"><div class="mut">Hotspot Trafik</div><strong>↓ ${'$'}{fmtS(d.hotspotTraffic.downloadSpeedBps)} · ↑ ${'$'}{fmtS(d.hotspotTraffic.uploadSpeedBps)}</strong><div class="mut sm">Toplam ↓ ${'$'}{fmtB(d.hotspotTraffic.downloadBytes)} · ↑ ${'$'}{fmtB(d.hotspotTraffic.uploadBytes)}</div></div>
        ${'$'}{d.wanTraffic?`<div class="stat"><div class="mut">WAN (${'$'}{esc(d.upstreamInterface||'Mobil')})</div><strong>↓ ${'$'}{fmtS(d.wanTraffic.downloadSpeedBps)} · ↑ ${'$'}{fmtS(d.wanTraffic.uploadSpeedBps)}</strong><div class="mut sm">Toplam ↓ ${'$'}{fmtB(d.wanTraffic.downloadBytes)} · ↑ ${'$'}{fmtB(d.wanTraffic.uploadBytes)}</div></div>`:''}
        ${'$'}{gp&&(gp.downMbps>0||gp.upMbps>0)?`<div class="stat"><div class="mut">Ortak Hız Sınırı</div><strong>↓ ${'$'}{gp.downMbps||'∞'} · ↑ ${'$'}{gp.upMbps||'∞'} Mbit/s</strong></div>`:''}
      </div>
      ${'$'}{gp&&gp.enabled&&gp.quotaBytes>0?`
      <div>
        <div class="row between sm"><strong>Ortak Kota (${'$'}{esc(gp.periodKey||gp.period)})</strong><span class="mut">${'$'}{fmtB(gp.usedBytes)} / ${'$'}{fmtB(gp.quotaBytes)}</span></div>
        <div class="bar ${'$'}{gp.exhausted?'over':''}"><i style="width:${'$'}{gpPct}%"></i></div>
      </div>`:''}
    </div>
    ${'$'}{hs?`
    <div class="card">
      <div class="row between"><h2>Hotspot (SoftAP) &amp; Kanal Tarayıcı</h2><span class="pill">${'$'}{esc(hs.securityLabel)}${'$'}{hs.countryCode?' · '+esc(hs.countryCode):''}</span></div>
      <div class="grid">
        ${'$'}{hs.ssid?`<div class="stat"><div class="mut">Ağ Adı (SSID)</div><strong>${'$'}{esc(hs.ssid)}</strong></div>`:''}
        <div class="stat"><div class="mut">Canlı Radyo</div><strong>${'$'}{hs.activeFreqMhz>0?'K'+hs.activeChannel+' ('+hs.activeFreqMhz+' MHz)'+(hs.activeBandwidthLabel?' · '+esc(hs.activeBandwidthLabel):''):esc(hs.bandLabel)}</strong>${'$'}{hs.wifiStandardLabel?`<div class="mut sm">${'$'}{esc(hs.wifiStandardLabel)}</div>`:''}</div>
        <div class="stat"><div class="mut">Özellikler</div><strong>${'$'}{hs.wifi6Enabled?'Wi-Fi 6 · ':''}${'$'}{hs.apClientIsolation?'AP İzolasyon':'Standart'}</strong>${'$'}{hs.supportedFeatures&&hs.supportedFeatures.length?`<div class="mut sm">${'$'}{esc(hs.supportedFeatures.join(', '))}</div>`:''}</div>
      </div>
      <div class="divider"></div>
      <div class="row" style="gap:6px;flex-wrap:wrap">
        <button class="chip" onclick="forceHotspotBand(null)">Bant: Otomatik</button>
        <button class="chip" onclick="forceHotspotBand(2)">Bant: 2.4 GHz</button>
        <button class="chip" onclick="forceHotspotBand(5)">Bant: 5 GHz</button>
        <select id="hs_bw" style="min-width:110px">
          <option value="0">Genişlik: Oto</option>
          <option value="20">20 MHz</option>
          <option value="40">40 MHz</option>
          <option value="80">80 MHz</option>
        </select>
        <button class="tonal" onclick="scanHotspotChannels()">Kanalları Tara</button>
        <button class="chip" onclick="forceHotspotChannel(null,0)">Kanal: Otomatik</button>
      </div>
      <div id="hs_scan_out"></div>
      <div class="mut sm">Bant/kanal zorlaması hotspot kapatılıp açıldığında geçerli olur; parola değiştirilmez.</div>
    </div>`:''}
    ${'$'}{renderChartHtml(d,clients)}`;
  }

  if(S.tab==='clients'){
    const cntAll=clients.length;
    const cntOnline=clients.filter(c=>c.presenceKnown!==false&&c.isOnline).length;
    const cntBlocked=clients.filter(c=>!!c.blocked||!!c.isTimedBlocked||c.activeReason==='schedule_block'||c.activeReason==='group_schedule_block'||(c.quota&&c.quota.exhausted&&c.quota.action==='block')).length;
    const cntLimited=clients.filter(c=>!!c.rateLimit||!!c.quota||!!(c.rules&&c.rules.schedule&&c.rules.schedule.enabled)).length;
    const listHtml=renderClientCards(clients);
    bodyHtml=`
    <div class="card">
      <div class="row between"><h2>İstemciler (${'$'}{onlineCount} bağlı · ${'$'}{offlineCount} çevrimdışı)</h2><button class="tonal sm-btn" onclick="refresh(true)">Yenile</button></div>
      <div class="row" style="gap:8px;flex-wrap:wrap">
        <input id="client_search" value="${'$'}{esc(S.clientQuery||'')}" placeholder="Cihaz, IP veya MAC ara…" oninput="setClientQuery(this.value)" class="grow">
        <div class="row" style="gap:6px;flex-wrap:wrap">
          <button class="chip ${'$'}{S.clientFilter==='all'?'active':''}" onclick="setClientFilter('all')">Tümü (${'$'}{cntAll})</button>
          <button class="chip ${'$'}{S.clientFilter==='online'?'active':''}" onclick="setClientFilter('online')">Bağlı (${'$'}{cntOnline})</button>
          <button class="chip ${'$'}{S.clientFilter==='blocked'?'active':''}" onclick="setClientFilter('blocked')">Engelli (${'$'}{cntBlocked})</button>
          <button class="chip ${'$'}{S.clientFilter==='limited'?'active':''}" onclick="setClientFilter('limited')">Limitli (${'$'}{cntLimited})</button>
        </div>
      </div>
      <div id="client_list_wrap" style="display:flex;flex-direction:column;gap:12px">${'$'}{listHtml}</div>
    </div>`;
  }

  if(S.tab==='network'){
    const gp=d.globalPolicy||{enabled:false,quotaBytes:0,period:'monthly',action:'block',downMbps:0,upMbps:0,throttleMbps:1};
    const isMb=gp.quotaBytes>0&&gp.quotaBytes%1073741824!==0;
    const gpAmt=gp.quotaBytes>0?(isMb?Math.round(gp.quotaBytes/1048576):Math.round(gp.quotaBytes/1073741824)):50;
    const net=d.network||{dns:{enabled:false,server:'',enforce:true},firewall:{clientIsolation:false,blockRouterAccess:false,allowWebPanel:true,blockedPorts:[]},qos:{enabled:false,profile:'balanced',fairQueue:true},vpn:{enabled:false,interface:'',mode:'all',killSwitch:false},wan:{mode:'auto',interface:'',fallbackToAuto:true},status:{}};
    const qos=net.qos||{enabled:false,profile:'balanced',fairQueue:true};
    const vpn=net.vpn||{enabled:false,interface:'',mode:'all',killSwitch:false};
    const wan=net.wan||{mode:'auto',interface:'',fallbackToAuto:true};
    const ns=net.status||{};
    const vpnAvail=ns.vpnAvailableInterfaces||[];
    const wanAvail=ns.wanAvailable||[];
    const wanKindLabel={cellular:'Mobil',wifi:'Wi-Fi',usb:'USB/Eth',other:'Diğer'};
    const ttl=d.ttl;
    const showCat=k=>S.netCat==='all'||S.netCat===k;
    bodyHtml=`
    <div class="card">
      <div class="row" style="gap:6px;flex-wrap:wrap">
        <button class="chip ${'$'}{S.netCat==='all'?'active':''}" onclick="setNetCat('all')">Tümü (16)</button>
        <button class="chip ${'$'}{S.netCat==='quota'?'active':''}" onclick="setNetCat('quota')">Kota, QoS &amp; Gruplar</button>
        <button class="chip ${'$'}{S.netCat==='security'?'active':''}" onclick="setNetCat('security')">DNS &amp; Güvenlik</button>
        <button class="chip ${'$'}{S.netCat==='vpn'?'active':''}" onclick="setNetCat('vpn')">VPN &amp; Portal</button>
        <button class="chip ${'$'}{S.netCat==='routing'?'active':''}" onclick="setNetCat('routing')">WAN, DHCP &amp; Rota</button>
        <button class="chip ${'$'}{S.netCat==='tools'?'active':''}" onclick="setNetCat('tools')">Araçlar &amp; TTL</button>
      </div>
    </div>
    ${'$'}{showCat('quota')?`
    <div class="card">
      <div class="row between">
        <div><h2>Ortak Hız Sınırı &amp; Kota</h2><div class="mut">Hız sınırı kotadan bağımsız çalışır</div></div>
        <div class="row">
          <button class="chip ${'$'}{S.speedUnit==='mbps'?'active':''}" onclick="setSpeedUnit('mbps')">Mbit/s</button>
          <button class="chip ${'$'}{S.speedUnit==='mbs'?'active':''}" onclick="setSpeedUnit('mbs')">MB/s</button>
          <button onclick="saveGlobal()">Ortak Politikayı Kaydet</button>
        </div>
      </div>
      <div class="grid">
        <div class="stat"><div class="mut">İndirme Sınırı (${'$'}{speedLabel()})</div><input id="gp_dl" type="number" step="${'$'}{S.speedUnit==='mbs'?'0.1':'1'}" min="0" max="${'$'}{S.speedUnit==='mbs'?'125':'1000'}" value="${'$'}{fromMbps(gp.downMbps||0)}"></div>
        <div class="stat"><div class="mut">Yükleme Sınırı (${'$'}{speedLabel()})</div><input id="gp_ul" type="number" step="${'$'}{S.speedUnit==='mbs'?'0.1':'1'}" min="0" max="${'$'}{S.speedUnit==='mbs'?'125':'1000'}" value="${'$'}{fromMbps(gp.upMbps||0)}"></div>
      </div>
      <label class="chk"><input id="gp_en" type="checkbox" ${'$'}{gp.enabled?'checked':''}> Ortak toplam kota etkin</label>
      <div class="row">
        <input id="gp_amt" type="number" min="1" value="${'$'}{gpAmt}" class="grow" placeholder="Miktar">
        <select id="gp_unit" style="width:90px">
          <option value="GB" ${'$'}{!isMb?'selected':''}>GB</option>
          <option value="MB" ${'$'}{isMb?'selected':''}>MB</option>
        </select>
        <select id="gp_per" class="grow" onchange="g('gp_custom_dates').style.display=this.value==='custom'?'flex':'none'">
          <option value="daily" ${'$'}{gp.period==='daily'?'selected':''}>Günlük</option>
          <option value="weekly" ${'$'}{gp.period==='weekly'?'selected':''}>Haftalık</option>
          <option value="monthly" ${'$'}{gp.period==='monthly'?'selected':''}>Aylık</option>
          <option value="custom" ${'$'}{gp.period==='custom'?'selected':''}>Özel tarih</option>
          <option value="total" ${'$'}{gp.period==='total'?'selected':''}>Toplam</option>
        </select>
        <select id="gp_act" class="grow" onchange="g('gp_thr_wrap').style.display=this.value==='throttle'?'flex':'none'">
          <option value="block" ${'$'}{gp.action==='block'?'selected':''}>İnterneti kes</option>
          <option value="throttle" ${'$'}{gp.action==='throttle'?'selected':''}>Hızı düşür</option>
          <option value="warn" ${'$'}{gp.action==='warn'?'selected':''}>Yalnızca uyar</option>
        </select>
      </div>
      <div class="row" id="gp_custom_dates" style="display:${'$'}{gp.period==='custom'?'flex':'none'}">
        <input id="gp_start" type="date" value="${'$'}{esc(gp.startDate||new Date().toISOString().slice(0,10))}" class="grow">
        <input id="gp_end" type="date" value="${'$'}{esc(gp.endDate||new Date().toISOString().slice(0,10))}" class="grow">
      </div>
      <div class="row" id="gp_thr_wrap" style="display:${'$'}{gp.action==='throttle'?'flex':'none'}">
        <span class="mut sm">Kota sonrası hız (${'$'}{speedLabel()}):</span>
        <input id="gp_thr" type="number" step="${'$'}{S.speedUnit==='mbs'?'0.1':'1'}" min="${'$'}{S.speedUnit==='mbs'?'0.1':'1'}" max="${'$'}{S.speedUnit==='mbs'?'125':'1000'}" value="${'$'}{fromMbps(gp.throttleMbps||1)}" style="width:110px">
      </div>
    </div>`:''}

    ${'$'}{showCat('routing')?`
    <div class="card">
      <div class="row between">
        <div><h2>WAN İnternet Kaynağı</h2><div class="mut">Hotspot çıkış arayüzü (Mobil veri, Wi-Fi veya USB tethering)</div></div>
        <span class="pill ${'$'}{ns.wanApplied?'ok':''}">WAN: ${'$'}{esc(ns.wanInterface||ns.wanDefaultInterface||'Otomatik')}</span>
      </div>
      <div class="row">
        <select id="wan_mode" class="grow">
          <option value="auto" ${'$'}{!wan.mode||wan.mode==='auto'?'selected':''}>Otomatik (Android)</option>
          <option value="cellular" ${'$'}{wan.mode==='cellular'?'selected':''}>Mobil veri</option>
          <option value="wifi" ${'$'}{wan.mode==='wifi'?'selected':''}>Wi-Fi</option>
          <option value="usb" ${'$'}{wan.mode==='usb'?'selected':''}>USB / Ethernet</option>
          <option value="custom" ${'$'}{wan.mode==='custom'?'selected':''}>Özel arayüz</option>
        </select>
        <select id="wan_if" class="grow">
          <option value="" ${'$'}{!wan.interface?'selected':''}>Otomatik seç</option>
          ${'$'}{wanAvail.map(w=>`<option value="${'$'}{esc(w.name)}" ${'$'}{wan.interface===w.name?'selected':''}>${'$'}{esc(w.name)} (${'$'}{esc(wanKindLabel[w.kind]||w.kind)}${'$'}{w.ipv4?' · '+esc(w.ipv4):''})</option>`).join('')}
        </select>
      </div>
      <label class="chk"><input id="wan_fb" type="checkbox" ${'$'}{wan.fallbackToAuto!==false?'checked':''}> Seçilen kaynak koparsa otomatik kaynağa dön</label>
      <div class="divider"></div>
      <label class="chk"><input id="wan_fo" type="checkbox" ${'$'}{wan.failoverEnabled?'checked':''}> Otomatik WAN Failover &amp; Watchdog etkin</label>
      <div class="grid">
        <select id="wan_bk">
          <option value="cellular" ${'$'}{!wan.backupMode||wan.backupMode==='cellular'?'selected':''}>Yedek: Mobil veri</option>
          <option value="wifi" ${'$'}{wan.backupMode==='wifi'?'selected':''}>Yedek: Wi-Fi</option>
          <option value="usb" ${'$'}{wan.backupMode==='usb'?'selected':''}>Yedek: USB / Ethernet</option>
          <option value="auto" ${'$'}{wan.backupMode==='auto'?'selected':''}>Yedek: Otomatik</option>
        </select>
        <input id="wan_wh" value="${'$'}{esc(wan.watchdogHost||'1.1.1.1')}" placeholder="Ping hedefi (1.1.1.1)">
        <input id="wan_ci" type="number" min="5" max="120" value="${'$'}{wan.checkIntervalSec||15}" placeholder="Aralık (sn)">
        <input id="wan_ft" type="number" min="1" max="10" value="${'$'}{wan.failThreshold||3}" placeholder="Hata eşiği">
      </div>
      ${'$'}{ns.wanFailoverActive||ns.wanLatencyMs>0||ns.wanFailCount>0?`<div class="mut sm" style="color:${'$'}{ns.wanFailoverActive?'var(--err-fg)':'var(--ok-fg)'}">${'$'}{ns.wanFailoverActive?'Failover aktif (yedek kullanılıyor)':'Birincil WAN sağlıklı'}${'$'}{ns.wanLatencyMs>0?' · '+ns.wanLatencyMs+' ms':''}${'$'}{ns.wanFailCount>0?' · '+ns.wanFailCount+' hata':''}</div>`:''}
      <div class="row"><button class="tonal" onclick="saveNetwork()">WAN ve Ağ Politikalarını Kaydet</button></div>
    </div>`:''}

    ${'$'}{showCat('security')?`
    <div class="card">
      <div class="row between">
        <div><h2>DNS Politikası</h2><div class="mut">IPv4 DNS yönlendirme + DoT/IPv6 DNS koruması</div></div>
        <span class="pill ${'$'}{ns.dnsApplied?'ok':''}">${'$'}{ns.dnsApplied?'Uygulandı':'Pasif'}</span>
      </div>
      <label class="chk"><input id="dns_en" type="checkbox" ${'$'}{net.dns.enabled?'checked':''}> Genel DNS yönlendirmesini etkinleştir</label>
      <div class="row">
        <input id="dns_srv" value="${'$'}{esc(net.dns.server||'')}" placeholder="Örn: 1.1.1.1" class="grow">
        <button class="tonal" onclick="testDns()">Test Et</button>
      </div>
      <div class="row">
        <button class="chip" onclick="setDnsPreset('1.1.1.1')">Cloudflare 1.1.1.1</button>
        <button class="chip" onclick="setDnsPreset('8.8.8.8')">Google 8.8.8.8</button>
        <button class="chip" onclick="setDnsPreset('9.9.9.9')">Quad9 9.9.9.9</button>
        <button class="chip" onclick="setDnsPreset('94.140.14.14')">AdGuard 94.140.14.14</button>
      </div>
      <div id="dns_test_out" class="mut sm"></div>
      <label class="chk"><input id="dns_enf" type="checkbox" ${'$'}{net.dns.enforce!==false?'checked':''}> DoT (853) ve IPv6 DNS (53) atlamalarını engelle</label>
      ${'$'}{ns.lastError?`<div class="mut sm" style="color:var(--err-fg)">${'$'}{esc(ns.lastError)}</div>`:''}
    </div>

    ${'$'}{(()=>{
      const df=net.dns.filter||{enabled:false,upstreamMode:'udp',upstreamUrl:'',categories:['ads','malware'],customBlock:[],customAllow:[],localRecords:[],autoRouterLan:true};
      const dfCats=df.categories||[];
      const catDefs=[['ads','Reklam & İzleyici'],['malware','Zararlı / Madenci'],['adult','Yetişkin'],['social','Sosyal Medya'],['gambling','Bahis']];
      const locTxt=(df.localRecords||[]).map(r=>r.domain+' '+r.ipv4).join('\n');
      return `<div class="card">
        <div class="row between">
          <div><h2>Yerel DNS &amp; Reklam Engelleme</h2><div class="mut">Yerleşik :5354 DNS sunucusu, kategori engelleme, *.lan kayıtları ve DoT/DoH</div></div>
          <span class="pill ${'$'}{ns.dnsFilterActive?'ok':''}">${'$'}{ns.dnsFilterActive?'Aktif (:'+(ns.dnsFilterPort||5354)+') · '+(ns.dnsFilterRulesCount||0)+' kural':'Pasif'}</span>
        </div>
        <label class="chk"><input id="df_en" type="checkbox" ${'$'}{df.enabled?'checked':''}> Yerel DNS ve reklam engellemeyi etkinleştir</label>
        <div class="row">
          <select id="df_mode" style="width:160px">
            <option value="udp" ${'$'}{!df.upstreamMode||df.upstreamMode==='udp'?'selected':''}>Standart UDP</option>
            <option value="dot" ${'$'}{df.upstreamMode==='dot'?'selected':''}>DoT (TLS 853)</option>
            <option value="doh" ${'$'}{df.upstreamMode==='doh'?'selected':''}>DoH (HTTPS)</option>
          </select>
          <input id="df_url" value="${'$'}{esc(df.upstreamUrl||'')}" placeholder="Örn: https://cloudflare-dns.com/dns-query veya 1.1.1.1" class="grow">
        </div>
        <div class="day-row">
          ${'$'}{catDefs.map(([k,lbl])=>`<label class="day-lbl"><input class="df_cat" type="checkbox" value="${'$'}{k}" ${'$'}{dfCats.includes(k)?'checked':''}>${'$'}{lbl}</label>`).join('')}
        </div>
        <div class="grid">
          <div style="display:flex;flex-direction:column;gap:4px"><label class="mut sm" for="df_blk">Özel engel (satır/virgülle)</label><textarea id="df_blk" rows="3" placeholder="ornek-reklam.com">${'$'}{esc((df.customBlock||[]).join('\n'))}</textarea></div>
          <div style="display:flex;flex-direction:column;gap:4px"><label class="mut sm" for="df_alw">İzin listesi (allowlist)</label><textarea id="df_alw" rows="3" placeholder="izinli.ornek.com">${'$'}{esc((df.customAllow||[]).join('\n'))}</textarea></div>
        </div>
        <label class="chk"><input id="df_lan" type="checkbox" ${'$'}{df.autoRouterLan!==false?'checked':''}> router.lan → hotspot geçidine otomatik çöz</label>
        <div style="display:flex;flex-direction:column;gap:4px"><label class="mut sm" for="df_loc">Özel yerel kayıtlar (her satırda: domain IPv4)</label><textarea id="df_loc" rows="2" placeholder="nas.lan 10.65.176.50">${'$'}{esc(locTxt)}</textarea></div>
        <div class="row"><button class="tonal" onclick="saveNetwork()">Yerel DNS Ayarlarını Kaydet</button></div>
        <div class="divider"></div>
        <div class="row between">
          <strong>DNS Sorgu Günlüğü</strong>
          <div class="row">
            <button class="tonal sm-btn" onclick="loadDnsLog()" ${'$'}{S.dnsLogBusy?'disabled':''}>${'$'}{S.dnsLogBusy?'Yükleniyor…':'Yenile'}</button>
            <button class="danger sm-btn" onclick="clearDnsLog()">Temizle</button>
          </div>
        </div>
        ${'$'}{(()=>{
          if(!S.dnsLog)return `<div class="mut sm">Sorgu geçmişi için "Yenile"ye tıkla.</div>`;
          if(!S.dnsLog.ok)return `<div class="mut sm" style="color:var(--err-fg)">${'$'}{esc(S.dnsLog.error||'Okunamadı')}</div>`;
          const hdr=`<div class="mut sm">Toplam: ${'$'}{S.dnsLog.totalQueries||0} · Engellenen: ${'$'}{S.dnsLog.blockedQueries||0} · Yerel: ${'$'}{S.dnsLog.localQueries||0} · Önbellek: ${'$'}{S.dnsLog.cachedQueries||0}</div>`;
          const rows=(S.dnsLog.entries||[]).slice(0,30).map(e=>{
            const cls=e.action==='blocked'?'err':(e.action==='local'?'warn':(e.action==='cached'?'':'ok'));
            return `<div class="row between sm"><span><span class="pill ${'$'}{cls}">${'$'}{esc(e.action)}</span> <strong>${'$'}{esc(e.domain)}</strong> (${'$'}{esc(e.qtype)})</span><span class="mut">${'$'}{esc(e.clientName||e.clientIp)} · ${'$'}{e.latencyMs||0}ms</span></div>`;
          }).join('')||`<div class="mut sm">Henüz sorgu yok.</div>`;
          return hdr+rows;
        })()}
      </div>`;
    })()}`:''}

    ${'$'}{showCat('quota')?`
    <div class="card">
      <div class="row between">
        <div><h2>QoS &amp; Öncelik Profilleri</h2><div class="mut">DSCP önceliklendirme ve fq_codel adil kuyruklama</div></div>
        <div class="row" style="flex-wrap:wrap">
          <span class="pill ${'$'}{ns.qosApplied?'ok':''}">QoS: ${'$'}{ns.qosApplied?'Aktif':'Pasif'}</span>
          <span class="pill ${'$'}{ns.qosFairQueueApplied?'ok':''}">fq_codel: ${'$'}{ns.qosFairQueueApplied?'Aktif':'Pasif'}</span>
          <span class="pill ${'$'}{ns.shaperBackend==='htb'||ns.shaperBackend==='cake'?'ok':''}">Motor: ${'$'}{esc((ns.shaperBackend||'police').toUpperCase())}</span>
        </div>
      </div>
      <label class="chk"><input id="qos_en" type="checkbox" ${'$'}{qos.enabled?'checked':''}> Genel QoS öncelik profilini etkinleştir</label>
      <div class="row">
        <span class="mut sm">Profil:</span>
        <select id="qos_prof" class="grow">
          <option value="balanced" ${'$'}{qos.profile==='balanced'||!qos.profile?'selected':''}>Dengeli</option>
          <option value="gaming" ${'$'}{qos.profile==='gaming'?'selected':''}>Oyun / Düşük Gecikme</option>
          <option value="streaming" ${'$'}{qos.profile==='streaming'?'selected':''}>Video / Yayın</option>
          <option value="work" ${'$'}{qos.profile==='work'?'selected':''}>Görüntülü Görüşme &amp; İş</option>
        </select>
      </div>
      <div class="row">
        <span class="mut sm">Şekillendirici:</span>
        <select id="qos_shaper" class="grow">
          <option value="auto" ${'$'}{!qos.shaperMode||qos.shaperMode==='auto'?'selected':''}>Otomatik (HTB/CAKE)</option>
          <option value="htb" ${'$'}{qos.shaperMode==='htb'?'selected':''}>HTB (Bant paylaşımı)</option>
          <option value="cake" ${'$'}{qos.shaperMode==='cake'?'selected':''}>CAKE</option>
          <option value="police" ${'$'}{qos.shaperMode==='police'?'selected':''}>Klasik (Police)</option>
        </select>
        <span class="mut sm">HTB:${'$'}{ns.shaperHtbSupported?'✓':'—'} CAKE:${'$'}{ns.shaperCakeSupported?'✓':'—'}</span>
      </div>
      <div class="grid">
        <input id="qos_td" type="number" min="0" max="1000" value="${'$'}{qos.totalDownMbps||0}" placeholder="Toplam indirme (Mbit/s)">
        <input id="qos_tu" type="number" min="0" max="1000" value="${'$'}{qos.totalUpMbps||0}" placeholder="Toplam yükleme (Mbit/s)">
        <input id="qos_mp" type="number" min="10" max="100" value="${'$'}{qos.minGuaranteePct||40}" placeholder="Min garanti (%)">
      </div>
      <label class="chk"><input id="qos_fq" type="checkbox" ${'$'}{qos.fairQueue!==false?'checked':''}> fq_codel adil kuyruk (gecikme azaltma / anti-bufferbloat)</label>
      <div class="row"><button class="tonal" onclick="saveNetwork()">QoS ve Ağ Politikalarını Kaydet</button></div>
    </div>`:''}

    ${'$'}{showCat('vpn')?`
    <div class="card">
      <div class="row between">
        <div><h2>VPN Tünel Yönlendirme</h2><div class="mut">Hotspot trafiğini aktif VPN tünelinden geçir (split-tunnel ve kill-switch)</div></div>
        <span class="pill ${'$'}{ns.vpnApplied?'ok':(ns.vpnKillSwitchActive?'err':'')}">VPN: ${'$'}{ns.vpnApplied?esc(ns.vpnInterface||'Aktif'):(ns.vpnKillSwitchActive?'Kill-Switch':'Pasif')}</span>
      </div>
      <label class="chk"><input id="vpn_en" type="checkbox" ${'$'}{vpn.enabled?'checked':''}> VPN tünel yönlendirmesini etkinleştir</label>
      <div class="row">
        <select id="vpn_if" class="grow">
          <option value="" ${'$'}{!vpn.interface?'selected':''}>Otomatik tespit (${'$'}{vpnAvail.length?esc(vpnAvail.join(', ')):'aktif VPN yok'})</option>
          ${'$'}{[...new Set([...vpnAvail,...(vpn.interface?[vpn.interface]:[])])].map(iface=>`<option value="${'$'}{esc(iface)}" ${'$'}{vpn.interface===iface?'selected':''}>${'$'}{esc(iface)}</option>`).join('')}
        </select>
        <select id="vpn_mode" class="grow">
          <option value="all" ${'$'}{vpn.mode!=='selected'?'selected':''}>Tüm hotspot cihazları</option>
          <option value="selected" ${'$'}{vpn.mode==='selected'?'selected':''}>Yalnızca seçili cihazlar</option>
        </select>
      </div>
      <label class="chk"><input id="vpn_ks" type="checkbox" ${'$'}{vpn.killSwitch?'checked':''}> Kill-Switch (VPN koparsa sızıntıyı önlemek için trafiği kes)</label>
      <div class="row"><button class="tonal" onclick="saveNetwork()">VPN ve Ağ Politikalarını Kaydet</button></div>
    </div>`:''}

    ${'$'}{showCat('quota')?`
    <div class="card">
      <div class="row between">
        <div><h2>Cihaz Grupları / Profilleri</h2><div class="mut">Ortak hız sınırı, zaman planı, DNS ve QoS önceliğini toplu atayın</div></div>
        <span class="pill ${'$'}{(ns.groupsCount||0)>0?'ok':''}">${'$'}{ns.groupsCount||0} grup · ${'$'}{ns.groupMembersCount||0} cihaz</span>
      </div>
      <div class="row" style="flex-wrap:wrap">
        <button class="chip" onclick="addGroupTemplate('cocuklar')">+ Çocuklar</button>
        <button class="chip" onclick="addGroupTemplate('misafirler')">+ Misafirler</button>
        <button class="chip" onclick="addGroupTemplate('is')">+ İş</button>
      </div>
      ${'$'}{(net.groups||[]).map(gr=>`
      <div class="row between sm" style="align-items:flex-start;padding:6px 0">
        <div>
          <strong>${'$'}{esc(gr.name)}</strong> <span class="mut">(${'$'}{(gr.members||[]).length} cihaz)</span>
          <div class="mut">${'$'}{[gr.downMbps||gr.upMbps?`↓${'$'}{gr.downMbps}/↑${'$'}{gr.upMbps} Mbit/s`:'',gr.schedule&&gr.schedule.enabled?`${'$'}{esc(gr.schedule.startTime)}–${'$'}{esc(gr.schedule.endTime)} ${'$'}{gr.schedule.mode==='block'?'engel':'hız'}`:'',gr.dnsMode==='custom'?`DNS ${'$'}{esc(gr.dnsServer)}`:'',gr.qosPriority&&gr.qosPriority!=='normal'?`QoS ${'$'}{esc(gr.qosPriority)}`:''].filter(Boolean).join(' · ')||'Varsayılan profil'}</div>
        </div>
        <button class="danger sm-btn" onclick="removeGroup('${'$'}{esc(gr.id)}')">Sil</button>
      </div>`).join('')||`<div class="mut sm">Henüz tanımlı grup yok.</div>`}
      <div class="divider"></div>
      <div class="grid">
        <input id="grp_name" placeholder="Grup adı (örn: Tabletler)">
        <input id="grp_down" type="number" min="0" max="1000" value="0" placeholder="İndirme Mbit/s">
        <input id="grp_up" type="number" min="0" max="1000" value="0" placeholder="Yükleme Mbit/s">
        <select id="grp_dns_m"><option value="inherit">DNS: Genel</option><option value="custom">DNS: Özel</option><option value="bypass">DNS: Muaf</option></select>
        <input id="grp_dns_s" placeholder="Grup DNS IPv4">
        <select id="grp_qos"><option value="normal">QoS: Normal</option><option value="high">QoS: Yüksek</option><option value="low">QoS: Düşük</option></select>
      </div>
      <div class="row" style="flex-wrap:wrap">
        <label class="chk"><input id="grp_sc_en" type="checkbox"> Zaman planı</label>
        <select id="grp_sc_m" style="width:auto"><option value="block">Engelle</option><option value="throttle">Hız düşür</option></select>
        <input id="grp_sc_s" type="time" value="22:00" style="width:auto">
        <input id="grp_sc_e" type="time" value="07:00" style="width:auto">
      </div>
      ${'$'}{clients.length?`<div class="row" style="flex-wrap:wrap">${'$'}{clients.map(c=>`<label class="chk sm"><input class="grp_m" type="checkbox" value="${'$'}{esc(c.mac)}">${'$'}{esc(c.displayName)}</label>`).join('')}</div>`:''}
      <div class="row"><button class="tonal" onclick="addCustomGroup()">Grup Ekle / Güncelle</button></div>
    </div>`:''}

    ${'$'}{showCat('security')?`
    <div class="card">
      <div class="row between">
        <div><h2>LAN İzolasyonu &amp; Güvenlik Duvarı</h2><div class="mut">İstemci-istemci, SYN flood, allowlist ve özel IP/CIDR/port kuralları</div></div>
        <div class="row" style="flex-wrap:wrap">
          <span class="pill ${'$'}{ns.isolationApplied?'ok':''}">İzolasyon: ${'$'}{ns.isolationApplied?'Açık':'Kapalı'}</span>
          <span class="pill ${'$'}{ns.routerGuardApplied?'ok':''}">Koruma: ${'$'}{ns.routerGuardApplied?'Açık':'Kapalı'}</span>
          <span class="pill ${'$'}{ns.ipv6BlockedApplied?'warn':''}">IPv6: ${'$'}{ns.ipv6BlockedApplied?'Engelli':'Açık'}</span>
          ${'$'}{ns.synFloodApplied?`<span class="pill ok">SYN Koruması</span>`:''}
          ${'$'}{ns.allowlistApplied?`<span class="pill warn">Allowlist</span>`:''}
        </div>
      </div>
      <label class="chk"><input id="fw_iso" type="checkbox" ${'$'}{net.firewall.clientIsolation?'checked':''}> İstemciler arası L3 izolasyonu uygula</label>
      <label class="chk"><input id="fw_rtr" type="checkbox" ${'$'}{net.firewall.blockRouterAccess?'checked':''}> İstemcilerin yönlendirici portlarına erişimini kısıtla</label>
      <label class="chk"><input id="fw_v6" type="checkbox" ${'$'}{net.firewall.blockIpv6?'checked':''}> Hotspot IPv6 trafiğini engelle (kota/engel atlamasını önler)</label>
      <label class="chk"><input id="fw_web" type="checkbox" ${'$'}{net.firewall.allowWebPanel!==false?'checked':''}> Yerel web paneline (${'$'}{esc(net.firewall.webPanelPort||8080)}) izin ver</label>
      <label class="chk"><input id="fw_syn" type="checkbox" ${'$'}{net.firewall.synFloodProtection?'checked':''}> SYN flood / rate-limit koruması (PR_SYN_FLOOD)</label>
      <div class="row">
        <input id="fw_syn_r" type="number" min="5" max="500" value="${'$'}{net.firewall.synRatePerSec||25}" placeholder="Hız (paket/sn)" class="grow">
        <input id="fw_syn_b" type="number" min="10" max="1000" value="${'$'}{net.firewall.synBurst||50}" placeholder="Burst" class="grow">
      </div>
      <label class="chk"><input id="fw_alw" type="checkbox" ${'$'}{net.firewall.allowlistMode?'checked':''}> Allowlist modu (yalnızca DNS ve &ldquo;İzin ver&rdquo; kuralları geçer; IPv6 kapatılır)</label>
      <div style="display:flex;flex-direction:column;gap:4px">
        <label class="mut sm" for="fw_ports">Engellenecek TCP/UDP portları (virgülle, en fazla 16)</label>
        <input id="fw_ports" value="${'$'}{esc((net.firewall.blockedPorts||[]).join(', '))}" placeholder="Örn: 445, 3389">
      </div>
      <div class="row"><button onclick="saveNetwork()">Ağ ve Güvenlik Duvarını Kaydet</button></div>
      <div class="divider"></div>
      <div class="mut sm"><strong>Özel Kurallar (${'$'}{(net.firewall.rules||[]).length})</strong></div>
      ${'$'}{(net.firewall.rules||[]).map((r,i)=>`
      <div class="row between sm">
        <span><strong>${'$'}{esc(r.action==='accept'?'İzin ver':'Engelle')}</strong> ${'$'}{esc(r.name||'')} · ${'$'}{esc(r.mac||'Tümü')} → ${'$'}{esc(r.dest||'herhangi')} ${'$'}{esc((r.protocol||'any').toUpperCase())}${'$'}{r.port?':'+esc(r.port):''}</span>
        <span class="row">
          <button class="chip ${'$'}{r.enabled?'active':''}" onclick="toggleFwRule(${'$'}{i})">${'$'}{r.enabled?'Açık':'Kapalı'}</button>
          <button class="danger sm-btn" onclick="removeFwRule(${'$'}{i})">Sil</button>
        </span>
      </div>`).join('')||`<div class="mut sm">Henüz özel güvenlik duvarı kuralı yok.</div>`}
      <div class="grid">
        <input id="fwr_name" placeholder="Kural adı">
        <select id="fwr_act"><option value="drop">Engelle</option><option value="accept">İzin ver</option></select>
        <select id="fwr_proto"><option value="tcp">TCP</option><option value="udp">UDP</option><option value="both">TCP + UDP</option><option value="icmp">ICMP</option><option value="any">Herhangi</option></select>
        <select id="fwr_mac"><option value="">Tüm cihazlar</option>${'$'}{clients.map(c=>`<option value="${'$'}{esc(c.mac)}">${'$'}{esc(c.displayName)}</option>`).join('')}</select>
        <input id="fwr_dest" placeholder="Hedef IP / CIDR">
        <input id="fwr_port" placeholder="Port / 8000:8080">
      </div>
      <div class="row"><button class="tonal" onclick="addFwRule()">Özel Kural Ekle</button></div>
    </div>`:''}

    ${'$'}{showCat('routing')?`
    <div class="card">
      <div class="row between">
        <div><h2>Port Yönlendirme (DNAT)</h2><div class="mut">Dış portları MAC veya IPv4 hedefli LAN cihazına yönlendirir. Not: Mobil operatör CGNAT arkasında çalışmayabilir.</div></div>
        <span class="pill ${'$'}{ns.portForwardsApplied>0?'ok':''}">${'$'}{ns.portForwardsApplied||0} aktif</span>
      </div>
      ${'$'}{(net.portForwards||[]).map((r,i)=>`
      <div class="row between sm">
        <span><strong>${'$'}{esc(r.name||r.protocol.toUpperCase())}</strong> · ${'$'}{esc(r.protocol.toUpperCase())} ${'$'}{r.externalPort} → ${'$'}{esc(r.targetMac||r.targetIp)}:${'$'}{r.targetPort}</span>
        <span class="row">
          <button class="chip ${'$'}{r.enabled?'active':''}" onclick="togglePortForward(${'$'}{i})">${'$'}{r.enabled?'Açık':'Kapalı'}</button>
          <button class="danger sm-btn" onclick="removePortForward(${'$'}{i})">Sil</button>
        </span>
      </div>`).join('')||`<div class="mut sm">Henüz port yönlendirme kuralı yok.</div>`}
      <div class="divider"></div>
      <div class="grid">
        <input id="pf_name" placeholder="Kural adı (örn: Web)">
        <select id="pf_proto"><option value="tcp">TCP</option><option value="udp">UDP</option><option value="both">TCP + UDP</option></select>
        <input id="pf_ext" type="number" min="1" max="65535" placeholder="Dış port">
        <input id="pf_tgt" type="number" min="1" max="65535" placeholder="Hedef port">
        <select id="pf_mac"><option value="">MAC seç (önerilen)</option>${'$'}{clients.map(c=>`<option value="${'$'}{esc(c.mac)}">${'$'}{esc(c.displayName)} (${'$'}{esc(c.mac)})</option>`).join('')}</select>
        <input id="pf_ip" placeholder="veya Hedef IPv4">
        <input id="pf_src" placeholder="Kaynak arayüz (opsiyonel)">
      </div>
      <div class="row"><button class="tonal" onclick="addPortForward()">Kural Ekle</button></div>
    </div>

    <div class="card">
      <div class="row between">
        <div><h2>Statik Rotalar</h2><div class="mut">Hotspot alt ağından belirli CIDR hedefleri için özel yönlendirme tablosu (192)</div></div>
        <span class="pill ${'$'}{ns.staticRoutesApplied>0?'ok':''}">${'$'}{ns.staticRoutesApplied||0} aktif</span>
      </div>
      ${'$'}{(net.staticRoutes||[]).map((r,i)=>`
      <div class="row between sm">
        <span><strong>${'$'}{esc(r.name||r.destination)}</strong> · ${'$'}{esc(r.destination)}${'$'}{r.gateway?' via '+esc(r.gateway):''}${'$'}{r.interface?' dev '+esc(r.interface):''}</span>
        <span class="row">
          <button class="chip ${'$'}{r.enabled?'active':''}" onclick="toggleStaticRoute(${'$'}{i})">${'$'}{r.enabled?'Açık':'Kapalı'}</button>
          <button class="danger sm-btn" onclick="removeStaticRoute(${'$'}{i})">Sil</button>
        </span>
      </div>`).join('')||`<div class="mut sm">Henüz statik rota yok.</div>`}
      <div class="divider"></div>
      <div class="grid">
        <input id="sr_name" placeholder="Rota adı (örn: Ofis)">
        <input id="sr_dest" placeholder="CIDR (örn: 192.168.50.0/24)">
        <input id="sr_gw" placeholder="Ağ geçidi IPv4 (opsiyonel)">
        <input id="sr_if" placeholder="Arayüz (örn: tun0 / wlan0)">
      </div>
      <div class="row"><button class="tonal" onclick="addStaticRoute()">Rota Ekle</button></div>
    </div>`:''}

    ${'$'}{showCat('vpn')?`
    <div class="card">
      <div class="row between">
        <div><h2>Dahili WireGuard / OpenVPN</h2><div class="mut">Çekirdek WireGuard (istemci/sunucu) ve .ovpn profil içe aktarma</div></div>
        <span class="pill ${'$'}{ns.wgActive?'ok':(ns.wgKernelSupported?'':'bad')}">${'$'}{ns.wgActive?esc((ns.wgInterface||'wgpr0')+' aktif'):(ns.wgKernelSupported?'Çekirdek WG ✓':'WG Yok')}</span>
      </div>
      <div class="row" style="gap:8px;flex-wrap:wrap">
        <select id="wg_role" style="min-width:170px">
          <option value="client" ${'$'}{!net.wireguard||net.wireguard.role!=='server'?'selected':''}>İstemci (.conf)</option>
          <option value="server" ${'$'}{net.wireguard&&net.wireguard.role==='server'?'selected':''}>Sunucu (Uzaktan Erişim)</option>
        </select>
        <input id="wg_addr" value="${'$'}{esc((net.wireguard&&net.wireguard.address)||'')}" placeholder="Tünel CIDR (örn: 10.66.0.1/24)" class="grow">
        <input id="wg_port" type="number" min="0" max="65535" value="${'$'}{(net.wireguard&&net.wireguard.listenPort)||51820}" placeholder="UDP Port" style="width:110px">
      </div>
      <label class="chk"><input id="wg_auto" type="checkbox" ${'$'}{!net.wireguard||net.wireguard.autoRouteHotspot!==false?'checked':''}> İstemci modunda hotspot trafiğini otomatik yönlendir</label>
      <div class="mut sm"><strong>İstemci .conf içe aktar</strong></div>
      <textarea id="wg_conf" rows="4" placeholder="[Interface]&#10;PrivateKey = ...&#10;Address = 10.66.0.2/24&#10;&#10;[Peer]&#10;PublicKey = ...&#10;Endpoint = host:51820" style="width:100%;font-family:monospace"></textarea>
      <div class="row" style="gap:8px;flex-wrap:wrap">
        <button class="tonal" onclick="importWgConf()">.conf İçe Aktar</button>
        <button class="tonal" onclick="wgKeygenServer()">Sunucu Anahtarı Üret</button>
        <button onclick="toggleWg(true)">Kaydet / Aç</button>
        <button class="danger" onclick="toggleWg(false)">Kapat</button>
      </div>
      ${'$'}{ns.wgPublicKey?`<div class="mut sm" style="word-break:break-all">Açık anahtar: <code>${'$'}{esc(ns.wgPublicKey)}</code></div>`:''}
      <div class="divider"></div>
      <div class="mut sm"><strong>Sunucu Eşleri (${'$'}{((net.wireguard&&net.wireguard.peers)||[]).length})</strong></div>
      ${'$'}{((net.wireguard&&net.wireguard.peers)||[]).map((p,i)=>{
        const st=(ns.wgPeers||[]).find(x=>x.publicKey===p.publicKey)||{};
        return `<div class="row between sm"><span><strong>${'$'}{esc(p.name||p.publicKey.slice(0,12)+'…')}</strong> · ${'$'}{esc((p.allowedIps||[]).join(', '))} ${'$'}{(st.rxBytes||st.txBytes)?'· ↓'+Math.round((st.rxBytes||0)/1024)+'K / ↑'+Math.round((st.txBytes||0)/1024)+'K':''}</span><button class="danger sm-btn" onclick="removeWgPeer(${'$'}{i})">Sil</button></div>`;
      }).join('')||`<div class="mut sm">Henüz eş tanımlı değil.</div>`}
      <div class="grid">
        <input id="wg_pname" placeholder="Yeni cihaz adı">
        <input id="wg_pip" value="10.66.0.2/32" placeholder="İstemci CIDR">
        <input id="wg_ep" placeholder="Dış Endpoint (host:51820)">
      </div>
      <div class="row"><button class="tonal" onclick="addWgPeer()">+ Eş Ekle &amp; .conf Üret</button></div>
      <textarea id="wg_out" rows="6" readonly style="display:none;width:100%;font-family:monospace"></textarea>
      <div class="divider"></div>
      <div class="mut sm"><strong>OpenVPN (.ovpn)</strong> · ${'$'}{ns.openvpnBinaryAvailable?'Binary kurulu':'Binary yok (profil saklanır)'}</div>
      <input id="ovpn_name" value="${'$'}{esc((net.openvpn&&net.openvpn.profileName)||'profile.ovpn')}" placeholder="Profil adı" style="width:100%">
      <textarea id="ovpn_txt" rows="3" placeholder=".ovpn içeriğini yapıştır" style="width:100%;font-family:monospace"></textarea>
      <div class="row"><button class="tonal" onclick="saveOvpn()">.ovpn Kaydet</button></div>
    </div>`:''}

    ${'$'}{showCat('routing')?`
    <div class="card">
      <div class="row between">
        <div><h2>DHCP Sunucusu &amp; Rezervasyonlar</h2><div class="mut">MAC → Sabit IP rezervasyonu ve özel alt ağ / havuz (PR_DHCP)</div></div>
        <span class="pill ${'$'}{ns.dhcpServerActive?'ok':''}">${'$'}{ns.dhcpServerActive?'Aktif':'Pasif'}</span>
      </div>
      <label class="chk"><input id="dh_en" type="checkbox" ${'$'}{net.dhcp&&net.dhcp.enabled?'checked':''}> Yerel DHCP sunucusunu etkinleştir</label>
      <div class="row">
        <select id="dh_mode" class="grow">
          <option value="reservations" ${'$'}{!net.dhcp||net.dhcp.mode!=='full'?'selected':''}>Yalnızca rezervasyonlar</option>
          <option value="full" ${'$'}{net.dhcp&&net.dhcp.mode==='full'?'selected':''}>Tam havuz &amp; özel alt ağ</option>
        </select>
        <input id="dh_ls" type="number" min="300" max="86400" value="${'$'}{(net.dhcp&&net.dhcp.leaseSeconds)||3600}" placeholder="Kira (sn)" style="width:120px">
      </div>
      <div class="grid">
        <input id="dh_sub" value="${'$'}{esc((net.dhcp&&net.dhcp.customSubnet)||'')}" placeholder="Özel alt ağ (örn: 192.168.50.1/24)">
        <input id="dh_ps" value="${'$'}{esc((net.dhcp&&net.dhcp.poolStart)||'')}" placeholder="Havuz başlangıç">
        <input id="dh_pe" value="${'$'}{esc((net.dhcp&&net.dhcp.poolEnd)||'')}" placeholder="Havuz bitiş">
        <input id="dh_dns" value="${'$'}{esc((net.dhcp&&net.dhcp.dnsServer)||'')}" placeholder="Dağıtılacak DNS IPv4">
      </div>
      <div class="row"><button class="tonal" onclick="saveDhcp()">DHCP Ayarlarını Kaydet</button></div>
      <div class="divider"></div>
      <div class="mut sm"><strong>Rezervasyonlar (${'$'}{((net.dhcp&&net.dhcp.reservations)||[]).length})</strong></div>
      ${'$'}{((net.dhcp&&net.dhcp.reservations)||[]).map((r,i)=>`
      <div class="row between sm">
        <span><strong>${'$'}{esc(r.hostname||r.mac)}</strong> · ${'$'}{esc(r.mac)} → ${'$'}{esc(r.ipv4)}</span>
        <button class="danger sm-btn" onclick="removeDhcpRes(${'$'}{i})">Sil</button>
      </div>`).join('')||`<div class="mut sm">Henüz sabit IP rezervasyonu yok.</div>`}
      <div class="grid">
        <input id="dh_rmac" placeholder="MAC (aa:bb:cc:dd:ee:ff)">
        <input id="dh_rip" placeholder="Sabit IPv4">
        <input id="dh_rhost" placeholder="Cihaz adı (opsiyonel)">
      </div>
      <div class="row"><button class="tonal" onclick="addDhcpRes()">Rezervasyon Ekle</button></div>
    </div>`:''}

    ${'$'}{showCat('vpn')?`
    <div class="card">
      <div class="row between">
        <div><h2>Captive Portal / Misafir Erişim Kodu</h2><div class="mut">Karşılama/onay sayfası ve süreli voucher kodları (:8088)</div></div>
        <span class="pill ${'$'}{ns.portalActive?'ok':''}">${'$'}{ns.portalActive?'Aktif · '+(ns.portalSessionsCount||0)+' oturum':'Pasif'}</span>
      </div>
      <label class="chk"><input id="pt_en" type="checkbox" ${'$'}{net.portal&&net.portal.enabled?'checked':''}> Captive Portal etkin</label>
      <div class="row" style="gap:8px;flex-wrap:wrap">
        <select id="pt_mode" class="grow">
          <option value="clickthrough" ${'$'}{!net.portal||net.portal.mode==='clickthrough'?'selected':''}>Tek tık onay</option>
          <option value="voucher" ${'$'}{net.portal&&net.portal.mode==='voucher'?'selected':''}>Erişim kodu (Voucher)</option>
          <option value="both" ${'$'}{net.portal&&net.portal.mode==='both'?'selected':''}>Onay veya kod</option>
        </select>
        <input id="pt_dur" type="number" min="5" max="43200" value="${'$'}{(net.portal&&net.portal.sessionMinutes)||60}" placeholder="Süre (dk)" style="width:120px">
      </div>
      <div class="grid">
        <input id="pt_title" value="${'$'}{esc((net.portal&&net.portal.title)||'Misafir Wi-Fi Erişimi')}" placeholder="Portal başlığı">
        <input id="pt_msg" value="${'$'}{esc((net.portal&&net.portal.message)||'Devam etmek için koşulları onaylayın veya erişim kodunuzu girin.')}" placeholder="Karşılama mesajı">
      </div>
      <div class="row"><button class="tonal" onclick="savePortal()">Portal Ayarlarını Kaydet</button></div>
      <div class="divider"></div>
      <div class="mut sm"><strong>Erişim Kodları (${'$'}{((net.portal&&net.portal.vouchers)||[]).length})</strong></div>
      ${'$'}{((net.portal&&net.portal.vouchers)||[]).map(v=>`
      <div class="row between sm">
        <span><code>${'$'}{esc(v.code)}</code> · ${'$'}{esc(v.label||'Misafir')} · ${'$'}{v.durationMinutes} dk · ${'$'}{v.maxUses} hak</span>
        <button class="danger sm-btn" onclick="removePortalVoucher('${'$'}{esc(v.code)}')">Sil</button>
      </div>`).join('')||`<div class="mut sm">Henüz erişim kodu yok.</div>`}
      <div class="grid">
        <input id="pt_vlbl" placeholder="Etiket (örn: Misafir)">
        <input id="pt_vdur" type="number" min="1" value="60" placeholder="Dk">
        <input id="pt_vmax" type="number" min="1" value="1" placeholder="Kullanım hakkı">
      </div>
      <div class="row"><button class="tonal" onclick="genPortalVoucher()">+ Kod Üret</button></div>
      ${'$'}{(ns.portalSessions||[]).length?`<div class="divider"></div><div class="mut sm"><strong>Aktif Oturumlar (${'$'}{ns.portalSessions.length})</strong></div>`+ns.portalSessions.map(s=>`
      <div class="row between sm">
        <span>${'$'}{esc(s.mac)} (${'$'}{esc(s.ip||'')})${'$'}{s.voucherCode?' · '+esc(s.voucherCode):''}</span>
        <button class="danger sm-btn" onclick="act('/api/portal/session/revoke',{mac:'${'$'}{esc(s.mac)}'},'Oturum kesildi')">Kes</button>
      </div>`).join(''):''}
    </div>`:''}

    ${'$'}{showCat('routing')?`
    <div class="card">
      <div class="row between">
        <div><h2>Aktif DHCP Kiraları</h2><div class="mut">Android network_stack ve pocketd tarafından dağıtılan güncel kiralar</div></div>
        <span class="pill">${'$'}{(ns.dhcpLeases||[]).length} kira</span>
      </div>
      ${'$'}{(ns.dhcpLeases||[]).map(l=>`
      <div class="row between sm">
        <span><strong>${'$'}{esc(l.hostname||l.mac)}</strong> · ${'$'}{esc(l.mac)}</span>
        <span class="pill ok">${'$'}{esc(l.ipv4)}</span>
      </div>`).join('')||`<div class="mut sm">Aktif DHCP kirası kaydı bulunamadı.</div>`}
    </div>`:''}

    ${'$'}{showCat('tools')?`
    <div class="card">
      <div><h2>Ağ Araçları</h2><div class="mut">Ping, traceroute, DNS sorgusu ve Wake-on-LAN</div></div>
      <div class="row">
        <input id="tl_host" value="${'$'}{esc(S.toolHost||'1.1.1.1')}" placeholder="Hedef alan adı veya IP" class="grow" oninput="S.toolHost=this.value">
        <button class="tonal sm-btn" onclick="runNetTool('ping')" ${'$'}{S.toolBusy?'disabled':''}>Ping</button>
        <button class="tonal sm-btn" onclick="runNetTool('traceroute')" ${'$'}{S.toolBusy?'disabled':''}>Traceroute</button>
        <button class="tonal sm-btn" onclick="runNetTool('dns')" ${'$'}{S.toolBusy?'disabled':''}>DNS</button>
      </div>
      <div class="divider"></div>
      <div class="row">
        <input id="tl_mac" value="${'$'}{esc(S.toolMac||'')}" placeholder="Wake-on-LAN MAC (aa:bb:cc:dd:ee:ff)" class="grow" oninput="S.toolMac=this.value">
        <button class="tonal sm-btn" onclick="sendWol('')">Uyandır (WoL)</button>
      </div>
      ${'$'}{clients.length?`<div class="row">${'$'}{clients.slice(0,6).map(c=>`<button class="chip" onclick="S.toolMac='${'$'}{esc(c.mac)}';if(g('tl_mac'))g('tl_mac').value='${'$'}{esc(c.mac)}'">${'$'}{esc(c.displayName)}</button>`).join('')}</div>`:''}
      ${'$'}{S.toolRes?`<div class="stat"><div class="row between sm"><strong>${'$'}{esc(S.toolRes.title)}</strong><span class="mut">${'$'}{S.toolRes.durationMs||0} ms</span></div><div class="sm" style="color:${'$'}{S.toolRes.ok?'var(--ok-fg)':'var(--err-fg)'}">${'$'}{esc(S.toolRes.message||'')}</div>${'$'}{S.toolRes.output?`<pre style="white-space:pre-wrap;font-size:12px;margin:4px 0 0;overflow-x:auto">${'$'}{esc(S.toolRes.output)}</pre>`:''}</div>`:''}
    </div>

    <div class="card">
      <div class="row between">
        <div><h2>Canlı Bağlantılar (Conntrack)</h2><div class="mut">Aktif IPv4 oturumları, bayt sayaçları ve oturum kesme</div></div>
        <button class="tonal sm-btn" onclick="loadConntrack()" ${'$'}{S.ctBusy?'disabled':''}>${'$'}{S.ctBusy?'Yükleniyor…':'Bağlantıları Yükle'}</button>
      </div>
      <div class="row">
        <input id="ct_q" value="${'$'}{esc(S.ctQuery||'')}" placeholder="IP, port veya cihaz ara" class="grow" oninput="S.ctQuery=this.value">
        <select id="ct_p" style="width:100px" onchange="S.ctProto=this.value;render()">
          <option value="all" ${'$'}{S.ctProto==='all'?'selected':''}>Tümü</option>
          <option value="tcp" ${'$'}{S.ctProto==='tcp'?'selected':''}>TCP</option>
          <option value="udp" ${'$'}{S.ctProto==='udp'?'selected':''}>UDP</option>
        </select>
        <select id="ct_m" class="grow" onchange="loadConntrack(this.value)">
          <option value="" ${'$'}{!S.ctMac?'selected':''}>Tüm cihazlar</option>
          ${'$'}{clients.map(c=>`<option value="${'$'}{esc(c.mac)}" ${'$'}{S.ctMac===c.mac?'selected':''}>${'$'}{esc(c.displayName)}</option>`).join('')}
        </select>
      </div>
      ${'$'}{(()=>{
        if(!S.ctData)return `<div class="mut sm">Güncel akışları görmek için "Bağlantıları Yükle"ye tıkla.</div>`;
        if(!S.ctData.ok)return `<div class="mut sm" style="color:var(--err-fg)">${'$'}{esc(S.ctData.error||'Okunamadı')}</div>`;
        const q=(S.ctQuery||'').trim().toLowerCase();
        const rows=(S.ctData.entries||[]).filter(e=>(S.ctProto==='all'||e.protocol===S.ctProto)&&(!q||e.dstIp.includes(q)||e.srcIp.includes(q)||String(e.dstPort).includes(q)||(e.service||'').toLowerCase().includes(q)||(e.clientName||'').toLowerCase().includes(q))).slice(0,50);
        if(!rows.length)return `<div class="mut sm">Filtreye uyan aktif bağlantı yok (toplam ${'$'}{S.ctData.totalCount||0}).</div>`;
        return `<div class="mut sm">${'$'}{rows.length} / ${'$'}{S.ctData.totalCount||rows.length} aktif akış</div>`+rows.map(e=>`
        <div class="row between sm" style="gap:8px">
          <div class="grow"><strong>${'$'}{esc(e.dstIp)}:${'$'}{e.dstPort}${'$'}{e.service?' · '+esc(e.service):''}</strong><div class="mut sm">${'$'}{esc(e.clientName||e.srcIp)} (${'$'}{esc(e.srcIp)}:${'$'}{e.srcPort}) · ${'$'}{esc(e.protocol.toUpperCase())} ${'$'}{esc(e.state)}${'$'}{(e.txBytes+e.rxBytes)>0?' · ↓ '+fmtB(e.rxBytes)+' ↑ '+fmtB(e.txBytes):' · TTL '+e.ttlSeconds+'s'}</div></div>
          <button class="danger sm-btn" onclick="killConntrack('${'$'}{esc(e.protocol)}','${'$'}{esc(e.srcIp)}',${'$'}{e.srcPort},'${'$'}{esc(e.dstIp)}',${'$'}{e.dstPort},'')">Kes</button>
        </div>`).join('');
      })()}
    </div>

    ${'$'}{ttl&&ttl.capabilities?`
    <div class="card">
      <div class="row between">
        <div><h2>Genel Hotspot TTL &amp; Hop-Limit</h2><div class="mut">${'$'}{esc(ttl.capabilities.ipv4Backend)} · Varsayılan kapalı</div></div>
        <button class="tonal" onclick="act('/api/ttl/global',{ipv4Enabled:g('g_v4_en').checked,ipv4Ttl:+g('g_v4_val').value||65,ipv6Enabled:g('g_v6_en').checked,ipv6HopLimit:+g('g_v6_val').value||65},'TTL güncellendi')">Genel TTL Uygula</button>
      </div>
      <div class="grid">
        <div class="stat">
          <div class="row between"><strong>IPv4 TTL</strong><input type="checkbox" id="g_v4_en" ${'$'}{ttl.ipv4Enabled?'checked':''} ${'$'}{ttl.capabilities.ipv4Supported?'':'disabled'}></div>
          <div class="mut sm">${'$'}{esc(ttl.capabilities.ipv4Reason)}</div>
          <input id="g_v4_val" type="number" min="1" max="255" value="${'$'}{ttl.ipv4Ttl}" ${'$'}{ttl.capabilities.ipv4Supported?'':'disabled'}>
        </div>
        <div class="stat">
          <div class="row between"><strong>IPv6 Hop-Limit</strong><input type="checkbox" id="g_v6_en" ${'$'}{ttl.ipv6Enabled?'checked':''} ${'$'}{ttl.capabilities.ipv6Supported?'':'disabled'}></div>
          <div class="mut sm">${'$'}{esc(ttl.capabilities.ipv6Reason)}</div>
          <input id="g_v6_val" type="number" min="1" max="255" value="${'$'}{ttl.ipv6HopLimit}" ${'$'}{ttl.capabilities.ipv6Supported?'':'disabled'}>
        </div>
      </div>
    </div>`:''}`:''}`;
  }

  if(S.tab==='system'){
    const unk=!!d.unknownClientBlock;
    const cm=d.coreModule;
    bodyHtml=`
    ${'$'}{cm?`
    <div class="card">
      <div class="row between">
        <div><h2>Core Modül &amp; Başlangıç Servisi</h2><div class="mut">${'$'}{esc(cm.rootManager)}${'$'}{cm.installed?` · Core v${'$'}{esc(cm.version||'?')}`:' · Kurulu değil'}</div></div>
        <div class="row">
          <span class="pill ${'$'}{cm.pocketdRunning?'ok':'err'}">pocketd: ${'$'}{cm.pocketdRunning?`PID ${'$'}{cm.pocketdPid}`:'Kapalı'}</span>
          <span class="pill ${'$'}{cm.pocketTtlRunning?'ok':''}">pocket_ttl: ${'$'}{cm.pocketTtlRunning?'Aktif':'Pasif'}</span>
        </div>
      </div>
      ${'$'}{cm.disabled?`<div class="mut sm" style="color:var(--err-fg)">Modül devre dışı bırakılmış.</div>`:''}
      ${'$'}{cm.updatePending?`<div class="mut sm" style="color:var(--warn-fg)">Güncelleme bekliyor; telefonu yeniden başlatın.</div>`:''}
      ${'$'}{cm.errBytes>0?`<div class="mut sm" style="color:var(--err-fg)">pocketd.err boş değil (${'$'}{cm.errBytes} bayt).</div>`:''}
      <div class="row">
        <button class="tonal" onclick="act('/api/core/restart',{})" ${'$'}{cm.installed&&!cm.disabled?'':'disabled'}>Servisi Yeniden Başlat</button>
      </div>
    </div>`:''}
    <div class="card">
      <div class="row between">
        <div><h2>Bilinmeyen Cihaz Politikası</h2><div class="mut">Hotspot'a ilk kez bağlanan MAC adreslerini arka planda (pocketd) algıla / engelle</div></div>
        <span class="pill ${'$'}{unk?'warn':''}">${'$'}{unk?'Otomatik Engel Açık':'Sadece Bildir'}</span>
      </div>
      <div class="row">
        <button class="${'$'}{unk?'tonal':'danger'}" onclick="act('/api/unknown-block',{enabled:${'$'}{!unk}})">${'$'}{unk?'Otomatik Engellemeyi Kapat':'Otomatik Engellemeyi Aç'}</button>
      </div>
      ${'$'}{(d.unknownEvents&&d.unknownEvents.length)?`
      <div class="divider"></div>
      <div class="modal-sec-title">Son Algılanan Cihazlar</div>
      ${'$'}{[...d.unknownEvents].slice(-5).reverse().map(ev=>`
      <div class="row between sm">
        <span><strong>${'$'}{esc(ev.mac)}</strong> · ${'$'}{esc(ev.ip)}</span>
        <span class="row">
          <span class="pill ${'$'}{ev.blocked?'err':'warn'}">${'$'}{ev.blocked?'Otomatik engellendi':'Algılandı'}</span>
          <span class="mut">${'$'}{esc(ev.seenAtMillis?new Date(ev.seenAtMillis).toLocaleString():'')}</span>
        </span>
      </div>`).join('')}`:''}
    </div>
    <div class="card">
      <h2>Yedekleme &amp; Geri Yükleme</h2>
      <div class="mut">Cihaz adları, profiller, zaman planları, ortak kota, TTL ve ağ politikası JSON olarak indirilir.</div>
      <div class="row">
        <a class="btn" href="/api/backup?counters=1">Yedek İndir (Sayaçlarla)</a>
        <a class="btn tonal" href="/api/backup?counters=0">Yedek İndir (Sadece Ayarlar)</a>
      </div>
      <div class="divider"></div>
      <div class="modal-sec-title">JSON Yedekten Geri Yükle</div>
      <div class="row">
        <input id="bk_file" type="file" accept=".json,application/json" class="grow">
        <button class="danger" onclick="restoreBackup()">Geri Yükle</button>
      </div>
    </div>
    <div class="card">
      <h2>Veri Dışa Aktarma</h2>
      <div class="mut">Saatlik, günlük ve cihaz bazlı kullanım verilerini CSV dosyası olarak indir.</div>
      <div class="row"><a class="btn tonal" href="/api/usage.csv">Kullanım CSV İndir</a></div>
    </div>
    <div class="card">
      <h2>Acil Kurtarma — Tüm Kuralları Kaldır</h2>
      <div class="mut">Tüm hız/kota/engel profillerini ve Pocket Router ağ kurallarını temizleyip hotspot'u varsayılan davranışa döndürür. Cihaz adları, web parolası ve kullanım geçmişi korunur.</div>
      <div class="row"><button class="danger" onclick="clearAllPolicies()">Tüm Kuralları Kaldır</button></div>
    </div>
    ${'$'}{(()=>{
      const al=(d.network&&d.network.alerts)||{enabled:false,webhookUrl:'',notifyQuota80:true,notifyQuota100:true,notifyUnknownClient:true,notifyWanFailover:true};
      return `<div class="card">
        <div class="row between">
          <div><h2>Olay Bildirimleri &amp; Webhook</h2><div class="mut">Kota eşiği (%80/%100), bilinmeyen cihaz ve WAN failover uyarıları</div></div>
          <span class="pill ${'$'}{al.enabled?'ok':''}">${'$'}{al.enabled?'Webhook Açık':'Yerel'}</span>
        </div>
        <label class="chk"><input id="al_en" type="checkbox" ${'$'}{al.enabled?'checked':''}> Webhook gönderimini etkinleştir</label>
        <div class="row">
          <input id="al_url" value="${'$'}{esc(al.webhookUrl||'')}" placeholder="https://discord.com/api/webhooks/..." class="grow">
          <button class="tonal sm-btn" onclick="testWebhook()">Test Gönder</button>
        </div>
        <div class="day-row">
          <label class="day-lbl"><input id="al_q80" type="checkbox" ${'$'}{al.notifyQuota80!==false?'checked':''}> Kota %80</label>
          <label class="day-lbl"><input id="al_q100" type="checkbox" ${'$'}{al.notifyQuota100!==false?'checked':''}> Kota %100</label>
          <label class="day-lbl"><input id="al_unk" type="checkbox" ${'$'}{al.notifyUnknownClient!==false?'checked':''}> Bilinmeyen cihaz</label>
          <label class="day-lbl"><input id="al_wan" type="checkbox" ${'$'}{al.notifyWanFailover!==false?'checked':''}> WAN failover</label>
        </div>
        <div class="row">
          <button class="tonal" onclick="saveAlerts()">Bildirim Ayarlarını Kaydet</button>
          <button class="tonal sm-btn" onclick="loadAlerts()" ${'$'}{S.alertsBusy?'disabled':''}>Son Uyarıları Yükle</button>
          <button class="danger sm-btn" onclick="clearAlerts()">Temizle</button>
        </div>
        ${'$'}{(()=>{
          if(!S.alertsData)return '';
          if(!S.alertsData.ok)return `<div class="mut sm" style="color:var(--err-fg)">${'$'}{esc(S.alertsData.error||'Okunamadı')}</div>`;
          const list=(S.alertsData.entries||[]).slice(0,15);
          if(!list.length)return `<div class="mut sm">Henüz uyarı olayı yok.</div>`;
          return list.map(ev=>`<div class="row between sm"><span><span class="pill ${'$'}{ev.severity==='error'?'err':(ev.severity==='warn'?'warn':'ok')}">${'$'}{esc(ev.kind)}</span> <strong>${'$'}{esc(ev.title)}</strong> · ${'$'}{esc(ev.message)}</span><span class="mut">${'$'}{ev.webhookSent?'✓':''}</span></div>`).join('');
        })()}
      </div>`;
    })()}
    <div class="card">
      <div class="row between">
        <div><h2>Yerel İşlem Günlüğü</h2><div class="mut">Yalnızca bu telefonda saklanan son politika, sıfırlama ve kurtarma işlemleri</div></div>
        <button class="tonal sm-btn" onclick="act('/api/audit/clear',{},'Günlük temizlendi')">Günlüğü Temizle</button>
      </div>
      ${'$'}{d.pocketdErrTail?`<div class="divider"></div><div class="modal-sec-title" style="color:var(--err-fg)">pocketd.err</div><pre style="white-space:pre-wrap;font-size:12px;color:var(--err-fg);margin:0">${'$'}{esc(d.pocketdErrTail)}</pre>`:''}
      ${'$'}{(d.auditLog&&d.auditLog.length)?`
      <div class="divider"></div>
      ${'$'}{d.auditLog.slice(0,25).map(ev=>`
      <div class="row between sm" style="align-items:flex-start;gap:8px">
        <span><span class="pill ${'$'}{!ev.success?'err':(ev.source==='Web'?'warn':'ok')}">${'$'}{esc(ev.source)}</span> <strong>${'$'}{esc(ev.action)}</strong>${'$'}{ev.detail?' · '+esc(ev.detail):''}</span>
        <span class="mut" style="white-space:nowrap">${'$'}{esc(ev.timestampMillis?new Date(ev.timestampMillis).toLocaleString():'')}</span>
      </div>`).join('')}`:'<div class="mut sm" style="margin-top:8px">Henüz kaydedilmiş bir işlem yok.</div>'}
    </div>`;
  }

  let modalHtml='';
  if(S.manageMac){
    const mc=clients.find(c=>c.mac===S.manageMac);
    if(mc){
      const mq=mc.quota;const mrl=mc.rateLimit;const mto=mc.ttlOverride;
      const mr=mc.rules||{throttleMbps:1,blockUntilEpoch:0,schedule:{enabled:false,mode:'block',startTime:'23:00',endTime:'07:00',days:'1234567',throttleMbps:1}};
      const sc=mr.schedule||{enabled:false,mode:'block',startTime:'23:00',endTime:'07:00',days:'1234567',throttleMbps:1};
      const md=mc.dnsOverride||{mode:'inherit',server:''};
      const dayLabels=[['1','Pzt'],['2','Sal'],['3','Çar'],['4','Per'],['5','Cum'],['6','Cmt'],['7','Paz']];
      modalHtml=`
      <div class="modal-overlay" onclick="if(event.target===this)closeManage()">
        <div class="modal-card">
          <div class="modal-header">
            <div>
              <h2>${'$'}{esc(mc.displayName)}</h2>
              <div class="mut sm">${'$'}{esc(mc.address)} · ${'$'}{esc(mc.mac)}</div>
              ${'$'}{mc.wifiStation&&mc.wifiStation.summary?`<div class="mut sm">Wi-Fi: ${'$'}{esc(mc.wifiStation.summary)}</div>`:''}
            </div>
            <button class="close-btn" onclick="closeManage()">&times;</button>
          </div>

          <div class="modal-sec">
            <div class="row between">
              <div class="modal-sec-title">Cihaz Adı</div>
              <button class="tonal sm-btn" onclick="sendWol('${'$'}{esc(mc.mac)}')">Uyandır (WoL)</button>
            </div>
            <div class="row">
              <input id="m_name" value="${'$'}{esc(mc.customName||mc.name||'')}" placeholder="Cihaz adı" class="grow">
              <button class="tonal" onclick="act('/api/client/name',{mac:'${'$'}{esc(mc.mac)}',name:g('m_name').value},'Ad kaydedildi')">Adı Kaydet</button>
            </div>
          </div>

          <div class="modal-sec">
            <div class="row between">
              <div class="modal-sec-title">Aktif Bağlantılar</div>
              <button class="tonal sm-btn" onclick="loadModalConntrack('${'$'}{esc(mc.mac)}')">Yenile</button>
            </div>
            ${'$'}{(()=>{
              if(S.ctModalMac!==mc.mac||!S.ctModalData)return `<div class="mut sm">Bu cihazın akışlarını görmek için "Yenile"ye tıkla.</div>`;
              if(!S.ctModalData.ok)return `<div class="mut sm" style="color:var(--err-fg)">${'$'}{esc(S.ctModalData.error||'Okunamadı')}</div>`;
              const list=(S.ctModalData.entries||[]).slice(0,12);
              if(!list.length)return `<div class="mut sm">Aktif IPv4 bağlantısı yok.</div>`;
              return list.map(e=>`<div class="row between sm"><span><strong>${'$'}{esc(e.dstIp)}:${'$'}{e.dstPort}</strong> · ${'$'}{esc(e.protocol.toUpperCase())} ${'$'}{esc(e.state)}${'$'}{(e.txBytes+e.rxBytes)>0?' · ↓ '+fmtB(e.rxBytes)+' ↑ '+fmtB(e.txBytes):''}</span><button class="danger sm-btn" onclick="killConntrack('${'$'}{esc(e.protocol)}','${'$'}{esc(e.srcIp)}',${'$'}{e.srcPort},'${'$'}{esc(e.dstIp)}',${'$'}{e.dstPort},'${'$'}{esc(mc.mac)}')">Kes</button></div>`).join('');
            })()}
          </div>

          <div class="modal-sec">
            <div class="modal-sec-title">Süreli Engelleme</div>
            ${'$'}{mc.isTimedBlocked&&mr.blockUntilEpoch?`<div class="mut sm" style="color:var(--err-fg)">Bitiş: ${'$'}{esc(new Date(mr.blockUntilEpoch*1000).toLocaleString())}</div>`:''}
            <div class="row">
              <button class="danger sm-btn" onclick="act('/api/client/timed-block',{mac:'${'$'}{esc(mc.mac)}',address:'${'$'}{esc(mc.address)}',tcPreference:${'$'}{mc.tcPreference},durationMinutes:15})">15 dk</button>
              <button class="danger sm-btn" onclick="act('/api/client/timed-block',{mac:'${'$'}{esc(mc.mac)}',address:'${'$'}{esc(mc.address)}',tcPreference:${'$'}{mc.tcPreference},durationMinutes:60})">1 saat</button>
              <button class="danger sm-btn" onclick="act('/api/client/timed-block',{mac:'${'$'}{esc(mc.mac)}',address:'${'$'}{esc(mc.address)}',tcPreference:${'$'}{mc.tcPreference},durationMinutes:120})">2 saat</button>
              <button class="tonal sm-btn" onclick="act('/api/client/timed-block',{mac:'${'$'}{esc(mc.mac)}',address:'${'$'}{esc(mc.address)}',tcPreference:${'$'}{mc.tcPreference},blockUntilEpoch:0})">Kaldır</button>
            </div>
          </div>

          <div class="modal-sec">
            <div class="row between">
              <div class="modal-sec-title">Hız Sınırı (${'$'}{speedLabel()})</div>
              <div class="row">
                <button class="chip ${'$'}{S.speedUnit==='mbps'?'active':''}" onclick="setSpeedUnit('mbps')">Mbit/s</button>
                <button class="chip ${'$'}{S.speedUnit==='mbs'?'active':''}" onclick="setSpeedUnit('mbs')">MB/s</button>
              </div>
            </div>
            <div class="row">
              <input id="m_dl" type="number" step="${'$'}{S.speedUnit==='mbs'?'0.1':'1'}" min="0" max="${'$'}{S.speedUnit==='mbs'?'125':'1000'}" value="${'$'}{mrl?fromMbps(mrl.downloadMbps):''}" placeholder="İndirme ${'$'}{speedLabel()}" class="grow">
              <input id="m_ul" type="number" step="${'$'}{S.speedUnit==='mbs'?'0.1':'1'}" min="0" max="${'$'}{S.speedUnit==='mbs'?'125':'1000'}" value="${'$'}{mrl?fromMbps(mrl.uploadMbps):''}" placeholder="Yükleme ${'$'}{speedLabel()}" class="grow">
              <button onclick="act('/api/client/speed',{mac:'${'$'}{esc(mc.mac)}',address:'${'$'}{esc(mc.address)}',tcPreference:${'$'}{mc.tcPreference},downloadMbps:toMbps(g('m_dl').value,0),uploadMbps:toMbps(g('m_ul').value,0)})">Uygula</button>
              ${'$'}{mrl?`<button class="tonal" onclick="act('/api/client/speed',{mac:'${'$'}{esc(mc.mac)}',address:'${'$'}{esc(mc.address)}',tcPreference:${'$'}{mc.tcPreference},remove:true})">Kaldır</button>`:''}
            </div>
          </div>

          <div class="modal-sec">
            <div class="modal-sec-title">Trafik Kotası</div>
            <div class="row">
              <select id="m_qp" style="width:auto" onchange="g('m_custom_dates').style.display=this.value==='custom'?'flex':'none'">
                <option value="daily" ${'$'}{mq&&mq.period==='daily'?'selected':''}>Günlük</option>
                <option value="weekly" ${'$'}{mq&&mq.period==='weekly'?'selected':''}>Haftalık</option>
                <option value="monthly" ${'$'}{mq&&mq.period==='monthly'?'selected':''}>Aylık</option>
                <option value="custom" ${'$'}{mq&&mq.period==='custom'?'selected':''}>Özel tarih</option>
                <option value="total" ${'$'}{mq&&mq.period==='total'?'selected':''}>Toplam</option>
              </select>
              <select id="m_qa" style="width:auto" onchange="g('m_qthr_wrap').style.display=this.value==='throttle'?'flex':'none'">
                <option value="block" ${'$'}{!mq||mq.action==='block'?'selected':''}>İnterneti kes</option>
                <option value="throttle" ${'$'}{mq&&mq.action==='throttle'?'selected':''}>Hızı düşür</option>
                <option value="warn" ${'$'}{mq&&mq.action==='warn'?'selected':''}>Yalnızca uyar</option>
              </select>
              <input id="m_qm" type="number" min="1" value="${'$'}{mq?(mq.quotaBytes%1073741824===0?mq.quotaBytes/1073741824:Math.round(mq.quotaBytes/1048576)):10}" class="grow">
              <select id="m_qu" style="width:auto">
                <option value="GB" ${'$'}{!mq||mq.quotaBytes%1073741824===0?'selected':''}>GB</option>
                <option value="MB" ${'$'}{mq&&mq.quotaBytes%1073741824!==0?'selected':''}>MB</option>
              </select>
            </div>
            <div class="row" id="m_qthr_wrap" style="display:${'$'}{mq&&mq.action==='throttle'?'flex':'none'}">
              <span class="mut sm">Kota sonrası hız (Mbit/s):</span>
              <input id="m_qthr" type="number" min="1" max="1000" value="${'$'}{mr.throttleMbps||1}" style="width:100px">
            </div>
            <div class="row" id="m_custom_dates" style="display:${'$'}{mq&&mq.period==='custom'?'flex':'none'}">
              <input id="m_qstart" type="date" value="${'$'}{esc(mq?.periodStartDate||new Date().toISOString().slice(0,10))}" class="grow">
              <input id="m_qend" type="date" value="${'$'}{esc(mq?.periodEndDate||new Date().toISOString().slice(0,10))}" class="grow">
            </div>
            <div class="row">
              <button onclick="saveClientQuota('${'$'}{esc(mc.mac)}','${'$'}{esc(mc.address)}',${'$'}{mc.tcPreference})">Kotayı Kaydet</button>
              ${'$'}{mq?`<button class="tonal" onclick="act('/api/client/quota',{op:'reset',mac:'${'$'}{esc(mc.mac)}',address:'${'$'}{esc(mc.address)}',tcPreference:${'$'}{mc.tcPreference}})">Sıfırla</button><button class="danger" onclick="act('/api/client/quota',{op:'remove',mac:'${'$'}{esc(mc.mac)}',address:'${'$'}{esc(mc.address)}',tcPreference:${'$'}{mc.tcPreference}})">Kaldır</button>`:''}
            </div>
          </div>

          <div class="modal-sec">
            <div class="modal-sec-title">Zaman Planı</div>
            <label class="chk"><input id="m_sc_en" type="checkbox" ${'$'}{sc.enabled?'checked':''}> Zaman aralığına göre kural etkin</label>
            <div class="row">
              <select id="m_sc_mode" style="width:auto" onchange="g('m_sc_thr_wrap').style.display=this.value==='throttle'?'flex':'none'">
                <option value="block" ${'$'}{sc.mode!=='throttle'?'selected':''}>Engelle</option>
                <option value="throttle" ${'$'}{sc.mode==='throttle'?'selected':''}>Hızı düşür</option>
              </select>
              <input id="m_sc_start" type="time" value="${'$'}{esc(sc.startTime||'23:00')}" class="grow">
              <input id="m_sc_end" type="time" value="${'$'}{esc(sc.endTime||'07:00')}" class="grow">
            </div>
            <div class="row" id="m_sc_thr_wrap" style="display:${'$'}{sc.mode==='throttle'?'flex':'none'}">
              <span class="mut sm">Planlı hız (Mbit/s):</span>
              <input id="m_sc_thr" type="number" min="1" max="1000" value="${'$'}{sc.throttleMbps||1}" style="width:100px">
            </div>
            <div class="day-row">
              ${'$'}{dayLabels.map(([v,lbl])=>`<label class="day-lbl"><input class="m_day" type="checkbox" value="${'$'}{v}" ${'$'}{(sc.days||'1234567').includes(v)?'checked':''}>${'$'}{lbl}</label>`).join('')}
            </div>
            <div class="row"><button class="tonal" onclick="saveClientSchedule('${'$'}{esc(mc.mac)}','${'$'}{esc(mc.address)}',${'$'}{mc.tcPreference})">Zaman Planını Kaydet</button></div>
          </div>

          <div class="modal-sec">
            <div class="modal-sec-title">Cihaza Özel DNS</div>
            <div class="row">
              <select id="m_dns_m" style="width:auto">
                <option value="inherit" ${'$'}{md.mode==='inherit'?'selected':''}>Genel ayarı izle</option>
                <option value="custom" ${'$'}{md.mode==='custom'?'selected':''}>Özel DNS</option>
                <option value="bypass" ${'$'}{md.mode==='bypass'?'selected':''}>Muaf</option>
              </select>
              <input id="m_dns_s" value="${'$'}{esc(md.server||'')}" placeholder="Örn: 1.1.1.1" class="grow">
              <button class="tonal" onclick="saveClientDns('${'$'}{esc(mc.mac)}')">DNS Kaydet</button>
            </div>
          </div>

          <div class="modal-sec">
            <div class="modal-sec-title">Cihaz Önceliği (QoS)</div>
            <div class="row">
              <select id="m_qos_p" class="grow">
                <option value="high" ${'$'}{mc.qosPriority==='high'?'selected':''}>Yüksek öncelik (EF)</option>
                <option value="normal" ${'$'}{!mc.qosPriority||mc.qosPriority==='normal'?'selected':''}>Normal öncelik</option>
                <option value="low" ${'$'}{mc.qosPriority==='low'?'selected':''}>Düşük öncelik (CS1)</option>
              </select>
              <button class="tonal" onclick="saveClientQos('${'$'}{esc(mc.mac)}')">Öncelik Kaydet</button>
            </div>
          </div>

          <div class="modal-sec">
            <div class="modal-sec-title">Cihaz Grubu &amp; Allowlist</div>
            <div class="row">
              <select id="m_grp_id" class="grow">
                <option value="" ${'$'}{!mc.groupId?'selected':''}>Grup yok</option>
                ${'$'}{(S.data?.network?.groups||[]).map(gr=>`<option value="${'$'}{esc(gr.id)}" ${'$'}{mc.groupId===gr.id?'selected':''}>${'$'}{esc(gr.name)}</option>`).join('')}
              </select>
              <button class="tonal" onclick="saveClientGroup('${'$'}{esc(mc.mac)}')">Grup Kaydet</button>
            </div>
            <label class="chk" style="margin-top:6px"><input type="checkbox" ${'$'}{mc.inAllowlist?'checked':''} onchange="toggleClientAllowlist('${'$'}{esc(mc.mac)}',this.checked)"> Allowlist modu (yalnızca DNS ve &ldquo;İzin ver&rdquo; kuralları)</label>
          </div>

          <div class="modal-sec">
            <div class="modal-sec-title">Cihaz VPN Politikası</div>
            <div class="row">
              <select id="m_vpn_a" class="grow">
                <option value="inherit" ${'$'}{!mc.vpnAction||mc.vpnAction==='inherit'?'selected':''}>Genel ayarı izle</option>
                <option value="vpn" ${'$'}{mc.vpnAction==='vpn'?'selected':''}>VPN'den geçir</option>
                <option value="bypass" ${'$'}{mc.vpnAction==='bypass'?'selected':''}>VPN'den muaf</option>
              </select>
              <button class="tonal" onclick="saveClientVpn('${'$'}{esc(mc.mac)}')">VPN Kaydet</button>
            </div>
          </div>

          <div class="modal-sec">
            <div class="modal-sec-title">Cihaza Özel TTL / Hop-Limit</div>
            <div class="row">
              <select id="m_t4m" style="width:auto">
                <option value="inherit" ${'$'}{mto.ipv4Mode==='inherit'?'selected':''}>IPv4: Genel</option>
                <option value="custom" ${'$'}{mto.ipv4Mode==='custom'?'selected':''}>IPv4: Özel</option>
                <option value="bypass" ${'$'}{mto.ipv4Mode==='bypass'?'selected':''}>IPv4: Hariç</option>
              </select>
              <input id="m_t4v" type="number" min="1" max="255" value="${'$'}{mto.ipv4Ttl}" style="width:80px">
              <select id="m_t6m" style="width:auto">
                <option value="inherit" ${'$'}{mto.ipv6Mode==='inherit'?'selected':''}>IPv6: Genel</option>
                <option value="custom" ${'$'}{mto.ipv6Mode==='custom'?'selected':''}>IPv6: Özel</option>
                <option value="bypass" ${'$'}{mto.ipv6Mode==='bypass'?'selected':''}>IPv6: Hariç</option>
              </select>
              <input id="m_t6v" type="number" min="1" max="255" value="${'$'}{mto.ipv6HopLimit}" style="width:80px">
            </div>
            <div class="row">
              <button class="tonal" onclick="act('/api/client/ttl',{mac:'${'$'}{esc(mc.mac)}',ipv4Mode:g('m_t4m').value,ipv4Ttl:+g('m_t4v').value||65,ipv6Mode:g('m_t6m').value,ipv6HopLimit:+g('m_t6v').value||65})">TTL Kaydet</button>
            </div>
          </div>
        </div>
      </div>`;
    }
  }

  root.innerHTML=headerHtml+bodyHtml+modalHtml;
}
init();
</script>
</body>
</html>
        """.trimIndent()
    }
}
