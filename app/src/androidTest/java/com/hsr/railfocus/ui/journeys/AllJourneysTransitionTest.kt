package com.hsr.railfocus.ui.journeys

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.WeightedRouteSegment
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.geometry.LatLng

@RunWith(AndroidJUnit4::class)
class AllJourneysTransitionTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val emptyTitle get() = compose.onNodeWithText(context.getString(R.string.all_journeys_empty_title))
    private var state by mutableStateOf(AllJourneysUiState())
    private var reportFrame: (() -> Unit)? = null
    private var backClicks = 0

    private fun show(reduceMotion: Boolean = false) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
                    AllJourneysContent(state, onBack = { backClicks++ }) { onRendered ->
                        SideEffect { reportFrame = onRendered }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(32)
    }

    @Test
    fun loadingDefersMapAndAllowsBackUntilFirstFrame() {
        show()
        val back = compose.onNodeWithContentDescription(context.getString(R.string.selection_back))
        compose.onNodeWithText(context.getString(R.string.all_journeys_summary, 0, "0")).assertDoesNotExist()
        emptyTitle.assertDoesNotExist()
        back.performClick()
        compose.runOnIdle {
            assertEquals(1, backClicks)
            assertNull(reportFrame)
            state = state.copy(isLoading = false)
        }
        compose.mainClock.advanceTimeBy(64)
        emptyTitle.assertDoesNotExist()
        back.performClick()
        compose.runOnIdle {
            assertEquals(2, backClicks)
            checkNotNull(reportFrame).invoke()
        }
        compose.mainClock.advanceTimeBy(600)
        emptyTitle.assertIsDisplayed()
    }

    @Test
    fun reducedMotionShowsFootprintImmediatelyAfterFirstFrame() {
        val points = listOf(LatLng(31.2, 121.3), LatLng(30.3, 120.2))
        state = AllJourneysUiState(
            isLoading = false,
            journeyCount = 1,
            routes = listOf(WeightedRouteSegment(points, passCount = 1)),
        )
        show(reduceMotion = true)
        val footprint = compose.onNodeWithText(context.getString(R.string.all_journeys_footprint_title))
        footprint.assertDoesNotExist()
        compose.runOnIdle { checkNotNull(reportFrame).invoke() }
        compose.mainClock.advanceTimeBy(32)
        footprint.assertIsDisplayed()
        emptyTitle.assertDoesNotExist()
        val initialTop = footprint.fetchSemanticsNode().boundsInRoot.top
        compose.mainClock.advanceTimeBy(600)
        assertEquals(initialTop, footprint.fetchSemanticsNode().boundsInRoot.top, 4f)
    }

    @Test
    fun missingFrameTimesOutAfterMapMountsEvenWhenLoadingWasSlow() {
        show(reduceMotion = true)
        compose.mainClock.advanceTimeBy(3_000)
        compose.runOnIdle { state = state.copy(isLoading = false) }
        compose.mainClock.advanceTimeBy(2_400)
        emptyTitle.assertDoesNotExist()
        compose.mainClock.advanceTimeBy(200)
        emptyTitle.assertIsDisplayed()
    }
}
