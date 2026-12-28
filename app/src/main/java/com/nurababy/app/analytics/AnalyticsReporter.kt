package com.nurababy.app.analytics

/**
 * Sends a single event following the contract's retry rules: a network failure or `code = 500`
 * is retried once with the same eid; `400` / `401` are configuration errors and are not retried.
 * Nothing is queued or persisted, so a failed event is simply dropped.
 */
class AnalyticsReporter(private val send: suspend (AnalyticsPayload) -> Int?) {

    suspend fun report(payload: AnalyticsPayload): Int? {
        val first = send(payload)
        if (first != null && first != RETRYABLE_CODE) return first
        return send(payload)
    }

    private companion object {
        const val RETRYABLE_CODE = 500
    }
}
