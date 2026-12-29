package com.hsr.railfocus.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.addRailOutline
import kotlin.math.roundToInt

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
internal data class RailSheetAnchor(val bounds: Rect, val radius: Dp, val color: Color, val endRadius: Dp = radius)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Modifier.railSheetTransform(
    anchor: RailSheetAnchor,
    sheet: SheetState,
    closing: Boolean,
    onDismiss: () -> Unit,
    surface: Color,
    radius: Dp,
    inlineSize: IntSize? = null,
    opening: () -> Boolean = { false },
): Modifier {
    var viewportHeight by remember { mutableIntStateOf(0) }
    var panel by remember { mutableStateOf(IntSize.Zero) }
    val bounds = inlineSize ?: panel
    val height = if (sheet.hasPartiallyExpandedState) viewportHeight / 2 else bounds.height
    val reduced = LocalReduceMotion.current || anchor.bounds.isEmpty
    val expansion = remember(sheet) { Animatable(0f, visibilityThreshold = 0.001f) }
    // 半屏到全屏只移动原生抽屉。进度停在 1 时，偏移变化不再触发外层裁剪、遮罩和透明度更新。
    val progress by remember(sheet, height) {
        derivedStateOf {
            if (height > 0 && sheet.hasExpandedState) {
                val fraction = minOf(expansion.value, (viewportHeight - sheet.requireOffset()) / height)
                    .coerceIn(0f, 1f)
                // 原生面板按整数像素放置。吸附末端的亚像素波动不能重新启用已经撤下的外层裁剪。
                if ((fraction * height).roundToInt() == height) 1f else fraction
            } else 0f
        }
    }
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(sheet, closing, reduced) {
        // 拖动或系统返回已把抽屉收起时，无需再等一次收回动画。
        if (reduced) {
            expansion.snapTo(if (closing) 0f else 1f)
        } else if (!closing || sheet.isVisible || sheet.targetValue != SheetValue.Hidden) {
            expansion.animateTo(
                if (closing) 0f else 1f,
                spring(dampingRatio = 0.88f, stiffness = if (closing) 490f else 270f),
            )
        }
        if (closing) dismiss()
    }
    val transform = fillMaxSize()
        .onSizeChanged { viewportHeight = it.height }
        .railContainerTransform(
            origin = if (reduced) Rect.Zero else anchor.bounds,
            radius = anchor.radius,
            endRadius = anchor.endRadius,
            from = anchor.color,
            to = surface,
            progress = { progress },
            opening = opening,
            sheetSize = IntSize(bounds.width, height),
            sheetRadius = radius,
            sheetOffset = { sheet.requireOffset() },
            scrim = BottomSheetDefaults.ScrimColor,
        )
    return if (inlineSize != null) transform else transform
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
    endRadius: Dp = radius,
    opening: () -> Boolean = { false },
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
    val split = radius != endRadius
    val initialRadius = radius.toPx()
    val limit = origin.minDimension / 2f
    val left = minOf(limit, if (layoutDirection == LayoutDirection.Ltr) initialRadius else endRadius.toPx())
    val right = minOf(limit, if (layoutDirection == LayoutDirection.Ltr) endRadius.toPx() else initialRadius)
    val source = Path().apply {
        if (!origin.isEmpty) {
            val inset = 1.dp.toPx()
            val inner = origin.deflate(inset)
            if (split) {
                val l = (left - inset).coerceAtLeast(0f)
                val r = (right - inset).coerceAtLeast(0f)
                addRailOutline(inner, l, r, r, l, smoothing = 0f)
            } else {
                addOutline(RailSmoothShape(radius).createOutline(inner.size, layoutDirection, this@drawWithCache))
                translate(inner.topLeft)
            }
        }
    }
    val finalRadius = sheetRadius.toPx()
    onDrawWithContent {
        val p = progress().coerceIn(0f, 1f)
        if (p == 0f) return@onDrawWithContent
        if (origin.isEmpty || p >= 1f) {
            if (sheetSize != null) drawRect(scrim)
            // 轮廓到位后只画原生圆角。半屏吸附仍可能越过目标，等 show() 结束再撤掉偏移补偿。
            if (!origin.isEmpty && opening()) {
                translate(top = end.top - sheetOffset().roundToInt()) { this@onDrawWithContent.drawContent() }
            } else drawContent()
            return@onDrawWithContent
        }
        val frame = lerp(origin, end, p)
        path.reset()
        if (split) {
            // 两侧分别从按钮半径出发，最后一帧与抽屉自身的平滑曲线一致。
            val l = left * (1f - p)
            val r = right * (1f - p)
            path.addRailOutline(frame, l + finalRadius * p, r + finalRadius * p, r, l, smoothing = p)
        } else {
            val bottom = CornerRadius(initialRadius * (1f - p))
            val top = CornerRadius(bottom.x + finalRadius * p)
            path.addRoundRect(RoundRect(frame, top, top, bottom, bottom))
        }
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

            if (p > 0.18f) {
                val scale = minOf(0.91f + 0.09f * p, frame.width / end.width.coerceAtLeast(1f))
                withTransform({
                    translate(frame.center.x - size.width / 2f, frame.top)
                    scale(scale, scale, Offset(size.width / 2f, 0f))
                    translate(0f, -sheetOffset().roundToInt().toFloat())
                }) {
                    this@onDrawWithContent.drawContent()
                }
            }
        }
    }
}.graphicsLayer {
    val p = progress()
    // 缩放和裁剪结束前保留抽屉图层，避免淡入结束时切换票面和头像的渲染路径。
    compositingStrategy = if (sheetSize != null && !origin.isEmpty && p > 0f && p < 1f) {
        CompositingStrategy.Offscreen
    } else {
        CompositingStrategy.ModulateAlpha
    }
    alpha = if (origin.isEmpty) 1f else ((p - 0.18f) / 0.56f).coerceIn(0f, 1f)
}
