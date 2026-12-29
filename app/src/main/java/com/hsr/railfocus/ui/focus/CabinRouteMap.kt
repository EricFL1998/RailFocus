package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.MapViewport
import com.hsr.railfocus.ui.components.map.AmapCamera
import com.hsr.railfocus.ui.components.map.AmapRoute
import com.hsr.railfocus.ui.components.map.MapInsets
import com.hsr.railfocus.ui.components.map.RailMapSurface
import com.hsr.railfocus.ui.theme.RailColors
import com.hsr.railfocus.util.GeoPoint
import com.hsr.railfocus.util.TrackPolyline
import kotlin.math.log2

/** 沿当前区间的真实铁路折线移动镜头，位置插值不随窗景的微缩比例改变。 */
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
    val description = stringResource(R.string.cabin_route) + " " + from.displayName + " — " + to.displayName
    BoxWithConstraints(
        Modifier.fillMaxSize().background(paper).onSizeChanged { size ->
            // 保持小窗覆盖的实际里程，避免在短屏上切掉城市名称。
            zoom = 8.78 + log2((size.width / density.density / 307.0).coerceIn(.55, 1.25))
        }.semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        RailMapSurface(
            modifier = Modifier.fillMaxSize(),
            enableGestures = false,
            labelOpacity = 0.53f,
            logoInsetDp = 0,
        ) { map, size ->
            AmapCamera(
                map, size, MapViewport.Route, location, true, zoom, 3.5, 12.0,
                emptyList(), MapInsets(), null, {}, follow = null, approaching = false, cabin = true,
            )
            AmapRoute(
                map, stations, listOf(points), emptyList(), null, null, null, emptyList(),
                showStationMarkers = false, maxLabels = 0, cabinInk = railInk.toArgb() to casing.toArgb(),
            )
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
