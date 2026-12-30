package com.nurababy.app.data.sync

import com.nurababy.app.data.BabyEntity
import com.nurababy.app.data.BabySex
import com.nurababy.app.data.CareRecordEntity
import com.nurababy.app.data.CareType
import com.nurababy.app.data.RecordSource
import com.nurababy.app.data.SleepRecordEntity
import com.nurababy.app.data.SleepType
import com.nurababy.app.data.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncJsonTest {

    private val baby = BabyEntity(
        id = "baby-1",
        ownerUid = "uid-1",
        name = "Mia",
        birthDate = "2026-01-01",
        sex = BabySex.FEMALE,
        profileImageUrl = null,
        createdAt = 1000,
        updatedAt = 2000,
        deletedAt = null
    )

    private val sleep = SleepRecordEntity(
        id = "sleep-1",
        babyId = "baby-1",
        type = SleepType.NAP,
        startedAt = 3000,
        endedAt = 4000,
        source = RecordSource.MANUAL,
        note = "good nap",
        isDeleted = false,
        createdAt = 3000,
        updatedAt = 3000,
        syncState = SyncState.PENDING
    )

    private val care = CareRecordEntity(
        id = "care-1",
        babyId = "baby-1",
        type = CareType.FEEDING,
        startedAt = 5000,
        endedAt = 5000,
        value = 120.5,
        unit = "ml",
        note = null,
        isDeleted = false,
        createdAt = 5000,
        updatedAt = 5000,
        syncState = SyncState.PENDING
    )

    @Test
    fun encodesPushRequestWithAllThreeArrays() {
        val json = SyncJson.encodePushRequest(SyncPushRequest(listOf(baby), listOf(sleep), listOf(care)))
        assertTrue(json.contains("\"babies\":["))
        assertTrue(json.contains("\"sleepRecords\":["))
        assertTrue(json.contains("\"careRecords\":["))
        assertTrue(json.contains("\"id\":\"baby-1\""))
        assertTrue(json.contains("\"name\":\"Mia\""))
        assertTrue(json.contains("\"type\":\"NAP\""))
        assertTrue(json.contains("\"value\":120.5"))
        assertTrue(json.contains("\"isDeleted\":false"))
        assertTrue(json.contains("\"deletedAt\":null"))
    }

    @Test
    fun escapesSpecialCharactersInStrings() {
        val tricky = baby.copy(name = "A \"quoted\" \\ name")
        val json = SyncJson.encodePushRequest(SyncPushRequest(listOf(tricky), emptyList(), emptyList()))
        assertTrue(json.contains("A \\\"quoted\\\" \\\\ name"))
    }

    @Test
    fun decodesPushResponseResults() {
        val body = """{"code":0,"msg":"ok","data":{"results":{"babies":[{"id":"b1","status":"applied","updatedAt":100}],"sleepRecords":[{"id":"s1","status":"conflict","updatedAt":200}],"careRecords":[]},"serverTime":999}}"""
        val response = SyncJson.decodePushResponse(body)
        assertNotNull(response)
        response!!
        assertEquals(999L, response.serverTime)
        assertEquals(1, response.results.babies.size)
        assertTrue(response.results.babies[0].applied)
        assertEquals("conflict", response.results.sleepRecords[0].status)
        assertFalse(response.results.sleepRecords[0].applied)
        assertTrue(response.results.careRecords.isEmpty())
    }

    @Test
    fun decodesPullResponseIntoEntities() {
        val body = """{"code":0,"msg":"ok","data":{"cursor":1234,"babies":[{"id":"b1","uid":"u1","name":"Mia","birthDate":"2026-01-01","sex":"FEMALE","profileImageUrl":null,"createdAt":1,"updatedAt":2,"deletedAt":null}],"sleepRecords":[{"id":"s1","uid":"u1","babyId":"b1","type":"NIGHT_SLEEP","startedAt":3,"endedAt":4,"source":"SYNC","note":null,"isDeleted":false,"createdAt":3,"updatedAt":4}],"careRecords":[{"id":"c1","uid":"u1","babyId":"b1","type":"FEEDING","startedAt":5,"endedAt":null,"value":120.5,"unit":"ml","note":null,"isDeleted":false,"createdAt":5,"updatedAt":6}]}}"""
        val response = SyncJson.decodePullResponse(body)
        assertNotNull(response)
        response!!
        assertEquals(1234L, response.cursor)
        assertEquals("Mia", response.babies[0].name)
        assertEquals(BabySex.FEMALE, response.babies[0].sex)
        assertEquals(SleepType.NIGHT_SLEEP, response.sleepRecords[0].type)
        assertEquals(SyncState.SYNCED, response.sleepRecords[0].syncState)
        assertEquals(120.5, response.careRecords[0].value!!, 0.001)
    }

    @Test
    fun malformedResponsesReturnNull() {
        assertEquals(null, SyncJson.decodePushResponse("not json"))
        assertEquals(null, SyncJson.decodePullResponse("{\"code\":0,\"data\":{}}"))
    }

    @Test
    fun emptyPushRequestIsDetected() {
        assertTrue(SyncPushRequest(emptyList(), emptyList(), emptyList()).isEmpty)
        assertFalse(SyncPushRequest(listOf(baby), emptyList(), emptyList()).isEmpty)
    }
}
