package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.ui.components.SpiritBody
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val PassengerItem.halfWidth: Float
    get() = when (this) {
        PassengerItem.CUP -> 2.75f
        PassengerItem.BENTO -> 5f
        PassengerItem.LAPTOP -> 4.8f
        else -> 5.4f
    }

private val PassengerItem.staysLevel get() = this == PassengerItem.CUP || this == PassengerItem.BENTO

/** 乘客局部坐标。左手先把物品取到左侧，再贴近身体。右手始终留在桌板一侧。 */
internal data class TablePickup(
    val item: PassengerItem,
    val x: Float,
    val y: Float,
    private val across: Float,
    val turn: Float,
    val grip: Float,
    val leftNear: Boolean,
) {
    val side = if (leftNear) 1f else -1f
    val halfWidth = item.halfWidth

    // 局部 +x 始终朝前。从离桌到走入过道，指尖都扣住同一条前沿，只有肘部向后收。
    val palmX = x + halfWidth - 1f
    // 端杯子和饭盒时抬肘平托，夹电脑和纸本时肘部留在封面下角。
    val elbowX = 17.5f - (if (item.staysLevel) 12.6f else 11f) * grip
    val elbowY = 21.3f + (if (item.staysLevel) 0.8f else 1.8f) * grip
    val z: Float
    val palmY: Float
    val palmZ: Float

    init {
        if (item.staysLevel) {
            val depth = if (item == PassengerItem.CUP) 2.6f else 4.4f
            z = side * across * (5.8f + depth)
            palmY = y + 0.3f
            palmZ = z + side * (depth + 0.65f)
        } else {
            // 先从左前角抓住上表面，随物品一起转到外侧，手掌始终贴住封面。
            val angle = turn * PI.toFloat() * 0.5f
            val edge = 3.6f - 3.3f * grip
            val c = cos(angle)
            val s = sin(angle)
            z = side * across * (8.25f + 3.35f * c)
            palmY = y - 1.85f * c + edge * s
            palmZ = z + side * (1.85f * s + edge * c)
        }
    }
}

internal fun PassengerItem.pickupPose(lift: Float, lower: Float, leftNear: Boolean): TablePickup {
    val startX = WORKSPACE_X + if (this == PassengerItem.LAPTOP) LAPTOP_X else PAD_X
    val startY = WORKSPACE_Y + when (this) {
        PassengerItem.LAPTOP -> LAPTOP_Y
        PassengerItem.CUP -> CUP_Y
        PassengerItem.BENTO -> BENTO_Y
        else -> PAD_Y
    }
    // 先绕过躯干左侧，越过桌沿后再把电脑或纸本转竖、贴近身体。
    val pull = ((lift - 0.26f) / 0.5f).coerceIn(0f, 1f)
    // 后沿靠近左肘，窄杯子再往前托一点，避免手腕缩到肩后。
    val tuckedX = if (this == PassengerItem.CUP) 12f else 4.8f + halfWidth
    return TablePickup(
        item = this,
        x = startX + (tuckedX - startX) * pull,
        y = startY + (20f - startY) * pull - 2.6f * sin(PI.toFloat() * lift) + 13f * lower,
        across = (lift / 0.31f).coerceAtMost(1f),
        turn = if (staysLevel) 0f else ((lift - 0.61f) / 0.27f).coerceIn(0f, 1f),
        grip = pull,
        leftNear = leftNear,
    )
}

internal fun CarriageModel.pickUpFromTable(
    item: PassengerItem,
    packed: Float,
    lower: Float,
    tray: BusinessTrayTable?,
    body: SpiritBody,
    time: Long,
    leftNear: Boolean,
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
    val pose = item.pickupPose(lift, lower, leftNear)
    if (tray != null && lift < 0.53f) {
        tray.onTable { drawLeftHandItem(body, pose) }
    } else {
        drawLeftHandItem(body, pose)
    }
}

/** 左臂与物品共用同一个朝向。看向右扶手时，左前臂在物品后面。 */
internal fun CarriageModel.drawLeftHandItem(body: SpiritBody, pose: TablePickup) {
    val side = pose.side
    val palmX = pose.palmX
    val palmY = pose.palmY
    val palmZ = pose.palmZ
    val paint = body.bodyRamp
    // 上臂留在物品内侧，只有前臂从下方绕到封面上。
    val elbowZ = palmZ + (side * 6.1f - palmZ) * (1f - pose.grip)
    sleeve(11.3f, 20.9f, side * 5.6f, pose.elbowX, pose.elbowY, elbowZ, 1.28f, paint[1], paint[2])
    fun drawForearm() {
        sleeve(pose.elbowX, pose.elbowY, elbowZ, palmX, palmY, palmZ, 1.15f, paint[2], paint[3])
        block(palmX - 1.4f, palmY - 1.18f, palmX + 1.4f, palmY + 1.18f, palmZ - 0.85f, palmZ + 0.85f,
            paint[3], 0.7f, body.headRamp[4], body.extrude)
    }
    if (!pose.leftNear) drawForearm()
    shifted(pose.x, pose.y, pose.z).drawPackedItem(pose.item, side * pose.turn)
    if (pose.leftNear) drawForearm()
}
