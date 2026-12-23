package com.hsr.railfocus.ui.components.weather

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import com.hsr.railfocus.domain.model.WeatherCondition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** 雨势主要改变密度、落速和风向，避免靠加粗、增亮雨线表现大雨。 */
private enum class RainStyle(
    val count: Int,
    val speed: Float,
    val slope: Float,
    val shade: Float,
) {
    Drizzle(74, 0.79f, -0.24f, 0.14f),
    Steady(96, 0.94f, -0.27f, 0.16f),
    Heavy(118, 1.12f, -0.30f, 0.18f),
    Storm(142, 1.26f, -0.34f, 0.20f),
    Thunder(122, 1.15f, -0.32f, 0.19f),
    Sleet(40, 0.80f, -0.20f, 0.11f),
}

private class RainStreak(
    val x: Float,
    val y: Float,
    val speed: Float,
    val tilt: Float,
    val alpha: Float,
    val width: Float,
    val length: Float,
    val brush: Brush,
    val reflection: Brush?,
)

@Composable
internal fun RainCanvas(condition: WeatherCondition, isDarkSurface: Boolean) {
    val style = when (condition) {
        WeatherCondition.LIGHT_RAIN -> RainStyle.Drizzle
        WeatherCondition.MODERATE_RAIN -> RainStyle.Steady
        WeatherCondition.HEAVY_RAIN -> RainStyle.Heavy
        WeatherCondition.STORM_RAIN -> RainStyle.Storm
        WeatherCondition.THUNDER_SHOWER -> RainStyle.Thunder
        WeatherCondition.SLEET -> RainStyle.Sleet
        else -> return
    }
    val clock = rememberAtmosphericTime(targetFps = 60)
    val rain = remember(style, isDarkSurface) {
        Modifier.drawWithCache {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@drawWithCache onDrawBehind {}
            val areaScale = ((w / density) * (h / density) / (400f * 880f)).coerceIn(0.2f, 1.6f)
            val count = (style.count * areaScale).roundToInt()
            val random = Random(1013)
            // 水痕主要来自明暗反差，随底图亮度选灰阶。夜间浅色地图仍需暗部。
            val ink = if (isDarkSurface) Color(0xFFECECEC) else Color(0xFF383838)
            val veil = if (isDarkSurface) Color(0xFF969696) else Color(0xFF353535)
            val wash = Brush.verticalGradient(
                0f to veil,
                0.38f to veil.copy(alpha = 0.43f),
                1f to veil.copy(alpha = 0f),
                endY = h * 0.78f,
            )
            // 同一景深共用笔刷。尾端融入底图，靠近落点处略实，末端柔和收住。
            val lengths = FloatArray(5) { (18f + it * 5.25f) * style.speed * density }
            val brushes = lengths.map { length ->
                Brush.verticalGradient(
                    0f to ink.copy(alpha = 0f),
                    0.48f to ink.copy(alpha = 0.70f),
                    0.93f to ink,
                    1f to ink.copy(alpha = 0.25f),
                    endY = length,
                )
            }
            // 近景水滴一侧的窄反光，让灰色雨丝在路网密集处也能看清。
            val reflections = lengths.map { length ->
                Brush.verticalGradient(
                    0.32f to Color.White.copy(alpha = 0f),
                    0.86f to Color.White,
                    1f to Color.White.copy(alpha = 0f),
                    endY = length,
                )
            }
            val streaks = List(count) { i ->
                // 分散近景雨丝，静帧也能从地图路网中看出一致的落雨方向。
                val depth = if (i % 3 == 0) 0.80f + random.nextFloat() * 0.20f else random.nextFloat() * 0.88f
                val band = (depth * depth * lengths.size).toInt()
                RainStreak(
                    x = (i + random.nextFloat()) / count,
                    y = random.nextFloat(),
                    speed = (390f + depth * 490f + random.nextFloat() * 90f) * style.speed * density,
                    tilt = (random.nextFloat() - 0.5f) * 0.032f,
                    alpha = (0.30f + 0.27f * depth + 0.06f * random.nextFloat()) *
                        (if (isDarkSurface) 0.74f else 1f),
                    width = (0.96f + depth * 1.05f) * density,
                    length = lengths[band],
                    brush = brushes[band],
                    reflection = if (band >= 2 && !isDarkSurface) reflections[band] else null,
                )
            }
            val margin = lengths.last() * 0.30f
            val span = w + 2f * margin
            val distantLight = Brush.radialGradient(
                colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                center = Offset(w * 0.76f, -h * 0.05f),
                radius = w * 0.80f,
            )
            onDrawBehind {
                val t = clock.value
                drawRect(wash, alpha = style.shade * if (isDarkSurface) 0.42f else 1f)
                // 远雷只在上方云层留一次柔光，不照亮整张地图。
                if (style == RainStyle.Thunder) {
                    val phase = (t + 10f) % 19f
                    if (phase < 1f) {
                        val glow = sin(phase * PI.toFloat())
                        drawRect(distantLight, alpha = glow * glow * 0.09f)
                    }
                }

                // 位移取同一阵风的积分，雨丝倾角始终与运动方向一致。
                val gust = style.slope * 0.20f
                val wind = gust * sin(t * 0.72f)
                val drift = gust * (1f - cos(t * 0.72f)) / 0.72f
                for (drop in streaks) {
                    val slope = style.slope + drop.tilt
                    val dx = drop.speed * (slope * t + drift)
                    val x = ((drop.x * span + dx) % span + span) % span - margin
                    val fall = h + drop.length
                    val y = (drop.y * fall + drop.speed * t) % fall - drop.length
                    val end = Offset(drop.length * (slope + wind), drop.length)
                    translate(x, y) {
                        drawLine(
                            brush = drop.brush,
                            start = Offset.Zero,
                            end = end,
                            strokeWidth = drop.width,
                            alpha = drop.alpha,
                        )
                        drop.reflection?.let { highlight ->
                            val offset = Offset(drop.width * 0.72f, 0f)
                            drawLine(
                                brush = highlight,
                                start = offset,
                                end = end + offset,
                                strokeWidth = drop.width * 0.66f,
                                alpha = drop.alpha * 1.3f,
                            )
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.fillMaxSize().then(rain))
}
