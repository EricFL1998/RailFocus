package com.hsr.railfocus.ui.focus

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as BitmapCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import com.hsr.railfocus.ui.components.SpiritAppearance
import com.hsr.railfocus.ui.components.SpiritBody
import com.hsr.railfocus.ui.components.SpiritHeadwear
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.sin

private val portraitCamera = CarriageCamera(0f, Offset.Zero)
private val portraitOrigin = portraitCamera.point(0f, 0f, 0f)

/** 用车厢乘客的模型拍正面照。仅全身预览呼吸、眨眼，列表里的头像保持静止。 */
@Composable
internal fun PassengerAvatar(appearance: SpiritAppearance, size: Dp, fullBody: Boolean = false) {
    if (!fullBody) {
        // 静态头像只按当前装扮和像素尺寸绘制一次，抽屉缩放时无需逐面重绘模型。
        Spacer(
            Modifier.size(size).drawWithCache {
                if (this.size.isEmpty()) return@drawWithCache onDrawBehind {}
                val portrait = ImageBitmap(this.size.width.toInt(), this.size.height.toInt())
                CanvasDrawScope().draw(this, layoutDirection, BitmapCanvas(portrait), this.size) {
                    drawPortrait(appearance, fullBody = false, phase = 0f)
                }
                onDrawBehind { drawImage(portrait) }
            },
        )
        return
    }

    val idle = if (!LocalReduceMotion.current) {
        rememberInfiniteTransition(label = "avatar").animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(4_200, easing = LinearEasing)),
            label = "idle",
        )
    } else null
    // 同行引导页并排站三人，按模型比例留位，避免最右一位被挤小。
    Canvas(Modifier.size(size * (26f / 38f), size)) {
        val phase = if (idle == null) 0f else (idle.value + appearance.body.id * 0.08f) % 1f
        drawPortrait(appearance, fullBody = true, phase = phase)
    }
}

private fun DrawScope.drawPortrait(appearance: SpiritAppearance, fullBody: Boolean, phase: Float) {
    val breath = 0.32f * sin(phase * 4f * PI.toFloat())
    val blink = phase in 0.67f..0.70f
    val scarf = appearance.headwear == SpiritHeadwear.SCARF
    val centerY = if (fullBody) 18.5f else when (appearance.headwear) {
        SpiritHeadwear.NONE, SpiritHeadwear.HEADSET -> 13f
        SpiritHeadwear.SCARF -> 15.1f
        SpiritHeadwear.BOW, SpiritHeadwear.FLOWER -> 11.8f
        else -> 10.7f
    }
    val unit = if (fullBody) {
        minOf(this.size.width / 26f, this.size.height / 38f)
    } else {
        this.size.minDimension / 23f
    }
    if (fullBody) {
        drawOval(
            Color(0x240D2034), Offset(center.x - 8f * unit, center.y + 16f * unit),
            Size(16f * unit, 2.2f * unit),
        )
    }
    translate(center.x - portraitOrigin.x, center.y - portraitOrigin.y) {
        val figure = model(portraitCamera, -13f * unit, -centerY * unit, 0f, unit)
            .turned(13f, centerY, 0f, 0.24f)
        val torso = figure.shifted(0f, breath)
        if (fullBody) {
            figure.drawStandingLegs(appearance.body)
            torso.drawPassengerTorso(appearance.body)
            torso.drawStandingArms(appearance.body)
        }
        if (scarf) torso.drawScarf()
        torso.drawHead(appearance, blink, listening = false, reflected = 0f, gaze = Offset.Zero)
    }
}

// 头像里小人面向镜头，双臂、短靴沿正面的左右两侧排开。
private fun CarriageModel.drawStandingLegs(body: SpiritBody) {
    for (side in 1 downTo -1 step 2) {
        val x = 13f + side * 3f
        block(x - 1.7f, 28f, x + 1.7f, 33.5f, -2f, 2f, body.bodyRamp[1], 0.7f)
        block(x - 2.4f, 32.4f, x + 2.4f, 35.6f, -2.2f, 3.7f, body.boot, 0.9f,
            body.bodyRamp[2], body.extrude, finish = CabinFinish.ENAMEL)
        front(3.7f) { panel(body.bootHi, x - 1.4f, 33.2f, 2.1f, 0.65f, 0.3f) }
    }
}

private fun CarriageModel.drawStandingArms(body: SpiritBody) {
    for (side in 1 downTo -1 step 2) {
        val x = 13f + side * 5.9f
        with(turned(x, 21f, -side * 0.14f)) {
            block(x - 1.8f, 20.8f, x + 1.8f, 27f, -2f, 2.4f, body.bodyRamp[2], 1.2f,
                body.bodyRamp[3], body.extrude, finish = CabinFinish.ENAMEL)
            block(x - 1.6f, 26.4f, x + 1.6f, 29.1f, -1.7f, 2.5f, body.bodyRamp[3], 0.9f)
        }
    }
}
