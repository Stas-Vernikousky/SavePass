package com.example.savepass.core.crypto

import com.example.savepass.data.settings.KeyMaterial
import com.example.savepass.data.settings.SettingsRepository
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lifecycle of the vault session. */
sealed interface CryptoState {
    data object Initializing : CryptoState
    data object NeedsSetup : CryptoState
    data object Locked : CryptoState
    data object Unlocked : CryptoState
}

/** Thrown when the master password does not unwrap the data key (GCM tag mismatch). */
class WrongPasswordException : Exception("Master password is incorrect")

/**
 * Central crypto session of the app.
 *
 * Key hierarchy (see README for the full data-flow diagram):
 *
 *   Android Keystore (hardware)  ── EncryptedFile ─▶ DEK   (biometric unlock path)
 *   master password ──PBKDF2 310k──▶ KEK ──AES-GCM wrap──▶ DEK (password unlock path)
 *   DEK ──AES-256-GCM──▶ every sensitive field (login/password/url/notes)
 *
 * The DEK and the password-derived KEK live only in RAM while the session is
 * unlocked and are wiped on [lock].
 */
@Singleton
class VaultCrypto @Inject constructor(
    private val settings: SettingsRepository,
    private val keyManager: VaultKeyManager,
) : FieldCodec {

    private val mutex = Mutex()
    private val _state = MutableStateFlow<CryptoState>(CryptoState.Initializing)
    val state: StateFlow<CryptoState> = _state.asStateFlow()

    @Volatile
    private var dataKey: SecretKey? = null

    /** KEK from the last password unlock; enables merging clouds backups made with the same password. */
    @Volatile
    private var passwordKek: ByteArray? = null

    override val isUnlocked: Boolean get() = _state.value == CryptoState.Unlocked

    /** Must be called once at app start to decide between setup / unlock screens. */
    suspend fun initialize() = mutex.withLock {
        _state.value = if (settings.isSetupCompleted()) CryptoState.Locked else CryptoState.NeedsSetup
        Unit
    }

    /** First run: create the DEK, wrap it with the password-derived KEK, persist everything. */
    suspend fun setup(masterPassword: CharArray): Result<Unit> = mutex.withLock {
        if (masterPassword.size < MIN_PASSWORD_LENGTH) {
            Result.failure(IllegalArgumentException("Master password must be at least $MIN_PASSWORD_LENGTH characters"))
        } else {
            runCatching {
                val salt = KeyDerivation.generateSalt()
                val kek = KeyDerivation.derive(masterPassword, salt, KeyDerivation.DEFAULT_ITERATIONS)
                val dekBytes = ByteArray(DEK_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }
                val wrapped = wrap(kek, dekBytes)
                keyManager.storeDek(dekBytes)
                settings.saveKeyMaterial(KeyMaterial(salt, KeyDerivation.DEFAULT_ITERATIONS, wrapped))
                settings.setSetupCompleted(true)
                dataKey = SecretKeySpec(dekBytes, "AES")
                passwordKek = kek
                _state.value = CryptoState.Unlocked
            }
        }
    }

    /** Unlocks by re-deriving the KEK and unwrapping the DEK (GCM tag == proof of correct password). */
    suspend fun unlockWithPassword(password: CharArray): Result<Unit> = mutex.withLock {
        runCatching {
            val material = settings.keyMaterial()
                ?: error("Vault is not initialized")
            val kek = KeyDerivation.derive(password, material.salt, material.iterations)
            val dekBytes = unwrap(kek, material.wrappedKeyByPassword)
                ?: throw WrongPasswordException()
            // (Re)materialize the Keystore-protected copy so biometric unlock works
            // next time (e.g. right after a cloud restore).
            if (keyManager.loadDek() == null) keyManager.storeDek(dekBytes)
            dataKey = SecretKeySpec(dekBytes, "AES")
            passwordKek = kek
            _state.value = CryptoState.Unlocked
        }
    }

    /**
     * Unlocks after a successful BiometricPrompt by loading the Keystore-protected
     * DEK copy. Returns false when that copy is unavailable (then the UI must
     * fall back to the master password).
     */
    suspend fun unlockAfterBiometric(): Boolean = mutex.withLock {
        if (_state.value != CryptoState.Locked) return@withLock false
        val dek = keyManager.loadDek()
        if (dek == null) {
            false
        } else {
            dataKey = dek
            passwordKek = null
            _state.value = CryptoState.Unlocked
            true
        }
    }

    /** Re-wraps the SAME data key with a new password (no re-encryption of records needed). */
    suspend fun changeMasterPassword(newPassword: CharArray): Result<Unit> = mutex.withLock {
        when {
            _state.value != CryptoState.Unlocked ->
                Result.failure(IllegalStateException("Vault is locked"))
            newPassword.size < MIN_PASSWORD_LENGTH ->
                Result.failure(IllegalArgumentException("Master password must be at least $MIN_PASSWORD_LENGTH characters"))
            else -> runCatching {
                val salt = KeyDerivation.generateSalt()
                val kek = KeyDerivation.derive(newPassword, salt, KeyDerivation.DEFAULT_ITERATIONS)
                val wrapped = wrap(kek, dataKey!!.encoded)
                settings.saveKeyMaterial(KeyMaterial(salt, KeyDerivation.DEFAULT_ITERATIONS, wrapped))
                passwordKek = kek
            }
        }
    }

    /** Wipes all key material from memory. */
    fun lock() = synchronized(this) {
        if (_state.value == CryptoState.Unlocked) {
            dataKey = null
            passwordKek?.fill(0)
            passwordKek = null
            _state.value = CryptoState.Locked
        }
    }

    /** Raw DEK of the current session (null when locked); used by the merge path. */
    suspend fun currentDataKey(): SecretKey? = mutex.withLock { dataKey }

    override fun encryptField(plain: String?): String? {
        val key = dataKey ?: return null
        return FieldCipher.encrypt(key, plain)
    }

    override fun decryptField(stored: String?): String? {
        val key = dataKey ?: return null
        return FieldCipher.decrypt(key, stored)
    }

    /**
     * Tries to unwrap the DEK of a cloud backup using the in-memory password KEK.
     * Succeeds only when the backup was created with the same master password —
     * this is what enables a true cross-device merge.
     */
    suspend fun tryUnwrapRemoteKey(remote: KeyMaterial): SecretKey? = mutex.withLock {
        val kek = passwordKek ?: return@withLock null
        unwrap(kek, remote.wrappedKeyByPassword)?.let { SecretKeySpec(it, "AES") }
    }

    /** Adopts a DEK obtained from a cloud restore into the current session. */
    suspend fun adoptKey(key: SecretKey) = mutex.withLock {
        dataKey = key
        passwordKek = null
        _state.value = CryptoState.Unlocked
    }

    companion object {
        const val MIN_PASSWORD_LENGTH = 8
        const val DEK_LENGTH_BYTES = 32

        private const val IV_LENGTH_BYTES = 12
        private const val TAG_LENGTH_BITS = 128

        /** AES-256-GCM wrap: output = IV[12] || ciphertext||tag. */
        fun wrap(kek: ByteArray, secret: ByteArray): ByteArray {
            val iv = ByteArray(IV_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(kek, "AES"), GCMParameterSpec(TAG_LENGTH_BITS, iv))
            val ciphertext = cipher.doFinal(secret)
            return iv + ciphertext
        }

        /** Returns null when the KEK is wrong or the blob was tampered with. */
        fun unwrap(kek: ByteArray, blob: ByteArray): ByteArray? = try {
            val iv = blob.copyOfRange(0, IV_LENGTH_BYTES)
            val ciphertext = blob.copyOfRange(IV_LENGTH_BYTES, blob.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(kek, "AES"), GCMParameterSpec(TAG_LENGTH_BITS, iv))
            cipher.doFinal(ciphertext)
        } catch (_: Exception) {
            null
        }
    }
}
