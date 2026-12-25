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

// 侧视附近先缓慢抬起镜头，横滑时的小幅上下偏移不会带离侧视。
private fun orbitLift(distance: Float): Float {
    val t = ((distance - 0.07f) / 0.68f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 累积每次移动的增量，在边界反向一像素也能立刻转回来。 */
internal data class CarriageOrbit(val tilt: Offset = Offset.Zero, val lift: Float = 0f) {
    // 对应面板宽度约 6%、高度约 7% 的拖动范围。只吸附方向，保留横向浏览位置。
    val nearSideView: Boolean get() = lift <= orbitLift(0.17f)

    fun drag(delta: Offset): CarriageOrbit {
        val next = Offset(
            (tilt.x + delta.x).coerceIn(-1f, 1f),
            (tilt.y + delta.y).coerceIn(-1f, 1f),
        )
        // 横向绕行可以保持俯视。只有向中心拖回时，才按距中心的距离逐步降低视角。
        val raised = maxOf(lift, orbitLift(abs(next.y)))
        return CarriageOrbit(next, minOf(raised, orbitLift(next.getDistance())))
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
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pointer = event.changes.firstOrNull { it.id == down.id && it.pressed } ?: break
                        val delta = pointer.position - last
                        if (!dragging && delta.getDistance() < viewConfiguration.touchSlop) continue
                        dragging = true
                        last = pointer.position
                        // 同一条轨迹可以从横滑转为俯视再画弧线，不交给单轴滚动识别器锁方向。
                        pointer.consume()
                        val along = delta.x * direction
                        scroll.dispatchRawDelta(-along * (1f - 0.55f * orbit.lift))
                        orbit = orbit.drag(Offset(along / (size.width * 0.36f), delta.y / (size.height * 0.41f)))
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
                                orbit = CarriageOrbit(released.tilt * weight, released.lift * weight)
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
