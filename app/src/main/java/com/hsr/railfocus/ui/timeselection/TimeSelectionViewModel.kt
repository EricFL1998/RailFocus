package com.hsr.railfocus.ui.timeselection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.data.repository.StationRepository
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.service.DestinationCalculator
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.util.GeoPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 时间选择页面 ViewModel
 * 
 * 管理：
 * - 当前出发站
 * - 选择的时长
 * - 可达目的地列表
 * - 车站搜索
 */
@HiltViewModel
class TimeSelectionViewModel @Inject constructor(
    private val destinationCalculator: DestinationCalculator,
    private val stationRepository: StationRepository,
    private val railGraph: RailGraph,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TimeSelectionUiState())
    val uiState: StateFlow<TimeSelectionUiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<Station>>(emptyList())
    val searchResults: StateFlow<List<Station>> = _searchResults.asStateFlow()

    private var searchJob: Job? = null
    private var calculationJob: Job? = null
    private var geometryJob: Job? = null

    init {
        // 延迟全站搜索列表的重载，仅在用户唤起搜索时按需加载，去除启动时全表排序的CPU阻塞
        _uiState.update { it.copy(selectedDuration = it.minDuration) }
    }

    /**
     * 初始化出发站
     */
    fun initializeWithStation(station: Station) {
        setStartStation(station)
    }

    /**
     * 设置出发站
     */
    fun setStartStation(station: Station) {
        replaceOrigin(station, _uiState.value.selectedDuration, showLoading = true)
    }

    private fun replaceOrigin(station: Station, duration: Int?, showLoading: Boolean) {
        geometryJob?.cancel()
        _uiState.update {
            it.copy(
                startStation = station,
                selectedDuration = duration,
                selectedDestination = null,
                selectedDestinationIndex = 0,
                selectedRouteSegments = emptyList(),
                destinations = emptyList(),
                isCalculating = showLoading && duration != null,
            )
        }
        duration?.let(::onDurationSelected)
    }

    /**
     * 更新出发站（从搜索选择或重新进入路线选择）
     * 重置时间到最小，清除旧目的地和路径，并重新计算
     */
    fun updateStartStation(station: Station) {
        _searchQuery.value = ""
        // 如果是同一个车站且已经有数据，直接返回
        if (_uiState.value.startStation.id == station.id && _uiState.value.destinations.isNotEmpty()) {
            return
        }

        replaceOrigin(station, _uiState.value.minDuration, showLoading = false)
    }

    /**
     * 选择时长后，计算可达目的地，并默认选中旅行时长最接近所选时间的目的地
     */
    fun onDurationSelected(duration: Int) {
        calculationJob?.cancel()
        calculationJob = null

        // 立即更新 UI 中的选中数值，但不清除目的地列表，防止地图变白。
        // 同时不要重置 selectedDestinationIndex：计算期间保持当前选中项，
        // 否则新结果出来前会先跳到第一个，再跳到最接近时间的那个，造成闪烁。
        _uiState.update {
            it.copy(
                selectedDuration = duration,
                // selectedDestination = null, // 关键：不要在这里清除，保持旧路径直到新结果出来
                // isCalculating = true // 关键：不要立即触发 loading 导致的 UI 震荡
            )
        }

        // 在后台线程计算：Dijkstra + 路径回溯曾跑在主线程，
        // 阻塞滑动手势的帧渲染，造成改变时长时明显卡顿。
        calculationJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val startStation = _uiState.value.startStation
                val isCached = destinationCalculator.hasCache(startStation.id, duration)

                if (!isCached) {
                    // 如果没缓存，稍微等一下再显示 Loading，防止闪烁
                    delay(200)
                    _uiState.update { it.copy(isCalculating = true) }
                }

                val rawDestinations = destinationCalculator.calculateDestinations(
                    startStation = startStation,
                    durationMinutes = duration
                )
                // 没有符合当前时长的目的地时仍可漫游，但没有任何区间的车站不能发车。
                val destinations = if (duration == _uiState.value.minDuration && railGraph.canDepart(startStation.id)) {
                    listOf(DestinationOption.justGo(startStation)) + rawDestinations
                } else {
                    rawDestinations
                }

                // 默认选中旅行时长最接近所选时间的常规目的地（并列时取较早的一个；无常规站点时回落到 ???）
                val closestIndex = destinations.indices
                    .filter { !destinations[it].isJustGo }
                    .minByOrNull { index ->
                        kotlin.math.abs(destinations[index].travelTimeMinutes - duration)
                    } ?: 0
                val chosen = destinations.getOrNull(closestIndex)
                val chosenSegments = if (chosen != null && !chosen.isJustGo && chosen.pathStations.size >= 2) {
                    railGraph.getRouteSegmentGeometries(chosen.pathStations)
                } else {
                    emptyList()
                }

                ensureActive()
                _uiState.update {
                    if (it.startStation.id != startStation.id || it.selectedDuration != duration) return@update it
                    it.copy(
                        destinations = destinations,
                        selectedDestinationIndex = closestIndex,
                        selectedDestination = chosen,
                        selectedRouteSegments = chosenSegments,
                        isCalculating = false
                    )
                }
            } catch (_: CancellationException) {
            } catch (e: Exception) {
                _uiState.update { it.copy(isCalculating = false, error = e.message) }
            }
        }
    }

    /**
     * 选择目的地（按索引）
     */
    fun onDestinationSelected(index: Int) {
        val chosen = _uiState.value.destinations.getOrNull(index)
        _uiState.update {
            it.copy(
                selectedDestinationIndex = index,
                selectedDestination = chosen,
                selectedRouteSegments = emptyList(),
            )
        }
        geometryJob?.cancel()
        if (chosen != null && !chosen.isJustGo && chosen.pathStations.size >= 2) {
            val targetId = chosen.station.id
            geometryJob = viewModelScope.launch(Dispatchers.Default) {
                val segments = railGraph.getRouteSegmentGeometries(chosen.pathStations)
                _uiState.update { state ->
                    val current = state.selectedDestination
                    if (current != null && !current.isJustGo && current.station.id == targetId) {
                        state.copy(selectedRouteSegments = segments)
                    } else state
                }
            }
        }
    }

    /**
     * 搜索车站（带防抖）
     */
    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(300) // 防抖 300ms
            _searchResults.value = stationRepository.searchDepartures(query)
        }
    }

    /**
     * 显示/隐藏搜索面板
     */
    fun setShowStationSearch(show: Boolean) {
        _uiState.update { it.copy(showStationSearch = show) }
        if (show) {
            // 打开时重置搜索，只列出已接入路网的车站。
            _searchQuery.value = ""
            searchJob?.cancel()
            searchJob = viewModelScope.launch {
                _searchResults.value = stationRepository.searchDepartures("")
            }
        }
    }

    /**
     * 清除缓存的目的地数据
     */
    fun clearCache() {
        calculationJob?.cancel()
        calculationJob = null
        _uiState.update {
            it.copy(
                destinations = emptyList(),
                selectedDestination = null,
                isCalculating = false
            )
        }
    }

    /**
     * 重置到指定车站（通常是 GPS 站）并重置所有选择状态
     */
    fun resetToStation(station: Station) {
        _searchQuery.value = ""
        replaceOrigin(station, _uiState.value.minDuration, showLoading = true)
    }

    /**
     * 重置到最小可选时间
     */
    fun resetToMinimum() {
        val min = _uiState.value.minDuration
        onDurationSelected(min)
    }
}

data class TimeSelectionUiState(
    val startStation: Station = Station.DEFAULT,
    val selectedDuration: Int? = null,
    val minDuration: Int = 15,
    val maxDuration: Int = 300,
    val destinations: List<DestinationOption> = emptyList(),
    val isCalculating: Boolean = false,
    val showStationSearch: Boolean = false,
    val selectedDestinationIndex: Int = 0,
    val selectedDestination: DestinationOption? = null,
    val selectedRouteSegments: List<List<GeoPoint>> = emptyList(),
    val error: String? = null
)
