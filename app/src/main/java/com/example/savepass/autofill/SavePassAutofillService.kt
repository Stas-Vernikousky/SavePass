package com.example.savepass.autofill

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.util.Log
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import com.example.savepass.R
import com.example.savepass.domain.model.VaultEntry
import com.example.savepass.domain.repository.VaultRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Extras shared between the service and the biometric gate activity. */
const val EXTRA_ENTRY_IDS = "com.example.savepass.EXTRA_ENTRY_IDS"
const val EXTRA_USERNAME_ID = "com.example.savepass.EXTRA_USERNAME_ID"
const val EXTRA_PASSWORD_ID = "com.example.savepass.EXTRA_PASSWORD_ID"

/**
 * System Autofill service (spec: «Интеграция с системным Autofill API»).
 *
 * Flow:
 *  1. the system asks SavePass to fill login/password fields of another app;
 *  2. SavePass parses the view structure and matches saved records;
 *  3. it answers with auth-gated datasets (empty values + auth PendingIntent);
 *  4. after the user picks a dataset and confirms with biometrics, the real
 *     (decrypted) values are delivered — never decrypted without biometrics.
 *
 * Field values are NEVER logged; only structure metadata is, to diagnose
 * apps whose login forms do not trigger suggestions (see logcat tag).
 */
@AndroidEntryPoint
class SavePassAutofillService : AutofillService() {

    @Inject lateinit var vaultRepository: VaultRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback,
    ) {
        if (request.fillContexts.isEmpty()) {
            Log.i(TAG, "Fill request without contexts")
            callback.onSuccess(null)
            return
        }

        // Some apps (e.g. Malanka) keep the login form in an earlier context
        // than the focused one: scan newest-first and prefer a context that
        // actually contains a password field, then one with a login field.
        val parsed = request.fillContexts
            .asReversed()
            .map { context ->
                AutofillStructureParser.dumpFields(context.structure)
                AutofillStructureParser.parse(context.structure)
            }
            .also { list ->
                list.forEachIndexed { index, targets ->
                    Log.d(
                        TAG,
                        "context#$index pkg=${targets.appPackage} user=${targets.usernameId != null} " +
                            "pass=${targets.passwordId != null} domain=${targets.webDomain}",
                    )
                }
            }
        val targets = parsed.firstOrNull { it.passwordId != null }
            ?: parsed.firstOrNull { it.usernameId != null }
            ?: parsed.first()

        if (targets.usernameId == null && targets.passwordId == null) {
            Log.i(TAG, "No fillable fields, skipping (pkg=${targets.appPackage})")
            callback.onSuccess(null)
            return
        }
        Log.i(
            TAG,
            "Filling pkg=${targets.appPackage} user=${targets.usernameId != null} " +
                "pass=${targets.passwordId != null} domain=${targets.webDomain}",
        )

        serviceScope.launch {
            try {
                val all = vaultRepository.observeActiveEntries().first()
                val matched = all.filter { AutofillMatcher.matches(it, targets.webDomain, targets.appPackage) }
                val chosen = matched.ifEmpty { all }.take(MAX_DATASETS)
                Log.i(TAG, "Datasets: ${chosen.size} of ${all.size} entries")
                if (chosen.isEmpty()) {
                    callback.onSuccess(null)
                    return@launch
                }

                val authIntent = Intent(applicationContext, AutofillAuthActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra(EXTRA_ENTRY_IDS, chosen.map { it.id }.toTypedArray())
                    targets.usernameId?.let { putExtra(EXTRA_USERNAME_ID, it) }
                    targets.passwordId?.let { putExtra(EXTRA_PASSWORD_ID, it) }
                }
                // The framework requires a mutable PendingIntent so it can attach
                // the dataset session state.
                val authSender = PendingIntent.getActivity(
                    applicationContext,
                    0,
                    authIntent,
                    pendingIntentFlags(),
                ).intentSender

                val responseBuilder = FillResponse.Builder()
                chosen.forEach { entry ->
                    // Values stay EMPTY until the biometric-confirmed auth activity
                    // returns the real FillResponse to the framework.
                    val presentation = entry.presentation(applicationContext)
                    val dataset = Dataset.Builder()
                    targets.usernameId?.let { dataset.setValue(it, AutofillValue.forText(""), presentation) }
                    targets.passwordId?.let { dataset.setValue(it, AutofillValue.forText(""), presentation) }
                    responseBuilder.addDataset(dataset.setAuthentication(authSender).build())
                }
                callback.onSuccess(responseBuilder.build())
            } catch (e: Exception) {
                Log.e(TAG, "onFillRequest failed", e)
                callback.onFailure(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        // New records are created only inside SavePass — no capture of foreign data.
        callback.onSuccess()
    }

    private fun pendingIntentFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

    private fun VaultEntry.presentation(context: Context): RemoteViews =
        RemoteViews(context.packageName, R.layout.item_autofill_prompt).apply {
            setTextViewText(R.id.autofill_title, title)
            setTextViewText(R.id.autofill_subtitle, login.orEmpty())
        }

    private companion object {
        const val TAG = "SavePassAutofill"
        const val MAX_DATASETS = 6
    }
}
