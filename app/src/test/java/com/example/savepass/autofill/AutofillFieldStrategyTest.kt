package com.example.savepass.autofill

import android.text.InputType
import org.junit.Assert.assertEquals
import org.junit.Test

/** Field classification heuristics, including the Malanka-specific rules. */
class AutofillFieldStrategyTest {

    private val malanka = AutofillStructureParser.strategyFor("by.malankabn.app")
    private val generic = AutofillStructureParser.strategyFor("com.example.otherapp")

    private fun sig(
        autofillHints: List<String>? = null,
        hint: String? = null,
        idEntry: String? = null,
        inputType: Int = InputType.TYPE_NULL,
    ) = FieldSignature(autofillHints, hint, idEntry, inputType)

    @Test
    fun `malanka package selects the dedicated strategy`() {
        assertEquals(MalankaAutofillStrategy, malanka)
        assertEquals(GenericAutofillStrategy, generic)
    }

    @Test
    fun `malanka password field by visible hint text`() {
        assertEquals(FieldKind.PASSWORD, malanka.classify(sig(hint = "Пароль")))
        assertEquals(FieldKind.PASSWORD, malanka.classify(sig(hint = "Password")))
    }

    @Test
    fun `malanka login is the phone field`() {
        assertEquals(
            FieldKind.USERNAME,
            malanka.classify(
                sig(hint = "Номер телефона", inputType = InputType.TYPE_CLASS_PHONE),
            ),
        )
        assertEquals(
            FieldKind.USERNAME,
            malanka.classify(sig(hint = "Телефон")),
        )
    }

    @Test
    fun `malanka idEntry still works`() {
        assertEquals(FieldKind.PASSWORD, malanka.classify(sig(idEntry = "et_password")))
        assertEquals(FieldKind.USERNAME, malanka.classify(sig(idEntry = "et_phone_login")))
    }

    @Test
    fun `autofill hints stay authoritative for malanka`() {
        assertEquals(
            FieldKind.PASSWORD,
            malanka.classify(
                sig(
                    hint = "Телефон",
                    inputType = InputType.TYPE_CLASS_PHONE,
                    autofillHints = listOf(android.view.View.AUTOFILL_HINT_PASSWORD),
                ),
            ),
        )
    }

    @Test
    fun `generic strategy does not treat phone fields as logins`() {
        assertEquals(
            FieldKind.NONE,
            generic.classify(sig(hint = "Номер телефона", inputType = InputType.TYPE_CLASS_PHONE)),
        )
    }

    @Test
    fun `generic strategy keeps classic behaviour plus hint text`() {
        assertEquals(FieldKind.PASSWORD, generic.classify(sig(hint = "Пароль")))
        assertEquals(FieldKind.USERNAME, generic.classify(sig(hint = "Логин или e-mail")))
        assertEquals(FieldKind.NONE, generic.classify(sig(hint = "Имя получателя")))
    }

    @Test
    fun `unrelated fields are ignored`() {
        assertEquals(FieldKind.NONE, malanka.classify(sig(hint = "Код из SMS")))
        assertEquals(FieldKind.NONE, malanka.classify(sig(idEntry = "et_otp_code")))
    }
}
