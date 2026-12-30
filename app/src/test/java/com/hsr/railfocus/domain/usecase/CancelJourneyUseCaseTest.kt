package com.hsr.railfocus.domain.usecase

import com.hsr.railfocus.domain.repository.JourneyStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CancelJourneyUseCaseTest {
    private val store = mockk<JourneyStore>()
    private val cancelJourney = CancelJourneyUseCase(store)

    @Test
    fun onlyTheWinningUpdateReportsSuccessWithoutReadingTheTicket() = runTest {
        coEvery { store.cancelJourney("trip", 4, 1) } returnsMany listOf(true, false)
        assertTrue(cancelJourney("trip", 4, 1))
        assertFalse(cancelJourney("trip", 4, 1))
        coVerify(exactly = 0) { store.getJourneyById(any()) }
    }

    @Test(expected = CancellationException::class)
    fun callerCancellationIsNotReportedAsARejectedUpdate() = runTest {
        coEvery { store.cancelJourney("trip", 0) } throws CancellationException()
        cancelJourney("trip")
    }
}
