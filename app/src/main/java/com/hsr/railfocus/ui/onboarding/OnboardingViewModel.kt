package com.hsr.railfocus.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.repository.AuthRepository
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.PermissionsOverview
import com.hsr.railfocus.domain.usecase.CheckPermissionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val checkPermissionsUseCase: CheckPermissionsUseCase,
    private val userPreferencesRepository: UserPreferencesRepository,
    authRepository: AuthRepository,
) : ViewModel() {
    
    private val _uiState = MutableStateFlow<OnboardingUiState>(OnboardingUiState.Loading)
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()
    val authState = authRepository.authState
    
    init {
        checkPermissions()
    }
    
    fun checkPermissions(returningFromLogin: Boolean = false) {
        refreshPermissions(finishIfGranted = returningFromLogin && authState.value is AuthState.LoggedIn)
    }

    fun completeOnboarding() {
        refreshPermissions(finishIfGranted = true)
    }

    private fun refreshPermissions(finishIfGranted: Boolean) {
        viewModelScope.launch {
            try {
                val overview = checkPermissionsUseCase()
                if (_uiState.value == OnboardingUiState.Completed) return@launch
                if (finishIfGranted && overview.allRequiredGranted) {
                    userPreferencesRepository.setOnboardingCompleted()
                    _uiState.value = OnboardingUiState.Completed
                } else {
                    _uiState.value = OnboardingUiState.PermissionsRequired(overview)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = OnboardingUiState.Error(e.message ?: "Unknown error")
            }
        }
    }
}

sealed class OnboardingUiState {
    object Loading : OnboardingUiState()
    data class PermissionsRequired(val overview: PermissionsOverview) : OnboardingUiState()
    data class Error(val message: String) : OnboardingUiState()
    object Completed : OnboardingUiState()
}
