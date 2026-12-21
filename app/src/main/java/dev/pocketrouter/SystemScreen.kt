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
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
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
    requestedSubScreen: SystemSubScreen? = null,
    onConsumeRequestedSubScreen: () -> Unit = {},
) {
    var subScreen by remember { mutableStateOf(SystemSubScreen.MAIN) }
    val motionScheme = MaterialTheme.motionScheme

    LaunchedEffect(requestedSubScreen) {
        if (requestedSubScreen != null) {
            subScreen = requestedSubScreen
            onConsumeRequestedSubScreen()
        }
    }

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
            SystemSubScreen.MAIN -> SystemHubScreen(
                ttlState = ttlState,
                webPanelStatus = webPanelStatus,
                hiddenClientsBlocked = hiddenClientsBlocked,
                globalPolicy = globalPolicy,
                networkState = networkState,
                hotspotInfo = hotspotInfo,
                coreModule = coreModule,
                onNavigate = { subScreen = it },
                scrollState = scrollState,
            )
            SystemSubScreen.WIFI_GUEST,
            SystemSubScreen.INTERNET_ROUTING,
            SystemSubScreen.DNS_SECURITY,
            SystemSubScreen.VPN,
            SystemSubScreen.QUOTA_QOS,
            SystemSubScreen.SYSTEM_TOOLS,
            -> SystemCategoryScreen(
                category = current,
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
                onBack = { subScreen = SystemSubScreen.MAIN },
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            )
        }
    }
}

internal enum class SystemSubScreen {
    MAIN,
    WIFI_GUEST,
    INTERNET_ROUTING,
    DNS_SECURITY,
    VPN,
    QUOTA_QOS,
    SYSTEM_TOOLS,
    DIAGNOSTICS,
    CONNECTIONS,
}

private data class SystemSearchEntry(
    val title: String,
    val subtitle: String,
    val keywords: String,
    val target: SystemSubScreen,
)

private data class SystemCategoryItem(
    val icon: ImageVector,
    val title: String,
    val summary: String,
    val active: Boolean,
    val target: SystemSubScreen,
)

private val systemSearchEntries = listOf(
    SystemSearchEntry("Hotspot ağ ayarları & kanal tarayıcı", "SSID, bant zorlama, 2.4/5 GHz kanal analizi", "hotspot softap ssid kanal bant 2.4 5 ghz frekans radyo tarama", SystemSubScreen.WIFI_GUEST),
    SystemSearchEntry("Captive Portal / Misafir Erişim", "Karşılama sayfası, onay veya voucher kodları", "captive portal misafir voucher kod onay giris", SystemSubScreen.WIFI_GUEST),
    SystemSearchEntry("Genel Hotspot TTL ve Hop-Limit", "IPv4 TTL ve IPv6 Hop-Limit ayarları", "ttl hop limit ipv4 ipv6", SystemSubScreen.WIFI_GUEST),
    SystemSearchEntry("WAN internet kaynağı", "Mobil, Wi-Fi, USB tethering ve otomatik failover", "wan internet failover watchdog yedek usb wifi mobil", SystemSubScreen.INTERNET_ROUTING),
    SystemSearchEntry("DHCP rezervasyonu ve özel havuz", "MAC → sabit IP ve özel alt ağ", "dhcp rezervasyon sabit ip havuz alt ag subnet", SystemSubScreen.INTERNET_ROUTING),
    SystemSearchEntry("Aktif DHCP kiraları", "Dağıtılan IP adresleri ve cihaz adları", "dhcp kira lease ip listesi", SystemSubScreen.INTERNET_ROUTING),
    SystemSearchEntry("Port yönlendirme (DNAT)", "Dış portları yerel cihazlara yönlendir", "port dnat forward yonlendirme nat", SystemSubScreen.INTERNET_ROUTING),
    SystemSearchEntry("Statik rotalar", "Özel IPv4/IPv6 CIDR yönlendirme tablosu", "statik rota route cidr gateway", SystemSubScreen.INTERNET_ROUTING),
    SystemSearchEntry("DNS politikası", "Hotspot DNS yönlendirme ve DoT/IPv6 koruma", "dns sunucu cloudflare google dot 853", SystemSubScreen.DNS_SECURITY),
    SystemSearchEntry("Yerel DNS ve reklam engelleme", "AdBlock kategorileri, DoH/DoT, *.lan kayıtları", "adblock reklam engel domain filtre doh yerel lan", SystemSubScreen.DNS_SECURITY),
    SystemSearchEntry("LAN izolasyonu ve güvenlik duvarı", "İstemci izolasyonu, allowlist, SYN flood, port engeli", "firewall guvenlik duvar izolasyon allowlist syn flood port engel", SystemSubScreen.DNS_SECURITY),
    SystemSearchEntry("Bilinmeyen cihazlar", "Ağa yeni katılan cihazları otomatik engelle", "bilinmeyen yeni cihaz otomatik engel mac", SystemSubScreen.DNS_SECURITY),
    SystemSearchEntry("Dahili WireGuard / OpenVPN", ".conf/.ovpn içe aktarma, sunucu modu ve eşler", "wireguard wg openvpn ovpn vpn conf sunucu istemci", SystemSubScreen.VPN),
    SystemSearchEntry("VPN tünel yönlendirme", "tun0/wg0 üzerinden hotspot trafiği ve kill-switch", "vpn tunel kill switch tun0 wg0 bypass", SystemSubScreen.VPN),
    SystemSearchEntry("Ortak hotspot kotası ve kullanım", "Toplam hız sınırı, ortak kota, grafikler, CSV", "kota ortak hiz siniri grafik csv kullanim", SystemSubScreen.QUOTA_QOS),
    SystemSearchEntry("QoS ve öncelik profilleri", "HTB/CAKE trafik şekillendirme ve oyun/yayın profili", "qos htb cake fq_codel oncelik oyun yayin", SystemSubScreen.QUOTA_QOS),
    SystemSearchEntry("Cihaz grupları ve profilleri", "Çocuklar, Misafirler, İş grupları", "grup profil cocuk misafir is toplu", SystemSubScreen.QUOTA_QOS),
    SystemSearchEntry("Yerel Web Yönetim Paneli", "HTTP/HTTPS, port, otomatik başlatma, parola", "web panel https tls sertifika parola port", SystemSubScreen.SYSTEM_TOOLS),
    SystemSearchEntry("Olay bildirimleri ve Webhook", "Kota %80/%100, bilinmeyen cihaz, WAN kesintisi", "bildirim webhook alert uyari", SystemSubScreen.SYSTEM_TOOLS),
    SystemSearchEntry("Ağ tanılama ve Wake-on-LAN", "Ping, traceroute, DNS testi ve WoL", "ping traceroute wol wake lan tanilama", SystemSubScreen.SYSTEM_TOOLS),
    SystemSearchEntry("Ayar yedekleme", "Yedek dışa aktar ve geri yükle", "yedek backup export restore", SystemSubScreen.SYSTEM_TOOLS),
    SystemSearchEntry("Core modül ve servis", "pocketd durumu ve yeniden başlatma", "core modul pocketd ksu magisk apatch servis", SystemSubScreen.SYSTEM_TOOLS),
    SystemSearchEntry("Acil kurtarma ve temizlik", "Tüm kuralları güvenli şekilde kaldır", "temizle sifirla kurtarma kaldir", SystemSubScreen.SYSTEM_TOOLS),
    SystemSearchEntry("Canlı bağlantılar (Conntrack)", "Aktif IPv4 akışları ve tek tıkla oturum kesme", "conntrack baglanti akis canli oturum", SystemSubScreen.CONNECTIONS),
    SystemSearchEntry("Sistem tanılama ve günlükler", "Arayüzler, komşu tablosu ve işlem günlüğü", "log gunluk arayuz komsu arp tanilama", SystemSubScreen.DIAGNOSTICS),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SystemHubScreen(
    ttlState: TtlState?,
    webPanelStatus: WebPanelStatus,
    hiddenClientsBlocked: Boolean,
    globalPolicy: GlobalPolicyManager.State?,
    networkState: NetworkPolicyManager.NetworkState?,
    hotspotInfo: HotspotConfigManager.HotspotInfo?,
    coreModule: CoreModuleStatus?,
    onNavigate: (SystemSubScreen) -> Unit,
    scrollState: ScrollState,
) {
    var query by remember { mutableStateOf("") }
    val trimmedQuery = query.trim().lowercase()
    val matches = remember(trimmedQuery) {
        if (trimmedQuery.isEmpty()) emptyList()
        else systemSearchEntries.filter { entry ->
            entry.title.lowercase().contains(trimmedQuery) ||
                entry.subtitle.lowercase().contains(trimmedQuery) ||
                entry.keywords.contains(trimmedQuery)
        }
    }

    val netStatus = networkState?.status
    val netDns = networkState?.dns
    val netFw = networkState?.firewall
    val netWg = networkState?.wireguard
    val netVpn = networkState?.vpn
    val netWan = networkState?.wan
    val netDhcp = networkState?.dhcp
    val netPortal = networkState?.portal
    val netQos = networkState?.qos

    val wifiSummary = buildList {
        hotspotInfo?.ssid?.takeIf(String::isNotBlank)?.let { add(it) }
        if ((hotspotInfo?.activeChannel ?: 0) > 0) add("K${hotspotInfo!!.activeChannel}")
        if (netStatus?.portalActive == true) add("Portal: ${netStatus.portalSessionsCount} oturum")
        else if (netPortal?.enabled == true) add("Portal açık")
        if (ttlState?.ipv4Active == true || ttlState?.ipv6Active == true) add("TTL aktif")
    }.joinToString(" · ").ifBlank { "Hotspot, Captive Portal ve TTL" }

    val internetSummary = buildList {
        when (netWan?.mode) {
            NetworkPolicyManager.WanMode.CELLULAR -> add("WAN: Mobil")
            NetworkPolicyManager.WanMode.WIFI -> add("WAN: Wi-Fi")
            NetworkPolicyManager.WanMode.USB -> add("WAN: USB")
            NetworkPolicyManager.WanMode.CUSTOM -> add("WAN: ${netWan.interfaceName.ifBlank { "Özel" }}")
            else -> add("WAN: Otomatik")
        }
        if (netStatus?.wanFailoverActive == true) add("Failover aktif")
        if (netStatus?.dhcpServerActive == true) add("DHCP: ${netDhcp?.reservations?.size ?: 0} rez.")
        val pfCount = networkState?.portForwards?.count { it.enabled } ?: 0
        val srCount = networkState?.staticRoutes?.count { it.enabled } ?: 0
        if (pfCount > 0) add("$pfCount port")
        if (srCount > 0) add("$srCount rota")
    }.joinToString(" · ")

    val dnsSecSummary = buildList {
        if (netStatus?.dnsFilterActive == true) add("AdBlock: ${netStatus.dnsFilterRulesCount} kural")
        else if (netDns?.enabled == true) add("DNS: ${netDns.server}")
        else add("DNS: Varsayılan")
        if (netFw?.clientIsolation == true) add("İzolasyon")
        if (netFw?.allowlistMode == true) add("Allowlist")
        if (netFw?.synFloodProtection == true) add("SYN koruma")
        if (hiddenClientsBlocked) add("Yeni cihaz engeli")
    }.joinToString(" · ")

    val vpnSummary = buildList {
        if (netStatus?.wgActive == true) add("WG: ${netStatus.wgInterface ?: "wgpr0"} (${if (netStatus.wgRole == "server") "Sunucu" else "İstemci"})")
        else if (netWg?.enabled == true) add("WG: Bekliyor")
        else if (netStatus?.wgKernelSupported == true) add("Çekirdek WG ✓")
        if (netStatus?.vpnApplied == true) add("Tünel: ${netStatus.vpnInterface ?: "?"}")
        else if (netVpn?.enabled == true) add("Tünel bekliyor")
    }.joinToString(" · ").ifBlank { "WireGuard, OpenVPN ve tünel yönlendirme" }

    val quotaSummary = buildList {
        if (globalPolicy?.enabled == true) add("Ortak kota açık")
        if (globalPolicy != null && (globalPolicy.downMbps > 0L || globalPolicy.upMbps > 0L)) add("Ortak hız sınırı")
        if (netStatus?.qosApplied == true || netQos?.enabled == true) {
            add("QoS" + (netStatus?.shaperBackend?.let { " ($it)" } ?: ""))
        }
        val groupCount = networkState?.groups?.size ?: 0
        if (groupCount > 0) add("$groupCount grup")
    }.joinToString(" · ").ifBlank { "Ortak kota, HTB/CAKE ve cihaz grupları" }

    val toolsSummary = buildList {
        add(if (webPanelStatus.running) "Web Panel açık" else "Web Panel kapalı")
        if (coreModule?.pocketdRunning == true) add("Core çalışıyor")
        if (networkState?.alerts?.enabled == true) add("Bildirim açık")
    }.joinToString(" · ")

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        MediumFlexibleTopAppBar(
            title = { Text("Sistem ayarları") },
            subtitle = { Text("Kategoriler, arama ve hızlı araçlar") },
            scrollBehavior = scrollBehavior,
        )
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            ExpressiveSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Ayar ara (WireGuard, AdBlock, DHCP, Portal…)",
            )

            if (trimmedQuery.isNotEmpty()) {
                if (matches.isEmpty()) {
                    EmptyState(
                        icon = Icons.Outlined.Search,
                        title = "Eşleşen ayar yok",
                        body = "“$query” için eşleşen ayar bulunamadı.",
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                        matches.forEachIndexed { index, entry ->
                            SegmentedListItem(
                                onClick = {
                                    query = ""
                                    onNavigate(entry.target)
                                },
                                shapes = ListItemDefaults.segmentedShapes(index = index, count = matches.size),
                                colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                                supportingContent = {
                                    Text(
                                        entry.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                trailingContent = {
                                    Icon(
                                        Icons.Outlined.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                            ) {
                                Text(
                                    entry.title,
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Card(
                        onClick = { onNavigate(SystemSubScreen.CONNECTIONS) },
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Hub, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text("Canlı bağlantılar", style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text("Conntrack akışları", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                        }
                    }
                    Card(
                        onClick = { onNavigate(SystemSubScreen.DIAGNOSTICS) },
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.FactCheck, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Text("Tanılama", style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            Text("Günlük ve arayüzler", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
                        }
                    }
                }

                val categories = listOf(
                    SystemCategoryItem(
                        icon = Icons.Outlined.Wifi,
                        title = "Wi-Fi & Misafir",
                        summary = wifiSummary,
                        active = netStatus?.portalActive == true || ttlState?.ipv4Active == true || ttlState?.ipv6Active == true,
                        target = SystemSubScreen.WIFI_GUEST,
                    ),
                    SystemCategoryItem(
                        icon = Icons.Outlined.Public,
                        title = "İnternet & Yönlendirme",
                        summary = internetSummary,
                        active = netStatus?.dhcpServerActive == true || netStatus?.wanFailoverActive == true || (netStatus?.portForwardsApplied ?: 0) > 0,
                        target = SystemSubScreen.INTERNET_ROUTING,
                    ),
                    SystemCategoryItem(
                        icon = Icons.Outlined.Shield,
                        title = "DNS & Güvenlik",
                        summary = dnsSecSummary,
                        active = netStatus?.dnsFilterActive == true || netStatus?.dnsApplied == true || netStatus?.isolationApplied == true || hiddenClientsBlocked,
                        target = SystemSubScreen.DNS_SECURITY,
                    ),
                    SystemCategoryItem(
                        icon = Icons.Outlined.VpnKey,
                        title = "VPN",
                        summary = vpnSummary,
                        active = netStatus?.wgActive == true || netStatus?.vpnApplied == true,
                        target = SystemSubScreen.VPN,
                    ),
                    SystemCategoryItem(
                        icon = Icons.Outlined.Tune,
                        title = "Kota, QoS & Gruplar",
                        summary = quotaSummary,
                        active = globalPolicy?.enabled == true || netStatus?.qosApplied == true || (networkState?.groups?.isNotEmpty() == true),
                        target = SystemSubScreen.QUOTA_QOS,
                    ),
                    SystemCategoryItem(
                        icon = Icons.Outlined.Build,
                        title = "Sistem & Araçlar",
                        summary = toolsSummary,
                        active = webPanelStatus.running || coreModule?.pocketdRunning == true,
                        target = SystemSubScreen.SYSTEM_TOOLS,
                    ),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Kategoriler",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                        categories.forEachIndexed { index, item ->
                            SystemCategoryListItem(
                                icon = item.icon,
                                title = item.title,
                                summary = item.summary,
                                active = item.active,
                                index = index,
                                count = categories.size,
                                onClick = { onNavigate(item.target) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SystemCategoryListItem(
    icon: ImageVector,
    title: String,
    summary: String,
    active: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        leadingContent = {
            Surface(
                shape = CircleShape,
                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.padding(10.dp).size(22.dp),
                    tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        supportingContent = {
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SystemCategoryScreen(
    category: SystemSubScreen,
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
    speedUnit: SpeedUnit,
    onChangeSpeedUnit: (SpeedUnit) -> Unit,
    hotspotClients: List<HotspotClient>,
    hotspotInterfaceName: String?,
    onLogAction: (String, String, Boolean) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val categoryScroll = rememberScrollState()
    var showClearAllDialog by remember { mutableStateOf(false) }
    var webAutoStart by remember { mutableStateOf(WebPanelAuth.isAutoStartEnabled(context)) }
    var webTlsEnabled by remember { mutableStateOf(WebPanelAuth.isTlsEnabled(context)) }
    var qrPanelUrl by remember { mutableStateOf<String?>(null) }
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

    val title = when (category) {
        SystemSubScreen.WIFI_GUEST -> "Wi-Fi & Misafir"
        SystemSubScreen.INTERNET_ROUTING -> "İnternet & Yönlendirme"
        SystemSubScreen.DNS_SECURITY -> "DNS & Güvenlik"
        SystemSubScreen.VPN -> "VPN"
        SystemSubScreen.QUOTA_QOS -> "Kota, QoS & Gruplar"
        SystemSubScreen.SYSTEM_TOOLS -> "Sistem & Araçlar"
        else -> "Sistem ayarları"
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = {
                IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri")
                }
            },
        )
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(categoryScroll).padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(8.dp))

            when (category) {
                SystemSubScreen.WIFI_GUEST -> {
                    SectionLabel("Hotspot ağ ayarları & kanal tarayıcı")
                    HotspotConfigSection(
                        hotspotInfo = hotspotInfo,
                        onOpenSettings = onOpenHotspotSettings,
                        onFeedback = onFeedback,
                        onLogAction = onLogAction,
                    )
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
                                val ttlPresets = listOf(64 to "64 (Varsayılan)", 65 to "65 (+1 Hop)", 128 to "128")
                                ConnectedChoiceButtonGroup(
                                    options = ttlPresets,
                                    selected = ttlPresets.firstOrNull { (preset, _) -> parsedV4Ttl == preset },
                                    label = { it.second },
                                    onSelect = { (preset, _) -> ipv4TtlText = preset.toString() },
                                    enabled = { !isApplyingTtl },
                                    scrollable = true,
                                )
                                OutlinedTextField(
                                    value = ipv4TtlText,
                                    onValueChange = { ipv4TtlText = it.filter(Char::isDigit).take(3) },
                                    label = { Text("IPv4 TTL değeri (1–255)") },
                                    singleLine = true,
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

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
                                val hlPresets = listOf(64 to "64 (Varsayılan)", 65 to "65 (+1 Hop)", 128 to "128")
                                ConnectedChoiceButtonGroup(
                                    options = hlPresets,
                                    selected = hlPresets.firstOrNull { (preset, _) -> parsedV6Hl == preset },
                                    label = { it.second },
                                    onSelect = { (preset, _) -> ipv6HlText = preset.toString() },
                                    enabled = { !isApplyingTtl },
                                    scrollable = true,
                                )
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
                                ExpressiveButtonGroup {
                                    customItem(
                                        buttonGroupContent = {
                                            val interactionSource = remember { MutableInteractionSource() }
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
                                                interactionSource = interactionSource,
                                                modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                                shapes = ButtonDefaults.shapes(),
                                            ) { Text(if (isApplyingTtl) "Uygulanıyor…" else "Genel TTL uygula", maxLines = 1, softWrap = false) }
                                        },
                                        menuContent = { state ->
                                            DropdownMenuItem(
                                                text = { Text("Genel TTL uygula") },
                                                enabled = !isApplyingTtl &&
                                                    (!ipv4EnabledDraft || parsedV4Ttl != null) &&
                                                    (!ipv6EnabledDraft || parsedV6Hl != null),
                                                onClick = {
                                                    state.dismiss()
                                                    onApplyTtl(
                                                        ipv4EnabledDraft && v4Supported,
                                                        parsedV4Ttl ?: 65,
                                                        ipv6EnabledDraft && v6Supported,
                                                        parsedV6Hl ?: 65,
                                                    )
                                                },
                                            )
                                        },
                                    )
                                    if (ttlState.ipv4Active || ttlState.ipv6Active) {
                                        customItem(
                                            buttonGroupContent = {
                                                val interactionSource = remember { MutableInteractionSource() }
                                                TextButton(
                                                    onClick = {
                                                        ipv4EnabledDraft = false
                                                        ipv6EnabledDraft = false
                                                        onApplyTtl(false, parsedV4Ttl ?: 65, false, parsedV6Hl ?: 65)
                                                    },
                                                    enabled = !isApplyingTtl,
                                                    interactionSource = interactionSource,
                                                    modifier = Modifier.animateWidth(interactionSource),
                                                    shapes = ButtonDefaults.shapes(),
                                                ) { Text("Kapat", maxLines = 1, softWrap = false) }
                                            },
                                            menuContent = { state ->
                                                DropdownMenuItem(
                                                    text = { Text("Kapat") },
                                                    enabled = !isApplyingTtl,
                                                    onClick = {
                                                        state.dismiss()
                                                        ipv4EnabledDraft = false
                                                        ipv6EnabledDraft = false
                                                        onApplyTtl(false, parsedV4Ttl ?: 65, false, parsedV6Hl ?: 65)
                                                    },
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SystemSubScreen.INTERNET_ROUTING -> {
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
                }

                SystemSubScreen.DNS_SECURITY -> {
                    SectionLabel("DNS yönlendirme & reklam engelleme")
                    Text(
                        "Önce upstream DNS sunucusunu seç; reklam/izleyici filtresi açıldığında tüm DNS sorguları yerel proxy üzerinden süzülür.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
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
                    Spacer(Modifier.height(12.dp))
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
                }

                SystemSubScreen.VPN -> {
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
                    SectionLabel("Hotspot VPN tünel yönlendirme")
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
                }

                SystemSubScreen.QUOTA_QOS -> {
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
                    SectionLabel("Cihaz grupları ve profilleri")
                    DeviceGroupsSection(
                        networkState = networkState,
                        clients = hotspotClients,
                        deviceNames = deviceNames,
                        isApplying = isApplyingNetwork,
                        onSave = onSaveGroups,
                    )
                }

                SystemSubScreen.SYSTEM_TOOLS -> {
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
                                    ExpressiveButtonGroup {
                                        customItem(
                                            buttonGroupContent = {
                                                val interactionSource = remember { MutableInteractionSource() }
                                                FilledTonalIconButton(
                                                    onClick = { qrPanelUrl = panelUrl },
                                                    shapes = IconButtonDefaults.shapes(),
                                                    interactionSource = interactionSource,
                                                    modifier = Modifier.animateWidth(interactionSource),
                                                ) {
                                                    Icon(Icons.Outlined.QrCode2, contentDescription = "Web paneli QR kodu")
                                                }
                                            },
                                            menuContent = { state ->
                                                DropdownMenuItem(
                                                    text = { Text("QR kodu göster") },
                                                    onClick = { state.dismiss(); qrPanelUrl = panelUrl },
                                                )
                                            },
                                        )
                                        customItem(
                                            buttonGroupContent = {
                                                val interactionSource = remember { MutableInteractionSource() }
                                                FilledTonalButton(
                                                    onClick = { onCopyWebUrl(panelUrl) },
                                                    shapes = ButtonDefaults.shapes(),
                                                    interactionSource = interactionSource,
                                                    modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                                ) { Text("Adresi kopyala", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                            },
                                            menuContent = { state ->
                                                DropdownMenuItem(
                                                    text = { Text("Adresi kopyala") },
                                                    onClick = { state.dismiss(); onCopyWebUrl(panelUrl) },
                                                )
                                            },
                                        )
                                        customItem(
                                            buttonGroupContent = {
                                                val interactionSource = remember { MutableInteractionSource() }
                                                TextButton(
                                                    onClick = { onToggleWebPanel(false, webPanelStatus.port) },
                                                    shapes = ButtonDefaults.shapes(),
                                                    interactionSource = interactionSource,
                                                    modifier = Modifier.animateWidth(interactionSource),
                                                ) { Text("Durdur", maxLines = 1, softWrap = false) }
                                            },
                                            menuContent = { state ->
                                                DropdownMenuItem(
                                                    text = { Text("Durdur") },
                                                    onClick = { state.dismiss(); onToggleWebPanel(false, webPanelStatus.port) },
                                                )
                                            },
                                        )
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
                                    ExpressiveButtonGroup {
                                        if (activeFingerprint != null) {
                                            customItem(
                                                buttonGroupContent = {
                                                    val interactionSource = remember { MutableInteractionSource() }
                                                    FilledTonalButton(
                                                        onClick = { onCopyCertFingerprint(activeFingerprint) },
                                                        shapes = ButtonDefaults.shapes(),
                                                        interactionSource = interactionSource,
                                                        modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                                    ) { Text("Parmak izini kopyala", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                                },
                                                menuContent = { state ->
                                                    DropdownMenuItem(
                                                        text = { Text("Parmak izini kopyala") },
                                                        onClick = { state.dismiss(); onCopyCertFingerprint(activeFingerprint) },
                                                    )
                                                },
                                            )
                                        }
                                        customItem(
                                            buttonGroupContent = {
                                                val interactionSource = remember { MutableInteractionSource() }
                                                TextButton(
                                                    onClick = {
                                                        onRegenerateWebCert()
                                                        certInfo = WebPanelTls.readCertInfo(context)
                                                    },
                                                    shapes = ButtonDefaults.shapes(),
                                                    interactionSource = interactionSource,
                                                    modifier = Modifier.animateWidth(interactionSource),
                                                ) { Text("Sertifikayı yenile", maxLines = 1, softWrap = false) }
                                            },
                                            menuContent = { state ->
                                                DropdownMenuItem(
                                                    text = { Text("Sertifikayı yenile") },
                                                    onClick = {
                                                        state.dismiss()
                                                        onRegenerateWebCert()
                                                        certInfo = WebPanelTls.readCertInfo(context)
                                                    },
                                                )
                                            },
                                        )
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
                    SectionLabel("Olay bildirimleri ve Webhook")
                    AlertPolicySection(
                        networkState = networkState,
                        isApplying = isApplyingNetwork,
                        onSave = onSaveAlertPolicy,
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
                }

                else -> Unit
            }
            Spacer(Modifier.height(28.dp))
        }
    }
    qrPanelUrl?.let { url ->
        QrCodeDialog(
            title = "Web Paneli QR",
            payload = url,
            subtitle = url,
            onCopy = { onCopyWebUrl(url) },
            onDismiss = { qrPanelUrl = null },
        )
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
                TextButton(onClick = { showClearAllDialog = false }, shapes = ButtonDefaults.shapes()) { Text("Vazgeç") }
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
                            IconButton(onClick = { visible = !visible }, shapes = IconButtonDefaults.shapes()) {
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
                IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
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
                        TextButton(onClick = onRefreshLogs, shapes = ButtonDefaults.shapes()) { Text("Yenile") }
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
                        TextButton(onClick = onClearAuditLog, shapes = ButtonDefaults.shapes()) { Text("Günlüğü temizle") }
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
            ExpressiveButtonGroup {
                customItem(
                    buttonGroupContent = {
                        val interactionSource = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = onRestore,
                            enabled = !isBusy,
                            shapes = ButtonDefaults.shapes(),
                            interactionSource = interactionSource,
                            modifier = Modifier.weight(1f).animateWidth(interactionSource),
                        ) { Text("Geri yükle", maxLines = 1, softWrap = false) }
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text("Geri yükle") },
                            enabled = !isBusy,
                            onClick = { state.dismiss(); onRestore() },
                        )
                    },
                )
                customItem(
                    buttonGroupContent = {
                        val interactionSource = remember { MutableInteractionSource() }
                        FilledTonalButton(
                            onClick = { onExport(includeCounters) },
                            enabled = !isBusy,
                            shapes = ButtonDefaults.shapes(),
                            interactionSource = interactionSource,
                            modifier = Modifier.weight(1f).animateWidth(interactionSource),
                        ) { Text(if (isBusy) "İşleniyor…" else "Yedek oluştur", maxLines = 1, softWrap = false) }
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text("Yedek oluştur") },
                            enabled = !isBusy,
                            onClick = { state.dismiss(); onExport(includeCounters) },
                        )
                    },
                )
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
