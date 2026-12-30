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
}
