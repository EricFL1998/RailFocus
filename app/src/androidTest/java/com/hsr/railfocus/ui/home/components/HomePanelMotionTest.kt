package com.hsr.railfocus.ui.home.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.ui.components.weather.WeatherPanel
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class HomePanelMotionTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun darkMySheetWeatherReachesTheHandle() = checkSheetWeather(data = false)

    @Test
    fun darkDataSheetWeatherReachesTheHandle() = checkSheetWeather(data = true)

    @OptIn(ExperimentalMaterial3Api::class)
    private fun checkSheetWeather(data: Boolean) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme(darkTheme = true) {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    val body: @Composable () -> Unit = {
                        WeatherPanel(WeatherCondition.HEAVY_FOG, fillSheet = true) {
                            Box(Modifier.fillMaxSize().testTag("body"))
                        }
                    }
                    if (data) {
                        DataPanelSheet(Rect.Zero, openingMap = false, onDismiss = {}) { _, _ -> body() }
                    } else {
                        HomePanelSheet(rememberModalBottomSheetState(), onDismiss = {}, content = body)
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_600)
        fun checkHandle(action: SemanticsMatcher) {
            val handle = compose.onNode(action).captureToImage().toPixelMap()
            val body = compose.onNodeWithTag("body").captureToImage().toPixelMap()
            // 避开把手本身，比较把手下方留白和正文开头两侧的雾色。
            val top = handle[handle.width / 2, handle.height * 7 / 8].red
            val bottom = body[body.width / 2, 2].red
            assertTrue("天气没有覆盖到抽屉顶部 $top / $bottom", top > 0.08f)
            assertEquals(bottom, top, 0.025f)
        }
        val expand = SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)
        checkHandle(expand)
        compose.onNode(expand).performSemanticsAction(SemanticsActions.Expand)
        compose.mainClock.advanceTimeBy(1_200)
        checkHandle(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
    }

    @Test
    fun sceneButtonReboundsOnCancelAndStaysStillWithReducedMotion() {
        val reduced = mutableStateOf(false)
        var clicks = 0
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduced.value) {
                    FocusManagementButton(onClick = { clicks++ })
                }
            }
        }

        val card = compose.onNodeWithText(context.getString(R.string.settings_focus_management))
        val bounds = card.fetchSemanticsNode().boundsInRoot
        card.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(320)
        assertTrue(card.fetchSemanticsNode().boundsInRoot.width < bounds.width)
        card.performTouchInput { cancel() }
        compose.waitForIdle()
        assertEquals(bounds, card.fetchSemanticsNode().boundsInRoot)
        assertEquals(0, clicks)

        compose.runOnIdle { reduced.value = true }
        card.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(320)
        assertEquals(bounds, card.fetchSemanticsNode().boundsInRoot)
        card.performTouchInput { up() }
        compose.runOnIdle { assertEquals(1, clicks) }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun resizingSheetKeepsSelectedDayAndSwitchingMonthsClearsIt() {
        val month = YearMonth.now()
        val summary = context.getString(R.string.data_heatmap_day_empty, month.monthValue, 2)
        var dismissed = false
        compose.setContent {
            RailFocusTheme {
                DataPanelSheet(Rect.Zero, openingMap = false, onDismiss = { dismissed = true }) { button, expand ->
                    DataContent(HistoryUiState(isLoading = false), mapButtonModifier = button, onShowDay = expand)
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.data_title)).assertDoesNotExist()
        fun expand() {
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
                .performSemanticsAction(SemanticsActions.Expand)
        }
        expand()
        val day = compose.onNodeWithContentDescription(summary)
        val detail = compose.onNodeWithText(summary)
        day.performScrollTo().performTouchInput {
            down(center)
            cancel()
        }
        day.assertIsNotSelected()
        detail.assertDoesNotExist()
        day.performTouchInput { click() }
        day.assertIsSelected()
        detail.assertExists()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
            .performSemanticsAction(SemanticsActions.Collapse)
        expand()
        day.assertIsSelected()
        detail.assertExists()

        val previous = compose.onNodeWithContentDescription(context.getString(R.string.data_heatmap_prev_month))
        val next = compose.onNodeWithContentDescription(context.getString(R.string.data_heatmap_next_month))
        next.assertIsNotEnabled()
        previous.performClick()
        detail.assertDoesNotExist()
        val lastMonth = month.minusMonths(1)
        compose.onNodeWithText(
            context.getString(R.string.data_heatmap_month_label, lastMonth.year, lastMonth.monthValue),
        ).assertIsDisplayed()
        next.performClick()
        day.assertIsNotSelected()
        next.assertIsNotEnabled()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
            .performTouchInput { click() }
        compose.runOnIdle { assertTrue(dismissed) }
    }

    @Test
    fun returningBeforeMonthAnimationEndsDoesNotRestoreStaleSelection() {
        val month = YearMonth.now()
        val summary = context.getString(R.string.data_heatmap_day_empty, month.monthValue, 1)
        compose.setContent {
            RailFocusTheme {
                DataContent(HistoryUiState(isLoading = false))
            }
        }
        val day = compose.onNodeWithContentDescription(summary)
        day.performClick().assertIsSelected()
        val previous = compose.onNodeWithContentDescription(context.getString(R.string.data_heatmap_prev_month))
        val next = compose.onNodeWithContentDescription(context.getString(R.string.data_heatmap_next_month))
        compose.mainClock.autoAdvance = false
        previous.performClick()
        compose.mainClock.advanceTimeBy(48)
        next.performClick()
        compose.mainClock.autoAdvance = true
        day.assertIsNotSelected()
        next.assertIsNotEnabled()
        compose.onNodeWithText(summary).assertDoesNotExist()
    }
}
