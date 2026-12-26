package com.hsr.railfocus.ui.annual

import com.hsr.railfocus.domain.model.AnnualSummary
import com.hsr.railfocus.domain.model.AnnualSummaryWindow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class AnnualSummaryViewModelTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun calendar(date: String) = AnnualCalendar(AnnualSummaryWindow.evaluate(LocalDate.parse(date)), zone)

    @Test
    fun `switches exactly at the local new year without waiting for the next minute`() = runTest {
        val initial = ZonedDateTime.of(2026, 12, 31, 23, 59, 56, 0, zone)
        val dates = annualCalendar { initial.plusNanos(testScheduler.currentTime * 1_000_000) }
            .take(2).toList()
        assertEquals(listOf(calendar("2026-12-31"), calendar("2027-01-01")), dates)
        assertEquals(4_000L, testScheduler.currentTime)
    }

    @Test
    fun `closed dates never start a repository read`() = runTest {
        val state = annualStates(flowOf(calendar("2026-12-20")), flowOf(0)) {
            error("closed window")
        }.first()
        assertEquals(AnnualSummaryUiState.Closed, state)
    }

    @Test
    fun `read failure can be retried and an open report closes on new year`() = runTest {
        val dates = MutableStateFlow(calendar("2026-12-31"))
        val retries = MutableStateFlow(0)
        val expected = AnnualSummary(2026, 1)
        val emissions = mutableListOf<AnnualSummaryUiState>()
        var reads = 0
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            annualStates(dates, retries) {
                if (++reads == 1) error("read failed")
                flowOf(expected)
            }.toList(emissions)
        }
        testScheduler.runCurrent()
        assertEquals(AnnualSummaryUiState.Failed, emissions.last())
        retries.value = 1
        testScheduler.runCurrent()
        assertEquals(AnnualSummaryUiState.Ready(expected), emissions.last())
        dates.value = calendar("2027-01-01")
        testScheduler.runCurrent()
        assertEquals(AnnualSummaryUiState.Closed, emissions.last())
        assertEquals(2, reads)
    }
}
