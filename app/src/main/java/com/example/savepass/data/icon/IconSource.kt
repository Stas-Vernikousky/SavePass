package com.example.savepass.data.icon

import java.io.File

/** Favicon lookup port — the repository and the editor talk to this. */
interface IconSource {

    /**
     * Tries to download and store an icon for the entry. Returns the local
     * file or null when nothing was found / the network failed.
     */
    suspend fun fetchAndStore(
        entryId: String,
        title: String,
        url: String?,
        allowFallback: Boolean = false,
    ): File?

    /** Removes the stored icon file (called after an explicit reset). */
    fun deleteIcon(entryId: String)
}
