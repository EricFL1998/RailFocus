package com.hsr.railfocus.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform

/** 同一套刻版用于封皮的凹印、烫金和纸上的浅印。按书宽缩放，保留山形与桥拱的比例。 */
internal enum class RailPrint { Foil, Blind, Watermark, Frontispiece }

private object Viaduct {
    const val width = 320f
    const val height = 116f

    val hills = Path().apply {
        moveTo(0f, 61f)
        cubicTo(28f, 61f, 40f, 28f, 66f, 30f)
        cubicTo(95f, 31f, 104f, 58f, 148f, 52f)
        cubicTo(182f, 48f, 204f, 8f, 226f, 9f)
        cubicTo(252f, 9f, 269f, 56f, 320f, 53f)
        moveTo(85f, 36f)
        cubicTo(111f, 24f, 122f, 20f, 139f, 29f)
        cubicTo(153f, 37f, 158f, 38f, 169f, 45f)
        moveTo(258f, 27f)
        cubicTo(269f, 20f, 278f, 19f, 290f, 28f)
        quadraticTo(308f, 41f, 320f, 41f)
    }
    val shading = Path().apply {
        // 刻线随山脊走势逐渐散开，远处留白。
        repeat(5) { i ->
            val d = i * 3.1f
            moveTo(226f + d, 13f + d)
            cubicTo(215f + d, 13f + d, 195f + d, 39f + d, 169f + 3 * d, 51f)
        }
        repeat(3) { i ->
            val d = 4f * i
            moveTo(66f + d, 34f + d)
            quadraticTo(54f, 34f + d, 31f + d * 2, 54f)
        }
        moveTo(135f, 12f)
        lineTo(157f, 12f)
        moveTo(147f, 16f)
        lineTo(179f, 16f)
        moveTo(7f, 26f)
        lineTo(29f, 26f)
        moveTo(18f, 22f)
        lineTo(51f, 22f)
    }
    val bridge = Path().apply {
        moveTo(0f, 68f)
        lineTo(width, 68f)
        moveTo(0f, 73f)
        lineTo(width, 73f)
        repeat(8) { i ->
            val x = i * 40f
            moveTo(x + 2f, height)
            lineTo(x + 2f, 94f)
            cubicTo(x + 2f, 70f, x + 38f, 70f, x + 38f, 94f)
            lineTo(x + 38f, height)
        }
    }
    val locomotive = Path().apply {
        fillType = PathFillType.EvenOdd
        repeat(3) { i ->
            val x = 82f + 41f * i
            if (i < 2) {
                addRoundRect(RoundRect(x, 54f, x + 39f, 65f, 2f, 2f))
            } else {
                moveTo(x, 54f)
                lineTo(x + 29f, 54f)
                cubicTo(x + 39f, 54f, x + 51f, 62f, x + 51f, 64f)
                quadraticTo(x + 51f, 65f, x + 48f, 65f)
                lineTo(x, 65f)
                close()
                moveTo(x + 29f, 56f)
                quadraticTo(x + 34f, 56f, x + 41f, 60f)
                lineTo(x + 32f, 60f)
                close()
            }
            repeat(if (i < 2) 5 else 3) { j ->
                val left = x + 4f + 6.5f * j
                addRect(Rect(left, 57f, left + 4.3f, 60f))
            }
        }
    }
    val pines = Path().apply {
        fun fir(x: Float, h: Float) {
            moveTo(x, 68f - h)
            for (side in listOf(1, -1)) {
                val dx = side * h
                lineTo(x + dx * 0.18f, 68f - h * 0.49f)
                lineTo(x + dx * 0.09f, 68f - h * 0.52f)
                lineTo(x + dx * 0.26f, 68f - h * 0.09f)
                lineTo(x + dx * 0.038f, 68f - h * 0.12f)
                lineTo(x + dx * 0.038f, 68f)
                lineTo(x, 68f)
                lineTo(x, 68f - h)
            }
        }
        fir(26f, 19f)
        fir(36f, 29f)
        fir(46f, 14f)
        fir(263f, 16f)
        fir(272f, 23f)
        fir(283f, 35f)
        fir(296f, 24f)
        fir(307f, 16f)
    }
}

internal fun Modifier.railEngraving(print: RailPrint) = drawWithCache {
    val scale = minOf(size.width / Viaduct.width, size.height / Viaduct.height)
    val dx = (size.width - Viaduct.width * scale) / 2f
    val dy = size.height - Viaduct.height * scale
    val paper = print == RailPrint.Watermark || print == RailPrint.Frontispiece
    val ink = when (print) {
        RailPrint.Watermark -> Color(0x21286453)
        RailPrint.Frontispiece -> Color(0x81286453)
        RailPrint.Blind -> Color(0xAF001E18)
        RailPrint.Foil -> Color(0xCC360913)
    }
    val gleam = if (print == RailPrint.Foil) Color(0xFFEFBD76) else Color(0xFF95C1A4)
    fun fade(color: Color) = Brush.verticalGradient(
        0f to color, 0.67f to color, 1f to Color.Transparent, endY = Viaduct.height,
    )
    val cut = fade(ink)
    val lip = fade(gleam)
    val gilt = Brush.linearGradient(
        listOf(Color(0xFFAC6B32), Color(0xFFFFE4A3), Color(0xFFC5844B), Color(0xFFFFD88A)),
        end = Offset(Viaduct.width, 32f),
    )
    val hairline = Stroke(1.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val beam = Stroke(1.85f, cap = StrokeCap.Round)
    val fine = Stroke(0.78f, cap = StrokeCap.Round)
    onDrawBehind {
        if (scale <= 0f) return@onDrawBehind
        withTransform({
            translate(dx, dy)
            scale(scale, scale, Offset.Zero)
        }) {
            if (!paper) translate(top = 1.6f) {
                val alpha = if (print == RailPrint.Blind) 0.44f else 0.72f
                drawPath(Viaduct.hills, lip, alpha, hairline)
                drawPath(Viaduct.shading, lip, alpha * 0.65f, fine)
                drawPath(Viaduct.bridge, lip, alpha, beam)
                drawPath(Viaduct.pines, lip, alpha)
                drawPath(Viaduct.locomotive, lip, alpha)
            }
            drawPath(Viaduct.hills, cut, 0.85f, hairline)
            drawPath(Viaduct.shading, cut, 0.58f, fine)
            drawPath(Viaduct.bridge, cut, style = beam)
            drawPath(Viaduct.pines, cut)
            drawPath(Viaduct.locomotive, cut)
            if (print == RailPrint.Foil) {
                translate(top = -0.9f) { drawPath(Viaduct.locomotive, gilt) }
            }
        }
    }
}
