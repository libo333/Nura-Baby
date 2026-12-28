package com.nurababy.app.auth

import android.content.Context

/** Signed-in account stored on this device (Google uid + display name). */
data class StoredAccount(val uid: String, val displayName: String?)

/**
 * Persists the signed-in Google account and the uids that already reported `register`.
 * Signing in is optional: without an account the app keeps working offline with `uid = ""`.
 */
class SessionStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentAccount(): StoredAccount? {
        val uid = preferences.getString(KEY_UID, null)?.takeIf { it.isNotBlank() } ?: return null
        return StoredAccount(uid = uid, displayName = preferences.getString(KEY_NAME, null))
    }

    fun saveAccount(uid: String, displayName: String?) {
        preferences.edit()
            .putString(KEY_UID, uid)
            .putString(KEY_NAME, displayName)
            .apply()
    }

    /** Clears the account; the next `active` event goes back to an empty uid. */
    fun clearAccount() {
        preferences.edit().remove(KEY_UID).remove(KEY_NAME).apply()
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
        private const val KEY_REGISTERED = "registered_uids"
    }
}
