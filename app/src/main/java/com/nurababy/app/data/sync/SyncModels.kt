package com.nurababy.app.data.sync

import com.nurababy.app.data.BabyEntity
import com.nurababy.app.data.CareRecordEntity
import com.nurababy.app.data.SleepRecordEntity

/**
 * Wire payloads for `POST /api/sync/push` and `GET /api/sync/pull` (development doc 11.3 / 17.4).
 *
 * Field names match the Room entities and the server columns exactly so a record round trips
 * without translation. `uid` is not sent: the server derives it from the session token.
 */
data class SyncPushRequest(
    val babies: List<BabyEntity>,
    val sleepRecords: List<SleepRecordEntity>,
    val careRecords: List<CareRecordEntity>
) {
    val isEmpty: Boolean
        get() = babies.isEmpty() && sleepRecords.isEmpty() && careRecords.isEmpty()
}

/** Per-record outcome of a push: `applied` when written, `conflict` when the server kept its own. */
data class SyncPushResult(
    val id: String,
    val status: String,
    val updatedAt: Long
) {
    val applied: Boolean get() = status == STATUS_APPLIED

    companion object {
        const val STATUS_APPLIED = "applied"
        const val STATUS_CONFLICT = "conflict"
    }
}

data class SyncPushResults(
    val babies: List<SyncPushResult>,
    val sleepRecords: List<SyncPushResult>,
    val careRecords: List<SyncPushResult>
)

data class SyncPushResponse(
    val results: SyncPushResults,
    val serverTime: Long
)

/** Incremental pull: everything with `updatedAt` greater than the supplied cursor. */
data class SyncPullResponse(
    val cursor: Long,
    val babies: List<BabyEntity>,
    val sleepRecords: List<SleepRecordEntity>,
    val careRecords: List<CareRecordEntity>
)

/** Result of one sync operation; a failure never throws into the caller. */
sealed interface SyncResult<out T> {
    data class Success<T>(val value: T) : SyncResult<T>
    data object Unauthorized : SyncResult<Nothing>
    data class Failed(val reason: String) : SyncResult<Nothing>
}
