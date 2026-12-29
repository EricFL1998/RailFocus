package com.hsr.railfocus.ui.components

import com.hsr.railfocus.ui.components.map.MapLayer
import org.junit.Assert.assertTrue
import org.junit.Test

class MapLayerOrderTest {
    @Test
    fun routeAndMarkersStayAboveHistoryRegardlessOfLoadOrder() {
        val layers = listOf(
            MapLayer.OverlayGlow, MapLayer.OverlayLine, MapLayer.OverlayCore,
            MapLayer.RouteGlow, MapLayer.RouteCasing, MapLayer.RouteLine,
            MapLayer.StationDot, MapLayer.Location, MapLayer.Destination,
            MapLayer.StationLabel, MapLayer.DestinationLabel, MapLayer.Train,
        )
        assertTrue(layers.zipWithNext().all { (lower, upper) -> lower.zIndex < upper.zIndex })
    }
}
