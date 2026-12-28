package com.nurababy.app

import android.app.Application
import com.nurababy.app.analytics.AnalyticsTracker
import java.util.Locale

class NuraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // English-only app: keep library-side formatting English regardless of the device locale.
        Locale.setDefault(Locale.ENGLISH)
        AnalyticsTracker.onAppCreated(this)
    }
}
