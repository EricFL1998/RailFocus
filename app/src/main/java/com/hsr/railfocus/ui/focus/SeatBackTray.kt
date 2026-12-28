package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.util.lerp
import com.hsr.railfocus.ui.components.SpiritBody
import kotlin.math.cos
import kotlin.math.sin

/** 以乘客坐姿为原点。转轴固定在前排靠背上，放平时近边始终停在膝盖上方。 */
internal class SeatBackTray(pitch: Float, firstClass: Boolean, progress: Float) {
    val pin = pitch - 27.5f
    // 两种席别的面板相同。一等座的排距多出一段，面板放平后才沿底托拉近。
    private val travel = if (firstClass) FIRST_CLASS_EXTRA_PITCH else 0f
    private val length = pin - 9f - travel
    private val halfWidth = if (firstClass) 15.5f else 14f
    private val reach = trayPhase(progress, 0f, 0.26f)
    private val release = trayPhase(progress, 0.69f, TRAY_UNFOLDED)
    private val swing = trayPhase(progress, 0.28f, if (firstClass) 0.53f else 0.69f)
    val lean = (if (firstClass) 0.24f else 0.15f) * reach * (1f - trayPhase(swing, 0f, 0.44f))
    private val angle = 1.39f * (1f - swing)
    val extension = travel * trayPhase(progress, 0.54f, 0.69f)
    val edgeX = pin - length * cos(angle) - extension
    val edgeY = TraySlot.PIN_Y - length * sin(angle)

    // 先碰到抓边再翻板。右手和抓边共用同一条圆弧，收板时原路返回。
    private val gripDistance = 20f
    val gripX = pin - gripDistance * cos(angle) - 2.6f * sin(angle) - extension
    val gripY = TraySlot.PIN_Y - gripDistance * sin(angle) - 2.6f * cos(angle)
    val handX = lerp(lerp(3f, gripX, reach), 10f, release)
    val handY = lerp(lerp(-28f, gripY, reach), -37.3f, release)

    fun draw(chair: CarriageModel, p: CarriagePalette) = with(chair) {
        val y = TraySlot.PIN_Y
        val top = TraySlot.TOP
        val finish = lerp(p.seatShell, p.headrest, 0.32f)
        val edge = lerp(p.armrest, p.headrest, 0.36f)
        val trim = if (p.coach == HsrCoachClass.FIRST) p.brass else p.wainscot
        for (side in -1..1 step 2) {
            val z = side * (halfWidth - 1.5f)
            block(pin - 1.4f, y - 2.4f, pin + 5f, y + 4.2f, z - 1.3f, z + 1.3f,
                p.armrest, 0.85f, edge)
            block(pin - 3f, -54f, pin + 2.4f, -51.6f, z - 1.15f, z + 1.15f,
                p.armrest, 0.48f, edge)
        }
        block(pin - 1.5f, top, pin + 1.5f, y + 2.2f, -halfWidth - 0.3f, halfWidth + 0.3f,
            p.armrest, 1f, edge)
        for (side in -1..1 step 2) {
            val z = side * (halfWidth + 0.4f)
            block(pin - 0.82f, y - 0.5f, pin + 0.82f, y + 1.14f, z - 0.28f, z + 0.28f, trim, 0.24f)
        }

        // 底托始终与横轴相接，伸出的部分在桌面下方，收拢时完全藏在板内。
        if (extension > 0f) {
            block(pin - extension - 0.8f, top + 0.25f, pin + 0.6f, top + 2.1f,
                -halfWidth + 0.7f, halfWidth - 0.7f, p.armrest, 0.48f, edge, p.seatBase)
        }
        val board = if (extension > 0f) shifted(-extension, 0f) else turned(pin, y, angle)
        board.block(
            pin - length, top, pin, top + 2.4f, -halfWidth, halfWidth,
            edge, 0.75f, finish, p.armrest, finish = CabinFinish.ENAMEL,
        )
        val grip = pin - gripDistance
        board.block(grip - 1.4f, top - 0.45f, grip + 1.4f, top + 2.7f,
            halfWidth - 4f, halfWidth + 0.4f, trim, 0.6f, trim)
        if (angle < 0.1f) board.top(top) {
            val centre = Offset(pin - 4f, -halfWidth + 3.8f)
            drawCircle(edge, 2.2f, centre)
            drawCircle(p.seatShell, 1.65f, centre)
        }
    }

    fun drawArm(seat: CarriageModel, body: SpiritBody) {
        val shoulderX = -5f + lean * 29f
        val elbowX = lerp(lerp(-6f, (shoulderX + handX) * 0.5f - 2f, reach), 3f, release)
        val elbowY = lerp(lerp(-28f, (-37f + handY) * 0.5f + 6f, reach), -39f, release)
        val handZ = lerp(10f, halfWidth - 1f, reach - release)
        seat.drawTrayArm(body, elbowX, elbowY, 10f + 1.5f * reach, handX, handY, handZ, shoulderX)
    }
}
