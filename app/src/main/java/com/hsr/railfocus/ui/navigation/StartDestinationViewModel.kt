package com.hsr.railfocus.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.domain.usecase.CheckPermissionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 应用启动协调器（Activity 级 ViewModel）：
 * 1. 启动引导阶段（[isBootstrapReady]）：读取主题偏好与初始路由（耗时通常 < 50ms），
 *    用于短暂保持系统开屏，避免首帧闪白/闪黑或闪空页面。
 * 2. 开屏延展阶段（[isSplashReady]）：进入首页时，继续平滑保持系统开屏遮罩，
 *    直到地图矢量瓦片完成首帧完整渲染且当前车站天气加载落定后，再一次性淡出展示。
 *    若网络缓慢或异常，超时兜底确保开屏不会无限停留。
 */
@HiltViewModel
class StartDestinationViewModel @Inject constructor(
    private val checkPermissionsUseCase: CheckPermissionsUseCase,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    companion object {
        /** 引导阶段（主题 + 初始路由）的最长等待时间 */
        internal const val BOOTSTRAP_TIMEOUT_MS = 800L

        /** 开屏等待地图与天气就绪的最长兜底时间，防止弱网/无网场景卡在开屏 */
        internal const val SPLASH_HOLD_TIMEOUT_MS = 3200L
    }

    private val _themeMode = MutableStateFlow<String?>(null)
    val themeMode: StateFlow<String?> = _themeMode.asStateFlow()

    private val _startDestination = MutableStateFlow<Any?>(null)
    val startDestination: StateFlow<Any?> = _startDestination.asStateFlow()

    private val _isBootstrapReady = MutableStateFlow(false)
    val isBootstrapReady: StateFlow<Boolean> = _isBootstrapReady.asStateFlow()

    private val _isSplashReady = MutableStateFlow(false)
    val isSplashReady: StateFlow<Boolean> = _isSplashReady.asStateFlow()

    private var mapReady = false
    private var weatherReady = false
    private var bootstrapTimeoutJob: Job? = null
    private var splashTimeoutJob: Job? = null

    init {
        // 持续监听主题变化，确保在设置页切换浅/深色主题时实时生效
        viewModelScope.launch {
            userPreferencesRepository.themeMode.collect { mode ->
                _themeMode.value = mode
                updateBootstrapReady()
            }
        }

        // 解析初始路由：未完成引导或必需权限缺失时进入引导页，否则进入首页
        viewModelScope.launch {
            val overview = checkPermissionsUseCase()
            val onboardingCompleted = userPreferencesRepository.onboardingCompleted.first()
            val destination = if (!overview.allRequiredGranted || !onboardingCompleted) {
                Screen.Onboarding(startAtPermissions = onboardingCompleted)
            } else {
                Screen.Home
            }
            _startDestination.value = destination
            updateBootstrapReady()

            if (destination != Screen.Home) {
                // 引导页无需等待地图与天气，立即放行开屏
                completeSplash()
            } else {
                updateSplashReady()
            }
        }

        // 引导阶段安全超时：即便 DataStore 异常也不阻塞首帧绘制
        bootstrapTimeoutJob = viewModelScope.launch {
            delay(BOOTSTRAP_TIMEOUT_MS)
            if (!_isBootstrapReady.value) {
                if (_themeMode.value == null) {
                    _themeMode.value = "auto"
                }
                _isBootstrapReady.value = true
            }
        }

        // 开屏延展安全超时：弱网、定位慢或极端渲染异常时兜底放行
        splashTimeoutJob = viewModelScope.launch {
            delay(SPLASH_HOLD_TIMEOUT_MS)
            completeSplash()
        }
    }

    /** 首页地图样式加载、相机落位且完成首帧完整渲染后调用 */
    fun onHomeMapRendered() {
        if (mapReady) return
        mapReady = true
        updateSplashReady()
    }

    /** 首页车站与天气首次加载落定（成功命中缓存、拉取完成或失败兜底）后调用 */
    fun onHomeWeatherSettled() {
        if (weatherReady) return
        weatherReady = true
        updateSplashReady()
    }

    private fun updateBootstrapReady() {
        if (_isBootstrapReady.value) return
        if (_themeMode.value != null && _startDestination.value != null) {
            _isBootstrapReady.value = true
            bootstrapTimeoutJob?.cancel()
        }
    }

    private fun updateSplashReady() {
        if (_isSplashReady.value) return
        if (_startDestination.value == Screen.Home && mapReady && weatherReady) {
            completeSplash()
        }
    }

    private fun completeSplash() {
        if (_isSplashReady.value) return
        _isSplashReady.value = true
        splashTimeoutJob?.cancel()
    }
}
