package com.example.savepass.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Unit tests of the master-password key derivation and DEK wrapping.
 * Small iteration counts keep the JVM tests fast; production uses 310 000.
 */
class KeyDerivationTest {

    private val salt = ByteArray(16) { it.toByte() }

    @Test
    fun `derivation is deterministic for the same password and salt`() {
        val first = KeyDerivation.derive("correct horse battery".toCharArray(), salt, iterations = 1_000)
        val second = KeyDerivation.derive("correct horse battery".toCharArray(), salt, iterations = 1_000)
        assertArrayEquals(first, second)
        assertEquals(KeyDerivation.KEY_LENGTH_BITS / 8, first.size)
    }

    @Test
    fun `different salt yields a different key`() {
        val otherSalt = ByteArray(16) { (it + 1).toByte() }
        val first = KeyDerivation.derive("password".toCharArray(), salt, iterations = 1_000)
        val second = KeyDerivation.derive("password".toCharArray(), otherSalt, iterations = 1_000)
        assertFalse(first.contentEquals(second))
    }

    @Test
    fun `different password yields a different key`() {
        val first = KeyDerivation.derive("password1".toCharArray(), salt, iterations = 1_000)
        val second = KeyDerivation.derive("password2".toCharArray(), salt, iterations = 1_000)
        assertFalse(first.contentEquals(second))
    }

    @Test
    fun `wrap and unwrap roundtrip restores the DEK`() {
        val kek = KeyDerivation.derive("master".toCharArray(), salt, iterations = 1_000)
        val dek = ByteArray(32) { 7 }
        val wrapped = VaultCrypto.wrap(kek, dek)
        assertArrayEquals(dek, VaultCrypto.unwrap(kek, wrapped))
    }

    @Test
    fun `wrong password cannot unwrap the DEK`() {
        val kek = KeyDerivation.derive("right".toCharArray(), salt, iterations = 1_000)
        val wrong = KeyDerivation.derive("wrong".toCharArray(), salt, iterations = 1_000)
        val wrapped = VaultCrypto.wrap(kek, ByteArray(32) { 7 })
        assertNull(VaultCrypto.unwrap(wrong, wrapped))
    }

    @Test
    fun `tampered blob cannot be unwrapped`() {
        val kek = KeyDerivation.derive("master".toCharArray(), salt, iterations = 1_000)
        val wrapped = VaultCrypto.wrap(kek, ByteArray(32) { 7 })
        wrapped[wrapped.size - 1] = (wrapped[wrapped.size - 1] + 1).toByte()
        assertNull(VaultCrypto.unwrap(kek, wrapped))
    }

    private fun assertFalse(condition: Boolean) {
        org.junit.Assert.assertFalse(condition)
    }
}
