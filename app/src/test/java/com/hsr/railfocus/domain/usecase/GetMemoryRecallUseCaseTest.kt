package com.hsr.railfocus.domain.usecase

import android.content.Context
import com.hsr.railfocus.R
import com.hsr.railfocus.data.repository.JournalRepository
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.domain.model.RecallType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.Calendar

class GetMemoryRecallUseCaseTest {

    private lateinit var journalRepository: JournalRepository
    private lateinit var context: Context
    private lateinit var useCase: GetMemoryRecallUseCase

    @Before
    fun setup() {
        journalRepository = mockk()
        context = mockk()
        every { context.getString(R.string.recall_msg_tomorrow) } returns "明天，是你曾在这里停留的日子。提前抵达，期待相逢。"
        every { context.getString(R.string.recall_msg_future, any()) } answers {
            "${secondArg<Array<Any>>().first()}天后，是你曾在这里停留的日子。提前抵达，期待相逢。"
        }
        every { context.getString(R.string.recall_msg_past, any()) } answers {
            "${secondArg<Array<Any>>().first()}天前，你曾在这里停留。错过的风景，期待未来重逢。"
        }
        useCase = GetMemoryRecallUseCase(context, journalRepository)
    }

    @Test
    fun testSameDayExact_matched() = runTest {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.SEPTEMBER, 22, 12, 0, 0)
        }
        val nowMillis = nowCal.timeInMillis

        // 1 年前的同一天（严格同月同日）
        val pastCal = Calendar.getInstance().apply {
            set(2025, Calendar.SEPTEMBER, 22, 10, 30, 0)
        }
        val pastJournal = JourneyJournal(
            id = "j1",
            journeyId = "old_journey",
            stationId = "南京南",
            stationName = "南京南",
            content = "去年的今天，我在南京南站专注。",
            createdAt = pastCal.timeInMillis,
            updatedAt = pastCal.timeInMillis
        )

        coEvery { journalRepository.getByStationId("南京南") } returns listOf(pastJournal)

        val result = useCase(stationId = "南京南", currentJourneyId = "current_journey", nowMillis = nowMillis).recall

        assertNotNull(result)
        assertEquals(RecallType.SAME_DAY_YEARS_AGO, result?.type)
        assertEquals(1, result?.yearsAgo)
    }

    @Test
    fun testUpcomingWithin3Days_matched() = runTest {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.SEPTEMBER, 22, 12, 0, 0)
        }
        val nowMillis = nowCal.timeInMillis

        // 1 年前的 9月24日（距离今天刚好还有 2 天）
        val pastCal = Calendar.getInstance().apply {
            set(2025, Calendar.SEPTEMBER, 24, 10, 0, 0)
        }
        val pastJournal = JourneyJournal(
            id = "j_future",
            journeyId = "old_journey_f",
            stationId = "北京南",
            stationName = "北京南",
            content = "去年的初秋，在北京南站准备出发。",
            createdAt = pastCal.timeInMillis,
            updatedAt = pastCal.timeInMillis
        )

        coEvery { journalRepository.getByStationId("北京南") } returns listOf(pastJournal)

        val result = useCase(stationId = "北京南", currentJourneyId = "current_journey", nowMillis = nowMillis).recall

        assertNotNull(result)
        assertEquals(RecallType.UPCOMING_DAYS, result?.type)
        assertEquals(2, result?.daysUntil)
        assertTrue(result?.message?.contains("2天后，是你曾在这里停留的日子") == true)
        assertTrue(result?.message?.contains("期待相逢") == true)
    }

    @Test
    fun testNotSameDay_fallbackToMissedAndFutureMessage() = runTest {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.SEPTEMBER, 22, 12, 0, 0)
        }
        val nowMillis = nowCal.timeInMillis

        // 60 天前（7月，不在未来3天内）
        val pastCal = Calendar.getInstance().apply {
            set(2026, Calendar.JULY, 24, 10, 0, 0)
        }
        val pastJournal = JourneyJournal(
            id = "j2",
            journeyId = "old_journey_2",
            stationId = "上海虹桥",
            stationName = "上海虹桥",
            content = "盛夏时节在此。",
            createdAt = pastCal.timeInMillis,
            updatedAt = pastCal.timeInMillis
        )

        coEvery { journalRepository.getByStationId("上海虹桥") } returns listOf(pastJournal)

        val result = useCase(stationId = "上海虹桥", currentJourneyId = "current_journey", nowMillis = nowMillis).recall

        assertNotNull(result)
        assertEquals(RecallType.REVISIT, result?.type)
        assertEquals(60, result?.daysAgo)
        assertTrue(result?.message?.contains("60天前，你曾在这里停留") == true)
        assertTrue(result?.message?.contains("期待未来重逢") == true)
    }

    @Test
    fun testTodayJournal_notTriggered() = runTest {
        val nowMillis = System.currentTimeMillis()
        val todayJournal = JourneyJournal(
            id = "j3",
            journeyId = "current_journey",
            stationId = "杭州东",
            stationName = "杭州东",
            content = "今天刚刚完成。",
            createdAt = nowMillis - 1000 * 60 * 10,
            updatedAt = nowMillis - 1000 * 60 * 10
        )

        coEvery { journalRepository.getByStationId("杭州东") } returns listOf(todayJournal)

        val result = useCase(stationId = "杭州东", currentJourneyId = "current_journey", nowMillis = nowMillis)

        assertNull(result.recall)
        assertTrue(result.previousJournals.isEmpty())
    }

    @Test
    fun earlierVisitsTodayAreReadableEvenWithoutARecallCard() = runTest {
        val now = System.currentTimeMillis()
        val current = JourneyJournal("now", "trip", "杭州东", "杭州东", "本趟", createdAt = now, updatedAt = now)
        val recent = current.copy(id = "recent", journeyId = "am", content = "等车", createdAt = now - 60_000)
        val first = current.copy(id = "first", journeyId = "early", content = "日出", createdAt = now - 3_600_000)
        coEvery { journalRepository.getByStationId("杭州东") } returns listOf(current, recent, first)

        val result = useCase("杭州东", "trip", now)
        assertNull(result.recall)
        assertEquals(listOf(recent, first), result.previousJournals)
        coVerify(exactly = 1) { journalRepository.getByStationId("杭州东") }
    }

    @Test
    fun anniversaryCardDoesNotMoveAnOlderPageAheadOfTheLastVisit() = runTest {
        val calendar = Calendar.getInstance().apply { set(2026, Calendar.JUNE, 2, 9, 0) }
        val now = calendar.timeInMillis
        calendar.add(Calendar.YEAR, -1)
        val first = JourneyJournal(
            "first", "last_year", "杭州东", "杭州东", "去年的今天",
            createdAt = calendar.timeInMillis, updatedAt = calendar.timeInMillis,
        )
        val recent = first.copy(id = "recent", journeyId = "morning", createdAt = now - 60_000)
        coEvery { journalRepository.getByStationId("杭州东") } returns listOf(recent, first)
        val result = useCase("杭州东", "trip", now)
        assertEquals(first, result.recall?.journal)
        assertEquals(listOf(recent, first), result.previousJournals)
    }
}

