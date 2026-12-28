package com.hsr.railfocus.ui.timeselection.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                shape = RailSmoothShape(24.dp),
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
    val boxWidth = (92.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))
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
        flingBehavior = rememberDestinationFlingBehavior(pagerState),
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
                    // 绘制阶段计算视差、缩放与旋转：使用 Offscreen 合成确保半透明滑动期间圆角与填充整体平滑，不出现内部矩形重影
                    val pageOffset = if (reduceMotion) 0f else (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                    val distance = pageOffset.absoluteValue
                    val scale = 1f - (distance * 0.08f).coerceIn(0f, 0.08f)
                    val targetAlpha = 1f - (distance * 0.35f).coerceIn(0f, 0.35f)
                    scaleX = scale
                    scaleY = scale
                    alpha = targetAlpha
                    translationX = pageOffset * size.width * 0.08f
                    rotationZ = (pageOffset * 2f).coerceIn(-2f, 2f)
                    compositingStrategy = if (targetAlpha < 0.995f) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                },
        )
    }
}

@Composable
private fun rememberDestinationFlingBehavior(state: PagerState): TargetedFlingBehavior {
    // 慢拖时按已高亮的卡片归位。默认吸附按拖动距离对卡宽取余，跨过卡宽但尚未
    // 跨过间距时，可能把已经选中的下一站拉回上一站。
    val centered = remember(state) {
        object : SnapLayoutInfoProvider {
            override fun calculateApproachOffset(velocity: Float, decayOffset: Float) = 0f

            override fun calculateSnapOffset(velocity: Float): Float {
                val layout = state.layoutInfo
                return -state.currentPageOffsetFraction * (layout.pageSize + layout.pageSpacing)
            }
        }
    }
    val settle = rememberSnapFlingBehavior(centered)
    val fling = PagerDefaults.flingBehavior(state)
    // 与 Compose 的快速拨动阈值一致，保留原来顺着手势翻页的行为。
    val flingThreshold = with(LocalDensity.current) { 400.dp.toPx() }
    return remember(settle, fling, flingThreshold) {
        object : TargetedFlingBehavior {
            override suspend fun ScrollScope.performFling(
                initialVelocity: Float,
                onRemainingDistanceUpdated: (Float) -> Unit,
            ): Float = if (initialVelocity.absoluteValue < flingThreshold) {
                with(settle) { performFling(0f, onRemainingDistanceUpdated) }
            } else {
                with(fling) { performFling(initialVelocity, onRemainingDistanceUpdated) }
            }
        }
    }
}

/**
 * 紧凑目的地方块卡片
 *
 * 透明背景、带半透明背景或选中态的圆角方块，包含车站名、时长、距离。
 * 选中态使用品牌主色填充，未选中态使用半透明表面色。
 */
@Composable
fun DestinationBox(
    destination: DestinationOption,
    isSelected: Boolean,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val reduceMotion = LocalReduceMotion.current
    val animatedScale by animateFloatAsState(
        targetValue = if (isSelected) 1.03f else 0.98f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = 0.60f,
            stiffness = 500f
        ),
        label = "dest_scale"
    )
    val animatedCorner by animateDpAsState(
        targetValue = if (isSelected) 28.dp else 21.dp,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.62f, stiffness = 520f),
        label = "dest_corner"
    )
    val cardShape = RailSmoothShape(animatedCorner)

    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
        },
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 1f, stiffness = 800f),
        label = "dest_container",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 1f, stiffness = 800f),
        label = "dest_content",
    )
    val secondaryContentColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    // 使用无硬件投影的扁平 Surface + 显式圆角裁剪，避免半透明滑动时硬件阴影/双层描边透底形成直角伪影
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .semantics { selected = isSelected }
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
            }
            .railPress(interactionSource, cardShape, pressedScale = 0.97f)
            .clip(cardShape),
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = if (isSelected) null else BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 97.dp)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 车站名称
            Text(
                text = stationLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                color = contentColor,
                textAlign = TextAlign.Center,
            )

            // 时长 + 距离（等宽数字对齐）
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = durationLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = distanceLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = secondaryContentColor,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
