package dev.pocketrouter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import java.util.Locale
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PocketRouterTheme { PocketRouterApp() } }
    }
}

private enum class Destination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Router("Router", Icons.Filled.Router, Icons.Outlined.Router),
    Devices("Cihazlar", Icons.Filled.Devices, Icons.Outlined.Devices),
    System("Sistem", Icons.Filled.Settings, Icons.Outlined.Settings),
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PocketRouterApp() {
    val context = LocalContext.current
    var selectedDestination by remember { mutableIntStateOf(0) }
    var selectedDeviceClient by remember { mutableStateOf<HotspotClient?>(null) }
    var scanResult by remember { mutableStateOf<RootScanResult?>(null) }
    var deviceNames by remember(context) { mutableStateOf(loadSavedDeviceNames(context)) }
    var isScanning by remember { mutableStateOf(false) }
    var rateLimits by remember(context) { mutableStateOf(loadSavedRateLimits(context)) }
    var isApplyingRateLimit by remember { mutableStateOf(false) }
    var trafficUsage by remember { mutableStateOf<Map<String, TrafficUsage>>(emptyMap()) }
    var policyStates by remember { mutableStateOf<Map<String, QuotaState>>(emptyMap()) }
    var liveClientRates by remember { mutableStateOf<Map<String, LiveTrafficRate>>(emptyMap()) }
    var liveHotspotRate by remember { mutableStateOf<LiveTrafficRate?>(null) }
    var liveHotspotCounters by remember { mutableStateOf<InterfaceCounters?>(null) }
    var liveWanRate by remember { mutableStateOf<LiveTrafficRate?>(null) }
    var liveWanCounters by remember { mutableStateOf<InterfaceCounters?>(null) }
    var previousSnapshot by remember { mutableStateOf<LiveTrafficSnapshot?>(null) }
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
    val webPanelStatus by WebPanelService.status.collectAsState()
    val webMutationRevision by WebPanelService.mutationRevision.collectAsState()
    var webPasswordConfigured by remember(context) { mutableStateOf(WebPanelAuth.hasPassword(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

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

    fun showFeedback(message: String, isError: Boolean = false) {
        scope.launch {
            snackbarHostState.showSnackbar(
                message = message,
                duration = if (isError) SnackbarDuration.Long else SnackbarDuration.Short,
            )
        }
    }

    // Bilinmeyen cihazlar: yeni MAC görüldüğünde bildirir; kullanıcı politikayı
    // açtıysa cihazı profile yazıp engeller. İlk tarama bildirim üretmez.
    suspend fun handleUnknownClients(scanned: RootScanResult) {
        if (!scanned.rootGranted) return
        val online = scanned.hotspotClients.filter { it.isOnline }
        val baseline = scanned.hotspotClients.map { it.mac } +
            deviceNames.keys +
            policyStates.values.mapNotNull { it.macAddress }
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
            val used = (rateLimits.values.mapNotNull { it.tcPreference } + policyStates.values.map { it.tcPreference }).toMutableSet()
            val blockedMacs = mutableListOf<String>()
            newClients.forEach { client ->
                // Profil zaten varsa (ör. ensureClientProfiles) kendi tercihini koru.
                val pref = policyStates[client.mac.lowercase()]?.tcPreference
                    ?: TcRateLimiter.allocateTcPreference(client.mac, used)
                if (QuotaManager.setBlocked(interfaceName, client.address, client.mac, true, pref).success) {
                    used += pref
                    blockedMacs += client.mac
                }
            }
            UnknownClientManager.recordAutoBlocked(context, blockedMacs)
            policyStates = QuotaManager.readAll()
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
                    RateLimitResult(true, "Hız profili daemon tarafından yönetiliyor.")
                }
                if (!applied.success) {
                    showFeedback("${client.displayName ?: client.address} hız kuralı taşınamadı: ${applied.message}", isError = true)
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
            if (live != null) applySnapshot(live) else policyStates = QuotaManager.readAll()
            if (scanned.rootGranted) {
                ttlState = TtlManager.probeAndReadStatus(
                    scanned.hotspotInterfaceName,
                    context.applicationInfo.nativeLibraryDir,
                )
                networkState = NetworkPolicyManager.read()
                hotspotInfo = HotspotConfigManager.read(scanned.hotspotInterfaceName)
            } else {
                ttlState = null
                networkState = null
                hotspotInfo = null
            }
            globalPolicyState = GlobalPolicyManager.read()
            UsageHistory.read()?.let { usageHistorySnapshot = it }
            handleUnknownClients(scanned)
        } catch (error: Exception) {
            showFeedback(error.localizedMessage ?: "Cihazlar yenilenemedi.", isError = true)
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
                    )?.let(::applySnapshot)
                }
                delay(1500L)
            }
        }
    }

    // Açılışta bir kez: hotspot hazır olunca web panelini başlatır.
    var autoStartHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(lifecycleOwner) {
        if (autoStartHandled) return@LaunchedEffect
        if (!WebPanelAuth.isAutoStartEnabled(context) || !WebPanelAuth.hasPassword(context)) {
            autoStartHandled = true
            return@LaunchedEffect
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (!autoStartHandled) {
                val iface = scanResult?.hotspotInterfaceName
                val endpoint = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    WebPanelServer.findHotspotEndpoint(iface)
                }
                if (WebPanelService.status.value.running) {
                    autoStartHandled = true
                } else if (endpoint != null) {
                    if (WebPanelService.start(context, endpoint.interfaceName)) {
                        autoStartHandled = true
                    } else {
                        delay(3000L)
                    }
                } else {
                    delay(3000L)
                }
            }
        }
    }

    LaunchedEffect(webMutationRevision) {
        if (webMutationRevision == 0L) return@LaunchedEffect
        deviceNames = loadSavedDeviceNames(context)
        rateLimits = loadSavedRateLimits(context)
        selectedDeviceClient = selectedDeviceClient?.let { it.copy(customName = deviceNames[it.mac]) }
        policyStates = QuotaManager.readAll()
        globalPolicyState = GlobalPolicyManager.read()
        networkState = NetworkPolicyManager.read()
        unknownBlockEnabled = UnknownClientManager.isBlockEnabled(context)
        UsageHistory.read()?.let { usageHistorySnapshot = it }
        if (scanResult?.rootGranted == true) {
            ttlState = TtlManager.probeAndReadStatus(
                scanResult?.hotspotInterfaceName,
                context.applicationInfo.nativeLibraryDir,
            )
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

    // Android 13+: bilinmeyen cihaz bildirimleri için çalışma zamanı izni.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Dışa aktarma/geri yükleme dosya seçicileri. Hangi belgenin yazılacağını
    // bekleyen işlem `pendingExport` ile taşınır (csv | backup).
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
                val csv = UsageHistory.toCsv(snapshot, policyStates, deviceNames)
                val written = runCatching {
                    context.contentResolver.openOutputStream(target)?.use { stream ->
                        stream.write(csv.toByteArray(Charsets.UTF_8))
                    }
                }.isSuccess
                showFeedback(if (written) "Kullanım CSV dosyası kaydedildi." else "CSV yazılamadı.", isError = !written)
            } else if (kind == "backup") {
                val document = pendingBackupDocument
                pendingBackupDocument = null
                val result = if (document == null) {
                    BackupManager.Result(false, "Yedek belgesi hazırlanamadı.")
                } else {
                    BackupManager.writeDocumentTo(context, document, target)
                }
                showFeedback(result.message, isError = !result.success)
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
                BackupManager.Result(false, "Seçilen dosya geçerli bir Pocket Router yedeği değil.")
            } else {
                BackupManager.restore(context, document)
            }
            if (result.success) {
                deviceNames = loadSavedDeviceNames(context)
                policyStates = QuotaManager.readAll()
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
            } else {
                showFeedback(result.message, isError = true)
            }
            isBackupBusy = false
        }
    }

    BackHandler(enabled = selectedDeviceClient != null) { selectedDeviceClient = null }

    val routerScrollState = rememberScrollState()
    val devicesListState = rememberLazyListState()
    val systemScrollState = rememberScrollState()
    val motionScheme = MaterialTheme.motionScheme
    val onlineClientCount = scanResult?.hotspotClients?.count { it.isPresenceKnown && it.isOnline } ?: 0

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
                                if (destination == Destination.Devices && onlineClientCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge {
                                                Text(if (onlineClientCount > 999) "999+" else onlineClientCount.toString())
                                            }
                                        },
                                    ) {
                                        Icon(icon, contentDescription = "$onlineClientCount bağlı hotspot istemcisi")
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
                liveHotspotRate = liveHotspotRate,
                liveHotspotCounters = liveHotspotCounters,
                liveWanRate = liveWanRate,
                liveWanCounters = liveWanCounters,
                webPanelStatus = webPanelStatus,
                onCopyWebUrl = { url ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Pocket Router Web Paneli", url))
                    showFeedback("Yönetim adresi kopyalandı: $url")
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
                hotspotClients = scanResult?.hotspotClients.orEmpty().map { client ->
                    client.copy(customName = deviceNames[client.mac])
                },
                scanDone = scanResult != null,
                isRefreshing = isScanning,
                onRefreshDevices = {
                    if (!isScanning) scope.launch { scanAndRefreshPolicies() }
                },
                listState = devicesListState,
                hotspotInterfaceName = scanResult?.hotspotInterfaceName,
                rateLimits = rateLimits,
                usedTcPreferences = (rateLimits.values.mapNotNull { it.tcPreference } + policyStates.values.map { it.tcPreference }).toSet(),
                trafficUsage = trafficUsage,
                policyStates = policyStates,
                liveClientRates = liveClientRates,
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
                            if (live != null) applySnapshot(live)
                            else {
                                if (config != null) {
                                    val mac = config.macAddress.orEmpty().lowercase()
                                    TcRateLimiter.readUsage(config)?.let { usage -> trafficUsage = trafficUsage + (mac to usage) }
                                }
                                policyStates = QuotaManager.readAll()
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
                        val existing = policyStates[mac]
                        val pref = config.tcPreference ?: existing?.tcPreference ?: TcRateLimiter.allocateTcPreference(
                            mac,
                            (rateLimits.values.mapNotNull { it.tcPreference } + policyStates.values.map { it.tcPreference }).toSet(),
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
                            policyStates = QuotaManager.readAll()
                            TcRateLimiter.readUsage(macConfig)?.let { trafficUsage = trafficUsage + (mac to it) }
                            showFeedback("Hız sınırı güncellendi.")
                        } else {
                            showFeedback(result.message, isError = true)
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
                            RateLimitResult(false, "Kuralı daemon'a devretmek için cihazın MAC adresi gerekli.")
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
                            trafficUsage = trafficUsage - mac
                            policyStates = QuotaManager.readAll()
                            showFeedback("Hız sınırı kaldırıldı.")
                        } else {
                            showFeedback(result.message, isError = true)
                        }
                        isApplyingRateLimit = false
                    }
                },
                onSetQuota = { interfaceName, address, macAddress, quotaBytes, tcPreference, period, action, periodStartDate, periodEndDate, throttleMbps ->
                    if (!isApplyingRateLimit) scope.launch {
                        isApplyingRateLimit = true
                        val mac = macAddress.lowercase()
                        val speed = rateLimits[mac] ?: policyStates[mac]?.rateLimit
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
                            val currentRules = policyStates[mac]?.rules ?: ClientRules()
                            if (action == QuotaAction.THROTTLE || currentRules.throttleMbps != throttleMbps) {
                                QuotaManager.saveClientRules(
                                    interfaceName,
                                    address,
                                    macAddress,
                                    tcPreference,
                                    currentRules.copy(throttleMbps = throttleMbps.coerceIn(1, 1000)),
                                )
                            }
                            policyStates = QuotaManager.readAll()
                            val savedSpeed = policyStates[mac]?.rateLimit ?: speed
                            if (savedSpeed != null) {
                                rateLimits = rateLimits + (mac to savedSpeed)
                                saveRateLimit(context, savedSpeed)
                            }
                            val actionNote = if (action == QuotaAction.THROTTLE) "${action.label} · ${throttleMbps.coerceIn(1, 1000)} Mbit/s" else action.label
                            showFeedback("Kota kaydedildi (${period.label} · $actionNote).")
                        } else {
                            showFeedback(result.message, isError = true)
                        }
                        isApplyingRateLimit = false
                    }
                },
                onResetQuotaPeriod = { interfaceName, address, macAddress, tcPreference ->
                    if (!isApplyingRateLimit) scope.launch {
                        isApplyingRateLimit = true
                        val result = QuotaManager.resetPeriodUsage(interfaceName, address, macAddress, tcPreference)
                        if (result.success) {
                            policyStates = QuotaManager.readAll()
                            showFeedback("Dönem sayacı sıfırlandı; toplam kullanım korundu.")
                        } else {
                            showFeedback(result.message, isError = true)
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
                                policyStates = QuotaManager.readAll()
                                showFeedback("Kota kaldırıldı.")
                            } else {
                                showFeedback(result.message, isError = true)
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
                            policyStates = QuotaManager.readAll()
                            showFeedback(
                                if (blocked) "${client.displayName ?: client.address} internet erişimi kesildi."
                                else "${client.displayName ?: client.address} internet erişimi açıldı.",
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                        }
                        isApplyingRateLimit = false
                    }
                },
                onSetTimedBlock = { client, blockUntilEpoch, tcPreference ->
                    val interfaceName = scanResult?.hotspotInterfaceName
                    if (!isApplyingRateLimit && interfaceName != null) scope.launch {
                        isApplyingRateLimit = true
                        val result = QuotaManager.setTimedBlock(interfaceName, client.address, client.mac, tcPreference, blockUntilEpoch)
                        if (result.success) {
                            policyStates = QuotaManager.readAll()
                            val label = if (blockUntilEpoch > 0L) {
                                val untilText = java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date(blockUntilEpoch * 1000L))
                                "${client.displayName ?: client.address} $untilText saatine kadar engellendi."
                            } else {
                                "${client.displayName ?: client.address} süreli engeli kaldırıldı."
                            }
                            showFeedback(label)
                        } else {
                            showFeedback(result.message, isError = true)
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
                            policyStates = QuotaManager.readAll()
                            showFeedback(
                                if (rules.schedule.enabled) "Zaman planı kaydedildi (${rules.schedule.startTime}–${rules.schedule.endTime})."
                                else "Zaman planı kapatıldı.",
                            )
                        } else {
                            showFeedback(result.message, isError = true)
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
                        } else {
                            showFeedback(result.message, isError = true)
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
                        } else {
                            showFeedback(result.message, isError = true)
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
                        } else {
                            showFeedback(result.message, isError = true)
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
                        isApplyingTtl = false
                    }
                },
                isApplyingTtl = isApplyingTtl,
                onSaveDeviceName = { mac, name ->
                    val cleanedName = name?.trim()?.takeIf(String::isNotEmpty)?.take(40)
                    deviceNames = deviceNames.toMutableMap().apply {
                        if (cleanedName == null) remove(mac) else put(mac, cleanedName)
                    }
                    saveDeviceName(context, mac, cleanedName)
                    selectedDeviceClient = selectedDeviceClient?.copy(customName = cleanedName)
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
                    val error = WebPanelAuth.setPassword(context, password)
                    if (error == null) {
                        webPasswordConfigured = true
                        WebPanelService.invalidateSessions(context)
                        showFeedback("Web paneli parolası kaydedildi.")
                    } else {
                        showFeedback(error, isError = true)
                    }
                    error == null
                },
                onToggleWebPanel = { enabled, port ->
                    if (enabled) {
                        if (!WebPanelAuth.setPort(context, port)) {
                            showFeedback("Port 1024 ile 65535 arasında olmalı.", isError = true)
                        } else {
                            WebPanelService.start(context, scanResult?.hotspotInterfaceName)
                        }
                    } else {
                        WebPanelService.stop(context)
                    }
                },
                onCopyWebUrl = { url ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Pocket Router Web Paneli", url))
                    showFeedback("Yönetim adresi kopyalandı: $url")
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
                    scope.launch {
                        UnknownClientManager.syncDaemonPolicy(context, policyStates.keys + deviceNames.keys)
                        if (!enabled) {
                            // Politikayı kapatırken yalnızca bu politikanın kurduğu
                            // engelleri kaldır; elle engellenen cihazlara dokunma.
                            val interfaceName = scanResult?.hotspotInterfaceName
                            if (interfaceName != null) {
                                isApplyingRateLimit = true
                                val autoBlocked = UnknownClientManager.takeAutoBlocked(context) + UnknownClientManager.takeDaemonAutoBlocked()
                                var released = 0
                                policyStates.values.filter { state ->
                                    state.blocked && state.macAddress?.lowercase() in autoBlocked
                                }.forEach { state ->
                                    val result = QuotaManager.setBlocked(interfaceName, state.address, state.macAddress.orEmpty(), false, state.tcPreference)
                                    if (result.success) released++
                                }
                                policyStates = QuotaManager.readAll()
                                isApplyingRateLimit = false
                                if (released > 0) showFeedback("Otomatik engellenen $released cihazın erişimi açıldı.")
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
                        } else {
                            showFeedback(result.message, isError = true)
                        }
                        isApplyingGlobalPolicy = false
                    }
                },
                usageHistory = usageHistorySnapshot,
                clientStates = policyStates,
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
                        )
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                        } else {
                            showFeedback(result.message, isError = true)
                        }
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
                        } else {
                            showFeedback(result.message, isError = true)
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
                        } else {
                            showFeedback(result.message, isError = true)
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
                        showFeedback("Android hotspot ayarları açılamadı.", isError = true)
                    }
                },
                coreModule = scanResult?.coreModule,
                isRestartingCore = isRestartingCore,
                onRestartCore = {
                    if (!isRestartingCore) scope.launch {
                        isRestartingCore = true
                        val res = QuotaManager.restartCoreDaemon()
                        showFeedback(res.message, isError = !res.success)
                        val refreshed = RootDiagnostics.scan()
                        scanResult = refreshed
                        isRestartingCore = false
                    }
                },
                scrollState = systemScrollState,
                modifier = Modifier.fillMaxSize(),
            )
        }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun RouterScreen(
    result: RootScanResult?,
    isScanning: Boolean,
    liveHotspotRate: LiveTrafficRate?,
    liveHotspotCounters: InterfaceCounters?,
    liveWanRate: LiveTrafficRate?,
    liveWanCounters: InterfaceCounters?,
    webPanelStatus: WebPanelStatus,
    onCopyWebUrl: (String) -> Unit,
    onScan: () -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        MediumFlexibleTopAppBar(
            title = { Text("Pocket Router") },
            subtitle = { Text("Telefonunu yönetilebilir router’a dönüştür") },
            scrollBehavior = scrollBehavior,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            HeroCard(result = result, isScanning = isScanning, onScan = onScan)
            Spacer(Modifier.height(18.dp))

            Text("İlk kontroller", style = MaterialTheme.typography.titleLargeEmphasized)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatusTile(
                    title = "Root erişimi",
                    value = when {
                        isScanning -> "Kontrol ediliyor"
                        result == null -> "Bekliyor"
                        result.rootGranted -> "Açık"
                        else -> "Yok"
                    },
                    icon = Icons.Outlined.Security,
                    positive = result?.rootGranted == true,
                    modifier = Modifier.weight(1f),
                )
                StatusTile(
                    title = "Hotspot arayüzü",
                    value = when {
                        isScanning -> "Taranıyor"
                        result == null -> "Bekliyor"
                        result.hotspotInterfaceName == null -> "Bulunamadı"
                        else -> result.hotspotInterfaceName
                    },
                    icon = Icons.Outlined.WifiTethering,
                    positive = result?.hotspotInterfaceName != null,
                    modifier = Modifier.weight(1f),
                )
            }

            if (result?.rootGranted == true && (liveHotspotCounters != null || liveWanCounters != null)) {
                Spacer(Modifier.height(18.dp))
                Text("Canlı trafik", style = MaterialTheme.typography.titleLargeEmphasized)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (liveHotspotCounters != null) {
                        TrafficSummaryTile(
                            title = "Hotspot (${result.hotspotInterfaceName ?: "LAN"})",
                            rate = liveHotspotRate,
                            counters = liveHotspotCounters,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (liveWanCounters != null) {
                        TrafficSummaryTile(
                            title = "WAN (${result.upstreamInterfaceName ?: "Mobil"})",
                            rate = liveWanRate,
                            counters = liveWanCounters,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            ExpressiveExpandable(
                visible = webPanelStatus.running && webPanelStatus.url != null,
                verticalSpacing = 0.dp,
            ) {
                webPanelStatus.url?.let { panelUrl ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                        shape = MaterialTheme.shapes.largeIncreased,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "Yerel web paneli etkin",
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                Text(
                                    "$panelUrl (yalnızca ${webPanelStatus.interfaceName ?: "LAN"})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = .85f),
                                )
                            }
                            FilledTonalButton(
                                onClick = { onCopyWebUrl(panelUrl) },
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text("Kopyala")
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
            if (result?.error != null) {
                Spacer(Modifier.height(14.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = MaterialTheme.shapes.largeIncreased,
                ) {
                    Text(result.error, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HeroCard(result: RootScanResult?, isScanning: Boolean, onScan: () -> Unit) {
    val motionScheme = MaterialTheme.motionScheme
    val headlineText = when {
        isScanning -> "Telefonu inceliyorum…"
        result == null -> "Önce cihazı tanıyalım"
        result.rootGranted && result.interfaces.isNotEmpty() -> "İlk kontroller tamam"
        result.rootGranted -> "Root var, arayüz bekleniyor"
        else -> "Root izni gerekli"
    }
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(animationSpec = motionScheme.defaultSpatialSpec()),
        shape = MaterialTheme.shapes.extraLargeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("Router hazırlığı", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.height(5.dp))
                    AnimatedContent(
                        targetState = headlineText,
                        transitionSpec = {
                            val effects = motionScheme.defaultEffectsSpec<Float>()
                            fadeIn(animationSpec = effects) togetherWith fadeOut(animationSpec = effects)
                        },
                        label = "hero_status_headline",
                    ) { text ->
                        Text(
                            text,
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Icon(Icons.Outlined.Router, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                result?.let { "Son tarama ${it.scannedAt}" } ?: "Root yöneticisiyle salt-okuma kontrolü başlat.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .82f),
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onScan,
                enabled = !isScanning,
                shapes = ButtonDefaults.shapes(),
            ) {
                if (isScanning) {
                    LoadingIndicator(
                        modifier = Modifier.size(24.dp),
                        color = LocalContentColor.current,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Taranıyor")
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (result == null) "Root & ağ taraması" else "Yeniden tara")
                }
            }
        }
    }
}

@Composable
private fun StatusTile(
    title: String,
    value: String,
    icon: ImageVector,
    positive: Boolean,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(16.dp)) {
            Icon(icon, contentDescription = null, tint = if (positive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(3.dp))
            Text(value, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DevicesScreen(
    selectedClient: HotspotClient?,
    onOpenClient: (HotspotClient) -> Unit,
    onCloseClient: () -> Unit,
    hotspotClients: List<HotspotClient>,
    scanDone: Boolean,
    isRefreshing: Boolean,
    onRefreshDevices: () -> Unit,
    listState: LazyListState,
    hotspotInterfaceName: String?,
    rateLimits: Map<String, RateLimitConfig>,
    usedTcPreferences: Set<Int>,
    trafficUsage: Map<String, TrafficUsage>,
    policyStates: Map<String, QuotaState>,
    liveClientRates: Map<String, LiveTrafficRate>,
    ttlState: TtlState?,
    isReadingUsage: Boolean,
    onRefreshUsage: (RateLimitConfig?) -> Unit,
    isApplyingRateLimit: Boolean,
    onApplyRateLimit: (RateLimitConfig) -> Unit,
    onRemoveRateLimit: (RateLimitConfig) -> Unit,
    onSetQuota: (String, String, String, Long, Int, QuotaPeriod, QuotaAction, String?, String?, Int) -> Unit,
    onRemoveQuota: (String, String, Int) -> Unit,
    onResetQuotaPeriod: (String, String, String, Int) -> Unit,
    onToggleBlock: (HotspotClient, Boolean, Int) -> Unit,
    onSetTimedBlock: (HotspotClient, Long, Int) -> Unit,
    onSaveClientRules: (HotspotClient, ClientRules, Int) -> Unit,
    networkState: NetworkPolicyManager.NetworkState?,
    isApplyingNetwork: Boolean,
    onSaveClientDns: (NetworkPolicyManager.DnsClientOverride) -> Unit,
    onSaveClientQos: (String, NetworkPolicyManager.QosPriority) -> Unit,
    onSaveClientVpn: (String, NetworkPolicyManager.VpnClientAction) -> Unit,
    onSaveClientTtl: (ClientTtlOverride) -> Unit,
    isApplyingTtl: Boolean,
    onSaveDeviceName: (String, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionScheme = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = selectedClient,
        modifier = modifier.fillMaxSize(),
        contentKey = { it?.mac },
        transitionSpec = {
            val spatialSpec = motionScheme.defaultSpatialSpec<IntOffset>()
            val effectsSpec = motionScheme.defaultEffectsSpec<Float>()
            val isForward = targetState != null
            val enterSlide = slideInHorizontally(animationSpec = spatialSpec) { fullWidth ->
                if (isForward) fullWidth / 2 else -fullWidth / 4
            }
            val exitSlide = slideOutHorizontally(animationSpec = spatialSpec) { fullWidth ->
                if (isForward) -fullWidth / 4 else fullWidth / 2
            }
            (enterSlide + fadeIn(animationSpec = effectsSpec)) togetherWith
                    (exitSlide + fadeOut(animationSpec = effectsSpec)) using null
        },
        label = "device_detail_transition",
    ) { client ->
        if (client != null) {
            ClientSettingsScreen(
                client = client,
                hotspotInterfaceName = hotspotInterfaceName,
                rateLimits = rateLimits,
                usedTcPreferences = usedTcPreferences,
                trafficUsage = trafficUsage,
                policyStates = policyStates,
                liveClientRates = liveClientRates,
                ttlState = ttlState,
                isReadingUsage = isReadingUsage,
                onRefreshUsage = onRefreshUsage,
                isApplyingRateLimit = isApplyingRateLimit,
                onApplyRateLimit = onApplyRateLimit,
                onRemoveRateLimit = onRemoveRateLimit,
                onSetQuota = onSetQuota,
                onRemoveQuota = onRemoveQuota,
                onResetQuotaPeriod = onResetQuotaPeriod,
                onToggleBlock = onToggleBlock,
                onSetTimedBlock = onSetTimedBlock,
                onSaveClientRules = onSaveClientRules,
                networkState = networkState,
                isApplyingNetwork = isApplyingNetwork,
                onSaveClientDns = onSaveClientDns,
                onSaveClientQos = onSaveClientQos,
                onSaveClientVpn = onSaveClientVpn,
                onSaveClientTtl = onSaveClientTtl,
                isApplyingTtl = isApplyingTtl,
                onSaveDeviceName = onSaveDeviceName,
                onBack = onCloseClient,
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            )
        } else {
            val onlineClientCount = hotspotClients.count { it.isPresenceKnown && it.isOnline }
            val offlineClientCount = hotspotClients.count { !it.isPresenceKnown || !it.isOnline }
            val refreshState = rememberPullToRefreshState()
            val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
            Column(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
            ) {
                MediumFlexibleTopAppBar(
                    title = { Text("Cihazlar") },
                    subtitle = {
                        Text(
                            if (scanDone) "$onlineClientCount cihaz bağlı · $offlineClientCount çevrimdışı"
                            else "Android hotspot istemcileri",
                        )
                    },
                    actions = {
                        IconButton(onClick = onRefreshDevices, enabled = !isRefreshing) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Cihaz listesini yenile")
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onRefreshDevices,
                    state = refreshState,
                    enabled = scrollBehavior.state.collapsedFraction == 0f,
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    indicator = {
                        PullToRefreshDefaults.LoadingIndicator(
                            state = refreshState,
                            isRefreshing = isRefreshing,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    },
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().pullToRefreshContentOffset(refreshState),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
                    ) {
                        if (!scanDone || hotspotClients.isEmpty()) {
                            item(key = "devices_empty_state") {
                                EmptyState(
                                    icon = Icons.Outlined.Devices,
                                    title = if (scanDone) "Bağlı cihaz bulunmadı" else "Önce sistem taraması yap",
                                    body = "Bu listeyi aşağı çekerek hotspot istemcilerini tara.",
                                )
                            }
                        } else {
                            val onlineClients = hotspotClients.filter { it.isPresenceKnown && it.isOnline }
                            val offlineClients = hotspotClients.filter { !it.isPresenceKnown || !it.isOnline }
                            val clientItem: @Composable (HotspotClient, Int, Int) -> Unit = { client, index, count ->
                                val mac = client.mac.lowercase()
                                val clientPolicy = policyStates[mac]
                                val clientQuota = clientPolicy?.takeIf { it.quotaBytes > 0L }
                                val clientRate = liveClientRates[mac]
                                val isManuallyBlocked = clientPolicy?.blocked == true
                                val isTimedBlocked = clientPolicy?.isTimedBlocked == true
                                val isScheduleBlocked = clientPolicy?.activeReason == "schedule_block"
                                val isQuotaThrottled = clientPolicy?.activeReason == "quota_throttle"
                                val isScheduleThrottled = clientPolicy?.activeReason == "schedule_throttle"
                                val isAlertState = isManuallyBlocked || isTimedBlocked || isScheduleBlocked || isQuotaThrottled || clientQuota?.exhausted == true
                                val statusLabel = when {
                                    !client.isPresenceKnown -> "Durum bilinmiyor"
                                    !client.isOnline -> "Çevrimdışı"
                                    isManuallyBlocked -> "Engelli"
                                    isTimedBlocked -> "Süreli engelli"
                                    isScheduleBlocked -> "Zaman engeli"
                                    isQuotaThrottled -> "Hız düşürüldü"
                                    isScheduleThrottled -> "Planlı hız"
                                    clientQuota?.exhausted == true -> when (clientQuota.quotaAction) {
                                        QuotaAction.BLOCK -> "Kota doldu"
                                        QuotaAction.THROTTLE -> "Hız düşürüldü"
                                        QuotaAction.WARN -> "Kota aşıldı"
                                    }
                                    else -> "Bağlı"
                                }
                                val statusColor = when {
                                    isAlertState -> MaterialTheme.colorScheme.error
                                    isScheduleThrottled -> MaterialTheme.colorScheme.tertiary
                                    !client.isPresenceKnown || !client.isOnline -> MaterialTheme.colorScheme.onSurfaceVariant
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                val avatarContainerColor = when {
                                    isAlertState -> MaterialTheme.colorScheme.errorContainer
                                    client.isPresenceKnown && client.isOnline -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                }
                                val avatarIconColor = when {
                                    isAlertState -> MaterialTheme.colorScheme.onErrorContainer
                                    client.isPresenceKnown && client.isOnline -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                val timedUntilText = if (isTimedBlocked) {
                                    java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date(clientPolicy.rules.blockUntilEpoch * 1000L))
                                } else null
                                val accessSummary = when {
                                    !client.isPresenceKnown -> "Bağlantı durumu yenilenemedi"
                                    !client.isOnline -> "Çevrimdışı · politika yeniden bağlanınca uygulanır"
                                    isManuallyBlocked -> "Engellendi · IPv4 trafiği kesildi"
                                    isTimedBlocked -> "Süreli engelli · $timedUntilText saatine kadar"
                                    isScheduleBlocked -> "Zaman planı nedeniyle engelli"
                                    isQuotaThrottled -> "Kota doldu · ${clientPolicy.effectiveDownMbps} Mbit/s düşürüldü"
                                    isScheduleThrottled -> "Zaman planı · ${clientPolicy.effectiveDownMbps} Mbit/s"
                                    clientQuota?.exhausted == true && clientQuota.quotaAction == QuotaAction.BLOCK -> "Kota dolduğu için durduruldu"
                                    clientQuota?.exhausted == true && clientQuota.quotaAction == QuotaAction.THROTTLE -> "Kota doldu · hız düşürüldü"
                                    clientQuota?.exhausted == true -> "Açık (kota uyarı sınırında)"
                                    else -> "İnternet erişimi açık"
                                }

                                SegmentedListItem(
                                    onClick = { onOpenClient(client) },
                                    enabled = !isApplyingRateLimit,
                                    shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
                                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                                    leadingContent = {
                                        Surface(shape = CircleShape, color = avatarContainerColor) {
                                            Icon(
                                                Icons.Outlined.Devices,
                                                contentDescription = null,
                                                modifier = Modifier.padding(10.dp).size(22.dp),
                                                tint = avatarIconColor,
                                            )
                                        }
                                    },
                                    supportingContent = {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            if (client.isPresenceKnown && !client.isOnline) {
                                                Text(
                                                    "Son görülme: ${client.lastSeenAtMillis?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) } ?: "bilinmiyor"}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (statusLabel != "Bağlı") {
                                                    Text(statusLabel, style = MaterialTheme.typography.labelMedium, color = statusColor)
                                                }
                                            }
                                            if (client.isPresenceKnown && client.isOnline) {
                                                Text(
                                                    "${client.address} · ${client.mac}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (clientRate != null) {
                                                    val isActiveFlow = clientRate.downloadBytesPerSec > 0L || clientRate.uploadBytesPerSec > 0L
                                                    Text(
                                                        "↓ ${formatSpeed(clientRate.downloadBytesPerSec)} · ↑ ${formatSpeed(clientRate.uploadBytesPerSec)}",
                                                        style = MaterialTheme.typography.labelMediumEmphasized,
                                                        color = if (isActiveFlow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            if (isManuallyBlocked || isTimedBlocked || isScheduleBlocked || isQuotaThrottled || isScheduleThrottled || clientQuota?.exhausted == true) {
                                                Text(
                                                    accessSummary,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (isManuallyBlocked || isTimedBlocked || isScheduleBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            if (clientPolicy != null && clientPolicy.applyStatus != "applied") {
                                                val applyLabel = when (clientPolicy.applyStatus) {
                                                    "syncing" -> "Kurallar uygulanıyor"
                                                    "waiting" -> "Hotspot bekleniyor"
                                                    "failed" -> "Kurallar uygulanamadı"
                                                    "disabled" -> "Politika kapalı"
                                                    else -> "Uygulama durumu bekleniyor"
                                                }
                                                Text(
                                                    clientPolicy.applyLastError?.let { "$applyLabel · $it" } ?: applyLabel,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (clientPolicy.applyStatus == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    },
                                    trailingContent = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                Icons.Outlined.ChevronRight,
                                                contentDescription = "Cihaz ayrıntılarını aç",
                                                modifier = Modifier.size(20.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    },
                                ) {
                                    Text(
                                        client.displayName ?: client.address,
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            if (onlineClients.isNotEmpty()) {
                                item(key = "online_devices_header") {
                                    DeviceSectionHeader(
                                        title = "Bağlı cihazlar",
                                        count = "${onlineClients.size} aktif",
                                    )
                                }
                                itemsIndexed(onlineClients, key = { _, it -> "online-${it.address}-${it.mac}" }) { index, client ->
                                    clientItem(client, index, onlineClients.size)
                                }
                            }

                            if (offlineClients.isNotEmpty()) {
                                item(key = "offline_devices_header") {
                                    DeviceSectionHeader(
                                        title = "Son görülen cihazlar",
                                        count = "${offlineClients.size} cihaz",
                                    )
                                }
                                itemsIndexed(offlineClients, key = { _, it -> "offline-${it.address}-${it.mac}" }) { index, client ->
                                    clientItem(client, index, offlineClients.size)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceSectionHeader(title: String, count: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
        Spacer(Modifier.weight(1f))
        Text(
            count,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ClientSettingsScreen(
    client: HotspotClient,
    hotspotInterfaceName: String?,
    rateLimits: Map<String, RateLimitConfig>,
    usedTcPreferences: Set<Int>,
    trafficUsage: Map<String, TrafficUsage>,
    policyStates: Map<String, QuotaState>,
    liveClientRates: Map<String, LiveTrafficRate>,
    ttlState: TtlState?,
    isReadingUsage: Boolean,
    onRefreshUsage: (RateLimitConfig?) -> Unit,
    isApplyingRateLimit: Boolean,
    onApplyRateLimit: (RateLimitConfig) -> Unit,
    onRemoveRateLimit: (RateLimitConfig) -> Unit,
    onSetQuota: (String, String, String, Long, Int, QuotaPeriod, QuotaAction, String?, String?, Int) -> Unit,
    onRemoveQuota: (String, String, Int) -> Unit,
    onResetQuotaPeriod: (String, String, String, Int) -> Unit,
    onToggleBlock: (HotspotClient, Boolean, Int) -> Unit,
    onSetTimedBlock: (HotspotClient, Long, Int) -> Unit,
    onSaveClientRules: (HotspotClient, ClientRules, Int) -> Unit,
    networkState: NetworkPolicyManager.NetworkState?,
    isApplyingNetwork: Boolean,
    onSaveClientDns: (NetworkPolicyManager.DnsClientOverride) -> Unit,
    onSaveClientQos: (String, NetworkPolicyManager.QosPriority) -> Unit,
    onSaveClientVpn: (String, NetworkPolicyManager.VpnClientAction) -> Unit,
    onSaveClientTtl: (ClientTtlOverride) -> Unit,
    isApplyingTtl: Boolean,
    onSaveDeviceName: (String, String?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isEditingDeviceName by remember(client.mac) { mutableStateOf(false) }
    var isConfirmingPeriodReset by remember(client.mac) { mutableStateOf(false) }
    var deviceNameDraft by remember(client.mac, client.customName, client.name) {
        mutableStateOf(client.customName ?: client.name.orEmpty())
    }
    val mac = client.mac.lowercase()
    val clientPolicy = policyStates[mac]
    val clientLimit = rateLimits[mac] ?: clientPolicy?.rateLimit
    val clientQuota = clientPolicy?.takeIf { it.quotaBytes > 0L }
    val clientTraffic = trafficUsage[mac]
    val clientRate = liveClientRates[mac]
    val clientPreference = clientLimit?.tcPreference ?: clientPolicy?.tcPreference
    ?: TcRateLimiter.allocateTcPreference(mac, usedTcPreferences - listOfNotNull(clientLimit?.tcPreference, clientPolicy?.tcPreference).toSet())
    var downloadLimit by remember(client.mac, clientLimit?.downloadMbps) {
        mutableStateOf(clientLimit?.downloadMbps?.toString() ?: "")
    }
    var uploadLimit by remember(client.mac, clientLimit?.uploadMbps) {
        mutableStateOf(clientLimit?.uploadMbps?.toString() ?: "")
    }
    var quotaAmount by remember(client.mac, clientQuota?.quotaBytes) {
        mutableStateOf(
            when {
                clientQuota == null -> "10"
                clientQuota.quotaBytes % 1_073_741_824L == 0L -> (clientQuota.quotaBytes / 1_073_741_824L).toString()
                else -> (clientQuota.quotaBytes / 1_048_576L).toString()
            },
        )
    }
    var quotaUnit by remember(client.mac, clientQuota?.quotaBytes) {
        mutableStateOf(
            if (clientQuota == null || clientQuota.quotaBytes % 1_073_741_824L == 0L) "GB" else "MB",
        )
    }
    var quotaUnitMenuOpen by remember { mutableStateOf(false) }
    var selectedPeriod by remember(client.mac, clientQuota?.quotaPeriod) {
        mutableStateOf(clientQuota?.quotaPeriod ?: QuotaPeriod.DAILY)
    }
    var selectedAction by remember(client.mac, clientQuota?.quotaAction) {
        mutableStateOf(clientQuota?.quotaAction ?: QuotaAction.BLOCK)
    }
    var quotaThrottleText by remember(client.mac, clientPolicy?.rules?.throttleMbps) {
        mutableStateOf((clientPolicy?.rules?.throttleMbps ?: 1).toString())
    }
    val parsedQuotaThrottleMbps = quotaThrottleText.toIntOrNull()?.takeIf { it in 1..1000 }
    var customStartDate by remember(client.mac, clientQuota?.customPeriodStartDate) {
        mutableStateOf(clientQuota?.customPeriodStartDate ?: LocalDate.now().toString())
    }
    var customEndDate by remember(client.mac, clientQuota?.customPeriodEndDate) {
        mutableStateOf(clientQuota?.customPeriodEndDate ?: LocalDate.now().toString())
    }
    var selectingCustomStartDate by remember { mutableStateOf(false) }
    var selectingCustomEndDate by remember { mutableStateOf(false) }
    val customStartDatePicker = rememberDatePickerState(initialSelectedDateMillis = customStartDate.toDatePickerMillis())
    val customEndDatePicker = rememberDatePickerState(initialSelectedDateMillis = customEndDate.toDatePickerMillis())
    val customDateRangeValid = runCatching {
        !LocalDate.parse(customStartDate).isAfter(LocalDate.parse(customEndDate))
    }.getOrDefault(false)
    val requestedQuotaBytes = quotaBytes(quotaAmount, quotaUnit)
    val refreshState = rememberPullToRefreshState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Column(modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        TopAppBar(
            title = { Text("Cihaz ayarları") },
            navigationIcon = {
                IconButton(onClick = onBack, enabled = !isApplyingRateLimit) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Cihaz listesine dön")
                }
            },
            actions = {
                IconButton(onClick = { onRefreshUsage(clientLimit) }, enabled = !isReadingUsage) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Kullanımı yenile")
                }
            },
            scrollBehavior = scrollBehavior,
        )
        PullToRefreshBox(
            isRefreshing = isReadingUsage,
            onRefresh = { onRefreshUsage(clientLimit) },
            state = refreshState,
            modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = refreshState,
                    isRefreshing = isReadingUsage,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .pullToRefreshContentOffset(refreshState)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Card(
                    shape = MaterialTheme.shapes.largeIncreased,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .12f)) {
                            Icon(
                                Icons.Outlined.Devices,
                                contentDescription = null,
                                modifier = Modifier.padding(12.dp).size(24.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Hotspot cihazı", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(
                                client.displayName ?: client.address,
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (client.displayName != null) {
                                Text(client.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .8f))
                            }
                            Text(client.mac, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .8f))
                            Text(
                                when {
                                    !client.isPresenceKnown -> "Bağlantı durumu bilinmiyor"
                                    !client.isOnline -> "Çevrimdışı · son görülme ${client.lastSeenAtMillis?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) } ?: "bilinmiyor"}"
                                    else -> "Şu an bağlı"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .8f),
                            )
                        }
                        IconButton(
                            onClick = {
                                deviceNameDraft = client.customName ?: client.name.orEmpty()
                                isEditingDeviceName = true
                            },
                        ) {
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = "Cihaz adını düzenle",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }

                val isManuallyBlocked = clientPolicy?.blocked == true
                val isTimedBlocked = clientPolicy?.isTimedBlocked == true
                val isBlockedAny = isManuallyBlocked || isTimedBlocked
                val timedBlockUntilText = if (isTimedBlocked) {
                    java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date(clientPolicy.rules.blockUntilEpoch * 1000L))
                } else null
                val accessEffectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
                val accessContainerColor by animateColorAsState(
                    targetValue = if (isBlockedAny) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    animationSpec = accessEffectsSpec,
                    label = "access_container_color",
                )
                val accessTitleColor by animateColorAsState(
                    targetValue = if (isBlockedAny) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                    animationSpec = accessEffectsSpec,
                    label = "access_title_color",
                )
                val accessSubtitleColor by animateColorAsState(
                    targetValue = if (isBlockedAny) MaterialTheme.colorScheme.onErrorContainer.copy(alpha = .85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = accessEffectsSpec,
                    label = "access_subtitle_color",
                )
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = accessContainerColor,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "İnternet erişimi",
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = accessTitleColor,
                                )
                                Text(
                                    when {
                                        !client.isPresenceKnown -> "Bağlantı durumu alınamadı"
                                        !client.isOnline -> "Çevrimdışı — kural yeniden bağlanınca uygulanır"
                                        isManuallyBlocked -> "Engellendi — IPv4 trafiği anında kesildi"
                                        isTimedBlocked -> "Süreli engelli — $timedBlockUntilText saatine kadar"
                                        clientPolicy?.activeReason == "schedule_block" -> "Zaman planı nedeniyle engelli"
                                        clientPolicy?.activeReason == "quota_throttle" -> "Kota doldu — ${clientPolicy.effectiveDownMbps} Mbit/s düşürüldü"
                                        clientPolicy?.activeReason == "schedule_throttle" -> "Zaman planı — ${clientPolicy.effectiveDownMbps} Mbit/s"
                                        clientQuota?.exhausted == true && clientQuota.quotaAction == QuotaAction.BLOCK -> "Kota dolduğu için erişim durduruldu"
                                        clientQuota?.exhausted == true && clientQuota.quotaAction == QuotaAction.THROTTLE -> "Kota doldu — hız düşürüldü"
                                        clientQuota?.exhausted == true -> "Açık — kota aşıldı (uyarı modu)"
                                        else -> "Açık — IPv4 trafiğine izin veriliyor"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accessSubtitleColor,
                                )
                            }
                            InternetAccessSwitch(
                                allowed = !isBlockedAny,
                                enabled = !isApplyingRateLimit && hotspotInterfaceName != null,
                                onAllowedChange = { allowed ->
                                    onToggleBlock(client, !allowed, clientPreference)
                                },
                            )
                        }
                        ExpressiveExpandable(visible = !isManuallyBlocked, verticalSpacing = 8.dp) {
                            Text(
                                "Belirli süreli engelle",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isTimedBlocked) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val nowSec = System.currentTimeMillis() / 1000L
                            val tomorrowStartSec = java.util.Calendar.getInstance().apply {
                                add(java.util.Calendar.DAY_OF_YEAR, 1)
                                set(java.util.Calendar.HOUR_OF_DAY, 0)
                                set(java.util.Calendar.MINUTE, 0)
                                set(java.util.Calendar.SECOND, 0)
                                set(java.util.Calendar.MILLISECOND, 0)
                            }.timeInMillis / 1000L
                            val timedBlockOptions = buildList {
                                add("15 dk" to nowSec + 15 * 60L)
                                add("30 dk" to nowSec + 30 * 60L)
                                add("1 saat" to nowSec + 60 * 60L)
                                add("2 saat" to nowSec + 2 * 60 * 60L)
                                add("Yarına kadar" to tomorrowStartSec)
                                if (isTimedBlocked) add("Süreli engeli kaldır" to 0L)
                            }
                            ScrollableConnectedActionButtonGroup(
                                options = timedBlockOptions,
                                label = { it.first },
                                enabled = !isApplyingRateLimit && hotspotInterfaceName != null,
                                onClick = { onSetTimedBlock(client, it.second, clientPreference) },
                            )
                        }
                    }
                }

                clientPolicy?.let { policy ->
                    val applicationLabel = when (policy.applyStatus) {
                        "applied" -> "Kurallar uygulandı"
                        "syncing" -> "Kurallar uygulanıyor"
                        "waiting" -> "Hotspot arayüzü bekleniyor"
                        "failed" -> "Kurallar uygulanamadı"
                        "disabled" -> "Politika kapalı"
                        else -> "Uygulama durumu henüz raporlanmadı"
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (policy.applyStatus == "failed") MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text("Kural durumu: $applicationLabel", style = MaterialTheme.typography.labelLarge)
                            policy.applyLastError?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                            policy.applyLastSyncAtMillis?.let { syncedAt ->
                                Text(
                                    "Son kontrol: ${java.text.DateFormat.getTimeInstance().format(java.util.Date(syncedAt))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Icon(Icons.Outlined.Speed, contentDescription = null, modifier = Modifier.padding(10.dp).size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Hız sınırı", style = MaterialTheme.typography.titleLargeEmphasized)
                            Text("İndirme ve yüklemeyi ayarla", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (clientLimit != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                if (clientLimit != null) "Etkin" else "Kapalı",
                                Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (clientLimit != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = downloadLimit,
                            onValueChange = { downloadLimit = it.filter(Char::isDigit).take(4) },
                            label = { Text("İndirme") },
                            suffix = { Text("Mbit/s") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = uploadLimit,
                            onValueChange = { uploadLimit = it.filter(Char::isDigit).take(4) },
                            label = { Text("Yükleme") },
                            suffix = { Text("Mbit/s") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text("Bir yönde 0 girerek yalnızca diğer yönü sınırla.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = {
                                if (hotspotInterfaceName != null) {
                                    onApplyRateLimit(
                                        RateLimitConfig(
                                            interfaceName = hotspotInterfaceName,
                                            address = client.address,
                                            downloadMbps = downloadLimit.toInt(),
                                            uploadMbps = uploadLimit.toInt(),
                                            macAddress = client.mac,
                                            tcPreference = clientPreference,
                                        ),
                                    )
                                }
                            },
                            enabled = !isApplyingRateLimit && hotspotInterfaceName != null &&
                                    downloadLimit.toIntOrNull()?.let { it in 0..1000 } == true &&
                                    uploadLimit.toIntOrNull()?.let { it in 0..1000 } == true &&
                                    (downloadLimit.toIntOrNull() ?: 0) + (uploadLimit.toIntOrNull() ?: 0) > 0,
                            modifier = Modifier.weight(1f),
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(if (isApplyingRateLimit) "Uygulanıyor…" else "Hızı uygula") }
                        if (clientLimit != null) {
                            TextButton(onClick = { onRemoveRateLimit(clientLimit) }, enabled = !isApplyingRateLimit) { Text("Kaldır") }
                        }
                    }
                    if (clientTraffic != null && clientLimit != null) {
                        Text(
                            "Düşen paket  ↓ ${clientTraffic.downloadDroppedPackets} · ↑ ${clientTraffic.uploadDroppedPackets}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.padding(10.dp).size(22.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Trafik kotası", style = MaterialTheme.typography.titleLargeEmphasized)
                            Text("Toplam indirme + yükleme", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (clientQuota != null) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                if (clientQuota != null) "Etkin" else "Kapalı",
                                Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (clientQuota != null) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (clientPolicy != null) {
                        val lifetimeUsed = clientPolicy.lifetimeUsedBytes
                        val periodUsed = clientPolicy.periodUsedBytes
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (clientQuota != null) {
                                    val periodDescription = if (clientQuota.quotaPeriod == QuotaPeriod.CUSTOM) {
                                        val phaseLabel = when (clientQuota.periodKey.substringAfterLast(':')) {
                                            "pending" -> "henüz başlamadı"
                                            "expired" -> "süresi doldu"
                                            else -> "aktif"
                                        }
                                        "${clientQuota.customPeriodStartDate ?: "?"} - ${clientQuota.customPeriodEndDate ?: "?"} · $phaseLabel"
                                    } else clientQuota.periodKey
                                    val periodLabel = "${clientQuota.quotaPeriod.label} kota ($periodDescription)"
                                    Text(
                                        "$periodLabel: ${formatBytes(periodUsed)} / ${formatBytes(clientQuota.quotaBytes)}${
                                            if (clientQuota.exhausted) {
                                                when (clientQuota.quotaAction) {
                                                    QuotaAction.BLOCK -> " · doldu"
                                                    QuotaAction.THROTTLE -> " · doldu (${clientQuota.rules.throttleMbps} Mbit/s)"
                                                    QuotaAction.WARN -> " · aşıldı (uyarı)"
                                                }
                                            } else ""
                                        }",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (clientQuota.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                    )
                                    val animatedClientQuotaProgress by animateFloatAsState(
                                        targetValue = (periodUsed.toDouble() / clientQuota.quotaBytes).toFloat().coerceIn(0f, 1f),
                                        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                                        label = "client_quota_progress",
                                    )
                                    LinearWavyProgressIndicator(
                                        progress = { animatedClientQuotaProgress },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = if (clientQuota.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                    )
                                    Text(
                                        "Kalan: ${formatBytes((clientQuota.quotaBytes - periodUsed).coerceAtLeast(0L))} · Eylem: ${clientQuota.quotaAction.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    "Toplam cihaz kullanımı: ${formatBytes(lifetimeUsed)}  (↓ ${formatBytes(clientPolicy.downloadedBytes)} · ↑ ${formatBytes(clientPolicy.uploadedBytes)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (clientRate != null) {
                                    Text(
                                        "Anlık hız  ↓ ${formatSpeed(clientRate.downloadBytesPerSec)} · ↑ ${formatSpeed(clientRate.uploadBytesPerSec)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (clientRate.downloadBytesPerSec > 0L || clientRate.uploadBytesPerSec > 0L) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Kota dönemi", style = MaterialTheme.typography.labelLarge)
                        ConnectedChoiceButtonGroup(
                            options = QuotaPeriod.entries,
                            selected = selectedPeriod,
                            label = { it.label },
                            onSelect = { selectedPeriod = it },
                            scrollable = true,
                        )
                    }
                    ExpressiveExpandable(visible = selectedPeriod == QuotaPeriod.CUSTOM, verticalSpacing = 8.dp) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { selectingCustomStartDate = true },
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.weight(1f),
                            ) { Text("Başlangıç\n$customStartDate") }
                            FilledTonalButton(
                                onClick = { selectingCustomEndDate = true },
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.weight(1f),
                            ) { Text("Bitiş\n$customEndDate") }
                        }
                        if (!customDateRangeValid) {
                            Text("Bitiş tarihi başlangıç tarihinden önce olamaz.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Kota dolunca eylem", style = MaterialTheme.typography.labelLarge)
                        ConnectedChoiceButtonGroup(
                            options = QuotaAction.entries,
                            selected = selectedAction,
                            label = { it.label },
                            onSelect = { selectedAction = it },
                            scrollable = true,
                        )
                        ExpressiveExpandable(visible = selectedAction == QuotaAction.THROTTLE, verticalSpacing = 8.dp) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = quotaThrottleText,
                                    onValueChange = { quotaThrottleText = it.filter(Char::isDigit).take(4) },
                                    label = { Text("Kota sonrası hız") },
                                    suffix = { Text("Mbit/s") },
                                    singleLine = true,
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                listOf(1, 2, 5).forEach { preset ->
                                    FilterChip(
                                        selected = parsedQuotaThrottleMbps == preset,
                                        onClick = { quotaThrottleText = preset.toString() },
                                        label = { Text("$preset") },
                                    )
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = quotaAmount,
                            onValueChange = { quotaAmount = it.filter(Char::isDigit).take(9) },
                            label = { Text("Kota miktarı") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        Box {
                            FilledTonalButton(onClick = { quotaUnitMenuOpen = true }, shapes = ButtonDefaults.shapes()) { Text(quotaUnit) }
                            DropdownMenu(expanded = quotaUnitMenuOpen, onDismissRequest = { quotaUnitMenuOpen = false }) {
                                listOf("MB", "GB").forEach { unit ->
                                    DropdownMenuItem(
                                        text = { Text(unit) },
                                        onClick = { quotaUnit = unit; quotaUnitMenuOpen = false },
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        "Kota yalnızca IPv4 trafiğini sayar. Günlük, haftalık ve aylık kotalar kendiliğinden yenilenir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = {
                                requestedQuotaBytes?.let { bytes ->
                                    hotspotInterfaceName?.let { iface ->
                                        onSetQuota(
                                            iface,
                                            client.address,
                                            client.mac,
                                            bytes,
                                            clientPreference,
                                            selectedPeriod,
                                            selectedAction,
                                            if (selectedPeriod == QuotaPeriod.CUSTOM) customStartDate else null,
                                            if (selectedPeriod == QuotaPeriod.CUSTOM) customEndDate else null,
                                            parsedQuotaThrottleMbps ?: 1,
                                        )
                                    }
                                }
                            },
                                enabled = !isApplyingRateLimit && hotspotInterfaceName != null && requestedQuotaBytes != null &&
                                    (selectedPeriod != QuotaPeriod.CUSTOM || customDateRangeValid) &&
                                    (selectedAction != QuotaAction.THROTTLE || parsedQuotaThrottleMbps != null),
                            modifier = Modifier.weight(1f),
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(if (isApplyingRateLimit) "Kaydediliyor…" else "Kotayı kaydet") }
                        if (clientQuota != null) {
                            TextButton(onClick = { isConfirmingPeriodReset = true }, enabled = !isApplyingRateLimit && hotspotInterfaceName != null) {
                                Text("Sıfırla")
                            }
                            TextButton(onClick = { onRemoveQuota(client.mac, client.address, clientPreference) }, enabled = !isApplyingRateLimit) { Text("Kaldır") }
                        }
                    }
                }

                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ClientScheduleSection(
                    client = client,
                    currentRules = clientPolicy?.rules ?: ClientRules(),
                    isApplying = isApplyingRateLimit,
                    enabled = hotspotInterfaceName != null,
                    onSave = { updatedRules -> onSaveClientRules(client, updatedRules, clientPreference) },
                )

                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ClientDnsSection(
                    client = client,
                    currentOverride = networkState?.dns?.clientOverride(mac) ?: NetworkPolicyManager.DnsClientOverride(mac),
                    defaultDnsEnabled = networkState?.dns?.enabled == true,
                    defaultDnsServer = networkState?.dns?.server.orEmpty(),
                    isApplying = isApplyingNetwork,
                    onSave = onSaveClientDns,
                )

                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ClientQosSection(
                    mac = mac,
                    currentPriority = networkState?.qos?.clientPriority(mac) ?: NetworkPolicyManager.QosPriority.NORMAL,
                    isApplying = isApplyingNetwork,
                    onSave = onSaveClientQos,
                )

                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ClientVpnSection(
                    mac = mac,
                    currentAction = networkState?.vpn?.clientAction(mac) ?: NetworkPolicyManager.VpnClientAction.INHERIT,
                    isApplying = isApplyingNetwork,
                    onSave = onSaveClientVpn,
                )

                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                val currentTtlOverride = ttlState?.clientOverrides?.get(mac) ?: ClientTtlOverride(mac)
                val ttlCaps = ttlState?.capabilities
                var v4TtlMode by remember(mac, currentTtlOverride.ipv4Mode) { mutableStateOf(currentTtlOverride.ipv4Mode) }
                var v4TtlText by remember(mac, currentTtlOverride.ipv4Ttl) { mutableStateOf(currentTtlOverride.ipv4Ttl.toString()) }
                var v6HlMode by remember(mac, currentTtlOverride.ipv6Mode) { mutableStateOf(currentTtlOverride.ipv6Mode) }
                var v6HlText by remember(mac, currentTtlOverride.ipv6HopLimit) { mutableStateOf(currentTtlOverride.ipv6HopLimit.toString()) }
                val parsedClientV4Ttl = v4TtlText.toIntOrNull()?.takeIf { it in 1..255 }
                val parsedClientV6Hl = v6HlText.toIntOrNull()?.takeIf { it in 1..255 }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Icon(Icons.Outlined.Router, contentDescription = null, modifier = Modifier.padding(10.dp).size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Cihaz TTL & Hop-Limit", style = MaterialTheme.typography.titleLargeEmphasized)
                            Text(
                                if (!currentTtlOverride.isDefault) "Bu cihaza özel kural etkin"
                                else if (ttlState?.ipv4Active == true || ttlState?.ipv6Active == true) "Genel hotspot TTL kuralı uygulanıyor"
                                else "Genel ayar ile yönetiliyor (kapalı)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (!currentTtlOverride.isDefault) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                if (!currentTtlOverride.isDefault) "Özel" else "Genel",
                                Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (!currentTtlOverride.isDefault) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text("IPv4 TTL (${ttlCaps?.ipv4Backend?.label ?: "Kontrol ediliyor"})", style = MaterialTheme.typography.labelLarge)
                    ConnectedChoiceButtonGroup(
                        options = ClientTtlMode.entries,
                        selected = v4TtlMode,
                        label = { it.label },
                        enabled = { mode -> !isApplyingTtl && (mode == ClientTtlMode.INHERIT || ttlCaps?.ipv4Supported == true) },
                        onSelect = { v4TtlMode = it },
                    )
                    ExpressiveExpandable(visible = v4TtlMode == ClientTtlMode.CUSTOM, verticalSpacing = 8.dp) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(64 to "64", 65 to "65 (+1)", 128 to "128").forEach { (preset, label) ->
                                FilterChip(
                                    selected = parsedClientV4Ttl == preset,
                                    onClick = { v4TtlText = preset.toString() },
                                    label = { Text(label) },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = v4TtlText,
                            onValueChange = { v4TtlText = it.filter(Char::isDigit).take(3) },
                            label = { Text("Özel IPv4 TTL (1–255)") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Text("IPv6 Hop-Limit (${ttlCaps?.ipv6Backend?.label ?: "Kontrol ediliyor"})", style = MaterialTheme.typography.labelLarge)
                    ConnectedChoiceButtonGroup(
                        options = ClientTtlMode.entries,
                        selected = v6HlMode,
                        label = { it.label },
                        enabled = { mode -> !isApplyingTtl && (mode == ClientTtlMode.INHERIT || ttlCaps?.ipv6Supported == true) },
                        onSelect = { v6HlMode = it },
                    )
                    ExpressiveExpandable(visible = v6HlMode == ClientTtlMode.CUSTOM, verticalSpacing = 8.dp) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(64 to "64", 65 to "65 (+1)", 128 to "128").forEach { (preset, label) ->
                                FilterChip(
                                    selected = parsedClientV6Hl == preset,
                                    onClick = { v6HlText = preset.toString() },
                                    label = { Text(label) },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = v6HlText,
                            onValueChange = { v6HlText = it.filter(Char::isDigit).take(3) },
                            label = { Text("Özel IPv6 Hop-Limit (1–255)") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = {
                                onSaveClientTtl(
                                    ClientTtlOverride(
                                        macAddress = mac,
                                        ipv4Mode = v4TtlMode,
                                        ipv4Ttl = parsedClientV4Ttl ?: currentTtlOverride.ipv4Ttl,
                                        ipv6Mode = v6HlMode,
                                        ipv6HopLimit = parsedClientV6Hl ?: currentTtlOverride.ipv6HopLimit,
                                    ),
                                )
                            },
                            enabled = !isApplyingTtl && hotspotInterfaceName != null &&
                                    (v4TtlMode != ClientTtlMode.CUSTOM || parsedClientV4Ttl != null) &&
                                    (v6HlMode != ClientTtlMode.CUSTOM || parsedClientV6Hl != null),
                            modifier = Modifier.weight(1f),
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(if (isApplyingTtl) "Kaydediliyor…" else "Cihaz TTL'ini kaydet") }
                        if (!currentTtlOverride.isDefault) {
                            TextButton(
                                onClick = {
                                    v4TtlMode = ClientTtlMode.INHERIT
                                    v6HlMode = ClientTtlMode.INHERIT
                                    onSaveClientTtl(ClientTtlOverride(mac))
                                },
                                enabled = !isApplyingTtl,
                            ) { Text("Genel'e dön") }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (isConfirmingPeriodReset && hotspotInterfaceName != null) {
        AlertDialog(
            onDismissRequest = { isConfirmingPeriodReset = false },
            title = { Text("Dönem kotasını sıfırla") },
            text = {
                Text(
                    "Bu cihazın mevcut dönem kota sayacı sıfırlanacak ve varsa kota engeli kaldırılacak. Toplam cihaz kullanımı korunur.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isConfirmingPeriodReset = false
                        onResetQuotaPeriod(hotspotInterfaceName, client.address, client.mac, clientPreference)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text("Sıfırla") }
            },
            dismissButton = {
                TextButton(onClick = { isConfirmingPeriodReset = false }) { Text("İptal") }
            },
        )
    }
    if (selectingCustomStartDate) {
        DatePickerDialog(
            onDismissRequest = { selectingCustomStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        customStartDatePicker.selectedDateMillis?.let { customStartDate = it.toIsoDateString() }
                        selectingCustomStartDate = false
                    },
                ) { Text("Seç") }
            },
            dismissButton = {
                TextButton(onClick = { selectingCustomStartDate = false }) { Text("İptal") }
            },
        ) { DatePicker(state = customStartDatePicker) }
    }
    if (selectingCustomEndDate) {
        DatePickerDialog(
            onDismissRequest = { selectingCustomEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        customEndDatePicker.selectedDateMillis?.let { customEndDate = it.toIsoDateString() }
                        selectingCustomEndDate = false
                    },
                ) { Text("Seç") }
            },
            dismissButton = {
                TextButton(onClick = { selectingCustomEndDate = false }) { Text("İptal") }
            },
        ) { DatePicker(state = customEndDatePicker) }
    }
    if (isEditingDeviceName) {
        AlertDialog(
            onDismissRequest = { isEditingDeviceName = false },
            title = { Text("Cihaz adını düzenle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bu ad yalnızca bu telefonda saklanır ve cihaza bağlı kalır.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = deviceNameDraft,
                        onValueChange = { deviceNameDraft = it.take(40) },
                        label = { Text("Cihaz adı") },
                        supportingText = { Text("En fazla 40 karakter") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (client.customName != null) {
                        TextButton(
                            onClick = {
                                onSaveDeviceName(client.mac, null)
                                deviceNameDraft = client.name.orEmpty()
                                isEditingDeviceName = false
                            },
                        ) { Text("Otomatik ada dön") }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveDeviceName(client.mac, deviceNameDraft.trim())
                        isEditingDeviceName = false
                    },
                    enabled = deviceNameDraft.trim().isNotEmpty(),
                ) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { isEditingDeviceName = false }) { Text("İptal") }
            },
        )
    }
}

private fun String.toDatePickerMillis(): Long? = runCatching {
    LocalDate.parse(this).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}.getOrNull()

private fun Long.toIsoDateString(): String =
    java.time.Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate().toString()



@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SystemScreen(
    result: RootScanResult?,
    isScanning: Boolean,
    ttlState: TtlState?,
    isApplyingTtl: Boolean,
    webPanelStatus: WebPanelStatus,
    webPasswordConfigured: Boolean,
    onSaveWebPassword: (String) -> Boolean,
    onToggleWebPanel: (Boolean, Int) -> Unit,
    onCopyWebUrl: (String) -> Unit,
    onApplyTtl: (Boolean, Int, Boolean, Int) -> Unit,
    hiddenClientsBlocked: Boolean,
    onToggleHiddenClientsBlock: (Boolean) -> Unit,
    globalPolicy: GlobalPolicyManager.State?,
    isApplyingGlobalPolicy: Boolean,
    onSaveGlobalPolicy: (Long, QuotaPeriod, QuotaAction, String?, String?, Boolean, Int, Int, Int) -> Unit,
    usageHistory: UsageHistory.Snapshot,
    clientStates: Map<String, QuotaState>,
    deviceNames: Map<String, String>,
    onExportUsageCsv: () -> Unit,
    onBackupExport: (Boolean) -> Unit,
    onBackupRestore: () -> Unit,
    isBackupBusy: Boolean,
    networkState: NetworkPolicyManager.NetworkState?,
    isApplyingNetwork: Boolean,
    hotspotInfo: HotspotConfigManager.HotspotInfo?,
    isTestingDns: Boolean,
    onSaveNetworkPolicy: (NetworkPolicyManager.DnsPolicy, NetworkPolicyManager.FirewallPolicy, NetworkPolicyManager.QosPolicy, NetworkPolicyManager.VpnPolicy, NetworkPolicyManager.WanPolicy) -> Unit,
    onSavePortForwards: (List<NetworkPolicyManager.PortForwardRule>) -> Unit,
    onSaveStaticRoutes: (List<NetworkPolicyManager.StaticRouteRule>) -> Unit,
    onTestDns: (String) -> Unit,
    onOpenHotspotSettings: () -> Unit,
    coreModule: CoreModuleStatus?,
    isRestartingCore: Boolean,
    onRestartCore: () -> Unit,
    onScan: () -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    var selectedDiagnosticsOpen by remember { mutableStateOf(false) }
    val motionScheme = MaterialTheme.motionScheme

    BackHandler(enabled = selectedDiagnosticsOpen) { selectedDiagnosticsOpen = false }

    AnimatedContent(
        targetState = selectedDiagnosticsOpen,
        modifier = modifier.fillMaxSize(),
        contentKey = { it },
        transitionSpec = {
            val spatialSpec = motionScheme.defaultSpatialSpec<IntOffset>()
            val effectsSpec = motionScheme.defaultEffectsSpec<Float>()
            val isForward = targetState
            val enterSlide = slideInHorizontally(animationSpec = spatialSpec) { fullWidth ->
                if (isForward) fullWidth / 2 else -fullWidth / 4
            }
            val exitSlide = slideOutHorizontally(animationSpec = spatialSpec) { fullWidth ->
                if (isForward) -fullWidth / 4 else fullWidth / 2
            }
            (enterSlide + fadeIn(animationSpec = effectsSpec)) togetherWith
                    (exitSlide + fadeOut(animationSpec = effectsSpec)) using null
        },
        label = "system_diagnostics_transition",
    ) { isOpen ->
        if (isOpen) {
            SystemDiagnosticsScreen(
                result = result,
                isScanning = isScanning,
                ttlState = ttlState,
                onScan = onScan,
                onBack = { selectedDiagnosticsOpen = false },
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            )
        } else {
            SystemMainContent(
                ttlState = ttlState,
                isApplyingTtl = isApplyingTtl,
                webPanelStatus = webPanelStatus,
                webPasswordConfigured = webPasswordConfigured,
                onSaveWebPassword = onSaveWebPassword,
                onToggleWebPanel = onToggleWebPanel,
                onCopyWebUrl = onCopyWebUrl,
                onApplyTtl = onApplyTtl,
                hiddenClientsBlocked = hiddenClientsBlocked,
                onToggleHiddenClientsBlock = onToggleHiddenClientsBlock,
                globalPolicy = globalPolicy,
                isApplyingGlobalPolicy = isApplyingGlobalPolicy,
                onSaveGlobalPolicy = onSaveGlobalPolicy,
                usageHistory = usageHistory,
                clientStates = clientStates,
                deviceNames = deviceNames,
                onExportUsageCsv = onExportUsageCsv,
                onBackupExport = onBackupExport,
                onBackupRestore = onBackupRestore,
                isBackupBusy = isBackupBusy,
                networkState = networkState,
                isApplyingNetwork = isApplyingNetwork,
                hotspotInfo = hotspotInfo,
                isTestingDns = isTestingDns,
                onSaveNetworkPolicy = onSaveNetworkPolicy,
                onSavePortForwards = onSavePortForwards,
                onSaveStaticRoutes = onSaveStaticRoutes,
                onTestDns = onTestDns,
                onOpenHotspotSettings = onOpenHotspotSettings,
                coreModule = coreModule,
                isRestartingCore = isRestartingCore,
                onRestartCore = onRestartCore,
                onOpenDiagnostics = { selectedDiagnosticsOpen = true },
                scrollState = scrollState,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SystemMainContent(
    ttlState: TtlState?,
    isApplyingTtl: Boolean,
    webPanelStatus: WebPanelStatus,
    webPasswordConfigured: Boolean,
    onSaveWebPassword: (String) -> Boolean,
    onToggleWebPanel: (Boolean, Int) -> Unit,
    onCopyWebUrl: (String) -> Unit,
    onApplyTtl: (Boolean, Int, Boolean, Int) -> Unit,
    onOpenDiagnostics: () -> Unit,
    hiddenClientsBlocked: Boolean,
    onToggleHiddenClientsBlock: (Boolean) -> Unit,
    globalPolicy: GlobalPolicyManager.State?,
    isApplyingGlobalPolicy: Boolean,
    onSaveGlobalPolicy: (Long, QuotaPeriod, QuotaAction, String?, String?, Boolean, Int, Int, Int) -> Unit,
    usageHistory: UsageHistory.Snapshot,
    clientStates: Map<String, QuotaState>,
    deviceNames: Map<String, String>,
    onExportUsageCsv: () -> Unit,
    onBackupExport: (Boolean) -> Unit,
    onBackupRestore: () -> Unit,
    isBackupBusy: Boolean,
    networkState: NetworkPolicyManager.NetworkState?,
    isApplyingNetwork: Boolean,
    hotspotInfo: HotspotConfigManager.HotspotInfo?,
    isTestingDns: Boolean,
    onSaveNetworkPolicy: (NetworkPolicyManager.DnsPolicy, NetworkPolicyManager.FirewallPolicy, NetworkPolicyManager.QosPolicy, NetworkPolicyManager.VpnPolicy, NetworkPolicyManager.WanPolicy) -> Unit,
    onSavePortForwards: (List<NetworkPolicyManager.PortForwardRule>) -> Unit,
    onSaveStaticRoutes: (List<NetworkPolicyManager.StaticRouteRule>) -> Unit,
    onTestDns: (String) -> Unit,
    onOpenHotspotSettings: () -> Unit,
    coreModule: CoreModuleStatus?,
    isRestartingCore: Boolean,
    onRestartCore: () -> Unit,
    scrollState: ScrollState,
) {
    val context = LocalContext.current
    var webAutoStart by remember { mutableStateOf(WebPanelAuth.isAutoStartEnabled(context)) }
    var webPortDraft by remember(webPanelStatus.port) { mutableStateOf(webPanelStatus.port.toString()) }
    val parsedWebPort = webPortDraft.toIntOrNull()?.takeIf { it in 1024..65535 }
    val caps = ttlState?.capabilities
    var ipv4EnabledDraft by remember(ttlState?.ipv4Enabled, caps?.ipv4Supported) {
        mutableStateOf(ttlState?.ipv4Enabled == true && caps?.ipv4Supported == true)
    }
    var ipv4TtlText by remember(ttlState?.ipv4Ttl) {
        mutableStateOf((ttlState?.ipv4Ttl ?: 65).toString())
    }
    var ipv6EnabledDraft by remember(ttlState?.ipv6Enabled, caps?.ipv6Supported) {
        mutableStateOf(ttlState?.ipv6Enabled == true && caps?.ipv6Supported == true)
    }
    var ipv6HlText by remember(ttlState?.ipv6HopLimit) {
        mutableStateOf((ttlState?.ipv6HopLimit ?: 65).toString())
    }
    val parsedV4Ttl = ipv4TtlText.toIntOrNull()?.takeIf { it in 1..255 }
    val parsedV6Hl = ipv6HlText.toIntOrNull()?.takeIf { it in 1..255 }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        MediumFlexibleTopAppBar(
            title = { Text("Sistem ayarları") },
            subtitle = { Text("Web panel, kota, ağ, güvenlik ve yedekleme") },
            scrollBehavior = scrollBehavior,
        )
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(12.dp))

            SectionLabel("Yerel Web Yönetim Paneli")
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (webPanelStatus.running) "Web paneli çalışıyor" else "Web paneli kapalı",
                            style = MaterialTheme.typography.titleMediumEmphasized,
                        )
                        Text(
                            if (webPanelStatus.running && webPanelStatus.url != null) {
                                "${webPanelStatus.url} · Yalnızca hotspot LAN"
                            } else {
                                "Hotspot'a bağlı cihazlardan tarayıcıyla yönetim."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (webPanelStatus.running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = webPanelStatus.running,
                        onCheckedChange = { wantRunning ->
                            onToggleWebPanel(wantRunning, parsedWebPort ?: WebPanelAuth.DEFAULT_PORT)
                        },
                        enabled = webPanelStatus.running || (webPasswordConfigured && parsedWebPort != null),
                    )
                }

                ExpressiveExpandable(visible = webPanelStatus.running && webPanelStatus.url != null, verticalSpacing = 0.dp) {
                    webPanelStatus.url?.let { panelUrl ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalButton(
                                onClick = { onCopyWebUrl(panelUrl) },
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.weight(1f),
                            ) { Text("Adresi kopyala") }
                            TextButton(onClick = { onToggleWebPanel(false, webPanelStatus.port) }) {
                                Text("Durdur")
                            }
                        }
                    }
                }

                webPanelStatus.error?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                OutlinedTextField(
                    value = webPortDraft,
                    onValueChange = { webPortDraft = it.filter(Char::isDigit).take(5) },
                    label = { Text("Port") },
                    singleLine = true,
                    enabled = !webPanelStatus.running,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Açılışta otomatik başlat", style = MaterialTheme.typography.titleMediumEmphasized)
                        Text(
                            if (webPasswordConfigured) "Uygulamayı açtığında, hotspot hazır olunca başlar."
                            else "Önce yönetici parolası oluştur.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = webAutoStart,
                        onCheckedChange = {
                            webAutoStart = it
                            WebPanelAuth.setAutoStartEnabled(context, it)
                        },
                        enabled = webPasswordConfigured,
                    )
                }

                WebPasswordSection(
                    configured = webPasswordConfigured,
                    onSave = onSaveWebPassword,
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        SectionLabel("Genel Hotspot TTL ve Hop-Limit")
        Card(
            shape = MaterialTheme.shapes.largeIncreased,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Tüm hotspot istemcilerine uygulanır. Cihaz bazında ayarı Cihazlar ekranından yapabilirsin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val v4Supported = caps?.ipv4Supported == true
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("IPv4 TTL değiştirme", style = MaterialTheme.typography.titleMediumEmphasized)
                        Text(
                            when {
                                caps == null -> "Root taraması bekleniyor"
                                !v4Supported -> caps.ipv4Reason
                                ttlState?.ipv4Active == true -> "${caps.ipv4Backend.label} ile etkin (TTL = ${ttlState.ipv4Ttl})"
                                else -> "${caps.ipv4Reason} · Kapalı"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (v4Supported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                    Switch(
                        checked = ipv4EnabledDraft,
                        onCheckedChange = { ipv4EnabledDraft = it },
                        enabled = v4Supported && !isApplyingTtl,
                    )
                }
                ExpressiveExpandable(visible = v4Supported && ipv4EnabledDraft, verticalSpacing = 8.dp) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(64 to "64 (Varsayılan)", 65 to "65 (+1 Hop)", 128 to "128").forEach { (preset, label) ->
                            FilterChip(
                                selected = parsedV4Ttl == preset,
                                onClick = { ipv4TtlText = preset.toString() },
                                label = { Text(label) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = ipv4TtlText,
                        onValueChange = { ipv4TtlText = it.filter(Char::isDigit).take(3) },
                        label = { Text("IPv4 TTL değeri (1–255)") },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                val v6Supported = caps?.ipv6Supported == true
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("IPv6 Hop-Limit değiştirme", style = MaterialTheme.typography.titleMediumEmphasized)
                        Text(
                            when {
                                caps == null -> "Root taraması bekleniyor"
                                !v6Supported -> caps.ipv6Reason
                                ttlState?.ipv6Active == true -> "${caps.ipv6Backend.label} ile etkin (Hop-Limit = ${ttlState.ipv6HopLimit})"
                                else -> "${caps.ipv6Reason} · Kapalı"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (v6Supported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                    Switch(
                        checked = ipv6EnabledDraft,
                        onCheckedChange = { ipv6EnabledDraft = it },
                        enabled = v6Supported && !isApplyingTtl,
                    )
                }
                ExpressiveExpandable(visible = v6Supported && ipv6EnabledDraft, verticalSpacing = 8.dp) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(64 to "64 (Varsayılan)", 65 to "65 (+1 Hop)", 128 to "128").forEach { (preset, label) ->
                            FilterChip(
                                selected = parsedV6Hl == preset,
                                onClick = { ipv6HlText = preset.toString() },
                                label = { Text(label) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = ipv6HlText,
                        onValueChange = { ipv6HlText = it.filter(Char::isDigit).take(3) },
                        label = { Text("IPv6 Hop-Limit değeri (1–255)") },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                val overrideCount = ttlState?.clientOverrides?.size ?: 0
                if (overrideCount > 0) {
                    Text(
                        "$overrideCount cihaz için özel TTL/Hop-Limit kuralı tanımlı (Cihazlar sekmesinden düzenlenebilir).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }

                ttlState?.lastError?.let { errorMsg ->
                    Text(errorMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                if (v4Supported || v6Supported) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = {
                                onApplyTtl(
                                    ipv4EnabledDraft && v4Supported,
                                    parsedV4Ttl ?: 65,
                                    ipv6EnabledDraft && v6Supported,
                                    parsedV6Hl ?: 65,
                                )
                            },
                            enabled = !isApplyingTtl &&
                                    (!ipv4EnabledDraft || parsedV4Ttl != null) &&
                                    (!ipv6EnabledDraft || parsedV6Hl != null),
                            modifier = Modifier.weight(1f),
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(if (isApplyingTtl) "Uygulanıyor…" else "Genel TTL uygula") }
                        if (ttlState?.ipv4Active == true || ttlState?.ipv6Active == true) {
                            TextButton(
                                onClick = {
                                    ipv4EnabledDraft = false
                                    ipv6EnabledDraft = false
                                    onApplyTtl(false, parsedV4Ttl ?: 65, false, parsedV6Hl ?: 65)
                                },
                                enabled = !isApplyingTtl,
                            ) { Text("Kapat") }
                        }
                    }
                }
            }
        }
        SectionLabel("Ortak hotspot kotası ve kullanım")
        GlobalQuotaSection(
            globalPolicy = globalPolicy,
            isApplying = isApplyingGlobalPolicy,
            clientStates = clientStates,
            deviceNames = deviceNames,
            usageHistory = usageHistory,
            onSave = onSaveGlobalPolicy,
            onExportCsv = onExportUsageCsv,
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("Bilinmeyen cihazlar")
        Card(
            shape = MaterialTheme.shapes.largeIncreased,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Yeni cihazları otomatik engelle", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Ağa ilk kez bağlanan cihazlar pocketd tarafından arka planda (uygulama kapalıyken de) algılanır. Bu anahtar açıksa yeni MAC otomatik engellenir; engeli Cihazlar sekmesinden kaldırabilirsin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = hiddenClientsBlocked, onCheckedChange = onToggleHiddenClientsBlock)
            }
        }
        Spacer(Modifier.height(18.dp))
        SectionLabel("Hotspot ağ ayarları")
        HotspotConfigSection(hotspotInfo = hotspotInfo, onOpenSettings = onOpenHotspotSettings)
        Spacer(Modifier.height(18.dp))
        SectionLabel("WAN internet kaynağı")
        WanPolicySection(
            networkState = networkState,
            isApplying = isApplyingNetwork,
            onSave = { updatedWan ->
                onSaveNetworkPolicy(
                    networkState?.dns ?: NetworkPolicyManager.DnsPolicy(),
                    networkState?.firewall ?: NetworkPolicyManager.FirewallPolicy(),
                    networkState?.qos ?: NetworkPolicyManager.QosPolicy(),
                    networkState?.vpn ?: NetworkPolicyManager.VpnPolicy(),
                    updatedWan,
                )
            },
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("DNS politikası")
        DnsPolicySection(
            networkState = networkState,
            isApplying = isApplyingNetwork,
            isTesting = isTestingDns,
            onSave = { updatedDns ->
                onSaveNetworkPolicy(
                    updatedDns,
                    networkState?.firewall ?: NetworkPolicyManager.FirewallPolicy(),
                    networkState?.qos ?: NetworkPolicyManager.QosPolicy(),
                    networkState?.vpn ?: NetworkPolicyManager.VpnPolicy(),
                    networkState?.wan ?: NetworkPolicyManager.WanPolicy(),
                )
            },
            onTest = onTestDns,
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("QoS ve öncelik profilleri")
        QosPolicySection(
            networkState = networkState,
            isApplying = isApplyingNetwork,
            onSave = { updatedQos ->
                onSaveNetworkPolicy(
                    networkState?.dns ?: NetworkPolicyManager.DnsPolicy(),
                    networkState?.firewall ?: NetworkPolicyManager.FirewallPolicy(),
                    updatedQos,
                    networkState?.vpn ?: NetworkPolicyManager.VpnPolicy(),
                    networkState?.wan ?: NetworkPolicyManager.WanPolicy(),
                )
            },
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("VPN tünel yönlendirme")
        VpnPolicySection(
            networkState = networkState,
            isApplying = isApplyingNetwork,
            onSave = { updatedVpn ->
                onSaveNetworkPolicy(
                    networkState?.dns ?: NetworkPolicyManager.DnsPolicy(),
                    networkState?.firewall ?: NetworkPolicyManager.FirewallPolicy(),
                    networkState?.qos ?: NetworkPolicyManager.QosPolicy(),
                    updatedVpn,
                    networkState?.wan ?: NetworkPolicyManager.WanPolicy(),
                )
            },
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("LAN izolasyonu ve güvenlik duvarı")
        FirewallPolicySection(
            networkState = networkState,
            isApplying = isApplyingNetwork,
            onSave = { updatedFirewall ->
                onSaveNetworkPolicy(
                    networkState?.dns ?: NetworkPolicyManager.DnsPolicy(),
                    updatedFirewall,
                    networkState?.qos ?: NetworkPolicyManager.QosPolicy(),
                    networkState?.vpn ?: NetworkPolicyManager.VpnPolicy(),
                    networkState?.wan ?: NetworkPolicyManager.WanPolicy(),
                )
            },
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("Port yönlendirme (DNAT)")
        PortForwardSection(
            networkState = networkState,
            knownMacs = deviceNames.ifEmpty { clientStates.mapNotNull { it.value.macAddress?.let { m -> m to m } }.toMap() },
            isApplying = isApplyingNetwork,
            onSave = onSavePortForwards,
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("Statik rotalar")
        StaticRoutesSection(
            networkState = networkState,
            isApplying = isApplyingNetwork,
            onSave = onSaveStaticRoutes,
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("Aktif DHCP kiraları")
        DhcpLeasesSection(leases = networkState?.status?.dhcpLeases.orEmpty())
        Spacer(Modifier.height(18.dp))
        SectionLabel("Ayar yedekleme")
        BackupSection(isBusy = isBackupBusy, onExport = onBackupExport, onRestore = onBackupRestore)
        Spacer(Modifier.height(18.dp))
        SectionLabel("Core modül ve servis")
        CoreModuleSection(
            coreModule = coreModule,
            isRestarting = isRestartingCore,
            onRestart = onRestartCore,
        )
        Spacer(Modifier.height(18.dp))

        Card(
            onClick = onOpenDiagnostics,
            shape = MaterialTheme.shapes.largeIncreased,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Icon(Icons.AutoMirrored.Outlined.FactCheck, null, Modifier.padding(10.dp).size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text("Sistem tanılama", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text("Ağ araçları, arayüzler ve komşu tablosu", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun WebPasswordSection(
    configured: Boolean,
    onSave: (String) -> Boolean,
) {
    var draft by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val expanded = !configured || editing
    val valid = draft.length >= 6

    fun reset() {
        draft = ""
        visible = false
        editing = false
    }

    fun save() {
        if (valid && onSave(draft)) reset()
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(
                        Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.padding(12.dp).size(24.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text("Yönetici parolası", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        if (configured) "Ayarlandı" else "Web paneli için gerekli",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (configured) {
                    FilledTonalButton(onClick = { if (editing) reset() else editing = true }, shapes = ButtonDefaults.shapes()) {
                        Text(if (editing) "Vazgeç" else "Değiştir")
                    }
                }
            }

            val motionScheme = MaterialTheme.motionScheme
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = motionScheme.defaultSpatialSpec()) + fadeIn(animationSpec = motionScheme.defaultEffectsSpec()),
                exit = shrinkVertically(animationSpec = motionScheme.fastSpatialSpec()) + fadeOut(animationSpec = motionScheme.fastEffectsSpec()),
            ) {
                Column(
                    modifier = Modifier.padding(top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(128) },
                        label = { Text(if (configured) "Yeni parola" else "Parola") },
                        supportingText = {
                            Text(
                                if (configured) "En az 6 karakter. Açık web oturumları kapatılır."
                                else "En az 6 karakter",
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = { visible = !visible }) {
                                Icon(
                                    if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (visible) "Parolayı gizle" else "Parolayı göster",
                                )
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        visualTransformation = if (visible) androidx.compose.ui.text.input.VisualTransformation.None
                        else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { save() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { save() },
                        enabled = valid,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (configured) "Parolayı güncelle" else "Parolayı kaydet",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SystemDiagnosticsScreen(
    result: RootScanResult?,
    isScanning: Boolean,
    ttlState: TtlState?,
    onScan: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Column(modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        TopAppBar(
            title = { Text("Sistem tanılama") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri dön")
                }
            },
            scrollBehavior = scrollBehavior,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Cihazda bulunan root ve ağ yetenekleri", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onScan, enabled = !isScanning, shapes = ButtonDefaults.shapes()) {
                Icon(Icons.Outlined.Refresh, null)
                Spacer(Modifier.width(8.dp))
                Text(if (isScanning) "Taranıyor…" else "Taramayı çalıştır")
            }

            if (result == null) {
                EmptyState(Icons.AutoMirrored.Outlined.FactCheck, "Henüz tanılama yok", "Tarama henüz yapılmadı.")
            } else {
                Card(
                    shape = MaterialTheme.shapes.largeIncreased,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("Ağ araçları")
                        listOf("ip", "tc", "nft", "iptables", "ip6tables").forEach { name ->
                            val status = result.tools[name] ?: "Bilinmiyor"
                            ToolRow(name, status)
                        }
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.largeIncreased,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("Ağ arayüzleri")
                        if (result.interfaces.isEmpty()) {
                            Text("Arayüz bilgisi alınamadı.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            result.interfaces.forEach { info ->
                                ToolRow(info.name, info.addresses.joinToString().ifBlank { "IP adresi yok" })
                            }
                        }
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.largeIncreased,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("Komşu tablosu")
                        Text(
                            "${result.neighbors.size} IPv4 kaydı. Hepsi hotspot istemcisi olmayabilir.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        result.neighbors.forEach { neighbor ->
                            ToolRow(neighbor.address, "${neighbor.mac ?: "MAC yok"} · ${neighbor.interfaceName ?: "?"} · ${neighbor.state}")
                        }
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.largeIncreased,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("Hotspot istemcileri")
                        val onlineCount = result.hotspotClients.count { it.isPresenceKnown && it.isOnline }
                        val offlineCount = result.hotspotClients.count { it.isPresenceKnown && !it.isOnline }
                        val unknownCount = result.hotspotClients.count { !it.isPresenceKnown }
                        Text(
                            when {
                                onlineCount > 0 -> "$onlineCount bağlı istemci doğrulandı; $offlineCount bilinen cihaz çevrimdışı."
                                offlineCount > 0 -> "Şu an bağlı cihaz yok; $offlineCount bilinen cihaz çevrimdışı."
                                unknownCount > 0 -> "Bağlantı durumu alınamadı; $unknownCount cihazın son kaydı gösteriliyor."
                                else -> "Android tethering servisinden istemci bilgisi alınamadı."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                FilledTonalButton(
                    onClick = { copyReport(context, result, ttlState) },
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.FactCheck, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Tanı özetini kopyala")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}



@Composable
private fun ToolRow(name: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Outlined.Speed,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 2.dp).size(19.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = MaterialTheme.typography.labelLargeEmphasized)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SectionLabel(label: String) {
    Text(label, style = MaterialTheme.typography.titleMediumEmphasized)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun EmptyState(icon: ImageVector, title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(icon, null, Modifier.padding(18.dp).size(30.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleLargeEmphasized)
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun copyReport(context: Context, result: RootScanResult, ttlState: TtlState?) {
    val report = buildString {
        appendLine("Pocket Router v${context.packageManager.getPackageInfo(context.packageName, 0).versionName} tanı özeti (${result.scannedAt})")
        appendLine("Root: ${if (result.rootGranted) "verildi" else "yok"}")
        appendLine("Araçlar: ${result.tools.entries.joinToString { "${it.key}=${it.value}" }}")
        appendLine("Arayüzler: ${result.interfaces.joinToString { "${it.name}(${it.addresses.joinToString()})" }}")
        appendLine("Hotspot arayüzü: ${result.hotspotInterfaceName ?: "bilinmiyor"}")
        ttlState?.capabilities?.let { caps ->
            appendLine("IPv4 TTL desteği: ${if (caps.ipv4Supported) "Var" else "Yok (${caps.ipv4Reason})"}")
            appendLine("IPv6 Hop-Limit desteği: ${if (caps.ipv6Supported) "Var" else "Yok (${caps.ipv6Reason})"}")
        }
        appendLine("IPv4 komşu sayısı: ${result.neighbors.size}")
        appendLine("Doğrulanmış bağlı hotspot istemcisi: ${result.hotspotClients.count { it.isPresenceKnown && it.isOnline }}")
        appendLine("Bilinen çevrimdışı cihaz: ${result.hotspotClients.count { it.isPresenceKnown && !it.isOnline }}")
        result.error?.let { appendLine("Hata: $it") }
        appendLine("Bu özet tarama verilerini içerir; hız sınırı durumu cihaz kartında gösterilir.")
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Pocket Router tanı özeti", report))
}

@Composable
private fun TrafficSummaryTile(
    title: String,
    rate: LiveTrafficRate?,
    counters: InterfaceCounters,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (rate != null) "↓ ${formatSpeed(rate.downloadBytesPerSec)}" else "↓ —",
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                if (rate != null) "↑ ${formatSpeed(rate.uploadBytesPerSec)}" else "↑ —",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "Toplam ↓ ${formatBytes(counters.downloadBytes)} · ↑ ${formatBytes(counters.uploadBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Shifts pull-to-refresh content down in sync with the M3 Expressive loading indicator. */
private fun Modifier.pullToRefreshContentOffset(state: PullToRefreshState): Modifier =
    graphicsLayer {
        translationY = state.distanceFraction * PullToRefreshDefaults.PositionalThreshold.toPx()
    }

/** Shared M3 Expressive switch for instant per-client internet access control. */
@Composable
private fun InternetAccessSwitch(
    allowed: Boolean,
    enabled: Boolean,
    onAllowedChange: (Boolean) -> Unit,
) {
    Switch(
        checked = allowed,
        onCheckedChange = onAllowedChange,
        enabled = enabled,
        thumbContent = {
            Icon(
                imageVector = if (allowed) Icons.Outlined.Check else Icons.Outlined.Close,
                contentDescription = if (allowed) "İnternet erişimi açık" else "İnternet erişimi engelli",
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
    )
}

/** Expand/collapse container using M3 Expressive spatial (bounce) and effects (no overshoot) springs. */
@Composable
private fun ExpressiveExpandable(
    visible: Boolean,
    modifier: Modifier = Modifier,
    verticalSpacing: androidx.compose.ui.unit.Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val motionScheme = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandVertically(animationSpec = motionScheme.defaultSpatialSpec()) +
            fadeIn(animationSpec = motionScheme.defaultEffectsSpec()),
        exit = shrinkVertically(animationSpec = motionScheme.fastSpatialSpec()) +
            fadeOut(animationSpec = motionScheme.fastEffectsSpec()),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(verticalSpacing), content = content)
    }
}

/** M3 Expressive connected button group replacing deprecated segmented buttons and mode chips. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T> ConnectedChoiceButtonGroup(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (T) -> Boolean = { true },
    scrollable: Boolean = false,
) {
    Row(
        modifier = if (scrollable) modifier.horizontalScroll(rememberScrollState()) else modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, option ->
            val shapes = when {
                options.size <= 1 -> ToggleButtonDefaults.shapesFor(FilledTonalToggleButtonDefaults.size)
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            FilledTonalToggleButton(
                checked = selected == option,
                onCheckedChange = { if (it) onSelect(option) },
                enabled = enabled(option),
                shapes = shapes,
                modifier = if (scrollable) Modifier.widthIn(min = 72.dp) else Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T> ScrollableConnectedActionButtonGroup(
    options: List<T>,
    label: (T) -> String,
    enabled: Boolean,
    onClick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, option ->
            val shapes = when {
                options.size <= 1 -> ToggleButtonDefaults.shapesFor(FilledTonalToggleButtonDefaults.size)
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            FilledTonalToggleButton(
                checked = false,
                onCheckedChange = { if (it) onClick(option) },
                enabled = enabled,
                shapes = shapes,
                modifier = Modifier.widthIn(min = 72.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ClientScheduleSection(
    client: HotspotClient,
    currentRules: ClientRules,
    isApplying: Boolean,
    enabled: Boolean,
    onSave: (ClientRules) -> Unit,
) {
    val schedule = currentRules.schedule
    var schedEnabled by remember(client.mac, schedule.enabled) { mutableStateOf(schedule.enabled) }
    var mode by remember(client.mac, schedule.mode) { mutableStateOf(schedule.mode) }
    var startText by remember(client.mac, schedule.startTime) { mutableStateOf(schedule.startTime) }
    var endText by remember(client.mac, schedule.endTime) { mutableStateOf(schedule.endTime) }
    var days by remember(client.mac, schedule.days) { mutableStateOf(schedule.days.ifEmpty { "1234567" }) }
    var throttleText by remember(client.mac, schedule.throttleMbps) { mutableStateOf(schedule.throttleMbps.toString()) }

    val parsedThrottle = throttleText.toIntOrNull()?.takeIf { it in 1..1000 }
    val timeValid = ClientSchedule.isValidClock(startText) && ClientSchedule.isValidClock(endText) && startText.trim() != endText.trim()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Zaman planı", style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    "Belirli saat ve günlerde otomatik engelleme veya hız düşürme. Gece yarısını aşan aralıklar desteklenir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = schedEnabled, onCheckedChange = { schedEnabled = it }, enabled = enabled && !isApplying)
        }
        ExpressiveExpandable(visible = schedEnabled) {
            ConnectedChoiceButtonGroup(
                options = listOf("block", "throttle"),
                selected = mode,
                label = { if (it == "block") "İnterneti kes" else "Hızı düşür" },
                onSelect = { mode = it },
                enabled = { enabled && !isApplying },
            )
            ExpressiveExpandable(visible = mode == "throttle", verticalSpacing = 8.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = throttleText,
                        onValueChange = { throttleText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Planlı hız") },
                        suffix = { Text("Mbit/s") },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    listOf(1, 2, 5).forEach { preset ->
                        FilterChip(selected = parsedThrottle == preset, onClick = { throttleText = preset.toString() }, label = { Text("$preset") })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = startText,
                    onValueChange = { startText = it.filter { ch -> ch.isDigit() || ch == ':' }.take(5) },
                    label = { Text("Başlangıç (SS:DD)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = endText,
                    onValueChange = { endText = it.filter { ch -> ch.isDigit() || ch == ':' }.take(5) },
                    label = { Text("Bitiş (SS:DD)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = startText == "23:00" && endText == "07:00",
                    onClick = { startText = "23:00"; endText = "07:00" },
                    label = { Text("Gece 23:00–07:00") },
                )
                FilterChip(
                    selected = startText == "09:00" && endText == "17:00",
                    onClick = { startText = "09:00"; endText = "17:00" },
                    label = { Text("Gündüz 09:00–17:00") },
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf('1' to "Pzt", '2' to "Sal", '3' to "Çar", '4' to "Per", '5' to "Cum", '6' to "Cmt", '7' to "Paz").forEach { (code, label) ->
                    val active = code in days
                    FilterChip(
                        selected = active,
                        onClick = {
                            days = if (active) days.filterNot { it == code } else (days + code).toSortedSet().joinToString("")
                        },
                        label = { Text(label) },
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { days = "1234567" }) { Text("Her gün") }
                TextButton(onClick = { days = "12345" }) { Text("Hafta içi") }
                TextButton(onClick = { days = "67" }) { Text("Hafta sonu") }
            }
            if (!timeValid) {
                Text("Geçerli ve birbirinden farklı SS:DD saatleri gir.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            } else if (days.isEmpty()) {
                Text("En az bir gün seç.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        FilledTonalButton(
            onClick = {
                onSave(
                    currentRules.copy(
                        schedule = ClientSchedule(
                            enabled = schedEnabled,
                            mode = mode,
                            startTime = startText.trim(),
                            endTime = endText.trim(),
                            days = days,
                            throttleMbps = parsedThrottle ?: 1,
                        ),
                    ),
                )
            },
            enabled = enabled && !isApplying && (!schedEnabled || (timeValid && days.isNotEmpty() && (mode != "throttle" || parsedThrottle != null))),
            modifier = Modifier.fillMaxWidth(),
            shapes = ButtonDefaults.shapes(),
        ) {
            Text(if (isApplying) "Kaydediliyor…" else "Zaman planını kaydet")
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun GlobalQuotaSection(
    globalPolicy: GlobalPolicyManager.State?,
    isApplying: Boolean,
    clientStates: Map<String, QuotaState>,
    deviceNames: Map<String, String>,
    usageHistory: UsageHistory.Snapshot,
    onSave: (Long, QuotaPeriod, QuotaAction, String?, String?, Boolean, Int, Int, Int) -> Unit,
    onExportCsv: () -> Unit,
) {
    // Taslaklar yalnızca kayıtlı ayar değişince sıfırlanır; her taramada
    // gelen kullanım değeri düzenlemeyi bozmaz.
    val policyKey = globalPolicy?.copy(usedBytes = 0L, periodKey = "", exhausted = false, lastEvaluatedAtMillis = 0L)
    var enabled by remember(policyKey) { mutableStateOf(globalPolicy?.enabled == true) }
    var quotaText by remember(policyKey) {
        mutableStateOf(if ((globalPolicy?.quotaBytes ?: 0L) > 0L) formatGigabytes(globalPolicy!!.quotaBytes) else "20")
    }
    var period by remember(policyKey) { mutableStateOf(globalPolicy?.period ?: QuotaPeriod.MONTHLY) }
    var action by remember(policyKey) { mutableStateOf(globalPolicy?.action ?: QuotaAction.BLOCK) }
    var startText by remember(policyKey) { mutableStateOf(globalPolicy?.startDate.orEmpty()) }
    var endText by remember(policyKey) { mutableStateOf(globalPolicy?.endDate.orEmpty()) }
    var downMbpsText by remember(policyKey) { mutableStateOf(if ((globalPolicy?.downMbps ?: 0) > 0) globalPolicy!!.downMbps.toString() else "0") }
    var upMbpsText by remember(policyKey) { mutableStateOf(if ((globalPolicy?.upMbps ?: 0) > 0) globalPolicy!!.upMbps.toString() else "0") }
    var throttleText by remember(policyKey) { mutableStateOf((globalPolicy?.throttleMbps ?: 1).toString()) }

    val quotaBytes = parseGigabytes(quotaText)
    val parsedDownMbps = downMbpsText.toIntOrNull()?.takeIf { it in 0..1000 }
    val parsedUpMbps = upMbpsText.toIntOrNull()?.takeIf { it in 0..1000 }
    val parsedThrottleMbps = throttleText.toIntOrNull()?.takeIf { it in 1..1000 }
    val used = globalPolicy?.usedBytes ?: 0L
    val limit = globalPolicy?.quotaBytes ?: 0L
    val progress = if (limit > 0L) (used.toDouble() / limit).coerceIn(0.0, 1.0).toFloat() else 0f
    val knownClients = clientStates.values.filter { it.lifetimeUsedBytes > 0L }

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Ortak toplam hız sınırı", style = MaterialTheme.typography.titleMediumEmphasized)
            Text(
                "Tüm cihazların paylaştığı toplam indirme/yükleme tavanı (0 = sınırsız). Ortak kota kapalıyken de çalışır.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = downMbpsText,
                    onValueChange = { downMbpsText = it.filter(Char::isDigit).take(4) },
                    label = { Text("Toplam indirme") },
                    suffix = { Text("Mbit/s") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = upMbpsText,
                    onValueChange = { upMbpsText = it.filter(Char::isDigit).take(4) },
                    label = { Text("Toplam yükleme") },
                    suffix = { Text("Mbit/s") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Ortak kota", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Hotspot ağındaki tüm cihazların toplam kullanımı. Cihaz başına hız sınırları ayrıca korunur.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            if (globalPolicy?.quotaConfigured == true) {
                val animatedGlobalQuotaProgress by animateFloatAsState(
                    targetValue = progress,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "global_quota_progress",
                )
                LinearWavyProgressIndicator(
                    progress = { animatedGlobalQuotaProgress },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (globalPolicy.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Text(
                    "${formatBytes(used)} / ${formatBytes(limit)} · ${progress.formatPercent()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Dönem: ${globalPolicy.periodKey.takeIf(String::isNotBlank) ?: "—"} · " +
                        if (globalPolicy.exhausted) {
                            when (globalPolicy.action) {
                                QuotaAction.BLOCK -> "Kota doldu"
                                QuotaAction.THROTTLE -> "Kota doldu · ${globalPolicy.throttleMbps} Mbit/s"
                                QuotaAction.WARN -> "Kota aşıldı (uyarı)"
                            }
                        } else "Kota açık",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (globalPolicy.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            ExpressiveExpandable(visible = enabled) {
                OutlinedTextField(
                    value = quotaText,
                    onValueChange = { quotaText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(7) },
                    label = { Text("Toplam kota (GB)") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5L, 20L, 50L, 100L).forEach { preset ->
                        FilterChip(
                            selected = quotaBytes == preset * 1_073_741_824L,
                            onClick = { quotaText = preset.toString() },
                            label = { Text("$preset GB") },
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuotaPeriod.entries.forEach { option ->
                        FilterChip(
                            selected = period == option,
                            onClick = { period = option },
                            label = { Text(option.label) },
                        )
                    }
                }
                ExpressiveExpandable(visible = period == QuotaPeriod.CUSTOM, verticalSpacing = 8.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startText,
                            onValueChange = { startText = it.take(10) },
                            label = { Text("Başlangıç (YYYY-AA-GG)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = endText,
                            onValueChange = { endText = it.take(10) },
                            label = { Text("Bitiş") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    QuotaAction.entries.forEach { option ->
                        FilterChip(
                            selected = action == option,
                            onClick = { action = option },
                            label = { Text(option.label) },
                        )
                    }
                }
                ExpressiveExpandable(visible = action == QuotaAction.THROTTLE, verticalSpacing = 8.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = throttleText,
                            onValueChange = { throttleText = it.filter(Char::isDigit).take(4) },
                            label = { Text("Kota sonrası hız") },
                            suffix = { Text("Mbit/s") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        listOf(1, 2, 5).forEach { preset ->
                            FilterChip(selected = parsedThrottleMbps == preset, onClick = { throttleText = preset.toString() }, label = { Text("$preset") })
                        }
                    }
                }
            }
            FilledTonalButton(
                onClick = {
                    onSave(
                        quotaBytes ?: 0L,
                        period,
                        action,
                        startText.takeIf(String::isNotBlank),
                        endText.takeIf(String::isNotBlank),
                        enabled,
                        parsedDownMbps ?: 0,
                        parsedUpMbps ?: 0,
                        parsedThrottleMbps ?: 1,
                    )
                },
                enabled = !isApplying && parsedDownMbps != null && parsedUpMbps != null &&
                    (!enabled || quotaBytes != null) &&
                    (!enabled || action != QuotaAction.THROTTLE || parsedThrottleMbps != null) &&
                    (period != QuotaPeriod.CUSTOM || !enabled || (startText.length == 10 && endText.length == 10)),
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(if (isApplying) "Uygulanıyor…" else "Ortak politikayı kaydet")
            }
            if (knownClients.isNotEmpty()) {
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Cihaz başına kullanım", style = MaterialTheme.typography.titleSmallEmphasized)
                knownClients.sortedByDescending { it.lifetimeUsedBytes }.take(5).forEach { state ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            state.macAddress?.let { deviceNames[it.lowercase()] } ?: state.macAddress ?: state.address,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${formatBytes(state.downloadedBytes)} ↓ · ${formatBytes(state.uploadedBytes)} ↑",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (usageHistory.hasData) {
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Kullanım geçmişi", style = MaterialTheme.typography.titleSmallEmphasized)
                Text(
                    "Son 24 saat (saatlik) ve son 30 gün (günlük) trafik dökümü.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                UsageHistoryChart(usageHistory)
                TextButton(onClick = onExportCsv) { Text("CSV olarak dışa aktar") }
            } else {
                Text(
                    "Kullanım geçmişi için henüz veri yok. Daemon trafik ölçtükçe burada birikir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun UsageHistoryChart(usageHistory: UsageHistory.Snapshot) {
    val hapticFeedback = LocalHapticFeedback.current
    var dailyMode by remember { mutableStateOf(false) }
    val buckets = if (dailyMode) usageHistory.daily.takeLast(30) else usageHistory.hourly.takeLast(24)
    var selectedKey by remember(dailyMode) { mutableStateOf<String?>(null) }
    var isPressing by remember(dailyMode) { mutableStateOf(false) }
    val selectedBucket = buckets.firstOrNull { it.key == selectedKey } ?: buckets.lastOrNull()
    val maxValue = (buckets.maxOfOrNull { it.totalBytes } ?: 1L).coerceAtLeast(1L)
    val totalDownload = buckets.sumOf { it.downloadBytes }
    val totalUpload = buckets.sumOf { it.uploadBytes }
    val peakBucket = buckets.maxByOrNull { it.totalBytes }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ConnectedChoiceButtonGroup(
            options = listOf(false, true),
            selected = dailyMode,
            label = { if (it) "Günlük (30 gün)" else "Saatlik (24 sa)" },
            onSelect = { dailyMode = it },
        )
        if (buckets.isEmpty()) {
            Text(
                if (dailyMode) "Günlük kullanım verisi henüz oluşmadı." else "Saatlik kullanım verisi henüz oluşmadı.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Dönem toplamı", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${formatBytes(totalDownload)} ↓ · ${formatBytes(totalUpload)} ↑",
                                style = MaterialTheme.typography.bodySmallEmphasized,
                            )
                        }
                        if (peakBucket != null) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Zirve: ${peakBucket.key}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    formatBytes(peakBucket.totalBytes),
                                    style = MaterialTheme.typography.bodySmallEmphasized,
                                )
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(92.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(buckets) {
                                    var lastSelectedKey: String? = null
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { offset ->
                                            isPressing = true
                                            val index = (offset.x / size.width * buckets.size).toInt()
                                                .coerceIn(0, buckets.lastIndex)
                                            val nextKey = buckets[index].key
                                            lastSelectedKey = nextKey
                                            selectedKey = nextKey
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDrag = { change, _ ->
                                            val index = (change.position.x / size.width * buckets.size).toInt()
                                                .coerceIn(0, buckets.lastIndex)
                                            val nextKey = buckets[index].key
                                            if (nextKey != lastSelectedKey) {
                                                lastSelectedKey = nextKey
                                                selectedKey = nextKey
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            }
                                        },
                                        onDragEnd = { isPressing = false },
                                        onDragCancel = { isPressing = false },
                                    )
                                },
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            buckets.forEach { bucket ->
                            val isSelected = isPressing && bucket.key == selectedBucket?.key
                            val totalFraction = (bucket.totalBytes.toFloat() / maxValue).coerceIn(0f, 1f)
                            val downRatio = if (bucket.totalBytes > 0L) {
                                (bucket.downloadBytes.toFloat() / bucket.totalBytes).coerceIn(0f, 1f)
                            } else 1f
                            val barHeight = (88f * totalFraction).coerceAtLeast(if (bucket.totalBytes > 0L) 6f else 2f).dp
                            val targetUpHeight = if (bucket.uploadBytes > 0L) barHeight * (1f - downRatio) else 0.dp
                            val targetDownHeight = (barHeight * downRatio).coerceAtLeast(2.dp)
                            val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.Dp>()
                            val animatedUpHeight by animateDpAsState(
                                targetValue = targetUpHeight,
                                animationSpec = spatialSpec,
                                label = "chart_bar_up_${bucket.key}",
                            )
                            val animatedDownHeight by animateDpAsState(
                                targetValue = targetDownHeight,
                                animationSpec = spatialSpec,
                                label = "chart_bar_down_${bucket.key}",
                            )
                            val slotHighlight by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                label = "chart_slot_highlight_${bucket.key}",
                            )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(
                                            slotHighlight,
                                            RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                                        )
                                        .clickable { selectedKey = bucket.key },
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 0.5.dp),
                                        verticalArrangement = Arrangement.Bottom,
                                    ) {
                                        if (bucket.uploadBytes > 0L || animatedUpHeight > 0.dp) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(animatedUpHeight)
                                                    .background(
                                                        MaterialTheme.colorScheme.tertiary,
                                                        RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
                                                    ),
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(animatedDownHeight)
                                                .background(
                                                    MaterialTheme.colorScheme.primary,
                                                    if (bucket.uploadBytes > 0L || animatedUpHeight > 0.dp) RoundedCornerShape(0.dp)
                                                    else RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                        if (isPressing && selectedBucket != null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.inverseSurface,
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp),
                            ) {
                                Text(
                                    "${selectedBucket.key} · ↓ ${formatBytes(selectedBucket.downloadBytes)} ↑ ${formatBytes(selectedBucket.uploadBytes)}",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.inverseOnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(buckets.first().key, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                                Text("İndirme", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(2.dp)))
                                Text("Yükleme", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(buckets.last().key, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (selectedBucket != null) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("Seçili: ${selectedBucket.key}", style = MaterialTheme.typography.bodySmallEmphasized)
                        Text(
                            "${formatBytes(selectedBucket.totalBytes)} (↓ ${formatBytes(selectedBucket.downloadBytes)} · ↑ ${formatBytes(selectedBucket.uploadBytes)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun CoreModuleSection(
    coreModule: CoreModuleStatus?,
    isRestarting: Boolean,
    onRestart: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (coreModule == null) {
                Text(
                    "Root taraması tamamlandığında KernelSU / Magisk / APatch ve Core servis durumu burada görünür.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(coreModule.rootManager, style = MaterialTheme.typography.titleMediumEmphasized)
                        Text(
                            if (coreModule.installed) "Pocket Router Core v${coreModule.version ?: "?"} (kod ${coreModule.versionCode})"
                            else "Pocket Router Core modülü kurulu değil",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        (if (coreModule.pocketdRunning) "pocketd: PID ${coreModule.pocketdPid}" else "pocketd: kapalı") to coreModule.pocketdRunning,
                        (if (coreModule.pocketTtlRunning) "pocket_ttl: aktif" else "pocket_ttl: pasif") to coreModule.pocketTtlRunning,
                    ).forEach { (label, active) ->
                        Surface(
                            shape = CircleShape,
                            color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                if (coreModule.disabled) {
                    Text(
                        "Modül devre dışı. KernelSU / Magisk / APatch yöneticisinden etkinleştirin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (coreModule.updatePending) {
                    Text(
                        "Modül güncellemesi bekliyor; etkinleşmesi için telefonu yeniden başlatın.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (coreModule.errBytes > 0L) {
                    Text(
                        "Uyarı: pocketd.err dosyası boş değil (${coreModule.errBytes} bayt).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                FilledTonalButton(
                    onClick = onRestart,
                    enabled = coreModule.installed && !coreModule.disabled && !isRestarting,
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(if (isRestarting) "Yeniden başlatılıyor…" else "Servisi yeniden başlat")
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun BackupSection(isBusy: Boolean, onExport: (Boolean) -> Unit, onRestore: () -> Unit) {
    var includeCounters by remember { mutableStateOf(true) }
    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Cihaz adları, profiller, ortak kota, TTL ve bilinmeyen cihaz politikası tek bir JSON dosyasına yedeklenir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Sayaçları da yedekle", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Kapalıysa geri yüklemede bu telefondaki mevcut sayaçlar korunur.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = includeCounters, onCheckedChange = { includeCounters = it })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRestore,
                    enabled = !isBusy,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f),
                ) { Text("Geri yükle") }
                FilledTonalButton(
                    onClick = { onExport(includeCounters) },
                    enabled = !isBusy,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f),
                ) { Text(if (isBusy) "İşleniyor…" else "Yedek oluştur") }
            }
        }
    }
}

private fun formatGigabytes(bytes: Long): String {
    val gigabytes = bytes.toDouble() / 1_073_741_824.0
    return if (gigabytes >= 10 || gigabytes % 1.0 == 0.0) {
        String.format(Locale.ROOT, "%.0f", gigabytes)
    } else {
        String.format(Locale.ROOT, "%.1f", gigabytes)
    }
}

private fun parseGigabytes(text: String): Long? {
    val value = text.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
    val bytes = (value * 1_073_741_824.0).toLong()
    return bytes.takeIf { it in 1_048_576L..1_073_741_824_000L }
}

private fun Float.formatPercent(): String = String.format(Locale.ROOT, "%.0f%%", this * 100)

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun HotspotConfigSection(
    hotspotInfo: HotspotConfigManager.HotspotInfo?,
    onOpenSettings: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hotspotInfo != null) {
                Row(Modifier.fillMaxWidth()) {
                    Text("Ağ adı (SSID)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text(hotspotInfo.ssid ?: "—", style = MaterialTheme.typography.bodyMediumEmphasized)
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("Bant / Kanal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text(
                        "${hotspotInfo.bandLabel} · ${if (hotspotInfo.channel > 0) "Kanal ${hotspotInfo.channel}" else "Otomatik"}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("Güvenlik", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text(
                        hotspotInfo.securityLabel + if (hotspotInfo.hiddenSsid) " · Gizli" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("SoftAP istemci izolasyonu (L2)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text(
                        if (hotspotInfo.apClientIsolation) "Açık" else "Kapalı",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (hotspotInfo.supportedFeatures.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        hotspotInfo.supportedFeatures.forEach { feature ->
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                Text(feature, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            } else {
                Text(
                    "Hotspot yapılandırması okunamadı. Parola güvenliği nedeniyle yalnızca sistem ayarlarından düzenlenir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "Android güvenlik kısıtları nedeniyle SSID, parola ve kanal değişiklikleri sistem hotspot ayarları ekranından yapılır.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth(), shapes = ButtonDefaults.shapes()) {
                Text("Android hotspot ayarlarını aç")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun DnsPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    isTesting: Boolean,
    onSave: (NetworkPolicyManager.DnsPolicy) -> Unit,
    onTest: (String) -> Unit,
) {
    val dns = networkState?.dns ?: NetworkPolicyManager.DnsPolicy()
    val status = networkState?.status
    var enabled by remember(dns.enabled) { mutableStateOf(dns.enabled) }
    var serverText by remember(dns.server) { mutableStateOf(dns.server.ifBlank { "1.1.1.1" }) }
    var enforce by remember(dns.enforce) { mutableStateOf(dns.enforce) }
    val validServer = NetworkPolicyManager.isValidDnsIpv4(serverText)

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Hotspot DNS yönlendirme", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Tüm cihazların IPv4 DNS sorgularını seçilen sunucuya yönlendirir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            if (status?.dnsApplied == true) {
                Text(
                    "Durum: Etkin" + if (status.dnsEnforceApplied) " · DoT/IPv6 DNS engelli" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            status?.lastError?.let {
                Text("Hata: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            ExpressiveExpandable(visible = enabled) {
                OutlinedTextField(
                    value = serverText,
                    onValueChange = { serverText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(15) },
                    label = { Text("IPv4 DNS sunucusu") },
                    singleLine = true,
                    isError = !validServer,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        "1.1.1.1" to "Cloudflare",
                        "8.8.8.8" to "Google",
                        "9.9.9.9" to "Quad9",
                        "94.140.14.14" to "AdGuard",
                    ).forEach { (ip, label) ->
                        FilterChip(
                            selected = serverText.trim() == ip,
                            onClick = { serverText = ip },
                            label = { Text("$label ($ip)") },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("DoT (853) ve IPv6 DNS'i engelle", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Cihazların özel DNS ile yönlendirmeyi atlamasını önler. Muaf cihazlar etkilenmez.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = enforce, onCheckedChange = { enforce = it }, enabled = !isApplying)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onTest(serverText) },
                    enabled = !isTesting && validServer,
                    modifier = Modifier.weight(1f),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(if (isTesting) "Test…" else "Bağlantıyı test et") }
                FilledTonalButton(
                    onClick = {
                        onSave(dns.copy(enabled = enabled, server = serverText.trim(), enforce = enforce))
                    },
                    enabled = !isApplying && (!enabled || validServer),
                    modifier = Modifier.weight(1f),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(if (isApplying) "Kaydediliyor…" else "DNS kaydet") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun FirewallPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.FirewallPolicy) -> Unit,
) {
    val fw = networkState?.firewall ?: NetworkPolicyManager.FirewallPolicy()
    val status = networkState?.status
    var isolation by remember(fw.clientIsolation) { mutableStateOf(fw.clientIsolation) }
    var blockRouter by remember(fw.blockRouterAccess) { mutableStateOf(fw.blockRouterAccess) }
    var allowWeb by remember(fw.allowWebPanel) { mutableStateOf(fw.allowWebPanel) }
    var portsText by remember(fw.blockedPorts) { mutableStateOf(fw.blockedPorts.joinToString(", ")) }
    val parsedPorts = NetworkPolicyManager.parsePorts(portsText)

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("İstemci izolasyonu (L3)", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Bağlı cihazların birbirine erişmesini yönlendirme katmanında engeller. Tam L2 izolasyonu için Android hotspot ayarını da aç.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = isolation, onCheckedChange = { isolation = it }, enabled = !isApplying)
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Telefona yerel erişimi kısıtla", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "DHCP, DNS ve ICMP dışında telefona açılan bağlantıları kapatır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = blockRouter, onCheckedChange = { blockRouter = it }, enabled = !isApplying)
            }
            ExpressiveExpandable(visible = blockRouter, verticalSpacing = 0.dp) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Web yönetim paneline izin ver", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = allowWeb, onCheckedChange = { allowWeb = it }, enabled = !isApplying)
                }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OutlinedTextField(
                value = portsText,
                onValueChange = { portsText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == ' ' }.take(80) },
                label = { Text("Engellenen hedef portlar (ör. 22, 23, 445)") },
                singleLine = true,
                isError = parsedPorts == null,
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(22 to "SSH (22)", 23 to "Telnet (23)", 445 to "SMB (445)").forEach { (port, label) ->
                    val current = parsedPorts.orEmpty()
                    val selected = port in current
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val next = if (selected) current - port else (current + port).distinct().sorted()
                            portsText = next.joinToString(", ")
                        },
                        label = { Text(label) },
                    )
                }
            }
            if (status != null && (status.isolationApplied || status.routerGuardApplied || status.blockedPortsCount > 0)) {
                val parts = buildList {
                    if (status.isolationApplied) add("İzolasyon açık")
                    if (status.routerGuardApplied) add("Telefon koruması açık")
                    if (status.blockedPortsCount > 0) add("${status.blockedPortsCount} port engelli")
                }
                Text(
                    "Durum: ${parts.joinToString(" · ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            FilledTonalButton(
                onClick = {
                    onSave(
                        fw.copy(
                            clientIsolation = isolation,
                            blockRouterAccess = blockRouter,
                            allowWebPanel = allowWeb,
                            blockedPorts = parsedPorts.orEmpty(),
                        ),
                    )
                },
                enabled = !isApplying && parsedPorts != null,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) "Kaydediliyor…" else "Güvenlik duvarını kaydet") }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ClientDnsSection(
    client: HotspotClient,
    currentOverride: NetworkPolicyManager.DnsClientOverride,
    defaultDnsEnabled: Boolean,
    defaultDnsServer: String,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.DnsClientOverride) -> Unit,
) {
    val mac = client.mac.lowercase()
    var mode by remember(mac, currentOverride.mode) { mutableStateOf(currentOverride.mode) }
    var serverText by remember(mac, currentOverride.server) { mutableStateOf(currentOverride.server.ifBlank { "1.1.1.3" }) }
    val validServer = NetworkPolicyManager.isValidDnsIpv4(serverText)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Cihaz DNS politikası", style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    when {
                        mode == NetworkPolicyManager.DnsClientMode.CUSTOM -> "Bu cihaz için özel IPv4 DNS kullanılıyor"
                        mode == NetworkPolicyManager.DnsClientMode.BYPASS -> "Genel DNS yönlendirmesinden ve korumasından muaf"
                        defaultDnsEnabled && defaultDnsServer.isNotBlank() -> "Genel DNS ($defaultDnsServer) uygulanıyor"
                        else -> "Varsayılan hotspot DNS'i kullanılıyor"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ConnectedChoiceButtonGroup(
            options = NetworkPolicyManager.DnsClientMode.entries,
            selected = mode,
            label = { it.label },
            enabled = { !isApplying },
            onSelect = { mode = it },
        )
        ExpressiveExpandable(visible = mode == NetworkPolicyManager.DnsClientMode.CUSTOM) {
            OutlinedTextField(
                value = serverText,
                onValueChange = { serverText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(15) },
                label = { Text("Özel IPv4 DNS sunucusu") },
                singleLine = true,
                isError = !validServer,
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    "1.1.1.3" to "Aile",
                    "94.140.14.14" to "AdGuard",
                    "1.1.1.1" to "Cloudflare",
                ).forEach { (ip, label) ->
                    FilterChip(
                        selected = serverText.trim() == ip,
                        onClick = { serverText = ip },
                        label = { Text("$label ($ip)") },
                    )
                }
            }
        }
        FilledTonalButton(
            onClick = {
                onSave(
                    NetworkPolicyManager.DnsClientOverride(
                        mac = mac,
                        mode = mode,
                        server = if (mode == NetworkPolicyManager.DnsClientMode.CUSTOM) serverText.trim() else "",
                    ),
                )
            },
            enabled = !isApplying && (mode != NetworkPolicyManager.DnsClientMode.CUSTOM || validServer),
            modifier = Modifier.fillMaxWidth(),
            shapes = ButtonDefaults.shapes(),
        ) { Text(if (isApplying) "Kaydediliyor…" else "Cihaz DNS'ini kaydet") }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun QosPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.QosPolicy) -> Unit,
) {
    val current = networkState?.qos ?: NetworkPolicyManager.QosPolicy()
    val status = networkState?.status
    var enabled by remember(current.enabled) { mutableStateOf(current.enabled) }
    var profile by remember(current.profile) { mutableStateOf(current.profile) }
    var fairQueue by remember(current.fairQueue) { mutableStateOf(current.fairQueue) }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Genel QoS önceliklendirme", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "DSCP paket sınıflandırma ile düşük gecikmeli trafiği öne alır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NetworkPolicyManager.QosProfile.entries.forEach { option ->
                    FilterChip(
                        selected = profile == option,
                        onClick = { profile = option },
                        enabled = !isApplying,
                        label = { Text(option.label) },
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("fq_codel adil kuyruklama", style = MaterialTheme.typography.bodyMediumEmphasized)
                    Text(
                        "Bufferbloat ve ping artışlarını azaltır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = fairQueue, onCheckedChange = { fairQueue = it }, enabled = !isApplying)
            }
            if (status != null) {
                val activeLabel = buildString {
                    append(if (status.qosApplied) "QoS aktif" else "QoS pasif")
                    status.qosProfile?.let { append(" ($it)") }
                    append(" · fq_codel: ")
                    append(if (status.qosFairQueueApplied) "açık" else "kapalı")
                    if (status.qosClientsCount > 0) append(" · ${status.qosClientsCount} özel cihaz")
                }
                Text(
                    activeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status.qosApplied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = {
                    onSave(
                        current.copy(
                            enabled = enabled,
                            profile = profile,
                            fairQueue = fairQueue,
                        ),
                    )
                },
                enabled = !isApplying,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) "Kaydediliyor…" else "QoS politikasını kaydet") }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ClientQosSection(
    mac: String,
    currentPriority: NetworkPolicyManager.QosPriority,
    isApplying: Boolean,
    onSave: (String, NetworkPolicyManager.QosPriority) -> Unit,
) {
    var priority by remember(mac, currentPriority) { mutableStateOf(currentPriority) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Cihaz önceliği (QoS)", style = MaterialTheme.typography.titleSmallEmphasized)
        Text(
            "Bu cihaza özel trafik önceliği atar; genel profil kurallarından önce uygulanır.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ConnectedChoiceButtonGroup(
            options = NetworkPolicyManager.QosPriority.entries,
            selected = priority,
            label = { it.label },
            enabled = { !isApplying },
            onSelect = { priority = it },
        )
        FilledTonalButton(
            onClick = { onSave(mac, priority) },
            enabled = !isApplying,
            modifier = Modifier.fillMaxWidth(),
            shapes = ButtonDefaults.shapes(),
        ) { Text(if (isApplying) "Kaydediliyor…" else "Cihaz önceliğini kaydet") }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun VpnPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.VpnPolicy) -> Unit,
) {
    val current = networkState?.vpn ?: NetworkPolicyManager.VpnPolicy()
    val status = networkState?.status
    val available = status?.vpnAvailableInterfaces.orEmpty()
    var enabled by remember(current.enabled) { mutableStateOf(current.enabled) }
    var iface by remember(current.interfaceName) { mutableStateOf(current.interfaceName) }
    var mode by remember(current.mode) { mutableStateOf(current.mode) }
    var killSwitch by remember(current.killSwitch) { mutableStateOf(current.killSwitch) }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Hotspot VPN tüneli", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Telefondaki aktif VPN arayüzü (tun0/wg0) üzerinden istemci trafiğini yönlendirir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            Text("VPN arayüzü", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = iface.isBlank(),
                    onClick = { iface = "" },
                    enabled = !isApplying,
                    label = { Text(if (available.isNotEmpty()) "Otomatik (${available.first()})" else "Otomatik") },
                )
                (available + listOfNotNull(iface.takeIf(String::isNotBlank))).distinct().forEach { name ->
                    FilterChip(
                        selected = iface == name,
                        onClick = { iface = name },
                        enabled = !isApplying,
                        label = { Text(name) },
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NetworkPolicyManager.VpnMode.entries.forEach { option ->
                    FilterChip(
                        selected = mode == option,
                        onClick = { mode = option },
                        enabled = !isApplying,
                        label = { Text(option.label) },
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Kill-Switch", style = MaterialTheme.typography.bodyMediumEmphasized)
                    Text(
                        "VPN bağlantısı koparsa trafiğin normal ağa sızmasını engeller.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = killSwitch, onCheckedChange = { killSwitch = it }, enabled = !isApplying)
            }
            if (status != null) {
                val label = when {
                    status.vpnApplied -> "VPN aktif: ${status.vpnInterface ?: "?"}"
                    status.vpnKillSwitchActive -> "VPN kapalı · Kill-Switch etkin (trafik engelli)"
                    available.isNotEmpty() -> "Pasif · Algılanan VPN: ${available.joinToString(", ")}"
                    else -> "Pasif · Aktif VPN arayüzü bulunamadı"
                }
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        status.vpnApplied -> MaterialTheme.colorScheme.primary
                        status.vpnKillSwitchActive -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Button(
                onClick = {
                    onSave(
                        current.copy(
                            enabled = enabled,
                            interfaceName = iface.trim(),
                            mode = mode,
                            killSwitch = killSwitch,
                        ),
                    )
                },
                enabled = !isApplying,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) "Kaydediliyor…" else "VPN politikasını kaydet") }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ClientVpnSection(
    mac: String,
    currentAction: NetworkPolicyManager.VpnClientAction,
    isApplying: Boolean,
    onSave: (String, NetworkPolicyManager.VpnClientAction) -> Unit,
) {
    var action by remember(mac, currentAction) { mutableStateOf(currentAction) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Cihaz VPN politikası", style = MaterialTheme.typography.titleSmallEmphasized)
        Text(
            "Bu cihaz için split-tunnel kuralı belirler (genel moda göre muafiyet veya zorunlu VPN).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ConnectedChoiceButtonGroup(
            options = NetworkPolicyManager.VpnClientAction.entries,
            selected = action,
            label = { it.label },
            enabled = { !isApplying },
            onSelect = { action = it },
        )
        FilledTonalButton(
            onClick = { onSave(mac, action) },
            enabled = !isApplying,
            modifier = Modifier.fillMaxWidth(),
            shapes = ButtonDefaults.shapes(),
        ) { Text(if (isApplying) "Kaydediliyor…" else "Cihaz VPN ayarını kaydet") }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun WanPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.WanPolicy) -> Unit,
) {
    val current = networkState?.wan ?: NetworkPolicyManager.WanPolicy()
    val status = networkState?.status
    val available = status?.wanAvailable.orEmpty()
    var mode by remember(current.mode) { mutableStateOf(current.mode) }
    var iface by remember(current.interfaceName) { mutableStateOf(current.interfaceName) }
    var fallback by remember(current.fallbackToAuto) { mutableStateOf(current.fallbackToAuto) }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Hotspot trafiğinin çıkacağı internet kaynağını (Mobil veri, Wi-Fi veya USB tethering) seçer.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NetworkPolicyManager.WanMode.entries.forEach { option ->
                    FilterChip(
                        selected = mode == option,
                        onClick = { mode = option },
                        enabled = !isApplying,
                        label = { Text(option.label) },
                    )
                }
            }
            ExpressiveExpandable(visible = available.isNotEmpty() || mode == NetworkPolicyManager.WanMode.CUSTOM, verticalSpacing = 8.dp) {
                Text("Aday arayüzler", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = iface.isBlank(),
                        onClick = { iface = "" },
                        enabled = !isApplying,
                        label = { Text("Otomatik seç") },
                    )
                    available.forEach { info ->
                        FilterChip(
                            selected = iface == info.name,
                            onClick = { iface = info.name },
                            enabled = !isApplying,
                            label = { Text("${info.name} (${info.kindLabel()})") },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Otomatik kaynağa dön", style = MaterialTheme.typography.bodyMediumEmphasized)
                    Text(
                        "Seçili kaynak koparsa Android varsayılan çıkışını kullanır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = fallback, onCheckedChange = { fallback = it }, enabled = !isApplying)
            }
            if (status != null) {
                val activeLabel = buildString {
                    append(if (status.wanApplied) "Seçili WAN aktif: " else "Varsayılan WAN: ")
                    append(status.wanInterface ?: status.wanDefaultInterface ?: "Bilinmiyor")
                    if (available.isNotEmpty()) {
                        append(" · Adaylar: ")
                        append(available.joinToString(", ") { it.name })
                    }
                }
                Text(
                    activeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status.wanApplied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = {
                    onSave(
                        NetworkPolicyManager.WanPolicy(
                            mode = mode,
                            interfaceName = iface.trim(),
                            fallbackToAuto = fallback,
                        ),
                    )
                },
                enabled = !isApplying && (mode != NetworkPolicyManager.WanMode.CUSTOM || iface.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) "Kaydediliyor…" else "WAN politikasını kaydet") }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun PortForwardSection(
    networkState: NetworkPolicyManager.NetworkState?,
    knownMacs: Map<String, String>,
    isApplying: Boolean,
    onSave: (List<NetworkPolicyManager.PortForwardRule>) -> Unit,
) {
    val rules = networkState?.portForwards.orEmpty()
    val applied = networkState?.status?.portForwardsApplied ?: 0
    var name by remember { mutableStateOf("") }
    var proto by remember { mutableStateOf(NetworkPolicyManager.PortForwardProtocol.TCP) }
    var extPortText by remember { mutableStateOf("") }
    var tgtPortText by remember { mutableStateOf("") }
    var targetMac by remember { mutableStateOf("") }
    var targetIp by remember { mutableStateOf("") }

    val extPort = extPortText.toIntOrNull()?.takeIf { it in 1..65535 }
    val tgtPort = tgtPortText.toIntOrNull()?.takeIf { it in 1..65535 } ?: extPort
    val canAdd = !isApplying && extPort != null && tgtPort != null &&
        (targetMac.isNotBlank() || NetworkPolicyManager.isValidDnsIpv4(targetIp))

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Dış portları seçili cihaza (MAC veya IPv4) yönlendirir. Mobil operatör CGNAT arkasında çalışmayabilir. Aktif: $applied",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            rules.forEachIndexed { idx, rule ->
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                rule.name.ifBlank { rule.protocol.label },
                                style = MaterialTheme.typography.bodyMediumEmphasized,
                            )
                            Text(
                                "${rule.protocol.label} ${rule.externalPort} → ${rule.targetMac.ifBlank { rule.targetIp }}:${rule.targetPort}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { checked ->
                                onSave(rules.mapIndexed { i, item -> if (i == idx) item.copy(enabled = checked) else item })
                            },
                            enabled = !isApplying,
                        )
                        TextButton(
                            onClick = { onSave(rules.filterIndexed { i, _ -> i != idx }) },
                            enabled = !isApplying,
                        ) { Text("Sil") }
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, label = { Text("Kural adı (opsiyonel)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NetworkPolicyManager.PortForwardProtocol.entries.forEach { option ->
                    FilterChip(selected = proto == option, onClick = { proto = option }, label = { Text(option.label) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(value = extPortText, onValueChange = { extPortText = it.filter(Char::isDigit).take(5) }, label = { Text("Dış port") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = tgtPortText, onValueChange = { tgtPortText = it.filter(Char::isDigit).take(5) }, label = { Text("Hedef port") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            if (knownMacs.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    knownMacs.entries.take(6).forEach { (mac, label) ->
                        FilterChip(selected = targetMac == mac, onClick = { targetMac = if (targetMac == mac) "" else mac }, label = { Text(label.take(18)) })
                    }
                }
            }
            OutlinedTextField(value = targetIp, onValueChange = { targetIp = it.filter { ch -> ch.isDigit() || ch == '.' }.take(15) }, label = { Text("veya Hedef IPv4") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            FilledTonalButton(
                onClick = {
                    val newRule = NetworkPolicyManager.PortForwardRule(
                        enabled = true,
                        name = name.trim(),
                        protocol = proto,
                        externalPort = extPort!!,
                        targetIp = if (targetMac.isBlank()) targetIp.trim() else "",
                        targetMac = targetMac,
                        targetPort = tgtPort!!,
                    )
                    onSave(rules + newRule)
                    name = ""; extPortText = ""; tgtPortText = ""; targetIp = ""
                },
                enabled = canAdd,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text("Port yönlendirme ekle") }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun StaticRoutesSection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSave: (List<NetworkPolicyManager.StaticRouteRule>) -> Unit,
) {
    val rules = networkState?.staticRoutes.orEmpty()
    val applied = networkState?.status?.staticRoutesApplied ?: 0
    var name by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var gateway by remember { mutableStateOf("") }
    var iface by remember { mutableStateOf("") }

    val canAdd = !isApplying && NetworkPolicyManager.isValidIpv4Cidr(destination) &&
        (NetworkPolicyManager.isValidDnsIpv4(gateway) || iface.isNotBlank())

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Hotspot alt ağı için özel yönlendirme tablosu (192). Aktif: $applied",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            rules.forEachIndexed { idx, route ->
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(route.name.ifBlank { route.destination }, style = MaterialTheme.typography.bodyMediumEmphasized)
                            Text(
                                buildString {
                                    append(route.destination)
                                    if (route.gateway.isNotBlank()) append(" via ${route.gateway}")
                                    if (route.interfaceName.isNotBlank()) append(" dev ${route.interfaceName}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = route.enabled,
                            onCheckedChange = { checked ->
                                onSave(rules.mapIndexed { i, item -> if (i == idx) item.copy(enabled = checked) else item })
                            },
                            enabled = !isApplying,
                        )
                        TextButton(
                            onClick = { onSave(rules.filterIndexed { i, _ -> i != idx }) },
                            enabled = !isApplying,
                        ) { Text("Sil") }
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, label = { Text("Rota adı (opsiyonel)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = destination, onValueChange = { destination = it.trim() }, label = { Text("Hedef CIDR (örn: 192.168.50.0/24)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(value = gateway, onValueChange = { gateway = it.filter { ch -> ch.isDigit() || ch == '.' }.take(15) }, label = { Text("Ağ geçidi") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = iface, onValueChange = { iface = it.trim().take(15) }, label = { Text("Arayüz") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            FilledTonalButton(
                onClick = {
                    onSave(rules + NetworkPolicyManager.StaticRouteRule(true, name.trim(), destination.trim(), gateway.trim(), iface.trim()))
                    name = ""; destination = ""; gateway = ""; iface = ""
                },
                enabled = canAdd,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text("Statik rota ekle") }
        }
    }
}

@Composable
private fun DhcpLeasesSection(leases: List<NetworkPolicyManager.DhcpLeaseInfo>) {
    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (leases.isEmpty()) {
                Text(
                    "Aktif DHCP kirası kaydı bulunamadı. Android network_stack yeni kira verdikçe burada görünür.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                leases.forEach { lease ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(lease.hostname.ifBlank { lease.mac }, style = MaterialTheme.typography.bodyMediumEmphasized)
                            Text(lease.mac, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                lease.ipv4,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
