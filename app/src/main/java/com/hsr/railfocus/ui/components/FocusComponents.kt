package com.hsr.railfocus.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.ui.theme.LocalReduceMotion

/**
 * 高铁车厢经由路线示意条 (Route Progression Strip)
 *
 * 采用 Material 3 Expressive 色调表面（surfaceContainerHigh），
 * 仅在停靠且未开启减弱动效时启动脉冲动效，并在 drawBehind 阶段绘制避免整条重排。
 */
@Composable
fun RouteProgressionStrip(
    stations: List<Station>,
    currentStation: Station?,
    nextStation: Station?,
    progressPercent: Int,
    isDwelling: Boolean,
    isJustGo: Boolean = false,
    reachedCount: Int = 0,
    modifier: Modifier = Modifier
) {
    if (stations.size < 2) return

    val unknownMark = stringResource(R.string.just_go_unknown_mark)
    val displayStations = remember(stations, isJustGo, unknownMark) {
        if (isJustGo) {
            stations + Station(
                id = "__just_go_unknown__",
                name = unknownMark,
                displayName = unknownMark,
                province = "",
                city = "",
                lat = 0.0,
                lng = 0.0,
            )
        } else {
            stations
        }
    }

    val reduceMotion = LocalReduceMotion.current
    val currentStationIndex = remember(displayStations, currentStation) {
        val idx = displayStations.indexOfLast { it.id == currentStation?.id }
        if (idx >= 0) idx else 0
    }
    val clampedPercent = progressPercent.coerceIn(0, 100)
    val scrollState = rememberScrollState()

    // 当站点较多时，自动随进度平滑滚动居中当前车站
    LaunchedEffect(currentStationIndex, displayStations.size) {
        if (displayStations.size > 5) {
            val targetScroll = (scrollState.maxValue * (currentStationIndex.toFloat() / (displayStations.size - 1))).toInt()
            scrollState.animateScrollTo(targetScroll)
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 2.dp,
        shadowElevation = 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 头部标题与进度百分比
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BulletTrainIcon(
                        size = 15.dp,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.focus_route_progress_title),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isDwelling) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.focus_dwelling_label),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (isJustGo) {
                            if (reachedCount > 0) stringResource(R.string.just_go_reached_count, reachedCount)
                            else stringResource(R.string.selection_just_go)
                        } else {
                            "$clampedPercent%"
                        },
                        modifier = Modifier.railNumberMotion(if (isJustGo) reachedCount else clampedPercent),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val isCompact = displayStations.size <= 5
            val contentModifier = if (isCompact) {
                Modifier.fillMaxWidth()
            } else {
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
            }

            Row(
                modifier = contentModifier.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isCompact) Arrangement.SpaceBetween else Arrangement.spacedBy(0.dp)
            ) {
                displayStations.forEachIndexed { index, station ->
                    val isEnd = index == displayStations.size - 1
                    val isPassed = index < currentStationIndex
                    val isCurrent = index == currentStationIndex

                    val itemWidth = if (isCompact) Modifier.weight(1f, fill = false) else Modifier.widthIn(min = 68.dp)

                    Column(
                        modifier = itemWidth,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // 节点图标
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(22.dp)
                        ) {
                            when {
                                isPassed -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Done,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(2.dp)
                                        )
                                    }
                                }
                                isCurrent -> {
                                    if (isDwelling) {
                                        DwellingStationNode(
                                            primaryColor = MaterialTheme.colorScheme.primary,
                                            reduceMotion = reduceMotion,
                                        )
                                    } else {
                                        BulletTrainIcon(
                                            size = 20.dp,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                else -> {
                                    Surface(
                                        shape = CircleShape,
                                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        modifier = Modifier.size(12.dp)
                                    ) {}
                                }
                            }
                        }

                        // 站名
                        Text(
                            text = station.name,
                            style = if (isCurrent) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
                            fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Medium,
                            color = when {
                                isCurrent -> MaterialTheme.colorScheme.primary
                                isPassed -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }

                    // 站与站之间的连线
                    if (!isEnd) {
                        val isSegmentPassed = index < currentStationIndex
                        val isSegmentCurrent = index == currentStationIndex
                        val lineColor = when {
                            isSegmentPassed -> MaterialTheme.colorScheme.primary
                            isSegmentCurrent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        }

                        val lineModifier = if (isCompact) {
                            Modifier
                                .weight(1f)
                                .height(3.dp)
                                .padding(horizontal = 2.dp)
                                .offset(y = (-11).dp)
                                .background(lineColor, CircleShape)
                        } else {
                            Modifier
                                .width(32.dp)
                                .height(3.dp)
                                .offset(y = (-11).dp)
                                .background(lineColor, CircleShape)
                        }

                        Box(modifier = lineModifier)
                    }
                }
            }
        }
    }
}

@Composable
private fun DwellingStationNode(
    primaryColor: Color,
    reduceMotion: Boolean,
) {
    if (reduceMotion) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .drawBehind {
                    drawCircle(color = primaryColor.copy(alpha = 0.28f))
                },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = primaryColor,
                modifier = Modifier.size(12.dp),
            ) {}
        }
        return
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse_train")
    val pulseAlphaState = infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_train_alpha",
    )

    Box(
        modifier = Modifier
            .size(20.dp)
            .drawBehind {
                drawCircle(color = primaryColor.copy(alpha = pulseAlphaState.value))
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = primaryColor,
            modifier = Modifier.size(12.dp),
        ) {}
    }
}
