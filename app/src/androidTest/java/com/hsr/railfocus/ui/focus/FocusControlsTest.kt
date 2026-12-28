package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocusControlsTest {
    @get:Rule
    val compose = createComposeRule()

    private var stopRequests = 0
    private var alights = 0

    private fun showControls(canAlightNow: Boolean = false) {
        compose.setContent {
            RailFocusTheme {
                var paused by remember { mutableStateOf(false) }
                FocusJourneyControls(
                    isPaused = paused,
                    canAlightNow = canAlightNow,
                    onPauseToggle = { paused = !paused },
                    onRequestStop = { stopRequests++ },
                    onAlight = { alights++ },
                )
            }
        }
    }

    @Test
    fun onlyAnUninterruptedHoldRequestsStopOnce() {
        showControls()
        val stop = compose.onNodeWithText("长按结束")
        stop.performTouchInput { click() }
        stop.performTouchInput {
            down(center)
            cancel(delayMillis = viewConfiguration.longPressTimeoutMillis / 2)
        }
        compose.waitForIdle()
        assertEquals(0, stopRequests)

        stop.performTouchInput { longClick(durationMillis = viewConfiguration.longPressTimeoutMillis * 2) }
        compose.waitForIdle()
        assertEquals(1, stopRequests)
        assertEquals(0, alights)
    }

    @Test
    fun arrivingDuringAHoldCancelsStopAndRequiresAFreshTapToAlight() {
        var canAlight by mutableStateOf(false)
        compose.setContent {
            RailFocusTheme {
                FocusJourneyControls(
                    isPaused = false,
                    canAlightNow = canAlight,
                    onPauseToggle = {},
                    onRequestStop = { stopRequests++ },
                    onAlight = { alights++ },
                )
            }
        }
        val stop = compose.onNodeWithText("长按结束").fetchSemanticsNode().boundsInRoot
        compose.mainClock.autoAdvance = false
        var timeout = 0L
        compose.onRoot().performTouchInput {
            timeout = viewConfiguration.longPressTimeoutMillis
            down(stop.center)
        }
        compose.mainClock.advanceTimeBy(timeout / 3)
        compose.runOnIdle { canAlight = true }
        compose.mainClock.advanceTimeByFrame()
        val alight = compose.onNodeWithText("下车完成").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(timeout * 2)
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(0, stopRequests)
        assertEquals(0, alights)
        alight.performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(1, alights)
    }

    @Test
    fun stopDialogCentersItsActionsAndOnlyConfirmationEndsTheJourney() {
        var showDialog by mutableStateOf(true)
        var confirmed = false
        compose.setContent {
            RailFocusTheme {
                if (showDialog) {
                    FocusStopDialog(
                        isJustGo = false,
                        onDismiss = { showDialog = false },
                        onConfirm = { confirmed = true },
                    )
                }
            }
        }
        val title = compose.onNodeWithText("现在要提前下车吗？")
        val keep = compose.onNodeWithText("再坐一会儿")
        val stop = compose.onNodeWithText("还是下车")
        val left = keep.fetchSemanticsNode().boundsInRoot
        val right = stop.fetchSemanticsNode().boundsInRoot
        assertEquals(left.width, right.width, 1f)
        assertEquals(title.fetchSemanticsNode().boundsInRoot.center.x, (left.center.x + right.center.x) / 2f, 1f)

        keep.performClick()
        title.assertDoesNotExist()
        assertEquals(false, confirmed)
        compose.runOnIdle { showDialog = true }
        stop.performClick()
        assertEquals(true, confirmed)
    }

    @Test
    fun pauseAndResumeStayAvailableWithoutOpeningTheMenu() {
        showControls()
        compose.onNodeWithText("暂停").performClick()
        compose.onNodeWithText("继续").performClick()
        compose.onNodeWithText("暂停").assertIsDisplayed()
        assertEquals(0, stopRequests)
        assertEquals(0, alights)
    }

    @Test
    fun secondsHaveFullWidthDuringRolloverBesideControls() {
        compose.mainClock.autoAdvance = false
        val time = mutableStateOf(310)
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    FocusHud(
                        state = FocusSessionUiState(totalSeconds = 600, remainingSeconds = time.value),
                        modifier = Modifier.width(340.dp),
                    ) {
                        FocusJourneyControls(false, false, {}, {}, {})
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        val pause = compose.onNodeWithText("暂停").fetchSemanticsNode().boundsInRoot
        fun checkDigits() {
            val last = compose.onNodeWithText("9", useUnmergedTree = true)
            val digit = last.fetchSemanticsNode().boundsInRoot
            assertTrue(digit.right < pause.left)
            last.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                val layouts = mutableListOf<TextLayoutResult>()
                assertTrue(getLayout(layouts))
                val layout = layouts.single()
                assertFalse("秒数末位不能被裁切", layout.didOverflowWidth)
                assertTrue(digit.width >= layout.getBoundingBox(0).width - 1f)
            }
        }
        for (before in listOf(310, 300)) {
            compose.runOnIdle { time.value = before }
            compose.mainClock.advanceTimeBy(500)
            compose.runOnIdle { time.value = before - 1 }
            compose.mainClock.advanceTimeBy(64)
            checkDigits()
            compose.mainClock.advanceTimeBy(500)
            checkDigits()
            compose.onNodeWithText(formatMmSs(before - 1)).assertIsDisplayed()
        }
    }

    @Test
    fun pausingStandardHudKeepsItsHeightWithoutAnotherPausedBadge() {
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    var paused by remember { mutableStateOf(false) }
                    val state = FocusSessionUiState(
                        totalSeconds = 1200,
                        remainingSeconds = 700,
                        overallProgress = 500f / 1200f,
                        isPaused = paused,
                    )
                    FocusHud(state = state, modifier = Modifier.testTag("hud")) {
                        FocusJourneyControls(
                            isPaused = state.isPaused,
                            canAlightNow = state.canAlightAtStation,
                            onPauseToggle = { paused = !paused },
                            onRequestStop = {},
                            onAlight = {},
                        )
                    }
                }
            }
        }
        val hud = compose.onNodeWithTag("hud")
        val runningHeight = hud.fetchSemanticsNode().size.height
        compose.onNodeWithText("暂停").performClick()
        compose.onNodeWithText("继续").assertIsDisplayed()
        compose.onNodeWithText("已暂停").assertDoesNotExist()
        assertEquals(runningHeight, hud.fetchSemanticsNode().size.height)
    }

    @Test
    fun singleTapAlightsAtAJustGoStationWithoutRequestingCancellation() {
        showControls(canAlightNow = true)
        compose.onNodeWithText("长按结束").assertDoesNotExist()
        compose.onNodeWithText("下车完成").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(1, alights)
        assertEquals(0, stopRequests)
    }

    @Test
    fun topPillKeepsPanelAndOptionsIndependentOnNarrowScreens() {
        var panelChanges = 0
        var soundChanges = 0
        var pureModeRequests = 0
        val state = FocusSessionUiState(
            startStation = Station(displayName = "上海虹桥站"),
            endStation = Station(displayName = "杭州西站"),
        )
        compose.setContent {
            RailFocusTheme {
                val density = Density(LocalDensity.current.density, fontScale = 1.5f)
                CompositionLocalProvider(LocalDensity provides density) {
                    var expanded by remember { mutableStateOf(false) }
                    FocusTopStatusPill(
                        state = state,
                        panelTitle = "车厢同乘实况",
                        isPanelExpanded = expanded,
                        onTogglePanel = {
                            expanded = !expanded
                            panelChanges++
                        },
                        companionAvatarSeeds = listOf(1, 2, 3),
                        modifier = Modifier.widthIn(max = 288.dp),
                    ) {
                        FocusOptionsMenu(
                            ambientEnabled = false,
                            onToggleAmbient = { soundChanges++ },
                            onEnterPureMode = { pureModeRequests++ },
                        )
                    }
                }
            }
        }

        val route = "上海虹桥站 → 杭州西站"
        val panel = compose.onNodeWithText(route)
        val options = compose.onNodeWithContentDescription("专注选项")
        val sound = compose.onNodeWithText("车厢白噪音")
        val pure = compose.onNodeWithText("纯净模式")
        compose.onNodeWithText(route, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                val layouts = mutableListOf<TextLayoutResult>()
                assertTrue(getLayout(layouts))
                assertFalse("起终站名被截断", layouts.single().hasVisualOverflow)
            }
        options.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        assertEquals(panel.fetchSemanticsNode().size.height, options.fetchSemanticsNode().size.height)
        panel.assertHeightIsAtLeast(48.dp).performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(1, panelChanges)
        sound.assertDoesNotExist()
        pure.assertDoesNotExist()
        options.performTouchInput { click() }
        pure.assertIsDisplayed()
        sound.performClick()
        pure.assertDoesNotExist()
        assertEquals(1, soundChanges)
        assertEquals(0, pureModeRequests)

        options.performClick()
        pure.performClick()
        sound.assertDoesNotExist()
        assertEquals(1, soundChanges)
        assertEquals(1, pureModeRequests)
        assertEquals(1, panelChanges)
    }

    @Test
    fun optionsRemainAvailableWithoutAnExpandablePanel() {
        compose.setContent {
            RailFocusTheme {
                FocusTopStatusPill(
                    state = FocusSessionUiState(isPaused = true),
                    panelTitle = null,
                    isPanelExpanded = false,
                    onTogglePanel = { error("No panel available") },
                ) {
                    FocusOptionsMenu(ambientEnabled = true, onToggleAmbient = {}, onEnterPureMode = {})
                }
            }
        }
        compose.onNodeWithText("已暂停").assertHasNoClickAction()
        compose.onNodeWithContentDescription("专注选项").performTouchInput { click() }
        compose.onNodeWithText("车厢白噪音").assertIsDisplayed()
        compose.onNodeWithText("纯净模式").assertIsDisplayed()
    }
}
