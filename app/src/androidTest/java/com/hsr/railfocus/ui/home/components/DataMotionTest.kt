package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.railContainerTransform
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.home.HomeMenuContent
import com.hsr.railfocus.ui.home.HomePanelActions
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import com.hsr.railfocus.ui.theme.RailSmoothShape
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalSharedTransitionApi::class)
class DataMotionTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var dismissals = 0
    private var mapOpens = 0
    private var panelOpens = 0
    private var contentMounts = 0

    private fun show(reduced: Boolean = false, prepare: Boolean = false, delayMillis: Long = 0) {
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides reduced) {
                    var origin by remember { mutableStateOf<Rect?>(null) }
                    var openingMap by remember { mutableStateOf(false) }
                    val actions = remember { HomePanelActions() }
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        SharedTransitionLayout {
                            HomeMenuContent(
                                panelActions = actions,
                                onStartJourney = {},
                                onMyJourneysClick = {},
                                onDataClick = {
                                    assertFalse(it.isEmpty)
                                    origin = it
                                },
                                sharedTransitionScope = this,
                                animatedVisibilityScope = null,
                            )
                        }
                        HomePanelSlot(
                            open = origin != null,
                            prepareWhen = { prepare && origin == null },
                            delayMillis = delayMillis,
                            trigger = actions.data,
                        ) {
                            DataPanelSheet(
                                origin = origin ?: Rect.Zero,
                                openingMap = openingMap,
                                onDismiss = {
                                    dismissals++
                                    origin = null
                                },
                                onOpened = { panelOpens++ },
                            ) { button, expand ->
                                DisposableEffect(Unit) {
                                    contentMounts++
                                    onDispose {}
                                }
                                DataContent(
                                    uiState = HistoryUiState(isLoading = false),
                                    mapButtonModifier = button,
                                    onShowDay = expand,
                                    onAllJourneysClick = {
                                        mapOpens++
                                        openingMap = true
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun openData() = compose.onNodeWithText(context.getString(R.string.home_data)).performTouchInput { click() }
    private val mapEntry get() = compose.onNodeWithContentDescription(context.getString(R.string.data_all_journeys_entry))

    @Test
    fun dataStartsWithTheButtonCornersAndFinishesWithTheSheetOutline() {
        var progress by mutableFloatStateOf(0.30f)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                val density = LocalDensity.current
                val size = with(density) { IntSize(220.dp.roundToPx(), 180.dp.roundToPx()) }
                val origin = Rect(0f, 0f, size.width.toFloat(), with(density) { 54.dp.toPx() })
                Box(
                    Modifier.size(220.dp, 180.dp).testTag("outline").background(Color.Black)
                        .railContainerTransform(
                            origin = origin,
                            radius = HomePanel.Data.startRadius,
                            endRadius = HomePanel.Data.endRadius,
                            from = Color.White,
                            to = Color.White,
                            progress = { progress },
                            sheetSize = size,
                            sheetRadius = 28.dp,
                        )
                        .background(Color.White, RailSmoothShape(28.dp, topOnly = true)),
                )
            }
        }
        val panel = compose.onNodeWithTag("outline")
        val entry = panel.captureToImage().toPixelMap()
        val offset = (entry.width * 6f / 220).toInt()
        assertTrue(entry[offset, offset].red > 0.9f)
        assertTrue(entry[entry.width - offset - 1, offset].red < 0.1f)

        // 最后一帧不再走外层裁剪，顶角的轮廓仍应与前一帧重合。
        compose.runOnIdle { progress = 0.99999f }
        val before = panel.captureToImage().toPixelMap()
        compose.runOnIdle { progress = 1f }
        val after = panel.captureToImage().toPixelMap()
        val reach = after.width / 5
        val edge = (0 until reach).sumOf { x -> before[x, 0].red.toDouble() - after[x, 0].red }
        assertEquals(0.0, edge, 2.0)
    }

    @Test
    fun cancelledPressPreparesContentWithoutOpeningAndTheNextClickReusesIt() {
        compose.mainClock.autoAdvance = false
        show(prepare = true, delayMillis = 60_000)
        compose.mainClock.advanceTimeBy(160)
        val entry = compose.onNodeWithText(context.getString(R.string.home_data))
        compose.runOnIdle { assertEquals(0, contentMounts) }
        entry.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(96)
        entry.performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(1_200)
        mapEntry.assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, contentMounts)
            assertEquals(0, panelOpens)
            assertEquals(0, dismissals)
        }
        compose.mainClock.autoAdvance = true
        openData()
        mapEntry.assertExists()
        compose.runOnIdle {
            assertEquals(1, contentMounts)
            assertEquals(1, panelOpens)
        }
    }

    @Test
    fun selectingADayOnTheHalfSheetRevealsDetailsAndPreservesSelection() {
        show(prepare = true)
        mapEntry.assertDoesNotExist()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)).assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, panelOpens) }
        openData()
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)).assertExists()
        val label = context.getString(R.string.data_heatmap_day_empty, YearMonth.now().monthValue, 1)
        val day = compose.onNodeWithContentDescription(label)
        day.performClick()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse)).assertExists()
        day.assertIsSelected()
        compose.onNodeWithText(label).assertIsDisplayed()
        day.performClick()
        compose.onNodeWithText(label).assertDoesNotExist()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse)).performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(1, dismissals)
        assertEquals(1, panelOpens)
        assertEquals(0, mapOpens)
        openData()
        mapEntry.assertExists()
        compose.runOnIdle { assertEquals(2, panelOpens) }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)).assertExists()
    }

    @Test
    fun journeyMapOpensImmediatelyAndPanelLeavesAfterReveal() {
        show()
        openData()
        mapEntry.assertExists()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .performSemanticsAction(SemanticsActions.Expand)
        mapEntry.performScrollTo().assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        mapEntry.performTouchInput { click() }
        compose.mainClock.advanceTimeBy(96)
        compose.runOnIdle {
            assertEquals(1, mapOpens)
            assertEquals(0, dismissals)
        }
        compose.mainClock.advanceTimeBy(480)
        mapEntry.assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, dismissals) }
    }

    @Test
    fun scrollingToTheEndKeepsSecondaryComparisonDisclosureUsable() {
        show()
        openData()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .performSemanticsAction(SemanticsActions.Expand)
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        val empty = compose.onNodeWithText(context.getString(R.string.data_top_destinations_empty))
        val details = compose.onNodeWithText(context.getString(R.string.data_more_distance_comparisons))
        val equator = compose.onNodeWithText(context.getString(R.string.data_fact_equator))
        empty.performScrollTo().assertIsDisplayed()
        equator.assertDoesNotExist()
        details.performScrollTo().performTouchInput { click() }
        equator.performScrollTo().assertIsDisplayed()
        details.performScrollTo().performTouchInput { click() }
        equator.assertDoesNotExist()
        assertEquals(0, dismissals)
    }

    @Test
    fun reducedMotionSkipsMapReveal() {
        show(reduced = true)
        openData()
        mapEntry.assertExists()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .performSemanticsAction(SemanticsActions.Expand)
        mapEntry.performScrollTo().assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        mapEntry.performClick()
        compose.mainClock.advanceTimeBy(64)
        mapEntry.assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, mapOpens)
            assertEquals(1, dismissals)
        }
    }
}
