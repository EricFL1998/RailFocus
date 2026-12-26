package com.hsr.railfocus.ui.annual

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.domain.model.AnnualSummary
import com.hsr.railfocus.domain.model.AnnualSummaryAvailability
import com.hsr.railfocus.domain.model.AnnualSummaryWindow
import com.hsr.railfocus.domain.usecase.GetAnnualSummaryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject

sealed interface AnnualSummaryUiState {
    data object Loading : AnnualSummaryUiState
    data object Closed : AnnualSummaryUiState
    data object Failed : AnnualSummaryUiState
    data class Ready(val summary: AnnualSummary) : AnnualSummaryUiState
}

internal data class AnnualCalendar(val window: AnnualSummaryAvailability, val zone: ZoneId)

// 首页和报告共用当地日期。前台跨日时在午夜更新，手动调时或更换时区后至多等一分钟。
internal fun annualCalendar(now: () -> ZonedDateTime = { ZonedDateTime.now() }) = flow {
    while (true) {
        val time = now()
        val date = time.toLocalDate()
        emit(AnnualCalendar(AnnualSummaryWindow.evaluate(date), time.zone))
        val midnight = date.plusDays(1).atStartOfDay(time.zone)
        delay(Duration.between(time, midnight).toMillis().coerceIn(1, 60_000))
    }
}.distinctUntilChanged()

@OptIn(ExperimentalCoroutinesApi::class)
internal fun annualStates(
    calendar: Flow<AnnualCalendar>,
    retries: Flow<Int>,
    load: (AnnualCalendar) -> Flow<AnnualSummary>,
): Flow<AnnualSummaryUiState> = combine(calendar, retries) { date, _ -> date }
    .flatMapLatest { date ->
        if (!date.window.isUnlocked) return@flatMapLatest flowOf(AnnualSummaryUiState.Closed)
        flow { emitAll(load(date)) }
            .map<AnnualSummary, AnnualSummaryUiState> { AnnualSummaryUiState.Ready(it) }
            .onStart { emit(AnnualSummaryUiState.Loading) }
            .catch { emit(AnnualSummaryUiState.Failed) }
    }

@HiltViewModel
class AnnualSummaryViewModel @Inject constructor(
    getAnnualSummary: GetAnnualSummaryUseCase,
) : ViewModel() {
    private val retries = MutableStateFlow(0)

    val uiState = annualStates(annualCalendar(), retries) { (window, zone) ->
        getAnnualSummary(window.targetYear, window.daysRemaining, zone)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(replayExpirationMillis = 0),
        AnnualSummaryUiState.Loading,
    )

    fun retry() {
        retries.update { it + 1 }
    }
}
