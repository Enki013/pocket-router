package dev.pocketrouter

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.util.Locale

private enum class DeviceFilter {
    ALL,
    ONLINE,
    BLOCKED,
    LIMITED;

    val label: String
        get() = when (this) {
            ALL -> loc("All", "Tümü", "全部")
            ONLINE -> loc("Online", "Bağlı", "在线")
            BLOCKED -> loc("Blocked", "Engelli", "已阻止")
            LIMITED -> loc("Limited", "Limitli", "受限")
        }
}

private enum class ClientDetailTab {
    CONTROL,
    POLICIES,
    CONNECTIONS;

    val label: String
        get() = when (this) {
            CONTROL -> loc("Control", "Kontrol", "控制")
            POLICIES -> loc("Policies", "Politikalar", "策略")
            CONNECTIONS -> loc("Connections", "Bağlantılar", "连接")
        }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DevicesScreen(
    selectedClient: HotspotClient?,
    onOpenClient: (HotspotClient) -> Unit,
    onCloseClient: () -> Unit,
    hotspotClients: List<HotspotClient>,
    scanDone: Boolean,
    isRefreshing: Boolean,
    onRefreshDevices: () -> Unit,
    listState: LazyListState,
    hotspotInterfaceName: String?,
    rateLimits: Map<String, RateLimitConfig>,
    telemetry: LiveTelemetryState,
    ttlState: TtlState?,
    isReadingUsage: Boolean,
    onRefreshUsage: (RateLimitConfig?) -> Unit,
    isApplyingRateLimit: Boolean,
    onApplyRateLimit: (RateLimitConfig) -> Unit,
    onRemoveRateLimit: (RateLimitConfig) -> Unit,
    onSetQuota: (String, String, String, Long, Int, QuotaPeriod, QuotaAction, String?, String?, Int) -> Unit,
    onRemoveQuota: (String, String, Int) -> Unit,
    onResetQuotaPeriod: (String, String, String, Int) -> Unit,
    onToggleBlock: (HotspotClient, Boolean, Int) -> Unit,
    onKickClient: (HotspotClient, Int) -> Unit = { _, _ -> },
    onCancelKickClient: (HotspotClient) -> Unit = {},
    onSetTimedBlock: (HotspotClient, Long, Int) -> Unit,
    onSaveClientRules: (HotspotClient, ClientRules, Int) -> Unit,
    networkState: NetworkPolicyManager.NetworkState?,
    isApplyingNetwork: Boolean,
    onSaveClientDns: (NetworkPolicyManager.DnsClientOverride) -> Unit,
    onSaveClientDnsFilter: (String, NetworkPolicyManager.DnsClientFilterPolicy?) -> Unit = { _, _ -> },
    onSaveClientQos: (String, NetworkPolicyManager.QosPriority) -> Unit,
    onSaveClientVpn: (String, NetworkPolicyManager.VpnClientAction) -> Unit,
    onSaveClientGroup: (String, String?) -> Unit,
    onSaveClientAllowlist: (String, Boolean) -> Unit,
    onSaveFirewall: (NetworkPolicyManager.FirewallPolicy) -> Unit,
    onRestoreFirewallRule: ((NetworkPolicyManager.FirewallRule, Int, Int) -> Unit)? = null,
    onSaveClientTtl: (ClientTtlOverride) -> Unit,
    isApplyingTtl: Boolean,
    speedUnit: SpeedUnit,
    onChangeSpeedUnit: (SpeedUnit) -> Unit,
    onWakeClient: (HotspotClient) -> Unit,
    onLogAction: (String, String, Boolean) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
    onUndoFeedback: (String, () -> Unit) -> Unit = { msg, _ -> onFeedback(msg, false) },
    autoBlockedMacs: Set<String> = emptySet(),
    onSaveDeviceName: (String, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionScheme = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = selectedClient,
        modifier = modifier.fillMaxSize(),
        contentKey = { it?.mac },
        transitionSpec = {
            val spatialSpec = motionScheme.defaultSpatialSpec<IntOffset>()
            val effectsSpec = motionScheme.defaultEffectsSpec<Float>()
            val isForward = targetState != null
            val enterSlide = slideInHorizontally(animationSpec = spatialSpec) { fullWidth ->
                if (isForward) fullWidth / 2 else -fullWidth / 4
            }
            val exitSlide = slideOutHorizontally(animationSpec = spatialSpec) { fullWidth ->
                if (isForward) -fullWidth / 4 else fullWidth / 2
            }
            (enterSlide + fadeIn(animationSpec = effectsSpec)) togetherWith
                    (exitSlide + fadeOut(animationSpec = effectsSpec)) using null
        },
        label = "device_detail_transition",
    ) { client ->
        if (client != null) {
            ClientSettingsScreen(
                client = client,
                hotspotInterfaceName = hotspotInterfaceName,
                rateLimits = rateLimits,
                telemetry = telemetry,
                ttlState = ttlState,
                isReadingUsage = isReadingUsage,
                onRefreshUsage = onRefreshUsage,
                isApplyingRateLimit = isApplyingRateLimit,
                onApplyRateLimit = onApplyRateLimit,
                onRemoveRateLimit = onRemoveRateLimit,
                onSetQuota = onSetQuota,
                onRemoveQuota = onRemoveQuota,
                onResetQuotaPeriod = onResetQuotaPeriod,
                onToggleBlock = onToggleBlock,
                onKickClient = onKickClient,
                onCancelKickClient = onCancelKickClient,
                onSetTimedBlock = onSetTimedBlock,
                onSaveClientRules = onSaveClientRules,
                networkState = networkState,
                isApplyingNetwork = isApplyingNetwork,
                onSaveClientDns = onSaveClientDns,
                onSaveClientDnsFilter = onSaveClientDnsFilter,
                onSaveClientQos = onSaveClientQos,
                onSaveClientVpn = onSaveClientVpn,
                onSaveClientGroup = onSaveClientGroup,
                onSaveClientAllowlist = onSaveClientAllowlist,
                onSaveFirewall = onSaveFirewall,
                onRestoreFirewallRule = onRestoreFirewallRule,
                onSaveClientTtl = onSaveClientTtl,
                isApplyingTtl = isApplyingTtl,
                speedUnit = speedUnit,
                onChangeSpeedUnit = onChangeSpeedUnit,
                onWakeClient = onWakeClient,
                onLogAction = onLogAction,
                onFeedback = onFeedback,
                onUndoFeedback = onUndoFeedback,
                autoBlockedMacs = autoBlockedMacs,
                onSaveDeviceName = onSaveDeviceName,
                onBack = onCloseClient,
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            )
        } else {
            var searchQuery by rememberSaveable { mutableStateOf("") }
            var searchVisible by rememberSaveable { mutableStateOf(false) }
            var showOffline by rememberSaveable { mutableStateOf(false) }
            var activeFilter by rememberSaveable { mutableStateOf(DeviceFilter.ALL) }
            val filterCounts = remember(hotspotClients, telemetry.policyStates, rateLimits) {
                var online = 0
                var blocked = 0
                var limited = 0
                hotspotClients.forEach { c ->
                    val m = c.mac.lowercase()
                    val policy = telemetry.policyStates[m]
                    if (c.isPresenceKnown && c.isOnline) online++
                    val isBlocked = policy?.blocked == true ||
                        policy?.isTimedBlocked == true ||
                        policy?.activeReason == "schedule_block" ||
                        policy?.activeReason == "group_schedule_block" ||
                        ((policy?.quotaBytes ?: 0L) > 0L && policy?.exhausted == true && policy.quotaAction == QuotaAction.BLOCK)
                    if (isBlocked) blocked++
                    val isLimited = rateLimits[m] != null ||
                        policy?.rateLimit != null ||
                        (policy?.quotaBytes ?: 0L) > 0L ||
                        policy?.rules?.schedule?.enabled == true
                    if (isLimited) limited++
                }
                mapOf(
                    DeviceFilter.ALL to hotspotClients.size,
                    DeviceFilter.ONLINE to online,
                    DeviceFilter.BLOCKED to blocked,
                    DeviceFilter.LIMITED to limited,
                )
            }
            val filteredClients = remember(hotspotClients, searchQuery, activeFilter, telemetry.policyStates, rateLimits) {
                val query = searchQuery.trim().lowercase(Locale.getDefault())
                hotspotClients.filter { c ->
                    val m = c.mac.lowercase()
                    val policy = telemetry.policyStates[m]
                    val matchesFilter = when (activeFilter) {
                        DeviceFilter.ALL -> true
                        DeviceFilter.ONLINE -> c.isPresenceKnown && c.isOnline
                        DeviceFilter.BLOCKED -> policy?.blocked == true ||
                            policy?.isTimedBlocked == true ||
                            policy?.activeReason == "schedule_block" ||
                            policy?.activeReason == "group_schedule_block" ||
                            ((policy?.quotaBytes ?: 0L) > 0L && policy?.exhausted == true && policy.quotaAction == QuotaAction.BLOCK)
                        DeviceFilter.LIMITED -> rateLimits[m] != null ||
                            policy?.rateLimit != null ||
                            (policy?.quotaBytes ?: 0L) > 0L ||
                            policy?.rules?.schedule?.enabled == true
                    }
                    if (!matchesFilter) return@filter false
                    if (query.isEmpty()) return@filter true
                    c.displayName?.lowercase(Locale.getDefault())?.contains(query) == true ||
                        c.name?.lowercase(Locale.getDefault())?.contains(query) == true ||
                        c.address.lowercase(Locale.getDefault()).contains(query) ||
                        m.contains(query)
                }
            }
            val (onlineClients, offlineClients) = remember(filteredClients) {
                filteredClients.partition { it.isPresenceKnown && it.isOnline }
            }
            val onlineClientCount = remember(hotspotClients) {
                hotspotClients.count { it.isPresenceKnown && it.isOnline }
            }
            val offlineClientCount = remember(hotspotClients) {
                hotspotClients.size - hotspotClients.count { it.isPresenceKnown && it.isOnline }
            }
            val visibleFilters = remember(filterCounts, activeFilter, offlineClientCount) {
                DeviceFilter.entries.filter { filter ->
                    when (filter) {
                        DeviceFilter.ALL -> true
                        DeviceFilter.ONLINE -> offlineClientCount > 0 || activeFilter == DeviceFilter.ONLINE
                        DeviceFilter.BLOCKED -> (filterCounts[filter] ?: 0) > 0 || activeFilter == DeviceFilter.BLOCKED
                        DeviceFilter.LIMITED -> (filterCounts[filter] ?: 0) > 0 || activeFilter == DeviceFilter.LIMITED
                    }
                }
            }
            val refreshState = rememberPullToRefreshState()
            val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
            val listScope = rememberCoroutineScope()
            val searchFocusRequester = remember { FocusRequester() }
            var requestSearchFocus by remember { mutableStateOf(false) }
            val horizontalMargin = if (LocalConfiguration.current.screenWidthDp >= 600) 24.dp else 16.dp
            val pullToRefreshEnabled by remember(scrollBehavior) {
                derivedStateOf { scrollBehavior.state.collapsedFraction == 0f }
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
            ) {
                MediumFlexibleTopAppBar(
                    title = { Text(loc("Devices", "Cihazlar", "设备")) },
                    subtitle = {
                        Text(
                            if (scanDone) loc("$onlineClientCount online · $offlineClientCount offline", "$onlineClientCount cihaz bağlı · $offlineClientCount çevrimdışı", "$onlineClientCount 台在线 · $offlineClientCount 台离线")
                            else loc("Android hotspot clients", "Android hotspot istemcileri", "Android 热点客户端"),
                        )
                    },
                    actions = {
                        if (scanDone && hotspotClients.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    if (searchVisible || searchQuery.isNotBlank()) {
                                        searchQuery = ""
                                        searchVisible = false
                                    } else {
                                        searchVisible = true
                                        requestSearchFocus = true
                                        listScope.launch { listState.animateScrollToItem(0) }
                                    }
                                },
                                shapes = IconButtonDefaults.shapes(),
                            ) {
                                Icon(
                                    if (searchVisible || searchQuery.isNotBlank()) Icons.Outlined.Close else Icons.Outlined.Search,
                                    contentDescription = if (searchVisible || searchQuery.isNotBlank()) loc("Close search", "Aramayı kapat", "关闭搜索") else loc("Search devices", "Cihaz ara", "搜索设备"),
                                )
                            }
                        }
                        IconButton(onClick = onRefreshDevices, enabled = !isRefreshing, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.Outlined.Refresh, contentDescription = loc("Refresh device list", "Cihaz listesini yenile", "刷新设备列表"))
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onRefreshDevices,
                    state = refreshState,
                    enabled = pullToRefreshEnabled,
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    indicator = {
                        PullToRefreshDefaults.LoadingIndicator(
                            state = refreshState,
                            isRefreshing = isRefreshing,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    },
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                        contentPadding = PaddingValues(start = horizontalMargin, end = horizontalMargin, top = 8.dp, bottom = 24.dp),
                    ) {
                        if (!scanDone || hotspotClients.isEmpty()) {
                            item(key = "devices_empty_state", contentType = "empty_state") {
                                EmptyState(
                                    icon = Icons.Outlined.Devices,
                                    title = if (scanDone) loc("No connected devices found", "Bağlı cihaz bulunmadı", "未找到已连接的设备") else loc("Run a system scan first", "Önce sistem taraması yap", "请先运行系统扫描"),
                                    body = loc("Pull down to scan hotspot clients.", "Bu listeyi aşağı çekerek hotspot istemcilerini tara.", "下拉以扫描热点客户端。"),
                                )
                            }
                        } else {
                            if (searchVisible || searchQuery.isNotBlank() || visibleFilters.size > 1) {
                                item(key = "devices_search_and_filters", contentType = "search_filters") {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        ExpressiveExpandable(
                                            visible = searchVisible || searchQuery.isNotBlank(),
                                            verticalSpacing = 0.dp,
                                        ) {
                                            LaunchedEffect(requestSearchFocus, searchVisible) {
                                                if (requestSearchFocus && searchVisible) {
                                                    kotlinx.coroutines.delay(80L)
                                                    runCatching { searchFocusRequester.requestFocus() }
                                                    requestSearchFocus = false
                                                }
                                            }
                                            ExpressiveSearchField(
                                                value = searchQuery,
                                                onValueChange = { searchQuery = it },
                                                placeholder = loc("Search device, IP, or MAC…", "Cihaz, IP veya MAC ara…", "搜索设备、IP 或 MAC…"),
                                                modifier = Modifier.focusRequester(searchFocusRequester),
                                            )
                                        }
                                        if (visibleFilters.size > 1) {
                                            ExpressivePresetChipRow(
                                                options = visibleFilters,
                                                selected = activeFilter,
                                                label = { filter -> "${filter.label} (${filterCounts[filter] ?: 0})" },
                                                onSelect = { activeFilter = it },
                                            )
                                        }
                                    }
                                }
                            }
                            if (filteredClients.isEmpty()) {
                                item(key = "devices_filter_empty", contentType = "empty_filter") {
                                    EmptyState(
                                        icon = Icons.Outlined.Search,
                                        title = loc("No matching devices", "Eşleşen cihaz yok", "没有匹配的设备"),
                                        body = loc("Try changing the search term or active filter.", "Arama terimini veya seçili filtreyi değiştirmeyi dene.", "请尝试更改搜索词或当前筛选条件。"),
                                        action = {
                                            FilledTonalButton(
                                                onClick = {
                                                    searchQuery = ""
                                                    activeFilter = DeviceFilter.ALL
                                                },
                                                shapes = ButtonDefaults.shapes(),
                                            ) {
                                                Text(loc("Clear filter", "Filtreyi temizle", "清除筛选"))
                                            }
                                        },
                                    )
                                }
                            }
                            if (onlineClients.isNotEmpty()) {
                                if (offlineClients.isNotEmpty()) {
                                    item(key = "online_devices_header", contentType = "section_header") {
                                        DeviceSectionHeader(title = loc("Connected devices", "Bağlı cihazlar", "已连接的设备"))
                                    }
                                }
                                itemsIndexed(
                                    items = onlineClients,
                                    key = { _, it -> "online-${it.address}-${it.mac}" },
                                    contentType = { _, _ -> "device_row" },
                                ) { index, client ->
                                    DeviceListItem(
                                        client = client,
                                        index = index,
                                        count = onlineClients.size,
                                        rateLimits = rateLimits,
                                        telemetry = telemetry,
                                        networkState = networkState,
                                        autoBlockedMacs = autoBlockedMacs,
                                        speedUnit = speedUnit,
                                        isApplyingRateLimit = isApplyingRateLimit,
                                        onOpenClient = onOpenClient,
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                            }

                            if (offlineClients.isNotEmpty()) {
                                val forceOfflineOpen = onlineClients.isEmpty() ||
                                    searchQuery.isNotBlank() ||
                                    activeFilter != DeviceFilter.ALL
                                val offlineExpanded = showOffline || forceOfflineOpen
                                item(key = "offline_devices_header", contentType = "section_header") {
                                    DeviceSectionHeader(
                                        title = loc("Recently seen devices", "Son görülen cihazlar", "最近出现过的设备"),
                                        count = "${offlineClients.size}",
                                        expanded = if (forceOfflineOpen) null else offlineExpanded,
                                        onClick = if (forceOfflineOpen) null else ({ showOffline = !showOffline }),
                                    )
                                }
                                if (offlineExpanded) {
                                    itemsIndexed(
                                        items = offlineClients,
                                        key = { _, it -> "offline-${it.address}-${it.mac}" },
                                        contentType = { _, _ -> "device_row" },
                                    ) { index, client ->
                                        DeviceListItem(
                                            client = client,
                                            index = index,
                                            count = offlineClients.size,
                                            rateLimits = rateLimits,
                                            telemetry = telemetry,
                                            networkState = networkState,
                                            autoBlockedMacs = autoBlockedMacs,
                                            speedUnit = speedUnit,
                                            isApplyingRateLimit = isApplyingRateLimit,
                                            onOpenClient = onOpenClient,
                                            modifier = Modifier.animateItem(),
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeviceListItem(
    client: HotspotClient,
    index: Int,
    count: Int,
    rateLimits: Map<String, RateLimitConfig>,
    telemetry: LiveTelemetryState,
    networkState: NetworkPolicyManager.NetworkState?,
    autoBlockedMacs: Set<String> = emptySet(),
    speedUnit: SpeedUnit = SpeedUnit.MBS,
    isApplyingRateLimit: Boolean,
    onOpenClient: (HotspotClient) -> Unit,
    modifier: Modifier = Modifier,
) {
    val mac = client.mac.lowercase()
    val clientGroup = networkState?.groupForMac(mac)
    val inAllowlist = networkState?.firewall?.allowlistClients?.any { it.equals(mac, ignoreCase = true) } == true
    val clientPolicy = telemetry.policyStates[mac]
    val clientLimit = rateLimits[mac] ?: clientPolicy?.rateLimit
    val clientQuota = clientPolicy?.takeIf { it.quotaBytes > 0L }
    val clientRate = telemetry.liveClientRates[mac]
    val wifiStation = telemetry.wifiStations[mac]
    val isOnline = client.isPresenceKnown && client.isOnline
    val isManuallyBlocked = clientPolicy?.blocked == true
    val isTimedBlocked = clientPolicy?.isTimedBlocked == true
    val isScheduleBlocked = clientPolicy?.activeReason == "schedule_block" || clientPolicy?.activeReason == "group_schedule_block"
    val isBlocked = isManuallyBlocked || isTimedBlocked || isScheduleBlocked
    val isQuotaThrottled = clientPolicy?.activeReason == "quota_throttle"
    val isScheduleThrottled = clientPolicy?.activeReason == "schedule_throttle" || clientPolicy?.activeReason == "group_schedule_throttle"
    val isActiveFlow = isOnline && clientRate != null && (clientRate.downloadBytesPerSec > 0L || clientRate.uploadBytesPerSec > 0L)
    val isAlertBlocked = isBlocked || (clientQuota?.exhausted == true && clientQuota.quotaAction == QuotaAction.BLOCK)
    val isAlertThrottled = isQuotaThrottled || isScheduleThrottled || (clientQuota?.exhausted == true && clientQuota.quotaAction != QuotaAction.BLOCK)
    val avatarIcon = when {
        isAlertBlocked -> Icons.Outlined.Block
        isAlertThrottled -> Icons.Outlined.Speed
        else -> Icons.Outlined.Devices
    }
    val avatarContainerColor = when {
        isAlertBlocked -> MaterialTheme.colorScheme.errorContainer
        isAlertThrottled -> MaterialTheme.colorScheme.tertiaryContainer
        isActiveFlow -> MaterialTheme.colorScheme.primaryContainer
        isOnline -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val avatarIconColor = when {
        isAlertBlocked -> MaterialTheme.colorScheme.onErrorContainer
        isAlertThrottled -> MaterialTheme.colorScheme.onTertiaryContainer
        isActiveFlow -> MaterialTheme.colorScheme.onPrimaryContainer
        isOnline -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val currentLanguage = AppLocale.currentLanguage
    val timeFormatter = remember(currentLanguage) { java.text.SimpleDateFormat("HH:mm", AppLocale.locale()) }
    val timedUntilText = if (isTimedBlocked) {
        timeFormatter.format(java.util.Date(clientPolicy.rules.blockUntilEpoch * 1000L))
    } else null
    val isAutoBlocked = isManuallyBlocked && mac in autoBlockedMacs
    val accessSummary = when {
        !client.isPresenceKnown -> loc("Connection status could not be refreshed", "Bağlantı durumu yenilenemedi", "无法刷新连接状态")
        !client.isOnline -> if (isAutoBlocked) {
            loc("Auto-blocked (new MAC) · offline", "Otomatik engellendi (yeni MAC) · çevrimdışı", "自动阻止（新 MAC）· 离线")
        } else {
            loc("Offline · policy applies on reconnect", "Çevrimdışı · politika yeniden bağlanınca uygulanır", "离线 · 重新连接后应用策略")
        }
        isAutoBlocked -> loc("Auto-blocked · new MAC detected", "Otomatik engellendi · yeni MAC algılandı", "已自动阻止 · 检测到新 MAC")
        isManuallyBlocked -> loc("Blocked · internet traffic dropped", "Engellendi · internet trafiği kesildi", "已阻止 · 互联网流量已丢弃")
        isTimedBlocked -> loc("Timed block · until $timedUntilText", "Süreli engelli · $timedUntilText saatine kadar", "限时阻止 · 至 $timedUntilText")
        isScheduleBlocked -> loc("Blocked by schedule", "Zaman planı nedeniyle engelli", "已按计划阻止")
        isQuotaThrottled -> loc("Quota exhausted · throttled to ${clientPolicy.effectiveDownMbps} Mbit/s", "Kota doldu · ${clientPolicy.effectiveDownMbps} Mbit/s düşürüldü", "配额已用尽 · 已限速至 ${clientPolicy.effectiveDownMbps} Mbit/s")
        isScheduleThrottled -> loc("Schedule · ${clientPolicy.effectiveDownMbps} Mbit/s", "Zaman planı · ${clientPolicy.effectiveDownMbps} Mbit/s", "计划 · ${clientPolicy.effectiveDownMbps} Mbit/s")
        clientQuota?.exhausted == true && clientQuota.quotaAction == QuotaAction.BLOCK -> loc("Stopped due to quota limit", "Kota dolduğu için durduruldu", "因配额上限已停止")
        clientQuota?.exhausted == true && clientQuota.quotaAction == QuotaAction.THROTTLE -> loc("Quota exhausted · speed throttled", "Kota doldu · hız düşürüldü", "配额已用尽 · 速率已限制")
        clientQuota?.exhausted == true -> loc("Allowed (quota warning threshold)", "Açık (kota uyarı sınırında)", "已允许（配额警告阈值）")
        else -> loc("Internet access allowed", "İnternet erişimi açık", "已允许访问互联网")
    }
    val badge: Pair<String, Boolean>? = when {
        isAutoBlocked -> loc("Auto-blocked", "Oto-engel", "自动阻止") to true
        isBlocked -> loc("Blocked", "Engelli", "已阻止") to true
        clientQuota?.exhausted == true -> loc("Quota hit", "Kota doldu", "配额已用尽") to true
        clientLimit != null -> "${clientLimit.downloadMbps}/${clientLimit.uploadMbps}M" to false
        clientQuota != null -> loc("Quota", "Kota", "配额") to false
        clientGroup != null -> clientGroup.name.take(10) to false
        inAllowlist -> loc("Allowlist", "Allowlist", "白名单") to false
        else -> null
    }

    SegmentedListItem(
        onClick = { onOpenClient(client) },
        modifier = modifier,
        enabled = !isApplyingRateLimit,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        leadingContent = {
            Surface(shape = CircleShape, color = avatarContainerColor) {
                Icon(
                    avatarIcon,
                    contentDescription = null,
                    modifier = Modifier.padding(10.dp).size(22.dp),
                    tint = avatarIconColor,
                )
            }
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val identityLine = when {
                    isOnline -> if (client.displayName != null) "${client.address} · ${client.mac}" else client.mac
                    else -> client.mac
                }
                Text(
                    identityLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                when {
                    isBlocked || isQuotaThrottled || isScheduleThrottled || clientQuota?.exhausted == true -> {
                        Text(
                            accessSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    clientPolicy != null && (clientPolicy.applyStatus == "failed" || clientPolicy.applyStatus == "syncing") -> {
                        val applyLabel = if (clientPolicy.applyStatus == "failed") loc("Rules failed to apply", "Kurallar uygulanamadı", "规则应用失败") else loc("Applying rules", "Kurallar uygulanıyor", "正在应用规则")
                        Text(
                            clientPolicy.applyLastError?.let { "$applyLabel · $it" } ?: applyLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (clientPolicy.applyStatus == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    isOnline -> {
                        val downBps = clientRate?.downloadBytesPerSec ?: 0L
                        val upBps = clientRate?.uploadBytesPerSec ?: 0L
                        val signalPart = wifiStation?.signalDbm?.let { " · $it dBm" }.orEmpty()
                        Text(
                            "↓ ${formatSpeed(downBps, speedUnit)} · ↑ ${formatSpeed(upBps, speedUnit)}$signalPart",
                            style = MaterialTheme.typography.labelMediumEmphasized.copy(fontFeatureSettings = "tnum"),
                            color = if (isActiveFlow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    else -> {
                        val statusLine = if (client.isPresenceKnown && !client.isOnline) {
                            loc("Last seen: ${formatRelativeLastSeen(client.lastSeenAtMillis)}", "Son görülme: ${formatRelativeLastSeen(client.lastSeenAtMillis)}", "上次出现：${formatRelativeLastSeen(client.lastSeenAtMillis)}")
                        } else {
                            loc("Connection status unknown", "Bağlantı durumu bilinmiyor", "连接状态未知")
                        }
                        Text(
                            statusLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (badge != null) {
                    Surface(
                        shape = CircleShape,
                        color = if (badge.second) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            badge.first,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (badge.second) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = loc("Open device details", "Cihaz ayrıntılarını aç", "打开设备详情"),
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        Text(
            client.displayName ?: client.address,
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClientLiveConnectionsCard(
    clientMac: String,
    clientLabel: String,
    onLogAction: (String, String, Boolean) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var snapshot by remember(clientMac) { mutableStateOf<ConntrackManager.ConntrackSnapshot?>(null) }
    var isLoading by remember(clientMac) { mutableStateOf(false) }
    var pendingKillEntry by remember(clientMac) { mutableStateOf<ConntrackManager.LiveConnection?>(null) }

    suspend fun loadFlows() {
        isLoading = true
        snapshot = ConntrackManager.fetch(clientMac = clientMac)
        isLoading = false
    }

    LaunchedEffect(clientMac) { loadFlows() }

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(loc("Active connections", "Aktif bağlantılar", "活动连接"), style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
            IconButton(
                onClick = { scope.launch { loadFlows() } },
                enabled = !isLoading,
                shapes = IconButtonDefaults.shapes(),
            ) {
                if (isLoading) {
                    LoadingIndicator(Modifier.size(24.dp))
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = loc("Refresh connections", "Bağlantıları yenile", "刷新连接"))
                }
            }
        }
        val snap = snapshot
        when {
            snap == null -> Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator()
            }
            !snap.ok -> Text(snap.error ?: loc("Unable to read", "Okunamadı", "无法读取"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            snap.entries.isEmpty() -> Text(loc("No active IPv4 flows for this device.", "Bu cihaza ait aktif IPv4 akışı yok.", "此设备没有活动的 IPv4 连接。"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                val visibleEntries = snap.entries.take(12)
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    visibleEntries.forEachIndexed { idx, entry ->
                        SegmentedListItem(
                            shapes = ListItemDefaults.segmentedShapes(index = idx, count = visibleEntries.size),
                            colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            supportingContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "${entry.protocol.uppercase()} · ${entry.state}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (entry.totalBytes > 0L) {
                                        Text(
                                            "↓ ${formatBytes(entry.rxBytes)} · ↑ ${formatBytes(entry.txBytes)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            },
                            trailingContent = {
                                TextButton(
                                    onClick = { pendingKillEntry = entry },
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(loc("Kill", "Kes", "断开"), color = MaterialTheme.colorScheme.error)
                                }
                            },
                        ) {
                            Text(
                                "${entry.dstIp}:${entry.dstPort}" + (entry.serviceLabel()?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
    pendingKillEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingKillEntry = null },
            title = { Text(loc("Terminate active connection?", "Aktif bağlantı kesilsin mi?", "终止活动连接？")) },
            text = {
                Text(
                    loc(
                        "Close ${entry.protocol.uppercase()} flow to ${entry.dstIp}:${entry.dstPort} on $clientLabel?",
                        "$clientLabel üzerindeki ${entry.protocol.uppercase()} → ${entry.dstIp}:${entry.dstPort} akışı sonlandırılsın mı?",
                        "确定关闭 $clientLabel 上通往 ${entry.dstIp}:${entry.dstPort} 的 ${entry.protocol.uppercase()} 连接吗？",
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingKillEntry = null }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = entry
                        pendingKillEntry = null
                        scope.launch {
                            val res = ConntrackManager.kill(target)
                            onFeedback(res.message, !res.success)
                            onLogAction(
                                loc("Kill connection", "Bağlantı kesme", "断开连接"),
                                "${target.protocol.uppercase()} $clientLabel → ${target.dstIp}:${target.dstPort} · ${res.message}",
                                res.success,
                            )
                            loadFlows()
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Kill", "Kes", "断开"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}

@Composable
private fun ClientSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

internal fun formatRelativeLastSeen(millis: Long?): String {
    if (millis == null || millis <= 0L) return loc("unknown", "bilinmiyor", "未知")
    val nowMillis = System.currentTimeMillis()
    val diffMs = nowMillis - millis
    if (diffMs in 0L until 60_000L) return loc("just now", "az önce", "刚刚")
    val locale = AppLocale.locale()
    val targetCal = java.util.Calendar.getInstance().apply { timeInMillis = millis }
    val nowCal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
    val timeText = java.text.SimpleDateFormat("HH:mm", locale).format(java.util.Date(millis))
    val targetStart = java.util.Calendar.getInstance().apply {
        set(targetCal.get(java.util.Calendar.YEAR), targetCal.get(java.util.Calendar.MONTH), targetCal.get(java.util.Calendar.DAY_OF_MONTH), 0, 0, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val nowStart = java.util.Calendar.getInstance().apply {
        set(nowCal.get(java.util.Calendar.YEAR), nowCal.get(java.util.Calendar.MONTH), nowCal.get(java.util.Calendar.DAY_OF_MONTH), 0, 0, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val dayDiff = kotlin.math.round((nowStart - targetStart) / 86_400_000.0).toLong()
    return when {
        dayDiff == 0L -> loc("Today $timeText", "Bugün $timeText", "今天 $timeText")
        dayDiff == 1L -> loc("Yesterday $timeText", "Dün $timeText", "昨天 $timeText")
        dayDiff in 2L..6L -> loc("$dayDiff days ago", "$dayDiff gün önce", "$dayDiff 天前")
        else -> java.text.SimpleDateFormat("d MMM HH:mm", locale).format(java.util.Date(millis))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeviceSectionHeader(
    title: String,
    count: String = "",
    expanded: Boolean? = null,
    onClick: (() -> Unit)? = null,
) {
    val rowModifier = Modifier
        .fillMaxWidth()
        .padding(top = 8.dp, bottom = 4.dp)
        .clip(MaterialTheme.shapes.medium)
        .let {
            if (onClick != null) {
                it.heightIn(min = 48.dp).clickable(onClick = onClick)
            } else {
                it
            }
        }
        .padding(horizontal = 4.dp, vertical = 6.dp)
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
        Spacer(Modifier.weight(1f))
        if (count.isNotBlank()) {
            Text(
                count,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded != null) {
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) loc("Collapse section", "Bölümü daralt", "折叠分区") else loc("Expand section", "Bölümü genişlet", "展开分区"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClientSettingsScreen(
    client: HotspotClient,
    hotspotInterfaceName: String?,
    rateLimits: Map<String, RateLimitConfig>,
    telemetry: LiveTelemetryState,
    ttlState: TtlState?,
    isReadingUsage: Boolean,
    onRefreshUsage: (RateLimitConfig?) -> Unit,
    isApplyingRateLimit: Boolean,
    onApplyRateLimit: (RateLimitConfig) -> Unit,
    onRemoveRateLimit: (RateLimitConfig) -> Unit,
    onSetQuota: (String, String, String, Long, Int, QuotaPeriod, QuotaAction, String?, String?, Int) -> Unit,
    onRemoveQuota: (String, String, Int) -> Unit,
    onResetQuotaPeriod: (String, String, String, Int) -> Unit,
    onToggleBlock: (HotspotClient, Boolean, Int) -> Unit,
    onKickClient: (HotspotClient, Int) -> Unit = { _, _ -> },
    onCancelKickClient: (HotspotClient) -> Unit = {},
    onSetTimedBlock: (HotspotClient, Long, Int) -> Unit,
    onSaveClientRules: (HotspotClient, ClientRules, Int) -> Unit,
    networkState: NetworkPolicyManager.NetworkState?,
    isApplyingNetwork: Boolean,
    onSaveClientDns: (NetworkPolicyManager.DnsClientOverride) -> Unit,
    onSaveClientDnsFilter: (String, NetworkPolicyManager.DnsClientFilterPolicy?) -> Unit = { _, _ -> },
    onSaveClientQos: (String, NetworkPolicyManager.QosPriority) -> Unit,
    onSaveClientVpn: (String, NetworkPolicyManager.VpnClientAction) -> Unit,
    onSaveClientGroup: (String, String?) -> Unit,
    onSaveClientAllowlist: (String, Boolean) -> Unit,
    onSaveFirewall: (NetworkPolicyManager.FirewallPolicy) -> Unit,
    onRestoreFirewallRule: ((NetworkPolicyManager.FirewallRule, Int, Int) -> Unit)? = null,
    onSaveClientTtl: (ClientTtlOverride) -> Unit,
    isApplyingTtl: Boolean,
    speedUnit: SpeedUnit,
    onChangeSpeedUnit: (SpeedUnit) -> Unit,
    onWakeClient: (HotspotClient) -> Unit,
    onLogAction: (String, String, Boolean) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
    onUndoFeedback: (String, () -> Unit) -> Unit = { msg, _ -> onFeedback(msg, false) },
    autoBlockedMacs: Set<String> = emptySet(),
    onSaveDeviceName: (String, String?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isEditingDeviceName by remember(client.mac) { mutableStateOf(false) }
    var isConfirmingPeriodReset by remember(client.mac) { mutableStateOf(false) }
    var isConfirmingQuotaRemove by remember(client.mac) { mutableStateOf(false) }
    var pendingKickDurationSec by remember(client.mac) { mutableStateOf<Pair<String, Int>?>(null) }
    var pendingTimedBlockEpoch by remember(client.mac) { mutableStateOf<Pair<String, Long>?>(null) }
    var showCustomTimedBlockDialog by remember(client.mac) { mutableStateOf(false) }
    var showCustomL2KickDialog by remember(client.mac) { mutableStateOf(false) }
    var deviceNameDraft by remember(client.mac, client.customName, client.name) {
        mutableStateOf(client.customName ?: client.name.orEmpty())
    }
    val mac = client.mac.lowercase()
    val memberGroup = networkState?.groupForMac(mac)
    val policyStates = telemetry.policyStates
    val clientPolicy = policyStates[mac]
    val clientLimit = rateLimits[mac] ?: clientPolicy?.rateLimit
    val clientQuota = clientPolicy?.takeIf { it.quotaBytes > 0L }
    val clientTraffic = telemetry.trafficUsage[mac]
    val clientRate = telemetry.liveClientRates[mac]
    val wifiStation = telemetry.wifiStations[mac]
    val usedTcPreferences = remember(rateLimits, policyStates) {
        (rateLimits.values.mapNotNull { it.tcPreference } + policyStates.values.map { it.tcPreference }).toSet()
    }
    val clientPreference = clientLimit?.tcPreference ?: clientPolicy?.tcPreference
    ?: TcRateLimiter.allocateTcPreference(mac, usedTcPreferences - listOfNotNull(clientLimit?.tcPreference, clientPolicy?.tcPreference).toSet())
    val currentLanguage = AppLocale.currentLanguage
    val timeFormatter = remember(currentLanguage) { java.text.SimpleDateFormat("HH:mm", AppLocale.locale()) }
    var lastClientSpeedUnit by rememberSaveable(client.mac) { mutableStateOf(speedUnit) }
    var downloadLimit by rememberSaveable(client.mac, clientLimit?.downloadMbps) {
        mutableStateOf(clientLimit?.let { formatSpeedLimitInput(it.downloadMbps, lastClientSpeedUnit) } ?: "")
    }
    var uploadLimit by rememberSaveable(client.mac, clientLimit?.uploadMbps) {
        mutableStateOf(clientLimit?.let { formatSpeedLimitInput(it.uploadMbps, lastClientSpeedUnit) } ?: "")
    }
    val parsedDownloadMbps = parseSpeedLimitToMbps(downloadLimit, speedUnit, minMbps = 0, maxMbps = 1000)
    val parsedUploadMbps = parseSpeedLimitToMbps(uploadLimit, speedUnit, minMbps = 0, maxMbps = 1000)
    val speedKeyboardType = if (speedUnit == SpeedUnit.MBS) {
        androidx.compose.ui.text.input.KeyboardType.Decimal
    } else {
        androidx.compose.ui.text.input.KeyboardType.Number
    }
    val savedQuotaAmount = when {
        clientQuota == null -> ""
        clientQuota.quotaBytes % 1_073_741_824L == 0L -> (clientQuota.quotaBytes / 1_073_741_824L).toString()
        else -> (clientQuota.quotaBytes / 1_048_576L).toString()
    }
    val savedQuotaUnit = if (clientQuota == null || clientQuota.quotaBytes % 1_073_741_824L == 0L) "GB" else "MB"
    val savedPeriod = clientQuota?.quotaPeriod ?: QuotaPeriod.DAILY
    val savedAction = clientQuota?.quotaAction ?: QuotaAction.BLOCK
    val savedQuotaThrottleMbps = clientPolicy?.rules?.throttleMbps ?: 1
    var quotaAmount by rememberSaveable(client.mac, clientQuota?.quotaBytes) {
        mutableStateOf(savedQuotaAmount)
    }
    var quotaUnit by rememberSaveable(client.mac, clientQuota?.quotaBytes) {
        mutableStateOf(savedQuotaUnit)
    }
    var selectedPeriod by rememberSaveable(client.mac, clientQuota?.quotaPeriod) {
        mutableStateOf(savedPeriod)
    }
    var selectedAction by rememberSaveable(client.mac, clientQuota?.quotaAction) {
        mutableStateOf(savedAction)
    }
    var quotaThrottleText by rememberSaveable(client.mac, savedQuotaThrottleMbps) {
        mutableStateOf(formatSpeedLimitInput(savedQuotaThrottleMbps, lastClientSpeedUnit))
    }
    LaunchedEffect(speedUnit) {
        if (lastClientSpeedUnit != speedUnit) {
            val prev = lastClientSpeedUnit
            lastClientSpeedUnit = speedUnit
            if (downloadLimit.isNotBlank()) {
                parseSpeedLimitToMbps(downloadLimit, prev, 0, 1000)?.let { downloadLimit = formatSpeedLimitInput(it, speedUnit) }
            }
            if (uploadLimit.isNotBlank()) {
                parseSpeedLimitToMbps(uploadLimit, prev, 0, 1000)?.let { uploadLimit = formatSpeedLimitInput(it, speedUnit) }
            }
            parseSpeedLimitToMbps(quotaThrottleText, prev, 1, 1000)?.let { quotaThrottleText = formatSpeedLimitInput(it, speedUnit) }
        }
    }
    val parsedQuotaThrottleMbps = parseSpeedLimitToMbps(quotaThrottleText, speedUnit, minMbps = 1, maxMbps = 1000)
    val savedCustomStartDate = clientQuota?.customPeriodStartDate ?: LocalDate.now().toString()
    val savedCustomEndDate = clientQuota?.customPeriodEndDate ?: LocalDate.now().toString()
    var customStartDate by rememberSaveable(client.mac, clientQuota?.customPeriodStartDate) {
        mutableStateOf(savedCustomStartDate)
    }
    var customEndDate by rememberSaveable(client.mac, clientQuota?.customPeriodEndDate) {
        mutableStateOf(savedCustomEndDate)
    }
    var selectingCustomStartDate by remember { mutableStateOf(false) }
    var selectingCustomEndDate by remember { mutableStateOf(false) }
    val customStartDatePicker = rememberDatePickerState(initialSelectedDateMillis = customStartDate.toDatePickerMillis())
    val customEndDatePicker = rememberDatePickerState(initialSelectedDateMillis = customEndDate.toDatePickerMillis())
    val customDateRangeValid = runCatching {
        !LocalDate.parse(customStartDate).isAfter(LocalDate.parse(customEndDate))
    }.getOrDefault(false)
    val requestedQuotaBytes = quotaBytes(quotaAmount, quotaUnit)
    val currentTtlOverride = ttlState?.clientOverrides?.get(mac) ?: ClientTtlOverride(mac)
    val ttlCaps = ttlState?.capabilities
    var v4TtlMode by rememberSaveable(mac, currentTtlOverride.ipv4Mode) { mutableStateOf(currentTtlOverride.ipv4Mode) }
    var v4TtlText by rememberSaveable(mac, currentTtlOverride.ipv4Ttl) { mutableStateOf(currentTtlOverride.ipv4Ttl.toString()) }
    var v6HlMode by rememberSaveable(mac, currentTtlOverride.ipv6Mode) { mutableStateOf(currentTtlOverride.ipv6Mode) }
    var v6HlText by rememberSaveable(mac, currentTtlOverride.ipv6HopLimit) { mutableStateOf(currentTtlOverride.ipv6HopLimit.toString()) }
    val parsedClientV4Ttl = v4TtlText.toIntOrNull()?.takeIf { it in 1..255 }
    val parsedClientV6Hl = v6HlText.toIntOrNull()?.takeIf { it in 1..255 }
    var selectedTab by rememberSaveable(client.mac) { mutableStateOf(ClientDetailTab.CONTROL) }
    val tabStateHolder = rememberSaveableStateHolder()

    val speedDirty = if (clientLimit == null) {
        downloadLimit.isNotBlank() || uploadLimit.isNotBlank()
    } else {
        parsedDownloadMbps != clientLimit.downloadMbps || parsedUploadMbps != clientLimit.uploadMbps
    }
    val quotaDirty = if (clientQuota == null) {
        quotaAmount != savedQuotaAmount ||
            quotaUnit != savedQuotaUnit ||
            selectedPeriod != savedPeriod ||
            selectedAction != savedAction ||
            (selectedAction == QuotaAction.THROTTLE && parsedQuotaThrottleMbps != savedQuotaThrottleMbps) ||
            (selectedPeriod == QuotaPeriod.CUSTOM && (customStartDate != savedCustomStartDate || customEndDate != savedCustomEndDate))
    } else {
        requestedQuotaBytes != clientQuota.quotaBytes ||
            selectedPeriod != clientQuota.quotaPeriod ||
            selectedAction != clientQuota.quotaAction ||
            (selectedAction == QuotaAction.THROTTLE && parsedQuotaThrottleMbps != savedQuotaThrottleMbps) ||
            (selectedPeriod == QuotaPeriod.CUSTOM && (
                customStartDate != (clientQuota.customPeriodStartDate ?: savedCustomStartDate) ||
                    customEndDate != (clientQuota.customPeriodEndDate ?: savedCustomEndDate)
                ))
    }
    val ttlDirty = v4TtlMode != currentTtlOverride.ipv4Mode ||
        (v4TtlMode == ClientTtlMode.CUSTOM && v4TtlText.trim() != currentTtlOverride.ipv4Ttl.toString()) ||
        v6HlMode != currentTtlOverride.ipv6Mode ||
        (v6HlMode == ClientTtlMode.CUSTOM && v6HlText.trim() != currentTtlOverride.ipv6HopLimit.toString())

    var scheduleDirty by rememberSaveable(mac) { mutableStateOf(false) }
    var firewallDraftDirty by rememberSaveable(mac) { mutableStateOf(false) }
    var dnsDirty by rememberSaveable(mac) { mutableStateOf(false) }
    var adBlockDirty by rememberSaveable(mac) { mutableStateOf(false) }
    var qosDirty by rememberSaveable(mac) { mutableStateOf(false) }
    var vpnDirty by rememberSaveable(mac) { mutableStateOf(false) }
    var showDiscardConfirmDialog by rememberSaveable(mac) { mutableStateOf(false) }

    val hasAnyUnsavedChanges = speedDirty ||
        quotaDirty ||
        ttlDirty ||
        scheduleDirty ||
        firewallDraftDirty ||
        dnsDirty ||
        (networkState?.dns?.filter?.enabled == true && adBlockDirty) ||
        qosDirty ||
        vpnDirty

    val handleBackNavigation: () -> Unit = {
        if (hasAnyUnsavedChanges) {
            showDiscardConfirmDialog = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = true) { handleBackNavigation() }
    val l2KickUntilEpoch = telemetry.activeL2Kicks[mac] ?: 0L
    var l2KickNowSec by remember(mac, l2KickUntilEpoch) { mutableLongStateOf(System.currentTimeMillis() / 1000L) }
    val l2KickRemainingSec = (l2KickUntilEpoch - l2KickNowSec).coerceAtLeast(0L)
    LaunchedEffect(mac) {
        telemetry.activeL2Kicks = HotspotConfigManager.listActiveL2Kicks()
    }
    LaunchedEffect(mac, l2KickUntilEpoch) {
        if (l2KickUntilEpoch <= 0L) return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis() / 1000L
            l2KickNowSec = now
            if (now >= l2KickUntilEpoch) {
                telemetry.activeL2Kicks = HotspotConfigManager.listActiveL2Kicks()
                break
            }
            kotlinx.coroutines.delay(1000L)
        }
    }
    val refreshState = rememberPullToRefreshState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val pullToRefreshEnabled by remember(scrollBehavior) {
        derivedStateOf { scrollBehavior.state.collapsedFraction == 0f }
    }
    val isTitleCollapsed by remember(scrollBehavior) {
        derivedStateOf { scrollBehavior.state.collapsedFraction > 0.5f }
    }
    val statusText = when {
        !client.isPresenceKnown -> loc("Unknown", "Bilinmiyor", "未知")
        client.isOnline -> loc("Online", "Bağlı", "在线")
        else -> loc("Offline", "Çevrimdışı", "离线")
    }
    val dotColor = when {
        client.isPresenceKnown && client.isOnline -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    }
    val subtitleMeta = when {
        client.isPresenceKnown && !client.isOnline ->
            client.lastSeenAtMillis?.let { loc("$statusText · Last: ${formatRelativeLastSeen(it)}", "$statusText · Son: ${formatRelativeLastSeen(it)}", "$statusText · 上次：${formatRelativeLastSeen(it)}") }
                ?: "$statusText · ${client.mac}"
        client.displayName != null -> "$statusText · ${client.address} · ${client.mac}"
        else -> "$statusText · ${client.mac}"
    }

    val isHeaderScrolled by remember(scrollBehavior) {
        derivedStateOf { scrollBehavior.state.overlappedFraction > 0.01f }
    }
    val headerContainerColor by animateColorAsState(
        targetValue = if (isHeaderScrolled) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "clientDetailHeaderColor",
    )

    Column(modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        MediumFlexibleTopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = headerContainerColor,
                scrolledContainerColor = headerContainerColor,
            ),
            title = {
                Text(
                    client.displayName ?: client.address,
                    maxLines = if (isTitleCollapsed) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            subtitle = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Text(
                        subtitleMeta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = handleBackNavigation, enabled = !isApplyingRateLimit, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = loc("Back to devices list", "Cihaz listesine dön", "返回设备列表"))
                }
            },
            actions = {
                IconButton(
                    onClick = {
                        deviceNameDraft = client.customName ?: client.name.orEmpty()
                        isEditingDeviceName = true
                    },
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = loc("Edit device name", "Cihaz adını düzenle", "编辑设备名称"),
                    )
                }
                IconButton(onClick = { onRefreshUsage(clientLimit) }, enabled = !isReadingUsage, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Outlined.Refresh, contentDescription = loc("Refresh usage", "Kullanımı yenile", "刷新用量"))
                }
            },
            scrollBehavior = scrollBehavior,
        )
        PrimaryTabRow(
            selectedTabIndex = selectedTab.ordinal,
            containerColor = headerContainerColor,
        ) {
            ClientDetailTab.entries.forEach { tabItem ->
                val isTabSelected = selectedTab == tabItem
                Tab(
                    selected = isTabSelected,
                    onClick = { selectedTab = tabItem },
                    text = {
                        Text(
                            tabItem.label,
                            style = if (isTabSelected) MaterialTheme.typography.titleSmallEmphasized else MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
        PullToRefreshBox(
            isRefreshing = isReadingUsage,
            onRefresh = { onRefreshUsage(clientLimit) },
            state = refreshState,
            enabled = pullToRefreshEnabled,
            modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = refreshState,
                    isRefreshing = isReadingUsage,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            val detailHorizontalMargin = if (LocalConfiguration.current.screenWidthDp >= 600) 24.dp else 16.dp
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
            Column(
                Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(start = detailHorizontalMargin, end = detailHorizontalMargin, top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val tabMotionScheme = MaterialTheme.motionScheme
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val spatialSpec = tabMotionScheme.defaultSpatialSpec<IntOffset>()
                        val effectsSpec = tabMotionScheme.defaultEffectsSpec<Float>()
                        val forward = targetState.ordinal > initialState.ordinal
                        val enterSlide = slideInHorizontally(animationSpec = spatialSpec) { fullWidth ->
                            if (forward) fullWidth / 4 else -fullWidth / 4
                        }
                        val exitSlide = slideOutHorizontally(animationSpec = spatialSpec) { fullWidth ->
                            if (forward) -fullWidth / 4 else fullWidth / 4
                        }
                        (enterSlide + fadeIn(animationSpec = effectsSpec)) togetherWith
                            (exitSlide + fadeOut(animationSpec = effectsSpec)) using null
                    },
                    label = "client_detail_tab_transition",
                ) { tab ->
                    tabStateHolder.SaveableStateProvider(tab) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        when (tab) {
                            ClientDetailTab.CONTROL -> {
                val isManuallyBlocked = clientPolicy?.blocked == true
                val isTimedBlocked = clientPolicy?.isTimedBlocked == true
                val isBlockedAny = isManuallyBlocked || isTimedBlocked
                val timedBlockUntilText = if (isTimedBlocked) {
                    timeFormatter.format(java.util.Date(clientPolicy.rules.blockUntilEpoch * 1000L))
                } else null
                val accessEffectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
                val accessContainerColor by animateColorAsState(
                    targetValue = if (isBlockedAny) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    animationSpec = accessEffectsSpec,
                    label = "access_container_color",
                )
                val accessTitleColor by animateColorAsState(
                    targetValue = if (isBlockedAny) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                    animationSpec = accessEffectsSpec,
                    label = "access_title_color",
                )
                val accessSubtitleColor by animateColorAsState(
                    targetValue = if (isBlockedAny) MaterialTheme.colorScheme.onErrorContainer.copy(alpha = .85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = accessEffectsSpec,
                    label = "access_subtitle_color",
                )
                Surface(
                    shape = MaterialTheme.shapes.largeIncreased,
                    color = accessContainerColor,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    loc("Internet access", "İnternet erişimi", "互联网访问"),
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = accessTitleColor,
                                )
                                val isAutoBlocked = isManuallyBlocked && mac in autoBlockedMacs
                                Text(
                                    when {
                                        !client.isPresenceKnown -> loc("Connection status unavailable", "Bağlantı durumu alınamadı", "无法获取连接状态")
                                        !client.isOnline -> if (isAutoBlocked) {
                                            loc("Auto-blocked (new MAC) — offline", "Otomatik engellendi (yeni MAC) — çevrimdışı", "自动阻止（新 MAC）— 离线")
                                        } else {
                                            loc("Offline — rule applies on reconnect", "Çevrimdışı — kural yeniden bağlanınca uygulanır", "离线 — 重新连接后应用规则")
                                        }
                                        isAutoBlocked -> loc("Auto-blocked (new MAC) — internet traffic dropped", "Otomatik engellendi (yeni MAC) — internet trafiği kesildi", "已自动阻止（新 MAC）— 互联网流量已丢弃")
                                        isManuallyBlocked -> loc("Blocked — all internet traffic (IPv4/IPv6) dropped", "Engellendi — tüm internet trafiği (IPv4/IPv6) kesildi", "已阻止 — 所有互联网流量（IPv4/IPv6）已丢弃")
                                        isTimedBlocked -> loc("Timed block — until $timedBlockUntilText", "Süreli engelli — $timedBlockUntilText saatine kadar", "限时阻止 — 至 $timedBlockUntilText")
                                        clientPolicy?.activeReason == "schedule_block" -> loc("Blocked by schedule", "Zaman planı nedeniyle engelli", "已按计划阻止")
                                        clientPolicy?.activeReason == "quota_throttle" -> loc("Quota exhausted — throttled to ${clientPolicy.effectiveDownMbps} Mbit/s", "Kota doldu — ${clientPolicy.effectiveDownMbps} Mbit/s düşürüldü", "配额已用尽 — 已限速至 ${clientPolicy.effectiveDownMbps} Mbit/s")
                                        clientPolicy?.activeReason == "schedule_throttle" -> loc("Schedule — ${clientPolicy.effectiveDownMbps} Mbit/s", "Zaman planı — ${clientPolicy.effectiveDownMbps} Mbit/s", "计划 — ${clientPolicy.effectiveDownMbps} Mbit/s")
                                        clientQuota?.exhausted == true && clientQuota.quotaAction == QuotaAction.BLOCK -> loc("Access stopped due to quota limit", "Kota dolduğu için erişim durduruldu", "因配额上限已停止访问")
                                        clientQuota?.exhausted == true && clientQuota.quotaAction == QuotaAction.THROTTLE -> loc("Quota exhausted — speed throttled", "Kota doldu — hız düşürüldü", "配额已用尽 — 速率已限制")
                                        clientQuota?.exhausted == true -> loc("Allowed — quota exceeded (warning mode)", "Açık — kota aşıldı (uyarı modu)", "已允许 — 配额已超出（警告模式）")
                                        else -> loc("Allowed — internet traffic permitted", "Açık — internet trafiğine izin veriliyor", "已允许 — 互联网流量已放行")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accessSubtitleColor,
                                )
                            }
                            InternetAccessSwitch(
                                allowed = !isBlockedAny,
                                enabled = !isApplyingRateLimit && hotspotInterfaceName != null,
                                onAllowedChange = { allowed ->
                                    onToggleBlock(client, !allowed, clientPreference)
                                },
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    loc("Kick from Wi-Fi (L2)", "Wi-Fi'dan at (L2)", "从 Wi-Fi 踢出（L2）"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isBlockedAny) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (l2KickRemainingSec > 0L) {
                                    Spacer(Modifier.weight(1f))
                                    val hrs = l2KickRemainingSec / 3600L
                                    val mins = (l2KickRemainingSec % 3600L) / 60L
                                    val secs = l2KickRemainingSec % 60L
                                    val countdownText = if (hrs > 0L) {
                                        String.format(AppLocale.locale(), loc("Kicked · %d:%02d:%02d", "Uzaklaştırıldı · %d:%02d:%02d", "已踢出 · %d:%02d:%02d"), hrs, mins, secs)
                                    } else {
                                        String.format(AppLocale.locale(), loc("Kicked · %d:%02d", "Uzaklaştırıldı · %d:%02d", "已踢出 · %d:%02d"), mins, secs)
                                    }
                                    Text(
                                        countdownText,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = if (isBlockedAny) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.tertiary,
                                    )
                                }
                            }
                            if (l2KickRemainingSec > 0L) {
                                FilledTonalButton(
                                    onClick = { onCancelKickClient(client) },
                                    enabled = !isApplyingRateLimit,
                                    modifier = Modifier.fillMaxWidth(),
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(loc("Cancel Wi-Fi Kick", "Wi-Fi Uzaklaştırmayı Kaldır", "取消 Wi-Fi 踢出"))
                                }
                            }
                            val kickEnabled = !isApplyingRateLimit && hotspotInterfaceName != null
                            var kickMenuExpanded by remember(client.mac) { mutableStateOf(false) }
                            LaunchedEffect(kickEnabled) {
                                if (!kickEnabled) kickMenuExpanded = false
                            }
                            val kickArrowRotation by animateFloatAsState(
                                targetValue = if (kickMenuExpanded) 180f else 0f,
                                animationSpec = MotionScheme.standard().fastSpatialSpec(),
                                label = "kick_split_arrow",
                            )
                            val l2KickOptions = listOf<Pair<String, Int?>>(
                                loc("1 min", "1 dk", "1 分钟") to 60,
                                loc("5 min", "5 dk", "5 分钟") to 300,
                                loc("15 min", "15 dk", "15 分钟") to 900,
                                loc("30 min", "30 dk", "30 分钟") to 1800,
                                loc("1 hr", "1 saat", "1 小时") to 3600,
                                loc("Custom…", "Özel…", "自定义…") to null,
                            )
                            Box {
                                SplitButtonLayout(
                                    leadingButton = {
                                        SplitButtonDefaults.TonalLeadingButton(
                                            onClick = { onKickClient(client, 300) },
                                            enabled = kickEnabled,
                                        ) {
                                            Icon(
                                                Icons.Outlined.WifiOff,
                                                contentDescription = null,
                                                modifier = Modifier.size(SplitButtonDefaults.leadingButtonIconSizeFor(SplitButtonDefaults.SmallContainerHeight)),
                                            )
                                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                            Text(loc("Kick 5 min", "5 dk at", "踢出 5 分钟"), maxLines = 1, softWrap = false)
                                        }
                                    },
                                    trailingButton = {
                                        SplitButtonDefaults.TonalTrailingButton(
                                            checked = kickMenuExpanded,
                                            onCheckedChange = { kickMenuExpanded = it },
                                            enabled = kickEnabled,
                                            modifier = Modifier.semantics {
                                                stateDescription = if (kickMenuExpanded) {
                                                    loc("Expanded", "Açık", "已展开")
                                                } else {
                                                    loc("Collapsed", "Kapalı", "已收起")
                                                }
                                            },
                                        ) {
                                            Icon(
                                                Icons.Outlined.KeyboardArrowDown,
                                                contentDescription = loc("More kick durations", "Diğer uzaklaştırma süreleri", "更多踢出时长"),
                                                modifier = Modifier
                                                    .size(SplitButtonDefaults.SmallTrailingButtonIconSize)
                                                    .rotate(kickArrowRotation),
                                            )
                                        }
                                    },
                                )
                                DropdownMenuPopup(
                                    expanded = kickMenuExpanded,
                                    onDismissRequest = { kickMenuExpanded = false },
                                ) {
                                    DropdownMenuGroup(
                                        shapes = MenuDefaults.groupShape(index = 0, count = 1),
                                    ) {
                                        l2KickOptions.forEachIndexed { idx, (lbl, duration) ->
                                            DropdownMenuItem(
                                                onClick = {
                                                    kickMenuExpanded = false
                                                    if (duration == null) {
                                                        showCustomL2KickDialog = true
                                                    } else if (duration >= 900) {
                                                        pendingKickDurationSec = lbl to duration
                                                    } else {
                                                        onKickClient(client, duration)
                                                    }
                                                },
                                                text = { Text(lbl, maxLines = 1, softWrap = false) },
                                                shape = MenuDefaults.itemShape(index = idx, count = l2KickOptions.size).shape,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        ExpressiveExpandable(visible = !isManuallyBlocked, verticalSpacing = 8.dp) {
                            Text(
                                loc("Timed block", "Belirli süreli engelle", "限时阻止"),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isTimedBlocked) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (isTimedBlocked) {
                                FilledTonalButton(
                                    onClick = { onSetTimedBlock(client, 0L, clientPreference) },
                                    enabled = !isApplyingRateLimit && hotspotInterfaceName != null,
                                    modifier = Modifier.fillMaxWidth(),
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(loc("Remove Timed Block", "Süreli Engeli Kaldır", "移除限时阻止"))
                                }
                            }
                            val timedBlockEnabled = !isApplyingRateLimit && hotspotInterfaceName != null
                            var timedBlockMenuExpanded by remember(client.mac) { mutableStateOf(false) }
                            LaunchedEffect(timedBlockEnabled, isManuallyBlocked) {
                                if (!timedBlockEnabled || isManuallyBlocked) timedBlockMenuExpanded = false
                            }
                            val timedBlockArrowRotation by animateFloatAsState(
                                targetValue = if (timedBlockMenuExpanded) 180f else 0f,
                                animationSpec = MotionScheme.standard().fastSpatialSpec(),
                                label = "timed_block_split_arrow",
                            )
                            val computeTomorrowStartSec = {
                                java.util.Calendar.getInstance().apply {
                                    add(java.util.Calendar.DAY_OF_YEAR, 1)
                                    set(java.util.Calendar.HOUR_OF_DAY, 0)
                                    set(java.util.Calendar.MINUTE, 0)
                                    set(java.util.Calendar.SECOND, 0)
                                    set(java.util.Calendar.MILLISECOND, 0)
                                }.timeInMillis / 1000L
                            }
                            val timedBlockOptions = listOf<Pair<String, Long?>>(
                                loc("15 min", "15 dk", "15 分钟") to 15 * 60L,
                                loc("30 min", "30 dk", "30 分钟") to 30 * 60L,
                                loc("1 hr", "1 saat", "1 小时") to 60 * 60L,
                                loc("2 hr", "2 saat", "2 小时") to 2 * 60 * 60L,
                                loc("Until tomorrow", "Yarına kadar", "至明天") to -1L,
                                loc("Custom…", "Özel…", "自定义…") to null,
                            )
                            Box {
                                SplitButtonLayout(
                                    leadingButton = {
                                        SplitButtonDefaults.TonalLeadingButton(
                                            onClick = {
                                                val now = System.currentTimeMillis() / 1000L
                                                onSetTimedBlock(client, now + 15 * 60L, clientPreference)
                                            },
                                            enabled = timedBlockEnabled,
                                        ) {
                                            Icon(
                                                Icons.Outlined.Schedule,
                                                contentDescription = null,
                                                modifier = Modifier.size(SplitButtonDefaults.leadingButtonIconSizeFor(SplitButtonDefaults.SmallContainerHeight)),
                                            )
                                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                            Text(loc("Block 15 min", "15 dk engelle", "阻止 15 分钟"), maxLines = 1, softWrap = false)
                                        }
                                    },
                                    trailingButton = {
                                        SplitButtonDefaults.TonalTrailingButton(
                                            checked = timedBlockMenuExpanded,
                                            onCheckedChange = { timedBlockMenuExpanded = it },
                                            enabled = timedBlockEnabled,
                                            modifier = Modifier.semantics {
                                                stateDescription = if (timedBlockMenuExpanded) {
                                                    loc("Expanded", "Açık", "已展开")
                                                } else {
                                                    loc("Collapsed", "Kapalı", "已收起")
                                                }
                                            },
                                        ) {
                                            Icon(
                                                Icons.Outlined.KeyboardArrowDown,
                                                contentDescription = loc("More block durations", "Diğer engelleme süreleri", "更多阻止时长"),
                                                modifier = Modifier
                                                    .size(SplitButtonDefaults.SmallTrailingButtonIconSize)
                                                    .rotate(timedBlockArrowRotation),
                                            )
                                        }
                                    },
                                )
                                DropdownMenuPopup(
                                    expanded = timedBlockMenuExpanded,
                                    onDismissRequest = { timedBlockMenuExpanded = false },
                                ) {
                                    DropdownMenuGroup(
                                        shapes = MenuDefaults.groupShape(index = 0, count = 1),
                                    ) {
                                        timedBlockOptions.forEachIndexed { idx, (lbl, durationSec) ->
                                            DropdownMenuItem(
                                                onClick = {
                                                    timedBlockMenuExpanded = false
                                                    if (durationSec == null) {
                                                        showCustomTimedBlockDialog = true
                                                    } else {
                                                        val now = System.currentTimeMillis() / 1000L
                                                        val targetEpoch = if (durationSec < 0L) computeTomorrowStartSec() else now + durationSec
                                                        if (targetEpoch - now >= 3600L) {
                                                            pendingTimedBlockEpoch = lbl to targetEpoch
                                                        } else {
                                                            onSetTimedBlock(client, targetEpoch, clientPreference)
                                                        }
                                                    }
                                                },
                                                text = { Text(lbl, maxLines = 1, softWrap = false) },
                                                shape = MenuDefaults.itemShape(index = idx, count = timedBlockOptions.size).shape,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                clientPolicy?.let { policy ->
                    val applicationLabel = when (policy.applyStatus) {
                        "applied" -> loc("Rules applied", "Kurallar uygulandı", "规则已应用")
                        "syncing" -> loc("Applying rules", "Kurallar uygulanıyor", "正在应用规则")
                        "waiting" -> loc("Waiting for hotspot interface", "Hotspot arayüzü bekleniyor", "正在等待热点接口")
                        "failed" -> loc("Rules failed to apply", "Kurallar uygulanamadı", "规则应用失败")
                        "disabled" -> loc("Policy disabled", "Politika kapalı", "策略已停用")
                        else -> loc("Apply status not reported yet", "Uygulama durumu henüz raporlanmadı", "尚未报告应用状态")
                    }
                    val isFailed = policy.applyStatus == "failed"
                    Surface(
                        shape = MaterialTheme.shapes.largeIncreased,
                        color = if (isFailed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                loc("Rule status: $applicationLabel", "Kural durumu: $applicationLabel", "规则状态：$applicationLabel"),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isFailed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                            )
                            policy.applyLastError?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isFailed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.error,
                                )
                            }
                            policy.applyLastSyncAtMillis?.let { syncedAt ->
                                Text(
                                    loc("Last check: ", "Son kontrol: ", "上次检查：") + java.text.DateFormat.getTimeInstance(java.text.DateFormat.DEFAULT, AppLocale.locale()).format(java.util.Date(syncedAt)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isFailed) MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                ClientSectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Icon(Icons.Outlined.Speed, contentDescription = null, modifier = Modifier.padding(10.dp).size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(loc("Speed limit", "Hız sınırı", "速率限制"), style = MaterialTheme.typography.titleMediumEmphasized)
                            Text(loc("Configure download and upload limits", "İndirme ve yüklemeyi ayarla", "配置下载与上传限制"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (clientLimit != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                if (clientLimit != null) loc("Active", "Etkin", "已启用") else loc("Off", "Kapalı", "已停用"),
                                Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (clientLimit != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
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
                    if (clientLimit == null && memberGroup != null && (memberGroup.downMbps > 0L || memberGroup.upMbps > 0L)) {
                        Text(
                            loc(
                                "Group inherited (${memberGroup.name}): ↓ ${formatSpeedLimitInput(memberGroup.downMbps.toInt(), speedUnit)} / ↑ ${formatSpeedLimitInput(memberGroup.upMbps.toInt(), speedUnit)} ${speedUnit.label}",
                                "Grup mirası (${memberGroup.name}): ↓ ${formatSpeedLimitInput(memberGroup.downMbps.toInt(), speedUnit)} / ↑ ${formatSpeedLimitInput(memberGroup.upMbps.toInt(), speedUnit)} ${speedUnit.label}",
                                "继承自分组（${memberGroup.name}）：↓ ${formatSpeedLimitInput(memberGroup.downMbps.toInt(), speedUnit)} / ↑ ${formatSpeedLimitInput(memberGroup.upMbps.toInt(), speedUnit)} ${speedUnit.label}",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = downloadLimit,
                            onValueChange = { value ->
                                downloadLimit = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                                else value.filter(Char::isDigit).take(4)
                            },
                            label = { Text(loc("Download", "İndirme", "下载")) },
                            suffix = { Text(speedUnit.label) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = uploadLimit,
                            onValueChange = { value ->
                                uploadLimit = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                                else value.filter(Char::isDigit).take(4)
                            },
                            label = { Text(loc("Upload", "Yükleme", "上传")) },
                            suffix = { Text(speedUnit.label) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    val clientSpeedPresets = listOf(2 to 1, 5 to 2, 10 to 5, 25 to 10, 50 to 20)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            loc("Quick presets", "Hızlı seçim", "快捷预设"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ExpressivePresetChipRow(
                            options = clientSpeedPresets,
                            selected = clientSpeedPresets.firstOrNull { (d, u) -> parsedDownloadMbps == d && parsedUploadMbps == u },
                            label = { (d, u) ->
                                if (speedUnit == SpeedUnit.MBPS) "↓$d/↑$u"
                                else "↓${formatSpeedLimitInput(d, speedUnit)}/↑${formatSpeedLimitInput(u, speedUnit)}"
                            },
                            onSelect = { (d, u) ->
                                downloadLimit = formatSpeedLimitInput(d, speedUnit)
                                uploadLimit = formatSpeedLimitInput(u, speedUnit)
                            },
                        )
                    }
                    if ((parsedDownloadMbps ?: 0) > 0 || (parsedUploadMbps ?: 0) > 0) {
                        Text(
                            loc("Equivalent: ", "Eşdeğeri: ", "等效值：") + "↓ ${formatSpeedEquivalent(parsedDownloadMbps ?: 0, speedUnit)} · ↑ ${formatSpeedEquivalent(parsedUploadMbps ?: 0, speedUnit)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(loc("Enter 0 in one direction to limit only the other.", "Bir yönde 0 girerek yalnızca diğer yönü sınırla.", "一个方向填 0 则仅限制另一个方向。"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    UnsavedChangesBanner(
                        visible = speedDirty,
                        onDiscard = {
                            downloadLimit = clientLimit?.let { formatSpeedLimitInput(it.downloadMbps, speedUnit) } ?: ""
                            uploadLimit = clientLimit?.let { formatSpeedLimitInput(it.uploadMbps, speedUnit) } ?: ""
                        },
                    )
                    ExpressiveButtonGroup {
                        customItem(
                            buttonGroupContent = {
                                val interactionSource = remember { MutableInteractionSource() }
                                FilledTonalButton(
                                    onClick = {
                                        val downVal = parsedDownloadMbps
                                        val upVal = parsedUploadMbps
                                        if (hotspotInterfaceName != null && downVal != null && upVal != null) {
                                            onApplyRateLimit(
                                                RateLimitConfig(
                                                    interfaceName = hotspotInterfaceName,
                                                    address = client.address,
                                                    downloadMbps = downVal,
                                                    uploadMbps = upVal,
                                                    macAddress = client.mac,
                                                    tcPreference = clientPreference,
                                                ),
                                            )
                                        }
                                    },
                                    enabled = !isApplyingRateLimit && hotspotInterfaceName != null &&
                                            parsedDownloadMbps != null &&
                                            parsedUploadMbps != null &&
                                            (parsedDownloadMbps + parsedUploadMbps) > 0,
                                    interactionSource = interactionSource,
                                    modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(if (isApplyingRateLimit) loc("Applying…", "Uygulanıyor…", "正在应用…") else loc("Apply speed", "Hızı uygula", "应用速率"), maxLines = 1, softWrap = false) }
                            },
                            menuContent = { state ->
                                DropdownMenuItem(
                                    text = { Text(loc("Apply speed", "Hızı uygula", "应用速率")) },
                                    enabled = !isApplyingRateLimit && hotspotInterfaceName != null &&
                                            parsedDownloadMbps != null &&
                                            parsedUploadMbps != null &&
                                            (parsedDownloadMbps + parsedUploadMbps) > 0,
                                    onClick = {
                                        state.dismiss()
                                        val downVal = parsedDownloadMbps
                                        val upVal = parsedUploadMbps
                                        if (hotspotInterfaceName != null && downVal != null && upVal != null) {
                                            onApplyRateLimit(
                                                RateLimitConfig(
                                                    interfaceName = hotspotInterfaceName,
                                                    address = client.address,
                                                    downloadMbps = downVal,
                                                    uploadMbps = upVal,
                                                    macAddress = client.mac,
                                                    tcPreference = clientPreference,
                                                ),
                                            )
                                        }
                                    },
                                )
                            },
                        )
                        if (clientLimit != null) {
                            customItem(
                                buttonGroupContent = {
                                    val interactionSource = remember { MutableInteractionSource() }
                                    OutlinedButton(
                                        onClick = { onRemoveRateLimit(clientLimit) },
                                        enabled = !isApplyingRateLimit,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        interactionSource = interactionSource,
                                        modifier = Modifier.animateWidth(interactionSource),
                                        shapes = ButtonDefaults.shapes(),
                                    ) { Text(loc("Remove", "Kaldır", "移除"), maxLines = 1, softWrap = false) }
                                },
                                menuContent = { state ->
                                    DropdownMenuItem(
                                        text = { Text(loc("Remove", "Kaldır", "移除")) },
                                        enabled = !isApplyingRateLimit,
                                        onClick = {
                                            state.dismiss()
                                            onRemoveRateLimit(clientLimit)
                                        },
                                    )
                                },
                            )
                        }
                    }
                    if (clientTraffic != null && clientLimit != null) {
                        Text(
                            loc("Dropped packets  ", "Düşen paket  ", "丢包数  ") + "↓ ${clientTraffic.downloadDroppedPackets} · ↑ ${clientTraffic.uploadDroppedPackets}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                ClientSectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.padding(10.dp).size(22.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(loc("Traffic quota", "Trafik kotası", "流量配额"), style = MaterialTheme.typography.titleMediumEmphasized)
                            Text(loc("Total download + upload", "Toplam indirme + yükleme", "下载 + 上传总量"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (clientQuota != null) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                if (clientQuota != null) loc("Active", "Etkin", "已启用") else loc("Off", "Kapalı", "已停用"),
                                Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (clientQuota != null) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (clientPolicy != null) {
                        val lifetimeUsed = clientPolicy.lifetimeUsedBytes
                        val periodUsed = clientPolicy.periodUsedBytes
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (clientQuota != null) {
                                    val periodDescription = if (clientQuota.quotaPeriod == QuotaPeriod.CUSTOM) {
                                        val phaseLabel = when (clientQuota.periodKey.substringAfterLast(':')) {
                                            "pending" -> loc("not started yet", "henüz başlamadı", "尚未开始")
                                            "expired" -> loc("expired", "süresi doldu", "已过期")
                                            else -> loc("active", "aktif", "生效中")
                                        }
                                        "${clientQuota.customPeriodStartDate ?: "?"} - ${clientQuota.customPeriodEndDate ?: "?"} · $phaseLabel"
                                    } else clientQuota.periodKey
                                    val periodLabel = loc("${clientQuota.quotaPeriod.label} quota ($periodDescription)", "${clientQuota.quotaPeriod.label} kota ($periodDescription)", "${clientQuota.quotaPeriod.label}配额（$periodDescription）")
                                    Text(
                                        "$periodLabel: ${formatBytes(periodUsed)} / ${formatBytes(clientQuota.quotaBytes)}${
                                            if (clientQuota.exhausted) {
                                                when (clientQuota.quotaAction) {
                                                    QuotaAction.BLOCK -> loc(" · exhausted", " · doldu", " · 已用尽")
                                                    QuotaAction.THROTTLE -> loc(" · exhausted (${clientQuota.rules.throttleMbps} Mbit/s)", " · doldu (${clientQuota.rules.throttleMbps} Mbit/s)", " · 已用尽（${clientQuota.rules.throttleMbps} Mbit/s）")
                                                    QuotaAction.WARN -> loc(" · exceeded (warning)", " · aşıldı (uyarı)", " · 已超出（警告）")
                                                }
                                            } else ""
                                        }",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        color = if (clientQuota.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                    )
                                    val animatedClientQuotaProgress by animateFloatAsState(
                                        targetValue = (periodUsed.toDouble() / clientQuota.quotaBytes).toFloat().coerceIn(0f, 1f),
                                        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                                        label = "client_quota_progress",
                                    )
                                    LinearWavyProgressIndicator(
                                        progress = { animatedClientQuotaProgress },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = if (clientQuota.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                    )
                                    Text(
                                        loc("Remaining: ${formatBytes((clientQuota.quotaBytes - periodUsed).coerceAtLeast(0L))} · Action: ${clientQuota.quotaAction.label}", "Kalan: ${formatBytes((clientQuota.quotaBytes - periodUsed).coerceAtLeast(0L))} · Eylem: ${clientQuota.quotaAction.label}", "剩余：${formatBytes((clientQuota.quotaBytes - periodUsed).coerceAtLeast(0L))} · 操作：${clientQuota.quotaAction.label}"),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    loc("Total device usage: ", "Toplam cihaz kullanımı: ", "设备总用量：") + "${formatBytes(lifetimeUsed)}  (↓ ${formatBytes(clientPolicy.downloadedBytes)} · ↑ ${formatBytes(clientPolicy.uploadedBytes)})",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (clientRate != null) {
                                    Text(
                                        loc("Live speed  ", "Anlık hız  ", "实时速率  ") + "↓ ${formatSpeed(clientRate.downloadBytesPerSec, speedUnit)} · ↑ ${formatSpeed(clientRate.uploadBytesPerSec, speedUnit)}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                        color = if (clientRate.downloadBytesPerSec > 0L || clientRate.uploadBytesPerSec > 0L) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExpressiveDropdownSelector(
                            options = QuotaPeriod.entries,
                            selected = selectedPeriod,
                            label = { it.label },
                            labelText = loc("Quota period", "Kota dönemi", "配额周期"),
                            onSelect = { selectedPeriod = it },
                        )
                    }
                    ExpressiveExpandable(visible = selectedPeriod == QuotaPeriod.CUSTOM, verticalSpacing = 8.dp) {
                        ExpressiveButtonGroup {
                            customItem(
                                buttonGroupContent = {
                                    val interactionSource = remember { MutableInteractionSource() }
                                    FilledTonalButton(
                                        onClick = { selectingCustomStartDate = true },
                                        shapes = ButtonDefaults.shapes(),
                                        interactionSource = interactionSource,
                                        modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                    ) { Text(loc("Start: $customStartDate", "Başlangıç: $customStartDate", "开始：$customStartDate"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                },
                                menuContent = { state ->
                                    DropdownMenuItem(
                                        text = { Text(loc("Start: $customStartDate", "Başlangıç: $customStartDate", "开始：$customStartDate")) },
                                        onClick = { state.dismiss(); selectingCustomStartDate = true },
                                    )
                                },
                            )
                            customItem(
                                buttonGroupContent = {
                                    val interactionSource = remember { MutableInteractionSource() }
                                    FilledTonalButton(
                                        onClick = { selectingCustomEndDate = true },
                                        shapes = ButtonDefaults.shapes(),
                                        interactionSource = interactionSource,
                                        modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                    ) { Text(loc("End: $customEndDate", "Bitiş: $customEndDate", "结束：$customEndDate"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                                },
                                menuContent = { state ->
                                    DropdownMenuItem(
                                        text = { Text(loc("End: $customEndDate", "Bitiş: $customEndDate", "结束：$customEndDate")) },
                                        onClick = { state.dismiss(); selectingCustomEndDate = true },
                                    )
                                },
                            )
                        }
                        if (!customDateRangeValid) {
                            Text(loc("End date cannot be earlier than start date.", "Bitiş tarihi başlangıç tarihinden önce olamaz.", "结束日期不能早于开始日期。"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(loc("Action when quota reached", "Kota dolunca eylem", "达到配额时的操作"), style = MaterialTheme.typography.labelLarge)
                        ConnectedChoiceButtonGroup(
                            options = QuotaAction.entries,
                            selected = selectedAction,
                            label = { it.shortLabel },
                            onSelect = { selectedAction = it },
                        )
                        ExpressiveExpandable(visible = selectedAction == QuotaAction.THROTTLE, verticalSpacing = 8.dp) {
                            OutlinedTextField(
                                value = quotaThrottleText,
                                onValueChange = { value ->
                                    quotaThrottleText = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                                    else value.filter(Char::isDigit).take(4)
                                },
                                label = { Text(loc("Post-quota speed", "Kota sonrası hız", "配额用尽后速率")) },
                                suffix = { Text(speedUnit.label) },
                                singleLine = true,
                                isError = quotaThrottleText.isNotBlank() && parsedQuotaThrottleMbps == null,
                                keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            val quotaThrottlePresets = listOf(1, 2, 5)
                            ExpressivePresetChipRow(
                                options = quotaThrottlePresets,
                                selected = quotaThrottlePresets.firstOrNull { parsedQuotaThrottleMbps == it },
                                label = { "${formatSpeedLimitInput(it, speedUnit)} ${speedUnit.label}" },
                                onSelect = { quotaThrottleText = formatSpeedLimitInput(it, speedUnit) },
                            )
                            parsedQuotaThrottleMbps?.let { th ->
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(loc("Unit:", "Birim:", "单位："), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ConnectedChoiceButtonGroup(
                            options = listOf("MB", "GB"),
                            selected = quotaUnit,
                            label = { it },
                            onSelect = { quotaUnit = it },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = quotaAmount,
                        onValueChange = { quotaAmount = it.filter(Char::isDigit).take(9) },
                        label = { Text(loc("Quota amount", "Kota miktarı", "配额数量")) },
                        suffix = { Text(quotaUnit) },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val clientQuotaPresets = listOf("500" to "MB", "1" to "GB", "2" to "GB", "5" to "GB", "10" to "GB", "20" to "GB")
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            loc("Quick presets", "Hızlı seçim", "快捷预设"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ExpressivePresetChipRow(
                            options = clientQuotaPresets,
                            selected = clientQuotaPresets.firstOrNull { (amt, unit) -> quotaAmount == amt && quotaUnit == unit },
                            label = { (amt, unit) -> "$amt $unit" },
                            onSelect = { (amt, unit) ->
                                quotaAmount = amt
                                quotaUnit = unit
                            },
                        )
                    }
                    Text(
                        loc("Quota tracks both IPv4 and IPv6 traffic. Daily, weekly, and monthly quotas reset automatically.", "Kota hem IPv4 hem IPv6 trafiğini sayar. Günlük, haftalık ve aylık kotalar kendiliğinden yenilenir.", "配额同时统计 IPv4 和 IPv6 流量。每日、每周和每月的配额会自动重置。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    UnsavedChangesBanner(
                        visible = quotaDirty,
                        onDiscard = {
                            quotaAmount = savedQuotaAmount
                            quotaUnit = savedQuotaUnit
                            selectedPeriod = savedPeriod
                            selectedAction = savedAction
                            quotaThrottleText = formatSpeedLimitInput(savedQuotaThrottleMbps, speedUnit)
                            customStartDate = savedCustomStartDate
                            customEndDate = savedCustomEndDate
                        },
                    )
                    ExpressiveButtonGroup {
                        customItem(
                            buttonGroupContent = {
                                val interactionSource = remember { MutableInteractionSource() }
                                FilledTonalButton(
                                    onClick = {
                                        requestedQuotaBytes?.let { bytes ->
                                            hotspotInterfaceName?.let { iface ->
                                                onSetQuota(
                                                    iface,
                                                    client.address,
                                                    client.mac,
                                                    bytes,
                                                    clientPreference,
                                                    selectedPeriod,
                                                    selectedAction,
                                                    if (selectedPeriod == QuotaPeriod.CUSTOM) customStartDate else null,
                                                    if (selectedPeriod == QuotaPeriod.CUSTOM) customEndDate else null,
                                                    parsedQuotaThrottleMbps ?: 1,
                                                )
                                            }
                                        }
                                    },
                                    enabled = !isApplyingRateLimit && hotspotInterfaceName != null && requestedQuotaBytes != null &&
                                        (selectedPeriod != QuotaPeriod.CUSTOM || customDateRangeValid) &&
                                        (selectedAction != QuotaAction.THROTTLE || parsedQuotaThrottleMbps != null),
                                    interactionSource = interactionSource,
                                    modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(if (isApplyingRateLimit) loc("Saving…", "Kaydediliyor…", "正在保存…") else loc("Save quota", "Kotayı kaydet", "保存配额"), maxLines = 1, softWrap = false) }
                            },
                            menuContent = { state ->
                                DropdownMenuItem(
                                    text = { Text(loc("Save quota", "Kotayı kaydet", "保存配额")) },
                                    enabled = !isApplyingRateLimit && hotspotInterfaceName != null && requestedQuotaBytes != null &&
                                        (selectedPeriod != QuotaPeriod.CUSTOM || customDateRangeValid) &&
                                        (selectedAction != QuotaAction.THROTTLE || parsedQuotaThrottleMbps != null),
                                    onClick = {
                                        state.dismiss()
                                        requestedQuotaBytes?.let { bytes ->
                                            hotspotInterfaceName?.let { iface ->
                                                onSetQuota(
                                                    iface,
                                                    client.address,
                                                    client.mac,
                                                    bytes,
                                                    clientPreference,
                                                    selectedPeriod,
                                                    selectedAction,
                                                    if (selectedPeriod == QuotaPeriod.CUSTOM) customStartDate else null,
                                                    if (selectedPeriod == QuotaPeriod.CUSTOM) customEndDate else null,
                                                    parsedQuotaThrottleMbps ?: 1,
                                                )
                                            }
                                        }
                                    },
                                )
                            },
                        )
                        if (clientQuota != null) {
                            customItem(
                                buttonGroupContent = {
                                    val interactionSource = remember { MutableInteractionSource() }
                                    OutlinedButton(
                                        onClick = { isConfirmingPeriodReset = true },
                                        enabled = !isApplyingRateLimit && hotspotInterfaceName != null,
                                        interactionSource = interactionSource,
                                        modifier = Modifier.animateWidth(interactionSource),
                                        shapes = ButtonDefaults.shapes(),
                                    ) { Text(loc("Reset", "Sıfırla", "重置"), maxLines = 1, softWrap = false) }
                                },
                                menuContent = { state ->
                                    DropdownMenuItem(
                                        text = { Text(loc("Reset", "Sıfırla", "重置")) },
                                        enabled = !isApplyingRateLimit && hotspotInterfaceName != null,
                                        onClick = { state.dismiss(); isConfirmingPeriodReset = true },
                                    )
                                },
                            )
                            customItem(
                                buttonGroupContent = {
                                    val interactionSource = remember { MutableInteractionSource() }
                                    OutlinedButton(
                                        onClick = { isConfirmingQuotaRemove = true },
                                        enabled = !isApplyingRateLimit,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        interactionSource = interactionSource,
                                        modifier = Modifier.animateWidth(interactionSource),
                                        shapes = ButtonDefaults.shapes(),
                                    ) { Text(loc("Remove", "Kaldır", "移除"), maxLines = 1, softWrap = false) }
                                },
                                menuContent = { state ->
                                    DropdownMenuItem(
                                        text = { Text(loc("Remove", "Kaldır", "移除")) },
                                        enabled = !isApplyingRateLimit,
                                        onClick = { state.dismiss(); isConfirmingQuotaRemove = true },
                                    )
                                },
                            )
                        }
                    }
                }

                    }
                    ClientDetailTab.POLICIES -> {
                ClientSectionCard {
                    ClientScheduleSection(
                        client = client,
                        currentRules = clientPolicy?.rules ?: ClientRules(),
                        isPolicyAvailable = telemetry.policyStatesLoaded,
                        speedUnit = speedUnit,
                        inheritedGroup = memberGroup,
                        isApplying = isApplyingRateLimit,
                        enabled = hotspotInterfaceName != null,
                        onDirtyChange = { scheduleDirty = it },
                        onSave = { updatedRules -> onSaveClientRules(client, updatedRules, clientPreference) },
                    )
                }

                ClientSectionCard {
                    ClientGroupSection(
                        mac = mac,
                        networkState = networkState,
                        isApplying = isApplyingNetwork,
                        onSave = onSaveClientGroup,
                    )
                }

                ClientSectionCard {
                    ClientFirewallSection(
                        mac = mac,
                        networkState = networkState,
                        isApplying = isApplyingNetwork,
                        onToggleAllowlist = onSaveClientAllowlist,
                        onSaveFirewall = onSaveFirewall,
                        onRestoreFirewallRule = onRestoreFirewallRule,
                        onDirtyChange = { firewallDraftDirty = it },
                        onUndoFeedback = onUndoFeedback,
                    )
                }

                ClientSectionCard {
                    ClientDnsSection(
                        client = client,
                        currentOverride = networkState?.dns?.clientOverride(mac) ?: NetworkPolicyManager.DnsClientOverride(mac),
                        isPolicyAvailable = networkState != null,
                        inheritedGroup = memberGroup,
                        defaultDnsEnabled = networkState?.dns?.enabled == true,
                        defaultDnsServer = networkState?.dns?.server.orEmpty(),
                        isApplying = isApplyingNetwork,
                        onDirtyChange = { dnsDirty = it },
                        onSave = onSaveClientDns,
                    )
                }

                if (networkState?.dns?.filter?.enabled == true) {
                    ClientSectionCard {
                        ClientAdBlockSection(
                            mac = mac,
                            networkState = networkState,
                            isPolicyAvailable = true,
                            isApplying = isApplyingNetwork,
                            onDirtyChange = { adBlockDirty = it },
                            onSave = onSaveClientDnsFilter,
                            onFeedback = onFeedback,
                        )
                    }
                }

                ClientSectionCard {
                    ClientQosSection(
                        mac = mac,
                        currentPriority = networkState?.qos?.clientPriority(mac) ?: NetworkPolicyManager.QosPriority.NORMAL,
                        isPolicyAvailable = networkState != null,
                        inheritedGroup = memberGroup,
                        isApplying = isApplyingNetwork,
                        onDirtyChange = { qosDirty = it },
                        onSave = onSaveClientQos,
                    )
                }

                ClientSectionCard {
                    ClientVpnSection(
                        mac = mac,
                        currentAction = networkState?.vpn?.clientAction(mac) ?: NetworkPolicyManager.VpnClientAction.INHERIT,
                        isPolicyAvailable = networkState != null,
                        isApplying = isApplyingNetwork,
                        onDirtyChange = { vpnDirty = it },
                        onSave = onSaveClientVpn,
                    )
                }

                ClientSectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Icon(Icons.Outlined.Router, contentDescription = null, modifier = Modifier.padding(10.dp).size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(loc("Device TTL & Hop-Limit", "Cihaz TTL & Hop-Limit", "设备 TTL 与跳数限制"), style = MaterialTheme.typography.titleMediumEmphasized)
                            Text(
                                if (!currentTtlOverride.isDefault) loc("Custom rule active for this device", "Bu cihaza özel kural etkin", "此设备已启用自定义规则")
                                else if (ttlState?.ipv4Active == true || ttlState?.ipv6Active == true) loc("Using global hotspot TTL rule", "Genel hotspot TTL kuralı uygulanıyor", "正在使用全局热点 TTL 规则")
                                else loc("Managed by global setting (off)", "Genel ayar ile yönetiliyor (kapalı)", "由全局设置管理（已关闭）"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (!currentTtlOverride.isDefault) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                if (!currentTtlOverride.isDefault) loc("Custom", "Özel", "自定义") else loc("Global", "Genel", "全局"),
                                Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (!currentTtlOverride.isDefault) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text("IPv4 TTL (${ttlCaps?.ipv4Backend?.label ?: loc("Checking", "Kontrol ediliyor", "正在检查")})", style = MaterialTheme.typography.labelLarge)
                    ConnectedChoiceButtonGroup(
                        options = ClientTtlMode.entries,
                        selected = v4TtlMode,
                        label = { it.shortLabel },
                        enabled = { mode -> !isApplyingTtl && (mode == ClientTtlMode.INHERIT || ttlCaps?.ipv4Supported == true) },
                        onSelect = { v4TtlMode = it },
                    )
                    ExpressiveExpandable(visible = v4TtlMode == ClientTtlMode.CUSTOM, verticalSpacing = 8.dp) {
                        val v4Presets = listOf(64 to "64", 65 to "65 (+1)", 128 to "128")
                        ExpressivePresetChipRow(
                            options = v4Presets,
                            selected = v4Presets.firstOrNull { (preset, _) -> parsedClientV4Ttl == preset },
                            label = { it.second },
                            onSelect = { (preset, _) -> v4TtlText = preset.toString() },
                        )
                        OutlinedTextField(
                            value = v4TtlText,
                            onValueChange = { v4TtlText = it.filter(Char::isDigit).take(3) },
                            label = { Text(loc("Custom IPv4 TTL (1–255)", "Özel IPv4 TTL (1–255)", "自定义 IPv4 TTL（1–255）")) },
                            singleLine = true,
                            isError = parsedClientV4Ttl == null,
                            supportingText = if (parsedClientV4Ttl == null) {
                                { Text(loc("Enter a value between 1 and 255", "1 ile 255 arasında bir değer girin", "请输入 1 到 255 之间的值")) }
                            } else null,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Text("IPv6 Hop-Limit (${ttlCaps?.ipv6Backend?.label ?: loc("Checking", "Kontrol ediliyor", "正在检查")})", style = MaterialTheme.typography.labelLarge)
                    ConnectedChoiceButtonGroup(
                        options = ClientTtlMode.entries,
                        selected = v6HlMode,
                        label = { it.shortLabel },
                        enabled = { mode -> !isApplyingTtl && (mode == ClientTtlMode.INHERIT || ttlCaps?.ipv6Supported == true) },
                        onSelect = { v6HlMode = it },
                    )
                    ExpressiveExpandable(visible = v6HlMode == ClientTtlMode.CUSTOM, verticalSpacing = 8.dp) {
                        val v6Presets = listOf(64 to "64", 65 to "65 (+1)", 128 to "128")
                        ExpressivePresetChipRow(
                            options = v6Presets,
                            selected = v6Presets.firstOrNull { (preset, _) -> parsedClientV6Hl == preset },
                            label = { it.second },
                            onSelect = { (preset, _) -> v6HlText = preset.toString() },
                        )
                        OutlinedTextField(
                            value = v6HlText,
                            onValueChange = { v6HlText = it.filter(Char::isDigit).take(3) },
                            label = { Text(loc("Custom IPv6 Hop-Limit (1–255)", "Özel IPv6 Hop-Limit (1–255)", "自定义 IPv6 跳数限制（1–255）")) },
                            singleLine = true,
                            isError = parsedClientV6Hl == null,
                            supportingText = if (parsedClientV6Hl == null) {
                                { Text(loc("Enter a value between 1 and 255", "1 ile 255 arasında bir değer girin", "请输入 1 到 255 之间的值")) }
                            } else null,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    UnsavedChangesBanner(
                        visible = ttlDirty,
                        onDiscard = {
                            v4TtlMode = currentTtlOverride.ipv4Mode
                            v4TtlText = currentTtlOverride.ipv4Ttl.toString()
                            v6HlMode = currentTtlOverride.ipv6Mode
                            v6HlText = currentTtlOverride.ipv6HopLimit.toString()
                        },
                    )
                    ExpressiveButtonGroup {
                        customItem(
                            buttonGroupContent = {
                                val interactionSource = remember { MutableInteractionSource() }
                                FilledTonalButton(
                                    onClick = {
                                        onSaveClientTtl(
                                            ClientTtlOverride(
                                                macAddress = mac,
                                                ipv4Mode = v4TtlMode,
                                                ipv4Ttl = parsedClientV4Ttl ?: currentTtlOverride.ipv4Ttl,
                                                ipv6Mode = v6HlMode,
                                                ipv6HopLimit = parsedClientV6Hl ?: currentTtlOverride.ipv6HopLimit,
                                            ),
                                        )
                                    },
                                    enabled = !isApplyingTtl && hotspotInterfaceName != null &&
                                            (v4TtlMode != ClientTtlMode.CUSTOM || parsedClientV4Ttl != null) &&
                                            (v6HlMode != ClientTtlMode.CUSTOM || parsedClientV6Hl != null),
                                    interactionSource = interactionSource,
                                    modifier = Modifier.weight(1f).animateWidth(interactionSource),
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(if (isApplyingTtl) loc("Saving…", "Kaydediliyor…", "正在保存…") else loc("Save device TTL", "Cihaz TTL'ini kaydet", "保存设备 TTL"), maxLines = 1, softWrap = false) }
                            },
                            menuContent = { state ->
                                DropdownMenuItem(
                                    text = { Text(loc("Save device TTL", "Cihaz TTL'ini kaydet", "保存设备 TTL")) },
                                    enabled = !isApplyingTtl && hotspotInterfaceName != null &&
                                            (v4TtlMode != ClientTtlMode.CUSTOM || parsedClientV4Ttl != null) &&
                                            (v6HlMode != ClientTtlMode.CUSTOM || parsedClientV6Hl != null),
                                    onClick = {
                                        state.dismiss()
                                        onSaveClientTtl(
                                            ClientTtlOverride(
                                                macAddress = mac,
                                                ipv4Mode = v4TtlMode,
                                                ipv4Ttl = parsedClientV4Ttl ?: currentTtlOverride.ipv4Ttl,
                                                ipv6Mode = v6HlMode,
                                                ipv6HopLimit = parsedClientV6Hl ?: currentTtlOverride.ipv6HopLimit,
                                            ),
                                        )
                                    },
                                )
                            },
                        )
                        if (!currentTtlOverride.isDefault) {
                            customItem(
                                buttonGroupContent = {
                                    val interactionSource = remember { MutableInteractionSource() }
                                    OutlinedButton(
                                        onClick = {
                                            v4TtlMode = ClientTtlMode.INHERIT
                                            v6HlMode = ClientTtlMode.INHERIT
                                            onSaveClientTtl(ClientTtlOverride(mac))
                                        },
                                        enabled = !isApplyingTtl,
                                        interactionSource = interactionSource,
                                        modifier = Modifier.animateWidth(interactionSource),
                                        shapes = ButtonDefaults.shapes(),
                                    ) { Text(loc("Reset to global", "Genel'e dön", "重置为全局"), maxLines = 1, softWrap = false) }
                                },
                                menuContent = { state ->
                                    DropdownMenuItem(
                                        text = { Text(loc("Reset to global", "Genel'e dön", "重置为全局")) },
                                        enabled = !isApplyingTtl,
                                        onClick = {
                                            state.dismiss()
                                            v4TtlMode = ClientTtlMode.INHERIT
                                            v6HlMode = ClientTtlMode.INHERIT
                                            onSaveClientTtl(ClientTtlOverride(mac))
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
                    }
                    ClientDetailTab.CONNECTIONS -> {
                        if (wifiStation != null) {
                            Surface(
                                shape = MaterialTheme.shapes.largeIncreased,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(loc("Wi-Fi link", "Wi-Fi bağlantısı", "Wi-Fi 链路"), style = MaterialTheme.typography.labelLarge)
                                    wifiStation.signalDbm?.let { dbm ->
                                        Text(
                                            loc("Signal: ", "Sinyal: ", "信号：") + "$dbm dBm (${wifiStation.signalLabel()})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (wifiStation.txBitrateMbps != null || wifiStation.rxBitrateMbps != null) {
                                        val rateText = when {
                                            wifiStation.txBitrateMbps != null && wifiStation.rxBitrateMbps != null ->
                                                "TX ${wifiStation.txBitrateMbps} / RX ${wifiStation.rxBitrateMbps} Mbps"
                                            wifiStation.txBitrateMbps != null -> "TX ${wifiStation.txBitrateMbps} Mbps"
                                            else -> "RX ${wifiStation.rxBitrateMbps} Mbps"
                                        }
                                        Text(
                                            loc("Link speed: $rateText", "Link hızı: $rateText", "链路速率：$rateText"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    wifiStation.formatDuration()?.let { dur ->
                                        Text(
                                            loc("Connected duration: $dur", "Bağlı kalma süresi: $dur", "连接时长：$dur"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        FilledTonalButton(
                            onClick = { onWakeClient(client) },
                            modifier = Modifier.fillMaxWidth(),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(loc("Wake (Wake-on-LAN)", "Uyandır (Wake-on-LAN)", "唤醒（Wake-on-LAN）"))
                        }

                        ClientLiveConnectionsCard(
                            clientMac = mac,
                            clientLabel = client.displayName ?: client.address,
                            onLogAction = onLogAction,
                            onFeedback = onFeedback,
                        )
                    }
                        }
                    }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            }
        }
    }
    if (showDiscardConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirmDialog = false },
            title = { Text(loc("Discard unsaved changes?", "Kaydedilmemiş değişikliklerden vazgeçilsin mi?", "放弃未保存的更改？")) },
            text = {
                Text(
                    loc(
                        "You have unsaved edits for ${client.displayName ?: client.address}. Leave without saving?",
                        "${client.displayName ?: client.address} için kaydedilmemiş düzenlemeleriniz var. Kaydetmeden çıkılsın mı?",
                        "${client.displayName ?: client.address} 有未保存的修改。确定不保存直接离开吗？",
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirmDialog = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Keep editing", "Düzenlemeye devam et", "继续编辑"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardConfirmDialog = false
                        onBack()
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Discard", "Vazgeç", "放弃"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
    if (showCustomTimedBlockDialog) {
        CustomTimedBlockDialog(
            onConfirm = { untilEpoch ->
                showCustomTimedBlockDialog = false
                onSetTimedBlock(client, untilEpoch, clientPreference)
            },
            onDismiss = { showCustomTimedBlockDialog = false },
        )
    }
    if (showCustomL2KickDialog) {
        CustomTimedBlockDialog(
            title = loc("Custom Wi-Fi kick (L2)", "Özel Wi-Fi uzaklaştırma (L2)", "自定义 Wi-Fi 踢出（L2）"),
            confirmLabel = loc("Kick from Wi-Fi", "Wi-Fi'dan at", "从 Wi-Fi 踢出"),
            maxHours = 24,
            defaultMinutes = 10,
            onConfirm = { untilEpoch ->
                showCustomL2KickDialog = false
                val durationSec = (untilEpoch - System.currentTimeMillis() / 1000L).coerceIn(60L, 86400L).toInt()
                onKickClient(client, durationSec)
            },
            onDismiss = { showCustomL2KickDialog = false },
        )
    }
    if (isConfirmingPeriodReset && hotspotInterfaceName != null) {
        AlertDialog(
            onDismissRequest = { isConfirmingPeriodReset = false },
            title = { Text(loc("Reset period quota", "Dönem kotasını sıfırla", "重置周期配额")) },
            text = {
                Text(
                    loc(
                        "The current period quota counter for this device will be reset and any quota block lifted. Total device usage is preserved.",
                        "Bu cihazın mevcut dönem kota sayacı sıfırlanacak ve varsa kota engeli kaldırılacak. Toplam cihaz kullanımı korunur.",
                        "此设备的当前周期配额计数将被重置，任何配额阻止都将解除。设备总用量将保留。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isConfirmingPeriodReset = false
                        onResetQuotaPeriod(hotspotInterfaceName, client.address, client.mac, clientPreference)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Reset", "Sıfırla", "重置")) }
            },
            dismissButton = {
                TextButton(onClick = { isConfirmingPeriodReset = false }, shapes = ButtonDefaults.shapes()) { Text(loc("Cancel", "İptal", "取消")) }
            },
        )
    }
    if (isConfirmingQuotaRemove) {
        AlertDialog(
            onDismissRequest = { isConfirmingQuotaRemove = false },
            title = { Text(loc("Remove quota rule?", "Kota kuralı kaldırılsın mı?", "移除配额规则？")) },
            text = {
                Text(
                    loc(
                        "Deletes the traffic quota rule for ${client.displayName ?: client.address}. Speed limits and total usage counters are kept.",
                        "${client.displayName ?: client.address} cihazının trafik kotası kuralı silinecek. Hız sınırı ve toplam kullanım sayacı korunur.",
                        "将删除 ${client.displayName ?: client.address} 的流量配额规则。限速设置和总用量计数将保留。",
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { isConfirmingQuotaRemove = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        isConfirmingQuotaRemove = false
                        onRemoveQuota(client.mac, client.address, clientPreference)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Remove", "Kaldır", "移除"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
    pendingKickDurationSec?.let { (durLabel, durSec) ->
        AlertDialog(
            onDismissRequest = { pendingKickDurationSec = null },
            title = { Text(loc("Kick from Wi-Fi for $durLabel?", "Wi-Fi'dan $durLabel uzaklaştırılsın mı?", "从 Wi-Fi 踢出 $durLabel？")) },
            text = {
                Text(
                    loc(
                        "${client.displayName ?: client.address} will be disconnected from the hotspot and blocked from reconnecting until the timer expires or you cancel it.",
                        "${client.displayName ?: client.address} hotspot ağından düşürülecek ve süre dolana ya da siz kaldırana kadar yeniden bağlanamayacak.",
                        "${client.displayName ?: client.address} 将从热点断开，在计时结束或手动取消之前无法重连。",
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingKickDurationSec = null }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingKickDurationSec = null
                        onKickClient(client, durSec)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Kick", "Wi-Fi'dan at", "踢出"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
    pendingTimedBlockEpoch?.let { (durLabel, targetEpoch) ->
        AlertDialog(
            onDismissRequest = { pendingTimedBlockEpoch = null },
            title = { Text(loc("Block internet ($durLabel)?", "İnternet engellensin mi ($durLabel)?", "拦截互联网（$durLabel）？")) },
            text = {
                Text(
                    loc(
                        "Internet access for ${client.displayName ?: client.address} will be blocked until ${timeFormatter.format(java.util.Date(targetEpoch * 1000L))}.",
                        "${client.displayName ?: client.address} internet erişimi ${timeFormatter.format(java.util.Date(targetEpoch * 1000L))} saatine kadar kapatılacak.",
                        "${client.displayName ?: client.address} 的互联网访问将被拦截至 ${timeFormatter.format(java.util.Date(targetEpoch * 1000L))}。",
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingTimedBlockEpoch = null }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingTimedBlockEpoch = null
                        onSetTimedBlock(client, targetEpoch, clientPreference)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Block", "Engelle", "阻止"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
    if (selectingCustomStartDate) {
        DatePickerDialog(
            onDismissRequest = { selectingCustomStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        customStartDatePicker.selectedDateMillis?.let { customStartDate = it.toIsoDateString() }
                        selectingCustomStartDate = false
                    },
                 shapes = ButtonDefaults.shapes(),) { Text(loc("Select", "Seç", "选择")) }
            },
            dismissButton = {
                TextButton(onClick = { selectingCustomStartDate = false }, shapes = ButtonDefaults.shapes()) { Text(loc("Cancel", "İptal", "取消")) }
            },
        ) { DatePicker(state = customStartDatePicker) }
    }
    if (selectingCustomEndDate) {
        DatePickerDialog(
            onDismissRequest = { selectingCustomEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        customEndDatePicker.selectedDateMillis?.let { customEndDate = it.toIsoDateString() }
                        selectingCustomEndDate = false
                    },
                 shapes = ButtonDefaults.shapes(),) { Text(loc("Select", "Seç", "选择")) }
            },
            dismissButton = {
                TextButton(onClick = { selectingCustomEndDate = false }, shapes = ButtonDefaults.shapes()) { Text(loc("Cancel", "İptal", "取消")) }
            },
        ) { DatePicker(state = customEndDatePicker) }
    }
    if (isEditingDeviceName) {
        AlertDialog(
            onDismissRequest = { isEditingDeviceName = false },
            title = { Text(loc("Edit device name", "Cihaz adını düzenle", "编辑设备名称")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(loc("This name is saved locally and stays linked to this device.", "Bu ad yalnızca bu telefonda saklanır ve cihaza bağlı kalır.", "此名称保存在本地，并与此设备关联。"), style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = deviceNameDraft,
                        onValueChange = { deviceNameDraft = it.take(40) },
                        label = { Text(loc("Device name", "Cihaz adı", "设备名称")) },
                        supportingText = { Text(loc("Maximum 40 characters", "En fazla 40 karakter", "最多 40 个字符")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (client.customName != null) {
                        TextButton(
                            onClick = {
                                onSaveDeviceName(client.mac, null)
                                deviceNameDraft = client.name.orEmpty()
                                isEditingDeviceName = false
                            },
                         shapes = ButtonDefaults.shapes(),) { Text(loc("Revert to auto name", "Otomatik ada dön", "恢复为自动名称")) }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveDeviceName(client.mac, deviceNameDraft.trim())
                        isEditingDeviceName = false
                    },
                    enabled = deviceNameDraft.trim().isNotEmpty(),
                 shapes = ButtonDefaults.shapes(),) { Text(loc("Save", "Kaydet", "保存")) }
            },
            dismissButton = {
                TextButton(onClick = { isEditingDeviceName = false }, shapes = ButtonDefaults.shapes()) { Text(loc("Cancel", "İptal", "取消")) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ClientScheduleSection(
    client: HotspotClient,
    currentRules: ClientRules,
    isPolicyAvailable: Boolean = true,
    speedUnit: SpeedUnit,
    inheritedGroup: NetworkPolicyManager.DeviceGroup? = null,
    isApplying: Boolean,
    enabled: Boolean,
    onDirtyChange: (Boolean) -> Unit = {},
    onSave: (ClientRules) -> Unit,
) {
    val schedule = currentRules.schedule
    val savedDays = schedule.days.ifEmpty { "1234567" }
    val baselineSig = "${schedule.enabled}|${schedule.mode}|${schedule.startTime}|${schedule.endTime}|$savedDays|${schedule.throttleMbps}"
    var savedBaseline by rememberSaveable(client.mac) { mutableStateOf(baselineSig) }
    var schedEnabled by rememberSaveable(client.mac) { mutableStateOf(schedule.enabled) }
    var mode by rememberSaveable(client.mac) { mutableStateOf(schedule.mode) }
    var startText by rememberSaveable(client.mac) { mutableStateOf(schedule.startTime) }
    var endText by rememberSaveable(client.mac) { mutableStateOf(schedule.endTime) }
    var days by rememberSaveable(client.mac) { mutableStateOf(savedDays) }
    var lastSchedSpeedUnit by rememberSaveable(client.mac) { mutableStateOf(speedUnit) }
    var throttleText by rememberSaveable(client.mac) {
        mutableStateOf(formatSpeedLimitInput(schedule.throttleMbps, lastSchedSpeedUnit))
    }
    var hasSyncedBaseline by rememberSaveable(client.mac) { mutableStateOf(isPolicyAvailable) }
    if (isPolicyAvailable && (!hasSyncedBaseline || savedBaseline != baselineSig)) {
        val unchangedFromPlaceholder = schedEnabled == (savedBaseline.substringBefore('|').toBooleanStrictOrNull() ?: false)
        savedBaseline = baselineSig
        if (hasSyncedBaseline || unchangedFromPlaceholder) {
            schedEnabled = schedule.enabled
            mode = schedule.mode
            startText = schedule.startTime
            endText = schedule.endTime
            days = savedDays
            throttleText = formatSpeedLimitInput(schedule.throttleMbps, lastSchedSpeedUnit)
        }
        hasSyncedBaseline = true
    }
    LaunchedEffect(speedUnit) {
        if (lastSchedSpeedUnit != speedUnit) {
            val prev = lastSchedSpeedUnit
            lastSchedSpeedUnit = speedUnit
            parseSpeedLimitToMbps(throttleText, prev, 1, 1000)?.let {
                throttleText = formatSpeedLimitInput(it, speedUnit)
            }
        }
    }

    val parsedThrottle = parseSpeedLimitToMbps(throttleText, speedUnit, minMbps = 1, maxMbps = 1000)
    val speedKeyboardType = if (speedUnit == SpeedUnit.MBS) {
        androidx.compose.ui.text.input.KeyboardType.Decimal
    } else {
        androidx.compose.ui.text.input.KeyboardType.Number
    }
    var pickingStartClock by remember { mutableStateOf(false) }
    var pickingEndClock by remember { mutableStateOf(false) }
    val timeValid = ClientSchedule.isValidClock(startText) && ClientSchedule.isValidClock(endText) && startText.trim() != endText.trim()
    val isDirty = schedEnabled != schedule.enabled ||
        (schedEnabled && (
            mode != schedule.mode ||
                startText.trim() != schedule.startTime ||
                endText.trim() != schedule.endTime ||
                days != savedDays ||
                (mode == "throttle" && parsedThrottle != schedule.throttleMbps)
            ))
    LaunchedEffect(isDirty) { onDirtyChange(isDirty) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ExpressiveCheckboxRow(
            title = loc("Schedule", "Zaman planı", "计划"),
            subtitle = loc("Automatically block or throttle on specific hours and days. Overnight ranges are supported.", "Belirli saat ve günlerde otomatik engelleme veya hız düşürme. Gece yarısını aşan aralıklar desteklenir.", "在指定时间和日期自动阻止或限速。支持跨夜时段。"),
            checked = schedEnabled,
            onCheckedChange = { schedEnabled = it },
            enabled = enabled && !isApplying,
        )
        if (!schedEnabled && !schedule.enabled && inheritedGroup?.schedule?.enabled == true) {
            val gs = inheritedGroup.schedule
            Text(
                loc(
                    "Group inherited (${inheritedGroup.name}): ${gs.startTime}–${gs.endTime} (${if (gs.mode == "throttle") "${formatSpeedLimitInput(gs.throttleMbps, speedUnit)} ${speedUnit.label}" else "block"})",
                    "Grup mirası (${inheritedGroup.name}): ${gs.startTime}–${gs.endTime} (${if (gs.mode == "throttle") "${formatSpeedLimitInput(gs.throttleMbps, speedUnit)} ${speedUnit.label}" else "engel"})",
                    "继承自分组（${inheritedGroup.name}）：${gs.startTime}–${gs.endTime}（${if (gs.mode == "throttle") "${formatSpeedLimitInput(gs.throttleMbps, speedUnit)} ${speedUnit.label}" else "阻断"}）",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        ExpressiveExpandable(visible = schedEnabled) {
            ConnectedChoiceButtonGroup(
                options = listOf("block", "throttle"),
                selected = mode,
                label = { if (it == "block") loc("Cut internet", "İnterneti kes", "切断网络") else loc("Throttle speed", "Hızı düşür", "限制速率") },
                onSelect = { mode = it },
                enabled = { enabled && !isApplying },
            )
            ExpressiveExpandable(visible = mode == "throttle", verticalSpacing = 8.dp) {
                OutlinedTextField(
                    value = throttleText,
                    onValueChange = { value ->
                        throttleText = if (speedUnit == SpeedUnit.MBS) value.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                        else value.filter(Char::isDigit).take(4)
                    },
                    label = { Text(loc("Scheduled speed", "Planlı hız", "计划速率")) },
                    suffix = { Text(speedUnit.label) },
                    singleLine = true,
                    isError = throttleText.isNotBlank() && parsedThrottle == null,
                    keyboardOptions = KeyboardOptions(keyboardType = speedKeyboardType),
                    modifier = Modifier.fillMaxWidth(),
                )
                val schedThrottlePresets = listOf(1, 2, 5)
                ExpressivePresetChipRow(
                    options = schedThrottlePresets,
                    selected = schedThrottlePresets.firstOrNull { parsedThrottle == it },
                    label = { "${formatSpeedLimitInput(it, speedUnit)} ${speedUnit.label}" },
                    onSelect = { throttleText = formatSpeedLimitInput(it, speedUnit) },
                )
                parsedThrottle?.let { th ->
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = startText,
                    onValueChange = { startText = it.filter { ch -> ch.isDigit() || ch == ':' }.take(5) },
                    label = { Text(loc("Start (HH:MM)", "Başlangıç (SS:DD)", "开始（HH:MM）")) },
                    trailingIcon = {
                        IconButton(
                            onClick = { pickingStartClock = true },
                            enabled = enabled && !isApplying,
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(
                                Icons.Outlined.Schedule,
                                contentDescription = loc("Pick start time", "Başlangıç saati seç", "选择开始时间"),
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = endText,
                    onValueChange = { endText = it.filter { ch -> ch.isDigit() || ch == ':' }.take(5) },
                    label = { Text(loc("End (HH:MM)", "Bitiş (SS:DD)", "结束（HH:MM）")) },
                    trailingIcon = {
                        IconButton(
                            onClick = { pickingEndClock = true },
                            enabled = enabled && !isApplying,
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(
                                Icons.Outlined.Schedule,
                                contentDescription = loc("Pick end time", "Bitiş saati seç", "选择结束时间"),
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            val timePresets = listOf(
                Triple("23:00", "07:00", loc("Night 23:00–07:00", "Gece 23:00–07:00", "夜间 23:00–07:00")),
                Triple("09:00", "17:00", loc("Day 09:00–17:00", "Gündüz 09:00–17:00", "白天 09:00–17:00")),
            )
            ExpressivePresetChipRow(
                options = timePresets,
                selected = timePresets.firstOrNull { (s, e, _) -> startText == s && endText == e },
                label = { it.third },
                onSelect = { (s, e, _) ->
                    startText = s
                    endText = e
                },
                enabled = { enabled && !isApplying },
            )
            val dayEntries = listOf(
                '1' to loc("Mon", "Pzt", "周一"),
                '2' to loc("Tue", "Sal", "周二"),
                '3' to loc("Wed", "Çar", "周三"),
                '4' to loc("Thu", "Per", "周四"),
                '5' to loc("Fri", "Cum", "周五"),
                '6' to loc("Sat", "Cmt", "周六"),
                '7' to loc("Sun", "Paz", "周日"),
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                dayEntries.forEach { (code, dayLabel) ->
                    val selected = code in days
                    ExpressiveFilterChip(
                        selected = selected,
                        onClick = {
                            days = if (selected) days.filterNot { it == code } else (days + code).toSortedSet().joinToString("")
                        },
                        enabled = enabled && !isApplying,
                        label = dayLabel,
                    )
                }
            }
            val dayPresets = listOf("1234567" to loc("Every day", "Her gün", "每天"), "12345" to loc("Weekdays", "Hafta içi", "工作日"), "67" to loc("Weekends", "Hafta sonu", "周末"))
            ExpressivePresetChipRow(
                options = dayPresets,
                selected = dayPresets.firstOrNull { (code, _) -> days == code },
                label = { it.second },
                onSelect = { (code, _) -> days = code },
                enabled = { enabled && !isApplying },
            )
            if (!timeValid) {
                Text(loc("Enter valid and distinct HH:MM times.", "Geçerli ve birbirinden farklı SS:DD saatleri gir.", "请输入有效且不同的 HH:MM 时间。"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            } else if (days.isEmpty()) {
                Text(loc("Select at least one day.", "En az bir gün seç.", "请至少选择一天。"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        UnsavedChangesBanner(
            visible = isDirty,
            onDiscard = {
                schedEnabled = schedule.enabled
                mode = schedule.mode
                startText = schedule.startTime
                endText = schedule.endTime
                days = savedDays
                throttleText = formatSpeedLimitInput(schedule.throttleMbps, speedUnit)
            },
        )
        FilledTonalButton(
            onClick = {
                onSave(
                    currentRules.copy(
                        schedule = ClientSchedule(
                            enabled = schedEnabled,
                            mode = mode,
                            startTime = startText.trim(),
                            endTime = endText.trim(),
                            days = days,
                            throttleMbps = parsedThrottle ?: 1,
                        ),
                    ),
                )
            },
            enabled = enabled && !isApplying && (!schedEnabled || (timeValid && days.isNotEmpty() && (mode != "throttle" || parsedThrottle != null))),
            modifier = Modifier.fillMaxWidth(),
            shapes = ButtonDefaults.shapes(),
        ) {
            Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "正在保存…") else loc("Save schedule", "Zaman planını kaydet", "保存计划"))
        }
    }
    if (pickingStartClock) {
        ExpressiveTimePickerDialog(
            title = loc("Schedule start time", "Plan başlangıç saati", "计划开始时间"),
            initialTime = startText.ifBlank { "23:00" },
            onConfirm = { picked ->
                startText = picked
                pickingStartClock = false
            },
            onDismiss = { pickingStartClock = false },
        )
    }
    if (pickingEndClock) {
        ExpressiveTimePickerDialog(
            title = loc("Schedule end time", "Plan bitiş saati", "计划结束时间"),
            initialTime = endText.ifBlank { "07:00" },
            onConfirm = { picked ->
                endText = picked
                pickingEndClock = false
            },
            onDismiss = { pickingEndClock = false },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClientAdBlockSection(
    mac: String,
    networkState: NetworkPolicyManager.NetworkState?,
    isPolicyAvailable: Boolean = true,
    isApplying: Boolean,
    onDirtyChange: (Boolean) -> Unit = {},
    onSave: (String, NetworkPolicyManager.DnsClientFilterPolicy?) -> Unit,
    onFeedback: (String, Boolean) -> Unit,
) {
    val dns = networkState?.dns ?: NetworkPolicyManager.DnsPolicy()
    val currentPolicy = dns.filter.clientPolicies.firstOrNull { it.mac.equals(mac, ignoreCase = true) }
    val policySig = currentPolicy?.let {
        "${it.bypassAdBlock}|${it.forceAdBlock}|${it.forceSafeSearch}|${it.bypassSafeSearch}|${it.extraCategories.sorted().joinToString(",")}|${it.disabledCategories.sorted().joinToString(",")}"
    } ?: "default"
    val effDnsMode = dns.clients.firstOrNull { it.mac.equals(mac, ignoreCase = true) && it.mode != NetworkPolicyManager.DnsClientMode.INHERIT }?.mode
        ?: networkState?.groups.orEmpty().firstOrNull { it.dnsMode != NetworkPolicyManager.DnsClientMode.INHERIT && it.members.any { m -> m.equals(mac, ignoreCase = true) } }?.dnsMode
        ?: NetworkPolicyManager.DnsClientMode.INHERIT
    val forcedGroup = networkState?.groups.orEmpty().firstOrNull { it.forceSafeSearch && it.members.any { m -> m.equals(mac, ignoreCase = true) } }

    val savedExtraCsv = currentPolicy?.extraCategories?.map { it.lowercase().trim() }?.filter(String::isNotEmpty)?.sorted()?.joinToString(",").orEmpty()
    val savedDisabledCsv = currentPolicy?.disabledCategories?.map { it.lowercase().trim() }?.filter(String::isNotEmpty)?.sorted()?.joinToString(",").orEmpty()
    var savedBaseline by rememberSaveable(mac) { mutableStateOf(policySig) }
    var bypassAdBlock by rememberSaveable(mac) { mutableStateOf(currentPolicy?.bypassAdBlock == true) }
    var forceAdBlock by rememberSaveable(mac) { mutableStateOf(currentPolicy?.forceAdBlock == true) }
    var forceSafeSearch by rememberSaveable(mac) { mutableStateOf(currentPolicy?.forceSafeSearch == true) }
    var bypassSafeSearch by rememberSaveable(mac) { mutableStateOf(currentPolicy?.bypassSafeSearch == true) }
    var extraCatsCsv by rememberSaveable(mac) { mutableStateOf(savedExtraCsv) }
    var disabledCatsCsv by rememberSaveable(mac) { mutableStateOf(savedDisabledCsv) }
    var hasSyncedBaseline by rememberSaveable(mac) { mutableStateOf(isPolicyAvailable) }
    if (isPolicyAvailable && (!hasSyncedBaseline || savedBaseline != policySig)) {
        savedBaseline = policySig
        if (hasSyncedBaseline || (!bypassAdBlock && !forceAdBlock && !forceSafeSearch && !bypassSafeSearch && extraCatsCsv.isEmpty() && disabledCatsCsv.isEmpty())) {
            bypassAdBlock = currentPolicy?.bypassAdBlock == true
            forceAdBlock = currentPolicy?.forceAdBlock == true
            forceSafeSearch = currentPolicy?.forceSafeSearch == true
            bypassSafeSearch = currentPolicy?.bypassSafeSearch == true
            extraCatsCsv = savedExtraCsv
            disabledCatsCsv = savedDisabledCsv
        }
        hasSyncedBaseline = true
    }
    val extraCats = remember(extraCatsCsv) { extraCatsCsv.split(',').map(String::trim).filter(String::isNotEmpty).toSet() }
    val disabledCats = remember(disabledCatsCsv) { disabledCatsCsv.split(',').map(String::trim).filter(String::isNotEmpty).toSet() }

    val isDirty = effDnsMode == NetworkPolicyManager.DnsClientMode.INHERIT && (
        bypassAdBlock != (currentPolicy?.bypassAdBlock == true) ||
            forceAdBlock != (currentPolicy?.forceAdBlock == true) ||
            forceSafeSearch != (currentPolicy?.forceSafeSearch == true) ||
            bypassSafeSearch != (currentPolicy?.bypassSafeSearch == true) ||
            extraCatsCsv != savedExtraCsv ||
            disabledCatsCsv != savedDisabledCsv
        )
    LaunchedEffect(isDirty) { onDirtyChange(isDirty) }

    val statusText = remember(currentPolicy, effDnsMode) {
        if (effDnsMode != NetworkPolicyManager.DnsClientMode.INHERIT) {
            loc("Local AdBlock is bypassed by DNS mode", "Yerel AdBlock, DNS modu nedeniyle atlanıyor", "当前 DNS 模式已绕过本地 AdBlock")
        } else if (currentPolicy == null) {
            loc("Using global AdBlock & SafeSearch", "Genel AdBlock & SafeSearch uygulanıyor", "正在使用全局 AdBlock 与安全搜索")
        } else {
            buildList {
                if (currentPolicy.bypassAdBlock) add(loc("Bypass AdBlock", "AdBlock Muaf", "跳过 AdBlock"))
                if (currentPolicy.forceAdBlock) add(loc("Force AdBlock", "AdBlock Zorla", "强制 AdBlock"))
                if (currentPolicy.forceSafeSearch) add(loc("Force SafeSearch", "SafeSearch Zorla", "强制安全搜索"))
                if (currentPolicy.bypassSafeSearch) add(loc("Bypass SafeSearch", "SafeSearch Muaf", "跳过安全搜索"))
                summarizeCategoryOverrides(
                    currentPolicy.extraCategories.toSet(),
                    currentPolicy.disabledCategories.toSet(),
                    defaultLabel = "",
                ).takeIf { it.isNotEmpty() }?.let { add(it) }
            }.joinToString(" · ").ifBlank { loc("Using global AdBlock & SafeSearch", "Genel AdBlock & SafeSearch uygulanıyor", "正在使用全局 AdBlock 与安全搜索") }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(loc("AdBlock & SafeSearch", "AdBlock & SafeSearch", "AdBlock 与安全搜索"), style = MaterialTheme.typography.titleMediumEmphasized)
            Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (effDnsMode != NetworkPolicyManager.DnsClientMode.INHERIT) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainer,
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
            if (currentPolicy != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = { onSave(mac, null) },
                        enabled = !isApplying,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(
                            loc("Reset", "Sıfırla", "重置"),
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        } else {
            val choices = listOf(
                "default" to loc("Default", "Varsayılan", "默认"),
                "force" to loc("Force", "Zorla", "强制"),
                "bypass" to loc("Bypass", "Muaf", "跳过"),
            )
            val abSelected = when {
                forceAdBlock -> "force"
                bypassAdBlock -> "bypass"
                else -> "default"
            }
            Text("AdBlock", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ConnectedChoiceButtonGroup(
                options = choices.map { it.first },
                selected = abSelected,
                label = { k -> choices.first { it.first == k }.second },
                enabled = { !isApplying },
                onSelect = { next ->
                    when (next) {
                        "force" -> { forceAdBlock = true; bypassAdBlock = false }
                        "bypass" -> { forceAdBlock = false; bypassAdBlock = true }
                        else -> { forceAdBlock = false; bypassAdBlock = false }
                    }
                },
            )
            val ssSelected = when {
                forceSafeSearch -> "force"
                bypassSafeSearch -> "bypass"
                else -> "default"
            }
            Text("SafeSearch", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ConnectedChoiceButtonGroup(
                options = choices.map { it.first },
                selected = ssSelected,
                label = { k -> choices.first { it.first == k }.second },
                enabled = { !isApplying },
                onSelect = { next ->
                    when (next) {
                        "force" -> { forceSafeSearch = true; bypassSafeSearch = false }
                        "bypass" -> { forceSafeSearch = false; bypassSafeSearch = true }
                        else -> { forceSafeSearch = false; bypassSafeSearch = false }
                    }
                },
            )
            ExpressiveCategoryOverridesPicker(
                extraCategories = extraCats,
                disabledCategories = disabledCats,
                onChange = { ex, dis ->
                    extraCatsCsv = ex.map { it.lowercase().trim() }.filter(String::isNotEmpty).sorted().joinToString(",")
                    disabledCatsCsv = dis.map { it.lowercase().trim() }.filter(String::isNotEmpty).sorted().joinToString(",")
                },
                enabled = !isApplying,
            )
            UnsavedChangesBanner(
                visible = isDirty,
                onDiscard = {
                    bypassAdBlock = currentPolicy?.bypassAdBlock == true
                    forceAdBlock = currentPolicy?.forceAdBlock == true
                    forceSafeSearch = currentPolicy?.forceSafeSearch == true
                    bypassSafeSearch = currentPolicy?.bypassSafeSearch == true
                    extraCatsCsv = savedExtraCsv
                    disabledCatsCsv = savedDisabledCsv
                },
            )
            val standardCats = remember { setOf("ads", "malware", "adult", "social", "gambling") }
            val hasHiddenCats = currentPolicy != null &&
                (currentPolicy.extraCategories + currentPolicy.disabledCategories).any { it.lowercase() !in standardCats }
            val allDefault = !bypassAdBlock && !forceAdBlock && !forceSafeSearch && !bypassSafeSearch && extraCats.isEmpty() && disabledCats.isEmpty() && !hasHiddenCats
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (currentPolicy != null) Arrangement.SpaceBetween else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (currentPolicy != null) {
                    TextButton(
                        onClick = { onSave(mac, null) },
                        enabled = !isApplying,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(
                            loc("Reset", "Sıfırla", "重置"),
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                FilledTonalButton(
                    onClick = {
                        if (allDefault) {
                            onSave(mac, null)
                        } else if (bypassSafeSearch && forcedGroup != null) {
                            onFeedback(
                                loc(
                                    "Group ${forcedGroup.name} enforces SafeSearch; remove Bypass SafeSearch.",
                                    "${forcedGroup.name} grubu SafeSearch zorunlu kılıyor; SafeSearch Muaf seçilemez.",
                                    "分组 ${forcedGroup.name} 强制启用安全搜索，不能选择跳过安全搜索。",
                                ),
                                true,
                            )
                        } else {
                            val entry = NetworkPolicyManager.buildDnsClientFilterPolicy(
                                mac = mac,
                                bypassAdBlock = bypassAdBlock,
                                forceAdBlock = forceAdBlock,
                                forceSafeSearch = forceSafeSearch,
                                bypassSafeSearch = bypassSafeSearch,
                                selectedExtraCategories = extraCats,
                                existingPolicy = currentPolicy,
                                selectedDisabledCategories = disabledCats,
                            )
                            onSave(mac, entry)
                        }
                    },
                    enabled = !isApplying && (currentPolicy != null || !allDefault),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Save", "Kaydet", "保存"), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClientDnsSection(
    client: HotspotClient,
    currentOverride: NetworkPolicyManager.DnsClientOverride,
    isPolicyAvailable: Boolean = true,
    inheritedGroup: NetworkPolicyManager.DeviceGroup? = null,
    defaultDnsEnabled: Boolean,
    defaultDnsServer: String,
    isApplying: Boolean,
    onDirtyChange: (Boolean) -> Unit = {},
    onSave: (NetworkPolicyManager.DnsClientOverride) -> Unit,
) {
    val mac = client.mac.lowercase()
    val savedServer = currentOverride.server.trim()
    val baselineSig = "${currentOverride.mode.name}|$savedServer"
    var savedBaseline by rememberSaveable(mac) { mutableStateOf(baselineSig) }
    var mode by rememberSaveable(mac) { mutableStateOf(currentOverride.mode) }
    var serverText by rememberSaveable(mac) { mutableStateOf(savedServer) }
    var hasSyncedBaseline by rememberSaveable(mac) { mutableStateOf(isPolicyAvailable) }
    if (isPolicyAvailable && (!hasSyncedBaseline || savedBaseline != baselineSig)) {
        savedBaseline = baselineSig
        if (hasSyncedBaseline || (mode == NetworkPolicyManager.DnsClientMode.INHERIT && serverText.isBlank())) {
            mode = currentOverride.mode
            serverText = savedServer
        }
        hasSyncedBaseline = true
    }
    val validServer = NetworkPolicyManager.isValidDnsIpv4(serverText)
    val isDirty = mode != currentOverride.mode ||
        (mode == NetworkPolicyManager.DnsClientMode.CUSTOM && serverText.trim() != currentOverride.server.trim())
    LaunchedEffect(isDirty) { onDirtyChange(isDirty) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(loc("Device DNS policy", "Cihaz DNS politikası", "设备 DNS 策略"), style = MaterialTheme.typography.titleMediumEmphasized)
                Text(
                    when {
                        mode == NetworkPolicyManager.DnsClientMode.CUSTOM -> loc("Using custom IPv4 DNS for this device", "Bu cihaz için özel IPv4 DNS kullanılıyor", "此设备正在使用自定义 IPv4 DNS")
                        mode == NetworkPolicyManager.DnsClientMode.BYPASS -> loc("Bypassing global DNS redirect and guard", "Genel DNS yönlendirmesinden ve korumasından muaf", "此设备直接使用自己的 DNS，不受全局 DNS 重定向与保护规则限制")
                        inheritedGroup != null && inheritedGroup.dnsMode != NetworkPolicyManager.DnsClientMode.INHERIT -> loc(
                            "Group inherited (${inheritedGroup.name}): ${if (inheritedGroup.dnsMode == NetworkPolicyManager.DnsClientMode.CUSTOM) "DNS ${inheritedGroup.dnsServer}" else "DNS Bypass"}",
                            "Grup mirası (${inheritedGroup.name}): ${if (inheritedGroup.dnsMode == NetworkPolicyManager.DnsClientMode.CUSTOM) "DNS ${inheritedGroup.dnsServer}" else "DNS Muaf"}",
                            "继承自分组（${inheritedGroup.name}）：${if (inheritedGroup.dnsMode == NetworkPolicyManager.DnsClientMode.CUSTOM) "DNS ${inheritedGroup.dnsServer}" else "DNS 直连"}",
                        )
                        defaultDnsEnabled && defaultDnsServer.isNotBlank() -> loc("Using global DNS ($defaultDnsServer)", "Genel DNS ($defaultDnsServer) uygulanıyor", "正在使用全局 DNS（$defaultDnsServer）")
                        else -> loc("Using default hotspot DNS", "Varsayılan hotspot DNS'i kullanılıyor", "正在使用默认热点 DNS")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (mode == NetworkPolicyManager.DnsClientMode.INHERIT && inheritedGroup != null && inheritedGroup.dnsMode != NetworkPolicyManager.DnsClientMode.INHERIT) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        ConnectedChoiceButtonGroup(
            options = NetworkPolicyManager.DnsClientMode.entries,
            selected = mode,
            label = { it.shortLabel },
            enabled = { !isApplying },
            onSelect = { mode = it },
        )
        ExpressiveExpandable(visible = mode == NetworkPolicyManager.DnsClientMode.CUSTOM) {
            OutlinedTextField(
                value = serverText,
                onValueChange = { serverText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(15) },
                label = { Text(loc("Custom IPv4 DNS server", "Özel IPv4 DNS sunucusu", "自定义 IPv4 DNS 服务器")) },
                placeholder = { Text("1.1.1.1") },
                singleLine = true,
                isError = serverText.isNotBlank() && !validServer,
                modifier = Modifier.fillMaxWidth(),
            )
            val dnsPresets = listOf(
                "1.1.1.3" to loc("Family", "Aile", "家庭"),
                "94.140.14.14" to "AdGuard",
                "1.1.1.1" to "Cloudflare",
            )
            ExpressivePresetChipRow(
                options = dnsPresets,
                selected = dnsPresets.firstOrNull { (ip, _) -> serverText.trim() == ip },
                label = { (ip, label) -> "$label ($ip)" },
                onSelect = { (ip, _) -> serverText = ip },
                enabled = { !isApplying },
            )
        }
        UnsavedChangesBanner(
            visible = isDirty,
            onDiscard = {
                mode = currentOverride.mode
                serverText = savedServer
            },
        )
        FilledTonalButton(
            onClick = {
                onSave(
                    NetworkPolicyManager.DnsClientOverride(
                        mac = mac,
                        mode = mode,
                        server = if (mode == NetworkPolicyManager.DnsClientMode.CUSTOM) serverText.trim() else "",
                    ),
                )
            },
            enabled = !isApplying && (mode != NetworkPolicyManager.DnsClientMode.CUSTOM || validServer),
            modifier = Modifier.fillMaxWidth(),
            shapes = ButtonDefaults.shapes(),
        ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "正在保存…") else loc("Save device DNS", "Cihaz DNS'ini kaydet", "保存设备 DNS")) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClientQosSection(
    mac: String,
    currentPriority: NetworkPolicyManager.QosPriority,
    isPolicyAvailable: Boolean = true,
    inheritedGroup: NetworkPolicyManager.DeviceGroup? = null,
    isApplying: Boolean,
    onDirtyChange: (Boolean) -> Unit = {},
    onSave: (String, NetworkPolicyManager.QosPriority) -> Unit,
) {
    var savedBaseline by rememberSaveable(mac) { mutableStateOf(currentPriority) }
    var priority by rememberSaveable(mac) { mutableStateOf(currentPriority) }
    var hasSyncedBaseline by rememberSaveable(mac) { mutableStateOf(isPolicyAvailable) }
    if (isPolicyAvailable && (!hasSyncedBaseline || savedBaseline != currentPriority)) {
        savedBaseline = currentPriority
        if (hasSyncedBaseline || priority == NetworkPolicyManager.QosPriority.NORMAL) {
            priority = currentPriority
        }
        hasSyncedBaseline = true
    }
    val isDirty = priority != currentPriority
    LaunchedEffect(isDirty) { onDirtyChange(isDirty) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(loc("Device priority (QoS)", "Cihaz önceliği (QoS)", "设备优先级（QoS）"), style = MaterialTheme.typography.titleMediumEmphasized)
        Text(
            loc("Assigns traffic priority for this device; takes precedence over the global profile.", "Bu cihaza özel trafik önceliği atar; genel profil kurallarından önce uygulanır.", "为此设备分配流量优先级；优先于全局配置。"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (currentPriority == NetworkPolicyManager.QosPriority.NORMAL && priority == NetworkPolicyManager.QosPriority.NORMAL && inheritedGroup != null && inheritedGroup.qosPriority != NetworkPolicyManager.QosPriority.NORMAL) {
            Text(
                loc(
                    "Group inherited (${inheritedGroup.name}): QoS ${inheritedGroup.qosPriority.label}",
                    "Grup mirası (${inheritedGroup.name}): QoS ${inheritedGroup.qosPriority.label}",
                    "继承自分组（${inheritedGroup.name}）：QoS ${inheritedGroup.qosPriority.label}",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        ConnectedChoiceButtonGroup(
            options = NetworkPolicyManager.QosPriority.entries,
            selected = priority,
            label = { it.label },
            enabled = { !isApplying },
            onSelect = { priority = it },
        )
        UnsavedChangesBanner(
            visible = isDirty,
            onDiscard = { priority = currentPriority },
        )
        FilledTonalButton(
            onClick = { onSave(mac, priority) },
            enabled = !isApplying,
            modifier = Modifier.fillMaxWidth(),
            shapes = ButtonDefaults.shapes(),
        ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "正在保存…") else loc("Save device priority", "Cihaz önceliğini kaydet", "保存设备优先级")) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClientVpnSection(
    mac: String,
    currentAction: NetworkPolicyManager.VpnClientAction,
    isPolicyAvailable: Boolean = true,
    isApplying: Boolean,
    onDirtyChange: (Boolean) -> Unit = {},
    onSave: (String, NetworkPolicyManager.VpnClientAction) -> Unit,
) {
    var savedBaseline by rememberSaveable(mac) { mutableStateOf(currentAction) }
    var action by rememberSaveable(mac) { mutableStateOf(currentAction) }
    var hasSyncedBaseline by rememberSaveable(mac) { mutableStateOf(isPolicyAvailable) }
    if (isPolicyAvailable && (!hasSyncedBaseline || savedBaseline != currentAction)) {
        savedBaseline = currentAction
        if (hasSyncedBaseline || action == NetworkPolicyManager.VpnClientAction.INHERIT) {
            action = currentAction
        }
        hasSyncedBaseline = true
    }
    val isDirty = action != currentAction
    LaunchedEffect(isDirty) { onDirtyChange(isDirty) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(loc("Device VPN policy", "Cihaz VPN politikası", "设备 VPN 策略"), style = MaterialTheme.typography.titleMediumEmphasized)
        Text(
            loc("Sets a split-tunnel rule for this device (bypass or force VPN regardless of global mode).", "Bu cihaz için split-tunnel kuralı belirler (genel moda göre muafiyet veya zorunlu VPN).", "为此设备设置拆分隧道规则（无论全局模式如何，可绕过或强制使用 VPN）。"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ConnectedChoiceButtonGroup(
            options = NetworkPolicyManager.VpnClientAction.entries,
            selected = action,
            label = { it.shortLabel },
            enabled = { !isApplying },
            onSelect = { action = it },
        )
        UnsavedChangesBanner(
            visible = isDirty,
            onDiscard = { action = currentAction },
        )
        FilledTonalButton(
            onClick = { onSave(mac, action) },
            enabled = !isApplying,
            modifier = Modifier.fillMaxWidth(),
            shapes = ButtonDefaults.shapes(),
        ) { Text(if (isApplying) loc("Saving…", "Kaydediliyor…", "正在保存…") else loc("Save device VPN setting", "Cihaz VPN ayarını kaydet", "保存设备 VPN 设置")) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClientGroupSection(
    mac: String,
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onSave: (String, String?) -> Unit,
) {
    val groups = networkState?.groups.orEmpty()
    val currentGroupId = networkState?.groupForMac(mac)?.id
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(loc("Device group", "Cihaz grubu", "设备分组"), style = MaterialTheme.typography.titleMediumEmphasized)
            if (groups.isNotEmpty()) {
                Text(
                    loc("Selection applies immediately. Per-device overrides take precedence.", "Seçim anında uygulanır. Bireysel cihaz ayarları grup ayarlarından önceliklidir.", "选择后立即生效。单设备规则优先于分组设置。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (groups.isEmpty()) {
            Text(
                loc("No groups defined yet. Create groups like Kids, Guests, or Work under System → Device groups.", "Henüz grup tanımlanmadı. Sistem → Cihaz grupları bölümünden Çocuklar, Misafirler veya İş gibi gruplar oluşturabilirsin.", "尚未定义分组。可在“系统 → 设备分组”中创建“儿童”、“访客”或“工作”等分组。"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val groupOptions: List<NetworkPolicyManager.DeviceGroup?> = listOf(null) + groups
            ExpressiveDropdownSelector(
                options = groupOptions,
                selected = groups.firstOrNull { it.id == currentGroupId },
                label = { it?.name ?: loc("No group", "Grup yok", "无分组") },
                labelText = loc("Assigned group", "Atanan grup", "所属分组"),
                enabled = !isApplying,
                onSelect = { onSave(mac, it?.id) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClientFirewallSection(
    mac: String,
    networkState: NetworkPolicyManager.NetworkState?,
    isApplying: Boolean,
    onToggleAllowlist: (String, Boolean) -> Unit,
    onSaveFirewall: (NetworkPolicyManager.FirewallPolicy) -> Unit,
    onRestoreFirewallRule: ((NetworkPolicyManager.FirewallRule, Int, Int) -> Unit)? = null,
    onDirtyChange: (Boolean) -> Unit = {},
    onUndoFeedback: (String, () -> Unit) -> Unit = { _, _ -> },
) {
    val fw = networkState?.firewall ?: NetworkPolicyManager.FirewallPolicy()
    val latestFw by rememberUpdatedState(fw)
    val latestOnSaveFirewall by rememberUpdatedState(onSaveFirewall)
    val latestOnRestoreFirewallRule by rememberUpdatedState(onRestoreFirewallRule)
    fun deleteRuleAt(idx: Int) {
        val prevRules = fw.rules
        if (idx !in prevRules.indices) return
        val deletedRule = prevRules[idx]
        val prevOccurrences = prevRules.count { it == deletedRule }
        onSaveFirewall(fw.copy(rules = prevRules.toMutableList().also { it.removeAt(idx) }))
        onUndoFeedback(loc("Firewall rule removed.", "Güvenlik duvarı kuralı silindi.", "防火墙规则已删除。")) {
            val restore = latestOnRestoreFirewallRule
            if (restore != null) {
                restore(deletedRule, idx, prevOccurrences)
            } else {
                latestOnSaveFirewall(
                    NetworkPolicyManager.mergeRestoredFirewallRule(latestFw, deletedRule, idx, prevOccurrences),
                )
            }
        }
    }
    val inAllowlist = fw.allowlistClients.any { it.equals(mac, ignoreCase = true) }
    val clientRules = fw.rules.withIndex().filter { it.value.mac.equals(mac, ignoreCase = true) }
    val matchingAcceptRulesCount = fw.rules.count {
        it.enabled && it.action == NetworkPolicyManager.FirewallAction.ACCEPT &&
            (it.mac.isBlank() || it.mac.equals(mac, ignoreCase = true))
    }
    var confirmEmptyAllowlist by remember { mutableStateOf(false) }
    var pendingDeleteLastAccept by remember {
        mutableStateOf<Triple<Int, NetworkPolicyManager.FirewallRule, List<NetworkPolicyManager.FirewallRule>>?>(null)
    }
    var showAdd by rememberSaveable(mac) { mutableStateOf(false) }
    var action by rememberSaveable(mac) { mutableStateOf(NetworkPolicyManager.FirewallAction.DROP) }
    var proto by rememberSaveable(mac) { mutableStateOf(NetworkPolicyManager.FirewallProtocol.TCP) }
    var dest by rememberSaveable(mac) { mutableStateOf("") }
    var port by rememberSaveable(mac) { mutableStateOf("") }
    val portAllowed = proto == NetworkPolicyManager.FirewallProtocol.TCP ||
        proto == NetworkPolicyManager.FirewallProtocol.UDP ||
        proto == NetworkPolicyManager.FirewallProtocol.BOTH
    val destValid = dest.isBlank() || NetworkPolicyManager.isValidFirewallDest(dest)
    val portValid = port.isBlank() || (portAllowed && NetworkPolicyManager.isValidFirewallPortSpec(port))
    val hasDraftRule = dest.isNotBlank() ||
        port.isNotBlank() ||
        action != NetworkPolicyManager.FirewallAction.DROP ||
        proto != NetworkPolicyManager.FirewallProtocol.TCP
    LaunchedEffect(hasDraftRule) { onDirtyChange(hasDraftRule) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(loc("Device firewall", "Cihaz güvenlik duvarı", "设备防火墙"), style = MaterialTheme.typography.titleMediumEmphasized)
                Text(
                    loc("When allowlist mode is enabled, this device can only reach DNS (53) and the Allow rules below.", "Allowlist modu açılırsa bu cihaz yalnızca DNS (53) ve aşağıdaki \"İzin ver\" kurallarına çıkabilir.", "启用白名单模式后，此设备只能访问 DNS（53）以及下方的“允许”规则。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExpressiveSwitch(
                checked = inAllowlist,
                onCheckedChange = { want ->
                    if (want && matchingAcceptRulesCount == 0) {
                        confirmEmptyAllowlist = true
                    } else {
                        onToggleAllowlist(mac, want)
                    }
                },
                enabled = !isApplying,
            )
        }
        if (clientRules.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                clientRules.forEachIndexed { listIdx, (idx, r) ->
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(index = listIdx, count = clientRules.size),
                        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        trailingContent = {
                            IconButton(
                                onClick = {
                                    val isLastAccept = inAllowlist &&
                                        r.enabled &&
                                        r.action == NetworkPolicyManager.FirewallAction.ACCEPT &&
                                        matchingAcceptRulesCount <= 1
                                    if (isLastAccept) {
                                        pendingDeleteLastAccept = Triple(idx, r, fw.rules)
                                    } else {
                                        deleteRuleAt(idx)
                                    }
                                },
                                enabled = !isApplying,
                                shapes = IconButtonDefaults.shapes(),
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = loc("Delete rule", "Kuralı sil", "删除规则"),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        },
                    ) {
                        Text(
                            "${r.action.label}: ${r.dest.ifBlank { loc("any IP", "herhangi IP", "任意 IP") }} · ${r.protocol.label}${if (r.port.isNotBlank()) ":${r.port}" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (r.action == NetworkPolicyManager.FirewallAction.ACCEPT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
        TextButton(onClick = { showAdd = !showAdd }, enabled = !isApplying, shapes = ButtonDefaults.shapes()) {
            Text(if (showAdd) loc("Hide rule form", "Kural formunu gizle", "隐藏规则表单") else loc("+ Add rule for this device", "+ Bu cihaza kural ekle", "+ 为此设备添加规则"))
        }
        ExpressiveExpandable(visible = showAdd, verticalSpacing = 0.dp) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ConnectedChoiceButtonGroup(
                    options = NetworkPolicyManager.FirewallAction.entries,
                    selected = action,
                    label = { it.label },
                    enabled = { !isApplying },
                    onSelect = { action = it },
                )
                ConnectedChoiceButtonGroup(
                    options = listOf(
                        NetworkPolicyManager.FirewallProtocol.TCP,
                        NetworkPolicyManager.FirewallProtocol.UDP,
                        NetworkPolicyManager.FirewallProtocol.BOTH,
                        NetworkPolicyManager.FirewallProtocol.ANY,
                    ),
                    selected = proto,
                    label = { it.label },
                    onSelect = { p ->
                        proto = p
                        if (p == NetworkPolicyManager.FirewallProtocol.ANY) port = ""
                    },
                    scrollable = true,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dest,
                        onValueChange = { dest = it.trim().take(45) },
                        label = { Text(loc("Target IP / CIDR", "Hedef IP / CIDR", "目标 IP / CIDR")) },
                        singleLine = true,
                        isError = !destValid,
                        modifier = Modifier.weight(1.3f),
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.replace('-', ':').filter { ch -> ch.isDigit() || ch == ':' }.take(11) },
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
                        val rule = NetworkPolicyManager.FirewallRule(
                            enabled = true,
                            name = "",
                            mac = mac.lowercase(),
                            action = action,
                            protocol = proto,
                            dest = dest.trim(),
                            port = if (portAllowed) port.trim() else "",
                        )
                        onSaveFirewall(fw.copy(rules = fw.rules + rule))
                        action = NetworkPolicyManager.FirewallAction.DROP
                        proto = NetworkPolicyManager.FirewallProtocol.TCP
                        dest = ""
                        port = ""
                        showAdd = false
                    },
                    enabled = !isApplying && destValid && portValid,
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(loc("Save rule", "Kuralı kaydet", "保存规则")) }
            }
        }
    }
    if (confirmEmptyAllowlist) {
        AlertDialog(
            onDismissRequest = { confirmEmptyAllowlist = false },
            title = { Text(loc("Enable Allowlist with 0 Allow rules?", "İzin kuralı olmadan Allowlist açılsın mı?", "没有允许规则，确定启用白名单吗？")) },
            text = {
                Text(
                    loc(
                        "There are currently 0 active Allow rules for this device. Enabling Allowlist mode will drop all internet traffic (except DNS) until you add an Allow rule.",
                        "Bu cihaz için aktif hiçbir \"İzin ver\" kuralı yok. Allowlist açıldığında izin kuralı ekleyene kadar DNS dışındaki tüm internet trafiği kesilecektir.",
                        "当前没有适用于此设备的活动“允许”规则。启用白名单后，除 DNS 外的所有互联网流量都将被阻断。",
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmEmptyAllowlist = false }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmEmptyAllowlist = false
                        onToggleAllowlist(mac, true)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Enable Allowlist", "Allowlist Aç", "启用白名单"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
    pendingDeleteLastAccept?.let { (idx, targetRule, rulesSnapshot) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteLastAccept = null },
            title = { Text(loc("Delete last Allow rule?", "Son izin kuralı silinsin mi?", "删除最后一条允许规则？")) },
            text = {
                Text(
                    loc(
                        "This device is in Allowlist mode. Deleting its last active Allow rule will block all non-DNS internet traffic for this device.",
                        "Bu cihaz Allowlist modunda. Son aktif \"İzin ver\" kuralını silmek cihazın DNS dışındaki tüm internet çıkışını kesecektir.",
                        "此设备处于白名单模式。删除最后一条允许规则将阻断该设备除 DNS 外的所有互联网访问。",
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteLastAccept = null }, shapes = ButtonDefaults.shapes()) {
                    Text(loc("Cancel", "Vazgeç", "取消"))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteLastAccept = null
                        if (fw.rules == rulesSnapshot && fw.rules.getOrNull(idx) == targetRule) {
                            deleteRuleAt(idx)
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(loc("Delete", "Sil", "删除"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}

private enum class CustomTimedBlockMode {
    DURATION,
    CLOCK;

    val label: String
        get() = when (this) {
            DURATION -> loc("Duration", "Süre", "时长")
            CLOCK -> loc("Pick time", "Saat seç", "选择时间")
        }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CustomTimedBlockDialog(
    title: String = loc("Custom timed block", "Özel süreli engel", "自定义限时阻止"),
    confirmLabel: String = loc("Block", "Engelle", "阻止"),
    maxHours: Int = 168,
    defaultMinutes: Int = 45,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val is24Hour = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
    var mode by remember { mutableStateOf(CustomTimedBlockMode.DURATION) }
    var clockInputMode by remember { mutableStateOf(screenHeightDp < 580) }
    var hoursText by remember { mutableStateOf("0") }
    var minutesText by remember { mutableStateOf(defaultMinutes.coerceIn(1, 59).toString()) }
    val defaultClock = remember {
        java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.HOUR_OF_DAY, 1)
        }
    }
    val timePickerState = rememberTimePickerState(
        initialHour = defaultClock.get(java.util.Calendar.HOUR_OF_DAY),
        initialMinute = defaultClock.get(java.util.Calendar.MINUTE),
        is24Hour = is24Hour,
    )

    val hours = hoursText.toIntOrNull()?.coerceIn(0, maxHours) ?: 0
    val minutes = minutesText.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val totalMinutes = hours * 60 + minutes
    val durationValid = hoursText.isNotEmpty() && minutesText.isNotEmpty() &&
        hoursText.toIntOrNull() in 0..maxHours &&
        minutesText.toIntOrNull() in 0..59 &&
        totalMinutes in 1..(maxHours * 60)

    val nowCal = java.util.Calendar.getInstance()
    val targetEpochSec: Long? = when (mode) {
        CustomTimedBlockMode.DURATION -> if (durationValid) {
            (nowCal.timeInMillis / 1000L) + totalMinutes * 60L
        } else null
        CustomTimedBlockMode.CLOCK -> {
            val targetCal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, timePickerState.hour)
                set(java.util.Calendar.MINUTE, timePickerState.minute)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
                if (timeInMillis <= nowCal.timeInMillis) {
                    add(java.util.Calendar.DAY_OF_YEAR, 1)
                }
            }
            targetCal.timeInMillis / 1000L
        }
    }

    val previewText = targetEpochSec?.let { epoch ->
        val targetDate = java.util.Date(epoch * 1000L)
        val targetCal = java.util.Calendar.getInstance().apply { time = targetDate }
        val hhmm = java.text.SimpleDateFormat("HH:mm", AppLocale.locale()).format(targetDate)
        val sameDay = targetCal.get(java.util.Calendar.YEAR) == nowCal.get(java.util.Calendar.YEAR) &&
            targetCal.get(java.util.Calendar.DAY_OF_YEAR) == nowCal.get(java.util.Calendar.DAY_OF_YEAR)
        val tomorrowCal = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, 1) }
        val isTomorrow = targetCal.get(java.util.Calendar.YEAR) == tomorrowCal.get(java.util.Calendar.YEAR) &&
            targetCal.get(java.util.Calendar.DAY_OF_YEAR) == tomorrowCal.get(java.util.Calendar.DAY_OF_YEAR)
        when {
            sameDay -> loc("Ends: Today $hhmm", "Bitiş: Bugün $hhmm", "结束：今天 $hhmm")
            isTomorrow -> loc("Ends: Tomorrow $hhmm", "Bitiş: Yarın $hhmm", "结束：明天 $hhmm")
            else -> loc("Ends: ", "Bitiş: ", "结束：") + java.text.SimpleDateFormat("dd.MM HH:mm", AppLocale.locale()).format(targetDate)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(title, modifier = Modifier.weight(1f))
                if (mode == CustomTimedBlockMode.CLOCK) {
                    IconButton(
                        onClick = { clockInputMode = !clockInputMode },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(
                            imageVector = if (clockInputMode) Icons.Outlined.Schedule else Icons.Outlined.Keyboard,
                            contentDescription = if (clockInputMode) {
                                loc("Switch to clock dial", "Saat kadranına geç", "切换到时钟表盘")
                            } else {
                                loc("Switch to keyboard input", "Klavye girişine geç", "切换到键盘输入")
                            },
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ConnectedChoiceButtonGroup(
                    options = CustomTimedBlockMode.entries,
                    selected = mode,
                    label = { it.label },
                    onSelect = { mode = it },
                )
                when (mode) {
                    CustomTimedBlockMode.DURATION -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = hoursText,
                                onValueChange = { hoursText = it.filter(Char::isDigit).take(3) },
                                label = { Text(loc("Hours", "Saat", "小时")) },
                                singleLine = true,
                                isError = hoursText.isNotEmpty() && hoursText.toIntOrNull() !in 0..maxHours,
                                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = minutesText,
                                onValueChange = { minutesText = it.filter(Char::isDigit).take(2) },
                                label = { Text(loc("Minutes", "Dakika", "分钟")) },
                                singleLine = true,
                                isError = minutesText.isNotEmpty() && minutesText.toIntOrNull() !in 0..59,
                                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (!durationValid) {
                            val rangeText = if (maxHours == 24) {
                                loc("Enter a valid duration between 1 minute and 24 hours.", "1 dakika ile 24 saat arasında geçerli bir süre gir.", "请输入 1 分钟到 24 小时之间的有效时长。")
                            } else {
                                loc("Enter a valid duration between 1 minute and 7 days (168 hours).", "1 dakika ile 7 gün (168 saat) arasında geçerli bir süre gir.", "请输入 1 分钟到 7 天（168 小时）之间的有效时长。")
                            }
                            Text(
                                rangeText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    CustomTimedBlockMode.CLOCK -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (clockInputMode) {
                                TimeInput(state = timePickerState)
                            } else {
                                TimePicker(state = timePickerState)
                            }
                        }
                    }
                }
                if (previewText != null) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            previewText,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { targetEpochSec?.let(onConfirm) },
                enabled = targetEpochSec != null,
                shapes = ButtonDefaults.shapes(),
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(loc("Cancel", "İptal", "取消")) }
        },
    )
}
