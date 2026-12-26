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
    fun reflectionFollowsTheNearEdgeOfTheCard() {
        val neutral = computeCardReflection(0f, 0f, 1f)
        val rightTilt = computeCardReflection(0f, 20f, 1f)
        val upTilt = computeCardReflection(15f, 0f, 1f)
        assertTrue(rightTilt.center.x < neutral.center.x)
        assertTrue(upTilt.center.y > neutral.center.y)
    }

    @Test
    fun reflectionsConcentrateAtObliqueAnglesAndClampAtTheLimit() {
        val flat = computeCardReflection(0f, 0f, 1f)
        val shallow = computeCardReflection(0f, MaxCardTiltYDeg / 2, 1f)
        val oblique = computeCardReflection(MaxCardTiltXDeg, MaxCardTiltYDeg, 1f)
        assertEquals(0f, flat.grazing, 0.0001f)
        assertTrue(shallow.grazing > flat.grazing && shallow.grazing < oblique.grazing)
        assertEquals(1f, oblique.grazing, 0.0001f)
        assertEquals(oblique, computeCardReflection(120f, 120f, 1.4f))
    }

    @Test
    fun reflectedLightMovesContinuouslyThroughFlatAndShallowTilts() {
        for (angle in listOf(0f, MaxCardTiltXDeg * 0.03f, MaxCardTiltYDeg * 0.03f)) {
            val before = computeCardReflection(angle - 0.01f, angle - 0.01f, 1f)
            val after = computeCardReflection(angle + 0.01f, angle + 0.01f, 1f)
            assertTrue((before.center - after.center).getDistance() < 0.001f)
            assertEquals(before.slope, after.slope, 0.001f)
            assertEquals(before.strength, after.strength, 0.001f)
        }
    }

    @Test
    fun springOvershootCannotRelightTheOppositeEdgeAfterLanding() {
        val rest = computeCardReflection(0f, 0f, 0f)
        assertEquals(rest, computeCardReflection(4f, -4f, -0.02f))
        assertEquals(rest, computeCardReflection(-4f, 4f, 0f))
        val rebound = computeCardReflection(4f, -4f, 0.04f)
        assertTrue((rebound.center - rest.center).getDistance() < 0.001f)
        assertEquals(rest.slope, rebound.slope, 0.001f)
        assertTrue(rebound.strength < 0.005f)
    }

    @Test
    fun idleDriftStopsWhileHeldAndResumesAtTheCurrentPhase() {
        val left = computeCardReflection(0f, 0f, 0f, idleDrift = -1f)
        val right = computeCardReflection(0f, 0f, 0f, idleDrift = 1f)
        assertTrue(left.center.x < right.center.x)
        assertEquals(
            computeCardReflection(18f, 20f, 1f, idleDrift = -1f),
            computeCardReflection(18f, 20f, 1.1f, idleDrift = 1f),
        )
        assertEquals(right, computeCardReflection(1f, 1f, 0f, idleDrift = 1f))
    }
}
