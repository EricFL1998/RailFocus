package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.home.HomeMenuContent
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalSharedTransitionApi::class)
class DataMotionTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var dismissals = 0
    private var mapOpens = 0

    private fun show(reduced: Boolean = false) {
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduced) {
                    var origin by remember { mutableStateOf<Rect?>(null) }
                    var openingMap by remember { mutableStateOf(false) }
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        SharedTransitionLayout {
                            HomeMenuContent(
                                onStartJourney = {},
                                onMyJourneysClick = {},
                                onDataClick = {
                                    assertFalse(it.isEmpty)
                                    origin = it
                                },
                                sharedTransitionScope = this,
                                animatedVisibilityScope = null,
                            )
                        }
                        origin?.let { source ->
                            DataPanelSheet(source, openingMap, onDismiss = {
                                dismissals++
                                origin = null
                            }) { button, expand ->
                                DataContent(
                                    uiState = HistoryUiState(isLoading = false),
                                    mapButtonModifier = button,
                                    onShowDay = expand,
                                    onAllJourneysClick = {
                                        mapOpens++
                                        openingMap = true
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun openData() = compose.onNodeWithText(context.getString(R.string.home_data)).performTouchInput { click() }
    private val mapEntry get() = compose.onNodeWithContentDescription(context.getString(R.string.data_all_journeys_entry))

    @Test
    fun selectingADayOnTheHalfSheetRevealsDetailsAndPreservesSelection() {
        show()
        openData()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)).assertExists()
        val label = context.getString(R.string.data_heatmap_day_empty, YearMonth.now().monthValue, 1)
        val day = compose.onNodeWithContentDescription(label)
        day.performClick()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse)).assertExists()
        day.assertIsSelected()
        compose.onNodeWithText(label).assertIsDisplayed()
        day.performClick()
        compose.onNodeWithText(label).assertDoesNotExist()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse)).performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(1, dismissals)
        assertEquals(0, mapOpens)
        openData()
        mapEntry.assertIsDisplayed()
    }

    @Test
    fun journeyMapOpensImmediatelyAndPanelLeavesAfterReveal() {
        show()
        openData()
        mapEntry.assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        mapEntry.performTouchInput { click() }
        compose.mainClock.advanceTimeBy(96)
        compose.runOnIdle {
            assertEquals(1, mapOpens)
            assertEquals(0, dismissals)
        }
        compose.mainClock.advanceTimeBy(480)
        mapEntry.assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, dismissals) }
    }

    @Test
    fun scrollingToTheEndKeepsRankingHeaderUsable() {
        show()
        openData()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .performSemanticsAction(SemanticsActions.Expand)
        compose.onNode(isDialog()).performTouchInput { swipeUp() }
        compose.waitForIdle()
        val empty = compose.onNodeWithText(context.getString(R.string.data_top_destinations_empty))
        val header = compose.onNodeWithText(context.getString(R.string.data_top_destinations))
        empty.assertIsDisplayed()
        header.performTouchInput { click() }
        empty.assertDoesNotExist()
        header.performTouchInput { click() }
        empty.assertExists()
        assertEquals(0, dismissals)
    }

    @Test
    fun reducedMotionSkipsMapReveal() {
        show(reduced = true)
        openData()
        mapEntry.assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        mapEntry.performClick()
        compose.mainClock.advanceTimeBy(64)
        mapEntry.assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, mapOpens)
            assertEquals(1, dismissals)
        }
    }
}
