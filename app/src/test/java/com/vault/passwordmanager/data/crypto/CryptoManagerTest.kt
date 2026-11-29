package com.vault.passwordmanager.data.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.Base64
import javax.crypto.AEADBadTagException

class CryptoManagerTest {
    @Test
    fun encryptAndDecryptRoundTrip() {
        val dek = CryptoManager.generateDek()
        val key = CryptoManager.secretKeyFromBytes(dek)
        val plaintext = "secret-vault-payload".toByteArray(Charsets.UTF_8)

        val blob = CryptoManager.encryptWithKey(key, plaintext)
        val decrypted = CryptoManager.decryptWithKey(key, blob)

        assertArrayEquals(plaintext, decrypted)
    }

    @Test
    fun decryptWithWrongKeyFails() {
        val key1 = CryptoManager.secretKeyFromBytes(CryptoManager.generateDek())
        val key2 = CryptoManager.secretKeyFromBytes(CryptoManager.generateDek())
        val blob = CryptoManager.encryptWithKey(key1, "hello".toByteArray())

        assertThrows(AEADBadTagException::class.java) {
            CryptoManager.decryptWithKey(key2, blob)
        }
    }

    @Test
    fun decryptWithTamperedCiphertextFails() {
        val key = CryptoManager.secretKeyFromBytes(CryptoManager.generateDek())
        val blob = CryptoManager.encryptWithKey(key, "integrity-check".toByteArray())
        val rawCipher = Base64.getDecoder().decode(blob.ciphertextBase64)
        rawCipher[0] = (rawCipher[0].toInt() xor 0xFF).toByte()
        val tampered = blob.copy(ciphertextBase64 = Base64.getEncoder().encodeToString(rawCipher))

        assertThrows(AEADBadTagException::class.java) {
            CryptoManager.decryptWithKey(key, tampered)
        }
    }

    @Test
    fun wrapAndUnwrapDekWithPassword() {
        val dek = CryptoManager.generateDek()
        val password = "correct-horse-battery".toCharArray()
        val wrapped = CryptoManager.wrapDekWithPassword(dek, password, iterations = 10_000)

        val unwrapped = CryptoManager.unwrapDekWithPassword(wrapped, password)
        assertArrayEquals(dek, unwrapped)

        assertThrows(AEADBadTagException::class.java) {
            CryptoManager.unwrapDekWithPassword(wrapped, "wrong-password".toCharArray())
        }
    }

    @Test
    fun wipeZeroesBuffers() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        val chars = charArrayOf('a', 'b', 'c')

        CryptoManager.wipe(bytes)
        CryptoManager.wipe(chars)

        assertArrayEquals(byteArrayOf(0, 0, 0, 0), bytes)
        assertFalse(chars.any { it != '\u0000' })
    }
}
