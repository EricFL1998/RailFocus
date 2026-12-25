package com.hsr.railfocus.ui.focus

import androidx.compose.animation.core.animate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.Motion
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 左右绕行和俯仰独立。下滑展开，上滑回到平行侧视后停止。 */
internal data class CarriageOrbit(val tilt: Offset = Offset.Zero) {
    // 约在面板高度的 7.5% 内松手时吸附，车厢的横向浏览位置不变。
    val nearSideView: Boolean get() = tilt.y <= 0.22f
    val lift: Float
        get() {
            // 侧视附近缓起，俯视端仍有斜率，拖到尽头后反向也能立即看到变化。
            val t = ((tilt.y - 0.09f) / 0.91f).coerceIn(0f, 1f)
            return t * t * (2.5f - 1.5f * t)
        }

    fun drag(delta: Offset): CarriageOrbit {
        if (delta.y == 0f) return this
        val x = (tilt.x + delta.x).coerceIn(-1f, 1f)
        val y = (tilt.y + delta.y).coerceIn(0f, 1f)
        return CarriageOrbit(Offset(x, y))
    }
}

/** 横滑只浏览车厢。按短段判断是否转向，避免手指抖动，也允许中途改为斜拖。 */
private class CarriageDragFilter(private val touchSlop: Float) {
    private var panning = false
    private var pending = Offset.Zero

    fun cameraDelta(delta: Offset): Offset {
        if (!panning && abs(delta.y) > abs(delta.x) * 0.35f) return delta

        panning = true
        pending += delta
        if (pending.getDistance() < touchSlop) return Offset.Zero
        val segment = pending
        pending = Offset.Zero
        if (abs(segment.y) <= abs(segment.x) * 0.45f) return Offset.Zero

        panning = false
        return segment
    }
}

@Composable
internal fun CarriageViewport(
    cabin: CarriageLayout,
    palette: CarriagePalette,
    reduceMotion: Boolean,
    leftward: Boolean,
    modifier: Modifier,
    onInspecting: (Boolean) -> Unit,
    ownColumn: Int,
    counter: @Composable () -> Unit,
    content: @Composable BoxWithConstraintsScope.(orbit: () -> CarriageOrbit, travel: () -> Float, viewWidth: Float) -> Unit,
) {
    val scroll = rememberScrollState()
    var orbit by remember(leftward) { mutableStateOf(CarriageOrbit()) }
    val direction = if (leftward) -1f else 1f
    val gesture = Modifier.pointerInput(scroll, leftward, reduceMotion) {
        coroutineScope {
            var snapping: Job? = null
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                snapping?.cancel()
                onInspecting(true)
                var last = down.position
                var dragging = false
                val filter = CarriageDragFilter(viewConfiguration.touchSlop)
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pointer = event.changes.firstOrNull { it.id == down.id && it.pressed } ?: break
                        val delta = pointer.position - last
                        if (!dragging && delta.getDistance() < viewConfiguration.touchSlop) continue
                        dragging = true
                        last = pointer.position
                        pointer.consume()
                        scroll.dispatchRawDelta(-delta.x * direction * (1f - 0.55f * orbit.lift))
                        val turn = filter.cameraDelta(delta)
                        if (turn == Offset.Zero) continue
                        orbit = orbit.drag(
                            Offset(turn.x * direction / (size.width * 0.36f), turn.y / (size.height * 0.34f)),
                        )
                    }
                } finally {
                    onInspecting(false)
                }
                val released = orbit
                if (released.nearSideView && released.tilt != Offset.Zero) {
                    if (reduceMotion) {
                        orbit = CarriageOrbit()
                    } else {
                        snapping = launch {
                            animate(1f, 0f, animationSpec = Motion.settle) { fraction, _ ->
                                val weight = fraction.coerceIn(0f, 1f)
                                orbit = CarriageOrbit(released.tilt * weight)
                            }
                        }
                    }
                }
            }
        }
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        val columns = ((maxWidth.value - SEATS_START) / SEAT_PITCH).roundToInt().coerceIn(4, cabin.columnCount)
        val viewWidth = if (columns == cabin.columnCount) cabin.width else SEATS_START + columns * SEAT_PITCH
        val unit = minOf(maxWidth / viewWidth, 1.2.dp)
        val currentOrbit = { orbit }
        val scope = rememberCoroutineScope()
        val unitPx = with(LocalDensity.current) { unit.toPx() }
        val ownX = seatCenter(ownColumn)
        val target = if (ownColumn < columns) 0 else ((ownX - viewWidth / 2f) * unitPx).roundToInt()
        LaunchedEffect(ownColumn, leftward, unitPx) { scroll.scrollTo(target) }
        val away by remember(ownX, unitPx, viewWidth) {
            derivedStateOf { ownX - scroll.value / unitPx !in 32f..(viewWidth - 32f) }
        }
        Surface(
            modifier = Modifier.size(unit * viewWidth, unit * CABIN_HEIGHT),
            shape = RoundedCornerShape(28.dp),
            color = palette.floor,
            shadowElevation = 3.dp,
        ) {
            // 只翻转车厢场景，手势和无障碍滚动在屏幕坐标下处理。
            Box {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .then(gesture)
                        .horizontalScroll(scroll, reverseScrolling = leftward, overscrollEffect = null),
                ) {
                    BoxWithConstraints(
                        Modifier.size(unit * cabin.width, unit * CABIN_HEIGHT).graphicsLayer { scaleX = direction },
                    ) {
                        val travel = {
                            scroll.value * cabin.width / constraints.maxWidth.coerceAtLeast(1)
                        }
                        content(currentOrbit, travel, viewWidth)
                    }
                }
                // 俯视时取景两角会进入座位，把人数移至中央留白，保持正向阅读。
                Box(
                    Modifier.align(Alignment.TopEnd).graphicsLayer {
                        translationX = -(unit.toPx() * viewWidth - size.width) * 0.5f * orbit.lift
                    },
                ) {
                    counter()
                }
                if (away) {
                    IconButton(
                        modifier = Modifier.align(if (leftward) Alignment.BottomEnd else Alignment.BottomStart),
                        onClick = {
                            scope.launch {
                                if (reduceMotion) scroll.scrollTo(target) else scroll.animateScrollTo(target)
                            }
                        },
                    ) {
                        Icon(Icons.Default.MyLocation, stringResource(R.string.companion_return_seat), tint = palette.accent)
                    }
                }
                if (viewWidth < cabin.width) {
                    Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.22f).height(6.dp)) {
                        val fraction = scroll.value.toFloat() / scroll.maxValue.coerceAtLeast(1)
                        val thumb = size.width * viewWidth / cabin.width
                        val radius = CornerRadius(1.dp.toPx())
                        drawRoundRect(palette.edge.copy(alpha = 0.28f), size = Size(size.width, radius.x * 2), cornerRadius = radius)
                        drawRoundRect(
                            palette.edge, Offset((size.width - thumb) * (if (leftward) 1f - fraction else fraction), 0f),
                            Size(thumb, radius.x * 2), radius,
                        )
                    }
                }
            }
        }
    }
}
