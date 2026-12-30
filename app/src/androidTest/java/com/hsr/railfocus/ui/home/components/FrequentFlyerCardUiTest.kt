package com.hsr.railfocus.ui.home.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.domain.model.FrequentFlyerState
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.MembershipTier
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.history.TrainSeries
import com.hsr.railfocus.ui.history.TrainTicketModel
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class FrequentFlyerCardUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val captureEnabled: Boolean
        get() = InstrumentationRegistry.getArguments().getString("captureShots") == "true"

    private fun saveShot(name: String, bitmap: Bitmap) {
        if (!captureEnabled) return
        val dir = File(
            InstrumentationRegistry.getInstrumentation().targetContext.externalCacheDir,
            "card_shots",
        ).apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun saveLiveCroppedShot(name: String, tag: String) {
        if (!captureEnabled) return
        val bounds = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow
        val full = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val left = bounds.left.toInt().coerceIn(0, full.width - 1)
        val top = bounds.top.toInt().coerceIn(0, full.height - 1)
        val width = bounds.width.toInt().coerceIn(1, full.width - left)
        val height = bounds.height.toInt().coerceIn(1, full.height - top)
        saveShot(name, Bitmap.createBitmap(full, left, top, width, height))
    }

    private fun sampleTickets(): List<TrainTicketModel> {
        val bj = Station(id = "BJP", name = "北京南", city = "北京", province = "北京市")
        val sh = Station(id = "AOH", name = "上海虹桥", city = "上海", province = "上海市")
        val hz = Station(id = "HGH", name = "杭州东", city = "杭州", province = "浙江省")
        val now = System.currentTimeMillis()
        val rec1 = JourneyRecord(
            id = "shot-1",
            startStation = bj,
            endStation = sh,
            path = PathResult(listOf(bj, sh), totalDurationMin = 270, totalDistanceKm = 1318.0, edges = emptyList()),
            plannedDurationMin = 90,
            actualDurationMin = 90,
            status = JourneyStatus.COMPLETED,
            focusType = "深度工作",
            earnedTier = "GOLD",
            createdAt = now - 86_400_000L * 5,
            completedAt = now - 86_400_000L * 5 + 5_400_000L,
        )
        val rec2 = JourneyRecord(
            id = "shot-2",
            startStation = sh,
            endStation = hz,
            path = PathResult(listOf(sh, hz), totalDurationMin = 45, totalDistanceKm = 175.0, edges = emptyList()),
            plannedDurationMin = 45,
            actualDurationMin = 45,
            status = JourneyStatus.COMPLETED,
            focusType = "阅读",
            earnedTier = "GOLD",
            createdAt = now - 86_400_000L * 2,
            completedAt = now - 86_400_000L * 2 + 2_700_000L,
        )
        return listOf(
            TrainTicketModel(
                record = rec1,
                ticketDate = "2026年12月20日",
                departureTime = "09:00",
                arrivalTime = "10:30",
                trainNumber = "G1",
                trainSeries = TrainSeries.G_SERIES,
                maxSpeed = 350,
                seatInfo = "02车06A号",
                seatClass = "一等座",
                focusMinutes = 90,
                plannedMinutes = 90,
                stationCount = 2,
                isCompleted = true,
                completionStatus = "已完成",
                focusState = "专注达成",
                memberTierName = "GOLD",
            ),
            TrainTicketModel(
                record = rec2,
                ticketDate = "2026年12月23日",
                departureTime = "14:15",
                arrivalTime = "15:00",
                trainNumber = "G7509",
                trainSeries = TrainSeries.G_SERIES,
                maxSpeed = 350,
                seatInfo = "07车03F号",
                seatClass = "一等座",
                focusMinutes = 45,
                plannedMinutes = 45,
                stationCount = 2,
                isCompleted = true,
                completionStatus = "已完成",
                focusState = "专注达成",
                memberTierName = "GOLD",
            ),
        )
    }

    @Test
    fun tapDoesNotFlipAndHoldDragEngages3dThenReturnsToOrigin() {
        var interactionActive by mutableStateOf(false)
        var everEngaged = false

        val goldState = FrequentFlyerState(
            tier = MembershipTier.GOLD,
            totalFocusMinutes = 6840,
            daysUntilDowngrade = 42,
            isDowngradeWarning = false,
        )

        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .testTag("card_stage")
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                .padding(horizontal = 24.dp, vertical = 56.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            FrequentFlyerCard(
                                flyerState = goldState,
                                animateSheen = false,
                                onInteractionActiveChanged = {
                                    interactionActive = it
                                    if (it) everEngaged = true
                                },
                                modifier = Modifier
                                    .testTag("club_card")
                                    .fillMaxWidth()
                                    .zIndex(if (interactionActive) 10f else 0f),
                            )
                        }
                    }
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText("金卡会员").assertIsDisplayed()
        compose.onNodeWithText("有效期剩余 42 天").assertIsDisplayed()

        // 轻点卡片不翻页、不触发 3D 拖拽态
        compose.onNodeWithTag("club_card").performClick()
        compose.waitForIdle()
        assertFalse("Quick tap should not engage 3D interaction", interactionActive)
        compose.onNodeWithText("金卡会员").assertIsDisplayed()

        // 按住后向右下拖拽
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("club_card").performTouchInput {
            val start = Offset(center.x + width * 0.14f, center.y - height * 0.10f)
            down(start)
            advanceEventTime(180L)
        }
        repeat(8) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithTag("club_card").performTouchInput {
            moveBy(Offset(width * 0.42f, height * 0.36f), delayMillis = 16L)
            advanceEventTime(16L)
            moveBy(Offset(width * 0.18f, height * 0.16f), delayMillis = 16L)
        }
        repeat(24) { compose.mainClock.advanceTimeByFrame() }
        assertTrue("Expected 3D drag engagement", everEngaged)
        assertTrue("Expected interaction active during drag", interactionActive)
        if (captureEnabled) {
            Thread.sleep(120L)
            saveLiveCroppedShot("02_gold_3d_drag", "card_stage")
        }

        // 拖向左上
        compose.onNodeWithTag("club_card").performTouchInput {
            moveBy(Offset(-width * 0.95f, -height * 0.85f), delayMillis = 16L)
            advanceEventTime(16L)
            moveBy(Offset(-width * 0.18f, -height * 0.16f), delayMillis = 16L)
        }
        repeat(28) { compose.mainClock.advanceTimeByFrame() }
        if (captureEnabled) {
            Thread.sleep(120L)
            saveLiveCroppedShot("02b_gold_3d_drag_upleft", "card_stage")
        }

        // 松手回弹回归初始位置
        compose.onNodeWithTag("club_card").performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertFalse("Expected card to settle back to resting state", interactionActive)
        compose.onNodeWithText("金卡会员").assertIsDisplayed()
        if (captureEnabled) {
            Thread.sleep(80L)
            saveLiveCroppedShot("03_gold_returned", "card_stage")
        }
    }

    @Test
    fun displaysCardInsideMyJourneysShelf() {
        val tickets = sampleTickets()
        val uiState = HistoryUiState(
            isLoading = false,
            tickets = tickets,
            filteredTickets = tickets,
            availableFocusTypes = listOf("深度工作", "阅读"),
        )
        val goldState = FrequentFlyerState(
            tier = MembershipTier.GOLD,
            totalFocusMinutes = 6840,
            daysUntilDowngrade = 42,
            isDowngradeWarning = false,
        )

        compose.setContent {
            RailFocusTheme(darkTheme = false) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    MyJourneysContent(
                        uiState = uiState,
                        frequentFlyer = goldState,
                        onSettingsClick = {},
                        onFocusTypeSettingsClick = {},
                        onStatusFilter = {},
                        onFocusTypeFilter = {},
                        onSortOrder = {},
                        isFullyExpanded = { true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("展开旅行钱包").performClick()
        compose.onNodeWithText("金卡会员").assertIsDisplayed()
        if (captureEnabled) {
            saveShot("04_my_journeys_shelf", compose.onRoot().captureToImage().asAndroidBitmap())
        }
    }

    @Test
    fun displaysAllTiersInDarkTheme() {
        val tiers = listOf(
            Triple(
                "tier_1_classic",
                "经典会员",
                FrequentFlyerState(tier = MembershipTier.CLASSIC, totalFocusMinutes = 420),
            ),
            Triple(
                "tier_2_silver",
                "银卡会员",
                FrequentFlyerState(
                    tier = MembershipTier.SILVER,
                    totalFocusMinutes = 2460,
                    daysUntilDowngrade = 22,
                    isDowngradeWarning = false,
                ),
            ),
            Triple(
                "tier_3_gold",
                "金卡会员",
                FrequentFlyerState(
                    tier = MembershipTier.GOLD,
                    totalFocusMinutes = 6840,
                    daysUntilDowngrade = 42,
                    isDowngradeWarning = false,
                ),
            ),
            Triple(
                "tier_4_platinum",
                "白金卡会员",
                FrequentFlyerState(
                    tier = MembershipTier.PLATINUM,
                    totalFocusMinutes = 16200,
                    daysUntilDowngrade = 95,
                    isDowngradeWarning = false,
                ),
            ),
            Triple(
                "tier_5_diamond",
                "星空黑卡",
                FrequentFlyerState(
                    tier = MembershipTier.DIAMOND,
                    totalFocusMinutes = 34200,
                    daysUntilDowngrade = 310,
                    isDowngradeWarning = false,
                ),
            ),
        )

        var currentIndex by mutableStateOf(0)
        var draggingActive by mutableStateOf(false)

        compose.setContent {
            val state = tiers[currentIndex].third
            RailFocusTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    Column(
                        modifier = Modifier
                            .testTag("tier_stage")
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(44.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // 上方：静止平放态
                        FrequentFlyerCard(
                            flyerState = state,
                            animateSheen = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        // 下方：实时 3D 拖拽态
                        FrequentFlyerCard(
                            flyerState = state,
                            animateSheen = false,
                            onInteractionActiveChanged = { draggingActive = it },
                            modifier = Modifier
                                .testTag("tier_drag_card")
                                .fillMaxWidth()
                                .zIndex(if (draggingActive) 10f else 0f),
                        )
                    }
                }
            }
        }

        for ((idx, entry) in tiers.withIndex()) {
            val (shotName, expectedTitle, _) = entry
            currentIndex = idx
            compose.waitForIdle()
            assertTrue(compose.onAllNodesWithText(expectedTitle).fetchSemanticsNodes().size == 2)

            // 按住下方卡并向右下拖拽，让同一张图完整对照该等级的静止态与 3D 拖拽态
            compose.mainClock.autoAdvance = false
            compose.onNodeWithTag("tier_drag_card").performTouchInput {
                val start = Offset(center.x + width * 0.14f, center.y - height * 0.10f)
                down(start)
                advanceEventTime(180L)
            }
            repeat(8) { compose.mainClock.advanceTimeByFrame() }
            compose.onNodeWithTag("tier_drag_card").performTouchInput {
                moveBy(Offset(width * 0.42f, height * 0.36f), delayMillis = 16L)
                advanceEventTime(16L)
                moveBy(Offset(width * 0.16f, height * 0.14f), delayMillis = 16L)
            }
            repeat(24) { compose.mainClock.advanceTimeByFrame() }
            assertTrue("Expected 3D drag active for $shotName", draggingActive)
            if (captureEnabled) {
                Thread.sleep(150L)
                saveLiveCroppedShot(shotName, "tier_stage")
            }

            // 松手回弹后再切下一个等级
            compose.onNodeWithTag("tier_drag_card").performTouchInput { up() }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            assertFalse("Expected card to settle for $shotName", draggingActive)
        }
    }
}
