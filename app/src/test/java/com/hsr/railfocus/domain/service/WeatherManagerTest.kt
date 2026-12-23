package com.hsr.railfocus.domain.service

import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.domain.model.WeatherInfo
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherManagerTest {

    private val weatherManager = WeatherManager()

    private val homeRain = WeatherInfo(
        locationKey = "weathercn:101051306",
        areaName = "尖山",
        cityName = "双鸭山",
        weatherCode = 7, // 小雨
        temperatureC = 16.0,
        fetchedAt = 1000L,
    )

    private val journeySnow = WeatherInfo(
        locationKey = "weathercn:101050405",
        areaName = "桦南",
        cityName = "佳木斯",
        weatherCode = 14, // 小雪
        temperatureC = -2.0,
        fetchedAt = 2000L,
    )

    @Test
    fun homeWeather_drivesActiveConditionWhenNoJourney() = runTest {
        weatherManager.setHomeWeather(homeRain)
        assertEquals(homeRain, weatherManager.activeWeather.filterNotNull().first())
        assertEquals(WeatherCondition.LIGHT_RAIN, weatherManager.activeCondition.filterNotNull().first())
    }

    @Test
    fun journeyWeather_takesPrecedenceWhenJourneyIsActive() = runTest {
        weatherManager.setHomeWeather(homeRain)
        weatherManager.setJourneyActive(true)
        weatherManager.setJourneyWeather(journeySnow)

        // 旅程中跨入新城市，天气应切换为旅程实况天气（雪）
        assertEquals(journeySnow, weatherManager.activeWeather.first { it == journeySnow })
        assertEquals(WeatherCondition.LIGHT_SNOW, weatherManager.activeCondition.first { it == WeatherCondition.LIGHT_SNOW })
    }

    @Test
    fun journeyEnded_fallsBackToHomeWeather() = runTest {
        weatherManager.setHomeWeather(homeRain)
        weatherManager.setJourneyActive(true)
        weatherManager.setJourneyWeather(journeySnow)
        assertEquals(WeatherCondition.LIGHT_SNOW, weatherManager.activeCondition.first { it == WeatherCondition.LIGHT_SNOW })

        // 旅程结束
        weatherManager.setJourneyActive(false)
        assertEquals(WeatherCondition.LIGHT_RAIN, weatherManager.activeCondition.first { it == WeatherCondition.LIGHT_RAIN })
    }

    @Test
    fun activeJourney_usesHomeWeatherUntilJourneyWeatherArrives() = runTest {
        weatherManager.setJourneyActive(true)
        weatherManager.setHomeWeather(homeRain)
        assertEquals(homeRain, weatherManager.activeWeather.filterNotNull().first())
        assertEquals(WeatherCondition.LIGHT_RAIN, weatherManager.activeCondition.filterNotNull().first())
    }

    @Test
    fun missingStationWeather_clearsPreviousCondition() = runTest {
        weatherManager.setHomeWeather(homeRain)
        assertEquals(WeatherCondition.LIGHT_RAIN, weatherManager.activeCondition.filterNotNull().first())

        weatherManager.setHomeWeather(null)
        assertNull(weatherManager.activeWeather.first { it == null })
        assertNull(weatherManager.activeCondition.first { it == null })
    }
}
