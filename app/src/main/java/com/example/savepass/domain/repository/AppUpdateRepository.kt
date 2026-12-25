package com.example.savepass.domain.repository

import com.example.savepass.domain.model.AppUpdate
import java.io.File
import kotlinx.coroutines.flow.Flow

/**
 * In-app update port: check GitHub Releases and download the APK.
 * Progress is reported as [Flow] emissions from 0 to 100.
 */
interface AppUpdateRepository {

    fun installedVersion(): String

    /**
     * Returns the newest release as [AppUpdate] when it is strictly newer
     * than the installed version, or null when up to date / no releases.
     */
    suspend fun checkForUpdates(): Result<AppUpdate?>

    /** Downloads the APK into app-external storage and returns the file. */
    suspend fun downloadApk(update: AppUpdate, onProgress: (Int) -> Unit): Result<File>
}
