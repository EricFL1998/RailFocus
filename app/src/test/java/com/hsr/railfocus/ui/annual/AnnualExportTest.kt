package com.hsr.railfocus.ui.annual

import com.hsr.railfocus.domain.model.AnnualFunFacts
import com.hsr.railfocus.domain.usecase.GetAnnualSummaryUseCase
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnualExportTest {
    private val empty = GetAnnualSummaryUseCase.computeSummary(
        year = 2026,
        daysRemaining = 3,
        allJourneys = emptyList(),
        allJournals = emptyList(),
    )

    @Test
    fun `text includes totals and omits personal details`() {
        val summary = empty.copy(
            totalJourneys = 11,
            totalDurationMin = 133,
            totalDistanceKm = 390.5,
            visitedCitiesCount = 4,
            activeDaysCount = 6,
            longestStreakDays = 3,
            topDestinationCity = "杭州",
            topDestinationStation = "杭州东",
            topFocusType = "准备面试",
            journalCount = 5,
            funFacts = AnnualFunFacts(favoriteSeat = "02 A"),
        )
        val text = annualShareText(summary, "铁道专注")

        assertTrue(text.startsWith("铁道专注 · 2026 年度总结"))
        assertTrue(text.contains("11 趟"))
        assertTrue(text.contains(annualDuration(133)))
        assertTrue(text.contains(annualDistance(390.5)))
        assertTrue(text.contains("4 座城市"))
        assertTrue(text.contains("6 天"))
        assertTrue(text.contains("连续 3 天"))
        assertFalse(text.contains("杭州"))
        assertFalse(text.contains("准备面试"))
        assertFalse(text.contains("手账"))
        assertFalse(text.contains("02 A"))
    }

    @Test
    fun `empty year has a short message without invented achievements`() {
        val text = annualShareText(empty, "铁道专注")

        assertTrue(text.contains("2026"))
        assertTrue(text.contains("第一趟"))
        assertFalse(text.contains("0 趟"))
        assertFalse(text.contains("连续"))
    }
}
