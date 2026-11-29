package com.vault.passwordmanager.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.vault.passwordmanager.data.crypto.BiometricAvailability

@Composable
fun SettingsDialog(
    biometricAvailability: BiometricAvailability,
    hasBiometricEnabled: Boolean,
    hasPasswordEnabled: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSavePassword: (String) -> Unit,
    onRemovePassword: () -> Unit,
    onResetVault: () -> Unit,
) {
    var showPasswordEditor by remember { mutableStateOf(false) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройки защиты") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Вход по отпечатку", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = when {
                                hasBiometricEnabled -> "Включён"
                                biometricAvailability == BiometricAvailability.AVAILABLE -> "Выключен"
                                biometricAvailability == BiometricAvailability.NOT_ENROLLED ->
                                    "Отпечаток не добавлен в настройках Android"
                                else -> "Недоступно на устройстве"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = hasBiometricEnabled,
                        onCheckedChange = onToggleBiometric,
                        enabled = !isBusy &&
                            (hasBiometricEnabled || biometricAvailability == BiometricAvailability.AVAILABLE),
                    )
                }

                HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Мастер-пароль (опционально)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (hasPasswordEnabled) {
                            "Задан. Его можно изменить или удалить."
                        } else {
                            "Не задан. Можно добавить как запасной или основной способ входа."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                showPasswordEditor = !showPasswordEditor
                                localError = null
                            },
                            enabled = !isBusy,
                        ) {
                            Text(if (hasPasswordEnabled) "Изменить" else "Установить")
                        }
                        if (hasPasswordEnabled) {
                            TextButton(
                                onClick = {
                                    onRemovePassword()
                                    showPasswordEditor = false
                                },
                                enabled = !isBusy,
                            ) {
                                Text("Удалить пароль")
                            }
                        }
                    }

                    AnimatedVisibility(visible = showPasswordEditor) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newPassword,
                                onValueChange = {
                                    newPassword = it
                                    localError = null
                                },
                                label = { Text("Новый мастер-пароль") },
                                singleLine = true,
                                visualTransformation = if (showPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) {
                                                Icons.Rounded.VisibilityOff
                                            } else {
                                                Icons.Rounded.Visibility
                                            },
                                            contentDescription = "Показать пароль",
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = {
                                    confirmPassword = it
                                    localError = null
                                },
                                label = { Text("Повторите пароль") },
                                singleLine = true,
                                visualTransformation = if (showPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (localError != null) {
                                Text(
                                    text = localError!!,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Button(
                                onClick = {
                                    when {
                                        newPassword.isEmpty() -> localError = "Введите пароль"
                                        newPassword != confirmPassword -> localError = "Пароли не совпадают"
                                        else -> {
                                            onSavePassword(newPassword)
                                            newPassword = ""
                                            confirmPassword = ""
                                            showPasswordEditor = false
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Сохранить мастер-пароль")
                            }
                        }
                    }
                }

                HorizontalDivider()

                Spacer(modifier = Modifier.height(2.dp))
                TextButton(
                    onClick = { showResetConfirm = true },
                    enabled = !isBusy,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text("Удалить все данные и сбросить сейф")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        },
    )

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Сбросить сейф?") },
            text = { Text("Все сохранённые пароли будут удалены без возможности восстановления.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onResetVault()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text("Удалить всё")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Отмена")
                }
            },
        )
    }
}
