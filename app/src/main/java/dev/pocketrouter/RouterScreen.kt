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
                        Icon(Icons.Outlined.Refresh, contentDescription = loc("Rescan", "Yeniden tara"))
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

                Text(loc("Initial checks", "İlk kontroller"), style = MaterialTheme.typography.titleLargeEmphasized)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatusTile(
                        title = loc("Root access", "Root erişimi"),
                        value = when {
                            isScanning -> loc("Checking", "Kontrol ediliyor")
                            result == null -> loc("Pending", "Bekliyor")
                            result.rootGranted -> loc("Granted", "Açık")
                            else -> loc("Unavailable", "Yok")
                        },
                        icon = Icons.Outlined.Security,
                        positive = result?.rootGranted == true,
                        modifier = Modifier.weight(1f),
                    )
                    StatusTile(
                        title = loc("Hotspot interface", "Hotspot arayüzü"),
                        value = when {
                            isScanning -> loc("Scanning", "Taranıyor")
                            result == null -> loc("Pending", "Bekliyor")
                            result.hotspotInterfaceName == null -> loc("Not found", "Bulunamadı")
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
                                    loc("Local web panel active", "Yerel web paneli etkin"),
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                Text(
                                    loc(
                                        "$panelUrl (${webPanelStatus.interfaceName ?: "LAN"} only)",
                                        "$panelUrl (yalnızca ${webPanelStatus.interfaceName ?: "LAN"})",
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
                                    contentDescription = loc("Web panel QR code", "Web paneli QR kodu"),
                                )
                            }
                            FilledTonalButton(
                                onClick = { onCopyWebUrl(panelUrl) },
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(loc("Copy", "Kopyala"))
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
            title = loc("Web Panel QR", "Web Paneli QR"),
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
            "${loc("Ch", "K")}${hotspotInfo.activeChannel} · ${hotspotInfo.activeBandwidthLabel.ifBlank { hotspotInfo.bandLabel }}"
        hotspotInfo != null -> hotspotInfo.bandLabel
        else -> null
    }
    val metaLine = listOfNotNull(
        radioPart,
        loc("$onlineClientCount connected devices", "$onlineClientCount bağlı cihaz"),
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
                    loc("Hotspot active · $iface", "Hotspot aktif · $iface"),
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
        isScanning -> loc("Inspecting phone…", "Telefonu inceliyorum…")
        result == null -> loc("Let's inspect the device first", "Önce cihazı tanıyalım")
        result.rootGranted && result.interfaces.isNotEmpty() -> loc("Initial checks complete", "İlk kontroller tamam")
        result.rootGranted -> loc("Root ready, waiting for interface", "Root var, arayüz bekleniyor")
        else -> loc("Root permission required", "Root izni gerekli")
    }
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(animationSpec = motionScheme.defaultSpatialSpec()),
        shape = MaterialTheme.shapes.extraLargeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Router readiness", "Router hazırlığı"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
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
                result?.let { loc("Last scan ${it.scannedAt}", "Son tarama ${it.scannedAt}") }
                    ?: loc("Start a read-only check with your root manager.", "Root yöneticisiyle salt-okuma kontrolü başlat."),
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
                    Text(loc("Scanning", "Taranıyor"))
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (result == null) loc("Root & network scan", "Root & ağ taraması") else loc("Rescan", "Yeniden tara"))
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
    Text(loc("Live traffic", "Canlı trafik"), style = MaterialTheme.typography.titleLargeEmphasized)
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
                title = "WAN (${result.upstreamInterfaceName ?: loc("Mobile", "Mobil")})",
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
                    loc("Shared quota (${globalPolicy.period.label})", "Ortak kota (${globalPolicy.period.label})"),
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
            add(loc("AdBlock · ${netStatus.dnsFilterRulesCount} rules", "AdBlock · ${netStatus.dnsFilterRulesCount} kural"))
        } else if (netDns?.enabled == true && (netStatus?.dnsApplied == true || netDns.server.isNotBlank())) {
            add(loc("Custom DNS (${netDns.server.ifBlank { "active" }})", "Özel DNS (${netDns.server.ifBlank { "etkin" }})"))
        } else if (netStatus?.dnsApplied == true) {
            add(loc("Per-device DNS", "Cihaz bazlı DNS"))
        }
        if (netStatus?.isolationApplied == true || netFw?.clientIsolation == true) add(loc("Isolation", "İzolasyon"))
        if (netFw?.allowlistMode == true) add("Allowlist")
    }.joinToString(" · ").ifBlank { loc("Default DNS · Standard protection", "Varsayılan DNS · Standart koruma") }

    val vpnActive = netStatus?.wgActive == true || netStatus?.vpnApplied == true
    val vpnSummary = buildList {
        if (netStatus?.wgActive == true) {
            add("WireGuard (${netStatus.wgInterface ?: "wgpr0"})")
        } else if (netWg?.enabled == true) {
            add(loc("WireGuard pending", "WireGuard bekliyor"))
        }
        if (netStatus?.vpnApplied == true) {
            add(loc("Tunnel (${netStatus.vpnInterface ?: "active"})", "Tünel (${netStatus.vpnInterface ?: "aktif"})"))
        } else if (netVpn?.enabled == true) {
            add(loc("Tunnel pending", "Tünel bekliyor"))
        }
    }.joinToString(" · ").ifBlank {
        if (netStatus?.wgKernelSupported == true) loc("Off · Kernel WireGuard ready", "Kapalı · Çekirdek WireGuard hazır") else loc("Off", "Kapalı")
    }

    val rows = listOf(
        RouterStatusRow(
            icon = Icons.Outlined.Shield,
            title = loc("DNS & Protection", "DNS & Koruma"),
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

    Text(loc("Network protection", "Ağ koruması"), style = MaterialTheme.typography.titleLargeEmphasized)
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
    Text(loc("Quick actions", "Hızlı işlemler"), style = MaterialTheme.typography.titleLargeEmphasized)
    Spacer(Modifier.height(10.dp))
    val webPanelLabel = if (!webPasswordConfigured && !webPanelRunning) loc("Setup Panel", "Panel Kur") else loc("Web Panel", "Web Paneli")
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
                    text = { Text(if (webPanelRunning) loc("Stop Web Panel", "Web Paneli Kapat") else webPanelLabel) },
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
                    Text(loc("Guest Code", "Misafir Kodu"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            },
            menuContent = { state ->
                DropdownMenuItem(
                    text = { Text(loc("Generate Guest Code", "Misafir Kodu Üret")) },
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
