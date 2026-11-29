package com.vault.passwordmanager.data.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordGeneratorTest {
    @Test
    fun generatesExpectedLengthAndCharacterClasses() {
        val options = PasswordGenerator.Options(
            length = 20,
            includeUppercase = true,
            includeLowercase = true,
            includeDigits = true,
            includeSymbols = true,
        )
        val password = PasswordGenerator.generate(options)

        assertEquals(20, password.length)
        assertTrue(password.any { it.isUpperCase() })
        assertTrue(password.any { it.isLowerCase() })
        assertTrue(password.any { it.isDigit() })
        assertTrue(password.any { !it.isLetterOrDigit() })
    }

    @Test
    fun throwsWhenNoCharacterSetSelected() {
        val options = PasswordGenerator.Options(
            length = 12,
            includeUppercase = false,
            includeLowercase = false,
            includeDigits = false,
            includeSymbols = false,
        )
        assertThrows(IllegalArgumentException::class.java) {
            PasswordGenerator.generate(options)
        }
    }
}
