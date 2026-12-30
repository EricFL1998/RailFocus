package com.hsr.railfocus.ui.timeselection.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JourneyPickersTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun layoutAndResizeDoNotTriggerRouteChanges() {
        val destinations = listOf("句容西", "滁州", "镇江南").map { name ->
            val station = Station(id = name, name = name)
            DestinationOption(station, 14, 45.0, 1.0, pathStations = listOf(Station.DEFAULT, station))
        }
        val durations = mutableListOf<Int>()
        val selections = mutableListOf<Int>()
        val width = mutableStateOf(320.dp)
        compose.setContent {
            RailFocusTheme {
                Column(Modifier.width(width.value)) {
                    TimeDurationPicker(selectedDuration = 25, onDurationSelected = { durations.add(it) })
                    DestinationList(
                        destinations = destinations,
                        selectedIndex = 1,
                        isLoading = false,
                        onDestinationSelected = { selections.add(it) },
                    )
                }
            }
        }

        compose.onNodeWithText("滁州").assertIsDisplayed()
        compose.runOnIdle { width.value = 290.dp }
        compose.onNodeWithText("25分钟", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("滁州").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(emptyList<Int>(), durations)
            assertEquals(emptyList<Int>(), selections)
        }

        compose.onNodeWithText("镇江南").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnIdle { assertEquals(listOf(2), selections) }
    }

    private fun showStationsWithZhenjiangSelected(): List<Int> {
        val destinations = listOf("全椒", "滁州", "镇江南", "丹阳北", "常州").map { name ->
            DestinationOption(Station(id = name, name = name), 25, 65.0, 1.0)
        }
        val selected = mutableStateOf(2)
        val changes = mutableListOf<Int>()
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1f)) {
                    DestinationList(
                        destinations = destinations,
                        selectedIndex = selected.value,
                        isLoading = false,
                        onDestinationSelected = {
                            selected.value = it
                            changes.add(it)
                        },
                    )
                }
            }
        }
        return changes
    }

    @Test
    fun releasingJustPastOneCardWidthKeepsTheHighlightedStationInBothDirections() {
        val changes = showStationsWithZhenjiangSelected()
        fun dragAndRelease(from: String, to: String, direction: Int) {
            val start = compose.onNodeWithText(from).fetchSemanticsNode().boundsInRoot.center
            // 拖过 92dp 的卡片宽度，但不到含 8dp 间距的完整步长。
            compose.onRoot().performTouchInput {
                down(start)
                moveBy(Offset(direction * 94.dp.toPx(), 0f), 220L)
            }
            compose.mainClock.advanceTimeBy(220L)
            val target = compose.onNodeWithText(to)
            target.assertIsSelected()
            compose.onRoot().performTouchInput {
                advanceEventTime(220L)
                up()
            }
            compose.mainClock.advanceTimeBy(1000L)
            target.assertIsSelected()
        }

        dragAndRelease("镇江南", "丹阳北", direction = -1)
        dragAndRelease("丹阳北", "镇江南", direction = 1)
        compose.runOnIdle { assertEquals(listOf(3, 2), changes) }
    }

    @Test
    fun selectedStationKeepsItsFullRoundedOutlineWhileStillSliding() {
        val selected = mutableStateOf(false)
        val station = DestinationOption(Station(id = "丹阳北", name = "丹阳北"), 25, 65.0, 1.0)
        compose.setContent {
            RailFocusTheme {
                Box(
                    Modifier.size(140.dp).background(Color.Magenta).testTag("station-frame"),
                    contentAlignment = Alignment.Center,
                ) {
                    DestinationBox(
                        destination = station,
                        isSelected = selected.value,
                        modifier = Modifier.width(92.dp),
                        pageOffset = { 0.08f },
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { selected.value = true }
        compose.mainClock.advanceTimeBy(160)
        val pixels = compose.onNodeWithTag("station-frame").captureToImage().toPixelMap()
        val centerY = pixels.height / 2
        fun background(x: Int, y: Int) = pixels[x, y].let { it.red > 0.95f && it.blue > 0.95f && it.green < 0.1f }
        val edge = (0 until pixels.width).filterNot { background(it, centerY) }
        // 尚未完全对齐时，卡片仍能从原来的 92dp 伸出，四角都保留弧线。
        assertTrue(edge.size > with(compose.density) { 92.dp.roundToPx() })
        with(compose.density) {
            for (y in listOf(centerY - 44.dp.roundToPx(), centerY + 44.dp.roundToPx())) {
                assertTrue(background(edge.first() + 3.dp.roundToPx(), y))
                assertTrue(background(edge.last() - 3.dp.roundToPx(), y))
                assertFalse(background(pixels.width / 2, y))
            }
        }
    }

    @Test
    fun shortDragStaysPutButQuickFlickAdvancesOneStation() {
        val changes = showStationsWithZhenjiangSelected()
        val current = compose.onNodeWithText("镇江南")
        fun drag(velocityDp: Int) {
            val start = current.fetchSemanticsNode().boundsInRoot.center
            compose.onRoot().performTouchInput {
                swipeWithVelocity(start, start - Offset(40.dp.toPx(), 0f), velocityDp.dp.toPx())
            }
            compose.mainClock.advanceTimeBy(1000L)
        }

        drag(velocityDp = 0)
        current.assertIsSelected()
        compose.runOnIdle { assertTrue(changes.isEmpty()) }
        drag(velocityDp = 700)
        compose.onNodeWithText("丹阳北").assertIsSelected()
        compose.runOnIdle { assertEquals(listOf(3), changes) }
    }

    @Test
    fun accessibilityAdjustsDurationByOneMinuteWithoutRepeatingSelection() {
        val selected = mutableStateOf(25)
        val changes = mutableListOf<Int>()
        compose.setContent {
            RailFocusTheme {
                TimeDurationPicker(
                    selectedDuration = selected.value,
                    minDuration = 15,
                    maxDuration = 30,
                    onDurationSelected = {
                        selected.value = it
                        changes.add(it)
                    },
                )
            }
        }

        val picker = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        assertEquals(
            ProgressBarRangeInfo(25f, 15f..30f, steps = 14),
            picker.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo],
        )
        picker.performSemanticsAction(SemanticsActions.SetProgress) { adjust -> assertTrue(adjust(26f)) }
        val updated = picker.fetchSemanticsNode().config
        assertEquals(ProgressBarRangeInfo(26f, 15f..30f, steps = 14), updated[SemanticsProperties.ProgressBarRangeInfo])
        assertEquals("26分钟", updated[SemanticsProperties.StateDescription])
        picker.performSemanticsAction(SemanticsActions.SetProgress) { adjust -> assertFalse(adjust(26f)) }
        compose.runOnIdle { assertEquals(listOf(26), changes) }
    }

    @Test
    fun crossingAnHourReplacesTheWholeLabelWithoutQueuingOldMinutes() {
        val duration = mutableStateOf(59)
        val changes = mutableListOf<Int>()
        compose.setContent {
            RailFocusTheme {
                TimeDurationPicker(
                    selectedDuration = duration.value,
                    onDurationSelected = {
                        duration.value = it
                        changes.add(it)
                    },
                )
            }
        }
        val picker = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        compose.mainClock.autoAdvance = false
        for (minute in 60..61) {
            picker.performSemanticsAction(SemanticsActions.SetProgress) { it(minute.toFloat()) }
            compose.mainClock.advanceTimeBy(64)
        }
        compose.onNodeWithText("59分钟", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("1小时", useUnmergedTree = true).assertDoesNotExist()
        val label = compose.onNodeWithText("1小时1分钟", useUnmergedTree = true)
        label.assertIsDisplayed().performTouchInput { click() }
        compose.mainClock.advanceTimeBy(600)
        assertEquals("1小时1分钟", picker.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        compose.runOnIdle { assertEquals(listOf(60, 61), changes) }
    }

    @Test
    fun longStationNameWrapsWithoutEllipsisInNarrowLargeTypeCard() {
        val station = Station(id = "long-name", name = "乌鲁木齐国际机场站")
        compose.setContent {
            RailFocusTheme {
                val density = Density(LocalDensity.current.density, fontScale = 1.5f)
                CompositionLocalProvider(LocalDensity provides density) {
                    DestinationList(
                        destinations = listOf(DestinationOption(station, 83, 245.0, 1.0)),
                        selectedIndex = 0,
                        isLoading = false,
                        modifier = Modifier.width(220.dp),
                    )
                }
            }
        }

        val name = compose.onNodeWithText(station.name, useUnmergedTree = true).assertIsDisplayed()
        name.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            val results = mutableListOf<TextLayoutResult>()
            assertTrue(getLayout(results))
            val layout = results.single()
            assertTrue(layout.lineCount > 1)
            assertFalse(layout.didOverflowHeight)
            for (line in 0 until layout.lineCount) {
                assertFalse(layout.isLineEllipsized(line))
                assertTrue(layout.getLineRight(line) - layout.getLineLeft(line) <= layout.size.width + 1f)
            }
        }
        compose.onNodeWithText("1小时23分钟", useUnmergedTree = true).assertIsDisplayed()
    }
}
