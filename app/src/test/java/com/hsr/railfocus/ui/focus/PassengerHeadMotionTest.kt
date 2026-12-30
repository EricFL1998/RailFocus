package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.PassengerActivity
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PassengerHeadMotionTest {
    @Test
    fun gazeFollowsTheHeightOfTheActivity() {
        assertEquals(0f, PassengerActivity.MUSIC.focusPitch)
        assertTrue(PassengerActivity.CODE.focusPitch > 0f)
        assertEquals(PassengerActivity.CODE.focusPitch, PassengerActivity.WORK.focusPitch)
        assertTrue(PassengerActivity.VIDEO.focusPitch > PassengerActivity.CODE.focusPitch)
        assertTrue(PassengerActivity.READ.focusPitch > PassengerActivity.VIDEO.focusPitch)
        assertTrue(PassengerActivity.WRITE.focusPitch > PassengerActivity.READ.focusPitch)
    }

    @Test
    fun briefSwaysGoBothWaysWithSmoothReturnsAndMostlyQuietTime() {
        val starts = mutableSetOf<Long>()
        for (seed in (0..16) + Int.MAX_VALUE) {
            var previous = passengerHeadSway(seed, 0L)
            var still = 0
            var left = false
            var right = false
            var firstStart = 0L
            for (ms in 16L..120_000L step 16L) {
                val sway = passengerHeadSway(seed, ms)
                assertTrue(abs(sway - previous) < 0.06f)
                if (sway == 0f) still++
                if (previous == 0f && sway != 0f && firstStart == 0L) firstStart = ms
                if (sway < -0.6f) left = true
                if (sway > 0.6f) right = true
                previous = sway
            }
            assertTrue(still > 6_000)
            assertTrue(left && right)
            assertTrue(firstStart > 0L)
            starts += firstStart
        }
        assertTrue(starts.size >= 16)
    }

    private fun glanceTimes(seed: Int, hours: Int): List<Long> {
        val times = mutableListOf<Long>()
        var active = false
        for (ms in 0L until hours * 3_600_000L step 100L) {
            val moving = passengerHeadYaw(seed, ms) != RESTING_HEAD_YAW
            if (moving && !active) times += ms
            active = moving
        }
        return times
    }

    @Test
    fun hourlyGlancesIncludeOneShortBurstAndLongQuietGaps() {
        for (seed in (0..48) + Int.MAX_VALUE) {
            val times = glanceTimes(seed, 4)
            val groups = mutableListOf<MutableList<Long>>()
            for (ms in times) {
                if (groups.isEmpty() || ms - groups.last().last() > 180_000L) {
                    groups.add(mutableListOf())
                }
                groups.last().add(ms)
            }

            // 采样从任意时刻开始，两端各可能截到半组动作。
            val complete = groups.drop(1).dropLast(1)
            val bursts = complete.indices.filter { complete[it].size > 1 }
            assertTrue(bursts.size >= 2)
            for (index in bursts) {
                val burst = complete[index]
                assertTrue(burst.size in 3..4)
                assertTrue(burst.last() - burst.first() in 119_900L..180_100L)
                assertTrue(burst.zipWithNext().all { (a, b) -> b - a >= 17_000L })
            }
            for ((a, b) in bursts.zipWithNext()) {
                assertEquals(5, complete.subList(a, b).sumOf { it.size })
            }
            for ((a, b) in complete.zipWithNext()) {
                assertTrue(b.first() - a.last() >= 360_000L)
            }
        }
    }

    @Test
    fun everyPassengerLooksBothWaysAndReturnsToRestWithoutJumps() {
        for (seed in 0..20) {
            var back = false
            var ahead = false
            for (start in glanceTimes(seed, 2).filter { it > 0 }) {
                var previous = RESTING_HEAD_YAW
                for (ms in start - 100L..start + 3_000L step 16L) {
                    val yaw = passengerHeadYaw(seed, ms)
                    assertTrue(yaw in 0.2f..1.48f)
                    assertTrue(abs(yaw - previous) < 0.05f)
                    if (yaw < 0.55f) back = true
                    if (yaw > 1.25f) ahead = true
                    previous = yaw
                }
                assertEquals(RESTING_HEAD_YAW, previous)
            }
            assertTrue(back && ahead)
        }
    }

    @Test
    fun adjacentIdsHaveDistinctTimelinesThatSurviveResampling() {
        val timelines = (0..20).map { seed ->
            val times = glanceTimes(seed, 2)
            assertEquals(times, glanceTimes(seed, 2))
            assertTrue(times.filter { it < 3_600_000L } != times.filter { it >= 3_600_000L }.map { it - 3_600_000L })
            times
        }
        assertEquals(timelines.size, timelines.distinct().size)
    }
}
