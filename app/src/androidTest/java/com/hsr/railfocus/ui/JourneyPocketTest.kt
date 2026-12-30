package com.hsr.railfocus.ui

import android.graphics.Bitmap
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.FrequentFlyerState
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.history.TrainSeries
import com.hsr.railfocus.ui.history.TrainTicketModel
import com.hsr.railfocus.ui.home.components.HomePanelSheet
import com.hsr.railfocus.ui.home.components.MyJourneysContent
import com.hsr.railfocus.ui.passport.ChinaProvinceMapPage
import com.hsr.railfocus.ui.passport.PassportPageTurn
import com.hsr.railfocus.ui.passport.passportSheet
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JourneyPocketTest {
    private val appName = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.app_name)

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun halfwayThroughTurnOuterEdgeIsStraightAndBothCornersLift() {
        val turn = PassportPageTurn(0, 1).apply { progress = 0.5f }
        compose.setContent {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(200.dp, 300.dp).testTag("spread")
                        .background(Color.Blue).padding(vertical = 20.dp),
                ) {
                    Box(Modifier.fillMaxSize().passportSheet(turn).background(Color.Red))
                }
            }
        }
        val pixels = compose.onNodeWithTag("spread").captureToImage().toPixelMap()
        fun onPaper(x: Float, y: Float): Boolean {
            val point = pixels[(x * pixels.width).toInt(), (y * pixels.height).toInt()]
            return point.red > point.blue
        }
        for (y in listOf(0.15f, 0.5f, 0.85f)) {
            assertTrue(onPaper(0.48f, y) && !onPaper(0.52f, y))
        }
        for (y in listOf(0.04f, 0.96f)) {
            assertTrue(!onPaper(0.06f, y) && onPaper(0.40f, y))
        }
    }

    @Test
    fun turningBackLiftsTheLeftSheetBeforeShowingItsFront() {
        val turn = PassportPageTurn(1, 0)
        compose.setContent {
            Box(
                Modifier.size(300.dp).testTag("book").background(Color.Blue)
                    .padding(start = 100.dp, top = 20.dp, bottom = 20.dp),
            ) {
                Box(Modifier.fillMaxSize().passportSheet(turn).background(Color.Red))
            }
        }
        val book = compose.onNodeWithTag("book")
        fun sample(progress: Float, x: Int): Color {
            compose.runOnIdle { turn.progress = progress }
            val pixels = book.captureToImage().toPixelMap()
            return pixels[with(compose.density) { x.dp.roundToPx() }, pixels.height / 2]
        }
        // 装订线在 100dp。纸背先离开左边，越过装订线才看得见红色正面。
        assertTrue(sample(0f, 60).green > 0.7f)
        assertTrue(sample(0.2f, 60).blue > 0.9f)
        assertTrue(sample(0.2f, 95).green > 0.55f)
        assertTrue(sample(0.2f, 130).red < 0.3f)
        assertTrue(sample(0.5f, 130).red > 0.7f)
        assertTrue(sample(1f, 275).red > 0.9f)
    }

    private lateinit var backDispatcher: OnBackPressedDispatcher

    private fun sampleTickets(count: Int, destinations: List<Station> = emptyList()): List<TrainTicketModel> {
        val start = Station(id = "台州西", name = "台州西", province = "浙江省", city = "台州")
        val end = Station(id = "乐清东", name = "乐清东", province = "浙江省", city = "温州")
        val date = LocalDate.of(2026, 12, 22)
        val dateFormat = DateTimeFormatter.ofPattern("yyyy年MM月dd日")
        return List(count) { index ->
            val from = if (index == 1) end else start
            val to = destinations.getOrNull(index) ?: if (index == 1) start else end
            val completed = destinations.isNotEmpty() || index != 2
            TrainTicketModel(
                record = JourneyRecord(
                    id = "ticket-$index",
                    startStation = from,
                    endStation = to,
                    plannedDurationMin = 30,
                    actualDurationMin = 30,
                    path = PathResult(listOf(from, to), 30, 72.0, emptyList()),
                    createdAt = 1797955200000L,
                ),
                ticketDate = date.minusDays(index.toLong()).format(dateFormat),
                departureTime = "12:00",
                arrivalTime = "12:30",
                trainNumber = "D${266 + index}",
                trainSeries = if (index == 2) TrainSeries.C_SERIES else TrainSeries.D_SERIES,
                seatInfo = "11车13A号",
                seatClass = "二等座",
                focusMinutes = 30,
                plannedMinutes = 30,
                stationCount = 2,
                isCompleted = completed,
                completionStatus = if (completed) "已完成" else "已退票",
                focusState = "专注达成",
            )
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun firstDrawerFrameIncludesTheLatestTicket() {
        val tickets = sampleTickets(12)
        val history = HistoryUiState(isLoading = false, tickets = tickets, filteredTickets = tickets)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    val sheet = rememberModalBottomSheetState()
                    val scope = rememberCoroutineScope()
                    HomePanelSheet(sheet, onDismiss = {}, origin = Rect(20f, 120f, 180f, 240f)) {
                        MyJourneysContent(
                            uiState = history,
                            onSettingsClick = {},
                            onFocusTypeSettingsClick = {},
                            onStatusFilter = {},
                            onFocusTypeFilter = {},
                            onSortOrder = {},
                            isSheetOpening = sheet.currentValue == SheetValue.Hidden,
                            onUnfoldWallet = { scope.launch { sheet.expand() } },
                        )
                    }
                }
            }
        }
        val settings = compose.onNodeWithContentDescription("设置")
        for (frame in 1..30) {
            compose.mainClock.advanceTimeByFrame()
            if (settings.isDisplayed()) break
        }
        settings.assertIsDisplayed()
        // The very first drawer frame has one actionable physical wallet.
        compose.onNodeWithContentDescription("展开旅行钱包").assertHasClickAction()
        compose.onNodeWithContentDescription("车票夹").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(700)
        compose.onNodeWithContentDescription("展开旅行钱包").performClick()
        compose.mainClock.advanceTimeBy(900)
        compose.onNodeWithContentDescription("车票夹").assertIsDisplayed()
        compose.onNodeWithText("枚城市印章", substring = true).assertIsDisplayed()
    }

    private fun showJourneys(
        count: Int,
        dark: Boolean,
        reduceMotion: Boolean = false,
        filteredOut: Int = 0,
        destinations: List<Station> = emptyList(),
        isSheetOpening: () -> Boolean = { false },
        collectionSize: () -> Int = { count },
        flyer: FrequentFlyerState = FrequentFlyerState(),
        expanded: Boolean = true,
        frame: Modifier = Modifier,
        fontScale: Float? = null,
    ) {
        val tickets = sampleTickets(count, destinations)
        compose.setContent {
            RailFocusTheme(darkTheme = dark) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalReduceMotion provides reduceMotion,
                    LocalDensity provides Density(density.density, fontScale ?: density.fontScale)) {
                    backDispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
                    val collection = tickets.take(collectionSize())
                    MyJourneysContent(
                        uiState = HistoryUiState(
                            isLoading = false,
                            tickets = collection,
                            filteredTickets = collection.drop(filteredOut),
                        ),
                        frequentFlyer = flyer,
                        onSettingsClick = {},
                        onFocusTypeSettingsClick = {},
                        onStatusFilter = {},
                        onFocusTypeFilter = {},
                        onSortOrder = {},
                        isSheetOpening = isSheetOpening(),
                        modifier = frame
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .systemBarsPadding(),
                    )
                }
            }
        }
        if (!isSheetOpening() && expanded) {
            compose.onNodeWithContentDescription("展开旅行钱包").performClick()
            compose.onNodeWithText("枚城市印章", substring = true).performScrollTo()
        }
    }

    @Test
    fun openingShowsTheTicketPocketWithTheHeaderBeforePreparingThePassport() {
        val opening = mutableStateOf(true)
        showJourneys(count = 3, dark = false, isSheetOpening = { opening.value })
        compose.onNodeWithText("我的").assertDoesNotExist()
        val settings = compose.onNodeWithContentDescription("设置").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val scenes = compose.onNodeWithText("专注场景管理").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(scenes.right < settings.left)
        assertEquals(settings.center.y, scenes.center.y, 1f)
        compose.onNodeWithContentDescription("展开旅行钱包").assertIsDisplayed()
        compose.onNodeWithContentDescription("车票夹").assertDoesNotExist()
        compose.onNodeWithText("枚城市印章", substring = true).assertDoesNotExist()
        compose.runOnIdle { opening.value = false }
        compose.onNodeWithContentDescription("展开旅行钱包").performClick()
        compose.onNodeWithText("枚城市印章", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        compose.onNodeWithText("D266").assertIsDisplayed()
        compose.onNodeWithTag("ticket-stack-pager").performTouchInput { swipeUp() }
        compose.onNodeWithText("D267").assertIsDisplayed()
    }

    private fun tapOutsideBook(y: Float = 0.08f) {
        compose.onNode(isDialog()).performTouchInput { click(Offset(width * 0.5f, height * y)) }
    }

    private fun closeBookAndReturnToPocket() {
        tapOutsideBook()
        compose.onNodeWithText(appName).assertIsDisplayed()
        compose.onNode(isDialog()).assertIsDisplayed()
        tapOutsideBook(y = 0.92f)
        compose.onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    fun tapsInsideTheOpenBookDoNotCloseItAndBlankTapsCloseOneStepAtATime() {
        showJourneys(count = 3, dark = false)
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        compose.onNodeWithText(appName).performClick()
        val book = compose.onNode(isDialog())
        book.performTouchInput { click(Offset(width * 0.5f, height * 0.25f)) }
        compose.onNodeWithText("中国铁路足迹").assertIsDisplayed()
        tapOutsideBook()
        val cover = compose.onNodeWithText(appName).assertIsDisplayed()
        cover.performClick()
        compose.onNodeWithText("中国铁路足迹").assertIsDisplayed()
        closeBookAndReturnToPocket()
    }

    @Test
    fun bothPocketsRemainUsableWithReducedMotion() {
        showJourneys(count = 2, dark = false, reduceMotion = true)
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        compose.onNodeWithTag("ticket-stack-pager").performTouchInput { swipeUp() }
        compose.onNodeWithText("D267").assertIsDisplayed()
        compose.onNodeWithText("收起").performClick()
        compose.onNodeWithText("枚城市印章", substring = true).performScrollTo().performClick()
        compose.onNodeWithText(appName).performClick()
        closeBookAndReturnToPocket()
    }

    @Test
    fun onlyTheMapShowsTheDigitalCoverToTheLeftOfBinding() {
        val stops = listOf("台州", "温州", "宁波", "杭州", "绍兴", "金华").map { city ->
            Station(id = city, name = city, city = city, province = "浙江省")
        }
        showJourneys(count = stops.size, dark = true, reduceMotion = true, destinations = stops)
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        compose.onNodeWithText(appName).performClick()
        val book = compose.onNode(isDialog())
        fun assertLeftPage(page: Int) {
            compose.onNodeWithText("P.0$page / 03").assertIsDisplayed()
            val pixels = book.captureToImage().toPixelMap()
            val x = with(compose.density) { 2.dp.roundToPx() }
            val color = pixels[x, pixels.height / 2]
            // Modern digital facing leaf remains neutral on every page, not
            // the old dark leather endpaper or simulated warm stock.
            assertTrue("digital leaf=$color", color.red > 0.75f && color.green > 0.75f && color.blue > 0.75f)
        }
        assertLeftPage(1)
        for (page in 2..3) {
            book.performTouchInput { swipeLeft(startX = width * 0.7f, endX = width * 0.3f) }
            assertLeftPage(page)
        }
        for (page in 2 downTo 1) {
            book.performTouchInput { swipeRight(startX = width * 0.3f, endX = width * 0.7f) }
            assertLeftPage(page)
        }
    }

    @Test
    fun swipeCoverOpenThenSwipeMapBackAndReopen() {
        showJourneys(count = 3, dark = false)
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        val cover = compose.onNodeWithText(appName)
        cover.performTouchInput {
            swipeLeft(startX = width * 0.7f, endX = width * 0.55f, durationMillis = 600)
        }
        cover.assertIsDisplayed()
        cover.performTouchInput { swipeLeft(startX = width * 0.85f, endX = width * 0.15f) }
        compose.onNodeWithText("中国铁路足迹").assertIsDisplayed()
        compose.onNode(isDialog()).performTouchInput { swipeRight(startX = width * 0.2f, endX = width * 0.8f) }
        cover.assertIsDisplayed()
        cover.performTouchInput { swipeLeft(startX = width * 0.8f, endX = width * 0.2f) }
        compose.onNode(isDialog()).performTouchInput { swipeLeft(startX = width * 0.8f, endX = width * 0.2f) }
        compose.onNodeWithText("城市纪念印章", substring = true).assertIsDisplayed()
    }

    @Test
    fun floatingCoverKeepsItsBoundsUntilReleased() {
        showJourneys(count = 3, dark = true)
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        val cover = compose.onNodeWithText(appName)
        cover.assertIsDisplayed()
        val before = cover.fetchSemanticsNode().boundsInRoot
        val corner = cover.fetchSemanticsNode().positionInRoot
        assertEquals(before.left, corner.x, 1f)
        assertEquals(before.top, corner.y, 1f)
        cover.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(180)
        val held = cover.fetchSemanticsNode().boundsInRoot
        cover.performTouchInput { up() }
        compose.onNodeWithText("中国铁路足迹").assertIsDisplayed()
        assertEquals(before, held)
    }

    @Test
    fun cancellingPredictiveBackRestoresTheLiftedTicket() {
        showJourneys(count = 4, dark = false)
        val pocket = compose.onNodeWithContentDescription("车票夹").performScrollTo()
        val original = compose.onNodeWithTag("ticket-pocket-front", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        pocket.performClick()
        compose.onNodeWithText("D266").performClick()
        val ticket = compose.onNodeWithTag("ticket-lift-ticket-0", useUnmergedTree = true)
        val lifted = ticket.fetchSemanticsNode().boundsInRoot
        fun event(progress: Float) = BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT)
        compose.runOnIdle {
            backDispatcher.dispatchOnBackStarted(event(0f))
            backDispatcher.dispatchOnBackProgressed(event(0.65f))
        }
        compose.waitForIdle()
        val returning = ticket.fetchSemanticsNode().boundsInRoot.top
        // A centered ticket may sit below its real pocket anchor. The preview
        // must move toward that anchor rather than always moving downward.
        assertTrue("return preview must move the actual ticket", kotlin.math.abs(returning - lifted.top) > 1f)
        assertTrue("return preview advances toward original pocket: origin=${original.top}, lifted=${lifted.top}, returning=$returning", kotlin.math.abs(returning - original.top) <
            kotlin.math.abs(lifted.top - original.top) + 1f)
        compose.runOnIdle { backDispatcher.dispatchOnBackCancelled() }
        compose.onNodeWithText("收起").assertIsDisplayed()
        assertEquals(lifted.top, ticket.fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.runOnIdle { backDispatcher.onBackPressed() }
        compose.onNodeWithText("收起").assertDoesNotExist()
    }

    @Test
    fun ticketLiftIsTheExistingToggleAndExposesSelection() {
        showJourneys(count = 4, dark = false)
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        val first = compose.onNodeWithText("D266")
        compose.onNodeWithTag("ticket-lift-ticket-0", useUnmergedTree = true).assertIsNotSelected()
        captureOutsideFocus("ticket_rest")
        first.performClick()
        compose.onNodeWithTag("ticket-lift-ticket-0", useUnmergedTree = true).assertIsSelected()
        captureOutsideFocus("ticket_lifted")
        first.performClick()
        compose.onNodeWithTag("ticket-lift-ticket-0", useUnmergedTree = true).assertIsNotSelected()
    }

    private fun captureOutsideFocus(name: String, dialog: Boolean = false) {
        if (InstrumentationRegistry.getArguments().getString("captureShots") != "true") return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.externalCacheDir, "outside_focus_shots").apply { mkdirs() }
        val node = if (dialog) {
            val dialogs = compose.onAllNodes(isDialog())
            dialogs[dialogs.fetchSemanticsNodes().lastIndex]
        } else compose.onRoot()
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun ticketKeepsItsSizeWhileLeavingThePocketAndWhenLifted() {
        showJourneys(count = 4, dark = true)
        val first = compose.onNodeWithText("D266").performScrollTo()
        val closedWidth = first.fetchSemanticsNode().boundsInRoot.width
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(96)
        val duringWidth = first.fetchSemanticsNode().boundsInRoot.width
        captureOutsideFocus("wallet_ticket_open_mid")
        compose.mainClock.advanceTimeBy(272)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val openWidth = first.fetchSemanticsNode().boundsInRoot.width
        assertTrue("compact ticket must open to regular read size", openWidth > closedWidth * 1.2f)
        assertTrue("real intermediate width $duringWidth / $closedWidth / $openWidth",
            duringWidth > closedWidth * 0.9f && duringWidth < openWidth * 0.98f)
        captureOutsideFocus("wallet_rest")
        first.performClick()
        val liftedWidth = first.fetchSemanticsNode().boundsInRoot.width
        assertEquals(openWidth, liftedWidth, openWidth * 0.04f)
        captureOutsideFocus("wallet_pulled_ticket")
    }

    @Test
    fun ticketStackUsesAvailableViewportWithCountNextToPaper() {
        showJourneys(count = 3, dark = false)
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        val page = compose.onNodeWithTag("ticket-stack-pager").fetchSemanticsNode().boundsInRoot
        val card = compose.onNodeWithTag("ticket-lift-ticket-0").fetchSemanticsNode().boundsInRoot
        val count = compose.onNodeWithTag("ticket-stack-position").fetchSemanticsNode().boundsInRoot
        val center = (card.center.y - page.top) / page.height
        assertTrue("实际票面应在剩余画布的偏上视觉中心：$center", center in 0.40f..0.62f)
        assertTrue("票序计数应紧贴实际纸边，不再贴筛选栏", count.bottom < card.top && card.top - count.bottom < card.height * 0.32f)
        captureOutsideFocus("ticket_centered_light")
        compose.onNodeWithTag("ticket-stack-pager").performTouchInput { swipeUp() }
        compose.onNodeWithTag("ticket-stack-position").assert(hasText("2 / 3"))
        compose.onNodeWithText("D267").assertIsDisplayed()
        captureOutsideFocus("ticket_centered_second_light")
    }

    @Test
    fun ticketStackCompactWindowKeepsCountAndFieldsReachable() {
        showJourneys(count = 2, dark = true, reduceMotion = true,
            frame = Modifier.size(320.dp, 420.dp), fontScale = 1.4f)
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        compose.onNodeWithTag("ticket-stack-position").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("D266").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("12:30").performScrollTo().assertIsDisplayed()
        captureOutsideFocus("ticket_centered_compact_large_text")
        compose.onNodeWithTag("ticket-stack-pager").performTouchInput { swipeUp() }
        compose.onNodeWithTag("ticket-stack-position").performScrollTo().assert(hasText("2 / 2"))
        compose.onNodeWithText("D267").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun lastTicketRemainsTheActualForegroundAndNoSyntheticRearTicket() {
        showJourneys(count = 4, dark = false, reduceMotion = true)
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        val pager = compose.onNodeWithTag("ticket-stack-pager")
        repeat(3) { pager.performTouchInput { swipeUp() } }
        compose.onNodeWithTag("ticket-stack-position").assert(hasText("4 / 4"))
        compose.onNodeWithText("D269").assertIsDisplayed().performClick()
        compose.onNodeWithTag("ticket-lift-ticket-3", useUnmergedTree = true).assertIsSelected()
    }

    @Test
    fun ticketStackSwipesRealTicketsInOrderAndKeepsOneForeground() {
        showJourneys(count = 3, dark = true)
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        val pager = compose.onNodeWithTag("ticket-stack-pager")
        compose.onNodeWithText("D266").assertIsDisplayed()
        compose.onNodeWithText("D267").assertDoesNotExist()
        captureOutsideFocus("ticket_stack_first_dark")
        // User explicitly wants vertical flipping, not a horizontal rail.
        pager.performTouchInput { swipeLeft() }
        compose.onNodeWithTag("ticket-stack-position").assert(hasText("1 / 3"))
        pager.performTouchInput { swipeUp() }
        compose.onNodeWithTag("ticket-stack-position").assert(hasText("2 / 3"))
        compose.onNodeWithText("D267").assertIsDisplayed()
        compose.onNodeWithText("D266").assertDoesNotExist()
        captureOutsideFocus("ticket_stack_second_dark")
        pager.performTouchInput { swipeDown() }
        compose.onNodeWithText("D266").assertIsDisplayed()
    }

    @Test
    fun closingFromLaterTicketReturnsToSameWalletAndReopensFirstTicket() {
        showJourneys(count = 24, dark = true)
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        val pager = compose.onNodeWithTag("ticket-stack-pager")
        repeat(3) { pager.performTouchInput { swipeUp() } }
        compose.onNodeWithText("D269").assertIsDisplayed()
        compose.onNodeWithText("收起").performClick()
        compose.onNodeWithText("收起").assertDoesNotExist()
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        compose.onNodeWithText("D266").assertIsDisplayed()
        compose.onNodeWithTag("ticket-stack-position").assert(hasText("1 / 24"))
    }

    @Test
    fun blankMarginsCloseTheDeckButTicketsAndScrollingDoNot() {
        showJourneys(count = 12, dark = true)
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        compose.onNodeWithText("D266").performTouchInput { click(center) }
        compose.onNodeWithText("收起").assertIsDisplayed()
        compose.onRoot().performTouchInput {
            swipe(Offset(width * 0.01f, height * 0.8f), Offset(width * 0.01f, height * 0.35f), 380)
        }
        compose.onNodeWithText("收起").assertIsDisplayed()
        compose.onRoot().performTouchInput { click(Offset(width * 0.01f, height * 0.60f)) }
        compose.onNodeWithText("收起").assertDoesNotExist()
        compose.onNodeWithContentDescription("车票夹").assertIsDisplayed()
    }

    @Test
    fun choosingAFilterKeepsTheDeckOpen() {
        showJourneys(count = 1, dark = false)
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        compose.onNodeWithText("状态").performTouchInput { click(center) }
        compose.onNodeWithText("全部状态").performTouchInput { click(center) }
        compose.onNodeWithText("收起").assertIsDisplayed()
        compose.onNodeWithText("D266").assertIsDisplayed()
    }

    @Test
    fun blankHeaderAndEmptyFilterResultsBothCloseTheDeck() {
        showJourneys(count = 3, dark = false, filteredOut = 3, reduceMotion = true)
        val pocket = compose.onNodeWithContentDescription("车票夹")
        pocket.performClick()
        compose.onNodeWithText("未找到匹配旅程").assertIsDisplayed()
        compose.onRoot().performTouchInput { click(Offset(width * 0.5f, height * 0.77f)) }
        compose.onNodeWithText("收起").assertDoesNotExist()
        pocket.performClick()
        val button = compose.onNodeWithText("专注场景管理").fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput { click(Offset(button.left / 2, button.center.y)) }
        compose.onNodeWithText("收起").assertDoesNotExist()
    }

    @Test
    fun blankTapDuringOpeningReversesImmediately() {
        showJourneys(count = 3, dark = true)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(128)
        compose.onNodeWithText("收起").assertExists()
        compose.onRoot().performTouchInput { click(Offset(width * 0.01f, height * 0.60f)) }
        compose.mainClock.advanceTimeBy(176)
        compose.onNodeWithText("收起").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun systemBackFoldsFilteredTicketsInPlace() {
        showJourneys(count = 30, dark = false, filteredOut = 3)
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        val pager = compose.onNodeWithTag("ticket-stack-pager")
        repeat(2) { pager.performTouchInput { swipeUp() } }
        compose.onNodeWithText("D271").assertIsDisplayed()
        Espresso.pressBack()
        compose.onNodeWithText("收起").assertDoesNotExist()
        compose.onNodeWithText("D266").assertIsDisplayed()
    }

    @Test
    fun shortDragHoldsTheRigidSheetAndReturnsToTheSamePage() {
        showJourneys(count = 3, dark = true)
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        compose.onNodeWithText(appName).performClick()
        val book = compose.onNode(isDialog())
        val map = compose.onNodeWithText("中国铁路足迹")
        val stamps = compose.onNodeWithText("城市纪念印章", substring = true)
        val original = map.fetchSemanticsNode().id
        book.performTouchInput {
            down(Offset(width * 0.82f, height * 0.65f))
            moveTo(Offset(width * 0.68f, height * 0.65f), 100)
            moveTo(Offset(width * 0.63f, height * 0.65f), 100)
        }
        compose.mainClock.advanceTimeBy(600)
        stamps.assertExists()
        assertEquals(original, map.fetchSemanticsNode().id)
        book.performTouchInput {
            moveTo(Offset(width * 0.74f, height * 0.65f), 100)
            up()
        }
        stamps.assertDoesNotExist()
        assertEquals(original, map.assertIsDisplayed().fetchSemanticsNode().id)
    }

    @Test
    fun reopeningTheSameFiveCitiesKeepsTheSameRowGroups() {
        val stops = listOf(
            "宁波" to "浙江省", "苏州" to "江苏省", "香港" to "香港特别行政区",
            "大理" to "云南省", "武汉" to "湖北省",
        ).map { (name, province) -> Station(id = name, name = name, city = name, province = province) }
        showJourneys(count = stops.size, dark = false, reduceMotion = true, destinations = stops)

        fun openAndReadRows(): String {
            compose.onNodeWithText("枚城市印章", substring = true).performScrollTo().performClick()
            compose.onNodeWithText(appName).performClick()
            compose.onNode(isDialog()).performTouchInput { swipeLeft(startX = width * 0.7f, endX = width * 0.3f) }
            val centers = stops.map { stop ->
                compose.onNode(hasText(stop.city) and hasAnyAncestor(isDialog()))
                    .assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center.y
            }.sorted()
            val groups = mutableListOf(1)
            val span = centers.last() - centers.first()
            for ((a, b) in centers.zipWithNext()) {
                if (b - a > span * 0.20f) groups.add(1)
                else groups[groups.lastIndex]++
            }
            closeBookAndReturnToPocket()
            return groups.joinToString("")
        }

        val rows = List(3) { openAndReadRows() }
        assertEquals(1, rows.toSet().size)
    }

    @Test
    fun stampOpensCityDetailsNearThePageMargin() {
        showJourneys(count = 3, dark = false, reduceMotion = true)
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        compose.onNodeWithText(appName).performClick()
        compose.onNode(isDialog()).performTouchInput { swipeLeft(startX = width * 0.7f, endX = width * 0.3f) }
        compose.onNode(hasText("温州") and hasAnyAncestor(isDialog())).performTouchInput {
            click(Offset(width * 0.12f, height * 0.5f))
        }
        compose.onNodeWithText("温州 · 瓯江孤屿").assertIsDisplayed()
        captureOutsideFocus("passport_stamp_details", dialog = true)
    }

    @Test
    fun returningToTheSameSheetRestoresItsInkAndPaperPattern() {
        val stops = listOf("台州", "温州", "宁波", "杭州", "绍兴", "金华").map { city ->
            Station(id = city, name = city, city = city, province = "浙江省")
        }
        showJourneys(count = stops.size, dark = false, reduceMotion = true, destinations = stops)
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        compose.onNodeWithText(appName).performClick()
        compose.onNodeWithContentDescription("下一页").performClick()
        val sheet = compose.onNode(isDialog())
        compose.onNodeWithText("P.02 / 03").assertIsDisplayed()
        val before = sheet.captureToImage().toPixelMap()
        compose.onNodeWithContentDescription("下一页").performClick()
        compose.onNodeWithText("P.03 / 03").assertIsDisplayed()
        val other = sheet.captureToImage().toPixelMap()
        compose.onNodeWithContentDescription("上一页").performClick()
        compose.onNodeWithText("P.02 / 03").assertIsDisplayed()
        val after = sheet.captureToImage().toPixelMap()
        var changed = 0
        var restored = 0
        var samples = 0
        // 只比较书页中央的印章区域，避开状态栏和左右两侧的翻页按钮。
        for (y in before.height / 3 until before.height * 2 / 3 step 5) {
            for (x in before.width / 4 until before.width * 3 / 4 step 5) {
                samples++
                if (before[x, y] != other[x, y]) changed++
                if (before[x, y] == after[x, y]) restored++
            }
        }
        assertTrue("changed=$changed/$samples", changed > samples / 5)
        assertTrue("restored=$restored/$samples", restored >= samples * 0.99f)
    }

    @Test
    fun shortMapPageFitsBetweenSummaryAndProvinceButtons() {
        compose.setContent {
            RailFocusTheme {
                ChinaProvinceMapPage(
                    pageNumber = 1,
                    totalPages = 2,
                    litProvinces = setOf("浙江省"),
                    cityStamps = emptyList(),
                    modifier = Modifier.size(360.dp, 294.dp),
                )
            }
        }
        val map = compose.onNodeWithTag("passport-map")
        compose.waitUntil(5_000) { map.isDisplayed() }
        val bounds = map.fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText("中国铁路足迹").fetchSemanticsNode().boundsInRoot
        val hint = compose.onNodeWithText("点地图省份看明细").fetchSemanticsNode().boundsInRoot
        assertTrue("title=$title map=$bounds hint=$hint", title.bottom <= bounds.top && bounds.bottom <= hint.top)
        assertTrue("map=$bounds", bounds.height >= with(compose.density) { 96.dp.toPx() })
        compose.onNodeWithText("浙江").performClick()
        compose.onNodeWithText("浙江省").assertIsDisplayed()
        assertEquals(bounds, map.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun provinceDetailsAndPageButtonsKeepTheMapInPlace() {
        showJourneys(count = 3, dark = false)
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        compose.onNodeWithText(appName).performClick()
        val map = compose.onNodeWithTag("passport-map")
        val before = map.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("浙江").performClick()
        compose.onNodeWithText("已盖章城市", substring = true).assertIsDisplayed()
        assertEquals(before, map.fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.onNodeWithText("浙江").assertIsDisplayed()
        assertEquals(before, map.fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithContentDescription("下一页").assertHasClickAction().performClick()
        compose.onNodeWithText("城市纪念印章", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("上一页").assertHasClickAction().performClick()
        assertEquals(before, map.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun pageEdgesTurnBothWaysWithoutMotion() {
        showJourneys(count = 3, dark = false, reduceMotion = true)
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        compose.onNodeWithText(appName).performClick()
        val book = compose.onNode(isDialog())
        book.performTouchInput { click(Offset(width * 0.90f, height * 0.5f)) }
        compose.onNodeWithText("城市纪念印章", substring = true).assertIsDisplayed()
        book.performTouchInput { click(Offset(width * 0.10f, height * 0.5f)) }
        compose.onNodeWithText("中国铁路足迹").assertIsDisplayed()
    }

    @Test
    fun returningMapPageKeepsItsContentWhenTheTurnFinishes() {
        showJourneys(count = 3, dark = true)
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        compose.onNodeWithText(appName).performClick()
        val book = compose.onNode(isDialog())
        book.performTouchInput { swipeLeft(startX = width * 0.7f, endX = width * 0.3f) }
        compose.onNodeWithText("城市纪念印章", substring = true).assertIsDisplayed()

        compose.mainClock.autoAdvance = false
        book.performTouchInput { swipeRight(startX = width * 0.3f, endX = width * 0.7f, durationMillis = 80) }
        compose.mainClock.advanceTimeBy(112)
        compose.onNodeWithText("城市纪念印章", substring = true).assertExists()
        val map = compose.onNodeWithText("中国铁路足迹")
        val turningPage = map.fetchSemanticsNode().id
        compose.mainClock.advanceTimeBy(224)
        compose.onNodeWithText("城市纪念印章", substring = true).assertDoesNotExist()
        assertEquals(turningPage, map.assertIsDisplayed().fetchSemanticsNode().id)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun backFromStampsDoesNotShowMapBeforeTheCoverCloses() {
        showJourneys(count = 3, dark = true)
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        compose.onNodeWithText(appName).performClick()
        compose.onNode(isDialog()).performTouchInput { swipeLeft(startX = width * 0.7f, endX = width * 0.3f) }
        val stamps = compose.onNodeWithText("城市纪念印章", substring = true)
        stamps.assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        Espresso.pressBack()
        compose.mainClock.advanceTimeBy(160)
        stamps.assertExists()
        compose.onNodeWithText("中国铁路足迹").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText(appName).assertIsDisplayed()
        Espresso.pressBack()
        compose.onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    fun returningFromMapReturnsActualCoverToDigitalWalletWithoutPhantomLip() {
        showJourneys(count = 3, dark = true)
        compose.onNodeWithText("枚城市印章", substring = true).performScrollTo().performClick()
        compose.onNodeWithText(appName).performClick()
        compose.onNodeWithText("中国铁路足迹").assertIsDisplayed()
        tapOutsideBook()
        compose.onNodeWithText(appName).assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        tapOutsideBook()
        compose.mainClock.advanceTimeBy(220)
        captureOutsideFocus("book_return_mid_digital", dialog = true)
        compose.mainClock.autoAdvance = true
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        compose.onNodeWithText(appName).performClick()
        compose.onNodeWithText("中国铁路足迹").assertIsDisplayed()
        closeBookAndReturnToPocket()
    }

    @Test
    fun journalMovesAndTurnsTogetherOnTheWayOutAndBack() {
        showJourneys(count = 3, dark = true)
        val inPocket = compose.onNodeWithTag("wallet-record-slot", useUnmergedTree = true)
        val originalCover = inPocket.fetchSemanticsNode().id
        val lettering = compose.onNode(hasText(appName) and hasAnyAncestor(isDialog()), useUnmergedTree = true)
        fun position() = lettering.fetchSemanticsNode().boundsInRoot.center

        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        val start = position()
        compose.mainClock.advanceTimeBy(160)
        val lifting = position()
        compose.mainClock.autoAdvance = true
        val centered = position()
        assertEquals(originalCover, inPocket.fetchSemanticsNode().id)
        assertTrue(
            "start=$start lifting=$lifting centered=$centered",
            kotlin.math.abs(lifting.y - centered.y) < kotlin.math.abs(start.y - centered.y) &&
                kotlin.math.abs(lifting.x - centered.x) < kotlin.math.abs(start.x - centered.x) + 1f,
        )

        compose.mainClock.autoAdvance = false
        compose.onNode(isDialog()).performTouchInput { click(Offset(width * 0.08f, height * 0.16f)) }
        compose.mainClock.advanceTimeBy(224)
        val returning = position()
        compose.mainClock.autoAdvance = true
        assertTrue(
            "returning=$returning",
            kotlin.math.abs(returning.y - start.y) < kotlin.math.abs(centered.y - start.y) &&
                kotlin.math.abs(returning.x - start.x) < kotlin.math.abs(centered.x - start.x) + 1f,
        )
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(originalCover, inPocket.assertIsDisplayed().fetchSemanticsNode().id)
    }

    @Test
    fun opensAndReturnsToBothPockets() {
        showJourneys(count = 3, dark = true)
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performClick()
        compose.onNodeWithText("收起").assertIsDisplayed().performClick()
        compose.onNodeWithText("枚城市印章", substring = true).performClick()
        compose.onNodeWithText(appName).performClick()
        compose.onNodeWithContentDescription("收起记录本").assertDoesNotExist()
        compose.onNodeWithText("中国铁路足迹").assertIsDisplayed()
        compose.onNode(isDialog()).performTouchInput { swipeLeft(startX = width * 0.7f, endX = width * 0.3f) }
        compose.onNodeWithText("城市纪念印章", substring = true).assertIsDisplayed()
        closeBookAndReturnToPocket()
        compose.onNodeWithContentDescription("车票夹").assertIsDisplayed()
    }

    @Test
    fun opensSingleTicketAndCollapsesFromFooter() {
        showJourneys(count = 1, dark = true)
        compose.onNodeWithText("D266").performScrollTo().performClick()
        compose.onNodeWithText("收起").assertIsDisplayed()
        compose.onNodeWithText("12:30").assertIsDisplayed()
        compose.onNodeWithText("正点").assertIsDisplayed()
        compose.onNodeWithTag("ticket-stack-position").assert(hasText("1 / 1"))
        compose.onNodeWithText("收起").assertIsDisplayed().performClick()
        compose.onNodeWithText("收起").assertDoesNotExist()
    }

    @Test
    fun journalIsAvailableBeforeFirstJourney() {
        showJourneys(count = 0, dark = true)
        compose.onNodeWithContentDescription("车票夹").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("0张车票").assertIsDisplayed()
        compose.onNodeWithText("0 枚城市印章", substring = true).performScrollTo().performClick()
        compose.onNodeWithText(appName).assertIsDisplayed()
    }

    @Test
    fun growingCollectionRemainsCompactAndShowsOnlyRealCount() {
        val count = mutableIntStateOf(2)
        showJourneys(count = 24, dark = true, collectionSize = { count.intValue })
        var maximumHeight = Float.MAX_VALUE
        for (size in listOf(2, 3, 4, 5, 24)) {
            compose.runOnIdle { count.intValue = size }
            compose.onNodeWithContentDescription("车票夹").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("${size}张车票").assertIsDisplayed()
            val slot = compose.onNodeWithTag("wallet-ticket-slot", useUnmergedTree = true)
            val height = slot.fetchSemanticsNode().boundsInRoot.height
            assertTrue("size=$size height=$height max=$maximumHeight", height <= maximumHeight + 2f)
            if (size == 2) maximumHeight = height
            compose.onNodeWithText("D266").assertIsDisplayed()
            compose.onNodeWithText("D267").assertDoesNotExist()
        }
    }

    @Test
    fun realRearTicketsAreOnlyPaperEdgesUntilActuallySelected() {
        showJourneys(count = 5, dark = true)
        compose.onNodeWithContentDescription("车票夹").performScrollTo()
        compose.onNodeWithText("D266").assertIsDisplayed()
        compose.onNodeWithText("D267").assertDoesNotExist()
        compose.onNodeWithText("D268").assertDoesNotExist()
        compose.onNodeWithContentDescription("车票夹").performClick()
        compose.onNodeWithTag("ticket-stack-pager").performTouchInput { swipeUp() }
        compose.onNodeWithText("D267").assertIsDisplayed()
        compose.onNodeWithTag("ticket-stack-pager").performTouchInput { swipeUp() }
        compose.onNodeWithText("D268").assertIsDisplayed()
        compose.onNodeWithText("已退票").assertIsDisplayed()
        compose.onNodeWithText("未达成").assertIsDisplayed()
    }

    @Test
    fun showsOnlyTheLatestRouteWhenManyTicketsAreCollected() {
        showJourneys(count = 12, dark = false)
        compose.onNodeWithText("D266").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("D267").assertDoesNotExist()
    }

    // The capture uses only existing labels/actions and the same test fixture so
    // the original separate artifacts can be captured in a baseline build too.
    @Test
    fun sameTravelWalletFixtureLightForComparison() {
        showJourneys(3, dark = false, reduceMotion = true, flyer = FrequentFlyerState(totalFocusMinutes = 60), expanded = false)
        compose.onNodeWithContentDescription("展开旅行钱包").assertIsDisplayed()
        captureOutsideFocus("wallet_closed_light")
        compose.onNodeWithContentDescription("展开旅行钱包").performClick()
        compose.onNodeWithContentDescription("经典会员").performScrollTo().assertIsDisplayed()
        captureOutsideFocus("wallet_expanded_light")
        compose.onNodeWithText("枚城市印章", substring = true).performScrollTo().assertIsDisplayed()
        captureOutsideFocus("wallet_lower_light")
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performTouchInput { click(center) }
        compose.onNodeWithText("D266").assertIsDisplayed()
        Espresso.pressBack()
        compose.onNodeWithText("枚城市印章", substring = true).performScrollTo().performTouchInput { click(center) }
        compose.onNodeWithText(appName).performClick()
        compose.onNodeWithText("中国铁路足迹").assertIsDisplayed()
        captureOutsideFocus("wallet_book_open_light", dialog = true)
        closeBookAndReturnToPocket()
    }

    @Test
    fun sameTravelWalletFixtureDarkForComparison() {
        showJourneys(3, dark = true, reduceMotion = true, flyer = FrequentFlyerState(totalFocusMinutes = 60), expanded = false)
        compose.onNodeWithContentDescription("展开旅行钱包").assertIsDisplayed()
        captureOutsideFocus("wallet_closed_dark")
        compose.onNodeWithContentDescription("展开旅行钱包").performClick()
        compose.onNodeWithContentDescription("经典会员").performScrollTo().assertIsDisplayed()
        captureOutsideFocus("wallet_expanded_dark")
        compose.onNodeWithText("枚城市印章", substring = true).performScrollTo().assertIsDisplayed()
        captureOutsideFocus("wallet_lower_dark")
    }

    @Test
    fun theThreePhysicalSlotsRemainInOneWalletAndEachOriginalEntryWorks() {
        showJourneys(3, dark = false, reduceMotion = true, flyer = FrequentFlyerState(totalFocusMinutes = 60))
        val wallet = compose.onNodeWithTag("personal-travel-wallet", useUnmergedTree = true)
        wallet.assertExists()
        compose.onNodeWithTag("wallet-member-slot", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        val member = compose.onNodeWithContentDescription("经典会员").assertIsDisplayed()
        val memberBounds = member.fetchSemanticsNode().boundsInRoot
        val ticket = compose.onNodeWithTag("wallet-ticket-slot", useUnmergedTree = true)
        val record = compose.onNodeWithTag("wallet-record-slot", useUnmergedTree = true)
        val ticketBounds = ticket.fetchSemanticsNode().boundsInRoot
        val recordBounds = record.fetchSemanticsNode().boundsInRoot
        assertTrue(memberBounds.top < ticketBounds.top)
        assertTrue(memberBounds.top < recordBounds.top)
        // Both genuine foreground objects overlap the rear member card, with
        // separate usable left/right hit regions, not three vertical panels.
        assertTrue(memberBounds.bottom > ticketBounds.top)
        assertTrue(memberBounds.bottom > recordBounds.top)
        assertTrue(ticketBounds.left < recordBounds.left)
        member.performTouchInput { click(Offset(width * 0.42f, height * 0.24f)) }
        compose.onNodeWithTag("wallet-membership-detail").assertIsDisplayed()
        captureOutsideFocus("wallet_member_normal", dialog = true)
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("input keyevent 4").close()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("wallet-membership-detail").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("wallet-membership-detail").assertDoesNotExist()
        compose.onNodeWithContentDescription("车票夹").performScrollTo().assertHasClickAction()
        compose.onNodeWithText("车票夹").assertDoesNotExist() // no redundant visual explanatory title
        compose.onNodeWithText("3张车票").assertIsDisplayed()
        record.performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("枚城市印章", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("车票夹").performScrollTo().performTouchInput { click(center) }
        compose.onNodeWithText("D266").assertIsDisplayed()
        Espresso.pressBack()
        compose.onNodeWithText("枚城市印章", substring = true).performScrollTo().performTouchInput { click(center) }
        compose.onNodeWithText(appName).performClick()
        compose.onNodeWithText("中国铁路足迹").assertIsDisplayed()
        closeBookAndReturnToPocket()
    }

    @Test
    fun emptyWalletShowsActualZeroTicketCompartmentAndNoFakeTicket() {
        showJourneys(0, dark = true, reduceMotion = true)
        compose.onNodeWithTag("wallet-ticket-slot", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("0张车票").assertIsDisplayed()
        compose.onNodeWithText("D266").assertDoesNotExist()
        compose.onNodeWithText("枚城市印章", substring = true).performScrollTo().assertHasClickAction()
        captureOutsideFocus("wallet_empty_dark")
    }
    @Test
    fun foldedWalletOpensAsOneActionThenBackRefoldsTheSameObjects() {
        showJourneys(3, dark = false, reduceMotion = false, expanded = false)
        val folded = compose.onNodeWithContentDescription("展开旅行钱包")
        folded.assertHasClickAction().assertIsDisplayed()
        compose.onNodeWithContentDescription("车票夹").assertDoesNotExist()
        val height = folded.fetchSemanticsNode().boundsInRoot.height
        compose.mainClock.autoAdvance = false
        folded.performClick()
        compose.mainClock.advanceTimeBy(96)
        val intermediate = folded.fetchSemanticsNode().boundsInRoot.height
        assertTrue(intermediate > height)
        captureOutsideFocus("wallet_hinge_mid_96ms")
        compose.mainClock.advanceTimeBy(64)
        captureOutsideFocus("wallet_hinge_mid_160ms")
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("wallet-member-slot", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("车票夹").performScrollTo().assertHasClickAction()
        compose.onNodeWithText("枚城市印章", substring = true).performScrollTo().assertHasClickAction()
        Espresso.pressBack()
        folded.performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("车票夹").assertDoesNotExist()
    }

}
