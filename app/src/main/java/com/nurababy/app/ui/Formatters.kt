package com.nurababy.app.ui

import com.nurababy.app.data.SleepRecordEntity
import com.nurababy.app.data.SleepType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import java.time.format.FormatStyle
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The app ships in English only (development doc 5.1), so every date and time label is formatted
 * with this locale instead of the device locale.
 */
internal val APP_LOCALE: Locale = Locale.ENGLISH

val inputDateTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT)

fun Long.toLocalDateTimeInput(): String =
    LocalDateTime.ofInstant(Instant.ofEpochMilli(this), ZoneId.systemDefault())
        .format(inputDateTimeFormatter)

fun Long.toClockTime(): String =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(APP_LOCALE))

fun Long.toDateLabel(): String =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(APP_LOCALE))

fun LocalDate.toDateLabel(): String =
    format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(APP_LOCALE))

fun formatBirthDate(birthDate: String): String =
    LocalDate.parse(birthDate)
        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(APP_LOCALE))

fun formatDuration(milliseconds: Long): String {
    val totalMinutes = (milliseconds.coerceAtLeast(0) / 60_000)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}h ${minutes}min" else "${minutes}min"
}

/** Formats a sync timestamp for the profile screen ("2026-12-30 17:45"). */
fun formatSyncTime(epochMillis: Long): String = epochMillis.toLocalDateTimeInput()

fun calculateTodaySleep(records: List<SleepRecordEntity>, now: Long): Long {
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
    val tomorrowStart = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return records
        .filter { it.type != SleepType.NIGHT_WAKE }
        .sumOf { record ->
            val end = record.endedAt ?: now
            (minOf(end, tomorrowStart) - maxOf(record.startedAt, todayStart)).coerceAtLeast(0)
        }
}

fun babyAgeLabel(birthDate: String, today: LocalDate = LocalDate.now()): String {
    val age = Period.between(LocalDate.parse(birthDate), today)
    return when {
        age.years > 0 -> "${age.years}y ${age.months}mo"
        age.months > 0 -> "${age.months}mo"
        else -> "${age.days.coerceAtLeast(0)} days"
    }
}

/** Formats a care amount without a trailing ".0" for whole numbers (120.0 -> "120"). */
fun formatCareValue(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
