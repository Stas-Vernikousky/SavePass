package com.example.savepass.domain.security

import java.security.SecureRandom
import java.util.Random
import kotlin.math.log2

data class GeneratorOptions(
    val length: Int = 20,
    val lowercase: Boolean = true,
    val uppercase: Boolean = true,
    val digits: Boolean = true,
    val symbols: Boolean = true,
    val excludeAmbiguous: Boolean = true,
)

enum class PasswordStrength { WEAK, FAIR, GOOD, STRONG, EXCELLENT }

/**
 * Cryptographically secure password generator with an entropy-based strength
 * meter. Uses [SecureRandom]; every character is drawn uniformly, and at least
 * one character from each enabled set is guaranteed.
 */
object PasswordGenerator {

    const val MIN_LENGTH = 8
    const val MAX_LENGTH = 64

    private const val LOWERCASE = "abcdefghijklmnopqrstuvwxyz"
    private const val UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#$%^&*()-_=+[]{}<>?,."
    private const val AMBIGUOUS = "Il1O0o|'\"`"

    fun generate(options: GeneratorOptions, random: Random = SecureRandom()): String {
        val activeSets = buildList {
            if (options.lowercase) add(LOWERCASE)
            if (options.uppercase) add(UPPERCASE)
            if (options.digits) add(DIGITS)
            if (options.symbols) add(SYMBOLS)
        }
            .map { set -> if (options.excludeAmbiguous) set.filterNot { it in AMBIGUOUS } else set }
            .filter { it.isNotEmpty() }
        require(activeSets.isNotEmpty()) { "At least one character set must be enabled" }

        val length = options.length.coerceIn(MIN_LENGTH, MAX_LENGTH)
        val pool = activeSets.joinToString("")
        val chars = CharArray(length)

        // Guarantee one character from each enabled set...
        activeSets.forEachIndexed { index, set -> chars[index] = set[random.nextInt(set.length)] }
        // ...then fill the rest uniformly from the whole pool.
        for (index in activeSets.size until length) {
            chars[index] = pool[random.nextInt(pool.length)]
        }
        // Fisher–Yates so the guaranteed characters are not always first.
        for (i in chars.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars)
    }

    /** Shannon-entropy estimate of the character pool × length. */
    fun strengthOf(password: String): PasswordStrength {
        val poolSize = poolSizeOf(password)
        if (poolSize == 0) return PasswordStrength.WEAK
        return strengthOfBits(entropyBits(password))
    }

    /** Estimated entropy in bits: length × log2(pool size). Shown as «N бит» in the UI. */
    fun entropyBits(password: String): Double {
        val poolSize = poolSizeOf(password)
        if (poolSize == 0) return 0.0
        return password.length * log2(poolSize.toDouble())
    }

    private fun poolSizeOf(password: String): Int {
        var poolSize = 0
        if (password.any { it in LOWERCASE }) poolSize += LOWERCASE.length
        if (password.any { it in UPPERCASE }) poolSize += UPPERCASE.length
        if (password.any { it in DIGITS }) poolSize += DIGITS.length
        if (password.any { it in SYMBOLS }) poolSize += SYMBOLS.length
        return poolSize
    }

    private fun strengthOfBits(entropyBits: Double): PasswordStrength = when {
        entropyBits < 40 -> PasswordStrength.WEAK
        entropyBits < 60 -> PasswordStrength.FAIR
        entropyBits < 80 -> PasswordStrength.GOOD
        entropyBits < 100 -> PasswordStrength.STRONG
        else -> PasswordStrength.EXCELLENT
    }
}
