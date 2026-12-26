package com.hsr.railfocus.ui.home.components

import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.ui.passport.CityStampCatalog
import com.hsr.railfocus.util.ProvinceFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * 当年首次作为旅程终点到达的省份。
 */
data class NewlyArrivedProvince(
    val fullName: String,
    val shortCode: String,
)

/**
 * 月度旅程热力图中单个日期格的聚合数据。
 *
 * @property intensityLevel 0..4，0 表示当日无行程，1..4 随当日旅行时长递增、颜色逐级加深。
 * @property newlyArrivedProvinces 当天标记的年内首次到达省份，按旅程完成时间排序。
 */
data class HeatmapDayData(
    val date: LocalDate,
    val journeyCount: Int,
    val totalMinutes: Int,
    val totalDistanceKm: Double,
    val intensityLevel: Int,
    val newlyArrivedProvinces: List<NewlyArrivedProvince>,
)

/**
 * 单个自然月的旅程热力图汇总数据。
 */
data class MonthlyHeatmapMonth(
    val yearMonth: YearMonth,
    val days: Map<LocalDate, HeatmapDayData>,
    val totalJourneys: Int,
    val totalMinutes: Int,
    val totalDistanceKm: Double,
    val newlyUnlockedCount: Int,
)

/**
 * 根据当日已完成行程次数与累计旅行时长计算热力等级（0..4）：
 * - 0：无行程
 * - 1：短途（< 30 分钟，含刚完成的极短随心漫游）
 * - 2：中短途（30 ~ 59 分钟）
 * - 3：中途（60 ~ 119 分钟）
 * - 4：长途（>= 120 分钟）
 */
internal fun heatmapIntensityLevel(journeyCount: Int, totalMinutes: Int): Int {
    if (journeyCount <= 0) return 0
    return when {
        totalMinutes >= 120 -> 4
        totalMinutes >= 60 -> 3
        totalMinutes >= 30 -> 2
        else -> 1
    }
}

/**
 * 将全部已完成旅程按自然月聚合为 GitHub 风格热力图数据。
 *
 * 每个自然年首次到达某省时，在旅程完成当天标记该省简称。
 * 只看终到站，始发站和途经站不计入。
 */
fun buildHeatmapByMonth(
    records: List<JourneyRecord>,
    zoneId: ZoneId = ZoneId.systemDefault(),
): Map<YearMonth, MonthlyHeatmapMonth> {
    if (records.isEmpty()) return emptyMap()

    val sortedRecords = records.sortedWith(
        compareBy<JourneyRecord> { it.completedAt ?: it.createdAt }
            .thenBy { it.createdAt }
            .thenBy { it.id },
    )

    val seenProvincesByYear = mutableMapOf<Int, MutableSet<String>>()

    class MutableDayAccumulator(val date: LocalDate) {
        var journeyCount: Int = 0
        var totalMinutes: Int = 0
        var totalDistanceKm: Double = 0.0
        val newlyArrivedProvinces: MutableList<NewlyArrivedProvince> = mutableListOf()
    }

    val dayAccumulators = linkedMapOf<LocalDate, MutableDayAccumulator>()

    for (record in sortedRecords) {
        val timestamp = record.completedAt ?: record.createdAt
        val date = Instant.ofEpochMilli(timestamp).atZone(zoneId).toLocalDate()
        val acc = dayAccumulators.getOrPut(date) { MutableDayAccumulator(date) }
        acc.journeyCount += 1
        acc.totalMinutes += record.actualDurationMin.coerceAtLeast(0)
        acc.totalDistanceKm += record.path.totalDistanceKm.coerceAtLeast(0.0)

        val seenThisYear = seenProvincesByYear.getOrPut(date.year) { mutableSetOf() }
        val formattedProvince = ProvinceFormatter.format(record.endStation.province, record.endStation.city)
        if (formattedProvince.isNotEmpty() && seenThisYear.add(formattedProvince)) {
            val shortCode = CityStampCatalog.provinceCode(formattedProvince)
            acc.newlyArrivedProvinces.add(
                NewlyArrivedProvince(
                    fullName = formattedProvince,
                    shortCode = shortCode,
                ),
            )
        }
    }

    val dayDataByMonth = linkedMapOf<YearMonth, MutableMap<LocalDate, HeatmapDayData>>()
    for (acc in dayAccumulators.values) {
        val ym = YearMonth.from(acc.date)
        val dayMap = dayDataByMonth.getOrPut(ym) { linkedMapOf() }
        dayMap[acc.date] = HeatmapDayData(
            date = acc.date,
            journeyCount = acc.journeyCount,
            totalMinutes = acc.totalMinutes,
            totalDistanceKm = acc.totalDistanceKm,
            intensityLevel = heatmapIntensityLevel(acc.journeyCount, acc.totalMinutes),
            newlyArrivedProvinces = acc.newlyArrivedProvinces.toList(),
        )
    }

    return dayDataByMonth.mapValues { (ym, days) ->
        MonthlyHeatmapMonth(
            yearMonth = ym,
            days = days,
            totalJourneys = days.values.sumOf { it.journeyCount },
            totalMinutes = days.values.sumOf { it.totalMinutes },
            totalDistanceKm = days.values.sumOf { it.totalDistanceKm },
            newlyUnlockedCount = days.values.sumOf { it.newlyArrivedProvinces.size },
        )
    }
}
