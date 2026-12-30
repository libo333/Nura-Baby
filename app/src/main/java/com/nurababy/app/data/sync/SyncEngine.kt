package com.nurababy.app.data.sync

import com.nurababy.app.data.AppDatabase
import com.nurababy.app.data.SyncState

/**
 * Push/pull driver (development doc 5.4 / 11.3 / 17.4).
 *
 * Order of operations for one sync:
 * 1. push every `PENDING` local record (tombstones included);
 * 2. mark applied records `SYNCED`, conflicts stay `PENDING` so the pull overwrites them;
 * 3. pull everything newer than the stored cursor and merge into Room (newer `updatedAt` wins);
 * 4. store the new cursor.
 *
 * Unauthenticated or failed runs leave the local data untouched.
 */
class SyncEngine(
    private val database: AppDatabase,
    private val api: SyncApi,
    private val cursorStore: SyncCursorStore
) {
    private val babyDao = database.babyDao()
    private val sleepDao = database.sleepRecordDao()
    private val careDao = database.careRecordDao()

    /**
     * Doc 8.3: after sign-in, attach the local profile to the account without prompting.
     *
     * The server's pull response is the source of truth for "does this uid already have data".
     * When the account has no baby profile yet, the local baby row gets `ownerUid = uid` so the
     * next push uploads it. When the account already has one AND the device also has local data,
     * [needsMergeChoice] returns true and the UI asks the user (doc 8.3.2).
     *
     * @returns true when the local profile was attached to [uid]
     */
    suspend fun attachLocalProfile(uid: String): Boolean {
        val baby = babyDao.getBaby() ?: return false
        if (baby.ownerUid.isNotBlank()) return false
        babyDao.setOwner(baby.id, uid)
        return true
    }

    /**
     * True when both sides have data: the account already has a baby profile on the server AND
     * this device has local records. Only then does doc 8.3 ask the user to choose.
     */
    suspend fun needsMergeChoice(sessionToken: String): Boolean {
        if (sessionToken.isBlank()) return false
        val localBaby = babyDao.getBaby() ?: return false
        val pulled = when (val result = api.pull(sessionToken, 0L)) {
            is SyncResult.Success -> result.value
            else -> return false
        }
        return SyncMerge.needsMergeChoice(pulled.babies.size, localBaby.ownerUid)
    }

    /** True when this device holds records that were never uploaded to an account. */
    suspend fun hasLocalData(): Boolean =
        babyDao.getBaby()?.let { it.ownerUid.isBlank() } == true ||
            sleepDao.getPendingForSync().isNotEmpty() ||
            careDao.getPendingForSync().isNotEmpty()

    /** Number of local records still waiting to be uploaded (shown on the profile screen). */
    suspend fun pendingCount(): Int =
        babyDao.getAllForSync().count { it.ownerUid.isNotBlank() } +
            sleepDao.getPendingForSync().size +
            careDao.getPendingForSync().size

    suspend fun sync(sessionToken: String): SyncOutcome {
        if (!api.isConfigured) return SyncOutcome.NotConfigured
        if (sessionToken.isBlank()) return SyncOutcome.Unauthorized

        val pendingBabies = babyDao.getAllForSync().filter { it.ownerUid.isNotBlank() }
        val pendingSleep = sleepDao.getPendingForSync()
        val pendingCare = careDao.getPendingForSync()

        val pushRequest = SyncPushRequest(
            babies = pendingBabies,
            sleepRecords = pendingSleep,
            careRecords = pendingCare
        )
        if (!pushRequest.isEmpty) {
            when (val pushed = api.push(sessionToken, pushRequest)) {
                is SyncResult.Unauthorized -> return SyncOutcome.Unauthorized
                is SyncResult.Failed -> return SyncOutcome.Failed(pushed.reason)
                is SyncResult.Success -> markPushResults(pushed.value)
            }
        }

        val pulled = when (val result = api.pull(sessionToken, cursorStore.current())) {
            is SyncResult.Unauthorized -> return SyncOutcome.Unauthorized
            is SyncResult.Failed -> return SyncOutcome.Failed(result.reason)
            is SyncResult.Success -> result.value
        }
        merge(pulled)
        cursorStore.save(pulled.cursor)
        return SyncOutcome.Synced(
            pushed = pendingBabies.size + pendingSleep.size + pendingCare.size,
            pulled = pulled.babies.size + pulled.sleepRecords.size + pulled.careRecords.size
        )
    }

    /** Marks records the server accepted; conflicts stay PENDING so the pull wins. */
    private suspend fun markPushResults(response: SyncPushResponse) {
        response.results.sleepRecords.filter { it.applied }.forEach {
            sleepDao.setSyncState(it.id, SyncState.SYNCED)
        }
        response.results.careRecords.filter { it.applied }.forEach {
            careDao.setSyncState(it.id, SyncState.SYNCED)
        }
        // Babies have no syncState column: their ownerUid is set when the profile is attached.
        response.results.babies.filter { !it.applied }.forEach { result ->
            // A rejected baby record means the server has a newer version; the pull will replace
            // the local row, so nothing else to do here.
            if (result.id.isBlank()) return@forEach
        }
    }

    /** Merges pulled rows into Room: the newer `updatedAt` wins, tombstones are kept. */
    private suspend fun merge(pulled: SyncPullResponse) {
        pulled.babies.forEach { remote ->
            val local = babyDao.getById(remote.id)
            if (local == null || remote.updatedAt > local.updatedAt) {
                babyDao.upsert(remote)
            }
        }
        pulled.sleepRecords.forEach { remote ->
            val local = sleepDao.getById(remote.id)
            if (local == null || remote.updatedAt > local.updatedAt) {
                sleepDao.upsert(remote.copy(syncState = SyncState.SYNCED))
            }
        }
        pulled.careRecords.forEach { remote ->
            val local = careDao.getById(remote.id)
            if (local == null || remote.updatedAt > local.updatedAt) {
                careDao.upsert(remote.copy(syncState = SyncState.SYNCED))
            }
        }
    }
}

sealed interface SyncOutcome {
    data class Synced(val pushed: Int, val pulled: Int) : SyncOutcome
    data object Unauthorized : SyncOutcome
    data object NotConfigured : SyncOutcome
    data class Failed(val reason: String) : SyncOutcome
}
