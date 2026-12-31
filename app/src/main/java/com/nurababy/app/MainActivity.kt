package com.nurababy.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.ViewModelProvider
import com.nurababy.app.analytics.AnalyticsTracker
import com.nurababy.app.auth.GoogleAuthApi
import com.nurababy.app.auth.GoogleAuthClient
import com.nurababy.app.auth.OkHttpGoogleAuthApi
import com.nurababy.app.auth.SessionStore
import com.nurababy.app.auth.UnconfiguredGoogleAuthApi
import com.nurababy.app.data.AppDatabase
import com.nurababy.app.data.CareRepository
import com.nurababy.app.data.SleepRepository
import com.nurababy.app.data.credit.CreditApi
import com.nurababy.app.data.sync.SyncApi
import com.nurababy.app.data.sync.SyncCursorStore
import com.nurababy.app.data.sync.SyncEngine
import com.nurababy.app.data.sync.SyncScheduler
import com.nurababy.app.ui.MainViewModel
import com.nurababy.app.ui.NuraBabyApp

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels {
        val database = AppDatabase.get(applicationContext)
        MainViewModel.Factory(
            repository = SleepRepository(database),
            careRepository = CareRepository(database),
            sessionStore = SessionStore(applicationContext),
            authClient = GoogleAuthClient(BuildConfig.GOOGLE_WEB_CLIENT_ID),
            authApi = authApi(),
            syncEngine = SyncEngine(
                database = database,
                api = SyncApi(BuildConfig.AUTH_BASE_URL),
                cursorStore = SyncCursorStore(applicationContext)
            ),
            creditApi = CreditApi(BuildConfig.AUTH_BASE_URL)
        )
    }

    /**
     * Doc 8.4: use the business backend when `auth.base.url` was configured for this build,
     * otherwise sign-in stays local-only and no token is ever sent anywhere.
     */
    private fun authApi(): GoogleAuthApi =
        if (BuildConfig.AUTH_BASE_URL.isBlank()) {
            UnconfiguredGoogleAuthApi()
        } else {
            OkHttpGoogleAuthApi(BuildConfig.AUTH_BASE_URL)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NuraBabyApp(viewModel)
        }
    }

    override fun onResume() {
        super.onResume()
        // Cold start and every return to the foreground report one `active` event.
        AnalyticsTracker.trackActive(this)
        // Keeps the periodic sync registered across app updates (no-op while signed out).
        SyncScheduler.schedulePeriodic(this)
    }
}
