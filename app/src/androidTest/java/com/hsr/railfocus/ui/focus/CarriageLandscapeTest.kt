package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.hsr.railfocus.domain.model.WindowLandscape
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CarriageLandscapeTest {
    @get:Rule val compose = createComposeRule()

    private val cabin = CarriageLayout(5, HsrCoachClass.SECOND)
    private val cellWidth = 348
    private val cellHeight = 120
    private val left = 90
    private val top = 24

    // 每格取前两扇窗，按车厢坐标采样，避开窗框抗锯齿。
    @Composable
    private fun Windows(
        landscape: WindowLandscape,
        night: Boolean = false,
        platform: CarriagePlatform? = null,
        scroll: () -> Float = { 0f },
        track: WindowTrack = remember(landscape) { WindowTrack(List(24) { landscape }) },
        anchor: Float = 0f,
    ) {
        Box(Modifier.size(cellWidth.dp, cellHeight.dp).clipToBounds()) {
            Box(
                Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                    .offset((-left).dp, (-top).dp).size(cabin.width.dp, CABIN_HEIGHT.dp),
            ) {
                CarriageWindows(
                    cabin, WeatherCondition.CLEAR, night, darkTheme = night, tilt = { Offset.Zero },
                    travel = { 0f }, scroll = scroll, clock = { 0L }, platform = platform,
                    isRunning = platform == null, leftward = false, track = track, anchor = anchor,
                )
            }
        }
    }

    private fun frame(ms: Long = 96L): PixelMap {
        compose.mainClock.advanceTimeBy(ms)
        return compose.onNodeWithTag("windows").captureToImage().toPixelMap()
    }

    private fun PixelMap.sample(cell: Int, xs: IntProgression, ys: IntProgression) = buildList<Color> {
        val x0 = cell % 2 * cellWidth - left
        val y0 = cell / 2 * cellHeight - top
        for (y in ys) for (x in xs) add(this@sample[x0 + x, y0 + y])
    }

    private fun PixelMap.view(cell: Int) = sample(cell, 114..414 step 4, 55..114 step 3)

    @Test
    fun aJunctionStaysInPlaceUntilTheTrainMovesAndTunnelWallsPassOneWindowAtATime() {
        compose.mainClock.autoAdvance = false
        val samples = List(24) { WindowLandscape.FIELDS } + List(20) { WindowLandscape.MOUNTAINS } +
            List(8) { WindowLandscape.TUNNEL } + List(24) { WindowLandscape.COAST }
        val track = WindowTrack(samples)
        val position = mutableFloatStateOf(24f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalReduceMotion provides false) {
                Box(Modifier.testTag("windows").background(Color.Magenta)) {
                    Windows(WindowLandscape.FIELDS, track = track, anchor = 264f,
                        scroll = { position.floatValue * SAMPLE_WIDTH / SCENERY_WIDTH })
                }
            }
        }
        fun at(sample: Float): PixelMap {
            compose.runOnIdle { position.floatValue = sample }
            return frame()
        }
        val junction = frame().view(0)
        assertTrue("列车静止时衔接段发生变化", frame(3_000).view(0) == junction)
        assertTrue("未绘制过渡地形", junction != at(10f).view(0) && junction != at(33f).view(0))
        assertTrue("同一位置的地形不一致", at(24f).view(0) == junction)
        fun PixelMap.dark(x: Int) = sample(0, x..x + 28 step 3, 43..54 step 2).count { it.red < 0.38f } > 45
        val entering = at(44f)
        assertTrue("入口未从前窗掠过", !entering.dark(114) && entering.dark(370))
        val inside = at(48f)
        assertTrue("隧道内透出外景", inside.dark(114) && inside.dark(370))
        val leaving = at(52f)
        assertTrue("出口未从前窗掠过", leaving.dark(114) && !leaving.dark(370))
    }

    @Test
    fun extendingTheRouteAtThePlatformDoesNotMoveTheViewOrCoverTheStationWithATunnel() {
        compose.mainClock.autoAdvance = false
        val fields = List(52) { WindowLandscape.FIELDS }
        val track = mutableStateOf(WindowTrack(fields))
        val platform = CarriagePlatform("南京南站", 0f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(Modifier.testTag("windows")) {
                    Windows(
                        WindowLandscape.FIELDS, platform = platform, track = track.value, anchor = 264f,
                        scroll = { fields.size * SAMPLE_WIDTH / SCENERY_WIDTH },
                    )
                }
            }
        }
        val parked = frame().view(0)
        for (next in listOf(WindowLandscape.CITY, WindowLandscape.TUNNEL)) {
            compose.runOnIdle { track.value = WindowTrack(fields + List(30) { next }) }
            assertTrue("续接 $next 改变了站台画面", parked == frame().view(0))
        }
    }

    @Test
    fun landscapesStayDistinctInsideTheGlassAndLoopDayAndNight() {
        compose.mainClock.autoAdvance = false
        val night = mutableStateOf(false)
        val scroll = mutableFloatStateOf(0f)
        val station = CarriagePlatform("南京南站", 0f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalReduceMotion provides false) {
                Column(Modifier.testTag("windows").background(Color.Magenta)) {
                    for (pair in WindowLandscape.entries.chunked(2)) {
                        Row {
                            for (scene in pair) Windows(scene, night.value, scroll = { scroll.floatValue })
                            if (pair.size == 1) Windows(WindowLandscape.CITY, night.value, station)
                        }
                    }
                }
            }
        }
        val seen = mutableSetOf<List<Color>>()
        for (dark in listOf(false, true)) {
            compose.runOnIdle {
                night.value = dark
                scroll.floatValue = 0f
            }
            val start = frame(2_500)
            compose.runOnIdle { scroll.floatValue = 0.137f }
            val moving = frame()
            compose.runOnIdle { scroll.floatValue = 1f }
            val wrapped = frame()
            WindowLandscape.entries.forEachIndexed { i, scene ->
                val label = "$scene night=$dark"
                val view = start.view(i)
                assertTrue("$label 窗景重复", seen.add(view))
                assertTrue("$label 景物静止", moving.view(i) != view)
                assertTrue("$label 循环错位", wrapped.view(i) == view)
                val wall = moving.sample(i, 264..264, 32..136 step 4) +
                    moving.sample(i, 100..420 step 8, 28..28) + moving.sample(i, 100..420 step 8, 141..141)
                assertTrue("$label 越过窗框", wall.all { it == Color.Magenta })
            }
        }
    }

    @Test
    fun reducedMotionSwitchesImmediatelyAndTheStationSignStaysReadable() {
        compose.mainClock.autoAdvance = false
        val scene = mutableStateOf(WindowLandscape.CITY)
        val seed = (0..1000).first { signCenter(160f, 62f, it, 0) in 77f..83f }
        val station = CarriagePlatform("南京南站", 0f, seed)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalReduceMotion provides true) {
                Column(Modifier.testTag("windows")) {
                    Row {
                        Windows(scene.value)
                        Windows(scene.value, platform = station)
                    }
                }
            }
        }
        fun PixelMap.sign(cell: Int) = sample(cell, 150..206, 53..69)
        val before = frame()
        assertTrue(before.sign(1) != before.sign(0))
        compose.runOnIdle { scene.value = WindowLandscape.COAST }
        val after = frame()
        assertTrue("未切换风景", after.view(0) != before.view(0))
        // 同一扇窗在切换后第一帧就应稳定，避免比较不同屏幕位置的抗锯齿像素。
        assertTrue("减弱动效时仍在淡入", after.view(0) == frame(2_500).view(0))
        assertTrue("沿线风景遮挡站名", after.sign(1) == before.sign(1))
    }
}
