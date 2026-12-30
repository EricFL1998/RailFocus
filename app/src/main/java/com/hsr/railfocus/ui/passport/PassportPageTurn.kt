package com.hsr.railfocus.ui.passport

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.components.PageProjection
import com.hsr.railfocus.ui.components.drawPageShadow
import com.hsr.railfocus.ui.components.drawPaperSheen
import kotlin.math.abs
import kotlin.math.sqrt

/** 正反方向共用同一张硬纸页，progress 表示从当前页到目标页的进度。 */
internal class PassportPageTurn(val from: Int, val to: Int) {
    val leaf = minOf(from, to)
    val base = maxOf(from, to)
    var progress by mutableFloatStateOf(0f)

    // 外缘从左页 (-1) 经书脊 (0) 转到右页 (1)。左页大多在屏幕外，缩短这段行程。
    val projectedWidth: Float
        get() {
            val right = if (to > from) 1f - progress else progress
            val left = (1f - right / 0.4f).coerceAtLeast(0f)
            return right - left * left
        }

    suspend fun settle(commit: Boolean) {
        val target = if (commit) 1f else 0f
        val remaining = if (commit) 1f - progress else progress
        if (remaining <= 0f) return
        val tap = progress == 0f
        val easing = if (tap) CubicBezierEasing(0.33f, 0f, 0.55f, 1f)
        else CubicBezierEasing(0.2f, 0.48f, 0.28f, 1f)
        val duration = if (tap) 390 else 130 + (remaining * 190).toInt()
        animate(progress, target, animationSpec = tween(duration, easing = easing)) { value, _ ->
            progress = value
        }
    }
}

// 静止和翻动的纸背共用同一束光，停在左侧时暗部就在装订线上。
private fun paperBackBrush(edge: Float, spine: Float) = Brush.horizontalGradient(
    0f to Color(0xFFD6C6AB), 0.04f to Color(0xFFF9F1DF),
    0.55f to Color(0xFFF6EDDA), 0.84f to Color(0xFFFDF8EB),
    0.97f to Color(0xFFF2E9D6), 1f to Color(0xFFB6A280),
    startX = edge, endX = spine,
)

// 静止的左页和正在翻过书脊的纸背共用印版，翻完时不切换底纹。
private class PageBack(size: Size) {
    private val stock = paperBackBrush(size.width, 0f)
    private val watermark = securityRosette(size)
    private val line = Stroke(size.minDimension * 0.0018f)

    fun draw(scope: DrawScope, outline: Outline) = with(scope) {
        drawOutline(outline, stock)
        drawPath(watermark, PassportPalette.PaperWatermark, alpha = 0.16f, style = line)
    }
}

internal fun Modifier.passportPageBack() = drawWithCache {
    val back = PageBack(size)
    val outline = BookShape.createOutline(size, layoutDirection, this)
    onDrawBehind { back.draw(this, outline) }
}

/** 以装订线为轴投影整张硬纸。正反两面沿用同一组顶点，过中线时只露出纸的厚度。 */
internal fun Modifier.passportSheet(turn: PassportPageTurn?, firstPage: Boolean = false): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val outline = BookShape.createOutline(size, layoutDirection, this)
    val projection = PageProjection(size)
    val paper = Path().apply { addOutline(outline) }
    val paperThickness = 1.4.dp.toPx()
    val back = if (turn == null) null else PageBack(size)
    val lighting = Brush.horizontalGradient(
        0f to Color(0x50664727), 0.32f to Color(0x20664727), 0.8f to Color(0x18FFFCED),
        0.973f to Color(0x62FFFCEE), 1f to Color(0x3B71492A),
    )
    val spineWidth = 7.dp.toPx()
    val spine = Brush.horizontalGradient(
        listOf(
            PassportPalette.CoverDarkEdge,
            PassportPalette.CoverDeep,
            PassportPalette.PaperGutterShadow.copy(alpha = 0.55f),
        ),
        endX = spineWidth,
    )
    onDrawWithContent {
        val width = turn?.projectedWidth ?: 1f
        if (width >= 1f) {
            drawContent()
            if (firstPage) clipRect(right = spineWidth) { drawOutline(outline, spine) }
            return@onDrawWithContent
        }
        if (w <= 0f || h <= 0f) return@onDrawWithContent

        val lift = sqrt(1f - width * width)
        val edge = w * width
        val extension = h * 0.5f * (1f / (1f - 0.10f * lift) - 1f)
        val thickness = paperThickness * lift
        val shadowStart = edge.coerceAtLeast(0f)
        clipPath(paper) {
            drawPageShadow(shadowStart, w * (0.03f + 0.17f * lift), lift)
        }

        val edgeColor = Color(0xFFC6B18C)
        if (abs(edge) <= thickness) {
            drawRect(edgeColor, Offset(edge, -extension), Size(thickness, h + 2f * extension))
            return@onDrawWithContent
        }
        if (!projection.update(edge, extension)) return@onDrawWithContent

        val canvas = drawContext.canvas
        canvas.save()
        canvas.translate(thickness, 0f)
        canvas.nativeCanvas.concat(projection.matrix)
        drawOutline(outline, edgeColor)
        canvas.restore()

        canvas.save()
        canvas.nativeCanvas.concat(projection.matrix)
        if (width < 0f) {
            back?.draw(this, outline)
        } else {
            drawContent()
            if (firstPage) clipRect(right = spineWidth) { drawOutline(outline, spine) }
            // 越接近侧视，纸面反光越强，避免字迹被挤成一团。
            if (width < 0.28f) {
                drawOutline(outline, PassportPalette.PaperBase, alpha = 1f - width / 0.28f)
            }
        }
        drawOutline(outline, lighting, alpha = lift)
        clipPath(paper) { drawPaperSheen(abs(width), lift) }
        canvas.restore()
    }
}.graphicsLayer {
    shape = BookShape
    clip = true
}
