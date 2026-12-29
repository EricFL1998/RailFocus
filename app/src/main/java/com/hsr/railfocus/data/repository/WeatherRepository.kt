package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.dataaccess.WeatherDataAccess
import com.hsr.railfocus.data.local.entity.WeatherCacheEntity
import com.hsr.railfocus.data.local.entity.toDomain
import com.hsr.railfocus.data.remote.weather.WeatherApi
import com.hsr.railfocus.data.remote.weather.WeatherResponse
import com.hsr.railfocus.domain.model.WeatherInfo
import com.hsr.railfocus.domain.repository.WeatherSource
import com.hsr.railfocus.util.GeoGrid
import com.hsr.railfocus.util.appJson
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.encodeToString

/** 车站和模拟列车共用同一网格的实况，弱网时优先保留最近一份观测。 */
@Singleton
class WeatherRepository @Inject constructor(
    private val api: WeatherApi,
    private val weatherDataAccess: WeatherDataAccess,
) : WeatherSource {
    companion object {
        /** 天气缓存有效期：30 分钟 */
        const val WEATHER_TTL_MS: Long = 30 * 60 * 1000L

        private const val RETRY_DELAY_MS = 30_000L

        /** 后台批量预取的并发上限 */
        private const val PREFETCH_CONCURRENCY = 4
    }

    /** 每个网格一把锁，收敛同一网格的并发刷新 */
    private val gridLocks = ConcurrentHashMap<String, Mutex>()

    /** 进程内轻量内存缓存：启动预取命中后 HomeViewModel 零耗时复用，免二次查库 */
    private val memoryCache = ConcurrentHashMap<String, WeatherCacheEntity>()

    // 列车位置每秒更新。限流和维护通知跨网格生效，普通故障仅暂停当前网格。
    private val serviceRetryAt = AtomicLong(0L)
    private val gridRetryAt = ConcurrentHashMap<String, Long>()

    /** 当前时间（可注入以便测试） */
    internal var nowProvider: () -> Long = { System.currentTimeMillis() }

    /**
     * 仅读取本地缓存（内存 -> Room），绝不发起网络请求。
     * 用于冷启动弱网时的快速兜底展示（stale-while-revalidate）。
     */
    suspend fun getCachedWeather(latitude: Double, longitude: Double): WeatherInfo? {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        val cached = readCache(GeoGrid.keyOf(latitude, longitude)) ?: return null
        return cached.toDomain(expired = !cached.isFresh(nowProvider()))
    }

    private suspend fun readCache(gridKey: String): WeatherCacheEntity? {
        memoryCache[gridKey]?.let { return it }
        val stored = weatherDataAccess.getByGrid(gridKey) ?: return memoryCache[gridKey]
        // 仅读缓存的请求不等待网络锁。查库期间若刷新已完成，保留刚写入的天气。
        return memoryCache.putIfAbsent(gridKey, stored) ?: stored
    }

    private fun WeatherCacheEntity.isFresh(now: Long): Boolean =
        !stale && now - minOf(weatherFetchedAt, observedAt) in 0 until WEATHER_TTL_MS

    /** 强制刷新可跳过本地有效期，但不能跳过服务端限流。 */
    override suspend fun getWeather(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean,
    ): WeatherInfo? {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        val gridKey = GeoGrid.keyOf(latitude, longitude)
        if (!forceRefresh) {
            memoryCache[gridKey]?.takeIf { it.isFresh(nowProvider()) }?.let { return it.toDomain(expired = false) }
        }

        val mutex = gridLocks.getOrPut(gridKey) { Mutex() }
        return mutex.withLock {
            // 等锁期间，其他请求可能已经完成刷新。只在内存未命中时查询一次 Room。
            val cached = readCache(gridKey)
            val now = nowProvider()
            if (!forceRefresh && cached != null && cached.isFresh(now)) {
                return@withLock cached.toDomain(expired = false)
            }
            if (now < serviceRetryAt.get() || now < (gridRetryAt[gridKey] ?: 0L)) {
                return@withLock cached?.toDomain(expired = !cached.isFresh(now))
            }
            refreshLocked(gridKey, latitude, longitude, cached)
        }
    }

    /**
     * 后台批量预取多个地点的天气（供目的地列表、旅程沿途车站使用）。
     *
     * 按网格去重、跳过缓存仍新鲜的网格，最多 [PREFETCH_CONCURRENCY] 路并发；
     * 单个地点的读写或网络异常不影响其他地点，取消则终止整批预取。
     */
    suspend fun prefetch(points: List<Pair<Double, Double>>) {
        val targets = points.distinctBy { (lat, lon) -> GeoGrid.keyOf(lat, lon) }
        val semaphore = Semaphore(PREFETCH_CONCURRENCY)
        coroutineScope {
            targets.map { (lat, lon) ->
                async<Unit> {
                    semaphore.withPermit {
                        try {
                            getWeather(lat, lon)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // 后台预取失败时，该网格仍可在列车到达时按需重试。
                        }
                    }
                }
            }.awaitAll()
        }
    }

    private suspend fun refreshLocked(
        gridKey: String,
        latitude: Double,
        longitude: Double,
        cached: WeatherCacheEntity?,
    ): WeatherInfo? {
        val response = api.fetchCurrent(latitude, longitude)
        val now = nowProvider()
        when (response) {
            is WeatherResponse.Unavailable -> {
                val seconds = response.retryAfterSeconds
                if (seconds != null) {
                    val delay = seconds.coerceIn(1L, (Long.MAX_VALUE - now) / 1000L) * 1000L
                    serviceRetryAt.updateAndGet { maxOf(it, now + delay) }
                } else {
                    gridRetryAt[gridKey] = now + RETRY_DELAY_MS
                }
                return cached?.toDomain(expired = !cached.isFresh(now))
            }
            is WeatherResponse.Current -> {
                val stale = response.stale || now - response.observedAt >= WEATHER_TTL_MS
                if (stale || (cached != null && cached.observedAt > response.observedAt)) {
                    gridRetryAt[gridKey] = now + RETRY_DELAY_MS
                } else {
                    gridRetryAt.remove(gridKey)
                }

                // 不让服务端回退的数据覆盖本机更新的观测，也不把旧观测当成刚刚采集。
                if (cached != null && cached.observedAt > response.observedAt) {
                    return cached.toDomain(expired = !cached.isFresh(now))
                }
                val hasGeo = response.locationKey.isNotBlank() || response.cityName.isNotBlank()
                val entity = WeatherCacheEntity(
                    gridKey = gridKey,
                    locationKey = response.locationKey.ifBlank { cached?.locationKey.orEmpty() },
                    areaName = response.areaName.ifBlank { cached?.areaName.orEmpty() },
                    cityName = response.cityName.ifBlank { cached?.cityName.orEmpty() },
                    provinceName = response.provinceName.ifBlank { cached?.provinceName.orEmpty() },
                    geoFetchedAt = if (hasGeo) now else cached?.geoFetchedAt ?: 0L,
                    weatherCode = response.weatherCode,
                    temperatureC = response.temperature.toDouble(),
                    weatherFetchedAt = if (stale) response.observedAt else now,
                    observedAt = response.observedAt,
                    stale = stale,
                    source = response.source,
                    attributionsJson = appJson.encodeToString(response.attributions),
                )
                weatherDataAccess.upsert(entity)
                memoryCache[gridKey] = entity
                return entity.toDomain(expired = false)
            }
        }
    }
}
