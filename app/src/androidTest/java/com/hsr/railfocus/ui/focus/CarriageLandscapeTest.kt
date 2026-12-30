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
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CarriageLandscapeTest {
    @get:Rule val compose = createComposeRule()

    private val cabin = CarriageLayout(5, HsrCoachClass.SECOND)
    private val windows = CarriageWindowSamples(cabin)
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
        weather: WeatherCondition = WeatherCondition.CLEAR,
    ) {
        Box(Modifier.size(cellWidth.dp, cellHeight.dp).clipToBounds()) {
            Box(
                Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                    .offset((-left).dp, (-top).dp).size(cabin.width.dp, CABIN_HEIGHT.dp),
            ) {
                CarriageWindows(
                    cabin, weather, night, darkTheme = night, tilt = { Offset.Zero },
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

    private fun PixelMap.view(cell: Int) = windows.glass.flatMap { sample(cell, it step 4, 55..114 step 3) }

    @Test
    fun bothCityBlocksHaveTowersAboveTheLowRoofs() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalReduceMotion provides false) {
                Row(Modifier.testTag("windows")) {
                    Windows(WindowLandscape.CITY)
                    Windows(WindowLandscape.CITY, scroll = { 1f })
                }
            }
        }
        val image = frame()
        for (block in 0..1) {
            // 只取上半窗，蓝色塔身要明显深于天空；排除窗柱。
            val skyline = windows.glass.flatMap { image.sample(block, it, 48..56) }
            val tower = skyline.count { it.red < 0.51f && it.blue > it.red + 0.18f }
            assertTrue("街区 $block 的天际线过低或遮满天空", tower in 55..skyline.size / 2)
        }
    }

    @Test
    fun cloudySkyHasBroadMovingCloudsAndGapsInBothWindows() {
        compose.mainClock.autoAdvance = false
        val phase = mutableFloatStateOf(0f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalReduceMotion provides false) {
                Row(Modifier.testTag("windows")) {
                    Windows(WindowLandscape.WATERSIDE)
                    Windows(WindowLandscape.WATERSIDE, scroll = { phase.floatValue }, weather = WeatherCondition.CLOUDY)
                }
            }
        }
        val start = frame()
        compose.runOnIdle { phase.floatValue = 0.32f }
        val moving = frame()
        compose.runOnIdle { phase.floatValue = 8f }
        val end = frame()
        for (window in windows.glass) {
            val sky = 38..61
            val cloudy = start.sample(1, window, sky)
            val clear = start.sample(0, window, sky)
            val white = cloudy.count { it.red > 0.91f }
            assertTrue("多云时云量不足", white > clear.count { it.red > 0.91f } + cloudy.size / 10)
            assertTrue("云隙没有蓝天", cloudy.count { it.blue - it.red > 0.19f } > cloudy.size / 8)
            assertTrue("云固定在车窗上", moving.sample(1, window, sky) != cloudy)
            assertTrue("云层循环错位", end.sample(1, window, sky) == cloudy)
        }
    }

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
        // 取前窗中央的 28 个单位，窄排距下也不采到窗框外的测试底色。
        val front = cabin.windowStarts.last().let { (it + (cabin.windowWidth(it) - 28f) / 2f).toInt() }
        val entering = at(44f)
        assertTrue("入口未从前窗掠过", !entering.dark(114) && entering.dark(front))
        val inside = at(48f)
        assertTrue("隧道内透出外景", inside.dark(114) && inside.dark(front))
        val leaving = at(52f)
        assertTrue("出口未从前窗掠过", leaving.dark(114) && !leaving.dark(front))
    }

    @Test
    fun stationApproachesExposeTheSkyAboveTheRetainingWallInBothDirections() {
        compose.mainClock.autoAdvance = false
        val arriving = CarriagePlatform("甲站", sqrt(300f / cabin.width))
        val leaving = CarriagePlatform("乙站", -sqrt(1f - 158f / cabin.width))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalReduceMotion provides false) {
                Column(Modifier.testTag("windows")) {
                    for (station in listOf(arriving, leaving)) {
                        Row {
                            // 全隧道路段下面仍有山景。对照无隧道的同一站台，检查洞口和露天段。
                            Windows(WindowLandscape.TUNNEL, night = true, platform = station)
                            Windows(WindowLandscape.MOUNTAINS, night = true, platform = station)
                        }
                    }
                }
            }
        }
        val image = frame()
        fun matches(row: Int, x: IntRange, y: IntRange): Boolean {
            val withTunnel = image.sample(row * 2, x, y)
            val open = image.sample(row * 2 + 1, x, y)
            // 并排绘制的渐变有极小的抖色差异，按区域比较，避免用单个像素判断挡墙。
            return withTunnel.indices.count { i ->
                val a = withTunnel[i]
                val b = open[i]
                abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) < 0.02f
            } > open.size * 0.9f
        }

        assertTrue("到站前缺少露天段", matches(0, 182..193, 52..74))
        assertTrue("到站挡墙没有沿斜坡收拢", !matches(0, 182..193, 116..123))
        assertTrue("离站后缺少露天段", matches(1, 265..276, 52..74))
        assertTrue("离站挡墙没有沿斜坡收拢", !matches(1, 265..276, 116..123))
        assertTrue("到站时洞壁遮住站台", matches(0, 308..316, 49..118))
        assertTrue("离站时洞壁遮住站台", matches(1, 116..133, 49..118))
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
        // 检查首根立柱和玻璃之间的对比。
        compose.waitUntil(timeoutMillis = 5_000) {
            val pixels = frame()
            val pillar = pixels[143 - left, 87 - top]
            val glass = pixels[130 - left, 87 - top]
            pillar.red > pillar.blue && glass.blue > glass.red && pillar.red - glass.red > 0.18f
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
                            for (scene in pair) {
                                val track = remember(scene) { WindowTrack(List(140) { scene }) }
                                Windows(scene, night.value, scroll = { scroll.floatValue }, track = track)
                            }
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
            // 检查日间湖面有足够的开阔水域。
            if (!dark) {
                val lake = WindowLandscape.entries.indexOf(WindowLandscape.WATERSIDE)
                compose.waitUntil(timeoutMillis = 5_000) {
                    frame(800).sample(lake, 115..240 step 4, 100..110 step 2)
                        .count { it.blue > 0.8f && it.green > 0.76f } > 20
                }
            }
            val start = frame(2_500)
            compose.runOnIdle { scroll.floatValue = 0.137f }
            val moving = frame()
            // 经过八个周期，前中后景均应精确复位。
            compose.runOnIdle { scroll.floatValue = 8f }
            val wrapped = frame()
            WindowLandscape.entries.forEachIndexed { i, scene ->
                val label = "$scene night=$dark"
                val view = start.view(i)
                assertTrue("$label 窗景重复", seen.add(view))
                assertTrue("$label 景物静止", moving.view(i) != view)
                assertTrue("$label 循环错位", wrapped.view(i) == view)
                val wall = moving.sample(i, windows.pillar, 32..136 step 4) +
                    moving.sample(i, 100..420 step 8, 28..28) + moving.sample(i, 100..420 step 8, 141..141)
                assertTrue("$label 越过窗框", wall.all { it == Color.Magenta })
            }
        }
    }

    @Test
    fun changingTheNextTerrainCannotLeakThroughTheCurrentForeground() {
        compose.mainClock.autoAdvance = false
        val desert = List(16) { WindowLandscape.DESERT }
        val coast = List(16) { WindowLandscape.COAST }
        val city = List(16) { WindowLandscape.CITY }
        val next = mutableStateOf(coast)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalReduceMotion provides false) {
                Column(Modifier.testTag("windows")) {
                    Row {
                        Windows(WindowLandscape.DESERT, track = remember(next.value) { WindowTrack(desert + next.value) },
                            scroll = { 11f * SAMPLE_WIDTH / SCENERY_WIDTH })
                        Windows(WindowLandscape.DESERT, track = remember(next.value) { WindowTrack(next.value + desert) },
                            anchor = 505f, scroll = { 21f * SAMPLE_WIDTH / SCENERY_WIDTH })
                    }
                }
            }
        }
        // 五个采样点外，中景接缝距锚点还有 358 个单位。该范围内前后景都必须是沙漠。
        val before = frame()
        compose.runOnIdle { next.value = city }
        val after = frame()
        for ((cell, xs) in listOf(114..347, 161..414).withIndex()) {
            val rows = 38..133 step 2
            assertTrue("混入相邻地貌 $cell", before.sample(cell, xs, rows) == after.sample(cell, xs, rows))
        }
    }

    @Test
    fun mountainToDesertBlendFinishesInsideBothShortAndLongJunctions() {
        compose.mainClock.autoAdvance = false
        val tracks = listOf(1, 8).map { count ->
            WindowTrack(List(count) { WindowLandscape.MOUNTAINS } + List(count) { WindowLandscape.DESERT })
        }
        val sky = WindowScenery(WeatherCondition.CLEAR, night = false, darkTheme = false)
        val depths = listOf(SceneryDepth.FAR, SceneryDepth.NEAR)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Column(Modifier.testTag("windows")) {
                    tracks.forEach { track ->
                        val join = track.strip.single { it.from != it.to }
                        val phase = (join.x + join.width / 2f) / (SCENERY_WIDTH * SceneryDepth.MIDDLE.speed)
                        depths.forEach { depth ->
                            Box(Modifier.size(cellWidth.dp, cellHeight.dp).clipToBounds()) {
                                Box(
                                    Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                                        .offset(y = (-top).dp).size(cabin.width.dp, CABIN_HEIGHT.dp),
                                ) {
                                    ParallaxStrip(track, sky, cabin, cellWidth / 2f, { Offset.Zero },
                                        { 0f }, { phase }, depth)
                                }
                            }
                        }
                    }
                }
            }
        }
        val pixels = frame()
        // 在过渡区内部取两端的地面颜色。若渐变按整节车厢宽度计算，右端会一直是青山色。
        tracks.forEachIndexed { row, track ->
            val width = track.strip.single { it.from != it.to }.width
            val dx = (width * 0.42f).toInt()
            depths.forEachIndexed { index, depth ->
                val y = (row * depths.size + index) * cellHeight + 136 - top
                val mountain = pixels[cellWidth / 2 - dx, y]
                val sand = pixels[cellWidth / 2 + dx, y]
                assertTrue("过渡起点 $width $depth", mountain.blue > mountain.red)
                assertTrue("过渡终点 $width $depth", sand.red > sand.blue)
            }
        }
    }

    @Test
    fun reducedMotionSwitchesImmediatelyAndTheStationSignStaysReadable() {
        compose.mainClock.autoAdvance = false
        val scene = mutableStateOf(WindowLandscape.CITY)
        val station = CarriagePlatform("南京南站", 0f, windows.signSeed)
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
        fun PixelMap.sign(cell: Int) = sample(cell, windows.sign, 53..69)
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
