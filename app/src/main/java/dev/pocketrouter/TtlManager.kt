package dev.pocketrouter

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

enum class TtlBackend(val key: String, val label: String) {
    NATIVE("native", "Çekirdek TTL/HL"),
    NFQUEUE("nfqueue", "NFQUEUE"),
    UNSUPPORTED("unsupported", "Desteklenmiyor");
}

enum class ClientTtlMode(val key: String, val label: String) {
    INHERIT("inherit", "Genel ayar"),
    CUSTOM("custom", "Özel değer"),
    BYPASS("bypass", "Hariç tut");

    companion object {
        fun fromKey(key: String?): ClientTtlMode = entries.firstOrNull { it.key == key } ?: INHERIT
    }
}

data class ClientTtlOverride(
    val macAddress: String,
    val ipv4Mode: ClientTtlMode = ClientTtlMode.INHERIT,
    val ipv4Ttl: Int = 65,
    val ipv6Mode: ClientTtlMode = ClientTtlMode.INHERIT,
    val ipv6HopLimit: Int = 65,
) {
    val isDefault: Boolean
        get() = ipv4Mode == ClientTtlMode.INHERIT && ipv6Mode == ClientTtlMode.INHERIT
}

data class TtlCapabilities(
    val ipv4Backend: TtlBackend,
    val ipv4Reason: String,
    val ipv6Backend: TtlBackend,
    val ipv6Reason: String,
    val ipv4MatchSupported: Boolean,
    val ipv6MatchSupported: Boolean,
    val macMatchSupported: Boolean,
    val helperBinaryReady: Boolean,
    val defaultIpv4Ttl: Int?,
    val defaultIpv6HopLimit: Int?,
) {
    val ipv4Supported: Boolean get() = ipv4Backend != TtlBackend.UNSUPPORTED
    val ipv6Supported: Boolean get() = ipv6Backend != TtlBackend.UNSUPPORTED
}

data class TtlState(
    val ipv4Enabled: Boolean = false,
    val ipv4Ttl: Int = 65,
    val ipv4Active: Boolean = false,
    val ipv6Enabled: Boolean = false,
    val ipv6HopLimit: Int = 65,
    val ipv6Active: Boolean = false,
    val helperRunning: Boolean = false,
    val clientOverrides: Map<String, ClientTtlOverride> = emptyMap(),
    val capabilities: TtlCapabilities? = null,
    val lastError: String? = null,
)

object TtlManager {
    private const val BASE = "/data/adb/pocket-router"
    private const val BIN_DIR = "$BASE/bin"
    private const val HELPER_BIN = "$BIN_DIR/pocket_ttl"
    private const val TTL_PID = "$BASE/ttl.pid"
    private const val CONF = "$BASE/ttl.conf"
    private const val CLIENTS_CONF = "$BASE/ttl_clients.conf"
    private const val IPV4_CHAIN = "PR_TTL_FWD"
    private const val IPV6_CHAIN = "PR_HL_FWD"
    private const val QUEUE_BASE = 60000
    private const val PROBE_QUEUE = 60999

    suspend fun probeAndReadStatus(
        hotspotInterfaceName: String?,
        nativeLibraryDir: String? = null,
    ): TtlState? = withContext(Dispatchers.IO) {
        val validIface = hotspotInterfaceName?.takeIf { it.matches(Regex("[a-zA-Z0-9_.-]{1,15}")) }.orEmpty()
        val helperSource = nativeLibraryDir
            ?.let { File(it, "libpocket_ttl.so") }
            ?.takeIf { it.isFile }
            ?.absolutePath
            .orEmpty()
        val installHelperBlock = if (helperSource.isNotBlank() && isSafePath(helperSource)) {
            """
            mkdir -p '$BIN_DIR'
            if [ ! -x '$HELPER_BIN' ] || ! cmp -s '$helperSource' '$HELPER_BIN' 2>/dev/null; then
              cp '$helperSource' '$HELPER_BIN.tmp' 2>/dev/null && chmod 755 '$HELPER_BIN.tmp' && mv '$HELPER_BIN.tmp' '$HELPER_BIN' || true
            fi
            """.trimIndent()
        } else ""

        val script = """
            echo __UID__
            id -u
            $installHelperBlock
            echo __HELPER__
            [ -x '$HELPER_BIN' ] && echo READY || echo MISSING
            if [ -r '$TTL_PID' ]; then
              tpid=$(cat '$TTL_PID' 2>/dev/null || true)
              if [ -n "${'$'}tpid" ] && [ -r "/proc/${'$'}tpid/cmdline" ] && tr '\000' ' ' < "/proc/${'$'}tpid/cmdline" | grep -Fq 'pocket_ttl'; then
                echo RUNNING
              else
                echo STOPPED
              fi
            else
              echo STOPPED
            fi

            echo __CAPS__
            iptables -t mangle -F PR_TTL_PROBE 2>/dev/null || true
            iptables -t mangle -X PR_TTL_PROBE 2>/dev/null || true
            if iptables -t mangle -N PR_TTL_PROBE 2>/dev/null && iptables -t mangle -A PR_TTL_PROBE -j TTL --ttl-set 65 2>/dev/null; then
              echo V4_NATIVE=1
            else
              echo V4_NATIVE=0
            fi
            iptables -t mangle -F PR_TTL_PROBE 2>/dev/null || true
            if iptables -t mangle -A PR_TTL_PROBE -j NFQUEUE --queue-num $PROBE_QUEUE --queue-bypass 2>/dev/null; then
              echo V4_NFQ=1
            else
              echo V4_NFQ=0
            fi
            iptables -t mangle -F PR_TTL_PROBE 2>/dev/null || true
            if iptables -t mangle -A PR_TTL_PROBE -m ttl ! --ttl-eq 65 -j ACCEPT 2>/dev/null; then
              echo V4_MATCH=1
            else
              echo V4_MATCH=0
            fi
            iptables -t mangle -F PR_TTL_PROBE 2>/dev/null || true
            if iptables -t mangle -A PR_TTL_PROBE -m mac --mac-source aa:bb:cc:dd:ee:ff -j ACCEPT 2>/dev/null; then
              echo MAC_MATCH=1
            else
              echo MAC_MATCH=0
            fi
            iptables -t mangle -F PR_TTL_PROBE 2>/dev/null || true
            iptables -t mangle -X PR_TTL_PROBE 2>/dev/null || true

            ip6tables -t mangle -F PR_HL_PROBE 2>/dev/null || true
            ip6tables -t mangle -X PR_HL_PROBE 2>/dev/null || true
            if ip6tables -t mangle -N PR_HL_PROBE 2>/dev/null && ip6tables -t mangle -A PR_HL_PROBE -j HL --hl-set 65 2>/dev/null; then
              echo V6_NATIVE=1
            else
              echo V6_NATIVE=0
            fi
            ip6tables -t mangle -F PR_HL_PROBE 2>/dev/null || true
            if ip6tables -t mangle -A PR_HL_PROBE -j NFQUEUE --queue-num $PROBE_QUEUE --queue-bypass 2>/dev/null; then
              echo V6_NFQ=1
            else
              echo V6_NFQ=0
            fi
            ip6tables -t mangle -F PR_HL_PROBE 2>/dev/null || true
            if ip6tables -t mangle -A PR_HL_PROBE -m hl ! --hl-eq 65 -j ACCEPT 2>/dev/null; then
              echo V6_MATCH=1
            else
              echo V6_MATCH=0
            fi
            ip6tables -t mangle -F PR_HL_PROBE 2>/dev/null || true
            ip6tables -t mangle -X PR_HL_PROBE 2>/dev/null || true

            echo __SYSCTL__
            cat /proc/sys/net/ipv4/ip_default_ttl 2>/dev/null || echo ""
            cat /proc/sys/net/ipv6/conf/all/hop_limit 2>/dev/null || echo ""

            echo __CONF__
            cat '$CONF' 2>/dev/null || echo ""

            echo __CLIENTS__
            cat '$CLIENTS_CONF' 2>/dev/null || echo ""

            echo __ACTIVE4__
            iptables -t mangle -S FORWARD 2>/dev/null | grep -F '$IPV4_CHAIN' || true
            iptables -t mangle -S '$IPV4_CHAIN' 2>/dev/null || true

            echo __ACTIVE6__
            ip6tables -t mangle -S FORWARD 2>/dev/null | grep -F '$IPV6_CHAIN' || true
            ip6tables -t mangle -S '$IPV6_CHAIN' 2>/dev/null || true
        """.trimIndent()
        val output = runRootOutput(script) ?: return@withContext null
        val uid = extractSection(output, "__UID__", listOf("__HELPER__")).trim()
        if (uid != "0") return@withContext null

        val helperLines = extractSection(output, "__HELPER__", listOf("__CAPS__")).trim().lines()
        val helperReady = helperLines.getOrNull(0)?.trim() == "READY"
        val helperRunning = helperLines.getOrNull(1)?.trim() == "RUNNING"

        val capsMap = extractSection(output, "__CAPS__", listOf("__SYSCTL__"))
            .lineSequence()
            .mapNotNull { line ->
                val parts = line.trim().split('=', limit = 2)
                if (parts.size == 2) parts[0] to (parts[1] == "1") else null
            }
            .toMap()

        val v4Native = capsMap["V4_NATIVE"] == true
        val v4Nfq = capsMap["V4_NFQ"] == true
        val v6Native = capsMap["V6_NATIVE"] == true
        val v6Nfq = capsMap["V6_NFQ"] == true
        val v4Match = capsMap["V4_MATCH"] == true
        val v6Match = capsMap["V6_MATCH"] == true
        val macMatch = capsMap["MAC_MATCH"] == true

        val v4Backend = when {
            v4Native -> TtlBackend.NATIVE
            v4Nfq && helperReady -> TtlBackend.NFQUEUE
            else -> TtlBackend.UNSUPPORTED
        }
        val v6Backend = when {
            v6Native -> TtlBackend.NATIVE
            v6Nfq && helperReady -> TtlBackend.NFQUEUE
            else -> TtlBackend.UNSUPPORTED
        }

        val sysctlLines = extractSection(output, "__SYSCTL__", listOf("__CONF__")).lines()
        val defaultTtl = sysctlLines.getOrNull(0)?.trim()?.toIntOrNull()
        val defaultHl = sysctlLines.getOrNull(1)?.trim()?.toIntOrNull()

        val confParts = extractSection(output, "__CONF__", listOf("__CLIENTS__")).trim().split('|')
        val ipv4Enabled = confParts.getOrNull(0) == "1"
        val ipv4Ttl = confParts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..255 } ?: 65
        val ipv6Enabled = confParts.getOrNull(2) == "1"
        val ipv6Hl = confParts.getOrNull(3)?.toIntOrNull()?.takeIf { it in 1..255 } ?: 65

        val overrides = parseClientOverrides(extractSection(output, "__CLIENTS__", listOf("__ACTIVE4__")))

        val active4Section = extractSection(output, "__ACTIVE4__", listOf("__ACTIVE6__"))
        val active6Section = extractSection(output, "__ACTIVE6__", emptyList())
        val ipv4Active = IPV4_CHAIN in active4Section && ("--ttl-set" in active4Section || "NFQUEUE" in active4Section)
        val ipv6Active = IPV6_CHAIN in active6Section && ("--hl-set" in active6Section || "NFQUEUE" in active6Section)

        val capabilities = TtlCapabilities(
            ipv4Backend = v4Backend,
            ipv4Reason = when (v4Backend) {
                TtlBackend.NATIVE -> "Çekirdek iptables TTL hedefi destekleniyor"
                TtlBackend.NFQUEUE -> "NFQUEUE ile destekleniyor"
                TtlBackend.UNSUPPORTED -> if (!helperReady && v4Nfq) "NFQUEUE hazır, pocket_ttl ikilisi bulunamadı" else "Çekirdek desteklemiyor"
            },
            ipv6Backend = v6Backend,
            ipv6Reason = when (v6Backend) {
                TtlBackend.NATIVE -> "Çekirdek ip6tables HL hedefi destekleniyor"
                TtlBackend.NFQUEUE -> "NFQUEUE ile destekleniyor"
                TtlBackend.UNSUPPORTED -> if (!helperReady && v6Nfq) "NFQUEUE hazır, pocket_ttl ikilisi bulunamadı" else "Çekirdek desteklemiyor"
            },
            ipv4MatchSupported = v4Match,
            ipv6MatchSupported = v6Match,
            macMatchSupported = macMatch,
            helperBinaryReady = helperReady,
            defaultIpv4Ttl = defaultTtl,
            defaultIpv6HopLimit = defaultHl,
        )

        val anyV4Configured = ipv4Enabled || overrides.values.any { it.ipv4Mode != ClientTtlMode.INHERIT }
        val anyV6Configured = ipv6Enabled || overrides.values.any { it.ipv6Mode != ClientTtlMode.INHERIT }
        val needsNfq = (anyV4Configured && v4Backend == TtlBackend.NFQUEUE) ||
            (anyV6Configured && v6Backend == TtlBackend.NFQUEUE)

        val savedIface = confParts.getOrNull(4).orEmpty().ifBlank { validIface }
        val error = when {
            anyV4Configured && v4Backend == TtlBackend.UNSUPPORTED -> "IPv4 TTL yapılandırılmış ancak desteklenmiyor (${capabilities.ipv4Reason})."
            anyV6Configured && v6Backend == TtlBackend.UNSUPPORTED -> "IPv6 Hop-Limit yapılandırılmış ancak desteklenmiyor (${capabilities.ipv6Reason})."
            needsNfq && !helperRunning && savedIface.isNotBlank() -> "NFQUEUE TTL servisi şu an çalışmıyor."
            ipv4Enabled && !ipv4Active && savedIface.isNotBlank() -> "IPv4 TTL kuralı çekirdekte etkin değil."
            else -> null
        }

        TtlState(
            ipv4Enabled = ipv4Enabled && v4Backend != TtlBackend.UNSUPPORTED,
            ipv4Ttl = ipv4Ttl,
            ipv4Active = ipv4Active,
            ipv6Enabled = ipv6Enabled && v6Backend != TtlBackend.UNSUPPORTED,
            ipv6HopLimit = ipv6Hl,
            ipv6Active = ipv6Active,
            helperRunning = helperRunning,
            clientOverrides = overrides,
            capabilities = capabilities,
            lastError = error,
        )
    }

    suspend fun applyGlobal(
        ipv4Enabled: Boolean,
        ipv4Ttl: Int,
        ipv6Enabled: Boolean,
        ipv6HopLimit: Int,
        hotspotInterfaceName: String?,
        nativeLibraryDir: String?,
    ): Pair<RateLimitResult, TtlState?> = withContext(Dispatchers.IO) {
        if (ipv4Ttl !in 1..255 || ipv6HopLimit !in 1..255) {
            return@withContext RateLimitResult(false, "TTL ve Hop-Limit değerleri 1 ile 255 arasında olmalı.") to null
        }
        val current = probeAndReadStatus(hotspotInterfaceName, nativeLibraryDir)
            ?: return@withContext RateLimitResult(false, "Root izni veya TTL yetenek kontrolü alınamadı.") to null
        applyCombined(
            ipv4Enabled = ipv4Enabled,
            ipv4Ttl = ipv4Ttl,
            ipv6Enabled = ipv6Enabled,
            ipv6HopLimit = ipv6HopLimit,
            overrides = current.clientOverrides,
            hotspotInterfaceName = hotspotInterfaceName,
            nativeLibraryDir = nativeLibraryDir,
            current = current,
            successMessage = when {
                ipv4Enabled && ipv6Enabled -> "Genel IPv4 TTL ($ipv4Ttl) ve IPv6 Hop-Limit ($ipv6HopLimit) uygulandı."
                ipv4Enabled -> "Genel IPv4 TTL ($ipv4Ttl) uygulandı."
                ipv6Enabled -> "Genel IPv6 Hop-Limit ($ipv6HopLimit) uygulandı."
                else -> "Genel TTL / Hop-Limit kapatıldı."
            },
        )
    }

    suspend fun setClientOverride(
        override: ClientTtlOverride,
        hotspotInterfaceName: String?,
        nativeLibraryDir: String?,
    ): Pair<RateLimitResult, TtlState?> = withContext(Dispatchers.IO) {
        val mac = override.macAddress.lowercase()
        if (!mac.matches(Regex("[0-9a-f]{2}(:[0-9a-f]{2}){5}"))) {
            return@withContext RateLimitResult(false, "Cihaz MAC adresi geçersiz.") to null
        }
        if (override.ipv4Ttl !in 1..255 || override.ipv6HopLimit !in 1..255) {
            return@withContext RateLimitResult(false, "TTL ve Hop-Limit değerleri 1 ile 255 arasında olmalı.") to null
        }
        val current = probeAndReadStatus(hotspotInterfaceName, nativeLibraryDir)
            ?: return@withContext RateLimitResult(false, "Root izni veya TTL yetenek kontrolü alınamadı.") to null
        val updated = current.clientOverrides.toMutableMap()
        if (override.isDefault) {
            updated.remove(mac)
        } else {
            updated[mac] = override.copy(macAddress = mac)
        }
        applyCombined(
            ipv4Enabled = current.ipv4Enabled,
            ipv4Ttl = current.ipv4Ttl,
            ipv6Enabled = current.ipv6Enabled,
            ipv6HopLimit = current.ipv6HopLimit,
            overrides = updated,
            hotspotInterfaceName = hotspotInterfaceName,
            nativeLibraryDir = nativeLibraryDir,
            current = current,
            successMessage = if (override.isDefault) "Cihaz TTL ayarı genel kurala döndürüldü." else "Cihaz TTL ayarı kaydedildi.",
        )
    }

    private suspend fun applyCombined(
        ipv4Enabled: Boolean,
        ipv4Ttl: Int,
        ipv6Enabled: Boolean,
        ipv6HopLimit: Int,
        overrides: Map<String, ClientTtlOverride>,
        hotspotInterfaceName: String?,
        nativeLibraryDir: String?,
        current: TtlState,
        successMessage: String,
    ): Pair<RateLimitResult, TtlState?> {
        val caps = current.capabilities
            ?: return RateLimitResult(false, "TTL yetenekleri okunamadı.") to current

        val anyV4 = ipv4Enabled || overrides.values.any { it.ipv4Mode != ClientTtlMode.INHERIT }
        val anyV6 = ipv6Enabled || overrides.values.any { it.ipv6Mode != ClientTtlMode.INHERIT }
        val anyCustom = ipv4Enabled || ipv6Enabled || overrides.values.any {
            it.ipv4Mode == ClientTtlMode.CUSTOM || it.ipv6Mode == ClientTtlMode.CUSTOM
        }

        if (anyV4 && !caps.ipv4Supported) {
            return RateLimitResult(false, "IPv4 TTL değiştirme desteklenmiyor (${caps.ipv4Reason}).") to current
        }
        if (anyV6 && !caps.ipv6Supported) {
            return RateLimitResult(false, "IPv6 Hop-Limit değiştirme desteklenmiyor (${caps.ipv6Reason}).") to current
        }
        if (overrides.isNotEmpty() && !caps.macMatchSupported) {
            return RateLimitResult(false, "Cihaz bazlı TTL için çekirdekte MAC eşleme (xt_mac) bulunamadı.") to current
        }

        val iface = hotspotInterfaceName?.takeIf { it.matches(Regex("[a-zA-Z0-9_.-]{1,15}")) }
        if (anyCustom && iface == null) {
            return RateLimitResult(false, "Hotspot arayüzü bulunamadı. Önce hotspot'u açıp tarama yap.") to current
        }

        val neededQueues = linkedSetOf<Int>()
        if (caps.ipv4Backend == TtlBackend.NFQUEUE) {
            if (ipv4Enabled) neededQueues += QUEUE_BASE + ipv4Ttl
            overrides.values.filter { it.ipv4Mode == ClientTtlMode.CUSTOM }.forEach {
                neededQueues += QUEUE_BASE + it.ipv4Ttl
            }
        }
        if (caps.ipv6Backend == TtlBackend.NFQUEUE) {
            if (ipv6Enabled) neededQueues += QUEUE_BASE + ipv6HopLimit
            overrides.values.filter { it.ipv6Mode == ClientTtlMode.CUSTOM }.forEach {
                neededQueues += QUEUE_BASE + it.ipv6HopLimit
            }
        }

        val safeIface = iface.orEmpty()
        val v4Rules = buildChainRules(
            tableCmd = "iptables",
            chain = IPV4_CHAIN,
            iface = safeIface,
            backend = caps.ipv4Backend,
            matchSupported = caps.ipv4MatchSupported,
            isIpv6 = false,
            globalEnabled = ipv4Enabled,
            globalTtl = ipv4Ttl,
            overrides = overrides.values.toList(),
        )
        val v6Rules = buildChainRules(
            tableCmd = "ip6tables",
            chain = IPV6_CHAIN,
            iface = safeIface,
            backend = caps.ipv6Backend,
            matchSupported = caps.ipv6MatchSupported,
            isIpv6 = true,
            globalEnabled = ipv6Enabled,
            globalTtl = ipv6HopLimit,
            overrides = overrides.values.toList(),
        )

        val helperBlock = if (neededQueues.isNotEmpty()) {
            val queueArgs = neededQueues.sorted().joinToString(" ")
            """
            if [ -r '$TTL_PID' ]; then
              old_pid=$(cat '$TTL_PID' 2>/dev/null || true)
              [ -n "${'$'}old_pid" ] && kill "${'$'}old_pid" 2>/dev/null || true
            fi
            '$HELPER_BIN' --pid '$TTL_PID' $queueArgs >/dev/null 2>&1 </dev/null &
            sleep 0.2
            """.trimIndent()
        } else {
            """
            if [ -r '$TTL_PID' ]; then
              old_pid=$(cat '$TTL_PID' 2>/dev/null || true)
              [ -n "${'$'}old_pid" ] && kill "${'$'}old_pid" 2>/dev/null || true
              rm -f '$TTL_PID'
            fi
            """.trimIndent()
        }

        val clientsLines = overrides.values
            .filter { !it.isDefault }
            .sortedBy { it.macAddress }
            .joinToString("\n") {
                "${it.macAddress}|${it.ipv4Mode.key}|${it.ipv4Ttl}|${it.ipv6Mode.key}|${it.ipv6HopLimit}"
            }

        val writeClientsConf = if (clientsLines.isBlank()) {
            "rm -f '$CLIENTS_CONF' '$CLIENTS_CONF.tmp'"
        } else {
            """
            cat <<'__PR_TTL_CLIENTS__' > '$CLIENTS_CONF.tmp'
            $clientsLines
            __PR_TTL_CLIENTS__
            chmod 600 '$CLIENTS_CONF.tmp'
            mv '$CLIENTS_CONF.tmp' '$CLIENTS_CONF'
            """.trimIndent()
        }

        val script = """
            set -eu
            mkdir -p '$BASE'
            while iptables -t mangle -S FORWARD 2>/dev/null | grep -Fq ' -j $IPV4_CHAIN'; do
              rule=$(iptables -t mangle -S FORWARD 2>/dev/null | grep -F ' -j $IPV4_CHAIN' | head -n 1 | sed 's/^-A /-D /')
              [ -n "${'$'}rule" ] && iptables -t mangle ${'$'}rule 2>/dev/null || break
            done
            iptables -t mangle -F '$IPV4_CHAIN' 2>/dev/null || true
            iptables -t mangle -X '$IPV4_CHAIN' 2>/dev/null || true

            while ip6tables -t mangle -S FORWARD 2>/dev/null | grep -Fq ' -j $IPV6_CHAIN'; do
              rule=$(ip6tables -t mangle -S FORWARD 2>/dev/null | grep -F ' -j $IPV6_CHAIN' | head -n 1 | sed 's/^-A /-D /')
              [ -n "${'$'}rule" ] && ip6tables -t mangle ${'$'}rule 2>/dev/null || break
            done
            ip6tables -t mangle -F '$IPV6_CHAIN' 2>/dev/null || true
            ip6tables -t mangle -X '$IPV6_CHAIN' 2>/dev/null || true

            $helperBlock
            $v4Rules
            $v6Rules

            printf '%s|%s|%s|%s|%s\n' '${if (ipv4Enabled) 1 else 0}' '$ipv4Ttl' '${if (ipv6Enabled) 1 else 0}' '$ipv6HopLimit' '$safeIface' > '$CONF.tmp'
            chmod 600 '$CONF.tmp'
            mv '$CONF.tmp' '$CONF'
            $writeClientsConf
            echo '__TTL_SAVED__'
        """.trimIndent()

        val result = runRoot(script, "TTL ayarı uygulanamadı.", "__TTL_SAVED__")
        val refreshed = probeAndReadStatus(iface, nativeLibraryDir)
        val finalResult = if (result.success) RateLimitResult(true, successMessage) else result
        return finalResult to refreshed
    }

    private fun buildChainRules(
        tableCmd: String,
        chain: String,
        iface: String,
        backend: TtlBackend,
        matchSupported: Boolean,
        isIpv6: Boolean,
        globalEnabled: Boolean,
        globalTtl: Int,
        overrides: List<ClientTtlOverride>,
    ): String {
        if (iface.isBlank() || backend == TtlBackend.UNSUPPORTED) return ""
        val lines = mutableListOf<String>()
        val targetFlag = if (isIpv6) "--hl-set" else "--ttl-set"
        val targetName = if (isIpv6) "HL" else "TTL"
        val matchExpr = { value: Int ->
            if (!matchSupported) "" else if (isIpv6) "-m hl ! --hl-eq $value" else "-m ttl ! --ttl-eq $value"
        }
        val actionExpr = { value: Int ->
            if (backend == TtlBackend.NATIVE) "-j $targetName $targetFlag $value"
            else "-j NFQUEUE --queue-num ${QUEUE_BASE + value} --queue-bypass"
        }

        val relevantOverrides = overrides.filter {
            val mode = if (isIpv6) it.ipv6Mode else it.ipv4Mode
            mode != ClientTtlMode.INHERIT
        }

        if (!globalEnabled && relevantOverrides.none { (if (isIpv6) it.ipv6Mode else it.ipv4Mode) == ClientTtlMode.CUSTOM }) {
            return ""
        }

        lines += "$tableCmd -t mangle -N '$chain' 2>/dev/null || true"
        lines += "$tableCmd -t mangle -F '$chain'"

        relevantOverrides.forEach { entry ->
            val mode = if (isIpv6) entry.ipv6Mode else entry.ipv4Mode
            val ttl = if (isIpv6) entry.ipv6HopLimit else entry.ipv4Ttl
            when (mode) {
                ClientTtlMode.CUSTOM -> {
                    val m = matchExpr(ttl)
                    lines += "$tableCmd -t mangle -A '$chain' -m mac --mac-source '${entry.macAddress}' $m ${actionExpr(ttl)}"
                    lines += "$tableCmd -t mangle -A '$chain' -m mac --mac-source '${entry.macAddress}' -j RETURN"
                }
                ClientTtlMode.BYPASS -> {
                    lines += "$tableCmd -t mangle -A '$chain' -m mac --mac-source '${entry.macAddress}' -j RETURN"
                }
                ClientTtlMode.INHERIT -> Unit
            }
        }

        if (globalEnabled) {
            val m = matchExpr(globalTtl)
            lines += "$tableCmd -t mangle -A '$chain' $m ${actionExpr(globalTtl)}"
        }

        lines += "$tableCmd -t mangle -A FORWARD -i '$iface' -j '$chain'"
        return lines.joinToString("\n")
    }

    private fun parseClientOverrides(section: String): Map<String, ClientTtlOverride> {
        val result = linkedMapOf<String, ClientTtlOverride>()
        section.lineSequence().map(String::trim).filter(String::isNotEmpty).forEach { line ->
            val parts = line.split('|')
            if (parts.size < 5) return@forEach
            val mac = parts[0].lowercase()
            if (!mac.matches(Regex("[0-9a-f]{2}(:[0-9a-f]{2}){5}"))) return@forEach
            val v4Mode = ClientTtlMode.fromKey(parts[1])
            val v4Ttl = parts[2].toIntOrNull()?.takeIf { it in 1..255 } ?: 65
            val v6Mode = ClientTtlMode.fromKey(parts[3])
            val v6Hl = parts[4].toIntOrNull()?.takeIf { it in 1..255 } ?: 65
            val entry = ClientTtlOverride(mac, v4Mode, v4Ttl, v6Mode, v6Hl)
            if (!entry.isDefault) result[mac] = entry
        }
        return result
    }

    private fun isSafePath(path: String): Boolean = path.matches(Regex("[a-zA-Z0-9_./+:=~-]+"))

    private fun extractSection(output: String, startMarker: String, endMarkers: List<String>): String {
        val start = output.indexOf(startMarker)
        if (start < 0) return ""
        val contentStart = output.indexOf('\n', start).let { if (it < 0) output.length else it + 1 }
        val end = endMarkers.map { output.indexOf(it, contentStart) }.filter { it >= 0 }.minOrNull() ?: output.length
        return output.substring(contentStart, end)
    }

    private fun runRootOutput(script: String): String? = try {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        if (!process.waitFor(8, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            null
        } else if (process.exitValue() != 0) null
        else process.inputStream.bufferedReader().use { it.readText() }
    } catch (_: Exception) {
        null
    }

    private fun runRoot(script: String, fallback: String, marker: String): RateLimitResult = try {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        if (!process.waitFor(10, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return RateLimitResult(false, "Root komutu zaman aşımına uğradı.")
        }
        val output = process.inputStream.bufferedReader().use { it.readText() }
        if (marker in output && process.exitValue() == 0) {
            RateLimitResult(true, "TTL ayarı güncellendi.")
        } else {
            RateLimitResult(false, output.lineSequence().lastOrNull(String::isNotBlank) ?: fallback)
        }
    } catch (error: Exception) {
        RateLimitResult(false, error.localizedMessage ?: fallback)
    }
}
