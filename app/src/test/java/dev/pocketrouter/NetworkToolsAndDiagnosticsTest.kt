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
}
