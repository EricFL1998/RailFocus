package com.hsr.railfocus.ui.focus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.hsr.railfocus.ui.components.SpiritBody
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val seatAdjustment = tween<Float>(1_600, easing = CubicBezierEasing(0.38f, 0f, 0.62f, 1f))
private val pullOut = tween<Float>(1_950, delayMillis = 280, easing = LinearEasing)

/** 每把椅子独立调节。先坐稳再取桌板，反向操作先收桌板再放倒椅背。 */
internal class BusinessSeatAdjustment {
    private val back = Animatable(0f)
    private val table = Animatable(0f)
    private var owner: String? = null
    val recline get() = back.value
    val tray get() = table.value

    suspend fun adjust(occupant: String?, needsTable: Boolean, relax: Boolean, reduced: Boolean) {
        val changed = occupant != owner
        owner = occupant
        val target = if (occupant != null && !needsTable && relax) 1f else 0f
        if (reduced) {
            back.snapTo(target)
            table.snapTo(if (needsTable) 1f else 0f)
        } else if (needsTable) {
            back.snapTo(0f)
            if (changed) table.snapTo(0f)
            if (tray < 1f) table.animateTo(1f, pullOut)
        } else {
            if (tray > 0f) table.animateTo(0f, tween(480, easing = LinearEasing))
            if (recline != target) back.animateTo(target, if (occupant == null) tween(720) else seatAdjustment)
        }
    }
}

// 桌面对应人物网格的 y = 21，电脑、纸张的底边都在 y = 27.3。
private const val TRAY_TOP = (21f - 40.5f) * 1.92f
private const val TRAY_HALF = 13f
internal const val TRAY_UNFOLDED = 0.82f
private const val THICKNESS = 2.4f
private const val OUTER_EDGE = 34f

// 乘客右手侧为局部 +z。横销固定在扶手前端，纵轴位于第一片桌板的外沿。
internal object TraySlot {
    const val CENTER = 16f
    const val TOP = -34f
    const val FLOOR = TOP + 1.2f
    const val START = -25f
    const val END = 12f
    const val PIN_X = 10f
    const val PIN_Y = TOP - 0.8f
}

internal fun CarriageModel.drawTrayLid(p: CarriagePalette, cover: Color, pad: Color, lift: Float) {
    val edge = TraySlot.CENTER + 2.4f
    val cap = hinged(TraySlot.TOP, edge, -1.68f * lift)
    cap.block(TraySlot.START, TraySlot.TOP - 1.5f, TraySlot.PIN_X - 2.5f, TraySlot.TOP + 0.4f,
        edge - 4.8f, edge, cover, 0.65f, pad, p.seatBase)
    cap.top(TraySlot.TOP - 1.5f) {
        panel(p.brass, -6f, TraySlot.CENTER - 1f, 6f, 2f, 0.6f)
    }
}

internal fun CarriageModel.drawTrayMount(p: CarriagePalette) {
    val x = TraySlot.PIN_X
    val y = TraySlot.PIN_Y
    val z = TraySlot.CENTER
    // 两侧轴耳嵌进扶手，销轴穿过中间的转臂。收起后仍能看到同一枚轴帽。
    for (side in -1..1 step 2) {
        val ear = z + side * 2f
        block(x - 2.3f, y - 1.55f, x + 2.3f, TraySlot.FLOOR + 0.6f,
            ear - 0.65f, ear + 0.65f, p.seatBase, 0.6f, p.brass)
    }
    block(x - 1f, y - 1f, x + 1f, y + 1f, z - 2.7f, z + 2.7f, p.brass, 0.75f)
    front(z + 2.7f) {
        drawCircle(p.brass, 1.1f, Offset(x, y))
        drawCircle(p.seatBase, 0.5f, Offset(x, y))
    }
}

/** 翻开扶手盖，绕固定横销向前翻出叠板，绕纵轴放平，再沿折缝打开第二片。 */
internal class BusinessTrayTable(
    chair: CarriageModel,
    private val palette: CarriagePalette,
    private val progress: Float,
    private val leftward: Boolean = false,
    private val body: SpiritBody? = null,
    private val packed: Float = 0f,
    private val laptop: Boolean = false,
) {
    private val seat = if (leftward) chair.reversedDepth() else chair
    private val ratio = seat.depthRatio

    private fun phase(start: Float, end: Float): Float {
        val t = ((progress - start) / (end - start)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private val reach = phase(0f, 0.14f)
    val lid = phase(0.04f, 0.15f) - phase(0.48f, 0.59f)
    private val swing = phase(0.15f, 0.49f)
    private val turn = -PI.toFloat() * (1f - swing)
    private val lower = phase(0.49f, 0.65f)
    private val unfold = phase(0.65f, TRAY_UNFOLDED)
    val atArmrest = (leftward || reach >= 1f) && lower < 0.5f
    val ready = progress >= TRAY_UNFOLDED
    val open = phase(TRAY_UNFOLDED, 0.94f)

    fun draw() {
        if (swing > 0f) {
            val arm = seat.turned(TraySlot.PIN_X, TraySlot.PIN_Y, turn)
            if (swing < 1f) seat.aboveRim(TraySlot.TOP, TraySlot.CENTER) { drawPanels(arm) }
            else drawPanels(arm)
        }
        if (body != null) drawArm(body)
    }

    private fun drawPanels(arm: CarriageModel) {
        val p = palette
        val wood = lerp(p.wainscot, p.brass, 0.46f)
        val rim = lerp(p.seatBase, p.brass, 0.37f)
        val top = lerp(p.seatShell, p.brass, 0.24f)
        val x = TraySlot.PIN_X
        val z = TraySlot.CENTER
        val seam = z - TRAY_HALF
        val bottom = TRAY_TOP + THICKNESS
        val half = arm.hinged(TRAY_TOP, z, -0.5f * PI.toFloat() * (1f - lower))
        val flap = half.hinged(TRAY_TOP, seam, -PI.toFloat() * (1f - unfold))

        half.block(x, TRAY_TOP, OUTER_EDGE, bottom, seam, z, wood, 0.6f, top, rim, finish = CabinFinish.ENAMEL)
        flap.block(x, TRAY_TOP, OUTER_EDGE, bottom, seam - TRAY_HALF, seam, wood, 0.6f, top, rim,
            finish = CabinFinish.ENAMEL)
        // 横销、转臂和纵轴使用同一个局部坐标系。翻平时外沿不再移动。
        arm.block(x - 1.3f, TRAY_TOP - 0.7f, x + 1.3f, TraySlot.PIN_Y + 0.8f,
            z - 1.5f, z + 1.5f, p.seatBase, 0.65f, p.brass)
        arm.block(x - 0.9f, TRAY_TOP - 0.75f, x + 13f, TRAY_TOP + 1.2f,
            z - 0.7f, z + 0.7f, p.seatBase, 0.6f, p.brass)
        arm.block(x - 1f, TRAY_TOP - 0.85f, x + 2.2f, TRAY_TOP + 1.35f,
            z - 1f, z + 1f, p.brass, 0.75f)
        if (unfold < 0.5f) flap.top(bottom) {
            panel(rim, x + 1.5f, seam - 2.8f, OUTER_EDGE - x - 3f, 0.7f, 0.35f)
            drawCircle(p.brass, 0.6f, Offset(x + 2f, seam - 2.45f))
            drawCircle(p.brass, 0.6f, Offset(OUTER_EDGE - 2f, seam - 2.45f))
        }
        if (unfold > 0.55f) flap.top(TRAY_TOP) {
            panel(wood, x + 1f, seam - 0.22f, OUTER_EDGE - x - 2f, 0.22f)
            drawCircle(wood, 2.1f, Offset(OUTER_EDGE - 3.5f, seam - 10f))
            drawCircle(rim, 1.55f, Offset(OUTER_EDGE - 3.5f, seam - 10f))
        }
    }

    private fun drawArm(body: SpiritBody) {
        // 手抓着纵轴旁的板沿，沿同一圆弧拉起。掀起第二片到折缝上方再松手。
        val handle = 12f
        val offset = TRAY_TOP - TraySlot.PIN_Y
        val gripX = TraySlot.PIN_X + handle * cos(turn) - offset * sin(turn)
        val gripY = TraySlot.PIN_Y + handle * sin(turn) + offset * cos(turn)
        val release = phase(0.72f, TRAY_UNFOLDED)
        val fold = PI.toFloat() * unfold
        val lift = TRAY_HALF * ratio * sin(fold) * (1f - release)
        val pickup = sin(PI.toFloat() * packed)
        // 手扶着屏幕上沿开合，完全展开后才回到键盘。屏幕长度换算为座椅单位。
        val screen = if (laptop && ready) 8.3f * 1.92f * (1f - phase(0.94f, 1f)) else 0f
        val stretch = screen * (1f + sin(laptopLidAngle(open)))
        val raise = lift + screen * cos(laptopLidAngle(open))
        val handX = 3f + (gripX - 3f) * reach - 12f * release - 7f * pickup + stretch
        val handY = -28f + (gripY + 26.5f) * reach - 1.8f * release - 2f * pickup - raise
        val handZ = 10f + (TraySlot.CENTER - 10f) * (reach - release) -
            TRAY_HALF * (1f - cos(fold)) * (1f - release)
        val elbowX = -6f + 8f * swing + 0.4f * stretch
        val elbowY = -28f - 6f * reach + 7f * sin(turn) - 5f * swing - 0.45f * raise
        val elbowZ = 10f + 2.5f * reach
        val dx = handX - elbowX
        val dy = handY - elbowY
        val dz = handZ - elbowZ
        val length = hypot(dx, dy)
        val paint = body.bodyRamp
        seat.block(-9f, minOf(-39f, elbowY - 2f), elbowX + 3f, maxOf(-33f, elbowY + 2f),
            7f, elbowZ + 1f, paint[1], 2f, paint[2], body.extrude)
        seat.shifted(elbowX, elbowY, elbowZ).turned(0f, 0f, atan2(dy, dx), -atan2(dz, length)).block(
            -1f, -2.1f, hypot(length, dz), 2.1f, -1.6f, 1.6f, paint[2], 1.3f, paint[3],
        )
        seat.block(handX - 2.6f, handY - 2.3f, handX + 2.6f, handY + 2.3f,
            handZ - 1.8f, handZ + 1.8f, paint[3], 1.3f)
    }

    fun workspace(figure: CarriageModel): CarriageModel {
        // 先提离桌面，移到靠身一侧，再降到腿边，避免合上的电脑从桌板中间穿过。
        val pull = (packed / 0.72f).coerceAtMost(1f)
        val lower = ((packed - 0.72f) / 0.28f).coerceAtLeast(0f)
        return figure.shifted(
            3.5f - 11f * pull, 21f - 27.3f - 1.6f * sin(PI.toFloat() * pull) + 8f * lower,
            (if (leftward) -6f else 6f) * pull,
        )
    }
}
