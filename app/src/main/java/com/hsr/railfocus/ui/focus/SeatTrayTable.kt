package com.hsr.railfocus.ui.focus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.ui.components.SpiritBody
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val settle = CubicBezierEasing(0.38f, 0f, 0.62f, 1f)
private val seatAdjustment = tween<Float>(1_600, easing = settle)
private val pullOut = tween<Float>(1_600, delayMillis = 280, easing = LinearEasing)
// 收纳进度从桌面经过左臂夹持点，再到座位内侧。上车只反向走前一段。
private const val HELD_AT_SIDE = 0.65f

/** 每把椅子独立调节。先坐稳再取桌板，反向操作先收桌板再放倒椅背。 */
internal class SeatAdjustment {
    private val back = Animatable(0f)
    private val table = Animatable(0f)
    private val putAway = Animatable(0f)
    private var owner: String? = null
    var currentActivity by mutableStateOf<PassengerActivity?>(null)
        private set
    val recline get() = back.value
    val tray get() = table.value
    val packed get() = (putAway.value / HELD_AT_SIDE).coerceAtMost(1f)
    val lower get() = ((putAway.value - HELD_AT_SIDE) / (1f - HELD_AT_SIDE)).coerceAtLeast(0f)

    suspend fun adjust(occupant: String?, activity: PassengerActivity?, relax: Boolean, reduced: Boolean) {
        val changed = occupant != owner
        owner = occupant
        val needsTable = activity?.requiresUprightSeat == true
        val target = if (occupant != null && !needsTable && relax) 1f else 0f
        // 原来的道具放到座位内侧以后才切换，避免道具在手上直接变成另一件。
        val previous = currentActivity?.item
        if (!changed && !reduced && previous != null && activity != null &&
            previous != activity.item && previous.visibleAt(tray, packed)
        ) {
            if (previous == PassengerItem.LAPTOP && tray > TRAY_UNFOLDED) {
                table.animateTo(TRAY_UNFOLDED, tween(240, easing = LinearEasing))
            }
            val duration = if (previous == PassengerItem.HEADPHONES) 300 else previous.packMs.toInt() + 160
            putAway.animateTo(1f, tween(duration, easing = LinearEasing))
        }
        currentActivity = activity
        // 新乘客接续过道里的握姿。同一物品切换用途时保留放到一半的进度。
        if (changed && needsTable && !reduced) {
            putAway.snapTo(HELD_AT_SIDE)
        } else if (putAway.value > 0f && (reduced || !needsTable || previous != activity.item)) {
            putAway.snapTo(0f)
        }
        if (reduced) {
            back.snapTo(target)
            table.snapTo(if (needsTable) 1f else 0f)
        } else if (needsTable) {
            if (recline > 0f) back.animateTo(0f, tween(720))
            if (changed) table.snapTo(0f)
            // 坐稳后右手只展开桌板，左手保持夹持。桌板放平后反向播放取物动作。
            if (tray < TRAY_UNFOLDED) {
                table.animateTo(TRAY_UNFOLDED, pullOut)
            } else if (tray > TRAY_UNFOLDED && activity.usesLaptop && previous != PassengerItem.LAPTOP) {
                table.snapTo(TRAY_UNFOLDED)
            }
            if (packed > 0f) {
                putAway.animateTo(0f, tween(activity.item.packMs.toInt(), easing = settle))
            }
            // 最后一段仅控制电脑开盖，机身完全放下后才交给右手。
            if (tray < 1f && activity.usesLaptop) {
                table.animateTo(1f, tween(340, easing = LinearEasing))
            } else if (tray < 1f) {
                table.snapTo(1f)
            }
        } else {
            if (tray > 0f) table.animateTo(0f, tween(480, easing = LinearEasing))
            if (recline != target) back.animateTo(target, if (occupant == null) tween(720) else seatAdjustment)
        }
    }
}

private const val TRAY_HALF = 13f
internal const val TRAY_UNFOLDED = 0.82f
internal const val TOOLS_STOWED = 0.36f

// 每一帧只有一处负责右臂。桌板展开后由活动接手，拿走物品后再交还桌板。
internal enum class TrayHand { ACTIVITY, LAPTOP_LID, TRAY }

internal fun trayHand(progress: Float, packed: Float, laptop: Boolean): TrayHand = when {
    progress < TRAY_UNFOLDED -> TrayHand.TRAY
    laptop && packed > 0f -> TrayHand.TRAY
    laptop && progress < 1f -> TrayHand.LAPTOP_LID
    packed >= TOOLS_STOWED -> TrayHand.TRAY
    else -> TrayHand.ACTIVITY
}
private const val THICKNESS = 2.4f
private const val OUTER_EDGE = 34f

// 乘客右手侧为局部 +z。横销固定在扶手前端，纵轴位于第一片桌板的外沿。
internal object TraySlot {
    const val CENTER = 16f
    const val LID_EDGE = CENTER + 2.4f
    // 软包、盖板和放平的桌板共用同一顶面，横销位于板厚中心。
    const val TOP = -34f
    const val LIP = TOP + 1.4f
    const val FLOOR = LIP + 1.2f
    const val START = -25f
    const val END = 12f
    const val PIN_X = 10f
    const val PIN_Y = TOP + THICKNESS / 2f
}

internal fun CarriageModel.drawTrayLid(p: CarriagePalette, cover: Color, pad: Color, lift: Float) {
    val edge = TraySlot.LID_EDGE
    val cap = hinged(TraySlot.LIP, edge, -1.68f * lift)
    cap.block(TraySlot.START, TraySlot.TOP, TraySlot.PIN_X - 2.5f, TraySlot.LIP + 0.4f,
        edge - 4.8f, edge, cover, 0.65f, pad, p.seatBase)
    cap.top(TraySlot.TOP) {
        panel(p.brass, -6f, TraySlot.CENTER - 1f, 6f, 2f, 0.6f)
    }
}

internal fun CarriageModel.drawTrayMount(p: CarriagePalette) {
    val x = TraySlot.PIN_X
    val y = TraySlot.PIN_Y
    val z = TraySlot.CENTER
    // 两侧轴耳嵌进扶手，销轴穿过中间的转臂。收起后仍能看到同一枚轴帽。
    for (side in -1..1 step 2) {
        val ear = z + side * 2.4f
        block(x - 2.6f, TraySlot.TOP, x + 2.6f, TraySlot.FLOOR + 0.6f,
            ear - 0.9f, ear + 0.9f, p.seatBase, 0.45f, p.brass)
    }
    block(x - 1f, y - 1f, x + 1f, y + 1f, z - 3.3f, z + 3.3f, p.brass, 0.75f)
    front(z + 3.3f) {
        drawCircle(p.brass, 1.1f, Offset(x, y))
        drawCircle(p.seatBase, 0.5f, Offset(x, y))
    }
}

internal fun trayPhase(value: Float, start: Float, end: Float): Float {
    val t = ((value - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 三个席别共用桌面、手臂和物品的交接时机。商务座和无前排的首排从右扶手取板。 */
internal class SeatTrayTable(
    chair: CarriageModel,
    private val palette: CarriagePalette,
    private val progress: Float,
    private val leftward: Boolean = false,
    private val body: SpiritBody? = null,
    private val packed: Float = 0f,
    private val laptop: Boolean = false,
    seatBackPitch: Float? = null,
) {
    private val seat = if (leftward) chair.reversedDepth() else chair
    private val ratio = seat.depthRatio
    private val back = seatBackPitch?.let {
        SeatBackTray(it, palette.coach == HsrCoachClass.FIRST, progress)
    }
    val fromArmrest get() = back == null
    val forwardLean: Float get() = back?.lean ?: 0f

    private fun phase(start: Float, end: Float) = trayPhase(progress, start, end)

    private val reach = phase(0f, 0.14f)
    val lid = phase(0.04f, 0.15f) - phase(0.48f, 0.59f)
    private val swing = phase(0.15f, 0.49f)
    private val turn = -PI.toFloat() * (1f - swing)
    private val lower = phase(0.49f, 0.65f)
    private val incline = 0.5f * PI.toFloat() * (1f - lower)
    private val unfold = phase(0.65f, TRAY_UNFOLDED)
    val ready = progress >= TRAY_UNFOLDED
    val open = phase(TRAY_UNFOLDED, 0.94f)
    val rightHand = trayHand(progress, packed, laptop)

    // 返程时右扶手先于乘客绘制。跨过双膝的板面应在腿之后、躯干之前绘制。
    private val aboveLegs = leftward && body != null && progress > 0f && (back != null || swing == 1f)

    fun drawAtMount() {
        if (!aboveLegs) draw()
    }

    fun drawAboveLegs() {
        if (aboveLegs) draw()
    }

    // 每帧每席一张桌板。右扶手在近侧时，等桌面画好再放上物品，返程时扶手已经画好。
    private var contents: (() -> Unit)? = null

    fun onTable(draw: () -> Unit) {
        if (leftward) draw() else contents = draw
    }

    // 桌面物品还在等待绘制时，遮住它的前景也要等到同一层，避免交接时突然改变遮挡关系。
    fun inFrontOfItems(draw: () -> Unit) {
        val items = contents
        if (items == null) {
            draw()
        } else {
            contents = {
                items()
                draw()
            }
        }
    }

    fun draw() {
        // 侧面抽出时，前臂在竖起的叠板内侧。手到达上沿以后才越过板面。
        val behind = fromArmrest && !leftward && swing < 1f
        val operator = body.takeUnless { progress == 0f || rightHand == TrayHand.ACTIVITY }
        if (back != null) back.draw(seat, palette) else if (!behind) drawTray()
        if (leftward) {
            if (operator != null) drawArm(operator)
        } else if (operator != null || contents != null) {
            // 收拾时手和物品降到腿边，近侧扶手要遮住它们，桌板和轴套始终留在外面。
            fun drawContents() {
                if (operator != null && rightHand == TrayHand.LAPTOP_LID) drawArm(operator)
                contents?.invoke()
                if (operator != null && rightHand == TrayHand.TRAY) drawArm(operator)
            }
            if (fromArmrest) seat.aboveRim(TraySlot.TOP, TraySlot.LID_EDGE, ::drawContents)
            else drawContents()
        }
        if (behind) drawTray()
    }

    private fun drawTray() {
        if (swing == 0f) return
        val arm = seat.turned(TraySlot.PIN_X, TraySlot.PIN_Y, turn)
        if (swing < 1f) seat.aboveRim(TraySlot.LIP, TraySlot.CENTER) { drawPanels(arm) }
        else drawPanels(arm)
    }

    private fun drawPanels(arm: CarriageModel) {
        val p = palette
        val wood = lerp(p.wainscot, p.brass, 0.46f)
        val rim = lerp(p.seatBase, p.brass, 0.37f)
        val top = lerp(p.seatShell, p.brass, 0.24f)
        val x = TraySlot.PIN_X
        val z = TraySlot.CENTER
        val seam = z - TRAY_HALF
        val y = TraySlot.TOP
        val bottom = y + THICKNESS
        val half = arm.hinged(y, z, -incline)
        val flap = half.hinged(y, seam, -PI.toFloat() * (1f - unfold))

        half.block(x, y, OUTER_EDGE, bottom, seam, z, wood, 0.6f, top, rim, finish = CabinFinish.ENAMEL)
        flap.block(x, y, OUTER_EDGE, bottom, seam - TRAY_HALF, seam, wood, 0.6f, top, rim,
            finish = CabinFinish.ENAMEL)
        // 纵轴直接嵌在板边，轴套咬进扶手的两片轴耳之间。
        arm.block(x - 1.2f, y, x + 13f, bottom, z - 0.7f, z + 0.7f, p.seatBase, 0.6f, p.brass)
        arm.block(x - 1.5f, y, x + 2.6f, bottom, z - 1.6f, z + 1.6f, p.brass, 0.55f)
        if (unfold < 0.5f) flap.top(bottom) {
            panel(rim, x + 1.5f, seam - 2.8f, OUTER_EDGE - x - 3f, 0.7f, 0.35f)
            drawCircle(p.brass, 0.6f, Offset(x + 2f, seam - 2.45f))
            drawCircle(p.brass, 0.6f, Offset(OUTER_EDGE - 2f, seam - 2.45f))
        }
        if (unfold > 0.55f) flap.top(y) {
            panel(wood, x + 1f, seam - 0.22f, OUTER_EDGE - x - 2f, 0.22f)
            drawCircle(wood, 2.1f, Offset(OUTER_EDGE - 3.5f, seam - 10f))
            drawCircle(rim, 1.55f, Offset(OUTER_EDGE - 3.5f, seam - 10f))
        }
    }

    private fun drawArm(body: SpiritBody) {
        if (back != null && !ready) return back.drawArm(seat, body)
        // 起初握在纵轴末端以外。叠板转出时沿内侧换到折缝，始终绕开扶手前端的横销。
        val sweep = 0.5f * PI.toFloat() * swing
        val seamY = TraySlot.TOP - TRAY_HALF * ratio * sin(incline)
        val gripX = TraySlot.PIN_X - 17f * cos(sweep) + 10f * lower
        val gripY = TraySlot.PIN_Y - 1.8f * cos(sweep) +
            (seamY - TraySlot.PIN_Y - 1.5f - 3f * lower) * sin(sweep)
        val inside = (THICKNESS / ratio + 1.7f) * (1f - phase(0.45f, 0.49f))
        val seamZ = TraySlot.CENTER - TRAY_HALF * cos(incline) - inside

        // 先托住上沿放平，再移到第二片的自由边掀开。收回时沿原路反向操作。
        val release = phase(0.72f, TRAY_UNFOLDED)
        val fold = PI.toFloat() * unfold
        val radius = TRAY_HALF - 1.6f
        val gripZ = seamZ + radius * phase(0.61f, 0.67f) * cos(fold)
        val lift = radius * ratio * sin(fold) * (1f - release)
        // 左手接稳物品后，右肘移到身前，空出来的右手再去抓桌板折缝。
        val free = ((packed - TOOLS_STOWED) / 0.44f).coerceIn(0f, 1f)
        val releaseTool = if (ready && !laptop) 7.5f * (1f - free) else 0f
        // 手扶着屏幕上沿开合，完全展开后才回到键盘。屏幕长度换算为座椅单位。
        val screen = if (rightHand == TrayHand.LAPTOP_LID) 8.3f * PASSENGER_UNIT * (1f - phase(0.94f, 1f)) else 0f
        val stretch = screen * (1f + sin(laptopLidAngle(open)))
        val raise = lift + screen * cos(laptopLidAngle(open))
        val handX = 3f + (gripX - 3f) * reach - 10f * release + releaseTool + stretch
        val handY = -28f + (gripY + 28f) * reach + 1.2f * release - raise
        val handZ = 10f + (gripZ - 10f) * (reach - release)
        val elbowX = -6f + (7f + 2f * free) * swing + 0.4f * stretch
        val elbowY = -28f - 7f * reach - 4f * swing + 0.4f * minOf(0f, handY + 39f)
        val elbowZ = 10f + 1.5f * reach
        seat.drawTrayArm(body, elbowX, elbowY, elbowZ, handX, handY, handZ)
    }
}

internal fun CarriageModel.drawTrayArm(
    body: SpiritBody, elbowX: Float, elbowY: Float, elbowZ: Float, handX: Float, handY: Float, handZ: Float,
    shoulderX: Float = -5f,
) {
    val paint = body.bodyRamp
    sleeve(shoulderX, -37f, 8f, elbowX, elbowY, elbowZ, 2.25f, paint[1], paint[2])
    sleeve(elbowX, elbowY, elbowZ, handX, handY, handZ, 2.1f, paint[2], paint[3])
    block(handX - 2.6f, handY - 2.3f, handX + 2.6f, handY + 2.3f,
        handZ - 1.8f, handZ + 1.8f, paint[3], 1.3f)
}

// 把桌面和人物的坐标对齐。电脑和纸张的底边都在人物网格的 y = 27.3。
internal const val WORKSPACE_X = 3.5f
internal const val WORKSPACE_Y = SEATED_HEIGHT + TraySlot.TOP / PASSENGER_UNIT - 27.3f
