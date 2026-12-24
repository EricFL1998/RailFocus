package com.hsr.railfocus.ui.timeselection.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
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
        compose.onNodeWithText("25分钟").assertIsDisplayed()
        compose.onNodeWithText("滁州").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(emptyList<Int>(), durations)
            assertEquals(emptyList<Int>(), selections)
        }

        compose.onNodeWithText("镇江南").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnIdle { assertEquals(listOf(2), selections) }
    }
}
