package com.example.savepass.data.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.example.savepass.core.version.VersionCompat
import com.example.savepass.domain.model.AppUpdate
import com.example.savepass.domain.repository.AppUpdateRepository
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * In-app updates via GitHub Releases:
 *
 *   GET /repos/Stas-Vernikousky/SavePass/releases/latest  -> tag comparison
 *   GET  <asset browser_download_url>                     -> APK download
 *
 * The repository is public, so no token is embedded in the app. All network
 * work happens on Dispatchers.IO; failures are returned as Result.
 */
@Singleton
class GithubUpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gson: Gson,
) : AppUpdateRepository {

    override fun installedVersion(): String {
        val packageManager = context.packageManager
        val versionName = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0)).versionName
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(context.packageName, 0).versionName
        }
        return versionName ?: "0.0.0"
    }

    override suspend fun checkForUpdates(): Result<AppUpdate?> = withContext(Dispatchers.IO) {
        runCatching {
            val release = fetchLatestRelease() ?: return@runCatching null
            val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                ?: return@runCatching null
            val remoteTag = release.tagName.orEmpty()
            if (!VersionCompat.isNewer(remoteTag, installedVersion())) return@runCatching null
            AppUpdate(
                tagName = remoteTag,
                versionName = remoteTag.removePrefix("v"),
                releaseTitle = release.name ?: remoteTag,
                downloadUrl = apkAsset.browserDownloadUrl,
                apkFileName = apkAsset.name,
                sizeBytes = apkAsset.size,
            )
        }.onFailure { throwable ->
            Log.w(TAG, "Update check failed", throwable)
        }
    }

    override suspend fun downloadApk(update: AppUpdate, onProgress: (Int) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = (context.getExternalFilesDir(null) ?: context.filesDir)
                    .resolve("updates")
                    .apply { mkdirs() }
                val target = dir.resolve(update.apkFileName)

                val connection = URL(update.downloadUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", USER_AGENT)
                try {
                    if (connection.responseCode !in 200..299) {
                        throw IOException("Download HTTP ${connection.responseCode}")
                    }
                    val total = connection.contentLengthLong.takeIf { it > 0 } ?: update.sizeBytes
                    connection.inputStream.use { input ->
                        target.outputStream().use { output ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            var read: Int
                            var written = 0L
                            var lastReported = -1
                            while (input.read(buffer).also { read = it } != -1) {
                                output.write(buffer, 0, read)
                                written += read
                                if (total > 0) {
                                    val percent = (written * 100 / total).toInt().coerceIn(0, 100)
                                    if (percent != lastReported) {
                                        lastReported = percent
                                        onProgress(percent)
                                    }
                                }
                            }
                        }
                    }
                    target
                } finally {
                    connection.disconnect()
                }
            }.onFailure { throwable ->
                Log.w(TAG, "APK download failed", throwable)
            }
        }

    /** Returns null when there are no releases yet (HTTP 404). */
    private fun fetchLatestRelease(): ReleaseDto? {
        val connection = URL(API_LATEST_RELEASE).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", USER_AGENT)
        try {
            if (connection.responseCode == 404) return null
            if (connection.responseCode !in 200..299) {
                throw IOException("GitHub API HTTP ${connection.responseCode}")
            }
            return connection.inputStream.bufferedReader().use { reader ->
                gson.fromJson(reader, ReleaseDto::class.java)
            }
        } finally {
            connection.disconnect()
        }
    }

    private data class ReleaseDto(
        @SerializedName("tag_name") val tagName: String? = null,
        val name: String? = null,
        val assets: List<AssetDto> = emptyList(),
    )

    private data class AssetDto(
        val name: String = "",
        @SerializedName("browser_download_url") val browserDownloadUrl: String = "",
        val size: Long = 0,
    )

    private companion object {
        const val TAG = "AppUpdate"
        const val OWNER = "Stas-Vernikousky"
        const val REPO = "SavePass"
        const val API_LATEST_RELEASE = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"
        const val USER_AGENT = "SavePass-App"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 30_000
        const val BUFFER_SIZE = 64 * 1024
    }
}
