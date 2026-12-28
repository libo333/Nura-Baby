package com.nurababy.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.nurababy.app.data.AppDatabase
import com.nurababy.app.data.SleepRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Handles the "End sleep" / "Back to sleep" actions of the timer notification. */
class TimerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val database = AppDatabase.get(appContext)
                val repository = SleepRepository(database)
                when (intent.action) {
                    SleepTimerNotifier.ACTION_END_SLEEP -> repository.endSleep()
                    SleepTimerNotifier.ACTION_BACK_TO_SLEEP -> {
                        val babyId = intent.getStringExtra(EXTRA_BABY_ID)
                            ?: database.babyDao().getBaby()?.id
                        if (babyId != null) repository.startSleep(babyId)
                    }
                }
                SleepTimerNotifier.sync(
                    context = appContext,
                    record = database.sleepRecordDao().getOpenRecord(),
                    babyName = database.babyDao().getBaby()?.name
                )
            } catch (error: Exception) {
                Log.w("NuraBaby", "Timer notification action failed", error)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_BABY_ID = "babyId"
    }
}
