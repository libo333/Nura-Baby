package com.nurababy.app.data

object SleepRecordValidator {
    fun requireNoOverlap(
        startedAt: Long,
        endedAt: Long,
        records: List<SleepRecordEntity>,
        ignoredRecordId: String? = null
    ) {
        if (endedAt <= startedAt) throw AppException(AppError.END_NOT_AFTER_START)
        val overlaps = records.any { record ->
            record.id != ignoredRecordId &&
                startedAt < (record.endedAt ?: Long.MAX_VALUE) &&
                record.startedAt < endedAt
        }
        if (overlaps) throw AppException(AppError.OVERLAPS_EXISTING)
    }
}
