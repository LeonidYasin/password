package com.vault.passwordmanager.data.model

import kotlinx.serialization.Serializable

@Serializable
data class PasswordEntry(
    val id: String,
    val title: String,
    val username: String,
    val password: String,
    val url: String = "",
    val notes: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class VaultPayload(
    val version: Int = 1,
    val entries: List<PasswordEntry> = emptyList(),
)

@Serializable
data class EncryptedBlob(
    val ivBase64: String,
    val ciphertextBase64: String,
)

@Serializable
data class PasswordWrappedKey(
    val saltBase64: String,
    val iterations: Int,
    val ivBase64: String,
    val ciphertextBase64: String,
)
