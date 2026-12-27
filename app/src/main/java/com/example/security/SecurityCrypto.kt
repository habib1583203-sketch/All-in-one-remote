package com.example.security

import android.util.Base64
import com.example.data.model.PairingChallenge
import com.example.data.model.PeerRole
import com.example.data.model.PermissionScope
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic helpers for pairing challenges, HMAC envelope signing, and
 * AES-256-GCM passphrase-protected local backups.
 */
object SecurityCrypto {
    private val secureRandom = SecureRandom()
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12

    fun generatePairingChallenge(
        targetDeviceName: String,
        role: PeerRole,
        requestedScopes: Set<PermissionScope>,
        ttlSeconds: Long = 120L
    ): PairingChallenge {
        val pinInt = secureRandom.nextInt(900_000) + 100_000
        val pin = pinInt.toString()
        val nonceBytes = ByteArray(16).also(secureRandom::nextBytes)
        val nonce = Base64.encodeToString(nonceBytes, Base64.NO_WRAP)
        val certBytes = ByteArray(32).also(secureRandom::nextBytes)
        val certFingerprint = sha256Hex(certBytes).chunked(2).take(16).joinToString(":").uppercase()
        val expiresAt = System.currentTimeMillis() + ttlSeconds * 1000L
        val qrPayload = buildString {
            append("{\"v\":\"1.0.0\",")
            append("\"role\":\"${role.key}\",")
            append("\"pin\":\"$pin\",")
            append("\"nonce\":\"$nonce\",")
            append("\"cert\":\"$certFingerprint\",")
            append("\"exp\":$expiresAt}")
        }
        return PairingChallenge(
            targetDeviceName = targetDeviceName,
            role = role,
            pinCode = pin,
            nonce = nonce,
            certFingerprint = certFingerprint,
            qrPayload = qrPayload,
            expiresAtMs = expiresAt,
            requestedScopes = requestedScopes
        )
    }

    fun generateSessionSecretBase64(): String {
        val secretBytes = ByteArray(32).also(secureRandom::nextBytes)
        return Base64.encodeToString(secretBytes, Base64.NO_WRAP)
    }

    fun hmacSha256Base64(payload: String, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    fun verifyHmacSha256Base64(payload: String, secret: String, expectedBase64: String): Boolean {
        if (secret.isBlank() || expectedBase64.isBlank()) return false
        val computed = hmacSha256Base64(payload, secret).toByteArray(Charsets.UTF_8)
        val expected = expectedBase64.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(computed, expected)
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun encryptBackup(plainJson: String, passphrase: String): String {
        require(passphrase.length >= 8) { "Passphrase must be at least 8 characters." }
        val salt = ByteArray(SALT_BYTES).also(secureRandom::nextBytes)
        val iv = ByteArray(IV_BYTES).also(secureRandom::nextBytes)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherText = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        val b64 = Base64.NO_WRAP
        return "AIOR_ENC_V1:" +
            Base64.encodeToString(salt, b64) + ":" +
            Base64.encodeToString(iv, b64) + ":" +
            Base64.encodeToString(cipherText, b64)
    }

    fun decryptBackup(envelope: String, passphrase: String): String {
        val parts = envelope.trim().split(":")
        require(parts.size == 4 && parts[0] == "AIOR_ENC_V1") {
            "Unrecognized encrypted backup format."
        }
        val salt = Base64.decode(parts[1], Base64.NO_WRAP)
        val iv = Base64.decode(parts[2], Base64.NO_WRAP)
        val cipherText = Base64.decode(parts[3], Base64.NO_WRAP)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = factory.generateSecret(spec).encoded
        return SecretKeySpec(derived, "AES")
    }
}
