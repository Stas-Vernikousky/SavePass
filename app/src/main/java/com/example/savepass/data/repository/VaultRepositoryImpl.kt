package com.example.savepass.data.repository

import com.example.savepass.core.crypto.FieldCodec
import com.example.savepass.core.sync.SyncScheduler
import com.example.savepass.data.local.EntryDao
import com.example.savepass.data.local.toDomain
import com.example.savepass.data.local.toEntity
import com.example.savepass.domain.model.VaultEntry
import com.example.savepass.domain.repository.VaultRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class VaultRepositoryImpl @Inject constructor(
    private val dao: EntryDao,
    private val codec: FieldCodec,
    private val syncScheduler: SyncScheduler,
) : VaultRepository {

    override fun observeActiveEntries(): Flow<List<VaultEntry>> =
        dao.observeActive().map { list -> list.map { it.toDomain(codec) } }

    override suspend fun getEntry(id: String): VaultEntry? =
        dao.getById(id)?.takeIf { it.deletedAt == null }?.toDomain(codec)

    override suspend fun save(entry: VaultEntry): Result<Unit> = runCatching {
        val now = System.currentTimeMillis()
        val entity = entry
            .copy(
                createdAt = entry.createdAt.takeIf { it != 0L } ?: now,
                updatedAt = now,
                deletedAt = null,
            )
            .toEntity(codec)
        dao.upsert(entity)
        // Every change schedules the debounced (30 s) Drive backup.
        syncScheduler.scheduleDebounced()
    }

    override suspend fun softDelete(id: String): Result<Unit> = runCatching {
        dao.softDelete(id, System.currentTimeMillis())
        syncScheduler.scheduleDebounced()
    }

    override suspend fun applyMerged(entries: List<VaultEntry>): Result<Unit> = runCatching {
        dao.upsertAll(entries.map { it.toEntity(codec) })
    }

    override suspend fun purgeTombstonesOlderThan(timestamp: Long) {
        dao.purgeTombstones(timestamp)
    }
}
