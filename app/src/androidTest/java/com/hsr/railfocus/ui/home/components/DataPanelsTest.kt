package com.hsr.railfocus.ui.home.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DataPanelsTest {
    @get:Rule
    val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val sample = DataStats(
        totalJourneys = 138, totalFocusMinutes = 6_840, totalDistanceKm = 22_359.0,
        uniqueCities = 26, longestJourneyKm = 1318.0, shortestJourneyKm = 36.0,
        equatorLoops = 0.56, chinaCrossings = 4.07, averageFocusMinutes = 49,
        monthlyHeatmap = emptyMap(),
        topDestinations = listOf("杭州" to 28, "上海" to 17, "南京" to 9),
    )

    @Test
    fun bothPanelsStartCollapsedAndToggleIndependently() {
        show(sample)
        val stats = compose.onNodeWithText(context.getString(R.string.data_stats_grid))
        val ranking = compose.onNodeWithText(context.getString(R.string.data_top_destinations))
        val shortest = compose.onNodeWithText(context.getString(R.string.data_stat_min_dist))
        val arrivals = compose.onNodeWithText(context.getString(R.string.data_arrival_count, 17))
        val labels = listOf(
            R.string.data_fact_avg_focus, R.string.data_stat_cities,
            R.string.data_stat_max_dist, R.string.data_stat_min_dist,
            R.string.data_fact_equator, R.string.data_fact_china,
        )
        shortest.assertDoesNotExist()
        arrivals.assertDoesNotExist()
        capture("collapsed")
        stats.performClick()
        labels.forEach { compose.onNodeWithText(context.getString(it)).assertExists() }
        ranking.performScrollTo().performClick()
        // These two actual values now live once in the mileage overview, not twice.
        compose.onNodeWithText(context.getString(R.string.data_stat_total_time)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.data_fact_completed)).assertDoesNotExist()
        compose.onNodeWithText("连续专注").assertDoesNotExist()
        for ((city, count) in sample.topDestinations) {
            compose.onNodeWithText(city).assertExists()
            compose.onNodeWithText(context.getString(R.string.data_arrival_count, count)).assertExists()
        }
        capture("light")
        stats.performClick()
        shortest.assertDoesNotExist()
        arrivals.assertIsDisplayed()
        ranking.performClick()
        arrivals.assertDoesNotExist()
        capture("collapsed")
        stats.performClick()
        shortest.assertExists()
        arrivals.assertDoesNotExist()
        ranking.performScrollTo().performClick()
        arrivals.performScrollTo().assertIsDisplayed()
    }

    @Test
    fun emptyRankingShowsHintInsteadOfDestinations() {
        show(DataStats(0, 0, 0.0, 0, 0.0, 0.0, 0.0, 0.0, 0, emptyMap(), emptyList()))
        val hint = compose.onNodeWithText(context.getString(R.string.data_top_destinations_empty))
        hint.assertDoesNotExist()
        val ranking = compose.onNodeWithText(context.getString(R.string.data_top_destinations))
        ranking.performScrollTo().performClick()
        hint.performScrollTo().assertIsDisplayed()
        capture("empty")
        ranking.performClick()
        hint.assertDoesNotExist()
    }

    @Test
    fun narrowDarkPanelsKeepLongNamesAndLargeValuesReadable() {
        val city = "克孜勒苏柯尔克孜自治州"
        val stats = sample.copy(
            totalJourneys = 24_691, totalFocusMinutes = 1_234_550, averageFocusMinutes = 50,
            totalDistanceKm = 4_317_625.0, equatorLoops = 107.74, chinaCrossings = 785.02,
            topDestinations = listOf(city to 12_345, "广州" to 4_102, "北京" to 813),
        )
        show(stats, 320.dp, dark = true)
        compose.onNodeWithText(context.getString(R.string.data_stats_grid)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.data_top_destinations)).performScrollTo().performClick()
        capture("dark")
        val minutes = compose.onAllNodesWithText(context.getString(R.string.data_unit_minutes), useUnmergedTree = true)
        minutes.assertCountEquals(1)
        minutes[0].assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.data_fact_avg_focus)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(city).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.data_arrival_count, 12_345)).assertIsDisplayed()
        val texts = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue(texts.isNotEmpty())
        compose.runOnIdle {
            for (node in texts) {
                val layouts = mutableListOf<TextLayoutResult>()
                assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                for (layout in layouts) {
                    // 普通 Text 的段落宽度可能是父容器的最大宽度，实际字形只占其中一部分。
                    val clipped = layout.didOverflowHeight || (0 until layout.lineCount).any { line ->
                        layout.isLineEllipsized(line) ||
                            layout.getLineRight(line) - layout.getLineLeft(line) > layout.size.width + 1f
                    }
                    assertFalse(layout.layoutInput.text.text, clipped)
                }
            }
        }
    }

    private fun show(stats: DataStats, width: Dp = 360.dp, dark: Boolean = false) {
        compose.setContent {
            RailFocusTheme(darkTheme = dark) {
                Box(
                    modifier = Modifier
                        .testTag("panels")
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                ) {
                    DataStatsPanels(stats, Modifier.width(width))
                }
            }
        }
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureShots") != "true") return
        val dir = File(context.externalCacheDir, "panel_shots").apply { mkdirs() }
        val image = compose.onNodeWithTag("panels").captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
