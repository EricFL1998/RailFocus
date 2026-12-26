package com.hsr.railfocus.ui.annual

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.hsr.railfocus.ui.theme.LocalReduceMotion

internal enum class TicketPalette(
    val title: String,
    val sky: Color,
    val haze: Color,
    val ridge: Color,
    val forest: Color,
    val ink: Color,
    val accent: Color,
) {
    Day("晴昼", Color(0xFFBCE8DF), Color(0xFFFFF3C6), Color(0xFF82B9AB),
        Color(0xFF338477), Color(0xFF103F3D), Color(0xFFEE793E)),
    Sunset("黄昏", Color(0xFFFFD5B7), Color(0xFFFFE096), Color(0xFFE39975),
        Color(0xFF99546A), Color(0xFF482C48), Color(0xFFEB593D)),
    Night("星夜", Color(0xFF152548), Color(0xFFA29ED0), Color(0xFF686FA8),
        Color(0xFF324C7B), Color(0xFF101F3B), Color(0xFFFFB767));

    val lettering: Color get() = if (this == Night) Color(0xFFEEEDFF) else ink
}

@Composable
internal fun AnnualLandscape(palette: TicketPalette, animateTrain: Boolean = false) {
    val animate = animateTrain && !LocalReduceMotion.current
    val travel = remember { Animatable(if (animate) -96f else 0f) }
    LaunchedEffect(animate) {
        if (animate) travel.animateTo(0f, tween(1250, easing = FastOutSlowInEasing))
        else travel.snapTo(0f)
    }
    Canvas(Modifier.fillMaxWidth().aspectRatio(2f).clipToBounds()) {
        // Design coordinates are shared by the screen and the high-resolution ticket.
        scale(size.width / 360f, size.height / 180f, Offset.Zero) {
            valley(palette)
            viaduct(palette.ink)
            translate(left = travel.value) { expressTrain(palette) }
            foreground(palette)
        }
    }
}

private inline fun DrawScope.silhouette(color: Color, path: Path.() -> Unit) {
    drawPath(Path().apply(path), color)
}

private fun DrawScope.valley(p: TicketPalette) {
    val full = Size(360f, 180f)
    drawRect(Brush.verticalGradient(listOf(p.sky, p.haze), endY = 99f), size = full)
    drawRect(
        Brush.radialGradient(
            listOf(p.haze, p.haze.copy(alpha = 0f)), Offset(249f, 73f), 73f,
        ), size = full,
    )
    if (p == TicketPalette.Night) {
        repeat(46) { i ->
            val point = Offset((i * 137 % 359).toFloat(), (i * i * 7 % 63).toFloat())
            drawCircle(Color.White.copy(alpha = .36f + (i % 5) * .11f), .35f + i % 3 * .24f, point)
        }
    } else {
        for ((x, y) in listOf(0f to 32f, 54f to 15f, 270f to 21f, 309f to 42f)) {
            translate(x, y) {
                silhouette(Color.White.copy(alpha = .54f)) {
                    moveTo(0f, 6f)
                    quadraticTo(10f, 3f, 23f, 3f)
                    cubicTo(29f, -4f, 41f, -4f, 49f, 2f)
                    quadraticTo(61f, 2f, 79f, 6f)
                    close()
                }
            }
        }
        for ((x, y) in listOf(183f to 15f, 199f to 21f, 175f to 26f)) {
            drawPath(Path().apply {
                moveTo(x - 4f, y - 2f)
                quadraticTo(x, y - 1f, x, y + 1f)
                quadraticTo(x + 1f, y - 2f, x + 5f, y - 3f)
            }, p.ink.copy(alpha = .65f), style = Stroke(1.1f, cap = StrokeCap.Round))
        }
    }

    // Receding mountain ranges and the sunlit face of the peaks.
    silhouette(p.ridge.copy(alpha = .62f)) {
        moveTo(0f, 56f); lineTo(60f, 36f); lineTo(81f, 49f); lineTo(104f, 39f)
        lineTo(157f, 69f); lineTo(193f, 46f); lineTo(205f, 49f); lineTo(240f, 23f)
        lineTo(252f, 34f); lineTo(258f, 32f); lineTo(287f, 54f); lineTo(319f, 39f)
        lineTo(360f, 54f); lineTo(360f, 131f); lineTo(0f, 131f)
    }
    silhouette(p.haze.copy(alpha = .9f)) {
        moveTo(240f, 23f); lineTo(227f, 42f); lineTo(240f, 34f); lineTo(246f, 42f)
        lineTo(251f, 39f); lineTo(269f, 49f); lineTo(258f, 32f); lineTo(252f, 34f)
    }
    silhouette(p.ridge) {
        moveTo(0f, 34f); lineTo(27f, 50f); lineTo(52f, 42f); lineTo(114f, 72f)
        lineTo(153f, 60f); lineTo(209f, 80f); lineTo(266f, 52f); lineTo(288f, 59f)
        lineTo(330f, 34f); lineTo(360f, 46f); lineTo(360f, 127f); lineTo(0f, 127f)
    }
    silhouette(p.forest) {
        moveTo(0f, 51f); cubicTo(44f, 55f, 70f, 83f, 124f, 84f)
        quadraticTo(188f, 98f, 212f, 98f)
        cubicTo(277f, 102f, 317f, 63f, 360f, 54f)
        lineTo(360f, 156f); lineTo(0f, 156f)
    }
    drawRect(Brush.verticalGradient(listOf(p.haze, p.ridge), 104f, 176f), Offset(0f, 104f), Size(360f, 76f))
    repeat(28) { i ->
        val point = Offset((i * 73 % 342).toFloat(), (123 + i * 31 % 52).toFloat())
        drawLine(p.haze.copy(alpha = .68f), point, point + Offset(6f + i % 14, 0f), 1.5f)
    }
}

private fun DrawScope.viaduct(ink: Color) {
    for (x in 14..360 step 74) {
        translate(x.toFloat(), 115f) {
            silhouette(ink) {
                moveTo(-12f, 0f); lineTo(12f, 0f); lineTo(5f, 10f)
                lineTo(5f, 64f); lineTo(-5f, 64f); lineTo(-5f, 10f)
            }
            drawRect(Color.White.copy(alpha = .18f), Offset(2f, 10f), Size(3f, 54f))
        }
    }
    drawRect(ink, Offset(0f, 108f), Size(360f, 9f))
    drawRect(Color.White.copy(alpha = .34f), Offset(0f, 110f), Size(360f, 2f))
    for (x in 34..380 step 110) {
        val anchor = Offset(x.toFloat(), 59f)
        drawLine(ink, anchor, anchor + Offset(0f, 49f), 1.8f)
        drawLine(ink, anchor + Offset(0f, 3f), anchor + Offset(15f, 8f), 1f)
        drawLine(ink, anchor + Offset(0f, 8f), anchor + Offset(17f, 8f), 1f)
    }
    drawLine(ink.copy(alpha = .7f), Offset(0f, 67f), Offset(360f, 67f), .75f)
}

private fun DrawScope.expressTrain(p: TicketPalette) {
    val glass = Color(0xFF18344A)
    drawRoundRect(glass, Offset(-5f, 99f), Size(288f, 9f), CornerRadius(4f))
    silhouette(Color(0xFFFFFCF3)) {
        moveTo(-4f, 79f); lineTo(244f, 79f)
        cubicTo(266f, 79f, 276f, 90f, 292f, 94f)
        cubicTo(313f, 99f, 311f, 104f, 292f, 105f)
        lineTo(-4f, 105f)
    }
    silhouette(glass) {
        moveTo(250f, 80f); cubicTo(269f, 80f, 274f, 89f, 291f, 94f)
        lineTo(279f, 94f); quadraticTo(263f, 90f, 250f, 80f)
    }
    silhouette(p.accent) {
        moveTo(-2f, 96f); lineTo(219f, 96f)
        cubicTo(258f, 96f, 271f, 104f, 304f, 100f)
        quadraticTo(294f, 106f, 254f, 102f)
        lineTo(216f, 99f); lineTo(-2f, 99f)
    }
    for (start in listOf(-68f, 38f, 144f)) {
        drawRect(glass, Offset(start, 80f), Size(2.5f, 25f))
        drawRoundRect(glass, Offset(start + 13f, 84f), Size(83f, 9f), CornerRadius(3f))
        repeat(7) {
            drawRoundRect(
                if (p == TicketPalette.Night) p.haze else Color(0xFF5D8493),
                Offset(start + 16f + it * 11f, 85.5f), Size(9f, 6f), CornerRadius(1.3f),
            )
        }
        drawRoundRect(glass, Offset(start + 6f, 84f), Size(4f, 9f), CornerRadius(1f))
    }
    drawLine(glass, Offset(126f, 79f), Offset(115f, 72f), 1.3f)
    drawLine(glass, Offset(115f, 72f), Offset(129f, 67f), 1.3f)
    drawLine(glass, Offset(123f, 67f), Offset(135f, 67f), 1.3f)
}

private fun DrawScope.foreground(p: TicketPalette) {
    for (side in listOf(1f, -1f)) {
        val edge = if (side > 0) 0f else 360f
        for (i in 0..16) {
            val x = edge + side * (i * 8f)
            val h = 50f - i * 2.8f + (i * 13 % 19) + if (side > 0) -8f else 12f
            translate(x, 181f - h) {
                silhouette(if (i % 3 == 0) p.forest else p.ink) {
                    moveTo(0f, 0f); lineTo(8f, h * .53f); lineTo(4f, h * .5f)
                    lineTo(13f, h); lineTo(-13f, h); lineTo(-5f, h * .5f); lineTo(-9f, h * .6f)
                }
            }
        }
    }
    silhouette(p.ink) {
        moveTo(0f, 139f); quadraticTo(82f, 180f, 218f, 178f)
        quadraticTo(288f, 175f, 360f, 140f); lineTo(360f, 180f); lineTo(0f, 180f)
    }
}
