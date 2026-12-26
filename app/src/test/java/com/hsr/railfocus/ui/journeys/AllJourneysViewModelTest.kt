package com.hsr.railfocus.ui.journeys

import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.RouteHeatTier
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.usecase.GetJourneyHistoryUseCase
import com.hsr.railfocus.util.GeoPoint
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AllJourneysViewModelTest {
    private val a = Station(id = "a", name = "上海虹桥", province = "上海")
    private val b = Station(id = "b", name = "杭州东", province = "浙江")
    private val c = Station(id = "c", name = "南京南", province = "江苏")
    private val records = MutableStateFlow<List<JourneyRecord>>(emptyList())
    private val history = mockk<GetJourneyHistoryUseCase>()
    private val graph = mockk<RailGraph>()

    private fun trip(id: String, start: Station, end: Station) = JourneyRecord(
        id = id,
        startStation = start,
        endStation = end,
        plannedDurationMin = 45,
        actualDurationMin = 40,
        path = PathResult(listOf(start, end), 45, 150.0, emptyList()),
        createdAt = 0L,
    )

    @Test
    fun `drawer and overview share one read and expired data never replays on reopening`() = runTest {
        records.value = listOf(trip("1", a, b))
        every { history() } returns records
        coEvery { graph.resolveRouteEdgesWithGeometry(any()) } returns listOf(
            "ab" to listOf(GeoPoint(30.0, 120.0), GeoPoint(31.0, 121.0)),
        )
        val state = allJourneysState(backgroundScope, history, graph)
        runCurrent()
        verify(exactly = 0) { history() }

        val drawer = backgroundScope.launch { state.collect {} }
        runCurrent()
        assertEquals(1, state.value.journeyCount)
        drawer.cancel()
        advanceTimeBy(250)
        val overview = backgroundScope.launch { state.collect {} }
        runCurrent()
        assertFalse(state.value.isLoading)
        verify(exactly = 1) { history() }
        coVerify(exactly = 1) { graph.resolveRouteEdgesWithGeometry(any()) }

        overview.cancel()
        advanceTimeBy(5_001)
        runCurrent()
        assertEquals(0, records.subscriptionCount.value)
        assertEquals(AllJourneysUiState(), state.value)
        records.value = emptyList()
        backgroundScope.launch { state.collect {} }
        runCurrent()
        assertEquals(AllJourneysUiState(isLoading = false), state.value)
        verify(exactly = 2) { history() }
    }

    @Test
    fun `repeated paths resolve once and reverse edges merge without losing bounds or legacy tickets`() = runTest {
        val legacy = trip("4", b, c)
        records.value = listOf(
            trip("1", a, b),
            trip("2", a, b),
            trip("3", b, a),
            legacy.copy(path = legacy.path.copy(path = emptyList())),
            trip("5", a, c).copy(status = JourneyStatus.CANCELLED),
            trip("6", a, c).copy(status = JourneyStatus.ACTIVE),
        )
        every { history() } returns records
        val ab = listOf(GeoPoint(31.0, 121.0), GeoPoint(30.0, 120.0))
        coEvery { graph.resolveRouteEdgesWithGeometry(listOf(a, b)) } returns listOf("ab" to ab)
        coEvery { graph.resolveRouteEdgesWithGeometry(listOf(b, a)) } returns listOf("ab" to ab.reversed())
        coEvery { graph.resolveRouteEdgesWithGeometry(listOf(b, c)) } returns listOf(
            "bc" to listOf(GeoPoint(30.0, 120.0), GeoPoint(33.0, 117.0), GeoPoint(32.0, 119.0)),
        )
        val state = allJourneysState(backgroundScope, history, graph)
        backgroundScope.launch { state.collect {} }
        runCurrent()

        val loaded = state.value
        assertEquals(4, loaded.journeyCount)
        assertEquals(600.0, loaded.totalDistanceKm, 0.0)
        assertEquals(160, loaded.totalFocusMinutes)
        assertEquals(2, loaded.visitedStationCount)
        assertEquals(listOf("上海市", "浙江省"), loaded.visitedProvinces)
        assertEquals(listOf(1, 3), loaded.routes.map { it.passCount })
        assertEquals(3, loaded.maxSegmentPassCount)
        assertEquals(RouteHeatTier.fromCount(3), loaded.highestTier)
        val center = requireNotNull(loaded.cameraCenter)
        assertEquals(31.5, center.latitude, 0.0)
        assertEquals(119.0, center.longitude, 0.0)
        coVerify(exactly = 1) { graph.resolveRouteEdgesWithGeometry(listOf(a, b)) }
    }

    @Test
    fun `a newer history cancels obsolete geometry work`() = runTest {
        records.value = listOf(trip("1", a, b))
        every { history() } returns records
        coEvery { graph.resolveRouteEdgesWithGeometry(any()) } coAnswers { awaitCancellation() }
        val state = allJourneysState(backgroundScope, history, graph)
        backgroundScope.launch { state.collect {} }
        runCurrent()
        assertTrue(state.value.isLoading)
        coVerify(exactly = 1) { graph.resolveRouteEdgesWithGeometry(any()) }

        records.value = emptyList()
        runCurrent()
        assertFalse(state.value.isLoading)
        assertNull(state.value.cameraCenter)
        assertNull(state.value.highestTier)
    }
}
