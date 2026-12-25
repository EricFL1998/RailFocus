package com.hsr.railfocus.ui.focus

internal const val RESTING_HEAD_YAW = 0.42f
private const val MINUTE_MS = 60_000L
private const val HOUR_MS = 60 * MINUTE_MS
private const val MAX_GLANCE_MS = 3_000L

/**
 * 每位乘客有独立的小时周期。滚出屏幕后再回来仍接着原来的动作，
 * 帧率、视角和其他旅客上下车都不会改变节奏。角度以正脸为零，单位为弧度。
 */
internal fun passengerHeadYaw(seed: Int, clockMs: Long): Float {
    val time = clockMs + (variation(seed) * HOUR_MS).toLong()
    val hour = (time / HOUR_MS).toInt()
    val now = time % HOUR_MS
    val key = seed * 31 + hour * 64
    val count = if (variation(key + 1) < 0.5f) 3 else 4

    // 一小时内共看五眼。先在 2–3 分钟内看 3–4 眼，中间几次的间隔有浮动。
    val start = (variation(key + 2) * 12 * MINUTE_MS).toLong()
    val span = 2 * MINUTE_MS + (variation(key + 3) * MINUTE_MS).toLong()
    if (now in start..(start + span + MAX_GLANCE_MS)) {
        for (i in 0 until count) {
            val jitter = if (i == 0 || i == count - 1) 0f else (variation(key + 4 + i) - 0.5f) * 0.56f
            val elapsed = now - start - ((i + jitter) * span / (count - 1)).toLong()
            if (elapsed in 0L until MAX_GLANCE_MS) return glanceYaw(seed, hour * 5 + i, elapsed.toFloat())
        }
    }

    // 其余一两眼分散在周期的后半段，前后都留出长时间专注。
    for (i in count until 5) {
        val minute = if (i == count) 24 else 44
        val elapsed = now - minute * MINUTE_MS - (variation(key + 8 + i) * 10 * MINUTE_MS).toLong()
        if (elapsed in 0L until MAX_GLANCE_MS) return glanceYaw(seed, hour * 5 + i, elapsed.toFloat())
    }
    return RESTING_HEAD_YAW
}

private fun glanceYaw(seed: Int, index: Int, elapsed: Float): Float {
    val event = seed * 31 + index * 7
    // 每两次各看一边，先后顺序随机，有时会连续朝同一边看两次。
    val lookBack = (variation(seed * 17 + index / 2) < 0.5f) != (index % 2 == 0)
    val angle = variation(event + 1)
    val target = if (lookBack) -0.22f - angle * 0.37f else 0.68f + angle * 0.23f
    val turn = (if (lookBack) 530f else 350f) + variation(event + 2) * 270f
    val hold = 430f + variation(event + 3) * 650f
    val settle = 520f + variation(event + 4) * 390f
    val t = when {
        elapsed < turn -> elapsed / turn
        elapsed < turn + hold -> 1f
        elapsed < turn + hold + settle -> 1f - (elapsed - turn - hold) / settle
        else -> return RESTING_HEAD_YAW
    }
    val eased = t * t * (3f - 2f * t)
    return RESTING_HEAD_YAW + (target - RESTING_HEAD_YAW) * eased
}

// 将相近的会话编号打散，逐帧取样无需创建随机数生成器。
private fun variation(key: Int): Float {
    var n = key + 0x9e3779b9.toInt()
    n = (n xor (n ushr 16)) * 0x7feb352d
    n = (n xor (n ushr 15)) * 0x846ca68b.toInt()
    return ((n xor (n ushr 16)) ushr 8) / 16_777_216f
}
