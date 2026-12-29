package com.hsr.railfocus.ui.components.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import com.amap.api.maps.AMap
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.Polyline
import com.amap.api.maps.model.PolylineOptions
import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.domain.model.RouteHeatTier
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.WeightedRouteSegment
import com.hsr.railfocus.util.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Explicit draw order, independent of when asynchronous route data arrives. */
internal enum class MapLayer {
    OverlayGlow, OverlayLine, OverlayCore,
    RouteGlow, RouteCasing, RouteLine,
    StationDot, Location, Destination, StationLabel, DestinationLabel, Train;

    val zIndex: Float get() = ordinal + 1f
}

private data class Track(val points: List<LatLng>, val tier: RouteHeatTier? = null)

private class RouteLayers(private val map: AMap, private val density: Float) {
    private val lines = mutableListOf<Pair<Polyline, Int>>()
    private val markers = mutableListOf<Marker>()
    var train: Marker? = null

    fun stroke(points: List<LatLng>, color: Int, width: Float, layer: MapLayer, alpha: Float = 1f) {
        if (points.size < 2 || width <= 0f) return
        val ink = ColorUtils.setAlphaComponent(color, (255 * alpha).toInt())
        val line = map.addPolyline(
            PolylineOptions().addAll(points).width(width * density).color(ink).zIndex(layer.zIndex)
                .lineCapType(PolylineOptions.LineCapType.LineCapRound)
                .lineJoinType(PolylineOptions.LineJoinType.LineJoinRound),
        ) ?: return
        lines += line to ink
    }

    fun marker(point: LatLng, bitmap: Bitmap, layer: MapLayer, anchor: Float = 0.5f, collide: Boolean = false): Marker? {
        val icon = BitmapDescriptorFactory.fromBitmap(bitmap)
        val marker = map.addMarker(
            MarkerOptions().position(point).icon(icon).anchor(0.5f, anchor).zIndex(layer.zIndex)
                .infoWindowEnable(false).isOpenCollisionDetection(collide),
        ) ?: return null
        marker.isClickable = false
        markers += marker
        return marker
    }

    fun opacity(value: Float) {
        val alpha = value.coerceIn(0f, 1f)
        lines.forEach { (line, color) ->
            line.color = ColorUtils.setAlphaComponent(color, ((color ushr 24) * alpha).toInt())
        }
        markers.forEach { it.setAlpha(alpha) }
    }

    fun clear() {
        lines.forEach { it.first.remove() }
        markers.forEach { it.remove() }
        lines.clear()
        markers.clear()
        train = null
    }
}

private fun stationDot(density: Float, primary: Int, paper: Int, location: Boolean): Bitmap {
    val size = ((if (location) 44 else 16) * density).toInt()
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun dot(radius: Float, color: Int) {
        paint.color = color
        canvas.drawCircle(size / 2f, size / 2f, radius * density, paint)
    }
    if (location) {
        dot(20f, ColorUtils.setAlphaComponent(primary, 42))
        dot(12f, ColorUtils.setAlphaComponent(primary, 85))
        dot(10.7f, paper)
        dot(7.5f, primary)
    } else {
        dot(7.8f, primary)
        dot(5.2f, paper)
    }
    return bitmap
}

@Composable
internal fun AmapRoute(
    map: AMap,
    route: List<Station>,
    segments: List<List<GeoPoint>>,
    overview: List<WeightedRouteSegment>,
    opacity: State<Float>?,
    train: Pair<GeoPoint, Float>?,
    location: GeoPoint?,
    stations: List<Station>,
    showStationMarkers: Boolean,
    maxLabels: Int,
    cabinInk: Pair<Int, Int>? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val colors = MaterialTheme.colorScheme
    val primary = cabinInk?.first ?: colors.primary.toArgb()
    val paper = cabinInk?.second ?: colors.surfaceContainerLowest.toArgb()
    val onPrimary = colors.onPrimary.toArgb()
    val dark = isDarkMapTheme(colors.background)
    val converter = remember(map) { AmapCoordinates(context) }
    val tracks by produceState<List<Track>>(emptyList(), map, route, segments, overview) {
        value = emptyList()
        if (route.size < 2 && overview.isEmpty()) return@produceState
        value = withContext(Dispatchers.Default) {
            val batch = AmapCoordinates(context)
            buildList {
                if (route.size > 1) {
                    val stitched = if (segments.size == route.lastIndex) RailGraph.stitchSegments(segments) else emptyList()
                    val points = stitched.takeIf { it.size > 1 } ?: route.map { GeoPoint(it.lat, it.lng) }
                    add(Track(points.map { ensureActive(); batch.point(it.lat, it.lng) }))
                }
                overview.forEach { segment ->
                    if (segment.points.size > 1) {
                        add(Track(segment.points.map { ensureActive(); batch.point(it) }, segment.tier))
                    }
                }
            }
        }
    }
    // 轨迹异步转换完成时只补画线路，不重新绘制站名、车站和终点图标。
    val lines = remember(map, density) { RouteLayers(map, density) }
    DisposableEffect(lines, tracks, colors, cabinInk) {
        tracks.forEach { (points, tier) ->
            if (tier == null) {
                lines.stroke(points, primary, 12f, MapLayer.RouteGlow, 0.12f)
                lines.stroke(points, paper, 7.2f, MapLayer.RouteCasing, 0.92f)
                lines.stroke(points, primary, 4.2f, MapLayer.RouteLine)
            } else {
                lines.stroke(points, tier.glowHex(dark).toColorInt(), tier.glowWidth, MapLayer.OverlayGlow, 0.18f)
                lines.stroke(points, tier.lineHex(dark).toColorInt(), tier.lineWidth, MapLayer.OverlayLine)
                lines.stroke(points, tier.coreHex.toColorInt(), tier.coreWidth, MapLayer.OverlayCore, tier.coreOpacity)
            }
        }
        opacity?.let { lines.opacity(it.value) }
        onDispose { lines.clear() }
    }
    val hasTrain = train != null
    val layers = remember(map, colors, density) { RouteLayers(map, density) }
    LaunchedEffect(lines, layers, opacity) {
        if (opacity != null) snapshotFlow { opacity.value }.collect {
            lines.opacity(it)
            layers.opacity(it)
        }
    }
    key(layers, route, stations, hasTrain, maxLabels, showStationMarkers, cabinInk) {
        DisposableEffect(Unit) {
            fun Station.coordinate() = converter.point(lat, lng)
            if (showStationMarkers && (stations.isNotEmpty() || route.size > 2)) {
                val dot = stationDot(density, primary, paper, false)
                (route.drop(1).dropLast(1) + stations).distinctBy { it.id }.forEach {
                    if (it.id != route.firstOrNull()?.id && it.id != route.lastOrNull()?.id) {
                        layers.marker(it.coordinate(), dot, MapLayer.StationDot)
                    }
                }
            }
            if (cabinInk == null && route.size >= 2) {
                val destination = route.last()
                layers.marker(
                    destination.coordinate(),
                    createExpressiveDestinationBitmap(context, primary, onPrimary, paper), MapLayer.Destination, 0.87f,
                )
                val labels = when {
                    hasTrain -> listOf(destination)
                    maxLabels < route.size -> route.take((maxLabels - 1).coerceAtLeast(0)) + destination
                    else -> route
                }
                if (maxLabels > 0) labels.forEach { station ->
                    val end = station.id == destination.id
                    val pill = createPillBitmap(
                        context, station.name, if (end) primary else paper,
                        if (end) onPrimary else colors.onSurface.toArgb(), if (end) onPrimary else primary,
                        if (end) null else colors.outlineVariant.toArgb(),
                    )
                    val icon = createBitmap(pill.width, pill.height + ((if (end) 38 else 18) * density).toInt())
                    Canvas(icon).drawBitmap(pill, 0f, 0f, null)
                    layers.marker(station.coordinate(), icon, if (end) MapLayer.DestinationLabel else MapLayer.StationLabel, 1f,
                        collide = !end && station != route.first())
                }
                if (train != null) {
                    layers.train = layers.marker(
                        converter.point(train.first), createExpressiveTrainPuckBitmap(context, primary, paper), MapLayer.Train,
                    )
                }
            }
            opacity?.let { layers.opacity(it.value) }
            onDispose { layers.clear() }
        }
        LaunchedEffect(train) {
            if (train != null) layers.train?.apply {
                position = converter.point(train.first)
                rotateAngle = -train.second
            }
        }
    }
    DisposableEffect(location, map, primary, paper, density) {
        val layer = RouteLayers(map, density)
        if (location != null) {
            layer.marker(converter.point(location), stationDot(density, primary, paper, true), MapLayer.Location)
        }
        onDispose { layer.clear() }
    }
}
