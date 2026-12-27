package dev.pocketrouter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkToolsAndDiagnosticsTest {

    @Test
    fun testHostAndMacValidation() {
        assertTrue(NetworkToolsManager.isValidHost("1.1.1.1"))
        assertTrue(NetworkToolsManager.isValidHost("2001:4860:4860::8888"))
        assertTrue(NetworkToolsManager.isValidHost("example.com"))
        assertFalse(NetworkToolsManager.isValidHost("-c 1 1.1.1.1"))
        assertFalse(NetworkToolsManager.isValidHost("1.1.1.1;id"))
        assertFalse(NetworkToolsManager.isValidHost("   "))

        assertTrue(NetworkToolsManager.isValidMac("aa:bb:cc:dd:ee:ff"))
        assertTrue(NetworkToolsManager.isValidMac("AA:11:22:33:44:55"))
        assertFalse(NetworkToolsManager.isValidMac("aa:bb:cc:dd:ee"))
        assertFalse(NetworkToolsManager.isValidMac("zz:bb:cc:dd:ee:ff"))
    }

    @Test
    fun testWifiStationInfoFormatting() {
        val full = WifiStationInfo(
            mac = "aa:bb:cc:dd:ee:01",
            signalDbm = -52,
            txBitrateMbps = 866.5,
            rxBitrateMbps = 433.0,
            connectedSeconds = 3720L,
        )
        val partial = WifiStationInfo(mac = "aa:bb:cc:dd:ee:02", txBitrateMbps = 150.0)
        try {
            AppLocale.overrideForTest(AppLanguage.TURKISH)
            assertEquals("Çok iyi", full.signalLabel())
            assertEquals("1s 2dk", full.formatDuration())
            assertEquals("-52 dBm (Çok iyi) · 866.5 / 433 Mbps · 1s 2dk", full.formatSummary())
            assertEquals("Bilinmiyor", partial.signalLabel())
            assertEquals("TX 150 Mbps", partial.formatSummary())
            assertEquals("Günlük", QuotaPeriod.DAILY.label)
            assertEquals("Genel ayarı izle", NetworkPolicyManager.DnsClientMode.INHERIT.label)

            AppLocale.overrideForTest(AppLanguage.ENGLISH)
            assertEquals("Excellent", full.signalLabel())
            assertEquals("1h 2m", full.formatDuration())
            assertEquals("-52 dBm (Excellent) · 866.5 / 433 Mbps · 1h 2m", full.formatSummary())
            assertEquals("Unknown", partial.signalLabel())
            assertEquals("TX 150 Mbps", partial.formatSummary())
            assertEquals("Daily", QuotaPeriod.DAILY.label)
            assertEquals("Follow global", NetworkPolicyManager.DnsClientMode.INHERIT.label)
        } finally {
            AppLocale.overrideForTest(null)
        }
    }

    @Test
    fun testParsePocketdDhcpLeasesAndKnownDevices() {
        val statusJson = """
            {
              "dhcpLeases": [
                {"mac": "8E:D2:1B:42:20:E9", "ipv4": "192.168.1.2", "hostname": "mbp", "reservedHostname": "mackbook"},
                {"mac": "bad-mac", "ipv4": "192.168.1.3", "hostname": "bad"},
                {"mac": "02:a5:9e:c1:4d:99", "ipv4": "fe80::1", "hostname": "v6only"}
              ]
            }
        """.trimIndent()
        val leases = RootDiagnostics.parsePocketdDhcpLeases(statusJson)
        assertEquals(1, leases.size)
        assertEquals("192.168.1.2" to "mackbook", leases["8e:d2:1b:42:20:e9"])

        val knownJson = """
            [
              {"mac":"8E:D2:1B:42:20:E9","address":"192.168.1.2","firstSeenAtMillis":100,"lastSeenAtMillis":200},
              {"mac":"invalid","address":"192.168.1.9","firstSeenAtMillis":100,"lastSeenAtMillis":200},
              {"mac":"02:a5:9e:c1:4d:99","address":"","firstSeenAtMillis":100,"lastSeenAtMillis":200}
            ]
        """.trimIndent()
        val known = RootDiagnostics.parsePocketdKnownDevices(knownJson)
        assertEquals(1, known.size)
        assertEquals("8e:d2:1b:42:20:e9", known[0].mac)
        assertEquals("192.168.1.2", known[0].address)
        assertEquals(100L, known[0].firstSeenAtMillis)
        assertEquals(200L, known[0].lastSeenAtMillis)
    }

    @Test
    fun testParseHotspotClientsFallsBackToNeighborsAndWifiStations() {
        val leases = mapOf(
            "8e:d2:1b:42:20:e9" to ("192.168.1.2" to "mackbook"),
            "02:a5:9e:c1:4d:99" to ("192.168.1.20" to "tablet"),
            "9c:97:1b:12:d3:88" to ("192.168.1.21" to "offline-pc"),
        )
        val neighbors = listOf(
            NetworkNeighbor("192.168.1.2", "8e:d2:1b:42:20:e9", "ap0", "REACHABLE"),
            NetworkNeighbor("192.168.1.21", "9c:97:1b:12:d3:88", "ap0", "FAILED"),
            NetworkNeighbor("192.168.0.5", "aa:bb:cc:dd:ee:11", "wlan0", "REACHABLE"),
        )
        val stations = mapOf(
            "02:a5:9e:c1:4d:99" to WifiStationInfo(mac = "02:a5:9e:c1:4d:99", signalDbm = -60),
        )
        val clients = RootDiagnostics.parseHotspotClients(
            section = "Client Information:",
            dhcpSection = "",
            hotspotInterfaceName = "ap0",
            neighbors = neighbors,
            wifiStations = stations,
            pocketdDhcpLeases = leases,
        )
        assertEquals(2, clients.size)
        assertEquals("192.168.1.2", clients[0].address)
        assertEquals("8e:d2:1b:42:20:e9", clients[0].mac)
        assertEquals("mackbook", clients[0].name)
        assertEquals("192.168.1.20", clients[1].address)
        assertEquals("02:a5:9e:c1:4d:99", clients[1].mac)
        assertEquals("tablet", clients[1].name)
    }
}
