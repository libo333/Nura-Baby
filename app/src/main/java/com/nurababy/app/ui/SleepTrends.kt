package com.nurababy.app.ui

import com.nurababy.app.data.SleepRecordEntity
import com.nurababy.app.data.SleepType
import java.time.LocalDate
import java.time.ZoneId

enum class TrendRange(val days: Int) { WEEK(7), MONTH(30) }

data class DaySummary(
    val day: LocalDate,
    val sleepMinutes: Int,
    val nightSleepMinutes: Int,
    val napCount: Int,
    val nightWakeCount: Int
)

/** Consecutive days ending with [today], oldest first. */
fun lastDays(today: LocalDate, days: Int): List<LocalDate> =
    (days - 1 downTo 0).map { today.minusDays(it.toLong()) }

/**
 * Per-day totals for the given [days]. Sleep minutes only cover the part of a record that
 * overlaps that local day; nap and night wake counts use the day the record started.
 */
fun dailySummaries(
    records: List<SleepRecordEntity>,
    days: List<LocalDate>,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault()
): List<DaySummary> = days.map { day ->
    val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    var sleepMillis = 0L
    var nightSleepMillis = 0L
    var napCount = 0
    var nightWakeCount = 0

    records.forEach { record ->
        val end = record.endedAt ?: now
        if (end <= record.startedAt) return@forEach
        val overlap = (minOf(end, dayEnd) - maxOf(record.startedAt, dayStart)).coerceAtLeast(0)
        val startsToday = record.startedAt in dayStart until dayEnd
        when (record.type) {
            SleepType.NIGHT_WAKE -> if (startsToday) nightWakeCount++
            SleepType.NIGHT_SLEEP -> {
                sleepMillis += overlap
                nightSleepMillis += overlap
            }
            SleepType.NAP -> {
                sleepMillis += overlap
                if (startsToday) napCount++
            }
        }
    }

    DaySummary(
        day = day,
        sleepMinutes = (sleepMillis / 60_000L).toInt(),
        nightSleepMinutes = (nightSleepMillis / 60_000L).toInt(),
        napCount = napCount,
        nightWakeCount = nightWakeCount
    )
}
