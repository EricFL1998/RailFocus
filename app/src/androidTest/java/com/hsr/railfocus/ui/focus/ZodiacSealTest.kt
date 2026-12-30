package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ZodiacSealTest {
    @get:Rule val compose = createComposeRule()

    private val cell = 120
    private val columns = 4

    private fun PixelMap.pixel(sign: SpringZodiac, x: Int, y: Int) =
        this[sign.ordinal % columns * cell + x, sign.ordinal / columns * cell + y]

    private fun difference(a: Color, b: Color) =
        abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue)

    @Test
    fun zodiacFollowsTheTwelveYearCycle() {
        assertEquals(12, SpringZodiac.entries.size)
        assertEquals(SpringZodiac.DRAGON, SpringZodiac.forYear(2024))
        assertEquals(SpringZodiac.HORSE, SpringZodiac.forYear(2026))
        assertEquals(SpringZodiac.GOAT, SpringZodiac.forYear(2027))
        for (year in 1972..2099) {
            assertEquals(SpringZodiac.forYear(year), SpringZodiac.forYear(year + 12))
        }
    }

    @Test
    fun allTwelveSealsAreDistinctAndTheCharacterStaysUprightInBothDirections() {
        val night = mutableStateOf(false)
        val leftward = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Canvas(Modifier.size((columns * cell).dp, (3 * cell).dp).testTag("zodiacSeals")) {
                    drawRect(if (night.value) Color(0xFF29313A) else Color(0xFFFFF5E4))
                    for (sign in SpringZodiac.entries) {
                        val cx = (sign.ordinal % columns + 0.5f) * cell
                        val cy = (sign.ordinal / columns + 0.5f) * cell
                        // 每格模拟一次整节车厢的镜像，保留生肖排列顺序。
                        scale(if (leftward.value) -1f else 1f, 1f, Offset(cx, cy)) {
                            drawZodiacSeal(cx, cy, 104f, sign, night.value, leftward.value)
                        }
                    }
                }
            }
        }

        fun capture() = compose.onNodeWithTag("zodiacSeals").captureToImage()
        for (dark in listOf(false, true)) {
            compose.runOnIdle {
                night.value = dark
                leftward.value = false
            }
            val sheet = capture()
            val forward = sheet.toPixelMap()
            compose.runOnIdle { leftward.value = true }
            val returning = capture().toPixelMap()
            for (sign in SpringZodiac.entries) {
                for (other in SpringZodiac.entries.take(sign.ordinal)) {
                    var changed = 0
                    for (y in 8 until 112) for (x in 8 until 112) {
                        if (difference(forward.pixel(sign, x, y), forward.pixel(other, x, y)) > 0.3f) changed++
                    }
                    assertTrue("生肖图案重复 $sign / $other night=$dark", changed > 16)
                }

                // 只比较菱形中央的福字，允许笔画边缘在镜像时产生少量抗锯齿差异。
                var uprightError = 0f
                var mirroredError = 0f
                for (y in 36 until 84) for (x in 36 until 84) {
                    val actual = returning.pixel(sign, x, y)
                    uprightError += difference(actual, forward.pixel(sign, x, y))
                    mirroredError += difference(actual, forward.pixel(sign, cell - 1 - x, y))
                }
                assertTrue("返程福字反向或缺失 $sign night=$dark", uprightError < mirroredError * 0.5f)
            }
        }
    }
}
