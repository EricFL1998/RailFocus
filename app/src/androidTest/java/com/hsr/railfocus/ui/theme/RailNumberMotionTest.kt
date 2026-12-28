package com.hsr.railfocus.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RailNumberMotionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun instantTapsReboundButCancellationDoesNotTriggerAPulse() {
        val source = MutableInteractionSource()
        lateinit var pressure: State<Float>
        compose.setContent { pressure = rememberRailPressure(source) }
        compose.mainClock.autoAdvance = false
        fun pressAndFinish(cancel: Boolean) {
            compose.runOnIdle {
                val down = PressInteraction.Press(Offset.Zero)
                source.tryEmit(down)
                source.tryEmit(if (cancel) PressInteraction.Cancel(down) else PressInteraction.Release(down))
            }
        }
        pressAndFinish(cancel = true)
        compose.mainClock.advanceTimeBy(64)
        assertEquals(0f, pressure.value, 0.001f)
        repeat(4) {
            pressAndFinish(cancel = false)
            compose.mainClock.advanceTimeBy(64)
            assertTrue("pressure = ${pressure.value}", pressure.value in 0.1f..1f)
        }
        compose.mainClock.advanceTimeBy(600)
        assertEquals(0f, pressure.value, 0.001f)
    }

    @Test
    fun valueAndTouchAnimateOnlyTheDrawingAndKeepParentClicks() {
        val count = mutableIntStateOf(9)
        val reduced = mutableStateOf(false)
        var clicks = 0
        compose.setContent {
            CompositionLocalProvider(LocalReduceMotion provides reduced.value) {
                Box(
                    Modifier.size(120.dp, 64.dp).background(Color.White).testTag("parent").clickable { clicks++ },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(80.dp, 40.dp).testTag("number")
                            .railNumberMotion(count.intValue, tapFeedback = true).background(Color.Black),
                    )
                }
            }
        }
        val number = compose.onNodeWithTag("number", useUnmergedTree = true)
        val frame = compose.onNodeWithTag("parent")
        fun drawnHeight(): Int {
            val pixels = frame.captureToImage().toPixelMap()
            return (0 until pixels.height).count { y -> pixels[pixels.width / 2, y].red < 0.5f }
        }
        number.assertHasNoClickAction()
        val bounds = number.fetchSemanticsNode().boundsInRoot
        val resting = drawnHeight()
        compose.mainClock.autoAdvance = false
        count.intValue++
        compose.mainClock.advanceTimeBy(80)
        assertTrue(drawnHeight() < resting)
        assertEquals(bounds, number.fetchSemanticsNode().boundsInRoot)
        compose.mainClock.advanceTimeBy(600)
        assertEquals(resting, drawnHeight())
        number.performTouchInput {
            down(center)
            moveTo(center + Offset(0f, height.toFloat()))
            cancel()
        }
        compose.mainClock.advanceTimeBy(64)
        assertEquals(0, clicks)
        assertEquals(resting, drawnHeight())
        number.performTouchInput { click() }
        compose.mainClock.advanceTimeBy(64)
        assertEquals(1, clicks)
        assertTrue(drawnHeight() < resting)
        reduced.value = true
        compose.mainClock.advanceTimeBy(32)
        count.intValue++
        number.performTouchInput { click() }
        compose.mainClock.advanceTimeBy(64)
        assertEquals(2, clicks)
        assertEquals(resting, drawnHeight())
    }
}
