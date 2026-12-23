package com.example.savepass.data.drive

import android.content.Context
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.http.ByteArrayContent
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import com.google.api.services.drive.model.File
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Google Drive REST API v3 client restricted to the hidden AppData folder
 * (scope https://www.googleapis.com/auth/drive.appdata):
 *
 *  - the app can only read/write files it created in `appDataFolder`;
 *  - the user cannot see, edit or accidentally delete them from the Drive UI;
 *  - OAuth tokens are obtained through Google Play Services (no password ever
 *    touches the app).
 *
 * All calls run on Dispatchers.IO. Auth failures surface as
 * UserRecoverableAuthException, network problems as IOException.
 */
@Singleton
class DriveBackupDataSourceImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : DriveBackupDataSource {

    private fun drive(): Drive {
        val account = com.google.android.gms.auth.api.signin.GoogleSignIn.getLastSignedInAccount(context)
            ?: error("No signed-in Google account")
        val credential = GoogleAccountCredential.usingOAuth2(context, listOf(DriveScopes.DRIVE_APPDATA))
            .setSelectedAccountName(account.email)
        return Drive.Builder(NetHttpTransport(), GsonFactory.getDefaultInstance(), credential)
            .setApplicationName("SavePass")
            .build()
    }

    override suspend fun listBackups(): List<DriveBackupMeta> = withContext(Dispatchers.IO) {
        val result = mutableListOf<DriveBackupMeta>()
        var pageToken: String? = null
        do {
            val page = drive().files().list()
                .setSpaces(APP_DATA_SPACE)
                .setQ("name contains 'vault_'")
                .setFields("nextPageToken, files(id, name, modifiedTime)")
                .setPageToken(pageToken)
                .execute()
            page.files?.forEach { file ->
                result += DriveBackupMeta(
                    id = file.id,
                    name = file.name,
                    modifiedTimeMs = file.modifiedTime?.value ?: 0L,
                )
            }
            pageToken = page.nextPageToken
        } while (pageToken != null)
        result
    }

    override suspend fun download(fileId: String): ByteArray = withContext(Dispatchers.IO) {
        drive().files().get(fileId).executeMediaAsInputStream().use { it.readBytes() }
    }

    override suspend fun upload(fileName: String, content: ByteArray): Unit = withContext(Dispatchers.IO) {
        val metadata = File()
            .setName(fileName)
            .setParents(listOf(APP_DATA_SPACE))
        val media = ByteArrayContent("application/octet-stream", content)
        drive().files().create(metadata, media).setFields("id").execute()
        Unit
    }

    override suspend fun delete(fileId: String): Unit = withContext(Dispatchers.IO) {
        drive().files().delete(fileId).execute()
        Unit
    }

    private companion object {
        const val APP_DATA_SPACE = "appDataFolder"
    }
}
