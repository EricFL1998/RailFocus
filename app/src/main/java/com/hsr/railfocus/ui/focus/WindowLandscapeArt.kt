package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import com.hsr.railfocus.domain.model.WindowLandscape

internal const val SCENERY_WIDTH = 480f
internal const val JUNCTION_WIDTH = 320f
internal const val PORTAL_WIDTH = 240f

internal enum class SceneryDepth(val speed: Int, val pan: Float, val turn: Float) {
    FAR(1, 0.82f, 22f), MIDDLE(3, 0.42f, 15f), NEAR(8, 0.12f, 7f),
}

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
        WindowLandscape.FIELDS -> fields(sky, depth, landmark)
        WindowLandscape.WATERSIDE -> waterside(sky, depth, landmark)
        WindowLandscape.MOUNTAINS -> mountains(sky, depth, landmark)
        WindowLandscape.COAST -> coast(sky, depth, landmark)
        WindowLandscape.DESERT -> desert(sky, depth, landmark)
        WindowLandscape.TUNNEL -> tunnel(sky)
    }
}

private fun DrawScope.band(y: Float, color: Color, bottom: Float = WINDOW_BOTTOM + 8f) {
    panel(color, -0.5f, y, SCENERY_WIDTH + 1f, bottom - y)
}

internal fun DrawScope.shape(color: Color, outline: Path.() -> Unit) {
    drawPath(Path().apply(outline), color)
}

internal val WindowScenery.fieldGreen get() = snowOn(ink(0xFFB2BE67, 0xFF334B42))
internal val WindowScenery.fieldGold get() = snowOn(ink(0xFFF5CF72, 0xFF685939))
internal val WindowScenery.lakeBlue get() = ink(0xFF91D1E7, 0xFF183C52)
internal val WindowScenery.duneLight get() = snowOn(ink(0xFFFFD38D, 0xFF815E52))
internal val WindowScenery.duneShade get() = ink(0xFFDF904F, 0xFF513F49)

private fun DrawScope.ground(color: Color, y: Float, contour: Path.() -> Unit) {
    shape(color) {
        moveTo(-0.5f, y)
        contour()
        lineTo(SCENERY_WIDTH + 0.5f, y)
        lineTo(SCENERY_WIDTH + 0.5f, WINDOW_BOTTOM + 8f)
        lineTo(-0.5f, WINDOW_BOTTOM + 8f)
    }
}

private fun DrawScope.fields(sky: WindowScenery, depth: SceneryDepth, landmark: Boolean) {
    when (depth) {
        SceneryDepth.FAR -> {
            val peak = if (landmark) 57f else 68f
            ground(sky.ink(0xFF94C2CA, 0xFF304961, 0.18f), 79f) {
                cubicTo(107f, 79f, 132f, peak, 235f, 71f)
                cubicTo(307f, 81f, 406f, 79f, SCENERY_WIDTH, 79f)
            }
            if (landmark) {
                val x = 177f
                val blade = sky.ink(0xFFFFFDF1, 0xFF8CABB5)
                panel(blade, x - 1f, 59f, 2f, 32f)
                repeat(3) { arm ->
                    rotate(arm * 120f - 33f, Offset(x, 59f)) {
                        shape(blade) {
                            moveTo(x, 59f)
                            quadraticTo(x - 2f, 56f, x, 44f)
                            quadraticTo(x + 2f, 56f, x, 59f)
                        }
                    }
                }
                drawCircle(blade, 1.5f, Offset(x, 59f))
                val grove = sky.ink(0xFF6E967C, 0xFF263E48, 0.14f)
                for (i in 0..5) drawCircle(grove, 4f + (i * 5) % 4, Offset(x - 39f + i * 6f, 88f))
            }
        }
        SceneryDepth.MIDDLE -> {
            // 田界顺着地势转弯，左右接缝为同一块黄田，水渠两端均收进田埂。
            val gold = sky.fieldGold
            val straw = lerp(gold, sky.light, if (sky.night) 0.06f else 0.16f)
            band(88f, sky.fieldGreen)
            scale(if (landmark) 1f else -1f, 1f, Offset(SCENERY_WIDTH / 2f, 0f)) {
                shape(gold) {
                    moveTo(-0.5f, 92f)
                    cubicTo(137f, 92f, 190f, 103f, 295f, 99f)
                    quadraticTo(164f, 112f, -0.5f, 99f)
                }
                shape(gold) {
                    moveTo(-0.5f, 92f)
                    quadraticTo(78f, 91f, 142f, 95f)
                    quadraticTo(49f, 95f, -0.5f, 99f)
                    moveTo(480.5f, 92f)
                    cubicTo(330f, 92f, 189f, 104f, 71f, 122f)
                    lineTo(238f, 129f)
                    quadraticTo(347f, 102f, 480.5f, 99f)
                }
                shape(lerp(sky.fieldGreen, straw, 0.42f)) {
                    moveTo(175f, 92f)
                    quadraticTo(247f, 88f, 390f, 89f)
                    lineTo(266f, 96f)
                }
                if (landmark) {
                    shape(sky.ink(0xFF91C6D7, 0xFF244158)) {
                        moveTo(399f, 88f)
                        cubicTo(434f, 97f, 263f, 105f, 172f, 107f)
                        quadraticTo(121f, 109f, 87f, 115f)
                        cubicTo(200f, 107f, 448f, 101f, 399f, 88f)
                    }
                }
            }
            if (sky.springFestival) railsideCottage(sky, if (landmark) 255f else 147f, 94f, 0.72f)
        }
        SceneryDepth.NEAR -> {
            val olive = sky.snowOn(sky.ink(0xFF99A256, 0xFF203B35))
            ground(olive, 122f) {
                cubicTo(127f, 122f, 169f, if (landmark) 108f else 135f, 260f, 119f)
                cubicTo(337f, 116f, 414f, 122f, SCENERY_WIDTH, 122f)
            }
            val leaf = sky.ink(0xFF697634, 0xFF19312F)
            vergeGrasses(sky, if (landmark) 11 else 31, 131f, leaf, lerp(leaf, olive, 0.42f), 2, 10f)
            if (landmark) outcrop(sky, 211f, 132f, 14f, 8f, sky.ink(0xFF98744F, 0xFF443D3C))
        }
    }
}

private fun DrawScope.desert(sky: WindowScenery, depth: SceneryDepth, landmark: Boolean) {
    when (depth) {
        SceneryDepth.FAR -> {
            val clay = sky.ink(0xFFD69882, 0xFF6E4B52, 0.18f)
            val x = if (landmark) 60f else 295f
            band(98f, clay)
            shape(lerp(clay, sky.horizon, 0.38f)) {
                moveTo(152f, 99f)
                quadraticTo(190f, 94f, 196f, 86f)
                lineTo(258f, 86f)
                quadraticTo(264f, 97f, 339f, 99f)
            }
            shape(clay) {
                moveTo(x - 54f, 99f)
                cubicTo(x - 10f, 92f, x - 18f, 94f, x, 75f)
                lineTo(x + 55f, 75f)
                quadraticTo(x + 60f, 91f, x + 100f, 91f)
                quadraticTo(x + 108f, 96f, x + 149f, 99f)
            }
        }
        SceneryDepth.MIDDLE -> {
            val peak = if (landmark) 265f else 152f
            val y = if (landmark) 75f else 89f
            val sand = sky.duneLight
            ground(sand, 104f) {
                cubicTo(98f, 104f, peak - 63f, y, peak, y)
                cubicTo(peak + 59f, y, 394f, 104f, SCENERY_WIDTH, 104f)
            }
            ground(sky.duneShade, 119f) {
                cubicTo(115f, 119f, peak - 23f, y, peak + 1f, y)
                cubicTo(peak + 52f, y, 327f, 119f, SCENERY_WIDTH, 119f)
            }
            // 春节时仅在小型养路房的屋檐下挂灯。
            if (sky.springFestival) {
                val x = if (landmark) 116f else 295f
                panel(sky.ink(0xFFCC9267, 0xFF684B49), x, 95f, 24f, 12f)
                panel(sky.ink(0xFFFFDDA6, 0xFF96705D), x - 1f, 94f, 26f, 2f)
                panel(sky.ink(0xFF8A624A, 0xFFFFD28B), x + 5f, 99f, 5f, 8f)
                festivalLantern(x + 20f, 96f, 6f, sky)
            }
        }
        SceneryDepth.NEAR -> {
            val sand = sky.snowOn(sky.ink(0xFFECAA68, 0xFF513D45))
            val rock = sky.ink(0xFFAC6344, 0xFF4A3438)
            ground(sand, 121f) {
                cubicTo(125f, 121f, 125f, 116f, 248f, 119f)
                quadraticTo(354f, 121f, SCENERY_WIDTH, 121f)
            }
            val x = if (landmark) 73f else 318f
            drawOval(rock.copy(alpha = 0.32f), Offset(x - 7f, 129f), Size(44f, 2.3f))
            outcrop(sky, x, 130f, 20f, 11f, rock)
            outcrop(sky, x + 22f, 130f, 10f, 5.5f, rock)
            vergeGrasses(sky, if (landmark) 74 else 86, 128f, rock, sky.ink(0xFFBA8238, 0xFF58453D), 2, 12f)
        }
    }
}
