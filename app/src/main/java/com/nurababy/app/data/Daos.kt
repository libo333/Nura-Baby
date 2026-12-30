package com.nurababy.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BabyDao {
    @Query("SELECT * FROM baby_profile WHERE deletedAt IS NULL ORDER BY createdAt LIMIT 1")
    fun observeBaby(): Flow<BabyEntity?>

    @Query("SELECT * FROM baby_profile WHERE deletedAt IS NULL ORDER BY createdAt LIMIT 1")
    suspend fun getBaby(): BabyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(baby: BabyEntity)

    /** Every row for sync: tombstones included so deletions are uploaded as well. */
    @Query("SELECT * FROM baby_profile")
    suspend fun getAllForSync(): List<BabyEntity>

    @Query("SELECT * FROM baby_profile WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BabyEntity?

    @Query("UPDATE baby_profile SET ownerUid = :uid WHERE id = :id")
    suspend fun setOwner(id: String, uid: String)
}

@Dao
interface SleepRecordDao {
    @Query("SELECT * FROM sleep_record WHERE isDeleted = 0 ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<SleepRecordEntity>>

    @Query("SELECT * FROM sleep_record WHERE isDeleted = 0 ORDER BY startedAt DESC")
    suspend fun getAll(): List<SleepRecordEntity>

    @Query("SELECT * FROM sleep_record WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SleepRecordEntity?

    @Query("SELECT * FROM sleep_record WHERE endedAt IS NULL AND isDeleted = 0 LIMIT 1")
    suspend fun getOpenRecord(): SleepRecordEntity?

    @Insert
    suspend fun insert(record: SleepRecordEntity)

    @Update
    suspend fun update(record: SleepRecordEntity)

    /** Insert or replace (used when merging pulled rows into Room). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: SleepRecordEntity)

    @Query(
        "UPDATE sleep_record SET isDeleted = :deleted, syncState = 'PENDING', updatedAt = :updatedAt " +
            "WHERE id = :id"
    )
    suspend fun setDeleted(id: String, deleted: Boolean, updatedAt: Long)

    /** Records waiting to be uploaded; tombstones included so deletions are synced. */
    @Query("SELECT * FROM sleep_record WHERE syncState = 'PENDING' ORDER BY updatedAt ASC")
    suspend fun getPendingForSync(): List<SleepRecordEntity>

    /** Every row, tombstones included, for the full snapshot upload. */
    @Query("SELECT * FROM sleep_record")
    suspend fun getAllForSync(): List<SleepRecordEntity>

    @Query("UPDATE sleep_record SET syncState = :state WHERE id = :id")
    suspend fun setSyncState(id: String, state: SyncState)
}

@Dao
interface CareRecordDao {
    @Query("SELECT * FROM care_record WHERE isDeleted = 0 ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<CareRecordEntity>>

    @Query("SELECT * FROM care_record WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CareRecordEntity?

    @Insert
    suspend fun insert(record: CareRecordEntity)

    @Update
    suspend fun update(record: CareRecordEntity)

    /** Insert or replace (used when merging pulled rows into Room). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: CareRecordEntity)

    @Query(
        "UPDATE care_record SET isDeleted = :deleted, syncState = 'PENDING', updatedAt = :updatedAt " +
            "WHERE id = :id"
    )
    suspend fun setDeleted(id: String, deleted: Boolean, updatedAt: Long)

    /** Records waiting to be uploaded; tombstones included so deletions are synced. */
    @Query("SELECT * FROM care_record WHERE syncState = 'PENDING' ORDER BY updatedAt ASC")
    suspend fun getPendingForSync(): List<CareRecordEntity>

    /** Every row, tombstones included, for the full snapshot upload. */
    @Query("SELECT * FROM care_record")
    suspend fun getAllForSync(): List<CareRecordEntity>

    @Query("UPDATE care_record SET syncState = :state WHERE id = :id")
    suspend fun setSyncState(id: String, state: SyncState)
}
