package com.hsr.railfocus.data.graph

import com.hsr.railfocus.data.local.dataaccess.EdgeDataAccess
import com.hsr.railfocus.data.local.dataaccess.EdgeGeometryDataAccess
import com.hsr.railfocus.data.local.dataaccess.StationDataAccess
import com.hsr.railfocus.data.local.entity.toDomainModel
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.journey.TrainSpeedModel
import com.hsr.railfocus.util.GeoPoint
import com.hsr.railfocus.util.PolylineCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.LinkedHashMap
import java.util.PriorityQueue
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 铁路图算法引擎
 * 基于 Dijkstra 最短路径和 BFS 可达性分析，并按需懒加载真实物理铁路折线。
 */
@Singleton
class RailGraph @Inject constructor(
    private val stationDataAccess: StationDataAccess,
    private val edgeDataAccess: EdgeDataAccess,
    private val edgeGeometryDataAccess: EdgeGeometryDataAccess,
) {

    @Volatile
    private var adjacencyList: Map<String, List<Edge>>? = null

    private val adjacencyMutex = Mutex()

    @Volatile
    private var stationById: Map<String, Station>? = null

    private val stationCacheMutex = Mutex()

    private suspend fun ensureStationCache(): Map<String, Station> {
        stationById?.let { return it }
        return stationCacheMutex.withLock {
            stationById ?: withContext(Dispatchers.IO) {
                stationDataAccess.getAll().map { it.toDomainModel() }.associateBy { it.id }
            }.also { stationById = it }
        }
    }

    /** 每段线路缓存距离、线名、限速和由 [TrainSpeedModel] 预计算的运行时间（分钟）。 */
    data class Edge(
        val toStationId: String,
        val distanceKm: Double,
        val durationMin: Int,
        val lineName: String = "",
        val maxSpeedKmh: Int = 300,
    )

    private val speedModel = TrainSpeedModel()

    /** 按需加载的真实区间铁路折线 LRU 缓存（key = "fromId\u0000toId"） */
    private val geometryCache: MutableMap<String, List<GeoPoint>> =
        Collections.synchronizedMap(
            object : LinkedHashMap<String, List<GeoPoint>>(256, 0.75f, true) {
                override fun removeEldestEntry(
                    eldest: MutableMap.MutableEntry<String, List<GeoPoint>>?,
                ): Boolean = size > 512
            }
        )

    companion object {
        /** 除起点、终点外，每个途经站随机停靠 1-2 分钟（见 [TrainSpeedModel.dwellMinutesFor]）。 */
        fun dwellMinutesFor(stationId: String): Int = TrainSpeedModel.dwellMinutesFor(stationId)

        /** 将逐段真实铁路折线拼合为一条连续完整折线（自动去重相邻段衔接点）。 */
        fun stitchSegments(segments: List<List<GeoPoint>>): List<GeoPoint> {
            if (segments.isEmpty()) return emptyList()
            val totalPts = segments.sumOf { it.size }
            val result = ArrayList<GeoPoint>(totalPts)
            for (seg in segments) {
                if (seg.isEmpty()) continue
                if (result.isEmpty()) {
                    result.addAll(seg)
                } else {
                    val last = result.last()
                    val first = seg.first()
                    val sameJoin = kotlin.math.abs(last.lat - first.lat) < 1e-5 &&
                        kotlin.math.abs(last.lng - first.lng) < 1e-5
                    if (sameJoin) {
                        for (i in 1 until seg.size) result.add(seg[i])
                    } else {
                        result.addAll(seg)
                    }
                }
            }
            return result
        }
    }

    private suspend fun ensureAdjacencyList() {
        if (adjacencyList != null) return
        adjacencyMutex.withLock {
            if (adjacencyList != null) return@withLock
            adjacencyList = withContext(Dispatchers.IO) {
                val edges = edgeDataAccess.getAllEdges()
                val adjacency = mutableMapOf<String, MutableList<Edge>>()

                val seenEdges = mutableSetOf<String>()
                for (edge in edges) {
                    val forwardKey = "${edge.fromStationId}\u0000${edge.toStationId}"
                    val reverseKey = "${edge.toStationId}\u0000${edge.fromStationId}"
                    val needForward = seenEdges.add(forwardKey)
                    val needReverse = seenEdges.add(reverseKey)
                    if (!needForward && !needReverse) continue

                    val distKm = edge.distanceKm ?: 0.0
                    val maxSpeed = edge.maxSpeedKmh.coerceIn(60, 380)
                    val dur = speedModel.computeTravelTimeMinutes(distKm.toFloat(), maxSpeed.toFloat())
                    val lineName = edge.lineName.orEmpty()

                    if (needForward) {
                        adjacency.getOrPut(edge.fromStationId) { mutableListOf() }
                            .add(Edge(edge.toStationId, distKm, dur, lineName, maxSpeed))
                    }
                    if (needReverse) {
                        adjacency.getOrPut(edge.toStationId) { mutableListOf() }
                            .add(Edge(edge.fromStationId, distKm, dur, lineName, maxSpeed))
                    }
                }

                adjacency
            }
        }
    }

    /**
     * Dijkstra 最短路径算法（按距离）
     */
    suspend fun findShortestPath(fromId: String, toId: String): PathResult? {
        ensureAdjacencyList()

        val adjList = adjacencyList ?: return null
        if ((fromId !in adjList) || (toId !in adjList)) return null

        val path = withContext(Dispatchers.Default) {
            val distances = mutableMapOf(fromId to 0.0)
            val previous = mutableMapOf<String, String>()
            val visited = mutableSetOf<String>()

            val queue = PriorityQueue<Pair<String, Double>>(compareBy { it.second })
            queue.add(fromId to 0.0)

            while (queue.isNotEmpty()) {
                val (currentId, currentDist) = queue.poll() ?: break

                if (currentId == toId) break
                if (currentId in visited) continue

                visited.add(currentId)

                adjList[currentId]?.forEach { edge ->
                    if (edge.toStationId !in visited) {
                        val newDist = currentDist + edge.distanceKm
                        val oldDist = (distances[edge.toStationId] ?: Double.MAX_VALUE)

                        if (newDist < oldDist) {
                            distances[edge.toStationId] = newDist
                            previous[edge.toStationId] = currentId
                            queue.add(edge.toStationId to newDist)
                        }
                    }
                }
            }

            if (toId !in distances) return@withContext null

            val list = mutableListOf<String>()
            var current = toId
            while (current != fromId) {
                list.add(current)
                current = previous[current] ?: return@withContext null
            }
            list.add(fromId)
            list.reverse()
            list
        } ?: return null

        return buildPathResult(adjList, path)
    }

    /**
     * BFS 查找 N 步范围内可达的所有站点
     */
    suspend fun findReachableStations(
        fromId: String,
        maxHops: Int,
    ): List<Pair<Station, Int>> {
        ensureAdjacencyList()

        val adjList = adjacencyList ?: return emptyList()
        if (fromId !in adjList) return emptyList()

        val result = mutableListOf<Pair<String, Int>>()
        val visited = mutableSetOf(fromId)
        var currentLevel = listOf(fromId)

        for (hop in 1..maxHops) {
            val nextLevel = mutableListOf<String>()

            for (stationId in currentLevel) {
                adjList[stationId]?.forEach { edge ->
                    if (edge.toStationId !in visited) {
                        visited.add(edge.toStationId)
                        nextLevel.add(edge.toStationId)
                        result.add(edge.toStationId to hop)
                    }
                }
            }

            if (nextLevel.isEmpty()) break
            currentLevel = nextLevel
        }

        val stations = ensureStationCache()
        return result.mapNotNull { (id, hop) ->
            stations[id]?.let { it to hop }
        }
    }

    /**
     * 根据专注时长查找可达站点
     */
    suspend fun findStationsByDuration(
        fromId: String,
        durationMin: Int,
        tolerance: Int = 10,
    ): List<Station> {
        ensureAdjacencyList()

        val adjList = adjacencyList ?: return emptyList()
        if (fromId !in adjList) return emptyList()

        val minDuration = durationMin - tolerance
        val maxDuration = durationMin + tolerance

        val durations = mutableMapOf(fromId to 0)
        val visited = mutableSetOf<String>()
        val result = mutableSetOf<String>()

        val queue = PriorityQueue<Pair<String, Int>>(compareBy { it.second })
        queue.add(fromId to 0)

        while (queue.isNotEmpty()) {
            val (currentId, currentDuration) = queue.poll() ?: break

            if (currentDuration > maxDuration) break
            if (currentId in visited) continue

            visited.add(currentId)

            if (currentId != fromId && currentDuration in minDuration..maxDuration) {
                result.add(currentId)
            }

            adjList[currentId]?.forEach { edge ->
                if (edge.toStationId !in visited) {
                    val dwell = if (currentId == fromId) 0 else dwellMinutesFor(currentId)
                    val newDuration = currentDuration + edge.durationMin + dwell
                    val oldDuration = (durations[edge.toStationId] ?: Int.MAX_VALUE)

                    if (newDuration < oldDuration && newDuration <= maxDuration) {
                        durations[edge.toStationId] = newDuration
                        queue.add(edge.toStationId to newDuration)
                    }
                }
            }
        }

        if (result.isEmpty()) return emptyList()

        val stations = ensureStationCache()
        return result.mapNotNull { stations[it] }
    }

    /**
     * 查找指定时间内的所有可达站点（不含起点站），并返回每个站点的最快到达时间。
     */
    suspend fun findStationsWithinDurationWithTime(
        fromId: String,
        durationMin: Int,
    ): Map<String, Int> {
        ensureAdjacencyList()

        val adjList = adjacencyList ?: return emptyMap()
        if (fromId !in adjList) return emptyMap()

        return withContext(Dispatchers.Default) {
            val durations = mutableMapOf(fromId to 0)
            val visited = mutableSetOf<String>()
            val result = mutableMapOf<String, Int>()

            val queue = PriorityQueue<Pair<String, Int>>(compareBy { it.second })
            queue.add(fromId to 0)

            while (queue.isNotEmpty()) {
                val (currentId, currentDuration) = queue.poll() ?: break

                if (currentDuration > durationMin) break
                if (currentId in visited) continue

                visited.add(currentId)

                if (currentId != fromId) {
                    result[currentId] = currentDuration
                }

                adjList[currentId]?.forEach { edge ->
                    if (edge.toStationId !in visited) {
                        val dwell = if (currentId == fromId) 0 else dwellMinutesFor(currentId)
                        val newDuration = currentDuration + edge.durationMin + dwell
                        val oldDuration = (durations[edge.toStationId] ?: Int.MAX_VALUE)

                        if (newDuration < oldDuration && newDuration <= durationMin) {
                            durations[edge.toStationId] = newDuration
                            queue.add(edge.toStationId to newDuration)
                        }
                    }
                }
            }

            result
        }
    }

    /**
     * 查找指定时间窗 [minDurationMin, durationMin + toleranceMin] 内的所有可达站点与完整 PathResult。
     * 仅对落在目标时间窗内的节点回溯构建 PathResult，并使用 previousEdge 避免线性扫描邻接表。
     */
    suspend fun findAllReachablePathsWithinDuration(
        fromId: String,
        durationMin: Int,
        toleranceMin: Int = 30,
        minDurationMin: Int = 0,
    ): Map<String, PathResult> {
        ensureAdjacencyList()

        val adjList = adjacencyList ?: return emptyMap()
        if (fromId !in adjList) return emptyMap()

        val allStations = ensureStationCache()

        return withContext(Dispatchers.Default) {
            val searchLimit = durationMin + toleranceMin
            val durations = mutableMapOf(fromId to 0)
            val previous = mutableMapOf<String, String>()
            val previousEdge = mutableMapOf<String, Edge>()
            val visited = mutableSetOf<String>()

            val queue = PriorityQueue<Pair<String, Int>>(compareBy { it.second })
            queue.add(fromId to 0)

            while (queue.isNotEmpty()) {
                val (currentId, currentDuration) = queue.poll() ?: break

                if (currentDuration > searchLimit) break
                if (currentId in visited) continue

                visited.add(currentId)

                adjList[currentId]?.forEach { edge ->
                    if (edge.toStationId !in visited) {
                        val dwell = if (currentId == fromId) 0 else dwellMinutesFor(currentId)
                        val newDuration = currentDuration + edge.durationMin + dwell
                        val oldDuration = (durations[edge.toStationId] ?: Int.MAX_VALUE)

                        if (newDuration < oldDuration && newDuration <= searchLimit) {
                            durations[edge.toStationId] = newDuration
                            previous[edge.toStationId] = currentId
                            previousEdge[edge.toStationId] = edge
                            queue.add(edge.toStationId to newDuration)
                        }
                    }
                }
            }

            val results = mutableMapOf<String, PathResult>()
            val pathIds = ArrayList<String>(16)
            val pathEdgeRefs = ArrayList<Edge>(16)

            for ((targetId, targetDuration) in durations) {
                if (targetId == fromId || targetDuration < minDurationMin) continue

                pathIds.clear()
                pathEdgeRefs.clear()
                var curr: String? = targetId
                while (curr != null) {
                    pathIds.add(curr)
                    if (curr == fromId) break
                    previousEdge[curr]?.let { pathEdgeRefs.add(it) }
                    curr = previous[curr]
                }

                if (pathIds.lastOrNull() != fromId) continue
                pathIds.reverse()
                pathEdgeRefs.reverse()

                val stations = ArrayList<Station>(pathIds.size)
                var valid = true
                for (id in pathIds) {
                    val st = allStations[id]
                    if (st == null) {
                        valid = false
                        break
                    }
                    stations.add(st)
                }
                if (!valid) continue

                var totalDistance = 0.0
                val edges = ArrayList<PathResult.PathEdge>(pathEdgeRefs.size)
                for (i in 0 until pathEdgeRefs.size) {
                    val edge = pathEdgeRefs[i]
                    totalDistance += edge.distanceKm
                    edges.add(
                        PathResult.PathEdge(
                            from = stations[i],
                            to = stations[i + 1],
                            durationMin = edge.durationMin,
                            lineName = edge.lineName,
                            distanceKm = edge.distanceKm,
                            maxSpeedKmh = edge.maxSpeedKmh,
                        )
                    )
                }

                results[targetId] = PathResult(
                    path = stations,
                    totalDistanceKm = totalDistance,
                    totalDurationMin = targetDuration,
                    edges = edges,
                )
            }

            results
        }
    }

    /**
     * Dijkstra 最短路径算法（按时间）
     */
    suspend fun findFastestPath(fromId: String, toId: String): PathResult? {
        ensureAdjacencyList()

        val adjList = adjacencyList ?: return null
        if ((fromId !in adjList) || (toId !in adjList)) return null

        val path = withContext(Dispatchers.Default) {
            val durations = mutableMapOf(fromId to 0)
            val previous = mutableMapOf<String, String>()
            val visited = mutableSetOf<String>()

            val queue = PriorityQueue<Pair<String, Int>>(compareBy { it.second })
            queue.add(fromId to 0)

            while (queue.isNotEmpty()) {
                val (currentId, currentDuration) = queue.poll() ?: break

                if (currentId == toId) break
                if (currentId in visited) continue

                visited.add(currentId)

                adjList[currentId]?.forEach { edge ->
                    if (edge.toStationId !in visited) {
                        val dwell = if (currentId == fromId) 0 else dwellMinutesFor(currentId)
                        val newDuration = currentDuration + edge.durationMin + dwell
                        val oldDuration = (durations[edge.toStationId] ?: Int.MAX_VALUE)

                        if (newDuration < oldDuration) {
                            durations[edge.toStationId] = newDuration
                            previous[edge.toStationId] = currentId
                            queue.add(edge.toStationId to newDuration)
                        }
                    }
                }
            }

            if (toId !in durations) return@withContext null

            val list = mutableListOf<String>()
            var current = toId
            while (current != fromId) {
                list.add(current)
                current = previous[current] ?: return@withContext null
            }
            list.add(fromId)
            list.reverse()
            list
        } ?: return null

        return buildPathResult(adjList, path)
    }

    private suspend fun buildPathResult(
        adjList: Map<String, List<Edge>>,
        path: List<String>,
    ): PathResult {
        val allStations = ensureStationCache()
        val stations = path.mapNotNull { allStations[it] }

        var totalDistance = 0.0
        var totalDuration = 0
        val edges = ArrayList<PathResult.PathEdge>((path.size - 1).coerceAtLeast(0))

        for (i in 0 until path.size - 1) {
            val fromId = path[i]
            val toId = path[i + 1]
            val edge = adjList[fromId]?.find { it.toStationId == toId }
            if (edge != null) {
                totalDistance += edge.distanceKm
                totalDuration += edge.durationMin
                if (i > 0) {
                    totalDuration += dwellMinutesFor(fromId)
                }
                if (i + 1 < stations.size) {
                    edges.add(
                        PathResult.PathEdge(
                            from = stations[i],
                            to = stations[i + 1],
                            durationMin = edge.durationMin,
                            lineName = edge.lineName,
                            distanceKm = edge.distanceKm,
                            maxSpeedKmh = edge.maxSpeedKmh,
                        )
                    )
                }
            }
        }

        return PathResult(
            path = stations,
            totalDistanceKm = totalDistance,
            totalDurationMin = totalDuration,
            edges = edges,
        )
    }

    /**
     * 按需加载指定站序的逐段真实物理铁路折线（第 i 段对应 stations[i] -> stations[i+1]）。
     *
     * 优先命中内存 LRU 缓存，未命中的区段通过单次批量 SQL 查询从 `edge_geometries` 表加载并解码；
     * 若某段不存在真实折线（如旧版历史记录中的跨站边），优雅回退为起终点两点直连。
     */
    suspend fun getRouteSegmentGeometries(stations: List<Station>): List<List<GeoPoint>> {
        if (stations.size < 2) return emptyList()

        val missingStationIds = LinkedHashSet<String>()
        for (i in 0 until stations.lastIndex) {
            val u = stations[i].id
            val v = stations[i + 1].id
            val key = "$u\u0000$v"
            if (!geometryCache.containsKey(key)) {
                missingStationIds.add(u)
                missingStationIds.add(v)
            }
        }

        if (missingStationIds.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                val idList = missingStationIds.toList()
                // SQLite 单条语句参数上限 999，按 400 分块保证安全
                for (chunk in idList.chunked(400)) {
                    val entities = edgeGeometryDataAccess.getGeometriesForStations(chunk)
                    for (entity in entities) {
                        val pts = PolylineCodec.decode(entity.polyline)
                        if (pts.size >= 2) {
                            geometryCache["${entity.fromStationId}\u0000${entity.toStationId}"] = pts
                            geometryCache["${entity.toStationId}\u0000${entity.fromStationId}"] = pts.asReversed()
                        }
                    }
                }
            }
        }

        val currentStations = stationById
        val segments = ArrayList<List<GeoPoint>>(stations.size - 1)
        for (i in 0 until stations.lastIndex) {
            val from = stations[i]
            val to = stations[i + 1]
            val cached = geometryCache["${from.id}\u0000${to.id}"]
            if (cached != null && cached.size >= 2) {
                segments.add(cached)
            } else {
                val resolvedFrom = currentStations?.get(from.id) ?: from
                val resolvedTo = currentStations?.get(to.id) ?: to
                segments.add(
                    listOf(
                        GeoPoint(resolvedFrom.lat, resolvedFrom.lng),
                        GeoPoint(resolvedTo.lat, resolvedTo.lng),
                    )
                )
            }
        }
        return segments
    }

    /**
     * 将任意历史或当前站序校准到最新路网，并自动展开所有非直连相邻边。
     */
    private suspend fun expandNormalizedStations(stations: List<Station>): List<Station> {
        if (stations.size < 2) return emptyList()

        ensureAdjacencyList()
        val adjList = adjacencyList
        val stationMap = ensureStationCache()
        val stationByName = lazy(LazyThreadSafetyMode.NONE) {
            stationMap.values.associateBy { it.name }
        }

        // 1. 用最新路网校准每个站点的 ID 与经纬度，避免旧版 pathJson 里的过时坐标造成断点
        val normalized = ArrayList<Station>(stations.size)
        for (raw in stations) {
            val latest = stationMap[raw.id] ?: stationByName.value[raw.name] ?: raw
            if (normalized.isEmpty() || normalized.last().id != latest.id) {
                normalized.add(latest)
            }
        }
        if (normalized.size < 2) return emptyList()

        // 2. 逐段检查物理连通性：非直连相邻边自动补全最新路网途经站
        val expanded = ArrayList<Station>(normalized.size * 2)
        expanded.add(normalized.first())
        for (i in 0 until normalized.lastIndex) {
            val u = normalized[i]
            val v = normalized[i + 1]
            val hasDirectEdge = adjList?.get(u.id)?.any { it.toStationId == v.id } == true
            if (hasDirectEdge) {
                expanded.add(v)
            } else {
                val subPath = findFastestPath(u.id, v.id)?.path
                if (subPath != null && subPath.size >= 2) {
                    for (k in 1 until subPath.size) {
                        expanded.add(subPath[k])
                    }
                } else {
                    expanded.add(v)
                }
            }
        }
        return expanded
    }

    /**
     * 解析完整连续的真实铁路折线（供总旅程视图等纯线路渲染场景使用）。
     *
     * 兼容历史旧版（v1 路网）已保存的车票记录：
     * 1. 先按最新路网车站表（id 优先、站名兜底）校准站点坐标，消除新旧版车站坐标漂移导致的断点；
     * 2. 对任意相邻两站 (u, v)，只要在当前物理路网中不是直接相邻边（如旧版跨站直连或新增中间站），
     *    自动通过真实路网寻路补全中间站，确保所有历史与新旅程均沿真实弯曲铁道无缝首尾衔接。
     */
    suspend fun resolveFullRoutePolyline(stations: List<Station>): List<GeoPoint> {
        val expanded = expandNormalizedStations(stations)
        if (expanded.size < 2) return emptyList()
        val segments = getRouteSegmentGeometries(expanded)
        return stitchSegments(segments)
    }

    /**
     * 将旅程站序展开为带无向区间键的逐段物理铁路折线列表：`List<Pair<edgeKey, List<GeoPoint>>>`。
     * 供总旅程视图按物理区间累计经过次数（A->B 与 B->A 合并计次）并按热度阶梯着不同颜色。
     */
    suspend fun resolveRouteEdgesWithGeometry(stations: List<Station>): List<Pair<String, List<GeoPoint>>> {
        val expanded = expandNormalizedStations(stations)
        if (expanded.size < 2) return emptyList()
        val segments = getRouteSegmentGeometries(expanded)
        val result = ArrayList<Pair<String, List<GeoPoint>>>(segments.size)
        for (i in 0 until segments.size) {
            val pts = segments[i]
            if (pts.size < 2) continue
            val u = expanded[i].id
            val v = expanded[i + 1].id
            val canonicalKey = if (u <= v) "$u\u0000$v" else "$v\u0000$u"
            result.add(canonicalKey to pts)
        }
        return result
    }
}
