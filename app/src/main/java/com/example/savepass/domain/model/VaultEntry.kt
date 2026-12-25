package com.example.savepass.domain.model

/**
 * A single vault record in the domain layer — sensitive fields are PLAINTEXT
 * here. Encryption to / from storage happens at the data-layer boundary.
 */
data class VaultEntry(
    val id: String,
    val title: String,
    val login: String? = null,
    val password: String? = null,
    val url: String? = null,
    val notes: String? = null,
    val category: EntryCategory = EntryCategory.OTHER,
    val tags: List<String> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    /** Local favicon file — device-only, see [com.example.savepass.data.icon.IconFetcher]. */
    val iconPath: String? = null,
) {
    val isActive: Boolean get() = deletedAt == null
}

/** Built-in categories shown in the editor and as filter chips. */
enum class EntryCategory { OTHER, EMAIL, SOCIAL, FINANCE, WORK, SHOPPING, ENTERTAINMENT, DEVELOPMENT }

enum class SortOrder { BY_TITLE, BY_UPDATED_AT }
