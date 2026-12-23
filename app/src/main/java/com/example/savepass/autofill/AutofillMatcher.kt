package com.example.savepass.autofill

import com.example.savepass.domain.model.VaultEntry
import java.net.URI

/**
 * Matches saved records to the app/website being filled.
 * Records without a URL are generic candidates for any form.
 */
object AutofillMatcher {

    fun matches(entry: VaultEntry, webDomain: String?, appPackage: String): Boolean {
        val rawUrl = entry.url ?: return true
        val host = runCatching { URI(rawUrl).host?.lowercase() }.getOrNull() ?: return true
        val domain = webDomain?.lowercase()
        if (domain != null) {
            return host == domain || host.endsWith(".$domain") || domain.endsWith(".$host")
        }
        val pkg = appPackage.lowercase()
        if (pkg.isEmpty()) return true
        return host.contains(pkg.substringBefore(".")) || pkg.contains(host.substringBefore("."))
    }
}
