package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import com.hsr.railfocus.domain.model.WindowLandscape
import com.hsr.railfocus.domain.model.WindowLandscape.CITY
import com.hsr.railfocus.domain.model.WindowLandscape.COAST
import com.hsr.railfocus.domain.model.WindowLandscape.DESERT
import com.hsr.railfocus.domain.model.WindowLandscape.FIELDS
import com.hsr.railfocus.domain.model.WindowLandscape.MOUNTAINS
import com.hsr.railfocus.domain.model.WindowLandscape.TUNNEL
import com.hsr.railfocus.domain.model.WindowLandscape.WATERSIDE
import kotlin.math.roundToInt
import kotlin.random.Random

private val junctionOrder = listOf(CITY, MOUNTAINS, FIELDS, DESERT, WATERSIDE, COAST)
private const val RIGHT = JUNCTION_WIDTH + 0.5f
private const val BASE = WINDOW_BOTTOM + 8f

/** 仅中景画出接壤地带。统一把高地放在左侧、开阔水面放在右侧，反向经过时整段镜像。 */
internal fun DrawScope.drawLandscapeJunction(
    from: WindowLandscape, to: WindowLandscape, sky: WindowScenery, origin: Float,
) {
    if (from == TUNNEL || to == TUNNEL) return
    if (from == to) {
        scale(JUNCTION_WIDTH / SCENERY_WIDTH, 1f, Offset.Zero) {
            drawLandscapeTile(from, sky, SceneryDepth.MIDDLE, landmark = false)
        }
        return
    }
    val reverse = junctionOrder.indexOf(from) > junctionOrder.indexOf(to)
    val left = if (reverse) to else from
    val right = if (reverse) from else to
    val variation = Random(origin.roundToInt() xor (left.ordinal * 79 + right.ordinal * 163))
    val join = 140f + variation.nextFloat() * 40f
    val alternate = variation.nextBoolean()
    clipRect(-0.5f, 0f, RIGHT, BASE) {
        scale(if (reverse) -1f else 1f, 1f, Offset(JUNCTION_WIDTH / 2f, 0f)) {
            if (left == WATERSIDE && right == COAST) {
                estuary(sky, join)
            } else {
                // 右侧多铺 32，起始边藏在左侧的坡顶后面。坡脚斜向伸入水面或下一个山谷。
                farBank(right, sky, join - 32f, alternate)
                drawMiddleBank(left, sky, join, alternate)
                if (left == FIELDS && right == WATERSIDE && alternate) {
                    // 村舍留在田埂一侧。反向绘制河岸时，门上的福字仍要正读。
                    val village = if (reverse && sky.springFestival) sky.copy(leftward = !sky.leftward) else sky
                    val tile = sky.ink(0xFF475E6C, 0xFF24344B)
                    railsideCottage(village, join - 46f, 88f, 0.58f, tile)
                    railsideCottage(village, join - 22f, 91f, 0.78f, tile)
                }
            }
        }
    }
}

private fun DrawScope.farBank(scene: WindowLandscape, sky: WindowScenery, x: Float, alternate: Boolean) {
    when (scene) {
        MOUNTAINS -> {
            shape(sky.mountainMiddle) {
                moveTo(x, 91f)
                cubicTo(x + 48f, 91f, 216f, if (alternate) 58f else 76f, 256f, 75f)
                cubicTo(288f, 86f, 298f, 87f, RIGHT, 87f)
                lineTo(RIGHT, BASE)
                lineTo(x, BASE)
            }
            shape(sky.mountainFront) {
                moveTo(x, 106f)
                cubicTo(x + 61f, 101f, 241f, 83f, 268f, 90f)
                quadraticTo(294f, 96f, RIGHT, 96f)
                lineTo(RIGHT, BASE)
                lineTo(x, BASE)
            }
        }
        FIELDS -> {
            panel(sky.fieldGreen, x, 88f, RIGHT - x, BASE - 88f)
            panel(sky.fieldGold, x, 92f, RIGHT - x, 7f)
            shape(sky.fieldGold) {
                moveTo(x + 95f, 111f)
                quadraticTo(246f, 106f, 308f, 107f)
                quadraticTo(244f, 110f, x + 71f, 122f)
            }
        }
        DESERT -> {
            shape(sky.duneLight) {
                moveTo(x, 96f)
                cubicTo(x + 72f, if (alternate) 81f else 95f, 235f, 93f, 271f, 98f)
                cubicTo(291f, 101f, 294f, 104f, RIGHT, 104f)
                lineTo(RIGHT, BASE)
                lineTo(x, BASE)
            }
            shape(sky.duneShade) {
                moveTo(x, 125f)
                cubicTo(186f, 121f, 256f, 119f, RIGHT, 119f)
                lineTo(RIGHT, BASE)
                lineTo(x, BASE)
            }
        }
        WATERSIDE -> panel(sky.lakeBlue, x, 90f, RIGHT - x, BASE - 90f)
        COAST -> {
            panel(sky.seaBlue, x, SEA_LINE, RIGHT - x, BASE - SEA_LINE)
            shape(sky.seaShallow) {
                moveTo(x, 114f)
                cubicTo(202f, 112f, 240f, 109f, RIGHT, 109f)
                lineTo(RIGHT, BASE)
                lineTo(x, BASE)
            }
            shape(sky.ink(0xFFFFFBEF, 0xFF779AA4)) {
                moveTo(220f, 122f)
                quadraticTo(252f, 118f, 309f, 118f)
                quadraticTo(270f, 121f, 220f, 122f)
            }
        }
        CITY, TUNNEL -> Unit
    }
}

private fun DrawScope.estuary(sky: WindowScenery, x: Float) {
    val surface = Path().apply {
        moveTo(-0.5f, 90f)
        cubicTo(x - 36f, 90f, x + 31f, SEA_LINE, RIGHT, SEA_LINE)
        lineTo(RIGHT, BASE)
        lineTo(-0.5f, BASE)
        close()
    }
    drawPath(surface, Brush.horizontalGradient(listOf(sky.lakeBlue, sky.seaBlue), x - 74f, x + 73f))
    shape(sky.seaShallow) {
        moveTo(x - 84f, BASE)
        cubicTo(x - 37f, 108f, 242f, 109f, RIGHT, 109f)
        lineTo(RIGHT, BASE)
    }
}
