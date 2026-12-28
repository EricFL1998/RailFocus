package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.ui.components.SpiritBody
import kotlin.math.PI
import kotlin.math.sin

internal fun Long.phase(periodMs: Int): Float = (this % periodMs) / periodMs.toFloat()

private fun Long.wave(periodMs: Int) = sin(phase(periodMs) * 2f * PI.toFloat())

private val ink = Color(0xFF202C3C)
private val paper = Color(0xFFFFFAE8)
private val cyan = Color(0xFF9FEAF6)

private fun Long.videoBrightness() = 0.78f + 0.2f * wave(1430)

internal fun PassengerActivity.screenLight(time: Long): Float = when (this) {
    PassengerActivity.CODE, PassengerActivity.WORK -> 1f
    PassengerActivity.VIDEO -> time.videoBrightness()
    PassengerActivity.GAME -> 0.62f
    else -> 0f
}

// 以屏幕中心为原点，光晕随开合角度和手腕一起转动。
private val screenBloom = Brush.radialGradient(
    0f to Color(0xA0B7F6FF), 0.5f to Color(0x4957CFFF), 1f to Color.Transparent,
    center = Offset.Zero, radius = 5.8f,
)

private fun DrawScope.screenGlow(x: Float, y: Float, intensity: Float) {
    if (intensity <= 0f) return
    translate(x, y) { drawCircle(screenBloom, 5.8f, Offset.Zero, alpha = intensity) }
}

/** 与机身共用像素坐标，手掌跟随道具运动，起身后收起。 */
internal fun CarriageModel.drawActivity(
    activity: PassengerActivity,
    body: SpiritBody,
    time: Long,
    light: Float = 0f,
    open: Float = 1f,
) {
    when (activity) {
        PassengerActivity.CODE, PassengerActivity.WORK -> drawLaptop(body, time, light, open)
        PassengerActivity.READ -> drawBook(body, time)
        PassengerActivity.LEARN, PassengerActivity.WRITE, PassengerActivity.OTHER -> drawNotebook(body, time)
        PassengerActivity.RESEARCH -> drawMagnifier(body, time)
        PassengerActivity.VIDEO -> drawPlayer(body, time, light)
        PassengerActivity.GAME -> drawHandheld(body, time, light)
        PassengerActivity.MUSIC -> front(8f) { drawMusicNote(time) }
    }
}

private fun CarriageModel.hand(body: SpiritBody, x: Float, y: Float) {
    front(6.8f) {
        drawLine(body.bodyRamp[2], Offset(14f, 26f), Offset(x, y), 2.3f, StrokeCap.Round)
    }
    block(x - 1.3f, y - 1.25f, x + 1.3f, y + 1.25f, 4.4f, 7.5f, body.bodyRamp[3], 0.65f)
}

internal fun laptopLidAngle(open: Float) = 0.17f - 1.74f * (1f - open)

private fun CarriageModel.drawLaptop(body: SpiritBody, time: Long, light: Float, open: Float) {
    block(16f, 26f, 25.6f, 27.3f, -5.8f, 5.8f, Color(0xFFA3B6C9), 0.4f, Color(0xFFEAF1F8))
    top(26f) { panel(Color(0xFF627892), 18.7f, -5.3f, 4.3f, 10.6f, 0.45f) }
    with(turned(24.5f, 26f, laptopLidAngle(open))) {
        block(23.4f, 17.7f, 25.4f, 26.8f, -5.8f, 5.8f, Color(0xFF8597AB), 0.45f)
        inside(23.4f) {
            panel(ink, -5.6f, 18f, 11.2f, 8.3f, 0.5f)
            for (i in 0..3) panel(cyan, -5.2f + i % 2, 19.4f + i * 1.4f, 7f - i, 0.55f)
        }
        front(5.8f) {
            screenGlow(23.35f, 22.35f, light)
            panel(cyan, 23f, 18.7f, 0.7f, 7.3f)
        }
    }
    if (open < 1f) return
    val tap = if (time.phase(2800) < 0.68f) time.wave(340) else 0f
    block(18.8f, 23.4f + tap, 21.5f, 25.4f + tap, -4.8f, -2.3f, body.extrude, 0.65f)
    hand(body, 18.2f + time.wave(1420), 24.1f - tap)
}

private fun CarriageModel.drawBook(body: SpiritBody, time: Long) {
    val turn = ((time.phase(4300) - 0.80f) * 5f).coerceIn(0f, 1f)
    val lift = sin(PI.toFloat() * turn)
    with(turned(19f, 26f, 0.855f - lift * 0.087f)) {
        val cover = Color(0xFFD8694B)
        block(19.5f, 16.4f, 20.9f, 26.4f, -6.5f, 6.5f, cover, 0.4f)
        block(17.4f, 16.8f, 19.8f, 26f, -6.1f, 6.1f, Color(0xFFFFD9AA), 0.3f, paper)
        inside(17.4f) {
            panel(paper, -6f, 16.9f, 12f, 9f)
            panel(Color(0xFFD6C4A2), -0.25f, 16.9f, 0.5f, 9f)
        }
        turned(17.4f, 25.6f, -0.42f * lift).block(16.9f, 17f, 17.6f, 25.9f, 0f, 6.2f, paper, 0.2f)
        block(18f, 18.6f, 20.9f, 26.4f, 6.1f, 6.8f, cover, 0.25f)
        front(6.8f) { panel(Color(0xFFFFD395), 18.6f, 19.4f, 1.65f, 0.65f) }
    }
    hand(body, 19.2f, 25.3f - 0.6f * lift)
}

private fun CarriageModel.pad(color: Color) {
    block(16f, 26.1f, 26.8f, 27.3f, -5f, 5f, color, 0.4f)
    block(16.4f, 25f, 26.4f, 26.4f, -4.7f, 4.7f, paper, 0.35f)
}

private fun CarriageModel.drawNotebook(body: SpiritBody, time: Long) {
    pad(Color(0xFFAF6254))
    val t = time.phase(2260)
    val stroke = if (t < 0.8f) time.wave(270) else -1f
    val x = 20f + if (t < 0.8f) 4.5f * t else 18f * (1f - t)
    val y = 25f + stroke * 0.44f
    turned(x, y, 0.42f + stroke * 0.1f).block(x - 0.65f, y - 6.7f, x + 0.65f, y, 2.3f, 3.6f, Color(0xFFFAB236), 0.4f)
    hand(body, x + 0.4f, y - 2f)
}

private fun CarriageModel.drawMagnifier(body: SpiritBody, time: Long) {
    pad(Color(0xFF519992))
    val lens = Offset(24.1f + 1.65f * time.wave(3100), 20.8f + 0.7f * time.wave(1550))
    val grip = Offset(lens.x - 4.8f, 24.7f)
    front(4.5f) {
        drawLine(ink, grip, lens, 1.6f, StrokeCap.Round)
        drawCircle(ink, 3.15f, lens)
    }
    front(5.3f) {
        drawCircle(Color(0xFFA9E8EA), 2.8f, lens)
        drawCircle(Color(0xFF38566C), 2.8f, lens, style = Stroke(0.85f))
        drawCircle(Color.White, 0.8f, lens - Offset(0.9f, 0.8f))
    }
    hand(body, grip.x, grip.y)
}

private fun CarriageModel.drawPlayer(body: SpiritBody, time: Long, light: Float) {
    val wrist = time.wave(3900)
    val grip = Offset(20.1f, 25.3f + 0.4f * wrist)
    with(turned(grip.x, grip.y, 0.56f + 0.07f * wrist)) {
        val glow = cyan.copy(alpha = time.videoBrightness())
        block(19.5f, 17.6f, 21.6f, 26.8f, -3.6f, 4.6f, Color(0xFF627892), 0.6f, ink, ink)
        inside(19.5f) {
            panel(Color(0xFF447DA2), -3.1f, 18.2f, 7.2f, 7.9f, 0.6f)
            panel(glow, -3f, 23.3f + wrist, 7f, 1.5f, 0.4f)
        }
        front(4.6f) {
            screenGlow(19.7f, 21.85f, light)
            panel(glow, 19.35f, 18.2f, 0.7f, 7.3f, 0.3f)
        }
    }
    hand(body, grip.x, grip.y)
}

private fun CarriageModel.drawHandheld(body: SpiritBody, time: Long, light: Float) {
    val y = 22.1f + 0.42f * time.wave(530)
    block(16.7f, y, 25.7f, y + 5f, -4.4f, 4.4f, ink, 0.7f)
    front(4.4f) {
        panel(Color(0xFF366883), 18.3f, y + 0.6f, 5.8f, 3.8f)
        screenGlow(21.2f, y + 2.5f, light)
        panel(Color(0xFFFFD47A), 20.4f, y + 2.7f - time.wave(1050).coerceAtLeast(0f) * 1.7f, 1.4f, 1.4f)
        panel(cyan, 16.7f, y + 0.2f, 1.5f, 4.6f, 0.6f)
        panel(Color(0xFFFE7768), 24.3f, y + 0.2f, 1.6f, 4.6f, 0.6f)
    }
    hand(body, 17.3f, 25.1f + 0.85f * time.wave(420))
}

private fun DrawScope.drawMusicNote(time: Long) {
    val t = time.phase(1560)
    val note = Color(0xFFDE9446).copy(alpha = sin(t * PI.toFloat()).coerceIn(0f, 1f))
    // 从脸前的空隙升起，避免斜看时音符落在头枕上。
    translate(24.2f + 1.2f * sin(t * PI.toFloat()), 12f - t * 8f) {
        drawCircle(note, 1.1f, Offset.Zero)
        panel(note, 0.25f, -4f, 0.85f, 4f)
        panel(note, 1f, -4f, 1.9f, 1.1f, 0.35f)
    }
}
