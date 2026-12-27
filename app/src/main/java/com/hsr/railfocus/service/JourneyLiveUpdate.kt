package com.hsr.railfocus.service

import com.hsr.railfocus.domain.model.PathResult
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** 系统通知正计时使用开始时间，倒计时使用结束时间。更新车站时沿用原值，暂停后恢复时重新校准。 */
internal data class JourneyNotificationClock(
    val seconds: Int,
    val countUp: Boolean,
    val paused: Boolean,
    val anchorMillis: Long,
) {
    companion object {
        fun from(
            seconds: Int,
            countUp: Boolean,
            paused: Boolean,
            nowMillis: Long,
            previous: JourneyNotificationClock? = null,
        ): JourneyNotificationClock {
            val durationMillis = seconds * 1000L
            val expected = if (countUp) nowMillis - durationMillis else nowMillis + durationMillis
            val anchor = previous?.takeIf {
                !it.paused && !paused && it.countUp == countUp && abs(it.anchorMillis - expected) <= 2_000L
            }?.anchorMillis ?: expected
            return JourneyNotificationClock(seconds, countUp, paused, anchor)
        }
    }
}

/** 起终点使用专用图标，中途站与列车共用按区间里程计算的坐标。 */
internal class LiveRoute(path: PathResult? = null) {
    companion object {
        private const val MAX_POINTS = 4
        const val LENGTH = 10_000
    }

    val stations = path?.path.orEmpty()
    private val positions: IntArray
    val points: List<Int>

    init {
        val sections = stations.lastIndex.coerceAtLeast(1)
        val distances = DoubleArray(sections) { index ->
            path?.edges?.getOrNull(index)?.distanceKm?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        }
        // 旧行程可能只存了总里程，将未分配的里程留给缺失的区间。
        val missing = distances.count { it == 0.0 }
        if (missing > 0) {
            val known = distances.sum()
            val unassigned = (path?.totalDistanceKm ?: 0.0) - known
            val estimate = when {
                unassigned.isFinite() && unassigned > 0.0 -> unassigned / missing
                known > 0.0 -> known / (sections - missing)
                else -> 1.0
            }
            for (i in distances.indices) if (distances[i] == 0.0) distances[i] = estimate
        }

        val total = distances.sum()
        positions = IntArray(sections + 1)
        var travelled = 0.0
        for (i in distances.indices) {
            travelled += distances[i]
            positions[i + 1] = (travelled / total * LENGTH).roundToInt()
        }
        points = intermediateStops()
    }

    // 系统只绘制前四个点。每次选离现有标记最远的真实站，避免相邻站挤在一起。
    private fun intermediateStops(): List<Int> {
        val stops = positions.filter { it in 1 until LENGTH }.distinct()
        if (stops.size <= MAX_POINTS) return stops
        val selected = mutableListOf(0, LENGTH)
        repeat(MAX_POINTS) {
            selected += stops.maxBy { stop -> selected.minOf { abs(it - stop) } }
        }
        return selected.drop(2).sorted()
    }

    fun position(segment: Int, fraction: Float): Int {
        if (segment < 0) return 0
        if (segment >= positions.lastIndex) return LENGTH
        val start = positions[segment]
        val end = positions[segment + 1]
        return start + ((end - start) * fraction.coerceIn(0f, 1f)).roundToInt()
    }
}

internal fun formatLiveCountdown(seconds: Int): String {
    val time = seconds.coerceAtLeast(0)
    val minutes = time / 60 % 60
    val suffix = String.format(Locale.ROOT, "%02d:%02d", minutes, time % 60)
    return if (time < 3600) suffix else "${time / 3600}:$suffix"
}

/** 标题留给倒计时，站点和时速放在展开后的正文。 */
internal fun liveJourneyDetails(
    destination: String,
    next: String,
    speed: Int,
    stoppedAt: String?,
    announcement: String?,
    paused: Boolean,
): String {
    if (paused) return "已暂停"
    val via = next.isNotBlank() && next != destination
    if (stoppedAt != null) {
        return if (via) "停靠 $stoppedAt · 下一站 $next" else "停靠 $stoppedAt"
    }
    val status = when {
        announcement != null -> if (via) announcement else "即将到站"
        via -> "下一站 $next"
        else -> "行驶中"
    }
    return if (speed > 0) "$status · $speed km/h" else status
}
