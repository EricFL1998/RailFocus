package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.domain.model.WeatherCondition
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CarriageWeatherSceneTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun everyWeatherStaysInsideWindowsAndLeavesStationNamesReadableDayAndNight() {
        compose.mainClock.autoAdvance = false
        val weather = mutableStateOf(WeatherCondition.CLEAR)
        val clock = mutableLongStateOf(1_200L)
        val cabin = CarriageLayout(5, HsrCoachClass.SECOND)
        val seed = (0..1000).first { signCenter(160f, 62f, it, 0) in 77f..83f }
        val station = CarriagePlatform("南京南站", 0f, seed)
        val distant = station.copy(phase = 1f)
        // 一张截图包含白天行驶、白天停靠、夜间行驶、夜间停靠。取前两扇窗，每车厢单位一像素。
        val left = 90
        val top = 24
        val height = 120
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Column(Modifier.testTag("windows").background(Color.Magenta)) {
                    repeat(4) { row ->
                        val night = row >= 2
                        val running = row % 2 == 0
                        Box(Modifier.size(310.dp, height.dp).clipToBounds()) {
                            Box(
                                Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                                    .offset((-left).dp, (-top).dp).size(cabin.width.dp, CABIN_HEIGHT.dp),
                            ) {
                                CarriageWindows(
                                    cabin, weather.value, night, darkTheme = night, tilt = { Offset.Zero },
                                    travel = { 0f }, scroll = { 0.11f }, clock = { clock.longValue },
                                    platform = if (running) distant else station, isRunning = running, leftward = false,
                                )
                            }
                        }
                    }
                }
            }
        }
        fun frame(ms: Long): PixelMap {
            compose.mainClock.advanceTimeBy(ms)
            return compose.onNodeWithTag("windows").captureToImage().toPixelMap()
        }
        fun PixelMap.sample(row: Int, xs: IntProgression, ys: IntProgression) = buildList<Color> {
            for (y in ys) for (x in xs) add(this@sample[x - left, row * height + y - top])
        }
        // 在车厢坐标中稀疏采样窗景，只对首扇窗内的站名逐像素比较。
        fun PixelMap.view(row: Int) = sample(row, 114..392 step 5, 42..132 step 4)
        fun PixelMap.sign(row: Int) = sample(row, 150..206, 53..69)

        val seen = mutableMapOf<List<Color>, String>()
        for (condition in WeatherCondition.entries) {
            compose.runOnIdle {
                weather.value = condition
                clock.longValue = 1_200L
            }
            val image = frame(800)
            repeat(4) { row ->
                val scene = "$condition [$row]"
                val duplicate = seen.put(image.view(row), scene)
                assertTrue("$scene 与 $duplicate 窗景相同", duplicate == null)
                val wall = image.sample(row, 264..264, 32..136 step 4) +
                    image.sample(row, 105..390 step 10, 28..28) +
                    image.sample(row, 105..390 step 10, 141..141)
                assertTrue("$scene 天气越过窗框", wall.all { it == Color.Magenta })
            }
            for (row in listOf(1, 3)) {
                assertTrue("$condition 缺少站牌", image.sign(row) != image.sign(row - 1))
            }
            if (condition.isPrecipitation) {
                compose.runOnIdle { clock.longValue = 1_650L }
                val later = frame(48)
                repeat(4) { row ->
                    assertTrue("$condition [$row] 降水静止", image.view(row) != later.view(row))
                }
                for (row in listOf(1, 3)) {
                    assertTrue("$condition 雨雪遮挡站名", image.sign(row) == later.sign(row))
                }
            }
        }
    }
}
