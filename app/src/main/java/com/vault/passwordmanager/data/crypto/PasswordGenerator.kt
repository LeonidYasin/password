package com.vault.passwordmanager.data.crypto

import java.security.SecureRandom

/**
 * Generates cryptographically random passwords satisfying selected character classes.
 */
object PasswordGenerator {
    private const val UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val LOWERCASE = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#$%^&*()-_=+[]{};:,.<>?"

    private val random = SecureRandom()

    data class Options(
        val length: Int = 16,
        val includeUppercase: Boolean = true,
        val includeLowercase: Boolean = true,
        val includeDigits: Boolean = true,
        val includeSymbols: Boolean = true,
    )

    fun generate(options: Options = Options()): String {
        val pools = buildList {
            if (options.includeUppercase) add(UPPERCASE)
            if (options.includeLowercase) add(LOWERCASE)
            if (options.includeDigits) add(DIGITS)
            if (options.includeSymbols) add(SYMBOLS)
        }
        require(pools.isNotEmpty()) { "At least one character set must be selected" }
        val targetLength = options.length.coerceIn(4, 128)
        val combined = pools.joinToString(separator = "")

        val chars = ArrayList<Char>(targetLength)
        for (pool in pools) {
            if (chars.size < targetLength) {
                chars.add(pool[random.nextInt(pool.length)])
            }
        }
        while (chars.size < targetLength) {
            chars.add(combined[random.nextInt(combined.length)])
        }

        // Fisher-Yates shuffle using SecureRandom so required class positions aren't predictable.
        for (i in chars.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return chars.joinToString(separator = "")
    }
}
