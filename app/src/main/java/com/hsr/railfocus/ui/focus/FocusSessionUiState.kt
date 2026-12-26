package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.JourneyCompanions
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.WindowLandscape
import com.hsr.railfocus.util.GeoPoint

/**
 * 专注页面 UI 状态
 */
data class FocusSessionUiState(
    /** 当前旅程在数据库中的记录 ID（ACTIVE 记录） */
    val journeyId: String? = null,
    val startStation: Station = Station.DEFAULT,
    val endStation: Station = Station.DEFAULT,
    val path: PathResult? = null,
    /** 当前旅程每段区间的真实物理铁路折线（与 path.path 相邻站一一对应） */
    val routeSegments: List<List<GeoPoint>> = emptyList(),
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 0,
    /** 已专注秒数（Just Go 正计时展示） */
    val elapsedSeconds: Int = 0,
    /** 是否为「Just Go」未知终点漫游模式 */
    val isJustGo: Boolean = false,
    /** 当前区间内的行驶进度（0~1，供 Just Go 波浪进度条按单段展示） */
    val legProgress: Float = 0f,
    /** 当前站间区间的总里程（公里），尚未确定区间时为 0。 */
    val legDistanceKm: Float = 0f,
    /** 最近抵达的站点在本次行程中的序号，出发站为 0。 */
    val lastStationIndex: Int = 0,
    /** Just Go 模式下已抵达过的车站列表（不含出发站） */
    val reachedStations: List<Station> = emptyList(),
    /** 已行驶里程 (km) */
    val distanceTraveledKm: Float = 0f,
    /** 是否正在减速进站（距离下一站 < 10km） */
    val isApproachingStation: Boolean = false,
    /** 旅程出发时间戳（毫秒），用于稳定渲染出发/预计到达时刻，避免每秒重建 Calendar */
    val sessionStartTimeMillis: Long = 0L,
    val overallProgress: Float = 0f,
    val currentStation: Station? = null,
    val nextStation: Station? = null,
    val currentSpeed: Float = 0f,
    /** 是否正在途径站停靠（停靠时速度为 0） */
    val isDwelling: Boolean = false,
    val isPaused: Boolean = false,
    val isCompleted: Boolean = false,
    val companions: JourneyCompanions? = null,
    val isStopped: Boolean = false,
    val focusType: FocusType? = null,
    val seatNumber: String? = null,
    val carriageNumber: String? = null,
    val stationFact: com.hsr.railfocus.domain.model.StationFact? = null,
    val error: String? = null,
    /** 累计晚点分钟数 */
    val delayMinutes: Int = 0,
    /** 是否为从数据库恢复的旅程 */
    val isRestored: Boolean = false,
    /** 恢复旅程时重建的 DestinationOption JSON，用于重启前台服务 */
    val restoredDestinationJson: String = "",
    /** 当前旅程关联的手账（若已写手账） */
    val journal: com.hsr.railfocus.domain.model.JourneyJournal? = null,
    val isSavingJournal: Boolean = false,
    /** 【那年今日 · 车站旧忆】时光唤醒 */
    val memoryRecall: com.hsr.railfocus.domain.model.MemoryRecall? = null,
) {
    internal val coach: HsrCoachClass
        get() = HsrCoachClass.entries.firstOrNull { carriageNumber?.toIntOrNull() in it.carriagePool }
            ?: HsrCoachClass.SECOND

    val isRunning: Boolean
        get() = !isPaused && !isCompleted && !isStopped

    // 以全程起终点定向，途中弯道不改变车头。Just Go 模式按当前驶向站定向；正南北线路用纬度区分往返。
    val isCarriageLeftward: Boolean
        get() {
            // 漫游停靠时按进站区间定向，避免下一站生成或变更时整节车厢突然翻转。
            val target = when {
                !isJustGo -> endStation
                isDwelling -> currentStation ?: reachedStations.lastOrNull() ?: endStation
                else -> nextStation ?: currentStation ?: endStation
            }
            val origin = when {
                !isJustGo -> startStation
                isDwelling -> reachedStations.lastOrNull { it.id != target.id } ?: startStation
                else -> currentStation ?: startStation
            }
            return target.lng < origin.lng ||
                (target.lng == origin.lng && target.lat > origin.lat)
        }

    /** Just Go 模式下列车正停靠在已抵达车站，可直接下车完成且不弹作废提示 */
    val canAlightAtStation: Boolean
        get() = isJustGo && isDwelling && reachedStations.isNotEmpty()
}

internal fun FocusSessionUiState.windowLeg(): Pair<Station, Station?> {
    // 停靠时进度仍为 1，下一站可能已生成。继续取来向区间的最后一帧。
    val stations = path?.path.orEmpty()
    if (isCompleted) {
        // 从历史恢复完成页时没有计时器进度，直接读取最终站序。
        val previous = stations.getOrNull(stations.lastIndex - 1)
            ?: reachedStations.getOrNull(reachedStations.lastIndex - 1) ?: startStation
        return previous to endStation
    }
    if (isDwelling) {
        val previous = stations.getOrNull(lastStationIndex - 1)
            ?: reachedStations.getOrNull(lastStationIndex - 2) ?: startStation
        val arrived = stations.getOrNull(lastStationIndex) ?: currentStation ?: reachedStations.lastOrNull()
        return previous to arrived
    }
    val from = currentStation ?: stations.getOrNull(lastStationIndex) ?: startStation
    val target = nextStation ?: stations.getOrNull(lastStationIndex + 1) ?: endStation.takeUnless { isJustGo }
    return from to target
}

internal fun FocusSessionUiState.windowLandscape(samples: List<WindowLandscape>): WindowLandscape {
    if (samples.isEmpty()) return WindowLandscape.MOUNTAINS
    val fraction = when {
        isDwelling || isCompleted -> 1f
        !legProgress.isFinite() -> 0f
        else -> legProgress.coerceIn(0f, 1f)
    }
    return samples[(fraction * samples.size).toInt().coerceAtMost(samples.lastIndex)]
}
