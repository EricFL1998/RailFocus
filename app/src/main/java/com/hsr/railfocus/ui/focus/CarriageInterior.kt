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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.hsr.railfocus.domain.model.WeatherCondition

// 车厢尺寸以侧视状态为基准。
internal const val CABIN_HEIGHT = 288f
private const val VESTIBULE_WIDTH = 94f
private const val LUGGAGE_WIDTH = 48f
private const val DOOR_INSET = 48f
internal const val SEATS_START = VESTIBULE_WIDTH
internal const val DOOR_BOTTOM = 194f
internal const val WINDOW_TOP = 32f
internal const val WINDOW_BOTTOM = 137f

// 只控制实景车厢的排距。商务座还要为前伸的脚踏和后倾的外壳留出空间。
private const val SECOND_CLASS_PITCH = 61f
internal const val FIRST_CLASS_EXTRA_PITCH = 6f

private val HsrCoachClass.seatPitch: Float
    get() = when (this) {
        HsrCoachClass.SECOND -> SECOND_CLASS_PITCH
        HsrCoachClass.FIRST -> SECOND_CLASS_PITCH + FIRST_CLASS_EXTRA_PITCH
        HsrCoachClass.BUSINESS -> 130f
    }

internal val HsrCoachClass.landscapePitch: ClosedFloatingPointRange<Float>
    get() = when (this) {
        HsrCoachClass.SECOND, HsrCoachClass.FIRST -> seatPitch..(seatPitch + 1f)
        HsrCoachClass.BUSINESS -> 126f..138f
    }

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

internal class CarriageLayout(
    val columnCount: Int,
    val coach: HsrCoachClass,
    minWidth: Float = 0f,
    luggageWidth: Float = LUGGAGE_WIDTH,
    val leftward: Boolean = false,
) {
    // 面向车头，A 始终在左窗，F 始终在右窗。向左行驶时镜头看到车厢的另一侧。
    val lanes = coach.seatLanes().let { lanes ->
        if (leftward) lanes.asReversed().map { it.copy(z = -it.z) } else lanes
    }
    val wallZ = lanes.first().let { it.z - it.width / 2f - 8f }
    val seatCount = columnCount * lanes.size
    val fittedToScreen = minWidth > 0f
    // 横屏补座后仍保留宽景窗。窗柱落在两排座椅之间，余下的排数均分给前几扇窗。
    private val windowCount = when {
        !fittedToScreen -> (columnCount + 1) / 2
        columnCount >= 7 -> (columnCount + 2) / 3
        else -> columnCount / 2
    }
    // 乘客面朝车头（+x）。返程时视口整体镜像，两端门厅都保持原宽。
    private val minimumPitch = if (fittedToScreen) coach.landscapePitch.start else coach.seatPitch
    val width = maxOf(2f * VESTIBULE_WIDTH + columnCount * minimumPitch + luggageWidth, minWidth)
    val rearDoorX = DOOR_INSET
    val frontDoorX = width - DOOR_INSET
    private val luggageEnd = width - VESTIBULE_WIDTH
    private val seatsEnd = luggageEnd - luggageWidth
    val pitch = (seatsEnd - SEATS_START) / columnCount
    val windowStarts = FloatArray(windowCount) { i ->
        val firstRow = i * (columnCount / windowCount) + minOf(i, columnCount % windowCount)
        SEATS_START + 4f + firstRow * pitch
    }
    fun windowWidth(x: Float): Float {
        val next = windowStarts.getOrNull(windowStarts.binarySearch(x) + 1) ?: (seatsEnd + 4f)
        return next - x - 12f
    }

    /** 横屏只在车尾添空排，01 排仍然紧靠车头。 */
    fun forLandscape(viewWidth: Float): CarriageLayout {
        val sceneWidth = viewWidth + 2f * VESTIBULE_WIDTH
        val available = viewWidth - LUGGAGE_WIDTH
        val fitting = (available / coach.landscapePitch.start).toInt()
        if (fitting < columnCount || sceneWidth == width) return this
        val maxPitch = coach.landscapePitch.endInclusive
        val desired = kotlin.math.ceil(available / maxPitch).toInt()
        val columns = desired.coerceIn(columnCount, fitting)
        // 余量不足以容纳完整一排时留给行李区，不拉开前面的座位。
        val extra = (available - columns * maxPitch).coerceAtLeast(0f)
        return CarriageLayout(columns, coach, sceneWidth, LUGGAGE_WIDTH + extra, leftward)
    }

    // 商务座给放倒的椅背留出空间，普通座把空间留在乘客前方。
    private val seatOffset = if (coach == HsrCoachClass.BUSINESS) 4f else -6f
    fun seatCenter(column: Int) = SEATS_START + (column + 0.5f) * pitch + seatOffset

    // 画布从车尾向车头绘制，票面排号则从车头往后数。入座、上下车和镜头共用这一处转换。
    val slots = List(seatCount) { index ->
        CarriageSeatSlot(index, lanes, seatCenter(index / lanes.size))
    }

    // 排号反向、返程时座位字母反向，两次转换还原原下标。
    fun ticketForSeat(index: Int): Int {
        val column = columnCount - 1 - index / lanes.size
        val letterIndex = index % lanes.size
        val lane = if (leftward) lanes.lastIndex - letterIndex else letterIndex
        return column * lanes.size + lane
    }

    fun seatForTicket(index: Int): CarriageSeatSlot = slots[ticketForSeat(index)]

    fun rowXFromHead(rowIndex: Int) = seatForTicket(rowIndex * lanes.size).x

    // 靠墙的大箱子常驻，随后在前排两侧添箱，商务座的窗侧只有两排箱子的空间。
    val suitcases = buildList {
        add(SuitcaseSlot(0, luggageEnd - 30f, wallZ + 22f, 1f, 0.27f))
        if (coach == HsrCoachClass.BUSINESS) {
            add(SuitcaseSlot(2, luggageEnd - 47f, wallZ + 50f, 0.86f, -0.18f, bagColors[0]))
            add(SuitcaseSlot(9, luggageEnd - 16f, wallZ + 50f, 0.78f, 0.19f, bagColors[1]))
        } else {
            // 收紧排距后两只行李箱侧放，给首排扶手桌板留足展开空间。
            add(SuitcaseSlot(2, luggageEnd - 38f, wallZ + 53f, 0.86f, -1.48f, bagColors[0]))
            add(SuitcaseSlot(9, luggageEnd - 15f, wallZ + 53f, 0.78f, 1.46f, bagColors[1]))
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

/** 隧道里保留浅色内饰，靠暖光和阴影表现天色；夜间仍使用深色内饰。 */
internal class CarriagePalette(
    colors: ColorScheme,
    tunnel: Float = 0f,
    weather: WeatherCondition? = null,
    val embedded: Boolean = false,
    canopy: Float = 0f,
    val coach: HsrCoachClass = HsrCoachClass.SECOND,
) {
    val dark = colors.background.luminance() < 0.5f
    val tunnel = tunnel.coerceIn(0f, 1f)
    private fun finish(day: Color, passage: Color, night: Color) =
        if (dark) night else lerp(day, passage, this.tunnel)

    val sun = if (dark) 0f else (1f - this.tunnel) * (1f - canopy * 0.72f) * when (weather) {
        WeatherCondition.CLEAR -> 1f
        WeatherCondition.CLOUDY -> 0.46f
        null, WeatherCondition.UNKNOWN -> 0.75f
        else -> 0f
    }
    val wall = finish(Color(0xFFEEE8DC), Color(0xFFE3CDB4), Color(0xFF35373D))
    val wainscot = when (coach) {
        HsrCoachClass.SECOND -> finish(Color(0xFFA2AD98), Color(0xFF707B7D), Color(0xFF303B3F))
        HsrCoachClass.FIRST -> finish(Color(0xFF91A9B4), Color(0xFF788993), Color(0xFF2D3C4A))
        HsrCoachClass.BUSINESS -> finish(Color(0xFFBE9D83), Color(0xFF99765D), Color(0xFF483339))
    }
    val floor = finish(Color(0xFFB8AEA1), Color(0xFF8F8075), Color(0xFF312F33))
    val aisle = lerp(floor, AisleLight, if (dark) 0.06f else 0.19f)
    val door = lerp(wall, wainscot, 0.62f)
    val handle = lerp(door, colors.onSurfaceVariant, 0.45f)
    val edge = AisleLight
    val accent = colors.primary
    val seat = when (coach) {
        HsrCoachClass.SECOND -> finish(Color(0xFF8BA276), Color(0xFF7F945F), Color(0xFF52674C))
        HsrCoachClass.FIRST -> finish(Color(0xFF608AAF), Color(0xFF587893), Color(0xFF365774))
        HsrCoachClass.BUSINESS -> finish(Color(0xFFAB4855), Color(0xFF9F4850), Color(0xFF773844))
    }
    val seatBase = when (coach) {
        HsrCoachClass.SECOND -> finish(Color(0xFF54664A), Color(0xFF4E593D), Color(0xFF2D3933))
        HsrCoachClass.FIRST -> finish(Color(0xFF334B63), Color(0xFF3F4A5B), Color(0xFF202F44))
        HsrCoachClass.BUSINESS -> finish(Color(0xFF573342), Color(0xFF573039), Color(0xFF331F2A))
    }
    val headrest = finish(Color(0xFFFEFDF8), Color(0xFFF7E9D7), Color(0xFFB6B3A0))
    val rearHeadrest = lerp(headrest, seat, 0.28f)
    val rearSeat = lerp(seat, floor, 0.24f)
    val armrest = lerp(seat, seatBase, 0.62f)
    val seatShell = lerp(headrest, wainscot, if (dark) 0.55f else 0.26f)
    val brass = finish(Color(0xFFDBAA64), Color(0xFFD69D54), Color(0xFFB68751))
    val shadow = colors.scrim.copy(alpha = if (dark) 0.20f else 0.08f)

    val bubble = colors.surfaceContainerLowest
    val bubbleText = colors.onSurfaceVariant
    val selfBubble = colors.primaryContainer
    val selfText = colors.onPrimaryContainer
    val shell = CarriageShell(this)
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
                block(-8f, -19f, 8f, 0f, -7f, 5f, shell, 3.3f, finish = CabinFinish.CUSHION)
                block(-6.5f, -10f, 6.5f, -1f, 4f, 8f, trim, 1.8f, finish = CabinFinish.CUSHION)
                front(8f) { panel(shell, -5f, -8f, 10f, 1f) }
            } else {
                // 横放的小旅行箱，绑带绕过箱顶。
                block(-12f, -15f, 12f, 0f, -7f, 7f, shell, 2f, finish = CabinFinish.ENAMEL)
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
            contactShadow(slot.x - 2f * scale, slot.z, 26f * scale, 23f * scale)
        }
        val shell = slot.color?.let { lerp(it, p.wall, if (p.dark) 0.26f else 0.10f) }
            ?: lerp(p.seat, p.seatBase, 0.4f)
        val suitcase = model(view, slot.x, 0f, slot.z, scale).turned(0f, 0f, roll = 0f, yaw = slot.yaw)
        suitcase.drawSuitcase(p, shell)
    }
}

internal fun CarriageModel.drawSuitcase(p: CarriagePalette, shell: Color) {
    val trim = lerp(shell, Color(0xFF1C2520), 0.58f)
    val metal = lerp(p.handle, p.headrest, 0.36f)
    val rubber = Color(0xFF252824)
    for (side in -1..1 step 2) {
        val wheelX = 11f * side
        for (axle in -1..1 step 2) {
            val wheelZ = 6f * axle
            block(wheelX - 2.5f, -5.2f, wheelX + 2.5f, 0f, wheelZ - 2.4f, wheelZ + 2.4f,
                rubber, 2.4f, trim, rubber, finish = CabinFinish.ENAMEL)
            front(wheelZ + 2.4f) { drawCircle(metal, 1.35f, Offset(wheelX, -2.6f)) }
        }
    }
    // 箱壳、中间的拉链和正面的压纹。
    block(-16f, -46f, 16f, -4f, -10f, -1f, shell, 3.2f, finish = CabinFinish.ENAMEL)
    block(-15.6f, -45.5f, 15.6f, -4.5f, -2f, 1.5f, trim, 1.2f)
    block(-16f, -46f, 16f, -4f, 1f, 10f, shell, 3.8f, finish = CabinFinish.BACK)
    front(10f) {
        for (rib in -1..1) {
            val ribX = rib * 7f
            panel(Color(0x1F141E1A), ribX - 0.6f, -32f, 1f, 22f, 0.5f)
            panel(Color(0x26FFFFE9), ribX + 0.35f, -32f, 0.6f, 22f, 0.3f)
        }
    }
    block(-4.5f, -40f, 4.5f, -37f, 9f, 11f, p.headrest, 0.9f, finish = CabinFinish.ENAMEL)

    // 两根伸缩杆嵌入后半箱壳，提手装在顶部。
    for (side in -1..1 step 2) {
        val rodX = side * 6f
        block(rodX - 0.8f, -65f, rodX + 0.8f, -45f, -7f, -5f, metal, 0.6f, finish = CabinFinish.BACK)
    }
    block(-8.5f, -68f, 8.5f, -64f, -8f, -4f, trim, 1.5f, finish = CabinFinish.ENAMEL)
    block(-6f, -47.8f, 6f, -45.5f, 2f, 6f, trim, 1.2f, finish = CabinFinish.ENAMEL)
}

internal fun DrawScope.drawCabinDoor(centerX: Float, open: Float, p: CarriagePalette) {
    // 同车视图跨车厢，门上方只保留开门灯。门玻璃和座位旁的车窗透出同一片风景。
    val doorOpening = doorOpening(centerX)
    val outline = Path().apply { addRoundRect(doorOpening) }
    panel(p.shell.lining, centerX - 15f, 34f, 30f, 4f, 2f)
    panel(lerp(AisleLight, p.accent, open), centerX - 14f, 35f, 28f, 2f, 1f)
    drawPath(outline, p.shell.recess, style = Stroke(6f))
    drawPath(outline, p.shell.lining, style = Stroke(2f))
    clipPath(outline) {
        if (open > 0f) {
            // 门开启时延续窗外的站台地砖，踏步下留出与车体之间的暗缝。
            val slab = if (p.dark) Color(0xFF736B69) else Color(0xFFF0E9DE)
            drawRect(
                Brush.verticalGradient(listOf(slab, lerp(slab, p.floor, 0.7f)), WINDOW_BOTTOM, 178f),
                Offset(doorOpening.left, WINDOW_BOTTOM), Size(doorOpening.width, DOOR_BOTTOM - WINDOW_BOTTOM),
            )
            val joint = p.shadow.copy(alpha = 0.3f)
            for (i in -1..1) {
                drawLine(joint, Offset(centerX + i * 27f, WINDOW_BOTTOM), Offset(centerX + i * 37f, 178f), 0.7f)
            }
            panel(joint, doorOpening.left, 154f, doorOpening.width, 0.9f)
            panel(Color(0xFF353D3C), doorOpening.left, 178f, doorOpening.width, 8f)
            panel(p.handle, doorOpening.left, 185f, doorOpening.width, 10f)
            panel(Color(0xFFF2BF57), doorOpening.left, 184f, doorOpening.width, 2f)
            repeat(3) { panel(p.headrest, doorOpening.left, 187f + it * 2.5f, doorOpening.width, 0.72f) }
        }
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
                p.shell.slidingDoor,
            )
            drawRoundRect(
                p.shell.lining, Offset(glass.left, glass.top), Size(glass.width, glass.height),
                CornerRadius(8f), style = Stroke(1.6f),
            )
            panel(p.door.copy(alpha = 0.12f), glass.left, glass.top, glass.width, glass.height, 8f)
            val grip = x + if (side < 0) 29f else 5f
            panel(p.shell.lining, grip - 0.7f, 124.2f, 4.9f, 17.8f, 2.45f)
            panel(p.handle, grip, 125f, 3.5f, 16f, 1.75f)
            panel(p.headrest, grip + 0.3f, 125.7f, 0.65f, 13f, 0.3f)
        }
    }
}

private const val SEAT_TOP = -22.3f
private const val HEADREST_BOTTOM = -55.5f
private const val BACK_FACE_X = -10.8f
private const val BACK_LEAN = -4.2f
// 扶手沿 z = ±20 的分界线对称布置，两排共用。软包在扶手的内侧收边。
private const val ARM_HALF_WIDTH = 2.2f
private const val PAD_HALF_WIDTH = 20f - ARM_HALF_WIDTH

// 人物腰部与椅背绕同一根轴转动。角度以弧度计，负值向车尾倾斜。
internal const val BUSINESS_RECLINE = -0.96f

private fun CarriageModel.backrestAt(recline: Float) =
    if (recline == 0f) this else turned(-8f, -29f, BUSINESS_RECLINE * recline)

internal fun CarriageModel.backrestFacesViewer(recline: Float = 0f): Boolean =
    backrestAt(recline).leftFacesViewer(BACK_FACE_X, SEAT_TOP, BACK_LEAN / (HEADREST_BOTTOM - SEAT_TOP))

/** 相机在椅面上方、车厢近侧。底座、远扶手、坐垫和靠背依次绘制，靠背可延后遮住乘客。 */
internal fun CarriageModel.drawSeat(
    p: CarriagePalette,
    rear: Boolean,
    own: Boolean = false,
    outerEdge: Boolean = true,
    deferBackrest: Boolean = false,
    recline: Float = 0f,
    leftward: Boolean = false,
    tray: SeatTrayTable? = null,
) {
    val fabric = if (rear) p.rearSeat else p.seat
    val pad = if (rear) p.rearHeadrest else p.headrest
    val base = p.seatBase
    val lit = lerp(fabric, if (p.dark) CabinLight else pad, if (p.dark) 0.27f else 0.34f)
    val edge = lerp(fabric, base, 0.42f)

    if (p.coach == HsrCoachClass.BUSINESS) {
        top(0f) { contactShadow(1f, 1f, 39f, 32f) }
        block(-23f, -15f, 13f, 0f, -16f, 16f, base, 3f, base, base, finish = CabinFinish.BASE)
        // 收起时贴在坐垫前沿。先抬起支架，再让脚踏沿支架滑出，避免旋转时扫过地板。
        with(turned(13f, -18f, 1.57f - 1.52f * recline)) {
            val end = 25f + 16f * recline * recline
            block(12f, -21.6f, end, -15f, -12f, 12f, edge, 2.4f, fabric, base, finish = CabinFinish.CUSHION)
            block(end - 8f, -22.3f, end, -16f, -12.5f, 12.5f, fabric, 2f, lit, edge, finish = CabinFinish.CUSHION)
        }
        drawArmrest(p, -20f, leftward = leftward, tray = tray)
        block(-23f, SEAT_TOP, 17f, -12f, -14f, 14f, fabric, 4f, lit, edge, finish = CabinFinish.CUSHION)
    } else {
        top(0f) { contactShadow(-2f, 2f, 26f, 36f) }
        block(-14.6f, -12.8f, 10.6f, 0f, -13f, 13f, base, 1.8f, base, base, finish = CabinFinish.BASE)
        block(-21f, -14.4f, 13.6f, -12.8f, -20f, 20f, base, 0.7f, edge, base)
        if (outerEdge || leftward && tray != null) drawArmrest(p, -20f, leftward = leftward, tray = tray)
        // 软包只占据靠背以下的空间。俯视时坐垫不能越过上方的靠背和头枕。
        block(-22f, SEAT_TOP, 15f, -14.4f, -PAD_HALF_WIDTH, PAD_HALF_WIDTH, fabric, 3.4f, lit, edge,
            finish = CabinFinish.CUSHION)
    }
    if (!deferBackrest) drawBackrest(p, rear, own, recline)
}

internal fun CarriageModel.drawBackrest(
    p: CarriagePalette,
    rear: Boolean,
    own: Boolean = false,
    recline: Float = 0f,
) {
    val fabric = if (rear) p.rearSeat else p.seat
    val pad = if (rear) p.rearHeadrest else p.headrest
    val edge = lerp(fabric, p.seatBase, 0.42f)
    val linen = if (own) lerp(pad, p.accent, reveal * 0.65f) else pad
    if (p.coach == HsrCoachClass.BUSINESS) with(backrestAt(recline)) {
        // 高靠背的浅色外壳沿两翼包住头枕。内垫与其余席别共用乘客倚靠的斜面。
        block(-29f, -80f, -19f, -9f - 10f * recline, -18.6f, 18.6f, p.seatShell, 4.5f, pad, p.wainscot,
            lean = -9f, finish = CabinFinish.ENAMEL)
        block(-23f, HEADREST_BOTTOM, BACK_FACE_X, SEAT_TOP, -14f, 14f, fabric, 3.5f, fabric, edge,
            lean = BACK_LEAN, finish = CabinFinish.BACK)
        block(-30f, -76f, -14f, HEADREST_BOTTOM, -14f, 14f, fabric, 5f, fabric, edge,
            lean = -2f, finish = CabinFinish.CUSHION)
        block(-25f, -74f, -12f, -59f, -10f, 10f, linen, 4f, pad, linen, finish = CabinFinish.CUSHION)
        for (side in -1..1 step 2) {
            val z = side * 15.5f
            block(-26f, -75f, -10f, -43f, z - 2.8f, z + 2.8f, fabric, 2.7f, fabric, edge,
                lean = -5f, finish = CabinFinish.CUSHION)
        }
    } else {
        block(-22.6f, HEADREST_BOTTOM, BACK_FACE_X, SEAT_TOP, -PAD_HALF_WIDTH, PAD_HALF_WIDTH,
            fabric, 2.2f, fabric, edge, lean = BACK_LEAN, finish = CabinFinish.BACK)
        if (p.coach == HsrCoachClass.FIRST) {
            // 一等座的靠巾嵌在加厚的蓝色头枕中，保留两侧软包。
            block(-30f, -77f, -14f, HEADREST_BOTTOM, -PAD_HALF_WIDTH, PAD_HALF_WIDTH, fabric, 4.5f,
                fabric, edge, lean = -1f, finish = CabinFinish.CUSHION)
            block(-28f, -77.5f, -12f, -59f, -13f, 13f, linen, 3.8f, pad, linen, finish = CabinFinish.CUSHION)
        } else {
            block(-27.9f, -74.8f, -14.6f, HEADREST_BOTTOM, -PAD_HALF_WIDTH, PAD_HALF_WIDTH, linen, 4.1f, pad, linen,
                lean = -0.9f, finish = CabinFinish.CUSHION)
        }
    }
}

internal fun CarriageModel.drawArmrest(
    p: CarriagePalette,
    z: Float = 20f,
    own: Boolean = false,
    leftward: Boolean = false,
    tray: SeatTrayTable? = null,
) {
    val support = p.seatBase
    val cover = if (own) lerp(p.armrest, p.accent, 0.32f) else p.armrest
    val right = (z > 0f) != leftward
    val business = p.coach == HsrCoachClass.BUSINESS
    if (business || right && tray?.fromArmrest == true) {
        // 每把座椅都有独立的侧台，靠过道的一面也收在本座范围内。
        val side = if (z > 0f) TraySlot.CENTER else -TraySlot.CENTER
        if (business) {
            block(-27f, -30f, 14f, -6f, side - 3f, side + 3f, p.seatShell, 2.9f, p.headrest, p.wainscot,
                lean = -2f, finish = CabinFinish.ENAMEL)
            block(-26f, -30f, 14f, -27.6f, side - 3.3f, side + 3.3f, p.brass, 1f)
        } else {
            // 首排前方是行李区，收纳盒直接接在坐垫右侧，不借用相邻座位的扶手。
            block(-15f, -27.5f, -9f, -14.4f, side - 2f, side + 2f, support, 1.1f,
                finish = CabinFinish.BASE)
            block(-22f, -30.4f, 13.5f, -25.7f, side - 3f, side + 3f, cover, 1.9f, cover, support)
        }
        val pad = lerp(cover, p.headrest, 0.34f)
        if (right) {
            // 桌板从收纳到完全展开都与右扶手同层。返程时两者一起移到乘客远侧。
            val start = TraySlot.START - 0.8f
            val end = TraySlot.END + 0.8f
            val rimY = TraySlot.LIP
            block(start, TraySlot.FLOOR, end, -29.5f, side - 2.6f, side + 2.6f, support, 0.4f, support)
            block(-26f, TraySlot.TOP, start, -29.5f, side - 3.3f, side + 3.3f, cover, 1.6f, pad, support)
            block(end, TraySlot.TOP, 14f, -29.5f, side - 3.3f, side + 3.3f, cover, 1f, pad, support)
            block(start, rimY, end, -29.5f, side - 3.3f, side - 2.3f, cover, 0.45f, pad, support)
            val rightArm = if (leftward) reversedDepth() else this
            rightArm.drawTrayLid(p, cover, pad, tray?.lid ?: 0f)
            tray?.drawAtMount()
            block(start, rimY, end, -29.5f, side + 2.3f, side + 3.3f, cover, 0.45f, pad, support)
            rightArm.drawTrayMount(p)
            return
        }
        block(-26f, TraySlot.TOP, 14f, -29.5f, side - 3.3f, side + 3.3f, cover, 2.1f,
            pad, support, finish = CabinFinish.CUSHION)
        top(TraySlot.TOP) {
            panel(support, 0f, side - 1.8f, 10f, 3.6f, 1.8f)
            panel(p.brass, 2f, side - 0.7f, 4f, 1.4f, 0.7f)
            panel(AisleLight, 7f, side - 0.7f, 1.4f, 1.4f, 0.7f)
        }
        return
    }
    if (right) tray?.drawAtMount()
    block(-14.4f, -25.7f, -10f, -14.4f, z - 1.5f, z + 1.5f, support, 1f, support, support, finish = CabinFinish.BASE)
    val end = if (p.coach == HsrCoachClass.FIRST) 13f else 8f
    block(-20f, -32f, end, -25.7f, z - ARM_HALF_WIDTH, z + ARM_HALF_WIDTH, cover, 2.1f,
        lerp(cover, p.headrest, 0.46f), support, finish = CabinFinish.CUSHION)
}
