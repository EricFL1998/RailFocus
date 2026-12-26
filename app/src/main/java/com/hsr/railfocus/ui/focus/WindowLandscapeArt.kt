package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import com.hsr.railfocus.domain.model.WindowLandscape
import kotlin.random.Random

internal const val SCENERY_WIDTH = 480f
internal const val JUNCTION_WIDTH = 320f
internal const val PORTAL_WIDTH = 240f

internal enum class SceneryDepth(val speed: Int) { FAR(1), MIDDLE(2), NEAR(4) }

// 远景多留天色，近景保留本色。雨雾降低对比度，雪只停在屋顶、山脊和地面上。
internal fun WindowScenery.ink(day: Long, night: Long, haze: Float = 0f): Color {
    val air = maxOf(mist * (0.67f + 0.15f * haze), if (lowClouds) 0.18f else 0f)
    return lerp(tone(Color(day), Color(night)), horizon, haze + (1f - haze) * air)
}

internal fun WindowScenery.snowOn(color: Color) =
    if (rain > 0 || snow == 0) color else lerp(color, light, (if (night) 0.09f else 0.18f) * snow)

// 三层图分别录制，行车时只变换图层。每层左右边界同高、同色，额外覆盖一像素的取整误差。
internal fun DrawScope.drawLandscapeTile(
    scene: WindowLandscape, sky: WindowScenery, depth: SceneryDepth, landmark: Boolean,
) {
    when (scene) {
        WindowLandscape.CITY -> city(sky, depth, landmark)
        WindowLandscape.FIELDS -> fields(sky, depth)
        WindowLandscape.WATERSIDE -> waterside(sky, depth, landmark)
        WindowLandscape.MOUNTAINS -> mountains(sky, depth)
        WindowLandscape.COAST -> coast(sky, depth, landmark)
        WindowLandscape.DESERT -> desert(sky, depth)
        WindowLandscape.TUNNEL -> tunnel(sky)
    }
}

private fun DrawScope.band(y: Float, color: Color, bottom: Float = WINDOW_BOTTOM + 8f) {
    panel(color, -0.5f, y, SCENERY_WIDTH + 1f, bottom - y)
}

internal fun DrawScope.shape(color: Color, outline: Path.() -> Unit) {
    drawPath(Path().apply(outline), color)
}

private fun DrawScope.ridge(sky: WindowScenery, color: Color, y: Float, outline: Path.() -> Unit) {
    val path = Path().apply {
        moveTo(-0.5f, y)
        outline()
        lineTo(SCENERY_WIDTH + 0.5f, y)
        lineTo(SCENERY_WIDTH + 0.5f, WINDOW_BOTTOM + 8f)
        lineTo(-0.5f, WINDOW_BOTTOM + 8f)
        close()
    }
    if (sky.snow > 0 && sky.rain == 0) {
        val raised = Path().apply { addPath(path, Offset(0f, -sky.snow * 1.1f)) }
        drawPath(Path.combine(PathOperation.Difference, raised, path), sky.snowOn(color))
    }
    drawPath(path, color)
}

internal fun DrawScope.poplar(sky: WindowScenery, x: Float, y: Float, height: Float) {
    val leaves = sky.ink(0xFF538565, 0xFF112F33)
    val w = height * 0.16f
    panel(sky.ink(0xFF756151, 0xFF15272E), x - 1f, y - height * 0.4f, 2f, height * 0.4f)
    drawOval(leaves, Offset(x - w, y - height), Size(w * 2f, height * 0.83f))
    drawOval(sky.snowOn(sky.ink(0xFF83A95D, 0xFF214445)), Offset(x - w, y - height), Size(w * 1.55f, height * 0.63f))
}

private fun DrawScope.city(sky: WindowScenery, depth: SceneryDepth, landmark: Boolean) {
    when (depth) {
        SceneryDepth.FAR -> {
            val far = sky.ink(0xFF789AB4, 0xFF436283, 0.44f)
            val random = Random(42)
            repeat(30) { i ->
                val top = 59f + random.nextInt(25)
                panel(far, i * 16f, top, 15f, 102f - top, 1f)
            }
            val glass = sky.ink(0xFF7495A6, 0xFF263A56, 0.12f)
            val side = sky.ink(0xFF5B7D91, 0xFF1A2C45)
            val lamp = sky.ink(0xFFCBDADB, 0xFFFFD595)
            for ((i, top) in listOf(75f, 66f, 54f, 70f, 83f, 58f, 46f, 62f, 79f, 66f, 59f, 76f, 65f, 53f, 68f).withIndex()) {
                val x = 3f + 32f * i
                val w = if (i % 3 == 0) 29f else 22f
                panel(side, x + 5f, top - 3f, w * 0.5f, 4f)
                panel(side, x, top, w, 106f - top, 1f)
                panel(glass, x, top, w * 0.74f, 106f - top, 1f)
                repeat(((99f - top) / 5f).toInt()) { row ->
                    repeat(3) { col ->
                        if (random.nextInt(5) < 2) {
                            panel(lamp, x + 2f + 5f * col, top + 3f + 5f * row, 3f, 1.7f, 0.3f)
                        }
                    }
                }
            }
            band(100f, side)
        }
        SceneryDepth.MIDDLE -> {
            val steel = sky.ink(0xFF506A76, 0xFF192938)
            val rim = sky.ink(0xFFBCC7C0, 0xFF556276)
            repeat(6) { i ->
                val x = 20f + i * 80f
                panel(steel, x, 91f, 6f, 26f)
                panel(rim, x, 91f, 3f, 26f)
                panel(steel, x + 2f, 76f, 1.3f, 13f)
                panel(sky.ink(0xFFE8F3EB, 0xFFFFDC9B), x + 2f, 75f, 8f, 1.6f, 0.8f)
                if (sky.springFestival && i % 3 == (if (landmark) 2 else 1)) {
                    festivalLantern(x + 7.5f, 76f, 6f, sky)
                }
            }
            band(87f, sky.snowOn(rim), 91f)
            band(91f, steel, 94f)
        }
        SceneryDepth.NEAR -> {
            val shade = sky.ink(0xFF466D62, 0xFF10232C)
            repeat(16) { i ->
                drawCircle(sky.snowOn(shade), 14f, Offset(15f + i * 30f, 114f - i % 3 * 4f))
            }
            band(109f, shade)
            for (x in listOf(74f, 92f, 298f, 422f)) poplar(sky, x, 111f, 34f)
        }
    }
}

private fun DrawScope.fields(sky: WindowScenery, depth: SceneryDepth) {
    when (depth) {
        SceneryDepth.FAR -> {
            ridge(sky, sky.ridge, 83f) {
                cubicTo(54f, 83f, 98f, 69f, 153f, 73f)
                cubicTo(262f, 81f, 289f, 67f, 326f, 70f)
                cubicTo(393f, 76f, 413f, 83f, SCENERY_WIDTH, 83f)
            }
            val blade = sky.ink(0xFFF8F8E9, 0xFF86A4AC)
            for ((i, x) in listOf(56f, 115f, 228f, 316f, 382f).withIndex()) {
                val y = 60f + i % 2 * 9f
                panel(blade, x - 1f, y, 2f, 90f - y)
                repeat(3) { arm ->
                    rotate(arm * 120f + i * 40f, Offset(x, y)) {
                        shape(blade) {
                            moveTo(x - 1f, y)
                            lineTo(x, y - 14f)
                            lineTo(x + 1.5f, y - 4f)
                            lineTo(x + 1f, y)
                        }
                    }
                }
            }
        }
        SceneryDepth.MIDDLE -> {
            val corn = sky.snowOn(sky.ink(0xFFEBC366, 0xFF465039))
            val green = sky.snowOn(sky.ink(0xFFA6BC63, 0xFF29483D))
            band(85f, green)
            band(89f, corn, 98f)
            repeat(4) { i ->
                val x = i * 120f
                shape(corn) {
                    moveTo(x + 46f, 100f)
                    lineTo(x + 82f, 100f)
                    lineTo(x + 114f, 120f)
                    lineTo(x + 7f, 120f)
                }
            }
            band(106f, green, 108f)
        }
        SceneryDepth.NEAR -> {
            val grass = sky.snowOn(sky.ink(0xFF7A9A4D, 0xFF1F3933))
            band(119f, grass)
            for ((i, x) in listOf(23f, 39f, 158f, 183f, 196f, 318f, 406f).withIndex()) {
                poplar(sky, x, 120f, 36f + (i % 3) * 9f)
            }
        }
    }
}

private fun DrawScope.ripples(sky: WindowScenery, y: Float, seed: Int) {
    val random = Random(seed)
    val glint = sky.ink(0xFFE8FBF5, 0xFF8CAEB1).copy(alpha = 0.6f)
    repeat(44) {
        panel(glint, 2f + random.nextFloat() * 450f, y + random.nextFloat() * 38f, 4f + random.nextFloat() * 22f, 1.2f, 0.6f)
    }
}

private fun DrawScope.waterside(sky: WindowScenery, depth: SceneryDepth, landmark: Boolean) {
    when (depth) {
        SceneryDepth.FAR -> ridge(sky, sky.ridge, 76f) {
            cubicTo(60f, 76f, 66f, 57f, 123f, 64f)
            cubicTo(207f, 79f, 252f, 80f, 320f, 62f)
            cubicTo(397f, 43f, 396f, 76f, SCENERY_WIDTH, 76f)
        }
        SceneryDepth.MIDDLE -> {
            val wall = sky.ink(0xFFF9F5E5, 0xFF60787E)
            val roof = sky.ink(0xFF405761, 0xFF132835)
            val glow = sky.ink(0xFF648184, 0xFFFFCE86)
            band(86f, sky.hill)
            band(91f, sky.ink(0xFF85BFB8, 0xFF21434F))
            for (x in listOf(26f, 136f, 174f, 298f, 427f)) poplar(sky, x, 89f, 28f)
            val litHouse = if (landmark) 0 else 2
            for ((i, x) in listOf(34f, 63f, 91f, 184f, 220f, 252f, 321f, 354f, 385f).withIndex()) {
                val y = 66f + (i * 7) % 13
                panel(wall, x, y, 29f, 90f - y)
                shape(sky.snowOn(roof)) {
                    moveTo(x - 5f, y + 1f)
                    quadraticTo(x + 2f, y + 2f, x + 6f, y - 6f)
                    lineTo(x + 23f, y - 6f)
                    quadraticTo(x + 27f, y + 2f, x + 34f, y + 1f)
                    lineTo(x + 32f, y + 4f)
                    lineTo(x - 3f, y + 4f)
                }
                for (dx in listOf(4f, 19f)) {
                    panel(glow, x + dx, y + 6f, 5f, 5f)
                    panel(wall, x + dx + 2f, y + 6f, 1f, 5f)
                    panel(glow.copy(alpha = 0.45f), x + dx, 94f, 5f, 2f)
                }
                val seal = sky.zodiac?.takeIf { i == 1 || i == 7 }
                val doorWidth = if (seal != null) 8f else 6f
                panel(roof, x + 14f - doorWidth / 2f, 82f, doorWidth, 8f)
                if (seal != null) drawZodiacSeal(x + 14f, 86f, 7f, seal, sky.night, sky.leftward)
                panel(wall.copy(alpha = 0.33f), x, 91f, 29f, 9f + i % 4)
                if (sky.springFestival && i % 3 == litHouse) {
                    // 灯挂在门楣上方，夜色中的倒影被水纹打散。
                    festivalLantern(x + 14f, y + 3.5f, 6.2f, sky)
                    if (sky.night) {
                        panel(Color(0x80FF8455), x + 11f, 96f, 6f, 1.5f)
                        panel(Color(0x52FF8455), x + 13f, 100f, 4f, 1f)
                    }
                }
            }
            ripples(sky, 94f, 59)
        }
        SceneryDepth.NEAR -> {
            val stone = sky.ink(0xFF768980, 0xFF203441)
            if (landmark) {
                val x = 166f
                shape(stone) {
                    moveTo(x, 117f)
                    cubicTo(x + 35f, 65f, x + 91f, 65f, x + 126f, 117f)
                    lineTo(x + 92f, 117f)
                    cubicTo(x + 89f, 79f, x + 37f, 79f, x + 34f, 117f)
                }
            } else {
                for (x in listOf(78f, 94f, 325f)) poplar(sky, x, 117f, 40f)
            }
            band(116f, sky.snowOn(sky.ink(0xFF558473, 0xFF182F35)))
        }
    }
}

private fun DrawScope.mountains(sky: WindowScenery, depth: SceneryDepth) {
    when (depth) {
        SceneryDepth.FAR -> ridge(sky, sky.ink(0xFF698E9F, 0xFF546A7A, 0.33f), 73f) {
            cubicTo(40f, 73f, 46f, 51f, 76f, 54f)
            cubicTo(99f, 56f, 107f, 78f, 134f, 70f)
            lineTo(175f, 53f)
            quadraticTo(191f, 36f, 211f, 54f)
            lineTo(267f, 76f)
            cubicTo(339f, 86f, 347f, 41f, 385f, 54f)
            cubicTo(417f, 60f, 442f, 73f, SCENERY_WIDTH, 73f)
        }
        SceneryDepth.MIDDLE -> {
            ridge(sky, sky.hill, 87f) {
                cubicTo(66f, 87f, 71f, 59f, 129f, 62f)
                cubicTo(182f, 67f, 181f, 98f, 238f, 90f)
                cubicTo(267f, 86f, 300f, 53f, 335f, 64f)
                cubicTo(405f, 87f, 448f, 87f, SCENERY_WIDTH, 87f)
            }
            val haze = sky.horizon.copy(alpha = 0.42f)
            for (x in listOf(29f, 172f, 378f)) {
                panel(haze, x, 78f, 66f, 2.3f, 1.15f)
                panel(haze, x + 30f, 82f, 47f, 1.3f, 0.65f)
            }
        }
        SceneryDepth.NEAR -> {
            val pine = sky.ink(0xFF366E62, 0xFF142F33)
            ridge(sky, pine, 102f) {
                cubicTo(72f, 102f, 110f, 128f, 221f, 103f)
                cubicTo(323f, 79f, 363f, 102f, SCENERY_WIDTH, 102f)
            }
            val random = Random(158)
            repeat(26) { i ->
                val x = 12f + i * 18f + random.nextFloat() * 5f
                val y = 101f - random.nextFloat() * 25f
                for (j in 0..2) {
                    val top = y + j * 8f
                    val w = 5f + j * 2f
                    shape(if (j == 0) sky.snowOn(pine) else pine) {
                        moveTo(x, top)
                        lineTo(x + w, top + w * 2.7f)
                        lineTo(x - w, top + w * 2.7f)
                    }
                }
            }
        }
    }
}

private fun DrawScope.coast(sky: WindowScenery, depth: SceneryDepth, landmark: Boolean) {
    when (depth) {
        SceneryDepth.FAR -> {
            val island = sky.ink(0xFF588D9C, 0xFF365165, 0.29f)
            for (x in listOf(15f, 118f, 344f)) {
                shape(island) {
                    moveTo(x, 78f)
                    cubicTo(x + 29f, 74f, x + 49f, 55f, x + 78f, 72f)
                    lineTo(x + 99f, 78f)
                }
            }
        }
        // 海面、倒影与帆船同速移动，远处岛屿留在天际线层。
        SceneryDepth.MIDDLE -> {
            drawRect(
                Brush.verticalGradient(
                    listOf(sky.ink(0xFF74BECA, 0xFF28536B), sky.ink(0xFF388596, 0xFF0E283D)),
                    startY = 77f, endY = 127f,
                ),
                Offset(-0.5f, 77f), Size(SCENERY_WIDTH + 1f, 70f),
            )
            ripples(sky, 78f, 129)
            val sail = sky.ink(0xFFFFF9E8, 0xFF95AEC0)
            val hull = sky.ink(0xFF4B7084, 0xFF142C43)
            for ((i, x) in listOf(85f, 170f, 274f, 414f).withIndex()) {
                translate(x, if (i % 2 == 0) 94f else 84f) {
                    scale(if (i % 2 == 0) 1f else 0.64f, Offset.Zero) {
                        shape(sail) {
                            moveTo(0f, -23f)
                            lineTo(0f, -3f)
                            lineTo(-11f, -3f)
                            moveTo(1.5f, -19f)
                            lineTo(10f, -3f)
                            lineTo(1.5f, -3f)
                        }
                        shape(hull) {
                            moveTo(-14f, -1.5f)
                            lineTo(13f, -1.5f)
                            lineTo(9f, 2f)
                            lineTo(-10f, 2f)
                        }
                        panel(sail.copy(alpha = 0.65f), -7f, 4f, 24f, 1.2f, 0.6f)
                    }
                }
            }
        }
        SceneryDepth.NEAR -> {
            val rock = sky.ink(0xFF486F78, 0xFF142839)
            if (!landmark) {
                ridge(sky, rock, 128f) {
                    cubicTo(110f, 128f, 320f, 104f, 365f, 113f)
                    cubicTo(420f, 121f, 438f, 128f, SCENERY_WIDTH, 128f)
                }
                return
            }
            val white = sky.ink(0xFFF8ECD6, 0xFF8E9EAD)
            val red = sky.ink(0xFFC36B54, 0xFF91483D)
            panel(white, 206f, 70f, 11f, 34f)
            panel(red, 206f, 79f, 11f, 6f)
            panel(red, 206f, 91f, 11f, 6f)
            panel(rock, 203f, 68f, 17f, 3f)
            if (sky.night) {
                val lamp = Offset(211.5f, 64f)
                drawCircle(Brush.radialGradient(listOf(Color(0x69FFD386), Color.Transparent), lamp, 22f), 22f, lamp)
            }
            panel(sky.ink(0xFFFBF3DD, 0xFFFFCE82), 207f, 61f, 9f, 7f)
            shape(red) {
                moveTo(203f, 61f)
                lineTo(211.5f, 55f)
                lineTo(220f, 61f)
            }
            ridge(sky, rock, 128f) {
                cubicTo(125f, 128f, 139f, 99f, 215f, 99f)
                cubicTo(251f, 99f, 270f, 128f, 324f, 128f)
            }
        }
    }
}

private fun DrawScope.desert(sky: WindowScenery, depth: SceneryDepth) {
    when (depth) {
        SceneryDepth.FAR -> {
            val clay = sky.ink(0xFFC68762, 0xFF715051, 0.24f)
            val shade = sky.ink(0xFFAD6851, 0xFF503F49, 0.27f)
            band(84f, clay)
            for ((i, x) in listOf(10f, 80f, 184f, 257f, 363f).withIndex()) {
                val y = 52f + i * 13 % 22
                shape(clay) {
                    moveTo(x, 86f)
                    lineTo(x + 18f, y + 14f)
                    lineTo(x + 25f, y)
                    lineTo(x + 58f, y)
                    lineTo(x + 64f, 71f)
                    lineTo(x + 95f, 86f)
                }
                shape(shade) {
                    moveTo(x + 48f, y)
                    lineTo(x + 58f, y)
                    lineTo(x + 64f, 71f)
                    lineTo(x + 81f, 81f)
                    lineTo(x + 57f, 77f)
                }
                panel(shade, x + 24f, y + 5f, 28f, 1.5f)
            }
        }
        SceneryDepth.MIDDLE -> {
            ridge(sky, sky.ink(0xFFF0C27D, 0xFF795C4E), 91f) {
                cubicTo(74f, 91f, 84f, 71f, 163f, 79f)
                cubicTo(294f, 103f, 306f, 67f, 391f, 77f)
                quadraticTo(444f, 91f, SCENERY_WIDTH, 91f)
            }
        }
        SceneryDepth.NEAR -> {
            val sand = sky.ink(0xFFD69C64, 0xFF473941)
            ridge(sky, sand, 108f) {
                cubicTo(77f, 108f, 102f, 81f, 216f, 100f)
                cubicTo(307f, 116f, 365f, 108f, SCENERY_WIDTH, 108f)
            }
            val brush = sky.ink(0xFF8F7548, 0xFF2D2D38)
            for (x in listOf(26f, 94f, 118f, 248f, 394f)) {
                for (i in -1..1) drawLine(brush, Offset(x, 114f), Offset(x + i * 5f, 106f + i * i * 3f), 2f)
            }
        }
    }
}

private fun DrawScope.tunnel(sky: WindowScenery) {
    val lining = sky.tone(Color(0xFF263143), Color(0xFF171F30))
    val joint = lerp(lining, Color.Black, 0.26f)
    band(28f, lining)
    band(83f, joint, 89f)
    band(100f, joint)
    repeat(10) { i -> panel(joint, 18f + i * 48f, 28f, 2f, 74f) }
    repeat(3) { i ->
        val x = 68f + i * 160f
        val center = Offset(x, 67f)
        drawCircle(Brush.radialGradient(listOf(Color(0x38FFC477), Color.Transparent), center, 32f), 32f, center)
        panel(CabinLight, x - 11f, 66f, 22f, 2f, 1f)
    }
}

/** 玻璃上的车内灯影固定在窗框内，不随洞壁后退。 */
internal fun DrawScope.drawTunnelReflection(cabin: CarriageLayout) {
    for (x in cabin.windowStarts) {
        val w = cabin.windowWidth(x)
        panel(AisleLight.copy(alpha = 0.12f), x + w * 0.17f, 42f, w * 0.66f, 3.5f, 1.75f)
        panel(AisleLight.copy(alpha = 0.07f), x + w * 0.22f, 48f, w * 0.56f, 2f, 1f)
    }
}
