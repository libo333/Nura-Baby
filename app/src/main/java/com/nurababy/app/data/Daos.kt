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

    @Query(
        "UPDATE sleep_record SET isDeleted = :deleted, syncState = 'PENDING', updatedAt = :updatedAt " +
            "WHERE id = :id"
    )
    suspend fun setDeleted(id: String, deleted: Boolean, updatedAt: Long)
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

    @Query(
        "UPDATE care_record SET isDeleted = :deleted, syncState = 'PENDING', updatedAt = :updatedAt " +
            "WHERE id = :id"
    )
    suspend fun setDeleted(id: String, deleted: Boolean, updatedAt: Long)
}
