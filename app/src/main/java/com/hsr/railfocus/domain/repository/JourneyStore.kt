package com.hsr.railfocus.domain.repository

import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import kotlinx.coroutines.flow.Flow

/** 旅程用例的持久化接口。只有成功把 ACTIVE 转为终态的一方才返回 true。 */
interface JourneyStore {
    fun getJourneyHistoryFlow(): Flow<List<JourneyRecord>>
    suspend fun getJourneyById(id: String): JourneyRecord?
    suspend fun saveJourney(record: JourneyRecord)

    suspend fun completeJourney(
        journeyId: String,
        actualDurationMin: Int,
        delayMinutes: Int = 0,
        earnedTier: String? = null,
    ): Boolean

    suspend fun completeJustGoJourney(
        journeyId: String,
        endStation: Station,
        completedPath: PathResult,
        actualDurationMin: Int,
        completedAt: Long,
        delayMinutes: Int = 0,
        earnedTier: String? = null,
    ): Boolean

    suspend fun cancelJourney(journeyId: String, actualDurationMin: Int, delayMinutes: Int = 0): Boolean
}
