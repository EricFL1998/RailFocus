package com.hsr.railfocus.ui.focus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import com.hsr.railfocus.domain.model.Station
import kotlin.math.abs
import kotlin.random.Random

/** +1 在车头前方，0 对齐站台，-1 已从车尾驶离。 */
internal data class CarriagePlatform(
    val name: String,
    val phase: Float,
    val signSeed: Int = name.hashCode(),
    val continuous: State<Float>? = null,
) {
    val signVisible: Boolean get() = name.isNotBlank() && abs(phase) < PLATFORM_CANOPY_REACH
}

// 雨棚和站牌比站台边缘稍晚出现。
internal const val PLATFORM_CANOPY_REACH = 0.84f

/** 同站同窗共享停车位置。两端略超出窗缘，仅让窗框压住边缘笔画。 */
internal fun signCenter(window: Float, textWidth: Float, seed: Int, windowIndex: Int): Float {
    val margin = textWidth / 2f - 1.2f
    val alignment = (Random(seed + windowIndex).nextFloat() * 1.6f - 0.3f).coerceIn(0f, 1f)
    return margin + (window - 2f * margin) * alignment
}

internal fun FocusSessionUiState.carriagePlatform(): CarriagePlatform? {
    if (isStopped) return null
    // 以行程、站序和站点确定随机种子，进站、停靠、发车及横竖屏切换均沿用同一块站牌。
    fun Station.platform(phase: Float, stopIndex: Int = lastStationIndex): CarriagePlatform {
        val seed = (sessionStartTimeMillis.hashCode() * 31 + stopIndex) * 31 + id.hashCode()
        return CarriagePlatform(displayName.ifBlank { name }, phase, seed)
    }
    // 停靠时计时器可能已切换到下一区间，也可能还没有生成下一站。
    if (isDwelling) return (currentStation ?: reachedStations.lastOrNull())?.platform(0f)
    if (isCompleted || (!isJustGo && nextStation == null && overallProgress >= 1f)) {
        return endStation.platform(0f)
    }
    if (!legDistanceKm.isFinite() || legDistanceKm <= 0f || !legProgress.isFinite()) return null

    // 每端最多使用区间的 35%，短途也会有一段开阔窗景。
    val window = minOf(2.4f / legDistanceKm, 0.35f)
    val progress = legProgress.coerceIn(0f, 1f)
    return if (progress < 0.5f) {
        (currentStation ?: startStation).platform(-(progress / window).coerceAtMost(1f))
    } else {
        val destination = nextStation ?: if (isJustGo) return null else endStation
        destination.platform(((1f - progress) / window).coerceAtMost(1f), lastStationIndex + 1)
    }
}

// 区间进度按时间线性推进。位移按时间的平方变化，进站末端和发车起点的速度均为零。
internal fun platformOffset(phase: Float): Float = phase * abs(phase)

@Composable
internal fun rememberPlatformPhase(
    station: CarriagePlatform,
    isRunning: Boolean,
    reduceMotion: Boolean,
): State<Float> {
    if (station.continuous != null && !reduceMotion) return station.continuous
    val target = when {
        !reduceMotion -> station.phase
        abs(station.phase) <= 0.5f -> 0f
        else -> 1f
    }
    val phase = remember(station.signSeed) { Animatable(target) }
    LaunchedEffect(phase, target, isRunning, reduceMotion) {
        when {
            reduceMotion || target == 0f -> phase.snapTo(target)
            // 末段补齐减速，迟到的定位更新也不让整座候车厅突然出现在窗前。
            isRunning && abs(target - phase.value) > 0.35f -> phase.animateTo(target, tween(360, easing = LinearEasing))
            // 暂停取消进行中的插值，恢复时从原位置接续。计时器每秒报告一次位置。
            isRunning -> phase.animateTo(target, tween(1_000, easing = LinearEasing))
        }
    }
    return phase.asState()
}
