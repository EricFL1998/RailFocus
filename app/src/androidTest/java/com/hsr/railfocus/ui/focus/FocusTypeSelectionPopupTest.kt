package com.hsr.railfocus.ui.focus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import com.hsr.railfocus.domain.model.MembershipTier
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocusTypeSelectionPopupTest {
    @get:Rule
    val compose = createComposeRule()

    private fun showPicker(
        tier: MembershipTier,
        dark: Boolean = false,
        compact: Boolean = false,
        compactWidthDp: Int = 400,
        startName: String = "泉州南",
        endName: String = "厦门北",
        fontScaleOverride: Float? = null,
        onDismiss: () -> Unit = {},
        onSelected: (FocusType, String, String) -> Unit = { _, _, _ -> },
    ) {
        val start = Station(id = startName, name = startName)
        val end = Station(id = endName, name = endName)
        val route = DestinationOption(end, 13, 45.0, 1.0, pathStations = listOf(start, end))
        compose.setContent {
            RailFocusTheme(darkTheme = dark) {
                val systemDensity = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(systemDensity.density, fontScaleOverride ?: systemDensity.fontScale)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        if (compact) Modifier.widthIn(max = compactWidthDp.dp).fillMaxHeight() else Modifier.fillMaxSize()
                    ) {
                        FocusTypeSelectionPopup(
                            focusTypes = FocusType.DEFAULT_LIST,
                            destination = route,
                            membershipTier = tier,
                            onFocusTypeSelected = onSelected,
                            onDismiss = onDismiss,
                        )
                    }
                }
                }
            }
        }
    }

    @Test
    fun selectedWindowSeatAndCarriageMatchTheTicket() {
        var selection: Triple<FocusType, String, String>? = null
        showPicker(MembershipTier.CLASSIC, dark = true) { type, seat, carriage ->
            selection = Triple(type, seat, carriage)
        }
        compose.onNodeWithText("泉州南 → 厦门北").assertIsDisplayed()
        compose.onNodeWithText("挑选座位").assertDoesNotExist()
        compose.onNodeWithText("选择座位").assertDoesNotExist()
        val first = compose.onNodeWithContentDescription("座位 01A 靠窗").fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithContentDescription("座位 02A 靠窗").fetchSemanticsNode().boundsInRoot
        assertTrue(first.center.y < second.center.y)
        val initialCarriage = compose.onNodeWithText("车厢", substring = true).assertIsDisplayed()
            .fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }
        compose.onNodeWithText("二等座", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("座位 06F 靠窗").assertDoesNotExist()
        val left = compose.onNodeWithContentDescription("座位 05B 中间")
        val window = compose.onNodeWithContentDescription("座位 05F 靠窗")
        window.performScrollTo()
        val leftBounds = left.fetchSemanticsNode().boundsInRoot
        val rightBounds = window.fetchSemanticsNode().boundsInRoot
        assertEquals(leftBounds.width, rightBounds.width, 1f)
        assertEquals(leftBounds.center.y, rightBounds.center.y, 1f)

        window.performClick()
        compose.onNodeWithTag("boarding-seat-badge").assertIsDisplayed()
        compose.onNodeWithText("选择专注场景").assertDoesNotExist()
        compose.onNodeWithText("选择专注模式").assertDoesNotExist()
        compose.onNodeWithText("同车旅客只看到专注类别，原名仅自己可见").assertIsDisplayed()
        compose.onNodeWithText("二等座").assertIsDisplayed()
        compose.onNodeWithText("阅读").performClick()
        compose.waitForIdle()
        val (type, seat, carriage) = requireNotNull(selection)
        assertEquals("阅读", type.displayName)
        assertEquals("05F", seat)
        assertTrue(initialCarriage.contains("${carriage.padStart(2, '0')}车厢"))
    }

    @Test
    fun aShortDragSettlesBackAndADeliberatePullDismissesOnce() {
        var dismissals = 0
        showPicker(MembershipTier.CLASSIC, onDismiss = { dismissals++ })
        val header = compose.onNodeWithText("泉州南 → 厦门北")
        val start = header.fetchSemanticsNode().boundsInRoot.top
        header.performTouchInput { swipe(center, center.copy(y = center.y + 90f), 500) }
        assertEquals(start, header.fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.runOnIdle { assertEquals(0, dismissals) }
        val distance = with(compose.density) { 320.dp.toPx() }
        header.performTouchInput { swipe(center, center.copy(y = center.y + distance), 350) }
        compose.runOnIdle { assertEquals(1, dismissals) }
    }

    @Test
    fun firstClassHasTwoAisleSeatsAndNoMiddleSeat() {
        showPicker(MembershipTier.GOLD)
        compose.onNodeWithContentDescription("座位 01B 中间").assertDoesNotExist()
        compose.onNodeWithContentDescription("座位 01C 过道").assertExists()
        compose.onNodeWithContentDescription("座位 06D 过道").assertDoesNotExist()
        compose.onNodeWithContentDescription("座位 05D 过道").performScrollTo().performClick()
        compose.onNodeWithText("一等座").assertIsDisplayed()
    }

    @Test
    fun businessClassHasOneSeatOnTheLeftAndFourRows() {
        showPicker(MembershipTier.PLATINUM, dark = true)
        compose.onNodeWithContentDescription("座位 01D 过道").assertDoesNotExist()
        compose.onNodeWithContentDescription("座位 05A 靠窗").assertDoesNotExist()
        compose.onNodeWithContentDescription("座位 04A 靠窗").performScrollTo().performClick()
        compose.onNodeWithText("商务座").assertIsDisplayed()
    }
    private fun captureStage(name: String) {
        if (InstrumentationRegistry.getArguments().getString("railNewUiScreenshots") != "true") return
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            instrumentation.targetContext.cacheDir.resolve("newui-" + name + ".png").outputStream().use {
                screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally {
            screenshot.recycle()
        }
    }

    @Test
    fun compactSceneReplacesCabinAndCanChangeSeatWithoutClosingTheSheet() {
        var dismissals = 0
        val selections = mutableListOf<String>()
        showPicker(MembershipTier.CLASSIC, compact = true, onDismiss = { dismissals++ }) { _, seat, _ ->
            selections += seat
        }
        captureStage("seat")
        compose.onNodeWithContentDescription("座位 01A 靠窗").performClick()
        compose.onNodeWithTag("boarding-sheet").assertIsDisplayed()
        compose.onNodeWithTag("boarding-seat-badge").assertIsDisplayed()
        compose.onNodeWithContentDescription("座位 01A 靠窗").assertDoesNotExist()
        captureStage("scene")
        compose.onNodeWithText("换座").performClick()
        compose.onNodeWithContentDescription("座位 02F 靠窗").performScrollTo().performClick()
        compose.onNodeWithTag("boarding-seat-badge").assertIsDisplayed()
        compose.onNodeWithText("阅读").performClick()
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(0, dismissals)
            assertEquals(listOf("02F"), selections)
        }
    }

    @Test
    fun actualRouteBalancesTrainBadgeAndLongNamesWrapAtLargeText() {
        val startName = "北京大兴机场站"
        val endName = "上海虹桥火车站"
        showPicker(MembershipTier.CLASSIC, compact = true, compactWidthDp = 320,
            startName = startName, endName = endName, fontScaleOverride = 1.4f)
        val route = compose.onNodeWithTag("boarding-route-identity", useUnmergedTree = true).assertIsDisplayed()
        val train = compose.onNodeWithTag("boarding-train-identity", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("$startName → $endName", useUnmergedTree = true).assertIsDisplayed()
        val routeBounds = route.fetchSemanticsNode().boundsInRoot
        val trainBounds = train.fetchSemanticsNode().boundsInRoot
        assertTrue("route and train stay separate", routeBounds.right <= trainBounds.left)
        val layouts = mutableListOf<TextLayoutResult>()
        route.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertEquals(FontWeight.SemiBold, layout.layoutInput.style.fontWeight)
        assertTrue("long names can wrap instead of clipping", layout.lineCount > 1 && !layout.hasVisualOverflow)
        captureStage("long-route-seat")
        compose.onNodeWithText("挑选座位").assertDoesNotExist()
        compose.onNodeWithContentDescription("座位 03F 靠窗").performScrollTo().performClick()
        compose.onNodeWithTag("boarding-seat-badge").assertIsDisplayed()
        compose.onNodeWithText("阅读").assertIsDisplayed()
        captureStage("long-route-scene")
    }

}
