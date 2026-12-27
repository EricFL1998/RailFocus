package com.hsr.railfocus.domain.usecase

import com.hsr.railfocus.domain.model.AnnualSummaryWindow
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class AnnualSummaryTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun `unlock window opens Dec 21 and closes Jan 1`() {
        val dec20 = AnnualSummaryWindow.evaluate(LocalDate.of(2026, 12, 20))
        assertFalse(dec20.isUnlocked)
        assertEquals(0, dec20.daysRemaining)

        val dec21 = AnnualSummaryWindow.evaluate(LocalDate.of(2026, 12, 21))
        assertTrue(dec21.isUnlocked)
        assertEquals(2026, dec21.targetYear)
        assertEquals(11, dec21.daysRemaining)

        val dec22 = AnnualSummaryWindow.evaluate(LocalDate.of(2026, 12, 22))
        assertTrue(dec22.isUnlocked)
        assertEquals(2026, dec22.targetYear)
        assertEquals(10, dec22.daysRemaining)

        val dec31 = AnnualSummaryWindow.evaluate(LocalDate.of(2026, 12, 31))
        assertTrue(dec31.isUnlocked)
        assertEquals(2026, dec31.targetYear)
        assertEquals(1, dec31.daysRemaining)

        // 1 月 1 日入口自动消失，并切换到新一年的统计周期
        val jan1 = AnnualSummaryWindow.evaluate(LocalDate.of(2027, 1, 1))
        assertFalse(jan1.isUnlocked)
        assertEquals(2027, jan1.targetYear)
        assertEquals(0, jan1.daysRemaining)
    }

    @Test
    fun `computeSummary strictly includes Jan 1 to Dec 31 of target year`() {
        val shanghai = Station(id = "sh", name = "上海虹桥", displayName = "上海虹桥站", province = "上海", city = "上海", lat = 31.19, lng = 121.32)
        val hangzhou = Station(id = "hz", name = "杭州东", displayName = "杭州东站", province = "浙江", city = "杭州", lat = 30.29, lng = 120.21)
        val nanjing = Station(id = "nj", name = "南京南", displayName = "南京南站", province = "江苏", city = "南京", lat = 31.97, lng = 118.80)

        fun epoch(y: Int, m: Int, d: Int, h: Int = 10, min: Int = 0): Long =
            LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()

        fun record(
            id: String,
            start: Station,
            end: Station,
            distKm: Double,
            durationMin: Int,
            ts: Long,
            status: JourneyStatus = JourneyStatus.COMPLETED,
            focusType: String? = "编程",
            seatNumber: String? = "02 A",
        ) = JourneyRecord(
            id = id,
            startStation = start,
            endStation = end,
            plannedDurationMin = durationMin,
            actualDurationMin = durationMin,
            path = PathResult(
                path = listOf(start, end),
                totalDurationMin = durationMin,
                totalDistanceKm = distKm,
                edges = emptyList(),
            ),
            createdAt = ts,
            completedAt = ts,
            status = status,
            focusType = focusType,
            seatNumber = seatNumber,
        )

        val journeys = listOf(
            // 上一年 12/31 —— 不应计入 2026
            record("prev", shanghai, hangzhou, 175.0, 45, epoch(2025, 12, 31, 23, 59)),
            // 2026/01/01 —— 应计入 2026
            record("j1", shanghai, hangzhou, 175.0, 50, epoch(2026, 1, 1, 8, 30), focusType = "学习"),
            record("j2", hangzhou, nanjing, 260.0, 75, epoch(2026, 1, 2, 14, 0), focusType = "编程"),
            // 2026/12/31 晚间 —— 应计入 2026（最晚到 12/31）
            record("j3", shanghai, nanjing, 295.0, 90, epoch(2026, 12, 31, 23, 30), focusType = "编程"),
            // 已取消旅程 —— 不应计入
            record("cancelled", shanghai, nanjing, 295.0, 20, epoch(2026, 6, 1), status = JourneyStatus.CANCELLED),
            // 次年 2027/01/01 —— 不应计入 2026
            record("next", shanghai, hangzhou, 175.0, 45, epoch(2027, 1, 1, 0, 1)),
        )

        val journals = listOf(
            JourneyJournal("jr1", "j1", "hz", "杭州东", "新年第一程", emptyList(), null, 0, epoch(2026, 1, 1), epoch(2026, 1, 1)),
            JourneyJournal("jr2", "j3", "nj", "南京南", "跨年收官", emptyList(), "/tmp/a.m4a", 20, epoch(2026, 12, 31), epoch(2026, 12, 31)),
            JourneyJournal("jr3", "next", "hz", "杭州东", "次年记录", emptyList(), null, 0, epoch(2027, 1, 1), epoch(2027, 1, 1)),
        )

        val summary = GetAnnualSummaryUseCase.computeSummary(
            year = 2026,
            daysRemaining = 10,
            allJourneys = journeys,
            allJournals = journals,
            zoneId = zone,
        )

        assertTrue(summary.hasJourneys)
        assertEquals(3, summary.totalJourneys)
        assertEquals(730.0, summary.totalDistanceKm, 0.01)
        assertEquals(215, summary.totalDurationMin)
        assertEquals(3, summary.activeDaysCount)
        assertEquals(3, summary.visitedCitiesCount)
        assertEquals(3, summary.visitedProvincesCount)
        assertEquals("南京南", summary.topDestinationStation)
        assertEquals(2, summary.topDestinationCount)
        assertEquals("南京南", summary.longestJourney?.endStationName)
        assertEquals(295.0, summary.longestJourney?.distanceKm ?: 0.0, 0.01)
        assertEquals("编程", summary.topFocusType)
        assertEquals(1, summary.peakMonth) // 1 月 125 分钟 > 12 月 90 分钟
        assertEquals(125, summary.peakMonthMinutes)
        assertEquals(2, summary.journalCount)
        assertEquals(1, summary.voiceJournalCount)
        // 趣味彩蛋数据校验
        assertEquals(6, summary.funFacts.totalStationsPassed)
        assertEquals("02 A", summary.funFacts.favoriteSeat)
        assertEquals("靠窗看风景派", summary.funFacts.seatPersonality)
        assertEquals(100, summary.funFacts.windowSeatPercent)
        assertEquals(100, summary.funFacts.onTimeRatePercent)
        assertEquals("12月31日", summary.funFacts.busiestDayLabel)
        assertEquals(90, summary.funFacts.busiestDayMinutes)
        assertTrue(summary.funFacts.earliestDepartureLabel?.startsWith("08:30") == true)
        assertTrue(summary.funFacts.latestDepartureLabel?.startsWith("23:30") == true)
        assertTrue(summary.funFacts.co2SavedKg > 0)
        assertTrue(summary.funFacts.equivalentCoffees > 0)
    }

    @Test
    fun `computeSummary handles empty year gracefully`() {
        val summary = GetAnnualSummaryUseCase.computeSummary(
            year = 2026,
            daysRemaining = 10,
            allJourneys = emptyList(),
            allJournals = emptyList(),
            zoneId = zone,
        )
        assertFalse(summary.hasJourneys)
        assertEquals(0, summary.totalJourneys)
        assertEquals(0, summary.activeDaysCount)
        assertEquals(0, summary.visitedProvincesCount)
        assertNull(summary.peakMonth)
        assertNull(summary.topDestinationStation)
        assertEquals(12, summary.monthlyMinutes.size)
    }
}
