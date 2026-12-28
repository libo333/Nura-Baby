package com.nurababy.app.ui

import com.nurababy.app.data.RecordSource
import com.nurababy.app.data.SleepRecordEntity
import com.nurababy.app.data.SleepType
import com.nurababy.app.data.SyncState
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattersTest {

    private fun sleepRecord(
        id: String,
        startedAt: Long,
        endedAt: Long?,
        type: SleepType = SleepType.NAP
    ): SleepRecordEntity =
        SleepRecordEntity(
            id = id,
            babyId = "baby",
            type = type,
            startedAt = startedAt,
            endedAt = endedAt,
            source = RecordSource.MANUAL,
            note = null,
            isDeleted = false,
            createdAt = startedAt,
            updatedAt = endedAt ?: startedAt,
            syncState = SyncState.PENDING
        )

    private fun withDefaultTimeZone(zoneId: String, block: (ZoneId) -> Unit) {
        val originalTimeZone = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone(zoneId))
            block(ZoneId.of(zoneId))
        } finally {
            TimeZone.setDefault(originalTimeZone)
        }
    }

    private fun ZoneId.epochMillisOf(dateTime: LocalDateTime): Long =
        dateTime.atZone(this).toInstant().toEpochMilli()

    @Test
    fun todaySleepIncludesOnlyTheLocalDayPortionOfAnOvernightRecord() {
        withDefaultTimeZone("UTC") { zone ->
            val todayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
            val record = sleepRecord(
                id = "overnight",
                startedAt = todayStart - 60 * 60 * 1_000,
                endedAt = todayStart + 60 * 60 * 1_000
            )

            assertEquals(
                60 * 60 * 1_000L,
                calculateTodaySleep(listOf(record), todayStart + 2 * 60 * 60 * 1_000)
            )
        }
    }

    @Test
    fun todaySleepSumsEveryRecordInsideToday() {
        withDefaultTimeZone("UTC") { zone ->
            val todayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
            val morningNap = sleepRecord(
                id = "morning",
                startedAt = todayStart + 60 * 60 * 1_000,
                endedAt = todayStart + 90 * 60 * 1_000
            )
            val afternoonNap = sleepRecord(
                id = "afternoon",
                startedAt = todayStart + 4 * 60 * 60 * 1_000,
                endedAt = todayStart + 4 * 60 * 60 * 1_000 + 45 * 60 * 1_000
            )

            assertEquals(
                75 * 60 * 1_000L,
                calculateTodaySleep(listOf(morningNap, afternoonNap), todayStart + 12 * 60 * 60 * 1_000)
            )
        }
    }

    @Test
    fun recordsThatEndedBeforeTodayAreNotCounted() {
        withDefaultTimeZone("UTC") { zone ->
            val todayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
            val yesterday = sleepRecord(
                id = "yesterday",
                startedAt = todayStart - 3 * 60 * 60 * 1_000,
                endedAt = todayStart - 60 * 60 * 1_000
            )

            assertEquals(0L, calculateTodaySleep(listOf(yesterday), todayStart + 60_000))
        }
    }

    @Test
    fun runningRecordIsCountedUpToNow() {
        withDefaultTimeZone("UTC") { zone ->
            val todayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
            val running = sleepRecord(
                id = "running",
                startedAt = todayStart + 60 * 60 * 1_000,
                endedAt = null
            )

            assertEquals(
                30 * 60 * 1_000L,
                calculateTodaySleep(listOf(running), todayStart + 90 * 60 * 1_000)
            )
        }
    }

    @Test
    fun dayBoundaryFollowsTheProvidedNowInsteadOfTheDeviceClock() {
        withDefaultTimeZone("UTC") { zone ->
            val now = zone.epochMillisOf(LocalDateTime.of(2024, 3, 10, 10, 0))
            val midnight = zone.epochMillisOf(LocalDateTime.of(2024, 3, 10, 0, 0))
            val overnight = sleepRecord(
                id = "overnight",
                startedAt = midnight - 60 * 60 * 1_000,
                endedAt = midnight + 60 * 60 * 1_000
            )

            assertEquals(60 * 60 * 1_000L, calculateTodaySleep(listOf(overnight), now))
        }
    }

    @Test
    fun dayBoundaryUsesTheDeviceTimeZone() {
        withDefaultTimeZone("Asia/Tokyo") { zone ->
            val now = zone.epochMillisOf(LocalDateTime.of(2024, 6, 1, 12, 0))
            val localMidnight = zone.epochMillisOf(LocalDateTime.of(2024, 6, 1, 0, 0))
            val overnight = sleepRecord(
                id = "overnight",
                startedAt = localMidnight - 2 * 60 * 60 * 1_000,
                endedAt = localMidnight + 2 * 60 * 60 * 1_000
            )

            assertEquals(2 * 60 * 60 * 1_000L, calculateTodaySleep(listOf(overnight), now))
        }
    }

    @Test
    fun nightWakePeriodsAreNotCountedAsSleep() {
        withDefaultTimeZone("UTC") { zone ->
            val todayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
            val nightSleep = sleepRecord(
                id = "night",
                startedAt = todayStart,
                endedAt = todayStart + 120 * 60 * 1_000,
                type = SleepType.NIGHT_SLEEP
            )
            val nightWake = sleepRecord(
                id = "wake",
                startedAt = todayStart + 120 * 60 * 1_000,
                endedAt = todayStart + 180 * 60 * 1_000,
                type = SleepType.NIGHT_WAKE
            )
            val nap = sleepRecord(
                id = "nap",
                startedAt = todayStart + 240 * 60 * 1_000,
                endedAt = todayStart + 300 * 60 * 1_000
            )

            assertEquals(
                180 * 60 * 1_000L,
                calculateTodaySleep(listOf(nightSleep, nightWake, nap), todayStart + 8 * 60 * 60 * 1_000)
            )
        }
    }

    @Test
    fun springForwardDayCountsRealElapsedTime() {
        withDefaultTimeZone("America/New_York") { zone ->
            // 2026-03-08: local clocks jump from 02:00 to 03:00.
            val start = zone.epochMillisOf(LocalDateTime.of(2026, 3, 8, 0, 0))
            val end = zone.epochMillisOf(LocalDateTime.of(2026, 3, 8, 4, 0))
            val now = zone.epochMillisOf(LocalDateTime.of(2026, 3, 8, 12, 0))
            val record = sleepRecord(id = "dst", startedAt = start, endedAt = end)

            assertEquals(3 * 60 * 60 * 1_000L, calculateTodaySleep(listOf(record), now))
        }
    }

    @Test
    fun fallBackDayCountsRealElapsedTime() {
        withDefaultTimeZone("America/New_York") { zone ->
            // 2026-11-01: local clocks repeat the 01:00-02:00 hour.
            val start = zone.epochMillisOf(LocalDateTime.of(2026, 11, 1, 0, 0))
            val end = zone.epochMillisOf(LocalDateTime.of(2026, 11, 1, 4, 0))
            val now = zone.epochMillisOf(LocalDateTime.of(2026, 11, 1, 12, 0))
            val record = sleepRecord(id = "dst", startedAt = start, endedAt = end)

            assertEquals(5 * 60 * 60 * 1_000L, calculateTodaySleep(listOf(record), now))
        }
    }

    @Test
    fun dateAndTimeLabelsStayEnglishOnANonEnglishDevice() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.SIMPLIFIED_CHINESE)
            assertEquals("Jan 1, 2026", formatBirthDate("2026-01-01"))
            withDefaultTimeZone("UTC") { zone ->
                val millis = zone.epochMillisOf(LocalDateTime.of(2026, 12, 28, 14, 30))
                val time = millis.toClockTime()
                assertTrue(time.contains("M"))
                assertFalse(time.contains('午'))
                val date = millis.toDateLabel()
                assertTrue(date.contains("2026"))
                assertFalse(date.contains('年'))
            }
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun formatDurationShowsHoursAndMinutes() {
        assertEquals("1h 30min", formatDuration(90 * 60 * 1_000L))
        assertEquals("2h 0min", formatDuration(120 * 60 * 1_000L))
        assertEquals("45min", formatDuration(45 * 60 * 1_000L))
        assertEquals("0min", formatDuration(-5_000L))
    }

    @Test
    fun babyAgeLabelUsesYearsMonthsAndDays() {
        assertEquals("2y 3mo", babyAgeLabel("2024-09-15", LocalDate.of(2026, 12, 27)))
        assertEquals("11mo", babyAgeLabel("2026-01-15", LocalDate.of(2026, 12, 27)))
        assertEquals("12 days", babyAgeLabel("2026-12-15", LocalDate.of(2026, 12, 27)))
        assertEquals("0 days", babyAgeLabel("2026-12-27", LocalDate.of(2026, 12, 27)))
    }
}
