package com.nurababy.app.notification

import android.content.Context

/** Persists the "nap reminders" switch shown on the Profile screen (development doc 17.5). */
class ReminderSettings(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Reminders are on by default; the user can turn them off in Profile. */
    fun isEnabled(): Boolean = preferences.getBoolean(KEY_ENABLED, true)

    fun setEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    companion object {
        const val PREFS_NAME = "nura_reminder"
        private const val KEY_ENABLED = "enabled"
    }
}
