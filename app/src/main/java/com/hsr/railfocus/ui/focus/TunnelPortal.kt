package com.hsr.railfocus.ui.focus

import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.withSaveLayer
import com.hsr.railfocus.domain.model.WindowLandscape
import kotlin.math.abs

private const val PORTAL_BASE = WINDOW_BOTTOM + 8f
private const val PORTAL_TOP = WINDOW_TOP - 8f
private const val APPROACH_WIDTH = 220f

/** 站台可能从一段连续隧道中间进窗。让洞顶先退开，挡墙沿斜坡降至地面，再露出站厅。 */
internal fun Modifier.outsideStation(
    phase: State<Float>?,
    cabin: CarriageLayout,
    sky: WindowScenery,
): Modifier {
    if (phase == null) return this
    return drawWithCache {
        val sx = size.width / cabin.width
        val sy = size.height / CABIN_HEIGHT
        val paint = Paint()
        val opening = Path().apply {
            moveTo(44f, PORTAL_TOP - 8f)
            cubicTo(72f, 41f, 82f, 60f, 82f, 86f)
            quadraticTo(82f, 91f, 87f, 94f)
            lineTo(184f, PORTAL_BASE + 8f)
            lineTo(APPROACH_WIDTH + 1f, PORTAL_BASE + 8f)
            lineTo(APPROACH_WIDTH + 1f, PORTAL_TOP - 8f)
            close()
        }
        val shadow = sky.tone(Color(0xFF17263D), Color(0xFF101B30))
        val shade = sky.ink(0xFF758B91, 0xFF2F4155)
        val concrete = sky.ink(0xFFB4C3C1, 0xFF46596B)
        val falloff = Brush.horizontalGradient(listOf(shadow.copy(alpha = 0f), shadow), 0f, 56f)
        val inner = Stroke(42f)
        val outer = Stroke(26f)
        val rim = Stroke(5f)
        onDrawWithContent {
            val offset = platformOffset(phase.value)
            val exposed = size.width * abs(offset)
            if (exposed >= size.width) return@onDrawWithContent drawContent()
            if (exposed <= 0f) return@onDrawWithContent

            // 站台刚触窗时从零展开，进出站镜像同一幅拱脚。站牌、站厅和洞口共用停车相位。
            val span = minOf(APPROACH_WIDTH * sx, (size.width - exposed) * 1.5f)
            val arriving = offset > 0f
            val edge = if (arriving) exposed else size.width - exposed
            val start = if (arriving) edge - span else edge + span
            if (exposed > span) {
                clipRect(left = if (arriving) 0f else start, right = if (arriving) start else size.width) {
                    this@onDrawWithContent.drawContent()
                }
            }
            // 只给洞口这段玻璃分配离屏层。轮廓着色只落在已有洞壁上，露天进站不凭空出现拱门。
            val band = Rect(
                left = maxOf(0f, minOf(start, edge)),
                top = PORTAL_TOP * sy,
                right = minOf(size.width, maxOf(start, edge)),
                bottom = PORTAL_BASE * sy,
            )
            clipRect(band.left, band.top, band.right, band.bottom) {
                drawContext.canvas.withSaveLayer(band, paint) {
                    this@onDrawWithContent.drawContent()
                    translate(left = start) {
                        scale((edge - start) / APPROACH_WIDTH, sy, Offset.Zero) {
                            drawRect(falloff, blendMode = BlendMode.SrcAtop)
                            drawPath(opening, shade, style = inner, blendMode = BlendMode.SrcAtop)
                            drawPath(opening, concrete, style = outer, blendMode = BlendMode.SrcAtop)
                            drawPath(opening, sky.light, style = rim, alpha = 0.6f, blendMode = BlendMode.SrcAtop)
                            drawPath(opening, Color.Black, blendMode = BlendMode.DstOut)
                        }
                    }
                }
            }
        }
    }
}

/** 从侧窗只看到路堑和一侧拱脚。出洞时由卷轴左右翻转，里程始终对齐拱脚内缘。 */
internal fun DrawScope.drawTunnelPortal(outside: WindowLandscape, sky: WindowScenery) {
    cutting(outside, sky)
    val concrete = sky.ink(0xFFB4C3C1, 0xFF46596B)
    val shade = sky.ink(0xFF758B91, 0xFF2F4155)
    val coping = sky.snowOn(sky.ink(0xFFE1E6D8, 0xFF718494))
    wingWall(concrete, shade, coping)

    // 取完整衬砌末段，末端与下块起点同色同高。多铺两格到拱脚后，避免弧线边缘透出室外。
    clipRect(PORTAL_FOOT - 2f, PORTAL_TOP, PORTAL_WIDTH + 1f, PORTAL_BASE) {
        translate(left = PORTAL_WIDTH - SCENERY_WIDTH) { tunnel(sky) }
    }

    val shadow = sky.tone(Color(0xFF17263D), Color(0xFF101B30))
    portalRib(0f, shadow)
    portalRib(10f, shade)
    portalRib(20f, concrete)
    portalRib(40f, coping)

    // 反光标只装在向阳面，越过拱脚就是完整的洞内色块。
    val amber = sky.tone(Color(0xFFFFCC70), Color(0xFFE3B25F))
    panel(shadow, 112f, 86f, 12f, 30f, 3f)
    repeat(2) { i ->
        val y = 95f + i * 11f
        shape(amber) {
            moveTo(113f, y)
            lineTo(123f, y - 5f)
            lineTo(123f, y)
            lineTo(113f, y + 5f)
            close()
        }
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
        quadraticTo(10f, 125f, 29f, 114f)
        cubicTo(63f, 94f, 47f, 83f, 82f, 71f)
        cubicTo(112f, 61f, 109f, 41f, 141f, PORTAL_TOP)
        lineTo(PORTAL_FOOT, PORTAL_TOP)
        lineTo(PORTAL_FOOT, PORTAL_BASE)
        close()
    }
    if (sky.snow > 0 && sky.rain == 0) {
        translate(top = -sky.snow * 1.1f) { drawPath(slope, sky.snowOn(rock)) }
    }
    drawPath(slope, rock)
    shape(face) {
        moveTo(28f, PORTAL_BASE)
        cubicTo(40f, 91f, 91f, 106f, 124f, 45f)
        lineTo(130f, PORTAL_BASE)
        close()
    }
    when (outside) {
        WindowLandscape.DESERT -> {
            for (i in 0..2) panel(face, 39f + i * 21f, 112f - i * 15f, 17f, 2f)
        }
        WindowLandscape.CITY -> {
            for (i in 0..3) panel(face, 49f + i * 22f, 85f - i * 13f, 3f, 17f)
            drawLine(sky.snowOn(face), Offset(49f, 85f), Offset(118f, 44f), 3f)
        }
        else -> shape(sky.snowOn(face)) {
            moveTo(18f, 123f)
            quadraticTo(25f, 106f, 40f, 107f)
            cubicTo(42f, 91f, 58f, 88f, 65f, 95f)
            quadraticTo(70f, 74f, 86f, 73f)
            lineTo(89f, 112f)
        }
    }
}

private fun DrawScope.wingWall(concrete: Color, shade: Color, coping: Color) {
    shape(concrete) {
        moveTo(24f, PORTAL_BASE)
        lineTo(24f, 131f)
        lineTo(132f, 71f)
        lineTo(132f, PORTAL_BASE)
        close()
    }
    drawLine(shade, Offset(24f, 136f), Offset(132f, 76f), 6f)
    drawLine(coping, Offset(24f, 131f), Offset(132f, 71f), 4f)
    repeat(2) { i ->
        val x = 51f + i * 36f
        val y = 121f - i * 20f
        panel(shade, x, y, 2f, PORTAL_BASE - y)
    }
}

private fun DrawScope.portalRib(inset: Float, color: Color) {
    val outer = PORTAL_FOOT - 44f
    val inner = PORTAL_FOOT - inset
    shape(color) {
        moveTo(outer, PORTAL_BASE)
        lineTo(outer, 104f)
        quadraticTo(outer, 48f, outer + 37f, PORTAL_TOP)
        lineTo(inner + 37f, PORTAL_TOP)
        quadraticTo(inner, 48f, inner, 104f)
        lineTo(inner, PORTAL_BASE)
        close()
    }
}
