package com.vault.passwordmanager.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vault.passwordmanager.data.crypto.BiometricAvailability
import com.vault.passwordmanager.data.crypto.BiometricKeyInvalidatedException
import com.vault.passwordmanager.data.crypto.BiometricKeystoreManager
import com.vault.passwordmanager.data.crypto.CryptoManager
import com.vault.passwordmanager.data.model.PasswordEntry
import com.vault.passwordmanager.data.storage.VaultStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.crypto.Cipher

sealed interface VaultScreenState {
    data object Setup : VaultScreenState
    data object Locked : VaultScreenState
    data object Unlocked : VaultScreenState
}

data class VaultUiState(
    val screenState: VaultScreenState = VaultScreenState.Setup,
    val biometricAvailability: BiometricAvailability = BiometricAvailability.UNAVAILABLE,
    val hasBiometricEnabled: Boolean = false,
    val hasPasswordEnabled: Boolean = false,
    val hasDeviceKeyEnabled: Boolean = false,
    val entries: List<PasswordEntry> = emptyList(),
    val searchQuery: String = "",
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
) {
    val filteredEntries: List<PasswordEntry>
        get() {
            val q = searchQuery.trim()
            if (q.isEmpty()) return entries
            return entries.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.username.contains(q, ignoreCase = true) ||
                    it.url.contains(q, ignoreCase = true)
            }
        }
}

class VaultViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = VaultStorage(application.filesDir)
    private var activeDek: ByteArray? = null
    private var biometricPromptActive = false

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    private fun buildInitialState(): VaultUiState {
        val availability = BiometricKeystoreManager.checkBiometricAvailability(getApplication())
        val initialized = storage.isVaultInitialized()
        return VaultUiState(
            screenState = if (initialized) VaultScreenState.Locked else VaultScreenState.Setup,
            biometricAvailability = availability,
            hasBiometricEnabled = storage.hasBiometricUnlock(),
            hasPasswordEnabled = storage.hasPasswordUnlock(),
            hasDeviceKeyEnabled = storage.hasDeviceKeyUnlock(),
        )
    }

    fun refreshEnvironment() {
        val availability = BiometricKeystoreManager.checkBiometricAvailability(getApplication())
        _uiState.update {
            it.copy(
                biometricAvailability = availability,
                hasBiometricEnabled = storage.hasBiometricUnlock(),
                hasPasswordEnabled = storage.hasPasswordUnlock(),
                hasDeviceKeyEnabled = storage.hasDeviceKeyUnlock(),
            )
        }
    }

    fun setBiometricPromptActive(active: Boolean) {
        biometricPromptActive = active
    }

    fun lockIfNeededOnBackground() {
        if (!biometricPromptActive && _uiState.value.screenState == VaultScreenState.Unlocked) {
            lock()
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun prepareBiometricSetupCipher(): Cipher? {
        return try {
            BiometricKeystoreManager.createBiometricEncryptCipher()
        } catch (e: Exception) {
            _uiState.update {
                it.copy(errorMessage = "Не удалось подготовить ключ отпечатка: ${e.message ?: "ошибка"}")
            }
            null
        }
    }

    fun completeSetupWithBiometric(authenticatedCipher: Cipher, optionalPassword: String?) {
        val passwordChars = optionalPassword?.takeIf { it.isNotEmpty() }?.toCharArray()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val dek = CryptoManager.generateDek()
                    try {
                        val bioBlob = BiometricKeystoreManager.encryptBlobWithAuthenticatedCipher(
                            authenticatedCipher,
                            dek,
                        )
                        storage.saveBioWrappedDek(bioBlob)
                        if (passwordChars != null) {
                            val pwdWrapped = CryptoManager.wrapDekWithPassword(dek, passwordChars)
                            storage.savePwdWrappedDek(pwdWrapped)
                        }
                        storage.writeVault(dek, emptyList())
                        dek.copyOf()
                    } finally {
                        CryptoManager.wipe(dek)
                        CryptoManager.wipe(passwordChars)
                    }
                }
            }
            result.onSuccess { dekCopy ->
                setUnlocked(dekCopy, emptyList(), "Сейф создан и защищён отпечатком")
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = "Ошибка создания сейфа: ${error.message ?: "неизвестная ошибка"}",
                    )
                }
            }
        }
    }

    fun setupWithPasswordOnly(password: String) {
        if (password.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Введите мастер-пароль") }
            return
        }
        val passwordChars = password.toCharArray()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val dek = CryptoManager.generateDek()
                    try {
                        val wrapped = CryptoManager.wrapDekWithPassword(dek, passwordChars)
                        storage.savePwdWrappedDek(wrapped)
                        storage.writeVault(dek, emptyList())
                        dek.copyOf()
                    } finally {
                        CryptoManager.wipe(dek)
                        CryptoManager.wipe(passwordChars)
                    }
                }
            }
            result.onSuccess { dekCopy ->
                setUnlocked(dekCopy, emptyList(), "Сейф создан и защищён мастер-паролем")
            }.onFailure { error ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = "Ошибка создания сейфа: ${error.message}")
                }
            }
        }
    }

    fun setupWithoutLock() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dek = CryptoManager.generateDek()
                    try {
                        val wrapped = BiometricKeystoreManager.encryptDekWithDeviceKey(dek)
                        storage.saveDeviceWrappedDek(wrapped)
                        storage.writeVault(dek, emptyList())
                        dek.copyOf()
                    } finally {
                        CryptoManager.wipe(dek)
                    }
                }
            }
            result.onSuccess { dekCopy ->
                setUnlocked(dekCopy, emptyList(), "Сейф создан в режиме быстрого доступа")
            }.onFailure { error ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = "Ошибка создания сейфа: ${error.message}")
                }
            }
        }
    }

    fun prepareBiometricUnlockCipher(): Cipher? {
        val blob = storage.readBioWrappedDek()
        if (blob == null) {
            _uiState.update { it.copy(errorMessage = "Ключ отпечатка не найден") }
            return null
        }
        return try {
            BiometricKeystoreManager.createBiometricDecryptCipher(blob.ivBase64)
        } catch (e: BiometricKeyInvalidatedException) {
            val hint = if (storage.hasPasswordUnlock()) {
                "Отпечатки на устройстве изменились. Войдите по мастер-паролю и заново включите отпечаток в настройках."
            } else {
                "Отпечатки на устройстве изменились, а запасной мастер-пароль не задан. Потребуется сброс сейфа."
            }
            _uiState.update { it.copy(errorMessage = hint) }
            null
        } catch (e: Exception) {
            _uiState.update {
                it.copy(errorMessage = "Не удалось запустить проверку отпечатка: ${e.message ?: "ошибка"}")
            }
            null
        }
    }

    fun unlockWithBiometric(authenticatedCipher: Cipher) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val blob = storage.readBioWrappedDek()
                        ?: error("Данные биометрического ключа не найдены")
                    val dek = BiometricKeystoreManager.decryptBlobWithAuthenticatedCipher(
                        authenticatedCipher,
                        blob,
                    )
                    try {
                        val entries = storage.readVault(dek)
                        dek.copyOf() to entries
                    } finally {
                        CryptoManager.wipe(dek)
                    }
                }
            }
            result.onSuccess { (dekCopy, entries) ->
                setUnlocked(dekCopy, entries, null)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = "Не удалось расшифровать сейф: ${error.message}",
                    )
                }
            }
        }
    }

    fun unlockWithPassword(password: String) {
        if (password.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Введите мастер-пароль") }
            return
        }
        val passwordChars = password.toCharArray()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val wrapped = storage.readPwdWrappedDek()
                        ?: error("Мастер-пароль не настроен")
                    val dek = CryptoManager.unwrapDekWithPassword(wrapped, passwordChars)
                    try {
                        val entries = storage.readVault(dek)
                        dek.copyOf() to entries
                    } finally {
                        CryptoManager.wipe(dek)
                    }
                }.also {
                    CryptoManager.wipe(passwordChars)
                }
            }
            result.onSuccess { (dekCopy, entries) ->
                setUnlocked(dekCopy, entries, null)
            }.onFailure {
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = "Неверный мастер-пароль")
                }
            }
        }
    }

    fun unlockWithDeviceKey() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val wrapped = storage.readDeviceWrappedDek()
                        ?: error("Ключ устройства не настроен")
                    val dek = BiometricKeystoreManager.decryptDekWithDeviceKey(wrapped)
                    try {
                        val entries = storage.readVault(dek)
                        dek.copyOf() to entries
                    } finally {
                        CryptoManager.wipe(dek)
                    }
                }
            }
            result.onSuccess { (dekCopy, entries) ->
                setUnlocked(dekCopy, entries, null)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = "Ошибка открытия сейфа: ${error.message}")
                }
            }
        }
    }

    fun lock() {
        CryptoManager.wipe(activeDek)
        activeDek = null
        val screen = if (storage.isVaultInitialized()) VaultScreenState.Locked else VaultScreenState.Setup
        _uiState.update {
            it.copy(
                screenState = screen,
                entries = emptyList(),
                searchQuery = "",
                errorMessage = null,
                infoMessage = null,
                hasBiometricEnabled = storage.hasBiometricUnlock(),
                hasPasswordEnabled = storage.hasPasswordUnlock(),
                hasDeviceKeyEnabled = storage.hasDeviceKeyUnlock(),
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun saveEntry(
        id: String?,
        title: String,
        username: String,
        password: String,
        url: String,
        notes: String,
    ) {
        val dek = activeDek ?: return
        val now = System.currentTimeMillis()
        val current = _uiState.value.entries
        val updated = if (id == null) {
            val newEntry = PasswordEntry(
                id = UUID.randomUUID().toString(),
                title = title.trim(),
                username = username.trim(),
                password = password,
                url = url.trim(),
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
            )
            listOf(newEntry) + current
        } else {
            current.map { entry ->
                if (entry.id == id) {
                    entry.copy(
                        title = title.trim(),
                        username = username.trim(),
                        password = password,
                        url = url.trim(),
                        notes = notes.trim(),
                        updatedAt = now,
                    )
                } else {
                    entry
                }
            }
        }
        persistEntries(dek, updated, infoMessage = if (id == null) "Запись добавлена" else "Запись обновлена")
    }

    fun deleteEntry(id: String) {
        val dek = activeDek ?: return
        val updated = _uiState.value.entries.filterNot { it.id == id }
        persistEntries(dek, updated, infoMessage = "Запись удалена")
    }

    fun enableBiometric(authenticatedCipher: Cipher) {
        val dek = activeDek ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val blob = BiometricKeystoreManager.encryptBlobWithAuthenticatedCipher(
                        authenticatedCipher,
                        dek,
                    )
                    storage.saveBioWrappedDek(blob)
                    storage.removeDeviceWrappedDek()
                    BiometricKeystoreManager.deleteDeviceKey()
                }
            }
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        hasBiometricEnabled = true,
                        hasDeviceKeyEnabled = false,
                        infoMessage = "Вход по отпечатку включён",
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = "Не удалось включить отпечаток: ${error.message}")
                }
            }
        }
    }

    fun disableBiometric() {
        val dek = activeDek ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val switchedToDeviceKey = withContext(Dispatchers.IO) {
                storage.removeBioWrappedDek()
                BiometricKeystoreManager.deleteBiometricKey()
                if (!storage.hasPasswordUnlock()) {
                    val wrapped = BiometricKeystoreManager.encryptDekWithDeviceKey(dek)
                    storage.saveDeviceWrappedDek(wrapped)
                    true
                } else {
                    false
                }
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    hasBiometricEnabled = false,
                    hasDeviceKeyEnabled = storage.hasDeviceKeyUnlock(),
                    infoMessage = if (switchedToDeviceKey) {
                        "Отпечаток отключён. Активен быстрый вход без пароля"
                    } else {
                        "Вход по отпечатку отключён"
                    },
                )
            }
        }
    }

    fun setOrChangePassword(newPassword: String) {
        if (newPassword.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Пароль не может быть пустым") }
            return
        }
        val dek = activeDek ?: return
        val passwordChars = newPassword.toCharArray()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val wrapped = CryptoManager.wrapDekWithPassword(dek, passwordChars)
                    storage.savePwdWrappedDek(wrapped)
                    storage.removeDeviceWrappedDek()
                    BiometricKeystoreManager.deleteDeviceKey()
                }.also {
                    CryptoManager.wipe(passwordChars)
                }
            }
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        hasPasswordEnabled = true,
                        hasDeviceKeyEnabled = false,
                        infoMessage = "Мастер-пароль сохранён",
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = "Ошибка сохранения пароля: ${error.message}")
                }
            }
        }
    }

    fun removePassword() {
        val dek = activeDek ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val switchedToDeviceKey = withContext(Dispatchers.IO) {
                storage.removePwdWrappedDek()
                if (!storage.hasBiometricUnlock()) {
                    val wrapped = BiometricKeystoreManager.encryptDekWithDeviceKey(dek)
                    storage.saveDeviceWrappedDek(wrapped)
                    true
                } else {
                    false
                }
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    hasPasswordEnabled = false,
                    hasDeviceKeyEnabled = storage.hasDeviceKeyUnlock(),
                    infoMessage = if (switchedToDeviceKey) {
                        "Мастер-пароль удалён. Активен быстрый вход без пароля"
                    } else {
                        "Мастер-пароль удалён (остаётся вход по отпечатку)"
                    },
                )
            }
        }
    }

    fun resetVault() {
        CryptoManager.wipe(activeDek)
        activeDek = null
        BiometricKeystoreManager.deleteBiometricKey()
        BiometricKeystoreManager.deleteDeviceKey()
        storage.resetAll()
        _uiState.update {
            VaultUiState(
                screenState = VaultScreenState.Setup,
                biometricAvailability = BiometricKeystoreManager.checkBiometricAvailability(getApplication()),
                infoMessage = "Сейф сброшен",
            )
        }
    }

    private fun persistEntries(dek: ByteArray, entries: List<PasswordEntry>, infoMessage: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching { storage.writeVault(dek, entries) }
            }
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        entries = entries,
                        infoMessage = infoMessage,
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = "Не удалось сохранить изменения: ${error.message}")
                }
            }
        }
    }

    private fun setUnlocked(dekCopy: ByteArray, entries: List<PasswordEntry>, info: String?) {
        CryptoManager.wipe(activeDek)
        activeDek = dekCopy
        _uiState.update {
            it.copy(
                screenState = VaultScreenState.Unlocked,
                entries = entries.sortedByDescending { entry -> entry.updatedAt },
                hasBiometricEnabled = storage.hasBiometricUnlock(),
                hasPasswordEnabled = storage.hasPasswordUnlock(),
                hasDeviceKeyEnabled = storage.hasDeviceKeyUnlock(),
                isBusy = false,
                errorMessage = null,
                infoMessage = info,
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        CryptoManager.wipe(activeDek)
        activeDek = null
    }
}
