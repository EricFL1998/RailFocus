package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.WindowLandscape
import com.hsr.railfocus.domain.model.WindowLandscape.MOUNTAINS
import com.hsr.railfocus.domain.model.WindowLandscape.TUNNEL
import kotlin.math.ceil
import kotlin.math.roundToInt

// 250 米一个采样点。300 km/h 时远景每秒移动 11.52 个车厢单位。
internal const val SAMPLE_WIDTH = 34.56f
internal const val PORTAL_SPEED = 12
internal const val PORTAL_FOOT = 150f
private const val OVERHANG = 4_800f

internal data class WindowPiece(
    val x: Float,
    val width: Float,
    val from: WindowLandscape,
    val to: WindowLandscape = from,
    val landmark: Boolean = false,
)

internal data class WindowPosition(val track: WindowTrack, val phase: Float)

internal fun FocusSessionUiState.windowRoute(): List<Station> {
    val stops = path?.path.orEmpty()
    if (stops.size > 1) return stops
    val (from, to) = windowLeg()
    if (!isJustGo) return listOfNotNull(from, to)
    return buildList {
        add(startStation)
        addAll(reachedStations)
        if (last().id != from.id && last().id != to?.id) add(from)
        if (to != null && last().id != to.id) add(to)
    }
}

/** 线路样本按途经站顺序相接，到站的末帧和出站的首帧使用同一坐标。 */
internal class WindowRoute(
    private val legs: List<Pair<Station, Station?>>,
    samples: List<List<WindowLandscape>>,
) {
    private val starts = samples.runningFold(0) { size, part -> size + part.size }
    private val track = WindowTrack(samples.flatten())

    fun position(state: FocusSessionUiState): WindowPosition? {
        val (from, to) = state.windowLeg()
        fun matches(leg: Pair<Station, Station?>) = leg.first.id == from.id && leg.second?.id == to?.id
        val index = when {
            state.isCompleted -> legs.lastIndex
            state.isDwelling -> state.lastStationIndex - 1
            else -> state.lastStationIndex
        }.takeIf { it in legs.indices && matches(legs[it]) } ?: legs.indexOfFirst(::matches)
        // 漫游延长路径时，等待新样本，保留旧位置。
        if (index < 0) return null
        val sample = starts[index] + (starts[index + 1] - starts[index]) * state.windowFraction()
        return WindowPosition(track, sample * SAMPLE_WIDTH / SCENERY_WIDTH)
    }
}

/**
 * 在行程坐标中排好整条风景带。每次换地貌都留出一段独立的画布，左右分别接上相邻地貌。
 * 地貌分界只跟中景走。远、近景在各自的区段内滚动，不能按各自速度另算分界。
 */
internal class WindowTrack(samples: List<WindowLandscape>) {
    private data class Run(val start: Int, val end: Int, val terrain: WindowLandscape)

    private val runs = buildList {
        var start = 0
        while (start < samples.size) {
            var end = start + 1
            while (end < samples.size && samples[end] == samples[start]) end++
            add(Run(start, end, samples[start]))
            start = end
        }
    }

    // 隧道是紧贴车窗的遮挡物。山体及地表在洞壁后继续滚动，进出两端都能看到洞外。
    private val open = runs.filter { it.terrain != TUNNEL }
    private val length = samples.size
    val strip = buildStrip()
    val landscapes = strip.mapTo(mutableSetOf()) { it.from }

    // 与窗外卷轴使用同一组里程样本，车厢的照明和区间提示随列车进入洞口。
    fun isTunnelAt(phase: Float): Boolean {
        if (runs.isEmpty() || !phase.isFinite()) return false
        val sample = (phase * SCENERY_WIDTH / SAMPLE_WIDTH).toInt().coerceIn(0, length - 1)
        val index = runs.binarySearch { run ->
            when {
                run.end <= sample -> -1
                run.start > sample -> 1
                else -> 0
            }
        }
        return runs.getOrNull(index)?.terrain == TUNNEL
    }

    /** 减弱动效时，同一片地貌只显示一帧，避免随计时器每秒跳动。 */
    fun stationaryPhase(phase: Float): Float {
        if (runs.isEmpty()) return 0f
        val sample = (phase * SCENERY_WIDTH / SAMPLE_WIDTH).toInt().coerceIn(0, length - 1)
        val run = runs.first { sample < it.end }
        return (run.start + run.end) * 0.5f * SAMPLE_WIDTH / SCENERY_WIDTH
    }

    private fun buildStrip() = buildList {
        val scale = SAMPLE_WIDTH * SceneryDepth.MIDDLE.speed
        var left = -OVERHANG
        var land = open.firstOrNull()?.terrain ?: MOUNTAINS
        for ((a, b) in open.zipWithNext()) {
            if (a.terrain == b.terrain) continue
            val center = (a.end + b.start) * 0.5f * scale
            // 缩短很短的山谷两侧的连接段，确保相邻画稿永不交叠。
            val half = minOf(JUNCTION_WIDTH / 2f, (a.end - a.start) * scale * 0.4f,
                (b.end - b.start) * scale * 0.4f)
            tiles(left, center - half, land)
            add(WindowPiece(center - half, 2f * half, land, b.terrain))
            left = center + half
            land = b.terrain
        }
        tiles(left, length * scale + OVERHANG, land, extendRight = true)
    }

    val passages: List<WindowPiece> = buildList {
        for ((i, run) in runs.withIndex()) {
            if (run.terrain != TUNNEL) continue
            val before = runs.getOrNull(i - 1)
            val after = runs.getOrNull(i + 1)
            // 拱脚对齐隧道起止里程，入口和出口使用同一块画稿的正反两面。
            val start = run.start * SAMPLE_WIDTH * PORTAL_SPEED - PORTAL_FOOT
            val end = run.end * SAMPLE_WIDTH * PORTAL_SPEED + PORTAL_FOOT
            if (before != null) add(WindowPiece(start, PORTAL_WIDTH, before.terrain, TUNNEL))
            tiles(
                if (before == null) -OVERHANG else start + PORTAL_WIDTH,
                if (after == null) end + OVERHANG else end - PORTAL_WIDTH,
                TUNNEL,
                extendRight = after == null,
            )
            if (after != null) add(WindowPiece(end - PORTAL_WIDTH, PORTAL_WIDTH, TUNNEL, after.terrain))
        }
    }

    private fun MutableList<WindowPiece>.tiles(
        left: Float, right: Float, terrain: WindowLandscape, extendRight: Boolean = false,
    ) {
        val extendLeft = left == -OVERHANG
        val count = if (extendLeft || extendRight) ceil((right - left) / SCENERY_WIDTH).toInt()
            else ((right - left) / SCENERY_WIDTH).roundToInt().coerceAtLeast(1)
        val width = if (extendLeft || extendRight) SCENERY_WIDTH else (right - left) / count
        val origin = if (extendLeft && !extendRight) right - width * count else left
        repeat(count) { index ->
            add(WindowPiece(origin + width * index, width, terrain, landmark = index % 2 == 0))
        }
    }
}
