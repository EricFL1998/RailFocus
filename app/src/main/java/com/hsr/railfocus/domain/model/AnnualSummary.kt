package com.hsr.railfocus.domain.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 年度总结解锁窗口状态：
 * - 每年 12 月 21 日 00:00 解锁，持续至 12 月 31 日 23:59（到达 1 月 1 日 00:00 入口自动消失）
 * - 统计周期严格为当年 1 月 1 日 00:00 至 12 月 31 日 23:59（跨入 1 月 1 日即自动开始记录新一年）
 */
data class AnnualSummaryAvailability(
    val isUnlocked: Boolean,
    val targetYear: Int,
    /** 距离 1 月 1 日 00:00 入口关闭还剩几天（12/31 为 1 天） */
    val daysRemaining: Int,
)

/**
 * 年度总结开放窗口判定工具：
 * - 12 月 21 日 ~ 12 月 31 日：解锁当年年度总结，实时统计当年 1 月 1 日至 12 月 31 日的全部已完成旅程
 * - 1 月 1 日 ~ 12 月 20 日：入口自动隐藏，并在后台静默累计新一年的旅程数据（1/1 ~ 12/31）
 */
object AnnualSummaryWindow {
    fun evaluate(today: LocalDate = LocalDate.now()): AnnualSummaryAvailability {
        return if (today.monthValue == 12 && today.dayOfMonth >= 21) {
            val closeDate = LocalDate.of(today.year + 1, 1, 1)
            val remaining = ChronoUnit.DAYS.between(today, closeDate).toInt().coerceAtLeast(1)
            AnnualSummaryAvailability(
                isUnlocked = true,
                targetYear = today.year,
                daysRemaining = remaining,
            )
        } else {
            AnnualSummaryAvailability(
                isUnlocked = false,
                targetYear = today.year,
                daysRemaining = 0,
            )
        }
    }
}

/** 发车时段按统计时区的本地时钟划分，顺序与 [AnnualSummary.departureCounts] 一致。 */
enum class AnnualDeparturePeriod(val label: String, val timeRange: String) {
    MORNING("清晨", "05:00–08:59"),
    DAYTIME("日间", "09:00–17:59"),
    EVENING("傍晚", "18:00–21:59"),
    NIGHT("深夜", "22:00–04:59");

    companion object {
        fun forHour(hour: Int): AnnualDeparturePeriod = when (hour) {
            in 5..8 -> MORNING
            in 9..17 -> DAYTIME
            in 18..21 -> EVENING
            else -> NIGHT
        }
    }
}

/** 代表旅程。日期为完成日期，和年度、月度统计口径一致。 */
data class AnnualHighlightJourney(
    val startStationName: String,
    val endStationName: String,
    val distanceKm: Double,
    val durationMin: Int,
    val dateLabel: String,
)

/**
 * 年度旅程见闻。距离和时间换算仅作类比，不能视作真实出行或减排记录。
 */
data class AnnualFunFacts(
    /** 累计途经停靠站次（含全部中途站） */
    val totalStationsPassed: Int = 0,
    /** 最常选择的座位号（如 "02 A"） */
    val favoriteSeat: String? = null,
    val favoriteSeatCount: Int = 0,
    /** 选座人格（如 "靠窗看风景派" / "自由过道派"） */
    val seatPersonality: String = "随缘入座",
    val seatPersonalityDetail: String = "今年还没有选座记录",
    /** 靠窗座（A/F）占比 0..100 */
    val windowSeatPercent: Int = 0,
    /** 今年最早发车记录（如 "06:18 · 3月12日"） */
    val earliestDepartureLabel: String? = null,
    val earliestRouteLabel: String? = null,
    /** 今年最晚发车记录（如 "23:42 · 11月5日"） */
    val latestDepartureLabel: String? = null,
    val latestRouteLabel: String? = null,
    /** 最拼的一天（日期 + 当日专注分钟 + 趟数） */
    val busiestDayLabel: String? = null,
    val busiestDayMinutes: Int = 0,
    val busiestDayTrips: Int = 0,
    /** 全年准点率（0..100） */
    val onTimeRatePercent: Int = 0,
    /** 按等距离高铁替代自驾估算的 CO₂ 差值 (kg) */
    val co2SavedKg: Int = 0,
    /** 等效种植成年树木数 */
    val equivalentTrees: Int = 0,
    /** 专注时长趣味换算（电影场次 / 咖啡杯数） */
    val equivalentMovies: Int = 0,
    val equivalentCoffees: Int = 0,
    /** 奔向月球进度百分比（384,400 km） */
    val moonProgressPercent: Double = 0.0,
    /** 周末 vs 工作日专注画像 */
    val weekRhythmLabel: String = "稳定巡航",
)

/**
 * 完整年度旅程总结数据模型
 */
data class AnnualSummary(
    val year: Int,
    val daysRemaining: Int,
    val totalJourneys: Int = 0,
    val totalDistanceKm: Double = 0.0,
    val totalDurationMin: Int = 0,
    val activeDaysCount: Int = 0,
    val longestStreakDays: Int = 0,
    val visitedCitiesCount: Int = 0,
    val visitedProvincesCount: Int = 0,
    val visitedProvinces: List<String> = emptyList(),
    val topDestinationStation: String? = null,
    val topDestinationCity: String? = null,
    val topDestinationCount: Int = 0,
    val longestJourney: AnnualHighlightJourney? = null,
    val topFocusType: String? = null,
    val topFocusTypeCount: Int = 0,
    val focusTypeBreakdown: List<Pair<String, Int>> = emptyList(),
    /** 1~12 月每月专注分钟数（固定长度 12） */
    val monthlyMinutes: List<Int> = List(12) { 0 },
    /** 专注时长最多的月份（1~12），无数据时为 null */
    val peakMonth: Int? = null,
    val peakMonthMinutes: Int = 0,
    val favoriteTimePeriodTitle: String = "等一班车",
    val favoriteTimePeriodDesc: String = "第一次出发，就有了自己的时刻表。",
    val journalCount: Int = 0,
    val voiceJournalCount: Int = 0,
    val travelerTitle: String = "初程旅人",
    val travelerTagline: String = "下一趟车，等你出发。",
    val funFacts: AnnualFunFacts = AnnualFunFacts(),
    val firstJourney: AnnualHighlightJourney? = null,
    /** 1~12 月完成的旅程数和里程，与 [monthlyMinutes] 一一对应。 */
    val monthlyJourneys: List<Int> = List(12) { 0 },
    val monthlyDistancesKm: List<Double> = List(12) { 0.0 },
    /** 清晨、日间、傍晚、深夜的发车次数，按 [AnnualDeparturePeriod] 声明顺序排列。 */
    val departureCounts: List<Int> = List(AnnualDeparturePeriod.entries.size) { 0 },
) {
    val hasJourneys: Boolean get() = totalJourneys > 0
}
