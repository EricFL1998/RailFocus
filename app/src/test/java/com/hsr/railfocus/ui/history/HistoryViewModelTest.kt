package com.hsr.railfocus.ui.history

import android.content.Context
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.usecase.GetJourneyHistoryUseCase
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var getJourneyHistoryUseCase: GetJourneyHistoryUseCase

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `empty history shows empty state`() = runTest {
        getJourneyHistoryUseCase = mockk()
        every { getJourneyHistoryUseCase.invoke() } returns flowOf(emptyList())

        val viewModel = HistoryViewModel(createContext(), getJourneyHistoryUseCase, mockk(relaxed = true), mockk(relaxed = true))
        val state = viewModel.uiState.first { !it.isLoading }
        assertFalse(state.isLoading)
        assertTrue(state.isEmpty)
        assertEquals(0, state.tickets.size)
    }

    @Test
    fun `completed journey produces one train ticket`() = runTest {
        val record = createCompletedJourney()
        getJourneyHistoryUseCase = mockk()
        every { getJourneyHistoryUseCase.invoke() } returns flowOf(listOf(record))

        val viewModel = HistoryViewModel(createContext(), getJourneyHistoryUseCase, mockk(relaxed = true), mockk(relaxed = true))
        val state = viewModel.uiState.first { !it.isLoading }
        assertFalse(state.isLoading)
        assertFalse(state.isEmpty)
        assertEquals(1, state.tickets.size)
        assertEquals(setOf("江苏省", "北京市"), state.litProvinces)
        assertEquals("北京", state.visitedCityStamps.single().city)

        val ticket = state.tickets.first()
        assertEquals(record, ticket.record)
        assertEquals(120, ticket.plannedMinutes)
        assertEquals(120, ticket.focusMinutes)
        assertEquals(2, ticket.stationCount)
        assertTrue(ticket.isCompleted)
        assertEquals("已完成", ticket.completionStatus)
        assertEquals("专注达成", ticket.focusState)
        assertTrue(ticket.trainNumber.startsWith("G"))
    }

    @Test
    fun `cancelled journeys show as unfinished tickets`() = runTest {
        val cancelled = createCompletedJourney().copy(
            status = JourneyStatus.CANCELLED
        )
        getJourneyHistoryUseCase = mockk()
        every { getJourneyHistoryUseCase.invoke() } returns flowOf(listOf(cancelled))

        val viewModel = HistoryViewModel(createContext(), getJourneyHistoryUseCase, mockk(relaxed = true), mockk(relaxed = true))
        val state = viewModel.uiState.first { !it.isLoading }
        assertFalse(state.isLoading)
        assertFalse(state.isEmpty)
        assertEquals(1, state.tickets.size)
        assertTrue(state.litProvinces.isEmpty())
        assertTrue(state.visitedCityStamps.isEmpty())
        assertEquals(0, state.dataStats.totalJourneys)
        assertTrue(state.dataStats.monthlyHeatmap.isEmpty())

        val ticket = state.tickets.first()
        assertFalse(ticket.isCompleted)
        assertEquals("已退票", ticket.completionStatus)
        assertEquals("专注未达成", ticket.focusState)
    }

    @Test
    fun `active journeys are filtered out`() = runTest {
        val active = createCompletedJourney().copy(
            completedAt = null,
            status = JourneyStatus.ACTIVE
        )
        getJourneyHistoryUseCase = mockk()
        every { getJourneyHistoryUseCase.invoke() } returns flowOf(listOf(active))

        val viewModel = HistoryViewModel(createContext(), getJourneyHistoryUseCase, mockk(relaxed = true), mockk(relaxed = true))
        val state = viewModel.uiState.first { !it.isLoading }
        assertFalse(state.isLoading)
        assertTrue(state.isEmpty)
        assertEquals(0, state.tickets.size)
    }

    @Test
    fun `history updates respect current filters while stamps include all completed trips`() = runTest {
        val flow = MutableStateFlow<List<JourneyRecord>>(emptyList())
        getJourneyHistoryUseCase = mockk()
        every { getJourneyHistoryUseCase.invoke() } returns flow.take(2)

        val viewModel = HistoryViewModel(createContext(), getJourneyHistoryUseCase, mockk(relaxed = true), mockk(relaxed = true))
        assertTrue(viewModel.uiState.first { !it.isLoading }.isEmpty)
        viewModel.setStatusFilter(JourneyStatus.COMPLETED)
        viewModel.setFocusTypeFilter("阅读")
        viewModel.setSortOrder(descending = false)

        val record = createCompletedJourney().copy(focusType = "阅读", createdAt = 0L, completedAt = 7_200_000L)
        val firstArrival = 3_600_000L
        flow.value = listOf(
            record,
            record.copy(id = "earlier", completedAt = firstArrival),
            record.copy(id = "other", focusType = "学习"),
            record.copy(id = "cancelled", status = JourneyStatus.CANCELLED),
        )
        val state = viewModel.uiState.first { it.tickets.isNotEmpty() || it.error != null }
        assertFalse(state.isEmpty)
        assertEquals(4, state.tickets.size)
        assertEquals(listOf("earlier", record.id), state.filteredTickets.map { it.record.id })
        assertEquals(3, state.visitedCityStamps.single().visitCount)
        assertEquals(firstArrival, state.visitedCityStamps.single().firstArrivalTimeMillis)
        val stats = state.dataStats
        assertEquals(3, stats.totalJourneys)
        assertEquals(360, stats.totalFocusMinutes)
        assertEquals(3000.0, stats.totalDistanceKm, 0.0)
        assertEquals(listOf("北京" to 3), stats.topDestinations)
        assertEquals(3, stats.monthlyHeatmap.values.sumOf { it.totalJourneys })
        viewModel.setStatusFilter(JourneyStatus.CANCELLED)
        viewModel.setSortOrder(descending = true)
        assertSame(stats, viewModel.uiState.value.dataStats)
    }

    private fun createContext(): Context {
        val context = mockk<Context>(relaxed = true)
        every { context.getString(any<Int>()) } returns "二等座"
        every { context.getString(any<Int>(), *anyVararg()) } returns "1车1A"
        every { context.getString(R.string.ticket_status_completed) } returns "已完成"
        every { context.getString(R.string.history_status_cancelled) } returns "已退票"
        every { context.getString(R.string.ticket_focus_achieved) } returns "专注达成"
        every { context.getString(R.string.ticket_focus_missed) } returns "专注未完成"
        every { context.getString(R.string.ticket_focus_unachieved) } returns "专注未达成"
        return context
    }

    private fun createCompletedJourney(): JourneyRecord {
        val start = Station.DEFAULT
        val end = Station.DEFAULT.copy(
            id = "北京南",
            name = "北京南",
            displayName = "北京南站",
            province = "北京",
            city = "北京",
        )
        return JourneyRecord(
            id = "test-id",
            startStation = start,
            endStation = end,
            plannedDurationMin = 120,
            actualDurationMin = 120,
            path = PathResult(
                path = listOf(start, end),
                totalDurationMin = 120,
                totalDistanceKm = 1000.0,
                edges = emptyList(),
            ),
            createdAt = System.currentTimeMillis(),
            completedAt = System.currentTimeMillis(),
        )
    }
}

