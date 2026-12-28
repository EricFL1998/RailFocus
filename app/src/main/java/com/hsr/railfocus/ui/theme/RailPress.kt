package com.hsr.railfocus.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter

/** 快点可能在同一帧内按下并松开。保留这次释放的速度，不用延迟点击或强制保持按下。 */
@Composable
internal fun rememberRailPressure(
    source: InteractionSource,
    onRest: () -> Unit = {},
): State<Float> {
    if (LocalReduceMotion.current) return remember { mutableFloatStateOf(0f) }
    val pressure = remember(source) { Animatable(0f) }
    LaunchedEffect(source) {
        val held = mutableSetOf<PressInteraction.Press>()
        // 同一控件可能同时收到多个按压。只在首个按下和最后一个离开时改变动效。
        source.interactions.filter { event ->
            when (event) {
                is PressInteraction.Press -> held.add(event) && held.size == 1
                is PressInteraction.Release -> held.remove(event.press) && held.isEmpty()
                is PressInteraction.Cancel -> held.remove(event.press) && held.isEmpty()
                else -> false
            }
        }.collectLatest { event ->
            when (event) {
                is PressInteraction.Press -> pressure.animateTo(1f, Motion.expressiveEffect)
                is PressInteraction.Release -> {
                    pressure.rebound()
                    onRest()
                }
                is PressInteraction.Cancel -> {
                    pressure.animateTo(0f, Motion.expressiveEffect)
                    onRest()
                }
            }
        }
    }
    return pressure.asState()
}

@Composable
internal fun railPressShape(source: InteractionSource, radius: Dp): RailSmoothShape {
    val pressed by source.collectIsPressedAsState()
    val reduced = LocalReduceMotion.current
    val corner by animateDpAsState(
        targetValue = if (pressed && !reduced) radius * 0.7f else radius,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.62f, stiffness = 590f),
        label = "rail_press_radius",
    )
    return RailSmoothShape(corner)
}

@Composable
internal fun Modifier.railAction(onClick: () -> Unit, radius: Dp = 20.dp): Modifier {
    val source = remember { MutableInteractionSource() }
    val shape = railPressShape(source, radius)
    return railPress(source, shape)
        .clip(shape)
        .clickable(interactionSource = source, role = Role.Button, onClick = onClick)
}

@Composable
internal fun Modifier.railToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    radius: Dp = 20.dp,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val shape = railPressShape(source, radius)
    return railPress(source, shape)
        .clip(shape)
        .toggleable(
            value = checked,
            interactionSource = source,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        )
}

/**
 * Observe the finger without claiming the gesture. The Material component owns the
 * press lifetime, including scroll cancellation, keyboard activation and disabled state.
 */
fun Modifier.railPress(
    source: MutableInteractionSource,
    shape: Shape,
    pressedScale: Float = 0.985f,
): Modifier = composed {
    if (LocalReduceMotion.current) return@composed Modifier

    var point by remember(source) { mutableStateOf(Offset.Unspecified) }
    var travel by remember(source) { mutableStateOf(Offset.Zero) }
    val progress by rememberRailPressure(source) {
        point = Offset.Unspecified
        travel = Offset.Zero
    }

    // Keep input outside the moving layer. Movement cannot change hit testing or
    // feed the translated coordinates back into the next frame.
    Modifier
        .pointerInput(source) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                point = down.position
                travel = Offset.Zero
                do {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes
                        .firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || change.isConsumed) break
                    point = change.position
                    travel = point - down.position
                } while (true)
            }
        }
        .graphicsLayer {
            val amount = progress
            val compression = (1f - pressedScale) * amount
            val limit = 2.dp.toPx()
            val dx = (travel.x * 0.10f).coerceIn(-limit, limit)
            val dy = (travel.y * 0.10f).coerceIn(-limit, limit)
            translationX = dx * amount
            translationY = dy * amount
            scaleX = 1f - compression * 0.8f + abs(translationX) / size.width.coerceAtLeast(1f)
            scaleY = 1f - compression * 1.2f + abs(translationY) / size.height.coerceAtLeast(1f)
        }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val center = if (point == Offset.Unspecified) Offset(size.width / 2f, size.height / 2f) else point
            val glow = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.13f), Color.Transparent),
                center = center,
                radius = (size.minDimension * 1.5f).coerceIn(40.dp.toPx(), 112.dp.toPx()),
            )
            onDrawWithContent {
                drawContent()
                val alpha = progress.coerceIn(0f, 1f)
                if (alpha > 0f) drawOutline(outline, glow, alpha)
            }
        }
}
