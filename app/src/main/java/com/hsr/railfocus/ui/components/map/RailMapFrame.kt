package com.hsr.railfocus.ui.components.map

import com.hsr.railfocus.util.GeoPoint
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

internal data class MapInsets(val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0)
internal data class RailMapFrame(val center: GeoPoint, val zoom: Double)

/** Use a 512 dp world at zoom zero. Padding is part of the target. */
internal fun railMapFrame(
    points: List<GeoPoint>,
    widthDp: Double,
    heightDp: Double,
    insets: MapInsets,
    fixedZoom: Double? = null,
    minZoom: Double = 3.5,
    maxZoom: Double = 12.0,
): RailMapFrame {
    fun northing(lat: Double) = asinh(tan(Math.toRadians(lat.coerceIn(-85.0, 85.0)))) / (2 * PI)
    val west = points.minOf { it.lng } / 360
    val east = points.maxOf { it.lng } / 360
    val north = northing(points.maxOf { it.lat })
    val south = northing(points.minOf { it.lat })
    val width = (widthDp - insets.left - insets.right - 48).coerceAtLeast(1.0)
    val height = (heightDp - insets.top - insets.bottom - 48).coerceAtLeast(1.0)
    val fit = when {
        fixedZoom != null -> fixedZoom
        east == west && north == south -> 8.0
        else -> log2(minOf(width / (east - west), height / (north - south)) / 512)
    }
    val zoom = fit.coerceIn(minZoom, maxZoom)
    val world = 512 * 2.0.pow(zoom)
    val lng = ((east + west) / 2 + (insets.right - insets.left) / (2 * world)) * 360
    val y = (south + north) / 2 + (insets.top - insets.bottom) / (2 * world)
    return RailMapFrame(GeoPoint(Math.toDegrees(atan(sinh(2 * PI * y))), lng), zoom)
}
