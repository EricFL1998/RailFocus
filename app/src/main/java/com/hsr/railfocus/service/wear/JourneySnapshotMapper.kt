package com.hsr.railfocus.service.wear

import com.hsr.railfocus.domain.service.JourneyTimerService
import com.hsr.railfocus.domain.service.JourneyTimerService.TimerState
import com.hsr.railfocus.wearsync.JourneySnapshot
import com.hsr.railfocus.wearsync.Phase

internal fun JourneyTimerService.toWatchSnapshot(atMillis: Long, controlId: String): JourneySnapshot {
    val phase = when (state.value) {
        TimerState.Idle -> return JourneySnapshot(atMillis, Phase.IDLE)
        TimerState.Completed -> return JourneySnapshot(
            atMillis = atMillis,
            phase = Phase.ARRIVED,
            elapsedSec = getElapsedSeconds(),
            destination = getCurrentPath()?.path?.lastOrNull()?.name.orEmpty(),
        )
        TimerState.Paused -> Phase.PAUSED
        is TimerState.Running -> Phase.RUNNING
    }

    val stations = getCurrentPath()?.path.orEmpty()
    val progress = getCurrentProgress()
    val elapsed = getElapsedSeconds()
    val stop = progress?.takeIf { it.isDwelling }?.currentSegmentStartStation
        ?.takeIf { !isOpenEnded || it.id == reachedStations.value.lastOrNull()?.id }
    // The timer may be between an arrival/departure event and publishing the next progress.
    val canEnd = when {
        !isOpenEnded -> getRemainingSeconds() > 0
        progress == null -> reachedStations.value.isEmpty()
        progress.isDwelling -> stop != null && (progress.dwellUntilElapsedSec?.let { elapsed < it } ?: true)
        else -> elapsed - progress.legStartElapsedSec < progress.legDurationSec
    }
    // Just Go 的剩余秒数和路径末站仅代表当前区间，不能用作全程时长和终点。
    return JourneySnapshot(
        atMillis = atMillis,
        phase = phase,
        controlId = controlId,
        elapsedSec = elapsed,
        durationSec = if (isOpenEnded) 0 else elapsed + getRemainingSeconds(),
        origin = stations.firstOrNull()?.name.orEmpty(),
        destination = if (isOpenEnded) "" else stations.lastOrNull()?.name.orEmpty(),
        nextStation = progress?.nextStation?.name.orEmpty(),
        stoppedAt = stop?.name.orEmpty(),
        legStartElapsedSec = progress?.legStartElapsedSec ?: 0,
        legDurationSec = progress?.legDurationSec ?: 0,
        canEnd = canEnd,
    )
}
