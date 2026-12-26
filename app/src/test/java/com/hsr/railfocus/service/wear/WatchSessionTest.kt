package com.hsr.railfocus.service.wear

import com.hsr.railfocus.domain.model.journey.JourneyProgressTracker
import com.hsr.railfocus.domain.model.journey.StationArrivalDetector
import com.hsr.railfocus.domain.service.JourneyTimerService
import com.hsr.railfocus.wearsync.Action
import com.hsr.railfocus.wearsync.JourneyProtocol
import com.hsr.railfocus.wearsync.JourneyRequest
import com.hsr.railfocus.wearsync.JourneySnapshot
import com.hsr.railfocus.wearsync.Phase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WatchSessionTest {
    private val clock = TestCoroutineScheduler()
    private val now = { 1_000_000L + clock.currentTime }
    private val timer = JourneyTimerService(JourneyProgressTracker(), StationArrivalDetector()).apply {
        timeProvider = now
    }
    private val published = mutableListOf<JourneySnapshot>()
    private val controls = mutableListOf<Action>()
    private val session = WatchSession(now) { published += it }

    private fun TestScope.depart() {
        timer.start(180, backgroundScope)
        session.attach(timer) { action ->
            controls += action
            when (action) {
                Action.PAUSE -> timer.pause()
                Action.RESUME -> timer.resume(backgroundScope)
                Action.REFRESH -> error("Refresh should only return a snapshot")
            }
        }
    }

    @Test
    fun normalTicksAndRefreshDoNotRepublish() = runTest(clock) {
        depart()
        repeat(120) {
            advanceTimeBy(1_000)
            runCurrent()
            session.update()
        }
        assertEquals(120, session.handle(JourneyRequest(Action.REFRESH)).elapsedSec)
        assertEquals(1, published.size)
    }

    @Test
    fun pauseAndResumeInvalidateDuplicateAndReplayedControls() = runTest(clock) {
        depart()
        val pause = JourneyRequest(Action.PAUSE, published.single().controlId)
        val paused = session.handle(pause)
        session.handle(pause)
        val resume = JourneyRequest(Action.RESUME, paused.controlId)
        session.handle(resume)
        session.handle(resume)
        session.handle(pause)
        assertEquals(listOf(Action.PAUSE, Action.RESUME), controls)
        assertEquals(listOf(Phase.RUNNING, Phase.PAUSED, Phase.RUNNING), published.map { it.phase })
    }

    @Test
    fun cancellationClearsOnceAndOldTokenCannotPauseTheNextJourney() = runTest(clock) {
        depart()
        val oldPause = JourneyRequest(Action.PAUSE, published.single().controlId)
        timer.stop()
        session.update()
        session.detach()
        depart()
        assertEquals(Phase.RUNNING, session.handle(oldPause).phase)
        assertTrue(controls.isEmpty())
        assertEquals(listOf(Phase.RUNNING, Phase.IDLE, Phase.RUNNING), published.map { it.phase })
    }

    @Test
    fun detachingBeforeTheTimerStopsClearsTheWatchOnlyOnce() = runTest(clock) {
        depart()
        session.detach()
        timer.stop()
        session.detach()
        assertEquals(listOf(Phase.RUNNING, Phase.IDLE), published.map { it.phase })
    }

    @Test
    fun arrivalSurvivesIdleAndDetachUntilDisplayWindowExpires() = runTest(clock) {
        depart()
        advanceTimeBy(180_000)
        runCurrent()
        val arrived = session.update()
        timer.stop()
        session.detach()
        advanceTimeBy(JourneyProtocol.ARRIVAL_DISPLAY_MS - 1)
        assertEquals(arrived, session.update())
        advanceTimeBy(1)
        assertEquals(Phase.IDLE, session.update().phase)
        assertEquals(listOf(Phase.RUNNING, Phase.ARRIVED), published.map { it.phase })
    }
}
