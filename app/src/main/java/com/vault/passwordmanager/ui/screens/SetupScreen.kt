package com.vault.passwordmanager.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vault.passwordmanager.data.crypto.BiometricAvailability

@Composable
fun SetupScreen(
    biometricAvailability: BiometricAvailability,
    isBusy: Boolean,
    errorMessage: String?,
    onSetupBiometric: (optionalPassword: String?) -> Unit,
    onSetupPasswordOnly: (password: String) -> Unit,
    onSetupWithoutLock: () -> Unit,
) {
    val canUseBiometric = biometricAvailability == BiometricAvailability.AVAILABLE
    var addOptionalPassword by rememberSaveable { mutableStateOf(!canUseBiometric) }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }

    val displayError = localError ?: errorMessage

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = if (canUseBiometric) Icons.Rounded.Fingerprint else Icons.Rounded.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Сейф паролей",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (canUseBiometric) {
                    "Все пароли шифруются локально на устройстве. Вы можете открывать сейф отпечатком пальца — мастер-пароль задавать не обязательно."
                } else {
                    "Все пароли шифруются локально. На этом устройстве отпечаток не настроен — задайте мастер-пароль или выберите быстрый вход."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))

            if (canUseBiometric) {
                Button(
                    onClick = {
                        localError = null
                        if (addOptionalPassword) {
                            when {
                                password.isEmpty() -> {
                                    localError = "Введите мастер-пароль или выключите переключатель"
                                    return@Button
                                }
                                password != confirmPassword -> {
                                    localError = "Пароли не совпадают"
                                    return@Button
                                }
                            }
                        }
                        onSetupBiometric(if (addOptionalPassword) password else null)
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (addOptionalPassword) {
                                "Включить отпечаток и пароль"
                            } else {
                                "Включить вход по отпечатку"
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Мастер-пароль",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = if (canUseBiometric) {
                                    "Опционально: как запасной способ входа"
                                } else {
                                    "Рекомендуется для защиты хранилища"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (canUseBiometric) {
                            Switch(
                                checked = addOptionalPassword,
                                onCheckedChange = {
                                    addOptionalPassword = it
                                    localError = null
                                },
                                enabled = !isBusy,
                            )
                        }
                    }

                    AnimatedVisibility(visible = addOptionalPassword || !canUseBiometric) {
                        Column {
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    localError = null
                                },
                                label = { Text("Мастер-пароль") },
                                singleLine = true,
                                enabled = !isBusy,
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
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = {
                                    confirmPassword = it
                                    localError = null
                                },
                                label = { Text("Повторите пароль") },
                                singleLine = true,
                                enabled = !isBusy,
                                visualTransformation = if (showPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            if (!canUseBiometric) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        localError = null
                                        when {
                                            password.isEmpty() -> localError = "Введите мастер-пароль"
                                            password != confirmPassword -> localError = "Пароли не совпадают"
                                            else -> onSetupPasswordOnly(password)
                                        }
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Создать с мастер-паролем")
                                }
                            } else {
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(
                                    onClick = {
                                        localError = null
                                        when {
                                            password.isEmpty() -> localError = "Введите мастер-пароль"
                                            password != confirmPassword -> localError = "Пароли не совпадают"
                                            else -> onSetupPasswordOnly(password)
                                        }
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.align(Alignment.End),
                                ) {
                                    Text("Только мастер-пароль (без отпечатка)")
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onSetupWithoutLock,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Продолжить без пароля и отпечатка")
            }

            if (displayError != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = displayError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
