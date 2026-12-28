package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.ui.components.SpiritBody
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

/** 乘客局部坐标。左手先把物品取到左侧，再贴近身体。右手始终留在桌板一侧。 */
internal data class TablePickup(
    val x: Float,
    val y: Float,
    val z: Float,
    val turn: Float,
    val grip: Float,
)

internal fun PassengerItem.pickupPose(lift: Float, lower: Float, rightArmFar: Boolean): TablePickup {
    val flat = this != PassengerItem.CUP && this != PassengerItem.BENTO
    val startX = WORKSPACE_X + if (this == PassengerItem.LAPTOP) LAPTOP_X else PAD_X
    val startY = WORKSPACE_Y + when (this) {
        PassengerItem.LAPTOP -> LAPTOP_Y
        PassengerItem.CUP -> CUP_Y
        PassengerItem.BENTO -> BENTO_Y
        else -> PAD_Y
    }
    val across = (lift / 0.55f).coerceAtMost(1f)
    val side = if (flat) 8.25f else 7.5f
    val pull = ((lift - 0.18f) / 0.56f).coerceIn(0f, 1f)
    val turn = if (flat) ((lift - 0.61f) / 0.27f).coerceIn(0f, 1f) else 0f
    // 笔记本的外沿越过桌沿以后才转竖。最后一小段给右手让开、伸向折缝。
    return TablePickup(
        x = startX + (10.3f - startX) * pull,
        y = startY + (20f - startY) * pull - 2.6f * sin(PI.toFloat() * lift) + 13f * lower,
        z = (if (rightArmFar) side else -side) * across,
        turn = turn,
        grip = (lift / 0.45f).coerceAtMost(1f),
    )
}

internal fun CarriageModel.pickUpFromTable(
    item: PassengerItem,
    packed: Float,
    lower: Float,
    tray: BusinessTrayTable?,
    body: SpiritBody,
    time: Long,
    rightArmFar: Boolean,
) {
    val prepare = if (item == PassengerItem.LAPTOP) 0f else 0.36f
    if (packed < prepare && tray != null) {
        val surface = shifted(WORKSPACE_X, WORKSPACE_Y)
        val stow = packed / prepare
        tray.onTable {
            when (item) {
                PassengerItem.CUP -> surface.drawDrink(body, time, onTray = true, stow = stow)
                PassengerItem.BENTO -> surface.drawLunch(body, time, onTray = true, stow = stow)
                else -> surface.drawPaperItem(item, body, time, stow)
            }
        }
        return
    }
    val lift = ((packed - prepare) / (1f - prepare)).coerceIn(0f, 1f)
    val pose = item.pickupPose(lift, lower, rightArmFar)
    if (tray != null && lift < 0.53f) {
        tray.onTable { drawLeftHandItem(item, body, pose, rightArmFar) }
    } else {
        drawLeftHandItem(item, body, pose, rightArmFar)
    }
}

/** 掌心与物品共用局部坐标，右臂抬起、折板和盖扶手时都不会把这只手带走。 */
private fun CarriageModel.drawLeftHandItem(
    item: PassengerItem,
    body: SpiritBody,
    pose: TablePickup,
    rightArmFar: Boolean,
) {
    val side = if (rightArmFar) 1f else -1f
    val edge = when (item) {
        PassengerItem.CUP -> 2.75f
        PassengerItem.BENTO -> 5f
        PassengerItem.LAPTOP -> 4.8f
        else -> 5.4f
    }
    val palmX = -edge + 0.4f
    val palmY = -0.45f + 1.15f * pose.grip
    val palmZ = side * 2f * (1f - pose.grip)
    val dx = pose.x + palmX - 10f
    val dy = pose.y + palmY - 22.8f
    val dz = pose.z + palmZ - side * 5.6f
    val length = hypot(dx, dy)
    val paint = body.bodyRamp
    shifted(10f, 22.8f, side * 5.6f).turned(0f, 0f, atan2(dy, dx), -atan2(dz, length))
        .block(-1f, -1.25f, hypot(length, dz), 1.25f, -1.15f, 1.15f, paint[2], 1f, paint[3])
    with(shifted(pose.x, pose.y, pose.z)) {
        drawPackedItem(item, pose.turn)
        // 手指绕住靠身体这一边，拇指贴着外壳，不随右侧铰链转动。
        val front = when (item) {
            PassengerItem.CUP -> 2.6f
            PassengerItem.BENTO -> 4.4f
            else -> palmZ + 1.2f
        }
        block(palmX - 1.5f, palmY - 1.1f, -edge + 0.1f, palmY + 1.1f, palmZ - 1f, front + 0.4f,
            paint[2], 0.55f)
        block(palmX - 1.4f, palmY - 1.18f, palmX + 1.45f, palmY + 1.18f, front, front + 1.2f,
            paint[3], 0.7f, body.headRamp[4], body.extrude)
    }
}
