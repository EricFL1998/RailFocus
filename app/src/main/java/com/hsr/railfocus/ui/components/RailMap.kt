package com.hsr.railfocus.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.WeightedRouteSegment
import com.hsr.railfocus.ui.components.map.AmapCamera
import com.hsr.railfocus.ui.components.map.AmapRoute
import com.hsr.railfocus.ui.components.map.MapInsets
import com.hsr.railfocus.ui.components.map.RailMapSurface
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.util.GeoPoint
import com.hsr.railfocus.util.PolylineCodec
import com.hsr.railfocus.util.TrackPolyline

internal const val ROUTE_TRANSITION_MS = Motion.Base

internal enum class MapViewport { Home, Overview, LeavingOverview, EnteringRoute, Route, LeavingRoute }

/** All public map inputs stay in the railway database's WGS84 coordinate system. */
@Composable
internal fun RailMap(
    modifier: Modifier = Modifier,
    initialPosition: GeoPoint = GeoPoint(35.8617, 104.1954),
    locationMarkerPosition: GeoPoint? = null,
    initialZoom: Double = 4.0,
    viewport: MapViewport = MapViewport.Route,
    routeOpacity: State<Float>? = null,
    minZoom: Double = 3.5,
    maxZoom: Double = 12.0,
    stations: List<Station> = emptyList(),
    showStationMarkers: Boolean = true,
    cameraTargetBounds: List<GeoPoint> = emptyList(),
    routeStations: List<Station> = emptyList(),
    routeSegments: List<List<GeoPoint>> = emptyList(),
    overlayRoutes: List<WeightedRouteSegment> = emptyList(),
    trainProgress: Float = 0f,
    showTrainMarker: Boolean = false,
    enableGestures: Boolean = true,
    cameraInsetLeftDp: Int = 80,
    cameraInsetTopDp: Int = 80,
    cameraInsetRightDp: Int = 80,
    cameraInsetBottomDp: Int = 80,
    overviewCamera: Pair<GeoPoint, Double>? = null,
    onOverviewReturned: () -> Unit = {},
    showLocationMarker: Boolean = true,
    maxStationLabels: Int = Int.MAX_VALUE,
    basemapLabelOpacity: Float = 1.0f,
    isInitialPositionReady: Boolean = true,
    onMapSettled: () -> Unit = {},
) {
    RailMapSurface(
        modifier = modifier,
        enableGestures = enableGestures,
        labelOpacity = basemapLabelOpacity,
        logoInsetDp = cameraInsetBottomDp,
        positionReady = viewport != MapViewport.Home || isInitialPositionReady,
        onMapSettled = onMapSettled,
        onUnavailable = onOverviewReturned.takeIf { viewport == MapViewport.LeavingOverview },
    ) { map, size ->
        val train = if (showTrainMarker && routeStations.size > 1) {
            val tracks = remember(routeSegments) { routeSegments.map(::TrackPolyline) }
            interpolatePositionAndBearingAlongRoute(routeStations, tracks, trainProgress)
        } else null
        AmapCamera(
            map, size, viewport, initialPosition, isInitialPositionReady, initialZoom, minZoom, maxZoom,
            cameraTargetBounds, MapInsets(cameraInsetLeftDp, cameraInsetTopDp, cameraInsetRightDp, cameraInsetBottomDp),
            overviewCamera, onOverviewReturned,
            follow = if (enableGestures) null else train?.first,
            approaching = trainProgress >= 0.95f,
        )
        AmapRoute(
            map, routeStations, routeSegments, overlayRoutes, routeOpacity, train,
            location = if (showLocationMarker) locationMarkerPosition ?: initialPosition else null,
            stations = stations, showStationMarkers = showStationMarkers, maxLabels = maxStationLabels,
        )
    }
}

internal fun interpolatePositionAndBearingAlongRoute(
    routeStations: List<Station>,
    segmentTracks: List<TrackPolyline> = emptyList(),
    progress: Float,
): Pair<GeoPoint, Float> {
    if (routeStations.size < 2) {
        val station = routeStations.firstOrNull()
        return GeoPoint(station?.lat ?: 0.0, station?.lng ?: 0.0) to 0f
    }
    val segmentCount = routeStations.size - 1
    val clampedProgress = progress.coerceIn(0f, 1f)
    val rawSegmentIndex = clampedProgress * segmentCount
    // 增加微小容差，防止浮点计算精度损失导致到站停留时 segmentIndex 回退
    val segmentIndex = if (clampedProgress >= 1f) {
        segmentCount - 1
    } else {
        (rawSegmentIndex + 1e-4f).toInt().coerceIn(0, segmentCount - 1)
    }
    val segmentProgress = if (clampedProgress >= 1f) {
        1f
    } else {
        (rawSegmentIndex - segmentIndex).coerceIn(0f, 1f)
    }
    val track = segmentTracks.getOrNull(segmentIndex)
    if (track != null && track.points.size >= 2 && track.totalKm > 1e-6) {
        return track.positionAndBearingAtFraction(segmentProgress.toDouble())
    }
    val start = routeStations[segmentIndex]
    val end = routeStations[segmentIndex + 1]
    val startPoint = GeoPoint(start.lat, start.lng)
    val endPoint = GeoPoint(end.lat, end.lng)
    val lat = start.lat + (end.lat - start.lat) * segmentProgress
    val lng = start.lng + (end.lng - start.lng) * segmentProgress
    val bearing = PolylineCodec.bearingDegrees(startPoint, endPoint)
    return GeoPoint(lat, lng) to bearing
}
