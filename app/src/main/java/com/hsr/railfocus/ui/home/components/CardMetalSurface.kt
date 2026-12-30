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

internal fun preloadBrushedMetal() = Unit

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
    // The membership identity remains tier-specific; a solid tonal surface is
    // deliberately independent of tilt. Spatial interaction comes from geometry.
    val base = style.baseColors[1]
    return { _ -> drawRect(base) }
}

internal fun Modifier.metalEdge(
    style: MetalCardStyle,
    reflection: () -> CardReflection,
) = drawWithCache {
    onDrawBehind { drawRect(style.edgeCore) }
}

/** Keep the tier's real lettering, never paint a metallic highlight over it. */
internal fun Modifier.foilStamp(
    style: MetalCardStyle,
    reflection: () -> CardReflection,
) = this
