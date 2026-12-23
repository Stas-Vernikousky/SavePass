package com.example.savepass.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.savepass.core.crypto.KeyDerivation
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Base64
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.savePassDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "savepass_settings",
)

/**
 * Preferences DataStore-backed settings. Note: DataStore files are encrypted at
 * the platform level only by sandboxing; no secrets are stored here except the
 * PBKDF2-wrapped DEK (useless without the master password) — see [KeyMaterial].
 */
@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = context.savePassDataStore.data.map { prefs ->
        AppSettings(
            autoSyncEnabled = prefs[KEY_AUTO_SYNC] ?: true,
            themeMode = prefs[KEY_THEME]?.let { mode ->
                runCatching { ThemeMode.valueOf(mode) }.getOrNull()
            } ?: ThemeMode.SYSTEM,
            clipboardTimeoutSeconds = prefs[KEY_CLIPBOARD_TIMEOUT] ?: DEFAULT_CLIPBOARD_TIMEOUT_SECONDS,
            googleAccountEmail = prefs[KEY_GOOGLE_EMAIL],
            lastSyncAt = prefs[KEY_LAST_SYNC] ?: 0L,
            syncNeedsAuth = prefs[KEY_SYNC_NEEDS_AUTH] ?: false,
        )
    }

    override suspend fun isSetupCompleted(): Boolean =
        context.savePassDataStore.data.first()[KEY_SETUP_COMPLETED] ?: false

    override suspend fun setSetupCompleted(value: Boolean) {
        context.savePassDataStore.edit { it[KEY_SETUP_COMPLETED] = value }
    }

    override suspend fun keyMaterial(): KeyMaterial? {
        val prefs = context.savePassDataStore.data.first()
        val salt = prefs[KEY_SALT] ?: return null
        val wrapped = prefs[KEY_WRAPPED_KEY] ?: return null
        return KeyMaterial(
            salt = Base64.getDecoder().decode(salt),
            iterations = prefs[KEY_ITERATIONS] ?: KeyDerivation.DEFAULT_ITERATIONS,
            wrappedKeyByPassword = Base64.getDecoder().decode(wrapped),
        )
    }

    override suspend fun saveKeyMaterial(material: KeyMaterial) {
        context.savePassDataStore.edit { prefs ->
            prefs[KEY_SALT] = Base64.getEncoder().encodeToString(material.salt)
            prefs[KEY_ITERATIONS] = material.iterations
            prefs[KEY_WRAPPED_KEY] = Base64.getEncoder().encodeToString(material.wrappedKeyByPassword)
        }
    }

    override suspend fun clearKeyMaterial() {
        context.savePassDataStore.edit { prefs ->
            prefs.remove(KEY_SALT)
            prefs.remove(KEY_ITERATIONS)
            prefs.remove(KEY_WRAPPED_KEY)
        }
    }

    override suspend fun setAutoSyncEnabled(value: Boolean) {
        context.savePassDataStore.edit { it[KEY_AUTO_SYNC] = value }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.savePassDataStore.edit { it[KEY_THEME] = mode.name }
    }

    override suspend fun setGoogleAccountEmail(email: String?) {
        context.savePassDataStore.edit { prefs ->
            if (email == null) prefs.remove(KEY_GOOGLE_EMAIL) else prefs[KEY_GOOGLE_EMAIL] = email
        }
    }

    override suspend fun setLastSyncAt(timestamp: Long) {
        context.savePassDataStore.edit { it[KEY_LAST_SYNC] = timestamp }
    }

    override suspend fun setSyncNeedsAuth(value: Boolean) {
        context.savePassDataStore.edit { it[KEY_SYNC_NEEDS_AUTH] = value }
    }

    override suspend fun deviceId(): String {
        val prefs = context.savePassDataStore.data.first()
        return prefs[KEY_DEVICE_ID]
            ?: UUID.randomUUID().toString().also { id ->
                context.savePassDataStore.edit { it[KEY_DEVICE_ID] = id }
            }
    }

    companion object {
        const val DEFAULT_CLIPBOARD_TIMEOUT_SECONDS = 60

        private val KEY_SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        private val KEY_SALT = stringPreferencesKey("key_salt")
        private val KEY_ITERATIONS = intPreferencesKey("key_iterations")
        private val KEY_WRAPPED_KEY = stringPreferencesKey("key_wrapped_by_password")
        private val KEY_AUTO_SYNC = booleanPreferencesKey("auto_sync_enabled")
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_CLIPBOARD_TIMEOUT = intPreferencesKey("clipboard_timeout_seconds")
        private val KEY_GOOGLE_EMAIL = stringPreferencesKey("google_account_email")
        private val KEY_LAST_SYNC = longPreferencesKey("last_sync_at")
        private val KEY_SYNC_NEEDS_AUTH = booleanPreferencesKey("sync_needs_auth")
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
    }
}
