package com.hsr.railfocus.domain.service

import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.repository.RailNetwork
import com.hsr.railfocus.domain.repository.VisitedStations
import com.hsr.railfocus.util.GeoPoint
import kotlinx.coroutines.CancellationException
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
    private val railGraph: RailNetwork,
    private val visitedStations: VisitedStations,
) {
    data class PlannedLeg(
        val edge: PathResult.PathEdge,
        val geometry: List<GeoPoint>,
    )

    suspend fun loadVisitedStationIds(): Set<String> =
        try {
            visitedStations.getAllVisitedStationIds().toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptySet()
        }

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

        val geometry = try {
            railGraph.getRouteSegmentGeometries(listOf(edge.from, edge.to)).firstOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: listOf(
            GeoPoint(edge.from.lat, edge.from.lng),
            GeoPoint(edge.to.lat, edge.to.lng),
        )

        return PlannedLeg(edge = edge, geometry = geometry)
    }
}
