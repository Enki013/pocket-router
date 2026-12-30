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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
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
    hotspotBootStatus: HotspotBootStatus?,
    isUpdatingHotspotBoot: Boolean,
    isTogglingHotspot: Boolean,
    onSaveHotspotBoot: (Boolean, Int) -> Unit,
    onToggleHotspot: (String) -> Unit,
    onSaveWebPassword: (String) -> Boolean,
    onToggleWebPanel: (Boolean, Int) -> Unit,
    onToggleWebAutoStart: (Boolean) -> Unit,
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
    onSaveClientDnsFilter: (String, NetworkPolicyManager.DnsClientFilterPolicy?) -> Unit = { _, _ -> },
    onSaveAlertPolicy: (NetworkPolicyManager.AlertPolicy) -> Unit,
    onSaveGroups: (List<NetworkPolicyManager.DeviceGroup>) -> Unit,
    onSaveDhcp: (NetworkPolicyManager.DhcpPolicy) -> Unit,
    onSaveWireGuard: (NetworkPolicyManager.WireGuardPolicy) -> Unit,
    onGenerateWgKeypair: suspend () -> Pair<String, String>?,
    onSaveOpenVpn: (NetworkPolicyManager.OpenVpnPolicy, String?) -> Unit,
    onDeleteOpenVpn: () -> Unit = {},
    onRefreshHotspotInfo: () -> Unit = {},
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
    onUndoFeedback: (String, () -> Unit) -> Unit = { msg, _ -> onFeedback(msg, false) },
    onScan: () -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    requestedSubScreen: SystemSubScreen? = null,
    onConsumeRequestedSubScreen: () -> Unit = {},
) {
    var subScreen by rememberSaveable { mutableStateOf(SystemSubScreen.MAIN) }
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
                onFeedback = onFeedback,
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
                hotspotBootStatus = hotspotBootStatus,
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
                hotspotBootStatus = hotspotBootStatus,
                isUpdatingHotspotBoot = isUpdatingHotspotBoot,
                isTogglingHotspot = isTogglingHotspot,
                onSaveHotspotBoot = onSaveHotspotBoot,
                onToggleHotspot = onToggleHotspot,
                onSaveWebPassword = onSaveWebPassword,
                onToggleWebPanel = onToggleWebPanel,
                onToggleWebAutoStart = onToggleWebAutoStart,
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
                onSaveClientDnsFilter = onSaveClientDnsFilter,
                onSaveAlertPolicy = onSaveAlertPolicy,
                onSaveGroups = onSaveGroups,
                onSaveDhcp = onSaveDhcp,
                onSaveWireGuard = onSaveWireGuard,
                onGenerateWgKeypair = onGenerateWgKeypair,
                onSaveOpenVpn = onSaveOpenVpn,
                onDeleteOpenVpn = onDeleteOpenVpn,
                onRefreshHotspotInfo = onRefreshHotspotInfo,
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
                onUndoFeedback = onUndoFeedback,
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

private fun systemSearchEntries(): List<SystemSearchEntry> = listOf(
    SystemSearchEntry(
        loc("Hotspot network settings & channel scanner", "Hotspot ağ ayarları & kanal tarayıcı", "热点网络设置与信道扫描"),
        loc("SSID, band lock & channel scan", "SSID, bant zorlama ve kanal tarama", "SSID、频段锁定与信道扫描"),
        "hotspot softap ssid channel band 2.4 5 ghz frequency radio scan kanal bant frekans radyo tarama",
        SystemSubScreen.WIFI_GUEST,
    ),
    SystemSearchEntry(
        loc("Captive Portal / Guest Access", "Captive Portal / Misafir Erişim", "认证门户 / 访客访问"),
        loc("Welcome page, approval & vouchers", "Karşılama sayfası, onay ve voucher", "欢迎页、审批与访问码"),
        "captive portal guest voucher code approval login misafir kod onay giris",
        SystemSubScreen.WIFI_GUEST,
    ),
    SystemSearchEntry(
        loc("Global Hotspot TTL & Hop-Limit", "Genel Hotspot TTL ve Hop-Limit", "全局热点 TTL 与 Hop-Limit"),
        loc("IPv4 TTL and IPv6 Hop-Limit settings", "IPv4 TTL ve IPv6 Hop-Limit ayarları", "IPv4 TTL 与 IPv6 Hop-Limit 设置"),
        "ttl hop limit ipv4 ipv6",
        SystemSubScreen.WIFI_GUEST,
    ),
    SystemSearchEntry(
        loc("WAN internet source", "WAN internet kaynağı", "WAN 互联网来源"),
        loc("Cellular, Wi-Fi, USB & failover", "Mobil, Wi-Fi, USB ve failover", "蜂窝、Wi-Fi、USB 与故障转移"),
        "wan internet failover watchdog backup usb wifi cellular mobile yedek mobil",
        SystemSubScreen.INTERNET_ROUTING,
    ),
    SystemSearchEntry(
        loc("DHCP reservations & custom pool", "DHCP rezervasyonu ve özel havuz", "DHCP 保留地址与自定义地址池"),
        loc("MAC → static IP and custom subnet", "MAC → sabit IP ve özel alt ağ", "MAC → 静态 IP 与自定义子网"),
        "dhcp reservation static ip pool subnet rezervasyon sabit havuz alt ag",
        SystemSubScreen.INTERNET_ROUTING,
    ),
    SystemSearchEntry(
        loc("Active DHCP leases", "Aktif DHCP kiraları", "当前 DHCP 租约"),
        loc("Assigned IP addresses and device names", "Dağıtılan IP adresleri ve cihaz adları", "已分配的 IP 地址与设备名称"),
        "dhcp lease ip list kira listesi",
        SystemSubScreen.INTERNET_ROUTING,
    ),
    SystemSearchEntry(
        loc("Port forwarding (DNAT)", "Port yönlendirme (DNAT)", "端口转发（DNAT）"),
        loc("Forward external ports to local devices", "Dış portları yerel cihazlara yönlendir", "将外部端口转发到本地设备"),
        "port dnat forward forwarding nat yonlendirme",
        SystemSubScreen.INTERNET_ROUTING,
    ),
    SystemSearchEntry(
        loc("Static routes", "Statik rotalar", "静态路由"),
        loc("Custom IPv4/IPv6 CIDR routing table", "Özel IPv4/IPv6 CIDR yönlendirme tablosu", "自定义 IPv4/IPv6 CIDR 路由表"),
        "static route cidr gateway statik rota",
        SystemSubScreen.INTERNET_ROUTING,
    ),
    SystemSearchEntry(
        loc("DNS policy", "DNS politikası", "DNS 策略"),
        loc("DNS redirect & DoT/IPv6 protection", "DNS yönlendirme ve DoT/IPv6 koruma", "DNS 重定向与 DoT/IPv6 保护"),
        "dns server cloudflare google dot 853 sunucu",
        SystemSubScreen.DNS_SECURITY,
    ),
    SystemSearchEntry(
        loc("Local DNS & AdBlock", "Yerel DNS ve reklam engelleme", "本地 DNS 与广告拦截"),
        loc("AdBlock lists, DoH/DoT & *.lan", "AdBlock listeleri, DoH/DoT, *.lan", "AdBlock 列表、DoH/DoT 与 *.lan"),
        "adblock ad block domain filter doh local lan reklam engel filtre yerel",
        SystemSubScreen.DNS_SECURITY,
    ),
    SystemSearchEntry(
        loc("LAN isolation & firewall", "LAN izolasyonu ve güvenlik duvarı", "LAN 隔离与防火墙"),
        loc("Isolation, allowlist & port block", "İzolasyon, allowlist ve port engeli", "隔离、允许列表与端口阻止"),
        "firewall isolation allowlist syn flood port block guvenlik duvar izolasyon engel",
        SystemSubScreen.DNS_SECURITY,
    ),
    SystemSearchEntry(
        loc("Unknown devices", "Bilinmeyen cihazlar", "未知设备"),
        loc("Auto-block newly joined devices", "Yeni katılan cihazları engelle", "自动阻止新接入设备"),
        "unknown new device auto block mac bilinmeyen yeni cihaz otomatik engel",
        SystemSubScreen.DNS_SECURITY,
    ),
    SystemSearchEntry(
        loc("Built-in WireGuard / OpenVPN", "Dahili WireGuard / OpenVPN", "内置 WireGuard / OpenVPN"),
        loc(".conf/.ovpn import, server & peers", ".conf/.ovpn, sunucu modu ve eşler", ".conf/.ovpn 导入、服务器与对等端"),
        "wireguard wg openvpn ovpn vpn conf server client sunucu istemci",
        SystemSubScreen.VPN,
    ),
    SystemSearchEntry(
        loc("VPN tunnel routing", "VPN tünel yönlendirme", "VPN 隧道路由"),
        loc("Route via tun0/wg0 & kill-switch", "tun0/wg0 yönlendirme ve kill-switch", "经 tun0/wg0 路由与终止开关"),
        "vpn tunnel kill switch tun0 wg0 bypass tunel",
        SystemSubScreen.VPN,
    ),
    SystemSearchEntry(
        loc("Shared hotspot quota & usage", "Ortak hotspot kotası ve kullanım", "共享热点配额与用量"),
        loc("Speed cap, shared quota & charts", "Hız sınırı, ortak kota ve grafik", "速度上限、共享配额与图表"),
        "quota shared speed limit chart csv usage kota ortak hiz siniri grafik kullanim",
        SystemSubScreen.QUOTA_QOS,
    ),
    SystemSearchEntry(
        loc("QoS & priority profiles", "QoS ve öncelik profilleri", "QoS 与优先级配置"),
        loc("HTB/CAKE shaping & priority modes", "HTB/CAKE şekillendirme ve profiller", "HTB/CAKE 流量整形与优先级模式"),
        "qos htb cake fq_codel priority gaming stream oncelik oyun yayin",
        SystemSubScreen.QUOTA_QOS,
    ),
    SystemSearchEntry(
        loc("Device groups & profiles", "Cihaz grupları ve profilleri", "设备分组与配置"),
        loc("Kids, Guests, Work groups", "Çocuklar, Misafirler, İş grupları", "儿童、访客、工作分组"),
        "group profile kids guest work batch grup profil cocuk misafir is toplu",
        SystemSubScreen.QUOTA_QOS,
    ),
    SystemSearchEntry(
        loc("Language", "Dil", "语言"),
        loc("System, English, Türkçe", "Sistem, English, Türkçe", "跟随系统、English、Türkçe、简体中文"),
        "language locale english turkish chinese system dil ingilizce turkce sistem zh 语言 简体中文 汉语",
        SystemSubScreen.SYSTEM_TOOLS,
    ),
    SystemSearchEntry(
        loc("Hotspot Control & Boot Auto-Start", "Hotspot Kontrolü & Açılışta Başlatma", "热点控制与开机自启"),
        loc("Start/stop Wi-Fi hotspot and boot auto-start", "Hotspot aç/kapa ve açılışta başlatma", "启停热点与开机自启"),
        "hotspot boot auto start tether autostart delay acilis otomatik baslat gecikme",
        SystemSubScreen.SYSTEM_TOOLS,
    ),
    SystemSearchEntry(
        loc("Local Web Admin Panel", "Yerel Web Yönetim Paneli", "本地 Web 管理面板"),
        loc("HTTP/HTTPS, port & password", "HTTP/HTTPS, port ve parola", "HTTP/HTTPS、端口与密码"),
        "web panel https tls certificate password port sertifika parola",
        SystemSubScreen.SYSTEM_TOOLS,
    ),
    SystemSearchEntry(
        loc("Event alerts & Webhook", "Olay bildirimleri ve Webhook", "事件告警与 Webhook"),
        loc("Quota, new device & WAN alerts", "Kota, yeni cihaz ve WAN uyarıları", "配额、新设备与 WAN 告警"),
        "alert notification webhook warning bildirim uyari",
        SystemSubScreen.SYSTEM_TOOLS,
    ),
    SystemSearchEntry(
        loc("Network diagnostics & Wake-on-LAN", "Ağ tanılama ve Wake-on-LAN", "网络诊断与局域网唤醒"),
        loc("Ping, traceroute, DNS lookup & WoL", "Ping, traceroute, DNS testi ve WoL", "Ping、traceroute、DNS 查询与 WoL"),
        "ping traceroute wol wake lan diagnostics tanilama",
        SystemSubScreen.SYSTEM_TOOLS,
    ),
    SystemSearchEntry(
        loc("Settings backup", "Ayar yedekleme", "设置备份"),
        loc("Export and restore backup", "Yedek dışa aktar ve geri yükle", "导出并恢复备份"),
        "backup export restore yedek",
        SystemSubScreen.SYSTEM_TOOLS,
    ),
    SystemSearchEntry(
        loc("Core module & service", "Core modül ve servis", "Core 模块与服务"),
        loc("pocketd status and restart", "pocketd durumu ve yeniden başlatma", "pocketd 状态与重启"),
        "core module pocketd ksu magisk apatch service modul servis",
        SystemSubScreen.SYSTEM_TOOLS,
    ),
    SystemSearchEntry(
        loc("Emergency recovery & reset", "Acil kurtarma ve temizlik", "紧急恢复与重置"),
        loc("Safely remove all active rules", "Tüm kuralları güvenli şekilde kaldır", "安全移除所有活动规则"),
        "clear reset recover remove temizle sifirla kurtarma kaldir",
        SystemSubScreen.SYSTEM_TOOLS,
    ),
    SystemSearchEntry(
        loc("Live connections (Conntrack)", "Canlı bağlantılar (Conntrack)", "实时连接（连接跟踪）"),
        loc("Active IPv4 flows & disconnect", "Aktif IPv4 akışları ve kesme", "当前 IPv4 连接与断开"),
        "conntrack connection flow live session baglanti akis canli oturum",
        SystemSubScreen.CONNECTIONS,
    ),
    SystemSearchEntry(
        loc("System diagnostics & logs", "Sistem tanılama ve günlükler", "系统诊断与日志"),
        loc("Interfaces, neighbors & logs", "Arayüzler, komşular ve günlükler", "接口、邻居与日志"),
        "log interface neighbor arp diagnostics gunluk arayuz komsu tanilama",
        SystemSubScreen.DIAGNOSTICS,
    ),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SystemHubScreen(
    ttlState: TtlState?,
    webPanelStatus: WebPanelStatus,
    hotspotBootStatus: HotspotBootStatus?,
    hiddenClientsBlocked: Boolean,
    globalPolicy: GlobalPolicyManager.State?,
    networkState: NetworkPolicyManager.NetworkState?,
    hotspotInfo: HotspotConfigManager.HotspotInfo?,
    coreModule: CoreModuleStatus?,
    onNavigate: (SystemSubScreen) -> Unit,
    scrollState: ScrollState,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val currentLanguage = AppLocale.currentLanguage
    val currentLocale = AppLocale.locale()
    val trimmedQuery = query.trim().lowercase(currentLocale)
    val matches = remember(trimmedQuery, currentLanguage) {
        if (trimmedQuery.isEmpty()) emptyList()
        else systemSearchEntries().filter { entry ->
            entry.title.lowercase(currentLocale).contains(trimmedQuery) ||
                entry.subtitle.lowercase(currentLocale).contains(trimmedQuery) ||
                entry.keywords.lowercase(currentLocale).contains(trimmedQuery)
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
        hotspotInfo?.activeChannel?.takeIf { it > 0 }?.let { ch -> add(loc("CH$ch", "K$ch", "信道$ch")) }
        if (netStatus?.portalActive == true) add("Portal (${netStatus.portalSessionsCount})")
        else if (netPortal?.enabled == true) add(loc("Portal on", "Portal açık", "认证门户已开启"))
        if (ttlState?.ipv4Active == true || ttlState?.ipv6Active == true) add(loc("TTL active", "TTL aktif", "TTL 已生效"))
    }.joinToString(" · ").ifBlank { loc("Hotspot, portal & TTL", "Hotspot, portal ve TTL", "热点、认证门户与 TTL") }

    val internetSummary = buildList {
        when (netWan?.mode) {
            NetworkPolicyManager.WanMode.CELLULAR -> add(loc("WAN: Cellular", "WAN: Mobil", "WAN：蜂窝网络"))
            NetworkPolicyManager.WanMode.WIFI -> add("WAN: Wi-Fi")
            NetworkPolicyManager.WanMode.USB -> add("WAN: USB")
            NetworkPolicyManager.WanMode.CUSTOM -> add("WAN: ${netWan.interfaceName.ifBlank { loc("Custom", "Özel", "自定义") }}")
            else -> add(loc("WAN: Auto", "WAN: Otomatik", "WAN：自动"))
        }
        if (netStatus?.wanFailoverActive == true) add("Failover")
        if (netStatus?.dhcpServerActive == true) add("DHCP (${netDhcp?.reservations?.size ?: 0})")
        val pfCount = networkState?.portForwards?.count { it.enabled } ?: 0
        val srCount = networkState?.staticRoutes?.count { it.enabled } ?: 0
        if (pfCount > 0) add(loc("$pfCount ports", "$pfCount port", "$pfCount 个端口"))
        if (srCount > 0) add(loc("$srCount routes", "$srCount rota", "$srCount 条路由"))
    }.joinToString(" · ")

    val dnsSecSummary = buildList {
        if (netStatus?.dnsFilterActive == true) add("AdBlock (${netStatus.dnsFilterRulesCount})")
        else if (netDns?.enabled == true) add("DNS: ${netDns.server}")
        else add(loc("DNS: Default", "DNS: Varsayılan", "DNS：默认"))
        if (netFw?.clientIsolation == true) add(loc("Isolation", "İzolasyon", "隔离"))
        if (netFw?.allowlistMode == true) add("Allowlist")
        if (netFw?.synFloodProtection == true) add(loc("SYN guard", "SYN koruma", "SYN 防护"))
        if (hiddenClientsBlocked) add(loc("Block unknown", "Yeni cihaz engeli", "阻止未知设备"))
    }.joinToString(" · ")

    val vpnSummary = buildList {
        if (netStatus?.wgActive == true) add("WG: ${netStatus.wgInterface ?: "wgpr0"} (${if (netStatus.wgRole == "server") loc("Server", "Sunucu", "服务器") else loc("Client", "İstemci", "客户端")})")
        else if (netWg?.enabled == true) add(loc("WG: Pending", "WG: Bekliyor", "WG：等待中"))
        else if (netStatus?.wgKernelSupported == true) add(loc("Kernel WG ✓", "Çekirdek WG ✓", "内核 WG ✓"))
        if (netStatus?.openvpnActive == true) add("OpenVPN (tunpr0)")
        else if (networkState?.openvpn?.enabled == true) add(loc("OpenVPN: Pending", "OpenVPN: Bekliyor", "OpenVPN：等待中"))
        if (netStatus?.vpnApplied == true) add(loc("Tunnel: ${netStatus.vpnInterface ?: "?"}", "Tünel: ${netStatus.vpnInterface ?: "?"}", "隧道：${netStatus.vpnInterface ?: "?"}"))
        else if (netVpn?.enabled == true) add(loc("Tunnel pending", "Tünel bekliyor", "隧道等待中"))
    }.joinToString(" · ").ifBlank { loc("WireGuard, OpenVPN & tunnel", "WireGuard, OpenVPN ve tünel", "WireGuard、OpenVPN 与隧道") }

    val quotaSummary = buildList {
        if (globalPolicy?.enabled == true) add(loc("Shared quota", "Ortak kota", "共享配额"))
        if (globalPolicy != null && (globalPolicy.downMbps > 0L || globalPolicy.upMbps > 0L)) add(loc("Speed limit", "Hız sınırı", "限速"))
        if (netStatus?.qosApplied == true || netQos?.enabled == true) {
            add("QoS" + (netStatus?.shaperBackend?.let { " ($it)" } ?: ""))
        }
        val groupCount = networkState?.groups?.size ?: 0
        if (groupCount > 0) add(loc("$groupCount groups", "$groupCount grup", "$groupCount 个分组"))
    }.joinToString(" · ").ifBlank { loc("Shared quota, QoS & groups", "Ortak kota, QoS ve gruplar", "共享配额、QoS 与分组") }

    val toolsSummary = buildList {
        if (hotspotBootStatus?.autoStartOnBoot == true) add(loc("Hotspot boot auto-start", "Açılışta hotspot", "开机自启热点"))
        add(if (webPanelStatus.running) loc("Web Panel on", "Web Panel açık", "Web 面板已开启") else loc("Web Panel off", "Web Panel kapalı", "Web 面板已关闭"))
        if (coreModule?.pocketdRunning == true) add(loc("Core running", "Core çalışıyor", "Core 运行中"))
        if (networkState?.alerts?.enabled == true) add(loc("Alerts", "Bildirim", "告警"))
    }.joinToString(" · ")

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hubHorizontalMargin = if (LocalConfiguration.current.screenWidthDp >= 600) 24.dp else 16.dp
    Column(modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        MediumFlexibleTopAppBar(
            title = { Text(loc("System settings", "Sistem ayarları", "系统设置")) },
            scrollBehavior = scrollBehavior,
        )
        Box(
            modifier = Modifier.fillMaxSize().verticalScroll(scrollState),
            contentAlignment = Alignment.TopCenter,
        ) {
        Column(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth().padding(horizontal = hubHorizontalMargin),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            ExpressiveSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = loc("Search settings", "Ayarlarda ara", "搜索设置"),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            )

            if (trimmedQuery.isNotEmpty()) {
                if (matches.isEmpty()) {
                    EmptyState(
                        icon = Icons.Outlined.Search,
                        title = loc("No matching settings", "Eşleşen ayar yok", "没有匹配的设置"),
                        body = loc("No settings matched “$query”.", "“$query” için eşleşen ayar bulunamadı.", "没有与“$query”匹配的设置。"),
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
                                        maxLines = 1,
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
                val categories = listOf(
                    SystemCategoryItem(
                        icon = Icons.Outlined.Wifi,
                        title = loc("Wi-Fi & Guest", "Wi-Fi & Misafir", "Wi-Fi 与访客"),
                        summary = wifiSummary,
                        active = netStatus?.portalActive == true ||
                            netPortal?.enabled == true ||
                            ttlState?.ipv4Active == true ||
                            ttlState?.ipv6Active == true ||
                            (hotspotInfo?.forcedBand ?: 0) > 0 ||
                            (hotspotInfo?.forcedFreqMhz ?: 0) > 0,
                        target = SystemSubScreen.WIFI_GUEST,
                    ),
                    SystemCategoryItem(
                        icon = Icons.Outlined.Public,
                        title = loc("Internet & Routing", "İnternet & Yönlendirme", "互联网与路由"),
                        summary = internetSummary,
                        active = (netWan != null && (netWan.mode != NetworkPolicyManager.WanMode.AUTO || netWan.failoverEnabled)) ||
                            netStatus?.wanFailoverActive == true ||
                            netStatus?.dhcpServerActive == true ||
                            netDhcp?.enabled == true ||
                            (netStatus?.portForwardsApplied ?: 0) > 0 ||
                            (netStatus?.staticRoutesApplied ?: 0) > 0,
                        target = SystemSubScreen.INTERNET_ROUTING,
                    ),
                    SystemCategoryItem(
                        icon = Icons.Outlined.Shield,
                        title = loc("DNS & Security", "DNS & Güvenlik", "DNS 与安全"),
                        summary = dnsSecSummary,
                        active = netStatus?.dnsFilterActive == true ||
                            netStatus?.dnsApplied == true ||
                            netDns?.enabled == true ||
                            netFw?.isDefault == false ||
                            hiddenClientsBlocked,
                        target = SystemSubScreen.DNS_SECURITY,
                    ),
                    SystemCategoryItem(
                        icon = Icons.Outlined.VpnKey,
                        title = "VPN",
                        summary = vpnSummary,
                        active = netStatus?.wgActive == true ||
                            netWg?.enabled == true ||
                            netStatus?.openvpnActive == true ||
                            networkState?.openvpn?.enabled == true ||
                            netStatus?.vpnApplied == true ||
                            netVpn?.enabled == true,
                        target = SystemSubScreen.VPN,
                    ),
                    SystemCategoryItem(
                        icon = Icons.Outlined.Tune,
                        title = loc("Quota, QoS & Groups", "Kota, QoS & Gruplar", "配额、QoS 与分组"),
                        summary = quotaSummary,
                        active = globalPolicy?.quotaConfigured == true ||
                            globalPolicy?.speedLimitConfigured == true ||
                            netStatus?.qosApplied == true ||
                            netQos?.enabled == true ||
                            networkState?.groups?.isNotEmpty() == true,
                        target = SystemSubScreen.QUOTA_QOS,
                    ),
                    SystemCategoryItem(
                        icon = Icons.Outlined.Build,
                        title = loc("System & Tools", "Sistem & Araçlar", "系统与工具"),
                        summary = toolsSummary,
                        active = webPanelStatus.running ||
                            hotspotBootStatus?.autoStartOnBoot == true ||
                            networkState?.alerts?.enabled == true,
                        target = SystemSubScreen.SYSTEM_TOOLS,
                    ),
                )

                val tools = listOf(
                    SystemCategoryItem(
                        icon = Icons.Outlined.Hub,
                        title = loc("Live connections", "Canlı bağlantılar", "实时连接"),
                        summary = loc("Active IPv4 flows", "Aktif IPv4 akışları", "当前 IPv4 连接"),
                        active = false,
                        target = SystemSubScreen.CONNECTIONS,
                    ),
                    SystemCategoryItem(
                        icon = Icons.AutoMirrored.Outlined.FactCheck,
                        title = loc("Diagnostics", "Tanılama", "诊断"),
                        summary = loc("Interfaces, neighbors & logs", "Arayüzler, komşular ve günlük", "接口、邻居与日志"),
                        active = false,
                        target = SystemSubScreen.DIAGNOSTICS,
                    ),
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

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        loc("Tools", "Araçlar", "工具"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                        tools.forEachIndexed { index, item ->
                            SystemCategoryListItem(
                                icon = item.icon,
                                title = item.title,
                                summary = item.summary,
                                active = item.active,
                                index = index,
                                count = tools.size,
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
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
    hotspotBootStatus: HotspotBootStatus?,
    isUpdatingHotspotBoot: Boolean,
    isTogglingHotspot: Boolean,
    onSaveHotspotBoot: (Boolean, Int) -> Unit,
    onToggleHotspot: (String) -> Unit,
    onSaveWebPassword: (String) -> Boolean,
    onToggleWebPanel: (Boolean, Int) -> Unit,
    onToggleWebAutoStart: (Boolean) -> Unit,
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
    onSaveClientDnsFilter: (String, NetworkPolicyManager.DnsClientFilterPolicy?) -> Unit = { _, _ -> },
    onSaveAlertPolicy: (NetworkPolicyManager.AlertPolicy) -> Unit,
    onSaveGroups: (List<NetworkPolicyManager.DeviceGroup>) -> Unit,
    onSaveDhcp: (NetworkPolicyManager.DhcpPolicy) -> Unit,
    onSaveWireGuard: (NetworkPolicyManager.WireGuardPolicy) -> Unit,
    onGenerateWgKeypair: suspend () -> Pair<String, String>?,
    onSaveOpenVpn: (NetworkPolicyManager.OpenVpnPolicy, String?) -> Unit,
    onDeleteOpenVpn: () -> Unit = {},
    onRefreshHotspotInfo: () -> Unit = {},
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
    onUndoFeedback: (String, () -> Unit) -> Unit = { msg, _ -> onFeedback(msg, false) },
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val categoryScroll = rememberScrollState()
    var showClearAllDialog by remember { mutableStateOf(false) }
    var showUnknownAutoBlockConfirm by remember { mutableStateOf(false) }
    var showRegenCertConfirm by remember { mutableStateOf(false) }
    var showDiscardCategoryDialog by rememberSaveable(category) { mutableStateOf(false) }
    val webAutoStart = webPanelStatus.autoStart
    val webTlsEnabled = webPanelStatus.tlsEnabled
    var qrPanelUrl by remember { mutableStateOf<String?>(null) }
    var webPortDraft by rememberSaveable(webPanelStatus.port) { mutableStateOf(webPanelStatus.port.toString()) }
    val parsedWebPort = webPortDraft.toIntOrNull()?.takeIf { it in 1024..65535 }
    val caps = ttlState?.capabilities
    val savedV4En = ttlState?.ipv4Enabled == true && caps?.ipv4Supported == true
    val savedV4Ttl = ttlState?.ipv4Ttl ?: 65
    val savedV6En = ttlState?.ipv6Enabled == true && caps?.ipv6Supported == true
    val savedV6Hl = ttlState?.ipv6HopLimit ?: 65
    var ipv4EnabledDraft by rememberSaveable(ttlState?.ipv4Enabled, caps?.ipv4Supported) {
        mutableStateOf(savedV4En)
    }
    var ipv4TtlText by rememberSaveable(ttlState?.ipv4Ttl) {
        mutableStateOf(savedV4Ttl.toString())
    }
    var ipv6EnabledDraft by rememberSaveable(ttlState?.ipv6Enabled, caps?.ipv6Supported) {
        mutableStateOf(savedV6En)
    }
    var ipv6HlText by rememberSaveable(ttlState?.ipv6HopLimit) {
        mutableStateOf(savedV6Hl.toString())
    }
    val parsedV4Ttl = ipv4TtlText.toIntOrNull()?.takeIf { it in 1..255 }
    val parsedV6Hl = ipv6HlText.toIntOrNull()?.takeIf { it in 1..255 }
    val ttlDirty = ipv4EnabledDraft != savedV4En ||
        (ipv4EnabledDraft && ipv4TtlText.trim() != savedV4Ttl.toString()) ||
        ipv6EnabledDraft != savedV6En ||
        (ipv6EnabledDraft && ipv6HlText.trim() != savedV6Hl.toString())

    var portalDirty by rememberSaveable(category) { mutableStateOf(false) }
    var wanDirty by rememberSaveable(category) { mutableStateOf(false) }
    var dhcpDirty by rememberSaveable(category) { mutableStateOf(false) }
    var portForwardDirty by rememberSaveable(category) { mutableStateOf(false) }
    var staticRoutesDirty by rememberSaveable(category) { mutableStateOf(false) }
    var dnsDirty by rememberSaveable(category) { mutableStateOf(false) }
    var firewallDirty by rememberSaveable(category) { mutableStateOf(false) }
    var wireGuardDirty by rememberSaveable(category) { mutableStateOf(false) }
    var vpnDirty by rememberSaveable(category) { mutableStateOf(false) }
    var globalQuotaDirty by rememberSaveable(category) { mutableStateOf(false) }
    var qosDirty by rememberSaveable(category) { mutableStateOf(false) }
    var hotspotBootDirty by rememberSaveable(category) { mutableStateOf(false) }
    var alertDirty by rememberSaveable(category) { mutableStateOf(false) }
    val webPortDirty = !webPanelStatus.running && webPortDraft.trim() != webPanelStatus.port.toString()

    val hasCategoryUnsavedChanges = when (category) {
        SystemSubScreen.WIFI_GUEST -> portalDirty || ttlDirty
        SystemSubScreen.INTERNET_ROUTING -> wanDirty || dhcpDirty || portForwardDirty || staticRoutesDirty
        SystemSubScreen.DNS_SECURITY -> dnsDirty || firewallDirty
        SystemSubScreen.VPN -> wireGuardDirty || vpnDirty
        SystemSubScreen.QUOTA_QOS -> globalQuotaDirty || qosDirty
        SystemSubScreen.SYSTEM_TOOLS -> hotspotBootDirty || webPortDirty || alertDirty
        else -> false
    }
    val handleCategoryBack: () -> Unit = {
        if (hasCategoryUnsavedChanges) {
            showDiscardCategoryDialog = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = true) { handleCategoryBack() }

    val title = when (category) {
        SystemSubScreen.WIFI_GUEST -> loc("Wi-Fi & Guest", "Wi-Fi & Misafir", "Wi-Fi 与访客")
        SystemSubScreen.INTERNET_ROUTING -> loc("Internet & Routing", "İnternet & Yönlendirme", "互联网与路由")
        SystemSubScreen.DNS_SECURITY -> loc("DNS & Security", "DNS & Güvenlik", "DNS 与安全")
        SystemSubScreen.VPN -> "VPN"
        SystemSubScreen.QUOTA_QOS -> loc("Quota, QoS & Groups", "Kota, QoS & Gruplar", "配额、QoS 与分组")
        SystemSubScreen.SYSTEM_TOOLS -> loc("System & Tools", "Sistem & Araçlar", "系统与工具")
        else -> loc("System settings", "Sistem ayarları", "系统设置")
    }

    val categoryScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val catHorizontalMargin = if (LocalConfiguration.current.screenWidthDp >= 600) 24.dp else 16.dp
    Column(modifier = modifier.fillMaxSize().nestedScroll(categoryScrollBehavior.nestedScrollConnection)) {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = {
                IconButton(onClick = handleCategoryBack, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = loc("Back", "Geri", "返回"))
                }
            },
            scrollBehavior = categoryScrollBehavior,
        )
        Box(
            modifier = Modifier.fillMaxSize().verticalScroll(categoryScroll),
            contentAlignment = Alignment.TopCenter,
        ) {
        Column(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth().padding(horizontal = catHorizontalMargin),
        ) {
            Spacer(Modifier.height(8.dp))

            when (category) {
                SystemSubScreen.WIFI_GUEST -> {
                    SectionLabel(loc("Hotspot network settings & channel scanner", "Hotspot ağ ayarları & kanal tarayıcı", "热点网络设置与信道扫描"))
                    HotspotConfigSection(
                        hotspotInfo = hotspotInfo,
                        onOpenSettings = onOpenHotspotSettings,
                        hotspotActive = webPanelStatus.hotspotActive || !hotspotInterfaceName.isNullOrBlank(),
                        helperAvailable = hotspotBootStatus?.helperAvailable != false,
                        isTogglingHotspot = isTogglingHotspot,
                        onRestartHotspot = { onToggleHotspot("restart") },
                        onRefreshHotspotInfo = onRefreshHotspotInfo,
                        onFeedback = onFeedback,
                        onLogAction = onLogAction,
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Captive Portal / Guest Access", "Captive Portal / Misafir Erişim", "认证门户 / 访客访问"))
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
                            onFeedback(loc("$label copied to clipboard.", "$label panoya kopyalandı.", "$label 已复制到剪贴板。"), false)
                        },
                        onFeedback = onFeedback,
                        onUndoFeedback = onUndoFeedback,
                        onDirtyChange = { portalDirty = it },
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Global Hotspot TTL & Hop-Limit", "Genel Hotspot TTL ve Hop-Limit", "全局热点 TTL 与 Hop-Limit"))
                    Card(
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                loc(
                                    "Applies to all hotspot clients. You can configure per-device overrides from the Devices screen.",
                                    "Tüm hotspot istemcilerine uygulanır. Cihaz bazında ayarı Cihazlar ekranından yapabilirsin.",
                                    "适用于所有热点客户端。可在“设备”页面中按设备单独配置。",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            val v4Supported = caps?.ipv4Supported == true
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(loc("IPv4 TTL override", "IPv4 TTL değiştirme", "IPv4 TTL 覆盖"), style = MaterialTheme.typography.titleMediumEmphasized)
                                    Text(
                                        when {
                                            caps == null -> loc("Waiting for root scan", "Root taraması bekleniyor", "等待 root 扫描")
                                            !v4Supported -> caps.ipv4Reason
                                            ttlState.ipv4Active -> if (!ipv4EnabledDraft) {
                                                loc("Active (TTL = ${ttlState.ipv4Ttl}) · Draft: turning off", "Etkin (TTL = ${ttlState.ipv4Ttl}) · Taslak: kapatılıyor", "生效中（TTL = ${ttlState.ipv4Ttl}）· 草稿：关闭")
                                            } else {
                                                loc("Active via ${caps.ipv4Backend.label} (TTL = ${ttlState.ipv4Ttl})", "${caps.ipv4Backend.label} ile etkin (TTL = ${ttlState.ipv4Ttl})", "通过 ${caps.ipv4Backend.label} 生效（TTL = ${ttlState.ipv4Ttl}）")
                                            }
                                            ipv4EnabledDraft -> loc("Draft on (TTL = ${ipv4TtlText.ifBlank { "?" }}) · Tap Apply below", "Taslak açık (TTL = ${ipv4TtlText.ifBlank { "?" }}) · Aşağıdan uygula", "草稿已开启（TTL = ${ipv4TtlText.ifBlank { "?" }}）· 请点击下方应用")
                                            else -> loc("${caps.ipv4Reason} · Off", "${caps.ipv4Reason} · Kapalı", "${caps.ipv4Reason} · 已关闭")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            !v4Supported -> MaterialTheme.colorScheme.error
                                            ipv4EnabledDraft != ttlState.ipv4Active -> MaterialTheme.colorScheme.tertiary
                                            ttlState.ipv4Active -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                ExpressiveSwitch(
                                    checked = ipv4EnabledDraft,
                                    onCheckedChange = { ipv4EnabledDraft = it },
                                    enabled = v4Supported && !isApplyingTtl,
                                )
                            }
                            ExpressiveExpandable(visible = v4Supported && ipv4EnabledDraft, verticalSpacing = 8.dp) {
                                val ttlPresets = listOf(64 to loc("64 (Default)", "64 (Varsayılan)", "64（默认）"), 65 to "65 (+1 Hop)", 128 to "128")
                                ExpressivePresetChipRow(
                                    options = ttlPresets,
                                    selected = ttlPresets.firstOrNull { (preset, _) -> parsedV4Ttl == preset },
                                    label = { it.second },
                                    onSelect = { (preset, _) -> ipv4TtlText = preset.toString() },
                                    enabled = { !isApplyingTtl },
                                )
                                OutlinedTextField(
                                    value = ipv4TtlText,
                                    onValueChange = { ipv4TtlText = it.filter(Char::isDigit).take(3) },
                                    label = { Text(loc("IPv4 TTL value (1–255)", "IPv4 TTL değeri (1–255)", "IPv4 TTL 值（1–255）")) },
                                    singleLine = true,
                                    isError = parsedV4Ttl == null,
                                    supportingText = if (parsedV4Ttl == null) {
                                        { Text(loc("Enter a value between 1 and 255", "1 ile 255 arasında bir değer girin", "请输入 1 到 255 之间的值")) }
                                    } else null,
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            val v6Supported = caps?.ipv6Supported == true
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(loc("IPv6 Hop-Limit override", "IPv6 Hop-Limit değiştirme", "IPv6 Hop-Limit 覆盖"), style = MaterialTheme.typography.titleMediumEmphasized)
                                    Text(
                                        when {
                                            caps == null -> loc("Waiting for root scan", "Root taraması bekleniyor", "等待 root 扫描")
                                            !v6Supported -> caps.ipv6Reason
                                            ttlState.ipv6Active -> if (!ipv6EnabledDraft) {
                                                loc("Active (Hop-Limit = ${ttlState.ipv6HopLimit}) · Draft: turning off", "Etkin (Hop-Limit = ${ttlState.ipv6HopLimit}) · Taslak: kapatılıyor", "生效中（Hop-Limit = ${ttlState.ipv6HopLimit}）· 草稿：关闭")
                                            } else {
                                                loc("Active via ${caps.ipv6Backend.label} (Hop-Limit = ${ttlState.ipv6HopLimit})", "${caps.ipv6Backend.label} ile etkin (Hop-Limit = ${ttlState.ipv6HopLimit})", "通过 ${caps.ipv6Backend.label} 生效（Hop-Limit = ${ttlState.ipv6HopLimit}）")
                                            }
                                            ipv6EnabledDraft -> loc("Draft on (Hop-Limit = ${ipv6HlText.ifBlank { "?" }}) · Tap Apply below", "Taslak açık (Hop-Limit = ${ipv6HlText.ifBlank { "?" }}) · Aşağıdan uygula", "草稿已开启（Hop-Limit = ${ipv6HlText.ifBlank { "?" }}）· 请点击下方应用")
                                            else -> loc("${caps.ipv6Reason} · Off", "${caps.ipv6Reason} · Kapalı", "${caps.ipv6Reason} · 已关闭")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            !v6Supported -> MaterialTheme.colorScheme.error
                                            ipv6EnabledDraft != ttlState.ipv6Active -> MaterialTheme.colorScheme.tertiary
                                            ttlState.ipv6Active -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                ExpressiveSwitch(
                                    checked = ipv6EnabledDraft,
                                    onCheckedChange = { ipv6EnabledDraft = it },
                                    enabled = v6Supported && !isApplyingTtl,
                                )
                            }
                            ExpressiveExpandable(visible = v6Supported && ipv6EnabledDraft, verticalSpacing = 8.dp) {
                                val hlPresets = listOf(64 to loc("64 (Default)", "64 (Varsayılan)", "64（默认）"), 65 to "65 (+1 Hop)", 128 to "128")
                                ExpressivePresetChipRow(
                                    options = hlPresets,
                                    selected = hlPresets.firstOrNull { (preset, _) -> parsedV6Hl == preset },
                                    label = { it.second },
                                    onSelect = { (preset, _) -> ipv6HlText = preset.toString() },
                                    enabled = { !isApplyingTtl },
                                )
                                OutlinedTextField(
                                    value = ipv6HlText,
                                    onValueChange = { ipv6HlText = it.filter(Char::isDigit).take(3) },
                                    label = { Text(loc("IPv6 Hop-Limit value (1–255)", "IPv6 Hop-Limit değeri (1–255)", "IPv6 Hop-Limit 值（1–255）")) },
                                    singleLine = true,
                                    isError = parsedV6Hl == null,
                                    supportingText = if (parsedV6Hl == null) {
                                        { Text(loc("Enter a value between 1 and 255", "1 ile 255 arasında bir değer girin", "请输入 1 到 255 之间的值")) }
                                    } else null,
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            val overrideCount = ttlState?.clientOverrides?.size ?: 0
                            if (overrideCount > 0) {
                                Text(
                                    loc(
                                        "$overrideCount device(s) have custom TTL/Hop-Limit rules (editable from the Devices tab).",
                                        "$overrideCount cihaz için özel TTL/Hop-Limit kuralı tanımlı (Cihazlar sekmesinden düzenlenebilir).",
                                        "$overrideCount 台设备有自定义 TTL/Hop-Limit 规则（可在“设备”标签页中编辑）。",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }

                            ttlState?.lastError?.let { errorMsg ->
                                Text(errorMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }

                            UnsavedChangesBanner(
                                visible = ttlDirty,
                                onDiscard = {
                                    ipv4EnabledDraft = savedV4En
                                    ipv4TtlText = savedV4Ttl.toString()
                                    ipv6EnabledDraft = savedV6En
                                    ipv6HlText = savedV6Hl.toString()
                                },
                            )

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
                                            ) { Text(if (isApplyingTtl) loc("Applying…", "Uygulanıyor…", "正在应用…") else loc("Apply global TTL", "Genel TTL uygula", "应用全局 TTL"), maxLines = 1, softWrap = false) }
                                        },
                                        menuContent = { state ->
                                            DropdownMenuItem(
                                                text = { Text(loc("Apply global TTL", "Genel TTL uygula", "应用全局 TTL")) },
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
                                                ) { Text(loc("Disable", "Kapat", "停用"), maxLines = 1, softWrap = false) }
                                            },
                                            menuContent = { state ->
                                                DropdownMenuItem(
                                                    text = { Text(loc("Disable", "Kapat", "停用")) },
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
                    SectionLabel(loc("WAN internet source", "WAN internet kaynağı", "WAN 互联网来源"))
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
                        onDirtyChange = { wanDirty = it },
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("DHCP reservations & custom pool", "DHCP rezervasyonu ve özel havuz", "DHCP 保留地址与自定义地址池"))
                    DhcpPolicySection(
                        networkState = networkState,
                        clients = hotspotClients,
                        deviceNames = deviceNames,
                        isApplying = isApplyingNetwork,
                        onSave = onSaveDhcp,
                        onUndoFeedback = onUndoFeedback,
                        onDirtyChange = { dhcpDirty = it },
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Active DHCP leases", "Aktif DHCP kiraları", "当前 DHCP 租约"))
                    var pendingReserveConfirm by remember { mutableStateOf<Pair<NetworkPolicyManager.DhcpLeaseInfo, NetworkPolicyManager.DhcpPolicy>?>(null) }
                    fun buildReserveCandidate(
                        baseDhcp: NetworkPolicyManager.DhcpPolicy,
                        lease: NetworkPolicyManager.DhcpLeaseInfo,
                    ): NetworkPolicyManager.DhcpPolicy {
                        val macKey = lease.mac.lowercase().trim()
                        val host = deviceNames[macKey]?.takeIf(String::isNotBlank) ?: lease.hostname.trim()
                        val updatedRes = baseDhcp.reservations.filterNot { it.mac.equals(macKey, ignoreCase = true) || it.ipv4 == lease.ipv4 } +
                            NetworkPolicyManager.DhcpReservation(mac = macKey, ipv4 = lease.ipv4, hostname = host)
                        return baseDhcp.copy(enabled = true, reservations = updatedRes)
                    }
                    DhcpLeasesSection(
                        leases = networkState?.status?.dhcpLeases.orEmpty(),
                        deviceNames = deviceNames,
                        reservations = networkState?.dhcp?.reservations.orEmpty(),
                        isApplying = isApplyingNetwork,
                        onReserveLease = { lease ->
                            val curDhcp = networkState?.dhcp ?: NetworkPolicyManager.DhcpPolicy()
                            if (!curDhcp.enabled && curDhcp.mode == NetworkPolicyManager.DhcpMode.FULL && curDhcp.customSubnet.isNotBlank()) {
                                pendingReserveConfirm = lease to curDhcp
                            } else {
                                onSaveDhcp(buildReserveCandidate(curDhcp, lease))
                            }
                        },
                    )
                    pendingReserveConfirm?.let { (lease, snapshotDhcp) ->
                        val activatesCustomSubnet = !snapshotDhcp.enabled &&
                            snapshotDhcp.mode == NetworkPolicyManager.DhcpMode.FULL &&
                            snapshotDhcp.customSubnet.isNotBlank()
                        AlertDialog(
                            onDismissRequest = { pendingReserveConfirm = null },
                            title = {
                                Text(
                                    if (activatesCustomSubnet) {
                                        loc("Enable DHCP & custom subnet?", "DHCP ve özel alt ağ açılsın mı?", "启用 DHCP 和自定义子网？")
                                    } else {
                                        loc("Confirm DHCP reservation?", "DHCP rezervasyonu onaylansın mı?", "确认 DHCP 保留地址？")
                                    },
                                )
                            },
                            text = {
                                Text(
                                    if (activatesCustomSubnet) {
                                        loc(
                                            "Saving this reservation will enable DHCP in Full mode and activate the saved custom subnet (${snapshotDhcp.customSubnet}), changing the hotspot gateway address.",
                                            "Bu rezervasyonu kaydetmek DHCP'yi Tam modda açacak ve kayıtlı özel alt ağı (${snapshotDhcp.customSubnet}) etkinleştirerek hotspot ağ geçidi adresini değiştirecektir.",
                                            "保存此保留地址将以完整模式启用 DHCP，并激活已保存的自定义子网（${snapshotDhcp.customSubnet}），这将更改热点网关地址。",
                                        )
                                    } else {
                                        loc(
                                            "DHCP settings changed while this dialog was open. Confirm saving the reservation for ${lease.mac} (${lease.ipv4}) on the updated policy.",
                                            "Bu pencere açıkken DHCP ayarları değişti. ${lease.mac} (${lease.ipv4}) rezervasyonunu güncel politika üzerinde kaydetmeyi onaylayın.",
                                            "此对话框打开期间 DHCP 设置已更改。请确认在最新策略上保存 ${lease.mac}（${lease.ipv4}）的保留地址。",
                                        )
                                    },
                                )
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingReserveConfirm = null }, shapes = ButtonDefaults.shapes()) {
                                    Text(loc("Cancel", "İptal", "取消"))
                                }
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        val latestDhcp = networkState?.dhcp ?: NetworkPolicyManager.DhcpPolicy()
                                        if (latestDhcp != snapshotDhcp) {
                                            pendingReserveConfirm = lease to latestDhcp
                                        } else {
                                            pendingReserveConfirm = null
                                            onSaveDhcp(buildReserveCandidate(latestDhcp, lease))
                                        }
                                    },
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(
                                        if (activatesCustomSubnet) loc("Enable & Reserve", "Aç ve Rezerve Et", "启用并保留")
                                        else loc("Confirm & Reserve", "Onayla ve Rezerve Et", "确认并保留"),
                                    )
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Port forwarding (DNAT)", "Port yönlendirme (DNAT)", "端口转发（DNAT）"))
                    PortForwardSection(
                        networkState = networkState,
                        clients = hotspotClients,
                        deviceNames = deviceNames,
                        isApplying = isApplyingNetwork,
                        onSave = onSavePortForwards,
                        onDirtyChange = { portForwardDirty = it },
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Static routes", "Statik rotalar", "静态路由"))
                    StaticRoutesSection(
                        networkState = networkState,
                        isApplying = isApplyingNetwork,
                        onSave = onSaveStaticRoutes,
                        onDirtyChange = { staticRoutesDirty = it },
                    )
                }

                SystemSubScreen.DNS_SECURITY -> {
                    SectionLabel("Hotspot DNS & AdBlock")
                    HotspotDnsSection(
                        networkState = networkState,
                        clients = hotspotClients,
                        deviceNames = deviceNames,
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
                        onSaveClientDnsFilter = onSaveClientDnsFilter,
                        onTest = onTestDns,
                        onFeedback = onFeedback,
                        onDirtyChange = { dnsDirty = it },
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("LAN isolation & firewall", "LAN izolasyonu ve güvenlik duvarı", "LAN 隔离与防火墙"))
                    FirewallPolicySection(
                        networkState = networkState,
                        clients = hotspotClients,
                        deviceNames = deviceNames,
                        webPanelPort = webPanelStatus.port,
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
                        onUndoFeedback = onUndoFeedback,
                        onDirtyChange = { firewallDirty = it },
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Unknown devices", "Bilinmeyen cihazlar", "未知设备"))
                    Card(
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(loc("Auto-block new devices", "Yeni cihazları otomatik engelle", "自动阻止新设备"), style = MaterialTheme.typography.titleMediumEmphasized)
                                Text(
                                    loc(
                                        "Devices joining the network for the first time are detected by pocketd in the background (even when the app is closed). When enabled, new MACs are blocked automatically; you can unblock them from the Devices tab.",
                                        "Ağa ilk kez bağlanan cihazlar pocketd tarafından arka planda (uygulama kapalıyken de) algılanır. Bu anahtar açıksa yeni MAC otomatik engellenir; engeli Cihazlar sekmesinden kaldırabilirsin.",
                                        "首次加入网络的设备由 pocketd 在后台检测（即使应用已关闭）。启用后，新 MAC 会被自动阻止；可在“设备”标签页中解除阻止。",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            ExpressiveSwitch(
                                checked = hiddenClientsBlocked,
                                onCheckedChange = { wantEnabled ->
                                    if (wantEnabled && !hiddenClientsBlocked) {
                                        showUnknownAutoBlockConfirm = true
                                    } else {
                                        onToggleHiddenClientsBlock(wantEnabled)
                                    }
                                },
                            )
                        }
                    }
                }

                SystemSubScreen.VPN -> {
                    SectionLabel(loc("Built-in WireGuard / OpenVPN", "Dahili WireGuard / OpenVPN", "内置 WireGuard / OpenVPN"))
                    WireGuardSection(
                        networkState = networkState,
                        isApplying = isApplyingNetwork,
                        onSaveWireGuard = onSaveWireGuard,
                        onGenerateKeypair = onGenerateWgKeypair,
                        onSaveOpenVpn = onSaveOpenVpn,
                        onDeleteOpenVpn = onDeleteOpenVpn,
                        onCopyText = { label, text ->
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
                            onFeedback(loc("$label copied to clipboard.", "$label panoya kopyalandı.", "$label 已复制到剪贴板。"), false)
                        },
                        onFeedback = onFeedback,
                        onUndoFeedback = onUndoFeedback,
                        onDirtyChange = { wireGuardDirty = it },
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Hotspot VPN tunnel routing", "Hotspot VPN tünel yönlendirme", "热点 VPN 隧道路由"))
                    VpnPolicySection(
                        networkState = networkState,
                        clients = hotspotClients,
                        deviceNames = deviceNames,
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
                        onDirtyChange = { vpnDirty = it },
                    )
                }

                SystemSubScreen.QUOTA_QOS -> {
                    SectionLabel(loc("Shared hotspot quota & usage", "Ortak hotspot kotası ve kullanım", "共享热点配额与用量"))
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
                        onDirtyChange = { globalQuotaDirty = it },
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("QoS & priority profiles", "QoS ve öncelik profilleri", "QoS 与优先级配置"))
                    QosPolicySection(
                        networkState = networkState,
                        speedUnit = speedUnit,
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
                        onDirtyChange = { qosDirty = it },
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Device groups & profiles", "Cihaz grupları ve profilleri", "设备分组与配置"))
                    DeviceGroupsSection(
                        networkState = networkState,
                        clients = hotspotClients,
                        deviceNames = deviceNames,
                        speedUnit = speedUnit,
                        isApplying = isApplyingNetwork,
                        onSave = onSaveGroups,
                        onFeedback = onFeedback,
                    )
                }

                SystemSubScreen.SYSTEM_TOOLS -> {
                    SectionLabel(loc("Language", "Dil", "语言"))
                    Card(
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    loc("App language", "Uygulama dili", "应用语言"),
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                )
                                Text(
                                    loc(
                                        "Applies immediately across the entire app.",
                                        "Tüm uygulamada anında uygulanır.",
                                        "在整个应用内立即生效。",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            ConnectedChoiceButtonGroup(
                                options = AppLanguage.entries,
                                selected = AppLocale.currentLanguage,
                                label = { lang ->
                                    when (lang) {
                                        AppLanguage.SYSTEM -> loc("System", "Sistem", "跟随系统")
                                        AppLanguage.ENGLISH -> "English"
                                        AppLanguage.TURKISH -> "Türkçe"
                                        AppLanguage.CHINESE -> "简体中文"
                                    }
                                },
                                onSelect = { lang -> AppLocale.setLanguage(context, lang) },
                                scrollable = true,
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Hotspot Control & Boot Auto-Start", "Hotspot Kontrolü & Açılışta Başlatma", "热点控制与开机自启"))
                    HotspotBootControlSection(
                        status = hotspotBootStatus,
                        hotspotActive = webPanelStatus.hotspotActive || !hotspotInterfaceName.isNullOrBlank(),
                        hotspotInterfaceName = webPanelStatus.interfaceName ?: hotspotInterfaceName,
                        isUpdating = isUpdatingHotspotBoot,
                        isToggling = isTogglingHotspot,
                        onSave = onSaveHotspotBoot,
                        onToggle = onToggleHotspot,
                        onDirtyChange = { hotspotBootDirty = it },
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Local Web Admin Panel", "Yerel Web Yönetim Paneli", "本地 Web 管理面板"))
                    Card(
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (webPanelStatus.running) loc("Web panel running", "Web paneli çalışıyor", "Web 面板运行中") else loc("Web panel stopped", "Web paneli kapalı", "Web 面板已停止"),
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                    )
                                    Text(
                                        if (webPanelStatus.running && (webPanelStatus.url ?: webPanelStatus.localUrl) != null) {
                                            loc(
                                                "${webPanelStatus.url ?: webPanelStatus.localUrl} · Hotspot LAN / local only",
                                                "${webPanelStatus.url ?: webPanelStatus.localUrl} · Yalnızca hotspot LAN / yerel",
                                                "${webPanelStatus.url ?: webPanelStatus.localUrl} · 仅限热点 LAN / 本地访问",
                                            )
                                        } else if (!webPasswordConfigured) {
                                            loc(
                                                "Set an admin password below before starting the Web Admin Panel.",
                                                "Web Yönetim Panelini başlatmadan önce aşağıdan yönetici parolası belirleyin.",
                                                "启动 Web 管理面板前，请在下方设置管理员密码。",
                                            )
                                        } else {
                                            loc(
                                                "Local management console hosted inside Core (pocketd).",
                                                "Core (pocketd) içinde barındırılan yerel yönetim konsolu.",
                                                "托管在 Core（pocketd）内的本地管理控制台。",
                                            )
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (webPanelStatus.running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ExpressiveSwitch(
                                    checked = webPanelStatus.running,
                                    onCheckedChange = { wantRunning ->
                                        if (wantRunning && !webPasswordConfigured) {
                                            onFeedback(
                                                loc(
                                                    "Set an admin password first in the field below.",
                                                    "Önce aşağıdaki alandan yönetici parolası belirleyin.",
                                                    "请先在下方设置管理员密码。",
                                                ),
                                                true,
                                            )
                                        } else {
                                            onToggleWebPanel(wantRunning, parsedWebPort ?: CoreWebPanelManager.DEFAULT_PORT)
                                        }
                                    },
                                    enabled = webPanelStatus.running || (webPasswordConfigured && parsedWebPort != null),
                                )
                            }

                            val activePanelUrl = webPanelStatus.url ?: webPanelStatus.localUrl
                            ExpressiveExpandable(visible = webPanelStatus.running && activePanelUrl != null, verticalSpacing = 0.dp) {
                                activePanelUrl?.let { panelUrl ->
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
                                                    Icon(Icons.Outlined.QrCode2, contentDescription = loc("Web panel QR code", "Web paneli QR kodu", "Web 面板二维码"))
                                                }
                                            },
                                            menuContent = { state ->
                                                DropdownMenuItem(
                                                    text = { Text(loc("Show QR code", "QR kodu göster", "显示二维码")) },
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
                                                ) { Text(loc("Copy URL", "Adresi kopyala", "复制 URL"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                            },
                                            menuContent = { state ->
                                                DropdownMenuItem(
                                                    text = { Text(loc("Copy URL", "Adresi kopyala", "复制 URL")) },
                                                    onClick = { state.dismiss(); onCopyWebUrl(panelUrl) },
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
                                label = { Text(loc("Port", "Port", "端口")) },
                                singleLine = true,
                                enabled = !webPanelStatus.running,
                                isError = !webPanelStatus.running && parsedWebPort == null,
                                supportingText = if (!webPanelStatus.running && parsedWebPort == null) {
                                    { Text(loc("1024–65535", "1024–65535", "1024–65535")) }
                                } else null,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(loc("Auto-start on boot", "Açılışta otomatik başlat", "开机自动启动"), style = MaterialTheme.typography.titleMediumEmphasized)
                                    Text(
                                        loc(
                                            "Automatically starts the web panel when the Core service (pocketd) launches.",
                                            "Core servisi (pocketd) başladığında web paneli otomatik açılır.",
                                            "Core 服务（pocketd）启动时自动启动 Web 面板。",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ExpressiveSwitch(
                                    checked = webAutoStart,
                                    onCheckedChange = onToggleWebAutoStart,
                                )
                            }

                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(loc("HTTPS (Local TLS)", "HTTPS (Yerel TLS)", "HTTPS（本地 TLS）"), style = MaterialTheme.typography.titleMediumEmphasized)
                                    Text(
                                        loc(
                                            "Encrypts hotspot LAN access with a self-signed TLS certificate. Browsers may show a security warning on first visit.",
                                            "Hotspot LAN erişimini kendinden imzalı TLS sertifikası ile şifreler. Tarayıcı ilk bağlantıda güvenlik uyarısı gösterebilir.",
                                            "使用自签名 TLS 证书加密热点 LAN 访问。浏览器首次访问时可能显示安全警告。",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ExpressiveSwitch(
                                    checked = webTlsEnabled,
                                    onCheckedChange = onToggleWebTls,
                                )
                            }

                            if (!webTlsEnabled) {
                                Text(
                                    loc(
                                        "Warning: HTTP transmits admin credentials and session cookies without encryption over the hotspot LAN. Enable HTTPS (Local TLS) for shared networks.",
                                        "Uyarı: HTTP modunda yönetici parolası ve oturum çerezleri hotspot yerel ağında şifresiz iletilir. Paylaşılan ağlarda HTTPS (Yerel TLS) açmanız önerilir.",
                                        "警告：HTTP 模式下管理员凭据与会话 Cookie 在热点局域网内明文传输。建议在共享网络中启用 HTTPS（本地 TLS）。",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            val activeFingerprint = webPanelStatus.certFingerprint
                            ExpressiveExpandable(visible = webTlsEnabled || activeFingerprint != null, verticalSpacing = 6.dp) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        if (activeFingerprint != null) "SHA-256: $activeFingerprint"
                                        else loc(
                                            "Certificate is generated automatically when the panel first starts with HTTPS.",
                                            "Sertifika, panel HTTPS ile ilk başlatıldığında otomatik oluşturulur.",
                                            "面板首次以 HTTPS 启动时会自动生成证书。",
                                        ),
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
                                                    ) { Text(loc("Copy fingerprint", "Parmak izini kopyala", "复制指纹"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                                },
                                                menuContent = { state ->
                                                    DropdownMenuItem(
                                                        text = { Text(loc("Copy fingerprint", "Parmak izini kopyala", "复制指纹")) },
                                                        onClick = { state.dismiss(); onCopyCertFingerprint(activeFingerprint) },
                                                    )
                                                },
                                            )
                                        }
                                        customItem(
                                            buttonGroupContent = {
                                                val interactionSource = remember { MutableInteractionSource() }
                                                TextButton(
                                                    onClick = { showRegenCertConfirm = true },
                                                    shapes = ButtonDefaults.shapes(),
                                                    interactionSource = interactionSource,
                                                    modifier = Modifier.animateWidth(interactionSource),
                                                ) { Text(loc("Regenerate cert", "Sertifikayı yenile", "重新生成证书"), maxLines = 1, softWrap = false) }
                                            },
                                            menuContent = { state ->
                                                DropdownMenuItem(
                                                    text = { Text(loc("Regenerate cert", "Sertifikayı yenile", "重新生成证书")) },
                                                    onClick = {
                                                        state.dismiss()
                                                        showRegenCertConfirm = true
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
                    SectionLabel(loc("Event alerts & Webhook", "Olay bildirimleri ve Webhook", "事件告警与 Webhook"))
                    AlertPolicySection(
                        networkState = networkState,
                        isApplying = isApplyingNetwork,
                        onSave = onSaveAlertPolicy,
                        onFeedback = onFeedback,
                        onDirtyChange = { alertDirty = it },
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Network diagnostics & Wake-on-LAN", "Ağ tanılama ve Wake-on-LAN", "网络诊断与局域网唤醒"))
                    NetworkToolsSection(
                        clients = hotspotClients,
                        deviceNames = deviceNames,
                        hotspotInterfaceName = hotspotInterfaceName,
                        onLogAction = onLogAction,
                        onFeedback = onFeedback,
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Settings backup", "Ayar yedekleme", "设置备份"))
                    BackupSection(isBusy = isBackupBusy, onExport = onBackupExport, onRestore = onBackupRestore)
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Core module & service", "Core modül ve servis", "Core 模块与服务"))
                    CoreModuleSection(
                        coreModule = coreModule,
                        isRestarting = isRestartingCore,
                        onRestart = onRestartCore,
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(loc("Emergency recovery & reset", "Acil kurtarma ve temizlik", "紧急恢复与重置"))
                    Card(
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                loc("Remove all rules", "Tüm kuralları kaldır", "移除所有规则"),
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                loc(
                                    "Clears all device speed/quota/block rules, global policy, TTL, DNS, firewall, QoS, VPN, WAN, port forwards, and static routes, restoring default hotspot behavior. Device names, web password, and usage history are preserved.",
                                    "Tüm cihaz hız/kota/engel kurallarını, ortak politikayı, TTL, DNS, güvenlik duvarı, QoS, VPN, WAN, port yönlendirme ve statik rotaları temizleyip hotspot'u varsayılan davranışa döndürür. Cihaz adları, web parolası ve kullanım geçmişi korunur.",
                                    "清除所有设备限速/配额/阻止规则、全局策略、TTL、DNS、防火墙、QoS、VPN、WAN、端口转发和静态路由，恢复默认热点行为。设备名称、Web 密码和用量历史将被保留。",
                                ),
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
                                Text(if (isClearingAllPolicies) loc("Clearing rules…", "Kurallar temizleniyor…", "正在清除规则…") else loc("Remove all rules", "Tüm kuralları kaldır", "移除所有规则"))
                            }
                        }
                    }
                }

                else -> Unit
            }
            Spacer(Modifier.height(28.dp))
        }
        }
    }
    qrPanelUrl?.let { url ->
        QrCodeDialog(
            title = loc("Web Panel QR", "Web Paneli QR", "Web 面板二维码"),
            payload = url,
            subtitle = url,
            onCopy = { onCopyWebUrl(url) },
            onDismiss = { qrPanelUrl = null },
        )
    }
    if (showDiscardCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardCategoryDialog = false },
            title = { Text(loc("Discard unsaved changes?", "Kaydedilmemiş değişikliklerden vazgeçilsin mi?", "放弃未保存的更改？")) },
            text = {
                Text(
                    loc(
                        "You have unsaved changes in $title. Leave without saving?",
                        "$title ekranında kaydedilmemiş değişiklikleriniz var. Kaydetmeden çıkılsın mı?",
                        "$title 中有未保存的更改。确定不保存直接离开吗？",
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { showDiscardCategoryDialog = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Keep editing", "Düzenlemeye devam et", "继续编辑"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardCategoryDialog = false
                        onBack()
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Discard", "Vazgeç", "放弃"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
    if (showUnknownAutoBlockConfirm) {
        AlertDialog(
            onDismissRequest = { showUnknownAutoBlockConfirm = false },
            title = { Text(loc("Enable auto-block for new devices?", "Yeni cihazlar otomatik engellensin mi?", "启用新设备自动阻止？")) },
            text = {
                Text(
                    loc(
                        "Modern phones and laptops use Randomized / Private Wi-Fi MAC addresses by default. If your own device reconnects with a new MAC address, it will be blocked automatically until you unblock it from the Devices tab.",
                        "Modern telefon ve bilgisayarlar varsayılan olarak Rastgele (Özel Wi-Fi) MAC adresi kullanır. Kendi cihazınız yeni bir MAC ile bağlanırsa otomatik engellenir; erişimi Cihazlar sekmesinden açabilirsiniz.",
                        "现代手机和电脑默认使用随机（私有 Wi-Fi）MAC 地址。如果您的设备使用新 MAC 重新连接，将被自动阻止，需在“设备”页解除阻止。",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnknownAutoBlockConfirm = false
                        onToggleHiddenClientsBlock(true)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Enable", "Etkinleştir", "启用")) }
            },
            dismissButton = {
                TextButton(onClick = { showUnknownAutoBlockConfirm = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
        )
    }
    if (showRegenCertConfirm) {
        AlertDialog(
            onDismissRequest = { showRegenCertConfirm = false },
            title = { Text(loc("Regenerate TLS certificate?", "TLS sertifikası yenilensin mi?", "重新生成 TLS 证书？")) },
            text = {
                Text(
                    loc(
                        "Active HTTPS browser sessions will disconnect and browsers will prompt to trust the new self-signed certificate on next visit.",
                        "Açık HTTPS tarayıcı oturumları kesilir ve tarayıcılar bir sonraki girişte yeni sertifika için tekrar onay ister.",
                        "当前活跃的 HTTPS 浏览器会话将断开，下次访问时浏览器会提示信任新证书。",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRegenCertConfirm = false
                        onRegenerateWebCert()
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Regenerate", "Yenile", "重新生成")) }
            },
            dismissButton = {
                TextButton(onClick = { showRegenCertConfirm = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
        )
    }
    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text(loc("Remove all rules?", "Tüm kurallar kaldırılsın mı?", "移除所有规则？")) },
            text = {
                Text(
                    loc(
                        "This removes all device speed/quota/block profiles and Pocket Router network rules. Device names, web password, and usage history will not be deleted.",
                        "Bu işlem tüm cihaz hız/kota/engel profillerini ve Pocket Router ağ kurallarını temizler. Cihaz adları, web parolası ve kullanım geçmişi silinmez.",
                        "这将移除所有设备限速/配额/阻止配置及 Pocket Router 网络规则。设备名称、Web 密码和用量历史不会被删除。",
                    ),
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
                ) { Text(loc("Yes, clear", "Evet, temizle", "确认清除")) }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }, shapes = ButtonDefaults.shapes()) { Text(loc("Cancel", "Vazgeç", "取消")) }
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
                    Text(loc("Admin password", "Yönetici parolası", "管理员密码"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        if (configured) loc("Configured", "Ayarlandı", "已配置") else loc("Required for web panel", "Web paneli için gerekli", "Web 面板必填"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (configured) {
                    FilledTonalButton(onClick = { if (editing) reset() else editing = true }, shapes = ButtonDefaults.shapes()) {
                        Text(if (editing) loc("Cancel", "Vazgeç", "取消") else loc("Change", "Değiştir", "更改"))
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
                        label = { Text(if (configured) loc("New password", "Yeni parola", "新密码") else loc("Password", "Parola", "密码")) },
                        supportingText = {
                            Text(
                                if (configured) loc("At least 6 characters. Active web sessions will be signed out.", "En az 6 karakter. Açık web oturumları kapatılır.", "至少 6 个字符。当前 Web 会话将被注销。")
                                else loc("At least 6 characters", "En az 6 karakter", "至少 6 个字符"),
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = { visible = !visible }, shapes = IconButtonDefaults.shapes()) {
                                Icon(
                                    if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (visible) loc("Hide password", "Parolayı gizle", "隐藏密码") else loc("Show password", "Parolayı göster", "显示密码"),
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
                            if (configured) loc("Update password", "Parolayı güncelle", "更新密码") else loc("Save password", "Parolayı kaydet", "保存密码"),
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
    onFeedback: (String, Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val diagHorizontalMargin = if (LocalConfiguration.current.screenWidthDp >= 600) 24.dp else 16.dp
    var showClearAuditConfirm by remember { mutableStateOf(false) }
    val currentLanguage = AppLocale.currentLanguage
    val dateTimeFormatter = remember(currentLanguage) {
        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.MEDIUM, AppLocale.locale())
    }
    LaunchedEffect(Unit) { onRefreshLogs() }
    Column(modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        TopAppBar(
            title = { Text(loc("Diagnostics & logs", "Tanılama ve günlükler", "诊断与日志")) },
            navigationIcon = {
                IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = loc("Go back", "Geri dön", "返回"))
                }
            },
            scrollBehavior = scrollBehavior,
        )
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = diagHorizontalMargin, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "diag_header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(loc("Root and networking capabilities detected on this device", "Cihazda bulunan root ve ağ yetenekleri", "此设备检测到的 root 与网络能力"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onScan, enabled = !isScanning, shapes = ButtonDefaults.shapes()) {
                        Icon(Icons.Outlined.Refresh, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isScanning) loc("Scanning…", "Taranıyor…", "正在扫描…") else loc("Run scan", "Taramayı çalıştır", "开始扫描"))
                    }
                }
            }

            if (result == null) {
                item(key = "diag_empty") {
                    EmptyState(Icons.AutoMirrored.Outlined.FactCheck, loc("No diagnostics yet", "Henüz tanılama yok", "暂无诊断信息"), loc("Scan has not been run yet.", "Tarama henüz yapılmadı.", "尚未执行扫描。"))
                }
            } else {
                item(key = "diag_tools") {
                    Card(
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionLabel(loc("Network tools", "Ağ araçları", "网络工具"))
                            listOf("ip", "tc", "nft", "iptables", "ip6tables").forEach { name ->
                                val status = result.tools[name] ?: loc("Unknown", "Bilinmiyor", "未知")
                                ToolRow(name, status)
                            }
                        }
                    }
                }

                item(key = "diag_ifaces") {
                    Card(
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionLabel(loc("Network interfaces", "Ağ arayüzleri", "网络接口"))
                            if (result.interfaces.isEmpty()) {
                                Text(loc("Could not retrieve interface info.", "Arayüz bilgisi alınamadı.", "无法获取接口信息。"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                result.interfaces.forEach { info ->
                                    ToolRow(info.name, info.addresses.joinToString().ifBlank { loc("No IP address", "IP adresi yok", "无 IP 地址") })
                                }
                            }
                        }
                    }
                }

                item(key = "diag_neighbors") {
                    Card(
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionLabel(loc("Neighbor table", "Komşu tablosu", "邻居表"))
                            Text(
                                loc(
                                    "${result.neighbors.size} IPv4 entries. Not all may be hotspot clients.",
                                    "${result.neighbors.size} IPv4 kaydı. Hepsi hotspot istemcisi olmayabilir.",
                                    "${result.neighbors.size} 条 IPv4 记录。并非全部都是热点客户端。",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            result.neighbors.forEach { neighbor ->
                                ToolRow(neighbor.address, "${neighbor.mac ?: loc("No MAC", "MAC yok", "无 MAC")} · ${neighbor.interfaceName ?: "?"} · ${neighbor.state}")
                            }
                        }
                    }
                }

                item(key = "diag_clients") {
                    Card(
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionLabel(loc("Hotspot clients", "Hotspot istemcileri", "热点客户端"))
                            val onlineCount = result.hotspotClients.count { it.isPresenceKnown && it.isOnline }
                            val offlineCount = result.hotspotClients.count { it.isPresenceKnown && !it.isOnline }
                            val unknownCount = result.hotspotClients.count { !it.isPresenceKnown }
                            Text(
                                when {
                                    onlineCount > 0 -> loc(
                                        "$onlineCount connected client(s) verified; $offlineCount known device(s) offline.",
                                        "$onlineCount bağlı istemci doğrulandı; $offlineCount bilinen cihaz çevrimdışı.",
                                        "已确认 $onlineCount 台已连接客户端；$offlineCount 台已知设备离线。",
                                    )
                                    offlineCount > 0 -> loc(
                                        "No connected devices right now; $offlineCount known device(s) offline.",
                                        "Şu an bağlı cihaz yok; $offlineCount bilinen cihaz çevrimdışı.",
                                        "当前没有已连接设备；$offlineCount 台已知设备离线。",
                                    )
                                    unknownCount > 0 -> loc(
                                        "Connection state unavailable; showing last record for $unknownCount device(s).",
                                        "Bağlantı durumu alınamadı; $unknownCount cihazın son kaydı gösteriliyor.",
                                        "连接状态不可用；显示 $unknownCount 台设备的最后记录。",
                                    )
                                    else -> loc(
                                        "Could not read client list from Android tethering service.",
                                        "Android tethering servisinden istemci bilgisi alınamadı.",
                                        "无法从 Android 网络共享服务读取客户端列表。",
                                    )
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item(key = "diag_copy_summary") {
                    FilledTonalButton(
                        onClick = {
                            copyReport(context, result, ttlState)
                            onFeedback(loc("Diagnostic summary copied to clipboard.", "Tanı özeti panoya kopyalandı.", "诊断摘要已复制到剪贴板。"), false)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.FactCheck, null)
                        Spacer(Modifier.width(8.dp))
                        Text(loc("Copy diagnostic summary", "Tanı özetini kopyala", "复制诊断摘要"))
                    }
                }
            }

            if (daemonErrTail.isNotBlank()) {
                item(key = "diag_err_tail") {
                    Card(
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    loc("pocketd.err error log", "pocketd.err hata günlüğü", "pocketd.err 错误日志"),
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = {
                                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText("pocketd.err", daemonErrTail))
                                        onFeedback(loc("Error log copied to clipboard.", "Hata günlüğü panoya kopyalandı.", "错误日志已复制到剪贴板。"), false)
                                    },
                                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(loc("Copy", "Kopyala", "复制"), maxLines = 1, softWrap = false)
                                }
                            }
                            SelectionContainer {
                                Text(
                                    daemonErrTail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
            }

            if (daemonEvents.isNotEmpty()) {
                item(key = "diag_unknown_events") {
                    Card(
                        shape = MaterialTheme.shapes.largeIncreased,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionLabel(loc("Unknown device events", "Bilinmeyen cihaz olayları", "未知设备事件"))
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
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = if (ev.blocked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                                    ) {
                                        Text(
                                            if (ev.blocked) loc("Blocked", "Engellendi", "已阻止") else loc("Detected", "Algılandı", "已检测"),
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
            }

            item(key = "diag_audit_log") {
                Card(
                    shape = MaterialTheme.shapes.largeIncreased,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(loc("Local action log", "Yerel işlem günlüğü", "本地操作日志"), style = MaterialTheme.typography.titleMediumEmphasized)
                                Text(loc("Stored only on this device", "Yalnızca bu cihazda saklanır", "仅存储在此设备上"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = onRefreshLogs, shapes = ButtonDefaults.shapes()) { Text(loc("Refresh", "Yenile", "刷新")) }
                        }
                        if (auditEntries.isEmpty()) {
                            Text(
                                loc("No policy or recovery actions recorded yet.", "Henüz kaydedilmiş bir politika veya kurtarma işlemi yok.", "尚未记录任何策略或恢复操作。"),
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
                                            entry.source == "Web" -> MaterialTheme.colorScheme.surfaceContainerHighest
                                            else -> MaterialTheme.colorScheme.secondaryContainer
                                        },
                                    ) {
                                        Text(
                                            entry.source,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                !entry.success -> MaterialTheme.colorScheme.onErrorContainer
                                                entry.source == "Web" -> MaterialTheme.colorScheme.onSurfaceVariant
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
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                            TextButton(
                                onClick = { showClearAuditConfirm = true },
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(loc("Clear log", "Günlüğü temizle", "清空日志"), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
            item(key = "diag_bottom_spacer") {
                Spacer(Modifier.height(24.dp))
            }
        }
        }
    }
    if (showClearAuditConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAuditConfirm = false },
            title = { Text(loc("Clear local action log?", "Yerel işlem günlüğü temizlensin mi?", "清空本地操作日志？")) },
            text = {
                Text(
                    loc(
                        "All recorded local audit entries will be permanently deleted.",
                        "Kaydedilmiş tüm yerel denetim kayıtları kalıcı olarak silinecektir.",
                        "所有已记录的本地审计条目将被永久删除。",
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { showClearAuditConfirm = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAuditConfirm = false
                        onClearAuditLog()
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Clear log", "Temizle", "清空"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}

private fun hotspotLastBootText(lastBoot: HotspotLastBootState?): String? {
    val result = lastBoot?.result?.takeIf(String::isNotBlank) ?: return null
    val ifaceSuffix = lastBoot.interfaceName?.let { " ($it)" }.orEmpty()
    val ifaceSuffixZh = lastBoot.interfaceName?.let { "（$it）" }.orEmpty()
    val attemptsEn = if (lastBoot.attempts > 0) " · ${lastBoot.attempts} try" else ""
    val attemptsTr = if (lastBoot.attempts > 0) " · ${lastBoot.attempts} deneme" else ""
    val attemptsZh = if (lastBoot.attempts > 0) " · 第 ${lastBoot.attempts} 次尝试" else ""
    val errSuffix = lastBoot.lastError?.let { " ($it)" }.orEmpty()
    val errSuffixZh = lastBoot.lastError?.let { "（$it）" }.orEmpty()
    return when (result) {
        "started" -> loc(
            "Last boot: started$ifaceSuffix$attemptsEn",
            "Son açılış: başlatıldı$ifaceSuffix$attemptsTr",
            "上次开机：已启动$ifaceSuffixZh$attemptsZh",
        )
        "already_on" -> loc(
            "Last boot: already active$ifaceSuffix",
            "Son açılış: zaten açıktı$ifaceSuffix",
            "上次开机：已处于开启状态$ifaceSuffixZh",
        )
        "enabled_post_boot" -> loc(
            "Armed for next reboot (already enabled this boot).",
            "Sonraki yeniden başlatma için hazırlandı (bu açılışta tetiklenmeyecek).",
            "已为下次重启做好准备（本次开机不会触发）。",
        )
        "manual_stop" -> loc(
            "Paused for this boot after manual stop.",
            "Manuel kapatma nedeniyle bu açılış için duraklatıldı.",
            "手动关闭后本次开机已暂停自启。",
        )
        "failed" -> loc(
            "Last boot: failed$errSuffix",
            "Son açılış: başarısız$errSuffix",
            "上次开机：失败$errSuffixZh",
        )
        else -> null
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HotspotBootControlSection(
    status: HotspotBootStatus?,
    hotspotActive: Boolean,
    hotspotInterfaceName: String?,
    isUpdating: Boolean,
    isToggling: Boolean,
    onSave: (Boolean, Int) -> Unit,
    onToggle: (String) -> Unit,
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val savedDelay = status?.delaySeconds ?: CoreWebPanelManager.DEFAULT_HOTSPOT_BOOT_DELAY
    var delayDraft by rememberSaveable(status?.delaySeconds) {
        mutableStateOf(savedDelay.toString())
    }
    var showStopConfirm by remember { mutableStateOf(false) }
    val validDelay = delayDraft.toIntOrNull()?.takeIf { it in 0..CoreWebPanelManager.MAX_HOTSPOT_BOOT_DELAY }
    val parsedDelay = validDelay ?: savedDelay
    val delayDirty = status != null && delayDraft.trim() != savedDelay.toString()
    LaunchedEffect(delayDirty) { onDirtyChange(delayDirty) }
    val helperAvailable = status?.helperAvailable == true
    val controlsReady = status != null && !isUpdating && !isToggling
    val lastBootText = hotspotLastBootText(status?.lastBoot)

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    loc(
                        "Core-only Wi-Fi tethering trigger; runs once after reboot without the Android app.",
                        "Yalnızca Core üzerinden Wi-Fi paylaşımı tetikleyici; Android uygulaması olmadan açılışta bir kez çalışır.",
                        "仅通过 Core 触发 Wi-Fi 热点；无需 Android 应用，在重启后自动启动一次。",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = CircleShape,
                    color = if (hotspotActive) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Text(
                        if (hotspotActive) {
                            hotspotInterfaceName?.takeIf(String::isNotBlank)?.let {
                                loc("Active · $it", "Aktif · $it", "已开启 · $it")
                            } ?: loc("Active", "Aktif", "已开启")
                        } else {
                            loc("Inactive", "Kapalı", "未开启")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hotspotActive) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            if (status == null) {
                Text(
                    loc(
                        "Waiting for Core service (pocketd) status…",
                        "Core servisi (pocketd) durumu bekleniyor…",
                        "正在等待 Core 服务（pocketd）状态…",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            loc("Auto-start hotspot on boot", "Açılışta hotspot'u otomatik başlat", "开机自动启动热点"),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                        )
                    }
                    ExpressiveSwitch(
                        checked = status.autoStartOnBoot,
                        onCheckedChange = { enabled -> onSave(enabled, parsedDelay) },
                        enabled = controlsReady,
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = delayDraft,
                        onValueChange = { delayDraft = it.filter(Char::isDigit).take(3) },
                        label = { Text(loc("Boot delay (s)", "Açılış gecikmesi (sn)", "开机延迟（秒）")) },
                        singleLine = true,
                        enabled = controlsReady,
                        isError = validDelay == null,
                        supportingText = if (validDelay == null) {
                            { Text("0–${CoreWebPanelManager.MAX_HOTSPOT_BOOT_DELAY}") }
                        } else null,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = { onSave(status.autoStartOnBoot, parsedDelay) },
                        enabled = controlsReady && validDelay != null,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(if (isUpdating) loc("Saving…", "Kaydediliyor…", "保存中…") else loc("Save", "Kaydet", "保存"))
                    }
                }
                UnsavedChangesBanner(
                    visible = delayDirty,
                    onDiscard = { delayDraft = savedDelay.toString() },
                )

                if (!helperAvailable) {
                    Text(
                        loc(
                            "Tether helper missing: pocket_tether.dex",
                            "Tether yardımcısı eksik: pocket_tether.dex",
                            "缺少热点助手：pocket_tether.dex",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (hotspotActive) {
                    Button(
                        onClick = { showStopConfirm = true },
                        enabled = helperAvailable && !isToggling && !isUpdating,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (isToggling) loc("Stopping…", "Kapatılıyor…", "正在关闭…") else loc("Stop Hotspot", "Hotspot'u Kapat", "关闭热点"))
                    }
                } else {
                    FilledTonalButton(
                        onClick = { onToggle("start") },
                        enabled = helperAvailable && !isToggling && !isUpdating,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (isToggling) loc("Starting…", "Başlatılıyor…", "正在开启…") else loc("Start Hotspot", "Hotspot'u Başlat", "开启热点"))
                    }
                }

                lastBootText?.let { text ->
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status.lastBoot?.result == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showStopConfirm) {
        AlertDialog(
            onDismissRequest = { showStopConfirm = false },
            title = { Text(loc("Stop Hotspot", "Hotspot'u Kapat", "关闭热点")) },
            text = {
                Text(
                    loc(
                        "Stop the hotspot? Devices connected over Wi-Fi will disconnect.",
                        "Hotspot kapatılsın mı? Wi-Fi ile bağlı cihazların bağlantısı kesilir.",
                        "确定关闭热点吗？通过 Wi-Fi 连接的设备将会断开。",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStopConfirm = false
                        onToggle("stop")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Stop", "Kapat", "关闭")) }
            },
            dismissButton = {
                TextButton(onClick = { showStopConfirm = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun CoreModuleSection(
    coreModule: CoreModuleStatus?,
    isRestarting: Boolean,
    onRestart: () -> Unit,
) {
    var showRestartConfirm by remember { mutableStateOf(false) }
    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (coreModule == null) {
                Text(
                    loc(
                        "KernelSU / Magisk / APatch and Core service status will appear here after root scan completes.",
                        "Root taraması tamamlandığında KernelSU / Magisk / APatch ve Core servis durumu burada görünür.",
                        "root 扫描完成后，KernelSU / Magisk / APatch 与 Core 服务状态将显示在这里。",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(coreModule.rootManager, style = MaterialTheme.typography.titleMediumEmphasized)
                        Text(
                            if (coreModule.installed) loc("Pocket Router Core v${coreModule.version ?: "?"} (code ${coreModule.versionCode})", "Pocket Router Core v${coreModule.version ?: "?"} (kod ${coreModule.versionCode})", "Pocket Router Core v${coreModule.version ?: "?"}（代码 ${coreModule.versionCode}）")
                            else loc("Pocket Router Core module is not installed", "Pocket Router Core modülü kurulu değil", "未安装 Pocket Router Core 模块"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = CircleShape,
                        color = if (coreModule.pocketdRunning) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            if (coreModule.pocketdRunning) "pocketd: PID ${coreModule.pocketdPid}" else loc("pocketd: stopped", "pocketd: kapalı", "pocketd：已停止"),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (coreModule.pocketdRunning) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (coreModule.pocketTtlRunning) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Text(
                            if (coreModule.pocketTtlRunning) loc("pocket_ttl: active", "pocket_ttl: aktif", "pocket_ttl：已生效") else loc("pocket_ttl: idle", "pocket_ttl: beklemede", "pocket_ttl：空闲"),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (coreModule.pocketTtlRunning) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                if (coreModule.disabled) {
                    Text(
                        loc("Module is disabled. Enable it in KernelSU / Magisk / APatch manager.", "Modül devre dışı. KernelSU / Magisk / APatch yöneticisinden etkinleştirin.", "模块已停用。请在 KernelSU / Magisk / APatch 管理器中启用。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (coreModule.updatePending) {
                    Text(
                        loc("Module update pending; reboot your phone to apply.", "Modül güncellemesi bekliyor; etkinleşmesi için telefonu yeniden başlatın.", "模块更新待应用；请重启手机以应用。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (coreModule.errBytes > 0L) {
                    Text(
                        loc("Warning: pocketd.err is not empty (${coreModule.errBytes} bytes).", "Uyarı: pocketd.err dosyası boş değil (${coreModule.errBytes} bayt).", "警告：pocketd.err 不为空（${coreModule.errBytes} 字节）。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                FilledTonalButton(
                    onClick = { showRestartConfirm = true },
                    enabled = coreModule.installed && !coreModule.disabled && !isRestarting,
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(if (isRestarting) loc("Restarting…", "Yeniden başlatılıyor…", "正在重启…") else loc("Restart service", "Servisi yeniden başlat", "重启服务"))
                }
            }
        }
    }
    if (showRestartConfirm) {
        AlertDialog(
            onDismissRequest = { showRestartConfirm = false },
            title = { Text(loc("Restart Core service?", "Core servisi yeniden başlatılsın mı?", "重启 Core 服务？")) },
            text = {
                Text(
                    loc(
                        "pocketd will restart and re-apply all saved rules. Local DNS, Captive Portal, and Web Panel connections will pause for a few seconds.",
                        "pocketd yeniden başlatılıp kayıtlı tüm kurallar tekrar uygulanır. Yerel DNS, Captive Portal ve Web Panel bağlantıları birkaç saniyeliğine kesilir.",
                        "pocketd 将重启并重新应用所有已保存规则。本地 DNS、认证门户与 Web 面板将短暂中断几秒钟。",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestartConfirm = false
                        onRestart()
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Restart", "Yeniden Başlat", "重启")) }
            },
            dismissButton = {
                TextButton(onClick = { showRestartConfirm = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
        )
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
                loc(
                    "Backs up device names, profiles, shared quota, TTL, DNS, firewall, VPN, and portal settings to a single JSON file. Note: exported files contain plaintext WireGuard private keys, webhook URLs, and voucher codes — store them securely.",
                    "Cihaz adları, profiller, ortak kota, TTL, DNS, güvenlik duvarı, VPN ve portal ayarlarını tek bir JSON dosyasına yedekler. Not: dışa aktarılan dosya düz metin WireGuard özel anahtarlarını, webhook URL'sini ve erişim kodlarını içerir — güvenli bir yerde saklayın.",
                    "将设备名称、配置、共享配额、TTL、DNS、防火墙、VPN 与门户设置备份到单个 JSON 文件。注意：导出的文件包含明文 WireGuard 私钥、Webhook URL 和访问码，请妥善保管。",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Include usage counters", "Sayaçları da yedekle", "包含用量计数器"), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        loc(
                            "If disabled, existing counters on this phone are preserved on restore.",
                            "Kapalıysa geri yüklemede bu telefondaki mevcut sayaçlar korunur.",
                            "如果停用，恢复时将保留此手机上现有的计数器。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = includeCounters, onCheckedChange = { includeCounters = it })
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
                        ) { Text(loc("Restore", "Geri yükle", "恢复"), maxLines = 1, softWrap = false) }
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text(loc("Restore", "Geri yükle", "恢复")) },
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
                        ) { Text(if (isBusy) loc("Working…", "İşleniyor…", "处理中…") else loc("Export backup", "Yedek oluştur", "导出备份"), maxLines = 1, softWrap = false) }
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text(loc("Export backup", "Yedek oluştur", "导出备份")) },
                            enabled = !isBusy,
                            onClick = { state.dismiss(); onExport(includeCounters) },
                        )
                    },
                )
            }
        }
    }
}
