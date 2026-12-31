package com.nurababy.app.prediction

import com.nurababy.app.data.SleepRecordEntity
import com.nurababy.app.data.SleepType
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId

/** Reference wake window for an age bracket (development doc 7.4). */
data class WakeWindow(val minMinutes: Int, val maxMinutes: Int)

enum class SuggestionConfidence { LOW, MEDIUM, HIGH }

/**
 * Next sleep suggestion produced by the rule engine. The window is always a range, never a
 * single point, and carries the rule version plus the data state used to build it.
 */
data class SleepSuggestion(
    val ruleVersion: String,
    val wakeWindow: WakeWindow,
    val awakeMinutes: Int?,
    val earliestStart: Long?,
    val latestStart: Long?,
    val confidence: SuggestionConfidence,
    val daysOfData: Int
)

/**
 * First version of the explainable rule engine (development doc 7.3/7.4): the wake window comes
 * from the age bracket, the window start is the last wake-up time. No AI is involved and the
 * result must never be presented as medical advice.
 */
object SleepPredictor {
    const val RULE_VERSION = "1.0"

    private const val DATA_WINDOW_DAYS = 7L
    private const val MAX_REFERENCE_AGE_MILLIS = 24 * 60 * 60 * 1000L

    fun wakeWindowForAge(totalMonths: Int): WakeWindow = when {
        totalMonths <= 3 -> WakeWindow(minMinutes = 45, maxMinutes = 90)
        totalMonths <= 6 -> WakeWindow(minMinutes = 90, maxMinutes = 150)
        totalMonths <= 12 -> WakeWindow(minMinutes = 120, maxMinutes = 180)
        totalMonths <= 24 -> WakeWindow(minMinutes = 150, maxMinutes = 300)
        else -> WakeWindow(minMinutes = 300, maxMinutes = 360)
    }

    fun totalMonths(birthDate: LocalDate, today: LocalDate): Int {
        val period = Period.between(birthDate, today)
        return (period.years * 12 + period.months).coerceAtLeast(0)
    }

    /**
     * Returns the next sleep window. The suggestion is always returned so the UI can show the
     * age based reference window even when there is not enough data yet (development doc 7.3).
     * While a sleep session is running there is nothing to suggest, so null is returned.
     */
    fun suggest(
        birthDate: LocalDate,
        records: List<SleepRecordEntity>,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): SleepSuggestion? {
        if (records.any { it.endedAt == null && it.type != SleepType.NIGHT_WAKE }) return null

        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val wakeWindow = wakeWindowForAge(totalMonths(birthDate, today))

        // Only completed records with a positive duration are valid data points.
        val completed = records.filter { record ->
            val end = record.endedAt
            end != null && end > record.startedAt
        }
        val firstDay = today.minusDays(DATA_WINDOW_DAYS - 1)
        val daysOfData = completed
            .map { record -> Instant.ofEpochMilli(record.startedAt).atZone(zone).toLocalDate() }
            .distinct()
            .count { day -> !day.isBefore(firstDay) && !day.isAfter(today) }

        val confidence = when {
            daysOfData >= DATA_WINDOW_DAYS -> SuggestionConfidence.HIGH
            daysOfData >= 2 -> SuggestionConfidence.MEDIUM
            else -> SuggestionConfidence.LOW
        }

        val lastWakeUp = completed.mapNotNull { it.endedAt }.maxOrNull()
        val reference = lastWakeUp?.takeIf { now - it in 0..MAX_REFERENCE_AGE_MILLIS }
        if (reference == null) {
            return SleepSuggestion(
                ruleVersion = RULE_VERSION,
                wakeWindow = wakeWindow,
                awakeMinutes = null,
                earliestStart = null,
                latestStart = null,
                confidence = SuggestionConfidence.LOW,
                daysOfData = daysOfData
            )
        }

        return SleepSuggestion(
            ruleVersion = RULE_VERSION,
            wakeWindow = wakeWindow,
            awakeMinutes = ((now - reference) / 60_000L).toInt(),
            earliestStart = reference + wakeWindow.minMinutes * 60_000L,
            latestStart = reference + wakeWindow.maxMinutes * 60_000L,
            confidence = confidence,
            daysOfData = daysOfData
        )
    }
}
