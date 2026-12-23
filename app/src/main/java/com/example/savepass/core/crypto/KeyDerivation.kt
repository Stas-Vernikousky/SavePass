package com.example.savepass.core.crypto

import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Derives the key-encryption key (KEK) from the user's master password with
 * PBKDF2-HMAC-SHA256 (NIST SP 800-132).
 *
 * The master password itself is NEVER stored anywhere — neither in plaintext nor
 * as a hash. Only the derived KEK exists, in memory, for the lifetime of an
 * unlocked session; it is used solely to unwrap the random data key (DEK).
 *
 * Iteration count follows the "100 000+" requirement with a comfortable margin
 * (310 000 is the OWASP 2023 recommendation for PBKDF2-HMAC-SHA256 on mobile).
 */
object KeyDerivation {

    const val DEFAULT_ITERATIONS = 310_000
    const val KEY_LENGTH_BITS = 256
    const val SALT_LENGTH_BYTES = 16

    fun generateSalt(): ByteArray =
        ByteArray(SALT_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }

    /**
     * @param password   master password characters (not retained afterwards)
     * @param salt       random per-vault salt, persisted in DataStore
     * @param iterations work factor; must be >= 100 000 in production paths
     *                   (tests may pass a small value to keep them fast)
     */
    fun derive(password: CharArray, salt: ByteArray, iterations: Int = DEFAULT_ITERATIONS): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
        } finally {
            // Erase the password copy held inside the spec.
            spec.clearPassword()
        }
    }
}
