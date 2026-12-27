package com.hsr.railfocus.ui.focus

import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.random.Random

private const val SILL = WINDOW_BOTTOM + 8f
private const val SKIRT = SILL + 6f
private const val BASE = DOOR_BOTTOM - 4f

/** 这组材质只随车内光照变化。转动镜头时复用同一套渐变和描边。 */
internal class CarriageShell(p: CarriagePalette) {
    private val ivory = if (p.dark) Color(0xFF67635D) else lerp(Color.White, AisleLight, p.tunnel)
    private val ambient = if (p.dark) 0.24f else 0.11f + p.tunnel * 0.11f
    private val shade = Color(0xFF241D1B)
    val ceiling = Brush.verticalGradient(
        0f to p.wall, 0.15f to lerp(p.wall, shade, 0.18f),
        0.19f to lerp(p.wall, shade, 0.46f), 0.21f to ivory,
        0.29f to lerp(p.wall, CabinLight, if (p.dark) 0.45f else 0.25f),
        0.50f to p.wall, 1f to p.wall,
        startY = 0f, endY = WINDOW_TOP,
    )
    val porcelain = Brush.verticalGradient(
        0f to p.wall, 0.21f to lerp(p.wall, ivory, 0.18f),
        0.74f to p.wall, 0.965f to lerp(p.wall, shade, ambient * 0.63f), 1f to p.wall,
        startY = 0f, endY = SILL,
    )
    val sill = Brush.verticalGradient(
        0f to ivory, 0.18f to lerp(ivory, p.wall, 0.26f),
        0.33f to p.wall, 0.8f to lerp(p.wall, shade, 0.08f),
        1f to lerp(p.wall, shade, 0.36f),
        startY = SILL, endY = SKIRT,
    )
    val lowerWall = Brush.verticalGradient(
        0f to lerp(p.wainscot, shade, ambient * 1.55f),
        0.08f to p.wainscot, 0.30f to lerp(p.wainscot, ivory, 0.045f),
        0.89f to lerp(p.wainscot, shade, 0.045f), 1f to lerp(p.wainscot, shade, ambient),
        startY = SKIRT, endY = BASE,
    )
    val baseboard = Brush.verticalGradient(
        0f to lerp(p.wainscot, shade, 0.55f), 0.2f to lerp(p.wainscot, ivory, 0.09f),
        0.36f to lerp(p.wainscot, shade, 0.26f), 1f to lerp(p.wainscot, shade, 0.76f),
        startY = BASE, endY = DOOR_BOTTOM,
    )
    val lip = Brush.verticalGradient(
        0f to ivory, 0.23f to p.wall, 0.82f to p.wall,
        1f to lerp(p.wall, shade, ambient),
        startY = WINDOW_TOP - 5f, endY = WINDOW_BOTTOM + 5f,
    )
    val recess = Brush.verticalGradient(
        0f to lerp(shade, p.wall, 0.43f), 0.11f to lerp(p.wall, shade, 0.37f),
        0.68f to lerp(p.wall, shade, 0.20f), 0.94f to p.wall, 1f to ivory,
        startY = WINDOW_TOP - 3f, endY = WINDOW_BOTTOM + 3f,
    )
    val lining = lerp(p.wall, shade, 0.77f)
    val carpet = Brush.verticalGradient(
        0f to lerp(p.floor, shade, 0.19f), 0.22f to p.floor,
        0.37f to lerp(p.floor, Color(0xFF363442), 0.1f),
        0.75f to lerp(p.floor, Color(0xFF292937), 0.39f),
        1f to lerp(p.floor, Color(0xFF292937), 0.47f),
        startY = REAR_Z - 30f, endY = 980f,
    )
    val slidingDoor = Brush.verticalGradient(
        0f to lerp(p.door, shade, ambient), 0.12f to lerp(p.door, ivory, 0.33f),
        0.68f to p.door, 1f to lerp(p.door, shade, 0.12f),
        startY = 46f, endY = DOOR_BOTTOM,
    )
}

private val wallShadow = Brush.verticalGradient(
    0f to Color(0x60201A1B), 0.18f to Color(0x38201A1B),
    0.5f to Color(0x12201A1B), 1f to Color(0x00201A1B),
    startY = 0f, endY = 72f,
)

// 静态短绒颗粒。材质与光照分离，隧道渐变时不用重新生成纹理。
private val pile by lazy {
    val random = Random(107)
    val edge = 128
    val pixels = IntArray(edge * edge) {
        val fiber = random.nextInt(-18, 19)
        (abs(fiber) shl 24) or (if (fiber > 0) 0xFFFFFF else 0)
    }
    val tile = Bitmap.createBitmap(pixels, edge, edge, Bitmap.Config.ARGB_8888).asImageBitmap()
    ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
}

private val sunPatch = Brush.verticalGradient(
    0f to Color(0x00FFE8C8), 0.13f to Color(0x7BFFF1D5),
    0.31f to Color(0xFFFFF6DF), 0.55f to Color(0xF8FFF1D5),
    0.78f to Color(0xCBFFE8C8), 1f to Color(0x00FFE8C8),
    startY = -80f, endY = 555f,
)

private val seatShade = Brush.verticalGradient(
    0f to Color(0x5921191B), 0.4f to Color(0x2C21191B), 1f to Color(0x0021191B),
    startY = 80f, endY = 555f,
)

private val warmPool = Brush.radialGradient(
    0f to CabinLight, 0.48f to CabinLight.copy(alpha = 0.49f), 1f to CabinLight.copy(alpha = 0f),
    center = Offset.Zero, radius = 1f,
)

// 在地面坐标里将光束向斜前方投影。横滑、转头和俯视时光斑跟着地板一起转动。
private val rayShear = Matrix().apply {
    this[1, 0] = -0.155f
    this[3, 0] = 0.155f * NEAR_Z
}

private fun DrawScope.floorLight(cabin: CarriageLayout, p: CarriagePalette) {
    if (p.sun > 0f) onPlane(rayShear) {
        val width = minOf(cabin.pitch - 34f, cabin.pitch * 0.56f)
        val front = cabin.lanes.last().z
        repeat(cabin.columnCount) { column ->
            val x = cabin.sceneX(seatCenter(column))
            val center = x + cabin.pitch * 0.46f
            // 渐进加亮中心，留下薄薄的半影，不需要离屏模糊整个车厢。
            for (i in 0..2) {
                val r = width * 0.5f + i * 2.4f
                drawRoundRect(
                    sunPatch, Offset(center - r, -80f), Size(r * 2f, 635f),
                    CornerRadius(5f, 58f), alpha = p.sun * (0.62f - i * 0.21f),
                )
            }
            drawRoundRect(
                seatShade, Offset(x - 20f, front), Size(36f, 555f - front),
                CornerRadius(5f, 20f), alpha = p.sun * 0.68f,
            )
        }
    }
    val lamp = if (p.dark) 0.14f else p.tunnel * 0.11f
    if (lamp > 0f) repeat(cabin.columnCount) { column ->
        val x = cabin.sceneX(seatCenter(column)) + 12f
        translate(x, NEAR_Z) {
            scale(cabin.pitch * 0.6f, 220f, Offset.Zero) {
                drawCircle(warmPool, 1f, Offset.Zero, alpha = lamp)
            }
        }
    }
}

internal fun DrawScope.drawFloor(p: CarriagePalette, cabin: CarriageLayout, camera: CarriageCamera) {
    panel(p.wall, 0f, 0f, cabin.width, CABIN_HEIGHT)
    val extent = cabin.width + 800f
    val shell = p.shell
    // 窗景在墙面和内框之间绘制，窗洞遮罩与窗口位置始终由同一组尺寸决定。
    onPlane(camera.wall(1f)) {
        fun band(brush: Brush, start: Float, end: Float) {
            drawRect(brush, Offset(-400f, start), Size(extent, end - start))
        }
        band(shell.porcelain, 0f, SILL)
        band(shell.sill, SILL, SKIRT)
        band(shell.lowerWall, SKIRT, BASE)
        band(shell.baseboard, BASE, DOOR_BOTTOM)
        if (!p.embedded) {
            band(shell.ceiling, 0f, WINDOW_TOP)
            panel(AisleLight, 8f, 6.6f, cabin.width - 16f, 1.5f, 0.75f)
        }
    }
    onPlane(camera.horizontal(0f)) {
        drawRect(shell.carpet, Offset(-400f, camera.wallZ), Size(extent, 1300f))
        if (camera.reveal > 0f) {
            panel(p.aisle.copy(alpha = camera.reveal), -400f, -AISLE_HALF, extent, 2f * AISLE_HALF)
            val trim = p.handle.copy(alpha = 0.46f * camera.reveal)
            panel(trim, -400f, -AISLE_HALF, extent, 1.3f)
            panel(trim, -400f, AISLE_HALF - 1f, extent, 1.3f)
        }
        translate(-400f, camera.wallZ) { drawRect(wallShadow, Offset.Zero, Size(extent, 72f)) }
        floorLight(cabin, p)
        // 补偿贴近水平时被压缩的纹理，侧视和抬高镜头时都只保留细颗粒。
        val sx = 0.48f
        val sy = sx / (0.08f + 0.84f * camera.reveal)
        scale(sx, sy, Offset.Zero) {
            drawRect(
                pile, Offset(-400f / sx, camera.wallZ / sy), Size(extent / sx, 1300f / sy),
                alpha = if (p.dark) 0.31f else 0.68f,
            )
        }
    }
}

private val frameShade = Stroke(4.4f)
private val frameLip = Stroke(3.5f)
private val frameBevel = Stroke(2.9f)
private val gasket = Stroke(2.1f)
private val reflection = Stroke(0.75f)

internal fun DrawScope.drawCabinShell(p: CarriagePalette, cabin: CarriageLayout) {
    val shell = p.shell
    val height = WINDOW_BOTTOM - WINDOW_TOP
    for (x in cabin.windowStarts) {
        val width = cabin.windowWidth(x)
        // 每层以同一圆角中心为基准。内侧压住遮罩边缘，避免斜看时露出底色。
        drawRoundRect(
            Color(0x30271910), Offset(x - 3.4f, WINDOW_TOP - 2.7f), Size(width + 6.8f, height + 6.8f),
            CornerRadius(21.4f), style = frameShade,
        )
        drawRoundRect(
            shell.lip, Offset(x - 3.2f, WINDOW_TOP - 3.2f), Size(width + 6.4f, height + 6.4f),
            CornerRadius(21.2f), style = frameLip,
        )
        drawRoundRect(
            shell.recess, Offset(x - 1.55f, WINDOW_TOP - 1.55f), Size(width + 3.1f, height + 3.1f),
            CornerRadius(19.55f), style = frameBevel,
        )
        drawRoundRect(
            shell.lining, Offset(x, WINDOW_TOP), Size(width, height),
            CornerRadius(18f), style = gasket,
        )
        drawRoundRect(
            Color(0x49FFF5DB), Offset(x + 1f, WINDOW_TOP + 1f), Size(width - 2f, height - 2f),
            CornerRadius(17f), style = reflection,
        )
    }
}
