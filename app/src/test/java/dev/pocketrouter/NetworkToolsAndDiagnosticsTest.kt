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
        assertEquals("Çok iyi", full.signalLabel())
        assertEquals("1s 2dk", full.formatDuration())
        assertEquals("-52 dBm (Çok iyi) · 866.5 / 433 Mbps · 1s 2dk", full.formatSummary())

        val partial = WifiStationInfo(mac = "aa:bb:cc:dd:ee:02", txBitrateMbps = 150.0)
        assertEquals("Bilinmiyor", partial.signalLabel())
        assertEquals("TX 150 Mbps", partial.formatSummary())
    }
}
