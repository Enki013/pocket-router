package dev.pocketrouter

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun GlobalQuotaSection(
    globalPolicy: GlobalPolicyManager.State?,
    isApplying: Boolean,
    telemetry: LiveTelemetryState,
    deviceNames: Map<String, String>,
    usageHistory: UsageHistory.Snapshot,
    speedUnit: SpeedUnit,
    onChangeSpeedUnit: (SpeedUnit) -> Unit,
    onSave: (Long, QuotaPeriod, QuotaAction, String?, String?, Boolean, Int, Int, Int) -> Unit,
    onExportCsv: () -> Unit,
) {
    // Drafts reset only when the saved policy changes; incoming usage updates
    // during scans must not interrupt editing.
    val policyKey = globalPolicy?.copy(usedBytes = 0L, periodKey = "", exhausted = false, lastEvaluatedAtMillis = 0L)
    var enabled by remember(policyKey) { mutableStateOf(globalPolicy?.enabled == true) }
    var quotaText by remember(policyKey) {
        mutableStateOf(if ((globalPolicy?.quotaBytes ?: 0L) > 0L) formatGigabytes(globalPolicy!!.quotaBytes) else "20")
    }
    var period by remember(policyKey) { mutableStateOf(globalPolicy?.period ?: QuotaPeriod.MONTHLY) }
    var action by remember(policyKey) { mutableStateOf(globalPolicy?.action ?: QuotaAction.BLOCK) }
    var startText by remember(policyKey) { mutableStateOf(globalPolicy?.startDate.orEmpty()) }
    var endText by remember(policyKey) { mutableStateOf(globalPolicy?.endDate.orEmpty()) }
    var downSpeedText by remember(policyKey) {
        mutableStateOf(formatSpeedLimitInput(globalPolicy?.downMbps ?: 0, speedUnit))
    }
    var upSpeedText by remember(policyKey) {
        mutableStateOf(formatSpeedLimitInput(globalPolicy?.upMbps ?: 0, speedUnit))
    }
    var throttleText by remember(policyKey) {
        mutableStateOf(formatSpeedLimitInput(globalPolicy?.throttleMbps ?: 1, speedUnit))
    }

    val quotaBytes = parseGigabytes(quotaText)
    val parsedDownMbps = parseSpeedLimitToMbps(downSpeedText, speedUnit, minMbps = 0, maxMbps = 1000)
    val parsedUpMbps = parseSpeedLimitToMbps(upSpeedText, speedUnit, minMbps = 0, maxMbps = 1000)
    val parsedThrottleMbps = parseSpeedLimitToMbps(throttleText, speedUnit, minMbps = 1, maxMbps = 1000)
    val speedKeyboardType = if (speedUnit == SpeedUnit.MBS) {
        androidx.compose.ui.text.input.KeyboardType.Decimal
    } else {
        androidx.compose.ui.text.input.KeyboardType.Number
    }
    val used = globalPolicy?.usedBytes ?: 0L
    val limit = globalPolicy?.quotaBytes ?: 0L
    val progress = if (limit > 0L) (used.toDouble() / limit).coerceIn(0.0, 1.0).toFloat() else 0f
    val hasUnsavedChanges = globalPolicy != null && (
        enabled != globalPolicy.enabled ||
            period != globalPolicy.period ||
            action != globalPolicy.action ||
            parsedDownMbps != globalPolicy.downMbps ||
            parsedUpMbps != globalPolicy.upMbps ||
            (action == QuotaAction.THROTTLE && parsedThrottleMbps != globalPolicy.throttleMbps) ||
            (enabled && quotaBytes != globalPolicy.quotaBytes) ||
            (enabled && period == QuotaPeriod.CUSTOM && (startText != globalPolicy.startDate.orEmpty() || endText != globalPolicy.endDate.orEmpty()))
        )

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(loc("Shared total speed limit", "Ortak toplam hız sınırı"), style = MaterialTheme.typography.titleMediumEmphasized)
            Text(
                loc(
                    "Total download/upload cap shared by all devices (0 = unlimited). Works even when shared quota is off.",
                    "Tüm cihazların paylaştığı toplam indirme/yükleme tavanı (0 = sınırsız). Ortak kota kapalıyken de çalışır.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(loc("Unit:", "Birim:"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ConnectedChoiceButtonGroup(
                    options = SpeedUnit.entries,
                    selected = speedUnit,
                    label = { it.label },
                    onSelect = { unit ->
                        if (speedUnit != unit) {
                            val curDown = parseSpeedLimitToMbps(downSpeedText, speedUnit, 0, 1000) ?: 0
                            val curUp = parseSpeedLimitToMbps(upSpeedText, speedUnit, 0, 1000) ?: 0
                            val curThrottle = parseSpeedLimitToMbps(throttleText, speedUnit, 1, 1000) ?: 1
                            downSpeedText = formatSpeedLimitInput(curDown, unit)
                            upSpeedText = formatSpeedLimitInput(curUp, unit)
                            throttleText = formatSpeedLimitInput(curThrottle, unit)
                            onChangeSpeedUnit(unit)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = downSpeedText,
                    onValueChange = { value ->
                        downSpeedText = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                        else value.filter(Char::isDigit).take(4)
                    },
                    label = { Text(loc("Total download", "Toplam indirme")) },
                    suffix = { Text(speedUnit.label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = upSpeedText,
                    onValueChange = { value ->
                        upSpeedText = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                        else value.filter(Char::isDigit).take(4)
                    },
                    label = { Text(loc("Total upload", "Toplam yükleme")) },
                    suffix = { Text(speedUnit.label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                    modifier = Modifier.weight(1f),
                )
            }
            val globalSpeedPresets = listOf(
                Triple(0, 0, loc("Unlimited", "Sınırsız")),
                Triple(10, 5, "10/5"),
                Triple(25, 10, "25/10"),
                Triple(50, 20, "50/20"),
                Triple(100, 50, "100/50"),
            )
            ConnectedChoiceButtonGroup(
                options = globalSpeedPresets,
                selected = globalSpeedPresets.firstOrNull { (d, u, _) -> parsedDownMbps == d && parsedUpMbps == u },
                label = { (d, u, label) ->
                    if (d == 0 && u == 0) label
                    else if (speedUnit == SpeedUnit.MBPS) label
                    else "↓${formatSpeedLimitInput(d, speedUnit)}/↑${formatSpeedLimitInput(u, speedUnit)}"
                },
                onSelect = { (d, u, _) ->
                    downSpeedText = formatSpeedLimitInput(d, speedUnit)
                    upSpeedText = formatSpeedLimitInput(u, speedUnit)
                },
                scrollable = true,
            )
            if ((parsedDownMbps ?: 0) > 0 || (parsedUpMbps ?: 0) > 0) {
                Text(
                    loc(
                        "Equivalent: ↓ ${formatSpeedEquivalent(parsedDownMbps ?: 0, speedUnit)} · ↑ ${formatSpeedEquivalent(parsedUpMbps ?: 0, speedUnit)}",
                        "Eşdeğeri: ↓ ${formatSpeedEquivalent(parsedDownMbps ?: 0, speedUnit)} · ↑ ${formatSpeedEquivalent(parsedUpMbps ?: 0, speedUnit)}",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Shared quota", "Ortak kota"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "Total usage of all devices on the hotspot network. Per-device speed limits are preserved separately.",
                            "Hotspot ağındaki tüm cihazların toplam kullanımı. Cihaz başına hız sınırları ayrıca korunur.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            if (globalPolicy?.quotaConfigured == true) {
                val animatedGlobalQuotaProgress by animateFloatAsState(
                    targetValue = progress,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "global_quota_progress",
                )
                LinearWavyProgressIndicator(
                    progress = { animatedGlobalQuotaProgress },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (globalPolicy.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Text(
                    "${formatBytes(used)} / ${formatBytes(limit)} · ${progress.formatPercent()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "${loc("Period:", "Dönem:")} ${globalPolicy.periodKey.takeIf(String::isNotBlank) ?: "—"} · " +
                        if (globalPolicy.exhausted) {
                            when (globalPolicy.action) {
                                QuotaAction.BLOCK -> loc("Quota exhausted", "Kota doldu")
                                QuotaAction.THROTTLE -> loc(
                                    "Quota exhausted · ${globalPolicy.throttleMbps} Mbps",
                                    "Kota doldu · ${globalPolicy.throttleMbps} Mbit/s",
                                )
                                QuotaAction.WARN -> loc("Quota exceeded (warning)", "Kota aşıldı (uyarı)")
                            }
                        } else loc("Quota active", "Kota açık"),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (globalPolicy.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            ExpressiveExpandable(visible = enabled) {
                OutlinedTextField(
                    value = quotaText,
                    onValueChange = { quotaText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(7) },
                    label = { Text(loc("Total quota (GB)", "Toplam kota (GB)")) },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                val quotaPresetsGb = listOf(5L, 20L, 50L, 100L)
                ConnectedChoiceButtonGroup(
                    options = quotaPresetsGb,
                    selected = quotaPresetsGb.firstOrNull { quotaBytes == it * 1_073_741_824L },
                    label = { "$it GB" },
                    onSelect = { quotaText = it.toString() },
                )
                ConnectedChoiceButtonGroup(
                    options = QuotaPeriod.entries,
                    selected = period,
                    label = { it.label },
                    onSelect = { period = it },
                    scrollable = true,
                )
                ExpressiveExpandable(visible = period == QuotaPeriod.CUSTOM, verticalSpacing = 8.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startText,
                            onValueChange = { startText = it.take(10) },
                            label = { Text(loc("Start (YYYY-MM-DD)", "Başlangıç (YYYY-AA-GG)")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = endText,
                            onValueChange = { endText = it.take(10) },
                            label = { Text(loc("End", "Bitiş")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                ConnectedChoiceButtonGroup(
                    options = QuotaAction.entries,
                    selected = action,
                    label = { it.label },
                    onSelect = { action = it },
                    scrollable = true,
                )
                ExpressiveExpandable(visible = action == QuotaAction.THROTTLE, verticalSpacing = 8.dp) {
                    OutlinedTextField(
                        value = throttleText,
                        onValueChange = { value ->
                            throttleText = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                            else value.filter(Char::isDigit).take(4)
                        },
                        label = { Text(loc("Post-quota speed", "Kota sonrası hız")) },
                        suffix = { Text(speedUnit.label) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val throttlePresets = listOf(1, 2, 5)
                    ConnectedChoiceButtonGroup(
                        options = throttlePresets,
                        selected = throttlePresets.firstOrNull { parsedThrottleMbps == it },
                        label = { "${formatSpeedLimitInput(it, speedUnit)} ${speedUnit.label}" },
                        onSelect = { throttleText = formatSpeedLimitInput(it, speedUnit) },
                    )
                    parsedThrottleMbps?.let { th ->
                        Text(
                            loc(
                                "Equivalent: ${formatSpeedEquivalent(th, speedUnit)}",
                                "Eşdeğeri: ${formatSpeedEquivalent(th, speedUnit)}",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            UnsavedChangesBanner(visible = hasUnsavedChanges)
            FilledTonalButton(
                onClick = {
                    onSave(
                        quotaBytes ?: 0L,
                        period,
                        action,
                        startText.takeIf(String::isNotBlank),
                        endText.takeIf(String::isNotBlank),
                        enabled,
                        parsedDownMbps ?: 0,
                        parsedUpMbps ?: 0,
                        parsedThrottleMbps ?: 1,
                    )
                },
                enabled = !isApplying && parsedDownMbps != null && parsedUpMbps != null &&
                    (!enabled || quotaBytes != null) &&
                    (!enabled || action != QuotaAction.THROTTLE || parsedThrottleMbps != null) &&
                    (period != QuotaPeriod.CUSTOM || !enabled || (startText.length == 10 && endText.length == 10)),
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(if (isApplying) loc("Applying…", "Uygulanıyor…") else loc("Save shared policy", "Ortak politikayı kaydet"))
            }
            ClientUsageBreakdown(telemetry = telemetry, deviceNames = deviceNames)
            if (usageHistory.hasData) {
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(loc("Usage history", "Kullanım geçmişi"), style = MaterialTheme.typography.titleSmallEmphasized)
                Text(
                    loc(
                        "Traffic breakdown for the last 24 hours (hourly) and last 30 days (daily).",
                        "Son 24 saat (saatlik) ve son 30 gün (günlük) trafik dökümü.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                UsageHistoryChart(usageHistory)
                TextButton(onClick = onExportCsv, shapes = ButtonDefaults.shapes()) { Text(loc("Export as CSV", "CSV olarak dışa aktar")) }
            } else {
                Text(
                    loc(
                        "No usage history data yet. It accumulates here as the daemon measures traffic.",
                        "Kullanım geçmişi için henüz veri yok. Daemon trafik ölçtükçe burada birikir.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun UsageHistoryChart(usageHistory: UsageHistory.Snapshot) {
    val hapticFeedback = LocalHapticFeedback.current
    var dailyMode by remember { mutableStateOf(false) }
    val buckets = if (dailyMode) usageHistory.daily.takeLast(30) else usageHistory.hourly.takeLast(24)
    var selectedKey by remember(dailyMode) { mutableStateOf<String?>(null) }
    var isPressing by remember(dailyMode) { mutableStateOf(false) }
    val selectedBucket = buckets.firstOrNull { it.key == selectedKey } ?: buckets.lastOrNull()
    val maxValue = (buckets.maxOfOrNull { it.totalBytes } ?: 1L).coerceAtLeast(1L)
    val totalDownload = buckets.sumOf { it.downloadBytes }
    val totalUpload = buckets.sumOf { it.uploadBytes }
    val peakBucket = buckets.maxByOrNull { it.totalBytes }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ConnectedChoiceButtonGroup(
            options = listOf(false, true),
            selected = dailyMode,
            label = { if (it) loc("Daily (30 days)", "Günlük (30 gün)") else loc("Hourly (24 hr)", "Saatlik (24 sa)") },
            onSelect = { dailyMode = it },
        )
        if (buckets.isEmpty()) {
            Text(
                if (dailyMode) loc("No daily usage data yet.", "Günlük kullanım verisi henüz oluşmadı.")
                else loc("No hourly usage data yet.", "Saatlik kullanım verisi henüz oluşmadı."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(loc("Period total", "Dönem toplamı"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${formatBytes(totalDownload)} ↓ · ${formatBytes(totalUpload)} ↑",
                                style = MaterialTheme.typography.bodySmallEmphasized,
                            )
                        }
                        if (peakBucket != null) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(loc("Peak: ${peakBucket.key}", "Zirve: ${peakBucket.key}"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    formatBytes(peakBucket.totalBytes),
                                    style = MaterialTheme.typography.bodySmallEmphasized,
                                )
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(92.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(buckets) {
                                    var lastSelectedKey: String? = null
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { offset ->
                                            isPressing = true
                                            val index = (offset.x / size.width * buckets.size).toInt()
                                                .coerceIn(0, buckets.lastIndex)
                                            val nextKey = buckets[index].key
                                            lastSelectedKey = nextKey
                                            selectedKey = nextKey
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDrag = { change, _ ->
                                            val index = (change.position.x / size.width * buckets.size).toInt()
                                                .coerceIn(0, buckets.lastIndex)
                                            val nextKey = buckets[index].key
                                            if (nextKey != lastSelectedKey) {
                                                lastSelectedKey = nextKey
                                                selectedKey = nextKey
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            }
                                        },
                                        onDragEnd = { isPressing = false },
                                        onDragCancel = { isPressing = false },
                                    )
                                },
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            buckets.forEach { bucket ->
                            val isSelected = isPressing && bucket.key == selectedBucket?.key
                            val totalFraction = (bucket.totalBytes.toFloat() / maxValue).coerceIn(0f, 1f)
                            val downRatio = if (bucket.totalBytes > 0L) {
                                (bucket.downloadBytes.toFloat() / bucket.totalBytes).coerceIn(0f, 1f)
                            } else 1f
                            val barHeight = (88f * totalFraction).coerceAtLeast(if (bucket.totalBytes > 0L) 6f else 2f).dp
                            val targetUpHeight = if (bucket.uploadBytes > 0L) barHeight * (1f - downRatio) else 0.dp
                            val targetDownHeight = (barHeight * downRatio).coerceAtLeast(2.dp)
                            val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.Dp>()
                            val animatedUpHeight by animateDpAsState(
                                targetValue = targetUpHeight,
                                animationSpec = spatialSpec,
                                label = "chart_bar_up_${bucket.key}",
                            )
                            val animatedDownHeight by animateDpAsState(
                                targetValue = targetDownHeight,
                                animationSpec = spatialSpec,
                                label = "chart_bar_down_${bucket.key}",
                            )
                            val slotHighlight by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                label = "chart_slot_highlight_${bucket.key}",
                            )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(
                                            slotHighlight,
                                            RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                                        )
                                        .clickable { selectedKey = bucket.key },
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 0.5.dp),
                                        verticalArrangement = Arrangement.Bottom,
                                    ) {
                                        if (bucket.uploadBytes > 0L || animatedUpHeight > 0.dp) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(animatedUpHeight)
                                                    .background(
                                                        MaterialTheme.colorScheme.tertiary,
                                                        RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
                                                    ),
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(animatedDownHeight)
                                                .background(
                                                    MaterialTheme.colorScheme.primary,
                                                    if (bucket.uploadBytes > 0L || animatedUpHeight > 0.dp) RoundedCornerShape(0.dp)
                                                    else RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                        if (isPressing && selectedBucket != null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.inverseSurface,
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp),
                            ) {
                                Text(
                                    "${selectedBucket.key} · ↓ ${formatBytes(selectedBucket.downloadBytes)} ↑ ${formatBytes(selectedBucket.uploadBytes)}",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.inverseOnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(buckets.first().key, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                                Text(loc("Download", "İndirme"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(2.dp)))
                                Text(loc("Upload", "Yükleme"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(buckets.last().key, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (selectedBucket != null) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(loc("Selected: ${selectedBucket.key}", "Seçili: ${selectedBucket.key}"), style = MaterialTheme.typography.bodySmallEmphasized)
                        Text(
                            "${formatBytes(selectedBucket.totalBytes)} (↓ ${formatBytes(selectedBucket.downloadBytes)} · ↑ ${formatBytes(selectedBucket.uploadBytes)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClientUsageBreakdown(
    telemetry: LiveTelemetryState,
    deviceNames: Map<String, String>,
) {
    val policyStates = telemetry.policyStates
    val knownClients = remember(policyStates) {
        policyStates.values
            .filter { it.lifetimeUsedBytes > 0L }
            .sortedByDescending { it.lifetimeUsedBytes }
            .take(5)
    }
    if (knownClients.isEmpty()) return
    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Text(loc("Usage per device", "Cihaz başına kullanım"), style = MaterialTheme.typography.titleSmallEmphasized)
    knownClients.forEach { state ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.macAddress?.let { deviceNames[it.lowercase()] } ?: state.macAddress ?: state.address,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${formatBytes(state.downloadedBytes)} ↓ · ${formatBytes(state.uploadedBytes)} ↑",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
