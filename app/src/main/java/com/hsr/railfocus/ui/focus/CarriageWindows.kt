package com.hsr.railfocus.ui.focus

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.domain.model.WindowLandscape
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailColors
import kotlin.math.sin
import kotlin.random.Random

/** 天色由行程所在地决定。深色主题只降低白天窗景的亮度。 */
internal data class WindowScenery(
    val weather: WeatherCondition,
    val night: Boolean,
    private val darkTheme: Boolean,
    val zodiac: SpringZodiac? = null,
    val leftward: Boolean = false,
) {
    val springFestival get() = zodiac != null
    val clear = weather == WeatherCondition.CLEAR
    val cloudy = weather == WeatherCondition.CLOUDY
    val thunder = weather == WeatherCondition.THUNDER_SHOWER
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
    val mist = when (weather) {
        WeatherCondition.LIGHT_FOG, WeatherCondition.LIGHT_HAZE -> 0.38f
        WeatherCondition.MODERATE_FOG, WeatherCondition.MODERATE_HAZE, WeatherCondition.DUST -> 0.62f
        WeatherCondition.HEAVY_FOG, WeatherCondition.HEAVY_HAZE, WeatherCondition.SAND -> 0.85f
        else -> 0f
    }
    val lowClouds = weather == WeatherCondition.OVERCAST || rain > 0 || snow > 0
    fun tone(day: Color, dusk: Color) = when {
        night -> dusk
        darkTheme -> lerp(day, dusk, 0.30f)
        else -> day
    }

    val sky = when {
        thunder -> tone(Color(0xFF687C99), Color(0xFF22253E))
        rain > 0 -> lerp(
            tone(Color(0xFFA5BFCC), Color(0xFF21394C)),
            tone(Color(0xFF6D899D), Color(0xFF102234)), (rain - 1) / 3f,
        )
        snow > 0 -> lerp(
            tone(Color(0xFFABC5D4), Color(0xFF22364B)),
            tone(Color(0xFF879FB1), Color(0xFF32475A)), (snow - 1) / 3f,
        )
        lowClouds -> tone(Color(0xFFB6C6CB), Color(0xFF26343C))
        weather == WeatherCondition.SAND -> tone(Color(0xFFD3AB74), Color(0xFF634933))
        weather == WeatherCondition.DUST -> tone(Color(0xFFDAC6A5), Color(0xFF493E33))
        mist > 0f -> when (weather) {
            WeatherCondition.LIGHT_FOG, WeatherCondition.MODERATE_FOG, WeatherCondition.HEAVY_FOG ->
                lerp(tone(Color(0xFFA6BFCB), Color(0xFF20363F)), tone(Color(0xFFDCE5E6), Color(0xFF50616B)), mist)
            else -> lerp(tone(Color(0xFFC7CBC8), Color(0xFF302F32)), tone(Color(0xFFC3B198), Color(0xFF625648)), mist)
        }
        else -> tone(if (clear) RailColors.MapWaterDeep else RailColors.MapWater, RailColors.MapNightWater)
    }
    val horizon = lerp(
        sky, tone(RailColors.MapPark, RailColors.DarkSecondaryContainer),
        if (lowClouds) 0.30f else 0.54f * (1f - mist),
    )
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
    val lightBackground = sky.luminance() > 0.27f
    val rainInk = if (lightBackground) Color(0xFF375971) else Color(0xFFDAF2FF)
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
    platform: CarriagePlatform?,
    isRunning: Boolean,
    leftward: Boolean,
    track: WindowTrack? = remember { WindowTrack(listOf(WindowLandscape.MOUNTAINS)) },
    anchor: Float = 0f,
    zodiac: SpringZodiac? = null,
    firework: Int? = null,
) {
    val weatherPalette = remember(weather, isNight, darkTheme) {
        WindowScenery(weather ?: WeatherCondition.UNKNOWN, isNight, darkTheme)
    }
    val reduceMotion = LocalReduceMotion.current
    // 切换天气只改变窗外光色，两个过渡图层共用同一个停车位置。
    val phase = platform?.let { rememberPlatformPhase(it, isRunning, reduceMotion) }
    // 门玻璃、车窗和打开的门共用一幅全景。降水只在玻璃内，前景的乘客和气泡不受影响。
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val sx = size.width / cabin.width
            val sy = size.height / CABIN_HEIGHT
            val windows = Path().apply {
                addRoundRect(doorOpening(cabin.rearDoorX))
                addRoundRect(doorOpening(cabin.frontDoorX))
                for (x in cabin.windowStarts) {
                    addRoundRect(RoundRect(Rect(x, WINDOW_TOP, x + cabin.windowWidth(x), WINDOW_BOTTOM), CornerRadius(18f)))
                }
                transform(Matrix().apply { scale(sx, sy) })
            }
            onDrawWithContent { clipPath(windows) { this@onDrawWithContent.drawContent() } }
        },
    ) {
        // 天气只负责天色与降水，沿途各段地形都在同一卷轴上。
        Crossfade(weatherPalette, animationSpec = tween(if (reduceMotion) 0 else 680), label = "carriage_weather") { palette ->
            val sky = remember(palette, zodiac, leftward) {
                if (zodiac == null) palette else palette.copy(zodiac = zodiac, leftward = leftward)
            }
            CarriageCanvas(cabin) { drawSky(cabin, sky) }
            if (firework != null && sky.springFestival && !reduceMotion && sky.night &&
                sky.mist == 0f && sky.rain == 0 && sky.snow <= 1
            ) {
                FestivalFirework(firework, cabin, anchor, scroll, clock)
            }
            if (track != null) {
                for (depth in SceneryDepth.entries) {
                    WindowStrip(track.strip(depth), sky, cabin, anchor, tilt, travel, scroll, depth)
                }
            }
            if (sky.thunder && !reduceMotion) {
                CarriageCanvas(cabin) {
                    // 低频的云层漫反射，亮度平缓升降。
                    val pulse = ((clock() % 9_000L) - 1_200L) / 700f
                    if (pulse in -1f..1f) {
                        val glow = 1f - pulse * pulse
                        drawRect(
                            Color(0xFFE4E6FF), Offset(0f, WINDOW_TOP),
                            Size(cabin.width, WINDOW_BOTTOM - WINDOW_TOP), alpha = 0.22f * glow * glow,
                        )
                    }
                }
            }
            val precipitation: @Composable () -> Unit = {
                if (sky.rain > 0 || sky.snow > 0) Precipitation(sky, cabin, clock)
                // 洞壁从前方遮挡室外雨雪，进出隧道时能同时看到露天和洞内。
                if (track != null && track.passages.isNotEmpty()) {
                    Box(Modifier.fillMaxSize().outsideStation(phase)) {
                        WindowStrip(track.passages, sky, cabin, anchor, tilt, travel, scroll)
                    }
                }
            }
            if (platform != null && phase != null) {
                PlatformScenery(cabin, platform, phase, leftward, sky, precipitation)
            } else {
                precipitation()
            }
        }
    }
}

// 隧道口可能紧邻车站。洞壁与站厅共用同一条边界，避免洞内灯带盖住候车厅。
private fun Modifier.outsideStation(phase: State<Float>?): Modifier {
    if (phase == null) return this
    return drawWithContent {
        val offset = platformOffset(phase.value)
        when {
            offset <= -1f || offset >= 1f -> drawContent()
            offset > 0f -> clipRect(right = size.width * offset) { this@drawWithContent.drawContent() }
            offset < 0f -> clipRect(left = size.width * (1f + offset)) { this@drawWithContent.drawContent() }
        }
    }
}

private fun DrawScope.drawSky(cabin: CarriageLayout, sky: WindowScenery) {
    drawRect(
        Brush.verticalGradient(listOf(sky.sky, sky.horizon), startY = WINDOW_TOP, endY = 94f),
        Offset(0f, WINDOW_TOP), Size(cabin.width, WINDOW_BOTTOM - WINDOW_TOP),
    )
    val window = cabin.windowStarts[1]
    val lightX = window + minOf(79f, cabin.windowWidth(window) * 0.3f)
    if (sky.clear && !sky.night) {
        val center = Offset(lightX, WINDOW_TOP)
        drawCircle(
            Brush.radialGradient(listOf(Color(0x91FFF0BF), Color.Transparent), center, 115f),
            115f, center,
        )
    }
    if (sky.night && sky.clear) {
        translate(lightX, 45f) {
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
    if (sky.cloudy || sky.lowClouds) {
        val cloud = sky.light.copy(alpha = when {
            sky.night -> 0.16f
            sky.lowClouds -> 0.30f
            else -> 0.70f
        })
        val random = Random(145)
        for (x in cabin.windowStarts) {
            val left = x + 12f + random.nextFloat() * 32f
            val top = 43f + random.nextFloat() * 11f
            val width = 40f + random.nextFloat() * 24f
            panel(cloud, left, top, width, 5f, 2.5f)
            panel(cloud, left + width * 0.6f, top - 7f, width * 0.5f, 3f, 1.5f)
        }
    }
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
                val radius = 0.65f + z
                if (sky.lightBackground) {
                    drawCircle(Color(0xFF506C80), radius + 0.5f, Offset(x, y), alpha = 0.20f)
                }
                drawCircle(Color.White, radius, Offset(x, y), alpha = 0.56f + 0.40f * z)
            }
        }
    }
}
