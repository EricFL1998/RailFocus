package com.hsr.railfocus.ui.focus

import kotlin.random.Random
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarriageStrollTimerTest {
    @Test
    fun firstAndSubsequentSoloBreaksLeaveMinutesForSeatedWork() {
        val timer = CarriageStrollTimer(Random(42))
        repeat(8) {
            assertFalse(timer.advance(299_999L, seatedCount = 1))
            assertTrue(timer.advance(240_001L, seatedCount = 1))
        }
    }

    @Test
    fun emptyTimeDoesNotCountAndCrowdsDoNotCauseConstantStrolling() {
        val timer = CarriageStrollTimer(Random(12))
        assertFalse(timer.advance(3_600_000L, seatedCount = 0))
        assertFalse(timer.advance(74_999L, seatedCount = 45))
        assertTrue(timer.advance(60_001L, seatedCount = 45))
        assertFalse(timer.advance(10_000L, seatedCount = 45))
    }
}
