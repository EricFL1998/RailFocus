package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import com.hsr.railfocus.domain.model.WindowLandscape

private const val PORTAL_BASE = WINDOW_BOTTOM + 8f

/** 从侧窗掠过的路堑、翼墙和洞门。左端露出原来的窗景，右端接洞内衬砌。 */
internal fun DrawScope.drawTunnelPortal(outside: WindowLandscape, sky: WindowScenery) {
    cutting(outside, sky)
    val concrete = sky.ink(0xFFA6AFA9, 0xFF384753)
    val shade = sky.ink(0xFF738080, 0xFF253441)
    val coping = sky.snowOn(sky.ink(0xFFD8D9C9, 0xFF687681))
    wingWall(sky, concrete, shade, coping)

    // 洞内图块提前一条施工缝入画，把第一盏灯留在洞口。右端的缝距与下一块对齐。
    clipRect(146f, 24f, PORTAL_WIDTH + 0.5f, PORTAL_BASE) {
        translate(left = PORTAL_WIDTH + 48f - SCENERY_WIDTH) {
            drawLandscapeTile(WindowLandscape.TUNNEL, sky, SceneryDepth.NEAR, landmark = false)
        }
    }

    // 只能看见靠窗这一侧的拱脚。外缘有天光，内缘被拱顶遮住。
    val shadow = sky.tone(Color(0xFF172332), Color(0xFF0D1422))
    portalRib(0f, 49f, shadow)
    portalRib(0f, 35f, lerp(shade, shadow, 0.52f))
    portalRib(0f, 23f, concrete)
    portalRib(0f, 4f, coping)
    drawLine(shade, Offset(124f, 51f), Offset(143f, 55f), 1.1f)
    drawLine(shade, Offset(115f, 75f), Offset(134f, 77f), 1.1f)
    drawLine(shade, Offset(112f, 124f), Offset(131f, 124f), 1.1f)

    val amber = sky.tone(Color(0xFFFFC64C), CabinLight)
    panel(shadow, 115f, 86f, 11f, 33f, 1f)
    repeat(3) { i ->
        val y = 92f + i * 10f
        shape(amber) {
            moveTo(116f, y)
            lineTo(125f, y - 4f)
            lineTo(125f, y + 1f)
            lineTo(116f, y + 5f)
        }
    }
    for (y in listOf(84f, 109f, 134f)) {
        panel(shadow, 134f, y - 2f, 5f, 5f, 1f)
        panel(amber, 135f, y - 1f, 3f, 2f, 0.6f)
    }
}

private fun DrawScope.cutting(outside: WindowLandscape, sky: WindowScenery) {
    val rock = when (outside) {
        WindowLandscape.DESERT -> sky.ink(0xFFD39662, 0xFF635058)
        WindowLandscape.FIELDS -> sky.ink(0xFF8FAD64, 0xFF2A473C)
        WindowLandscape.COAST, WindowLandscape.WATERSIDE -> sky.ink(0xFF628C88, 0xFF1B3845)
        WindowLandscape.CITY -> sky.ink(0xFF849A90, 0xFF324657)
        else -> sky.ink(0xFF52826B, 0xFF1E4041)
    }
    val face = lerp(rock, sky.ink(0xFF283F43, 0xFF0C1823), 0.39f)
    val slope = Path().apply {
        moveTo(0f, PORTAL_BASE)
        quadraticTo(10f, 125f, 32f, 114f)
        lineTo(58f, 87f)
        lineTo(75f, 84f)
        lineTo(105f, 54f)
        lineTo(121f, 50f)
        lineTo(145f, 24f)
        lineTo(150f, 24f)
        lineTo(150f, PORTAL_BASE)
        close()
    }
    if (sky.snow > 0 && sky.rain == 0) {
        translate(top = -sky.snow * 1.1f) { drawPath(slope, sky.snowOn(rock)) }
    }
    drawPath(slope, rock)
    shape(face) {
        moveTo(28f, PORTAL_BASE)
        lineTo(58f, 87f)
        lineTo(75f, 84f)
        lineTo(63f, 105f)
        lineTo(93f, 83f)
        lineTo(105f, 54f)
        lineTo(121f, 50f)
        lineTo(130f, PORTAL_BASE)
        close()
    }
    when (outside) {
        WindowLandscape.DESERT -> {
            for (i in 0..2) panel(face, 39f + i * 21f, 112f - i * 15f, 17f, 2f)
        }
        WindowLandscape.CITY -> {
            for (i in 0..4) panel(face, 49f + i * 17f, 85f - i * 10f, 2f, 17f)
            drawLine(sky.snowOn(face), Offset(49f, 85f), Offset(119f, 44f), 2f)
        }
        WindowLandscape.MOUNTAINS -> {
            for (i in 0..4) {
                val x = 34f + i * 17f
                val y = 112f - i * 13f
                shape(face) {
                    moveTo(x, y - 26f)
                    lineTo(x + 10f, y + 5f)
                    lineTo(x - 10f, y + 5f)
                }
                shape(sky.snowOn(face)) {
                    moveTo(x, y - 32f)
                    lineTo(x + 7f, y - 13f)
                    lineTo(x - 7f, y - 13f)
                }
            }
        }
        else -> {
            poplar(sky, 37f, 119f, 33f)
            poplar(sky, 49f, 111f, 44f)
            poplar(sky, 81f, 85f, 33f)
        }
    }
}

private fun DrawScope.wingWall(sky: WindowScenery, concrete: Color, shade: Color, coping: Color) {
    shape(concrete) {
        moveTo(24f, PORTAL_BASE)
        lineTo(24f, 131f)
        lineTo(132f, 71f)
        lineTo(132f, PORTAL_BASE)
        close()
    }
    drawLine(shade, Offset(24f, 135f), Offset(132f, 75f), 4f)
    drawLine(coping, Offset(24f, 131f), Offset(132f, 71f), 4f)
    repeat(4) { i ->
        val x = 42f + i * 18f
        val y = 126f - i * 10f
        panel(shade, x, y, 1.2f, PORTAL_BASE - y)
        if (sky.rain > 0) {
            panel(shade.copy(alpha = 0.12f * sky.rain), x + 6f, y + 4f, 4f, 11f, 2f)
        }
        drawCircle(shade, 2f, Offset(x + 8f, y + 4f))
    }
}

private fun DrawScope.portalRib(start: Float, end: Float, color: Color) {
    shape(color) {
        moveTo(108f + start, PORTAL_BASE)
        lineTo(108f + start, 104f)
        quadraticTo(108f + start, 48f, 145f + start, 24f)
        lineTo(145f + end, 24f)
        quadraticTo(108f + end, 48f, 108f + end, 104f)
        lineTo(108f + end, PORTAL_BASE)
        close()
    }
}
