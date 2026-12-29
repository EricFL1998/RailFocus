package com.hsr.railfocus.ui.components.map

import com.hsr.railfocus.util.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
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
    fun routeFillsAvailableWidthAcrossDifferentAmapZoomLevels() {
        val widthDp = 1280.0 / 3
        // Longitude spans reported by the SDK on a 1280 px display at 3x density.
        val spans = mapOf(9.0 to 1.662094, 10.0 to 0.667968, 11.0 to 0.333984, 12.0 to 0.166992)
        for (distance in listOf(0.48, 0.19)) {
            val stations = listOf(GeoPoint(24.9, 118.55), GeoPoint(24.84, 118.55 - distance))
            val frame = railMapFrame(stations, widthDp, 952.0, MapInsets(32, 100, 32, 336))
            val zoom = frame.fittedAmapZoom(widthDp, 1.0, 3.5, 12.0, spans::get)
            val level = floor(zoom)
            val span = spans.getValue(level) + (zoom - level) * (spans.getValue(level + 1) - spans.getValue(level))
            assertEquals(944.0, 1280.0 * distance / span, 0.1)
        }
    }

    @Test
    fun unavailableProjectionFallsBackToTheOriginalZoom() {
        val frame = RailMapFrame(GeoPoint(32.0, 118.0), 8.6)
        for (span in listOf(null, 0.0, Double.NaN, 1.0)) {
            assertEquals(9.6, frame.fittedAmapZoom(360.0, 1.0, 3.5, 12.0) { span }, 0.0)
        }
    }

    @Test
    fun fittedZoomRespectsBothSdkLimits() {
        val frame = RailMapFrame(GeoPoint(32.0, 118.0), 8.6)
        assertEquals(13.0, frame.fittedAmapZoom(360.0, 1.0, 3.5, 12.0) { 50.0 / it }, 0.0)
        assertEquals(4.5, frame.fittedAmapZoom(360.0, 1.0, 3.5, 12.0) { 0.1 / it }, 0.0)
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
