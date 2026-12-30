package com.hsr.railfocus.ui.components.weather

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import kotlinx.coroutines.isActive

internal val LocalWeatherPaused = compositionLocalOf { false }

private data class WeatherRenderKey(
    val condition: WeatherCondition,
    val isNight: Boolean,
    val isDarkSurface: Boolean,
)

/** 在地图和前景控件之间绘制天气。专注时在底部卡片前柔和淡出。 */
@Composable
fun WeatherAnimationOverlay(
    condition: WeatherCondition?,
    modifier: Modifier = Modifier,
    isNight: Boolean = com.hsr.railfocus.domain.model.isNightNow(),
    boundedToMap: Boolean = false,
    visible: Boolean = true,
) {
    // 弹窗出现时直接撤下整层，不能让上一帧的天气跟随 Crossfade 留在遮罩里。
    if (!visible || LocalReduceMotion.current) return
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val weather = condition?.takeUnless { it == WeatherCondition.UNKNOWN }?.let {
        WeatherRenderKey(it, isNight, isDarkSurface)
    }
    val layer = if (boundedToMap) {
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val fade = Brush.verticalGradient(
                    0f to Color.Black,
                    0.54f to Color.Black,
                    0.72f to Color.Transparent,
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(fade, blendMode = BlendMode.DstIn)
                }
            }
    } else {
        modifier
    }

    // 地图可见时，天气变化（包括关闭和未知）仍平滑过渡。
    Crossfade(
        targetState = weather,
        modifier = layer,
        animationSpec = tween(durationMillis = if (weather == null) 240 else 680),
        label = "weather_crossfade",
    ) { state ->
        if (state != null) {
            WeatherContent(state.condition, state.isNight, state.isDarkSurface)
        }
    }
}

/**
 * 统一的慢速大气时钟（默认 ~24fps 节流）。
 * 返回的 [State] 仅在 Canvas 的 Draw 阶段读取，避免每帧触发 Compose 重组。
 */
@Composable
internal fun rememberAtmosphericTime(targetFps: Int = 24): State<Float> {
    val timeState = remember { mutableFloatStateOf(0f) }
    // 子页面收起时会逐渐露出底下的卡面，保留原帧比重建一层天气更自然。
    if (LocalWeatherPaused.current) return timeState
    val lifecycleOwner = LocalLifecycleOwner.current
    val frameIntervalNanos = remember(targetFps) { 1_000_000_000L / targetFps.coerceAtLeast(1) }

    LaunchedEffect(lifecycleOwner, frameIntervalNanos) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastFrameNanos = 0L
            var accumNanos = 0L
            var elapsedNanos = 0L
            while (isActive) {
                withFrameNanos { nowNanos ->
                    if (lastFrameNanos == 0L) {
                        lastFrameNanos = nowNanos
                        return@withFrameNanos
                    }
                    val dt = (nowNanos - lastFrameNanos).coerceAtMost(100_000_000L)
                    lastFrameNanos = nowNanos
                    accumNanos += dt
                    elapsedNanos += dt
                    if (accumNanos >= frameIntervalNanos) {
                        timeState.floatValue += elapsedNanos / 1_000_000_000f
                        elapsedNanos = 0L
                        accumNanos %= frameIntervalNanos
                    }
                }
            }
        }
    }
    return timeState
}

@Composable
private fun WeatherContent(
    condition: WeatherCondition,
    isNight: Boolean,
    isDarkSurface: Boolean,
) {
    when (condition) {
        WeatherCondition.CLEAR,
        WeatherCondition.CLOUDY,
        WeatherCondition.OVERCAST -> SkyCanvas(condition, isNight, isDarkSurface)

        WeatherCondition.LIGHT_RAIN,
        WeatherCondition.MODERATE_RAIN,
        WeatherCondition.HEAVY_RAIN,
        WeatherCondition.STORM_RAIN,
        WeatherCondition.THUNDER_SHOWER -> RainCanvas(condition, isDarkSurface)

        WeatherCondition.SLEET -> {
            RainCanvas(condition, isDarkSurface)
            SnowCanvas(condition, isDarkSurface)
        }

        WeatherCondition.LIGHT_SNOW,
        WeatherCondition.MODERATE_SNOW,
        WeatherCondition.HEAVY_SNOW,
        WeatherCondition.STORM_SNOW -> SnowCanvas(condition, isDarkSurface)

        WeatherCondition.LIGHT_FOG,
        WeatherCondition.MODERATE_FOG,
        WeatherCondition.HEAVY_FOG,
        WeatherCondition.LIGHT_HAZE,
        WeatherCondition.MODERATE_HAZE,
        WeatherCondition.HEAVY_HAZE,
        WeatherCondition.DUST,
        WeatherCondition.SAND -> MistAndDustCanvas(condition, isDarkSurface)

        WeatherCondition.UNKNOWN -> Unit
    }
}
