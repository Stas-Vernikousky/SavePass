package com.example.savepass.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Pure merge logic of Drive synchronization («Объединить»). */
class VaultMergerTest {

    private fun record(
        id: String,
        updatedAt: Long,
        deletedAt: Long? = null,
        title: String = id,
    ) = SyncRecord(
        id = id,
        title = title,
        category = "",
        tags = "",
        login = null,
        password = null,
        url = null,
        notes = null,
        createdAt = 0L,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
    )

    @Test
    fun `remote newer record wins`() {
        val merged = VaultMerger.merge(
            local = listOf(record("a", updatedAt = 100, title = "old")),
            remote = listOf(record("a", updatedAt = 200, title = "new")),
        )
        assertEquals("new", merged.single().title)
    }

    @Test
    fun `local newer record is kept`() {
        val merged = VaultMerger.merge(
            local = listOf(record("a", updatedAt = 300, title = "local-new")),
            remote = listOf(record("a", updatedAt = 200, title = "remote-old")),
        )
        assertEquals("local-new", merged.single().title)
    }

    @Test
    fun `records unknown to one side are added`() {
        val merged = VaultMerger.merge(
            local = listOf(record("a", updatedAt = 100)),
            remote = listOf(record("b", updatedAt = 100)),
        )
        assertEquals(2, merged.size)
        assertNotNull(merged.find { it.id == "a" })
        assertNotNull(merged.find { it.id == "b" })
    }

    @Test
    fun `local tombstone beats older remote update`() {
        val merged = VaultMerger.merge(
            local = listOf(record("a", updatedAt = 200, deletedAt = 200)),
            remote = listOf(record("a", updatedAt = 150)),
        )
        assertNotNull(merged.single().deletedAt)
    }

    @Test
    fun `remote tombstone beats older local update`() {
        val merged = VaultMerger.merge(
            local = listOf(record("a", updatedAt = 150)),
            remote = listOf(record("a", updatedAt = 200, deletedAt = 200)),
        )
        assertNotNull(merged.single().deletedAt)
    }

    @Test
    fun `newer live update resurrects an older tombstone`() {
        val merged = VaultMerger.merge(
            local = listOf(record("a", updatedAt = 300)),
            remote = listOf(record("a", updatedAt = 100, deletedAt = 100)),
        )
        assertNull(merged.single().deletedAt)
    }

    @Test
    fun `newer tombstone wins over older live copy`() {
        val merged = VaultMerger.merge(
            local = listOf(record("a", updatedAt = 400)),
            remote = listOf(record("a", updatedAt = 500, deletedAt = 500)),
        )
        assertNotNull(merged.single().deletedAt)
    }

    @Test
    fun `two tombstones resolve to the newest`() {
        val merged = VaultMerger.merge(
            local = listOf(record("a", updatedAt = 500, deletedAt = 500)),
            remote = listOf(record("a", updatedAt = 100, deletedAt = 100)),
        )
        assertEquals(500L, merged.single().deletedAt)
    }

    @Test
    fun `tie resolves in favour of the local copy`() {
        val merged = VaultMerger.merge(
            local = listOf(record("a", updatedAt = 100, title = "local")),
            remote = listOf(record("a", updatedAt = 100, title = "remote")),
        )
        assertEquals("local", merged.single().title)
    }
}
