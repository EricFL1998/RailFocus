package com.hsr.railfocus.ui.home.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.domain.model.FrequentFlyerState
import com.hsr.railfocus.domain.model.MembershipTier
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.ui.components.weather.WeatherPanel
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class FrequentFlyerMetalTest {
    @get:Rule
    val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun reducedMotionKeepsEveryFinishStillAndBelowClipping() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    // 保持每张卡片的正常排版，仅按可用像素缩放整组预览。
                    val density = minOf(constraints.maxWidth, constraints.maxHeight) / 800f
                    CompositionLocalProvider(LocalDensity provides Density(density), LocalReduceMotion provides true) {
                        Column(
                            Modifier.testTag("tiers").background(MaterialTheme.colorScheme.surface).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            MembershipTier.entries.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                    pair.forEach { tier ->
                                        FrequentFlyerCard(sample(tier), Modifier.width(360.dp).testTag(tier.name))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(100)
        val still = MembershipTier.entries.associateWith { tier ->
            compose.onNodeWithText(context.getString(tier.titleRes)).assertIsDisplayed()
            compose.onNodeWithTag(tier.name).finishSamples()
        }
        compose.mainClock.advanceTimeBy(3_000)
        still.forEach { (tier, first) ->
            val later = compose.onNodeWithTag(tier.name).finishSamples()
            assertTrue("减少动效时卡面应保持静止 $tier", difference(first, later) < 0.004)
        }
        save("tiers")
    }

    @Test
    fun sheenContinuesWithoutJumpingAfterOpeningOrReturningFromTickets() {
        compose.mainClock.autoAdvance = false
        val active = mutableStateOf(false)
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    FrequentFlyerCard(
                        sample(MembershipTier.GOLD),
                        Modifier.width(360.dp).testTag("gold"),
                        animateSheen = active.value,
                    )
                }
            }
        }
        val card = compose.onNodeWithTag("gold")
        fun switchSheen(enabled: Boolean): List<Float> {
            compose.runOnIdle { active.value = enabled }
            compose.mainClock.advanceTimeByFrame()
            return card.finishSamples()
        }

        compose.mainClock.advanceTimeBy(100)
        val opening = card.finishSamples()
        assertTrue("我的面板展开结束时高光不应跳动", difference(opening, switchSheen(true)) < 0.004)
        compose.mainClock.advanceTimeBy(2_400)
        val beforeTickets = card.finishSamples()
        assertTrue("展开后高光应缓慢移动", difference(opening, beforeTickets) > 0.005)
        assertTrue("打开票夹时应停在原位", difference(beforeTickets, switchSheen(false)) < 0.004)
        compose.mainClock.advanceTimeBy(4_000)
        val paused = card.finishSamples()
        assertTrue("票夹展开期间应暂停高光", difference(beforeTickets, paused) < 0.004)
        assertTrue("返回我的时高光应从原位继续", difference(paused, switchSheen(true)) < 0.004)
        compose.mainClock.advanceTimeBy(4_000)
        assertTrue("返回后高光应继续移动", difference(paused, card.finishSamples()) > 0.005)
    }

    @Test
    fun flatCardHasAnUnbrokenRimBetweenCorners() {
        compose.setContent {
            RailFocusTheme(darkTheme = true) {
                FrequentFlyerCard(
                    sample(MembershipTier.CLASSIC),
                    Modifier.width(320.dp).testTag("club"),
                    animateSheen = false,
                )
            }
        }
        val card = compose.onNodeWithTag("club").captureToImage().toPixelMap()
        // 只取四条直边最外层的像素，避免误采到圆角和内侧卡面。
        for (percent in 20..80) {
            val x = card.width * percent / 100
            val y = card.height * percent / 100
            val rim = listOf(card[x, 0], card[x, card.height - 1], card[0, y], card[card.width - 1, y])
            assertTrue("金属边不应在 $percent% 处断开", rim.all { it.green > 0.36f })
        }
    }

    @Test
    fun returningToTheCardResumesFogAndSheenFromTheCoveredFrame() {
        compose.mainClock.autoAdvance = false
        val covered = mutableStateOf(false)
        compose.setContent {
            RailFocusTheme(darkTheme = true) {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    WeatherPanel(condition = WeatherCondition.HEAVY_FOG, paused = covered.value) {
                        FrequentFlyerCard(
                            sample(MembershipTier.CLASSIC),
                            Modifier.width(320.dp).testTag("club"),
                            animateSheen = !covered.value,
                        )
                    }
                }
            }
        }
        val card = compose.onNodeWithTag("club")
        compose.mainClock.advanceTimeBy(2_400)
        val before = card.finishSamples()
        compose.runOnIdle { covered.value = true }
        compose.mainClock.advanceTimeBy(1_500)
        val paused = card.finishSamples()
        assertTrue("遮挡期间应保留天气和卡面光泽", difference(before, paused) < 0.004)
        compose.runOnIdle { covered.value = false }
        compose.mainClock.advanceTimeByFrame()
        assertTrue("返回首帧的亮度应连续", difference(paused, card.finishSamples()) < 0.004)
        compose.mainClock.advanceTimeBy(2_400)
        assertTrue("返回后光影应继续移动", difference(paused, card.finishSamples()) > 0.004)
    }

    @Test
    fun goldReflectionChangesWithTiltAndSettlesWhileHeld() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            RailFocusTheme {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    Box(
                        Modifier.testTag("stage").background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 20.dp, vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        FrequentFlyerCard(
                            sample(MembershipTier.GOLD),
                            Modifier.width(360.dp).testTag("gold"),
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(100)
        val gold = compose.onNodeWithTag("gold")
        val initial = gold.finishSamples()
        compose.mainClock.advanceTimeBy(3_200)
        val rest = gold.finishSamples()
        assertTrue("静置时光泽应缓慢移动", difference(initial, rest) > 0.005)
        save("stage", "gold_rest")
        gold.performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.32f, 0f))
        }
        compose.mainClock.advanceTimeBy(800)
        val tilted = gold.finishSamples()
        save("stage", "gold_tilt")
        compose.mainClock.advanceTimeBy(300)
        val held = gold.finishSamples()
        gold.performTouchInput { up() }
        assertTrue("倾斜时金属明暗应随之变化", difference(rest, tilted) > 0.012)
        assertTrue("握持角度稳定后卡面不应闪烁", difference(tilted, held) < 0.004)
    }

    private fun sample(tier: MembershipTier) = FrequentFlyerState(
        tier = tier,
        totalFocusMinutes = tier.requiredMinutes + ((tier.nextTier?.requiredMinutes ?: 42_000) - tier.requiredMinutes) / 3,
        daysUntilDowngrade = tier.validityDays / 2,
    )

    // 右侧中部不含文字、车标或边框，避免将字形、投影的位移当作反射变化。
    private fun SemanticsNodeInteraction.finishSamples(): List<Float> {
        val pixels = captureToImage().toPixelMap()
        val samples = buildList {
            for (x in 63..83) for (y in 32..65) {
                val p = pixels[pixels.width * x / 100, pixels.height * y / 100]
                add(0.213f * p.red + 0.715f * p.green + 0.072f * p.blue)
            }
        }
        assertTrue("卡面不应大面积过曝", samples.count { it > 0.98f } < samples.size / 20)
        return samples
    }

    private fun difference(a: List<Float>, b: List<Float>) = a.zip(b) { x, y -> abs(x - y) }.average()

    private fun save(tag: String, name: String = tag) {
        if (InstrumentationRegistry.getArguments().getString("captureShots") != "true") return
        val dir = File(context.externalCacheDir, "metal_shots").apply { mkdirs() }
        val bitmap = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
