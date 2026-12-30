package com.hsr.railfocus.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.repository.AuthRepository
import com.hsr.railfocus.domain.model.AccountResult
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthMode {
    LOGIN,
    REGISTER,
    RESET_PASSWORD,
}

data class AuthUiState(
    val mode: AuthMode = AuthMode.LOGIN,
    val email: String = "",
    val password: String = "",
    val otpCode: String = "",
    val nickname: String = "",
    val hasAgreedToTerms: Boolean = false,
    val isSubmitting: Boolean = false,
    val isSendingOtp: Boolean = false,
    val otpCooldownSec: Int = 0,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val authCompleted: Boolean = false,
    val showPricingNotice: Boolean = false,
) {
    val canSendOtp: Boolean
        get() = hasAgreedToTerms && mode != AuthMode.LOGIN && !isSendingOtp && otpCooldownSec == 0
    val canSubmit: Boolean
        get() = hasAgreedToTerms && !isSubmitting
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    preferences: UserPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var cooldownJob: Job? = null

    init {
        viewModelScope.launch {
            val show = try {
                preferences.consumeAuthPricingNotice()
            } catch (_: IOException) {
                // 本机偏好暂时不可用时仍给出说明，不阻止登录。
                true
            }
            if (show) _uiState.update { it.copy(showPricingNotice = true) }
        }
    }

    fun dismissPricingNotice() {
        _uiState.update { it.copy(showPricingNotice = false) }
    }

    // 仅在本次账号页内有效，不随收费提示的已读标记持久化。
    fun onConsentChanged(agreed: Boolean) {
        _uiState.update { it.copy(hasAgreedToTerms = agreed) }
    }

    fun setMode(mode: AuthMode) {
        _uiState.update {
            it.copy(
                mode = mode,
                password = "",
                otpCode = "",
                errorMessage = null,
                infoMessage = null,
            )
        }
    }

    fun onEmailChanged(value: String) {
        _uiState.update { it.copy(email = value, errorMessage = null) }
    }

    fun onPasswordChanged(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun onOtpCodeChanged(value: String) {
        val digits = value.filter { it.isDigit() }.take(6)
        _uiState.update { it.copy(otpCode = digits, errorMessage = null) }
    }

    fun onNicknameChanged(value: String) {
        _uiState.update { it.copy(nickname = value.take(24), errorMessage = null) }
    }

    fun sendOtp() {
        val state = _uiState.value
        if (!state.canSendOtp) return
        val email = state.email.trim()
        if (!email.contains('@') || !email.contains('.')) {
            _uiState.update { it.copy(errorMessage = "请输入有效的邮箱地址") }
            return
        }
        val purpose = when (state.mode) {
            AuthMode.REGISTER -> AuthRepository.PURPOSE_REGISTER
            AuthMode.RESET_PASSWORD -> AuthRepository.PURPOSE_RESET_PASSWORD
            AuthMode.LOGIN -> return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingOtp = true, errorMessage = null, infoMessage = null) }
            when (val res = authRepository.sendEmailOtp(email, purpose)) {
                is AccountResult.Success -> {
                    startCooldown(res.data.coerceAtLeast(60))
                    _uiState.update {
                        it.copy(
                            isSendingOtp = false,
                            infoMessage = "验证码已发送，请查收邮箱（10 分钟内有效）",
                        )
                    }
                }
                is AccountResult.Error -> {
                    _uiState.update {
                        it.copy(isSendingOtp = false, errorMessage = res.message)
                    }
                }
            }
        }
    }

    fun submit() {
        val state = _uiState.value
        if (!state.canSubmit) return

        val email = state.email.trim()
        if (!email.contains('@') || !email.contains('.')) {
            _uiState.update { it.copy(errorMessage = "请输入有效的邮箱地址") }
            return
        }
        if (state.password.length < 8) {
            _uiState.update { it.copy(errorMessage = "密码长度至少为 8 位") }
            return
        }
        if ((state.mode == AuthMode.REGISTER || state.mode == AuthMode.RESET_PASSWORD) &&
            state.otpCode.length != 6
        ) {
            _uiState.update { it.copy(errorMessage = "请输入 6 位邮箱验证码") }
            return
        }
        if (state.mode == AuthMode.REGISTER && state.nickname.trim().isEmpty()) {
            _uiState.update { it.copy(errorMessage = "请输入昵称") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, infoMessage = null) }
            when (state.mode) {
                AuthMode.LOGIN -> {
                    when (val res = authRepository.login(email, state.password)) {
                        is AccountResult.Success -> _uiState.update {
                            it.copy(isSubmitting = false, authCompleted = true)
                        }
                        is AccountResult.Error -> _uiState.update {
                            it.copy(isSubmitting = false, errorMessage = res.message)
                        }
                    }
                }
                AuthMode.REGISTER -> {
                    when (
                        val res = authRepository.register(
                            email = email,
                            code = state.otpCode,
                            password = state.password,
                            nickname = state.nickname.trim(),
                        )
                    ) {
                        is AccountResult.Success -> _uiState.update {
                            it.copy(isSubmitting = false, authCompleted = true)
                        }
                        is AccountResult.Error -> _uiState.update {
                            it.copy(isSubmitting = false, errorMessage = res.message)
                        }
                    }
                }
                AuthMode.RESET_PASSWORD -> {
                    when (
                        val res = authRepository.resetPassword(
                            email = email,
                            code = state.otpCode,
                            newPassword = state.password,
                        )
                    ) {
                        is AccountResult.Success -> _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                mode = AuthMode.LOGIN,
                                password = "",
                                otpCode = "",
                                infoMessage = "密码已重置，请使用新密码登录",
                            )
                        }
                        is AccountResult.Error -> _uiState.update {
                            it.copy(isSubmitting = false, errorMessage = res.message)
                        }
                    }
                }
            }
        }
    }

    private fun startCooldown(seconds: Int) {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (remaining in seconds downTo 0) {
                _uiState.update { it.copy(otpCooldownSec = remaining) }
                if (remaining > 0) delay(1_000L)
            }
        }
    }
}
