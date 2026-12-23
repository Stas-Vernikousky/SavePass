package com.example.savepass

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.savepass.core.crypto.CryptoState
import com.example.savepass.core.crypto.VaultCrypto
import com.example.savepass.data.settings.SettingsRepository
import com.example.savepass.data.settings.ThemeMode
import com.example.savepass.ui.navigation.SavePassNavHost
import com.example.savepass.ui.onboarding.OnboardingScreen
import com.example.savepass.ui.theme.SavePassTheme
import com.example.savepass.ui.unlock.UnlockScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Single activity of the app.
 *
 * Security measures applied here:
 *  - FLAG_SECURE blocks screenshots and blurs the app card in the recents
 *    screen (spec: «скрыть из recents с размытием»);
 *  - on API 34+ the recents screenshot is additionally disabled explicitly;
 *  - when the app returns to the foreground after more than 60 seconds in
 *    background, the session is locked and the unlock screen is shown.
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject lateinit var vaultCrypto: VaultCrypto
    @Inject lateinit var settingsRepository: SettingsRepository

    private var pausedAtMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySecurityFlags()
        enableEdgeToEdge()
        setContent { SavePassRoot() }
    }

    private fun applySecurityFlags() {
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )
        if (Build.VERSION.SDK_INT >= 34) {
            setRecentsScreenshotEnabled(false)
        }
    }

    @Composable
    private fun SavePassRoot() {
        val cryptoState by vaultCrypto.state.collectAsStateWithLifecycle()
        val themeMode by remember(settingsRepository) {
            settingsRepository.settings.map { it.themeMode }
        }.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)

        SavePassTheme(themeMode = themeMode) {
            when (cryptoState) {
                CryptoState.Initializing -> Unit // brief blank frame while deciding
                CryptoState.NeedsSetup -> OnboardingScreen()
                CryptoState.Locked -> UnlockScreen()
                CryptoState.Unlocked -> SavePassNavHost()
            }
        }
    }

    override fun onPause() {
        pausedAtMs = System.currentTimeMillis()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (pausedAtMs > 0 && System.currentTimeMillis() - pausedAtMs > LOCK_TIMEOUT_MS) {
            lifecycleScope.launch { vaultCrypto.lock() }
        }
        pausedAtMs = 0
    }

    private companion object {
        const val LOCK_TIMEOUT_MS = 60_000L
    }
}
