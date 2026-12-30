package com.hsr.railfocus.ui.home.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.journal.PinnedPhotos
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import java.io.File
import java.time.YearMonth
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OutsideFocusDetailTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val month = YearMonth.now()
    private val date = month.atDay(1)
    private val anotherDate = month.atDay(2)
    private val first = HeatmapDayData(date, 3, 95, 428.0, 3, listOf(NewlyArrivedProvince("浙江省", "浙")))
    private val second = HeatmapDayData(anotherDate, 1, 30, 111.0, 2, emptyList())
    private val stats = DataStats(
        4, 125, 539.0, 2, 317.0, 111.0, 0.01, 0.1, 31,
        mapOf(month to MonthlyHeatmapMonth(month, mapOf(date to first, anotherDate to second), 4, 125, 539.0, 1)),
        listOf("杭州" to 3, "上海" to 1),
    )

    private fun showData(dark: Boolean, reduced: Boolean = false) {
        compose.setContent {
            RailFocusTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalReduceMotion provides reduced) {
                    DataContent(uiState = HistoryUiState(isLoading = false, dataStats = stats))
                }
            }
        }
    }

    private fun dayLabel(day: HeatmapDayData) = context.getString(
        R.string.data_heatmap_day_summary, day.date.monthValue, day.date.dayOfMonth,
        day.journeyCount, day.totalMinutes, day.totalDistanceKm.toInt(),
    )

    // This fixture uses only the pre-existing public surface/semantics, so it can run
    // unchanged on both commits to capture identical populated days on real emulators.
    @Test
    fun samePopulatedDayFixtureForComparison() {
        showData(dark = false)
        capture("data_default")
        val day = compose.onNodeWithContentDescription(dayLabel(first))
        day.performScrollTo().performClick().assertIsSelected()
        capture("data_selected_day")
        val other = compose.onNodeWithContentDescription(dayLabel(second))
        other.performScrollTo().performClick().assertIsSelected()
        day.assertIsNotSelected()
        capture("data_other_day")
    }

    @Test
    fun selectedDayKeepsRealValuesAndReducedMotionSelectionSemantics() {
        showData(dark = true, reduced = true)
        compose.onNodeWithContentDescription(dayLabel(first)).performScrollTo().performClick()
        compose.onNodeWithTag("day-journey-detail").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("day-trips").assert(hasText("3"))
        compose.onNodeWithTag("day-minutes").assert(hasText("95"))
        compose.onNodeWithTag("day-distance").assert(hasText("428"))
        capture("data_day_dark")
        compose.onNodeWithContentDescription(dayLabel(second)).performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("day-trips").assert(hasText("1"))
        compose.onNodeWithTag("day-minutes").assert(hasText("30"))
        compose.onNodeWithTag("day-distance").assert(hasText("111"))
    }

    @Test
    fun pinnedPhotoStillOpensAndClosesWithTheSameSingleTap() {
        val uri = Uri.parse("android.resource://${context.packageName}/${R.drawable.mileage_express}")
        compose.setContent {
            RailFocusTheme {
                Box(Modifier.fillMaxSize().padding(24.dp)) { PinnedPhotos(listOf(uri)) }
            }
        }
        val description = context.getString(R.string.journal_photo_cd)
        val photo = compose.onNodeWithContentDescription(description)
        photo.assertHasClickAction().assertIsDisplayed()
        // Source is a bundled illustration: no real personal photo or file access.
        capture("journal_photo_rest")
        compose.mainClock.autoAdvance = false
        photo.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(180)
        capture("journal_photo_press")
        photo.performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.onNode(isDialog()).assertIsDisplayed()
        capture("journal_photo_preview")
        compose.onNodeWithContentDescription(context.getString(R.string.action_close)).performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        photo.assertIsDisplayed()
    }

    @Test
    fun datedHeatmapAndAggregateHeroKeepTheActualFixture() {
        showData(dark = false, reduced = true)
        compose.onNodeWithTag("data-total-mileage").assert(hasText("539"))
        compose.onNodeWithTag("data-total-focus").assert(hasText("125"))
        compose.onNodeWithTag("data-completed-trips").assert(hasText("4"))
        compose.onNodeWithTag("month-journey-summary").assertExists()
        compose.onNodeWithTag("month-trips").assert(hasText("4"))
        compose.onNodeWithTag("month-minutes").assert(hasText("125"))
        compose.onNodeWithTag("month-distance").assert(hasText("539"))
        // Every real date, including an empty day, is readable. Province is secondary,
        // and tapping a date still uses the actual original summary/selection.
        for (day in 1..month.lengthOfMonth()) {
            compose.onNodeWithTag("heatmap-day-${month.atDay(day)}", useUnmergedTree = true)
                .assert(hasAnyDescendant(hasText(day.toString())))
        }
        val firstNode = compose.onNodeWithTag("heatmap-day-${date}", useUnmergedTree = true)
        firstNode.assert(hasAnyDescendant(hasText("浙")))
        val empty = month.atDay(3)
        val emptyLabel = context.getString(R.string.data_heatmap_day_empty, empty.monthValue, empty.dayOfMonth)
        compose.onNodeWithContentDescription(emptyLabel).performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText(emptyLabel).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription(dayLabel(first)).performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("day-trips").assert(hasText("3"))
        compose.onNodeWithTag("day-minutes").assert(hasText("95"))
        compose.onNodeWithTag("day-distance").assert(hasText("428"))
        compose.onNodeWithTag("month-journey-summary").assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.data_recent_focus_empty)).assertDoesNotExist()
        val previous = compose.onNodeWithContentDescription(context.getString(R.string.data_heatmap_prev_month))
        previous.performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.data_recent_focus_empty)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("day-journey-detail").assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.data_heatmap_next_month))
            .performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.data_recent_focus_empty)).assertDoesNotExist()
    }


    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureShots") != "true") return
        val dir = File(context.externalCacheDir, "outside_focus_shots").apply { mkdirs() }
        // Allow a bundled resource to decode before taking the opt-in screenshot.
        if (name.startsWith("journal")) Thread.sleep(350)
        val node = if (name == "journal_photo_preview") compose.onNode(isDialog()) else compose.onRoot()
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
