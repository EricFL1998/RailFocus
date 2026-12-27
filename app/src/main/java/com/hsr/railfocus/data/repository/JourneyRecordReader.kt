package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.local.dataaccess.StationDataAccess
import com.hsr.railfocus.data.local.dataaccess.currentStationId
import com.hsr.railfocus.data.local.entity.JourneyRecordEntity
import com.hsr.railfocus.data.local.entity.toDomain
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.util.appJson
import com.hsr.railfocus.util.synchronizedLruCache
import kotlinx.coroutines.CancellationException

/** 从已落库的路线快照恢复车票，单条查询和批量历史共用同样的车站回退规则。 */
internal class JourneyRecordReader(private val stations: StationDataAccess) {
    private data class CachedPath(val json: String, val path: PathResult)

    private val paths = synchronizedLruCache<String, CachedPath>(256)

    fun clearCache() = paths.clear()

    fun readPath(entity: JourneyRecordEntity): PathResult? {
        // 漫游检查点和导入都可能替换同一 ID 的路径。写入尝试不能作为缓存来源。
        paths[entity.id]?.let { if (it.json == entity.pathJson) return it.path }
        val path = try {
            appJson.decodeFromString<PathResult>(entity.pathJson)
        } catch (_: IllegalArgumentException) {
            return null
        }
        paths[entity.id] = CachedPath(entity.pathJson, path)
        return path
    }

    suspend fun readHistory(entities: List<JourneyRecordEntity>): List<JourneyRecord> {
        if (entities.isEmpty()) return emptyList()
        val stationIds = entities.asSequence()
            .flatMap { sequenceOf(it.startStationId, it.endStationId) }
            .map(::currentStationId)
            .distinct()
            .toList()
        // 分批避免 SQLite 绑定参数上限，站点只需转换一次。
        val byId = stationIds.chunked(500)
            .flatMap { stations.getStationsByIds(it) }
            .associate { it.id to it.toDomain() }
        return entities.mapNotNull { entity -> read(entity) { byId[it] } }
    }

    suspend fun read(
        entity: JourneyRecordEntity,
        lookup: suspend (String) -> Station? = { stations.getById(it)?.toDomain() },
    ): JourneyRecord? {
        val path = readPath(entity) ?: return null
        suspend fun station(id: String): Station? {
            if (id.isBlank()) return null
            val current = lookup(currentStationId(id))
            if (current != null) return if (current.id == id) current else current.copy(id = id)
            // 路网已移除的站，仅从本趟车的快照中按原 ID 查找。
            return path.path.firstOrNull { it.id == id }
                ?: path.edges.firstNotNullOfOrNull { edge ->
                    when (id) {
                        edge.from.id -> edge.from
                        edge.to.id -> edge.to
                        else -> null
                    }
                }
        }
        return try {
            val start = station(entity.startStationId) ?: return null
            val end = station(entity.endStationId) ?: return null
            entity.toDomain(start, end, path)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}
