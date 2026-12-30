package com.nurababy.app.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergeTest {

    @Test
    fun missingLocalRowIsAlwaysReplaced() {
        assertTrue(SyncMerge.shouldReplaceLocal(null, 1L))
        assertTrue(SyncMerge.shouldReplaceLocal(null, 0L))
    }

    @Test
    fun newerRemoteReplacesLocal() {
        assertTrue(SyncMerge.shouldReplaceLocal(100L, 200L))
    }

    @Test
    fun olderOrEqualRemoteIsIgnored() {
        assertFalse(SyncMerge.shouldReplaceLocal(200L, 100L))
        assertFalse(SyncMerge.shouldReplaceLocal(200L, 200L))
    }

    @Test
    fun appliedResultIsAccepted() {
        assertTrue(SyncMerge.isApplied(SyncPushResult("a", "applied", 1L)))
        assertFalse(SyncMerge.isApplied(SyncPushResult("b", "conflict", 1L)))
    }

    @Test
    fun conflictsStayPendingAfterPush() {
        val results = listOf(
            SyncPushResult("ok", "applied", 1L),
            SyncPushResult("conflict-1", "conflict", 2L),
            SyncPushResult("conflict-2", "conflict", 3L),
            SyncPushResult("", "conflict", 0L)
        )
        assertEquals(listOf("conflict-1", "conflict-2"), SyncMerge.conflictsToKeepPending(results))
    }

    @Test
    fun mergeChoiceOnlyWhenBothSidesHaveData() {
        assertTrue(SyncMerge.needsMergeChoice(remoteBabyCount = 1, localOwnerUid = ""))
        assertFalse(SyncMerge.needsMergeChoice(remoteBabyCount = 1, localOwnerUid = "uid-1"))
        assertFalse(SyncMerge.needsMergeChoice(remoteBabyCount = 0, localOwnerUid = ""))
    }

    @Test
    fun localProfileIsAttachedOnlyWhenNotYetOwned() {
        assertTrue(SyncMerge.shouldAttachLocalProfile(""))
        assertTrue(SyncMerge.shouldAttachLocalProfile(null))
        assertFalse(SyncMerge.shouldAttachLocalProfile("uid-1"))
    }
}
