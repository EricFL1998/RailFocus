package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp

// 画布按 480 等距排布。两端各多画半个单位，覆盖平移后像素取整留下的缝。
private const val LEFT_EDGE = -0.5f
private const val RIGHT_EDGE = SCENERY_WIDTH + 0.5f
private const val FOOT = WINDOW_BOTTOM + 8f

private fun DrawScope.horizonTile(block: DrawScope.() -> Unit) =
    clipRect(LEFT_EDGE, 0f, RIGHT_EDGE, FOOT, block = block)

private fun DrawScope.silhouette(
    sky: WindowScenery, color: Color, edge: Float, snow: Boolean = true, rim: Path.() -> Unit,
) {
    val hill = Path().apply {
        moveTo(LEFT_EDGE, edge)
        rim()
        lineTo(RIGHT_EDGE, FOOT)
        lineTo(LEFT_EDGE, FOOT)
        close()
    }
    if (snow && sky.snow > 0 && sky.rain == 0) {
        translate(top = -sky.snow * 1.1f) { drawPath(hill, sky.snowOn(color)) }
    }
    drawPath(hill, color)
}

internal val WindowScenery.cityFloor get() = ink(0xFF799EB1, 0xFF1A2C45)

internal fun DrawScope.city(sky: WindowScenery, depth: SceneryDepth, landmark: Boolean) = horizonTile {
    when (depth) {
        SceneryDepth.FAR -> skyline(sky, landmark)
        SceneryDepth.MIDDLE -> elevatedRoad(sky, landmark)
        SceneryDepth.NEAR -> {
            val verge = sky.ink(0xFF466D62, 0xFF10232C)
            val grass = sky.ink(0xFF67896B, 0xFF1D393E)
            silhouette(sky, verge, 122f, snow = false) {
                cubicTo(86f, 122f, 150f, if (landmark) 132f else 114f, 274f, 123f)
                cubicTo(351f, 129f, 409f, 122f, RIGHT_EDGE, 122f)
            }
            vergeGrasses(sky, if (landmark) 13 else 25, 133f, verge, grass, 7, 6f)
        }
    }
}

// 两个街区各有高层组团。矮楼、双塔和退台留出不同宽度的天空，车窗移动时仍有高楼可见。
private fun DrawScope.skyline(sky: WindowScenery, landmark: Boolean) {
    val distant = sky.ink(0xFF7BACCA, 0xFF476080, 0.43f)
    val blue = sky.ink(0xFF74A7C9, 0xFF263E5B, 0.08f)
    val face = sky.ink(0xFF5389AF, 0xFF1A3048, 0.06f)
    val sunward = lerp(blue, sky.horizon, 0.33f)
    val lit = sky.ink(0xFFCAE4ED, 0xFFFFD796)
    panel(sky.cityFloor, LEFT_EDGE, 100f, RIGHT_EDGE - LEFT_EDGE, FOOT - 100f)
    for (i in 0 until 20) {
        val x = 24f * i + 1f
        val y = 65f + (i * 7 + if (landmark) 2 else 13) % 25
        panel(distant, x, y, 17f, 103f - y, 0.8f)
        panel(distant, x + 12f, y + 7f, 11f, 96f - y, 0.8f)
    }

    fun tower(x: Float, y: Float, w: Float, stepped: Boolean = false) {
        val shade = if (stepped) face else blue
        if (stepped) {
            panel(shade, x + w * 0.35f, y - 4f, w * 0.52f, 6f, 0.8f)
            panel(sunward, x + w * 0.14f, y - 4f, w * 0.21f, 6f, 0.8f)
        }
        panel(shade, x, y, w, 104f - y, 1.1f)
        panel(if (stepped) blue else sunward, x, y, w * 0.32f, 104f - y, 0.7f)
        if (sky.snow > 0 && sky.rain == 0) panel(sky.snowOn(blue), x, y, w, sky.snow * 0.6f, 0.7f)
        // 只强调设备层和零星亮灯的楼层，避免高密度网格在移动时闪烁。
        if (stepped) {
            val glow = if (sky.night && sky.springFestival) sky.ink(0xFFC8675D, 0xFFFF7967) else lit
            panel(glow, x + w * 0.4f, y + 4f, w * 0.49f, 1.3f, 0.4f)
        }
        if (sky.night) {
            val floor = y + 8f + (x.toInt() % 5) * 3f
            panel(lit, x + w * 0.45f, floor, w * 0.26f, 1.3f, 0.4f)
            if (stepped || x.toInt() % 2 == 0) {
                panel(lit, x + w * 0.09f, floor + 5f, w * 0.16f, 1.4f, 0.4f)
            }
        }
    }
    if (landmark) {
        tower(28f, 65f, 22f)
        tower(55f, 54f, 25f, stepped = true)
        tower(83f, 62f, 19f)
        // 弧顶玻璃塔的两面共用屋脊。
        shape(sunward) {
            moveTo(187f, 103f)
            lineTo(187f, 66f)
            cubicTo(187f, 49f, 199f, 40f, 217f, 40f)
            lineTo(217f, 103f)
        }
        shape(face) {
            moveTo(198f, 103f)
            lineTo(198f, 65f)
            quadraticTo(198f, 48f, 217f, 40f)
            lineTo(217f, 103f)
        }
        tower(222f, 63f, 20f)
        tower(252f, 53f, 25f, stepped = true)
        tower(344f, 63f, 22f)
        tower(370f, 58f, 22f)
        tower(419f, 71f, 18f)
    } else {
        tower(38f, 67f, 21f)
        tower(67f, 58f, 22f)
        tower(96f, 48f, 30f, stepped = true)
        tower(126f, 72f, 21f)
        tower(192f, 59f, 19f)
        tower(216f, 60f, 19f)
        tower(309f, 64f, 24f)
        tower(336f, 44f, 25f, stepped = true)
        tower(365f, 55f, 23f, stepped = true)
        tower(430f, 66f, 21f)
    }
    for (i in 0 until 15) {
        val y = 79f + (i * 7 + if (landmark) 2 else 9) % 16
        panel(if (i % 3 == 1) face else blue, i * 32f + 2f, y, 16f + i * 7 % 13, 104f - y, 1f)
    }
}

internal val WindowScenery.bridgeDeck get() = snowOn(ink(0xFFDFDCD1, 0xFF556276))
internal val WindowScenery.bridgeShade get() = ink(0xFF9C9C9D, 0xFF243849)

// 城市过年用高架沿线的路灯道旗和橱窗年饰，桥头接壤处沿用同一套设施。
internal fun DrawScope.cityStreetLight(sky: WindowScenery, x: Float, deck: Float) {
    val pole = sky.ink(0xFF597488, 0xFF495D73)
    val lamp = sky.ink(0xFFEBF2ED, 0xFFFFD895)
    val top = deck - 24f
    panel(pole, x - 0.7f, top, 1.4f, 26f, 0.5f)
    panel(pole, x - 0.7f, top - 1f, 11f, 2f, 1f)
    panel(lamp, x + 4f, top, 6f, 1.4f, 0.6f)
    if (!sky.springFestival) return
    val red = sky.ink(0xFFC94A3A, 0xFFD34A37)
    val gold = sky.ink(0xFFFFD687, 0xFFFFCE79)
    repeat(2) { side ->
        val left = if (side == 0) x - 7.8f else x + 1f
        panel(pole, left, top + 4f, 6.8f, 0.9f)
        panel(red, left, top + 4.9f, 6.8f, 12.5f, 0.35f)
        shape(gold) {
            moveTo(left + 3.4f, top + 6.4f)
            lineTo(left + 5.8f, top + 9f)
            lineTo(left + 3.4f, top + 11.6f)
            lineTo(left + 1f, top + 9f)
        }
        panel(gold, left + 1.5f, top + 15f, 3.8f, 0.8f, 0.3f)
    }
}

private fun DrawScope.elevatedRoad(sky: WindowScenery, landmark: Boolean) {
    // 中景单独封底。桥下始终露出同一片街区，远景衔接时不会从桥墩间漏出天色。
    panel(sky.cityFloor, LEFT_EDGE, 100f, RIGHT_EDGE - LEFT_EDGE, FOOT - 100f)
    val deck = sky.bridgeDeck
    val underside = sky.bridgeShade
    val pier = lerp(underside, deck, 0.53f)
    val glass = sky.ink(0xFFF6F0E3, 0xFFFFD99D)
    val block = sky.ink(0xFF9DB3C5, 0xFF2C415B)
    val clay = sky.ink(0xFFEFBF99, 0xFF594553)
    val lift = if (landmark) 2.5f else -3f
    fun shop(x: Float, top: Float, width: Float, wall: Color) {
        panel(wall, x, top, width, 115f - top, 1.3f)
        if (sky.snow > 0 && sky.rain == 0) panel(sky.snowOn(wall), x, top, width, 1.5f, 0.8f)
        panel(glass, x + 5f, top + 4.5f, width * 0.57f, 1.6f, 0.7f)
        panel(glass, x + 5f, top + 9f, width * 0.4f, 1.6f, 0.7f)
        if (sky.springFestival) {
            val left = x + width - 12f
            panel(sky.ink(0xFFC94A3A, 0xFFC54336), left, top + 3f, 8.5f, 11f, 0.7f)
            panel(sky.ink(0xFFFFDD90, 0xFFFFCB7E), left + 2f, top + 5f, 4.5f, 1.4f, 0.5f)
        }
    }
    if (landmark) {
        shop(148f, 88f, 51f, block)
        shop(222f, 86f, 42f, clay)
    } else {
        shop(335f, 91f, 43f, block)
    }
    // 桥墩顶部在桥面后方略有重叠，立柱的上下端分别被梁底和草坡盖住。
    for (i in 0..3) {
        val x = 49f + 126f * i
        val y = 109f + if (i == 1 || i == 2) lift * 0.82f else lift * 0.1f
        shape(pier) {
            moveTo(x - 10f, y)
            quadraticTo(x - 10f, y + 5f, x - 3.1f, y + 6f)
            lineTo(x - 3.1f, FOOT)
            lineTo(x + 3.1f, FOOT)
            lineTo(x + 3.1f, y + 6f)
            quadraticTo(x + 10f, y + 5f, x + 10f, y)
        }
    }
    fun span(y: Float, height: Float, color: Color) = shape(color) {
        moveTo(LEFT_EDGE, y)
        cubicTo(110f, y, 155f, y + lift, 240f, y + lift)
        cubicTo(325f, y + lift, 370f, y, RIGHT_EDGE, y)
        lineTo(RIGHT_EDGE, y + height)
        cubicTo(370f, y + height, 325f, y + lift + height, 240f, y + lift + height)
        cubicTo(155f, y + lift + height, 110f, y + height, LEFT_EDGE, y + height)
    }
    cityStreetLight(sky, if (landmark) 107f else 79f, 105f + lift * 0.35f)
    cityStreetLight(sky, if (landmark) 334f else 285f, 105f + lift * 0.75f)
    span(108f, 4f, underside)
    span(105f, 4f, deck)
    val hedge = sky.ink(0xFF7DA580, 0xFF203D42)
    shape(hedge) {
        moveTo(10f, FOOT)
        quadraticTo(19f, 120f, 37f, 123f)
        cubicTo(44f, 114f, 68f, 114f, 75f, 124f)
        quadraticTo(101f, 119f, 113f, FOOT)
    }
    val x = if (landmark) 299f else 197f
    shape(hedge) {
        moveTo(x - 61f, FOOT)
        quadraticTo(x - 48f, 115f, x - 22f, 122f)
        cubicTo(x - 13f, 108f, x + 22f, 108f, x + 26f, 124f)
        quadraticTo(x + 49f, 119f, x + 68f, FOOT)
    }
}

internal val WindowScenery.mountainBack get() = ink(0xFF77BED6, 0xFF435D7C, 0.26f)
internal val WindowScenery.mountainMiddle get() = ink(0xFF61ACB0, 0xFF285268)
internal val WindowScenery.mountainFront get() = ink(0xFF348A89, 0xFF193844, 0.08f)
internal val WindowScenery.mountainFoot get() = ink(0xFF246E6C, 0xFF142F33)

internal fun DrawScope.mountains(sky: WindowScenery, depth: SceneryDepth, landmark: Boolean) = horizonTile {
    when (depth) {
        SceneryDepth.FAR -> {
            silhouette(sky, sky.mountainBack, 73f) {
                if (landmark) {
                    cubicTo(38f, 73f, 54f, 66f, 86f, 70f)
                    cubicTo(163f, 81f, 183f, 57f, 220f, 61f)
                    cubicTo(258f, 65f, 281f, 45f, 308f, 53f)
                    cubicTo(337f, 62f, 333f, 58f, 350f, 62f)
                    cubicTo(390f, 71f, 418f, 73f, RIGHT_EDGE, 73f)
                } else {
                    cubicTo(41f, 73f, 87f, 65f, 123f, 72f)
                    cubicTo(163f, 80f, 176f, 66f, 205f, 70f)
                    cubicTo(247f, 76f, 252f, 62f, 284f, 69f)
                    cubicTo(349f, 84f, 366f, 73f, RIGHT_EDGE, 73f)
                }
            }
            val ridge = sky.ink(0xFF74B7C7, 0xFF33536C, 0.09f)
            shape(ridge) {
                moveTo(12f, 113f)
                cubicTo(73f, 85f, 131f, 63f, 185f, 75f)
                cubicTo(272f, 95f, 353f, 65f, 387f, 76f)
                quadraticTo(426f, 88f, 471f, 113f)
            }
        }
        SceneryDepth.MIDDLE -> {
            silhouette(sky, sky.mountainMiddle, 87f) {
                cubicTo(93f, 87f, 119f, if (landmark) 112f else 67f, 223f, 89f)
                cubicTo(328f, if (landmark) 66f else 111f, 364f, 87f, RIGHT_EDGE, 87f)
            }
            if (landmark) {
                // 谷口露出一线雾，回到山腰前自然淡出。
                val mist = sky.horizon.copy(alpha = if (sky.night) 0.26f else 0.62f)
                val valley = Path().apply {
                    moveTo(26f, 104f)
                    cubicTo(101f, 96f, 174f, 111f, 256f, 100f)
                    quadraticTo(170f, 119f, 26f, 104f)
                }
                drawPath(valley, Brush.verticalGradient(listOf(mist.copy(alpha = 0f), mist), 99f, 109f))
            }
            silhouette(sky, sky.mountainFront, 96f) {
                cubicTo(64f, 96f, 126f, if (landmark) 119f else 81f, 201f, if (landmark) 108f else 93f)
                cubicTo(267f, if (landmark) 98f else 104f, 303f, 84f, 349f, 90f)
                cubicTo(417f, 99f, 435f, 96f, RIGHT_EDGE, 96f)
            }
            if (sky.springFestival) {
                val x = if (landmark) 117f else 338f
                val y = if (landmark) 109f else 93f
                festivalHut(sky, x, y)
            }
        }
        SceneryDepth.NEAR -> {
            silhouette(sky, sky.mountainFoot, 120f) {
                cubicTo(86f, 120f, 112f, if (landmark) 96f else 131f, 226f, 115f)
                cubicTo(314f, 104f, 362f, 120f, RIGHT_EDGE, 120f)
            }
        }
    }
}

internal const val SEA_LINE = 89f
internal val WindowScenery.seaBlue get() = ink(0xFF319AC2, 0xFF28536B)
internal val WindowScenery.seaShallow get() = ink(0xFF50BDD2, 0xFF153F57)
internal val WindowScenery.beachSand get() = ink(0xFFF4E5C4, 0xFF35424D)

internal fun DrawScope.coast(sky: WindowScenery, depth: SceneryDepth, landmark: Boolean) = horizonTile {
    when (depth) {
        SceneryDepth.FAR -> {
            // 海岬底端藏入海平线内，给远、中景不同的俯仰偏移留足余量。
            val cape = sky.ink(0xFF58ADD2, 0xFF375D7A, 0.22f)
            val end = if (landmark) 195f else 448f
            shape(cape) {
                moveTo(end - 191f, 92f)
                cubicTo(end - 157f, 82f, end - 136f, 89f, end - 98f, 79f)
                cubicTo(end - 71f, 72f, end - 23f, 77f, end, 92f)
            }
            shape(sky.ink(0xFF4B9EC2, 0xFF2D5066, 0.14f)) {
                moveTo(end - 139f, 92f)
                cubicTo(end - 96f, 88f, end - 57f, 70f, end + 10f, 92f)
            }
        }
        SceneryDepth.MIDDLE -> {
            val foam = sky.ink(0xFFFAF9EB, 0xFF779AA4)
            panel(sky.seaBlue, LEFT_EDGE, SEA_LINE, RIGHT_EDGE - LEFT_EDGE, FOOT - SEA_LINE)
            silhouette(sky, sky.seaShallow, 109f, snow = false) {
                cubicTo(87f, 109f, 132f, if (landmark) 115f else 101f, 236f, 108f)
                cubicTo(349f, 100f, 402f, 109f, RIGHT_EDGE, 109f)
            }
            val x = if (landmark) 26f else 225f
            shape(foam) {
                moveTo(x, 115f)
                cubicTo(x + 56f, 114f, x + 139f, 120f, x + 224f, 120f)
                cubicTo(x + 130f, 124f, x + 86f, 116f, x, 115f)
            }
            if (landmark || sky.springFestival) {
                val white = sky.ink(0xFFFFFCF2, 0xFF9DB5C4)
                val sail = if (sky.springFestival) sky.ink(0xFFCE5543, 0xFFAD5549) else white
                val mast = if (landmark) 295f else 116f
                shape(sail) {
                    moveTo(mast - 0.6f, 82f)
                    quadraticTo(mast - 4f, 88f, mast - 4f, 91f)
                    lineTo(mast - 0.6f, 91f)
                }
                shape(white) {
                    moveTo(mast, 82f)
                    lineTo(mast + 3.8f, 91f)
                    lineTo(mast + 1f, 91f)
                }
                panel(white, mast - 4.5f, 91.7f, 9f, 1.2f, 0.6f)
            }
        }
        SceneryDepth.NEAR -> {
            silhouette(sky, sky.beachSand, 128f) {
                cubicTo(98f, 128f, 125f, if (landmark) 107f else 148f, 251f, 128f)
                cubicTo(330f, 141f, 391f, 128f, RIGHT_EDGE, 128f)
            }
            val rock = sky.ink(0xFF526B80, 0xFF162C3C)
            fun boulder(x: Float, y: Float, w: Float, h: Float) {
                drawOval(rock.copy(alpha = 0.19f), Offset(x - 6f, y - 1.5f), Size(w + 8f, 3f))
                shape(sky.snowOn(rock)) {
                    moveTo(x, y)
                    cubicTo(x + w * 0.12f, y - h, x + w * 0.72f, y - h * 1.38f, x + w, y)
                    quadraticTo(x + w * 0.4f, y + 1f, x, y)
                }
            }
            if (landmark) {
                boulder(103f, 130f, 43f, 17f)
                boulder(153f, 131f, 19f, 8f)
            } else {
                boulder(397f, 136f, 30f, 13f)
            }
        }
    }
}
