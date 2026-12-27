package com.hsr.railfocus.domain.service

import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.repository.RailNetwork
import com.hsr.railfocus.domain.repository.VisitedStations
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationCalculatorTest {
    private val graph = mockk<RailNetwork>()
    private val visits = mockk<VisitedStations>()
    private val calculator = DestinationCalculator(graph, visits)
    private val origin = Station(id = "A")

    private fun route(id: String, minutes: Int) =
        PathResult(listOf(origin, Station(id = id)), minutes, 50.0, emptyList())

    @Test
    fun preservesTiesAndVisitsAcrossCachedTimeWindows() = runTest {
        coEvery { visits.getAllVisitedStationIds() } returns listOf("B")
        coEvery { graph.findAllReachablePathsWithinDuration("A", 15, 6, 9) } returns linkedMapOf(
            "B" to route("B", 9),
            "D" to route("D", 15),
            "C" to route("C", 15),
            "E" to route("E", 14),
        )
        coEvery { graph.findAllReachablePathsWithinDuration("A", 300, 30, 270) } returns
            mapOf("B" to route("B", 270))

        val options = calculator.calculateDestinations(origin, 15)
        assertEquals(listOf("E", "D", "C", "B"), options.map { it.station.id })
        assertEquals(options.first(), calculator.getBestDestination(origin, 15))
        assertTrue(calculator.calculateDestinations(origin, 300).single().isVisited)
        coVerify(exactly = 1) { graph.findAllReachablePathsWithinDuration("A", 15, 6, 9) }
        coVerify(exactly = 1) { visits.getAllVisitedStationIds() }
    }

    @Test
    fun evictsTheLeastRecentlyReadRouteWhenTheCacheFills() = runTest {
        coEvery { visits.getAllVisitedStationIds() } returns emptyList()
        coEvery { graph.findAllReachablePathsWithinDuration(any(), any(), any(), any()) } returns
            mapOf("B" to route("B", 15))
        repeat(50) { calculator.calculateDestinations(Station(id = "origin$it"), 15) }
        calculator.calculateDestinations(Station(id = "origin0"), 15)
        calculator.calculateDestinations(origin, 15)
        assertTrue(calculator.hasCache("origin0", 15))
        assertFalse(calculator.hasCache("origin1", 15))
        assertTrue(calculator.hasCache(origin.id, 15))
    }

    @Test
    fun inFlightReadCannotRepopulateClearedRecommendationsOrVisitedIds() = runTest {
        val reading = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        coEvery { graph.findAllReachablePathsWithinDuration(any(), any(), any(), any()) } returns
            mapOf("B" to route("B", 15))
        coEvery { visits.getAllVisitedStationIds() } coAnswers {
            reading.complete(Unit)
            resume.await()
            emptyList()
        }
        val old = async { calculator.calculateDestinations(origin, 15) }
        reading.await()
        calculator.clearCache()
        coEvery { visits.getAllVisitedStationIds() } returns listOf("B")
        resume.complete(Unit)

        assertFalse(old.await().single().isVisited)
        assertFalse(calculator.hasCache(origin.id, 15))
        assertTrue(calculator.calculateDestinations(origin, 15).single().isVisited)
        assertTrue(calculator.hasCache(origin.id, 15))
        coVerify(exactly = 2) { visits.getAllVisitedStationIds() }
    }
}
