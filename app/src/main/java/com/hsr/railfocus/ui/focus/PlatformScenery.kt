package com.hsr.railfocus.ui.focus

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.abs
import kotlin.math.ceil

/** 远侧候车厅先进入视野，随后是近侧雨棚和吊牌。两个图层都在车窗裁剪范围内。 */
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
    val lettering = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
            color = android.graphics.Color.WHITE
        }
    }
    StationLayer(cabin, phase, reach = 1f) {
        onPlatformGrid(cabin) { width -> drawWaitingHall(width, colors) }
        sky.zodiac?.let { zodiac ->
            // 固定在候车厅玻璃上，不跟着雨棚走。横屏只拉开间距，菱形和字面保持原比例。
            val stretch = cabin.pitch / SEAT_PITCH
            val width = SEATS_START + (cabin.width - SEATS_START) / stretch
            for (pane in 1 until (width / 36f).toInt() step 5) {
                val center = SEATS_START + (pane * 36f + 18f - SEATS_START) * stretch
                drawZodiacSeal(center, 89f, 24f, zodiac, sky.night, leftward)
            }
        }
    }
    // 雨雪落在站厅和雨棚之间，不扫过站名。
    precipitation()
    StationLayer(cabin, phase, reach = PLATFORM_CANOPY_REACH) {
        onPlatformGrid(cabin) { width -> drawPlatform(width, cabin.columnCount, colors) }
        drawStationSigns(cabin, colors, platform, lettering, leftward)
    }
}

// 两种朝向都用竖屏的站台坐标。横屏加宽座位间距时，三角撑、立柱、灯和站厅同步展开。
// 吊牌单独按窗宽定位，避免拉伸站名。
private inline fun DrawScope.onPlatformGrid(cabin: CarriageLayout, draw: DrawScope.(Float) -> Unit) {
    val stretch = cabin.pitch / SEAT_PITCH
    val width = SEATS_START + (cabin.width - SEATS_START) / stretch
    scale(stretch, 1f, Offset(SEATS_START, 0f)) { draw(width) }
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

private class PlatformColors(val sky: WindowScenery) {
    val night = sky.night
    val springFestival = sky.springFestival
    private val tint = when {
        sky.rain > 0 -> 0.18f + sky.rain * 0.055f
        sky.snow > 0 -> 0.21f
        sky.lowClouds -> 0.14f
        else -> sky.mist * 0.55f
    }

    private fun surface(day: Color, dusk: Color) = lerp(sky.tone(day, dusk), sky.sky, tint)

    val structure = surface(Color(0xFFD8E3E7), Color(0xFF56677A))
    val steel = surface(Color(0xFF8097A2), Color(0xFF35465C))
    val shadow = surface(Color(0xFF526B79), Color(0xFF1A273B))
    val glass = surface(Color(0xFFABC9CC), Color(0xFF22394F))
    val reflection = surface(Color(0xFFDFEFEF), Color(0xFF44627C))
    val upperGlass = lerp(sky.sky, reflection, when {
        sky.clear -> 0.08f
        sky.cloudy || sky.lowClouds -> 0.48f
        else -> 0.22f
    })
    val floor = surface(Color(0xFFD2DAD9), Color(0xFF495766))
    val safety = surface(Color(0xFFF6C65D), Color(0xFFDBAA51))
    val lamp = if (night) Color(0xFFFFEBBD) else Color(0xFFF9FFFA)
}

// 昼夜共用同一座候车大厅，玻璃幕墙和入口只随天气改变光色。
private fun DrawScope.drawWaitingHall(width: Float, c: PlatformColors) {
    // 上层玻璃幕墙接到雨棚，漫游在停靠时续接的风景从站厅尽头露出。
    panel(c.upperGlass, 0f, WINDOW_TOP, width, 59f - WINDOW_TOP)
    panel(c.steel, 0f, 59f, width, 52f)
    panel(c.structure, 0f, 58f, width, 3f)
    repeat(ceil(width / 36f).toInt()) { i ->
        val x = i * 36f
        panel(c.shadow, x, WINDOW_TOP, 2f, 59f - WINDOW_TOP)
        panel(c.reflection, x + 2f, 54f, 34f, 2f)
        panel(c.glass, x + 1f, 63f, 34f, 40f)
        panel(c.reflection, x + 1f, 64f, 34f, 9f)
        if (i % 5 == 2 || i % 5 == 3) {
            panel(c.shadow, x + 2f, 79f, 32f, 25f)
            panel(c.lamp.copy(alpha = 0.74f), x + 5f, 81f, 26f, 1.8f, 0.9f)
            panel(c.steel, x + 17f, 85f, 1.5f, 19f)
        } else {
            drawLine(c.reflection.copy(alpha = 0.42f), Offset(x + 28f, 74f), Offset(x + 9f, 102f), 6f)
        }
    }
    panel(c.steel, 0f, 74f, width, 2f)
    panel(c.structure, 0f, 101f, width, 4f)
    panel(c.floor, 0f, 104f, width, WINDOW_BOTTOM - 104f)
}

private fun DrawScope.drawPlatform(width: Float, columnCount: Int, c: PlatformColors) {
    // 近侧站台、白线和黄色盲道，延伸至两端车门。
    panel(c.floor, 0f, 104f, width, WINDOW_BOTTOM - 104f)
    panel(c.shadow.copy(alpha = 0.13f), 0f, 104f, width, 6f)
    repeat(ceil(width / 48f).toInt()) { i ->
        val x = i * 48f
        drawLine(c.steel.copy(alpha = 0.4f), Offset(x, 105f), Offset(x - 7f, 137f), 0.75f)
    }
    panel(c.lamp, 0f, 118f, width, 1.8f)
    panel(c.safety, 0f, 122f, width, 6f)
    repeat(ceil(width / 8f).toInt()) { i ->
        panel(c.shadow.copy(alpha = 0.20f), i * 8f, 123f, 1f, 4f)
    }
    panel(c.steel, 0f, 133f, width, 4f)
    panel(c.shadow, 0f, 31f, width, 12f)
    panel(c.structure, 0f, 32f, width, 4f)
    panel(c.steel, 0f, 41f, width, 3f)

    for (i in 0..columnCount) {
        val x = SEATS_START + i * SEAT_PITCH - 3f
        drawOval(c.shadow.copy(alpha = 0.20f), Offset(x - 13f, 107f), Size(32f, 5f))
        for (side in -1..1 step 2) {
            drawLine(c.steel, Offset(x + side * 22f, 42f), Offset(x, 61f), 4f)
            drawLine(c.structure, Offset(x + side * 21f, 41f), Offset(x, 59f), 2f)
        }
        panel(c.steel, x - 5f, 40f, 10f, 69f)
        panel(c.structure, x - 5f, 40f, 7f, 69f)
        panel(c.shadow, x - 6f, 99f, 12f, 11f, 1.2f)
        panel(c.steel, x - 5f, 78f, 10f, 4f)
        if (i == columnCount) continue
        val center = x + SEAT_PITCH * 0.5f
        if (c.night) {
            val light = Offset(center, 44f)
            drawCircle(
                Brush.radialGradient(listOf(c.lamp.copy(alpha = 0.25f), Color.Transparent), light, 48f),
                48f, light,
            )
        }
        panel(c.lamp, center - 16f, 41f, 32f, 2.8f, 1.4f)
    }
}

private fun DrawScope.drawStationSigns(
    cabin: CarriageLayout,
    c: PlatformColors,
    platform: CarriagePlatform,
    lettering: Paint,
    leftward: Boolean,
) {
    if (platform.name.isBlank()) return
    lettering.textSize = 15.5f
    val measured = lettering.measureText(platform.name).coerceAtLeast(1f)
    for ((i, x) in cabin.windowStarts.withIndex()) {
        val window = cabin.windowWidth(x)
        if (i % 2 != 0) {
            if (c.springFestival) {
                val hook = x + window * 0.7f
                festivalLantern(hook, 43f, 14f, c.sky)
                festivalLantern(hook + 14f, 43f, 9f, c.sky)
            }
            continue
        }
        val signWidth = (measured + 26f).coerceIn(76f, 140f).coerceAtMost(window - 8f)
        val textWidth = minOf(measured, signWidth - 10f)
        lettering.textSize = 15.5f * textWidth / measured
        val center = x + signCenter(window, textWidth, platform.signSeed, i)
        if (c.springFestival) {
            // 挂在雨棚下，选站牌留白较宽的一侧。窄窗放不下时留给站名。
            val lantern = if (center > x + window / 2f) x + 28f else x + window - 28f
            if (abs(lantern - center) > signWidth / 2f + 11f) {
                festivalLantern(lantern, 43f, 14f, c.sky)
                val small = if (lantern < center) lantern - 14f else lantern + 14f
                festivalLantern(small, 43f, 9f, c.sky)
            }
        }
        drawStationSign(center, signWidth, platform.name, lettering, leftward, c)
    }
}

private fun DrawScope.drawStationSign(
    center: Float,
    width: Float,
    name: String,
    paint: Paint,
    leftward: Boolean,
    c: PlatformColors,
) {
    val x = center - width / 2f
    for (side in -1..1 step 2) panel(c.shadow, center + side * width * 0.34f - 1f, 41f, 2f, 9f)
    panel(c.shadow.copy(alpha = 0.44f), x + 1.5f, 50.5f, width, 24f, 2f)
    panel(Color(0xFF174884), x, 49f, width, 24f, 2f)
    panel(Color(0xFF65C2DE), x + 1.5f, 70.5f, width - 3f, 1.5f)
    // 返程时外层场景整体翻转，单独翻回字面以保持站名正读。
    val baseline = 60.2f - (paint.ascent() + paint.descent()) * 0.5f
    scale(if (leftward) -1f else 1f, 1f, Offset(center, 60f)) {
        drawContext.canvas.nativeCanvas.drawText(name, center, baseline, paint)
    }
}
