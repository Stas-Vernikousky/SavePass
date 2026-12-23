package com.example.savepass.autofill

import android.app.assist.AssistStructure
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId

/** Fields of the client app that SavePass can fill. */
data class AutofillTargets(
    val usernameId: AutofillId?,
    val passwordId: AutofillId?,
    val webDomain: String?,
    val appPackage: String,
)

/**
 * Walks the AssistStructure of the focused app and finds the first username
 * and password fields by (in order of confidence):
 *
 *  1. autofillHints (AUTOFILL_HINT_USERNAME / PASSWORD / EMAIL_ADDRESS);
 *  2. inputType variations (password / email);
 *  3. resource id name heuristics (…password, …user, …email, …login).
 *
 * Also captures the web domain (WebView-based forms) for URL matching.
 */
object AutofillStructureParser {

    fun parse(structure: AssistStructure): AutofillTargets {
        var usernameId: AutofillId? = null
        var passwordId: AutofillId? = null
        var webDomain: String? = null

        fun walk(node: AssistStructure.ViewNode) {
            node.webDomain?.let { if (webDomain == null) webDomain = it.toString() }
            val id = node.autofillId ?: return
            val hints = node.autofillHints
            val idEntry = node.idEntry?.lowercase()

            val isPassword = hints?.contains(View.AUTOFILL_HINT_PASSWORD) == true ||
                idEntry?.contains("password") == true ||
                (node.inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                (node.inputType and InputType.TYPE_NUMBER_VARIATION_PASSWORD) == InputType.TYPE_NUMBER_VARIATION_PASSWORD

            val isUsername = !isPassword && (
                hints?.contains(View.AUTOFILL_HINT_USERNAME) == true ||
                    hints?.contains(View.AUTOFILL_HINT_EMAIL_ADDRESS) == true ||
                    (node.inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                    (node.inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                    idEntry?.let { it.contains("user") || it.contains("email") || it.contains("login") } == true
                )

            if (isPassword && passwordId == null) passwordId = id
            if (isUsername && usernameId == null) usernameId = id

            for (index in 0 until node.childCount) {
                walk(node.getChildAt(index))
            }
        }

        for (index in 0 until structure.windowNodeCount) {
            walk(structure.getWindowNodeAt(index).rootViewNode)
        }
        return AutofillTargets(
            usernameId = usernameId,
            passwordId = passwordId,
            webDomain = webDomain,
            appPackage = structure.activityComponent?.packageName.orEmpty(),
        )
    }
}
