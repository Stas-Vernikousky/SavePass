package com.example.savepass.data.sync

/**
 * Pure, deterministic merge used by Drive synchronization ("Объединить"):
 *
 *  - records unknown to one side are simply added;
 *  - between two live copies the one with the newer `updatedAt` wins;
 *  - a deletion tombstone beats any older update, so deletions propagate
 *    without resurrecting records;
 *  - ties are resolved in favour of the local copy (deterministic, lossless).
 *
 * Operates on ciphertext snapshots and therefore needs no key material.
 */
object VaultMerger {

    fun merge(local: List<SyncRecord>, remote: List<SyncRecord>): List<SyncRecord> {
        val byId = LinkedHashMap<String, SyncRecord>()
        local.forEach { byId[it.id] = it }
        remote.forEach { remoteRecord ->
            val localRecord = byId[remoteRecord.id]
            byId[remoteRecord.id] = if (localRecord == null) remoteRecord else resolve(localRecord, remoteRecord)
        }
        return byId.values.toList()
    }

    internal fun resolve(local: SyncRecord, remote: SyncRecord): SyncRecord = when {
        local.deletedAt != null && remote.deletedAt != null ->
            if (local.deletedAt >= remote.deletedAt) local else remote

        local.deletedAt != null ->
            if (local.deletedAt >= remote.updatedAt) local else remote

        remote.deletedAt != null ->
            if (remote.deletedAt >= local.updatedAt) remote else local

        else ->
            if (remote.updatedAt > local.updatedAt) remote else local
    }
}
