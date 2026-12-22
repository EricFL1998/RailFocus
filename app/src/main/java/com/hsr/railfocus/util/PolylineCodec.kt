package com.hsr.railfocus.util

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 轻量纯 Kotlin 地理坐标（WGS-84），不依赖 Android/MapLibre 类型，便于纯 JVM 单元测试。
 */
data class GeoPoint(
    val lat: Double,
    val lng: Double,
)

/**
 * Google Encoded Polyline 编解码与沿真实铁路曲线弧长插值工具。
 */
object PolylineCodec {
    private const val EARTH_RADIUS_KM = 6371.0088

    fun decode(encoded: String, precision: Int = 5): List<GeoPoint> {
        if (encoded.isEmpty()) return emptyList()
        var factor = 1.0
        repeat(precision) { factor *= 10.0 }

        val points = ArrayList<GeoPoint>(encoded.length / 4 + 2)
        var index = 0
        val len = encoded.length
        var lat = 0
        var lng = 0

        while (index < len) {
            var result = 0
            var shift = 0
            var b: Int
            do {
                if (index >= len) return points
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lat += dLat

            result = 0
            shift = 0
            do {
                if (index >= len) return points
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lng += dLng

            points.add(GeoPoint(lat / factor, lng / factor))
        }
        return points
    }

    fun encode(points: List<GeoPoint>, precision: Int = 5): String {
        if (points.isEmpty()) return ""
        var factor = 1.0
        repeat(precision) { factor *= 10.0 }

        val sb = StringBuilder(points.size * 6)
        var prevLat = 0
        var prevLng = 0
        for (pt in points) {
            val iLat = (pt.lat * factor).roundToInt()
            val iLng = (pt.lng * factor).roundToInt()
            encodeDelta(iLat - prevLat, sb)
            encodeDelta(iLng - prevLng, sb)
            prevLat = iLat
            prevLng = iLng
        }
        return sb.toString()
    }

    private fun encodeDelta(diff: Int, sb: StringBuilder) {
        var v = if (diff < 0) (diff shl 1).inv() else (diff shl 1)
        while (v >= 0x20) {
            sb.append(((0x20 or (v and 0x1f)) + 63).toChar())
            v = v ushr 5
        }
        sb.append((v + 63).toChar())
    }

    fun haversineKm(a: GeoPoint, b: GeoPoint): Double {
        val p1 = a.lat * PI / 180.0
        val p2 = b.lat * PI / 180.0
        val dp = (b.lat - a.lat) * PI / 180.0
        val dl = (b.lng - a.lng) * PI / 180.0
        val sinDp = sin(dp * 0.5)
        val sinDl = sin(dl * 0.5)
        val h = sinDp * sinDp + cos(p1) * cos(p2) * sinDl * sinDl
        return 2.0 * EARTH_RADIUS_KM * atan2(sqrt(h), sqrt(max(0.0, 1.0 - h)))
    }

    fun bearingDegrees(start: GeoPoint, end: GeoPoint): Float {
        val lat1 = start.lat * PI / 180.0
        val lon1 = start.lng * PI / 180.0
        val lat2 = end.lat * PI / 180.0
        val lon2 = end.lng * PI / 180.0
        val dLon = lon2 - lon1
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = atan2(y, x) * 180.0 / PI
        return (((deg + 360.0) % 360.0)).toFloat()
    }
}

/**
 * 预计算累计弧长表的真实铁路折线，支持 O(log N) 按比例/按公里精确定位及平滑切线航向。
 */
class TrackPolyline(val points: List<GeoPoint>) {
    private val cumulativeKm: DoubleArray = DoubleArray(points.size).also { arr ->
        var acc = 0.0
        for (i in 1 until points.size) {
            acc += PolylineCodec.haversineKm(points[i - 1], points[i])
            arr[i] = acc
        }
    }

    val totalKm: Double
        get() = if (cumulativeKm.isEmpty()) 0.0 else cumulativeKm[cumulativeKm.lastIndex]

    fun pointAtFraction(fraction: Double): GeoPoint {
        if (points.isEmpty()) return GeoPoint(0.0, 0.0)
        if (points.size == 1) return points[0]
        val clamped = fraction.coerceIn(0.0, 1.0)
        return pointAtDistanceKm(clamped * totalKm)
    }

    fun pointAtDistanceKm(distanceKm: Double): GeoPoint {
        if (points.isEmpty()) return GeoPoint(0.0, 0.0)
        if (points.size == 1 || totalKm <= 1e-9) return points[0]
        if (distanceKm <= 0.0) return points.first()
        if (distanceKm >= totalKm) return points.last()

        // 二分查找 cumulativeKm[lo] <= distanceKm < cumulativeKm[lo + 1]
        var lo = 0
        var hi = cumulativeKm.lastIndex
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (cumulativeKm[mid] <= distanceKm) lo = mid else hi = mid
        }

        val segStart = cumulativeKm[lo]
        val segLen = cumulativeKm[lo + 1] - segStart
        val t = if (segLen > 1e-9) ((distanceKm - segStart) / segLen).coerceIn(0.0, 1.0) else 0.0
        val p0 = points[lo]
        val p1 = points[lo + 1]
        return GeoPoint(
            lat = p0.lat + (p1.lat - p0.lat) * t,
            lng = p0.lng + (p1.lng - p0.lng) * t,
        )
    }

    /**
     * 计算给定比例处的精确位置与平滑切线航向（用前后窗口弦线消除微小折点抖动）。
     */
    fun positionAndBearingAtFraction(
        fraction: Double,
        tangentWindowKm: Double = 0.8,
    ): Pair<GeoPoint, Float> {
        if (points.isEmpty()) return GeoPoint(0.0, 0.0) to 0f
        if (points.size == 1 || totalKm <= 1e-9) return points[0] to 0f

        val s = fraction.coerceIn(0.0, 1.0) * totalKm
        val pos = pointAtDistanceKm(s)
        val halfWindow = min(tangentWindowKm, max(totalKm * 0.12, 0.05))
        val backS = max(0.0, s - halfWindow)
        val fwdS = min(totalKm, s + halfWindow)
        val backPt = pointAtDistanceKm(backS)
        val fwdPt = pointAtDistanceKm(fwdS)
        val bearing = if (backPt == fwdPt) {
            PolylineCodec.bearingDegrees(points.first(), points.last())
        } else {
            PolylineCodec.bearingDegrees(backPt, fwdPt)
        }
        return pos to bearing
    }
}
