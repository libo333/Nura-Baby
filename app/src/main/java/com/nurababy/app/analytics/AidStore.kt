package com.nurababy.app.analytics

import android.content.Context
import java.util.UUID

/** Local, app generated anonymous id (`aid`); survives restarts and app updates. */
class AidStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Returns the stored aid, or generates and stores a new UUID. Returns null when the id cannot
     * be persisted, so the caller never reports with a fake identity.
     */
    fun getOrCreate(): AidResult? {
        val existing = preferences.getString(KEY_AID, null)
        if (!existing.isNullOrBlank()) return AidResult(existing, isNew = false)
        val generated = UUID.randomUUID().toString()
        val stored = preferences.edit().putString(KEY_AID, generated).commit()
        return if (stored) AidResult(generated, isNew = true) else null
    }

    companion object {
        const val PREFS_NAME = "nura_analytics"
        const val KEY_AID = "aid"
    }
}

data class AidResult(val aid: String, val isNew: Boolean)
