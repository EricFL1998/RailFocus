package com.hsr.railfocus.ui.navigation

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.preferences.SavedLocation
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.repository.StationRepository
import com.hsr.railfocus.data.repository.WeatherRepository
import com.hsr.railfocus.domain.usecase.CheckPermissionsUseCase
import com.hsr.railfocus.ui.onboarding.welcomePageFlags
import dagger.Lazy
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/**
 * 应用启动协调器（Activity 级 ViewModel）：
 * 1. 启动引导阶段（[isBootstrapReady]）：在 IO 线程并行读取单次 DataStore 快照（主题、引导状态、上次位置）
 *    与权限检查，同时提前预热 Room 数据库、当前站单站索引与当前站天气，大幅压缩冷启动串行等待。
 * 2. 开屏延展阶段（[isSplashReady]）：进入首页时，继续平滑保持系统开屏遮罩，
 *    直到地图矢量瓦片完成首帧完整渲染且当前车站天气加载落定后，再一次性淡出展示。
 */
@HiltViewModel
class StartDestinationViewModel internal constructor(
    private val checkPermissionsUseCase: CheckPermissionsUseCase,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val weatherRepository: Lazy<WeatherRepository>,
    private val stationRepository: Lazy<StationRepository>,
    private val ioDispatcher: CoroutineDispatcher,
    private val welcomeFlags: Map<String, String>,
) : ViewModel() {

    @Inject
    constructor(
        checkPermissionsUseCase: CheckPermissionsUseCase,
        userPreferencesRepository: UserPreferencesRepository,
        weatherRepository: Lazy<WeatherRepository>,
        stationRepository: Lazy<StationRepository>,
        @ApplicationContext context: Context,
    ) : this(
        checkPermissionsUseCase = checkPermissionsUseCase,
        userPreferencesRepository = userPreferencesRepository,
        weatherRepository = weatherRepository,
        stationRepository = stationRepository,
        ioDispatcher = Dispatchers.IO,
        welcomeFlags = welcomePageFlags(context),
    )

    companion object {
        /** 引导阶段（主题 + 初始路由）的最长等待时间 */
        internal const val BOOTSTRAP_TIMEOUT_MS = 800L

        /** 开屏等待地图与天气就绪的最长兜底时间，防止弱网/无网场景卡在开屏 */
        internal const val SPLASH_HOLD_TIMEOUT_MS = 3200L
    }

    private val _themeMode = MutableStateFlow<String?>(null)
    val themeMode: StateFlow<String?> = _themeMode.asStateFlow()

    private val _initialSavedLocation = MutableStateFlow<SavedLocation?>(null)
    val initialSavedLocation: StateFlow<SavedLocation?> = _initialSavedLocation.asStateFlow()

    private val seenFlags = mutableSetOf<String>()
    private val _pendingWelcomePages = MutableStateFlow<List<String>>(emptyList())
    val pendingWelcomePages = _pendingWelcomePages.asStateFlow()
    var initialWelcomePage: String? = null
        private set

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
        // 1. 主启动管线：单次 DataStore 快照读取 + IO 线程权限检查并行执行，避免主线程 Binder IPC 与串行读盘
        viewModelScope.launch {
            val snapshotDeferred = async(ioDispatcher) {
                userPreferencesRepository.readStartupSnapshot()
            }
            val permissionsDeferred = async(ioDispatcher) {
                checkPermissionsUseCase()
            }

            // 提前在 IO 线程初始化 RailDatabase / UserDatabase 单例，消除 HomeViewModel 主线程注入时的同步建库开销
            launch(ioDispatcher) { runCatching { stationRepository.get() } }
            launch(ioDispatcher) { runCatching { weatherRepository.get() } }

            val snapshot = snapshotDeferred.await()
            _themeMode.value = snapshot.themeMode
            _initialSavedLocation.value = snapshot.lastLocation
            seenFlags.addAll(snapshot.seenWelcomePages)
            val unread = welcomeFlags.filterValues { it !in seenFlags }.keys.toList()
            if (snapshot.onboardingCompleted) {
                _pendingWelcomePages.value = unread
            } else {
                // 首次引导中途退出后从未读页继续，即使全部看过也要保留完成入口。
                initialWelcomePage = unread.firstOrNull() ?: welcomeFlags.keys.lastOrNull()
            }

            // 拿到上次位置的第一时间即启动天气与单站预取（与 MapLibre 渲染完全并行，不等待 HomeScreen 组合）
            snapshot.lastLocation?.let { loc ->
                launch(ioDispatcher) {
                    runCatching { weatherRepository.get().getWeather(loc.latitude, loc.longitude) }
                }
                launch(ioDispatcher) {
                    runCatching { stationRepository.get().getStationById(loc.stationId) }
                }
            }

            val overview = permissionsDeferred.await()
            val destination = if (!overview.allRequiredGranted || !snapshot.onboardingCompleted) {
                Screen.Onboarding(startAtPermissions = snapshot.onboardingCompleted)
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

        // 2. 持续监听后续主题切换（跳过已由快照读出的初始值），保证在设置页修改浅/深色即时生效
        viewModelScope.launch {
            userPreferencesRepository.themeMode.drop(1).collect { mode ->
                _themeMode.value = mode
            }
        }

        // 3. 引导阶段安全超时：即便 DataStore 异常也不阻塞首帧绘制
        bootstrapTimeoutJob = viewModelScope.launch {
            delay(BOOTSTRAP_TIMEOUT_MS)
            if (!_isBootstrapReady.value) {
                if (_themeMode.value == null) {
                    _themeMode.value = "auto"
                }
                _isBootstrapReady.value = true
            }
        }

        // 4. 开屏延展安全超时：弱网、定位慢或极端渲染异常时兜底放行
        splashTimeoutJob = viewModelScope.launch {
            delay(SPLASH_HOLD_TIMEOUT_MS)
            completeSplash()
        }
    }

    /** 本次导航的页序已固定。中途退出不立即重弹，没看到的页下次启动再展示。 */
    fun onWelcomePageShown(id: String) {
        val flag = welcomeFlags[id] ?: return
        _pendingWelcomePages.value = emptyList()
        if (!seenFlags.add(flag)) return
        viewModelScope.launch {
            try {
                userPreferencesRepository.markWelcomePageSeen(flag)
            } catch (_: IOException) {
                // 本次启动不再打扰，磁盘写入失败可在下次启动重试。
            }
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
