package com.example.savepass.data.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.savepass.core.sync.SyncScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * WorkManager-based sync trigger.
 *
 *  - [scheduleDebounced]: called after every local change; the unique work is
 *    REPLACEd, so bursts of edits collapse into a single run 30 s later.
 *  - [scheduleNow]: manual "Синхронизировать" — replaces any pending debounced
 *    work with an immediate run.
 */
@Singleton
class WorkManagerSyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : SyncScheduler {

    override fun scheduleDebounced() = enqueue(VaultSyncWorker.DEBOUNCE_SECONDS)

    override fun scheduleNow() = enqueue(0L)

    private fun enqueue(initialDelaySeconds: Long) {
        val request = OneTimeWorkRequestBuilder<VaultSyncWorker>()
            .setInitialDelay(initialDelaySeconds, TimeUnit.SECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            // Exponential backoff for transient Drive/network failures.
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            VaultSyncWorker.UNIQUE_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
