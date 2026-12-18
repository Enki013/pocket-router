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
) {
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
    private var previousSnapshot: LiveTrafficSnapshot? = null
    @Volatile
    private var cachedHotspotRate: LiveTrafficRate? = null
    @Volatile
    private var cachedWanRate: LiveTrafficRate? = null
    @Volatile
    private var cachedClientRates: Map<String, LiveTrafficRate> = emptyMap()

    fun start() {
        val bindAddress = InetAddress.getByName(endpoint.ipAddress)
        val socket = ServerSocket(port, 50, bindAddress)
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
                    writeJson(
                        out,
                        200,
                        JSONObject().put("ok", true),
                        extraHeaders = listOf("Set-Cookie: pr_session=; HttpOnly; SameSite=Strict; Path=/; Max-Age=0"),
                    )
                }

                request.method == "GET" && request.path == "/api/state" -> {
                    writeJson(out, 200, buildStateJson(forceScan = false))
                }

                request.method == "POST" && request.path == "/api/scan" -> {
                    writeJson(out, 200, buildStateJson(forceScan = true))
                }

                request.method == "POST" && request.path == "/api/client/name" -> {
                    handleSetClientName(out, request.body)
                }

                request.method == "POST" && request.path == "/api/client/block" -> {
                    handleBlockClient(out, request.body)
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
        writeJson(
            out,
            200,
            JSONObject().put("ok", true).put("csrfToken", csrf),
            extraHeaders = listOf("Set-Cookie: pr_session=$sid; HttpOnly; SameSite=Strict; Path=/"),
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

        val clientsArray = JSONArray()
        currentScan.hotspotClients.forEach { client ->
            val mac = client.mac.lowercase()
            val policy = states[mac]
            val rateLimit = savedLimits[mac] ?: policy?.rateLimit
            val rate = cachedClientRates[mac]
            val traffic = live?.clientTraffic?.get(mac)
            val ttlOverride = ttlState?.clientOverrides?.get(mac) ?: ClientTtlOverride(mac)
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
            .put("ttl", ttlJson)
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
        if (result.success) onStateMutated()
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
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
                    val speed = savedLimits[mac] ?: existing?.rateLimit
                    QuotaManager.setQuota(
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
                }
            }
        }
        if (result.success) onStateMutated()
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
        writeJson(
            out,
            if (result.success) 200 else 400,
            JSONObject().put("ok", result.success).put("message", result.message),
        )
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

        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 65_536) ?: 0
        val bodyBytes = ByteArray(contentLength)
        var read = 0
        while (read < contentLength) {
            val count = input.read(bodyBytes, read, contentLength - read)
            if (count <= 0) break
            read += count
        }
        val body = String(bodyBytes, 0, read, StandardCharsets.UTF_8)
        return HttpRequest(method, path, headers, cookies, body)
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
:root{color-scheme:dark light;--bg:#121318;--card:#1b1b21;--card2:#202027;--card3:#2b2a33;--fg:#e4e1e9;--mut:#c8c5d0;--bd:#47454f;--pri:#adc6ff;--pri-fg:#102f68;--sec-c:#3f4759;--sec-fg:#dbe2f9;--err-c:#93000a;--err-fg:#ffdad6;--ok-c:#005322;--ok-fg:#98f6ac;--rad:16px;--rad-xl:24px}
@media(prefers-color-scheme:light){:root{--bg:#fdf8ff;--card:#ffffff;--card2:#f3edf7;--card3:#ece6f0;--fg:#1d1b20;--mut:#49454f;--bd:#cac4d0;--pri:#435e9c;--pri-fg:#ffffff;--sec-c:#e0e2ec;--sec-fg:#191c23;--err-c:#ffdad6;--err-fg:#410002;--ok-c:#98f6ac;--ok-fg:#00210a}}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--fg);font:14px/1.5 system-ui,-apple-system,sans-serif;padding:16px}
.wrap{max-width:820px;margin:0 auto;display:flex;flex-direction:column;gap:16px}
.card{background:var(--card);border:1px solid var(--bd);border-radius:var(--rad-xl);padding:20px}
.row{display:flex;align-items:center;gap:10px;flex-wrap:wrap}.between{justify-content:space-between}.grow{flex:1;min-width:140px}
h1{font-size:22px;font-weight:700;margin:0;color:var(--fg)}h2{font-size:16px;font-weight:600;margin:0;color:var(--fg)}h3{font-size:15px;font-weight:600;margin:0;color:var(--fg)}
.mut{color:var(--mut);font-size:13px}
.pill{padding:5px 12px;border-radius:999px;font-size:12px;font-weight:600;background:var(--sec-c);color:var(--sec-fg)}
.pill.ok{background:var(--ok-c);color:var(--ok-fg)}.pill.err{background:var(--err-c);color:var(--err-fg)}
button{border:0;border-radius:999px;padding:9px 18px;font:600 13px inherit;cursor:pointer;background:var(--pri);color:var(--pri-fg);transition:opacity .15s}
button.tonal{background:var(--sec-c);color:var(--sec-fg)}button.danger{background:var(--err-c);color:var(--err-fg)}
button:disabled{opacity:.4;cursor:not-allowed}
input,select{width:100%;padding:9px 12px;border-radius:12px;border:1px solid var(--bd);background:var(--card2);color:var(--fg);font:14px inherit}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:12px}
.stat{background:var(--card2);border-radius:var(--rad);padding:14px;display:flex;flex-direction:column;gap:4px}
.bar{height:6px;background:var(--card3);border-radius:999px;overflow:hidden;margin:6px 0}
.bar>i{display:block;height:100%;background:var(--pri)}.bar.over>i{background:var(--err-fg)}
.client-item{background:var(--card2);border-radius:var(--rad);padding:16px;display:flex;flex-direction:column;gap:12px}
.toast{position:fixed;bottom:20px;left:50%;transform:translateX(-50%);background:var(--card3);border:1px solid var(--bd);padding:10px 20px;border-radius:999px;font-size:13px;display:none;z-index:200}
.modal-overlay{position:fixed;top:0;left:0;right:0;bottom:0;background:rgba(0,0,0,.65);backdrop-filter:blur(4px);display:flex;align-items:center;justify-content:center;padding:16px;z-index:100}
.modal-card{background:var(--card);border:1px solid var(--bd);border-radius:var(--rad-xl);padding:22px;max-width:520px;width:100%;max-height:90vh;overflow-y:auto;display:flex;flex-direction:column;gap:16px;box-shadow:0 12px 36px rgba(0,0,0,.4)}
.modal-header{display:flex;align-items:center;justify-content:space-between;border-bottom:1px solid var(--bd);padding-bottom:12px}
.close-btn{background:transparent;color:var(--mut);font-size:22px;padding:2px 8px;border-radius:8px;line-height:1;border:0;cursor:pointer}
.close-btn:hover{background:var(--card3);color:var(--fg)}
.modal-sec{border-top:1px solid var(--bd);padding-top:12px;display:flex;flex-direction:column;gap:8px}
.modal-sec-title{font-size:13px;font-weight:600;color:var(--mut);text-transform:uppercase;letter-spacing:0.4px}
</style>
</head>
<body>
<div class="wrap" id="app"><div class="card">Yükleniyor…</div></div>
<div class="toast" id="toast"></div>
<script>
const S={auth:null,csrf:null,data:null,timer:null,manageMac:null};
function esc(v){return String(v??'').replace(/[&<>"']/g,m=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[m]))}
function fmtB(b){const m=(b||0)/1048576;return m>=1024?(m/1024).toFixed(2)+' GB':m.toFixed(1)+' MB'}
function fmtS(b){if(!b||b<=0)return'0 B/s';if(b<1024)return b+' B/s';if(b<1048576)return(b/1024).toFixed(1)+' KB/s';return(b/1048576).toFixed(2)+' MB/s'}
function toast(msg,isErr){const t=document.getElementById('toast');t.textContent=msg;t.className='toast '+(isErr?'err':'ok');t.style.display='block';clearTimeout(t._id);t._id=setTimeout(()=>t.style.display='none',3200)}
function openManage(mac){S.manageMac=mac;render()}
function closeManage(){S.manageMac=null;render()}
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
function startPoll(){stopPoll();S.timer=setInterval(()=>{if(!document.querySelector('input:focus,select:focus,.modal-overlay'))refresh(false)},2000)}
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
  const pw=document.getElementById('pw').value;
  try{
    const r=await api('/api/login',{password:pw});
    S.csrf=r.csrfToken;S.auth.authenticated=true;
    await refresh(false);startPoll();
  }catch(err){toast(err.message,true)}
}
async function logout(){try{await api('/api/logout',{});}catch(_){}S.auth={authenticated:false,passwordConfigured:true};S.data=null;stopPoll();render()}
async function act(url,body,okMsg){try{const r=await api(url,body);toast(r.message||okMsg||'Güncellendi');await refresh(false)}catch(e){toast(e.message,true)}}
function render(){
  const root=document.getElementById('app');
  if(!S.auth||!S.auth.authenticated){
    const ip=S.auth?.hotspotIp||'';
    const pwdConfigured=S.auth?S.auth.passwordConfigured:true;
    root.innerHTML=`
    <div style="min-height:80vh;display:flex;align-items:center;justify-content:center">
      <div class="card" style="max-width:380px;width:100%;text-align:center;display:flex;flex-direction:column;gap:18px">
        <div>
          <h1>Pocket Router</h1>
          <p class="mut" style="margin:4px 0 0">Hotspot Yerel Yönetim Paneli</p>
          ${'$'}{ip?`<div class="pill" style="margin-top:10px;display:inline-block">Ağ Geçidi: ${'$'}{esc(ip)}</div>`:''}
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
        <div class="mut" style="font-size:12px;border-top:1px solid var(--bd);padding-top:12px">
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
  const clientsListHtml=clients.map((c,i)=>{
    const q=c.quota;const rl=c.rateLimit;
    const pct=q?Math.min(100,Math.round((q.periodUsedBytes/q.quotaBytes)*100)):0;
    const customPhase=q&&q.period==='custom'?({pending:'henüz başlamadı',active:'aktif',expired:'süresi doldu'}[q.periodKey.split(':').pop()]||'durum bilinmiyor'):'';
    const periodText=q&&q.period==='custom'?`${'$'}{q.periodStartDate} - ${'$'}{q.periodEndDate} · ${'$'}{customPhase}`:(q?.periodKey||'');
        const status=c.presenceKnown===false?'Durum bilinmiyor':(!c.isOnline?'Çevrimdışı':(c.blocked?'Engelli':(q&&q.exhausted?(q.action==='block'?'Kota doldu':'Kota aşıldı'):'Bağlı')));
        const isErr=c.blocked||(q&&q.exhausted);
        const pillClass=c.presenceKnown===false||!c.isOnline?'':(isErr?'err':'ok');
        const policyLabels={applied:'Kurallar uygulandı',syncing:'Kurallar uygulanıyor',waiting:'Hotspot arayüzü bekleniyor',failed:'Kurallar uygulanamadı',disabled:'Politika kapalı',unknown:'Uygulama durumu henüz raporlanmadı'};
    return `<div class="client-item">
      <div class="row between">
        <div class="grow">
          <h3>${'$'}{esc(c.displayName)}</h3>
          <div class="mut">${'$'}{esc(c.address)} · ${'$'}{esc(c.mac)}</div>
                    ${'$'}{c.presenceKnown!==false&&!c.isOnline&&c.lastSeenAtMillis?`<div class="mut">Son görülme: ${'$'}{esc(new Date(c.lastSeenAtMillis).toLocaleString())}</div>`:''}
        </div>
        <div class="row">
                    <span class="pill ${'$'}{pillClass}">${'$'}{status}</span>
          <button class="${'$'}{c.blocked?'':'danger'}" onclick="act('/api/client/block',{mac:'${'$'}{c.mac}',address:'${'$'}{c.address}',blocked:${'$'}{!c.blocked},tcPreference:${'$'}{c.tcPreference}})">${'$'}{c.blocked?'Erişimi Aç':'İnterneti Kes'}</button>
          <button class="tonal" onclick="openManage('${'$'}{c.mac}')">Cihazı Yönet</button>
        </div>
      </div>
      <div class="grid">
        <div class="stat"><div class="mut">Anlık Hız</div><strong>↓ ${'$'}{fmtS(c.downloadSpeedBps)} · ↑ ${'$'}{fmtS(c.uploadSpeedBps)}</strong></div>
        <div class="stat"><div class="mut">Toplam Kullanım</div><strong>${'$'}{fmtB(c.lifetimeUsedBytes)}</strong><div class="mut">↓ ${'$'}{fmtB(c.downloadBytes)} · ↑ ${'$'}{fmtB(c.uploadBytes)}</div></div>
        ${'$'}{rl?`<div class="stat"><div class="mut">Hız Sınırı</div><strong>↓ ${'$'}{rl.downloadMbps} · ↑ ${'$'}{rl.uploadMbps} Mbit/s</strong></div>`:''}
      </div>
    <div class="mut">${'$'}{esc(policyLabels[c.policyApplyStatus]||policyLabels.unknown)}${'$'}{c.policyLastSyncAtMillis?' · Son kontrol '+esc(new Date(c.policyLastSyncAtMillis).toLocaleTimeString()):''}</div>
    ${'$'}{c.policyLastError?`<div class="mut" style="color:var(--err-fg)">${'$'}{esc(c.policyLastError)}</div>`:''}
      ${'$'}{q?`<div style="margin-top:2px">
        <div class="row between"><strong>${'$'}{esc(q.periodLabel)} Kota (${'$'}{esc(periodText)})</strong><span class="mut">${'$'}{fmtB(q.periodUsedBytes)} / ${'$'}{fmtB(q.quotaBytes)}</span></div>
        <div class="bar ${'$'}{q.exhausted?'over':''}"><i style="width:${'$'}{pct}%"></i></div>
      </div>`:''}
    </div>`;
  }).join('')||`<div class="mut" style="padding:16px;text-align:center">Bağlı hotspot istemcisi bulunamadı.</div>`;

  const ttl=d.ttl;
  const ttlSectionHtml=ttl&&ttl.capabilities?`
  <div class="card">
    <div class="row between" style="border-bottom:1px solid var(--bd);padding-bottom:12px">
      <div><h2>Genel Hotspot TTL &amp; Hop-Limit</h2><div class="mut">${'$'}{esc(ttl.capabilities.ipv4Backend)} · Varsayılan kapalı</div></div>
      <button class="tonal" onclick="act('/api/ttl/global',{ipv4Enabled:g_v4_en.checked,ipv4Ttl:+g_v4_val.value||65,ipv6Enabled:g_v6_en.checked,ipv6HopLimit:+g_v6_val.value||65},'TTL güncellendi')">Genel TTL Uygula</button>
    </div>
    <div class="grid" style="margin-top:14px">
      <div class="stat">
        <div class="row between"><strong>IPv4 TTL</strong><input type="checkbox" id="g_v4_en" style="width:auto" ${'$'}{ttl.ipv4Enabled?'checked':''} ${'$'}{ttl.capabilities.ipv4Supported?'':'disabled'}></div>
        <div class="mut" style="margin:4px 0">${'$'}{esc(ttl.capabilities.ipv4Reason)}</div>
        <input id="g_v4_val" type="number" min="1" max="255" value="${'$'}{ttl.ipv4Ttl}" ${'$'}{ttl.capabilities.ipv4Supported?'':'disabled'}>
      </div>
      <div class="stat">
        <div class="row between"><strong>IPv6 Hop-Limit</strong><input type="checkbox" id="g_v6_en" style="width:auto" ${'$'}{ttl.ipv6Enabled?'checked':''} ${'$'}{ttl.capabilities.ipv6Supported?'':'disabled'}></div>
        <div class="mut" style="margin:4px 0">${'$'}{esc(ttl.capabilities.ipv6Reason)}</div>
        <input id="g_v6_val" type="number" min="1" max="255" value="${'$'}{ttl.ipv6HopLimit}" ${'$'}{ttl.capabilities.ipv6Supported?'':'disabled'}>
      </div>
    </div>
  </div>`:'';

  let modalHtml='';
  if(S.manageMac){
    const mc=clients.find(c=>c.mac===S.manageMac);
    if(mc){
      const mq=mc.quota;const mrl=mc.rateLimit;const mto=mc.ttlOverride;
      modalHtml=`
      <div class="modal-overlay" onclick="if(event.target===this)closeManage()">
        <div class="modal-card">
          <div class="modal-header">
            <div><h2>${'$'}{esc(mc.displayName)}</h2><div class="mut">${'$'}{esc(mc.address)} · ${'$'}{esc(mc.mac)}</div></div>
            <button class="close-btn" onclick="closeManage()">&times;</button>
          </div>

          <div class="modal-sec">
            <div class="modal-sec-title">Cihaz Adı</div>
            <div class="row">
              <input id="m_name" value="${'$'}{esc(mc.customName||mc.name||'')}" placeholder="Cihaz adı" class="grow">
              <button class="tonal" onclick="act('/api/client/name',{mac:'${'$'}{mc.mac}',name:document.getElementById('m_name').value},'Ad kaydedildi')">Adı Kaydet</button>
            </div>
          </div>

          <div class="modal-sec">
            <div class="modal-sec-title">Hız Sınırı (Mbit/s)</div>
            <div class="row">
              <input id="m_dl" type="number" min="0" max="1000" value="${'$'}{mrl?mrl.downloadMbps:''}" placeholder="İndirme Mbps (0 sınırsız)" class="grow">
              <input id="m_ul" type="number" min="0" max="1000" value="${'$'}{mrl?mrl.uploadMbps:''}" placeholder="Yükleme Mbps (0 sınırsız)" class="grow">
              <button onclick="act('/api/client/speed',{mac:'${'$'}{mc.mac}',address:'${'$'}{mc.address}',tcPreference:${'$'}{mc.tcPreference},downloadMbps:+document.getElementById('m_dl').value,uploadMbps:+document.getElementById('m_ul').value})">Hızı Uygula</button>
              ${'$'}{mrl?`<button class="tonal" onclick="act('/api/client/speed',{mac:'${'$'}{mc.mac}',address:'${'$'}{mc.address}',tcPreference:${'$'}{mc.tcPreference},remove:true})">Kaldır</button>`:''}
            </div>
          </div>

          <div class="modal-sec">
            <div class="modal-sec-title">Trafik Kotası</div>
            <div class="row">
              <select id="m_qp" style="width:auto" onchange="document.getElementById('m_custom_dates').style.display=this.value==='custom'?'flex':'none'">
                <option value="daily" ${'$'}{mq&&mq.period==='daily'?'selected':''}>Günlük</option>
                <option value="weekly" ${'$'}{mq&&mq.period==='weekly'?'selected':''}>Haftalık</option>
                <option value="monthly" ${'$'}{mq&&mq.period==='monthly'?'selected':''}>Aylık</option>
                <option value="custom" ${'$'}{mq&&mq.period==='custom'?'selected':''}>Özel tarih</option>
                <option value="total" ${'$'}{mq&&mq.period==='total'?'selected':''}>Toplam</option>
              </select>
              <select id="m_qa" style="width:auto">
                <option value="block" ${'$'}{!mq||mq.action==='block'?'selected':''}>İnterneti kes</option>
                <option value="warn" ${'$'}{mq&&mq.action==='warn'?'selected':''}>Yalnızca uyar</option>
              </select>
              <input id="m_qm" type="number" min="1" value="${'$'}{mq?(mq.quotaBytes%1073741824===0?mq.quotaBytes/1073741824:Math.round(mq.quotaBytes/1048576)):10}" class="grow">
              <select id="m_qu" style="width:auto">
                <option value="GB" ${'$'}{!mq||mq.quotaBytes%1073741824===0?'selected':''}>GB</option>
                <option value="MB" ${'$'}{mq&&mq.quotaBytes%1073741824!==0?'selected':''}>MB</option>
              </select>
            </div>
                        <div class="row" id="m_custom_dates" style="display:${'$'}{mq&&mq.period==='custom'?'flex':'none'}">
                            <input id="m_qstart" type="date" value="${'$'}{mq?.periodStartDate||new Date().toISOString().slice(0,10)}" aria-label="Kota başlangıç tarihi" class="grow">
                            <input id="m_qend" type="date" value="${'$'}{mq?.periodEndDate||new Date().toISOString().slice(0,10)}" aria-label="Kota bitiş tarihi" class="grow">
                        </div>
            <div class="row">
                              <button onclick="const p=document.getElementById('m_qp').value,s=document.getElementById('m_qstart').value,e=document.getElementById('m_qend').value;if(p==='custom'&&(!s||!e||s>e)){toast('Tarih aralığını kontrol et',true);return}act('/api/client/quota',{op:'set',mac:'${'$'}{mc.mac}',address:'${'$'}{mc.address}',tcPreference:${'$'}{mc.tcPreference},period:p,periodStartDate:s,periodEndDate:e,action:document.getElementById('m_qa').value,amount:+document.getElementById('m_qm').value,unit:document.getElementById('m_qu').value})">Kotayı Kaydet</button>
              ${'$'}{mq?`<button class="tonal" onclick="act('/api/client/quota',{op:'reset',mac:'${'$'}{mc.mac}',address:'${'$'}{mc.address}',tcPreference:${'$'}{mc.tcPreference}})">Sıfırla</button><button class="danger" onclick="act('/api/client/quota',{op:'remove',mac:'${'$'}{mc.mac}',address:'${'$'}{mc.address}',tcPreference:${'$'}{mc.tcPreference}})">Kaldır</button>`:''}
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
              <button class="tonal" onclick="act('/api/client/ttl',{mac:'${'$'}{mc.mac}',ipv4Mode:document.getElementById('m_t4m').value,ipv4Ttl:+document.getElementById('m_t4v').value||65,ipv6Mode:document.getElementById('m_t6m').value,ipv6HopLimit:+document.getElementById('m_t6v').value||65})">TTL Kaydet</button>
            </div>
          </div>
        </div>
      </div>`;
    }
  }

  root.innerHTML=`
  <div class="card">
    <div class="row between">
      <div>
        <h1>Pocket Router</h1>
        <div class="mut">Hotspot LAN (${'$'}{esc(d.hotspotInterface)} · ${'$'}{esc(d.hotspotIp)}) · Son tarama ${'$'}{esc(d.scannedAt)}</div>
      </div>
      <div class="row">
        <button class="tonal" onclick="refresh(true)">Ağı Tara</button>
        <button class="danger" onclick="logout()">Çıkış</button>
      </div>
    </div>
    <div class="grid" style="margin-top:14px">
    <div class="stat"><div class="mut">Cihazlar</div><strong>${'$'}{onlineCount} Bağlı · ${'$'}{offlineCount} Çevrimdışı</strong></div>
      <div class="stat"><div class="mut">Hotspot Trafik</div><strong>↓ ${'$'}{fmtS(d.hotspotTraffic.downloadSpeedBps)} · ↑ ${'$'}{fmtS(d.hotspotTraffic.uploadSpeedBps)}</strong><div class="mut">Toplam ↓ ${'$'}{fmtB(d.hotspotTraffic.downloadBytes)} · ↑ ${'$'}{fmtB(d.hotspotTraffic.uploadBytes)}</div></div>
      ${'$'}{d.wanTraffic?`<div class="stat"><div class="mut">WAN (${'$'}{esc(d.upstreamInterface||'Mobil')})</div><strong>↓ ${'$'}{fmtS(d.wanTraffic.downloadSpeedBps)} · ↑ ${'$'}{fmtS(d.wanTraffic.uploadSpeedBps)}</strong><div class="mut">Toplam ↓ ${'$'}{fmtB(d.wanTraffic.downloadBytes)} · ↑ ${'$'}{fmtB(d.wanTraffic.uploadBytes)}</div></div>`:''}
    </div>
  </div>

  <div class="card">
    <div class="row between" style="border-bottom:1px solid var(--bd);padding-bottom:12px;margin-bottom:14px">
    <h2>İstemciler (${'$'}{onlineCount} bağlı · ${'$'}{offlineCount} çevrimdışı)</h2>
    </div>
    <div style="display:flex;flex-direction:column;gap:12px">
      ${'$'}{clientsListHtml}
    </div>
  </div>

  ${'$'}{ttlSectionHtml}
  ${'$'}{modalHtml}`;
}
init();
</script>
</body>
</html>
        """.trimIndent()
    }
}
