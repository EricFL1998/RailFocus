package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.JourneyCompanions
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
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

    // 以全程起终点定向，途中弯道不改变车头。正南北线路用纬度区分往返。
    val isCarriageLeftward: Boolean
        get() = endStation.lng < startStation.lng ||
            (endStation.lng == startStation.lng && endStation.lat > startStation.lat)
}
