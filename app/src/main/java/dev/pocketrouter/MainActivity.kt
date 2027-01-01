package dev.pocketrouter

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuOpen
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.NavigationItemIconPosition
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarArrangement
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
            Router -> loc("Router", "Router", "路由器")
            Devices -> loc("Devices", "Cihazlar", "设备")
            System -> loc("System", "Sistem", "系统")
        }
}

private fun expressiveDarkFallbackColorScheme() = darkColorScheme(
    primary = Color(0xFFABC7FF),
    onPrimary = Color(0xFF002F65),
    primaryContainer = Color(0xFF1F477D),
    onPrimaryContainer = Color(0xFFD7E3FF),
    secondary = Color(0xFFBEC6DC),
    onSecondary = Color(0xFF283041),
    secondaryContainer = Color(0xFF3E4759),
    onSecondaryContainer = Color(0xFFDAE2F9),
    tertiary = Color(0xFFDDBCE0),
    onTertiary = Color(0xFF3F2844),
    tertiaryContainer = Color(0xFF573E5C),
    onTertiaryContainer = Color(0xFFFAD8FD),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF44474E),
    onSurfaceVariant = Color(0xFFC4C6D0),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF282A2F),
    surfaceContainerHighest = Color(0xFF33353A),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474E),
    inverseSurface = Color(0xFFE2E2E9),
    inverseOnSurface = Color(0xFF2E3036),
    inversePrimary = Color(0xFF3A5F96),
)

@Composable
private fun PocketRouterTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = androidx.compose.foundation.isSystemInDarkTheme()
    val colors = if (darkTheme) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) dynamicDarkColorScheme(context) else expressiveDarkFallbackColorScheme()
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
    var policyStatesLoaded by mutableStateOf(false)

    fun updatePolicyStates(states: Map<String, QuotaState>?) {
        if (states != null) {
            policyStates = states
            policyStatesLoaded = true
        }
    }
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
        policyStatesLoaded = true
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
    var selectedDestination by rememberSaveable { mutableIntStateOf(0) }
    var selectedClientMac by rememberSaveable { mutableStateOf<String?>(null) }
    var fallbackSelectedClient by remember { mutableStateOf<HotspotClient?>(null) }
    var requestedSystemSubScreen by rememberSaveable { mutableStateOf<SystemSubScreen?>(null) }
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
    var accessPolicyGen by remember { mutableLongStateOf(0L) }
    var pendingFirewallRestore by remember {
        mutableStateOf<Triple<NetworkPolicyManager.FirewallRule, Int, Int>?>(null)
    }
    var hotspotInfo by remember { mutableStateOf<HotspotConfigManager.HotspotInfo?>(null) }
    var isTestingDns by remember { mutableStateOf(false) }
    var isRestartingCore by remember { mutableStateOf(false) }
    var isClearingAllPolicies by remember { mutableStateOf(false) }
    var auditEntries by remember(context) { mutableStateOf(AuditLogManager.read(context)) }
    var daemonEvents by remember { mutableStateOf<List<UnknownClientManager.DaemonUnknownEvent>>(emptyList()) }
    var daemonAutoBlockedMacs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var localAutoBlockedMacs by remember(context) { mutableStateOf(UnknownClientManager.peekAutoBlocked(context)) }
    var pendingBackupPreview by remember { mutableStateOf<BackupManager.BackupPreview?>(null) }
    var showQuickVoucherPortalDialog by remember { mutableStateOf(false) }
    var daemonErrTail by remember { mutableStateOf("") }
    var webPanelStatus by remember { mutableStateOf(WebPanelStatus()) }
    var deviceHealth by remember { mutableStateOf<DeviceHealthSnapshot?>(null) }
    var hotspotBootStatus by remember { mutableStateOf<HotspotBootStatus?>(null) }
    var isUpdatingHotspotBoot by remember { mutableStateOf(false) }
    var isTogglingHotspot by remember { mutableStateOf(false) }
    var lastWebMutationRevision by remember { mutableStateOf(0L) }
    val webPasswordConfigured = webPanelStatus.passwordConfigured
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var activeActionSnackbar by remember { mutableStateOf(false) }
    var actionSnackbarGen by remember { mutableLongStateOf(0L) }
    var activeAdBlockUndoMac by remember { mutableStateOf<String?>(null) }
    var adBlockUndoGen by remember { mutableLongStateOf(0L) }

    fun logAction(action: String, detail: String, success: Boolean = true) {
        val source = loc("App", "Uygulama", "应用")
        AuditLogManager.record(context, source, action, detail, success)
        auditEntries = AuditLogManager.read(context)
        scope.launch { CoreWebPanelManager.recordAudit(source, action, detail, success) }
    }

    fun showFeedback(message: String, isError: Boolean = false) {
        scope.launch {
            if (activeActionSnackbar && !isError) return@launch
            if (isError) {
                ++actionSnackbarGen
                activeActionSnackbar = false
                activeAdBlockUndoMac = null
            }
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = if (isError) SnackbarDuration.Long else SnackbarDuration.Short,
            )
        }
    }

    fun showUndoFeedbackOwned(
        message: String,
        adBlockUndoMac: String?,
        onUndo: () -> Unit,
    ) {
        val myGen = ++actionSnackbarGen
        activeActionSnackbar = true
        activeAdBlockUndoMac = adBlockUndoMac
        scope.launch {
            try {
                snackbarHostState.currentSnackbarData?.dismiss()
                val res = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = loc("Undo", "Geri al", "撤销"),
                    withDismissAction = true,
                    duration = SnackbarDuration.Indefinite,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    onUndo()
                }
            } finally {
                if (actionSnackbarGen == myGen) {
                    activeActionSnackbar = false
                    activeAdBlockUndoMac = null
                }
            }
        }
    }

    fun showUndoFeedback(message: String, onUndo: () -> Unit) {
        showUndoFeedbackOwned(message, adBlockUndoMac = null, onUndo = onUndo)
    }

    fun startFirewallRestore(
        rule: NetworkPolicyManager.FirewallRule,
        insertIndex: Int,
        expectedOccurrences: Int,
    ) {
        isApplyingNetwork = true
        scope.launch {
            try {
                val result = NetworkPolicyManager.restoreFirewallRule(rule, insertIndex, expectedOccurrences)
                if (result.success) {
                    NetworkPolicyManager.read()?.let { networkState = it }
                    showFeedback(result.message)
                    logAction(
                        loc("Firewall", "Güvenlik duvarı", "防火墙"),
                        loc("Rule restored", "Kural geri alındı", "规则已恢复"),
                        true,
                    )
                } else {
                    showFeedback(result.message, isError = true)
                    logAction(loc("Firewall", "Güvenlik duvarı", "防火墙"), result.message, false)
                }
            } finally {
                isApplyingNetwork = false
            }
        }
    }

    LaunchedEffect(isApplyingNetwork, pendingFirewallRestore) {
        if (!isApplyingNetwork) {
            val queued = pendingFirewallRestore ?: return@LaunchedEffect
            pendingFirewallRestore = null
            startFirewallRestore(queued.first, queued.second, queued.third)
        }
    }

    fun saveClientDnsFilterAction(
        mac: String,
        policy: NetworkPolicyManager.DnsClientFilterPolicy?,
        offerUndoOnDelete: Boolean = true,
    ) {
        if (!isApplyingNetwork) scope.launch {
            isApplyingNetwork = true
            val previousPolicy = if (policy == null && offerUndoOnDelete) {
                networkState?.dns?.filter?.clientPolicies?.firstOrNull { it.mac.equals(mac, ignoreCase = true) }
            } else {
                null
            }
            val result = NetworkPolicyManager.setClientDnsFilterPolicy(mac, policy)
            if (result.success) {
                networkState = NetworkPolicyManager.read()
                logAction(
                    loc("Device AdBlock", "Cihaz AdBlock", "设备 AdBlock"),
                    "$mac · ${if (policy == null) loc("removed", "kaldırıldı", "已移除") else loc("updated", "güncellendi", "已更新")}",
                    true,
                )
                if (previousPolicy != null) {
                    val undoGen = ++adBlockUndoGen
                    showUndoFeedbackOwned(
                        message = result.message,
                        adBlockUndoMac = previousPolicy.mac,
                        onUndo = {
                            if (adBlockUndoGen != undoGen) return@showUndoFeedbackOwned
                            val alreadyHasOverride = networkState?.dns?.filter?.clientPolicies?.any {
                                it.mac.equals(previousPolicy.mac, ignoreCase = true)
                            } == true
                            activeAdBlockUndoMac = null
                            if (!alreadyHasOverride) {
                                saveClientDnsFilterAction(previousPolicy.mac, previousPolicy, offerUndoOnDelete = false)
                            }
                        },
                    )
                } else {
                    if (activeAdBlockUndoMac != null && activeAdBlockUndoMac.equals(mac, ignoreCase = true)) {
                        ++adBlockUndoGen
                        ++actionSnackbarGen
                        activeAdBlockUndoMac = null
                        activeActionSnackbar = false
                        snackbarHostState.currentSnackbarData?.dismiss()
                    }
                    showFeedback(result.message)
                }
            } else {
                showFeedback(result.message, isError = true)
                logAction(loc("Device AdBlock", "Cihaz AdBlock", "设备 AdBlock"), "$mac · ${result.message}", false)
            }
            isApplyingNetwork = false
        }
    }

    fun savePortForwardsAction(
        rules: List<NetworkPolicyManager.PortForwardRule>,
        offerUndo: Boolean = true,
    ) {
        if (!isApplyingNetwork) scope.launch {
            isApplyingNetwork = true
            val prevRules = networkState?.portForwards.orEmpty()
            val result = NetworkPolicyManager.savePortForwards(rules)
            if (result.success) {
                NetworkPolicyManager.read()?.let { networkState = it }
                logAction(
                    loc("Port forwarding", "Port yönlendirme", "端口转发"),
                    loc("${rules.size} rules saved", "${rules.size} kural kaydedildi", "${rules.size} 条规则已保存"),
                    true,
                )
                val deletedIdx = if (offerUndo && rules.size == prevRules.size - 1) {
                    prevRules.indices.firstOrNull { i ->
                        prevRules.filterIndexed { j, _ -> j != i } == rules
                    }
                } else null
                if (deletedIdx != null) {
                    val deletedRule = prevRules[deletedIdx]
                    val prevOccurrences = prevRules.count { it == deletedRule }
                    showUndoFeedback(loc("Port forward deleted.", "Port yönlendirme silindi.", "端口转发已删除。")) {
                        if (isApplyingNetwork) {
                            showFeedback(
                                loc(
                                    "Could not restore port forward while another network operation is running.",
                                    "Başka bir ağ işlemi sürerken port yönlendirme geri alınamadı.",
                                    "另一个网络操作正在进行，无法恢复端口转发。",
                                ),
                                isError = true,
                            )
                            return@showUndoFeedback
                        }
                        isApplyingNetwork = true
                        scope.launch {
                            try {
                                val latestState = NetworkPolicyManager.read()
                                if (latestState == null) {
                                    showFeedback(
                                        loc(
                                            "Could not read latest port forwarding rules; undo not applied.",
                                            "Güncel port yönlendirme kuralları okunamadı; geri alma uygulanmadı.",
                                            "无法读取最新端口转发规则；未执行撤销。",
                                        ),
                                        isError = true,
                                    )
                                    return@launch
                                }
                                val latest = latestState.portForwards
                                val merged = latest.toMutableList().apply {
                                    if (count { it == deletedRule } < prevOccurrences) {
                                        add(deletedIdx.coerceIn(0, size), deletedRule)
                                    }
                                }
                                if (merged.size == latest.size) {
                                    showFeedback(loc("Port forward is already present.", "Port yönlendirme zaten mevcut.", "端口转发已存在。"), isError = true)
                                    return@launch
                                }
                                val restoreRes = NetworkPolicyManager.savePortForwards(merged)
                                if (restoreRes.success) {
                                    NetworkPolicyManager.read()?.let { networkState = it }
                                    logAction(
                                        loc("Port forwarding", "Port yönlendirme", "端口转发"),
                                        loc("Rule restored", "Kural geri alındı", "规则已恢复"),
                                        true,
                                    )
                                    showFeedback(loc("Port forward restored.", "Port yönlendirme geri yüklendi.", "端口转发已恢复。"))
                                } else {
                                    showFeedback(restoreRes.message, isError = true)
                                    logAction(loc("Port forwarding", "Port yönlendirme", "端口转发"), restoreRes.message, false)
                                }
                            } finally {
                                isApplyingNetwork = false
                            }
                        }
                    }
                } else {
                    showFeedback(result.message)
                }
            } else {
                showFeedback(result.message, isError = true)
                logAction(loc("Port forwarding", "Port yönlendirme", "端口转发"), result.message, false)
            }
            isApplyingNetwork = false
        }
    }

    fun saveStaticRoutesAction(
        rules: List<NetworkPolicyManager.StaticRouteRule>,
        offerUndo: Boolean = true,
    ) {
        if (!isApplyingNetwork) scope.launch {
            isApplyingNetwork = true
            val prevRules = networkState?.staticRoutes.orEmpty()
            val result = NetworkPolicyManager.saveStaticRoutes(rules)
            if (result.success) {
                NetworkPolicyManager.read()?.let { networkState = it }
                logAction(
                    loc("Static routes", "Statik rotalar", "静态路由"),
                    loc("${rules.size} routes saved", "${rules.size} rota kaydedildi", "${rules.size} 条路由已保存"),
                    true,
                )
                val deletedIdx = if (offerUndo && rules.size == prevRules.size - 1) {
                    prevRules.indices.firstOrNull { i ->
                        prevRules.filterIndexed { j, _ -> j != i } == rules
                    }
                } else null
                if (deletedIdx != null) {
                    val deletedRule = prevRules[deletedIdx]
                    val prevOccurrences = prevRules.count { it == deletedRule }
                    showUndoFeedback(loc("Static route deleted.", "Statik rota silindi.", "静态路由已删除。")) {
                        if (isApplyingNetwork) {
                            showFeedback(
                                loc(
                                    "Could not restore static route while another network operation is running.",
                                    "Başka bir ağ işlemi sürerken statik rota geri alınamadı.",
                                    "另一个网络操作正在进行，无法恢复静态路由。",
                                ),
                                isError = true,
                            )
                            return@showUndoFeedback
                        }
                        isApplyingNetwork = true
                        scope.launch {
                            try {
                                val latestState = NetworkPolicyManager.read()
                                if (latestState == null) {
                                    showFeedback(
                                        loc(
                                            "Could not read latest static routes; undo not applied.",
                                            "Güncel statik rotalar okunamadı; geri alma uygulanmadı.",
                                            "无法读取最新静态路由；未执行撤销。",
                                        ),
                                        isError = true,
                                    )
                                    return@launch
                                }
                                val latest = latestState.staticRoutes
                                val merged = latest.toMutableList().apply {
                                    if (count { it == deletedRule } < prevOccurrences) {
                                        add(deletedIdx.coerceIn(0, size), deletedRule)
                                    }
                                }
                                if (merged.size == latest.size) {
                                    showFeedback(loc("Static route is already present.", "Statik rota zaten mevcut.", "静态路由已存在。"), isError = true)
                                    return@launch
                                }
                                val restoreRes = NetworkPolicyManager.saveStaticRoutes(merged)
                                if (restoreRes.success) {
                                    NetworkPolicyManager.read()?.let { networkState = it }
                                    logAction(
                                        loc("Static routes", "Statik rotalar", "静态路由"),
                                        loc("Route restored", "Rota geri alındı", "路由已恢复"),
                                        true,
                                    )
                                    showFeedback(loc("Static route restored.", "Statik rota geri yüklendi.", "静态路由已恢复。"))
                                } else {
                                    showFeedback(restoreRes.message, isError = true)
                                    logAction(loc("Static routes", "Statik rotalar", "静态路由"), restoreRes.message, false)
                                }
                            } finally {
                                isApplyingNetwork = false
                            }
                        }
                    }
                } else {
                    showFeedback(result.message)
                }
            } else {
                showFeedback(result.message, isError = true)
                logAction(loc("Static routes", "Statik rotalar", "静态路由"), result.message, false)
            }
            isApplyingNetwork = false
        }
    }

    fun openSystemSection(sub: SystemSubScreen) {
        selectedClientMac = null
        fallbackSelectedClient = null
        requestedSystemSubScreen = sub
        selectedDestination = Destination.System.ordinal
    }

    fun toggleHotspotAction(action: String) {
        if (!isTogglingHotspot) scope.launch {
            isTogglingHotspot = true
            val res = CoreWebPanelManager.toggleHotspot(action)
            val msg = res.message ?: res.error ?: if (res.ok) {
                when (action) {
                    "start" -> loc("Hotspot started.", "Hotspot başlatıldı.", "热点已启动。")
                    "restart" -> loc("Hotspot restarted.", "Hotspot yeniden başlatıldı.", "热点已重启。")
                    else -> loc("Hotspot stopped.", "Hotspot durduruldu.", "热点已停止。")
                }
            } else {
                loc("Hotspot action failed.", "Hotspot işlemi başarısız.", "热点操作失败。")
            }
            showFeedback(msg, isError = !res.ok)
            CoreWebPanelManager.fetchStatus()?.let { webPanelStatus = it }
            CoreWebPanelManager.fetchHotspotBootStatus()?.let { hotspotBootStatus = it }
            CoreWebPanelManager.fetchAudit()?.let { auditEntries = it }
            val refreshedScan = RootDiagnostics.scan()
            scanResult = refreshedScan.copy(
                hotspotClients = mergeKnownDevices(
                    context,
                    refreshedScan.hotspotClients,
                    discoverySucceeded = refreshedScan.rootGranted,
                    daemonKnown = refreshedScan.daemonKnownDevices,
                ),
            )
            if (refreshedScan.rootGranted) {
                hotspotInfo = HotspotConfigManager.read(refreshedScan.hotspotInterfaceName)
                networkState = NetworkPolicyManager.read()
            }
            isTogglingHotspot = false
        }
    }

    fun createAndCopyQuickVoucher(enablePortalIfNeeded: Boolean) {
        if (!isApplyingNetwork) scope.launch {
            isApplyingNetwork = true
            try {
                val currentPortal = (networkState ?: NetworkPolicyManager.read() ?: NetworkPolicyManager.NetworkState()).portal
                if (currentPortal.vouchers.size >= NetworkPolicyManager.MAX_PORTAL_VOUCHERS) {
                    showFeedback(
                        loc(
                            "Maximum ${NetworkPolicyManager.MAX_PORTAL_VOUCHERS} vouchers allowed.",
                            "En fazla ${NetworkPolicyManager.MAX_PORTAL_VOUCHERS} erişim kodu eklenebilir.",
                            "最多允许添加 ${NetworkPolicyManager.MAX_PORTAL_VOUCHERS} 个访问码。",
                        ),
                        isError = true,
                    )
                    return@launch
                }
                val nextMode = if (currentPortal.mode == NetworkPolicyManager.PortalMode.CLICKTHROUGH) {
                    NetworkPolicyManager.PortalMode.BOTH
                } else {
                    currentPortal.mode
                }
                val code = NetworkPolicyManager.generateVoucherCode()
                val voucher = NetworkPolicyManager.PortalVoucher(
                    code = code,
                    label = loc("Quick guest", "Hızlı misafir", "快速访客"),
                    durationMinutes = 60,
                    maxUses = 1,
                    enabled = true,
                )
                val updatedPortal = currentPortal.copy(
                    enabled = if (enablePortalIfNeeded) true else currentPortal.enabled,
                    mode = if (enablePortalIfNeeded) nextMode else currentPortal.mode,
                    vouchers = currentPortal.vouchers + voucher,
                )
                val res = NetworkPolicyManager.savePortal(updatedPortal)
                if (res.success) {
                    NetworkPolicyManager.read()?.let { networkState = it }
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(loc("Pocket Router Guest Code", "Pocket Router Misafir Kodu", "Pocket Router 访客码"), code))
                    logAction(loc("Quick guest code", "Hızlı misafir kodu", "快速访客码"), loc("1 use · 60 min", "1 kullanım · 60 dk", "1 次 · 60 分钟"), true)
                    showFeedback(loc("Guest code active & copied: $code (60 min)", "Misafir kodu etkin ve kopyalandı: $code (60 dk)", "访客码已生效并复制：$code（60 分钟）"))
                } else {
                    showFeedback(res.message, isError = true)
                    logAction(loc("Quick guest code", "Hızlı misafir kodu", "快速访客码"), res.message, false)
                }
            } finally {
                isApplyingNetwork = false
            }
        }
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
        val daemonEv = UnknownClientManager.readDaemonEvents()
        daemonEvents = daemonEv.recent
        daemonAutoBlockedMacs = daemonEv.autoBlocked
        UnknownClientManager.notifyDaemonEvents(context, daemonEv.recent, deviceNames)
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
            localAutoBlockedMacs = UnknownClientManager.peekAutoBlocked(context)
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
                    daemonKnown = scan.daemonKnownDevices,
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
                    RateLimitResult(true, loc("Speed profile is managed by the daemon.", "Hız profili daemon tarafından yönetiliyor.", "速率配置由守护进程管理。"))
                }
                if (!applied.success) {
                    showFeedback(
                        loc(
                            "Could not migrate speed rule for ${client.displayName ?: client.address}: ${applied.message}",
                            "${client.displayName ?: client.address} hız kuralı taşınamadı: ${applied.message}",
                            "无法迁移 ${client.displayName ?: client.address} 的速率规则：${applied.message}",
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
            if (live != null) telemetry.applySnapshot(live) else telemetry.updatePolicyStates(QuotaManager.readAllOrNull())
            if (scanned.rootGranted) {
                ttlState = TtlManager.probeAndReadStatus(
                    scanned.hotspotInterfaceName,
                    context.applicationInfo.nativeLibraryDir,
                )
                NetworkPolicyManager.read()?.let { networkState = it }
                hotspotInfo = HotspotConfigManager.read(scanned.hotspotInterfaceName)
                deviceHealth = CoreWebPanelManager.fetchDeviceHealth()
                    ?: CoreWebPanelManager.readLocalBatteryFallback(context)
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
                    if (!activeActionSnackbar) {
                        val myGen = ++actionSnackbarGen
                        activeActionSnackbar = true
                        try {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val res = snackbarHostState.showSnackbar(
                                message = scanError,
                                actionLabel = loc("Retry", "Tekrar dene", "重试"),
                                withDismissAction = true,
                                duration = SnackbarDuration.Indefinite,
                            )
                            if (res == SnackbarResult.ActionPerformed && !isScanning) {
                                scanAndRefreshPolicies()
                            }
                        } finally {
                            if (actionSnackbarGen == myGen) {
                                activeActionSnackbar = false
                            }
                        }
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            showFeedback(error.localizedMessage ?: loc("Could not refresh devices.", "Cihazlar yenilenemedi.", "无法刷新设备。"), isError = true)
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
            var pollTick = 0
            while (true) {
                if (pollTick % 2 == 0 && (deviceHealth == null || Destination.entries[selectedDestination] == Destination.Router)) {
                    deviceHealth = CoreWebPanelManager.fetchDeviceHealth()
                        ?: CoreWebPanelManager.readLocalBatteryFallback(context)
                }
                pollTick++
                CoreWebPanelManager.fetchStatus()?.let { st ->
                    webPanelStatus = st
                    if (hotspotBootStatus == null) {
                        CoreWebPanelManager.fetchHotspotBootStatus()?.let { hotspotBootStatus = it }
                    }
                    if (lastWebMutationRevision == 0L) {
                        lastWebMutationRevision = st.mutationRevision
                        CoreWebPanelManager.fetchDeviceNames()?.let { remoteNames ->
                            deviceNames = remoteNames
                            saveDeviceNames(context, remoteNames)
                        }
                        fallbackSelectedClient = fallbackSelectedClient?.let { it.copy(customName = deviceNames[it.mac.lowercase()]) }
                    } else if (st.mutationRevision != lastWebMutationRevision) {
                        lastWebMutationRevision = st.mutationRevision
                        CoreWebPanelManager.fetchHotspotBootStatus()?.let { hotspotBootStatus = it }
                        CoreWebPanelManager.fetchDeviceNames()?.let { remoteNames ->
                            deviceNames = remoteNames
                            saveDeviceNames(context, remoteNames)
                        }
                        fallbackSelectedClient = fallbackSelectedClient?.let { it.copy(customName = deviceNames[it.mac.lowercase()]) }
                        telemetry.updatePolicyStates(QuotaManager.readAllOrNull())
                        globalPolicyState = GlobalPolicyManager.read()
                        NetworkPolicyManager.read()?.let { networkState = it }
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

    LaunchedEffect(selectedDestination, scanResult?.rootGranted) {
        if (Destination.entries[selectedDestination] == Destination.Router && scanResult?.rootGranted == true) {
            deviceHealth = CoreWebPanelManager.fetchDeviceHealth()
                ?: CoreWebPanelManager.readLocalBatteryFallback(context)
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
                    if (!isUpdatingHotspotBoot && !isTogglingHotspot) {
                        CoreWebPanelManager.fetchHotspotBootStatus()?.let { hotspotBootStatus = it }
                    }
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
                    if (written) loc("Usage CSV file saved.", "Kullanım CSV dosyası kaydedildi.", "用量 CSV 文件已保存。")
                    else loc("Could not write CSV.", "CSV yazılamadı.", "无法写入 CSV。"),
                    isError = !written,
                )
            } else if (kind == "backup") {
                val document = pendingBackupDocument
                pendingBackupDocument = null
                val result = if (document == null) {
                    BackupManager.Result(false, loc("Could not prepare backup document.", "Yedek belgesi hazırlanamadı.", "无法准备备份文档。"))
                } else {
                    BackupManager.writeDocumentTo(context, document, target)
                }
                showFeedback(result.message, isError = !result.success)
                logAction(loc("Export backup", "Yedek dışa aktar", "导出备份"), result.message, result.success)
            }
        }
    }
    fun applyBackupRestore(preview: BackupManager.BackupPreview) {
        scope.launch {
            isBackupBusy = true
            val result = BackupManager.restore(context, preview.document)
            if (result.success) {
                deviceNames = loadSavedDeviceNames(context)
                localAutoBlockedMacs = UnknownClientManager.peekAutoBlocked(context)
                telemetry.updatePolicyStates(QuotaManager.readAllOrNull())
                globalPolicyState = GlobalPolicyManager.read()
                UsageHistory.read()?.let { usageHistorySnapshot = it }
                rateLimits = loadSavedRateLimits(context)
                unknownBlockEnabled = UnknownClientManager.isBlockEnabled(context)
                if (scanResult?.rootGranted == true) {
                    ttlState = TtlManager.probeAndReadStatus(
                        scanResult?.hotspotInterfaceName,
                        context.applicationInfo.nativeLibraryDir,
                    )
                    NetworkPolicyManager.read()?.let { networkState = it }
                    hotspotInfo = HotspotConfigManager.read(scanResult?.hotspotInterfaceName)
                }
                fallbackSelectedClient = fallbackSelectedClient?.let { it.copy(customName = deviceNames[it.mac.lowercase()]) }
                showFeedback(result.message)
                logAction(loc("Restore backup", "Yedek geri yükle", "恢复备份"), result.message, true)
            } else {
                showFeedback(result.message, isError = true)
                logAction(loc("Restore backup", "Yedek geri yükle", "恢复备份"), result.message, false)
            }
            isBackupBusy = false
        }
    }

    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBackupBusy = true
            val displayName = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull().orEmpty()
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            val (preview, err) = BackupManager.preview(displayName, text)
            isBackupBusy = false
            if (preview == null) {
                val msg = err ?: loc("Selected file is not a valid Pocket Router backup.", "Seçilen dosya geçerli bir Pocket Router yedeği değil.", "所选文件不是有效的 Pocket Router 备份。")
                showFeedback(msg, isError = true)
                logAction(loc("Restore backup", "Yedek geri yükle", "恢复备份"), msg, false)
            } else {
                pendingBackupPreview = preview
            }
        }
    }

    val routerScrollState = rememberScrollState()
    val devicesListState = rememberLazyListState()
    val systemScrollState = rememberScrollState()
    val motionScheme = MaterialTheme.motionScheme
    val hotspotClientsWithNames = remember(scanResult?.hotspotClients, deviceNames) {
        scanResult?.hotspotClients.orEmpty().map { client ->
            client.copy(customName = deviceNames[client.mac.lowercase()] ?: deviceNames[client.mac])
        }
    }
    val activeSelectedClient = remember(selectedClientMac, hotspotClientsWithNames, fallbackSelectedClient, deviceNames) {
        val mac = selectedClientMac?.lowercase() ?: return@remember null
        hotspotClientsWithNames.firstOrNull { it.mac.equals(mac, ignoreCase = true) }
            ?: fallbackSelectedClient?.takeIf { it.mac.equals(mac, ignoreCase = true) }
                ?.let { it.copy(customName = deviceNames[mac] ?: it.customName) }
    }
    val autoBlockedMacs = remember(localAutoBlockedMacs, daemonAutoBlockedMacs) {
        localAutoBlockedMacs + daemonAutoBlockedMacs
    }

    BackHandler(enabled = activeSelectedClient != null) {
        selectedClientMac = null
        fallbackSelectedClient = null
    }
    val onlineClientCount = remember(scanResult?.hotspotClients) {
        scanResult?.hotspotClients?.count { it.isPresenceKnown && it.isOnline } ?: 0
    }
    val attentionDeviceCount = remember(autoBlockedMacs, hotspotClientsWithNames, telemetry.policyStates) {
        hotspotClientsWithNames.count {
            val mac = it.mac.lowercase()
            mac in autoBlockedMacs && telemetry.policyStates[mac]?.blocked == true
        }
    }
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isExpandedWindow = screenWidthDp >= 840
    val isMediumWindow = screenWidthDp in 600..839
    val railState = rememberWideNavigationRailState()

    fun onSelectTopDestination(index: Int, destination: Destination) {
        val selected = selectedDestination == index
        if (selected && activeSelectedClient == null) {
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
            selectedClientMac = null
            fallbackSelectedClient = null
            selectedDestination = index
        }
    }

    @Composable
    fun DestinationNavIcon(destination: Destination, selected: Boolean) {
        val icon = if (selected) destination.selectedIcon else destination.unselectedIcon
        if (destination == Destination.Devices && attentionDeviceCount > 0) {
            BadgedBox(
                badge = {
                    Badge {
                        Text(if (attentionDeviceCount > 99) "99+" else attentionDeviceCount.toString())
                    }
                },
            ) {
                Icon(
                    icon,
                    contentDescription = loc(
                        "$attentionDeviceCount auto-blocked device(s) awaiting review",
                        "$attentionDeviceCount otomatik engellenen cihaz inceleme bekliyor",
                        "$attentionDeviceCount 台自动阻止的设备待处理",
                    ),
                )
            }
        } else {
            Icon(icon, contentDescription = null)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            AnimatedVisibility(
                visible = activeSelectedClient == null && !isExpandedWindow,
                enter = expandVertically(animationSpec = motionScheme.fastSpatialSpec()) + fadeIn(animationSpec = motionScheme.fastEffectsSpec()),
                exit = shrinkVertically(animationSpec = motionScheme.fastSpatialSpec()) + fadeOut(animationSpec = motionScheme.fastEffectsSpec()),
            ) {
                ShortNavigationBar(
                    arrangement = if (isMediumWindow) ShortNavigationBarArrangement.Centered else ShortNavigationBarArrangement.EqualWeight,
                ) {
                    Destination.entries.forEachIndexed { index, destination ->
                        val selected = selectedDestination == index
                        ShortNavigationBarItem(
                            selected = selected,
                            onClick = { onSelectTopDestination(index, destination) },
                            iconPosition = if (isMediumWindow) NavigationItemIconPosition.Start else NavigationItemIconPosition.Top,
                            icon = { DestinationNavIcon(destination, selected) },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            if (isExpandedWindow && activeSelectedClient == null) {
                val railExpanded = railState.targetValue == WideNavigationRailValue.Expanded
                WideNavigationRail(
                    state = railState,
                    colors = WideNavigationRailDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    modifier = Modifier.fillMaxHeight(),
                    header = {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    if (railExpanded) railState.collapse() else railState.expand()
                                }
                            },
                            modifier = Modifier.padding(start = 24.dp),
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(
                                if (railExpanded) Icons.AutoMirrored.Outlined.MenuOpen else Icons.Outlined.Menu,
                                contentDescription = if (railExpanded) {
                                    loc("Collapse navigation", "Menüyü daralt", "收起导航")
                                } else {
                                    loc("Expand navigation", "Menüyü genişlet", "展开导航")
                                },
                            )
                        }
                    },
                ) {
                    Destination.entries.forEachIndexed { index, destination ->
                        val selected = selectedDestination == index
                        WideNavigationRailItem(
                            selected = selected,
                            onClick = { onSelectTopDestination(index, destination) },
                            icon = { DestinationNavIcon(destination, selected) },
                            label = { Text(destination.label) },
                            railExpanded = railExpanded,
                        )
                    }
                }
            }
            AnimatedContent(
                targetState = Destination.entries[selectedDestination],
                modifier = Modifier.weight(1f).fillMaxHeight(),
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
                deviceHealth = deviceHealth,
                hotspotBootStatus = hotspotBootStatus,
                isTogglingHotspot = isTogglingHotspot,
                onlineClientCount = onlineClientCount,
                speedUnit = speedUnit,
                webPasswordConfigured = webPasswordConfigured,
                isApplyingNetwork = isApplyingNetwork,
                onNavigateSystem = ::openSystemSection,
                onToggleHotspot = ::toggleHotspotAction,
                onOpenHotspotSettings = {
                    if (!HotspotConfigManager.openSystemHotspotSettings(context)) {
                        showFeedback(loc("Could not open Android hotspot settings.", "Android hotspot ayarları açılamadı.", "无法打开 Android 热点设置。"), isError = true)
                    }
                },
                onCopyWifiPassword = { passphrase ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText(loc("Wi-Fi Password", "Wi-Fi Parolası", "Wi-Fi 密码"), passphrase)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        clip.description.extras = PersistableBundle().apply {
                            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                        }
                    }
                    clipboard.setPrimaryClip(clip)
                    showFeedback(loc("Wi-Fi password copied.", "Wi-Fi parolası kopyalandı.", "Wi-Fi 密码已复制。"))
                },
                onFeedback = ::showFeedback,
                onToggleWebPanel = { enable ->
                    scope.launch {
                        val (ok, st) = CoreWebPanelManager.updateConfig(enabled = enable)
                        webPanelStatus = st
                        if (!ok) {
                            showFeedback(st.error ?: loc("Could not update web panel.", "Web paneli güncellenemedi.", "无法更新 Web 面板。"), isError = true)
                        } else {
                            showFeedback(
                                if (enable) loc("Web panel started.", "Web paneli başlatıldı.", "Web 面板已启动。")
                                else loc("Web panel stopped.", "Web paneli durduruldu.", "Web 面板已停止。"),
                            )
                        }
                    }
                },
                onQuickVoucher = {
                    val currentPortal = networkState?.portal ?: NetworkPolicyManager.PortalPolicy()
                    val acceptsVoucher = currentPortal.enabled &&
                        (currentPortal.mode == NetworkPolicyManager.PortalMode.VOUCHER || currentPortal.mode == NetworkPolicyManager.PortalMode.BOTH)
                    if (acceptsVoucher) {
                        createAndCopyQuickVoucher(enablePortalIfNeeded = false)
                    } else {
                        showQuickVoucherPortalDialog = true
                    }
                },
                onCopyWebUrl = { url ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(loc("Pocket Router Web Panel", "Pocket Router Web Paneli", "Pocket Router Web 面板"), url))
                    showFeedback(loc("Admin URL copied: $url", "Yönetim adresi kopyalandı: $url", "管理地址已复制：$url"))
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
                selectedClient = activeSelectedClient,
                onOpenClient = { client ->
                    selectedClientMac = client.mac.lowercase()
                    fallbackSelectedClient = client
                },
                onCloseClient = {
                    selectedClientMac = null
                    fallbackSelectedClient = null
                },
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
                            showFeedback(loc("Speed limit updated.", "Hız sınırı güncellendi.", "限速已更新。"))
                            logAction(loc("Speed limit", "Hız sınırı", "限速"), "$mac · ↓${macConfig.downloadMbps} / ↑${macConfig.uploadMbps} ${loc("Mbps", "Mbit/s", "Mbps")}", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Speed limit", "Hız sınırı", "限速"), "$mac · ${result.message}", false)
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
                            RateLimitResult(false, loc("Device MAC address is required to hand the rule off to the daemon.", "Kuralı daemon'a devretmek için cihazın MAC adresi gerekli.", "将规则移交给守护进程需要设备 MAC 地址。"))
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
                            showFeedback(loc("Speed limit removed.", "Hız sınırı kaldırıldı.", "限速已移除。"))
                            logAction(loc("Speed limit removed", "Hız sınırı kaldırıldı", "限速已移除"), mac, true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Failed to remove speed limit", "Hız sınırı kaldırılamadı", "移除限速失败"), "$mac · ${result.message}", false)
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
                            val actionNote = if (action == QuotaAction.THROTTLE) "${action.label} · ${throttleMbps.coerceIn(1, 1000)} ${loc("Mbps", "Mbit/s", "Mbps")}" else action.label
                            showFeedback(loc("Quota saved (${period.label} · $actionNote).", "Kota kaydedildi (${period.label} · $actionNote).", "配额已保存（${period.label} · $actionNote）。"))
                            logAction(loc("Device quota", "Cihaz kotası", "设备配额"), "$mac · ${formatBytes(quotaBytes)} (${period.label} · $actionNote)", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device quota", "Cihaz kotası", "设备配额"), "$mac · ${result.message}", false)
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
                            showFeedback(loc("Period counter reset; total usage preserved.", "Dönem sayacı sıfırlandı; toplam kullanım korundu.", "周期计数已重置；总用量已保留。"))
                            logAction(loc("Quota counter reset", "Kota sayacı sıfırlandı", "配额计数已重置"), macAddress.lowercase(), true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Quota counter reset", "Kota sayacı sıfırlama", "配额计数已重置"), "${macAddress.lowercase()} · ${result.message}", false)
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
                                logAction(loc("Device quota removed", "Cihaz kotası kaldırıldı", "设备配额已移除"), mac, true)
                                showUndoFeedback(loc("Quota removed.", "Kota kaldırıldı.", "配额已移除。")) {
                                    if (isApplyingRateLimit) {
                                        showFeedback(
                                            loc(
                                                "Could not restore quota while another policy update is running.",
                                                "Başka bir politika güncellemesi sürerken kota geri alınamadı.",
                                                "另一项策略更新正在进行，无法恢复配额。",
                                            ),
                                            isError = true,
                                        )
                                        return@showUndoFeedback
                                    }
                                    isApplyingRateLimit = true
                                    scope.launch {
                                        try {
                                            val latestAll = QuotaManager.readAllOrNull()
                                            if (latestAll == null) {
                                                showFeedback(
                                                    loc(
                                                        "Could not read current device policies; quota undo not applied.",
                                                        "Güncel cihaz politikaları okunamadı; kota geri alma uygulanmadı.",
                                                        "无法读取当前设备策略；未执行配额撤销。",
                                                    ),
                                                    isError = true,
                                                )
                                                return@launch
                                            }
                                            val latestState = latestAll[mac]
                                            if (latestState != null && latestState.quotaBytes > 0L) {
                                                showFeedback(
                                                    loc(
                                                        "A quota is already configured for this device; undo not applied.",
                                                        "Bu cihaz için zaten bir kota tanımlı; geri alma uygulanmadı.",
                                                        "此设备已配置配额；未执行撤销。",
                                                    ),
                                                    isError = true,
                                                )
                                                return@launch
                                            }
                                            val currentSpeed = rateLimits[mac] ?: latestState?.rateLimit
                                            val restored = QuotaManager.setQuota(
                                                quota.interfaceName,
                                                address,
                                                mac,
                                                quota.quotaBytes,
                                                currentSpeed,
                                                tcPreference,
                                                quota.quotaPeriod,
                                                quota.quotaAction,
                                                quota.customPeriodStartDate,
                                                quota.customPeriodEndDate,
                                            )
                                            if (restored.success) {
                                                telemetry.updatePolicyStates(QuotaManager.readAllOrNull())
                                                showFeedback(loc("Quota restored.", "Kota geri yüklendi.", "配额已恢复。"))
                                            } else {
                                                showFeedback(restored.message, isError = true)
                                            }
                                        } finally {
                                            isApplyingRateLimit = false
                                        }
                                    }
                                }
                            } else {
                                showFeedback(result.message, isError = true)
                                logAction(loc("Failed to remove device quota", "Cihaz kotası kaldırılamadı", "移除设备配额失败"), "$mac · ${result.message}", false)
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
                            val undoGen = ++accessPolicyGen
                            telemetry.updatePolicyStates(QuotaManager.readAllOrNull())
                            val displayName = client.displayName ?: client.address
                            logAction(
                                if (blocked) loc("Device blocked", "Cihaz engellendi", "设备已阻止") else loc("Device unblocked", "Cihaz engeli kaldırıldı", "设备已解除阻止"),
                                client.displayName ?: client.mac,
                                true,
                            )
                            if (blocked) {
                                showUndoFeedback(
                                    loc(
                                        "$displayName internet access cut off.",
                                        "$displayName internet erişimi kesildi.",
                                        "$displayName 的网络访问已切断。",
                                    ),
                                ) {
                                    if (isApplyingRateLimit) {
                                        showFeedback(
                                            loc(
                                                "Could not undo block while another policy update is running.",
                                                "Başka bir politika güncellemesi sürerken engel geri alınamadı.",
                                                "另一项策略更新正在进行，无法撤销阻止。",
                                            ),
                                            isError = true,
                                        )
                                        return@showUndoFeedback
                                    }
                                    if (accessPolicyGen != undoGen) {
                                        showFeedback(
                                            loc(
                                                "Access policy changed since this block; undo not applied.",
                                                "Bu engelden sonra erişim politikası değişti; geri alma uygulanmadı.",
                                                "此阻止后访问策略已更改；未执行撤销。",
                                            ),
                                            isError = true,
                                        )
                                        return@showUndoFeedback
                                    }
                                    isApplyingRateLimit = true
                                    scope.launch {
                                        try {
                                            val latestAll = QuotaManager.readAllOrNull()
                                            if (latestAll == null) {
                                                showFeedback(
                                                    loc(
                                                        "Could not read current device policies; block undo not applied.",
                                                        "Güncel cihaz politikaları okunamadı; engel geri alma uygulanmadı.",
                                                        "无法读取当前设备策略；未执行阻止撤销。",
                                                    ),
                                                    isError = true,
                                                )
                                                return@launch
                                            }
                                            val latest = latestAll[client.mac.lowercase()]
                                            if (latest == null || !latest.blocked || latest.isTimedBlocked) {
                                                showFeedback(
                                                    loc(
                                                        "Original manual block is no longer active; undo not applied.",
                                                        "İlk manuel engel artık aktif değil; geri alma uygulanmadı.",
                                                        "原始手动阻止已不再有效；未执行撤销。",
                                                    ),
                                                    isError = true,
                                                )
                                                return@launch
                                            }
                                            val undoResult = QuotaManager.setBlocked(
                                                interfaceName,
                                                client.address,
                                                client.mac,
                                                false,
                                                tcPreference,
                                            )
                                            if (undoResult.success) {
                                                accessPolicyGen++
                                                telemetry.updatePolicyStates(QuotaManager.readAllOrNull())
                                                showFeedback(
                                                    loc(
                                                        "$displayName internet access restored.",
                                                        "$displayName internet erişimi geri açıldı.",
                                                        "$displayName 的网络访问已恢复。",
                                                    ),
                                                )
                                                logAction(loc("Device block undone", "Cihaz engeli geri alındı", "设备阻止已撤销"), client.displayName ?: client.mac, true)
                                            } else {
                                                showFeedback(undoResult.message, isError = true)
                                            }
                                        } finally {
                                            isApplyingRateLimit = false
                                        }
                                    }
                                }
                            } else {
                                UnknownClientManager.clearAutoBlocked(context, client.mac)
                                localAutoBlockedMacs = UnknownClientManager.peekAutoBlocked(context)
                                daemonAutoBlockedMacs = daemonAutoBlockedMacs - client.mac.lowercase()
                                showFeedback(
                                    loc(
                                        "$displayName internet access enabled.",
                                        "$displayName internet erişimi açıldı.",
                                        "$displayName 的网络访问已启用。",
                                    ),
                                )
                            }
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Access change", "Erişim değişikliği", "访问变更"), "${client.mac} · ${result.message}", false)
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
                        logAction(loc("Kick from Wi-Fi (L2)", "Wi-Fi'dan at (L2)", "从 Wi-Fi 踢出（L2）"), "${client.displayName ?: client.mac} · ${result.message}", result.success)
                        isApplyingRateLimit = false
                    }
                },
                onCancelKickClient = { client ->
                    if (!isApplyingRateLimit) scope.launch {
                        isApplyingRateLimit = true
                        val result = HotspotConfigManager.cancelKickClientL2(client.mac)
                        telemetry.activeL2Kicks = HotspotConfigManager.listActiveL2Kicks()
                        showFeedback(result.message, isError = !result.success)
                        logAction(loc("Cancel L2 kick", "L2 uzaklaştırma iptal", "取消 L2 踢出"), "${client.displayName ?: client.mac} · ${result.message}", result.success)
                        isApplyingRateLimit = false
                    }
                },
                onSetTimedBlock = { client, blockUntilEpoch, tcPreference ->
                    val interfaceName = scanResult?.hotspotInterfaceName
                    if (!isApplyingRateLimit && interfaceName != null) scope.launch {
                        isApplyingRateLimit = true
                        val result = QuotaManager.setTimedBlock(interfaceName, client.address, client.mac, tcPreference, blockUntilEpoch)
                        if (result.success) {
                            accessPolicyGen++
                            telemetry.updatePolicyStates(QuotaManager.readAllOrNull())
                            val label = if (blockUntilEpoch > 0L) {
                                val untilText = java.text.SimpleDateFormat("HH:mm", AppLocale.locale()).format(java.util.Date(blockUntilEpoch * 1000L))
                                loc(
                                    "${client.displayName ?: client.address} blocked until $untilText.",
                                    "${client.displayName ?: client.address} $untilText saatine kadar engellendi.",
                                    "${client.displayName ?: client.address} 已阻止，直到 $untilText。",
                                )
                            } else {
                                loc(
                                    "Timed block removed for ${client.displayName ?: client.address}.",
                                    "${client.displayName ?: client.address} süreli engeli kaldırıldı.",
                                    "${client.displayName ?: client.address} 的限时阻止已移除。",
                                )
                            }
                            showFeedback(label)
                            logAction(loc("Timed block", "Süreli engelleme", "限时阻止"), label, true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Timed block", "Süreli engelleme", "限时阻止"), "${client.mac} · ${result.message}", false)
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
                                    "时间表已保存（${rules.schedule.startTime}–${rules.schedule.endTime}）。",
                                )
                                else loc("Schedule disabled.", "Zaman planı kapatıldı.", "时间表已停用。"),
                            )
                            logAction(
                                loc("Schedule", "Zaman planı", "时间表"),
                                if (rules.schedule.enabled) "${client.mac} · ${rules.schedule.startTime}–${rules.schedule.endTime}"
                                else "${client.mac} · ${loc("off", "kapalı", "关闭")}",
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Schedule", "Zaman planı", "时间表"), "${client.mac} · ${result.message}", false)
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
                            logAction(loc("Device DNS", "Cihaz DNS", "设备 DNS"), "${override.mac} · ${override.mode.label}", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device DNS", "Cihaz DNS", "设备 DNS"), "${override.mac} · ${result.message}", false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveClientDnsFilter = { mac, policy ->
                    saveClientDnsFilterAction(mac, policy)
                },
                onSaveClientQos = { mac, priority ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.setClientQos(mac, priority)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(loc("Device QoS", "Cihaz QoS", "设备 QoS"), "$mac · ${priority.label}", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device QoS", "Cihaz QoS", "设备 QoS"), "$mac · ${result.message}", false)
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
                            logAction(loc("Device VPN", "Cihaz VPN", "设备 VPN"), "$mac · ${action.label}", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device VPN", "Cihaz VPN", "设备 VPN"), "$mac · ${result.message}", false)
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
                            logAction(loc("Device group", "Cihaz grubu", "设备分组"), "$mac · ${groupId ?: loc("none", "yok", "无")}", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device group", "Cihaz grubu", "设备分组"), "$mac · ${result.message}", false)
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
                            logAction(loc("Device allowlist", "Cihaz allowlist", "设备白名单"), "$mac · ${if (enabled) loc("on", "açık", "开启") else loc("off", "kapalı", "关闭")}", true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device allowlist", "Cihaz allowlist", "设备白名单"), "$mac · ${result.message}", false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveFirewall = { updatedFirewall ->
                    if (!isApplyingNetwork && pendingFirewallRestore == null) scope.launch {
                        isApplyingNetwork = true
                        try {
                            val result = NetworkPolicyManager.saveFirewall(updatedFirewall)
                            if (result.success) {
                                NetworkPolicyManager.read()?.let { networkState = it }
                                showFeedback(result.message)
                                logAction(
                                    loc("Firewall", "Güvenlik duvarı", "防火墙"),
                                    loc("${updatedFirewall.rules.size} rules saved", "${updatedFirewall.rules.size} kural kaydedildi", "${updatedFirewall.rules.size} 条规则已保存"),
                                    true,
                                )
                            } else {
                                if (pendingFirewallRestore != null) {
                                    pendingFirewallRestore = null
                                    showFeedback(
                                        loc(
                                            "Delete failed; pending undo was not applied: ${result.message}",
                                            "Silme başarısız oldu; bekleyen geri alma uygulanmadı: ${result.message}",
                                            "删除失败；待处理的撤销未应用：${result.message}",
                                        ),
                                        isError = true,
                                    )
                                } else {
                                    showFeedback(result.message, isError = true)
                                }
                                logAction(loc("Firewall", "Güvenlik duvarı", "防火墙"), result.message, false)
                            }
                        } finally {
                            isApplyingNetwork = false
                        }
                    }
                },
                onRestoreFirewallRule = { rule, insertIndex, expectedOccurrences ->
                    if (!isApplyingNetwork) {
                        startFirewallRestore(rule, insertIndex, expectedOccurrences)
                    } else {
                        pendingFirewallRestore = Triple(rule, insertIndex, expectedOccurrences)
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
                        logAction(loc("Device TTL", "Cihaz TTL", "设备 TTL"), "${override.macAddress} · ${result.message}", result.success)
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
                onUndoFeedback = ::showUndoFeedback,
                autoBlockedMacs = autoBlockedMacs,
                onSaveDeviceName = { mac, name ->
                    val cleanedName = name?.trim()?.takeIf(String::isNotEmpty)?.take(40)
                    val normMac = mac.lowercase()
                    deviceNames = deviceNames.toMutableMap().apply {
                        if (cleanedName == null) {
                            remove(mac)
                            remove(normMac)
                        } else {
                            put(normMac, cleanedName)
                        }
                    }
                    saveDeviceName(context, normMac, cleanedName)
                    fallbackSelectedClient = fallbackSelectedClient?.let {
                        if (it.mac.equals(normMac, ignoreCase = true)) it.copy(customName = cleanedName) else it
                    }
                    scope.launch { CoreWebPanelManager.syncDeviceName(normMac, cleanedName) }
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
                hotspotBootStatus = hotspotBootStatus,
                isUpdatingHotspotBoot = isUpdatingHotspotBoot,
                isTogglingHotspot = isTogglingHotspot,
                onSaveHotspotBoot = { enabled, delaySeconds ->
                    if (!isUpdatingHotspotBoot) scope.launch {
                        isUpdatingHotspotBoot = true
                        val (ok, st) = CoreWebPanelManager.updateHotspotBootConfig(
                            autoStartOnBoot = enabled,
                            delaySeconds = delaySeconds,
                        )
                        if (ok) {
                            hotspotBootStatus = st
                            showFeedback(
                                if (enabled) loc(
                                    "Boot auto-start enabled (${st.delaySeconds}s delay).",
                                    "Açılışta hotspot başlatma açıldı (${st.delaySeconds} sn gecikme).",
                                    "已启用开机自动启动热点（延迟 ${st.delaySeconds} 秒）。",
                                ) else loc(
                                    "Boot auto-start disabled.",
                                    "Açılışta hotspot başlatma kapatıldı.",
                                    "已停用开机自动启动热点。",
                                ),
                            )
                            CoreWebPanelManager.fetchAudit()?.let { auditEntries = it }
                        } else {
                            showFeedback(
                                st.error ?: loc(
                                    "Could not update hotspot boot setting.",
                                    "Hotspot açılış ayarı güncellenemedi.",
                                    "无法更新热点开机自启设置。",
                                ),
                                isError = true,
                            )
                        }
                        isUpdatingHotspotBoot = false
                    }
                },
                onToggleHotspot = ::toggleHotspotAction,
                onSaveWebPassword = { password ->
                    val ok = password.length in 6..128
                    if (!ok) {
                        showFeedback(loc("Password must be at least 6 characters.", "Parola en az 6 karakter olmalı.", "密码至少需要 6 个字符。"), isError = true)
                    } else {
                        scope.launch {
                            val (saved, st) = CoreWebPanelManager.updateConfig(password = password, invalidateSessions = true)
                            webPanelStatus = st
                            if (saved) {
                                showFeedback(loc("Web panel password saved.", "Web paneli parolası kaydedildi.", "Web 面板密码已保存。"))
                                logAction(loc("Web panel password", "Web paneli parolası", "Web 面板密码"), loc("Updated", "Güncellendi", "已更新"), true)
                            } else {
                                showFeedback(st.error ?: loc("Could not save password.", "Parola kaydedilemedi.", "无法保存密码。"), isError = true)
                            }
                        }
                    }
                    ok
                },
                onToggleWebPanel = { enabled, port ->
                    if (enabled && port !in 1024..65535) {
                        showFeedback(loc("Port must be between 1024 and 65535.", "Port 1024 ile 65535 arasında olmalı.", "端口必须在 1024 到 65535 之间。"), isError = true)
                    } else {
                        scope.launch {
                            val (ok, st) = CoreWebPanelManager.updateConfig(
                                enabled = enabled,
                                port = if (enabled) port else null,
                            )
                            webPanelStatus = st
                            if (!ok) {
                                showFeedback(st.error ?: loc("Could not update web panel.", "Web paneli güncellenemedi.", "无法更新 Web 面板。"), isError = true)
                            }
                        }
                    }
                },
                onToggleWebAutoStart = { enabled ->
                    scope.launch {
                        val (ok, st) = CoreWebPanelManager.updateConfig(autoStart = enabled)
                        webPanelStatus = st
                        if (!ok) showFeedback(st.error ?: loc("Could not update auto-start.", "Otomatik başlatma güncellenemedi.", "无法更新自动启动设置。"), isError = true)
                    }
                },
                onCopyWebUrl = { url ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(loc("Pocket Router Web Panel", "Pocket Router Web Paneli", "Pocket Router Web 面板"), url))
                    showFeedback(loc("Admin URL copied: $url", "Yönetim adresi kopyalandı: $url", "管理地址已复制：$url"))
                },
                onToggleWebTls = { enabled ->
                    scope.launch {
                        val (ok, st) = CoreWebPanelManager.updateConfig(tlsEnabled = enabled)
                        webPanelStatus = st
                        val msg = if (!ok) {
                            st.error ?: loc("Could not update TLS setting.", "TLS ayarı güncellenemedi.", "无法更新 TLS 设置。")
                        } else if (st.running) {
                            if (enabled) loc("Web panel restarted with HTTPS (TLS).", "Web paneli HTTPS (TLS) ile yeniden başlatıldı.", "Web 面板已使用 HTTPS（TLS）重启。")
                            else loc("Web panel restarted with HTTP.", "Web paneli HTTP olarak yeniden başlatıldı.", "Web 面板已使用 HTTP 重启。")
                        } else {
                            if (enabled) loc("HTTPS (TLS) enabled.", "HTTPS (TLS) etkinleştirildi.", "HTTPS（TLS）已启用。")
                            else loc("HTTPS (TLS) disabled.", "HTTPS (TLS) kapatıldı.", "HTTPS（TLS）已停用。")
                        }
                        showFeedback(msg, isError = !ok)
                        logAction(loc("Web panel TLS", "Web paneli TLS", "Web 面板 TLS"), msg, ok)
                    }
                },
                onRegenerateWebCert = {
                    scope.launch {
                        val (ok, st) = CoreWebPanelManager.updateConfig(regenerateCert = true)
                        webPanelStatus = st
                        val msg = if (ok) loc("TLS certificate renewed.", "TLS sertifikası yenilendi.", "TLS 证书已续期。")
                        else (st.error ?: loc("Could not renew certificate.", "Sertifika yenilenemedi.", "无法续期证书。"))
                        showFeedback(msg, isError = !ok)
                        logAction(loc("TLS certificate renewed", "TLS sertifikası yenilendi", "TLS 证书已续期"), msg, ok)
                    }
                },
                onCopyCertFingerprint = { fingerprint ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Pocket Router TLS SHA-256", fingerprint))
                    showFeedback(loc("SHA-256 fingerprint copied.", "SHA-256 parmak izi kopyalandı.", "SHA-256 指纹已复制。"))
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
                        logAction(loc("Global TTL", "Genel TTL", "全局 TTL"), result.message, result.success)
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
                        loc("Unknown device policy", "Bilinmeyen cihaz politikası", "未知设备策略"),
                        if (enabled) loc("Auto-block enabled", "Otomatik engel açıldı", "自动阻止已启用") else loc("Auto-block disabled", "Otomatik engel kapatıldı", "自动阻止已停用"),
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
                                localAutoBlockedMacs = UnknownClientManager.peekAutoBlocked(context)
                                daemonAutoBlockedMacs = UnknownClientManager.readDaemonEvents().autoBlocked
                                var released = 0
                                telemetry.policyStates.values.filter { state ->
                                    state.blocked && state.macAddress?.lowercase() in autoBlocked
                                }.forEach { state ->
                                    val result = QuotaManager.setBlocked(interfaceName, state.address, state.macAddress.orEmpty(), false, state.tcPreference)
                                    if (result.success) released++
                                }
                                telemetry.updatePolicyStates(QuotaManager.readAllOrNull())
                                isApplyingRateLimit = false
                                if (released > 0) showFeedback(
                                    loc(
                                        "Access restored for $released auto-blocked devices.",
                                        "Otomatik engellenen $released cihazın erişimi açıldı.",
                                        "$released 台自动阻止的设备已恢复访问。",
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
                                loc("Shared policy", "Ortak politika", "共享策略"),
                                if (enabled) loc("Quota ${formatBytes(quotaBytes)} (${period.label})", "Kota ${formatBytes(quotaBytes)} (${period.label})", "配额 ${formatBytes(quotaBytes)}（${period.label}）")
                                else loc("Shared quota off", "Ortak kota kapalı", "共享配额已关闭"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Shared policy", "Ortak politika", "共享策略"), result.message, false)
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
                            logAction(loc("Network policy", "Ağ politikası", "网络策略"), result.message, true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Network policy", "Ağ politikası", "网络策略"), result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onSaveClientDnsFilter = { mac, policy ->
                    saveClientDnsFilterAction(mac, policy)
                },
                onSaveAlertPolicy = { alerts ->
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.saveAlerts(alerts)
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(
                                loc("Notification settings", "Bildirim ayarları", "通知设置"),
                                if (alerts.enabled) loc("Webhook enabled", "Webhook etkin", "Webhook 已启用") else loc("Webhook off", "Webhook kapalı", "Webhook 已关闭"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Notification settings", "Bildirim ayarları", "通知设置"), result.message, false)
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
                                loc("Device groups", "Cihaz grupları", "设备分组"),
                                loc("${groups.size} groups saved", "${groups.size} grup kaydedildi", "${groups.size} 个分组已保存"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("Device groups", "Cihaz grupları", "设备分组"), result.message, false)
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
                                loc("DHCP settings", "DHCP ayarları", "DHCP 设置"),
                                if (dhcp.enabled) loc("${dhcp.mode.label} · ${dhcp.reservations.size} reservations", "${dhcp.mode.label} · ${dhcp.reservations.size} rezervasyon", "${dhcp.mode.label} · ${dhcp.reservations.size} 条保留地址")
                                else loc("DHCPd off", "DHCPd kapalı", "DHCPd 已关闭"),
                                true,
                            )
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("DHCP settings", "DHCP ayarları", "DHCP 设置"), result.message, false)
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
                                if (wgPolicy.enabled) loc("${wgPolicy.role.label} · ${wgPolicy.peers.size} peers", "${wgPolicy.role.label} · ${wgPolicy.peers.size} eş", "${wgPolicy.role.label} · ${wgPolicy.peers.size} 个对端")
                                else loc("WireGuard off", "WireGuard kapalı", "WireGuard 已关闭"),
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
                            logAction(loc("OpenVPN profile", "OpenVPN profili", "OpenVPN 配置"), ovpnPolicy.profileName.ifBlank { "profile.ovpn" }, true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("OpenVPN profile", "OpenVPN profili", "OpenVPN 配置"), result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onDeleteOpenVpn = {
                    if (!isApplyingNetwork) scope.launch {
                        isApplyingNetwork = true
                        val result = NetworkPolicyManager.deleteOpenVpnProfile()
                        if (result.success) {
                            networkState = NetworkPolicyManager.read()
                            showFeedback(result.message)
                            logAction(loc("OpenVPN profile", "OpenVPN profili", "OpenVPN 配置"), loc("Deleted", "Silindi", "已删除"), true)
                        } else {
                            showFeedback(result.message, isError = true)
                            logAction(loc("OpenVPN profile", "OpenVPN profili", "OpenVPN 配置"), result.message, false)
                        }
                        isApplyingNetwork = false
                    }
                },
                onRefreshHotspotInfo = {
                    scope.launch {
                        hotspotInfo = HotspotConfigManager.read(scanResult?.hotspotInterfaceName)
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
                                if (portalPolicy.enabled) loc("${portalPolicy.mode.label} · ${portalPolicy.vouchers.size} codes", "${portalPolicy.mode.label} · ${portalPolicy.vouchers.size} kod", "${portalPolicy.mode.label} · ${portalPolicy.vouchers.size} 个访问码")
                                else loc("Portal off", "Portal kapalı", "认证门户已关闭"),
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
                        logAction(loc("Revoke portal session", "Portal oturum kes", "撤销门户会话"), mac, result.success)
                        isApplyingNetwork = false
                    }
                },
                onSavePortForwards = { rules ->
                    savePortForwardsAction(rules)
                },
                onSaveStaticRoutes = { rules ->
                    saveStaticRoutesAction(rules)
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
                        showFeedback(loc("Could not open Android hotspot settings.", "Android hotspot ayarları açılamadı.", "无法打开 Android 热点设置。"), isError = true)
                    }
                },
                coreModule = scanResult?.coreModule,
                isRestartingCore = isRestartingCore,
                onRestartCore = {
                    if (!isRestartingCore) scope.launch {
                        isRestartingCore = true
                        val res = QuotaManager.restartCoreDaemon()
                        showFeedback(res.message, isError = !res.success)
                        logAction(loc("Core service restart", "Core servis yeniden başlatma", "Core 服务重启"), res.message, res.success)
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
                            source = loc("App", "Uygulama", "应用"),
                        )
                        rateLimits = loadSavedRateLimits(context)
                        unknownBlockEnabled = UnknownClientManager.isBlockEnabled(context)
                        localAutoBlockedMacs = UnknownClientManager.peekAutoBlocked(context)
                        telemetry.updatePolicyStates(QuotaManager.readAllOrNull())
                        telemetry.trafficUsage = emptyMap()
                        globalPolicyState = GlobalPolicyManager.read()
                        NetworkPolicyManager.read()?.let { networkState = it }
                        if (scanResult?.rootGranted == true) {
                            ttlState = TtlManager.probeAndReadStatus(
                                scanResult?.hotspotInterfaceName,
                                context.applicationInfo.nativeLibraryDir,
                            )
                            val ev = UnknownClientManager.readDaemonEvents()
                            daemonEvents = ev.recent
                            daemonAutoBlockedMacs = ev.autoBlocked
                            daemonErrTail = AuditLogManager.readDaemonErrorTail()
                        } else {
                            daemonAutoBlockedMacs = emptySet()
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
                    showFeedback(loc("Local audit log cleared.", "Yerel işlem günlüğü temizlendi.", "本地审计日志已清空。"))
                },
                speedUnit = speedUnit,
                onChangeSpeedUnit = { unit ->
                    speedUnit = unit
                    saveSpeedUnit(context, unit)
                },
                onLogAction = ::logAction,
                onFeedback = ::showFeedback,
                onUndoFeedback = ::showUndoFeedback,
                scrollState = systemScrollState,
                modifier = Modifier.fillMaxSize(),
                requestedSubScreen = requestedSystemSubScreen,
                onConsumeRequestedSubScreen = { requestedSystemSubScreen = null },
            )
        }
        }
        }
    }

    if (showQuickVoucherPortalDialog) {
        AlertDialog(
            onDismissRequest = { showQuickVoucherPortalDialog = false },
            title = { Text(loc("Enable Captive Portal for guest code?", "Misafir kodu için Captive Portal açılsın mı?", "为访客码启用认证门户？")) },
            text = {
                Text(
                    loc(
                        "Captive Portal is currently off or set to one-tap accept only. Enable guest portal access so this 60-minute access code takes effect?",
                        "Captive Portal şu an kapalı veya yalnızca tek tık onay modunda. Üretilecek 60 dakikalık misafir kodunun geçerli olması için portal etkinleştirilsin mi?",
                        "认证门户当前处于关闭状态或仅启用一键同意。是否启用访客门户以使此 60 分钟访问码生效？",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showQuickVoucherPortalDialog = false
                        createAndCopyQuickVoucher(enablePortalIfNeeded = true)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Enable & copy code", "Portalı aç ve kodu kopyala", "启用并复制访问码")) }
            },
            dismissButton = {
                TextButton(onClick = { showQuickVoucherPortalDialog = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
        )
    }

    pendingBackupPreview?.let { preview ->
        val dateLabel = remember(preview.exportedAtMillis) {
            if (preview.exportedAtMillis > 0L) {
                java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, AppLocale.locale())
                    .format(java.util.Date(preview.exportedAtMillis))
            } else {
                loc("Unknown date", "Tarih bilinmiyor", "未知日期")
            }
        }
        val summaryText = buildString {
            append(
                loc(
                    "File: ${preview.fileName}\nExported: $dateLabel\nDevice profiles: ${preview.clientCount}\nSaved device names: ${preview.nameCount}\nUsage counters: ${if (preview.includeCounters) "Included (overwrites current)" else "Not included (preserves current)"}",
                    "Dosya: ${preview.fileName}\nYedek tarihi: $dateLabel\nCihaz profilleri: ${preview.clientCount}\nKayıtlı cihaz adları: ${preview.nameCount}\nKullanım sayaçları: ${if (preview.includeCounters) "Dahil (mevcut sayaçların üzerine yazar)" else "Dahil değil (mevcut sayaçlar korunur)"}",
                    "文件：${preview.fileName}\n导出时间：$dateLabel\n设备配置：${preview.clientCount}\n已保存设备名称：${preview.nameCount}\n用量计数器：${if (preview.includeCounters) "包含（覆盖当前计数）" else "不包含（保留当前计数）"}",
                ),
            )
            preview.customDhcpSubnet?.let { sub ->
                append("\n\n")
                append(
                    loc(
                        "Warning: Restores custom DHCP subnet ($sub); connected Wi-Fi clients will reconnect on the new subnet.",
                        "Uyarı: Özel DHCP alt ağı ($sub) geri yüklenecek; bağlı Wi-Fi istemcileri yeni alt ağda yeniden IP alacaktır.",
                        "警告：将恢复自定义 DHCP 子网（$sub），已连接的 Wi-Fi 客户端将在新子网重新获取 IP。",
                    ),
                )
            }
            if (preview.strictFirewallWarning) {
                append("\n\n")
                append(
                    loc(
                        "Warning: Backup enables Firewall Allowlist mode or restricts Web Admin Panel access.",
                        "Uyarı: Yedek, Güvenlik Duvarı Allowlist modunu açıyor veya Web Yönetim Paneli erişimini kısıtlıyor.",
                        "警告：此备份启用了防火墙白名单模式或限制了 Web 管理面板访问。",
                    ),
                )
            }
        }
        AlertDialog(
            onDismissRequest = { pendingBackupPreview = null },
            title = { Text(loc("Restore router backup?", "Router yedeği geri yüklensin mi?", "确定恢复路由器备份？")) },
            text = { Text(summaryText) },
            confirmButton = {
                Button(
                    onClick = {
                        val toRestore = preview
                        pendingBackupPreview = null
                        applyBackupRestore(toRestore)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Restore now", "Şimdi geri yükle", "立即恢复")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingBackupPreview = null }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
        )
    }
}
