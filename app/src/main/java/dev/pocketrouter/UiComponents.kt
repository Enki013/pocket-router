package dev.pocketrouter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

@Composable
internal fun ToolRow(name: String, value: String) {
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
internal fun SectionLabel(label: String) {
    Text(label, style = MaterialTheme.typography.titleMediumEmphasized)
    Spacer(Modifier.height(4.dp))
}

@Composable
internal fun EmptyState(icon: ImageVector, title: String, body: String) {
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

internal fun copyReport(context: Context, result: RootScanResult, ttlState: TtlState?) {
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
internal fun TrafficSummaryTile(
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
internal fun Modifier.pullToRefreshContentOffset(state: PullToRefreshState): Modifier =
    graphicsLayer {
        translationY = state.distanceFraction * PullToRefreshDefaults.PositionalThreshold.toPx()
    }

/** Shared M3 Expressive switch for instant per-client internet access control. */
@Composable
internal fun InternetAccessSwitch(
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
internal fun ExpressiveExpandable(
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
internal fun <T> ConnectedChoiceButtonGroup(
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
internal fun <T> ScrollableConnectedActionButtonGroup(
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

internal fun formatGigabytes(bytes: Long): String {
    val gigabytes = bytes.toDouble() / 1_073_741_824.0
    return if (gigabytes >= 10 || gigabytes % 1.0 == 0.0) {
        String.format(Locale.ROOT, "%.0f", gigabytes)
    } else {
        String.format(Locale.ROOT, "%.1f", gigabytes)
    }
}

internal fun parseGigabytes(text: String): Long? {
    val value = text.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
    val bytes = (value * 1_073_741_824.0).toLong()
    return bytes.takeIf { it in 1_048_576L..1_073_741_824_000L }
}

internal fun Float.formatPercent(): String = String.format(Locale.ROOT, "%.0f%%", this * 100)

internal fun String.toDatePickerMillis(): Long? = runCatching {
    LocalDate.parse(this).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}.getOrNull()

internal fun Long.toIsoDateString(): String =
    java.time.Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate().toString()
