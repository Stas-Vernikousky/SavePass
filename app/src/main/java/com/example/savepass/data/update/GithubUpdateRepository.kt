package com.example.savepass.data.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.annotation.StringRes
import com.example.savepass.R
import com.example.savepass.core.version.VersionCompat
import com.example.savepass.domain.model.AppUpdate
import com.example.savepass.domain.repository.AppUpdateRepository
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Carries a user-facing message for a failed update check. */
class UpdateCheckException(@StringRes val messageRes: Int) : Exception()

/**
 * In-app updates via GitHub Releases, with two independent sources:
 *
 *  1. REST API  GET /repos/OWNER/REPO/releases/latest  — exact asset list;
 *  2. FALLBACK  GET https://github.com/OWNER/REPO/releases/latest — this web
 *     URL answers with a 302 redirect to /releases/tag/vX.Y.Z. It is not
 *     subject to API rate limits and stays reachable when api.github.com is
 *     throttled or blocked by the ISP (observed on Belarusian mobile
 *     networks). The APK URL is derived from the release naming convention
 *     SavePass-vX.Y.Z-debug.apk documented in the README.
 *
 * The repository is public, so no token is embedded in the app. All network
 * work happens on Dispatchers.IO; failures are returned as Result and carry
 * user-facing messages via [UpdateCheckException]. Field values are never
 * logged; only metadata is (tag "AppUpdate").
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
            val current = installedVersion()

            // 1) Primary source: the REST API.
            val viaApi = runCatching { fetchLatestRelease() }
                .onFailure { Log.i(TAG, "API source failed, will try the redirect fallback", it) }
                .getOrNull()
            if (viaApi != null) {
                val apkAsset = viaApi.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                val remoteTag = viaApi.tagName.orEmpty()
                if (apkAsset != null && remoteTag.isNotEmpty()) {
                    return@runCatching buildUpdateIfNewer(
                        tag = remoteTag,
                        title = viaApi.name ?: remoteTag,
                        downloadUrl = apkAsset.browserDownloadUrl,
                        apkFileName = apkAsset.name,
                        sizeBytes = apkAsset.size,
                        current = current,
                    )
                }
                Log.w(TAG, "API response has no APK asset, trying the redirect fallback")
            }

            // 2) Fallback: the public releases page redirect (no API limits).
            val tag = fetchLatestTagViaRedirect()
                ?: throw UpdateCheckException(R.string.update_no_connection)
            buildUpdateIfNewer(
                tag = tag,
                title = tag,
                downloadUrl = "https://github.com/$OWNER/$REPO/releases/download/$tag/$ASSET_PREFIX$tag.apk",
                apkFileName = "$ASSET_PREFIX$tag.apk",
                sizeBytes = 0,
                current = current,
            )
        }.onFailure { throwable ->
            when (throwable) {
                is UpdateCheckException -> Log.w(TAG, "Update check failed (user message)")
                else -> Log.w(TAG, "Update check failed", throwable)
            }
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

    private fun buildUpdateIfNewer(
        tag: String,
        title: String,
        downloadUrl: String,
        apkFileName: String,
        sizeBytes: Long,
        current: String,
    ): AppUpdate? {
        if (!VersionCompat.isNewer(tag, current)) return null
        return AppUpdate(
            tagName = tag,
            versionName = tag.removePrefix("v"),
            releaseTitle = title,
            downloadUrl = downloadUrl,
            apkFileName = apkFileName,
            sizeBytes = sizeBytes,
        )
    }

    /** Returns null when there are no releases yet (HTTP 404). */
    private fun fetchLatestRelease(): ReleaseDto? {
        val connection = openConnection(API_LATEST_RELEASE, followRedirects = true)
        try {
            if (connection.responseCode == 404) return null
            if (connection.responseCode !in 200..299) {
                throw rateLimitAware(connection.responseCode)
            }
            return connection.inputStream.bufferedReader().use { reader ->
                gson.fromJson(reader, ReleaseDto::class.java)
            }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * github.com/OWNER/REPO/releases/latest answers 302 with a Location
     * header pointing to /releases/tag/vX.Y.Z — the tag without any API call.
     */
    private fun fetchLatestTagViaRedirect(): String? {
        val connection = openConnection(WEB_LATEST_RELEASE, followRedirects = false)
        try {
            val location = connection.getHeaderField("Location") ?: return null
            val marker = "/releases/tag/"
            val index = location.indexOf(marker)
            if (index < 0) return null
            return location.substring(index + marker.length)
                .takeWhile { it.isLetterOrDigit() || it == '.' || it == '-' }
                .takeIf { it.isNotEmpty() }
                ?.also { Log.i(TAG, "Redirect fallback resolved tag=$it") }
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(url: String, followRedirects: Boolean): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.instanceFollowRedirects = followRedirects
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", USER_AGENT)
        return connection
    }

    private fun rateLimitAware(responseCode: Int): Exception =
        if (responseCode == 403 || responseCode == 429) {
            UpdateCheckException(R.string.update_rate_limited)
        } else {
            IOException("GitHub API HTTP $responseCode")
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
        const val WEB_LATEST_RELEASE = "https://github.com/$OWNER/$REPO/releases/latest"
        const val ASSET_PREFIX = "SavePass-v"
        const val USER_AGENT = "SavePass-App"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 30_000
        const val BUFFER_SIZE = 64 * 1024
    }
}
