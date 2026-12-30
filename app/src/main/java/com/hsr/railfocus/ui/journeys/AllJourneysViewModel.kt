package com.hsr.railfocus.ui.journeys

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.WeightedRouteSegment
import com.hsr.railfocus.domain.usecase.GetJourneyHistoryUseCase
import com.hsr.railfocus.util.GeoPoint
import com.hsr.railfocus.util.ProvinceFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import javax.inject.Inject

@HiltViewModel
class AllJourneysViewModel @Inject constructor(
    getJourneyHistoryUseCase: GetJourneyHistoryUseCase,
    railGraph: RailGraph,
) : ViewModel() {
    // 保留 ViewModel 的取消范围，连同 StateFlow 的大列表相等性检查一起放到后台。
    val uiState: StateFlow<AllJourneysUiState> = allJourneysState(
        scope = viewModelScope + Dispatchers.Default,
        history = getJourneyHistoryUseCase,
        railGraph = railGraph,
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun allJourneysState(
    scope: CoroutineScope,
    history: GetJourneyHistoryUseCase,
    railGraph: RailGraph,
): StateFlow<AllJourneysUiState> = flow { emitAll(history()) }
    .mapLatest { records -> buildOverview(records, railGraph) }
    .stateIn(
        scope = scope,
        // 数据抽屉与总旅程交接时沿用已解析的线路。停订后清空旧中心，避免再进时镜头移两次。
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000, replayExpirationMillis = 0),
        initialValue = AllJourneysUiState(),
    )

internal suspend fun buildOverview(records: List<JourneyRecord>, railGraph: RailGraph): AllJourneysUiState {
    val context = currentCoroutineContext()
    val stationIds = mutableSetOf<String>()
    val footprintStations = linkedMapOf<String, Station>()
    val provinces = linkedSetOf<String>()
    val paths = linkedMapOf<List<Station>, Int>()
    var trips = 0
    var distance = 0.0
    var minutes = 0

    for (record in records) {
        context.ensureActive()
        if (record.status != JourneyStatus.COMPLETED) continue
        trips++
        distance += record.path.totalDistanceKm
        minutes += record.actualDurationMin
        // Only real completed-trip endpoints, not generated labels or guessed geography.
        for (station in listOf(record.startStation, record.endStation)) {
            if (station.name.isNotBlank() && station.lat.isFinite() && station.lng.isFinite() &&
                station.lat in -90.0..90.0 && station.lng in -180.0..180.0 &&
                !(station.lat == 0.0 && station.lng == 0.0)) {
                footprintStations.putIfAbsent(station.id.ifBlank { station.name }, station)
            }
        }

        // 打卡仍以原始站序为准。仅在解析旧票的线路时才用起终站补缺。
        for (station in record.path.path) {
            if (station.name.isBlank() || !stationIds.add(station.id.ifBlank { station.name })) continue
            val province = ProvinceFormatter.format(station.province, station.city)
            if (province.isNotBlank()) provinces.add(province)
        }
        val path = record.path.path.takeIf { it.size >= 2 } ?: listOf(record.startStation, record.endStation)
        paths[path] = (paths[path] ?: 0) + 1
    }

    // 相同站序只查一次几何，反向行程和折返路段按 RailGraph 的无向区间键累计。
    val bounds = RouteBounds()
    val edges = linkedMapOf<String, EdgeTotal>()
    for ((path, count) in paths) {
        context.ensureActive()
        for ((key, points) in railGraph.resolveRouteEdgesWithGeometry(path)) {
            val edge = edges.getOrPut(key) {
                points.forEach(bounds::include)
                EdgeTotal(points)
            }
            edge.passes += count
        }
    }
    val routes = edges.values.mapTo(ArrayList(edges.size)) { WeightedRouteSegment(it.points, it.passes) }
    routes.sortBy { it.passCount }
    val busiest = routes.lastOrNull()

    return AllJourneysUiState(
        isLoading = false,
        journeyCount = trips,
        totalDistanceKm = distance,
        totalFocusMinutes = minutes,
        visitedStationCount = stationIds.size,
        visitedProvinceCount = provinces.size,
        visitedProvinces = provinces.toList(),
        routes = routes,
        maxSegmentPassCount = busiest?.passCount ?: 0,
        highestTier = busiest?.tier,
        cameraCenter = bounds.center(),
        footprintStations = footprintStations.values.toList(),
    )
}

private class EdgeTotal(val points: List<GeoPoint>, var passes: Int = 0)

/** 首次收录各区间时同步更新包围盒，不另建全图点集。 */
private class RouteBounds {
    private var south = Double.POSITIVE_INFINITY
    private var north = Double.NEGATIVE_INFINITY
    private var west = Double.POSITIVE_INFINITY
    private var east = Double.NEGATIVE_INFINITY

    fun include(point: GeoPoint) {
        south = minOf(south, point.lat)
        north = maxOf(north, point.lat)
        west = minOf(west, point.lng)
        east = maxOf(east, point.lng)
    }

    fun center(): GeoPoint? = if (south > north) null else GeoPoint((south + north) / 2, (west + east) / 2)
}
