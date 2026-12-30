package com.hsr.railfocus.ui.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FestivalFireworkTest {
    @Test
    fun intervalsVaryAroundHalfAnHourAndReopeningKeepsTheSchedule() {
        val waits = mutableListOf<Int>()
        for (seed in 0L..99L) {
            var previous = 0
            for (second in 1..14_400 step 30) {
                val launch = lastFireworkSecond(seed, second)
                if (launch == previous) continue
                assertEquals(previous, lastFireworkSecond(seed, launch - 1))
                assertEquals(launch, lastFireworkSecond(seed, launch))
                waits.add(launch - previous)
                previous = launch
            }
        }
        assertTrue(waits.all { it in 1_200..2_400 })
        assertTrue(waits.toSet().size > 100)
        assertEquals(1_800.0, waits.average(), 65.0)
    }
}
