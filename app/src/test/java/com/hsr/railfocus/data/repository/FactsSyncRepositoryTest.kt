package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.CloudFactRecord
import com.hsr.railfocus.data.local.CloudFactsOverlay
import com.hsr.railfocus.data.local.CloudFactsStore
import com.hsr.railfocus.data.remote.facts.FactsChangesFetchResult
import com.hsr.railfocus.data.remote.facts.FactsSyncApi
import com.hsr.railfocus.data.remote.facts.RemoteFactItemDto
import com.hsr.railfocus.data.remote.facts.RemoteFactsChangesDto
import com.hsr.railfocus.domain.model.StationFactsProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FactsSyncRepositoryTest {

    private class FakeCloudFactsStore(
        var overlay: CloudFactsOverlay = CloudFactsOverlay(),
    ) : CloudFactsStore {
        override suspend fun loadOverlay(): CloudFactsOverlay = overlay
        override suspend fun saveOverlay(overlay: CloudFactsOverlay) {
            this.overlay = overlay
        }
    }

    @After
    fun tearDown() {
        StationFactsProvider.clearCloudOverlayForTest()
    }

    @Test
    fun syncPaginatesAppliesDeletesAndHonorsThrottle() = runTest {
        var now = 10_000_000L
        val store = FakeCloudFactsStore()
        var appliedInMemory: Collection<CloudFactRecord> = emptyList()

        val api = object : FactsSyncApi {
            var calls = 0
            override suspend fun fetchChanges(
                since: Long,
                limit: Int,
                ifNoneMatch: String?,
            ): FactsChangesFetchResult {
                calls++
                return when (since) {
                    0L -> FactsChangesFetchResult.Updated(
                        response = RemoteFactsChangesDto(
                            latestRevision = 3L,
                            nextSince = 2L,
                            hasMore = true,
                            items = listOf(
                                RemoteFactItemDto(
                                    factKey = "k1",
                                    city = "南京",
                                    category = "railway",
                                    title = "南京南",
                                    content = "南京南站是重要高铁枢纽。",
                                    status = "active",
                                    revision = 1L,
                                ),
                                RemoteFactItemDto(
                                    factKey = "k2",
                                    city = "万宁",
                                    category = "history",
                                    content = "万宁古称万州。",
                                    status = "active",
                                    replacesBundled = true,
                                    revision = 2L,
                                ),
                            ),
                        ),
                        etag = null,
                    )
                    2L -> FactsChangesFetchResult.Updated(
                        response = RemoteFactsChangesDto(
                            latestRevision = 3L,
                            nextSince = 3L,
                            hasMore = false,
                            items = listOf(
                                RemoteFactItemDto(
                                    factKey = "k1",
                                    city = "南京",
                                    category = "railway",
                                    content = "",
                                    status = "deleted",
                                    revision = 3L,
                                ),
                            ),
                        ),
                        etag = "\"facts-rev-3\"",
                    )
                    else -> FactsChangesFetchResult.NotModified
                }
            }
        }

        val repo = FactsSyncRepository(
            api = api,
            store = store,
            nowProvider = { now },
            applyOverlayToMemory = { appliedInMemory = it },
        )

        val first = repo.syncIfNeeded(force = false)
        assertTrue(first is FactsSyncResult.Synced)
        first as FactsSyncResult.Synced
        assertEquals(3L, first.latestRevision)
        assertEquals(3, first.appliedChanges)
        assertEquals(1, first.activeCloudCount)
        assertEquals("\"facts-rev-3\"", store.overlay.etag)
        assertEquals(1, appliedInMemory.size)
        assertEquals("k2", appliedInMemory.first().factKey)

        // Within 6h window, non-forced sync is throttled without hitting network
        val callsBeforeThrottle = api.calls
        assertEquals(FactsSyncResult.SkippedThrottled, repo.syncIfNeeded(force = false))
        assertEquals(callsBeforeThrottle, api.calls)

        // Forced sync gets 304 NotModified
        now += 1_000L
        assertEquals(FactsSyncResult.UpToDate, repo.syncIfNeeded(force = true))
    }

    @Test
    fun stationFactsProvider_appliesCloudOverlayAndGlobalFallback() {
        StationFactsProvider.clearCloudOverlayForTest()
        StationFactsProvider.applyCloudOverlay(
            listOf(
                CloudFactRecord(
                    factKey = "cloud-wanning",
                    city = "万宁",
                    category = "history",
                    title = "万宁建置",
                    content = "万宁古称万州，自唐代起设州置县。",
                    replacesBundled = true,
                    revision = 1L,
                ),
                CloudFactRecord(
                    factKey = "cloud-global",
                    city = "",
                    category = "railway",
                    title = "云端冷知识",
                    content = "复兴号智能动车组支持静音车厢预约。",
                    replacesBundled = false,
                    revision = 2L,
                ),
            ),
        )

        val wanningFacts = StationFactsProvider.getFactsForCity("万宁")
        assertEquals(1, wanningFacts.size)
        assertEquals("历史", wanningFacts[0].category)
        assertEquals("万宁古称万州，自唐代起设州置县。", wanningFacts[0].content)

        val unknownCityFacts = StationFactsProvider.getFactsForCity("不存在的测试站")
        assertTrue(unknownCityFacts.any { it.content == "复兴号智能动车组支持静音车厢预约。" })
        assertFalse(unknownCityFacts.isEmpty())
    }
}
