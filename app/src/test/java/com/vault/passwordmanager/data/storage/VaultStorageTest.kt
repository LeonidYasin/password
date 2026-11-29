package com.vault.passwordmanager.data.storage

import com.vault.passwordmanager.data.crypto.CryptoManager
import com.vault.passwordmanager.data.model.EncryptedBlob
import com.vault.passwordmanager.data.model.PasswordEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import javax.crypto.AEADBadTagException

class VaultStorageTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun writeAndReadVaultEntries() {
        val storage = VaultStorage(tempFolder.newFolder("vault"))
        assertFalse(storage.isVaultInitialized())

        val dek = CryptoManager.generateDek()
        val entry = PasswordEntry(
            id = "id-1",
            title = "GitHub",
            username = "user@example.com",
            password = "s3cr3t!Password",
            url = "https://github.com",
            notes = "Personal account",
            createdAt = 1000L,
            updatedAt = 2000L,
        )

        storage.saveBioWrappedDek(EncryptedBlob("iv", "cipher"))
        storage.writeVault(dek, listOf(entry))

        assertTrue(storage.isVaultInitialized())
        assertTrue(storage.hasBiometricUnlock())
        assertEquals(listOf(entry), storage.readVault(dek))

        val wrongDek = CryptoManager.generateDek()
        assertThrows(AEADBadTagException::class.java) {
            storage.readVault(wrongDek)
        }
    }

    @Test
    fun resetAllRemovesVaultAndKeyWrappers() {
        val storage = VaultStorage(tempFolder.newFolder("vault-reset"))
        val dek = CryptoManager.generateDek()

        storage.saveBioWrappedDek(EncryptedBlob("iv", "cipher"))
        storage.savePwdWrappedDek(CryptoManager.wrapDekWithPassword(dek, "pass".toCharArray(), 1000))
        storage.saveDeviceWrappedDek(EncryptedBlob("iv2", "cipher2"))
        storage.writeVault(dek, emptyList())

        storage.resetAll()

        assertFalse(storage.isVaultInitialized())
        assertNull(storage.readBioWrappedDek())
        assertNull(storage.readPwdWrappedDek())
        assertNull(storage.readDeviceWrappedDek())
    }
}
