package com.hsr.railfocus.domain.usecase

import com.hsr.railfocus.domain.model.AnnualDeparturePeriod
import com.hsr.railfocus.domain.model.AnnualFunFacts
import com.hsr.railfocus.domain.model.AnnualHighlightJourney
import com.hsr.railfocus.domain.model.AnnualSummary
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.util.ProvinceFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** 同一份年度数据使用相同的时区和半开区间。旅程按完成时间归档，手账按创建时间归档。 */
internal class AnnualSummaryCalculator(
    private val year: Int,
    private val daysRemaining: Int,
    private val zoneId: ZoneId,
) {
    private val start = LocalDate.of(year, 1, 1)
    private val yearMillis = start.atStartOfDay(zoneId).toInstant().toEpochMilli() until
        start.plusYears(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

    data class JournalCounts(val total: Int, val voice: Int) {
        fun applyTo(summary: AnnualSummary) = summary.copy(journalCount = total, voiceJournalCount = voice)
    }

    fun journals(records: List<JourneyJournal>): JournalCounts {
        val ids = mutableSetOf<String>()
        var count = 0
        var voice = 0
        for (entry in records) {
            if (entry.createdAt !in yearMillis || (entry.id.isNotBlank() && !ids.add(entry.id))) continue
            count++
            if (!entry.audioPath.isNullOrBlank()) voice++
        }
        return JournalCounts(count, voice)
    }

    fun journeys(records: List<JourneyRecord>): AnnualSummary {
        // 按抵达先后遍历，同票数、同里程且同用时、同日时长等并列情况优先取先出现的记录。
        val completed = records.filter { it.status == JourneyStatus.COMPLETED && it.arrival in yearMillis }
            .sortedWith(compareBy<JourneyRecord> { it.arrival }.thenBy { it.createdAt }.thenBy { it.id })
        if (completed.isEmpty()) return AnnualSummary(year, daysRemaining)

        val totals = JourneyTotals()
        val ids = mutableSetOf<String>()
        for (record in completed) {
            if (record.id.isNotBlank() && !ids.add(record.id)) continue
            totals.add(
                record = record,
                date = Instant.ofEpochMilli(record.arrival).atZone(zoneId).toLocalDate(),
                departure = LocalDateTime.ofInstant(Instant.ofEpochMilli(record.createdAt), zoneId),
            )
        }
        return totals.summary(year, daysRemaining)
    }
}

private val JourneyRecord.arrival: Long get() = completedAt ?: createdAt
// 山东临沂和广西梧州都有“蒙山”站。老路径缺少 ID 时才用省市和站名作为回退。
private val Station.stationKey: String get() = id.ifBlank { "$province/$city/$name" }

private val shortDate = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
private val departureTime = DateTimeFormatter.ofPattern("HH:mm · M月d日", Locale.CHINA)
private val crossYearDepartureTime = DateTimeFormatter.ofPattern("HH:mm · yyyy年M月d日", Locale.CHINA)
private val sceneWhitespace = Regex("[\\s\\p{Cc}\\p{Zl}\\p{Zp}]+")
private val seatPattern = Regex("(?:[0-9]+车)?([0-9]{1,2})\\s*([ABCDF])号?")

private fun normalizeSeat(raw: String): String? {
    val match = seatPattern.matchEntire(raw.trim().uppercase(Locale.ROOT)) ?: return null
    val row = match.groupValues[1].padStart(2, '0')
    return if (row == "00") null else "$row ${match.groupValues[2]}"
}

private fun MutableMap<String, Int>.increment(key: String) {
    this[key] = getOrDefault(key, 0) + 1
}

private class DayTotal(var trips: Int = 0, var minutes: Long = 0)

private class Destination(val station: Station, var visits: Int = 0)

private class Departure(val minute: Int, val label: String, val route: String)

private class JourneyTotals {
    private val days = linkedMapOf<LocalDate, DayTotal>()
    private val minutes = LongArray(12)
    private val journeys = IntArray(12)
    private val distances = DoubleArray(12)
    private val periods = IntArray(AnnualDeparturePeriod.entries.size)
    private val cities = mutableSetOf<String>()
    private val provinces = linkedSetOf<String>()
    private val destinations = linkedMapOf<String, Destination>()
    private val scenes = linkedMapOf<String, Int>()
    private val seats = linkedMapOf<String, Int>()
    private var first: AnnualHighlightJourney? = null
    private var longest: AnnualHighlightJourney? = null
    private var stationCount = 0
    private var onTime = 0
    private var weekends = 0
    private var earliest: Departure? = null
    private var latest: Departure? = null

    fun add(record: JourneyRecord, date: LocalDate, departure: LocalDateTime) {
        // 沿用完成旅程至少计 1 分钟的口径。导入路径中无效的距离不参与里程统计。
        val duration = record.actualDurationMin.coerceAtLeast(1)
        val distance = record.path.totalDistanceKm.takeIf { it.isFinite() && it > 0 } ?: 0.0
        val month = date.monthValue - 1
        journeys[month]++
        minutes[month] += duration.toLong()
        distances[month] += distance
        val day = days.getOrPut(date) { DayTotal() }
        day.trips++
        day.minutes += duration
        if (record.delayMinutes <= 0) onTime++

        val previous = longest
        if (previous == null || distance > previous.distanceKm ||
            (distance == previous.distanceKm && duration > previous.durationMin)
        ) {
            val highlight = AnnualHighlightJourney(
                startStationName = record.startStation.name,
                endStationName = record.endStation.name,
                distanceKm = distance,
                durationMin = duration,
                dateLabel = date.format(shortDate),
            )
            if (first == null) first = highlight
            longest = highlight
        }

        val scene = record.focusType?.replace(sceneWhitespace, " ")?.trim()
        if (!scene.isNullOrBlank()) scenes.increment(scene)
        record.seatNumber?.let(::normalizeSeat)?.let { seats.increment(it) }
        val destination = record.endStation
        if (destination.name.isNotBlank()) {
            destinations.getOrPut(destination.stationKey) { Destination(destination) }.visits++
        }

        // 旧路径可能只有部分中间站。补上缺失的起终站，保留真实的重复停靠。
        val stops = record.path.path
        if (stops.firstOrNull()?.stationKey != record.startStation.stationKey) visit(record.startStation)
        stops.forEach(::visit)
        if (stops.lastOrNull()?.stationKey != record.endStation.stationKey) visit(record.endStation)
        recordDeparture(record, departure, date.year)
    }

    private fun visit(station: Station) {
        stationCount++
        val city = station.city.trim().ifBlank { station.name.trim() }
        if (city.isNotEmpty()) cities.add(city)
        val province = ProvinceFormatter.format(station.province, station.city)
        if (province.isNotEmpty()) provinces.add(province)
    }

    private fun recordDeparture(record: JourneyRecord, departure: LocalDateTime, year: Int) {
        periods[AnnualDeparturePeriod.forHour(departure.hour).ordinal]++
        if (departure.dayOfWeek.value >= 6) weekends++
        // 以 04:00 为一天的起点，零点后的夜车算晚班车。
        val minute = departure.toLocalTime().minusHours(4).toSecondOfDay() / 60
        val isEarlier = minute < (earliest?.minute ?: Int.MAX_VALUE)
        val isLater = minute > (latest?.minute ?: Int.MIN_VALUE)
        if (!isEarlier && !isLater) return
        val entry = Departure(
            minute = minute,
            label = departure.format(if (departure.year == year) departureTime else crossYearDepartureTime),
            route = "${record.startStation.name} → ${record.endStation.name}",
        )
        if (isEarlier) earliest = entry
        if (isLater) latest = entry
    }

    fun summary(year: Int, daysRemaining: Int): AnnualSummary {
        val total = journeys.sum()
        val distance = distances.sum()
        val duration = minutes.sum().asMinutes()
        val peakIndex = minutes.indices.maxBy { minutes[it] }
        val topStation = destinations.values.maxByOrNull { it.visits }
        val topScenes = scenes.entries.sortedByDescending { it.value }.take(4).map { it.toPair() }
        val period = AnnualDeparturePeriod.entries.maxBy { periods[it.ordinal] }
        val streak = longestStreak()
        val (title, tagline) = travelerTitle(distance, streak, total, period, topScenes.firstOrNull()?.second ?: 0)
        return AnnualSummary(
            year = year,
            daysRemaining = daysRemaining,
            totalJourneys = total,
            totalDistanceKm = distance,
            totalDurationMin = duration,
            activeDaysCount = days.size,
            longestStreakDays = streak,
            visitedCitiesCount = cities.size,
            visitedProvincesCount = provinces.size,
            visitedProvinces = provinces.toList(),
            topDestinationStation = topStation?.station?.name,
            topDestinationCity = topStation?.station?.let { it.city.ifBlank { it.name } },
            topDestinationCount = topStation?.visits ?: 0,
            firstJourney = first,
            longestJourney = longest,
            topFocusType = topScenes.firstOrNull()?.first,
            topFocusTypeCount = topScenes.firstOrNull()?.second ?: 0,
            focusTypeBreakdown = topScenes,
            monthlyMinutes = minutes.map { it.asMinutes() },
            monthlyJourneys = journeys.toList(),
            monthlyDistancesKm = distances.toList(),
            peakMonth = peakIndex + 1,
            peakMonthMinutes = minutes[peakIndex].asMinutes(),
            departureCounts = periods.toList(),
            favoriteTimePeriodTitle = when (period) {
                AnnualDeparturePeriod.MORNING -> "清晨追光者"
                AnnualDeparturePeriod.DAYTIME -> "日间旅人"
                AnnualDeparturePeriod.EVENING -> "落日漫游者"
                AnnualDeparturePeriod.NIGHT -> "深夜专列客"
            },
            favoriteTimePeriodDesc = "有 ${periods[period.ordinal]} 趟车在 ${period.timeRange} 之间出发。",
            travelerTitle = title,
            travelerTagline = tagline,
            funFacts = funFacts(total, distance, duration),
        )
    }

    private fun longestStreak(): Int {
        var previous = 0
        var current = 0
        var best = 0
        for (date in days.keys) {
            current = if (date.dayOfYear == previous + 1) current + 1 else 1
            best = maxOf(best, current)
            previous = date.dayOfYear
        }
        return best
    }

    private fun funFacts(total: Int, distance: Double, duration: Int): AnnualFunFacts {
        val busiest = days.maxBy { it.value.minutes }
        val favorite = seats.maxByOrNull { it.value }
        val window = seats.entries.sumOf { (seat, count) -> if (seat.last() in "AF") count else 0 }
        val aisle = seats.entries.sumOf { (seat, count) -> if (seat.last() in "CD") count else 0 }
        val selected = seats.values.sum()
        val middle = selected - window - aisle
        val windowPercent = percent(window, selected)
        val (seatTitle, seatDetail) = when {
            seats.isEmpty() -> "随缘入座" to "今年还没有选座记录"
            windowPercent >= 55 -> "靠窗看风景派" to "选过的座位里，有 $windowPercent% 靠窗。"
            aisle > maxOf(window, middle) -> "自由过道派" to "有 $aisle 趟车，你坐在过道旁。"
            middle > maxOf(window, aisle) -> "稳坐中间派" to "有 $middle 趟车，你选了中间的 B 座。"
            else -> "换座旅行家" to "换个座位，看看另一侧的风景。"
        }
        val co2 = (distance * 0.13).roundToInt()
        return AnnualFunFacts(
            totalStationsPassed = stationCount,
            favoriteSeat = favorite?.key,
            favoriteSeatCount = favorite?.value ?: 0,
            seatPersonality = seatTitle,
            seatPersonalityDetail = seatDetail,
            windowSeatPercent = windowPercent,
            earliestDepartureLabel = earliest?.label,
            earliestRouteLabel = earliest?.route,
            latestDepartureLabel = latest?.label,
            latestRouteLabel = latest?.route,
            busiestDayLabel = busiest.key.format(shortDate),
            busiestDayMinutes = busiest.value.minutes.asMinutes(),
            busiestDayTrips = busiest.value.trips,
            onTimeRatePercent = percent(onTime, total),
            co2SavedKg = co2,
            equivalentTrees = (co2 / 18.0).roundToInt(),
            equivalentMovies = (duration / 120.0).roundToInt(),
            equivalentCoffees = (duration / 25.0).roundToInt(),
            moonProgressPercent = distance / 384_400.0 * 100.0,
            weekRhythmLabel = when {
                weekends >= total * 0.45 -> "周末常客"
                weekends <= total * 0.18 -> "工作日常客"
                else -> "全周旅人"
            },
        )
    }
}

private fun Long.asMinutes() = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

private fun percent(value: Int, total: Int): Int =
    if (total > 0) (value * 100.0 / total).roundToInt() else 0

// 称号会出现在公开分享的海报上，只用计数和时段，避免带出自定义场景或站名。
private fun travelerTitle(
    distance: Double,
    streak: Int,
    trips: Int,
    period: AnnualDeparturePeriod,
    topSceneCount: Int,
): Pair<String, String> = when {
    distance >= 10_000 -> "万里旅人" to "这一年，车窗外的风景换了又换。"
    streak >= 14 -> "每日常客" to "连续 $streak 天，你都为自己留了一段时间。"
    period == AnnualDeparturePeriod.NIGHT && trips >= 5 -> "星夜旅人" to "夜深了，车窗里还亮着一盏灯。"
    period == AnnualDeparturePeriod.MORNING && trips >= 5 -> "晨光旅人" to "迎着晨光，给一天一个安静的开头。"
    topSceneCount >= 5 -> "专列常客" to "一趟又一趟，留给同一件事。"
    distance >= 1_500 -> "追风旅人" to "沿着铁轨，把一段段时间连在一起。"
    else -> "轻装旅人" to "留一点时间给自己，哪怕只坐一站。"
}
