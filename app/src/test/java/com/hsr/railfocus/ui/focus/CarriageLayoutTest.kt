package com.hsr.railfocus.ui.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CarriageLayoutTest {
    @Test
    fun landscapeAddsWholeColumnsWithoutChangingPassengerGroups() {
        for (coach in HsrCoachClass.entries) {
            val base = CarriageLayout(coach.rows, coach)
            for ((viewport, count) in listOf(640f to 7, 680f to 8, 790f to 9, 804f to 9)) {
                val scene = base.forLandscape(viewport)
                assertEquals(count, scene.columnCount)
                assertEquals(count * base.lanes.size, scene.seatCount)
                assertEquals(base.lanes, scene.lanes)
                assertEquals(coach.rows, base.columnCount)
                assertEquals(viewport + 2f * SEATS_START, scene.width, 0.001f)
                assertTrue(scene.pitch in 79f..88f)
                assertEquals(3, scene.windowStarts.size)
                for ((i, x) in scene.windowStarts.withIndex()) {
                    val gap = scene.windowWidth(x)
                    assertTrue(gap >= 2 * scene.pitch - 12.001f)
                    val next = scene.windowStarts.getOrNull(i + 1)
                        ?: (SEATS_START + scene.columnCount * scene.pitch + 4f)
                    assertEquals(next, x + gap + 12f, 0.001f)
                }
                for (column in 1 until scene.columnCount) {
                    val gap = scene.sceneX(seatCenter(column)) - scene.sceneX(seatCenter(column - 1))
                    assertEquals(scene.pitch, gap, 0.001f)
                }
            }
        }
    }

    @Test
    fun nextColumnWaitsForTheFullMinimumPitchAlongsideLuggage() {
        for (coach in HsrCoachClass.entries) {
            val base = CarriageLayout(coach.rows, coach)
            val required = (coach.rows + 1) * 79f + 48f
            val before = base.forLandscape(required - 0.25f)
            assertEquals(coach.rows, before.columnCount)
            assertEquals(88f, before.pitch, 0.001f)
            assertEquals(required - 0.25f + 2f * SEATS_START, before.width, 0.001f)
            val after = base.forLandscape(required)
            assertEquals(coach.rows + 1, after.columnCount)
            assertEquals(79f, after.pitch, 0.001f)
            assertEquals(required + 2f * SEATS_START, after.width, 0.001f)
        }
    }

    @Test
    fun aLongCoachKeepsItsExistingSeatsAndCanStillPan() {
        val cabin = CarriageLayout(12, HsrCoachClass.SECOND)
        assertSame(cabin, cabin.forLandscape(804f))
        assertSame(cabin, cabin.forLandscape(cabin.width - 2f * SEATS_START))
    }
}
