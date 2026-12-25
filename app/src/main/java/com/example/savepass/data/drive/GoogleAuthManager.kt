package com.example.savepass.data.drive

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.annotation.StringRes
import com.example.savepass.R
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.api.services.drive.DriveScopes
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Result of the interactive Google sign-in. */
sealed class SignInResult {
    data class Success(val email: String) : SignInResult()
    data object Cancelled : SignInResult()
    data class Error(val statusCode: Int) : SignInResult()
}

/**
 * Google sign-in wrapper. The only permission ever requested is the Drive
 * AppData scope — a dedicated hidden folder, not the user's whole Drive.
 *
 * Sign-in failures are no longer swallowed: the ApiException status code is
 * logged and surfaced to the UI (DEVELOPER_ERROR = the OAuth client for the
 * package + SHA-1 is missing in Google Cloud Console).
 */
@Singleton
class GoogleAuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun signInIntent(activity: Activity): Intent {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(DriveScopes.DRIVE_APPDATA))
            .build()
        return GoogleSignIn.getClient(activity, options).signInIntent
    }

    /** Extracts the sign-in outcome from the ActivityResult. */
    fun handleSignInResult(data: Intent?): SignInResult {
        if (data == null) return SignInResult.Cancelled
        return try {
            val account = GoogleSignIn.getSignedInAccountFromIntent(data)
                .getResult(ApiException::class.java)
            val email = account?.email
            if (email != null) SignInResult.Success(email) else SignInResult.Cancelled
        } catch (e: ApiException) {
            Log.w(TAG, "Google sign-in failed, status=${e.statusCode}", e)
            if (e.statusCode == STATUS_CANCELLED) SignInResult.Cancelled else SignInResult.Error(e.statusCode)
        }
    }

    /** User-facing message for a sign-in failure code. */
    @StringRes
    fun errorMessageRes(statusCode: Int): Int = when (statusCode) {
        // DEVELOPER_ERROR: package name + SHA-1 not registered, or Drive API disabled.
        10 -> R.string.error_oauth_developer
        7 -> R.string.error_network
        else -> R.string.error_signin_generic
    }

    fun currentAccountEmail(): String? =
        GoogleSignIn.getLastSignedInAccount(context)?.email

    fun signOut() {
        GoogleSignIn.getClient(context, GoogleSignInOptions.DEFAULT_SIGN_IN).signOut()
    }

    private companion object {
        const val TAG = "GoogleAuth"
        const val STATUS_CANCELLED = 12501
    }
}
