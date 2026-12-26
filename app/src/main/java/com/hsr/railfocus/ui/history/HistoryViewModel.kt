package com.hsr.railfocus.ui.history

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.R
import com.hsr.railfocus.data.preferences.DailyGoalState
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.repository.AuthRepository
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.FrequentFlyerState
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.usecase.GetJourneyHistoryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/**
 * 历史/我的 页面 ViewModel
 *
 * 负责：
 * 1. 观察已完成的旅程记录
 * 2. 将旅程数据映射为火车票展示模型
 * 3. 暴露 UI 状态
 */
@HiltViewModel
class HistoryViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val getJourneyHistoryUseCase: GetJourneyHistoryUseCase,
    private val preferencesRepository: UserPreferencesRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    val authState: StateFlow<AuthState> = authRepository.authState

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    /** 每日专注目标与连续打卡状态 */
    val dailyGoalState: StateFlow<DailyGoalState> = preferencesRepository.dailyGoalState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DailyGoalState(45, 0))

    val frequentFlyerState: StateFlow<FrequentFlyerState> = preferencesRepository.frequentFlyerState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FrequentFlyerState())

    val unlockedCityFacts: StateFlow<Set<String>> = preferencesRepository.unlockedCityFacts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setDailyGoal(minutes: Int) {
        viewModelScope.launch { preferencesRepository.setDailyGoal(minutes) }
    }

    init {
        observeHistory()
    }

    private fun observeHistory() {
        getJourneyHistoryUseCase()
            .onEach { records ->
                val tickets = records
                    .asSequence()
                    // 排除进行中的旅程；完成的和取消的（未完成车票）都展示
                    .filter { it.status != com.hsr.railfocus.domain.model.JourneyStatus.ACTIVE }
                    .map { record ->
                        // 关键：车票只呈现该次旅程完成时所达到的常客等级（earnedTier）
                        record.toTrainTicketModel(record.earnedTier)
                    }
                    .toList()
                val availableTypes = tickets.asSequence().mapNotNull { it.record.focusType }.distinct().sorted().toList()
                val litProvinces = tickets.collectLitProvinces()
                val visitedCityStamps = tickets.collectVisitedCityStamps()
                // 制票期间筛选条件可能变化，原子更新时按最新条件重新筛选。
                _uiState.update { current ->
                    val filtered = filterAndSort(
                        tickets = tickets,
                        status = current.selectedStatus,
                        focusType = current.selectedFocusType,
                        descending = current.isSortedByDateDesc,
                    )
                    current.copy(
                        isLoading = false,
                        tickets = tickets,
                        filteredTickets = filtered,
                        availableFocusTypes = availableTypes,
                        litProvinces = litProvinces,
                        visitedCityStamps = visitedCityStamps,
                        error = null,
                    )
                }
            }
            .flowOn(Dispatchers.Default)
            .catch { e ->
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
            .launchIn(viewModelScope)
    }

    fun setStatusFilter(status: com.hsr.railfocus.domain.model.JourneyStatus?) {
        _uiState.update { state ->
            state.copy(
                selectedStatus = status,
                filteredTickets = filterAndSort(state.tickets, status, state.selectedFocusType, state.isSortedByDateDesc),
            )
        }
    }

    fun setFocusTypeFilter(type: String?) {
        _uiState.update { state ->
            state.copy(
                selectedFocusType = type,
                filteredTickets = filterAndSort(state.tickets, state.selectedStatus, type, state.isSortedByDateDesc),
            )
        }
    }

    fun setSortOrder(descending: Boolean) {
        _uiState.update { state ->
            state.copy(
                isSortedByDateDesc = descending,
                filteredTickets = filterAndSort(state.tickets, state.selectedStatus, state.selectedFocusType, descending),
            )
        }
    }

    private fun filterAndSort(
        tickets: List<TrainTicketModel>,
        status: com.hsr.railfocus.domain.model.JourneyStatus?,
        focusType: String?,
        descending: Boolean,
    ): List<TrainTicketModel> {
        var filtered = tickets
        if (status != null) {
            filtered = filtered.filter { it.record.status == status }
        }
        if (focusType != null) {
            filtered = filtered.filter { it.record.focusType == focusType }
        }
        return if (descending) {
            filtered.sortedByDescending { it.record.completedAt ?: it.record.createdAt }
        } else {
            filtered.sortedBy { it.record.completedAt ?: it.record.createdAt }
        }
    }

    fun JourneyRecord.toTrainTicketModel(tierName: String? = null): TrainTicketModel {
        val zone = ZoneId.systemDefault()
        val departure = Instant.ofEpochMilli(createdAt).atZone(zone)
        val ticketDate = DATE_FORMAT.format(departure)
        val departureTime = TIME_FORMAT.format(departure)
        val arrivalTime = completedAt?.let { TIME_FORMAT.format(Instant.ofEpochMilli(it).atZone(zone)) } ?: "---"

        val (trainSeries, prefix, maxSpeed) = determineTrainSeries(plannedDurationMin, createdAt, focusType)
        val trainNumber = synthesizeTrainNumber(prefix)
        val seatInfo = if (carriageNumber != null && seatNumber != null) {
            val cleaned = seatNumber.replace("号", "")
            context.getString(R.string.ticket_seat_format, carriageNumber, cleaned)
        } else {
            TrainTicketHelper.synthesizeSeatInfo(context, startStation, endStation, trainSeries)
        }
        val seatClass = focusType ?: TrainTicketHelper.synthesizeSeatClass(context, startStation, trainSeries)

        val stationCount = path.path.size
        val isCompleted = status == com.hsr.railfocus.domain.model.JourneyStatus.COMPLETED

        return TrainTicketModel(
            record = this,
            ticketDate = ticketDate,
            departureTime = departureTime,
            arrivalTime = arrivalTime,
            trainNumber = trainNumber,
            trainSeries = trainSeries,
            maxSpeed = maxSpeed,
            seatInfo = seatInfo,
            seatClass = seatClass,
            focusMinutes = actualDurationMin,
            plannedMinutes = plannedDurationMin,
            stationCount = stationCount,
            isCompleted = isCompleted,
            completionStatus = if (isCompleted) context.getString(R.string.ticket_status_completed) else context.getString(R.string.history_status_cancelled),
            focusState = if (isCompleted) {
                if (actualDurationMin >= plannedDurationMin) context.getString(R.string.ticket_focus_achieved) else context.getString(R.string.ticket_focus_missed)
            } else {
                context.getString(R.string.ticket_focus_unachieved)
            },
            delayMinutes = delayMinutes,
            memberTierName = tierName,
        )
    }

    companion object {
        private val DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy年MM月dd日", Locale.CHINA)
        private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)

        private val TRAIN_PREFIXES = listOf("G", "D", "C", "Z", "T", "K")
        private val SEAT_ROWS = (1..16)
        private val SEAT_LETTERS = listOf("A", "B", "C", "D", "F")
        private val SEAT_CLASSES = listOf("二等座", "一等座", "商务座")

        private fun determineTrainSeries(
            plannedMin: Int,
            createdAtMillis: Long,
            focusType: String?
        ): Triple<TrainSeries, String, Int> {
            val isExplicitSleeper = (focusType?.contains("卧") == true) || (focusType?.contains("夜") == true)
            return when {
                // 动卧 / 夜行特快
                isExplicitSleeper -> {
                    Triple(TrainSeries.SLEEPER, "D", 250)
                }
                // 15 ~ 25 分钟轻量级短番茄钟 -> C字头 城际动车 200 km/h
                plannedMin in 1..29 -> {
                    Triple(TrainSeries.C_SERIES, "C", 200)
                }
                // 30 ~ 45 分钟常规节奏 -> D字头 和谐号 250 km/h
                plannedMin in 30..59 -> {
                    Triple(TrainSeries.D_SERIES, "D", 250)
                }
                // 60 分钟及以上高深度专注 -> G字头 复兴号智能动车组 350 km/h
                else -> {
                    Triple(TrainSeries.G_SERIES, "G", 350)
                }
            }
        }

        private fun JourneyRecord.synthesizeTrainNumber(prefix: String): String {
            val start = startStation.id.firstOrNull()?.uppercaseChar() ?: 'A'
            val end = endStation.id.firstOrNull()?.uppercaseChar() ?: 'B'
            val digits = ((start.code + end.code + plannedDurationMin) % 900 + 100).toString()
            return "$prefix$digits"
        }

       private fun JourneyRecord.synthesizeSeatInfo(series: TrainSeries): String {
           val row = SEAT_ROWS.elementAt((startStation.id.hashCode()).mod(SEAT_ROWS.count()).coerceIn(0, SEAT_ROWS.count() - 1))
           val letter = SEAT_LETTERS.elementAt((endStation.id.hashCode()).mod(SEAT_LETTERS.size))
           if (series == TrainSeries.SLEEPER) {
               val bunk = if (row % 2 == 0) "下铺" else "上铺"
                return "${row}车${(row % 8 + 1)}$bunk"
           }
            return row.toString() + "车" + row + letter
       }

        private fun JourneyRecord.synthesizeSeatClass(series: TrainSeries): String {
            if (series == TrainSeries.SLEEPER) return "高级动卧"
            return SEAT_CLASSES.elementAt((startStation.id.hashCode()).mod(SEAT_CLASSES.size))
        }

        private fun Int.mod(other: Int): Int = (this % other).let { if (it < 0) it + other else it }
    }
}
