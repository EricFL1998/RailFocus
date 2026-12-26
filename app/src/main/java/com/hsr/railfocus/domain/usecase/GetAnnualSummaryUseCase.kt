package com.hsr.railfocus.domain.usecase

import com.hsr.railfocus.data.repository.JournalRepository
import com.hsr.railfocus.data.repository.JourneyRepository
import com.hsr.railfocus.domain.model.AnnualSummary
import com.hsr.railfocus.domain.model.AnnualSummaryWindow
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.domain.model.JourneyRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import javax.inject.Inject

class GetAnnualSummaryUseCase @Inject constructor(
    private val journeyRepository: JourneyRepository,
    private val journalRepository: JournalRepository,
) {
    operator fun invoke(
        year: Int = AnnualSummaryWindow.evaluate().targetYear,
        daysRemaining: Int = AnnualSummaryWindow.evaluate().daysRemaining,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Flow<AnnualSummary> {
        val calculator = AnnualSummaryCalculator(year, daysRemaining, zoneId)
        // 手账的编辑只影响手账统计，无需重新遍历全年车站和路径。
        return combine(
            journeyRepository.getJourneyHistoryFlow().map(calculator::journeys),
            journalRepository.getAllFlow().map(calculator::journals).distinctUntilChanged(),
        ) { summary, counts -> counts.applyTo(summary) }
            .flowOn(Dispatchers.Default)
    }

    companion object {
        fun computeSummary(
            year: Int,
            daysRemaining: Int,
            allJourneys: List<JourneyRecord>,
            allJournals: List<JourneyJournal>,
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): AnnualSummary {
            val calculator = AnnualSummaryCalculator(year, daysRemaining, zoneId)
            return calculator.journals(allJournals).applyTo(calculator.journeys(allJourneys))
        }
    }
}
