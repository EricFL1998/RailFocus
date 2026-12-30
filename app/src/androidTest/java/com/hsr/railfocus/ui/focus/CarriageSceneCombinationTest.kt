package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.domain.model.WindowLandscape
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CarriageSceneCombinationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun springFestivalWeatherSwitchesStayInsideTheGlassAndOutsideTheTunnel() {
        compose.mainClock.autoAdvance = false
        val cabin = CarriageLayout(4, HsrCoachClass.SECOND)
        val station = CarriagePlatform("南京南站", 0f)
        val landscape = mutableStateOf<WindowLandscape?>(WindowLandscape.CITY)
        val weather = mutableStateOf(WeatherCondition.CLEAR)
        val night = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalReduceMotion provides false) {
                val terrain = landscape.value ?: WindowLandscape.CITY
                val track = remember(terrain) { WindowTrack(List(24) { terrain }) }
                val platform = station.takeIf { landscape.value == null }
                Box(
                    Modifier.widthIn(max = cabin.width.dp).aspectRatio(cabin.width / CABIN_HEIGHT)
                        .testTag("scene").background(Color.Magenta),
                ) {
                    CarriageWindows(
                        cabin, weather.value, isNight = night.value, darkTheme = night.value,
                        tilt = { Offset.Zero }, travel = { 0f }, scroll = { 0.11f }, clock = { 1_200L },
                        platform = platform, isRunning = platform == null, leftward = false,
                        track = track, zodiac = SpringZodiac.GOAT,
                    )
                }
            }
        }

        val scene = compose.onNodeWithTag("scene")
        val mask = GlassMask(cabin, scene.captureToImage().toPixelMap())
        val conditions = listOf(
            WeatherCondition.CLEAR, WeatherCondition.MODERATE_RAIN, WeatherCondition.HEAVY_SNOW,
            WeatherCondition.HEAVY_FOG, WeatherCondition.SAND,
        )
        // 在同一个车厢内连续切换，最后一组停靠站台。昼夜分别以晴天作对照。
        for (terrain in WindowLandscape.entries + listOf(null)) {
            for (isNight in listOf(false, true)) {
                var clear: PixelMap? = null
                for (condition in conditions) {
                    compose.runOnIdle {
                        landscape.value = terrain
                        night.value = isNight
                        weather.value = condition
                    }
                    compose.mainClock.advanceTimeBy(850L)
                    val image = scene.captureToImage().toPixelMap()
                    val label = "${terrain ?: "站台"} / ${if (isNight) "夜" else "昼"} / $condition"
                    mask.checkCoverage(image, label)
                    if (condition == WeatherCondition.CLEAR) {
                        clear = image
                    } else {
                        val reference = checkNotNull(clear)
                        val unchanged = mask.glass.all { (x, y) -> image[x, y] == reference[x, y] }
                        assertEquals("$label 室外天气遮挡异常", terrain == WindowLandscape.TUNNEL, unchanged)
                    }
                }
            }
        }
    }

    private class GlassMask(cabin: CarriageLayout, frame: PixelMap) {
        val glass = mutableListOf<IntOffset>()
        private val wall = mutableListOf<IntOffset>()

        init {
            val windows = cabin.windowStarts.map { x ->
                RoundRect(Rect(x, WINDOW_TOP, x + cabin.windowWidth(x), WINDOW_BOTTOM), CornerRadius(18f))
            }
            val openings = windows + listOf(doorOpening(cabin.rearDoorX), doorOpening(cabin.frontDoorX))
            val sx = cabin.width / frame.width
            val sy = CABIN_HEIGHT / frame.height
            // 避开圆角的抗锯齿像素。门洞下段只在停站时显示站台，不要求始终填满。
            for (y in 0 until frame.height step 2) for (x in 0 until frame.width step 2) {
                val corners = listOf(
                    Offset((x - 1f) * sx, (y - 1f) * sy), Offset((x + 2f) * sx, (y - 1f) * sy),
                    Offset((x - 1f) * sx, (y + 2f) * sy), Offset((x + 2f) * sx, (y + 2f) * sy),
                )
                if (openings.none { rect -> corners.any { it in rect } }) {
                    wall.add(IntOffset(x, y))
                } else if ((y + 2f) * sy < WINDOW_BOTTOM && openings.any { rect -> corners.all { it in rect } }) {
                    glass.add(IntOffset(x, y))
                }
            }
            assertTrue(glass.isNotEmpty() && wall.isNotEmpty())
        }

        fun checkCoverage(image: PixelMap, label: String) {
            // 洋红只来自测试底板，素材可以自由换色。
            val leak = wall.firstOrNull { (x, y) -> image[x, y] != Color.Magenta }
            val hole = glass.firstOrNull { (x, y) -> image[x, y] == Color.Magenta }
            assertTrue("$label 窗景越过窗框 $leak", leak == null)
            assertTrue("$label 窗景露底 $hole", hole == null)
        }
    }
}
