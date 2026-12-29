package com.hsr.railfocus.ui.components.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap

internal fun isDarkMapTheme(background: Color): Boolean {
    val argb = background.toArgb()
    val r = (argb shr 16) and 0xff
    val g = (argb shr 8) and 0xff
    val b = argb and 0xff
    return (r * 0.299 + g * 0.587 + b * 0.114) < 128
}

/**
 * 绘制 Material 3 Expressive 终点信标：柔和外圈光晕 + 双描边圆润水滴 + 中心亮白高光点
 */
internal fun createExpressiveDestinationBitmap(
    context: android.content.Context,
    primaryArgb: Int,
    onPrimaryArgb: Int,
    haloSurfaceArgb: Int,
): Bitmap {
    val d = context.resources.displayMetrics.density
    val w = (40f * d).toInt()
    val h = (46f * d).toInt()
    val bitmap = createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        density = context.resources.displayMetrics.densityDpi
    }
    val canvas = Canvas(bitmap)
    val cx = w / 2f
    val tipY = h - 7f * d
    val headCy = 16f * d
    val headR = 11.5f * d

    // 底部柔和落地光晕
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.RadialGradient(
            cx, tipY, 13f * d,
            intArrayOf((primaryArgb and 0x00FFFFFF) or 0x55000000, primaryArgb and 0x00FFFFFF),
            floatArrayOf(0f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
    }
    canvas.drawCircle(cx, tipY, 13f * d, haloPaint)

    // 圆润水滴轮廓 Path
    val pinPath = android.graphics.Path().apply {
        moveTo(cx, tipY)
        cubicTo(cx - headR * 0.65f, headCy + headR * 0.95f, cx - headR, headCy + headR * 0.4f, cx - headR, headCy)
        arcTo(RectF(cx - headR, headCy - headR, cx + headR, headCy + headR), 180f, 180f, false)
        cubicTo(cx + headR, headCy + headR * 0.4f, cx + headR * 0.65f, headCy + headR * 0.95f, cx, tipY)
        close()
    }

    // 投影
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x42000000
        maskFilter = android.graphics.BlurMaskFilter(3f * d, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    canvas.save()
    canvas.translate(0f, 1.5f * d)
    canvas.drawPath(pinPath, shadowPaint)
    canvas.restore()

    // 外层对比描边
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = haloSurfaceArgb
        style = Paint.Style.STROKE
        strokeWidth = 3f * d
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(pinPath, borderPaint)

    // 主体填充
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryArgb }
    canvas.drawPath(pinPath, fillPaint)

    // 内部圆心高光点
    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = onPrimaryArgb }
    canvas.drawCircle(cx, headCy, 4.5f * d, corePaint)
    return bitmap
}

/**
 * 绘制 Material 3 Expressive 动态列车导航圆盘：外层微光 + 悬浮白底盾牌 + 品牌主色流线动车箭头
 */
internal fun createExpressiveTrainPuckBitmap(
    context: android.content.Context,
    primaryArgb: Int,
    shieldSurfaceArgb: Int,
): Bitmap {
    val d = context.resources.displayMetrics.density
    val sizePx = (40f * d).toInt()
    val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
        density = context.resources.displayMetrics.densityDpi
    }
    val canvas = Canvas(bitmap)
    val c = sizePx / 2f

    // 1. 柔和外围脉冲感辉光
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.RadialGradient(
            c, c, c,
            intArrayOf((primaryArgb and 0x00FFFFFF) or 0x48000000, primaryArgb and 0x00FFFFFF),
            floatArrayOf(0.45f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
    }
    canvas.drawCircle(c, c, c, glowPaint)

    val puckR = 13f * d
    // 2. 弥散阴影
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x3D000000
        maskFilter = android.graphics.BlurMaskFilter(2.5f * d, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    canvas.drawCircle(c, c + 1.2f * d, puckR, shadowPaint)

    // 3. 悬浮圆盘底盾 + 主题色细环
    val shieldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shieldSurfaceArgb }
    canvas.drawCircle(c, c, puckR, shieldPaint)
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryArgb
        style = Paint.Style.STROKE
        strokeWidth = 2f * d
    }
    canvas.drawCircle(c, c, puckR - 1f * d, ringPaint)

    // 4. 朝北（0°）的流线高铁导航箭头，由地图按真实铁路切线实时旋转
    val arrowPath = android.graphics.Path().apply {
        moveTo(c, c - 7.5f * d)
        lineTo(c + 6f * d, c + 5.8f * d)
        lineTo(c, c + 2.6f * d)
        lineTo(c - 6f * d, c + 5.8f * d)
        close()
    }
    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryArgb
        style = Paint.Style.FILL
    }
    canvas.drawPath(arrowPath, arrowPaint)
    return bitmap
}

internal fun createPillBitmap(
    context: android.content.Context,
    text: String,
    backgroundColor: Int,
    textColor: Int,
    dotColor: Int,
    borderColor: Int?,
): Bitmap {
    val density = context.resources.displayMetrics.density
    val textPaint = Paint(
        Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
    ).apply {
        textSize = 12.5f * density
        color = textColor
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    val dotSize = (6.5f * density).toInt()
    val dotGap = (6.5f * density).toInt()
    val paddingX = (12.5f * density).toInt()
    val paddingY = (7f * density).toInt()
    val textBounds = Rect()
    textPaint.getTextBounds(text, 0, text.length, textBounds)
    val pillWidth = textBounds.width() + paddingX * 2 + dotSize + dotGap
    val pillHeight = maxOf(textBounds.height(), dotSize) + paddingY * 2
    val pointerHeight = (5f * density).toInt()
    val shadowPad = kotlin.math.ceil(4f * density).toInt()
    val width = pillWidth + shadowPad * 2
    val height = pillHeight + pointerHeight + shadowPad * 2
    val cornerRadius = pillHeight / 2f
    val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        // 显式对齐当前 DisplayMetrics DPI，避免自定义显示缩放设备上二次拉伸导致站名模糊/锯齿
        this.density = context.resources.displayMetrics.densityDpi
    }
    val canvas = Canvas(bitmap)

    val left = shadowPad.toFloat()
    val top = shadowPad.toFloat() * 0.6f
    val rect = RectF(left, top, left + pillWidth, top + pillHeight)
    val cx = rect.centerX()

    // 底部圆润指示小尖
    val pointerPath = android.graphics.Path().apply {
        moveTo(cx - 5.5f * density, rect.bottom - 1f * density)
        quadTo(cx, rect.bottom + pointerHeight + 1f * density, cx + 5.5f * density, rect.bottom - 1f * density)
        close()
    }

    // 柔和弥散阴影
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x36000000
        maskFilter = android.graphics.BlurMaskFilter(3f * density, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    val shadowRect = RectF(rect.left, rect.top + 1.8f * density, rect.right, rect.bottom + 1.8f * density)
    canvas.drawRoundRect(shadowRect, cornerRadius, cornerRadius, shadowPaint)

    // 胶囊主体 + 底部指示尖
    val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = backgroundColor }
    canvas.drawPath(pointerPath, backgroundPaint)
    canvas.drawRoundRect(rect, cornerRadius, cornerRadius, backgroundPaint)

    borderColor?.let { color ->
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.style = Paint.Style.STROKE
            this.strokeWidth = 1.2f * density
        }
        val inset = borderPaint.strokeWidth / 2f
        val strokeRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
        canvas.drawRoundRect(strokeRect, cornerRadius, cornerRadius, borderPaint)
    }

    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = dotColor }
    val dotCx = rect.left + paddingX + dotSize / 2f
    val dotCy = rect.centerY()
    canvas.drawCircle(dotCx, dotCy, dotSize / 2f, dotPaint)

    val textX = rect.left + paddingX + dotSize + dotGap
    val textY = rect.centerY() - textBounds.exactCenterY()
    canvas.drawText(text, textX, textY, textPaint)
    return bitmap
}
