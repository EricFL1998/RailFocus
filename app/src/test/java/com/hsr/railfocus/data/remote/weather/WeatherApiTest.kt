package com.hsr.railfocus.data.remote.weather

import com.hsr.railfocus.data.remote.BackendHttpClient
import com.hsr.railfocus.data.remote.BackendHttpClient.HttpResponse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WeatherApiTest {
    private val http = mockk<BackendHttpClient>()
    private val api = WeatherApi(http)
    private val path = "/v1/weather/current?lat=31.97&lon=118.80"
    private val observation = """
        {
            "weatherCode":0,"temperature":-3,"unit":"°C","observedAt":1798520400000,"stale":false,
            "locationKey":"101190101","areaName":"雨花台","cityName":"南京","provinceName":"江苏",
            "source":"和风天气","attributions":["https://developer.qweather.com/attribution.html","声明"],
            "extraField":42
        }
    """.trimIndent()

    @Test
    fun publicRequestRoundsStationCoordinatesAndPreservesObservation() = runTest {
        coEvery { http.request("GET", path) } returns HttpResponse(200, observation)
        val value = api.fetchCurrent(31.9728, 118.8047) as WeatherResponse.Current
        assertEquals(0, value.weatherCode)
        assertEquals(-3, value.temperature)
        assertEquals("南京", value.cityName)
        assertEquals("雨花台", value.areaName)
        assertEquals(1798520400000L, value.observedAt)
        assertEquals(listOf("https://developer.qweather.com/attribution.html", "声明"), value.attributions)
        coVerify(exactly = 1) { http.request("GET", path, jsonBody = null, bearerToken = null) }
    }

    @Test
    fun malformedOrNonCelsiusResponsesAreNotTreatedAsClearWeather() = runTest {
        for (body in listOf("{}", "offline", observation.replace("°C", "°F"), observation.replace(":0,", ":999,"))) {
            coEvery { http.request("GET", path) } returns HttpResponse(200, body)
            assertEquals(WeatherResponse.Unavailable(), api.fetchCurrent(31.97, 118.8))
        }
    }

    @Test
    fun serviceErrorsCarryRetryAfterAndNetworkFailureIsRecoverable() = runTest {
        for (status in listOf(429, 503)) {
            coEvery { http.request("GET", path) } returns HttpResponse(status, "", retryAfterSeconds = 91)
            assertEquals(WeatherResponse.Unavailable(91), api.fetchCurrent(31.97, 118.8))
        }
        coEvery { http.request("GET", path) } returns HttpResponse(502, observation)
        assertEquals(WeatherResponse.Unavailable(), api.fetchCurrent(31.97, 118.8))
        coEvery { http.request("GET", path) } throws IOException("offline")
        assertEquals(WeatherResponse.Unavailable(), api.fetchCurrent(31.97, 118.8))
    }

    @Test
    fun invalidCoordinatesNeverLeaveTheDevice() = runTest {
        assertEquals(WeatherResponse.Unavailable(), api.fetchCurrent(Double.NaN, 118.8))
        assertEquals(WeatherResponse.Unavailable(), api.fetchCurrent(31.97, 181.0))
        coVerify(exactly = 0) { http.request(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun cancellationIsNotReportedAsANetworkFailure() {
        coEvery { http.request("GET", path) } throws CancellationException("stopped")
        assertThrows(CancellationException::class.java) {
            runTest { api.fetchCurrent(31.97, 118.8) }
        }
    }
}
