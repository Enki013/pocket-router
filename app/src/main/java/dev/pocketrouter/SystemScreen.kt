package dev.pocketrouter

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SystemScreen(
    result: RootScanResult?,
    isScanning: Boolean,
    ttlState: TtlState?,
    isApplyingTtl: Boolean,
    webPanelStatus: WebPanelStatus,
    webPasswordConfigured: Boolean,
    onSaveWebPassword: (String) -> Boolean,
    onToggleWebPanel: (Boolean, Int) -> Unit,
    onCopyWebUrl: (String) -> Unit,
    onToggleWebTls: (Boolean) -> Unit,
    onRegenerateWebCert: () -> Unit,
    onCopyCertFingerprint: (String) -> Unit,
    onApplyTtl: (Boolean, Int, Boolean, Int) -> Unit,
    hiddenClientsBlocked: Boolean,
    onToggleHiddenClientsBlock: (Boolean) -> Unit,
    globalPolicy: GlobalPolicyManager.State?,
    isApplyingGlobalPolicy: Boolean,
    onSaveGlobalPolicy: (Long, QuotaPeriod, QuotaAction, String?, String?, Boolean, Int, Int, Int) -> Unit,
    usageHistory: UsageHistory.Snapshot,
    telemetry: LiveTelemetryState,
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
    onSaveAlertPolicy: (NetworkPolicyManager.AlertPolicy) -> Unit,
    onSaveGroups: (List<NetworkPolicyManager.DeviceGroup>) -> Unit,
    onSaveDhcp: (NetworkPolicyManager.DhcpPolicy) -> Unit,
    onSaveWireGuard: (NetworkPolicyManager.WireGuardPolicy) -> Unit,
    onGenerateWgKeypair: suspend () -> Pair<String, String>?,
    onSaveOpenVpn: (NetworkPolicyManager.OpenVpnPolicy, String?) -> Unit,
    onSavePortal: (NetworkPolicyManager.PortalPolicy) -> Unit,
    onRevokePortalSession: (String) -> Unit,
    onSavePortForwards: (List<NetworkPolicyManager.PortForwardRule>) -> Unit,
    onSaveStaticRoutes: (List<NetworkPolicyManager.StaticRouteRule>) -> Unit,
    onTestDns: (String) -> Unit,
    onOpenHotspotSettings: () -> Unit,
    coreModule: CoreModuleStatus?,
    isRestartingCore: Boolean,
    onRestartCore: () -> Unit,
    isClearingAllPolicies: Boolean,
    onClearAllPolicies: () -> Unit,
    auditEntries: List<AuditLogManager.AuditEntry>,
    daemonEvents: List<UnknownClientManager.DaemonUnknownEvent>,
    daemonErrTail: String,
    onRefreshLogs: () -> Unit,
    onClearAuditLog: () -> Unit,
    speedUnit: SpeedUnit,
    onChangeSpeedUnit: (SpeedUnit) -> Unit,
    onLogAction: (String, String, Boolean) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
    onScan: () -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    var subScreen by remember { mutableStateOf(SystemSubScreen.MAIN) }
    val motionScheme = MaterialTheme.motionScheme

    BackHandler(enabled = subScreen != SystemSubScreen.MAIN) { subScreen = SystemSubScreen.MAIN }

    AnimatedContent(
        targetState = subScreen,
        modifier = modifier.fillMaxSize(),
        contentKey = { it },
        transitionSpec = {
            val spatialSpec = motionScheme.defaultSpatialSpec<IntOffset>()
            val effectsSpec = motionScheme.defaultEffectsSpec<Float>()
            val isForward = targetState != SystemSubScreen.MAIN
            val enterSlide = slideInHorizontally(animationSpec = spatialSpec) { fullWidth ->
                if (isForward) fullWidth / 2 else -fullWidth / 4
            }
            val exitSlide = slideOutHorizontally(animationSpec = spatialSpec) { fullWidth ->
                if (isForward) -fullWidth / 4 else fullWidth / 2
            }
            (enterSlide + fadeIn(animationSpec = effectsSpec)) togetherWith
                    (exitSlide + fadeOut(animationSpec = effectsSpec)) using null
        },
        label = "system_subscreen_transition",
    ) { current ->
        when (current) {
            SystemSubScreen.DIAGNOSTICS -> SystemDiagnosticsScreen(
                result = result,
                isScanning = isScanning,
                ttlState = ttlState,
                auditEntries = auditEntries,
                daemonEvents = daemonEvents,
                daemonErrTail = daemonErrTail,
                onRefreshLogs = onRefreshLogs,
                onClearAuditLog = onClearAuditLog,
                onScan = onScan,
                onBack = { subScreen = SystemSubScreen.MAIN },
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            )
            SystemSubScreen.CONNECTIONS -> LiveConnectionsScreen(
                clients = result?.hotspotClients.orEmpty(),
                deviceNames = deviceNames,
                onLogAction = onLogAction,
                onFeedback = onFeedback,
                onBack = { subScreen = SystemSubScreen.MAIN },
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            )
            SystemSubScreen.MAIN -> SystemMainContent(
                ttlState = ttlState,
                isApplyingTtl = isApplyingTtl,
                webPanelStatus = webPanelStatus,
                webPasswordConfigured = webPasswordConfigured,
                onSaveWebPassword = onSaveWebPassword,
                onToggleWebPanel = onToggleWebPanel,
                onCopyWebUrl = onCopyWebUrl,
                onToggleWebTls = onToggleWebTls,
                onRegenerateWebCert = onRegenerateWebCert,
                onCopyCertFingerprint = onCopyCertFingerprint,
                onApplyTtl = onApplyTtl,
                hiddenClientsBlocked = hiddenClientsBlocked,
                onToggleHiddenClientsBlock = onToggleHiddenClientsBlock,
                globalPolicy = globalPolicy,
                isApplyingGlobalPolicy = isApplyingGlobalPolicy,
                onSaveGlobalPolicy = onSaveGlobalPolicy,
                usageHistory = usageHistory,
                telemetry = telemetry,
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
                onSaveAlertPolicy = onSaveAlertPolicy,
                onSaveGroups = onSaveGroups,
                onSaveDhcp = onSaveDhcp,
                onSaveWireGuard = onSaveWireGuard,
                onGenerateWgKeypair = onGenerateWgKeypair,
                onSaveOpenVpn = onSaveOpenVpn,
                onSavePortal = onSavePortal,
                onRevokePortalSession = onRevokePortalSession,
                onSavePortForwards = onSavePortForwards,
                onSaveStaticRoutes = onSaveStaticRoutes,
                onTestDns = onTestDns,
                onOpenHotspotSettings = onOpenHotspotSettings,
                coreModule = coreModule,
                isRestartingCore = isRestartingCore,
                onRestartCore = onRestartCore,
                isClearingAllPolicies = isClearingAllPolicies,
                onClearAllPolicies = onClearAllPolicies,
                speedUnit = speedUnit,
                onChangeSpeedUnit = onChangeSpeedUnit,
                hotspotClients = result?.hotspotClients.orEmpty(),
                hotspotInterfaceName = result?.hotspotInterfaceName,
                onLogAction = onLogAction,
                onFeedback = onFeedback,
                onOpenConnections = { subScreen = SystemSubScreen.CONNECTIONS },
                onOpenDiagnostics = { subScreen = SystemSubScreen.DIAGNOSTICS },
                scrollState = scrollState,
            )
        }
    }
}

private enum class SystemSubScreen { MAIN, DIAGNOSTICS, CONNECTIONS }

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
    onToggleWebTls: (Boolean) -> Unit,
    onRegenerateWebCert: () -> Unit,
    onCopyCertFingerprint: (String) -> Unit,
    onApplyTtl: (Boolean, Int, Boolean, Int) -> Unit,
    onOpenConnections: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    hiddenClientsBlocked: Boolean,
    onToggleHiddenClientsBlock: (Boolean) -> Unit,
    globalPolicy: GlobalPolicyManager.State?,
    isApplyingGlobalPolicy: Boolean,
    onSaveGlobalPolicy: (Long, QuotaPeriod, QuotaAction, String?, String?, Boolean, Int, Int, Int) -> Unit,
    usageHistory: UsageHistory.Snapshot,
    telemetry: LiveTelemetryState,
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
    onSaveAlertPolicy: (NetworkPolicyManager.AlertPolicy) -> Unit,
    onSaveGroups: (List<NetworkPolicyManager.DeviceGroup>) -> Unit,
    onSaveDhcp: (NetworkPolicyManager.DhcpPolicy) -> Unit,
    onSaveWireGuard: (NetworkPolicyManager.WireGuardPolicy) -> Unit,
    onGenerateWgKeypair: suspend () -> Pair<String, String>?,
    onSaveOpenVpn: (NetworkPolicyManager.OpenVpnPolicy, String?) -> Unit,
    onSavePortal: (NetworkPolicyManager.PortalPolicy) -> Unit,
    onRevokePortalSession: (String) -> Unit,
    onSavePortForwards: (List<NetworkPolicyManager.PortForwardRule>) -> Unit,
    onSaveStaticRoutes: (List<NetworkPolicyManager.StaticRouteRule>) -> Unit,
    onTestDns: (String) -> Unit,
    onOpenHotspotSettings: () -> Unit,
    coreModule: CoreModuleStatus?,
    isRestartingCore: Boolean,
    onRestartCore: () -> Unit,
    isClearingAllPolicies: Boolean,
    onClearAllPolicies: () -> Unit,
    speedUnit: SpeedUnit,
    onChangeSpeedUnit: (SpeedUnit) -> Unit,
    hotspotClients: List<HotspotClient>,
    hotspotInterfaceName: String?,
    onLogAction: (String, String, Boolean) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
    scrollState: ScrollState,
) {
    val context = LocalContext.current
    var showClearAllDialog by remember { mutableStateOf(false) }
    var webAutoStart by remember { mutableStateOf(WebPanelAuth.isAutoStartEnabled(context)) }
    var webTlsEnabled by remember { mutableStateOf(WebPanelAuth.isTlsEnabled(context)) }
    var certInfo by remember(webPanelStatus.certFingerprint, webTlsEnabled) {
        mutableStateOf(WebPanelTls.readCertInfo(context))
    }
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

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("HTTPS (Yerel TLS)", style = MaterialTheme.typography.titleMediumEmphasized)
                        Text(
                            "Hotspot LAN erişimini kendinden imzalı TLS sertifikası ile şifreler. Tarayıcı ilk bağlantıda güvenlik uyarısı gösterebilir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = webTlsEnabled,
                        onCheckedChange = {
                            webTlsEnabled = it
                            onToggleWebTls(it)
                        },
                    )
                }

                val activeFingerprint = webPanelStatus.certFingerprint ?: certInfo?.fingerprintSha256
                ExpressiveExpandable(visible = webTlsEnabled || activeFingerprint != null, verticalSpacing = 6.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (activeFingerprint != null) "SHA-256: $activeFingerprint"
                            else "Sertifika, panel HTTPS ile ilk başlatıldığında otomatik oluşturulur.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (activeFingerprint != null) {
                                FilledTonalButton(
                                    onClick = { onCopyCertFingerprint(activeFingerprint) },
                                    shapes = ButtonDefaults.shapes(),
                                    modifier = Modifier.weight(1f),
                                ) { Text("Parmak izini kopyala") }
                            }
                            TextButton(
                                onClick = {
                                    onRegenerateWebCert()
                                    certInfo = WebPanelTls.readCertInfo(context)
                                },
                            ) { Text("Sertifikayı yenile") }
                        }
                    }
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
                                ttlState.ipv4Active -> "${caps.ipv4Backend.label} ile etkin (TTL = ${ttlState.ipv4Ttl})"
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
                                ttlState.ipv6Active -> "${caps.ipv6Backend.label} ile etkin (Hop-Limit = ${ttlState.ipv6HopLimit})"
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
                        if (ttlState.ipv4Active || ttlState.ipv6Active) {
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
            telemetry = telemetry,
            deviceNames = deviceNames,
            usageHistory = usageHistory,
            speedUnit = speedUnit,
            onChangeSpeedUnit = onChangeSpeedUnit,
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
        SectionLabel("Olay bildirimleri ve Webhook")
        AlertPolicySection(
            networkState = networkState,
            isApplying = isApplyingNetwork,
            onSave = onSaveAlertPolicy,
            onFeedback = onFeedback,
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("Hotspot ağ ayarları")
        HotspotConfigSection(
            hotspotInfo = hotspotInfo,
            onOpenSettings = onOpenHotspotSettings,
            onFeedback = onFeedback,
            onLogAction = onLogAction,
        )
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
        SectionLabel("Yerel DNS ve reklam engelleme")
        DnsFilterSection(
            networkState = networkState,
            deviceNames = deviceNames,
            isApplying = isApplyingNetwork,
            onSave = { updatedFilter ->
                val curDns = networkState?.dns ?: NetworkPolicyManager.DnsPolicy()
                onSaveNetworkPolicy(
                    curDns.copy(filter = updatedFilter),
                    networkState?.firewall ?: NetworkPolicyManager.FirewallPolicy(),
                    networkState?.qos ?: NetworkPolicyManager.QosPolicy(),
                    networkState?.vpn ?: NetworkPolicyManager.VpnPolicy(),
                    networkState?.wan ?: NetworkPolicyManager.WanPolicy(),
                )
            },
            onFeedback = onFeedback,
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
        SectionLabel("Dahili WireGuard / OpenVPN")
        WireGuardSection(
            networkState = networkState,
            isApplying = isApplyingNetwork,
            onSaveWireGuard = onSaveWireGuard,
            onGenerateKeypair = onGenerateWgKeypair,
            onSaveOpenVpn = onSaveOpenVpn,
            onCopyText = { label, text ->
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
                onFeedback("$label panoya kopyalandı.", false)
            },
            onFeedback = onFeedback,
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("Cihaz grupları ve profilleri")
        DeviceGroupsSection(
            networkState = networkState,
            clients = hotspotClients,
            deviceNames = deviceNames,
            isApplying = isApplyingNetwork,
            onSave = onSaveGroups,
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("LAN izolasyonu ve güvenlik duvarı")
        FirewallPolicySection(
            networkState = networkState,
            clients = hotspotClients,
            deviceNames = deviceNames,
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
        PortForwardSectionHost(
            networkState = networkState,
            deviceNames = deviceNames,
            telemetry = telemetry,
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
        SectionLabel("DHCP rezervasyonu ve özel havuz")
        DhcpPolicySection(
            networkState = networkState,
            clients = hotspotClients,
            deviceNames = deviceNames,
            isApplying = isApplyingNetwork,
            onSave = onSaveDhcp,
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("Aktif DHCP kiraları")
        DhcpLeasesSection(leases = networkState?.status?.dhcpLeases.orEmpty())
        Spacer(Modifier.height(18.dp))
        SectionLabel("Captive Portal / Misafir Erişim")
        CaptivePortalSection(
            networkState = networkState,
            clients = hotspotClients,
            deviceNames = deviceNames,
            isApplying = isApplyingNetwork,
            onSave = onSavePortal,
            onRevokeSession = onRevokePortalSession,
            onCopyText = { label, text ->
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
                onFeedback("$label panoya kopyalandı.", false)
            },
            onFeedback = onFeedback,
        )
        Spacer(Modifier.height(18.dp))
        SectionLabel("Ağ tanılama ve Wake-on-LAN")
        NetworkToolsSection(
            clients = hotspotClients,
            deviceNames = deviceNames,
            hotspotInterfaceName = hotspotInterfaceName,
            onLogAction = onLogAction,
            onFeedback = onFeedback,
        )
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

        SectionLabel("Acil kurtarma ve temizlik")
        Card(
            shape = MaterialTheme.shapes.largeIncreased,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Tüm kuralları kaldır",
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    "Tüm cihaz hız/kota/engel kurallarını, ortak politikayı, TTL, DNS, güvenlik duvarı, QoS, VPN, WAN, port yönlendirme ve statik rotaları temizleyip hotspot'u varsayılan davranışa döndürür. Cihaz adları, web parolası ve kullanım geçmişi korunur.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = .9f),
                )
                Button(
                    onClick = { showClearAllDialog = true },
                    enabled = !isClearingAllPolicies,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isClearingAllPolicies) "Kurallar temizleniyor…" else "Tüm kuralları kaldır")
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        Card(
            onClick = onOpenConnections,
            shape = MaterialTheme.shapes.largeIncreased,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(Icons.Outlined.Hub, null, Modifier.padding(10.dp).size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text("Canlı bağlantılar (Conntrack)", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text("Aktif IPv4 oturumları, bayt sayaçları ve tek tıkla kesme", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))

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
                    Text("Sistem tanılama ve günlükler", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text("Ağ araçları, arayüzler, komşu tablosu ve yerel işlem günlüğü", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(28.dp))
        }
    }
    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Tüm kurallar kaldırılsın mı?") },
            text = {
                Text(
                    "Bu işlem tüm cihaz hız/kota/engel profillerini ve Pocket Router ağ kurallarını temizler. Cihaz adları, web parolası ve kullanım geçmişi silinmez.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllDialog = false
                        onClearAllPolicies()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shapes = ButtonDefaults.shapes(),
                ) { Text("Evet, temizle") }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) { Text("Vazgeç") }
            },
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun WebPasswordSection(
    configured: Boolean,
    onSave: (String) -> Boolean,
) {
    val passwordState = androidx.compose.foundation.text.input.rememberTextFieldState()
    var visible by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val expanded = !configured || editing
    val draft = passwordState.text.toString()
    val valid = draft.length >= 6

    fun reset() {
        passwordState.edit { replace(0, length, "") }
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
                    androidx.compose.material3.OutlinedSecureTextField(
                        state = passwordState,
                        inputTransformation = androidx.compose.foundation.text.input.InputTransformation {
                            if (length > 128) replace(128, length, "")
                        },
                        textObfuscationMode = if (visible) androidx.compose.foundation.text.input.TextObfuscationMode.Visible
                        else androidx.compose.foundation.text.input.TextObfuscationMode.Hidden,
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
                        shape = MaterialTheme.shapes.small,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                        ),
                        onKeyboardAction = { save() },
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
    auditEntries: List<AuditLogManager.AuditEntry>,
    daemonEvents: List<UnknownClientManager.DaemonUnknownEvent>,
    daemonErrTail: String,
    onRefreshLogs: () -> Unit,
    onClearAuditLog: () -> Unit,
    onScan: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val dateTimeFormatter = remember { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.MEDIUM) }
    LaunchedEffect(Unit) { onRefreshLogs() }
    Column(modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        TopAppBar(
            title = { Text("Tanılama ve günlükler") },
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

            if (daemonErrTail.isNotBlank()) {
                Card(
                    shape = MaterialTheme.shapes.largeIncreased,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "pocketd.err hata günlüğü",
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            daemonErrTail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            if (daemonEvents.isNotEmpty()) {
                Card(
                    shape = MaterialTheme.shapes.largeIncreased,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("Bilinmeyen cihaz olayları")
                        daemonEvents.takeLast(10).reversed().forEach { ev ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${ev.mac} · ${ev.ip}", style = MaterialTheme.typography.bodySmallEmphasized)
                                    Text(
                                        if (ev.seenAtMillis > 0L) dateTimeFormatter.format(java.util.Date(ev.seenAtMillis)) else "—",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (ev.blocked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Text(
                                        if (ev.blocked) "Engellendi" else "Algılandı",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ev.blocked) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Card(
                shape = MaterialTheme.shapes.largeIncreased,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Yerel işlem günlüğü", style = MaterialTheme.typography.titleMediumEmphasized)
                            Text("Yalnızca bu cihazda saklanır", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = onRefreshLogs) { Text("Yenile") }
                    }
                    if (auditEntries.isEmpty()) {
                        Text(
                            "Henüz kaydedilmiş bir politika veya kurtarma işlemi yok.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        auditEntries.take(25).forEach { entry ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = when {
                                        !entry.success -> MaterialTheme.colorScheme.errorContainer
                                        entry.source == "Web" -> MaterialTheme.colorScheme.tertiaryContainer
                                        else -> MaterialTheme.colorScheme.secondaryContainer
                                    },
                                ) {
                                    Text(
                                        entry.source,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            !entry.success -> MaterialTheme.colorScheme.onErrorContainer
                                            entry.source == "Web" -> MaterialTheme.colorScheme.onTertiaryContainer
                                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        entry.action,
                                        style = MaterialTheme.typography.bodySmallEmphasized,
                                        color = if (entry.success) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                                    )
                                    if (entry.detail.isNotBlank()) {
                                        Text(
                                            entry.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (entry.timestampMillis > 0L) {
                                        Text(
                                            dateTimeFormatter.format(java.util.Date(entry.timestampMillis)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        TextButton(onClick = onClearAuditLog) { Text("Günlüğü temizle") }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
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

@Composable
private fun PortForwardSectionHost(
    networkState: NetworkPolicyManager.NetworkState?,
    deviceNames: Map<String, String>,
    telemetry: LiveTelemetryState,
    isApplying: Boolean,
    onSave: (List<NetworkPolicyManager.PortForwardRule>) -> Unit,
) {
    val knownMacs = if (deviceNames.isNotEmpty()) {
        deviceNames
    } else {
        val policyStates = telemetry.policyStates
        remember(policyStates) {
            policyStates.mapNotNull { it.value.macAddress?.let { m -> m to m } }.toMap()
        }
    }
    PortForwardSection(
        networkState = networkState,
        knownMacs = knownMacs,
        isApplying = isApplying,
        onSave = onSave,
    )
}
