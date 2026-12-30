package com.hsr.railfocus.ui.home.components

import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.util.Random
import kotlin.math.abs

/** 在同一光源下，不同表面只需切换各自的反射曲线。每个绘制节点独立持有矩阵。 */
private class ReflectionBand(vararg stops: Pair<Float, Color>) {
    private val shader = LinearGradient(
        -1f, 0f, 1f, 0f,
        IntArray(stops.size) { stops[it].second.toArgb() },
        FloatArray(stops.size) { stops[it].first },
        Shader.TileMode.CLAMP,
    )
    private val brush = ShaderBrush(shader)
    private val matrix = Matrix()
    private val values = FloatArray(9).apply { this[8] = 1f }

    fun project(center: Offset, slope: Float, halfWidth: Float): Brush {
        // 保持水平截面的宽度不随斜率改变。
        val dx = halfWidth / (1f + slope * slope)
        val dy = dx * slope
        values[0] = dx
        values[1] = -dy
        values[2] = center.x
        values[3] = dy
        values[4] = dx
        values[5] = center.y
        matrix.setValues(values)
        shader.setLocalMatrix(matrix)
        return brush
    }
}

/** 不规则的短拉丝叠加细颗粒。所有卡片共用一张小纹理，卡面转动时纹理留在原处。 */
private val brushedMetal by lazy {
    val random = Random(7810)
    val width = 384
    val height = 192
    var strand = 0
    val pixels = IntArray(width * height) { i ->
        if (i % width == 0 || random.nextInt(50) == 0) strand = random.nextInt(25) - 12
        val grain = strand + random.nextInt(15) - 7
        (abs(grain) shl 24) or (if (grain > 0) 0xFFFFFF else 0)
    }
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

internal fun preloadBrushedMetal() {
    brushedMetal.prepareToDraw()
}

private fun Size.railEngraving() = Path().apply {
    // 在右侧汇聚的细密刻线，避开左侧等级和下方说明。
    repeat(26) { index ->
        val t = index / 25f
        moveTo(width * (0.34f + t * 0.23f), height * 1.08f)
        cubicTo(
            width * (0.48f + t * 0.15f), height * (0.29f + t * 0.40f),
            width * (0.80f + t * 0.10f), height * (0.95f - t * 0.89f),
            width * 1.06f, height * (0.08f + t * 0.50f),
        )
    }
}

@Composable
internal fun Modifier.metalCardSurface(
    style: MetalCardStyle,
    reflection: () -> CardReflection,
): Modifier {
    val surface = LocalRestingMetal.current?.takeIf { it.style == style }?.image
    return drawWithCache {
        val rest = surface?.takeIf { it.width == size.width.toInt() && it.height == size.height.toInt() }
        val render by lazy(LazyThreadSafetyMode.NONE) { prepareMetal(size, style) }
        onDrawBehind {
            val light = reflection()
            if (rest != null && light == stationaryLight) drawImage(rest) else render(light)
        }
    }
}

private val stationaryLight = computeCardReflection(0f, 0f, 0f)

internal fun Density.prepareRestingMetal(size: Size, style: MetalCardStyle): DrawScope.() -> Unit {
    val render = prepareMetal(size, style)
    return { render(stationaryLight) }
}

private fun Density.prepareMetal(size: Size, style: MetalCardStyle): DrawScope.(CardReflection) -> Unit {
    val w = size.width
    val h = size.height
    val base = Brush.linearGradient(style.baseColors, Offset(w * 0.42f, 0f), Offset(w * 0.55f, h))
    val grain = ShaderBrush(ImageShader(brushedMetal, TileMode.Repeated, TileMode.Repeated))
    val light = style.sheenTint
    val glint = style.edgeHighlight
    val shade = style.edgeDark
    val softbox = ReflectionBand(
        0f to light.copy(0.09f), 0.08f to light.copy(0.45f), 0.13f to shade.copy(0.15f),
        0.23f to shade.copy(0.59f), 0.34f to light.copy(0.04f), 0.45f to light.copy(0.56f),
        0.50f to glint, 0.56f to light.copy(0.48f), 0.65f to light.copy(0f),
        0.73f to shade.copy(0.70f), 0.78f to shade.copy(0.56f), 0.87f to light.copy(0.30f),
        0.90f to light.copy(0.58f), 0.94f to light.copy(0.14f), 1f to shade.copy(0.26f),
    )
    val gleam = ReflectionBand(
        0f to light.copy(0f), 0.32f to light.copy(0.19f), 0.47f to glint.copy(0.56f),
        0.50f to Color.White, 0.52f to glint.copy(0.62f), 0.72f to light.copy(0.16f),
        1f to light.copy(0f),
    )
    val etching = size.railEngraving()
    val etchedStroke = Stroke(width = 0.48.dp.toPx())
    val engravedLight = ReflectionBand(
        0f to glint.copy(0.10f), 0.25f to light.copy(0.37f),
        0.50f to Color.White, 0.72f to light.copy(0.18f), 1f to glint.copy(0.55f),
    )
    // 正面的金属边保持连续，深色切面只画在倾斜后露出的侧边。
    val edge = lerp(style.edgeCore, glint, if (style.darkInk) 0.62f else 0.06f)
    val rim = ReflectionBand(
        0f to glint, 0.24f to edge, 0.44f to glint, 0.50f to Color.White,
        0.66f to edge, 0.88f to glint, 1f to edge,
    )
    // 描边内外缘都落在像素边界上，转角以外的四条边等宽。
    val rimStroke = Stroke(width = 0.9.dp.roundToPx().coerceAtLeast(1).toFloat())
    val inset = rimStroke.width / 2
    val rimRadius = CornerRadius(CardCornerRadius.toPx() - inset)
    val rimSize = Size(w - rimStroke.width, h - rimStroke.width)
    val sky = if (style.hasStarlight) {
        val random = Random(31)
        List(80) { Offset(w * random.nextFloat(), h * random.nextFloat() * 0.65f) }
            .filter { it.y < h * 0.25f || it.x > w * 0.51f }
    } else emptyList()

    return { r ->
        val source = Offset(w * r.center.x, h * r.center.y)
        val intensity = r.strength * 0.04f + r.grazing * 0.07f
        drawRect(base)
        drawRect(
            softbox.project(source, r.slope, w * 0.86f),
            alpha = (if (style.darkInk) 0.23f else 0.12f) + intensity,
        )
        drawRect(grain, alpha = 0.15f)
        drawRect(
            gleam.project(source, r.slope, w * (0.21f - 0.07f * r.grazing)),
            alpha = (if (style.darkInk) 0.08f else 0.035f) + intensity * 0.45f,
        )
        translate(top = etchedStroke.width) {
            drawPath(etching, shade, alpha = 0.13f, style = etchedStroke)
        }
        val engraving = engravedLight.project(source, r.slope, w * 0.52f)
        drawPath(etching, engraving, alpha = 0.26f, style = etchedStroke)
        sky.forEachIndexed { i, point ->
            drawCircle(engraving, (0.35f + i % 5 * 0.11f).dp.toPx(), point)
        }
        drawRoundRect(
            brush = rim.project(source, r.slope, w * 0.78f),
            topLeft = Offset(inset, inset), size = rimSize, cornerRadius = rimRadius,
            style = rimStroke,
        )
    }
}

internal fun Modifier.metalEdge(
    style: MetalCardStyle,
    reflection: () -> CardReflection,
) = drawWithCache {
    val bevel = ReflectionBand(
        0f to style.edgeDark, 0.20f to style.edgeCore, 0.34f to style.edgeDark,
        0.50f to style.edgeHighlight, 0.64f to style.edgeDark, 0.86f to style.edgeCore,
        1f to style.edgeDark,
    )
    onDrawBehind {
        val r = reflection()
        val source = Offset(size.width * r.center.x, size.height * r.center.y)
        drawRect(bevel.project(source, r.slope, size.width * 0.80f))
    }
}

/** 仅在字形内反射，光带采用与整个卡面相同的坐标系。 */
internal fun Modifier.foilStamp(
    style: MetalCardStyle,
    reflection: () -> CardReflection,
) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val margin = CardContentInset.toPx()
        val w = size.width + 2 * margin
        val h = w / CardAspectRatio
        val foil = ReflectionBand(
            0f to style.edgeHighlight.copy(0f), 0.35f to style.edgeHighlight.copy(0.25f),
            0.50f to Color.White, 0.65f to style.edgeHighlight.copy(0.25f),
            1f to style.edgeHighlight.copy(0f),
        )
        onDrawWithContent {
            drawContent()
            val r = reflection()
            val source = Offset(r.center.x * w - margin, (r.center.y - 0.4f) * h + size.height / 2)
            drawRect(
                foil.project(source, r.slope, w * 0.17f),
                alpha = if (style.darkInk) 0.22f else 0.48f,
                blendMode = BlendMode.SrcAtop,
            )
        }
    }
