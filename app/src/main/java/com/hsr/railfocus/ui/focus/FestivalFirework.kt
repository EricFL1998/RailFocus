package com.hsr.railfocus.ui.focus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// 每段等待独立抽取 20～40 分钟，均值半小时。使用旅程时间而非动画帧数，重开车厢时沿用原时间表。
internal fun lastFireworkSecond(seed: Long, elapsedSeconds: Int): Int {
    val random = Random(seed)
    var second = 0L
    while (true) {
        val next = second + random.nextInt(20 * 60, 40 * 60 + 1)
        if (next > elapsedSeconds) return second.toInt()
        second = next
    }
}

@Composable
internal fun rememberFirework(state: FocusSessionUiState, springFestival: Boolean): Int? {
    if (!springFestival || !state.isRunning || state.isDwelling) return null
    val seed = state.sessionStartTimeMillis
    val elapsed = state.elapsedSeconds
    val opened = remember(seed) { elapsed }
    val launch = remember(seed, elapsed) { lastFireworkSecond(seed, elapsed) }
    // 错过的烟花不补放，重开车厢也不重播。
    return launch.takeIf { it > opened && elapsed - it < 3 }
}

/** 烟花在天际线背后，位置随远景缓慢移动。只在燃放的几秒内绘制。 */
@Composable
internal fun FestivalFirework(
    launch: Int,
    cabin: CarriageLayout,
    anchor: Float,
    scroll: () -> Float,
    clock: () -> Long,
) {
    val start = remember(launch) { clock() }
    val origin = remember(launch) { scroll() }
    val center = remember(cabin, anchor, launch) {
        val x = cabin.windowStarts.minBy { abs(it + cabin.windowWidth(it) / 2f - anchor) }
        x + cabin.windowWidth(x) * (0.46f + 0.07f * (launch % 4))
    }
    CarriageCanvas(cabin) {
        val age = (clock() - start) / 1000f
        if (age !in 0f..2.25f) return@CarriageCanvas
        val drift = (scroll() - origin) * SCENERY_WIDTH * 0.5f
        translate(center - drift, 52f) { drawFirework(age, launch) }
    }
}

private fun DrawScope.drawFirework(age: Float, launch: Int) {
    val gold = Color(0xFFFFD28D)
    val petals = if (launch % 2 == 0) Color(0xFFFF8064) else Color(0xFFFF9DA1)
    if (age < 0.68f) {
        val remaining = 1f - age / 0.68f
        val head = Offset(-5f * remaining, remaining * (24f + 17f * remaining))
        drawLine(gold, head, head + Offset(-0.9f, 6f), 0.9f, StrokeCap.Round, alpha = 0.62f)
        drawCircle(gold, 1.05f, head)
        return
    }
    val t = (age - 0.68f) / 1.57f
    val radius = 1f - (1f - t) * (1f - t) * (1f - t)
    val gravity = 15f * t * t
    val fade = (1.4f - t * 1.4f).coerceIn(0f, 1f)
    repeat(26) { i ->
        val angle = (i * 2.0 * PI / 26 + launch % 17 * 0.11).toFloat()
        val distance = (if (i % 2 == 0) 18f else 11f) + 2f * sin(launch + i * 7.2f)
        val ray = Offset(cos(angle), sin(angle)) * distance
        val point = ray * radius + Offset(0f, gravity)
        val tail = ray * (radius * (0.67f + 0.29f * t)) + Offset(0f, gravity * 0.72f)
        val color = if (i % 2 == 0) petals else gold
        drawLine(color, tail, point, 1f, StrokeCap.Round, alpha = fade * 0.86f)
        drawCircle(gold, 0.86f, point, alpha = fade)
    }
}
