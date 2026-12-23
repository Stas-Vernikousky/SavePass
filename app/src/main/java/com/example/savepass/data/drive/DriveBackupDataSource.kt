package com.example.savepass.data.drive

/** Metadata of one vault_<timestamp>.dat file in the Drive AppData folder. */
data class DriveBackupMeta(
    val id: String,
    val name: String,
    val modifiedTimeMs: Long,
)

/**
 * Port to Google Drive (AppData space). Implementations perform all network
 * work on Dispatchers.IO and translate Google errors into exceptions the
 * caller can classify.
 */
interface DriveBackupDataSource {
    suspend fun listBackups(): List<DriveBackupMeta>
    suspend fun download(fileId: String): ByteArray
    suspend fun upload(fileName: String, content: ByteArray)
    suspend fun delete(fileId: String)
}
