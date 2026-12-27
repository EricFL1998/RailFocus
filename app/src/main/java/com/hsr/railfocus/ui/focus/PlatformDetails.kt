package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.domain.model.PassengerPeer
import com.hsr.railfocus.ui.components.SpiritAppearance
import com.hsr.railfocus.ui.components.SpiritBody
import com.hsr.railfocus.ui.components.SpiritHeadwear
import com.hsr.railfocus.ui.components.SpiritPose

/** 天际线和绿篱横跨整列窗，近处站厅玻璃在另一层移动。 */
internal fun DrawScope.drawPlatformBackdrop(width: Float, c: PlatformColors) {
    val sky = c.sky
    drawRect(
        Brush.verticalGradient(
            listOf(sky.sky, lerp(sky.sky, sky.horizon, if (sky.lowClouds) 0.72f else 0.55f)),
            startY = 50f, endY = 107f,
        ),
        Offset(0f, WINDOW_TOP), Size(width, 120f - WINDOW_TOP),
    )
    if (sky.cloudy || sky.lowClouds) drawCloudBanks(width, sky, phase = 0f)
    val far = c.distant(Color(0xFFA8CDE4), Color(0xFF304965))
    val towers = c.distant(Color(0xFF80B6D9), Color(0xFF253C58))
    val accent = c.distant(Color(0xFFF0BC99), Color(0xFF725054))
    val lit = c.distant(Color(0xFFFFEBD8), Color(0xFFFFCD80))
    val shrubs = c.distant(Color(0xFF79AA90), Color(0xFF1B3F44))
    val bridge = c.distant(Color(0xFFD8D7D0), Color(0xFF566176))
    var start = 0f
    while (start < width) {
        translate(start, 0f) {
            for (i in skyline.indices) {
                val h = skyline[i]
                panel(far, i * 32f, 108f - h, 32.5f, h + 8f, 0.7f)
                if (i % 4 != 1) panel(towers, i * 32f + 7f, 100f - h, 12f, h + 11f, 1f)
            }
            // 弧顶楼以朝光和背光两个面表现，只有低层街区和夜间亮灯的楼层留窗。
            val blue = c.distant(Color(0xFF599AC5), Color(0xFF1A304B))
            translate(370f, 67f) {
                drawPath(tower, towers)
                scale(0.62f, 1f, Offset(20f, 0f)) { drawPath(tower, blue) }
                if (c.night) {
                    panel(lit, 11f, 12f, 6f, 1.2f, 0.3f)
                    panel(lit, 11f, 17f, 4f, 1.2f, 0.3f)
                }
            }
            panel(c.distant(Color(0xFF98B3CA), Color(0xFF3F5065)), 438f, 92f, 36f, 18f, 0.9f)
            panel(accent, 497f, 90f, 33f, 21f, 1f)
            for (x in floatArrayOf(444f, 502f)) {
                panel(lit, x, 95f, 17f, 1.4f, 0.5f)
                panel(lit, x, 98f, 21f, 1.2f, 0.5f)
            }
            panel(bridge, 0f, 102f, CITY_SPAN + 0.5f, 3.2f)
            repeat(6) { i ->
                val x = i * 128f + 20f
                panel(bridge, x, 104f, 5f, 16f)
                panel(bridge, x - 3f, 104f, 11f, 3f, 1.5f)
            }
            for (i in hedges.indices) {
                val radius = hedges[i]
                val center = Offset(i * 24f, 125f)
                if (sky.snow > 0) {
                    drawCircle(sky.light.copy(alpha = 0.8f), radius, center - Offset(0f, 1f + sky.snow * 0.55f))
                }
                drawCircle(if (i % 3 == 1) lerp(shrubs, far, 0.18f) else shrubs, radius, center)
            }
        }
        start += CITY_SPAN
    }
    // 玻璃下沿接地，站台一直延伸到打开的车门内。阴雨时用宽而淡的反光带。
    val floor = c.surface(Color(0xFFD2C7C0), Color(0xFF555360))
    panel(floor, 0f, 119f, width, DOOR_BOTTOM - 119f)
    if (sky.rain > 0 || sky.snow > 0) {
        val light = c.rim.copy(alpha = (0.06f * sky.rain + 0.04f * sky.snow).coerceAtMost(0.3f))
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, light), 119f, 132f),
            Offset(0f, 119f), Size(width, 14f),
        )
    }
    // 两端实柱遮住玻璃的纵向切边，进出站时不会看到一截悬空的楼。
    panel(c.column, 0f, WINDOW_TOP, 6f, 89f)
    panel(c.column, width - 6f, WINDOW_TOP, 6f, 89f)
}

private const val CITY_SPAN = 768f
private val skyline = floatArrayOf(
    8f, 4f, 9f, 11f, 7f, 12f, 15f, 12f, 6f, 14f, 8f, 9f,
    15f, 12f, 18f, 9f, 4f, 12f, 15f, 10f, 7f, 6f, 10f, 14f,
)
private val hedges = floatArrayOf(
    16f, 18f, 15f, 19f, 24f, 18f, 15f, 18f, 16f, 17f, 13f, 15f, 16f, 14f, 18f, 15f,
    17f, 14f, 16f, 17f, 16f, 15f, 18f, 22f, 19f, 16f, 15f, 19f, 16f, 15f, 18f, 20f,
)
private val tower = Path().apply {
    moveTo(0f, 43f)
    lineTo(0f, 18f)
    cubicTo(0f, 7f, 8f, 0f, 20f, 0f)
    lineTo(20f, 43f)
    close()
}

// 两根弧形斜撑收束成同一根柱。结构在站台坐标中固定，车厢切换大小时不拉长。
private val brace = Path().apply {
    moveTo(-35f, 39f)
    lineTo(-22f, 39f)
    cubicTo(-15f, 43f, -7f, 49f, 0f, 55f)
    cubicTo(7f, 49f, 15f, 43f, 22f, 39f)
    lineTo(35f, 39f)
    cubicTo(17f, 49f, 5.5f, 61f, 5.5f, 68f)
    lineTo(5.5f, 121f)
    lineTo(-5.5f, 121f)
    lineTo(-5.5f, 68f)
    cubicTo(-5.5f, 61f, -17f, 49f, -35f, 39f)
    close()
}

internal fun DrawScope.drawPlatformShelter(cabin: CarriageLayout, c: PlatformColors, leftward: Boolean) {
    val grid = c.glass.copy(alpha = 0.56f)
    panel(grid, 0f, 73f, cabin.width, 0.8f)
    var pane = SEATS_START - 3f
    while (pane < cabin.width) {
        panel(grid, pane, 52f, 0.8f, 67f)
        pane += 46f
    }
    panel(c.ceiling, 0f, WINDOW_TOP, cabin.width, 19f)
    panel(c.steel, 0f, 51f, cabin.width, 2.2f)
    if (c.night) panel(c.rim, 0f, 50f, cabin.width, 1f)

    fun column(x: Float) {
        translate(x, 0f) {
            drawPath(brace, c.column)
            panel(c.fascia.copy(alpha = 0.25f), -5.5f, 116f, 11f, 5f)
            c.sky.zodiac?.let { drawZodiacSeal(0f, 89f, 15f, it, c.night, leftward) }
        }
    }
    column(143f)
    val windows = cabin.windowStarts
    val middle = windows.size / 2
    for ((index, x) in windows.withIndex()) {
        val w = cabin.windowWidth(x)
        val end = x + w
        if (index == middle && w >= 144f) {
            column(x + w * 0.30f)
            column(x + w * 0.82f)
        } else if (index > 0) {
            column(end - 14f)
        }
        when {
            index == 0 -> {
                val guest = x + w * 0.66f
                if (w > 213f) planter(x + 74f, c)
                if (w > 150f) bench(guest - 26f, 40f, c)
                if (w > 148f) planter(end - 27f, c)
            }
            index == windows.lastIndex && index != middle && w >= 155f -> {
                val door = end - 88f
                panel(c.column, door, 76f, 59f, 43f)
                panel(c.steel, door + 2.5f, 80f, 54f, 39f)
                val glass = lerp(c.sky.sky, c.glass, 0.32f)
                for (dx in floatArrayOf(5f, 30.5f)) {
                    panel(glass, door + dx, 82f, 23.5f, 37f)
                    panel(c.glass.copy(alpha = 0.34f), door + dx, 106f, 23.5f, 13f)
                }
                bench(x + 39f, 49f, c)
                if (w >= 210f) planter(x + w * 0.46f, c)
            }
            index == middle && w >= 232f -> planter(end - 18f, c)
            w >= 112f -> bench(x + w * 0.4f, 48f, c)
        }
    }
}

private fun DrawScope.planter(x: Float, c: PlatformColors) {
    val leaf = c.surface(Color(0xFF88B268), Color(0xFF4B7353))
    drawOval(leaf, Offset(x - 16f, 106f), Size(32f, 15f))
    drawOval(leaf, Offset(x - 10f, 102f), Size(20f, 15f))
    panel(c.column, x - 18f, 114f, 36f, 7f, 2.4f)
}

private fun DrawScope.bench(x: Float, width: Float, c: PlatformColors) {
    val left = x - width * 0.5f
    drawOval(c.shadow.copy(alpha = 0.22f), Offset(left - 2f, 119f), Size(width + 4f, 3.3f))
    panel(c.steel, left + 2f, 115f, 3f, 6f, 0.8f)
    panel(c.steel, left + width - 5f, 115f, 3f, 6f, 0.8f)
    panel(c.fascia, left + 2f, 108f, width - 4f, 8f, 1.8f)
    panel(c.ceiling, left, 114f, width, 3f, 0.9f)
}

// 站台的小机宝只参与布景，不会加入同车房间、触发登车或影响人数。
private val waitingCamera = CarriageCamera(0f, Offset.Zero)
private val waitingFigures = listOf(
    SpiritAppearance(SpiritBody.COBALT, SpiritHeadwear.RAIL_CAP),
    SpiritAppearance(SpiritBody.AMBER, SpiritHeadwear.SCARF),
    SpiritAppearance(SpiritBody.TEAL, SpiritHeadwear.BOW),
).map {
    PassengerPeer("platform", PassengerActivity.OTHER, it.encodeSeed(), "", "", isSelf = false)
}

/** 候车者和脚边的行李单独落在站台中段，停车后避开站名下方和车门。 */
internal fun DrawScope.drawWaitingArea(
    cabin: CarriageLayout,
    sky: WindowScenery,
    furniture: CarriagePalette,
    signSeed: Int,
) {
    val shadow = sky.ink(0xFF514934, 0xFF0E1326)
    val x = cabin.windowStarts.first()
    val center = x + cabin.windowWidth(x) * 0.66f
    val base = 125f
    val scale = 0.46f
    val foot = waitingCamera.point(0f, 0f, 0f)
    val guest = waitingFigures[signSeed.mod(waitingFigures.size)]
    drawOval(shadow.copy(alpha = 0.26f), Offset(center - 25f, base - 1.3f), Size(34f, 2.8f))
    translate(center - foot.x * scale, base - foot.y * scale) {
        scale(scale, scale, Offset.Zero) {
            drawPassenger(
                waitingCamera, guest, CarriagePosition(0f, 0f, 1f, SpiritPose.STANDING),
                clockMs = 0L, reduceMotion = true, isNight = sky.night,
            )
            val shell = sky.ink(0xFFC57948, 0xFFAA633E)
            model(waitingCamera, -32f, 0f, 0f, 0.79f)
                .turned(0f, 0f, roll = 0f, yaw = 0.31f).drawSuitcase(furniture, shell)
        }
    }
}
