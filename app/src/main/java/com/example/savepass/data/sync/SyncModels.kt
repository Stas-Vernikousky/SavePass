package com.example.savepass.data.sync

import com.example.savepass.data.local.EntryEntity

/**
 * Sync-level snapshot of one record. Sensitive fields remain ciphertext here —
 * the merge never decrypts anything, so it can even run while the vault is locked.
 */
data class SyncRecord(
    val id: String,
    val title: String,
    val category: String,
    val tags: String,
    val login: String?,
    val password: String?,
    val url: String?,
    val notes: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
)

fun EntryEntity.toSyncRecord(): SyncRecord = SyncRecord(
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

fun SyncRecord.toEntity(): EntryEntity = EntryEntity(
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

/** Classified reasons for a sync failure — mapped to Russian messages in the UI. */
enum class SyncError { NETWORK, AUTH_REQUIRED, DRIVE, ENCRYPTION, WRONG_PASSWORD }

/** Result of a push attempt (manual button or debounced background sync). */
sealed interface SyncOutcome {
    data object Success : SyncOutcome
    data object NoAccount : SyncOutcome
    data object Disabled : SyncOutcome

    /** Temporary failure (offline etc.) — WorkManager retries with exponential backoff. */
    data object Retryable : SyncOutcome
    data class Fatal(val error: SyncError) : SyncOutcome
}

/** Result of the "is there a newer version in the cloud?" check at app start. */
sealed interface RemoteCheck {
    data object UpToDate : RemoteCheck
    data class NewerRemote(val backup: RemoteBackupInfo) : RemoteCheck
    data class Failure(val error: SyncError) : RemoteCheck
}

data class RemoteBackupInfo(
    val fileName: String,
    val exportedAt: Long,
    val canMerge: Boolean,
)
