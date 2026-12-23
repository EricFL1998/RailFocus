package com.hsr.railfocus.ui.components.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.withTransform
import com.hsr.railfocus.domain.model.WeatherCondition
import kotlin.math.sin
import kotlin.random.Random

// 所有光影都在同一个局部坐标系中绘制。移动时只改变画布变换，复用渐变。
internal const val BASE_RADIUS = 100f

internal fun featheredBrush(core: Color, edge: Color = core): Brush =
    Brush.radialGradient(
        0f to core,
        0.38f to edge.copy(alpha = 0.68f),
        0.74f to edge.copy(alpha = 0.14f),
        1f to edge.copy(alpha = 0f),
        center = Offset.Zero,
        radius = BASE_RADIUS,
    )

// 只缩短 drawRect 会截断按整张画布计算的渐变。让笔刷在天幕下缘恰好淡到透明。
internal fun DrawScope.drawSkyWash(brush: Brush, heightFraction: Float, alpha: Float) {
    inset(left = 0f, top = 0f, right = 0f, bottom = size.height * (1f - heightFraction)) {
        drawRect(brush, alpha = alpha)
    }
}

internal fun DrawScope.drawFeatheredLight(
    brush: Brush,
    x: Float,
    y: Float,
    radiusX: Float,
    radiusY: Float,
    alpha: Float,
    tilt: Float = 0f,
) {
    withTransform({
        translate(x, y)
        if (tilt != 0f) rotate(tilt, pivot = Offset.Zero)
        scale(radiusX / BASE_RADIUS, radiusY / BASE_RADIUS, pivot = Offset.Zero)
    }) {
        drawCircle(brush, BASE_RADIUS, Offset.Zero, alpha)
    }
}

private data class Star(val x: Float, val y: Float, val radius: Float, val phase: Float)
private data class Cloud(val x: Float, val y: Float, val width: Float, val speed: Float)

private val clouds = listOf(
    Cloud(0.16f, 0.10f, 0.36f, 7.5f),
    Cloud(0.72f, 0.21f, 0.43f, 10f),
    Cloud(0.28f, 0.35f, 0.31f, 12f),
)

@Composable
internal fun SkyCanvas(condition: WeatherCondition, isNight: Boolean, isDarkSurface: Boolean) {
    val clear = condition == WeatherCondition.CLEAR
    val overcast = condition == WeatherCondition.OVERCAST
    val clock = rememberAtmosphericTime()
    val light = remember(isNight) {
        if (isNight) featheredBrush(Color(0xFFF1F5FA), Color(0xFFB4CADF))
        else featheredBrush(Color(0xFFFFFBE3), Color(0xFFFFD181))
    }
    val stars = remember(isNight, clear) {
        val random = Random(7079)
        List(if (!isNight) 0 else if (clear) 18 else 7) {
            Star(
                x = 0.04f + random.nextFloat() * 0.83f,
                y = 0.025f + random.nextFloat() * 0.26f,
                radius = 1.3f + random.nextFloat() * 1.5f,
                phase = random.nextFloat() * 6.28f,
            )
        }
    }
    val sky = remember(overcast, isDarkSurface) {
        val color = when {
            overcast && isDarkSurface -> Color(0xFF81929E)
            overcast -> Color(0xFF415360)
            else -> Color(0xFF172849)
        }
        Brush.verticalGradient(0f to color, 0.42f to color.copy(alpha = 0.35f), 1f to color.copy(alpha = 0f))
    }
    val cloudLight = remember(isDarkSurface, isNight, overcast) {
        featheredBrush(
            when {
                isDarkSurface -> Color(0xFFA9BBC8)
                overcast -> Color(0xFFEBEFF1)
                isNight -> Color(0xFFE8EDF6)
                else -> Color(0xFFFFFEF8)
            }
        )
    }
    val shadow = remember { featheredBrush(Color(0xFF48545C)) }

    Canvas(Modifier.fillMaxSize()) {
        val t = clock.value
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val pulse = sin(t * 0.38f)
        if (overcast || isNight) {
            val opacity = if (overcast) 0.29f else 0.23f
            drawSkyWash(
                sky,
                heightFraction = if (overcast) 0.68f else 0.43f,
                alpha = opacity * if (isDarkSurface) 0.60f else 1f,
            )
        }
        if (!overcast) {
            // 光源留在右上角，横屏也不让光束铺满地图。
            val reach = minOf(w * 0.72f, h * 0.46f)
            val intensity = (if (clear) 1f else 0.60f) * (if (isDarkSurface) 0.62f else 1f)
            val strength = if (isNight) 0.38f else 0.58f
            drawFeatheredLight(
                light, 0.92f * w, 0.01f * h, reach, reach * 0.88f,
                (strength + pulse * 0.028f) * intensity,
            )
            if (!isNight) {
                drawFeatheredLight(
                    light, 0.70f * w, reach * 0.38f, reach * 0.21f, reach * 1.20f,
                    0.13f * intensity, tilt = 38f + pulse * 1.4f,
                )
            }
            for (star in stars) {
                val r = star.radius * density
                val brightness = (0.47f + sin(t * 1.2f + star.phase) * 0.13f) * (1f - star.y * 2.7f)
                drawFeatheredLight(light, star.x * w, star.y * h, r, r, brightness)
            }
        }
        if (clear) return@Canvas

        // 淡云由受光云顶和低一层的云影组成。阴天压低云层，去掉直射光。
        for (cloud in clouds) {
            val rx = w * cloud.width * if (overcast) 1.55f else 1f
            val ry = minOf(rx * 0.30f, h * 0.092f)
            val speed = cloud.speed * density * if (overcast) 0.54f else 1f
            val x = (cloud.x * w + t * speed + rx) % (w + rx * 2f) - rx
            val y = h * (cloud.y + if (overcast) 0.04f else 0f) + ry * sin(t * 0.23f + cloud.speed) * 0.10f
            val opacity = (1f - cloud.y) * if (isDarkSurface) 0.26f else 0.56f
            if (!isDarkSurface) {
                val shade = if (overcast) 0.17f else 0.13f
                drawFeatheredLight(shadow, x, y + ry * 0.48f, rx, ry * 0.80f, shade)
            }
            drawFeatheredLight(cloudLight, x, y, rx, ry, opacity)
            drawFeatheredLight(cloudLight, x - rx * 0.17f, y - ry * 0.32f, rx * 0.56f, ry, opacity * 0.76f)
        }
    }
}
