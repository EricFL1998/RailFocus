package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.domain.model.PassengerPeer
import com.hsr.railfocus.domain.model.PassengerSeatClass
import com.hsr.railfocus.ui.components.SpiritAppearance
import com.hsr.railfocus.ui.components.SpiritBody
import com.hsr.railfocus.ui.components.SpiritHeadwear
import com.hsr.railfocus.ui.components.SpiritPose
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

internal const val PASSENGER_UNIT = 1.92f
internal const val SEATED_HEIGHT = 40.5f

/** 与头像共用机身、像素表情及头饰。侧坐时弯膝，行走时两腿和手臂反向摆动。 */
internal fun DrawScope.drawPassenger(
    camera: CarriageCamera,
    peer: PassengerPeer,
    position: CarriagePosition,
    clockMs: Long,
    reduceMotion: Boolean,
    headClockMs: Long = clockMs,
    isNight: Boolean = false,
    recline: Float = 0f,
    tray: SeatTrayTable? = null,
    packed: Float = 0f,
    carriedActivity: PassengerActivity? = null,
    lower: Float = 0f,
    rightArmFar: Boolean = false,
) {
    if (!camera.visible(position.x, position.z)) return
    val appearance = SpiritAppearance.fromSeed(peer.avatarSeed)
    val seed = peer.sessionId.hashCode() and 0x7FFFFFFF
    val seated = position.pose == SpiritPose.SEATED
    val activity = carriedActivity ?: peer.activity
    val item = carriedActivity?.item
    val needsTable = activity.item.onTable && (tray != null || carriedActivity != null)
    val step = if (position.pose == SpiritPose.WALKING) sin(position.walkPhase * 2f * PI.toFloat()) else 0f
    val blink = !reduceMotion && (clockMs + (seed and 15) * 310L) % (3600L + (seed and 7) * 410L) < 130L
    val breath = if (reduceMotion) 0f else 0.32f * sin((clockMs % 2400L) * PI.toFloat() / 1200f + seed % 16)
    // 复用车厢时钟，每位乘客错开动作节奏，减弱动效时固定为第一帧。
    val activityMs = if (reduceMotion || !seated) 0L else clockMs + (seed % 97) * 379L
    val unit = PASSENGER_UNIT * position.scale * camera.figureScale
    val center = position.x - if (seated) 2f * position.scale else 0f
    val x = center + (if (position.leftward) 13f else -13f) * unit
    val y = (if (seated) -SEATED_HEIGHT else -35.6f) * unit
    val figure = model(camera, x, y, position.z, unit, position.leftward)
    val upright = model(camera, x, y + (breath - abs(step) * 0.8f) * unit, position.z, unit, position.leftward)
    val lean = if (seated) recline else 0f
    val torso = when {
        lean > 0f -> upright.turned(10f, 25.5f, BUSINESS_RECLINE * lean)
        tray != null && tray.forwardLean > 0f -> upright.turned(12.5f, 28f, tray.forwardLean)
        else -> upright
    }
    val body = appearance.body
    val dark = body.extrude
    val paint = body.bodyRamp
    val listening = seated && packed < 1f && activity == PassengerActivity.MUSIC
    val asleep = seated && activity == PassengerActivity.NAP && packed < 0.45f && tray == null
    val beat = if (listening) sin(activityMs.phase(780) * 2f * PI.toFloat()) else 0f
    if (!seated) {
        figure.top(35.6f) { contactShadow(13f, 0f, 11.5f, 7.4f, 0.72f) }
    } else {
        figure.top(29.5f) { contactShadow(12.5f, 0f, 8.2f, 8.6f, 0.66f) }
    }
    for (i in 0..1) {
        val side = 2f * i - 1f
        val z = side * 3.2f
        val knee = if (seated) 22f - i * 2.6f + lean * 1.2f else 11.5f + side * (1.7f + 2.9f * step)
        val raise = lean * 2.1f
        val lift = if (seated) 0f else (step * side).coerceAtMost(0f) * 1.8f
        val toe = if (seated) 32f + i - i * beat.coerceAtLeast(0f) * 1.25f else 32.5f + lift
        // 大腿连着坐垫，只有小腿和鞋沿膝关节跟随脚托抬起。
        if (seated) figure.block(12f, 26.8f - raise, knee + 3f, 30f - raise, z - 1.8f, z + 1.8f,
            dark, 0.8f, paint[2])
        val shin = if (lean == 0f) figure else figure.turned(knee + 1.5f, 28.5f - raise, -1.44f * lean)
        with(shin) {
            block(knee, 27.6f + lift - raise, knee + 3f, toe + 1f, z - 1.7f, z + 1.7f, paint[1], 0.6f, paint[2], dark)
            block(knee, toe, knee + 5.2f, toe + 3f, z - 2f, z + 2f, body.boot, 0.8f, paint[2],
                finish = CabinFinish.ENAMEL)
            front(z + 2f) { panel(body.bootHi, knee + 3f, toe + 1f, 1.6f, 0.85f) }
        }
    }
    tray?.drawAboveLegs()
    val holding = item?.takeIf { seated && packed > 0f }
    val deskItem = holding?.takeIf { it.onTable }
    // 返程时镜头看到乘客左侧，向车门转身时左右再交换一次。左臂、物品一起换层。
    val leftNear = rightArmFar != position.leftward
    val farPickup = !leftNear && deskItem != null && tray?.rightHand != TrayHand.ACTIVITY
    with(torso) {
        val walkingItem = item?.takeIf { !seated && it.onTable }
        fun carryOnAisle(prop: PassengerItem) {
            // 夹在胸前随步伐轻晃，落座时沿用同一握点，杯子和饭盒保持水平。
            shifted(0f, step * 0.45f).drawLeftHandItem(body, prop.pickupPose(1f, 0f, leftNear))
        }
        if (walkingItem != null && !leftNear) carryOnAisle(walkingItem)
        if (!leftNear && deskItem != null) {
            figure.pickUpFromTable(deskItem, packed, lower, tray, body, activityMs, leftNear)
        }
        if (farPickup && tray != null) tray.inFrontOfItems { drawPassengerTorso(body) }
        else drawPassengerTorso(body)
        if (!seated && item != null && !item.onTable) {
            // 随身物品和手臂共用摆动幅度，走到过道后仍握在手中。
            shifted(11f - step * 3.2f, 27.6f, 6.8f)
                .turned(0f, -2f, step * 0.12f)
                .drawPackedItem(item)
        }
        // 手持活动已经带有手臂。只有空手休息、走路或桌板刚收好时才绘制默认手臂。
        val resting = if (seated) {
            activity == PassengerActivity.MUSIC || activity == PassengerActivity.NAP || needsTable && !leftNear
        } else walkingItem == null || !leftNear
        if (tray == null && resting) {
            val handX = if (seated) 14.5f else 9f - step * 3.2f
            block(9f, 21f, 13f, 27f, 5f, 8f, paint[1], 1.2f, paint[2], dark, finish = CabinFinish.ENAMEL)
            block(minOf(9f, handX), 25f, maxOf(12f, handX + 2.5f), 27.6f, 5f, 8f, paint[2], 1f, paint[3],
                finish = CabinFinish.ENAMEL)
            block(handX, 25f, handX + 2.6f, 27.5f, 5f, 8.1f, paint[3], 0.7f)
        }
        // 看向道具时眼睛先动，头部稍后跟上。真正转头张望时抬起视线，避免两套动作叠加。
        val animated = seated && !reduceMotion && !asleep
        val glance = if (animated) passengerHeadYaw(seed, headClockMs) else RESTING_HEAD_YAW
        val focus = (1f - abs(glance - RESTING_HEAD_YAW) / 0.26f).coerceAtLeast(0f)
        val sway = if (animated) passengerHeadSway(seed, headClockMs) * focus else 0f
        val eyeSway = if (animated) passengerHeadSway(seed, headClockMs + 120L) * focus else 0f
        val yaw = glance + sway * 0.18f
        val pitch = if (seated) activity.focusPitch * focus * (1f - packed) else 0f
        val nod = when {
            asleep -> 0.045f * sin(activityMs.phase(3600) * 2f * PI.toFloat())
            listening -> beat * 0.105f
            animated && packed == 0f && activity == PassengerActivity.RESEARCH ->
                0.042f * sin(activityMs.phase(3100) * 2f * PI.toFloat())
            else -> 0f
        }
        // 俯视时收小低头角度，留出风挡上的表情和屏幕反光。
        val tilt = (pitch + nod * focus + sway * 0.075f) * (1f - 0.58f * camera.reveal)
        val gaze = if (seated) Offset(
            x = (0.7f * focus + eyeSway * 0.75f + (glance - RESTING_HEAD_YAW) * 2f).coerceIn(-1.1f, 1.1f),
            y = pitch * 4f,
        ) else Offset.Zero
        val showActivity = seated && packed == 0f && if (needsTable) tray?.ready == true else tray == null
        val light = if (isNight && showActivity) {
            activity.screenLight(activityMs) * (tray?.open ?: 1f) * (1f - packed)
        } else 0f
        if (showActivity && tray != null) {
            // 桌上的物品与座椅对齐，不跟随人物呼吸浮动。
            tray.onTable {
                val surface = figure.shifted(WORKSPACE_X, WORKSPACE_Y)
                if (tray.rightHand == TrayHand.LAPTOP_LID) {
                    surface.drawLaptop(null, activityMs, light, tray.open)
                } else {
                    surface.drawActivity(activity, body, activityMs, light, open = tray.open, raisedGrip = true)
                }
            }
        } else if (showActivity) {
            // 后仰时手腕略向膝部回转，书页和屏幕仍朝向乘客。
            val hands = if (lean == 0f) this else turned(15f, 26f, 0.42f * lean)
            hands.drawActivity(activity, body, activityMs, light, raisedGrip = peer.seatClass == PassengerSeatClass.SPECIAL)
        }
        val behindHead = farPickup || !leftNear && camera.reveal > 0.28f
        // 屏幕在乘客正前方，扭头望向过道时落在风挡上的光随之减弱。
        val reflected = if (light > 0f) light * sin(yaw) else 0f
        val headphones = listening || item == PassengerItem.HEADPHONES
        val head = turned(13f, 19f, tilt, yaw)
        fun paintHead() {
            if (appearance.headwear == SpiritHeadwear.SCARF) drawScarf()
            head.drawHead(appearance, asleep || blink, headphones, reflected, gaze)
        }
        if (behindHead && tray?.ready == true) tray.inFrontOfItems(::paintHead) else paintHead()
        if (walkingItem != null && leftNear) carryOnAisle(walkingItem)
        if (deskItem != null && leftNear) {
            figure.pickUpFromTable(deskItem, packed, lower, tray, body, activityMs, leftNear)
        } else if (holding != null && deskItem == null && holding != PassengerItem.HEADPHONES) {
            tuckAgainstBody(holding, packed, lower, lean, body, activityMs)
        }
    }
}

internal fun CarriageModel.drawPassengerTorso(body: SpiritBody) {
    val paint = body.bodyRamp
    block(7.6f, 18.4f, 18.4f, 29.6f, -5.3f, 5.3f, paint[2], 1.8f, paint[3], body.extrude,
        finish = CabinFinish.ENAMEL)
    front(5.3f) {
        panel(body.stripe, 7.7f, 23.3f, 10.7f, 1.2f)
        panel(body.led, 16.4f, 25.5f, 1.6f, 1.2f)
    }
}

private val visorReflection = Brush.radialGradient(
    0f to Color(0xD9B4F4FF), 0.4f to Color(0x945CD7FF),
    0.75f to Color(0x344F9EFF), 1f to Color.Transparent,
    center = Offset(15.5f, 20f), radius = 11.5f,
)

private val visorGlass = Brush.linearGradient(
    0f to Color(0xFF505F6F), 0.20f to Color(0xFF202B37),
    0.52f to Color(0xFF0E141E), 0.92f to Color(0xFF131824), 1f to Color(0xFF333C43),
    start = Offset(11f, 9f), end = Offset(14f, 18f),
)

/** 头壳随身体转动，LED 表情贴在风挡上，耳机卡在侧边，头饰落在顶面。 */
internal fun CarriageModel.drawHead(
    appearance: SpiritAppearance,
    blink: Boolean,
    listening: Boolean,
    reflected: Float,
    gaze: Offset,
) {
    val body = appearance.body
    val paint = body.headRamp
    val trim = body.extrude
    val ink = Color(0xFF141C28)
    val wear = appearance.headwear
    val headphones = listening || wear == SpiritHeadwear.HEADSET
    val shell = if (headphones) ink else trim
    val stud = if (headphones) body.led else body.stripe
    val edge = if (headphones) 2.1f else 3.2f
    fun drawEar(left: Boolean) {
        val x0 = if (left) edge else 20.6f
        val x1 = if (left) 5.4f else 26f - edge
        if (headphones) {
            val band = if (left) 4.5f else 20f
            block(band, 6f, band + 1.5f, 13f, 0f, 3.6f, ink, 0.5f)
        }
        block(x0, 10.2f, x1, 17.1f, -1.5f, 4.9f, shell, 0.95f, finish = CabinFinish.ENAMEL)
        block(x0 + 0.45f, 11.6f, x1 - 0.45f, 15.8f, 4.7f, 5.4f, stud, 0.3f)
        front(5.4f) { panel(Color.White, x0 + 0.5f, 11.8f, 0.7f, 0.75f) }
    }
    // 头壳挡住远侧耳罩，转头或拖动镜头时都不会盖住眼睛。
    val leftNear = leftFacesViewer(13f)
    drawEar(!leftNear)
    block(5.1f, 6.4f, 20.9f, 20f, -6.5f, 6.5f, paint[2], 2.4f, paint[4],
        lerp(paint[1], paint[2], 0.42f), finish = CabinFinish.ENAMEL)
    top(6.4f) {
        panel(paint[3], 8f, -4.4f, 10f, 8.8f, 1.3f)
        panel(paint[4], 8.7f, -3.7f, 8.6f, 7.4f, 1f)
        for (i in 0..2) panel(paint[2], 9.2f, -2f + i * 1.6f, 3.2f, 0.65f, 0.3f)
    }
    front(6.5f) {
        panel(paint[3], 7f, 6.9f, 12f, 1.8f, 0.7f)
        panel(paint[4], 8f, 7.1f, 6f, 0.65f)
        panel(trim, 7f, 18.8f, 12f, 1.1f, 0.5f)
        panel(paint[3], 8.1f, 18.8f, 1f, 0.8f)
        panel(paint[3], 9.7f, 18.8f, 1f, 0.8f)
        panel(trim, 7.15f, 8.75f, 13.5f, 9.5f, 2f)
        drawRoundRect(visorGlass, Offset(7.65f, 9.25f), Size(12.6f, 8.5f), CornerRadius(1.75f))
        if (reflected > 0f) {
            // 绘在头部局部平面，照亮下沿与玻璃，像素表情仍留在最上层。
            drawRoundRect(
                visorReflection, Offset(6.8f, 8.5f), Size(14f, 11.5f),
                CornerRadius(2f), alpha = reflected,
            )
        }
        panel(Color(0x48FFFFFF), 8.85f, 10f, 3.1f, 0.55f)
        drawVisorFace(body, blink, gaze)
    }
    if (headphones) {
        block(6.4f, 5.5f, 9f, 7f, -6f, 6f, ink, 0.45f)
        block(17f, 5.5f, 19.6f, 7f, -6f, 6f, ink, 0.45f)
    }
    drawEar(leftNear)
    drawHat(wear)
}

internal fun CarriageModel.drawScarf() {
    val red = Color(0xFFD0473C)
    block(6.5f, 19.4f, 19.6f, 22.7f, -5.7f, 6.5f, red, 0.8f)
    block(15.2f, 21.5f, 18.2f, 25.3f, 4.8f, 6.3f, red, 0.45f)
    front(6.5f) {
        for (i in 0..5) panel(Color(0xFF9E3029), 7.5f + i * 2f, 19.6f, 1f, 2.7f)
    }
}

private fun CarriageModel.drawHat(wear: SpiritHeadwear) {
    val gold = Color(0xFFF2C14E)
    val red = Color(0xFFD0473C)
    val black = Color(0xFF161C27)
    when (wear) {
        SpiritHeadwear.RAIL_CAP -> {
            block(5f, 5.4f, 21f, 6.9f, -6.5f, 7.3f, black, 0.6f)
            block(6f, 4.6f, 20f, 5.6f, -5.7f, 5.8f, gold, 0.35f)
            block(6f, 1.9f, 20f, 4.7f, -5.7f, 5.7f, Color(0xFF1D2F4A), 0.8f, Color(0xFF405D86),
                finish = CabinFinish.ENAMEL)
            front(5.8f) {
                panel(gold, 11.2f, 2.65f, 3.6f, 1.3f)
                panel(red, 12.4f, 2.95f, 1.2f, 0.75f)
            }
        }
        SpiritHeadwear.TOP_HAT -> {
            block(6f, 5.3f, 20f, 6.6f, -5.5f, 6f, black, 0.5f)
            block(8f, 4.2f, 18f, 5.5f, -4.1f, 4.3f, red, 0.35f)
            block(8f, 1.5f, 18f, 4.3f, -4f, 4.2f, black, 0.75f, Color(0xFF454C60))
        }
        SpiritHeadwear.CROWN -> {
            block(8f, 3.9f, 18f, 6.6f, -4f, 4f, gold, 0.45f)
            for (i in 0..2) {
                val x = 8f + i * 4f
                block(x, 2.1f, x + 2f, 4.3f, 2f, 4f, gold, 0.3f)
                block(x, 2.1f, x + 2f, 4.3f, -4f, -2f, gold, 0.3f)
            }
            front(4f) {
                panel(red, 10.2f, 4.55f, 1.2f, 1.2f)
                panel(Color(0xFF3B82F6), 14.2f, 4.55f, 1.2f, 1.2f)
            }
        }
        SpiritHeadwear.BOW -> {
            val pink = Color(0xFFEC6F9A)
            block(13f, 3.2f, 16f, 7.5f, 3.8f, 6.4f, pink, 0.65f, finish = CabinFinish.ENAMEL)
            block(17.8f, 3.2f, 20.8f, 7.5f, 3.8f, 6.4f, pink, 0.65f, finish = CabinFinish.ENAMEL)
            block(15.7f, 4.1f, 18.1f, 6.8f, 3.5f, 7f, Color(0xFFB53C66), 0.4f)
        }
        SpiritHeadwear.FLOWER -> {
            val pink = Color(0xFFF7C9DA)
            block(16.5f, 3f, 18.5f, 8.4f, 4.6f, 6.6f, pink, 0.45f)
            block(14.8f, 4.8f, 20.2f, 6.8f, 4.6f, 6.6f, pink, 0.45f)
            block(16.5f, 4.8f, 18.5f, 6.8f, 6.3f, 7.2f, gold, 0.25f)
        }
        SpiritHeadwear.ANTENNA -> {
            block(12.3f, 2f, 13.7f, 6.6f, -0.7f, 0.7f, black, 0.3f)
            block(11.4f, 0.8f, 14.6f, 3.6f, -1.5f, 1.5f, Color(0xFFFF6B5E), 0.6f)
        }
        SpiritHeadwear.HEADSET, SpiritHeadwear.SCARF, SpiritHeadwear.NONE -> Unit
    }
}
