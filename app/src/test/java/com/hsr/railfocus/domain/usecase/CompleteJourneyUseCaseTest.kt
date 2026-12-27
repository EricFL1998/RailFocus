package com.hsr.railfocus.domain.usecase

import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.repository.JourneyStore
import com.hsr.railfocus.domain.service.DestinationCalculator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class CompleteJourneyUseCaseTest {

    private lateinit var journeyRepository: JourneyStore
    private val destinations = mockk<DestinationCalculator>(relaxUnitFun = true)
    private lateinit var completeJourneyUseCase: CompleteJourneyUseCase

    @Before
    fun setup() {
        journeyRepository = mockk()
        completeJourneyUseCase = CompleteJourneyUseCase(journeyRepository, destinations)
    }

    private fun createDummyRecord(id: String, status: JourneyStatus, completedAt: Long? = null): JourneyRecord {
        val s1 = Station(id = "1", name = "南京南", displayName = "南京南", province = "江苏", city = "南京", lat = 31.97, lng = 118.80)
        val s2 = Station(id = "2", name = "北京南", displayName = "北京南", province = "北京", city = "北京", lat = 39.86, lng = 116.37)
        return JourneyRecord(
            id = id,
            startStation = s1,
            endStation = s2,
            plannedDurationMin = 210,
            actualDurationMin = 210,
            path = PathResult(listOf(s1, s2), 210, 1000.0, emptyList()),
            createdAt = 1000L,
            completedAt = completedAt,
            status = status,
        )
    }

    @Test
    fun testCompleteActiveJourney_succeedsAndReturnsUpdatedRecord() = runTest {
        val journeyId = "j_123"
        val completed = createDummyRecord(journeyId, JourneyStatus.COMPLETED, 2000L)

        coEvery { journeyRepository.completeJourney(journeyId, 210, 0, null) } returns true
        coEvery { journeyRepository.getJourneyById(journeyId) } returns completed

        val result = completeJourneyUseCase(journeyId, 210, 0, null)
        assertNotNull(result)
        assertEquals(JourneyStatus.COMPLETED, result!!.status)
        verify(exactly = 1) { destinations.clearCache() }
    }

    @Test
    fun testCompleteAlreadyCompletedJourney_returnsNullToPreventDoubleCounting() = runTest {
        val journeyId = "j_123"
        coEvery { journeyRepository.completeJourney(journeyId, 210, 0, null) } returns false

        val result = completeJourneyUseCase(journeyId, 210, 0, null)
        assertNull("已完成的旅程再次结算时必须返回 null，杜绝翻倍计入", result)
        verify(exactly = 0) { destinations.clearCache() }
        coVerify(exactly = 0) { journeyRepository.getJourneyById(any()) }
    }

    @Test
    fun justGoInvalidatesVisitedStationsEvenIfTicketCannotBeReadBack() = runTest {
        val record = createDummyRecord("trip", JourneyStatus.COMPLETED, 2000L)
        coEvery {
            journeyRepository.completeJustGoJourney("trip", record.endStation, record.path, 210, 2000L, 1, "GOLD")
        } returns true
        coEvery { journeyRepository.getJourneyById("trip") } returns null

        assertNull(completeJourneyUseCase.completeJustGo("trip", record.endStation, record.path, 210, 2000L, 1, "GOLD"))
        verify(exactly = 1) { destinations.clearCache() }
    }

    @Test(expected = CancellationException::class)
    fun completionPropagatesCallerCancellation() = runTest {
        coEvery { journeyRepository.completeJourney("trip", 15) } throws CancellationException()
        completeJourneyUseCase("trip", 15)
    }
}
