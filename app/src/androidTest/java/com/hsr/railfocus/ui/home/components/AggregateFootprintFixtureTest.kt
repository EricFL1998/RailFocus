package com.hsr.railfocus.ui.home.components

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.data.local.RailDatabase
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.history.TrainTicketModel
import com.hsr.railfocus.ui.journeys.AllJourneysUiState
import com.hsr.railfocus.ui.journeys.buildOverview
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import java.io.File
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AggregateFootprintFixtureTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun realGraphFixtureShowsOnlyRealAggregateAndSingleMapEntry() {
        val (state, overview) = graphFixture()
        assertEquals(4, overview.journeyCount)
        assertTrue(overview.routes.isNotEmpty())
        assertEquals(state.dataStats.totalDistanceKm, overview.totalDistanceKm, 0.01)
        assertEquals(state.dataStats.totalFocusMinutes, overview.totalFocusMinutes)
        val stats = state.dataStats
        assertEquals(4, stats.focusDurationGroups.sumOf { it.count })
        assertEquals(stats.totalFocusMinutes, stats.focusDurationGroups.sumOf { it.minutes })
        assertEquals(4, stats.destinationTotals.values.sumOf { it.count })
        assertEquals(stats.totalFocusMinutes, stats.destinationTotals.values.sumOf { it.minutes })
        assertEquals(stats.totalDistanceKm, stats.destinationTotals.values.sumOf { it.km }, 0.01)
        val longest = requireNotNull(stats.longestJourney)
        val shortest = requireNotNull(stats.shortestJourney)
        assertEquals(stats.longestJourneyKm, longest.km, 0.01)
        assertEquals(stats.shortestJourneyKm, shortest.km, 0.01)

        var opened = 0
        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    DataContent(state, overview = overview, onAllJourneysClick = { opened++ })
                }
            }
        }
        val format = NumberFormat.getIntegerInstance(Locale.CHINA)
        compose.onNodeWithTag("data-total-mileage").assert(hasText(format.format(overview.totalDistanceKm.toLong())))
        compose.onNodeWithTag("data-total-focus").assert(hasText(format.format(overview.totalFocusMinutes)))
        compose.onNodeWithTag("data-completed-trips").assert(hasText("4"))
        capture("graph_summary_first")
        val geometry = compose.onNodeWithTag("aggregate-footprint-geometry", useUnmergedTree = true)
        compose.onNodeWithContentDescription(context.getString(R.string.data_all_journeys_entry)).performScrollTo()
        geometry.assertIsDisplayed()
        val bitmap = geometry.captureToImage().asAndroidBitmap()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        // In the actual light theme the route ink is green; a blank view cannot pass.
        assertTrue(pixels.any { android.graphics.Color.green(it) >
            android.graphics.Color.red(it) + 20 && android.graphics.Color.green(it) >
            android.graphics.Color.blue(it) + 10 })
        capture("graph_overview")
        compose.onAllNodesWithContentDescription(context.getString(R.string.data_all_journeys_entry)).assertCountEquals(1)
        compose.onNodeWithContentDescription(context.getString(R.string.data_all_journeys_entry)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, opened) }
        compose.onNodeWithText(context.getString(R.string.data_stat_max_dist)).performScrollTo().assertIsDisplayed()
        val bucket = stats.focusDurationGroups.first { it.count > 0 }
        compose.onNodeWithTag("duration-bucket-${bucket.range}").performScrollTo().performClick()
        compose.onNodeWithTag("selected-duration-minutes")
            .assert(hasText(context.getString(R.string.data_aggregate_focus_minutes, bucket.minutes)))
            .performScrollTo().assertIsDisplayed()
        capture("graph_duration_selected")
        compose.onNodeWithText(context.getString(R.string.data_top_destinations)).performScrollTo().assertIsDisplayed()
        val city = stats.topDestinations.first().first
        val cityTotal = stats.destinationTotals.getValue(city)
        compose.onNodeWithText(city).performScrollTo().performClick()
        compose.onNodeWithTag("selected-destination-total")
            .assert(hasText(context.getString(R.string.data_aggregate_destination, cityTotal.minutes, format.format(cityTotal.km.toInt()))))
            .performScrollTo().assertIsDisplayed()

        capture("graph_ranking")
        compose.onNodeWithTag("journey-extreme-0")
            .assert(hasText("${longest.origin} → ${longest.destination}")).performScrollTo().performClick()
        compose.onNodeWithTag("selected-extreme-minutes")
            .assert(hasText(context.getString(R.string.data_extreme_focus_minutes, longest.minutes)))
            .performScrollTo().assertIsDisplayed()
        capture("graph_longest_selected")
        compose.onNodeWithTag("journey-extreme-1")
            .assert(hasText("${shortest.origin} → ${shortest.destination}")).performScrollTo().performClick()
        compose.onNodeWithTag("selected-extreme-minutes")
            .assert(hasText(context.getString(R.string.data_extreme_focus_minutes, shortest.minutes)))
            .performScrollTo().assertIsDisplayed()
        capture("graph_shortest_selected")
        compose.onNodeWithText(context.getString(R.string.data_more_distance_comparisons)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.data_fact_equator)).performScrollTo().assertIsDisplayed()
        capture("graph_disclosure")
    }

    @Test fun emptyDoesNotDrawAnyRouteAndRetainsOriginalMapAccess() {
        var opened = 0
        compose.setContent {
            RailFocusTheme(darkTheme = true) {
                DataContent(HistoryUiState(isLoading = false),
                    overview = AllJourneysUiState(isLoading = false),
                    onAllJourneysClick = { opened++ })
            }
        }
        compose.onNodeWithTag("aggregate-footprint-geometry", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("data-total-mileage").assert(hasText("0"))
        compose.onNodeWithContentDescription(context.getString(R.string.data_all_journeys_entry)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, opened) }
        capture("empty_dark")
    }

    @Test fun mixedDurationRecordsAreDirectlyExplorableWithoutInventedValues() {
        val (state, overview) = graphFixture(mixedDurations = true)
        val stats = state.dataStats
        assertEquals(listOf(1, 1, 2), stats.focusDurationGroups.map { it.count })
        assertEquals(listOf(20, 45, 175), stats.focusDurationGroups.map { it.minutes })
        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                DataContent(state, overview = overview, onAllJourneysClick = {})
            }
        }
        compose.onNodeWithTag("duration-bucket-1").performScrollTo().performClick()
        compose.onNodeWithTag("selected-duration-minutes").assert(hasText("累计专注 45 分钟")).performScrollTo().assertIsDisplayed()
        capture("mixed_duration_selected")
        compose.onNodeWithTag("duration-bucket-2").performScrollTo().performClick()
        compose.onNodeWithTag("selected-duration-minutes").assert(hasText("累计专注 175 分钟")).performScrollTo().assertIsDisplayed()
        capture("mixed_duration_second")
        val city = stats.topDestinations.first().first
        compose.onNodeWithText(city).performScrollTo().performClick()
        compose.onNodeWithTag("selected-destination-total").assert(hasText("专注 145 分钟", substring = true)).performScrollTo().assertIsDisplayed()
        capture("mixed_city_selected")
    }

    private fun graphFixture(mixedDurations: Boolean = false): Pair<HistoryUiState, AllJourneysUiState> = runBlocking(Dispatchers.IO) {
        val db = RailDatabase.getInstance(context)
        val graph = RailGraph(db.stationDataAccess(), db.edgeDataAccess(), db.edgeGeometryDataAccess())
        // Synthetic completed trips on real bundled railway graph, no user history written.
        val pairs = listOf("南京南" to "杭州东", "南京南" to "杭州东",
            "南京南" to "杭州东", "杭州东" to "上海虹桥")
        val tickets = pairs.mapIndexed { index, (from, to) ->
            val path = requireNotNull(graph.findFastestPath(from, to)) { "$from → $to" }
            val date = LocalDate.now().withDayOfMonth(if (index < 3) 1 else 2)
            val time = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() +
                (index + 8L) * 3_600_000L
            val record = JourneyRecord(
                id = "data-fixture-$index", startStation = path.path.first(), endStation = path.path.last(),
                plannedDurationMin = path.totalDurationMin,
                actualDurationMin = if (mixedDurations) listOf(20, 45, 80, 95)[index] else path.totalDurationMin,
                path = path, createdAt = time, completedAt = time + path.totalDurationMin * 60_000L,
            )
            TrainTicketModel(record, date.toString(), "08:00", "09:00", "G100",
                seatInfo = "03F", seatClass = "二等座", focusMinutes = record.actualDurationMin,
                plannedMinutes = record.plannedDurationMin, stationCount = path.path.size,
                isCompleted = true, completionStatus = "已完成", focusState = "专注达成")
        }
        val state = HistoryUiState(isLoading = false, tickets = tickets, filteredTickets = tickets)
        state to buildOverview(tickets.map { it.record }, graph)
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureShots") != "true") return
        val folder = File(context.externalCacheDir, "footprint_shots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
