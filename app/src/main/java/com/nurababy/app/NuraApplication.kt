package com.nurababy.app

import android.app.Application
import com.nurababy.app.analytics.AnalyticsTracker

class NuraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AnalyticsTracker.onAppCreated(this)
    }
}
