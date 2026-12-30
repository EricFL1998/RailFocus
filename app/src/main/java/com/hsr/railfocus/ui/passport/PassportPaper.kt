package com.hsr.railfocus.ui.passport

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun securityRosette(size: Size) = Path().apply {
    val radius = size.minDimension * 0.28f
    for (line in 0..7) {
        for (step in 0..240) {
            val angle = step * PI / 120.0
            val wave = sin(16 * angle + line * 0.56).toFloat()
            val r = radius * (0.79f + line * 0.018f + 0.092f * wave)
            val x = size.width / 2f + cos(angle).toFloat() * r
            val y = size.height / 2f + sin(angle).toFloat() * r
            if (step == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

/** 边角的交织细线与印章页的团花使用同一套双色套印。地图保留空白底，不叠圆环。 */
internal fun Modifier.passportIntaglio(stamps: Boolean) = drawWithCache {
    val left = 16.dp.toPx()
    val right = size.width - 12.dp.toPx()
    val top = 12.dp.toPx()
    val bottom = size.height - top
    val area = Size((right - left).coerceAtLeast(0f), (bottom - top).coerceAtLeast(0f))
    val corner = CornerRadius(minOf(10.dp.toPx(), area.minDimension * 0.1f))
    val border = Stroke(0.85.dp.toPx())
    val hairline = Stroke(0.54.dp.toPx())
    val sepia = PassportPalette.PaperWatermark
    val claret = PassportPalette.CoverMid
    val filigree = Path().apply {
        // 贝壳形的扇面从一边的切点折到另一边，旋转四次印在四角。
        val unit = minOf(area.minDimension * 0.21f, 58.dp.toPx())
        repeat(12) { i ->
            val x = unit * (i + 1) / 12f
            val y = unit * (12 - i) / 12f
            moveTo(x, 0f)
            quadraticTo(0f, 0f, 0f, y)
        }
    }
    val rosette = if (stamps) securityRosette(size) else null
    val tones = Brush.linearGradient(
        0f to claret.copy(alpha = 0.37f), 0.36f to sepia.copy(alpha = 0.26f),
        0.67f to sepia.copy(alpha = 0.32f), 1f to claret.copy(alpha = 0.4f),
    )
    onDrawBehind {
        drawRoundRect(tones, Offset(left, top), area, corner, style = border)
        repeat(4) { quadrant ->
            val west = quadrant % 2 == 0
            val north = quadrant < 2
            withTransform({
                translate(if (west) left else right, if (north) top else bottom)
                scale(if (west) 1f else -1f, if (north) 1f else -1f, Offset.Zero)
            }) {
                drawPath(filigree, claret, 0.22f, hairline)
            }
        }
        if (rosette != null) drawPath(rosette, sepia, alpha = 0.17f, style = hairline)
    }
}

/** 两条钢轨和枕木一起着色，起讫站之间的距离严格按点亮比例计算。 */
internal fun Modifier.railProgress(progress: Float) = drawWithCache {
    val radius = size.height * 0.45f
    val length = (size.width - 2f * radius).coerceAtLeast(0f)
    val track = Path().apply {
        val steps = (length / 5.dp.toPx()).toInt().coerceAtLeast(1)
        for (i in 1 until steps) {
            val x = radius + length * i / steps
            moveTo(x, size.height * 0.16f)
            lineTo(x, size.height * 0.84f)
        }
        for (y in listOf(0.32f, 0.68f)) {
            moveTo(radius, y * size.height)
            lineTo(radius + length, y * size.height)
        }
    }
    val stroke = Stroke(1.dp.toPx(), cap = StrokeCap.Round)
    val start = Offset(radius, size.height / 2)
    val end = Offset(radius + length, start.y)
    val current = Offset(radius + length * progress, start.y)
    val grey = Color(0xFFCEBFA1)
    val ink = PassportPalette.MapLitFill
    onDrawBehind {
        drawPath(track, grey, style = stroke)
        drawCircle(grey, radius, start)
        drawCircle(grey, radius, end)
        if (progress > 0f) {
            clipRect(right = current.x) { drawPath(track, ink, style = stroke) }
            drawCircle(ink, radius, start)
            drawCircle(ink, radius, current)
            drawCircle(PassportPalette.PaperBase, radius * 0.42f, current)
        }
    }
}
