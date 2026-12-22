package dev.pocketrouter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.applyContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLocale.init(applicationContext)
        enableEdgeToEdge()
        setContent { PocketRouterTheme { PocketRouterApp() } }
    }
}

private enum class Destination(
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Router(Icons.Filled.Router, Icons.Outlined.Router),
    Devices(Icons.Filled.Devices, Icons.Outlined.Devices),
    System(Icons.Filled.Settings, Icons.Outlined.Settings);

    val label: String
        get() = when (this) {
            Router -> loc("Router", "Router")
            Devices -> loc("Devices", "Cihazlar")
            System -> loc("System", "Sistem")
        }
}

@Composable
private fun PocketRouterTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = androidx.compose.foundation.isSystemInDarkTheme()
    val colors = if (darkTheme) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) dynamicDarkColorScheme(context) else darkColorScheme()
    } else {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) dynamicLightColorScheme(context) else expressiveLightColorScheme()
    }
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}


@Stable
internal class LiveTelemetryState {
    var policyStates by mutableStateOf<Map<String, QuotaState>>(emptyMap())
    var trafficUsage by mutableStateOf<Map<String, TrafficUsage>>(emptyMap())
    var liveClientRates by mutableStateOf<Map<String, LiveTrafficRate>>(emptyMap())
    var liveHotspotRate by mutableStateOf<LiveTrafficRate?>(null)
    var liveHotspotCounters by mutableStateOf<InterfaceCounters?>(null)
    var liveWanRate by mutableStateOf<LiveTrafficRate?>(null)
    var liveWanCounters by mutableStateOf<InterfaceCounters?>(null)
    var wifiStations by mutableStateOf<Map<String, WifiStationInfo>>(emptyMap())
    var activeL2Kicks by mutableStateOf<Map<String, Long>>(emptyMap())
    private var previousSnapshot: LiveTrafficSnapshot? = null

    fun applySnapshot(snapshot: LiveTrafficSnapshot) {
        policyStates = snapshot.states
        trafficUsage = snapshot.clientTraffic
        liveHotspotCounters = snapshot.hotspotCounters
        liveWanCounters = snapshot.wanCounters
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
            liveClientRates = rates
            liveHotspotRate = if (snapshot.hotspotCounters != null && previous.hotspotCounters != null) {
                LiveTrafficRate(
                    downloadBytesPerSec = computeRate(snapshot.hotspotCounters.downloadBytes, previous.hotspotCounters.downloadBytes, elapsedMs),
                    uploadBytesPerSec = computeRate(snapshot.hotspotCounters.uploadBytes, previous.hotspotCounters.uploadBytes, elapsedMs),
                )
            } else {
                LiveTrafficRate(
                    downloadBytesPerSec = rates.values.sumOf { it.downloadBytesPerSec },
                    uploadBytesPerSec = rates.values.sumOf { it.uploadBytesPerSec },
                )
            }
            liveWanRate = if (snapshot.wanCounters != null && previous.wanCounters != null) {
                LiveTrafficRate(
                    downloadBytesPerSec = computeRate(snapshot.wanCounters.downloadBytes, previous.wanCounters.downloadBytes, elapsedMs),
                    uploadBytesPerSec = computeRate(snapshot.wanCounters.uploadBytes, previous.wanCounters.uploadBytes, elapsedMs),
                )
            } else null
        }
        previousSnapshot = snapshot
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PocketRouterApp() {
    val context = LocalContext.current
    var selectedDestination by remember { mutableIntStateOf(0) }
    var selectedDeviceClient by remember { mutableStateOf<HotspotClient?>(null) }
    var requestedSystemSubScreen by remember { mutableStateOf<SystemSubScreen?>(null) }
    var scanResult by remember { mutableStateOf<RootScanResult?>(null) }
    var deviceNames by remember(context) { mutableStateOf(loadSavedDeviceNames(context)) }
    var speedUnit by remember(context) { mutableStateOf(loadSpeedUnit(context)) }
    var isScanning by remember { mutableStateOf(false) }
    var isUserRefreshingDevices by remember { mutableStateOf(false) }
    var rateLimits by remember(context) { mutableStateOf(loadSavedRateLimits(context)) }
    var isApplyingRateLimit by remember { mutableStateOf(false) }
    val telemetry = remember { LiveTelemetryState() }
    var isReadingUsage by remember { mutableStateOf(false) }
    var ttlState by remember { mutableStateOf<TtlState?>(null) }
    var isApplyingTtl by remember { mutableStateOf(false) }
    var globalPolicyState by remember { mutableStateOf<GlobalPolicyManager.State?>(null) }
    var isApplyingGlobalPolicy by remember { mutableStateOf(false) }
    var usageHistorySnapshot by remember { mutableStateOf(UsageHistory.Snapshot()) }
    var unknownBlockEnabled by remember(context) { mutableStateOf(UnknownClientManager.isBlockEnabled(context)) }
    var isBackupBusy by remember { mutableStateOf(false) }
    var networkState by remember { mutableStateOf<NetworkPolicyManager.NetworkState?>(null) }
    var isApplyingNetwork by remember { mutableStateOf(false) }
    var hotspotInfo by remember { mutableStateOf<HotspotConfigManager.HotspotInfo?>(null) }
    var isTestingDns by remember { mutableStateOf(false) }
    var isRestartingCore by remember { mutableStateOf(false) }
    var isClearingAllPolicies by remember { mutableStateOf(false) }
    var auditEntries by remember(context) { mutableStateOf(AuditLogManager.read(context)) }
    var daemonEvents by remember { mutableStateOf<List<UnknownClientManager.DaemonUnknownEvent>>(emptyList()) }
    var daemonErrTail by remember { mutableStateOf("") }
    var webPanelStatus by remember { mutableStateOf(WebPanelStatus()) }
    var lastWebMutationRevision by remember { mutableStateOf(0L) }
    val webPasswordConfigured = webPanelStatus.passwordConfigured
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    fun logAction(action: String, detail: String, success: Boolean = true) {
        val source = loc("App", "Uygulama")
        AuditLogManager.record(context, source, action, detail, success)
        auditEntries = AuditLogManager.read(context)
        scope.launch { CoreWebPanelManager.recordAudit(source, action, detail, success) }
    }

    fun showFeedback(message: String, isError: Boolean = false) {
        scope.launch {
            snackbarHostState.showSnackbar(
                message = message,
                duration = if (isError) SnackbarDuration.Long else SnackbarDuration.Short,
            )
        }
    }

    fun openSystemSection(sub: SystemSubScreen) {
        selectedDeviceClient = null
        requestedSystemSubScreen = sub
        selectedDestination = Destination.System.ordinal
    }

    // Unknown clients: notify when a new MAC is seen; if the user enabled the policy,
    // persist the device profile and block it. The initial scan does not emit notifications.
    suspend fun handleUnknownClients(scanned: RootScanResult) {
        if (!scanned.rootGranted) return
        val online = scanned.hotspotClients.filter { it.isOnline }
        val baseline = scanned.hotspotClients.map { it.mac } +
            deviceNames.keys +
            telemetry.policyStates.values.mapNotNull { it.macAddress }
        val newMacs = UnknownClientManager.trackNewClients(
            context = context,
            onlineMacs = online.map { it.mac },
            knownBaseline = baseline,
        )
        UnknownClientManager.syncDaemonPolicy(context, baseline)
        val daemonEvents = UnknownClientManager.readDaemonEvents()
        UnknownClientManager.notifyDaemonEvents(context, daemonEvents.recent, deviceNames)
        if (newMacs.isEmpty()) return
        val newClients = newMacs.mapNotNull { mac ->
            online.firstOrNull { it.mac.equals(mac, ignoreCase = true) }
                ?.let { it.copy(customName = deviceNames[it.mac.lowercase()]) }
        }
        if (newClients.isEmpty()) return
        val interfaceName = scanned.hotspotInterfaceName
        if (UnknownClientManager.isBlockEnabled(context) && interfaceName != null) {
            val used = (rateLimits.values.mapNotNull { it.tcPreference } + telemetry.policyStates.values.map { it.tcPreference }).toMutableSet()
            val blockedMacs = mutableListOf<String>()
            newClients.forEach { client ->
                // If a profile already exists (e.g., ensureClientProfiles), preserve its tc preference.
                val pref = telemetry.policyStates[client.mac.lowercase()]?.tcPreference
                    ?: TcRateLimiter.allocateTcPreference(client.mac, used)
                if (QuotaManager.setBlocked(interfaceName, client.address, client.mac, true, pref).success) {
                    used += pref
                    blockedMacs += client.mac
                }
            }
            UnknownClientManager.recordAutoBlocked(context, blockedMacs)
            telemetry.policyStates = QuotaManager.readAll()
        }
        UnknownClientManager.notifyNewClients(context, newClients)
    }

    suspend fun scanAndRefreshPolicies() {
        if (isScanning) return
        isScanning = true
        try {
            val scan = RootDiagnostics.scan()
            val scanned = scan.copy(
                hotspotClients = mergeKnownDevices(
                    context,
                    scan.hotspotClients,
                    discoverySucceeded = scan.rootGranted,
                ),
            )
            scanResult = scanned
            telemetry.wifiStations = scanned.wifiStations
            var states = QuotaManager.readAll()
            val usedPreferences = (rateLimits.values.mapNotNull { it.tcPreference } + states.values.map { it.tcPreference }).toMutableSet()
            states.filterKeys { it.startsWith("legacy:") }.values.filter { it.quotaBytes > 0L }.forEach { legacy ->
                val client = scanned.hotspotClients.firstOrNull { it.address == legacy.address || legacy.macAddress?.equals(it.mac, ignoreCase = true) == true }
                if (client != null) {
                    val pref = TcRateLimiter.allocateTcPreference(client.mac, usedPreferences)
                    if (QuotaManager.bindCurrentQuotaToMac(client.address, client.mac, pref) != null) usedPreferences += pref
                }
            }
            states = QuotaManager.readAll()

            val migratedLimits = rateLimits.toMutableMap()
            rateLimits.filter { (key, saved) ->
                key.startsWith("legacy:") || saved.macAddress == null || saved.ruleVersion < 3 || saved.tcPreference == null
            }.toList().forEach { (legacyKey, saved) ->
                val client = scanned.hotspotClients.firstOrNull {
                    it.address == saved.address || saved.macAddress?.equals(it.mac, ignoreCase = true) == true
                } ?: return@forEach
                val key = client.mac.lowercase()
                val quotaProfile = states[key]
                val preference = quotaProfile?.tcPreference ?: saved.tcPreference ?: TcRateLimiter.allocateTcPreference(client.mac, usedPreferences)
                val macRule = quotaProfile?.rateLimit ?: saved.copy(
                    address = client.address,
                    macAddress = client.mac,
                    ruleVersion = 3,
                    tcPreference = preference,
                )
                val applied = if (quotaProfile?.rateLimit == null) {
                    QuotaManager.saveSpeedProfile(macRule)
                } else {
                    RateLimitResult(true, loc("Speed profile is managed by the daemon.", "Hız profili daemon tarafından yönetiliyor."))
                }
                if (!applied.success) {
                    showFeedback(
                        loc(
                            "Could not migrate speed rule for ${client.displayName ?: client.address}: ${applied.message}",
                            "${client.displayName ?: client.address} hız kuralı taşınamadı: ${applied.message}",
                        ),
                        isError = true,
                    )
                    return@forEach
                }
                migratedLimits.remove(legacyKey)
                migratedLimits[key] = macRule
                saveRateLimit(context, macRule)
                usedPreferences += preference
            }
            rateLimits.filterKeys { !it.startsWith("legacy:") }.forEach { (key, saved) ->
                val client = scanned.hotspotClients.firstOrNull { it.mac.equals(saved.macAddress, ignoreCase = true) }
                if (client != null && saved.address != client.address) {
                    val updated = saved.copy(address = client.address)
                    val current = states[key]
                    val synced = if ((current?.quotaBytes ?: 0L) > 0L) {
                        QuotaManager.updateSpeed(key, client.address, current?.rateLimit ?: updated)
                    } else {
                        QuotaManager.saveSpeedProfile(updated)
                    }
                    if (synced.success) {
                        migratedLimits[key] = updated
                        saveRateLimit(context, updated)
                    }
                }
            }
            rateLimits = migratedLimits
            scanned.hotspotInterfaceName?.let { iface ->
                QuotaManager.ensureClientProfiles(iface, scanned.hotspotClients, usedPreferences)
            }
            val live = QuotaManager.readLiveSnapshot(scanned.hotspotInterfaceName, scanned.upstreamInterfaceName)
            if (live != null) telemetry.applySnapshot(live) else telemetry.policyStates = QuotaManager.readAll()
            if (scanned.rootGranted) {
                ttlState = TtlManager.probeAndReadStatus(
                    scanned.hotspotInterfaceName,
                    context.applicationInfo.nativeLibraryDir,
                )
                networkState = NetworkPolicyManager.read()
                hotspotInfo = HotspotConfigManager.read(scanned.hotspotInterfaceName)
                val alertSnap = AlertManager.fetch()
                if (alertSnap.ok) AlertManager.notifyNewAlerts(context, alertSnap.entries)
            } else {
                ttlState = null
                networkState = null
                hotspotInfo = null
            }
            globalPolicyState = GlobalPolicyManager.read()
            UsageHistory.read()?.let { usageHistorySnapshot = it }
            handleUnknownClients(scanned)
            scanned.error?.let { scanError ->
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val res = snackbarHostState.showSnackbar(
                        message = scanError,
                        actionLabel = loc("Retry", "Tekrar dene"),
                        duration = SnackbarDuration.Long,
                    )
                    if (res == SnackbarResult.ActionPerformed && !isScanning) {
                        scanAndRefreshPolicies()
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            showFeedback(error.localizedMessage ?: loc("Could not refresh devices.", "Cihazlar yenilenemedi."), isError = true)
        } finally {
            isScanning = false
        }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            scanAndRefreshPolicies()
            awaitCancellation()
        }
    }

    LaunchedEffect(
        lifecycleOwner,
        scanResult?.rootGranted,
        scanResult?.hotspotInterfaceName,
        scanResult?.upstreamInterfaceName,
    ) {
        val scanned = scanResult ?: return@LaunchedEffect
        if (!scanned.rootGranted || (scanned.hotspotInterfaceName == null && scanned.upstreamInterfaceName == null)) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                if (!isScanning && !isApplyingRateLimit) {
                    QuotaManager.readLiveSnapshot(
                        scanned.hotspotInterfaceName,
                        scanned.upstreamInterfaceName,
                    )?.let(telemetry::applySnapshot)
                }
                delay(1500L)
            }
        }
    }

    // Core Web Panel status + one-time legacy preference migration.
    var coreWebMigrated by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(lifecycleOwner, scanResult?.rootGranted) {
        if (scanResult?.rootGranted != true) return@LaunchedEffect
        if (!coreWebMigrated) {
            CoreWebPanelManager.migrateLegacyPrefsIfNeeded(context)
            coreWebMigrated = true
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                CoreWebPanelManager.fetchStatus()?.let { st ->
                    webPanelStatus = st
                    if (lastWebMutationRevision == 0L) {
                        lastWebMutationRevision = st.mutationRevision
                    } else if (st.mutationRevision != lastWebMutationRevision) {
                        lastWebMutationRevision = st.mutationRevision
                        CoreWebPanelManager.fetchDeviceNames()?.let { remoteNames ->
                            deviceNames = remoteNames
                            saveDeviceNames(context, remoteNames)
                        }
                        selectedDeviceClient = selectedDeviceClient?.let { it.copy(customName = deviceNames[it.mac]) }
                        telemetry.policyStates = QuotaManager.readAll()
                        globalPolicyState = GlobalPolicyManager.read()
                        networkState = NetworkPolicyManager.read()
                        unknownBlockEnabled = UnknownClientManager.isBlockEnabled(context)
                        CoreWebPanelManager.fetchAudit()?.let { auditEntries = it }
                        UsageHistory.read()?.let { usageHistorySnapshot = it }
                        ttlState = TtlManager.probeAndReadStatus(
                            scanResult?.hotspotInterfaceName,
                            context.applicationInfo.nativeLibraryDir,
                        )
                    }
                }
                delay(2500L)
            }
        }
    }

    LaunchedEffect(lifecycleOwner, selectedDestination, scanResult?.rootGranted) {
        if (Destination.entries[selectedDestination] != Destination.System || scanResult?.rootGranted != true) {
            return@LaunchedEffect
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                if (!isScanning && !isApplyingGlobalPolicy && !isBackupBusy && !isApplyingNetwork) {
                    GlobalPolicyManager.read()?.let { globalPolicyState = it }
                    UsageHistory.read()?.let { usageHistorySnapshot = it }
                    NetworkPolicyManager.read()?.let { networkState = it }
                }
                delay(3000L)
            }
        }
    }

    // Android 13+: runtime permission for unknown client notifications.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Export/restore document pickers. The pending document type is tracked
    // via `pendingExport` (csv | backup).
    var pendingExport by remember { mutableStateOf<String?>(null) }
    var pendingBackupDocument by remember { mutableStateOf<org.json.JSONObject?>(null) }
    val documentCreator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val target = uri
        val kind = pendingExport
        pendingExport = null
        if (target == null || kind == null) return@rememberLauncherForActivityResult
        scope.launch {
            if (kind == "csv") {
                val snapshot = UsageHistory.read() ?: UsageHistory.Snapshot()
                val csv = UsageHistory.toCsv(snapshot, telemetry.policyStates, deviceNames)
                val written = runCatching {
                    context.contentResolver.openOutputStream(target)?.use { stream ->
                        stream.write(csv.toByteArray(Charsets.UTF_8))
                    }
                }.isSuccess
                showFeedback(
                    if (written) loc("Usage CSV file saved.", "Kullanım CSV dosyası kaydedildi.")
                    else loc("Could not write CSV.", "CSV yazılamadı."),
                    isError = !written,
                )
            } else if (kind == "backup") {
                val document = pendingBackupDocument
                pendingBackupDocument = null
                val result = if (document == null) {
                    BackupManager.Result(false, loc("Could not prepare backup document.", "Yedek belgesi hazırlanamadı."))
                } else {
                    BackupManager.writeDocumentTo(context, document, target)
                }
                showFeedback(result.message, isError = !result.success)
                logAction(loc("Export backup", "Yedek dışa aktar"), result.message, result.success)
            }
        }
    }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBackupBusy = true
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            val document = text?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
            val result = if (document == null) {
                BackupManager.Result(false, loc("Selected file is not a valid Pocket Router backup.", "Seçilen dosya geçerli bir Pocket Router yedeği değil."))
            } else {
                BackupManager.restore(context, document)
            }
            if (result.success) {
                deviceNames = loadSavedDeviceNames(context)
                telemetry.policyStates = QuotaManager.readAll()
                globalPolicyState = GlobalPolicyManager.read()
                UsageHistory.read()?.let { usageHistorySnapshot = it }
                rateLimits = loadSavedRateLimits(context)
                unknownBlockEnabled = UnknownClientManager.isBlockEnabled(context)
                if (scanResult?.rootGranted == true) {
                    ttlState = TtlManager.probeAndReadStatus(
                        scanResult?.hotspotInterfaceName,
                        context.applicationInfo.nativeLibraryDir,
                    )
                    networkState = NetworkPolicyManager.read()
                }
                selectedDeviceClient = selectedDeviceClient?.let { it.copy(customName = deviceNames[it.mac.lowercase()]) }
                showFeedback(result.message)
                logAction(loc("Restore backup", "Yedek geri yükle"), result.message, true)
            } else {
                showFeedback(result.message, isError = true)
                logAction(loc("Restore backup", "Yedek geri yükle"), result.message, false)
            }
            isBackupBusy = false
        }
    }

    BackHandler(enabled = selectedDeviceClient != null) { selectedDeviceClient = null }

    val routerScrollState = rememberScrollState()
    val devicesListState = rememberLazyListState()
    val systemScrollState = rememberScrollState()
    val motionScheme = MaterialTheme.motionScheme
    val hotspotClientsWithNames = remember(scanResult?.hotspotClients, deviceNames) {
        scanResult?.hotspotClients.orEmpty().map { client ->
            client.copy(customName = deviceNames[client.mac])
        }
    }
    val onlineClientCount = remember(scanResult?.hotspotClients) {
        scanResult?.hotspotClients?.count { it.isPresenceKnown && it.isOnline } ?: 0
    }

    Scaffold(
        contentWindowInsets = WindowInsets.navigationBars,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            AnimatedVisibility(
                visible = selectedDeviceClient == null,
                enter = expandVertically(animationSpec = motionScheme.fastSpatialSpec()) + fadeIn(animationSpec = motionScheme.fastEffectsSpec()),
                exit = shrinkVertically(animationSpec = motionScheme.fastSpatialSpec()) + fadeOut(animationSpec = motionScheme.fastEffectsSpec()),
            ) {
                ShortNavigationBar {
                    Destination.entries.forEachIndexed { index, destination ->
                        val selected = selectedDestination == index
                        ShortNavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (selected && selectedDeviceClient == null) {
                                    if (destination == Destination.System) {
                                        requestedSystemSubScreen = SystemSubScreen.MAIN
                                    }
                                    scope.launch {
                                        when (destination) {
                                            Destination.Router -> routerScrollState.animateScrollTo(0)
                                            Destination.Devices -> devicesListState.animateScrollToItem(0)
                                            Destination.System -> systemScrollState.animateScrollTo(0)
                                        }
                                    }
                                } else {
                                    selectedDeviceClient = null
                                    selectedDestination = index
                                }
                            },
                            icon = {
                                val icon = if (selected) destination.selectedIcon else destination.unselectedIcon
                                if (destination == Destination.Devices && !selected && onlineClientCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge {
                                                Text(if (onlineClientCount > 999) "999+" else onlineClientCount.toString())
                                            }
                                        },
                                    ) {
                                        Icon(
                                            icon,
                                            contentDescription = loc(
                                                "$onlineClientCount connected hotspot clients",
                                                "$onlineClientCount bağlı hotspot istemcisi",
                                            ),
                                        )
                                    }
                                } else {
                                    Icon(icon, contentDescription = null)
                                }
                            },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        AnimatedContent(
            targetState = Destination.entries[selectedDestination],
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentKey = { it },
            transitionSpec = {
                val effectsSpec = motionScheme.fastEffectsSpec<Float>()
                fadeIn(animationSpec = effectsSpec) togetherWith fadeOut(animationSpec = effectsSpec)
            },
            label = "top_level_destination_transition",
        ) { destination ->
        when (destination) {
            Destination.Router -> RouterScreen(
                result = scanResult,
                isScanning = isScanning,
                telemetry = telemetry,
                webPanelStatus = webPanelStatus,
                networkState = networkState,
                globalPolicy = globalPolicyState,
                hotspotInfo = hotspotInfo,
                onlineClientCount = onlineClientCount,
                webPasswordConfigured = webPasswordConfigured,
                isApplyingNetwork = isApplyingNetwork,
                onNavigateSystem = ::openSystemSection,
                onToggleWebPanel = { enable ->
                    scope.launch {
                        val (ok, st) = CoreWebPanelManager.updateConfig(enabled = enable)
                        webPanelStatus = st
                        if (!ok) {
                            showFeedback(st.error ?: loc("Could not update web panel.", "Web paneli güncellenemedi."), isError = true)
                        } else {
                            showFeedback(
                                if (enable) loc("Web panel started.", "Web paneli başlatıldı.")
                                else loc("Web panel stopped.", "Web paneli durduruldu."),
                            )
                        }
                    }
                },
                onQuickVoucher = {
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val currentPortal = (networkState ?: NetworkPolicyManager.read() ?: NetworkPolicyManager.NetworkState()).portal
                        val code = NetworkPolicyManager.generateVoucherCode()
                        val voucher = NetworkPolicyManager.PortalVoucher(
                            code = code,
                            label = loc("Quick guest", "Hızlı misafir"),
                            durationMinutes = 60,
                            maxUses = 1,
                            enabled = true,
                        )
                        val res = NetworkPolicyManager.savePortal(currentPortal.copy(vouchers = currentPortal.vouchers + voucher))
                        if (res.success) {
                            networkState = NetworkPolicyManager.read()
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText(loc("Pocket Router Guest Code", "Pocket Router Misafir Kodu"), code))
                            logAction(loc("Quick guest code", "Hızlı misafir kodu"), loc("1 use · 60 min", "1 kullanım · 60 dk"), true)
                            showFeedback(
                                if (currentPortal.enabled) {
                                    loc("Guest code copied: $code (60 min)", "Misafir kodu kopyalandı: $code (60 dk)")
                                } else {
                                    loc(
                                        "Guest code created and copied: $code · Don't forget to enable the portal",
                                        "Misafir kodu oluşturuldu ve kopyalandı: $code · Portalı etkinleştirmeyi unutma",
                                    )
                                },
                            )
                        } else {
                            showFeedback(res.message, isError = true)
                            logAction(loc("Quick guest code", "Hızlı misafir kodu"), res.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onCopyWebUrl = { url ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(loc("Pocket Router Web Panel", "Pocket Router Web Paneli"), url))
                    showFeedback(loc("Admin URL copied: $url", "Yönetim adresi kopyalandı: $url"))
                },
                onScan = {
                    if (!isScanning) {
                        scope.launch { scanAndRefreshPolicies() }
                    }
                },
                scrollState = routerScrollState,
                modifier = Modifier.fillMaxSize(),
            )
            Destination.Devices -> DevicesScreen(
                selectedClient = selectedDeviceClient,
                onOpenClient = { selectedDeviceClient = it },
                onCloseClient = { selectedDeviceClient = null },
                hotspotClients = hotspotClientsWithNames,
                scanDone = scanResult != null,
                isRefreshing = isUserRefreshingDevices,
                onRefreshDevices = {
                    if (!isScanning && !isUserRefreshingDevices) {
                        scope.launch {
                            isUserRefreshingDevices = true
                            try {
                                scanAndRefreshPolicies()
                            } finally {
                                isUserRefreshingDevices = false
                            }
                        }
                    }
                },
                listState = devicesListState,
                hotspotInterfaceName = scanResult?.hotspotInterfaceName,
                rateLimits = rateLimits,
                telemetry = telemetry,
                ttlState = ttlState,
                isReadingUsage = isReadingUsage,
                onRefreshUsage = { config ->
                    if (!isReadingUsage) scope.launch {
                        isReadingUsage = true
                        try {
                            val live = QuotaManager.readLiveSnapshot(
                                scanResult?.hotspotInterfaceName,
                                scanResult?.upstreamInterfaceName,
                            )
                            if (live != null) telemetry.applySnapshot(live)
                            else {
                                if (config != null) {
                                    val mac = config.macAddress.orEmpty().lowercase()
                                    TcRateLimiter.readUsage(config)?.let { usage -> telemetry.trafficUsage = telemetry.trafficUsage + (mac to usage) }
                                }
                                telemetry.policyStates = QuotaManager.readAll()
                            }
                        } finally {
                            isReadingUsage = false
                        }
                    }
                },
                isApplyingRateLimit = isApplyingRateLimit,
                onApplyRateLimit = { config ->
                    if (!isApplyingRateLimit) scope.launch {
                        isApplyingRateLimit = true
                        val mac = config.macAddress.orEmpty().lowercase()
                        val existing = telemetry.policyStates[mac]
                        val pref = config.tcPreference ?: existing?.tcPreference ?: TcRateLimiter.allocateTcPreference(
                            mac,
                            (rateLimits.values.mapNotNull { it.tcPreference } + telemetry.policyStates.values.map { it.tcPreference }).toSet(),
                        )
                        val macConfig = config.copy(macAddress = mac, tcPreference = pref, ruleVersion = 3)
                        val result = if ((existing?.quotaBytes ?: 0L) > 0L) {
                            QuotaManager.updateSpeed(mac, config.address, macConfig)
                        } else {
                            QuotaManager.saveSpeedProfile(macConfig)
                        }
                        if (result.success) {
                            rateLimits = rateLimits + (mac to macConfig)
                            saveRateLimit(context, macConfig)
                            telemetry.policyStates = QuotaManager.readAll()
                            TcRateLimiter.readUsage(macConfig)?.let { telemetry.trafficUsage = telemetry.trafficUsage + (mac to it) }
                            showFeedback(loc("Speed limit updated.", "Hız sınırı güncellendi."))
                            logAction(loc("Speed limit", "Hız sınırı"), "$mac · ↓${macConfig.downloadMbps} / ↑${macConfig.uploadMbps} ${loc("Mbps", "Mbit/s")}", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Speed limit", "Hız sınırı"), "$mac · ${result.message}", false)
                        }
                        isApplyingRateLimit = false
                    }
                },
                onRemoveRateLimit = { config ->
                    if (!isApplyingRateLimit) scope.launch {
                        isApplyingRateLimit = true
                        val mac = config.macAddress.orEmpty().lowercase()
                        val state = QuotaManager.readAll()[mac]
                        val result = if ((state?.quotaBytes ?: 0L) > 0L) {
                            QuotaManager.updateSpeed(mac, config.address, null)
                        } else if (state != null) {
                            QuotaManager.clear(state.interfaceName, state.address, mac, state.tcPreference, keepSpeedRule = false)
                        } else if (mac.isBlank()) {
                            RateLimitResult(false, loc("Device MAC address is required to hand the rule off to the daemon.", "Kuralı daemon'a devretmek için cihazın MAC adresi gerekli."))
                        } else {
                            QuotaManager.clear(
                                config.interfaceName,
                                config.address,
                                mac,
                                config.tcPreference ?: TcRateLimiter.allocateTcPreference(mac, emptySet()),
                                keepSpeedRule = false,
                            )
                        }
                        if (result.success) {
                            rateLimits = rateLimits - mac
                            clearSavedRateLimit(context, mac)
                            telemetry.trafficUsage = telemetry.trafficUsage - mac
                            telemetry.policyStates = QuotaManager.readAll()
                            showFeedback(loc("Speed limit removed.", "Hız sınırı kaldırıldı."))
                            logAction(loc("Speed limit removed", "Hız sınırı kaldırıldı"), mac, true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Failed to remove speed limit", "Hız sınırı kaldırılamadı"), "$mac · ${result.message}", false)
                        }
                        isApplyingRateLimit = false
                    }
                },
                onSetQuota = { interfaceName, address, macAddress, quotaBytes, tcPreference, period, action, periodStartDate, periodEndDate, throttleMbps ->
                    if (!isApplyingRateLimit) scope.launch {
                        isApplyingRateLimit = true
                        val mac = macAddress.lowercase()
                        val speed = rateLimits[mac] ?: telemetry.policyStates[mac]?.rateLimit
                        val result = QuotaManager.setQuota(
                            interfaceName,
                            address,
                            macAddress,
                            quotaBytes,
                            speed,
                            tcPreference,
                            period,
                            action,
                            periodStartDate,
                            periodEndDate,
                        )
                        if (result.success) {
                            val currentRules = telemetry.policyStates[mac]?.rules ?: ClientRules()
                            if (action == QuotaAction.THROTTLE || currentRules.throttleMbps != throttleMbps) {
                                QuotaManager.saveClientRules(
                                    interfaceName,
                                    address,
                                    macAddress,
                                    tcPreference,
                                    currentRules.copy(throttleMbps = throttleMbps.coerceIn(1, 1000)),
                                )
                            }
                            telemetry.policyStates = QuotaManager.readAll()
                            val savedSpeed = telemetry.policyStates[mac]?.rateLimit ?: speed
                            if (savedSpeed != null) {
                                rateLimits = rateLimits + (mac to savedSpeed)
                                saveRateLimit(context, savedSpeed)
                            }
                            val actionNote = if (action == QuotaAction.THROTTLE) "${action.label} · ${throttleMbps.coerceIn(1, 1000)} ${loc("Mbps", "Mbit/s")}" else action.label
                            showFeedback(loc("Quota saved (${period.label} · $actionNote).", "Kota kaydedildi (${period.label} · $actionNote)."))
                            logAction(loc("Device quota", "Cihaz kotası"), "$mac · ${formatBytes(quotaBytes)} (${period.label} · $actionNote)", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device quota", "Cihaz kotası"), "$mac · ${result.message}", false)
                        }
                        isApplyingRateLimit = false
                    }
                },
                onResetQuotaPeriod = { interfaceName, address, macAddress, tcPreference ->
                    if (!isApplyingRateLimit) scope.launch {
                        isApplyingRateLimit = true
                        val result = QuotaManager.resetPeriodUsage(interfaceName, address, macAddress, tcPreference)
                        if (result.success) {
                            telemetry.policyStates = QuotaManager.readAll()
                            showFeedback(loc("Period counter reset; total usage preserved.", "Dönem sayacı sıfırlandı; toplam kullanım korundu."))
                            logAction(loc("Quota counter reset", "Kota sayacı sıfırlandı"), macAddress.lowercase(), true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Quota counter reset", "Kota sayacı sıfırlama"), "${macAddress.lowercase()} · ${result.message}", false)
                        }
                        isApplyingRateLimit = false
                    }
                },
                onRemoveQuota = { macAddress, address, tcPreference ->
                    if (!isApplyingRateLimit) scope.launch {
                        isApplyingRateLimit = true
                        val mac = macAddress.lowercase()
                        val quota = QuotaManager.readAll()[mac]
                        if (quota != null) {
                            val retainSpeed = rateLimits[mac] ?: quota.rateLimit
                            val result = QuotaManager.clear(quota.interfaceName, address, mac, tcPreference, keepSpeedRule = retainSpeed != null, speedLimit = retainSpeed)
                            if (result.success) {
                                telemetry.policyStates = QuotaManager.readAll()
                                showFeedback(loc("Quota removed.", "Kota kaldırıldı."))
                                logAction(loc("Device quota removed", "Cihaz kotası kaldırıldı"), mac, true)
                            } else {
                                showFeedback(result.message, isError = true)
                                logAction(loc("Failed to remove device quota", "Cihaz kotası kaldırılamadı"), "$mac · ${result.message}", false)
                            }
                        }
                        isApplyingRateLimit = false
                    }
                },
                onToggleBlock = { client, blocked, tcPreference ->
                    val interfaceName = scanResult?.hotspotInterfaceName
                    if (!isApplyingRateLimit && interfaceName != null) scope.launch {
                        isApplyingRateLimit = true
                        val result = QuotaManager.setBlocked(interfaceName, client.address, client.mac, blocked, tcPreference)
                        if (result.success) {
                            telemetry.policyStates = QuotaManager.readAll()
                            val displayName = client.displayName ?: client.address
                            logAction(
                                if (blocked) loc("Device blocked", "Cihaz engellendi") else loc("Device unblocked", "Cihaz engeli kaldırıldı"),
                                client.displayName ?: client.mac,
                                true,
                            )
                            if (blocked) {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                scope.launch {
                                    val snackResult = snackbarHostState.showSnackbar(
                                        message = loc(
                                            "$displayName internet access cut off.",
                                            "$displayName internet erişimi kesildi.",
                                        ),
                                        actionLabel = loc("Undo", "Geri al"),
                                        duration = SnackbarDuration.Long,
                                    )
                                    if (snackResult == SnackbarResult.ActionPerformed && !isApplyingRateLimit) {
                                        isApplyingRateLimit = true
                                        val undoResult = QuotaManager.setBlocked(
                                            interfaceName,
                                            client.address,
                                            client.mac,
                                            false,
                                            tcPreference,
                                        )
                                        if (undoResult.success) {
                                            telemetry.policyStates = QuotaManager.readAll()
                                            showFeedback(
                                                loc(
                                                    "$displayName internet access restored.",
                                                    "$displayName internet erişimi geri açıldı.",
                                                ),
                                            )
                                            logAction(loc("Device block undone", "Cihaz engeli geri alındı"), client.displayName ?: client.mac, true)
                                        } else {
                                            showFeedback(undoResult.message, isError = true)
                                        }
                                        isApplyingRateLimit = false
                                    }
                                }
                            } else {
                                showFeedback(
                                    loc(
                                        "$displayName internet access enabled.",
                                        "$displayName internet erişimi açıldı.",
                                    ),
                                )
                            }
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Access change", "Erişim değişikliği"), "${client.mac} · ${result.message}", false)
                        }
                        isApplyingRateLimit = false
                    }
                },
                onKickClient = { client, durationSeconds ->
                    val interfaceName = scanResult?.hotspotInterfaceName
                    if (!isApplyingRateLimit && interfaceName != null) scope.launch {
                        isApplyingRateLimit = true
                        val result = HotspotConfigManager.kickClientL2(interfaceName, client.mac, durationSeconds = durationSeconds)
                        if (result.success) {
                            telemetry.activeL2Kicks = HotspotConfigManager.listActiveL2Kicks()
                        }
                        showFeedback(result.message, isError = !result.success)
                        logAction(loc("Kick from Wi-Fi (L2)", "Wi-Fi'dan at (L2)"), "${client.displayName ?: client.mac} · ${result.message}", result.success)
                        isApplyingRateLimit = false
                    }
                },
                onCancelKickClient = { client ->
                    if (!isApplyingRateLimit) scope.launch {
                        isApplyingRateLimit = true
                        val result = HotspotConfigManager.cancelKickClientL2(client.mac)
                        telemetry.activeL2Kicks = HotspotConfigManager.listActiveL2Kicks()
                        showFeedback(result.message, isError = !result.success)
                        logAction(loc("Cancel L2 kick", "L2 uzaklaştırma iptal"), "${client.displayName ?: client.mac} · ${result.message}", result.success)
                        isApplyingRateLimit = false
                    }
                },
                onSetTimedBlock = { client, blockUntilEpoch, tcPreference ->
                    val interfaceName = scanResult?.hotspotInterfaceName
                    if (!isApplyingRateLimit && interfaceName != null) scope.launch {
                        isApplyingRateLimit = true
                        val result = QuotaManager.setTimedBlock(interfaceName, client.address, client.mac, tcPreference, blockUntilEpoch)
                        if (result.success) {
                            telemetry.policyStates = QuotaManager.readAll()
                            val label = if (blockUntilEpoch > 0L) {
                                val untilText = java.text.SimpleDateFormat("HH:mm", AppLocale.locale()).format(java.util.Date(blockUntilEpoch * 1000L))
                                loc(
                                    "${client.displayName ?: client.address} blocked until $untilText.",
                                    "${client.displayName ?: client.address} $untilText saatine kadar engellendi.",
                                )
                            } else {
                                loc(
                                    "Timed block removed for ${client.displayName ?: client.address}.",
                                    "${client.displayName ?: client.address} süreli engeli kaldırıldı.",
                                )
                            }
                            showFeedback(label)
                            logAction(loc("Timed block", "Süreli engelleme"), label, true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Timed block", "Süreli engelleme"), "${client.mac} · ${result.message}", false)
                        }
                        isApplyingRateLimit = false
                    }
                },
                onSaveClientRules = { client, rules, tcPreference ->
                    val interfaceName = scanResult?.hotspotInterfaceName
                    if (!isApplyingRateLimit && interfaceName != null) scope.launch {
                        isApplyingRateLimit = true
                        val result = QuotaManager.saveClientRules(interfaceName, client.address, client.mac, tcPreference, rules)
                        if (result.success) {
                            telemetry.policyStates = QuotaManager.readAll()
                            showFeedback(
                                if (rules.schedule.enabled) loc(
                                    "Schedule saved (${rules.schedule.startTime}–${rules.schedule.endTime}).",
                                    "Zaman planı kaydedildi (${rules.schedule.startTime}–${rules.schedule.endTime}).",
                                )
                                else loc("Schedule disabled.", "Zaman planı kapatıldı."),
                            )
                            logAction(
                                loc("Schedule", "Zaman planı"),
                                if (rules.schedule.enabled) "${client.mac} · ${rules.schedule.startTime}–${rules.schedule.endTime}"
                                else "${client.mac} · ${loc("off", "kapalı")}",
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Schedule", "Zaman planı"), "${client.mac} · ${result.message}", false)
                        }
                        isApplyingRateLimit = false
                    }
                },
                networkState = networkState,
                isApplyingNetwork = isApplyingNetwork,
                onSaveClientDns = { override ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.setClientDns(override)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(loc("Device DNS", "Cihaz DNS"), "${override.mac} · ${override.mode.label}", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device DNS", "Cihaz DNS"), "${override.mac} · ${result.message}", false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveClientQos = { mac, priority ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.setClientQos(mac, priority)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(loc("Device QoS", "Cihaz QoS"), "$mac · ${priority.label}", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device QoS", "Cihaz QoS"), "$mac · ${result.message}", false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveClientVpn = { mac, action ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.setClientVpn(mac, action)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(loc("Device VPN", "Cihaz VPN"), "$mac · ${action.label}", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device VPN", "Cihaz VPN"), "$mac · ${result.message}", false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveClientGroup = { mac, groupId ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.setClientGroup(mac, groupId)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(loc("Device group", "Cihaz grubu"), "$mac · ${groupId ?: loc("none", "yok")}", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device group", "Cihaz grubu"), "$mac · ${result.message}", false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveClientAllowlist = { mac, enabled ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.setClientAllowlist(mac, enabled)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(loc("Device allowlist", "Cihaz allowlist"), "$mac · ${if (enabled) loc("on", "açık") else loc("off", "kapalı")}", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device allowlist", "Cihaz allowlist"), "$mac · ${result.message}", false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveFirewall = { updatedFirewall ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.saveFirewall(updatedFirewall)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(
                                loc("Firewall", "Güvenlik duvarı"),
                                loc("${updatedFirewall.rules.size} rules saved", "${updatedFirewall.rules.size} kural kaydedildi"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Firewall", "Güvenlik duvarı"), result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveClientTtl = { override ->
                    if (!isApplyingTtl) scope.launch {
                        isApplyingTtl = true
                        val (result, refreshed) = TtlManager.setClientOverride(
                            override = override,
                            hotspotInterfaceName = scanResult?.hotspotInterfaceName,
                            nativeLibraryDir = context.applicationInfo.nativeLibraryDir,
                        )
                        if (refreshed != null) ttlState = refreshed
                        showFeedback(result.message, isError = !result.success)
                        logAction(loc("Device TTL", "Cihaz TTL"), "${override.macAddress} · ${result.message}", result.success)
                        isApplyingTtl = false
                    }
                },
                isApplyingTtl = isApplyingTtl,
                speedUnit = speedUnit,
                onChangeSpeedUnit = { unit ->
                    speedUnit = unit
                    saveSpeedUnit(context, unit)
                },
                onWakeClient = { client ->
                    scope.launch {
                        val res = NetworkToolsManager.sendWakeOnLan(client.mac, scanResult?.hotspotInterfaceName)
                        showFeedback(res.summary, isError = !res.ok)
                        logAction("Wake-on-LAN", "${client.displayName ?: client.mac} · ${res.summary}", res.ok)
                    }
                },
                onLogAction = ::logAction,
                onFeedback = ::showFeedback,
                onSaveDeviceName = { mac, name ->
                    val cleanedName = name?.trim()?.takeIf(String::isNotEmpty)?.take(40)
                    deviceNames = deviceNames.toMutableMap().apply {
                        if (cleanedName == null) remove(mac) else put(mac, cleanedName)
                    }
                    saveDeviceName(context, mac, cleanedName)
                    selectedDeviceClient = selectedDeviceClient?.copy(customName = cleanedName)
                    scope.launch { CoreWebPanelManager.syncDeviceName(mac, cleanedName) }
                },
                modifier = Modifier.fillMaxSize(),
            )
            Destination.System -> SystemScreen(
                result = scanResult,
                isScanning = isScanning,
                ttlState = ttlState,
                isApplyingTtl = isApplyingTtl,
                webPanelStatus = webPanelStatus,
                webPasswordConfigured = webPasswordConfigured,
                onSaveWebPassword = { password ->
                    val ok = password.length in 6..128
                    if (!ok) {
                        showFeedback(loc("Password must be at least 6 characters.", "Parola en az 6 karakter olmalı."), isError = true)
                    } else {
                        scope.launch {
                            val (saved, st) = CoreWebPanelManager.updateConfig(password = password, invalidateSessions = true)
                            webPanelStatus = st
                            if (saved) {
                                showFeedback(loc("Web panel password saved.", "Web paneli parolası kaydedildi."))
                                logAction(loc("Web panel password", "Web paneli parolası"), loc("Updated", "Güncellendi"), true)
                            } else {
                                showFeedback(st.error ?: loc("Could not save password.", "Parola kaydedilemedi."), isError = true)
                            }
                        }
                    }
                    ok
                },
                onToggleWebPanel = { enabled, port ->
                    if (enabled && port !in 1024..65535) {
                        showFeedback(loc("Port must be between 1024 and 65535.", "Port 1024 ile 65535 arasında olmalı."), isError = true)
                    } else {
                        scope.launch {
                            val (ok, st) = CoreWebPanelManager.updateConfig(
                                enabled = enabled,
                                port = if (enabled) port else null,
                            )
                            webPanelStatus = st
                            if (!ok) {
                                showFeedback(st.error ?: loc("Could not update web panel.", "Web paneli güncellenemedi."), isError = true)
                            }
                        }
                    }
                },
                onToggleWebAutoStart = { enabled ->
                    scope.launch {
                        val (ok, st) = CoreWebPanelManager.updateConfig(autoStart = enabled)
                        webPanelStatus = st
                        if (!ok) showFeedback(st.error ?: loc("Could not update auto-start.", "Otomatik başlatma güncellenemedi."), isError = true)
                    }
                },
                onCopyWebUrl = { url ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(loc("Pocket Router Web Panel", "Pocket Router Web Paneli"), url))
                    showFeedback(loc("Admin URL copied: $url", "Yönetim adresi kopyalandı: $url"))
                },
                onToggleWebTls = { enabled ->
                    scope.launch {
                        val (ok, st) = CoreWebPanelManager.updateConfig(tlsEnabled = enabled)
                        webPanelStatus = st
                        val msg = if (!ok) {
                            st.error ?: loc("Could not update TLS setting.", "TLS ayarı güncellenemedi.")
                        } else if (st.running) {
                            if (enabled) loc("Web panel restarted with HTTPS (TLS).", "Web paneli HTTPS (TLS) ile yeniden başlatıldı.")
                            else loc("Web panel restarted with HTTP.", "Web paneli HTTP olarak yeniden başlatıldı.")
                        } else {
                            if (enabled) loc("HTTPS (TLS) enabled.", "HTTPS (TLS) etkinleştirildi.")
                            else loc("HTTPS (TLS) disabled.", "HTTPS (TLS) kapatıldı.")
                        }
                        showFeedback(msg, isError = !ok)
                        logAction(loc("Web panel TLS", "Web paneli TLS"), msg, ok)
                    }
                },
                onRegenerateWebCert = {
                    scope.launch {
                        val (ok, st) = CoreWebPanelManager.updateConfig(regenerateCert = true)
                        webPanelStatus = st
                        val msg = if (ok) loc("TLS certificate renewed.", "TLS sertifikası yenilendi.")
                        else (st.error ?: loc("Could not renew certificate.", "Sertifika yenilenemedi."))
                        showFeedback(msg, isError = !ok)
                        logAction(loc("TLS certificate renewed", "TLS sertifikası yenilendi"), msg, ok)
                    }
                },
                onCopyCertFingerprint = { fingerprint ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Pocket Router TLS SHA-256", fingerprint))
                    showFeedback(loc("SHA-256 fingerprint copied.", "SHA-256 parmak izi kopyalandı."))
                },
                onApplyTtl = { ipv4Enabled, ipv4Ttl, ipv6Enabled, ipv6HopLimit ->
                    if (!isApplyingTtl) scope.launch {
                        isApplyingTtl = true
                        val (result, refreshed) = TtlManager.applyGlobal(
                            ipv4Enabled = ipv4Enabled,
                            ipv4Ttl = ipv4Ttl,
                            ipv6Enabled = ipv6Enabled,
                            ipv6HopLimit = ipv6HopLimit,
                            hotspotInterfaceName = scanResult?.hotspotInterfaceName,
                            nativeLibraryDir = context.applicationInfo.nativeLibraryDir,
                        )
                        if (refreshed != null) ttlState = refreshed
                        showFeedback(result.message, isError = !result.success)
                        logAction(loc("Global TTL", "Genel TTL"), result.message, result.success)
                        isApplyingTtl = false
                    }
                },
                onScan = {
                    if (!isScanning) {
                        scope.launch { scanAndRefreshPolicies() }
                    }
                },
                hiddenClientsBlocked = unknownBlockEnabled,
                onToggleHiddenClientsBlock = { enabled ->
                    UnknownClientManager.setBlockEnabled(context, enabled)
                    unknownBlockEnabled = enabled
                    logAction(
                        loc("Unknown device policy", "Bilinmeyen cihaz politikası"),
                        if (enabled) loc("Auto-block enabled", "Otomatik engel açıldı") else loc("Auto-block disabled", "Otomatik engel kapatıldı"),
                        true,
                    )
                    scope.launch {
                        UnknownClientManager.syncDaemonPolicy(context, telemetry.policyStates.keys + deviceNames.keys)
                        if (!enabled) {
                            // When disabling this policy, only lift blocks created by it;
                            // leave manually blocked devices untouched.
                            val interfaceName = scanResult?.hotspotInterfaceName
                            if (interfaceName != null) {
                                isApplyingRateLimit = true
                                val autoBlocked = UnknownClientManager.takeAutoBlocked(context) + UnknownClientManager.takeDaemonAutoBlocked()
                                var released = 0
                                telemetry.policyStates.values.filter { state ->
                                    state.blocked && state.macAddress?.lowercase() in autoBlocked
                                }.forEach { state ->
                                    val result = QuotaManager.setBlocked(interfaceName, state.address, state.macAddress.orEmpty(), false, state.tcPreference)
                                    if (result.success) released++
                                }
                                telemetry.policyStates = QuotaManager.readAll()
                                isApplyingRateLimit = false
                                if (released > 0) showFeedback(
                                    loc(
                                        "Access restored for $released auto-blocked devices.",
                                        "Otomatik engellenen $released cihazın erişimi açıldı.",
                                    ),
                                )
                            }
                        }
                    }
                },
                globalPolicy = globalPolicyState,
                isApplyingGlobalPolicy = isApplyingGlobalPolicy,
                onSaveGlobalPolicy = { quotaBytes, period, action, startDate, endDate, enabled, downMbps, upMbps, throttleMbps ->
                    if (!isApplyingGlobalPolicy) scope.launch {
                        isApplyingGlobalPolicy = true
                        val result = GlobalPolicyManager.save(enabled, quotaBytes, period, action, startDate, endDate, downMbps, upMbps, throttleMbps)
                        if (result.success) {
                            globalPolicyState = GlobalPolicyManager.read()
                            showFeedback(result.message)
                            logAction(
                                loc("Shared policy", "Ortak politika"),
                                if (enabled) loc("Quota ${formatBytes(quotaBytes)} (${period.label})", "Kota ${formatBytes(quotaBytes)} (${period.label})")
                                else loc("Shared quota off", "Ortak kota kapalı"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Shared policy", "Ortak politika"), result.message, false)
                        }
                        isApplyingGlobalPolicy = false
                    }
                },
                usageHistory = usageHistorySnapshot,
                telemetry = telemetry,
                deviceNames = deviceNames,
                onExportUsageCsv = {
                    pendingExport = "csv"
                    documentCreator.launch(UsageHistory.defaultFileName())
                },
                onBackupExport = { includeCounters ->
                    scope.launch {
                        isBackupBusy = true
                        val result = BackupManager.export(context, includeCounters)
                        isBackupBusy = false
                        when {
                            !result.success -> showFeedback(result.message, isError = true)
                            result.document == null -> showFeedback(result.message, isError = true)
                            else -> {
                                pendingBackupDocument = result.document
                                pendingExport = "backup"
                                documentCreator.launch(BackupManager.defaultFileName())
                            }
                        }
                    }
                },
                onBackupRestore = { documentPicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                isBackupBusy = isBackupBusy,
                networkState = networkState,
                isApplyingNetwork = isApplyingNetwork,
                hotspotInfo = hotspotInfo,
                isTestingDns = isTestingDns,
                onSaveNetworkPolicy = { dns, firewall, qos, vpn, wan ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val current = networkState ?: NetworkPolicyManager.NetworkState()
                        val result = NetworkPolicyManager.save(
                            dns,
                            firewall.copy(webPanelPort = webPanelStatus.port),
                            qos,
                            vpn,
                            wan,
                            current.portForwards,
                            current.staticRoutes,
                            current.alerts,
                            current.groups,
                            current.dhcp,
                        )
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(loc("Network policy", "Ağ politikası"), result.message, true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Network policy", "Ağ politikası"), result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveAlertPolicy = { alerts ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.saveAlerts(alerts)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(
                                loc("Notification settings", "Bildirim ayarları"),
                                if (alerts.enabled) loc("Webhook enabled", "Webhook etkin") else loc("Webhook off", "Webhook kapalı"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Notification settings", "Bildirim ayarları"), result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveGroups = { groups ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.saveGroups(groups)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(
                                loc("Device groups", "Cihaz grupları"),
                                loc("${groups.size} groups saved", "${groups.size} grup kaydedildi"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device groups", "Cihaz grupları"), result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveDhcp = { dhcp ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.saveDhcp(dhcp)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(
                                loc("DHCP settings", "DHCP ayarları"),
                                if (dhcp.enabled) loc("${dhcp.mode.label} · ${dhcp.reservations.size} reservations", "${dhcp.mode.label} · ${dhcp.reservations.size} rezervasyon")
                                else loc("DHCPd off", "DHCPd kapalı"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("DHCP settings", "DHCP ayarları"), result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveWireGuard = { wgPolicy ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.saveWireGuard(wgPolicy)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(
                                "WireGuard VPN",
                                if (wgPolicy.enabled) loc("${wgPolicy.role.label} · ${wgPolicy.peers.size} peers", "${wgPolicy.role.label} · ${wgPolicy.peers.size} eş")
                                else loc("WireGuard off", "WireGuard kapalı"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction("WireGuard VPN", result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onGenerateWgKeypair = { NetworkPolicyManager.generateWireGuardKeypair() },
                onSaveOpenVpn = { ovpnPolicy, rawContent ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.saveOpenVpn(ovpnPolicy, rawContent)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(loc("OpenVPN profile", "OpenVPN profili"), ovpnPolicy.profileName.ifBlank { "profile.ovpn" }, true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("OpenVPN profile", "OpenVPN profili"), result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSavePortal = { portalPolicy ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.savePortal(portalPolicy)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(
                                "Captive Portal",
                                if (portalPolicy.enabled) loc("${portalPolicy.mode.label} · ${portalPolicy.vouchers.size} codes", "${portalPolicy.mode.label} · ${portalPolicy.vouchers.size} kod")
                                else loc("Portal off", "Portal kapalı"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction("Captive Portal", result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onRevokePortalSession = { mac ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.revokePortalSession(mac)
                        if (result.success) networkState = NetworkPolicyManager.read()
                        showFeedback(result.message, isError = !result.success)
                        logAction(loc("Revoke portal session", "Portal oturum kes"), mac, result.success)
                        isApplyingNetwork = false
                    }
                },
                onSavePortForwards = { rules ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.savePortForwards(rules)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(
                                loc("Port forwarding", "Port yönlendirme"),
                                loc("${rules.size} rules saved", "${rules.size} kural kaydedildi"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Port forwarding", "Port yönlendirme"), result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveStaticRoutes = { rules ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.saveStaticRoutes(rules)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(
                                loc("Static routes", "Statik rotalar"),
                                loc("${rules.size} routes saved", "${rules.size} rota kaydedildi"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Static routes", "Statik rotalar"), result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onTestDns = { serverIp ->
                    if (!isTestingDns) scope.launch {
                        isTestingDns = true
                        val (ok, message) = NetworkPolicyManager.testDnsReachability(serverIp)
                        showFeedback(message, isError = !ok)
                        isTestingDns = false
                    }
                },
                onOpenHotspotSettings = {
                    if (!HotspotConfigManager.openSystemHotspotSettings(context)) {
                        showFeedback(loc("Could not open Android hotspot settings.", "Android hotspot ayarları açılamadı."), isError = true)
                    }
                },
                coreModule = scanResult?.coreModule,
                isRestartingCore = isRestartingCore,
                onRestartCore = {
                    if (!isRestartingCore) scope.launch {
                        isRestartingCore = true
                        val res = QuotaManager.restartCoreDaemon()
                        showFeedback(res.message, isError = !res.success)
                        logAction(loc("Core service restart", "Core servis yeniden başlatma"), res.message, res.success)
                        val refreshed = RootDiagnostics.scan()
                        scanResult = refreshed
                        isRestartingCore = false
                    }
                },
                isClearingAllPolicies = isClearingAllPolicies,
                onClearAllPolicies = {
                    if (!isClearingAllPolicies) scope.launch {
                        isClearingAllPolicies = true
                        val res = PolicyCleanupManager.clearAllPolicies(
                            context = context,
                            hotspotInterfaceName = scanResult?.hotspotInterfaceName,
                            nativeLibraryDir = context.applicationInfo.nativeLibraryDir,
                            source = loc("App", "Uygulama"),
                        )
                        rateLimits = loadSavedRateLimits(context)
                        unknownBlockEnabled = UnknownClientManager.isBlockEnabled(context)
                        telemetry.policyStates = QuotaManager.readAll()
                        telemetry.trafficUsage = emptyMap()
                        globalPolicyState = GlobalPolicyManager.read()
                        networkState = NetworkPolicyManager.read()
                        if (scanResult?.rootGranted == true) {
                            ttlState = TtlManager.probeAndReadStatus(
                                scanResult?.hotspotInterfaceName,
                                context.applicationInfo.nativeLibraryDir,
                            )
                            daemonEvents = UnknownClientManager.readDaemonEvents().recent
                            daemonErrTail = AuditLogManager.readDaemonErrorTail()
                        }
                        auditEntries = AuditLogManager.read(context)
                        showFeedback(res.message, isError = !res.success)
                        isClearingAllPolicies = false
                    }
                },
                auditEntries = auditEntries,
                daemonEvents = daemonEvents,
                daemonErrTail = daemonErrTail,
                onRefreshLogs = {
                    scope.launch {
                        auditEntries = CoreWebPanelManager.fetchAudit() ?: AuditLogManager.read(context)
                        if (scanResult?.rootGranted == true) {
                            daemonEvents = UnknownClientManager.readDaemonEvents().recent
                            daemonErrTail = AuditLogManager.readDaemonErrorTail()
                        }
                    }
                },
                onClearAuditLog = {
                    AuditLogManager.clear(context)
                    auditEntries = emptyList()
                    scope.launch { CoreWebPanelManager.clearLogs("audit") }
                    showFeedback(loc("Local audit log cleared.", "Yerel işlem günlüğü temizlendi."))
                },
                speedUnit = speedUnit,
                onChangeSpeedUnit = { unit ->
                    speedUnit = unit
                    saveSpeedUnit(context, unit)
                },
                onLogAction = ::logAction,
                onFeedback = ::showFeedback,
                scrollState = systemScrollState,
                modifier = Modifier.fillMaxSize(),
                requestedSubScreen = requestedSystemSubScreen,
                onConsumeRequestedSubScreen = { requestedSystemSubScreen = null },
            )
        }
        }
    }
}
