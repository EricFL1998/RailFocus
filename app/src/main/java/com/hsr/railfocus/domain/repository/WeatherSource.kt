package com.hsr.railfocus.domain.repository

import com.hsr.railfocus.domain.model.WeatherInfo

interface WeatherSource {
    suspend fun getWeather(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false,
    ): WeatherInfo?
}
