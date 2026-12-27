package dev.pocketrouter

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsPaketATest {

    @Test
    fun dnsFilterRoundTripPreservesPaketAFields() {
        val original = NetworkPolicyManager.DnsFilterPolicy(
            enabled = true,
            upstreamMode = NetworkPolicyManager.DnsUpstreamMode.DOH,
            upstreamUrl = "https://cloudflare-dns.com/dns-query",
            categories = listOf("ads", "malware"),
            customBlock = listOf("ads.example.com"),
            customAllow = listOf("ok.example.com"),
            localRecords = listOf(NetworkPolicyManager.LocalDnsRecord("nas.lan", "192.168.1.50")),
            autoRouterLan = true,
            autoDhcpLan = true,
            safeSearch = NetworkPolicyManager.DnsSafeSearchPolicy(
                enabled = true,
                google = true,
                youtube = true,
                bing = false,
                youtubeMode = "moderate",
            ),
            blocklists = listOf(
                NetworkPolicyManager.DnsBlocklistSource(
                    id = "oisd-small",
                    name = "OISD Small",
                    url = "https://small.oisd.nl",
                    enabled = true,
                ),
            ),
            clientPolicies = listOf(
                NetworkPolicyManager.DnsClientFilterPolicy(
                    mac = "aa:bb:cc:dd:ee:01",
                    bypassAdBlock = false,
                    forceAdBlock = true,
                    bypassSafeSearch = false,
                    forceSafeSearch = true,
                    extraCategories = listOf("social", "adult"),
                    disabledCategories = listOf("ads"),
                ),
            ),
        )

        val json = original.toJson()
        val parsed = NetworkPolicyManager.parseDnsFilter(JSONObject(json.toString()))

        assertTrue(parsed.enabled)
        assertTrue(parsed.autoDhcpLan)
        assertTrue(parsed.safeSearch.enabled)
        assertTrue(parsed.safeSearch.google)
        assertTrue(parsed.safeSearch.youtube)
        assertFalse(parsed.safeSearch.bing)
        assertEquals("moderate", parsed.safeSearch.youtubeMode)
        assertEquals(1, parsed.blocklists.size)
        assertEquals("oisd-small", parsed.blocklists[0].id)
        assertEquals("https://small.oisd.nl", parsed.blocklists[0].url)
        assertEquals(1, parsed.clientPolicies.size)
        assertEquals("aa:bb:cc:dd:ee:01", parsed.clientPolicies[0].mac)
        assertFalse(parsed.clientPolicies[0].bypassAdBlock)
        assertTrue(parsed.clientPolicies[0].forceAdBlock)
        assertTrue(parsed.clientPolicies[0].forceSafeSearch)
        assertEquals(listOf("adult", "social"), parsed.clientPolicies[0].extraCategories)
        assertEquals(listOf("ads"), parsed.clientPolicies[0].disabledCategories)
    }

    @Test
    fun dnsFilterBackwardCompatibleDefaults() {
        val oldJson = JSONObject("""{"enabled":true,"upstreamMode":"udp","categories":["ads"],"autoRouterLan":true}""")
        val parsed = NetworkPolicyManager.parseDnsFilter(oldJson)

        assertTrue(parsed.enabled)
        assertTrue(parsed.autoRouterLan)
        assertFalse(parsed.autoDhcpLan)
        assertFalse(parsed.safeSearch.enabled)
        assertTrue(parsed.blocklists.isEmpty())
        assertTrue(parsed.clientPolicies.isEmpty())
    }

    @Test
    fun dnsFilterDropsInvalidBlocklistUrlAndId() {
        val json = JSONObject(
            """
            {
              "enabled": true,
              "blocklists": [
                {"id": "bad_http", "name": "Bad", "url": "http://example.com/list.txt", "enabled": true},
                {"id": "../evil", "name": "Evil", "url": "https://example.com/list.txt", "enabled": true},
                {"id": "good-one", "name": "Good", "url": "https://small.oisd.nl", "enabled": true}
              ]
            }
            """.trimIndent(),
        )
        val parsed = NetworkPolicyManager.parseDnsFilter(json)
        assertEquals(1, parsed.blocklists.size)
        assertEquals("good-one", parsed.blocklists[0].id)
    }

    @Test
    fun deviceGroupRoundTripPreservesDnsOverrides() {
        val group = NetworkPolicyManager.DeviceGroup(
            id = "kids",
            name = "Kids",
            members = listOf("AA:BB:CC:DD:EE:02"),
            bypassAdBlock = false,
            bypassSafeSearch = false,
            forceSafeSearch = true,
            extraCategories = listOf("social", "adult"),
            disabledCategories = emptyList(),
        )
        val arr = org.json.JSONArray().put(group.toJson())
        val parsed = NetworkPolicyManager.parseGroups(arr)
        assertEquals(1, parsed.size)
        assertTrue(parsed[0].forceSafeSearch)
        assertFalse(parsed[0].bypassAdBlock)
        assertEquals(listOf("adult", "social"), parsed[0].extraCategories)
    }

    @Test
    fun blocklistUrlValidationMatchesDaemonSsrfRules() {
        val bad = listOf(
            "",
            "http://example.com/list.txt",
            "https://user:pass@example.com/list.txt",
            "https://localhost/list.txt",
            "https://router.lan/list.txt",
            "https://printer.local/list.txt",
            "https://intranet/list.txt",
            "https://127.0.0.1/list.txt",
            "https://192.168.1.1/list.txt",
            "https://10.0.0.5/list.txt",
            "https://100.64.0.1/list.txt",
            "https://198.18.0.1/list.txt",
            "https://198.19.255.254/list.txt",
            "https://169.254.169.254/latest/meta-data",
            "https://[::1]/list.txt",
            "https://[fc00::1]/list.txt",
        )
        for (url in bad) {
            assertFalse("Expected rejected URL: $url", NetworkPolicyManager.isValidBlocklistUrl(url))
        }
        val good = listOf(
            "https://small.oisd.nl",
            "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/light-onlydomains.txt",
            "https://1.1.1.1/list.txt",
        )
        for (url in good) {
            assertTrue("Expected accepted URL: $url", NetworkPolicyManager.isValidBlocklistUrl(url))
        }
    }

    @Test
    fun groupSafeSearchClearsBypassWhenForcedAndPreservesUnrelatedEdits() {
        val existingBypassGroup = NetworkPolicyManager.DeviceGroup(
            id = "trusted",
            name = "Trusted",
            bypassSafeSearch = true,
            forceSafeSearch = false,
        )
        // Unrelated edit keeps bypassSafeSearch=true.
        assertTrue(NetworkPolicyManager.resolveGroupBypassSafeSearch(existingBypassGroup, forceSafeSearch = false))
        // Enabling Force SafeSearch clears bypassSafeSearch so conflicting flags are not saved.
        assertFalse(NetworkPolicyManager.resolveGroupBypassSafeSearch(existingBypassGroup, forceSafeSearch = true))

        val conflicting = existingBypassGroup.copy(forceSafeSearch = true)
        assertTrue(NetworkPolicyManager.hasConflictingGroupSafeSearch(conflicting))
        val resolved = existingBypassGroup.copy(
            bypassSafeSearch = NetworkPolicyManager.resolveGroupBypassSafeSearch(existingBypassGroup, forceSafeSearch = true),
            forceSafeSearch = true,
        )
        assertFalse(NetworkPolicyManager.hasConflictingGroupSafeSearch(resolved))
    }

    @Test
    fun clientPolicyEditorLoadsExistingRulesAndPreservesNonChipCategories() {
        val existing = NetworkPolicyManager.DnsClientFilterPolicy(
            mac = "aa:bb:cc:dd:ee:01",
            bypassAdBlock = false,
            forceAdBlock = false,
            forceSafeSearch = true,
            bypassSafeSearch = false,
            extraCategories = listOf("custom-cat", "malware", "social"),
            disabledCategories = listOf("ads", "hidden-dis"),
        )
        val policies = listOf(existing)

        // Selecting an existing device initializes controls with its current rules.
        val loadedDraft = NetworkPolicyManager.loadDnsClientPolicyDraft("AA:BB:CC:DD:EE:01", policies)
        assertTrue(loadedDraft.forceSafeSearch)
        assertFalse(loadedDraft.forceAdBlock)
        assertEquals(setOf("custom-cat", "malware", "social"), loadedDraft.extraCategories)
        assertEquals(setOf("ads", "hidden-dis"), loadedDraft.disabledCategories)

        // Selecting a new device keeps empty defaults.
        val newDraft = NetworkPolicyManager.loadDnsClientPolicyDraft("aa:bb:cc:dd:ee:99", policies)
        assertFalse(newDraft.forceSafeSearch)
        assertFalse(newDraft.forceAdBlock)
        assertTrue(newDraft.extraCategories.isEmpty())
        assertTrue(newDraft.disabledCategories.isEmpty())

        // Adding Force AdBlock, +adult, +ads (overrides -ads), and -gambling preserves
        // forceSafeSearch, hidden categories ("custom-cat", "hidden-dis"), and excludes overlap.
        val updated = NetworkPolicyManager.buildDnsClientFilterPolicy(
            mac = loadedDraft.mac,
            bypassAdBlock = loadedDraft.bypassAdBlock,
            forceAdBlock = true,
            forceSafeSearch = loadedDraft.forceSafeSearch,
            bypassSafeSearch = loadedDraft.bypassSafeSearch,
            selectedExtraCategories = setOf("social", "adult", "ads"),
            existingPolicy = existing,
            selectedDisabledCategories = setOf("ads", "gambling"),
        )
        assertTrue(updated.forceAdBlock)
        assertTrue(updated.forceSafeSearch)
        assertEquals(listOf("ads", "adult", "custom-cat", "social"), updated.extraCategories)
        assertEquals(listOf("gambling", "hidden-dis"), updated.disabledCategories)
    }
}
