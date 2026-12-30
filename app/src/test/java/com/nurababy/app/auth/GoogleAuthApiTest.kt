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

    @Test
    fun parsesSuccessfulExchangeResponse() {
        val body = """{"code":0,"msg":"ok","data":{"uid":"109160147837491159630","sessionToken":"Zs5lBO_9CSX1P3iDSh1zFMrhzvXd3_oN8yO__Ib92TY","expiresAt":1798703410679}}"""
        val result = parseExchangeResponse(body)
        assertTrue(result is AuthExchangeResult.Success)
        result as AuthExchangeResult.Success
        assertEquals("109160147837491159630", result.uid)
        assertEquals("Zs5lBO_9CSX1P3iDSh1zFMrhzvXd3_oN8yO__Ib92TY", result.sessionToken)
        assertEquals(1798703410679L, result.expiresAt)
    }

    @Test
    fun mapsErrorCodeToFailedWithReason() {
        val body = """{"code":401,"msg":"audience mismatch","data":null}"""
        val result = parseExchangeResponse(body)
        assertTrue(result is AuthExchangeResult.Failed)
        assertEquals("audience mismatch", (result as AuthExchangeResult.Failed).reason)
    }

    @Test
    fun missingDataFieldsIsBadResponse() {
        val result = parseExchangeResponse("""{"code":0,"msg":"ok","data":null}""")
        assertTrue(result is AuthExchangeResult.Failed)
        assertEquals(OkHttpGoogleAuthApi.REASON_BAD_RESPONSE, (result as AuthExchangeResult.Failed).reason)
    }

    @Test
    fun malformedResponseIsBadResponse() {
        val result = parseExchangeResponse("not json at all")
        assertTrue(result is AuthExchangeResult.Failed)
        assertEquals(OkHttpGoogleAuthApi.REASON_BAD_RESPONSE, (result as AuthExchangeResult.Failed).reason)
    }

    @Test
    fun escapesJsonValueForTokenBody() {
        assertEquals("a\\\"b", OkHttpGoogleAuthApi.escapeJsonValue("a\"b"))
        assertEquals("a\\\\b", OkHttpGoogleAuthApi.escapeJsonValue("a\\b"))
        assertEquals("plain-token", OkHttpGoogleAuthApi.escapeJsonValue("plain-token"))
    }

    @Test
    fun configuredApiDetectsBlankBaseUrl() = runBlocking {
        assertFalse(OkHttpGoogleAuthApi("").isConfigured)
        assertTrue(OkHttpGoogleAuthApi("https://nurababy.sharkai.club").isConfigured)
    }

    @Test
    fun blankTokenFailsWithoutNetwork() = runBlocking {
        val api = OkHttpGoogleAuthApi("https://nurababy.sharkai.club")
        val result = api.exchange("   ")
        assertTrue(result is AuthExchangeResult.Failed)
        assertEquals(OkHttpGoogleAuthApi.REASON_MISSING_TOKEN, (result as AuthExchangeResult.Failed).reason)
    }
}