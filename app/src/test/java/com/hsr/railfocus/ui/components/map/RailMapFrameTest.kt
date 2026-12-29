package com.hsr.railfocus.ui.components.map

import com.hsr.railfocus.util.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.pow
import kotlin.math.tan

class RailMapFrameTest {
    @Test
    fun bothStationsFitBetweenStatusAndJourneyPanel() {
        val stations = listOf(GeoPoint(32.2, 118.8), GeoPoint(31.9, 118.8))
        val frame = railMapFrame(stations, 320.0, 600.0, MapInsets(32, 112, 32, 230))
        fun north(lat: Double) = asinh(tan(Math.toRadians(lat))) / (2 * PI)
        val scale = 512 * 2.0.pow(frame.zoom)
        val ys = stations.map { 300 + (north(frame.center.lat) - north(it.lat)) * scale }
        assertEquals(112.0 + 24, ys.first(), 0.01)
        assertEquals(600.0 - 230 - 24, ys.last(), 0.01)
        assertTrue(frame.zoom > 7.5)
    }

    @Test
    fun homeAndCabinUseTheSameScaleWithDifferentInsets() {
        val stop = GeoPoint(24.91, 118.6)
        val cabin = railMapFrame(listOf(stop), 300.0, 100.0, MapInsets(), 8.78)
        assertEquals(stop.lat, cabin.center.lat, 1e-8)
        assertEquals(stop.lng, cabin.center.lng, 1e-8)
        val shifted = railMapFrame(listOf(stop), 360.0, 720.0, MapInsets(80, 48, 24, 144), 8.78)
        assertEquals(cabin.zoom, shifted.zoom, 0.0)
        assertTrue(shifted.center.lat < stop.lat && shifted.center.lng < stop.lng)
    }

    @Test
    fun degenerateAndLongRoutesHaveFiniteBoundedZoom() {
        val stop = GeoPoint(32.0, 118.0)
        val same = railMapFrame(listOf(stop, stop), 320.0, 600.0, MapInsets())
        assertEquals(8.0, same.zoom, 0.0)
        val long = railMapFrame(listOf(stop, GeoPoint(48.0, 86.0)), 320.0, 600.0, MapInsets())
        assertTrue(long.zoom in 3.5..7.5)
    }
}
