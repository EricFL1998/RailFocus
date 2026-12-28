package com.hsr.railfocus.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.hsr.railfocus.ui.theme.RailSmoothShape
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/** 遮罩随容器展开，避免系统再叠加一层暗色或窗口动画。 */
@Composable
internal fun RailMotionWindow() {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    DisposableEffect(window, light) {
        window.setDimAmount(0f)
        window.setWindowAnimations(0)
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
        onDispose {}
    }
}

/** 入口坐标和颜色只在当前窗口内有效。 */
internal data class RailSheetAnchor(val bounds: Rect, val radius: Dp, val color: Color)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Modifier.railSheetTransform(
    anchor: RailSheetAnchor,
    sheet: SheetState,
    closing: Boolean,
    onDismiss: () -> Unit,
    surface: Color,
    radius: Dp,
): Modifier {
    var viewportHeight by remember { mutableIntStateOf(0) }
    var panel by remember { mutableStateOf(IntSize.Zero) }
    // 只在入口和第一个停靠点之间形变。半屏以上完全跟随原生抽屉，拖动不滞后。
    val height = if (sheet.hasPartiallyExpandedState) viewportHeight / 2 else panel.height
    val fraction = if (!closing && height > 0 && sheet.hasExpandedState) {
        ((viewportHeight - sheet.requireOffset()) / height).coerceIn(0f, 1f)
    } else 0f
    val progress = animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 490f, visibilityThreshold = 0.001f),
        label = "rail_sheet_expansion",
    )
    LaunchedEffect(closing) {
        if (closing) {
            snapshotFlow { progress.value }.first { it <= 0.001f }
            onDismiss()
        }
    }
    return fillMaxSize()
        .onSizeChanged { viewportHeight = it.height }
        .railContainerTransform(
            origin = anchor.bounds,
            radius = anchor.radius,
            from = anchor.color,
            to = surface,
            progress = { progress.value },
            sheetSize = IntSize(panel.width, height),
            sheetRadius = radius,
            sheetOffset = { sheet.requireOffset() },
            scrim = BottomSheetDefaults.ScrimColor,
        )
        .wrapContentSize(Alignment.TopCenter)
        .onSizeChanged { panel = it }
}

/** 只在绘制阶段展开轮廓。表单始终按最终宽高排版，避免文字换行、拉伸或列表重排。 */
internal fun Modifier.railContainerTransform(
    origin: Rect,
    radius: Dp,
    from: Color,
    to: Color,
    progress: () -> Float,
    sheetSize: IntSize? = null,
    sheetRadius: Dp = 0.dp,
    sheetOffset: () -> Float = { 0f },
    scrim: Color = Color.Transparent,
): Modifier = drawWithCache {
    val end = if (sheetSize == null) size.toRect() else {
        val inset = (size.width - sheetSize.width) / 2f
        Rect(inset, size.height - sheetSize.height, size.width - inset, size.height)
    }
    val path = Path()
    val source = Path().apply {
        if (!origin.isEmpty) {
            val inner = origin.deflate(1.dp.toPx())
            addOutline(RailSmoothShape(radius).createOutline(inner.size, layoutDirection, this@drawWithCache))
            translate(inner.topLeft)
        }
    }
    val paint = Paint()
    val initialRadius = radius.toPx()
    val finalRadius = sheetRadius.toPx()
    onDrawWithContent {
        val p = progress().coerceIn(0f, 1f)
        if (p == 0f) return@onDrawWithContent
        if (p >= 1f || origin.isEmpty) {
            if (sheetSize != null) drawRect(scrim)
            drawContent()
            return@onDrawWithContent
        }
        val frame = lerp(origin, end, p)
        val bottom = CornerRadius(initialRadius * (1f - p))
        val top = CornerRadius(bottom.x + finalRadius * p)
        path.reset()
        path.addRoundRect(RoundRect(frame, top, top, bottom, bottom))
        if (sheetSize != null) {
            clipPath(path, ClipOp.Difference) { drawRect(scrim, alpha = p) }
        }
        clipPath(path) {
            // 只让入口本身透出，邻近的文字和按钮从第一帧开始就被遮住。
            val cover = (p / 0.27f).coerceAtMost(1f)
            val color = lerp(from, to, ((p - 0.16f) / 0.5f).coerceIn(0f, 1f))
            if (cover < 1f) {
                clipPath(source, ClipOp.Difference) { drawRect(from) }
            }
            drawRect(color, alpha = cover)

            val reveal = ((p - 0.18f) / 0.56f).coerceIn(0f, 1f)
            if (reveal > 0f) {
                val scale = minOf(0.91f + 0.09f * p, frame.width / end.width.coerceAtLeast(1f))
                if (reveal < 1f) {
                    paint.alpha = reveal
                    drawContext.canvas.saveLayer(frame, paint)
                }
                withTransform({
                    translate(frame.center.x - size.width / 2f, frame.top)
                    scale(scale, scale, Offset(size.width / 2f, 0f))
                    translate(0f, -sheetOffset().roundToInt().toFloat())
                }) {
                    this@onDrawWithContent.drawContent()
                }
                if (reveal < 1f) drawContext.canvas.restore()
            }
        }
    }
}
