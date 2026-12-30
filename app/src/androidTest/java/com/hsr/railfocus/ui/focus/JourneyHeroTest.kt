package com.hsr.railfocus.ui.focus

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalSharedTransitionApi::class)
@RunWith(AndroidJUnit4::class)
class JourneyHeroTest {
    @get:Rule val compose = createComposeRule()

    private val start = Station(id = "泉州南", name = "泉州南")
    private val end = Station(id = "厦门北", name = "厦门北")
    private val route = DestinationOption(end, 13, 45.0, 1.0, pathStations = listOf(start, end))

    private fun showHero(reduceMotion: Boolean, depart: (String) -> Unit, complete: (String) -> Unit = {}) {
        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
                    val phase = remember { mutableStateOf(0) }
                    val selection = remember { mutableStateOf<Triple<FocusType, String, String>?>(null) }
                    SharedTransitionLayout(Modifier.fillMaxSize()) {
                        val shared = this
                        AnimatedContent(phase.value, modifier = Modifier.fillMaxSize(), transitionSpec = {
                            fadeIn(tween(400)) togetherWith fadeOut(tween(400))
                        }, label = "hero-real-surfaces") { step ->
                            val visible = this
                            when (step) {
                                0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                                    Button(
                                        onClick = { phase.value = 1 },
                                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                                            .journeyHeroBounds(shared, visible, "start-journey-button"),
                                    ) { Text("开启旅程") }
                                }
                                1 -> FocusTypeSelectionPopup(
                                    focusTypes = FocusType.DEFAULT_LIST,
                                    destination = route,
                                    sharedTransitionScope = shared,
                                    animatedVisibilityScope = visible,
                                    onFocusTypeSelected = { type, seat, carriage ->
                                        selection.value = Triple(type, seat, carriage)
                                        phase.value = 2
                                    },
                                    onDismiss = { phase.value = 0 },
                                )
                                2 -> selection.value?.let { (type, seat, carriage) ->
                                    TicketCheckInScreen(
                                        destination = route,
                                        focusType = type,
                                        seatNumber = seat,
                                        initialCarriageNumber = carriage,
                                        sharedTransitionScope = shared,
                                        animatedVisibilityScope = visible,
                                        onDepartStart = depart,
                                        onCheckInComplete = { complete(it); phase.value = 3 },
                                        onCancel = { phase.value = 0 },
                                    )
                                }
                                else -> Text("已发车")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun chooseTicket() {
        compose.onNodeWithText("开启旅程").performClick()
        compose.onNodeWithContentDescription("座位 03F 靠窗").performClick()
        compose.onNodeWithTag("boarding-seat-badge").assertIsDisplayed()
        compose.onNodeWithText("阅读").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        compose.onNodeWithTag("hero-ticket", useUnmergedTree = true).assertIsDisplayed()
    }

    private fun assertSameBounds(a: Rect, b: Rect) {
        assertEquals(a.left, b.left, 0.5f)
        assertEquals(a.top, b.top, 0.5f)
        assertEquals(a.right, b.right, 0.5f)
        assertEquals(a.bottom, b.bottom, 0.5f)
    }

    @Test fun punchKeepsTicketPaperAndIdentityUntilSingleDeparture() {
        var starts = 0
        var completions = 0
        showHero(false, { starts++ }, { completions++ })
        chooseTicket()
        val ticket = compose.onNodeWithTag("hero-ticket", useUnmergedTree = true)
        val before = ticket.fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("阅读", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("03F", substring = true, useUnmergedTree = true).assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        try {
            ticket.performTouchInput { click(center) }
            compose.mainClock.advanceTimeBy(100)
            assertSameBounds(before, ticket.fetchSemanticsNode().boundsInRoot)
            compose.onNodeWithText("03F", substring = true, useUnmergedTree = true).assertIsDisplayed()
            ticket.performTouchInput { click(center) }
            compose.mainClock.advanceTimeBy(100)
            assertSameBounds(before, ticket.fetchSemanticsNode().boundsInRoot)
        } finally { compose.mainClock.autoAdvance = true }
        compose.waitForIdle()
        compose.onNodeWithText("已发车").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, starts); assertEquals(1, completions) }
    }

    @Test fun reduceMotionAndBackAllowReselectionWithoutStartingJourney() {
        var starts = 0
        showHero(true, { starts++ })
        compose.onNodeWithText("开启旅程").performClick()
        compose.onNodeWithContentDescription("座位 03F 靠窗").performClick()
        Espresso.pressBack()
        compose.onNodeWithContentDescription("座位 03F 靠窗").assertIsDisplayed()
        compose.onNodeWithContentDescription("座位 03F 靠窗").performClick()
        compose.onNodeWithText("阅读").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        compose.onNodeWithTag("hero-ticket", useUnmergedTree = true).assertIsDisplayed()
        Espresso.pressBack()
        compose.onNodeWithText("开启旅程").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, starts) }
        chooseTicket()
    }
    @Test fun opaqueBackingMovesBeforeNewContentAppears() {
        val opened = mutableStateOf(false)
        var material = 0f
        var content = 0f
        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    SharedTransitionLayout(Modifier.fillMaxSize()) {
                        val shared = this
                        AnimatedContent(opened.value, modifier = Modifier.fillMaxSize(),
                            transitionSpec = { fadeIn(tween(110)) togetherWith fadeOut(tween(90)) },
                            label = "hero-stage-probe",
                        ) { visible ->
                            val progress = heroSurfaceProgress(this)
                            val alpha = heroContentOpacity(this)
                            if (visible) SideEffect { material = progress; content = alpha }
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                                Box(Modifier.fillMaxWidth().height(if (visible) 300.dp else 60.dp)
                                    .journeyHeroBounds(shared, this@AnimatedContent, "probe-real-material")
                                    .background(if (visible) Color.White else Color.Green))
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { opened.value = true }
            compose.mainClock.advanceTimeBy(160)
            compose.runOnIdle {
                assertTrue("material should already be moving", material > 0f && material < 1f)
                assertEquals("new content must wait for backing", 0f, content, 0.001f)
            }
            compose.mainClock.advanceTimeBy(150)
            compose.runOnIdle {
                assertTrue("new content emerges late", content > 0f && content < 1f)
            }
        } finally { compose.mainClock.autoAdvance = true }
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(1f, material, 0.001f)
            assertEquals(1f, content, 0.001f)
        }
    }

}
