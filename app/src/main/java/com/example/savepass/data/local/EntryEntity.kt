package com.example.savepass.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A single vault record.
 *
 * SECURITY: login / password / url / notes are stored ONLY as AES-256-GCM
 * ciphertext (`enc1:...`, see [com.example.savepass.core.crypto.FieldCipher]).
 * The database file therefore never contains plaintext secrets — only title,
 * category and tags are readable, because the home-screen search by first
 * letter and sorting operate on them.
 */
@Entity(tableName = "entries")
data class EntryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val tags: String,
    val login: String?,
    val password: String?,
    val url: String?,
    val notes: String?,
    val createdAt: Long,
    val updatedAt: Long,
    /** Non-null means "deleted" (tombstone) — kept for Drive sync merge. */
    val deletedAt: Long? = null,
    /** Local file with the service favicon — device-only, never synced. */
    val iconPath: String? = null,
)
