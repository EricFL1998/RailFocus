package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 将顶灯、透气格栅和嵌入屏做在视口上，横移车厢时不干扰读数。 */
@Composable
internal fun CabinCeiling(p: CarriagePalette, inset: Dp, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = inset.toPx() * 1.34f
        val wall = p.wall
        val ink = Color(0xFF33271D)
        val light = if (p.dark) Color(0xFFE4BC86) else Color(0xFFFFFBE9)
        val glow = lerp(wall, Color(0xFFFFD494), if (p.dark) 0.16f else 0.28f + 0.47f * p.tunnel)
        drawRect(
            Brush.verticalGradient(
                0f to lerp(wall, ink, 0.30f), .06f to lerp(wall, ink, 0.11f),
                .32f to lerp(wall, ink, 0.15f), .42f to wall, .48f to light,
                .54f to glow, .72f to lerp(glow, wall, .5f), 1f to wall,
                endY = h,
            ),
        )
        val vent = Offset(w * .08f, h * .25f)
        val stop = Offset(w - vent.x, vent.y)
        val r = h * .07f
        drawLine(light.copy(.52f), vent.copy(y = vent.y + r * .23f), stop.copy(y = stop.y + r * .23f), r, StrokeCap.Round)
        drawLine(ink.copy(.46f), vent, stop, r, StrokeCap.Round)
        drawLine(
            ink.copy(.66f), vent, stop, r * .63f, pathEffect = PathEffect.dashPathEffect(
                floatArrayOf(.77.dp.toPx(), 1.2.dp.toPx()),
            ),
        )
        drawLine(light, Offset(0f, h * .48f), Offset(w, h * .48f), .9.dp.toPx())
        for (x in listOf(0f, w)) {
            drawRect(
                Brush.radialGradient(
                    0f to ink.copy(.25f), .66f to ink.copy(.05f), 1f to Color.Transparent,
                    center = Offset(x, h * .38f), radius = h * 1.15f,
                ),
            )
        }
    }
}

@Composable
internal fun CabinDisplay(p: CarriagePalette, modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxWidth().drawWithCache {
            val white = if (p.dark) Color(0xFF999589) else Color(0xFFFFFCF2)
            val rim = Brush.verticalGradient(
                0f to white, .18f to p.wall, .78f to p.wall, 1f to lerp(p.wall, Color.Black, .19f),
            )
            val cut = Brush.verticalGradient(
                0f to lerp(p.wall, Color.Black, .38f), .32f to p.wall, 1f to white,
            )
            val px = 1.dp.toPx()
            val radius = 24.dp.toPx()
            val shade = Color(0xFF442B18)
            onDrawBehind {
                for (i in 1..4) {
                    val b = px * .65f * i
                    drawRoundRect(
                        shade.copy(.030f), Offset(-b, px - b * .42f),
                        Size(size.width + 2 * b, size.height + 2 * b), CornerRadius(radius + b),
                    )
                }
                drawRoundRect(rim, cornerRadius = CornerRadius(radius))
                drawRoundRect(cut, Offset(px, px), Size(size.width - 2 * px, size.height - 2 * px), CornerRadius(radius - px))
            }
        }.padding(2.5.dp).clip(RoundedCornerShape(21.5.dp)).drawWithCache {
            val shadow = Brush.verticalGradient(
                0f to Color(0x302F1E10), .1f to Color(0x082F1E10),
                .26f to Color.Transparent, 1f to Color.Transparent,
            )
            val line = Stroke(1.dp.toPx())
            onDrawWithContent {
                drawContent()
                drawRect(shadow)
                drawRoundRect(Color(0x282F1E10), cornerRadius = CornerRadius(21.5.dp.toPx()), style = line)
            }
        },
    ) { content() }
}
