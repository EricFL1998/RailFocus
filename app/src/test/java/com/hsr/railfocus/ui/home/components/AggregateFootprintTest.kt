package com.hsr.railfocus.ui.home.components

import com.hsr.railfocus.domain.model.WeightedRouteSegment
import com.hsr.railfocus.util.GeoPoint
import org.junit.Assert.*
import org.junit.Test

class AggregateFootprintTest {
    @Test fun independentRoutesUseOneViewportWithoutFabricatedJoiningEdges() {
        val a = WeightedRouteSegment(listOf(GeoPoint(30.0, 120.0), GeoPoint(31.0, 121.0)), 2)
        val b = WeightedRouteSegment(listOf(GeoPoint(35.0, 110.0), GeoPoint(36.0, 112.0)), 1)
        val paths = projectFootprint(listOf(a, b), 300f, 140f, 8f)
        assertEquals(2, paths.size)
        assertEquals(listOf(2, 2), paths.map { it.size })
        assertTrue(paths.flatten().all { it.x in 7.999f..292.001f && it.y in 7.999f..132.001f })
        // Same north-up frame: east is at right, north at top, even across segments.
        assertTrue(paths[0][0].x > paths[1][0].x)
        assertTrue(paths[0][0].y > paths[1][0].y)
        assertTrue(paths[0][1].x > paths[0][0].x)
        assertTrue(paths[0][1].y < paths[0][0].y)
    }

    @Test fun absentAndCorruptCoordinatesNeverInventAPath() {
        val invalid = GeoPoint(Double.NaN, 121.0)
        assertTrue(projectFootprint(emptyList(), 300f, 140f, 8f).isEmpty())
        assertTrue(projectFootprint(listOf(WeightedRouteSegment(listOf(
            GeoPoint(30.0, 120.0), invalid, GeoPoint(30.1, 121.0)
        ), 1)), 300f, 140f, 8f).isEmpty())
        assertTrue(projectFootprint(listOf(WeightedRouteSegment(listOf(
            GeoPoint(30.0, 120.0), GeoPoint(31.0, 122.0)
        ), 0)), 300f, 140f, 8f).isEmpty())
        assertTrue(projectFootprint(listOf(WeightedRouteSegment(listOf(
            GeoPoint(30.0, 120.0), GeoPoint(30.0, 120.0)
        ), 1)), 300f, 140f, 8f).isEmpty())
    }

    @Test fun invalidGapIsSplitAndOneAxisRoutesRemainFinite() {
        val path = WeightedRouteSegment(listOf(
            GeoPoint(30.0, 120.0), GeoPoint(30.0, 121.0), GeoPoint(100.0, 120.0),
            GeoPoint(31.0, 120.0), GeoPoint(32.0, 120.0)
        ), 1)
        val projected = projectFootprint(listOf(path), 320f, 132f, 10f)
        assertEquals(listOf(2, 2), projected.map { it.size })
        assertTrue(projected.flatten().all { it.x.isFinite() && it.y.isFinite() })
        assertEquals(projected[0][0].y, projected[0][1].y, 0.001f)
        assertEquals(projected[1][0].x, projected[1][1].x, 0.001f)
    }
}
