package dev.pocketrouter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeGeneratorTest {
    @Test
    fun formatInfoBitsMatchesIsoSpec() {
        // ISO/IEC 18004 Annex C: ECC Level L (01), mask 0 (000) -> 0x77C4
        assertEquals(0x77C4, QrCodeGenerator.formatInfoBits(1, 0))
    }

    @Test
    fun versionInfoBitsMatchesIsoSpec() {
        // ISO/IEC 18004 Annex D: Version 7 -> 0x07C94
        assertEquals(0x07C94, QrCodeGenerator.versionInfoBits(7))
    }

    @Test
    fun emptyAndOversizedInputsReturnNull() {
        assertNull(QrCodeGenerator.encode(""))
        assertNull(QrCodeGenerator.encode("A".repeat(520)))
    }

    @Test
    fun shortVoucherEncodesAsVersion1WithValidFindersAndTiming() {
        val qr = QrCodeGenerator.encode("ABCD-EFGH")
        assertNotNull(qr)
        qr!!
        assertEquals(1, qr.version)
        assertEquals(21, qr.size)
        assertFinderPatterns(qr)
        assertTimingPatterns(qr)
        assertTrue("Dark module at (8, 13)", qr[8, 13])
    }

    @Test
    fun webPanelUrlEncodesAsVersion2() {
        val qr = QrCodeGenerator.encode("https://192.168.43.1:8080")
        assertNotNull(qr)
        qr!!
        assertEquals(2, qr.version)
        assertEquals(25, qr.size)
        assertFinderPatterns(qr)
        assertTimingPatterns(qr)
        assertTrue("Dark module at (8, 17)", qr[8, 17])
    }

    @Test
    fun wireGuardConfigEncodesCleanlyWithVersionInfo() {
        val wgConf = """
            [Interface]
            PrivateKey = c3VwZXJzZWNyZXRrZXkxMjM0NTY3ODkwMTIzNDU2Nzg=
            Address = 10.66.0.2/32
            DNS = 1.1.1.1

            [Peer]
            PublicKey = cHViX2tleV8xMjM0NTY3ODkwMTIzNDU2Nzg5MDEyMzQ=
            Endpoint = 192.168.1.50:51820
            AllowedIPs = 0.0.0.0/0, ::/0
            PersistentKeepalive = 25
        """.trimIndent()
        val qr = QrCodeGenerator.encode(wgConf)
        assertNotNull(qr)
        qr!!
        assertEquals(10, qr.version)
        assertEquals(57, qr.size)
        assertFinderPatterns(qr)
        assertTimingPatterns(qr)
        assertTrue("Dark module at (8, size-8)", qr[8, qr.size - 8])
        // Check version info bits placed at both corners
        val expectedBits = QrCodeGenerator.versionInfoBits(qr.version)
        for (i in 0 until 18) {
            val expectedDark = ((expectedBits ushr i) and 1) != 0
            val a = qr.size - 11 + (i % 3)
            val b = i / 3
            assertEquals("Top-right version bit $i", expectedDark, qr[a, b])
            assertEquals("Bottom-left version bit $i", expectedDark, qr[b, a])
        }
    }

    private fun assertFinderPatterns(qr: QrMatrix) {
        val corners = listOf(0 to 0, (qr.size - 7) to 0, 0 to (qr.size - 7))
        for ((ox, oy) in corners) {
            for (dy in 0..6) {
                for (dx in 0..6) {
                    val expected = dx == 0 || dx == 6 || dy == 0 || dy == 6 || (dx in 2..4 && dy in 2..4)
                    assertEquals("Finder ($ox,$oy)+($dx,$dy)", expected, qr[ox + dx, oy + dy])
                }
            }
        }
    }

    private fun assertTimingPatterns(qr: QrMatrix) {
        for (i in 8 until qr.size - 8) {
            val expected = (i % 2) == 0
            assertEquals("Horizontal timing x=$i", expected, qr[i, 6])
            assertEquals("Vertical timing y=$i", expected, qr[6, i])
        }
    }
}
