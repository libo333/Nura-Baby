package com.nurababy.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SleepRecordValidatorTest {
    private val existing = SleepRecordEntity(
        id = "existing",
        babyId = "baby",
        type = SleepType.NAP,
        startedAt = 1_000,
        endedAt = 2_000,
        source = RecordSource.MANUAL,
        note = null,
        isDeleted = false,
        createdAt = 1_000,
        updatedAt = 2_000,
        syncState = SyncState.PENDING
    )

    @Test
    fun adjacentSleepPeriodsAreAllowed() {
        SleepRecordValidator.requireNoOverlap(2_000, 3_000, listOf(existing))
    }

    @Test
    fun overlappingSleepPeriodsAreRejected() {
        val error = assertThrows(AppException::class.java) {
            SleepRecordValidator.requireNoOverlap(1_500, 2_500, listOf(existing))
        }
        assertEquals(AppError.OVERLAPS_EXISTING, error.error)
    }

    @Test
    fun endMustBeAfterStart() {
        val error = assertThrows(AppException::class.java) {
            SleepRecordValidator.requireNoOverlap(2_000, 2_000, emptyList())
        }
        assertEquals(AppError.END_NOT_AFTER_START, error.error)
    }

    @Test
    fun editingRecordDoesNotOverlapItself() {
        SleepRecordValidator.requireNoOverlap(
            1_200,
            2_200,
            listOf(existing),
            ignoredRecordId = existing.id
        )
    }

    @Test
    fun newPeriodStartingInsideARunningRecordIsRejected() {
        val running = existing.copy(id = "running", endedAt = null)
        val error = assertThrows(AppException::class.java) {
            SleepRecordValidator.requireNoOverlap(1_500, 2_500, listOf(running))
        }
        assertEquals(AppError.OVERLAPS_EXISTING, error.error)
    }

    @Test
    fun periodBeforeARunningRecordIsAllowed() {
        val running = existing.copy(id = "running", endedAt = null)
        SleepRecordValidator.requireNoOverlap(0, 1_000, listOf(running))
    }

    @Test
    fun timerStartCollidesWithAFutureManualRecord() {
        val future = existing.copy(id = "future", startedAt = 5_000, endedAt = 6_000)
        val error = assertThrows(AppException::class.java) {
            SleepRecordValidator.requireNoOverlap(4_000, Long.MAX_VALUE, listOf(future))
        }
        assertEquals(AppError.OVERLAPS_EXISTING, error.error)
    }
}
