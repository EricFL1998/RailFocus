package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.hsr.railfocus.domain.model.WindowLandscape
import com.hsr.railfocus.domain.model.WindowLandscape.CITY
import com.hsr.railfocus.domain.model.WindowLandscape.COAST
import com.hsr.railfocus.domain.model.WindowLandscape.DESERT
import com.hsr.railfocus.domain.model.WindowLandscape.FIELDS
import com.hsr.railfocus.domain.model.WindowLandscape.MOUNTAINS
import com.hsr.railfocus.domain.model.WindowLandscape.TUNNEL
import com.hsr.railfocus.domain.model.WindowLandscape.WATERSIDE

private const val EDGE = -0.6f
private const val BASE = WINDOW_BOTTOM + 8f
private val junctionOrder = listOf(CITY, MOUNTAINS, DESERT, FIELDS, WATERSIDE, COAST)

private fun DrawScope.mirrored(draw: DrawScope.() -> Unit) =
    scale(-1f, 1f, Offset(JUNCTION_WIDTH / 2f, 0f), draw)

/** 城市总在画稿左侧，外海总在右侧。反向经过时翻转整幅地形，桥头和河口也一起翻转。 */
internal fun DrawScope.drawLandscapeJunction(
    from: WindowLandscape, to: WindowLandscape, sky: WindowScenery, depth: SceneryDepth,
    reversed: Boolean = false,
) {
    if (from == TUNNEL || to == TUNNEL) return
    if (junctionOrder.indexOf(from) > junctionOrder.indexOf(to)) {
        mirrored { drawLandscapeJunction(to, from, sky, depth, reversed = true) }
        return
    }
    when (depth) {
        SceneryDepth.FAR -> {
            if (to == COAST) offshoreIsland(sky) else mirrored { headland(to, sky) }
            headland(from, sky)
        }
        SceneryDepth.MIDDLE -> {
            // 郊外高架钻入坡后，码头则压在水面上，露出最外端的桩脚。
            val waterfront = to == COAST || to == WATERSIDE
            if (to == COAST) openBay(sky)
            if (from == CITY && !waterfront) viaduct(sky, quay = false)
            mirrored { foothills(to, sky) }
            foothills(from, sky)
            if (waterfront) {
                if (from == CITY) viaduct(sky, quay = true)
                fishingBoat(sky, if (to == COAST) 96f else 103f)
            } else if (to == FIELDS || from == CITY) {
                farmstead(sky, reversed)
            }
        }
        SceneryDepth.NEAR -> {
            mirrored { verge(to, sky) }
            verge(from, sky)
        }
    }
}

// 各层的坡脚错开，轮廓一直延伸到另一片坡地上。积雪沿实物顶边延续到相邻标准段。
private fun DrawScope.slope(sky: WindowScenery, color: Color, snow: Boolean, contour: Path.() -> Unit) {
    val path = Path().apply {
        contour()
        lineTo(EDGE, BASE)
        close()
    }
    if (snow && sky.snow > 0 && sky.rain == 0) {
        translate(0f, -sky.snow * 1.1f) { drawPath(path, sky.snowOn(color)) }
    }
    drawPath(path, color)
}

private fun DrawScope.headland(scene: WindowLandscape, sky: WindowScenery) {
    val color = when (scene) {
        MOUNTAINS -> sky.ink(0xFF698E9F, 0xFF546A7A, 0.33f)
        DESERT -> sky.ink(0xFFC68762, 0xFF715051, 0.24f)
        else -> sky.ridge
    }
    slope(sky, color, scene != DESERT && scene != CITY) {
        when (scene) {
            CITY -> {
                moveTo(EDGE, 100f)
                cubicTo(47f, 100f, 89f, 65f, 124f, 71f)
            }
            MOUNTAINS -> {
                moveTo(EDGE, 73f)
                cubicTo(35f, 73f, 52f, 38f, 71f, 48f)
                lineTo(92f, 63f)
                quadraticTo(107f, 55f, 124f, 71f)
            }
            DESERT -> {
                moveTo(EDGE, 84f)
                lineTo(23f, 84f)
                lineTo(54f, 56f)
                lineTo(87f, 56f)
                lineTo(96f, 69f)
                lineTo(124f, 71f)
            }
            else -> {
                val y = if (scene == FIELDS) 83f else 76f
                moveTo(EDGE, y)
                cubicTo(56f, y, 74f, if (scene == FIELDS) 66f else 49f, 124f, 71f)
            }
        }
        cubicTo(153f, 79f, 215f, 75f, 212f, 80f)
        cubicTo(210f, 84f, 118f, 81f, 137f, 89f)
        cubicTo(153f, 96f, 232f, 98f, 236f, BASE)
    }
    if (scene == DESERT) {
        shape(sky.ink(0xFFAD6851, 0xFF503F49, 0.27f)) {
            moveTo(75f, 56f)
            lineTo(87f, 56f)
            lineTo(96f, 69f)
            lineTo(119f, 79f)
            lineTo(81f, 74f)
        }
    } else if (scene == CITY) {
        val side = sky.ink(0xFF5B7D91, 0xFF1A2C45)
        val glass = sky.ink(0xFF7495A6, 0xFF263A56, 0.12f)
        val lamp = sky.ink(0xFFCBDADB, 0xFFFFD595)
        slope(sky, side, false) {
            moveTo(EDGE, 100f)
            cubicTo(38f, 100f, 82f, 83f, 121f, 84f)
            cubicTo(166f, 85f, 85f, 90f, 125f, BASE)
        }
        for ((i, top) in listOf(66f, 49f, 64f, 71f, 74f).withIndex()) {
            val x = 3f + i * 23f
            val bottom = 102f - 4f * i
            panel(side, x, top, 21f, bottom - top, 1f)
            panel(glass, x, top, 16f, bottom - top, 1f)
            repeat(((bottom - top) / 6).toInt()) { row ->
                panel(lamp, x + 3f + (row + i) % 2 * 5f, top + 3f + row * 6f, 6f, 1.6f)
            }
        }
    }
}

private fun DrawScope.offshoreIsland(sky: WindowScenery) {
    shape(sky.ink(0xFF588D9C, 0xFF365165, 0.29f)) {
        moveTo(185f, 78f)
        cubicTo(237f, 73f, 251f, 51f, 276f, 69f)
        lineTo(307f, 78f)
    }
}

private fun DrawScope.openBay(sky: WindowScenery) {
    // 与渔船同在中景，过岸时水面始终托住船底。
    val water = Brush.verticalGradient(
        listOf(sky.ink(0xFF74BECA, 0xFF28536B), sky.ink(0xFF388596, 0xFF0E283D)),
        startY = 77f, endY = 127f,
    )
    drawPath(Path().apply {
        moveTo(199f, 77f)
        lineTo(JUNCTION_WIDTH - EDGE, 77f)
        lineTo(JUNCTION_WIDTH - EDGE, BASE)
        lineTo(96f, BASE)
        cubicTo(83f, 110f, 161f, 116f, 130f, 96f)
        cubicTo(101f, 80f, 170f, 77f, 199f, 77f)
        close()
    }, water)
    val glint = sky.ink(0xFFB4E1DE, 0xFF527586)
    repeat(13) { i -> panel(glint, 204f + (i * 53) % 86, 82f + (i * 17) % 39, 6f + i, 1f) }
}

private fun DrawScope.foothills(scene: WindowLandscape, sky: WindowScenery) {
    when (scene) {
        MOUNTAINS, DESERT -> {
            val dry = scene == DESERT
            val y = if (dry) 91f else 87f
            val color = if (dry) sky.ink(0xFFF0C27D, 0xFF795C4E) else sky.hill
            slope(sky, color, true) {
                moveTo(EDGE, y)
                cubicTo(41f, y, 58f, if (dry) 66f else 44f, 109f, 78f)
                cubicTo(153f, 98f, 210f, 88f, 196f, 95f)
                cubicTo(174f, 105f, 99f, 96f, 139f, 109f)
                cubicTo(165f, 117f, 223f, 118f, 246f, BASE)
            }
            if (dry) {
                shape(sky.ink(0xFFE6AD6C, 0xFF5D4B48)) {
                    moveTo(71f, 89f)
                    quadraticTo(96f, 76f, 122f, 89f)
                    quadraticTo(138f, 95f, 183f, 95f)
                    quadraticTo(134f, 97f, 71f, 89f)
                }
            }
        }
        FIELDS -> {
            val green = sky.snowOn(sky.ink(0xFFA6BC63, 0xFF29483D))
            val crop = sky.snowOn(sky.ink(0xFFEBC366, 0xFF465039))
            slope(sky, green, false) {
                moveTo(EDGE, 85f)
                cubicTo(81f, 85f, 171f, 79f, 184f, 92f)
                cubicTo(196f, 103f, 83f, 99f, 151f, 115f)
                quadraticTo(222f, 125f, 235f, BASE)
            }
            shape(crop) {
                moveTo(EDGE, 89f)
                cubicTo(47f, 89f, 139f, 83f, 172f, 93f)
                cubicTo(148f, 98f, 71f, 98f, EDGE, 98f)
            }
            for (x in listOf(36f, 72f, 108f)) {
                shape(crop) {
                    moveTo(x, 101f)
                    lineTo(x + 24f, 101f)
                    lineTo(x + 2f, 121f)
                    lineTo(x - 32f, 121f)
                }
            }
        }
        WATERSIDE -> {
            shape(sky.hill) {
                moveTo(EDGE, 86f)
                cubicTo(65f, 86f, 84f, 73f, 156f, 89f)
                lineTo(135f, 96f)
                lineTo(EDGE, 96f)
            }
            slope(sky, sky.ink(0xFF85BFB8, 0xFF21434F), false) {
                moveTo(EDGE, 91f)
                cubicTo(81f, 91f, 135f, 84f, 196f, 91f)
                cubicTo(270f, 99f, 90f, 94f, 139f, 107f)
                cubicTo(163f, 113f, 281f, 104f, 268f, BASE)
            }
            val ripple = sky.ink(0xFFBADED2, 0xFF486973)
            repeat(9) { i -> panel(ripple, 11f + (i * 71) % 122, 94f + (i * 5) % 19, 13f, 1.2f) }
            poplar(sky, 47f, 89f, 26f)
            poplar(sky, 57f, 89f, 19f)
        }
        else -> Unit
    }
}

private fun DrawScope.viaduct(sky: WindowScenery, quay: Boolean) {
    val steel = sky.ink(0xFF506A76, 0xFF192938)
    val rim = sky.snowOn(sky.ink(0xFFBCC7C0, 0xFF556276))
    val length = if (quay) 177f else 211f
    for (x in listOf(20f, 88f, 161f)) {
        panel(steel, x, 92f, 6f, 24f)
        panel(rim, x, 92f, 3f, 24f)
    }
    panel(steel, EDGE, 91f, length, 3f)
    panel(rim, EDGE, 87f, length, 4f)
    panel(steel, 22f, 76f, 1.3f, 11f)
    panel(sky.ink(0xFFE8F3EB, 0xFFFFDC9B), 22f, 75f, 8f, 1.6f, 0.8f)
    if (quay) {
        if (sky.springFestival) festivalLantern(27.5f, 76f, 5.2f, sky)
        val crane = sky.ink(0xFFBA704B, 0xFF854E44)
        panel(crane, 119f, 61f, 4f, 26f)
        panel(crane, 109f, 65f, 47f, 3f)
        drawLine(crane, Offset(121f, 78f), Offset(141f, 67f), 2f)
        drawLine(steel, Offset(148f, 68f), Offset(148f, 79f), 1f)
        panel(steel, 145f, 78f, 6f, 2f)
    }
}

private fun DrawScope.fishingBoat(sky: WindowScenery, y: Float) {
    val hull = sky.ink(0xFF3A6271, 0xFF13253A)
    val paint = sky.ink(0xFFF2E7C9, 0xFF9CA8A1)
    panel(paint, 228f, y - 11f, 14f, 8f, 1f)
    panel(sky.ink(0xFF7196A1, 0xFFFFCF81), 231f, y - 9f, 8f, 4f)
    panel(hull, 222f, y - 18f, 1.4f, 14f)
    shape(hull) {
        moveTo(214f, y - 5f)
        lineTo(253f, y - 5f)
        lineTo(246f, y)
        lineTo(219f, y)
    }
    panel(paint, 211f, y + 2f, 32f, 1f)
}

private fun DrawScope.farmstead(sky: WindowScenery, reversed: Boolean) {
    val tile = sky.ink(0xFFA45F43, 0xFF5D4044)
    poplar(sky, 152f, 91f, 24f)
    for (x in listOf(161f, 191f)) {
        panel(sky.ink(0xFFF2E1C0, 0xFF667881), x, 78f, 26f, 13f)
        shape(sky.snowOn(tile)) {
            moveTo(x - 3f, 80f)
            lineTo(x + 5f, 73f)
            lineTo(x + 21f, 73f)
            lineTo(x + 29f, 80f)
        }
        panel(sky.ink(0xFF4F6871, 0xFFFFCE86), x + 5f, 83f, 6f, 5f)
        panel(tile, x + 15f, 82f, 6f, 9f)
        if (x == 161f && sky.zodiac != null) {
            panel(sky.ink(0xFF704634, 0xFF342631), x + 13f, 82f, 8f, 9f)
            drawZodiacSeal(x + 17f, 86f, 7f, sky.zodiac, sky.night, sky.leftward != reversed)
        }
        if (sky.springFestival) festivalLantern(x + 24f, 79.5f, 6f, sky)
    }
}

private fun DrawScope.verge(scene: WindowLandscape, sky: WindowScenery) {
    val (y, color) = when (scene) {
        CITY -> 109f to sky.ink(0xFF466D62, 0xFF10232C)
        FIELDS -> 119f to sky.snowOn(sky.ink(0xFF7A9A4D, 0xFF1F3933))
        WATERSIDE -> 116f to sky.snowOn(sky.ink(0xFF558473, 0xFF182F35))
        MOUNTAINS -> 102f to sky.ink(0xFF366E62, 0xFF142F33)
        COAST -> 128f to sky.ink(0xFF486F78, 0xFF142839)
        DESERT -> 108f to sky.ink(0xFFD69C64, 0xFF473941)
        TUNNEL -> return
    }
    slope(sky, color, scene == MOUNTAINS || scene == DESERT || scene == COAST) {
        moveTo(EDGE, y)
        cubicTo(43f, y, 92f, y - 14f, 127f, y - 5f)
        cubicTo(189f, y + 10f, 193f, 133f, 266f, BASE)
    }
    when (scene) {
        CITY -> {
            repeat(6) { i ->
                drawCircle(sky.snowOn(color), 13f, Offset(16f + 23f * i, 110f - i % 3 * 6f))
            }
            poplar(sky, 64f, 107f, 34f)
        }
        FIELDS -> {
            poplar(sky, 51f, 117f, 39f)
            poplar(sky, 72f, 117f, 28f)
        }
        MOUNTAINS -> repeat(8) { i ->
            val x = 19f + i * 17f
            val top = 75f + i * 17 % 13
            repeat(3) { row ->
                val w = 5f + row * 2f
                shape(if (row == 0) sky.snowOn(color) else color) {
                    moveTo(x, top + row * 8f)
                    lineTo(x - w, top + row * 8f + w * 2.6f)
                    lineTo(x + w, top + row * 8f + w * 2.6f)
                }
            }
        }
        WATERSIDE, DESERT -> {
            val reed = if (scene == DESERT) sky.ink(0xFF8F7548, 0xFF2D2D38) else sky.ink(0xFF87A25C, 0xFF315044)
            for (x in listOf(29f, 88f, 94f, 138f)) {
                for (i in -2..2) {
                    drawLine(reed, Offset(x, y), Offset(x + i * 4f, y - 18f + i * i * 2f), 1.7f)
                }
            }
        }
        COAST -> shape(color) {
            moveTo(41f, 126f)
            lineTo(71f, 112f)
            lineTo(88f, 114f)
            lineTo(99f, 106f)
            lineTo(131f, 125f)
        }
        TUNNEL -> Unit
    }
}
