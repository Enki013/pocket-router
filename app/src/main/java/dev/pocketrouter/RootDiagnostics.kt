package dev.pocketrouter

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

@Immutable
data class NetworkInterfaceInfo(
    val name: String,
    val addresses: List<String>,
)

@Immutable
data class NetworkNeighbor(
    val address: String,
    val mac: String?,
    val interfaceName: String?,
    val state: String,
)

@Immutable
data class HotspotClient(
    val address: String,
    val mac: String,
    val name: String? = null,
    val customName: String? = null,
    val isOnline: Boolean = true,
    val isPresenceKnown: Boolean = true,
    val firstSeenAtMillis: Long? = null,
    val lastSeenAtMillis: Long? = null,
) {
    val displayName: String?
        get() = customName?.takeIf(String::isNotBlank) ?: name?.takeIf(String::isNotBlank)
}

@Immutable
data class CoreModuleStatus(
    val rootManager: String,
    val installed: Boolean,
    val version: String? = null,
    val versionCode: Int = 0,
    val disabled: Boolean = false,
    val updatePending: Boolean = false,
    val pocketdRunning: Boolean = false,
    val pocketdPid: Int? = null,
    val pocketTtlRunning: Boolean = false,
    val errBytes: Long = 0L,
)

@Immutable
data class WifiStationInfo(
    val mac: String,
    val signalDbm: Int? = null,
    val txBitrateMbps: Double? = null,
    val rxBitrateMbps: Double? = null,
    val connectedSeconds: Long? = null,
) {
    fun signalLabel(): String = when {
        signalDbm == null -> loc("Unknown", "Bilinmiyor", "未知")
        signalDbm >= -55 -> loc("Excellent", "Çok iyi", "极好")
        signalDbm >= -67 -> loc("Good", "İyi", "良好")
        signalDbm >= -75 -> loc("Fair", "Orta", "一般")
        else -> loc("Weak", "Zayıf", "较弱")
    }

    fun formatDuration(): String? {
        val sec = connectedSeconds?.takeIf { it >= 0L } ?: return null
        val hours = sec / 3600L
        val minutes = (sec % 3600L) / 60L
        val remSec = sec % 60L
        return when {
            hours > 0L -> loc("${hours}h ${minutes}m", "${hours}s ${minutes}dk", "${hours}小时 ${minutes}分钟")
            minutes > 0L -> loc("${minutes}m ${remSec}s", "${minutes}dk ${remSec}sn", "${minutes}分钟 ${remSec}秒")
            else -> loc("${remSec}s", "${remSec}sn", "${remSec}秒")
        }
    }

    fun formatSummary(): String = buildList {
        signalDbm?.let { add("$it dBm (${signalLabel()})") }
        val tx = txBitrateMbps?.let { formatMbpsCompact(it) }
        val rx = rxBitrateMbps?.let { formatMbpsCompact(it) }
        when {
            tx != null && rx != null -> add("$tx / $rx Mbps")
            tx != null -> add("TX $tx Mbps")
            rx != null -> add("RX $rx Mbps")
        }
        formatDuration()?.let { add(it) }
    }.joinToString(" · ")

    private fun formatMbpsCompact(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString()
        else String.format(java.util.Locale.ROOT, "%.1f", value)
}

@Immutable
data class RootScanResult(
    val rootGranted: Boolean,
    val tools: Map<String, String>,
    val interfaces: List<NetworkInterfaceInfo>,
    val hotspotInterfaceName: String?,
    val upstreamInterfaceName: String? = null,
    val neighbors: List<NetworkNeighbor>,
    val hotspotClients: List<HotspotClient>,
    val daemonKnownDevices: List<HotspotClient> = emptyList(),
    val wifiStations: Map<String, WifiStationInfo> = emptyMap(),
    val scannedAt: String,
    val error: String? = null,
    val coreModule: CoreModuleStatus? = null,
)

object RootDiagnostics {
    private val scanScript = """
        echo __UID__
        id -u
        echo __TOOLS__
        for bin in ip tc nft iptables ip6tables; do
          command -v "${'$'}bin" 2>/dev/null || echo "${'$'}bin: missing"
        done
        echo __ADDR4__
        ip -o -4 addr show 2>/dev/null
        echo __ADDR6__
        ip -o -6 addr show 2>/dev/null
        echo __NEIGHBORS__
        ip neigh show 2>/dev/null
        echo __HOTSPOT_CLIENTS__
        dumpsys tethering 2>/dev/null | sed -n '/TetheredState/p; /Current upstream interface/p; /Client Information:/,/IPv4 Upstream Indices:/p'
        echo __WIFI_STATIONS__
        HOTSPOT_IF=$(dumpsys tethering 2>/dev/null | sed -n 's/^[[:space:]]*\([a-zA-Z0-9_.-]*\)[[:space:]]*-[[:space:]]*TetheredState.*/\1/p' | head -n 1)
        if [ -n "${'$'}HOTSPOT_IF" ] && command -v iw >/dev/null 2>&1; then
          STATION_OUT=$(iw dev "${'$'}HOTSPOT_IF" station dump 2>/dev/null || true)
          if [ -n "${'$'}STATION_OUT" ]; then
            printf '%s\n' "${'$'}STATION_OUT"
          else
            NEIGH_MACS=$(ip neigh show dev "${'$'}HOTSPOT_IF" 2>/dev/null | awk '{for(i=1;i<=NF;i++) if(${'$'}i=="lladdr" && (i+1)<=NF) print tolower(${'$'}(i+1))}')
            TETHER_MACS=$(dumpsys tethering 2>/dev/null | grep -oE '([0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}' | tr 'A-F' 'a-f')
            for MAC in $(printf '%s\n%s\n' "${'$'}NEIGH_MACS" "${'$'}TETHER_MACS" | grep -E '^[0-9a-f]{2}(:[0-9a-f]{2}){5}$' | sort -u); do
              iw dev "${'$'}HOTSPOT_IF" station get "${'$'}MAC" 2>/dev/null || true
            done
          fi
        fi
        echo __DHCP_HOSTNAMES__
        dumpsys network_stack 2>/dev/null | grep '\.DHCP.Repository' | grep 'hwAddr:'
        echo __POCKETD_DHCP_LEASES__
        [ -r /data/adb/pocket-router/network.status.json ] && cat /data/adb/pocket-router/network.status.json 2>/dev/null || true
        echo __POCKETD_KNOWN_DEVICES__
        [ -r /data/adb/pocket-router/known_devices.json ] && cat /data/adb/pocket-router/known_devices.json 2>/dev/null || true
        echo __ROOT_ENV__
        echo "SU_VER=$(su -v 2>/dev/null || true)"
        echo "KSU_VER=$(/data/adb/ksud -V 2>/dev/null || true)"
        echo "AP_VER=$(/data/adb/apd -V 2>/dev/null || true)"
        echo "MAGISK_VER=$(magisk -v 2>/dev/null || true)"
        if [ -r /data/adb/modules/pocket_router_core/module.prop ]; then
          echo "MOD_INSTALLED=1"
          echo "MOD_VER=$(sed -n 's/^version=//p' /data/adb/modules/pocket_router_core/module.prop | head -n 1)"
          echo "MOD_CODE=$(sed -n 's/^versionCode=//p' /data/adb/modules/pocket_router_core/module.prop | head -n 1)"
        else
          echo "MOD_INSTALLED=0"
        fi
        if [ -e /data/adb/modules/pocket_router_core/disable ]; then echo "MOD_DISABLED=1"; else echo "MOD_DISABLED=0"; fi
        if [ -e /data/adb/modules/pocket_router_core/update ]; then echo "MOD_UPDATE=1"; else echo "MOD_UPDATE=0"; fi
        echo "POCKETD_PID=$(pidof pocketd 2>/dev/null | awk '{print $1}' || true)"
        echo "TTL_PID=$(pidof pocket_ttl 2>/dev/null | awk '{print $1}' || true)"
        echo "ERR_BYTES=$( [ -r /data/adb/pocket-router/pocketd.err ] && wc -c < /data/adb/pocket-router/pocketd.err | tr -d ' ' || echo 0 )"
    """.trimIndent()

    suspend fun scan(): RootScanResult = withContext(Dispatchers.IO) {
        val timestamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
            .format(java.util.Date())
        try {
            val process = ProcessBuilder("su", "-c", scanScript)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(20, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return@withContext RootScanResult(
                    rootGranted = false,
                    tools = emptyMap(),
                    interfaces = emptyList(),
                    hotspotInterfaceName = null,
                    neighbors = emptyList(),
                    hotspotClients = emptyList(),
                    scannedAt = timestamp,
                    error = loc("Root command timed out.", "Root komutu zaman aşımına uğradı.", "root 命令超时。"),
                )
            }

            val output = process.inputStream.bufferedReader().use { it.readText() }
            val sections = splitSections(output)
            val uid = sections["UID"].orEmpty().trim().lineSequence().firstOrNull().orEmpty()
            // Script exit code depends on the last grep; only uid determines root access.
            val rootGranted = uid == "0"
            val hotspotInterfaceName = parseHotspotInterface(sections["HOTSPOT_CLIENTS"].orEmpty())
            val neighbors = parseNeighbors(sections["NEIGHBORS"].orEmpty())
            val wifiStations = parseWifiStations(sections["WIFI_STATIONS"].orEmpty())
            val pocketdDhcpLeases = parsePocketdDhcpLeases(sections["POCKETD_DHCP_LEASES"].orEmpty())
            val daemonKnownDevices = parsePocketdKnownDevices(sections["POCKETD_KNOWN_DEVICES"].orEmpty())

            RootScanResult(
                rootGranted = rootGranted,
                tools = parseTools(sections["TOOLS"].orEmpty()),
                interfaces = parseInterfaces(
                    sections["ADDR4"].orEmpty() + "\n" + sections["ADDR6"].orEmpty()
                ),
                hotspotInterfaceName = hotspotInterfaceName,
                upstreamInterfaceName = parseUpstreamInterface(sections["HOTSPOT_CLIENTS"].orEmpty()),
                neighbors = neighbors,
                hotspotClients = parseHotspotClients(
                    sections["HOTSPOT_CLIENTS"].orEmpty(),
                    sections["DHCP_HOSTNAMES"].orEmpty(),
                    hotspotInterfaceName = hotspotInterfaceName,
                    neighbors = neighbors,
                    wifiStations = wifiStations,
                    pocketdDhcpLeases = pocketdDhcpLeases,
                ),
                daemonKnownDevices = daemonKnownDevices,
                wifiStations = wifiStations,
                scannedAt = timestamp,
                error = if (rootGranted) null else loc("Root permission denied or su command failed.", "Root izni verilmedi veya su komutu başarısız oldu.", "root 权限被拒绝或 su 命令失败。"),
                coreModule = if (rootGranted) parseCoreModule(sections["ROOT_ENV"].orEmpty()) else null,
            )
        } catch (error: IOException) {
            RootScanResult(
                rootGranted = false,
                tools = emptyMap(),
                interfaces = emptyList(),
                hotspotInterfaceName = null,
                neighbors = emptyList(),
                hotspotClients = emptyList(),
                scannedAt = timestamp,
                error = loc("Could not start su: ${error.localizedMessage ?: "Root manager not found."}", "su başlatılamadı: ${error.localizedMessage ?: "Root yöneticisi bulunamadı."}", "无法启动 su：${error.localizedMessage ?: "未找到 root 管理器。"}"),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            RootScanResult(
                rootGranted = false,
                tools = emptyMap(),
                interfaces = emptyList(),
                hotspotInterfaceName = null,
                neighbors = emptyList(),
                hotspotClients = emptyList(),
                scannedAt = timestamp,
                error = error.localizedMessage ?: loc("Scan could not be completed.", "Tarama tamamlanamadı.", "扫描未能完成。"),
            )
        }
    }

    private fun splitSections(output: String): Map<String, String> {
        val markers = listOf(
            "UID",
            "TOOLS",
            "ADDR4",
            "ADDR6",
            "NEIGHBORS",
            "HOTSPOT_CLIENTS",
            "WIFI_STATIONS",
            "DHCP_HOSTNAMES",
            "POCKETD_DHCP_LEASES",
            "POCKETD_KNOWN_DEVICES",
            "ROOT_ENV",
        )
        return markers.mapIndexedNotNull { index, marker ->
            val start = output.indexOf("__${marker}__")
            if (start < 0) return@mapIndexedNotNull null
            val contentStart = output.indexOf('\n', start).let { if (it < 0) output.length else it + 1 }
            val nextStart = markers.drop(index + 1)
                .map { output.indexOf("__${it}__", contentStart) }
                .filter { it >= 0 }
                .minOrNull() ?: output.length
            marker to output.substring(contentStart, nextStart).trim()
        }.toMap()
    }

    private fun parseTools(section: String): Map<String, String> = section
        .lineSequence()
        .map(String::trim)
        .filter(String::isNotEmpty)
        .mapNotNull { line ->
            when {
                line.endsWith(": missing") -> line.removeSuffix(": missing") to loc("Missing", "Yok", "缺失")
                line.startsWith("/") -> line.substringAfterLast('/').let { it to loc("Available", "Var", "可用") }
                else -> null
            }
        }
        .toMap()

    private fun parseInterfaces(section: String): List<NetworkInterfaceInfo> {
        val addresses = linkedMapOf<String, MutableList<String>>()
        section.lineSequence().forEach { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 4) return@forEach
            val name = parts[1].substringBefore('@')
            if (name == "lo") return@forEach
            val address = parts[3].substringBefore('/')
            addresses.getOrPut(name) { mutableListOf() }.add(address)
        }
        return addresses.map { (name, values) -> NetworkInterfaceInfo(name, values.distinct()) }
    }

    private fun parseNeighbors(section: String): List<NetworkNeighbor> = section
        .lineSequence()
        .mapNotNull { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 2) return@mapNotNull null
            val address = parts.first()
            val interfaceName = parts.getOrNull(parts.indexOf("dev") + 1)
                ?.takeIf { "dev" in parts }
            val mac = parts.getOrNull(parts.indexOf("lladdr") + 1)
                ?.takeIf { "lladdr" in parts }
            val state = parts.lastOrNull().orEmpty()
            if (address.contains(":")) return@mapNotNull null // Skip IPv6 neighbors in v0.1.
            NetworkNeighbor(address, mac, interfaceName, state)
        }
        .distinctBy { it.address to it.interfaceName }
        .toList()

    private val macRegex = Regex("^[0-9a-f]{2}(:[0-9a-f]{2}){5}$")

    internal fun parsePocketdDhcpLeases(statusJson: String): Map<String, Pair<String, String?>> {
        if (statusJson.isBlank()) return emptyMap()
        val leases = runCatching { JSONObject(statusJson).optJSONArray("dhcpLeases") }.getOrNull() ?: return emptyMap()
        val out = linkedMapOf<String, Pair<String, String?>>()
        for (i in 0 until leases.length()) {
            val item = leases.optJSONObject(i) ?: continue
            val mac = item.optString("mac").trim().lowercase()
            val ipv4 = item.optString("ipv4").trim()
            if (!macRegex.matches(mac) || ipv4.isBlank() || ipv4.contains(":")) continue
            val hostname = item.optString("reservedHostname").trim()
                .ifBlank { item.optString("hostname").trim() }
                .takeIf(String::isNotBlank)
                ?.take(64)
            out[mac] = ipv4 to hostname
        }
        return out
    }

    internal fun parsePocketdKnownDevices(knownJson: String): List<HotspotClient> {
        if (knownJson.isBlank()) return emptyList()
        val arr = runCatching { JSONArray(knownJson) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<HotspotClient>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val mac = item.optString("mac").trim().lowercase()
            val address = item.optString("address").trim()
            val lastSeen = item.optLong("lastSeenAtMillis", 0L)
            val firstSeen = item.optLong("firstSeenAtMillis", lastSeen)
            if (!macRegex.matches(mac) || address.isBlank() || lastSeen <= 0L) continue
            out += HotspotClient(
                address = address,
                mac = mac,
                isOnline = false,
                isPresenceKnown = false,
                firstSeenAtMillis = firstSeen.takeIf { it > 0L } ?: lastSeen,
                lastSeenAtMillis = lastSeen,
            )
        }
        return out
    }

    internal fun parseHotspotClients(
        section: String,
        dhcpSection: String,
        hotspotInterfaceName: String? = null,
        neighbors: List<NetworkNeighbor> = emptyList(),
        wifiStations: Map<String, WifiStationInfo> = emptyMap(),
        pocketdDhcpLeases: Map<String, Pair<String, String?>> = emptyMap(),
    ): List<HotspotClient> {
        val clientPattern = Regex("client:\\s*/([0-9.]+)\\s+\\(([0-9a-fA-F:]{17})\\)")
        val hostnamePattern = Regex("hwAddr:\\s*([0-9a-fA-F:]{17}),.*?hostname:\\s*([^,\\s]+)")
        val hostnamesByMac = hostnamePattern.findAll(dhcpSection)
            .mapNotNull { match ->
                val hostname = match.groupValues[2]
                    .takeUnless { it.equals("null", ignoreCase = true) }
                    ?.take(64)
                hostname?.let { match.groupValues[1].lowercase() to it }
            }
            .toMap()
            .toMutableMap()
        pocketdDhcpLeases.forEach { (mac, lease) ->
            lease.second?.takeIf(String::isNotBlank)?.let { hostnamesByMac[mac] = it }
        }

        val byMac = linkedMapOf<String, String>()
        clientPattern.findAll(section).forEach { match ->
            val mac = match.groupValues[2].lowercase()
            if (macRegex.matches(mac)) {
                byMac.putIfAbsent(mac, match.groupValues[1])
            }
        }
        if (!hotspotInterfaceName.isNullOrBlank()) {
            neighbors.forEach { neighbor ->
                if (neighbor.interfaceName != hotspotInterfaceName) return@forEach
                if (neighbor.address.isBlank() || neighbor.address.contains(":")) return@forEach
                val stateUpper = neighbor.state.uppercase()
                if (stateUpper == "FAILED" || stateUpper == "INCOMPLETE") return@forEach
                val mac = neighbor.mac?.trim()?.lowercase() ?: return@forEach
                if (!macRegex.matches(mac)) return@forEach
                if (mac !in byMac) {
                    byMac[mac] = neighbor.address
                } else if (pocketdDhcpLeases[mac]?.first == neighbor.address && stateUpper == "REACHABLE") {
                    byMac[mac] = neighbor.address
                }
            }
        }
        wifiStations.keys.forEach { rawMac ->
            val mac = rawMac.lowercase()
            if (mac in byMac || !macRegex.matches(mac)) return@forEach
            val leaseIp = pocketdDhcpLeases[mac]?.first?.takeIf(String::isNotBlank) ?: return@forEach
            byMac[mac] = leaseIp
        }
        return byMac.map { (mac, ip) -> HotspotClient(address = ip, mac = mac, name = hostnamesByMac[mac]) }
    }

    internal fun parseWifiStations(section: String): Map<String, WifiStationInfo> {
        if (section.isBlank()) return emptyMap()
        val stationHeader = Regex("(?m)^Station\\s+([0-9a-fA-F:]{17})\\b")
        val signalPattern = Regex("(?m)^\\s*signal:\\s*(-?\\d+)")
        val signalAvgPattern = Regex("(?m)^\\s*signal avg:\\s*(-?\\d+)")
        val txBitratePattern = Regex("(?m)^\\s*tx bitrate:\\s*([0-9]+(?:\\.[0-9]+)?)\\s*MBit/s")
        val rxBitratePattern = Regex("(?m)^\\s*rx bitrate:\\s*([0-9]+(?:\\.[0-9]+)?)\\s*MBit/s")
        val connectedPattern = Regex("(?m)^\\s*connected time:\\s*(\\d+)\\s*seconds")

        val matches = stationHeader.findAll(section).toList()
        if (matches.isEmpty()) return emptyMap()
        val out = linkedMapOf<String, WifiStationInfo>()
        matches.forEachIndexed { index, match ->
            val mac = match.groupValues[1].lowercase()
            val start = match.range.last + 1
            val end = matches.getOrNull(index + 1)?.range?.first ?: section.length
            val block = section.substring(start, end)
            val rawSignal = signalPattern.find(block)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: signalAvgPattern.find(block)?.groupValues?.getOrNull(1)?.toIntOrNull()
            // MediaTek drivers may return placeholder values like -108 dBm instead of real RSSI.
            val signal = rawSignal?.takeIf { it in -99..-1 }
            val tx = txBitratePattern.find(block)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            val rx = rxBitratePattern.find(block)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            val connected = connectedPattern.find(block)?.groupValues?.getOrNull(1)?.toLongOrNull()
            out[mac] = WifiStationInfo(
                mac = mac,
                signalDbm = signal,
                txBitrateMbps = tx,
                rxBitrateMbps = rx,
                connectedSeconds = connected,
            )
        }
        return out
    }

    private fun parseHotspotInterface(section: String): String? =
        Regex("(?m)^\\s*([a-zA-Z0-9_.-]+)\\s+-\\s+TetheredState\\b")
            .find(section)
            ?.groupValues
            ?.get(1)

    private fun parseUpstreamInterface(section: String): String? =
        Regex("Current upstream interface\\(s\\):\\s*\\[([^\\]]+)]")
            .find(section)
            ?.groupValues
            ?.get(1)
            ?.split(',')
            ?.firstOrNull()
            ?.trim()
            ?.takeIf { it.matches(Regex("[a-zA-Z0-9_.-]{1,15}")) }

    private fun parseCoreModule(section: String): CoreModuleStatus {
        val values = linkedMapOf<String, String>()
        section.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                values[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }
        }
        val suVer = values["SU_VER"].orEmpty()
        val ksuVer = values["KSU_VER"].orEmpty()
        val apVer = values["AP_VER"].orEmpty()
        val magiskVer = values["MAGISK_VER"].orEmpty()
        val rootManager = when {
            ksuVer.isNotBlank() || suVer.contains("KernelSU", ignoreCase = true) -> {
                val ver = ksuVer.ifBlank { suVer }
                if (ver.isNotBlank()) "KernelSU $ver" else "KernelSU"
            }
            apVer.isNotBlank() || suVer.contains("APatch", ignoreCase = true) -> {
                val ver = apVer.ifBlank { suVer }
                if (ver.isNotBlank()) "APatch $ver" else "APatch"
            }
            magiskVer.isNotBlank() || suVer.contains("MAGISK", ignoreCase = true) -> {
                val ver = magiskVer.ifBlank { suVer }
                if (ver.isNotBlank()) "Magisk $ver" else "Magisk"
            }
            suVer.isNotBlank() -> suVer
            else -> loc("Unknown", "Bilinmiyor", "未知")
        }
        val pocketdPid = values["POCKETD_PID"]?.toIntOrNull()?.takeIf { it > 0 }
        val ttlPid = values["TTL_PID"]?.toIntOrNull()?.takeIf { it > 0 }
        return CoreModuleStatus(
            rootManager = rootManager,
            installed = values["MOD_INSTALLED"] == "1",
            version = values["MOD_VER"]?.takeIf(String::isNotBlank),
            versionCode = values["MOD_CODE"]?.toIntOrNull() ?: 0,
            disabled = values["MOD_DISABLED"] == "1",
            updatePending = values["MOD_UPDATE"] == "1",
            pocketdRunning = pocketdPid != null,
            pocketdPid = pocketdPid,
            pocketTtlRunning = ttlPid != null,
            errBytes = values["ERR_BYTES"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
        )
    }
}
