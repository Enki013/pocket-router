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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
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
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
            subtitle = { Text("Telefonunu yönetilebilir router’a dönüştür") },
            actions = {
                IconButton(
                    onClick = onScan,
                    enabled = !isScanning,
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    if (isScanning) {
                        LoadingIndicator(modifier = Modifier.size(22.dp))
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Yeniden tara")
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
                ActiveFeaturesSection(
                    networkState = networkState,
                    onNavigateSystem = onNavigateSystem,
                )
                Spacer(Modifier.height(18.dp))
                QuickActionsSection(
                    webPanelRunning = webPanelStatus.running,
                    webPasswordConfigured = webPasswordConfigured,
                    isApplyingNetwork = isApplyingNetwork,
                    onToggleWebPanel = onToggleWebPanel,
                    onNavigateSystem = onNavigateSystem,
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
                            FilledTonalIconButton(
                                onClick = { qrUrl = panelUrl },
                                shapes = IconButtonDefaults.shapes(),
                            ) {
                                Icon(
                                    Icons.Outlined.QrCode2,
                                    contentDescription = "Web paneli QR kodu",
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
            Spacer(Modifier.height(28.dp))
        }
    }
    qrUrl?.let { url ->
        QrCodeDialog(
            title = "Web Paneli QR",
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
            "K${hotspotInfo.activeChannel} · ${hotspotInfo.activeBandwidthLabel.ifBlank { hotspotInfo.bandLabel }}"
        hotspotInfo != null -> hotspotInfo.bandLabel
        else -> null
    }
    val metaLine = listOfNotNull(
        radioPart,
        "$onlineClientCount bağlı cihaz",
        "Tarama ${result.scannedAt}",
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
                    "Hotspot aktif · $iface · Root ✓",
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
                    "Ortak kota (${globalPolicy.period.label})",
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
                "Kalan: ${formatBytes((globalPolicy.quotaBytes - globalPolicy.usedBytes).coerceAtLeast(0L))} · Eylem: ${globalPolicy.action.label}",
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.8f),
            )
        }
    }
}

private data class FeaturePill(
    val label: String,
    val icon: ImageVector,
    val destination: SystemSubScreen,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveFeaturesSection(
    networkState: NetworkPolicyManager.NetworkState?,
    onNavigateSystem: (SystemSubScreen) -> Unit,
) {
    val activePills = buildList {
        if (networkState != null) {
            if (networkState.status.dnsFilterActive || networkState.dns.filter.enabled) {
                add(FeaturePill("AdBlock", Icons.Outlined.Shield, SystemSubScreen.DNS_SECURITY))
            }
            if (networkState.status.dnsApplied || networkState.dns.enabled) {
                add(FeaturePill("Özel DNS", Icons.Outlined.Shield, SystemSubScreen.DNS_SECURITY))
            }
            if (networkState.status.wgActive || networkState.wireguard.enabled) {
                add(FeaturePill("WireGuard", Icons.Outlined.VpnKey, SystemSubScreen.VPN))
            }
            if (networkState.status.vpnApplied || networkState.vpn.enabled) {
                add(FeaturePill("VPN Tünel", Icons.Outlined.VpnKey, SystemSubScreen.VPN))
            }
            if (networkState.status.portalActive || networkState.portal.enabled) {
                add(FeaturePill("Misafir Portalı", Icons.Outlined.Wifi, SystemSubScreen.WIFI_GUEST))
            }
            if (!networkState.firewall.isDefault) {
                add(FeaturePill("Güvenlik Duvarı", Icons.Outlined.Security, SystemSubScreen.DNS_SECURITY))
            }
            if (networkState.wan.failoverEnabled) {
                add(FeaturePill("WAN Failover", Icons.Outlined.Public, SystemSubScreen.INTERNET_ROUTING))
            }
            if (networkState.status.dhcpServerActive || networkState.dhcp.enabled) {
                add(FeaturePill("DHCP Sunucu", Icons.Outlined.Hub, SystemSubScreen.INTERNET_ROUTING))
            }
        }
    }
    val hasActive = activePills.isNotEmpty()
    val pillsToShow = when {
        activePills.size == 1 -> activePills + FeaturePill("Tüm ayarlar", Icons.Outlined.Tune, SystemSubScreen.MAIN)
        hasActive -> activePills
        else -> listOf(
            FeaturePill("AdBlock", Icons.Outlined.Shield, SystemSubScreen.DNS_SECURITY),
            FeaturePill("WireGuard VPN", Icons.Outlined.VpnKey, SystemSubScreen.VPN),
            FeaturePill("Misafir Portalı", Icons.Outlined.Wifi, SystemSubScreen.WIFI_GUEST),
        )
    }
    Text(
        if (hasActive) "Aktif özellikler" else "Hızlı kurulum",
        style = MaterialTheme.typography.titleLargeEmphasized,
    )
    Spacer(Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        pillsToShow.forEach { pill ->
            AssistChip(
                onClick = { onNavigateSystem(pill.destination) },
                label = { Text(pill.label, maxLines = 1, softWrap = false) },
                leadingIcon = {
                    Icon(
                        pill.icon,
                        contentDescription = null,
                        modifier = Modifier.size(AssistChipDefaults.IconSize),
                    )
                },
                border = if (hasActive) null else AssistChipDefaults.assistChipBorder(
                    enabled = true,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                colors = if (hasActive) {
                    AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                } else {
                    AssistChipDefaults.assistChipColors()
                },
            )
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
    onNavigateSystem: (SystemSubScreen) -> Unit,
    onQuickVoucher: () -> Unit,
) {
    Text("Hızlı işlemler", style = MaterialTheme.typography.titleLargeEmphasized)
    Spacer(Modifier.height(10.dp))
    val webPanelLabel = if (!webPasswordConfigured && !webPanelRunning) "Panel Kur" else "Web Paneli"
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        text = { Text(if (webPanelRunning) "Web Paneli Kapat" else webPanelLabel) },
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
                        onClick = { onNavigateSystem(SystemSubScreen.CONNECTIONS) },
                        shapes = ButtonDefaults.shapes(),
                        interactionSource = interactionSource,
                        modifier = Modifier.weight(1f).animateWidth(interactionSource),
                    ) {
                        Icon(Icons.Outlined.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bağlantılar", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                },
                menuContent = { state ->
                    DropdownMenuItem(
                        text = { Text("Canlı Bağlantılar") },
                        onClick = {
                            state.dismiss()
                            onNavigateSystem(SystemSubScreen.CONNECTIONS)
                        },
                    )
                },
            )
        }
        ExpressiveButtonGroup {
            customItem(
                buttonGroupContent = {
                    val interactionSource = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = { onNavigateSystem(SystemSubScreen.DIAGNOSTICS) },
                        shapes = ButtonDefaults.shapes(),
                        interactionSource = interactionSource,
                        modifier = Modifier.weight(1f).animateWidth(interactionSource),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tanılama", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                },
                menuContent = { state ->
                    DropdownMenuItem(
                        text = { Text("Tanılama") },
                        onClick = {
                            state.dismiss()
                            onNavigateSystem(SystemSubScreen.DIAGNOSTICS)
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
                        Text("Misafir Kodu", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                },
                menuContent = { state ->
                    DropdownMenuItem(
                        text = { Text("Misafir Kodu Üret") },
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
}
