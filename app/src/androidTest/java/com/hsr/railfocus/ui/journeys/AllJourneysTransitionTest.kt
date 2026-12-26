package com.hsr.railfocus.ui.journeys

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.WeightedRouteSegment
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.geometry.LatLng

@RunWith(AndroidJUnit4::class)
class AllJourneysTransitionTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val title get() = compose.onNodeWithText(context.getString(R.string.all_journeys_title))
    private val back get() = compose.onNodeWithContentDescription(context.getString(R.string.selection_back))
    private val emptyTitle get() = compose.onNodeWithText(context.getString(R.string.all_journeys_empty_title))
    private val footprint get() = compose.onNodeWithText(context.getString(R.string.all_journeys_footprint_title))
    private var state by mutableStateOf(AllJourneysUiState())
    private var visible by mutableStateOf(false)
    private var backClicks = 0
    private var mapTaps = 0

    private fun show(reduceMotion: Boolean = false) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().testTag("map").clickable { mapTaps++ })
                        AllJourneysOverlay(
                            uiState = state,
                            onBack = {
                                backClicks++
                                visible = false
                            },
                            visible = visible,
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(32)
    }

    @Test
    fun loadingLeavesTheMapInteractiveAndAllowsBackBeforeDataArrives() {
        visible = true
        show()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText(context.getString(R.string.all_journeys_summary, 0, "0")).assertDoesNotExist()
        emptyTitle.assertDoesNotExist()
        // 真实触摸屏幕中心，避免语义点击绕过意外覆盖地图的控件。
        compose.onNodeWithTag("map").performTouchInput { click(center) }
        back.performClick()
        compose.runOnIdle {
            assertEquals(1, mapTaps)
            assertEquals(1, backClicks)
            state = state.copy(isLoading = false)
        }
        compose.mainClock.advanceTimeBy(700)
        title.assertDoesNotExist()
        emptyTitle.assertDoesNotExist()
    }

    @Test
    fun reducedMotionShowsAndHidesControlsWithoutWaitingForAnimations() {
        show(reduceMotion = true)
        title.assertDoesNotExist()
        compose.runOnIdle { visible = true }
        compose.mainClock.advanceTimeBy(32)
        title.assertIsDisplayed()
        emptyTitle.assertDoesNotExist()
        compose.runOnIdle { state = state.copy(isLoading = false) }
        compose.mainClock.advanceTimeBy(32)
        emptyTitle.assertIsDisplayed()
        footprint.assertDoesNotExist()
        back.performClick()
        compose.mainClock.advanceTimeBy(64)
        title.assertDoesNotExist()
        emptyTitle.assertDoesNotExist()
    }

    @Test
    fun controlsEnterFromOppositeEdgesAndCanReverseMidTransition() {
        val points = listOf(LatLng(31.2, 121.3), LatLng(30.3, 120.2))
        state = AllJourneysUiState(
            isLoading = false,
            journeyCount = 1,
            routes = listOf(WeightedRouteSegment(points, passCount = 1)),
        )
        show()
        compose.runOnIdle { visible = true }
        compose.mainClock.advanceTimeBy(160)
        val enteringTitle = title.fetchSemanticsNode().boundsInRoot.top
        val enteringCard = footprint.fetchSemanticsNode().boundsInRoot.top
        compose.mainClock.advanceTimeBy(600)
        assertTrue(enteringTitle < title.fetchSemanticsNode().boundsInRoot.top)
        assertTrue(enteringCard > footprint.fetchSemanticsNode().boundsInRoot.top)
        back.performClick()
        compose.mainClock.advanceTimeBy(96)
        compose.runOnIdle { visible = true }
        compose.mainClock.advanceTimeBy(700)
        title.assertIsDisplayed()
        footprint.assertIsDisplayed()
        back.performClick()
        compose.mainClock.advanceTimeBy(700)
        compose.runOnIdle { assertEquals(2, backClicks) }
        footprint.assertDoesNotExist()
        title.assertDoesNotExist()
    }
}
