package com.hsr.railfocus.data.repository

import androidx.room.withTransaction
import com.hsr.railfocus.data.local.UserDatabase
import com.hsr.railfocus.data.local.dataaccess.JourneyDataAccess
import com.hsr.railfocus.data.local.dataaccess.StationDataAccess
import com.hsr.railfocus.data.local.dataaccess.VisitedStationDataAccess
import com.hsr.railfocus.data.local.entity.VisitedStationRecordEntity
import com.hsr.railfocus.data.local.entity.toEntity
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.repository.JourneyStore
import com.hsr.railfocus.util.appJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class JourneyRepository @Inject constructor(
    private val userDatabase: UserDatabase,
    private val journeyDataAccess: JourneyDataAccess,
    stationDataAccess: StationDataAccess,
    private val visitedStationDataAccess: VisitedStationDataAccess,
) : JourneyStore {
    private val reader = JourneyRecordReader(stationDataAccess)

    override fun getJourneyHistoryFlow(): Flow<List<JourneyRecord>> =
        journeyDataAccess.getCompletedHistoryFlow()
            // ACTIVE 检查点也会触发 Room 的整表通知，历史未变时无需重查车站、重建车票。
            .distinctUntilChanged()
            .map(reader::readHistory)
            .flowOn(Dispatchers.IO)

    override suspend fun getJourneyById(id: String): JourneyRecord? =
        journeyDataAccess.getById(id)?.let { reader.read(it) }

    suspend fun getActiveJourney(): JourneyRecord? =
        journeyDataAccess.getActiveJourney()?.let { reader.read(it) }

    override suspend fun saveJourney(record: JourneyRecord) {
        val entity = record.toEntity(appJson.encodeToString(record.path))
        userDatabase.withTransaction {
            journeyDataAccess.insert(entity)
            if (record.status == JourneyStatus.COMPLETED) {
                recordVisits(record.id, record.path, System.currentTimeMillis())
            }
        }
    }

    suspend fun updateRemaining(journeyId: String, remainingSec: Int) {
        journeyDataAccess.updateRemaining(journeyId, remainingSec)
    }

    /** 漫游检查点同时保存动态路径和已行进秒数。 */
    suspend fun updateActiveOpenEndedRoute(
        journeyId: String,
        endStationId: String,
        path: PathResult,
        elapsedSec: Int,
    ) {
        journeyDataAccess.updateActiveOpenEndedRoute(
            id = journeyId,
            endStationId = endStationId,
            pathJson = appJson.encodeToString(path),
            elapsedSec = elapsedSec,
        )
    }

    override suspend fun completeJustGoJourney(
        journeyId: String,
        endStation: Station,
        completedPath: PathResult,
        actualDurationMin: Int,
        completedAt: Long,
        delayMinutes: Int,
        earnedTier: String?,
    ): Boolean {
        val pathJson = appJson.encodeToString(completedPath)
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
            if (updated == 0) return@withTransaction false
            recordVisits(journeyId, completedPath, completedAt)
            true
        }
    }

    override suspend fun completeJourney(
        journeyId: String,
        actualDurationMin: Int,
        delayMinutes: Int,
        earnedTier: String?,
    ): Boolean = userDatabase.withTransaction {
        val completedAt = System.currentTimeMillis()
        val updated = journeyDataAccess.markCompletedIfActive(
            id = journeyId,
            actualDurationMin = actualDurationMin,
            completedAt = completedAt,
            delayMinutes = delayMinutes,
            earnedTier = earnedTier,
        )
        if (updated == 0) return@withTransaction false
        // 只需路径，不在用户库事务中查询另一个数据库的车站。
        journeyDataAccess.getById(journeyId)?.let(reader::readPath)?.let { path ->
            recordVisits(journeyId, path, completedAt)
        }
        true
    }

    private suspend fun recordVisits(journeyId: String, path: PathResult, visitedAt: Long) {
        val visits = path.path.map { station ->
            VisitedStationRecordEntity(stationId = station.id, journeyId = journeyId, visitedAt = visitedAt)
        }
        visitedStationDataAccess.insertAll(visits)
    }

    override suspend fun cancelJourney(journeyId: String, actualDurationMin: Int, delayMinutes: Int): Boolean =
        journeyDataAccess.markCancelledIfActive(
            id = journeyId,
            actualDurationMin = actualDurationMin,
            completedAt = System.currentTimeMillis(),
            delayMinutes = delayMinutes,
        ) > 0

    suspend fun clearAllData() {
        userDatabase.withTransaction {
            journeyDataAccess.deleteAll()
            visitedStationDataAccess.deleteAll()
        }
        reader.clearCache()
    }
}
