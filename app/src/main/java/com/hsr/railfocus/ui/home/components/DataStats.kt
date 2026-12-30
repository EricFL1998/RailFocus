package com.hsr.railfocus.ui.home.components

import com.hsr.railfocus.ui.history.TrainTicketModel
import java.time.YearMonth

data class FocusDurationGroup(val range: Int, val count: Int, val minutes: Int)
data class DestinationTotals(val count: Int, val minutes: Int, val km: Double)
data class JourneyExtreme(val origin: String, val destination: String, val minutes: Int, val km: Double)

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
    val focusDurationGroups: List<FocusDurationGroup> = emptyList(),
    val destinationTotals: Map<String, DestinationTotals> = emptyMap(),
    val longestJourney: JourneyExtreme? = null,
    val shortestJourney: JourneyExtreme? = null,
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
    val focusDurationGroups = (0..2).map { range ->
        val matching = records.filter { (when {
            it.actualDurationMin < 30 -> 0
            it.actualDurationMin < 60 -> 1
            else -> 2
        }) == range }
        FocusDurationGroup(range, matching.size, matching.sumOf { it.actualDurationMin })
    }
    val destinationTotals = records.groupBy { it.endStation.city }.mapValues { (_, trips) ->
        DestinationTotals(trips.size, trips.sumOf { it.actualDurationMin }, trips.sumOf { it.path.totalDistanceKm })
    }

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
        focusDurationGroups = focusDurationGroups,
        destinationTotals = destinationTotals,
        longestJourney = records.maxByOrNull { it.path.totalDistanceKm }?.let {
            JourneyExtreme(it.startStation.name, it.endStation.name, it.actualDurationMin, it.path.totalDistanceKm)
        },
        shortestJourney = records.minByOrNull { it.path.totalDistanceKm }?.let {
            JourneyExtreme(it.startStation.name, it.endStation.name, it.actualDurationMin, it.path.totalDistanceKm)
        },
    )
}
