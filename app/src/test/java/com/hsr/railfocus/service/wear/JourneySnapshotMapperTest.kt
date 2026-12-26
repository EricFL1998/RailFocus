package com.hsr.railfocus.service.wear

import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.journey.JourneyProgressTracker
import com.hsr.railfocus.domain.model.journey.StationArrivalDetector
import com.hsr.railfocus.domain.service.JourneyTimerService
import com.hsr.railfocus.wearsync.JourneySnapshot
import com.hsr.railfocus.wearsync.Phase
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
            origin = "南京南", destination = "常州北", nextStation = "镇江南",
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
    fun justGoCountsUpAndRevealsOnlyTheActualAlightingStationOnCompletion() = runTest {
        timer.restoreOpenEnded(path, elapsedSeconds = 61, scope = backgroundScope)
        runCurrent()
        val dwelling = JourneySnapshot(
            atMillis = now, phase = Phase.RUNNING, controlId = "run", elapsedSec = 61,
            origin = "南京南", nextStation = "常州北", stoppedAt = "镇江南",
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
