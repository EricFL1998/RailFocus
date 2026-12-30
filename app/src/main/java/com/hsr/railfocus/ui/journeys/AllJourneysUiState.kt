package com.hsr.railfocus.ui.journeys

import com.hsr.railfocus.domain.model.RouteHeatTier
import com.hsr.railfocus.domain.model.WeightedRouteSegment
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.util.GeoPoint

/**
 * 总旅程视图状态
 *
 * @param routes 按物理铁路区间合并计次并按热度阶梯着色的线路段列表（低次数在前、高次数在顶层）
 * @param maxSegmentPassCount 单段物理区间最高累计经过次数
 * @param highestTier 当前已解锁的最高轨道颜色档位
 * @param cameraCenter 全部线路包围盒的中心（经纬度各自取中点），用于把地图居中到所有线路
 * @param totalFocusMinutes 全部已完成专注的总分钟数
 * @param visitedStationCount 累计已打卡的独立车站数
 * @param visitedProvinceCount 累计已点亮的省级行政区数
 * @param visitedProvinces 已点亮的省级行政区列表
 */
data class AllJourneysUiState(
    val isLoading: Boolean = true,
    val journeyCount: Int = 0,
    val totalDistanceKm: Double = 0.0,
    val totalFocusMinutes: Int = 0,
    val visitedStationCount: Int = 0,
    val visitedProvinceCount: Int = 0,
    val visitedProvinces: List<String> = emptyList(),
    val routes: List<WeightedRouteSegment> = emptyList(),
    val maxSegmentPassCount: Int = 0,
    val highestTier: RouteHeatTier? = null,
    val cameraCenter: GeoPoint? = null,
    val footprintStations: List<Station> = emptyList(),
)
