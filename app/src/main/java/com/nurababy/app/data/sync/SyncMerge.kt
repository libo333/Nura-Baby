package com.nurababy.app.data.sync

/**
 * Pure merge decisions for cloud sync (development doc 17.4: "以最后修改时间处理").
 *
 * Kept free of Room so the rules can be unit tested on the JVM.
 */
object SyncMerge {

    /**
     * True when the remote row should replace the local one.
     *
     * @param localUpdatedAt local `updatedAt`, or null when the row does not exist locally
     * @param remoteUpdatedAt server `updatedAt`
     */
    fun shouldReplaceLocal(localUpdatedAt: Long?, remoteUpdatedAt: Long): Boolean =
        localUpdatedAt == null || remoteUpdatedAt > localUpdatedAt

    /**
     * True when a pushed record counts as accepted. The server reports `applied` for writes it
     * stored and `conflict` when it kept its own newer version (doc 17.4).
     */
    fun isApplied(result: SyncPushResult): Boolean = result.applied

    /**
     * Ids that must stay `PENDING` after a push: the server rejected them (conflict) and the
     * following pull will bring the server version down.
     */
    fun conflictsToKeepPending(results: List<SyncPushResult>): List<String> =
        results.filter { !it.applied }.map { it.id }.filter { it.isNotBlank() }

    /**
     * True when the account already has data and this device also has data that is not attached
     * to the account yet: the only case where doc 8.3 asks the user to choose.
     */
    fun needsMergeChoice(remoteBabyCount: Int, localOwnerUid: String?): Boolean =
        remoteBabyCount > 0 && localOwnerUid.isNullOrBlank()

    /** True when the local profile should be attached to the signed-in account silently. */
    fun shouldAttachLocalProfile(localOwnerUid: String?): Boolean = localOwnerUid.isNullOrBlank()
}
