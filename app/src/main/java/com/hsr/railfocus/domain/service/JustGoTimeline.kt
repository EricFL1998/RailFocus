package com.hsr.railfocus.domain.service

import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.journey.TrainSpeedModel

/** 每段只在加入路线时计算一次时刻和累计里程。到站秒开始停靠，发车秒开始下一段。 */
internal class JustGoTimeline {
    class Leg(val edge: PathResult.PathEdge, previous: Leg?) {
        val startSec = previous?.departureSec ?: 0
        val durationSec = (edge.durationMin * 60).coerceAtLeast(60)
        val arrivalSec = startSec + durationSec
        val dwellSec = (TrainSpeedModel.dwellMinutesFor(edge.to.id) * 60).coerceAtLeast(60)
        val departureSec: Int = arrivalSec + dwellSec

        // 旧车票可能缺失距离，模拟行驶沿用 1 km 下限，票面里程仍取原始边数据。
        val distanceKm = edge.distanceKm.toFloat().coerceAtLeast(1f)
        val distanceBeforeKm = previous?.distanceAtArrivalKm ?: 0f
        val distanceAtArrivalKm: Float = distanceBeforeKm + distanceKm
    }

    data class PassedStops(val arrivals: Int, val departures: Int)

    private val entries = mutableListOf<Leg>()
    val legs: List<Leg> get() = entries

    fun append(edge: PathResult.PathEdge) {
        entries.add(Leg(edge, entries.lastOrNull()))
    }

    fun passedStops(elapsedSec: Int): PassedStops {
        val index = entries.binarySearchBy(elapsedSec) { it.departureSec }
        val departures = if (index >= 0) index + 1 else -index - 1
        val next = entries.getOrNull(departures)
        val arrivals = if (next != null && elapsedSec >= next.arrivalSec) departures + 1 else departures
        return PassedStops(arrivals, departures)
    }

    /** 从上次已发车的位置继续。休眠期间错过的站点仍需依次处理，末站无后续线路时重试选路。 */
    fun nextLegIndex(elapsedSec: Int, emittedDepartures: Int): Int {
        val index = minOf(emittedDepartures, entries.lastIndex)
        if (elapsedSec >= entries[index].startSec) return index
        return passedStops(elapsedSec).departures
    }
}
