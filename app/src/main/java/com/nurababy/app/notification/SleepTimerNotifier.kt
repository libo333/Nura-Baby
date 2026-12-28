package com.nurababy.app.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.nurababy.app.MainActivity
import com.nurababy.app.R
import com.nurababy.app.data.SleepRecordEntity
import com.nurababy.app.data.SleepType

/**
 * Keeps one silent, ongoing notification in sync with the running sleep timer.
 *
 * The elapsed time is rendered by the system chronometer from the record start time, so nothing
 * has to be refreshed while the app is in the background. A persistent notification is enough
 * (development doc 17.5), so no foreground service is started at all.
 */
object SleepTimerNotifier {
    const val CHANNEL_ID = "sleep_timer"
    private const val NOTIFICATION_ID = 1001
    private const val REQUEST_END_SLEEP = 10
    private const val REQUEST_BACK_TO_SLEEP = 11
    private const val REQUEST_OPEN_APP = 12

    const val ACTION_END_SLEEP = "com.nurababy.app.action.END_SLEEP"
    const val ACTION_BACK_TO_SLEEP = "com.nurababy.app.action.BACK_TO_SLEEP"

    fun canPostNotifications(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

    @SuppressLint("MissingPermission")
    fun sync(context: Context, record: SleepRecordEntity?, babyName: String?) {
        val manager = NotificationManagerCompat.from(context)
        if (record == null) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        if (!canPostNotifications(context)) return

        ensureChannel(context)
        val isWake = record.type == SleepType.NIGHT_WAKE
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sleep_notification)
            .setContentTitle(
                context.getString(if (isWake) R.string.awake_at_night else R.string.sleeping_now)
            )
            .setContentText(
                babyName?.takeIf { it.isNotBlank() } ?: context.getString(R.string.app_name)
            )
            .setContentIntent(openAppIntent(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setUsesChronometer(true)
            .setWhen(record.startedAt)
            .addAction(
                0,
                context.getString(if (isWake) R.string.back_to_sleep else R.string.end_sleep),
                actionIntent(context, record.babyId, isWake)
            )
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionIntent(context: Context, babyId: String, isWake: Boolean): PendingIntent {
        val intent = Intent(context, TimerActionReceiver::class.java).apply {
            action = if (isWake) ACTION_BACK_TO_SLEEP else ACTION_END_SLEEP
            putExtra(TimerActionReceiver.EXTRA_BABY_ID, babyId)
        }
        return PendingIntent.getBroadcast(
            context,
            if (isWake) REQUEST_BACK_TO_SLEEP else REQUEST_END_SLEEP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.timer_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.timer_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }
}
