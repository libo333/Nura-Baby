package com.nurababy.app.ui

import com.nurababy.app.data.CareRecordEntity
import com.nurababy.app.data.SleepRecordEntity
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

fun Long.toLocalDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

/** True when the record covers any part of [day] in [zone]. Open records cover from their start on. */
fun SleepRecordEntity.coversDay(day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val end = endedAt ?: Long.MAX_VALUE
    return startedAt < dayEnd && end > dayStart
}

fun recordsForDay(
    records: List<SleepRecordEntity>,
    day: LocalDate,
    zone: ZoneId = ZoneId.systemDefault()
): List<SleepRecordEntity> = records.filter { it.coversDay(day, zone) }

/** Every local day that contains at least part of a record, used to mark the calendar. */
fun daysWithRecords(
    records: List<SleepRecordEntity>,
    zone: ZoneId = ZoneId.systemDefault()
): Set<LocalDate> {
    val days = mutableSetOf<LocalDate>()
    records.forEach { record ->
        val first = record.startedAt.toLocalDate(zone)
        val last = (record.endedAt ?: record.startedAt).toLocalDate(zone)
        var day = first
        var guard = 0
        while (!day.isAfter(last) && guard < MAX_DAYS_PER_RECORD) {
            days += day
            day = day.plusDays(1)
            guard++
        }
    }
    return days
}

private const val MAX_DAYS_PER_RECORD = 400

fun careRecordsForDay(
    records: List<CareRecordEntity>,
    day: LocalDate,
    zone: ZoneId = ZoneId.systemDefault()
): List<CareRecordEntity> = records.filter { it.startedAt.toLocalDate(zone) == day }

/** Calendar rows for [month], Monday first. Cells outside the month are null. */
fun monthRows(month: YearMonth): List<List<LocalDate?>> {
    val leading = month.atDay(1).dayOfWeek.value - 1
    val cells = ArrayList<LocalDate?>(leading + month.lengthOfMonth())
    repeat(leading) { cells += null }
    for (dayOfMonth in 1..month.lengthOfMonth()) {
        cells += month.atDay(dayOfMonth)
    }
    while (cells.size % 7 != 0) {
        cells += null
    }
    return cells.chunked(7)
}
