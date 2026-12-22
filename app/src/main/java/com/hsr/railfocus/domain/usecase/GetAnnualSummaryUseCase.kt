package com.hsr.railfocus.domain.usecase

import com.hsr.railfocus.data.repository.JournalRepository
import com.hsr.railfocus.data.repository.JourneyRepository
import com.hsr.railfocus.domain.model.AnnualFunFacts
import com.hsr.railfocus.domain.model.AnnualHighlightJourney
import com.hsr.railfocus.domain.model.AnnualSummary
import com.hsr.railfocus.domain.model.AnnualSummaryWindow
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.util.ProvinceFormatter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import javax.inject.Inject

/**
 * 聚合指定年份的完整年度专注旅程总结。
 */
class GetAnnualSummaryUseCase @Inject constructor(
    private val journeyRepository: JourneyRepository,
    private val journalRepository: JournalRepository,
) {
    operator fun invoke(
        year: Int = AnnualSummaryWindow.evaluate().targetYear,
        daysRemaining: Int = AnnualSummaryWindow.evaluate().daysRemaining,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Flow<AnnualSummary> {
        return combine(
            journeyRepository.getJourneyHistoryFlow(),
            journalRepository.getAllFlow(),
        ) { allJourneys, allJournals ->
            computeSummary(
                year = year,
                daysRemaining = daysRemaining,
                allJourneys = allJourneys,
                allJournals = allJournals,
                zoneId = zoneId,
            )
        }
    }

    companion object {
        private val SHORT_DATE_FMT = DateTimeFormatter.ofPattern("M月d日")
        private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

        /** 纯函数统计逻辑，便于单元测试直接校验各种边界场景 */
        fun computeSummary(
            year: Int,
            daysRemaining: Int,
            allJourneys: List<JourneyRecord>,
            allJournals: List<JourneyJournal>,
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): AnnualSummary {
            val completedInYear = allJourneys.filter { record ->
                if (record.status != JourneyStatus.COMPLETED) return@filter false
                val ts = record.completedAt ?: record.createdAt
                Instant.ofEpochMilli(ts).atZone(zoneId).year == year
            }

            val journalsInYear = allJournals.filter { journal ->
                Instant.ofEpochMilli(journal.createdAt).atZone(zoneId).year == year
            }

            if (completedInYear.isEmpty()) {
                return AnnualSummary(
                    year = year,
                    daysRemaining = daysRemaining,
                    totalJourneys = 0,
                    totalDistanceKm = 0.0,
                    totalDurationMin = 0,
                    activeDaysCount = 0,
                    longestStreakDays = 0,
                    visitedCitiesCount = 0,
                    visitedProvincesCount = 0,
                    visitedProvinces = emptyList(),
                    topDestinationStation = null,
                    topDestinationCity = null,
                    topDestinationCount = 0,
                    longestJourney = null,
                    topFocusType = null,
                    topFocusTypeCount = 0,
                    focusTypeBreakdown = emptyList(),
                    monthlyMinutes = List(12) { 0 },
                    peakMonth = null,
                    peakMonthMinutes = 0,
                    favoriteTimePeriodTitle = "待发列车",
                    favoriteTimePeriodDesc = "开启第一段旅程，记录你的专属节奏",
                    journalCount = journalsInYear.size,
                    voiceJournalCount = journalsInYear.count { !it.audioPath.isNullOrBlank() },
                    travelerTitle = "初启新程旅人",
                    travelerTagline = "铁轨已铺就，下一段专注旅程正等待发车",
                )
            }

            val totalJourneys = completedInYear.size
            val totalDistanceKm = completedInYear.sumOf { it.path.totalDistanceKm }
            val totalDurationMin = completedInYear.sumOf { it.actualDurationMin.coerceAtLeast(1) }

            // 活跃日期与最长连续专注天数
            val activeDates = completedInYear
                .map { Instant.ofEpochMilli(it.completedAt ?: it.createdAt).atZone(zoneId).toLocalDate() }
                .distinct()
                .sorted()
            val longestStreak = computeLongestStreak(activeDates)

            // 途径与抵达的城市与省份
            val allStationsVisited = completedInYear.flatMap { record ->
                if (record.path.path.isNotEmpty()) record.path.path
                else listOf(record.startStation, record.endStation)
            }
            val visitedCities = allStationsVisited
                .map { it.city.ifBlank { it.name } }
                .filter { it.isNotBlank() }
                .distinct()
            val visitedProvinces = allStationsVisited
                .map { ProvinceFormatter.format(it.province, it.city) }
                .filter { it.isNotBlank() }
                .distinct()

            // 最常抵达的目的地
            val topDestEntry = completedInYear
                .groupBy { it.endStation.name }
                .maxByOrNull { (_, list) -> list.size }
            val topDestStation = topDestEntry?.key
            val topDestCity = topDestEntry?.value?.firstOrNull()?.endStation?.city?.ifBlank { topDestStation }
            val topDestCount = topDestEntry?.value?.size ?: 0

            // 最远单次旅程
            val longestRecord = completedInYear.maxWithOrNull(
                compareBy<JourneyRecord> { it.path.totalDistanceKm }.thenBy { it.actualDurationMin }
            )
            val longestHighlight = longestRecord?.let { rec ->
                val date = Instant.ofEpochMilli(rec.completedAt ?: rec.createdAt).atZone(zoneId).toLocalDate()
                AnnualHighlightJourney(
                    startStationName = rec.startStation.name,
                    endStationName = rec.endStation.name,
                    distanceKm = rec.path.totalDistanceKm,
                    durationMin = rec.actualDurationMin,
                    dateLabel = date.format(SHORT_DATE_FMT),
                )
            }

            // 专注场景分布
            val focusCounts = completedInYear
                .mapNotNull { it.focusType?.trim()?.takeIf { s -> s.isNotEmpty() } }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key to it.value }
            val topFocus = focusCounts.firstOrNull()

            // 12 个月专注分钟数
            val monthlyArray = IntArray(12)
            for (rec in completedInYear) {
                val monthIdx = Instant.ofEpochMilli(rec.completedAt ?: rec.createdAt).atZone(zoneId).monthValue - 1
                if (monthIdx in 0..11) {
                    monthlyArray[monthIdx] += rec.actualDurationMin.coerceAtLeast(1)
                }
            }
            val monthlyMinutes = monthlyArray.toList()
            val peakIdx = monthlyMinutes.indices.maxByOrNull { monthlyMinutes[it] }
            val peakMonth = peakIdx?.takeIf { monthlyMinutes[it] > 0 }?.plus(1)
            val peakMonthMinutes = peakIdx?.let { monthlyMinutes[it] } ?: 0

            // 最爱出发时段
            var morning = 0
            var daytime = 0
            var evening = 0
            var lateNight = 0
            for (rec in completedInYear) {
                val hour = Instant.ofEpochMilli(rec.createdAt).atZone(zoneId).hour
                when (hour) {
                    in 5..8 -> morning++
                    in 9..17 -> daytime++
                    in 18..21 -> evening++
                    else -> lateNight++
                }
            }
            val periodBuckets = listOf(
                Triple(morning, "清晨追光者", "偏爱在 05:00–08:59 伴着晨光出发"),
                Triple(daytime, "正午疾行客", "习惯在 09:00–17:59 高效推进目标"),
                Triple(evening, "落日漫游者", "常在 18:00–21:59 的余晖中沉心专注"),
                Triple(lateNight, "深夜专列客", "喜欢在 22:00–04:59 的静谧夜色里独行"),
            )
            val topPeriod = periodBuckets.maxByOrNull { it.first } ?: periodBuckets[1]

            // 年度旅人称号
            val (travelerTitle, travelerTagline) = resolveTravelerPersona(
                totalDistanceKm = totalDistanceKm,
                totalJourneys = totalJourneys,
                longestStreak = longestStreak,
                periodTitle = topPeriod.second,
                topFocusType = topFocus?.first,
            )

            // 趣味彩蛋数据聚合
            val funFacts = computeFunFacts(
                completedInYear = completedInYear,
                totalDistanceKm = totalDistanceKm,
                totalDurationMin = totalDurationMin,
                zoneId = zoneId,
            )

            return AnnualSummary(
                year = year,
                daysRemaining = daysRemaining,
                totalJourneys = totalJourneys,
                totalDistanceKm = totalDistanceKm,
                totalDurationMin = totalDurationMin,
                activeDaysCount = activeDates.size,
                longestStreakDays = longestStreak,
                visitedCitiesCount = visitedCities.size,
                visitedProvincesCount = visitedProvinces.size,
                visitedProvinces = visitedProvinces,
                topDestinationStation = topDestStation,
                topDestinationCity = topDestCity,
                topDestinationCount = topDestCount,
                longestJourney = longestHighlight,
                topFocusType = topFocus?.first,
                topFocusTypeCount = topFocus?.second ?: 0,
                focusTypeBreakdown = focusCounts.take(4),
                monthlyMinutes = monthlyMinutes,
                peakMonth = peakMonth,
                peakMonthMinutes = peakMonthMinutes,
                favoriteTimePeriodTitle = topPeriod.second,
                favoriteTimePeriodDesc = topPeriod.third,
                journalCount = journalsInYear.size,
                voiceJournalCount = journalsInYear.count { !it.audioPath.isNullOrBlank() },
                travelerTitle = travelerTitle,
                travelerTagline = travelerTagline,
                funFacts = funFacts,
            )
        }

        private fun computeFunFacts(
            completedInYear: List<JourneyRecord>,
            totalDistanceKm: Double,
            totalDurationMin: Int,
            zoneId: ZoneId,
        ): AnnualFunFacts {
            val totalStationsPassed = completedInYear.sumOf { rec ->
                rec.path.path.size.coerceAtLeast(2)
            }

            // 1. 选座人格（中国高铁 3+2 布局：A/F 靠窗，C/D 靠过道，B 中间）
            val validSeats = completedInYear
                .mapNotNull { it.seatNumber?.trim()?.uppercase()?.takeIf { s -> s.isNotEmpty() } }
            val topSeatEntry = validSeats.groupingBy { it }.eachCount().maxByOrNull { it.value }
            var windowCount = 0
            var aisleCount = 0
            var middleCount = 0
            for (seat in validSeats) {
                when (seat.lastOrNull()) {
                    'A', 'F' -> windowCount++
                    'C', 'D' -> aisleCount++
                    'B' -> middleCount++
                }
            }
            val seatTotal = (windowCount + aisleCount + middleCount).coerceAtLeast(1)
            val windowPercent = ((windowCount * 100f) / seatTotal).roundToInt()
            val (seatPersonality, seatPersonalityDetail) = when {
                validSeats.isEmpty() ->
                    "随缘入座家" to "不拘泥于座位号，上车就能进入心流"
                windowCount >= aisleCount && windowPercent >= 55 ->
                    "靠窗看风景派" to "${windowPercent}% 的车程选择了 A/F 靠窗位，边专注边看山河掠过"
                aisleCount > windowCount ->
                    "自由过道派" to "偏爱 C/D 靠过道座位，节奏舒展随时进退自如"
                middleCount > 0 && middleCount >= windowCount ->
                    "稳坐中军派" to "钟情 B 座稳居中位，雷打不动保持专注"
                else ->
                    "全车厢探索家" to "靠窗与过道随心情切换，每个位置都有好状态"
            }

            // 2. 最早发车（以凌晨 04:00 为一天起点，避免 00:15 深夜车被误算成“最早早班车”）
            val withZonedCreated = completedInYear.map { rec ->
                rec to Instant.ofEpochMilli(rec.createdAt).atZone(zoneId)
            }
            fun earlyOrderKey(hour: Int, minute: Int): Int {
                val mins = hour * 60 + minute
                return if (mins < 4 * 60) mins + 24 * 60 else mins
            }
            val earliestPair = withZonedCreated.minByOrNull { (_, zdt) -> earlyOrderKey(zdt.hour, zdt.minute) }
            val latestPair = withZonedCreated.maxByOrNull { (_, zdt) -> earlyOrderKey(zdt.hour, zdt.minute) }

            // 3. 年度最拼的一天
            val byDate = completedInYear.groupBy { rec ->
                Instant.ofEpochMilli(rec.completedAt ?: rec.createdAt).atZone(zoneId).toLocalDate()
            }
            val busiestEntry = byDate.maxByOrNull { (_, list) ->
                list.sumOf { it.actualDurationMin.coerceAtLeast(1) }
            }
            val busiestDayLabel = busiestEntry?.key?.format(SHORT_DATE_FMT)
            val busiestDayMinutes = busiestEntry?.value?.sumOf { it.actualDurationMin.coerceAtLeast(1) } ?: 0
            val busiestDayTrips = busiestEntry?.value?.size ?: 0

            // 4. 准点率 & 周末/工作日节奏
            val onTimeCount = completedInYear.count { it.delayMinutes <= 0 }
            val onTimeRate = ((onTimeCount * 100f) / completedInYear.size.coerceAtLeast(1)).roundToInt()

            val weekendCount = withZonedCreated.count { (_, zdt) ->
                zdt.dayOfWeek == DayOfWeek.SATURDAY || zdt.dayOfWeek == DayOfWeek.SUNDAY
            }
            val weekendRatio = weekendCount.toFloat() / completedInYear.size.coerceAtLeast(1)
            val weekRhythmLabel = when {
                weekendRatio >= 0.45f -> "周末充电达人"
                weekendRatio <= 0.18f -> "工作日冲锋手"
                else -> "全周稳定巡航"
            }

            // 5. 趣味尺度换算
            val co2SavedKg = (totalDistanceKm * 0.13).roundToInt().coerceAtLeast(if (totalDistanceKm > 0) 1 else 0)
            val equivalentTrees = (co2SavedKg / 18.0).roundToInt().coerceAtLeast(if (co2SavedKg > 0) 1 else 0)
            val equivalentMovies = (totalDurationMin / 120.0).roundToInt().coerceAtLeast(if (totalDurationMin >= 45) 1 else 0)
            val equivalentCoffees = (totalDurationMin / 25.0).roundToInt().coerceAtLeast(if (totalDurationMin > 0) 1 else 0)
            val moonProgressPercent = (totalDistanceKm / 384_400.0) * 100.0

            return AnnualFunFacts(
                totalStationsPassed = totalStationsPassed,
                favoriteSeat = topSeatEntry?.key,
                favoriteSeatCount = topSeatEntry?.value ?: 0,
                seatPersonality = seatPersonality,
                seatPersonalityDetail = seatPersonalityDetail,
                windowSeatPercent = windowPercent,
                earliestDepartureLabel = earliestPair?.second?.let { "${it.format(TIME_FMT)} · ${it.format(SHORT_DATE_FMT)}" },
                earliestRouteLabel = earliestPair?.first?.let { "${it.startStation.name} → ${it.endStation.name}" },
                latestDepartureLabel = latestPair?.second?.let { "${it.format(TIME_FMT)} · ${it.format(SHORT_DATE_FMT)}" },
                latestRouteLabel = latestPair?.first?.let { "${it.startStation.name} → ${it.endStation.name}" },
                busiestDayLabel = busiestDayLabel,
                busiestDayMinutes = busiestDayMinutes,
                busiestDayTrips = busiestDayTrips,
                onTimeRatePercent = onTimeRate,
                co2SavedKg = co2SavedKg,
                equivalentTrees = equivalentTrees,
                equivalentMovies = equivalentMovies,
                equivalentCoffees = equivalentCoffees,
                moonProgressPercent = moonProgressPercent,
                weekRhythmLabel = weekRhythmLabel,
            )
        }

        private fun computeLongestStreak(sortedUniqueDates: List<LocalDate>): Int {
            if (sortedUniqueDates.isEmpty()) return 0
            var best = 1
            var current = 1
            for (i in 1 until sortedUniqueDates.size) {
                val gap = ChronoUnit.DAYS.between(sortedUniqueDates[i - 1], sortedUniqueDates[i])
                if (gap == 1L) {
                    current++
                    if (current > best) best = current
                } else if (gap > 1L) {
                    current = 1
                }
            }
            return best
        }

        private fun resolveTravelerPersona(
            totalDistanceKm: Double,
            totalJourneys: Int,
            longestStreak: Int,
            periodTitle: String,
            topFocusType: String?,
        ): Pair<String, String> {
            return when {
                totalDistanceKm >= 10_000.0 ->
                    "万里铁道领航员" to "横跨山河万里，把专注跑成了令人敬佩的长途航线"
                longestStreak >= 14 ->
                    "准点自律常客" to "连续 $longestStreak 天从未晚点，稳定节奏就是你最强的引擎"
                periodTitle == "深夜专列客" && totalJourneys >= 5 ->
                    "星夜专列思考者" to "万籁俱寂之时，你的专注列车依然向着远方稳步疾驰"
                periodTitle == "清晨追光者" && totalJourneys >= 5 ->
                    "晨曦首班领跑者" to "当城市刚刚苏醒，你已搭乘首班高铁奔赴理想站点"
                !topFocusType.isNullOrBlank() && totalJourneys >= 5 ->
                    "${topFocusType}专列旅人" to "一路深耕「$topFocusType」，每一公里都在沉淀实实在在的成长"
                totalDistanceKm >= 1_500.0 ->
                    "跨城追风行者" to "穿越一座座城市灯火，让每段时光都有迹可循"
                else ->
                    "轻装启程旅人" to "每一次鸣笛发车，都是向理想目的地迈出的坚定一步"
            }
        }
    }
}
