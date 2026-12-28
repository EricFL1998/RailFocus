package com.hsr.railfocus.ui.journeys

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.pressScale
import com.hsr.railfocus.ui.theme.railAction
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.util.ChinaBounds
import org.maplibre.android.geometry.LatLng
import java.text.NumberFormat
import java.util.Locale

/**
 * 总旅程视图的默认缩放级别：往外缩到底图仍然铺满屏幕的最远一级。
 *
 * 打包的矢量瓦片覆盖 z0-10（见 MapLibreView 里底图 source 的 minzoom/maxzoom），
 * 但源数据只有中国范围内的要素，瓦片只覆盖到「赤道以北、东经 45° 以东」这一片。
 * z3 的瓦片正好覆盖 lat 0-66.5、lng 45-180，屏幕（约 2.2:1）能完整落在这片范围内：
 * 43.95°N 处一屏约装下 26 个经度、40 个纬度，再往外缩上下就会出现没有地图的空白带。
 */
internal const val JourneyOverviewZoom = 3.5

/** 没有任何已完成旅程时的兜底中心：整片中国 */
internal val JourneyOverviewCenter: LatLng = LatLng(
    (ChinaBounds.bounds.latitudeNorth + ChinaBounds.bounds.latitudeSouth) / 2,
    (ChinaBounds.bounds.longitudeEast + ChinaBounds.bounds.longitudeWest) / 2,
)

/** 首页地图始终在下层接收手势，只有上下两组控件随概览镜头进出。 */
@Composable
internal fun AllJourneysOverlay(
    uiState: AllJourneysUiState,
    onBack: () -> Unit,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        JourneyControls(visible = visible, fromTop = true) {
            JourneyToolbar(uiState, visible, onBack)
        }
        JourneyControls(visible = visible && !uiState.isLoading, fromTop = false) {
            if (uiState.routes.isNotEmpty()) {
                RailwayFootprintCard(uiState)
            } else if (!uiState.isLoading) {
                EmptyJourneysHint(Modifier.navigationBarsPadding().padding(16.dp))
            }
        }
    }
}

@Composable
private fun BoxScope.JourneyControls(
    visible: Boolean,
    fromTop: Boolean,
    content: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    // 也覆盖首次组合时相机已开始移动的情形。快速反向时沿用当前偏移和速度。
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = visible
    val arrive = spring<IntOffset>(dampingRatio = 0.92f, stiffness = 260f)
    val depart = spring<IntOffset>(dampingRatio = 0.92f, stiffness = 560f)
    val direction = if (fromTop) -1 else 1
    AnimatedVisibility(
        visibleState = visibility,
        modifier = Modifier.align(if (fromTop) Alignment.TopStart else Alignment.BottomCenter),
        enter = if (reduceMotion) EnterTransition.None else slideInVertically(arrive) { direction * it },
        exit = if (reduceMotion) ExitTransition.None else slideOutVertically(depart) { direction * it },
    ) {
        content()
    }
}

@Composable
private fun JourneyToolbar(
    uiState: AllJourneysUiState,
    visible: Boolean,
    onBack: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val colors = MaterialTheme.colorScheme
    val container = colors.surfaceContainerHigh.copy(alpha = 0.94f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val backSource = remember { MutableInteractionSource() }
        var returning by remember(visible) { mutableStateOf(false) }
        FilledTonalIconButton(
            onClick = {
                if (visible && !returning) {
                    returning = true
                    onBack()
                }
            },
            enabled = visible && !returning,
            interactionSource = backSource,
            shape = CircleShape,
            modifier = Modifier.size(48.dp).pressScale(backSource),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = container,
                contentColor = colors.onSurface,
                disabledContainerColor = container,
                disabledContentColor = colors.onSurface,
            ),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.selection_back),
            )
        }

        Surface(
            modifier = Modifier.weight(1f, fill = false),
            shape = RoundedCornerShape(28.dp),
            color = container,
            contentColor = colors.onSurface,
            tonalElevation = 3.dp,
            shadowElevation = 4.dp,
        ) {
            Column(
                Modifier
                    .animateContentSize(if (reduceMotion) snap() else Motion.enter())
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(
                    text = stringResource(R.string.all_journeys_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )
                if (uiState.isLoading) {
                    Box(Modifier.width(128.dp).height(20.dp), contentAlignment = Alignment.CenterStart) {
                        if (reduceMotion) {
                            Icon(
                                imageVector = Icons.Default.HourglassEmpty,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp).progressSemantics(),
                                tint = colors.primary,
                            )
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    }
                } else {
                    Text(
                        text = stringResource(
                            R.string.all_journeys_summary,
                            uiState.journeyCount,
                            NumberFormat.getNumberInstance(Locale.CHINA).format(uiState.totalDistanceKm.toLong()),
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.railNumberMotion(uiState.journeyCount to uiState.totalDistanceKm.toLong()),
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * 华夏铁路足迹 · 通关文牒悬浮卡片
 */
@Composable
internal fun RailwayFootprintCard(
    uiState: AllJourneysUiState,
    modifier: Modifier = Modifier,
) {
    var isExpanded by remember { mutableStateOf(false) }
    val reduceMotion = LocalReduceMotion.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 0f else 180f,
        animationSpec = if (reduceMotion) snap() else Motion.expressiveSpatial,
        label = "footprint_chevron",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // 头部标题与折叠切换
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .railAction(onClick = { isExpanded = !isExpanded }, radius = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(34.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            BulletTrainIcon(
                                contentDescription = null,
                                size = 18.dp,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.all_journeys_footprint_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                val expandSource = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = { isExpanded = !isExpanded },
                    interactionSource = expandSource,
                    shape = CircleShape,
                    modifier = Modifier.size(34.dp).pressScale(expandSource),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = stringResource(if (isExpanded) R.string.all_journeys_collapse else R.string.all_journeys_expand),
                        modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
                    )
                }
            }

            // 无论折叠还是展开，始终展示省级行政区点亮进度
            val totalProvinces = 34
            val litProvinces = uiState.visitedProvinceCount.coerceIn(0, totalProvinces)
            val litPercent = (litProvinces.toFloat() / totalProvinces).coerceIn(0f, 1f)

            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.all_journeys_provinces_lit, litProvinces),
                        modifier = Modifier.railNumberMotion(litProvinces, tapFeedback = true),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "${(litPercent * 100).toInt()}%",
                        modifier = Modifier.railNumberMotion(litProvinces, tapFeedback = true),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LinearProgressIndicator(
                    progress = { litPercent },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                )
            }

            // 底边由父布局固定。只让详情区改变高度，顶部间距随内容一起收至零。
            AnimatedVisibility(
                visible = isExpanded,
                enter = if (reduceMotion) EnterTransition.None else
                    expandVertically(Motion.enter(), expandFrom = Alignment.Bottom) + fadeIn(Motion.enter()),
                exit = if (reduceMotion) ExitTransition.None else
                    shrinkVertically(Motion.enter(), shrinkTowards = Alignment.Bottom) + fadeOut(tween(Motion.Fast)),
            ) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    // 4列核心指标：色调小块 + 等宽数字
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FootprintMetricItem(
                            label = stringResource(R.string.all_journeys_stat_trips),
                            value = "${uiState.journeyCount} 趟",
                            modifier = Modifier.weight(1f),
                        )
                        FootprintMetricItem(
                            label = stringResource(R.string.all_journeys_stat_distance),
                            value = "${NumberFormat.getNumberInstance(Locale.CHINA).format(uiState.totalDistanceKm.toLong())} km",
                            modifier = Modifier.weight(1f),
                        )
                        val focusHours = uiState.totalFocusMinutes / 60
                        val focusRemainingMin = uiState.totalFocusMinutes % 60
                        val focusText = if (focusHours > 0) "${focusHours}h ${focusRemainingMin}m" else "${uiState.totalFocusMinutes}m"
                        FootprintMetricItem(
                            label = stringResource(R.string.all_journeys_stat_focus),
                            value = focusText,
                            modifier = Modifier.weight(1f),
                        )
                        FootprintMetricItem(
                            label = stringResource(R.string.all_journeys_stat_stations),
                            value = "${uiState.visitedStationCount} 座",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // 已点亮省份横向流转标签
                    if (uiState.visitedProvinces.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(uiState.visitedProvinces) { province ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = province,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FootprintMetricItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                modifier = Modifier.railNumberMotion(value, tapFeedback = true),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun EmptyJourneysHint(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Route,
                contentDescription = null,
                modifier = Modifier
                    .size(48.dp)
                    .alpha(0.55f),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.all_journeys_empty_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.all_journeys_empty_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
