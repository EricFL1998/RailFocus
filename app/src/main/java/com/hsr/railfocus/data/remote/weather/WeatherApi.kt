package com.hsr.railfocus.data.remote.weather

import com.hsr.railfocus.data.remote.BackendHttpClient
import com.hsr.railfocus.util.appJson
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

sealed interface WeatherResponse {
    @Serializable
    data class Current(
        val weatherCode: Int,
        val temperature: Int,
        val unit: String,
        val observedAt: Long,
        val stale: Boolean,
        val locationKey: String = "",
        val areaName: String = "",
        val cityName: String = "",
        val provinceName: String = "",
        val source: String,
        val attributions: List<String> = emptyList(),
    ) : WeatherResponse

    /** A server-wide pause applies to requests from every grid, including prefetch. */
    data class Unavailable(val retryAfterSeconds: Long? = null) : WeatherResponse
}

/** Only pass station or simulated train coordinates. QWeather credentials stay on the server. */
@Singleton
class WeatherApi @Inject constructor(private val http: BackendHttpClient) {
    suspend fun fetchCurrent(latitude: Double, longitude: Double): WeatherResponse {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return WeatherResponse.Unavailable()
        val path = String.format(Locale.US, "/v1/weather/current?lat=%.2f&lon=%.2f", latitude, longitude)
        return try {
            val response = http.request(method = "GET", path = path)
            when (response.statusCode) {
                200 -> {
                    val current = appJson.decodeFromString<WeatherResponse.Current>(response.body)
                    if (current.unit == "°C" && current.observedAt > 0 && current.source.isNotBlank() &&
                        current.weatherCode in 0..58 && current.temperature in -90..90
                    ) current else WeatherResponse.Unavailable()
                }
                429, 503 -> WeatherResponse.Unavailable(response.retryAfterSeconds ?: 60L)
                else -> WeatherResponse.Unavailable()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            WeatherResponse.Unavailable()
        }
    }
}
