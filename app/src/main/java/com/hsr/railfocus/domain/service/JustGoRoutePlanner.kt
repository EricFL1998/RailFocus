package com.hsr.railfocus.domain.service

import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.data.local.dataaccess.VisitedStationDataAccess
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.util.GeoPoint
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * 「Just Go」未知漫游模式的实时选路器。
 *
 * 每当列车准备发车或即将驶离停靠站时，按「优先前往未去过的车站」策略计算下一段相邻区间及真实铁路折线。
 */
@Singleton
class JustGoRoutePlanner @Inject constructor(
    private val railGraph: RailGraph,
    private val visitedStationDataAccess: VisitedStationDataAccess,
) {
    data class PlannedLeg(
        val edge: PathResult.PathEdge,
        val geometry: List<GeoPoint>,
    )

    suspend fun loadVisitedStationIds(): Set<String> =
        runCatching { visitedStationDataAccess.getAllVisitedStationIds().toSet() }
            .getOrDefault(emptySet())

    suspend fun pickNextLeg(
        currentStation: Station,
        previousStationId: String?,
        historicallyVisitedIds: Set<String>,
        sessionVisitedIds: Set<String>,
        random: Random = Random.Default,
    ): PlannedLeg? {
        val edge = railGraph.pickNextUnvisitedEdge(
            currentStationId = currentStation.id,
            previousStationId = previousStationId,
            historicallyVisitedIds = historicallyVisitedIds,
            sessionVisitedIds = sessionVisitedIds,
            random = random,
        ) ?: return null

        val geometry = runCatching {
            railGraph.getRouteSegmentGeometries(listOf(edge.from, edge.to)).firstOrNull()
        }.getOrNull() ?: listOf(
            GeoPoint(edge.from.lat, edge.from.lng),
            GeoPoint(edge.to.lat, edge.to.lng),
        )

        return PlannedLeg(edge = edge, geometry = geometry)
    }
}
