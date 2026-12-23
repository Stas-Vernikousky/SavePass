package com.example.savepass

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.example.savepass.core.crypto.VaultCrypto
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class SavePassApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var vaultCrypto: VaultCrypto
    @Inject lateinit var applicationScope: CoroutineScope

    // Hilt-aware WorkManager configuration (default initializer removed in the manifest).
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        // Decide between onboarding and unlock as early as possible.
        applicationScope.launch { vaultCrypto.initialize() }
    }
}
