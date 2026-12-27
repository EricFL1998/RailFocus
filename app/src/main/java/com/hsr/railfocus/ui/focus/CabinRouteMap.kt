package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.addRoutePolyline
import com.hsr.railfocus.ui.components.createMinimalOSMStyle
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailColors
import com.hsr.railfocus.util.GeoPoint
import com.hsr.railfocus.util.TrackPolyline
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import kotlin.math.log2

/** 复用随包矢量底图与当前区间的真实铁路折线，位置插值不随窗景的微缩比例改变。 */
@Composable
internal fun CabinRouteMap(state: FocusSessionUiState, inTunnel: Boolean) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val railInk = if (dark) Color(0xFF96D894) else Color(0xFF287531)
    val paper = if (dark) RailColors.MapNightLand else Color(0xFFF3EEE4)
    val casing = if (dark) Color(0xFF1A3227) else Color.White
    val (from, target) = state.windowLeg()
    val to = target ?: from
    val stations = remember(from, to) { listOf(from, to) }
    val route = state.path?.path.orEmpty()
    val points = remember(state.routeSegments, route, from, to) {
        val index = (0 until route.lastIndex).firstOrNull {
            route[it].id == from.id && route[it + 1].id == to.id
        } ?: if (state.routeSegments.size == 1) 0 else -1
        state.routeSegments.getOrNull(index)?.takeIf { it.size >= 2 }
            ?: stations.map { GeoPoint(it.lat, it.lng) }
    }
    val track = remember(points) { TrackPolyline(points) }
    val (location, bearing) = track.positionAndBearingAtFraction(state.windowFraction().toDouble())
    val density = LocalDensity.current
    var zoom by remember { mutableDoubleStateOf(8.78) }
    val camera = remember(location, zoom) {
        CameraPosition.Builder().target(LatLng(location.lat, location.lng)).zoom(zoom).build()
    }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val reduceMotion = LocalReduceMotion.current
    val view = remember(context, lifecycle) {
        MapLibre.getInstance(context.applicationContext)
        MapView(
            context, MapLibreMapOptions.createFromAttributes(context).textureMode(true)
                .localIdeographFontFamilyEnabled(false).camera(camera),
        ).also {
            it.onCreate(null)
        }
    }
    var ready by remember(view) { mutableStateOf<MapLibreMap?>(null) }
    DisposableEffect(view) {
        var disposed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        view.getMapAsync { map ->
            if (!disposed) {
                map.uiSettings.apply {
                    setAllGesturesEnabled(false)
                    isLogoEnabled = false
                    isCompassEnabled = false
                    isAttributionEnabled = false
                }
                ready = map
            }
        }
        onDispose {
            disposed = true
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }
    // 日夜切换只换底图样式，保留同一个 MapView 和相机。
    var currentStyle by remember(ready, dark) { mutableStateOf<Style?>(null) }
    DisposableEffect(ready, dark) {
        var disposed = false
        view.setBackgroundColor(paper.toArgb())
        ready?.setStyle(Style.Builder().fromJson(createMinimalOSMStyle(dark, 0.53f))) { style ->
            if (!disposed) {
                style.removeLayer("place-town")
                currentStyle = style
            }
        }
        onDispose { disposed = true }
    }
    LaunchedEffect(currentStyle, points) {
        val style = currentStyle ?: return@LaunchedEffect
        addRoutePolyline(style, stations, listOf(points), railInk.toArgb(), casing.toArgb())
    }
    LaunchedEffect(ready, camera, reduceMotion) {
        val map = ready ?: return@LaunchedEffect
        val update = CameraUpdateFactory.newCameraPosition(camera)
        if (reduceMotion) map.moveCamera(update) else map.easeCamera(update, 640, true)
    }
    val description = stringResource(R.string.cabin_route) + " " + from.displayName + " — " + to.displayName
    BoxWithConstraints(
        Modifier.fillMaxSize().background(paper).onSizeChanged { size ->
            // 保持小窗覆盖的实际里程，避免在短屏上切掉城市名称。
            zoom = 8.78 + log2((size.width / density.density / 307.0).coerceIn(.55, 1.25))
        }.semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        Canvas(Modifier.size(28.dp).shadow(3.dp, CircleShape).background(casing)) {
            drawCircle(railInk, style = Stroke(3.6.dp.toPx()))
            rotate(bearing) {
                drawPath(Path().apply {
                    moveTo(center.x, size.height * 0.17f)
                    lineTo(size.width * .75f, size.height * .78f)
                    lineTo(center.x, size.height * .66f)
                    lineTo(size.width * .25f, size.height * .78f)
                    close()
                }, railInk)
            }
        }
        if (inTunnel) {
            val compact = maxWidth < 235.dp
            val room = maxWidth >= 202.dp * maxOf(1f, density.fontScale)
            Row(
                Modifier.align(Alignment.CenterEnd).padding(end = if (compact) 6.dp else 9.dp)
                    .background(if (dark) casing else Color(0xFAFDFAF2), CircleShape)
                    .padding(horizontal = if (compact) 6.dp else 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val label = stringResource(R.string.cabin_tunnel)
                val tint = if (dark) railInk else Color(0xFF274E30)
                Canvas(Modifier.size(18.dp).semantics { if (!room) contentDescription = label }) {
                    val w = size.width
                    val pen = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)
                    drawPath(Path().apply {
                        moveTo(.08f*w, .9f*w)
                        lineTo(.08f*w, .47f*w)
                        cubicTo(.08f*w, -.055f*w, .92f*w, -.055f*w, .92f*w, .47f*w)
                        lineTo(.92f*w, .9f*w)
                        lineTo(.75f*w, .9f*w)
                        lineTo(.75f*w, .47f*w)
                        cubicTo(.75f*w, .16f*w, .25f*w, .16f*w, .25f*w, .47f*w)
                        lineTo(.25f*w, .9f*w)
                        close()
                    }, tint, style = pen)
                    for (side in listOf(-1, 1)) {
                        drawLine(tint, Offset(w*(.5f+.05f*side), .64f*w), Offset(w*(.5f+.11f*side), .94f*w), pen.width)
                    }
                }
                if (room) Text(label, color = tint, fontWeight = FontWeight.Bold, fontSize = if (compact) 13.sp else 14.sp)
            }
        }
    }
}
