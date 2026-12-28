package com.nurababy.app.data

import androidx.room.withTransaction
import java.util.UUID
import kotlinx.coroutines.flow.Flow

/** Feeding and care records (development doc 6.3). */
class CareRepository(private val database: AppDatabase) {
    private val careDao = database.careRecordDao()
    private val babyDao = database.babyDao()

    fun observeRecords(): Flow<List<CareRecordEntity>> = careDao.observeAll()

    suspend fun addCare(
        babyId: String,
        type: CareType,
        at: Long,
        value: Double?,
        unit: String?,
        note: String?
    ) {
        database.withTransaction {
            if (babyDao.getBaby()?.id != babyId) throw AppException(AppError.BABY_PROFILE_MISSING)
            val now = System.currentTimeMillis()
            if (at > now) throw AppException(AppError.CARE_TIME_IN_FUTURE)
            if (value != null && value < 0.0) throw AppException(AppError.CARE_VALUE_INVALID)

            careDao.insert(
                CareRecordEntity(
                    id = UUID.randomUUID().toString(),
                    babyId = babyId,
                    type = type,
                    startedAt = at,
                    endedAt = at,
                    value = value,
                    unit = unit?.trim()?.takeIf { it.isNotEmpty() },
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                    isDeleted = false,
                    createdAt = now,
                    updatedAt = now,
                    syncState = SyncState.PENDING
                )
            )
        }
    }

    suspend fun deleteCare(recordId: String) {
        database.withTransaction {
            val record = careDao.getById(recordId)
            if (record == null || record.isDeleted) throw AppException(AppError.RECORD_NOT_FOUND)
            careDao.setDeleted(recordId, true, System.currentTimeMillis())
        }
    }

    suspend fun restoreCare(recordId: String) {
        database.withTransaction {
            val record = careDao.getById(recordId)
            if (record == null || !record.isDeleted) throw AppException(AppError.RECORD_NOT_FOUND)
            careDao.update(
                record.copy(
                    isDeleted = false,
                    updatedAt = System.currentTimeMillis(),
                    syncState = SyncState.PENDING
                )
            )
        }
    }
}
