package com.example.savepass.data.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.savepass.data.sync.SyncEngine
import com.example.savepass.data.sync.SyncOutcome
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Background Drive sync. Runs through WorkManager, so it survives process
 * death and honours network constraints + exponential backoff.
 */
@HiltWorker
class VaultSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val syncEngine: SyncEngine,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = when (val outcome = syncEngine.push(auto = true)) {
        is SyncOutcome.Success,
        SyncOutcome.NoAccount,
        SyncOutcome.Disabled,
        -> Result.success()

        // Offline / transient — retry later with exponential backoff.
        is SyncOutcome.Retryable -> Result.retry()

        is SyncOutcome.Fatal -> Result.failure()
    }

    companion object {
        const val UNIQUE_NAME = "savepass_vault_sync"
        const val DEBOUNCE_SECONDS = 30L
    }
}
