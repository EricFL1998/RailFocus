package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CarriagePlatformTest {
    private val origin = Station("nj", "南京南", "南京南站")
    private val stop = Station("cz", "常州北")
    private val destination = Station("sh", "上海虹桥", "虹桥站")
    private val journey = FocusSessionUiState(
        startStation = origin,
        endStation = destination,
        currentStation = origin,
        nextStation = stop,
        legDistanceKm = 12f,
    )

    @Test
    fun departureAndArrivalUseTheNearestStationWithinTwoPointFourKilometres() {
        assertPlatform(journey, "南京南站", 0f)
        assertPlatform(journey.copy(legProgress = 0.1f), "南京南站", -0.5f)
        assertPlatform(journey.copy(legProgress = 0.9f), "常州北", 0.5f)
        val cruising = requireNotNull(journey.copy(legProgress = 0.5f).carriagePlatform())
        assertEquals(1f, abs(cruising.phase), 0.0001f)
    }

    @Test
    fun shortJustGoLegKeepsTheMiddleClearAndUsesTheActualNextStation() {
        val short = journey.copy(isJustGo = true, endStation = origin, legDistanceKm = 2f)
        assertPlatform(short.copy(legProgress = 0.175f), "南京南站", -0.5f)
        assertPlatform(short.copy(legProgress = 0.825f), "常州北", 0.5f)
        for (progress in listOf(0.36f, 0.5f, 0.64f)) {
            val platform = requireNotNull(short.copy(legProgress = progress).carriagePlatform())
            assertEquals(1f, abs(platform.phase), 0.0001f)
        }
    }

    @Test
    fun dwellingShowsTheReachedStationEvenAfterTheTimerSwitchesLegs() {
        val dwelling = journey.copy(
            currentStation = stop, nextStation = destination, legProgress = 1f, isDwelling = true,
        )
        assertPlatform(dwelling, "常州北", 0f)
        val justGo = dwelling.copy(
            isJustGo = true, endStation = origin, currentStation = null,
            reachedStations = listOf(origin, stop), legDistanceKm = 0f,
        )
        assertPlatform(justGo, "常州北", 0f)
    }

    @Test
    fun justGoKeepsItsArrivalDirectionUntilDeparture() {
        val previous = origin.copy(lng = 120.3)
        val arrived = stop.copy(lng = 119.9)
        val dwelling = journey.copy(
            isJustGo = true, isDwelling = true, currentStation = arrived,
            reachedStations = listOf(previous, arrived), nextStation = null,
        )
        assertTrue(dwelling.isCarriageLeftward)
        assertTrue(dwelling.copy(nextStation = previous).isCarriageLeftward)
        assertFalse(dwelling.copy(isDwelling = false, nextStation = previous).isCarriageLeftward)
    }

    @Test
    fun signStaysInPlaceForOneStopButChangesOnAnotherVisit() {
        val approach = journey.copy(legProgress = 0.95f, sessionStartTimeMillis = 123456)
        val parked = approach.copy(
            currentStation = stop, nextStation = destination, lastStationIndex = 1, isDwelling = true,
        )
        val leaving = parked.copy(legProgress = 0.02f, isDwelling = false)
        fun seed(state: FocusSessionUiState) = requireNotNull(state.carriagePlatform()).signSeed
        assertEquals(seed(approach), seed(parked))
        assertEquals(seed(parked), seed(parked.copy(isPaused = true)))
        assertEquals(seed(parked), seed(leaving))
        assertNotEquals(seed(parked), seed(parked.copy(lastStationIndex = 3)))
        assertNotEquals(seed(parked), seed(parked.copy(sessionStartTimeMillis = 123457)))
    }

    @Test
    fun windowFrameCanCoverTheEdgeOfTheLettersButNeverAnEntireLetter() {
        for ((window, text) in listOf(160f to 62f, 160f to 130f, 74f to 56f)) {
            val centers = (0..256).map { signCenter(window, text, it, 0) }
            val left = centers.min() - text / 2f
            val right = centers.max() + text / 2f - window
            assertTrue(left in -1.3f..-0.1f)
            assertTrue(right in 0.1f..1.3f)
            assertTrue(centers.any { abs(it - window / 2f) < 3f })
        }
    }

    @Test
    fun finalArrivalUsesTheDestinationWhenTheNextStationIsCleared() {
        val arrived = journey.copy(nextStation = null, legProgress = 1f, overallProgress = 1f)
        assertPlatform(arrived, "虹桥站", 0f)
        assertPlatform(journey.copy(isCompleted = true, nextStation = null, legDistanceKm = 0f), "虹桥站", 0f)
    }

    @Test
    fun missingDistanceOrStoppedSessionDoesNotLeaveAPlatformOnScreen() {
        for (distance in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertNull(journey.copy(legDistanceKm = distance).carriagePlatform())
        }
        assertNull(journey.copy(isStopped = true, isDwelling = true).carriagePlatform())
        assertNull(FocusSessionUiState().carriagePlatform())
    }

    @Test
    fun platformMotionSlowsNearTheStopAndAcceleratesInTheOppositeDirection() {
        assertEquals(0f, platformOffset(0f), 0.0001f)
        for (direction in listOf(1f, -1f)) {
            val middle = platformOffset(0.5f * direction)
            val edge = platformOffset(direction)
            assertEquals(0.25f * direction, middle, 0.0001f)
            assertEquals(direction, edge, 0.0001f)
            assertTrue(abs(middle) < abs(edge - middle))
        }
    }

    private fun assertPlatform(state: FocusSessionUiState, name: String, phase: Float) {
        val platform = requireNotNull(state.carriagePlatform())
        assertEquals(name, platform.name)
        assertEquals(phase, platform.phase, 0.0001f)
    }
}
