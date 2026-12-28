package com.nurababy.app.analytics

import android.content.Context
import android.util.Log
import com.nurababy.app.BuildConfig
import com.nurababy.app.auth.SessionStore
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Client side of the analytics contract (docs/APPdata...md, development doc 9): only `install`,
 * `register` and `active` may be reported, always asynchronously, and a failure never affects the
 * app flow. No device identifiers are collected; identity is the local `aid` plus the optional
 * account `uid` (empty string while not signed in).
 */
object AnalyticsTracker {
    private const val TAG = "NuraBaby"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val transport = OkHttpAnalyticsTransport()
    private val reporter = AnalyticsReporter { payload -> transport.send(payload) }

    /**
     * Called from Application.onCreate: creates the local aid on first launch and reports
     * `install` once for that new aid (`uid` is always empty for install).
     */
    fun onAppCreated(context: Context) {
        if (!trackingEnabled()) return
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                val aid = AidStore(appContext).getOrCreate() ?: return@launch
                if (aid.isNew) {
                    send(aid.aid, AnalyticsEvent.INSTALL, uid = "", name = "")
                }
            }.onFailure { Log.w(TAG, "Analytics install event failed", it) }
        }
    }

    /**
     * Cold start and every return to the foreground. The uid comes from the signed-in account
     * and is an empty string while signed out (development doc 9.3 / 17.9).
     */
    fun trackActive(context: Context) {
        if (!trackingEnabled()) return
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                val aid = AidStore(appContext).getOrCreate() ?: return@launch
                val uid = SessionStore(appContext).currentAccount()?.uid.orEmpty()
                send(aid.aid, AnalyticsEvent.ACTIVE, uid, name = "")
            }.onFailure { Log.w(TAG, "Analytics active event failed", it) }
        }
    }

    /** Only right after a new account / first sign-in created a uid, never for existing users. */
    fun trackRegister(context: Context, uid: String, name: String) {
        if (!trackingEnabled() || uid.isBlank()) return
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                val aid = AidStore(appContext).getOrCreate() ?: return@launch
                send(aid.aid, AnalyticsEvent.REGISTER, uid, name)
            }.onFailure { Log.w(TAG, "Analytics register event failed", it) }
        }
    }

    private suspend fun send(aid: String, event: AnalyticsEvent, uid: String, name: String) {
        val payload = AnalyticsPayload.create(
            app = BuildConfig.APPLICATION_ID,
            event = event,
            eid = UUID.randomUUID().toString(),
            aid = aid,
            uid = uid,
            name = name,
            ts = System.currentTimeMillis()
        )
        reporter.report(payload)
    }

    private fun trackingEnabled(): Boolean = BuildConfig.STATS_TRACK_KEY.isNotBlank()
}
