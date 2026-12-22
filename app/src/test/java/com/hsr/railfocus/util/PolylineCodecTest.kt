package com.hsr.railfocus.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolylineCodecTest {

    @Test
    fun encodeAndDecode_roundTripsChineseRailCoordinates() {
        val original = listOf(
            GeoPoint(39.86519, 116.37851),
            GeoPoint(39.51234, 116.70123),
            GeoPoint(39.05789, 117.06012),
            GeoPoint(31.19402, 121.32045),
        )
        val encoded = PolylineCodec.encode(original)
        val decoded = PolylineCodec.decode(encoded)

        assertEquals(original.size, decoded.size)
        for (i in original.indices) {
            assertEquals(original[i].lat, decoded[i].lat, 1e-5)
            assertEquals(original[i].lng, decoded[i].lng, 1e-5)
        }
    }

    @Test
    fun decode_emptyString_returnsEmptyList() {
        assertTrue(PolylineCodec.decode("").isEmpty())
    }

    @Test
    fun trackPolyline_interpolatesAlongCurveByArcLength() {
        // L 形折线：(30, 120) -> (30, 121) -> (31, 121)
        val p0 = GeoPoint(30.0, 120.0)
        val p1 = GeoPoint(30.0, 121.0)
        val p2 = GeoPoint(31.0, 121.0)
        val track = TrackPolyline(listOf(p0, p1, p2))

        val leg1 = PolylineCodec.haversineKm(p0, p1)
        val leg2 = PolylineCodec.haversineKm(p1, p2)
        assertEquals(leg1 + leg2, track.totalKm, 1e-3)

        // 恰好在拐点距离处应落到 p1
        val corner = track.pointAtDistanceKm(leg1)
        assertEquals(p1.lat, corner.lat, 1e-4)
        assertEquals(p1.lng, corner.lng, 1e-4)

        // 第一段中点应沿正东方向（航向 ~90°）
        val (mid1, bearing1) = track.positionAndBearingAtFraction((leg1 * 0.5) / track.totalKm)
        assertEquals(30.0, mid1.lat, 1e-3)
        assertEquals(120.5, mid1.lng, 1e-2)
        assertTrue("向东段航向应接近 90° (actual=$bearing1)", bearing1 in 85f..95f)

        // 第二段中点应沿正北方向（航向 ~0° 或 360°）
        val (mid2, bearing2) = track.positionAndBearingAtFraction((leg1 + leg2 * 0.5) / track.totalKm)
        assertEquals(30.5, mid2.lat, 1e-2)
        assertEquals(121.0, mid2.lng, 1e-3)
        assertTrue("向北段航向应接近 0°/360° (actual=$bearing2)", bearing2 < 5f || bearing2 > 355f)
    }
}
