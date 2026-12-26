package com.example.savepass.autofill

import android.text.InputType
import android.view.View

/** What a single input field of the client app is. */
enum class FieldKind { USERNAME, PASSWORD, NONE }

/**
 * Pure description of an input field, decoupled from AssistStructure so the
 * heuristics are unit-testable on the JVM.
 */
data class FieldSignature(
    val autofillHints: List<String>?,
    val hint: String?,
    val idEntry: String?,
    val inputType: Int,
)

/** Per-app field identification rules for the autofill parser. */
interface AutofillFieldStrategy {
    fun classify(field: FieldSignature): FieldKind
}

/** Default rules that serve every app except the specially tuned ones. */
object GenericAutofillStrategy : AutofillFieldStrategy {

    override fun classify(field: FieldSignature): FieldKind {
        val hints = field.autofillHints
        val idEntry = field.idEntry
        val inputType = field.inputType
        val hint = field.hint?.lowercase().orEmpty()

        val isPassword = hints?.contains(View.AUTOFILL_HINT_PASSWORD) == true ||
            idEntry?.contains("password") == true ||
            (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            (inputType and InputType.TYPE_NUMBER_VARIATION_PASSWORD) == InputType.TYPE_NUMBER_VARIATION_PASSWORD ||
            hint.contains("пароль") ||
            hint.contains("password")

        if (isPassword) return FieldKind.PASSWORD

        val isUsername = hints?.contains(View.AUTOFILL_HINT_USERNAME) == true ||
            hints?.contains(View.AUTOFILL_HINT_EMAIL_ADDRESS) == true ||
            (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            idEntry?.let { it.contains("user") || it.contains("email") || it.contains("login") } == true ||
            USERNAME_HINT_WORDS.any { hint.contains(it) }

        return if (isUsername) FieldKind.USERNAME else FieldKind.NONE
    }

    // Cyrillic spellings included; «номер» deliberately NOT here —
    // in unknown apps it may be a card/OTP field, not a login.
    val USERNAME_HINT_WORDS = listOf("логин", "email", "e-mail", "е-mail", "почта", "user", "login")
}

/**
 * Malanka New (EV charging network, package by.malankabn.app — referenced by
 * the user as by.malanka.new). Its login form is native and ships no autofill
 * hints, so identification relies on the visible hint text and input types:
 * the login is a phone number («Номер телефона»), the password is «Пароль».
 */
object MalankaAutofillStrategy : AutofillFieldStrategy {

    override fun classify(field: FieldSignature): FieldKind {
        val hints = field.autofillHints
        val idEntry = field.idEntry
        val inputType = field.inputType
        val hint = field.hint?.lowercase().orEmpty()

        val isPassword = hints?.contains(View.AUTOFILL_HINT_PASSWORD) == true ||
            idEntry?.contains("password") == true ||
            (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            (inputType and InputType.TYPE_NUMBER_VARIATION_PASSWORD) == InputType.TYPE_NUMBER_VARIATION_PASSWORD ||
            hint.contains("пароль") ||
            hint.contains("password")

        if (isPassword) return FieldKind.PASSWORD

        val isUsername = hints?.contains(View.AUTOFILL_HINT_USERNAME) == true ||
            hints?.contains(View.AUTOFILL_HINT_EMAIL_ADDRESS) == true ||
            (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            (inputType and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            (inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_PHONE ||
            idEntry?.let {
                it.contains("user") || it.contains("email") || it.contains("login") || it.contains("phone")
            } == true ||
            USERNAME_HINT_WORDS.any { hint.contains(it) }

        return if (isUsername) FieldKind.USERNAME else FieldKind.NONE
    }

    // Malanka signs in with the phone number, so «телефон» is a login field.
    val USERNAME_HINT_WORDS = GenericAutofillStrategy.USERNAME_HINT_WORDS + listOf("телефон")
}
