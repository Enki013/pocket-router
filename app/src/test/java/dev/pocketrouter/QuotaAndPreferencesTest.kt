package dev.pocketrouter

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuotaAndPreferencesTest {

    @Test
    fun testClientScheduleValidationAndRoundTrip() {
        assertTrue(ClientSchedule.isValidClock("00:00"))
        assertTrue(ClientSchedule.isValidClock("23:59"))
        assertFalse(ClientSchedule.isValidClock("24:00"))
        assertFalse(ClientSchedule.isValidClock("7:00"))

        val raw = JSONObject()
            .put("enabled", true)
            .put("mode", "throttle")
            .put("startTime", "22:30")
            .put("endTime", "06:15")
            .put("days", "513")
            .put("throttleMbps", 9999)
        val parsed = ClientSchedule.fromJson(raw)
        assertTrue(parsed.enabled)
        assertEquals("throttle", parsed.mode)
        assertEquals("135", parsed.days)
        assertEquals(1000, parsed.throttleMbps)

        val reparsed = ClientSchedule.fromJson(parsed.toJson())
        assertEquals(parsed, reparsed)
    }

    @Test
    fun testClientRulesDefaultsAndRoundTrip() {
        val def = ClientRules()
        assertTrue(def.isDefault)
        val modified = ClientRules(
            throttleMbps = 2,
            blockUntilEpoch = 1_800_000_000L,
            schedule = ClientSchedule(enabled = true, mode = "block", startTime = "23:00", endTime = "07:00"),
        )
        assertFalse(modified.isDefault)
        val reparsed = ClientRules.fromJson(modified.toJson())
        assertEquals(modified, reparsed)
    }

    @Test
    fun testSpeedUnitConversionsAndFormatting() {
        assertEquals(SpeedUnit.MBPS, SpeedUnit.fromKey("unknown"))
        assertEquals(SpeedUnit.MBS, SpeedUnit.fromKey("mbs"))

        assertEquals("1.5", formatSpeedLimitInput(12, SpeedUnit.MBS))
        assertEquals("12", formatSpeedLimitInput(12, SpeedUnit.MBPS))
        assertEquals("1.5 MB/s", formatSpeedEquivalent(12, SpeedUnit.MBPS))
        assertEquals("12 Mbit/s", formatSpeedEquivalent(12, SpeedUnit.MBS))

        assertEquals(12, parseSpeedLimitToMbps("1,5", SpeedUnit.MBS))
        assertEquals(12, parseSpeedLimitToMbps("1.5", SpeedUnit.MBS))
        assertEquals(0, parseSpeedLimitToMbps("0", SpeedUnit.MBS))
        assertNull(parseSpeedLimitToMbps("-5", SpeedUnit.MBPS))
        assertNull(parseSpeedLimitToMbps("1500", SpeedUnit.MBPS))

        assertEquals("0 B/s", formatSpeed(0L))
        assertEquals("512 B/s", formatSpeed(512L))
        assertEquals("2.0 KB/s", formatSpeed(2048L))
        assertEquals("1.00 MB/s", formatSpeed(1_048_576L))

        assertEquals("0 B", formatBytes(0L))
        assertEquals("60 B", formatBytes(60L))
        assertEquals("1.5 KB", formatBytes(1_536L))
        assertEquals("5.0 MB", formatBytes(5_242_880L))
        assertEquals("1.50 GB", formatBytes(1_610_612_736L))

        assertEquals(500L, computeRate(2000L, 1000L, 2000L))
        assertEquals(0L, computeRate(500L, 1000L, 1000L))
        assertEquals(1_073_741_824L, quotaBytes("1", "GB"))
        assertEquals(10_485_760L, quotaBytes("10", "MB"))
        assertNull(quotaBytes("0", "GB"))
    }

    @Test
    fun testParsePresenceNameIgnoresJsonNullAndLiteralNull() {
        assertNull(parsePresenceName(JSONObject()))
        assertNull(parsePresenceName(JSONObject().put("name", JSONObject.NULL)))
        assertNull(parsePresenceName(JSONObject().put("name", "")))
        assertNull(parsePresenceName(JSONObject().put("name", "   ")))
        assertNull(parsePresenceName(JSONObject().put("name", "null")))
        assertNull(parsePresenceName(JSONObject().put("name", "NULL")))
        assertEquals("mackbook", parsePresenceName(JSONObject().put("name", "mackbook")))
    }
}
