package com.hsr.railfocus.ui.focus

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railPress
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

/** 菜单锚定在状态胶囊末端，展开时不改变站序条和地图的布局。 */
@Composable
internal fun FocusOptionsMenu(
    ambientEnabled: Boolean,
    onToggleAmbient: () -> Unit,
    onEnterPureMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val menuSource = remember { MutableInteractionSource() }
    Box(modifier) {
        IconButton(
            onClick = { expanded = true },
            interactionSource = menuSource,
            modifier = Modifier
                .width(48.dp)
                .fillMaxHeight()
                .railPress(menuSource, CircleShape, pressedScale = 0.97f),
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = stringResource(R.string.focus_options),
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offset = DpOffset(0.dp, 6.dp),
            shape = RailSmoothShape(24.dp),
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.focus_ambient_playing)) },
                modifier = Modifier.semantics {
                    role = Role.Switch
                    toggleableState = ToggleableState(ambientEnabled)
                },
                leadingIcon = {
                    Icon(
                        if (ambientEnabled) Icons.Default.Headphones else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = null,
                    )
                },
                trailingIcon = { Switch(checked = ambientEnabled, onCheckedChange = null) },
                onClick = {
                    expanded = false
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleAmbient()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.focus_pure_mode)) },
                leadingIcon = { Icon(Icons.Default.Fullscreen, contentDescription = null) },
                onClick = {
                    expanded = false
                    onEnterPureMode()
                },
            )
        }
    }
}

/** 计时器旁的成组主控。停靠站正常下车和途中取消使用独立手势，切换时自动取消旧按压。 */
@Composable
internal fun FocusJourneyControls(
    isPaused: Boolean,
    canAlightNow: Boolean,
    onPauseToggle: () -> Unit,
    onRequestStop: () -> Unit,
    onAlight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val pauseSource = remember { MutableInteractionSource() }
    val pausePressed by pauseSource.collectIsPressedAsState()
    val pauseShape = focusActionShape(pausePressed, atStart = true)
    val pauseColor by animateColorAsState(
        if (isPaused) colors.primary else colors.primaryContainer,
        label = "pause_color",
    )
    val pauseContent by animateColorAsState(
        if (isPaused) colors.onPrimary else colors.onPrimaryContainer,
        label = "pause_content",
    )
    Row(
        modifier = modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPauseToggle()
            },
            interactionSource = pauseSource,
            shape = pauseShape,
            color = pauseColor,
            contentColor = pauseContent,
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(min = 60.dp)
                .railPress(pauseSource, pauseShape, pressedScale = 0.97f),
        ) {
            FocusActionLabel(
                icon = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                label = stringResource(if (isPaused) R.string.focus_resume else R.string.focus_pause),
            )
        }

        if (canAlightNow) {
            val alightSource = remember { MutableInteractionSource() }
            val alightPressed by alightSource.collectIsPressedAsState()
            val alightShape = focusActionShape(alightPressed, atStart = false)
            Surface(
                onClick = onAlight,
                interactionSource = alightSource,
                shape = alightShape,
                color = colors.primary,
                contentColor = colors.onPrimary,
                modifier = Modifier.fillMaxHeight().railPress(alightSource, alightShape, pressedScale = 0.97f),
            ) {
                FocusActionLabel(
                    icon = Icons.AutoMirrored.Filled.ExitToApp,
                    label = stringResource(R.string.just_go_alight_action),
                )
            }
        } else {
            HoldToStopButton(onRequestStop)
        }
    }
}

/** 按下时内侧变圆、外侧轻收，松手时回到原有的成组轮廓。 */
@Composable
private fun focusActionShape(pressed: Boolean, atStart: Boolean): RoundedCornerShape {
    val reduceMotion = LocalReduceMotion.current
    val squeeze by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 1f else 0f,
        animationSpec = when {
            reduceMotion -> snap()
            pressed -> Motion.expressiveEffect
            else -> Motion.press
        },
        label = "focus_action_corners",
    )
    val outer = 26.dp - 4.dp * squeeze
    val inner = 10.dp + 6.dp * squeeze
    return if (atStart) {
        RoundedCornerShape(outer, inner, inner, outer)
    } else {
        RoundedCornerShape(inner, outer, outer, inner)
    }
}

@Composable
private fun HoldToStopButton(onRequestStop: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = focusActionShape(pressed, atStart = false)
    val haptic = LocalHapticFeedback.current
    val timeout = LocalViewConfiguration.current.longPressTimeoutMillis.toInt()
    // 手势识别交给系统，动画只做反馈，提前松手、移出按钮或中断都不会请求结束。
    val hold by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (pressed) tween(timeout, easing = LinearEasing) else Motion.expressiveEffect,
        label = "stop_hold",
    )
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = shape,
        color = Color.Transparent,
        contentColor = if (pressed) colors.onErrorContainer else colors.onSurfaceVariant,
        modifier = Modifier
            .fillMaxHeight()
            .combinedClickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.focus_stop),
                onLongClick = onRequestStop,
                onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
            )
            .railPress(source, shape, pressedScale = 0.97f)
            .clip(shape)
            .drawBehind {
                drawRect(colors.surfaceContainerHigh)
                drawRect(
                    color = colors.errorContainer,
                    size = Size(size.width * hold.coerceIn(0f, 1f), size.height),
                )
            },
    ) {
        FocusActionLabel(Icons.Default.Stop, stringResource(R.string.focus_hold_to_stop))
    }
}

@Composable
private fun FocusActionLabel(icon: ImageVector, label: String) {
    Column(
        modifier = Modifier.heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}
