package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.ui.components.SpiritBody
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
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
    PassengerActivity.PHONE -> 0.75f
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
    raisedGrip: Boolean = false,
) {
    when (activity) {
        PassengerActivity.CODE, PassengerActivity.WORK -> drawLaptop(body, time, light, open)
        PassengerActivity.READ -> drawBook(body, time)
        PassengerActivity.LEARN, PassengerActivity.WRITE, PassengerActivity.OTHER -> drawNotebook(body, time)
        PassengerActivity.RESEARCH -> drawMagnifier(body, time)
        PassengerActivity.VIDEO -> drawPlayer(body, time, light)
        PassengerActivity.GAME -> drawHandheld(body, time, light, raisedGrip)
        PassengerActivity.DRAW -> drawSketch(body, time)
        PassengerActivity.DRINK -> drawDrink(body, time, onTray = raisedGrip)
        PassengerActivity.EAT -> drawLunch(body, time, onTray = raisedGrip)
        PassengerActivity.PHONE -> drawPhone(body, time, light)
        PassengerActivity.NAP -> front(7f) { drawSleep(time) }
        PassengerActivity.MUSIC -> front(8f) { drawMusicNote(time) }
    }
}

internal fun CarriageModel.sleeve(
    x: Float, y: Float, z: Float,
    endX: Float, endY: Float, endZ: Float,
    radius: Float, color: Color, cap: Color,
) {
    val dx = endX - x
    val dy = endY - y
    val dz = endZ - z
    val length = hypot(dx, dy)
    val depth = radius * 0.8f
    shifted(x, y, z).turned(0f, 0f, atan2(dy, dx), -atan2(dz, length)).block(
        -depth, -radius, hypot(length, dz) + depth, radius, -depth, depth, color, depth, cap,
    )
}

internal fun CarriageModel.hand(body: SpiritBody, x: Float, y: Float, z: Float = 6f) {
    val paint = body.bodyRamp
    sleeve(11.5f, 24.6f, z, x, y, z, 1.15f, paint[2], paint[3])
    block(x - 1.3f, y - 1.25f, x + 1.3f, y + 1.25f, z - 1.35f, z + 1.35f, paint[3], 0.65f)
}

internal fun laptopLidAngle(open: Float) = 0.17f - 1.74f * (1f - open)

internal const val LAPTOP_X = 20.8f
internal const val LAPTOP_Y = 26.2f

/** 合盖的机身沿长边转竖，屏幕背面的标记随外壳转动。 */
private fun CarriageModel.drawClosedLaptop(upright: Float) {
    with(hinged(0f, 0f, -0.5f * PI.toFloat() * upright)) {
        val edge = Color(0xFF425570)
        val silver = Color(0xFFA3B6C9)
        block(-4.8f, 0f, 4.8f, 1.1f, -5.8f, 5.8f, silver, 0.36f, edge)
        block(-4.7f, -1.1f, 4.8f, 0.1f, -5.8f, 5.8f, Color(0xFF8597AB), 0.36f, silver)
        front(5.8f) { panel(edge, -4.4f, -0.08f, 8.9f, 0.26f) }
        top(-1.1f) {
            panel(edge, -1.5f, -1.2f, 3f, 2.4f, 0.6f)
            panel(cyan, -0.9f, -0.35f, 1.8f, 0.7f, 0.28f)
            panel(Color(0xFFEAF1F8), -3.9f, -5.3f, 7.8f, 0.35f, 0.15f)
        }
    }
}

internal const val PAD_X = 21.4f
internal const val PAD_Y = 26.15f
private const val HALF_PI = (PI / 2).toFloat()
private const val GAME_GRIP_Y = 21.9f

/** 同一件物品从桌面或手中转到身侧，走路时继续使用同一模型。 */
internal fun CarriageModel.drawPackedItem(item: PassengerItem, turn: Float = 1f) {
    when (item) {
        PassengerItem.LAPTOP -> drawClosedLaptop(turn)
        PassengerItem.NOTEBOOK, PassengerItem.DOCUMENTS, PassengerItem.SKETCHPAD -> {
            val pad = hinged(0f, 0f, -HALF_PI * turn).shifted(-PAD_X, -PAD_Y)
            pad.drawPaperItem(item, null, 0L, 1f)
        }
        PassengerItem.CUP -> drawCup(1f)
        PassengerItem.BENTO -> drawBento(1f)
        PassengerItem.PHONE -> phone(0L, 0f, 1f)
        PassengerItem.BOOK -> book(1f)
        PassengerItem.PLAYER -> player(0L, 0f, 1f)
        PassengerItem.HANDHELD -> handheld(0L, 0f, 0f)
        PassengerItem.HEADPHONES, PassengerItem.NONE -> Unit
    }
}

internal fun CarriageModel.drawPaperItem(item: PassengerItem, body: SpiritBody?, time: Long, stow: Float) {
    when (item) {
        PassengerItem.SKETCHPAD -> drawSketch(body, time, stow)
        PassengerItem.DOCUMENTS -> drawMagnifier(body, time, stow)
        else -> drawNotebook(body, time, stow)
    }
}

/** 手持物品先合拢或熄屏，手腕回正。靠背升起时仍以乘客的上身为基准。 */
internal fun CarriageModel.tuckAgainstBody(
    item: PassengerItem,
    packed: Float,
    lower: Float,
    lean: Float,
    body: SpiritBody,
    time: Long,
) {
    val close = (packed / 0.55f).coerceAtMost(1f)
    val pull = ((packed - 0.18f) / 0.82f).coerceAtLeast(0f)
    val reach = 1f - pull
    val hands = turned(15f, 26f, 0.42f * lean * reach)
    val x = 12.5f - 11f * lean * lower
    val y = 20.7f + 13f * lower - 1.3f * sin(PI.toFloat() * pull)
    fun center(startX: Float, startY: Float) = hands.shifted(
        x + (startX - x) * reach, y + (startY - y) * reach, 7.6f * pull,
    )
    when (item) {
        PassengerItem.BOOK -> center(19.15f, 21.4f)
            .turned(-0.15f, 4.6f, 0.855f * reach).book(close)
        PassengerItem.PLAYER -> center(20.55f, 22.2f).player(time, 0f, pull)
        PassengerItem.PHONE -> center(20.9f, 20.9f).phone(time, 0f, pull)
        PassengerItem.HANDHELD -> center(21.2f, GAME_GRIP_Y + 0.42f * time.wave(530))
            .handheld(time, 0f, 1f - close)
        else -> return
    }
    val game = item == PassengerItem.HANDHELD
    val gripX = if (game) 17.3f else 19.2f
    val gripY = if (game) GAME_GRIP_Y + 0.5f else 25.3f
    hands.hand(body, gripX * reach + (x + 2f) * pull, gripY * reach + (y + 1.4f) * pull)
}

internal fun CarriageModel.drawLaptop(body: SpiritBody?, time: Long, light: Float, open: Float) {
    if (open == 0f) {
        shifted(LAPTOP_X, LAPTOP_Y).drawClosedLaptop(0f)
        return
    }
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
    if (open < 1f || body == null) return
    val tap = if (time.phase(2800) < 0.68f) time.wave(340) else 0f
    hand(body, 20.15f, 24.4f + tap, z = -3.55f)
    hand(body, 18.2f + time.wave(1420), 24.1f - tap)
}

private fun CarriageModel.drawBook(body: SpiritBody, time: Long) {
    val turn = ((time.phase(4300) - 0.80f) * 5f).coerceIn(0f, 1f)
    val lift = sin(PI.toFloat() * turn)
    shifted(19.15f, 21.4f).turned(-0.15f, 4.6f, 0.855f - lift * 0.087f).book(0f, lift)
    hand(body, 19.2f, 25.3f - 0.6f * lift)
}

private fun CarriageModel.book(closed: Float, page: Float = 0f) {
    // 两半书页共用书脊，合上后封面朝外。原点始终在整本书的中心。
    val cover = Color(0xFFD8694B)
    val edge = Color(0xFFFFD9AA)
    val angle = 1.28f * (1f - closed)
    val spine = 3.25f * cos(angle)
    for (side in -1..1 step 2) {
        val half = shifted(spine, 0f, side * 0.85f * cos(angle)).turned(0f, 0f, 0f, side * angle)
        val z = side * 0.63f
        half.block(-6.25f, -4.6f, 0f, 4.7f, -0.64f, 0.64f, edge, 0.25f, paper)
        half.block(-6.55f, -5f, 0.2f, 5f, z - 0.28f, z + 0.28f, cover, 0.25f)
        if (side > 0) {
            half.block(-6.6f, -4.9f, -6.1f, 4.9f, -0.5f, 0.85f, cover, 0.2f)
            half.front(0.92f) {
                panel(Color(0xFFFFD395), -5.6f, -3.6f, 4.3f, 1f, 0.2f)
                panel(edge, -5.6f, -2.1f, 2.6f, 0.35f)
            }
        }
    }
    if (page > 0f) {
        turned(-1.1f, 4.2f, -0.42f * page).block(-1.2f, -4.4f, -0.6f, 4.4f, 0f, 6.2f, paper, 0.2f)
    }
}

internal fun CarriageModel.pad(color: Color) {
    block(16f, 26.1f, 26.8f, 27.3f, -5f, 5f, color, 0.4f)
    block(16.4f, 25f, 26.4f, 26.4f, -4.7f, 4.7f, paper, 0.35f)
    top(25f) {
        panel(color, 16.4f, -4.7f, 0.9f, 9.4f, 0.2f)
        for (i in 0..2) panel(Color(0xFFC6CFDA), 18.3f, -1.6f + 1.6f * i, 6.5f - i, 0.28f)
    }
}

private fun CarriageModel.drawNotebook(body: SpiritBody?, time: Long, stow: Float = 0f) {
    pad(Color(0xFFAF6254))
    val t = time.phase(2260)
    val stroke = if (t < 0.8f) time.wave(270) else -1f
    val writingX = 20f + if (t < 0.8f) 4.5f * t else 18f * (1f - t)
    val x = writingX + (17.8f - writingX) * stow
    val y = 25f + stroke * 0.44f * (1f - stow) - 0.65f * stow
    val angle = (0.42f + stroke * 0.1f) * (1f - stow) + HALF_PI * stow
    val pencil = shifted(0f, 0f, -6.15f * stow).turned(x, y, angle)
    pencil.block(x - 0.65f, y - 6.7f, x + 0.65f, y, 2.3f, 3.6f, Color(0xFFFAB236), 0.4f)
    pencil.block(x - 0.65f, y - 6.7f, x + 0.65f, y - 5.8f, 2.3f, 3.6f, Color(0xFFDF6553), 0.3f)
    if (body != null) hand(body, x + 0.4f + stow * 1.6f, y - 2f * (1f - stow))
}

private fun CarriageModel.drawMagnifier(body: SpiritBody?, time: Long, stow: Float = 0f) {
    pad(Color(0xFF519992))
    val x = 18.1f + (1.2f + 1.65f * time.wave(3100)) * (1f - stow)
    val y = 24.7f - 0.3f * stow
    val lens = Offset(4.8f, -3.9f + 0.7f * time.wave(1550) * (1f - stow))
    val tool = shifted(x, y, 4.5f - 2.15f * stow).hinged(0f, 0f, HALF_PI * stow)
    tool.front(0f) {
        drawLine(ink, Offset.Zero, lens, 1.6f, StrokeCap.Round)
        drawCircle(ink, 3.15f, lens)
    }
    tool.front(0.8f) {
        drawCircle(Color(0xFFA9E8EA), 2.8f, lens)
        drawCircle(Color(0xFF38566C), 2.8f, lens, style = Stroke(0.85f))
        drawCircle(Color.White, 0.8f, lens - Offset(0.9f, 0.8f))
    }
    if (body != null) hand(body, x, y)
}

private fun CarriageModel.drawPlayer(body: SpiritBody, time: Long, light: Float) {
    shifted(20.55f, 22.2f).player(time, light, 0f)
    hand(body, 20.1f, 25.3f + 0.4f * time.wave(3900))
}

private fun CarriageModel.player(time: Long, light: Float, turn: Float) {
    val wrist = time.wave(3900)
    val awake = (1f - 2.4f * turn).coerceAtLeast(0f)
    val roll = (0.56f + 0.07f * wrist) * (1f - turn)
    with(turned(-0.45f, 3.1f + 0.4f * wrist, roll).turned(0f, 0f, 0f, HALF_PI * turn)) {
        val glow = cyan.copy(alpha = time.videoBrightness() * awake)
        block(-1.05f, -4.6f, 1.05f, 4.6f, -3.6f, 4.6f, Color(0xFF627892), 0.6f, ink, ink)
        inside(-1.05f) {
            panel(Color(0xFFAFC4D4), -3.6f, -4.6f, 8.2f, 9.2f, 0.75f)
            panel(lerp(ink, Color(0xFF447DA2), awake), -2.95f, -3.9f, 6.9f, 7.8f, 0.6f)
            panel(Color(0xFF657E98), -2.2f, -3.2f, 3.4f, 0.4f, 0.2f)
            panel(glow, -3f, 1.1f + wrist, 7f, 1.5f, 0.4f)
            panel(Color(0xFFCCD7E3), -0.7f, 3.2f, 2.4f, 0.35f)
        }
        front(4.6f) {
            screenGlow(-0.85f, -0.35f, light)
            panel(glow, -1.2f, -4f, 0.7f, 7.3f, 0.3f)
        }
    }
}

private fun CarriageModel.drawHandheld(body: SpiritBody, time: Long, light: Float, raisedGrip: Boolean) {
    // 商务座扶手更高，手腕抬到扶手上方，屏幕和两侧握把都要露出来。
    val y = if (raisedGrip) GAME_GRIP_Y else 24.6f
    shifted(21.2f, y + 0.42f * time.wave(530)).handheld(time, light, 1f)
    hand(body, 17.3f, y + 0.5f + 0.85f * time.wave(420))
}

private fun CarriageModel.handheld(time: Long, light: Float, awake: Float) {
    block(-4.5f, -2.5f, 4.5f, 2.5f, -1.45f, 1.45f, ink, 0.7f)
    front(1.45f) {
        panel(lerp(Color(0xFF121C2A), Color(0xFF366883), awake), -2.9f, -1.9f, 5.8f, 3.8f)
        screenGlow(0f, 0f, light)
        panel(Color(0xFFFFD47A).copy(alpha = awake), -0.8f, 0.2f - time.wave(1050).coerceAtLeast(0f) * 1.7f, 1.4f, 1.4f)
        panel(cyan, -4.5f, -2.3f, 1.5f, 4.6f, 0.6f)
        panel(Color(0xFFFE7768), 3.1f, -2.3f, 1.6f, 4.6f, 0.6f)
    }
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
