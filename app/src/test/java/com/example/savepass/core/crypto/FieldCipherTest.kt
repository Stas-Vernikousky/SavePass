package com.example.savepass.core.crypto

import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** AES-256-GCM field encryption: roundtrip, authentication, format. */
class FieldCipherTest {

    private val key = SecretKeySpec(ByteArray(32) { 1 }, "AES")
    private val otherKey = SecretKeySpec(ByteArray(32) { 2 }, "AES")

    @Test
    fun `roundtrip restores the plaintext`() {
        val encrypted = FieldCipher.encrypt(key, "p@ssw0rd!")
        assertEquals("p@ssw0rd!", FieldCipher.decrypt(key, encrypted))
    }

    @Test
    fun `null and empty pass through unchanged`() {
        assertNull(FieldCipher.encrypt(key, null))
        assertEquals("", FieldCipher.encrypt(key, ""))
        assertNull(FieldCipher.decrypt(key, null))
        assertEquals("", FieldCipher.decrypt(key, ""))
    }

    @Test
    fun `wrong key fails authentication`() {
        val encrypted = FieldCipher.encrypt(key, "secret")
        assertNull(FieldCipher.decrypt(otherKey, encrypted))
    }

    @Test
    fun `tampered ciphertext fails authentication`() {
        val encrypted = FieldCipher.encrypt(key, "secret")!!
        val tampered = encrypted.dropLast(2) + if (encrypted.last() == 'A') "B" else "A"
        assertNull(FieldCipher.decrypt(key, tampered))
    }

    @Test
    fun `same plaintext encrypts to different ciphertexts`() {
        val first = FieldCipher.encrypt(key, "same")
        val second = FieldCipher.encrypt(key, "same")
        assertNotEquals(first, second)
    }

    @Test
    fun `ciphertext uses the enc1 wire format`() {
        assertTrue(FieldCipher.encrypt(key, "x")!!.startsWith("enc1:"))
    }
}
