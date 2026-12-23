package com.example.savepass.core.crypto

/**
 * Abstraction over the field cipher of an *unlocked* vault.
 *
 * Introduced so that repositories and mappers can be unit-tested without
 * Android Keystore: production binds [VaultCrypto], tests bind a plain fake.
 */
interface FieldCodec {
    /** True while the DEK is loaded in memory (after unlock). */
    val isUnlocked: Boolean

    fun encryptField(plain: String?): String?

    fun decryptField(stored: String?): String?
}
