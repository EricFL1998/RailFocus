package com.hsr.railfocus.ui.focus

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.pressScale
import kotlinx.coroutines.delay

/**
 * 全屏手势与 30 秒静默柔和监听层。
 *
 * - 使用 rememberUpdatedState 避免 pointerInput(Unit) 捕获旧闭包，修复双击进入纯净模式后无法退出的问题；
 * - 仅在 PointerEventType.Press 时重置静默计时器，避免拖动/悬停事件频繁触发重组。
 */
@Composable
fun FocusInteractionObserver(
    isPureMode: Boolean,
    onDoubleTap: () -> Unit,
    onChromeAlphaChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentIsPureMode by rememberUpdatedState(isPureMode)

    var interactionTick by remember { mutableIntStateOf(0) }
    var chromeActive by remember { mutableStateOf(true) }

    LaunchedEffect(interactionTick, isPureMode) {
        chromeActive = true
        if (!isPureMode) {
            delay(30_000L)
            if (!currentIsPureMode) {
                chromeActive = false
            }
        }
    }

    val chromeAlpha by animateFloatAsState(
        targetValue = if (chromeActive) 1f else 0.58f,
        animationSpec = if (reduceMotion) tween(Motion.Instant) else Motion.expressiveEffect,
        label = "focus_chrome_alpha",
    )

    LaunchedEffect(chromeAlpha) {
        onChromeAlphaChanged(chromeAlpha)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press) {
                            interactionTick++
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { currentOnDoubleTap() })
            }
    )
}

/**
 * 专注页底部 Material 3 Expressive 悬浮工具栏（Floating Toolbar）
 *
 * 位于拇指热区，采用 M3 Expressive 的实色色调容器 + 形态变形按钮（Shape Morphing）：
 * - 左侧：白噪音切换（圆形 ↔ 14dp 圆角矩形变形 + secondaryContainer 实色反馈）；
 * - 中央：主控 暂停 / 继续（巡航时胶囊 primaryContainer ↔ 暂停时圆角方块 primary 强提示）；
 * - 右侧：纯净模式一键切换 + 平静色调的结束旅程按钮（无持续刺眼红色）。
 */
@Composable
fun FocusExpressiveToolbar(
    isPaused: Boolean,
    ambientEnabled: Boolean,
    canAlightNow: Boolean = false,
    onPauseToggle: () -> Unit,
    onToggleAmbient: () -> Unit,
    onEnterPureMode: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 1. 车厢白噪音形态变形切换按钮（48dp 完整触控区 + Ripple）
            val ambientCorner by animateDpAsState(
                targetValue = if (ambientEnabled) 14.dp else 24.dp,
                animationSpec = if (reduceMotion) tween(Motion.Instant) else Motion.expressiveSpatial.let {
                    androidx.compose.animation.core.spring(dampingRatio = 0.68f, stiffness = 500f)
                },
                label = "ambient_corner",
            )
            val ambientBg by animateColorAsState(
                targetValue = if (ambientEnabled) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                animationSpec = tween(Motion.Fast),
                label = "ambient_bg",
            )
            val ambientFg by animateColorAsState(
                targetValue = if (ambientEnabled) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(Motion.Fast),
                label = "ambient_fg",
            )
            val ambientInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleAmbient()
                },
                interactionSource = ambientInteraction,
                shape = RoundedCornerShape(ambientCorner),
                color = ambientBg,
                contentColor = ambientFg,
                modifier = Modifier
                    .size(48.dp)
                    .pressScale(ambientInteraction),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = if (ambientEnabled) Icons.Default.Headphones else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = stringResource(
                            if (ambientEnabled) R.string.focus_ambient_playing else R.string.focus_ambient_muted
                        ),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // 2. 主控按钮：暂停 / 继续（M3 Expressive 胶囊 ↔ 圆角方块变形）
            val primaryCorner by animateDpAsState(
                targetValue = if (isPaused) 16.dp else 26.dp,
                animationSpec = if (reduceMotion) tween(Motion.Instant) else {
                    androidx.compose.animation.core.spring(dampingRatio = 0.65f, stiffness = 460f)
                },
                label = "primary_corner",
            )
            val primaryBg by animateColorAsState(
                targetValue = if (isPaused) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                animationSpec = tween(Motion.Base),
                label = "primary_bg",
            )
            val primaryFg by animateColorAsState(
                targetValue = if (isPaused) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
                animationSpec = tween(Motion.Base),
                label = "primary_fg",
            )
            val pauseInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPauseToggle()
                },
                interactionSource = pauseInteraction,
                shape = RoundedCornerShape(primaryCorner),
                color = primaryBg,
                contentColor = primaryFg,
                modifier = Modifier
                    .height(50.dp)
                    .pressScale(pauseInteraction),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(if (isPaused) R.string.focus_resume else R.string.focus_pause),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            // 3. 纯净模式一键切换
            val pureInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onEnterPureMode()
                },
                interactionSource = pureInteraction,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(48.dp)
                    .pressScale(pureInteraction),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.Default.Fullscreen,
                        contentDescription = stringResource(R.string.focus_density_pure),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // 4. 结束旅程 / 到站直接下车完成（Just Go 停靠车站时变形为主色下车按钮，轻触无提示直接完成）
            val stopCorner by animateDpAsState(
                targetValue = if (canAlightNow) 14.dp else 24.dp,
                animationSpec = if (reduceMotion) tween(Motion.Instant) else {
                    androidx.compose.animation.core.spring(dampingRatio = 0.68f, stiffness = 500f)
                },
                label = "stop_corner",
            )
            val stopBg by animateColorAsState(
                targetValue = if (canAlightNow) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                animationSpec = tween(Motion.Base),
                label = "stop_bg",
            )
            val stopFg by animateColorAsState(
                targetValue = if (canAlightNow) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(Motion.Base),
                label = "stop_fg",
            )
            val stopInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = {
                    haptic.performHapticFeedback(
                        if (canAlightNow) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress
                    )
                    onStop()
                },
                interactionSource = stopInteraction,
                shape = RoundedCornerShape(stopCorner),
                color = stopBg,
                contentColor = stopFg,
                modifier = Modifier
                    .size(48.dp)
                    .pressScale(stopInteraction),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = if (canAlightNow) Icons.AutoMirrored.Filled.ExitToApp else Icons.Default.Stop,
                        contentDescription = stringResource(
                            if (canAlightNow) R.string.just_go_alight_action else R.string.focus_stop
                        ),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
