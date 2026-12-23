package com.example.savepass.domain.usecase

import com.example.savepass.data.sync.RemoteCheck
import com.example.savepass.data.sync.SyncEngine
import com.example.savepass.data.sync.SyncOutcome
import javax.inject.Inject

/**
 * Use-cases around Drive synchronization. The business rules of merging live
 * in the pure [com.example.savepass.data.sync.VaultMerger]; these classes are
 * the application-layer boundary over the sync engine.
 */
class SyncNowUseCase @Inject constructor(
    private val engine: SyncEngine,
) {
    suspend operator fun invoke(): SyncOutcome = engine.push(auto = false)
}

class CheckRemoteUseCase @Inject constructor(
    private val engine: SyncEngine,
) {
    suspend operator fun invoke(): RemoteCheck = engine.checkRemote()
}

class RestoreFromCloudUseCase @Inject constructor(
    private val engine: SyncEngine,
) {
    suspend operator fun invoke(): SyncOutcome = engine.restoreFromRemote()
}

class MergeWithCloudUseCase @Inject constructor(
    private val engine: SyncEngine,
) {
    suspend operator fun invoke(): SyncOutcome = engine.mergeWithRemote()
}
