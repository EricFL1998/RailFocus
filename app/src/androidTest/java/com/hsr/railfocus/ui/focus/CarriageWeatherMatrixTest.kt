package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.domain.model.WindowLandscape
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CarriageWeatherMatrixTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun landscapesRemainDistinctAndTheTunnelKeepsOutEveryWeatherDayAndNight() {
        compose.mainClock.autoAdvance = false
        val weather = mutableStateOf(WeatherCondition.CLEAR)
        val festive = mutableStateOf(true)
        val cabin = CarriageLayout(5, HsrCoachClass.SECOND)
        val windows = CarriageWindowSamples(cabin)
        val left = 90
        val station = CarriagePlatform("南京南站", 0f)
        val rows = WindowLandscape.entries + WindowLandscape.CITY
        val width = 348
        val height = 120
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalReduceMotion provides false) {
                Column(Modifier.testTag("matrix").background(Color(0xFFE5EAE2))) {
                    rows.forEachIndexed { row, scene ->
                        val track = remember { WindowTrack(List(24) { scene }) }
                        Row {
                            for (night in listOf(false, true)) {
                                Box(Modifier.size(width.dp, height.dp).clipToBounds()) {
                                    Box(
                                        Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                                            .offset((-left).dp, (-24).dp).size(cabin.width.dp, CABIN_HEIGHT.dp),
                                    ) {
                                        CarriageWindows(
                                            cabin, weather.value, night, darkTheme = night, tilt = { Offset.Zero },
                                            travel = { 0f }, scroll = { 0f }, clock = { 1_200L },
                                            platform = station.takeIf { row == rows.lastIndex },
                                            isRunning = row != rows.lastIndex, leftward = false,
                                            track = track, zodiac = SpringZodiac.GOAT.takeIf { festive.value },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        fun capture() = compose.onNodeWithTag("matrix").captureToImage()
        val tunnels = mutableMapOf<Int, List<Color>>()
        for (condition in WeatherCondition.entries) {
            compose.runOnIdle { weather.value = condition }
            compose.mainClock.advanceTimeBy(850L)
            val image = capture()
            val pixels = image.toPixelMap()
            val seen = mutableSetOf<List<Color>>()
            for (column in 0..1) {
                rows.forEachIndexed { row, scene ->
                    val sample = buildList {
                        for (glass in windows.glass) {
                            for (y in 18..104 step 4) for (x in glass step 4) {
                                add(pixels[column * width + x - left, row * height + y])
                            }
                        }
                    }
                    assertTrue("重复窗景 $condition $column $row", seen.add(sample))
                    if (scene == WindowLandscape.TUNNEL) {
                        assertTrue("隧道内出现室外天气 $condition", tunnels.getOrPut(column) { sample } == sample)
                    }
                }
            }
        }
        // 城市道旗、屋檐和帆船各有节日变化，湖面与隧道保持干净，装饰面积受限。
        compose.runOnIdle { weather.value = WeatherCondition.CLEAR }
        compose.mainClock.advanceTimeBy(850L)
        val holiday = capture().toPixelMap()
        compose.runOnIdle { festive.value = false }
        compose.mainClock.advanceTimeBy(850L)
        val normal = capture().toPixelMap()
        for (column in 0..1) {
            rows.forEachIndexed { row, scene ->
                var changed = 0
                for (y in row * height until (row + 1) * height) {
                    for (x in column * width until (column + 1) * width) {
                        if (holiday[x, y] != normal[x, y]) changed++
                    }
                }
                val decorated = scene != WindowLandscape.TUNNEL && scene != WindowLandscape.WATERSIDE
                assertEquals("春节装饰位置 $column $row", decorated, changed > 0)
                assertTrue("过多装饰 $column $row ($changed px)", changed < width * height / 22)
            }
        }
    }

    @Test
    fun fireworksStayInTheOpenNightSkyAndRespectReducedMotion() {
        compose.mainClock.autoAdvance = false
        val clock = mutableLongStateOf(0L)
        val launch = mutableStateOf<Int?>(null)
        val cabin = CarriageLayout(5, HsrCoachClass.SECOND)
        val height = 140
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Column(Modifier.testTag("fireworks")) {
                    repeat(6) { row ->
                        val scene = if (row == 2) WindowLandscape.TUNNEL else WindowLandscape.FIELDS
                        val track = remember { WindowTrack(List(24) { scene }) }
                        val weather = if (row == 3) WeatherCondition.HEAVY_FOG else WeatherCondition.CLEAR
                        CompositionLocalProvider(LocalReduceMotion provides (row == 4)) {
                            Box(Modifier.size(320.dp, height.dp).clipToBounds()) {
                                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                                    .size(cabin.width.dp, CABIN_HEIGHT.dp)) {
                                    CarriageWindows(
                                        cabin, weather, isNight = row != 1, darkTheme = false, tilt = { Offset.Zero },
                                        travel = { 0f }, scroll = { 0f }, clock = { clock.longValue }, platform = null,
                                        isRunning = true, leftward = false, track = track, anchor = 140f,
                                        zodiac = SpringZodiac.GOAT.takeIf { row != 5 }, firework = launch.value,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        fun view() = compose.onNodeWithTag("fireworks").captureToImage().toPixelMap()
        compose.mainClock.advanceTimeBy(96L)
        val baseline = view()
        compose.runOnIdle { launch.value = 1436 }
        compose.mainClock.advanceTimeBy(96L)
        fun verify(ms: Long, visible: Boolean) {
            compose.runOnIdle { clock.longValue = ms }
            compose.mainClock.advanceTimeBy(48L)
            val frame = view()
            for (row in 0..5) {
                val y = row * height
                val changed = (32..90).any { dy -> (99..257).any { x -> baseline[x, y + dy] != frame[x, y + dy] } }
                assertEquals("烟花状态 $ms / $row", row == 0 && visible, changed)
            }
        }
        verify(1_220L, true)
        verify(2_500L, false)
    }
}
