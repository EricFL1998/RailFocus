package com.hsr.railfocus.domain.service

import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.domain.model.WeatherInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 全局活动天气管理器。
 *
 * 统一协调当前 App 界面应该生效的天气效果：
 * - 旅程进行中：使用列车沿途实时探测并跨城更新的天气 [journeyWeather]；
 * - 旅程未开始、已结束或沿途天气尚未返回时，使用当前车站的天气 [homeWeather]。
 */
@Singleton
class WeatherManager @Inject constructor() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _homeWeather = MutableStateFlow<WeatherInfo?>(null)
    val homeWeather: StateFlow<WeatherInfo?> = _homeWeather.asStateFlow()

    private val _journeyWeather = MutableStateFlow<WeatherInfo?>(null)
    val journeyWeather: StateFlow<WeatherInfo?> = _journeyWeather.asStateFlow()

    private val _isJourneyActive = MutableStateFlow(false)
    val isJourneyActive: StateFlow<Boolean> = _isJourneyActive.asStateFlow()

    /** 当前所在城市/车站的真实经纬度，供全局天文日出日落昼夜判定使用 */
    private val _activeCoordinates = MutableStateFlow(
        com.hsr.railfocus.util.SolarTimeCalculator.DEFAULT_LAT to
            com.hsr.railfocus.util.SolarTimeCalculator.DEFAULT_LNG
    )
    val activeCoordinates: StateFlow<Pair<Double, Double>> = _activeCoordinates.asStateFlow()

    /**
     * 当前生效的天气信息
     */
    val activeWeather: StateFlow<WeatherInfo?> = combine(
        _homeWeather,
        _journeyWeather,
        _isJourneyActive,
    ) { home, journey, journeyActive ->
        if (journeyActive && journey != null) journey else home
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = null,
    )

    /**
     * 当前界面生效的天气现象（驱动粒子动效）
     */
    val activeCondition: StateFlow<WeatherCondition?> = activeWeather.map { weather ->
        weather?.condition
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = null,
    )

    fun updateCoordinates(lat: Double, lng: Double) {
        if (lat != 0.0 || lng != 0.0) {
            _activeCoordinates.value = lat to lng
        }
    }

    fun setHomeWeather(weather: WeatherInfo?) {
        _homeWeather.value = weather
    }

    fun setJourneyWeather(weather: WeatherInfo?) {
        _journeyWeather.value = weather
    }

    fun setJourneyActive(active: Boolean) {
        _isJourneyActive.value = active
        if (!active) {
            _journeyWeather.value = null
        }
    }
}
