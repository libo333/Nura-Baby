package com.nurababy.app.auth

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleAuthApiTest {

    @Test
    fun unconfiguredApiReportsUnavailable() = runBlocking {
        val api = UnconfiguredGoogleAuthApi()
        assertFalse(api.isConfigured)
        assertEquals(AuthExchangeResult.Unavailable, api.exchange("any-token"))
    }

    @Test
    fun successCarriesSessionTokenAndExpiry() {
        val result = AuthExchangeResult.Success(
            uid = "1099",
            sessionToken = "session-1",
            expiresAt = 1766035000000L
        )
        assertEquals("1099", result.uid)
        assertEquals("session-1", result.sessionToken)
        assertTrue(result.expiresAt == 1766035000000L)
    }

    @Test
    fun failedKeepsReason() {
        assertEquals("invalid_token", AuthExchangeResult.Failed("invalid_token").reason)
    }
}