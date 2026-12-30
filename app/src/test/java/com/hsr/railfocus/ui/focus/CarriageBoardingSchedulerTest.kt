package com.hsr.railfocus.ui.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CarriageBoardingSchedulerTest {

    @Test
    fun `single passenger boards leisurely at standard walk speed`() {
        val plan = CarriageBoardingScheduler.computePlan(1)
        assertEquals(CarriageBoardingScheduler.SINGLE_WALK_MS, plan.walkDurationMs)
        assertEquals(0L, plan.staggerMs)
        assertEquals(CarriageBoardingScheduler.SINGLE_WALK_MS, plan.totalWindowMs)
    }

    @Test
    fun `large groups speed up automatically to finish within fixed total budget`() {
        val counts = listOf(2, 4, 8, 15, 40)
        var prevWalk = CarriageBoardingScheduler.SINGLE_WALK_MS
        for (n in counts) {
            val plan = CarriageBoardingScheduler.computePlan(n)
            assertTrue(
                "Total boarding window for n=$n (${plan.totalWindowMs}ms) must not exceed ${CarriageBoardingScheduler.MAX_TOTAL_BOARDING_MS}ms",
                plan.totalWindowMs <= CarriageBoardingScheduler.MAX_TOTAL_BOARDING_MS,
            )
            assertTrue(
                "Walk duration should speed up (or hit minimum floor) as group grows: n=$n",
                plan.walkDurationMs <= prevWalk,
            )
            prevWalk = plan.walkDurationMs
        }
    }

    @Test
    fun `zero passengers returns zero timing plan`() {
        val plan = CarriageBoardingScheduler.computePlan(0)
        assertEquals(0L, plan.totalWindowMs)
    }
}
