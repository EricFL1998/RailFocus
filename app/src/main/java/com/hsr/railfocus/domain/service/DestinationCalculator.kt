package com.hsr.railfocus.domain.service

import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.repository.RailNetwork
import com.hsr.railfocus.domain.repository.VisitedStations
import com.hsr.railfocus.util.appJson
import com.hsr.railfocus.util.synchronizedLruCache
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

/**
 * 目的地计算器
 *
 * 根据当前位置和专注时长，动态计算可以到达的目的地车站。
 *
 * 一次限时搜索获取时间窗内的最快路径。未到访优先，组内按时长升序，并列时保留路网发现顺序。
 */
@Singleton
class DestinationCalculator @Inject constructor(
    private val railGraph: RailNetwork,
    private val visitedStations: VisitedStations,
) {
    companion object {
        /** 缓存上限，防止长时间使用后无界增长 */
        private const val MAX_CACHE_ENTRIES = 50
    }

    private class Cache {
        val destinations = synchronizedLruCache<Pair<String, Int>, List<DestinationOption>>(MAX_CACHE_ENTRIES)
        private val mutex = Mutex()
        private var visited: Set<String>? = null

        suspend fun visitedIds(source: VisitedStations): Set<String> = mutex.withLock {
            visited ?: source.getAllVisitedStationIds().toSet().also { visited = it }
        }
    }

    // 切换整个缓存，清空前已在计算的请求只能写回旧实例。
    @Volatile
    private var cache = Cache()

    /**
     * 根据时长计算可达目的地。
     *
     * @param startStation 出发站
     * @param durationMinutes 专注时长（分钟）
     * @return 可达目的地列表，按推荐度排序
     */
    suspend fun calculateDestinations(
        startStation: Station,
        durationMinutes: Int,
    ): List<DestinationOption> {
        val snapshot = cache
        val cacheKey = startStation.id to durationMinutes
        snapshot.destinations[cacheKey]?.let { return it }

        // 动态容差：时长的 10%，且至少 6 分钟、最多 30 分钟
        val tolerance = (durationMinutes * 0.1).toInt().coerceIn(6, 30)
        val minDuration = (durationMinutes - tolerance).coerceAtLeast(1)

        // 将精确的时间窗 [minDuration, durationMinutes + tolerance] 直接传入 Dijkstra，
        // 避免搜索超出容差或为近距离站点浪费构造大量最终会被丢弃的 PathResult。
        val reachablePaths = railGraph.findAllReachablePathsWithinDuration(
            fromId = startStation.id,
            durationMin = durationMinutes,
            toleranceMin = tolerance,
            minDurationMin = minDuration,
        )

        if (reachablePaths.isEmpty()) return emptyList()

        val visitedStationIds = snapshot.visitedIds(visitedStations)
        val results = ArrayList<DestinationOption>(reachablePaths.size)

        for ((stationId, pathResult) in reachablePaths) {
            val station = pathResult.path.last()
            val isVisited = stationId in visitedStationIds

            if (kotlin.math.abs(pathResult.totalDurationMin - durationMinutes) > tolerance) continue

            results.add(
                DestinationOption(
                    station = station,
                    travelTimeMinutes = pathResult.totalDurationMin,
                    distance = pathResult.totalDistanceKm,
                    recommendationScore = 0.0,
                    pathEdges = pathResult.edges,
                    pathStations = pathResult.path,
                    isVisited = isVisited,
                )
            )
        }

        results.sortWith(compareBy<DestinationOption> { it.isVisited }.thenBy { it.travelTimeMinutes })
        snapshot.destinations[cacheKey] = results
        return results
    }

    /**
     * 检查指定 key 是否有缓存
     */
    fun hasCache(startStationId: String, durationMinutes: Int): Boolean {
        return cache.destinations.containsKey(startStationId to durationMinutes)
    }

    /**
     * 清除缓存（如位置发生大变动时调用）
     */
    fun clearCache() {
        cache = Cache()
    }

    /**
     * 获取最佳推荐目的地。
     */
    suspend fun getBestDestination(
        startStation: Station,
        durationMinutes: Int
    ): DestinationOption? {
        val destinations = calculateDestinations(startStation, durationMinutes)
        return destinations.firstOrNull()
    }
}

/**
 * 目的地选项。
 */
@kotlinx.serialization.Serializable
data class DestinationOption(
    val station: Station,
    val travelTimeMinutes: Int,
    val distance: Double,
    val recommendationScore: Double,
    // 完整路径信息（含途经站和各段边）
    val pathEdges: List<PathResult.PathEdge> = emptyList(),
    val pathStations: List<Station> = emptyList(),
    val isVisited: Boolean = false,
    /** 是否为「Just Go」未知终点随心漫游模式 */
    val isJustGo: Boolean = false,
) {
    companion object {
        fun justGo(startStation: Station): DestinationOption = DestinationOption(
            station = startStation,
            travelTimeMinutes = 0,
            distance = 0.0,
            recommendationScore = 0.0,
            pathEdges = emptyList(),
            pathStations = listOf(startStation),
            isVisited = false,
            isJustGo = true,
        )

        fun fromJson(json: String): DestinationOption? =
            try {
                appJson.decodeFromString<DestinationOption>(json)
            } catch (_: Exception) {
                null
            }
    }

    fun toJson(): String = appJson.encodeToString(this)
}
