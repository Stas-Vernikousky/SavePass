package com.example.savepass.data.repository

import com.example.savepass.core.crypto.FieldCodec
import com.example.savepass.core.sync.SyncScheduler
import com.example.savepass.data.icon.IconSource
import com.example.savepass.data.local.EntryDao
import com.example.savepass.data.local.toDomain
import com.example.savepass.data.local.toEntity
import com.example.savepass.domain.model.VaultEntry
import com.example.savepass.domain.repository.VaultRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Singleton
class VaultRepositoryImpl @Inject constructor(
    private val dao: EntryDao,
    private val codec: FieldCodec,
    private val syncScheduler: SyncScheduler,
    private val iconFetcher: IconSource,
    private val appScope: CoroutineScope,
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
        val previous = dao.getById(entity.id)
        dao.upsert(entity)
        when {
            // Icon already assigned (kept or freshly fetched by the editor).
            entity.iconPath != null -> Unit
            // User explicitly reset the icon — drop the local file too.
            previous?.iconPath != null -> iconFetcher.deleteIcon(entity.id)
            // Brand-new / still icon-less entry — try to fetch a favicon.
            else -> scheduleIconFetch(entity.id, entity.title, entity.url)
        }
        // Every change schedules the debounced (30 s) Drive backup.
        syncScheduler.scheduleDebounced()
    }

    override suspend fun softDelete(id: String): Result<Unit> = runCatching {
        dao.softDelete(id, System.currentTimeMillis())
        syncScheduler.scheduleDebounced()
    }

    override suspend fun applyMerged(entries: List<VaultEntry>): Result<Unit> = runCatching {
        val entities = entries.map { it.toEntity(codec) }
        dao.upsertAll(entities)
        // Entries restored from a Drive backup have no local icons yet.
        entities
            .filter { it.deletedAt == null && it.iconPath == null }
            .forEach { scheduleIconFetch(it.id, it.title, it.url) }
    }

    override suspend fun purgeTombstonesOlderThan(timestamp: Long) {
        dao.purgeTombstones(timestamp)
    }

    /** Fire-and-forget favicon lookup for freshly saved icon-less entries. */
    private fun scheduleIconFetch(id: String, title: String, url: String?) {
        appScope.launch {
            val file = iconFetcher.fetchAndStore(id, title, url)
            if (file != null) {
                dao.updateIconPath(id, file.absolutePath)
            }
        }
    }
}
