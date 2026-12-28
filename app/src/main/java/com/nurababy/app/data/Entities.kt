package com.nurababy.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.ZoneId

enum class BabySex { MALE, FEMALE, UNSPECIFIED }

enum class SleepType {
    NAP,
    NIGHT_SLEEP,
    NIGHT_WAKE;

    companion object {
        private const val NIGHT_START_HOUR = 19
        private const val MORNING_HOUR = 6

        /**
         * P0 has no control to pick a sleep type, so the type is derived from the start time
         * (19:00-06:00 local time is treated as night sleep). Phase 2 lets the user choose it.
         */
        fun defaultFor(startedAt: Long, zone: ZoneId = ZoneId.systemDefault()): SleepType {
            val hour = Instant.ofEpochMilli(startedAt).atZone(zone).hour
            return if (hour >= NIGHT_START_HOUR || hour < MORNING_HOUR) NIGHT_SLEEP else NAP
        }
    }
}

enum class RecordSource { TIMER, MANUAL, SYNC }

enum class SyncState { PENDING, SYNCED, FAILED }

@Entity(tableName = "baby_profile")
data class BabyEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val name: String,
    val birthDate: String,
    val sex: BabySex,
    val profileImageUrl: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?
)

@Entity(tableName = "sleep_record")
data class SleepRecordEntity(
    @PrimaryKey val id: String,
    val babyId: String,
    val type: SleepType,
    val startedAt: Long,
    val endedAt: Long?,
    val source: RecordSource,
    val note: String?,
    val isDeleted: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val syncState: SyncState
)
