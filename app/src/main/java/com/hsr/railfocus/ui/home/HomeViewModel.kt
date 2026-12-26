package com.hsr.railfocus.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.location.LocationManager
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.repository.AppUpdateInfo
import com.hsr.railfocus.data.repository.AppUpdateRepository
import com.hsr.railfocus.data.repository.FactsSyncRepository
import com.hsr.railfocus.data.repository.UpdateCheckResult
import com.hsr.railfocus.domain.model.MembershipTier
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.data.repository.StationRepository
import com.hsr.railfocus.data.repository.WeatherRepository
import com.hsr.railfocus.domain.model.WeatherInfo
import com.hsr.railfocus.domain.service.WeatherManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.geometry.LatLng
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val stationRepository: StationRepository,
    private val locationManager: LocationManager,
    private val preferencesRepository: UserPreferencesRepository,
    private val focusTypeRepository: com.hsr.railfocus.data.repository.FocusTypeRepository,
    private val appUpdateRepository: AppUpdateRepository,
    private val factsSyncRepository: FactsSyncRepository,
    private val weatherRepository: WeatherRepository,
    private val weatherManager: WeatherManager,
) : ViewModel() {

    private val _pendingUpdate = MutableStateFlow<AppUpdateInfo?>(null)

    /** 启动时发现的新版本，用于首页弹出更新提示 */
    val pendingUpdate = _pendingUpdate.asStateFlow()

    /** 用户已处理（下载或忽略）某个版本的更新提示后，清除弹窗 */
    fun dismissPendingUpdate() {
        _pendingUpdate.value = null
    }

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val focusTypes = focusTypeRepository.getFocusTypesFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val membershipTier: StateFlow<MembershipTier> = preferencesRepository.frequentFlyerState
        .map { it.tier }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = MembershipTier.CLASSIC,
        )

    init {
        checkLocationPermission()
        loadNearbyStations()
        observeSavedLocationChanges()
        checkForUpdateOnLaunch()
    }

    private var factsSyncJob: kotlinx.coroutines.Job? = null

    /** 冷启动和返回首页时检查知识增量。限流按上次成功时间计算，离线失败不耽误重试。 */
    fun syncCloudFactsOnStart() {
        if (factsSyncJob?.isActive == true) return
        factsSyncJob = viewModelScope.launch {
            factsSyncRepository.warmUpFromLocalCache()
            kotlinx.coroutines.delay(2_000L)
            factsSyncRepository.syncIfNeeded()
        }
    }

    /**
     * 打开应用时自动检查一次更新，发现新版本时弹出更新提示。
     */
    private fun checkForUpdateOnLaunch() {
        viewModelScope.launch {
            try {
                kotlinx.coroutines.delay(3000)
                val currentVersion = getAppVersionName() ?: return@launch
                val result = appUpdateRepository.checkForUpdate(currentVersion)
                if (result is UpdateCheckResult.UpdateAvailable) {
                    _pendingUpdate.value = result.info
                }
            } catch (_: Exception) {
                // 检查失败不影响正常使用
            }
        }
    }

    private fun getAppVersionName(): String? = try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    } catch (_: Exception) {
        null
    }

    /**
     * 监听保存位置的变化：旅程完成后 lastLocation 会更新到终点，
     * 主页位置需要即时跟随，而不是停留在打开应用时读取的旧值。
     */
    private fun observeSavedLocationChanges() {
        viewModelScope.launch {
            // 跳过首条发射（启动首次定位与天气由 loadNearbyStations 负责），仅响应后续旅程终点变更，
            // 避免启动阶段与 loadNearbyStations 竞态并重复取消/拉取天气。
            preferencesRepository.lastLocation.drop(1).collect { saved ->
                val stationId = saved?.stationId ?: return@collect
                if (stationId == _uiState.value.currentStation.id) return@collect
                try {
                    val station = stationRepository.getStationById(stationId) ?: return@collect
                    _uiState.value = _uiState.value.copy(
                        currentStation = station,
                        currentLocation = LatLng(station.lat, station.lng),
                        currentStationName = station.city,
                        currentStationDisplayName = station.name,
                        greeting = getGreeting(station.lat, station.lng),
                        isLoading = false,
                    )
                    refreshCurrentStationWeather(station)
                } catch (_: Exception) {}
            }
        }
    }

    private fun loadNearbyStations() {
        viewModelScope.launch {
            try {
                // 1. 优先只查单站缓存/索引，绝不在启动时执行全表数千车站的扫描
                val savedLocation = preferencesRepository.lastLocation.first()
                if (savedLocation != null) {
                    val savedStation = stationRepository.getStationById(savedLocation.stationId)
                        ?: stationRepository.getAllStations().find { it.id == savedLocation.stationId }
                    if (savedStation != null) {
                        _uiState.update {
                            it.copy(
                                currentStation = savedStation,
                                currentLocation = LatLng(savedStation.lat, savedStation.lng),
                                currentStationName = savedStation.city,
                                currentStationDisplayName = savedStation.name,
                                greeting = getGreeting(savedStation.lat, savedStation.lng),
                                isLoading = false,
                            )
                        }
                        refreshCurrentStationWeather(savedStation)
                        
                        // 移除这里的 refreshLocation 调用，尊重用户“只有第一次使用是gps定位”的需求
                        // if (locationManager.hasLocationPermission()) {
                        //     refreshLocation(allStations)
                        // }
                        return@launch
                    }
                }

                // 2. 如果没有保存的位置但有权限，尝试实时定位 (这就是“第一次使用”的情况)
                if (locationManager.hasLocationPermission()) {
                    val allStations = stationRepository.getAllStations()
                    val locationFetched = refreshLocation(allStations)
                    if (locationFetched) {
                        _uiState.update {
                            it.copy(
                                greeting = getGreeting(it.currentStation.lat, it.currentStation.lng),
                                isLoading = false,
                            )
                        }
                        return@launch
                    }
                }

                // 3. 默认兜底使用南京南
                val currentStation = stationRepository.getStationById("南京南") ?: Station.DEFAULT

                _uiState.value = _uiState.value.copy(
                    currentStation = currentStation,
                    currentLocation = LatLng(currentStation.lat, currentStation.lng),
                    currentStationName = currentStation.city,
                    currentStationDisplayName = currentStation.name,
                    greeting = getGreeting(currentStation.lat, currentStation.lng),
                    isLoading = false
                )
                refreshCurrentStationWeather(currentStation)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isWeatherSettled = true,
                    error = e.message
                )
            }
        }
    }

    /**
     * 检查是否需要请求位置权限
     */
    private fun checkLocationPermission() {
        val hasPermission = locationManager.hasLocationPermission()
        _uiState.value = _uiState.value.copy(
            needsLocationPermission = !hasPermission
        )
    }

    /**
     * 权限已授予后，尝试获取GPS位置
     */
    fun onPermissionGranted() {
        _uiState.value = _uiState.value.copy(needsLocationPermission = false)
        viewModelScope.launch {
            val allStations = stationRepository.getAllStations()
            refreshLocation(allStations)
        }
    }

    /**
     * 核心定位逻辑：获取 GPS 并更新 UI 状态
     * @return 是否成功获取并更新了位置
     */
    private suspend fun refreshLocation(allStations: List<Station>): Boolean {
        return try {
            val preferredProvider = preferencesRepository.preferredLocationProvider.first()
            val result = locationManager.getCurrentLocation(preferredProvider)
            
            if (result != null) {
                val location = result.location
                // 记录这次成功的提供商，但不覆盖已保存的 lastLocation（避免覆盖上次旅程目的地）
                preferencesRepository.setPreferredLocationProvider(result.provider)

                val nearestStation = findNearestStation(
                    location.latitude,
                    location.longitude,
                    allStations,
                )
                nearestStation?.let { station ->
                    // 仅在未保存过位置时（首次使用），才用 GPS 结果更新 lastLocation
                    val hasSavedLocation = preferencesRepository.lastLocation.first() != null
                    if (!hasSavedLocation) {
                        preferencesRepository.saveLastLocation(
                            com.hsr.railfocus.data.preferences.SavedLocation(
                                latitude = station.lat,
                                longitude = station.lng,
                                stationId = station.id,
                                stationName = station.name,
                                city = station.city
                            )
                        )
                    }

                    _uiState.value = _uiState.value.copy(
                        currentStation = station,
                        currentLocation = LatLng(station.lat, station.lng),
                        currentStationName = station.city,
                        currentStationDisplayName = station.name,
                    )
                    refreshCurrentStationWeather(station)
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 找到最近的车站
     */
    private fun findNearestStation(
        lat: Double,
        lng: Double,
        stations: List<Station>
    ): Station? {
        return stations.minByOrNull { station ->
            haversineDistance(lat, lng, station.lat, station.lng)
        }
    }

    /**
     * Haversine 公式计算两点距离（公里）
     */
    private fun haversineDistance(
        lat1: Double, lng1: Double,
        lat2: Double, lng2: Double
    ): Double {
        val r = 6371.0 // 地球半径（公里）
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = (kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
                kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
                kotlin.math.sin(dLng / 2) * kotlin.math.sin(dLng / 2))
        val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
        return r * c
    }

    /**
     * 根据当前所在站点经纬度与真实日落时刻生成贴近天色的问候语
     */
    private fun getGreeting(
        lat: Double = _uiState.value.currentStation.lat,
        lng: Double = _uiState.value.currentStation.lng,
    ): String {
        return com.hsr.railfocus.util.SolarTimeCalculator.greetingKey(lat = lat, lng = lng)
    }

    private var weatherJob: kotlinx.coroutines.Job? = null

    private fun refreshCurrentStationWeather(station: Station) {
        weatherManager.updateCoordinates(station.lat, station.lng)
        weatherJob?.cancel()
        weatherJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            // 1. 先检查本地缓存（内存/Room）：新鲜缓存 <1ms 直接命中，零网络等待
            val cached = runCatching {
                weatherRepository.getCachedWeather(station.lat, station.lng)
            }.getOrNull()
            val now = System.currentTimeMillis()
            if (cached != null && now - cached.fetchedAt < WeatherRepository.WEATHER_TTL_MS) {
                ensureActive()
                weatherManager.setHomeWeather(cached)
                _uiState.update { it.copy(weatherInfo = cached, isWeatherSettled = true) }
                return@launch
            }

            // 2. 缓存过期或不存在：发起/复用启动期已开始的同网格网络请求（共享 per-grid Mutex，不会重复请求）
            val networkDeferred = async {
                runCatching { weatherRepository.getWeather(station.lat, station.lng) }.getOrNull()
            }

            // 冷启动且已有旧缓存时采用 stale-while-revalidate：
            // 给在线刷新 700ms 宽限期（正常 Wi-Fi/5G 下可直接拿到最新天气）；若弱网较慢，
            // 先用旧缓存立刻呈现天气并放行开屏，后台继续等待最新天气静默更新。
            if (cached != null && !_uiState.value.isWeatherSettled) {
                val fastFresh = withTimeoutOrNull(STARTUP_WEATHER_REFRESH_GRACE_MS) {
                    networkDeferred.await()
                }
                ensureActive()
                if (fastFresh != null) {
                    weatherManager.setHomeWeather(fastFresh)
                    _uiState.update { it.copy(weatherInfo = fastFresh, isWeatherSettled = true) }
                    return@launch
                }
                weatherManager.setHomeWeather(cached)
                _uiState.update { it.copy(weatherInfo = cached, isWeatherSettled = true) }
            }

            val fresh = networkDeferred.await()
            ensureActive()
            // 先同步写入 WeatherManager，再更新 UI 状态，确保 MapWeatherLayer 首帧组合时天气状态已就绪
            weatherManager.setHomeWeather(fresh)
            _uiState.update { it.copy(weatherInfo = fresh, isWeatherSettled = true) }
        }
    }

    companion object {
        /** 冷启动存在过期天气缓存时，等待网络最新天气的宽限时长（超时则先展示缓存并后台刷新） */
        private const val STARTUP_WEATHER_REFRESH_GRACE_MS = 700L
    }
}

data class HomeUiState(
    val currentStation: Station = Station.DEFAULT,
    val currentLocation: LatLng = LatLng(31.9728, 118.8047),
    val currentStationName: String = "南京",
    val currentStationDisplayName: String = "南京南站",
    val greeting: String = "你好",
    val isLoading: Boolean = true,
    val isWeatherSettled: Boolean = false,
    val needsLocationPermission: Boolean = false,
    val error: String? = null,
    val weatherInfo: WeatherInfo? = null,
)
