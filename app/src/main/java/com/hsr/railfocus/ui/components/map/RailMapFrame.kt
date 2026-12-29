package com.hsr.railfocus.ui.components.map

import com.hsr.railfocus.util.GeoPoint
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

internal data class MapInsets(val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0)
internal data class RailMapFrame(val center: GeoPoint, val zoom: Double)

/**
 * Find the SDK zoom that shows the fitted frame's horizontal span. AMap's span changes
 * linearly between adjacent zoom levels, with different slopes at different levels.
 * Only query the projection, never move the camera to take a measurement.
 */
internal fun RailMapFrame.fittedAmapZoom(
    widthDp: Double,
    delta: Double,
    minZoom: Double,
    maxZoom: Double,
    spanAt: (Double) -> Double?,
): Double {
    val desired = 360.0 * widthDp / (512 * 2.0.pow(zoom))
    val estimate = zoom + delta
    val lower = minZoom + delta
    val upper = maxZoom + delta
    fun span(level: Double) = spanAt(level)?.takeIf { it.isFinite() && it > 0.0 }
    var level = floor(estimate).coerceIn(lower, upper)
    var width = span(level) ?: return estimate
    if (width == desired) return level
    val zoomIn = width > desired
    while (true) {
        val next = if (zoomIn) minOf(floor(level) + 1, upper) else maxOf(ceil(level) - 1, lower)
        if (next == level) return level
        val nextWidth = span(next) ?: return estimate
        if (nextWidth == width || (nextWidth < width) != zoomIn) return estimate
        if (desired in minOf(width, nextWidth)..maxOf(width, nextWidth)) {
            return level + (next - level) * (desired - width) / (nextWidth - width)
        }
        level = next
        width = nextWidth
    }
}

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
