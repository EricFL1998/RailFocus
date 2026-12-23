package com.hsr.railfocus.ui.components.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.hsr.railfocus.domain.model.WeatherCondition
import kotlin.math.sin
import kotlin.random.Random

private enum class SnowStyle(val count: Int, val fall: Float, val wind: Float, val shade: Float) {
    Light(60, 0.78f, 7f, 0.11f),
    Moderate(84, 1f, 14f, 0.12f),
    Heavy(114, 1.12f, 28f, 0.13f),
    Storm(148, 1.35f, 62f, 0.17f),
    Wet(35, 1.55f, 14f, 0f),
}

private data class Flake(
    val x: Float,
    val y: Float,
    val depth: Float,
    val phase: Float,
    val sway: Float,
    val speed: Float,
)

@Composable
internal fun SnowCanvas(condition: WeatherCondition, isDarkSurface: Boolean) {
    val style = when (condition) {
        WeatherCondition.LIGHT_SNOW -> SnowStyle.Light
        WeatherCondition.MODERATE_SNOW -> SnowStyle.Moderate
        WeatherCondition.HEAVY_SNOW -> SnowStyle.Heavy
        WeatherCondition.STORM_SNOW -> SnowStyle.Storm
        WeatherCondition.SLEET -> SnowStyle.Wet
        else -> return
    }
    val clock = rememberAtmosphericTime(targetFps = 30)
    val flakes = remember(style) {
        val random = Random(2026)
        List(style.count) { i ->
            val depth = if (i % 4 == 0) 0.78f + random.nextFloat() * 0.22f else random.nextFloat() * 0.88f
            Flake(
                x = (i + random.nextFloat()) / style.count,
                y = random.nextFloat(),
                depth = depth,
                phase = random.nextFloat() * 6.28f,
                sway = (4f + 10f * depth) * if (style == SnowStyle.Wet) 0.30f else 1f,
                speed = (32f + 55f * depth + random.nextFloat() * 12f) * style.fall,
            )
        }
    }
    val sky = remember(isDarkSurface) {
        val tint = if (isDarkSurface) Color(0xFFAABAC8) else Color(0xFF52667B)
        Brush.verticalGradient(listOf(tint, tint.copy(alpha = 0.50f), tint.copy(alpha = 0f)))
    }
    val shadow = remember { featheredBrush(Color(0xFF45515A)) }
    val snow = remember {
        Brush.radialGradient(
            0f to Color.White,
            0.48f to Color.White.copy(alpha = 0.96f),
            0.78f to Color.White.copy(alpha = 0.46f),
            1f to Color.White.copy(alpha = 0f),
            center = Offset.Zero,
            radius = BASE_RADIUS,
        )
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = clock.value
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        if (style.shade > 0f) {
            drawRect(sky, alpha = style.shade * if (isDarkSurface) 0.76f else 1.45f)
        }
        val margin = 22f * density
        val span = w + 2f * margin
        val drift = style.wind * (t + 0.38f * sin(t * 0.54f))
        for (flake in flakes) {
            val z = flake.depth
            val sway = flake.sway * sin(t * (0.72f + z * 0.48f) + flake.phase)
            val dx = (sway - drift * (0.62f + z * 0.60f)) * density
            val x = ((flake.x * span + dx) % span + span) % span - margin
            val fall = h + 16f * density
            val y = (flake.y * fall + t * flake.speed * density) % fall - 8f * density
            val radius = (1.15f + 2.75f * z * z) * density
            // 雪片轻微翻转。浅图只衬一层很淡的软边，不画投影或描边。
            val turn = sin(t * 1.4f + flake.phase)
            val alpha = (0.54f + z * 0.36f) * (0.94f + 0.06f * turn)
            val tilt = flake.phase * 57f + turn * 32f
            val rx = radius * (1.44f + turn * 0.14f)
            val ry = radius * (1.16f - turn * 0.18f)
            if (!isDarkSurface) {
                drawFeatheredLight(shadow, x, y + 0.72f * density, rx * 2f, ry * 1.9f, alpha * 0.52f, tilt)
            }
            drawFeatheredLight(snow, x, y, rx, ry, alpha * if (isDarkSurface) 0.70f else 1f, tilt)
        }
    }
}
