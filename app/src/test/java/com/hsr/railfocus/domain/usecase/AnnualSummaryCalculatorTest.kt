package com.hsr.railfocus.domain.usecase

import com.hsr.railfocus.data.repository.JournalRepository
import com.hsr.railfocus.data.repository.JourneyRepository
import com.hsr.railfocus.domain.model.AnnualDeparturePeriod
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class AnnualSummaryCalculatorTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val shanghai = Station(id = "sh", name = "上海虹桥", city = "上海", province = "上海")
    private val hangzhou = Station(id = "hz", name = "杭州东", city = "杭州", province = "浙江")
    private val nanjing = Station(id = "nj", name = "南京南", city = "南京", province = "江苏")

    private fun time(iso: String) = LocalDateTime.parse(iso).atZone(zone).toInstant().toEpochMilli()

    private fun trip(
        id: String,
        start: String,
        destination: Station = hangzhou,
        km: Double = 150.0,
        minutes: Int = 45,
    ): JourneyRecord {
        val departure = time(start)
        return JourneyRecord(
            id = id,
            startStation = shanghai,
            endStation = destination,
            plannedDurationMin = minutes,
            actualDurationMin = minutes,
            path = PathResult(listOf(shanghai, destination), minutes, km, emptyList()),
            createdAt = departure,
            completedAt = departure + minutes * 60_000L,
        )
    }

    private fun summary(vararg records: JourneyRecord) =
        GetAnnualSummaryUseCase.computeSummary(2024, 3, records.toList(), emptyList(), zone)

    @Test
    fun `arrival rather than departure sets year month and first journey in the requested time zone`() {
        val first = trip("first", "2023-12-31T23:15")
        val last = trip("last", "2024-12-31T23:15")
        val old = trip("old", "2024-02-29T17:00", nanjing, 300.0).copy(completedAt = null)
        val active = old.copy(id = "active", status = JourneyStatus.ACTIVE)
        val result = summary(last, old, first, active, old)

        assertEquals("1月1日", result.firstJourney?.dateLabel)
        assertEquals("杭州东", result.firstJourney?.endStationName)
        assertEquals("2月29日", result.longestJourney?.dateLabel)
        assertEquals("23:15 · 2023年12月31日", result.funFacts.latestDepartureLabel)
        assertEquals(2, result.totalJourneys)
        assertEquals(listOf(1, 1) + List(10) { 0 }, result.monthlyJourneys)
        assertEquals(listOf(150.0, 300.0) + List(10) { 0.0 }, result.monthlyDistancesKm)
        assertEquals(listOf(45, 45) + List(10) { 0 }, result.monthlyMinutes)
        assertEquals(1, result.peakMonth)

        val utc = GetAnnualSummaryUseCase.computeSummary(2024, 3, listOf(first, last), emptyList(), ZoneOffset.UTC)
        assertEquals(1, utc.totalJourneys)
        assertEquals("12月31日", utc.firstJourney?.dateLabel)
    }

    @Test
    fun `ties are stable and two journeys on leap day count as one active day`() {
        val records = listOf(
            trip("a", "2024-02-28T11:30").copy(focusType = "阅读", seatNumber = "1F"),
            trip("b", "2024-02-29T11:30", nanjing).copy(focusType = "学习", seatNumber = "3B"),
            trip("c", "2024-02-29T14:00", nanjing).copy(focusType = "学习", seatNumber = "03 B"),
            trip("d", "2024-03-01T11:30").copy(focusType = "阅读", seatNumber = "01F"),
        )
        val result = summary(*records.toTypedArray())

        assertEquals(result, summary(*records.reversed().toTypedArray()))
        assertEquals(3, result.activeDaysCount)
        assertEquals(2, result.funFacts.busiestDayTrips)
        assertEquals(90, result.funFacts.busiestDayMinutes)
        assertEquals("2月29日", result.funFacts.busiestDayLabel)
        assertEquals("杭州东", result.topDestinationStation)
        assertEquals("阅读", result.topFocusType)
        assertEquals("01 F", result.funFacts.favoriteSeat)
        assertEquals(result.firstJourney, result.longestJourney)
    }

    @Test
    fun `two weeks of morning trains keep the morning traveler title`() {
        val trips = (10..23).map { day -> trip("morning-$day", "2024-04-${day}T07:00") }
        val result = summary(*trips.toTypedArray())

        assertEquals(14, result.activeDaysCount)
        assertEquals("晨光旅人", result.travelerTitle)
    }

    @Test
    fun `stations with the same name in different cities remain distinct destinations`() {
        val linyi = Station(id = "蒙山", name = "蒙山", city = "临沂", province = "山东")
        val wuzhou = Station(id = "梧州蒙山", name = "蒙山", city = "梧州", province = "广西")
        val result = summary(
            trip("a", "2024-01-02T13:00", linyi),
            trip("b", "2024-03-03T13:00", wuzhou),
            trip("c", "2024-04-17T13:00", wuzhou),
        )
        assertEquals("蒙山", result.topDestinationStation)
        assertEquals("梧州", result.topDestinationCity)
        assertEquals(2, result.topDestinationCount)
    }

    @Test
    fun `departure buckets cover boundaries and the last night train can leave after midnight`() {
        val hours = listOf("03:59", "04:00", "04:59", "05:00", "08:59", "09:00", "17:59", "18:00", "21:59", "22:00")
        val records = hours.map { hour -> trip(hour, "2024-04-07T$hour") }
        val result = summary(*records.toTypedArray())

        assertEquals(listOf(2, 2, 2, 4), result.departureCounts)
        assertEquals(4, result.departureCounts[AnnualDeparturePeriod.NIGHT.ordinal])
        assertEquals(result.totalJourneys, result.departureCounts.sum())
        assertEquals("04:00 · 4月7日", result.funFacts.earliestDepartureLabel)
        assertEquals("03:59 · 4月7日", result.funFacts.latestDepartureLabel)
    }

    @Test
    fun `legacy seats are normalized and private scene names stay out of poster titles`() {
        val records = listOf("02A", " 02 a ", "3车2A号", "04 D", "not a seat", "00F", null)
            .mapIndexed { index, seat ->
                trip("j$index", "2024-04-07T14:00").copy(
                    focusType = "  私人\n计划  ",
                    seatNumber = seat,
                    delayMinutes = if (index == 0) 1 else 0,
                )
            }
        val result = summary(*records.toTypedArray())

        assertEquals("02 A", result.funFacts.favoriteSeat)
        assertEquals(3, result.funFacts.favoriteSeatCount)
        assertEquals(75, result.funFacts.windowSeatPercent)
        assertEquals(86, result.funFacts.onTimeRatePercent)
        assertEquals("私人 计划", result.topFocusType)
        assertEquals(7, result.topFocusTypeCount)
        assertFalse(result.travelerTitle.contains("私人"))
        assertFalse(result.travelerTagline.contains("私人"))
    }

    @Test
    fun `invalid distances and partial paths cannot corrupt the year`() {
        val trip = trip("a", "2024-04-08T11:00", nanjing)
        val result = summary(
            trip.copy(path = trip.path.copy(path = listOf(hangzhou), totalDistanceKm = Double.NaN)),
            trip.copy(id = "b", path = trip.path.copy(path = emptyList(), totalDistanceKm = -4.0)),
            trip.copy(id = "c", path = trip.path.copy(totalDistanceKm = Double.POSITIVE_INFINITY)),
        )
        assertEquals(0.0, result.totalDistanceKm, 0.0)
        assertEquals(0.0, result.monthlyDistancesKm.sum(), 0.0)
        assertEquals(listOf("上海市", "浙江省", "江苏省"), result.visitedProvinces)
        assertEquals(3, result.visitedCitiesCount)
        assertEquals(7, result.funFacts.totalStationsPassed)
        assertNull(result.funFacts.favoriteSeat)
    }

    @Test
    fun `flow and direct calculation agree when only journals were created in the year`() = runTest {
        val created = time("2024-01-01T00:00")
        val journal = JourneyJournal(
            id = "a", journeyId = "old", stationId = "sh", stationName = "上海虹桥",
            content = "", createdAt = created, updatedAt = created, audioPath = "note.m4a",
        )
        val journals = listOf(journal, journal, journal.copy(id = "b", createdAt = created - 1))
        val journeys = mockk<JourneyRepository>()
        val notes = mockk<JournalRepository>()
        every { journeys.getJourneyHistoryFlow() } returns flowOf(emptyList())
        every { notes.getAllFlow() } returns flowOf(journals)

        val result = GetAnnualSummaryUseCase(journeys, notes)(2024, 3, zone).first()
        assertEquals(GetAnnualSummaryUseCase.computeSummary(2024, 3, emptyList(), journals, zone), result)
        assertEquals(1, result.journalCount)
        assertEquals(1, result.voiceJournalCount)
        assertFalse(result.hasJourneys)
        assertNull(result.firstJourney)
        assertEquals(List(12) { 0 }, result.monthlyJourneys)
        assertEquals(List(12) { 0.0 }, result.monthlyDistancesKm)
        assertEquals(List(4) { 0 }, result.departureCounts)
    }
}
