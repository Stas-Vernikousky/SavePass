package com.example.savepass.core.crypto

import android.content.Context
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persistent home of the random 256-bit data encryption key (DEK).
 *
 * The DEK is stored ONLY inside a Jetpack Security [EncryptedFile] (Tink,
 * AES-256-GCM with HKDF), whose master key is generated inside Android Keystore
 * and never leaves secure hardware. Consequences:
 *  - the DEK at rest is protected by the hardware-backed Keystore key;
 *  - even a root-level read of app files does not reveal the DEK;
 *  - the file is excluded from platform backups (see backup_rules.xml).
 *
 * A second copy of the DEK — wrapped with the PBKDF2 key derived from the master
 * password — lives in DataStore ([KeyMaterial]) and is what makes restoring a
 * vault.dat backup on a new device possible.
 */
@Singleton
class VaultKeyManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val dekFile: File get() = File(context.filesDir, DEK_FILE_NAME)

    private fun encryptedFile(): EncryptedFile {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedFile.Builder(
            context,
            dekFile,
            masterKey,
            EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB,
        ).build()
    }

    /** Persists the DEK in Keystore-protected storage (overwrites any previous value). */
    fun storeDek(dek: ByteArray) {
        dekFile.delete()
        // security-crypto 1.1.0: the builder already owns the target file.
        encryptedFile().openFileOutput().use { output ->
            output.write(dek)
        }
    }

    /** Loads the DEK, or null when it was never stored / cannot be decrypted. */
    fun loadDek(): SecretKey? {
        if (!dekFile.exists()) return null
        return try {
            encryptedFile().openFileInput().use { input ->
                val bytes = input.readBytes()
                if (bytes.size != DEK_LENGTH_BYTES) null else SecretKeySpec(bytes, "AES")
            }
        } catch (_: Exception) {
            null
        }
    }

    fun removeDek() {
        dekFile.delete()
    }

    companion object {
        private const val DEK_FILE_NAME = "vault_dek.bin"
        const val DEK_LENGTH_BYTES = 32
    }
}
