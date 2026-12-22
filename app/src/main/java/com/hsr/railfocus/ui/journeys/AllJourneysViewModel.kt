package com.hsr.railfocus.ui.journeys

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.RouteHeatTier
import com.hsr.railfocus.domain.model.WeightedRouteSegment
import com.hsr.railfocus.domain.usecase.GetJourneyHistoryUseCase
import com.hsr.railfocus.util.ProvinceFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import org.maplibre.android.geometry.LatLng
import javax.inject.Inject

/**
 * 总旅程视图 ViewModel
 *
 * 汇总全部已完成的旅程，按物理铁路区间累计经过次数（双向合并），
 * 输出带有热度色阶的线路集合交给地图渲染。
 */
@HiltViewModel
class AllJourneysViewModel @Inject constructor(
    private val getJourneyHistoryUseCase: GetJourneyHistoryUseCase,
    private val railGraph: RailGraph,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AllJourneysUiState())
    val uiState: StateFlow<AllJourneysUiState> = _uiState.asStateFlow()

    init {
        getJourneyHistoryUseCase()
            .onEach { records ->
                val completed = records.filter { it.status == JourneyStatus.COMPLETED }
                val (weightedSegments, visitedStations, visitedProvinces) = withContext(Dispatchers.Default) {
                    val edgeCounts = LinkedHashMap<String, Int>()
                    val edgePolylines = LinkedHashMap<String, List<LatLng>>()

                    for (record in completed) {
                        val stations = record.path.path.takeIf { it.size >= 2 }
                            ?: listOf(record.startStation, record.endStation)
                        val edges = railGraph.resolveRouteEdgesWithGeometry(stations)
                        for ((edgeKey, geoPoints) in edges) {
                            edgeCounts[edgeKey] = (edgeCounts[edgeKey] ?: 0) + 1
                            if (!edgePolylines.containsKey(edgeKey)) {
                                edgePolylines[edgeKey] = geoPoints.map { pt -> LatLng(pt.lat, pt.lng) }
                            }
                        }
                    }

                    // 按经过次数升序排列：低频路线铺底，高频稀有路线（金/绯红/星穹）永远渲染在最上层
                    val segments = edgeCounts.entries
                        .sortedBy { it.value }
                        .mapNotNull { (key, count) ->
                            val pts = edgePolylines[key] ?: return@mapNotNull null
                            WeightedRouteSegment(
                                points = pts,
                                passCount = count,
                                tier = RouteHeatTier.fromCount(count),
                            )
                        }

                    val allStations = completed.flatMap { it.path.path }.filter { it.name.isNotBlank() }
                    val uniqueStations = allStations.distinctBy { it.id.ifBlank { it.name } }
                    val provinces = uniqueStations
                        .map { ProvinceFormatter.format(it.province, it.city) }
                        .filter { it.isNotBlank() }
                        .distinct()

                    Triple(segments, uniqueStations, provinces)
                }

                val maxPassCount = weightedSegments.maxOfOrNull { it.passCount } ?: 0
                val points = weightedSegments.flatMap { it.points }
                _uiState.value = AllJourneysUiState(
                    isLoading = false,
                    journeyCount = completed.size,
                    totalDistanceKm = completed.sumOf { it.path.totalDistanceKm },
                    totalFocusMinutes = completed.sumOf { it.actualDurationMin },
                    visitedStationCount = visitedStations.size,
                    visitedProvinceCount = visitedProvinces.size,
                    visitedProvinces = visitedProvinces,
                    routes = weightedSegments,
                    maxSegmentPassCount = maxPassCount,
                    highestTier = if (maxPassCount > 0) RouteHeatTier.fromCount(maxPassCount) else null,
                    cameraCenter = points.takeIf { it.isNotEmpty() }?.let { all ->
                        LatLng(
                            (all.minOf { point -> point.latitude } + all.maxOf { point -> point.latitude }) / 2,
                            (all.minOf { point -> point.longitude } + all.maxOf { point -> point.longitude }) / 2,
                        )
                    },
                )
            }
            .launchIn(viewModelScope)
    }
}
