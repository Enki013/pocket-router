package dev.pocketrouter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HotspotConfigManagerTest {

    @Test
    fun testFreqToChannelAndAllowedSapParsing() {
        assertEquals(1 to "2.4 GHz", HotspotConfigManager.freqToChannel(2412))
        assertEquals(11 to "2.4 GHz", HotspotConfigManager.freqToChannel(2462))
        assertEquals(149 to "5 GHz", HotspotConfigManager.freqToChannel(5745))
        assertEquals(1 to "6 GHz", HotspotConfigManager.freqToChannel(5955))

        val raw = """
            Allowed ch in STA mode:
            2412 2437
            Allowed ch in SAP mode:
            2412 2437 2462 5745 5765
            Allowed ch in WiFi-Direct GC mode:
            2412 5180
        """.trimIndent()
        assertEquals(listOf(2412, 2437, 2462, 5745, 5765), HotspotConfigManager.parseAllowedSapChannels(raw))
    }

    @Test
    fun testScanParsingCongestionAndRuntimeInfo() {
        val scanRaw = """
                BSSID              Frequency      RSSI           Age(sec)     SSID                                 Flags
              b8:d4:bc:f0:81:a5       2412        -45            1,234        Home_Net                             [WPA2-PSK-CCMP-128][ESS]
              22:ff:87:63:5e:67       2412        -60            1,234        Neighbor 2.4                         [WPA2-PSK-CCMP-128][ESS]
              fc:3f:fc:6e:f2:8f       2437        -72            1,234        Mid_AP                               [ESS]
              fc:3f:fc:6e:f2:90       5745        -50            1,234        Fast_5G                              [WPA2-PSK-CCMP-128][ESS]
        """.trimIndent()
        val scans = HotspotConfigManager.parseScanResults(scanRaw)
        assertEquals(4, scans.size)
        assertEquals("Home_Net", scans[0].ssid)

        val report = HotspotConfigManager.analyzeChannelScan(listOf(2412, 2437, 2462, 5745, 5765), scans)
        assertEquals(2462, report.best24FreqMhz)
        assertEquals(5765, report.best5FreqMhz)

        val dump = "mCurrentSoftApInfoMap {ap0=SoftApInfo{bandwidth= 4, frequency= 5745,bssid=9a:71:ec:58:d1:5b, wifiStandard= 6, mApInstanceIdentifier= ap0}}"
        val rt = HotspotConfigManager.parseSoftApRuntimeInfo(dump, "ap0")
        assertEquals(5745, rt.freqMhz)
        assertEquals(149, rt.channel)
        assertEquals("80 MHz", rt.bandwidthLabel)
        assertEquals("Wi-Fi 6", rt.wifiStandardLabel)
    }

    @Test
    fun testWifiShareQrXmlParsingAndEscaping() {
        val wpa2Xml = """
            <WifiConfigStoreData>
              <SoftAp>
                <string name="WifiSsid">&quot;Enes;Router:5G&quot;</string>
                <boolean name="HiddenSSID" value="false" />
                <int name="SecurityType" value="1" />
                <string name="Passphrase">p@ss&amp;word:12;3\4</string>
              </SoftAp>
            </WifiConfigStoreData>
        """.trimIndent()
        val qr = HotspotConfigManager.parseWifiShareQr(wpa2Xml)
        assertNotNull(qr)
        assertEquals("Enes;Router:5G", qr!!.ssid)
        assertEquals("p@ss&word:12;3\\4", qr.passphrase)
        assertEquals("WPA2-PSK", qr.securityLabel)
        assertEquals("WIFI:T:WPA;S:Enes\\;Router\\:5G;P:p@ss&word\\:12\\;3\\\\4;;", qr.qrPayload)
        assertNotNull(QrCodeGenerator.encode(qr.qrPayload))

        val wpa3SaeXml = """
            <SoftAp>
              <string name="WifiSsid">&quot;PocketSAE&quot;</string>
              <boolean name="HiddenSSID" value="true" />
              <int name="SecurityType" value="3" />
              <string name="Passphrase">&quot;quoted&quot;</string>
            </SoftAp>
        """.trimIndent()
        val saeQr = HotspotConfigManager.parseWifiShareQr(wpa3SaeXml)
        assertNotNull(saeQr)
        assertEquals("\"quoted\"", saeQr!!.passphrase)
        assertTrue(saeQr.hidden)
        assertEquals("WIFI:T:SAE;S:PocketSAE;P:\\\"quoted\\\";H:true;;", saeQr.qrPayload)

        val openXml = """
            <SoftAp>
              <string name="WifiSsid">&quot;CafeFree&quot;</string>
              <int name="SecurityType" value="0" />
              <null name="Passphrase" />
            </SoftAp>
        """.trimIndent()
        val openQr = HotspotConfigManager.parseWifiShareQr(openXml)
        assertNotNull(openQr)
        assertEquals("", openQr!!.passphrase)
        assertEquals("WIFI:T:nopass;S:CafeFree;;", openQr.qrPayload)

        val missingPassWpa = """
            <SoftAp>
              <string name="WifiSsid">&quot;Broken&quot;</string>
              <int name="SecurityType" value="1" />
            </SoftAp>
        """.trimIndent()
        assertNull(HotspotConfigManager.parseWifiShareQr(missingPassWpa))

        val spacedSsidXml = """
            <SoftAp>
              <string name="WifiSsid">&quot; Guest &quot;</string>
              <int name="SecurityType" value="0" />
            </SoftAp>
        """.trimIndent()
        val spacedQr = HotspotConfigManager.parseWifiShareQr(spacedSsidXml)
        assertNotNull(spacedQr)
        assertEquals(" Guest ", spacedQr!!.ssid)

        val fallbackSpacedXml = """
            <SoftAp>
              <int name="SecurityType" value="0" />
            </SoftAp>
        """.trimIndent()
        val fallbackSpacedQr = HotspotConfigManager.parseWifiShareQr(fallbackSpacedXml, fallbackSsid = " Lab ")
        assertNotNull(fallbackSpacedQr)
        assertEquals(" Lab ", fallbackSpacedQr!!.ssid)
    }
}
