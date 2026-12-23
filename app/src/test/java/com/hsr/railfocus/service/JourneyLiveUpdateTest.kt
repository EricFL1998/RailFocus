package com.hsr.railfocus.service

import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyLiveUpdateTest {
    private fun route(vararg lengths: Double, total: Double = lengths.sum()): LiveRoute {
        val stations = List(lengths.size + 1) { Station(id = it.toString()) }
        val edges = lengths.mapIndexed { i, km ->
            PathResult.PathEdge(stations[i], stations[i + 1], 5, "", km)
        }
        return LiveRoute(PathResult(stations, lengths.size * 5, total, edges))
    }

    @Test
    fun countdownKeepsSecondsAndAddsHoursWhenNeeded() {
        assertEquals("1:03:18", formatLiveCountdown(3798))
        assertEquals("1:00:00", formatLiveCountdown(3600))
        assertEquals("59:59", formatLiveCountdown(3599))
        assertEquals("00:09", formatLiveCountdown(9))
        assertEquals("00:00", formatLiveCountdown(-1))
    }

    @Test
    fun directRouteUsesOnlyTheTwoTerminalIcons() {
        assertTrue(LiveRoute().points.isEmpty())
        val direct = route(73.0)
        assertTrue(direct.points.isEmpty())
        assertEquals(0, direct.position(0, 0f))
        assertEquals(LiveRoute.LENGTH, direct.position(0, 1f))
    }

    @Test
    fun markersAndTrainFollowUnequalDistances() {
        val route = route(12.0, 17.0, 34.0, 23.0, 14.0)
        assertEquals(listOf(1200, 2900, 6300, 8600), route.points)
        assertEquals(4600, route.position(2, 0.5f))
        route.points.forEachIndexed { i, point ->
            assertEquals(point, route.position(i, 1f))
            assertEquals(point, route.position(i + 1, 0f))
        }
    }

    @Test
    fun longRoutesRetainRealStationPositionsWithFixedEnds() {
        for (segments in 1..99) {
            val route = route(*DoubleArray(segments) { (it % 5 + 1).toDouble() })
            assertEquals(minOf(4, segments - 1), route.points.size)
            assertEquals(0, route.position(0, 0f))
            assertEquals(LiveRoute.LENGTH, route.position(segments - 1, 1f))
            val stops = (1 until segments).map { route.position(it, 0f) }
            assertTrue(stops.containsAll(route.points))
            assertTrue(route.points.zipWithNext().all { (start, end) -> start < end })
        }
    }

    @Test
    fun olderJourneysUseAvailableDistanceForMissingSections() {
        assertEquals(listOf(1200, 8000), route(12.0, 0.0, 20.0, total = 100.0).points)
        assertEquals(listOf(5000), route(0.0, 0.0).points)
    }

    @Test
    fun compactTitleLeavesTheStationAndSpeedInTheBody() {
        fun details(station: String? = null, paused: Boolean = false, next: String = "乐清", alert: String? = null) =
            liveJourneyDetails("福鼎", next, 199, station, alert, paused)
        assertEquals("下一站 乐清 · 199 km/h", details())
        assertEquals("行驶中 · 199 km/h", details(next = "福鼎"))
        assertEquals("即将到站 · 199 km/h", details(next = "福鼎", alert = "前方到站: 福鼎"))
        assertEquals("停靠 乐清", details("乐清", next = "福鼎"))
        assertEquals("停靠 乐清 · 下一站 瑞安", details("乐清", next = "瑞安"))
        assertEquals("已暂停", details("乐清", paused = true))
    }
}
