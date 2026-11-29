package com.vault.passwordmanager.data.crypto

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import com.vault.passwordmanager.data.model.EncryptedBlob
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class BiometricAvailability {
    AVAILABLE,
    NOT_ENROLLED,
    UNAVAILABLE,
}

class BiometricKeyInvalidatedException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * Wraps and unwraps the vault's Data Encryption Key using hardware-backed AndroidKeyStore keys.
 */
object BiometricKeystoreManager {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val BIOMETRIC_KEY_ALIAS = "vault_biometric_dek_wrapper"
    private const val DEVICE_KEY_ALIAS = "vault_device_dek_wrapper"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun checkBiometricAvailability(context: Context): BiometricAvailability {
        val manager = BiometricManager.from(context)
        return when (manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NOT_ENROLLED
            else -> BiometricAvailability.UNAVAILABLE
        }
    }

    fun createBiometricEncryptCipher(): Cipher {
        val key = generateBiometricKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher
    }

    fun createBiometricDecryptCipher(ivBase64: String): Cipher {
        val key = getExistingKey(BIOMETRIC_KEY_ALIAS)
            ?: throw BiometricKeyInvalidatedException("Ключ биометрии отсутствует")
        val iv = Base64.getDecoder().decode(ivBase64)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        return try {
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(CryptoManager.GCM_TAG_BITS, iv))
            cipher
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw BiometricKeyInvalidatedException(
                "Биометрия была изменена на устройстве; ключ больше недействителен",
                e,
            )
        }
    }

    fun encryptBlobWithAuthenticatedCipher(cipher: Cipher, plaintext: ByteArray): EncryptedBlob {
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedBlob(
            ivBase64 = Base64.getEncoder().encodeToString(cipher.iv),
            ciphertextBase64 = Base64.getEncoder().encodeToString(ciphertext),
        )
    }

    fun decryptBlobWithAuthenticatedCipher(cipher: Cipher, blob: EncryptedBlob): ByteArray {
        val ciphertext = Base64.getDecoder().decode(blob.ciphertextBase64)
        return cipher.doFinal(ciphertext)
    }

    fun encryptDekWithDeviceKey(dek: ByteArray): EncryptedBlob {
        val key = getOrCreateDeviceKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return encryptBlobWithAuthenticatedCipher(cipher, dek)
    }

    fun decryptDekWithDeviceKey(blob: EncryptedBlob): ByteArray {
        val key = getExistingKey(DEVICE_KEY_ALIAS)
            ?: throw IllegalStateException("Ключ устройства не найден")
        return CryptoManager.decryptWithKey(key, blob)
    }

    fun deleteBiometricKey() {
        deleteKey(BIOMETRIC_KEY_ALIAS)
    }

    fun deleteDeviceKey() {
        deleteKey(DEVICE_KEY_ALIAS)
    }

    private fun generateBiometricKey(): SecretKey {
        deleteKey(BIOMETRIC_KEY_ALIAS)
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            BIOMETRIC_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }

        keyGenerator.init(builder.build())
        return keyGenerator.generateKey()
    }

    private fun getOrCreateDeviceKey(): SecretKey {
        getExistingKey(DEVICE_KEY_ALIAS)?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            DEVICE_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(false)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun getExistingKey(alias: String): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return keyStore.getKey(alias, null) as? SecretKey
    }

    private fun deleteKey(alias: String) {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(alias)) {
            keyStore.deleteEntry(alias)
        }
    }
}
