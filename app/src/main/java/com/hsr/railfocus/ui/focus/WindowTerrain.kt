package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import kotlin.random.Random

// 所有高光都由窗外天气控制。阴天只有天空的漫反射，夜间则由窗口和路灯照明。
internal val WindowScenery.sunlight: Float
    get() = when {
        night -> 0.08f
        lowClouds -> 0.24f
        cloudy -> 0.6f
        else -> 1f - mist
    }

internal fun DrawScope.terrainLight(sky: WindowScenery, center: Offset, color: Color, radius: Float) {
    if (!sky.night) return
    val alpha = 0.36f * (1f - sky.mist * 0.7f)
    drawCircle(
        Brush.radialGradient(
            listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)),
            center, radius,
        ),
        radius, center,
    )
}

/** 原点在屋基中央。屋脊迎光，屋檐向墙面投下一道短影。 */
internal fun DrawScope.railsideCottage(
    sky: WindowScenery,
    x: Float,
    ground: Float,
    houseScale: Float = 1f,
    tile: Color = sky.ink(0xFFA8583B, 0xFF58373E),
) {
    val wall = sky.ink(0xFFFFF1C9, 0xFF51667B)
    val shade = sky.ink(0xFF7E7770, 0xFF1E3143)
    val glass = sky.ink(0xFF477481, 0xFFFFD389)
    translate(x, ground) {
        scale(houseScale, houseScale, Offset.Zero) {
            drawOval(shade.copy(alpha = 0.36f), Offset(-22f, -2f), Size(41f, 3.5f))
            panel(lerp(wall, shade, 0.52f), -15f, -14f, 30f, 14f)
            drawRect(Brush.verticalGradient(listOf(lerp(wall, shade, 0.5f), wall), -13f, -8f), Offset(-6f, -13f), Size(21f, 13f))
            shape(shade) {
                moveTo(-18f, -13f)
                lineTo(-10.5f, -20f)
                lineTo(-3f, -13f)
            }
            val roof = sky.snowOn(tile)
            shape(roof) {
                moveTo(-11f, -20f)
                lineTo(10f, -20f)
                lineTo(18f, -13f)
                lineTo(-3f, -13f)
            }
            panel(lerp(roof, sky.light, 0.35f * sky.sunlight), -11f, -20.4f, 21f, 1.1f)
            panel(lerp(shade, tile, 0.35f), -3f, -13f, 21f, 1.3f)
            panel(shade, 4f, -9.5f, 7f, 9.5f)
            panel(glass, -12f, -9f, 3.2f, 4f)
            panel(glass, -3.5f, -9f, 5.2f, 4f)
            panel(shade, -1.3f, -9f, 0.7f, 4f)
            terrainLight(sky, Offset(-1f, -7f), glass, 7f)
            sky.zodiac?.let {
                drawZodiacSeal(7.5f, -5.4f, 6.5f, it, sky.night, sky.leftward)
                festivalLantern(14f, -12f, 5.6f, sky)
            }
        }
    }
}

/** 两排明暗草叶合并成两条路径，滚动时不逐株绘制。 */
internal fun DrawScope.vergeGrasses(
    sky: WindowScenery, seed: Int, y: Float, low: Color, high: Color, clumps: Int, height: Float,
) {
    val random = Random(seed)
    val blades = Path()
    val tips = Path()
    val shade = Path()
    repeat(clumps) {
        val x = 14f + random.nextFloat() * (SCENERY_WIDTH - 28f)
        val foot = y + random.nextFloat() * 10f
        shade.addOval(Rect(x - 12f, foot - 0.65f, x + 5f, foot + 1.1f))
        for (i in -3..3) {
            val h = height * (0.34f + random.nextFloat() * 0.76f)
            val dx = i * 2.9f + 1.5f
            val path = if (i % 2 == 0) blades else tips
            path.moveTo(x - 1.75f, foot)
            path.quadraticTo(x + dx * 0.4f, foot - h * 0.87f, x + dx, foot - h)
            path.quadraticTo(x + dx * 0.55f, foot - h * 0.8f, x + 1.4f, foot)
            path.close()
        }
    }
    drawPath(shade, low.copy(alpha = 0.43f))
    drawPath(blades, low)
    drawPath(tips, sky.snowOn(high))
}

/** 面向日照的岩角保留细窄的积雪，下半部和阴面融进山体。 */
internal fun DrawScope.outcrop(sky: WindowScenery, x: Float, y: Float, width: Float, height: Float, rock: Color) {
    val dark = lerp(rock, sky.ink(0xFF283944, 0xFF081723), 0.35f)
    val light = sky.snowOn(lerp(rock, sky.light, 0.09f + sky.sunlight * 0.18f))
    translate(x, y) {
        scale(width, height, Offset.Zero) {
            shape(dark) {
                moveTo(0f, 0f)
                lineTo(0.25f, -0.76f)
                lineTo(0.6f, -1f)
                lineTo(0.82f, -0.82f)
                lineTo(1f, 0f)
            }
            shape(rock) {
                moveTo(0.5f, 0f)
                lineTo(0.63f, -0.65f)
                lineTo(0.82f, -0.82f)
                lineTo(1f, 0f)
            }
            shape(light) {
                moveTo(0.25f, -0.76f)
                lineTo(0.6f, -1f)
                lineTo(0.82f, -0.82f)
                lineTo(0.63f, -0.65f)
            }
        }
    }
}
