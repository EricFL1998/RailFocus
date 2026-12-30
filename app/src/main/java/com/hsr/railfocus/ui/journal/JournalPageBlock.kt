package com.hsr.railfocus.ui.journal

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.components.drawLeather

// 纸面和书芯共用同一条装订线。书芯的厚度在书脊处逐渐收至零。
internal fun sheetInsets(unit: Dp) = PaddingValues(
    start = unit * 0.012f, end = unit * 0.029f, bottom = unit * 0.032f,
)

private val leafTones = listOf(
    1f to Color(0xFF8F704B), 0.93f to Color(0xFFD2BB92), 0.79f to Color(0xFFE6D4B2),
    0.72f to Color(0xFFBFAB89), 0.64f to Color(0xFFEFDFBF), 0.47f to Color(0xFFD1B995),
    0.40f to Color(0xFFE7D7B7), 0.32f to Color(0xFFF9ECCE), 0.20f to Color(0xFFC8B18E),
    0.14f to Color(0xFFE1D2B7), 0.06f to Color(0xFFB59C7A),
)

internal fun Modifier.journalPageBlock(
    unit: Dp,
    shape: Shape,
    leather: ImageBitmap,
    ribbonDrop: Dp,
    progress: State<Float>?,
) = drawWithCache {
    val board = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val u = unit.toPx()
    val insets = sheetInsets(unit)
    val left = insets.calculateLeftPadding(layoutDirection).roundToPx().toFloat()
    val right = size.width - insets.calculateRightPadding(layoutDirection).roundToPx()
    val bottom = size.height - insets.calculateBottomPadding().roundToPx()
    val radius = u * 0.067f
    val hinge = u * 0.02f
    val thickness = u * 0.020f
    val leaves = leafTones.map { (fraction, tint) ->
        val depth = thickness * fraction
        val x = right + depth
        val y = bottom + depth
        val join = left + hinge + depth * 1.9f
        val leaf = Path().apply {
            moveTo(left, hinge)
            quadraticTo(left, 0f, left + hinge, 0f)
            lineTo(x - radius, 0f)
            cubicTo(x - radius * 0.45f, 0f, x, radius * 0.45f, x, radius)
            lineTo(x, y - radius)
            cubicTo(x, y - radius * 0.45f, x - radius * 0.45f, y, x - radius, y)
            // 纸张在装订处略微受压，靠近书脊的几厘米有些起伏。
            val bend = depth * 0.075f
            lineTo(join + u * 0.17f, y)
            cubicTo(join + u * 0.09f, y, join + u * 0.05f, y - bend, join, y - bend)
            cubicTo(left + hinge * 0.48f, y - bend, left, bottom - hinge * 0.45f, left, bottom - hinge)
            close()
        }
        leaf to tint
    }
    val spine = Brush.horizontalGradient(
        0f to Color(0xFF0A201B), 0.09f to Color(0xFF346350), 0.22f to Color(0xFF0F3227),
        0.47f to Color(0xFF244B38), 0.65f to Color(0xFF0B2118), 1f to Color(0xFF173D2E),
        endX = u * 0.085f,
    )
    val welt = Brush.verticalGradient(
        0f to Color.Transparent, 0.55f to Color(0x66040F0A), 0.72f to Color(0x26C3CDB3),
        1f to Color(0xAE020C07), startY = bottom,
    )
    val bindingShade = Brush.horizontalGradient(
        0f to Color(0xB24B2D13), 0.32f to Color(0x50634727), 1f to Color.Transparent,
        startX = left, endX = left + u * 0.09f,
    )

    // 织带穿在纸层中间，随书芯缩放。斜裁自由端略偏向左侧。
    val width = minOf(u * 0.092f, 13.dp.toPx())
    val length = size.height - bottom + minOf(width * 1.2f, ribbonDrop.toPx())
    val origin = Offset(size.width - u * 0.21f - width / 2, bottom)
    val ribbon = Path().apply {
        moveTo(0f, 0f)
        lineTo(width, 0f)
        cubicTo(width * 1.05f, length * 0.32f, width * 0.97f, length * 0.62f, width * 0.77f, length)
        lineTo(-width * 0.19f, length - width * 0.30f)
        cubicTo(-width * 0.04f, length * 0.59f, width * 0.02f, length * 0.28f, 0f, 0f)
        close()
    }
    val silk = Brush.linearGradient(
        0f to Color(0xFF692127), 0.12f to Color(0xFFB94D42), 0.21f to Color(0xFF9B3031),
        0.57f to Color(0xFFAD3835), 0.83f to Color(0xFF8F272D), 0.94f to Color(0xFFBD5346),
        1f to Color(0xFF702022),
        start = Offset(-width * 0.13f, 0f), end = Offset(width * 1.03f, width * 0.13f),
    )
    val fold = Brush.linearGradient(
        0f to Color(0xEE240D08), 0.18f to Color(0x8F2D0908), 0.36f to Color(0x41FFCF93),
        0.55f to Color(0x43290D0B), 0.8f to Color.Transparent, 1f to Color(0x320D0205),
        end = Offset(-width * 0.16f, length),
    )
    val pitch = maxOf(1.8f, width / 15f)
    val weave = Path().apply {
        var y = -pitch
        while (y < length + width * 0.5f) {
            val center = width * (0.5f - 0.2f * y / length)
            moveTo(center - width * 0.75f, y - width * 0.34f)
            lineTo(center, y)
            lineTo(center + width * 0.75f, y - width * 0.34f)
            y += pitch
        }
    }
    // 纸面会覆盖中间区域，避免整本书的每一层都重复绘制同一块区域。
    onDrawBehind {
        clipRect(left + hinge, radius, right - radius, bottom - hinge, ClipOp.Difference) {
            clipPath(board) {
                drawRect(spine)
                drawLeather(leather, 0.85f)
                drawRect(welt)
                for (i in 0 until leaves.size - 3) drawPath(leaves[i].first, leaves[i].second)
                drawPath(leaves.first().first, bindingShade)
            }
            // 根部夹在书页中。向左展开时丝带稍慢半拍，落定前轻轻摆回。
            val t = progress?.value ?: 0f
            val swing = 86f * t * (1f - t) * (t - 0.62f)
            withTransform({
                translate(origin.x, origin.y)
                rotate(swing, Offset(width / 2f, 0f))
            }) {
                for (i in 1..4) {
                    translate(width * 0.034f * i, width * 0.025f * i) {
                        drawPath(ribbon, Color(0x210D0805))
                    }
                }
                drawPath(ribbon, silk)
                clipPath(ribbon) {
                    drawRect(fold, topLeft = Offset(-width, 0f))
                    drawPath(weave, Color(0x542E050F), style = Stroke(pitch * 0.38f))
                    translate(top = pitch * 0.46f) {
                        drawPath(weave, Color(0x38FFCB9F), style = Stroke(pitch * 0.31f))
                    }
                }
            }
            // 最上面几页压住织带的根部。
            for (i in leaves.size - 3 until leaves.size) drawPath(leaves[i].first, leaves[i].second)
        }
    }
}
