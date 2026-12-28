package com.nurababy.app.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyticsPayloadTest {

    @Test
    fun payloadSerializesTheSevenContractFields() {
        val payload = AnalyticsPayload.create(
            app = "com.nurababy.app",
            event = AnalyticsEvent.ACTIVE,
            eid = "eid-1",
            aid = "aid-1",
            uid = "1000231",
            name = "should be dropped",
            ts = 1766035000000
        )

        val json = payload.toJson()
        assertTrue(json.contains("\"app\":\"com.nurababy.app\""))
        assertTrue(json.contains("\"event\":\"active\""))
        assertTrue(json.contains("\"eid\":\"eid-1\""))
        assertTrue(json.contains("\"aid\":\"aid-1\""))
        assertTrue(json.contains("\"uid\":\"1000231\""))
        assertTrue(json.contains("\"name\":\"\""))
        assertTrue(json.contains("\"ts\":1766035000000"))
    }

    @Test
    fun registerKeepsANameUpToSixtyFourCharacters() {
        val payload = AnalyticsPayload.create(
            app = "com.nurababy.app",
            event = AnalyticsEvent.REGISTER,
            eid = "eid-1",
            aid = "aid-1",
            uid = "1000231",
            name = "x".repeat(80),
            ts = 1
        )

        assertEquals(64, payload.name.length)
        assertEquals("register", payload.event)
    }

    @Test
    fun jsonSpecialCharactersAreEscaped() {
        val payload = AnalyticsPayload(
            app = "com.nurababy.app",
            event = "register",
            eid = "e",
            aid = "a",
            uid = "u",
            name = "a\"b\\c\nd",
            ts = 1
        )

        assertTrue(payload.toJson().contains("\"name\":\"a\\\"b\\\\c\\nd\""))
    }

    @Test
    fun responseCodeIsParsedFromTheEnvelope() {
        assertEquals(0, parseResponseCode("""{"code":0,"msg":"ok","data":null}""")!!)
        assertEquals(401, parseResponseCode("""{"code":401,"msg":"bad track key"}""")!!)
        assertEquals(500, parseResponseCode("""{"code": 500, "msg":"server error"}""")!!)
        assertNull(parseResponseCode(""))
        assertNull(parseResponseCode("not json"))
    }
}
