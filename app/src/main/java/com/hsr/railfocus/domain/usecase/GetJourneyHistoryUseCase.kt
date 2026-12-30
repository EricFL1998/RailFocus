package com.hsr.railfocus.domain.usecase

import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.repository.JourneyStore
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetJourneyHistoryUseCase @Inject constructor(
    private val journeyRepository: JourneyStore,
) {
    operator fun invoke(): Flow<List<JourneyRecord>> {
        return journeyRepository.getJourneyHistoryFlow()
    }
}
