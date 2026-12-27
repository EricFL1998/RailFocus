package com.hsr.railfocus.ui.timeselection.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railPress
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

/**
 * 可达目的地横向居中滚动选择组件
 *
 * 以紧凑的方形/矩形卡片展示可达车站。行为与上方时间刻度一致：
 * - 每次滑动/停止后自动吸附到中央 item
 * - 中央 item 自动高亮为选中态
 * - 点击相邻车站可将其移至中央
 * - 外部传入的 selectedIndex 变化时同步滚动到该位置
 */
@Composable
fun DestinationList(
    destinations: List<DestinationOption>,
    selectedIndex: Int,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
    onDestinationSelected: ((Int) -> Unit)? = null,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (isLoading && destinations.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        } else if (destinations.isEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                shape = RailSmoothShape(20.dp),
            ) {
                Text(
                    text = stringResource(R.string.dest_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        } else {
            DestinationSnapPicker(
                destinations = destinations,
                selectedIndex = selectedIndex,
                viewportWidth = maxWidth,
            ) { index ->
                onDestinationSelected?.invoke(index)
            }
        }
    }
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@Composable
private fun DestinationSnapPicker(
    destinations: List<DestinationOption>,
    selectedIndex: Int,
    viewportWidth: Dp,
    onIndexSelected: (Int) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    // 随字号增宽，同时保留两侧车站的露出区域，提示左右滑动。
    val boxWidth = (112.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))
        .coerceAtMost(viewportWidth * 0.75f)
    val spacing = 8.dp
    val centerPadding = ((viewportWidth - boxWidth) / 2).coerceAtLeast(0.dp)

    val pagerState = rememberPagerState(
        initialPage = selectedIndex.coerceIn(0, destinations.size - 1),
    ) { destinations.size }

    // 外部 selectedIndex 变化时同步滚动（例如时长变化后重置到 0）
    LaunchedEffect(selectedIndex, destinations.size) {
        val target = selectedIndex.coerceIn(0, destinations.size - 1)
        if (pagerState.currentPage != target) {
            if (reduceMotion) pagerState.scrollToPage(target) else pagerState.animateScrollToPage(target)
        }
    }

    // 滑动到新目的地时触发触觉反馈
    val hapticFeedback = LocalHapticFeedback.current
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .drop(1)
            .collectLatest {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
    }

    // 滚动时实时更新选中项（与 TimeDurationPicker 一致的 currentPage 模式）
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .drop(1)
            .debounce(kotlin.time.Duration.parse("80ms"))
            .collectLatest { page ->
                onIndexSelected(page)
            }
    }

    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

    HorizontalPager(
        state = pagerState,
        pageSize = PageSize.Fixed(boxWidth),
        pageSpacing = spacing,
        contentPadding = PaddingValues(horizontal = centerPadding),
        beyondViewportPageCount = 2,
        flingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            snapPositionalThreshold = 0.5f,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) { page ->
        val destination = destinations[page]
        // 视觉选中态实时跟随 pagerState.currentPage，确保滑过中心即刻丝滑过渡（路由重算仍保留 80ms 防抖）
        val isSelected = (page == pagerState.currentPage)
        DestinationBox(
            destination = destination,
            isSelected = isSelected,
            onClick = {
                if (pagerState.currentPage != page) {
                    coroutineScope.launch {
                        if (reduceMotion) pagerState.scrollToPage(page) else pagerState.animateScrollToPage(page)
                    }
                }
            },
            modifier = Modifier
                .width(boxWidth)
                .graphicsLayer {
                    val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                    val scale = if (reduceMotion) 1f else 1f - offset.absoluteValue.coerceAtMost(1f) * 0.055f
                    scaleX = scale
                    scaleY = scale
                },
        )
    }
}

/** 目的地卡片按内容增高，站名、时长和里程分别排版。 */
@Composable
fun DestinationBox(
    destination: DestinationOption,
    isSelected: Boolean,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val reduceMotion = LocalReduceMotion.current
    val animatedCorner by animateDpAsState(
        targetValue = if (isSelected) 24.dp else 16.dp,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.82f, stiffness = 520f),
        label = "dest_corner",
    )
    val cardShape = RailSmoothShape(animatedCorner)

    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 1f, stiffness = 800f),
        label = "dest_container",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 1f, stiffness = 800f),
        label = "dest_content",
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .semantics { selected = isSelected }
            .railPress(interactionSource, cardShape),
        color = containerColor,
        contentColor = contentColor,
        shape = cardShape,
    ) {
        val unknownMark = stringResource(R.string.just_go_unknown_mark)
        val stationLabel = if (destination.isJustGo) unknownMark else destination.station.name
        val durationLabel = if (destination.isJustGo) {
            stringResource(R.string.selection_just_go)
        } else {
            formatDurationFull(destination.travelTimeMinutes)
        }
        val distanceLabel = if (destination.isJustGo) {
            unknownMark + stringResource(R.string.history_unit_km)
        } else {
            String.format(java.util.Locale.CHINA, "%.0f", destination.distance) + stringResource(R.string.history_unit_km)
        }

        val stationLineHeight = MaterialTheme.typography.titleMedium.lineHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // 保留两行站名的高度，滑过长站名时避免触发地图重新取景。
            Box(
                modifier = Modifier.heightIn(min = with(LocalDensity.current) { stationLineHeight.toDp() * 2 }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stationLabel,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                )
            }
            Text(
                text = durationLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = distanceLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                textAlign = TextAlign.Center,
                color = if (isSelected) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
