package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.PassengerActivity
import kotlin.math.PI
import kotlin.math.sin

// 朝向座位正前方，留出能从侧面看见眼睛的角度。
internal const val RESTING_HEAD_YAW = 1.15f
private const val MINUTE_MS = 60_000L
private const val HOUR_MS = 60 * MINUTE_MS
private const val MAX_GLANCE_MS = 3_000L
private const val SWAY_INTERVAL_MS = 28_000L

// 以颈部为支点向下看。立起的笔记本屏幕最高，平放在膝上的纸张最低。
internal val PassengerActivity.focusPitch: Float
    get() = when (this) {
        PassengerActivity.MUSIC -> 0f
        PassengerActivity.NAP -> 0.19f
        PassengerActivity.DRINK -> 0.07f
        PassengerActivity.EAT -> 0.16f
        PassengerActivity.PHONE -> 0.20f
        PassengerActivity.DRAW -> 0.24f
        PassengerActivity.CODE, PassengerActivity.WORK -> 0.12f
        PassengerActivity.RESEARCH -> 0.10f
        PassengerActivity.VIDEO -> 0.17f
        PassengerActivity.READ, PassengerActivity.GAME -> 0.20f
        PassengerActivity.LEARN, PassengerActivity.WRITE, PassengerActivity.OTHER -> 0.23f
    }

/** 偶尔轻晃一次。两端速度为零，方向、时长和间隔按乘客错开。 */
internal fun passengerHeadSway(seed: Int, clockMs: Long): Float {
    val time = clockMs + (variation(seed + 109) * SWAY_INTERVAL_MS).toLong()
    val key = seed * 31 + (time / SWAY_INTERVAL_MS).toInt() * 7
    val elapsed = time % SWAY_INTERVAL_MS - (variation(key) * 12_000L).toLong()
    if (elapsed !in 0L..3_200L) return 0f
    val duration = 2_200f + variation(key + 1) * 1_000f
    if (elapsed >= duration) return 0f
    val phase = PI.toFloat() * elapsed / duration
    val direction = if (variation(key + 2) < 0.5f) -1f else 1f
    return direction * sin(phase) * sin(2f * phase)
}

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
    // 每两次各朝过道侧与车窗侧看一眼，先后顺序随机，偶尔也会连续朝同一侧看两次。
    val lookAisle = (variation(seed * 17 + index / 2) < 0.5f) != (index % 2 == 0)
    val angle = variation(event + 1)
    // 过道侧回眸（0.25~0.53 rad）或车窗侧张望（1.28~1.44 rad），其余时间稳稳目视前方
    val target = if (lookAisle) 0.25f + angle * 0.28f else 1.28f + angle * 0.16f
    val turn = (if (lookAisle) 560f else 360f) + variation(event + 2) * 260f
    val hold = 430f + variation(event + 3) * 650f
    val settle = (if (lookAisle) 560f else 480f) + variation(event + 4) * 360f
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
