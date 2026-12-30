package com.hsr.railfocus.ui.home.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.journeys.AllJourneysUiState
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.ui.theme.railPress
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun TotalDistanceCard(
    totalDistanceKm: Double,
    totalFocusMinutes: Int,
    totalJourneys: Int,
    onAllJourneysClick: () -> Unit,
    modifier: Modifier = Modifier,
    mapButtonModifier: Modifier = Modifier,
    overview: AllJourneysUiState? = null,
    includeMapEntry: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val distance = totalDistanceKm.takeIf { it.isFinite() && it > 0 } ?: 0.0
    val number = remember(distance) { NumberFormat.getIntegerInstance(Locale.CHINA).format(distance.toLong()) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.data_total_distance),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = colors.onSurfaceVariant,
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DataNumber(
                text = number,
                modifier = Modifier.weight(1f, fill = false).alignByBaseline().testTag("data-total-mileage"),
                style = MaterialTheme.typography.displaySmall.copy(
                    color = colors.onSurface,
                    fontWeight = FontWeight.Black, fontFeatureSettings = "tnum",
                    lineHeight = 1.15.em, letterSpacing = (-.03).em,
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 38.sp),
            )
            Text(
                stringResource(R.string.history_unit_km),
                modifier = Modifier.alignByBaseline(),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfaceVariant,
            )
        }
        MileageSummaryReads(totalFocusMinutes, totalJourneys)
        if (!includeMapEntry) {
            if (distance > 0) DistanceScaleEquivalence(distance)
            return@Column
        }
        val hasFootprint = remember(overview?.routes) {
            overview?.routes?.let { projectFootprint(it, 100f, 100f, 1f).isNotEmpty() } == true
        } && totalJourneys > 0
        if (hasFootprint || distance <= 0) {
            if (distance > 0) DistanceScaleEquivalence(distance)
            AggregateFootprintEntry(overview, totalJourneys, onAllJourneysClick, mapButtonModifier)
        } else {
            // Legacy/empty geography uses a compact, genuine original entry; no blank map.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { DistanceScaleEquivalence(distance) }
                AggregateFootprintEntry(overview, totalJourneys, onAllJourneysClick,
                    Modifier.weight(1f).then(mapButtonModifier))
            }
        }
    }
}

/** Actual aggregate values are visible alongside mileage, never duplicated in lower sections. */
@Composable
private fun MileageSummaryReads(totalFocusMinutes: Int, totalJourneys: Int) {
    val format = remember { NumberFormat.getIntegerInstance(Locale.CHINA) }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 3.dp)) {
        if (maxWidth / density.fontScale < 220.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                MileageSummaryRead(R.string.data_stat_total_time, format.format(totalFocusMinutes),
                    R.string.data_unit_minutes, Modifier.testTag("data-total-focus"))
                MileageSummaryRead(R.string.data_fact_completed, format.format(totalJourneys),
                    R.string.data_unit_times, Modifier.testTag("data-completed-trips"))
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MileageSummaryRead(R.string.data_stat_total_time, format.format(totalFocusMinutes),
                    R.string.data_unit_minutes, Modifier.weight(1f).testTag("data-total-focus"))
                MileageSummaryRead(R.string.data_fact_completed, format.format(totalJourneys),
                    R.string.data_unit_times, Modifier.weight(1f).testTag("data-completed-trips"))
            }
        }
    }
}

@Composable
private fun MileageSummaryRead(label: Int, value: String, unit: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DataNumber(text = value, modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                style = MaterialTheme.typography.titleMedium.copy(
                    color = colors.onSurface, fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum"),
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 19.sp))
            Text(stringResource(unit), modifier = Modifier.alignByBaseline(),
                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

/** 比例尺阶梯：总里程越大，可解锁的参考尺度越大 */
private data class DistanceScale(val thresholdKm: Double, val formatRes: Int)

/** 解锁提前量：达到下一级门槛的 0.75 倍即开始显示下一级，数值落在 0.75~1.3 的顺眼区间 */
private const val UNLOCK_RATIO = 0.75

private val DISTANCE_SCALES = listOf(
    DistanceScale(1318.0, R.string.data_distance_equiv),   // 京沪高铁 N 趟
    DistanceScale(2298.0, R.string.scale_jingguang),       // 京广高铁 N 趟
    DistanceScale(6300.0, R.string.scale_yangtze),         // 长江 N 倍
    DistanceScale(21196.0, R.string.scale_greatwall),      // 长城 N 倍
    DistanceScale(40075.0, R.string.scale_equator),        // 绕地球赤道 N 圈
    DistanceScale(139820.0, R.string.scale_jupiter),       // 木星直径 N 倍
    DistanceScale(384400.0, R.string.scale_moon),          // 地月距离 N 倍
    DistanceScale(1392700.0, R.string.scale_sundiameter),  // 太阳直径 N 倍
    DistanceScale(6900000.0, R.string.scale_parker),      // 帕克探测器近日点 N 倍
    DistanceScale(38000000.0, R.string.scale_venus),       // 金星到地球 N 倍
    DistanceScale(54600000.0, R.string.scale_mars),        // 火星到地球 N 倍
    DistanceScale(77000000.0, R.string.scale_mercury),     // 水星到地球 N 倍
)

/** 里程跨过新一级时才重置用户选中的换算方式。 */
@Composable
private fun DistanceScaleEquivalence(totalDistanceKm: Double) {
    val unlocked = DISTANCE_SCALES.count { totalDistanceKm >= it.thresholdKm * UNLOCK_RATIO }.coerceAtLeast(1)
    var selected by rememberSaveable(unlocked) { mutableIntStateOf(unlocked - 1) }
    val scale = DISTANCE_SCALES[selected.coerceIn(0, unlocked - 1)]
    val times = totalDistanceKm / scale.thresholdKm
    val ratio = String.format(Locale.CHINA, if (times < .1) "%.2f" else "%.1f", times)
    val comparison = stringResource(scale.formatRes, ratio)
    val canSwitch = unlocked > 1
    val source = remember { MutableInteractionSource() }
    val switchLabel = stringResource(R.string.action_switch_scale)
    Text(
        text = comparison,
        modifier = if (canSwitch) {
            Modifier.heightIn(min = 48.dp).railPress(source, CircleShape, pressedScale = 0.965f)
                .clickable(interactionSource = source, indication = null, role = Role.Button) {
                    selected = (selected + 1) % unlocked
                }
                .semantics { contentDescription = switchLabel }
                .wrapContentHeight()
                .railNumberMotion(comparison)
        } else Modifier,
        style = if (comparison.length > 14) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
