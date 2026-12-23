package com.hsr.railfocus.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hsr.railfocus.ui.passport.CityStampPage
import com.hsr.railfocus.ui.passport.PassportStampPage
import com.hsr.railfocus.ui.passport.VisitedCityStamp
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PassportStampTest {
    @get:Rule
    val compose = createComposeRule()

    private val firstSet = listOf(
        "北京" to "北京市",
        "台州" to "浙江省",
        "杭州" to "浙江省",
        "海西蒙古族藏族自治州" to "青海省",
        "温州" to "浙江省",
    )
    private val otherFrames = listOf(
        "宁波" to "浙江省",
        "苏州" to "江苏省",
        "香港" to "香港特别行政区",
        "大理" to "云南省",
    )
    private val longName = otherFrames + ("伊犁哈萨克自治州" to "新疆维吾尔自治区")
    private val shortName = otherFrames + ("武汉" to "湖北省")

    @Test
    fun narrowPageWithLargeText() = checkPage(256, 414, 5, 1.8f)

    @Test
    fun standardPageWithThreeStamps() = checkPage(349, 517, 3, 1f)

    @Test
    fun largePageWithFiveStamps() = checkPage(420, 622, 5, 1f)

    @Test
    fun widePageWithLargeText() = checkPage(418, 254, 5, 1.5f, cities = longName)

    @Test
    fun ticketStubWithLongCityNameAndFourOtherFrames() = checkPage(320, 468, 5, 1.3f, cities = longName)

    @Test
    fun ticketStubWithShortCityNameAndFourOtherFrames() = checkPage(350, 518, 5, 1f, cities = shortName)

    @Test
    fun twoStampsAtMaximumFontScale() = checkPage(258, 396, 2, 2f, totalPages = 112)

    @Test
    fun singleStampOnSquarePage() = checkPage(350, 350, 1, 1f)

    @Test
    fun fourStampsOnStandardPage() = checkPage(348, 514, 4, 1f)

    @Test
    fun rectangularStationPlateSharesAPageWithSquareStamps() = checkPage(
        352, 521, 5, 1f,
        cities = listOf(
            "台州" to "浙江省",
            "温州" to "浙江省",
            "乐清" to "浙江省",
            "杭州" to "浙江省",
            "宁波" to "浙江省",
        ),
        seed = 15L,
        plateIndex = 2,
    )

    @Test
    fun emptyPageHintRemainsReachableInAShortWindow() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                RailFocusTheme {
                    Box(Modifier.size(256.dp, 254.dp)) {
                        CityStampPage(pageNumber = 2, totalPages = 2, page = null, onStampClick = {})
                    }
                }
            }
        }
        compose.onNodeWithText("尚待落印").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("首枚城市特色纪念章", substring = true).performScrollTo().assertIsDisplayed()
    }

    private fun checkPage(
        width: Int,
        height: Int,
        count: Int,
        fontScale: Float,
        totalPages: Int = 12,
        cities: List<Pair<String, String>> = firstSet,
        seed: Long = width.toLong(),
        plateIndex: Int = -1,
    ) {
        val stamps = cities.take(count).mapIndexed { index, (city, province) ->
            VisitedCityStamp(city, province, 1797883200000L + index * 86400000L, 1, city)
        }
        val clicks = mutableListOf<String>()
        compose.setContent {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val scale = minOf(constraints.maxWidth.toFloat() / width, constraints.maxHeight.toFloat() / height)
                CompositionLocalProvider(LocalDensity provides Density(scale, fontScale)) {
                    RailFocusTheme {
                        Box(Modifier.size(width.dp, height.dp).testTag("paper")) {
                            CityStampPage(
                                pageNumber = 2,
                                totalPages = totalPages,
                                page = PassportStampPage(0, stamps, seed),
                                onStampClick = { clicks += it.city },
                            )
                        }
                    }
                }
            }
        }
        val paper = compose.onNodeWithTag("paper")
        val bounds = paper.fetchSemanticsNode().boundsInRoot
        val stampNodes = stamps.map { compose.onNodeWithText(it.city) }
        val frames = stampNodes.map { it.fetchSemanticsNode().boundsInRoot }
        for ((index, frame) in frames.withIndex()) {
            assertTrue(frame.left > bounds.left && frame.right < bounds.right)
            assertTrue(frame.top > bounds.top && frame.bottom < bounds.bottom)
            if (index == plateIndex) {
                assertTrue(frame.width > frame.height * 1.3f)
            } else {
                assertEquals(frame.width, frame.height, 1f)
            }
            assertTrue(frames.take(index).none { it.overlaps(frame) })
            stampNodes[index].performTouchInput { click(Offset(this.width * 0.15f, this.height * 0.5f)) }
        }
        compose.runOnIdle { assertEquals(stamps.map { it.city }, clicks) }

        val texts = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        compose.runOnIdle {
            assertEquals(2 + 4 * count, texts.size)
            for (node in texts) {
                val layouts = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
                val layout = layouts.single()
                val text = layout.layoutInput.text.text
                assertEquals(text, 1, layout.lineCount)
                assertEquals(text, text.length, layout.getLineEnd(0))
                assertFalse(text, layout.isLineEllipsized(0) || layout.didOverflowHeight)
                val widthPx = layout.getLineRight(0) - layout.getLineLeft(0)
                assertTrue("$text ($widthPx > ${layout.size.width})", widthPx <= layout.size.width + 1f)
            }
        }
    }
}
