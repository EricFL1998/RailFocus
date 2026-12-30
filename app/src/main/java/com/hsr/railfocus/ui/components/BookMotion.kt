package com.hsr.railfocus.ui.components

import android.graphics.Matrix
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp

// 两侧各保留至少 336dp 作为独立的纸面。窄窗口维持单页阅读，宽窗口以书脊为中心。
internal val MinSpreadWidth = 672.dp

/** 书脊固定，只有自由边和透视高度变化。每个绘制缓存持有自己的矩阵和顶点。 */
internal class PageProjection(size: Size) {
    private val height = size.height
    private val corners = floatArrayOf(0f, 0f, size.width, 0f, size.width, height, 0f, height)
    private val projected = corners.copyOf()
    val matrix = Matrix()

    fun update(edge: Float, extension: Float, bottomInset: Float = 0f): Boolean {
        projected[2] = edge
        projected[3] = -extension
        projected[4] = edge
        projected[5] = height + extension - bottomInset
        projected[7] = height - bottomInset
        return matrix.setPolyToPoly(corners, 0, projected, 0, 4)
    }
}

// 在纸面坐标系中平移、拉伸同一束投影，不随每帧的纸边位置重新创建渐变。
private val pageShade = Brush.horizontalGradient(
    0f to Color(0x9851341A), 0.25f to Color(0x5151341A),
    0.62f to Color(0x1751341A), 1f to Color.Transparent,
)

internal fun DrawScope.drawPageShadow(edge: Float, width: Float, strength: Float) {
    if (strength <= 0f || width <= 0f || size.width <= 0f) return
    withTransform({
        translate(left = edge)
        scale(width / size.width, 1f, Offset.Zero)
    }) { drawRect(pageShade, alpha = strength.coerceAtMost(1f)) }
}

// 光带随纸面倾角从自由边扫向书脊。正翻、回翻和中途松手都由同一个投影宽度决定。
private val paperSheen = Brush.horizontalGradient(
    0f to Color.Transparent, 0.30f to Color(0x134A301B),
    0.52f to Color(0x42FFFDF2), 0.65f to Color(0x1AFFE5B5), 1f to Color.Transparent,
)

internal fun DrawScope.drawPaperSheen(widthFraction: Float, lift: Float) {
    val shift = size.width * (widthFraction - 0.52f) * 0.94f
    translate(left = shift) {
        drawRect(paperSheen, topLeft = Offset(-shift, 0f), alpha = lift)
    }
}
