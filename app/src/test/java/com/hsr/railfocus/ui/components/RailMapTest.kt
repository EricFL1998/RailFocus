package com.hsr.railfocus.ui.components

import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.util.GeoPoint
import com.hsr.railfocus.util.TrackPolyline
import org.junit.Assert.assertEquals
import org.junit.Test

class RailMapTest {
    private val stops = listOf(
        Station(id = "a", name = "甲", lat = 31.0, lng = 118.0),
        Station(id = "b", name = "乙", lat = 31.0, lng = 120.0),
        Station(id = "c", name = "丙", lat = 32.0, lng = 120.0),
    )

    @Test
    fun trainFollowsTheBendBeforeMapProjection() {
        val track = TrackPolyline(listOf(GeoPoint(31.0, 118.0), GeoPoint(31.2, 119.0), GeoPoint(31.0, 120.0)))
        val (position, _) = interpolatePositionAndBearingAlongRoute(stops, listOf(track), 0.25f)
        assertEquals(31.2, position.lat, 0.00001)
        assertEquals(119.0, position.lng, 0.00001)
    }

    @Test
    fun missingTrackUsesStationCoordinatesAndClampsAtDestination() {
        val (position, bearing) = interpolatePositionAndBearingAlongRoute(stops, progress = 0.75f)
        assertEquals(GeoPoint(31.5, 120.0), position)
        assertEquals(0f, bearing, 0.01f)
        assertEquals(GeoPoint(32.0, 120.0), interpolatePositionAndBearingAlongRoute(stops, progress = 1.01f).first)
    }
}
