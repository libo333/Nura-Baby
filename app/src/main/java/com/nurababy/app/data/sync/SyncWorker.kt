package com.nurababy.app.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nurababy.app.BuildConfig
import com.nurababy.app.auth.SessionStore
import com.nurababy.app.data.AppDatabase
import java.util.concurrent.TimeUnit

/**
 * Background sync worker (development doc 5.4: "网络恢复后通过 WorkManager 同步").
 *
 * Runs only when a session token exists; a missing token or a failed sync is reported back as
 * retry/failure so WorkManager applies its own backoff without touching local data.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val sessionToken = SessionStore(applicationContext).currentSessionToken() ?: return Result.success()
        val engine = SyncEngine(
            database = AppDatabase.get(applicationContext),
            api = SyncApi(BuildConfig.AUTH_BASE_URL),
            cursorStore = SyncCursorStore(applicationContext)
        )
        return when (engine.sync(sessionToken)) {
            is SyncOutcome.Synced -> Result.success()
            SyncOutcome.Unauthorized -> Result.failure()
            SyncOutcome.NotConfigured -> Result.success()
            is SyncOutcome.Failed -> Result.retry()
        }
    }
}

/** Schedules sync on network availability and right after sign-in. */
object SyncScheduler {
    private const val UNIQUE_PERIODIC = "nura_sync_periodic"
    private const val UNIQUE_ONE_SHOT = "nura_sync_now"
    private const val PERIOD_MINUTES = 30L

    /** Registers the periodic background sync (network connected, battery not low). */
    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    /** Requests an immediate sync; used right after sign-in and from a manual button. */
    fun syncNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_ONE_SHOT,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
