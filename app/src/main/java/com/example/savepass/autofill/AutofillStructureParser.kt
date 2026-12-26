package com.example.savepass.autofill

import android.app.assist.AssistStructure
import android.util.Log
import android.view.autofill.AutofillId

/** Fields of the client app that SavePass can fill. */
data class AutofillTargets(
    val usernameId: AutofillId?,
    val passwordId: AutofillId?,
    val webDomain: String?,
    val appPackage: String,
)

/**
 * Walks the AssistStructure of the focused app and finds the username and
 * password fields. The generic heuristics (autofillHints -> inputType ->
 * idEntry -> visible hint text) serve all apps; Malanka (by.malankabn.app)
 * gets a dedicated strategy because its login form is phone-based.
 */
object AutofillStructureParser {

    /**
     * Debug dump of editable fields (structure metadata only — values are
     * never logged). Filter adb logcat with: adb logcat -s SavePassAutofill
     */
    fun dumpFields(structure: AssistStructure) {
        fun walk(node: AssistStructure.ViewNode) {
            val editable = node.inputType != 0 || !node.hint.isNullOrEmpty() || node.autofillHints != null
            if (editable && node.autofillId != null) {
                Log.d(
                    DUMP_TAG,
                    "field class=${node.className} idEntry=${node.idEntry} hint=\"${node.hint}\" " +
                        "hints=${node.autofillHints?.joinToString(",")} " +
                        "inputType=0x${Integer.toHexString(node.inputType)} " +
                        "focused=${node.isFocused} autofillType=${node.autofillType}",
                )
            }
            for (index in 0 until node.childCount) {
                walk(node.getChildAt(index))
            }
        }
        for (index in 0 until structure.windowNodeCount) {
            walk(structure.getWindowNodeAt(index).rootViewNode)
        }
    }

    /** Actual store id is by.malankabn.app; by.malanka.* kept for safety. */
    private val MALANKA_PACKAGE_PREFIXES = listOf("by.malankabn", "by.malanka")

    /** Picks the field-classification strategy for the target app. */
    fun strategyFor(packageName: String): AutofillFieldStrategy =
        if (MALANKA_PACKAGE_PREFIXES.any { packageName.startsWith(it) }) {
            MalankaAutofillStrategy
        } else {
            GenericAutofillStrategy
        }

    fun parse(structure: AssistStructure): AutofillTargets {
        val strategy = strategyFor(structure.activityComponent?.packageName.orEmpty())
        var usernameId: AutofillId? = null
        var passwordId: AutofillId? = null
        var webDomain: String? = null

        fun walk(node: AssistStructure.ViewNode) {
            node.webDomain?.let { if (webDomain == null) webDomain = it.toString() }
            val id = node.autofillId ?: return
            when (strategy.classify(
                FieldSignature(
                    autofillHints = node.autofillHints?.toList(),
                    hint = node.hint?.toString(),
                    idEntry = node.idEntry?.lowercase(),
                    inputType = node.inputType,
                ),
            )) {
                FieldKind.PASSWORD -> if (passwordId == null) passwordId = id
                FieldKind.USERNAME -> if (usernameId == null) usernameId = id
                FieldKind.NONE -> Unit
            }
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

    private const val DUMP_TAG = "SavePassAutofill"
}
