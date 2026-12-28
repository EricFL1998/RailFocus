package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.ui.components.SpiritBody
import kotlin.math.PI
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
        x = startX + (7.4f - startX) * pull,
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
    val prepare = if (item == PassengerItem.LAPTOP) 0f else TOOLS_STOWED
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

/** 本子夹在左臂与躯干之间。看向右扶手时整条左臂都在封面后，不能再补一只贴在书上的手。 */
internal fun CarriageModel.drawLeftHandItem(
    item: PassengerItem,
    body: SpiritBody,
    pose: TablePickup,
    leftNear: Boolean,
) {
    val side = if (leftNear) 1f else -1f
    val edge = when (item) {
        PassengerItem.CUP -> 2.75f
        PassengerItem.BENTO -> 5f
        PassengerItem.LAPTOP -> 4.8f
        else -> 5.4f
    }
    val depth = when (item) {
        PassengerItem.CUP -> 2.6f
        PassengerItem.BENTO -> 4.4f
        else -> 1.2f + 2.5f * (1f - pose.turn)
    }
    val palmX = pose.x - edge + 1.3f + (edge - 2.1f) * pose.grip
    val palmY = pose.y - 0.45f + 1.15f * pose.grip
    val palmZ = pose.z + side * (depth + 0.65f)
    val paint = body.bodyRamp
    fun drawArm() {
        // 先从身侧伸向物品，转竖时托到封面的下半部。手腕和前臂使用同一个端点。
        val elbowZ = palmZ + (side * 6.1f - palmZ) * (1f - pose.grip)
        sleeve(12f, 21.6f, side * 5.6f, 12.6f, 23.4f, elbowZ, 1.28f, paint[1], paint[2])
        sleeve(12.6f, 23.4f, elbowZ, palmX, palmY, palmZ, 1.15f, paint[2], paint[3])
        block(palmX - 1.4f, palmY - 1.18f, palmX + 1.4f, palmY + 1.18f, palmZ - 0.85f, palmZ + 0.85f,
            paint[3], 0.7f, body.headRamp[4], body.extrude)
    }
    if (!leftNear) drawArm()
    shifted(pose.x, pose.y, pose.z).drawPackedItem(item, pose.turn)
    if (leftNear) drawArm()
}
