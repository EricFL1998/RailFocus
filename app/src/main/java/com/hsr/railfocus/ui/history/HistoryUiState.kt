package com.hsr.railfocus.ui.history

import androidx.compose.runtime.Immutable
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.ui.home.components.DataStats
import com.hsr.railfocus.ui.home.components.calculateDataStats
import com.hsr.railfocus.ui.passport.VisitedCityStamp
import com.hsr.railfocus.util.ProvinceFormatter

/**
 * 历史/我的 页面 UI 状态
 */
data class HistoryUiState(
    val isLoading: Boolean = true,
    val tickets: List<TrainTicketModel> = emptyList(),
    val filteredTickets: List<TrainTicketModel> = emptyList(),
    val selectedStatus: com.hsr.railfocus.domain.model.JourneyStatus? = null,
    val selectedFocusType: String? = null,
    val availableFocusTypes: List<String> = emptyList(),
    val isSortedByDateDesc: Boolean = true,
    val error: String? = null,
    val litProvinces: Set<String> = tickets.collectLitProvinces(),
    val visitedCityStamps: List<VisitedCityStamp> = tickets.collectVisitedCityStamps(),
    val dataStats: DataStats = tickets.calculateDataStats(),
) {
    val isEmpty: Boolean
        get() = !isLoading && tickets.isEmpty() && error == null
}

internal fun List<TrainTicketModel>.collectLitProvinces(): Set<String> = asSequence()
    .filter { it.isCompleted }
    .flatMap { it.record.path.path.asSequence() }
    .map { ProvinceFormatter.format(it.province) }
    .filter { it.isNotEmpty() }
    .toSet()

internal fun List<TrainTicketModel>.collectVisitedCityStamps(): List<VisitedCityStamp> = asSequence()
    .filter { it.isCompleted }
    .map { it.record }
    .filter { it.endStation.city.isNotBlank() }
    .groupBy { it.endStation.city.trim() }
    .map { (city, cityRecords) ->
        val firstRecord = cityRecords.minBy { it.completedAt ?: it.createdAt }
        VisitedCityStamp(
            city = city,
            province = ProvinceFormatter.format(firstRecord.endStation.province, city),
            firstArrivalTimeMillis = firstRecord.completedAt ?: firstRecord.createdAt,
            visitCount = cityRecords.size,
            firstStationName = firstRecord.endStation.name,
        )
    }
    .sortedWith(compareBy<VisitedCityStamp> { it.firstArrivalTimeMillis }.thenBy { it.city })

enum class TrainSeries {
    C_SERIES,  // 城际动车 15~25min
    D_SERIES,  // 和谐号 30~45min
    G_SERIES,  // 复兴号 60min+
    SLEEPER,   // 动卧/夜行特快
}

/**
 * 火车票卡片模型
 *
 * 将一次完成的专注旅程映射成类似真实火车票的展示字段。
 */
@Immutable
data class TrainTicketModel(
    val record: JourneyRecord,
    val ticketDate: String,        // e.g. "2026年07月07日"
    val departureTime: String,     // e.g. "12:21"
    val arrivalTime: String,       // e.g. "14:21"
    val trainNumber: String,       // e.g. "G124"
    val trainSeries: TrainSeries = TrainSeries.G_SERIES,
    val maxSpeed: Int = 350,
    val seatInfo: String,          // e.g. "11车13A号"
    val seatClass: String,         // e.g. "二等座"
    val focusMinutes: Int,         // 实际专注分钟数
    val plannedMinutes: Int,       // 计划专注分钟数
    val stationCount: Int,         // 途经站数
    val isCompleted: Boolean,      // 是否已完成
    val completionStatus: String,  // e.g. "已完成"
    val focusState: String,        // e.g. "专注达成"
    val delayMinutes: Int = 0,     // 晚点分钟数
    val memberTierName: String? = null, // 常客会员身份标识 e.g. "GOLD"
    /** 距离覆盖文案（Just Go 检票/揭晓前显示 "??? km"） */
    val distanceOverride: String? = null,
    /** 是否处于 Just Go 未知终点态（终点与到达时刻以 ??? 清晰高亮展示） */
    val isMysteryDestination: Boolean = false,
)
