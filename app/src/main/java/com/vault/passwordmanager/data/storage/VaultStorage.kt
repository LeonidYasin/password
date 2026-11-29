package com.vault.passwordmanager.data.storage

import com.vault.passwordmanager.data.crypto.CryptoManager
import com.vault.passwordmanager.data.model.EncryptedBlob
import com.vault.passwordmanager.data.model.PasswordEntry
import com.vault.passwordmanager.data.model.PasswordWrappedKey
import com.vault.passwordmanager.data.model.VaultPayload
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Persists encrypted vault records and wrapped DEK metadata to app-private files.
 */
class VaultStorage(private val baseDir: File) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val vaultFile = File(baseDir, "vault.enc")
    private val bioKeyFile = File(baseDir, "dek_bio.json")
    private val pwdKeyFile = File(baseDir, "dek_pwd.json")
    private val deviceKeyFile = File(baseDir, "dek_device.json")

    fun isVaultInitialized(): Boolean =
        vaultFile.exists() && (hasBiometricUnlock() || hasPasswordUnlock() || hasDeviceKeyUnlock())

    fun hasBiometricUnlock(): Boolean = bioKeyFile.exists()

    fun hasPasswordUnlock(): Boolean = pwdKeyFile.exists()

    fun hasDeviceKeyUnlock(): Boolean = deviceKeyFile.exists()

    fun readVault(dek: ByteArray): List<PasswordEntry> {
        if (!vaultFile.exists()) return emptyList()
        val blob = readJson(vaultFile, EncryptedBlob.serializer())
            ?: return emptyList()
        val key = CryptoManager.secretKeyFromBytes(dek)
        val plaintext = CryptoManager.decryptWithKey(key, blob)
        return try {
            val payload = json.decodeFromString(
                VaultPayload.serializer(),
                plaintext.toString(Charsets.UTF_8),
            )
            payload.entries
        } finally {
            CryptoManager.wipe(plaintext)
        }
    }

    fun writeVault(dek: ByteArray, entries: List<PasswordEntry>) {
        val payload = VaultPayload(entries = entries)
        val serialized = json.encodeToString(VaultPayload.serializer(), payload)
        val plaintext = serialized.toByteArray(Charsets.UTF_8)
        try {
            val key = CryptoManager.secretKeyFromBytes(dek)
            val blob = CryptoManager.encryptWithKey(key, plaintext)
            writeJsonAtomically(vaultFile, EncryptedBlob.serializer(), blob)
        } finally {
            CryptoManager.wipe(plaintext)
        }
    }

    fun saveBioWrappedDek(blob: EncryptedBlob) {
        writeJsonAtomically(bioKeyFile, EncryptedBlob.serializer(), blob)
    }

    fun readBioWrappedDek(): EncryptedBlob? = readJson(bioKeyFile, EncryptedBlob.serializer())

    fun removeBioWrappedDek() {
        bioKeyFile.delete()
    }

    fun savePwdWrappedDek(wrapped: PasswordWrappedKey) {
        writeJsonAtomically(pwdKeyFile, PasswordWrappedKey.serializer(), wrapped)
    }

    fun readPwdWrappedDek(): PasswordWrappedKey? = readJson(pwdKeyFile, PasswordWrappedKey.serializer())

    fun removePwdWrappedDek() {
        pwdKeyFile.delete()
    }

    fun saveDeviceWrappedDek(blob: EncryptedBlob) {
        writeJsonAtomically(deviceKeyFile, EncryptedBlob.serializer(), blob)
    }

    fun readDeviceWrappedDek(): EncryptedBlob? = readJson(deviceKeyFile, EncryptedBlob.serializer())

    fun removeDeviceWrappedDek() {
        deviceKeyFile.delete()
    }

    fun resetAll() {
        vaultFile.delete()
        bioKeyFile.delete()
        pwdKeyFile.delete()
        deviceKeyFile.delete()
    }

    private fun <T> readJson(file: File, serializer: KSerializer<T>): T? {
        if (!file.exists()) return null
        return json.decodeFromString(serializer, file.readText(Charsets.UTF_8))
    }

    private fun <T> writeJsonAtomically(file: File, serializer: KSerializer<T>, value: T) {
        baseDir.mkdirs()
        val tempFile = File(baseDir, "${file.name}.tmp")
        tempFile.writeText(json.encodeToString(serializer, value), Charsets.UTF_8)
        try {
            Files.move(
                tempFile.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                tempFile.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }
}
