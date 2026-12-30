package com.hsr.railfocus.ui.theme

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RailPressTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun cancelledPressRestoresRadiusAndReducedMotionSkipsDeformation() {
        val source = MutableInteractionSource()
        val reduced = mutableStateOf(false)
        var radius = Dp.Unspecified
        compose.setContent {
            CompositionLocalProvider(LocalReduceMotion provides reduced.value) {
                val shape = railPressShape(source, 28.dp)
                SideEffect { radius = shape.radius }
            }
        }

        val press = PressInteraction.Press(Offset.Zero)
        compose.runOnIdle {
            assertEquals(28.dp, radius)
            source.tryEmit(press)
        }
        compose.runOnIdle {
            assertTrue(radius < 28.dp)
            source.tryEmit(PressInteraction.Cancel(press))
        }
        compose.runOnIdle {
            assertEquals(28.dp, radius)
            reduced.value = true
        }
        val next = PressInteraction.Press(Offset.Zero)
        compose.runOnIdle { source.tryEmit(next) }
        compose.runOnIdle {
            assertEquals(28.dp, radius)
            source.tryEmit(PressInteraction.Release(next))
        }
    }
}
