package com.hsr.railfocus.ui.home.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.WeightedRouteSegment
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.ui.journeys.AllJourneysUiState
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.util.GeoPoint
import kotlin.math.cos
import kotlin.math.min

// A compact route diagram, not a second SDK map. All points come from the very same
// graph-derived completed-journey overview the full AMap map displays. Never connect
// the end of one independent segment to the beginning of another.
internal data class FootprintPoint(val x: Float, val y: Float)
private data class FootprintAnchor(val name: String, val point: FootprintPoint)
private data class FootprintLayout(val paths: List<List<FootprintPoint>>, val anchors: List<FootprintAnchor>)


internal fun projectFootprint(
    routes: List<WeightedRouteSegment>, width: Float, height: Float, padding: Float,
): List<List<FootprintPoint>> {
    return footprintLayout(routes, emptyList(), width, height, padding).paths
}

private fun footprintLayout(
    routes: List<WeightedRouteSegment>, stations: List<Station>,
    width: Float, height: Float, padding: Float,
): FootprintLayout {
    if (width <= 2 * padding || height <= 2 * padding) return FootprintLayout(emptyList(), emptyList())
    val lines = mutableListOf<List<GeoPoint>>()
    for (route in routes) {
        if (route.passCount <= 0) continue
        val run = mutableListOf<GeoPoint>()
        fun finishRun() {
            if (run.size >= 2 && run.any { it != run.first() }) lines.add(run.toList())
            run.clear()
        }
        for (point in route.points) {
            if (point.lat.isFinite() && point.lng.isFinite() &&
                point.lat in -90.0..90.0 && point.lng in -180.0..180.0
            ) run.add(point) else finishRun()
        }
        finishRun()
    }
    if (lines.isEmpty()) return FootprintLayout(emptyList(), emptyList())
    val points = lines.flatten()
    val minLat = points.minOf { it.lat }
    val maxLat = points.maxOf { it.lat }
    val minLng = points.minOf { it.lng }
    val maxLng = points.maxOf { it.lng }
    // Locally aspect-correct equirectangular diagram of existing WGS-84 route coordinates.
    // China-focused railway geography does not cross the antimeridian.
    val lonScale = cos(Math.toRadians((minLat + maxLat) / 2.0)).coerceAtLeast(0.01)
    val spanX = ((maxLng - minLng) * lonScale).coerceAtLeast(1e-9)
    val spanY = (maxLat - minLat).coerceAtLeast(1e-9)
    val scale = min((width - 2 * padding) / spanX, (height - 2 * padding) / spanY)
    val centerLat = (minLat + maxLat) / 2.0
    val centerLng = (minLng + maxLng) / 2.0
    fun project(point: GeoPoint) = FootprintPoint(
        (width / 2.0 + (point.lng - centerLng) * lonScale * scale).toFloat(),
        (height / 2.0 - (point.lat - centerLat) * scale).toFloat(),
    )
    // The full map already resolves actual route edges. Only label a stored station
    // if its recorded geographic coordinate is close to an actual endpoint.
    val endpoints = lines.flatMap { listOf(it.first(), it.last()) }
    val anchors = stations.asSequence().filter { it.name.isNotBlank() }.mapNotNull { station ->
        val nearest = endpoints.minByOrNull {
            (it.lat - station.lat) * (it.lat - station.lat) +
                (it.lng - station.lng) * (it.lng - station.lng)
        } ?: return@mapNotNull null
        val error = (nearest.lat - station.lat) * (nearest.lat - station.lat) +
            (nearest.lng - station.lng) * (nearest.lng - station.lng)
        if (!error.isFinite() || error > 0.05 * 0.05) null
        else FootprintAnchor(station.name, project(nearest))
    }.distinctBy { it.name }.take(8).toList()
    return FootprintLayout(lines.map { line -> line.map(::project) }, anchors)

}

@Composable
internal fun AggregateFootprintEntry(
    overview: AllJourneysUiState?,
    totalJourneys: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    diagramHeight: Dp = 132.dp,
) {
    val routes = overview?.routes.orEmpty()
    // Graph geometry can be unavailable for legacy records. Do not draw placeholders
    // resembling actual journeys, or claim a route count from an empty geometry array.
    val hasGeometry = remember(routes) { projectFootprint(routes, 100f, 100f, 1f).isNotEmpty() }
    val label = stringResource(R.string.data_all_journeys_entry)
    val colors = MaterialTheme.colorScheme
    val populated = hasGeometry && totalJourneys > 0
    val reduced = LocalReduceMotion.current
    val lineColor = colors.primary
    var visible by remember { mutableStateOf(false) }
    val reveal by animateFloatAsState(
        targetValue = if (visible || reduced) 1f else 0f,
        animationSpec = if (reduced) snap() else tween(480),
        label = "actual route reveal",
    )
    Column(
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick).testTag("aggregate-footprint")
            .animateContentSize(if (reduced) snap() else spring(dampingRatio = 0.86f, stiffness = 540f)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (populated) R.string.data_footprint_title else R.string.all_journeys_title),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                val provinces = if (populated) overview?.visitedProvinces.orEmpty() else emptyList()
                if (provinces.isNotEmpty()) {
                    val labels = provinces.take(3).joinToString(" · ") +
                        if (provinces.size > 3) " …" else ""
                    Text(labels, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
        if (populated) {
        // Geometry is cached at the actual viewport size; independent polylines remain
        // independent. Same material ink throughout, no unexplained heat/score colors.
        Box(
            Modifier.fillMaxWidth().height(diagramHeight).testTag("aggregate-footprint-geometry")
                .onVisibilityChanged(minFractionVisible = 0.3f) { if (it) visible = true }
                .drawWithCache {
                    val layout = footprintLayout(routes, overview?.footprintStations.orEmpty(),
                        size.width, size.height, 18.dp.toPx())
                    val paths = layout.paths.map { points ->
                        Path().apply {
                            moveTo(points.first().x, points.first().y)
                            points.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                    }
                    val measures = paths.map { path ->
                        PathMeasure().apply { setPath(path, false) }
                    }
                    val segment = Path()
                    val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = 11.sp.toPx()
                        color = colors.onSurfaceVariant.toArgb()
                    }
                    val labelBoxes = mutableListOf<android.graphics.RectF>()
                    val labels = mutableListOf<Pair<FootprintAnchor, android.graphics.RectF>>()
                    val margin = 4.dp.toPx()
                    for (anchor in layout.anchors) {
                        val p = anchor.point
                        val labelWidth = paint.measureText(anchor.name)
                        val labelHeight = paint.fontMetrics.descent - paint.fontMetrics.ascent
                        val above = listOf(
                            Offset(p.x + margin, p.y - labelHeight - margin),
                            Offset(p.x - labelWidth - margin, p.y - labelHeight - margin),
                        )
                        val below = listOf(
                            Offset(p.x + margin, p.y + margin),
                            Offset(p.x - labelWidth - margin, p.y + margin),
                        )
                        // Prefer the open side of the footprint, and do not draw
                        // the station's actual label on top of railway ink.
                        val options = if (p.y > size.height / 2) below + above else above + below
                        val rect = options.map { candidate ->
                            android.graphics.RectF(candidate.x, candidate.y,
                                candidate.x + labelWidth, candidate.y + labelHeight)
                        }.firstOrNull { box -> box.left >= 0 && box.right <= size.width &&
                            box.top >= 0 && box.bottom <= size.height &&
                            labelBoxes.none { android.graphics.RectF.intersects(it, box) } &&
                            layout.paths.none { path -> path.zipWithNext().any { (a, b) ->
                                minOf(a.x, b.x) <= box.right && maxOf(a.x, b.x) >= box.left &&
                                    minOf(a.y, b.y) <= box.bottom && maxOf(a.y, b.y) >= box.top
                            } } }
                            ?: continue
                        labels.add(anchor to rect)
                        labelBoxes.add(rect)
                    }
                    onDrawBehind {
                        val t = reveal.coerceIn(0f, 1f)
                        paths.forEachIndexed { index, path ->
                            if (t >= 0.999f) drawPath(path, lineColor, style = stroke)
                            else if (t > 0f) {
                                segment.reset()
                                val measure = measures[index]
                                if (measure.getSegment(0f, measure.length * t, segment, true))
                                    drawPath(segment, lineColor, style = stroke)
                            }
                        }
                        // Labels describe the same recorded geometry, never a synthetic journey.
                        // Wait for the actual routes to finish revealing before showing labels.
                        if (t >= 0.999f) labels.forEach { (anchor, rect) ->
                            drawCircle(lineColor, radius = 2.8.dp.toPx(),
                                center = Offset(anchor.point.x, anchor.point.y))
                            drawIntoCanvas { canvas ->
                                canvas.nativeCanvas.drawText(anchor.name, rect.left,
                                    rect.top - paint.fontMetrics.ascent, paint)
                            }
                        }
                    }
                },
        )
        }
    }
}
