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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

// 车厢尺寸以侧视状态为基准。
// 斜看时，前一座的近侧头枕和这一座远侧的电脑屏幕之间仍需留出空隙。
internal const val SEAT_PITCH = 86f
internal const val CABIN_HEIGHT = 288f
private const val VESTIBULE_WIDTH = 94f
private const val LUGGAGE_WIDTH = 48f
private const val DOOR_INSET = 48f
internal const val SEATS_START = VESTIBULE_WIDTH
internal const val DOOR_BOTTOM = 194f
internal const val WINDOW_TOP = 32f
internal const val WINDOW_BOTTOM = 137f

// 选座图与实景车厢共用阅读灯和过道灯的色温。
internal val CabinLight = Color(0xFFFFDB99)
internal val AisleLight = Color(0xFFFFF1D3)

internal class SuitcaseSlot(
    val passengers: Int,
    val x: Float,
    val z: Float,
    val scale: Float,
    val yaw: Float,
    val color: Color? = null,
)

internal class CarriageLayout(val columnCount: Int, val coach: HsrCoachClass, minWidth: Float = 0f) {
    val lanes = coach.seatLanes()
    val wallZ = lanes.first().let { it.z - it.width / 2f - 8f }
    val seatCount = columnCount * lanes.size
    private val windowCount = (columnCount + 1) / 2
    // 乘客面朝车头（+x）。返程时视口整体镜像，两端门厅和行李区都保持原宽。
    val width = maxOf(2f * VESTIBULE_WIDTH + columnCount * SEAT_PITCH + LUGGAGE_WIDTH, minWidth)
    val rearDoorX = DOOR_INSET
    val frontDoorX = width - DOOR_INSET
    private val luggageEnd = width - VESTIBULE_WIDTH
    private val seatsEnd = luggageEnd - LUGGAGE_WIDTH
    val pitch = (seatsEnd - SEATS_START) / columnCount
    val windowStarts = FloatArray(windowCount) { SEATS_START + 4f + it * pitch * 2 }
    fun windowWidth(x: Float) = minOf(pitch * 2f - 12f, seatsEnd - 8f - x)

    // 仅把座位区内的座位和散步目标映射到加宽后的场景，门的位置直接取两端门厅中心。
    fun sceneX(x: Float): Float {
        val start = SEATS_START - 6f
        return if (x <= start || pitch == SEAT_PITCH) x else start + (x - start) * pitch / SEAT_PITCH
    }

    val aisleStops = FloatArray(columnCount) { SEATS_START + (it + 0.5f) * SEAT_PITCH + 9f }

    // 靠墙的大箱子常驻，随后在前排两侧添箱，商务座的窗侧只有两排箱子的空间。
    val suitcases = buildList {
        add(SuitcaseSlot(0, luggageEnd - 30f, wallZ + 22f, 1f, 0.27f))
        add(SuitcaseSlot(2, luggageEnd - 47f, wallZ + 50f, 0.86f, -0.18f, bagColors[0]))
        add(SuitcaseSlot(9, luggageEnd - 16f, wallZ + 50f, 0.78f, 0.19f, bagColors[1]))
        if (coach != HsrCoachClass.BUSINESS) {
            add(SuitcaseSlot(17, luggageEnd - 32f, wallZ + 80f, 0.72f, -0.12f, bagColors[3]))
        }
    }

    fun suitcaseCount(passengers: Int) = suitcases.count { passengers >= it.passengers }

    // 人数较少时逐件添包，满员后随车厢加长，每排最多放两件。
    fun rackBagCount(passengers: Int): Int {
        val others = (passengers - 1).coerceAtLeast(0)
        return minOf(others, 2 + others / 3, columnCount * 2)
    }
}

private const val DOOR_HALF = 38f
internal fun doorOpening(centerX: Float) = RoundRect(
    left = centerX - DOOR_HALF, top = 46f, right = centerX + DOOR_HALF, bottom = DOOR_BOTTOM,
    topLeftCornerRadius = CornerRadius(12f), topRightCornerRadius = CornerRadius(12f),
    bottomLeftCornerRadius = CornerRadius(4f), bottomRightCornerRadius = CornerRadius(4f),
)

/** 车厢和状态胶囊共用专注页色板。 */
internal class CarriagePalette(colors: ColorScheme) {
    val dark = colors.background.luminance() < 0.5f
    val wall = if (dark) lerp(colors.surfaceContainerHigh, Color(0xFF1B2231), 0.56f) else colors.surfaceContainerHigh
    val floor = if (dark) lerp(colors.surfaceContainer, wall, 0.45f) else colors.surfaceContainer
    val aisle = if (dark) lerp(floor, AisleLight, 0.075f) else lerp(colors.surfaceContainerLow, colors.secondary, 0.11f)
    val door = if (dark) colors.surfaceContainerHighest else lerp(wall, colors.secondary, 0.15f)
    val handle = lerp(door, colors.onSurfaceVariant, 0.3f)
    val edge = colors.outline
    val accent = colors.primary
    val seat = lerp(wall, colors.secondary, if (dark) 0.32f else 0.65f)
    val seatBase = lerp(seat, if (dark) colors.surfaceContainerLowest else colors.secondary, 0.36f)
    val headrest = if (dark) lerp(seat, AisleLight, 0.62f) else colors.surfaceContainerLowest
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
        if (p.dark) {
            // 两侧坐席的光斑落在地板平面上，俯视时跟随座椅展开。
            repeat(cabin.columnCount) { column ->
                val x = cabin.sceneX(seatCenter(column)) + 12f
                lightPool(x, camera.wallZ * 0.5f, 51f, -camera.wallZ * 0.58f, 0.15f)
                lightPool(x, NEAR_Z, 52f, 86f, 0.18f)
            }
        }
    }
}

// 复用局部坐标下的同一束暖光，避免每一排、每一帧重建着色器。
private val readingGlow = Brush.radialGradient(
    0f to CabinLight,
    0.38f to CabinLight.copy(alpha = 0.47f),
    0.74f to CabinLight.copy(alpha = 0.12f),
    1f to CabinLight.copy(alpha = 0f),
    center = Offset.Zero,
    radius = 1f,
)

private fun DrawScope.lightPool(x: Float, y: Float, rx: Float, ry: Float, alpha: Float) {
    translate(x, y) {
        scale(rx, ry, Offset.Zero) { drawCircle(readingGlow, 1f, Offset.Zero, alpha = alpha) }
    }
}

internal fun DrawScope.drawCabinShell(p: CarriagePalette, cabin: CarriageLayout) {
    if (p.dark) {
        // 阅读灯与每排座椅对齐。近处灯槽更亮，漫反射沿车窗内侧向下渐淡。
        repeat(cabin.columnCount) { column ->
            val x = cabin.sceneX(seatCenter(column)) + 7f
            lightPool(x, 20f, 62f, 85f, 0.22f)
            lightPool(x, 16.5f, 37f, 13f, 0.46f)
            panel(CabinLight, x - 14f, 14.5f, 28f, 4f, 2f)
            panel(AisleLight, x - 12.5f, 15f, 25f, 2f, 1f)
        }
        return
    }
    repeat(cabin.columnCount) { column ->
        panel(p.headrest, cabin.sceneX(seatCenter(column)) + 7f - 17f, 15f, 34f, 3f, 1.5f)
    }
}

private val bagColors = listOf(
    Color(0xFF6589AD), Color(0xFFC48151), Color(0xFF5E9B8E),
    Color(0xFFA86062), Color(0xFF8376A6), Color(0xFFC19948),
)

/** 先铺开基础车厢的行李，再补齐同一架的第二件。扩编只在尾部加架，不移动已有行李。 */
internal fun DrawScope.drawLuggageRack(p: CarriagePalette, cabin: CarriageLayout, view: CarriageCamera, count: Float) {
    val base = cabin.coach.rows
    val y = WINDOW_TOP - DOOR_BOTTOM - 5f
    val z = cabin.wallZ + 12f
    for (index in 0 until kotlin.math.ceil(count).toInt()) {
        val slot = if (index < base * 2) index % base else index / 2
        val column = if (slot < 3) (slot + 1) % 3 else slot
        val second = if (index < base * 2) index >= base else index % 2 == 1
        val x = SEATS_START + column * cabin.pitch
        if (!view.visible(x, z)) continue
        if (!second) {
            model(view, x, y, z, 1f).block(-24f, 0f, 24f, 2.2f, -10f, 10f, p.handle, 0.9f)
        }
        val scale = (count - index).coerceIn(0f, 1f)
        val shell = lerp(bagColors[index % bagColors.size], p.wall, if (p.dark) 0.26f else 0.10f)
        val trim = lerp(shell, p.bubble, 0.47f)
        val bag = model(view, x + if (second) 12f else -9f, y, z, scale)
        with(bag) {
            if (second || index % 3 == 1) {
                // 背包的提环、主袋和带拉链的前袋。
                block(-4f, -21f, 4f, -17f, -2f, 2f, trim, 1.2f)
                block(-8f, -19f, 8f, 0f, -7f, 5f, shell, 3.3f)
                block(-6.5f, -10f, 6.5f, -1f, 4f, 8f, trim, 1.8f)
                front(8f) { panel(shell, -5f, -8f, 10f, 1f) }
            } else {
                // 横放的小旅行箱，绑带绕过箱顶。
                block(-12f, -15f, 12f, 0f, -7f, 7f, shell, 2f)
                for (side in -1..1 step 2) {
                    val strap = 7f * side
                    block(strap - 1f, -15.5f, strap + 1f, 0f, -7.5f, 7.5f, trim, 0.5f)
                }
                block(-4f, -17f, 4f, -15f, -2f, 2f, p.handle, 0.7f)
                front(7f) { panel(AisleLight, -3f, -10f, 6f, 3f, 0.6f) }
            }
        }
    }
}

/** 落地箱由远到近绘制。以轮子为缩放原点，上下车时已有箱子保持原位。 */
internal fun DrawScope.drawCabinLuggage(p: CarriagePalette, cabin: CarriageLayout, view: CarriageCamera, count: Float) {
    for ((index, slot) in cabin.suitcases.withIndex()) {
        if (index >= count) break
        if (!view.visible(slot.x, slot.z)) continue
        val scale = slot.scale * (count - index).coerceAtMost(1f)
        onPlane(view.horizontal(0f)) {
            drawOval(
                p.shadow, Offset(slot.x - 21f * scale, slot.z - 13f * scale),
                Size(42f * scale, 28f * scale),
            )
        }
        val shell = slot.color?.let { lerp(it, p.wall, if (p.dark) 0.26f else 0.10f) }
            ?: lerp(p.seat, p.accent, 0.24f)
        val suitcase = model(view, slot.x, 0f, slot.z, scale).turned(0f, 0f, roll = 0f, yaw = slot.yaw)
        suitcase.drawSuitcase(p, shell)
    }
}

private fun CarriageModel.drawSuitcase(p: CarriagePalette, shell: Color) {
    val trim = lerp(p.seatBase, p.floor, 0.48f)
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

internal fun DrawScope.drawCabinDoor(centerX: Float, open: Float, p: CarriagePalette) {
    // 同车视图跨车厢，门上方只保留开门灯。门玻璃和座位旁的车窗透出同一片风景。
    val doorOpening = doorOpening(centerX)
    panel(lerp(p.headrest, p.accent, open), centerX - 17f, 15f, 34f, 3f, 1.5f)
    clipPath(Path().apply { addRoundRect(doorOpening) }) {
        panel(p.floor, doorOpening.left, WINDOW_BOTTOM, doorOpening.width, DOOR_BOTTOM - WINDOW_BOTTOM)
        panel(p.headrest, doorOpening.left, 153f, doorOpening.width, 3f)
        if (open == 0f) panel(p.handle, centerX - 1f, doorOpening.top, 2f, doorOpening.height)
        for (side in intArrayOf(-1, 1)) {
            val x = (if (side < 0) doorOpening.left else centerX + 0.75f) + side * DOOR_HALF * open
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
    val top = if (p.dark) lerp(fabric, CabinLight, 0.36f) else lerp(fabric, pad, 0.44f)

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
