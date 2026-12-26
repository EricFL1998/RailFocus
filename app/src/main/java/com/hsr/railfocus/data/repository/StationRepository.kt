package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.dataaccess.StationDataAccess
import com.hsr.railfocus.data.local.dataaccess.currentStationId
import com.hsr.railfocus.data.local.entity.toDomain
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.util.GeoPoint
import com.hsr.railfocus.util.PolylineCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StationRepository @Inject constructor(
    private val stationDataAccess: StationDataAccess,
) {
    private val cacheMutex = Mutex()

    @Volatile
    private var cachedDepartures: List<Station>? = null

    @Volatile
    private var cachedStations: List<Station>? = null

    @Volatile
    private var cachedStationMap: Map<String, Station>? = null

    /** 单站按需查询缓存：冷启动仅查当前所在站，避免触发全表数千车站扫描与排序 */
    private val singleStationCache = ConcurrentHashMap<String, Station>()

    private suspend fun ensureLoaded(): Pair<List<Station>, Map<String, Station>> {
        val list = cachedStations
        val map = cachedStationMap
        if (list != null && map != null) return list to map
        return cacheMutex.withLock {
            val existingList = cachedStations
            val existingMap = cachedStationMap
            if (existingList != null && existingMap != null) {
                existingList to existingMap
            } else {
                val loaded = withContext(Dispatchers.IO) {
                    stationDataAccess.getAll().map { it.toDomain() }
                }
                val indexed = loaded.associateBy { it.id }
                cachedStations = loaded
                cachedStationMap = indexed
                loaded to indexed
            }
        }
    }

    suspend fun getAllStations(): List<Station> = ensureLoaded().first

    suspend fun getStationMap(): Map<String, Station> = ensureLoaded().second

    suspend fun getStationById(id: String): Station? {
        val key = currentStationId(id)
        cachedStationMap?.let { return it[key] }
        singleStationCache[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            stationDataAccess.getById(key)?.toDomain()?.also { station ->
                singleStationCache[key] = station
            }
        }
    }

    private suspend fun departures(): List<Station> {
        cachedDepartures?.let { return it }
        return cacheMutex.withLock {
            cachedDepartures ?: withContext(Dispatchers.IO) {
                stationDataAccess.getDepartures().map { it.toDomain() }
            }.also { cachedDepartures = it }
        }
    }

    /** 定位只在已接入路网的车站间比较距离，避免未接入站的旧坐标干扰选站。 */
    suspend fun nearestDeparture(lat: Double, lng: Double): Station? = withContext(Dispatchers.IO) {
        val here = GeoPoint(lat, lng)
        departures().minByOrNull { PolylineCodec.haversineKm(here, GeoPoint(it.lat, it.lng)) }
    }

    suspend fun searchDepartures(query: String): List<Station> {
        val q = query.trim()
        val stations = departures()
        if (q.isEmpty()) return stations
        return withContext(Dispatchers.Default) {
            stations.filter { station ->
                station.name.contains(q, ignoreCase = true) ||
                    station.displayName.contains(q, ignoreCase = true) ||
                    station.city.contains(q, ignoreCase = true) ||
                    station.province.contains(q, ignoreCase = true)
            }
        }
    }
}
