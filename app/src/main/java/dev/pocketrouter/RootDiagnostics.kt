package dev.pocketrouter

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

data class NetworkInterfaceInfo(
    val name: String,
    val addresses: List<String>,
)

data class NetworkNeighbor(
    val address: String,
    val mac: String?,
    val interfaceName: String?,
    val state: String,
)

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

data class RootScanResult(
    val rootGranted: Boolean,
    val tools: Map<String, String>,
    val interfaces: List<NetworkInterfaceInfo>,
    val hotspotInterfaceName: String?,
    val upstreamInterfaceName: String? = null,
    val neighbors: List<NetworkNeighbor>,
    val hotspotClients: List<HotspotClient>,
    val scannedAt: String,
    val error: String? = null,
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
        echo __DHCP_HOSTNAMES__
        dumpsys network_stack 2>/dev/null | grep '\.DHCP.Repository' | grep 'hwAddr:'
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
                    error = "Root komutu zaman aşımına uğradı.",
                )
            }

            val output = process.inputStream.bufferedReader().use { it.readText() }
            val sections = splitSections(output)
            val uid = sections["UID"].orEmpty().trim().lineSequence().firstOrNull().orEmpty()
            // Betiğin çıkış kodu son grep'e bağlıdır; root olup olmadığını yalnızca uid belirler.
            val rootGranted = uid == "0"

            RootScanResult(
                rootGranted = rootGranted,
                tools = parseTools(sections["TOOLS"].orEmpty()),
                interfaces = parseInterfaces(
                    sections["ADDR4"].orEmpty() + "\n" + sections["ADDR6"].orEmpty()
                ),
                hotspotInterfaceName = parseHotspotInterface(sections["HOTSPOT_CLIENTS"].orEmpty()),
                upstreamInterfaceName = parseUpstreamInterface(sections["HOTSPOT_CLIENTS"].orEmpty()),
                neighbors = parseNeighbors(sections["NEIGHBORS"].orEmpty()),
                hotspotClients = parseHotspotClients(
                    sections["HOTSPOT_CLIENTS"].orEmpty(),
                    sections["DHCP_HOSTNAMES"].orEmpty(),
                ),
                scannedAt = timestamp,
                error = if (rootGranted) null else "Root izni verilmedi veya su komutu başarısız oldu.",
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
                error = "su başlatılamadı: ${error.localizedMessage ?: "Root yöneticisi bulunamadı."}",
            )
        } catch (error: Exception) {
            RootScanResult(
                rootGranted = false,
                tools = emptyMap(),
                interfaces = emptyList(),
                hotspotInterfaceName = null,
                neighbors = emptyList(),
                hotspotClients = emptyList(),
                scannedAt = timestamp,
                error = error.localizedMessage ?: "Tarama tamamlanamadı.",
            )
        }
    }

    private fun splitSections(output: String): Map<String, String> {
        val markers = listOf("UID", "TOOLS", "ADDR4", "ADDR6", "NEIGHBORS", "HOTSPOT_CLIENTS", "DHCP_HOSTNAMES")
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
                line.endsWith(": missing") -> line.removeSuffix(": missing") to "Yok"
                line.startsWith("/") -> line.substringAfterLast('/').let { it to "Var" }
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

    private fun parseHotspotClients(section: String, dhcpSection: String): List<HotspotClient> {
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
        return clientPattern.findAll(section)
            .map { match ->
                val mac = match.groupValues[2].lowercase()
                HotspotClient(match.groupValues[1], mac, hostnamesByMac[mac])
            }
            .distinctBy { it.address to it.mac }
            .toList()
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
}
