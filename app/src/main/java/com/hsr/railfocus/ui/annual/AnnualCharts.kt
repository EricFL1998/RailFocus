package com.hsr.railfocus.ui.annual

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.domain.model.AnnualDeparturePeriod
import com.hsr.railfocus.domain.model.AnnualSummary
import com.hsr.railfocus.ui.passport.ChinaProvinceMapLoader
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.pressScale
import kotlinx.coroutines.CancellationException

/** 复用护照的离线地图，只标出本年度实际途经的省份。省名始终在图下列出。 */
@Composable
internal fun AnnualFootprintMap(provinces: List<String>) {
    val context = LocalContext.current
    val asset by produceState(ChinaProvinceMapLoader.cached, context) {
        try {
            value = ChinaProvinceMapLoader.load(context)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            value = null
        }
    }
    val map = asset ?: return
    val colors = MaterialTheme.colorScheme
    val visited = remember(provinces) { provinces.toSet() }
    val regions = remember(map, visited) { map.provinces.sortedBy { it.name in visited } }
    Canvas(Modifier.fillMaxWidth().aspectRatio(map.aspectRatio)) {
        val border = Stroke(width = .85.dp.toPx())
        val path = Path()
        regions.forEach { province ->
            val lit = province.name in visited
            province.polygons.forEach { points ->
                path.reset()
                for (i in 0 until points.lastIndex step 2) {
                    val x = points[i] * size.width
                    val y = points[i + 1] * size.height
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, if (lit) colors.primary else colors.onSurface.copy(alpha = .12f))
                drawPath(path, colors.surfaceContainer, style = border)
            }
        }
        regions.forEach { province ->
            if (province.name !in visited) return@forEach
            val center = Offset(province.centerX * size.width, province.centerY * size.height)
            drawCircle(colors.primary, 2.5.dp.toPx(), center)
        }
    }
}

@Composable
internal fun MonthlyChapter(summary: AnnualSummary) {
    val peak = summary.peakMonth ?: return
    val facts = summary.funFacts
    ChapterHeading(
        "专注时间最长的月份",
        "${peak} 月",
        "这个月，你在车上度过了 ${annualDuration(summary.peakMonthMinutes)}。",
    )
    StoryPanel {
        var chosen by rememberSaveable(summary.year) { mutableIntStateOf(peak - 1) }
        val count = summary.monthlyJourneys[chosen]
        Text(
            "${chosen + 1} 月  ·  ${annualDuration(summary.monthlyMinutes[chosen])}",
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
        )
        Caption(
            if (count == 0) "这个月没有完成的旅程"
            else "$count 趟   ·   ${annualDistance(summary.monthlyDistancesKm[chosen])}",
        )
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            verticalAlignment = Alignment.Bottom,
        ) {
            summary.monthlyMinutes.forEachIndexed { index, duration ->
                val source = remember { MutableInteractionSource() }
                val selected = index == chosen
                val colors = MaterialTheme.colorScheme
                val fraction = duration.toFloat() / summary.peakMonthMinutes
                val width by animateFloatAsState(
                    targetValue = if (selected) .86f else .64f,
                    animationSpec = if (LocalReduceMotion.current) snap() else Motion.settle,
                    label = "month selection",
                )
                Column(
                    modifier = Modifier.weight(1f)
                        .pressScale(source)
                        .selectable(
                            interactionSource = source,
                            selected = selected,
                            onClick = { chosen = index },
                            role = Role.RadioButton,
                        )
                        .semantics {
                            contentDescription = "${index + 1}月，${annualDuration(duration)}，${summary.monthlyJourneys[index]} 趟"
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(width).height(130.dp)
                            .background(colors.surfaceContainerHighest, CircleShape),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(6.dp + 124.dp * fraction)
                                .background(
                                    when {
                                        selected -> colors.primary
                                        duration == 0 -> colors.outlineVariant
                                        else -> colors.primary.copy(alpha = .38f)
                                    }, CircleShape,
                                ),
                        )
                    }
                    Text(
                        "${index + 1}",
                        fontSize = 12.sp / LocalDensity.current.fontScale.coerceAtLeast(1f),
                        lineHeight = 22.sp,
                        fontWeight = if (selected) FontWeight.Black else FontWeight.Medium,
                        color = if (selected) colors.primary else colors.onSurfaceVariant,
                    )
                }
            }
        }
        Caption("点选月份，查看当月时长、趟数和里程")
    }
    StoryPanel(MaterialTheme.colorScheme.secondaryContainer) {
        facts.busiestDayLabel?.let { day ->
            LabelledFact(
                Icons.Default.CalendarMonth, "专注最久的一天  ·  $day",
                annualDuration(facts.busiestDayMinutes),
                "当天完成 ${facts.busiestDayTrips} 趟旅程",
            )
        }
        Caption("全年专注 ${summary.activeDaysCount} 天。")
    }
}

@Composable
internal fun RhythmChapter(summary: AnnualSummary) {
    ChapterHeading("你的发车时刻表", summary.favoriteTimePeriodTitle, summary.favoriteTimePeriodDesc)
    StoryPanel {
        val max = summary.departureCounts.max()
        for (period in AnnualDeparturePeriod.entries) {
            val amount = summary.departureCounts[period.ordinal]
            val icon = when (period) {
                AnnualDeparturePeriod.MORNING -> Icons.Default.WbTwilight
                AnnualDeparturePeriod.DAYTIME -> Icons.Default.WbSunny
                AnnualDeparturePeriod.EVENING -> Icons.Default.NightsStay
                AnnualDeparturePeriod.NIGHT -> Icons.Default.Bedtime
            }
            TimeRow(icon, period.label, amount, max)
        }
    }
    if (summary.focusTypeBreakdown.isNotEmpty()) {
        StoryPanel {
            Text("旅途中的专注场景", style = MaterialTheme.typography.titleMedium)
            summary.focusTypeBreakdown.forEach { (name, count) ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text("$count 趟", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    if (summary.journalCount > 0) {
        val voice = if (summary.voiceJournalCount > 0) "，其中 ${summary.voiceJournalCount} 篇留下了声音" else ""
        Caption("这一年，你写下了 ${summary.journalCount} 篇旅行手账$voice。")
    }
}

@Composable
private fun TimeRow(icon: ImageVector, period: String, amount: Int, max: Int) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (max == amount) colors.primary else colors.onSurfaceVariant)
        Text(period, style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.weight(1f).height(12.dp).background(colors.surfaceContainerHighest, CircleShape)) {
            Box(
                Modifier.fillMaxWidth(amount.toFloat() / max.coerceAtLeast(1)).fillMaxHeight()
                    .background(if (amount == max) colors.primary else colors.primary.copy(alpha = .4f), CircleShape),
            )
        }
        Text("$amount 趟", style = MaterialTheme.typography.titleSmall)
    }
}
