package com.hsr.railfocus.domain.usecase

import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.repository.JourneyStore
import com.hsr.railfocus.domain.service.DestinationCalculator
import java.util.UUID
import javax.inject.Inject

class StartJourneyUseCase @Inject constructor(
    private val journeyRepository: JourneyStore,
    private val destinations: DestinationCalculator,
) {
    suspend operator fun invoke(
        startStation: Station,
        endStation: Station,
        path: PathResult,
        plannedDurationMin: Int,
        actualDurationMin: Int,
        status: JourneyStatus = JourneyStatus.COMPLETED,
        focusType: String? = null,
        seatNumber: String? = null,
        carriageNumber: String? = null,
        completedAt: Long? = null,
        delayMinutes: Int = 0,
        earnedTier: String? = null,
        reservedJourneyId: String? = null,
        startedAtMs: Long? = null,
    ): JourneyRecord {
        val createdAt = startedAtMs ?: System.currentTimeMillis()
        val actualCompletedAt = completedAt ?: if (status == JourneyStatus.COMPLETED) {
            // 兼容：如果未传完成时间，按实际专注时长推算
            createdAt + (actualDurationMin * 60 * 1000L)
        } else null
        val record = JourneyRecord(
            id = reservedJourneyId ?: UUID.randomUUID().toString(),
            startStation = startStation,
            endStation = endStation,
            plannedDurationMin = plannedDurationMin,
            actualDurationMin = actualDurationMin,
            path = path,
            createdAt = createdAt,
            completedAt = actualCompletedAt,
            status = status,
            focusType = focusType,
            seatNumber = seatNumber,
            carriageNumber = carriageNumber,
            delayMinutes = delayMinutes,
            earnedTier = earnedTier,
        )
        journeyRepository.saveJourney(record)
        if (status == JourneyStatus.COMPLETED) destinations.clearCache()
        return record
    }
}
