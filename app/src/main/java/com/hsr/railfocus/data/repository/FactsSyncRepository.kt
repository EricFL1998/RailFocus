package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.CloudFactRecord
import com.hsr.railfocus.data.local.CloudFactsOverlay
import com.hsr.railfocus.data.local.CloudFactsStore
import com.hsr.railfocus.data.remote.facts.FactsChangesFetchResult
import com.hsr.railfocus.data.remote.facts.FactsSyncApi
import com.hsr.railfocus.domain.model.StationFactsProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface FactsSyncResult {
    data object SkippedThrottled : FactsSyncResult
    data object UpToDate : FactsSyncResult
    data class Synced(val latestRevision: Long, val appliedChanges: Int, val activeCloudCount: Int) : FactsSyncResult
    data class Failure(val reason: String?) : FactsSyncResult
}

/**
 * 趣味知识云端增量同步仓储
 *
 * 1. 基于 `since=<localRevision>` 与 `If-None-Match` (ETag) 实现几 KB 级增量热更新；
 * 2. 自动节流（默认 6 小时内仅自动同步一次），离线或服务端不可达时完全静默降级；
 * 3. 同步完成后持久化到 `cloud_facts_overlay.json` 并立即热注入 [StationFactsProvider]。
 */
@Singleton
class FactsSyncRepository internal constructor(
    private val api: FactsSyncApi,
    private val store: CloudFactsStore,
    private val nowProvider: () -> Long,
    private val applyOverlayToMemory: (Collection<CloudFactRecord>) -> Unit,
) {

    @Inject
    constructor(
        api: FactsSyncApi,
        store: CloudFactsStore,
    ) : this(
        api = api,
        store = store,
        nowProvider = System::currentTimeMillis,
        applyOverlayToMemory = StationFactsProvider::applyCloudOverlay,
    )

    private val syncMutex = Mutex()

    /**
     * 先把本地缓存的云端增量加载到内存（供冷启动或首页初始化调用）。
     */
    suspend fun warmUpFromLocalCache() {
        syncMutex.withLock {
            val overlay = store.loadOverlay()
            if (overlay.items.isNotEmpty()) {
                applyOverlayToMemory(overlay.items.values)
            }
        }
    }

    /**
     * 按需从云端拉取趣味知识增量更新。
     */
    suspend fun syncIfNeeded(force: Boolean = false): FactsSyncResult = syncMutex.withLock {
        val now = nowProvider()
        val current = store.loadOverlay()
        if (current.items.isNotEmpty()) {
            applyOverlayToMemory(current.items.values)
        }

        if (!force && current.lastSyncAtMs > 0L && now - current.lastSyncAtMs < AUTO_SYNC_INTERVAL_MS) {
            return@withLock FactsSyncResult.SkippedThrottled
        }

        val mutableItems = current.items.toMutableMap()
        var cursor = current.revision
        var etag = current.etag
        var latestRevision = current.revision
        var totalApplied = 0
        var pagesFetched = 0

        while (pagesFetched < MAX_PAGES_PER_SYNC) {
            val fetchResult = api.fetchChanges(
                since = cursor,
                limit = PAGE_LIMIT,
                ifNoneMatch = if (pagesFetched == 0) etag.takeIf { it.isNotBlank() } else null,
            )
            when (fetchResult) {
                is FactsChangesFetchResult.NotModified -> {
                    store.saveOverlay(current.copy(lastSyncAtMs = now))
                    return@withLock FactsSyncResult.UpToDate
                }
                is FactsChangesFetchResult.Failure -> {
                    return@withLock FactsSyncResult.Failure(fetchResult.reason)
                }
                is FactsChangesFetchResult.Updated -> {
                    pagesFetched++
                    val payload = fetchResult.response
                    latestRevision = maxOf(latestRevision, payload.latestRevision)
                    if (!fetchResult.etag.isNullOrBlank()) {
                        etag = fetchResult.etag
                    }

                    for (item in payload.items) {
                        val key = item.factKey.trim()
                        if (key.isEmpty()) continue
                        if (item.status.equals("deleted", ignoreCase = true)) {
                            mutableItems.remove(key)
                        } else if (item.content.isNotBlank()) {
                            mutableItems[key] = CloudFactRecord(
                                factKey = key,
                                city = item.city.trim(),
                                category = item.category.trim(),
                                title = item.title.trim(),
                                content = item.content.trim(),
                                replacesBundled = item.replacesBundled,
                                revision = item.revision,
                                updatedAt = item.updatedAt,
                            )
                        }
                        totalApplied++
                    }

                    val nextCursor = maxOf(cursor, payload.nextSince)
                    val progressed = nextCursor > cursor
                    cursor = nextCursor
                    if (!payload.hasMore || !progressed) {
                        break
                    }
                }
            }
        }

        val updatedOverlay = CloudFactsOverlay(
            revision = maxOf(cursor, latestRevision),
            etag = etag,
            lastSyncAtMs = now,
            items = mutableItems,
        )
        store.saveOverlay(updatedOverlay)
        applyOverlayToMemory(updatedOverlay.items.values)

        return@withLock if (totalApplied == 0 && updatedOverlay.revision == current.revision) {
            FactsSyncResult.UpToDate
        } else {
            FactsSyncResult.Synced(
                latestRevision = updatedOverlay.revision,
                appliedChanges = totalApplied,
                activeCloudCount = updatedOverlay.items.size,
            )
        }
    }

    companion object {
        private const val AUTO_SYNC_INTERVAL_MS = 6 * 60 * 60 * 1000L
        private const val PAGE_LIMIT = 500
        private const val MAX_PAGES_PER_SYNC = 20
    }
}
