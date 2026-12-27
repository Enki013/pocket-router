package dev.pocketrouter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevicePickerOptionsTest {

    @Test
    fun buildDevicePickerOptionsPrioritizesOnlineThenNamedThenUnnamedAndDeduplicates() {
        val clients = listOf(
            HotspotClient(
                address = "192.168.1.30",
                mac = "AA:BB:CC:DD:EE:03",
                name = "Zebra",
                isOnline = false,
                isPresenceKnown = true,
            ),
            HotspotClient(
                address = "10.65.176.99",
                mac = "4c:23:38:c1:f6:05",
                name = null,
                isOnline = false,
                isPresenceKnown = true,
            ),
            HotspotClient(
                address = "192.168.1.22",
                mac = "04:33:c2:88:7a:b1",
                name = "Honor Pad X9A",
                isOnline = false,
                isPresenceKnown = true,
            ),
            HotspotClient(
                address = "192.168.1.10",
                mac = "aa:bb:cc:dd:ee:01",
                name = "ClientName",
                isOnline = true,
                isPresenceKnown = true,
            ),
            HotspotClient(
                address = "192.168.1.11",
                mac = "AA:BB:CC:DD:EE:01",
                name = "Duplicate",
                isOnline = false,
                isPresenceKnown = true,
            ),
            HotspotClient(
                address = "192.168.1.20",
                mac = "aa:bb:cc:dd:ee:02",
                name = null,
                isOnline = true,
                isPresenceKnown = true,
            ),
        )
        val deviceNames = mapOf(
            "aa:bb:cc:dd:ee:01" to "MacBook",
            "4c:23:38:c1:f6:05" to "4C:23:38:C1:F6:05",
            "aa:bb:cc:dd:ee:04" to "NamedOnly",
        )
        val leases = listOf(
            NetworkPolicyManager.DhcpLeaseInfo(
                mac = "AA:BB:CC:DD:EE:02",
                ipv4 = "192.168.1.20",
                hostname = "alpha-lease",
            ),
        )

        val withoutAllNames = buildDevicePickerOptions(
            clients = clients,
            deviceNames = deviceNames,
            dhcpLeases = leases,
            includeAllDeviceNames = false,
        )
        assertEquals(
            listOf(
                "aa:bb:cc:dd:ee:02",
                "aa:bb:cc:dd:ee:01",
                "04:33:c2:88:7a:b1",
                "aa:bb:cc:dd:ee:03",
                "4c:23:38:c1:f6:05",
            ),
            withoutAllNames.map { it.id },
        )
        assertEquals("alpha-lease", withoutAllNames[0].title)
        assertTrue(withoutAllNames[0].isPresenceKnown)
        assertTrue(withoutAllNames[0].isOnline)
        assertFalse(withoutAllNames[0].isUnnamed)
        assertEquals("aa:bb:cc:dd:ee:02", withoutAllNames[0].subtitle)

        assertEquals("MacBook", withoutAllNames[1].title)
        assertTrue(withoutAllNames[1].isOnline)
        assertEquals("aa:bb:cc:dd:ee:01", withoutAllNames[1].subtitle)

        assertEquals("Honor Pad X9A", withoutAllNames[2].title)
        assertTrue(withoutAllNames[2].isPresenceKnown)
        assertFalse(withoutAllNames[2].isOnline)
        assertFalse(withoutAllNames[2].isUnnamed)
        assertEquals("04:33:c2:88:7a:b1", withoutAllNames[2].subtitle)

        assertEquals("Zebra", withoutAllNames[3].title)
        assertTrue(withoutAllNames[3].isPresenceKnown)
        assertFalse(withoutAllNames[3].isOnline)
        assertEquals("aa:bb:cc:dd:ee:03", withoutAllNames[3].subtitle)

        // MAC-as-name is treated as unnamed and sorted after named offline devices.
        assertTrue(withoutAllNames[4].isUnnamed)
        assertFalse(withoutAllNames[4].title.equals(withoutAllNames[4].id, ignoreCase = true))
        assertTrue(withoutAllNames[4].summaryLabel.contains("f6:05"))
        assertTrue(withoutAllNames[4].isPresenceKnown)
        assertFalse(withoutAllNames[4].isOnline)
        assertEquals("4c:23:38:c1:f6:05", withoutAllNames[4].subtitle)

        val withAllNames = buildDevicePickerOptions(
            clients = clients,
            deviceNames = deviceNames,
            dhcpLeases = leases,
            includeAllDeviceNames = true,
        )
        assertTrue(withAllNames.any { it.id == "aa:bb:cc:dd:ee:04" && it.title == "NamedOnly" && !it.isPresenceKnown })
    }

    @Test
    fun buildDevicePickerOptionsUsesMacAsSubtitleWhenIpIsMissing() {
        val options = buildDevicePickerOptions(
            clients = emptyList(),
            deviceNames = emptyMap(),
            extraMacs = listOf("AA:BB:CC:DD:EE:99"),
        )
        assertEquals(1, options.size)
        assertEquals("aa:bb:cc:dd:ee:99", options[0].id)
        assertTrue(options[0].isUnnamed)
        assertFalse(options[0].title.equals("aa:bb:cc:dd:ee:99", ignoreCase = true))
        assertTrue(options[0].summaryLabel.contains("ee:99"))
        assertEquals("aa:bb:cc:dd:ee:99", options[0].subtitle)
        assertFalse(options[0].isPresenceKnown)
    }

    @Test
    fun buildDevicePickerOptionsTitlePriorityMatchesSpec() {
        val client = HotspotClient(
            address = "192.168.1.50",
            mac = "aa:bb:cc:dd:ee:50",
            name = "LeaseName",
            customName = "CustomDisplay",
            isOnline = true,
            isPresenceKnown = true,
        )
        val lease = NetworkPolicyManager.DhcpLeaseInfo(
            mac = "aa:bb:cc:dd:ee:50",
            ipv4 = "192.168.1.51",
            hostname = "DhcpHost",
        )
        val withDeviceName = buildDevicePickerOptions(
            clients = listOf(client),
            deviceNames = mapOf("aa:bb:cc:dd:ee:50" to "ExplicitDeviceName"),
            dhcpLeases = listOf(lease),
        )
        assertEquals("ExplicitDeviceName", withDeviceName[0].title)

        val withDisplayName = buildDevicePickerOptions(
            clients = listOf(client),
            deviceNames = emptyMap(),
            dhcpLeases = listOf(lease),
        )
        assertEquals("CustomDisplay", withDisplayName[0].title)
    }

    @Test
    fun summarizeDeviceSelectionUsesSummaryLabelAndFormatsOverflow() {
        val options = listOf(
            DevicePickerOption("aa:01", "Unnamed device", isUnnamed = true, summaryLabel = "Unnamed (aa:01)"),
            DevicePickerOption("aa:02", "Beta"),
            DevicePickerOption("aa:03", "Gamma"),
            DevicePickerOption("aa:04", "Delta"),
            DevicePickerOption("aa:05", "Epsilon"),
        )
        assertEquals("None", summarizeDeviceSelection(options, emptySet(), "None"))
        assertEquals("Unnamed (aa:01), Gamma", summarizeDeviceSelection(options, setOf("AA:03", "aa:01"), "None"))
        assertEquals("Unnamed (aa:01), Beta, Gamma", summarizeDeviceSelection(options, setOf("aa:01", "aa:02", "aa:03"), "None"))
        assertEquals("Unnamed (aa:01), Beta, Delta +2", summarizeDeviceSelection(options, setOf("aa:01", "aa:02", "aa:04", "aa:05", "aa:ff"), "None"))
    }

    @Test
    fun summarizeCategoryOverridesFormatsDefaultOverlapCustomAndOverflow() {
        assertEquals("Default", summarizeCategoryOverrides(emptySet(), emptySet(), "Default"))
        assertEquals(
            "+Ads, -Social",
            summarizeCategoryOverrides(setOf("ads"), setOf("social"), "Default"),
        )
        // Overlap favors extra (blocked) over disabled (allowed).
        assertEquals(
            "+Ads, -Malware",
            summarizeCategoryOverrides(setOf("ADS"), setOf("ads", "malware"), "Default"),
        )
        // Custom/unknown keys fall back to raw lowercase key and >3 appends +N.
        assertEquals(
            "+Adult, +custom-cat, +Gambling +2",
            summarizeCategoryOverrides(
                setOf("adult", "gambling", "custom-cat"),
                setOf("ads", "social"),
                "Default",
            ),
        )
    }
}
