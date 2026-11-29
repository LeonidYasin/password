package com.vault.passwordmanager.data.crypto

import com.vault.passwordmanager.data.model.EncryptedBlob
import com.vault.passwordmanager.data.model.PasswordWrappedKey
import java.nio.CharBuffer
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM/Android cryptography primitives using PBKDF2WithHmacSHA256 and AES-256-GCM.
 */
object CryptoManager {
    private const val AES_ALGORITHM = "AES"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"

    const val AES_KEY_BYTES = 32
    const val GCM_IV_BYTES = 12
    const val GCM_TAG_BITS = 128
    const val SALT_BYTES = 16
    const val DEFAULT_PBKDF2_ITERATIONS = 210_000

    private val secureRandom = SecureRandom()

    fun generateDek(): ByteArray = ByteArray(AES_KEY_BYTES).also { secureRandom.nextBytes(it) }

    fun generateSalt(): ByteArray = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }

    fun secretKeyFromBytes(rawKey: ByteArray): SecretKey {
        require(rawKey.size == AES_KEY_BYTES) { "Expected $AES_KEY_BYTES-byte AES key" }
        return SecretKeySpec(rawKey, AES_ALGORITHM)
    }

    fun deriveKek(
        password: CharArray,
        salt: ByteArray,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    ): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, AES_KEY_BYTES * 8)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            val derived = factory.generateSecret(spec).encoded
            try {
                SecretKeySpec(derived, AES_ALGORITHM)
            } finally {
                wipe(derived)
            }
        } finally {
            spec.clearPassword()
        }
    }

    fun encryptWithKey(key: SecretKey, plaintext: ByteArray): EncryptedBlob {
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedBlob(
            ivBase64 = Base64.getEncoder().encodeToString(iv),
            ciphertextBase64 = Base64.getEncoder().encodeToString(ciphertext),
        )
    }

    fun decryptWithKey(key: SecretKey, blob: EncryptedBlob): ByteArray {
        val iv = Base64.getDecoder().decode(blob.ivBase64)
        val ciphertext = Base64.getDecoder().decode(blob.ciphertextBase64)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    fun wrapDekWithPassword(
        dek: ByteArray,
        password: CharArray,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    ): PasswordWrappedKey {
        val salt = generateSalt()
        val kek = deriveKek(password, salt, iterations)
        val blob = encryptWithKey(kek, dek)
        return PasswordWrappedKey(
            saltBase64 = Base64.getEncoder().encodeToString(salt),
            iterations = iterations,
            ivBase64 = blob.ivBase64,
            ciphertextBase64 = blob.ciphertextBase64,
        )
    }

    fun unwrapDekWithPassword(wrapped: PasswordWrappedKey, password: CharArray): ByteArray {
        val salt = Base64.getDecoder().decode(wrapped.saltBase64)
        val kek = deriveKek(password, salt, wrapped.iterations)
        return decryptWithKey(
            kek,
            EncryptedBlob(
                ivBase64 = wrapped.ivBase64,
                ciphertextBase64 = wrapped.ciphertextBase64,
            ),
        )
    }

    fun toUtf8Bytes(chars: CharArray): ByteArray {
        val byteBuffer = Charsets.UTF_8.encode(CharBuffer.wrap(chars))
        return ByteArray(byteBuffer.remaining()).also { byteBuffer.get(it) }.also {
            if (byteBuffer.hasArray()) {
                byteBuffer.array().fill(0)
            }
        }
    }

    fun wipe(bytes: ByteArray?) {
        bytes?.fill(0)
    }

    fun wipe(chars: CharArray?) {
        chars?.fill('\u0000')
    }
}
