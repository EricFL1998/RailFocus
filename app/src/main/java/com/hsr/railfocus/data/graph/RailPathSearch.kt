package com.hsr.railfocus.data.graph

import com.hsr.railfocus.data.graph.RailGraph.Edge
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.PriorityQueue

/** 每次搜索独立使用一份最优路径表。前驱直接引用已确定的路线，无需再从邻接表查边。 */
internal class RailPathSearch(
    private val adjacency: Map<String, List<Edge>>,
    private val fromId: String,
) {
    enum class Metric { TIME, DISTANCE }

    suspend fun findPath(toId: String, metric: Metric): Route? =
        search(targetId = toId, metric = metric)[toId]

    /** 仅查时间时按出队顺序返回，排除起点。 */
    suspend fun arrivalTimes(limit: Int): Map<String, Int> {
        val times = linkedMapOf<String, Int>()
        search(limit = limit) { route ->
            if (route.id != fromId) times[route.id] = route.durationMin
        }
        return times
    }

    /** 同时长推荐依赖首次发现顺序。只为窗口内的目的地回溯完整路线。 */
    suspend fun pathsWithin(
        window: IntRange,
        stations: Map<String, Station>,
    ): Map<String, PathResult> {
        val routes = search(limit = window.last)
        val result = linkedMapOf<String, PathResult>()
        val context = currentCoroutineContext()
        for ((id, route) in routes) {
            context.ensureActive()
            if (id == fromId || route.durationMin !in window) continue
            route.toPathResult(stations, requireComplete = true)?.let { result[id] = it }
        }
        return result
    }

    private suspend fun search(
        targetId: String? = null,
        metric: Metric = Metric.TIME,
        limit: Int = Int.MAX_VALUE,
        onSettled: (Route) -> Unit = {},
    ): Map<String, Route> {
        val origin = Route(fromId)
        val best = linkedMapOf(fromId to origin)
        val settled = HashSet<String>()
        val order = when (metric) {
            Metric.TIME -> compareBy<Route> { it.durationMin }
            Metric.DISTANCE -> compareBy<Route> { it.distanceKm }
        }
        val queue = PriorityQueue(order)
        queue.add(origin)
        val context = currentCoroutineContext()
        while (queue.isNotEmpty()) {
            context.ensureActive()
            val current = queue.remove()
            if (!settled.add(current.id)) continue
            if (current.id == targetId) break
            onSettled(current)

            // 到达终点不计停站，只在从中间站继续出发时加一次。
            val dwell = if (current.id == fromId) 0 else RailGraph.dwellMinutesFor(current.id)
            for (edge in adjacency[current.id].orEmpty()) {
                val nextId = edge.toStationId
                if (nextId in settled) continue
                val duration = current.durationMin + edge.durationMin + dwell
                if (duration > limit) continue
                val distance = current.distanceKm + edge.distanceKm
                val previous = best[nextId]
                val improves = when (metric) {
                    Metric.TIME -> duration < (previous?.durationMin ?: Int.MAX_VALUE)
                    Metric.DISTANCE -> distance < (previous?.distanceKm ?: Double.MAX_VALUE)
                }
                if (!improves) continue

                val next = Route(nextId, duration, distance, current, edge)
                best[nextId] = next
                queue.add(next)
            }
        }
        return best
    }

    class Route(
        val id: String,
        val durationMin: Int = 0,
        val distanceKm: Double = 0.0,
        private val previous: Route? = null,
        private val incoming: Edge? = null,
    ) {
        fun toPathResult(
            stationById: Map<String, Station>,
            requireComplete: Boolean = false,
        ): PathResult? {
            val stations = ArrayList<Station>()
            val reversedEdges = ArrayList<Edge>()
            var current: Route? = this
            while (current != null) {
                val station = stationById[current.id]
                // 单条历史路线允许缺站，批量推荐必须具备完整站序。
                if (station == null && requireComplete) return null
                if (station != null) stations.add(station)
                current.incoming?.let { reversedEdges.add(it) }
                current = current.previous
            }
            stations.reverse()
            val edges = ArrayList<PathResult.PathEdge>(reversedEdges.size)
            for (i in 0 until stations.lastIndex) {
                val edge = reversedEdges[reversedEdges.lastIndex - i]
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
            return PathResult(stations, durationMin, distanceKm, edges)
        }
    }
}
