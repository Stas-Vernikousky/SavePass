package com.example.savepass.core.sync

/**
 * Port to the background-sync trigger. The repository fires it after every
 * change; the production implementation schedules WorkManager jobs.
 */
interface SyncScheduler {

    /** Debounced auto-sync after each change (30 s). */
    fun scheduleDebounced()

    /** Immediate manual sync. */
    fun scheduleNow()
}
