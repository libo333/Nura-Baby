package com.nurababy.app.prediction

import com.nurababy.app.data.RecordSource
import com.nurababy.app.data.SleepRecordEntity
import com.nurababy.app.data.SleepType
import com.nurababy.app.data.SyncState
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SleepPredictorTest {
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

    /** Birth date that is exactly [months] months before 2026-12-27. */
    private fun monthsOld(months: Int): LocalDate =
        LocalDate.of(2026, 12, 27).minusMonths(months.toLong())

    @Test
    fun wakeWindowFollowsTheAgeTable() {
        assertEquals(WakeWindow(45, 90), SleepPredictor.wakeWindowForAge(0))
        assertEquals(WakeWindow(45, 90), SleepPredictor.wakeWindowForAge(3))
        assertEquals(WakeWindow(90, 150), SleepPredictor.wakeWindowForAge(4))
        assertEquals(WakeWindow(90, 150), SleepPredictor.wakeWindowForAge(6))
        assertEquals(WakeWindow(120, 180), SleepPredictor.wakeWindowForAge(7))
        assertEquals(WakeWindow(120, 180), SleepPredictor.wakeWindowForAge(12))
        assertEquals(WakeWindow(150, 300), SleepPredictor.wakeWindowForAge(13))
        assertEquals(WakeWindow(150, 300), SleepPredictor.wakeWindowForAge(24))
        assertEquals(WakeWindow(300, 360), SleepPredictor.wakeWindowForAge(25))
    }

    @Test
    fun totalMonthsCountsWholeMonths() {
        val today = LocalDate.of(2026, 12, 27)
        assertEquals(0, SleepPredictor.totalMonths(LocalDate.of(2026, 12, 20), today))
        assertEquals(5, SleepPredictor.totalMonths(LocalDate.of(2026, 7, 27), today))
        assertEquals(14, SleepPredictor.totalMonths(LocalDate.of(2025, 10, 27), today))
    }

    @Test
    fun suggestionStartsTheAgeWindowAfterTheLastWakeUp() {
        val nap = record(
            "nap",
            LocalDateTime.of(2026, 12, 27, 11, 0),
            LocalDateTime.of(2026, 12, 27, 12, 0),
            SleepType.NAP
        )
        val now = epoch(LocalDateTime.of(2026, 12, 27, 13, 0))

        val suggestion = SleepPredictor.suggest(monthsOld(5), listOf(nap), now, zone)!!

        assertEquals(SleepPredictor.RULE_VERSION, suggestion.ruleVersion)
        assertEquals(WakeWindow(90, 150), suggestion.wakeWindow)
        assertEquals(60, suggestion.awakeMinutes)
        assertEquals(epoch(LocalDateTime.of(2026, 12, 27, 13, 30)), suggestion.earliestStart)
        assertEquals(epoch(LocalDateTime.of(2026, 12, 27, 14, 30)), suggestion.latestStart)
        assertEquals(SuggestionConfidence.LOW, suggestion.confidence)
        assertEquals(1, suggestion.daysOfData)
    }

    @Test
    fun noRecordsFallsBackToTheAgeRangeOnly() {
        val suggestion = SleepPredictor.suggest(
            monthsOld(2),
            emptyList(),
            epoch(LocalDateTime.of(2026, 12, 27, 10, 0)),
            zone
        )!!

        assertEquals(WakeWindow(45, 90), suggestion.wakeWindow)
        assertNull(suggestion.awakeMinutes)
        assertNull(suggestion.earliestStart)
        assertNull(suggestion.latestStart)
        assertEquals(SuggestionConfidence.LOW, suggestion.confidence)
        assertEquals(0, suggestion.daysOfData)
    }

    @Test
    fun sleepingNowProducesNoSuggestion() {
        val nap = record("nap", LocalDateTime.of(2026, 12, 27, 11, 0), null, SleepType.NAP)

        assertNull(
            SleepPredictor.suggest(
                monthsOld(5),
                listOf(nap),
                epoch(LocalDateTime.of(2026, 12, 27, 13, 0)),
                zone
            )
        )
    }

    @Test
    fun nightWakeInProgressUsesTheSleepEndAsWakeUp() {
        val night = record(
            "night",
            LocalDateTime.of(2026, 12, 27, 3, 0),
            LocalDateTime.of(2026, 12, 27, 12, 0)
        )
        val wake = record(
            "wake",
            LocalDateTime.of(2026, 12, 27, 12, 0),
            null,
            SleepType.NIGHT_WAKE
        )

        val suggestion = SleepPredictor.suggest(
            monthsOld(5),
            listOf(night, wake),
            epoch(LocalDateTime.of(2026, 12, 27, 12, 45)),
            zone
        )!!

        assertEquals(45, suggestion.awakeMinutes)
        assertEquals(epoch(LocalDateTime.of(2026, 12, 27, 13, 30)), suggestion.earliestStart)
    }

    @Test
    fun confidenceGrowsWithTheNumberOfRecordedDays() {
        fun napOn(day: Int) = record(
            "nap-$day",
            LocalDateTime.of(2026, 12, day, 10, 0),
            LocalDateTime.of(2026, 12, day, 11, 0),
            SleepType.NAP
        )

        val threeDays = (24..26).map(::napOn)
        val medium = SleepPredictor.suggest(
            monthsOld(5),
            threeDays,
            epoch(LocalDateTime.of(2026, 12, 26, 12, 0)),
            zone
        )!!
        assertEquals(SuggestionConfidence.MEDIUM, medium.confidence)
        assertEquals(3, medium.daysOfData)
        assertNotNull(medium.earliestStart)

        val sevenDays = (21..27).map(::napOn)
        val high = SleepPredictor.suggest(
            monthsOld(5),
            sevenDays,
            epoch(LocalDateTime.of(2026, 12, 27, 12, 0)),
            zone
        )!!
        assertEquals(SuggestionConfidence.HIGH, high.confidence)
        assertEquals(7, high.daysOfData)

        val oldDays = (10..16).map(::napOn)
        val none = SleepPredictor.suggest(
            monthsOld(5),
            oldDays,
            epoch(LocalDateTime.of(2026, 12, 27, 12, 0)),
            zone
        )!!
        assertEquals(0, none.daysOfData)
        assertEquals(SuggestionConfidence.LOW, none.confidence)
    }

    @Test
    fun staleReferenceFallsBackToTheAgeRangeOnly() {
        val oldNap = record(
            "old",
            LocalDateTime.of(2026, 12, 25, 10, 0),
            LocalDateTime.of(2026, 12, 25, 11, 0),
            SleepType.NAP
        )

        val suggestion = SleepPredictor.suggest(
            monthsOld(5),
            listOf(oldNap),
            epoch(LocalDateTime.of(2026, 12, 27, 10, 0)),
            zone
        )!!

        assertNull(suggestion.awakeMinutes)
        assertNull(suggestion.earliestStart)
        assertNull(suggestion.latestStart)
    }

    @Test
    fun invalidRecordsAreIgnored() {
        val broken = record(
            "broken",
            LocalDateTime.of(2026, 12, 27, 11, 0),
            LocalDateTime.of(2026, 12, 27, 10, 0),
            SleepType.NAP
        )

        val suggestion = SleepPredictor.suggest(
            monthsOld(5),
            listOf(broken),
            epoch(LocalDateTime.of(2026, 12, 27, 13, 0)),
            zone
        )!!

        assertEquals(0, suggestion.daysOfData)
        assertNull(suggestion.awakeMinutes)
    }
}
