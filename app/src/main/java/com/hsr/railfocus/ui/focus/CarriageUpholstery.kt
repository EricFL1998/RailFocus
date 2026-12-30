package com.hsr.railfocus.ui.focus

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb

/**
 * 复用一套单位长度的明暗蒙版。轮廓用模型原本的四边形和圆角，避免倒角高光
 * 在车厢转动时飘出去。颜色来自原模型，不用为每种涂装、隧道亮度重建着色器。
 */
internal enum class CabinFinish(colors: IntArray, stops: FloatArray, private val across: Boolean = false) {
    CUSHION(
        intArrayOf(0x69FFF7D8, 0x23FFFDDC, 0x00FFFFE8, 0x161E2C18, 0x64202F16),
        floatArrayOf(0f, 0.13f, 0.38f, 0.70f, 1f),
    ),
    BACK(
        intArrayOf(0x581C2819, 0x111D271C, 0x00FFF6CD, 0x3CFFF7D9, 0x2C233314),
        floatArrayOf(0f, 0.26f, 0.56f, 0.90f, 1f), across = true,
    ),
    BASE(
        intArrayOf(0x79192615, 0x151F2A1B, 0x0D152310, 0x64141E11),
        floatArrayOf(0f, 0.32f, 0.72f, 1f),
    ),
    ENAMEL(
        intArrayOf(0x6EFFF9EB, 0x24FFF5DE, 0x00FFFCF0, 0x120E1E32, 0x530E1624),
        floatArrayOf(0f, 0.10f, 0.29f, 0.68f, 1f),
    );

    private val light = LinearGradient(
        0f, 0f, if (across) 1f else 0f, if (across) 0f else 1f, colors, stops, Shader.TileMode.CLAMP,
    )

    fun draw(
        canvas: Canvas, path: Path, paint: Paint,
        a: Offset, b: Offset, c: Offset, d: Offset, color: Color,
    ) {
        val stroke = paint.strokeWidth
        val x = minOf(minOf(a.x, b.x), minOf(c.x, d.x)) - stroke * 0.5f
        val y = minOf(minOf(a.y, b.y), minOf(c.y, d.y)) - stroke * 0.5f
        val span = if (across) maxOf(maxOf(a.x, b.x), maxOf(c.x, d.x)) - x + stroke * 0.5f
            else maxOf(maxOf(a.y, b.y), maxOf(c.y, d.y)) - y + stroke * 0.5f
        if (span <= 0f) return
        // 等比变换保留原圆角半径。明暗沿屏幕光源方向，机身转动时反光会自然移动。
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(span, span)
        paint.strokeWidth = stroke / span
        path.rewind()
        path.moveTo((a.x - x) / span, (a.y - y) / span)
        path.lineTo((b.x - x) / span, (b.y - y) / span)
        path.lineTo((c.x - x) / span, (c.y - y) / span)
        path.lineTo((d.x - x) / span, (d.y - y) / span)
        path.close()
        paint.color = color.toArgb()
        canvas.drawPath(path, paint)
        paint.shader = light
        canvas.drawPath(path, paint)
        paint.shader = null
        paint.strokeWidth = stroke
        canvas.restore()
    }
}

private val contact = Brush.radialGradient(
    0f to Color(0xA9151411), 0.53f to Color(0x6116120F), 1f to Color(0x0016120F),
    center = Offset.Zero, radius = 1f,
)

/** 地毯上座脚和轮子的接触阴影，随地面一同投影。 */
internal fun DrawScope.contactShadow(x: Float, z: Float, rx: Float, rz: Float, opacity: Float = 1f) {
    translate(x, z) {
        scale(rx, rz, Offset.Zero) { drawCircle(contact, 1f, Offset.Zero, alpha = opacity) }
    }
}
