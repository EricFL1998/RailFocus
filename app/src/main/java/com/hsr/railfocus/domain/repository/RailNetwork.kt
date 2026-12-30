package com.hsr.railfocus.domain.repository

import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.util.GeoPoint
import kotlin.random.Random

/** 定时选站和随心漫游所需的路网查询。 */
interface RailNetwork {
    suspend fun findAllReachablePathsWithinDuration(
        fromId: String,
        durationMin: Int,
        toleranceMin: Int = 30,
        minDurationMin: Int = 0,
    ): Map<String, PathResult>

    suspend fun pickNextUnvisitedEdge(
        currentStationId: String,
        previousStationId: String?,
        historicallyVisitedIds: Set<String>,
        sessionVisitedIds: Set<String>,
        random: Random = Random.Default,
    ): PathResult.PathEdge?

    suspend fun getRouteSegmentGeometries(stations: List<Station>): List<List<GeoPoint>>
}
