package com.hsr.railfocus.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.repository.AuthRepository
import com.hsr.railfocus.domain.model.AccountResult
import com.hsr.railfocus.domain.model.AuthState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountSettingsUiState(
    val isBusy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val signedOut: Boolean = false,
)

@HiltViewModel
class AccountSettingsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    val authState: StateFlow<AuthState> = authRepository.authState

    private val _uiState = MutableStateFlow(AccountSettingsUiState())
    val uiState: StateFlow<AccountSettingsUiState> = _uiState.asStateFlow()

    private var profileRequested = false

    /** 首次打开账户页时刷新，预排版和从协议页返回时沿用现有资料。 */
    fun onPageOpened() {
        if (profileRequested) return
        profileRequested = true
        // 资料变化时会读写 Android Keystore，避开账号页入场的主线程。
        viewModelScope.launch(Dispatchers.IO) {
            authRepository.ensureLoaded()
            if (authRepository.authState.value is AuthState.LoggedIn) {
                authRepository.refreshProfile()
            }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(message = null, error = null) }
    }

    fun updateAvatarSeed(seed: Int) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null, message = null) }
            when (val res = authRepository.updateProfile(avatarSeed = seed)) {
                is AccountResult.Success -> _uiState.update {
                    it.copy(isBusy = false, message = "小机宝形象已更新")
                }
                is AccountResult.Error -> _uiState.update {
                    it.copy(isBusy = false, error = res.message)
                }
            }
        }
    }

    fun redeemCode(code: String) {
        if (_uiState.value.isBusy) return
        val trimmed = code.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(error = "请输入权益码") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null, message = null) }
            when (val res = authRepository.redeemCode(trimmed)) {
                is AccountResult.Success -> _uiState.update {
                    it.copy(isBusy = false, message = "兑换成功，常客权益已生效")
                }
                is AccountResult.Error -> _uiState.update {
                    it.copy(isBusy = false, error = res.message)
                }
            }
        }
    }

    fun logout() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            authRepository.logout()
            _uiState.update { it.copy(isBusy = false, signedOut = true) }
        }
    }

    fun deleteAccount(password: String) {
        if (_uiState.value.isBusy) return
        if (password.isBlank()) {
            _uiState.update { it.copy(error = "请输入登录密码以确认注销") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            when (val res = authRepository.deleteAccount(password)) {
                is AccountResult.Success -> _uiState.update {
                    it.copy(isBusy = false, signedOut = true)
                }
                is AccountResult.Error -> _uiState.update {
                    it.copy(isBusy = false, error = res.message)
                }
            }
        }
    }
}
