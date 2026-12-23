package dev.pocketrouter

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun RouterScreen(
    result: RootScanResult?,
    isScanning: Boolean,
    telemetry: LiveTelemetryState,
    webPanelStatus: WebPanelStatus,
    networkState: NetworkPolicyManager.NetworkState?,
    globalPolicy: GlobalPolicyManager.State?,
    hotspotInfo: HotspotConfigManager.HotspotInfo?,
    onlineClientCount: Int,
    webPasswordConfigured: Boolean,
    isApplyingNetwork: Boolean,
    onNavigateSystem: (SystemSubScreen) -> Unit,
    onToggleWebPanel: (Boolean) -> Unit,
    onQuickVoucher: () -> Unit,
    onCopyWebUrl: (String) -> Unit,
    onScan: () -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var qrUrl by remember { mutableStateOf<String?>(null) }
    val isRouterReady = result?.rootGranted == true && result.hotspotInterfaceName != null
    Column(modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        MediumFlexibleTopAppBar(
            title = { Text("Pocket Router") },
            actions = {
                IconButton(
                    onClick = onScan,
                    enabled = !isScanning,
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    if (isScanning && isRouterReady) {
                        LoadingIndicator(modifier = Modifier.size(22.dp))
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = loc("Rescan", "Yeniden tara", "重新扫描"))
                    }
                }
            },
            scrollBehavior = scrollBehavior,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            if (isRouterReady) {
                CompactRouterStatusCard(
                    result = result,
                    hotspotInfo = hotspotInfo,
                    onlineClientCount = onlineClientCount,
                    onClick = { onNavigateSystem(SystemSubScreen.WIFI_GUEST) },
                )
            } else {
                HeroCard(result = result, isScanning = isScanning, onScan = onScan)
                Spacer(Modifier.height(18.dp))

                Text(loc("Initial checks", "İlk kontroller", "初始检查"), style = MaterialTheme.typography.titleLargeEmphasized)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatusTile(
                        title = loc("Root access", "Root erişimi", "Root 权限"),
                        value = when {
                            isScanning -> loc("Checking", "Kontrol ediliyor", "检查中")
                            result == null -> loc("Pending", "Bekliyor", "等待中")
                            result.rootGranted -> loc("Granted", "Açık", "已授权")
                            else -> loc("Unavailable", "Yok", "不可用")
                        },
                        icon = Icons.Outlined.Security,
                        positive = result?.rootGranted == true,
                        modifier = Modifier.weight(1f),
                    )
                    StatusTile(
                        title = loc("Hotspot interface", "Hotspot arayüzü", "热点接口"),
                        value = when {
                            isScanning -> loc("Scanning", "Taranıyor", "扫描中")
                            result == null -> loc("Pending", "Bekliyor", "等待中")
                            result.hotspotInterfaceName == null -> loc("Not found", "Bulunamadı", "未找到")
                            else -> result.hotspotInterfaceName
                        },
                        icon = Icons.Outlined.WifiTethering,
                        positive = result?.hotspotInterfaceName != null,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (result?.rootGranted == true) {
                LiveTrafficSection(result = result, telemetry = telemetry)
                if (globalPolicy?.quotaConfigured == true) {
                    Spacer(Modifier.height(18.dp))
                    GlobalQuotaCard(
                        globalPolicy = globalPolicy,
                        onClick = { onNavigateSystem(SystemSubScreen.QUOTA_QOS) },
                    )
                }
                Spacer(Modifier.height(18.dp))
                ProtectionSummarySection(
                    networkState = networkState,
                    onNavigateSystem = onNavigateSystem,
                )
                Spacer(Modifier.height(18.dp))
                QuickActionsSection(
                    webPanelRunning = webPanelStatus.running,
                    webPasswordConfigured = webPasswordConfigured,
                    isApplyingNetwork = isApplyingNetwork,
                    onToggleWebPanel = onToggleWebPanel,
                    onQuickVoucher = onQuickVoucher,
                )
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
                                    loc("Local web panel active", "Yerel web paneli etkin", "本地 Web 面板运行中"),
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                Text(
                                    loc(
                                        "$panelUrl (${webPanelStatus.interfaceName ?: "LAN"} only)",
                                        "$panelUrl (yalnızca ${webPanelStatus.interfaceName ?: "LAN"})",
                                        "$panelUrl（仅限 ${webPanelStatus.interfaceName ?: "LAN"}）",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = .85f),
                                )
                            }
                            FilledTonalIconButton(
                                onClick = { qrUrl = panelUrl },
                                shapes = IconButtonDefaults.shapes(),
                            ) {
                                Icon(
                                    Icons.Outlined.QrCode2,
                                    contentDescription = loc("Web panel QR code", "Web paneli QR kodu", "Web 面板二维码"),
                                )
                            }
                            FilledTonalButton(
                                onClick = { onCopyWebUrl(panelUrl) },
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(loc("Copy", "Kopyala", "复制"))
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
    qrUrl?.let { url ->
        QrCodeDialog(
            title = loc("Web Panel QR", "Web Paneli QR", "Web 面板二维码"),
            payload = url,
            subtitle = url,
            onCopy = { onCopyWebUrl(url) },
            onDismiss = { qrUrl = null },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CompactRouterStatusCard(
    result: RootScanResult,
    hotspotInfo: HotspotConfigManager.HotspotInfo?,
    onlineClientCount: Int,
    onClick: () -> Unit,
) {
    val iface = result.hotspotInterfaceName ?: "LAN"
    val title = hotspotInfo?.ssid?.takeIf(String::isNotBlank) ?: "Hotspot ($iface)"
    val radioPart = when {
        hotspotInfo != null && hotspotInfo.activeFreqMhz > 0 ->
            "${loc("Ch", "K", "信道")}${hotspotInfo.activeChannel} · ${hotspotInfo.activeBandwidthLabel.ifBlank { hotspotInfo.bandLabel }}"
        hotspotInfo != null -> hotspotInfo.bandLabel
        else -> null
    }
    val metaLine = listOfNotNull(
        radioPart,
        loc("$onlineClientCount connected devices", "$onlineClientCount bağlı cihaz", "$onlineClientCount 台已连接设备"),
    ).joinToString(" · ")
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLargeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    loc("Hotspot active · $iface", "Hotspot aktif · $iface", "热点运行中 · $iface"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    metaLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Outlined.WifiTethering,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HeroCard(result: RootScanResult?, isScanning: Boolean, onScan: () -> Unit) {
    val motionScheme = MaterialTheme.motionScheme
    val headlineText = when {
        isScanning -> loc("Inspecting phone…", "Telefonu inceliyorum…", "正在检查手机…")
        result == null -> loc("Let's inspect the device first", "Önce cihazı tanıyalım", "先检查一下设备吧")
        result.rootGranted && result.interfaces.isNotEmpty() -> loc("Initial checks complete", "İlk kontroller tamam", "初始检查完成")
        result.rootGranted -> loc("Root ready, waiting for interface", "Root var, arayüz bekleniyor", "Root 已就绪，等待接口")
        else -> loc("Root permission required", "Root izni gerekli", "需要 Root 权限")
    }
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(animationSpec = motionScheme.defaultSpatialSpec()),
        shape = MaterialTheme.shapes.extraLargeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Router readiness", "Router hazırlığı", "路由器就绪状态"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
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
                result?.let { loc("Last scan ${it.scannedAt}", "Son tarama ${it.scannedAt}", "上次扫描 ${it.scannedAt}") }
                    ?: loc("Start a read-only check with your root manager.", "Root yöneticisiyle salt-okuma kontrolü başlat.", "使用 Root 管理器启动只读检查。"),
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
                    Text(loc("Scanning", "Taranıyor", "扫描中"))
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (result == null) loc("Root & network scan", "Root & ağ taraması", "Root 与网络扫描") else loc("Rescan", "Yeniden tara", "重新扫描"))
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

@Composable
private fun LiveTrafficSection(
    result: RootScanResult,
    telemetry: LiveTelemetryState,
) {
    val liveHotspotCounters = telemetry.liveHotspotCounters
    val liveWanCounters = telemetry.liveWanCounters
    if (liveHotspotCounters == null && liveWanCounters == null) return
    val liveHotspotRate = telemetry.liveHotspotRate
    val liveWanRate = telemetry.liveWanRate
    Spacer(Modifier.height(18.dp))
    Text(loc("Live traffic", "Canlı trafik", "实时流量"), style = MaterialTheme.typography.titleLargeEmphasized)
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (liveHotspotCounters != null) {
            TrafficSummaryTile(
                title = loc("Hotspot", "Hotspot", "热点") + " (${result.hotspotInterfaceName ?: "LAN"})",
                rate = liveHotspotRate,
                counters = liveHotspotCounters,
                modifier = Modifier.weight(1f),
            )
        }
        if (liveWanCounters != null) {
            TrafficSummaryTile(
                title = "WAN (${result.upstreamInterfaceName ?: loc("Mobile", "Mobil", "移动网络")})",
                rate = liveWanRate,
                counters = liveWanCounters,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GlobalQuotaCard(
    globalPolicy: GlobalPolicyManager.State,
    onClick: () -> Unit,
) {
    val progress = (globalPolicy.usedBytes.toDouble() / globalPolicy.quotaBytes.coerceAtLeast(1L)).toFloat().coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "router_global_quota_progress",
    )
    val containerColor = if (globalPolicy.exhausted) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (globalPolicy.exhausted) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    loc("Shared quota (${globalPolicy.period.label})", "Ortak kota (${globalPolicy.period.label})", "共享配额（${globalPolicy.period.label}）"),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = contentColor,
                )
                Text(
                    "${formatBytes(globalPolicy.usedBytes)} / ${formatBytes(globalPolicy.quotaBytes)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                )
            }
            LinearWavyProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth(),
                color = if (globalPolicy.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            Text(
                loc(
                    "Remaining: ${formatBytes((globalPolicy.quotaBytes - globalPolicy.usedBytes).coerceAtLeast(0L))} · Action: ${globalPolicy.action.label}",
                    "Kalan: ${formatBytes((globalPolicy.quotaBytes - globalPolicy.usedBytes).coerceAtLeast(0L))} · Eylem: ${globalPolicy.action.label}",
                    "剩余：${formatBytes((globalPolicy.quotaBytes - globalPolicy.usedBytes).coerceAtLeast(0L))} · 操作：${globalPolicy.action.label}",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.8f),
            )
        }
    }
}

private data class RouterStatusRow(
    val icon: ImageVector,
    val title: String,
    val summary: String,
    val active: Boolean,
    val destination: SystemSubScreen,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProtectionSummarySection(
    networkState: NetworkPolicyManager.NetworkState?,
    onNavigateSystem: (SystemSubScreen) -> Unit,
) {
    val netStatus = networkState?.status
    val netDns = networkState?.dns
    val netFw = networkState?.firewall
    val netWg = networkState?.wireguard
    val netVpn = networkState?.vpn

    val dnsActive = netStatus?.dnsFilterActive == true ||
        (netDns?.enabled == true && netStatus?.dnsApplied == true) ||
        netStatus?.isolationApplied == true ||
        netFw?.allowlistMode == true
    val dnsSummary = buildList {
        if (netStatus?.dnsFilterActive == true) {
            add(loc("AdBlock · ${netStatus.dnsFilterRulesCount} rules", "AdBlock · ${netStatus.dnsFilterRulesCount} kural", "AdBlock · ${netStatus.dnsFilterRulesCount} 条规则"))
        } else if (netDns?.enabled == true && (netStatus?.dnsApplied == true || netDns.server.isNotBlank())) {
            add(loc("Custom DNS (${netDns.server.ifBlank { "active" }})", "Özel DNS (${netDns.server.ifBlank { "etkin" }})", "自定义 DNS（${netDns.server.ifBlank { "已启用" }}）"))
        } else if (netStatus?.dnsApplied == true) {
            add(loc("Per-device DNS", "Cihaz bazlı DNS", "按设备 DNS"))
        }
        if (netStatus?.isolationApplied == true || netFw?.clientIsolation == true) add(loc("Isolation", "İzolasyon", "隔离"))
        if (netFw?.allowlistMode == true) add("Allowlist")
    }.joinToString(" · ").ifBlank { loc("Default DNS · Standard protection", "Varsayılan DNS · Standart koruma", "默认 DNS · 标准防护") }

    val vpnActive = netStatus?.wgActive == true || netStatus?.vpnApplied == true
    val vpnSummary = buildList {
        if (netStatus?.wgActive == true) {
            add("WireGuard (${netStatus.wgInterface ?: "wgpr0"})")
        } else if (netWg?.enabled == true) {
            add(loc("WireGuard pending", "WireGuard bekliyor", "WireGuard 待生效"))
        }
        if (netStatus?.vpnApplied == true) {
            add(loc("Tunnel (${netStatus.vpnInterface ?: "active"})", "Tünel (${netStatus.vpnInterface ?: "aktif"})", "隧道（${netStatus.vpnInterface ?: "已启用"}）"))
        } else if (netVpn?.enabled == true) {
            add(loc("Tunnel pending", "Tünel bekliyor", "隧道待生效"))
        }
    }.joinToString(" · ").ifBlank {
        if (netStatus?.wgKernelSupported == true) loc("Off · Kernel WireGuard ready", "Kapalı · Çekirdek WireGuard hazır", "已关闭 · 内核 WireGuard 就绪") else loc("Off", "Kapalı", "已关闭")
    }

    val rows = listOf(
        RouterStatusRow(
            icon = Icons.Outlined.Shield,
            title = loc("DNS & Protection", "DNS & Koruma", "DNS 与防护"),
            summary = dnsSummary,
            active = dnsActive,
            destination = SystemSubScreen.DNS_SECURITY,
        ),
        RouterStatusRow(
            icon = Icons.Outlined.VpnKey,
            title = "VPN",
            summary = vpnSummary,
            active = vpnActive,
            destination = SystemSubScreen.VPN,
        ),
    )

    Text(loc("Network protection", "Ağ koruması", "网络防护"), style = MaterialTheme.typography.titleLargeEmphasized)
    Spacer(Modifier.height(10.dp))
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { index, row ->
            SegmentedListItem(
                onClick = { onNavigateSystem(row.destination) },
                shapes = ListItemDefaults.segmentedShapes(index = index, count = rows.size),
                colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                leadingContent = {
                    Surface(
                        shape = CircleShape,
                        color = if (row.active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Icon(
                            row.icon,
                            contentDescription = null,
                            modifier = Modifier.padding(10.dp).size(22.dp),
                            tint = if (row.active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                supportingContent = {
                    Text(
                        row.summary,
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
                    row.title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QuickActionsSection(
    webPanelRunning: Boolean,
    webPasswordConfigured: Boolean,
    isApplyingNetwork: Boolean,
    onToggleWebPanel: (Boolean) -> Unit,
    onQuickVoucher: () -> Unit,
) {
    Text(loc("Quick actions", "Hızlı işlemler", "快捷操作"), style = MaterialTheme.typography.titleLargeEmphasized)
    Spacer(Modifier.height(10.dp))
    val webPanelLabel = if (!webPasswordConfigured && !webPanelRunning) loc("Setup Panel", "Panel Kur", "设置面板") else loc("Web Panel", "Web Paneli", "Web 面板")
    ExpressiveButtonGroup {
        customItem(
            buttonGroupContent = {
                val interactionSource = remember { MutableInteractionSource() }
                FilledTonalToggleButton(
                    checked = webPanelRunning,
                    onCheckedChange = { onToggleWebPanel(!webPanelRunning) },
                    shapes = ToggleButtonDefaults.shapesFor(FilledTonalToggleButtonDefaults.size),
                    interactionSource = interactionSource,
                    modifier = Modifier.weight(1f).animateWidth(interactionSource),
                ) {
                    Icon(
                        if (webPanelRunning) Icons.Filled.Language else Icons.Outlined.Language,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(webPanelLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            },
            menuContent = { state ->
                DropdownMenuItem(
                    text = { Text(if (webPanelRunning) loc("Stop Web Panel", "Web Paneli Kapat", "停止 Web 面板") else webPanelLabel) },
                    onClick = {
                        state.dismiss()
                        onToggleWebPanel(!webPanelRunning)
                    },
                )
            },
        )
        customItem(
            buttonGroupContent = {
                val interactionSource = remember { MutableInteractionSource() }
                FilledTonalButton(
                    onClick = onQuickVoucher,
                    enabled = !isApplyingNetwork,
                    shapes = ButtonDefaults.shapes(),
                    interactionSource = interactionSource,
                    modifier = Modifier.weight(1f).animateWidth(interactionSource),
                ) {
                    Icon(Icons.Outlined.ConfirmationNumber, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(loc("Guest Code", "Misafir Kodu", "访客码"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            },
            menuContent = { state ->
                DropdownMenuItem(
                    text = { Text(loc("Generate Guest Code", "Misafir Kodu Üret", "生成访客码")) },
                    enabled = !isApplyingNetwork,
                    onClick = {
                        state.dismiss()
                        onQuickVoucher()
                    },
                )
            },
        )
    }
}
