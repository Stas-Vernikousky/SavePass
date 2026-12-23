package com.example.savepass.domain.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordGeneratorTest {

    private val lower = "abcdefghijklmnopqrstuvwxyz"
    private val upper = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private val digits = "0123456789"
    private val symbols = "!@#$%^&*()-_=+[]{}<>?,."

    @Test
    fun `length is respected within 8-64`() {
        for (length in 8..16) {
            assertEquals(length, PasswordGenerator.generate(GeneratorOptions(length = length)).length)
        }
        // Out-of-range values are clamped.
        assertEquals(PasswordGenerator.MIN_LENGTH, PasswordGenerator.generate(GeneratorOptions(length = 1)).length)
        assertEquals(PasswordGenerator.MAX_LENGTH, PasswordGenerator.generate(GeneratorOptions(length = 100)).length)
    }

    @Test
    fun `only selected sets are used`() {
        val digitsOnly = PasswordGenerator.generate(
            GeneratorOptions(length = 24, lowercase = false, uppercase = false, digits = true, symbols = false),
        )
        assertTrue(digitsOnly.all { it in digits })

        val lowerOnly = PasswordGenerator.generate(
            GeneratorOptions(length = 24, lowercase = true, uppercase = false, digits = false, symbols = false),
        )
        assertTrue(lowerOnly.all { it in lower })
    }

    @Test
    fun `every enabled set contributes at least one character`() {
        val password = PasswordGenerator.generate(GeneratorOptions(length = 8))
        assertTrue(password.any { it in lower })
        assertTrue(password.any { it in upper })
        assertTrue(password.any { it in digits })
        assertTrue(password.any { it in symbols })
    }

    @Test
    fun `ambiguous characters can be excluded`() {
        val ambiguous = "Il1O0o|'\"`"
        repeat(100) {
            val password = PasswordGenerator.generate(GeneratorOptions(length = 32, excludeAmbiguous = true))
            assertFalse(password.any { it in ambiguous })
        }
    }

    @Test
    fun `generation is randomized`() {
        val first = PasswordGenerator.generate(GeneratorOptions(length = 16))
        val second = PasswordGenerator.generate(GeneratorOptions(length = 16))
        assertNotEquals(first, second)
    }

    @Test
    fun `no enabled set throws`() {
        assertThrows(IllegalArgumentException::class.java) {
            PasswordGenerator.generate(
                GeneratorOptions(lowercase = false, uppercase = false, digits = false, symbols = false),
            )
        }
    }

    @Test
    fun `strength grows with entropy`() {
        assertEquals(PasswordStrength.WEAK, PasswordGenerator.strengthOf("abc"))
        assertEquals(PasswordStrength.WEAK, PasswordGenerator.strengthOf("12345678"))
        val strong = PasswordGenerator.strengthOf(PasswordGenerator.generate(GeneratorOptions(length = 32)))
        assertTrue(strong == PasswordStrength.STRONG || strong == PasswordStrength.EXCELLENT)
    }
}
