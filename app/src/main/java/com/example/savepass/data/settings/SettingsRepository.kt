package com.example.savepass.data.settings

import kotlinx.coroutines.flow.Flow

/** Theme preference. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Cryptographic material of the vault, persisted in DataStore:
 *  - [salt] / [iterations] — PBKDF2 parameters;
 *  - [wrappedKeyByPassword] — the DEK wrapped with AES-GCM under the KEK
 *    derived from the master password.
 *
 * These three values are ALSO included into every vault.dat cloud backup so the
 * vault can be restored on a new device with nothing but the master password.
 */
data class KeyMaterial(
    val salt: ByteArray,
    val iterations: Int,
    val wrappedKeyByPassword: ByteArray,
) {
    override fun equals(other: Any?): Boolean = other is KeyMaterial &&
        salt.contentEquals(other.salt) &&
        iterations == other.iterations &&
        wrappedKeyByPassword.contentEquals(other.wrappedKeyByPassword)

    override fun hashCode(): Int = 31 * salt.contentHashCode() + iterations
}

data class AppSettings(
    val autoSyncEnabled: Boolean,
    val themeMode: ThemeMode,
    val clipboardTimeoutSeconds: Int,
    val googleAccountEmail: String?,
    val lastSyncAt: Long,
    val syncNeedsAuth: Boolean,
)

interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun isSetupCompleted(): Boolean
    suspend fun setSetupCompleted(value: Boolean)

    suspend fun keyMaterial(): KeyMaterial?
    suspend fun saveKeyMaterial(material: KeyMaterial)
    suspend fun clearKeyMaterial()

    suspend fun setAutoSyncEnabled(value: Boolean)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setGoogleAccountEmail(email: String?)
    suspend fun setLastSyncAt(timestamp: Long)
    suspend fun setSyncNeedsAuth(value: Boolean)

    /** Stable random identifier of this installation (stored in backups for diagnostics). */
    suspend fun deviceId(): String
}
