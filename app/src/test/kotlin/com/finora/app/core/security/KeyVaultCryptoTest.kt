package com.finora.app.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Mirrors the build-time encryption in app/build.gradle.kts (keyVaultFields). */
class KeyVaultCryptoTest {

    private val b64e = Base64.getEncoder()
    private val b64d: (String) -> ByteArray = { Base64.getDecoder().decode(it) }

    private fun encrypt(apiKey: String, certSha256: ByteArray, appId: String): KeyVaultCrypto.Fields {
        val rng = SecureRandom()
        val salt = ByteArray(32).also(rng::nextBytes)
        val key = KeyVaultCrypto.hkdfSha256(certSha256, salt, appId.toByteArray(), 32)
        val iv = ByteArray(12).also(rng::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            updateAAD(appId.toByteArray())
        }
        val blob = iv + cipher.doFinal(apiKey.toByteArray())
        val pad = ByteArray(blob.size).also(rng::nextBytes)
        val masked = ByteArray(blob.size) { (blob[it].toInt() xor pad[it].toInt()).toByte() }
        val third = (masked.size + 2) / 3
        return KeyVaultCrypto.Fields(
            b64e.encodeToString(masked.copyOfRange(0, third)),
            b64e.encodeToString(masked.copyOfRange(third, minOf(2 * third, masked.size))),
            b64e.encodeToString(masked.copyOfRange(minOf(2 * third, masked.size), masked.size)),
            b64e.encodeToString(pad),
            b64e.encodeToString(salt)
        )
    }

    private fun sha256(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())

    @Test
    fun `decrypts with the signing certificate it was built for`() {
        val cert = sha256("release-cert")
        val fields = encrypt("AIzaTestKey_123", cert, "com.finora.app")
        assertEquals("AIzaTestKey_123", KeyVaultCrypto.decrypt(fields, cert, "com.finora.app", b64d))
    }

    @Test
    fun `re-signed or renamed app cannot decrypt`() {
        val fields = encrypt("AIzaTestKey_123", sha256("release-cert"), "com.finora.app")
        assertNull(KeyVaultCrypto.decrypt(fields, sha256("attacker-cert"), "com.finora.app", b64d))
        assertNull(KeyVaultCrypto.decrypt(fields, sha256("release-cert"), "com.evil.app", b64d))
    }

    @Test
    fun `empty build fields mean no key`() {
        val empty = KeyVaultCrypto.Fields("", "", "", "", "")
        assertNull(KeyVaultCrypto.decrypt(empty, sha256("x"), "com.finora.app", b64d))
    }

    @Test
    fun `hkdf matches RFC 5869 test case 1`() {
        fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val okm = KeyVaultCrypto.hkdfSha256(
            ikm = hex("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b"),
            salt = hex("000102030405060708090a0b0c"),
            info = hex("f0f1f2f3f4f5f6f7f8f9"),
            length = 42
        )
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            okm.joinToString("") { "%02x".format(it) }
        )
    }
}
