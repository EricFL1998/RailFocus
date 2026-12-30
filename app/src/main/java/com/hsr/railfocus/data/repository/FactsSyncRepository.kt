package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.CloudFactRecord
import com.hsr.railfocus.data.local.CloudFactsOverlay
import com.hsr.railfocus.data.local.CloudFactsStore
import com.hsr.railfocus.data.local.PendingFactsRebuild
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.remote.facts.FactsChangesFetchResult
import com.hsr.railfocus.data.remote.facts.FactsSyncApi
import com.hsr.railfocus.data.remote.facts.RemoteFactsChangesDto
import com.hsr.railfocus.domain.model.StationFactsProvider
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface FactsSyncResult {
    data object SkippedThrottled : FactsSyncResult
    data object UpToDate : FactsSyncResult
    data object Partial : FactsSyncResult
    data class Synced(val latestRevision: Long, val appliedChanges: Int, val activeCloudCount: Int) : FactsSyncResult
    data class Failure(val reason: String?) : FactsSyncResult
}

data class FactsSyncStatus(
    val lastSyncAtMs: Long = 0L,
    val activeCloudCount: Int = 0,
    val syncing: Boolean = false,
    val revision: Long = 0L,
    val hasMore: Boolean = false,
)

/** 自动同步与手动刷新共用一个游标。只有持久化成功的增量才会对旅程和护照可见。 */
@Singleton
class FactsSyncRepository internal constructor(
    private val api: FactsSyncApi,
    private val store: CloudFactsStore,
    private val nowProvider: () -> Long,
    private val applyOverlayToMemory: (Collection<CloudFactRecord>) -> Unit,
    private val backfillUnlocks: suspend (Collection<CloudFactRecord>) -> Unit = {},
) {
    @Inject
    constructor(
        api: FactsSyncApi,
        store: CloudFactsStore,
        preferences: UserPreferencesRepository,
    ) : this(
        api = api,
        store = store,
        nowProvider = System::currentTimeMillis,
        applyOverlayToMemory = StationFactsProvider::applyCloudOverlay,
        backfillUnlocks = preferences::backfillUnlockedFactKeys,
    )

    private val syncMutex = Mutex()
    private val _status = MutableStateFlow(FactsSyncStatus())
    val status = _status.asStateFlow()
    private var cached: CloudFactsOverlay? = null

    private fun publish(overlay: CloudFactsOverlay) {
        if (cached?.items !== overlay.items) applyOverlayToMemory(overlay.items.values)
        cached = overlay
        _status.value = FactsSyncStatus(
            lastSyncAtMs = overlay.lastSyncAtMs,
            activeCloudCount = overlay.items.size,
            syncing = _status.value.syncing,
            revision = overlay.revision,
            hasMore = overlay.hasMore,
        )
    }

    private suspend fun currentOverlay() = cached ?: store.loadOverlay().also(::publish)

    suspend fun warmUpFromLocalCache() = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            try {
                currentOverlay()
            } catch (_: IOException) {
                // 暂时读不到缓存时继续使用内置知识，下次同步再读。
            }
            Unit
        }
    }

    suspend fun syncIfNeeded(force: Boolean = false): FactsSyncResult = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            try {
                val current = currentOverlay()
                val age = nowProvider() - current.lastSyncAtMs
                if (!force && !current.hasMore && current.lastSyncAtMs > 0L && age in 0 until AUTO_SYNC_INTERVAL_MS) {
                    return@withLock FactsSyncResult.SkippedThrottled
                }
                _status.value = _status.value.copy(syncing = true)
                download(current)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FactsSyncResult.Failure(e.message)
            } finally {
                _status.value = _status.value.copy(syncing = false)
            }
        }
    }

    private suspend fun download(current: CloudFactsOverlay): FactsSyncResult {
        val pending = current.pendingRebuild
        var cursor = pending?.revision ?: current.revision
        var datasetId = pending?.datasetId ?: current.datasetId
        // 旧客户端可能保存了新服务的 ETag，却没有保存库标识，不能直接接受 304。
        var tag = current.etag.takeIf {
            !current.hasMore && it.isNotBlank() && (datasetId.isNotBlank() || it == "\"facts-rev-$cursor\"")
        }
        var restarted = false
        var rebuilding = pending != null
        var applied = 0
        var pages = 0
        var latest = cursor
        val items by lazy(LazyThreadSafetyMode.NONE) { (pending?.items ?: current.items).toMutableMap() }

        while (true) {
            val result = api.fetchChanges(since = cursor, limit = PAGE_LIMIT, ifNoneMatch = tag)
            when (result) {
                is FactsChangesFetchResult.Failure -> return FactsSyncResult.Failure(result.reason)
                FactsChangesFetchResult.NotModified -> {
                    if (tag == null) return FactsSyncResult.Failure("unexpected_304")
                    val checked = current.copy(lastSyncAtMs = nowProvider())
                    store.saveOverlay(checked)
                    publish(checked)
                    return FactsSyncResult.UpToDate
                }
                is FactsChangesFetchResult.Updated -> Unit
            }
            tag = null
            val page = result.response
            // 服务端重建、恢复旧备份或首次从无库标识的旧协议升级。丢弃暂存页，成功后再替换旧库。
            if (page.latestRevision < latest || (cursor > 0 && datasetId != page.datasetId)) {
                if (restarted || page.latestRevision < 0L) return FactsSyncResult.Failure("unstable_dataset")
                restarted = true
                rebuilding = true
                cursor = 0L
                latest = 0L
                datasetId = ""
                applied = 0
                pages = 0
                items.clear()
                continue
            }
            if (!page.isValidAfter(cursor)) return FactsSyncResult.Failure("invalid_facts_page")
            datasetId = page.datasetId
            latest = page.latestRevision
            for (item in page.items) {
                val key = item.factKey.trim()
                if (item.status == "deleted") {
                    items.remove(key)
                } else {
                    items[key] = CloudFactRecord(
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
            }
            cursor = page.nextSince
            applied += page.items.size
            pages++
            if (page.hasMore && pages < MAX_PAGES_PER_SYNC) continue

            // 换库时只展示完整快照。暂存新库和续传位置，断网或重启后仍能阅读旧库。
            if (page.hasMore && rebuilding) {
                val staged = current.copy(
                    hasMore = true,
                    etag = "",
                    pendingRebuild = PendingFactsRebuild(datasetId, cursor, items),
                )
                store.saveOverlay(staged)
                publish(staged)
                return FactsSyncResult.Partial
            }

            // 达到单次预算只记录真正收到的游标。下一次直接续传，不使用末页标签或六小时节流。
            val updated = CloudFactsOverlay(
                revision = cursor,
                datasetId = datasetId,
                hasMore = page.hasMore,
                etag = if (page.hasMore) "" else result.etag.orEmpty(),
                lastSyncAtMs = if (page.hasMore) current.lastSyncAtMs else nowProvider(),
                items = if (applied == 0 && !rebuilding) current.items else items,
            )
            if (current.items.isNotEmpty() && (rebuilding || applied > 0)) backfillUnlocks(current.items.values)
            store.saveOverlay(updated)
            publish(updated)
            return when {
                page.hasMore -> FactsSyncResult.Partial
                !rebuilding && applied == 0 -> FactsSyncResult.UpToDate
                else -> FactsSyncResult.Synced(cursor, applied, updated.items.size)
            }
        }
    }

    // 同一条目可多次修订，因此允许版本跳号，但不能乱序、跳过未收到的条目或原地翻页。
    private fun RemoteFactsChangesDto.isValidAfter(since: Long): Boolean {
        if (items.size > PAGE_LIMIT || nextSince > latestRevision || hasMore != (nextSince < latestRevision)) return false
        var previous = since
        for (item in items) {
            if (item.factKey.isBlank() || item.revision <= previous) return false
            when (item.status) {
                "active" -> if (item.content.isBlank() || item.category.isBlank()) return false
                "deleted" -> Unit
                else -> return false
            }
            previous = item.revision
        }
        return nextSince == previous && (!hasMore || nextSince > since)
    }

    companion object {
        private const val AUTO_SYNC_INTERVAL_MS = 6 * 60 * 60 * 1000L
        private const val PAGE_LIMIT = 500
        private const val MAX_PAGES_PER_SYNC = 20
    }
}
