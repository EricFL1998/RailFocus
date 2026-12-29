package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.dataaccess.WeatherDataAccess
import com.hsr.railfocus.data.local.entity.WeatherCacheEntity
import com.hsr.railfocus.data.remote.weather.WeatherApi
import com.hsr.railfocus.data.remote.weather.WeatherResponse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class WeatherRepositoryTest {

    private val api: WeatherApi = mockk()
    private val dao: WeatherDataAccess = mockk(relaxed = true)
    private lateinit var repository: WeatherRepository

    private var now = 1_000_000_000L

    private val lat = 34.7466
    private val lon = 113.6254
    private val gridKey = "34.7,113.6"

    private val currentResult = WeatherResponse.Current(
        locationKey = "101180109",
        areaName = "中原",
        cityName = "郑州",
        provinceName = "河南",
        weatherCode = 7,
        temperature = 21,
        unit = "°C",
        observedAt = now - 1000L,
        stale = false,
        source = "和风天气",
        attributions = listOf("https://developer.qweather.com/attribution.html"),
    )

    private fun cachedEntity(
        geoFetchedAt: Long = now,
        weatherFetchedAt: Long = now,
    ) = WeatherCacheEntity(
        gridKey = gridKey,
        locationKey = currentResult.locationKey,
        areaName = currentResult.areaName,
        cityName = currentResult.cityName,
        provinceName = currentResult.provinceName,
        weatherCode = 7,
        temperatureC = 21.0,
        geoFetchedAt = geoFetchedAt,
        weatherFetchedAt = weatherFetchedAt,
        observedAt = weatherFetchedAt - 1000L,
        stale = false,
        source = "和风天气",
        attributionsJson = "[]",
    )

    @Before
    fun setUp() {
        repository = WeatherRepository(api, dao)
        repository.nowProvider = { now }
    }

    @Test
    fun freshCache_isReturnedWithoutNetwork() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns cachedEntity(
            weatherFetchedAt = now - 10 * 60 * 1000L, // 10 分钟前，仍新鲜
        )

        val result = repository.getWeather(lat, lon)

        assertNotNull(result)
        assertEquals("101180109", result!!.locationKey)
        assertEquals(7, result.weatherCode)
        assertEquals(21.0, result.temperatureC, 0.001)
        coVerify(exactly = 0) { api.fetchCurrent(any(), any()) }
    }

    @Test
    fun staleCache_triggersOneWeatherAndLocationRequest() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns cachedEntity(
            geoFetchedAt = now - 24 * 60 * 60 * 1000L,
            weatherFetchedAt = now - 60 * 60 * 1000L, // 天气 1 小时前，过期
        )
        coEvery { api.fetchCurrent(lat, lon) } returns currentResult

        val result = repository.getWeather(lat, lon)

        assertNotNull(result)
        assertEquals("郑州", result!!.cityName)
        coVerify(exactly = 1) { dao.getByGrid(gridKey) }
        coVerify(exactly = 1) { api.fetchCurrent(lat, lon) }
        coVerify(exactly = 1) { dao.upsert(any()) }
    }

    @Test
    fun partialResponse_keepsCachedCityAndRefreshesWeather() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns cachedEntity(weatherFetchedAt = now - 3_600_000L)
        coEvery { api.fetchCurrent(lat, lon) } returns currentResult.copy(
            locationKey = "", cityName = "", areaName = "", provinceName = "", temperature = -3,
        )
        val refreshed = repository.getWeather(lat, lon)!!
        assertEquals("郑州", refreshed.cityName)
        assertEquals("中原", refreshed.areaName)
        assertEquals(-3.0, refreshed.temperatureC, 0.0)
    }

    @Test
    fun coldStart_successfulFetch_persistsEntity() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns null
        coEvery { api.fetchCurrent(lat, lon) } returns currentResult

        val result = repository.getWeather(lat, lon)

        assertNotNull(result)
        assertEquals("中原", result!!.areaName)
        assertEquals(currentResult.source, result.source)
        assertEquals(currentResult.attributions, result.attributions)
        assertEquals(currentResult.observedAt, result.observedAt)
        assertEquals(false, result.stale)
        assertEquals("郑州", result.cityName)
        coVerify(exactly = 1) { dao.getByGrid(gridKey) }
        coVerify(exactly = 1) {
            dao.upsert(match {
                it.gridKey == gridKey &&
                    it.locationKey == currentResult.locationKey &&
                    it.weatherCode == 7 &&
                    it.geoFetchedAt > 0
            })
        }
    }

    @Test
    fun networkFailure_withStaleCache_fallsBackToStaleCache() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns cachedEntity(
            geoFetchedAt = now - 8L * 24 * 60 * 60 * 1000,
            weatherFetchedAt = now - 60 * 60 * 1000L,
        )
        coEvery { api.fetchCurrent(lat, lon) } returns WeatherResponse.Unavailable()

        val result = repository.getWeather(lat, lon)

        // 即使缓存过期，也回退旧数据而不是返回 null（高铁弱网场景）
        assertNotNull(result)
        assertEquals(7, result!!.weatherCode)
        assertEquals(true, result.stale)
    }

    @Test
    fun networkFailure_withoutCache_returnsNull() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns null
        coEvery { api.fetchCurrent(lat, lon) } returns WeatherResponse.Unavailable()

        val result = repository.getWeather(lat, lon)

        assertNull(result)
    }

    @Test
    fun geoFailure_weatherStillAvailableWithoutCity() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns null
        coEvery { api.fetchCurrent(lat, lon) } returns currentResult.copy(
            locationKey = "", cityName = "", areaName = "", provinceName = "",
        )

        val result = repository.getWeather(lat, lon)

        // geo 失败不应阻断天气查询（服务端可按坐标匹配最近站点）
        assertNotNull(result)
        assertEquals("", result!!.locationKey)
        assertEquals(21.0, result.temperatureC, 0.001)
    }

    @Test
    fun prefetch_deduplicatesSameGridAndSkipsFreshCache() = runTest {
        // 两个坐标落在同一网格，一个落在相邻网格
        val p1 = 34.71 to 113.61
        val p2 = 34.74 to 113.64
        val p3 = 39.91 to 116.41 // 北京，另一个网格
        val grid1 = "34.7,113.6"
        val grid3 = "39.9,116.4"

        // grid1 缓存新鲜应跳过；grid3 无缓存应请求
        coEvery { dao.getByGrid(grid1) } returns cachedEntity(weatherFetchedAt = now)
        coEvery { dao.getByGrid(grid3) } returns null
        coEvery { api.fetchCurrent(p3.first, p3.second) } returns currentResult

        repeat(2) { repository.prefetch(listOf(p1, p2, p3)) }

        coVerify(exactly = 1) { dao.getByGrid(grid1) }
        coVerify(exactly = 1) { dao.getByGrid(grid3) }
        coVerify(exactly = 0) { api.fetchCurrent(p1.first, p1.second) }
        coVerify(exactly = 0) { api.fetchCurrent(p2.first, p2.second) }
        coVerify(exactly = 1) { api.fetchCurrent(p3.first, p3.second) }
    }

    @Test
    fun prefetchAndConcurrentRequests_shareOneColdGridRefresh() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns null
        coEvery { api.fetchCurrent(lat, lon) } coAnswers {
            delay(100)
            currentResult
        }

        val prefetch = launch { repository.prefetch(listOf(lat to lon)) }
        val results = List(6) { async { repository.getWeather(lat, lon) } }.awaitAll()
        prefetch.join()

        results.forEach { assertEquals(now, it?.fetchedAt) }
        coVerify(exactly = 1) { dao.getByGrid(gridKey) }
        coVerify(exactly = 1) { api.fetchCurrent(any(), any()) }
        coVerify(exactly = 1) { dao.upsert(any()) }
    }

    @Test
    fun delayedCacheOnlyRead_doesNotOverwriteNewerWeather() = runTest {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val stale = cachedEntity(weatherFetchedAt = now - WeatherRepository.WEATHER_TTL_MS)
        coEvery { dao.getByGrid(gridKey) } coAnswers {
            if (started.complete(Unit)) release.await()
            stale
        }
        coEvery { api.fetchCurrent(lat, lon) } returns currentResult

        val lookup = async { repository.getCachedWeather(lat, lon) }
        started.await()
        val refreshed = repository.getWeather(lat, lon)
        release.complete(Unit)

        assertEquals(now, refreshed?.fetchedAt)
        assertEquals(refreshed, lookup.await())
        assertEquals(refreshed, repository.getCachedWeather(lat, lon))
    }

    @Test
    fun prefetch_roomFailureDoesNotSkipOtherGrids() = runTest {
        coEvery { dao.getByGrid("39.9,116.4") } throws IOException("read failed")
        coEvery { dao.getByGrid(gridKey) } returns null
        coEvery { api.fetchCurrent(lat, lon) } returns currentResult

        repository.prefetch(listOf(39.91 to 116.41, lat to lon))

        assertEquals(now, repository.getCachedWeather(lat, lon)?.fetchedAt)
        coVerify(exactly = 1) { dao.upsert(match { it.gridKey == gridKey }) }
    }

    @Test
    fun prefetch_cancellationPropagatesWithoutWritingWeather() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns null

        coEvery { api.fetchCurrent(lat, lon) } throws CancellationException("stopped")
        try {
            repository.prefetch(listOf(lat to lon))
            throw AssertionError("cancellation must propagate")
        } catch (e: CancellationException) {
            assertEquals("stopped", e.message)
        }
        coVerify(exactly = 0) { dao.upsert(any()) }
    }

    @Test
    fun prefetch_limitsConcurrentReadsToFourGrids() = runTest {
        var active = 0
        var peak = 0
        coEvery { dao.getByGrid(any()) } coAnswers {
            active++
            peak = maxOf(peak, active)
            delay(100)
            active--
            cachedEntity().copy(gridKey = firstArg())
        }

        repository.prefetch(List(10) { (lat + it) to lon })

        assertEquals(4, peak)
        coVerify(exactly = 10) { dao.getByGrid(any()) }
    }

    @Test
    fun forceRefresh_ignoresWeatherTtl() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns cachedEntity(
            weatherFetchedAt = now, // 缓存新鲜，但强制刷新
        )
        coEvery { api.fetchCurrent(lat, lon) } returns currentResult

        repository.getWeather(lat, lon)
        repository.getWeather(lat, lon, forceRefresh = true)

        coVerify(exactly = 1) { dao.getByGrid(gridKey) }
        coVerify(exactly = 1) { api.fetchCurrent(lat, lon) }
    }

    @Test
    fun tenMinuteOldObservationOnlyHasTwentyMinutesOfFreshnessLeft() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns null
        coEvery { api.fetchCurrent(lat, lon) } returns currentResult.copy(observedAt = now - 600_000L)
        assertEquals(false, repository.getWeather(lat, lon)?.stale)
        now += 1_200_000L
        assertEquals(true, repository.getCachedWeather(lat, lon)?.stale)
        coEvery { api.fetchCurrent(lat, lon) } returns currentResult.copy(observedAt = now)
        assertEquals(false, repository.getWeather(lat, lon)?.stale)
        coVerify(exactly = 2) { api.fetchCurrent(lat, lon) }
    }

    @Test
    fun staleObservation_isLabelledAndRetriedWithoutRenewingTheCache() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns null
        val old = currentResult.copy(observedAt = now - 6_000_000L, stale = true)
        coEvery { api.fetchCurrent(lat, lon) } returnsMany listOf(old, currentResult)

        assertEquals(old.observedAt, repository.getWeather(lat, lon)?.fetchedAt)
        assertEquals(true, repository.getCachedWeather(lat, lon)?.stale)
        assertEquals(true, repository.getWeather(lat, lon)?.stale)
        now += 30_000L
        assertEquals(false, repository.getWeather(lat, lon)?.stale)
        coVerify(exactly = 2) { api.fetchCurrent(lat, lon) }
    }

    @Test
    fun olderServerFallback_doesNotReplaceNewerLocalObservation() = runTest {
        coEvery { dao.getByGrid(gridKey) } returns cachedEntity(weatherFetchedAt = now - 3_600_000L)
        coEvery { api.fetchCurrent(lat, lon) } returns currentResult.copy(
            observedAt = now - 6_000_000L, temperature = 38, stale = true,
        )
        val weather = repository.getWeather(lat, lon)!!
        assertEquals(21.0, weather.temperatureC, 0.0)
        assertEquals(true, weather.stale)
        coVerify(exactly = 0) { dao.upsert(any()) }
    }

    @Test
    fun serverRetryAfter_blocksOtherGridsAndForceRefreshUntilExpiry() = runTest {
        coEvery { dao.getByGrid(any()) } returns null
        coEvery { api.fetchCurrent(any(), any()) } returnsMany listOf(WeatherResponse.Unavailable(120), currentResult)

        assertNull(repository.getWeather(lat, lon))
        now += 119_999
        repository.prefetch(listOf(31.97 to 118.79))
        assertNull(repository.getWeather(lat, lon, forceRefresh = true))
        now++
        assertNotNull(repository.getWeather(lat, lon))
        coVerify(exactly = 2) { api.fetchCurrent(any(), any()) }
    }

    @Test
    fun failedLocation_backsOffOnlyThisGrid() = runTest {
        coEvery { dao.getByGrid(any()) } returns null
        coEvery { api.fetchCurrent(any(), any()) } returnsMany listOf(WeatherResponse.Unavailable(), currentResult)
        assertNull(repository.getWeather(lat, lon))
        assertNull(repository.getWeather(lat, lon))
        assertNotNull(repository.getWeather(31.97, 118.79))
        coVerify(exactly = 2) { api.fetchCurrent(any(), any()) }
    }
}
