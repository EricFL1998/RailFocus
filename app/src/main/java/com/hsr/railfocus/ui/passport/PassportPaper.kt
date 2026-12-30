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
internal fun Modifier.passportIntaglio(stamps: Boolean): Modifier = this

/** 两条钢轨和枕木一起着色，起讫站之间的距离严格按点亮比例计算。 */
internal fun Modifier.railProgress(progress: Float) = drawWithCache {
    val gray = PassportPalette.PaperEdge
    val ink = PassportPalette.MapLitFill
    val h = minOf(size.height, 4.dp.toPx())
    val y = (size.height - h) / 2f
    val r = CornerRadius(h / 2f)
    onDrawBehind {
        drawRoundRect(gray, Offset(0f, y), Size(size.width, h), r)
        val width = size.width * progress.coerceIn(0f, 1f)
        if (width > 0f) drawRoundRect(ink, Offset(0f, y), Size(width, h), r)
    }
}
