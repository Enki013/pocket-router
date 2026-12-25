package dev.pocketrouter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonGroupScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
internal fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    action: (@Composable () -> Unit)? = null,
) {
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
            if (action != null) {
                Spacer(Modifier.height(14.dp))
                action()
            }
        }
    }
}

internal fun copyReport(context: Context, result: RootScanResult, ttlState: TtlState?) {
    val report = buildString {
        val versionName = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        appendLine(
            loc(
                "Pocket Router v$versionName diagnostic summary (${result.scannedAt})",
                "Pocket Router v$versionName tanı özeti (${result.scannedAt})",
                "Pocket Router v$versionName 诊断摘要（${result.scannedAt}）",
            ),
        )
        appendLine("Root: ${if (result.rootGranted) loc("granted", "verildi", "已授予") else loc("none", "yok", "无")}")
        appendLine(loc("Tools", "Araçlar", "工具") + ": ${result.tools.entries.joinToString { "${it.key}=${it.value}" }}")
        appendLine(loc("Interfaces", "Arayüzler", "接口") + ": ${result.interfaces.joinToString { "${it.name}(${it.addresses.joinToString()})" }}")
        appendLine(loc("Hotspot interface", "Hotspot arayüzü", "热点接口") + ": ${result.hotspotInterfaceName ?: loc("unknown", "bilinmiyor", "未知")}")
        ttlState?.capabilities?.let { caps ->
            appendLine(
                loc("IPv4 TTL support", "IPv4 TTL desteği", "IPv4 TTL 支持") + ": " +
                    if (caps.ipv4Supported) loc("Yes", "Var", "是") else "${loc("No", "Yok", "否")} (${caps.ipv4Reason})",
            )
            appendLine(
                loc("IPv6 Hop-Limit support", "IPv6 Hop-Limit desteği", "IPv6 Hop-Limit 支持") + ": " +
                    if (caps.ipv6Supported) loc("Yes", "Var", "是") else "${loc("No", "Yok", "否")} (${caps.ipv6Reason})",
            )
        }
        appendLine(loc("IPv4 neighbor count", "IPv4 komşu sayısı", "IPv4 邻居数") + ": ${result.neighbors.size}")
        appendLine(loc("Verified connected hotspot clients", "Doğrulanmış bağlı hotspot istemcisi", "已验证连接的热点客户端") + ": ${result.hotspotClients.count { it.isPresenceKnown && it.isOnline }}")
        appendLine(loc("Known offline devices", "Bilinen çevrimdışı cihaz", "已知离线设备") + ": ${result.hotspotClients.count { it.isPresenceKnown && !it.isOnline }}")
        result.error?.let { appendLine(loc("Error", "Hata", "错误") + ": $it") }
        appendLine(
            loc(
                "This summary contains scan data; speed limit status is shown on the device card.",
                "Bu özet tarama verilerini içerir; hız sınırı durumu cihaz kartında gösterilir.",
                "此摘要包含扫描数据；限速状态显示在设备卡片上。",
            ),
        )
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(loc("Pocket Router diagnostic summary", "Pocket Router tanı özeti", "Pocket Router 诊断摘要"), report))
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
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (rate != null) "↓ ${formatSpeed(rate.downloadBytesPerSec)}" else "↓ —",
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (rate != null) "↑ ${formatSpeed(rate.uploadBytesPerSec)}" else "↑ —",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "↓ ${formatBytes(counters.downloadBytes)} · ↑ ${formatBytes(counters.uploadBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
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
                contentDescription = if (allowed) loc("Internet access enabled", "İnternet erişimi açık", "互联网访问已启用") else loc("Internet access blocked", "İnternet erişimi engelli", "互联网访问已阻止"),
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
    )
}

/** Shared M3 Expressive switch showing a check icon inside the thumb when enabled. */
@Composable
internal fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            }
        } else null,
    )
}

/** Shared M3 Expressive contained, borderless pill search field. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = {
            Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Outlined.Close, contentDescription = loc("Clear search", "Aramayı temizle", "清除搜索"))
                }
            }
        },
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth(),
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
    selected: T?,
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
                modifier = (if (scrollable) Modifier.widthIn(min = 72.dp) else Modifier.weight(1f))
                    .semantics { role = Role.RadioButton },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(label(option), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** M3 Expressive connected toggle button group for multi-select options (e.g. days of week). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> ConnectedMultiChoiceButtonGroup(
    options: List<T>,
    selected: Set<T>,
    label: (T) -> String,
    onToggle: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (T) -> Boolean = { true },
    scrollable: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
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
                checked = option in selected,
                onCheckedChange = { onToggle(option) },
                enabled = enabled(option),
                shapes = shapes,
                modifier = (if (scrollable) Modifier.widthIn(min = 52.dp) else Modifier.weight(1f))
                    .semantics { role = Role.Checkbox },
                contentPadding = contentPadding,
            ) {
                Text(label(option), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * M3 Expressive ButtonGroup wrapper with standard overflow indicator and horizontal spacing.
 *
 * Wraps [ButtonGroup] in a loose-constraint [Box] so `ButtonGroupMeasurePolicy` (Material3 1.5.0)
 * always receives `minWidth = 0` — avoiding an upstream crash when overflowing items measure the
 * overflow indicator with `constraints.copy(maxWidth = remainingSpace + overflowWidth)`.
 * Weighted children (`Modifier.weight(...)`) still fill the full width via `constraints.maxWidth`.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveButtonGroup(
    modifier: Modifier = Modifier,
    content: ButtonGroupScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        ButtonGroup(
            overflowIndicator = { menuState ->
                ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
            },
            horizontalArrangement = ButtonGroupDefaults.HorizontalArrangement,
            content = content,
        )
    }
}

/** M3 Expressive standard ButtonGroup for 2–4 discrete action buttons with sibling width morphing and overflow. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> ExpressiveActionButtonGroup(
    options: List<T>,
    label: (T) -> String,
    enabled: Boolean,
    onClick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    ExpressiveButtonGroup(modifier = modifier) {
        options.forEach { option ->
            customItem(
                buttonGroupContent = {
                    val interactionSource = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = { onClick(option) },
                        enabled = enabled,
                        shapes = ButtonDefaults.shapes(),
                        interactionSource = interactionSource,
                        modifier = Modifier.animateWidth(interactionSource),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(label(option), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                },
                menuContent = { state ->
                    DropdownMenuItem(
                        text = { Text(label(option)) },
                        enabled = enabled,
                        onClick = {
                            state.dismiss()
                            onClick(option)
                        },
                    )
                },
            )
        }
    }
}

/** M3 Expressive standard ButtonGroup with overflow menu for non-toggleable action options. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> ScrollableConnectedActionButtonGroup(
    options: List<T>,
    label: (T) -> String,
    enabled: Boolean,
    onClick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    ExpressiveButtonGroup(modifier = modifier) {
        options.forEach { option ->
            customItem(
                buttonGroupContent = {
                    val interactionSource = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = { onClick(option) },
                        enabled = enabled,
                        shapes = ButtonDefaults.shapes(),
                        interactionSource = interactionSource,
                        modifier = Modifier.animateWidth(interactionSource),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(label(option), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                },
                menuContent = { state ->
                    DropdownMenuItem(
                        text = { Text(label(option)) },
                        enabled = enabled,
                        onClick = {
                            state.dismiss()
                            onClick(option)
                        },
                    )
                },
            )
        }
    }
}

/** M3 Expressive exposed dropdown menu for long-labeled or 4+ single-select form options. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> ExpressiveDropdownSelector(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    labelText: String? = null,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = label(selected),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            label = labelText?.let { { Text(it) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = enabled)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                DropdownMenuItem(
                    text = {
                        Text(
                            label(option),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                Icons.Outlined.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else null,
                    onClick = {
                        expanded = false
                        if (!isSelected) onSelect(option)
                    },
                )
            }
        }
    }
}

/** M3 Expressive vertical segmented radio list for descriptive 2–4 option single selection. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> ExpressiveRadioGroup(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (T) -> Boolean = { true },
    supporting: ((T) -> String?)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = option == selected
            val isEnabled = enabled(option)
            val supportText = supporting?.invoke(option)
            SegmentedListItem(
                selected = isSelected,
                onClick = { if (!isSelected) onSelect(option) },
                enabled = isEnabled,
                shapes = ListItemDefaults.segmentedShapes(index = index, count = options.size),
                colors = ListItemDefaults.segmentedColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
                leadingContent = {
                    RadioButton(
                        selected = isSelected,
                        onClick = null,
                        enabled = isEnabled,
                    )
                },
                supportingContent = supportText?.let { text -> { Text(text) } },
                modifier = Modifier.semantics { role = Role.RadioButton },
            ) {
                Text(label(option))
            }
        }
    }
}

/** M3 Expressive wrapping FlowRow of tonal toggle buttons for multi-select options (no hidden horizontal scroll). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun <T> ExpressiveFlowMultiToggleGroup(
    options: List<T>,
    selected: Set<T>,
    label: (T) -> String,
    onToggle: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (T) -> Boolean = { true },
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilledTonalToggleButton(
                checked = option in selected,
                onCheckedChange = { onToggle(option) },
                enabled = enabled(option),
                shapes = ToggleButtonDefaults.shapesFor(FilledTonalToggleButtonDefaults.size),
                contentPadding = contentPadding,
                modifier = Modifier.semantics { role = Role.Checkbox },
            ) {
                Text(label(option), maxLines = 1, softWrap = false)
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

/** Displays a crisp ISO/IEC 18004 QR code inside a Material 3 dialog with optional copy action. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QrCodeDialog(
    title: String,
    payload: String,
    subtitle: String? = null,
    onCopy: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val matrix = remember(payload) { QrCodeGenerator.encode(payload) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (matrix != null) {
                    Surface(
                        color = Color.White,
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Box(modifier = Modifier.padding(12.dp)) {
                            Canvas(modifier = Modifier.size(224.dp)) {
                                val quietZone = 2
                                val totalCells = matrix.size + quietZone * 2
                                val cellPx = size.minDimension / totalCells
                                for (y in 0 until matrix.size) {
                                    for (x in 0 until matrix.size) {
                                        if (matrix[x, y]) {
                                            val left = (x + quietZone) * cellPx
                                            val top = (y + quietZone) * cellPx
                                            drawRect(
                                                color = Color.Black,
                                                topLeft = Offset(left, top),
                                                size = Size(cellPx + 0.5f, cellPx + 0.5f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            loc("Data exceeds QR code capacity; share by copying the text.", "Veri QR kodu kapasitesini aşıyor; metni kopyalayarak paylaş.", "数据超出二维码容量；请复制文本进行分享。"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
                subtitle?.let { sub ->
                    Text(
                        sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (onCopy != null) {
                FilledTonalButton(
                    onClick = onCopy,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Copy", "Kopyala", "复制"))
                }
            } else {
                TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(loc("Close", "Kapat", "关闭")) }
            }
        },
        dismissButton = {
            if (onCopy != null) {
                TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(loc("Close", "Kapat", "关闭")) }
            }
        },
    )
}

/** Compact animated banner warning the user about unsaved form changes. */
@Composable
internal fun UnsavedChangesBanner(
    visible: Boolean,
    text: String = loc("You have unsaved changes — don't forget to apply.", "Kaydedilmemiş değişiklikler var — uygulamayı unutma.", "有未保存的更改——别忘了应用。"),
    modifier: Modifier = Modifier,
) {
    ExpressiveExpandable(
        visible = visible,
        modifier = modifier,
        verticalSpacing = 0.dp,
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    text,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
    }
}
