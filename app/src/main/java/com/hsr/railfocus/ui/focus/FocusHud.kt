package com.hsr.railfocus.ui.focus

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.CompanionAvatars
import com.hsr.railfocus.ui.theme.ContextLine
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.RailColors
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.TimerDisplay
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.ui.theme.railPress
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val CLOCK_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

// 短区间发车时也可能已在下一站十公里内。站牌出现时按本区间的前后半程区分进出站。
private val FocusSessionUiState.approachingPlatform: Boolean
    get() = !isPaused && !isDwelling && legProgress >= 0.5f

/** 顶部胶囊的状态区和选项区独立响应点击。没有可展开的面板时，状态区只展示信息。 */
@Composable
fun FocusTopStatusPill(
    state: FocusSessionUiState,
    panelTitle: String?,
    isPanelExpanded: Boolean,
    onTogglePanel: () -> Unit,
    companionAvatarSeeds: List<Int> = emptyList(),
    modifier: Modifier = Modifier,
    platformSignVisible: Boolean = false,
    options: @Composable () -> Unit,
) {
    val pillContainerColor by animateColorAsState(
        targetValue = when {
            state.isPaused -> MaterialTheme.colorScheme.tertiaryContainer
            state.isDwelling -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(Motion.Base),
        label = "top_pill_bg",
    )
    val pillContentColor by animateColorAsState(
        targetValue = when {
            state.isPaused -> MaterialTheme.colorScheme.onTertiaryContainer
            state.isDwelling -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(Motion.Base),
        label = "top_pill_fg",
    )

    val panelModifier = if (panelTitle != null) {
        val panelSource = remember { MutableInteractionSource() }
        val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 8.dp, bottomEnd = 8.dp, bottomStart = 24.dp)
        Modifier
            .railPress(panelSource, shape, pressedScale = 0.98f)
            .clip(shape)
            .clickable(
                interactionSource = panelSource,
                role = Role.Button,
                onClickLabel = stringResource(
                    if (isPanelExpanded) R.string.focus_collapse_panel else R.string.focus_expand_panel,
                    panelTitle,
                ),
                onClick = onTogglePanel,
            )
    } else {
        Modifier
    }
    Surface(
        modifier = modifier,
        shape = RailSmoothShape(24.dp),
        color = pillContainerColor,
        contentColor = pillContentColor,
        shadowElevation = 3.dp,
        tonalElevation = 2.dp,
    ) {
        // 站名换行时让选项的点击区和菜单锚点一并延伸到胶囊底部。
        Row(
            modifier = Modifier.heightIn(min = 48.dp).height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxHeight()
                    .then(panelModifier)
                    .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val focusType = state.focusType
                if (focusType != null) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(focusType.containerColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = focusType.icon,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = focusType.color,
                        )
                    }
                } else {
                    BulletTrainIcon(
                        size = 18.dp,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }

                FocusTopStatusText(
                    state = state,
                    platformSignVisible = platformSignVisible,
                    modifier = Modifier.weight(1f, fill = false),
                )

                CompanionAvatars(companionAvatarSeeds, size = 20.dp)

                if (panelTitle != null) {
                    Icon(
                        imageVector = if (isPanelExpanded) {
                            Icons.Default.KeyboardArrowUp
                        } else {
                            Icons.Default.KeyboardArrowDown
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = pillContentColor.copy(alpha = 0.78f),
                    )
                }
            }
            VerticalDivider(Modifier.height(18.dp), color = pillContentColor.copy(alpha = 0.18f))
            options()
        }
    }
}

@Composable
private fun FocusTopStatusText(
    state: FocusSessionUiState,
    platformSignVisible: Boolean,
    modifier: Modifier,
) {
    val isApproaching = if (platformSignVisible) {
        state.approachingPlatform
    } else {
        !state.isJustGo && state.overallProgress > 0.9f && !state.isPaused && !state.isDwelling
    }
    val focusType = state.focusType
    val unknownMark = stringResource(R.string.just_go_unknown_mark)
    val statusText = when {
        state.isPaused -> stringResource(R.string.focus_paused_badge)
        platformSignVisible -> when {
            state.canAlightAtStation -> stringResource(R.string.just_go_platform_can_alight)
            state.isDwelling -> stringResource(R.string.focus_dwelling_label)
            isApproaching -> stringResource(R.string.focus_approaching_label)
            else -> focusType?.displayName ?: stringResource(R.string.focus_departing_label)
        }
        state.isDwelling && state.canAlightAtStation -> stringResource(
            R.string.just_go_dwelling_can_alight,
            state.currentStation?.displayName ?: state.startStation.displayName,
        )
        state.isDwelling -> stringResource(
            R.string.focus_dwelling_context,
            state.currentStation?.displayName ?: state.startStation.displayName,
        )
        state.isJustGo -> {
            if (focusType != null) "${focusType.displayName} · $unknownMark"
            else "${state.startStation.displayName} → $unknownMark"
        }
        isApproaching -> stringResource(R.string.focus_approaching, state.endStation.displayName)
        focusType != null -> "${focusType.displayName} · ${state.endStation.displayName}"
        else -> "${state.startStation.displayName} → ${state.endStation.displayName}"
    }

    Text(
        text = statusText,
        modifier = modifier,
        style = MaterialTheme.typography.labelLarge.copy(lineBreak = LineBreak.Heading),
        fontWeight = FontWeight.Bold,
        color = if (isApproaching) RailColors.SignalYellow else LocalContentColor.current,
        textAlign = TextAlign.Center,
        maxLines = 2,
        autoSize = TextAutoSize.StepBased(11.sp, 14.sp, 0.5.sp),
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * 专注页底部 Material 3 Expressive 主卡片（Journey Deck）
 *
 * - 使用 M3 Expressive 高圆角实色色调表面（32dp），彻底解决地图背景上裸浮文字对比度不稳的问题；
 * - 暂停时容器色调平滑切换至 surfaceContainerLow，通过色阶与波形平缓直观反馈状态；
 * - 进度条采用 M3 Expressive 标志性的动态波浪轨道（巡航时柔和波动，暂停/停靠/减弱动效时弹性拉直）。
 */
@Composable
fun FocusHud(
    state: FocusSessionUiState,
    showFullMetrics: Boolean = false,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    platformSignVisible: Boolean = false,
    controls: @Composable () -> Unit = {},
) {
    val reduceMotion = LocalReduceMotion.current
    val isApproaching = if (platformSignVisible) {
        state.approachingPlatform
    } else if (state.isJustGo) {
        state.isApproachingStation && !state.isPaused && !state.isDwelling
    } else {
        state.overallProgress > 0.9f && !state.isPaused && !state.isDwelling
    }

    val cardColor by animateColorAsState(
        targetValue = if (state.isPaused) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        animationSpec = tween(Motion.Base),
        label = "focus_deck_bg",
    )

    val timerAlpha by animateFloatAsState(
        targetValue = if (state.isPaused) 0.72f else 1f,
        animationSpec = if (reduceMotion) tween(Motion.Instant) else Motion.expressiveEffect,
        label = "timer_alpha",
    )

    val showSpeed = showFullMetrics && !state.isDwelling && !state.isPaused
    val seconds = if (state.isJustGo) state.elapsedSeconds else state.remainingSeconds
    val compactTimer: @Composable () -> Unit = {
        ExpressiveCountdownText(
            remainingSeconds = seconds,
            countingUp = state.isJustGo,
            reduceMotion = reduceMotion,
            color = MaterialTheme.colorScheme.onSurface,
            fontSizeSp = 32f,
            modifier = Modifier.graphicsLayer { alpha = timerAlpha },
        )
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RailSmoothShape(if (compact) 22.dp else 32.dp),
        color = cardColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = if (compact) 0.dp else 4.dp,
        tonalElevation = if (compact) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compact) 16.dp else 20.dp,
                    vertical = if (compact) 8.dp else 16.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 横屏将计时器放在站名之间，保留同一套发到时刻、进度和停靠状态。
            ContextLineRow(
                state = state,
                showSpeedChip = showSpeed,
                platformSignVisible = platformSignVisible,
                centerTimer = if (compact) compactTimer else null,
            )

            if (!compact) {
                Spacer(Modifier.height(8.dp))

                // 2. 主控与计时器共用一行，窄屏大字号下才分行。
                val countdown: @Composable (Modifier) -> Unit = { timerModifier ->
                    ExpressiveCountdownText(
                        remainingSeconds = seconds,
                        countingUp = state.isJustGo,
                        reduceMotion = reduceMotion,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = timerModifier.graphicsLayer { alpha = timerAlpha },
                    )
                }
                BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val minRowWidth = 176.dp + with(LocalDensity.current) { 72.sp.toDp() }
                    if (maxWidth < minRowWidth) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            countdown(Modifier)
                            controls()
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            countdown(Modifier.weight(1f))
                            controls()
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
            }

            // 3. Material 3 Expressive 动态波浪铁轨进度条（Just Go 按当前区间推进）
            ExpressiveWavyRailProgress(
                progress = if (state.isJustGo) state.legProgress else state.overallProgress,
                isAnimatingWave = !state.isPaused && !state.isDwelling && !reduceMotion,
                isApproaching = isApproaching,
                modifier = Modifier.fillMaxWidth(),
            )

            // 横屏车厢没有顶部状态和继续按钮，仅在这里保留暂停提示。
            val showPausedBadge = compact && state.isPaused
            val totalKm = state.path?.totalDistanceKm?.roundToInt() ?: 0
            val showSubRow = if (state.isJustGo) {
                state.canAlightAtStation || showFullMetrics || isApproaching
            } else {
                (showFullMetrics && totalKm > 0) || isApproaching
            }
            val showDwelling = platformSignVisible && state.isDwelling
            AnimatedVisibility(
                visible = showSubRow || (compact && showSpeed) || showPausedBadge || showDwelling,
                enter = fadeIn(tween(Motion.Fast)) + expandVertically(tween(Motion.Base)),
                exit = fadeOut(tween(Motion.Fast)) + shrinkVertically(tween(Motion.Base)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (compact) 2.dp else 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.isJustGo) {
                        val leftLabel = when {
                            showDwelling && state.canAlightAtStation -> stringResource(R.string.just_go_alight_action)
                            showDwelling -> stringResource(R.string.focus_dwelling_label)
                            state.canAlightAtStation -> stringResource(
                                R.string.just_go_dwelling_cta,
                                state.currentStation?.displayName ?: "",
                            )
                            showFullMetrics -> "${state.distanceTraveledKm.roundToInt()} ${stringResource(R.string.history_unit_km)}"
                            else -> ""
                        }
                        if (leftLabel.isNotEmpty()) {
                            Text(
                                text = leftLabel,
                                modifier = Modifier.railNumberMotion(leftLabel.takeIf { !showDwelling && !state.canAlightAtStation }),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = if (state.canAlightAtStation) FontWeight.Bold else FontWeight.Normal,
                                color = if (state.canAlightAtStation) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }

                        if (compact && showSpeed) SpeedChip(state.currentSpeed)
                        when {
                            showPausedBadge -> CompactPauseBadge()
                            isApproaching && state.nextStation != null -> {
                                Text(
                                    text = if (platformSignVisible) {
                                        stringResource(R.string.focus_approaching_label)
                                    } else {
                                        stringResource(R.string.focus_approaching, state.nextStation.displayName)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RailColors.SignalYellow,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            state.reachedStations.isNotEmpty() -> {
                                Text(
                                    text = stringResource(R.string.just_go_reached_count, state.reachedStations.size),
                                    modifier = Modifier.railNumberMotion(state.reachedStations.size),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            showFullMetrics && !platformSignVisible && state.nextStation != null -> {
                                Text(
                                    text = stringResource(R.string.just_go_next_station, state.nextStation.displayName),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        if (showFullMetrics && totalKm > 0) {
                            val doneKm = (totalKm * state.overallProgress.coerceIn(0f, 1f)).roundToInt()
                            Text(
                                text = stringResource(R.string.focus_km_done, doneKm, totalKm),
                                modifier = Modifier.railNumberMotion(doneKm),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }

                        if (compact && showSpeed) SpeedChip(state.currentSpeed)
                        when {
                            showPausedBadge -> CompactPauseBadge()
                            showDwelling -> {
                                Text(
                                    text = stringResource(R.string.focus_dwelling_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            isApproaching -> {
                                Text(
                                    text = if (platformSignVisible) {
                                        stringResource(R.string.focus_approaching_label)
                                    } else {
                                        stringResource(R.string.focus_approaching, state.endStation.displayName)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RailColors.SignalYellow,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            showFullMetrics -> {
                                val pct = (state.overallProgress.coerceIn(0f, 1f) * 100f).roundToInt()
                                Text(
                                    text = "$pct%",
                                    modifier = Modifier.railNumberMotion(pct),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpressiveCountdownText(
    remainingSeconds: Int,
    countingUp: Boolean,
    reduceMotion: Boolean,
    color: Color,
    fontSizeSp: Float = 66f,
    modifier: Modifier = Modifier,
) {
    val label = remember(remainingSeconds) { AnnotatedString(formatMmSs(remainingSeconds.coerceAtLeast(0))) }
    val baseStyle = remember(fontSizeSp) {
        TimerDisplay.copy(
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 4f).sp,
            letterSpacing = 0.sp,
        )
    }
    // 系统回退字体未必支持 tnum。按最宽数字和冒号的实际字宽分配空间，换秒时不重测。
    val measurer = rememberTextMeasurer(cacheSize = 11)
    val widths by remember(measurer, baseStyle) {
        derivedStateOf {
            fun width(char: Char) = measurer.measure(char.toString(), baseStyle, maxLines = 1).size.width
            (('0'..'9').maxOf { width(it) } + 1) to width(':')
        }
    }

    BoxWithConstraints(
        modifier = modifier.railNumberMotion(tapFeedback = true).clearAndSetSemantics { text = label },
    ) {
        val (digitPx, colonPx) = widths
        val density = LocalDensity.current
        val gapPx = with(density) { 2.dp.roundToPx() }
        val available = constraints.maxWidth - colonPx - 2 * gapPx
        val slotPx = (available / (label.length - 1)).coerceIn(1, digitPx)
        val slot = with(density) { slotPx.toDp() }
        val style = if (slotPx == digitPx) baseStyle else with(density) {
            val fitted = (baseStyle.fontSize.toPx() * slotPx / digitPx).toSp()
            baseStyle.copy(fontSize = fitted, lineHeight = (fitted.value + 4f).sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            label.text.forEachIndexed { index, char ->
                if (char == ':') {
                    Text(
                        text = ":",
                        style = style,
                        color = color.copy(alpha = 0.72f),
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                } else {
                    // 分钟跨过 100 时从右侧对齐，秒位不会借用相邻数字的动画状态。
                    key(label.length - index) {
                        AnimatedDigit(char, slot, style, color, countingUp, reduceMotion)
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedDigit(
    digit: Char,
    slot: Dp,
    style: TextStyle,
    color: Color,
    countingUp: Boolean,
    reduceMotion: Boolean,
) {
    val drawDigit: @Composable (Char) -> Unit = { value ->
        Text(
            text = value.toString(),
            modifier = Modifier.width(slot),
            style = style,
            color = color,
            textAlign = TextAlign.Center,
            softWrap = false,
        )
    }
    if (reduceMotion) {
        drawDigit(digit)
        return
    }
    val direction = if (countingUp) 1 else -1
    AnimatedContent(
        targetState = digit,
        modifier = Modifier.railNumberMotion(digit),
        transitionSpec = {
            val settle = spring<IntOffset>(dampingRatio = 0.72f, stiffness = 780f)
            val enter = slideInVertically(settle) { direction * it / 4 } + fadeIn(tween(Motion.Instant))
            val exit = slideOutVertically(settle) { -direction * it / 4 } + fadeOut(tween(Motion.Instant))
            (enter togetherWith exit).using(null)
        },
        label = "focus_digit",
    ) { drawDigit(it) }
}

@Composable
private fun ContextLineRow(
    state: FocusSessionUiState,
    showSpeedChip: Boolean,
    platformSignVisible: Boolean,
    centerTimer: (@Composable () -> Unit)? = null,
) {
    val unknownMark = stringResource(R.string.just_go_unknown_mark)
    val startTime = rememberClockLabel(
        baseEpochMs = state.sessionStartTimeMillis,
        fallbackOffsetSec = if (state.isJustGo) -state.elapsedSeconds else -(state.totalSeconds - state.remainingSeconds),
    )
    val endTime = if (state.isJustGo) {
        unknownMark
    } else {
        rememberClockLabel(
            baseEpochMs = if (state.sessionStartTimeMillis > 0L) {
                state.sessionStartTimeMillis + state.totalSeconds * 1000L
            } else {
                0L
            },
            fallbackOffsetSec = state.remainingSeconds,
        )
    }
    val startLabel = if (platformSignVisible) stringResource(R.string.history_departure) else state.startStation.displayName
    val endLabel = when {
        platformSignVisible -> stringResource(R.string.history_arrival)
        state.isJustGo -> unknownMark
        else -> state.endStation.displayName
    }
    val longestName = maxOf(startLabel.length, endLabel.length)

    if (centerTimer != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactStation(startLabel, startTime, Modifier.weight(1f), Alignment.Start)
            centerTimer()
            CompactStation(endLabel, endTime, Modifier.weight(1f), Alignment.End)
        }
        return
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StationAndTime(
            station = startLabel,
            time = startTime,
            longestName = longestName,
            isStart = true,
            modifier = Modifier.weight(1f),
        )

        if (showSpeedChip) {
            SpeedChip(state.currentSpeed)
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(16.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            )
        }

        StationAndTime(
            station = endLabel,
            time = endTime,
            longestName = longestName,
            isStart = false,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StationAndTime(
    station: String,
    time: String,
    longestName: Int,
    isStart: Boolean,
    modifier: Modifier,
) {
    val alignment = if (isStart) Alignment.Start else Alignment.End
    val nameStyle = MaterialTheme.typography.titleSmall
    val name: @Composable () -> Unit = {
        Text(
            text = station,
            style = nameStyle,
            fontWeight = FontWeight.Bold,
            textAlign = if (isStart) TextAlign.Start else TextAlign.End,
        )
    }
    val clock: @Composable () -> Unit = {
        Text(time, style = ContextLine, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    BoxWithConstraints(modifier) {
        // 两端按较长的站名同时换行，时刻始终完整显示。
        val inlineWidth = with(LocalDensity.current) {
            nameStyle.fontSize.toDp() * longestName + ContextLine.fontSize.toDp() * 2.8f + 6.dp
        }
        if (maxWidth < inlineWidth) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = alignment) {
                name()
                clock()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, alignment),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isStart) clock()
                name()
                if (!isStart) clock()
            }
        }
    }
}

@Composable
private fun CompactPauseBadge() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Text(
            text = stringResource(R.string.focus_paused_badge),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun CompactStation(name: String, time: String, modifier: Modifier, alignment: Alignment.Horizontal) {
    Column(modifier, horizontalAlignment = alignment) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            autoSize = TextAutoSize.StepBased(10.sp, 14.sp, 0.5.sp),
            textAlign = if (alignment == Alignment.End) TextAlign.End else TextAlign.Start,
        )
        Text(text = time, style = ContextLine, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SpeedChip(speed: Float) {
    val kmh = speed.roundToInt()
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.padding(horizontal = 8.dp),
    ) {
        Text(
            text = "$kmh ${stringResource(R.string.focus_speed_unit)}",
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp).railNumberMotion(kmh),
        )
    }
}

/**
 * Material 3 Expressive 动态波浪进度条（零逐帧分配版本）
 *
 * - 巡航中：已走段呈现柔和正弦波浪并沿前进方向流动（节流 ~30fps）；
 * - 暂停 / 停靠 / 减弱动效：波幅弹性归零为平滑直线；
 * - 遵循 M3 Expressive 规范：粗圆头轨道、活动段与剩余段之间保留清晰间隙、终点设小圆停靠点。
 */
@Composable
fun ExpressiveWavyRailProgress(
    progress: Float,
    isAnimatingWave: Boolean,
    isApproaching: Boolean,
    modifier: Modifier = Modifier,
) {
    val activeColor by animateColorAsState(
        targetValue = if (isApproaching) RailColors.SignalYellow else MaterialTheme.colorScheme.primary,
        animationSpec = tween(Motion.Base),
        label = "wavy_active_color",
    )
    val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)

    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "wavy_progress",
    )
    val animatedAmplitude by animateFloatAsState(
        targetValue = if (isAnimatingWave) 1f else 0f,
        animationSpec = Motion.expressiveSpatial,
        label = "wavy_amplitude",
    )

    var wavePhase by remember { mutableFloatStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(isAnimatingWave, lifecycleOwner) {
        if (!isAnimatingWave) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNanos = 0L
            var accumNanos = 0L
            while (true) {
                withFrameNanos { nowNanos ->
                    if (lastNanos != 0L) {
                        val dt = (nowNanos - lastNanos).coerceAtMost(100_000_000L)
                        accumNanos += dt
                        // 节流至 ~30fps，流畅且省电
                        if (accumNanos >= 33_000_000L) {
                            val sec = accumNanos / 1_000_000_000f
                            wavePhase = (wavePhase + sec * 3.4f) % (2f * PI.toFloat())
                            accumNanos = 0L
                        }
                    }
                    lastNanos = nowNanos
                }
            }
        }
    }

    val wavePath = remember { Path() }

    Canvas(
        modifier = modifier
            .height(16.dp)
            .semantics {
                contentDescription = "${(progress.coerceIn(0f, 1f) * 100).roundToInt()}%"
            }
    ) {
        val strokePx = 5.dp.toPx()
        val halfStroke = strokePx / 2f
        val centerY = size.height / 2f
        val startX = halfStroke
        val endX = (size.width - halfStroke).coerceAtLeast(startX)
        val usableWidth = (endX - startX).coerceAtLeast(0f)
        val headX = startX + usableWidth * animatedProgress
        val gapPx = 8.dp.toPx()

        // 1. 未走轨道（与已走段之间留出 M3 Expressive 断点间隙）
        val trackStartX = if (headX > startX + 1f) (headX + gapPx).coerceAtMost(endX) else startX
        if (trackStartX < endX) {
            drawLine(
                color = trackColor,
                start = Offset(trackStartX, centerY),
                end = Offset(endX, centerY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            // M3 Expressive 终点停靠圆点
            drawCircle(
                color = activeColor.copy(alpha = 0.55f),
                radius = 2.dp.toPx(),
                center = Offset(endX, centerY),
            )
        }

        // 2. 已走波浪轨道（复用的 Path，无逐帧分配）
        val activeLen = headX - startX
        if (activeLen > 0.5f) {
            val maxAmpPx = 3.2.dp.toPx() * animatedAmplitude
            if (maxAmpPx < 0.15f || activeLen < 8.dp.toPx()) {
                drawLine(
                    color = activeColor,
                    start = Offset(startX, centerY),
                    end = Offset(headX, centerY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
            } else {
                val wavelengthPx = 26.dp.toPx()
                val stepPx = 3.dp.toPx()
                wavePath.rewind()
                var x = startX
                var first = true
                while (x <= headX) {
                    // 两端渐隐包络，确保起止端平顺衔接圆头端点
                    val localFrac = ((x - startX) / activeLen).coerceIn(0f, 1f)
                    val edgeEnvelope = minOf(localFrac * 8f, (1f - localFrac) * 8f, 1f)
                    val angle = ((x - startX) / wavelengthPx) * (2f * PI.toFloat()) - wavePhase
                    val y = centerY + sin(angle) * maxAmpPx * edgeEnvelope
                    if (first) {
                        wavePath.moveTo(x, y)
                        first = false
                    } else {
                        wavePath.lineTo(x, y)
                    }
                    if (x == headX) break
                    x = (x + stepPx).coerceAtMost(headX)
                }
                drawPath(
                    path = wavePath,
                    color = activeColor,
                    style = Stroke(
                        width = strokePx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
    }
}

/**
 * 纯净模式底部 Material 3 Expressive 胶囊
 *
 * 只保留倒计时与波浪进度条，并提供一个低调的一键退出纯净模式按钮（同时保留双击退出），
 * 避免用户被困在无控件界面。
 */
@Composable
fun PureFocusHud(
    remainingSeconds: Int,
    progress: Float,
    isPaused: Boolean,
    onExitPureMode: () -> Unit,
    modifier: Modifier = Modifier,
    countingUp: Boolean = false,
) {
    val reduceMotion = LocalReduceMotion.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RailSmoothShape(36.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                // 两侧对称预留退出键的空间，三位分钟数与放大字体也不会盖住按钮。
                ExpressiveCountdownText(
                    remainingSeconds = remainingSeconds,
                    countingUp = countingUp,
                    reduceMotion = reduceMotion,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSizeSp = 58f,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 48.dp),
                )
                val exitSource = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onExitPureMode,
                    interactionSource = exitSource,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(48.dp)
                        .railPress(exitSource, CircleShape, pressedScale = 0.97f),
                ) {
                    Icon(
                        imageVector = Icons.Default.FullscreenExit,
                        contentDescription = stringResource(R.string.focus_pure_mode_exit_hint),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            ExpressiveWavyRailProgress(
                progress = progress,
                isAnimatingWave = !isPaused && !reduceMotion,
                isApproaching = progress > 0.9f && !isPaused,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

internal fun formatMmSs(seconds: Int): String {
    val m = (seconds / 60).coerceAtLeast(0)
    val s = (seconds % 60).coerceAtLeast(0)
    return "%02d:%02d".format(m, s)
}

@Composable
private fun rememberClockLabel(
    baseEpochMs: Long,
    fallbackOffsetSec: Int,
): String {
    val effectiveEpochMs = if (baseEpochMs > 0L) {
        baseEpochMs
    } else {
        // 仅在没有 sessionStartTimeMillis 的极少数恢复场景按分钟桶取整，避免每秒重组
        val minuteBucket = System.currentTimeMillis() / 60_000L
        remember(minuteBucket, fallbackOffsetSec / 60) {
            minuteBucket * 60_000L + fallbackOffsetSec * 1000L
        }
    }
    val epochMinute = effectiveEpochMs / 60_000L
    return remember(epochMinute) {
        Instant.ofEpochMilli(effectiveEpochMs)
            .atZone(ZoneId.systemDefault())
            .format(CLOCK_FORMATTER)
    }
}
