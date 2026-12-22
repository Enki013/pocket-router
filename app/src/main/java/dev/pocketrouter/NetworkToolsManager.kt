package dev.pocketrouter

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit

/**
 * Real router diagnostic and network utility tools such as ping, traceroute,
 * DNS lookup, and Wake-on-LAN. No shell interpreter is used; inputs are
 * strictly validated.
 */
object NetworkToolsManager {
    private val VALID_HOST = Regex("^[a-zA-Z0-9._:-]{1,128}$")
    private val VALID_MAC = Regex("(?i)^[0-9a-f]{2}(:[0-9a-f]{2}){5}$")

    @Immutable
    data class ToolResult(
        val ok: Boolean,
        val title: String,
        val summary: String,
        val output: String,
        val durationMs: Long,
    )

    fun isValidHost(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.isNotEmpty() && !trimmed.startsWith("-") && VALID_HOST.matches(trimmed)
    }

    fun isValidMac(raw: String): Boolean = VALID_MAC.matches(raw.trim())

    suspend fun sendWakeOnLan(
        macAddress: String,
        hotspotInterfaceName: String?,
    ): ToolResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val normalizedMac = macAddress.trim().lowercase()
        if (!isValidMac(normalizedMac)) {
            return@withContext ToolResult(
                ok = false,
                title = "Wake-on-LAN",
                summary = loc("Invalid MAC address format (e.g. aa:bb:cc:dd:ee:ff).", "Geçersiz MAC adresi formatı (ör. aa:bb:cc:dd:ee:ff)."),
                output = "",
                durationMs = System.currentTimeMillis() - startMs,
            )
        }

        val macBytes = normalizedMac.split(':').map { it.toInt(16).toByte() }.toByteArray()
        val packet = ByteArray(6 + 16 * macBytes.size)
        for (i in 0 until 6) packet[i] = 0xFF.toByte()
        for (i in 0 until 16) System.arraycopy(macBytes, 0, packet, 6 + i * 6, 6)

        val targets = linkedSetOf<InetAddress>()
        if (!hotspotInterfaceName.isNullOrBlank()) {
            runCatching {
                NetworkInterface.getByName(hotspotInterfaceName)?.interfaceAddresses?.forEach { ifAddr ->
                    val bcast = ifAddr.broadcast
                    if (bcast is Inet4Address) targets += bcast
                }
            }
        }
        runCatching { targets += InetAddress.getByName("255.255.255.255") }

        val sent = mutableListOf<String>()
        val errors = mutableListOf<String>()
        try {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                for (addr in targets) {
                    for (port in intArrayOf(9, 7)) {
                        runCatching {
                            socket.send(DatagramPacket(packet, packet.size, addr, port))
                            sent += "${addr.hostAddress}:$port"
                        }.onFailure { err ->
                            errors += "${addr.hostAddress}:$port (${err.localizedMessage ?: loc("error", "hata")})"
                        }
                    }
                }
            }
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            return@withContext ToolResult(
                ok = false,
                title = "Wake-on-LAN",
                summary = loc("Could not open socket: ${err.localizedMessage ?: "unknown error"}", "Soket açılamadı: ${err.localizedMessage ?: "bilinmeyen hata"}"),
                output = errors.joinToString("\n"),
                durationMs = System.currentTimeMillis() - startMs,
            )
        }

        val elapsed = System.currentTimeMillis() - startMs
        if (sent.isEmpty()) {
            ToolResult(
                ok = false,
                title = "Wake-on-LAN",
                summary = loc("Could not send magic packet.", "Magic packet gönderilemedi."),
                output = errors.joinToString("\n"),
                durationMs = elapsed,
            )
        } else {
            val detail = buildString {
                appendLine(loc("Target MAC: $normalizedMac (102 bytes)", "Hedef MAC: $normalizedMac (102 bayt)"))
                appendLine(loc("Sent to: ${sent.joinToString(", ")}", "Gönderildi: ${sent.joinToString(", ")}"))
                if (errors.isNotEmpty()) appendLine(loc("Skipped: ${errors.joinToString(", ")}", "Atlanan: ${errors.joinToString(", ")}"))
            }.trimEnd()
            ToolResult(
                ok = true,
                title = "Wake-on-LAN",
                summary = loc("Wake-on-LAN packet sent to $normalizedMac.", "$normalizedMac için Wake-on-LAN paketi gönderildi."),
                output = detail,
                durationMs = elapsed,
            )
        }
    }

    suspend fun ping(host: String, count: Int = 4): ToolResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val target = host.trim()
        if (!isValidHost(target)) {
            return@withContext ToolResult(
                ok = false,
                title = "Ping",
                summary = loc("Invalid hostname or IP address.", "Geçersiz alan adı veya IP adresi."),
                output = "",
                durationMs = System.currentTimeMillis() - startMs,
            )
        }
        val safeCount = count.coerceIn(1, 5)
        val exec = runProcess(listOf("ping", "-c", safeCount.toString(), "-W", "2", target), timeoutSeconds = 12)
        val elapsed = System.currentTimeMillis() - startMs
        val summaryLine = exec.output.lineSequence()
            .lastOrNull { it.contains("packet loss") || it.contains("rtt ") || it.contains("min/avg") }
            ?.trim()
            ?: if (exec.exitCode == 0) loc("$target is reachable ($elapsed ms).", "$target erişilebilir ($elapsed ms).") else loc("$target did not respond.", "$target yanıt vermedi.")
        ToolResult(
            ok = exec.exitCode == 0,
            title = "Ping ($target)",
            summary = summaryLine,
            output = exec.output.ifBlank { exec.error.orEmpty() },
            durationMs = elapsed,
        )
    }

    suspend fun traceroute(host: String, maxHops: Int = 12): ToolResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val target = host.trim()
        if (!isValidHost(target)) {
            return@withContext ToolResult(
                ok = false,
                title = "Traceroute",
                summary = loc("Invalid hostname or IP address.", "Geçersiz alan adı veya IP adresi."),
                output = "",
                durationMs = System.currentTimeMillis() - startMs,
            )
        }
        val safeHops = maxHops.coerceIn(1, 20)

        val directCmd = when {
            isCommandAvailable("traceroute") -> listOf("traceroute", "-n", "-m", safeHops.toString(), "-w", "2", target)
            isCommandAvailable("tracepath") -> listOf("tracepath", "-n", "-m", safeHops.toString(), target)
            else -> null
        }

        if (directCmd != null) {
            val exec = runProcess(directCmd, timeoutSeconds = 25)
            val elapsed = System.currentTimeMillis() - startMs
            return@withContext ToolResult(
                ok = exec.exitCode == 0 && exec.output.isNotBlank(),
                title = "Traceroute ($target)",
                summary = if (exec.exitCode == 0) loc("Traceroute completed ($elapsed ms).", "Rota izleme tamamlandı ($elapsed ms).") else loc("Traceroute failed.", "Rota izleme hata verdi."),
                output = exec.output.ifBlank { exec.error.orEmpty() },
                durationMs = elapsed,
            )
        }

        // Fallback: hop-by-hop discovery using Android's built-in `ping -t <ttl>`.
        val lines = mutableListOf<String>()
        var reached = false
        var consecutiveTimeouts = 0
        val hopPattern = Regex("From\\s+([0-9a-fA-F.:]+)")
        val rttPattern = Regex("time=([0-9.]+\\s*ms)")
        for (ttl in 1..safeHops) {
            val exec = runProcess(listOf("ping", "-c", "1", "-W", "1", "-t", ttl.toString(), target), timeoutSeconds = 4)
            val out = exec.output
            if (exec.exitCode == 0) {
                val rtt = rttPattern.find(out)?.groupValues?.getOrNull(1) ?: ""
                val src = Regex("from\\s+([0-9a-fA-F.:]+):").find(out)?.groupValues?.getOrNull(1) ?: target
                lines += String.format(java.util.Locale.ROOT, "%2d  %s  %s (%s)", ttl, src, rtt, loc("target", "hedef")).trimEnd()
                reached = true
                break
            }
            val hop = hopPattern.find(out)?.groupValues?.getOrNull(1)
            if (hop != null) {
                lines += String.format(java.util.Locale.ROOT, "%2d  %s", ttl, hop)
                consecutiveTimeouts = 0
            } else {
                lines += String.format(java.util.Locale.ROOT, "%2d  *", ttl)
                consecutiveTimeouts++
                if (ttl >= 6 && consecutiveTimeouts >= 3) break
            }
        }
        val elapsed = System.currentTimeMillis() - startMs
        ToolResult(
            ok = lines.isNotEmpty(),
            title = "Traceroute ($target)",
            summary = if (reached) loc("Reached target in ${lines.size} hops.", "${lines.size} sıçramada hedefe ulaşıldı.") else loc("Tried ${lines.size} hops (ping TTL mode).", "${lines.size} sıçrama denendi (ping TTL modu)."),
            output = lines.joinToString("\n"),
            durationMs = elapsed,
        )
    }

    suspend fun dnsLookup(host: String): ToolResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val target = host.trim()
        if (!isValidHost(target)) {
            return@withContext ToolResult(
                ok = false,
                title = loc("DNS Lookup", "DNS Sorgusu"),
                summary = loc("Invalid domain name.", "Geçersiz alan adı."),
                output = "",
                durationMs = System.currentTimeMillis() - startMs,
            )
        }
        try {
            val addresses = InetAddress.getAllByName(target)
            val elapsed = System.currentTimeMillis() - startMs
            val v4 = addresses.filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress }.distinct()
            val v6 = addresses.filter { it !is Inet4Address }.mapNotNull { it.hostAddress }.distinct()
            val canonical = addresses.firstOrNull()?.canonicalHostName
            val output = buildString {
                appendLine(loc("Query: $target", "Sorgu: $target"))
                if (!canonical.isNullOrBlank() && canonical != target) appendLine(loc("Canonical name: $canonical", "Kanonsal ad: $canonical"))
                if (v4.isNotEmpty()) appendLine("IPv4 (A): ${v4.joinToString(", ")}")
                if (v6.isNotEmpty()) appendLine("IPv6 (AAAA): ${v6.joinToString(", ")}")
                append(loc("Duration: $elapsed ms", "Süre: $elapsed ms"))
            }
            ToolResult(
                ok = addresses.isNotEmpty(),
                title = "DNS ($target)",
                summary = loc("${addresses.size} record(s) found ($elapsed ms).", "${addresses.size} kayıt bulundu ($elapsed ms)."),
                output = output,
                durationMs = elapsed,
            )
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            val elapsed = System.currentTimeMillis() - startMs
            ToolResult(
                ok = false,
                title = "DNS ($target)",
                summary = loc("Resolution failed: ${err.localizedMessage ?: "unknown error"}", "Çözümlenemedi: ${err.localizedMessage ?: "bilinmeyen hata"}"),
                output = err.message.orEmpty(),
                durationMs = elapsed,
            )
        }
    }

    private data class ProcessExec(val exitCode: Int, val output: String, val error: String? = null)

    private fun isCommandAvailable(name: String): Boolean {
        val paths = listOf("/system/bin/$name", "/system/xbin/$name", "/vendor/bin/$name")
        if (paths.any { java.io.File(it).canExecute() }) return true
        return runCatching {
            val p = ProcessBuilder("which", name).redirectErrorStream(true).start()
            p.waitFor(2, TimeUnit.SECONDS) && p.exitValue() == 0
        }.getOrDefault(false)
    }

    private fun runProcess(command: List<String>, timeoutSeconds: Long): ProcessExec = try {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            ProcessExec(-1, output, loc("Command timed out.", "Komut zaman aşımına uğradı."))
        } else {
            ProcessExec(process.exitValue(), output)
        }
    } catch (err: IOException) {
        ProcessExec(-1, "", loc("Could not execute command: ${err.localizedMessage ?: command.firstOrNull().orEmpty()}", "Komut çalıştırılamadı: ${err.localizedMessage ?: command.firstOrNull().orEmpty()}"))
    }
}
