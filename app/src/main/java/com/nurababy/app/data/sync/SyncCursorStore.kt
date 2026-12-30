package com.nurababy.app.data.sync

import android.content.Context

/**
 * Persists the incremental pull cursor (a server timestamp, doc 11.3) so the next sync only asks
 * for records changed after the last successful pull.
 */
class SyncCursorStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun current(): Long = preferences.getLong(KEY_CURSOR, 0L)

    fun save(cursor: Long) {
        preferences.edit().putLong(KEY_CURSOR, cursor).apply()
    }

    fun clear() {
        preferences.edit().remove(KEY_CURSOR).apply()
    }

    companion object {
        const val PREFS_NAME = "nura_sync"
        private const val KEY_CURSOR = "pull_cursor"
    }
}
