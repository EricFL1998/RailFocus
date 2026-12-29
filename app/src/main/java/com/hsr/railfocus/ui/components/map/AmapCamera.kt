package com.hsr.railfocus.ui.components.map

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.CoordinateConverter
import com.amap.api.maps.model.CameraPosition
import com.amap.api.maps.model.LatLng
import com.hsr.railfocus.ui.components.MapViewport
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.util.GeoPoint
import kotlin.math.log2

/** One mutable converter per thread/batch. Stored station and track coordinates always remain WGS84. */
internal class AmapCoordinates(context: Context) {
    private val converter = CoordinateConverter(context.applicationContext).from(CoordinateConverter.CoordType.GPS)
    fun point(lat: Double, lng: Double): LatLng = converter.coord(LatLng(lat, lng)).convert()
    fun point(value: GeoPoint) = point(value.lat, value.lng)
}

private class CameraState {
    var previous: CameraPosition? = null
    var overviewOrigin: CameraPosition? = null
}

@Composable
internal fun AmapCamera(
    map: AMap,
    size: IntSize,
    viewport: MapViewport,
    initial: GeoPoint,
    ready: Boolean,
    initialZoom: Double,
    minZoom: Double,
    maxZoom: Double,
    bounds: List<GeoPoint>,
    insets: MapInsets,
    overview: Pair<GeoPoint, Double>?,
    onReturned: () -> Unit,
    follow: GeoPoint?,
    approaching: Boolean,
    cabin: Boolean = false,
) {
    val state = remember(map) { CameraState() }
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val reduceMotion = LocalReduceMotion.current
    val returned by rememberUpdatedState(onReturned)
    val currentViewport by rememberUpdatedState(viewport)
    val converter = remember(map) { AmapCoordinates(context) }
    val width = size.width.toDouble() / density
    val height = size.height.toDouble() / density
    // Calibrate against the SDK projection. Its logical tile size varies with display density.
    val delta = remember(map, size, density) {
        val reference = map.projection.getMapBounds(LatLng(32.0, 118.0), 10f)
        val span = reference?.let { it.northeast.longitude - it.southwest.longitude } ?: 0.0
        if (span > 0) log2(512 * 1024 * span / (360 * width)) else 1.0
    }
    LaunchedEffect(map, delta, minZoom, maxZoom) {
        map.setMinZoomLevel((minZoom + delta).toFloat())
        map.setMaxZoomLevel((maxZoom + delta).toFloat())
    }
    val converted = remember(converter, bounds) {
        bounds.map { converter.point(it).let { p -> GeoPoint(p.latitude, p.longitude) } }
    }
    val route = remember(converted, size, density, insets, minZoom, maxZoom) {
        if (converted.isEmpty()) null else railMapFrame(converted, width, height, insets, null, minZoom, maxZoom)
    }
    fun centered(source: GeoPoint, zoom: Double, padding: MapInsets = insets): RailMapFrame {
        val point = converter.point(source)
        return railMapFrame(listOf(GeoPoint(point.latitude, point.longitude)), width, height, padding, zoom)
    }
    val following = follow != null && route != null && route.zoom < 7.5
    val frame = remember(viewport, initial, ready, initialZoom, insets, size, route, overview,
        if (following) follow else null, approaching) {
        when (viewport) {
            MapViewport.Overview -> overview?.let { centered(it.first, it.second, MapInsets()) }
            MapViewport.LeavingOverview -> null
            MapViewport.Home, MapViewport.LeavingRoute -> if (ready) centered(initial, 8.0) else null
            MapViewport.Route, MapViewport.EnteringRoute -> when {
                following && approaching -> railMapFrame(listOf(converted.last()), width, height, insets, 8.5)
                following -> centered(checkNotNull(follow), 8.2)
                route != null -> route
                cabin || state.previous == null -> centered(initial, initialZoom)
                else -> null
            }
        }
    }
    LaunchedEffect(map, frame, viewport, delta) {
        if (viewport == MapViewport.LeavingOverview) {
            val origin = state.overviewOrigin
            state.overviewOrigin = null
            if (origin == null || reduceMotion) {
                if (origin != null) map.moveCamera(CameraUpdateFactory.newCameraPosition(origin))
                returned()
            } else {
                map.animateCamera(CameraUpdateFactory.newCameraPosition(origin), 850L,
                    object : AMap.CancelableCallback {
                        override fun onFinish() {
                            if (currentViewport == MapViewport.LeavingOverview) returned()
                        }
                        override fun onCancel() = onFinish()
                    },
                )
            }
            return@LaunchedEffect
        }
        if (frame == null) return@LaunchedEffect
        val point = frame.center
        val camera = CameraPosition.fromLatLngZoom(LatLng(point.lat, point.lng), (frame.zoom + delta).toFloat())
        val overviewActive = viewport == MapViewport.Overview
        if (overviewActive) {
            if (state.overviewOrigin != null) return@LaunchedEffect
            state.overviewOrigin = map.cameraPosition
        } else if (camera == state.previous) return@LaunchedEffect
        val update = CameraUpdateFactory.newCameraPosition(camera)
        if (state.previous == null || reduceMotion) {
            map.moveCamera(update)
        } else {
            val duration = when {
                overviewActive -> 850L
                cabin -> 640L
                following -> 750L
                viewport == MapViewport.LeavingRoute -> 520L
                else -> 460L
            }
            map.animateCamera(update, duration, null)
        }
        if (!overviewActive) state.previous = camera
    }
}
