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
    fun cabinLightingUsesTheSameBoundariesAsTheWindowScene() {
        val track = WindowTrack(samples)
        for ((index, terrain) in samples.withIndex()) {
            val phase = (index + 0.5f) * SAMPLE_WIDTH / SCENERY_WIDTH
            val inTunnel = terrain == WindowLandscape.TUNNEL
            assertEquals(inTunnel, track.isTunnelAt(phase))
            assertEquals(inTunnel, track.isTunnelAt(track.stationaryPhase(phase)))
        }
        val step = SAMPLE_WIDTH / SCENERY_WIDTH
        assertTrue(!track.isTunnelAt(1.999f * step))
        assertTrue(track.isTunnelAt(2.001f * step))
        assertTrue(track.isTunnelAt(2.999f * step))
        assertTrue(!track.isTunnelAt(3.001f * step))
    }

    @Test
    fun cabinLightingHandlesMissingTrackAndRoutesEndingInsideATunnel() {
        assertTrue(!WindowTrack(emptyList()).isTunnelAt(0f))
        val track = WindowTrack(listOf(WindowLandscape.WATERSIDE, WindowLandscape.TUNNEL))
        assertTrue(!track.isTunnelAt(Float.NaN))
        assertTrue(!track.isTunnelAt(-1f))
        assertTrue(track.isTunnelAt(2f * SAMPLE_WIDTH / SCENERY_WIDTH))
    }

    private fun assertContinuous(pieces: List<WindowPiece>) {
        assertTrue(pieces.isNotEmpty())
        for (piece in pieces) {
            assertTrue(piece.width.isFinite() && piece.width > 0f)
        }
        for ((left, right) in pieces.zipWithNext()) {
            assertTrue(left.x < right.x)
            assertEquals(left.x + left.width, right.x, 0.001f)
            assertEquals(left.to, right.from)
        }
    }

    private fun assertTerrain(track: WindowTrack, from: WindowLandscape, to: WindowLandscape) {
        val strip = track.strip
        assertContinuous(strip)
        assertTrue(strip.first().x < 0f)
        assertTrue(strip.last().x + strip.last().width > 0f)
        assertEquals(from, strip.first().from)
        assertEquals(to, strip.last().to)
        assertTrue(strip.none { it.from == WindowLandscape.TUNNEL || it.to == WindowLandscape.TUNNEL })
    }

    @Test
    fun everyTerrainPairJoinsContinuouslyAtEveryDepth() {
        val terrain = WindowLandscape.entries.filterNot { it == WindowLandscape.TUNNEL }
        for (from in terrain) {
            for (to in terrain) {
                val track = WindowTrack(List(16) { from } + List(16) { to })
                assertTerrain(track, from, to)
                assertTrue(track.passages.isEmpty())
            }
        }
    }

    @Test
    fun tunnelHasBothPortalsAndContinuousTerrainUnderneathInEitherDirection() {
        val tunnel = WindowLandscape.TUNNEL
        val route = List(16) { WindowLandscape.FIELDS } +
            List(16) { tunnel } +
            List(16) { WindowLandscape.COAST }
        for (direction in listOf(route, route.reversed())) {
            val track = WindowTrack(direction)
            assertTerrain(track, direction.first(), direction.last())
            val passage = track.passages
            assertContinuous(passage)
            assertTrue(passage.first().from != tunnel)
            assertEquals(tunnel, passage.first().to)
            assertEquals(tunnel, passage.last().from)
            assertTrue(passage.last().to != tunnel)
            assertTrue(passage.all { it.from == tunnel || it.to == tunnel })
        }
    }

    @Test
    fun reducedMotionHoldsOneFrameForEachTerrainIncludingTunnels() {
        val track = WindowTrack(samples.flatMap { scene -> List(10) { scene } })
        fun at(sample: Float) = track.stationaryPhase(sample * SAMPLE_WIDTH / SCENERY_WIDTH)
        assertEquals(at(0f), at(9.9f))
        assertTrue(at(9.9f) < at(10.1f))
        assertEquals(at(20.1f), at(29.9f))
        assertEquals(at(30.1f), at(40f))
    }

    @Test
    fun nextLegStartsOnlyAfterDepartureAndCompletionKeepsTheLastFrame() {
        assertEquals(origin to stop, journey.windowLeg())
        val parked = journey.copy(
            isDwelling = true, currentStation = stop, nextStation = destination, lastStationIndex = 1,
        )
        assertEquals(origin to stop, parked.windowLeg())
        assertEquals(1f, parked.windowFraction())
        val running = parked.copy(isDwelling = false)
        assertEquals(stop to destination, running.windowLeg())
        val route = WindowRoute(journey.windowRoute().zipWithNext(), listOf(samples, samples.reversed()))
        assertEquals(route.position(parked), route.position(running))
        assertEquals(route.position(running), route.position(running.copy(currentStation = stop.copy(name = "乙站"))))
        assertEquals(0f, running.windowFraction())
        val completed = running.copy(isCompleted = true, nextStation = null, lastStationIndex = 2)
        assertEquals(stop to destination, completed.windowLeg())
        assertEquals(stop to destination, journey.copy(isCompleted = true).windowLeg())
        assertEquals(1f, completed.windowFraction())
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
        assertEquals(1f, parked.windowFraction())
    }

    @Test
    fun routeUsesFractionalPositionAndClampsInvalidProgress() {
        val route = WindowRoute(journey.windowRoute().zipWithNext(), listOf(samples, samples.reversed()))
        fun position(fraction: Float): Float = requireNotNull(route.position(
            journey.copy(legProgress = fraction, overallProgress = 0.9f)
        )).phase
        assertEquals(0f, position(Float.NaN))
        assertEquals(0f, position(-0.1f))
        assertTrue(position(0.499f) < position(0.5f))
        assertEquals(4f * SAMPLE_WIDTH / SCENERY_WIDTH, position(1.1f), 0.0001f)
    }

    @Test
    fun scrollTracksSpeedAndContinuesAcrossCycles() {
        for (speed in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(0.4f, advanceScenery(0.4f, 1_000L, speed), 0f)
        }
        val full = advanceScenery(0f, 1_000L, 300f)
        assertTrue(full > 0f)
        assertEquals(full / 2f, advanceScenery(0f, 1_000L, 150f), 0.00001f)
        assertEquals(full, advanceScenery(0f, 2_000L, 150f), 0.00001f)
        assertEquals(1f + full / 2f, advanceScenery(1f - full / 2f, 1_000L, 300f), 0.00001f)
    }
}
