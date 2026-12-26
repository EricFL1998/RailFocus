package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

internal enum class SpringZodiac {
    RAT, OX, TIGER, RABBIT, DRAGON, SNAKE, HORSE, GOAT, MONKEY, ROOSTER, DOG, PIG;

    companion object {
        // 甲子年为鼠年。除夕已经贴上即将到来的新年生肖。
        fun forYear(year: Int) = entries[Math.floorMod(year - 1984, entries.size)]
    }
}

/** 以百格见方的红纸绘制。先复原车厢或沿线画稿的镜像，再画字和生肖。 */
internal fun DrawScope.drawZodiacSeal(
    cx: Float, cy: Float, width: Float, zodiac: SpringZodiac, night: Boolean, leftward: Boolean,
) {
    val red = if (night) Color(0xFFA62F25) else Color(0xFFBE3027)
    val gold = if (night) Color(0xFFFFCD74) else Color(0xFFFFDD8B)
    val unit = width / 100f
    translate(cx, cy) {
        scale(if (leftward) -unit else unit, unit, Offset.Zero) {
            rotate(45f, Offset.Zero) {
                panel(red, -35f, -35f, 70f, 70f, 2f)
                if (width >= 20f) {
                    drawRect(gold, Offset(-31.5f, -31.5f), Size(63f, 63f), style = Stroke(1.2f))
                }
            }
            // 小门板上缩小留白，优先保留字形。
            translate(0f, 5f) {
                scale(if (width < 15f) 1.12f else 1f, Offset.Zero) { fortuneCharacter(gold) }
            }
            translate(0f, -24f) { zodiacHead(zodiac, gold, red) }
            if (width >= 20f) {
                for (x in listOf(-31f, 31f)) {
                    val center = Offset(x, 0f)
                    rotate(45f, center) { panel(gold, x - 2.6f, -2.6f, 5.2f, 5.2f) }
                    drawCircle(gold, 1.15f, center + Offset(0f, -7f))
                    drawCircle(gold, 1.15f, center + Offset(0f, 7f))
                }
                rotate(45f, Offset(0f, 32f)) { panel(gold, -2.3f, 29.7f, 4.6f, 4.6f) }
            }
        }
    }
}

// 福字的示字旁和右侧的一、口、田单独勾勒，小尺寸也不依赖系统字体。
private fun DrawScope.fortuneCharacter(gold: Color) {
    drawPath(Path().apply {
        moveTo(-16.5f, -15f)
        lineTo(-13f, -12f)
        moveTo(-21f, -7.5f)
        lineTo(-9f, -7.5f)
        quadraticTo(-13f, 0f, -21f, 5.5f)
        moveTo(-14.5f, 0.5f)
        lineTo(-14.5f, 17f)
        moveTo(-13.5f, 1f)
        lineTo(-8.5f, 5.5f)
        moveTo(-4f, -15f)
        lineTo(20f, -15f)
    }, gold, style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawRect(gold, Offset(-1.5f, -9f), Size(19f, 6.6f), style = Stroke(3.4f))
    drawRect(gold, Offset(-3.5f, 3f), Size(23f, 14f), style = Stroke(3.4f))
    panel(gold, 6.5f, 3f, 3f, 14f)
    panel(gold, -4f, 8.5f, 24f, 3f)
}

private fun DrawScope.zodiacHead(sign: SpringZodiac, gold: Color, red: Color) {
    fun oval(x: Float, y: Float, rx: Float, ry: Float, color: Color = gold) {
        drawOval(color, Offset(x - rx, y - ry), Size(rx * 2, ry * 2))
    }
    fun eyes(spread: Float = 4f, y: Float = 1f) {
        drawCircle(red, 1.2f, Offset(-spread, y))
        drawCircle(red, 1.2f, Offset(spread, y))
    }
    fun pair(draw: DrawScope.() -> Unit) {
        draw()
        scale(-1f, 1f, Offset.Zero, draw)
    }
    when (sign) {
        SpringZodiac.RAT -> {
            pair {
                oval(8f, -3f, 5.5f, 5.5f)
                oval(8.3f, -3.5f, 3.1f, 3.1f, red)
                drawLine(gold, Offset(3f, 6f), Offset(11f, 4f), 1.2f)
            }
            oval(0f, 2f, 7.7f, 7.4f)
            eyes(3.3f)
            oval(0f, 6f, 2f, 1.6f, red)
        }
        SpringZodiac.OX -> {
            pair {
                shape(gold) {
                    moveTo(5f, -5f)
                    quadraticTo(11f, -3f, 12f, -10f)
                    quadraticTo(16f, 0f, 6f, -1f)
                }
                oval(10f, 1.5f, 4.2f, 1.9f)
            }
            oval(0f, 1f, 8f, 8f)
            eyes(4f, -0.5f)
            oval(0f, 5f, 5.5f, 2.8f, red)
            pair { oval(2.6f, 5f, 1f, 1f) }
        }
        SpringZodiac.TIGER -> {
            pair { oval(8f, -4.5f, 3.5f, 3.5f) }
            oval(0f, 1f, 10f, 8.5f)
            panel(red, -1f, -7.5f, 2f, 7f)
            panel(red, -4f, -5f, 8f, 1.4f)
            panel(red, -3f, -2.5f, 6f, 1.4f)
            eyes(4f, 2f)
            oval(0f, 5f, 1.8f, 1.2f, red)
            pair { panel(red, 7f, 2.7f, 3.5f, 1.6f) }
        }
        SpringZodiac.RABBIT -> {
            pair {
                rotate(16f, Offset(3f, 1f)) {
                    oval(3f, -5f, 3.1f, 7.7f)
                    oval(3f, -6f, 1.15f, 4.2f, red)
                }
            }
            oval(0f, 3f, 8.4f, 6.4f)
            eyes(3.7f, 2.5f)
            oval(0f, 5.5f, 1.2f, 0.9f, red)
        }
        SpringZodiac.DRAGON -> {
            pair {
                drawPath(Path().apply {
                    moveTo(4f, 1f)
                    lineTo(5f, -8f)
                    lineTo(3f, -11f)
                    moveTo(5f, -5f)
                    lineTo(9f, -7f)
                    lineTo(9f, -10f)
                }, gold, style = Stroke(2.1f, cap = StrokeCap.Round))
                drawPath(Path().apply {
                    moveTo(4f, 6f)
                    cubicTo(11f, 11f, 13f, 2f, 16f, 5f)
                }, gold, style = Stroke(1.4f))
                shape(gold) { moveTo(4f, 0f); lineTo(14f, -4f); lineTo(8f, 3f) }
            }
            oval(0f, 1f, 8.8f, 6.5f)
            oval(0f, 6.5f, 6f, 3.6f)
            eyes(4.5f, 0f)
            eyes(2.6f, 6.5f)
        }
        SpringZodiac.SNAKE -> {
            drawPath(Path().apply {
                moveTo(2f, -5f)
                cubicTo(-14f, -5f, -7f, 3f, 2f, 2f)
                cubicTo(12f, 2f, 8f, 9f, -1f, 8f)
                quadraticTo(-10f, 8f, -11f, 4f)
            }, gold, style = Stroke(3.8f, cap = StrokeCap.Round))
            oval(4f, -5f, 5.7f, 3.8f)
            drawCircle(red, 1.3f, Offset(5f, -6f))
            pairTongue(gold)
        }
        SpringZodiac.HORSE -> {
            pair {
                rotate(20f, Offset(5f, -3f)) { oval(5f, -6f, 2.3f, 5f) }
            }
            oval(0f, -0.5f, 7.7f, 6.5f)
            oval(0f, 5f, 5.3f, 5.1f)
            shape(red) { moveTo(-4f, -6f); lineTo(3f, -7f); lineTo(-0.5f, 0f) }
            eyes(4.2f, 0f)
            eyes(2.2f, 6.8f)
        }
        SpringZodiac.GOAT -> {
            pair {
                oval(8.5f, -1.5f, 5.6f, 6f)
                oval(8.8f, -1f, 3f, 3.8f, red)
                oval(9.1f, 0f, 1.5f, 1.5f)
            }
            oval(0f, 1f, 7.1f, 7.5f)
            for (x in listOf(-4f, 0f, 4f)) oval(x, -5.5f, 3.2f, 3.2f)
            eyes(3.5f)
            shape(red) { moveTo(-2f, 4f); lineTo(2f, 4f); lineTo(0f, 6.4f) }
        }
        SpringZodiac.MONKEY -> {
            pair { oval(10f, 2f, 4f, 4.4f) }
            oval(0f, 0.5f, 10f, 9f)
            pair { oval(3.5f, 0f, 4.8f, 5.1f, red) }
            oval(0f, 4f, 5.3f, 3.5f, red)
            pair { oval(3.5f, 0f, 1.25f, 1.4f) }
            oval(0f, 4.2f, 1.5f, 0.9f)
        }
        SpringZodiac.ROOSTER -> {
            for (i in -1..1) oval(3.6f * i, -7f, 2.5f, if (i == 0) 5f else 3.1f)
            oval(0f, 1f, 8.5f, 6.4f)
            pair { oval(1.65f, 7.5f, 2f, 2.4f) }
            eyes(4.2f, 0f)
            shape(red) { moveTo(-3f, 2f); lineTo(3f, 2f); lineTo(0f, 6f) }
        }
        SpringZodiac.DOG -> {
            pair {
                rotate(-23f, Offset(8f, -5f)) {
                    oval(8f, 0f, 3.5f, 7f)
                    oval(7f, 1f, 1.6f, 5.5f, red)
                }
            }
            oval(0f, 1f, 8.3f, 8.2f)
            eyes(3.8f)
            oval(0f, 4.5f, 2.4f, 1.8f, red)
            oval(0f, 8.8f, 1.6f, 1.9f)
        }
        SpringZodiac.PIG -> {
            pair {
                shape(gold) { moveTo(3f, -4f); lineTo(11f, -8f); lineTo(10f, 2f) }
            }
            oval(0f, 1.5f, 10f, 8.2f)
            eyes(5f, -0.5f)
            oval(0f, 4.5f, 5.3f, 3.2f, red)
            pair { oval(2f, 4.5f, 1f, 1.4f) }
        }
    }
}

private fun DrawScope.pairTongue(color: Color) {
    for (y in listOf(-4.8f, -1.8f)) drawLine(color, Offset(8f, -4f), Offset(14f, y), 1.1f)
}
