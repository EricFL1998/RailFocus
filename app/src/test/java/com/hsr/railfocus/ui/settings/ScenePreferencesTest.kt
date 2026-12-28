package com.hsr.railfocus.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class ScenePreferencesTest {
    @Test
    fun sceneIconsAndCheckmarksStayReadableOnCustomColors() {
        val colors = (0..255).map { Color(it, it, it) } +
            listOf(Color.Red, Color.Blue, Color.Green, Color.Yellow, Color(0xFFE65100), Color(0xFFAD1457))
        for (color in colors) {
            val background = color.luminance()
            val foreground = color.sceneForeground().luminance()
            val ratio = (maxOf(background, foreground) + 0.05f) / (minOf(background, foreground) + 0.05f)
            assertTrue("Insufficient contrast for $color ($ratio)", ratio >= 4.5f)
        }
    }
}
