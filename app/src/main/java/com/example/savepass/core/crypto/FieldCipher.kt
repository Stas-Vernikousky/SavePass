package com.example.savepass.core.crypto

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Authenticated encryption of individual sensitive fields with AES-256-GCM.
 *
 * Wire format: `enc1:` + Base64( versionByte[1] || IV[12] || ciphertext||tag ).
 *
 * Notes:
 *  - a fresh random IV is generated for every encryption (GCM requirement);
 *  - the GCM tag authenticates the ciphertext, so a wrong key or a tampered
 *    value is detected (fails with null instead of garbage);
 *  - `null` and `""` pass through unchanged so that "field absent" and
 *    "field empty" remain distinguishable without leaking more information.
 *
 * Runs on the JVM too, which makes it directly unit-testable.
 */
object FieldCipher {

    private const val VERSION_BYTE = 1
    private const val IV_LENGTH_BYTES = 12
    private const val TAG_LENGTH_BITS = 128
    private const val CIPHERTEXT_PREFIX = "enc1:"

    fun encrypt(key: SecretKey, plain: String?): String? {
        if (plain == null || plain.isEmpty()) return plain
        val iv = ByteArray(IV_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val blob = ByteArray(1 + iv.size + ciphertext.size)
        blob[0] = VERSION_BYTE.toByte()
        iv.copyInto(blob, 1)
        ciphertext.copyInto(blob, 1 + iv.size)
        return CIPHERTEXT_PREFIX + Base64.getEncoder().encodeToString(blob)
    }

    /** Returns the plaintext, or null if [stored] is not a valid ciphertext for [key]. */
    fun decrypt(key: SecretKey, stored: String?): String? {
        if (stored == null || stored.isEmpty()) return stored
        if (!stored.startsWith(CIPHERTEXT_PREFIX)) return null
        return try {
            val blob = Base64.getDecoder().decode(stored.removePrefix(CIPHERTEXT_PREFIX))
            if (blob.size <= IV_LENGTH_BYTES || blob[0].toInt() != VERSION_BYTE) return null
            val iv = blob.copyOfRange(1, 1 + IV_LENGTH_BYTES)
            val ciphertext = blob.copyOfRange(1 + IV_LENGTH_BYTES, blob.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }
}
