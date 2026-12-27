package com.hsr.railfocus.ui.timeselection.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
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
