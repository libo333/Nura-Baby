package com.nurababy.app.ui

import com.nurababy.app.data.CareRecordEntity
import com.nurababy.app.data.CareType
import com.nurababy.app.data.SyncState
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class CareRecordsTest {
    private val zone = ZoneId.of("UTC")

    private fun care(
        id: String,
        at: LocalDateTime,
        type: CareType = CareType.FEEDING
    ): CareRecordEntity {
        val millis = at.atZone(zone).toInstant().toEpochMilli()
        return CareRecordEntity(
            id = id,
            babyId = "baby",
            type = type,
            startedAt = millis,
            endedAt = millis,
            value = null,
            unit = null,
            note = null,
            isDeleted = false,
            createdAt = 0,
            updatedAt = 0,
            syncState = SyncState.PENDING
        )
    }

    @Test
    fun careRecordsAreFilteredByStartDay() {
        val records = listOf(
            care("today", LocalDateTime.of(2026, 12, 27, 9, 0)),
            care("yesterday", LocalDateTime.of(2026, 12, 26, 23, 0))
        )

        assertEquals(
            listOf("today"),
            careRecordsForDay(records, LocalDate.of(2026, 12, 27), zone).map { it.id }
        )
    }

    @Test
    fun careValueIsFormattedWithoutTrailingZero() {
        assertEquals("120", formatCareValue(120.0))
        assertEquals("36.5", formatCareValue(36.5))
        assertEquals("0", formatCareValue(0.0))
    }

    @Test
    fun eachCareTypeHasADefaultUnit() {
        assertEquals("ml", CareType.FEEDING.defaultUnit())
        assertEquals("", CareType.DIAPER.defaultUnit())
        assertEquals("g", CareType.SOLID_FOOD.defaultUnit())
        assertEquals("°C", CareType.TEMPERATURE.defaultUnit())
        assertEquals("mg", CareType.MEDICATION.defaultUnit())
    }
}
