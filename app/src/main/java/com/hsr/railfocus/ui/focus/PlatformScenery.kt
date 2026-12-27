package com.hsr.railfocus.ui.focus

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.ui.theme.RailDarkColorScheme
import kotlin.math.abs

/** 远处城市、候车区、近侧的檐口和站牌依次进窗，三层在停车点对齐。 */
@Composable
internal fun PlatformScenery(
    cabin: CarriageLayout,
    platform: CarriagePlatform,
    phase: State<Float>,
    leftward: Boolean,
    sky: WindowScenery,
    precipitation: @Composable () -> Unit,
) {
    val visible by remember(phase) { derivedStateOf { abs(phase.value) < 1f } }
    if (!visible) {
        precipitation()
        return
    }
    val colors = remember(sky) { PlatformColors(sky) }
    val scheme = if (sky.night) RailDarkColorScheme else MaterialTheme.colorScheme
    val furniture = remember(scheme) { CarriagePalette(scheme) }
    val lettering = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
            color = android.graphics.Color.WHITE
        }
    }
    StationLayer(cabin, phase, reach = 1f) {
        drawPlatformBackdrop(cabin.width, colors)
    }
    StationLayer(cabin, phase, reach = 0.92f) {
        drawPlatformShelter(cabin, colors, leftward)
        drawWaitingArea(cabin, sky, furniture, platform.signSeed)
    }
    // 雨雪落在站厅和雨棚之间，不扫过站名。
    precipitation()
    StationLayer(cabin, phase, reach = PLATFORM_CANOPY_REACH) {
        drawPlatform(cabin.width, colors)
        drawStationSigns(cabin, colors, platform, lettering, leftward)
    }
}

@Composable
private fun StationLayer(
    cabin: CarriageLayout,
    phase: State<Float>,
    reach: Float,
    draw: DrawScope.() -> Unit,
) {
    Canvas(Modifier.fillMaxSize().graphicsLayer {
        val t = (phase.value / reach).coerceIn(-1f, 1f)
        translationX = size.width * platformOffset(t)
        clip = true
    }) {
        scale(size.width / cabin.width, size.height / CABIN_HEIGHT, Offset.Zero, draw)
    }
}

internal class PlatformColors(val sky: WindowScenery) {
    val night = sky.night
    val springFestival = sky.springFestival
    private val tint = when {
        sky.rain > 0 -> 0.18f + sky.rain * 0.055f
        sky.snow > 0 -> 0.21f
        sky.lowClouds -> 0.14f
        sky.cloudy -> 0.085f
        sky.weather == WeatherCondition.UNKNOWN -> 0.07f
        else -> sky.mist * 0.55f
    }

    fun surface(day: Color, dusk: Color) = lerp(sky.tone(day, dusk), sky.sky, tint)
    fun distant(day: Color, dusk: Color) = lerp(surface(day, dusk), sky.horizon, sky.mist * 0.65f)
    val shadow = surface(Color(0xFF554735), Color(0xFF111C32))
    val steel = surface(Color(0xFF777770), Color(0xFF525360))
    val rim = surface(Color(0xFFFFF9E7), Color(0xFFFFDCAA))
    val safety = surface(Color(0xFFFFD66F), Color(0xFFE3A049))
    val ceiling = surface(Color(0xFFE3A750), Color(0xFF66483B))
    val fascia = surface(Color(0xFFFFCA78), Color(0xFFAF7540))
    val column = surface(Color(0xFFFFF7DD), Color(0xFFFFDEA0))
    val glass = surface(Color(0xFF5A82AC), Color(0xFF58738A))
}

private fun DrawScope.drawPlatform(width: Float, c: PlatformColors) {
    // 一道连续安全线和浅色站台边缘，近景只保留必要的横向分区。
    val y = WINDOW_BOTTOM - 8f
    panel(c.safety, 0f, y, width, 4.4f)
    panel(c.rim.copy(alpha = 0.75f), 0f, y, width, 0.6f)
    panel(c.fascia, 0f, WINDOW_TOP, width, 7f)
    if (c.night) panel(c.rim, 0f, WINDOW_TOP + 6f, width, 1.3f)
}

private fun DrawScope.drawStationSigns(
    cabin: CarriageLayout,
    c: PlatformColors,
    platform: CarriagePlatform,
    lettering: Paint,
    leftward: Boolean,
) {
    if (platform.name.isBlank()) return
    val name = platform.name.removeSuffix("站").ifBlank { platform.name }
    // 线路库未提供全量拼音。只用已知站名，避免自动转写把多音字标错。
    val latin = when (name) {
        "南京南" -> "NANJINGNAN"
        "镇江南" -> "ZHENJIANGNAN"
        else -> null
    }
    lettering.textSize = 16f
    lettering.letterSpacing = if (name.length <= 3) 0.19f else 0.08f
    val measured = lettering.measureText(name).coerceAtLeast(1f)
    for ((i, x) in cabin.windowStarts.withIndex()) {
        val window = cabin.windowWidth(x)
        // 一屏能看完的车厢只挂一块站牌。可横滑的长车厢仍让每隔一扇窗都看得到站名。
        val showSign = if (cabin.fittedToScreen) i == cabin.windowStarts.size / 2 else i % 2 == 0
        if (!showSign) {
            if (c.springFestival) {
                val hook = x + window * 0.7f
                festivalLantern(hook, 49f, 14f, c.sky)
                festivalLantern(hook + 14f, 49f, 9f, c.sky)
            }
            continue
        }
        val signWidth = (measured + 34f).coerceIn(102f, 166f).coerceAtMost(window - 10f)
        val textWidth = minOf(measured, signWidth - 14f)
        lettering.textSize = 16f * textWidth / measured
        val margin = minOf(signWidth / 2f + 10f, window / 2f)
        val center = x + if (cabin.fittedToScreen) window / 2f else {
            signCenter(window, textWidth, platform.signSeed, i).coerceIn(margin, window - margin)
        }
        if (c.springFestival) {
            // 挂在雨棚下，选站牌留白较宽的一侧。窄窗放不下时留给站名。
            val lantern = if (center > x + window / 2f) x + 28f else x + window - 28f
            if (abs(lantern - center) > signWidth / 2f + 11f) {
                festivalLantern(lantern, 49f, 14f, c.sky)
                val small = if (lantern < center) lantern - 14f else lantern + 14f
                festivalLantern(small, 49f, 9f, c.sky)
            }
        }
        drawStationSign(center, signWidth, name, latin, lettering, leftward, c)
    }
}

private fun DrawScope.drawStationSign(
    center: Float,
    width: Float,
    name: String,
    latin: String?,
    paint: Paint,
    leftward: Boolean,
    c: PlatformColors,
) {
    val x = center - width / 2f
    val metal = lerp(c.steel, Color(0xFF1A2733), 0.68f)
    for (side in -1..1 step 2) {
        val hook = center + side * width * 0.33f
        panel(metal, hook - 1.05f, 36f, 2.1f, 14f)
        panel(c.rim.copy(alpha = 0.75f), hook - 0.64f, 36f, 0.58f, 14f)
        panel(c.steel, hook - 2.6f, 36f, 5.2f, 2f, 0.4f)
        panel(metal, hook - 2f, 45.5f, 4f, 3f, 0.4f)
    }
    // 窄金属边和箱底厚度。白字始终正读，不随返程方向翻转。
    panel(c.shadow.copy(alpha = 0.24f), x + 0.9f, 48.9f, width + 0.7f, 31.6f, 1.6f)
    panel(metal, x, 47f, width, 32.2f, 1.4f)
    panel(c.steel, x, 47f, width, 30.9f, 1.3f)
    val top = if (c.night) Color(0xFF164D7F) else Color(0xFF23649B)
    val bottom = if (c.night) Color(0xFF082C57) else Color(0xFF0A3D70)
    drawRoundRect(
        Brush.verticalGradient(listOf(top, lerp(top, bottom, 0.62f), bottom), 47.6f, 77.6f),
        Offset(x + 0.65f, 47.65f), Size(width - 1.3f, 29.6f), CornerRadius(0.9f),
    )
    panel(c.rim.copy(alpha = 0.56f), x + 1f, 47.15f, width - 2f, 0.4f)
    val baseline = (if (latin == null) 62.3f else 57.5f) - (paint.ascent() + paint.descent()) * 0.5f
    scale(if (leftward) -1f else 1f, 1f, Offset(center, 62f)) {
        val canvas = drawContext.canvas.nativeCanvas
        canvas.drawText(name, center, baseline, paint)
        if (latin != null) {
            val sub = Paint(paint).apply {
                textSize = 6.25f
                letterSpacing = 0.13f
                color = 0xFFE5F3FF.toInt()
            }
            canvas.drawText(latin, center, 72.8f, sub)
        }
    }
}
