package com.vault.passwordmanager.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.vault.passwordmanager.data.crypto.PasswordGenerator
import com.vault.passwordmanager.data.model.PasswordEntry
import com.vault.passwordmanager.ui.util.ClipboardHelper
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryEditorDialog(
    entry: PasswordEntry?,
    onDismiss: () -> Unit,
    onSave: (title: String, username: String, password: String, url: String, notes: String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val context = LocalContext.current
    var title by rememberSaveable(entry?.id) { mutableStateOf(entry?.title.orEmpty()) }
    var username by rememberSaveable(entry?.id) { mutableStateOf(entry?.username.orEmpty()) }
    var password by rememberSaveable(entry?.id) { mutableStateOf(entry?.password.orEmpty()) }
    var url by rememberSaveable(entry?.id) { mutableStateOf(entry?.url.orEmpty()) }
    var notes by rememberSaveable(entry?.id) { mutableStateOf(entry?.notes.orEmpty()) }
    var showPassword by rememberSaveable { mutableStateOf(entry == null) }
    var showGenerator by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var genLength by remember { mutableFloatStateOf(16f) }
    var genUpper by remember { mutableStateOf(true) }
    var genLower by remember { mutableStateOf(true) }
    var genDigits by remember { mutableStateOf(true) }
    var genSymbols by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (entry == null) "Новая запись" else "Редактирование") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        validationError = null
                    },
                    label = { Text("Сервис / название *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Логин / Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        validationError = null
                    },
                    label = { Text("Пароль *") },
                    singleLine = true,
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        Row {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                    contentDescription = "Показать/скрыть",
                                )
                            }
                            if (password.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        ClipboardHelper.copyText(
                                            context,
                                            "Пароль",
                                            password,
                                            isSensitive = true,
                                        )
                                    },
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Копировать")
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { showGenerator = !showGenerator }) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (showGenerator) "Скрыть генератор" else "Генератор пароля")
                    }
                    if (onDelete != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Удалить",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showGenerator) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Длина: ${genLength.roundToInt()}",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Slider(
                                value = genLength,
                                onValueChange = { genLength = it },
                                valueRange = 8f..32f,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = genUpper,
                                    onClick = {
                                        if (!genUpper || genLower || genDigits || genSymbols) {
                                            genUpper = !genUpper
                                        }
                                    },
                                    label = { Text("A-Z") },
                                )
                                FilterChip(
                                    selected = genLower,
                                    onClick = {
                                        if (genUpper || !genLower || genDigits || genSymbols) {
                                            genLower = !genLower
                                        }
                                    },
                                    label = { Text("a-z") },
                                )
                                FilterChip(
                                    selected = genDigits,
                                    onClick = {
                                        if (genUpper || genLower || !genDigits || genSymbols) {
                                            genDigits = !genDigits
                                        }
                                    },
                                    label = { Text("0-9") },
                                )
                                FilterChip(
                                    selected = genSymbols,
                                    onClick = {
                                        if (genUpper || genLower || genDigits || !genSymbols) {
                                            genSymbols = !genSymbols
                                        }
                                    },
                                    label = { Text("!@#") },
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = {
                                    password = PasswordGenerator.generate(
                                        PasswordGenerator.Options(
                                            length = genLength.roundToInt(),
                                            includeUppercase = genUpper,
                                            includeLowercase = genLower,
                                            includeDigits = genDigits,
                                            includeSymbols = genSymbols,
                                        ),
                                    )
                                    showPassword = true
                                    validationError = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Сгенерировать пароль")
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Сайт (URL)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Заметки") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        title.isBlank() -> validationError = "Укажите название сервиса"
                        password.isEmpty() -> validationError = "Введите или сгенерируйте пароль"
                        else -> onSave(title, username, password, url, notes)
                    }
                },
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Удалить запись?") },
            text = { Text("Запись «${entry?.title.orEmpty()}» будет удалена безвозвратно.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Отмена")
                }
            },
        )
    }
}
