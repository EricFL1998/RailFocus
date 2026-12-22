package com.hsr.railfocus.ui.annual

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.domain.model.AnnualSummary
import com.hsr.railfocus.domain.model.AnnualSummaryWindow
import com.hsr.railfocus.domain.usecase.GetAnnualSummaryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface AnnualSummaryUiState {
    data object Loading : AnnualSummaryUiState
    data class Ready(val summary: AnnualSummary) : AnnualSummaryUiState
}

@HiltViewModel
class AnnualSummaryViewModel @Inject constructor(
    getAnnualSummaryUseCase: GetAnnualSummaryUseCase,
) : ViewModel() {

    private val availability = AnnualSummaryWindow.evaluate()

    val uiState: StateFlow<AnnualSummaryUiState> = getAnnualSummaryUseCase(
        year = availability.targetYear,
        daysRemaining = availability.daysRemaining,
    )
        .map<AnnualSummary, AnnualSummaryUiState> { AnnualSummaryUiState.Ready(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = AnnualSummaryUiState.Loading,
        )
}
