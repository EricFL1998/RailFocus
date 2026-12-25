package com.hsr.railfocus.ui.home.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FrequentFlyerCardTest {

    @Test
    fun dragRightAndDownMatchesAndroid3dSignConvention() {
        val pose = computeCardDragPose(
            dragX = 180f,
            dragY = 120f,
            touchNormX = 0f,
            touchNormY = 0f,
            cardWidthPx = 900f,
            cardHeightPx = 567f,
            maxOffsetXPx = 30f,
            maxOffsetYPx = 45f,
        )
        assertTrue("Expected positive tiltY on right drag, got ${pose.tiltYDeg}", pose.tiltYDeg > 0f)
        assertTrue("Expected positive offsetX on right drag, got ${pose.offsetXPx}", pose.offsetXPx > 0f)
        assertTrue("Expected negative tiltX on down drag, got ${pose.tiltXDeg}", pose.tiltXDeg < 0f)
        assertTrue("Expected positive offsetY on down drag, got ${pose.offsetYPx}", pose.offsetYPx > 0f)
    }

    @Test
    fun dragLeftAndUpIsSymmetricAndBounded() {
        val extreme = computeCardDragPose(
            dragX = -50_000f,
            dragY = -50_000f,
            touchNormX = -1f,
            touchNormY = -1f,
            cardWidthPx = 900f,
            cardHeightPx = 567f,
            maxOffsetXPx = 30f,
            maxOffsetYPx = 45f,
        )
        assertTrue(extreme.tiltYDeg < 0f)
        assertTrue(extreme.tiltXDeg > 0f)
        assertTrue(abs(extreme.tiltYDeg) <= MaxCardTiltYDeg + 0.001f)
        assertTrue(abs(extreme.tiltXDeg) <= MaxCardTiltXDeg + 0.001f)
        assertTrue(abs(extreme.rollZDeg) <= MaxCardRollZDeg + 0.001f)
        assertTrue(abs(extreme.offsetXPx) <= 30.001f)
        assertTrue(abs(extreme.offsetYPx) <= 45.001f)
    }

    @Test
    fun centerPressWithoutDragRemainsNeutralAndCornerPressGivesSubtleLever() {
        val neutral = computeCardDragPose(
            dragX = 0f,
            dragY = 0f,
            touchNormX = 0f,
            touchNormY = 0f,
            cardWidthPx = 900f,
            cardHeightPx = 567f,
            maxOffsetXPx = 30f,
            maxOffsetYPx = 45f,
        )
        assertEquals(0f, neutral.tiltXDeg, 0.0001f)
        assertEquals(0f, neutral.tiltYDeg, 0.0001f)
        assertEquals(0f, neutral.offsetXPx, 0.0001f)
        assertEquals(0f, neutral.offsetYPx, 0.0001f)

        val topRightPress = computeCardDragPose(
            dragX = 0f,
            dragY = 0f,
            touchNormX = 0.8f,
            touchNormY = -0.8f,
            cardWidthPx = 900f,
            cardHeightPx = 567f,
            maxOffsetXPx = 30f,
            maxOffsetYPx = 45f,
        )
        assertTrue(topRightPress.tiltYDeg > 0f)
        assertTrue(topRightPress.tiltXDeg > 0f)
        assertEquals(0f, topRightPress.offsetXPx, 0.0001f)
        assertEquals(0f, topRightPress.offsetYPx, 0.0001f)
    }

    @Test
    fun cardSlabThicknessExposesPhysicallyCorrectEdge() {
        val flat = computeCardSlabOffset(tiltXDeg = 0f, tiltYDeg = 0f, thicknessPx = 10f)
        assertEquals(0f, flat.x, 0.0001f)
        assertEquals(0f, flat.y, 0.0001f)

        val rightTilt = computeCardSlabOffset(tiltXDeg = 0f, tiltYDeg = 20f, thicknessPx = 10f)
        assertTrue("Right tilt should expose left edge, got ${rightTilt.x}", rightTilt.x < 0f)

        val upTilt = computeCardSlabOffset(tiltXDeg = 18f, tiltYDeg = 0f, thicknessPx = 10f)
        assertTrue(upTilt.y > 0f)
    }

    @Test
    fun specularCenterMovesOppositeTiltAngle() {
        val neutral = computeSpecularCenter(0f, 0f)
        val rightTilt = computeSpecularCenter(0f, 20f)
        val upTilt = computeSpecularCenter(15f, 0f)
        assertTrue(rightTilt.x < neutral.x)
        assertTrue(upTilt.y > neutral.y)
    }

    @Test
    fun rimLightFadesContinuouslyThroughTheOldDirectionSwitch() {
        assertEquals(0f, computeRimTiltWeight(0f, 1f), 0f)
        for (axisMax in listOf(MaxCardTiltXDeg, MaxCardTiltYDeg)) {
            val formerSwitch = axisMax * 0.03f
            val before = computeRimTiltWeight(formerSwitch - 0.01f, 1f)
            val after = computeRimTiltWeight(formerSwitch + 0.01f, 1f)
            assertTrue(before > 0f && after > before)
            assertTrue(after - before < 0.001f)
            assertTrue(after < 0.02f)
            assertEquals(1f, computeRimTiltWeight(axisMax, 1.1f), 0f)
        }
    }

    @Test
    fun springOvershootCannotRelightTheOppositeEdgeAfterLanding() {
        // 大角度松手时，卡面会向反方向回弹几度，此时抬升动画已接近结束。
        val rebound = 4f
        assertEquals(0f, computeRimTiltWeight(rebound, -0.02f), 0f)
        assertEquals(0f, computeRimTiltWeight(rebound, 0f), 0f)
        assertTrue(computeRimTiltWeight(rebound, 0.04f) < 0.001f)
        assertTrue(computeRimTiltWeight(rebound, 1f) > 0.1f)
    }
}
