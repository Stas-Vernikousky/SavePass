package com.example.savepass.data.backup

import com.example.savepass.data.local.EntryEntity
import com.example.savepass.data.settings.KeyMaterial
import com.google.gson.Gson
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Encodes / decodes the Drive backup file.
 *
 *   wire format: JSON(BackupPayload) -> GZIP
 *   file name:   vault_<yyyyMMdd_HHmmss>.dat  (UTC timestamp version marker)
 *
 * GZIP is the "additional packaging" required by the spec on top of the
 * already-encrypted payload.
 */
@Singleton
class BackupCodec @Inject constructor(
    private val gson: Gson,
) {

    fun buildPayload(
        entries: List<EntryEntity>,
        exportedAt: Long,
        deviceId: String,
        keyMaterial: KeyMaterial?,
    ): BackupPayload = BackupPayload(
        formatVersion = FORMAT_VERSION,
        exportedAt = exportedAt,
        deviceId = deviceId,
        keyMaterial = keyMaterial?.toDto(),
        entries = entries.map { it.toDto() },
    )

    fun fileNameFor(timestamp: Long): String =
        "vault_" + FILE_NAME_PATTERN.format(Instant.ofEpochMilli(timestamp).atZone(ZoneOffset.UTC)) + ".dat"

    fun encode(payload: BackupPayload): ByteArray {
        val json = gson.toJson(payload).toByteArray(Charsets.UTF_8)
        val buffer = ByteArrayOutputStream(json.size / 2 + 64)
        GZIPOutputStream(buffer).use { it.write(json) }
        return buffer.toByteArray()
    }

    /** Throws on corrupt input / wrong format version. */
    fun decode(bytes: ByteArray): BackupPayload {
        val json = GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
        val payload = gson.fromJson(String(json, Charsets.UTF_8), BackupPayload::class.java)
        require(payload.formatVersion == FORMAT_VERSION) { "Unsupported backup format version" }
        return payload
    }

    /**
     * SHA-256 fingerprint of the key material. Two backups with equal
     * fingerprints were created with the same master password, which makes a
     * true cross-device merge possible.
     */
    fun fingerprint(material: KeyMaterial): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(material.salt)
        digest.update(material.iterations.toString().toByteArray(Charsets.US_ASCII))
        digest.update(material.wrappedKeyByPassword)
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun sameKeyMaterial(a: KeyMaterial, b: KeyMaterial): Boolean = fingerprint(a) == fingerprint(b)

    companion object {
        const val FORMAT_VERSION = 1

        private val FILE_NAME_PATTERN: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}
