package com.hsr.railfocus.domain.usecase

import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.repository.JourneyStore
import com.hsr.railfocus.domain.service.DestinationCalculator
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartJourneyUseCaseTest {
    @Test
    fun onlySavingACompletedTicketInvalidatesRecommendations() = runTest {
        val store = mockk<JourneyStore>(relaxUnitFun = true)
        val destinations = mockk<DestinationCalculator>(relaxUnitFun = true)
        val startJourney = StartJourneyUseCase(store, destinations)
        val start = Station(id = "A")
        val end = Station(id = "B")
        val path = PathResult(listOf(start, end), 15, 50.0, emptyList())

        startJourney(start, end, path, 15, 0, JourneyStatus.ACTIVE)
        startJourney(start, end, path, 15, 3, JourneyStatus.CANCELLED)
        verify(exactly = 0) { destinations.clearCache() }

        val ticket = startJourney(start, end, path, 15, 15, JourneyStatus.COMPLETED)
        coVerifyOrder {
            store.saveJourney(ticket)
            destinations.clearCache()
        }
    }

    @Test
    fun groupDeparturePreservesAuthoritativeLocalEpochAndPrivateRecordIdentity() = runTest {
        val store = mockk<JourneyStore>(relaxUnitFun = true)
        val destinations = mockk<DestinationCalculator>(relaxUnitFun = true)
        val startJourney = StartJourneyUseCase(store, destinations)
        val origin = Station(id = "A")
        val arrival = Station(id = "B")
        val path = PathResult(listOf(origin, arrival), 15, 50.0, emptyList())
        val localEpoch = 1_800_000_000_000L
        val result = startJourney(origin, arrival, path, 15, 0, JourneyStatus.ACTIVE,
            focusType = "private-mode", seatNumber = "02B", carriageNumber = "5",
            reservedJourneyId = "private-local-record", startedAtMs = localEpoch)
        assertEquals("private-local-record", result.id)
        assertEquals(localEpoch, result.createdAt)
        assertEquals("02B", result.seatNumber)
        assertEquals("5", result.carriageNumber)
        assertEquals("private-mode", result.focusType)
        assertNull(result.completedAt)
        coVerifyOrder { store.saveJourney(result) }
    }
}
