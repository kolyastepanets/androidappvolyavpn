package com.volya.vpn.ui.auth

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.volya.vpn.R

/**
 * Drives the "Sign in with Google" flow using Credential Manager and returns the
 * Google ID token, which the backend (`POST /api/v1/auth/google`) verifies.
 *
 * [context] must be an Activity context so the account picker can be shown.
 */
object GoogleSignIn {

    private const val TAG = "GoogleSignIn"

    /** The user dismissed the Google account picker. Callers should stay silent. */
    class Cancelled : Exception()

    /** No Google account is available on the device / nothing usable was returned. */
    class Unavailable(message: String) : Exception(message)

    suspend fun getIdToken(context: Context, serverClientId: String): String {
        require(serverClientId.isNotBlank()) {
            "GOOGLE_SERVER_CLIENT_ID is not configured for this build"
        }

        val credentialManager = CredentialManager.create(context)

        // 1) Streamlined flow: silently offer Google accounts already on the device.
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(serverClientId)
            .setAutoSelectEnabled(false)
            .build()

        return try {
            requestToken(credentialManager, context, googleIdOption)
        } catch (e: NoCredentialException) {
            // 2) Fallback for an explicit button press: the full "Sign in with Google"
            //    flow, which lets the user pick an account or add a new one.
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId).build()
            try {
                requestToken(credentialManager, context, signInOption)
            } catch (e2: NoCredentialException) {
                throw Unavailable(context.getString(R.string.error_google_no_account))
            }
        }
    }

    private suspend fun requestToken(
        credentialManager: CredentialManager,
        context: Context,
        option: androidx.credentials.CredentialOption
    ): String {
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        try {
            val result = credentialManager.getCredential(context, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                return GoogleIdTokenCredential.createFrom(credential.data).idToken
            }
            throw Unavailable(context.getString(R.string.error_google_unexpected))
        } catch (e: GetCredentialCancellationException) {
            // A genuine user dismiss lands here — but so does an immediate sheet dismiss
            // caused by a config error (unregistered SHA-1 / wrong package), which looks
            // identical on screen ("nothing happens"). Log it so the two are separable in
            // logcat: a real dismiss follows a visible account picker; a config-driven one
            // fires instantly. If sign-in "does nothing", check for this line right after
            // the tap and cross-check the App Signing key SHA-1 in Play → Cloud Credentials.
            Log.w(TAG, "Google sign-in cancelled (user dismiss OR config error, e.g. SHA-1/package mismatch)", e)
            throw Cancelled()
        } catch (e: NoCredentialException) {
            throw e // let the caller try the fallback flow
        } catch (e: GetCredentialException) {
            // Surface Google's own type + message (e.g. a "...: 10:" DEVELOPER_ERROR for
            // a SHA-1/package mismatch) so config problems are diagnosable from the UI.
            Log.e(TAG, "Google sign-in failed: type=${e.type}", e)
            throw Unavailable("[${e.type}] ${e.message ?: context.getString(R.string.error_google_failed)}")
        }
    }
}
