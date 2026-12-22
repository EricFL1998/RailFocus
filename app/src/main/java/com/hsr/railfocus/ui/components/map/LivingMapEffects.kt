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
import com.hsr.railfocus.util.SolarPhase
import com.hsr.railfocus.util.SolarTimeCalculator
import kotlinx.coroutines.delay

/**
 * 活地图效果层：基于当地真实日出/日落的昼夜天光色温 + 当前站呼吸环。
 * 叠加在 MapLibreView 上方，由 Compose 驱动，不占用地图线程。
 */
@Composable
fun LivingMapEffects(
    currentStationScreenPos: Offset?,
    modifier: Modifier = Modifier,
    lat: Double = SolarTimeCalculator.DEFAULT_LAT,
    lng: Double = SolarTimeCalculator.DEFAULT_LNG,
) {
    val reduceMotion = LocalReduceMotion.current
    Box(modifier = modifier.fillMaxSize()) {
        // 1. 柔和渐变昼夜色温层（结合当地日出日落，自动适配深色地图）
        DayNightTintOverlay(lat = lat, lng = lng)

        // 2. 当前站呼吸环（仅在未开启减弱动效且有屏幕坐标时渲染）
        if (currentStationScreenPos != null && !reduceMotion) {
            StationBreathingRing(currentStationScreenPos)
        }
    }
}

/** 昼夜色温：随当地天文日出日落柔和渐变着色，兼容浅色纸感地图与深色夜间地图 */
@Composable
private fun DayNightTintOverlay(
    lat: Double,
    lng: Double,
) {
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val lifecycleOwner = LocalLifecycleOwner.current
    val phase by produceState(
        initialValue = SolarTimeCalculator.solarPhase(lat, lng),
        key1 = lifecycleOwner,
        key2 = lat to lng,
    ) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = SolarTimeCalculator.solarPhase(lat, lng)
                delay(60_000L)
            }
        }
    }

    val (topColor, bottomColor) = when (phase) {
        SolarPhase.DAWN -> {
            val a = if (isDarkTheme) 0.055f else 0.095f
            Color(0xFFFFB877).copy(alpha = a) to Color(0xFFFFD8A8).copy(alpha = a * 0.25f)
        }
        SolarPhase.DAY -> Color.Transparent to Color.Transparent
        SolarPhase.DUSK -> {
            val a = if (isDarkTheme) 0.075f else 0.125f
            Color(0xFFFF7A3D).copy(alpha = a) to Color(0xFFFFB74D).copy(alpha = a * 0.30f)
        }
        SolarPhase.NIGHT -> {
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
