package dev.pocketrouter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonGroupScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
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
    speedUnit: SpeedUnit = SpeedUnit.MBS,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (rate != null) "↓ ${formatSpeed(rate.downloadBytesPerSec, speedUnit)}" else "↓ —",
                style = MaterialTheme.typography.titleLargeEmphasized.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (rate != null) "↑ ${formatSpeed(rate.uploadBytesPerSec, speedUnit)}" else "↑ —",
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "↓ ${formatBytes(counters.downloadBytes)} · ↑ ${formatBytes(counters.uploadBytes)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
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
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
            focusedContainerColor = containerColor,
            unfocusedContainerColor = containerColor,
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
    val fontScale = LocalDensity.current.fontScale
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val shouldScroll = scrollable || fontScale >= 1.3f || (options.size >= 4 && screenWidthDp < 400)
    Row(
        modifier = if (shouldScroll) modifier.horizontalScroll(rememberScrollState()) else modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = selected == option
            val shapes = when {
                options.size <= 1 -> ToggleButtonDefaults.shapesFor(FilledTonalToggleButtonDefaults.size)
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            FilledTonalToggleButton(
                checked = isSelected,
                onCheckedChange = { if (it) onSelect(option) },
                enabled = enabled(option),
                shapes = shapes,
                modifier = (if (shouldScroll) Modifier.widthIn(min = 56.dp) else Modifier.weight(1f))
                    .semantics { role = Role.RadioButton },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                if (isSelected) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    label(option),
                    style = if (isSelected) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** M3 Expressive FilterChip (Chips v37.2.1): 12dp unselected → full pill selected → 8dp pressed via fastSpatial spring. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = if (selected) {
        {
            Icon(
                Icons.Outlined.Check,
                contentDescription = null,
                modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
        }
    } else null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val targetRadius = when {
        isPressed -> 8.dp
        selected -> 16.dp
        else -> 12.dp
    }
    val cornerRadius by animateDpAsState(
        targetValue = targetRadius,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "expressiveChipRadius",
    )
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(cornerRadius),
        interactionSource = interactionSource,
        leadingIcon = leadingIcon,
        label = {
            Text(
                label,
                maxLines = 1,
                softWrap = false,
                fontWeight = if (selected) FontWeight.SemiBold else null,
            )
        },
        modifier = modifier,
    )
}

/** M3 Expressive single-select FilterChip FlowRow for quick-fill form presets. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ExpressivePresetChipRow(
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    selected: T? = null,
    enabled: (T) -> Boolean = { true },
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val isCurrent = selected != null && selected == option
            ExpressiveFilterChip(
                selected = isCurrent,
                onClick = { onSelect(option) },
                enabled = enabled(option),
                label = label(option),
            )
        }
    }
}

/** M3 modal time picker dialog supporting both Dial (TimePicker) and Input (TimeInput) with keyboard/clock toggle. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveTimePickerDialog(
    title: String,
    initialTime: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val is24Hour = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
    val parts = remember(initialTime) {
        val split = initialTime.trim().split(':')
        val h = split.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 22
        val m = split.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        h to m
    }
    val pickerState = rememberTimePickerState(
        initialHour = parts.first,
        initialMinute = parts.second,
        is24Hour = is24Hour,
    )
    var inputMode by remember { mutableStateOf(screenHeightDp < 560) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(title, style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { inputMode = !inputMode },
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(
                        imageVector = if (inputMode) Icons.Outlined.Schedule else Icons.Outlined.Keyboard,
                        contentDescription = if (inputMode) {
                            loc("Switch to clock dial", "Saat kadranına geç", "切换到时钟表盘")
                        } else {
                            loc("Switch to keyboard input", "Klavye girişine geç", "切换到键盘输入")
                        },
                    )
                }
            }
        },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (inputMode) {
                    TimeInput(state = pickerState)
                } else {
                    TimePicker(state = pickerState)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(loc("Cancel", "İptal", "取消"))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(String.format(Locale.ROOT, "%02d:%02d", pickerState.hour, pickerState.minute))
                },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(loc("OK", "Tamam", "确定"))
            }
        },
    )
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
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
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
            val isSelected = option in selected
            FilledTonalToggleButton(
                checked = isSelected,
                onCheckedChange = { onToggle(option) },
                enabled = enabled(option),
                shapes = shapes,
                modifier = (if (scrollable) Modifier.widthIn(min = 48.dp) else Modifier.weight(1f))
                    .semantics { role = Role.Checkbox },
                contentPadding = contentPadding,
            ) {
                if (isSelected) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    label(option),
                    style = if (isSelected) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false,
                )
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

/** M3 accessible checkbox row for draft options requiring an explicit Save/Apply action. */
@Composable
internal fun ExpressiveCheckboxRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    titleStyle: TextStyle = MaterialTheme.typography.titleMediumEmphasized,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                title,
                style = titleStyle,
                color = if (enabled) titleColor else titleColor.copy(alpha = 0.38f),
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) subtitleColor else subtitleColor.copy(alpha = 0.38f),
                )
            }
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
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                DropdownMenuItem(
                    modifier = Modifier
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.tertiaryContainer
                            else Color.Transparent,
                        ),
                    text = {
                        Text(
                            label(option),
                            fontWeight = if (isSelected) FontWeight.SemiBold else null,
                            color = if (isSelected) MaterialTheme.colorScheme.onTertiaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                Icons.Outlined.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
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

@Immutable
internal data class DevicePickerOption(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val isOnline: Boolean = false,
    val isPresenceKnown: Boolean = false,
    val isUnnamed: Boolean = false,
    val summaryLabel: String = title,
)

internal fun buildDevicePickerOptions(
    clients: List<HotspotClient>,
    deviceNames: Map<String, String>,
    extraMacs: Collection<String> = emptyList(),
    dhcpLeases: List<NetworkPolicyManager.DhcpLeaseInfo> = emptyList(),
    includeAllDeviceNames: Boolean = false,
): List<DevicePickerOption> {
    val clientsByMac = linkedMapOf<String, HotspotClient>()
    clients.forEach { client ->
        val mac = client.mac.trim().lowercase(Locale.ROOT)
        if (mac.isNotEmpty() && mac !in clientsByMac) clientsByMac[mac] = client
    }
    val leasesByMac = linkedMapOf<String, NetworkPolicyManager.DhcpLeaseInfo>()
    dhcpLeases.forEach { lease ->
        val mac = lease.mac.trim().lowercase(Locale.ROOT)
        if (mac.isNotEmpty() && mac !in leasesByMac) leasesByMac[mac] = lease
    }
    val namesByMac = linkedMapOf<String, String>()
    deviceNames.forEach { (rawMac, rawName) ->
        val mac = rawMac.trim().lowercase(Locale.ROOT)
        val name = rawName.trim()
        if (mac.isNotEmpty() && name.isNotEmpty() && !name.equals(mac, ignoreCase = true) && mac !in namesByMac) {
            namesByMac[mac] = name
        }
    }
    val allMacs = linkedSetOf<String>()
    allMacs.addAll(clientsByMac.keys)
    allMacs.addAll(leasesByMac.keys)
    extraMacs.forEach { raw ->
        val mac = raw.trim().lowercase(Locale.ROOT)
        if (mac.isNotEmpty()) allMacs.add(mac)
    }
    if (includeAllDeviceNames) {
        allMacs.addAll(namesByMac.keys)
    }
    return allMacs.map { mac ->
        val client = clientsByMac[mac]
        val lease = leasesByMac[mac]
        val resolvedName = namesByMac[mac]
            ?: client?.displayName?.takeIf { it.isNotBlank() && !it.equals(mac, ignoreCase = true) }
            ?: lease?.hostname?.takeIf { it.isNotBlank() && !it.equals(mac, ignoreCase = true) }
        val isUnnamed = resolvedName == null
        val title = resolvedName ?: loc("Unnamed device", "Adsız cihaz", "未命名设备")
        val summaryLabel = resolvedName
            ?: if (mac.length >= 5) loc("Unnamed (${mac.takeLast(5)})", "Adsız (${mac.takeLast(5)})", "未命名 (${mac.takeLast(5)})") else mac
        val isPresenceKnown = client?.isPresenceKnown == true
        val isOnline = client != null && client.isPresenceKnown && client.isOnline
        val subtitle = mac
        DevicePickerOption(
            id = mac,
            title = title,
            subtitle = subtitle,
            isOnline = isOnline,
            isPresenceKnown = isPresenceKnown,
            isUnnamed = isUnnamed,
            summaryLabel = summaryLabel,
        )
    }.sortedWith(
        compareByDescending<DevicePickerOption> { it.isOnline }
            .thenBy { it.isUnnamed }
            .thenBy { it.title.lowercase(Locale.ROOT) }
            .thenBy { it.id },
    )
}

internal fun summarizeDeviceSelection(
    options: List<DevicePickerOption>,
    selectedIds: Set<String>,
    emptyLabel: String,
): String {
    val normalized = selectedIds.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()
    if (normalized.isEmpty()) return emptyLabel
    val seen = linkedSetOf<String>()
    val labels = mutableListOf<String>()
    options.forEach { opt ->
        val key = opt.id.trim().lowercase(Locale.ROOT)
        if (key in normalized && seen.add(key)) {
            labels += opt.summaryLabel
        }
    }
    normalized.filterNot { it in seen }.sorted().forEach { labels += it }
    return if (labels.size <= 3) {
        labels.joinToString(", ")
    } else {
        labels.take(3).joinToString(", ") + " +${labels.size - 3}"
    }
}

/** M3 Expressive multi-device picker using a compact segmented trigger and a modal bottom sheet of checkbox list items. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveDeviceMultiPicker(
    title: String,
    options: List<DevicePickerOption>,
    selectedIds: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emptySummary: String = loc("None selected", "Seçili cihaz yok", "未选择设备"),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    val normalizedSelected = remember(selectedIds) {
        selectedIds.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()
    }
    var showSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val summary = remember(options, normalizedSelected, emptySummary) {
        summarizeDeviceSelection(options, normalizedSelected, emptySummary)
    }

    SegmentedListItem(
        onClick = {
            searchQuery = ""
            showSheet = true
        },
        enabled = enabled,
        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
        colors = ListItemDefaults.segmentedColors(containerColor = containerColor),
        leadingContent = {
            Icon(Icons.Outlined.Devices, contentDescription = null)
        },
        supportingContent = {
            Text(summary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (normalizedSelected.isNotEmpty()) {
                    Text(
                        "${normalizedSelected.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
            }
        },
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

    if (showSheet) {
        val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
        val sheetScope = rememberCoroutineScope()
        fun dismissSheet() {
            sheetScope.launch { sheetState.hide() }.invokeOnCompletion {
                if (!sheetState.isVisible) showSheet = false
            }
        }
        var draftSelected by remember(showSheet) { mutableStateOf(normalizedSelected) }
        val filtered = remember(options, searchQuery) {
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            if (q.isEmpty()) options
            else options.filter { opt ->
                opt.title.lowercase(Locale.ROOT).contains(q) ||
                    opt.id.lowercase(Locale.ROOT).contains(q) ||
                    opt.subtitle?.lowercase(Locale.ROOT)?.contains(q) == true
            }
        }
        val allIds = remember(options) { options.map { it.id.trim().lowercase(Locale.ROOT) }.toSet() }
        val allSelected = allIds.isNotEmpty() && allIds.all { it in draftSelected }

        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { dismissSheet() },
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = loc("Close", "Kapat", "关闭"))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            loc(
                                "${draftSelected.size} of ${options.size} selected",
                                "${options.size} cihazdan ${draftSelected.size} seçili",
                                "已选择 ${draftSelected.size}/${options.size}",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (options.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    draftSelected = if (allSelected) emptySet() else allIds
                                },
                                enabled = enabled,
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(if (allSelected) loc("Clear", "Temizle", "清除") else loc("Select all", "Tümü", "全选"), maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                if (options.size >= 5) {
                    ExpressiveSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it.take(64) },
                        placeholder = loc("Search device or MAC…", "Cihaz veya MAC ara…", "搜索设备或 MAC…"),
                    )
                }
                if (filtered.isEmpty()) {
                    Text(
                        loc("No matching devices", "Eşleşen cihaz yok", "没有匹配的设备"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                        contentPadding = PaddingValues(bottom = 8.dp),
                    ) {
                        itemsIndexed(filtered, key = { _, opt -> opt.id }) { idx, opt ->
                            val key = opt.id.trim().lowercase(Locale.ROOT)
                            val isSelected = key in draftSelected
                            SegmentedListItem(
                                selected = isSelected,
                                onClick = {
                                    draftSelected = if (isSelected) draftSelected - key else draftSelected + key
                                },
                                enabled = enabled,
                                shapes = ListItemDefaults.segmentedShapes(index = idx, count = filtered.size),
                                colors = ListItemDefaults.segmentedColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                ),
                                leadingContent = {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = null,
                                        enabled = enabled,
                                    )
                                },
                                supportingContent = opt.subtitle?.let { sub ->
                                    {
                                        Text(
                                            sub,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                                trailingContent = if (opt.isPresenceKnown) {
                                    {
                                        Text(
                                            if (opt.isOnline) loc("Online", "Bağlı", "在线") else loc("Offline", "Çevrimdışı", "离线"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (opt.isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                } else null,
                            ) {
                                Text(opt.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    OutlinedButton(
                        onClick = { dismissSheet() },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(loc("Cancel", "İptal", "取消"), maxLines = 1, softWrap = false)
                    }
                    FilledTonalButton(
                        onClick = {
                            onSelectionChange(draftSelected)
                            dismissSheet()
                        },
                        enabled = enabled,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(loc("Apply", "Uygula", "应用"), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/** M3 Expressive single-device picker using a compact segmented trigger and a modal bottom sheet of radio list items. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveDeviceSinglePicker(
    title: String,
    options: List<DevicePickerOption>,
    selectedId: String?,
    onSelect: (DevicePickerOption) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String = loc("Select a device", "Cihaz seç", "选择设备"),
    allOptionLabel: String? = null,
    allOptionSubtitle: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    val fullOptions = remember(options, allOptionLabel, allOptionSubtitle) {
        if (allOptionLabel != null) {
            listOf(DevicePickerOption(id = "", title = allOptionLabel, subtitle = allOptionSubtitle)) + options
        } else {
            options
        }
    }
    val normalizedSelected = selectedId?.trim()?.lowercase(Locale.ROOT)
    val selectedOpt = remember(fullOptions, normalizedSelected) {
        if (normalizedSelected == null) null
        else fullOptions.firstOrNull { it.id.trim().lowercase(Locale.ROOT) == normalizedSelected }
    }
    val selectedSummary = when {
        selectedOpt != null && !selectedOpt.subtitle.isNullOrBlank() -> "${selectedOpt.title} · ${selectedOpt.subtitle}"
        selectedOpt != null -> selectedOpt.title
        !normalizedSelected.isNullOrBlank() -> normalizedSelected
        else -> placeholder
    }
    var showSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    SegmentedListItem(
        onClick = {
            searchQuery = ""
            showSheet = true
        },
        enabled = enabled,
        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
        colors = ListItemDefaults.segmentedColors(containerColor = containerColor),
        leadingContent = {
            Icon(Icons.Outlined.Devices, contentDescription = null)
        },
        supportingContent = {
            Text(selectedSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
        },
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

    if (showSheet) {
        val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
        val sheetScope = rememberCoroutineScope()
        fun dismissSheet() {
            sheetScope.launch { sheetState.hide() }.invokeOnCompletion {
                if (!sheetState.isVisible) showSheet = false
            }
        }
        val filtered = remember(fullOptions, searchQuery) {
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            if (q.isEmpty()) fullOptions
            else fullOptions.filter { opt ->
                opt.title.lowercase(Locale.ROOT).contains(q) ||
                    opt.id.lowercase(Locale.ROOT).contains(q) ||
                    opt.subtitle?.lowercase(Locale.ROOT)?.contains(q) == true
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { dismissSheet() },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = loc("Close", "Kapat", "关闭"))
                    }
                }
                if (fullOptions.size >= 5) {
                    ExpressiveSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it.take(64) },
                        placeholder = loc("Search device or MAC…", "Cihaz veya MAC ara…", "搜索设备或 MAC…"),
                    )
                }
                if (filtered.isEmpty()) {
                    Text(
                        loc("No matching devices", "Eşleşen cihaz yok", "没有匹配的设备"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        itemsIndexed(filtered, key = { _, opt -> opt.id.ifEmpty { "__all__" } }) { idx, opt ->
                            val optKey = opt.id.trim().lowercase(Locale.ROOT)
                            val isSelected = normalizedSelected != null && optKey == normalizedSelected
                            SegmentedListItem(
                                selected = isSelected,
                                onClick = {
                                    onSelect(opt)
                                    dismissSheet()
                                },
                                enabled = enabled,
                                shapes = ListItemDefaults.segmentedShapes(index = idx, count = filtered.size),
                                colors = ListItemDefaults.segmentedColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                ),
                                leadingContent = {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = null,
                                        enabled = enabled,
                                    )
                                },
                                supportingContent = opt.subtitle?.let { sub ->
                                    {
                                        Text(
                                            sub,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                                trailingContent = if (opt.isPresenceKnown) {
                                    {
                                        Text(
                                            if (opt.isOnline) loc("Online", "Bağlı", "在线") else loc("Offline", "Çevrimdışı", "离线"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (opt.isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                } else null,
                                modifier = Modifier.semantics { role = Role.RadioButton },
                            ) {
                                Text(opt.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun dnsCategoryLabel(key: String): String = when (key.trim().lowercase(Locale.ROOT)) {
    "ads" -> loc("Ads", "Reklam", "广告")
    "malware" -> loc("Malware", "Zararlı", "恶意软件")
    "adult" -> loc("Adult", "Yetişkin", "成人")
    "social" -> loc("Social", "Sosyal", "社交")
    "gambling" -> loc("Gambling", "Bahis", "赌博")
    else -> key.trim().lowercase(Locale.ROOT)
}

internal fun summarizeCategoryOverrides(
    extraCategories: Set<String>,
    disabledCategories: Set<String>,
    defaultLabel: String = loc("Use global categories", "Genel kategorileri kullan", "使用全局类别"),
): String {
    val cleanExtra = extraCategories.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSortedSet()
    val cleanDisabled = disabledCategories.map { it.trim().lowercase(Locale.ROOT) }
        .filter { it.isNotEmpty() && it !in cleanExtra }
        .toSortedSet()
    val parts = buildList {
        cleanExtra.forEach { add("+${dnsCategoryLabel(it)}") }
        cleanDisabled.forEach { add("-${dnsCategoryLabel(it)}") }
    }
    return when {
        parts.isEmpty() -> defaultLabel
        parts.size <= 3 -> parts.joinToString(", ")
        else -> parts.take(3).joinToString(", ") + " +${parts.size - 3}"
    }
}

private val STANDARD_DNS_OVERRIDE_CATEGORIES = listOf("ads", "malware", "adult", "social", "gambling")

/** M3 Expressive category override picker opening a modal bottom sheet with 3-state connected groups per category. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveCategoryOverridesPicker(
    extraCategories: Set<String>,
    disabledCategories: Set<String>,
    onChange: (extra: Set<String>, disabled: Set<String>) -> Unit,
    modifier: Modifier = Modifier,
    title: String = loc("Category overrides", "Kategori kuralları", "类别规则"),
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    shapes: ListItemShapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
) {
    var showSheet by remember { mutableStateOf(false) }
    val cleanExtra = remember(extraCategories) {
        extraCategories.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()
    }
    val cleanDisabled = remember(disabledCategories, cleanExtra) {
        disabledCategories.map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() && it !in cleanExtra }
            .toSet()
    }
    val overrideCount = cleanExtra.size + cleanDisabled.size
    val summary = remember(cleanExtra, cleanDisabled) {
        summarizeCategoryOverrides(cleanExtra, cleanDisabled)
    }
    val hasStandardOverride = remember(cleanExtra, cleanDisabled) {
        STANDARD_DNS_OVERRIDE_CATEGORIES.any { it in cleanExtra || it in cleanDisabled }
    }

    SegmentedListItem(
        onClick = { showSheet = true },
        enabled = enabled,
        shapes = shapes,
        colors = ListItemDefaults.segmentedColors(containerColor = containerColor),
        leadingContent = {
            Icon(Icons.Outlined.Tune, contentDescription = null)
        },
        supportingContent = {
            Text(summary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (overrideCount > 0) {
                    Text(
                        "$overrideCount",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
            }
        },
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

    if (showSheet) {
        val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
        val sheetScope = rememberCoroutineScope()
        fun dismissSheet() {
            sheetScope.launch { sheetState.hide() }.invokeOnCompletion {
                if (!sheetState.isVisible) showSheet = false
            }
        }
        var draftExtra by remember(showSheet) { mutableStateOf(cleanExtra) }
        var draftDisabled by remember(showSheet) { mutableStateOf(cleanDisabled) }
        val choices = listOf(
            "default" to loc("Default", "Genel", "默认"),
            "extra" to loc("Block", "Engelle", "拦截"),
            "disabled" to loc("Allow", "İzin ver", "放行"),
        )
        val standardSet = remember { STANDARD_DNS_OVERRIDE_CATEGORIES.toSet() }
        val draftHasStandardOverride = remember(draftExtra, draftDisabled) {
            STANDARD_DNS_OVERRIDE_CATEGORIES.any { it in draftExtra || it in draftDisabled }
        }

        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { dismissSheet() },
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = loc("Close", "Kapat", "关闭"))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            loc(
                                "Override global AdBlock categories",
                                "Genel AdBlock kategorilerini geçersiz kıl",
                                "覆盖全局 AdBlock 类别",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (draftHasStandardOverride) {
                            TextButton(
                                onClick = {
                                    draftExtra = draftExtra - standardSet
                                    draftDisabled = draftDisabled - standardSet
                                },
                                enabled = enabled,
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(loc("Reset", "Sıfırla", "重置"), maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    STANDARD_DNS_OVERRIDE_CATEGORIES.forEach { cat ->
                        val selectedKey = when {
                            cat in draftExtra -> "extra"
                            cat in draftDisabled -> "disabled"
                            else -> "default"
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(dnsCategoryLabel(cat), style = MaterialTheme.typography.titleSmall)
                                ConnectedChoiceButtonGroup(
                                    options = choices.map { it.first },
                                    selected = selectedKey,
                                    label = { k -> choices.first { it.first == k }.second },
                                    enabled = { enabled },
                                    onSelect = { next ->
                                        when (next) {
                                            "extra" -> {
                                                draftExtra = draftExtra + cat
                                                draftDisabled = draftDisabled - cat
                                            }
                                            "disabled" -> {
                                                draftExtra = draftExtra - cat
                                                draftDisabled = draftDisabled + cat
                                            }
                                            else -> {
                                                draftExtra = draftExtra - cat
                                                draftDisabled = draftDisabled - cat
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    OutlinedButton(
                        onClick = { dismissSheet() },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(loc("Cancel", "İptal", "取消"), maxLines = 1, softWrap = false)
                    }
                    FilledTonalButton(
                        onClick = {
                            onChange(draftExtra, draftDisabled)
                            dismissSheet()
                        },
                        enabled = enabled,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(loc("Apply", "Uygula", "应用"), maxLines = 1, softWrap = false)
                    }
                }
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
    var copiedInline by remember(payload) { mutableStateOf(false) }
    LaunchedEffect(copiedInline) {
        if (copiedInline) {
            kotlinx.coroutines.delay(2400L)
            copiedInline = false
        }
    }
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
                    onClick = {
                        copiedInline = true
                        onCopy()
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    if (copiedInline) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(loc("Copied", "Kopyalandı", "已复制"))
                    } else {
                        Text(loc("Copy", "Kopyala", "复制"))
                    }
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
    onDiscard: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    ExpressiveExpandable(
        visible = visible,
        modifier = modifier,
        verticalSpacing = 0.dp,
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 12.dp,
                        end = if (onDiscard != null) 4.dp else 12.dp,
                        top = if (onDiscard != null) 4.dp else 10.dp,
                        bottom = if (onDiscard != null) 4.dp else 10.dp,
                    ),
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
                    modifier = Modifier.weight(1f),
                )
                if (onDiscard != null) {
                    TextButton(
                        onClick = onDiscard,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(
                            loc("Discard", "Vazgeç", "放弃"),
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}
