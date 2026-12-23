package com.hsr.railfocus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.ui.passport.CityStampEmblem
import com.hsr.railfocus.ui.passport.StampEmblemType
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CityStampEmblemTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun allEmblemsRenderDistinctImprintsAtSmallSize() {
        // 用封面小章在 mdpi 下的大小，统一印色，避免仅凭颜色或文字就能通过去重检查。
        val side = 28
        val columns = 10
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Column(Modifier.testTag("sheet").background(Color.White)) {
                    StampEmblemType.entries.chunked(columns).forEach { row ->
                        Row {
                            row.forEach { CityStampEmblem(it, Color.Black, Modifier.size(side.dp)) }
                        }
                    }
                }
            }
        }

        val sheet = compose.onNodeWithTag("sheet").captureToImage().toPixelMap()
        val imprints = mutableSetOf<Set<Int>>()
        StampEmblemType.entries.forEachIndexed { index, emblem ->
            val left = index % columns * side
            val top = index / columns * side
            val ink = (0 until side * side).filterTo(mutableSetOf()) { pixel ->
                sheet[left + pixel % side, top + pixel / side].red < 0.5f
            }
            assertTrue("Empty imprint for $emblem", ink.isNotEmpty())
            assertTrue("Duplicate imprint for $emblem", imprints.add(ink))
        }
    }
}
