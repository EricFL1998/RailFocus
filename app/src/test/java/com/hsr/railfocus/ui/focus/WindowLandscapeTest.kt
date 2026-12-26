package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.WindowLandscape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowLandscapeTest {
    private val origin = Station(id = "甲")
    private val stop = Station(id = "乙")
    private val destination = Station(id = "丙")
    private val journey = FocusSessionUiState(
        startStation = origin,
        endStation = destination,
        path = PathResult(listOf(origin, stop, destination), 30, 90.0, emptyList()),
    )
    private val samples = listOf(
        WindowLandscape.CITY, WindowLandscape.FIELDS, WindowLandscape.TUNNEL, WindowLandscape.COAST,
    )

    @Test
    fun nextLegStartsOnlyAfterDepartureAndCompletionKeepsTheLastFrame() {
        assertEquals(origin to stop, journey.windowLeg())
        val parked = journey.copy(
            isDwelling = true, currentStation = stop, nextStation = destination, lastStationIndex = 1,
        )
        assertEquals(origin to stop, parked.windowLeg())
        assertEquals(samples.last(), parked.windowLandscape(samples))
        val running = parked.copy(isDwelling = false)
        assertEquals(stop to destination, running.windowLeg())
        assertEquals(samples.first(), running.windowLandscape(samples))
        val completed = running.copy(isCompleted = true, nextStation = null, lastStationIndex = 2)
        assertEquals(stop to destination, completed.windowLeg())
        assertEquals(stop to destination, journey.copy(isCompleted = true).windowLeg())
        assertEquals(samples.last(), completed.windowLandscape(samples))
    }

    @Test
    fun justGoUsesTheReachedStationsWhileThePathIsBeingExtended() {
        val open = journey.copy(path = null, isJustGo = true, endStation = origin, currentStation = origin)
        assertEquals(origin to null, open.windowLeg())
        val running = open.copy(currentStation = stop, nextStation = destination, lastStationIndex = 1)
        assertEquals(stop to destination, running.windowLeg())
        val parked = running.copy(
            isDwelling = true, currentStation = null, nextStation = null, lastStationIndex = 2,
            reachedStations = listOf(stop, destination),
        )
        assertEquals(stop to destination, parked.windowLeg())
        assertEquals(stop to destination, parked.copy(nextStation = origin).windowLeg())
        assertEquals(samples.last(), parked.windowLandscape(samples))
    }

    @Test
    fun sampleBoundariesUseLegProgressAndClampInvalidValues() {
        val state = journey.copy(overallProgress = 0.9f)
        fun sample(progress: Float) = state.copy(legProgress = progress).windowLandscape(samples)
        assertEquals(samples.first(), sample(Float.NaN))
        assertEquals(samples.first(), sample(-0.1f))
        assertEquals(samples[1], sample(0.499f))
        assertEquals(samples[2], sample(0.5f))
        assertEquals(samples.last(), sample(1f))
        assertEquals(samples.last(), sample(1.1f))
        assertEquals(WindowLandscape.MOUNTAINS, state.windowLandscape(emptyList()))
    }

    @Test
    fun scrollTracksSpeedAndWrapsWithoutLosingTheRemainder() {
        for (speed in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(0.4f, advanceScenery(0.4f, 1_000L, speed), 0f)
        }
        val full = advanceScenery(0f, 1_000L, 300f)
        assertTrue(full > 0f)
        assertEquals(full / 2f, advanceScenery(0f, 1_000L, 150f), 0.00001f)
        assertEquals(full, advanceScenery(0f, 2_000L, 150f), 0.00001f)
        assertEquals(full / 2f, advanceScenery(1f - full / 2f, 1_000L, 300f), 0.00001f)
    }
}
