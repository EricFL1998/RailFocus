package com.hsr.railfocus.ui.timeselection.components

import kotlinx.coroutines.launch
import androidx.compose.animation.*
import kotlin.math.absoluteValue

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.res.stringResource
import com.hsr.railfocus.R
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.theme.RailFocusTheme
import kotlin.math.abs
import kotlin.math.roundToInt


/**
 * 横向滚动数字刻度条时间选择器
 *
 * 每页对应 1 分钟；主刻度（每 5 分钟）标签显示在刻度下方。
 * 绿色药丸显示在顶部中央，并随滑动实时更新。
 */
@Composable
fun TimeDurationPicker(
    selectedDuration: Int?,
    onDurationSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minDuration: Int = 15,
    maxDuration: Int = 300,
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val snapStep = 1
    val tickSpacing = 20.dp // 增加间距 (从 14dp -> 20dp)，提供更大的精细调节空间
    val tickSpacingPx = with(density) { tickSpacing.toPx() }

    fun indexToDuration(index: Int): Int = minDuration + (index * snapStep)
    fun durationToIndex(duration: Int): Int = (duration - minDuration) / snapStep
    fun isMajorTick(duration: Int): Boolean = ((duration - minDuration) % 5 == 0)


    val totalSnapCount = (((maxDuration - minDuration) / snapStep) + 1)

    val initialPage = remember { durationToIndex(selectedDuration ?: minDuration) }
    val pagerState = rememberPagerState(initialPage = initialPage) { totalSnapCount }

    var viewportWidthPx by remember { mutableIntStateOf(0) }
    val centerPadding = with(density) {
        ((viewportWidthPx / 2f) - (tickSpacingPx / 2f)).coerceAtLeast(0f).toDp()
    }

    // 仅在滑动结束且刻度与当前选中值确实不同时才回调，避免首次组合重复触发路线计算
    val currentSelectedDuration by rememberUpdatedState(selectedDuration)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage to pagerState.isScrollInProgress }
            .collect { (page, scrolling) ->
                if (!scrolling) {
                    val duration = indexToDuration(page)
                    if (duration != currentSelectedDuration) {
                        onDurationSelected(duration)
                    }
                }
            }
    }

    // 滑动到新刻度时触发触觉反馈（跳过首次组合，避免刚进入页面就震动）
    val hapticFeedback = LocalHapticFeedback.current
    LaunchedEffect(pagerState) {
        var initialized = false
        snapshotFlow { pagerState.currentPage }
            .collect {
                if (initialized) {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else {
                    initialized = true
                }
            }
    }

    // 同步外部 selectedDuration 到 pager (主要用于初始加载)
    LaunchedEffect(selectedDuration) {
        selectedDuration?.let { duration ->
            val page = durationToIndex(duration)
            if (page != pagerState.currentPage && page in 0 until totalSnapCount) {
                // 如果当前没在手动滑动，才同步外部数据（防止循环冲突）
                if (!pagerState.isScrollInProgress) {
                    pagerState.scrollToPage(page)
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val pillCornerRadius by animateDpAsState(
            targetValue = if (pagerState.isScrollInProgress) 14.dp else 24.dp,
            animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
            label = "duration_pill_radius",
        )

        // 当前选中时间药丸：独立置于上方，阴影完整不被裁切，滑动时圆角弹性形变
        Surface(
            shape = RoundedCornerShape(pillCornerRadius),
            color = MaterialTheme.colorScheme.primary,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
            modifier = Modifier
                .pointerInput(totalSnapCount) {
                    detectTapGestures {
                        val page = pagerState.currentPage
                        if (page in 0 until totalSnapCount) {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(
                                    page,
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                                )
                            }
                        }
                    }
                },
        ) {
            AnimatedContent(
                targetState = indexToDuration(pagerState.currentPage),
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInVertically { it / 2 } + fadeIn(tween(140))).togetherWith(
                            slideOutVertically { -it / 2 } + fadeOut(tween(140))
                        )
                    } else {
                        (slideInVertically { -it / 2 } + fadeIn(tween(140))).togetherWith(
                            slideOutVertically { it / 2 } + fadeOut(tween(140))
                        )
                    }
                },
                label = "duration_pill_anim"
            ) { durationVal ->
                Text(
                    text = formatDurationFull(durationVal),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }

        val snapFlingBehavior = rememberNearestTickFlingBehavior(pagerState)

        // 刻度滚轮：无底框直融地图，两侧柔和渐变淡出，视觉通透不叠框
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .onSizeChanged { size -> viewportWidthPx = size.width },
        ) {
            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(tickSpacing),
                contentPadding = PaddingValues(horizontal = centerPadding),
                beyondViewportPageCount = 10,
                flingBehavior = snapFlingBehavior,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0.0f to Color.Transparent,
                                0.12f to Color.Black,
                                0.88f to Color.Black,
                                1.0f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) { page ->
                val duration = indexToDuration(page)
                val isSelected = page == pagerState.currentPage
                val isMajor = isMajorTick(duration)
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                val proximity = (1f - (pageOffset / 2.5f)).coerceIn(0f, 1f)

                ScaleTick(
                    duration = duration,
                    isSelected = isSelected,
                    isMajor = isMajor,
                    proximity = proximity,
                    tickSpacing = tickSpacingPx,
                )
            }

            // 中央固定指示针：与下方 ScaleTick 刻度带 (top=6dp, height=22dp) 逐像素对齐
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    .width(3.dp)
                    .height(22.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(1.5.dp)),
            )
        }
    }
}

@Composable
private fun rememberNearestTickFlingBehavior(pagerState: PagerState): TargetedFlingBehavior {
    val decaySpec = rememberSplineBasedDecay<Float>()
    return remember(pagerState, decaySpec) {
        NearestTickFlingBehavior(
            state = pagerState,
            decaySpec = decaySpec,
            snapSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        )
    }
}

/**
 * 吸附到最近刻度的 fling 行为。
 *
 * 为什么不用 [androidx.compose.foundation.pager.PagerDefaults.flingBehavior]：Pager 默认的吸附逻辑
 * （PagerSnapLayoutInfoProvider）用“手指从按下到抬起的总位移 ÷ 页宽”的小数部分来决定最终停在哪个
 * 刻度。本组件的页宽只有 20dp（480dpi 下约 60px），而一次拖动的手指位移往往是页宽的几十倍，于是那个
 * 小数部分几乎是随机的，松手后会额外跳一格——想选 25 分钟却几乎总是得到 24 或 26。
 *
 * 这里改成完全依据真实滚动位置（currentPage + currentPageOffsetFraction）取最近刻度：
 * 先按速度做惯性衰减，再无条件下沉到指示线下方的那一格，与手指位移无关，因此任何速度下都能精确停在
 * 想要的那一分钟。
 */
private class NearestTickFlingBehavior(
    private val state: PagerState,
    private val decaySpec: DecayAnimationSpec<Float>,
    private val snapSpec: AnimationSpec<Float>,
) : TargetedFlingBehavior {

    override suspend fun ScrollScope.performFling(
        initialVelocity: Float,
        onRemainingDistanceUpdated: (Float) -> Unit,
    ): Float {
        // 1) 惯性阶段：完全按速度衰减，碰到列表两端时停下
        if (initialVelocity != 0f) {
            var lastValue = 0f
            AnimationState(initialValue = 0f, initialVelocity = initialVelocity)
                .animateDecay(decaySpec) {
                    val delta = value - lastValue
                    lastValue = value
                    val consumed = scrollBy(delta)
                    if (abs(delta - consumed) > ConsumedTolerancePx) cancelAnimation()
                }
        }

        // 2) 吸附阶段：目标是离当前滚动位置最近的整数刻度，也就是指示线下方的那个刻度
        val snapDelta = nearestTickDeltaPx()
        if (abs(snapDelta) > ConsumedTolerancePx) {
            onRemainingDistanceUpdated(snapDelta)
            var consumedUpToNow = 0f
            AnimationState(initialValue = 0f).animateTo(snapDelta, snapSpec) {
                val delta = value - consumedUpToNow
                val consumed = scrollBy(delta)
                if (abs(delta - consumed) > ConsumedTolerancePx) cancelAnimation()
                consumedUpToNow += consumed
            }
        }

        onRemainingDistanceUpdated(0f)
        // 速度已被吸收，不再传给父级滚动容器
        return 0f
    }

    /** 到最近整数刻度的像素距离，正数表示需要向前滚动。 */
    private fun nearestTickDeltaPx(): Float {
        val pageCount = state.pageCount
        if (pageCount == 0) return 0f
        val layoutInfo = state.layoutInfo
        val pageWithSpacing = (layoutInfo.pageSize + layoutInfo.pageSpacing).toFloat()
        if (pageWithSpacing <= 0f) return 0f
        // currentPage + currentPageOffsetFraction 即当前指示线所在的小数刻度位置
        val fractionalPage = state.currentPage + state.currentPageOffsetFraction
        val targetPage = fractionalPage.roundToInt().coerceIn(0, pageCount - 1)
        return (targetPage - fractionalPage) * pageWithSpacing
    }
}

private const val ConsumedTolerancePx = 0.5f

@Composable
private fun ScaleTick(
    duration: Int,
    isSelected: Boolean,
    isMajor: Boolean,
    proximity: Float,
    tickSpacing: Float,
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f)
    val haloColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
    val tickColor = if (proximity > 0.05f) {
        androidx.compose.ui.graphics.lerp(inactiveColor, activeColor, proximity)
    } else inactiveColor

    // 刻度带 (22dp) + 间距 (2dp) + 标签带 (16dp) = 40dp，在 52dp 容器内上下各留 6dp 严格居中；
    // 所有主/次刻度围绕同一条水平中轴线对称伸展，呈精密表盘视觉平衡感。
    val baseHeight = if (isMajor) 13.dp else 7.dp
    val peakHeight = if (isMajor) 20.dp else 11.dp
    val dynamicHeight = baseHeight + (peakHeight - baseHeight) * proximity

    Column(
        modifier = Modifier
            .width(with(LocalDensity.current) { tickSpacing.toDp() })
            .fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // 固定 22dp 高度的刻度带，所有刻度线相对中轴线垂直居中
        Box(
            modifier = Modifier.height(22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(if (proximity > 0.6f) 2.5.dp else 2.dp)
                    .height(dynamicHeight)
                    .background(tickColor, RoundedCornerShape(1.5.dp)),
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        // 固定 16dp 高度的标签带（带浅底柔光晕，无底框直融地图依然清晰可读）
        Box(
            modifier = Modifier
                .height(16.dp)
                .wrapContentWidth(unbounded = true),
            contentAlignment = Alignment.Center,
        ) {
            if (isMajor) {
                val labelAlpha = (0.68f + proximity * 0.32f).coerceIn(0f, 1f)
                Text(
                    text = formatDurationShort(duration),
                    color = if (proximity > 0.6f) activeColor else MaterialTheme.colorScheme.onSurface.copy(alpha = labelAlpha),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                        shadow = Shadow(
                            color = haloColor,
                            offset = Offset.Zero,
                            blurRadius = 6f,
                        ),
                    ),
                    fontWeight = if (proximity > 0.6f) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                )
            }
        }
    }
}

/**
 * 完整中文格式，用于药丸和目的地卡片。
 */
@Composable
fun formatDurationFull(minutes: Int): String {
    return when {
        minutes < 60 -> stringResource(R.string.selection_duration_minutes, minutes)
        else -> {
            val hours = minutes / 60
            val mins = minutes % 60
            if (mins == 0) {
                stringResource(R.string.selection_duration_hours, hours)
            } else {
                stringResource(R.string.selection_duration_hours_mins, hours, mins)
            }
        }
    }
}

/**
 * 短格式，用于刻度标签，使用数字时间格式避免截断。
 */
fun formatDurationShort(minutes: Int): String {
    val hours = minutes / 60
    val mins = minutes % 60
    return if (hours > 0) {
        "%d:%02d".format(hours, mins)
    } else {
        "%d".format(mins)
    }
}

@Preview(showBackground = true)
@Composable
private fun TimeDurationPickerPreview() {
    RailFocusTheme {
        TimeDurationPicker(
            selectedDuration = 93,
            onDurationSelected = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun TimeDurationPickerShortPreview() {
    RailFocusTheme {
        TimeDurationPicker(
            selectedDuration = 18,
            minDuration = 15,
            maxDuration = 40,
            onDurationSelected = {},
        )
    }
}
