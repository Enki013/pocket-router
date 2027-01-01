package dev.pocketrouter

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * App-side reader/writer for hotspot DNS routing, per-client DNS policy,
 * LAN isolation, and core firewall settings.
 * Rules are enforced by the Go daemon (`/data/adb/pocket-router/network.json`).
 */
object NetworkPolicyManager {
    private const val BASE = "/data/adb/pocket-router"
    private const val CONFIG_PATH = "$BASE/network.json"
    private const val STATUS_PATH = "$BASE/network.status.json"
    private const val MODULE = "/data/adb/modules/pocket_router_core"
    private const val MAX_BLOCKED_PORTS = 16
    private const val MAX_FIREWALL_RULES = 64
    private const val MAX_DEVICE_GROUPS = 16
    private const val MAX_GROUP_MEMBERS = 64
    internal const val MAX_DNS_CLIENT_POLICIES = 64
    internal val VISIBLE_DNS_POLICY_CATEGORY_CHIPS = setOf("ads", "malware", "adult", "social", "gambling")

    @Immutable
    internal data class DnsClientPolicyEditorDraft(
        val mac: String = "",
        val bypassAdBlock: Boolean = false,
        val forceAdBlock: Boolean = false,
        val forceSafeSearch: Boolean = false,
        val bypassSafeSearch: Boolean = false,
        val extraCategories: Set<String> = emptySet(),
        val disabledCategories: Set<String> = emptySet(),
    )

    internal fun loadDnsClientPolicyDraft(
        mac: String,
        policies: List<DnsClientFilterPolicy>,
    ): DnsClientPolicyEditorDraft {
        val trimmed = mac.trim().lowercase()
        val existing = policies.firstOrNull { it.mac.equals(trimmed, ignoreCase = true) }
        return if (existing != null) {
            DnsClientPolicyEditorDraft(
                mac = mac,
                bypassAdBlock = existing.bypassAdBlock,
                forceAdBlock = existing.forceAdBlock,
                forceSafeSearch = existing.forceSafeSearch,
                bypassSafeSearch = existing.bypassSafeSearch,
                extraCategories = existing.extraCategories.map { it.lowercase().trim() }.filter { it.isNotEmpty() }.toSet(),
                disabledCategories = existing.disabledCategories.map { it.lowercase().trim() }.filter { it.isNotEmpty() }.toSet(),
            )
        } else {
            DnsClientPolicyEditorDraft(mac = mac)
        }
    }

    internal fun buildDnsClientFilterPolicy(
        mac: String,
        bypassAdBlock: Boolean,
        forceAdBlock: Boolean,
        forceSafeSearch: Boolean,
        bypassSafeSearch: Boolean,
        selectedExtraCategories: Set<String>,
        existingPolicy: DnsClientFilterPolicy?,
        selectedDisabledCategories: Set<String> = emptySet(),
        visibleCategoryChips: Set<String> = VISIBLE_DNS_POLICY_CATEGORY_CHIPS,
    ): DnsClientFilterPolicy {
        val preservedHiddenCats = existingPolicy?.extraCategories.orEmpty()
            .map { it.lowercase().trim() }
            .filter { it.isNotEmpty() && it !in visibleCategoryChips }
        val mergedExtra = (selectedExtraCategories.map { it.lowercase().trim() }.filter { it.isNotEmpty() } + preservedHiddenCats)
            .toSet()
            .sorted()
        val mergedExtraSet = mergedExtra.toSet()
        val preservedHiddenDisabled = existingPolicy?.disabledCategories.orEmpty()
            .map { it.lowercase().trim() }
            .filter { it.isNotEmpty() && it !in visibleCategoryChips }
        val mergedDisabled = (selectedDisabledCategories.map { it.lowercase().trim() }.filter { it.isNotEmpty() } + preservedHiddenDisabled)
            .filterNot { it in mergedExtraSet }
            .toSet()
            .sorted()
        return DnsClientFilterPolicy(
            mac = mac.trim().lowercase(),
            bypassAdBlock = bypassAdBlock,
            forceAdBlock = forceAdBlock,
            forceSafeSearch = forceSafeSearch,
            bypassSafeSearch = bypassSafeSearch,
            extraCategories = mergedExtra,
            disabledCategories = mergedDisabled,
        )
    }

    internal fun resolveGroupBypassSafeSearch(
        existingGroup: DeviceGroup?,
        forceSafeSearch: Boolean,
    ): Boolean = !forceSafeSearch && existingGroup?.bypassSafeSearch == true && !existingGroup.forceSafeSearch

    internal fun hasConflictingGroupSafeSearch(group: DeviceGroup): Boolean =
        group.bypassSafeSearch && group.forceSafeSearch
    private const val MAX_DHCP_RESERVATIONS = 64
    private const val MAX_WG_PEERS = 32
    internal const val MAX_PORTAL_VOUCHERS = 64
    private const val MAX_PORTAL_BYPASS = 64
    private val voucherCodeRegex = Regex("^[A-Z0-9-]{4,24}$")
    private const val VOUCHER_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val DEFAULT_WG_IFACE = "wgpr0"
    const val DEFAULT_WG_PORT = 51820
    const val DEFAULT_WG_MTU = 1420
    private const val OPENVPN_PROFILE_PATH = "$BASE/openvpn.ovpn"
    private const val POCKETD_BASE_URL = "http://127.0.0.1:47800"
    private const val POCKETD_TOKEN_HEADER = "X-Pocket-Token"
    const val DEFAULT_SYN_RATE = 25
    const val DEFAULT_SYN_BURST = 50
    private val macPattern = Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")
    private val groupIdPattern = Regex("^[a-z0-9_-]{1,32}$")
    private val ipv4Pattern = Regex("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")

    enum class DnsClientMode(val key: String) {
        INHERIT("inherit"),
        CUSTOM("custom"),
        BYPASS("bypass");

        val label: String
            get() = when (this) {
                INHERIT -> loc("Follow global", "Genel ayarı izle", "跟随全局")
                CUSTOM -> loc("Custom DNS", "Özel DNS", "自定义 DNS")
                BYPASS -> loc("Bypass", "Muaf", "直连 DNS")
            }

        val shortLabel: String
            get() = when (this) {
                INHERIT -> loc("Global", "Genel", "全局")
                CUSTOM -> loc("Custom", "Özel", "自定义")
                BYPASS -> loc("Bypass", "Muaf", "直连 DNS")
            }

        companion object {
            fun fromKey(key: String?): DnsClientMode = entries.firstOrNull { it.key == key } ?: INHERIT
        }
    }

    @Immutable
    data class DnsClientOverride(
        val mac: String,
        val mode: DnsClientMode = DnsClientMode.INHERIT,
        val server: String = "",
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("mac", mac.lowercase())
            .put("mode", mode.key)
            .apply { if (mode == DnsClientMode.CUSTOM && server.isNotBlank()) put("server", server.trim()) }
    }

    enum class DnsUpstreamMode(val key: String) {
        UDP("udp"),
        DOT("dot"),
        DOH("doh");

        val label: String
            get() = when (this) {
                UDP -> loc("Standard UDP", "Standart UDP", "标准 UDP")
                DOT -> loc("DoT (TLS 853)", "DoT (TLS 853)", "DoT (TLS 853)")
                DOH -> loc("DoH (HTTPS)", "DoH (HTTPS)", "DoH (HTTPS)")
            }

        companion object {
            fun fromKey(key: String?): DnsUpstreamMode = entries.firstOrNull { it.key == key } ?: UDP
        }
    }

    @Immutable
    data class LocalDnsRecord(
        val domain: String,
        val ipv4: String,
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("domain", domain.lowercase().trim())
            .put("ipv4", ipv4.trim())
    }

    @Immutable
    data class DnsBlocklistSource(
        val id: String,
        val name: String,
        val url: String,
        val enabled: Boolean = true,
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("id", id.lowercase().trim())
            .put("name", name.trim().take(40))
            .put("url", url.trim())
            .put("enabled", enabled)
    }

    @Immutable
    data class DnsSafeSearchPolicy(
        val enabled: Boolean = false,
        val google: Boolean = true,
        val youtube: Boolean = true,
        val bing: Boolean = true,
        val youtubeMode: String = "strict",
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("google", google)
            .put("youtube", youtube)
            .put("bing", bing)
            .put("youtubeMode", if (youtubeMode == "moderate") "moderate" else "strict")
    }

    @Immutable
    data class DnsClientFilterPolicy(
        val mac: String,
        val bypassAdBlock: Boolean = false,
        val forceAdBlock: Boolean = false,
        val bypassSafeSearch: Boolean = false,
        val forceSafeSearch: Boolean = false,
        val extraCategories: List<String> = emptyList(),
        val disabledCategories: List<String> = emptyList(),
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("mac", mac.lowercase().trim())
            .put("bypassAdBlock", bypassAdBlock)
            .put("forceAdBlock", forceAdBlock)
            .put("bypassSafeSearch", bypassSafeSearch)
            .put("forceSafeSearch", forceSafeSearch)
            .put("extraCategories", JSONArray().apply { extraCategories.distinct().sorted().forEach { put(it) } })
            .put("disabledCategories", JSONArray().apply { disabledCategories.distinct().sorted().forEach { put(it) } })
    }

    @Immutable
    data class DnsFilterPolicy(
        val enabled: Boolean = false,
        val upstreamMode: DnsUpstreamMode = DnsUpstreamMode.UDP,
        val upstreamUrl: String = "",
        val categories: List<String> = listOf("ads", "malware"),
        val customBlock: List<String> = emptyList(),
        val customAllow: List<String> = emptyList(),
        val localRecords: List<LocalDnsRecord> = emptyList(),
        val autoRouterLan: Boolean = true,
        val autoDhcpLan: Boolean = false,
        val safeSearch: DnsSafeSearchPolicy = DnsSafeSearchPolicy(),
        val blocklists: List<DnsBlocklistSource> = emptyList(),
        val clientPolicies: List<DnsClientFilterPolicy> = emptyList(),
    ) {
        val isDefault: Boolean
            get() = !enabled && upstreamUrl.isBlank() && customBlock.isEmpty() && customAllow.isEmpty() &&
                localRecords.isEmpty() && !autoDhcpLan && !safeSearch.enabled &&
                blocklists.isEmpty() && clientPolicies.isEmpty()

        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("upstreamMode", upstreamMode.key)
            .put("upstreamUrl", upstreamUrl.trim())
            .put("categories", JSONArray().apply { categories.distinct().sorted().forEach { put(it) } })
            .put("customBlock", JSONArray().apply { customBlock.distinct().sorted().forEach { put(it) } })
            .put("customAllow", JSONArray().apply { customAllow.distinct().sorted().forEach { put(it) } })
            .put("localRecords", JSONArray().apply { localRecords.forEach { put(it.toJson()) } })
            .put("autoRouterLan", autoRouterLan)
            .put("autoDhcpLan", autoDhcpLan)
            .put("safeSearch", safeSearch.toJson())
            .put("blocklists", JSONArray().apply { blocklists.take(8).forEach { put(it.toJson()) } })
            .put("clientPolicies", JSONArray().apply { clientPolicies.take(MAX_DNS_CLIENT_POLICIES).forEach { put(it.toJson()) } })
    }

    @Immutable
    data class DnsPolicy(
        val enabled: Boolean = false,
        val server: String = "",
        val enforce: Boolean = true,
        val clients: List<DnsClientOverride> = emptyList(),
        val filter: DnsFilterPolicy = DnsFilterPolicy(),
    ) {
        val isDefault: Boolean
            get() = !enabled && server.isBlank() && clients.isEmpty() && filter.isDefault

        fun clientOverride(mac: String): DnsClientOverride {
            val normalized = mac.lowercase()
            return clients.firstOrNull { it.mac.equals(normalized, ignoreCase = true) }
                ?: DnsClientOverride(normalized)
        }

        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("server", server.trim())
            .put("enforce", enforce)
            .put("clients", JSONArray().apply {
                clients.filter { it.mode != DnsClientMode.INHERIT }.forEach { put(it.toJson()) }
            })
            .put("filter", filter.toJson())
    }

    enum class FirewallAction(val key: String) {
        DROP("drop"),
        ACCEPT("accept");

        val label: String
            get() = when (this) {
                DROP -> loc("Block", "Engelle", "阻止")
                ACCEPT -> loc("Allow", "İzin ver", "允许")
            }

        companion object {
            fun fromKey(key: String?): FirewallAction = entries.firstOrNull { it.key == key } ?: DROP
        }
    }

    enum class FirewallProtocol(val key: String) {
        ANY("any"),
        TCP("tcp"),
        UDP("udp"),
        BOTH("both"),
        ICMP("icmp"),
        ICMPV6("icmpv6");

        val label: String
            get() = when (this) {
                ANY -> loc("Any", "Herhangi", "任意")
                TCP -> "TCP"
                UDP -> "UDP"
                BOTH -> "TCP + UDP"
                ICMP -> "ICMP"
                ICMPV6 -> "ICMPv6"
            }

        companion object {
            fun fromKey(key: String?): FirewallProtocol = entries.firstOrNull { it.key == key } ?: ANY
        }
    }

    @Immutable
    data class FirewallRule(
        val enabled: Boolean = true,
        val name: String = "",
        val mac: String = "",
        val action: FirewallAction = FirewallAction.DROP,
        val protocol: FirewallProtocol = FirewallProtocol.ANY,
        val dest: String = "",
        val port: String = "",
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("name", name.trim().take(40))
            .put("mac", mac.lowercase().trim())
            .put("action", action.key)
            .put("protocol", protocol.key)
            .put("dest", dest.trim())
            .put("port", port.trim())
    }

    @Immutable
    data class FirewallPolicy(
        val clientIsolation: Boolean = false,
        val blockRouterAccess: Boolean = false,
        val blockIpv6: Boolean = false,
        val allowWebPanel: Boolean = true,
        val webPanelPort: Int = 8080,
        val blockedPorts: List<Int> = emptyList(),
        val allowlistMode: Boolean = false,
        val allowlistClients: List<String> = emptyList(),
        val synFloodProtection: Boolean = false,
        val synRatePerSec: Int = DEFAULT_SYN_RATE,
        val synBurst: Int = DEFAULT_SYN_BURST,
        val rules: List<FirewallRule> = emptyList(),
    ) {
        val isDefault: Boolean
            get() = !clientIsolation && !blockRouterAccess && !blockIpv6 && blockedPorts.isEmpty() &&
                !allowlistMode && allowlistClients.isEmpty() && !synFloodProtection && rules.isEmpty()

        fun toJson(): JSONObject = JSONObject()
            .put("clientIsolation", clientIsolation)
            .put("blockRouterAccess", blockRouterAccess)
            .put("blockIpv6", blockIpv6)
            .put("allowWebPanel", allowWebPanel)
            .put("webPanelPort", webPanelPort.coerceIn(1024, 65535))
            .put("blockedPorts", JSONArray().apply {
                blockedPorts.distinct().sorted().take(MAX_BLOCKED_PORTS).forEach { put(it) }
            })
            .put("allowlistMode", allowlistMode)
            .put("allowlistClients", JSONArray().apply {
                allowlistClients.map { it.lowercase() }.distinct().sorted().forEach { put(it) }
            })
            .put("synFloodProtection", synFloodProtection)
            .put("synRatePerSec", synRatePerSec.coerceIn(5, 500))
            .put("synBurst", synBurst.coerceIn(10, 1000))
            .put("rules", JSONArray().apply {
                rules.take(MAX_FIREWALL_RULES).forEach { put(it.toJson()) }
            })
    }

    @Immutable
    data class DeviceGroup(
        val id: String,
        val name: String,
        val members: List<String> = emptyList(),
        val downMbps: Long = 0L,
        val upMbps: Long = 0L,
        val schedule: ClientSchedule = ClientSchedule(),
        val dnsMode: DnsClientMode = DnsClientMode.INHERIT,
        val dnsServer: String = "",
        val qosPriority: QosPriority = QosPriority.NORMAL,
        val bypassAdBlock: Boolean = false,
        val bypassSafeSearch: Boolean = false,
        val forceSafeSearch: Boolean = false,
        val extraCategories: List<String> = emptyList(),
        val disabledCategories: List<String> = emptyList(),
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("id", id.lowercase().trim())
            .put("name", name.trim().take(32))
            .put("members", JSONArray().apply {
                members.map { it.lowercase().trim() }.distinct().sorted().take(MAX_GROUP_MEMBERS).forEach { put(it) }
            })
            .put("downMbps", downMbps.coerceIn(0L, 1000L))
            .put("upMbps", upMbps.coerceIn(0L, 1000L))
            .put("schedule", schedule.toJson())
            .put("dnsMode", dnsMode.key)
            .put("dnsServer", if (dnsMode == DnsClientMode.CUSTOM) dnsServer.trim() else "")
            .put("qosPriority", qosPriority.key)
            .put("bypassAdBlock", bypassAdBlock)
            .put("bypassSafeSearch", bypassSafeSearch)
            .put("forceSafeSearch", forceSafeSearch)
            .put("extraCategories", JSONArray().apply { extraCategories.distinct().sorted().forEach { put(it) } })
            .put("disabledCategories", JSONArray().apply { disabledCategories.distinct().sorted().forEach { put(it) } })
    }

    enum class QosProfile(val key: String) {
        BALANCED("balanced"),
        GAMING("gaming"),
        STREAMING("streaming"),
        WORK("work");

        val label: String
            get() = when (this) {
                BALANCED -> loc("Balanced", "Dengeli", "均衡")
                GAMING -> loc("Gaming / Low Latency", "Oyun / Düşük Gecikme", "游戏 / 低延迟")
                STREAMING -> loc("Video / Streaming", "Video / Yayın", "视频 / 流媒体")
                WORK -> loc("Video Calls & Work", "Görüntülü Görüşme & İş", "视频通话与办公")
            }

        companion object {
            fun fromKey(key: String?): QosProfile = entries.firstOrNull { it.key == key } ?: BALANCED
        }
    }

    enum class QosPriority(val key: String) {
        HIGH("high"),
        NORMAL("normal"),
        LOW("low");

        val label: String
            get() = when (this) {
                HIGH -> loc("High", "Yüksek", "高")
                NORMAL -> loc("Normal", "Normal", "普通")
                LOW -> loc("Low", "Düşük", "低")
            }

        companion object {
            fun fromKey(key: String?): QosPriority = entries.firstOrNull { it.key == key } ?: NORMAL
        }
    }

    @Immutable
    data class QosClientOverride(
        val mac: String,
        val priority: QosPriority = QosPriority.NORMAL,
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("mac", mac.lowercase())
            .put("priority", priority.key)
    }

    enum class ShaperMode(val key: String) {
        AUTO("auto"),
        HTB("htb"),
        CAKE("cake"),
        POLICE("police");

        val label: String
            get() = when (this) {
                AUTO -> loc("Auto (HTB/CAKE)", "Otomatik (HTB/CAKE)", "自动（HTB/CAKE）")
                HTB -> loc("HTB (Bandwidth sharing)", "HTB (Bant paylaşımı)", "HTB（带宽共享）")
                CAKE -> "CAKE"
                POLICE -> loc("Classic (Police)", "Klasik (Police)", "经典（Police）")
            }

        companion object {
            fun fromKey(key: String?): ShaperMode = entries.firstOrNull { it.key == key } ?: AUTO
        }
    }

    @Immutable
    data class QosPolicy(
        val enabled: Boolean = false,
        val profile: QosProfile = QosProfile.BALANCED,
        val fairQueue: Boolean = true,
        val shaperMode: ShaperMode = ShaperMode.AUTO,
        val totalDownMbps: Long = 0L,
        val totalUpMbps: Long = 0L,
        val minGuaranteePct: Int = 40,
        val clients: List<QosClientOverride> = emptyList(),
    ) {
        val isDefault: Boolean
            get() = !enabled && clients.isEmpty() && shaperMode == ShaperMode.AUTO &&
                totalDownMbps == 0L && totalUpMbps == 0L

        fun clientPriority(mac: String): QosPriority {
            val normalized = mac.lowercase()
            return clients.firstOrNull { it.mac.equals(normalized, ignoreCase = true) }?.priority ?: QosPriority.NORMAL
        }

        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("profile", profile.key)
            .put("fairQueue", fairQueue)
            .put("shaperMode", shaperMode.key)
            .put("totalDownMbps", totalDownMbps.coerceIn(0L, 1000L))
            .put("totalUpMbps", totalUpMbps.coerceIn(0L, 1000L))
            .put("minGuaranteePct", minGuaranteePct.coerceIn(10, 100))
            .put("clients", JSONArray().apply {
                clients.filter { it.priority != QosPriority.NORMAL }.forEach { put(it.toJson()) }
            })
    }

    enum class VpnMode(val key: String) {
        ALL("all"),
        SELECTED("selected");

        val label: String
            get() = when (this) {
                ALL -> loc("All hotspot devices", "Tüm hotspot cihazları", "所有热点设备")
                SELECTED -> loc("Selected devices only", "Yalnızca seçili cihazlar", "仅所选设备")
            }

        companion object {
            fun fromKey(key: String?): VpnMode = entries.firstOrNull { it.key == key } ?: ALL
        }
    }

    enum class VpnClientAction(val key: String) {
        INHERIT("inherit"),
        VPN("vpn"),
        BYPASS("bypass");

        val label: String
            get() = when (this) {
                INHERIT -> loc("Follow global", "Genel ayarı izle", "跟随全局")
                VPN -> loc("Route via VPN", "VPN'den geçir", "通过 VPN 路由")
                BYPASS -> loc("Bypass VPN", "VPN'den muaf", "绕过 VPN")
            }

        val shortLabel: String
            get() = when (this) {
                INHERIT -> loc("Global", "Genel", "全局")
                VPN -> "VPN"
                BYPASS -> loc("Bypass", "Muaf", "绕过")
            }

        companion object {
            fun fromKey(key: String?): VpnClientAction = entries.firstOrNull { it.key == key } ?: INHERIT
        }
    }

    @Immutable
    data class VpnClientOverride(
        val mac: String,
        val action: VpnClientAction = VpnClientAction.INHERIT,
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("mac", mac.lowercase())
            .put("action", action.key)
    }

    @Immutable
    data class VpnPolicy(
        val enabled: Boolean = false,
        val interfaceName: String = "",
        val mode: VpnMode = VpnMode.ALL,
        val killSwitch: Boolean = false,
        val clients: List<VpnClientOverride> = emptyList(),
    ) {
        val isDefault: Boolean
            get() = !enabled && interfaceName.isBlank() && !killSwitch && clients.isEmpty()

        fun clientAction(mac: String): VpnClientAction {
            val normalized = mac.lowercase()
            return clients.firstOrNull { it.mac.equals(normalized, ignoreCase = true) }?.action ?: VpnClientAction.INHERIT
        }

        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("interface", interfaceName.trim())
            .put("mode", mode.key)
            .put("killSwitch", killSwitch)
            .put("clients", JSONArray().apply {
                clients.filter { it.action != VpnClientAction.INHERIT }.forEach { put(it.toJson()) }
            })
    }

    enum class WanMode(val key: String) {
        AUTO("auto"),
        CELLULAR("cellular"),
        WIFI("wifi"),
        USB("usb"),
        CUSTOM("custom");

        val label: String
            get() = when (this) {
                AUTO -> loc("Auto (Android)", "Otomatik (Android)", "自动（Android）")
                CELLULAR -> loc("Cellular data", "Mobil veri", "蜂窝数据")
                WIFI -> "Wi-Fi"
                USB -> "USB / Ethernet"
                CUSTOM -> loc("Custom interface", "Özel arayüz", "自定义接口")
            }

        companion object {
            fun fromKey(key: String?): WanMode = entries.firstOrNull { it.key == key } ?: AUTO
        }
    }

    @Immutable
    data class WanInterfaceInfo(
        val name: String,
        val kind: String,
        val ipv4: String = "",
        val hasDefaultRoute: Boolean = false,
    ) {
        fun kindLabel(): String = when (kind) {
            "cellular" -> loc("Cellular", "Mobil", "蜂窝网络")
            "wifi" -> "Wi-Fi"
            "usb" -> "USB / Ethernet"
            else -> loc("Other", "Diğer", "其他")
        }

        fun toJson(): JSONObject = JSONObject()
            .put("name", name)
            .put("kind", kind)
            .put("ipv4", ipv4)
            .put("hasDefaultRoute", hasDefaultRoute)
    }

    @Immutable
    data class WanPolicy(
        val mode: WanMode = WanMode.AUTO,
        val interfaceName: String = "",
        val fallbackToAuto: Boolean = true,
        val failoverEnabled: Boolean = false,
        val backupMode: WanMode = WanMode.CELLULAR,
        val watchdogHost: String = "1.1.1.1",
        val checkIntervalSec: Int = 15,
        val failThreshold: Int = 3,
    ) {
        val isDefault: Boolean
            get() = mode == WanMode.AUTO && interfaceName.isBlank() && !failoverEnabled

        fun toJson(): JSONObject = JSONObject()
            .put("mode", mode.key)
            .put("interface", interfaceName.trim())
            .put("fallbackToAuto", fallbackToAuto)
            .put("failoverEnabled", failoverEnabled)
            .put("backupMode", backupMode.key)
            .put("watchdogHost", watchdogHost.trim().ifBlank { "1.1.1.1" })
            .put("checkIntervalSec", checkIntervalSec.coerceIn(5, 120))
            .put("failThreshold", failThreshold.coerceIn(1, 10))
    }

    @Immutable
    data class AlertPolicy(
        val enabled: Boolean = false,
        val webhookUrl: String = "",
        val notifyQuota80: Boolean = true,
        val notifyQuota100: Boolean = true,
        val notifyUnknownClient: Boolean = true,
        val notifyWanFailover: Boolean = true,
    ) {
        val isDefault: Boolean
            get() = !enabled && webhookUrl.isBlank()

        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("webhookUrl", webhookUrl.trim())
            .put("notifyQuota80", notifyQuota80)
            .put("notifyQuota100", notifyQuota100)
            .put("notifyUnknownClient", notifyUnknownClient)
            .put("notifyWanFailover", notifyWanFailover)
    }

    enum class PortForwardProtocol(val key: String) {
        TCP("tcp"),
        UDP("udp"),
        BOTH("both");

        val label: String
            get() = when (this) {
                TCP -> "TCP"
                UDP -> "UDP"
                BOTH -> "TCP + UDP"
            }

        companion object {
            fun fromKey(key: String?): PortForwardProtocol = entries.firstOrNull { it.key == key } ?: TCP
        }
    }

    @Immutable
    data class PortForwardRule(
        val enabled: Boolean = true,
        val name: String = "",
        val protocol: PortForwardProtocol = PortForwardProtocol.TCP,
        val externalPort: Int,
        val targetIp: String = "",
        val targetMac: String = "",
        val targetPort: Int = externalPort,
        val sourceInterface: String = "",
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("name", name.trim().take(40))
            .put("protocol", protocol.key)
            .put("externalPort", externalPort)
            .put("targetIp", targetIp.trim())
            .put("targetMac", targetMac.lowercase().trim())
            .put("targetPort", targetPort)
            .put("sourceInterface", sourceInterface.trim())
    }

    @Immutable
    data class StaticRouteRule(
        val enabled: Boolean = true,
        val name: String = "",
        val destination: String,
        val gateway: String = "",
        val interfaceName: String = "",
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("name", name.trim().take(40))
            .put("destination", destination.trim())
            .put("gateway", gateway.trim())
            .put("interface", interfaceName.trim())
    }

    enum class DhcpMode(val key: String) {
        RESERVATIONS("reservations"),
        FULL("full");

        val label: String
            get() = when (this) {
                RESERVATIONS -> loc("Reservations only", "Yalnızca rezervasyonlar", "仅保留地址")
                FULL -> loc("Full pool & custom subnet", "Tam havuz & özel alt ağ", "完整地址池与自定义子网")
            }

        companion object {
            fun fromKey(key: String?): DhcpMode = entries.firstOrNull { it.key == key } ?: RESERVATIONS
        }
    }

    @Immutable
    data class DhcpReservation(
        val mac: String,
        val ipv4: String,
        val hostname: String = "",
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("mac", mac.lowercase().trim())
            .put("ipv4", ipv4.trim())
            .put("hostname", hostname.trim().take(32))
    }

    @Immutable
    data class DhcpPolicy(
        val enabled: Boolean = false,
        val mode: DhcpMode = DhcpMode.RESERVATIONS,
        val customSubnet: String = "",
        val poolStart: String = "",
        val poolEnd: String = "",
        val leaseSeconds: Int = 3600,
        val dnsServer: String = "",
        val reservations: List<DhcpReservation> = emptyList(),
    ) {
        val isDefault: Boolean
            get() = !enabled && mode == DhcpMode.RESERVATIONS && customSubnet.isBlank() &&
                poolStart.isBlank() && poolEnd.isBlank() && dnsServer.isBlank() && reservations.isEmpty()

        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("mode", mode.key)
            .put("customSubnet", customSubnet.trim())
            .put("poolStart", poolStart.trim())
            .put("poolEnd", poolEnd.trim())
            .put("leaseSeconds", leaseSeconds.coerceIn(300, 86400))
            .put("dnsServer", dnsServer.trim())
            .put("reservations", JSONArray().apply {
                reservations.take(MAX_DHCP_RESERVATIONS).forEach { put(it.toJson()) }
            })
    }

    @Immutable
    data class DhcpLeaseInfo(
        val mac: String,
        val ipv4: String,
        val hostname: String = "",
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("mac", mac)
            .put("ipv4", ipv4)
            .put("hostname", hostname)
    }

    enum class WgRole(val key: String) {
        CLIENT("client"),
        SERVER("server");

        val label: String
            get() = when (this) {
                CLIENT -> loc("Client", "İstemci", "客户端")
                SERVER -> loc("Server", "Sunucu", "服务器")
            }

        companion object {
            fun fromKey(key: String?): WgRole = entries.firstOrNull { it.key == key?.lowercase()?.trim() } ?: CLIENT
        }
    }

    @Immutable
    data class WgPeer(
        val name: String = "",
        val publicKey: String,
        val presharedKey: String = "",
        val endpoint: String = "",
        val allowedIps: List<String> = emptyList(),
        val persistentKeepalive: Int = 0,
    ) {
        fun toJson(includeSecrets: Boolean = true): JSONObject = JSONObject()
            .put("name", name.trim().take(32))
            .put("publicKey", publicKey.trim())
            .apply {
                if (includeSecrets && presharedKey.isNotBlank()) put("presharedKey", presharedKey.trim())
                if (!includeSecrets) put("hasPresharedKey", presharedKey.isNotBlank())
            }
            .put("endpoint", endpoint.trim())
            .put("allowedIps", JSONArray().apply { allowedIps.map(String::trim).filter(String::isNotEmpty).forEach { put(it) } })
            .put("persistentKeepalive", persistentKeepalive.coerceIn(0, 65535))
    }

    @Immutable
    data class WireGuardPolicy(
        val enabled: Boolean = false,
        val role: WgRole = WgRole.CLIENT,
        val iface: String = DEFAULT_WG_IFACE,
        val privateKey: String = "",
        val address: String = "",
        val listenPort: Int = DEFAULT_WG_PORT,
        val mtu: Int = DEFAULT_WG_MTU,
        val dns: String = "",
        val autoRouteHotspot: Boolean = true,
        val peers: List<WgPeer> = emptyList(),
    ) {
        val isDefault: Boolean
            get() = !enabled && role == WgRole.CLIENT && privateKey.isBlank() && address.isBlank() && peers.isEmpty()

        fun toJson(includeSecrets: Boolean = true): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("role", role.key)
            .put("interface", iface.trim().ifBlank { DEFAULT_WG_IFACE })
            .apply {
                if (includeSecrets && privateKey.isNotBlank()) put("privateKey", privateKey.trim())
                if (!includeSecrets) put("hasPrivateKey", privateKey.isNotBlank())
            }
            .put("address", address.trim())
            .put("listenPort", listenPort.coerceIn(0, 65535))
            .put("mtu", mtu.let { if (it == 0) 0 else it.coerceIn(1280, 1500) })
            .put("dns", dns.trim())
            .put("autoRouteHotspot", autoRouteHotspot)
            .put("peers", JSONArray().apply {
                peers.take(MAX_WG_PEERS).forEach { put(it.toJson(includeSecrets)) }
            })
    }

    @Immutable
    data class WgPeerStatus(
        val name: String = "",
        val publicKey: String,
        val endpoint: String = "",
        val allowedIps: List<String> = emptyList(),
        val lastHandshakeEpoch: Long = 0L,
        val rxBytes: Long = 0L,
        val txBytes: Long = 0L,
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("name", name)
            .put("publicKey", publicKey)
            .put("endpoint", endpoint)
            .put("allowedIps", JSONArray().apply { allowedIps.forEach { put(it) } })
            .put("lastHandshakeEpoch", lastHandshakeEpoch)
            .put("rxBytes", rxBytes)
            .put("txBytes", txBytes)
    }

    @Immutable
    data class OpenVpnPolicy(
        val enabled: Boolean = false,
        val profileName: String = "",
        val remote: String = "",
        val proto: String = "udp",
        val port: Int = 1194,
        val autoRouteHotspot: Boolean = true,
    ) {
        val isDefault: Boolean
            get() = !enabled && profileName.isBlank() && remote.isBlank()

        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("profileName", profileName.trim().take(64))
            .put("remote", remote.trim().take(128))
            .put("proto", proto.trim().lowercase().ifBlank { "udp" })
            .put("port", port.coerceIn(1, 65535))
            .put("autoRouteHotspot", autoRouteHotspot)
    }

    data class ParsedOpenVpn(
        val cleaned: String,
        val remote: String,
        val proto: String,
        val port: Int,
    )

    enum class PortalMode(val key: String) {
        CLICKTHROUGH("clickthrough"),
        VOUCHER("voucher"),
        BOTH("both");

        val label: String
            get() = when (this) {
                CLICKTHROUGH -> loc("One-tap accept", "Tek tık onay", "一键同意")
                VOUCHER -> loc("Access code (Voucher)", "Erişim kodu (Voucher)", "访问码（Voucher）")
                BOTH -> loc("Accept or code", "Onay veya kod", "同意或输入访问码")
            }

        companion object {
            fun fromKey(key: String?): PortalMode = entries.firstOrNull { it.key == key?.lowercase()?.trim() } ?: CLICKTHROUGH
        }
    }

    @Immutable
    data class PortalVoucher(
        val code: String,
        val label: String = "",
        val durationMinutes: Int = 60,
        val maxUses: Int = 1,
        val enabled: Boolean = true,
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("code", code.uppercase().trim())
            .put("label", label.trim().take(40))
            .put("durationMinutes", durationMinutes.coerceIn(1, 43200))
            .put("maxUses", maxUses.coerceIn(1, 100))
            .put("enabled", enabled)
    }

    @Immutable
    data class PortalPolicy(
        val enabled: Boolean = false,
        val mode: PortalMode = PortalMode.CLICKTHROUGH,
        val title: String = loc("Guest Wi-Fi Access", "Misafir Wi-Fi Erişimi", "访客 Wi-Fi 接入"),
        val message: String = loc("Accept the terms or enter your access code to continue.", "Devam etmek için koşulları onaylayın veya erişim kodunuzu girin.", "请接受条款或输入访问码以继续。"),
        val sessionMinutes: Int = 60,
        val bypassMacs: List<String> = emptyList(),
        val vouchers: List<PortalVoucher> = emptyList(),
    ) {
        val isDefault: Boolean
            get() = !enabled && mode == PortalMode.CLICKTHROUGH && bypassMacs.isEmpty() && vouchers.isEmpty()

        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("mode", mode.key)
            .put("title", title.trim().ifBlank { loc("Guest Wi-Fi Access", "Misafir Wi-Fi Erişimi", "访客 Wi-Fi 接入") }.take(80))
            .put("message", message.trim().ifBlank { loc("Accept the terms or enter your access code to continue.", "Devam etmek için koşulları onaylayın veya erişim kodunuzu girin.", "请接受条款或输入访问码以继续。") }.take(240))
            .put("sessionMinutes", sessionMinutes.coerceIn(5, 43200))
            .put("bypassMacs", JSONArray().apply { bypassMacs.map { it.lowercase().trim() }.distinct().sorted().take(MAX_PORTAL_BYPASS).forEach { put(it) } })
            .put("vouchers", JSONArray().apply { vouchers.take(MAX_PORTAL_VOUCHERS).forEach { put(it.toJson()) } })
    }

    @Immutable
    data class PortalSession(
        val mac: String,
        val ip: String = "",
        val voucherCode: String = "",
        val grantedAtEpoch: Long = 0L,
        val expiresAtEpoch: Long = 0L,
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("mac", mac)
            .put("ip", ip)
            .put("voucherCode", voucherCode)
            .put("grantedAtEpoch", grantedAtEpoch)
            .put("expiresAtEpoch", expiresAtEpoch)
    }

    @Immutable
    data class NetworkStatus(
        val interfaceName: String = "",
        val dnsApplied: Boolean = false,
        val dnsEnforceApplied: Boolean = false,
        val dnsFilterActive: Boolean = false,
        val dnsFilterPort: Int = 0,
        val dnsFilterRulesCount: Int = 0,
        val dnsFilterExternalRulesCount: Int = 0,
        val dnsFilterDhcpLanCount: Int = 0,
        val isolationApplied: Boolean = false,
        val routerGuardApplied: Boolean = false,
        val ipv6BlockedApplied: Boolean = false,
        val blockedPortsCount: Int = 0,
        val firewallRulesApplied: Int = 0,
        val allowlistApplied: Boolean = false,
        val synFloodApplied: Boolean = false,
        val groupsCount: Int = 0,
        val groupMembersCount: Int = 0,
        val qosApplied: Boolean = false,
        val qosProfile: String? = null,
        val qosFairQueueApplied: Boolean = false,
        val qosClientsCount: Int = 0,
        val shaperBackend: String? = null,
        val shaperHtbSupported: Boolean = false,
        val shaperCakeSupported: Boolean = false,
        val shaperActiveClients: Int = 0,
        val vpnApplied: Boolean = false,
        val vpnInterface: String? = null,
        val vpnAvailableInterfaces: List<String> = emptyList(),
        val vpnKillSwitchActive: Boolean = false,
        val vpnClientsCount: Int = 0,
        val wanApplied: Boolean = false,
        val wanMode: String? = null,
        val wanInterface: String? = null,
        val wanDefaultInterface: String? = null,
        val wanAvailable: List<WanInterfaceInfo> = emptyList(),
        val wanFailoverActive: Boolean = false,
        val wanPrimaryHealthy: Boolean = true,
        val wanLatencyMs: Long = 0L,
        val wanFailCount: Int = 0,
        val portForwardsApplied: Int = 0,
        val staticRoutesApplied: Int = 0,
        val dhcpLeases: List<DhcpLeaseInfo> = emptyList(),
        val dhcpServerActive: Boolean = false,
        val dhcpMode: String? = null,
        val dhcpSubnet: String? = null,
        val dhcpGateway: String? = null,
        val dhcpPoolRange: String? = null,
        val dhcpReservationsCount: Int = 0,
        val dhcpManagedLeasesCount: Int = 0,
        val wgKernelSupported: Boolean = false,
        val wgActive: Boolean = false,
        val wgRole: String? = null,
        val wgInterface: String? = null,
        val wgPublicKey: String? = null,
        val wgListenPort: Int = 0,
        val wgPeers: List<WgPeerStatus> = emptyList(),
        val openvpnBinaryAvailable: Boolean = false,
        val openvpnProfileStored: Boolean = false,
        val openvpnActive: Boolean = false,
        val portalActive: Boolean = false,
        val portalPort: Int = 0,
        val portalMode: String? = null,
        val portalSessionsCount: Int = 0,
        val portalVouchersCount: Int = 0,
        val portalSessions: List<PortalSession> = emptyList(),
        val portalVoucherUses: Map<String, Int> = emptyMap(),
        val lastError: String? = null,
        val lastSyncAtMillis: Long = 0L,
    )

    @Immutable
    data class NetworkState(
        val dns: DnsPolicy = DnsPolicy(),
        val firewall: FirewallPolicy = FirewallPolicy(),
        val qos: QosPolicy = QosPolicy(),
        val vpn: VpnPolicy = VpnPolicy(),
        val wan: WanPolicy = WanPolicy(),
        val portForwards: List<PortForwardRule> = emptyList(),
        val staticRoutes: List<StaticRouteRule> = emptyList(),
        val alerts: AlertPolicy = AlertPolicy(),
        val groups: List<DeviceGroup> = emptyList(),
        val dhcp: DhcpPolicy = DhcpPolicy(),
        val wireguard: WireGuardPolicy = WireGuardPolicy(),
        val openvpn: OpenVpnPolicy = OpenVpnPolicy(),
        val portal: PortalPolicy = PortalPolicy(),
        val status: NetworkStatus = NetworkStatus(),
    ) {
        val isDefault: Boolean
            get() = dns.isDefault && firewall.isDefault && qos.isDefault && vpn.isDefault &&
                wan.isDefault && portForwards.isEmpty() && staticRoutes.isEmpty() && alerts.isDefault &&
                groups.isEmpty() && dhcp.isDefault && wireguard.isDefault && openvpn.isDefault && portal.isDefault

        fun groupForMac(mac: String): DeviceGroup? {
            val normalized = mac.lowercase()
            return groups.firstOrNull { g -> g.members.any { it.equals(normalized, ignoreCase = true) } }
        }

        fun toConfigJson(): JSONObject = JSONObject()
            .put("dns", dns.toJson())
            .put("firewall", firewall.toJson())
            .put("qos", qos.toJson())
            .put("vpn", vpn.toJson())
            .put("wan", wan.toJson())
            .put("portForwards", JSONArray().apply { portForwards.forEach { put(it.toJson()) } })
            .put("staticRoutes", JSONArray().apply { staticRoutes.forEach { put(it.toJson()) } })
            .put("alerts", alerts.toJson())
            .put("groups", JSONArray().apply { groups.forEach { put(it.toJson()) } })
            .put("dhcp", dhcp.toJson())
            .put("wireguard", wireguard.toJson())
            .put("openvpn", openvpn.toJson())
            .put("portal", portal.toJson())
    }

    fun isValidIpv4Cidr(raw: String): Boolean {
        val parts = raw.trim().split('/')
        if (parts.size != 2) return false
        if (!ipv4Pattern.matches(parts[0])) return false
        val prefix = parts[1].toIntOrNull() ?: return false
        return prefix in 1..32
    }

    fun isValidHostIpv4Cidr(raw: String): Boolean {
        val parts = raw.trim().split('/')
        if (parts.size != 2) return false
        if (!isValidDnsIpv4(parts[0])) return false
        val prefix = parts[1].toIntOrNull() ?: return false
        if (prefix !in 16..30) return false
        val octets = parts[0].split('.').map(String::toLong)
        val ipInt = (octets[0] shl 24) or (octets[1] shl 16) or (octets[2] shl 8) or octets[3]
        val mask = ((0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL)
        val net = ipInt and mask
        val bcast = net or (mask.inv() and 0xFFFFFFFFL)
        return ipInt != net && ipInt != bcast
    }

    fun isValidWgKey32(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return runCatching { Base64.getDecoder().decode(trimmed).size == 32 }.getOrDefault(false)
    }

    fun isValidWgAllowedIpCidr(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed == "0.0.0.0/0" || trimmed == "::/0") return true
        return isValidIpCidr(trimmed)
    }

    fun isValidWgEndpoint(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        val colon = trimmed.lastIndexOf(':')
        if (colon <= 0 || colon >= trimmed.length - 1) return false
        val host = trimmed.substring(0, colon).trim()
        val port = trimmed.substring(colon + 1).trim().toIntOrNull() ?: return false
        return host.isNotEmpty() && port in 1..65535
    }

    fun parseWireGuardPolicy(json: JSONObject?): WireGuardPolicy {
        if (json == null) return WireGuardPolicy()
        val peers = mutableListOf<WgPeer>()
        val seenPub = mutableSetOf<String>()
        json.optJSONArray("peers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val pub = item.optString("publicKey", "").trim()
                if (!isValidWgKey32(pub) || !seenPub.add(pub)) continue
                val psk = item.optString("presharedKey", "").trim().takeIf(::isValidWgKey32).orEmpty()
                val allowed = mutableListOf<String>()
                item.optJSONArray("allowedIps")?.let { aArr ->
                    for (j in 0 until aArr.length()) {
                        val cidr = aArr.optString(j).trim()
                        if (isValidWgAllowedIpCidr(cidr)) allowed += cidr
                    }
                }
                peers += WgPeer(
                    name = item.optString("name", "").trim().take(32),
                    publicKey = pub,
                    presharedKey = psk,
                    endpoint = item.optString("endpoint", "").trim().takeIf(::isValidWgEndpoint).orEmpty(),
                    allowedIps = allowed,
                    persistentKeepalive = item.optInt("persistentKeepalive", 0).coerceIn(0, 65535),
                )
                if (peers.size >= MAX_WG_PEERS) break
            }
        }
        val mtu = json.optInt("mtu", DEFAULT_WG_MTU).let { if (it == 0) 0 else it.coerceIn(1280, 1500) }
        val iface = json.optString("interface", DEFAULT_WG_IFACE).trim()
            .takeIf { it.matches(Regex("[a-zA-Z0-9_.-]{1,15}")) } ?: DEFAULT_WG_IFACE
        return WireGuardPolicy(
            enabled = json.optBoolean("enabled", false),
            role = WgRole.fromKey(json.optString("role", "client")),
            iface = iface,
            privateKey = json.optString("privateKey", "").trim().takeIf(::isValidWgKey32).orEmpty(),
            address = json.optString("address", "").trim(),
            listenPort = json.optInt("listenPort", DEFAULT_WG_PORT).coerceIn(0, 65535),
            mtu = mtu,
            dns = json.optString("dns", "").trim(),
            autoRouteHotspot = json.optBoolean("autoRouteHotspot", true),
            peers = peers,
        )
    }

    fun parseOpenVpnPolicy(json: JSONObject?): OpenVpnPolicy {
        if (json == null) return OpenVpnPolicy()
        val proto = json.optString("proto", "udp").trim().lowercase()
            .takeIf { it in setOf("udp", "tcp", "udp4", "tcp4", "udp6", "tcp6") } ?: "udp"
        val port = json.optInt("port", 1194).let { if (it in 1..65535) it else 1194 }
        return OpenVpnPolicy(
            enabled = json.optBoolean("enabled", false),
            profileName = json.optString("profileName", "").trim().take(64),
            remote = json.optString("remote", "").trim().take(128),
            proto = proto,
            port = port,
            autoRouteHotspot = json.optBoolean("autoRouteHotspot", true),
        )
    }

    fun parseWireGuardConf(raw: String): Result<WireGuardPolicy> {
        var section = ""
        var privateKey = ""
        val addresses = mutableListOf<String>()
        var listenPort = 0
        var mtu = DEFAULT_WG_MTU
        var dns = ""
        val peers = mutableListOf<WgPeer>()
        var curName = ""
        var curPub = ""
        var curPsk = ""
        var curEndpoint = ""
        val curAllowed = mutableListOf<String>()
        var curKeepalive = 0
        var pendingName = ""

        fun flushPeer() {
            if (curPub.isNotEmpty()) {
                peers += WgPeer(
                    name = curName.take(32),
                    publicKey = curPub,
                    presharedKey = curPsk,
                    endpoint = curEndpoint,
                    allowedIps = curAllowed.toList().ifEmpty { listOf("0.0.0.0/0") },
                    persistentKeepalive = curKeepalive,
                )
            }
            curName = ""
            curPub = ""
            curPsk = ""
            curEndpoint = ""
            curAllowed.clear()
            curKeepalive = 0
        }

        for (line in raw.replace("\r\n", "\n").split('\n')) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith("#") || trimmed.startsWith(";")) {
                val comment = trimmed.trimStart('#', ';').trim()
                if (comment.isNotEmpty() && section != "peer") pendingName = comment.take(32)
                continue
            }
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                if (section == "peer") flushPeer()
                section = trimmed.substring(1, trimmed.length - 1).trim().lowercase()
                if (section == "peer") {
                    curName = pendingName
                    pendingName = ""
                }
                continue
            }
            val eq = trimmed.indexOf('=')
            if (eq <= 0) continue
            val key = trimmed.substring(0, eq).trim().lowercase()
            var value = trimmed.substring(eq + 1).trim()
            val inlineComment = value.indexOf(" #")
            if (inlineComment > 0) value = value.substring(0, inlineComment).trim()
            when (section) {
                "interface" -> when (key) {
                    "privatekey" -> privateKey = value
                    "address" -> value.split(',').map(String::trim).filter(String::isNotEmpty).forEach { addresses += it }
                    "listenport" -> listenPort = value.toIntOrNull()
                        ?: return Result.failure(IllegalArgumentException(loc("Invalid ListenPort: $value", "Geçersiz ListenPort: $value", "无效的 ListenPort：$value")))
                    "mtu" -> mtu = value.toIntOrNull()
                        ?: return Result.failure(IllegalArgumentException(loc("Invalid MTU: $value", "Geçersiz MTU: $value", "无效的 MTU：$value")))
                    "dns" -> dns = value
                }
                "peer" -> when (key) {
                    "publickey" -> curPub = value
                    "presharedkey" -> curPsk = value
                    "endpoint" -> curEndpoint = value
                    "allowedips" -> value.split(',').map(String::trim).filter(String::isNotEmpty).forEach { curAllowed += it }
                    "persistentkeepalive" -> curKeepalive = value.toIntOrNull()?.coerceIn(0, 65535) ?: 0
                }
            }
        }
        if (section == "peer") flushPeer()

        if (!isValidWgKey32(privateKey)) {
            return Result.failure(IllegalArgumentException(loc("No valid [Interface] PrivateKey (32-byte base64) found.", "Geçerli bir [Interface] PrivateKey (32-bayt base64) bulunamadı.", "未找到有效的 [Interface] PrivateKey（32 字节 base64）。")))
        }
        if (addresses.isEmpty() || addresses.any { !isValidIpCidr(it) }) {
            return Result.failure(IllegalArgumentException(loc("A valid [Interface] Address CIDR is required.", "Geçerli bir [Interface] Address CIDR değeri gerekli.", "需要有效的 [Interface] Address CIDR。")))
        }
        if (peers.isEmpty()) {
            return Result.failure(IllegalArgumentException(loc("At least one [Peer] block is required.", "En az bir [Peer] bloğu gerekli.", "至少需要一个 [Peer] 块。")))
        }
        if (peers.any { !isValidWgKey32(it.publicKey) }) {
            return Result.failure(IllegalArgumentException(loc("Invalid PublicKey for a [Peer].", "Bir [Peer] için geçersiz PublicKey.", "[Peer] 的 PublicKey 无效。")))
        }
        if (peers.any { it.presharedKey.isNotEmpty() && !isValidWgKey32(it.presharedKey) }) {
            return Result.failure(IllegalArgumentException(loc("Invalid PresharedKey for a [Peer].", "Bir [Peer] için geçersiz PresharedKey.", "[Peer] 的 PresharedKey 无效。")))
        }
        if (peers.any { it.endpoint.isNotEmpty() && !isValidWgEndpoint(it.endpoint) }) {
            return Result.failure(IllegalArgumentException(loc("Invalid Endpoint for a [Peer].", "Bir [Peer] için geçersiz Endpoint.", "[Peer] 的 Endpoint 无效。")))
        }
        if (peers.any { p -> p.allowedIps.any { !isValidWgAllowedIpCidr(it) } }) {
            return Result.failure(IllegalArgumentException(loc("Invalid AllowedIPs CIDR for a [Peer].", "Bir [Peer] için geçersiz AllowedIPs CIDR.", "[Peer] 的 AllowedIPs CIDR 无效。")))
        }
        if (mtu != 0 && mtu !in 1280..1500) {
            return Result.failure(IllegalArgumentException(loc("MTU must be between 1280 and 1500.", "MTU 1280–1500 aralığında olmalı.", "MTU 必须在 1280 到 1500 之间。")))
        }
        return Result.success(
            WireGuardPolicy(
                enabled = true,
                role = WgRole.CLIENT,
                iface = DEFAULT_WG_IFACE,
                privateKey = privateKey,
                address = addresses.joinToString(", "),
                listenPort = listenPort.coerceIn(0, 65535),
                mtu = mtu,
                dns = dns,
                autoRouteHotspot = true,
                peers = peers.take(MAX_WG_PEERS),
            ),
        )
    }

    fun renderWireGuardClientConf(
        serverPubKey: String,
        serverEndpoint: String,
        clientPrivKey: String,
        clientAddress: String,
        dns: String = "1.1.1.1",
        presharedKey: String = "",
    ): String = buildString {
        appendLine("[Interface]")
        appendLine("PrivateKey = ${clientPrivKey.trim()}")
        appendLine("Address = ${clientAddress.trim()}")
        if (dns.isNotBlank()) appendLine("DNS = ${dns.trim()}")
        appendLine()
        appendLine("[Peer]")
        appendLine("PublicKey = ${serverPubKey.trim()}")
        if (presharedKey.isNotBlank()) appendLine("PresharedKey = ${presharedKey.trim()}")
        appendLine("Endpoint = ${serverEndpoint.trim()}")
        appendLine("AllowedIPs = 0.0.0.0/0, ::/0")
        append("PersistentKeepalive = 25")
    }

    private val blockedOvpnDirectives = setOf(
        "up", "down", "route-up", "route-pre-down", "ipchange",
        "client-connect", "client-disconnect", "learn-address",
        "auth-user-pass-verify", "tls-verify", "plugin", "script-security",
    )

    fun sanitizeOpenVpnText(raw: String): Result<ParsedOpenVpn> {
        if (raw.isBlank()) return Result.failure(IllegalArgumentException(loc(".ovpn content is empty.", ".ovpn içeriği boş.", ".ovpn 内容为空。")))
        if (raw.length > 65536) return Result.failure(IllegalArgumentException(loc(".ovpn file is too large (max 64 KB).", ".ovpn dosyası çok büyük (en fazla 64 KB).", ".ovpn 文件过大（最大 64 KB）。")))
        var remote = ""
        var proto = "udp"
        var port = 1194
        val lines = mutableListOf<String>()
        var inXml = false
        for (line in raw.replace("\r\n", "\n").split('\n')) {
            val trimmed = line.trim()
            if (trimmed.startsWith("<") && !trimmed.startsWith("</") && trimmed.endsWith(">")) {
                inXml = true
                lines += line
                continue
            }
            if (trimmed.startsWith("</") && trimmed.endsWith(">")) {
                inXml = false
                lines += line
                continue
            }
            if (inXml || trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) {
                lines += line
                continue
            }
            val fields = trimmed.split(Regex("\\s+"))
            val dir = fields[0].lowercase()
            if (dir in blockedOvpnDirectives) continue
            when (dir) {
                "remote" -> if (remote.isEmpty() && fields.size >= 2) {
                    remote = fields[1].take(128)
                    if (fields.size >= 3) fields[2].toIntOrNull()?.takeIf { it in 1..65535 }?.let { port = it }
                    if (fields.size >= 4) proto = fields[3].lowercase()
                }
                "proto" -> if (fields.size >= 2) proto = fields[1].lowercase()
                "port" -> if (fields.size >= 2) fields[1].toIntOrNull()?.takeIf { it in 1..65535 }?.let { port = it }
            }
            lines += line
        }
        lines += "script-security 1"
        return Result.success(ParsedOpenVpn(lines.joinToString("\n") + "\n", remote, proto, port))
    }

    fun isValidVoucherCode(raw: String): Boolean = voucherCodeRegex.matches(raw.uppercase().trim())

    fun generateVoucherCode(): String {
        val rng = java.security.SecureRandom()
        return buildString {
            repeat(8) { idx ->
                if (idx == 4) append('-')
                append(VOUCHER_ALPHABET[rng.nextInt(VOUCHER_ALPHABET.length)])
            }
        }
    }

    fun parsePortalPolicy(json: JSONObject?): PortalPolicy {
        if (json == null) return PortalPolicy()
        val bypass = mutableListOf<String>()
        val seenMac = mutableSetOf<String>()
        json.optJSONArray("bypassMacs")?.let { arr ->
            for (i in 0 until arr.length()) {
                val m = arr.optString(i).lowercase().trim()
                if (macPattern.matches(m) && seenMac.add(m)) bypass += m
                if (bypass.size >= MAX_PORTAL_BYPASS) break
            }
        }
        val sessMin = json.optInt("sessionMinutes", 60).let { if (it <= 0) 60 else it }.coerceIn(5, 43200)
        val vouchers = mutableListOf<PortalVoucher>()
        val seenCode = mutableSetOf<String>()
        json.optJSONArray("vouchers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val code = item.optString("code", "").uppercase().trim()
                if (!isValidVoucherCode(code) || !seenCode.add(code)) continue
                vouchers += PortalVoucher(
                    code = code,
                    label = item.optString("label", "").trim().take(40),
                    durationMinutes = item.optInt("durationMinutes", sessMin).let { if (it <= 0) sessMin else it }.coerceIn(1, 43200),
                    maxUses = item.optInt("maxUses", 1).let { if (it <= 0) 1 else it }.coerceIn(1, 100),
                    enabled = item.optBoolean("enabled", true),
                )
                if (vouchers.size >= MAX_PORTAL_VOUCHERS) break
            }
        }
        return PortalPolicy(
            enabled = json.optBoolean("enabled", false),
            mode = PortalMode.fromKey(json.optString("mode", "clickthrough")),
            title = json.optString("title", loc("Guest Wi-Fi Access", "Misafir Wi-Fi Erişimi", "访客 Wi-Fi 接入")).trim().ifBlank { loc("Guest Wi-Fi Access", "Misafir Wi-Fi Erişimi", "访客 Wi-Fi 接入") }.take(80),
            message = json.optString("message", loc("Accept the terms or enter your access code to continue.", "Devam etmek için koşulları onaylayın veya erişim kodunuzu girin.", "请接受条款或输入访问码以继续。")).trim().ifBlank { loc("Accept the terms or enter your access code to continue.", "Devam etmek için koşulları onaylayın veya erişim kodunuzu girin.", "请接受条款或输入访问码以继续。") }.take(240),
            sessionMinutes = sessMin,
            bypassMacs = bypass.sorted(),
            vouchers = vouchers,
        )
    }

    fun parseDhcpPolicy(json: JSONObject?): DhcpPolicy {
        if (json == null) return DhcpPolicy()
        val seenMacs = mutableSetOf<String>()
        val seenIps = mutableSetOf<String>()
        val reservations = mutableListOf<DhcpReservation>()
        json.optJSONArray("reservations")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val mac = item.optString("mac", "").lowercase().trim()
                val ip = item.optString("ipv4", "").trim()
                if (!macPattern.matches(mac) || !isValidDnsIpv4(ip)) continue
                if (!seenMacs.add(mac) || !seenIps.add(ip)) continue
                reservations += DhcpReservation(
                    mac = mac,
                    ipv4 = ip,
                    hostname = item.optString("hostname", "").trim().take(32),
                )
                if (reservations.size >= MAX_DHCP_RESERVATIONS) break
            }
        }
        val leaseSec = json.optInt("leaseSeconds", 3600).let { if (it == 0) 3600 else it }.coerceIn(300, 86400)
        return DhcpPolicy(
            enabled = json.optBoolean("enabled", false),
            mode = DhcpMode.fromKey(json.optString("mode", "reservations")),
            customSubnet = json.optString("customSubnet", "").trim().takeIf(::isValidHostIpv4Cidr).orEmpty(),
            poolStart = json.optString("poolStart", "").trim().takeIf(::isValidDnsIpv4).orEmpty(),
            poolEnd = json.optString("poolEnd", "").trim().takeIf(::isValidDnsIpv4).orEmpty(),
            leaseSeconds = leaseSec,
            dnsServer = json.optString("dnsServer", "").trim().takeIf(::isValidDnsIpv4).orEmpty(),
            reservations = reservations.sortedBy { it.mac },
        )
    }

    fun isValidIpv6(raw: String): Boolean {
        val trimmed = raw.trim()
        if (!trimmed.contains(':') || trimmed.contains('/')) return false
        return runCatching {
            val addr = InetAddress.getByName(trimmed)
            addr is java.net.Inet6Address && !addr.isAnyLocalAddress
        }.getOrDefault(false)
    }

    fun isValidIpv6Cidr(raw: String): Boolean {
        val parts = raw.trim().split('/')
        if (parts.size != 2) return false
        val prefix = parts[1].toIntOrNull() ?: return false
        if (prefix !in 1..128) return false
        return runCatching {
            val addr = InetAddress.getByName(parts[0])
            addr is java.net.Inet6Address
        }.getOrDefault(false)
    }

    fun isValidIpCidr(raw: String): Boolean = isValidIpv4Cidr(raw) || isValidIpv6Cidr(raw)

    fun cidrsOverlap(cidrA: String, cidrB: String): Boolean {
        fun parse(raw: String): Pair<ByteArray, Int>? {
            val parts = raw.trim().split('/')
            if (parts.size != 2) return null
            val ip = parts[0].trim()
            val prefix = parts[1].trim().toIntOrNull() ?: return null
            val isV4Literal = ipv4Pattern.matches(ip)
            val isV6Literal = ip.contains(':') && ip.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }
            if (!isV4Literal && !isV6Literal) return null
            val bytes = runCatching { InetAddress.getByName(ip).address }.getOrNull() ?: return null
            val maxPrefix = bytes.size * 8
            if (prefix !in 0..maxPrefix) return null
            return bytes to prefix
        }
        val (bytesA, prefixA) = parse(cidrA) ?: return false
        val (bytesB, prefixB) = parse(cidrB) ?: return false
        if (bytesA.size != bytesB.size) return false
        val commonBits = minOf(prefixA, prefixB)
        val fullBytes = commonBits / 8
        for (i in 0 until fullBytes) {
            if (bytesA[i] != bytesB[i]) return false
        }
        val remBits = commonBits % 8
        if (remBits > 0) {
            val mask = (0xFF shl (8 - remBits)) and 0xFF
            if ((bytesA[fullBytes].toInt() and mask) != (bytesB[fullBytes].toInt() and mask)) return false
        }
        return true
    }

    fun isValidTargetIp(raw: String): Boolean {
        val trimmed = raw.trim()
        if (isValidDnsIpv4(trimmed)) return true
        if (!trimmed.contains(':')) return false
        return runCatching {
            val addr = InetAddress.getByName(trimmed)
            addr is java.net.Inet6Address &&
                !addr.isAnyLocalAddress &&
                !addr.isLoopbackAddress &&
                !addr.isMulticastAddress &&
                !addr.isLinkLocalAddress
        }.getOrDefault(false)
    }

    fun isValidFirewallDest(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.contains('/')) return isValidIpCidr(trimmed)
        if (trimmed.contains(':')) return isValidIpv6(trimmed)
        if (!ipv4Pattern.matches(trimmed)) return false
        val first = trimmed.substringBefore('.').toIntOrNull() ?: return false
        return first != 0
    }

    fun isValidFirewallPortSpec(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.contains(':')) {
            val parts = trimmed.split(':')
            if (parts.size != 2) return false
            val start = parts[0].trim().toIntOrNull() ?: return false
            val end = parts[1].trim().toIntOrNull() ?: return false
            return start in 1..65535 && end in 1..65535 && start <= end
        }
        val port = trimmed.toIntOrNull() ?: return false
        return port in 1..65535
    }

    fun isValidGroupId(raw: String): Boolean = groupIdPattern.matches(raw.trim().lowercase())

    fun parseFirewallRules(array: JSONArray?): List<FirewallRule> {
        if (array == null) return emptyList()
        val list = mutableListOf<FirewallRule>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val mac = item.optString("mac", "").lowercase().trim().takeIf { macPattern.matches(it) }.orEmpty()
            val action = FirewallAction.fromKey(item.optString("action", "drop"))
            val proto = FirewallProtocol.fromKey(item.optString("protocol", "any"))
            val dest = item.optString("dest", "").trim().takeIf(::isValidFirewallDest).orEmpty()
            val port = item.optString("port", "").trim()
                .takeIf { it.isNotEmpty() && isValidFirewallPortSpec(it) && (proto == FirewallProtocol.TCP || proto == FirewallProtocol.UDP || proto == FirewallProtocol.BOTH) }
                .orEmpty()
            if (mac.isEmpty() && dest.isEmpty() && port.isEmpty() && proto == FirewallProtocol.ANY) continue
            list += FirewallRule(
                enabled = item.optBoolean("enabled", true),
                name = item.optString("name", "").trim().take(40),
                mac = mac,
                action = action,
                protocol = proto,
                dest = dest,
                port = port,
            )
            if (list.size >= MAX_FIREWALL_RULES) break
        }
        return list
    }

    fun parseGroups(array: JSONArray?): List<DeviceGroup> {
        if (array == null) return emptyList()
        val seenIds = mutableSetOf<String>()
        val seenMacs = mutableSetOf<String>()
        val list = mutableListOf<DeviceGroup>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optString("id", "").trim().lowercase()
            if (!isValidGroupId(id) || !seenIds.add(id)) continue
            val name = item.optString("name", "").trim().ifBlank { id }.take(32)
            val dnsMode = DnsClientMode.fromKey(item.optString("dnsMode", "inherit"))
            val dnsServer = item.optString("dnsServer", "").trim().takeIf(::isValidDnsIpv4).orEmpty()
            val effectiveDnsMode = if (dnsMode == DnsClientMode.CUSTOM && dnsServer.isEmpty()) DnsClientMode.INHERIT else dnsMode
            val members = mutableListOf<String>()
            item.optJSONArray("members")?.let { mArr ->
                for (j in 0 until mArr.length()) {
                    val mac = mArr.optString(j, "").lowercase().trim()
                    if (!macPattern.matches(mac) || !seenMacs.add(mac)) continue
                    members += mac
                    if (members.size >= MAX_GROUP_MEMBERS) break
                }
            }
            fun readStrList(obj: JSONObject, key: String): List<String> {
                val arr = obj.optJSONArray(key) ?: return emptyList()
                val out = mutableListOf<String>()
                for (k in 0 until arr.length()) {
                    val v = arr.optString(k).trim().lowercase()
                    if (v.isNotEmpty()) out += v
                }
                return out.distinct().sorted()
            }
            list += DeviceGroup(
                id = id,
                name = name,
                members = members.sorted(),
                downMbps = item.optLong("downMbps", 0L).coerceIn(0L, 1000L),
                upMbps = item.optLong("upMbps", 0L).coerceIn(0L, 1000L),
                schedule = ClientSchedule.fromJson(item.optJSONObject("schedule")),
                dnsMode = effectiveDnsMode,
                dnsServer = if (effectiveDnsMode == DnsClientMode.CUSTOM) dnsServer else "",
                qosPriority = QosPriority.fromKey(item.optString("qosPriority", "normal")),
                bypassAdBlock = item.optBoolean("bypassAdBlock", false),
                bypassSafeSearch = item.optBoolean("bypassSafeSearch", false),
                forceSafeSearch = item.optBoolean("forceSafeSearch", false),
                extraCategories = readStrList(item, "extraCategories"),
                disabledCategories = readStrList(item, "disabledCategories"),
            )
            if (list.size >= MAX_DEVICE_GROUPS) break
        }
        return list
    }

    fun isValidDnsIpv4(raw: String): Boolean {
        val trimmed = raw.trim()
        if (!ipv4Pattern.matches(trimmed)) return false
        val octets = trimmed.split('.').map(String::toInt)
        if (octets[0] == 0 || octets[0] == 127 || octets[0] >= 224) return false
        return true
    }

    fun isValidDomain(raw: String): Boolean {
        val s = raw.trim().lowercase().removePrefix("*.").trim('.')
        return s.isNotEmpty() && s.length <= 253 &&
            s.matches(Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)*$"))
    }

    fun parseDomainList(raw: String): List<String> = raw
        .split(Regex("[,;\\s\\n]+"))
        .map { it.trim().lowercase().removePrefix("*.").trim('.') }
        .filter { it.isNotEmpty() && isValidDomain(it) }
        .distinct()
        .sorted()
        .take(256)

    private val ipv4LiteralRegex = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    private val ipv6LiteralRegex = Regex("^[0-9a-fA-F:.]+$")

    private fun isPublicUnicastIpv4Bytes(b: ByteArray): Boolean {
        if (b.size != 4) return false
        val o0 = b[0].toInt() and 0xFF
        val o1 = b[1].toInt() and 0xFF
        val o2 = b[2].toInt() and 0xFF
        if (o0 == 0 || o0 == 10 || o0 == 127) return false
        if (o0 == 100 && o1 in 64..127) return false
        if (o0 == 169 && o1 == 254) return false
        if (o0 == 172 && o1 in 16..31) return false
        if (o0 == 192 && o1 == 0 && o2 == 2) return false
        if (o0 == 192 && o1 == 168) return false
        if (o0 == 198 && (o1 == 18 || o1 == 19)) return false
        if (o0 == 198 && o1 == 51 && o2 == 100) return false
        if (o0 == 203 && o1 == 0 && o2 == 113) return false
        if (o0 >= 224) return false // multicast 224/4 + reserved 240/4
        return true
    }

    internal fun isValidBlocklistUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 512) return false
        if (trimmed.any { it.isWhitespace() || it.code < 0x20 }) return false
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return false
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.rawUserInfo != null) return false
        val rawHost = uri.host?.trim().orEmpty()
        if (rawHost.isEmpty()) return false
        val host = rawHost.removePrefix("[").removeSuffix("]")
        val lower = host.lowercase()
        if (lower == "localhost" || lower.endsWith(".local") || lower.endsWith(".lan")) return false
        val v4Match = ipv4LiteralRegex.matchEntire(host)
        if (v4Match != null) {
            val octets = v4Match.groupValues.drop(1).map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            return isPublicUnicastIpv4Bytes(octets.map { it.toByte() }.toByteArray())
        }
        if (host.contains(':')) {
            if (!ipv6LiteralRegex.matches(host)) return false
            val addr = try {
                InetAddress.getByName(host)
            } catch (_: Exception) {
                return false
            }
            if (addr is Inet4Address) return isPublicUnicastIpv4Bytes(addr.address)
            if (addr !is Inet6Address) return false
            if (addr.isLoopbackAddress || addr.isAnyLocalAddress || addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress || addr.isMulticastAddress
            ) return false
            val bytes = addr.address
            if ((bytes[0].toInt() and 0xFE) == 0xFC) return false // ULA fc00::/7
            return true
        }
        if (!lower.contains('.')) return false
        return true
    }

    fun parseDnsFilter(json: JSONObject?): DnsFilterPolicy {
        if (json == null) return DnsFilterPolicy()
        fun readStrings(key: String): List<String> {
            val arr = json.optJSONArray(key) ?: return emptyList()
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val v = arr.optString(i).trim()
                if (v.isNotEmpty()) out += v
            }
            return out
        }
        val localList = mutableListOf<LocalDnsRecord>()
        json.optJSONArray("localRecords")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val d = item.optString("domain").trim().lowercase()
                val ip = item.optString("ipv4").trim()
                if (isValidDomain(d) && isValidDnsIpv4(ip)) {
                    localList += LocalDnsRecord(d, ip)
                }
            }
        }
        val blocklistSources = mutableListOf<DnsBlocklistSource>()
        json.optJSONArray("blocklists")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.optString("id").trim().lowercase()
                val url = item.optString("url").trim()
                if (!id.matches(Regex("^[a-z0-9_-]{1,32}$")) || !isValidBlocklistUrl(url)) continue
                blocklistSources += DnsBlocklistSource(
                    id = id,
                    name = item.optString("name").trim().ifBlank { id }.take(40),
                    url = url,
                    enabled = item.optBoolean("enabled", true),
                )
            }
        }
        val ssObj = json.optJSONObject("safeSearch")
        val safeSearch = if (ssObj != null) {
            DnsSafeSearchPolicy(
                enabled = ssObj.optBoolean("enabled", false),
                google = ssObj.optBoolean("google", true),
                youtube = ssObj.optBoolean("youtube", true),
                bing = ssObj.optBoolean("bing", true),
                youtubeMode = if (ssObj.optString("youtubeMode", "strict") == "moderate") "moderate" else "strict",
            )
        } else {
            DnsSafeSearchPolicy()
        }
        val clientPols = mutableListOf<DnsClientFilterPolicy>()
        json.optJSONArray("clientPolicies")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val mac = item.optString("mac").trim().lowercase()
                if (!macPattern.matches(mac)) continue
                fun readCats(k: String): List<String> {
                    val ca = item.optJSONArray(k) ?: return emptyList()
                    return (0 until ca.length()).map { ca.optString(it).trim().lowercase() }.filter { it.isNotEmpty() }.distinct().sorted()
                }
                clientPols += DnsClientFilterPolicy(
                    mac = mac,
                    bypassAdBlock = item.optBoolean("bypassAdBlock", false),
                    forceAdBlock = item.optBoolean("forceAdBlock", false),
                    bypassSafeSearch = item.optBoolean("bypassSafeSearch", false),
                    forceSafeSearch = item.optBoolean("forceSafeSearch", false),
                    extraCategories = readCats("extraCategories"),
                    disabledCategories = readCats("disabledCategories"),
                )
            }
        }
        return DnsFilterPolicy(
            enabled = json.optBoolean("enabled", false),
            upstreamMode = DnsUpstreamMode.fromKey(json.optString("upstreamMode", "udp")),
            upstreamUrl = json.optString("upstreamUrl", "").trim(),
            categories = if (json.has("categories")) readStrings("categories") else listOf("ads", "malware"),
            customBlock = readStrings("customBlock").filter(::isValidDomain).distinct().sorted(),
            customAllow = readStrings("customAllow").filter(::isValidDomain).distinct().sorted(),
            localRecords = localList.distinctBy { it.domain }.take(64),
            autoRouterLan = json.optBoolean("autoRouterLan", true),
            autoDhcpLan = json.optBoolean("autoDhcpLan", false),
            safeSearch = safeSearch,
            blocklists = blocklistSources.distinctBy { it.id }.take(8),
            clientPolicies = clientPols.distinctBy { it.mac }.take(MAX_DNS_CLIENT_POLICIES),
        )
    }

    fun parsePorts(raw: String): List<Int>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val ports = mutableListOf<Int>()
        for (token in trimmed.split(Regex("[,;\\s]+"))) {
            if (token.isEmpty()) continue
            val port = token.toIntOrNull() ?: return null
            if (port !in 1..65535) return null
            ports += port
        }
        val unique = ports.distinct().sorted()
        return unique.takeIf { it.size <= MAX_BLOCKED_PORTS }
    }

    fun parseConfig(json: JSONObject?): NetworkState {
        if (json == null) return NetworkState()
        val dnsJson = json.optJSONObject("dns") ?: JSONObject()
        val clients = mutableListOf<DnsClientOverride>()
        val clientsArray = dnsJson.optJSONArray("clients")
        if (clientsArray != null) {
            for (i in 0 until clientsArray.length()) {
                val item = clientsArray.optJSONObject(i) ?: continue
                val mac = item.optString("mac").lowercase()
                if (!macPattern.matches(mac)) continue
                val mode = DnsClientMode.fromKey(item.optString("mode"))
                if (mode == DnsClientMode.INHERIT) continue
                val server = item.optString("server").trim()
                if (mode == DnsClientMode.CUSTOM && !isValidDnsIpv4(server)) continue
                clients += DnsClientOverride(mac, mode, if (mode == DnsClientMode.CUSTOM) server else "")
            }
        }
        val dns = DnsPolicy(
            enabled = dnsJson.optBoolean("enabled", false),
            server = dnsJson.optString("server").trim().takeIf(::isValidDnsIpv4).orEmpty(),
            enforce = dnsJson.optBoolean("enforce", true),
            clients = clients,
            filter = parseDnsFilter(dnsJson.optJSONObject("filter")),
        )

        val fwJson = json.optJSONObject("firewall") ?: JSONObject()
        val ports = mutableListOf<Int>()
        val portsArray = fwJson.optJSONArray("blockedPorts")
        if (portsArray != null) {
            for (i in 0 until portsArray.length()) {
                val port = portsArray.optInt(i, -1)
                if (port in 1..65535) ports += port
            }
        }
        val allowlistClients = mutableListOf<String>()
        fwJson.optJSONArray("allowlistClients")?.let { arr ->
            for (i in 0 until arr.length()) {
                val mac = arr.optString(i, "").lowercase().trim()
                if (macPattern.matches(mac)) allowlistClients += mac
            }
        }
        val firewall = FirewallPolicy(
            clientIsolation = fwJson.optBoolean("clientIsolation", false),
            blockRouterAccess = fwJson.optBoolean("blockRouterAccess", false),
            blockIpv6 = fwJson.optBoolean("blockIpv6", false),
            allowWebPanel = fwJson.optBoolean("allowWebPanel", true),
            webPanelPort = fwJson.optInt("webPanelPort", 8080).coerceIn(1024, 65535),
            blockedPorts = ports.distinct().sorted().take(MAX_BLOCKED_PORTS),
            allowlistMode = fwJson.optBoolean("allowlistMode", false),
            allowlistClients = allowlistClients.distinct().sorted(),
            synFloodProtection = fwJson.optBoolean("synFloodProtection", false),
            synRatePerSec = fwJson.optInt("synRatePerSec", DEFAULT_SYN_RATE).let { if (it == 0) DEFAULT_SYN_RATE else it }.coerceIn(5, 500),
            synBurst = fwJson.optInt("synBurst", DEFAULT_SYN_BURST).let { if (it == 0) DEFAULT_SYN_BURST else it }.coerceIn(10, 1000),
            rules = parseFirewallRules(fwJson.optJSONArray("rules")),
        )

        val qosJson = json.optJSONObject("qos") ?: JSONObject()
        val qosClients = mutableListOf<QosClientOverride>()
        val qosClientsArray = qosJson.optJSONArray("clients")
        if (qosClientsArray != null) {
            for (i in 0 until qosClientsArray.length()) {
                val item = qosClientsArray.optJSONObject(i) ?: continue
                val mac = item.optString("mac").lowercase()
                if (!macPattern.matches(mac)) continue
                val priority = QosPriority.fromKey(item.optString("priority"))
                if (priority == QosPriority.NORMAL) continue
                qosClients += QosClientOverride(mac, priority)
            }
        }
        val qos = QosPolicy(
            enabled = qosJson.optBoolean("enabled", false),
            profile = QosProfile.fromKey(qosJson.optString("profile", "balanced")),
            fairQueue = qosJson.optBoolean("fairQueue", true),
            shaperMode = ShaperMode.fromKey(qosJson.optString("shaperMode", "auto")),
            totalDownMbps = qosJson.optLong("totalDownMbps", 0L).coerceIn(0L, 1000L),
            totalUpMbps = qosJson.optLong("totalUpMbps", 0L).coerceIn(0L, 1000L),
            minGuaranteePct = qosJson.optInt("minGuaranteePct", 40).let { if (it == 0) 40 else it }.coerceIn(10, 100),
            clients = qosClients.distinctBy { it.mac }.sortedBy { it.mac },
        )

        val vpnJson = json.optJSONObject("vpn") ?: JSONObject()
        val vpnClients = mutableListOf<VpnClientOverride>()
        val vpnClientsArray = vpnJson.optJSONArray("clients")
        if (vpnClientsArray != null) {
            for (i in 0 until vpnClientsArray.length()) {
                val item = vpnClientsArray.optJSONObject(i) ?: continue
                val mac = item.optString("mac").lowercase()
                if (!macPattern.matches(mac)) continue
                val action = VpnClientAction.fromKey(item.optString("action"))
                if (action == VpnClientAction.INHERIT) continue
                vpnClients += VpnClientOverride(mac, action)
            }
        }
        val vpn = VpnPolicy(
            enabled = vpnJson.optBoolean("enabled", false),
            interfaceName = vpnJson.optString("interface", "").trim(),
            mode = VpnMode.fromKey(vpnJson.optString("mode", "all")),
            killSwitch = vpnJson.optBoolean("killSwitch", false),
            clients = vpnClients.distinctBy { it.mac }.sortedBy { it.mac },
        )

        val wanJson = json.optJSONObject("wan") ?: JSONObject()
        val wan = WanPolicy(
            mode = WanMode.fromKey(wanJson.optString("mode", "auto")),
            interfaceName = wanJson.optString("interface", "").trim(),
            fallbackToAuto = wanJson.optBoolean("fallbackToAuto", true),
            failoverEnabled = wanJson.optBoolean("failoverEnabled", false),
            backupMode = WanMode.fromKey(wanJson.optString("backupMode", "cellular")),
            watchdogHost = wanJson.optString("watchdogHost", "1.1.1.1").trim().ifBlank { "1.1.1.1" },
            checkIntervalSec = wanJson.optInt("checkIntervalSec", 15).coerceIn(5, 120),
            failThreshold = wanJson.optInt("failThreshold", 3).coerceIn(1, 10),
        )
        val alertsJson = json.optJSONObject("alerts") ?: JSONObject()
        val alerts = AlertPolicy(
            enabled = alertsJson.optBoolean("enabled", false),
            webhookUrl = alertsJson.optString("webhookUrl", "").trim(),
            notifyQuota80 = alertsJson.optBoolean("notifyQuota80", true),
            notifyQuota100 = alertsJson.optBoolean("notifyQuota100", true),
            notifyUnknownClient = alertsJson.optBoolean("notifyUnknownClient", true),
            notifyWanFailover = alertsJson.optBoolean("notifyWanFailover", true),
        )
        val portForwards = parsePortForwards(json.optJSONArray("portForwards"))
        val staticRoutes = parseStaticRoutes(json.optJSONArray("staticRoutes"))
        val groups = parseGroups(json.optJSONArray("groups"))
        val dhcp = parseDhcpPolicy(json.optJSONObject("dhcp"))
        val wireguard = parseWireGuardPolicy(json.optJSONObject("wireguard"))
        val openvpn = parseOpenVpnPolicy(json.optJSONObject("openvpn"))
        val portal = parsePortalPolicy(json.optJSONObject("portal"))
        return NetworkState(
            dns = dns,
            firewall = firewall,
            qos = qos,
            vpn = vpn,
            wan = wan,
            portForwards = portForwards,
            staticRoutes = staticRoutes,
            alerts = alerts,
            groups = groups,
            dhcp = dhcp,
            wireguard = wireguard,
            openvpn = openvpn,
            portal = portal,
        )
    }

    fun parsePortForwards(array: JSONArray?): List<PortForwardRule> {
        if (array == null) return emptyList()
        val list = mutableListOf<PortForwardRule>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val ext = item.optInt("externalPort", -1)
            if (ext !in 1..65535) continue
            val tgtPort = item.optInt("targetPort", ext).let { if (it == 0) ext else it }
            if (tgtPort !in 1..65535) continue
            val ip = item.optString("targetIp", "").trim().takeIf(::isValidTargetIp).orEmpty()
            val mac = item.optString("targetMac", "").lowercase().trim().takeIf { macPattern.matches(it) }.orEmpty()
            if (ip.isEmpty() && mac.isEmpty()) continue
            val src = item.optString("sourceInterface", "").trim()
                .takeIf { it.matches(Regex("[a-zA-Z0-9_.-]{1,15}")) }.orEmpty()
            list += PortForwardRule(
                enabled = item.optBoolean("enabled", true),
                name = item.optString("name", "").trim().take(40),
                protocol = PortForwardProtocol.fromKey(item.optString("protocol", "tcp")),
                externalPort = ext,
                targetIp = ip,
                targetMac = mac,
                targetPort = tgtPort,
                sourceInterface = src,
            )
        }
        return list.take(32)
    }

    fun parseStaticRoutes(array: JSONArray?): List<StaticRouteRule> {
        if (array == null) return emptyList()
        val list = mutableListOf<StaticRouteRule>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val dest = item.optString("destination", "").trim()
            if (!isValidIpCidr(dest)) continue
            val destIsV6 = dest.contains(':')
            val gw = item.optString("gateway", "").trim().takeIf {
                if (destIsV6) isValidIpv6(it) else isValidDnsIpv4(it)
            }.orEmpty()
            val iface = item.optString("interface", "").trim()
                .takeIf { it.matches(Regex("[a-zA-Z0-9_.-]{1,15}")) }.orEmpty()
            if (gw.isEmpty() && iface.isEmpty()) continue
            list += StaticRouteRule(
                enabled = item.optBoolean("enabled", true),
                name = item.optString("name", "").trim().take(40),
                destination = dest,
                gateway = gw,
                interfaceName = iface,
            )
        }
        return list.take(32)
    }

    private fun parseStatus(json: JSONObject?): NetworkStatus {
        if (json == null) return NetworkStatus()
        val availVpns = mutableListOf<String>()
        json.optJSONArray("vpnAvailableInterfaces")?.let { arr ->
            for (i in 0 until arr.length()) {
                val iface = arr.optString(i).trim()
                if (iface.isNotEmpty()) availVpns += iface
            }
        }
        val availWans = mutableListOf<WanInterfaceInfo>()
        json.optJSONArray("wanAvailable")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val name = item.optString("name").trim()
                if (name.isEmpty()) continue
                availWans += WanInterfaceInfo(
                    name = name,
                    kind = item.optString("kind", "other"),
                    ipv4 = item.optString("ipv4"),
                    hasDefaultRoute = item.optBoolean("hasDefaultRoute", false),
                )
            }
        }
        val leases = mutableListOf<DhcpLeaseInfo>()
        json.optJSONArray("dhcpLeases")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val mac = item.optString("mac").lowercase()
                val ipv4 = item.optString("ipv4")
                if (!macPattern.matches(mac) || ipv4.isBlank()) continue
                leases += DhcpLeaseInfo(mac = mac, ipv4 = ipv4, hostname = item.optString("hostname"))
            }
        }
        val wgPeers = mutableListOf<WgPeerStatus>()
        json.optJSONArray("wgPeers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val pub = item.optString("publicKey").trim()
                if (pub.isEmpty()) continue
                val aips = mutableListOf<String>()
                item.optJSONArray("allowedIps")?.let { aArr ->
                    for (j in 0 until aArr.length()) {
                        val s = aArr.optString(j).trim()
                        if (s.isNotEmpty()) aips += s
                    }
                }
                wgPeers += WgPeerStatus(
                    name = item.optString("name"),
                    publicKey = pub,
                    endpoint = item.optString("endpoint"),
                    allowedIps = aips,
                    lastHandshakeEpoch = item.optLong("lastHandshakeEpoch", 0L),
                    rxBytes = item.optLong("rxBytes", 0L),
                    txBytes = item.optLong("txBytes", 0L),
                )
            }
        }
        val portalSessions = mutableListOf<PortalSession>()
        json.optJSONArray("portalSessions")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val mac = item.optString("mac").lowercase().trim()
                if (!macPattern.matches(mac)) continue
                portalSessions += PortalSession(
                    mac = mac,
                    ip = item.optString("ip"),
                    voucherCode = item.optString("voucherCode"),
                    grantedAtEpoch = item.optLong("grantedAtEpoch", 0L),
                    expiresAtEpoch = item.optLong("expiresAtEpoch", 0L),
                )
            }
        }
        return NetworkStatus(
            interfaceName = json.optString("interface"),
            dnsApplied = json.optBoolean("dnsApplied", false),
            dnsEnforceApplied = json.optBoolean("dnsEnforceApplied", false),
            dnsFilterActive = json.optBoolean("dnsFilterActive", false),
            dnsFilterPort = json.optInt("dnsFilterPort", 0),
            dnsFilterRulesCount = json.optInt("dnsFilterRulesCount", 0),
            dnsFilterExternalRulesCount = json.optInt("dnsFilterExternalRulesCount", 0),
            dnsFilterDhcpLanCount = json.optInt("dnsFilterDhcpLanCount", 0),
            isolationApplied = json.optBoolean("isolationApplied", false),
            routerGuardApplied = json.optBoolean("routerGuardApplied", false),
            ipv6BlockedApplied = json.optBoolean("ipv6BlockedApplied", false),
            blockedPortsCount = json.optInt("blockedPortsCount", 0),
            firewallRulesApplied = json.optInt("firewallRulesApplied", 0),
            allowlistApplied = json.optBoolean("allowlistApplied", false),
            synFloodApplied = json.optBoolean("synFloodApplied", false),
            groupsCount = json.optInt("groupsCount", 0),
            groupMembersCount = json.optInt("groupMembersCount", 0),
            qosApplied = json.optBoolean("qosApplied", false),
            qosProfile = json.optString("qosProfile").takeIf(String::isNotBlank),
            qosFairQueueApplied = json.optBoolean("qosFairQueueApplied", false),
            qosClientsCount = json.optInt("qosClientsCount", 0),
            shaperBackend = json.optString("shaperBackend").takeIf(String::isNotBlank),
            shaperHtbSupported = json.optBoolean("shaperHtbSupported", false),
            shaperCakeSupported = json.optBoolean("shaperCakeSupported", false),
            shaperActiveClients = json.optInt("shaperActiveClients", 0),
            vpnApplied = json.optBoolean("vpnApplied", false),
            vpnInterface = json.optString("vpnInterface").takeIf(String::isNotBlank),
            vpnAvailableInterfaces = availVpns,
            vpnKillSwitchActive = json.optBoolean("vpnKillSwitchActive", false),
            vpnClientsCount = json.optInt("vpnClientsCount", 0),
            wanApplied = json.optBoolean("wanApplied", false),
            wanMode = json.optString("wanMode").takeIf(String::isNotBlank),
            wanInterface = json.optString("wanInterface").takeIf(String::isNotBlank),
            wanDefaultInterface = json.optString("wanDefaultInterface").takeIf(String::isNotBlank),
            wanAvailable = availWans,
            wanFailoverActive = json.optBoolean("wanFailoverActive", false),
            wanPrimaryHealthy = json.optBoolean("wanPrimaryHealthy", true),
            wanLatencyMs = json.optLong("wanLatencyMs", 0L),
            wanFailCount = json.optInt("wanFailCount", 0),
            portForwardsApplied = json.optInt("portForwardsApplied", 0),
            staticRoutesApplied = json.optInt("staticRoutesApplied", 0),
            dhcpLeases = leases,
            dhcpServerActive = json.optBoolean("dhcpServerActive", false),
            dhcpMode = json.optString("dhcpMode").takeIf(String::isNotBlank),
            dhcpSubnet = json.optString("dhcpSubnet").takeIf(String::isNotBlank),
            dhcpGateway = json.optString("dhcpGateway").takeIf(String::isNotBlank),
            dhcpPoolRange = json.optString("dhcpPoolRange").takeIf(String::isNotBlank),
            dhcpReservationsCount = json.optInt("dhcpReservationsCount", 0),
            dhcpManagedLeasesCount = json.optInt("dhcpManagedLeasesCount", 0),
            wgKernelSupported = json.optBoolean("wgKernelSupported", false),
            wgActive = json.optBoolean("wgActive", false),
            wgRole = json.optString("wgRole").takeIf(String::isNotBlank),
            wgInterface = json.optString("wgInterface").takeIf(String::isNotBlank),
            wgPublicKey = json.optString("wgPublicKey").takeIf(String::isNotBlank),
            wgListenPort = json.optInt("wgListenPort", 0),
            wgPeers = wgPeers,
            openvpnBinaryAvailable = json.optBoolean("openvpnBinaryAvailable", false),
            openvpnProfileStored = json.optBoolean("openvpnProfileStored", false),
            openvpnActive = json.optBoolean("openvpnActive", false),
            portalActive = json.optBoolean("portalActive", false),
            portalPort = json.optInt("portalPort", 0),
            portalMode = json.optString("portalMode").takeIf(String::isNotBlank),
            portalSessionsCount = json.optInt("portalSessionsCount", 0),
            portalVouchersCount = json.optInt("portalVouchersCount", 0),
            portalSessions = portalSessions,
            lastError = json.optString("lastError").takeIf(String::isNotBlank),
            lastSyncAtMillis = json.optLong("lastSyncAtMillis", 0L),
        )
    }

    suspend fun read(): NetworkState? = withContext(Dispatchers.IO) {
        val output = runRootOutput(
            """
            echo __NET_CFG__
            [ -r '$CONFIG_PATH' ] && tr -d '\n' < '$CONFIG_PATH' || true
            echo
            echo __NET_STATUS__
            [ -r '$STATUS_PATH' ] && tr -d '\n' < '$STATUS_PATH' || true
            echo
            echo __PORTAL_STATE__
            [ -r '$BASE/portal_state.json' ] && tr -d '\n' < '$BASE/portal_state.json' || true
            echo
            echo __DONE__
            """.trimIndent(),
        ) ?: return@withContext null
        val cfgRaw = block(output, "__NET_CFG__", "__NET_STATUS__").trim()
        val statusRaw = block(output, "__NET_STATUS__", "__PORTAL_STATE__").trim()
        val portalStateRaw = block(output, "__PORTAL_STATE__", "__DONE__").trim()
        val cfgJson = cfgRaw.takeIf(String::isNotEmpty)?.let { runCatching { JSONObject(it) }.getOrNull() }
        val statusJson = statusRaw.takeIf(String::isNotEmpty)?.let { runCatching { JSONObject(it) }.getOrNull() }
        val voucherUses = mutableMapOf<String, Int>()
        portalStateRaw.takeIf(String::isNotEmpty)
            ?.let { runCatching { JSONObject(it).optJSONObject("voucherUses") }.getOrNull() }
            ?.let { usesObj ->
                usesObj.keys().forEach { code ->
                    voucherUses[code.uppercase().trim()] = usesObj.optInt(code, 0).coerceAtLeast(0)
                }
            }
        parseConfig(cfgJson).copy(status = parseStatus(statusJson).copy(portalVoucherUses = voucherUses))
    }

    suspend fun save(
        dns: DnsPolicy,
        firewall: FirewallPolicy,
        qos: QosPolicy = QosPolicy(),
        vpn: VpnPolicy = VpnPolicy(),
        wan: WanPolicy = WanPolicy(),
        portForwards: List<PortForwardRule> = emptyList(),
        staticRoutes: List<StaticRouteRule> = emptyList(),
        alerts: AlertPolicy = AlertPolicy(),
        groups: List<DeviceGroup> = emptyList(),
        dhcp: DhcpPolicy = DhcpPolicy(),
        wireguard: WireGuardPolicy? = null,
        openvpn: OpenVpnPolicy? = null,
        portal: PortalPolicy? = null,
    ): RateLimitResult = withContext(Dispatchers.IO) {
        if (!moduleReady()) return@withContext RateLimitResult(false, loc("Pocket Router Core module not found.", "Pocket Router Core modülü bulunamadı.", "未找到 Pocket Router Core 模块。"))
        val cleanedServer = dns.server.trim()
        if (dns.enabled && !isValidDnsIpv4(cleanedServer)) {
            return@withContext RateLimitResult(false, loc("Enter a valid IPv4 address for the active DNS policy.", "Etkin DNS politikası için geçerli bir IPv4 adresi gir.", "请为当前生效的 DNS 策略输入有效的 IPv4 地址。"))
        }
        if (cleanedServer.isNotEmpty() && !isValidDnsIpv4(cleanedServer)) {
            return@withContext RateLimitResult(false, loc("Invalid DNS IPv4 address.", "Geçersiz DNS IPv4 adresi.", "无效的 DNS IPv4 地址。"))
        }
        val cleanedClients = dns.clients.mapNotNull { entry ->
            val mac = entry.mac.lowercase()
            if (!macPattern.matches(mac) || entry.mode == DnsClientMode.INHERIT) return@mapNotNull null
            if (entry.mode == DnsClientMode.CUSTOM) {
                val ip = entry.server.trim()
                if (!isValidDnsIpv4(ip)) {
                    return@withContext RateLimitResult(false, loc("Enter a valid custom DNS IPv4 address for $mac.", "$mac için geçerli bir özel DNS IPv4 adresi gir.", "请为 $mac 输入有效的自定义 DNS IPv4 地址。"))
                }
                DnsClientOverride(mac, DnsClientMode.CUSTOM, ip)
            } else {
                DnsClientOverride(mac, DnsClientMode.BYPASS)
            }
        }
        val cleanedQosClients = qos.clients.mapNotNull { entry ->
            val mac = entry.mac.lowercase()
            if (!macPattern.matches(mac) || entry.priority == QosPriority.NORMAL) return@mapNotNull null
            QosClientOverride(mac, entry.priority)
        }.distinctBy { it.mac }.sortedBy { it.mac }
        val cleanedVpnIface = vpn.interfaceName.trim()
        if (cleanedVpnIface.isNotEmpty() && !cleanedVpnIface.matches(Regex("[a-zA-Z0-9_.-]{1,15}"))) {
            return@withContext RateLimitResult(false, loc("Invalid VPN interface name.", "Geçersiz VPN arayüz adı.", "无效的 VPN 接口名称。"))
        }
        val cleanedVpnClients = vpn.clients.mapNotNull { entry ->
            val mac = entry.mac.lowercase()
            if (!macPattern.matches(mac) || entry.action == VpnClientAction.INHERIT) return@mapNotNull null
            VpnClientOverride(mac, entry.action)
        }.distinctBy { it.mac }.sortedBy { it.mac }
        if (firewall.webPanelPort !in 1024..65535) {
            return@withContext RateLimitResult(false, loc("Web panel port must be between 1024 and 65535.", "Web paneli portu 1024–65535 arasında olmalı.", "Web 面板端口必须在 1024 到 65535 之间。"))
        }
        if (firewall.blockedPorts.any { it !in 1..65535 } || firewall.blockedPorts.distinct().size > MAX_BLOCKED_PORTS) {
            return@withContext RateLimitResult(false, loc("Up to $MAX_BLOCKED_PORTS valid ports (1–65535) can be blocked.", "En fazla $MAX_BLOCKED_PORTS adet geçerli port (1–65535) engellenebilir.", "最多可阻止 $MAX_BLOCKED_PORTS 个有效端口（1–65535）。"))
        }
        val cleanedWanIface = wan.interfaceName.trim()
        if (cleanedWanIface.isNotEmpty() && !cleanedWanIface.matches(Regex("[a-zA-Z0-9_.-]{1,15}"))) {
            return@withContext RateLimitResult(false, loc("Invalid WAN interface name.", "Geçersiz WAN arayüz adı.", "无效的 WAN 接口名称。"))
        }
        if (wan.mode == WanMode.CUSTOM && cleanedWanIface.isEmpty()) {
            return@withContext RateLimitResult(false, loc("Select an interface for custom WAN mode.", "Özel WAN modu için bir arayüz seç.", "请为自定义 WAN 模式选择接口。"))
        }
        val cleanedPf = portForwards.take(32).map { rule ->
            if (rule.externalPort !in 1..65535 || rule.targetPort !in 1..65535) {
                return@withContext RateLimitResult(false, loc("Port forwarding ports must be between 1 and 65535.", "Port yönlendirme portları 1–65535 arasında olmalı.", "端口转发端口必须在 1 到 65535 之间。"))
            }
            val ip = rule.targetIp.trim()
            val mac = rule.targetMac.lowercase().trim()
            if (ip.isNotEmpty() && !isValidTargetIp(ip)) {
                return@withContext RateLimitResult(false, loc("Invalid port forward target IP: $ip", "Port yönlendirme hedef IP geçersiz: $ip", "无效的端口转发目标 IP：$ip"))
            }
            if (mac.isNotEmpty() && !macPattern.matches(mac)) {
                return@withContext RateLimitResult(false, loc("Invalid port forward target MAC: $mac", "Port yönlendirme hedef MAC geçersiz: $mac", "无效的端口转发目标 MAC：$mac"))
            }
            if (ip.isEmpty() && mac.isEmpty()) {
                return@withContext RateLimitResult(false, loc("A target IP or MAC is required for port forwarding.", "Port yönlendirme için hedef IP veya MAC gerekli.", "端口转发需要目标 IP 或 MAC。"))
            }
            val src = rule.sourceInterface.trim()
            if (src.isNotEmpty() && !src.matches(Regex("[a-zA-Z0-9_.-]{1,15}"))) {
                return@withContext RateLimitResult(false, loc("Invalid source interface: $src", "Geçersiz kaynak arayüz: $src", "无效的源接口：$src"))
            }
            rule.copy(name = rule.name.trim().take(40), targetIp = ip, targetMac = mac, sourceInterface = src)
        }
        val cleanedSr = staticRoutes.take(32).map { route ->
            val dest = route.destination.trim()
            if (!isValidIpCidr(dest)) {
                return@withContext RateLimitResult(false, loc("Invalid static route CIDR: $dest", "Geçersiz statik rota CIDR: $dest", "无效的静态路由 CIDR：$dest"))
            }
            val destIsV6 = dest.contains(':')
            val gw = route.gateway.trim()
            if (gw.isNotEmpty() && !(if (destIsV6) isValidIpv6(gw) else isValidDnsIpv4(gw))) {
                return@withContext RateLimitResult(false, loc("Invalid or mismatched gateway: $gw", "Geçersiz veya uyumsuz ağ geçidi: $gw", "网关无效或不匹配：$gw"))
            }
            val iface = route.interfaceName.trim()
            if (iface.isNotEmpty() && !iface.matches(Regex("[a-zA-Z0-9_.-]{1,15}"))) {
                return@withContext RateLimitResult(false, loc("Invalid route interface: $iface", "Geçersiz rota arayüzü: $iface", "无效的路由接口：$iface"))
            }
            if (gw.isEmpty() && iface.isEmpty()) {
                return@withContext RateLimitResult(false, loc("A gateway or interface is required for route $dest.", "$dest rotası için ağ geçidi veya arayüz gerekli.", "路由 $dest 需要网关或接口。"))
            }
            route.copy(name = route.name.trim().take(40), destination = dest, gateway = gw, interfaceName = iface)
        }
        val cleanedWebhook = alerts.webhookUrl.trim()
        if (cleanedWebhook.isNotEmpty() && !cleanedWebhook.startsWith("https://") && !cleanedWebhook.startsWith("http://")) {
            return@withContext RateLimitResult(false, loc("Webhook URL must start with http:// or https://.", "Webhook URL http:// veya https:// ile başlamalı.", "Webhook URL 必须以 http:// 或 https:// 开头。"))
        }
        val cleanedAllowlistClients = firewall.allowlistClients.mapNotNull { raw ->
            raw.lowercase().trim().takeIf { macPattern.matches(it) }
        }.distinct().sorted()
        val cleanedFwRules = firewall.rules.take(MAX_FIREWALL_RULES).map { rule ->
            val mac = rule.mac.lowercase().trim()
            if (mac.isNotEmpty() && !macPattern.matches(mac)) {
                return@withContext RateLimitResult(false, loc("Invalid firewall rule MAC: $mac", "Güvenlik duvarı kuralı MAC geçersiz: $mac", "无效的防火墙规则 MAC：$mac"))
            }
            val dest = rule.dest.trim()
            if (dest.isNotEmpty() && !isValidFirewallDest(dest)) {
                return@withContext RateLimitResult(false, loc("Invalid destination IP/CIDR: $dest", "Geçersiz hedef IP/CIDR: $dest", "无效的目标 IP/CIDR：$dest"))
            }
            val port = rule.port.trim()
            if (port.isNotEmpty()) {
                if (rule.protocol != FirewallProtocol.TCP && rule.protocol != FirewallProtocol.UDP && rule.protocol != FirewallProtocol.BOTH) {
                    return@withContext RateLimitResult(false, loc("Protocol must be TCP, UDP, or TCP+UDP when specifying a port.", "Port belirtmek için protokol TCP, UDP veya TCP+UDP olmalı.", "指定端口时，协议必须为 TCP、UDP 或 TCP+UDP。"))
                }
                if (!isValidFirewallPortSpec(port)) {
                    return@withContext RateLimitResult(false, loc("Invalid port or range: $port", "Geçersiz port veya aralık: $port", "无效的端口或范围：$port"))
                }
            }
            if (mac.isEmpty() && dest.isEmpty() && port.isEmpty() && rule.protocol == FirewallProtocol.ANY) {
                return@withContext RateLimitResult(false, loc("Firewall rule must include at least one selector (device, destination, port, or protocol).", "Güvenlik duvarı kuralı en az bir seçici (cihaz, hedef, port veya protokol) içermeli.", "防火墙规则必须至少包含一个选择器（设备、目标、端口或协议）。"))
            }
            rule.copy(name = rule.name.trim().take(40), mac = mac, dest = dest, port = port)
        }
        val seenGroupIds = mutableSetOf<String>()
        val seenGroupMacs = mutableSetOf<String>()
        val cleanedGroups = groups.take(MAX_DEVICE_GROUPS).mapNotNull { group ->
            val id = group.id.lowercase().trim()
            if (!isValidGroupId(id)) {
                return@withContext RateLimitResult(false, loc("Invalid group ID: $id", "Geçersiz grup kimliği: $id", "无效的分组 ID：$id"))
            }
            if (!seenGroupIds.add(id)) return@mapNotNull null
            val dnsServer = group.dnsServer.trim()
            if (group.dnsMode == DnsClientMode.CUSTOM && !isValidDnsIpv4(dnsServer)) {
                return@withContext RateLimitResult(false, loc("Enter a valid DNS IPv4 for group ${group.name}.", "${group.name} grubu için geçerli bir DNS IPv4 gir.", "请输入分组 ${group.name} 的有效 DNS IPv4。"))
            }
            if (group.forceSafeSearch && group.dnsMode != DnsClientMode.INHERIT) {
                return@withContext RateLimitResult(false, loc("Force SafeSearch for group ${group.name} requires Inherit DNS mode.", "${group.name} grubunda SafeSearch Zorla için DNS modu Miras olmalıdır.", "分组 ${group.name} 的强制安全搜索需要继承 DNS 模式。"))
            }
            if (hasConflictingGroupSafeSearch(group)) {
                return@withContext RateLimitResult(
                    false,
                    loc(
                        "Cannot combine Bypass SafeSearch and Force SafeSearch for group ${group.name}.",
                        "${group.name} grubunda SafeSearch Muaf ve SafeSearch Zorla birlikte seçilemez.",
                        "不能在分组 ${group.name} 中同时启用跳过安全搜索和强制安全搜索。",
                    ),
                )
            }
            val members = group.members.mapNotNull { raw ->
                val m = raw.lowercase().trim()
                if (!macPattern.matches(m) || !seenGroupMacs.add(m)) null else m
            }.sorted().take(MAX_GROUP_MEMBERS)
            group.copy(
                id = id,
                name = group.name.trim().ifBlank { id }.take(32),
                members = members,
                downMbps = group.downMbps.coerceIn(0L, 1000L),
                upMbps = group.upMbps.coerceIn(0L, 1000L),
                dnsServer = if (group.dnsMode == DnsClientMode.CUSTOM) dnsServer else "",
                extraCategories = group.extraCategories.map { it.lowercase().trim() }.filter { it.isNotEmpty() }.distinct().sorted(),
                disabledCategories = group.disabledCategories.map { it.lowercase().trim() }.filter { it.isNotEmpty() }.distinct().sorted(),
            )
        }
        val forcedSafeSearchMembers = mutableMapOf<String, String>()
        cleanedGroups.filter { it.forceSafeSearch }.forEach { grp ->
            grp.members.forEach { mac -> forcedSafeSearchMembers[mac] = grp.name }
        }
        for (clientRule in cleanedClients) {
            if (clientRule.mode != DnsClientMode.INHERIT) {
                val grpName = forcedSafeSearchMembers[clientRule.mac]
                if (grpName != null) {
                    return@withContext RateLimitResult(
                        false,
                        loc(
                            "Group $grpName enforces SafeSearch, so ${clientRule.mac} must use Inherit DNS mode.",
                            "$grpName grubu SafeSearch zorunlu kıldığı için ${clientRule.mac} cihazı Miras DNS modunda olmalıdır.",
                            "分组 $grpName 强制启用安全搜索，因此 ${clientRule.mac} 必须使用继承 DNS 模式。",
                        ),
                    )
                }
            }
        }
        val cleanedBlocklists = dns.filter.blocklists.take(8).map { bl ->
            val blId = bl.id.lowercase().trim()
            val blUrl = bl.url.trim()
            if (!blId.matches(Regex("^[a-z0-9_-]{1,32}$")) || !isValidBlocklistUrl(blUrl)) {
                return@withContext RateLimitResult(false, loc("Blocklist URL must be a public https:// address (no localhost/.local/.lan or private IPs).", "Blok listesi URL'si genel bir https:// adresi olmalı (localhost/.local/.lan veya özel IP kabul edilmez).", "拦截列表 URL 必须是公网 https:// 地址（不允许 localhost/.local/.lan 或私网 IP）。"))
            }
            bl.copy(id = blId, name = bl.name.trim().ifBlank { blId }.take(40), url = blUrl)
        }.distinctBy { it.id }
        val cleanedClientPolicies = dns.filter.clientPolicies.take(MAX_DNS_CLIENT_POLICIES).mapNotNull { cp ->
            val mac = cp.mac.lowercase().trim()
            if (!macPattern.matches(mac)) null
            else cp.copy(
                mac = mac,
                extraCategories = cp.extraCategories.map { it.lowercase().trim() }.filter { it.isNotEmpty() }.distinct().sorted(),
                disabledCategories = cp.disabledCategories.map { it.lowercase().trim() }.filter { it.isNotEmpty() }.distinct().sorted(),
            )
        }.distinctBy { it.mac }
        for (cp in cleanedClientPolicies) {
            if (cp.bypassAdBlock && cp.forceAdBlock) {
                return@withContext RateLimitResult(
                    false,
                    loc(
                        "Cannot combine Bypass AdBlock and Force AdBlock on ${cp.mac}.",
                        "${cp.mac} cihazında AdBlock Muaf ve AdBlock Zorla birlikte seçilemez.",
                        "不能在 ${cp.mac} 上同时选择跳过 AdBlock 和强制 AdBlock。",
                    ),
                )
            }
            if (cp.bypassSafeSearch && cp.forceSafeSearch) {
                return@withContext RateLimitResult(
                    false,
                    loc(
                        "Cannot combine Bypass SafeSearch and Force SafeSearch on ${cp.mac}.",
                        "${cp.mac} cihazında SafeSearch Muaf ve SafeSearch Zorla birlikte seçilemez.",
                        "不能在 ${cp.mac} 上同时选择跳过安全搜索和强制安全搜索。",
                    ),
                )
            }
            if (cp.bypassSafeSearch) {
                val grpName = forcedSafeSearchMembers[cp.mac]
                if (grpName != null) {
                    return@withContext RateLimitResult(
                        false,
                        loc(
                            "Group $grpName enforces SafeSearch; cannot enable Bypass SafeSearch on ${cp.mac}.",
                            "$grpName grubu SafeSearch zorunlu kıldığı için ${cp.mac} cihazında SafeSearch Muaf seçilemez.",
                            "分组 $grpName 强制启用安全搜索，不能对 ${cp.mac} 开启跳过安全搜索。",
                        ),
                    )
                }
            }
        }
        val effectiveNonInheritDns = mutableMapOf<String, DnsClientMode>()
        cleanedClients.filter { it.mode != DnsClientMode.INHERIT }.forEach { effectiveNonInheritDns[it.mac] = it.mode }
        cleanedGroups.filter { it.dnsMode != DnsClientMode.INHERIT }.forEach { grp ->
            grp.members.forEach { mac -> effectiveNonInheritDns.putIfAbsent(mac, grp.dnsMode) }
        }
        val forcedSafeSearchMacs = (forcedSafeSearchMembers.keys + cleanedClientPolicies.filter { it.forceSafeSearch }.map { it.mac }).toSet()
        for (mac in forcedSafeSearchMacs) {
            val mode = effectiveNonInheritDns[mac]
            if (mode != null) {
                return@withContext RateLimitResult(
                    false,
                    loc(
                        "Force SafeSearch on $mac requires Inherit DNS mode (effective DNS is ${mode.key}).",
                        "$mac cihazında SafeSearch Zorla için etkin DNS modu Miras olmalıdır (şu an: ${mode.key}).",
                        "$mac 上的强制安全搜索要求有效 DNS 模式为继承（当前：${mode.key}）。",
                    ),
                )
            }
        }
        val cleanedDhcpSubnet = dhcp.customSubnet.trim()
        if (cleanedDhcpSubnet.isNotEmpty() && !isValidHostIpv4Cidr(cleanedDhcpSubnet)) {
            return@withContext RateLimitResult(false, loc("Custom subnet must be a valid IPv4 CIDR (/16–/30), e.g. 192.168.50.1/24.", "Özel alt ağ geçerli bir IPv4 CIDR (/16–/30) olmalı (ör. 192.168.50.1/24).", "自定义子网必须是有效的 IPv4 CIDR（/16–/30），例如 192.168.50.1/24。"))
        }
        val cleanedPoolStart = dhcp.poolStart.trim()
        val cleanedPoolEnd = dhcp.poolEnd.trim()
        if (cleanedPoolStart.isNotEmpty() && !isValidDnsIpv4(cleanedPoolStart)) {
            return@withContext RateLimitResult(false, loc("Invalid DHCP pool start: $cleanedPoolStart", "Geçersiz DHCP havuz başlangıcı: $cleanedPoolStart", "无效的 DHCP 地址池起始值：$cleanedPoolStart"))
        }
        if (cleanedPoolEnd.isNotEmpty() && !isValidDnsIpv4(cleanedPoolEnd)) {
            return@withContext RateLimitResult(false, loc("Invalid DHCP pool end: $cleanedPoolEnd", "Geçersiz DHCP havuz bitişi: $cleanedPoolEnd", "无效的 DHCP 地址池结束值：$cleanedPoolEnd"))
        }
        val cleanedDhcpDns = dhcp.dnsServer.trim()
        if (cleanedDhcpDns.isNotEmpty() && !isValidDnsIpv4(cleanedDhcpDns)) {
            return@withContext RateLimitResult(false, loc("Invalid DHCP DNS server: $cleanedDhcpDns", "Geçersiz DHCP DNS sunucusu: $cleanedDhcpDns", "无效的 DHCP DNS 服务器：$cleanedDhcpDns"))
        }
        val seenResMacs = mutableSetOf<String>()
        val seenResIps = mutableSetOf<String>()
        val cleanedReservations = dhcp.reservations.take(MAX_DHCP_RESERVATIONS).mapNotNull { r ->
            val m = r.mac.lowercase().trim()
            val ip = r.ipv4.trim()
            if (!macPattern.matches(m)) return@withContext RateLimitResult(false, loc("Invalid DHCP reservation MAC: $m", "Geçersiz DHCP rezervasyon MAC: $m", "无效的 DHCP 保留 MAC：$m"))
            if (!isValidDnsIpv4(ip)) return@withContext RateLimitResult(false, loc("Invalid DHCP reservation IPv4: $ip", "Geçersiz DHCP rezervasyon IPv4: $ip", "无效的 DHCP 保留 IPv4：$ip"))
            if (!seenResMacs.add(m)) return@mapNotNull null
            if (!seenResIps.add(ip)) return@withContext RateLimitResult(false, loc("The same IPv4 cannot be reserved for multiple devices: $ip", "Aynı IPv4 birden fazla cihaza rezerve edilemez: $ip", "同一 IPv4 不能保留给多个设备：$ip"))
            r.copy(mac = m, ipv4 = ip, hostname = r.hostname.trim().take(32))
        }.sortedBy { it.mac }
        val existingForWg = if (wireguard == null || openvpn == null || portal == null) read() ?: NetworkState() else null
        val effWg = wireguard ?: existingForWg?.wireguard ?: WireGuardPolicy()
        val effOvpn = openvpn ?: existingForWg?.openvpn ?: OpenVpnPolicy()
        val effPortal = portal ?: existingForWg?.portal ?: PortalPolicy()
        if (effWg.enabled && !isValidWgKey32(effWg.privateKey)) {
            return@withContext RateLimitResult(false, loc("A valid private key is required for enabled WireGuard.", "Etkin WireGuard için geçerli bir özel anahtar gerekli.", "启用 WireGuard 时需要有效的私钥。"))
        }
        val wgAddrs = effWg.address.split(',').map(String::trim).filter(String::isNotEmpty)
        if (effWg.enabled && (wgAddrs.isEmpty() || wgAddrs.any { !isValidIpCidr(it) })) {
            return@withContext RateLimitResult(false, loc("A valid tunnel IP/CIDR address is required for enabled WireGuard.", "Etkin WireGuard için geçerli tünel IP/CIDR adresi gerekli.", "启用 WireGuard 时需要有效的隧道 IP/CIDR 地址。"))
        }
        val payload = NetworkState(
            dns = dns.copy(
                server = cleanedServer,
                clients = cleanedClients,
                filter = dns.filter.copy(
                    blocklists = cleanedBlocklists,
                    clientPolicies = cleanedClientPolicies,
                ),
            ),
            firewall = firewall.copy(
                blockedPorts = firewall.blockedPorts.distinct().sorted(),
                allowlistClients = cleanedAllowlistClients,
                synRatePerSec = firewall.synRatePerSec.coerceIn(5, 500),
                synBurst = firewall.synBurst.coerceIn(10, 1000),
                rules = cleanedFwRules,
            ),
            qos = qos.copy(clients = cleanedQosClients),
            vpn = vpn.copy(interfaceName = cleanedVpnIface, clients = cleanedVpnClients),
            wan = wan.copy(interfaceName = cleanedWanIface),
            portForwards = cleanedPf,
            staticRoutes = cleanedSr,
            alerts = alerts.copy(webhookUrl = cleanedWebhook),
            groups = cleanedGroups,
            dhcp = dhcp.copy(
                customSubnet = cleanedDhcpSubnet,
                poolStart = cleanedPoolStart,
                poolEnd = cleanedPoolEnd,
                leaseSeconds = dhcp.leaseSeconds.coerceIn(300, 86400),
                dnsServer = cleanedDhcpDns,
                reservations = cleanedReservations,
            ),
            wireguard = effWg.copy(
                iface = effWg.iface.trim().ifBlank { DEFAULT_WG_IFACE },
                address = wgAddrs.joinToString(", "),
                listenPort = effWg.listenPort.coerceIn(0, 65535),
                mtu = effWg.mtu.let { if (it == 0) 0 else it.coerceIn(1280, 1500) },
                peers = effWg.peers.take(MAX_WG_PEERS),
            ),
            openvpn = effOvpn,
            portal = effPortal,
        ).toConfigJson().toString()
        val output = runRootOutput(
            """
            set -eu
            printf '%s\n' ${shellQuote(payload)} > '$CONFIG_PATH.tmp'
            chmod 600 '$CONFIG_PATH.tmp'
            mv '$CONFIG_PATH.tmp' '$CONFIG_PATH'
            echo __NET_SAVED__
            """.trimIndent(),
        )
        if (output?.contains("__NET_SAVED__") == true) {
            RateLimitResult(true, loc("Network policy saved.", "Ağ politikası kaydedildi.", "网络策略已保存。"))
        } else {
            RateLimitResult(false, loc("Could not save network policy.", "Ağ politikası kaydedilemedi.", "无法保存网络策略。"))
        }
    }

    suspend fun setClientDns(override: DnsClientOverride): RateLimitResult = withContext(Dispatchers.IO) {
        val mac = override.mac.lowercase()
        if (!macPattern.matches(mac)) return@withContext RateLimitResult(false, loc("Invalid MAC address.", "Geçersiz MAC adresi.", "无效的 MAC 地址。"))
        if (override.mode == DnsClientMode.CUSTOM && !isValidDnsIpv4(override.server)) {
            return@withContext RateLimitResult(false, loc("Enter a valid IPv4 address for custom DNS.", "Özel DNS için geçerli bir IPv4 adresi gir.", "请输入自定义 DNS 的有效 IPv4 地址。"))
        }
        val current = read() ?: NetworkState()
        val remaining = current.dns.clients.filterNot { it.mac.equals(mac, ignoreCase = true) }
        val updated = if (override.mode == DnsClientMode.INHERIT) {
            remaining
        } else {
            remaining + override.copy(mac = mac, server = override.server.trim())
        }
        val result = save(current.dns.copy(clients = updated), current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, current.dhcp)
        if (result.success) RateLimitResult(true, loc("Device DNS policy updated.", "Cihaz DNS politikası güncellendi.", "设备 DNS 策略已更新。")) else result
    }

    suspend fun setClientDnsFilterPolicy(
        macAddress: String,
        policy: DnsClientFilterPolicy?,
    ): RateLimitResult = withContext(Dispatchers.IO) {
        val mac = macAddress.lowercase()
        if (!macPattern.matches(mac)) {
            return@withContext RateLimitResult(false, loc("Invalid MAC address.", "Geçersiz MAC adresi.", "无效的 MAC 地址。"))
        }
        val current = read() ?: NetworkState()
        val remaining = current.dns.filter.clientPolicies.filterNot { it.mac.equals(mac, ignoreCase = true) }
        val isRemoval = policy == null || (
            !policy.bypassAdBlock &&
                !policy.forceAdBlock &&
                !policy.forceSafeSearch &&
                !policy.bypassSafeSearch &&
                policy.extraCategories.isEmpty() &&
                policy.disabledCategories.isEmpty()
            )
        if (policy == null || isRemoval) {
            val result = save(
                current.dns.copy(filter = current.dns.filter.copy(clientPolicies = remaining)),
                current.firewall,
                current.qos,
                current.vpn,
                current.wan,
                current.portForwards,
                current.staticRoutes,
                current.alerts,
                current.groups,
                current.dhcp,
            )
            return@withContext if (result.success) {
                RateLimitResult(true, loc("Device AdBlock exception removed.", "Cihaz AdBlock istisnası kaldırıldı.", "已移除设备 AdBlock 例外。"))
            } else {
                result
            }
        }
        if (remaining.size >= MAX_DNS_CLIENT_POLICIES) {
            return@withContext RateLimitResult(
                false,
                loc(
                    "Device policy limit reached ($MAX_DNS_CLIENT_POLICIES). Remove one before adding another.",
                    "Cihaz kuralı sınırına ($MAX_DNS_CLIENT_POLICIES) ulaşıldı. Yeni bir kural eklemeden önce birini kaldır.",
                    "设备规则已达上限（$MAX_DNS_CLIENT_POLICIES 条）。请先删除一条再添加。",
                ),
            )
        }
        val updated = (remaining + policy.copy(mac = mac)).sortedBy { it.mac }
        val result = save(
            current.dns.copy(filter = current.dns.filter.copy(clientPolicies = updated)),
            current.firewall,
            current.qos,
            current.vpn,
            current.wan,
            current.portForwards,
            current.staticRoutes,
            current.alerts,
            current.groups,
            current.dhcp,
        )
        if (result.success) {
            RateLimitResult(true, loc("Device AdBlock exception saved.", "Cihaz AdBlock istisnası kaydedildi.", "已保存设备 AdBlock 例外。"))
        } else {
            result
        }
    }

    suspend fun setClientQos(macAddress: String, priority: QosPriority): RateLimitResult = withContext(Dispatchers.IO) {
        val mac = macAddress.lowercase()
        if (!macPattern.matches(mac)) return@withContext RateLimitResult(false, loc("Invalid MAC address.", "Geçersiz MAC adresi.", "无效的 MAC 地址。"))
        val current = read() ?: NetworkState()
        val remaining = current.qos.clients.filterNot { it.mac.equals(mac, ignoreCase = true) }
        val updated = if (priority == QosPriority.NORMAL) {
            remaining
        } else {
            remaining + QosClientOverride(mac, priority)
        }
        val result = save(current.dns, current.firewall, current.qos.copy(clients = updated), current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, current.dhcp)
        if (result.success) RateLimitResult(true, loc("Device QoS priority updated.", "Cihaz QoS önceliği güncellendi.", "设备 QoS 优先级已更新。")) else result
    }

    suspend fun setClientVpn(macAddress: String, action: VpnClientAction): RateLimitResult = withContext(Dispatchers.IO) {
        val mac = macAddress.lowercase()
        if (!macPattern.matches(mac)) return@withContext RateLimitResult(false, loc("Invalid MAC address.", "Geçersiz MAC adresi.", "无效的 MAC 地址。"))
        val current = read() ?: NetworkState()
        val remaining = current.vpn.clients.filterNot { it.mac.equals(mac, ignoreCase = true) }
        val updated = if (action == VpnClientAction.INHERIT) {
            remaining
        } else {
            remaining + VpnClientOverride(mac, action)
        }
        val result = save(current.dns, current.firewall, current.qos, current.vpn.copy(clients = updated), current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, current.dhcp)
        if (result.success) RateLimitResult(true, loc("Device VPN policy updated.", "Cihaz VPN politikası güncellendi.", "设备 VPN 策略已更新。")) else result
    }

    suspend fun savePortForwards(rules: List<PortForwardRule>): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, rules, current.staticRoutes, current.alerts, current.groups, current.dhcp)
        if (res.success) RateLimitResult(true, loc("Port forwarding rules saved.", "Port yönlendirme kuralları kaydedildi.", "端口转发规则已保存。")) else res
    }

    suspend fun saveStaticRoutes(rules: List<StaticRouteRule>): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, rules, current.alerts, current.groups, current.dhcp)
        if (res.success) RateLimitResult(true, loc("Static routes saved.", "Statik rotalar kaydedildi.", "静态路由已保存。")) else res
    }

    suspend fun saveAlerts(alerts: AlertPolicy): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, alerts, current.groups, current.dhcp)
        if (res.success) RateLimitResult(true, loc("Alert settings saved.", "Bildirim ayarları kaydedildi.", "告警设置已保存。")) else res
    }

    fun mergeRestoredFirewallRule(
        firewall: FirewallPolicy,
        rule: FirewallRule,
        insertIndex: Int,
        expectedOccurrences: Int = 1,
    ): FirewallPolicy {
        val mergedRules = firewall.rules.toMutableList().apply {
            if (count { it == rule } < expectedOccurrences) {
                add(insertIndex.coerceIn(0, size), rule)
            }
        }
        return firewall.copy(rules = mergedRules)
    }

    suspend fun saveFirewall(firewall: FirewallPolicy): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(current.dns, firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, current.dhcp)
        if (res.success) RateLimitResult(true, loc("Firewall rules saved.", "Güvenlik duvarı kuralları kaydedildi.", "防火墙规则已保存。")) else res
    }

    suspend fun restoreFirewallRule(
        rule: FirewallRule,
        insertIndex: Int,
        expectedOccurrences: Int = 1,
    ): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: return@withContext RateLimitResult(
            false,
            loc("Could not read network configuration.", "Ağ yapılandırması okunamadı.", "无法读取网络配置。"),
        )
        val updatedFw = mergeRestoredFirewallRule(current.firewall, rule, insertIndex, expectedOccurrences)
        if (updatedFw.rules.size > MAX_FIREWALL_RULES) {
            return@withContext RateLimitResult(
                false,
                loc(
                    "Firewall rule limit reached. Remove a rule before restoring.",
                    "Güvenlik duvarı kuralı sınırına ulaşıldı. Geri yüklemeden önce bir kural silin.",
                    "防火墙规则已达上限。恢复前请先删除一条规则。",
                ),
            )
        }
        if (updatedFw.rules.size == current.firewall.rules.size) {
            return@withContext RateLimitResult(
                false,
                loc("Firewall rule is already present.", "Güvenlik duvarı kuralı zaten mevcut.", "防火墙规则已存在。"),
            )
        }
        val res = save(current.dns, updatedFw, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, current.dhcp)
        if (res.success) RateLimitResult(true, loc("Firewall rule restored.", "Güvenlik duvarı kuralı geri alındı.", "防火墙规则已恢复。")) else res
    }

    suspend fun saveGroups(groups: List<DeviceGroup>): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, groups, current.dhcp)
        if (res.success) RateLimitResult(true, loc("Device groups saved.", "Cihaz grupları kaydedildi.", "设备分组已保存。")) else res
    }

    suspend fun saveDhcp(dhcp: DhcpPolicy): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, dhcp, current.wireguard, current.openvpn)
        if (res.success) RateLimitResult(true, loc("DHCP settings saved.", "DHCP ayarları kaydedildi.", "DHCP 设置已保存。")) else res
    }

    suspend fun saveWireGuard(policy: WireGuardPolicy, keepExistingKeyIfBlank: Boolean = true): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val effKey = if (policy.privateKey.isBlank() && keepExistingKeyIfBlank) current.wireguard.privateKey else policy.privateKey.trim()
        val updated = policy.copy(privateKey = effKey)
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, current.dhcp, updated, current.openvpn)
        if (res.success) RateLimitResult(true, if (updated.enabled) loc("WireGuard configuration saved.", "WireGuard yapılandırması kaydedildi.", "WireGuard 配置已保存。") else loc("WireGuard disabled.", "WireGuard kapatıldı.", "WireGuard 已停用。")) else res
    }

    fun ipv4ToLong(raw: String): Long? {
        val trimmed = raw.trim()
        val parts = trimmed.split('.')
        if (parts.size != 4) return null
        var acc = 0L
        for (p in parts) {
            if (p.isEmpty() || p.length > 3 || !p.all(Char::isDigit)) return null
            val n = p.toIntOrNull() ?: return null
            if (n !in 0..255) return null
            acc = (acc shl 8) or n.toLong()
        }
        return acc
    }

    fun validateDhcpPool(customSubnet: String, poolStart: String, poolEnd: String): String? {
        val ps = poolStart.trim()
        val pe = poolEnd.trim()
        if (ps.isEmpty() && pe.isEmpty()) return null
        if (ps.isEmpty() || pe.isEmpty()) {
            return loc("Enter both pool start and pool end IPv4 addresses.", "Havuz başlangıç ve bitiş IPv4 adreslerini birlikte girin.", "请同时填写地址池起始和结束 IPv4 地址。")
        }
        val psLong = ipv4ToLong(ps) ?: return loc("Invalid pool start IPv4.", "Havuz başlangıç IPv4 geçersiz.", "地址池起始 IPv4 无效。")
        val peLong = ipv4ToLong(pe) ?: return loc("Invalid pool end IPv4.", "Havuz bitiş IPv4 geçersiz.", "地址池结束 IPv4 无效。")
        if (psLong > peLong) {
            return loc("Pool start IP cannot be greater than pool end IP.", "Havuz başlangıç IP adresi bitiş IP adresinden büyük olamaz.", "地址池起始 IP 不能大于结束 IP。")
        }
        val sub = customSubnet.trim()
        if (sub.isNotEmpty() && isValidHostIpv4Cidr(sub)) {
            val slash = sub.indexOf('/')
            val gwIp = sub.substring(0, slash)
            val prefix = sub.substring(slash + 1).toIntOrNull() ?: return null
            val gwLong = ipv4ToLong(gwIp) ?: return null
            val mask = if (prefix == 0) 0L else ((0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL)
            val netAddr = gwLong and mask
            val bcastAddr = (netAddr or (mask.inv() and 0xFFFFFFFFL)) and 0xFFFFFFFFL
            fun inSub(ip: Long): Boolean = (ip and mask) == netAddr && ip != netAddr && ip != bcastAddr && ip != gwLong
            if (!inSub(psLong) || !inSub(peLong)) {
                return loc(
                    "Pool range must fall inside $sub and not use gateway IP ($gwIp).",
                    "Havuz aralığı $sub alt ağı içinde olmalı ve ağ geçidi IP'sini ($gwIp) kullanmamalıdır.",
                    "地址池范围必须位于 $sub 内，且不能使用网关 IP（$gwIp）。",
                )
            }
        }
        return null
    }

    fun isValidDnsUpstreamUrl(mode: DnsUpstreamMode, raw: String): Boolean {
        val s = raw.trim()
        if (s.isEmpty()) return true
        if (s.length > 256 || s.any(Char::isWhitespace)) return false
        return when (mode) {
            DnsUpstreamMode.DOH -> {
                if (!s.startsWith("https://")) return false
                val uri = runCatching { java.net.URI(s) }.getOrNull() ?: return false
                uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
            }
            DnsUpstreamMode.DOT -> {
                val clean = s.removePrefix("tls://")
                if (clean.isEmpty()) return false
                val hostPort = clean.split(':')
                if (hostPort.size > 2) return false
                val host = hostPort[0]
                val portOk = hostPort.size == 1 || (hostPort[1].toIntOrNull() in 1..65535)
                val hostOk = isValidDnsIpv4(host) || Regex("^[a-zA-Z0-9.-]{1,120}$").matches(host) && host.contains('.')
                hostOk && portOk
            }
            DnsUpstreamMode.UDP -> {
                val parts = s.split(':')
                if (parts.size > 2) return false
                val portOk = parts.size == 1 || (parts[1].toIntOrNull() in 1..65535)
                isValidDnsIpv4(parts[0]) && portOk
            }
        }
    }

    fun portSpecMatchesPort(ports: List<Int>, targetPort: Int): Boolean =
        targetPort > 0 && targetPort in ports

    suspend fun saveOpenVpn(policy: OpenVpnPolicy, rawContent: String? = null): RateLimitResult = withContext(Dispatchers.IO) {
        var updated = policy
        if (!rawContent.isNullOrBlank()) {
            val parsed = sanitizeOpenVpnText(rawContent).getOrElse {
                return@withContext RateLimitResult(false, it.message ?: loc("Invalid .ovpn file.", "Geçersiz .ovpn dosyası.", "无效的 .ovpn 文件。"))
            }
            val written = runRootOutput(
                """
                set -eu
                printf '%s' ${shellQuote(parsed.cleaned)} > '$OPENVPN_PROFILE_PATH.tmp'
                chmod 600 '$OPENVPN_PROFILE_PATH.tmp'
                mv '$OPENVPN_PROFILE_PATH.tmp' '$OPENVPN_PROFILE_PATH'
                echo __OVPN_SAVED__
                """.trimIndent(),
            )
            if (written?.contains("__OVPN_SAVED__") != true) {
                return@withContext RateLimitResult(false, loc("Could not write .ovpn profile.", ".ovpn profili yazılamadı.", "无法写入 .ovpn 配置。"))
            }
            updated = updated.copy(
                remote = parsed.remote.ifBlank { updated.remote },
                proto = parsed.proto.ifBlank { updated.proto },
                port = parsed.port,
            )
        } else if (updated.enabled) {
            val exists = runRootOutput("[ -s '$OPENVPN_PROFILE_PATH' ] && echo __YES__ || true")?.contains("__YES__") == true
            if (!exists) {
                return@withContext RateLimitResult(false, loc("Import or paste an .ovpn profile first.", "Önce bir .ovpn profili içe aktarın veya yapıştırın.", "请先导入或粘贴 .ovpn 配置文件。"))
            }
        }
        val current = read() ?: NetworkState()
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, current.dhcp, current.wireguard, updated)
        if (res.success) {
            val msg = when {
                !rawContent.isNullOrBlank() -> loc("OpenVPN profile saved.", "OpenVPN profili kaydedildi.", "OpenVPN 配置已保存。")
                updated.enabled -> loc("OpenVPN enabled.", "OpenVPN etkinleştirildi.", "OpenVPN 已启用。")
                else -> loc("OpenVPN disabled.", "OpenVPN kapatıldı.", "OpenVPN 已停用。")
            }
            RateLimitResult(true, msg)
        } else res
    }

    suspend fun deleteOpenVpnProfile(): RateLimitResult = withContext(Dispatchers.IO) {
        val token = ConntrackManager.readToken()
        if (!token.isNullOrBlank()) {
            val apiResult: RateLimitResult? = try {
                val conn = (URL("$POCKETD_BASE_URL/api/vpn/openvpn/delete").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 2500
                    readTimeout = 4000
                    setRequestProperty(POCKETD_TOKEN_HEADER, token)
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                }
                try {
                    conn.outputStream.use { it.write("{}".toByteArray(StandardCharsets.UTF_8)) }
                    val code = conn.responseCode
                    if (code in 200..299) {
                        RateLimitResult(true, loc("OpenVPN profile deleted.", "OpenVPN profili silindi.", "OpenVPN 配置已删除。"))
                    } else {
                        val errBody = conn.errorStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                        val errMsg = runCatching { JSONObject(errBody).optString("error") }.getOrNull()?.takeIf(String::isNotBlank)
                            ?: loc("Failed to delete OpenVPN profile (HTTP $code).", "OpenVPN profili silinemedi (HTTP $code).", "删除 OpenVPN 配置失败（HTTP $code）。")
                        RateLimitResult(false, errMsg)
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (_: java.io.IOException) {
                null
            }
            if (apiResult != null) return@withContext apiResult
        }
        runRootOutput("pkill -f '[o]penvpn.*pocket-router' 2>/dev/null || true")
        val rmOut = runRootOutput("rm -f '$OPENVPN_PROFILE_PATH' '$BASE/openvpn.pid' 2>/dev/null || true; [ ! -e '$OPENVPN_PROFILE_PATH' ] && echo __GONE__ || true")
        if (rmOut?.contains("__GONE__") != true) {
            return@withContext RateLimitResult(false, loc("Could not remove OpenVPN profile file.", "OpenVPN profil dosyası silinemedi.", "无法删除 OpenVPN 配置文件。"))
        }
        val current = read() ?: return@withContext RateLimitResult(false, loc("Could not read network configuration.", "Ağ yapılandırması okunamadı.", "无法读取网络配置。"))
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, current.dhcp, current.wireguard, OpenVpnPolicy())
        if (res.success) RateLimitResult(true, loc("OpenVPN profile deleted.", "OpenVPN profili silindi.", "OpenVPN 配置已删除。")) else res
    }

    suspend fun savePortal(portal: PortalPolicy): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(
            current.dns, current.firewall, current.qos, current.vpn, current.wan,
            current.portForwards, current.staticRoutes, current.alerts, current.groups,
            current.dhcp, current.wireguard, current.openvpn, portal,
        )
        if (res.success) RateLimitResult(true, if (portal.enabled) loc("Captive portal settings saved.", "Captive portal ayarları kaydedildi.", "认证门户设置已保存。") else loc("Captive portal disabled.", "Captive portal kapatıldı.", "认证门户已停用。")) else res
    }

    suspend fun grantPortalSession(mac: String, durationMinutes: Int): RateLimitResult = withContext(Dispatchers.IO) {
        val token = ConntrackManager.readToken() ?: return@withContext RateLimitResult(false, loc("Could not read API token.", "API anahtarı okunamadı.", "无法读取 API 令牌。"))
        val norm = mac.lowercase().trim()
        if (!macPattern.matches(norm)) return@withContext RateLimitResult(false, loc("Invalid MAC address.", "Geçersiz MAC adresi.", "无效的 MAC 地址。"))
        val body = JSONObject().put("mac", norm).put("durationMinutes", durationMinutes.coerceIn(1, 43200)).toString()
        runCatching {
            val conn = (URL("$POCKETD_BASE_URL/api/portal/session/grant").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3000
                readTimeout = 4000
                setRequestProperty(POCKETD_TOKEN_HEADER, token)
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
                if (conn.responseCode == 200) RateLimitResult(true, loc("Granted ${durationMinutes}m session for $norm.", "$norm için ${durationMinutes} dk oturum açıldı.", "已授予 ${durationMinutes} 分钟会话给 $norm。"))
                else RateLimitResult(false, loc("Could not grant session (HTTP ${conn.responseCode}).", "Oturum açılamadı (HTTP ${conn.responseCode}).", "无法授予会话（HTTP ${conn.responseCode}）。"))
            } finally {
                conn.disconnect()
            }
        }.getOrElse {
            if (it is CancellationException) throw it
            RateLimitResult(false, it.localizedMessage ?: loc("Connection error.", "Bağlantı hatası.", "连接错误。"))
        }
    }

    suspend fun revokePortalSession(mac: String): RateLimitResult = withContext(Dispatchers.IO) {
        val token = ConntrackManager.readToken() ?: return@withContext RateLimitResult(false, loc("Could not read API token.", "API anahtarı okunamadı.", "无法读取 API 令牌。"))
        val norm = mac.lowercase().trim()
        if (!macPattern.matches(norm)) return@withContext RateLimitResult(false, loc("Invalid MAC address.", "Geçersiz MAC adresi.", "无效的 MAC 地址。"))
        val body = JSONObject().put("mac", norm).toString()
        runCatching {
            val conn = (URL("$POCKETD_BASE_URL/api/portal/session/revoke").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3000
                readTimeout = 4000
                setRequestProperty(POCKETD_TOKEN_HEADER, token)
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
                if (conn.responseCode == 200) RateLimitResult(true, loc("Session revoked for $norm.", "$norm oturumu sonlandırıldı.", "已撤销 $norm 的会话。"))
                else RateLimitResult(false, loc("Could not revoke session (HTTP ${conn.responseCode}).", "Oturum kapatılamadı (HTTP ${conn.responseCode}).", "无法撤销会话（HTTP ${conn.responseCode}）。"))
            } finally {
                conn.disconnect()
            }
        }.getOrElse {
            if (it is CancellationException) throw it
            RateLimitResult(false, it.localizedMessage ?: loc("Connection error.", "Bağlantı hatası.", "连接错误。"))
        }
    }

    suspend fun generateWireGuardKeypair(): Pair<String, String>? = withContext(Dispatchers.IO) {
        val token = ConntrackManager.readToken() ?: return@withContext null
        runCatching {
            val conn = (URL("$POCKETD_BASE_URL/api/vpn/wg/keygen").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3000
                readTimeout = 4000
                setRequestProperty(POCKETD_TOKEN_HEADER, token)
                doOutput = true
            }
            try {
                conn.outputStream.use { it.write("{}".toByteArray(StandardCharsets.UTF_8)) }
                if (conn.responseCode != 200) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                if (!json.optBoolean("ok", false)) return@runCatching null
                val priv = json.optString("privateKey")
                val pub = json.optString("publicKey")
                if (priv.isNotBlank() && pub.isNotBlank()) priv to pub else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun setClientGroup(macAddress: String, groupId: String?): RateLimitResult = withContext(Dispatchers.IO) {
        val mac = macAddress.lowercase().trim()
        if (!macPattern.matches(mac)) return@withContext RateLimitResult(false, loc("Invalid MAC address.", "Geçersiz MAC adresi.", "无效的 MAC 地址。"))
        val current = read() ?: NetworkState()
        val targetId = groupId?.lowercase()?.trim()?.takeIf { it.isNotEmpty() }
        if (targetId != null && current.groups.none { it.id == targetId }) {
            return@withContext RateLimitResult(false, loc("Selected group not found.", "Seçili grup bulunamadı.", "未找到所选分组。"))
        }
        val updatedGroups = current.groups.map { group ->
            val without = group.members.filterNot { it.equals(mac, ignoreCase = true) }
            if (group.id == targetId) group.copy(members = (without + mac).distinct().sorted()) else group.copy(members = without)
        }
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, updatedGroups, current.dhcp)
        if (res.success) RateLimitResult(true, loc("Device group updated.", "Cihaz grubu güncellendi.", "设备分组已更新。")) else res
    }

    suspend fun setClientAllowlist(macAddress: String, enabled: Boolean): RateLimitResult = withContext(Dispatchers.IO) {
        val mac = macAddress.lowercase().trim()
        if (!macPattern.matches(mac)) return@withContext RateLimitResult(false, loc("Invalid MAC address.", "Geçersiz MAC adresi.", "无效的 MAC 地址。"))
        val current = read() ?: NetworkState()
        val remaining = current.firewall.allowlistClients.filterNot { it.equals(mac, ignoreCase = true) }
        val updated = if (enabled) (remaining + mac).distinct().sorted() else remaining
        val res = saveFirewall(current.firewall.copy(allowlistClients = updated))
        if (res.success) RateLimitResult(true, if (enabled) loc("Device added to allowlist mode.", "Cihaz allowlist moduna alındı.", "设备已加入白名单模式。") else loc("Device removed from allowlist mode.", "Cihaz allowlist modundan çıkarıldı.", "设备已从白名单模式移除。")) else res
    }

    /**
     * Sends a minimal UDP `example.com A` query to the given IPv4 DNS server
     * and measures response latency.
     */
    suspend fun testDnsReachability(serverIp: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val ip = serverIp.trim()
        if (!isValidDnsIpv4(ip)) return@withContext false to loc("Enter a valid IPv4 DNS address.", "Geçerli bir IPv4 DNS adresi gir.", "请输入有效的 IPv4 DNS 地址。")
        val query = byteArrayOf(
            0x50, 0x52, // Transaction ID ("PR")
            0x01, 0x00, // Standard query, recursion desired
            0x00, 0x01, // QDCOUNT = 1
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            // example.com
            7, 'e'.code.toByte(), 'x'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte(), 'p'.code.toByte(), 'l'.code.toByte(), 'e'.code.toByte(),
            3, 'c'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
            0,
            0x00, 0x01, // QTYPE = A
            0x00, 0x01, // QCLASS = IN
        )
        runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = 3000
                val address = InetAddress.getByName(ip)
                val startNs = System.nanoTime()
                socket.send(DatagramPacket(query, query.size, address, 53))
                val buf = ByteArray(512)
                val response = DatagramPacket(buf, buf.size)
                socket.receive(response)
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                if (response.length >= 12 && buf[0] == 0x50.toByte() && buf[1] == 0x52.toByte()) {
                    true to loc("$ip responded (${elapsedMs} ms)", "$ip yanıt verdi (${elapsedMs} ms)", "$ip 已响应（${elapsedMs} ms）")
                } else {
                    false to loc("$ip returned an invalid DNS response.", "$ip geçersiz DNS yanıtı döndürdü.", "$ip 返回了无效的 DNS 响应。")
                }
            }
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            false to loc("No response: ${error.localizedMessage ?: "timeout"}", "Yanıt alınamadı: ${error.localizedMessage ?: "zaman aşımı"}", "无响应：${error.localizedMessage ?: "timeout"}")
        }
    }

    private fun block(text: String, startMarker: String, endMarker: String): String {
        val start = text.indexOf(startMarker)
        if (start < 0) return ""
        val contentStart = text.indexOf('\n', start).let { if (it < 0) text.length else it + 1 }
        val end = text.indexOf(endMarker, contentStart).let { if (it < 0) text.length else it }
        return text.substring(contentStart, end)
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private fun moduleReady(): Boolean =
        runRootOutput("[ -f '$MODULE/service.sh' ] && echo yes")?.contains("yes") == true

    private fun runRootOutput(script: String): String? = try {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        if (!process.waitFor(10, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            null
        } else {
            val text = process.inputStream.bufferedReader().use { it.readText() }
            if (process.exitValue() == 0) text else null
        }
    } catch (_: Exception) {
        null
    }
}
