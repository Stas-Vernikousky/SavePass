package com.example.savepass.autofill

import android.content.Intent
import android.os.Bundle
import android.service.autofill.Dataset
import android.service.autofill.FillResponse
import android.util.Log
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.core.content.IntentCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.example.savepass.R
import com.example.savepass.core.crypto.VaultCrypto
import com.example.savepass.domain.model.VaultEntry
import com.example.savepass.domain.repository.VaultRepository
import com.example.savepass.ui.common.canUseBiometricUnlock
import com.example.savepass.ui.common.showBiometricUnlock
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Biometric gate for autofill datasets. Shown by the system when the user taps
 * a SavePass suggestion in another app; on success it returns the decrypted
 * FillResponse via [AutofillManager.EXTRA_AUTHENTICATION_RESULT]
 * (spec: «подстановка в один тап с подтверждением биометрией»).
 */
@AndroidEntryPoint
class AutofillAuthActivity : FragmentActivity() {

    @Inject lateinit var vaultRepository: VaultRepository
    @Inject lateinit var vaultCrypto: VaultCrypto

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // No content view: the activity itself is transparent (theme), only the
        // system biometric dialog is visible.
        val ids = intent.getStringArrayExtra(EXTRA_ENTRY_IDS)?.toList().orEmpty()
        if (ids.isEmpty() || !canUseBiometricUnlock()) {
            finish()
            return
        }
        showBiometricUnlock(
            title = getString(R.string.autofill_auth_title),
            subtitle = getString(R.string.autofill_auth_subtitle),
            onSuccess = { deliver(ids) },
            onError = { finish() },
        )
    }

    private fun deliver(ids: List<String>) {
        val usernameId = IntentCompat.getParcelableExtra(intent, EXTRA_USERNAME_ID, AutofillId::class.java)
        val passwordId = IntentCompat.getParcelableExtra(intent, EXTRA_PASSWORD_ID, AutofillId::class.java)

        lifecycleScope.launch {
            try {
                // Biometric success → load the DEK so the selected records decrypt.
                if (!vaultCrypto.isUnlocked) vaultCrypto.unlockAfterBiometric()
                val response = withContext(Dispatchers.IO) {
                    val responseBuilder = FillResponse.Builder()
                    for (id in ids) {
                        val entry = vaultRepository.getEntry(id) ?: continue
                        val presentation = entryPresentation(entry)
                        val dataset = Dataset.Builder()
                        usernameId?.let {
                            dataset.setValue(it, AutofillValue.forText(entry.login.orEmpty()), presentation)
                        }
                        passwordId?.let {
                            dataset.setValue(it, AutofillValue.forText(entry.password.orEmpty()), presentation)
                        }
                        responseBuilder.addDataset(dataset.build())
                    }
                    responseBuilder.build()
                }
                val result = Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, response)
                setResult(RESULT_OK, result)
            } catch (e: Exception) {
                Log.e(TAG, "Autofill authentication failed", e)
            } finally {
                finish()
            }
        }
    }

    private fun entryPresentation(entry: VaultEntry): RemoteViews =
        RemoteViews(packageName, R.layout.item_autofill_prompt).apply {
            setTextViewText(R.id.autofill_title, entry.title)
            setTextViewText(R.id.autofill_subtitle, entry.login.orEmpty())
        }

    private companion object {
        const val TAG = "AutofillAuth"
    }
}
