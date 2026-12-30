package com.hsr.railfocus.ui.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CarriageLayoutTest {
    @Test
    fun rowsStayProgressivelyFurtherApartAcrossScreenSizes() {
        val second = CarriageLayout(5, HsrCoachClass.SECOND)
        val first = CarriageLayout(5, HsrCoachClass.FIRST)
        val business = CarriageLayout(4, HsrCoachClass.BUSINESS)
        assertTrue(second.pitch < 86f)
        assertTrue(second.pitch < first.pitch && first.pitch < business.pitch)
        for (width in 360..1400) {
            val compact = second.forLandscape(width.toFloat()).pitch
            val wide = first.forLandscape(width.toFloat()).pitch
            val suite = business.forLandscape(width.toFloat()).pitch
            assertTrue("width=$width", compact < wide && wide < suite)
        }
    }

    @Test
    fun landscapeAddsWholeColumnsWithoutChangingPassengerGroups() {
        for (coach in HsrCoachClass.entries) {
            val base = CarriageLayout(coach.rows, coach)
            val counts = when (coach) {
                HsrCoachClass.SECOND -> listOf(9, 10, 12, 12)
                HsrCoachClass.FIRST -> listOf(8, 9, 11, 11)
                HsrCoachClass.BUSINESS -> listOf(4, 5, 5, 6)
            }
            for ((viewport, count) in listOf(640f, 680f, 790f, 804f).zip(counts)) {
                val scene = base.forLandscape(viewport)
                assertEquals(count, scene.columnCount)
                assertEquals(count * base.lanes.size, scene.seatCount)
                assertEquals(base.lanes, scene.lanes)
                assertEquals(coach.rows, base.columnCount)
                assertEquals(viewport + 2f * SEATS_START, scene.width, 0.001f)
                assertTrue(scene.pitch in coach.landscapePitch)
                val windows = when (count) {
                    in 4..5 -> 2
                    in 6..9 -> 3
                    else -> 4
                }
                assertEquals(windows, scene.windowStarts.size)
                for ((i, x) in scene.windowStarts.withIndex()) {
                    val gap = scene.windowWidth(x)
                    assertTrue(gap >= 2 * scene.pitch - 12.001f)
                    val next = scene.windowStarts.getOrNull(i + 1)
                        ?: (SEATS_START + scene.columnCount * scene.pitch + 4f)
                    assertEquals(next, x + gap + 12f, 0.001f)
                }
                for (column in 1 until scene.columnCount) {
                    val gap = scene.rowXFromHead(column - 1) - scene.rowXFromHead(column)
                    assertEquals(scene.pitch, gap, 0.001f)
                }
            }
        }
    }

    @Test
    fun nextColumnWaitsForTheFullMinimumPitchAlongsideLuggage() {
        for (coach in HsrCoachClass.entries) {
            val base = CarriageLayout(coach.rows, coach)
            val required = (coach.rows + 1) * coach.landscapePitch.start + 48f
            val before = base.forLandscape(required - 0.25f)
            assertEquals(coach.rows, before.columnCount)
            assertEquals(coach.landscapePitch.endInclusive, before.pitch, 0.001f)
            assertEquals(required - 0.25f + 2f * SEATS_START, before.width, 0.001f)
            val after = base.forLandscape(required)
            assertEquals(coach.rows + 1, after.columnCount)
            assertEquals(coach.landscapePitch.start, after.pitch, 0.001f)
            assertEquals(required + 2f * SEATS_START, after.width, 0.001f)
        }
    }

    @Test
    fun aLongCoachKeepsItsExistingSeatsAndCanStillPan() {
        val cabin = CarriageLayout(13, HsrCoachClass.SECOND)
        assertSame(cabin, cabin.forLandscape(804f))
        assertSame(cabin, cabin.forLandscape(cabin.width - 2f * SEATS_START))
    }
}
