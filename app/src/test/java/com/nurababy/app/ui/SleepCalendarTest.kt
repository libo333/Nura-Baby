package com.nurababy.app.ui

import com.nurababy.app.data.RecordSource
import com.nurababy.app.data.SleepRecordEntity
import com.nurababy.app.data.SleepType
import com.nurababy.app.data.SyncState
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepCalendarTest {
    private val zone = ZoneId.of("UTC")

    private fun epoch(dateTime: LocalDateTime): Long =
        dateTime.atZone(zone).toInstant().toEpochMilli()

    private fun record(
        id: String,
        start: LocalDateTime,
        end: LocalDateTime?,
        type: SleepType = SleepType.NIGHT_SLEEP
    ): SleepRecordEntity = SleepRecordEntity(
        id = id,
        babyId = "baby",
        type = type,
        startedAt = epoch(start),
        endedAt = end?.let { epoch(it) },
        source = RecordSource.TIMER,
        note = null,
        isDeleted = false,
        createdAt = epoch(start),
        updatedAt = end?.let { epoch(it) } ?: epoch(start),
        syncState = SyncState.PENDING
    )

    private fun recordAt(
        id: String,
        startedAt: Long,
        endedAt: Long?,
        type: SleepType = SleepType.NIGHT_SLEEP
    ): SleepRecordEntity = SleepRecordEntity(
        id = id,
        babyId = "baby",
        type = type,
        startedAt = startedAt,
        endedAt = endedAt,
        source = RecordSource.TIMER,
        note = null,
        isDeleted = false,
        createdAt = startedAt,
        updatedAt = endedAt ?: startedAt,
        syncState = SyncState.PENDING
    )

    @Test
    fun daylightSavingBoundaryUsesLocalMidnight() {
        val newYork = ZoneId.of("America/New_York")
        val start = LocalDateTime.of(2026, 3, 8, 0, 0).atZone(newYork).toInstant().toEpochMilli()
        val end = LocalDateTime.of(2026, 3, 8, 4, 0).atZone(newYork).toInstant().toEpochMilli()
        val record = recordAt("dst", start, end)

        assertEquals(
            listOf("dst"),
            recordsForDay(listOf(record), LocalDate.of(2026, 3, 8), newYork).map { it.id }
        )
        assertTrue(recordsForDay(listOf(record), LocalDate.of(2026, 3, 7), newYork).isEmpty())
        assertEquals(setOf(LocalDate.of(2026, 3, 8)), daysWithRecords(listOf(record), newYork))
    }

    @Test
    fun overnightRecordAppearsOnBothDays() {
        val overnight = record(
            "overnight",
            LocalDateTime.of(2026, 12, 27, 22, 0),
            LocalDateTime.of(2026, 12, 28, 6, 0)
        )
        val firstDay = LocalDate.of(2026, 12, 27)
        val secondDay = LocalDate.of(2026, 12, 28)

        assertEquals(listOf("overnight"), recordsForDay(listOf(overnight), firstDay, zone).map { it.id })
        assertEquals(listOf("overnight"), recordsForDay(listOf(overnight), secondDay, zone).map { it.id })
        assertEquals(setOf(firstDay, secondDay), daysWithRecords(listOf(overnight), zone))
    }

    @Test
    fun recordsAreFilteredByDay() {
        val nap = record(
            "nap",
            LocalDateTime.of(2026, 12, 27, 10, 0),
            LocalDateTime.of(2026, 12, 27, 11, 0),
            SleepType.NAP
        )
        val otherDay = record(
            "other",
            LocalDateTime.of(2026, 12, 25, 10, 0),
            LocalDateTime.of(2026, 12, 25, 11, 0),
            SleepType.NAP
        )

        assertEquals(
            listOf("nap"),
            recordsForDay(listOf(nap, otherDay), LocalDate.of(2026, 12, 27), zone).map { it.id }
        )
        assertTrue(recordsForDay(listOf(nap, otherDay), LocalDate.of(2026, 12, 26), zone).isEmpty())
    }

    @Test
    fun runningRecordCoversTheDayItStarted() {
        val running = record("running", LocalDateTime.of(2026, 12, 27, 23, 0), null)
        val startedDay = LocalDate.of(2026, 12, 27)

        assertEquals(listOf("running"), recordsForDay(listOf(running), startedDay, zone).map { it.id })
        assertTrue(recordsForDay(listOf(running), LocalDate.of(2026, 12, 26), zone).isEmpty())
        assertTrue(daysWithRecords(listOf(running), zone).contains(startedDay))
    }

    @Test
    fun nightWakeIsIncludedInTheCalendar() {
        val wake = record(
            "wake",
            LocalDateTime.of(2026, 12, 27, 2, 0),
            LocalDateTime.of(2026, 12, 27, 3, 0),
            SleepType.NIGHT_WAKE
        )
        assertEquals(
            listOf("wake"),
            recordsForDay(listOf(wake), LocalDate.of(2026, 12, 27), zone).map { it.id }
        )
    }

    @Test
    fun monthRowsStartOnMondayAndCoverEveryDay() {
        val month = YearMonth.of(2026, 12)
        val rows = monthRows(month)

        assertTrue(rows.all { it.size == 7 })
        val days = rows.flatten().filterNotNull()
        assertEquals(month.lengthOfMonth(), days.size)
        assertEquals((1..month.lengthOfMonth()).toList(), days.map { it.dayOfMonth })
        assertEquals(month.atDay(1).dayOfWeek.value - 1, rows.first().indexOfFirst { it != null })
        assertEquals(month.atDay(month.lengthOfMonth()), days.last())
    }

    @Test
    fun monthStartingOnMondayHasNoLeadingPadding() {
        val month = YearMonth.of(2026, 6)
        val rows = monthRows(month)

        assertEquals(1, rows.first().first()!!.dayOfMonth)
        assertTrue(rows.flatten().filterNotNull().size == month.lengthOfMonth())
    }
}
