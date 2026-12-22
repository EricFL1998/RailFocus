package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.dataaccess.StationDataAccess
import com.hsr.railfocus.data.local.entity.toDomain
import com.hsr.railfocus.domain.model.Station
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StationRepository @Inject constructor(
    private val stationDataAccess: StationDataAccess,
) {
    private val cacheMutex = Mutex()

    @Volatile
    private var cachedStations: List<Station>? = null

    @Volatile
    private var cachedStationMap: Map<String, Station>? = null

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
        cachedStationMap?.let { return it[id] }
        return ensureLoaded().second[id]
    }

    suspend fun searchStations(query: String): List<Station> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val stations = getAllStations()
        return withContext(Dispatchers.Default) {
            stations.filter { station ->
                station.name.contains(q, ignoreCase = true) ||
                    station.city.contains(q, ignoreCase = true) ||
                    station.province.contains(q, ignoreCase = true)
            }
        }
    }
}
