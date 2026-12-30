package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.hsr.railfocus.ui.components.SpiritBody
import com.hsr.railfocus.ui.components.SpiritMood

/** 表情和风挡一起转动。机身的 LED 配色、眨眼和视线在所有尺寸下共用。 */
internal fun DrawScope.drawVisorFace(body: SpiritBody, blink: Boolean, gaze: Offset) {
    val cx = 13.95f
    val vy0 = 9.25f + gaze.y * 0.75f
    val eyeX = cx + gaze.x
    val eyeY = vy0 + gaze.y * 0.25f
    val led = body.led
    val blush = body.blush.copy(alpha = 0.86f)
    pixel(cx - 4.7f, vy0 + 5.1f, 1.4f, 0.75f, blush)
    pixel(cx + 3.3f, vy0 + 5.1f, 1.4f, 0.75f, blush)

    if (blink) {
        pixel(eyeX - 3.6f, eyeY + 3.4f, 2.1f, 0.75f, led)
        pixel(eyeX + 1.5f, eyeY + 3.4f, 2.1f, 0.75f, led)
        pixel(cx - 0.8f, vy0 + 5.3f, 1.6f, 0.7f, led)
        return
    }

    when (body.mood) {
        SpiritMood.HAPPY_ARC -> {
            for (ex in floatArrayOf(eyeX - 3.7f, eyeX + 1.5f)) {
                pixel(ex, eyeY + 3.5f, 0.75f, 0.85f, led)
                pixel(ex + 0.65f, eyeY + 2.6f, 0.9f, 0.9f, led)
                pixel(ex + 1.45f, eyeY + 3.5f, 0.75f, 0.85f, led)
            }
            pixel(cx - 0.8f, vy0 + 5.2f, 1.6f, 0.75f, led)
        }
        SpiritMood.SPARKLE_DOT -> {
            for (ex in floatArrayOf(eyeX - 3.5f, eyeX + 1.5f)) {
                pixel(ex, eyeY + 2.3f, 2.0f, 2.5f, led)
                pixel(ex, eyeY + 2.3f, 0.85f, 0.85f, Color.White)
            }
            pixel(cx - 0.9f, vy0 + 5.4f, 1.8f, 0.7f, led)
        }
        SpiritMood.CHILL_CAT -> {
            for (ex in floatArrayOf(eyeX - 3.7f, eyeX + 1.5f)) {
                pixel(ex, eyeY + 3.1f, 2.2f, 0.85f, led)
                pixel(ex + 0.5f, eyeY + 3.95f, 1.2f, 0.65f, led)
            }
            pixel(cx - 1.1f, vy0 + 5.3f, 0.75f, 0.65f, led)
            pixel(cx - 0.35f, vy0 + 4.8f, 0.7f, 0.65f, led)
            pixel(cx + 0.35f, vy0 + 5.3f, 0.75f, 0.65f, led)
        }
        SpiritMood.WINK_PROUD -> {
            pixel(eyeX - 3.5f, eyeY + 2.4f, 2.0f, 2.3f, led)
            pixel(eyeX - 3.5f, eyeY + 2.4f, 0.8f, 0.8f, Color.White)
            pixel(eyeX + 1.5f, eyeY + 2.5f, 0.85f, 0.75f, led)
            pixel(eyeX + 2.35f, eyeY + 3.2f, 0.85f, 0.75f, led)
            pixel(eyeX + 1.5f, eyeY + 3.9f, 0.85f, 0.75f, led)
            pixel(cx - 0.9f, vy0 + 5.3f, 1.8f, 0.75f, led)
        }
        SpiritMood.CHEERFUL_OPEN -> {
            for (ex in floatArrayOf(eyeX - 3.5f, eyeX + 1.6f)) {
                pixel(ex, eyeY + 2.4f, 1.9f, 2.2f, led)
                pixel(ex + 0.2f, eyeY + 2.5f, 0.7f, 0.7f, Color.White)
            }
            pixel(cx - 1.0f, vy0 + 5.0f, 2.0f, 0.65f, led)
            pixel(cx - 0.65f, vy0 + 5.65f, 1.3f, 0.6f, led)
        }
        SpiritMood.STAR_EYES -> {
            for (ex in floatArrayOf(eyeX - 3.6f, eyeX + 1.4f)) {
                pixel(ex + 0.75f, eyeY + 2.0f, 0.8f, 2.7f, led)
                pixel(ex, eyeY + 2.9f, 2.3f, 0.9f, led)
                pixel(ex + 0.75f, eyeY + 2.9f, 0.8f, 0.9f, Color.White)
            }
            pixel(cx - 0.7f, vy0 + 5.4f, 1.4f, 0.65f, led)
        }
        SpiritMood.MONOCLE_CALM -> {
            pixel(eyeX - 3.5f, eyeY + 2.6f, 1.9f, 2.1f, led)
            pixel(eyeX - 3.5f, eyeY + 2.6f, 0.75f, 0.75f, Color.White)
            val gold = Color(0xFFF2C14E)
            pixel(eyeX + 1.1f, eyeY + 2.0f, 2.8f, 0.6f, gold)
            pixel(eyeX + 1.1f, eyeY + 4.6f, 2.8f, 0.6f, gold)
            pixel(eyeX + 1.1f, eyeY + 2.0f, 0.6f, 3.2f, gold)
            pixel(eyeX + 3.3f, eyeY + 2.0f, 0.6f, 3.2f, gold)
            pixel(eyeX + 2.0f, eyeY + 3.0f, 1.0f, 1.2f, led)
            pixel(cx - 0.8f, vy0 + 5.4f, 1.6f, 0.65f, led)
        }
        SpiritMood.WIDE_SPARKLE -> {
            for (ex in floatArrayOf(eyeX - 3.7f, eyeX + 1.5f)) {
                pixel(ex, eyeY + 2.1f, 2.2f, 2.7f, led)
                pixel(ex, eyeY + 2.1f, 0.9f, 0.9f, Color.White)
                pixel(ex + 1.4f, eyeY + 4.0f, 0.65f, 0.65f, Color.White)
            }
            pixel(cx - 0.8f, vy0 + 5.3f, 1.6f, 0.7f, led)
        }
    }
}

private fun DrawScope.pixel(x: Float, y: Float, width: Float, height: Float, color: Color) {
    drawRect(color, Offset(x, y), Size(width, height))
}
