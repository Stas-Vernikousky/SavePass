package com.example.savepass.data.local

import com.example.savepass.core.crypto.FieldCodec
import com.example.savepass.domain.model.EntryCategory
import com.example.savepass.domain.model.VaultEntry

/**
 * Entity <-> domain mapping. Every transition crosses the encryption boundary:
 * `toDomain` decrypts sensitive fields, `toEntity` encrypts them.
 */
fun EntryEntity.toDomain(codec: FieldCodec): VaultEntry = VaultEntry(
    id = id,
    title = title,
    login = codec.decryptField(login),
    password = codec.decryptField(password),
    url = codec.decryptField(url),
    notes = codec.decryptField(notes),
    category = category.toCategory(),
    tags = tags.parseTags(),
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    iconPath = iconPath,
)

fun VaultEntry.toEntity(codec: FieldCodec): EntryEntity = EntryEntity(
    id = id,
    title = title.trim(),
    category = category.name,
    tags = tags.joinToString(TAG_SEPARATOR),
    login = codec.encryptField(login),
    password = codec.encryptField(password),
    url = codec.encryptField(url),
    notes = codec.encryptField(notes),
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    iconPath = iconPath,
)

private const val TAG_SEPARATOR = ","

private fun String.toCategory(): EntryCategory =
    if (isEmpty()) {
        EntryCategory.OTHER
    } else {
        runCatching { EntryCategory.valueOf(this) }.getOrDefault(EntryCategory.OTHER)
    }

private fun String.parseTags(): List<String> =
    split(TAG_SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }
