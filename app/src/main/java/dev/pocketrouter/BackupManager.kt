package dev.pocketrouter

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Full backup of app settings: device names, client profiles (quota/speed/
 * block), shared quota policy, TTL configuration, and optional counter state.
 * The Go daemon reads policy files; this object only writes files and carries
 * app-side device names from SharedPreferences.
 */
object BackupManager {
    private const val BASE = "/data/adb/pocket-router"
    private const val CLIENTS = "$BASE/clients"
    private const val MODULE = "/data/adb/modules/pocket_router_core"
    private const val VERSION = 1
    private val macPattern = Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")
    // Lines written to daemon files may only contain these characters.
    private val safeLine = Regex("[A-Za-z0-9_.:| -]*")

    data class Result(val success: Boolean, val message: String, val document: JSONObject? = null)

    @Immutable
    data class BackupPreview(
        val fileName: String,
        val exportedAtMillis: Long,
        val clientCount: Int,
        val nameCount: Int,
        val includeCounters: Boolean,
        val customDhcpSubnet: String?,
        val strictFirewallWarning: Boolean,
        val document: JSONObject,
    )

    fun preview(fileName: String, rawText: String?): Pair<BackupPreview?, String?> {
        val doc = rawText?.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
            ?: return null to loc("Selected file is not a valid JSON backup.", "Seçilen dosya geçerli bir JSON yedeği değil.", "所选文件不是有效的 JSON 备份。")
        if (doc.optInt("version", 0) != VERSION) {
            return null to loc("Unsupported backup version.", "Desteklenmeyen yedek sürümü.", "不支持的备份版本。")
        }
        val clients = doc.optJSONArray("clients") ?: JSONArray()
        var hasCounterState = doc.optString("globalState").trim().isNotEmpty()
        for (i in 0 until clients.length()) {
            val entry = clients.optJSONObject(i) ?: continue
            val mac = entry.optString("mac").lowercase()
            val cfg = entry.optString("config").trim()
            if (!macPattern.matches(mac) || cfg.split('|').size !in 7..12 || !safeLine.matches(cfg)) {
                return null to loc("Backup contains an invalid device profile ($mac).", "Yedek geçersiz bir cihaz profili içeriyor ($mac).", "备份包含无效的设备配置（$mac）。")
            }
            if (entry.optString("state").trim().isNotEmpty()) {
                hasCounterState = true
            }
        }
        val namesObj = doc.optJSONObject("deviceNames")
        var nameCount = 0
        namesObj?.keys()?.forEach { k ->
            if (!macPattern.matches(k.lowercase())) {
                return null to loc("Invalid device name key: $k", "Geçersiz cihaz adı anahtarı: $k", "无效的设备名称键：$k")
            }
            nameCount++
        }
        val np = doc.optJSONObject("networkPolicy")
        val dhcpObj = np?.optJSONObject("dhcp")
        val customSub = if (dhcpObj?.optBoolean("enabled") == true && dhcpObj.optString("mode") == "full") {
            dhcpObj.optString("customSubnet").trim().takeIf { it.isNotEmpty() }
        } else null
        val fwObj = np?.optJSONObject("firewall")
        val strictFw = fwObj != null && (fwObj.optBoolean("allowlistMode", false) || !fwObj.optBoolean("allowWebPanel", true))
        return BackupPreview(
            fileName = fileName.ifBlank { "backup.json" },
            exportedAtMillis = doc.optLong("exportedAtMillis", 0L),
            clientCount = clients.length(),
            nameCount = nameCount,
            includeCounters = doc.optBoolean("includeCounters", false) || hasCounterState,
            customDhcpSubnet = customSub,
            strictFirewallWarning = strictFw,
            document = doc,
        ) to null
    }

    /**
     * Generates a backup document. When `includeCounters` is false, counters
     * (`.state`) and shared quota usage are omitted and restart from zero on restore.
     */
    suspend fun export(context: Context, includeCounters: Boolean): Result = withContext(Dispatchers.IO) {
        if (!moduleReady()) return@withContext Result(false, loc("Pocket Router Core module not found.", "Pocket Router Core modülü bulunamadı.", "未找到 Pocket Router Core 模块。"))
        val listing = runRootOutput(
            """
            for f in '$CLIENTS'/*.conf; do
              [ -r "${'$'}f" ] || continue
              n=${'$'}{f##*/}; n=${'$'}{n%.conf}
              printf 'CLIENT\t%s\t' "${'$'}n"
              tr -d '\n' < "${'$'}f"; printf '\t'
              if [ -r "${'$'}{f%.conf}.state" ]; then tr -d '\n' < "${'$'}{f%.conf}.state"; else printf '0 0 0 0 active 0 total'; fi; printf '\t'
              if [ -r "${'$'}{f%.conf}.rules.json" ]; then tr -d '\n' < "${'$'}{f%.conf}.rules.json"; else printf '{}'; fi; printf '\n'
            done
            echo __GLOBAL__
            [ -r '$BASE/global.conf' ] && tr -d '\n' < '$BASE/global.conf' || true
            echo
            echo __GLOBAL_STATE__
            [ -r '$BASE/global.state' ] && tr -d '\n' < '$BASE/global.state' || true
            echo
            echo __TTL__
            [ -r '$BASE/ttl.conf' ] && tr -d '\n' < '$BASE/ttl.conf' || true
            echo
            echo __TTL_CLIENTS__
            [ -r '$BASE/ttl_clients.conf' ] && cat '$BASE/ttl_clients.conf' || true
            echo
            echo __NETWORK__
            [ -r '$BASE/network.json' ] && tr -d '\n' < '$BASE/network.json' || true
            echo
            echo __DONE__
            """.trimIndent(),
        ) ?: return@withContext Result(false, loc("Could not run root command.", "Root komutu çalıştırılamadı.", "无法运行 root 命令。"))

        val doc = JSONObject().put("version", VERSION)
            .put("includeCounters", includeCounters)
            .put("exportedAtMillis", System.currentTimeMillis())

        val clients = JSONArray()
        section(listing, "CLIENT").lineSequence().filter(String::isNotBlank).forEach { line ->
            val parts = line.split('\t')
            if (parts.size < 4) return@forEach
            val mac = parts[1].lowercase()
            if (!macPattern.matches(mac)) return@forEach
            val config = parts[2].trim()
            if (config.split('|').size !in 7..12) return@forEach
            // Columns: CLIENT, mac, profile, counter state. The daemon's applied
            // rule signature (.policy) is device-specific and excluded from backup.
            val entry = JSONObject()
                .put("mac", mac)
                .put("config", config)
            if (includeCounters) entry.put("state", parts[3].trim())
            val rulesObj = parts.getOrNull(4)?.trim()?.let { runCatching { JSONObject(it) }.getOrNull() }
            if (rulesObj != null && !ClientRules.fromJson(rulesObj).isDefault) {
                entry.put("rules", ClientRules.fromJson(rulesObj).toJson())
            }
            clients.put(entry)
        }
        doc.put("clients", clients)

        val names = JSONObject()
        loadSavedDeviceNames(context).forEach { (mac, name) ->
            if (macPattern.matches(mac) && name.isNotBlank()) names.put(mac, name)
        }
        doc.put("deviceNames", names)
        doc.put("unknownClientBlock", UnknownClientManager.isBlockEnabled(context))

        val globalPolicy = sectionBlock(listing, "__GLOBAL__", "__GLOBAL_STATE__").trim()
        if (globalPolicy.isNotEmpty() && safeLine.matches(globalPolicy)) doc.put("globalPolicy", globalPolicy)
        if (includeCounters) {
            val globalState = sectionBlock(listing, "__GLOBAL_STATE__", "__TTL__").trim()
            if (globalState.isNotEmpty() && safeLine.matches(globalState)) doc.put("globalState", globalState)
        }
        val ttl = sectionBlock(listing, "__TTL__", "__TTL_CLIENTS__").trim()
        if (ttl.isNotEmpty() && safeLine.matches(ttl)) doc.put("ttlConfig", ttl)
        val ttlClients = sectionBlock(listing, "__TTL_CLIENTS__", "__NETWORK__")
            .lineSequence().map(String::trim).filter(String::isNotBlank).toList()
        if (ttlClients.isNotEmpty()) {
            val array = JSONArray()
            ttlClients.forEach { array.put(it) }
            doc.put("ttlClients", array)
        }
        val networkRaw = sectionBlock(listing, "__NETWORK__", "__DONE__").trim()
        networkRaw.takeIf(String::isNotEmpty)?.let { raw ->
            runCatching { JSONObject(raw) }.getOrNull()?.let { obj ->
                val state = NetworkPolicyManager.parseConfig(obj)
                if (!state.isDefault) doc.put("networkPolicy", state.toConfigJson())
            }
        }
        Result(true, loc("Backup created.", "Yedek oluşturuldu.", "备份已创建。"), doc)
    }

    /**
     * Restores a backup document. The entire document is validated first; if any
     * field is invalid, no files are touched.
     *
     * - Existing profiles missing from the backup are not deleted; they are
     *   disabled so the daemon removes their tc/iptables rules cleanly.
     * - The daemon's applied rule signatures (.policy) are preserved so stale
     *   rules are cleaned up via signature diffing.
     * - If the backup omits counters, existing device counters are preserved.
     * - App-side speed limit preferences are synced with restored profiles.
     */
    suspend fun restore(context: Context, document: JSONObject): Result = withContext(Dispatchers.IO) {
        if (!moduleReady()) return@withContext Result(false, loc("Pocket Router Core module not found.", "Pocket Router Core modülü bulunamadı.", "未找到 Pocket Router Core 模块。"))
        if (document.optInt("version", 0) != VERSION) {
            return@withContext Result(false, loc("Unsupported backup version.", "Desteklenmeyen yedek sürümü.", "不支持的备份版本。"))
        }
        val clients = document.optJSONArray("clients") ?: JSONArray()
        val restored = mutableListOf<Triple<String, String, JSONObject>>()
        for (index in 0 until clients.length()) {
            val entry = clients.optJSONObject(index) ?: continue
            val mac = entry.optString("mac").lowercase()
            val config = entry.optString("config").trim()
            if (!macPattern.matches(mac)) return@withContext Result(false, loc("Invalid MAC: $mac", "Geçersiz MAC: $mac", "无效的 MAC：$mac"))
            if (config.split('|').size !in 7..12) return@withContext Result(false, loc("Invalid profile format for $mac.", "$mac için profil biçimi geçersiz.", "$mac 的配置格式无效。"))
            if (config.split('|').getOrNull(2)?.lowercase() != mac) {
                return@withContext Result(false, loc("Profile MAC address mismatch for $mac.", "$mac için profil MAC adresi eşleşmiyor.", "$mac 的配置 MAC 地址不匹配。"))
            }
            val state = entry.optString("state").trim()
            if (!safeLine.matches(config) || !safeLine.matches(state)) {
                return@withContext Result(false, loc("Profile for $mac contains invalid characters.", "$mac için profil geçersiz karakter içeriyor.", "$mac 的配置包含无效字符。"))
            }
            restored += Triple(mac, config, entry)
        }
        val names = document.optJSONObject("deviceNames") ?: JSONObject()
        names.keys().forEach { mac ->
            if (!macPattern.matches(mac.lowercase())) return@withContext Result(false, loc("Invalid device name key: $mac", "Geçersiz cihaz adı anahtarı: $mac", "无效的设备名称键：$mac"))
        }
        val ttlClients = document.optJSONArray("ttlClients")
        if (ttlClients != null) {
            for (index in 0 until ttlClients.length()) {
                val row = ttlClients.optString(index).trim()
                if (row.isEmpty()) continue
                val fields = row.split('|')
                if (fields.size != 5 || !macPattern.matches(fields[0]) || !safeLine.matches(row)) {
                    return@withContext Result(false, loc("Invalid TTL client entry.", "Geçersiz TTL istemci satırı.", "无效的 TTL 客户端条目。"))
                }
            }
        }

        for (key in listOf("globalPolicy", "globalState", "ttlConfig")) {
            if (!safeLine.matches(document.optString(key).trim())) {
                return@withContext Result(false, loc("Invalid $key field in backup.", "Yedekteki $key alanı geçersiz.", "备份中的 $key 字段无效。"))
            }
        }

        val restoredMacs = restored.map { it.first }.toSet()
        val currentListing = runRootOutput(
            """
            for f in '$CLIENTS'/*.conf; do
              [ -r "${'$'}f" ] || continue
              n=${'$'}{f##*/}; printf '%s\t' "${'$'}{n%.conf}"; tr -d '\n' < "${'$'}f"; printf '\n'
            done
            echo __DONE__
            """.trimIndent(),
        ) ?: return@withContext Result(false, loc("Could not read existing profiles.", "Mevcut profiller okunamadı.", "无法读取现有配置。"))
        val disabledProfiles = currentListing.lineSequence().mapNotNull { line ->
            val parts = line.split('\t')
            val mac = parts.getOrNull(0)?.lowercase() ?: return@mapNotNull null
            if (!macPattern.matches(mac) || mac in restoredMacs) return@mapNotNull null
            val fields = parts.getOrNull(1)?.trim()?.split('|')?.toMutableList() ?: return@mapNotNull null
            if (fields.size !in 7..12) return@mapNotNull null
            // Disable speed, quota, and block; keep interface/address/MAC/preference.
            fields[3] = "0"; fields[4] = "0"; fields[5] = "0"
            if (fields.size > 7) fields[7] = "0"
            mac to fields.joinToString("|")
        }.toList()

        val script = StringBuilder()
        script.append("set -eu\n")
        script.append("mkdir -p '$CLIENTS'\n")
        script.append("tmp='$BASE/.restore.tmp'\nrm -rf \"\$tmp\"\nmkdir -p \"\$tmp\"\n")
        fun stage(name: String, content: String) {
            script.append("printf '%s\\n' ").append(shellQuote(content)).append(" > \"\$tmp\"/").append(name).append('\n')
        }
        restored.forEach { (mac, config, entry) ->
            stage("$mac.conf", config)
            val state = entry.optString("state").trim()
            if (state.isNotEmpty()) stage("$mac.state", state)
            entry.optJSONObject("rules")?.let { rawRules ->
                val normalized = ClientRules.fromJson(rawRules).toJson().toString()
                stage("$mac.rules.json", normalized)
            }
        }
        disabledProfiles.forEach { (mac, config) -> stage("$mac.conf", config) }
        val globalPolicy = document.optString("globalPolicy").trim()
        if (globalPolicy.isNotEmpty()) stage("global.conf", globalPolicy)
        val globalState = document.optString("globalState").trim()
        if (globalState.isNotEmpty()) stage("global.state", globalState)
        val ttlConfig = document.optString("ttlConfig").trim()
        if (ttlConfig.isNotEmpty()) stage("ttl.conf", ttlConfig)
        val ttlRows = ttlClients?.let { rows ->
            (0 until rows.length()).map { rows.optString(it).trim() }.filter(String::isNotBlank)
        }.orEmpty()
        if (ttlRows.isNotEmpty()) stage("ttl_clients.conf", ttlRows.joinToString("\n"))
        val networkPolicyJson = document.optJSONObject("networkPolicy")?.let { raw ->
            val state = NetworkPolicyManager.parseConfig(raw)
            if (!state.isDefault) state.toConfigJson().toString() else null
        }
        if (networkPolicyJson != null) stage("network.json", networkPolicyJson)
        // Atomically move staged files into place.
        script.append("chmod 600 \"\$tmp\"/* 2>/dev/null || true\n")
        script.append("for f in \"\$tmp\"/*; do [ -e \"\$f\" ] || continue; b=\${f##*/}; ")
        script.append("case \"\$b\" in global.conf|global.state|ttl.conf|ttl_clients.conf|network.json) mv -f \"\$f\" '$BASE'/\"\$b\" ;; *) mv -f \"\$f\" '$CLIENTS'/\"\$b\" ;; esac; done\n")
        if (globalPolicy.isEmpty()) script.append("rm -f '$BASE/global.conf'\n")
        if (ttlRows.isEmpty()) script.append("rm -f '$BASE/ttl_clients.conf'\n")
        if (networkPolicyJson == null) script.append("rm -f '$BASE/network.json'\n")
        disabledProfiles.forEach { (mac, _) -> script.append("rm -f '$CLIENTS/$mac.rules.json'\n") }
        restored.forEach { (mac, _, entry) ->
            if (entry.optJSONObject("rules") == null) script.append("rm -f '$CLIENTS/$mac.rules.json'\n")
        }
        script.append("rmdir \"\$tmp\"\n")
        script.append("echo __RESTORE_DONE__\n")

        val output = runRootOutput(script.toString())
            ?: return@withContext Result(false, loc("Could not run restore command.", "Geri yükleme komutu çalıştırılamadı.", "无法运行恢复命令。"))
        if ("__RESTORE_DONE__" !in output) {
            return@withContext Result(false, output.lineSequence().lastOrNull(String::isNotBlank) ?: loc("Restore failed.", "Geri yükleme başarısız.", "恢复失败。"))
        }

        // App speed preferences must match the restored profiles; otherwise
        // syncing on the next scan could write back stale speeds.
        loadSavedRateLimits(context).keys.filterNot { it.startsWith("legacy:") }.forEach { clearSavedRateLimit(context, it) }
        restored.forEach { (mac, config, _) ->
            val fields = config.split('|')
            val down = fields.getOrNull(3)?.toIntOrNull() ?: 0
            val up = fields.getOrNull(4)?.toIntOrNull() ?: 0
            val pref = fields.getOrNull(6)?.toIntOrNull()
            if ((down > 0 || up > 0) && down in 0..1000 && up in 0..1000 && pref != null) {
                saveRateLimit(context, RateLimitConfig(fields[0], fields[1], down, up, ruleVersion = 3, macAddress = mac, tcPreference = pref))
            }
        }

        val restoredNames = linkedMapOf<String, String>()
        names.keys().forEach { mac ->
            val name = names.optString(mac).trim()
            if (name.isNotEmpty()) restoredNames[mac.lowercase()] = name.take(40)
        }
        saveDeviceNames(context, restoredNames)
        UnknownClientManager.markKnown(context, restoredMacs + restoredNames.keys)
        if (document.has("unknownClientBlock")) {
            UnknownClientManager.setBlockEnabled(context, document.optBoolean("unknownClientBlock", false))
        }
        UnknownClientManager.syncDaemonPolicy(context, restoredMacs + restoredNames.keys)
        Result(true, loc("${restored.size} device profiles restored.", "${restored.size} cihaz profili geri yüklendi.", "已恢复 ${restored.size} 个设备配置。"))
    }

    private fun moduleReady(): Boolean = runRootOutput("[ -f '$MODULE/service.sh' ] && echo yes")?.contains("yes") == true

    private fun section(text: String, marker: String): String {
        val start = text.indexOf("$marker\t")
        if (start < 0) return ""
        val end = text.indexOf("\n__", start)
        return text.substring(start, if (end < 0) text.length else end)
    }

    private fun sectionBlock(text: String, startMarker: String, endMarker: String): String {
        val start = text.indexOf(startMarker)
        if (start < 0) return ""
        val contentStart = text.indexOf('\n', start).let { if (it < 0) text.length else it + 1 }
        val end = text.indexOf(endMarker, contentStart).let { if (it < 0) text.length else it }
        return text.substring(contentStart, end)
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private fun runRootOutput(script: String): String? = try {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        if (!process.waitFor(20, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            null
        } else {
            val text = process.inputStream.bufferedReader().use { it.readText() }
            if (process.exitValue() == 0) text else null
        }
    } catch (_: Exception) {
        null
    }

    /** Writes the backup JSON document to the URI selected by the document picker. */
    suspend fun writeDocumentTo(context: Context, document: JSONObject, uri: android.net.Uri): Result =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(document.toString(2).toByteArray(Charsets.UTF_8))
                } ?: return@withContext Result(false, loc("Could not open selected location.", "Seçilen konum açılamadı.", "无法打开所选位置。"))
                Result(true, loc("Backup saved.", "Yedek kaydedildi.", "备份已保存。"))
            }.getOrElse {
                if (it is CancellationException) throw it
                Result(false, it.localizedMessage ?: loc("Could not write backup.", "Yedek yazılamadı.", "无法写入备份。"))
            }
        }

    fun defaultFileName(): String {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.ROOT).format(java.util.Date())
        return loc("pocket-router-backup-$stamp.json", "pocket-router-yedek-$stamp.json", "pocket-router-备份-$stamp.json")
    }
}
