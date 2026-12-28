package com.nurababy.app.ui

import com.nurababy.app.data.RecordSource
import com.nurababy.app.data.SleepRecordEntity
import com.nurababy.app.data.SleepType
import com.nurababy.app.data.SyncState
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTrendsTest {
    private val zone = ZoneId.of("UTC")

    private fun epoch(dateTime: LocalDateTime): Long =
        dateTime.atZone(zone).toInstant().toEpochMilli()

    private fun record(
        id: String,
        start: LocalDateTime,
        end: LocalDateTime?,
        type: SleepType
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

    private val days = listOf(LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 27))

    @Test
    fun overnightSleepIsSplitAcrossBothDays() {
        val night = record(
            "night",
            LocalDateTime.of(2026, 12, 26, 22, 0),
            LocalDateTime.of(2026, 12, 27, 6, 0),
            SleepType.NIGHT_SLEEP
        )
        val now = epoch(LocalDateTime.of(2026, 12, 27, 12, 0))

        val summaries = dailySummaries(listOf(night), days, now, zone)

        assertEquals(120, summaries[0].sleepMinutes)
        assertEquals(360, summaries[1].sleepMinutes)
        assertEquals(120, summaries[0].nightSleepMinutes)
        assertEquals(360, summaries[1].nightSleepMinutes)
    }

    @Test
    fun nightWakeIsCountedButNotAddedToSleep() {
        val night = record(
            "night",
            LocalDateTime.of(2026, 12, 27, 0, 0),
            LocalDateTime.of(2026, 12, 27, 2, 0),
            SleepType.NIGHT_SLEEP
        )
        val wake = record(
            "wake",
            LocalDateTime.of(2026, 12, 27, 2, 0),
            LocalDateTime.of(2026, 12, 27, 3, 0),
            SleepType.NIGHT_WAKE
        )
        val now = epoch(LocalDateTime.of(2026, 12, 27, 12, 0))

        val summary = dailySummaries(listOf(night, wake), days, now, zone)[1]

        assertEquals(120, summary.sleepMinutes)
        assertEquals(120, summary.nightSleepMinutes)
        assertEquals(1, summary.nightWakeCount)
        assertEquals(0, summary.napCount)
    }

    @Test
    fun napsAreCountedOnTheDayTheyStart() {
        val nap = record(
            "nap",
            LocalDateTime.of(2026, 12, 26, 10, 0),
            LocalDateTime.of(2026, 12, 26, 11, 0),
            SleepType.NAP
        )
        val now = epoch(LocalDateTime.of(2026, 12, 27, 12, 0))

        val summaries = dailySummaries(listOf(nap), days, now, zone)

        assertEquals(1, summaries[0].napCount)
        assertEquals(60, summaries[0].sleepMinutes)
        assertEquals(0, summaries[1].napCount)
        assertEquals(0, summaries[1].sleepMinutes)
    }

    @Test
    fun runningRecordCountsUpToNow() {
        val running = record(
            "running",
            LocalDateTime.of(2026, 12, 27, 22, 0),
            null,
            SleepType.NIGHT_SLEEP
        )
        val now = epoch(LocalDateTime.of(2026, 12, 27, 23, 30))

        val summary = dailySummaries(listOf(running), listOf(LocalDate.of(2026, 12, 27)), now, zone)[0]

        assertEquals(90, summary.sleepMinutes)
    }

    @Test
    fun invalidRecordsAreSkipped() {
        val broken = record(
            "broken",
            LocalDateTime.of(2026, 12, 27, 11, 0),
            LocalDateTime.of(2026, 12, 27, 10, 0),
            SleepType.NAP
        )
        val now = epoch(LocalDateTime.of(2026, 12, 27, 12, 0))

        val summary = dailySummaries(listOf(broken), days, now, zone)[1]

        assertEquals(0, summary.sleepMinutes)
        assertEquals(0, summary.napCount)
    }

    @Test
    fun lastDaysEndsWithToday() {
        val today = LocalDate.of(2026, 12, 27)
        val week = lastDays(today, TrendRange.WEEK.days)
        assertEquals(7, week.size)
        assertEquals(LocalDate.of(2026, 12, 21), week.first())
        assertEquals(today, week.last())

        val month = lastDays(today, TrendRange.MONTH.days)
        assertEquals(30, month.size)
        assertEquals(LocalDate.of(2026, 11, 28), month.first())
    }
}
