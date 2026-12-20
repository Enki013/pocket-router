package dev.pocketrouter

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object WebPanelAuth {
    private const val PREFERENCES = "pocket_router_web_panel"
    private const val KEY_SALT = "admin_salt"
    private const val KEY_HASH = "admin_hash"
    private const val KEY_PORT = "listen_port"
    private const val KEY_AUTO_START = "auto_start"
    private const val KEY_TLS_ENABLED = "tls_enabled"
    private const val KEY_TLS_KS_PASS = "tls_ks_pass"
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    const val DEFAULT_PORT = 8080

    private val random = SecureRandom()

    fun hasPassword(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_SALT, null).isNullOrBlank() &&
                !prefs.getString(KEY_HASH, null).isNullOrBlank()
    }

    fun getPort(context: Context): Int =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getInt(KEY_PORT, DEFAULT_PORT)
            .takeIf { it in 1024..65535 } ?: DEFAULT_PORT

    fun setPort(context: Context, port: Int): Boolean {
        if (port !in 1024..65535) return false
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putInt(KEY_PORT, port)
            .apply()
        return true
    }

    fun isAutoStartEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_START, false)

    fun setAutoStartEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_AUTO_START, enabled)
            .apply()
    }

    fun isTlsEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getBoolean(KEY_TLS_ENABLED, false)

    fun setTlsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_TLS_ENABLED, enabled)
            .apply()
    }

    fun getOrCreateTlsKeystorePassword(context: Context): CharArray {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_TLS_KS_PASS, null)
        if (!existing.isNullOrBlank()) return existing.toCharArray()
        val created = generateToken()
        prefs.edit().putString(KEY_TLS_KS_PASS, created).apply()
        return created.toCharArray()
    }

    fun setPassword(context: Context, password: String): String? {
        if (password.length < 6) return "Parola en az 6 karakter olmalı."
        if (password.length > 128) return "Parola en fazla 128 karakter olabilir."
        val salt = ByteArray(16).also(random::nextBytes)
        val hash = pbkdf2(password, salt)
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
        return null
    }

    fun verifyPassword(context: Context, candidate: String): Boolean {
        if (candidate.isEmpty() || candidate.length > 128) return false
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val saltB64 = prefs.getString(KEY_SALT, null) ?: return false
        val hashB64 = prefs.getString(KEY_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        val actual = pbkdf2(candidate, salt)
        return MessageDigest.isEqual(actual, expected)
    }

    fun generateToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun pbkdf2(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
