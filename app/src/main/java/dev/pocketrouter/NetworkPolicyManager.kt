package dev.pocketrouter

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/**
 * Hotspot DNS yönlendirme, istemci bazlı DNS politikası, LAN izolasyonu ve
 * temel güvenlik duvarı ayarlarının uygulama tarafındaki okuyucu/yazıcısı.
 * Kuralları Go daemon'ı (`/data/adb/pocket-router/network.json`) uygular.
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
    private const val MAX_DHCP_RESERVATIONS = 64
    const val DEFAULT_SYN_RATE = 25
    const val DEFAULT_SYN_BURST = 50
    private val macPattern = Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")
    private val groupIdPattern = Regex("^[a-z0-9_-]{1,32}$")
    private val ipv4Pattern = Regex("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")

    enum class DnsClientMode(val key: String, val label: String) {
        INHERIT("inherit", "Genel ayarı izle"),
        CUSTOM("custom", "Özel DNS"),
        BYPASS("bypass", "Muaf");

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

    enum class DnsUpstreamMode(val key: String, val label: String) {
        UDP("udp", "Standart UDP"),
        DOT("dot", "DoT (TLS 853)"),
        DOH("doh", "DoH (HTTPS)");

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
    data class DnsFilterPolicy(
        val enabled: Boolean = false,
        val upstreamMode: DnsUpstreamMode = DnsUpstreamMode.UDP,
        val upstreamUrl: String = "",
        val categories: List<String> = listOf("ads", "malware"),
        val customBlock: List<String> = emptyList(),
        val customAllow: List<String> = emptyList(),
        val localRecords: List<LocalDnsRecord> = emptyList(),
        val autoRouterLan: Boolean = true,
    ) {
        val isDefault: Boolean
            get() = !enabled && upstreamUrl.isBlank() && customBlock.isEmpty() && customAllow.isEmpty() && localRecords.isEmpty()

        fun toJson(): JSONObject = JSONObject()
            .put("enabled", enabled)
            .put("upstreamMode", upstreamMode.key)
            .put("upstreamUrl", upstreamUrl.trim())
            .put("categories", JSONArray().apply { categories.distinct().sorted().forEach { put(it) } })
            .put("customBlock", JSONArray().apply { customBlock.distinct().sorted().forEach { put(it) } })
            .put("customAllow", JSONArray().apply { customAllow.distinct().sorted().forEach { put(it) } })
            .put("localRecords", JSONArray().apply { localRecords.forEach { put(it.toJson()) } })
            .put("autoRouterLan", autoRouterLan)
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

    enum class FirewallAction(val key: String, val label: String) {
        DROP("drop", "Engelle"),
        ACCEPT("accept", "İzin ver");

        companion object {
            fun fromKey(key: String?): FirewallAction = entries.firstOrNull { it.key == key } ?: DROP
        }
    }

    enum class FirewallProtocol(val key: String, val label: String) {
        ANY("any", "Herhangi"),
        TCP("tcp", "TCP"),
        UDP("udp", "UDP"),
        BOTH("both", "TCP + UDP"),
        ICMP("icmp", "ICMP"),
        ICMPV6("icmpv6", "ICMPv6");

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
    }

    enum class QosProfile(val key: String, val label: String) {
        BALANCED("balanced", "Dengeli"),
        GAMING("gaming", "Oyun / Düşük Gecikme"),
        STREAMING("streaming", "Video / Yayın"),
        WORK("work", "Görüntülü Görüşme & İş");

        companion object {
            fun fromKey(key: String?): QosProfile = entries.firstOrNull { it.key == key } ?: BALANCED
        }
    }

    enum class QosPriority(val key: String, val label: String) {
        HIGH("high", "Yüksek"),
        NORMAL("normal", "Normal"),
        LOW("low", "Düşük");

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

    enum class ShaperMode(val key: String, val label: String) {
        AUTO("auto", "Otomatik (HTB/CAKE)"),
        HTB("htb", "HTB (Bant paylaşımı)"),
        CAKE("cake", "CAKE"),
        POLICE("police", "Klasik (Police)");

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

    enum class VpnMode(val key: String, val label: String) {
        ALL("all", "Tüm hotspot cihazları"),
        SELECTED("selected", "Yalnızca seçili cihazlar");

        companion object {
            fun fromKey(key: String?): VpnMode = entries.firstOrNull { it.key == key } ?: ALL
        }
    }

    enum class VpnClientAction(val key: String, val label: String) {
        INHERIT("inherit", "Genel ayarı izle"),
        VPN("vpn", "VPN'den geçir"),
        BYPASS("bypass", "VPN'den muaf");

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

    enum class WanMode(val key: String, val label: String) {
        AUTO("auto", "Otomatik (Android)"),
        CELLULAR("cellular", "Mobil veri"),
        WIFI("wifi", "Wi-Fi"),
        USB("usb", "USB / Ethernet"),
        CUSTOM("custom", "Özel arayüz");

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
            "cellular" -> "Mobil"
            "wifi" -> "Wi-Fi"
            "usb" -> "USB / Ethernet"
            else -> "Diğer"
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

    enum class PortForwardProtocol(val key: String, val label: String) {
        TCP("tcp", "TCP"),
        UDP("udp", "UDP"),
        BOTH("both", "TCP + UDP");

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

    enum class DhcpMode(val key: String, val label: String) {
        RESERVATIONS("reservations", "Yalnızca rezervasyonlar"),
        FULL("full", "Tam havuz & özel alt ağ");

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

    @Immutable
    data class NetworkStatus(
        val interfaceName: String = "",
        val dnsApplied: Boolean = false,
        val dnsEnforceApplied: Boolean = false,
        val dnsFilterActive: Boolean = false,
        val dnsFilterPort: Int = 0,
        val dnsFilterRulesCount: Int = 0,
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
        val status: NetworkStatus = NetworkStatus(),
    ) {
        val isDefault: Boolean
            get() = dns.isDefault && firewall.isDefault && qos.isDefault && vpn.isDefault &&
                wan.isDefault && portForwards.isEmpty() && staticRoutes.isEmpty() && alerts.isDefault &&
                groups.isEmpty() && dhcp.isDefault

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
        return DnsFilterPolicy(
            enabled = json.optBoolean("enabled", false),
            upstreamMode = DnsUpstreamMode.fromKey(json.optString("upstreamMode", "udp")),
            upstreamUrl = json.optString("upstreamUrl", "").trim(),
            categories = if (json.has("categories")) readStrings("categories") else listOf("ads", "malware"),
            customBlock = readStrings("customBlock").filter(::isValidDomain).distinct().sorted(),
            customAllow = readStrings("customAllow").filter(::isValidDomain).distinct().sorted(),
            localRecords = localList.distinctBy { it.domain }.take(64),
            autoRouterLan = json.optBoolean("autoRouterLan", true),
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
        return NetworkStatus(
            interfaceName = json.optString("interface"),
            dnsApplied = json.optBoolean("dnsApplied", false),
            dnsEnforceApplied = json.optBoolean("dnsEnforceApplied", false),
            dnsFilterActive = json.optBoolean("dnsFilterActive", false),
            dnsFilterPort = json.optInt("dnsFilterPort", 0),
            dnsFilterRulesCount = json.optInt("dnsFilterRulesCount", 0),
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
            echo __DONE__
            """.trimIndent(),
        ) ?: return@withContext null
        val cfgRaw = block(output, "__NET_CFG__", "__NET_STATUS__").trim()
        val statusRaw = block(output, "__NET_STATUS__", "__DONE__").trim()
        val cfgJson = cfgRaw.takeIf(String::isNotEmpty)?.let { runCatching { JSONObject(it) }.getOrNull() }
        val statusJson = statusRaw.takeIf(String::isNotEmpty)?.let { runCatching { JSONObject(it) }.getOrNull() }
        parseConfig(cfgJson).copy(status = parseStatus(statusJson))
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
    ): RateLimitResult = withContext(Dispatchers.IO) {
        if (!moduleReady()) return@withContext RateLimitResult(false, "Pocket Router Core modülü bulunamadı.")
        val cleanedServer = dns.server.trim()
        if (dns.enabled && !isValidDnsIpv4(cleanedServer)) {
            return@withContext RateLimitResult(false, "Etkin DNS politikası için geçerli bir IPv4 adresi gir.")
        }
        if (cleanedServer.isNotEmpty() && !isValidDnsIpv4(cleanedServer)) {
            return@withContext RateLimitResult(false, "Geçersiz DNS IPv4 adresi.")
        }
        val cleanedClients = dns.clients.mapNotNull { entry ->
            val mac = entry.mac.lowercase()
            if (!macPattern.matches(mac) || entry.mode == DnsClientMode.INHERIT) return@mapNotNull null
            if (entry.mode == DnsClientMode.CUSTOM) {
                val ip = entry.server.trim()
                if (!isValidDnsIpv4(ip)) {
                    return@withContext RateLimitResult(false, "$mac için geçerli bir özel DNS IPv4 adresi gir.")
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
            return@withContext RateLimitResult(false, "Geçersiz VPN arayüz adı.")
        }
        val cleanedVpnClients = vpn.clients.mapNotNull { entry ->
            val mac = entry.mac.lowercase()
            if (!macPattern.matches(mac) || entry.action == VpnClientAction.INHERIT) return@mapNotNull null
            VpnClientOverride(mac, entry.action)
        }.distinctBy { it.mac }.sortedBy { it.mac }
        if (firewall.webPanelPort !in 1024..65535) {
            return@withContext RateLimitResult(false, "Web paneli portu 1024–65535 arasında olmalı.")
        }
        if (firewall.blockedPorts.any { it !in 1..65535 } || firewall.blockedPorts.distinct().size > MAX_BLOCKED_PORTS) {
            return@withContext RateLimitResult(false, "En fazla $MAX_BLOCKED_PORTS adet geçerli port (1–65535) engellenebilir.")
        }
        val cleanedWanIface = wan.interfaceName.trim()
        if (cleanedWanIface.isNotEmpty() && !cleanedWanIface.matches(Regex("[a-zA-Z0-9_.-]{1,15}"))) {
            return@withContext RateLimitResult(false, "Geçersiz WAN arayüz adı.")
        }
        if (wan.mode == WanMode.CUSTOM && cleanedWanIface.isEmpty()) {
            return@withContext RateLimitResult(false, "Özel WAN modu için bir arayüz seç.")
        }
        val cleanedPf = portForwards.take(32).map { rule ->
            if (rule.externalPort !in 1..65535 || rule.targetPort !in 1..65535) {
                return@withContext RateLimitResult(false, "Port yönlendirme portları 1–65535 arasında olmalı.")
            }
            val ip = rule.targetIp.trim()
            val mac = rule.targetMac.lowercase().trim()
            if (ip.isNotEmpty() && !isValidTargetIp(ip)) {
                return@withContext RateLimitResult(false, "Port yönlendirme hedef IP geçersiz: $ip")
            }
            if (mac.isNotEmpty() && !macPattern.matches(mac)) {
                return@withContext RateLimitResult(false, "Port yönlendirme hedef MAC geçersiz: $mac")
            }
            if (ip.isEmpty() && mac.isEmpty()) {
                return@withContext RateLimitResult(false, "Port yönlendirme için hedef IP veya MAC gerekli.")
            }
            val src = rule.sourceInterface.trim()
            if (src.isNotEmpty() && !src.matches(Regex("[a-zA-Z0-9_.-]{1,15}"))) {
                return@withContext RateLimitResult(false, "Geçersiz kaynak arayüz: $src")
            }
            rule.copy(name = rule.name.trim().take(40), targetIp = ip, targetMac = mac, sourceInterface = src)
        }
        val cleanedSr = staticRoutes.take(32).map { route ->
            val dest = route.destination.trim()
            if (!isValidIpCidr(dest)) {
                return@withContext RateLimitResult(false, "Geçersiz statik rota CIDR: $dest")
            }
            val destIsV6 = dest.contains(':')
            val gw = route.gateway.trim()
            if (gw.isNotEmpty() && !(if (destIsV6) isValidIpv6(gw) else isValidDnsIpv4(gw))) {
                return@withContext RateLimitResult(false, "Geçersiz veya uyumsuz ağ geçidi: $gw")
            }
            val iface = route.interfaceName.trim()
            if (iface.isNotEmpty() && !iface.matches(Regex("[a-zA-Z0-9_.-]{1,15}"))) {
                return@withContext RateLimitResult(false, "Geçersiz rota arayüzü: $iface")
            }
            if (gw.isEmpty() && iface.isEmpty()) {
                return@withContext RateLimitResult(false, "$dest rotası için ağ geçidi veya arayüz gerekli.")
            }
            route.copy(name = route.name.trim().take(40), destination = dest, gateway = gw, interfaceName = iface)
        }
        val cleanedWebhook = alerts.webhookUrl.trim()
        if (cleanedWebhook.isNotEmpty() && !cleanedWebhook.startsWith("https://") && !cleanedWebhook.startsWith("http://")) {
            return@withContext RateLimitResult(false, "Webhook URL http:// veya https:// ile başlamalı.")
        }
        val cleanedAllowlistClients = firewall.allowlistClients.mapNotNull { raw ->
            raw.lowercase().trim().takeIf { macPattern.matches(it) }
        }.distinct().sorted()
        val cleanedFwRules = firewall.rules.take(MAX_FIREWALL_RULES).map { rule ->
            val mac = rule.mac.lowercase().trim()
            if (mac.isNotEmpty() && !macPattern.matches(mac)) {
                return@withContext RateLimitResult(false, "Güvenlik duvarı kuralı MAC geçersiz: $mac")
            }
            val dest = rule.dest.trim()
            if (dest.isNotEmpty() && !isValidFirewallDest(dest)) {
                return@withContext RateLimitResult(false, "Geçersiz hedef IP/CIDR: $dest")
            }
            val port = rule.port.trim()
            if (port.isNotEmpty()) {
                if (rule.protocol != FirewallProtocol.TCP && rule.protocol != FirewallProtocol.UDP && rule.protocol != FirewallProtocol.BOTH) {
                    return@withContext RateLimitResult(false, "Port belirtmek için protokol TCP, UDP veya TCP+UDP olmalı.")
                }
                if (!isValidFirewallPortSpec(port)) {
                    return@withContext RateLimitResult(false, "Geçersiz port veya aralık: $port")
                }
            }
            if (mac.isEmpty() && dest.isEmpty() && port.isEmpty() && rule.protocol == FirewallProtocol.ANY) {
                return@withContext RateLimitResult(false, "Güvenlik duvarı kuralı en az bir seçici (cihaz, hedef, port veya protokol) içermeli.")
            }
            rule.copy(name = rule.name.trim().take(40), mac = mac, dest = dest, port = port)
        }
        val seenGroupIds = mutableSetOf<String>()
        val seenGroupMacs = mutableSetOf<String>()
        val cleanedGroups = groups.take(MAX_DEVICE_GROUPS).mapNotNull { group ->
            val id = group.id.lowercase().trim()
            if (!isValidGroupId(id)) {
                return@withContext RateLimitResult(false, "Geçersiz grup kimliği: $id")
            }
            if (!seenGroupIds.add(id)) return@mapNotNull null
            val dnsServer = group.dnsServer.trim()
            if (group.dnsMode == DnsClientMode.CUSTOM && !isValidDnsIpv4(dnsServer)) {
                return@withContext RateLimitResult(false, "${group.name} grubu için geçerli bir DNS IPv4 gir.")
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
            )
        }
        val cleanedDhcpSubnet = dhcp.customSubnet.trim()
        if (cleanedDhcpSubnet.isNotEmpty() && !isValidHostIpv4Cidr(cleanedDhcpSubnet)) {
            return@withContext RateLimitResult(false, "Özel alt ağ geçerli bir IPv4 CIDR (/16–/30) olmalı (ör. 192.168.50.1/24).")
        }
        val cleanedPoolStart = dhcp.poolStart.trim()
        val cleanedPoolEnd = dhcp.poolEnd.trim()
        if (cleanedPoolStart.isNotEmpty() && !isValidDnsIpv4(cleanedPoolStart)) {
            return@withContext RateLimitResult(false, "Geçersiz DHCP havuz başlangıcı: $cleanedPoolStart")
        }
        if (cleanedPoolEnd.isNotEmpty() && !isValidDnsIpv4(cleanedPoolEnd)) {
            return@withContext RateLimitResult(false, "Geçersiz DHCP havuz bitişi: $cleanedPoolEnd")
        }
        val cleanedDhcpDns = dhcp.dnsServer.trim()
        if (cleanedDhcpDns.isNotEmpty() && !isValidDnsIpv4(cleanedDhcpDns)) {
            return@withContext RateLimitResult(false, "Geçersiz DHCP DNS sunucusu: $cleanedDhcpDns")
        }
        val seenResMacs = mutableSetOf<String>()
        val seenResIps = mutableSetOf<String>()
        val cleanedReservations = dhcp.reservations.take(MAX_DHCP_RESERVATIONS).mapNotNull { r ->
            val m = r.mac.lowercase().trim()
            val ip = r.ipv4.trim()
            if (!macPattern.matches(m)) return@withContext RateLimitResult(false, "Geçersiz DHCP rezervasyon MAC: $m")
            if (!isValidDnsIpv4(ip)) return@withContext RateLimitResult(false, "Geçersiz DHCP rezervasyon IPv4: $ip")
            if (!seenResMacs.add(m)) return@mapNotNull null
            if (!seenResIps.add(ip)) return@withContext RateLimitResult(false, "Aynı IPv4 birden fazla cihaza rezerve edilemez: $ip")
            r.copy(mac = m, ipv4 = ip, hostname = r.hostname.trim().take(32))
        }.sortedBy { it.mac }
        val payload = NetworkState(
            dns = dns.copy(server = cleanedServer, clients = cleanedClients),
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
            RateLimitResult(true, "Ağ politikası kaydedildi.")
        } else {
            RateLimitResult(false, "Ağ politikası kaydedilemedi.")
        }
    }

    suspend fun setClientDns(override: DnsClientOverride): RateLimitResult = withContext(Dispatchers.IO) {
        val mac = override.mac.lowercase()
        if (!macPattern.matches(mac)) return@withContext RateLimitResult(false, "Geçersiz MAC adresi.")
        if (override.mode == DnsClientMode.CUSTOM && !isValidDnsIpv4(override.server)) {
            return@withContext RateLimitResult(false, "Özel DNS için geçerli bir IPv4 adresi gir.")
        }
        val current = read() ?: NetworkState()
        val remaining = current.dns.clients.filterNot { it.mac.equals(mac, ignoreCase = true) }
        val updated = if (override.mode == DnsClientMode.INHERIT) {
            remaining
        } else {
            remaining + override.copy(mac = mac, server = override.server.trim())
        }
        val result = save(current.dns.copy(clients = updated), current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, current.dhcp)
        if (result.success) RateLimitResult(true, "Cihaz DNS politikası güncellendi.") else result
    }

    suspend fun setClientQos(macAddress: String, priority: QosPriority): RateLimitResult = withContext(Dispatchers.IO) {
        val mac = macAddress.lowercase()
        if (!macPattern.matches(mac)) return@withContext RateLimitResult(false, "Geçersiz MAC adresi.")
        val current = read() ?: NetworkState()
        val remaining = current.qos.clients.filterNot { it.mac.equals(mac, ignoreCase = true) }
        val updated = if (priority == QosPriority.NORMAL) {
            remaining
        } else {
            remaining + QosClientOverride(mac, priority)
        }
        val result = save(current.dns, current.firewall, current.qos.copy(clients = updated), current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, current.dhcp)
        if (result.success) RateLimitResult(true, "Cihaz QoS önceliği güncellendi.") else result
    }

    suspend fun setClientVpn(macAddress: String, action: VpnClientAction): RateLimitResult = withContext(Dispatchers.IO) {
        val mac = macAddress.lowercase()
        if (!macPattern.matches(mac)) return@withContext RateLimitResult(false, "Geçersiz MAC adresi.")
        val current = read() ?: NetworkState()
        val remaining = current.vpn.clients.filterNot { it.mac.equals(mac, ignoreCase = true) }
        val updated = if (action == VpnClientAction.INHERIT) {
            remaining
        } else {
            remaining + VpnClientOverride(mac, action)
        }
        val result = save(current.dns, current.firewall, current.qos, current.vpn.copy(clients = updated), current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, current.dhcp)
        if (result.success) RateLimitResult(true, "Cihaz VPN politikası güncellendi.") else result
    }

    suspend fun savePortForwards(rules: List<PortForwardRule>): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, rules, current.staticRoutes, current.alerts, current.groups, current.dhcp)
        if (res.success) RateLimitResult(true, "Port yönlendirme kuralları kaydedildi.") else res
    }

    suspend fun saveStaticRoutes(rules: List<StaticRouteRule>): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, rules, current.alerts, current.groups, current.dhcp)
        if (res.success) RateLimitResult(true, "Statik rotalar kaydedildi.") else res
    }

    suspend fun saveAlerts(alerts: AlertPolicy): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, alerts, current.groups, current.dhcp)
        if (res.success) RateLimitResult(true, "Bildirim ayarları kaydedildi.") else res
    }

    suspend fun saveFirewall(firewall: FirewallPolicy): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(current.dns, firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, current.dhcp)
        if (res.success) RateLimitResult(true, "Güvenlik duvarı kuralları kaydedildi.") else res
    }

    suspend fun saveGroups(groups: List<DeviceGroup>): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, groups, current.dhcp)
        if (res.success) RateLimitResult(true, "Cihaz grupları kaydedildi.") else res
    }

    suspend fun saveDhcp(dhcp: DhcpPolicy): RateLimitResult = withContext(Dispatchers.IO) {
        val current = read() ?: NetworkState()
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, current.groups, dhcp)
        if (res.success) RateLimitResult(true, "DHCP ayarları kaydedildi.") else res
    }

    suspend fun setClientGroup(macAddress: String, groupId: String?): RateLimitResult = withContext(Dispatchers.IO) {
        val mac = macAddress.lowercase().trim()
        if (!macPattern.matches(mac)) return@withContext RateLimitResult(false, "Geçersiz MAC adresi.")
        val current = read() ?: NetworkState()
        val targetId = groupId?.lowercase()?.trim()?.takeIf { it.isNotEmpty() }
        if (targetId != null && current.groups.none { it.id == targetId }) {
            return@withContext RateLimitResult(false, "Seçili grup bulunamadı.")
        }
        val updatedGroups = current.groups.map { group ->
            val without = group.members.filterNot { it.equals(mac, ignoreCase = true) }
            if (group.id == targetId) group.copy(members = (without + mac).distinct().sorted()) else group.copy(members = without)
        }
        val res = save(current.dns, current.firewall, current.qos, current.vpn, current.wan, current.portForwards, current.staticRoutes, current.alerts, updatedGroups, current.dhcp)
        if (res.success) RateLimitResult(true, "Cihaz grubu güncellendi.") else res
    }

    suspend fun setClientAllowlist(macAddress: String, enabled: Boolean): RateLimitResult = withContext(Dispatchers.IO) {
        val mac = macAddress.lowercase().trim()
        if (!macPattern.matches(mac)) return@withContext RateLimitResult(false, "Geçersiz MAC adresi.")
        val current = read() ?: NetworkState()
        val remaining = current.firewall.allowlistClients.filterNot { it.equals(mac, ignoreCase = true) }
        val updated = if (enabled) (remaining + mac).distinct().sorted() else remaining
        val res = saveFirewall(current.firewall.copy(allowlistClients = updated))
        if (res.success) RateLimitResult(true, if (enabled) "Cihaz allowlist moduna alındı." else "Cihaz allowlist modundan çıkarıldı.") else res
    }

    /**
     * Verilen IPv4 DNS sunucusuna minimal UDP `example.com A` sorgusu gönderip
     * yanıt süresini ölçer.
     */
    suspend fun testDnsReachability(serverIp: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val ip = serverIp.trim()
        if (!isValidDnsIpv4(ip)) return@withContext false to "Geçerli bir IPv4 DNS adresi gir."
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
                    true to "$ip yanıt verdi (${elapsedMs} ms)"
                } else {
                    false to "$ip geçersiz DNS yanıtı döndürdü."
                }
            }
        }.getOrElse { error ->
            false to "Yanıt alınamadı: ${error.localizedMessage ?: "zaman aşımı"}"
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
