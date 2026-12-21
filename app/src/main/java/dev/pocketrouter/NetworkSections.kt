package dev.pocketrouter

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    onFeedback: (String, Boolean) -> Unit = { _, _ -> },
    onLogAction: (String, String, Boolean) -> Unit = { _, _, _ -> },
) {
    val scope = rememberCoroutineScope()
    var isScanning by remember { mutableStateOf(false) }
    var isApplyingRadio by remember { mutableStateOf(false) }
    var scanReport by remember { mutableStateOf<HotspotConfigManager.ChannelScanReport?>(null) }
    var selectedBw by remember { mutableStateOf(0) }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hotspotInfo != null) {
                HotspotInfoRow(
                    label = "Ağ adı (SSID)",
                    value = hotspotInfo.ssid ?: "—",
                    valueStyle = MaterialTheme.typography.bodyMediumEmphasized,
                )
                if (hotspotInfo.activeFreqMhz > 0) {
                    HotspotInfoRow(
                        label = "Canlı radyo",
                        value = buildList {
                            add("Kanal ${hotspotInfo.activeChannel} (${hotspotInfo.activeFreqMhz} MHz)")
                            if (hotspotInfo.activeBandwidthLabel.isNotBlank()) add(hotspotInfo.activeBandwidthLabel)
                            if (hotspotInfo.wifiStandardLabel.isNotBlank()) add(hotspotInfo.wifiStandardLabel)
                            if (hotspotInfo.countryCode.isNotBlank()) add(hotspotInfo.countryCode)
                        }.joinToString(" · "),
                        valueStyle = MaterialTheme.typography.bodyMediumEmphasized,
                        valueColor = MaterialTheme.colorScheme.primary,
                    )
                }
                HotspotInfoRow(
                    label = "Bant / Kanal",
                    value = "${hotspotInfo.bandLabel} · ${if (hotspotInfo.channel > 0) "Kanal ${hotspotInfo.channel}" else "Otomatik"}",
                )
                HotspotInfoRow(
                    label = "Güvenlik",
                    value = hotspotInfo.securityLabel + if (hotspotInfo.hiddenSsid) " · Gizli" else "",
                )
                HotspotInfoRow(
                    label = "SoftAP istemci izolasyonu (L2)",
                    value = if (hotspotInfo.apClientIsolation) "Açık" else "Kapalı",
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
                    "Hotspot yapılandırması okunamadı. Parola güvenliği nedeniyle yalnızca sistem ayarlarından düzenlenir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("Bant zorlama", style = MaterialTheme.typography.labelLarge)
            ExpressiveActionButtonGroup(
                options = listOf(null to "Otomatik", 2 to "2.4 GHz", 5 to "5 GHz"),
                label = { it.second },
                enabled = !isApplyingRadio,
                onClick = { (bandVal, label) ->
                    scope.launch {
                        isApplyingRadio = true
                        val res = HotspotConfigManager.setForcedBand(bandVal)
                        onFeedback(res.message, !res.success)
                        onLogAction("Hotspot bant", label, res.success)
                        isApplyingRadio = false
                    }
                },
            )

            Text("Kanal genişliği (zorlama için)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val bwOptions = listOf(0 to "Oto", 20 to "20 MHz", 40 to "40 MHz", 80 to "80 MHz")
            ConnectedChoiceButtonGroup(
                options = bwOptions,
                selected = bwOptions.firstOrNull { (bw, _) -> selectedBw == bw },
                label = { it.second },
                onSelect = { (bw, _) -> selectedBw = bw },
                enabled = { !isApplyingRadio },
                scrollable = true,
            )

            val runChannelScan: () -> Unit = {
                if (!isScanning) scope.launch {
                    isScanning = true
                    val report = HotspotConfigManager.scanChannels(triggerFreshScan = true)
                    scanReport = report
                    if (report == null) onFeedback("Kanal taraması yapılamadı.", true)
                    else onFeedback("${report.networks.size} ağ tarandı · ${report.channels.size} izinli kanal analiz edildi.", false)
                    isScanning = false
                }
            }
            val resetAutoChannel: () -> Unit = {
                scope.launch {
                    isApplyingRadio = true
                    val res = HotspotConfigManager.setForcedChannel(null)
                    onFeedback(res.message, !res.success)
                    onLogAction("Hotspot kanal", "Otomatik", res.success)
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
                        ) { Text(if (isScanning) "Taranıyor…" else "Kanalları tara", maxLines = 1, softWrap = false) }
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text("Kanalları tara") },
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
                        ) { Text("Oto kanal", maxLines = 1, softWrap = false) }
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text("Oto kanal") },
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
                        add(Triple("2.4G: K$ch (${report.best24FreqMhz})", report.best24FreqMhz, "2.4G K$ch (${report.best24FreqMhz} MHz)"))
                    }
                    if (report.best5FreqMhz > 0) {
                        val (ch, _) = HotspotConfigManager.freqToChannel(report.best5FreqMhz)
                        add(Triple("5G: K$ch (${report.best5FreqMhz})", report.best5FreqMhz, "5G K$ch (${report.best5FreqMhz} MHz)"))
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
                                onFeedback(res.message, !res.success)
                                onLogAction("Hotspot kanal", logDetail, res.success)
                                isApplyingRadio = false
                            }
                        },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    report.channels.sortedBy { it.score }.take(8).forEach { c ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "K${c.channel} (${c.band}) · ${c.apCount} ağ" + if (c.strongestRssi < 0) " · ${c.strongestRssi} dBm" else "",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        isApplyingRadio = true
                                        val res = HotspotConfigManager.setForcedChannel(c.freqMhz, selectedBw)
                                        onFeedback(res.message, !res.success)
                                        onLogAction("Hotspot kanal", "K${c.channel} (${c.freqMhz} MHz)", res.success)
                                        isApplyingRadio = false
                                    }
                                },
                                enabled = !isApplyingRadio,
                             shapes = ButtonDefaults.shapes(),) { Text("Uygula") }
                        }
                    }
                }
            }

            Text(
                "Bant/kanal zorlaması hotspot kapatılıp açıldığında devreye girer; parola değiştirilmez. SSID ve parola değişiklikleri sistem hotspot ayarlarından yapılır.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth(), shapes = ButtonDefaults.shapes()) {
                Text("Android hotspot ayarlarını aç")
            }
        }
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

private enum class HotspotDnsMode(val label: String) {
    DEFAULT("Varsayılan"),
    CUSTOM("Özel DNS"),
    ADBLOCK("AdBlock"),
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun HotspotDnsSection(
    networkState: NetworkPolicyManager.NetworkState?,
    deviceNames: Map<String, String>,
    isApplying: Boolean,
    isTesting: Boolean,
    onSave: (NetworkPolicyManager.DnsPolicy) -> Unit,
    onTest: (String) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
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

    var mode by remember(savedMode) { mutableStateOf(savedMode) }
    var serverText by remember(dns.server) { mutableStateOf(dns.server.ifBlank { "1.1.1.1" }) }
    var enforce by remember(dns.enforce) { mutableStateOf(dns.enforce) }

    var upstreamMode by remember(filter.upstreamMode) { mutableStateOf(filter.upstreamMode) }
    var upstreamUrl by remember(filter.upstreamUrl) { mutableStateOf(filter.upstreamUrl) }
    var categories by remember(filter.categories) { mutableStateOf(filter.categories.toSet()) }
    var customBlockText by remember(filter.customBlock) { mutableStateOf(filter.customBlock.joinToString("\n")) }
    var customAllowText by remember(filter.customAllow) { mutableStateOf(filter.customAllow.joinToString("\n")) }
    var autoRouterLan by remember(filter.autoRouterLan) { mutableStateOf(filter.autoRouterLan) }
    var localRecords by remember(filter.localRecords) { mutableStateOf(filter.localRecords) }
    var newLocalDomain by remember { mutableStateOf("") }
    var newLocalIp by remember { mutableStateOf("") }
    var showAdvancedLocal by remember { mutableStateOf(false) }

    var showLog by remember { mutableStateOf(false) }
    var querySnapshot by remember { mutableStateOf<DnsQueryManager.DnsQueriesSnapshot?>(null) }
    var isLoadingLog by remember { mutableStateOf(false) }

    val validServer = NetworkPolicyManager.isValidDnsIpv4(serverText)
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
            autoRouterLan != filter.autoRouterLan
    }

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
        ),
    )

    val categoryOptions = listOf(
        "ads" to "Reklam & İzleyici",
        "malware" to "Zararlı / Madenci",
        "adult" to "Yetişkin",
        "social" to "Sosyal Medya",
        "gambling" to "Bahis",
    )

    val statusText = when {
        status?.dnsFilterActive == true ->
            "Aktif: AdBlock (:${status.dnsFilterPort}) · ${status.dnsFilterRulesCount} kural" +
                if (status.dnsEnforceApplied) " · DoT/IPv6 engelli" else ""
        dns.enabled && status?.dnsApplied == true ->
            "Aktif: Özel DNS (${dns.server})" +
                if (status.dnsEnforceApplied) " · DoT/IPv6 engelli" else ""
        customClientCount > 0 && status?.dnsApplied == true ->
            "Genel: Varsayılan · $customClientCount cihazda özel DNS etkin"
        else -> "Aktif: Varsayılan hotspot DNS"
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
                Text("Hotspot DNS", style = MaterialTheme.typography.titleMediumEmphasized)
                Text(
                    statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (statusIsActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            status?.lastError?.let {
                Text("Hata: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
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
                                "Tüm cihazlar Android hotspot'un varsayılan DNS sunucusunu kullanır.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            UnsavedChangesBanner(visible = isDirty)
                            if (isDirty) {
                                FilledTonalButton(
                                    onClick = { onSave(buildUpdatedDnsPolicy()) },
                                    enabled = !isApplying,
                                    modifier = Modifier.fillMaxWidth(),
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(if (isApplying) "Uygulanıyor…" else "Varsayılan DNS'e dön") }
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
                                label = { Text("IPv4 DNS sunucusu") },
                                singleLine = true,
                                isError = !validServer,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            ConnectedChoiceButtonGroup(
                                options = dnsPresets,
                                selected = dnsPresets.firstOrNull { (ip, _) -> serverText.trim() == ip },
                                label = { (ip, label) -> "$label ($ip)" },
                                enabled = { !isApplying },
                                onSelect = { (ip, _) -> serverText = ip },
                                scrollable = true,
                            )
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("DoT (853) ve IPv6 DNS'i engelle", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Cihazların özel DNS ile yönlendirmeyi atlamasını önler. Muaf cihazlar etkilenmez.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ExpressiveSwitch(checked = enforce, onCheckedChange = { enforce = it }, enabled = !isApplying)
                            }
                            UnsavedChangesBanner(visible = isDirty)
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
                                        ) { Text(if (isTesting) "Test…" else "Bağlantıyı test et", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                    },
                                    menuContent = { state ->
                                        DropdownMenuItem(
                                            text = { Text("Bağlantıyı test et") },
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
                                        ) { Text(if (isApplying) "Kaydediliyor…" else "DNS kaydet", maxLines = 1, softWrap = false) }
                                    },
                                    menuContent = { state ->
                                        DropdownMenuItem(
                                            text = { Text("DNS kaydet") },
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
                            Text("Üst DNS protokolü", style = MaterialTheme.typography.labelLarge)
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
                                            NetworkPolicyManager.DnsUpstreamMode.DOT -> "DoT adres (ör. 1.1.1.1:853)"
                                            NetworkPolicyManager.DnsUpstreamMode.UDP -> "UDP DNS IPv4 (ör. 1.1.1.1)"
                                        },
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (upstreamMode == NetworkPolicyManager.DnsUpstreamMode.DOH) {
                                val dohPresets = listOf(
                                    "Cloudflare" to "https://cloudflare-dns.com/dns-query",
                                    "Google" to "https://dns.google/dns-query",
                                    "Quad9" to "https://dns.quad9.net/dns-query",
                                    "AdGuard" to "https://dns.adguard-dns.com/dns-query",
                                )
                                ConnectedChoiceButtonGroup(
                                    options = dohPresets,
                                    selected = dohPresets.firstOrNull { (_, url) -> upstreamUrl == url },
                                    label = { it.first },
                                    enabled = { !isApplying },
                                    onSelect = { (_, url) -> upstreamUrl = url },
                                    scrollable = true,
                                )
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("DoT (853) ve IPv6 DNS'i engelle", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Cihazların özel DNS ile filtreyi atlamasını önler. Muaf cihazlar etkilenmez.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ExpressiveSwitch(checked = enforce, onCheckedChange = { enforce = it }, enabled = !isApplying)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text("Engelleme kategorileri", style = MaterialTheme.typography.labelLarge)
                            ConnectedMultiChoiceButtonGroup(
                                options = categoryOptions,
                                selected = categoryOptions.filter { it.first in categories }.toSet(),
                                label = { it.second },
                                onToggle = { (key, _) ->
                                    categories = if (key in categories) categories - key else categories + key
                                },
                                scrollable = true,
                            )
                            TextButton(
                                onClick = { showAdvancedLocal = !showAdvancedLocal },
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(if (showAdvancedLocal) "Özel listeler & *.lan kayıtlarını gizle" else "Özel listeler & *.lan kayıtları")
                            }
                            ExpressiveExpandable(visible = showAdvancedLocal, verticalSpacing = 12.dp) {
                                OutlinedTextField(
                                    value = customBlockText,
                                    onValueChange = { customBlockText = it.take(4096) },
                                    label = { Text("Özel engellenen alan adları (satır/virgülle)") },
                                    minLines = 2,
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = customAllowText,
                                    onValueChange = { customAllowText = it.take(4096) },
                                    label = { Text("İzin verilen istisnalar (allowlist)") },
                                    minLines = 1,
                                    maxLines = 3,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("router.lan otomatik çözümle", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "Hotspot geçidini router.lan olarak yerel cihazlara çözer.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    ExpressiveSwitch(checked = autoRouterLan, onCheckedChange = { autoRouterLan = it }, enabled = !isApplying)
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
                                                        Icon(Icons.Outlined.Close, contentDescription = "Kaydı sil", tint = MaterialTheme.colorScheme.error)
                                                    }
                                                },
                                            ) {
                                                Text("${rec.domain} → ${rec.ipv4}", style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = newLocalDomain,
                                        onValueChange = { newLocalDomain = it.trim().lowercase().take(64) },
                                        label = { Text("Alan (ör. nas.lan)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedTextField(
                                        value = newLocalIp,
                                        onValueChange = { newLocalIp = it.filter { ch -> ch.isDigit() || ch == '.' }.take(15) },
                                        label = { Text("IPv4") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick = {
                                            val d = newLocalDomain.trim().lowercase()
                                            val ip = newLocalIp.trim()
                                            if (NetworkPolicyManager.isValidDomain(d) && NetworkPolicyManager.isValidDnsIpv4(ip)) {
                                                localRecords = (localRecords.filterNot { it.domain == d } + NetworkPolicyManager.LocalDnsRecord(d, ip))
                                                newLocalDomain = ""
                                                newLocalIp = ""
                                            } else {
                                                onFeedback("Geçerli alan adı ve IPv4 gir.", true)
                                            }
                                        },
                                        shapes = ButtonDefaults.shapes(),
                                    ) { Text("Ekle") }
                                }
                            }
                            UnsavedChangesBanner(visible = isDirty)
                            FilledTonalButton(
                                onClick = { onSave(buildUpdatedDnsPolicy()) },
                                enabled = !isApplying,
                                modifier = Modifier.fillMaxWidth(),
                                shapes = ButtonDefaults.shapes(),
                            ) { Text(if (isApplying) "Kaydediliyor…" else "AdBlock ayarlarını uygula") }

                            if (savedMode == HotspotDnsMode.ADBLOCK || status?.dnsFilterActive == true) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("DNS sorgu günlüğü", style = MaterialTheme.typography.titleSmallEmphasized)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (showLog) {
                                            TextButton(
                                                onClick = {
                                                    scope.launch {
                                                        val res = DnsQueryManager.clear()
                                                        onFeedback(res.message, !res.success)
                                                        querySnapshot = DnsQueryManager.fetch()
                                                    }
                                                },
                                                shapes = ButtonDefaults.shapes(),
                                            ) { Text("Temizle") }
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
                                                Icon(Icons.Outlined.Refresh, contentDescription = "DNS günlüğünü yenile")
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
                                        Text(qs.error ?: "Okunamadı", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    } else {
                                        Text(
                                            "Toplam: ${qs.totalQueries} · Engellenen: ${qs.blockedQueries} · Yerel: ${qs.localQueries} · Önbellek: ${qs.cachedQueries}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (qs.entries.isEmpty()) {
                                            Text("Henüz kaydedilen DNS sorgusu yok.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        } else {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                qs.entries.take(30).forEach { entry ->
                                                    val clientLabel = deviceNames[entry.clientMac] ?: entry.clientIp
                                                    val actionColor = when (entry.action) {
                                                        "blocked" -> MaterialTheme.colorScheme.error
                                                        "local" -> MaterialTheme.colorScheme.tertiary
                                                        "cached" -> MaterialTheme.colorScheme.secondary
                                                        else -> MaterialTheme.colorScheme.primary
                                                    }
                                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        Text(
                                                            "$clientLabel · ${entry.latencyMs}ms",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun FirewallPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    clients: List<HotspotClient> = emptyList(),
    deviceNames: Map<String, String> = emptyMap(),
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.FirewallPolicy) -> Unit,
) {
    val fw = networkState?.firewall ?: NetworkPolicyManager.FirewallPolicy()
    val status = networkState?.status
    var isolation by remember(fw.clientIsolation) { mutableStateOf(fw.clientIsolation) }
    var blockRouter by remember(fw.blockRouterAccess) { mutableStateOf(fw.blockRouterAccess) }
    var blockIpv6 by remember(fw.blockIpv6) { mutableStateOf(fw.blockIpv6) }
    var allowWeb by remember(fw.allowWebPanel) { mutableStateOf(fw.allowWebPanel) }
    var allowlistMode by remember(fw.allowlistMode) { mutableStateOf(fw.allowlistMode) }
    var synFlood by remember(fw.synFloodProtection) { mutableStateOf(fw.synFloodProtection) }
    var synRateText by remember(fw.synRatePerSec) { mutableStateOf(fw.synRatePerSec.toString()) }
    var synBurstText by remember(fw.synBurst) { mutableStateOf(fw.synBurst.toString()) }
    var portsText by remember(fw.blockedPorts) { mutableStateOf(fw.blockedPorts.joinToString(", ")) }
    var rules by remember(fw.rules) { mutableStateOf(fw.rules) }
    val parsedPorts = NetworkPolicyManager.parsePorts(portsText)
    val parsedSynRate = synRateText.toIntOrNull()?.takeIf { it in 5..500 }
    val parsedSynBurst = synBurstText.toIntOrNull()?.takeIf { it in 10..1000 }

    var showAddRule by remember { mutableStateOf(false) }
    var ruleName by remember { mutableStateOf("") }
    var ruleMac by remember { mutableStateOf("") }
    var ruleAction by remember { mutableStateOf(NetworkPolicyManager.FirewallAction.DROP) }
    var ruleProto by remember { mutableStateOf(NetworkPolicyManager.FirewallProtocol.TCP) }
    var ruleDest by remember { mutableStateOf("") }
    var rulePort by remember { mutableStateOf("") }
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
                    Text("İstemci izolasyonu (L3)", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Bağlı cihazların birbirine erişmesini yönlendirme katmanında engeller. Tam L2 izolasyonu için Android hotspot ayarını da aç.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = isolation, onCheckedChange = { isolation = it }, enabled = !isApplying)
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Telefona yerel erişimi kısıtla", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "DHCP, DNS ve ICMP dışında telefona açılan bağlantıları kapatır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = blockRouter, onCheckedChange = { blockRouter = it }, enabled = !isApplying)
            }
            ExpressiveExpandable(visible = blockRouter, verticalSpacing = 0.dp) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Web yönetim paneline izin ver", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    ExpressiveSwitch(checked = allowWeb, onCheckedChange = { allowWeb = it }, enabled = !isApplying)
                }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Hotspot IPv6 trafiğini engelle", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "İstemcilerin IPv6 üzerinden kota, hız sınırı veya erişim engelini aşmasını önler.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(checked = blockIpv6, onCheckedChange = { blockIpv6 = it }, enabled = !isApplying)
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SYN flood / rate-limit koruması", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Aşırı yeni TCP bağlantı isteklerini PR_SYN_FLOOD zincirinde sınırlar.",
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
                        label = { Text("Hız (paket/sn)") },
                        singleLine = true,
                        isError = parsedSynRate == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = synBurstText,
                        onValueChange = { synBurstText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Burst (10–1000)") },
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
                    Text("Allowlist modu (yalnızca izin verilenlere çık)", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Açıldığında DNS (53) dışındaki tüm trafik engellenir; yalnızca aşağıdaki \"İzin ver\" kuralları geçer. IPv6 atlamayı önlemek için kapatılır.",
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
                label = { Text("Engellenen hedef portlar (ör. 22, 23, 445)") },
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
                    "Özel kurallar (IP / CIDR / Port / Cihaz)",
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showAddRule = !showAddRule }, shapes = ButtonDefaults.shapes()) {
                    Text(if (showAddRule) "Gizle" else "+ Kural ekle")
                }
            }
            if (rules.isEmpty()) {
                Text(
                    "Henüz özel güvenlik duvarı kuralı yok.",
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
                            append("Tümü → ")
                        }
                        append(r.dest.ifBlank { "herhangi IP" })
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
                        Switch(
                            checked = r.enabled,
                            onCheckedChange = { checked ->
                                rules = rules.toMutableList().also { it[idx] = r.copy(enabled = checked) }
                            },
                            enabled = !isApplying,
                        )
                        TextButton(onClick = { rules = rules.toMutableList().also { it.removeAt(idx) } }, enabled = !isApplying, shapes = ButtonDefaults.shapes()) {
                            Text("Sil", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            ExpressiveExpandable(visible = showAddRule, verticalSpacing = 0.dp) {
                Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ruleName,
                        onValueChange = { ruleName = it.take(40) },
                        label = { Text("Kural adı (opsiyonel)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Eylem", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ConnectedChoiceButtonGroup(
                        options = NetworkPolicyManager.FirewallAction.entries,
                        selected = ruleAction,
                        label = { it.label },
                        enabled = { !isApplying },
                        onSelect = { ruleAction = it },
                    )
                    Text("Protokol", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    Text("Cihaz seçimi", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val deviceOptions = listOf("" to "Tüm cihazlar") +
                        clients.distinctBy { it.mac.lowercase() }.take(8).map { client ->
                            val m = client.mac.lowercase()
                            m to (deviceNames[m] ?: client.address)
                        }
                    ConnectedChoiceButtonGroup(
                        options = deviceOptions,
                        selected = deviceOptions.firstOrNull { it.first == ruleMac },
                        label = { it.second },
                        onSelect = { (m, _) -> ruleMac = m },
                        scrollable = true,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ruleDest,
                            onValueChange = { ruleDest = it.trim().take(24) },
                            label = { Text("Hedef IP / CIDR (v4/v6)") },
                            placeholder = { Text("1.2.3.4 / 2001:db8::/48") },
                            singleLine = true,
                            isError = !destValid,
                            modifier = Modifier.weight(1.4f),
                        )
                        OutlinedTextField(
                            value = rulePort,
                            onValueChange = { rulePort = it.filter { ch -> ch.isDigit() || ch == ':' }.take(11) },
                            label = { Text("Port / Aralık") },
                            placeholder = { Text("443 / 8000:8080") },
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
                    ) { Text("Listeye ekle (aşağıdan kaydet)") }
                }
            }
            if (status != null && (status.isolationApplied || status.routerGuardApplied || status.ipv6BlockedApplied || status.blockedPortsCount > 0 || status.synFloodApplied || status.allowlistApplied || status.firewallRulesApplied > 0)) {
                val parts = buildList {
                    if (status.isolationApplied) add("İzolasyon açık")
                    if (status.routerGuardApplied) add("Telefon koruması açık")
                    if (status.ipv6BlockedApplied) add("IPv6 engelli")
                    if (status.synFloodApplied) add("SYN koruması")
                    if (status.allowlistApplied) add("Allowlist")
                    if (status.blockedPortsCount > 0) add("${status.blockedPortsCount} port engelli")
                    if (status.firewallRulesApplied > 0) add("${status.firewallRulesApplied} özel kural")
                }
                Text(
                    "Durum: ${parts.joinToString(" · ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            FilledTonalButton(
                onClick = {
                    onSave(
                        fw.copy(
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
                        ),
                    )
                },
                enabled = !isApplying && parsedPorts != null && (!synFlood || (parsedSynRate != null && parsedSynBurst != null)),
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) "Kaydediliyor…" else "Güvenlik duvarını kaydet") }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun QosPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.QosPolicy) -> Unit,
) {
    val current = networkState?.qos ?: NetworkPolicyManager.QosPolicy()
    val status = networkState?.status
    var enabled by remember(current.enabled) { mutableStateOf(current.enabled) }
    var profile by remember(current.profile) { mutableStateOf(current.profile) }
    var fairQueue by remember(current.fairQueue) { mutableStateOf(current.fairQueue) }
    var shaperMode by remember(current.shaperMode) { mutableStateOf(current.shaperMode) }
    var totalDownText by remember(current.totalDownMbps) { mutableStateOf(current.totalDownMbps.toString()) }
    var totalUpText by remember(current.totalUpMbps) { mutableStateOf(current.totalUpMbps.toString()) }
    var minPctText by remember(current.minGuaranteePct) { mutableStateOf(current.minGuaranteePct.toString()) }
    val parsedDown = totalDownText.toLongOrNull()?.takeIf { it in 0L..1000L }
    val parsedUp = totalUpText.toLongOrNull()?.takeIf { it in 0L..1000L }
    val parsedMinPct = minPctText.toIntOrNull()?.takeIf { it in 10..100 }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Genel QoS önceliklendirme", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "DSCP paket sınıflandırma ve HTB/CAKE bant genişliği paylaşımı.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            ConnectedChoiceButtonGroup(
                options = NetworkPolicyManager.QosProfile.entries,
                selected = profile,
                label = { it.label },
                onSelect = { profile = it },
                enabled = { !isApplying },
                scrollable = true,
            )
            Text("Trafik şekillendirme motoru (HTB / CAKE)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ConnectedChoiceButtonGroup(
                options = NetworkPolicyManager.ShaperMode.entries,
                selected = shaperMode,
                label = { it.label },
                onSelect = { shaperMode = it },
                enabled = { !isApplying },
                scrollable = true,
            )
            if (status != null) {
                Text(
                    "Çekirdek desteği: HTB ${if (status.shaperHtbSupported) "✓" else "—"} · CAKE ${if (status.shaperCakeSupported) "✓" else "—"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = totalDownText,
                    onValueChange = { totalDownText = it.filter(Char::isDigit).take(4) },
                    label = { Text("Toplam indirme (Mbit/s)") },
                    singleLine = true,
                    isError = parsedDown == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = totalUpText,
                    onValueChange = { totalUpText = it.filter(Char::isDigit).take(4) },
                    label = { Text("Toplam yükleme (Mbit/s)") },
                    singleLine = true,
                    isError = parsedUp == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = minPctText,
                onValueChange = { minPctText = it.filter(Char::isDigit).take(3) },
                label = { Text("HTB minimum hız garantisi (%) — 10–100") },
                singleLine = true,
                isError = parsedMinPct == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("fq_codel adil kuyruklama", style = MaterialTheme.typography.bodyMediumEmphasized)
                    Text(
                        "Bufferbloat ve ping artışlarını azaltır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = fairQueue, onCheckedChange = { fairQueue = it }, enabled = !isApplying)
            }
            if (status != null) {
                val activeLabel = buildString {
                    append(if (status.qosApplied) "QoS aktif" else "QoS pasif")
                    status.qosProfile?.let { append(" ($it)") }
                    status.shaperBackend?.let { append(" · Motor: ${it.uppercase()}") }
                    if (status.shaperActiveClients > 0) append(" (${status.shaperActiveClients} cihaz)")
                    append(" · fq_codel: ")
                    append(if (status.qosFairQueueApplied) "açık" else "kapalı")
                    if (status.qosClientsCount > 0) append(" · ${status.qosClientsCount} özel cihaz")
                }
                Text(
                    activeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status.qosApplied || status.shaperBackend == "htb" || status.shaperBackend == "cake") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = {
                    onSave(
                        current.copy(
                            enabled = enabled,
                            profile = profile,
                            fairQueue = fairQueue,
                            shaperMode = shaperMode,
                            totalDownMbps = parsedDown ?: 0L,
                            totalUpMbps = parsedUp ?: 0L,
                            minGuaranteePct = parsedMinPct ?: 40,
                        ),
                    )
                },
                enabled = !isApplying && parsedDown != null && parsedUp != null && parsedMinPct != null,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) "Kaydediliyor…" else "QoS politikasını kaydet") }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun VpnPolicySection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSave: (NetworkPolicyManager.VpnPolicy) -> Unit,
) {
    val current = networkState?.vpn ?: NetworkPolicyManager.VpnPolicy()
    val status = networkState?.status
    val available = status?.vpnAvailableInterfaces.orEmpty()
    var enabled by remember(current.enabled) { mutableStateOf(current.enabled) }
    var iface by remember(current.interfaceName) { mutableStateOf(current.interfaceName) }
    var mode by remember(current.mode) { mutableStateOf(current.mode) }
    var killSwitch by remember(current.killSwitch) { mutableStateOf(current.killSwitch) }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Hotspot VPN tüneli", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Telefondaki aktif VPN arayüzü (tun0/wg0) üzerinden istemci trafiğini yönlendirir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            Text("VPN arayüzü", style = MaterialTheme.typography.labelLarge)
            val ifaceOptions = listOf(
                "" to (if (available.isNotEmpty()) "Otomatik (${available.first()})" else "Otomatik"),
            ) + (available + listOfNotNull(iface.takeIf(String::isNotBlank))).distinct().map { it to it }
            ConnectedChoiceButtonGroup(
                options = ifaceOptions,
                selected = ifaceOptions.firstOrNull { it.first == iface },
                label = { it.second },
                enabled = { !isApplying },
                onSelect = { (name, _) -> iface = name },
                scrollable = true,
            )
            ConnectedChoiceButtonGroup(
                options = NetworkPolicyManager.VpnMode.entries,
                selected = mode,
                label = { it.label },
                onSelect = { mode = it },
                enabled = { !isApplying },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Kill-Switch", style = MaterialTheme.typography.bodyMediumEmphasized)
                    Text(
                        "VPN bağlantısı koparsa trafiğin normal ağa sızmasını engeller.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = killSwitch, onCheckedChange = { killSwitch = it }, enabled = !isApplying)
            }
            if (status != null) {
                val label = when {
                    status.vpnApplied -> "VPN aktif: ${status.vpnInterface ?: "?"}"
                    status.vpnKillSwitchActive -> "VPN kapalı · Kill-Switch etkin (trafik engelli)"
                    available.isNotEmpty() -> "Pasif · Algılanan VPN: ${available.joinToString(", ")}"
                    else -> "Pasif · Aktif VPN arayüzü bulunamadı"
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
            Button(
                onClick = {
                    onSave(
                        current.copy(
                            enabled = enabled,
                            interfaceName = iface.trim(),
                            mode = mode,
                            killSwitch = killSwitch,
                        ),
                    )
                },
                enabled = !isApplying,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) "Kaydediliyor…" else "VPN politikasını kaydet") }
        }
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
    onCopyText: (String, String) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
) {
    val wg = networkState?.wireguard ?: NetworkPolicyManager.WireGuardPolicy()
    val ovpn = networkState?.openvpn ?: NetworkPolicyManager.OpenVpnPolicy()
    val status = networkState?.status
    val scope = rememberCoroutineScope()

    var enabled by remember(wg.enabled) { mutableStateOf(wg.enabled) }
    var role by remember(wg.role) { mutableStateOf(wg.role) }
    var address by remember(wg.address) { mutableStateOf(wg.address.ifBlank { if (wg.role == NetworkPolicyManager.WgRole.SERVER) "10.66.0.1/24" else "" }) }
    var listenPortText by remember(wg.listenPort) { mutableStateOf(if (wg.listenPort > 0) wg.listenPort.toString() else "51820") }
    var privateKey by remember(wg.privateKey) { mutableStateOf(wg.privateKey) }
    var publicKeyPreview by remember(status?.wgPublicKey) { mutableStateOf(status?.wgPublicKey.orEmpty()) }
    var autoRoute by remember(wg.autoRouteHotspot) { mutableStateOf(wg.autoRouteHotspot) }
    var peers by remember(wg.peers) { mutableStateOf(wg.peers) }

    var confInput by remember { mutableStateOf("") }
    var serverEndpoint by remember { mutableStateOf("") }
    var newPeerName by remember { mutableStateOf("") }
    var newPeerIp by remember { mutableStateOf("10.66.0.2/32") }
    var generatedClientConf by remember { mutableStateOf<String?>(null) }
    var showClientQr by remember { mutableStateOf<String?>(null) }
    var keygenBusy by remember { mutableStateOf(false) }

    var ovpnExpanded by remember { mutableStateOf(false) }
    var ovpnName by remember(ovpn.profileName) { mutableStateOf(ovpn.profileName.ifBlank { "profile.ovpn" }) }
    var ovpnContent by remember { mutableStateOf("") }

    val parsedPort = listenPortText.toIntOrNull()?.takeIf { it in 0..65535 } ?: NetworkPolicyManager.DEFAULT_WG_PORT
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

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Dahili WireGuard VPN", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Harici uygulama gerektirmeden Linux çekirdek WireGuard tüneli (istemci veya sunucu) yönetir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    shape = CircleShape,
                    color = if (status?.wgKernelSupported == true) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        if (status?.wgKernelSupported == true) "Çekirdek WG ✓" else "Çekirdek WG ✗",
                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status?.wgKernelSupported == true) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                if (status?.wgActive == true) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Text(
                            "${status.wgInterface ?: "wgpr0"} aktif · ${if (status.wgRole == "server") "Sunucu :${status.wgListenPort}" else "İstemci"}",
                            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Text(
                        if (status?.openvpnBinaryAvailable == true) "OpenVPN binary ✓" else "OpenVPN binary yok",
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
                OutlinedTextField(
                    value = confInput,
                    onValueChange = { confInput = it },
                    label = { Text("WireGuard .conf içeriğini yapıştır") },
                    placeholder = { Text("[Interface]\nPrivateKey = ...\nAddress = 10.66.0.2/24\n\n[Peer]\nPublicKey = ...\nEndpoint = host:51820") },
                    minLines = 3,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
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
                            onFailure = { onFeedback(it.message ?: "Geçersiz .conf dosyası.", true) },
                        )
                    },
                    enabled = !isApplying && confInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(".conf içe aktar ve etkinleştir") }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Hotspot trafiğini otomatik yönlendir", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Tünel açılınca bağlı cihazları wgpr0 üzerinden çıkarır.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = autoRoute, onCheckedChange = { autoRoute = it }, enabled = !isApplying)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it.trim() },
                        label = { Text("Tünel IP/CIDR") },
                        singleLine = true,
                        isError = address.isNotBlank() && !addrValid,
                        modifier = Modifier.weight(1.4f),
                    )
                    OutlinedTextField(
                        value = listenPortText,
                        onValueChange = { listenPortText = it.filter(Char::isDigit).take(5) },
                        label = { Text("UDP Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                val genServerKey: () -> Unit = {
                    if (!keygenBusy) scope.launch {
                        keygenBusy = true
                        val pair = onGenerateKeypair()
                        if (pair != null) {
                            privateKey = pair.first
                            publicKeyPreview = pair.second
                            onFeedback("Yeni X25519 sunucu anahtar çifti üretildi.", false)
                        } else {
                            onFeedback("Anahtar çifti üretilemedi (pocketd çalışıyor mu?).", true)
                        }
                        keygenBusy = false
                    }
                }
                ExpressiveButtonGroup {
                    customItem(
                        buttonGroupContent = {
                            val interactionSource = remember { MutableInteractionSource() }
                            FilledTonalButton(
                                onClick = genServerKey,
                                enabled = !isApplying && !keygenBusy,
                                interactionSource = interactionSource,
                                modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                shapes = ButtonDefaults.shapes(),
                            ) { Text(if (keygenBusy) "Üretiliyor…" else "Anahtar çifti üret", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                        },
                        menuContent = { state ->
                            DropdownMenuItem(
                                text = { Text("Anahtar çifti üret") },
                                enabled = !isApplying && !keygenBusy,
                                onClick = { state.dismiss(); genServerKey() },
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
                                ) { Text("Açık anahtarı kopyala", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                            },
                            menuContent = { state ->
                                DropdownMenuItem(
                                    text = { Text("Açık anahtarı kopyala") },
                                    onClick = { state.dismiss(); onCopyText("WG Public Key", publicKeyPreview) },
                                )
                            },
                        )
                    }
                }
                if (publicKeyPreview.isNotBlank()) {
                    Text(
                        "Sunucu açık anahtarı: $publicKeyPreview",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = serverEndpoint,
                    onValueChange = { serverEndpoint = it.trim() },
                    label = { Text("Dış erişim adresi (isteğe bağlı, ör. vpn.alan.com:51820)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPeerName,
                        onValueChange = { newPeerName = it.take(32) },
                        label = { Text("Yeni cihaz adı") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = newPeerIp,
                        onValueChange = { newPeerIp = it.trim() },
                        label = { Text("İstemci IP/CIDR") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (!NetworkPolicyManager.isValidIpCidr(newPeerIp)) {
                            onFeedback("Geçerli bir istemci IP/CIDR gir (ör. 10.66.0.2/32).", true)
                            return@OutlinedButton
                        }
                        if (!keygenBusy) scope.launch {
                            keygenBusy = true
                            val pair = onGenerateKeypair()
                            if (pair != null) {
                                val peer = NetworkPolicyManager.WgPeer(
                                    name = newPeerName.trim().ifBlank { "İstemci ${peers.size + 1}" },
                                    publicKey = pair.second,
                                    allowedIps = listOf(newPeerIp.trim()),
                                )
                                peers = peers + peer
                                val ep = serverEndpoint.trim().ifBlank { "<TELEFON_IP>:$parsedPort" }
                                generatedClientConf = NetworkPolicyManager.renderWireGuardClientConf(
                                    serverPubKey = publicKeyPreview.ifBlank { "<SUNUCU_ACIK_ANAHTARI>" },
                                    serverEndpoint = ep,
                                    clientPrivKey = pair.first,
                                    clientAddress = newPeerIp.trim(),
                                )
                                newPeerName = ""
                                newPeerIp = "10.66.0.${(peers.size + 2).coerceAtMost(254)}/32"
                                onFeedback("Eş eklendi ve istemci .conf oluşturuldu. Kaydetmeyi unutma.", false)
                            } else {
                                onFeedback("İstemci anahtar çifti üretilemedi.", true)
                            }
                            keygenBusy = false
                        }
                    },
                    enabled = !isApplying && !keygenBusy,
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes(),
                ) { Text("+ Eş ekle ve istemci .conf üret") }

                generatedClientConf?.let { clientConf ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Oluşturulan istemci yapılandırması (yalnızca bir kez gösterilir)", style = MaterialTheme.typography.labelMedium)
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
                                        ) { Text("Kopyala", maxLines = 1, softWrap = false) }
                                    },
                                    menuContent = { state ->
                                        DropdownMenuItem(
                                            text = { Text("Kopyala") },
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
                                        ) { Text("QR Göster", maxLines = 1, softWrap = false) }
                                    },
                                    menuContent = { state ->
                                        DropdownMenuItem(
                                            text = { Text("QR Göster") },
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
                                        ) { Text("Kapat", maxLines = 1, softWrap = false) }
                                    },
                                    menuContent = { state ->
                                        DropdownMenuItem(
                                            text = { Text("Kapat") },
                                            onClick = { state.dismiss(); generatedClientConf = null },
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (peers.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Tanımlı eşler (${peers.size})", style = MaterialTheme.typography.labelLarge)
                val statusByPub = status?.wgPeers.orEmpty().associateBy { it.publicKey }
                peers.forEach { peer ->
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
                                        add("El sıkışma: ${ageSec} sn önce")
                                    }
                                }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = { peers = peers.filterNot { it.publicKey == peer.publicKey } },
                            enabled = !isApplying,
                         shapes = ButtonDefaults.shapes(),) { Text("Sil", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }

            UnsavedChangesBanner(visible = hasUnsavedChanges)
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
            ) { Text(if (isApplying) "Kaydediliyor…" else if (enabled) "WireGuard kaydet" else "WireGuard kapat / kaydet") }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("OpenVPN (.ovpn) profil içe aktarma", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { ovpnExpanded = !ovpnExpanded }, shapes = ButtonDefaults.shapes()) {
                    Text(if (ovpnExpanded) "Gizle" else "Aç")
                }
            }
            ExpressiveExpandable(visible = ovpnExpanded, verticalSpacing = 8.dp) {
                Text(
                    if (status?.openvpnBinaryAvailable == true) {
                        "OpenVPN binary bulundu; yüklenen profil tunpr0 üzerinde yönetilir."
                    } else {
                        "Bu cihazda OpenVPN binary kurulu değil. Profil güvenli şekilde saklanır; yerel tünel için çekirdek WireGuard önerilir."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = ovpnName,
                    onValueChange = { ovpnName = it.take(64) },
                    label = { Text("Profil adı") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = ovpnContent,
                    onValueChange = { ovpnContent = it },
                    label = { Text(".ovpn içeriğini yapıştır") },
                    minLines = 3,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
                FilledTonalButton(
                    onClick = {
                        onSaveOpenVpn(
                            ovpn.copy(enabled = status?.openvpnBinaryAvailable == true, profileName = ovpnName.trim()),
                            ovpnContent,
                        )
                        ovpnContent = ""
                    },
                    enabled = !isApplying && ovpnContent.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(".ovpn profilini kaydet") }
            }
        }
    }
    showClientQr?.let { conf ->
        QrCodeDialog(
            title = "WireGuard İstemci QR",
            payload = conf,
            subtitle = "WireGuard uygulamasından QR ile tara.",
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
) {
    val portal = networkState?.portal ?: NetworkPolicyManager.PortalPolicy()
    val status = networkState?.status

    var enabled by remember(portal.enabled) { mutableStateOf(portal.enabled) }
    var mode by remember(portal.mode) { mutableStateOf(portal.mode) }
    var title by remember(portal.title) { mutableStateOf(portal.title) }
    var message by remember(portal.message) { mutableStateOf(portal.message) }
    var sessionMinText by remember(portal.sessionMinutes) { mutableStateOf(portal.sessionMinutes.toString()) }
    var bypassMacs by remember(portal.bypassMacs) { mutableStateOf(portal.bypassMacs) }
    var vouchers by remember(portal.vouchers) { mutableStateOf(portal.vouchers) }

    var newLabel by remember { mutableStateOf("") }
    var newDurText by remember { mutableStateOf("60") }
    var newMaxText by remember { mutableStateOf("1") }
    var qrVoucher by remember { mutableStateOf<NetworkPolicyManager.PortalVoucher?>(null) }

    val parsedSessionMin = sessionMinText.toIntOrNull()?.coerceIn(5, 43200) ?: 60
    val hasUnsavedChanges = enabled != portal.enabled ||
        mode != portal.mode ||
        title.trim() != portal.title ||
        message.trim() != portal.message ||
        parsedSessionMin != portal.sessionMinutes ||
        bypassMacs != portal.bypassMacs ||
        vouchers != portal.vouchers
    val knownMacs = remember(clients, deviceNames, bypassMacs) {
        val map = linkedMapOf<String, String>()
        clients.forEach { map[it.mac.lowercase()] = deviceNames[it.mac.lowercase()] ?: it.displayName ?: it.mac }
        bypassMacs.forEach { m -> map.putIfAbsent(m.lowercase(), deviceNames[m.lowercase()] ?: m) }
        map.entries.toList()
    }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Captive Portal / Misafir Erişim", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Yeni misafir cihazları karşılama/onay sayfasına veya erişim kodu (voucher) girişine yönlendirir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    shape = CircleShape,
                    color = if (status?.portalActive == true) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Text(
                        if (status?.portalActive == true) "Aktif :${status.portalPort} · ${status.portalSessionsCount} oturum" else "Pasif",
                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status?.portalActive == true) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (vouchers.isNotEmpty()) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Text(
                            "${vouchers.size} erişim kodu",
                            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            ConnectedChoiceButtonGroup(
                options = NetworkPolicyManager.PortalMode.entries,
                selected = mode,
                label = { it.label },
                enabled = { !isApplying },
                onSelect = { mode = it },
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(80) },
                label = { Text("Portal başlığı") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = message,
                onValueChange = { message = it.take(240) },
                label = { Text("Karşılama mesajı") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = sessionMinText,
                onValueChange = { sessionMinText = it.filter(Char::isDigit).take(5) },
                label = { Text("Varsayılan oturum süresi (dakika)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            val sessionPresets = listOf(30 to "30 dk", 60 to "1 saat", 180 to "3 saat", 1440 to "24 saat")
            ConnectedChoiceButtonGroup(
                options = sessionPresets,
                selected = sessionPresets.firstOrNull { (mins, _) -> parsedSessionMin == mins },
                label = { it.second },
                onSelect = { (mins, _) ->
                    sessionMinText = mins.toString()
                    newDurText = mins.toString()
                },
                scrollable = true,
            )

            if (knownMacs.isNotEmpty()) {
                Text("Muaf cihazlar (portal sormaz)", style = MaterialTheme.typography.labelLarge)
                val bypassOptions = knownMacs.map { it.key to it.value }
                ConnectedMultiChoiceButtonGroup(
                    options = bypassOptions,
                    selected = bypassOptions.filter { it.first in bypassMacs }.toSet(),
                    label = { it.second },
                    onToggle = { (mac, _) ->
                        bypassMacs = if (mac in bypassMacs) bypassMacs - mac else (bypassMacs + mac).distinct().sorted()
                    },
                    scrollable = true,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("Erişim kodları (Voucher)", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newLabel,
                    onValueChange = { newLabel = it.take(40) },
                    label = { Text("Etiket") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f),
                )
                OutlinedTextField(
                    value = newDurText,
                    onValueChange = { newDurText = it.filter(Char::isDigit).take(5) },
                    label = { Text("Dk") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.7f),
                )
                OutlinedTextField(
                    value = newMaxText,
                    onValueChange = { newMaxText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Adet") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.7f),
                )
            }
            OutlinedButton(
                onClick = {
                    val code = NetworkPolicyManager.generateVoucherCode()
                    val v = NetworkPolicyManager.PortalVoucher(
                        code = code,
                        label = newLabel.trim().ifBlank { "Misafir" },
                        durationMinutes = (newDurText.toIntOrNull() ?: parsedSessionMin).coerceIn(1, 43200),
                        maxUses = (newMaxText.toIntOrNull() ?: 1).coerceIn(1, 100),
                        enabled = true,
                    )
                    vouchers = vouchers + v
                    newLabel = ""
                    onCopyText("Voucher", code)
                    onFeedback("Erişim kodu üretildi ve kopyalandı: $code (kaydetmeyi unutma)", false)
                },
                enabled = !isApplying,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text("+ Yeni erişim kodu üret") }

            vouchers.forEach { v ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(v.code, style = MaterialTheme.typography.bodyMediumEmphasized.copy(fontFamily = FontFamily.Monospace))
                        Text(
                            "${v.label.ifBlank { "Misafir" }} · ${v.durationMinutes} dk · ${v.maxUses} kullanım",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { qrVoucher = v }, shapes = ButtonDefaults.shapes()) { Text("QR") }
                    TextButton(onClick = { onCopyText("Voucher", v.code) }, shapes = ButtonDefaults.shapes()) { Text("Kopyala") }
                    TextButton(
                        onClick = { vouchers = vouchers.filterNot { it.code == v.code } },
                        enabled = !isApplying,
                     shapes = ButtonDefaults.shapes(),) { Text("Sil", color = MaterialTheme.colorScheme.error) }
                }
            }

            if (status?.portalSessions.orEmpty().isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Aktif misafir oturumları (${status?.portalSessions?.size ?: 0})", style = MaterialTheme.typography.labelLarge)
                val nowSec = System.currentTimeMillis() / 1000L
                status?.portalSessions.orEmpty().forEach { s ->
                    val remMin = ((s.expiresAtEpoch - nowSec) / 60L).coerceAtLeast(0L)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(deviceNames[s.mac.lowercase()] ?: s.mac, style = MaterialTheme.typography.bodyMediumEmphasized)
                            Text(
                                "${s.ip.ifBlank { s.mac }} · ${remMin} dk kaldı" + if (s.voucherCode.isNotBlank()) " · ${s.voucherCode}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { onRevokeSession(s.mac) }, enabled = !isApplying, shapes = ButtonDefaults.shapes()) {
                            Text("Kes", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            UnsavedChangesBanner(visible = hasUnsavedChanges)
            Button(
                onClick = {
                    onSave(
                        portal.copy(
                            enabled = enabled,
                            mode = mode,
                            title = title.trim().ifBlank { "Misafir Wi-Fi Erişimi" },
                            message = message.trim().ifBlank { "Devam etmek için koşulları onaylayın veya erişim kodunuzu girin." },
                            sessionMinutes = parsedSessionMin,
                            bypassMacs = bypassMacs,
                            vouchers = vouchers,
                        ),
                    )
                },
                enabled = !isApplying,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) "Kaydediliyor…" else if (enabled) "Captive Portal kaydet" else "Portal kapat / kaydet") }
        }
    }
    qrVoucher?.let { v ->
        QrCodeDialog(
            title = "Misafir Erişim Kodu",
            payload = v.code,
            subtitle = "${v.code} · ${v.label.ifBlank { "Misafir" }} (${v.durationMinutes} dk)",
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
) {
    val current = networkState?.wan ?: NetworkPolicyManager.WanPolicy()
    val status = networkState?.status
    val available = status?.wanAvailable.orEmpty()
    var mode by remember(current.mode) { mutableStateOf(current.mode) }
    var iface by remember(current.interfaceName) { mutableStateOf(current.interfaceName) }
    var fallback by remember(current.fallbackToAuto) { mutableStateOf(current.fallbackToAuto) }
    var failoverEnabled by remember(current.failoverEnabled) { mutableStateOf(current.failoverEnabled) }
    var backupMode by remember(current.backupMode) { mutableStateOf(current.backupMode) }
    var watchdogHost by remember(current.watchdogHost) { mutableStateOf(current.watchdogHost) }
    var checkIntervalText by remember(current.checkIntervalSec) { mutableStateOf(current.checkIntervalSec.toString()) }
    var failThresholdText by remember(current.failThreshold) { mutableStateOf(current.failThreshold.toString()) }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Hotspot trafiğinin çıkacağı internet kaynağını (Mobil veri, Wi-Fi veya USB tethering) seçer.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ConnectedChoiceButtonGroup(
                options = NetworkPolicyManager.WanMode.entries,
                selected = mode,
                label = { it.label },
                onSelect = { mode = it },
                enabled = { !isApplying },
                scrollable = true,
            )
            ExpressiveExpandable(visible = available.isNotEmpty() || mode == NetworkPolicyManager.WanMode.CUSTOM, verticalSpacing = 8.dp) {
                Text("Aday arayüzler", style = MaterialTheme.typography.labelLarge)
                val candidateOptions = listOf("" to "Otomatik seç") +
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
                    Text("Otomatik kaynağa dön", style = MaterialTheme.typography.bodyMediumEmphasized)
                    Text(
                        "Seçili kaynak koparsa Android varsayılan çıkışını kullanır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = fallback, onCheckedChange = { fallback = it }, enabled = !isApplying)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Otomatik WAN Failover & Watchdog", style = MaterialTheme.typography.bodyMediumEmphasized)
                    Text(
                        "Birincil WAN ping yanıtı kesilince otomatik yedek kaynağa geçer; düzelince geri döner.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = failoverEnabled, onCheckedChange = { failoverEnabled = it }, enabled = !isApplying)
            }
            ExpressiveExpandable(visible = failoverEnabled, verticalSpacing = 8.dp) {
                Text("Yedek WAN kaynağı", style = MaterialTheme.typography.labelLarge)
                ConnectedChoiceButtonGroup(
                    options = listOf(
                        NetworkPolicyManager.WanMode.CELLULAR,
                        NetworkPolicyManager.WanMode.WIFI,
                        NetworkPolicyManager.WanMode.USB,
                        NetworkPolicyManager.WanMode.AUTO,
                    ),
                    selected = backupMode,
                    label = { it.label },
                    onSelect = { backupMode = it },
                    enabled = { !isApplying },
                    scrollable = true,
                )
                OutlinedTextField(
                    value = watchdogHost,
                    onValueChange = { watchdogHost = it.filter { ch -> ch.isDigit() || ch == '.' }.take(15) },
                    label = { Text("Watchdog ping hedefi (IPv4)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = checkIntervalText,
                        onValueChange = { checkIntervalText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Aralık (sn)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = failThresholdText,
                        onValueChange = { failThresholdText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hata eşiği") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (status != null) {
                val activeLabel = buildString {
                    when {
                        status.wanFailoverActive -> append("Failover aktif (yedek): ")
                        status.wanApplied -> append("Seçili WAN aktif: ")
                        else -> append("Varsayılan WAN: ")
                    }
                    append(status.wanInterface ?: status.wanDefaultInterface ?: "Bilinmiyor")
                    if (status.wanLatencyMs > 0L) append(" · ${status.wanLatencyMs} ms")
                    if (status.wanFailCount > 0) append(" · ${status.wanFailCount} hata")
                    if (available.isNotEmpty()) {
                        append(" · Adaylar: ")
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
            Button(
                onClick = {
                    onSave(
                        NetworkPolicyManager.WanPolicy(
                            mode = mode,
                            interfaceName = iface.trim(),
                            fallbackToAuto = fallback,
                            failoverEnabled = failoverEnabled,
                            backupMode = backupMode,
                            watchdogHost = watchdogHost.trim().ifBlank { "1.1.1.1" },
                            checkIntervalSec = checkIntervalText.toIntOrNull()?.coerceIn(5, 120) ?: 15,
                            failThreshold = failThresholdText.toIntOrNull()?.coerceIn(1, 10) ?: 3,
                        ),
                    )
                },
                enabled = !isApplying && (mode != NetworkPolicyManager.WanMode.CUSTOM || iface.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) "Kaydediliyor…" else "WAN politikasını kaydet") }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun PortForwardSection(
    networkState: NetworkPolicyManager.NetworkState?,
    knownMacs: Map<String, String>,
    isApplying: Boolean,
    onSave: (List<NetworkPolicyManager.PortForwardRule>) -> Unit,
) {
    val rules = networkState?.portForwards.orEmpty()
    val applied = networkState?.status?.portForwardsApplied ?: 0
    var name by remember { mutableStateOf("") }
    var proto by remember { mutableStateOf(NetworkPolicyManager.PortForwardProtocol.TCP) }
    var extPortText by remember { mutableStateOf("") }
    var tgtPortText by remember { mutableStateOf("") }
    var targetMac by remember { mutableStateOf("") }
    var targetIp by remember { mutableStateOf("") }

    val extPort = extPortText.toIntOrNull()?.takeIf { it in 1..65535 }
    val tgtPort = tgtPortText.toIntOrNull()?.takeIf { it in 1..65535 } ?: extPort
    val canAdd = !isApplying && extPort != null && tgtPort != null &&
        (targetMac.isNotBlank() || NetworkPolicyManager.isValidTargetIp(targetIp))

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Dış portları seçili cihaza (MAC veya IPv4) yönlendirir. Mobil operatör CGNAT arkasında çalışmayabilir. Aktif: $applied",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            rules.forEachIndexed { idx, rule ->
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                rule.name.ifBlank { rule.protocol.label },
                                style = MaterialTheme.typography.bodyMediumEmphasized,
                            )
                            Text(
                                "${rule.protocol.label} ${rule.externalPort} → ${rule.targetMac.ifBlank { rule.targetIp }}:${rule.targetPort}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { checked ->
                                onSave(rules.mapIndexed { i, item -> if (i == idx) item.copy(enabled = checked) else item })
                            },
                            enabled = !isApplying,
                        )
                        TextButton(
                            onClick = { onSave(rules.filterIndexed { i, _ -> i != idx }) },
                            enabled = !isApplying,
                         shapes = ButtonDefaults.shapes(),) { Text("Sil") }
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, label = { Text("Kural adı (opsiyonel)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            ConnectedChoiceButtonGroup(
                options = NetworkPolicyManager.PortForwardProtocol.entries,
                selected = proto,
                label = { it.label },
                onSelect = { proto = it },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(value = extPortText, onValueChange = { extPortText = it.filter(Char::isDigit).take(5) }, label = { Text("Dış port") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = tgtPortText, onValueChange = { tgtPortText = it.filter(Char::isDigit).take(5) }, label = { Text("Hedef port") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            if (knownMacs.isNotEmpty()) {
                val targetDeviceOptions = listOf("" to "IP ile") +
                    knownMacs.entries.take(6).map { (mac, label) -> mac to label.take(18) }
                ConnectedChoiceButtonGroup(
                    options = targetDeviceOptions,
                    selected = targetDeviceOptions.firstOrNull { it.first == targetMac },
                    label = { it.second },
                    onSelect = { (mac, _) -> targetMac = mac },
                    scrollable = true,
                )
            }
            OutlinedTextField(value = targetIp, onValueChange = { targetIp = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ':' || ch in 'a'..'f' || ch in 'A'..'F' }.take(45) }, label = { Text("veya Hedef IPv4 / IPv6") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            FilledTonalButton(
                onClick = {
                    val newRule = NetworkPolicyManager.PortForwardRule(
                        enabled = true,
                        name = name.trim(),
                        protocol = proto,
                        externalPort = extPort!!,
                        targetIp = if (targetMac.isBlank()) targetIp.trim() else "",
                        targetMac = targetMac,
                        targetPort = tgtPort!!,
                    )
                    onSave(rules + newRule)
                    name = ""; extPortText = ""; tgtPortText = ""; targetIp = ""
                },
                enabled = canAdd,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text("Port yönlendirme ekle") }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun StaticRoutesSection(
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSave: (List<NetworkPolicyManager.StaticRouteRule>) -> Unit,
) {
    val rules = networkState?.staticRoutes.orEmpty()
    val applied = networkState?.status?.staticRoutesApplied ?: 0
    var name by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var gateway by remember { mutableStateOf("") }
    var iface by remember { mutableStateOf("") }

    val canAdd = !isApplying && NetworkPolicyManager.isValidIpCidr(destination) &&
        ((if (destination.contains(':')) NetworkPolicyManager.isValidIpv6(gateway) else NetworkPolicyManager.isValidDnsIpv4(gateway)) || iface.isNotBlank())

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Hotspot alt ağı için özel yönlendirme tablosu (192). Aktif: $applied",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            rules.forEachIndexed { idx, route ->
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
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
                        Switch(
                            checked = route.enabled,
                            onCheckedChange = { checked ->
                                onSave(rules.mapIndexed { i, item -> if (i == idx) item.copy(enabled = checked) else item })
                            },
                            enabled = !isApplying,
                        )
                        TextButton(
                            onClick = { onSave(rules.filterIndexed { i, _ -> i != idx }) },
                            enabled = !isApplying,
                         shapes = ButtonDefaults.shapes(),) { Text("Sil") }
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, label = { Text("Rota adı (opsiyonel)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = destination, onValueChange = { destination = it.trim() }, label = { Text("Hedef CIDR (örn: 192.168.50.0/24)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(value = gateway, onValueChange = { gateway = it.filter { ch -> ch.isDigit() || ch == '.' }.take(15) }, label = { Text("Ağ geçidi") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = iface, onValueChange = { iface = it.trim().take(15) }, label = { Text("Arayüz") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            FilledTonalButton(
                onClick = {
                    onSave(rules + NetworkPolicyManager.StaticRouteRule(true, name.trim(), destination.trim(), gateway.trim(), iface.trim()))
                    name = ""; destination = ""; gateway = ""; iface = ""
                },
                enabled = canAdd,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text("Statik rota ekle") }
        }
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
) {
    val cur = networkState?.dhcp ?: NetworkPolicyManager.DhcpPolicy()
    val status = networkState?.status
    var enabled by remember(cur.enabled) { mutableStateOf(cur.enabled) }
    var mode by remember(cur.mode) { mutableStateOf(cur.mode) }
    var customSubnet by remember(cur.customSubnet) { mutableStateOf(cur.customSubnet) }
    var poolStart by remember(cur.poolStart) { mutableStateOf(cur.poolStart) }
    var poolEnd by remember(cur.poolEnd) { mutableStateOf(cur.poolEnd) }
    var leaseText by remember(cur.leaseSeconds) { mutableStateOf(cur.leaseSeconds.toString()) }
    var dnsServer by remember(cur.dnsServer) { mutableStateOf(cur.dnsServer) }
    var reservations by remember(cur.reservations) { mutableStateOf(cur.reservations) }

    var showAdd by remember { mutableStateOf(false) }
    var resMac by remember { mutableStateOf("") }
    var resIp by remember { mutableStateOf("") }
    var resHost by remember { mutableStateOf("") }
    val subnetValid = customSubnet.isBlank() || NetworkPolicyManager.isValidHostIpv4Cidr(customSubnet)
    val startValid = poolStart.isBlank() || NetworkPolicyManager.isValidDnsIpv4(poolStart)
    val endValid = poolEnd.isBlank() || NetworkPolicyManager.isValidDnsIpv4(poolEnd)
    val dnsValid = dnsServer.isBlank() || NetworkPolicyManager.isValidDnsIpv4(dnsServer)
    val leaseVal = leaseText.toIntOrNull()?.takeIf { it in 300..86400 }
    val resValid = resMac.trim().matches(Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")) &&
        NetworkPolicyManager.isValidDnsIpv4(resIp)

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("DHCP rezervasyonu & özel havuz", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Android network_stack'e dokunmadan PR_DHCP yönlendirmesiyle sabit IP rezervasyonu veya özel alt ağ/havuz sunar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            if (status != null) {
                val summary = buildString {
                    append(if (status.dhcpServerActive) "DHCPd aktif" else "DHCPd pasif")
                    status.dhcpGateway?.let { append(" · GW $it") }
                    status.dhcpSubnet?.let { append(" ($it)") }
                    if (!status.dhcpPoolRange.isNullOrBlank()) append(" · Havuz ${status.dhcpPoolRange}")
                    if (status.dhcpReservationsCount > 0) append(" · ${status.dhcpReservationsCount} rez.")
                }
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status.dhcpServerActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ConnectedChoiceButtonGroup(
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
                        label = { Text("Özel alt ağ (opsiyonel, ör. 192.168.50.1/24)") },
                        singleLine = true,
                        isError = !subnetValid,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = poolStart,
                            onValueChange = { poolStart = it.trim().take(15) },
                            label = { Text("Havuz başlangıç") },
                            singleLine = true,
                            isError = !startValid,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = poolEnd,
                            onValueChange = { poolEnd = it.trim().take(15) },
                            label = { Text("Havuz bitiş") },
                            singleLine = true,
                            isError = !endValid,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = leaseText,
                            onValueChange = { leaseText = it.filter(Char::isDigit).take(5) },
                            label = { Text("Kira süresi (sn)") },
                            singleLine = true,
                            isError = leaseVal == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = dnsServer,
                            onValueChange = { dnsServer = it.trim().take(15) },
                            label = { Text("Dağıtılacak DNS") },
                            singleLine = true,
                            isError = !dnsValid,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Sabit IP rezervasyonları (${reservations.size})", style = MaterialTheme.typography.titleSmallEmphasized, modifier = Modifier.weight(1f))
                TextButton(onClick = { showAdd = !showAdd }, shapes = ButtonDefaults.shapes()) { Text(if (showAdd) "Gizle" else "+ Rezervasyon") }
            }
            reservations.forEachIndexed { idx, r ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.hostname.ifBlank { r.mac }, style = MaterialTheme.typography.bodyMediumEmphasized)
                        Text("${r.mac} → ${r.ipv4}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(
                        onClick = { reservations = reservations.toMutableList().also { it.removeAt(idx) } },
                        enabled = !isApplying,
                     shapes = ButtonDefaults.shapes(),) { Text("Sil", color = MaterialTheme.colorScheme.error) }
                }
            }
            ExpressiveExpandable(visible = showAdd, verticalSpacing = 0.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (clients.isNotEmpty()) {
                        val dhcpClientOptions = clients.distinctBy { it.mac.lowercase() }.take(8)
                        ConnectedChoiceButtonGroup(
                            options = dhcpClientOptions,
                            selected = dhcpClientOptions.firstOrNull { it.mac.equals(resMac, ignoreCase = true) },
                            label = { c -> deviceNames[c.mac.lowercase()] ?: c.address },
                            onSelect = { c ->
                                val m = c.mac.lowercase()
                                resMac = m
                                if (resIp.isBlank()) resIp = c.address
                                if (resHost.isBlank()) resHost = deviceNames[m].orEmpty()
                            },
                            scrollable = true,
                        )
                    }
                    OutlinedTextField(value = resMac, onValueChange = { resMac = it.trim().take(17) }, label = { Text("MAC adresi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = resIp, onValueChange = { resIp = it.trim().take(15) }, label = { Text("Sabit IPv4") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = resHost, onValueChange = { resHost = it.trim().take(32) }, label = { Text("Cihaz adı") }, singleLine = true, modifier = Modifier.weight(1f))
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
                    ) { Text("Listeye ekle (aşağıdan kaydet)") }
                }
            }
            FilledTonalButton(
                onClick = {
                    onSave(
                        cur.copy(
                            enabled = enabled,
                            mode = mode,
                            customSubnet = customSubnet.trim(),
                            poolStart = poolStart.trim(),
                            poolEnd = poolEnd.trim(),
                            leaseSeconds = leaseVal ?: 3600,
                            dnsServer = dnsServer.trim(),
                            reservations = reservations,
                        ),
                    )
                },
                enabled = !isApplying && subnetValid && startValid && endValid && dnsValid && leaseVal != null,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) "Kaydediliyor…" else "DHCP ayarlarını kaydet") }
        }
    }
}

@Composable
internal fun DhcpLeasesSection(leases: List<NetworkPolicyManager.DhcpLeaseInfo>) {
    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (leases.isEmpty()) {
                Text(
                    "Aktif DHCP kirası kaydı bulunamadı. Android network_stack yeni kira verdikçe burada görünür.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                leases.forEach { lease ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(lease.hostname.ifBlank { lease.mac }, style = MaterialTheme.typography.bodyMediumEmphasized)
                            Text(lease.mac, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                lease.ipv4,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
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
    val scope = rememberCoroutineScope()
    var hostInput by remember { mutableStateOf("1.1.1.1") }
    var macInput by remember { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf<String?>(null) }
    var toolResult by remember { mutableStateOf<NetworkToolsManager.ToolResult?>(null) }

    val validHost = NetworkToolsManager.isValidHost(hostInput)
    val validMac = NetworkToolsManager.isValidMac(macInput)

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Bağlantı ve rota testi", style = MaterialTheme.typography.titleMediumEmphasized)
            OutlinedTextField(
                value = hostInput,
                onValueChange = { hostInput = it.trim().take(128) },
                label = { Text("Hedef alan adı veya IP") },
                singleLine = true,
                isError = hostInput.isNotBlank() && !validHost,
                modifier = Modifier.fillMaxWidth(),
            )
            ExpressiveActionButtonGroup(
                options = listOf("ping" to "Ping", "traceroute" to "Traceroute", "dns" to "DNS Sorgula"),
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
            Text("Wake-on-LAN (Cihaz uyandır)", style = MaterialTheme.typography.titleMediumEmphasized)
            OutlinedTextField(
                value = macInput,
                onValueChange = { macInput = it.trim().lowercase().take(17) },
                label = { Text("Hedef MAC (aa:bb:cc:dd:ee:ff)") },
                singleLine = true,
                isError = macInput.isNotBlank() && !validMac,
                modifier = Modifier.fillMaxWidth(),
            )
            if (clients.isNotEmpty()) {
                val wolClients = clients.take(6)
                ConnectedChoiceButtonGroup(
                    options = wolClients,
                    selected = wolClients.firstOrNull { macInput.equals(it.mac, ignoreCase = true) },
                    label = { client -> deviceNames[client.mac.lowercase()] ?: client.displayName ?: client.address },
                    onSelect = { client -> macInput = client.mac.lowercase() },
                    scrollable = true,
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
            ) { Text("Uyandır (WoL)") }

            if (isRunning) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LoadingIndicator()
                    Text("${activeTool ?: "Araç"} çalışıyor…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            toolResult?.let { res ->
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
                            Text(
                                "${res.durationMs} ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (res.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        Text(
                            res.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (res.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onErrorContainer,
                        )
                        if (res.output.isNotBlank()) {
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

    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Canlı bağlantılar") },
            navigationIcon = {
                IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri")
                }
            },
            actions = {
                FilledTonalToggleButton(
                    checked = autoRefresh,
                    onCheckedChange = { autoRefresh = it },
                    shapes = ToggleButtonDefaults.shapesFor(FilledTonalToggleButtonDefaults.size),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(
                        if (autoRefresh) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (autoRefresh) "3 sn" else "Durdu", maxLines = 1, softWrap = false)
                }
                IconButton(
                    onClick = { scope.launch { refreshOnce() } },
                    enabled = !isLoading,
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Yenile")
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "conntrack_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    snapshot?.takeIf { it.ok }?.let { snap ->
                        val summary = "${snap.totalCount} aktif akış" +
                            if (snap.hotspotInterface.isNotBlank()) " · ${snap.hotspotInterface}" else ""
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ExpressiveSearchField(
                        value = query,
                        onValueChange = { query = it.take(64) },
                        placeholder = "IP, port, servis veya cihaz ara",
                    )
                    val protoOptions = listOf("all" to "Tümü", "tcp" to "TCP", "udp" to "UDP")
                    ConnectedChoiceButtonGroup(
                        options = protoOptions,
                        selected = protoOptions.firstOrNull { (key, _) -> protoFilter == key },
                        label = { it.second },
                        onSelect = { (key, _) -> protoFilter = key },
                    )
                    if (clients.isNotEmpty()) {
                        val clientFilterOptions = listOf("" to "Tüm cihazlar") +
                            clients.take(8).map { client ->
                                val mac = client.mac.lowercase()
                                mac to (deviceNames[mac] ?: client.displayName ?: client.address)
                            }
                        ConnectedChoiceButtonGroup(
                            options = clientFilterOptions,
                            selected = clientFilterOptions.firstOrNull { it.first == macFilter },
                            label = { it.second },
                            onSelect = { (mac, _) -> macFilter = mac },
                            scrollable = true,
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
                            "Canlı bağlantılar yükleniyor…",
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
                        title = "Bağlantı listesi alınamadı",
                        body = snapshot?.error ?: "Root erişimi veya pocketd servisi gerekli.",
                    )
                }
            }

            if (snapshot?.ok == true && filtered.isEmpty()) {
                item(key = "conntrack_empty") {
                    EmptyState(
                        icon = Icons.Outlined.Hub,
                        title = "Aktif bağlantı yok",
                        body = "Filtreye uyan aktif IPv4 akışı bulunamadı.",
                    )
                }
            }

            items(
                items = filtered,
                key = { "${it.protocol}-${it.srcIp}:${it.srcPort}-${it.dstIp}:${it.dstPort}" },
            ) { entry ->
                val flowKey = "${entry.protocol}-${entry.srcIp}:${entry.srcPort}-${entry.dstIp}:${entry.dstPort}"
                val devName = deviceNames[entry.clientMac]
                    ?: clients.firstOrNull { it.mac.equals(entry.clientMac, ignoreCase = true) }?.displayName
                    ?: entry.srcIp
                val service = entry.serviceLabel()
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "${entry.dstIp}:${entry.dstPort}" + (service?.let { " · $it" } ?: ""),
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "$devName (${entry.srcIp}:${entry.srcPort})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        killingKey = flowKey
                                        val res = ConntrackManager.kill(entry)
                                        onFeedback(res.message, !res.success)
                                        onLogAction(
                                            "Bağlantı kesme",
                                            "${entry.protocol.uppercase()} $devName → ${entry.dstIp}:${entry.dstPort} · ${res.message}",
                                            res.success,
                                        )
                                        killingKey = null
                                        refreshOnce()
                                    }
                                },
                                enabled = killingKey == null,
                             shapes = ButtonDefaults.shapes(),) {
                                Text(if (killingKey == flowKey) "…" else "Kes", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = if (entry.state == "ESTABLISHED" || entry.assured) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Text(
                                    "${entry.protocol.uppercase()} · ${entry.state}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.state == "ESTABLISHED" || entry.assured) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            Text(
                                if (entry.totalBytes > 0L) "↓ ${formatBytes(entry.rxBytes)} · ↑ ${formatBytes(entry.txBytes)}"
                                else "TTL ${entry.ttlSeconds} sn",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
) {
    val scope = rememberCoroutineScope()
    val current = networkState?.alerts ?: NetworkPolicyManager.AlertPolicy()
    var enabled by remember(current.enabled) { mutableStateOf(current.enabled) }
    var webhookUrl by remember(current.webhookUrl) { mutableStateOf(current.webhookUrl) }
    var notifyQuota80 by remember(current.notifyQuota80) { mutableStateOf(current.notifyQuota80) }
    var notifyQuota100 by remember(current.notifyQuota100) { mutableStateOf(current.notifyQuota100) }
    var notifyUnknown by remember(current.notifyUnknownClient) { mutableStateOf(current.notifyUnknownClient) }
    var notifyFailover by remember(current.notifyWanFailover) { mutableStateOf(current.notifyWanFailover) }
    var isTesting by remember { mutableStateOf(false) }
    var alertsSnap by remember { mutableStateOf<AlertManager.AlertsSnapshot?>(null) }
    var showFeed by remember { mutableStateOf(false) }

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Webhook ile olay gönder", style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(
                        "Discord, Slack, ntfy veya özel HTTP uç noktasına JSON bildirimi gönderir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isApplying)
            }
            ExpressiveExpandable(visible = enabled, verticalSpacing = 8.dp) {
                OutlinedTextField(
                    value = webhookUrl,
                    onValueChange = { webhookUrl = it.trim().take(512) },
                    label = { Text("Webhook URL (https://...)") },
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
                ) { Text(if (isTesting) "Gönderiliyor…" else "Test webhook gönder") }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Kota %80 uyarısı", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = notifyQuota80, onCheckedChange = { notifyQuota80 = it }, enabled = !isApplying)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Kota %100 doldu uyarısı", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = notifyQuota100, onCheckedChange = { notifyQuota100 = it }, enabled = !isApplying)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Bilinmeyen yeni cihaz", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = notifyUnknown, onCheckedChange = { notifyUnknown = it }, enabled = !isApplying)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("WAN failover / kurtarma", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = notifyFailover, onCheckedChange = { notifyFailover = it }, enabled = !isApplying)
            }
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
                enabled = !isApplying,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (isApplying) "Kaydediliyor…" else "Bildirim ayarlarını kaydet") }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Son uyarı olayları", style = MaterialTheme.typography.titleSmallEmphasized)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showFeed = true
                            scope.launch { alertsSnap = AlertManager.fetch() }
                        },
                     shapes = ButtonDefaults.shapes(),) { Text("Yenile") }
                    if (showFeed) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    val res = AlertManager.clear()
                                    onFeedback(res.message, !res.success)
                                    alertsSnap = AlertManager.fetch()
                                }
                            },
                         shapes = ButtonDefaults.shapes(),) { Text("Temizle") }
                    }
                }
            }
            if (showFeed) {
                val snap = alertsSnap
                when {
                    snap == null -> Text("Yükleniyor…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    !snap.ok -> Text(snap.error ?: "Okunamadı", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    snap.entries.isEmpty() -> Text("Henüz kaydedilen bir uyarı yok.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> snap.entries.take(15).forEach { ev ->
                        Text(
                            "${ev.title} · ${ev.message}" + if (ev.webhookSent) " ✓" else if (ev.webhookError.isNotBlank()) " (webhook hata)" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ev.severity == "error") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun DeviceGroupsSection(
    networkState: NetworkPolicyManager.NetworkState?,
    clients: List<HotspotClient>,
    deviceNames: Map<String, String>,
    isApplying: Boolean,
    onSave: (List<NetworkPolicyManager.DeviceGroup>) -> Unit,
) {
    val savedGroups = networkState?.groups.orEmpty()
    val status = networkState?.status
    var editingGroupId by remember { mutableStateOf<String?>(null) }
    var showForm by remember { mutableStateOf(false) }

    var nameText by remember { mutableStateOf("") }
    var downText by remember { mutableStateOf("0") }
    var upText by remember { mutableStateOf("0") }
    var schedEnabled by remember { mutableStateOf(false) }
    var schedMode by remember { mutableStateOf("block") }
    var schedStart by remember { mutableStateOf("22:00") }
    var schedEnd by remember { mutableStateOf("07:00") }
    var schedDays by remember { mutableStateOf("1234567") }
    var schedThrottleText by remember { mutableStateOf("1") }
    var dnsMode by remember { mutableStateOf(NetworkPolicyManager.DnsClientMode.INHERIT) }
    var dnsServerText by remember { mutableStateOf("") }
    var qosPrio by remember { mutableStateOf(NetworkPolicyManager.QosPriority.NORMAL) }
    var selectedMembers by remember { mutableStateOf(setOf<String>()) }

    val knownMacs = remember(clients, deviceNames, savedGroups) {
        buildMap {
            clients.forEach { c ->
                val m = c.mac.lowercase()
                put(m, deviceNames[m] ?: c.address)
            }
            deviceNames.forEach { (m, name) -> putIfAbsent(m.lowercase(), name) }
            savedGroups.forEach { g -> g.members.forEach { m -> putIfAbsent(m.lowercase(), m) } }
        }.toList().sortedBy { it.second.lowercase() }
    }

    fun slugifyGroupId(raw: String): String {
        val map = mapOf('ç' to 'c', 'ğ' to 'g', 'ı' to 'i', 'ö' to 'o', 'ş' to 's', 'ü' to 'u')
        val clean = raw.lowercase().map { map[it] ?: it }.joinToString("")
            .replace(Regex("[^a-z0-9_-]+"), "-")
            .trim('-')
            .take(32)
        return clean.ifBlank { "grup-${System.currentTimeMillis() % 10000}" }
    }

    fun openEditor(group: NetworkPolicyManager.DeviceGroup?) {
        editingGroupId = group?.id
        nameText = group?.name.orEmpty()
        downText = (group?.downMbps ?: 0L).toString()
        upText = (group?.upMbps ?: 0L).toString()
        schedEnabled = group?.schedule?.enabled == true
        schedMode = group?.schedule?.mode?.takeIf { it == "block" || it == "throttle" } ?: "block"
        schedStart = group?.schedule?.startTime?.ifBlank { "22:00" } ?: "22:00"
        schedEnd = group?.schedule?.endTime?.ifBlank { "07:00" } ?: "07:00"
        schedDays = group?.schedule?.days?.ifBlank { "1234567" } ?: "1234567"
        schedThrottleText = (group?.schedule?.throttleMbps ?: 1).toString()
        dnsMode = group?.dnsMode ?: NetworkPolicyManager.DnsClientMode.INHERIT
        dnsServerText = group?.dnsServer.orEmpty()
        qosPrio = group?.qosPriority ?: NetworkPolicyManager.QosPriority.NORMAL
        selectedMembers = group?.members?.map { it.lowercase() }?.toSet().orEmpty()
        showForm = true
    }

    fun addTemplate(id: String, name: String, down: Long, up: Long, schedule: ClientSchedule, dns: NetworkPolicyManager.DnsClientMode, server: String, qos: NetworkPolicyManager.QosPriority) {
        if (savedGroups.any { it.id == id }) {
            openEditor(savedGroups.first { it.id == id })
            return
        }
        val tpl = NetworkPolicyManager.DeviceGroup(
            id = id,
            name = name,
            downMbps = down,
            upMbps = up,
            schedule = schedule,
            dnsMode = dns,
            dnsServer = server,
            qosPriority = qos,
        )
        onSave(savedGroups + tpl)
    }

    val downVal = downText.toLongOrNull()?.takeIf { it in 0L..1000L }
    val upVal = upText.toLongOrNull()?.takeIf { it in 0L..1000L }
    val throttleVal = schedThrottleText.toIntOrNull()?.takeIf { it in 1..1000 }
    val dnsValid = dnsMode != NetworkPolicyManager.DnsClientMode.CUSTOM || NetworkPolicyManager.isValidDnsIpv4(dnsServerText)
    val schedValid = !schedEnabled || (ClientSchedule.isValidClock(schedStart) && ClientSchedule.isValidClock(schedEnd) && schedStart.trim() != schedEnd.trim() && schedDays.isNotBlank() && (schedMode != "throttle" || throttleVal != null))

    Card(
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Cihaz grupları ile ortak hız sınırı, zaman planı, DNS ve QoS önceliğini toplu olarak atayabilirsin. Bireysel cihaz ayarları her zaman grup ayarlarından önceliklidir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val templateActions: List<Pair<String, () -> Unit>> = listOf(
                "+ Çocuklar" to {
                    addTemplate(
                        id = "cocuklar",
                        name = "Çocuklar",
                        down = 5L,
                        up = 2L,
                        schedule = ClientSchedule(enabled = true, mode = "block", startTime = "22:00", endTime = "07:00", days = "1234567"),
                        dns = NetworkPolicyManager.DnsClientMode.CUSTOM,
                        server = "1.1.1.3",
                        qos = NetworkPolicyManager.QosPriority.LOW,
                    )
                },
                "+ Misafirler" to {
                    addTemplate(
                        id = "misafirler",
                        name = "Misafirler",
                        down = 10L,
                        up = 5L,
                        schedule = ClientSchedule(),
                        dns = NetworkPolicyManager.DnsClientMode.INHERIT,
                        server = "",
                        qos = NetworkPolicyManager.QosPriority.LOW,
                    )
                },
                "+ İş" to {
                    addTemplate(
                        id = "is",
                        name = "İş",
                        down = 0L,
                        up = 0L,
                        schedule = ClientSchedule(),
                        dns = NetworkPolicyManager.DnsClientMode.CUSTOM,
                        server = "1.1.1.1",
                        qos = NetworkPolicyManager.QosPriority.HIGH,
                    )
                },
                "+ Özel grup" to {
                    if (showForm && editingGroupId == null) showForm = false else openEditor(null)
                },
            )
            ScrollableConnectedActionButtonGroup(
                options = templateActions,
                label = { it.first },
                enabled = !isApplying,
                onClick = { it.second() },
            )
            if (status != null && status.groupsCount > 0) {
                Text(
                    "Aktif: ${status.groupsCount} grup · ${status.groupMembersCount} atanmış cihaz",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (savedGroups.isEmpty()) {
                Text(
                    "Henüz tanımlı cihaz grubu yok. Yukarıdan hazır şablon ekleyebilirsin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                savedGroups.forEach { group ->
                    val summary = buildList {
                        if (group.downMbps > 0 || group.upMbps > 0) add("↓${group.downMbps}/↑${group.upMbps} Mbit/s")
                        if (group.schedule.enabled) add("${group.schedule.startTime}–${group.schedule.endTime} ${if (group.schedule.mode == "block") "engel" else "${group.schedule.throttleMbps} Mbit/s"}")
                        if (group.dnsMode == NetworkPolicyManager.DnsClientMode.CUSTOM) add("DNS ${group.dnsServer}")
                        if (group.dnsMode == NetworkPolicyManager.DnsClientMode.BYPASS) add("DNS muaf")
                        if (group.qosPriority != NetworkPolicyManager.QosPriority.NORMAL) add("QoS ${group.qosPriority.label}")
                    }.joinToString(" · ").ifBlank { "Varsayılan profil" }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${group.name} (${group.members.size} cihaz)", style = MaterialTheme.typography.titleSmallEmphasized)
                                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { openEditor(group) }, enabled = !isApplying, shapes = ButtonDefaults.shapes()) { Text("Düzenle") }
                                TextButton(
                                    onClick = { onSave(savedGroups.filterNot { it.id == group.id }) },
                                    enabled = !isApplying,
                                 shapes = ButtonDefaults.shapes(),) { Text("Sil", color = MaterialTheme.colorScheme.error) }
                            }
                            if (group.members.isNotEmpty()) {
                                Text(
                                    "Üyeler: " + group.members.joinToString(", ") { deviceNames[it.lowercase()] ?: it },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            ExpressiveExpandable(visible = showForm, verticalSpacing = 0.dp) {
                Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        if (editingGroupId == null) "Yeni cihaz grubu" else "Grubu düzenle",
                        style = MaterialTheme.typography.titleSmallEmphasized,
                    )
                    OutlinedTextField(
                        value = nameText,
                        onValueChange = { nameText = it.take(32) },
                        label = { Text("Grup adı") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = downText,
                            onValueChange = { downText = it.filter(Char::isDigit).take(4) },
                            label = { Text("İndirme (Mbit/s, 0=limitsiz)") },
                            singleLine = true,
                            isError = downVal == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = upText,
                            onValueChange = { upText = it.filter(Char::isDigit).take(4) },
                            label = { Text("Yükleme (Mbit/s, 0=limitsiz)") },
                            singleLine = true,
                            isError = upVal == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Zaman planı", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = schedEnabled, onCheckedChange = { schedEnabled = it }, enabled = !isApplying)
                    }
                    if (schedEnabled) {
                        ConnectedChoiceButtonGroup(
                            options = listOf("block", "throttle"),
                            selected = schedMode,
                            label = { if (it == "block") "Engelle" else "Hızı düşür" },
                            enabled = { !isApplying },
                            onSelect = { schedMode = it },
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = schedStart,
                                onValueChange = { schedStart = it.take(5) },
                                label = { Text("Başlangıç (SS:DD)") },
                                singleLine = true,
                                isError = !ClientSchedule.isValidClock(schedStart),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = schedEnd,
                                onValueChange = { schedEnd = it.take(5) },
                                label = { Text("Bitiş (SS:DD)") },
                                singleLine = true,
                                isError = !ClientSchedule.isValidClock(schedEnd),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (schedMode == "throttle") {
                            OutlinedTextField(
                                value = schedThrottleText,
                                onValueChange = { schedThrottleText = it.filter(Char::isDigit).take(4) },
                                label = { Text("Planlı hız sınırı (Mbit/s)") },
                                singleLine = true,
                                isError = throttleVal == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        val groupDayEntries = listOf('1' to "Pzt", '2' to "Sal", '3' to "Çar", '4' to "Per", '5' to "Cum", '6' to "Cmt", '7' to "Paz")
                        ConnectedMultiChoiceButtonGroup(
                            options = groupDayEntries,
                            selected = groupDayEntries.filter { it.first in schedDays }.toSet(),
                            label = { it.second },
                            onToggle = { (d, _) ->
                                schedDays = if (d in schedDays) schedDays.filterNot { it == d } else (schedDays + d).toList().sorted().joinToString("")
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                        )
                    }
                    Text("DNS politikası", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ConnectedChoiceButtonGroup(
                        options = NetworkPolicyManager.DnsClientMode.entries,
                        selected = dnsMode,
                        label = { it.label },
                        enabled = { !isApplying },
                        onSelect = { dnsMode = it },
                    )
                    if (dnsMode == NetworkPolicyManager.DnsClientMode.CUSTOM) {
                        OutlinedTextField(
                            value = dnsServerText,
                            onValueChange = { dnsServerText = it.trim().take(15) },
                            label = { Text("Grup DNS IPv4 (ör. 1.1.1.3)") },
                            singleLine = true,
                            isError = !dnsValid,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text("QoS önceliği", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ConnectedChoiceButtonGroup(
                        options = NetworkPolicyManager.QosPriority.entries,
                        selected = qosPrio,
                        label = { it.label },
                        enabled = { !isApplying },
                        onSelect = { qosPrio = it },
                    )
                    if (knownMacs.isNotEmpty()) {
                        Text("Üye cihazlar", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ConnectedMultiChoiceButtonGroup(
                            options = knownMacs,
                            selected = knownMacs.filter { it.first in selectedMembers }.toSet(),
                            label = { it.second },
                            onToggle = { (mac, _) ->
                                selectedMembers = if (mac in selectedMembers) selectedMembers - mac else selectedMembers + mac
                            },
                            scrollable = true,
                        )
                    }
                    val saveGroupAction: () -> Unit = {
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
                        )
                        val updated = savedGroups.mapNotNull { existing ->
                            if (existing.id == id) null
                            else existing.copy(members = existing.members.filterNot { it.lowercase() in selectedMembers })
                        } + newGroup
                        onSave(updated)
                        showForm = false
                    }
                    ExpressiveButtonGroup {
                        customItem(
                            buttonGroupContent = {
                                val interactionSource = remember { MutableInteractionSource() }
                                TextButton(
                                    onClick = { showForm = false },
                                    interactionSource = interactionSource,
                                    modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text("İptal", maxLines = 1, softWrap = false) }
                            },
                            menuContent = { state ->
                                DropdownMenuItem(
                                    text = { Text("İptal") },
                                    onClick = { state.dismiss(); showForm = false },
                                )
                            },
                        )
                        customItem(
                            buttonGroupContent = {
                                val interactionSource = remember { MutableInteractionSource() }
                                FilledTonalButton(
                                    onClick = saveGroupAction,
                                    enabled = !isApplying && nameText.isNotBlank() && downVal != null && upVal != null && dnsValid && schedValid,
                                    interactionSource = interactionSource,
                                    modifier = Modifier.weight(1.5f).animateWidth(interactionSource),
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text("Grubu kaydet", maxLines = 1, softWrap = false) }
                            },
                            menuContent = { state ->
                                DropdownMenuItem(
                                    text = { Text("Grubu kaydet") },
                                    enabled = !isApplying && nameText.isNotBlank() && downVal != null && upVal != null && dnsValid && schedValid,
                                    onClick = { state.dismiss(); saveGroupAction() },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}
