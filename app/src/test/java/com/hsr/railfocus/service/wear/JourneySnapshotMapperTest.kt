package com.hsr.railfocus.service.wear

import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.journey.JourneyProgressTracker
import com.hsr.railfocus.domain.model.journey.StationArrivalDetector
import com.hsr.railfocus.domain.model.journey.TrainSpeedModel
import com.hsr.railfocus.domain.service.JourneyTimerService
import com.hsr.railfocus.domain.service.JustGoRoutePlanner
import com.hsr.railfocus.wearsync.JourneySnapshot
import com.hsr.railfocus.wearsync.Phase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JourneySnapshotMapperTest {
    private var now = 1_000_000L
    private val timer = JourneyTimerService(JourneyProgressTracker(), StationArrivalDetector()).apply {
        timeProvider = { now }
    }
    private val stations = listOf("南京南", "镇江南", "常州北").map { Station(id = it, name = it) }
    private val path = PathResult(
        path = stations,
        totalDurationMin = 3,
        totalDistanceKm = 10.0,
        edges = stations.zipWithNext { from, to -> PathResult.PathEdge(from, to, 1, "京沪高铁", 5.0) },
    )

    @Test
    fun restoredCountdownKeepsItsFullDurationWhenPaused() = runTest {
        timer.restoreProgress(path, totalSeconds = 180, remainingSeconds = 150, scope = backgroundScope)
        val running = JourneySnapshot(
            atMillis = now, phase = Phase.RUNNING, controlId = "run", elapsedSec = 30, durationSec = 180,
            origin = "南京南", destination = "常州北", nextStation = "镇江南", canEnd = true,
        )
        assertEquals(running, timer.toWatchSnapshot(now, "run"))
        timer.pause()
        now += 45_000
        assertEquals(
            running.copy(atMillis = now, phase = Phase.PAUSED, controlId = "pause"),
            timer.toWatchSnapshot(now, "pause"),
        )
    }

    @Test
    fun arrivalAndStopClearPreviousControlsAndRouteDetails() = runTest {
        timer.restoreProgress(path, totalSeconds = 180, remainingSeconds = 0, scope = backgroundScope)
        assertEquals(
            JourneySnapshot(now, Phase.ARRIVED, elapsedSec = 180, destination = "常州北"),
            timer.toWatchSnapshot(now, "old"),
        )
        timer.stop()
        assertEquals(JourneySnapshot(now, Phase.IDLE), timer.toWatchSnapshot(now, "old"))
    }

    @Test
    fun justGoSendsFirstLegOnceAndKeepsTheSameAnchorAcrossPause() = runTest {
        val published = mutableListOf<JourneySnapshot>()
        val session = WatchSession({ now }) { published += it }
        timer.startOpenEnded(
            startStation = stations.first(),
            scope = backgroundScope,
            initialLeg = JustGoRoutePlanner.PlannedLeg(path.edges.first(), emptyList()),
        )
        session.attach(timer) {}
        val first = published.single()
        assertEquals(0, first.legStartElapsedSec)
        assertEquals(60, first.legDurationSec)
        assertEquals("镇江南", first.nextStation)
        runCurrent()
        now += 15_000
        advanceTimeBy(1_001)
        assertEquals(15, session.update().elapsedSec)
        assertEquals(1, published.size)

        // The real-time clock may cross a second boundary between ticks.
        now += 1_000
        timer.pause()
        now += 90_000
        val paused = session.update()
        assertEquals(16, paused.elapsedSec)
        assertEquals(0, paused.legStartElapsedSec)
        assertEquals(60, paused.legDurationSec)
        timer.resume(backgroundScope)
        runCurrent()
        val resumed = session.update()
        assertEquals(16, resumed.elapsedSec)
        assertEquals(0, resumed.legStartElapsedSec)
        assertEquals(60, resumed.legDurationSec)
    }

    @Test
    fun restoredJustGoSkipsPriorLegAndDwellAfterSleepAndStaysAtAnIsolatedStop() = runTest {
        timer.restoreOpenEnded(path, elapsedSeconds = 20, scope = backgroundScope)
        runCurrent()
        val secondDeparture = 60 + TrainSpeedModel.dwellMinutesFor(stations[1].id) * 60
        now += (secondDeparture - 20 + 7) * 1_000L
        advanceTimeBy(1_001)
        val driving = timer.toWatchSnapshot(now, "run")
        assertEquals(secondDeparture + 7, driving.elapsedSec)
        assertEquals(secondDeparture, driving.legStartElapsedSec)
        assertEquals(60, driving.legDurationSec)
        assertEquals("常州北", driving.nextStation)
        assertEquals("", driving.stoppedAt)

        now += (60 + TrainSpeedModel.dwellMinutesFor(stations.last().id) * 60) * 1_000L
        advanceTimeBy(1_001)
        val stopped = timer.toWatchSnapshot(now, "run")
        assertEquals("常州北", stopped.stoppedAt)
        assertEquals("", stopped.nextStation)
        assertEquals(0, stopped.legDurationSec)
    }

    @Test
    fun justGoCountsUpAndRevealsOnlyTheActualAlightingStationOnCompletion() = runTest {
        timer.restoreOpenEnded(path, elapsedSeconds = 61, scope = backgroundScope)
        runCurrent()
        val dwelling = JourneySnapshot(
            atMillis = now, phase = Phase.RUNNING, controlId = "run", elapsedSec = 61,
            origin = "南京南", nextStation = "常州北", stoppedAt = "镇江南", canEnd = true,
        )
        assertEquals(dwelling, timer.toWatchSnapshot(now, "run"))
        timer.pause()
        now += 30_000
        assertEquals(
            dwelling.copy(atMillis = now, phase = Phase.PAUSED, controlId = "pause"),
            timer.toWatchSnapshot(now, "pause"),
        )
        timer.completeOpenEnded()
        assertEquals(
            JourneySnapshot(now, Phase.ARRIVED, elapsedSec = 61, destination = "镇江南"),
            timer.toWatchSnapshot(now, "old"),
        )
    }
}
