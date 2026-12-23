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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class Air(val color: Color, val particleCount: Int, val speed: Float) {
    Fog(Color(0xFFCCDCE2), 0, 0f),
    Haze(Color(0xFFC4AA91), 10, 8f),
    Dust(Color(0xFFC89D71), 22, 24f),
    Sand(Color(0xFFCD9556), 36, 210f),
}

private data class Grain(val x: Float, val y: Float, val speed: Float, val depth: Float)

@Composable
internal fun MistAndDustCanvas(condition: WeatherCondition, isDarkSurface: Boolean) {
    val air = when (condition) {
        WeatherCondition.LIGHT_FOG, WeatherCondition.MODERATE_FOG, WeatherCondition.HEAVY_FOG -> Air.Fog
        WeatherCondition.LIGHT_HAZE, WeatherCondition.MODERATE_HAZE, WeatherCondition.HEAVY_HAZE -> Air.Haze
        WeatherCondition.DUST -> Air.Dust
        WeatherCondition.SAND -> Air.Sand
        else -> return
    }
    val strength = when (condition) {
        WeatherCondition.LIGHT_FOG, WeatherCondition.LIGHT_HAZE -> 0.60f
        WeatherCondition.MODERATE_FOG, WeatherCondition.MODERATE_HAZE, WeatherCondition.DUST -> 0.81f
        else -> 1f
    } * if (isDarkSurface) 0.60f else 1f
    val clock = rememberAtmosphericTime(targetFps = if (air == Air.Sand) 30 else 18)
    val wash = remember(air) {
        Brush.verticalGradient(
            0f to air.color,
            0.46f to air.color.copy(alpha = 0.36f),
            1f to air.color.copy(alpha = 0f),
        )
    }
    val mist = remember(air) {
        if (air == Air.Fog) featheredBrush(Color.White, air.color)
        else featheredBrush(air.color)
    }
    val grainColor = if (isDarkSurface) Color(0xFFE7CCA5) else Color(0xFF89603D)
    val streak = remember(grainColor) { featheredBrush(grainColor) }
    val grains = remember(air) {
        val random = Random(6421)
        List(air.particleCount) {
            Grain(
                x = random.nextFloat(),
                y = random.nextFloat(),
                speed = (0.54f + random.nextFloat() * 0.80f) * air.speed,
                depth = random.nextFloat(),
            )
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val t = clock.value
        drawRect(wash, size = size.copy(height = h * 0.78f), alpha = strength * 0.36f)

        // 冷雾分成几缕低缓的雾带，霾和沙尘则更均匀。用缓慢往复的位移避免宽雾带突然回绕。
        val fog = air == Air.Fog
        val frequency = if (air == Air.Sand) 0.36f else 0.085f
        val height = if (fog) minOf(h * 0.105f, 86f * density) else h * 0.22f
        for (i in 0..2) {
            val phase = i * 2.36f + t * frequency
            val x = (0.50f + sin(phase) * 0.38f) * w
            val y = (0.14f + i * 0.19f + 0.025f * cos(phase)) * h
            val opacity = (if (fog) 0.56f else 0.25f) * strength * (1f - 0.20f * i)
            drawFeatheredLight(mist, x, y, w * 0.78f, height, opacity, tilt = if (fog) -4f else 5f)
        }

        val span = w + 44f * density
        val gust = t + sin(t * 0.86f) * 0.24f
        for (grain in grains) {
            val x = (grain.x * span + grain.speed * density * gust) % span - 22f * density
            val slant = if (air == Air.Sand) 0.04f + grain.x * 0.10f else 0f
            val y = (0.06f + grain.y * 0.76f) * h + (x - w * 0.5f) * slant +
                6f * density * sin(t * 0.71f + grain.x * 6.28f)
            val alpha = (0.24f + grain.depth * 0.22f) * strength * (1f - grain.y * 0.46f)
            val radius = (0.65f + grain.depth * 0.72f) * density
            if (air == Air.Sand && grain.depth > 0.38f) {
                drawFeatheredLight(streak, x, y, grain.speed * density * 0.036f, radius, alpha, slant * 57f)
            } else {
                drawCircle(grainColor, radius, Offset(x, y), alpha)
            }
        }
    }
}
