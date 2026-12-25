package com.example.savepass.data.icon

import java.net.URI

/**
 * Pure heuristics for turning an entry title/URL into a favicon domain.
 * Kept free of Android dependencies so it is trivially unit-testable.
 */
object IconDomain {

    /**
     * URL host when present ("https://github.com/x" -> "github.com",
     * "github.com" -> "github.com"), otherwise a name-based guess
     * ("GitHub" -> "github.com"). Returns null when nothing can be guessed,
     * e.g. a Cyrillic-only title without a URL.
     */
    fun guessDomain(title: String, url: String?): String? {
        url?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
            val withScheme =
                if (raw.startsWith("http://") || raw.startsWith("https://")) {
                    raw
                } else {
                    "https://$raw"
                }
            runCatching { URI(withScheme).host }
                .getOrNull()
                ?.lowercase()
                ?.takeIf { it.contains('.') }
                ?.let { return it }
        }
        val name = title.lowercase().replace(NON_LATIN, "")
        return name.takeIf { it.length >= 3 }?.let { "$it.com" }
    }

    private val NON_LATIN = Regex("[^a-z0-9]")
}
