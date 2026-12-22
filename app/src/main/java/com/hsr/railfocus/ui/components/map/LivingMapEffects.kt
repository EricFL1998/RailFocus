package com.hsr.railfocus.ui.components.map

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import java.time.LocalTime

/**
 * 活地图效果层：昼夜天光色温 + 当前站呼吸环。
 * 叠加在 MapLibreView 上方，由 Compose 驱动，不占用地图线程。
 */
@Composable
fun LivingMapEffects(
    currentStationScreenPos: Offset?,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    Box(modifier = modifier.fillMaxSize()) {
        // 1. 柔和渐变昼夜色温层（自动适配深色地图，避免深色模式二次压暗）
        DayNightTintOverlay()

        // 2. 当前站呼吸环（仅在未开启减弱动效且有屏幕坐标时渲染）
        if (currentStationScreenPos != null && !reduceMotion) {
            StationBreathingRing(currentStationScreenPos)
        }
    }
}

/** 昼夜色温：随真实时间柔和渐变着色，自动兼容浅色纸感地图与深色夜间地图 */
@Composable
private fun DayNightTintOverlay() {
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val lifecycleOwner = LocalLifecycleOwner.current
    val hour by produceState(initialValue = LocalTime.now().hour, key1 = lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = LocalTime.now().hour
                delay(60_000L)
            }
        }
    }

    val (topColor, bottomColor) = when (hour) {
        in 5..7 -> {
            // 清晨：天际微暖晨曦，向下方平滑消融
            val a = if (isDarkTheme) 0.055f else 0.095f
            Color(0xFFFFB877).copy(alpha = a) to Color(0xFFFFD8A8).copy(alpha = a * 0.25f)
        }
        in 8..16 -> Color.Transparent to Color.Transparent
        in 17..19 -> {
            // 黄昏：落日余晖柔和过渡
            val a = if (isDarkTheme) 0.075f else 0.125f
            Color(0xFFFF7A3D).copy(alpha = a) to Color(0xFFFFB74D).copy(alpha = a * 0.30f)
        }
        else -> {
            // 深夜：深色地图本身已是夜色，仅叠加微弱星蓝顶晕以免压暗路线；浅色地图给予静谧夜幕色温
            val a = if (isDarkTheme) 0.065f else 0.16f
            Color(0xFF0A1B3A).copy(alpha = a) to Color(0xFF102A54).copy(alpha = a * 0.45f)
        }
    }

    if (topColor.alpha > 0f) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(topColor, bottomColor, Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.78f,
                ),
                size = size,
            )
        }
    }
}

/** 当前站呼吸环：24dp -> 44dp 柔和扩散 */
@Composable
private fun StationBreathingRing(center: Offset) {
    val infiniteTransition = rememberInfiniteTransition(label = "station_breath")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "breath",
    )
    val primary = MaterialTheme.colorScheme.primary
    Canvas(modifier = Modifier.fillMaxSize()) {
        val radius = 24.dp.toPx() + progress * 20.dp.toPx()
        val alpha = (1f - progress) * 0.35f
        drawCircle(
            color = primary.copy(alpha = alpha),
            radius = radius,
            center = center,
        )
    }
}
