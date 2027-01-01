package dev.pocketrouter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkPolicyManagerTest {

    @Test
    fun testIpAndCidrValidators() {
        assertTrue(NetworkPolicyManager.isValidDnsIpv4("1.1.1.1"))
        assertTrue(NetworkPolicyManager.isValidDnsIpv4("8.8.4.4"))
        assertFalse(NetworkPolicyManager.isValidDnsIpv4("0.0.0.0"))
        assertFalse(NetworkPolicyManager.isValidDnsIpv4("127.0.0.1"))
        assertFalse(NetworkPolicyManager.isValidDnsIpv4("224.0.0.1"))
        assertFalse(NetworkPolicyManager.isValidDnsIpv4("999.1.1.1"))

        assertTrue(NetworkPolicyManager.isValidIpv4Cidr("10.0.0.0/8"))
        assertFalse(NetworkPolicyManager.isValidIpv4Cidr("10.0.0.0/0"))
        assertFalse(NetworkPolicyManager.isValidIpv4Cidr("10.0.0.0/33"))

        assertTrue(NetworkPolicyManager.isValidIpv6("2001:db8::1"))
        assertTrue(NetworkPolicyManager.isValidIpv6("fe80::1"))
        assertFalse(NetworkPolicyManager.isValidIpv6("::"))
        assertFalse(NetworkPolicyManager.isValidIpv6("1.1.1.1"))

        assertTrue(NetworkPolicyManager.isValidIpv6Cidr("2001:db8:42::/48"))
        assertFalse(NetworkPolicyManager.isValidIpv6Cidr("::/0"))
        assertFalse(NetworkPolicyManager.isValidIpv6Cidr("2001:db8::/129"))

        assertTrue(NetworkPolicyManager.isValidIpCidr("192.168.10.0/24"))
        assertTrue(NetworkPolicyManager.isValidIpCidr("2001:db8::/32"))

        assertTrue(NetworkPolicyManager.isValidTargetIp("10.65.176.20"))
        assertTrue(NetworkPolicyManager.isValidTargetIp("2001:db8::20"))
        assertFalse(NetworkPolicyManager.isValidTargetIp("fe80::1"))
        assertFalse(NetworkPolicyManager.isValidTargetIp("127.0.0.1"))

        assertTrue(NetworkPolicyManager.isValidFirewallDest("198.51.100.42"))
        assertTrue(NetworkPolicyManager.isValidFirewallDest("198.51.100.0/24"))
        assertTrue(NetworkPolicyManager.isValidFirewallDest("2001:db8:42::/48"))
        assertFalse(NetworkPolicyManager.isValidFirewallDest("0.0.0.0"))
        assertFalse(NetworkPolicyManager.isValidFirewallDest("::/0"))
    }

    @Test
    fun testPortDomainAndGroupValidators() {
        assertTrue(NetworkPolicyManager.isValidFirewallPortSpec("443"))
        assertTrue(NetworkPolicyManager.isValidFirewallPortSpec("8000:8080"))
        assertFalse(NetworkPolicyManager.isValidFirewallPortSpec("9000:8000"))
        assertFalse(NetworkPolicyManager.isValidFirewallPortSpec("0"))
        assertFalse(NetworkPolicyManager.isValidFirewallPortSpec("70000"))

        assertEquals(listOf(22, 445, 3389), NetworkPolicyManager.parsePorts("3389, 22 445, 22"))
        assertNull(NetworkPolicyManager.parsePorts("99999"))
        assertEquals(emptyList<Int>(), NetworkPolicyManager.parsePorts("   "))

        assertTrue(NetworkPolicyManager.isValidDomain("router.lan"))
        assertTrue(NetworkPolicyManager.isValidDomain("*.doubleclick.net"))
        assertFalse(NetworkPolicyManager.isValidDomain("-bad.com"))
        assertEquals(listOf("ads.example.com", "tracker.io"), NetworkPolicyManager.parseDomainList("tracker.io\n*.ads.example.com; -bad.com; not_valid!"))

        assertTrue(NetworkPolicyManager.isValidGroupId("cocuklar"))
        assertTrue(NetworkPolicyManager.isValidGroupId("iot_2-home"))
        assertFalse(NetworkPolicyManager.isValidGroupId("bad id!"))
    }

    @Test
    fun testFullNetworkStateRoundTripAndCrossGroupDedup() {
        val original = NetworkPolicyManager.NetworkState(
            dns = NetworkPolicyManager.DnsPolicy(
                enabled = true,
                server = "1.1.1.1",
                enforce = true,
                clients = listOf(
                    NetworkPolicyManager.DnsClientOverride("aa:bb:cc:dd:ee:01", NetworkPolicyManager.DnsClientMode.CUSTOM, "1.1.1.3"),
                ),
                filter = NetworkPolicyManager.DnsFilterPolicy(
                    enabled = true,
                    upstreamMode = NetworkPolicyManager.DnsUpstreamMode.DOH,
                    upstreamUrl = "https://cloudflare-dns.com/dns-query",
                    categories = listOf("ads", "malware"),
                    customBlock = listOf("bad.example"),
                    customAllow = listOf("good.example"),
                    localRecords = listOf(NetworkPolicyManager.LocalDnsRecord("nas.lan", "10.65.176.50")),
                    autoRouterLan = true,
                ),
            ),
            firewall = NetworkPolicyManager.FirewallPolicy(
                clientIsolation = true,
                blockRouterAccess = true,
                blockIpv6 = false,
                allowWebPanel = true,
                webPanelPort = 8080,
                blockedPorts = listOf(22, 445),
                allowlistMode = false,
                allowlistClients = listOf("aa:bb:cc:dd:ee:02"),
                synFloodProtection = true,
                synRatePerSec = 30,
                synBurst = 60,
                rules = listOf(
                    NetworkPolicyManager.FirewallRule(true, "v4", "aa:bb:cc:dd:ee:01", NetworkPolicyManager.FirewallAction.DROP, NetworkPolicyManager.FirewallProtocol.TCP, "198.51.100.42", "443"),
                    NetworkPolicyManager.FirewallRule(true, "v6", "", NetworkPolicyManager.FirewallAction.DROP, NetworkPolicyManager.FirewallProtocol.ICMPV6, "2001:db8:42::/48", ""),
                ),
            ),
            qos = NetworkPolicyManager.QosPolicy(
                enabled = true,
                profile = NetworkPolicyManager.QosProfile.GAMING,
                fairQueue = true,
                shaperMode = NetworkPolicyManager.ShaperMode.HTB,
                totalDownMbps = 50,
                totalUpMbps = 20,
                minGuaranteePct = 35,
                clients = listOf(NetworkPolicyManager.QosClientOverride("aa:bb:cc:dd:ee:01", NetworkPolicyManager.QosPriority.HIGH)),
            ),
            vpn = NetworkPolicyManager.VpnPolicy(enabled = true, interfaceName = "tun0", mode = NetworkPolicyManager.VpnMode.SELECTED, killSwitch = true),
            wan = NetworkPolicyManager.WanPolicy(mode = NetworkPolicyManager.WanMode.WIFI, failoverEnabled = true, backupMode = NetworkPolicyManager.WanMode.CELLULAR, watchdogHost = "1.1.1.1", checkIntervalSec = 10, failThreshold = 2),
            portForwards = listOf(
                NetworkPolicyManager.PortForwardRule(true, "web4", NetworkPolicyManager.PortForwardProtocol.TCP, 8443, "10.65.176.20", "", 443),
                NetworkPolicyManager.PortForwardRule(true, "web6", NetworkPolicyManager.PortForwardProtocol.TCP, 9443, "2001:db8::20", "", 443),
            ),
            staticRoutes = listOf(
                NetworkPolicyManager.StaticRouteRule(true, "r4", "192.168.10.0/24", "10.65.176.2", "ap0"),
                NetworkPolicyManager.StaticRouteRule(true, "r6", "2001:db8:99::/48", "10.0.0.1", "ap0"),
            ),
            alerts = NetworkPolicyManager.AlertPolicy(enabled = true, webhookUrl = "https://example.com/hook"),
            groups = listOf(
                NetworkPolicyManager.DeviceGroup("kids", "Çocuklar", listOf("aa:bb:cc:dd:ee:01", "aa:bb:cc:dd:ee:02"), 5, 2, ClientSchedule(true, "block", "22:00", "07:00", "1234567", 1), NetworkPolicyManager.DnsClientMode.CUSTOM, "1.1.1.3", NetworkPolicyManager.QosPriority.LOW),
                NetworkPolicyManager.DeviceGroup("guest", "Misafirler", listOf("aa:bb:cc:dd:ee:01", "aa:bb:cc:dd:ee:03"), 10, 5),
            ),
            dhcp = NetworkPolicyManager.DhcpPolicy(
                enabled = true,
                mode = NetworkPolicyManager.DhcpMode.FULL,
                customSubnet = "192.168.50.1/24",
                poolStart = "192.168.50.100",
                poolEnd = "192.168.50.200",
                leaseSeconds = 7200,
                dnsServer = "1.1.1.1",
                reservations = listOf(
                    NetworkPolicyManager.DhcpReservation("aa:bb:cc:dd:ee:01", "192.168.50.10", "nas"),
                ),
            ),
        )

        assertTrue(NetworkPolicyManager.isValidHostIpv4Cidr("192.168.50.1/24"))
        assertFalse(NetworkPolicyManager.isValidHostIpv4Cidr("192.168.50.0/24"))
        assertFalse(NetworkPolicyManager.isValidHostIpv4Cidr("192.168.50.255/24"))

        val reparsed = NetworkPolicyManager.parseConfig(original.toConfigJson())
        assertTrue(reparsed.dhcp.enabled)
        assertEquals(NetworkPolicyManager.DhcpMode.FULL, reparsed.dhcp.mode)
        assertEquals("192.168.50.1/24", reparsed.dhcp.customSubnet)
        assertEquals(7200, reparsed.dhcp.leaseSeconds)
        assertEquals(1, reparsed.dhcp.reservations.size)
        assertEquals("192.168.50.10", reparsed.dhcp.reservations[0].ipv4)
        assertEquals(NetworkPolicyManager.DnsUpstreamMode.DOH, reparsed.dns.filter.upstreamMode)
        assertEquals(1, reparsed.dns.filter.localRecords.size)
        assertTrue(reparsed.firewall.synFloodProtection)
        assertEquals(30, reparsed.firewall.synRatePerSec)
        assertEquals(2, reparsed.firewall.rules.size)
        assertEquals(NetworkPolicyManager.FirewallProtocol.ICMPV6, reparsed.firewall.rules[1].protocol)
        assertEquals(NetworkPolicyManager.ShaperMode.HTB, reparsed.qos.shaperMode)
        assertEquals(50L, reparsed.qos.totalDownMbps)
        assertEquals(35, reparsed.qos.minGuaranteePct)
        assertEquals(2, reparsed.portForwards.size)
        assertEquals("2001:db8::20", reparsed.portForwards[1].targetIp)
        // Mixed IPv6 destination with IPv4 gateway must drop the mismatched gateway.
        assertEquals("", reparsed.staticRoutes[1].gateway)
        // Cross-group MAC deduplication: aa:bb:cc:dd:ee:01 stays in "kids".
        assertEquals("kids", reparsed.groupForMac("aa:bb:cc:dd:ee:01")?.id)
        assertEquals(listOf("aa:bb:cc:dd:ee:03"), reparsed.groups[1].members)
    }

    @Test
    fun testWireGuardConfParseRenderAndOpenVpnSanitize() {
        val keyA = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { (it + 1).toByte() })
        val keyB = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { (it + 40).toByte() })
        val psk = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { (it + 80).toByte() })
        assertTrue(NetworkPolicyManager.isValidWgKey32(keyA))
        assertFalse(NetworkPolicyManager.isValidWgKey32("not-a-key"))

        val rendered = NetworkPolicyManager.renderWireGuardClientConf(
            serverPubKey = keyB,
            serverEndpoint = "vpn.example.com:51820",
            clientPrivKey = keyA,
            clientAddress = "10.66.0.2/32",
            dns = "1.1.1.1",
            presharedKey = psk,
        )
        val parsed = NetworkPolicyManager.parseWireGuardConf(rendered).getOrThrow()
        assertTrue(parsed.enabled)
        assertEquals(NetworkPolicyManager.WgRole.CLIENT, parsed.role)
        assertEquals(keyA, parsed.privateKey)
        assertEquals("10.66.0.2/32", parsed.address)
        assertEquals(1, parsed.peers.size)
        assertEquals(keyB, parsed.peers[0].publicKey)
        assertEquals(psk, parsed.peers[0].presharedKey)
        assertEquals("vpn.example.com:51820", parsed.peers[0].endpoint)
        assertEquals(25, parsed.peers[0].persistentKeepalive)

        val redacted = parsed.toJson(includeSecrets = false)
        assertFalse(redacted.has("privateKey"))
        assertTrue(redacted.getBoolean("hasPrivateKey"))
        assertFalse(redacted.getJSONArray("peers").getJSONObject(0).has("presharedKey"))

        val ovpn = NetworkPolicyManager.sanitizeOpenVpnText(
            "client\nproto tcp\nremote 198.51.100.5 443\nup /bin/sh -c id\nplugin /tmp/x.so\nscript-security 3\n",
        ).getOrThrow()
        assertEquals("198.51.100.5", ovpn.remote)
        assertEquals("tcp", ovpn.proto)
        assertEquals(443, ovpn.port)
        assertFalse(ovpn.cleaned.contains("/bin/sh"))
        assertFalse(ovpn.cleaned.contains("/tmp/x.so"))
        assertTrue(ovpn.cleaned.contains("script-security 1"))
    }

    @Test
    fun testPortalPolicyAndVoucherCode() {
        val code = NetworkPolicyManager.generateVoucherCode()
        assertTrue(NetworkPolicyManager.isValidVoucherCode(code))
        assertEquals(9, code.length)
        assertFalse(NetworkPolicyManager.isValidVoucherCode("ab"))

        val portal = NetworkPolicyManager.PortalPolicy(
            enabled = true,
            mode = NetworkPolicyManager.PortalMode.BOTH,
            title = "Misafir",
            message = "Hoş geldiniz",
            sessionMinutes = 90,
            bypassMacs = listOf("AA:BB:CC:DD:EE:01", "aa:bb:cc:dd:ee:01"),
            vouchers = listOf(NetworkPolicyManager.PortalVoucher(code = "test-2026", label = "VIP", durationMinutes = 120, maxUses = 3, enabled = true)),
        )
        val parsed = NetworkPolicyManager.parsePortalPolicy(portal.toJson())
        assertTrue(parsed.enabled)
        assertEquals(NetworkPolicyManager.PortalMode.BOTH, parsed.mode)
        assertEquals(90, parsed.sessionMinutes)
        assertEquals(listOf("aa:bb:cc:dd:ee:01"), parsed.bypassMacs)
        assertEquals(1, parsed.vouchers.size)
        assertEquals("TEST-2026", parsed.vouchers[0].code)
        assertEquals(3, parsed.vouchers[0].maxUses)
    }

    @Test
    fun testDhcpPoolDnsUpstreamAndBackupPreviewValidators() {
        assertNull(NetworkPolicyManager.validateDhcpPool("", "", ""))
        assertNull(NetworkPolicyManager.validateDhcpPool("192.168.50.1/24", "192.168.50.10", "192.168.50.200"))
        assertNotNull(NetworkPolicyManager.validateDhcpPool("", "192.168.50.10", ""))
        assertNotNull(NetworkPolicyManager.validateDhcpPool("", "192.168.50.200", "192.168.50.10"))
        assertNotNull(NetworkPolicyManager.validateDhcpPool("192.168.50.1/24", "192.168.50.1", "192.168.50.50"))
        assertNotNull(NetworkPolicyManager.validateDhcpPool("192.168.50.1/24", "192.168.51.10", "192.168.51.50"))

        assertTrue(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.DOH, ""))
        assertTrue(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.DOH, "   "))
        assertTrue(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.DOH, "https://cloudflare-dns.com/dns-query"))
        assertFalse(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.DOH, "http://cloudflare-dns.com/dns-query"))
        assertFalse(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.DOH, "not a url"))

        assertTrue(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.DOT, ""))
        assertTrue(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.DOT, "1.1.1.1:853"))
        assertTrue(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.DOT, "dns.quad9.net"))
        assertFalse(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.DOT, "1.1.1.1:99999"))

        assertTrue(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.UDP, ""))
        assertTrue(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.UDP, "1.1.1.1"))
        assertTrue(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.UDP, "9.9.9.9:5353"))
        assertFalse(NetworkPolicyManager.isValidDnsUpstreamUrl(NetworkPolicyManager.DnsUpstreamMode.UDP, "https://1.1.1.1"))

        assertTrue(NetworkPolicyManager.portSpecMatchesPort(listOf(22, 8080, 8443), 8080))
        assertFalse(NetworkPolicyManager.portSpecMatchesPort(listOf(22, 445), 8080))

        val validBackupJson = """
            {
              "version": 1,
              "exportedAtMillis": 1735000000000,
              "includeCounters": true,
              "clients": [
                {"mac": "aa:bb:cc:dd:ee:01", "config": "ap0|192.168.43.10|aa:bb:cc:dd:ee:01|120|1073741824|0|0"}
              ],
              "deviceNames": {"aa:bb:cc:dd:ee:01": "Macbook"},
              "networkPolicy": {
                "dhcp": {"enabled": true, "mode": "full", "customSubnet": "192.168.77.1/24"},
                "firewall": {"allowlistMode": true, "allowWebPanel": false}
              }
            }
        """.trimIndent()
        val (preview, err) = BackupManager.preview("router-backup.json", validBackupJson)
        assertNull(err)
        assertNotNull(preview)
        assertEquals(1, preview!!.clientCount)
        assertEquals(1, preview.nameCount)
        assertTrue(preview.includeCounters)
        assertEquals("192.168.77.1/24", preview.customDhcpSubnet)
        assertTrue(preview.strictFirewallWarning)

        val (badPreview, badErr) = BackupManager.preview("bad.json", """{"version": 99}""")
        assertNull(badPreview)
        assertNotNull(badErr)
    }

    @Test
    fun testSpeedUnitConversionsAndFirewallDefault() {
        assertEquals("0", formatSpeedLimitInput(0, SpeedUnit.MBPS))
        assertEquals("0", formatSpeedLimitInput(0, SpeedUnit.MBS))
        assertEquals("10", formatSpeedLimitInput(10, SpeedUnit.MBPS))
        assertEquals("1.25", formatSpeedLimitInput(10, SpeedUnit.MBS))
        assertEquals("0.13", formatSpeedLimitInput(1, SpeedUnit.MBS))

        assertEquals(0, parseSpeedLimitToMbps("0", SpeedUnit.MBPS, minMbps = 0, maxMbps = 1000))
        assertEquals(0, parseSpeedLimitToMbps("0", SpeedUnit.MBS, minMbps = 0, maxMbps = 1000))
        assertNull(parseSpeedLimitToMbps("0", SpeedUnit.MBS, minMbps = 1, maxMbps = 1000))
        assertEquals(10, parseSpeedLimitToMbps("1.25", SpeedUnit.MBS, minMbps = 0, maxMbps = 1000))
        assertEquals(10, parseSpeedLimitToMbps("1,25", SpeedUnit.MBS, minMbps = 0, maxMbps = 1000))
        assertEquals(1, parseSpeedLimitToMbps("0.13", SpeedUnit.MBS, minMbps = 1, maxMbps = 1000))
        assertEquals(1000, parseSpeedLimitToMbps("125", SpeedUnit.MBS, minMbps = 0, maxMbps = 1000))
        assertNull(parseSpeedLimitToMbps("126", SpeedUnit.MBS, minMbps = 0, maxMbps = 1000))

        assertTrue(NetworkPolicyManager.FirewallPolicy().isDefault)
    }

    @Test
    fun testMergeRestoredFirewallRulePreservesNewerSettings() {
        val r0 = NetworkPolicyManager.FirewallRule(
            enabled = true,
            name = "Block 445",
            mac = "aa:bb:cc:dd:ee:01",
            action = NetworkPolicyManager.FirewallAction.DROP,
            protocol = NetworkPolicyManager.FirewallProtocol.TCP,
            port = "445",
        )
        val r1 = NetworkPolicyManager.FirewallRule(
            enabled = true,
            name = "Allow DNS",
            mac = "aa:bb:cc:dd:ee:01",
            action = NetworkPolicyManager.FirewallAction.ACCEPT,
            protocol = NetworkPolicyManager.FirewallProtocol.UDP,
            port = "53",
        )
        val latestFw = NetworkPolicyManager.FirewallPolicy(
            allowlistMode = true,
            allowlistClients = listOf("aa:bb:cc:dd:ee:01"),
            rules = listOf(r1),
        )
        val restored = NetworkPolicyManager.mergeRestoredFirewallRule(latestFw, r0, insertIndex = 0)
        assertTrue(restored.allowlistMode)
        assertEquals(listOf("aa:bb:cc:dd:ee:01"), restored.allowlistClients)
        assertEquals(listOf(r0, r1), restored.rules)

        val clamped = NetworkPolicyManager.mergeRestoredFirewallRule(latestFw, r0, insertIndex = 99)
        assertEquals(listOf(r1, r0), clamped.rules)

        val deduped = NetworkPolicyManager.mergeRestoredFirewallRule(restored, r0, insertIndex = 0)
        assertEquals(listOf(r0, r1), deduped.rules)

        // Duplicate occurrence restoration preserves position even when an equal rule exists elsewhere.
        val dupAfterDelete = NetworkPolicyManager.FirewallPolicy(rules = listOf(r1, r0))
        val restoredDup = NetworkPolicyManager.mergeRestoredFirewallRule(dupAfterDelete, r0, insertIndex = 0, expectedOccurrences = 2)
        assertEquals(listOf(r0, r1, r0), restoredDup.rules)
        val restoredDupIdempotent = NetworkPolicyManager.mergeRestoredFirewallRule(restoredDup, r0, insertIndex = 0, expectedOccurrences = 2)
        assertEquals(listOf(r0, r1, r0), restoredDupIdempotent.rules)

        assertFalse(NetworkPolicyManager.FirewallPolicy(clientIsolation = true).isDefault)
        assertFalse(NetworkPolicyManager.FirewallPolicy(blockedPorts = listOf(445)).isDefault)
    }

    @Test
    fun testCidrsOverlap() {
        assertTrue(NetworkPolicyManager.cidrsOverlap("192.168.50.128/25", "192.168.50.0/24"))
        assertTrue(NetworkPolicyManager.cidrsOverlap("192.168.50.0/23", "192.168.50.0/24"))
        assertFalse(NetworkPolicyManager.cidrsOverlap("192.168.51.0/24", "192.168.50.0/24"))
        assertTrue(NetworkPolicyManager.cidrsOverlap("2001:db8:0:0::/64", "2001:db8::/48"))
        assertFalse(NetworkPolicyManager.cidrsOverlap("2001:db8:1::/64", "2001:db8:0::/64"))
        assertFalse(NetworkPolicyManager.cidrsOverlap("192.168.50.0/24", "2001:db8::/48"))
        assertFalse(NetworkPolicyManager.cidrsOverlap("example.com/24", "192.168.50.0/24"))
        assertFalse(NetworkPolicyManager.cidrsOverlap("192.168.50.0/33", "192.168.50.0/24"))
    }

    @Test
    fun testBackupPreviewDetectsActualCounterState() {
        val clientStateJson = """
            {
              "version": 1,
              "includeCounters": false,
              "clients": [
                {"mac": "aa:bb:cc:dd:ee:01", "config": "ap0|192.168.43.10|aa:bb:cc:dd:ee:01|120|0|0|0", "state": "100 200 0 0 active 0 total"}
              ]
            }
        """.trimIndent()
        val (p1, e1) = BackupManager.preview("c.json", clientStateJson)
        assertNull(e1)
        assertNotNull(p1)
        assertTrue(p1!!.includeCounters)

        val globalStateJson = """
            {
              "version": 1,
              "includeCounters": false,
              "globalState": "100 200 0",
              "clients": []
            }
        """.trimIndent()
        val (p2, e2) = BackupManager.preview("g.json", globalStateJson)
        assertNull(e2)
        assertNotNull(p2)
        assertTrue(p2!!.includeCounters)
    }
}
