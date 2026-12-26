package com.hsr.railfocus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.ui.journeys.AllJourneysUiState
import com.hsr.railfocus.ui.journeys.RailwayFootprintCard
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RailwayFootprintCardTest {
    @get:Rule
    val compose = createComposeRule()

    private fun showCard(reduceMotion: Boolean = false) {
        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        RailwayFootprintCard(
                            uiState = AllJourneysUiState(
                                isLoading = false, journeyCount = 8, totalDistanceKm = 1234.0,
                                totalFocusMinutes = 225, visitedStationCount = 12,
                                visitedProvinceCount = 2, visitedProvinces = listOf("浙江", "福建"),
                            ),
                            modifier = Modifier.align(Alignment.BottomCenter).testTag("footprint"),
                        )
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("查看足迹文牒").assertIsDisplayed()
        compose.onNodeWithText("已点亮 2 / 34 个省级行政区").assertIsDisplayed()
        compose.onNodeWithText("累计旅程").assertDoesNotExist()
        compose.mainClock.autoAdvance = false
    }

    // 直接测量浅色卡片到容器下边界的距离，避免只测到固定在底部的外层布局。
    private fun bottomGap(): Int {
        val pixels = compose.onNodeWithTag("footprint").captureToImage().toPixelMap()
        val y = (pixels.height - 1 downTo 0).first { pixels[pixels.width / 2, it].green > 0.65f }
        return pixels.height - y
    }

    @Test
    fun cardStartsCollapsedAndKeepsItsBottomEdgeFixedWhenToggled() {
        showCard()
        val gap = bottomGap()
        compose.onNodeWithContentDescription("查看足迹文牒").performClick()
        compose.mainClock.advanceTimeBy(96)
        assertEquals(gap, bottomGap())
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("累计旅程").assertIsDisplayed()
        assertEquals(gap, bottomGap())

        compose.onNodeWithContentDescription("收起文牒").performClick()
        compose.mainClock.advanceTimeBy(96)
        assertEquals(gap, bottomGap())
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("累计旅程").assertDoesNotExist()
        assertEquals(gap, bottomGap())
    }

    @Test
    fun reversingACollapseRestoresTheExpandedCard() {
        showCard()
        compose.onNodeWithContentDescription("查看足迹文牒").performClick()
        compose.mainClock.advanceTimeBy(700)
        val card = compose.onNodeWithTag("footprint")
        val expanded = card.fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("华夏铁路足迹 · 通关文牒").performClick()
        compose.mainClock.advanceTimeBy(96)
        assertTrue(card.fetchSemanticsNode().boundsInRoot.height < expanded.height)
        compose.onNodeWithContentDescription("查看足迹文牒").performClick()
        compose.mainClock.advanceTimeBy(600)
        assertEquals(expanded, card.fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithText("浙江").assertIsDisplayed()
    }

    @Test
    fun reducedMotionTogglesWithoutWaitingForTheAnimation() {
        showCard(reduceMotion = true)
        compose.onNodeWithContentDescription("查看足迹文牒").performClick()
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithText("累计旅程").assertIsDisplayed()
        compose.onNodeWithContentDescription("收起文牒").performClick()
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithText("累计旅程").assertDoesNotExist()
        compose.onNodeWithContentDescription("查看足迹文牒").assertIsDisplayed()
    }
}
