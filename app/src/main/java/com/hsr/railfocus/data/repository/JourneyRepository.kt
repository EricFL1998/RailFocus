package com.hsr.railfocus.data.repository

import androidx.room.withTransaction
import com.hsr.railfocus.data.local.UserDatabase
import com.hsr.railfocus.data.local.dataaccess.JourneyDataAccess
import com.hsr.railfocus.data.local.dataaccess.StationDataAccess
import com.hsr.railfocus.data.local.dataaccess.VisitedStationDataAccess
import com.hsr.railfocus.data.local.dataaccess.currentStationId
import com.hsr.railfocus.data.local.entity.JourneyRecordEntity
import com.hsr.railfocus.data.local.entity.StationEntity
import com.hsr.railfocus.data.local.entity.VisitedStationRecordEntity
import com.hsr.railfocus.data.local.entity.toDomain
import com.hsr.railfocus.data.local.entity.toEntity
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.util.appJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import java.util.Collections
import java.util.LinkedHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class JourneyRepository @Inject constructor(
    private val userDatabase: UserDatabase,
    private val journeyDataAccess: JourneyDataAccess,
    private val stationDataAccess: StationDataAccess,
    private val visitedStationDataAccess: VisitedStationDataAccess,
) {
    // 以旅程 ID 为 key 的有界 LRU 路径缓存（容量 256），避免以数 KB pathJson 作为 key 且 >32 条时退化为 0% 命中
    private val pathResultCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, PathResult>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PathResult>): Boolean =
                size > 256
        }
    )

    private fun decodeCachedPath(journeyId: String, pathJson: String): PathResult {
        pathResultCache[journeyId]?.let { return it }
        val decoded = appJson.decodeFromString<PathResult>(pathJson)
        pathResultCache[journeyId] = decoded
        return decoded
    }

    /** 优先使用现有站名和坐标。已从路网移除的车站，只按原 ID 从本趟旅程的快照恢复。 */
    private suspend fun restore(
        entity: JourneyRecordEntity,
        lookup: suspend (String) -> StationEntity? = stationDataAccess::getById,
    ): JourneyRecord? {
        return try {
            val path = decodeCachedPath(entity.id, entity.pathJson)
            suspend fun station(id: String): Station? {
                if (id.isBlank()) return null
                val current = lookup(currentStationId(id))?.toDomain()
                if (current != null) return if (current.id == id) current else current.copy(id = id)
                return path.path.firstOrNull { it.id == id }
                    ?: path.edges.firstNotNullOfOrNull { edge ->
                        when (id) {
                            edge.from.id -> edge.from
                            edge.to.id -> edge.to
                            else -> null
                        }
                    }
            }
            val start = station(entity.startStationId) ?: return null
            val end = station(entity.endStationId) ?: return null
            entity.toDomain(start, end, path)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun getJourneyHistoryFlow(): Flow<List<JourneyRecord>> {
        // 只查询已完成/已取消的历史，并将 JSON 解码与车站映射下沉到 IO 线程
        return journeyDataAccess.getCompletedHistoryFlow().map { entities ->
            if (entities.isEmpty()) return@map emptyList()

            val stationIds = entities.asSequence()
                .flatMap { sequenceOf(it.startStationId, it.endStationId) }
                .map(::currentStationId)
                .distinct()
                .toList()
            // 分批查询避免 SQLite 999 绑定参数上限
            val stationMap = stationIds.chunked(500)
                .flatMap { batch -> stationDataAccess.getStationsByIds(batch) }
                .associateBy { it.id }

            entities.mapNotNull { entity -> restore(entity) { stationMap[it] } }
        }.flowOn(Dispatchers.IO)
    }

    suspend fun saveJourney(record: JourneyRecord) {
        val pathJson = appJson.encodeToString(record.path)
        pathResultCache[record.id] = record.path
        userDatabase.withTransaction {
            journeyDataAccess.insert(record.toEntity(pathJson))
            if (record.status == com.hsr.railfocus.domain.model.JourneyStatus.COMPLETED) {
                val now = System.currentTimeMillis()
                val records = record.path.path.map { station ->
                    VisitedStationRecordEntity(
                        stationId = station.id,
                        journeyId = record.id,
                        visitedAt = now,
                    )
                }
                visitedStationDataAccess.insertAll(records)
            }
        }
    }

    /**
     * 获取当前进行中的旅程（用于进程被杀后的恢复）
     */
    suspend fun getActiveJourney(): JourneyRecord? {
        val entity = journeyDataAccess.getActiveJourney() ?: return null
        return restore(entity)
    }

    /**
     * 更新进行中旅程的检查点剩余秒数
     */
    suspend fun updateRemaining(journeyId: String, remainingSec: Int) {
        journeyDataAccess.updateRemaining(journeyId, remainingSec)
    }

    /**
     * 更新「Just Go」进行中旅程的动态路径与已行进秒数检查点
     */
    suspend fun updateActiveOpenEndedRoute(
        journeyId: String,
        endStationId: String,
        path: PathResult,
        elapsedSec: Int,
    ) {
        val pathJson = appJson.encodeToString(path)
        pathResultCache[journeyId] = path
        journeyDataAccess.updateActiveOpenEndedRoute(
            id = journeyId,
            endStationId = endStationId,
            pathJson = pathJson,
            elapsedSec = elapsedSec,
        )
    }

    /**
     * 原子完成「Just Go」旅程，写回实际下车站、截断后的完整路径、实际时长与到达时间，并记录沿途打卡站。
     */
    suspend fun completeJustGoJourney(
        journeyId: String,
        endStation: Station,
        completedPath: PathResult,
        actualDurationMin: Int,
        completedAt: Long,
        delayMinutes: Int = 0,
        earnedTier: String? = null,
    ): Boolean {
        val pathJson = appJson.encodeToString(completedPath)
        pathResultCache[journeyId] = completedPath
        return userDatabase.withTransaction {
            val updated = journeyDataAccess.markJustGoCompletedIfActive(
                id = journeyId,
                endStationId = endStation.id,
                pathJson = pathJson,
                plannedDurationMin = actualDurationMin,
                actualDurationMin = actualDurationMin,
                completedAt = completedAt,
                delayMinutes = delayMinutes,
                earnedTier = earnedTier,
            )
            if (updated > 0) {
                val records = completedPath.path.map { station ->
                    VisitedStationRecordEntity(
                        stationId = station.id,
                        journeyId = journeyId,
                        visitedAt = completedAt,
                    )
                }
                visitedStationDataAccess.insertAll(records)
                true
            } else {
                false
            }
        }
    }

    /**
     * 根据ID获取旅程记录
     */
    suspend fun getJourneyById(id: String): JourneyRecord? {
        val entity = journeyDataAccess.getById(id) ?: return null
        return restore(entity)
    }

    /**
     * 完成旅程（原子事务保证，且幂等排他）
     * @return true 表示成功将 ACTIVE 旅程标记为 COMPLETED；若已被其他流程完成则返回 false
     */
    suspend fun completeJourney(
        journeyId: String,
        actualDurationMin: Int,
        delayMinutes: Int = 0,
        earnedTier: String? = null
    ): Boolean {
        return userDatabase.withTransaction {
            val updated = journeyDataAccess.markCompletedIfActive(
                id = journeyId,
                actualDurationMin = actualDurationMin,
                completedAt = System.currentTimeMillis(),
                delayMinutes = delayMinutes,
                earnedTier = earnedTier,
            )
            if (updated > 0) {
                // 直接读取 pathJson 解码，省去事务内 2 次多余的 RailDatabase 车站查询
                val entity = journeyDataAccess.getById(journeyId)
                val path = entity?.let {
                    runCatching { decodeCachedPath(it.id, it.pathJson) }.getOrNull()
                }
                path?.let {
                    val now = System.currentTimeMillis()
                    val records = it.path.map { station ->
                        VisitedStationRecordEntity(
                            stationId = station.id,
                            journeyId = journeyId,
                            visitedAt = now,
                        )
                    }
                    visitedStationDataAccess.insertAll(records)
                }
                true
            } else {
                false
            }
        }
    }

    /**
     * 取消旅程（原子事务保证）
     */
    suspend fun cancelJourney(journeyId: String, actualDurationMin: Int, delayMinutes: Int = 0): Boolean {
        return userDatabase.withTransaction {
            val updated = journeyDataAccess.markCancelledIfActive(
                id = journeyId,
                actualDurationMin = actualDurationMin,
                completedAt = System.currentTimeMillis(),
                delayMinutes = delayMinutes,
            )
            updated > 0
        }
    }

    /**
     * 清除所有旅程和访问记录
     */
    suspend fun clearAllData() {
        userDatabase.withTransaction {
            journeyDataAccess.deleteAll()
            visitedStationDataAccess.deleteAll()
        }
        pathResultCache.clear()
    }
}
