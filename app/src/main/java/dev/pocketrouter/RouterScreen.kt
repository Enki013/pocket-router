package dev.pocketrouter

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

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
    deviceHealth: DeviceHealthSnapshot? = null,
    hotspotBootStatus: HotspotBootStatus? = null,
    isTogglingHotspot: Boolean = false,
    onlineClientCount: Int,
    speedUnit: SpeedUnit = SpeedUnit.MBPS,
    webPasswordConfigured: Boolean,
    isApplyingNetwork: Boolean,
    onNavigateSystem: (SystemSubScreen) -> Unit,
    onToggleHotspot: (String) -> Unit = {},
    onOpenHotspotSettings: () -> Unit = {},
    onCopyWifiPassword: (String) -> Unit = {},
    onFeedback: (String, Boolean) -> Unit = { _, _ -> },
    onToggleWebPanel: (Boolean) -> Unit,
    onQuickVoucher: () -> Unit,
    onCopyWebUrl: (String) -> Unit,
    onScan: () -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var qrUrl by remember { mutableStateOf<String?>(null) }
    var wifiShareQr by remember { mutableStateOf<HotspotConfigManager.WifiShareQrData?>(null) }
    var isLoadingWifiQr by remember { mutableStateOf(false) }
    var showStopHotspotDialog by remember { mutableStateOf(false) }
    val isRouterReady = result?.rootGranted == true && result.hotspotInterfaceName != null
    val isStandbyHotspot = result?.rootGranted == true && result.hotspotInterfaceName == null

    val requestWifiQr: () -> Unit = {
        if (!isLoadingWifiQr) {
            scope.launch {
                isLoadingWifiQr = true
                val qrData = HotspotConfigManager.readWifiShareQr(hotspotInfo?.ssid)
                isLoadingWifiQr = false
                if (qrData != null) {
                    wifiShareQr = qrData
                } else {
                    onFeedback(
                        loc(
                            "Could not read Wi-Fi hotspot credentials from this ROM; opening Android hotspot settings.",
                            "Bu ROM'da Wi-Fi hotspot bilgileri okunamadı; Android hotspot ayarları açılıyor.",
                            "无法从此系统读取 Wi-Fi 热点凭据；正在打开 Android 热点设置。",
                        ),
                        true,
                    )
                    onOpenHotspotSettings()
                }
            }
        }
    }
    Column(modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        MediumFlexibleTopAppBar(
            title = { Text("Pocket Router") },
            actions = {
                val scanActionLabel = if (isScanning && (isRouterReady || isStandbyHotspot)) {
                    loc("Scanning", "Taranıyor", "扫描中")
                } else {
                    loc("Rescan", "Yeniden tara", "重新扫描")
                }
                IconButton(
                    onClick = onScan,
                    enabled = !isScanning,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.semantics { contentDescription = scanActionLabel },
                ) {
                    if (isScanning && (isRouterReady || isStandbyHotspot)) {
                        LoadingIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = null)
                    }
                }
            },
            scrollBehavior = scrollBehavior,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState),
            contentAlignment = Alignment.TopCenter,
        ) {
        val horizontalMargin = if (LocalConfiguration.current.screenWidthDp >= 600) 24.dp else 16.dp
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .padding(horizontal = horizontalMargin),
        ) {
            Spacer(Modifier.height(12.dp))
            when {
                result != null && isRouterReady -> {
                    CompactRouterStatusCard(
                        result = result,
                        hotspotInfo = hotspotInfo,
                        onlineClientCount = onlineClientCount,
                        isTogglingHotspot = isTogglingHotspot,
                        isLoadingWifiQr = isLoadingWifiQr,
                        helperAvailable = hotspotBootStatus?.helperAvailable != false,
                        onShowWifiQr = requestWifiQr,
                        onOpenRadioSettings = { onNavigateSystem(SystemSubScreen.WIFI_GUEST) },
                        onOpenHotspotSettings = onOpenHotspotSettings,
                        onRequestStopHotspot = { showStopHotspotDialog = true },
                    )
                }
                isStandbyHotspot -> {
                    HotspotStandbyCard(
                        hotspotInfo = hotspotInfo,
                        helperAvailable = hotspotBootStatus?.helperAvailable != false,
                        isTogglingHotspot = isTogglingHotspot,
                        isLoadingWifiQr = isLoadingWifiQr,
                        onStartHotspot = { onToggleHotspot("start") },
                        onShowWifiQr = requestWifiQr,
                        onOpenRadioSettings = { onNavigateSystem(SystemSubScreen.WIFI_GUEST) },
                        onOpenHotspotSettings = onOpenHotspotSettings,
                    )
                }
                else -> {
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
            }

            if (result?.rootGranted == true) {
                LiveTrafficSection(result = result, telemetry = telemetry, speedUnit = speedUnit)
                deviceHealth?.takeIf { it.battery.available || it.thermal.available || it.cellular.available }?.let { health ->
                    DeviceHealthSection(health = health)
                }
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
                    onSetupWebPanel = { onNavigateSystem(SystemSubScreen.SYSTEM_TOOLS) },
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
                            OutlinedIconButton(
                                onClick = { qrUrl = panelUrl },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.38f)),
                                colors = IconButtonDefaults.outlinedIconButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                ),
                                shapes = IconButtonDefaults.shapes(),
                            ) {
                                Icon(
                                    Icons.Outlined.QrCode2,
                                    contentDescription = loc("Web panel QR code", "Web paneli QR kodu", "Web 面板二维码"),
                                )
                            }
                            Button(
                                onClick = { onCopyWebUrl(panelUrl) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                    contentColor = MaterialTheme.colorScheme.onTertiary,
                                ),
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
    }
    if (showStopHotspotDialog) {
        AlertDialog(
            onDismissRequest = { showStopHotspotDialog = false },
            title = { Text(loc("Stop Wi-Fi hotspot?", "Wi-Fi hotspot kapatılsın mı?", "关闭 Wi-Fi 热点？")) },
            text = {
                Text(
                    loc(
                        "All connected Wi-Fi devices will disconnect immediately.",
                        "Wi-Fi ile bağlı tüm cihazların bağlantısı anında kesilecektir.",
                        "所有通过 Wi-Fi 连接的设备将立即断开连接。",
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { showStopHotspotDialog = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showStopHotspotDialog = false
                        onToggleHotspot("stop")
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Stop hotspot", "Hotspot'u kapat", "关闭热点"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
    qrUrl?.let { url ->
        QrCodeDialog(
            title = loc("Web Panel QR", "Web Paneli QR", "Web 面板二维码"),
            payload = url,
            subtitle = url,
            onCopy = {
                onCopyWebUrl(url)
                qrUrl = null
            },
            onDismiss = { qrUrl = null },
        )
    }
    wifiShareQr?.let { qrData ->
        WifiShareQrDialog(
            data = qrData,
            onCopyPassword = {
                onCopyWifiPassword(qrData.passphrase)
                wifiShareQr = null
            },
            onDismiss = { wifiShareQr = null },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WifiShareQrDialog(
    data: HotspotConfigManager.WifiShareQrData,
    onCopyPassword: () -> Unit,
    onDismiss: () -> Unit,
) {
    val matrix = remember(data.qrPayload) { QrCodeGenerator.encode(data.qrPayload) }
    var passwordVisible by remember(data.qrPayload) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(data.ssid, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    buildString {
                        append(data.securityLabel)
                        if (data.hidden) append(loc(" · Hidden network", " · Gizli ağ", " · 隐藏网络"))
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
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
                                            drawRect(
                                                color = Color.Black,
                                                topLeft = Offset((x + quietZone) * cellPx, (y + quietZone) * cellPx),
                                                size = Size(cellPx + 0.5f, cellPx + 0.5f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Text(
                    loc(
                        "Scan with a phone or tablet camera to connect automatically.",
                        "Otomatik bağlanmak için telefon veya tablet kamerasıyla okutun.",
                        "使用手机或平板相机扫描即可自动连接。",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (data.passphrase.isNotEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    loc("Wi-Fi password", "Wi-Fi parolası", "Wi-Fi 密码"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    if (passwordVisible) data.passphrase else "••••••••••••",
                                    style = MaterialTheme.typography.bodyMediumEmphasized.copy(
                                        fontFamily = if (passwordVisible) FontFamily.Monospace else FontFamily.Default,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = { passwordVisible = !passwordVisible },
                                shapes = IconButtonDefaults.shapes(),
                            ) {
                                Icon(
                                    if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (passwordVisible) {
                                        loc("Hide password", "Parolayı gizle", "隐藏密码")
                                    } else {
                                        loc("Show password", "Parolayı göster", "显示密码")
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (data.passphrase.isNotEmpty()) {
                FilledTonalButton(
                    onClick = onCopyPassword,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Copy password", "Parolayı kopyala", "复制密码"))
                }
            } else {
                TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Close", "Kapat", "关闭"))
                }
            }
        },
        dismissButton = {
            if (data.passphrase.isNotEmpty()) {
                TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Close", "Kapat", "关闭"))
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CompactRouterStatusCard(
    result: RootScanResult,
    hotspotInfo: HotspotConfigManager.HotspotInfo?,
    onlineClientCount: Int,
    isTogglingHotspot: Boolean,
    isLoadingWifiQr: Boolean,
    helperAvailable: Boolean,
    onShowWifiQr: () -> Unit,
    onOpenRadioSettings: () -> Unit,
    onOpenHotspotSettings: () -> Unit,
    onRequestStopHotspot: () -> Unit,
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
    val outlineOnPrimary = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.34f))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLargeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.largeIncreased)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = loc("Open hotspot & radio settings", "Hotspot ve radyo ayarlarını aç", "打开热点与射频设置"),
                        onClick = onOpenRadioSettings,
                    )
                    .padding(horizontal = 8.dp, vertical = 8.dp),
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
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Outlined.WifiTethering,
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                    )
                }
            }
            ExpressiveButtonGroup(modifier = Modifier.padding(horizontal = 8.dp)) {
                customItem(
                    buttonGroupContent = {
                        val interactionSource = remember { MutableInteractionSource() }
                        Button(
                            onClick = onShowWifiQr,
                            enabled = !isLoadingWifiQr,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            shapes = ButtonDefaults.shapes(),
                            interactionSource = interactionSource,
                            modifier = Modifier.weight(1f).animateWidth(interactionSource),
                        ) {
                            if (isLoadingWifiQr) {
                                LoadingIndicator(modifier = Modifier.size(24.dp), color = LocalContentColor.current)
                            } else {
                                Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(loc("Wi-Fi QR", "Wi-Fi QR", "Wi-Fi 二维码"), maxLines = 1, softWrap = false)
                        }
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text(loc("Wi-Fi QR", "Wi-Fi QR", "Wi-Fi 二维码")) },
                            enabled = !isLoadingWifiQr,
                            onClick = {
                                state.dismiss()
                                onShowWifiQr()
                            },
                        )
                    },
                )
                if (helperAvailable) {
                    customItem(
                        buttonGroupContent = {
                            val interactionSource = remember { MutableInteractionSource() }
                            OutlinedButton(
                                onClick = onRequestStopHotspot,
                                enabled = !isTogglingHotspot,
                                border = outlineOnPrimary,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                                shapes = ButtonDefaults.shapes(),
                                interactionSource = interactionSource,
                                modifier = Modifier.weight(1f).animateWidth(interactionSource),
                            ) {
                                if (isTogglingHotspot) {
                                    LoadingIndicator(modifier = Modifier.size(24.dp), color = LocalContentColor.current)
                                } else {
                                    Icon(Icons.Outlined.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(loc("Stop", "Durdur", "关闭"), maxLines = 1, softWrap = false)
                            }
                        },
                        menuContent = { state ->
                            DropdownMenuItem(
                                text = { Text(loc("Stop", "Durdur", "关闭")) },
                                enabled = !isTogglingHotspot,
                                onClick = {
                                    state.dismiss()
                                    onRequestStopHotspot()
                                },
                            )
                        },
                    )
                } else {
                    customItem(
                        buttonGroupContent = {
                            val interactionSource = remember { MutableInteractionSource() }
                            OutlinedButton(
                                onClick = onOpenHotspotSettings,
                                border = outlineOnPrimary,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                                shapes = ButtonDefaults.shapes(),
                                interactionSource = interactionSource,
                                modifier = Modifier.weight(1f).animateWidth(interactionSource),
                            ) {
                                Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(loc("Settings", "Ayarlar", "设置"), maxLines = 1, softWrap = false)
                            }
                        },
                        menuContent = { state ->
                            DropdownMenuItem(
                                text = { Text(loc("Settings", "Ayarlar", "设置")) },
                                onClick = {
                                    state.dismiss()
                                    onOpenHotspotSettings()
                                },
                            )
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HotspotStandbyCard(
    hotspotInfo: HotspotConfigManager.HotspotInfo?,
    helperAvailable: Boolean,
    isTogglingHotspot: Boolean,
    isLoadingWifiQr: Boolean,
    onStartHotspot: () -> Unit,
    onShowWifiQr: () -> Unit,
    onOpenRadioSettings: () -> Unit,
    onOpenHotspotSettings: () -> Unit,
) {
    val ssidLabel = hotspotInfo?.ssid?.takeIf(String::isNotBlank)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLargeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.largeIncreased)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = loc("Open hotspot & radio settings", "Hotspot ve radyo ayarlarını aç", "打开热点与射频设置"),
                        onClick = onOpenRadioSettings,
                    )
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Icon(
                        Icons.Outlined.WifiTethering,
                        contentDescription = null,
                        modifier = Modifier.padding(12.dp).size(24.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        loc("Hotspot is off", "Hotspot kapalı", "热点已关闭"),
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                    )
                    Text(
                        if (ssidLabel != null) {
                            loc("$ssidLabel · Saved rules apply automatically when started.", "$ssidLabel · Başlatıldığında kayıtlı kurallar otomatik uygulanır.", "$ssidLabel · 启动后自动应用已保存规则。")
                        } else {
                            loc("Start Wi-Fi hotspot to share your connection; saved rules apply automatically.", "Bağlantıyı paylaşmak için hotspot'u başlatın; kayıtlı kurallar otomatik devreye girer.", "启动 Wi-Fi 热点共享网络；已保存的规则将自动生效。")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExpressiveButtonGroup(modifier = Modifier.padding(horizontal = 8.dp)) {
                customItem(
                    buttonGroupContent = {
                        val interactionSource = remember { MutableInteractionSource() }
                        Button(
                            onClick = if (helperAvailable) onStartHotspot else onOpenHotspotSettings,
                            enabled = !isTogglingHotspot,
                            shapes = ButtonDefaults.shapes(),
                            interactionSource = interactionSource,
                            modifier = Modifier.weight(1f).animateWidth(interactionSource),
                        ) {
                            if (isTogglingHotspot) {
                                LoadingIndicator(modifier = Modifier.size(24.dp), color = LocalContentColor.current)
                                Spacer(Modifier.width(8.dp))
                                Text(loc("Starting…", "Başlatılıyor…", "正在启动…"), maxLines = 1, softWrap = false)
                            } else {
                                Icon(Icons.Outlined.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(loc("Start", "Başlat", "启动"), maxLines = 1, softWrap = false)
                            }
                        }
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text(loc("Start", "Başlat", "启动")) },
                            enabled = !isTogglingHotspot,
                            onClick = {
                                state.dismiss()
                                if (helperAvailable) onStartHotspot() else onOpenHotspotSettings()
                            },
                        )
                    },
                )
                customItem(
                    buttonGroupContent = {
                        val interactionSource = remember { MutableInteractionSource() }
                        FilledTonalButton(
                            onClick = onShowWifiQr,
                            enabled = !isLoadingWifiQr,
                            shapes = ButtonDefaults.shapes(),
                            interactionSource = interactionSource,
                            modifier = Modifier.weight(1f).animateWidth(interactionSource),
                        ) {
                            if (isLoadingWifiQr) {
                                LoadingIndicator(modifier = Modifier.size(24.dp), color = LocalContentColor.current)
                            } else {
                                Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(loc("Wi-Fi QR", "Wi-Fi QR", "Wi-Fi 二维码"), maxLines = 1, softWrap = false)
                        }
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text(loc("Wi-Fi QR", "Wi-Fi QR", "Wi-Fi 二维码")) },
                            enabled = !isLoadingWifiQr,
                            onClick = {
                                state.dismiss()
                                onShowWifiQr()
                            },
                        )
                    },
                )
            }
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
                Icon(Icons.Outlined.Router, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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
    speedUnit: SpeedUnit,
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
                speedUnit = speedUnit,
                modifier = Modifier.weight(1f),
            )
        }
        if (liveWanCounters != null) {
            TrafficSummaryTile(
                title = "WAN (${result.upstreamInterfaceName ?: loc("Mobile", "Mobil", "移动网络")})",
                rate = liveWanRate,
                counters = liveWanCounters,
                speedUnit = speedUnit,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun formatDeviceUptime(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    val d = s / 86_400L
    val h = (s % 86_400L) / 3_600L
    val m = (s % 3_600L) / 60L
    return when {
        d > 0L -> loc("${d}d ${h}h", "${d}g ${h}sa", "${d} 天 ${h} 小时")
        h > 0L -> loc("${h}h ${m}m", "${h} sa ${m} dk", "${h} 小时 ${m} 分")
        else -> loc("${m}m", "${m} dk", "${m} 分钟")
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun DeviceHealthSection(health: DeviceHealthSnapshot) {
    val bat = health.battery
    val th = health.thermal
    val cell = health.cellular
    var detailsExpanded by rememberSaveable { mutableStateOf(false) }

    val batLow = bat.available && bat.hasLevel && bat.level <= 20 && bat.status != "charging"
    val batIcon = when {
        bat.status == "charging" -> Icons.Outlined.BatteryChargingFull
        batLow -> Icons.Outlined.BatteryAlert
        else -> Icons.Outlined.BatteryStd
    }
    val batStatusLabel = when (bat.status) {
        "charging" -> loc("Charging", "Şarj oluyor", "充电中")
        "discharging" -> loc("Discharging", "Pilde", "放电中")
        "full" -> loc("Full", "Dolu", "已充满")
        "not_charging" -> loc("Not charging", "Şarj olmuyor", "未充电")
        else -> loc("Unknown", "Bilinmiyor", "未知")
    }
    val batTechDetail = buildList {
        if (bat.hasTemp) add("${"%.1f".format(bat.tempC)}°C")
        if (bat.voltageMv > 0) add("${"%.2f".format(bat.voltageMv / 1000.0)} V")
        if (bat.currentMa != 0) add("${if (bat.currentMa > 0) "+" else ""}${bat.currentMa} mA")
    }.joinToString(" · ")

    val thHot = th.status == "hot" || th.status == "critical"
    val thStatusLabel = when (th.status) {
        "critical" -> loc("Critical", "Kritik", "危急")
        "hot" -> loc("Hot", "Sıcak", "偏热")
        "warm" -> loc("Warm", "Ilık", "微热")
        else -> loc("Normal", "Normal", "正常")
    }
    val hasTempReading = th.hasCpu || th.hasBattery || (th.available && th.maxTempC > 0.0)
    val primaryTempLabel = when {
        th.hasCpu -> "CPU"
        th.hasBattery -> loc("Battery", "Pil", "电池")
        th.available && th.maxZone.isNotBlank() -> th.maxZone
        else -> loc("Temperature", "Sıcaklık", "温度")
    }
    val primaryTempValue = when {
        th.hasCpu -> "${"%.1f".format(th.cpuTempC)}°C"
        th.hasBattery -> "${"%.1f".format(th.batteryTempC)}°C"
        th.available && th.maxTempC > 0.0 -> "${"%.1f".format(th.maxTempC)}°C"
        else -> "—"
    }
    val uptimeLabel = if (health.uptimeSeconds > 0L) {
        loc(
            "Uptime ${formatDeviceUptime(health.uptimeSeconds)}",
            "Çalışma ${formatDeviceUptime(health.uptimeSeconds)}",
            "运行 ${formatDeviceUptime(health.uptimeSeconds)}",
        )
    } else if (th.available) {
        thStatusLabel
    } else {
        ""
    }

    val qLabel = when (cell.signalQuality) {
        "excellent" -> loc("Excellent", "Mükemmel", "极佳")
        "good" -> loc("Good", "İyi", "良好")
        "fair" -> loc("Fair", "Orta", "一般")
        "poor" -> loc("Poor", "Zayıf", "较差")
        else -> ""
    }
    val cellMeta = buildList {
        if (cell.operator.isNotBlank()) add(cell.operator)
        if (cell.band.isNotBlank()) add(cell.band)
    }.joinToString(" · ")
    val aggBandsLabel = when {
        cell.bands.size > 1 -> cell.bands.joinToString("+")
        cell.band.isNotBlank() -> cell.band
        else -> ""
    }
    val bandsWithBw = when {
        aggBandsLabel.isNotEmpty() && cell.bandwidthMhz > 0 -> "$aggBandsLabel (${cell.bandwidthMhz} MHz)"
        cell.bandwidthMhz > 0 -> "${cell.bandwidthMhz} MHz"
        cell.bands.size > 1 -> aggBandsLabel
        else -> ""
    }
    val cellTechDetail = if (cell.available) {
        buildList {
            if (bandsWithBw.isNotEmpty()) add(bandsWithBw)
            if (cell.hasRsrp) add("RSRP ${cell.rsrpDbm} dBm")
            if (cell.hasRssi) add("RSSI ${cell.rssiDbm} dBm")
            if (cell.hasSinr) add("SINR ${cell.sinrDb} dB")
            if (cell.hasRsrq) add("RSRQ ${cell.rsrqDb} dB")
        }.joinToString(" · ")
    } else {
        ""
    }
    val hasTechDetails = batTechDetail.isNotEmpty() || cellTechDetail.isNotEmpty()
    val stackMetrics = LocalDensity.current.fontScale >= 1.45f

    Spacer(Modifier.height(18.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            loc("Device health", "Cihaz sağlığı", "设备状态"),
            style = MaterialTheme.typography.titleLargeEmphasized,
            modifier = Modifier.weight(1f),
        )
        if (hasTechDetails) {
            TextButton(
                onClick = { detailsExpanded = !detailsExpanded },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(loc("Details", "Detay", "详情"))
                Spacer(Modifier.width(4.dp))
                Icon(
                    if (detailsExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val batteryBlock: @Composable (Modifier) -> Unit = { blockMod ->
                Column(modifier = blockMod, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            batIcon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = when {
                                batLow -> MaterialTheme.colorScheme.error
                                bat.status == "charging" -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Text(
                            loc("Battery", "Pil", "电池"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (batLow) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer,
                            ) {
                                Text(
                                    loc("Low", "Düşük", "低电量"),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                    Text(
                        if (bat.available && bat.hasLevel) "${bat.level}%" else "—",
                        style = MaterialTheme.typography.titleLargeEmphasized.copy(fontFeatureSettings = "tnum"),
                        color = if (batLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                    if (bat.available) {
                        Text(
                            batStatusLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            val showSystemCol = hasTempReading || uptimeLabel.isNotEmpty()
            val systemBlock: @Composable (Modifier) -> Unit = { blockMod ->
                Column(modifier = blockMod, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Outlined.DeviceThermostat,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (thHot) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            primaryTempLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (thHot) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer,
                            ) {
                                Text(
                                    thStatusLabel,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                    Text(
                        primaryTempValue,
                        style = MaterialTheme.typography.titleLargeEmphasized.copy(fontFeatureSettings = "tnum"),
                        color = if (thHot) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                    if (uptimeLabel.isNotEmpty()) {
                        Text(
                            uptimeLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (stackMetrics) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (bat.available) batteryBlock(Modifier.fillMaxWidth())
                    if (showSystemCol) {
                        if (bat.available) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        systemBlock(Modifier.fillMaxWidth())
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (bat.available) batteryBlock(Modifier.weight(1f))
                    if (showSystemCol) systemBlock(Modifier.weight(1f))
                }
            }

            if (cell.available) {
                if (bat.available || showSystemCol) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.SignalCellularAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (cell.dataConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        cell.networkType.ifBlank { loc("Cellular", "Hücresel", "蜂窝") },
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (cellMeta.isNotEmpty()) {
                        Text(
                            cellMeta,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (qLabel.isNotEmpty()) {
                        val (qBg, qFg) = when (cell.signalQuality) {
                            "excellent" -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                            "good" -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                            "fair" -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                        }
                        Surface(shape = CircleShape, color = qBg) {
                            Text(
                                qLabel,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = qFg,
                            )
                        }
                    }
                }
            }

            ExpressiveExpandable(
                visible = detailsExpanded && hasTechDetails,
                verticalSpacing = 6.dp,
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (batTechDetail.isNotEmpty()) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) {
                                append(loc("Battery: ", "Pil: ", "电池："))
                            }
                            append(batTechDetail)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (cellTechDetail.isNotEmpty()) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) {
                                append(loc("Cellular: ", "Hücresel: ", "蜂窝："))
                            }
                            append(cellTechDetail)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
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
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    loc("Shared quota (${globalPolicy.period.label})", "Ortak kota (${globalPolicy.period.label})", "共享配额（${globalPolicy.period.label}）"),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = contentColor,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${formatBytes(globalPolicy.usedBytes)} / ${formatBytes(globalPolicy.quotaBytes)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = contentColor,
                )
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = contentColor.copy(alpha = 0.72f),
                )
            }
            LinearWavyProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth(),
                color = if (globalPolicy.exhausted) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary,
                trackColor = if (globalPolicy.exhausted) {
                    MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.24f)
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
            )
            Text(
                loc(
                    "Remaining: ${formatBytes((globalPolicy.quotaBytes - globalPolicy.usedBytes).coerceAtLeast(0L))} · Action: ${globalPolicy.action.label}",
                    "Kalan: ${formatBytes((globalPolicy.quotaBytes - globalPolicy.usedBytes).coerceAtLeast(0L))} · Eylem: ${globalPolicy.action.label}",
                    "剩余：${formatBytes((globalPolicy.quotaBytes - globalPolicy.usedBytes).coerceAtLeast(0L))} · 操作：${globalPolicy.action.label}",
                ),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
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
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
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
    onSetupWebPanel: () -> Unit,
    onToggleWebPanel: (Boolean) -> Unit,
    onQuickVoucher: () -> Unit,
) {
    Text(loc("Quick actions", "Hızlı işlemler", "快捷操作"), style = MaterialTheme.typography.titleLargeEmphasized)
    Spacer(Modifier.height(10.dp))
    val needsSetup = !webPasswordConfigured && !webPanelRunning
    val webPanelLabel = if (needsSetup) loc("Setup Panel", "Panel Kur", "设置面板") else loc("Web Panel", "Web Paneli", "Web 面板")
    ExpressiveButtonGroup {
        customItem(
            buttonGroupContent = {
                val interactionSource = remember { MutableInteractionSource() }
                if (needsSetup) {
                    FilledTonalButton(
                        onClick = onSetupWebPanel,
                        shapes = ButtonDefaults.shapes(),
                        interactionSource = interactionSource,
                        modifier = Modifier.weight(1f).animateWidth(interactionSource),
                    ) {
                        Icon(
                            Icons.Outlined.Language,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(webPanelLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                } else {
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
                }
            },
            menuContent = { state ->
                DropdownMenuItem(
                    text = { Text(if (webPanelRunning) loc("Stop Web Panel", "Web Paneli Kapat", "停止 Web 面板") else webPanelLabel) },
                    onClick = {
                        state.dismiss()
                        if (needsSetup) onSetupWebPanel() else onToggleWebPanel(!webPanelRunning)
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
