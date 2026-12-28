package com.nurababy.app.analytics

import java.util.Locale

/** Events allowed by the analytics contract; no other event names may be sent. */
enum class AnalyticsEvent(val wireName: String) {
    INSTALL("install"),
    REGISTER("register"),
    ACTIVE("active")
}

/** Payload for `POST /api/track` (contract section 3.1: seven fields). */
data class AnalyticsPayload(
    val app: String,
    val event: String,
    val eid: String,
    val aid: String,
    val uid: String,
    val name: String,
    val ts: Long
) {
    fun toJson(): String = buildString {
        append('{')
        append("\"app\":\"").append(escapeJson(app)).append("\",")
        append("\"event\":\"").append(escapeJson(event)).append("\",")
        append("\"eid\":\"").append(escapeJson(eid)).append("\",")
        append("\"aid\":\"").append(escapeJson(aid)).append("\",")
        append("\"uid\":\"").append(escapeJson(uid)).append("\",")
        append("\"name\":\"").append(escapeJson(name)).append("\",")
        append("\"ts\":").append(ts)
        append('}')
    }

    companion object {
        const val MAX_NAME_LENGTH = 64

        /** Builds a payload and enforces the contract rule for `name` (register only, max 64). */
        fun create(
            app: String,
            event: AnalyticsEvent,
            eid: String,
            aid: String,
            uid: String,
            name: String,
            ts: Long
        ): AnalyticsPayload = AnalyticsPayload(
            app = app,
            event = event.wireName,
            eid = eid,
            aid = aid,
            uid = uid,
            name = if (event == AnalyticsEvent.REGISTER) name.take(MAX_NAME_LENGTH) else "",
            ts = ts
        )
    }
}

internal fun escapeJson(value: String): String = buildString {
    value.forEach { ch ->
        when (ch) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch < ' ') append("\\u%04x".format(Locale.ROOT, ch.code)) else append(ch)
        }
    }
}

/**
 * Reads `code` from the fixed response envelope `{"code":0,"msg":"ok","data":null}`.
 * HTTP status is always 200, so success is decided by this value only.
 */
fun parseResponseCode(body: String): Int? =
    Regex("\"code\"\\s*:\\s*(-?\\d+)").find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
