package com.hsr.railfocus.ui.home.components

import com.hsr.railfocus.ui.history.TrainTicketModel
import java.time.YearMonth

data class DataStats(
    val totalJourneys: Int,
    val totalFocusMinutes: Int,
    val totalDistanceKm: Double,
    val uniqueCities: Int,
    val longestJourneyKm: Double,
    val shortestJourneyKm: Double,
    val equatorLoops: Double,
    val chinaCrossings: Double,
    val averageFocusMinutes: Int,
    val monthlyHeatmap: Map<YearMonth, MonthlyHeatmapMonth>,
    val topDestinations: List<Pair<String, Int>>,
)

/** 仅统计已完成的旅程。与票夹当前的筛选和排序无关。 */
internal fun List<TrainTicketModel>.calculateDataStats(): DataStats {
    val records = mapNotNull { if (it.isCompleted) it.record else null }
    val totalJourneys = records.size
    val totalFocusMinutes = records.sumOf { it.actualDurationMin }
    val totalDistanceKm = records.sumOf { it.path.totalDistanceKm }
    val cities = records.groupingBy { it.endStation.city }.eachCount()
    val longestJourneyKm = records.maxOfOrNull { it.path.totalDistanceKm } ?: 0.0
    val shortestJourneyKm = records.minOfOrNull { it.path.totalDistanceKm } ?: 0.0
    val averageFocusMinutes = if (totalJourneys > 0) totalFocusMinutes / totalJourneys else 0
    val equatorLoops = if (totalDistanceKm > 0) totalDistanceKm / 40075.0 else 0.0
    val chinaCrossings = if (totalDistanceKm > 0) totalDistanceKm / 5500.0 else 0.0

    val monthlyHeatmap = buildHeatmapByMonth(records)

    val topDestinations = cities.toList().sortedByDescending { it.second }.take(3)

    return DataStats(
        totalJourneys = totalJourneys,
        totalFocusMinutes = totalFocusMinutes,
        totalDistanceKm = totalDistanceKm,
        uniqueCities = cities.size,
        longestJourneyKm = longestJourneyKm,
        shortestJourneyKm = shortestJourneyKm,
        equatorLoops = equatorLoops,
        chinaCrossings = chinaCrossings,
        averageFocusMinutes = averageFocusMinutes,
        monthlyHeatmap = monthlyHeatmap,
        topDestinations = topDestinations,
    )
}
