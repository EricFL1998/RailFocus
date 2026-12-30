package com.hsr.railfocus.ui.home

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalSharedTransitionApi::class)
class HomeMenuTest {
    @get:Rule val compose = createComposeRule()
    private val actions = mutableListOf<String>()
    private var myOrigin = Rect.Zero

    private fun showMenu(reduced: Boolean) {
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduced) {
                    SharedTransitionLayout {
                        HomeMenuContent(
                            onStartJourney = { actions.add("start") },
                            onMyJourneysClick = {
                                myOrigin = it
                                actions.add("tickets")
                            },
                            onDataClick = { actions.add("data") },
                            sharedTransitionScope = this,
                            animatedVisibilityScope = null,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun pressRebalancesThePairAndCancellationRestoresItWithoutOpeningAPanel() {
        showMenu(reduced = false)
        val tickets = compose.onNodeWithText("我的")
        val data = compose.onNodeWithText("数据")
        val before = tickets.fetchSemanticsNode().size.width
        tickets.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(400)
        assertTrue(tickets.fetchSemanticsNode().size.width > before)
        assertTrue(data.fetchSemanticsNode().size.width < before)
        tickets.performTouchInput { cancel() }
        compose.waitForIdle()
        assertEquals(before, tickets.fetchSemanticsNode().size.width)
        compose.runOnIdle { assertTrue(actions.isEmpty()) }
        data.performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf("data"), actions) }
    }

    @Test
    fun myPanelUsesThePressedButtonsActualPositionAndWidth() {
        showMenu(reduced = false)
        val button = compose.onNodeWithText("我的")
        val before = button.fetchSemanticsNode().boundsInWindow
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(400)
        val pressed = button.fetchSemanticsNode().boundsInWindow
        button.performTouchInput { up() }
        compose.runOnIdle {
            assertTrue(myOrigin.width > before.width)
            assertTrue(myOrigin.contains(pressed.center))
            assertEquals(listOf("tickets"), actions)
        }
    }

    @Test
    fun reducedMotionKeepsActionBoundsStableAndAllActionsClickable() {
        showMenu(reduced = true)
        val tickets = compose.onNodeWithText("我的")
        val before = tickets.fetchSemanticsNode().boundsInRoot
        tickets.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(400)
        assertEquals(before, tickets.fetchSemanticsNode().boundsInRoot)
        tickets.performTouchInput { up() }
        compose.onNodeWithText("数据").performTouchInput { click() }
        compose.onNodeWithText("开始旅程").performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf("tickets", "data", "start"), actions) }
    }
}
