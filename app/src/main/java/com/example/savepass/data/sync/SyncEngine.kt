package com.example.savepass.data.sync

import android.util.Log
import androidx.room.withTransaction
import com.example.savepass.core.crypto.FieldCipher
import com.example.savepass.core.crypto.VaultCrypto
import com.example.savepass.core.crypto.VaultKeyManager
import com.example.savepass.data.backup.BackupCodec
import com.example.savepass.data.drive.DriveBackupDataSource
import com.example.savepass.data.local.EntryDao
import com.example.savepass.data.local.EntryEntity
import com.example.savepass.data.local.VaultDatabase
import com.example.savepass.data.backup.toEntity
import com.example.savepass.data.backup.toKeyMaterial
import com.example.savepass.data.settings.SettingsRepository
import com.google.api.client.http.HttpResponseException
import java.io.IOException
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Orchestrates the whole Drive synchronization:
 *
 *   local encrypted vault ──push──▶ Drive AppData (vault_<ts>.dat, keep 5)
 *   Drive AppData ──pull/merge──▶ local encrypted vault
 *
 * Pushes happen (a) manually, (b) debounced 30 s after each change via
 * WorkManager, and at app start [checkRemote] decides whether the cloud holds
 * a newer version. The merge itself is ciphertext-only ([VaultMerger]); keys
 * are involved only when two different DEKs must be reconciled.
 */
@Singleton
class SyncEngine @Inject constructor(
    private val dao: EntryDao,
    private val db: VaultDatabase,
    private val drive: DriveBackupDataSource,
    private val settings: SettingsRepository,
    private val crypto: VaultCrypto,
    private val keyManager: VaultKeyManager,
    private val backupCodec: BackupCodec,
) {

    /** Push the local vault to Drive. */
    suspend fun push(auto: Boolean): SyncOutcome {
        val appSettings = settings.settings.first()
        if (auto && !appSettings.autoSyncEnabled) return SyncOutcome.Disabled
        if (appSettings.googleAccountEmail == null) return SyncOutcome.NoAccount
        return try {
            val now = System.currentTimeMillis()
            val payload = backupCodec.buildPayload(
                entries = dao.getAll(),
                exportedAt = now,
                deviceId = settings.deviceId(),
                keyMaterial = settings.keyMaterial(),
            )
            drive.upload(backupCodec.fileNameFor(now), backupCodec.encode(payload))
            pruneOldBackups(keep = MAX_BACKUPS)
            settings.setLastSyncAt(now)
            settings.setSyncNeedsAuth(false)
            // Tombstones survive locally for RETENTION so other devices learn
            // about deletions; older ones are safe to drop after a successful push.
            dao.purgeTombstones(now - TOMBSTONE_RETENTION_MS)
            SyncOutcome.Success
        } catch (e: HttpResponseException) {
            if (e.statusCode == 401 || e.statusCode == 403) {
                settings.setSyncNeedsAuth(true)
                SyncOutcome.Fatal(SyncError.AUTH_REQUIRED)
            } else {
                SyncOutcome.Fatal(SyncError.DRIVE)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.w(TAG, "Drive network failure", e)
            SyncOutcome.Retryable
        } catch (e: Exception) {
            Log.e(TAG, "Drive push failed", e)
            SyncOutcome.Fatal(SyncError.DRIVE)
        }
    }

    /** App-start check: does Drive hold a backup newer than anything local? */
    suspend fun checkRemote(): RemoteCheck {
        val appSettings = settings.settings.first()
        if (appSettings.googleAccountEmail == null) return RemoteCheck.UpToDate
        return try {
            val newest = drive.listBackups().maxByOrNull { it.modifiedTimeMs }
                ?: return RemoteCheck.UpToDate
            val payload = backupCodec.decode(drive.download(newest.id))
            val localNewest = maxOf(
                appSettings.lastSyncAt,
                dao.getAll().maxOfOrNull { it.updatedAt } ?: 0L,
            )
            if (payload.exportedAt <= localNewest) return RemoteCheck.UpToDate
            val localMaterial = settings.keyMaterial()
            val remoteMaterial = payload.keyMaterial?.toKeyMaterial()
            val canMerge = localMaterial != null && remoteMaterial != null &&
                backupCodec.sameKeyMaterial(remoteMaterial, localMaterial)
            RemoteCheck.NewerRemote(
                RemoteBackupInfo(
                    fileName = newest.name,
                    exportedAt = payload.exportedAt,
                    canMerge = canMerge,
                ),
            )
        } catch (e: HttpResponseException) {
            if (e.statusCode == 401 || e.statusCode == 403) {
                settings.setSyncNeedsAuth(true)
            }
            RemoteCheck.Failure(SyncError.AUTH_REQUIRED)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            RemoteCheck.Failure(SyncError.NETWORK)
        } catch (e: Exception) {
            Log.e(TAG, "Remote check failed", e)
            RemoteCheck.Failure(SyncError.DRIVE)
        }
    }

    /** "Скачать с облака": replace the local vault with the newest Drive backup. */
    suspend fun restoreFromRemote(): SyncOutcome {
        return try {
            val newest = drive.listBackups().maxByOrNull { it.modifiedTimeMs }
                ?: return SyncOutcome.Fatal(SyncError.DRIVE)
            val payload = backupCodec.decode(drive.download(newest.id))
            val material = payload.keyMaterial?.toKeyMaterial()
                ?: return SyncOutcome.Fatal(SyncError.ENCRYPTION)
            // The DEK of the backup can only be recovered with its master password.
            val remoteDek = crypto.tryUnwrapRemoteKey(material)
                ?: return SyncOutcome.Fatal(SyncError.WRONG_PASSWORD)
            settings.saveKeyMaterial(material)
            db.withTransaction {
                dao.deleteAll()
                dao.upsertAll(payload.entries.map { it.toEntity() })
            }
            keyManager.storeDek(remoteDek.encoded)
            crypto.adoptKey(remoteDek)
            settings.setLastSyncAt(payload.exportedAt)
            SyncOutcome.Success
        } catch (e: HttpResponseException) {
            if (e.statusCode == 401 || e.statusCode == 403) {
                settings.setSyncNeedsAuth(true)
            }
            SyncOutcome.Fatal(SyncError.AUTH_REQUIRED)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            SyncOutcome.Retryable
        } catch (e: Exception) {
            Log.e(TAG, "Restore failed", e)
            SyncOutcome.Fatal(SyncError.DRIVE)
        }
    }

    /** "Объединить": newest-wins merge of local and cloud records. */
    suspend fun mergeWithRemote(): SyncOutcome {
        return try {
            val newest = drive.listBackups().maxByOrNull { it.modifiedTimeMs }
                ?: return SyncOutcome.Fatal(SyncError.DRIVE)
            val payload = backupCodec.decode(drive.download(newest.id))
            val local = dao.getAll()
            val remote = payload.entries.map { it.toEntity() }

            val localMaterial = settings.keyMaterial()
            val remoteMaterial = payload.keyMaterial?.toKeyMaterial()
            val sameKey = remoteMaterial != null && localMaterial != null &&
                backupCodec.sameKeyMaterial(remoteMaterial, localMaterial)

            val normalizedRemote: List<EntryEntity> = if (sameKey || remoteMaterial == null) {
                remote
            } else {
                // Different data key: decrypt the remote records with the backup's
                // DEK (available only when the same master password was used) and
                // re-encrypt them under the local DEK.
                val remoteDek = crypto.tryUnwrapRemoteKey(remoteMaterial)
                    ?: return SyncOutcome.Fatal(SyncError.WRONG_PASSWORD)
                val localKey = crypto.currentDataKey()
                    ?: return SyncOutcome.Fatal(SyncError.ENCRYPTION)
                remote.map { reEncrypt(it, remoteDek, localKey) }
            }

            val merged = VaultMerger.merge(
                local.map { it.toSyncRecord() },
                normalizedRemote.map { it.toSyncRecord() },
            )
            db.withTransaction {
                dao.upsertAll(merged.map { it.toEntity() })
            }
            settings.setLastSyncAt(maxOf(payload.exportedAt, System.currentTimeMillis()))
            // Publish the merged state so the other device converges as well.
            push(auto = false)
        } catch (e: HttpResponseException) {
            if (e.statusCode == 401 || e.statusCode == 403) {
                settings.setSyncNeedsAuth(true)
            }
            SyncOutcome.Fatal(SyncError.AUTH_REQUIRED)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            SyncOutcome.Retryable
        } catch (e: Exception) {
            Log.e(TAG, "Merge failed", e)
            SyncOutcome.Fatal(SyncError.DRIVE)
        }
    }

    private suspend fun pruneOldBackups(keep: Int) {
        val metas = drive.listBackups().sortedByDescending { it.modifiedTimeMs }
        metas.drop(keep).forEach { meta ->
            runCatching { drive.delete(meta.id) }
        }
    }

    private fun reEncrypt(entity: EntryEntity, from: SecretKey, to: SecretKey): EntryEntity =
        entity.copy(
            login = FieldCipher.encrypt(to, FieldCipher.decrypt(from, entity.login)),
            password = FieldCipher.encrypt(to, FieldCipher.decrypt(from, entity.password)),
            url = FieldCipher.encrypt(to, FieldCipher.decrypt(from, entity.url)),
            notes = FieldCipher.encrypt(to, FieldCipher.decrypt(from, entity.notes)),
        )

    private companion object {
        const val TAG = "SyncEngine"
        const val MAX_BACKUPS = 5
        const val TOMBSTONE_RETENTION_MS = 30L * 24 * 60 * 60 * 1000
    }
}
