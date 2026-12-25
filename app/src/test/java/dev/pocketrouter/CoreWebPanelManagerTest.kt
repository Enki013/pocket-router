package dev.pocketrouter

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreWebPanelManagerTest {

    @Test
    fun parseStatusReadsHotspotActive() {
        val activeJson = JSONObject()
            .put("running", true)
            .put("port", 8080)
            .put("hotspotActive", true)
            .put("interfaceName", "ap0")
        val activeStatus = CoreWebPanelManager.parseStatus(activeJson)
        assertTrue(activeStatus.hotspotActive)
        assertEquals("ap0", activeStatus.interfaceName)

        val inactiveJson = JSONObject()
            .put("running", false)
            .put("hotspotActive", false)
        val inactiveStatus = CoreWebPanelManager.parseStatus(inactiveJson)
        assertFalse(inactiveStatus.hotspotActive)
    }

    @Test
    fun parseHotspotBootStatusReadsFullLastBoot() {
        val json = JSONObject()
            .put("autoStartOnBoot", true)
            .put("delaySeconds", 12)
            .put("helperAvailable", true)
            .put(
                "lastBoot",
                JSONObject()
                    .put("bootId", "boot-123")
                    .put("done", true)
                    .put("result", "started")
                    .put("attempts", 2)
                    .put("interface", "ap_br_ap0")
                    .put("lastError", "")
                    .put("timestampMillis", 1798237757534L),
            )
        val status = CoreWebPanelManager.parseHotspotBootStatus(json)
        assertTrue(status.autoStartOnBoot)
        assertEquals(12, status.delaySeconds)
        assertTrue(status.helperAvailable)
        assertNotNull(status.lastBoot)
        assertEquals("boot-123", status.lastBoot?.bootId)
        assertTrue(status.lastBoot?.done == true)
        assertEquals("started", status.lastBoot?.result)
        assertEquals(2, status.lastBoot?.attempts)
        assertEquals("ap_br_ap0", status.lastBoot?.interfaceName)
        assertNull(status.lastBoot?.lastError)
        assertEquals(1798237757534L, status.lastBoot?.timestampMillis)
    }

    @Test
    fun parseHotspotBootStatusHandlesNullLastBootAndClampsDelay() {
        val low = CoreWebPanelManager.parseHotspotBootStatus(
            JSONObject()
                .put("autoStartOnBoot", false)
                .put("delaySeconds", -5)
                .put("helperAvailable", false),
        )
        assertEquals(0, low.delaySeconds)
        assertNull(low.lastBoot)

        val high = CoreWebPanelManager.parseHotspotBootStatus(
            JSONObject()
                .put("autoStartOnBoot", true)
                .put("delaySeconds", 999)
                .put("helperAvailable", true),
        )
        assertEquals(120, high.delaySeconds)
        assertNull(high.lastBoot)
    }

    @Test
    fun parseHotspotToggleResultHandlesSuccessPendingAndError() {
        val success = CoreWebPanelManager.parseHotspotToggleResult(
            action = "start",
            code = 200,
            json = JSONObject()
                .put("ok", true)
                .put("action", "start")
                .put("active", true)
                .put("interface", "ap0")
                .put("message", "Hotspot started."),
        )
        assertTrue(success.ok)
        assertTrue(success.active)
        assertFalse(success.pending)
        assertEquals("ap0", success.interfaceName)
        assertEquals("Hotspot started.", success.message)
        assertNull(success.error)

        val pending = CoreWebPanelManager.parseHotspotToggleResult(
            action = "start",
            code = 200,
            json = JSONObject()
                .put("ok", true)
                .put("action", "start")
                .put("active", false)
                .put("pending", true)
                .put("message", "Start requested; hotspot is still coming up."),
        )
        assertTrue(pending.ok)
        assertFalse(pending.active)
        assertTrue(pending.pending)

        val timeoutErr = CoreWebPanelManager.parseHotspotToggleResult(
            action = "stop",
            code = 504,
            json = JSONObject()
                .put("ok", false)
                .put("action", "stop")
                .put("error", "Hotspot did not stop in time."),
        )
        assertFalse(timeoutErr.ok)
        assertEquals("stop", timeoutErr.action)
        assertEquals("Hotspot did not stop in time.", timeoutErr.error)
    }
}
