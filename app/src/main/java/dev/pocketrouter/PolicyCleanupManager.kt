package dev.pocketrouter

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * FR-11 & Acceptance Criterion #7: Safely removes all policy files added by
 * Pocket Router, only `PR_*` namespaced iptables/ip6tables chains,
 * `table 190/191/192` routes, and `clsact`/`fq_codel` qdiscs.
 * Device names, web panel password, and usage history are preserved.
 */
object PolicyCleanupManager {
    private const val BASE = "/data/adb/pocket-router"
    private val VALID_IFACE = Regex("^[a-zA-Z0-9._-]{1,15}$")

    suspend fun clearAllPolicies(
        context: Context,
        hotspotInterfaceName: String?,
        nativeLibraryDir: String,
        source: String = loc("App", "Uygulama", "应用"),
    ): RateLimitResult = withContext(Dispatchers.IO) {
        clearAllSavedRateLimits(context)
        UnknownClientManager.setBlockEnabled(context, false)
        UnknownClientManager.takeAutoBlocked(context)

        // Disable TTL and Hop-Limit rules via the standard path first.
        val ttlDisable = TtlManager.applyGlobal(
            ipv4Enabled = false,
            ipv4Ttl = 65,
            ipv6Enabled = false,
            ipv6HopLimit = 65,
            hotspotInterfaceName = hotspotInterfaceName,
            nativeLibraryDir = nativeLibraryDir,
        )

        val extraIface = hotspotInterfaceName?.takeIf { VALID_IFACE.matches(it) }.orEmpty()
        val script = buildCleanupScript(extraIface)
        val output = runRootScript(script)
        val result = when {
            output == null -> RateLimitResult(
                false,
                loc(
                    "Could not run root command. Rules on the device could not be cleared.",
                    "Root komutu çalıştırılamadı. Cihazdaki kurallar temizlenemedi.",
                    "无法运行 root 命令，设备上的规则未能清除。",
                ),
            )
            output.contains("__ALL_POLICIES_CLEARED__") -> {
                if (ttlDisable.first.success) {
                    RateLimitResult(
                        true,
                        loc(
                            "All rules removed; device names, web password, and usage history were preserved.",
                            "Tüm kurallar kaldırıldı; cihaz adları, web parolası ve kullanım geçmişi korundu.",
                            "已移除所有规则；设备名称、Web 密码和用量历史均已保留。",
                        ),
                    )
                } else {
                    RateLimitResult(
                        true,
                        loc(
                            "Policy and network rules cleared (TTL note: ${ttlDisable.first.message}).",
                            "Politika ve ağ kuralları temizlendi (TTL notu: ${ttlDisable.first.message}).",
                            "策略和网络规则已清除（TTL 说明：${ttlDisable.first.message}）。",
                        ),
                    )
                }
            }
            else -> RateLimitResult(
                false,
                output.lineSequence().lastOrNull { it.isNotBlank() }?.take(180)
                    ?: loc("An error occurred while clearing rules.", "Kurallar temizlenirken hata oluştu.", "清除规则时发生错误。"),
            )
        }
        AuditLogManager.record(context, source, loc("Remove all rules", "Tüm kuralları kaldır", "移除所有规则"), result.message, result.success)
        result
    }

    private fun buildCleanupScript(extraIface: String): String = """
        set -u
        BASE='$BASE'
        PATH="/data/adb/ksu/bin:/data/adb/ap/bin:/data/adb/magisk:${'$'}PATH"
        export PATH

        rm -f "${'$'}BASE"/clients/*.conf "${'$'}BASE"/clients/*.rules.json 2>/dev/null || true
        rm -f "${'$'}BASE/global.conf" "${'$'}BASE/network.json" "${'$'}BASE/ttl.conf" "${'$'}BASE/ttl_clients.conf" "${'$'}BASE/unknown_policy.json" "${'$'}BASE/unknown_events.json" 2>/dev/null || true

        cleanup_chain() {
          TOOL=${'$'}1
          TABLE=${'$'}2
          CHAIN=${'$'}3
          PARENT=${'$'}4
          if [ -n "${'$'}PARENT" ]; then
            "${'$'}TOOL" -w 2 -t "${'$'}TABLE" -S "${'$'}PARENT" 2>/dev/null | grep -- "-j ${'$'}CHAIN" | while IFS= read -r RULE; do
              DEL_RULE=$(printf '%s\n' "${'$'}RULE" | sed "s/^-A ${'$'}PARENT /-D ${'$'}PARENT /")
              # shellcheck disable=SC2086
              "${'$'}TOOL" -w 2 -t "${'$'}TABLE" ${'$'}DEL_RULE 2>/dev/null || true
            done
          fi
          "${'$'}TOOL" -w 2 -t "${'$'}TABLE" -F "${'$'}CHAIN" 2>/dev/null || true
          "${'$'}TOOL" -w 2 -t "${'$'}TABLE" -X "${'$'}CHAIN" 2>/dev/null || true
        }

        for TOOL in iptables ip6tables; do
          command -v "${'$'}TOOL" >/dev/null 2>&1 || continue
          cleanup_chain "${'$'}TOOL" nat PR_DHCP PREROUTING
          cleanup_chain "${'$'}TOOL" nat PR_PORTAL_NAT PREROUTING
          cleanup_chain "${'$'}TOOL" filter PR_PORTAL_FWD FORWARD
          cleanup_chain "${'$'}TOOL" nat PR_DNS PREROUTING
          cleanup_chain "${'$'}TOOL" filter PR_DNS_GUARD FORWARD
          cleanup_chain "${'$'}TOOL" filter PR_LAN_FWD FORWARD
          cleanup_chain "${'$'}TOOL" filter PR_SYN_FLOOD PR_LAN_FWD
          cleanup_chain "${'$'}TOOL" filter PR_LAN_INPUT INPUT
          cleanup_chain "${'$'}TOOL" filter PR_GLOBAL_QUOTA FORWARD
          cleanup_chain "${'$'}TOOL" filter PR_GLOBAL_QUOTA INPUT
          cleanup_chain "${'$'}TOOL" filter PR_GLOBAL_QUOTA OUTPUT
          cleanup_chain "${'$'}TOOL" filter PR_BLOCK_MAC FORWARD
          cleanup_chain "${'$'}TOOL" filter PR_BLOCK_MAC INPUT
          cleanup_chain "${'$'}TOOL" filter PR_BLOCK_MAC OUTPUT
          cleanup_chain "${'$'}TOOL" mangle PR_TTL_V4 POSTROUTING
          cleanup_chain "${'$'}TOOL" mangle PR_TTL_V6 POSTROUTING
          cleanup_chain "${'$'}TOOL" mangle PR_TTL_CLIENTS_V4 POSTROUTING
          cleanup_chain "${'$'}TOOL" mangle PR_TTL_CLIENTS_V6 POSTROUTING
          cleanup_chain "${'$'}TOOL" mangle PR_QOS FORWARD
          cleanup_chain "${'$'}TOOL" filter PR_VPN_FWD FORWARD
          cleanup_chain "${'$'}TOOL" nat PR_VPN_NAT POSTROUTING
          cleanup_chain "${'$'}TOOL" filter PR_WG_SRV_IN INPUT
          cleanup_chain "${'$'}TOOL" filter PR_WG_SRV FORWARD
          cleanup_chain "${'$'}TOOL" nat PR_WG_NAT POSTROUTING
          cleanup_chain "${'$'}TOOL" filter PR_WAN_FWD FORWARD
          cleanup_chain "${'$'}TOOL" nat PR_WAN_NAT POSTROUTING
          cleanup_chain "${'$'}TOOL" nat PR_PF_DNAT PREROUTING
          cleanup_chain "${'$'}TOOL" filter PR_PF_FWD FORWARD
        done

        if command -v ip >/dev/null 2>&1; then
          for PREF in 20400 20490 20500 20700; do
            I=0
            while [ "${'$'}I" -lt 16 ] && ip -4 rule show 2>/dev/null | grep -q "^${'$'}{PREF}:"; do
              ip -4 rule del pref "${'$'}PREF" 2>/dev/null || break
              I=${'$'}((I + 1))
            done
          done
          I=0
          while [ "${'$'}I" -lt 16 ] && ip -6 rule show 2>/dev/null | grep -q "^20400:"; do
            ip -6 rule del pref 20400 2>/dev/null || break
            I=${'$'}((I + 1))
          done
          ip -4 route flush table 190 2>/dev/null || true
          ip -4 route flush table 191 2>/dev/null || true
          ip -4 route flush table 192 2>/dev/null || true
          ip -6 route flush table 192 2>/dev/null || true
          ip link del dev wgpr0 2>/dev/null || true
        fi
        rm -f "${'$'}BASE/openvpn.ovpn" "${'$'}BASE/openvpn.pid" "${'$'}BASE/portal_state.json" 2>/dev/null || true
        pkill -f "openvpn.*pocket-router" 2>/dev/null || true

        if command -v tc >/dev/null 2>&1; then
          IFACES="ap0 wlan1 wlan2 swlan0 softap0"
          [ -n '$extraIface' ] && IFACES="${'$'}IFACES $extraIface"
          for IFACE in ${'$'}IFACES; do
            if tc qdisc show dev "${'$'}IFACE" 2>/dev/null | grep -q "clsact"; then
              tc qdisc del dev "${'$'}IFACE" clsact 2>/dev/null || true
            fi
            if tc qdisc show dev "${'$'}IFACE" 2>/dev/null | grep -qE "qdisc (htb|cake) "; then
              tc qdisc replace dev "${'$'}IFACE" root mq 2>/dev/null || tc qdisc del dev "${'$'}IFACE" root 2>/dev/null || true
            fi
            if tc qdisc show dev "${'$'}IFACE" 2>/dev/null | grep -q "fq_codel"; then
              for PARENT in 1:1 1:2 1:3 1:4; do
                tc qdisc replace dev "${'$'}IFACE" parent "${'$'}PARENT" pfifo_fast 2>/dev/null || true
              done
            fi
          done
        fi

        echo __ALL_POLICIES_CLEARED__
    """.trimIndent()

    private fun runRootScript(script: String): String? = runCatching {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        if (!process.waitFor(20, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return@runCatching null
        }
        output
    }.getOrNull()
}
