package com.nurababy.app.data

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTypeTest {
    private val zone = ZoneId.of("UTC")

    private fun at(hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 6, 1, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun nightHoursDefaultToNightSleep() {
        assertEquals(SleepType.NIGHT_SLEEP, SleepType.defaultFor(at(19), zone))
        assertEquals(SleepType.NIGHT_SLEEP, SleepType.defaultFor(at(23, 30), zone))
        assertEquals(SleepType.NIGHT_SLEEP, SleepType.defaultFor(at(3), zone))
        assertEquals(SleepType.NIGHT_SLEEP, SleepType.defaultFor(at(5, 59), zone))
    }

    @Test
    fun dayHoursDefaultToNap() {
        assertEquals(SleepType.NAP, SleepType.defaultFor(at(6), zone))
        assertEquals(SleepType.NAP, SleepType.defaultFor(at(9, 15), zone))
        assertEquals(SleepType.NAP, SleepType.defaultFor(at(18, 59), zone))
    }
}
