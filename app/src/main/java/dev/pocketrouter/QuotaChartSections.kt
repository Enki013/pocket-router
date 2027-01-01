package dev.pocketrouter

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.time.LocalDate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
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
    onDirtyChange: (Boolean) -> Unit = {},
) {
    // Drafts reset only when the saved policy changes; incoming usage updates
    // during scans must not interrupt editing.
    val policySig = globalPolicy?.let {
        "${it.enabled}|${it.quotaBytes}|${it.period.key}|${it.action.key}|${it.startDate.orEmpty()}|${it.endDate.orEmpty()}|${it.downMbps}|${it.upMbps}|${it.throttleMbps}"
    } ?: "none"
    var enabled by rememberSaveable(policySig) { mutableStateOf(globalPolicy?.enabled == true) }
    var quotaText by rememberSaveable(policySig) {
        mutableStateOf(if ((globalPolicy?.quotaBytes ?: 0L) > 0L) formatGigabytes(globalPolicy!!.quotaBytes) else "")
    }
    var period by rememberSaveable(policySig) { mutableStateOf(globalPolicy?.period ?: QuotaPeriod.MONTHLY) }
    var action by rememberSaveable(policySig) { mutableStateOf(globalPolicy?.action ?: QuotaAction.BLOCK) }
    var startText by rememberSaveable(policySig) { mutableStateOf(globalPolicy?.startDate.orEmpty()) }
    var endText by rememberSaveable(policySig) { mutableStateOf(globalPolicy?.endDate.orEmpty()) }
    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }
    var downSpeedText by rememberSaveable(policySig) {
        mutableStateOf(formatSpeedLimitInput(globalPolicy?.downMbps ?: 0, speedUnit))
    }
    var upSpeedText by rememberSaveable(policySig) {
        mutableStateOf(formatSpeedLimitInput(globalPolicy?.upMbps ?: 0, speedUnit))
    }
    var throttleText by rememberSaveable(policySig) {
        mutableStateOf(formatSpeedLimitInput(globalPolicy?.throttleMbps ?: 1, speedUnit))
    }
    var lastSpeedUnit by rememberSaveable(policySig) { mutableStateOf(speedUnit) }
    LaunchedEffect(speedUnit) {
        if (lastSpeedUnit != speedUnit) {
            val prev = lastSpeedUnit
            lastSpeedUnit = speedUnit
            parseSpeedLimitToMbps(downSpeedText, prev, 0, 1000)?.let { downSpeedText = formatSpeedLimitInput(it, speedUnit) }
            parseSpeedLimitToMbps(upSpeedText, prev, 0, 1000)?.let { upSpeedText = formatSpeedLimitInput(it, speedUnit) }
            parseSpeedLimitToMbps(throttleText, prev, 1, 1000)?.let { throttleText = formatSpeedLimitInput(it, speedUnit) }
        }
    }

    val quotaBytes = parseGigabytes(quotaText)
    val parsedDownMbps = parseSpeedLimitToMbps(downSpeedText, speedUnit, minMbps = 0, maxMbps = 1000)
    val parsedUpMbps = parseSpeedLimitToMbps(upSpeedText, speedUnit, minMbps = 0, maxMbps = 1000)
    val parsedThrottleMbps = parseSpeedLimitToMbps(throttleText, speedUnit, minMbps = 1, maxMbps = 1000)
    val parsedStartDate = remember(startText) { runCatching { LocalDate.parse(startText.trim()) }.getOrNull() }
    val parsedEndDate = remember(endText) { runCatching { LocalDate.parse(endText.trim()) }.getOrNull() }
    val customDatesOrderInvalid = parsedStartDate != null && parsedEndDate != null && parsedStartDate.isAfter(parsedEndDate)
    val customDatesValid = parsedStartDate != null && parsedEndDate != null && !customDatesOrderInvalid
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
            (enabled && period == QuotaPeriod.CUSTOM && (startText.trim() != globalPolicy.startDate.orEmpty() || endText.trim() != globalPolicy.endDate.orEmpty()))
        )
    LaunchedEffect(hasUnsavedChanges) { onDirtyChange(hasUnsavedChanges) }

    fun discardGlobalDraft() {
        enabled = globalPolicy?.enabled == true
        quotaText = if ((globalPolicy?.quotaBytes ?: 0L) > 0L) formatGigabytes(globalPolicy!!.quotaBytes) else ""
        period = globalPolicy?.period ?: QuotaPeriod.MONTHLY
        action = globalPolicy?.action ?: QuotaAction.BLOCK
        startText = globalPolicy?.startDate.orEmpty()
        endText = globalPolicy?.endDate.orEmpty()
        downSpeedText = formatSpeedLimitInput(globalPolicy?.downMbps ?: 0, speedUnit)
        upSpeedText = formatSpeedLimitInput(globalPolicy?.upMbps ?: 0, speedUnit)
        throttleText = formatSpeedLimitInput(globalPolicy?.throttleMbps ?: 1, speedUnit)
    }

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(loc("Shared total speed limit", "Ortak toplam hız sınırı", "共享总速率限制"), style = MaterialTheme.typography.titleMediumEmphasized)
            Text(
                loc(
                    "Total download/upload cap shared by all devices (0 = unlimited). Works even when shared quota is off.",
                    "Tüm cihazların paylaştığı toplam indirme/yükleme tavanı (0 = sınırsız). Ortak kota kapalıyken de çalışır.",
                    "所有设备共享的下载/上传总上限（0 = 不限速）。即使关闭共享配额也有效。",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(loc("Unit:", "Birim:", "单位："), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ConnectedChoiceButtonGroup(
                    options = SpeedUnit.entries,
                    selected = speedUnit,
                    label = { it.label },
                    onSelect = { unit ->
                        if (speedUnit != unit) {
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
                    label = { Text(loc("Total download", "Toplam indirme", "总下载")) },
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
                    label = { Text(loc("Total upload", "Toplam yükleme", "总上传")) },
                    suffix = { Text(speedUnit.label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                    modifier = Modifier.weight(1f),
                )
            }
            val globalSpeedPresets = listOf(
                Triple(0, 0, loc("Unlimited", "Sınırsız", "不限速")),
                Triple(10, 5, "10/5"),
                Triple(25, 10, "25/10"),
                Triple(50, 20, "50/20"),
                Triple(100, 50, "100/50"),
            )
            ExpressivePresetChipRow(
                options = globalSpeedPresets,
                selected = globalSpeedPresets.firstOrNull { (d, u, _) -> parsedDownMbps == d && parsedUpMbps == u },
                label = { (d, u, label) ->
                    if (d == 0 && u == 0) label
                    else if (speedUnit == SpeedUnit.MBPS) "↓$label ${speedUnit.label}"
                    else "↓${formatSpeedLimitInput(d, speedUnit)}/↑${formatSpeedLimitInput(u, speedUnit)} ${speedUnit.label}"
                },
                onSelect = { (d, u, _) ->
                    downSpeedText = formatSpeedLimitInput(d, speedUnit)
                    upSpeedText = formatSpeedLimitInput(u, speedUnit)
                },
            )
            if ((parsedDownMbps ?: 0) > 0 || (parsedUpMbps ?: 0) > 0) {
                Text(
                    loc(
                        "Equivalent: ↓ ${formatSpeedEquivalent(parsedDownMbps ?: 0, speedUnit)} · ↑ ${formatSpeedEquivalent(parsedUpMbps ?: 0, speedUnit)}",
                        "Eşdeğeri: ↓ ${formatSpeedEquivalent(parsedDownMbps ?: 0, speedUnit)} · ↑ ${formatSpeedEquivalent(parsedUpMbps ?: 0, speedUnit)}",
                        "等效：↓ ${formatSpeedEquivalent(parsedDownMbps ?: 0, speedUnit)} · ↑ ${formatSpeedEquivalent(parsedUpMbps ?: 0, speedUnit)}",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Shared quota", "Ortak kota", "共享配额"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "Total usage of all devices on the hotspot network. Per-device speed limits are preserved separately.",
                            "Hotspot ağındaki tüm cihazların toplam kullanımı. Cihaz başına hız sınırları ayrıca korunur.",
                            "热点网络上所有设备的总用量。各设备的限速单独保留。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = enabled, onCheckedChange = { enabled = it })
            }
            if (globalPolicy?.quotaConfigured == true) {
                val animatedGlobalQuotaProgress by animateFloatAsState(
                    targetValue = progress,
                    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "global_quota_progress",
                )
                LinearWavyProgressIndicator(
                    progress = { animatedGlobalQuotaProgress },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (globalPolicy.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Text(
                    "${formatBytes(used)} / ${formatBytes(limit)} · ${progress.formatPercent()}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "${loc("Period:", "Dönem:", "周期：")} ${globalPolicy.periodKey.takeIf(String::isNotBlank) ?: "—"} · " +
                        if (globalPolicy.exhausted) {
                            when (globalPolicy.action) {
                                QuotaAction.BLOCK -> loc("Quota exhausted", "Kota doldu", "配额已用尽")
                                QuotaAction.THROTTLE -> loc(
                                    "Quota exhausted · ${globalPolicy.throttleMbps} Mbps",
                                    "Kota doldu · ${globalPolicy.throttleMbps} Mbit/s",
                                    "配额已用尽 · ${globalPolicy.throttleMbps} Mbps",
                                )
                                QuotaAction.WARN -> loc("Quota exceeded (warning)", "Kota aşıldı (uyarı)", "配额已超出（警告）")
                            }
                        } else loc("Quota active", "Kota açık", "配额生效中"),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (globalPolicy.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            ExpressiveExpandable(visible = enabled) {
                OutlinedTextField(
                    value = quotaText,
                    onValueChange = { quotaText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(7) },
                    label = { Text(loc("Total quota (GB)", "Toplam kota (GB)", "总配额（GB）")) },
                    placeholder = { Text("20") },
                    isError = enabled && quotaText.isNotBlank() && quotaBytes == null,
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                val quotaPresetsGb = listOf(5L, 20L, 50L, 100L)
                ExpressivePresetChipRow(
                    options = quotaPresetsGb,
                    selected = quotaPresetsGb.firstOrNull { quotaBytes == it * 1_073_741_824L },
                    label = { "$it GB" },
                    onSelect = { quotaText = it.toString() },
                )
                ExpressiveDropdownSelector(
                    options = QuotaPeriod.entries,
                    selected = period,
                    label = { it.label },
                    labelText = loc("Quota period", "Kota dönemi", "配额周期"),
                    onSelect = { period = it },
                )
                ExpressiveExpandable(visible = period == QuotaPeriod.CUSTOM, verticalSpacing = 8.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startText,
                            onValueChange = { startText = it.filter { ch -> ch.isDigit() || ch == '-' }.take(10) },
                            label = { Text(loc("Start (YYYY-MM-DD)", "Başlangıç (YYYY-AA-GG)", "开始（YYYY-MM-DD）")) },
                            placeholder = { Text("2026-01-01") },
                            trailingIcon = {
                                IconButton(
                                    onClick = { pickingStartDate = true },
                                    shapes = IconButtonDefaults.shapes(),
                                ) {
                                    Icon(
                                        Icons.Outlined.CalendarMonth,
                                        contentDescription = loc("Pick start date", "Başlangıç tarihi seç", "选择开始日期"),
                                    )
                                }
                            },
                            isError = startText.isNotBlank() && (parsedStartDate == null || customDatesOrderInvalid),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = endText,
                            onValueChange = { endText = it.filter { ch -> ch.isDigit() || ch == '-' }.take(10) },
                            label = { Text(loc("End (YYYY-MM-DD)", "Bitiş (YYYY-AA-GG)", "结束（YYYY-MM-DD）")) },
                            placeholder = { Text("2026-01-31") },
                            trailingIcon = {
                                IconButton(
                                    onClick = { pickingEndDate = true },
                                    shapes = IconButtonDefaults.shapes(),
                                ) {
                                    Icon(
                                        Icons.Outlined.CalendarMonth,
                                        contentDescription = loc("Pick end date", "Bitiş tarihi seç", "选择结束日期"),
                                    )
                                }
                            },
                            isError = endText.isNotBlank() && (parsedEndDate == null || customDatesOrderInvalid),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if ((startText.isNotBlank() && parsedStartDate == null) || (endText.isNotBlank() && parsedEndDate == null)) {
                        Text(
                            loc("Enter valid calendar dates in YYYY-MM-DD format.", "YYYY-AA-GG biçiminde geçerli takvim tarihleri girin.", "请按 YYYY-MM-DD 格式输入有效日期。"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else if (customDatesOrderInvalid) {
                        Text(
                            loc("End date cannot be earlier than start date.", "Bitiş tarihi başlangıç tarihinden önce olamaz.", "结束日期不能早于开始日期。"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                ConnectedChoiceButtonGroup(
                    options = QuotaAction.entries,
                    selected = action,
                    label = { it.shortLabel },
                    onSelect = { action = it },
                )
                ExpressiveExpandable(visible = action == QuotaAction.THROTTLE, verticalSpacing = 8.dp) {
                    OutlinedTextField(
                        value = throttleText,
                        onValueChange = { value ->
                            throttleText = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                            else value.filter(Char::isDigit).take(4)
                        },
                        label = { Text(loc("Post-quota speed", "Kota sonrası hız", "超出配额后速率")) },
                        suffix = { Text(speedUnit.label) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val throttlePresets = listOf(1, 2, 5)
                    ExpressivePresetChipRow(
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
                                "等效：${formatSpeedEquivalent(th, speedUnit)}",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            UnsavedChangesBanner(visible = hasUnsavedChanges, onDiscard = ::discardGlobalDraft)
            FilledTonalButton(
                onClick = {
                    onSave(
                        quotaBytes ?: 0L,
                        period,
                        action,
                        startText.trim().takeIf(String::isNotBlank),
                        endText.trim().takeIf(String::isNotBlank),
                        enabled,
                        parsedDownMbps ?: 0,
                        parsedUpMbps ?: 0,
                        parsedThrottleMbps ?: 1,
                    )
                },
                enabled = !isApplying && parsedDownMbps != null && parsedUpMbps != null &&
                    (!enabled || quotaBytes != null) &&
                    (!enabled || action != QuotaAction.THROTTLE || parsedThrottleMbps != null) &&
                    (period != QuotaPeriod.CUSTOM || !enabled || customDatesValid),
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(if (isApplying) loc("Applying…", "Uygulanıyor…", "应用中…") else loc("Save shared policy", "Ortak politikayı kaydet", "保存共享策略"))
            }
            ClientUsageBreakdown(telemetry = telemetry, deviceNames = deviceNames)
            if (usageHistory.hasData) {
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(loc("Usage history", "Kullanım geçmişi", "使用历史"), style = MaterialTheme.typography.titleSmallEmphasized)
                Text(
                    loc(
                        "Traffic breakdown for the last 24 hours (hourly) and last 30 days (daily).",
                        "Son 24 saat (saatlik) ve son 30 gün (günlük) trafik dökümü.",
                        "最近 24 小时（按小时）和最近 30 天（按天）的流量明细。",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                UsageHistoryChart(usageHistory)
                TextButton(onClick = onExportCsv, shapes = ButtonDefaults.shapes()) { Text(loc("Export as CSV", "CSV olarak dışa aktar", "导出为 CSV")) }
            } else {
                Text(
                    loc(
                        "No usage history data yet. It accumulates here as the daemon measures traffic.",
                        "Kullanım geçmişi için henüz veri yok. Daemon trafik ölçtükçe burada birikir.",
                        "暂无使用历史数据。守护进程测量流量后，数据会在此累积。",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (pickingStartDate) {
        val startPickerState = rememberDatePickerState(
            initialSelectedDateMillis = startText.trim().toDatePickerMillis()
                ?: LocalDate.now().toString().toDatePickerMillis(),
        )
        DatePickerDialog(
            onDismissRequest = { pickingStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        startPickerState.selectedDateMillis?.let { startText = it.toIsoDateString() }
                        pickingStartDate = false
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("OK", "Tamam", "确定")) }
            },
            dismissButton = {
                TextButton(onClick = { pickingStartDate = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "İptal", "取消"))
                }
            },
        ) {
            DatePicker(state = startPickerState)
        }
    }

    if (pickingEndDate) {
        val endPickerState = rememberDatePickerState(
            initialSelectedDateMillis = endText.trim().toDatePickerMillis()
                ?: startText.trim().toDatePickerMillis()
                ?: LocalDate.now().toString().toDatePickerMillis(),
        )
        DatePickerDialog(
            onDismissRequest = { pickingEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        endPickerState.selectedDateMillis?.let { endText = it.toIsoDateString() }
                        pickingEndDate = false
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("OK", "Tamam", "确定")) }
            },
            dismissButton = {
                TextButton(onClick = { pickingEndDate = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "İptal", "取消"))
                }
            },
        ) {
            DatePicker(state = endPickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UsageHistoryChart(usageHistory: UsageHistory.Snapshot) {
    val hapticFeedback = LocalHapticFeedback.current
    var dailyMode by rememberSaveable { mutableStateOf(false) }
    val buckets = if (dailyMode) usageHistory.daily.takeLast(30) else usageHistory.hourly.takeLast(24)
    var selectedKey by rememberSaveable(dailyMode) { mutableStateOf<String?>(null) }
    val selectedIndex = remember(buckets, selectedKey) {
        val idx = buckets.indexOfFirst { it.key == selectedKey }
        if (idx >= 0) idx else buckets.lastIndex
    }
    val selectedBucket = buckets.getOrNull(selectedIndex)
    val maxValue = (buckets.maxOfOrNull { it.totalBytes } ?: 1L).coerceAtLeast(1L)
    val totalDownload = buckets.sumOf { it.downloadBytes }
    val totalUpload = buckets.sumOf { it.uploadBytes }
    val peakBucket = buckets.maxByOrNull { it.totalBytes }
    val downColor = MaterialTheme.colorScheme.primary
    val upColor = MaterialTheme.colorScheme.tertiary
    val highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    val emptySlotColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ConnectedChoiceButtonGroup(
            options = listOf(false, true),
            selected = dailyMode,
            label = { if (it) loc("Daily (30 days)", "Günlük (30 gün)", "每日（30 天）") else loc("Hourly (24 hr)", "Saatlik (24 sa)", "每小时（24 小时）") },
            onSelect = { dailyMode = it },
        )
        if (buckets.isEmpty()) {
            Text(
                if (dailyMode) loc("No daily usage data yet.", "Günlük kullanım verisi henüz oluşmadı.", "暂无每日使用数据。")
                else loc("No hourly usage data yet.", "Saatlik kullanım verisi henüz oluşmadı.", "暂无每小时使用数据。"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val chartA11yDescription = buildString {
                append(
                    if (dailyMode) loc("30-day daily usage chart. ", "30 günlük kullanım grafiği. ", "30 天每日用量图表。")
                    else loc("24-hour usage chart. ", "24 saatlik kullanım grafiği. ", "24 小时用量图表。"),
                )
                append(loc("Total: ", "Toplam: ", "总计："))
                append("${formatBytes(totalDownload)} ↓, ${formatBytes(totalUpload)} ↑. ")
                if (selectedBucket != null) {
                    append(loc("Selected ${selectedBucket.key}: ", "Seçili ${selectedBucket.key}: ", "当前选中 ${selectedBucket.key}："))
                    append("${formatBytes(selectedBucket.downloadBytes)} ↓, ${formatBytes(selectedBucket.uploadBytes)} ↑.")
                }
            }
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(loc("Period total", "Dönem toplamı", "周期总计"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${formatBytes(totalDownload)} ↓ · ${formatBytes(totalUpload)} ↑",
                                style = MaterialTheme.typography.bodySmallEmphasized.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        if (peakBucket != null) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(loc("Peak: ${peakBucket.key}", "Zirve: ${peakBucket.key}", "峰值：${peakBucket.key}"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    formatBytes(peakBucket.totalBytes),
                                    style = MaterialTheme.typography.bodySmallEmphasized.copy(fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .semantics { contentDescription = chartA11yDescription }
                            .pointerInput(buckets) {
                                detectTapGestures { offset ->
                                    if (buckets.isNotEmpty() && size.width > 0) {
                                        val idx = (offset.x / size.width * buckets.size).toInt()
                                            .coerceIn(0, buckets.lastIndex)
                                        val nextKey = buckets[idx].key
                                        if (selectedKey != nextKey) {
                                            selectedKey = nextKey
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        }
                                    }
                                }
                            }
                            .pointerInput(buckets) {
                                var lastScrubKey: String? = null
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        if (buckets.isNotEmpty() && size.width > 0) {
                                            val idx = (offset.x / size.width * buckets.size).toInt()
                                                .coerceIn(0, buckets.lastIndex)
                                            val nextKey = buckets[idx].key
                                            lastScrubKey = nextKey
                                            selectedKey = nextKey
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        }
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        change.consume()
                                        if (buckets.isNotEmpty() && size.width > 0) {
                                            val idx = (change.position.x / size.width * buckets.size).toInt()
                                                .coerceIn(0, buckets.lastIndex)
                                            val nextKey = buckets[idx].key
                                            if (nextKey != lastScrubKey) {
                                                lastScrubKey = nextKey
                                                selectedKey = nextKey
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            }
                                        }
                                    },
                                )
                            },
                    ) {
                        val count = buckets.size.coerceAtLeast(1)
                        val slotWidth = size.width / count
                        val gapPx = 2.dp.toPx().coerceAtMost(slotWidth * 0.25f)
                        val barWidth = (slotWidth - gapPx).coerceAtLeast(2.dp.toPx())
                        val maxBarHeight = (size.height - 6.dp.toPx()).coerceAtLeast(12f)
                        val minNonZeroPx = 5.dp.toPx()
                        val minZeroPx = 2.dp.toPx()
                        val radiusPx = 3.dp.toPx()

                        buckets.forEachIndexed { idx, bucket ->
                            val slotLeft = idx * slotWidth
                            val barLeft = slotLeft + (slotWidth - barWidth) / 2f
                            if (idx == selectedIndex) {
                                drawRoundRect(
                                    color = highlightColor,
                                    topLeft = Offset(slotLeft, 0f),
                                    size = Size(slotWidth, size.height),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                )
                            }
                            if (bucket.totalBytes <= 0L) {
                                drawRoundRect(
                                    color = emptySlotColor,
                                    topLeft = Offset(barLeft, size.height - minZeroPx),
                                    size = Size(barWidth, minZeroPx),
                                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                                )
                            } else {
                                val totalFrac = (bucket.totalBytes.toFloat() / maxValue).coerceIn(0f, 1f)
                                val totalHeight = (maxBarHeight * totalFrac).coerceAtLeast(minNonZeroPx)
                                val downRatio = (bucket.downloadBytes.toFloat() / bucket.totalBytes).coerceIn(0f, 1f)
                                val downHeight = (totalHeight * downRatio).coerceAtLeast(if (bucket.downloadBytes > 0L) 2.dp.toPx() else 0f)
                                val upHeight = (totalHeight - downHeight).coerceAtLeast(0f)

                                if (upHeight > 0.5f) {
                                    drawRoundRect(
                                        color = upColor,
                                        topLeft = Offset(barLeft, size.height - downHeight - upHeight),
                                        size = Size(barWidth, upHeight + (if (downHeight > 0.5f) radiusPx.coerceAtMost(downHeight) else 0f)),
                                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                                    )
                                }
                                if (downHeight > 0.5f) {
                                    if (upHeight > 0.5f) {
                                        drawRect(
                                            color = downColor,
                                            topLeft = Offset(barLeft, size.height - downHeight),
                                            size = Size(barWidth, downHeight),
                                        )
                                    } else {
                                        drawRoundRect(
                                            color = downColor,
                                            topLeft = Offset(barLeft, size.height - downHeight),
                                            size = Size(barWidth, downHeight),
                                            cornerRadius = CornerRadius(radiusPx, radiusPx),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(buckets.first().key, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                                Text(loc("Download", "İndirme", "下载"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(2.dp)))
                                Text(loc("Upload", "Yükleme", "上传"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(buckets.last().key, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (selectedBucket != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = {
                                if (selectedIndex > 0) {
                                    selectedKey = buckets[selectedIndex - 1].key
                                }
                            },
                            enabled = selectedIndex > 0,
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(
                                Icons.Outlined.ChevronLeft,
                                contentDescription = loc("Previous time bucket", "Önceki zaman dilimi", "上一时间段"),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                loc("Selected: ${selectedBucket.key}", "Seçili: ${selectedBucket.key}", "已选：${selectedBucket.key}"),
                                style = MaterialTheme.typography.bodySmallEmphasized.copy(fontFeatureSettings = "tnum"),
                            )
                            Text(
                                "${formatBytes(selectedBucket.totalBytes)} (↓ ${formatBytes(selectedBucket.downloadBytes)} · ↑ ${formatBytes(selectedBucket.uploadBytes)})",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = {
                                if (selectedIndex < buckets.lastIndex) {
                                    selectedKey = buckets[selectedIndex + 1].key
                                }
                            },
                            enabled = selectedIndex < buckets.lastIndex,
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = loc("Next time bucket", "Sonraki zaman dilimi", "下一时间段"),
                            )
                        }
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
    Text(loc("Usage per device", "Cihaz başına kullanım", "各设备用量"), style = MaterialTheme.typography.titleSmallEmphasized)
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
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
