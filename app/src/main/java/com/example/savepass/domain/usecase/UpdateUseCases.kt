package com.example.savepass.domain.usecase

import com.example.savepass.domain.model.AppUpdate
import com.example.savepass.domain.repository.AppUpdateRepository
import java.io.File
import javax.inject.Inject

class CheckForUpdatesUseCase @Inject constructor(
    private val repository: AppUpdateRepository,
) {
    /** Non-null [AppUpdate] when a strictly newer release exists. */
    suspend operator fun invoke(): Result<AppUpdate?> = repository.checkForUpdates()
}

class DownloadUpdateUseCase @Inject constructor(
    private val repository: AppUpdateRepository,
) {
    /** Downloads the APK; progress is reported in percent (0..100). */
    suspend operator fun invoke(update: AppUpdate, onProgress: (Int) -> Unit): Result<File> =
        repository.downloadApk(update, onProgress)
}
