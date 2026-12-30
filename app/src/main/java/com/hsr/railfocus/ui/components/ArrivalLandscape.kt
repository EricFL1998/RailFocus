package com.hsr.railfocus.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import com.hsr.railfocus.ui.theme.LocalReduceMotion

/** 到站页的横幅。列车只进站一次，停稳后不再刷新。 */
@Composable
internal fun ArrivalLandscape() {
    val colors = MaterialTheme.colorScheme
    val reduceMotion = LocalReduceMotion.current
    val arrival = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) arrival.snapTo(1f)
        else arrival.animateTo(1f, tween(820, easing = LinearOutSlowInEasing))
    }
    val sky = lerp(colors.surface, colors.primaryContainer, 0.46f)
    val far = lerp(sky, colors.primary, 0.23f)
    val middle = lerp(sky, colors.primary, 0.48f)
    val near = lerp(colors.primary, colors.onSurface, 0.22f)
    val viaduct = lerp(near, sky, 0.56f)
    Canvas(Modifier.fillMaxWidth().aspectRatio(360f / 89f)) {
        clipRect {
            scale(size.width / 360f, size.height / 89f, Offset.Zero) {
                fun ridge(color: Color, shape: Path.() -> Unit) {
                    drawPath(Path().apply {
                        shape()
                        lineTo(360f, 90f)
                        lineTo(0f, 90f)
                        close()
                    }, color)
                }

                val mist = colors.surfaceContainerLowest.copy(alpha = 0.86f)
                drawRoundRect(mist, Offset(40f, 17f), Size(51f, 5f), CornerRadius(3f))
                drawRoundRect(mist, Offset(55f, 12f), Size(23f, 8f), CornerRadius(4f))
                drawRoundRect(mist, Offset(175f, 24f), Size(25f, 4f), CornerRadius(2f))
                drawCircle(Color(0xFFFFCB76), radius = 22f, center = Offset(265f, 32f))
                ridge(far) {
                    moveTo(0f, 47f)
                    cubicTo(55f, 52f, 95f, 16f, 144f, 30f)
                    cubicTo(212f, 51f, 222f, 5f, 288f, 31f)
                    cubicTo(320f, 44f, 324f, 14f, 360f, 18f)
                }
                ridge(middle) {
                    moveTo(0f, 28f)
                    cubicTo(69f, 23f, 92f, 55f, 160f, 49f)
                    cubicTo(207f, 45f, 222f, 63f, 272f, 45f)
                    cubicTo(308f, 32f, 335f, 32f, 360f, 41f)
                }
                ridge(near) {
                    moveTo(0f, 68f)
                    cubicTo(112f, 21f, 157f, 90f, 253f, 63f)
                    cubicTo(307f, 49f, 313f, 57f, 360f, 32f)
                }
                for (x in 22..360 step 58) {
                    drawRect(viaduct, Offset(x.toFloat(), 68f), Size(7f, 22f))
                    drawRoundRect(viaduct, Offset(x - 5f, 67f), Size(17f, 8f), CornerRadius(3f))
                }
                drawRect(viaduct, Offset(0f, 65f), Size(360f, 6f))
                drawRect(colors.surface, Offset(0f, 65f), Size(360f, 1.5f))
                translate(left = -112f * (1f - arrival.value)) { drawArrivingTrain() }
                ridge(lerp(near, sky, 0.24f)) {
                    moveTo(0f, 74f)
                    cubicTo(94f, 68f, 121f, 99f, 226f, 86f)
                    cubicTo(278f, 79f, 319f, 88f, 360f, 67f)
                }
            }
        }
    }
}

private fun DrawScope.drawArrivingTrain() {
    val glass = Color(0xFF203E42)
    val shell = Color(0xFFFCFDF6)
    drawRoundRect(glass, Offset(0f, 58f), Size(282f, 7f), CornerRadius(4f))
    drawPath(Path().apply {
        moveTo(0f, 43f)
        lineTo(253f, 43f)
        cubicTo(274f, 43f, 281f, 53f, 301f, 58f)
        cubicTo(311f, 61f, 303f, 63f, 295f, 63f)
        lineTo(0f, 63f)
        close()
    }, shell)
    drawPath(Path().apply {
        moveTo(248f, 45f)
        cubicTo(272f, 42f, 275f, 51f, 291f, 55f)
        lineTo(263f, 53f)
        cubicTo(254f, 52f, 254f, 47f, 248f, 45f)
    }, glass)
    drawPath(Path().apply {
        moveTo(0f, 57f)
        lineTo(262f, 57f)
        lineTo(302f, 60f)
        lineTo(0f, 60f)
        close()
    }, Color(0xFFE67549))
    for (car in 0..2) {
        val start = car * 87f - 8f
        drawRoundRect(glass, Offset(start, 47f), Size(71f, 7f), CornerRadius(2f))
        for (window in 0..6) {
            drawRoundRect(Color(0xFF94BCBE), Offset(start + 2f + window * 10f, 48f), Size(7f, 4.5f), CornerRadius(1f))
        }
        drawRoundRect(Color(0xFFB2C9C7), Offset(start + 74f, 45f), Size(7f, 16f), CornerRadius(1.5f))
        drawRoundRect(glass, Offset(start + 75.5f, 47f), Size(4f, 6f), CornerRadius(1f))
        if (car < 2) drawRect(glass, Offset(start + 83f, 43f), Size(2f, 20f))
    }
}
