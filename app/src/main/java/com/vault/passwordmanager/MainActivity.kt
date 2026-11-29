package com.vault.passwordmanager

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vault.passwordmanager.data.model.PasswordEntry
import com.vault.passwordmanager.ui.VaultScreenState
import com.vault.passwordmanager.ui.VaultViewModel
import com.vault.passwordmanager.ui.biometric.BiometricPromptRunner
import com.vault.passwordmanager.ui.screens.EntryEditorDialog
import com.vault.passwordmanager.ui.screens.SettingsDialog
import com.vault.passwordmanager.ui.screens.SetupScreen
import com.vault.passwordmanager.ui.screens.UnlockScreen
import com.vault.passwordmanager.ui.screens.VaultListScreen
import com.vault.passwordmanager.ui.theme.PasswordVaultTheme

class MainActivity : FragmentActivity() {
    private val viewModel: VaultViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )
        enableEdgeToEdge()

        setContent {
            PasswordVaultTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                var editingEntry by remember { mutableStateOf<PasswordEntry?>(null) }
                var isCreatingNew by remember { mutableStateOf(false) }
                var showSettings by remember { mutableStateOf(false) }

                when (state.screenState) {
                    VaultScreenState.Setup -> {
                        SetupScreen(
                            biometricAvailability = state.biometricAvailability,
                            isBusy = state.isBusy,
                            errorMessage = state.errorMessage,
                            onSetupBiometric = { optionalPassword ->
                                val cipher = viewModel.prepareBiometricSetupCipher() ?: return@SetupScreen
                                BiometricPromptRunner.authenticate(
                                    activity = this@MainActivity,
                                    title = "Защита отпечатком",
                                    subtitle = "Приложите палец, чтобы создать сейф",
                                    cipher = cipher,
                                    onStarted = { viewModel.setBiometricPromptActive(true) },
                                    onFinished = { viewModel.setBiometricPromptActive(false) },
                                    onSuccess = { authedCipher ->
                                        viewModel.completeSetupWithBiometric(
                                            authedCipher,
                                            optionalPassword,
                                        )
                                    },
                                    onError = { msg -> viewModel.reportError(msg) },
                                )
                            },
                            onSetupPasswordOnly = { password ->
                                viewModel.setupWithPasswordOnly(password)
                            },
                            onSetupWithoutLock = {
                                viewModel.setupWithoutLock()
                            },
                        )
                    }

                    VaultScreenState.Locked -> {
                        UnlockScreen(
                            hasBiometricEnabled = state.hasBiometricEnabled,
                            hasPasswordEnabled = state.hasPasswordEnabled,
                            hasDeviceKeyEnabled = state.hasDeviceKeyEnabled,
                            biometricAvailability = state.biometricAvailability,
                            isBusy = state.isBusy,
                            errorMessage = state.errorMessage,
                            onUnlockBiometric = {
                                val cipher = viewModel.prepareBiometricUnlockCipher() ?: return@UnlockScreen
                                BiometricPromptRunner.authenticate(
                                    activity = this@MainActivity,
                                    title = "Вход в сейф",
                                    subtitle = "Подтвердите отпечаток пальца",
                                    negativeButtonText = if (state.hasPasswordEnabled) {
                                        "Ввести пароль"
                                    } else {
                                        "Отмена"
                                    },
                                    cipher = cipher,
                                    onStarted = { viewModel.setBiometricPromptActive(true) },
                                    onFinished = { viewModel.setBiometricPromptActive(false) },
                                    onSuccess = { authedCipher ->
                                        viewModel.unlockWithBiometric(authedCipher)
                                    },
                                    onError = { msg -> viewModel.reportError(msg) },
                                )
                            },
                            onUnlockPassword = { password ->
                                viewModel.unlockWithPassword(password)
                            },
                            onUnlockDeviceKey = {
                                viewModel.unlockWithDeviceKey()
                            },
                            onResetVault = {
                                viewModel.resetVault()
                            },
                        )
                    }

                    VaultScreenState.Unlocked -> {
                        VaultListScreen(
                            entries = state.filteredEntries,
                            searchQuery = state.searchQuery,
                            infoMessage = state.infoMessage,
                            errorMessage = state.errorMessage,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onAddClick = {
                                editingEntry = null
                                isCreatingNew = true
                            },
                            onEntryClick = { entry ->
                                editingEntry = entry
                                isCreatingNew = false
                            },
                            onLockClick = {
                                editingEntry = null
                                isCreatingNew = false
                                showSettings = false
                                viewModel.lock()
                            },
                            onSettingsClick = { showSettings = true },
                            onMessageShown = viewModel::clearMessages,
                        )

                        if (isCreatingNew || editingEntry != null) {
                            val current = editingEntry
                            EntryEditorDialog(
                                entry = current,
                                onDismiss = {
                                    isCreatingNew = false
                                    editingEntry = null
                                },
                                onSave = { title, username, password, url, notes ->
                                    viewModel.saveEntry(
                                        id = current?.id,
                                        title = title,
                                        username = username,
                                        password = password,
                                        url = url,
                                        notes = notes,
                                    )
                                    isCreatingNew = false
                                    editingEntry = null
                                },
                                onDelete = current?.let { entryToDelete ->
                                    {
                                        viewModel.deleteEntry(entryToDelete.id)
                                        isCreatingNew = false
                                        editingEntry = null
                                    }
                                },
                            )
                        }

                        if (showSettings) {
                            SettingsDialog(
                                biometricAvailability = state.biometricAvailability,
                                hasBiometricEnabled = state.hasBiometricEnabled,
                                hasPasswordEnabled = state.hasPasswordEnabled,
                                isBusy = state.isBusy,
                                onDismiss = { showSettings = false },
                                onToggleBiometric = { enable ->
                                    if (enable) {
                                        val cipher = viewModel.prepareBiometricSetupCipher()
                                            ?: return@SettingsDialog
                                        BiometricPromptRunner.authenticate(
                                            activity = this@MainActivity,
                                            title = "Включить отпечаток",
                                            subtitle = "Приложите палец для привязки ключа",
                                            cipher = cipher,
                                            onStarted = { viewModel.setBiometricPromptActive(true) },
                                            onFinished = { viewModel.setBiometricPromptActive(false) },
                                            onSuccess = { authedCipher ->
                                                viewModel.enableBiometric(authedCipher)
                                            },
                                            onError = { msg -> viewModel.reportError(msg) },
                                        )
                                    } else {
                                        viewModel.disableBiometric()
                                    }
                                },
                                onSavePassword = viewModel::setOrChangePassword,
                                onRemovePassword = viewModel::removePassword,
                                onResetVault = {
                                    showSettings = false
                                    viewModel.resetVault()
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshEnvironment()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            viewModel.lockIfNeededOnBackground()
        }
    }
}
