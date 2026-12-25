package com.hsr.railfocus.ui.focus

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailColors
import kotlin.math.ceil
import kotlin.math.sin
import kotlin.random.Random

private const val SCENERY_WIDTH = 384f

/** 天色由行程所在地决定。深色主题只降低白天窗景的亮度。 */
private class WindowScenery(weather: WeatherCondition, val night: Boolean, private val darkTheme: Boolean) {
    val clear = weather == WeatherCondition.CLEAR
    val cloudy = weather == WeatherCondition.CLOUDY
    val rain = when (weather) {
        WeatherCondition.SLEET, WeatherCondition.LIGHT_RAIN -> 1
        WeatherCondition.MODERATE_RAIN -> 2
        WeatherCondition.HEAVY_RAIN, WeatherCondition.THUNDER_SHOWER -> 3
        WeatherCondition.STORM_RAIN -> 4
        else -> 0
    }
    val snow = when (weather) {
        WeatherCondition.SLEET, WeatherCondition.LIGHT_SNOW -> 1
        WeatherCondition.MODERATE_SNOW -> 2
        WeatherCondition.HEAVY_SNOW -> 3
        WeatherCondition.STORM_SNOW -> 4
        else -> 0
    }
    private val mist = when (weather) {
        WeatherCondition.LIGHT_FOG, WeatherCondition.LIGHT_HAZE -> 0.38f
        WeatherCondition.MODERATE_FOG, WeatherCondition.MODERATE_HAZE, WeatherCondition.DUST -> 0.62f
        WeatherCondition.HEAVY_FOG, WeatherCondition.HEAVY_HAZE, WeatherCondition.SAND -> 0.85f
        else -> 0f
    }
    val lowClouds = weather == WeatherCondition.OVERCAST || rain > 0 || snow > 0
    private fun tone(day: Color, dusk: Color) = when {
        night -> dusk
        darkTheme -> lerp(day, dusk, 0.40f)
        else -> day
    }

    val sky = when {
        rain > 0 -> tone(Color(0xFF90ADC0), Color(0xFF182E40))
        snow > 0 -> tone(Color(0xFFA6BFCE), Color(0xFF24384D))
        lowClouds -> tone(Color(0xFFB6C6CB), Color(0xFF26343C))
        weather == WeatherCondition.SAND || weather == WeatherCondition.DUST ->
            tone(Color(0xFFD9BB91), Color(0xFF493B31))
        mist > 0f -> when (weather) {
            WeatherCondition.LIGHT_FOG, WeatherCondition.MODERATE_FOG, WeatherCondition.HEAVY_FOG ->
                tone(Color(0xFFC8D8DF), Color(0xFF31424B))
            else -> tone(Color(0xFFD4CABB), Color(0xFF433F3C))
        }
        else -> tone(if (clear) RailColors.MapWaterDeep else RailColors.MapWater, RailColors.MapNightWater)
    }
    val horizon = lerp(sky, tone(RailColors.MapPark, RailColors.DarkSecondaryContainer), if (lowClouds) 0.32f else 0.54f)
    private val mountains = if (night) RailColors.DarkSecondary else RailColors.Secondary
    private val distance = when {
        snow > 0 -> 0.12f
        night -> if (lowClouds) 0.26f else 0.36f
        lowClouds -> 0.16f
        else -> 0.22f
    }
    val ridge = lerp(horizon, mountains, distance * (1f - mist))
    val hill = lerp(
        ridge, if (night || darkTheme) RailColors.DarkSurface else mountains,
        (if (night && snow == 0) 0.37f else 0.23f) * (1f - mist * 0.72f),
    )
    val light = tone(Color.White, RailColors.MapNightLabel)
    val rainInk = if (night || darkTheme) Color(0xFFDAF2FF) else Color(0xFFE7F7FF)
}

@Composable
internal fun CarriageWindows(
    cabin: CarriageLayout,
    weather: WeatherCondition?,
    isNight: Boolean,
    darkTheme: Boolean,
    tilt: () -> Offset,
    travel: () -> Float,
    scroll: () -> Float,
    clock: () -> Long,
) {
    val scene = remember(weather, isNight, darkTheme) {
        WindowScenery(weather ?: WeatherCondition.UNKNOWN, isNight, darkTheme)
    }
    val reduceMotion = LocalReduceMotion.current
    // 门玻璃、车窗和打开的门共用一幅全景。降水只在玻璃内，前景的乘客和气泡不受影响。
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val sx = size.width / cabin.width
            val sy = size.height / CABIN_HEIGHT
            val windows = Path().apply {
                addRoundRect(doorOpening)
                for (x in cabin.windowStarts) {
                    addRoundRect(RoundRect(Rect(x, WINDOW_TOP, x + cabin.windowWidth(x), WINDOW_BOTTOM), CornerRadius(18f)))
                }
                transform(Matrix().apply { scale(sx, sy) })
            }
            onDrawWithContent { clipPath(windows) { this@onDrawWithContent.drawContent() } }
        },
    ) {
        Crossfade(
            targetState = scene,
            animationSpec = tween(if (reduceMotion) 0 else 680),
            label = "carriage_weather",
        ) { sky ->
            CarriageCanvas(cabin) { drawSky(cabin, sky) }
            // 只缓存单段山坡，车厢加长时按需平铺，平移不触发路径重绘。
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val unit = maxWidth / cabin.width
                for (speed in 1..2) {
                    repeat(ceil(cabin.width / SCENERY_WIDTH).toInt() + 1) { tile ->
                        Canvas(
                            Modifier.fillMaxHeight().width(unit * (SCENERY_WIDTH + 1f)).graphicsLayer {
                                val offset = tilt()
                                val phase = scroll() * speed + (offset.x * 0.025f - travel() * 0.28f / SCENERY_WIDTH) / speed
                                translationX = unit.toPx() * SCENERY_WIDTH * (tile - phase.mod(1f))
                                translationY = -offset.y * unit.toPx() * (7f / speed)
                            },
                        ) {
                            scale(unit.toPx(), unit.toPx(), Offset.Zero) {
                                drawHills(sky, near = speed == 2)
                            }
                        }
                    }
                }
            }
            if (sky.rain > 0 || sky.snow > 0) {
                Precipitation(sky, cabin, clock)
            }
        }
    }
}

private fun DrawScope.drawSky(cabin: CarriageLayout, sky: WindowScenery) {
    drawRect(
        Brush.verticalGradient(listOf(sky.sky, sky.horizon), startY = WINDOW_TOP, endY = 94f),
        Offset(0f, WINDOW_TOP), Size(cabin.width, WINDOW_BOTTOM - WINDOW_TOP),
    )
    if (sky.night && sky.clear) {
        translate(cabin.windowStarts[1] + 79f, 45f) {
            drawPath(
                Path().apply {
                    moveTo(0f, 0f)
                    cubicTo(-11f, 2f, -5f, 18f, 6f, 9f)
                    cubicTo(0f, 10f, -3f, 5f, 0f, 0f)
                    close()
                },
                sky.light,
            )
        }
        val random = Random(73)
        for (x in cabin.windowStarts) {
            repeat(4) { i ->
                val star = Offset(x + 16f + i * 24f + random.nextFloat() * 9f, 41f + random.nextFloat() * 18f)
                drawCircle(sky.light, 0.5f + random.nextFloat() * 0.45f, star, alpha = 0.8f)
            }
        }
    }
    if (sky.cloudy || sky.lowClouds || sky.clear && !sky.night) {
        val cloud = sky.light.copy(alpha = when {
            sky.night -> 0.16f
            sky.lowClouds -> 0.30f
            else -> 0.70f
        })
        val random = Random(145)
        for ((index, x) in cabin.windowStarts.withIndex()) {
            if (sky.clear && index % 3 == 1) continue
            val left = x + 12f + random.nextFloat() * 32f
            val top = 43f + random.nextFloat() * 11f
            val width = (if (sky.clear) 18f else 40f) + random.nextFloat() * 24f
            panel(cloud, left, top, width, if (sky.clear) 3f else 5f, 2.5f)
            if (!sky.clear) panel(cloud, left + width * 0.6f, top - 7f, width * 0.5f, 3f, 1.5f)
        }
    }
}

private fun DrawScope.drawHills(sky: WindowScenery, near: Boolean) {
    // 首尾同高且切线水平，平移接缝处略作重叠。
    val y = if (near) 92f else 72f
    val path = Path().apply {
        moveTo(-0.5f, y)
        if (near) {
            cubicTo(44f, y, 57f, 74f, 96f, 74f)
            cubicTo(145f, 74f, 154f, 100f, 218f, 100f)
            cubicTo(274f, 100f, 276f, 78f, 316f, 78f)
            cubicTo(346f, 78f, 360f, y, SCENERY_WIDTH + 0.5f, y)
        } else {
            cubicTo(38f, y, 65f, 86f, 100f, 86f)
            cubicTo(148f, 86f, 154f, 57f, 195f, 57f)
            cubicTo(232f, 57f, 260f, 84f, 298f, 84f)
            cubicTo(333f, 84f, 352f, y, SCENERY_WIDTH + 0.5f, y)
        }
        lineTo(SCENERY_WIDTH + 0.5f, WINDOW_BOTTOM + 8f)
        lineTo(-0.5f, WINDOW_BOTTOM + 8f)
        close()
    }
    val color = if (near) sky.hill else sky.ridge
    if (sky.snow > 0 && sky.rain == 0) {
        translate(top = -sky.snow * if (near) 1.35f else 0.8f) {
            drawPath(path, lerp(color, sky.light, if (sky.night) 0.32f else 0.65f))
        }
    }
    drawPath(path, color)
}

private class Drop(random: Random) {
    val x = random.nextFloat()
    val y = random.nextFloat()
    val depth = random.nextFloat()
}

/** 与乘客共享帧时钟，停站时雨雪继续，减弱动效时保留静态天气。 */
@Composable
private fun Precipitation(sky: WindowScenery, cabin: CarriageLayout, clock: () -> Long) {
    val rainCount = if (sky.rain > 0) (cabin.windowStarts.size + 1) * (5 + sky.rain * 4) else 0
    val snowCount = if (sky.snow > 0) (cabin.windowStarts.size + 1) * (8 + sky.snow * 6) else 0
    val drops = remember(rainCount, snowCount) {
        val random = Random(421)
        List(rainCount + snowCount) { Drop(random) }
    }
    CarriageCanvas(cabin) {
        val seconds = clock() * 0.001f
        val span = cabin.width + 16f
        val fall = WINDOW_BOTTOM - WINDOW_TOP + 16f
        drops.forEachIndexed { i, drop ->
            val z = drop.depth
            val rain = i < rainCount
            val speed = if (rain) 120f + 105f * z + 21f * sky.rain else 18f + 23f * z + 3f * sky.snow
            val distance = seconds * speed
            val y = WINDOW_TOP - 12f + (drop.y * fall + distance) % fall
            val sway = if (rain) 0f else 4f * sin(seconds * 1.4f + i)
            val x = (drop.x * span - distance * 0.56f + sway).mod(span) - 8f
            if (rain) {
                val length = 4f + z * 5f
                drawLine(
                    sky.rainInk, Offset(x, y), Offset(x - length * 0.56f, y + length),
                    strokeWidth = 0.55f + 0.45f * z, cap = StrokeCap.Round, alpha = 0.30f + z * 0.40f,
                )
            } else {
                drawCircle(Color.White, 0.55f + z * 1.0f, Offset(x, y), alpha = 0.48f + 0.46f * z)
            }
        }
    }
}
