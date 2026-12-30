package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.RailExpand
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.railNumberMotion
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun DataStatsPanels(stats: DataStats, modifier: Modifier = Modifier) {
    val format = remember { NumberFormat.getIntegerInstance(Locale.CHINA) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(stringResource(R.string.data_stats_grid), style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold)
        MetricGrid(listOf(
            Metric(R.string.data_fact_avg_focus, format.format(stats.averageFocusMinutes), R.string.data_unit_minutes),
            Metric(R.string.data_stat_cities, format.format(stats.uniqueCities), R.string.data_unit_cities),
        ))
        if (stats.focusDurationGroups.any { it.count > 0 }) {
            FocusDurationDistribution(stats.focusDurationGroups)
        }
        Text(stringResource(R.string.data_top_destinations), style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold)
        if (stats.topDestinations.isEmpty()) {
            Text(stringResource(R.string.data_top_destinations_empty),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            DestinationRanking(stats.topDestinations, stats.destinationTotals)
        }
        if (stats.totalJourneys > 0) JourneyExtremes(stats)
        // Existing reference values, one at a time. This is only an on-demand
        // alternate reading and not another summary of mileage.
        DataPanel(title = stringResource(R.string.data_more_distance_comparisons)) {
            DistanceReference(stats)
        }
    }
}

@Composable
private fun JourneyExtremes(stats: DataStats) {
    val colors = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    val format = remember { NumberFormat.getIntegerInstance(Locale.CHINA) }
    val entries = listOf(
        Triple(R.string.data_stat_max_dist, stats.longestJourneyKm, stats.longestJourney),
        Triple(R.string.data_stat_min_dist, stats.shortestJourneyKm, stats.shortestJourney),
    )
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    val max = stats.longestJourneyKm.coerceAtLeast(1.0)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.data_journey_extremes), style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold)
        entries.forEachIndexed { index, (label, km, journey) ->
            val chosen = selected == index
            var visible by remember { mutableStateOf(false) }
            val fraction by animateFloatAsState(
                targetValue = if (visible || reduced) (km / max).toFloat().coerceIn(0f, 1f) else 0f,
                animationSpec = if (reduced) snap() else tween(350), label = "real distance comparison",
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(Modifier.fillMaxWidth()
                    .then(if (journey != null) Modifier.heightIn(min = 48.dp).selectable(
                        selected = chosen, role = Role.Tab,
                        interactionSource = remember { MutableInteractionSource() }, indication = null,
                        onClick = { selected = if (chosen) -1 else index }) else Modifier)
                    .testTag("journey-extreme-$index").semantics(mergeDescendants = true) {}
                    .onVisibilityChanged(minFractionVisible = 0.35f) { if (it) visible = true },
                    verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(stringResource(label), style = MaterialTheme.typography.labelMedium,
                                color = if (chosen) colors.primary else colors.onSurfaceVariant)
                            if (journey != null) Text("${journey.origin} → ${journey.destination}",
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Text("${format.format(km.toInt())} ${stringResource(R.string.history_unit_km)}",
                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold, color = if (chosen) colors.primary else colors.onSurface)
                    }
                    if (km > 0.0) Spacer(Modifier.fillMaxWidth().height(8.dp).drawBehind {
                        val w = size.width * fraction
                        if (w > 0f) drawRoundRect(if (chosen) colors.primary else colors.secondary,
                            Offset(if (layoutDirection == LayoutDirection.Ltr) 0f else size.width - w, 0f),
                            Size(w, size.height), CornerRadius(minOf(w, size.height) / 2f))
                    })
                }
                RailExpand(visible = chosen && journey != null) {
                    if (journey != null) Text(
                        stringResource(R.string.data_extreme_focus_minutes, journey.minutes),
                        modifier = Modifier.testTag("selected-extreme-minutes"),
                        style = MaterialTheme.typography.bodyMedium, color = colors.primary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DistanceReference(stats: DataStats) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val labels = listOf(R.string.data_fact_china, R.string.data_fact_equator)
    val values = listOf(stats.chinaCrossings, stats.equatorLoops)
    val units = listOf(R.string.data_unit_times, R.string.data_unit_loops)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, label ->
                SegmentedButton(selected = selected == i, onClick = { selected = i },
                    shape = SegmentedButtonDefaults.itemShape(i, labels.size)) { Text(stringResource(label)) }
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(String.format(Locale.CHINA, "%.2f", values[selected]),
                modifier = Modifier.testTag("selected-mileage-reference"),
                style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold)
            Text(stringResource(units[selected]), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DataPanel(
    title: String,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val reduced = LocalReduceMotion.current
    val colors = MaterialTheme.colorScheme
    val rotation = animateFloatAsState(
        if (expanded) 180f else 0f,
        if (reduced) snap() else Motion.expressiveSpatial,
        label = "panel chevron",
    )
    val state = stringResource(if (expanded) R.string.data_panel_open else R.string.data_panel_closed)
    val source = remember { MutableInteractionSource() }
    // Sections share the native sheet surface; only the actual disclosure row is interactive.
    Column {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .semantics { stateDescription = state }
                    .clickable(interactionSource = source, role = Role.Button) { expanded = !expanded }
                    .heightIn(min = 48.dp).padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Icon(
                    Icons.Default.ExpandMore, null, tint = colors.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { rotationZ = rotation.value },
                )
            }
            RailExpand(visible = expanded) {
                Box(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    content()
                }
            }
    }
}

private data class Metric(val label: Int, val value: String, val unit: Int)

@Composable
private fun MetricGrid(metrics: List<Metric>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val available = maxWidth / LocalDensity.current.fontScale
        val columns = when {
            available >= 180.dp -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            for (row in metrics.chunked(columns)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { MetricValue(it, Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun MetricValue(metric: Metric, modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(metric.label),
            style = MaterialTheme.typography.labelMedium,
            color = color.copy(alpha = 0.78f),
        )
        // 先量单位，余下的宽度交给数字自动缩放，换算值再长也不会挤掉单位。
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DataNumber(
                text = metric.value,
                modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum", color = color,
                    lineHeight = 27.sp,
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = 21.sp),
            )
            Text(
                stringResource(metric.unit), Modifier.alignByBaseline(),
                style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.80f),
            )
        }
    }
}

@Composable
private fun FocusDurationDistribution(groups: List<FocusDurationGroup>) {
    val colors = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    val maximum = groups.maxOf { it.count }.coerceAtLeast(1)
    var visible by remember { mutableStateOf(false) }
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.data_duration_distribution), style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().selectableGroup()
            .onVisibilityChanged(minFractionVisible = 0.35f) { if (it) visible = true },
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
            groups.forEach { group ->
                key(group.range) {
                    val chosen = selected == group.range
                    val fraction by animateFloatAsState(
                        targetValue = if (visible || reduced) group.count.toFloat() / maximum else 0f,
                        animationSpec = if (reduced) snap() else tween(360),
                        label = "real duration frequency",
                    )
                    val label = stringResource(when(group.range) {
                        0 -> R.string.data_duration_under_30
                        1 -> R.string.data_duration_30_59
                        else -> R.string.data_duration_over_60
                    })
                    Column(Modifier.weight(1f).heightIn(min = 48.dp)
                        .testTag("duration-bucket-${group.range}")
                        .selectable(selected = chosen, role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() }, indication = null,
                            onClick = { selected = if (chosen) -1 else group.range })
                        .semantics(mergeDescendants = true) {},
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(stringResource(R.string.data_trip_count, group.count),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (chosen) colors.primary else colors.onSurfaceVariant)
                        Box(Modifier.fillMaxWidth().height(68.dp), contentAlignment = Alignment.BottomCenter) {
                            if (group.count > 0) {
                                Spacer(Modifier.fillMaxWidth(0.62f).fillMaxHeight(fraction)
                                    .background(if (chosen) colors.primary else colors.secondaryContainer,
                                        RailSmoothShape(8.dp)))
                            }
                        }
                        Text(label, style = MaterialTheme.typography.labelMedium,
                            color = if (chosen) colors.primary else colors.onSurfaceVariant)
                    }
                }
            }
        }
        RailExpand(visible = selected >= 0) {
            val active = groups.find { it.range == selected }
            if (active != null) Text(
                stringResource(R.string.data_aggregate_focus_minutes, active.minutes),
                modifier = Modifier.testTag("selected-duration-minutes"),
                style = MaterialTheme.typography.bodyMedium, color = colors.primary,
            )
        }
    }
}

@Composable
private fun DestinationRanking(destinations: List<Pair<String, Int>>, totals: Map<String, DestinationTotals>) {
    val maximum = destinations.maxOf { it.second }.coerceAtLeast(1)
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val format = remember { NumberFormat.getIntegerInstance(Locale.CHINA) }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        destinations.forEach { (city, count) ->
            key(city) {
                val detail = totals[city]
                val chosen = selected == city
                ComparisonRow(
                    city, stringResource(R.string.data_arrival_count, count),
                    count.toFloat() / maximum,
                    chosen = chosen,
                    select = if (detail != null) ({ selected = if (chosen) null else city }) else null,
                )
                RailExpand(visible = chosen && detail != null) {
                    if (detail != null) Text(
                        stringResource(R.string.data_aggregate_destination, detail.minutes,
                            format.format(detail.km.toInt())),
                        modifier = Modifier.testTag("selected-destination-total"),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/** A common zero baseline, with an explicitly labeled real value beside every bar.
 * No decorative tracks, rank medals, or connecting rails. */
@Composable
private fun ComparisonRow(label: String, value: String, fraction: Float, chosen: Boolean = false, select: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    var visible by remember { mutableStateOf(false) }
    val progress by animateFloatAsState(
        targetValue = if (visible || reduced) fraction.coerceIn(0f, 1f) else 0f,
        animationSpec = if (reduced) snap() else tween(320),
        label = "actual comparison",
    )
    Column(Modifier.fillMaxWidth()
        .then(if (select != null) Modifier.heightIn(min = 48.dp).selectable(selected = chosen, role = Role.Tab,
            interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = select) else Modifier)
        .semantics(mergeDescendants = true) {}
        .onVisibilityChanged(minFractionVisible = 0.35f) { if (it) visible = true },
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f).padding(end = 12.dp),
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                color = if (chosen) colors.primary else colors.onSurface)
            Text(value, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = colors.onSurfaceVariant)
        }
        if (fraction > 0f) {
            Spacer(Modifier.fillMaxWidth().height(7.dp).drawBehind {
                val width = size.width * progress.coerceIn(0f, 1f)
                if (width > 0f) {
                    val left = if (layoutDirection == LayoutDirection.Ltr) 0f else size.width - width
                    drawRoundRect(if (select == null || chosen) colors.primary else colors.secondary, Offset(left, 0f), Size(width, size.height),
                        CornerRadius(minOf(width, size.height) / 2f))
                }
            })
        }
    }
}
