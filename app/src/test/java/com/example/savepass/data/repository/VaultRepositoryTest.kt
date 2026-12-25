package com.example.savepass.data.repository

import com.example.savepass.core.crypto.FieldCodec
import com.example.savepass.core.sync.SyncScheduler
import com.example.savepass.data.icon.IconSource
import com.example.savepass.data.local.EntryDao
import com.example.savepass.data.local.EntryEntity
import com.example.savepass.domain.model.VaultEntry
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Repository logic on a fake DAO: field encryption at the storage boundary,
 * soft delete / tombstones, sync triggering, decryption on read.
 */
class VaultRepositoryTest {

    private val dao = FakeEntryDao()
    private val scheduler = FakeScheduler()
    private val repository = VaultRepositoryImpl(
        dao,
        IdentityCodec(),
        scheduler,
        FakeIconSource(),
        CoroutineScope(Dispatchers.Unconfined),
    )

    @Test
    fun `save encrypts sensitive fields and schedules a debounced sync`() = runTest {
        repository.save(VaultEntry(id = "1", title = "GitHub", login = "user", password = "secret"))

        val row = dao.rows["1"]
        assertNotNull(row)
        assertTrue(row!!.login!!.startsWith("enc:"))
        assertTrue(row.password!!.startsWith("enc:"))
        assertEquals(1, scheduler.debouncedCalls)
    }

    @Test
    fun `observe returns decrypted active entries`() = runTest {
        repository.save(VaultEntry(id = "1", title = "GitHub", login = "user", password = "secret"))

        val entries = repository.observeActiveEntries().first()
        assertEquals(1, entries.size)
        assertEquals("user", entries[0].login)
        assertEquals("secret", entries[0].password)
    }

    @Test
    fun `soft delete creates a tombstone and hides the record`() = runTest {
        repository.save(VaultEntry(id = "1", title = "GitHub"))
        repository.softDelete("1")

        assertNull(repository.observeActiveEntries().first().firstOrNull())
        assertNotNull(dao.rows["1"]!!.deletedAt)
        assertEquals(2, scheduler.debouncedCalls)
    }

    @Test
    fun `getEntry returns null for missing record`() = runTest {
        assertNull(repository.getEntry("nope"))
    }

    @Test
    fun `purge removes only old tombstones`() = runTest {
        repository.save(VaultEntry(id = "1", title = "GitHub"))
        repository.softDelete("1")

        // Tombstone is fresh — must survive a purge "now".
        repository.purgeTombstonesOlderThan(System.currentTimeMillis())
        assertNotNull(dao.rows["1"])

        // Far in the future — must be removed.
        repository.purgeTombstonesOlderThan(System.currentTimeMillis() + 31L * 24 * 60 * 60 * 1000)
        assertNull(dao.rows["1"])
    }
}

/** Identity codec: stands in for VaultCrypto in JVM tests. */
private class IdentityCodec : FieldCodec {
    override val isUnlocked: Boolean = true

    override fun encryptField(plain: String?): String? = plain?.let { "enc:$it" }

    override fun decryptField(stored: String?): String? = stored?.removePrefix("enc:")
}

private class FakeScheduler : SyncScheduler {
    var debouncedCalls = 0
    var nowCalls = 0

    override fun scheduleDebounced() {
        debouncedCalls++
    }

    override fun scheduleNow() {
        nowCalls++
    }
}

private class FakeEntryDao : EntryDao {
    val rows = LinkedHashMap<String, EntryEntity>()

    override fun observeActive(): Flow<List<EntryEntity>> = flow {
        emit(rows.values.filter { it.deletedAt == null })
    }

    override suspend fun getById(id: String): EntryEntity? = rows[id]

    override suspend fun getAll(): List<EntryEntity> = rows.values.toList()

    override suspend fun upsert(entry: EntryEntity) {
        rows[entry.id] = entry
    }

    override suspend fun upsertAll(entries: List<EntryEntity>) {
        entries.forEach { rows[it.id] = it }
    }

    override suspend fun softDelete(id: String, timestamp: Long) {
        rows[id] = rows[id]?.copy(deletedAt = timestamp, updatedAt = timestamp) ?: return
    }

    override suspend fun updateIconPath(id: String, path: String?) {
        val current = rows[id] ?: return
        rows[id] = current.copy(iconPath = path)
    }

    override suspend fun purgeTombstones(before: Long) {
        rows.entries.removeAll { entry ->
            val deletedAt = entry.value.deletedAt
            deletedAt != null && deletedAt < before
        }
    }

    override suspend fun deleteAll() {
        rows.clear()
    }
}

private class FakeIconSource : IconSource {
    override suspend fun fetchAndStore(
        entryId: String,
        title: String,
        url: String?,
        allowFallback: Boolean,
    ): File? = null

    override fun deleteIcon(entryId: String) = Unit
}
