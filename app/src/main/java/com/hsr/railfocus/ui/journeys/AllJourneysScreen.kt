package com.hsr.railfocus.ui.journeys

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.MapLibreView
import com.hsr.railfocus.ui.components.mapSurfaceColor
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.pressScale
import com.hsr.railfocus.util.ChinaBounds
import kotlinx.coroutines.delay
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
private const val OVERVIEW_ZOOM = 3.5

/** 没有任何已完成旅程时的兜底中心：整片中国 */
private val CHINA_CENTER: LatLng = LatLng(
    (ChinaBounds.bounds.latitudeNorth + ChinaBounds.bounds.latitudeSouth) / 2,
    (ChinaBounds.bounds.longitudeEast + ChinaBounds.bounds.longitudeWest) / 2,
)

/**
 * 总旅程视图
 *
 * 全屏地图，把全部已完成旅程的线路同时画出来；进入时相机先缩到最小级别（一屏装下整片中国），
 * 并居中在全部线路的重心上，之后可以用手势自由缩放拖动。
 */
@Composable
fun AllJourneysScreen(
    onBack: () -> Unit,
    viewModel: AllJourneysViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AllJourneysContent(uiState, onBack) { onRendered ->
        MapLibreView(
            modifier = Modifier.fillMaxSize(),
            showLocationMarker = false,
            initialZoom = OVERVIEW_ZOOM,
            minZoom = OVERVIEW_ZOOM,
            maxZoom = 12.0,
            stations = emptyList(),
            showStationMarkers = false,
            overviewCamera = (uiState.cameraCenter ?: CHINA_CENTER) to OVERVIEW_ZOOM,
            overlayRoutes = uiState.routes,
            enableGestures = true,
            onMapFullyRendered = onRendered,
        )
    }
}

@Composable
internal fun AllJourneysContent(
    uiState: AllJourneysUiState,
    onBack: () -> Unit,
    mapContent: @Composable (onRendered: () -> Unit) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val hasRoutes = uiState.routes.isNotEmpty()
    var mapVisible by remember(uiState.isLoading) { mutableStateOf(false) }
    LaunchedEffect(uiState.isLoading, mapVisible) {
        if (!uiState.isLoading && !mapVisible) {
            // 部分设备或离线瓦片缺失时，渲染器可能始终不报告 fully rendered。
            delay(2_500)
            mapVisible = true
        }
    }

    Box(Modifier.fillMaxSize().background(mapSurfaceColor(MaterialTheme.colorScheme.background))) {
        // 仅在有最终相机目标后创建地图，避免先展示默认坐标再跳到线路中心。
        if (!uiState.isLoading) {
            mapContent { mapVisible = true }
        }
        AnimatedVisibility(
            visible = !mapVisible,
            enter = EnterTransition.None,
            exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(Motion.Base)),
        ) {
            JourneyMapCover(reduceMotion)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val backSource = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = onBack,
                    interactionSource = backSource,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .pressScale(backSource),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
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
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    tonalElevation = 3.dp,
                    shadowElevation = 4.dp,
                ) {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                        Text(
                            text = stringResource(R.string.all_journeys_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                        )
                        if (!uiState.isLoading) {
                            Text(
                                text = stringResource(
                                    R.string.all_journeys_summary,
                                    uiState.journeyCount,
                                    NumberFormat.getNumberInstance(Locale.CHINA).format(uiState.totalDistanceKm.toLong()),
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = mapVisible,
            modifier = Modifier.align(if (hasRoutes) Alignment.BottomCenter else Alignment.Center),
            enter = if (reduceMotion) EnterTransition.None else
                fadeIn(tween(Motion.Base)) + slideInVertically(Motion.enter()) { it / 5 },
            exit = ExitTransition.None,
        ) {
            if (hasRoutes) RailwayFootprintCard(uiState)
            else EmptyJourneysHint(Modifier.padding(32.dp))
        }
    }
}

@Composable
private fun JourneyMapCover(reduceMotion: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().background(mapSurfaceColor(colors.background)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BulletTrainIcon(size = 40.dp, tint = colors.primary)
            if (!reduceMotion) {
                LinearProgressIndicator(
                    modifier = Modifier.width(96.dp).height(4.dp),
                    trackColor = colors.surfaceContainerHighest,
                )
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
    var isExpanded by remember { mutableStateOf(true) }
    val reduceMotion = LocalReduceMotion.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 0f else 180f,
        animationSpec = if (reduceMotion) snap() else Motion.enter(),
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
                    .clickable { isExpanded = !isExpanded },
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

                FilledTonalIconButton(
                    onClick = { isExpanded = !isExpanded },
                    shape = CircleShape,
                    modifier = Modifier.size(34.dp),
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
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "${(litPercent * 100).toInt()}%",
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
