package com.hsr.railfocus.ui.passport

import android.graphics.Matrix
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt

/** 正反方向共用同一张硬纸页，progress 表示从当前页到目标页的进度。 */
internal class PassportPageTurn(val from: Int, val to: Int) {
    val leaf = minOf(from, to)
    val base = maxOf(from, to)
    var progress by mutableFloatStateOf(0f)
    val visibleWidth get() = if (to > from) 1f - progress else progress

    suspend fun settle(commit: Boolean) {
        val target = if (commit) 1f else 0f
        val remaining = if (commit) 1f - progress else progress
        if (remaining <= 0f) return
        val tap = progress == 0f
        val easing = if (tap) CubicBezierEasing(0.36f, 0f, 0.33f, 1f)
        else CubicBezierEasing(0.2f, 0.48f, 0.28f, 1f)
        val duration = if (tap) 390 else 130 + (remaining * 190).toInt()
        animate(progress, target, animationSpec = tween(duration, easing = easing)) { value, _ ->
            progress = value
        }
    }
}

/**
 * 护照内页以左侧装订线为轴。用同一个透视矩阵投影整张纸和印刷内容，
 * 两个外角等距靠近读者，正文和所有边线始终共面。
 */
internal fun Modifier.passportSheet(turn: PassportPageTurn?): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val outline = BookShape.createOutline(size, layoutDirection, this)
    val corners = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
    val projected = corners.copyOf()
    val matrix = Matrix()
    val paperThickness = 1.4.dp.toPx()
    val lighting = Brush.horizontalGradient(
        0f to Color(0x4D664727), 0.32f to Color(0x20664727), 1f to Color(0x18FFFCED),
    )
    onDrawWithContent {
        val width = turn?.visibleWidth ?: 1f
        if (width >= 1f) {
            drawContent()
            return@onDrawWithContent
        }
        if (width <= 0f || w <= 0f || h <= 0f) return@onDrawWithContent

        // 宽度随手指水平位移变化。由纸张投影宽度求抬起高度，接近书脊时收入装订线。
        val depth = sqrt(1f - width * width) * (width / 0.08f).coerceAtMost(1f)
        val right = w * width
        val perspective = 1f / (1f - 0.13f * depth)
        val extension = h * 0.5f * (perspective - 1f)
        projected[2] = right
        projected[3] = -extension
        projected[4] = right
        projected[5] = h + extension
        if (!matrix.setPolyToPoly(corners, 0, projected, 0, 4)) return@onDrawWithContent

        // 与纸边同步移动的投影只落在下一张纸上。
        drawOutline(
            outline,
            Brush.horizontalGradient(
                0f to Color(0x84513A23), 0.32f to Color(0x3E513A23), 1f to Color.Transparent,
                startX = right, endX = right + w * (0.03f + 0.17f * depth),
            ),
            alpha = depth,
        )

        val canvas = drawContext.canvas
        canvas.save()
        canvas.translate(paperThickness * depth, 0f)
        canvas.nativeCanvas.concat(matrix)
        drawOutline(outline, Color(0xFFC6B18C))
        canvas.restore()

        canvas.save()
        canvas.nativeCanvas.concat(matrix)
        drawContent()
        drawOutline(outline, lighting, alpha = depth)
        canvas.restore()
    }
}.graphicsLayer {
    shape = BookShape
    clip = true
}
