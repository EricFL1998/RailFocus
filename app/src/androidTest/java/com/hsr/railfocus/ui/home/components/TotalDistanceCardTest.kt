package com.hsr.railfocus.ui.home.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TotalDistanceCardTest {
    @get:Rule
    val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun compactSummaryKeepsAllMetricsWithinHeightBudget() {
        compose.setContent {
            Column(Modifier.testTag("panels")) {
                Panel(22_359.0, 360.dp)
                Panel(22_359.0, 320.dp, dark = true)
            }
        }
        capture("panels", "comparison")
        for (label in listOf("总里程", "22,359", "km")) {
            compose.onAllNodesWithText(label).assertCountEquals(2)
        }
        compose.onAllNodesWithText("总时长").assertCountEquals(2)
        compose.onAllNodesWithText("完成旅程").assertCountEquals(2)
        compose.onAllNodesWithText("6,840").assertCountEquals(2)
        compose.onAllNodesWithText("138").assertCountEquals(2)
        val card = compose.onNodeWithTag("light").assertIsDisplayed().fetchSemanticsNode()
        val limit = with(compose.density) { 205.dp.roundToPx() }
        assertTrue("总里程卡片高度 ${card.size.height}px", card.size.height <= limit)
    }

    @Test
    fun switchingScaleDoesNotOpenMapAndZeroClearsScale() {
        val distance = mutableDoubleStateOf(22_359.0)
        var mapOpens = 0
        compose.setContent { Panel(distance.doubleValue, 360.dp) { mapOpens++ } }
        val map = compose.onNodeWithContentDescription(context.getString(R.string.data_all_journeys_entry))
        val scale = compose.onNodeWithContentDescription(context.getString(R.string.action_switch_scale))
        compose.onNodeWithText(context.getString(R.string.scale_greatwall, "1.1")).assertIsDisplayed()
        compose.onNodeWithTag("data-distance-scale-rail", useUnmergedTree = true).assertDoesNotExist()
        scale.performClick()
        val newLabel = compose.onNodeWithText(context.getString(R.string.data_distance_equiv, "17.0"))
        newLabel.assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, mapOpens) }
        map.performClick()
        newLabel.assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(1, mapOpens)
            distance.doubleValue = 0.0
        }
        compose.onNodeWithTag("data-total-mileage").assertIsDisplayed().assert(hasText("0"))
        scale.assertDoesNotExist()
        newLabel.assertDoesNotExist()
        map.performClick()
        compose.runOnIdle { assertEquals(2, mapOpens) }
    }

    @Test
    fun narrowDarkCardKeepsLargeDistanceReadable() {
        compose.setContent { Panel(9_876_543.0, 320.dp, dark = true) }
        capture("panel", "large")
        val number = compose.onNodeWithText("9,876,543", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode()
        val unit = compose.onNodeWithText("km", useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
        assertFalse(number.boundsInRoot.overlaps(unit.boundsInRoot))
        compose.runOnIdle {
            val layouts = mutableListOf<TextLayoutResult>()
            number.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
            val layout = layouts.single()
            assertEquals(1, layout.lineCount)
            assertFalse(layout.hasVisualOverflow || layout.isLineEllipsized(0))
        }
    }

    @Composable
    private fun Panel(km: Double, width: Dp, dark: Boolean = false, onOpen: () -> Unit = {}) {
        RailFocusTheme(darkTheme = dark) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("panel")
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                TotalDistanceCard(
                    totalDistanceKm = km,
                    totalFocusMinutes = 6_840,
                    totalJourneys = 138,
                    onAllJourneysClick = onOpen,
                    modifier = Modifier.width(width).testTag(if (dark) "dark" else "light"),
                )
            }
        }
    }

    private fun capture(tag: String, name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureShots") != "true") return
        val dir = File(context.externalCacheDir, "mileage_shots").apply { mkdirs() }
        val bitmap = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
