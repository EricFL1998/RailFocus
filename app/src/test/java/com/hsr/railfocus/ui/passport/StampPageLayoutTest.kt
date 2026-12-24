package com.hsr.railfocus.ui.passport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class StampPageLayoutTest {
    private data class Bounds(val x: Double, val y: Double, val rx: Double, val ry: Double)

    @Test
    fun rotatedStampsFitWithoutOverlappingOnTallSquareAndWidePages() {
        val angles = listOf(-16f, 12.7f, -4.15f, 1.5f, 16f)
        for ((width, height) in listOf(198 to 335, 616 to 1090, 802 to 802, 1240 to 558, 733 to 138)) {
            for (count in 1..5) {
                for (seed in 0L..20L) {
                    val plates = if (seed % 2 == 0L) setOf(count / 2) else emptySet()
                    val placements = stampPlacements(width, height, angles.take(count), seed, plates)
                    assertEquals(count, placements.size)
                    val bounds = placements.mapIndexed { i, stamp ->
                        val angle = Math.toRadians(angles[i].toDouble())
                        val c = abs(cos(angle))
                        val s = abs(sin(angle))
                        val w = stamp.width / 2.0
                        val h = stamp.height / 2.0
                        assertTrue(w > 0 && h > 0)
                        assertEquals(i in plates, w > h)
                        val x = stamp.x + w
                        val y = stamp.y + h
                        val rx = w * c + h * s
                        val ry = w * s + h * c
                        assertTrue(x in rx..(width - rx))
                        assertTrue(y in ry..(height - ry))
                        Bounds(x, y, rx, ry)
                    }
                    for ((index, a) in bounds.withIndex()) {
                        for (b in bounds.take(index)) {
                            assertTrue(abs(a.x - b.x) >= a.rx + b.rx || abs(a.y - b.y) >= a.ry + b.ry)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun cityFramesAndAnglesVaryButAreStableAcrossVisits() {
        val cities = listOf("北京", "台州", "杭州", "海西蒙古族藏族自治州", "温州", "宁波", "苏州", "香港", "大理", "武汉", "乐清")
        val stamps = cities.map { CityStampCatalog.resolve(it, "") }
        assertEquals(StampShapeStyle.entries.toSet(), stamps.map { it.shapeStyle }.toSet())
        val angles = stamps.map { it.tiltDegrees }
        assertTrue(angles.all { abs(it) in 1.5f..16f })
        assertTrue(angles.min() < 0f && angles.max() > 0f)
        assertEquals(cities.size, angles.distinct().size)
        for ((city, spec) in cities.zip(stamps)) {
            val revisit = CityStampCatalog.resolve(" ${city}市 ", "")
            assertEquals(spec.shapeStyle, revisit.shapeStyle)
            assertEquals(spec.tiltDegrees, revisit.tiltDegrees, 0f)
        }
    }

    @Test
    fun changingPageSizeAndGoingBackRestoresTheSamePositions() {
        val tilts = listOf(-2f, 3f, 4f, 6f, 1f)
        val original = stampPlacements(840, 1350, tilts, 42L)
        val landscape = stampPlacements(1350, 840, tilts, 42L)
        assertTrue(original != landscape)
        assertEquals(original, stampPlacements(840, 1350, tilts, 42L))
    }

    @Test
    fun groupsAreDistinctEvenWhenIgnoringSmallPositionAndAngleChanges() {
        val expected = mapOf(
            3 to setOf("12", "21", "111"),
            4 to setOf("22", "121", "211", "112"),
            5 to setOf("122", "221", "131", "2111", "1112"),
        )
        val angles = listOf(15f, -7f, 1.5f, -16f, 11f)
        for ((width, height) in listOf(198 to 335, 800 to 1200, 802 to 802, 1240 to 558)) {
            for ((count, patterns) in expected) {
                val observed = (0L..80L).map { seed ->
                    val plates = if (seed % 2 == 0L) setOf(count / 2) else emptySet()
                    val stamps = stampPlacements(width, height, angles.take(count), seed, plates)
                    // 通过实际章心的距离分组，避免把左右镜像或同一行的小幅位移计为变化。
                    val centers = stamps.map {
                        if (width > height) it.x + it.width * 0.5f else it.y + it.height * 0.5f
                    }.sorted()
                    val groups = mutableListOf(1)
                    for ((a, b) in centers.zipWithNext()) {
                        if (b - a > maxOf(width, height) * 0.13f) groups.add(1)
                        else groups[groups.lastIndex]++
                    }
                    groups.joinToString("")
                }.toSet()
                assertEquals("$count stamps on $width x $height", patterns, observed)
            }
        }
    }

    @Test
    fun firstTwoStampsStillVaryWithSeed() {
        for (count in 1..2) {
            val layouts = (0L..50L).map { stampPlacements(800, 1200, List(count) { 5f }, it) }
            assertTrue(layouts.distinct().size > 40)
        }
    }

    @Test
    fun reopeningKeepsExactSameArrangementAndPlacements() {
        for (count in listOf(3, 4, 5, 60)) {
            val stamps = List(count) { VisitedCityStamp("站$it", "浙江省", 1234L + it, 1, "站$it") }
            val first = partitionStampsIntoPages(stamps)
            repeat(5) {
                val reopened = partitionStampsIntoPages(stamps)
                assertEquals(first, reopened)
                for ((a, b) in first.zip(reopened)) {
                    val tilts = a.stamps.map { CityStampCatalog.resolve(it.city, it.province).tiltDegrees }
                    assertEquals(
                        stampPlacements(840, 1350, tilts, a.layoutSeed, arrangement = a.arrangement),
                        stampPlacements(840, 1350, tilts, b.layoutSeed, arrangement = b.arrangement),
                    )
                }
            }
        }
    }

    @Test
    fun aBookUsesAllPatternsForEachCountBeforeRepeating() {
        val stamps = List(300) { VisitedCityStamp("站$it", "浙江省", 1234L, 1, "站$it") }
        val book = partitionStampsIntoPages(stamps)
        for (count in 3..5) {
            val layouts = book.filter { it.stamps.size == count }.map { it.arrangement }
            val options = StampArrangement.entries.filter { it.count == count }.toSet()
            assertTrue(layouts.size >= options.size * 2)
            assertTrue(layouts.zipWithNext().all { (a, b) -> a != b })
            for (cycle in layouts.chunked(options.size)) {
                assertEquals(cycle.size, cycle.distinct().size)
            }
        }
    }
}
