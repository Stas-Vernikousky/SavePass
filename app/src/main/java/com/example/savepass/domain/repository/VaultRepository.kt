package com.example.savepass.domain.repository

import com.example.savepass.domain.model.VaultEntry
import kotlinx.coroutines.flow.Flow

/**
 * Vault persistence port. All plaintext/ciphertext conversion happens inside
 * implementations; callers always deal with decrypted domain models.
 */
interface VaultRepository {

    /** Live list of non-deleted records. */
    fun observeActiveEntries(): Flow<List<VaultEntry>>

    suspend fun getEntry(id: String): VaultEntry?

    /**
     * Creates or updates a record. Assigns createdAt/updatedAt automatically
     * and schedules the debounced Drive backup.
     */
    suspend fun save(entry: VaultEntry): Result<Unit>

    /** Soft delete: keeps a tombstone so sync can propagate the deletion. */
    suspend fun softDelete(id: String): Result<Unit>

    /** Replaces the stored form of the given records (used by sync merge). */
    suspend fun applyMerged(entries: List<VaultEntry>): Result<Unit>

    /** Removes tombstones older than [timestamp] — called after a successful push. */
    suspend fun purgeTombstonesOlderThan(timestamp: Long)
}
