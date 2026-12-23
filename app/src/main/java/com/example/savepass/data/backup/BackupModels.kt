package com.example.savepass.data.backup

import com.example.savepass.data.local.EntryEntity
import com.example.savepass.data.settings.KeyMaterial
import java.util.Base64

/**
 * DTO layer of the vault.dat backup file (Gson-serialized).
 *
 * Sensitive fields are transported exactly as stored — AES-256-GCM ciphertext —
 * so a cloud backup never contains plaintext secrets. The PBKDF2 key material
 * travels along so the vault can be restored on a new device using only the
 * master password.
 */
data class EntryDto(
    val id: String = "",
    val title: String = "",
    val category: String = "",
    val tags: String = "",
    val login: String? = null,
    val password: String? = null,
    val url: String? = null,
    val notes: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

data class KeyMaterialDto(
    val salt: String = "",
    val iterations: Int = 0,
    val wrappedKeyByPassword: String = "",
)

data class BackupPayload(
    val formatVersion: Int = 0,
    val exportedAt: Long = 0L,
    val deviceId: String = "",
    val keyMaterial: KeyMaterialDto? = null,
    val entries: List<EntryDto> = emptyList(),
)

fun EntryEntity.toDto(): EntryDto = EntryDto(
    id = id,
    title = title,
    category = category,
    tags = tags,
    login = login,
    password = password,
    url = url,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun EntryDto.toEntity(): EntryEntity = EntryEntity(
    id = id,
    title = title,
    category = category,
    tags = tags,
    login = login,
    password = password,
    url = url,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun KeyMaterial.toDto(): KeyMaterialDto = KeyMaterialDto(
    salt = Base64.getEncoder().encodeToString(salt),
    iterations = iterations,
    wrappedKeyByPassword = Base64.getEncoder().encodeToString(wrappedKeyByPassword),
)

fun KeyMaterialDto.toKeyMaterial(): KeyMaterial = KeyMaterial(
    salt = Base64.getDecoder().decode(salt),
    iterations = iterations,
    wrappedKeyByPassword = Base64.getDecoder().decode(wrappedKeyByPassword),
)
