package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CarriagePlatformSceneTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun bothCanopyBracesFollowThePillarWhenTheWindowsWiden() {
        val normal = CarriageLayout(5, HsrCoachClass.SECOND)
        val wide = CarriageLayout(5, HsrCoachClass.SECOND, normal.width + 5f * SEAT_PITCH)
        val cabin = mutableStateOf(normal)
        compose.setContent {
            val layout = cabin.value
            val pillar = SEATS_START + (3 * SEAT_PITCH - 3f) * layout.pitch / SEAT_PITCH
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalReduceMotion provides true) {
                Box(Modifier.size(144.dp, 80.dp).clipToBounds().testTag("canopy")) {
                    Box(
                        Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                            .offset((72f - pillar).dp, (-32).dp).size(layout.width.dp, CABIN_HEIGHT.dp),
                    ) {
                        CarriageWindows(
                            layout, WeatherCondition.UNKNOWN, isNight = true, darkTheme = true,
                            tilt = { Offset.Zero }, travel = { 0f }, scroll = { 0f }, clock = { 0L },
                            platform = CarriagePlatform("上海虹桥站", 0f), isRunning = false, leftward = false,
                        )
                    }
                }
            }
        }
        // 第二扇窗中央的斜撑向两侧展开。按座位间距还原坐标，两边应在相同高度穿过同一位置。
        for (layout in listOf(normal, wide)) {
            compose.runOnIdle { cabin.value = layout }
            val pixels = compose.onNodeWithTag("canopy").captureToImage().toPixelMap()
            val scale = layout.pitch / SEAT_PITCH
            for (side in listOf(-1, 1)) {
                for (y in 45..50) {
                    val expected = (59f - y - 0.5f) * 21f / 18f
                    val x = (72 + side * expected * scale).toInt()
                    val peak = (x - 2..x + 2).maxOf { pixels[it, y - 32].luminance() }
                    val background = pixels[(72 + side * 25 * scale).toInt(), y - 32].luminance()
                    assertTrue("斜撑未对齐，倍率 $scale，方向 $side，高度 $y", peak > background + 0.025f)
                }
            }
        }
    }

    @Test
    fun stationNameDoesNotRepeatInTheJourneyPanelWhileTheSignIsVisible() {
        val session = mutableStateOf(
            FocusSessionUiState(
                startStation = Station("nj", "南京南", "南京南站"),
                endStation = Station("sh", "上海虹桥", "上海虹桥站"),
                totalSeconds = 3600, remainingSeconds = 90, legProgress = 0.98f, legDistanceKm = 22f,
            ),
        )
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    val state = session.value
                    FocusHud(
                        state, compact = true, showFullMetrics = true,
                        platformSignVisible = state.carriagePlatform()?.signVisible == true,
                    )
                }
            }
        }
        compose.onNodeWithText("即将到站").assertIsDisplayed()
        compose.onNodeWithText("南京南站", substring = true).assertDoesNotExist()
        compose.onNodeWithText("上海虹桥站", substring = true).assertDoesNotExist()
        compose.runOnIdle {
            session.value = session.value.copy(currentStation = session.value.endStation, isDwelling = true)
        }
        compose.onNodeWithText("停靠中").assertIsDisplayed()
        compose.onNodeWithText("上海虹桥站", substring = true).assertDoesNotExist()
        compose.runOnIdle { session.value = session.value.copy(isDwelling = false, legProgress = 0.5f) }
        compose.onNodeWithText("上海虹桥站").assertIsDisplayed()
    }

    @Test
    fun platformEntersPausesStopsAndLeavesOnlyThroughTheWindows() {
        compose.mainClock.autoAdvance = false
        val cabin = CarriageLayout(6, HsrCoachClass.SECOND)
        val station = mutableStateOf(CarriagePlatform("南京南站", 1f))
        val running = mutableStateOf(true)
        compose.setContent {
            Box(Modifier.fillMaxWidth().aspectRatio(cabin.width / CABIN_HEIGHT).testTag("windows")) {
                CarriageWindows(
                    cabin = cabin, weather = WeatherCondition.CLEAR, isNight = false, darkTheme = false,
                    tilt = { Offset.Zero }, travel = { 0f }, scroll = { 0f }, clock = { 0L },
                    platform = station.value, isRunning = running.value, leftward = false,
                )
            }
        }
        fun frame(afterMs: Long): ImageBitmap {
            compose.mainClock.advanceTimeBy(afterMs)
            return compose.onNodeWithTag("windows").captureToImage()
        }
        fun phase(value: Float) = compose.runOnIdle { station.value = station.value.copy(phase = value) }
        fun ImageBitmap.matches(other: ImageBitmap) = asAndroidBitmap().sameAs(other.asAndroidBitmap())

        val scenery = frame(96)
        val baseline = scenery.toPixelMap()
        // 仅检查两扇车门之间的区域。允许窗缘有少量抗锯齿像素，窗间立柱和车身应始终不变。
        fun changesByWindow(image: ImageBitmap): IntArray {
            val pixels = image.toPixelMap()
            val sx = image.width / cabin.width
            val sy = image.height / CABIN_HEIGHT
            val changes = IntArray(cabin.windowStarts.size)
            val first = cabin.windowStarts.first()
            val last = cabin.windowStarts.last()
            val end = ((last + cabin.windowWidth(last)) * sx).toInt()
            for (x in (first * sx).toInt() until end step 3) {
                val window = cabin.windowStarts.indexOfFirst { start ->
                    x / sx in (start - 2f)..(start + cabin.windowWidth(start) + 2f)
                }
                for (y in 0 until image.height step 3) {
                    if (pixels[x, y] == baseline[x, y]) continue
                    assertTrue(
                        "车身像素发生变化 ($x, $y)",
                        window >= 0 && y / sy in (WINDOW_TOP - 2f)..(WINDOW_BOTTOM + 2f),
                    )
                    changes[window]++
                }
            }
            return changes
        }

        phase(0.7f)
        val entering = changesByWindow(frame(640))
        assertTrue(entering.last() > 0)
        compose.runOnIdle { running.value = false }
        val paused = frame(64)
        assertTrue(paused.matches(frame(1_200)))
        compose.runOnIdle { running.value = true }
        val arrived = changesByWindow(frame(1_200))
        assertEquals(0, arrived.first())
        assertTrue(arrived.last() > entering.last())

        phase(0f)
        val stopped = frame(96)
        assertTrue(changesByWindow(stopped).all { it > 0 })
        assertTrue(stopped.matches(frame(1_200)))

        // 固定停车位置，替换等长的站名，只有吊牌上的字面发生变化。
        compose.runOnIdle { station.value = station.value.copy(name = "常州北站") }
        val renamed = frame(96)
        assertTrue(!stopped.matches(renamed))
        val before = stopped.toPixelMap()
        val after = renamed.toPixelMap()
        for (y in 0 until stopped.height) {
            if (y * CABIN_HEIGHT / stopped.height in 48f..74f) continue
            for (x in 0 until stopped.width) {
                assertEquals(before[x, y], after[x, y])
            }
        }

        phase(-0.7f)
        val departing = changesByWindow(frame(1_200))
        assertTrue(departing.first() > 0)
        assertEquals(0, departing.last())
        phase(-1f)
        assertTrue(scenery.matches(frame(1_200)))
    }
}
