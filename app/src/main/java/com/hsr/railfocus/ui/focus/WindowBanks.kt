package com.hsr.railfocus.ui.focus

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import com.hsr.railfocus.domain.model.WindowLandscape
import com.hsr.railfocus.domain.model.WindowLandscape.CITY
import com.hsr.railfocus.domain.model.WindowLandscape.COAST
import com.hsr.railfocus.domain.model.WindowLandscape.DESERT
import com.hsr.railfocus.domain.model.WindowLandscape.FIELDS
import com.hsr.railfocus.domain.model.WindowLandscape.MOUNTAINS
import com.hsr.railfocus.domain.model.WindowLandscape.TUNNEL
import com.hsr.railfocus.domain.model.WindowLandscape.WATERSIDE

private const val BANK_END = WINDOW_BOTTOM + 8f
private const val BLEED = -0.5f

/** 岸线从左端水平切入，在 x - 32 处高于对岸。坡脚回折形成小水湾，避免两个直角地块碰在一起。 */
private fun DrawScope.bank(
    color: Color, y: Float, x: Float, alternate: Boolean, contour: Path.() -> Unit,
) {
    shape(color) {
        moveTo(BLEED, y)
        contour()
        if (alternate) {
            cubicTo(x + 5f, 84f, x + 1f, 100f, x + 51f, 104f)
            cubicTo(x + 33f, 109f, x - 12f, 108f, x + 8f, 119f)
            quadraticTo(x + 26f, 129f, x + 96f, BANK_END)
        } else {
            cubicTo(x + 12f, 84f, x + 20f, 99f, x + 28f, 105f)
            cubicTo(x + 45f, 118f, x - 17f, 121f, x + 64f, BANK_END)
        }
        lineTo(BLEED, BANK_END)
    }
}

internal fun DrawScope.drawMiddleBank(
    from: WindowLandscape, sky: WindowScenery, x: Float, alternate: Boolean,
) {
    when (from) {
        CITY -> {
            bank(sky.cityFloor, 100f, x, alternate) {
                cubicTo(62f, 100f, x - 69f, 84f, x - 32f, 84f)
            }
            bridgeApproach(sky, x, alternate)
        }
        MOUNTAINS -> {
            shape(sky.mountainMiddle) {
                moveTo(BLEED, 87f)
                cubicTo(51f, 87f, 58f, if (alternate) 52f else 69f, x - 44f, 72f)
                cubicTo(x + 3f, 81f, x + 35f, 77f, x + 67f, 92f)
                quadraticTo(x + 42f, 97f, x - 12f, 96f)
                lineTo(BLEED, 108f)
            }
            bank(sky.mountainFront, 96f, x, alternate) {
                cubicTo(41f, 96f, x - 87f, 84f, x - 32f, 84f)
            }
            if (sky.springFestival) festivalHut(sky, 53f, 95f)
        }
        FIELDS -> {
            bank(sky.fieldGreen, 88f, x, alternate) {
                cubicTo(57f, 88f, x - 60f, 84f, x - 32f, 84f)
            }
            shape(sky.fieldGold) {
                moveTo(BLEED, 92f)
                cubicTo(47f, 92f, x - 47f, 90f, x - 4f, 94f)
                quadraticTo(66f, 99f, BLEED, 99f)
            }
            shape(sky.fieldGold) {
                moveTo(12f, 112f)
                quadraticTo(69f, 106f, x - 3f, 108f)
                quadraticTo(79f, 115f, 12f, 112f)
            }
            if (sky.springFestival) festivalHut(sky, x - 83f, 91f)
        }
        DESERT -> {
            bank(sky.duneLight, 104f, x, alternate) {
                cubicTo(54f, 104f, x - 74f, 84f, x - 32f, 84f)
            }
            shape(sky.duneShade) {
                moveTo(BLEED, 119f)
                cubicTo(60f, 119f, x - 83f, 95f, x - 32f, 84f)
                cubicTo(x - 72f, 99f, x - 36f, 128f, x + 33f, BANK_END)
                lineTo(BLEED, BANK_END)
            }
        }
        WATERSIDE, COAST, TUNNEL -> Unit
    }
}

private fun DrawScope.bridgeApproach(sky: WindowScenery, x: Float, alternate: Boolean) {
    val block = sky.ink(0xFF9DB3C5, 0xFF2C415B)
    val glass = sky.ink(0xFFF6F0E3, 0xFFFFD99D)
    val pier = lerp(sky.bridgeShade, sky.bridgeDeck, 0.53f)
    val shop = if (alternate) 17f else 43f
    panel(block, shop, 89f, 46f, 18f, 1.2f)
    panel(glass, shop + 6f, 94f, 25f, 1.6f, 0.7f)
    panel(glass, shop + 6f, 98f, 17f, 1.6f, 0.7f)
    shape(pier) {
        moveTo(36f, 109f)
        quadraticTo(36f, 114f, 43f, 115f)
        lineTo(43f, BANK_END)
        lineTo(49f, BANK_END)
        lineTo(49f, 115f)
        quadraticTo(56f, 114f, 56f, 109f)
    }
    cityStreetLight(sky, if (alternate) 83f else 23f, 104f)
    fun road(y: Float, color: Color) = shape(color) {
        moveTo(BLEED, y)
        cubicTo(73f, y, x - 54f, y - 2f, x - 14f, y - 5f)
        lineTo(x - 14f, y - 1f)
        cubicTo(x - 54f, y + 2f, 73f, y + 4f, BLEED, y + 4f)
    }
    road(108f, sky.bridgeShade)
    road(105f, sky.bridgeDeck)
    // 桥头藏入低坡。坡脚始终停在岸线内，不横切海面。
    shape(sky.ink(0xFF7DA580, 0xFF203D42)) {
        moveTo(26f, BANK_END)
        quadraticTo(55f, 112f, x - 58f, 115f)
        cubicTo(x - 55f, 99f, x - 23f, 87f, x - 9f, 101f)
        quadraticTo(x + 2f, 109f, x - 12f, 123f)
        quadraticTo(x + 7f, 129f, x + 32f, BANK_END)
    }
}

internal fun DrawScope.festivalHut(sky: WindowScenery, x: Float, y: Float) {
    panel(sky.ink(0xFFE8D9BC, 0xFF506077), x - 10f, y - 8f, 20f, 9f)
    shape(sky.snowOn(sky.ink(0xFFA96045, 0xFF623D43))) {
        moveTo(x - 14f, y - 8f)
        lineTo(x - 8f, y - 13f)
        lineTo(x + 8f, y - 13f)
        lineTo(x + 14f, y - 8f)
    }
    festivalLantern(x + 11f, y - 8f, 4.5f, sky)
}
