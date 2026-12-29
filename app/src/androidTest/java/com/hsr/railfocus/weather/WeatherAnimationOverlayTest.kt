package com.hsr.railfocus.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.ui.components.CompletionOverlay
import com.hsr.railfocus.ui.components.weather.LocalWeatherPaused
import com.hsr.railfocus.ui.components.weather.WeatherAnimationOverlay
import com.hsr.railfocus.ui.components.weather.WeatherPanel
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import com.hsr.railfocus.ui.timeselection.TimeSelectionUiState
import com.hsr.railfocus.ui.timeselection.components.JourneySelectionContent
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WeatherAnimationOverlayTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun fogIsContinuousAcrossTransparentDurationPickerEdge() {
        val showPicker = mutableStateOf(false)
        var panelHeightDp = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme(darkTheme = true) {
                CompositionLocalProvider(LocalReduceMotion provides false, LocalWeatherPaused provides true) {
                    Box(Modifier.size(320.dp, 640.dp).background(Color(0xFF0A3655)).testTag("selection")) {
                        WeatherAnimationOverlay(WeatherCondition.HEAVY_FOG, isNight = true)
                        if (showPicker.value) JourneySelectionContent(
                            uiState = TimeSelectionUiState(selectedDuration = 15),
                            searchQuery = "", searchResults = emptyList(),
                            onBack = {}, onStartFocus = {}, onShowStationSearch = {},
                            onSearchQueryChanged = {}, onStationSelected = {},
                            onDurationSelected = {}, onDestinationSelected = {},
                            showMap = false,
                            onBottomPanelHeightChanged = { panelHeightDp = it - 8 },
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1000)
        val selection = compose.onNodeWithTag("selection")
        val fog = selection.captureToImage().toPixelMap()
        compose.runOnUiThread { showPicker.value = true }
        compose.mainClock.advanceTimeBy(1000)
        val pixels = selection.captureToImage().toPixelMap()
        assertTrue(panelHeightDp > 0)
        val density = compose.density.density
        val edge = pixels.height - (panelHeightDp * density).roundToInt()
        // Compare the same frozen fog pixels, including the transparent padding above the label.
        val offset = (3 * density).roundToInt()
        for (y in edge - offset..edge + offset) {
            val delta = (0 until pixels.width step 4).map { x ->
                abs(pixels[x, y].red - fog[x, y].red)
            }.average()
            assertTrue("Picker changed the fog at y=$y by $delta", delta < 1.0 / 255)
        }
    }

    @Test
    fun completionRemovesWeatherOnFirstFrameEvenDuringCrossfade() {
        val completed = mutableStateOf(false)
        val condition = mutableStateOf(WeatherCondition.STORM_RAIN)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    Box {
                        WeatherAnimationOverlay(
                            condition.value,
                            modifier = Modifier.testTag("weather"),
                            visible = !completed.value,
                            boundedToMap = true,
                            isNight = false,
                        )
                        if (completed.value) {
                            CompletionOverlay(
                                startStation = "北京南", endStation = "天津",
                                city = "天津", duration = 30, focusType = null,
                                stationFact = null, onBackHome = {},
                            )
                        }
                    }
                }
            }
        }

        compose.runOnUiThread { condition.value = WeatherCondition.HEAVY_SNOW }
        compose.mainClock.advanceTimeBy(80)
        val weather = compose.onNodeWithTag("weather")
        weather.assertIsDisplayed()
        compose.runOnUiThread { completed.value = true }
        compose.mainClock.advanceTimeByFrame()
        weather.assertDoesNotExist()
        compose.mainClock.advanceTimeBy(600)
        weather.assertDoesNotExist()
        compose.runOnUiThread { completed.value = false }
        compose.mainClock.advanceTimeByFrame()
        weather.assertIsDisplayed()
    }

    @Test
    fun secondaryPanelShowsLightWeatherWithoutCoveringPrimaryActionOrBlockingTaps() {
        val condition = mutableStateOf(WeatherCondition.STORM_RAIN)
        var tapped = false
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    Column(Modifier.testTag("selection")) {
                        WeatherPanel(condition.value) {
                            Box(
                                Modifier.size(220.dp, 180.dp).background(Color.White)
                                    .testTag("panel")
                                    .clickable(interactionSource = null, indication = null) { tapped = true },
                            )
                        }
                        Box(Modifier.size(220.dp, 60.dp).background(Color.White))
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(300)
        val selection = compose.onNodeWithTag("selection")
        val pixels = selection.captureToImage().toPixelMap()
        assertTrue(pixels[pixels.width / 2, 1].red in 0.8f..0.99f)
        for (y in pixels.height * 3 / 4 + 1 until pixels.height step 2) {
            for (x in 0 until pixels.width step 2) assertTrue(pixels[x, y].red > 0.99f)
        }
        compose.onNodeWithTag("panel").performTouchInput { click() }
        compose.runOnIdle { assertTrue(tapped) }
        compose.runOnUiThread { condition.value = WeatherCondition.CLEAR }
        compose.mainClock.advanceTimeBy(800)
        val clear = selection.captureToImage().toPixelMap()
        val red = clear[clear.width / 2, 1].red
        assertTrue("晴天不应在面板绘制第二片天空，red=$red", red > 0.99f)
    }

    @Test
    fun everyWeatherRendersAndUnknownClearsTheMap() {
        val weather = mutableStateOf<WeatherCondition?>(null)
        val background = Color(0xFF808080)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    Box(Modifier.size(180.dp, 300.dp).background(background).testTag("map")) {
                        WeatherAnimationOverlay(weather.value, isNight = false)
                    }
                }
            }
        }
        for (condition in WeatherCondition.entries + null) {
            compose.runOnUiThread { weather.value = condition }
            compose.mainClock.advanceTimeBy(1000)
            val pixels = compose.onNodeWithTag("map").captureToImage().toPixelMap()
            val hasEffect = (0 until pixels.height step 4).any { y ->
                (0 until pixels.width step 4).any { x ->
                    val pixel = pixels[x, y]
                    abs(pixel.red - background.red) > 0.02f || abs(pixel.blue - background.blue) > 0.02f
                }
            }
            val expected = condition != null && condition != WeatherCondition.UNKNOWN
            assertTrue("天气图层显示状态异常 $condition", hasEffect == expected)
        }
    }

    @Test
    fun skyTintFadesToTheMapBeforeItsLowerEdge() {
        val condition = mutableStateOf(WeatherCondition.OVERCAST)
        val darkMap = Color(0xFF10292F)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val dark = condition.value == WeatherCondition.OVERCAST || condition.value == WeatherCondition.HEAVY_FOG
            RailFocusTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    Box(Modifier.size(220.dp, 480.dp).background(if (dark) darkMap else Color.White).testTag("map")) {
                        WeatherAnimationOverlay(condition.value, isNight = true)
                    }
                }
            }
        }

        for ((weather, edge) in listOf(
            WeatherCondition.OVERCAST to 0.68f,
            WeatherCondition.CLOUDY to 0.43f,
            WeatherCondition.CLEAR to 0.43f,
            WeatherCondition.HEAVY_FOG to 0.78f,
        )) {
            compose.runOnUiThread { condition.value = weather }
            compose.mainClock.advanceTimeBy(1000)
            val pixels = compose.onNodeWithTag("map").captureToImage().toPixelMap()
            val y = (pixels.height * edge).toInt()
            // 取边界上下的整行平均值，避免把单个像素的抖色当成接缝。
            fun rowRed(row: Int) = (0 until pixels.width step 4).map { x -> pixels[x, row].red }.average()
            val below = rowRed(y + 3)
            val jump = abs(rowRed(y - 3) - below)
            assertTrue("$weather: jump=$jump", jump < 1.5 / 255)
            assertTrue("$weather: missing sky tint", abs(rowRed(2) - below) > 0.03)
        }
    }

    @Test
    fun rainIsVisibleAndNeutralOnBothMapThemesAtNight() {
        val dark = mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme(darkTheme = dark.value) {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    val background = if (dark.value) Color.Black else Color.White
                    Box(Modifier.size(240.dp, 400.dp).background(background).testTag("map")) {
                        WeatherAnimationOverlay(WeatherCondition.LIGHT_RAIN, isNight = true)
                    }
                }
            }
        }

        for (nightTheme in listOf(false, true)) {
            compose.runOnUiThread { dark.value = nightTheme }
            compose.mainClock.advanceTimeBy(1000)
            val pixels = compose.onNodeWithTag("map").captureToImage().toPixelMap()
            // 只检查天幕渐变下方。灰阶测试底图可以单独检测雨丝是否引入蓝色。
            var visiblePixels = 0
            for (y in pixels.height / 2 until pixels.height) {
                for (x in 0 until pixels.width) {
                    val color = pixels[x, y]
                    val contrast = if (nightTheme) color.red else 1f - color.red
                    if (contrast > 0.10f) {
                        assertTrue(abs(color.red - color.blue) < 0.02f)
                        assertTrue(abs(color.green - color.blue) < 0.02f)
                        visiblePixels++
                    }
                }
            }
            assertTrue("应能看清细雨，dark=$nightTheme", visiblePixels > 0)
        }
    }

    @Test
    fun focusCardAreaAndReducedMotionStayClear() {
        val reduceMotion = mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduceMotion.value) {
                    Box(Modifier.size(240.dp, 400.dp).background(Color.White).testTag("map")) {
                        WeatherAnimationOverlay(WeatherCondition.STORM_RAIN, isNight = false, boundedToMap = true)
                    }
                }
            }
        }

        compose.mainClock.advanceTimeBy(256)
        val map = compose.onNodeWithTag("map")
        val active = map.captureToImage().toPixelMap()
        assertTrue(active[active.width / 2, 1].red < 0.95f)
        for (y in active.height * 3 / 4 until active.height step 3) {
            for (x in 0 until active.width step 3) {
                assertTrue(active[x, y].red > 0.99f)
            }
        }
        compose.runOnUiThread { reduceMotion.value = true }
        compose.mainClock.advanceTimeByFrame()
        val paused = map.captureToImage().toPixelMap()
        assertTrue(paused[paused.width / 2, 1].red > 0.99f)
    }
}
