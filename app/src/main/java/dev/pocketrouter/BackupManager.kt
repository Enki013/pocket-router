package dev.pocketrouter

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Uygulama ayarlarının tam yedeği: cihaz adları, cihaz profilleri (kota/hız/
 * engel), ortak kota politikası, TTL yapılandırması ve isteğe bağlı sayaç
 * durumu. Go daemon'ı politika dosyalarını okur; bu sınıf yalnızca dosyaları
 * yazar ve uygulama tarafındaki cihaz adlarını SharedPreferences'tan taşır.
 */
object BackupManager {
    private const val BASE = "/data/adb/pocket-router"
    private const val CLIENTS = "$BASE/clients"
    private const val MODULE = "/data/adb/modules/pocket_router_core"
    private const val VERSION = 1
    private val macPattern = Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")
    // Daemon dosyalarına yazılacak satırlar yalnızca bu karakterleri içerebilir.
    private val safeLine = Regex("[A-Za-z0-9_.:| -]*")

    data class Result(val success: Boolean, val message: String, val document: JSONObject? = null)

    /**
     * Yedeği üretir. `includeCounters` false ise sayaçlar (`.state`) ve ortak
     * kota kullanımı yedeğe girmez; geri yüklemede sıfırdan başlar.
     */
    suspend fun export(context: Context, includeCounters: Boolean): Result = withContext(Dispatchers.IO) {
        if (!moduleReady()) return@withContext Result(false, "Pocket Router Core modülü bulunamadı.")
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
        ) ?: return@withContext Result(false, "Root komutu çalıştırılamadı.")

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
            // Sütunlar: CLIENT, mac, profil, sayaç durumu. Daemon'ın uygulanmış
            // kural imzası (.policy) cihaza özgüdür; yedeğe girmez.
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
                val (dns, fw) = NetworkPolicyManager.parseConfig(obj)
                val state = NetworkPolicyManager.NetworkState(dns = dns, firewall = fw)
                if (!state.isDefault) doc.put("networkPolicy", state.toConfigJson())
            }
        }
        Result(true, "Yedek oluşturuldu.", doc)
    }

    /**
     * Yedeği geri yükler. Belge önce tamamen doğrulanır; geçersiz bir alan
     * varsa hiçbir dosyaya dokunulmaz.
     *
     * - Yedekte olmayan mevcut profiller silinmez, kapalı profile çevrilir;
     *   böylece daemon o cihaza ait tc/iptables kurallarını kendisi kaldırır.
     * - Daemon'ın uygulanmış kural imzaları (.policy) korunur; eski kurallar
     *   imza farkı üzerinden temizlenir.
     * - Yedekte sayaç yoksa cihazdaki mevcut sayaçlar korunur.
     * - Uygulamanın hız profili tercihleri geri yüklenen profillerle eşitlenir.
     */
    suspend fun restore(context: Context, document: JSONObject): Result = withContext(Dispatchers.IO) {
        if (!moduleReady()) return@withContext Result(false, "Pocket Router Core modülü bulunamadı.")
        if (document.optInt("version", 0) != VERSION) {
            return@withContext Result(false, "Desteklenmeyen yedek sürümü.")
        }
        val clients = document.optJSONArray("clients") ?: JSONArray()
        val restored = mutableListOf<Triple<String, String, JSONObject>>()
        for (index in 0 until clients.length()) {
            val entry = clients.optJSONObject(index) ?: continue
            val mac = entry.optString("mac").lowercase()
            val config = entry.optString("config").trim()
            if (!macPattern.matches(mac)) return@withContext Result(false, "Geçersiz MAC: $mac")
            if (config.split('|').size !in 7..12) return@withContext Result(false, "$mac için profil biçimi geçersiz.")
            if (config.split('|').getOrNull(2)?.lowercase() != mac) {
                return@withContext Result(false, "$mac için profil MAC adresi eşleşmiyor.")
            }
            val state = entry.optString("state").trim()
            if (!safeLine.matches(config) || !safeLine.matches(state)) {
                return@withContext Result(false, "$mac için profil geçersiz karakter içeriyor.")
            }
            restored += Triple(mac, config, entry)
        }
        val names = document.optJSONObject("deviceNames") ?: JSONObject()
        names.keys().forEach { mac ->
            if (!macPattern.matches(mac.lowercase())) return@withContext Result(false, "Geçersiz cihaz adı anahtarı: $mac")
        }
        val ttlClients = document.optJSONArray("ttlClients")
        if (ttlClients != null) {
            for (index in 0 until ttlClients.length()) {
                val row = ttlClients.optString(index).trim()
                if (row.isEmpty()) continue
                val fields = row.split('|')
                if (fields.size != 5 || !macPattern.matches(fields[0]) || !safeLine.matches(row)) {
                    return@withContext Result(false, "Geçersiz TTL istemci satırı.")
                }
            }
        }

        for (key in listOf("globalPolicy", "globalState", "ttlConfig")) {
            if (!safeLine.matches(document.optString(key).trim())) {
                return@withContext Result(false, "Yedekteki $key alanı geçersiz.")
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
        ) ?: return@withContext Result(false, "Mevcut profiller okunamadı.")
        val disabledProfiles = currentListing.lineSequence().mapNotNull { line ->
            val parts = line.split('\t')
            val mac = parts.getOrNull(0)?.lowercase() ?: return@mapNotNull null
            if (!macPattern.matches(mac) || mac in restoredMacs) return@mapNotNull null
            val fields = parts.getOrNull(1)?.trim()?.split('|')?.toMutableList() ?: return@mapNotNull null
            if (fields.size !in 7..12) return@mapNotNull null
            // Hız, kota ve engel kapatılır; arayüz/adres/MAC/tercih korunur.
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
            val (dns, fw) = NetworkPolicyManager.parseConfig(raw)
            val state = NetworkPolicyManager.NetworkState(dns = dns, firewall = fw)
            if (!state.isDefault) state.toConfigJson().toString() else null
        }
        if (networkPolicyJson != null) stage("network.json", networkPolicyJson)
        // Hazırlanan dosyaları atomik olarak yerlerine taşı.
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
            ?: return@withContext Result(false, "Geri yükleme komutu çalıştırılamadı.")
        if ("__RESTORE_DONE__" !in output) {
            return@withContext Result(false, output.lineSequence().lastOrNull(String::isNotBlank) ?: "Geri yükleme başarısız.")
        }

        // Uygulamanın hız tercihleri profillerle aynı olmalı; aksi halde bir
        // sonraki taramadaki eşitleme eski hızları geri yazabilir.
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
        Result(true, "${restored.size} cihaz profili geri yüklendi.")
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

    /** Yedeği dosya seçicisinin verdiği URI'ye yazar. */
    suspend fun writeDocumentTo(context: Context, document: JSONObject, uri: android.net.Uri): Result =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(document.toString(2).toByteArray(Charsets.UTF_8))
                } ?: return@withContext Result(false, "Seçilen konum açılamadı.")
                Result(true, "Yedek kaydedildi.")
            }.getOrElse { Result(false, it.localizedMessage ?: "Yedek yazılamadı.") }
        }

    fun defaultFileName(): String {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.ROOT).format(java.util.Date())
        return "pocket-router-yedek-$stamp.json"
    }
}
