package com.example.savepass.data.csv

import com.example.savepass.domain.model.EntryCategory

/** One credential row extracted from an imported CSV. */
data class ImportedCredential(
    val title: String,
    val url: String?,
    val username: String?,
    val password: String?,
    val notes: String?,
    val category: EntryCategory,
)

/** Result of parsing a CSV file: usable rows plus malformed/empty count. */
data class CsvParseResult(
    val credentials: List<ImportedCredential>,
    val skippedRows: Int,
)

/**
 * Pure CSV import parser — no Android dependencies, fully unit-testable.
 *
 * Handles the export formats of Google Password Manager / Chrome
 * (`name,url,username,password[,notes,…]`), Bitwarden
 * (`folder,favorite,type,name,notes,fields,login_uri,login_username,
 * login_password,login_totp`), 1Password and generic managers:
 * columns are detected from the header row (English and Russian names),
 * with a positional fallback to the Google order. RFC 4180 quoting is
 * supported — commas, double quotes («""») and line breaks inside fields.
 */
object CsvImportParser {

    fun parse(content: String): CsvParseResult {
        val records = splitRecords(content)
        if (records.isEmpty()) return CsvParseResult(emptyList(), 0)

        val first = records.first()
        val columnMap = headerColumnMap(first)
        val dataRecords = if (columnMap != null) records.drop(1) else records
        val map: (List<String>) -> ImportedCredential? =
            columnMap?.let { mapping -> { row -> rowToCredential(row, mapping) } }
                ?: { row -> positionalToCredential(row) }

        var skipped = 0
        val credentials = ArrayList<ImportedCredential>(dataRecords.size)
        for (row in dataRecords) {
            map(row)?.let { credentials.add(it) } ?: run { skipped++ }
        }
        return CsvParseResult(credentials, skipped)
    }

    // ---------- header mapping ----------

    private fun headerColumnMap(record: List<String>): Map<Column, Int>? {
        val normalized = record.map { it.trim().trim('"').lowercase() }
        val result = HashMap<Column, Int>()
        normalized.forEachIndexed { index, header ->
            when (header) {
                in TITLE_HEADERS -> result.putIfAbsent(Column.TITLE, index)
                in URL_HEADERS -> result.putIfAbsent(Column.URL, index)
                in USERNAME_HEADERS -> result.putIfAbsent(Column.USERNAME, index)
                in PASSWORD_HEADERS -> result.putIfAbsent(Column.PASSWORD, index)
                in NOTES_HEADERS -> result.putIfAbsent(Column.NOTES, index)
            }
        }
        // A header row must identify at least a title and a password column.
        return if (result.containsKey(Column.TITLE) && result.containsKey(Column.PASSWORD)) result else null
    }

    private val TITLE_HEADERS = setOf("name", "title", "название", "сервис", "item")
    private val URL_HEADERS = setOf("url", "login_uri", "uri", "website", "web site", "сайт")
    private val USERNAME_HEADERS = setOf(
        "username", "login_username", "login", "user", "user name", "email", "e-mail", "логин", "почта",
    )
    private val PASSWORD_HEADERS = setOf("password", "login_password", "пароль")
    private val NOTES_HEADERS = setOf("notes", "note", "extra", "comment", "заметки", "заметка")

    private enum class Column { TITLE, URL, USERNAME, PASSWORD, NOTES }

    private fun rowToCredential(row: List<String>, map: Map<Column, Int>): ImportedCredential? {
        fun value(column: Column): String? =
            map[column]?.let { row.getOrNull(it) }?.trim()?.takeIf { it.isNotEmpty() }
        return credentialOrNull(
            title = value(Column.TITLE),
            url = value(Column.URL),
            username = value(Column.USERNAME),
            password = value(Column.PASSWORD),
            notes = value(Column.NOTES),
        )
    }

    /** Google Password Manager order: name,url,username,password[,notes]. */
    private fun positionalToCredential(row: List<String>): ImportedCredential? {
        if (row.size < 3) return null
        fun value(index: Int): String? = row.getOrNull(index)?.trim()?.takeIf { it.isNotEmpty() }
        return credentialOrNull(
            title = value(0),
            url = value(1),
            username = value(2),
            password = value(3),
            notes = value(4),
        )
    }

    /** Rows without a title are unusable — nothing to identify the record by. */
    private fun credentialOrNull(
        title: String?,
        url: String?,
        username: String?,
        password: String?,
        notes: String?,
    ): ImportedCredential? {
        if (title.isNullOrBlank() && (username.isNullOrBlank() || password.isNullOrBlank())) {
            return null
        }
        val resolvedTitle = title?.takeIf { it.isNotBlank() }
            ?: username?.takeIf { it.contains('@') }
            ?: return null
        return ImportedCredential(
            title = resolvedTitle.trim(),
            url = url?.takeIf { it.isNotBlank() },
            username = username?.takeIf { it.isNotBlank() },
            password = password?.takeIf { it.isNotBlank() },
            notes = notes?.takeIf { it.isNotBlank() },
            category = guessCategory(resolvedTitle, url),
        )
    }

    // ---------- RFC 4180 records ----------

    /** Splits the raw content into records, honoring quoted fields. */
    internal fun splitRecords(content: String): List<List<String>> {
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        if (normalized.isBlank()) return emptyList()

        val records = ArrayList<List<String>>()
        val field = StringBuilder()
        val record = ArrayList<String>()
        var inQuotes = false
        var index = 0

        fun endField() {
            record.add(field.toString())
            field.setLength(0)
        }

        fun endRecord() {
            endField()
            if (record.any { it.isNotBlank() }) {
                records.add(record.toList())
            }
            record.clear()
        }

        while (index < normalized.length) {
            val ch = normalized[index]
            when {
                inQuotes -> when {
                    ch == '"' -> {
                        if (index + 1 < normalized.length && normalized[index + 1] == '"') {
                            field.append('"')
                            index++
                        } else {
                            inQuotes = false
                        }
                    }

                    else -> field.append(ch)
                }

                ch == '"' -> inQuotes = true
                ch == ',' -> endField()
                ch == '\n' -> endRecord()
                else -> field.append(ch)
            }
            index++
        }
        if (field.isNotEmpty() || record.isNotEmpty()) endRecord()
        return records
    }

    // ---------- category heuristics ----------

    /**
     * Best-effort category from the service title / URL host, so imported
     * entries are immediately usable with the filter chips.
     */
    internal fun guessCategory(title: String, url: String?): EntryCategory {
        val host = urlHost(url)
        val haystack = buildString {
            append(title.lowercase())
            host?.let { append(' ').append(it) }
        }
        CATEGORY_KEYWORDS.forEach { (category, words) ->
            if (words.any { haystack.contains(it) }) return category
        }
        return EntryCategory.OTHER
    }

    private fun urlHost(url: String?): String? {
        val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val withScheme = if (raw.startsWith("http")) raw else "https://$raw"
        return runCatching { java.net.URI(withScheme).host?.lowercase() }.getOrNull()
    }

    private val CATEGORY_KEYWORDS = listOf(
        EntryCategory.EMAIL to listOf(
            "gmail", "mail.ru", "yandex", "outlook", "hotmail", " почта", "mail.",
        ),
        EntryCategory.SOCIAL to listOf(
            "vk.com", "vkontakte", "ok.ru", "instagram", "facebook", "twitter", " x.com",
            "tiktok", "telegram", "discord", "reddit", "linkedin",
        ),
        EntryCategory.FINANCE to listOf(
            "bank", "sber", "tinkoff", "tbank", "alfa", "банк", "belinvest", "priorbank",
            "белинвест", "приор", "paypal", "stripe", "bepaid", "erip",
        ),
        EntryCategory.SHOPPING to listOf(
            "ozon", "wildberries", "aliexpress", "amazon", "ebay", "onliner", "21vek", "5element",
        ),
        EntryCategory.DEVELOPMENT to listOf(
            "github", "gitlab", "bitbucket", "stackoverflow", "docker", "npm", "jetbrains",
        ),
        EntryCategory.WORK to listOf("work", "corporate", "jobs.tut", "rabota", "работа"),
        EntryCategory.ENTERTAINMENT to listOf(
            "netflix", "spotify", "youtube", "twitch", "kinopoisk", "ivi", "okko", "steam",
            "epicgames", "playstation", "xbox",
        ),
    )
}
