package com.hsr.railfocus.ui.home.components

import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class MonthlyHeatmapDataTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun station(id: String, city: String, province: String) = Station(
        id = id,
        name = id,
        displayName = "${id}站",
        province = province,
        city = city,
        lat = 30.0,
        lng = 120.0,
    )

    private fun journey(
        id: String,
        date: LocalDate,
        hour: Int = 10,
        durationMin: Int,
        distanceKm: Double,
        endProvince: String,
        endCity: String = endProvince,
    ): JourneyRecord {
        val origin = station("nanjing_south", "南京", "江苏")
        val dest = station("dest_$id", endCity, endProvince)
        val ts = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        return JourneyRecord(
            id = id,
            startStation = origin,
            endStation = dest,
            plannedDurationMin = durationMin,
            actualDurationMin = durationMin,
            path = PathResult(
                path = listOf(origin, dest),
                totalDurationMin = durationMin,
                totalDistanceKm = distanceKm,
                edges = emptyList(),
            ),
            createdAt = ts - durationMin * 60_000L,
            completedAt = ts,
            status = JourneyStatus.COMPLETED,
        )
    }

    @Test
    fun `旅行时长越长热力等级越深`() {
        assertEquals(0, heatmapIntensityLevel(0, 0))
        assertEquals(1, heatmapIntensityLevel(1, 0))
        assertEquals(1, heatmapIntensityLevel(1, 20))
        assertEquals(2, heatmapIntensityLevel(1, 45))
        assertEquals(3, heatmapIntensityLevel(1, 80))
        assertEquals(4, heatmapIntensityLevel(1, 150))
    }

    @Test
    fun `首次到达新省份标记简称且同年跨月重复到达不再标记`() {
        val novDay = LocalDate.of(2026, 11, 28)
        val decDay1 = LocalDate.of(2026, 12, 5)
        val decDay2 = LocalDate.of(2026, 12, 12)

        // 乱序输入，验证按旅程完成时间判定首次到达的日期
        val records = listOf(
            journey("r3", decDay2, durationMin = 130, distanceKm = 520.0, endProvince = "上海", endCity = "上海"),
            journey("r2", decDay1, durationMin = 50, distanceKm = 180.0, endProvince = "浙江", endCity = "宁波"),
            journey("r1", novDay, durationMin = 20, distanceKm = 80.0, endProvince = "浙江", endCity = "杭州"),
        )

        val byMonth = buildHeatmapByMonth(records, zone)

        val nov = byMonth.getValue(YearMonth.of(2026, 11))
        val novCell = nov.days.getValue(novDay)
        assertEquals(1, novCell.intensityLevel)
        assertEquals(listOf("浙"), novCell.newlyArrivedProvinces.map { it.shortCode })
        assertEquals(1, nov.newlyUnlockedCount)

        val dec = byMonth.getValue(YearMonth.of(2026, 12))
        val decCell1 = dec.days.getValue(decDay1)
        assertEquals(2, decCell1.intensityLevel)
        assertTrue(decCell1.newlyArrivedProvinces.isEmpty())

        val decCell2 = dec.days.getValue(decDay2)
        assertEquals(4, decCell2.intensityLevel)
        assertEquals(listOf("沪"), decCell2.newlyArrivedProvinces.map { it.shortCode })
        assertEquals(1, dec.newlyUnlockedCount)
    }

    @Test
    fun `跨年旅程按到达日归属且同一省份在新年可以再次标记`() {
        val yearEnd = LocalDate.of(2026, 12, 31)
        val newYear = yearEnd.plusDays(1)
        val records = listOf(
            journey("later", newYear.plusDays(1), durationMin = 30, distanceKm = 100.0, endProvince = "浙江"),
            journey("midnight", newYear, hour = 0, durationMin = 60, distanceKm = 200.0, endProvince = "浙江"),
            journey("earlier", yearEnd, durationMin = 45, distanceKm = 150.0, endProvince = "浙江"),
        )

        val byMonth = buildHeatmapByMonth(records, zone)
        val december = byMonth.getValue(YearMonth.from(yearEnd))
        val january = byMonth.getValue(YearMonth.from(newYear))

        val expected = listOf("浙")
        assertEquals(expected, december.days.getValue(yearEnd).newlyArrivedProvinces.map { it.shortCode })
        assertEquals(expected, january.days.getValue(newYear).newlyArrivedProvinces.map { it.shortCode })
        assertTrue(january.days.getValue(newYear.plusDays(1)).newlyArrivedProvinces.isEmpty())
        assertEquals(1, january.newlyUnlockedCount)
        assertEquals(2, january.totalJourneys)
    }

    @Test
    fun `只标记终到省份且途经不影响之后的首次到达`() {
        val day = LocalDate.of(2026, 3, 5)
        val first = journey("first", day, durationMin = 90, distanceKm = 350.0, endProvince = "浙江")
        val stops = listOf(first.startStation, station("wuhu", "芜湖", "安徽"), first.endStation)
        val records = listOf(
            first.copy(path = first.path.copy(path = stops)),
            journey("second", day.plusDays(1), durationMin = 40, distanceKm = 150.0, endProvince = "安徽"),
        )

        val month = buildHeatmapByMonth(records, zone).getValue(YearMonth.from(day))
        assertEquals(listOf("浙"), month.days.getValue(day).newlyArrivedProvinces.map { it.shortCode })
        assertEquals(listOf("皖"), month.days.getValue(day.plusDays(1)).newlyArrivedProvinces.map { it.shortCode })
        assertEquals(2, month.newlyUnlockedCount)
    }

    @Test
    fun `同日多趟旅程累加时长里程并保留多个新省份`() {
        val day = LocalDate.of(2026, 12, 20)
        val records = listOf(
            journey("a", day, hour = 9, durationMin = 25, distanceKm = 90.0, endProvince = "浙江", endCity = "杭州"),
            journey("b", day, hour = 15, durationMin = 45, distanceKm = 160.0, endProvince = "安徽", endCity = "合肥"),
        )

        val month = buildHeatmapByMonth(records, zone).getValue(YearMonth.of(2026, 12))
        val cell = month.days.getValue(day)

        assertEquals(2, cell.journeyCount)
        assertEquals(70, cell.totalMinutes)
        assertEquals(250.0, cell.totalDistanceKm, 0.01)
        assertEquals(3, cell.intensityLevel)
        assertEquals(listOf("浙", "皖"), cell.newlyArrivedProvinces.map { it.shortCode })
    }
}
