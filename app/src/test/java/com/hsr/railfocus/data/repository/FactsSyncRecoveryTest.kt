package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.CloudFactRecord
import com.hsr.railfocus.data.local.CloudFactsOverlay
import com.hsr.railfocus.data.local.CloudFactsStore
import com.hsr.railfocus.data.remote.facts.FactsChangesFetchResult
import com.hsr.railfocus.data.remote.facts.FactsSyncApi
import com.hsr.railfocus.data.remote.facts.RemoteFactItemDto
import com.hsr.railfocus.data.remote.facts.RemoteFactsChangesDto
import com.hsr.railfocus.util.appJson
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FactsSyncRecoveryTest {
    private val old = CloudFactRecord("old", "南京", "railway", content = "旧文", revision = 1)
    private var saved = CloudFactsOverlay(
        revision = 1,
        datasetId = "a",
        etag = "first",
        lastSyncAtMs = 100,
        items = mapOf(old.factKey to old),
    )
    private var visible = emptyList<CloudFactRecord>()
    private var backfilled = emptyList<CloudFactRecord>()
    private var diskFull = false
    private val store = object : CloudFactsStore {
        override suspend fun loadOverlay() = saved
        override suspend fun saveOverlay(overlay: CloudFactsOverlay) {
            if (diskFull) throw IOException("disk full")
            val json = appJson.encodeToString(CloudFactsOverlay.serializer(), overlay)
            saved = appJson.decodeFromString<CloudFactsOverlay>(json)
        }
    }

    private fun repository(fetch: (Long, String?) -> FactsChangesFetchResult) = FactsSyncRepository(
        api = object : FactsSyncApi {
            override suspend fun fetchChanges(since: Long, limit: Int, ifNoneMatch: String?): FactsChangesFetchResult {
                assertEquals(500, limit)
                return fetch(since, ifNoneMatch)
            }
        },
        store = store,
        nowProvider = { 200L },
        applyOverlayToMemory = { visible = it.toList() },
        backfillUnlocks = { backfilled = it.toList() },
    )

    private fun page(revision: Long, latest: Long = revision, id: String = "a", empty: Boolean = false) =
        FactsChangesFetchResult.Updated(
            RemoteFactsChangesDto(
                latestRevision = latest,
                nextSince = revision,
                hasMore = revision < latest,
                datasetId = id,
                items = if (empty) emptyList() else listOf(
                    RemoteFactItemDto("k$revision", "南京", "railway", content = "正文", revision = revision),
                ),
            ),
            etag = "last",
        )

    @Test
    fun pageBudgetResumesAfterRestartFromLastReceivedRevisionWithoutThrottling() = runTest {
        val repo = repository { since, tag ->
            assertEquals(if (since == 1L) "first" else null, tag)
            page(since + 1, latest = 22)
        }
        assertEquals(FactsSyncResult.Partial, repo.syncIfNeeded(force = true))
        assertTrue(repo.status.value.hasMore)
        assertEquals(21L, saved.revision)
        assertEquals(100L, saved.lastSyncAtMs)
        assertEquals("", saved.etag)
        assertEquals(21, visible.size)

        val restarted = repository { since, tag ->
            assertEquals(21L, since)
            assertNull(tag)
            page(22)
        }
        assertEquals(FactsSyncResult.Synced(22, 1, 22), restarted.syncIfNeeded())
        assertFalse(saved.hasMore)
        assertEquals("last", saved.etag)
        assertEquals(200L, saved.lastSyncAtMs)
        assertEquals(FactsSyncResult.SkippedThrottled, restarted.syncIfNeeded())
    }

    @Test
    fun sameRevisionInReplacementDatasetRebuildsEvenIfLegacyClientSavedCurrentTag() = runTest {
        saved = saved.copy(datasetId = "", etag = "\"facts-b-rev-1\"")
        val requests = mutableListOf<Long>()
        val repo = repository { since, tag ->
            requests.add(since)
            assertNull(tag)
            page(1, id = "b", empty = since == 1L)
        }
        assertEquals(FactsSyncResult.Synced(1, 1, 1), repo.syncIfNeeded(force = true))
        assertEquals(listOf(1L, 0L), requests)
        assertEquals("b", saved.datasetId)
        assertEquals(listOf(old), backfilled)
        assertEquals("k1", visible.single().factKey)
    }

    @Test
    fun incompleteRebuildKeepsOldSnapshotUntilNewDatasetCanBePublished() = runTest {
        val repo = repository { since, tag ->
            if (tag != null) page(1, id = "b", empty = true) else page(since + 1, latest = 21, id = "b")
        }
        assertEquals(FactsSyncResult.Partial, repo.syncIfNeeded(force = true))
        assertEquals(20L, saved.pendingRebuild?.revision)
        assertEquals("a", saved.datasetId)
        assertEquals(listOf(old), visible)
        assertEquals(1, repo.status.value.activeCloudCount)
        val offline = repository { _, _ -> FactsChangesFetchResult.Failure("offline") }
        assertTrue(offline.syncIfNeeded() is FactsSyncResult.Failure)
        assertEquals(listOf(old), visible)

        val resumed = repository { since, tag ->
            assertNull(tag)
            assertEquals(20L, since)
            page(21, id = "b")
        }
        assertEquals(FactsSyncResult.Synced(21, 1, 21), resumed.syncIfNeeded())
        assertNull(saved.pendingRebuild)
        assertEquals("b", saved.datasetId)
        assertFalse(visible.contains(old))
        assertEquals(listOf(old), backfilled)
    }

    @Test
    fun rollbackToEmptyDatasetClearsOldItemsOnlyAfterSuccessfulReadFromZero() = runTest {
        val requests = mutableListOf<Long>()
        val repo = repository { since, _ ->
            requests.add(since)
            page(0, empty = true)
        }
        assertEquals(FactsSyncResult.Synced(0, 0, 0), repo.syncIfNeeded(force = true))
        assertEquals(listOf(1L, 0L), requests)
        assertTrue(visible.isEmpty())
        assertTrue(saved.items.isEmpty())
    }

    @Test
    fun invalidSecondPageAndWriteFailureNeverPublishFirstPageOrAdvanceCursor() = runTest {
        val original = saved
        for (bad in listOf(
            page(2, latest = 3, empty = true),
            page(3, latest = 3, empty = true),
            page(2, latest = 3),
            FactsChangesFetchResult.NotModified,
            FactsChangesFetchResult.Failure("offline"),
        )) {
            val repo = repository { since, _ -> if (since == 1L) page(2, latest = 3) else bad }
            assertTrue(repo.syncIfNeeded(force = true) is FactsSyncResult.Failure)
            assertFalse(repo.status.value.syncing)
            assertEquals(original, saved)
            assertEquals(listOf(old), visible)
        }
        diskFull = true
        val repo = repository { _, _ -> page(2) }
        assertTrue(repo.syncIfNeeded(force = true) is FactsSyncResult.Failure)
        assertEquals(original, saved)
        assertEquals(listOf(old), visible)
        diskFull = false
        assertEquals(FactsSyncResult.Synced(2, 1, 2), repo.syncIfNeeded(force = true))
    }

    @Test
    fun clockRollbackAllowsConditionalCheckAndCancellationLeavesNoBusyState() = runTest {
        saved = saved.copy(lastSyncAtMs = 500)
        val repo = repository { _, tag ->
            assertEquals("first", tag)
            FactsChangesFetchResult.NotModified
        }
        assertEquals(FactsSyncResult.UpToDate, repo.syncIfNeeded())
        assertEquals(200L, saved.lastSyncAtMs)
        val cancelled = repository { _, _ -> throw CancellationException("stopped") }
        try {
            cancelled.syncIfNeeded(force = true)
            throw AssertionError("cancellation must propagate")
        } catch (_: CancellationException) {
            assertFalse(cancelled.status.value.syncing)
            assertEquals(listOf(old), visible)
        }
    }
}
