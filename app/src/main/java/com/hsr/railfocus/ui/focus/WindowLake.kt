package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp

internal fun DrawScope.waterside(sky: WindowScenery, depth: SceneryDepth, landmark: Boolean) {
    when (depth) {
        SceneryDepth.FAR -> {
            shape(sky.ink(0xFF8DC8D6, 0xFF365270, 0.33f)) {
                moveTo(-0.5f, 82f)
                cubicTo(82f, 82f, 137f, if (landmark) 60f else 83f, 230f, 76f)
                cubicTo(361f, 91f, 388f, 82f, 480.5f, 82f)
                lineTo(480.5f, 100f)
                lineTo(-0.5f, 100f)
            }
            shape(sky.ink(0xFF8DC8BD, 0xFF264759, 0.15f)) {
                moveTo(13f, 92f)
                cubicTo(158f, 91f, 313f, 66f, 472f, 92f)
            }
        }
        SceneryDepth.MIDDLE -> {
            val water = sky.lakeBlue
            panel(water, -0.5f, 90f, SCENERY_WIDTH + 1f, WINDOW_BOTTOM - 80f)
            // 倒影跟随同一段岸线。隔一整片开阔水面，才出现下一处低矮湖岬。
            if (landmark) {
                val bank = sky.ink(0xFF559C9B, 0xFF143647, 0.07f)
                val shore = Path().apply {
                    moveTo(18f, 93f)
                    cubicTo(53f, 89f, 64f, 71f, 94f, 74f)
                    quadraticTo(107f, 69f, 123f, 76f)
                    cubicTo(158f, 77f, 174f, 89f, 213f, 93f)
                    close()
                }
                scale(1f, -0.48f, Offset(0f, 93f)) { drawPath(shore, lerp(water, bank, 0.40f)) }
                drawPath(shore, bank)
            }
            val reflection = lerp(water, sky.light, (1f - sky.mist) * if (sky.night) 0.1f else 0.4f)
            repeat(6) { i ->
                val x = 31f + i * 69f
                val y = 103f + ((if (landmark) 19 else 5) + i * 17) % 32
                val width = 24f + i * 43 % 46
                shape(reflection) {
                    moveTo(x, y)
                    quadraticTo(x + width * 0.5f, y - 1.6f, x + width, y)
                    quadraticTo(x + width * 0.6f, y + 0.8f, x, y)
                }
            }
        }
        SceneryDepth.NEAR -> if (landmark) {
            translate(left = 143f) {
                val leaf = sky.ink(0xFF698755, 0xFF193840)
                for (i in 0..4) {
                    val x = i * 8f
                    val y = 128f + (i * 5) % 8
                    shape(if (i % 2 == 0) leaf else sky.snowOn(lerp(leaf, sky.horizon, 0.21f))) {
                        moveTo(x, 143f)
                        quadraticTo(x + 2f, 133f, x + 12f, y)
                        quadraticTo(x + 5f, 134f, x + 4f, 143f)
                    }
                }
            }
        }
    }
}
