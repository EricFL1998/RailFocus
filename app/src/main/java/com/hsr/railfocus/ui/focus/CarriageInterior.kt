package com.hsr.railfocus.ui.focus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

// 车厢尺寸以侧视状态为基准。
// 斜看时，前一座的近侧头枕和这一座远侧的电脑屏幕之间仍需留出空隙。
internal const val SEAT_PITCH = 86f
internal const val CABIN_HEIGHT = 288f
internal const val SEATS_START = 94f
internal const val DOOR_X = 48f
internal const val DOOR_BOTTOM = 194f
internal const val WINDOW_WIDTH = SEAT_PITCH * 2f - 12f
internal const val WINDOW_TOP = 32f
internal const val WINDOW_BOTTOM = 137f

internal class CarriageLayout(val columnCount: Int, val coach: HsrCoachClass) {
    val lanes = coach.seatLanes()
    val wallZ = lanes.first().let { it.z - it.width / 2f - 8f }
    val seatCount = columnCount * lanes.size
    private val windowCount = (columnCount + 1) / 2
    val width = SEATS_START + columnCount * SEAT_PITCH + 48f
    val windowStarts = FloatArray(windowCount) { SEATS_START + 4f + it * SEAT_PITCH * 2 }
    fun windowWidth(x: Float) = minOf(WINDOW_WIDTH, width - 56f - x)
    val aisleStops = FloatArray(columnCount) { SEATS_START + (it + 0.5f) * SEAT_PITCH + 9f }
}

private const val DOOR_HALF = 38f
internal val doorOpening = RoundRect(
    left = DOOR_X - DOOR_HALF, top = 46f, right = DOOR_X + DOOR_HALF, bottom = DOOR_BOTTOM,
    topLeftCornerRadius = CornerRadius(12f), topRightCornerRadius = CornerRadius(12f),
    bottomLeftCornerRadius = CornerRadius(4f), bottomRightCornerRadius = CornerRadius(4f),
)

/** 车厢和状态胶囊共用专注页色板。 */
internal class CarriagePalette(colors: ColorScheme) {
    val dark = colors.background.luminance() < 0.5f
    val wall = colors.surfaceContainerHigh
    val floor = colors.surfaceContainer
    val aisle = lerp(colors.surfaceContainerLow, colors.secondary, if (dark) 0.085f else 0.11f)
    val door = if (dark) colors.surfaceContainerHighest else lerp(wall, colors.secondary, 0.15f)
    val handle = lerp(door, colors.onSurfaceVariant, 0.3f)
    val edge = colors.outline
    val accent = colors.primary
    val seat = lerp(wall, colors.secondary, if (dark) 0.39f else 0.65f)
    val seatBase = lerp(seat, if (dark) colors.surfaceContainerLowest else colors.secondary, 0.36f)
    val headrest = if (dark) lerp(seat, colors.onSurfaceVariant, 0.66f) else colors.surfaceContainerLowest
    val rearHeadrest = lerp(headrest, seat, 0.28f)
    val rearSeat = lerp(seat, floor, 0.24f)
    val armrest = lerp(seat, colors.onSurface, if (dark) 0.23f else 0.31f)
    val shadow = colors.scrim.copy(alpha = if (dark) 0.20f else 0.08f)

    val bubble = colors.surfaceContainerLowest
    val bubbleText = colors.onSurfaceVariant
    val selfBubble = colors.primaryContainer
    val selfText = colors.onPrimaryContainer
}

/** 静态车厢和乘客分层绘制，避免乘客动画带动整幅背景重绘。 */
@Composable
internal fun CarriageCanvas(cabin: CarriageLayout, draw: DrawScope.() -> Unit) {
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        scale(size.width / cabin.width, size.height / CABIN_HEIGHT, Offset.Zero, draw)
    }
}

internal fun DrawScope.panel(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float = 0f) {
    if (r == 0f) drawRect(color, Offset(x, y), Size(w, h))
    else drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r))
}

internal fun DrawScope.drawFloor(p: CarriagePalette, cabin: CarriageLayout, camera: CarriageCamera) {
    panel(p.wall, 0f, 0f, cabin.width, CABIN_HEIGHT)
    onPlane(camera.horizontal(0f)) {
        val extent = cabin.width + 800f
        panel(p.floor, -400f, camera.wallZ, extent, 1300f)
        panel(p.aisle, -400f, -AISLE_HALF, extent, 2f * AISLE_HALF)
        val trim = p.handle.copy(alpha = 0.46f)
        panel(trim, -400f, -AISLE_HALF, extent, 1.3f)
        panel(trim, -400f, AISLE_HALF - 1f, extent, 1.3f)
        val seam = p.handle.copy(alpha = camera.reveal * 0.19f)
        for (x in cabin.windowStarts) {
            panel(seam, x - 6f, camera.wallZ, 0.9f, -AISLE_HALF - camera.wallZ)
            panel(seam, x - 6f, AISLE_HALF, 0.9f, 220f)
        }
    }
}

internal fun DrawScope.drawCabinShell(p: CarriagePalette, cabin: CarriageLayout) {
    for (x in cabin.windowStarts) {
        panel(p.headrest, x + 20f, 15f, cabin.windowWidth(x) - 40f, 3f, 1.5f)
    }
}

/** 尾端的行李箱立在地板上，和座椅共用透视投影。 */
internal fun DrawScope.drawCabinLuggage(p: CarriagePalette, cabin: CarriageLayout, view: CarriageCamera) {
    val x = cabin.width - 30f
    val z = cabin.wallZ + 22f
    if (!view.visible(x, z)) return
    onPlane(view.horizontal(0f)) {
        drawOval(p.shadow, Offset(x - 21f, z - 13f), Size(42f, 28f))
    }
    val shell = lerp(p.seat, p.accent, 0.24f)
    val trim = lerp(p.seatBase, p.floor, 0.48f)
    with(model(view, x, 0f, z, 1f).turned(0f, 0f, roll = 0f, yaw = 0.27f)) {
        for (side in -1..1 step 2) {
            val wheelX = 11f * side
            for (axle in -1..1 step 2) {
                val wheelZ = 6f * axle
                block(wheelX - 2.5f, -6f, wheelX + 2.5f, 0f, wheelZ - 2f, wheelZ + 2f, trim, 1.6f)
            }
        }
        // 箱壳、中间的拉链和正面的压纹。
        block(-16f, -46f, 16f, -4f, -10f, -1f, shell, 3.2f)
        block(-15.6f, -45.5f, 15.6f, -4.5f, -2f, 1.5f, trim, 1.2f)
        block(-16f, -46f, 16f, -4f, 1f, 10f, shell, 3.2f)
        for (rib in -1..1) {
            val ribX = rib * 7f
            block(ribX - 1.2f, -33f, ribX + 1.2f, -10f, 9f, 11f, shell, 0.8f)
        }
        block(-11f, -41f, -2f, -37f, 9f, 11f, p.headrest, 0.9f)

        // 两根伸缩杆嵌入后半箱壳，提手装在顶部。
        for (side in -1..1 step 2) {
            val rodX = side * 6f
            block(rodX - 1f, -65f, rodX + 1f, -45f, -7f, -5f, p.rearHeadrest, 0.6f)
        }
        block(-8.5f, -68f, 8.5f, -64f, -8f, -4f, p.handle, 1.5f)
        block(-6f, -48.5f, 6f, -45.5f, 2f, 6f, trim, 1.2f)
    }
}

internal fun DrawScope.drawCabinDoor(open: Float, p: CarriagePalette) {
    // 同车视图跨车厢，门上方只保留开门灯。门玻璃和座位旁的车窗透出同一片风景。
    panel(lerp(p.headrest, p.accent, open), DOOR_X - 17f, 15f, 34f, 3f, 1.5f)
    clipPath(Path().apply { addRoundRect(doorOpening) }) {
        panel(p.floor, doorOpening.left, WINDOW_BOTTOM, doorOpening.width, DOOR_BOTTOM - WINDOW_BOTTOM)
        panel(p.headrest, doorOpening.left, 153f, doorOpening.width, 3f)
        if (open == 0f) panel(p.handle, DOOR_X - 1f, doorOpening.top, 2f, doorOpening.height)
        for (side in intArrayOf(-1, 1)) {
            val x = (if (side < 0) doorOpening.left else DOOR_X + 0.75f) + side * DOOR_HALF * open
            val glass = RoundRect(Rect(x + 6f, 61f, x + 31f, 115f), CornerRadius(8f))
            drawPath(
                Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(x, doorOpening.top, x + DOOR_HALF - 0.75f, DOOR_BOTTOM))
                    addRoundRect(glass)
                },
                p.door,
            )
            panel(p.door.copy(alpha = 0.20f), glass.left, glass.top, glass.width, glass.height, 8f)
            panel(p.handle, x + if (side < 0) 29f else 5f, 125f, 3.5f, 16f, 1.75f)
        }
    }
}

/** 座椅有独立的转座、两侧扶手和全宽软包，乘客坐在两个扶手之间。 */
internal fun CarriageModel.drawSeat(p: CarriagePalette, rear: Boolean, own: Boolean = false, outerEdge: Boolean = true) {
    val fabric = if (rear) p.rearSeat else p.seat
    val pad = when {
        own -> p.accent
        rear -> p.rearHeadrest
        else -> p.headrest
    }
    val base = lerp(p.seatBase, p.floor, 0.32f)
    val top = lerp(fabric, pad, 0.44f)

    block(-15f, -4f, 11f, 0f, -15f, 15f, base, 1.8f, p.seatBase)
    block(-9f, -16f, 4f, -3f, -10f, 10f, p.seatBase, 1.6f)
    block(-22f, -16f, 14f, -11f, -20.2f, 20.2f, base, 0.65f, p.seatBase)
    block(-21.5f, -68f, -13f, -15f, -20.2f, 20.2f, base, 0.65f, top, base, lean = -6f)
    block(-22f, -70f, -11f, -15f, -20f, 20f, fabric, 3f, top, base, lean = -6f)
    block(-28f, -74f, -16f, -59f, -19f, 19f, fabric, 3.6f, top, base, lean = -1f)
    block(-27.8f, -74.8f, -14.8f, -62f, -15f, 15f, pad, 2.9f, lerp(pad, Color.White, 0.26f))
    block(-18f, -22f, 15f, -14f, -20f, 20f, fabric, 2.2f, top, base)
    if (outerEdge) drawArmrest(p, -20f)
}

internal fun CarriageModel.drawArmrest(p: CarriagePalette, z: Float = 20f, own: Boolean = false) {
    block(-14f, -30f, -9f, -17f, z - 1.7f, z + 1.7f, p.seatBase, 1f)
    block(-20f, -32f, 8f, -26f, z - 2.6f, z + 2.6f, if (own) p.accent else p.armrest, 1.8f, lerp(p.armrest, p.headrest, 0.6f))
}
