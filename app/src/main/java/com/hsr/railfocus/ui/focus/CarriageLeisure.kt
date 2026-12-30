package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import com.hsr.railfocus.ui.components.SpiritBody
import kotlin.math.PI
import kotlin.math.sin

private const val PI_F = PI.toFloat()
private val jade = Color(0xFF298E81)
private val orange = Color(0xFFE57C41)
private val ivory = Color(0xFFFFF0CC)
private val plum = Color(0xFF804D9D)
private val rim = Color(0xFF523F56)

internal fun CarriageModel.drawSketch(body: SpiritBody?, time: Long, stow: Float = 0f) {
    pad(plum)
    val stroke = time.phase(3_800) * 2f * PI_F
    val x = 21.6f + 3.1f * sin(stroke)
    val z = 1.1f + 2.1f * sin(stroke * 2f)
    top(24.9f) {
        panel(Color(0xFFFFFAE8), 17.5f, -4.4f, 8.6f, 8.8f)
        drawCircle(orange, 1.15f, Offset(23.8f, -1.4f))
        for (i in 0..1) {
            val base = 18.4f + 2.8f * i
            val color = if (i == 0) jade else plum
            drawLine(color, Offset(base, 2.7f), Offset(base + 1.7f, -0.9f), 0.8f, StrokeCap.Round)
            drawLine(color, Offset(base + 1.7f, -0.9f), Offset(base + 3.5f, 2.7f), 0.8f, StrokeCap.Round)
        }
    }
    val tipX = x + (17.8f - x) * stow
    val tipZ = z + (-3.4f - z) * stow
    val tipY = 24.9f - 0.65f * stow
    val brush = shifted(tipX, tipY, tipZ).turned(0f, 0f, (0.23f + 0.29f * sin(stroke)) * (1f - stow) + 1.57f * stow)
    brush.block(-0.6f, -7.8f, 0.6f, -1.3f, -0.6f, 0.6f, plum, 0.35f)
    brush.block(-0.65f, -2f, 0.65f, -1f, -0.65f, 0.65f, ivory, 0.3f)
    brush.block(-0.48f, -1.2f, 0.48f, 0f, -0.45f, 0.45f, jade, 0.35f)
    if (body != null) hand(body, tipX + 0.7f + stow, tipY - 2.4f * (1f - stow))
}

internal const val CUP_Y = 24.55f

/** 保温杯不离手，抿一口后落回杯底，离座前按下杯盖。 */
internal fun CarriageModel.drawDrink(body: SpiritBody, time: Long, onTray: Boolean, stow: Float = 0f) {
    val sip = sin(PI_F * (time.phase(5_200) / 0.77f).coerceAtMost(1f)).let { it * it } * (1f - stow)
    val x = PAD_X - (if (onTray) 1.6f else 0.5f) * sip
    val y = CUP_Y - (if (onTray) 2f else 6f) * sip
    val cup = shifted(x, y).turned(0f, 0f, -0.34f * sip)
    cup.drawCup(stow)
    hand(body, x - 1.9f, y + 0.6f)
}

internal fun CarriageModel.drawCup(closed: Float) {
    block(-2.75f, -2.55f, 2.75f, 2.75f, -2.6f, 2.6f, jade, 1.1f, ivory)
    block(-2.95f, -3.1f, 2.95f, -2.35f, -2.8f, 2.8f, ivory, 0.42f)
    val lid = turned(1.9f, -3.1f, 1.1f * (1f - closed))
    lid.block(-0.8f, -3.75f, 2.1f, -3.05f, -1.4f, 1.4f, rim, 0.32f)
    front(2.6f) {
        panel(ivory, -2.4f, -0.65f, 4.8f, 1.5f, 0.35f)
        drawCircle(orange, 0.85f, Offset(0f, 0.1f))
    }
}

internal const val BENTO_Y = 25.6f

/** 饭盒底面保持在桌面上。收筷后再盖盒，整个饭盒水平带走。 */
internal fun CarriageModel.drawLunch(body: SpiritBody, time: Long, onTray: Boolean, stow: Float = 0f) {
    val fold = ((stow - 0.45f) / 0.55f).coerceIn(0f, 1f)
    shifted(PAD_X, BENTO_Y).drawBento(fold)
    val bite = sin(PI_F * time.phase(3_100)).let { it * it } * (1f - stow)
    val x = PAD_X - (if (onTray) 3f else 1.5f) * bite
    val y = 23.4f - (if (onTray) 3.1f else 7f) * bite
    if (stow < 0.65f) {
        val sticks = shifted(x, y, 2f).turned(0f, 0f, -0.55f + 0.86f * bite + 0.52f * stow)
        for (i in 0..1) {
            sticks.turned(0f, 0f, 0.13f * i).block(-0.3f, -0.2f, 6.2f, 0.26f, 0f, 0.55f, rim, 0.2f)
        }
        if (time.phase(3_100) < 0.5f && stow == 0f) {
            block(x - 1.1f, y - 0.7f, x + 0.9f, y + 0.85f, 1f, 3f, orange, 0.55f)
        }
    }
    hand(body, x + 3.15f, y - 1.35f + 2.4f * bite)
}

internal fun CarriageModel.drawBento(closed: Float) {
    block(-5f, -0.65f, 5f, 1.7f, -4.4f, 4.4f, Color(0xFFC95045), 0.75f, ivory)
    if (closed < 1f) {
        block(-4.55f, -1.72f, -0.6f, -0.58f, -4f, 4f, ivory, 0.54f)
        block(-0.15f, -1.62f, 4.55f, -0.52f, -3.8f, 0.2f, orange, 0.5f)
        block(-0.15f, -1.9f, 2.15f, -0.55f, 0.7f, 3.9f, jade, 0.6f)
        block(2.5f, -1.7f, 4.55f, -0.55f, 0.7f, 3.9f, orange, 0.65f)
    }
    if (closed > 0f) {
        val lid = hinged(-0.85f, -4.35f, 1.35f * (1f - closed))
        lid.block(-5.12f, -1.9f, 5.12f, -0.53f, -4.5f, 4.5f, orange, 0.5f, ivory)
        lid.top(-1.9f) { panel(orange, -1.15f, -4.4f, 2.3f, 8.8f) }
    }
    front(4.4f) { panel(ivory, -1.15f, -0.65f, 2.3f, 2.35f, 0.2f) }
}

internal fun CarriageModel.drawPhone(body: SpiritBody, time: Long, light: Float) {
    shifted(20.9f, 20.9f).phone(time, light, 0f)
    hand(body, 19.7f, 23.2f - 2.1f * sin(time.phase(2_100) * PI_F))
}

internal fun CarriageModel.phone(time: Long, light: Float, turn: Float) {
    val awake = (1f - 2.5f * turn).coerceAtLeast(0f)
    val scroll = time.phase(2_100)
    val phone = turned(0f, 2f, 0.35f * (1f - turn), 0.95f + 0.62f * turn)
    phone.block(-0.8f, -4.65f, 0.8f, 4.65f, -2.7f, 2.7f, plum, 0.55f, ivory)
    phone.inside(-0.81f) {
        panel(lerp(Color(0xFF192137), Color(0xFFC6EFF9), awake), -2.32f, -4.18f, 4.64f, 8.36f, 0.52f)
        for (i in 0..2) {
            val y = -3.2f + 2.15f * i - 1.5f * scroll
            val color = if (i % 2 == 0) jade else plum
            if (y > -3.7f) panel(color.copy(alpha = awake), -1.85f + i % 2, y, 2.7f, 1.2f, 0.4f)
        }
        panel(ivory, -0.72f, 3.2f, 1.44f, 0.33f, 0.18f)
        drawCircle(Color(0x4465DEFF), 3.2f, Offset.Zero, alpha = light * awake)
    }
}

internal fun DrawScope.drawSleep(time: Long) {
    for (i in 0..1) {
        val t = (time.phase(3_100) + i * 0.5f) % 1f
        val color = Color(0xFF859BCE).copy(alpha = sin(t * PI_F).coerceIn(0f, 1f))
        translate(23.2f + 3.6f * t, 11f - 7.7f * t) {
            drawLine(color, Offset.Zero, Offset(2f, 0f), 0.68f, StrokeCap.Round)
            drawLine(color, Offset(2f, 0f), Offset(0f, 2f), 0.68f, StrokeCap.Round)
            drawLine(color, Offset(0f, 2f), Offset(2f, 2f), 0.68f, StrokeCap.Round)
        }
    }
}
