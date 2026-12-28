package com.nurababy.app.analytics

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnalyticsReporterTest {
    private val payload = AnalyticsPayload(
        app = "com.nurababy.app",
        event = "active",
        eid = "eid-1",
        aid = "aid-1",
        uid = "",
        name = "",
        ts = 1
    )

    @Test
    fun successIsNotRetried() = runBlocking {
        val calls = mutableListOf<AnalyticsPayload>()
        val reporter = AnalyticsReporter { p -> calls += p; 0 }

        assertEquals(0, reporter.report(payload)!!)
        assertEquals(1, calls.size)
    }

    @Test
    fun networkFailureIsRetriedOnceWithTheSameEid() = runBlocking {
        val calls = mutableListOf<AnalyticsPayload>()
        val reporter = AnalyticsReporter { p -> calls += p; null }

        assertNull(reporter.report(payload))
        assertEquals(2, calls.size)
        assertEquals(calls[0].eid, calls[1].eid)
    }

    @Test
    fun serverErrorIsRetriedOnce() = runBlocking {
        val codes = ArrayDeque(listOf(500, 0))
        val reporter = AnalyticsReporter { codes.removeFirst() }

        assertEquals(0, reporter.report(payload)!!)
    }

    @Test
    fun badRequestAndUnauthorizedAreNotRetried() = runBlocking {
        listOf(400, 401).forEach { code ->
            var calls = 0
            val reporter = AnalyticsReporter { calls++; code }

            assertEquals(code, reporter.report(payload)!!)
            assertEquals(1, calls)
        }
    }
}
