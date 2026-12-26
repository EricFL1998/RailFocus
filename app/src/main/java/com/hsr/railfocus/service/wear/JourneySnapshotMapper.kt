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
        stoppedAt = progress?.takeIf { it.isDwelling }?.currentSegmentStartStation?.name.orEmpty(),
    )
}
