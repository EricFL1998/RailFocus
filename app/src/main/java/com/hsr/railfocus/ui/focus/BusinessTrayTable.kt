package com.hsr.railfocus.ui.focus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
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
private const val TRAY_UNFOLDED = 0.82f
private const val THICKNESS = 2.4f

// 右扶手和折叠桌板共用槽口尺寸，+z 始终指向乘客右手。
internal object TraySlot {
    const val CENTER = 16f
    const val TOP = -34f
    const val FLOOR = TOP + 1.2f
    const val START = -17f
    const val END = 11f
    const val GRIP = -3f
}

/** 两片板叠在扶手内。整块拔出后才能沿导轨前推、向内翻平并展开第二片。 */
internal class BusinessTrayTable(
    chair: CarriageModel,
    private val palette: CarriagePalette,
    private val progress: Float,
    leftward: Boolean = false,
    private val body: SpiritBody? = null,
) {
    private val seat = if (leftward) chair.reversedDepth() else chair
    private val ratio = seat.depthRatio

    private fun phase(start: Float, end: Float): Float {
        val t = ((progress - start) / (end - start)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private val reach = phase(0f, 0.11f)
    private val lift = phase(0.11f, 0.36f)
    private val slide = phase(0.36f, 0.51f)
    private val angle = 0.5f * PI.toFloat() * (1f - phase(0.51f, 0.67f))
    private val unfold = phase(0.67f, TRAY_UNFOLDED)
    val stowed = lift == 0f
    // 伸手时前臂仍在软包内侧，握住拉手后才与桌板一起越过槽口。
    val atArmrest = (leftward || !stowed) && progress < 0.58f
    val ready = progress >= TRAY_UNFOLDED
    val open = phase(TRAY_UNFOLDED, 1f)

    private val travel = (6f - TraySlot.START) * slide
    private val stowedY = TraySlot.TOP + TRAY_HALF * ratio
    private val raisedY = TRAY_TOP + THICKNESS / 2
    private val hingeY = stowedY + (raisedY - stowedY) * lift
    private val stowedZ = TraySlot.CENTER - THICKNESS / (2 * ratio)
    private val hingeZ = stowedZ + (TRAY_HALF - stowedZ) * slide

    // 右手握住折缝上的拉手，随升降和翻转一起移动，最后回到桌前。
    private val release = phase(0.63f, TRAY_UNFOLDED)
    private val gripY = hingeY - TRAY_HALF * ratio * sin(angle)
    private val gripZ = hingeZ - TRAY_HALF * cos(angle) + THICKNESS * sin(angle) / (2 * ratio)
    private val handX = 3f + (TraySlot.GRIP + travel - 3f) * reach - 13f * release
    private val handY = -28f + (gripY + 27f) * reach - 3f * release
    private val handZ = 10f + (gripZ - 10f) * reach + 8f * release

    fun draw() {
        if (lift > 0f) drawPanels()
        if (body == null) return
        drawArm(body)
        seat.block(handX - 2.6f, handY - 2.3f, handX + 2.6f, handY + 2.3f,
            handZ - 1.8f, handZ + 1.8f, body.bodyRamp[3], 1.3f)
    }

    /** 滑座一直嵌在右扶手的槽底，翻板移到膝前后仍在扶手这一层绘制。 */
    fun drawMount() {
        if (hingeY >= TraySlot.FLOOR) return
        val p = palette
        val pinX = 2f + 6.5f * slide
        val faceZ = TraySlot.CENTER + 1.9f
        val metal = lerp(p.brass, p.seatBase, 0.45f)
        seat.block(pinX - 3.4f, hingeY - 0.25f, pinX + 3.4f, TraySlot.FLOOR + 0.8f,
            hingeZ - 0.65f, faceZ, metal, 0.6f, p.brass, p.seatBase)
        if (hingeY < TraySlot.TOP) seat.front(faceZ) {
            drawCircle(p.seatBase, 1.25f, Offset(pinX, hingeY + 1.5f))
            drawCircle(p.brass, 0.78f, Offset(pinX, hingeY + 1.5f))
        }
    }

    private fun drawPanels() {
        val p = palette
        val wood = lerp(p.wainscot, p.brass, 0.46f)
        val rim = lerp(p.seatBase, p.brass, 0.37f)
        val top = lerp(p.seatShell, p.brass, 0.24f)
        val left = TraySlot.START + travel
        val right = TraySlot.END + travel
        val y = hingeY - THICKNESS / 2
        val seam = hingeZ - TRAY_HALF
        val half = seat.hinged(hingeY, hingeZ, -angle)
        val flap = half.hinged(y, seam, -PI.toFloat() * (1f - unfold))

        // 只画露出槽口的部分，两片的下缘都要在扶手内被挡住。
        val exposed = minOf(TRAY_HALF, (stowedY - hingeY) / ratio)
        if (exposed <= 0f) return
        if (hingeY < TraySlot.TOP) {
            // 底边的导轨沿滑座前推。翻平时只转动两片桌板，导轨始终搭在扶手上。
            seat.block(left + 0.5f, hingeY - 0.55f, right - 0.5f, TraySlot.TOP + 0.35f,
                hingeZ - 1.2f, hingeZ + 1.2f, rim, 0.4f, p.brass, p.seatBase)
        }
        half.block(left, y, right, y + THICKNESS, seam, seam + exposed, wood, 0.6f, top, rim,
            finish = CabinFinish.ENAMEL)
        flap.block(left, y, right, y + THICKNESS, seam - exposed, seam, wood, 0.6f, top, rim,
            finish = CabinFinish.ENAMEL)
        if (unfold < 0.5f) {
            if (exposed > 3f) flap.top(y + THICKNESS) {
                panel(rim, left + 1.5f, seam - 2.8f, right - left - 3f, 0.7f, 0.35f)
                drawCircle(p.brass, 0.6f, Offset(left + 2f, seam - 2.45f))
                drawCircle(p.brass, 0.6f, Offset(right - 2f, seam - 2.45f))
            }
            val grip = TraySlot.GRIP + travel
            flap.block(grip - 4f, y, grip + 4f, y + THICKNESS, seam - minOf(exposed, 1.3f), seam + 0.5f,
                p.brass, 0.25f, p.brass, p.brass)
        }
        if (unfold > 0.55f) flap.top(y) {
            panel(wood, left + 1f, -0.22f, 26f, 0.22f)
            drawCircle(wood, 2.1f, Offset(right - 3.5f, -10f))
            drawCircle(rim, 1.55f, Offset(right - 3.5f, -10f))
        }
    }

    private fun drawArm(body: SpiritBody) {
        val elbowX = -6f + 6f * slide
        val elbowY = -28f - 6f * reach - 8f * lift * sin(angle)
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
    }

    fun workspace(figure: CarriageModel) = figure.shifted(3.5f, 21f - 27.3f)
}
