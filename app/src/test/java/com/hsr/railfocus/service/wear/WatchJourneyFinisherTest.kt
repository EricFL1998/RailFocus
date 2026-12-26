package com.hsr.railfocus.service.wear

import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.repository.JourneyRepository
import com.hsr.railfocus.data.repository.PassengerSyncCoordinator
import com.hsr.railfocus.domain.model.FrequentFlyerState
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.journey.JourneyProgressTracker
import com.hsr.railfocus.domain.model.journey.StationArrivalDetector
import com.hsr.railfocus.domain.model.journey.TrainSpeedModel
import com.hsr.railfocus.domain.service.JourneyEndRequests
import com.hsr.railfocus.domain.service.JourneyTimerService
import com.hsr.railfocus.wearsync.Action
import com.hsr.railfocus.wearsync.JourneyRequest
import com.hsr.railfocus.wearsync.Phase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WatchJourneyFinisherTest {
    private var now = 1_000_000L
    private val timer = JourneyTimerService(JourneyProgressTracker(), StationArrivalDetector()).apply {
        timeProvider = { now }
    }
    private val session = WatchSession({ now }) {}
    private val journeys = mockk<JourneyRepository>()
    private val passengers = mockk<PassengerSyncCoordinator>(relaxUnitFun = true)
    private val preferences = mockk<UserPreferencesRepository>(relaxUnitFun = true)
    private val screen = JourneyEndRequests()
    private val finisher = WatchJourneyFinisher(
        timer, journeys, screen, passengers, preferences, mockk(relaxUnitFun = true),
    )
    private val stations = listOf("南京南", "镇江南", "常州北").map { Station(id = it, name = it) }
    private val path = PathResult(stations, 3, 10.0, stations.zipWithNext { a, b ->
        PathResult.PathEdge(a, b, 1, "京沪高铁", 5.0)
    })
    private val active = JourneyRecord(
        "trip", stations.first(), stations.last(), 0, 0, path, now, status = JourneyStatus.ACTIVE,
    )

    private fun TestScope.restore(elapsed: Int = 61, justGo: Boolean = true): JourneyRequest {
        val record = if (justGo) active else active.copy(plannedDurationMin = 3)
        coEvery { journeys.getActiveJourney() } returns record
        every { preferences.frequentFlyerState } returns flowOf(FrequentFlyerState())
        if (justGo) timer.restoreOpenEnded(path, elapsed, backgroundScope)
        else timer.restoreProgress(path, 180, 180 - elapsed, backgroundScope)
        runCurrent()
        session.attach(timer) {}
        val snapshot = session.update()
        return JourneyRequest(if (justGo) Action.ALIGHT else Action.CANCEL, snapshot.controlId)
    }

    @Test
    fun backgroundCancellationStopsAndPersistsOnce() = runTest {
        val request = restore(justGo = false)
        val write = CompletableDeferred<Boolean>()
        coEvery { journeys.cancelJourney("trip", 1, 0) } coAnswers { write.await() }
        val first = async { finisher.finish(session, request) }
        runCurrent()
        assertFalse(first.isCompleted)
        assertEquals(Phase.RUNNING, session.update().phase)
        val duplicate = async { finisher.finish(session, request) }
        runCurrent()
        write.complete(true)
        assertEquals(Phase.IDLE, first.await().phase)
        assertEquals(Phase.IDLE, duplicate.await().phase)
        coVerify(exactly = 1) { journeys.cancelJourney("trip", 1, 0) }
        verify(exactly = 1) { passengers.stopSession() }
    }

    @Test
    fun backgroundAlightingSavesOnlyReachedStationsOnce() = runTest {
        val request = restore()
        coEvery { journeys.completeJustGoJourney("trip", stations[1], any(), 1, any(), 0, any()) } returns true
        repeat(2) {
            val result = finisher.finish(session, request)
            assertEquals(Phase.ARRIVED, result.phase)
            assertEquals("镇江南", result.destination)
        }
        coVerify(exactly = 1) {
            journeys.completeJustGoJourney("trip", stations[1], match { it.path == stations.take(2) }, 1, any(), 0, any())
            preferences.recordFocusMinutes(1)
            preferences.saveLastLocation(match { it.stationId == stations[1].id })
        }
        verify(exactly = 1) { passengers.stopSession() }
    }

    @Test
    fun boundScreenReceivesOneAlreadySavedTicket() = runTest {
        val request = restore()
        coEvery { journeys.completeJustGoJourney("trip", stations[1], any(), 1, any(), 0, any()) } returns true
        val calls = mutableListOf<Pair<String, String?>>()
        screen.bind { end ->
            calls += end.journeyId to end.alighting?.endStation?.id
            true
        }
        repeat(2) { assertEquals(Phase.ARRIVED, finisher.finish(session, request).phase) }
        assertEquals(listOf("trip" to "镇江南"), calls)
        verify(exactly = 0) { passengers.stopSession() }
        coVerify(exactly = 1) { journeys.completeJustGoJourney(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun failedSaveLeavesTimerAndControlsIntact() = runTest {
        val request = restore()
        coEvery { journeys.completeJustGoJourney(any(), any(), any(), any(), any(), any(), any()) } returns false
        val reply = finisher.finish(session, request)
        assertEquals(Phase.RUNNING, reply.phase)
        assertEquals(request.controlId, reply.controlId)
        assertEquals("镇江南", reply.stoppedAt)
        verify(exactly = 0) { passengers.stopSession() }
        coVerify(exactly = 0) { preferences.recordFocusMinutes(any()) }
    }

    @Test
    fun pendingWriteCannotStopANewJourney() = runTest {
        val request = restore(justGo = false)
        val write = CompletableDeferred<Boolean>()
        coEvery { journeys.cancelJourney("trip", 1, 0) } coAnswers { write.await() }
        val pending = async { finisher.finish(session, request) }
        runCurrent()
        session.detach()
        val next = restore(elapsed = 10)
        write.complete(true)
        assertEquals(next.controlId, pending.await().controlId)
        assertEquals(Phase.RUNNING, session.update().phase)
        verify(exactly = 0) { passengers.stopSession() }
    }

    @Test
    fun drivingAlightAndExpiredCancellationCannotFinishAtNextStop() = runTest {
        val driving = restore(elapsed = 59)
        assertEquals(Phase.RUNNING, finisher.finish(session, driving).phase)
        now += 1_000
        advanceTimeBy(1_001)
        val stop = finisher.finish(session, driving.copy(action = Action.CANCEL))
        assertEquals("镇江南", stop.stoppedAt)
        assertEquals(Phase.RUNNING, finisher.finish(session, driving).phase)
        coVerify(exactly = 0) { journeys.getActiveJourney() }
    }

    @Test
    fun lateCommandsAreRejectedEvenBeforeTheNextTimerTick() = runTest {
        val driving = restore(elapsed = 59)
        now += 1_000
        assertFalse(finisher.finish(session, driving.copy(action = Action.CANCEL)).canEnd)
        advanceTimeBy(1_001)
        val dwell = session.update()
        assertEquals(Action.ALIGHT, dwell.endAction)
        now += TrainSpeedModel.dwellMinutesFor(stations[1].id) * 60_000L
        assertFalse(finisher.finish(session, JourneyRequest(Action.ALIGHT, dwell.controlId)).canEnd)
        coVerify(exactly = 0) { journeys.getActiveJourney() }
    }

    @Test
    fun departureDuringDatabaseReadInvalidatesAlighting() = runTest {
        val request = restore()
        val read = CompletableDeferred<JourneyRecord>()
        coEvery { journeys.getActiveJourney() } coAnswers { read.await() }
        val pending = async { finisher.finish(session, request) }
        runCurrent()
        assertFalse(pending.isCompleted)
        now += TrainSpeedModel.dwellMinutesFor(stations[1].id) * 60_000L
        advanceTimeBy(1_001)
        read.complete(active)
        val result = pending.await()
        assertEquals(Phase.RUNNING, result.phase)
        assertEquals("", result.stoppedAt)
        assertEquals("常州北", result.nextStation)
        verify(exactly = 0) { passengers.stopSession() }
    }
}
