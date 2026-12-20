package dev.pocketrouter

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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

            if (result?.rootGranted == true) {
                LiveTrafficSection(result = result, telemetry = telemetry)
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
