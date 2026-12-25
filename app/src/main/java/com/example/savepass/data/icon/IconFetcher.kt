package com.example.savepass.data.icon

import android.content.Context
import android.util.Log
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
 * Downloads a favicon for a vault entry and stores it under filesDir/icons.
 *
 * Two public icon services are tried (both free, no API keys):
 *  1. DuckDuckGo /ip3 — returns HTTP 404 when there is no icon, which gives
 *     reliable "not found" detection for the background auto-fetch;
 *  2. Google s2 favicons — always answers, used as a fallback for the
 *     explicit "find by name" action from the editor.
 *
 * Local files are the single source of truth: only the path is stored in the
 * entry row, the bytes never leave the device and are NOT part of the
 * encrypted Drive backup.
 */
@Singleton
class IconFetcher @Inject constructor(
    @ApplicationContext private val context: Context,
) : IconSource {

    override suspend fun fetchAndStore(
        entryId: String,
        title: String,
        url: String?,
        allowFallback: Boolean,
    ): File? = withContext(Dispatchers.IO) {
        val domain = IconDomain.guessDomain(title, url) ?: return@withContext null
        val bytes = downloadFavicon(domain, allowFallback) ?: return@withContext null
        runCatching {
            val dir = File(context.filesDir, ICON_DIR).apply { mkdirs() }
            val file = File(dir, "$entryId.png")
            file.writeBytes(bytes)
            file
        }.onFailure { Log.w(TAG, "Icon store failed", it) }.getOrNull()
    }

    override fun deleteIcon(entryId: String) {
        runCatching {
            File(File(context.filesDir, ICON_DIR), "$entryId.png").delete()
        }
    }

    private fun downloadFavicon(domain: String, allowFallback: Boolean): ByteArray? {
        try {
            val connection = openConnection("https://icons.duckduckgo.com/ip3/$domain.ico")
            try {
                if (connection.responseCode == 200) {
                    return connection.inputStream.use { it.readBytes() }.takeIf { it.isNotEmpty() }
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: IOException) {
            Log.w(TAG, "DuckDuckGo icon fetch failed", e)
        }
        if (!allowFallback) return null
        return try {
            val connection =
                openConnection("https://www.google.com/s2/favicons?domain=$domain&sz=128")
            try {
                if (connection.responseCode == 200) {
                    connection.inputStream.use { it.readBytes() }.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: IOException) {
            Log.w(TAG, "Google icon fetch failed", e)
            null
        }
    }

    private fun openConnection(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.setRequestProperty("User-Agent", USER_AGENT)
        return connection
    }

    private companion object {
        const val TAG = "IconFetcher"
        const val ICON_DIR = "icons"
        const val USER_AGENT = "SavePass-App"
        const val CONNECT_TIMEOUT_MS = 8_000
        const val READ_TIMEOUT_MS = 15_000
    }
}
