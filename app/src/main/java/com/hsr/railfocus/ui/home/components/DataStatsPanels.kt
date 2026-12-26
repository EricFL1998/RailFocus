package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun DataStatsPanels(stats: DataStats, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        DataPanel(
            title = stringResource(R.string.data_stats_grid),
            icon = Icons.Default.Insights,
            summary = stringResource(R.string.data_stats_summary, stats.totalFocusMinutes, stats.uniqueCities),
        ) {
            JourneyStatistics(stats)
        }

        val destinations = stats.topDestinations
        DataPanel(
            title = stringResource(R.string.data_top_destinations),
            icon = Icons.Default.Place,
            summary = if (destinations.isEmpty()) stringResource(R.string.data_no_data)
                else stringResource(R.string.data_top_destinations_summary, destinations.first().first, stats.uniqueCities),
        ) {
            if (destinations.isEmpty()) {
                Text(
                    stringResource(R.string.data_top_destinations_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                DestinationRanking(destinations)
            }
        }
    }
}

@Composable
private fun DataPanel(
    title: String,
    icon: ImageVector,
    summary: String,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    val reduced = LocalReduceMotion.current
    val colors = MaterialTheme.colorScheme
    val rotation = animateFloatAsState(
        if (expanded) 180f else 0f,
        if (reduced) snap() else Motion.expressiveSpatial,
        label = "panel chevron",
    )
    val state = stringResource(if (expanded) R.string.data_panel_open else R.string.data_panel_closed)
    Surface(shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerLow) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .semantics { stateDescription = state }
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    icon, null, tint = colors.onPrimaryContainer,
                    modifier = Modifier.background(colors.primaryContainer, RoundedCornerShape(12.dp))
                        .padding(8.dp).size(18.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    if (!expanded) {
                        Text(summary, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    }
                }
                Icon(
                    Icons.Default.ExpandMore, null, tint = colors.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { rotationZ = rotation.value },
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = if (reduced) EnterTransition.None else
                    expandVertically(spring(dampingRatio = 0.88f, stiffness = 450f)) + fadeIn(),
                exit = if (reduced) ExitTransition.None else shrinkVertically(Motion.enter()) + fadeOut(),
            ) {
                Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 18.dp)) {
                    content()
                }
            }
        }
    }
}

private data class Metric(val label: Int, val value: String, val unit: Int)

@Composable
private fun JourneyStatistics(stats: DataStats) {
    val colors = MaterialTheme.colorScheme
    val format = remember { NumberFormat.getIntegerInstance(Locale.CHINA) }
    val metrics = remember(stats) {
        listOf(
            Metric(R.string.data_fact_completed, format.format(stats.totalJourneys), R.string.data_unit_times),
            Metric(R.string.data_stat_max_dist, format.format(stats.longestJourneyKm.toInt()), R.string.history_unit_km),
            Metric(R.string.data_stat_min_dist, format.format(stats.shortestJourneyKm.toInt()), R.string.history_unit_km),
            Metric(R.string.data_stat_cities, format.format(stats.uniqueCities), R.string.data_unit_cities),
            Metric(R.string.data_fact_equator, String.format(Locale.CHINA, "%.2f", stats.equatorLoops), R.string.data_unit_loops),
            Metric(R.string.data_fact_china, String.format(Locale.CHINA, "%.2f", stats.chinaCrossings), R.string.data_unit_times),
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val available = maxWidth / LocalDensity.current.fontScale
        val columns = when {
            available >= 280.dp -> 3
            available >= 170.dp -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FocusMinutes(stats, format, stacked = available < 250.dp)
            for (row in metrics.chunked(columns)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { MetricValue(it, Modifier.weight(1f)) }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(colors.tertiaryContainer).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.Whatshot, null, tint = colors.onTertiaryContainer, modifier = Modifier.size(19.dp))
                Text(
                    stringResource(R.string.data_stat_streak), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge, color = colors.onTertiaryContainer,
                )
                Text(
                    stringResource(R.string.data_panel_streak, stats.streakDays),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = colors.onTertiaryContainer,
                )
            }
        }
    }
}

@Composable
private fun FocusMinutes(stats: DataStats, format: NumberFormat, stacked: Boolean) {
    val colors = MaterialTheme.colorScheme
    val total = Metric(R.string.data_stat_total_time, format.format(stats.totalFocusMinutes), R.string.data_unit_minutes)
    val average = Metric(R.string.data_fact_avg_focus, format.format(stats.averageFocusMinutes), R.string.data_unit_minutes)
    @Composable
    fun Block(metric: Metric, modifier: Modifier) {
        val first = metric == total
        val shape = when {
            stacked && first -> RoundedCornerShape(20.dp, 20.dp, 6.dp, 6.dp)
            stacked -> RoundedCornerShape(6.dp, 6.dp, 20.dp, 20.dp)
            first -> RoundedCornerShape(20.dp, 6.dp, 6.dp, 20.dp)
            else -> RoundedCornerShape(6.dp, 20.dp, 20.dp, 6.dp)
        }
        Surface(
            modifier = modifier,
            color = if (first) colors.primaryContainer else colors.secondaryContainer,
            shape = shape,
        ) {
            MetricValue(metric, Modifier.padding(14.dp), prominent = true)
        }
    }
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Block(total, Modifier.fillMaxWidth())
            Block(average, Modifier.fillMaxWidth())
        }
    } else {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Block(total, Modifier.weight(1.18f).fillMaxHeight())
            Block(average, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun MetricValue(metric: Metric, modifier: Modifier = Modifier, prominent: Boolean = false) {
    val color = LocalContentColor.current
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(metric.label),
            style = MaterialTheme.typography.labelMedium,
            color = color.copy(alpha = 0.78f),
        )
        // 先量单位，余下的宽度交给数字自动缩放，换算值再长也不会挤掉单位。
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText(
                text = metric.value,
                modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum", color = color,
                    lineHeight = if (prominent) 34.sp else 27.sp,
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = if (prominent) 28.sp else 21.sp),
                maxLines = 1,
            )
            Text(
                stringResource(metric.unit), Modifier.alignByBaseline(),
                style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.80f),
            )
        }
    }
}

@Composable
private fun DestinationRanking(destinations: List<Pair<String, Int>>) {
    val colors = MaterialTheme.colorScheme
    val maximum = destinations.maxOf { it.second }.coerceAtLeast(1)
    val rail = colors.outlineVariant
    Column {
        destinations.forEachIndexed { index, (city, count) ->
            val first = index == 0
            val last = index == destinations.lastIndex
            val fraction = count.toFloat() / maximum
            val progress by animateFloatAsState(
                targetValue = fraction,
                animationSpec = if (LocalReduceMotion.current) snap() else Motion.settle,
                label = "destination share",
            )
            Row(
                modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
                    .drawBehind {
                        val x = 17.dp.toPx()
                        drawLine(
                            rail, Offset(x, if (first) center.y else 0f),
                            Offset(x, if (last) center.y else size.height), strokeWidth = 2.dp.toPx(),
                        )
                    }.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(34.dp).background(if (first) colors.primary else colors.surfaceContainerHighest, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        (index + 1).toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                        color = if (first) colors.onPrimary else colors.onSurfaceVariant,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            city, modifier = Modifier.weight(1f).padding(end = 8.dp),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            stringResource(R.string.data_arrival_count, count),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = if (first) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(6.dp).background(colors.surfaceContainerHighest, CircleShape)) {
                        Box(
                            Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f))
                                .background(if (first) colors.primary else colors.secondary, CircleShape),
                        )
                    }
                }
            }
        }
    }
}
