package com.finora.app.core.security

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import com.finora.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runtime side of the Gemini key protection set up in app/build.gradle.kts.
 *
 * The API key ships encrypted with AES-256-GCM. The AES key is derived with
 * HKDF-SHA256(ikm = SHA-256 of the APK signing certificate, salt = per-build random,
 * info = package name). An APK re-signed by someone else (or renamed) derives a different
 * key, GCM authentication fails, and [geminiApiKey] returns null: the assistant is
 * then disabled instead of leaking a working key.
 *
 * The key is never logged and never leaves this class except to build request headers.
 */
@Singleton
class KeyVault @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @Volatile private var cached: Lookup? = null

    private data class Lookup(val apiKey: String?, val certSha1Hex: String?)

    /** Decrypted Gemini API key, or null if absent or the APK signature does not match. */
    fun geminiApiKey(): String? = lookup().apiKey

    /** Uppercase hex SHA-1 of the signing certificate, for the X-Android-Cert header. */
    fun signingCertSha1Hex(): String? = lookup().certSha1Hex

    val packageName: String get() = context.packageName

    private fun lookup(): Lookup {
        cached?.let { return it }
        val result = runCatching {
            val certs = signingCertificates()
            val fields = KeyVaultCrypto.Fields(
                part1 = BuildConfig.KV_P1,
                part2 = BuildConfig.KV_P2,
                part3 = BuildConfig.KV_P3,
                pad = BuildConfig.KV_PAD,
                salt = BuildConfig.KV_SALT
            )
            var apiKey: String? = null
            var sha1: String? = null
            for (cert in certs) {
                val sha256 = MessageDigest.getInstance("SHA-256").digest(cert)
                val key = KeyVaultCrypto.decrypt(fields, sha256, context.packageName, ::decodeBase64)
                if (key != null) {
                    apiKey = key
                    sha1 = KeyVaultCrypto.sha1Hex(cert)
                    break
                }
            }
            Lookup(apiKey, sha1 ?: certs.firstOrNull()?.let(KeyVaultCrypto::sha1Hex))
        }.getOrElse { Lookup(null, null) }
        cached = result
        return result
    }

    private fun decodeBase64(value: String): ByteArray = Base64.decode(value, Base64.NO_WRAP)

    @SuppressLint("PackageManagerGetSignatures")
    @Suppress("DEPRECATION")
    private fun signingCertificates(): List<ByteArray> {
        val pm = context.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signing = info.signingInfo ?: return emptyList()
            val signers = if (signing.hasMultipleSigners()) {
                signing.apkContentsSigners
            } else {
                // Current certificate last; older rotated certificates before it.
                signing.signingCertificateHistory?.reversedArray()
            }
            signers?.map { it.toByteArray() }.orEmpty()
        } else {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            info.signatures?.map { it.toByteArray() }.orEmpty()
        }
    }
}

/** Pure crypto, kept free of Android types so it can be unit tested on the JVM. */
object KeyVaultCrypto {

    class Fields(
        val part1: String,
        val part2: String,
        val part3: String,
        val pad: String,
        val salt: String
    ) {
        val isEmpty: Boolean get() = pad.isEmpty() || salt.isEmpty()
    }

    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    fun decrypt(
        fields: Fields,
        certSha256: ByteArray,
        applicationId: String,
        base64: (String) -> ByteArray
    ): String? {
        if (fields.isEmpty) return null
        return try {
            val masked = base64(fields.part1) + base64(fields.part2) + base64(fields.part3)
            val pad = base64(fields.pad)
            if (masked.size != pad.size || masked.size <= GCM_IV_BYTES) return null
            val blob = ByteArray(masked.size) { i -> (masked[i].toInt() xor pad[i].toInt()).toByte() }
            val info = applicationId.toByteArray(Charsets.UTF_8)
            val aesKey = hkdfSha256(certSha256, base64(fields.salt), info, 32)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(aesKey, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, blob, 0, GCM_IV_BYTES)
            )
            cipher.updateAAD(info)
            val plain = cipher.doFinal(blob, GCM_IV_BYTES, blob.size - GCM_IV_BYTES)
            String(plain, Charsets.UTF_8).takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            // AEAD failure: wrong signing certificate, wrong package or tampered fields.
            null
        }
    }

    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val extract = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(salt, "HmacSHA256")) }
        val prk = extract.doFinal(ikm)
        val expand = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(prk, "HmacSHA256")) }
        val out = ArrayList<Byte>(length)
        var previous = ByteArray(0)
        var counter = 1
        while (out.size < length) {
            expand.update(previous)
            expand.update(info)
            expand.update(counter.toByte())
            previous = expand.doFinal()
            previous.forEach { out.add(it) }
            counter++
        }
        return out.take(length).toByteArray()
    }

    fun sha1Hex(cert: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(cert).joinToString("") { "%02X".format(it) }
}
