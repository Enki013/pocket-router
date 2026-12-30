package dev.pocketrouter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun HotspotConfigSection(
    hotspotInfo: HotspotConfigManager.HotspotInfo?,
    onOpenSettings: () -> Unit,
    hotspotActive: Boolean = false,
    helperAvailable: Boolean = true,
    isTogglingHotspot: Boolean = false,
    onRestartHotspot: () -> Unit = {},
    onRefreshHotspotInfo: () -> Unit = {},
    onFeedback: (String, Boolean) -> Unit = { _, _ -> },
    onLogAction: (String, String, Boolean) -> Unit = { _, _, _ -> },
) {
    val scope = rememberCoroutineScope()
    var isScanning by remember { mutableStateOf(false) }
    var isApplyingRadio by remember { mutableStateOf(false) }
    var scanReport by remember { mutableStateOf<HotspotConfigManager.ChannelScanReport?>(null) }
    var selectedBand by remember(hotspotInfo?.forcedBand) { mutableStateOf(hotspotInfo?.forcedBand ?: 0) }
    var selectedBw by remember(hotspotInfo?.forcedBandwidthMhz) { mutableStateOf(hotspotInfo?.forcedBandwidthMhz ?: 0) }
    var localRestartHint by remember { mutableStateOf(false) }
    var showRestartConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(hotspotInfo?.restartPending, hotspotActive) {
        if (!hotspotActive || hotspotInfo?.restartPending == false) {
            localRestartHint = false
        }
    }

    val supports6Ghz = hotspotInfo?.allowedSapFreqs?.any { it >= 5925 } == true || hotspotInfo?.forcedBand == 6
    val bandOptions = remember(supports6Ghz, AppLocale.currentLanguage) {
        buildList {
            add(0 to loc("Auto", "Otomatik", "自动"))
            add(2 to "2.4 GHz")
            add(5 to "5 GHz")
            if (supports6Ghz) add(6 to "6 GHz")
        }
    }
    val restartNeeded = hotspotActive && (hotspotInfo?.restartPending == true || localRestartHint)

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hotspotInfo != null) {
                HotspotInfoRow(
                    label = loc("Network name (SSID)", "Ağ adı (SSID)", "网络名称 (SSID)"),
                    value = hotspotInfo.ssid ?: "—",
                    valueStyle = MaterialTheme.typography.bodyMediumEmphasized,
                )
                if (hotspotInfo.activeFreqMhz > 0) {
                    HotspotInfoRow(
                        label = loc("Live radio", "Canlı radyo", "实时射频"),
                        value = buildList {
                            add(loc("Channel ${hotspotInfo.activeChannel} (${hotspotInfo.activeFreqMhz} MHz)", "Kanal ${hotspotInfo.activeChannel} (${hotspotInfo.activeFreqMhz} MHz)", "信道 ${hotspotInfo.activeChannel} (${hotspotInfo.activeFreqMhz} MHz)"))
                            if (hotspotInfo.activeBandwidthLabel.isNotBlank()) add(hotspotInfo.activeBandwidthLabel)
                            if (hotspotInfo.wifiStandardLabel.isNotBlank()) add(hotspotInfo.wifiStandardLabel)
                            if (hotspotInfo.countryCode.isNotBlank()) add(hotspotInfo.countryCode)
                        }.joinToString(" · "),
                        valueStyle = MaterialTheme.typography.bodyMediumEmphasized,
                        valueColor = MaterialTheme.colorScheme.primary,
                    )
                }
                HotspotInfoRow(
                    label = loc("Band / Channel", "Bant / Kanal", "频段 / 信道"),
                    value = "${hotspotInfo.bandLabel} · ${if (hotspotInfo.channel > 0) loc("Channel ${hotspotInfo.channel}", "Kanal ${hotspotInfo.channel}", "信道 ${hotspotInfo.channel}") else loc("Auto", "Otomatik", "自动")}",
                )
                HotspotInfoRow(
                    label = loc("Security", "Güvenlik", "安全性"),
                    value = hotspotInfo.securityLabel + if (hotspotInfo.hiddenSsid) loc(" · Hidden", " · Gizli", " · 隐藏") else "",
                )
                HotspotInfoRow(
                    label = loc("SoftAP client isolation (L2)", "SoftAP istemci izolasyonu (L2)", "SoftAP 客户端隔离 (L2)"),
                    value = if (hotspotInfo.apClientIsolation) loc("On", "Açık", "开") else loc("Off", "Kapalı", "关"),
                )
                if (hotspotInfo.supportedFeatures.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        hotspotInfo.supportedFeatures.forEach { feature ->
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                Text(feature, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            } else {
                Text(
                    loc(
                        "Unable to read hotspot configuration. For password security, it can only be edited in system settings.",
                        "Hotspot yapılandırması okunamadı. Parola güvenliği nedeniyle yalnızca sistem ayarlarından düzenlenir.",
                        "无法读取热点配置。出于密码安全考虑，只能在系统设置中编辑。",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (restartNeeded) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            loc(
                                "Band or channel override saved. Restart the hotspot now to apply the new radio configuration.",
                                "Bant veya kanal zorlaması kaydedildi. Yeni radyo ayarının devreye girmesi için hotspot'u yeniden başlatın.",
                                "频段或信道强制设置已保存。请立即重启热点以应用新的射频配置。",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        if (helperAvailable) {
                            FilledTonalButton(
                                onClick = { showRestartConfirm = true },
                                enabled = !isTogglingHotspot && !isApplyingRadio,
                                modifier = Modifier.fillMaxWidth(),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(
                                    if (isTogglingHotspot) loc("Restarting…", "Yeniden başlatılıyor…", "正在重启…")
                                    else loc("Restart Hotspot", "Hotspot'u Yeniden Başlat", "重启热点"),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(loc("Band override", "Bant zorlama", "频段强制"), style = MaterialTheme.typography.labelLarge)
            ConnectedChoiceButtonGroup(
                options = bandOptions,
                selected = bandOptions.firstOrNull { (band, _) -> selectedBand == band } ?: bandOptions.first(),
                label = { it.second },
                enabled = { !isApplyingRadio && !isTogglingHotspot },
                onSelect = { (bandVal, label) ->
                    if (bandVal == selectedBand) return@ConnectedChoiceButtonGroup
                    val previousBand = selectedBand
                    selectedBand = bandVal
                    scope.launch {
                        isApplyingRadio = true
                        val res = HotspotConfigManager.setForcedBand(if (bandVal == 0) null else bandVal)
                        if (!res.success) {
                            selectedBand = previousBand
                        } else if (hotspotActive) {
                            localRestartHint = true
                        }
                        onRefreshHotspotInfo()
                        onFeedback(res.message, !res.success)
                        onLogAction(loc("Hotspot band", "Hotspot bant", "热点频段"), label, res.success)
                        isApplyingRadio = false
                    }
                },
                scrollable = supports6Ghz,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(loc("Channel lock & scanner", "Kanal kilidi ve tarayıcı", "信道锁定与扫描"), style = MaterialTheme.typography.labelLarge)
                if ((hotspotInfo?.forcedFreqMhz ?: 0) > 0) {
                    val bwSuffix = if ((hotspotInfo?.forcedBandwidthMhz ?: 0) > 0) " · ${hotspotInfo?.forcedBandwidthMhz} MHz" else ""
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(
                            loc(
                                "Locked: Ch${hotspotInfo?.forcedChannel} (${hotspotInfo?.forcedFreqMhz} MHz$bwSuffix)",
                                "Kilitli: K${hotspotInfo?.forcedChannel} (${hotspotInfo?.forcedFreqMhz} MHz$bwSuffix)",
                                "已锁定：信道${hotspotInfo?.forcedChannel} (${hotspotInfo?.forcedFreqMhz} MHz$bwSuffix)",
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            Text(
                loc(
                    "Channel width (applies when locking a specific channel)",
                    "Kanal genişliği (belirli bir kanal kilitlendiğinde uygulanır)",
                    "信道宽度（锁定特定信道时生效）",
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val bwOptions = listOf(0 to loc("Auto", "Oto", "自动"), 20 to "20 MHz", 40 to "40 MHz", 80 to "80 MHz")
            ConnectedChoiceButtonGroup(
                options = bwOptions,
                selected = bwOptions.firstOrNull { (bw, _) -> selectedBw == bw },
                label = { it.second },
                onSelect = { (bw, bwLabel) ->
                    val prevBw = selectedBw
                    selectedBw = bw
                    val lockedFreq = hotspotInfo?.forcedFreqMhz ?: 0
                    if (lockedFreq > 0) {
                        scope.launch {
                            isApplyingRadio = true
                            val res = HotspotConfigManager.setForcedChannel(lockedFreq, bw)
                            if (!res.success) {
                                selectedBw = prevBw
                            } else if (hotspotActive) {
                                localRestartHint = true
                            }
                            onRefreshHotspotInfo()
                            onFeedback(res.message, !res.success)
                            onLogAction(loc("Hotspot channel width", "Hotspot kanal genişliği", "热点信道宽度"), bwLabel, res.success)
                            isApplyingRadio = false
                        }
                    }
                },
                enabled = { !isApplyingRadio && !isTogglingHotspot },
                scrollable = true,
            )

            val runChannelScan: () -> Unit = {
                if (!isScanning) scope.launch {
                    isScanning = true
                    val report = HotspotConfigManager.scanChannels(triggerFreshScan = true)
                    scanReport = report
                    if (report == null) onFeedback(loc("Channel scan failed.", "Kanal taraması yapılamadı.", "信道扫描失败。"), true)
                    else onFeedback(
                        loc(
                            "${report.networks.size} networks scanned · ${report.channels.size} allowed channels analyzed.",
                            "${report.networks.size} ağ tarandı · ${report.channels.size} izinli kanal analiz edildi.",
                            "已扫描 ${report.networks.size} 个网络 · 已分析 ${report.channels.size} 个可用信道。",
                        ),
                        false,
                    )
                    isScanning = false
                }
            }
            val resetAutoChannel: () -> Unit = {
                scope.launch {
                    isApplyingRadio = true
                    val res = HotspotConfigManager.setForcedChannel(null)
                    if (res.success) {
                        selectedBw = 0
                        if (hotspotActive) localRestartHint = true
                    }
                    onRefreshHotspotInfo()
                    onFeedback(res.message, !res.success)
                    onLogAction(loc("Hotspot channel", "Hotspot kanal", "热点信道"), loc("Auto", "Otomatik", "自动"), res.success)
                    isApplyingRadio = false
                }
            }
            ExpressiveButtonGroup {
                customItem(
                    buttonGroupContent = {
                        val interactionSource = remember { MutableInteractionSource() }
                        FilledTonalButton(
                            onClick = runChannelScan,
                            enabled = !isScanning,
                            interactionSource = interactionSource,
                            modifier = Modifier.weight(1f).animateWidth(interactionSource),
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(if (isScanning) loc("Scanning…", "Taranıyor…", "扫描中…") else loc("Scan channels", "Kanalları tara", "扫描信道"), maxLines = 1, softWrap = false) }
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text(loc("Scan channels", "Kanalları tara", "扫描信道")) },
                            enabled = !isScanning,
                            onClick = { state.dismiss(); runChannelScan() },
                        )
                    },
                )
                customItem(
                    buttonGroupContent = {
                        val interactionSource = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = resetAutoChannel,
                            enabled = !isApplyingRadio,
                            interactionSource = interactionSource,
                            modifier = Modifier.animateWidth(interactionSource),
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(loc("Auto channel", "Oto kanal", "自动信道"), maxLines = 1, softWrap = false) }
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text(loc("Auto channel", "Oto kanal", "自动信道")) },
                            enabled = !isApplyingRadio,
                            onClick = { state.dismiss(); resetAutoChannel() },
                        )
                    },
                )
            }

            scanReport?.let { report ->
                val recommended = buildList<Triple<String, Int, String>> {
                    if (report.best24FreqMhz > 0) {
                        val (ch, _) = HotspotConfigManager.freqToChannel(report.best24FreqMhz)
                        add(Triple(loc("2.4G: Ch$ch (${report.best24FreqMhz})", "2.4G: K$ch (${report.best24FreqMhz})", "2.4G：信道$ch (${report.best24FreqMhz})"), report.best24FreqMhz, loc("2.4G Ch$ch (${report.best24FreqMhz} MHz)", "2.4G K$ch (${report.best24FreqMhz} MHz)", "2.4G 信道$ch (${report.best24FreqMhz} MHz)")))
                    }
                    if (report.best5FreqMhz > 0) {
                        val (ch, _) = HotspotConfigManager.freqToChannel(report.best5FreqMhz)
                        add(Triple(loc("5G: Ch$ch (${report.best5FreqMhz})", "5G: K$ch (${report.best5FreqMhz})", "5G：信道$ch (${report.best5FreqMhz})"), report.best5FreqMhz, loc("5G Ch$ch (${report.best5FreqMhz} MHz)", "5G K$ch (${report.best5FreqMhz} MHz)", "5G 信道$ch (${report.best5FreqMhz} MHz)")))
                    }
                }
                if (recommended.isNotEmpty()) {
                    ExpressiveActionButtonGroup(
                        options = recommended,
                        label = { it.first },
                        enabled = !isApplyingRadio,
                        onClick = { (_, freq, logDetail) ->
                            scope.launch {
                                isApplyingRadio = true
                                val res = HotspotConfigManager.setForcedChannel(freq, selectedBw)
                                if (res.success && hotspotActive) localRestartHint = true
                                onRefreshHotspotInfo()
                                onFeedback(res.message, !res.success)
                                onLogAction(loc("Hotspot channel", "Hotspot kanal", "热点信道"), logDetail, res.success)
                                isApplyingRadio = false
                            }
                        },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    report.channels.sortedBy { it.score }.take(8).forEach { c ->
                        val isLockedThis = hotspotInfo?.forcedFreqMhz == c.freqMhz
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                loc("Ch${c.channel} (${c.band}) · ${c.apCount} APs", "K${c.channel} (${c.band}) · ${c.apCount} ağ", "信道${c.channel} (${c.band}) · ${c.apCount} 个 AP") + if (c.strongestRssi < 0) " · ${c.strongestRssi} dBm" else "",
                                style = if (isLockedThis) MaterialTheme.typography.labelSmallEmphasized else MaterialTheme.typography.labelSmall,
                                color = if (isLockedThis) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        isApplyingRadio = true
                                        val res = HotspotConfigManager.setForcedChannel(c.freqMhz, selectedBw)
                                        if (res.success && hotspotActive) localRestartHint = true
                                        onRefreshHotspotInfo()
                                        onFeedback(res.message, !res.success)
                                        onLogAction(loc("Hotspot channel", "Hotspot kanal", "热点信道"), loc("Ch${c.channel} (${c.freqMhz} MHz)", "K${c.channel} (${c.freqMhz} MHz)", "信道${c.channel} (${c.freqMhz} MHz)"), res.success)
                                        isApplyingRadio = false
                                    }
                                },
                                enabled = !isApplyingRadio,
                                shapes = ButtonDefaults.shapes(),
                            ) { Text(if (isLockedThis) loc("Locked", "Kilitli", "已锁定") else loc("Apply", "Uygula", "应用")) }
                        }
                    }
                }
            }

            Text(
                loc(
                    "Band/channel overrides take effect when the hotspot restarts; the password is unchanged. SSID and password changes are made in system hotspot settings.",
                    "Bant/kanal zorlaması hotspot yeniden başlatıldığında devreye girer; parola değiştirilmez. SSID ve parola değişiklikleri sistem hotspot ayarlarından yapılır.",
                    "频段/信道强制设置在热点重启后生效；密码不会改变。SSID 和密码的更改需在系统热点设置中进行。",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth(), shapes = ButtonDefaults.shapes()) {
                Text(loc("Open Android hotspot settings", "Android hotspot ayarlarını aç", "打开 Android 热点设置"))
            }
        }
    }

    if (showRestartConfirm) {
        AlertDialog(
            onDismissRequest = { showRestartConfirm = false },
            title = { Text(loc("Restart Hotspot?", "Hotspot yeniden başlatılsın mı?", "重启热点？")) },
            text = {
                Text(
                    loc(
                        "Connected Wi-Fi devices will briefly disconnect and reconnect on the new band/channel.",
                        "Bağlı Wi-Fi cihazlarının bağlantısı kısa süreliğine kesilip yeni bant/kanalda yeniden bağlanır.",
                        "已连接的 Wi-Fi 设备将短暂断开并在新频段/信道上重新连接。",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestartConfirm = false
                        localRestartHint = false
                        onRestartHotspot()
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
private fun HotspotInfoRow(
    label: String,
    value: String,
    valueStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = valueStyle,
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

private enum class HotspotDnsMode {
    DEFAULT,
    CUSTOM,
    ADBLOCK,
    ;

    val label: String
        get() = when (this) {
            DEFAULT -> loc("Default", "Varsayılan", "默认")
            CUSTOM -> loc("Custom", "Özel", "自定义")
            ADBLOCK -> "AdBlock"
        }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun HotspotDnsSection(
    networkState: NetworkPolicyManager.NetworkState?,
    clients: List<HotspotClient> = emptyList(),
    deviceNames: Map<String, String>,
    isApplying: Boolean,
    isTesting: Boolean,
    onSave: (NetworkPolicyManager.DnsPolicy) -> Unit,
    onSaveClientDnsFilter: (String, NetworkPolicyManager.DnsClientFilterPolicy?) -> Unit = { _, _ -> },
    onTest: (String) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val dns = networkState?.dns ?: NetworkPolicyManager.DnsPolicy()
    val filter = dns.filter
    val status = networkState?.status
    val savedMode = when {
        filter.enabled -> HotspotDnsMode.ADBLOCK
        dns.enabled -> HotspotDnsMode.CUSTOM
        else -> HotspotDnsMode.DEFAULT
    }

    var mode by rememberSaveable(savedMode) { mutableStateOf(savedMode) }
    var serverText by rememberSaveable(dns.server) { mutableStateOf(dns.server.ifBlank { "1.1.1.1" }) }
    var enforce by rememberSaveable(dns.enforce) { mutableStateOf(dns.enforce) }

    var upstreamMode by rememberSaveable(filter.upstreamMode) { mutableStateOf(filter.upstreamMode) }
    var upstreamUrl by rememberSaveable(filter.upstreamUrl) { mutableStateOf(filter.upstreamUrl) }
    var categories by remember(filter.categories) { mutableStateOf(filter.categories.toSet()) }
    var customBlockText by rememberSaveable(filter.customBlock) { mutableStateOf(filter.customBlock.joinToString("\n")) }
    var customAllowText by rememberSaveable(filter.customAllow) { mutableStateOf(filter.customAllow.joinToString("\n")) }
    var autoRouterLan by rememberSaveable(filter.autoRouterLan) { mutableStateOf(filter.autoRouterLan) }
    var autoDhcpLan by rememberSaveable(filter.autoDhcpLan) { mutableStateOf(filter.autoDhcpLan) }
    var safeSearchEnabled by rememberSaveable(filter.safeSearch.enabled) { mutableStateOf(filter.safeSearch.enabled) }
    var safeSearchGoogle by rememberSaveable(filter.safeSearch.google) { mutableStateOf(filter.safeSearch.google) }
    var safeSearchYouTube by rememberSaveable(filter.safeSearch.youtube) { mutableStateOf(filter.safeSearch.youtube) }
    var safeSearchBing by rememberSaveable(filter.safeSearch.bing) { mutableStateOf(filter.safeSearch.bing) }
    var safeSearchYtMode by rememberSaveable(filter.safeSearch.youtubeMode) { mutableStateOf(filter.safeSearch.youtubeMode) }
    var blocklists by remember(filter.blocklists) { mutableStateOf(filter.blocklists) }
    var pendingDeleteBlocklist by remember { mutableStateOf<NetworkPolicyManager.DnsBlocklistSource?>(null) }
    var newBlocklistName by rememberSaveable { mutableStateOf("") }
    var newBlocklistUrl by rememberSaveable { mutableStateOf("") }
    var isSyncingBlocklists by remember { mutableStateOf(false) }
    var showBlocklists by rememberSaveable { mutableStateOf(false) }
    val clientPolicies = filter.clientPolicies
    var showClientPolicies by remember { mutableStateOf(false) }
    var selectedPolicyMac by remember { mutableStateOf("") }
    var cpBypassAdBlock by remember { mutableStateOf(false) }
    var cpForceAdBlock by remember { mutableStateOf(false) }
    var cpForceSafeSearch by remember { mutableStateOf(false) }
    var cpBypassSafeSearch by remember { mutableStateOf(false) }
    var cpExtraCats by remember { mutableStateOf(setOf<String>()) }
    var cpDisabledCats by remember { mutableStateOf(setOf<String>()) }

    fun applyClientPolicyDraft(draft: NetworkPolicyManager.DnsClientPolicyEditorDraft) {
        selectedPolicyMac = draft.mac
        cpBypassAdBlock = draft.bypassAdBlock
        cpForceAdBlock = draft.forceAdBlock
        cpForceSafeSearch = draft.forceSafeSearch
        cpBypassSafeSearch = draft.bypassSafeSearch
        cpExtraCats = draft.extraCategories
        cpDisabledCats = draft.disabledCategories
    }
    var localRecords by remember(filter.localRecords) { mutableStateOf(filter.localRecords) }
    var newLocalDomain by remember { mutableStateOf("") }
    var newLocalIp by remember { mutableStateOf("") }
    var showAdvancedLocal by remember { mutableStateOf(false) }

    var showLog by remember { mutableStateOf(false) }
    var querySnapshot by remember { mutableStateOf<DnsQueryManager.DnsQueriesSnapshot?>(null) }
    var isLoadingLog by remember { mutableStateOf(false) }

    val validServer = NetworkPolicyManager.isValidDnsIpv4(serverText)
    val validUpstream = NetworkPolicyManager.isValidDnsUpstreamUrl(upstreamMode, upstreamUrl)
    val customClientCount = remember(dns.clients) {
        dns.clients.count { it.mode == NetworkPolicyManager.DnsClientMode.CUSTOM }
    }
    val parsedBlockList = remember(customBlockText) { NetworkPolicyManager.parseDomainList(customBlockText) }
    val parsedAllowList = remember(customAllowText) { NetworkPolicyManager.parseDomainList(customAllowText) }
    val isDirty = mode != savedMode || when (mode) {
        HotspotDnsMode.DEFAULT -> false
        HotspotDnsMode.CUSTOM -> serverText.trim() != dns.server.trim() || enforce != dns.enforce
        HotspotDnsMode.ADBLOCK -> enforce != dns.enforce ||
            upstreamMode != filter.upstreamMode ||
            upstreamUrl.trim() != filter.upstreamUrl.trim() ||
            categories.sorted() != filter.categories.sorted() ||
            parsedBlockList != filter.customBlock ||
            parsedAllowList != filter.customAllow ||
            localRecords != filter.localRecords ||
            autoRouterLan != filter.autoRouterLan ||
            autoDhcpLan != filter.autoDhcpLan ||
            safeSearchEnabled != filter.safeSearch.enabled ||
            safeSearchGoogle != filter.safeSearch.google ||
            safeSearchYouTube != filter.safeSearch.youtube ||
            safeSearchBing != filter.safeSearch.bing ||
            safeSearchYtMode != filter.safeSearch.youtubeMode ||
            blocklists != filter.blocklists
    }
    LaunchedEffect(isDirty) { onDirtyChange(isDirty) }

    fun buildUpdatedDnsPolicy(): NetworkPolicyManager.DnsPolicy = dns.copy(
        enabled = mode == HotspotDnsMode.CUSTOM,
        server = serverText.trim(),
        enforce = enforce,
        filter = filter.copy(
            enabled = mode == HotspotDnsMode.ADBLOCK,
            upstreamMode = upstreamMode,
            upstreamUrl = upstreamUrl.trim(),
            categories = categories.sorted(),
            customBlock = parsedBlockList,
            customAllow = parsedAllowList,
            localRecords = localRecords,
            autoRouterLan = autoRouterLan,
            autoDhcpLan = autoDhcpLan,
            safeSearch = NetworkPolicyManager.DnsSafeSearchPolicy(
                enabled = safeSearchEnabled,
                google = safeSearchGoogle,
                youtube = safeSearchYouTube,
                bing = safeSearchBing,
                youtubeMode = safeSearchYtMode,
            ),
            blocklists = blocklists,
            clientPolicies = filter.clientPolicies,
        ),
    )

    fun discardDnsDraft() {
        mode = savedMode
        serverText = dns.server.ifBlank { "1.1.1.1" }
        enforce = dns.enforce
        upstreamMode = filter.upstreamMode
        upstreamUrl = filter.upstreamUrl
        categories = filter.categories.toSet()
        customBlockText = filter.customBlock.joinToString("\n")
        customAllowText = filter.customAllow.joinToString("\n")
        autoRouterLan = filter.autoRouterLan
        autoDhcpLan = filter.autoDhcpLan
        safeSearchEnabled = filter.safeSearch.enabled
        safeSearchGoogle = filter.safeSearch.google
        safeSearchYouTube = filter.safeSearch.youtube
        safeSearchBing = filter.safeSearch.bing
        safeSearchYtMode = filter.safeSearch.youtubeMode
        blocklists = filter.blocklists
        localRecords = filter.localRecords
    }

    val categoryOptions = listOf(
        "ads" to loc("Ads & Trackers", "Reklam & İzleyici", "广告与跟踪器"),
        "malware" to loc("Malware / Crypto", "Zararlı / Madenci", "恶意软件 / 挖矿"),
        "adult" to loc("Adult", "Yetişkin", "成人内容"),
        "social" to loc("Social Media", "Sosyal Medya", "社交媒体"),
        "gambling" to loc("Gambling", "Bahis", "赌博"),
    )

    val statusText = when {
        status?.dnsFilterActive == true ->
            loc(
                "Active: AdBlock (:${status.dnsFilterPort}) · ${status.dnsFilterRulesCount} rules",
                "Aktif: AdBlock (:${status.dnsFilterPort}) · ${status.dnsFilterRulesCount} kural",
                "当前：AdBlock (:${status.dnsFilterPort}) · ${status.dnsFilterRulesCount} 条规则",
            ) + if (status.dnsEnforceApplied) loc(" · DoT/IPv6 blocked", " · DoT/IPv6 engelli", " · 已拦截 DoT/IPv6") else ""
        dns.enabled && status?.dnsApplied == true ->
            loc(
                "Active: Custom DNS (${dns.server})",
                "Aktif: Özel DNS (${dns.server})",
                "当前：自定义 DNS (${dns.server})",
            ) + if (status.dnsEnforceApplied) loc(" · DoT/IPv6 blocked", " · DoT/IPv6 engelli", " · 已拦截 DoT/IPv6") else ""
        customClientCount > 0 && status?.dnsApplied == true ->
            loc(
                "Global: Default · custom DNS active on $customClientCount device(s)",
                "Genel: Varsayılan · $customClientCount cihazda özel DNS etkin",
                "全局：默认 · $customClientCount 台设备使用自定义 DNS",
            )
        else -> loc("Active: Default hotspot DNS", "Aktif: Varsayılan hotspot DNS", "当前：默认热点 DNS")
    }
    val statusIsActive = status?.dnsFilterActive == true || (dns.enabled && status?.dnsApplied == true)
    val motionScheme = MaterialTheme.motionScheme

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(loc("Hotspot DNS", "Hotspot DNS", "热点 DNS"), style = MaterialTheme.typography.titleMediumEmphasized)
                Text(
                    statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (statusIsActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            status?.lastError?.let {
                Text(loc("Error: $it", "Hata: $it", "错误：$it"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            ConnectedChoiceButtonGroup(
                options = HotspotDnsMode.entries,
                selected = mode,
                label = { it.label },
                enabled = { !isApplying },
                onSelect = { mode = it },
            )
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    val effects = motionScheme.defaultEffectsSpec<Float>()
                    fadeIn(animationSpec = effects) togetherWith fadeOut(animationSpec = effects)
                },
                label = "hotspot_dns_mode_content",
            ) { currentMode ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (currentMode) {
                        HotspotDnsMode.DEFAULT -> {
                            Text(
                                loc(
                                    "All devices use the default Android hotspot DNS server.",
                                    "Tüm cihazlar Android hotspot'un varsayılan DNS sunucusunu kullanır.",
                                    "所有设备都使用 Android 热点的默认 DNS 服务器。",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            UnsavedChangesBanner(visible = isDirty, onDiscard = ::discardDnsDraft)
                            if (isDirty) {
                                FilledTonalButton(
                                    onClick = { onSave(buildUpdatedDnsPolicy()) },
                                    enabled = !isApplying,
                                    modifier = Modifier.fillMaxWidth(),
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(if (isApplying) loc("Applying…", "Uygulanıyor…", "应用中…") else loc("Switch to default DNS", "Varsayılan DNS'e dön", "切换为默认 DNS")) }
                            }
                        }
                        HotspotDnsMode.CUSTOM -> {
                            val dnsPresets = listOf(
                                "1.1.1.1" to "Cloudflare",
                                "8.8.8.8" to "Google",
                                "9.9.9.9" to "Quad9",
                                "94.140.14.14" to "AdGuard",
                            )
                            OutlinedTextField(
                                value = serverText,
                                onValueChange = { serverText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(15) },
                                label = { Text(loc("IPv4 DNS server", "IPv4 DNS sunucusu", "IPv4 DNS 服务器")) },
                                singleLine = true,
                                isError = !validServer,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            ExpressivePresetChipRow(
                                options = dnsPresets,
                                selected = dnsPresets.firstOrNull { (ip, _) -> serverText.trim() == ip },
                                label = { (ip, label) -> "$label ($ip)" },
                                enabled = { !isApplying },
                                onSelect = { (ip, _) -> serverText = ip },
                            )
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(loc("Block DoT (853) and IPv6 DNS", "DoT (853) ve IPv6 DNS'i engelle", "拦截 DoT (853) 和 IPv6 DNS"), style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        loc(
                                            "Prevents devices from bypassing redirection with Private DNS. Exempt devices are unaffected.",
                                            "Cihazların özel DNS ile yönlendirmeyi atlamasını önler. Muaf cihazlar etkilenmez.",
                                            "防止设备通过 Private DNS 绕过重定向。设为“直连 DNS”的设备不受影响。",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ExpressiveSwitch(checked = enforce, onCheckedChange = { enforce = it }, enabled = !isApplying)
                            }
                            UnsavedChangesBanner(visible = isDirty, onDiscard = ::discardDnsDraft)
                            ExpressiveButtonGroup {
                                customItem(
                                    buttonGroupContent = {
                                        val interactionSource = remember { MutableInteractionSource() }
                                        OutlinedButton(
                                            onClick = { onTest(serverText) },
                                            enabled = !isTesting && validServer,
                                            interactionSource = interactionSource,
                                            modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                            shapes = ButtonDefaults.shapes(),
                                        ) { Text(if (isTesting) loc("Testing…", "Test…", "测试中…") else loc("Test connection", "Bağlantıyı test et", "测试连接"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                    },
                                    menuContent = { state ->
                                        DropdownMenuItem(
                                            text = { Text(loc("Test connection", "Bağlantıyı test et", "测试连接")) },
                                            enabled = !isTesting && validServer,
                                            onClick = { state.dismiss(); onTest(serverText) },
                                        )
                                    },
                                )
                                customItem(
                                    buttonGroupContent = {
                                        val interactionSource = remember { MutableInteractionSource() }
                                        FilledTonalButton(
                                            onClick = { onSave(buildUpdatedDnsPolicy()) },
                                            enabled = !isApplying && validServer,
                                            interactionSource = interactionSource,
                                            modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                            shapes = ButtonDefaults.shapes(),
                                        ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "保存中…") else loc("Save DNS", "DNS kaydet", "保存 DNS"), maxLines = 1, softWrap = false) }
                                    },
                                    menuContent = { state ->
                                        DropdownMenuItem(
                                            text = { Text(loc("Save DNS", "DNS kaydet", "保存 DNS")) },
                                            enabled = !isApplying && validServer,
                                            onClick = {
                                                state.dismiss()
                                                onSave(buildUpdatedDnsPolicy())
                                            },
                                        )
                                    },
                                )
                            }
                        }
                        HotspotDnsMode.ADBLOCK -> {
                            Text(loc("Upstream DNS protocol", "Üst DNS protokolü", "上游 DNS 协议"), style = MaterialTheme.typography.labelLarge)
                            ConnectedChoiceButtonGroup(
                                options = NetworkPolicyManager.DnsUpstreamMode.entries,
                                selected = upstreamMode,
                                label = { it.label },
                                onSelect = { nextMode ->
                                    upstreamMode = nextMode
                                    upstreamUrl = when (nextMode) {
                                        NetworkPolicyManager.DnsUpstreamMode.DOH -> "https://cloudflare-dns.com/dns-query"
                                        NetworkPolicyManager.DnsUpstreamMode.DOT -> "1.1.1.1:853"
                                        NetworkPolicyManager.DnsUpstreamMode.UDP -> "1.1.1.1"
                                    }
                                },
                                scrollable = true,
                            )
                            OutlinedTextField(
                                value = upstreamUrl,
                                onValueChange = { upstreamUrl = it.trim().take(128) },
                                label = {
                                    Text(
                                        when (upstreamMode) {
                                            NetworkPolicyManager.DnsUpstreamMode.DOH -> "DoH HTTPS URL"
                                            NetworkPolicyManager.DnsUpstreamMode.DOT -> loc("DoT address (e.g. 1.1.1.1:853)", "DoT adres (ör. 1.1.1.1:853)", "DoT 地址（例如 1.1.1.1:853）")
                                            NetworkPolicyManager.DnsUpstreamMode.UDP -> loc("UDP DNS IPv4 (e.g. 1.1.1.1)", "UDP DNS IPv4 (ör. 1.1.1.1)", "UDP DNS IPv4（例如 1.1.1.1）")
                                        },
                                    )
                                },
                                isError = !validUpstream,
                                supportingText = if (!validUpstream) {
                                    {
                                        Text(
                                            when (upstreamMode) {
                                                NetworkPolicyManager.DnsUpstreamMode.DOH -> loc("Enter a valid https:// DoH endpoint URL.", "Geçerli bir https:// DoH uç nokta adresi girin.", "请输入有效的 https:// DoH 端点 URL。")
                                                NetworkPolicyManager.DnsUpstreamMode.DOT -> loc("Enter a valid IPv4 or hostname (optional :port).", "Geçerli bir IPv4 veya alan adı girin (isteğe bağlı :port).", "请输入有效的 IPv4 或主机名（可选 :端口）。")
                                                NetworkPolicyManager.DnsUpstreamMode.UDP -> loc("Enter a valid IPv4 DNS address (optional :port).", "Geçerli bir IPv4 DNS adresi girin (isteğe bağlı :port).", "请输入有效的 IPv4 DNS 地址（可选 :端口）。")
                                            },
                                        )
                                    }
                                } else null,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (upstreamMode == NetworkPolicyManager.DnsUpstreamMode.UDP) {
                                val udpIp = upstreamUrl.trim().substringBefore(':')
                                OutlinedButton(
                                    onClick = { onTest(udpIp) },
                                    enabled = !isTesting && validUpstream && NetworkPolicyManager.isValidDnsIpv4(udpIp),
                                    modifier = Modifier.fillMaxWidth(),
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(if (isTesting) loc("Testing…", "Test ediliyor…", "测试中…") else loc("Test upstream DNS", "Üst DNS bağlantısını test et", "测试上游 DNS 连接"))
                                }
                            }
                            if (upstreamMode == NetworkPolicyManager.DnsUpstreamMode.DOH) {
                                val dohPresets = listOf(
                                    "Cloudflare" to "https://cloudflare-dns.com/dns-query",
                                    "Google" to "https://dns.google/dns-query",
                                    "Quad9" to "https://dns.quad9.net/dns-query",
                                    "AdGuard" to "https://dns.adguard-dns.com/dns-query",
                                )
                                ExpressivePresetChipRow(
                                    options = dohPresets,
                                    selected = dohPresets.firstOrNull { (_, url) -> upstreamUrl == url },
                                    label = { it.first },
                                    enabled = { !isApplying },
                                    onSelect = { (_, url) -> upstreamUrl = url },
                                )
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(loc("Block DoT (853) and IPv6 DNS", "DoT (853) ve IPv6 DNS'i engelle", "拦截 DoT (853) 和 IPv6 DNS"), style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        loc(
                                            "Prevents devices from bypassing the filter with Private DNS. Exempt devices are unaffected.",
                                            "Cihazların özel DNS ile filtreyi atlamasını önler. Muaf cihazlar etkilenmez.",
                                            "防止设备通过 Private DNS 绕过过滤。设为“直连 DNS”的设备不受影响。",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ExpressiveSwitch(checked = enforce, onCheckedChange = { enforce = it }, enabled = !isApplying)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(loc("Block categories", "Engelleme kategorileri", "拦截类别"), style = MaterialTheme.typography.labelLarge)
                            ExpressiveFlowMultiToggleGroup(
                                options = categoryOptions,
                                selected = categoryOptions.filter { it.first in categories }.toSet(),
                                label = { it.second },
                                onToggle = { (key, _) ->
                                    categories = if (key in categories) categories - key else categories + key
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(loc("Enforce SafeSearch", "SafeSearch zorla", "强制安全搜索"), style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        loc(
                                            "Rewrites Google, YouTube, and Bing to official SafeSearch VIPs.",
                                            "Google, YouTube ve Bing'i resmi SafeSearch IP'lerine yönlendirir.",
                                            "将 Google、YouTube 和 Bing 解析到官方安全搜索 VIP。",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ExpressiveSwitch(checked = safeSearchEnabled, onCheckedChange = { safeSearchEnabled = it }, enabled = !isApplying)
                            }
                            if (safeSearchEnabled) {
                                val ssProviders = listOf(
                                    "google" to "Google",
                                    "youtube" to "YouTube",
                                    "bing" to "Bing",
                                )
                                val ssSelected = buildSet {
                                    if (safeSearchGoogle) add(ssProviders[0])
                                    if (safeSearchYouTube) add(ssProviders[1])
                                    if (safeSearchBing) add(ssProviders[2])
                                }
                                ExpressiveFlowMultiToggleGroup(
                                    options = ssProviders,
                                    selected = ssSelected,
                                    label = { it.second },
                                    onToggle = { (key, _) ->
                                        when (key) {
                                            "google" -> safeSearchGoogle = !safeSearchGoogle
                                            "youtube" -> safeSearchYouTube = !safeSearchYouTube
                                            "bing" -> safeSearchBing = !safeSearchBing
                                        }
                                    },
                                )
                                if (safeSearchYouTube) {
                                    val ytModes = listOf(
                                        "strict" to loc("YouTube: Strict", "YouTube: Katı", "YouTube：严格"),
                                        "moderate" to loc("YouTube: Moderate", "YouTube: Orta", "YouTube：适度"),
                                    )
                                    ConnectedChoiceButtonGroup(
                                        options = ytModes.map { it.first },
                                        selected = safeSearchYtMode,
                                        label = { k -> ytModes.firstOrNull { it.first == k }?.second ?: k },
                                        enabled = { !isApplying },
                                        onSelect = { safeSearchYtMode = it },
                                    )
                                }
                            }
                            TextButton(
                                onClick = { showBlocklists = !showBlocklists },
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(
                                    if (showBlocklists) loc("Hide external blocklists (${blocklists.size}/8)", "Harici blok listelerini gizle (${blocklists.size}/8)", "隐藏外部拦截列表（${blocklists.size}/8）")
                                    else loc("External blocklists (${blocklists.size}/8)", "Harici blok listeleri (${blocklists.size}/8)", "外部拦截列表（${blocklists.size}/8）"),
                                )
                            }
                            ExpressiveExpandable(visible = showBlocklists, verticalSpacing = 10.dp) {
                                val presets = listOf(
                                    Triple("oisd-small", "OISD Small", "https://small.oisd.nl"),
                                    Triple("hagezi-light", "HaGeZi Light", "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/light-onlydomains.txt"),
                                    Triple("stevenblack", "StevenBlack", "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"),
                                    Triple("adguard-dns", "AdGuard DNS", "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt"),
                                )
                                val extCount = status?.dnsFilterExternalRulesCount ?: 0
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        if (extCount > 0) loc("$extCount external domains active", "$extCount harici alan adı aktif", "$extCount 个外部域名已生效")
                                        else loc("HTTPS blocklist subscriptions", "HTTPS blok listesi abonelikleri", "HTTPS 拦截列表订阅"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    TextButton(
                                        onClick = {
                                            if (blocklists != filter.blocklists) {
                                                onFeedback(loc("Apply AdBlock settings first, then tap Sync now.", "Önce AdBlock ayarlarını uygula, ardından Şimdi eşitle'ye dokun.", "请先应用 AdBlock 设置，然后再点击立即同步。"), true)
                                            } else {
                                                scope.launch {
                                                    isSyncingBlocklists = true
                                                    val res = DnsQueryManager.refreshBlocklists()
                                                    onFeedback(res.message, !res.success)
                                                    querySnapshot = DnsQueryManager.fetch()
                                                    isSyncingBlocklists = false
                                                }
                                            }
                                        },
                                        enabled = !isSyncingBlocklists && !isApplying,
                                        shapes = ButtonDefaults.shapes(),
                                    ) {
                                        Text(if (isSyncingBlocklists) loc("Syncing…", "Eşitleniyor…", "同步中…") else loc("Sync now", "Şimdi eşitle", "立即同步"))
                                    }
                                }
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    presets.forEach { (id, name, url) ->
                                        TextButton(
                                            onClick = {
                                                if (blocklists.any { it.id == id || it.url == url }) {
                                                    onFeedback(loc("Blocklist already added.", "Liste zaten ekli.", "拦截列表已存在。"), true)
                                                } else if (blocklists.size >= 8) {
                                                    onFeedback(loc("Maximum 8 blocklists allowed.", "En fazla 8 liste eklenebilir.", "最多允许添加 8 个列表。"), true)
                                                } else {
                                                    blocklists = blocklists + NetworkPolicyManager.DnsBlocklistSource(id, name, url, true)
                                                }
                                            },
                                            enabled = !isApplying,
                                            shapes = ButtonDefaults.shapes(),
                                        ) { Text("+ $name") }
                                    }
                                }
                                if (blocklists.isNotEmpty()) {
                                    val stById = querySnapshot?.blocklists?.associateBy { it.id }.orEmpty()
                                    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                                        blocklists.forEachIndexed { idx, bl ->
                                            val st = stById[bl.id]
                                            val metaText = when {
                                                st != null && st.lastError.isNotBlank() -> "${bl.url} · ${st.lastError}"
                                                st != null && st.domainCount > 0 -> "${st.domainCount} ${loc("domains", "alan", "个域名")} · ${bl.url}"
                                                else -> bl.url
                                            }
                                            SegmentedListItem(
                                                shapes = ListItemDefaults.segmentedShapes(index = idx, count = blocklists.size),
                                                colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                                trailingContent = {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        ExpressiveSwitch(
                                                            checked = bl.enabled,
                                                            onCheckedChange = { checked ->
                                                                blocklists = blocklists.mapIndexed { i, item -> if (i == idx) item.copy(enabled = checked) else item }
                                                            },
                                                            enabled = !isApplying,
                                                        )
                                                        IconButton(
                                                            onClick = { pendingDeleteBlocklist = bl },
                                                            enabled = !isApplying,
                                                            shapes = IconButtonDefaults.shapes(),
                                                        ) {
                                                            Icon(Icons.Outlined.Close, contentDescription = loc("Delete blocklist", "Listeyi sil", "删除列表"), tint = MaterialTheme.colorScheme.error)
                                                        }
                                                    }
                                                },
                                            ) {
                                                Column {
                                                    Text(bl.name, style = MaterialTheme.typography.bodyMediumEmphasized)
                                                    Text(metaText, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = newBlocklistName,
                                            onValueChange = { newBlocklistName = it.take(40) },
                                            label = { Text(loc("Name", "Ad", "名称")) },
                                            singleLine = true,
                                            modifier = Modifier.weight(0.42f),
                                        )
                                        OutlinedTextField(
                                            value = newBlocklistUrl,
                                            onValueChange = { newBlocklistUrl = it.trim().take(256) },
                                            label = { Text("https://…") },
                                            singleLine = true,
                                            modifier = Modifier.weight(0.58f),
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            val u = newBlocklistUrl.trim()
                                            if (!u.startsWith("https://")) {
                                                onFeedback(loc("URL must start with https://", "URL https:// ile başlamalı", "URL 必须以 https:// 开头"), true)
                                            } else if (!NetworkPolicyManager.isValidBlocklistUrl(u)) {
                                                onFeedback(loc("Enter a valid public https:// blocklist URL.", "Geçerli bir genel https:// blok listesi adresi girin.", "请输入有效的公网 https:// 拦截列表 URL。"), true)
                                            } else if (blocklists.size >= 8) {
                                                onFeedback(loc("Maximum 8 blocklists allowed.", "En fazla 8 liste eklenebilir.", "最多允许添加 8 个列表。"), true)
                                            } else {
                                                val rawId = newBlocklistName.ifBlank { u.removePrefix("https://").substringBefore('/') }
                                                    .lowercase().replace(Regex("[^a-z0-9_-]+"), "-").trim('-').take(26).ifBlank { "list" }
                                                var id = rawId
                                                var n = 2
                                                while (blocklists.any { it.id == id }) { id = "${rawId.take(22)}-${n++}" }
                                                blocklists = blocklists + NetworkPolicyManager.DnsBlocklistSource(id, newBlocklistName.trim().ifBlank { id }, u, true)
                                                newBlocklistName = ""
                                                newBlocklistUrl = ""
                                            }
                                        },
                                        enabled = !isApplying && newBlocklistUrl.isNotBlank(),
                                        modifier = Modifier.fillMaxWidth(),
                                        shapes = ButtonDefaults.shapes(),
                                    ) { Text(loc("Add blocklist", "Blok listesi ekle", "添加拦截列表")) }
                                }
                            }
                            TextButton(
                                onClick = { showClientPolicies = !showClientPolicies },
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(
                                    if (showClientPolicies) loc("Hide per-device exceptions (${clientPolicies.size})", "Cihaz istisnalarını gizle (${clientPolicies.size})", "隐藏设备例外规则（${clientPolicies.size}）")
                                    else loc("Per-device AdBlock & SafeSearch (${clientPolicies.size})", "Cihaz bazlı AdBlock & SafeSearch (${clientPolicies.size})", "按设备 AdBlock 与安全搜索（${clientPolicies.size}）"),
                                )
                            }
                            ExpressiveExpandable(visible = showClientPolicies, verticalSpacing = 10.dp) {
                                val knownDevices = remember(clients, deviceNames, status?.dhcpLeases, clientPolicies) {
                                    buildDevicePickerOptions(
                                        clients = clients,
                                        deviceNames = deviceNames,
                                        extraMacs = clientPolicies.map { it.mac },
                                        dhcpLeases = status?.dhcpLeases.orEmpty(),
                                        includeAllDeviceNames = true,
                                    )
                                }
                                if (clientPolicies.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                                        clientPolicies.forEachIndexed { idx, cp ->
                                            val macKey = cp.mac.lowercase()
                                            val devTitle = deviceNames[macKey]?.takeIf { it.isNotBlank() && !it.equals(macKey, ignoreCase = true) && !NetworkPolicyManager.isValidDnsIpv4(it) }
                                                ?: loc("Unnamed device", "Adsız cihaz", "未命名设备")
                                            val tags = buildList {
                                                if (cp.bypassAdBlock) add(loc("Bypass AdBlock", "AdBlock Muaf", "跳过 AdBlock"))
                                                if (cp.forceAdBlock) add(loc("Force AdBlock", "AdBlock Zorla", "强制 AdBlock"))
                                                if (cp.forceSafeSearch) add(loc("Force SafeSearch", "SafeSearch Zorla", "强制安全搜索"))
                                                if (cp.bypassSafeSearch) add(loc("Bypass SafeSearch", "SafeSearch Muaf", "跳过安全搜索"))
                                                summarizeCategoryOverrides(
                                                    cp.extraCategories.toSet(),
                                                    cp.disabledCategories.toSet(),
                                                    defaultLabel = "",
                                                ).takeIf { it.isNotEmpty() }?.let { add(it) }
                                            }.joinToString(" · ")
                                            SegmentedListItem(
                                                onClick = {
                                                    applyClientPolicyDraft(NetworkPolicyManager.loadDnsClientPolicyDraft(cp.mac, clientPolicies))
                                                },
                                                enabled = !isApplying,
                                                shapes = ListItemDefaults.segmentedShapes(index = idx, count = clientPolicies.size),
                                                colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                                supportingContent = {
                                                    Text(
                                                        if (tags.isNotBlank()) "$macKey · $tags" else macKey,
                                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                },
                                                trailingContent = {
                                                    IconButton(
                                                        onClick = {
                                                            if (cp.mac.equals(selectedPolicyMac.trim(), ignoreCase = true)) {
                                                                applyClientPolicyDraft(NetworkPolicyManager.DnsClientPolicyEditorDraft())
                                                            }
                                                            onSaveClientDnsFilter(cp.mac, null)
                                                        },
                                                        enabled = !isApplying,
                                                        shapes = IconButtonDefaults.shapes(),
                                                    ) {
                                                        Icon(Icons.Outlined.Delete, contentDescription = loc("Remove exception", "İstisnayı kaldır", "移除例外"), tint = MaterialTheme.colorScheme.error)
                                                    }
                                                },
                                            ) {
                                                Text(devTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                                val trimmedMac = selectedPolicyMac.trim().lowercase()
                                val existingPolicy = clientPolicies.firstOrNull { it.mac.equals(trimmedMac, ignoreCase = true) }
                                if (selectedPolicyMac.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            if (existingPolicy != null) loc("Edit exception", "İstisnayı düzenle", "编辑例外")
                                            else loc("New exception", "Yeni istisna", "新建例外"),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        IconButton(
                                            onClick = { applyClientPolicyDraft(NetworkPolicyManager.DnsClientPolicyEditorDraft()) },
                                            enabled = !isApplying,
                                            shapes = IconButtonDefaults.shapes(),
                                        ) {
                                            Icon(Icons.Outlined.Close, contentDescription = loc("Cancel", "İptal", "取消"))
                                        }
                                    }
                                }
                                if (knownDevices.isNotEmpty()) {
                                    ExpressiveDeviceSinglePicker(
                                        title = loc("Device", "Cihaz", "设备"),
                                        options = knownDevices,
                                        selectedId = selectedPolicyMac.takeIf { it.isNotBlank() },
                                        enabled = !isApplying,
                                        onSelect = { opt ->
                                            val nextMac = opt.id
                                            if (!nextMac.equals(selectedPolicyMac.trim(), ignoreCase = true)) {
                                                applyClientPolicyDraft(NetworkPolicyManager.loadDnsClientPolicyDraft(nextMac, clientPolicies))
                                            }
                                        },
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = selectedPolicyMac,
                                        onValueChange = { raw ->
                                            val nextMac = raw.trim().lowercase().take(17)
                                            if (nextMac != selectedPolicyMac) {
                                                val wasExisting = clientPolicies.any { it.mac.equals(selectedPolicyMac.trim(), ignoreCase = true) }
                                                val nowExisting = clientPolicies.any { it.mac.equals(nextMac, ignoreCase = true) }
                                                if (nowExisting || wasExisting) {
                                                    applyClientPolicyDraft(NetworkPolicyManager.loadDnsClientPolicyDraft(nextMac, clientPolicies))
                                                } else {
                                                    selectedPolicyMac = nextMac
                                                }
                                            }
                                        },
                                        label = { Text("MAC (aa:bb:cc:dd:ee:ff)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                val adBlockChoices = listOf(
                                    "default" to loc("Default", "Varsayılan", "默认"),
                                    "force" to loc("Force", "Zorla", "强制"),
                                    "bypass" to loc("Bypass", "Muaf", "跳过"),
                                )
                                val selectedAdBlockChoice = when {
                                    cpForceAdBlock -> "force"
                                    cpBypassAdBlock -> "bypass"
                                    else -> "default"
                                }
                                Text("AdBlock", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                ConnectedChoiceButtonGroup(
                                    options = adBlockChoices.map { it.first },
                                    selected = selectedAdBlockChoice,
                                    label = { k -> adBlockChoices.first { it.first == k }.second },
                                    enabled = { !isApplying },
                                    onSelect = { next ->
                                        when (next) {
                                            "force" -> { cpForceAdBlock = true; cpBypassAdBlock = false }
                                            "bypass" -> { cpForceAdBlock = false; cpBypassAdBlock = true }
                                            else -> { cpForceAdBlock = false; cpBypassAdBlock = false }
                                        }
                                    },
                                )
                                val safeSearchChoices = listOf(
                                    "default" to loc("Default", "Varsayılan", "默认"),
                                    "force" to loc("Force", "Zorla", "强制"),
                                    "bypass" to loc("Bypass", "Muaf", "跳过"),
                                )
                                val selectedSafeSearchChoice = when {
                                    cpForceSafeSearch -> "force"
                                    cpBypassSafeSearch -> "bypass"
                                    else -> "default"
                                }
                                Text("SafeSearch", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                ConnectedChoiceButtonGroup(
                                    options = safeSearchChoices.map { it.first },
                                    selected = selectedSafeSearchChoice,
                                    label = { k -> safeSearchChoices.first { it.first == k }.second },
                                    enabled = { !isApplying },
                                    onSelect = { next ->
                                        when (next) {
                                            "force" -> { cpForceSafeSearch = true; cpBypassSafeSearch = false }
                                            "bypass" -> { cpForceSafeSearch = false; cpBypassSafeSearch = true }
                                            else -> { cpForceSafeSearch = false; cpBypassSafeSearch = false }
                                        }
                                    },
                                )
                                ExpressiveCategoryOverridesPicker(
                                    extraCategories = cpExtraCats,
                                    disabledCategories = cpDisabledCats,
                                    onChange = { ex, dis ->
                                        cpExtraCats = ex
                                        cpDisabledCats = dis
                                    },
                                    enabled = !isApplying,
                                )
                                val standardCats = remember { setOf("ads", "malware", "adult", "social", "gambling") }
                                val hasHiddenCats = existingPolicy != null &&
                                    (existingPolicy.extraCategories + existingPolicy.disabledCategories).any { it.lowercase() !in standardCats }
                                val allControlsDefault = !cpBypassAdBlock && !cpForceAdBlock && !cpForceSafeSearch && !cpBypassSafeSearch && cpExtraCats.isEmpty() && cpDisabledCats.isEmpty() && !hasHiddenCats
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (existingPolicy != null) Arrangement.SpaceBetween else Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (existingPolicy != null) {
                                        TextButton(
                                            onClick = {
                                                onSaveClientDnsFilter(existingPolicy.mac, null)
                                                applyClientPolicyDraft(NetworkPolicyManager.DnsClientPolicyEditorDraft())
                                            },
                                            enabled = !isApplying,
                                            shapes = ButtonDefaults.shapes(),
                                        ) {
                                            Text(
                                                loc("Remove", "Kaldır", "移除"),
                                                color = MaterialTheme.colorScheme.error,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            val mac = trimmedMac
                                            val policyLimit = NetworkPolicyManager.MAX_DNS_CLIENT_POLICIES
                                            val effDnsMode = dns.clients.firstOrNull { it.mac.equals(mac, ignoreCase = true) && it.mode != NetworkPolicyManager.DnsClientMode.INHERIT }?.mode
                                                ?: networkState?.groups.orEmpty().firstOrNull { it.dnsMode != NetworkPolicyManager.DnsClientMode.INHERIT && it.members.any { m -> m.equals(mac, ignoreCase = true) } }?.dnsMode
                                                ?: NetworkPolicyManager.DnsClientMode.INHERIT
                                            if (!mac.matches(Regex("^([0-9a-f]{2}:){5}[0-9a-f]{2}$"))) {
                                                onFeedback(loc("Select a valid device MAC.", "Geçerli bir cihaz MAC seç.", "请选择有效的设备 MAC。"), true)
                                            } else if (existingPolicy != null && allControlsDefault) {
                                                onSaveClientDnsFilter(mac, null)
                                                applyClientPolicyDraft(NetworkPolicyManager.DnsClientPolicyEditorDraft())
                                            } else if (existingPolicy == null && clientPolicies.size >= policyLimit) {
                                                onFeedback(loc("Device policy limit reached ($policyLimit). Remove one before adding another.", "Cihaz kuralı sınırına ($policyLimit) ulaşıldı. Yeni bir kural eklemeden önce birini kaldır.", "设备规则已达上限（$policyLimit 条）。请先删除一条再添加。"), true)
                                            } else if (allControlsDefault) {
                                                onFeedback(loc("Select at least one rule.", "En az bir kural seç.", "请至少选择一条规则。"), true)
                                            } else if (cpForceSafeSearch && effDnsMode != NetworkPolicyManager.DnsClientMode.INHERIT) {
                                                onFeedback(loc("Force SafeSearch requires Inherit DNS mode (effective: ${effDnsMode.key}).", "SafeSearch Zorla için cihazın DNS modu Miras olmalıdır (etkin: ${effDnsMode.key}).", "强制安全搜索要求设备继承 DNS（当前：${effDnsMode.key}）。"), true)
                                            } else if (cpBypassSafeSearch && networkState?.groups.orEmpty().any { it.forceSafeSearch && it.members.any { m -> m.equals(mac, ignoreCase = true) } }) {
                                                val grpName = networkState?.groups.orEmpty().first { it.forceSafeSearch && it.members.any { m -> m.equals(mac, ignoreCase = true) } }.name
                                                onFeedback(loc("Group $grpName enforces SafeSearch; remove Bypass SafeSearch.", "$grpName grubu SafeSearch zorunlu kılıyor; SafeSearch Muaf seçilemez.", "分组 $grpName 强制启用安全搜索，不能选择跳过安全搜索。"), true)
                                            } else {
                                                val entry = NetworkPolicyManager.buildDnsClientFilterPolicy(
                                                    mac = mac,
                                                    bypassAdBlock = cpBypassAdBlock,
                                                    forceAdBlock = cpForceAdBlock,
                                                    forceSafeSearch = cpForceSafeSearch,
                                                    bypassSafeSearch = cpBypassSafeSearch,
                                                    selectedExtraCategories = cpExtraCats,
                                                    existingPolicy = existingPolicy,
                                                    selectedDisabledCategories = cpDisabledCats,
                                                )
                                                onSaveClientDnsFilter(mac, entry)
                                                applyClientPolicyDraft(NetworkPolicyManager.DnsClientPolicyEditorDraft())
                                            }
                                        },
                                        enabled = !isApplying,
                                        shapes = ButtonDefaults.shapes(),
                                    ) {
                                        Text(
                                            if (existingPolicy != null) loc("Update", "Güncelle", "更新")
                                            else loc("Save exception", "İstisna kaydet", "保存例外"),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                            TextButton(
                                onClick = { showAdvancedLocal = !showAdvancedLocal },
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(
                                    if (showAdvancedLocal) loc("Hide custom lists & *.lan records", "Özel listeler & *.lan kayıtlarını gizle", "隐藏自定义列表和 *.lan 记录")
                                    else loc("Custom lists & *.lan records", "Özel listeler & *.lan kayıtları", "自定义列表和 *.lan 记录"),
                                )
                            }
                            ExpressiveExpandable(visible = showAdvancedLocal, verticalSpacing = 12.dp) {
                                OutlinedTextField(
                                    value = customBlockText,
                                    onValueChange = { customBlockText = it.take(4096) },
                                    label = { Text(loc("Custom blocked domains (line/comma separated)", "Özel engellenen alan adları (satır/virgülle)", "自定义拦截域名（按行或逗号分隔）")) },
                                    minLines = 2,
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = customAllowText,
                                    onValueChange = { customAllowText = it.take(4096) },
                                    label = { Text(loc("Allowed exceptions (allowlist)", "İzin verilen istisnalar (allowlist)", "允许的例外（白名单）")) },
                                    minLines = 1,
                                    maxLines = 3,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(loc("Auto-resolve router.lan", "router.lan otomatik çözümle", "自动解析 router.lan"), style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            loc(
                                                "Resolves the hotspot gateway as router.lan for local devices.",
                                                "Hotspot geçidini router.lan olarak yerel cihazlara çözer.",
                                                "为本地设备将热点网关解析为 router.lan。",
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    ExpressiveSwitch(checked = autoRouterLan, onCheckedChange = { autoRouterLan = it }, enabled = !isApplying)
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        val dhcpLanCount = status?.dnsFilterDhcpLanCount ?: 0
                                        Text(
                                            if (dhcpLanCount > 0) loc("Auto-resolve DHCP hostnames (*.lan) · $dhcpLanCount", "DHCP cihaz adlarını otomatik çöz (*.lan) · $dhcpLanCount", "自动解析 DHCP 主机名（*.lan）· $dhcpLanCount")
                                            else loc("Auto-resolve DHCP hostnames (*.lan)", "DHCP cihaz adlarını otomatik çöz (*.lan)", "自动解析 DHCP 主机名（*.lan）"),
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        Text(
                                            loc(
                                                "Maps each DHCP lease hostname to <name>.lan automatically.",
                                                "Her DHCP kirasının cihaz adını otomatik <ad>.lan olarak çözer.",
                                                "自动将每个 DHCP 租约主机名映射为 <名称>.lan。",
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    ExpressiveSwitch(checked = autoDhcpLan, onCheckedChange = { autoDhcpLan = it }, enabled = !isApplying)
                                }
                                if (localRecords.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                                        localRecords.forEachIndexed { idx, rec ->
                                            SegmentedListItem(
                                                shapes = ListItemDefaults.segmentedShapes(index = idx, count = localRecords.size),
                                                colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                                trailingContent = {
                                                    IconButton(
                                                        onClick = { localRecords = localRecords.filterIndexed { i, _ -> i != idx } },
                                                        enabled = !isApplying,
                                                        shapes = IconButtonDefaults.shapes(),
                                                    ) {
                                                        Icon(Icons.Outlined.Close, contentDescription = loc("Delete record", "Kaydı sil", "删除记录"), tint = MaterialTheme.colorScheme.error)
                                                    }
                                                },
                                            ) {
                                                Text("${rec.domain} → ${rec.ipv4}", style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = newLocalDomain,
                                            onValueChange = { newLocalDomain = it.trim().lowercase().take(64) },
                                            label = { Text(loc("Domain (e.g. nas.lan)", "Alan (ör. nas.lan)", "域名（例如 nas.lan）")) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1.1f),
                                        )
                                        OutlinedTextField(
                                            value = newLocalIp,
                                            onValueChange = { newLocalIp = it.filter { ch -> ch.isDigit() || ch == '.' }.take(15) },
                                            label = { Text("IPv4") },
                                            singleLine = true,
                                            modifier = Modifier.weight(0.9f),
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            val d = newLocalDomain.trim().lowercase()
                                            val ip = newLocalIp.trim()
                                            if (NetworkPolicyManager.isValidDomain(d) && NetworkPolicyManager.isValidDnsIpv4(ip)) {
                                                localRecords = (localRecords.filterNot { it.domain == d } + NetworkPolicyManager.LocalDnsRecord(d, ip))
                                                newLocalDomain = ""
                                                newLocalIp = ""
                                            } else {
                                                onFeedback(loc("Enter a valid domain and IPv4 address.", "Geçerli alan adı ve IPv4 gir.", "请输入有效的域名和 IPv4 地址。"), true)
                                            }
                                        },
                                        enabled = !isApplying && newLocalDomain.isNotBlank() && newLocalIp.isNotBlank(),
                                        modifier = Modifier.fillMaxWidth(),
                                        shapes = ButtonDefaults.shapes(),
                                    ) { Text(loc("Add local record", "Yerel kayıt ekle", "添加本地记录")) }
                                }
                            }
                            UnsavedChangesBanner(visible = isDirty, onDiscard = ::discardDnsDraft)
                            FilledTonalButton(
                                onClick = { onSave(buildUpdatedDnsPolicy()) },
                                enabled = !isApplying && validUpstream,
                                modifier = Modifier.fillMaxWidth(),
                                shapes = ButtonDefaults.shapes(),
                            ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "保存中…") else loc("Apply AdBlock settings", "AdBlock ayarlarını uygula", "应用 AdBlock 设置")) }

                            if (savedMode == HotspotDnsMode.ADBLOCK || status?.dnsFilterActive == true) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(loc("DNS query log", "DNS sorgu günlüğü", "DNS 查询日志"), style = MaterialTheme.typography.titleSmallEmphasized)
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (showLog) {
                                            TextButton(
                                                onClick = { showLog = false },
                                                shapes = ButtonDefaults.shapes(),
                                            ) { Text(loc("Hide", "Gizle", "隐藏")) }
                                            TextButton(
                                                onClick = {
                                                    scope.launch {
                                                        val res = DnsQueryManager.clear()
                                                        onFeedback(res.message, !res.success)
                                                        querySnapshot = DnsQueryManager.fetch()
                                                    }
                                                },
                                                shapes = ButtonDefaults.shapes(),
                                            ) { Text(loc("Clear", "Temizle", "清除")) }
                                        }
                                        IconButton(
                                            onClick = {
                                                showLog = true
                                                scope.launch {
                                                    isLoadingLog = true
                                                    querySnapshot = DnsQueryManager.fetch()
                                                    isLoadingLog = false
                                                }
                                            },
                                            enabled = !isLoadingLog,
                                            shapes = IconButtonDefaults.shapes(),
                                        ) {
                                            if (isLoadingLog) {
                                                LoadingIndicator(Modifier.size(20.dp))
                                            } else {
                                                Icon(Icons.Outlined.Refresh, contentDescription = loc("Refresh DNS log", "DNS günlüğünü yenile", "刷新 DNS 日志"))
                                            }
                                        }
                                    }
                                }
                                if (showLog) {
                                    val qs = querySnapshot
                                    if (qs == null) {
                                        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                            LoadingIndicator()
                                        }
                                    } else if (!qs.ok) {
                                        Text(qs.error ?: loc("Unable to read", "Okunamadı", "无法读取"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    } else {
                                        val shownCount = minOf(30, qs.entries.size)
                                        Text(
                                            loc(
                                                "Total: ${qs.totalQueries} · Blocked: ${qs.blockedQueries} · SafeSearch: ${qs.rewrittenQueries} · Local: ${qs.localQueries} · Cached: ${qs.cachedQueries}" +
                                                    if (qs.entries.size > 30) " · Showing $shownCount/${qs.entries.size}" else "",
                                                "Toplam: ${qs.totalQueries} · Engellenen: ${qs.blockedQueries} · SafeSearch: ${qs.rewrittenQueries} · Yerel: ${qs.localQueries} · Önbellek: ${qs.cachedQueries}" +
                                                    if (qs.entries.size > 30) " · Gösterilen $shownCount/${qs.entries.size}" else "",
                                                "总计：${qs.totalQueries} · 已拦截：${qs.blockedQueries} · 安全搜索：${qs.rewrittenQueries} · 本地：${qs.localQueries} · 缓存：${qs.cachedQueries}" +
                                                    if (qs.entries.size > 30) " · 显示 $shownCount/${qs.entries.size}" else "",
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (qs.entries.isEmpty()) {
                                            Text(loc("No DNS queries recorded yet.", "Henüz kaydedilen DNS sorgusu yok.", "暂无 DNS 查询记录。"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        } else {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                qs.entries.take(30).forEach { entry ->
                                                    val clientLabel = deviceNames[entry.clientMac] ?: entry.clientIp
                                                    val actionColor = when (entry.action) {
                                                        "blocked" -> MaterialTheme.colorScheme.error
                                                        "rewritten" -> MaterialTheme.colorScheme.primary
                                                        "local" -> MaterialTheme.colorScheme.tertiary
                                                        "cached" -> MaterialTheme.colorScheme.secondary
                                                        else -> MaterialTheme.colorScheme.primary
                                                    }
                                                    val cleanDomain = entry.domain.trim().trimEnd('.').lowercase()
                                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Column(Modifier.weight(1f)) {
                                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                                Text(
                                                                    entry.action.uppercase(),
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = actionColor,
                                                                )
                                                                Text(
                                                                    "${entry.domain} (${entry.qtype})",
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                )
                                                            }
                                                            Text(
                                                                "$clientLabel · ${entry.latencyMs}ms",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                            )
                                                        }
                                                        if (entry.action != "local" && NetworkPolicyManager.isValidDomain(cleanDomain)) {
                                                            val isBlockedEntry = entry.action == "blocked"
                                                            TextButton(
                                                                onClick = {
                                                                    showAdvancedLocal = true
                                                                    if (isBlockedEntry) {
                                                                        if (cleanDomain in parsedBlockList) {
                                                                            customBlockText = (parsedBlockList - cleanDomain).joinToString("\n")
                                                                        }
                                                                        if (cleanDomain !in parsedAllowList) {
                                                                            customAllowText = (parsedAllowList + cleanDomain).joinToString("\n")
                                                                        }
                                                                        onFeedback(
                                                                            loc(
                                                                                "Added $cleanDomain to allowlist draft. Tap Apply AdBlock settings to save.",
                                                                                "$cleanDomain izin listesi taslağına eklendi. Kaydetmek için AdBlock ayarlarını uygula'ya dokun.",
                                                                                "已将 $cleanDomain 添加到白名单草稿。点击“应用 AdBlock 设置”以保存。",
                                                                            ),
                                                                            false,
                                                                        )
                                                                    } else {
                                                                        if (cleanDomain in parsedAllowList) {
                                                                            customAllowText = (parsedAllowList - cleanDomain).joinToString("\n")
                                                                        }
                                                                        if (cleanDomain !in parsedBlockList) {
                                                                            customBlockText = (parsedBlockList + cleanDomain).joinToString("\n")
                                                                        }
                                                                        onFeedback(
                                                                            loc(
                                                                                "Added $cleanDomain to blocklist draft. Tap Apply AdBlock settings to save.",
                                                                                "$cleanDomain engelleme taslağına eklendi. Kaydetmek için AdBlock ayarlarını uygula'ya dokun.",
                                                                                "已将 $cleanDomain 添加到拦截草稿。点击“应用 AdBlock 设置”以保存。",
                                                                            ),
                                                                            false,
                                                                        )
                                                                    }
                                                                },
                                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                                shapes = ButtonDefaults.shapes(),
                                                            ) {
                                                                Text(
                                                                    if (isBlockedEntry) loc("Allow", "İzin ver", "允许") else loc("Block", "Engelle", "拦截"),
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = if (isBlockedEntry) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    pendingDeleteBlocklist?.let { bl ->
        AlertDialog(
            onDismissRequest = { pendingDeleteBlocklist = null },
            title = { Text(loc("Delete blocklist?", "Blok listesi silinsin mi?", "删除拦截列表？")) },
            text = {
                Text(
                    loc(
                        "Remove \"${bl.name.ifBlank { bl.id }}\"? Apply AdBlock settings afterward to save.",
                        "\"${bl.name.ifBlank { bl.id }}\" kaldırılsın mı? Kaydetmek için sonrasında AdBlock ayarlarını uygula.",
                        "要移除“${bl.name.ifBlank { bl.id }}”吗？之后请应用 AdBlock 设置以保存。",
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteBlocklist = null }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        blocklists = blocklists.filterNot { it.id == bl.id }
                        pendingDeleteBlocklist = null
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Delete", "Sil", "删除"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun FirewallPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    clients: List<HotspotClient> = emptyList(),
    deviceNames: Map<String, String> = emptyMap(),
    webPanelPort: Int = CoreWebPanelManager.DEFAULT_PORT,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.FirewallPolicy) -> Unit,
    onUndoFeedback: (String, () -> Unit) -> Unit = { _, _ -> },
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val fw = networkState?.firewall ?: NetworkPolicyManager.FirewallPolicy()
    val status = networkState?.status
    var isolation by rememberSaveable(fw.clientIsolation) { mutableStateOf(fw.clientIsolation) }
    var blockRouter by rememberSaveable(fw.blockRouterAccess) { mutableStateOf(fw.blockRouterAccess) }
    var blockIpv6 by rememberSaveable(fw.blockIpv6) { mutableStateOf(fw.blockIpv6) }
    var allowWeb by rememberSaveable(fw.allowWebPanel) { mutableStateOf(fw.allowWebPanel) }
    var allowlistMode by rememberSaveable(fw.allowlistMode) { mutableStateOf(fw.allowlistMode) }
    var synFlood by rememberSaveable(fw.synFloodProtection) { mutableStateOf(fw.synFloodProtection) }
    var synRateText by rememberSaveable(fw.synRatePerSec) { mutableStateOf(fw.synRatePerSec.toString()) }
    var synBurstText by rememberSaveable(fw.synBurst) { mutableStateOf(fw.synBurst.toString()) }
    var portsText by rememberSaveable(fw.blockedPorts) { mutableStateOf(fw.blockedPorts.joinToString(", ")) }
    var rules by remember(fw.rules) { mutableStateOf(fw.rules) }
    val parsedPorts = NetworkPolicyManager.parsePorts(portsText)
    val parsedSynRate = synRateText.toIntOrNull()?.takeIf { it in 5..500 }
    val parsedSynBurst = synBurstText.toIntOrNull()?.takeIf { it in 10..1000 }
    val hasUnsavedChanges = isolation != fw.clientIsolation ||
        blockRouter != fw.blockRouterAccess ||
        blockIpv6 != fw.blockIpv6 ||
        allowWeb != fw.allowWebPanel ||
        allowlistMode != fw.allowlistMode ||
        synFlood != fw.synFloodProtection ||
        synRateText.trim() != fw.synRatePerSec.toString() ||
        synBurstText.trim() != fw.synBurst.toString() ||
        (parsedPorts ?: emptyList()) != fw.blockedPorts ||
        (parsedPorts == null && portsText.isNotBlank()) ||
        rules != fw.rules
    LaunchedEffect(hasUnsavedChanges) { onDirtyChange(hasUnsavedChanges) }

    fun discardFirewallDraft() {
        isolation = fw.clientIsolation
        blockRouter = fw.blockRouterAccess
        blockIpv6 = fw.blockIpv6
        allowWeb = fw.allowWebPanel
        allowlistMode = fw.allowlistMode
        synFlood = fw.synFloodProtection
        synRateText = fw.synRatePerSec.toString()
        synBurstText = fw.synBurst.toString()
        portsText = fw.blockedPorts.joinToString(", ")
        rules = fw.rules
    }

    var showAddRule by rememberSaveable { mutableStateOf(false) }
    var ruleName by rememberSaveable { mutableStateOf("") }
    var ruleMac by rememberSaveable { mutableStateOf("") }
    var ruleAction by rememberSaveable { mutableStateOf(NetworkPolicyManager.FirewallAction.DROP) }
    var ruleProto by rememberSaveable { mutableStateOf(NetworkPolicyManager.FirewallProtocol.TCP) }
    var ruleDest by rememberSaveable { mutableStateOf("") }
    var rulePort by rememberSaveable { mutableStateOf("") }
    val destValid = ruleDest.isBlank() || NetworkPolicyManager.isValidFirewallDest(ruleDest)
    val portAllowed = ruleProto == NetworkPolicyManager.FirewallProtocol.TCP ||
        ruleProto == NetworkPolicyManager.FirewallProtocol.UDP ||
        ruleProto == NetworkPolicyManager.FirewallProtocol.BOTH
    val portValid = rulePort.isBlank() || (portAllowed && NetworkPolicyManager.isValidFirewallPortSpec(rulePort))
    val ruleHasSelector = ruleMac.isNotBlank() || ruleDest.isNotBlank() || rulePort.isNotBlank() || ruleProto != NetworkPolicyManager.FirewallProtocol.ANY

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Client isolation (L3)", "İstemci izolasyonu (L3)", "客户端隔离 (L3)"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "Blocks connected devices from reaching each other at the routing layer. Enable the Android hotspot setting too for full L2 isolation.",
                            "Bağlı cihazların birbirine erişmesini yönlendirme katmanında engeller. Tam L2 izolasyonu için Android hotspot ayarını da aç.",
                            "在路由层阻止已连接的设备互相访问。如需完整的 L2 隔离，还需启用 Android 热点设置。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = isolation, onCheckedChange = { isolation = it }, enabled = !isApplying)
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Restrict local access to phone", "Telefona yerel erişimi kısıtla", "限制对手机的本地访问"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "Closes connections to the phone except DHCP, DNS, and ICMP.",
                            "DHCP, DNS ve ICMP dışında telefona açılan bağlantıları kapatır.",
                            "关闭除 DHCP、DNS 和 ICMP 之外发往手机的连接。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = blockRouter, onCheckedChange = { blockRouter = it }, enabled = !isApplying)
            }
            ExpressiveExpandable(visible = blockRouter, verticalSpacing = 0.dp) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(loc("Allow Web Admin Panel", "Web yönetim paneline izin ver", "允许访问 Web 管理面板"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    ExpressiveSwitch(checked = allowWeb, onCheckedChange = { allowWeb = it }, enabled = !isApplying)
                }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Block hotspot IPv6 traffic", "Hotspot IPv6 trafiğini engelle", "拦截热点 IPv6 流量"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "Prevents clients from bypassing quotas, speed limits, or blocks over IPv6.",
                            "İstemcilerin IPv6 üzerinden kota, hız sınırı veya erişim engelini aşmasını önler.",
                            "防止客户端通过 IPv6 绕过配额、限速或拦截。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = blockIpv6, onCheckedChange = { blockIpv6 = it }, enabled = !isApplying)
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("SYN flood / rate-limit protection", "SYN flood / rate-limit koruması", "SYN flood / 限速保护"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "Limits excessive new TCP connection requests in the PR_SYN_FLOOD chain.",
                            "Aşırı yeni TCP bağlantı isteklerini PR_SYN_FLOOD zincirinde sınırlar.",
                            "在 PR_SYN_FLOOD 链中限制过多的新 TCP 连接请求。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = synFlood, onCheckedChange = { synFlood = it }, enabled = !isApplying)
            }
            ExpressiveExpandable(visible = synFlood, verticalSpacing = 0.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = synRateText,
                        onValueChange = { synRateText = it.filter(Char::isDigit).take(3) },
                        label = { Text(loc("Rate (pkt/s)", "Hız (paket/sn)", "速率（包/秒）")) },
                        singleLine = true,
                        isError = parsedSynRate == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = synBurstText,
                        onValueChange = { synBurstText = it.filter(Char::isDigit).take(4) },
                        label = { Text(loc("Burst (10–1000)", "Burst (10–1000)", "突发（10–1000）")) },
                        singleLine = true,
                        isError = parsedSynBurst == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Allowlist mode (only allow listed rules)", "Allowlist modu (yalnızca izin verilenlere çık)", "白名单模式（仅允许列表中的规则）"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "When enabled, all traffic except DNS (53) is blocked; only the \"Allow\" rules below pass. IPv6 is disabled to prevent bypassing.",
                            "Açıldığında DNS (53) dışındaki tüm trafik engellenir; yalnızca aşağıdaki \"İzin ver\" kuralları geçer. IPv6 atlamayı önlemek için kapatılır.",
                            "启用后，除 DNS (53) 外的所有流量都会被拦截；仅下方“允许”规则放行。IPv6 会被停用以防止绕过。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (allowlistMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = allowlistMode, onCheckedChange = { allowlistMode = it }, enabled = !isApplying)
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OutlinedTextField(
                value = portsText,
                onValueChange = { portsText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == ' ' }.take(80) },
                label = { Text(loc("Blocked destination ports (e.g. 22, 23, 445)", "Engellenen hedef portlar (ör. 22, 23, 445)", "拦截的目标端口（例如 22、23、445）")) },
                singleLine = true,
                isError = parsedPorts == null,
                modifier = Modifier.fillMaxWidth(),
            )
            val portPresets = listOf(22 to "SSH (22)", 23 to "Telnet (23)", 445 to "SMB (445)")
            ConnectedMultiChoiceButtonGroup(
                options = portPresets,
                selected = portPresets.filter { it.first in parsedPorts.orEmpty() }.toSet(),
                label = { it.second },
                onToggle = { (port, _) ->
                    val current = parsedPorts.orEmpty()
                    val next = if (port in current) current - port else (current + port).distinct().sorted()
                    portsText = next.joinToString(", ")
                },
            )
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    loc("Custom rules (IP / CIDR / Port / Device)", "Özel kurallar (IP / CIDR / Port / Cihaz)", "自定义规则（IP / CIDR / 端口 / 设备）"),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showAddRule = !showAddRule }, shapes = ButtonDefaults.shapes()) {
                    Text(if (showAddRule) loc("Hide", "Gizle", "隐藏") else loc("+ Add rule", "+ Kural ekle", "+ 添加规则"))
                }
            }
            if (rules.isEmpty()) {
                Text(
                    loc("No custom firewall rules yet.", "Henüz özel güvenlik duvarı kuralı yok.", "暂无自定义防火墙规则。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                rules.forEachIndexed { idx, r ->
                    val targetLabel = buildString {
                        if (r.mac.isNotBlank()) {
                            append(deviceNames[r.mac.lowercase()] ?: r.mac)
                            append(" → ")
                        } else {
                            append(loc("All → ", "Tümü → ", "全部 → "))
                        }
                        append(r.dest.ifBlank { loc("any IP", "herhangi IP", "任意 IP") })
                        if (r.protocol != NetworkPolicyManager.FirewallProtocol.ANY) {
                            append(" · ${r.protocol.label}")
                        }
                        if (r.port.isNotBlank()) {
                            append(":${r.port}")
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                (r.name.ifBlank { r.action.label }) + " · " + r.action.label,
                                style = MaterialTheme.typography.bodyMediumEmphasized,
                                color = if (r.action == NetworkPolicyManager.FirewallAction.ACCEPT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            )
                            Text(
                                targetLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ExpressiveSwitch(
                            checked = r.enabled,
                            onCheckedChange = { checked ->
                                rules = rules.toMutableList().also { it[idx] = r.copy(enabled = checked) }
                            },
                            enabled = !isApplying,
                        )
                        TextButton(
                            onClick = {
                                val removed = rules[idx]
                                val removeAt = idx
                                rules = rules.toMutableList().also { it.removeAt(idx) }
                                onUndoFeedback(loc("Firewall rule removed.", "Güvenlik duvarı kuralı silindi.", "防火墙规则已删除。")) {
                                    rules = rules.toMutableList().also { it.add(removeAt.coerceAtMost(it.size), removed) }
                                }
                            },
                            enabled = !isApplying,
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(loc("Delete", "Sil", "删除"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            ExpressiveExpandable(visible = showAddRule, verticalSpacing = 0.dp) {
                Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ruleName,
                        onValueChange = { ruleName = it.take(40) },
                        label = { Text(loc("Rule name (optional)", "Kural adı (opsiyonel)", "规则名称（可选）")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(loc("Action", "Eylem", "动作"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ConnectedChoiceButtonGroup(
                        options = NetworkPolicyManager.FirewallAction.entries,
                        selected = ruleAction,
                        label = { it.label },
                        enabled = { !isApplying },
                        onSelect = { ruleAction = it },
                    )
                    Text(loc("Protocol", "Protokol", "协议"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ConnectedChoiceButtonGroup(
                        options = NetworkPolicyManager.FirewallProtocol.entries,
                        selected = ruleProto,
                        label = { it.label },
                        onSelect = { proto ->
                            ruleProto = proto
                            if (proto == NetworkPolicyManager.FirewallProtocol.ANY || proto == NetworkPolicyManager.FirewallProtocol.ICMP) {
                                rulePort = ""
                            }
                        },
                        scrollable = true,
                    )
                    val deviceOptions = remember(clients, deviceNames, ruleMac) {
                        buildDevicePickerOptions(
                            clients = clients,
                            deviceNames = deviceNames,
                            extraMacs = listOfNotNull(ruleMac.takeIf { it.isNotBlank() }),
                        )
                    }
                    ExpressiveDeviceSinglePicker(
                        title = loc("Device selection", "Cihaz seçimi", "设备选择"),
                        options = deviceOptions,
                        selectedId = ruleMac,
                        enabled = !isApplying,
                        allOptionLabel = loc("All devices", "Tüm cihazlar", "所有设备"),
                        onSelect = { ruleMac = it.id },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ruleDest,
                            onValueChange = { ruleDest = it.trim().take(45) },
                            label = { Text(loc("Destination IP / CIDR (v4/v6)", "Hedef IP / CIDR (v4/v6)", "目标 IP / CIDR (v4/v6)")) },
                            placeholder = { Text("1.2.3.4 / 2001:db8::/48") },
                            singleLine = true,
                            isError = !destValid,
                            modifier = Modifier.weight(1.4f),
                        )
                        OutlinedTextField(
                            value = rulePort,
                            onValueChange = { rulePort = it.replace('-', ':').filter { ch -> ch.isDigit() || ch == ':' }.take(11) },
                            label = { Text(loc("Port / Range", "Port / Aralık", "端口 / 范围")) },
                            placeholder = { Text("443 / 8000:8080") },
                            supportingText = if (!portValid) {
                                { Text(loc("e.g. 443 or 8000:8080", "Ör. 443 veya 8000:8080", "例如 443 或 8000:8080")) }
                            } else null,
                            singleLine = true,
                            enabled = portAllowed,
                            isError = !portValid,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            rules = rules + NetworkPolicyManager.FirewallRule(
                                enabled = true,
                                name = ruleName.trim(),
                                mac = ruleMac.lowercase().trim(),
                                action = ruleAction,
                                protocol = ruleProto,
                                dest = ruleDest.trim(),
                                port = if (portAllowed) rulePort.trim() else "",
                            )
                            ruleName = ""
                            ruleDest = ""
                            rulePort = ""
                            showAddRule = false
                        },
                        enabled = !isApplying && destValid && portValid && ruleHasSelector,
                        modifier = Modifier.fillMaxWidth(),
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(loc("Add to list (save below)", "Listeye ekle (aşağıdan kaydet)", "添加到列表（在下方保存）")) }
                }
            }
            if (status != null && (status.isolationApplied || status.routerGuardApplied || status.ipv6BlockedApplied || status.blockedPortsCount > 0 || status.synFloodApplied || status.allowlistApplied || status.firewallRulesApplied > 0)) {
                val parts = buildList {
                    if (status.isolationApplied) add(loc("Isolation on", "İzolasyon açık", "隔离已开启"))
                    if (status.routerGuardApplied) add(loc("Phone guard on", "Telefon koruması açık", "手机防护已开启"))
                    if (status.ipv6BlockedApplied) add(loc("IPv6 blocked", "IPv6 engelli", "IPv6 已拦截"))
                    if (status.synFloodApplied) add(loc("SYN protection", "SYN koruması", "SYN 防护"))
                    if (status.allowlistApplied) add("Allowlist")
                    if (status.blockedPortsCount > 0) add(loc("${status.blockedPortsCount} ports blocked", "${status.blockedPortsCount} port engelli", "已拦截 ${status.blockedPortsCount} 个端口"))
                    if (status.firewallRulesApplied > 0) add(loc("${status.firewallRulesApplied} custom rules", "${status.firewallRulesApplied} özel kural", "${status.firewallRulesApplied} 条自定义规则"))
                }
                Text(
                    loc("Status: ${parts.joinToString(" · ")}", "Durum: ${parts.joinToString(" · ")}", "状态：${parts.joinToString(" · ")}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            var pendingFirewallConfirm by remember { mutableStateOf<Pair<NetworkPolicyManager.FirewallPolicy, String>?>(null) }
            UnsavedChangesBanner(visible = hasUnsavedChanges, onDiscard = ::discardFirewallDraft)
            FilledTonalButton(
                onClick = {
                    val candidate = fw.copy(
                        clientIsolation = isolation,
                        blockRouterAccess = blockRouter,
                        blockIpv6 = blockIpv6,
                        allowWebPanel = allowWeb,
                        blockedPorts = parsedPorts.orEmpty(),
                        allowlistMode = allowlistMode,
                        synFloodProtection = synFlood,
                        synRatePerSec = parsedSynRate ?: NetworkPolicyManager.DEFAULT_SYN_RATE,
                        synBurst = parsedSynBurst ?: NetworkPolicyManager.DEFAULT_SYN_BURST,
                        rules = rules,
                    )
                    val warnings = buildList {
                        if (allowlistMode && rules.none { it.enabled && it.action == NetworkPolicyManager.FirewallAction.ACCEPT }) {
                            add(
                                loc(
                                    "Allowlist mode is enabled with 0 active Allow rules — all internet traffic except DNS (53) will be blocked for every connected device.",
                                    "Hiç aktif İzin ver kuralı yokken Allowlist modu açılıyor — bağlı tüm cihazların DNS (53) dışındaki internet trafiği tamamen kesilecek.",
                                    "白名单模式已启用但没有有效的允许规则 — 所有已连接设备除 DNS (53) 外的互联网流量都将被完全拦截。",
                                ),
                            )
                        }
                        if (blockRouter && !allowWeb) {
                            add(
                                loc(
                                    "Web Admin Panel access from hotspot LAN will be blocked.",
                                    "Hotspot yerel ağından Web Yönetim Paneli erişimi kapatılacak.",
                                    "来自热点局域网的 Web 管理面板访问将被阻止。",
                                ),
                            )
                        }
                        if (NetworkPolicyManager.portSpecMatchesPort(parsedPorts.orEmpty(), webPanelPort)) {
                            add(
                                loc(
                                    "Blocked destination ports include the Web Admin Panel port ($webPanelPort).",
                                    "Engellenen hedef portlar Web Yönetim Paneli portunu ($webPanelPort) içeriyor.",
                                    "被拦截的目标端口包含 Web 管理面板端口（$webPanelPort）。",
                                ),
                            )
                        }
                    }
                    if (warnings.isNotEmpty()) {
                        pendingFirewallConfirm = candidate to warnings.joinToString("\n\n")
                    } else {
                        onSave(candidate)
                    }
                },
                enabled = !isApplying && parsedPorts != null && (!synFlood || (parsedSynRate != null && parsedSynBurst != null)),
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "保存中…") else loc("Save firewall", "Güvenlik duvarını kaydet", "保存防火墙")) }
            pendingFirewallConfirm?.let { (candidate, warningText) ->
                AlertDialog(
                    onDismissRequest = { pendingFirewallConfirm = null },
                    title = { Text(loc("Apply restrictive firewall rules?", "Kısıtlayıcı güvenlik duvarı uygulansın mı?", "确定应用严格的防火墙规则？")) },
                    text = { Text(warningText) },
                    confirmButton = {
                        Button(
                            onClick = {
                                pendingFirewallConfirm = null
                                onSave(candidate)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(loc("Apply anyway", "Yine de uygula", "仍然应用")) }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingFirewallConfirm = null }, shapes = ButtonDefaults.shapes()) {
                            Text(loc("Cancel", "Vazgeç", "取消"))
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun QosPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    speedUnit: SpeedUnit = SpeedUnit.MBPS,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.QosPolicy) -> Unit,
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val current = networkState?.qos ?: NetworkPolicyManager.QosPolicy()
    val status = networkState?.status
    var enabled by rememberSaveable(current.enabled) { mutableStateOf(current.enabled) }
    var profile by rememberSaveable(current.profile) { mutableStateOf(current.profile) }
    var fairQueue by rememberSaveable(current.fairQueue) { mutableStateOf(current.fairQueue) }
    var shaperMode by rememberSaveable(current.shaperMode) { mutableStateOf(current.shaperMode) }
    var totalDownText by rememberSaveable(current.totalDownMbps) {
        mutableStateOf(formatSpeedLimitInput(current.totalDownMbps.toInt(), speedUnit))
    }
    var totalUpText by rememberSaveable(current.totalUpMbps) {
        mutableStateOf(formatSpeedLimitInput(current.totalUpMbps.toInt(), speedUnit))
    }
    var minPctText by rememberSaveable(current.minGuaranteePct) { mutableStateOf(current.minGuaranteePct.toString()) }
    var lastQosSpeedUnit by rememberSaveable { mutableStateOf(speedUnit) }
    LaunchedEffect(speedUnit) {
        if (lastQosSpeedUnit != speedUnit) {
            val prev = lastQosSpeedUnit
            lastQosSpeedUnit = speedUnit
            parseSpeedLimitToMbps(totalDownText, prev, 0, 1000)?.let { totalDownText = formatSpeedLimitInput(it, speedUnit) }
            parseSpeedLimitToMbps(totalUpText, prev, 0, 1000)?.let { totalUpText = formatSpeedLimitInput(it, speedUnit) }
        }
    }
    val parsedDownMbps = parseSpeedLimitToMbps(totalDownText, speedUnit, minMbps = 0, maxMbps = 1000)
    val parsedUpMbps = parseSpeedLimitToMbps(totalUpText, speedUnit, minMbps = 0, maxMbps = 1000)
    val parsedMinPct = minPctText.toIntOrNull()?.takeIf { it in 10..100 }
    val speedKeyboardType = if (speedUnit == SpeedUnit.MBS) KeyboardType.Decimal else KeyboardType.Number
    val hasUnsavedChanges = enabled != current.enabled ||
        profile != current.profile ||
        fairQueue != current.fairQueue ||
        shaperMode != current.shaperMode ||
        parsedDownMbps?.toLong() != current.totalDownMbps ||
        parsedUpMbps?.toLong() != current.totalUpMbps ||
        parsedMinPct != current.minGuaranteePct
    LaunchedEffect(hasUnsavedChanges) { onDirtyChange(hasUnsavedChanges) }

    fun discardQosDraft() {
        enabled = current.enabled
        profile = current.profile
        fairQueue = current.fairQueue
        shaperMode = current.shaperMode
        totalDownText = formatSpeedLimitInput(current.totalDownMbps.toInt(), speedUnit)
        totalUpText = formatSpeedLimitInput(current.totalUpMbps.toInt(), speedUnit)
        minPctText = current.minGuaranteePct.toString()
    }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Global QoS prioritization", "Genel QoS önceliklendirme", "全局 QoS 优先级"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "DSCP packet classification and HTB/CAKE shaper ceiling (0 = unlimited).",
                            "DSCP paket sınıflandırma ve HTB/CAKE şekillendirici tavanı (0 = sınırsız).",
                            "DSCP 数据包分类与 HTB/CAKE 流量整形上限（0 = 不限速）。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            ExpressiveDropdownSelector(
                options = NetworkPolicyManager.QosProfile.entries,
                selected = profile,
                label = { it.label },
                labelText = loc("QoS profile", "QoS profili", "QoS 配置"),
                onSelect = { profile = it },
                enabled = !isApplying,
            )
            ExpressiveDropdownSelector(
                options = NetworkPolicyManager.ShaperMode.entries,
                selected = shaperMode,
                label = { it.label },
                labelText = loc("Traffic shaping engine (HTB / CAKE)", "Trafik şekillendirme motoru (HTB / CAKE)", "流量整形引擎 (HTB / CAKE)"),
                onSelect = { shaperMode = it },
                enabled = !isApplying,
            )
            if (status != null) {
                Text(
                    loc(
                        "Kernel support: HTB ${if (status.shaperHtbSupported) "✓" else "—"} · CAKE ${if (status.shaperCakeSupported) "✓" else "—"}",
                        "Çekirdek desteği: HTB ${if (status.shaperHtbSupported) "✓" else "—"} · CAKE ${if (status.shaperCakeSupported) "✓" else "—"}",
                        "内核支持：HTB ${if (status.shaperHtbSupported) "✓" else "—"} · CAKE ${if (status.shaperCakeSupported) "✓" else "—"}",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = totalDownText,
                    onValueChange = { value ->
                        totalDownText = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                        else value.filter(Char::isDigit).take(4)
                    },
                    label = { Text(loc("Shaper ↓ ceiling", "Şekillendirici ↓ tavanı", "整形 ↓ 上限")) },
                    suffix = { Text(speedUnit.label) },
                    singleLine = true,
                    isError = parsedDownMbps == null,
                    keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = totalUpText,
                    onValueChange = { value ->
                        totalUpText = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                        else value.filter(Char::isDigit).take(4)
                    },
                    label = { Text(loc("Shaper ↑ ceiling", "Şekillendirici ↑ tavanı", "整形 ↑ 上限")) },
                    suffix = { Text(speedUnit.label) },
                    singleLine = true,
                    isError = parsedUpMbps == null,
                    keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                    modifier = Modifier.weight(1f),
                )
            }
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
            OutlinedTextField(
                value = minPctText,
                onValueChange = { minPctText = it.filter(Char::isDigit).take(3) },
                label = { Text(loc("HTB minimum rate guarantee", "HTB minimum hız garantisi", "HTB 最低速率保障")) },
                suffix = { Text("%") },
                supportingText = { Text(loc("Range: 10–100%", "Aralık: 10–100%", "范围：10–100%")) },
                singleLine = true,
                isError = parsedMinPct == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .toggleable(
                        value = fairQueue,
                        enabled = !isApplying,
                        role = Role.Checkbox,
                        onValueChange = { fairQueue = it },
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(
                    checked = fairQueue,
                    onCheckedChange = null,
                    enabled = !isApplying,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        loc("fq_codel fair queueing", "fq_codel adil kuyruklama", "fq_codel 公平队列"),
                        style = MaterialTheme.typography.bodyMediumEmphasized,
                    )
                    Text(
                        loc("Reduces bufferbloat and latency spikes.", "Bufferbloat ve ping artışlarını azaltır.", "减少缓冲膨胀和延迟尖峰。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (status != null) {
                val activeLabel = buildString {
                    append(if (status.qosApplied) loc("QoS active", "QoS aktif", "QoS 已启用") else loc("QoS inactive", "QoS pasif", "QoS 已停用"))
                    status.qosProfile?.let { append(" ($it)") }
                    status.shaperBackend?.let { append(loc(" · Engine: ${it.uppercase()}", " · Motor: ${it.uppercase()}", " · 引擎：${it.uppercase()}")) }
                    if (status.shaperActiveClients > 0) append(loc(" (${status.shaperActiveClients} devices)", " (${status.shaperActiveClients} cihaz)", " (${status.shaperActiveClients} 台设备)"))
                    append(" · fq_codel: ")
                    append(if (status.qosFairQueueApplied) loc("on", "açık", "开") else loc("off", "kapalı", "关"))
                    if (status.qosClientsCount > 0) append(loc(" · ${status.qosClientsCount} custom devices", " · ${status.qosClientsCount} özel cihaz", " · ${status.qosClientsCount} 台自定义设备"))
                }
                Text(
                    activeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status.qosApplied || status.shaperBackend == "htb" || status.shaperBackend == "cake") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            UnsavedChangesBanner(visible = hasUnsavedChanges, onDiscard = ::discardQosDraft)
            Button(
                onClick = {
                    onSave(
                        current.copy(
                            enabled = enabled,
                            profile = profile,
                            fairQueue = fairQueue,
                            shaperMode = shaperMode,
                            totalDownMbps = (parsedDownMbps ?: 0).toLong(),
                            totalUpMbps = (parsedUpMbps ?: 0).toLong(),
                            minGuaranteePct = parsedMinPct ?: 40,
                        ),
                    )
                },
                enabled = !isApplying && parsedDownMbps != null && parsedUpMbps != null && parsedMinPct != null,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "保存中…") else loc("Save QoS policy", "QoS politikasını kaydet", "保存 QoS 策略")) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun VpnPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    clients: List<HotspotClient> = emptyList(),
    deviceNames: Map<String, String> = emptyMap(),
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.VpnPolicy) -> Unit,
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val current = networkState?.vpn ?: NetworkPolicyManager.VpnPolicy()
    val status = networkState?.status
    val available = status?.vpnAvailableInterfaces.orEmpty()
    var enabled by rememberSaveable(current.enabled) { mutableStateOf(current.enabled) }
    var iface by rememberSaveable(current.interfaceName) { mutableStateOf(current.interfaceName) }
    var mode by rememberSaveable(current.mode) { mutableStateOf(current.mode) }
    var killSwitch by rememberSaveable(current.killSwitch) { mutableStateOf(current.killSwitch) }
    var vpnClients by remember(current.clients) { mutableStateOf(current.clients) }
    var pendingVpnConfirm by remember { mutableStateOf<Pair<NetworkPolicyManager.VpnPolicy, String>?>(null) }

    val selectedVpnMacs = remember(vpnClients) {
        vpnClients.filter { it.action == NetworkPolicyManager.VpnClientAction.VPN }.map { it.mac.lowercase() }.toSet()
    }
    val knownDevices = remember(clients, deviceNames, status?.dhcpLeases, vpnClients) {
        buildDevicePickerOptions(
            clients = clients,
            deviceNames = deviceNames,
            extraMacs = vpnClients.map { it.mac },
            dhcpLeases = status?.dhcpLeases.orEmpty(),
            includeAllDeviceNames = true,
        )
    }
    val hasUnsavedChanges = enabled != current.enabled ||
        iface.trim() != current.interfaceName ||
        mode != current.mode ||
        killSwitch != current.killSwitch ||
        vpnClients != current.clients
    LaunchedEffect(hasUnsavedChanges) { onDirtyChange(hasUnsavedChanges) }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Hotspot VPN tunnel", "Hotspot VPN tüneli", "热点 VPN 隧道"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "Routes client traffic through the phone's active VPN interface (tun0/wg0).",
                            "Telefondaki aktif VPN arayüzü (tun0/wg0) üzerinden istemci trafiğini yönlendirir.",
                            "通过手机当前启用的 VPN 接口 (tun0/wg0) 路由客户端流量。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            Text(loc("VPN interface", "VPN arayüzü", "VPN 接口"), style = MaterialTheme.typography.labelLarge)
            val ifaceOptions = listOf(
                "" to (if (available.isNotEmpty()) loc("Auto (${available.first()})", "Otomatik (${available.first()})", "自动（${available.first()}）") else loc("Auto", "Otomatik", "自动")),
            ) + (available + listOfNotNull(iface.takeIf(String::isNotBlank))).distinct().map { it to it }
            ConnectedChoiceButtonGroup(
                options = ifaceOptions,
                selected = ifaceOptions.firstOrNull { it.first == iface },
                label = { it.second },
                enabled = { !isApplying },
                onSelect = { (name, _) -> iface = name },
                scrollable = true,
            )
            ExpressiveRadioGroup(
                options = NetworkPolicyManager.VpnMode.entries,
                selected = mode,
                label = { it.label },
                onSelect = { mode = it },
                enabled = { !isApplying },
            )
            ExpressiveExpandable(visible = mode == NetworkPolicyManager.VpnMode.SELECTED, verticalSpacing = 8.dp) {
                if (knownDevices.isNotEmpty()) {
                    ExpressiveDeviceMultiPicker(
                        title = loc("Devices routed via VPN", "VPN üzerinden çıkacak cihazlar", "通过 VPN 路由的设备"),
                        options = knownDevices,
                        selectedIds = selectedVpnMacs,
                        onSelectionChange = { nextMacs ->
                            val normalized = nextMacs.map { it.lowercase() }.toSet()
                            val preservedBypass = vpnClients.filter {
                                it.action == NetworkPolicyManager.VpnClientAction.BYPASS && it.mac.lowercase() !in normalized
                            }
                            val vpnEntries = normalized.sorted().map {
                                NetworkPolicyManager.VpnClientOverride(it, NetworkPolicyManager.VpnClientAction.VPN)
                            }
                            vpnClients = (preservedBypass + vpnEntries).sortedBy { it.mac }
                        },
                        enabled = !isApplying,
                    )
                }
                if (selectedVpnMacs.isEmpty()) {
                    Text(
                        loc(
                            "No devices selected yet — select at least one device above or switch to All hotspot devices.",
                            "Henüz cihaz seçilmedi — yukarıdan en az bir cihaz seçin veya Tüm hotspot cihazları moduna geçin.",
                            "尚未选择任何设备 — 请在上方至少选择一台设备，或切换为所有热点设备。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Kill-Switch", "Kill-Switch", "断网保护（Kill-Switch）"), style = MaterialTheme.typography.bodyMediumEmphasized)
                    Text(
                        loc(
                            "Blocks traffic from leaking over the normal network if the VPN drops.",
                            "VPN bağlantısı koparsa trafiğin normal ağa sızmasını engeller.",
                            "VPN 断开时阻止流量通过普通网络泄漏。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = killSwitch, onCheckedChange = { killSwitch = it }, enabled = !isApplying)
            }
            if (status != null) {
                val label = when {
                    status.vpnApplied -> loc("VPN active: ${status.vpnInterface ?: "?"}", "VPN aktif: ${status.vpnInterface ?: "?"}", "VPN 运行中：${status.vpnInterface ?: "?"}")
                    status.vpnKillSwitchActive -> loc("VPN off · Kill-Switch active (traffic blocked)", "VPN kapalı · Kill-Switch etkin (trafik engelli)", "VPN 已关闭 · Kill-Switch 已启用（流量已拦截）")
                    available.isNotEmpty() -> loc("Inactive · Detected VPN: ${available.joinToString(", ")}", "Pasif · Algılanan VPN: ${available.joinToString(", ")}", "未启用 · 检测到 VPN：${available.joinToString(", ")}")
                    else -> loc("Inactive · No active VPN interface found", "Pasif · Aktif VPN arayüzü bulunamadı", "未启用 · 未找到可用的 VPN 接口")
                }
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        status.vpnApplied -> MaterialTheme.colorScheme.primary
                        status.vpnKillSwitchActive -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            UnsavedChangesBanner(
                visible = hasUnsavedChanges,
                onDiscard = {
                    enabled = current.enabled
                    iface = current.interfaceName
                    mode = current.mode
                    killSwitch = current.killSwitch
                    vpnClients = current.clients
                },
            )
            FilledTonalButton(
                onClick = {
                    val candidate = current.copy(
                        enabled = enabled,
                        interfaceName = iface.trim(),
                        mode = mode,
                        killSwitch = killSwitch,
                        clients = vpnClients,
                    )
                    val targetMissing = available.isEmpty() || (iface.trim().isNotEmpty() && iface.trim() !in available)
                    val warnings = buildList {
                        if (killSwitch && targetMissing) {
                            add(
                                loc(
                                    "Kill-Switch is enabled while no active VPN tunnel interface is detected — hotspot internet traffic will be blocked immediately until a VPN connects.",
                                    "Aktif bir VPN tünel arayüzü yokken Kill-Switch açılıyor — bir VPN bağlanana kadar hotspot internet trafiği anında engellenecek.",
                                    "当前未检测到活跃的 VPN 隧道接口，启用 Kill-Switch 后热点互联网流量将立即被拦截，直到 VPN 连接建立。",
                                ),
                            )
                        }
                        if (enabled && mode == NetworkPolicyManager.VpnMode.SELECTED && selectedVpnMacs.isEmpty()) {
                            add(
                                loc(
                                    "\"Selected devices only\" is enabled with 0 devices selected — no device traffic will be routed over VPN.",
                                    "\"Yalnızca seçili cihazlar\" modunda hiç cihaz seçilmedi — hiçbir cihaz VPN üzerinden yönlendirilmeyecek.",
                                    "已启用“仅所选设备”模式但未选择任何设备 — 不会有任何设备流量经过 VPN。",
                                ),
                            )
                        }
                    }
                    if (warnings.isNotEmpty()) {
                        pendingVpnConfirm = candidate to warnings.joinToString("\n\n")
                    } else {
                        onSave(candidate)
                    }
                },
                enabled = !isApplying,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "保存中…") else loc("Save VPN policy", "VPN politikasını kaydet", "保存 VPN 策略")) }
        }
    }
    pendingVpnConfirm?.let { (candidate, warningText) ->
        AlertDialog(
            onDismissRequest = { pendingVpnConfirm = null },
            title = { Text(loc("Confirm VPN routing policy", "VPN yönlendirme politikasını onayla", "确认 VPN 路由策略")) },
            text = { Text(warningText) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingVpnConfirm = null
                        onSave(candidate)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Save anyway", "Yine de kaydet", "仍然保存")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingVpnConfirm = null }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun WireGuardSection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSaveWireGuard: (NetworkPolicyManager.WireGuardPolicy) -> Unit,
    onGenerateKeypair: suspend () -> Pair<String, String>?,
    onSaveOpenVpn: (NetworkPolicyManager.OpenVpnPolicy, String?) -> Unit,
    onDeleteOpenVpn: () -> Unit = {},
    onCopyText: (String, String) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
    onUndoFeedback: (String, () -> Unit) -> Unit = { _, _ -> },
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val wg = networkState?.wireguard ?: NetworkPolicyManager.WireGuardPolicy()
    val ovpn = networkState?.openvpn ?: NetworkPolicyManager.OpenVpnPolicy()
    val status = networkState?.status
    val scope = rememberCoroutineScope()

    var enabled by rememberSaveable(wg.enabled) { mutableStateOf(wg.enabled) }
    var role by rememberSaveable(wg.role) { mutableStateOf(wg.role) }
    var address by rememberSaveable(wg.address) { mutableStateOf(wg.address.ifBlank { if (wg.role == NetworkPolicyManager.WgRole.SERVER) "10.66.0.1/24" else "" }) }
    var listenPortText by rememberSaveable(wg.listenPort) { mutableStateOf(if (wg.listenPort > 0) wg.listenPort.toString() else "51820") }
    var privateKey by rememberSaveable(wg.privateKey) { mutableStateOf(wg.privateKey) }
    var publicKeyPreview by rememberSaveable(status?.wgPublicKey) { mutableStateOf(status?.wgPublicKey.orEmpty()) }
    var autoRoute by rememberSaveable(wg.autoRouteHotspot) { mutableStateOf(wg.autoRouteHotspot) }
    var peers by remember(wg.peers) { mutableStateOf(wg.peers) }

    val parsedPort = listenPortText.toIntOrNull()?.takeIf { it in 0..65535 } ?: NetworkPolicyManager.DEFAULT_WG_PORT
    val detectedWanIp = remember(status?.wanAvailable) {
        status?.wanAvailable?.firstOrNull { it.hasDefaultRoute && it.ipv4.isNotBlank() }?.ipv4
            ?: status?.wanAvailable?.firstOrNull { it.ipv4.isNotBlank() }?.ipv4
    }
    var confInput by rememberSaveable { mutableStateOf("") }
    var serverEndpoint by rememberSaveable(detectedWanIp) {
        mutableStateOf(if (!detectedWanIp.isNullOrBlank()) "$detectedWanIp:$parsedPort" else "")
    }
    var newPeerName by rememberSaveable { mutableStateOf("") }
    var newPeerIp by rememberSaveable { mutableStateOf("10.66.0.2/32") }
    var generatedClientConf by remember { mutableStateOf<String?>(null) }
    var showClientQr by remember { mutableStateOf<String?>(null) }
    var keygenBusy by remember { mutableStateOf(false) }
    var showRotateKeyDialog by remember { mutableStateOf(false) }
    var showDeleteOvpnDialog by remember { mutableStateOf(false) }

    val hasStoredOvpn = status?.openvpnProfileStored == true || ovpn.profileName.isNotBlank() || ovpn.remote.isNotBlank()
    var ovpnExpanded by remember(hasStoredOvpn, ovpn.enabled) { mutableStateOf(hasStoredOvpn || ovpn.enabled) }
    var ovpnName by remember(ovpn.profileName) { mutableStateOf(ovpn.profileName.ifBlank { "profile.ovpn" }) }
    var ovpnAutoRoute by remember(ovpn.autoRouteHotspot) { mutableStateOf(ovpn.autoRouteHotspot) }
    var ovpnContent by remember { mutableStateOf("") }

    val wgFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val raw = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
        if (raw.isNullOrBlank()) {
            onFeedback(loc("Could not read selected .conf file.", "Seçilen .conf dosyası okunamadı.", "无法读取所选的 .conf 文件。"), true)
        } else {
            confInput = raw
            onFeedback(loc(".conf file loaded into editor.", ".conf dosyası yüklendi.", ".conf 文件已加载。"), false)
        }
    }
    val ovpnFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val raw = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
        if (raw.isNullOrBlank()) {
            onFeedback(loc("Could not read selected .ovpn file.", "Seçilen .ovpn dosyası okunamadı.", "无法读取所选的 .ovpn 文件。"), true)
        } else {
            val displayName = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()
            if (!displayName.isNullOrBlank()) ovpnName = displayName.take(64)
            ovpnContent = raw
            onFeedback(loc(".ovpn file loaded. Tap Save .ovpn profile to apply.", ".ovpn dosyası yüklendi. Uygulamak için .ovpn profilini kaydet'e dokun.", ".ovpn 文件已加载。点击保存 .ovpn 配置以应用。"), false)
        }
    }

    val addrValid = address.split(',').map(String::trim).filter(String::isNotEmpty)
        .let { it.isNotEmpty() && it.all(NetworkPolicyManager::isValidIpCidr) }
    val hasPrivKey = NetworkPolicyManager.isValidWgKey32(privateKey)
    val hasUnsavedChanges = enabled != wg.enabled ||
        role != wg.role ||
        address.trim() != wg.address ||
        parsedPort != wg.listenPort ||
        privateKey.trim() != wg.privateKey ||
        autoRoute != wg.autoRouteHotspot ||
        peers != wg.peers
    LaunchedEffect(hasUnsavedChanges, confInput, ovpnContent) {
        onDirtyChange(hasUnsavedChanges || confInput.isNotBlank() || ovpnContent.isNotBlank())
    }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Built-in WireGuard VPN", "Dahili WireGuard VPN", "内置 WireGuard VPN"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "Manages a Linux kernel WireGuard tunnel (client or server) without any external app.",
                            "Harici uygulama gerektirmeden Linux çekirdek WireGuard tüneli (istemci veya sunucu) yönetir.",
                            "无需外部应用即可管理 Linux 内核 WireGuard 隧道（客户端或服务器）。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    shape = CircleShape,
                    color = if (status?.wgKernelSupported == true) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        if (status?.wgKernelSupported == true) loc("Kernel WG ✓", "Çekirdek WG ✓", "内核 WG ✓") else loc("Kernel WG ✗", "Çekirdek WG ✗", "内核 WG ✗"),
                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status?.wgKernelSupported == true) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                if (status?.wgActive == true) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Text(
                            loc(
                                "${status.wgInterface ?: "wgpr0"} active · ${if (status.wgRole == "server") "Server :${status.wgListenPort}" else "Client"}",
                                "${status.wgInterface ?: "wgpr0"} aktif · ${if (status.wgRole == "server") "Sunucu :${status.wgListenPort}" else "İstemci"}",
                                "${status.wgInterface ?: "wgpr0"} 运行中 · ${if (status.wgRole == "server") "服务器：${status.wgListenPort}" else "客户端"}",
                            ),
                            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Text(
                        if (status?.openvpnBinaryAvailable == true) loc("OpenVPN binary ✓", "OpenVPN binary ✓", "OpenVPN 二进制 ✓") else loc("No OpenVPN binary", "OpenVPN binary yok", "无 OpenVPN 二进制"),
                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ConnectedChoiceButtonGroup(
                options = NetworkPolicyManager.WgRole.entries,
                selected = role,
                label = { it.label },
                enabled = { !isApplying },
                onSelect = {
                    role = it
                    if (it == NetworkPolicyManager.WgRole.SERVER && address.isBlank()) {
                        address = "10.66.0.1/24"
                    }
                },
            )

            if (role == NetworkPolicyManager.WgRole.CLIENT) {
                if (wg.role == NetworkPolicyManager.WgRole.CLIENT && (address.isNotBlank() || peers.isNotEmpty())) {
                    val primaryPeer = peers.firstOrNull()
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                loc("Configured client tunnel", "Kayıtlı istemci tüneli", "已配置的客户端隧道"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (address.isNotBlank()) {
                                Text(
                                    loc("Address: $address", "Tünel adresi: $address", "隧道地址：$address"),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                )
                            }
                            primaryPeer?.endpoint?.takeIf(String::isNotBlank)?.let { ep ->
                                Text(
                                    loc("Endpoint: $ep", "Uç nokta: $ep", "端点：$ep"),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                )
                            }
                            if (publicKeyPreview.isNotBlank()) {
                                Text(
                                    loc("Client public key: ${publicKeyPreview.take(20)}…", "İstemci açık anahtarı: ${publicKeyPreview.take(20)}…", "客户端公钥：${publicKeyPreview.take(20)}…"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = confInput,
                    onValueChange = { confInput = it },
                    label = { Text(loc("Paste WireGuard .conf content", "WireGuard .conf içeriğini yapıştır", "粘贴 WireGuard .conf 内容")) },
                    placeholder = { Text("[Interface]\nPrivateKey = ...\nAddress = 10.66.0.2/24\n\n[Peer]\nPublicKey = ...\nEndpoint = host:51820") },
                    minLines = 3,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { wgFilePicker.launch(arrayOf("*/*")) },
                        enabled = !isApplying,
                        modifier = Modifier.weight(1f),
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(loc("Choose .conf file", ".conf dosyası seç", "选择 .conf 文件"), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    FilledTonalButton(
                        onClick = {
                            NetworkPolicyManager.parseWireGuardConf(confInput).fold(
                                onSuccess = { parsed ->
                                    privateKey = parsed.privateKey
                                    address = parsed.address
                                    listenPortText = parsed.listenPort.toString()
                                    peers = parsed.peers
                                    enabled = true
                                    role = NetworkPolicyManager.WgRole.CLIENT
                                    onSaveWireGuard(parsed.copy(autoRouteHotspot = autoRoute))
                                    confInput = ""
                                },
                                onFailure = { onFeedback(it.message ?: loc("Invalid .conf file.", "Geçersiz .conf dosyası.", "无效的 .conf 文件。"), true) },
                            )
                        },
                        enabled = !isApplying && confInput.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(loc("Import & enable", "İçe aktar & aç", "导入并启用"), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(loc("Auto-route hotspot traffic", "Hotspot trafiğini otomatik yönlendir", "自动路由热点流量"), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            loc(
                                "Routes connected devices over wgpr0 when the tunnel is up.",
                                "Tünel açılınca bağlı cihazları wgpr0 üzerinden çıkarır.",
                                "隧道建立后，已连接设备的流量将经 wgpr0 路由。",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ExpressiveSwitch(checked = autoRoute, onCheckedChange = { autoRoute = it }, enabled = !isApplying)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it.trim() },
                        label = { Text(loc("Tunnel IP/CIDR", "Tünel IP/CIDR", "隧道 IP/CIDR")) },
                        singleLine = true,
                        isError = address.isNotBlank() && !addrValid,
                        modifier = Modifier.weight(1.4f),
                    )
                    OutlinedTextField(
                        value = listenPortText,
                        onValueChange = { listenPortText = it.filter(Char::isDigit).take(5) },
                        label = { Text(loc("UDP Port", "UDP Portu", "UDP 端口")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                val executeGenServerKey: () -> Unit = {
                    if (!keygenBusy) scope.launch {
                        keygenBusy = true
                        val pair = onGenerateKeypair()
                        if (pair != null) {
                            privateKey = pair.first
                            publicKeyPreview = pair.second
                            generatedClientConf = null
                            onFeedback(loc("New X25519 server keypair generated.", "Yeni X25519 sunucu anahtar çifti üretildi.", "已生成新的 X25519 服务器密钥对。"), false)
                        } else {
                            onFeedback(loc("Could not generate keypair (is pocketd running?).", "Anahtar çifti üretilemedi (pocketd çalışıyor mu?).", "无法生成密钥对，请确认 pocketd 是否正在运行。"), true)
                        }
                        keygenBusy = false
                    }
                }
                val requestGenServerKey: () -> Unit = {
                    if (hasPrivKey || publicKeyPreview.isNotBlank() || peers.isNotEmpty()) {
                        showRotateKeyDialog = true
                    } else {
                        executeGenServerKey()
                    }
                }
                ExpressiveButtonGroup {
                    customItem(
                        buttonGroupContent = {
                            val interactionSource = remember { MutableInteractionSource() }
                            FilledTonalButton(
                                onClick = requestGenServerKey,
                                enabled = !isApplying && !keygenBusy,
                                interactionSource = interactionSource,
                                modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                shapes = ButtonDefaults.shapes(),
                            ) { Text(if (keygenBusy) loc("Generating…", "Üretiliyor…", "生成中…") else loc("Generate keypair", "Anahtar çifti üret", "生成密钥对"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                        },
                        menuContent = { state ->
                            DropdownMenuItem(
                                text = { Text(loc("Generate keypair", "Anahtar çifti üret", "生成密钥对")) },
                                enabled = !isApplying && !keygenBusy,
                                onClick = { state.dismiss(); requestGenServerKey() },
                            )
                        },
                    )
                    if (publicKeyPreview.isNotBlank()) {
                        customItem(
                            buttonGroupContent = {
                                val interactionSource = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = { onCopyText("WG Public Key", publicKeyPreview) },
                                    interactionSource = interactionSource,
                                    modifier = Modifier.animateWidth(interactionSource),
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(loc("Copy public key", "Açık anahtarı kopyala", "复制公钥"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                            },
                            menuContent = { state ->
                                DropdownMenuItem(
                                    text = { Text(loc("Copy public key", "Açık anahtarı kopyala", "复制公钥")) },
                                    onClick = { state.dismiss(); onCopyText("WG Public Key", publicKeyPreview) },
                                )
                            },
                        )
                    }
                }
                if (publicKeyPreview.isNotBlank()) {
                    Text(
                        loc("Server public key: $publicKeyPreview", "Sunucu açık anahtarı: $publicKeyPreview", "服务器公钥：$publicKeyPreview"),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val cleanEndpoint = serverEndpoint.trim()
                val endpointHasValidHostPort = cleanEndpoint.isNotEmpty() &&
                    !cleanEndpoint.contains('<') &&
                    !cleanEndpoint.contains('>') &&
                    !cleanEndpoint.any(Char::isWhitespace) &&
                    cleanEndpoint.contains(':') &&
                    cleanEndpoint.substringAfterLast(':').toIntOrNull() in 1..65535 &&
                    cleanEndpoint.substringBeforeLast(':').trim('[', ']').isNotEmpty()
                OutlinedTextField(
                    value = serverEndpoint,
                    onValueChange = { serverEndpoint = it.trim() },
                    label = { Text(loc("Server public endpoint (required for client QR, e.g. vpn.domain.com:51820)", "Sunucu dış adresi (istemci QR için gerekli, ör. vpn.alan.com:51820)", "服务器公网端点（生成客户端二维码必填，如 vpn.domain.com:51820）")) },
                    singleLine = true,
                    isError = cleanEndpoint.isNotEmpty() && !endpointHasValidHostPort,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPeerName,
                        onValueChange = { newPeerName = it.take(32) },
                        label = { Text(loc("New device name", "Yeni cihaz adı", "新设备名称")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = newPeerIp,
                        onValueChange = { newPeerIp = it.trim() },
                        label = { Text(loc("Client IP/CIDR", "İstemci IP/CIDR", "客户端 IP/CIDR")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (!hasPrivKey || publicKeyPreview.isBlank()) {
                            onFeedback(loc("Generate a server keypair first.", "Önce sunucu anahtar çifti üretin.", "请先生成服务器密钥对。"), true)
                            return@OutlinedButton
                        }
                        if (!addrValid) {
                            onFeedback(loc("Enter a valid server tunnel IP/CIDR first.", "Önce geçerli bir sunucu tünel IP/CIDR adresi girin.", "请先输入有效的服务器隧道 IP/CIDR。"), true)
                            return@OutlinedButton
                        }
                        if (!endpointHasValidHostPort) {
                            onFeedback(loc("Enter a valid server endpoint (host:port) before generating client QR/.conf.", "İstemci QR/.conf üretmeden önce geçerli bir sunucu dış adresi (sunucu:port) girin.", "生成客户端二维码/.conf 前请输入有效的服务器端点（主机:端口）。"), true)
                            return@OutlinedButton
                        }
                        if (!NetworkPolicyManager.isValidIpCidr(newPeerIp)) {
                            onFeedback(loc("Enter a valid client IP/CIDR (e.g. 10.66.0.2/32).", "Geçerli bir istemci IP/CIDR gir (ör. 10.66.0.2/32).", "请输入有效的客户端 IP/CIDR（例如 10.66.0.2/32）。"), true)
                            return@OutlinedButton
                        }
                        if (!keygenBusy) scope.launch {
                            keygenBusy = true
                            val pair = onGenerateKeypair()
                            if (pair != null) {
                                val peer = NetworkPolicyManager.WgPeer(
                                    name = newPeerName.trim().ifBlank { loc("Client ${peers.size + 1}", "İstemci ${peers.size + 1}", "客户端 ${peers.size + 1}") },
                                    publicKey = pair.second,
                                    allowedIps = listOf(newPeerIp.trim()),
                                )
                                val updatedPeers = peers + peer
                                peers = updatedPeers
                                generatedClientConf = NetworkPolicyManager.renderWireGuardClientConf(
                                    serverPubKey = publicKeyPreview,
                                    serverEndpoint = cleanEndpoint,
                                    clientPrivKey = pair.first,
                                    clientAddress = newPeerIp.trim(),
                                )
                                newPeerName = ""
                                newPeerIp = "10.66.0.${(updatedPeers.size + 2).coerceAtMost(254)}/32"
                                onSaveWireGuard(
                                    wg.copy(
                                        enabled = enabled,
                                        role = role,
                                        address = address.trim(),
                                        listenPort = parsedPort,
                                        privateKey = privateKey.trim(),
                                        autoRouteHotspot = autoRoute,
                                        peers = updatedPeers,
                                    ),
                                )
                            } else {
                                onFeedback(loc("Could not generate client keypair.", "İstemci anahtar çifti üretilemedi.", "无法生成客户端密钥对。"), true)
                            }
                            keygenBusy = false
                        }
                    },
                    enabled = !isApplying && !keygenBusy,
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("+ Add peer & generate client .conf", "+ Eş ekle ve istemci .conf üret", "+ 添加对等端并生成客户端 .conf")) }

                generatedClientConf?.let { clientConf ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                loc(
                                    "Generated client config (shown once — client private key is not stored on the router)",
                                    "Oluşturulan istemci yapılandırması (yalnızca bir kez gösterilir — istemci özel anahtarı router'da saklanmaz)",
                                    "已生成的客户端配置（仅显示一次 — 路由器不保存客户端私钥）",
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                clientConf,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            )
                            ExpressiveButtonGroup {
                                customItem(
                                    buttonGroupContent = {
                                        val interactionSource = remember { MutableInteractionSource() }
                                        FilledTonalButton(
                                            onClick = { onCopyText("WireGuard Client Config", clientConf) },
                                            interactionSource = interactionSource,
                                            modifier = Modifier.animateWidth(interactionSource),
                                            shapes = ButtonDefaults.shapes(),
                                        ) { Text(loc("Copy", "Kopyala", "复制"), maxLines = 1, softWrap = false) }
                                    },
                                    menuContent = { state ->
                                        DropdownMenuItem(
                                            text = { Text(loc("Copy", "Kopyala", "复制")) },
                                            onClick = { state.dismiss(); onCopyText("WireGuard Client Config", clientConf) },
                                        )
                                    },
                                )
                                customItem(
                                    buttonGroupContent = {
                                        val interactionSource = remember { MutableInteractionSource() }
                                        OutlinedButton(
                                            onClick = { showClientQr = clientConf },
                                            interactionSource = interactionSource,
                                            modifier = Modifier.animateWidth(interactionSource),
                                            shapes = ButtonDefaults.shapes(),
                                        ) { Text(loc("Show QR", "QR Göster", "显示二维码"), maxLines = 1, softWrap = false) }
                                    },
                                    menuContent = { state ->
                                        DropdownMenuItem(
                                            text = { Text(loc("Show QR", "QR Göster", "显示二维码")) },
                                            onClick = { state.dismiss(); showClientQr = clientConf },
                                        )
                                    },
                                )
                                customItem(
                                    buttonGroupContent = {
                                        val interactionSource = remember { MutableInteractionSource() }
                                        TextButton(
                                            onClick = { generatedClientConf = null },
                                            interactionSource = interactionSource,
                                            modifier = Modifier.animateWidth(interactionSource),
                                            shapes = ButtonDefaults.shapes(),
                                        ) { Text(loc("Close", "Kapat", "关闭"), maxLines = 1, softWrap = false) }
                                    },
                                    menuContent = { state ->
                                        DropdownMenuItem(
                                            text = { Text(loc("Close", "Kapat", "关闭")) },
                                            onClick = { state.dismiss(); generatedClientConf = null },
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (peers.isNotEmpty() && role == NetworkPolicyManager.WgRole.SERVER) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(loc("Configured peers (${peers.size})", "Tanımlı eşler (${peers.size})", "已配置的对等端 (${peers.size})"), style = MaterialTheme.typography.labelLarge)
                val statusByPub = status?.wgPeers.orEmpty().associateBy { it.publicKey }
                peers.forEachIndexed { peerIdx, peer ->
                    val live = statusByPub[peer.publicKey]
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                peer.name.ifBlank { peer.publicKey.take(12) + "…" },
                                style = MaterialTheme.typography.bodyMediumEmphasized,
                            )
                            Text(
                                buildList {
                                    if (peer.allowedIps.isNotEmpty()) add(peer.allowedIps.joinToString(", "))
                                    if (peer.endpoint.isNotBlank()) add(peer.endpoint)
                                    if (live != null && (live.rxBytes > 0 || live.txBytes > 0)) {
                                        add("↓${live.rxBytes / 1024} KB / ↑${live.txBytes / 1024} KB")
                                    }
                                    if (live != null && live.lastHandshakeEpoch > 0) {
                                        val ageSec = ((System.currentTimeMillis() / 1000L) - live.lastHandshakeEpoch).coerceAtLeast(0L)
                                        add(loc("Handshake: $ageSec s ago", "El sıkışma: $ageSec sn önce", "握手：$ageSec 秒前"))
                                    }
                                }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = {
                                val removedPeer = peer
                                val removeAt = peerIdx
                                peers = peers.filterNot { it.publicKey == removedPeer.publicKey }
                                onUndoFeedback(loc("Peer removed from draft.", "Eş taslaktan kaldırıldı.", "对等端已从草稿移除。")) {
                                    if (peers.none { it.publicKey == removedPeer.publicKey }) {
                                        peers = peers.toMutableList().also { it.add(removeAt.coerceAtMost(it.size), removedPeer) }
                                    }
                                }
                            },
                            enabled = !isApplying,
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(loc("Delete", "Sil", "删除"), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }

            UnsavedChangesBanner(
                visible = hasUnsavedChanges,
                onDiscard = {
                    enabled = wg.enabled
                    role = wg.role
                    address = wg.address.ifBlank { if (wg.role == NetworkPolicyManager.WgRole.SERVER) "10.66.0.1/24" else "" }
                    listenPortText = if (wg.listenPort > 0) wg.listenPort.toString() else "51820"
                    privateKey = wg.privateKey
                    autoRoute = wg.autoRouteHotspot
                    peers = wg.peers
                },
            )
            Button(
                onClick = {
                    onSaveWireGuard(
                        wg.copy(
                            enabled = enabled,
                            role = role,
                            address = address.trim(),
                            listenPort = parsedPort,
                            privateKey = privateKey.trim(),
                            autoRouteHotspot = autoRoute,
                            peers = peers,
                        ),
                    )
                },
                enabled = !isApplying && (!enabled || (hasPrivKey && addrValid)),
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "保存中…") else if (enabled) loc("Save WireGuard", "WireGuard kaydet", "保存 WireGuard") else loc("Disable / save WireGuard", "WireGuard kapat / kaydet", "停用 / 保存 WireGuard")) }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(loc("OpenVPN (.ovpn) profile", "OpenVPN (.ovpn) profili", "OpenVPN (.ovpn) 配置"), style = MaterialTheme.typography.labelLarge)
                    val ovpnStatusLabel = when {
                        status?.openvpnActive == true -> loc("tunpr0 active", "tunpr0 aktif", "tunpr0 运行中")
                        ovpn.enabled -> loc("Enabled (waiting)", "Etkin (bekliyor)", "已启用（等待中）")
                        hasStoredOvpn -> loc("Profile stored (off)", "Profil kayıtlı (kapalı)", "已保存配置（已关闭）")
                        else -> loc("No profile saved", "Kayıtlı profil yok", "未保存配置")
                    }
                    Text(
                        ovpnStatusLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status?.openvpnActive == true || ovpn.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { ovpnExpanded = !ovpnExpanded }, shapes = ButtonDefaults.shapes()) {
                    Text(if (ovpnExpanded) loc("Hide", "Gizle", "隐藏") else loc("Manage", "Yönet", "管理"))
                }
            }
            ExpressiveExpandable(visible = ovpnExpanded, verticalSpacing = 8.dp) {
                Text(
                    if (status?.openvpnBinaryAvailable == true) {
                        loc(
                            "OpenVPN binary found; the uploaded profile is managed on tunpr0.",
                            "OpenVPN binary bulundu; yüklenen profil tunpr0 üzerinde yönetilir.",
                            "已找到 OpenVPN 二进制文件；上传的配置由 tunpr0 管理。",
                        )
                    } else {
                        loc(
                            "OpenVPN binary is not installed on this device. The profile is stored safely; kernel WireGuard is recommended for native tunneling.",
                            "Bu cihazda OpenVPN binary kurulu değil. Profil güvenli şekilde saklanır; yerel tünel için çekirdek WireGuard önerilir.",
                            "此设备未安装 OpenVPN 二进制文件。配置已安全保存；建议使用内核 WireGuard 进行原生隧道。",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (hasStoredOvpn) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                ovpn.profileName.ifBlank { "client.ovpn" },
                                style = MaterialTheme.typography.bodyMediumEmphasized,
                            )
                            if (ovpn.remote.isNotBlank()) {
                                Text(
                                    "${ovpn.remote} · ${ovpn.proto.uppercase()}:${ovpn.port}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    loc("Auto-route hotspot traffic", "Hotspot trafiğini otomatik yönlendir", "自动路由热点流量"),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                                ExpressiveSwitch(
                                    checked = ovpnAutoRoute,
                                    onCheckedChange = { nextRoute ->
                                        ovpnAutoRoute = nextRoute
                                        onSaveOpenVpn(ovpn.copy(autoRouteHotspot = nextRoute), null)
                                    },
                                    enabled = !isApplying,
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { showDeleteOvpnDialog = true },
                                    enabled = !isApplying,
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(loc("Delete profile", "Profili sil", "删除配置"), color = MaterialTheme.colorScheme.error)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        onSaveOpenVpn(
                                            ovpn.copy(enabled = !ovpn.enabled, autoRouteHotspot = ovpnAutoRoute),
                                            null,
                                        )
                                    },
                                    enabled = !isApplying && (ovpn.enabled || status?.openvpnBinaryAvailable == true),
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(
                                        if (ovpn.enabled) loc("Disable OpenVPN", "OpenVPN kapat", "停用 OpenVPN")
                                        else loc("Enable OpenVPN", "OpenVPN etkinleştir", "启用 OpenVPN"),
                                    )
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = ovpnName,
                    onValueChange = { ovpnName = it.take(64) },
                    label = { Text(loc("Profile name", "Profil adı", "配置名称")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = ovpnContent,
                    onValueChange = { ovpnContent = it },
                    label = { Text(loc("Paste .ovpn content", ".ovpn içeriğini yapıştır", "粘贴 .ovpn 内容")) },
                    minLines = 3,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { ovpnFilePicker.launch(arrayOf("*/*")) },
                        enabled = !isApplying,
                        modifier = Modifier.weight(1f),
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(loc("Choose .ovpn file", ".ovpn dosyası seç", "选择 .ovpn 文件"), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    FilledTonalButton(
                        onClick = {
                            onSaveOpenVpn(
                                ovpn.copy(
                                    enabled = status?.openvpnBinaryAvailable == true,
                                    profileName = ovpnName.trim().ifBlank { "profile.ovpn" },
                                    autoRouteHotspot = ovpnAutoRoute,
                                ),
                                ovpnContent,
                            )
                            ovpnContent = ""
                        },
                        enabled = !isApplying && ovpnContent.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(loc("Save .ovpn profile", ".ovpn profilini kaydet", "保存 .ovpn 配置"), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
    if (showRotateKeyDialog) {
        AlertDialog(
            onDismissRequest = { showRotateKeyDialog = false },
            title = { Text(loc("Rotate server keypair?", "Sunucu anahtar çifti yenilensin mi?", "重新生成服务器密钥对？")) },
            text = {
                Text(
                    loc(
                        "Generating a new server keypair invalidates all existing client .conf / QR profiles until re-shared.",
                        "Yeni bir sunucu anahtar çifti üretmek, daha önce paylaşılan tüm istemci .conf / QR profillerini geçersiz kılar.",
                        "生成新的服务器密钥对将使所有已共享的客户端 .conf / 二维码配置失效。",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRotateKeyDialog = false
                        if (!keygenBusy) scope.launch {
                            keygenBusy = true
                            val pair = onGenerateKeypair()
                            if (pair != null) {
                                privateKey = pair.first
                                publicKeyPreview = pair.second
                                generatedClientConf = null
                                onFeedback(loc("New X25519 server keypair generated.", "Yeni X25519 sunucu anahtar çifti üretildi.", "已生成新的 X25519 服务器密钥对。"), false)
                            } else {
                                onFeedback(loc("Could not generate keypair (is pocketd running?).", "Anahtar çifti üretilemedi (pocketd çalışıyor mu?).", "无法生成密钥对，请确认 pocketd 是否正在运行。"), true)
                            }
                            keygenBusy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Rotate key", "Anahtarı yenile", "更换密钥")) }
            },
            dismissButton = {
                TextButton(onClick = { showRotateKeyDialog = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
        )
    }
    if (showDeleteOvpnDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteOvpnDialog = false },
            title = { Text(loc("Delete OpenVPN profile?", "OpenVPN profili silinsin mi?", "删除 OpenVPN 配置？")) },
            text = {
                Text(
                    loc(
                        "Stops tunpr0 (if active) and permanently removes the stored .ovpn profile from this router.",
                        "tunpr0 tünelini durdurur (aktifse) ve kayıtlı .ovpn profilini kalıcı olarak kaldırır.",
                        "停止 tunpr0（如处于活动状态）并从此路由器永久移除已保存的 .ovpn 配置。",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteOvpnDialog = false
                        ovpnContent = ""
                        onDeleteOpenVpn()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Delete", "Sil", "删除")) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteOvpnDialog = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
        )
    }
    showClientQr?.let { conf ->
        QrCodeDialog(
            title = loc("WireGuard Client QR", "WireGuard İstemci QR", "WireGuard 客户端二维码"),
            payload = conf,
            subtitle = loc("Scan with the WireGuard app.", "WireGuard uygulamasından QR ile tara.", "使用 WireGuard 应用扫描。"),
            onCopy = { onCopyText("WireGuard Client Config", conf) },
            onDismiss = { showClientQr = null },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun CaptivePortalSection(
    networkState: NetworkPolicyManager.NetworkState?,
    clients: List<HotspotClient>,
    deviceNames: Map<String, String>,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.PortalPolicy) -> Unit,
    onRevokeSession: (String) -> Unit,
    onCopyText: (String, String) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
    onUndoFeedback: (String, () -> Unit) -> Unit = { _, _ -> },
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val portal = networkState?.portal ?: NetworkPolicyManager.PortalPolicy()
    val status = networkState?.status

    val savedBypassCsv = remember(portal.bypassMacs) {
        portal.bypassMacs.map { it.lowercase().trim() }.filter(String::isNotEmpty).distinct().sorted().joinToString(",")
    }
    var enabled by rememberSaveable(portal.enabled) { mutableStateOf(portal.enabled) }
    var mode by rememberSaveable(portal.mode) { mutableStateOf(portal.mode) }
    var title by rememberSaveable(portal.title) { mutableStateOf(portal.title) }
    var message by rememberSaveable(portal.message) { mutableStateOf(portal.message) }
    var sessionMinText by rememberSaveable(portal.sessionMinutes) { mutableStateOf(portal.sessionMinutes.toString()) }
    var bypassMacsCsv by rememberSaveable(savedBypassCsv) { mutableStateOf(savedBypassCsv) }
    val bypassMacs = remember(bypassMacsCsv) {
        if (bypassMacsCsv.isBlank()) emptyList() else bypassMacsCsv.split(',').filter(String::isNotEmpty)
    }
    var vouchers by remember(portal.vouchers) { mutableStateOf(portal.vouchers) }

    var newLabel by rememberSaveable { mutableStateOf("") }
    var newDurText by rememberSaveable { mutableStateOf("60") }
    var newMaxText by rememberSaveable { mutableStateOf("1") }
    var qrVoucher by remember { mutableStateOf<NetworkPolicyManager.PortalVoucher?>(null) }

    val parsedSessionMin = sessionMinText.toIntOrNull()?.coerceIn(5, 43200) ?: 60
    val hasUnsavedChanges = enabled != portal.enabled ||
        mode != portal.mode ||
        title.trim() != portal.title ||
        message.trim() != portal.message ||
        parsedSessionMin != portal.sessionMinutes ||
        bypassMacs != portal.bypassMacs ||
        vouchers != portal.vouchers
    LaunchedEffect(hasUnsavedChanges) { onDirtyChange(hasUnsavedChanges) }
    val knownDevices = remember(clients, deviceNames, bypassMacs) {
        buildDevicePickerOptions(
            clients = clients,
            deviceNames = deviceNames,
            extraMacs = bypassMacs,
            includeAllDeviceNames = false,
        )
    }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Captive Portal / Guest Access", "Captive Portal / Misafir Erişim", "认证门户 / 访客访问"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "Redirects new guest devices to a welcome/terms page or voucher code entry.",
                            "Yeni misafir cihazları karşılama/onay sayfasına veya erişim kodu (voucher) girişine yönlendirir.",
                            "将新的访客设备重定向到欢迎/条款页面或访问码输入页面。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    shape = CircleShape,
                    color = if (status?.portalActive == true) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Text(
                        if (status?.portalActive == true) loc("Active :${status.portalPort} · ${status.portalSessionsCount} sessions", "Aktif :${status.portalPort} · ${status.portalSessionsCount} oturum", "运行中：${status.portalPort} · ${status.portalSessionsCount} 个会话") else loc("Inactive", "Pasif", "未运行"),
                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status?.portalActive == true) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (vouchers.isNotEmpty()) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Text(
                            loc("${vouchers.size} vouchers", "${vouchers.size} erişim kodu", "${vouchers.size} 个访问码"),
                            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            ExpressiveRadioGroup(
                options = NetworkPolicyManager.PortalMode.entries,
                selected = mode,
                label = { it.label },
                enabled = { !isApplying },
                onSelect = { mode = it },
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(80) },
                label = { Text(loc("Portal title", "Portal başlığı", "门户标题")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = message,
                onValueChange = { message = it.take(240) },
                label = { Text(loc("Welcome message", "Karşılama mesajı", "欢迎消息")) },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = sessionMinText,
                onValueChange = { sessionMinText = it.filter(Char::isDigit).take(5) },
                label = { Text(loc("Default session duration (minutes)", "Varsayılan oturum süresi (dakika)", "默认会话时长（分钟）")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            val sessionPresets = listOf(
                30 to loc("30 min", "30 dk", "30 分钟"),
                60 to loc("1 hr", "1 saat", "1 小时"),
                180 to loc("3 hr", "3 saat", "3 小时"),
                1440 to loc("24 hr", "24 saat", "24 小时"),
            )
            ExpressivePresetChipRow(
                options = sessionPresets,
                selected = sessionPresets.firstOrNull { (mins, _) -> parsedSessionMin == mins },
                label = { it.second },
                onSelect = { (mins, _) ->
                    sessionMinText = mins.toString()
                    newDurText = mins.toString()
                },
            )

            if (knownDevices.isNotEmpty()) {
                ExpressiveDeviceMultiPicker(
                    title = loc("Exempt devices (skip portal)", "Muaf cihazlar (portal sormaz)", "豁免设备（跳过认证门户）"),
                    options = knownDevices,
                    selectedIds = bypassMacs.toSet(),
                    onSelectionChange = { next ->
                        bypassMacsCsv = next.map { it.lowercase().trim() }.filter(String::isNotEmpty).distinct().sorted().joinToString(",")
                    },
                    enabled = !isApplying,
                )
            }

            val voucherUses = status?.portalVoucherUses.orEmpty()
            fun activeValidVouchers(list: List<NetworkPolicyManager.PortalVoucher>): Int =
                list.count { v -> v.enabled && (voucherUses[v.code.uppercase()] ?: 0) < v.maxUses }
            fun buildCurrentPortalPolicy(overrideVouchers: List<NetworkPolicyManager.PortalVoucher> = vouchers): NetworkPolicyManager.PortalPolicy =
                portal.copy(
                    enabled = enabled,
                    mode = mode,
                    title = title.trim().ifBlank { loc("Guest Wi-Fi Access", "Misafir Wi-Fi Erişimi", "访客 Wi-Fi 接入") },
                    message = message.trim().ifBlank { loc("Accept the terms or enter your access code to continue.", "Devam etmek için koşulları onaylayın veya erişim kodunuzu girin.", "请接受条款或输入访问码以继续。") },
                    sessionMinutes = parsedSessionMin,
                    bypassMacs = bypassMacs,
                    vouchers = overrideVouchers,
                )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(loc("Access codes (Vouchers)", "Erişim kodları (Voucher)", "访问码（兑换券）"), style = MaterialTheme.typography.labelLarge)
            OutlinedTextField(
                value = newLabel,
                onValueChange = { newLabel = it.take(40) },
                label = { Text(loc("Guest label (optional)", "Misafir etiketi (isteğe bağlı)", "访客标签（可选）")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newDurText,
                    onValueChange = { newDurText = it.filter(Char::isDigit).take(5) },
                    label = { Text(loc("Duration (min)", "Süre (dk)", "时长（分钟）")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = newMaxText,
                    onValueChange = { newMaxText = it.filter(Char::isDigit).take(3) },
                    label = { Text(loc("Max uses", "Maks kullanım", "最大次数")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            FilledTonalButton(
                onClick = {
                    if (vouchers.size >= NetworkPolicyManager.MAX_PORTAL_VOUCHERS) {
                        onFeedback(loc("Maximum ${NetworkPolicyManager.MAX_PORTAL_VOUCHERS} vouchers allowed.", "En fazla ${NetworkPolicyManager.MAX_PORTAL_VOUCHERS} erişim kodu eklenebilir.", "最多允许添加 ${NetworkPolicyManager.MAX_PORTAL_VOUCHERS} 个访问码。"), true)
                        return@FilledTonalButton
                    }
                    val code = NetworkPolicyManager.generateVoucherCode()
                    val v = NetworkPolicyManager.PortalVoucher(
                        code = code,
                        label = newLabel.trim().ifBlank { loc("Guest", "Misafir", "访客") },
                        durationMinutes = (newDurText.toIntOrNull() ?: parsedSessionMin).coerceIn(1, 43200),
                        maxUses = (newMaxText.toIntOrNull() ?: 1).coerceIn(1, 100),
                        enabled = true,
                    )
                    val updatedList = vouchers + v
                    vouchers = updatedList
                    newLabel = ""
                    onSave(buildCurrentPortalPolicy(overrideVouchers = updatedList))
                    onCopyText("Voucher", code)
                },
                enabled = !isApplying,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(loc("+ Generate & save voucher", "+ Yeni erişim kodu üret ve kaydet", "+ 生成并保存新访问码")) }

            vouchers.forEach { v ->
                val used = voucherUses[v.code.uppercase()] ?: 0
                val isExhausted = used >= v.maxUses
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            v.code,
                            style = MaterialTheme.typography.bodyMediumEmphasized.copy(fontFamily = FontFamily.Monospace),
                            color = if (isExhausted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            loc(
                                "${v.label.ifBlank { "Guest" }} · ${v.durationMinutes} min · $used/${v.maxUses} used",
                                "${v.label.ifBlank { "Misafir" }} · ${v.durationMinutes} dk · $used/${v.maxUses} kullanıldı",
                                "${v.label.ifBlank { "访客" }} · ${v.durationMinutes} 分钟 · 已用 $used/${v.maxUses}",
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isExhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = { qrVoucher = v },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        shapes = ButtonDefaults.shapes(),
                    ) { Text("QR") }
                    TextButton(
                        onClick = { onCopyText("Voucher", v.code) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(loc("Copy", "Kopyala", "复制")) }
                    TextButton(
                        onClick = {
                            val remaining = vouchers.filterNot { it.code == v.code }
                            if (enabled && mode == NetworkPolicyManager.PortalMode.VOUCHER && activeValidVouchers(remaining) == 0) {
                                onFeedback(
                                    loc(
                                        "Voucher mode requires at least 1 valid access code while portal is active.",
                                        "Portal Erişim kodu modunda açıkken son geçerli kod silinemez.",
                                        "门户处于访问码模式开启时，不能删除最后一个有效访问码。",
                                    ),
                                    true,
                                )
                            } else {
                                val removedIdx = vouchers.indexOfFirst { it.code == v.code }
                                vouchers = remaining
                                onSave(buildCurrentPortalPolicy(overrideVouchers = remaining))
                                onUndoFeedback(loc("Access code removed.", "Erişim kodu silindi.", "访问码已删除。")) {
                                    if (vouchers.none { it.code == v.code }) {
                                        val restored = vouchers.toMutableList().also { it.add(removedIdx.coerceIn(0, it.size), v) }
                                        vouchers = restored
                                        onSave(buildCurrentPortalPolicy(overrideVouchers = restored))
                                    }
                                }
                            }
                        },
                        enabled = !isApplying,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(loc("Delete", "Sil", "删除"), color = MaterialTheme.colorScheme.error) }
                }
            }

            if (status?.portalSessions.orEmpty().isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(loc("Active guest sessions (${status?.portalSessions?.size ?: 0})", "Aktif misafir oturumları (${status?.portalSessions?.size ?: 0})", "活跃访客会话 (${status?.portalSessions?.size ?: 0})"), style = MaterialTheme.typography.labelLarge)
                val nowSec = System.currentTimeMillis() / 1000L
                status?.portalSessions.orEmpty().forEach { s ->
                    val remMin = ((s.expiresAtEpoch - nowSec) / 60L).coerceAtLeast(0L)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(deviceNames[s.mac.lowercase()] ?: s.mac, style = MaterialTheme.typography.bodyMediumEmphasized)
                            Text(
                                loc(
                                    "${s.ip.ifBlank { s.mac }} · $remMin min left",
                                    "${s.ip.ifBlank { s.mac }} · $remMin dk kaldı",
                                    "${s.ip.ifBlank { s.mac }} · 剩余 $remMin 分钟",
                                ) + if (s.voucherCode.isNotBlank()) " · ${s.voucherCode}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { onRevokeSession(s.mac) }, enabled = !isApplying, shapes = ButtonDefaults.shapes()) {
                            Text(loc("Revoke", "Kes", "撤销"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            UnsavedChangesBanner(
                visible = hasUnsavedChanges,
                onDiscard = {
                    enabled = portal.enabled
                    mode = portal.mode
                    title = portal.title
                    message = portal.message
                    sessionMinText = portal.sessionMinutes.toString()
                    bypassMacsCsv = savedBypassCsv
                    vouchers = portal.vouchers
                },
            )
            Button(
                onClick = {
                    if (enabled && mode == NetworkPolicyManager.PortalMode.VOUCHER && activeValidVouchers(vouchers) == 0) {
                        onFeedback(
                            loc(
                                "Generate at least 1 active access code before enabling Voucher-only Captive Portal.",
                                "Erişim kodu (Voucher) modunda portalı açmadan önce en az 1 geçerli erişim kodu üretin.",
                                "启用仅访问码模式的认证门户前，请至少生成 1 个有效访问码。",
                            ),
                            true,
                        )
                    } else {
                        onSave(buildCurrentPortalPolicy())
                    }
                },
                enabled = !isApplying,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "保存中…") else if (enabled) loc("Save Captive Portal", "Captive Portal kaydet", "保存认证门户") else loc("Disable / save portal", "Portal kapat / kaydet", "停用 / 保存门户")) }
        }
    }
    qrVoucher?.let { v ->
        QrCodeDialog(
            title = loc("Guest Access Code", "Misafir Erişim Kodu", "访客访问码"),
            payload = v.code,
            subtitle = loc(
                "${v.code} · ${v.label.ifBlank { "Guest" }} (${v.durationMinutes} min)",
                "${v.code} · ${v.label.ifBlank { "Misafir" }} (${v.durationMinutes} dk)",
                "${v.code} · ${v.label.ifBlank { "访客" }} (${v.durationMinutes} 分钟)",
            ),
            onCopy = { onCopyText("Voucher", v.code) },
            onDismiss = { qrVoucher = null },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun WanPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.WanPolicy) -> Unit,
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val current = networkState?.wan ?: NetworkPolicyManager.WanPolicy()
    val status = networkState?.status
    val available = status?.wanAvailable.orEmpty()
    var mode by rememberSaveable(current.mode) { mutableStateOf(current.mode) }
    var iface by rememberSaveable(current.interfaceName) { mutableStateOf(current.interfaceName) }
    var fallback by rememberSaveable(current.fallbackToAuto) { mutableStateOf(current.fallbackToAuto) }
    var failoverEnabled by rememberSaveable(current.failoverEnabled) { mutableStateOf(current.failoverEnabled) }
    var backupMode by rememberSaveable(current.backupMode) { mutableStateOf(current.backupMode) }
    var watchdogHost by rememberSaveable(current.watchdogHost) { mutableStateOf(current.watchdogHost) }
    var checkIntervalText by rememberSaveable(current.checkIntervalSec) { mutableStateOf(current.checkIntervalSec.toString()) }
    var failThresholdText by rememberSaveable(current.failThreshold) { mutableStateOf(current.failThreshold.toString()) }

    val sameFailoverMode = failoverEnabled && mode != NetworkPolicyManager.WanMode.AUTO && backupMode == mode
    val validWatchdog = !failoverEnabled || (watchdogHost.trim().isNotEmpty() && NetworkToolsManager.isValidHost(watchdogHost.trim()))
    val parsedInterval = checkIntervalText.toIntOrNull()?.takeIf { it in 5..120 }
    val parsedThreshold = failThresholdText.toIntOrNull()?.takeIf { it in 1..10 }
    val wanValid = (mode != NetworkPolicyManager.WanMode.CUSTOM || iface.isNotBlank()) &&
        !sameFailoverMode &&
        validWatchdog &&
        (!failoverEnabled || (parsedInterval != null && parsedThreshold != null))
    val hasUnsavedChanges = mode != current.mode ||
        iface.trim() != current.interfaceName ||
        fallback != current.fallbackToAuto ||
        failoverEnabled != current.failoverEnabled ||
        (failoverEnabled && (
            backupMode != current.backupMode ||
                watchdogHost.trim() != current.watchdogHost ||
                checkIntervalText.trim() != current.checkIntervalSec.toString() ||
                failThresholdText.trim() != current.failThreshold.toString()
            ))
    LaunchedEffect(hasUnsavedChanges) { onDirtyChange(hasUnsavedChanges) }

    fun discardWanDraft() {
        mode = current.mode
        iface = current.interfaceName
        fallback = current.fallbackToAuto
        failoverEnabled = current.failoverEnabled
        backupMode = current.backupMode
        watchdogHost = current.watchdogHost
        checkIntervalText = current.checkIntervalSec.toString()
        failThresholdText = current.failThreshold.toString()
    }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                loc(
                    "Selects the internet uplink (Cellular, Wi-Fi, or USB tethering) used for hotspot traffic.",
                    "Hotspot trafiğinin çıkacağı internet kaynağını (Mobil veri, Wi-Fi veya USB tethering) seçer.",
                    "选择热点流量使用的互联网上行（蜂窝网络、Wi-Fi 或 USB 网络共享）。",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ExpressiveDropdownSelector(
                options = NetworkPolicyManager.WanMode.entries,
                selected = mode,
                label = { it.label },
                labelText = loc("Internet source", "İnternet kaynağı", "互联网来源"),
                onSelect = { mode = it },
                enabled = !isApplying,
            )
            ExpressiveExpandable(visible = available.isNotEmpty() || mode == NetworkPolicyManager.WanMode.CUSTOM, verticalSpacing = 8.dp) {
                Text(loc("Candidate interfaces", "Aday arayüzler", "候选接口"), style = MaterialTheme.typography.labelLarge)
                val candidateOptions = listOf("" to loc("Auto-select", "Otomatik seç", "自动选择")) +
                    available.map { info -> info.name to "${info.name} (${info.kindLabel()})" }
                ConnectedChoiceButtonGroup(
                    options = candidateOptions,
                    selected = candidateOptions.firstOrNull { it.first == iface },
                    label = { it.second },
                    enabled = { !isApplying },
                    onSelect = { (name, _) -> iface = name },
                    scrollable = true,
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Fallback to default uplink", "Otomatik kaynağa dön", "回退到默认上行"), style = MaterialTheme.typography.bodyMediumEmphasized)
                    Text(
                        loc(
                            "Uses Android's default route if the selected uplink drops.",
                            "Seçili kaynak koparsa Android varsayılan çıkışını kullanır.",
                            "如果所选上行断开，则使用 Android 的默认路由。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = fallback, onCheckedChange = { fallback = it }, enabled = !isApplying)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Automatic WAN Failover & Watchdog", "Otomatik WAN Failover & Watchdog", "自动 WAN 故障切换与看门狗"), style = MaterialTheme.typography.bodyMediumEmphasized)
                    Text(
                        loc(
                            "Automatically switches to the backup uplink when the primary WAN stops answering ping; switches back once restored.",
                            "Birincil WAN ping yanıtı kesilince otomatik yedek kaynağa geçer; düzelince geri döner.",
                            "当主 WAN 不再响应 ping 时自动切换到备用上行；恢复后自动切回。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = failoverEnabled, onCheckedChange = { failoverEnabled = it }, enabled = !isApplying)
            }
            ExpressiveExpandable(visible = failoverEnabled, verticalSpacing = 8.dp) {
                ExpressiveDropdownSelector(
                    options = listOf(
                        NetworkPolicyManager.WanMode.CELLULAR,
                        NetworkPolicyManager.WanMode.WIFI,
                        NetworkPolicyManager.WanMode.USB,
                        NetworkPolicyManager.WanMode.AUTO,
                    ),
                    selected = backupMode,
                    label = { it.label },
                    labelText = loc("Backup WAN uplink", "Yedek WAN kaynağı", "备用 WAN 上行"),
                    onSelect = { backupMode = it },
                    enabled = !isApplying,
                )
                if (sameFailoverMode) {
                    Text(
                        loc(
                            "Backup WAN uplink must differ from the primary internet source.",
                            "Yedek WAN kaynağı birincil internet kaynağından farklı olmalıdır.",
                            "备用 WAN 上行必须与主互联网来源不同。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                OutlinedTextField(
                    value = watchdogHost,
                    onValueChange = { watchdogHost = it.trim().take(128) },
                    label = { Text(loc("Watchdog ping target (IP or domain)", "Watchdog ping hedefi (IP veya alan adı)", "看门狗 ping 目标（IP 或域名）")) },
                    singleLine = true,
                    isError = !validWatchdog,
                    supportingText = if (!validWatchdog) {
                        { Text(loc("Enter a valid IPv4, IPv6, or hostname (e.g. 1.1.1.1).", "Geçerli bir IPv4, IPv6 veya alan adı girin (ör. 1.1.1.1).", "请输入有效的 IPv4、IPv6 或主机名（如 1.1.1.1）。")) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = checkIntervalText,
                        onValueChange = { checkIntervalText = it.filter(Char::isDigit).take(3) },
                        label = { Text(loc("Interval (5–120s)", "Aralık (5–120 sn)", "间隔（5–120 秒）")) },
                        singleLine = true,
                        isError = parsedInterval == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = failThresholdText,
                        onValueChange = { failThresholdText = it.filter(Char::isDigit).take(2) },
                        label = { Text(loc("Failures (1–10)", "Hata eşiği (1–10)", "失败阈值（1–10）")) },
                        singleLine = true,
                        isError = parsedThreshold == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (status != null) {
                val activeLabel = buildString {
                    when {
                        status.wanFailoverActive -> append(loc("Failover active (backup): ", "Failover aktif (yedek): ", "故障切换已启用（备用）："))
                        status.wanApplied -> append(loc("Selected WAN active: ", "Seçili WAN aktif: ", "已选 WAN 运行中："))
                        else -> append(loc("Default WAN: ", "Varsayılan WAN: ", "默认 WAN："))
                    }
                    append(status.wanInterface ?: status.wanDefaultInterface ?: loc("Unknown", "Bilinmiyor", "未知"))
                    if (status.wanLatencyMs > 0L) append(" · ${status.wanLatencyMs} ms")
                    if (status.wanFailCount > 0) append(loc(" · ${status.wanFailCount} failures", " · ${status.wanFailCount} hata", " · ${status.wanFailCount} 次失败"))
                    if (available.isNotEmpty()) {
                        append(loc(" · Candidates: ", " · Adaylar: ", " · 候选："))
                        append(available.joinToString(", ") { it.name })
                    }
                }
                Text(
                    activeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        status.wanFailoverActive -> MaterialTheme.colorScheme.error
                        status.wanApplied -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            UnsavedChangesBanner(visible = hasUnsavedChanges, onDiscard = ::discardWanDraft)
            FilledTonalButton(
                onClick = {
                    onSave(
                        NetworkPolicyManager.WanPolicy(
                            mode = mode,
                            interfaceName = iface.trim(),
                            fallbackToAuto = fallback,
                            failoverEnabled = failoverEnabled,
                            backupMode = backupMode,
                            watchdogHost = watchdogHost.trim().ifBlank { "1.1.1.1" },
                            checkIntervalSec = parsedInterval ?: 15,
                            failThreshold = parsedThreshold ?: 3,
                        ),
                    )
                },
                enabled = !isApplying && wanValid,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "保存中…") else loc("Save WAN policy", "WAN politikasını kaydet", "保存 WAN 策略")) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun PortForwardSection(
    networkState: NetworkPolicyManager.NetworkState?,
    clients: List<HotspotClient> = emptyList(),
    deviceNames: Map<String, String> = emptyMap(),
    isApplying: Boolean,
    onSave: (List<NetworkPolicyManager.PortForwardRule>) -> Unit,
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val rules = networkState?.portForwards.orEmpty()
    val applied = networkState?.status?.portForwardsApplied ?: 0
    var editingIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var editingRule by remember { mutableStateOf<NetworkPolicyManager.PortForwardRule?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var proto by rememberSaveable { mutableStateOf(NetworkPolicyManager.PortForwardProtocol.TCP) }
    var extPortText by rememberSaveable { mutableStateOf("") }
    var tgtPortText by rememberSaveable { mutableStateOf("") }
    var targetMac by rememberSaveable { mutableStateOf("") }
    var targetIp by rememberSaveable { mutableStateOf("") }
    val pfDraftDirty = editingIndex != null || name.isNotBlank() || extPortText.isNotBlank() || tgtPortText.isNotBlank() || targetMac.isNotBlank() || targetIp.isNotBlank()
    LaunchedEffect(pfDraftDirty) { onDirtyChange(pfDraftDirty) }

    fun resetForm() {
        editingIndex = null
        editingRule = null
        name = ""
        proto = NetworkPolicyManager.PortForwardProtocol.TCP
        extPortText = ""
        tgtPortText = ""
        targetMac = ""
        targetIp = ""
    }

    LaunchedEffect(rules) {
        val snap = editingRule ?: return@LaunchedEffect
        val idx = editingIndex
        if (idx != null && rules.getOrNull(idx) == snap) return@LaunchedEffect
        val relocated = rules.indexOf(snap)
        if (relocated >= 0) {
            editingIndex = relocated
        } else {
            resetForm()
        }
    }

    val extPort = extPortText.toIntOrNull()?.takeIf { it in 1..65535 }
    val tgtPort = if (tgtPortText.isBlank()) extPort else tgtPortText.toIntOrNull()?.takeIf { it in 1..65535 }
    val canAdd = !isApplying && extPort != null && tgtPort != null &&
        (targetMac.isNotBlank() || NetworkPolicyManager.isValidTargetIp(targetIp))

    val targetDeviceOptions = remember(clients, deviceNames, networkState?.status?.dhcpLeases, rules, targetMac) {
        buildDevicePickerOptions(
            clients = clients,
            deviceNames = deviceNames,
            extraMacs = rules.mapNotNull { it.targetMac.takeIf(String::isNotBlank) } + listOfNotNull(targetMac.takeIf(String::isNotBlank)),
            dhcpLeases = networkState?.status?.dhcpLeases.orEmpty(),
            includeAllDeviceNames = true,
        )
    }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                loc(
                    "Forwards external ports to a selected device (MAC or IPv4/IPv6). May not work behind carrier CGNAT. Active: $applied",
                    "Dış portları seçili cihaza (MAC veya IPv4/IPv6) yönlendirir. Mobil operatör CGNAT arkasında çalışmayabilir. Aktif: $applied",
                    "将外部端口转发到选定的设备（MAC 或 IPv4/IPv6）。在运营商 CGNAT 环境下可能无法使用。已生效：$applied",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            rules.forEachIndexed { idx, rule ->
                val macKey = rule.targetMac.lowercase()
                val resolvedTarget = if (rule.targetMac.isNotBlank()) {
                    val custom = deviceNames[macKey]?.takeIf { it.isNotBlank() && !it.equals(macKey, ignoreCase = true) }
                        ?: clients.firstOrNull { it.mac.equals(macKey, ignoreCase = true) }?.displayName?.takeIf { !it.equals(macKey, ignoreCase = true) }
                    if (custom != null) "$custom ($macKey)" else macKey
                } else if (rule.targetIp.contains(':')) {
                    "[${rule.targetIp}]"
                } else {
                    rule.targetIp
                }
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                rule.name.ifBlank { rule.protocol.label },
                                style = MaterialTheme.typography.bodyMediumEmphasized,
                            )
                            Text(
                                "${rule.protocol.label} ${rule.externalPort} → $resolvedTarget : ${rule.targetPort}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ExpressiveSwitch(
                            checked = rule.enabled,
                            onCheckedChange = { checked ->
                                onSave(rules.mapIndexed { i, item -> if (i == idx) item.copy(enabled = checked) else item })
                            },
                            enabled = !isApplying,
                        )
                        IconButton(
                            onClick = {
                                editingIndex = idx
                                editingRule = rule
                                name = rule.name
                                proto = rule.protocol
                                extPortText = rule.externalPort.toString()
                                tgtPortText = rule.targetPort.toString()
                                targetMac = rule.targetMac
                                targetIp = rule.targetIp
                            },
                            enabled = !isApplying,
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = loc("Edit rule", "Kuralı düzenle", "编辑规则"))
                        }
                        IconButton(
                            onClick = {
                                onSave(rules.filterIndexed { i, _ -> i != idx })
                            },
                            enabled = !isApplying,
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = loc("Delete rule", "Kuralı sil", "删除规则"), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (editingIndex != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        loc("Edit port forward", "Port yönlendirmeyi düzenle", "编辑端口转发"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(onClick = ::resetForm, shapes = ButtonDefaults.shapes()) {
                        Text(loc("Cancel", "İptal", "取消"))
                    }
                }
            }
            OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, label = { Text(loc("Rule name (optional)", "Kural adı (opsiyonel)", "规则名称（可选）")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            ConnectedChoiceButtonGroup(
                options = NetworkPolicyManager.PortForwardProtocol.entries,
                selected = proto,
                label = { it.label },
                onSelect = { proto = it },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = extPortText,
                    onValueChange = { extPortText = it.filter(Char::isDigit).take(5) },
                    label = { Text(loc("External port", "Dış port", "外部端口")) },
                    singleLine = true,
                    isError = extPortText.isNotBlank() && extPort == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = tgtPortText,
                    onValueChange = { tgtPortText = it.filter(Char::isDigit).take(5) },
                    label = { Text(loc("Target port", "Hedef port", "目标端口")) },
                    singleLine = true,
                    isError = tgtPortText.isNotBlank() && tgtPort == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            if (targetDeviceOptions.isNotEmpty()) {
                ExpressiveDeviceSinglePicker(
                    title = loc("Target device", "Hedef cihaz", "目标设备"),
                    options = targetDeviceOptions,
                    selectedId = targetMac,
                    enabled = !isApplying,
                    allOptionLabel = loc("Manual IPv4 / IPv6", "Manuel IPv4 / IPv6", "手动输入 IPv4 / IPv6"),
                    onSelect = { targetMac = it.id },
                )
            }
            if (targetMac.isBlank()) {
                OutlinedTextField(
                    value = targetIp,
                    onValueChange = { targetIp = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ':' || ch in 'a'..'f' || ch in 'A'..'F' }.take(45) },
                    label = { Text(loc("Target IPv4 / IPv6", "Hedef IPv4 / IPv6", "目标 IPv4 / IPv6")) },
                    singleLine = true,
                    isError = targetIp.isNotBlank() && !NetworkPolicyManager.isValidTargetIp(targetIp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            FilledTonalButton(
                onClick = {
                    val editIdx = editingIndex
                    val snapRule = editingRule
                    val targetIdx = if (editIdx != null) {
                        when {
                            snapRule == null -> editIdx.takeIf { it in rules.indices }
                            rules.getOrNull(editIdx) == snapRule -> editIdx
                            else -> rules.indexOf(snapRule).takeIf { it >= 0 }
                        }
                    } else null
                    if (editIdx != null && targetIdx == null) {
                        resetForm()
                        return@FilledTonalButton
                    }
                    val existing = targetIdx?.let { rules.getOrNull(it) }
                    val newRule = if (existing != null) {
                        existing.copy(
                            name = name.trim(),
                            protocol = proto,
                            externalPort = extPort!!,
                            targetIp = if (targetMac.isBlank()) targetIp.trim() else "",
                            targetMac = targetMac,
                            targetPort = tgtPort!!,
                        )
                    } else {
                        NetworkPolicyManager.PortForwardRule(
                            enabled = true,
                            name = name.trim(),
                            protocol = proto,
                            externalPort = extPort!!,
                            targetIp = if (targetMac.isBlank()) targetIp.trim() else "",
                            targetMac = targetMac,
                            targetPort = tgtPort!!,
                        )
                    }
                    val updated = if (targetIdx != null) {
                        rules.mapIndexed { i, item -> if (i == targetIdx) newRule else item }
                    } else {
                        rules + newRule
                    }
                    onSave(updated)
                    resetForm()
                },
                enabled = canAdd,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(
                    if (editingIndex != null) loc("Update port forward", "Port yönlendirmeyi güncelle", "更新端口转发")
                    else loc("Add port forward", "Port yönlendirme ekle", "添加端口转发"),
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun StaticRoutesSection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSave: (List<NetworkPolicyManager.StaticRouteRule>) -> Unit,
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val rules = networkState?.staticRoutes.orEmpty()
    val applied = networkState?.status?.staticRoutesApplied ?: 0
    val activeLanSubnet = networkState?.status?.dhcpSubnet.orEmpty()
    var name by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf("") }
    var gateway by rememberSaveable { mutableStateOf("") }
    var iface by rememberSaveable { mutableStateOf("") }
    var pendingDangerousRoute by remember { mutableStateOf<Pair<NetworkPolicyManager.StaticRouteRule, String>?>(null) }
    val srDraftDirty = name.isNotBlank() || destination.isNotBlank() || gateway.isNotBlank() || iface.isNotBlank()
    LaunchedEffect(srDraftDirty) { onDirtyChange(srDraftDirty) }

    val destValid = destination.isBlank() || NetworkPolicyManager.isValidIpCidr(destination)
    val gwValid = gateway.isBlank() || (if (destination.contains(':')) NetworkPolicyManager.isValidIpv6(gateway) else NetworkPolicyManager.isValidDnsIpv4(gateway))
    val canAdd = !isApplying && NetworkPolicyManager.isValidIpCidr(destination) &&
        ((gateway.isNotBlank() && gwValid) || (gateway.isBlank() && iface.isNotBlank()))

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                loc(
                    "Custom routing table (192) for the hotspot subnet. Active: $applied",
                    "Hotspot alt ağı için özel yönlendirme tablosu (192). Aktif: $applied",
                    "热点子网使用自定义路由表 (192)。已生效：$applied",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            rules.forEachIndexed { idx, route ->
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(route.name.ifBlank { route.destination }, style = MaterialTheme.typography.bodyMediumEmphasized)
                            Text(
                                buildString {
                                    append(route.destination)
                                    if (route.gateway.isNotBlank()) append(" via ${route.gateway}")
                                    if (route.interfaceName.isNotBlank()) append(" dev ${route.interfaceName}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ExpressiveSwitch(
                            checked = route.enabled,
                            onCheckedChange = { checked ->
                                onSave(rules.mapIndexed { i, item -> if (i == idx) item.copy(enabled = checked) else item })
                            },
                            enabled = !isApplying,
                        )
                        TextButton(
                            onClick = { onSave(rules.filterIndexed { i, _ -> i != idx }) },
                            enabled = !isApplying,
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(loc("Delete", "Sil", "删除"), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, label = { Text(loc("Route name (optional)", "Rota adı (opsiyonel)", "路由名称（可选）")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = destination,
                onValueChange = { destination = it.trim().take(48) },
                label = { Text(loc("Destination CIDR (e.g. 192.168.50.0/24 or 2001:db8::/48)", "Hedef CIDR (örn: 192.168.50.0/24 veya 2001:db8::/48)", "目标 CIDR（例如 192.168.50.0/24 或 2001:db8::/48）")) },
                singleLine = true,
                isError = !destValid,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = gateway,
                    onValueChange = { gateway = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ':' || ch in 'a'..'f' || ch in 'A'..'F' }.take(45) },
                    label = { Text(loc("Gateway (IPv4 / IPv6)", "Ağ geçidi (IPv4 / IPv6)", "网关（IPv4 / IPv6）")) },
                    singleLine = true,
                    isError = !gwValid,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(value = iface, onValueChange = { iface = it.trim().take(15) }, label = { Text(loc("Interface", "Arayüz", "接口")) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            FilledTonalButton(
                onClick = {
                    val cleanDest = destination.trim()
                    val candidate = NetworkPolicyManager.StaticRouteRule(true, name.trim(), cleanDest, gateway.trim(), iface.trim())
                    val isDefaultRoute = cleanDest == "0.0.0.0/0" || cleanDest == "::/0" || cleanDest.endsWith("/0")
                    val lanCidrs = listOf(activeLanSubnet, "192.168.43.0/24", "192.168.1.0/24").filter { it.isNotBlank() }
                    val overlapsLan = lanCidrs.any { NetworkPolicyManager.cidrsOverlap(cleanDest, it) }
                    if (isDefaultRoute || overlapsLan) {
                        val warnMsg = if (isDefaultRoute) {
                            loc(
                                "Adding a default route ($cleanDest) overrides upstream internet routing for all hotspot devices and can cut off connectivity if the gateway is unreachable.",
                                "Varsayılan rota ($cleanDest) eklemek tüm hotspot cihazlarının internet çıkışını değiştirir; ağ geçidine ulaşılamazsa internet kesilir.",
                                "添加默认路由（$cleanDest）将覆盖所有热点设备的互联网出口，若网关不可达会导致断网。",
                            )
                        } else {
                            loc(
                                "Destination $cleanDest overlaps the hotspot LAN range and can cut off local device management.",
                                "$cleanDest hedefi hotspot yerel ağ aralığıyla çakışıyor ve yerel yönetim erişimini kesebilir.",
                                "目标 $cleanDest 与热点局域网网段重叠，可能切断本地管理连接。",
                            )
                        }
                        pendingDangerousRoute = candidate to warnMsg
                    } else {
                        onSave(rules + candidate)
                        name = ""; destination = ""; gateway = ""; iface = ""
                    }
                },
                enabled = canAdd,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(loc("Add static route", "Statik rota ekle", "添加静态路由")) }
        }
    }
    pendingDangerousRoute?.let { (candidate, warnMsg) ->
        AlertDialog(
            onDismissRequest = { pendingDangerousRoute = null },
            title = { Text(loc("Add high-risk static route?", "Riskli statik rota eklensin mi?", "确定添加高风险静态路由？")) },
            text = { Text(warnMsg) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDangerousRoute = null
                        onSave(rules + candidate)
                        name = ""; destination = ""; gateway = ""; iface = ""
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Add route", "Rotayı ekle", "添加路由")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDangerousRoute = null }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun DhcpPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    clients: List<HotspotClient>,
    deviceNames: Map<String, String>,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.DhcpPolicy) -> Unit,
    onUndoFeedback: (String, () -> Unit) -> Unit = { _, _ -> },
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val cur = networkState?.dhcp ?: NetworkPolicyManager.DhcpPolicy()
    val status = networkState?.status
    var enabled by rememberSaveable(cur.enabled) { mutableStateOf(cur.enabled) }
    var mode by rememberSaveable(cur.mode) { mutableStateOf(cur.mode) }
    var customSubnet by rememberSaveable(cur.customSubnet) { mutableStateOf(cur.customSubnet) }
    var poolStart by rememberSaveable(cur.poolStart) { mutableStateOf(cur.poolStart) }
    var poolEnd by rememberSaveable(cur.poolEnd) { mutableStateOf(cur.poolEnd) }
    var leaseText by rememberSaveable(cur.leaseSeconds) { mutableStateOf(cur.leaseSeconds.toString()) }
    var dnsServer by rememberSaveable(cur.dnsServer) { mutableStateOf(cur.dnsServer) }
    var reservations by remember(cur.reservations) { mutableStateOf(cur.reservations) }
    var pendingSubnetChangePolicy by remember { mutableStateOf<NetworkPolicyManager.DhcpPolicy?>(null) }

    var showAdd by rememberSaveable { mutableStateOf(false) }
    var resMac by rememberSaveable { mutableStateOf("") }
    var resIp by rememberSaveable { mutableStateOf("") }
    var resHost by rememberSaveable { mutableStateOf("") }
    val subnetValid = customSubnet.isBlank() || NetworkPolicyManager.isValidHostIpv4Cidr(customSubnet)
    val startValid = poolStart.isBlank() || NetworkPolicyManager.isValidDnsIpv4(poolStart)
    val endValid = poolEnd.isBlank() || NetworkPolicyManager.isValidDnsIpv4(poolEnd)
    val poolError = if (mode == NetworkPolicyManager.DhcpMode.FULL && subnetValid && startValid && endValid) {
        NetworkPolicyManager.validateDhcpPool(customSubnet, poolStart, poolEnd)
    } else null
    val dnsValid = dnsServer.isBlank() || NetworkPolicyManager.isValidDnsIpv4(dnsServer)
    val leaseVal = leaseText.toIntOrNull()?.takeIf { it in 300..86400 }
    val resValid = resMac.trim().matches(Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")) &&
        NetworkPolicyManager.isValidDnsIpv4(resIp)
    val hasUnsavedChanges = enabled != cur.enabled ||
        mode != cur.mode ||
        customSubnet.trim() != cur.customSubnet ||
        poolStart.trim() != cur.poolStart ||
        poolEnd.trim() != cur.poolEnd ||
        leaseText.trim() != cur.leaseSeconds.toString() ||
        dnsServer.trim() != cur.dnsServer ||
        reservations != cur.reservations
    LaunchedEffect(hasUnsavedChanges) { onDirtyChange(hasUnsavedChanges) }

    fun discardDhcpDraft() {
        enabled = cur.enabled
        mode = cur.mode
        customSubnet = cur.customSubnet
        poolStart = cur.poolStart
        poolEnd = cur.poolEnd
        leaseText = cur.leaseSeconds.toString()
        dnsServer = cur.dnsServer
        reservations = cur.reservations
    }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("DHCP reservations & custom pool", "DHCP rezervasyonu & özel havuz", "DHCP 保留地址与自定义地址池"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "Provides static IP reservations or a custom subnet/pool via PR_DHCP redirection without modifying Android network_stack.",
                            "Android network_stack'e dokunmadan PR_DHCP yönlendirmesiyle sabit IP rezervasyonu veya özel alt ağ/havuz sunar.",
                            "通过 PR_DHCP 重定向提供静态 IP 保留地址或自定义子网/地址池，无需修改 Android network_stack。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            if (status != null) {
                val summary = buildString {
                    append(if (status.dhcpServerActive) loc("DHCPd active", "DHCPd aktif", "DHCPd 运行中") else loc("DHCPd inactive", "DHCPd pasif", "DHCPd 已停止"))
                    status.dhcpGateway?.let { append(" · GW $it") }
                    status.dhcpSubnet?.let { append(" ($it)") }
                    if (!status.dhcpPoolRange.isNullOrBlank()) append(loc(" · Pool ${status.dhcpPoolRange}", " · Havuz ${status.dhcpPoolRange}", " · 地址池 ${status.dhcpPoolRange}"))
                    if (status.dhcpReservationsCount > 0) append(loc(" · ${status.dhcpReservationsCount} res.", " · ${status.dhcpReservationsCount} rez.", " · ${status.dhcpReservationsCount} 个保留"))
                }
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status.dhcpServerActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExpressiveRadioGroup(
                options = NetworkPolicyManager.DhcpMode.entries,
                selected = mode,
                label = { it.label },
                enabled = { !isApplying },
                onSelect = { mode = it },
            )
            ExpressiveExpandable(visible = mode == NetworkPolicyManager.DhcpMode.FULL, verticalSpacing = 0.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customSubnet,
                        onValueChange = { customSubnet = it.trim().take(18) },
                        label = { Text(loc("Custom gateway/subnet (optional, e.g. 192.168.50.1/24)", "Özel geçit/alt ağ (opsiyonel, ör. 192.168.50.1/24)", "自定义网关/子网（可选，例如 192.168.50.1/24）")) },
                        singleLine = true,
                        isError = !subnetValid,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = poolStart,
                            onValueChange = { poolStart = it.trim().take(15) },
                            label = { Text(loc("Pool start", "Havuz başlangıç", "地址池起始")) },
                            singleLine = true,
                            isError = !startValid || poolError != null,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = poolEnd,
                            onValueChange = { poolEnd = it.trim().take(15) },
                            label = { Text(loc("Pool end", "Havuz bitiş", "地址池结束")) },
                            singleLine = true,
                            isError = !endValid || poolError != null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    poolError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = leaseText,
                            onValueChange = { leaseText = it.filter(Char::isDigit).take(5) },
                            label = { Text(loc("Lease time (300–86400s)", "Kira süresi (300–86400 sn)", "租约时间（300–86400 秒）")) },
                            singleLine = true,
                            isError = leaseVal == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = dnsServer,
                            onValueChange = { dnsServer = it.trim().take(15) },
                            label = { Text(loc("Advertised DNS", "Dağıtılacak DNS", "通告 DNS")) },
                            singleLine = true,
                            isError = !dnsValid,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(loc("Static IP reservations (${reservations.size})", "Sabit IP rezervasyonları (${reservations.size})", "静态 IP 保留地址 (${reservations.size})"), style = MaterialTheme.typography.titleSmallEmphasized, modifier = Modifier.weight(1f))
                TextButton(onClick = { showAdd = !showAdd }, shapes = ButtonDefaults.shapes()) { Text(if (showAdd) loc("Hide", "Gizle", "隐藏") else loc("+ Reservation", "+ Rezervasyon", "+ 保留地址")) }
            }
            reservations.forEachIndexed { idx, r ->
                val resolvedTitle = r.hostname.ifBlank { deviceNames[r.mac.lowercase()].orEmpty() }.ifBlank { r.mac }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(resolvedTitle, style = MaterialTheme.typography.bodyMediumEmphasized)
                        Text("${r.mac} → ${r.ipv4}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(
                        onClick = {
                            val removed = reservations[idx]
                            val removeAt = idx
                            reservations = reservations.toMutableList().also { it.removeAt(idx) }
                            onUndoFeedback(loc("DHCP reservation removed.", "DHCP rezervasyonu silindi.", "DHCP 保留地址已删除。")) {
                                if (reservations.none { it.mac.equals(removed.mac, true) }) {
                                    reservations = reservations.toMutableList().also { it.add(removeAt.coerceAtMost(it.size), removed) }
                                }
                            }
                        },
                        enabled = !isApplying,
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(loc("Delete", "Sil", "删除"), color = MaterialTheme.colorScheme.error) }
                }
            }
            ExpressiveExpandable(visible = showAdd, verticalSpacing = 0.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val dhcpClientOptions = remember(clients, deviceNames, status?.dhcpLeases) {
                        buildDevicePickerOptions(
                            clients = clients,
                            deviceNames = deviceNames,
                            dhcpLeases = status?.dhcpLeases.orEmpty(),
                            includeAllDeviceNames = true,
                        )
                    }
                    if (dhcpClientOptions.isNotEmpty()) {
                        ExpressiveDeviceSinglePicker(
                            title = loc("Pick known device", "Bilinen cihaz seç", "选择已知设备"),
                            options = dhcpClientOptions,
                            selectedId = resMac.takeIf { it.isNotBlank() },
                            enabled = !isApplying,
                            onSelect = { opt ->
                                val m = opt.id
                                val client = clients.firstOrNull { it.mac.equals(m, ignoreCase = true) }
                                val lease = status?.dhcpLeases?.firstOrNull { it.mac.equals(m, ignoreCase = true) }
                                resMac = m
                                if (resIp.isBlank()) resIp = client?.address?.takeIf(NetworkPolicyManager::isValidDnsIpv4) ?: lease?.ipv4.orEmpty()
                                if (resHost.isBlank()) resHost = deviceNames[m].orEmpty().ifBlank { lease?.hostname.orEmpty() }
                            },
                        )
                    }
                    OutlinedTextField(value = resMac, onValueChange = { resMac = it.trim().take(17) }, label = { Text(loc("MAC address", "MAC adresi", "MAC 地址")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = resIp, onValueChange = { resIp = it.trim().take(15) }, label = { Text(loc("Static IPv4", "Sabit IPv4", "静态 IPv4")) }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = resHost, onValueChange = { resHost = it.trim().take(32) }, label = { Text(loc("Device name", "Cihaz adı", "设备名称")) }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    FilledTonalButton(
                        onClick = {
                            val m = resMac.lowercase().trim()
                            reservations = reservations.filterNot { it.mac.equals(m, true) || it.ipv4 == resIp.trim() } +
                                NetworkPolicyManager.DhcpReservation(m, resIp.trim(), resHost.trim())
                            resMac = ""; resIp = ""; resHost = ""; showAdd = false
                        },
                        enabled = !isApplying && resValid,
                        modifier = Modifier.fillMaxWidth(),
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(loc("Add to list (save below)", "Listeye ekle (aşağıdan kaydet)", "添加到列表（在下方保存）")) }
                }
            }
            UnsavedChangesBanner(visible = hasUnsavedChanges, onDiscard = ::discardDhcpDraft)
            FilledTonalButton(
                onClick = {
                    val candidate = cur.copy(
                        enabled = enabled,
                        mode = mode,
                        customSubnet = customSubnet.trim(),
                        poolStart = poolStart.trim(),
                        poolEnd = poolEnd.trim(),
                        leaseSeconds = leaseVal ?: 3600,
                        dnsServer = dnsServer.trim(),
                        reservations = reservations,
                    )
                    val activatingDormantSubnet = (!cur.enabled || cur.mode != NetworkPolicyManager.DhcpMode.FULL) &&
                        candidate.customSubnet.isNotBlank()
                    val subnetValueChanged = candidate.customSubnet != cur.customSubnet &&
                        (candidate.customSubnet.isNotBlank() || cur.customSubnet.isNotBlank())
                    val subnetChanged = enabled && mode == NetworkPolicyManager.DhcpMode.FULL &&
                        (activatingDormantSubnet || subnetValueChanged)
                    if (subnetChanged) {
                        pendingSubnetChangePolicy = candidate
                    } else {
                        onSave(candidate)
                    }
                },
                enabled = !isApplying && subnetValid && startValid && endValid && poolError == null && dnsValid && leaseVal != null,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "保存中…") else loc("Save DHCP settings", "DHCP ayarlarını kaydet", "保存 DHCP 设置")) }
        }
    }
    pendingSubnetChangePolicy?.let { candidate ->
        val newGw = candidate.customSubnet.substringBefore('/').ifBlank { loc("default hotspot IP", "varsayılan hotspot IP'si", "默认热点 IP") }
        AlertDialog(
            onDismissRequest = { pendingSubnetChangePolicy = null },
            title = { Text(loc("Change hotspot subnet?", "Hotspot alt ağı değiştirilsin mi?", "更改热点子网？")) },
            text = {
                Text(
                    loc(
                        "Changing the DHCP subnet requires connected Wi-Fi clients to renew their IP lease on the new gateway ($newGw). Active LAN/Web Panel sessions on the old IP will disconnect.",
                        "DHCP alt ağını değiştirmek, bağlı Wi-Fi cihazlarının yeni ağ geçidi ($newGw) üzerinden yeniden IP almasını gerektirir. Eski IP üzerindeki yerel/Web Panel oturumları kesilir.",
                        "更改 DHCP 子网需要已连接的 Wi-Fi 设备从新网关（$newGw）重新获取 IP 租约，旧 IP 上的会话将断开。",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingSubnetChangePolicy = null
                        onSave(candidate)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Apply subnet", "Alt ağı uygula", "应用子网")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingSubnetChangePolicy = null }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DhcpLeasesSection(
    leases: List<NetworkPolicyManager.DhcpLeaseInfo>,
    deviceNames: Map<String, String> = emptyMap(),
    reservations: List<NetworkPolicyManager.DhcpReservation> = emptyList(),
    isApplying: Boolean = false,
    onReserveLease: ((NetworkPolicyManager.DhcpLeaseInfo) -> Unit)? = null,
) {
    val reservedMacs = remember(reservations) { reservations.map { it.mac.lowercase() }.toSet() }
    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (leases.isEmpty()) {
                Text(
                    loc(
                        "No active DHCP leases found. They appear here as Android network_stack assigns leases.",
                        "Aktif DHCP kirası kaydı bulunamadı. Android network_stack yeni kira verdikçe burada görünür.",
                        "未找到活跃的 DHCP 租约。Android network_stack 分配租约后会显示在此处。",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                leases.forEach { lease ->
                    val macKey = lease.mac.lowercase()
                    val displayTitle = deviceNames[macKey]?.takeIf(String::isNotBlank)
                        ?: lease.hostname.takeIf(String::isNotBlank)
                        ?: lease.mac
                    val isReserved = macKey in reservedMacs
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(displayTitle, style = MaterialTheme.typography.bodyMediumEmphasized)
                            Text(
                                "${lease.ipv4} · ${lease.mac}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isReserved) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                                Text(
                                    loc("Static", "Sabit IP", "已保留"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        } else if (onReserveLease != null) {
                            TextButton(
                                onClick = { onReserveLease(lease) },
                                enabled = !isApplying,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(loc("Make static", "Sabit IP yap", "设为静态 IP"))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun NetworkToolsSection(
    clients: List<HotspotClient>,
    deviceNames: Map<String, String>,
    hotspotInterfaceName: String?,
    onLogAction: (String, String, Boolean) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hostInput by rememberSaveable { mutableStateOf("1.1.1.1") }
    var macInput by rememberSaveable { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf<String?>(null) }
    var toolResult by remember { mutableStateOf<NetworkToolsManager.ToolResult?>(null) }

    val validHost = NetworkToolsManager.isValidHost(hostInput)
    val validMac = NetworkToolsManager.isValidMac(macInput)
    val wolDeviceOptions = remember(clients, deviceNames, macInput) {
        buildDevicePickerOptions(
            clients = clients,
            deviceNames = deviceNames,
            extraMacs = listOfNotNull(macInput.takeIf { it.isNotBlank() && validMac }),
            includeAllDeviceNames = true,
        )
    }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(loc("Connectivity and route test", "Bağlantı ve rota testi", "连通性与路由测试"), style = MaterialTheme.typography.titleMediumEmphasized)
            OutlinedTextField(
                value = hostInput,
                onValueChange = { hostInput = it.trim().take(128) },
                label = { Text(loc("Target domain or IP", "Hedef alan adı veya IP", "目标域名或 IP")) },
                singleLine = true,
                isError = hostInput.isNotBlank() && !validHost,
                modifier = Modifier.fillMaxWidth(),
            )
            ExpressiveActionButtonGroup(
                options = listOf("ping" to "Ping", "traceroute" to "Traceroute", "dns" to loc("DNS Lookup", "DNS Sorgula", "DNS 查询")),
                label = { it.second },
                enabled = !isRunning && validHost,
                onClick = { (toolKey, toolTitle) ->
                    scope.launch {
                        isRunning = true
                        activeTool = toolTitle
                        toolResult = when (toolKey) {
                            "ping" -> NetworkToolsManager.ping(hostInput)
                            "traceroute" -> NetworkToolsManager.traceroute(hostInput)
                            else -> NetworkToolsManager.dnsLookup(hostInput)
                        }
                        isRunning = false
                        activeTool = null
                    }
                },
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(loc("Wake-on-LAN (Wake device)", "Wake-on-LAN (Cihaz uyandır)", "Wake-on-LAN（唤醒设备）"), style = MaterialTheme.typography.titleMediumEmphasized)
            OutlinedTextField(
                value = macInput,
                onValueChange = { macInput = it.trim().lowercase().take(17) },
                label = { Text(loc("Target MAC (aa:bb:cc:dd:ee:ff)", "Hedef MAC (aa:bb:cc:dd:ee:ff)", "目标 MAC (aa:bb:cc:dd:ee:ff)")) },
                singleLine = true,
                isError = macInput.isNotBlank() && !validMac,
                modifier = Modifier.fillMaxWidth(),
            )
            if (wolDeviceOptions.isNotEmpty()) {
                ExpressiveDeviceSinglePicker(
                    title = loc("Fill MAC from known device", "Kayıtlı cihazdan MAC seç", "从已知设备填充 MAC"),
                    options = wolDeviceOptions,
                    selectedId = wolDeviceOptions.firstOrNull { it.id.equals(macInput, ignoreCase = true) }?.id.orEmpty(),
                    enabled = !isRunning,
                    allOptionLabel = loc("Manual MAC entry", "Manuel MAC girişi", "手动输入 MAC"),
                    onSelect = { opt ->
                        if (opt.id.isNotBlank()) macInput = opt.id.lowercase()
                    },
                )
            }
            FilledTonalButton(
                onClick = {
                    scope.launch {
                        isRunning = true
                        activeTool = "Wake-on-LAN"
                        val res = NetworkToolsManager.sendWakeOnLan(macInput, hotspotInterfaceName)
                        toolResult = res
                        onLogAction("Wake-on-LAN", "${macInput.lowercase()} · ${res.summary}", res.ok)
                        onFeedback(res.summary, !res.ok)
                        isRunning = false
                        activeTool = null
                    }
                },
                enabled = !isRunning && validMac,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(loc("Wake (WoL)", "Uyandır (WoL)", "唤醒 (WoL)")) }

            if (isRunning) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoadingIndicator()
                    Text(loc("${activeTool ?: "Tool"} running…", "${activeTool ?: "Araç"} çalışıyor…", "${activeTool ?: "工具"}运行中…"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            toolResult?.let { res ->
                val copyPayload = res.output.ifBlank { res.summary }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (res.ok) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.errorContainer,
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                res.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (res.ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "${res.durationMs} ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (res.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onErrorContainer,
                                )
                                if (copyPayload.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText(res.title, copyPayload))
                                            onFeedback(loc("Diagnostic output copied.", "Tanılama çıktısı kopyalandı.", "诊断输出已复制。"), false)
                                        },
                                        modifier = Modifier.size(36.dp),
                                        shapes = IconButtonDefaults.shapes(),
                                    ) {
                                        Icon(
                                            Icons.Outlined.ContentCopy,
                                            contentDescription = loc("Copy output", "Çıktıyı kopyala", "复制输出"),
                                            modifier = Modifier.size(16.dp),
                                            tint = if (res.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            res.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (res.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onErrorContainer,
                        )
                        if (res.output.isNotBlank()) {
                            SelectionContainer {
                                Text(
                                    res.output,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = if (res.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun LiveConnectionsScreen(
    clients: List<HotspotClient>,
    deviceNames: Map<String, String>,
    onLogAction: (String, String, Boolean) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<ConntrackManager.ConntrackSnapshot?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var autoRefresh by remember { mutableStateOf(true) }
    var killingKey by remember { mutableStateOf<String?>(null) }
    var protoFilter by remember { mutableStateOf("all") }
    var macFilter by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }

    suspend fun refreshOnce() {
        isLoading = true
        snapshot = ConntrackManager.fetch(clientMac = macFilter.ifBlank { null })
        isLoading = false
    }

    LaunchedEffect(autoRefresh, macFilter) {
        refreshOnce()
        if (autoRefresh) {
            while (true) {
                delay(3_000L)
                snapshot = ConntrackManager.fetch(clientMac = macFilter.ifBlank { null })
            }
        }
    }

    val allEntries = snapshot?.entries.orEmpty()
    val filtered = remember(allEntries, protoFilter, query, deviceNames) {
        val q = query.trim().lowercase()
        allEntries.filter { entry ->
            val protoOk = protoFilter == "all" || entry.protocol.equals(protoFilter, ignoreCase = true)
            val queryOk = if (q.isEmpty()) true else {
                val label = deviceNames[entry.clientMac].orEmpty().lowercase()
                q in entry.dstIp || q in entry.srcIp || q in entry.dstPort.toString() ||
                    q in (entry.serviceLabel()?.lowercase().orEmpty()) || q in label
            }
            protoOk && queryOk
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val horizontalMargin = if (LocalConfiguration.current.screenWidthDp >= 600) 24.dp else 16.dp
    Column(modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        TopAppBar(
            title = { Text(loc("Live connections", "Canlı bağlantılar", "实时连接")) },
            navigationIcon = {
                IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = loc("Back", "Geri", "返回"))
                }
            },
            actions = {
                FilledTonalIconToggleButton(
                    checked = autoRefresh,
                    onCheckedChange = { autoRefresh = it },
                    shapes = IconButtonDefaults.toggleableShapes(),
                ) {
                    Icon(
                        if (autoRefresh) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (autoRefresh) {
                            loc("Pause 3s auto-refresh", "3 sn otomatik yenilemeyi duraklat", "暂停 3 秒自动刷新")
                        } else {
                            loc("Resume 3s auto-refresh", "3 sn otomatik yenilemeyi sürdür", "恢复 3 秒自动刷新")
                        },
                    )
                }
                IconButton(
                    onClick = { scope.launch { refreshOnce() } },
                    enabled = !isLoading,
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = loc("Refresh", "Yenile", "刷新"))
                }
            },
            scrollBehavior = scrollBehavior,
        )

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = horizontalMargin, end = horizontalMargin, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item(key = "conntrack_filters", contentType = "filters") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    snapshot?.takeIf { it.ok }?.let { snap ->
                        val refreshNote = if (autoRefresh) loc(" · Auto 3s", " · Otomatik 3 sn", " · 自动 3 秒") else loc(" · Paused", " · Duraklatıldı", " · 已暂停")
                        val summary = loc("${snap.totalCount} active flows", "${snap.totalCount} aktif akış", "${snap.totalCount} 条活跃流") +
                            (if (snap.hotspotInterface.isNotBlank()) " · ${snap.hotspotInterface}" else "") +
                            refreshNote
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ExpressiveSearchField(
                        value = query,
                        onValueChange = { query = it.take(64) },
                        placeholder = loc("Search IP, port, service, or device", "IP, port, servis veya cihaz ara", "搜索 IP、端口、服务或设备"),
                    )
                    val protoOptions = listOf("all" to loc("All", "Tümü", "全部"), "tcp" to "TCP", "udp" to "UDP")
                    ConnectedChoiceButtonGroup(
                        options = protoOptions,
                        selected = protoOptions.firstOrNull { (key, _) -> protoFilter == key },
                        label = { it.second },
                        onSelect = { (key, _) -> protoFilter = key },
                    )
                    if (clients.isNotEmpty()) {
                        val clientFilterOptions = remember(clients, deviceNames, macFilter) {
                            buildDevicePickerOptions(
                                clients = clients,
                                deviceNames = deviceNames,
                                extraMacs = listOfNotNull(macFilter.takeIf { it.isNotBlank() }),
                            )
                        }
                        ExpressiveDeviceSinglePicker(
                            title = loc("Filter by device", "Cihaza göre filtrele", "按设备筛选"),
                            options = clientFilterOptions,
                            selectedId = macFilter,
                            allOptionLabel = loc("All devices", "Tüm cihazlar", "所有设备"),
                            onSelect = { macFilter = it.id },
                        )
                    }
                }
            }

            if (isLoading && snapshot == null) {
                item(key = "conntrack_loading") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LoadingIndicator()
                        Text(
                            loc("Loading live connections…", "Canlı bağlantılar yükleniyor…", "正在加载实时连接…"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (snapshot?.ok == false) {
                item(key = "conntrack_error") {
                    EmptyState(
                        icon = Icons.Outlined.Hub,
                        title = loc("Could not fetch connections", "Bağlantı listesi alınamadı", "无法获取连接"),
                        body = snapshot?.error ?: loc("Root access or pocketd service required.", "Root erişimi veya pocketd servisi gerekli.", "需要 root 权限或 pocketd 服务。"),
                    )
                }
            }

            if (snapshot?.ok == true && filtered.isEmpty()) {
                item(key = "conntrack_empty") {
                    EmptyState(
                        icon = Icons.Outlined.Hub,
                        title = loc("No active connections", "Aktif bağlantı yok", "没有活跃连接"),
                        body = loc("No active IPv4 flows match the filter.", "Filtreye uyan aktif IPv4 akışı bulunamadı.", "没有符合筛选条件的活跃 IPv4 流。"),
                    )
                }
            }

            itemsIndexed(
                items = filtered,
                key = { _, it -> "${it.protocol}-${it.srcIp}:${it.srcPort}-${it.dstIp}:${it.dstPort}" },
                contentType = { _, _ -> "conntrack_row" },
            ) { idx, entry ->
                val flowKey = "${entry.protocol}-${entry.srcIp}:${entry.srcPort}-${entry.dstIp}:${entry.dstPort}"
                val devName = deviceNames[entry.clientMac]
                    ?: clients.firstOrNull { it.mac.equals(entry.clientMac, ignoreCase = true) }?.displayName
                    ?: entry.srcIp
                val service = entry.serviceLabel()
                val trafficLine = if (entry.totalBytes > 0L) {
                    "↓ ${formatBytes(entry.rxBytes)} · ↑ ${formatBytes(entry.txBytes)}"
                } else {
                    loc("TTL ${entry.ttlSeconds}s", "TTL ${entry.ttlSeconds} sn", "TTL ${entry.ttlSeconds} 秒")
                }
                SegmentedListItem(
                    modifier = Modifier.animateItem(),
                    shapes = ListItemDefaults.segmentedShapes(index = idx, count = filtered.size),
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    supportingContent = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "$devName · ${entry.protocol.uppercase()} · ${entry.state}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                trafficLine,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    trailingContent = {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    killingKey = flowKey
                                    val res = ConntrackManager.kill(entry)
                                    onFeedback(res.message, !res.success)
                                    onLogAction(
                                        loc("Kill connection", "Bağlantı kesme", "断开连接"),
                                        "${entry.protocol.uppercase()} $devName → ${entry.dstIp}:${entry.dstPort} · ${res.message}",
                                        res.success,
                                    )
                                    killingKey = null
                                    refreshOnce()
                                }
                            },
                            enabled = killingKey == null,
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(if (killingKey == flowKey) "…" else loc("Kill", "Kes", "断开"), color = MaterialTheme.colorScheme.error)
                        }
                    },
                ) {
                    Text(
                        "${entry.dstIp}:${entry.dstPort}" + (service?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.titleSmallEmphasized.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AlertPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.AlertPolicy) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val current = networkState?.alerts ?: NetworkPolicyManager.AlertPolicy()
    var enabled by rememberSaveable(current.enabled) { mutableStateOf(current.enabled) }
    var webhookUrl by rememberSaveable(current.webhookUrl) { mutableStateOf(current.webhookUrl) }
    var notifyQuota80 by rememberSaveable(current.notifyQuota80) { mutableStateOf(current.notifyQuota80) }
    var notifyQuota100 by rememberSaveable(current.notifyQuota100) { mutableStateOf(current.notifyQuota100) }
    var notifyUnknown by rememberSaveable(current.notifyUnknownClient) { mutableStateOf(current.notifyUnknownClient) }
    var notifyFailover by rememberSaveable(current.notifyWanFailover) { mutableStateOf(current.notifyWanFailover) }
    var isTesting by remember { mutableStateOf(false) }
    var alertsSnap by remember { mutableStateOf<AlertManager.AlertsSnapshot?>(null) }
    var showFeed by rememberSaveable { mutableStateOf(false) }
    val hasUnsavedChanges = enabled != current.enabled ||
        webhookUrl.trim() != current.webhookUrl ||
        notifyQuota80 != current.notifyQuota80 ||
        notifyQuota100 != current.notifyQuota100 ||
        notifyUnknown != current.notifyUnknownClient ||
        notifyFailover != current.notifyWanFailover
    LaunchedEffect(hasUnsavedChanges) { onDirtyChange(hasUnsavedChanges) }

    fun discardAlertDraft() {
        enabled = current.enabled
        webhookUrl = current.webhookUrl
        notifyQuota80 = current.notifyQuota80
        notifyQuota100 = current.notifyQuota100
        notifyUnknown = current.notifyUnknownClient
        notifyFailover = current.notifyWanFailover
    }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Send events via webhook", "Webhook ile olay gönder", "通过 Webhook 发送事件"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        loc(
                            "Pushes JSON notifications to Discord, Slack, ntfy, or a custom HTTP endpoint. Selected events below are always logged locally even when Webhook is off.",
                            "Discord, Slack, ntfy veya özel HTTP uç noktasına JSON bildirimi gönderir. Aşağıda seçilen olaylar Webhook kapalıyken de yerel geçmişe ve bildirimlere kaydedilir.",
                            "向 Discord、Slack、ntfy 或自定义 HTTP 端点发送 JSON 通知。即使关闭 Webhook，下方选中的事件也始终记录在本地。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            ExpressiveExpandable(visible = enabled, verticalSpacing = 8.dp) {
                OutlinedTextField(
                    value = webhookUrl,
                    onValueChange = { webhookUrl = it.trim().take(512) },
                    label = { Text(loc("Webhook URL (https://...)", "Webhook URL (https://...)", "Webhook URL（https://...）")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isTesting = true
                            val res = AlertManager.testWebhook(webhookUrl)
                            onFeedback(res.message, !res.success)
                            isTesting = false
                        }
                    },
                    enabled = !isTesting && webhookUrl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(if (isTesting) loc("Sending…", "Gönderiliyor…", "发送中…") else loc("Send test webhook", "Test webhook gönder", "发送测试 Webhook")) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                loc("Monitored events", "İzlenen olaylar", "监控事件"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val eventRows = listOf(
                Triple(notifyQuota80, loc("Quota 80% alert", "Kota %80 uyarısı", "配额达到 80% 时提醒")) { v: Boolean -> notifyQuota80 = v },
                Triple(notifyQuota100, loc("Quota 100% reached alert", "Kota %100 doldu uyarısı", "配额达到 100% 时提醒")) { v: Boolean -> notifyQuota100 = v },
                Triple(notifyUnknown, loc("Unknown new device", "Bilinmeyen yeni cihaz", "未知新设备")) { v: Boolean -> notifyUnknown = v },
                Triple(notifyFailover, loc("WAN failover / recovery", "WAN failover / kurtarma", "WAN 故障切换 / 恢复")) { v: Boolean -> notifyFailover = v },
            )
            eventRows.forEach { (checked, label, setter) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .toggleable(
                            value = checked,
                            enabled = !isApplying,
                            role = Role.Checkbox,
                            onValueChange = setter,
                        )
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(checked = checked, onCheckedChange = null, enabled = !isApplying)
                    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
            UnsavedChangesBanner(visible = hasUnsavedChanges, onDiscard = ::discardAlertDraft)
            FilledTonalButton(
                onClick = {
                    onSave(
                        NetworkPolicyManager.AlertPolicy(
                            enabled = enabled,
                            webhookUrl = webhookUrl.trim(),
                            notifyQuota80 = notifyQuota80,
                            notifyQuota100 = notifyQuota100,
                            notifyUnknownClient = notifyUnknown,
                            notifyWanFailover = notifyFailover,
                        ),
                    )
                },
                enabled = !isApplying && (!enabled || webhookUrl.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "保存中…") else loc("Save alert settings", "Bildirim ayarlarını kaydet", "保存提醒设置")) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(loc("Recent alert events", "Son uyarı olayları", "最近提醒事件"), style = MaterialTheme.typography.titleSmallEmphasized)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showFeed = true
                            scope.launch { alertsSnap = AlertManager.fetch() }
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(loc("Refresh", "Yenile", "刷新")) }
                    if (showFeed) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    val res = AlertManager.clear()
                                    onFeedback(res.message, !res.success)
                                    alertsSnap = AlertManager.fetch()
                                }
                            },
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(loc("Clear", "Temizle", "清除")) }
                    }
                }
            }
            if (showFeed) {
                val snap = alertsSnap
                when {
                    snap == null -> Text(loc("Loading…", "Yükleniyor…", "加载中…"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    !snap.ok -> Text(snap.error ?: loc("Unable to read", "Okunamadı", "无法读取"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    snap.entries.isEmpty() -> Text(loc("No alerts recorded yet.", "Henüz kaydedilen bir uyarı yok.", "暂无提醒记录。"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> snap.entries.take(15).forEach { ev ->
                        val timeSuffix = if (ev.timestampMillis > 0L) " · ${formatRelativeLastSeen(ev.timestampMillis)}" else ""
                        val webhookSuffix = when {
                            ev.webhookSent -> " ✓"
                            ev.webhookError.isNotBlank() -> loc(" · Webhook error: ${ev.webhookError}", " · Webhook hata: ${ev.webhookError}", " · Webhook 错误：${ev.webhookError}")
                            else -> ""
                        }
                        Text(
                            "${ev.title} · ${ev.message}$timeSuffix$webhookSuffix",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ev.severity == "error" || ev.webhookError.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private data class GroupEditorDraft(
    val name: String,
    val downText: String,
    val upText: String,
    val schedEnabled: Boolean,
    val schedMode: String,
    val schedStart: String,
    val schedEnd: String,
    val schedDays: String,
    val schedThrottleText: String,
    val dnsMode: NetworkPolicyManager.DnsClientMode,
    val dnsServerText: String,
    val bypassAdBlock: Boolean,
    val bypassSafeSearch: Boolean,
    val forceSafeSearch: Boolean,
    val extraCats: Set<String>,
    val disabledCats: Set<String>,
    val qosPriority: NetworkPolicyManager.QosPriority,
    val selectedMembers: Set<String>,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun DeviceGroupsSection(
    networkState: NetworkPolicyManager.NetworkState?,
    clients: List<HotspotClient>,
    deviceNames: Map<String, String>,
    speedUnit: SpeedUnit = SpeedUnit.MBPS,
    isApplying: Boolean,
    onSave: (List<NetworkPolicyManager.DeviceGroup>) -> Unit,
    onFeedback: (String, Boolean) -> Unit = { _, _ -> },
) {
    val savedGroups = networkState?.groups.orEmpty()
    val status = networkState?.status
    val scope = rememberCoroutineScope()
    var editingGroupId by remember { mutableStateOf<String?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var templateMenuExpanded by remember { mutableStateOf(false) }
    var attemptedSave by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var initialDraft by remember { mutableStateOf<GroupEditorDraft?>(null) }

    var nameText by remember { mutableStateOf("") }
    var downText by remember { mutableStateOf(formatSpeedLimitInput(0, speedUnit)) }
    var upText by remember { mutableStateOf(formatSpeedLimitInput(0, speedUnit)) }
    var schedEnabled by remember { mutableStateOf(false) }
    var schedMode by remember { mutableStateOf("block") }
    var schedStart by remember { mutableStateOf("22:00") }
    var schedEnd by remember { mutableStateOf("07:00") }
    var schedDays by remember { mutableStateOf("1234567") }
    var schedThrottleText by remember { mutableStateOf(formatSpeedLimitInput(1, speedUnit)) }
    var dnsMode by remember { mutableStateOf(NetworkPolicyManager.DnsClientMode.INHERIT) }
    var dnsServerText by remember { mutableStateOf("") }
    var grpBypassAdBlock by remember { mutableStateOf(false) }
    var grpBypassSafeSearch by remember { mutableStateOf(false) }
    var grpForceSafeSearch by remember { mutableStateOf(false) }
    var grpExtraCats by remember { mutableStateOf(setOf<String>()) }
    var grpDisabledCats by remember { mutableStateOf(setOf<String>()) }
    var qosPrio by remember { mutableStateOf(NetworkPolicyManager.QosPriority.NORMAL) }
    var selectedMembers by remember { mutableStateOf(setOf<String>()) }
    var pendingDeleteGroup by remember { mutableStateOf<NetworkPolicyManager.DeviceGroup?>(null) }
    var lastGroupSpeedUnit by remember { mutableStateOf(speedUnit) }
    LaunchedEffect(speedUnit) {
        if (lastGroupSpeedUnit != speedUnit) {
            val prev = lastGroupSpeedUnit
            lastGroupSpeedUnit = speedUnit
            val nextDown = parseSpeedLimitToMbps(downText, prev, 0, 1000)?.let { formatSpeedLimitInput(it, speedUnit) } ?: downText
            val nextUp = parseSpeedLimitToMbps(upText, prev, 0, 1000)?.let { formatSpeedLimitInput(it, speedUnit) } ?: upText
            val nextThr = parseSpeedLimitToMbps(schedThrottleText, prev, 1, 1000)?.let { formatSpeedLimitInput(it, speedUnit) } ?: schedThrottleText
            downText = nextDown
            upText = nextUp
            schedThrottleText = nextThr
            initialDraft = initialDraft?.let { init ->
                init.copy(
                    downText = parseSpeedLimitToMbps(init.downText, prev, 0, 1000)?.let { formatSpeedLimitInput(it, speedUnit) } ?: init.downText,
                    upText = parseSpeedLimitToMbps(init.upText, prev, 0, 1000)?.let { formatSpeedLimitInput(it, speedUnit) } ?: init.upText,
                    schedThrottleText = parseSpeedLimitToMbps(init.schedThrottleText, prev, 1, 1000)?.let { formatSpeedLimitInput(it, speedUnit) } ?: init.schedThrottleText,
                )
            }
        }
    }

    val knownDevices = remember(clients, deviceNames, savedGroups, selectedMembers) {
        buildDevicePickerOptions(
            clients = clients,
            deviceNames = deviceNames,
            extraMacs = savedGroups.flatMap { it.members } + selectedMembers,
            includeAllDeviceNames = true,
        )
    }

    fun slugifyGroupId(raw: String): String {
        val map = mapOf('ç' to 'c', 'ğ' to 'g', 'ı' to 'i', 'ö' to 'o', 'ş' to 's', 'ü' to 'u')
        val clean = raw.lowercase().map { map[it] ?: it }.joinToString("")
            .replace(Regex("[^a-z0-9_-]+"), "-")
            .trim('-')
            .take(32)
        return clean.ifBlank { "grup-${System.currentTimeMillis() % 10000}" }
    }

    fun buildDraftForGroup(group: NetworkPolicyManager.DeviceGroup?): GroupEditorDraft = GroupEditorDraft(
        name = group?.name.orEmpty(),
        downText = formatSpeedLimitInput((group?.downMbps ?: 0L).toInt(), speedUnit),
        upText = formatSpeedLimitInput((group?.upMbps ?: 0L).toInt(), speedUnit),
        schedEnabled = group?.schedule?.enabled == true,
        schedMode = group?.schedule?.mode?.takeIf { it == "block" || it == "throttle" } ?: "block",
        schedStart = group?.schedule?.startTime?.ifBlank { "22:00" } ?: "22:00",
        schedEnd = group?.schedule?.endTime?.ifBlank { "07:00" } ?: "07:00",
        schedDays = group?.schedule?.days?.ifBlank { "1234567" } ?: "1234567",
        schedThrottleText = formatSpeedLimitInput(group?.schedule?.throttleMbps ?: 1, speedUnit),
        dnsMode = group?.dnsMode ?: NetworkPolicyManager.DnsClientMode.INHERIT,
        dnsServerText = group?.dnsServer.orEmpty(),
        bypassAdBlock = group?.bypassAdBlock == true,
        bypassSafeSearch = group?.bypassSafeSearch == true,
        forceSafeSearch = group?.forceSafeSearch == true,
        extraCats = group?.extraCategories?.toSet().orEmpty(),
        disabledCats = group?.disabledCategories?.toSet().orEmpty(),
        qosPriority = group?.qosPriority ?: NetworkPolicyManager.QosPriority.NORMAL,
        selectedMembers = group?.members?.map { it.lowercase() }?.toSet().orEmpty(),
    )

    fun openEditor(group: NetworkPolicyManager.DeviceGroup?, asNewTemplate: Boolean = false) {
        val draft = buildDraftForGroup(group)
        editingGroupId = if (asNewTemplate) null else group?.id
        nameText = draft.name
        downText = draft.downText
        upText = draft.upText
        schedEnabled = draft.schedEnabled
        schedMode = draft.schedMode
        schedStart = draft.schedStart
        schedEnd = draft.schedEnd
        schedDays = draft.schedDays
        schedThrottleText = draft.schedThrottleText
        dnsMode = draft.dnsMode
        dnsServerText = draft.dnsServerText
        grpBypassAdBlock = draft.bypassAdBlock
        grpBypassSafeSearch = draft.bypassSafeSearch
        grpForceSafeSearch = draft.forceSafeSearch
        grpExtraCats = draft.extraCats
        grpDisabledCats = draft.disabledCats
        qosPrio = draft.qosPriority
        selectedMembers = draft.selectedMembers
        initialDraft = if (asNewTemplate) buildDraftForGroup(null) else draft
        attemptedSave = false
        showDiscardDialog = false
        showForm = true
    }

    fun openTemplate(tpl: NetworkPolicyManager.DeviceGroup) {
        val existing = savedGroups.firstOrNull { it.id == tpl.id }
        if (existing != null) {
            openEditor(existing)
            return
        }
        openEditor(tpl, asNewTemplate = true)
    }

    val downVal = parseSpeedLimitToMbps(downText, speedUnit, minMbps = 0, maxMbps = 1000)?.toLong()
    val upVal = parseSpeedLimitToMbps(upText, speedUnit, minMbps = 0, maxMbps = 1000)?.toLong()
    val throttleVal = parseSpeedLimitToMbps(schedThrottleText, speedUnit, minMbps = 1, maxMbps = 1000)
    val speedKeyboardType = if (speedUnit == SpeedUnit.MBS) KeyboardType.Decimal else KeyboardType.Number
    val dnsValid = dnsMode != NetworkPolicyManager.DnsClientMode.CUSTOM || NetworkPolicyManager.isValidDnsIpv4(dnsServerText)
    val schedTimesSame = schedStart.trim() == schedEnd.trim()
    val schedValid = !schedEnabled || (ClientSchedule.isValidClock(schedStart) && ClientSchedule.isValidClock(schedEnd) && !schedTimesSame && schedDays.isNotBlank() && (schedMode != "throttle" || throttleVal != null))
    val currentDraft = GroupEditorDraft(
        name = nameText,
        downText = downText,
        upText = upText,
        schedEnabled = schedEnabled,
        schedMode = schedMode,
        schedStart = schedStart,
        schedEnd = schedEnd,
        schedDays = schedDays,
        schedThrottleText = schedThrottleText,
        dnsMode = dnsMode,
        dnsServerText = dnsServerText,
        bypassAdBlock = grpBypassAdBlock,
        bypassSafeSearch = grpBypassSafeSearch,
        forceSafeSearch = grpForceSafeSearch,
        extraCats = grpExtraCats,
        disabledCats = grpDisabledCats,
        qosPriority = qosPrio,
        selectedMembers = selectedMembers,
    )
    val isDirty = initialDraft != null && currentDraft != initialDraft
    val requestDismiss: () -> Unit = {
        if (isDirty) showDiscardDialog = true else showForm = false
    }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            loc(
                "Use device groups to assign shared speed limits, schedules, DNS, and QoS priorities in bulk. Per-device settings always override group settings.",
                "Cihaz grupları ile ortak hız sınırı, zaman planı, DNS ve QoS önceliğini toplu olarak atayabilirsin. Bireysel cihaz ayarları her zaman grup ayarlarından önceliklidir.",
                "使用设备分组，可批量分配共享的限速、计划、DNS 和 QoS 优先级。单个设备的设置始终优先于分组设置。",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val statusText = when {
                status != null && status.groupsCount > 0 -> loc(
                    "Active: ${status.groupsCount} groups · ${status.groupMembersCount} assigned devices",
                    "Aktif: ${status.groupsCount} grup · ${status.groupMembersCount} atanmış cihaz",
                    "已启用：${status.groupsCount} 个分组 · 已分配 ${status.groupMembersCount} 台设备",
                )
                savedGroups.isNotEmpty() -> loc(
                    "${savedGroups.size} groups",
                    "${savedGroups.size} grup",
                    "${savedGroups.size} 个分组",
                )
                else -> loc("0 groups", "0 grup", "0 个分组")
            }
            val statusColor = if (status != null && status.groupsCount > 0) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text(
                statusText,
                style = MaterialTheme.typography.bodySmall,
                color = statusColor,
                modifier = Modifier.weight(1f),
            )
            Box {
                val arrowRotation by animateFloatAsState(
                    targetValue = if (templateMenuExpanded) 180f else 0f,
                    animationSpec = MotionScheme.standard().fastSpatialSpec(),
                    label = "group_template_arrow",
                )
                SplitButtonLayout(
                    leadingButton = {
                        SplitButtonDefaults.TonalLeadingButton(
                            onClick = { openEditor(null) },
                            enabled = !isApplying,
                        ) {
                            Icon(
                                Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(SplitButtonDefaults.leadingButtonIconSizeFor(SplitButtonDefaults.SmallContainerHeight)),
                            )
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(loc("New group", "Yeni grup", "新建分组"), maxLines = 1, softWrap = false)
                        }
                    },
                    trailingButton = {
                        SplitButtonDefaults.TonalTrailingButton(
                            checked = templateMenuExpanded,
                            onCheckedChange = { templateMenuExpanded = it },
                            enabled = !isApplying,
                            modifier = Modifier.semantics {
                                stateDescription = if (templateMenuExpanded) {
                                    loc("Expanded", "Açık", "已展开")
                                } else {
                                    loc("Collapsed", "Kapalı", "已收起")
                                }
                            },
                        ) {
                            Icon(
                                Icons.Outlined.KeyboardArrowDown,
                                contentDescription = loc("Quick templates", "Hazır şablonlar", "快捷模板"),
                                modifier = Modifier
                                    .size(SplitButtonDefaults.SmallTrailingButtonIconSize)
                                    .rotate(arrowRotation),
                            )
                        }
                    },
                )
                DropdownMenuPopup(
                    expanded = templateMenuExpanded,
                    onDismissRequest = { templateMenuExpanded = false },
                ) {
                    DropdownMenuGroup(
                        shapes = MenuDefaults.groupShape(index = 0, count = 1),
                    ) {
                        DropdownMenuItem(
                            onClick = {
                                templateMenuExpanded = false
                                openTemplate(
                                    NetworkPolicyManager.DeviceGroup(
                                        id = "cocuklar",
                                        name = loc("Kids", "Çocuklar", "儿童"),
                                        downMbps = 5L,
                                        upMbps = 2L,
                                        schedule = ClientSchedule(enabled = true, mode = "block", startTime = "22:00", endTime = "07:00", days = "1234567"),
                                        dnsMode = NetworkPolicyManager.DnsClientMode.INHERIT,
                                        forceSafeSearch = true,
                                        extraCategories = listOf("ads", "malware", "adult", "gambling"),
                                        qosPriority = NetworkPolicyManager.QosPriority.LOW,
                                    ),
                                )
                            },
                            text = { Text(loc("Kids", "Çocuklar", "儿童"), maxLines = 1, softWrap = false) },
                            supportingText = {
                                val kidsRate = "↓${formatSpeedLimitInput(5, speedUnit)}/↑${formatSpeedLimitInput(2, speedUnit)} ${speedUnit.label}"
                                Text(
                                    "$kidsRate · 22:00–07:00 · SafeSearch",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            shape = MenuDefaults.itemShape(index = 0, count = 3).shape,
                        )
                        DropdownMenuItem(
                            onClick = {
                                templateMenuExpanded = false
                                openTemplate(
                                    NetworkPolicyManager.DeviceGroup(
                                        id = "misafirler",
                                        name = loc("Guests", "Misafirler", "访客"),
                                        downMbps = 10L,
                                        upMbps = 5L,
                                        schedule = ClientSchedule(),
                                        dnsMode = NetworkPolicyManager.DnsClientMode.INHERIT,
                                        qosPriority = NetworkPolicyManager.QosPriority.LOW,
                                    ),
                                )
                            },
                            text = { Text(loc("Guests", "Misafirler", "访客"), maxLines = 1, softWrap = false) },
                            supportingText = {
                                val guestRate = "↓${formatSpeedLimitInput(10, speedUnit)}/↑${formatSpeedLimitInput(5, speedUnit)} ${speedUnit.label}"
                                Text(
                                    loc("$guestRate · Low QoS", "$guestRate · Düşük QoS", "$guestRate · 低 QoS"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            shape = MenuDefaults.itemShape(index = 1, count = 3).shape,
                        )
                        DropdownMenuItem(
                            onClick = {
                                templateMenuExpanded = false
                                openTemplate(
                                    NetworkPolicyManager.DeviceGroup(
                                        id = "is",
                                        name = loc("Work", "İş", "工作"),
                                        downMbps = 0L,
                                        upMbps = 0L,
                                        schedule = ClientSchedule(),
                                        dnsMode = NetworkPolicyManager.DnsClientMode.INHERIT,
                                        extraCategories = listOf("ads", "malware"),
                                        qosPriority = NetworkPolicyManager.QosPriority.HIGH,
                                    ),
                                )
                            },
                            text = { Text(loc("Work", "İş", "工作"), maxLines = 1, softWrap = false) },
                            supportingText = {
                                Text(
                                    loc("Unlimited · AdBlock · High QoS", "Limitsiz · AdBlock · Yüksek QoS", "不限速 · AdBlock · 高 QoS"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            shape = MenuDefaults.itemShape(index = 2, count = 3).shape,
                        )
                    }
                }
            }
        }
        if (savedGroups.isEmpty()) {
            Text(
                loc(
                    "No device groups configured yet. Create a group or choose a quick template above.",
                    "Henüz tanımlı cihaz grubu yok. Yukarıdan yeni grup oluşturabilir veya hazır şablon seçebilirsin.",
                    "尚未配置设备分组。可在上方新建分组或选择快捷模板。",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(modifier = Modifier.fillMaxWidth()) {
                savedGroups.forEachIndexed { idx, group ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    val summary = buildList {
                        if (group.downMbps > 0 || group.upMbps > 0) {
                            add("↓${formatSpeedLimitInput(group.downMbps.toInt(), speedUnit)}/↑${formatSpeedLimitInput(group.upMbps.toInt(), speedUnit)} ${speedUnit.label}")
                        }
                        if (group.schedule.enabled) {
                            val schedRate = if (group.schedule.mode == "block") loc("block", "engel", "阻断") else "${formatSpeedLimitInput(group.schedule.throttleMbps, speedUnit)} ${speedUnit.label}"
                            add("${group.schedule.startTime}–${group.schedule.endTime} $schedRate")
                        }
                        if (group.dnsMode == NetworkPolicyManager.DnsClientMode.CUSTOM) add("DNS ${group.dnsServer}")
                        if (group.dnsMode == NetworkPolicyManager.DnsClientMode.BYPASS) add(loc("DNS exempt", "DNS muaf", "DNS 直连"))
                        if (group.bypassAdBlock) add(loc("AdBlock off", "AdBlock muaf", "跳过 AdBlock"))
                        if (group.bypassSafeSearch) add(loc("SafeSearch off", "SafeSearch muaf", "跳过安全搜索"))
                        if (group.forceSafeSearch) add("SafeSearch")
                        summarizeCategoryOverrides(
                            group.extraCategories.toSet(),
                            group.disabledCategories.toSet(),
                            defaultLabel = "",
                        ).takeIf { it.isNotEmpty() }?.let { add(it) }
                        if (group.qosPriority != NetworkPolicyManager.QosPriority.NORMAL) add("QoS ${group.qosPriority.label}")
                    }.joinToString(" · ").ifBlank { loc("Default profile", "Varsayılan profil", "默认配置") }
                    val membersLine = if (group.members.isEmpty()) {
                        loc("0 devices", "0 cihaz", "0 台设备")
                    } else {
                        val memberNames = group.members.joinToString(", ") { deviceNames[it.lowercase()] ?: it }
                        loc("${group.members.size} devices · $memberNames", "${group.members.size} cihaz · $memberNames", "${group.members.size} 台设备 · $memberNames")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.extraSmall)
                            .clickable(enabled = !isApplying) { openEditor(group) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                membersLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                group.name,
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                summary,
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { pendingDeleteGroup = group },
                            enabled = !isApplying,
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = loc("Delete group", "Grubu sil", "删除分组"),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showForm) {
        val safeSearchConflict = grpForceSafeSearch && dnsMode != NetworkPolicyManager.DnsClientMode.INHERIT
        val memberSafeSearchConflict = (
            grpForceSafeSearch && (
                networkState?.dns?.clients.orEmpty().any { it.mode != NetworkPolicyManager.DnsClientMode.INHERIT && it.mac.lowercase() in selectedMembers } ||
                    networkState?.dns?.filter?.clientPolicies.orEmpty().any { it.bypassSafeSearch && it.mac.lowercase() in selectedMembers }
                )
            ) || (
            dnsMode != NetworkPolicyManager.DnsClientMode.INHERIT &&
                networkState?.dns?.filter?.clientPolicies.orEmpty().any { it.forceSafeSearch && it.mac.lowercase() in selectedMembers }
            )
        val anySafeSearchConflict = safeSearchConflict || memberSafeSearchConflict
        val isFormValid = nameText.isNotBlank() && downVal != null && upVal != null && dnsValid && schedValid && !anySafeSearchConflict
        val saveGroupAction: () -> Unit = saveGroup@{
            if (anySafeSearchConflict) return@saveGroup
            val id = editingGroupId ?: slugifyGroupId(nameText)
            val newGroup = NetworkPolicyManager.DeviceGroup(
                id = id,
                name = nameText.trim().ifBlank { id },
                members = selectedMembers.sorted(),
                downMbps = downVal ?: 0L,
                upMbps = upVal ?: 0L,
                schedule = ClientSchedule(
                    enabled = schedEnabled,
                    mode = schedMode,
                    startTime = schedStart.trim(),
                    endTime = schedEnd.trim(),
                    days = schedDays,
                    throttleMbps = throttleVal ?: 1,
                ),
                dnsMode = dnsMode,
                dnsServer = if (dnsMode == NetworkPolicyManager.DnsClientMode.CUSTOM) dnsServerText.trim() else "",
                qosPriority = qosPrio,
                bypassAdBlock = grpBypassAdBlock,
                bypassSafeSearch = grpBypassSafeSearch && !grpForceSafeSearch,
                forceSafeSearch = grpForceSafeSearch,
                extraCategories = grpExtraCats.sorted(),
                disabledCategories = grpDisabledCats.filterNot { it in grpExtraCats }.sorted(),
            )
            val updated = savedGroups.mapNotNull { existing ->
                if (existing.id == id) null
                else existing.copy(members = existing.members.filterNot { it.lowercase() in selectedMembers })
            } + newGroup
            onSave(updated)
            showForm = false
        }

        val editorScrollState = rememberScrollState()
        val isCompactDialog = LocalConfiguration.current.screenWidthDp < 600
        var pickingGroupStartClock by remember { mutableStateOf(false) }
        var pickingGroupEndClock by remember { mutableStateOf(false) }
        Dialog(
            onDismissRequest = requestDismiss,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = !isCompactDialog,
            ),
        ) {
            Scaffold(
                modifier = if (isCompactDialog) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .padding(24.dp)
                        .widthIn(max = 560.dp)
                        .heightIn(max = 760.dp)
                        .clip(MaterialTheme.shapes.extraLarge)
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        navigationIcon = {
                            IconButton(
                                onClick = requestDismiss,
                                shapes = IconButtonDefaults.shapes(),
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = loc("Close", "Kapat", "关闭"))
                            }
                        },
                        title = {
                            Text(
                                if (editingGroupId == null) loc("New device group", "Yeni cihaz grubu", "新建设备分组")
                                else loc("Edit group", "Grubu düzenle", "编辑分组"),
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        actions = {
                            TextButton(
                                onClick = {
                                    attemptedSave = true
                                    if (isFormValid) {
                                        saveGroupAction()
                                    } else {
                                        val errReason = when {
                                            nameText.isBlank() -> loc("Enter a group name.", "Bir grup adı girin.", "请输入分组名称。")
                                            downVal == null || upVal == null -> loc("Check download/upload speed limits.", "İndirme/yükleme hız sınırlarını kontrol edin.", "请检查下载/上传限速。")
                                            !schedValid -> loc("Check schedule times, days, or speed limit.", "Zaman planı saatlerini, günlerini veya hız sınırını kontrol edin.", "请检查计划时间、星期或限速。")
                                            !dnsValid -> loc("Enter a valid IPv4 DNS address.", "Geçerli bir IPv4 DNS adresi girin.", "请输入有效的 IPv4 DNS 地址。")
                                            else -> loc("Resolve SafeSearch / DNS conflicts below.", "Aşağıdaki SafeSearch / DNS çakışmasını giderin.", "请解决下方的安全搜索 / DNS 冲突。")
                                        }
                                        onFeedback(errReason, true)
                                        if (nameText.isBlank()) {
                                            scope.launch { editorScrollState.animateScrollTo(0) }
                                        }
                                    }
                                },
                                enabled = !isApplying,
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.padding(end = 8.dp),
                            ) {
                                Text(loc("Save", "Kaydet", "保存"), maxLines = 1, softWrap = false)
                            }
                        },
                    )
                },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .imePadding()
                        .verticalScroll(editorScrollState)
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 1) General & members
                    Text(
                        loc("General & members", "Genel ve üyeler", "常规与成员"),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedTextField(
                        value = nameText,
                        onValueChange = { nameText = it.take(32) },
                        label = { Text(loc("Group name", "Grup adı", "分组名称")) },
                        singleLine = true,
                        isError = attemptedSave && nameText.isBlank(),
                        supportingText = if (attemptedSave && nameText.isBlank()) {
                            { Text(loc("Enter a group name", "Bir grup adı gir", "请输入分组名称")) }
                        } else null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (knownDevices.isNotEmpty()) {
                        ExpressiveDeviceMultiPicker(
                            title = loc("Member devices", "Üye cihazlar", "成员设备"),
                            options = knownDevices,
                            selectedIds = selectedMembers,
                            onSelectionChange = { selectedMembers = it },
                            enabled = !isApplying,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    }
                    Text(
                        loc("QoS priority", "QoS önceliği", "QoS 优先级"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ConnectedChoiceButtonGroup(
                        options = NetworkPolicyManager.QosPriority.entries,
                        selected = qosPrio,
                        label = { it.label },
                        enabled = { !isApplying },
                        onSelect = { qosPrio = it },
                    )

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )

                    // 2) Speed & schedule
                    Text(
                        loc("Speed & schedule", "Hız ve zaman planı", "限速与计划"),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val maxHint = if (speedUnit == SpeedUnit.MBS) "0–125" else "0–1000"
                        OutlinedTextField(
                            value = downText,
                            onValueChange = { value ->
                                downText = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                                else value.filter(Char::isDigit).take(4)
                            },
                            label = { Text(loc("Download", "İndirme", "下载")) },
                            suffix = { Text(speedUnit.label) },
                            singleLine = true,
                            isError = downVal == null,
                            supportingText = if (downVal == null) {
                                { Text(maxHint) }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = upText,
                            onValueChange = { value ->
                                upText = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                                else value.filter(Char::isDigit).take(4)
                            },
                            label = { Text(loc("Upload", "Yükleme", "上传")) },
                            suffix = { Text(speedUnit.label) },
                            singleLine = true,
                            isError = upVal == null,
                            supportingText = if (upVal == null) {
                                { Text(maxHint) }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        loc("Enter 0 for unlimited speed.", "Limitsiz hız için 0 gir.", "输入 0 表示不限速。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SegmentedListItem(
                        selected = schedEnabled,
                        onClick = { schedEnabled = !schedEnabled },
                        enabled = !isApplying,
                        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                        leadingContent = {
                            Checkbox(
                                checked = schedEnabled,
                                onCheckedChange = null,
                                enabled = !isApplying,
                            )
                        },
                        supportingContent = {
                            Text(loc("Block or throttle during selected hours", "Belirli saatlerde engelle veya yavaşlat", "在选定时段内阻断或限速"))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(loc("Schedule", "Zaman planı", "计划"))
                    }
                    ExpressiveExpandable(visible = schedEnabled, verticalSpacing = 12.dp) {
                        ConnectedChoiceButtonGroup(
                            options = listOf("block", "throttle"),
                            selected = schedMode,
                            label = { if (it == "block") loc("Block", "Engelle", "阻断") else loc("Throttle", "Hızı düşür", "限速") },
                            enabled = { !isApplying },
                            onSelect = { schedMode = it },
                        )
                        val startInvalid = !ClientSchedule.isValidClock(schedStart)
                        val endInvalid = !ClientSchedule.isValidClock(schedEnd)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = schedStart,
                                onValueChange = { schedStart = it.filter { ch -> ch.isDigit() || ch == ':' }.take(5) },
                                label = { Text(loc("Start", "Başlangıç", "开始")) },
                                placeholder = { Text("22:00") },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { pickingGroupStartClock = true },
                                        enabled = !isApplying,
                                        shapes = IconButtonDefaults.shapes(),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Schedule,
                                            contentDescription = loc("Pick start time", "Başlangıç saati seç", "选择开始时间"),
                                        )
                                    }
                                },
                                singleLine = true,
                                isError = startInvalid || (attemptedSave && schedTimesSame),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = schedEnd,
                                onValueChange = { schedEnd = it.filter { ch -> ch.isDigit() || ch == ':' }.take(5) },
                                label = { Text(loc("End", "Bitiş", "结束")) },
                                placeholder = { Text("07:00") },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { pickingGroupEndClock = true },
                                        enabled = !isApplying,
                                        shapes = IconButtonDefaults.shapes(),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Schedule,
                                            contentDescription = loc("Pick end time", "Bitiş saati seç", "选择结束时间"),
                                        )
                                    }
                                },
                                singleLine = true,
                                isError = endInvalid || (attemptedSave && schedTimesSame),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (startInvalid || endInvalid) {
                            Text(
                                loc("Use HH:MM format (e.g. 22:00).", "SS:DD biçimi kullan (örn. 22:00).", "请使用 HH:MM 格式（例如 22:00）。"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else if (attemptedSave && schedTimesSame) {
                            Text(
                                loc("Start and end times must differ.", "Başlangıç ve bitiş saatleri farklı olmalı.", "开始时间与结束时间不能相同。"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (schedMode == "throttle") {
                            val thrHint = if (speedUnit == SpeedUnit.MBS) "0.2–125" else "1–1000"
                            OutlinedTextField(
                                value = schedThrottleText,
                                onValueChange = { value ->
                                    schedThrottleText = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                                    else value.filter(Char::isDigit).take(4)
                                },
                                label = { Text(loc("Speed limit", "Hız sınırı", "限速")) },
                                suffix = { Text(speedUnit.label) },
                                singleLine = true,
                                isError = throttleVal == null,
                                supportingText = if (throttleVal == null) {
                                    { Text(thrHint) }
                                } else null,
                                keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        val groupDayEntries = listOf(
                            '1' to loc("Mon", "Pzt", "周一"),
                            '2' to loc("Tue", "Sal", "周二"),
                            '3' to loc("Wed", "Çar", "周三"),
                            '4' to loc("Thu", "Per", "周四"),
                            '5' to loc("Fri", "Cum", "周五"),
                            '6' to loc("Sat", "Cmt", "周六"),
                            '7' to loc("Sun", "Paz", "周日"),
                        )
                        Text(
                            loc("Active days", "Aktif günler", "生效星期"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            groupDayEntries.forEach { (dayCode, dayLabel) ->
                                val selected = dayCode in schedDays
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        schedDays = if (selected) schedDays.filterNot { it == dayCode }
                                        else (schedDays + dayCode).toList().sorted().joinToString("")
                                    },
                                    enabled = !isApplying,
                                    label = { Text(dayLabel, maxLines = 1, softWrap = false) },
                                    leadingIcon = if (selected) {
                                        {
                                            Icon(
                                                Icons.Outlined.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                                            )
                                        }
                                    } else null,
                                )
                            }
                        }
                        if (attemptedSave && schedDays.isBlank()) {
                            Text(
                                loc("Select at least one active day.", "En az bir aktif gün seç.", "请至少选择一个生效星期。"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )

                    // 3) DNS & filtering
                    Text(
                        loc("DNS & filtering", "DNS ve filtreleme", "DNS 与过滤"),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        loc("DNS policy", "DNS politikası", "DNS 策略"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ConnectedChoiceButtonGroup(
                        options = NetworkPolicyManager.DnsClientMode.entries,
                        selected = dnsMode,
                        label = { it.shortLabel },
                        enabled = { !isApplying },
                        onSelect = { next ->
                            dnsMode = next
                            if (next != NetworkPolicyManager.DnsClientMode.INHERIT) {
                                grpForceSafeSearch = false
                            }
                        },
                    )
                    if (dnsMode == NetworkPolicyManager.DnsClientMode.CUSTOM) {
                        val showDnsError = !dnsValid && (attemptedSave || dnsServerText.isNotBlank())
                        OutlinedTextField(
                            value = dnsServerText,
                            onValueChange = { dnsServerText = it.trim().take(15) },
                            label = { Text(loc("DNS server (IPv4)", "DNS sunucusu (IPv4)", "DNS 服务器 (IPv4)")) },
                            placeholder = { Text("1.1.1.3") },
                            singleLine = true,
                            isError = showDnsError,
                            supportingText = if (showDnsError) {
                                { Text(loc("Enter a valid IPv4 address (e.g. 1.1.1.3).", "Geçerli bir IPv4 adresi gir (örn. 1.1.1.3).", "请输入有效的 IPv4 地址（例如 1.1.1.3）。")) }
                            } else null,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (dnsMode == NetworkPolicyManager.DnsClientMode.INHERIT) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                        ) {
                            SegmentedListItem(
                                selected = grpBypassAdBlock,
                                onClick = { grpBypassAdBlock = !grpBypassAdBlock },
                                enabled = !isApplying,
                                shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
                                colors = ListItemDefaults.segmentedColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                ),
                                leadingContent = {
                                    Checkbox(
                                        checked = grpBypassAdBlock,
                                        onCheckedChange = null,
                                        enabled = !isApplying,
                                    )
                                },
                                supportingContent = {
                                    Text(loc("Skip AdBlock filtering for group members", "Grup üyeleri için AdBlock filtresini atla", "为分组成员跳过 AdBlock 过滤"))
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(loc("Bypass AdBlock", "AdBlock Muaf", "跳过 AdBlock"))
                            }
                            ExpressiveCategoryOverridesPicker(
                                extraCategories = grpExtraCats,
                                disabledCategories = grpDisabledCats,
                                onChange = { ex, dis ->
                                    grpExtraCats = ex
                                    grpDisabledCats = dis
                                },
                                enabled = !isApplying,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
                            )
                        }
                        val grpSsChoices = listOf(
                            "default" to loc("Default", "Varsayılan", "默认"),
                            "force" to loc("Force", "Zorla", "强制"),
                            "bypass" to loc("Bypass", "Muaf", "跳过"),
                        )
                        val grpSsSelected = when {
                            grpForceSafeSearch -> "force"
                            grpBypassSafeSearch -> "bypass"
                            else -> "default"
                        }
                        Text(
                            "SafeSearch",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ConnectedChoiceButtonGroup(
                            options = grpSsChoices.map { it.first },
                            selected = grpSsSelected,
                            label = { k -> grpSsChoices.first { it.first == k }.second },
                            enabled = { !isApplying },
                            onSelect = { next ->
                                when (next) {
                                    "force" -> { grpForceSafeSearch = true; grpBypassSafeSearch = false }
                                    "bypass" -> { grpForceSafeSearch = false; grpBypassSafeSearch = true }
                                    else -> { grpForceSafeSearch = false; grpBypassSafeSearch = false }
                                }
                            },
                        )
                    } else {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                loc(
                                    "Local AdBlock and SafeSearch apply only in Global DNS mode.",
                                    "Yerel AdBlock ve SafeSearch yalnızca Genel DNS modunda geçerlidir.",
                                    "本地 AdBlock 和安全搜索仅在全局 DNS 模式下生效。",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                    if (safeSearchConflict) {
                        Text(
                            text = loc(
                                "Force SafeSearch requires Inherit DNS mode (uses local DNS filter).",
                                "SafeSearch Zorla için DNS modu Miras olmalıdır.",
                                "强制安全搜索需要继承 DNS 模式（使用本地 DNS 过滤器）。",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else if (memberSafeSearchConflict) {
                        Text(
                            text = loc(
                                "Selected member conflicts with SafeSearch enforcement (Custom/Bypass DNS, Bypass SafeSearch, or device Force SafeSearch).",
                                "Seçili üye SafeSearch zorlamasıyla çakışıyor (Özel/Doğrudan DNS, SafeSearch Muaf veya cihaz SafeSearch Zorla).",
                                "所选成员与安全搜索强制规则冲突（自定义/绕过 DNS、跳过安全搜索或设备强制安全搜索）。",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Spacer(Modifier.padding(bottom = 16.dp))
                }
            }
            if (showDiscardDialog) {
                AlertDialog(
                    onDismissRequest = { showDiscardDialog = false },
                    title = { Text(loc("Discard changes?", "Değişikliklerden vazgeçilsin mi?", "放弃更改？")) },
                    text = {
                        Text(
                            loc(
                                "Your unsaved edits to this device group will be lost.",
                                "Bu cihaz grubundaki kaydedilmemiş düzenlemeler kaybolacak.",
                                "此设备分组的未保存更改将会丢失。",
                            ),
                        )
                    },
                    dismissButton = {
                        TextButton(onClick = { showDiscardDialog = false }, shapes = ButtonDefaults.shapes()) {
                            Text(loc("Keep editing", "Düzenlemeye devam et", "继续编辑"))
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showDiscardDialog = false
                                showForm = false
                            },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(loc("Discard", "Vazgeç", "放弃"), color = MaterialTheme.colorScheme.error)
                        }
                    },
                )
            }
            if (pickingGroupStartClock) {
                ExpressiveTimePickerDialog(
                    title = loc("Group schedule start", "Grup planı başlangıç", "分组计划开始时间"),
                    initialTime = schedStart.ifBlank { "22:00" },
                    onConfirm = { picked ->
                        schedStart = picked
                        pickingGroupStartClock = false
                    },
                    onDismiss = { pickingGroupStartClock = false },
                )
            }
            if (pickingGroupEndClock) {
                ExpressiveTimePickerDialog(
                    title = loc("Group schedule end", "Grup planı bitiş", "分组计划结束时间"),
                    initialTime = schedEnd.ifBlank { "07:00" },
                    onConfirm = { picked ->
                        schedEnd = picked
                        pickingGroupEndClock = false
                    },
                    onDismiss = { pickingGroupEndClock = false },
                )
            }
        }
    }
    pendingDeleteGroup?.let { grp ->
        AlertDialog(
            onDismissRequest = { pendingDeleteGroup = null },
            title = { Text(loc("Delete device group?", "Cihaz grubu silinsin mi?", "删除设备分组？")) },
            text = {
                Text(
                    loc(
                        "Remove \"${grp.name}\" and unassign its ${grp.members.size} device(s)?",
                        "\"${grp.name}\" grubu silinecek ve ${grp.members.size} cihazın grup ataması kaldırılacak.",
                        "将删除分组“${grp.name}”并取消其 ${grp.members.size} 台设备的分配。",
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteGroup = null }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSave(savedGroups.filterNot { it.id == grp.id })
                        pendingDeleteGroup = null
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Delete", "Sil", "删除"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}
