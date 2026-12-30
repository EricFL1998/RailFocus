package com.hsr.railfocus.ui.focus

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.domain.model.MatchScope
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.domain.model.PassengerDeltaEvent
import com.hsr.railfocus.domain.model.PassengerPeer
import com.hsr.railfocus.domain.model.PassengerSyncState
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.TrainRoomSnapshot
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.ui.components.SpiritAppearance
import com.hsr.railfocus.ui.components.SpiritBody
import com.hsr.railfocus.ui.components.SpiritPose
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocusCarriageDioramaTest {
    @get:Rule
    val compose = createComposeRule()

    private val peers = listOf(
        PassengerActivity.CODE, PassengerActivity.WORK, PassengerActivity.MUSIC, PassengerActivity.WRITE,
        PassengerActivity.VIDEO, PassengerActivity.LEARN, PassengerActivity.READ, PassengerActivity.GAME,
    ).mapIndexed { index, activity ->
        PassengerPeer(
            sessionId = index.toString(), activity = activity,
            avatarSeed = listOf(3, 2, 4, 7, 6, 0, 1, 5)[index],
            startStationId = "南京南", endStationId = "上海虹桥", isSelf = index == 0,
        )
    }

    // 按分配后的横排和深度定位，旅客 ID 或返回顺序不代表座位。
    private fun ordered(passengers: List<PassengerPeer>): List<PassengerPeer> {
        val seating = CarriageSeating(HsrCoachClass.SECOND, null)
        val positions = seating.assign(passengers)
        val width = seating.lanes.size
        return passengers.sortedWith(compareBy<PassengerPeer> { positions.getValue(it.sessionId) / width }
            .thenByDescending { positions.getValue(it.sessionId) % width })
    }

    private fun fullCoach() = List(30) { i ->
        peers[i % peers.size].copy(
            sessionId = i.toString(), isSelf = i == 0,
        )
    }

    private fun passengerLabel(peer: PassengerPeer) = compose.onNodeWithTag("passenger-label-${peer.sessionId}")

    private fun snapshot(passengers: List<PassengerPeer>) = TrainRoomSnapshot(
        serverTimeMs = 1L, nextPollSec = 30, scope = MatchScope.SEGMENT, scopeLabel = "",
        totalCount = passengers.size, peerCount = passengers.size - 1, segmentCount = passengers.size,
        nationwideCount = passengers.size, activityCounts = emptyMap(), peers = passengers,
    )

    private fun showCarriage(
        passengers: List<PassengerPeer>,
        width: Dp = 394.dp,
        dark: Boolean = true,
        walker: () -> String? = { null },
        seatNumber: String? = null,
        coach: HsrCoachClass = HsrCoachClass.SECOND,
        reduced: Boolean = true,
        leftward: Boolean = false,
        delta: PassengerDeltaEvent? = null,
        weather: () -> WeatherCondition? = { WeatherCondition.CLEAR },
        isNight: () -> Boolean = { dark },
        landscape: () -> Boolean = { false },
        onRotate: () -> Unit = {},
        ownFocusName: String? = null,
    ) {
        val snapshot = snapshot(passengers)
        compose.setContent {
            RailFocusTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalReduceMotion provides reduced) {
                    FocusCarriageDiorama(
                        syncState = PassengerSyncState.Active(snapshot, latestDelta = delta),
                        ownFocusName = ownFocusName,
                        isDwelling = walker() != null,
                        isRunning = true,
                        leftward = leftward,
                        landscape = landscape(),
                        onRotate = onRotate,
                        onNavigateToAuth = {},
                        onRetry = {},
                        weather = weather(),
                        isNight = isNight(),
                        previewWalkerSessionId = walker(),
                        seatNumber = seatNumber,
                        coach = coach,
                        modifier = Modifier.width(width).testTag("carriage"),
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun landscapeJourneyPanelTracksTheSessionAndStaysClearOfTheCounter() {
        val session = mutableStateOf(
            FocusSessionUiState(
                startStation = Station(displayName = "南京南站"),
                endStation = Station(displayName = "上海虹桥站"),
                remainingSeconds = 1512, totalSeconds = 3600, overallProgress = 0.58f,
                currentSpeed = 285f,
            ),
        )
        val sync = PassengerSyncState.Active(snapshot(peers))
        compose.setContent {
            RailFocusTheme(darkTheme = true) {
                CompositionLocalProvider(LocalDensity provides Density(1f), LocalReduceMotion provides true) {
                    FocusCarriageDiorama(
                        syncState = sync, isDwelling = false, isRunning = session.value.isRunning,
                        weather = WeatherCondition.CLEAR, isNight = true, onNavigateToAuth = {}, onRetry = {},
                        modifier = Modifier.width(540.dp).height(270.dp).testTag("landscape"),
                        landscape = true, leftward = true,
                        journeyPanel = {
                            FocusHud(
                                session.value, showFullMetrics = true, compact = true,
                                modifier = Modifier.testTag("journey"),
                            )
                        },
                    )
                }
            }
        }
        val frame = compose.onNodeWithTag("landscape").fetchSemanticsNode().boundsInRoot
        val panel = compose.onNodeWithTag("journey").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val counter = compose.onNodeWithText("全车 8 人").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val exit = compose.onNodeWithContentDescription("返回竖屏专注页").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        // 540 × 270 的横屏在灯槽下留出 28px，内嵌屏另有 2.5px 的边框。
        assertEquals(frame.top + 30.5f, panel.top, 1f)
        assertTrue(panel.left in frame.left..(frame.left + frame.width * 0.25f))
        assertTrue(panel.right < counter.left && counter.right <= exit.left)
        listOf("南京南站", "上海虹桥站", "25:12", "285 km/h").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        compose.onNodeWithContentDescription("58%").assertIsDisplayed()
        compose.runOnIdle {
            session.value = session.value.copy(
                isPaused = true, remainingSeconds = 1511,
                endStation = Station(displayName = "上海浦东国际机场站"),
            )
        }
        compose.onNodeWithText("25:11").assertIsDisplayed()
        compose.onNodeWithText("已暂停").assertIsDisplayed()
        compose.onNodeWithText("上海浦东国际机场站").assertIsDisplayed()
        compose.runOnIdle {
            session.value = session.value.copy(isJustGo = true, isPaused = false, elapsedSeconds = 159, legProgress = 0.23f)
        }
        compose.onNodeWithText("02:39").assertIsDisplayed()
        compose.onNodeWithContentDescription("23%").assertIsDisplayed()
        compose.onNodeWithText("上海浦东国际机场站").assertDoesNotExist()
    }

    @Test
    fun rotationButtonStaysBesideTheCounterAndRespondsInBothOrientations() {
        val landscape = mutableStateOf(false)
        showCarriage(
            peers, width = 288.dp, leftward = true,
            landscape = { landscape.value }, onRotate = { landscape.value = !landscape.value },
        )
        val enter = "横屏查看车厢"
        val exit = "返回竖屏专注页"
        fun checkControls(description: String): Float {
            val counter = compose.onNodeWithText("全车 8 人").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val button = compose.onNodeWithContentDescription(description)
                .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val chipPadding = with(compose.density) { 10.dp.roundToPx() }
            assertTrue(counter.right + chipPadding <= button.left)
            return counter.center.x
        }
        checkControls(enter)
        compose.onNodeWithContentDescription(enter).performTouchInput { click(center) }
        val sideViewX = checkControls(exit)
        compose.onNodeWithTag("carriage").performTouchInput {
            down(center)
            moveTo(center + Offset(0f, height * 0.38f))
            up()
        }
        assertTrue(checkControls(exit) < sideViewX)
        compose.onNodeWithContentDescription(exit).performTouchInput { click(center) }
        checkControls(enter)
    }

    @Test
    fun landscapeWindowCanExitWithoutRotationAndNeverCoversTheArrivalTicket() {
        val windowOrientation = mutableStateOf(Configuration.ORIENTATION_LANDSCAPE)
        val state = mutableStateOf(FocusSessionUiState(isPaused = true))
        lateinit var mode: CarriageMode
        compose.setContent {
            val config = Configuration(LocalConfiguration.current).apply {
                smallestScreenWidthDp = 700
                orientation = windowOrientation.value
            }
            CompositionLocalProvider(LocalConfiguration provides config) {
                mode = rememberCarriageMode(state.value)
            }
        }
        compose.runOnIdle {
            assertTrue(mode.landscape)
            mode.onRotate()
        }
        compose.runOnIdle {
            assertFalse(mode.landscape)
            windowOrientation.value = Configuration.ORIENTATION_PORTRAIT
        }
        compose.runOnIdle { mode.onRotate() }
        compose.runOnIdle {
            assertTrue(mode.rotateInPlace)
            windowOrientation.value = Configuration.ORIENTATION_LANDSCAPE
        }
        compose.runOnIdle {
            assertTrue(mode.landscape)
            assertFalse(mode.rotateInPlace)
            state.value = FocusSessionUiState(isCompleted = true)
        }
        compose.runOnIdle {
            assertFalse(mode.landscape)
            state.value = FocusSessionUiState(isStopped = true)
        }
        compose.runOnIdle { assertFalse(mode.landscape) }
    }

    @Test
    fun shortLandscapeCabinFillsTheScreenAndPansBothWaysEvenAfterLiftingTheCamera() {
        val cabin = CarriageLayout(4, HsrCoachClass.BUSINESS)
        val returning = CarriageLayout(4, HsrCoachClass.BUSINESS, leftward = true)
        val palette = CarriagePalette(androidx.compose.material3.darkColorScheme())
        val leftward = mutableStateOf(false)
        var worldWidth = 0f
        lateinit var readTravel: () -> Float
        lateinit var readAngle: () -> CarriageOrbit
        compose.setContent {
            CarriageViewport(
                if (leftward.value) returning else cabin, palette, reduceMotion = true, landscape = true,
                modifier = Modifier.width(320.dp).height(120.dp).testTag("viewport"),
                onInspecting = {}, ownColumn = 0, counter = {},
            ) { angle, travel, width, _ ->
                worldWidth = width
                readTravel = travel
                readAngle = angle
                Box(Modifier.fillMaxSize().testTag("interior"))
            }
        }
        val viewport = compose.onNodeWithTag("viewport")
        fun checkFilled() {
            val frame = viewport.fetchSemanticsNode().boundsInRoot
            val interior = compose.onNodeWithTag("interior").fetchSemanticsNode().boundsInRoot
            assertEquals(frame.left, interior.left, 1f)
            assertEquals(frame.right, interior.right, 1f)
            assertEquals(interior.width / interior.height, worldWidth / CABIN_HEIGHT, 0.01f)
        }
        for (reversed in listOf(false, true)) {
            compose.runOnIdle { leftward.value = reversed }
            checkFilled()
            assertTrue(worldWidth > cabin.width)
            val initial = compose.runOnIdle { readTravel() }
            val direction = if (reversed) -1f else 1f
            viewport.performTouchInput { swipeLeft() }
            val left = compose.runOnIdle { readTravel() }
            assertTrue((left - initial) * direction > 40f)
            assertEquals(CarriageOrbit(), compose.runOnIdle { readAngle() })
            checkFilled()
            viewport.performTouchInput {
                down(center)
                moveTo(center + Offset(0f, height * 0.28f))
                up()
            }
            val raised = compose.runOnIdle { readAngle() }
            assertTrue(raised.lift > 0.5f)
            viewport.performTouchInput { swipeRight() }
            val right = compose.runOnIdle { readTravel() }
            assertTrue((initial - right) * direction > 40f)
            assertEquals(raised, compose.runOnIdle { readAngle() })
            checkFilled()
        }
    }

    @Test
    fun rotatingInPlaceLetsTheCabinPanUnderTheFixedJourneyHeader() {
        val sync = PassengerSyncState.Active(snapshot(peers))
        val mode = CarriageMode(landscape = true, rotateInPlace = true)
        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    LandscapeCarriage(mode, isNight = false) {
                        FocusCarriageDiorama(
                            syncState = sync, isDwelling = false, isRunning = true,
                            weather = WeatherCondition.CLEAR, isNight = false, onNavigateToAuth = {}, onRetry = {},
                            landscape = true, modifier = Modifier.fillMaxSize(),
                            journeyPanel = { Box(Modifier.width(150.dp).height(60.dp).testTag("header")) },
                        )
                    }
                }
            }
        }
        val header = compose.onNodeWithTag("header")
        val before = header.fetchSemanticsNode().boundsInRoot
        val middle = compose.onNodeWithText(ordered(peers)[4].activity.label)
        fun passengerY() = middle.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center.y
        // 窗口未旋转、内容顺时针旋转 90° 时，屏幕的 y 轴就是车厢的 x 轴。
        fun pan(fraction: Float) = compose.onRoot().performTouchInput {
            down(center)
            moveTo(center + Offset(0f, height * fraction))
            up()
        }
        val start = passengerY()
        pan(-0.25f)
        assertTrue(passengerY() < start - 10f)
        assertEquals(before, header.fetchSemanticsNode().boundsInRoot)
        pan(0.35f)
        assertTrue(passengerY() > start + 10f)
        assertEquals(before, header.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun shallowLandscapeViewportKeepsTheCabinProportionalAndDraggable() {
        val cabin = CarriageLayout(12, HsrCoachClass.SECOND)
        val palette = CarriagePalette(androidx.compose.material3.darkColorScheme())
        lateinit var readAngle: () -> CarriageOrbit
        lateinit var readTravel: () -> Float
        compose.setContent {
            CarriageViewport(
                cabin, palette, reduceMotion = true, landscape = true,
                modifier = Modifier.width(320.dp).height(120.dp).testTag("viewport"),
                onInspecting = {}, ownColumn = 0, counter = {},
            ) { angle, travel, _, _ ->
                readAngle = angle
                readTravel = travel
                Box(Modifier.fillMaxSize().testTag("interior"))
            }
        }
        // size 包含滚动区域外的座位，能检查整幅画布是否被横屏的高度约束压扁。
        val size = compose.onNodeWithTag("interior").fetchSemanticsNode().size
        assertEquals(cabin.width / CABIN_HEIGHT, size.width.toFloat() / size.height, 0.03f)
        val visible = compose.onNodeWithTag("interior").fetchSemanticsNode().boundsInRoot
        assertEquals(compose.onNodeWithTag("viewport").fetchSemanticsNode().boundsInRoot.width, visible.width, 1f)
        val start = compose.runOnIdle { readTravel() }
        compose.onNodeWithTag("viewport").performTouchInput {
            down(center)
            moveTo(center + Offset(width * 0.2f, height * 0.36f))
            up()
        }
        assertTrue(compose.runOnIdle { readTravel() } < start)
        assertTrue(compose.runOnIdle { readAngle().lift } > 0.5f)
    }

    @Test
    fun phoneKeepsFiveRowsVisibleEvenWhenOnlyOneSeatIsTaken() {
        val coach = mutableStateOf(HsrCoachClass.SECOND)
        compose.setContent {
            val passenger = peers.first().copy(seatClass = coach.value.seatClass)
            RailFocusTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReduceMotion provides true, LocalDensity provides Density(2f)) {
                    FocusCarriageDiorama(
                        syncState = PassengerSyncState.Active(snapshot(listOf(passenger))),
                        isDwelling = false, isRunning = true, weather = null, isNight = false,
                        coach = coach.value, seatNumber = "01F", onNavigateToAuth = {}, onRetry = {},
                        modifier = Modifier.width(394.dp).testTag("carriage"),
                    )
                }
            }
        }
        for (tier in listOf(HsrCoachClass.SECOND, HsrCoachClass.FIRST)) {
            compose.runOnIdle { coach.value = tier }
            val size = compose.onNodeWithTag("carriage").fetchSemanticsNode().size
            val scene = CarriageLayout(tier.rows, tier)
            val width = size.width * CABIN_HEIGHT / size.height
            val lastSeat = width - (scene.width - scene.rowXFromHead(4))
            assertTrue("Fifth row clipped in $tier", lastSeat >= scene.pitch / 2f - 1f)
            compose.onNodeWithText("全车 1 人").assertIsDisplayed()
        }
    }

    @Test
    fun labelsFitWhenFullOnCompactScreen() {
        showCarriage(peers, width = 288.dp)

        val cabin = compose.onNodeWithTag("carriage").fetchSemanticsNode().boundsInRoot
        val unit = cabin.height / CABIN_HEIGHT
        val topInset = carriageTopInset(with(compose.density) { unit.toDp() }) * unit
        val labels = ordered(peers).map {
            compose.onNodeWithText(it.activity.label).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        labels.forEachIndexed { i, label ->
            assertTrue(cabin.contains(label.center))
            labels.take(i - i % 2).forEach { other -> assertFalse(label.overlaps(other)) }
        }
        labels.chunked(2).forEach { (front, back) ->
            assertTrue(back.center.y < front.center.y)
            assertTrue(back.center.x > front.center.x)
            assertTrue(front.bottom < cabin.top + topInset + cabin.height * 0.53f)
        }
    }

    @Test
    fun obliqueViewProjectsDepthAndKeepsTheAisleOnTheFloor() {
        for (direction in listOf(-1f, 1f)) {
            val view = CarriageCamera(200f, Offset(direction, 1f))
            fun widthAt(z: Float) = view.point(260f, 0f, z).x - view.point(140f, 0f, z).x
            assertTrue(widthAt(NEAR_Z) > widthAt(REAR_Z) * 1.10f)
            val near = view.point(200f, -78f, NEAR_Z)
            val rear = view.point(200f, 0f, REAR_Z)
            assertTrue("Rear passenger should clear the front label", near.y - rear.y > 24f)
            val edge = view.point(240f, 0f, REAR_Z)
            assertTrue((rear.y - edge.y) * direction > 1f)
            val floor = view.horizontal(0f).map(Offset(240f, REAR_Z))
            assertEquals(edge.x, floor.x, 0.01f)
            assertEquals(edge.y, floor.y, 0.01f)
        }
    }

    @Test
    fun completeBanksStackAtRestThenFanOutOneBubblePerPassenger() {
        compose.mainClock.autoAdvance = false
        val passengers = fullCoach()
        showCarriage(passengers, reduced = false)
        compose.mainClock.advanceTimeBy(100)
        val bank = ordered(passengers).drop(5).take(5)
        fun bubbles() = bank.map {
            passengerLabel(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        val rest = bubbles()
        assertTrue(rest[1].overlaps(rest[2]))
        // 前两颗外轮廓相叠，两行文字的中心仍分离。
        assertTrue(rest[0].center.y - rest[1].center.y > rest[0].height * 0.7f)
        assertTrue(rest[0].center.y - rest[1].center.y < rest[0].height * 1.5f)
        val cabin = compose.onNodeWithTag("carriage")
        cabin.performTouchInput {
            down(center)
            moveTo(center + Offset(-width * 0.12f, height * 0.39f), delayMillis = 120)
        }
        compose.mainClock.advanceTimeBy(150)
        val expanded = bubbles()
        expanded.zipWithNext().forEach { (near, far) ->
            assertTrue(near.center.y > far.center.y)
            assertFalse(near.overlaps(far))
        }
        cabin.performTouchInput { up() }
    }

    @Test
    fun fullSnapshotCanScrollBeyondFirstEightSeats() {
        val passengers = fullCoach()
        val last = passengerLabel(ordered(passengers).last())
        showCarriage(passengers)
        passengerLabel(passengers.first()).assertIsDisplayed()
        compose.onNodeWithText("全车 30 人").assertIsDisplayed()
        last.performScrollTo().assertIsDisplayed()
        passengerLabel(passengers.first()).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun weatherStaysOutsideAndSunsetLightsTheReadingLamps() {
        val weather = mutableStateOf<WeatherCondition?>(WeatherCondition.CLEAR)
        val night = mutableStateOf(false)
        showCarriage(peers, dark = false, weather = { weather.value }, isNight = { night.value })
        fun sample() = compose.onNodeWithTag("carriage").captureToImage().toPixelMap().let { pixels ->
            // 在车厢坐标中分别取第一扇窗、车顶和连续灯带中心的颜色。
            val scale = pixels.height / CABIN_HEIGHT
            val inset = carriageTopInset(with(compose.density) { scale.toDp() })
            val cabin = CarriageLayout(5, HsrCoachClass.SECOND)
            val wall = CarriageCamera(0f, Offset.Zero, wallZ = cabin.wallZ, topInset = inset).wall(scale)
            fun at(y: Float) = wall.map(Offset(cabin.seatCenter(0) + 7f, y) * scale).let {
                pixels[it.x.toInt(), it.y.toInt()]
            }
            Triple(at(41f), at(5f), at(7.35f))
        }
        val clear = sample()
        compose.runOnIdle { weather.value = WeatherCondition.HEAVY_RAIN }
        val rain = sample()
        assertNotEquals(clear.first, rain.first)
        assertEquals(clear.second, rain.second)
        compose.runOnIdle { night.value = true }
        val dark = sample()
        assertTrue(dark.first.luminance() < rain.first.luminance())
        assertTrue(dark.second.luminance() < clear.second.luminance())
        assertTrue(dark.third.luminance() > dark.second.luminance())
        assertTrue(dark.third.red > dark.third.blue + 0.1f)
        compose.runOnIdle { night.value = false }
        assertEquals(clear.third, sample().third)
        compose.onNodeWithText(peers.first().activity.label).assertIsDisplayed()
    }

    @Test
    fun bothDoorsOpenAtStopsAndOnlyTheCorrectEndOpensForPassengerChanges() {
        compose.mainClock.autoAdvance = false
        val alone = snapshot(peers.take(1))
        val guest = listOf(peers[1])
        val state = mutableStateOf(PassengerSyncState.Active(alone))
        val dwelling = mutableStateOf(false)
        val reversed = mutableStateOf(false)
        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    BoxWithConstraints {
                        FocusCarriageDiorama(
                            syncState = state.value, isDwelling = dwelling.value, isRunning = false,
                            weather = WeatherCondition.CLEAR, isNight = false, leftward = reversed.value,
                            landscape = true, onNavigateToAuth = {}, onRetry = {},
                            modifier = Modifier.width(maxWidth).height(maxWidth * 0.36f).testTag("doors"),
                        )
                    }
                }
            }
        }
        // 滑至两端分别取移门玻璃下方门板的颜色。开门时该处应露出窗外风景。
        val viewport = compose.onNodeWithTag("doors")
        fun sampleDoor(left: Boolean): androidx.compose.ui.graphics.Color {
            viewport.performTouchInput { if (left) swipeRight() else swipeLeft() }
            compose.mainClock.advanceTimeBy(32)
            val pixels = viewport.captureToImage().toPixelMap()
            val scale = pixels.height / CABIN_HEIGHT
            val cabin = CarriageLayout(HsrCoachClass.SECOND.rows, HsrCoachClass.SECOND, leftward = reversed.value)
            val inset = carriageTopInset(with(compose.density) { scale.toDp() })
            val wall = CarriageCamera(0f, Offset.Zero, wallZ = cabin.wallZ, topInset = inset).wall(scale)
            val point = wall.map(Offset(cabin.rearDoorX + 16f, 122f) * scale)
            val x = if (left) point.x.toInt() else pixels.width - 1 - point.x.toInt()
            return pixels[x, point.y.toInt()]
        }
        fun sample() = sampleDoor(left = true) to sampleDoor(left = false)
        for (mirrored in listOf(false, true)) {
            // 方向改变后远侧座位排布和墙面深度也会改变，用同一方向、同一扇门的关门画面作基准。
            compose.runOnIdle { reversed.value = mirrored }
            compose.mainClock.advanceTimeBy(400)
            val closed = sample()
            compose.runOnIdle { dwelling.value = true }
            compose.mainClock.advanceTimeBy(500)
            val stopped = sample()
            assertNotEquals(closed.first, stopped.first)
            assertNotEquals(closed.second, stopped.second)
            compose.runOnIdle {
                dwelling.value = false
                state.value = PassengerSyncState.Active(
                    snapshot(peers.take(2)), PassengerDeltaEvent.Boarded(guest, if (mirrored) 3L else 1L),
                )
            }
            compose.mainClock.advanceTimeBy(950)
            val entry = sample()
            assertEquals(if (mirrored) closed.second else closed.first, if (mirrored) entry.second else entry.first)
            assertNotEquals(if (mirrored) closed.first else closed.second, if (mirrored) entry.first else entry.second)
            compose.mainClock.advanceTimeBy(1800)
            assertEquals(closed, sample())
            compose.runOnIdle {
                state.value = PassengerSyncState.Active(
                    alone, PassengerDeltaEvent.Alighted(guest, if (mirrored) 4L else 2L),
                )
            }
            compose.mainClock.advanceTimeBy(950)
            val exit = sample()
            assertNotEquals(if (mirrored) closed.second else closed.first, if (mirrored) exit.second else exit.first)
            assertEquals(if (mirrored) closed.first else closed.second, if (mirrored) exit.first else exit.second)
            compose.mainClock.advanceTimeBy(1800)
            assertEquals(closed, sample())
        }
    }

    @Test
    fun boardingPassengersOnlyShowLabelsOnceSeated() {
        compose.mainClock.autoAdvance = false
        showCarriage(peers, reduced = false, delta = PassengerDeltaEvent.Boarded(peers, 1L))
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText(peers.first().activity.label).assertDoesNotExist()
        compose.mainClock.advanceTimeBy(4500)
        compose.onNodeWithText(peers.first().activity.label).assertIsDisplayed()
        compose.onNodeWithText(peers.last().activity.label).assertExists()
    }

    @Test
    fun liveCountIncludesOtherClassesAndTracksDeparturesWithoutSwitchingCoaches() {
        val first = peers.first()
        val same = peers[1]
        val other = peers[2].copy(seatClass = com.hsr.railfocus.domain.model.PassengerSeatClass.FIRST)
        val current = mutableStateOf(listOf(first, same, other))
        compose.setContent {
            val passengers = current.value
            val snapshot = TrainRoomSnapshot(
                1L, 30, MatchScope.SEGMENT, "A->B", passengers.size, passengers.size - 1,
                passengers.size, 99, emptyMap(), passengers,
            )
            RailFocusTheme(darkTheme = true) {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    FocusCarriageDiorama(
                        syncState = PassengerSyncState.Active(snapshot), isDwelling = false, isRunning = true,
                        weather = null, isNight = true, onNavigateToAuth = {}, onRetry = {}, seatNumber = "05F",
                    )
                }
            }
        }
        compose.onNodeWithText("全车 3 人").assertIsDisplayed()
        compose.onNodeWithText(first.activity.label).assertIsDisplayed()
        compose.onNodeWithText(other.activity.label).assertDoesNotExist()
        compose.runOnIdle { current.value = listOf(first, same) }
        compose.onNodeWithText("全车 2 人").assertIsDisplayed()
        compose.onNodeWithText(same.activity.label).assertExists()
        compose.runOnIdle { current.value = listOf(first) }
        compose.onNodeWithText("全车 1 人").assertIsDisplayed()
        compose.onNodeWithText(same.activity.label).assertDoesNotExist()
        compose.runOnIdle { current.value = listOf(first, same, other) }
        compose.onNodeWithText("全车 3 人").assertIsDisplayed()
        compose.onNodeWithText(same.activity.label).assertExists()
        compose.onNodeWithText(other.activity.label).assertDoesNotExist()
    }

    @Test
    fun onlyTheLocalPassengerSeesTheirFullSceneName() {
        val self = peers.first().copy(activity = PassengerActivity.READ)
        val reader = peers[1].copy(activity = PassengerActivity.READ)
        val other = peers[2].copy(activity = PassengerActivity.OTHER)
        showCarriage(listOf(self, reader, other), ownFocusName = "每天睡前都要看书")
        passengerLabel(self).assertIsDisplayed().assertTextEquals("每天睡前都要看书")
        passengerLabel(reader).assertIsDisplayed().assertTextEquals("阅读")
        passengerLabel(other).assertIsDisplayed().assertTextEquals("其他")
    }

    @Test
    fun unmatchedLocalSceneStillShowsItsOriginalName() {
        val self = peers.first().copy(activity = PassengerActivity.OTHER)
        showCarriage(listOf(self), ownFocusName = "个人计划")
        passengerLabel(self).assertIsDisplayed().assertTextEquals("个人计划")
    }

    @Test
    fun passengerFromTheLastRowWalksToTheVacatedSeat() {
        compose.mainClock.autoAdvance = false
        val passengers = fullCoach().take(26)
        val sorted = ordered(passengers)
        val leaving = sorted[5]
        val replacement = sorted.last()
        val departed = mutableStateOf(false)
        compose.setContent {
            val current = if (departed.value) passengers - leaving else passengers
            val snapshot = TrainRoomSnapshot(
                1L, 30, MatchScope.SEGMENT, "A->B", current.size, current.size - 1,
                current.size, 99, emptyMap(), current,
            )
            val change = if (departed.value) PassengerDeltaEvent.Alighted(listOf(leaving), 100L) else null
            RailFocusTheme(darkTheme = true) {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    FocusCarriageDiorama(
                        syncState = PassengerSyncState.Active(snapshot, change), isDwelling = false, isRunning = true,
                        weather = null, isNight = true, onNavigateToAuth = {}, onRetry = {},
                        modifier = Modifier.width(394.dp),
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(120)
        val oldLabel = passengerLabel(leaving)
        val newLabel = passengerLabel(replacement)
        val initial = oldLabel.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center
        compose.runOnIdle { departed.value = true }
        compose.mainClock.advanceTimeBy(850)
        compose.onNodeWithText("全车 25 人").assertIsDisplayed()
        oldLabel.assertDoesNotExist()
        newLabel.assertDoesNotExist()
        compose.mainClock.advanceTimeBy(3_600)
        val final = newLabel.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center
        assertEquals(initial.x, final.x, 2f)
        assertEquals(initial.y, final.y, 2f)
        passengerLabel(passengers.first()).assertIsDisplayed()
    }

    @Test
    fun walkingPassengerLeavesSeatAndOthersStayVisible() {
        showCarriage(peers, walker = { "3" })
        compose.onNodeWithText(PassengerActivity.WRITE.label).assertDoesNotExist()
        compose.onNodeWithText(PassengerActivity.MUSIC.label).assertIsDisplayed()
    }

    @Test
    fun foregroundChairsStayInPlaceWhenTheWindowPassengerSitsDown() {
        val self = peers.first().copy(avatarSeed = 1, activity = PassengerActivity.OTHER)
        val walking = mutableStateOf<String?>(self.sessionId)
        showCarriage(listOf(self), walker = { walking.value }, seatNumber = "01A")
        val cabin = compose.onNodeWithTag("carriage")
        val before = cabin.captureToImage().toPixelMap()
        compose.runOnIdle { walking.value = null }
        compose.onNodeWithText(self.activity.label).assertIsDisplayed()
        val seated = cabin.captureToImage().toPixelMap()
        val scale = seated.height / CABIN_HEIGHT
        val view = CarriageCamera(0f, Offset.Zero, topInset = carriageTopInset(with(compose.density) { scale.toDp() }))
        // 从可见的车头端测量第 01 排 F 座底座和支架。本人坐在同一排远端的 A 座。
        val scene = CarriageLayout(5, HsrCoachClass.SECOND)
        val screenX = seated.width / scale - (scene.width - scene.rowXFromHead(0))
        for (y in listOf(-2f, -7f)) {
            val point = view.point(screenX - 4f, y, NEAR_Z) * scale
            val x = point.x.toInt()
            val row = point.y.toInt()
            assertNotEquals(before[x, row], before[x, row + (12 * scale).toInt()])
            assertEquals(before[x, row], seated[x, row])
        }
    }

    // 取 02F 电脑前方的桌板包边，避开手、屏幕和腿部。
    private fun trayEdge(coach: HsrCoachClass): androidx.compose.ui.graphics.Color {
        val cabin = CarriageLayout(coach.rows, coach)
        val frame = compose.onNodeWithTag("carriage").captureToImage().toPixelMap()
        val scale = frame.height / CABIN_HEIGHT
        val inset = carriageTopInset(with(compose.density) { scale.toDp() })
        val view = CarriageCamera(0f, Offset.Zero, wallZ = cabin.wallZ, topInset = inset)
        val x = frame.width / scale - cabin.width + cabin.rowXFromHead(1)
        val lane = cabin.lanes.last()
        val rim = view.point(x + 31.5f, TraySlot.PIN_Y, lane.z + 13f * lane.depthScale) * scale
        return frame[rim.x.toInt(), rim.y.toInt()]
    }

    @Test
    fun businessBoardingHoldsEachItemUntilTheTableIsFlatAndOpensTheLaptopLast() {
        compose.mainClock.autoAdvance = false
        val seats = PassengerActivity.entries.filter { it.requiresUprightSeat }.associateWith { SeatAdjustment() }
        compose.setContent {
            for ((activity, seat) in seats) {
                LaunchedEffect(seat) { seat.adjust(activity.name, activity, relax = false, reduced = false) }
            }
        }
        compose.mainClock.advanceTimeBy(160L)
        for ((activity, seat) in seats) {
            assertEquals(activity, seat.currentActivity)
            assertEquals(0f, seat.tray)
            assertEquals(1f, seat.packed)
            assertEquals(0f, seat.lower)
        }
        compose.mainClock.advanceTimeBy(1_200L)
        for ((activity, seat) in seats) {
            assertTrue(seat.tray > 0f && seat.tray < TRAY_UNFOLDED)
            assertEquals(1f, seat.packed)
            assertEquals(TrayHand.TRAY, trayHand(seat.tray, seat.packed, activity.usesLaptop))
        }
        compose.mainClock.advanceTimeBy(800L)
        for ((activity, seat) in seats) {
            assertEquals(TRAY_UNFOLDED, seat.tray)
            assertTrue("$activity placed too early", seat.packed in 0.4f..0.99f)
            assertEquals(TrayHand.TRAY, trayHand(seat.tray, seat.packed, activity.usesLaptop))
        }
        compose.mainClock.advanceTimeBy(432L)
        for ((activity, seat) in seats) {
            if (activity.usesLaptop) {
                assertEquals(0f, seat.packed)
                assertEquals(TrayHand.LAPTOP_LID, trayHand(seat.tray, seat.packed, laptop = true))
            } else {
                assertEquals(TrayHand.ACTIVITY, trayHand(seat.tray, seat.packed, laptop = false))
            }
        }
        compose.mainClock.advanceTimeBy(480L)
        for ((activity, seat) in seats) {
            assertEquals(0f, seat.packed)
            assertEquals(1f, seat.tray)
            assertEquals(TrayHand.ACTIVITY, trayHand(seat.tray, seat.packed, activity.usesLaptop))
        }
    }

    @Test
    fun changingLaptopActivityMidPlacementKeepsTheGripUntilReducedMotionFinishesSetup() {
        compose.mainClock.autoAdvance = false
        val seat = SeatAdjustment()
        val activity = mutableStateOf(PassengerActivity.CODE)
        val reduced = mutableStateOf(false)
        compose.setContent {
            LaunchedEffect(activity.value, reduced.value) {
                seat.adjust("worker", activity.value, relax = false, reduced = reduced.value)
            }
        }
        compose.mainClock.advanceTimeBy(2_160L)
        val before = seat.packed
        assertTrue(before in 0.4f..0.99f)
        compose.runOnIdle { activity.value = PassengerActivity.WORK }
        compose.mainClock.advanceTimeBy(64L)
        assertEquals(PassengerActivity.WORK, seat.currentActivity)
        assertEquals(TRAY_UNFOLDED, seat.tray)
        assertTrue(seat.packed > 0f && seat.packed <= before)
        compose.runOnIdle { reduced.value = true }
        compose.mainClock.advanceTimeBy(64L)
        assertEquals(1f, seat.tray)
        assertEquals(0f, seat.packed)
        assertEquals(0f, seat.lower)
    }

    @Test
    fun secondClassTrayWaitsForBoardingAndRetractsWhenVacated() = checkWorkTray(HsrCoachClass.SECOND)

    @Test
    fun firstClassTrayWaitsForBoardingAndRetractsWhenVacated() = checkWorkTray(HsrCoachClass.FIRST)

    @Test
    fun businessTrayWaitsForBoardingAndRetractsWhenVacated() = checkWorkTray(HsrCoachClass.BUSINESS)

    private fun checkWorkTray(coach: HsrCoachClass) {
        compose.mainClock.autoAdvance = false
        val peer = peers.first().copy(seatClass = coach.seatClass)
        val walker = mutableStateOf<String?>(null)
        val passengers = listOf(peer)
        showCarriage(
            passengers, dark = false, reduced = false, seatNumber = "02F", coach = coach,
            walker = { walker.value }, delta = PassengerDeltaEvent.Boarded(passengers, 1L),
        )
        fun edgeAfter(elapsedMs: Long): androidx.compose.ui.graphics.Color {
            compose.mainClock.advanceTimeBy(elapsedMs)
            return trayEdge(coach)
        }
        val empty = edgeAfter(100L)
        val justSeated = edgeAfter(2_120L)
        compose.onNodeWithText(peer.activity.label).assertIsDisplayed()
        assertEquals(empty, justSeated)
        assertNotEquals(empty, edgeAfter(2_300L))
        compose.runOnIdle { walker.value = peer.sessionId }
        assertEquals(empty, edgeAfter(700L))
    }

    @Test
    fun businessExchangeKeepsTheOldPassengerSeatedUntilTheTrayOrFootrestIsStowed() {
        compose.mainClock.autoAdvance = false
        val coach = HsrCoachClass.BUSINESS
        val worker = peers.first().copy(seatClass = coach.seatClass)
        val reader = worker.copy(sessionId = "reader", activity = PassengerActivity.READ)
        val room = mutableStateOf(PassengerSyncState.Active(snapshot(listOf(worker))))
        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    FocusCarriageDiorama(
                        syncState = room.value, isDwelling = true, isRunning = false,
                        weather = WeatherCondition.CLEAR, isNight = false,
                        onNavigateToAuth = {}, onRetry = {}, coach = coach, seatNumber = "02F",
                        modifier = Modifier.width(394.dp).testTag("carriage"),
                    )
                }
            }
        }
        val working = compose.onNodeWithText(worker.activity.label)
        val reading = compose.onNodeWithText(reader.activity.label)
        compose.mainClock.advanceTimeBy(2_500L)
        val flat = trayEdge(coach)
        compose.runOnIdle {
            room.value = PassengerSyncState.Active(
                snapshot(listOf(reader)), PassengerDeltaEvent.Exchanged(listOf(reader), listOf(worker), 1L),
            )
        }
        compose.mainClock.advanceTimeBy(544L)
        assertEquals(flat, trayEdge(coach))
        compose.mainClock.advanceTimeBy(1_392L)
        assertNotEquals(flat, trayEdge(coach))
        working.assertIsDisplayed()
        reading.assertDoesNotExist()
        compose.mainClock.advanceTimeBy(480L)
        working.assertDoesNotExist()
        compose.mainClock.advanceTimeBy(3_600L)
        fun headX() = reading.fetchSemanticsNode().boundsInRoot.center.x
        val reclined = headX()
        compose.runOnIdle {
            room.value = PassengerSyncState.Active(
                snapshot(emptyList()), PassengerDeltaEvent.Alighted(listOf(reader), 2L),
            )
        }
        compose.mainClock.advanceTimeBy(896L)
        val rising = headX()
        compose.mainClock.advanceTimeBy(736L)
        assertTrue(reclined < rising && rising < headX())
        compose.mainClock.advanceTimeBy(320L)
        reading.assertDoesNotExist()
    }

    @Test
    fun packedItemsRemainVisibleThroughSeatResetAndOnTheAisle() {
        val coach = HsrCoachClass.BUSINESS
        val camera = CarriageCamera(64f, Offset.Zero)
        val palette = CarriagePalette(androidx.compose.material3.lightColorScheme(), coach = coach)
        fun frame(
            worker: PassengerPeer, departure: SeatDeparture, ms: Long, carry: Boolean, leftNear: Boolean = false,
        ): IntArray {
            val walking = ms > departure.readyAtMs
            val image = ImageBitmap(128, 128)
            val pose = if (walking) SpiritPose.WALKING else SpiritPose.SEATED
            val position = CarriagePosition(64f, NEAR_Z, 1f, pose, walkPhase = 0.22f, leftward = walking)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(128f, 128f)) {
                translate(0f, -116f) {
                    val chair = model(camera, 64f, 0f, NEAR_Z, 1f, depthScale = 1.4f)
                    val packed = departure.packedAt(ms)
                    val tray = departure.trayAt(ms).takeIf { it > 0f }?.let {
                        SeatTrayTable(
                            chair, palette, it, leftward = leftNear, body = SpiritAppearance.fromSeed(worker.avatarSeed).body,
                            packed = packed, laptop = worker.activity.usesLaptop,
                        )
                    }
                    if (!walking && leftNear) chair.drawArmrest(palette, -20f, leftward = true, tray = tray)
                    drawPassenger(
                        camera, worker, position, ms, true, tray = tray, packed = packed,
                        carriedActivity = if (carry) departure.carriedActivity else null,
                        recline = departure.reclineAt(ms), rightArmFar = leftNear,
                    )
                    if (!walking) chair.drawArmrest(palette, leftward = leftNear, tray = tray)
                }
            }
            return IntArray(128 * 128).also { image.asAndroidBitmap().getPixels(it, 0, 128, 0, 0, 128, 128) }
        }
        for (activity in PassengerActivity.entries) {
            val worker = peers.first().copy(activity = activity, seatClass = coach.seatClass)
            val desk = activity.requiresUprightSeat
            val departure = SeatDeparture(0L, activity, if (desk) 0f else 1f, if (desk) 1f else 0f)
            val packedAt = activity.item.packMs + if (activity.usesLaptop) 340L else 0L
            if (desk) {
                // 右手收板的整个过程中，左手都留在物品前端，右侧视角由身体遮住左臂。
                fun index(x: Float, y: Float, z: Float): Int {
                    val p = camera.point(
                        62f + (x - 13f) * PASSENGER_UNIT,
                        (y - SEATED_HEIGHT) * PASSENGER_UNIT, NEAR_Z + z * PASSENGER_UNIT,
                    )
                    return (p.y.toInt() - 116) * 128 + p.x.toInt()
                }
                val held = activity.item.pickupPose(1f, 0f, leftNear = true)
                val grip = index(held.palmX, held.palmY, held.palmZ)
                val rearEdge = index(held.x - held.halfWidth + 1.8f, held.palmY, held.palmZ)
                val chest = index(10.5f, 18.5f, 0f)
                val color = SpiritAppearance.fromSeed(worker.avatarSeed).body.bodyRamp[3].toArgb()
                for (ms in packedAt until departure.readyAtMs step 80L) {
                    val left = frame(worker, departure, ms, true, leftNear = true)
                    assertEquals("$activity grip moved at $ms ms", color, left[grip])
                    assertNotEquals("$activity hand folded backwards at $ms ms", color, left[rearEdge])
                    val right = frame(worker, departure, ms, true)
                    val empty = frame(worker, departure, ms, false)
                    // 右手合扶手盖时也会经过窄物品的后沿，空手收板的同一帧应有相同遮挡。
                    assertEquals("$activity extra hand at $ms ms", empty[rearEdge] == color, right[rearEdge] == color)
                    assertEquals("$activity switched hands at $ms ms", empty[grip], right[grip])
                    assertEquals("$activity crossed the body at $ms ms", empty[chest], right[chest])
                }
            }
            // 收好物品、收板或坐直、扶手复位、走到过道时都应有可见面积。
            for (ms in listOf(packedAt, packedAt + 480, departure.readyAtMs - 90, departure.readyAtMs + 300)) {
                val withItem = frame(worker, departure, ms, carry = true)
                val without = frame(worker, departure, ms, carry = false)
                val visible = withItem.indices.count { withItem[it] != without[it] }
                if (activity == PassengerActivity.NAP) assertEquals(0, visible)
                else assertTrue("$activity visible at only $visible pixels at $ms ms", visible > 20)
            }
        }
    }

    @Test
    fun businessReaderChangesPostureWhileRunningAndSitsUpToUseTheLaptop() {
        compose.mainClock.autoAdvance = false
        val coach = HsrCoachClass.BUSINESS
        val peer = peers.first().copy(activity = PassengerActivity.READ, seatClass = coach.seatClass)
        val seating = CarriageSeating(coach, "02F")
        val motion = requireNotNull(seating.businessMotion)
        val running = mutableStateOf(false)
        val room = mutableStateOf(PassengerSyncState.Active(snapshot(listOf(peer))))
        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    FocusCarriageDiorama(
                        syncState = room.value, isDwelling = false, isRunning = running.value,
                        weather = WeatherCondition.CLEAR, isNight = false,
                        onNavigateToAuth = {}, onRetry = {}, coach = coach, seating = seating,
                        modifier = Modifier.width(394.dp),
                    )
                }
            }
        }
        val label = compose.onNodeWithText(peer.activity.label)
        fun headX() = label.fetchSemanticsNode().boundsInRoot.center.x
        compose.mainClock.advanceTimeBy(46_000L)
        assertTrue(peer.sessionId in motion.reclining)
        val reclined = headX()
        compose.runOnIdle { running.value = true }
        compose.mainClock.advanceTimeUntil(timeoutMillis = 46_000L) { peer.sessionId !in motion.reclining }
        compose.mainClock.advanceTimeBy(832L)
        val rising = headX()
        compose.mainClock.advanceTimeBy(960L)
        val upright = headX()
        assertTrue(reclined < rising && rising < upright)
        // 跳过两次调节之间的静止时间，保留完整的反向动画。
        compose.runOnIdle { motion.advance(120_000L) }
        compose.mainClock.advanceTimeBy(832L)
        val lowering = headX()
        assertTrue(reclined < lowering && lowering < upright)
        compose.mainClock.advanceTimeBy(960L)
        assertEquals(reclined, headX(), 1f)

        val coder = peer.copy(activity = PassengerActivity.CODE)
        compose.runOnIdle { room.value = PassengerSyncState.Active(snapshot(listOf(coder))) }
        compose.mainClock.advanceTimeBy(64L)
        val laptop = compose.onNodeWithText(coder.activity.label)
        // 先合上手里的书，再坐直，最后展开电脑桌。
        assertEquals(reclined, laptop.fetchSemanticsNode().boundsInRoot.center.x, 1f)
        compose.mainClock.advanceTimeBy(1_600L)
        assertEquals(upright, laptop.fetchSemanticsNode().boundsInRoot.center.x, 1f)
        compose.runOnIdle { motion.advance(120_000L) }
        compose.mainClock.advanceTimeBy(2_400L)
        assertEquals(upright, laptop.fetchSemanticsNode().boundsInRoot.center.x, 1f)
        assertTrue(motion.reclining.isEmpty())

        // 重新阅读时，先合盖拿走电脑、收回桌板，再允许人物和椅背后仰。
        compose.runOnIdle { room.value = PassengerSyncState.Active(snapshot(listOf(peer))) }
        compose.mainClock.advanceTimeBy(320L)
        assertEquals(upright, headX(), 1f)
        compose.mainClock.advanceTimeBy(960L)
        assertEquals(upright, headX(), 1f)
        compose.mainClock.advanceTimeBy(2_100L)
        assertEquals(reclined, headX(), 1f)
    }

    @Test
    fun businessWindowSeatRemainsVisibleOnTheSingleSeatSideOfTheReturnTrain() {
        val coach = HsrCoachClass.BUSINESS
        showCarriage(
            listOf(peers.first().copy(seatClass = coach.seatClass)),
            dark = false, leftward = true, seatNumber = "02A", coach = coach,
        )
        val pixels = compose.onNodeWithTag("carriage").captureToImage().toPixelMap()
        val scale = pixels.height / CABIN_HEIGHT
        val cabin = CarriageLayout(coach.rows, coach, leftward = true)
        val inset = carriageTopInset(with(compose.density) { scale.toDp() })
        val view = CarriageCamera(0f, Offset.Zero, wallZ = cabin.wallZ, topInset = inset)
        // 返程车头在左边，取空置的 01A 酒红色头枕侧翼。单座比二等座的近窗座更靠近过道。
        val x = cabin.width - cabin.rowXFromHead(0)
        val wing = view.point(x + 20f, -61f, cabin.lanes.last().z) * scale
        val color = pixels[wing.x.toInt(), wing.y.toInt()]
        assertTrue(color.red > color.green + 0.2f)
    }

    @Test
    fun diagonalDragHoldsUntilDraggedCloseToSideView() {
        compose.mainClock.autoAdvance = false
        showCarriage(peers, reduced = false)
        val cabin = compose.onNodeWithTag("carriage")
        val rear = compose.onNodeWithText(ordered(peers)[3].activity.label)
        val front = compose.onNodeWithText(ordered(peers)[2].activity.label)
        fun rearCenter() = rear.fetchSemanticsNode().boundsInRoot.center
        fun separation() = front.fetchSemanticsNode().boundsInRoot.center - rearCenter()
        compose.mainClock.advanceTimeBy(150)
        val origin = rearCenter()
        val restingGap = separation()
        // 01 排就在车头，先拖向车尾一侧，再从车厢中部反向观察。
        for (dx in listOf(1, -1)) {
            val before = rearCenter()
            cabin.performTouchInput {
                down(center)
                moveTo(center + Offset(dx * width * 0.26f, height * 0.33f), delayMillis = 160)
            }
            compose.mainClock.advanceTimeBy(150)
            val during = rearCenter()
            val gap = separation()

            assertTrue("Reveal the back row: $restingGap -> $gap", gap.y > restingGap.y * 1.32f)
            assertTrue("Horizontal parallax: $restingGap -> $gap", (gap.x - restingGap.x) * dx > 1f)
            assertTrue("Panning horizontally: $before -> $during", (during.x - before.x) * dx > 1f)
            cabin.performTouchInput {
                advanceEventTime(200)
                up()
            }
            compose.mainClock.advanceTimeBy(1250)
            assertEquals(during.x, rearCenter().x, 2f)
            assertEquals(during.y, rearCenter().y, 2f)
            assertEquals(gap.x, separation().x, 2f)
            assertEquals(gap.y, separation().y, 2f)

            // 反向拖到距离原点约 7% 面板高度，松手吸附到侧视，横向滚动仍保留。
            cabin.performTouchInput {
                down(center)
                moveTo(center - Offset(dx * width * 0.26f, height * 0.26f), delayMillis = 160)
            }
            compose.mainClock.advanceTimeBy(64)
            val near = separation()
            cabin.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(550)
            assertTrue("Snap should finish moving the camera: $near -> ${separation()}", near != separation())
            assertEquals(origin.y, rearCenter().y, 2f)
            assertEquals(restingGap.x, separation().x, 2f)
            assertEquals(restingGap.y, separation().y, 2f)
        }
    }

    @Test
    fun orbitStopsAtSideViewAndStillTurnsBothWaysWhenRaised() {
        val center = CarriageOrbit()
        assertEquals(center, center.drag(Offset(1.3f, 0f)))
        val tilted = center.drag(Offset(0.4f, 0.6f))
        assertEquals(tilted, tilted.drag(Offset(-1.3f, 0f)))
        assertFalse(center.drag(Offset(0f, 0.25f)).nearSideView)
        fun view(pose: CarriageOrbit) = CarriageCamera(200f, pose.tilt, pose.lift)
        val up = view(center.drag(Offset(0f, -0.7f)))
        val down = view(center.drag(Offset(0f, 0.7f)))
        fun gap(camera: CarriageCamera) =
            camera.point(200f, -45f, NEAR_Z).y - camera.point(200f, -45f, REAR_Z).y
        assertEquals(gap(view(CarriageOrbit())), gap(up), 0.001f)
        assertTrue(gap(down) > gap(up) * 3f)
        // 两端都不积累超出边界的位移，横向转满后反拖也立即生效。
        val full = center.drag(Offset(1.3f, 1.8f))
        val reversed = full.drag(Offset(-0.1f, -0.02f))
        assertTrue(reversed.tilt.x < full.tilt.x)
        assertTrue(reversed.lift < full.lift)
        val parallel = reversed.drag(Offset(0f, -2f))
        assertEquals(0f, parallel.tilt.y, 0.001f)
        assertEquals(0f, parallel.lift, 0.001f)
        assertTrue(parallel.drag(Offset(0f, 0.3f)).lift > 0f)
        // 同一个座椅的前后两个角在左右转动时互换左右顺序，俯视时露出顶面。
        for (sign in listOf(-1f, 1f)) {
            val camera = view(center.drag(Offset(sign, 0.8f)))
            val across = camera.point(200f, -22f, NEAR_Z + 20f) - camera.point(200f, -22f, NEAR_Z - 20f)
            // 为容纳 5 列座位，俯视时会自动拉远，按相机缩放还原水平视差。
            assertTrue(across.x * sign / camera.zoom > 10f)
            assertTrue(across.y > 12f)
        }
    }

    @Test
    fun horizontalSwipesPanWithoutTurningTheRaisedCamera() {
        lateinit var readAngle: () -> CarriageOrbit
        lateinit var readTravel: () -> Float
        val cabin = CarriageLayout(12, HsrCoachClass.SECOND)
        val palette = CarriagePalette(androidx.compose.material3.darkColorScheme())
        compose.setContent {
            CarriageViewport(
                cabin, palette, reduceMotion = true,
                modifier = Modifier.width(350.dp).testTag("viewport"),
                onInspecting = {}, ownColumn = 6, counter = {},
            ) { angle, travel, _, _ ->
                readAngle = angle
                readTravel = travel
            }
        }
        val view = compose.onNodeWithTag("viewport")
        view.performTouchInput {
            down(center)
            moveTo(center + Offset(-0.12f * width, 0.28f * height))
            up()
        }
        val tilted = compose.runOnIdle { readAngle() }
        val start = compose.runOnIdle { readTravel() }
        assertTrue(tilted.lift > 0.5f && tilted.tilt.x < 0f)
        view.performTouchInput {
            down(center)
            moveTo(center + Offset(-width * 0.22f, height * 0.04f))
            moveTo(center + Offset(-width * 0.36f, height * 0.02f))
            up()
        }
        val after = compose.runOnIdle { readTravel() }
        assertTrue(after > start)
        assertEquals(tilted, compose.runOnIdle { readAngle() })
        view.performTouchInput { swipeRight() }
        assertTrue(compose.runOnIdle { readTravel() } < after)
        assertEquals(tilted, compose.runOnIdle { readAngle() })
    }

    @Test
    fun upwardDragClosesTheViewEvenAfterPanningAndStopsAtParallel() {
        compose.mainClock.autoAdvance = false
        showCarriage(peers, reduced = false)
        val cabin = compose.onNodeWithTag("carriage")
        val front = compose.onNodeWithText(ordered(peers)[2].activity.label)
        val back = compose.onNodeWithText(ordered(peers)[3].activity.label)
        fun gap() = front.fetchSemanticsNode().boundsInRoot.center - back.fetchSemanticsNode().boundsInRoot.center
        fun move(x: Float, y: Float): Offset {
            cabin.performTouchInput { moveTo(center + Offset(x * width, y * height), delayMillis = 80) }
            compose.mainClock.advanceTimeBy(80)
            return gap()
        }
        compose.mainClock.advanceTimeBy(150)
        val rest = gap()
        cabin.performTouchInput { down(center) }
        val left = move(-0.3f, 0f)
        assertEquals(rest.x, left.x, 6f)
        val down = move(-0.3f, 0.3f)
        assertTrue(down.y > rest.y * 1.8f)
        val halfway = move(-0.3f, 0.15f)
        assertTrue(halfway.y < down.y - 8f && halfway.y > rest.y + 8f)
        val parallel = move(-0.3f, 0f)
        assertEquals(rest.y, parallel.y, 2f)
        val overshoot = move(-0.3f, -0.3f)
        assertEquals(parallel.y, overshoot.y, 1f)
        cabin.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1400)
        assertEquals(rest.y, gap().y, 1f)
        cabin.performTouchInput { down(center) }
        move(0.16f, 0.3f)
        val right = move(0.36f, 0.3f)
        assertTrue(right.x > rest.x + 10f)
        assertTrue(right.y > rest.y * 1.8f)
        cabin.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1600)
        assertEquals(right.x, gap().x, 2f)
        assertEquals(right.y, gap().y, 2f)
        cabin.performTouchInput { down(center) }
        val returned = move(0f, -0.4f)
        assertEquals(rest.y, returned.y, 2f)
        cabin.performTouchInput { up() }
    }

    @Test
    fun reducedMotionHoldsTheAngleAndSnapsWithoutAnimationOnReturnTrain() {
        showCarriage(peers, reduced = true, leftward = true)
        val cabin = compose.onNodeWithTag("carriage")
        val front = compose.onNodeWithText(ordered(peers)[3].activity.label)
        val back = compose.onNodeWithText(ordered(peers)[2].activity.label)
        fun gap() = front.fetchSemanticsNode().boundsInRoot.center - back.fetchSemanticsNode().boundsInRoot.center
        val side = gap()
        cabin.performTouchInput {
            down(center)
            moveTo(center + Offset(width * 0.2f, height * 0.28f))
            up()
        }
        val held = gap()
        assertTrue(held.y > side.y * 1.5f)
        cabin.performTouchInput { down(center); up() }
        assertEquals(held, gap())
        cabin.performTouchInput {
            down(center)
            moveTo(center - Offset(width * 0.18f, height * 0.23f))
            up()
        }
        assertEquals(side.x, gap().x, 2f)
        assertEquals(side.y, gap().y, 2f)
    }

    @Test
    fun firstTicketRowFacesTheHeadInBothDirectionsAndBothViewports() {
        val reversed = mutableStateOf(false)
        val wide = mutableStateOf(false)
        val seat = mutableStateOf("01A")
        val passenger = peers.first()
        val sync = PassengerSyncState.Active(snapshot(listOf(passenger)))
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    FocusCarriageDiorama(
                        syncState = sync, isDwelling = false, isRunning = true,
                        weather = null, isNight = false, onNavigateToAuth = {}, onRetry = {},
                        seatNumber = seat.value, landscape = wide.value, leftward = reversed.value,
                        modifier = Modifier.width(350.dp).then(if (wide.value) Modifier.height(140.dp) else Modifier)
                            .testTag("cabin"),
                    )
                }
            }
        }
        fun position(ticket: String): Float {
            compose.runOnIdle { seat.value = ticket }
            val frame = compose.onNodeWithTag("cabin").fetchSemanticsNode().boundsInRoot
            val label = compose.onNodeWithText(passenger.activity.label)
                .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(frame.contains(label.center))
            return (label.center.x - frame.left) / frame.width
        }
        for (landscape in listOf(false, true)) for (leftward in listOf(false, true)) {
            compose.runOnIdle {
                wide.value = landscape
                reversed.value = leftward
            }
            val first = position("01A")
            val last = position("05A")
            assertTrue("wide=$landscape leftward=$leftward 01A=$first 05A=$last",
                if (leftward) last - first > 0.2f else first - last > 0.2f)
        }
    }

    @Test
    fun returnJourneyFlipsTheCarriageAndScrollDirection() {
        val west = com.hsr.railfocus.domain.model.Station.DEFAULT
        val east = west.copy(lng = west.lng + 2)
        val outbound = FocusSessionUiState(startStation = west, endStation = east)
        val inbound = outbound.copy(startStation = east, endStation = west)
        assertFalse(outbound.isCarriageLeftward)
        assertTrue(inbound.isCarriageLeftward)
        val passengers = fullCoach()
        val seats = ordered(passengers)
        showCarriage(passengers, leftward = inbound.isCarriageLeftward)
        val cabin = compose.onNodeWithTag("carriage")
        val self = passengerLabel(passengers.first())
        val next = passengerLabel(seats[5])
        assertTrue(self.fetchSemanticsNode().boundsInRoot.center.x < next.fetchSemanticsNode().boundsInRoot.center.x)
        cabin.performTouchInput { swipeLeft() }
        passengerLabel(seats.last()).assertIsDisplayed()
        cabin.performTouchInput { swipeRight() }
        self.assertIsDisplayed()
    }

    @Test
    fun propsStayClearOfTheSeatAheadAtTheEdgesOfTheOrbit() {
        // 分别渲染乘客和相邻座椅的轮廓。两者分层后即使遮挡看不出来，也能找到交叠像素。
        fun mask(draw: DrawScope.() -> Unit): IntArray {
            val image = ImageBitmap(240, 240)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(240f, 240f), draw)
            return IntArray(240 * 240).also { image.asAndroidBitmap().getPixels(it, 0, 240, 0, 0, 240, 240) }
        }
        for (coach in HsrCoachClass.entries) for (sign in listOf(-1f, 1f)) {
            val palette = CarriagePalette(androidx.compose.material3.darkColorScheme(), coach = coach)
            val cabin = CarriageLayout(coach.rows, coach)
            val lane = cabin.lanes.last()
            val pitch = coach.landscapePitch.start
            val business = coach == HsrCoachClass.BUSINESS
            val reclines = if (business) listOf(0f, 0.5f, 1f) else listOf(0f)
            for (tilt in listOf(0f, 0.5f, 1f)) for (recline in reclines) {
                val view = CarriageCamera(
                    220f, Offset(sign, tilt), viewWidth = 440f, wallZ = cabin.wallZ, seatBackTrays = !business,
                )
                val x = 220f + sign * 205f - pitch * 0.5f
                val center = view.point(x + pitch * 0.5f, -40f, lane.z)
                fun silhouette(draw: DrawScope.() -> Unit) = mask {
                    scale(2f, 2f, Offset.Zero) { translate(60f - center.x, 60f - center.y, draw) }
                }
                val seat = silhouette {
                    val chair = model(view, x + pitch, 0f, lane.z, view.figureScale, depthScale = lane.depthScale)
                    chair.drawSeat(palette, false, recline = recline)
                    chair.drawArmrest(palette)
                }
                assertTrue(seat.any { it != 0 })
                val position = CarriagePosition(x, lane.z, lane.scale, SpiritPose.SEATED)
                for (activity in PassengerActivity.entries) {
                    val peer = peers.first().copy(activity = activity, seatClass = coach.seatClass)
                    val passenger = silhouette {
                        val chair = if (activity.requiresUprightSeat) {
                            model(view, x, 0f, lane.z, view.figureScale, depthScale = lane.depthScale)
                        } else null
                        // 普通座按返程顺序将物品直接画在乘客层，避免把与前排相连的转轴算作碰撞。
                        val tray = chair?.let {
                            SeatTrayTable(
                                it, palette, 1f, leftward = !business,
                                seatBackPitch = if (business) null else pitch / view.figureScale,
                            )
                        }
                        drawPassenger(view, peer, position, 0L, true, recline = if (tray == null) recline else 0f, tray = tray)
                        if (business) chair?.drawArmrest(palette, tray = tray)
                    }
                    assertTrue(passenger.any { it != 0 })
                    assertFalse("Collision in $coach at $sign, $tilt, $recline with $activity", seat.indices.any { i ->
                        seat[i] ushr 24 > 64 && passenger[i] ushr 24 > 64
                    })
                }
            }
        }
    }

    private fun passengerFrame(
        time: Long,
        pose: SpiritPose = SpiritPose.SEATED,
        reduced: Boolean = false,
        recline: Float = 0f,
    ): android.graphics.Bitmap {
        val camera = CarriageCamera(64f, Offset.Zero)
        val peer = peers.first { it.activity == PassengerActivity.MUSIC }
        val image = ImageBitmap(128, 128)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(128f, 128f)) {
            translate(0f, -116f) {
                val position = CarriagePosition(64f, NEAR_Z, 1f, pose)
                drawPassenger(camera, peer, position, 0L, reduced, time, recline = recline)
            }
        }
        return image.asAndroidBitmap()
    }

    @Test
    fun recliningMovesTheHeadBackAndFeetForwardOnlyWhileSeated() {
        val upright = passengerFrame(0L, reduced = true)
        val reclined = passengerFrame(0L, reduced = true, recline = 1f)
        fun android.graphics.Bitmap.occupies(xs: IntRange) =
            xs.any { x -> (0 until height).any { y -> getPixel(x, y) ushr 24 > 128 } }
        for (edge in listOf(0..31, 95..127)) {
            assertFalse(upright.occupies(edge))
            assertTrue(reclined.occupies(edge))
        }
        val walking = passengerFrame(0L, SpiritPose.WALKING)
        assertTrue(walking.sameAs(passengerFrame(0L, SpiritPose.WALKING, recline = 1f)))
    }

    @Test
    fun onlySeatedPassengersWithMotionEnabledLookAround() {
        val peer = peers.first { it.activity == PassengerActivity.MUSIC }
        val seed = peer.sessionId.hashCode() and Int.MAX_VALUE
        val times = 0L until 7_200_000L step 100L
        val rest = times.first { passengerHeadYaw(seed, it) == RESTING_HEAD_YAW && passengerHeadSway(seed, it) == 0f }
        val sway = times.first { passengerHeadYaw(seed, it) == RESTING_HEAD_YAW && passengerHeadSway(seed, it) > 0.6f }
        val left = times.first { passengerHeadYaw(seed, it) < 0.55f }
        val right = times.first { passengerHeadYaw(seed, it) > 1.25f }
        fun frame(time: Long, pose: SpiritPose = SpiritPose.SEATED, reduced: Boolean = false) =
            passengerFrame(time, pose, reduced)
        val still = frame(rest)
        assertFalse(still.sameAs(frame(sway)))
        assertTrue(frame(rest, reduced = true).sameAs(frame(sway, reduced = true)))
        assertTrue(frame(rest, SpiritPose.WALKING).sameAs(frame(sway, SpiritPose.WALKING)))
        assertFalse(still.sameAs(frame(left)))
        assertFalse(still.sameAs(frame(right)))
        assertFalse(frame(left).sameAs(frame(right)))
        assertTrue(frame(left, reduced = true).sameAs(frame(right, reduced = true)))
        assertTrue(frame(left, SpiritPose.WALKING).sameAs(frame(right, SpiritPose.WALKING)))
    }

    @Test
    fun activityPropsChangeIndependentlyOfBlinkingAndBreathing() {
        fun frame(activity: PassengerActivity, time: Long): android.graphics.Bitmap {
            val image = ImageBitmap(128, 128)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(128f, 128f)) {
                scale(4f, 4f, Offset.Zero) {
                    model(CarriageCamera(16f, Offset.Zero), 0f, -224f, 0f, 1f)
                        .drawActivity(activity, SpiritBody.GREEN, time)
                }
            }
            return image.asAndroidBitmap()
        }
        for (activity in PassengerActivity.entries) {
            assertFalse(activity.name, frame(activity, 0L).sameAs(frame(activity, 3790L)))
        }
    }

    @Test
    fun reducedMotionStillAllowsScrollingToLastSeatAndBack() {
        val passengers = fullCoach()
        val last = passengerLabel(ordered(passengers).last())
        showCarriage(passengers, dark = false)
        val cabin = compose.onNodeWithTag("carriage")
        val still = cabin.captureToImage().asAndroidBitmap()
        compose.mainClock.advanceTimeBy(550)
        assertTrue(still.sameAs(cabin.captureToImage().asAndroidBitmap()))
        cabin.performTouchInput { swipeRight() }
        last.assertIsDisplayed()

        cabin.performTouchInput { swipeLeft() }
        passengerLabel(passengers.first()).assertIsDisplayed()
    }
}
