package com.hsr.railfocus.ui.focus

import androidx.compose.animation.core.animate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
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
    modifier: Modifier,
    onInspecting: (Boolean) -> Unit,
    ownColumn: Int,
    counter: @Composable () -> Unit,
    landscape: Boolean = false,
    journeyPanel: (@Composable () -> Unit)? = null,
    mapPanel: (@Composable () -> Unit)? = null,
    rotateButton: @Composable () -> Unit = {},
    content: @Composable BoxWithConstraintsScope.(
        orbit: () -> CarriageOrbit,
        travel: () -> Float,
        viewWidth: Float,
        scene: CarriageLayout,
    ) -> Unit,
) {
    val scroll = rememberScrollState()
    val leftward = cabin.leftward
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
                        scroll.dispatchRawDelta(delta.x * direction * (1f - 0.55f * orbit.lift))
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
    CarriageFrame(modifier, palette, journeyPanel, mapPanel, counter, rotateButton) {
        // 普通座多显示一排，窄屏保留四排，给气泡和座号留出空间。
        val business = cabin.coach == HsrCoachClass.BUSINESS
        val minColumns = when {
            business -> 3
            maxWidth < 340.dp -> 4
            else -> 5
        }
        val columns = ((maxWidth.value - SEATS_START) / cabin.pitch).roundToInt()
            .coerceAtLeast(minColumns).coerceAtMost(cabin.columnCount)
        // 从前门开始取景时，将车头的行李区也算进去，保证最后一排完整可见。
        val naturalWidth = if (business && columns == cabin.columnCount) {
            cabin.width
        } else {
            cabin.width - cabin.rowXFromHead(columns - 1) + cabin.pitch / 2f
        }
        // 取景范围由屏幕比例决定。横屏时两端各留一段门厅可以滑入，不让短车厢恰好卡在一屏。
        if (constraints.maxHeight == 0) return@CarriageFrame
        // 横屏按可用高度等比投影，较窄的屏幕可横向浏览，同样铺满地板。
        val viewWidth = if (landscape) maxWidth / maxHeight * CABIN_HEIGHT else naturalWidth
        val panInset = if (landscape) SEATS_START else 0f
        val scene = remember(cabin, landscape, viewWidth) {
            if (landscape) cabin.forLandscape(viewWidth) else cabin
        }
        val unit = if (landscape) maxWidth / viewWidth else minOf(maxWidth / viewWidth, 1.2.dp)
        val currentOrbit = { orbit }
        val unitPx = with(LocalDensity.current) { unit.toPx() }
        // 滚动距离从车头量起。车尾加排或减排时，正在看的座位不会被推走。
        LaunchedEffect(ownColumn, leftward, landscape, viewWidth, unitPx) {
            val fromHead = scene.width - scene.rowXFromHead(ownColumn)
            val start = if (scene.width == viewWidth + 2f * panInset ||
                fromHead + scene.pitch / 2f <= viewWidth + panInset
            ) panInset else fromHead - viewWidth / 2f
            scroll.scrollTo((start * unitPx).roundToInt())
        }
        Surface(
            modifier = Modifier.size(unit * viewWidth, unit * CABIN_HEIGHT),
            shape = if (landscape) RectangleShape else RoundedCornerShape(28.dp),
            color = palette.floor,
            shadowElevation = if (landscape) 0.dp else 3.dp,
        ) {
            // 只翻转车厢场景，手势和无障碍滚动在屏幕坐标下处理。
            Box {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .then(gesture)
                        .horizontalScroll(scroll, reverseScrolling = !leftward, overscrollEffect = null),
                ) {
                    BoxWithConstraints(
                        Modifier.size(unit * scene.width, unit * CABIN_HEIGHT).graphicsLayer { scaleX = direction },
                    ) {
                        val travel = {
                            val fromHead = scroll.value * scene.width / constraints.maxWidth.coerceAtLeast(1)
                            (scene.width - viewWidth - fromHead).coerceAtLeast(0f)
                        }
                        content(currentOrbit, travel, viewWidth, scene)
                    }
                }
                if (journeyPanel == null) {
                    // 内嵌车厢的控件叠在画布里，俯视时人数滑向中央留白。
                    val buttonSize = 48.dp
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .height(buttonSize)
                            .graphicsLayer {
                                val center = (unit.toPx() * viewWidth - size.width) * 0.5f
                                val inset = (buttonSize + 4.dp).toPx()
                                translationX = -inset - (center - inset).coerceAtLeast(0f) * orbit.lift
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        counter()
                    }
                    Box(Modifier.align(Alignment.TopEnd).size(buttonSize), contentAlignment = Alignment.Center) {
                        rotateButton()
                    }
                }
                if (viewWidth < scene.width) {
                    Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.22f).height(6.dp)) {
                        val fraction = scroll.value.toFloat() / scroll.maxValue.coerceAtLeast(1)
                        val thumb = size.width * viewWidth / scene.width
                        val radius = CornerRadius(1.dp.toPx())
                        drawRoundRect(palette.edge.copy(alpha = 0.28f), size = Size(size.width, radius.x * 2), cornerRadius = radius)
                        drawRoundRect(
                            palette.edge, Offset((size.width - thumb) * (if (leftward) fraction else 1f - fraction), 0f),
                            Size(thumb, radius.x * 2), radius,
                        )
                    }
                }
            }
        }
    }
}

/** 横屏先为行程卡和右侧控件留出实际高度，拖动或镜像车厢都不改变这一行。 */
@Composable
private fun CarriageFrame(
    modifier: Modifier,
    palette: CarriagePalette,
    journeyPanel: (@Composable () -> Unit)?,
    mapPanel: (@Composable () -> Unit)?,
    counter: @Composable () -> Unit,
    rotateButton: @Composable () -> Unit,
    scene: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    if (journeyPanel == null) {
        BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter, content = scene)
        return
    }
    // 仅顶部控件避让屏幕开孔，车厢本身一直画到左右屏幕边缘。
    val cutout = WindowInsets.displayCutout.asPaddingValues()
    val direction = LocalLayoutDirection.current
    // 只有在竖屏窗口内旋转车厢时，物理屏幕的上下沿才会落到行程卡两侧。
    val side = if (LocalCarriageRotatedInPlace.current) {
        maxOf(cutout.calculateTopPadding(), cutout.calculateBottomPadding())
    } else {
        maxOf(cutout.calculateLeftPadding(direction), cutout.calculateRightPadding(direction))
    }
    BoxWithConstraints(modifier.fillMaxSize().background(palette.wall)) {
        val density = LocalDensity.current
        val top = minOf(maxHeight * 0.119f, maxWidth * 0.052f, 54.dp)
        val sideMargin = maxOf(side + 8.dp, maxWidth * 0.054f)
        val gap = minOf(maxWidth * 0.022f, 24.dp)
        var faceHeight by remember { mutableStateOf(70.dp) }
        // 车顶上方延伸到控件背后。给实际文字留高度，避免停靠提示压住车窗。
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(top = faceHeight + 5.dp).background(palette.floor),
            contentAlignment = Alignment.TopCenter, content = scene,
        )
        CabinCeiling(palette, top, Modifier.fillMaxWidth().height(top + faceHeight + 4.dp))
        val showMap = mapPanel != null && maxWidth - sideMargin * 2 >= 442.dp
        val endGap = if (showMap && maxWidth > 735.dp) gap * 3f else gap
        Row(
            Modifier.fillMaxWidth().offset(y = top).padding(horizontal = sideMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(if (showMap) 1.22f else 1f)) {
                CabinDisplay(
                    palette,
                    Modifier.widthIn(max = 460.dp).onSizeChanged {
                        faceHeight = with(density) { it.height.toDp() }
                    },
                ) { journeyPanel() }
            }
            if (mapPanel != null && showMap) {
                Spacer(Modifier.width(gap))
                Box(Modifier.weight(1f)) {
                    CabinDisplay(palette, Modifier.widthIn(max = 380.dp).height(faceHeight)) { mapPanel() }
                }
            }
            Spacer(Modifier.width(endGap))
            counter()
            rotateButton()
        }
    }
}
