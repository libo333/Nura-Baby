package com.nurababy.app.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

sealed interface GoogleSignInResult {
    data class Success(
        val uid: String,
        val displayName: String?,
        val idToken: String?
    ) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data class Failed(val reason: String) : GoogleSignInResult
}

/**
 * Google sign-in through Credential Manager (development doc 8.1). The account's Google user id
 * is used as `uid` (doc 8.2); `aid` is never reused as a uid. The ID token (JWT) is handed to the
 * business backend for verification (doc 8.4); it is never trusted by the client.
 */
class GoogleAuthClient(private val serverClientId: String) {

    val isConfigured: Boolean get() = serverClientId.isNotBlank()

    suspend fun signIn(context: Context): GoogleSignInResult {
        if (!isConfigured) return GoogleSignInResult.Failed(REASON_NOT_CONFIGURED)
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(serverClientId)
            .setFilterByAuthorizedAccounts(false)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
        return try {
            val credentialManager = CredentialManager.create(context.applicationContext)
            val credential = credentialManager.getCredential(context, request).credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                GoogleSignInResult.Success(
                    uid = google.id,
                    displayName = google.displayName,
                    idToken = google.idToken
                )
            } else {
                GoogleSignInResult.Failed(REASON_UNEXPECTED_CREDENTIAL)
            }
        } catch (error: GetCredentialCancellationException) {
            GoogleSignInResult.Cancelled
        } catch (error: GetCredentialException) {
            GoogleSignInResult.Failed(error.type)
        }
    }

    companion object {
        const val REASON_NOT_CONFIGURED = "not_configured"
        const val REASON_UNEXPECTED_CREDENTIAL = "unexpected_credential"
    }
}
