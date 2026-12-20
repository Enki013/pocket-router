package dev.pocketrouter

import androidx.compose.runtime.Immutable
import android.content.Context
import android.content.Intent
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Android SoftAP hotspot yapılandırmasını salt okunur olarak özetler (parola
 * hiçbir zaman okunmaz veya gösterilmez) ve kullanıcıyı sistem hotspot
 * ayarlarına yönlendirir (FR-20).
 */
object HotspotConfigManager {
    private const val SOFTAP_XML = "/data/misc/apexdata/com.android.wifi/WifiConfigStoreSoftAp.xml"

    @Immutable
    data class HotspotInfo(
        val ssid: String? = null,
        val bandLabel: String = "Bilinmiyor",
        val channel: Int = 0,
        val securityLabel: String = "Bilinmiyor",
        val hiddenSsid: Boolean = false,
        val maxClients: Int = 0,
        val apClientIsolation: Boolean = false,
        val wifi6Enabled: Boolean = false,
        val supportedFeatures: List<String> = emptyList(),
    )

    suspend fun read(interfaceName: String?): HotspotInfo? = withContext(Dispatchers.IO) {
        val validIface = interfaceName?.takeIf { it.matches(Regex("[a-zA-Z0-9_.-]{1,15}")) }
        val iwBlock = if (validIface != null) "iw dev '$validIface' info 2>/dev/null || true" else ""
        val output = runRootOutput(
            """
            echo __IW__
            $iwBlock
            echo __FEATURES__
            cmd wifi get-softap-supported-features 2>/dev/null || true
            echo __XML__
            [ -r '$SOFTAP_XML' ] && grep -v -i 'Passphrase\|MacAddress' '$SOFTAP_XML' || true
            echo __DONE__
            """.trimIndent(),
        ) ?: return@withContext null

        val iwOut = block(output, "__IW__", "__FEATURES__")
        val featOut = block(output, "__FEATURES__", "__XML__")
        val xmlOut = block(output, "__XML__", "__DONE__")

        val iwSsid = Regex("(?m)^\\s*ssid\\s+(.+)$").find(iwOut)?.groupValues?.getOrNull(1)?.trim()
        val xmlSsid = Regex("<string name=\"WifiSsid\">(?:&quot;)?(.*?)(?:&quot;)?</string>")
            .find(xmlOut)?.groupValues?.getOrNull(1)?.trim()
        val ssid = iwSsid?.takeIf(String::isNotBlank) ?: xmlSsid?.takeIf(String::isNotBlank)

        val bandValue = Regex("<int name=\"Band\" value=\"(\\d+)\"").find(xmlOut)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val bandLabel = when (bandValue) {
            1 -> "2.4 GHz"
            2 -> "5 GHz"
            3 -> "2.4 + 5 GHz"
            4 -> "6 GHz"
            else -> "Otomatik"
        }
        val channel = Regex("<int name=\"Channel\" value=\"(\\d+)\"").find(xmlOut)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val securityValue = Regex("<int name=\"SecurityType\" value=\"(\\d+)\"").find(xmlOut)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val securityLabel = when (securityValue) {
            0 -> "Açık"
            1 -> "WPA2-PSK"
            2 -> "WPA3-SAE Geçiş"
            3 -> "WPA3-SAE"
            else -> "Bilinmiyor"
        }
        val hiddenSsid = Regex("<boolean name=\"HiddenSSID\" value=\"true\"").containsMatchIn(xmlOut)
        val maxClients = Regex("<int name=\"MaxNumberOfClients\" value=\"(\\d+)\"").find(xmlOut)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val apClientIsolation = Regex("<boolean name=\"ClientIsolation\" value=\"true\"").containsMatchIn(xmlOut)
        val wifi6Enabled = Regex("<boolean name=\"80211axEnabled\" value=\"true\"").containsMatchIn(xmlOut)

        val features = buildList {
            if ("wifi_softap_acs_supported" in featOut) add("Otomatik kanal")
            if ("wifi_softap_wpa3_sae_supported" in featOut) add("WPA3-SAE")
            if ("wifi_softap_bridged_ap_supported" in featOut) add("Çift bant köprü")
            if ("wifi_softap_mlo_supported" in featOut) add("MLO")
        }

        if (ssid == null && xmlOut.isBlank() && features.isEmpty()) return@withContext null
        HotspotInfo(
            ssid = ssid,
            bandLabel = bandLabel,
            channel = channel,
            securityLabel = securityLabel,
            hiddenSsid = hiddenSsid,
            maxClients = maxClients,
            apClientIsolation = apClientIsolation,
            wifi6Enabled = wifi6Enabled,
            supportedFeatures = features,
        )
    }

    fun openSystemHotspotSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent("com.android.settings.TETHER_SETTINGS"),
            Intent("android.settings.TETHER_SETTINGS"),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching { context.startActivity(intent) }.isSuccess
            if (launched) return true
        }
        return false
    }

    private fun block(text: String, startMarker: String, endMarker: String): String {
        val start = text.indexOf(startMarker)
        if (start < 0) return ""
        val contentStart = text.indexOf('\n', start).let { if (it < 0) text.length else it + 1 }
        val end = text.indexOf(endMarker, contentStart).let { if (it < 0) text.length else it }
        return text.substring(contentStart, end)
    }

    private fun runRootOutput(script: String): String? = try {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        if (!process.waitFor(8, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            null
        } else {
            val text = process.inputStream.bufferedReader().use { it.readText() }
            if (process.exitValue() == 0) text else null
        }
    } catch (_: Exception) {
        null
    }
}
