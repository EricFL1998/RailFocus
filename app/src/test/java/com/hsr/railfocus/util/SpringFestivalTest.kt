package com.hsr.railfocus.util

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpringFestivalTest {
    @Test
    fun includesEveryDayFromNewYearsEveThroughLanternFestival() {
        // 紫金山天文台《日历资料》，包含大、小月除夕和跨至三月的元宵节。
        val lunarNewYears = listOf(
            "1954-02-03", "2023-01-22", "2024-02-10", "2025-01-29", "2026-02-17", "2027-02-06",
        )
        for (day in lunarNewYears) {
            val first = LocalDate.parse(day)
            val period = springFestivalDays(first.year)
            assertFalse(day, first.minusDays(2) in period)
            for (offset in -1L..14L) {
                val date = first.plusDays(offset)
                assertTrue(date.toString(), date in period)
            }
            assertFalse(day, first.plusDays(15) in period)
        }
    }

    @Test
    fun calculatesFutureSeasonsWithoutAnAnnualUpdate() {
        for (year in 2026..2200) {
            val period = springFestivalDays(year)
            assertTrue(period.start in LocalDate.of(year, 1, 19)..LocalDate.of(year, 2, 20))
            assertTrue(period.endInclusive == period.start.plusDays(15))
        }
    }

    @Test
    fun excludesOrdinaryDaysAndTheLeapFirstMonth() {
        assertFalse(LocalDate.of(2026, 1, 1) in springFestivalDays(2026))
        assertFalse(LocalDate.of(2026, 10, 1) in springFestivalDays(2026))
        assertFalse(LocalDate.of(2262, 2, 20) in springFestivalDays(2262))
    }
}
