package com.nurababy.app.auth

import android.content.Context

/** Signed-in account stored on this device (Google uid + display name). */
data class StoredAccount(val uid: String, val displayName: String?)

/**
 * Persists the signed-in Google account and the uids that already reported `register`.
 * Signing in is optional: without an account the app keeps working offline with `uid = ""`.
 *
 * The Google ID token (JWT) is kept so the business backend can verify it (doc 8.4). It is a
 * short-lived credential: the client never trusts it and never derives entitlements from it.
 */
class SessionStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentAccount(): StoredAccount? {
        val uid = preferences.getString(KEY_UID, null)?.takeIf { it.isNotBlank() } ?: return null
        return StoredAccount(uid = uid, displayName = preferences.getString(KEY_NAME, null))
    }

    /** Returns the last Google ID token, or null when not signed in / not available. */
    fun currentIdToken(): String? = preferences.getString(KEY_ID_TOKEN, null)?.takeIf { it.isNotBlank() }

    /** Returns the backend session token issued for the Google ID token (doc 8.4), if any. */
    fun currentSessionToken(): String? =
        preferences.getString(KEY_SESSION_TOKEN, null)?.takeIf { it.isNotBlank() }

    /** Stores the backend session token returned by the auth exchange. */
    fun saveSessionToken(sessionToken: String, expiresAt: Long?) {
        preferences.edit()
            .putString(KEY_SESSION_TOKEN, sessionToken)
            .putLong(KEY_SESSION_EXPIRES_AT, expiresAt ?: 0L)
            .apply()
    }

    fun saveAccount(uid: String, displayName: String?, idToken: String? = null) {
        preferences.edit()
            .putString(KEY_UID, uid)
            .putString(KEY_NAME, displayName)
            .putString(KEY_ID_TOKEN, idToken)
            .apply()
    }

    /** Clears the account; the next `active` event goes back to an empty uid. */
    fun clearAccount() {
        preferences.edit()
            .remove(KEY_UID)
            .remove(KEY_NAME)
            .remove(KEY_ID_TOKEN)
            .remove(KEY_SESSION_TOKEN)
            .remove(KEY_SESSION_EXPIRES_AT)
            .apply()
    }

    /** Returns true the first time [uid] is registered on this device. */
    fun markRegistered(uid: String): Boolean {
        val registered = preferences.getStringSet(KEY_REGISTERED, emptySet()).orEmpty()
        if (!RegistrationRules.shouldReportRegister(uid, registered)) return false
        preferences.edit().putStringSet(KEY_REGISTERED, registered + uid).apply()
        return true
    }

    companion object {
        const val PREFS_NAME = "nura_session"
        private const val KEY_UID = "uid"
        private const val KEY_NAME = "display_name"
        private const val KEY_ID_TOKEN = "id_token"
        private const val KEY_SESSION_TOKEN = "session_token"
        private const val KEY_SESSION_EXPIRES_AT = "session_expires_at"
        private const val KEY_REGISTERED = "registered_uids"
    }
}
