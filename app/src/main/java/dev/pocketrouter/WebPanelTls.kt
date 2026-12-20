package dev.pocketrouter

import android.content.Context
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/**
 * Yerel web yönetim paneli için harici bağımlılık gerektirmeyen, saf Android JCA
 * tabanlı kendinden imzalı X.509 v3 (ECDSA P-256 + SAN) TLS sertifika yöneticisi.
 * Özel anahtar yalnızca uygulamanın özel `filesDir` alanında PKCS12 içinde tutulur.
 */
object WebPanelTls {
    private const val KEYSTORE_FILE = "web_panel_tls.p12"
    private const val KEY_ALIAS = "web_panel"
    private const val COMMON_NAME = "Pocket Router Local"
    private const val DNS_SAN = "router.lan"
    private const val VALIDITY_DAYS = 825L
    private const val RENEW_BEFORE_MILLIS = 30L * 86_400_000L

    data class TlsBundle(
        val sslContext: SSLContext,
        val fingerprintSha256: String,
        val pemCertificate: String,
        val validUntilMillis: Long,
    )

    data class TlsCertInfo(
        val fingerprintSha256: String,
        val validUntilMillis: Long,
        val sanSummary: String,
    )

    @Synchronized
    fun loadOrCreate(
        context: Context,
        hotspotIp: String,
        forceRegenerate: Boolean = false,
    ): TlsBundle {
        val ksFile = File(context.filesDir, KEYSTORE_FILE)
        val password = WebPanelAuth.getOrCreateTlsKeystorePassword(context)
        try {
            if (!forceRegenerate && ksFile.exists()) {
                val loaded = tryLoadExisting(ksFile, password, hotspotIp)
                if (loaded != null) return loaded
            }
            val keyPair = generateEcKeyPair()
            val cert = generateSelfSignedCertificate(keyPair, hotspotIp)
            val ks = KeyStore.getInstance("PKCS12")
            ks.load(null, password)
            ks.setKeyEntry(KEY_ALIAS, keyPair.private, password, arrayOf(cert))
            saveAtomically(ksFile, ks, password)
            return buildBundle(ks, password, cert)
        } finally {
            password.fill('\u0000')
        }
    }

    @Synchronized
    fun readCertInfo(context: Context): TlsCertInfo? {
        val ksFile = File(context.filesDir, KEYSTORE_FILE)
        if (!ksFile.exists()) return null
        val password = WebPanelAuth.getOrCreateTlsKeystorePassword(context)
        return try {
            val ks = KeyStore.getInstance("PKCS12")
            FileInputStream(ksFile).use { ks.load(it, password) }
            val cert = ks.getCertificate(KEY_ALIAS) as? X509Certificate ?: return null
            val sans = cert.subjectAlternativeNames.orEmpty().mapNotNull { entry ->
                if (entry.size >= 2) entry[1]?.toString() else null
            }.joinToString(", ")
            TlsCertInfo(
                fingerprintSha256 = sha256Fingerprint(cert),
                validUntilMillis = cert.notAfter.time,
                sanSummary = sans,
            )
        } catch (_: Exception) {
            null
        } finally {
            password.fill('\u0000')
        }
    }

    @Synchronized
    fun deleteStoredCertificate(context: Context): Boolean {
        val ksFile = File(context.filesDir, KEYSTORE_FILE)
        return !ksFile.exists() || ksFile.delete()
    }

    private fun tryLoadExisting(ksFile: File, password: CharArray, hotspotIp: String): TlsBundle? {
        return try {
            val ks = KeyStore.getInstance("PKCS12")
            FileInputStream(ksFile).use { ks.load(it, password) }
            val cert = ks.getCertificate(KEY_ALIAS) as? X509Certificate ?: return null
            if (!ks.isKeyEntry(KEY_ALIAS)) return null
            val now = System.currentTimeMillis()
            if (cert.notAfter.time <= now + RENEW_BEFORE_MILLIS) return null
            if (!hasIpSan(cert, hotspotIp)) return null
            buildBundle(ks, password, cert)
        } catch (_: Exception) {
            null
        }
    }

    private fun hasIpSan(cert: X509Certificate, targetIp: String): Boolean {
        val sans = cert.subjectAlternativeNames ?: return false
        return sans.any { entry ->
            entry.size >= 2 && (entry[0] as? Int) == 7 && entry[1]?.toString() == targetIp
        }
    }

    private fun buildBundle(ks: KeyStore, password: CharArray, cert: X509Certificate): TlsBundle {
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(ks, password)
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(kmf.keyManagers, null, SecureRandom())
        return TlsBundle(
            sslContext = sslContext,
            fingerprintSha256 = sha256Fingerprint(cert),
            pemCertificate = toPem(cert.encoded),
            validUntilMillis = cert.notAfter.time,
        )
    }

    private fun saveAtomically(target: File, ks: KeyStore, password: CharArray) {
        val tmp = File(target.parentFile, "$KEYSTORE_FILE.tmp")
        FileOutputStream(tmp).use { out ->
            ks.store(out, password)
            out.flush()
            out.fd.sync()
        }
        if (target.exists() && !tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) {
                tmp.delete()
                throw IllegalStateException("TLS keystore kaydedilemedi.")
            }
        } else if (!target.exists()) {
            if (!tmp.renameTo(target)) {
                tmp.delete()
                throw IllegalStateException("TLS keystore kaydedilemedi.")
            }
        }
    }

    private fun generateEcKeyPair(): KeyPair {
        val gen = KeyPairGenerator.getInstance("EC")
        gen.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        return gen.generateKeyPair()
    }

    private fun generateSelfSignedCertificate(keyPair: KeyPair, hotspotIp: String): X509Certificate {
        val now = System.currentTimeMillis()
        val notBefore = Date(now - 86_400_000L)
        val notAfter = Date(now + VALIDITY_DAYS * 86_400_000L)

        val serialBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        serialBytes[0] = (serialBytes[0].toInt() and 0x7F).toByte()
        if (serialBytes.all { it.toInt() == 0 }) serialBytes[15] = 1
        val serial = BigInteger(1, serialBytes)

        // ECDSA-with-SHA256 OID: 1.2.840.10045.4.3.2 (parameters MUST be omitted per RFC 5758)
        val sigAlgId = derSeq(derOid(intArrayOf(1, 2, 840, 10045, 4, 3, 2)))

        // RDN: CN=Pocket Router Local
        val name = derSeq(
            derSet(
                derSeq(
                    derOid(intArrayOf(2, 5, 4, 3)),
                    derUtf8String(COMMON_NAME),
                ),
            ),
        )

        val validity = derSeq(derUtcTime(notBefore), derUtcTime(notAfter))
        val spki = keyPair.public.encoded

        // Extensions: BasicConstraints (CA:FALSE), KeyUsage (digitalSignature), EKU (serverAuth), SAN
        val extBasicConstraints = derExtension(
            oid = intArrayOf(2, 5, 29, 19),
            critical = true,
            value = derSeq(),
        )
        val extKeyUsage = derExtension(
            oid = intArrayOf(2, 5, 29, 15),
            critical = true,
            // BIT STRING: 7 unused bits, bit 0 (digitalSignature) set -> 0x80
            value = derTag(0x03, byteArrayOf(0x07, 0x80.toByte())),
        )
        val extEku = derExtension(
            oid = intArrayOf(2, 5, 29, 37),
            critical = false,
            value = derSeq(derOid(intArrayOf(1, 3, 6, 1, 5, 5, 7, 3, 1))),
        )
        val sanItems = mutableListOf<ByteArray>()
        sanItems += derTag(0x82, DNS_SAN.toByteArray(StandardCharsets.US_ASCII))
        val ipBytes = runCatching { InetAddress.getByName(hotspotIp).address }.getOrNull()
        if (ipBytes != null && ipBytes.size == 4) {
            sanItems += derTag(0x87, ipBytes)
        }
        if (hotspotIp != "127.0.0.1") {
            sanItems += derTag(0x87, byteArrayOf(127, 0, 0, 1))
        }
        val extSan = derExtension(
            oid = intArrayOf(2, 5, 29, 17),
            critical = false,
            value = derSeq(*sanItems.toTypedArray()),
        )
        val extensions = derTag(0xA3, derSeq(extBasicConstraints, extKeyUsage, extEku, extSan))

        val tbs = derSeq(
            derTag(0xA0, derInteger(BigInteger.valueOf(2))), // X.509 v3
            derInteger(serial),
            sigAlgId,
            name, // issuer
            validity,
            name, // subject
            spki,
            extensions,
        )

        val sig = Signature.getInstance("SHA256withECDSA")
        sig.initSign(keyPair.private)
        sig.update(tbs)
        val sigBytes = sig.sign()

        val certDer = derSeq(
            tbs,
            sigAlgId,
            derTag(0x03, byteArrayOf(0x00) + sigBytes),
        )
        val cf = CertificateFactory.getInstance("X.509")
        return cf.generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate
    }

    private fun derExtension(oid: IntArray, critical: Boolean, value: ByteArray): ByteArray {
        val parts = mutableListOf<ByteArray>()
        parts += derOid(oid)
        if (critical) parts += derTag(0x01, byteArrayOf(0xFF.toByte()))
        parts += derTag(0x04, value)
        return derSeq(*parts.toTypedArray())
    }

    private fun derSeq(vararg items: ByteArray): ByteArray = derTag(0x30, concat(*items))
    private fun derSet(vararg items: ByteArray): ByteArray = derTag(0x31, concat(*items))
    private fun derInteger(value: BigInteger): ByteArray = derTag(0x02, value.toByteArray())
    private fun derUtf8String(text: String): ByteArray = derTag(0x0C, text.toByteArray(StandardCharsets.UTF_8))

    private fun derUtcTime(date: Date): ByteArray {
        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return derTag(0x17, fmt.format(date).toByteArray(StandardCharsets.US_ASCII))
    }

    private fun derOid(components: IntArray): ByteArray {
        require(components.size >= 2)
        val out = ByteArrayOutputStream()
        out.write(components[0] * 40 + components[1])
        for (i in 2 until components.size) {
            encodeBase128(out, components[i])
        }
        return derTag(0x06, out.toByteArray())
    }

    private fun encodeBase128(out: ByteArrayOutputStream, value: Int) {
        var v = value
        if (v == 0) {
            out.write(0)
            return
        }
        val stack = IntArray(5)
        var n = 0
        while (v > 0) {
            stack[n++] = v and 0x7F
            v = v ushr 7
        }
        for (i in n - 1 downTo 0) {
            val b = stack[i]
            out.write(if (i > 0) b or 0x80 else b)
        }
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val len = derLength(content.size)
        val out = ByteArrayOutputStream(1 + len.size + content.size)
        out.write(tag)
        out.write(len)
        out.write(content)
        return out.toByteArray()
    }

    private fun derLength(length: Int): ByteArray {
        if (length < 0x80) return byteArrayOf(length.toByte())
        val bytes = mutableListOf<Byte>()
        var v = length
        while (v > 0) {
            bytes.add(0, (v and 0xFF).toByte())
            v = v ushr 8
        }
        return byteArrayOf((0x80 or bytes.size).toByte()) + bytes.toByteArray()
    }

    private fun concat(vararg arrays: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        for (a in arrays) out.write(a)
        return out.toByteArray()
    }

    private fun sha256Fingerprint(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    private fun toPem(der: ByteArray): String {
        val b64 = Base64.encodeToString(der, Base64.NO_WRAP)
        val sb = StringBuilder("-----BEGIN CERTIFICATE-----\n")
        var i = 0
        while (i < b64.length) {
            val end = minOf(i + 64, b64.length)
            sb.append(b64, i, end).append('\n')
            i = end
        }
        sb.append("-----END CERTIFICATE-----\n")
        return sb.toString()
    }
}
