package com.nurababy.app.data

import androidx.room.withTransaction
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow

class SleepRepository(private val database: AppDatabase) {
    private val babyDao = database.babyDao()
    private val sleepDao = database.sleepRecordDao()

    fun observeBaby(): Flow<BabyEntity?> = babyDao.observeBaby()

    fun observeRecords(): Flow<List<SleepRecordEntity>> = sleepDao.observeAll()

    suspend fun saveBaby(name: String, birthDate: LocalDate) {
        val cleanedName = name.trim()
        if (cleanedName.isEmpty()) throw AppException(AppError.NICKNAME_REQUIRED)
        if (cleanedName.length > MAX_NICKNAME_LENGTH) throw AppException(AppError.NICKNAME_TOO_LONG)
        if (birthDate.isAfter(LocalDate.now())) throw AppException(AppError.BIRTH_DATE_IN_FUTURE)

        database.withTransaction {
            val now = System.currentTimeMillis()
            val existing = babyDao.getBaby()
            babyDao.upsert(
                BabyEntity(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    ownerUid = existing?.ownerUid.orEmpty(),
                    name = cleanedName,
                    birthDate = birthDate.toString(),
                    sex = existing?.sex ?: BabySex.UNSPECIFIED,
                    profileImageUrl = existing?.profileImageUrl,
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                    deletedAt = null
                )
            )
        }
    }

    suspend fun startSleep(babyId: String) {
        database.withTransaction {
            if (babyDao.getBaby()?.id != babyId) throw AppException(AppError.BABY_PROFILE_MISSING)
            val now = System.currentTimeMillis()
            val open = sleepDao.getOpenRecord()
            if (open != null) {
                if (open.type != SleepType.NIGHT_WAKE) throw AppException(AppError.TIMER_ALREADY_RUNNING)
                if (now <= open.startedAt) throw AppException(AppError.CLOCK_BEFORE_START)
                // The baby fell asleep again: close the wake period and start a new sleep session.
                sleepDao.update(open.copy(endedAt = now, updatedAt = now, syncState = SyncState.PENDING))
            }
            SleepRecordValidator.requireNoOverlap(now, Long.MAX_VALUE, sleepDao.getAll())
            sleepDao.insert(
                SleepRecordEntity(
                    id = UUID.randomUUID().toString(),
                    babyId = babyId,
                    type = SleepType.defaultFor(now),
                    startedAt = now,
                    endedAt = null,
                    source = RecordSource.TIMER,
                    note = null,
                    isDeleted = false,
                    createdAt = now,
                    updatedAt = now,
                    syncState = SyncState.PENDING
                )
            )
        }
    }

    suspend fun endSleep() {
        database.withTransaction {
            val open = sleepDao.getOpenRecord() ?: throw AppException(AppError.NO_RUNNING_TIMER)
            if (open.type == SleepType.NIGHT_WAKE) throw AppException(AppError.NO_RUNNING_TIMER)
            val now = System.currentTimeMillis()
            if (now <= open.startedAt) throw AppException(AppError.CLOCK_BEFORE_START)
            sleepDao.update(open.copy(endedAt = now, updatedAt = now, syncState = SyncState.PENDING))
        }
    }

    /**
     * Night wake: the baby woke up during a sleep session. The running sleep ends at [now] and a
     * wake period starts; the next [startSleep] closes that wake period and starts a new sleep.
     */
    suspend fun startNightWake(babyId: String) {
        database.withTransaction {
            if (babyDao.getBaby()?.id != babyId) throw AppException(AppError.BABY_PROFILE_MISSING)
            val open = sleepDao.getOpenRecord() ?: throw AppException(AppError.NO_RUNNING_TIMER)
            if (open.type == SleepType.NIGHT_WAKE) throw AppException(AppError.WAKE_ALREADY_RUNNING)
            val now = System.currentTimeMillis()
            if (now <= open.startedAt) throw AppException(AppError.CLOCK_BEFORE_START)
            sleepDao.update(open.copy(endedAt = now, updatedAt = now, syncState = SyncState.PENDING))
            sleepDao.insert(
                SleepRecordEntity(
                    id = UUID.randomUUID().toString(),
                    babyId = babyId,
                    type = SleepType.NIGHT_WAKE,
                    startedAt = now,
                    endedAt = null,
                    source = RecordSource.TIMER,
                    note = null,
                    isDeleted = false,
                    createdAt = now,
                    updatedAt = now,
                    syncState = SyncState.PENDING
                )
            )
        }
    }

    suspend fun saveManualSleep(
        babyId: String,
        recordId: String?,
        startedAt: Long,
        endedAt: Long
    ) {
        database.withTransaction {
            if (babyDao.getBaby()?.id != babyId) throw AppException(AppError.BABY_PROFILE_MISSING)
            if (endedAt <= startedAt) throw AppException(AppError.END_NOT_AFTER_START)
            val now = System.currentTimeMillis()
            if (endedAt > now) throw AppException(AppError.END_IN_FUTURE)

            val existing = recordId?.let { sleepDao.getById(it) }
            if (recordId != null) {
                if (existing == null || existing.isDeleted) {
                    throw AppException(AppError.RECORD_NOT_FOUND)
                }
                if (existing.endedAt == null) throw AppException(AppError.RECORD_IS_RUNNING)
            }
            SleepRecordValidator.requireNoOverlap(
                startedAt,
                endedAt,
                sleepDao.getAll(),
                ignoredRecordId = recordId
            )

            if (existing == null) {
                sleepDao.insert(
                    SleepRecordEntity(
                        id = UUID.randomUUID().toString(),
                        babyId = babyId,
                        type = SleepType.defaultFor(startedAt),
                        startedAt = startedAt,
                        endedAt = endedAt,
                        source = RecordSource.MANUAL,
                        note = null,
                        isDeleted = false,
                        createdAt = now,
                        updatedAt = now,
                        syncState = SyncState.PENDING
                    )
                )
            } else {
                sleepDao.update(
                    existing.copy(
                        startedAt = startedAt,
                        endedAt = endedAt,
                        updatedAt = now,
                        syncState = SyncState.PENDING
                    )
                )
            }
        }
    }

    /** Soft delete: the row stays in Room as a tombstone until a later sync confirms it. */
    suspend fun deleteSleep(recordId: String) {
        database.withTransaction {
            val record = sleepDao.getById(recordId)
            if (record == null || record.isDeleted) throw AppException(AppError.RECORD_NOT_FOUND)
            if (record.endedAt == null) throw AppException(AppError.RECORD_IS_RUNNING)
            sleepDao.setDeleted(recordId, true, System.currentTimeMillis())
        }
    }

    suspend fun restoreSleep(recordId: String) {
        database.withTransaction {
            val record = sleepDao.getById(recordId)
            if (record == null || !record.isDeleted) throw AppException(AppError.RECORD_NOT_FOUND)
            SleepRecordValidator.requireNoOverlap(
                record.startedAt,
                record.endedAt ?: Long.MAX_VALUE,
                sleepDao.getAll(),
                ignoredRecordId = record.id
            )
            sleepDao.update(
                record.copy(
                    isDeleted = false,
                    updatedAt = System.currentTimeMillis(),
                    syncState = SyncState.PENDING
                )
            )
        }
    }

    companion object {
        const val MAX_NICKNAME_LENGTH = 40
    }
}

