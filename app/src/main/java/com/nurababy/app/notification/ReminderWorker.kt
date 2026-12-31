package com.nurababy.app.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nurababy.app.data.AppDatabase
import com.nurababy.app.prediction.SleepPredictor
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Posts the "next sleep in 30 minutes" reminder at the right moment (development doc 17.5).
 *
 * WorkManager is used instead of a foreground service: the reminder is a single delayed job that
 * survives app restarts and does not keep a process alive. If the baby is already asleep or the
 * window has passed when the job fires, nothing is posted.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val database = AppDatabase.get(applicationContext)
        val baby = database.babyDao().getBaby() ?: return Result.success()
        val records = database.sleepRecordDao().getAll()
        val now = System.currentTimeMillis()
        val suggestion = runCatching {
            SleepPredictor.suggest(
                birthDate = LocalDate.parse(baby.birthDate),
                records = records,
                now = now
            )
        }.getOrNull() ?: return Result.success()

        val earliest = suggestion.earliestStart ?: return Result.success()
        val latest = suggestion.latestStart ?: earliest
        if (now < earliest - REMINDER_LEAD_MILLIS || now > latest) {
            // Too early (the window moved) or already past it: nothing to remind.
            return Result.success()
        }
        SleepReminderNotifier.notifyUpcoming(
            context = applicationContext,
            babyName = baby.name,
            minutesAhead = REMINDER_LEAD_MINUTES
        )
        return Result.success()
    }

    companion object {
        const val REMINDER_LEAD_MINUTES = 30
        const val REMINDER_LEAD_MILLIS = REMINDER_LEAD_MINUTES * 60_000L
    }
}

/** Schedules (or cancels) the single pending nap reminder. */
object ReminderScheduler {
    private const val UNIQUE_WORK = "nura_sleep_reminder"

    /**
     * Recomputes the reminder from the current prediction. Call after every record change and
     * when the app resumes; it replaces the previous job so the reminder always tracks the
     * latest window.
     *
     * @param enabled false when the user turned reminders off in Profile
     */
    suspend fun reschedule(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK)
            SleepReminderNotifier.clear(context)
            return
        }
        val delayMillis = computeDelayMillis(context) ?: run {
            workManager.cancelUniqueWork(UNIQUE_WORK)
            return
        }
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork(UNIQUE_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    /**
     * Delay until `earliestStart - 30 minutes`, or null when there is nothing to remind (no baby,
     * a sleep session is running, or the window already started).
     */
    suspend fun computeDelayMillis(context: Context): Long? {
        val database = AppDatabase.get(context)
        val baby = database.babyDao().getBaby() ?: return null
        val records = database.sleepRecordDao().getAll()
        val now = System.currentTimeMillis()
        val suggestion = runCatching {
            SleepPredictor.suggest(
                birthDate = LocalDate.parse(baby.birthDate),
                records = records,
                now = now
            )
        }.getOrNull() ?: return null
        val earliest = suggestion.earliestStart ?: return null
        val delay = earliest - ReminderWorker.REMINDER_LEAD_MILLIS - now
        return if (delay > 0) delay else null
    }
}
