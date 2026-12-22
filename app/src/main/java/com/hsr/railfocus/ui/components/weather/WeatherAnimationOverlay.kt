package com.hsr.railfocus.ui.components.weather

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val MAP_BOUND_FADE_COLORS = listOf(
    Color.Black,
    Color.Black,
    Color.Transparent,
)

private data class WeatherRenderKey(
    val condition: WeatherCondition,
    val isNight: Boolean,
    val isDarkSurface: Boolean,
)

/**
 * 全局电影级动态天气与大气渲染系统。
 * - 自动尊重 [LocalReduceMotion]（移除动画/省电模式）与 Lifecycle 后台暂停；
 * - 天气切换与昼夜交替采用平滑 [Crossfade] 过渡，杜绝硬切闪烁；
 * - 全部天气均内置浅色纸感地图与深色/夜间地图双套色彩与对比度校准；
 * - [boundedToMap] = true 时在屏幕下方 38% 柔和淡出，确保专注卡片与数字清晰可读。
 */
@Composable
fun WeatherAnimationOverlay(
    condition: WeatherCondition?,
    modifier: Modifier = Modifier,
    isNight: Boolean = com.hsr.railfocus.domain.model.isNightNow(),
    /** 专注页：true 时只画在地图区（上 62%），底部渐变淡出，不压 UI */
    boundedToMap: Boolean = false,
) {
    val reduceMotion = LocalReduceMotion.current
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val isVisible = !reduceMotion && condition != null && condition != WeatherCondition.UNKNOWN

    val boundedModifier = if (boundedToMap) {
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to MAP_BOUND_FADE_COLORS[0],
                        0.56f to MAP_BOUND_FADE_COLORS[1],
                        0.74f to MAP_BOUND_FADE_COLORS[2],
                        startY = 0f,
                        endY = size.height,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
    } else {
        modifier
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(tween(520)),
        exit = fadeOut(tween(280)),
        modifier = boundedModifier,
    ) {
        condition?.let { activeCondition ->
            Crossfade(
                targetState = WeatherRenderKey(
                    condition = activeCondition,
                    isNight = isNight,
                    isDarkSurface = isDarkSurface,
                ),
                animationSpec = tween(durationMillis = 750),
                label = "weather_crossfade",
            ) { state ->
                WeatherContent(
                    condition = state.condition,
                    isNight = state.isNight,
                    isDarkSurface = state.isDarkSurface,
                    boundedToMap = boundedToMap,
                )
            }
        }
    }
}

/**
 * 统一的慢速大气时钟（默认 ~24fps 节流）。
 * 返回的 [State] 仅在 Canvas 的 Draw 阶段读取，避免每帧触发 Compose 重组。
 */
@Composable
private fun rememberAtmosphericTime(targetFps: Int = 24): State<Float> {
    val timeState = remember { mutableFloatStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val frameIntervalNanos = remember(targetFps) { 1_000_000_000L / targetFps.coerceAtLeast(1) }

    LaunchedEffect(lifecycleOwner, frameIntervalNanos) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastFrameNanos = 0L
            var accumNanos = 0L
            while (isActive) {
                withFrameNanos { nowNanos ->
                    if (lastFrameNanos == 0L) {
                        lastFrameNanos = nowNanos
                        return@withFrameNanos
                    }
                    val dt = (nowNanos - lastFrameNanos).coerceAtMost(100_000_000L)
                    lastFrameNanos = nowNanos
                    accumNanos += dt
                    if (accumNanos >= frameIntervalNanos) {
                        timeState.floatValue += accumNanos / 1_000_000_000f
                        accumNanos = 0L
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
    boundedToMap: Boolean,
) {
    // 夜间或深色主题下，雨/雪/云/阴/雾/沙尘均采用深色背景友好调色板
    val isDarkBackdrop = isNight || isDarkSurface

    when (condition) {
        WeatherCondition.CLEAR -> {
            if (isNight) {
                CinematicMoonlightCanvas(isDarkSurface = isDarkSurface)
            } else {
                CinematicSunbeamCanvas(isDarkSurface = isDarkSurface)
            }
        }

        WeatherCondition.CLOUDY -> {
            CinematicCloudyCanvas(
                isNight = isNight,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.OVERCAST -> {
            CinematicOvercastAtmosphereCanvas(isDarkBackdrop = isDarkBackdrop)
        }

        WeatherCondition.LIGHT_RAIN -> {
            // 小雨：细雨连绵轻柔，细短银线与微弱地面水波
            CinematicRainCanvas(
                densityMultiplier = 0.72f,
                speedMultiplier = 0.86f,
                lengthMultiplier = 0.78f,
                strokeMultiplier = 0.88f,
                splashRate = 0.14f,
                atmosphereAlpha = 0.09f,
                squallAlpha = 0f,
                windBaseSlope = -0.09f,
                windVariation = 0.025f,
                isDarkBackdrop = isDarkBackdrop,
                boundedToMap = boundedToMap,
            )
        }

        WeatherCondition.MODERATE_RAIN -> {
            // 中雨：标准连绵斜织雨幕，清晰同心涟漪
            CinematicRainCanvas(
                densityMultiplier = 1.38f,
                speedMultiplier = 1.12f,
                lengthMultiplier = 1.05f,
                strokeMultiplier = 1.0f,
                splashRate = 0.30f,
                atmosphereAlpha = 0.16f,
                squallAlpha = 0.04f,
                windBaseSlope = -0.15f,
                windVariation = 0.04f,
                isDarkBackdrop = isDarkBackdrop,
                boundedToMap = boundedToMap,
            )
        }

        WeatherCondition.HEAVY_RAIN -> {
            // 大雨：倾盆急促雨帘 + 飘拂雨雾 + 明显低气压天幕
            CinematicRainCanvas(
                densityMultiplier = 2.00f,
                speedMultiplier = 1.32f,
                lengthMultiplier = 1.32f,
                strokeMultiplier = 1.18f,
                splashRate = 0.48f,
                atmosphereAlpha = 0.24f,
                squallAlpha = 0.08f,
                windBaseSlope = -0.20f,
                windVariation = 0.06f,
                isDarkBackdrop = isDarkBackdrop,
                boundedToMap = boundedToMap,
            )
        }

        WeatherCondition.STORM_RAIN -> {
            // 暴雨：密织狂暴长雨帘 + 强风雨雾幕墙 + 深沉气压天幕
            CinematicRainCanvas(
                densityMultiplier = 2.65f,
                speedMultiplier = 1.52f,
                lengthMultiplier = 1.60f,
                strokeMultiplier = 1.32f,
                splashRate = 0.62f,
                atmosphereAlpha = 0.32f,
                squallAlpha = 0.13f,
                windBaseSlope = -0.26f,
                windVariation = 0.085f,
                isDarkBackdrop = isDarkBackdrop,
                boundedToMap = boundedToMap,
            )
        }

        WeatherCondition.THUNDER_SHOWER -> {
            // 雷阵雨：大暴雨雨势 + 高空分叉远雷闪电与同步云层辉光
            CinematicRainCanvas(
                densityMultiplier = 2.25f,
                speedMultiplier = 1.42f,
                lengthMultiplier = 1.46f,
                strokeMultiplier = 1.26f,
                splashRate = 0.54f,
                atmosphereAlpha = 0.28f,
                squallAlpha = 0.10f,
                windBaseSlope = -0.22f,
                windVariation = 0.075f,
                enableLightning = true,
                isDarkBackdrop = isDarkBackdrop,
                boundedToMap = boundedToMap,
            )
        }

        WeatherCondition.LIGHT_SNOW -> {
            // 小雪：轻柔微晶粉雪，细细漫舞
            CinematicSnowCanvas(
                flakeMultiplier = 0.72f,
                speedMultiplier = 0.82f,
                windDriftDp = 8f,
                atmosphereAlpha = 0.07f,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.MODERATE_SNOW -> {
            // 中雪：细密雪花与前景晶莹六角星雪，轻盈连绵
            CinematicSnowCanvas(
                flakeMultiplier = 1.05f,
                speedMultiplier = 1.0f,
                windDriftDp = 18f,
                atmosphereAlpha = 0.11f,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.HEAVY_SNOW -> {
            // 大雪：密集飞雪斜洒，天地银装
            CinematicSnowCanvas(
                flakeMultiplier = 1.48f,
                speedMultiplier = 1.24f,
                windDriftDp = 34f,
                atmosphereAlpha = 0.15f,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.STORM_SNOW -> {
            // 暴雪：疾风骤雪，斜向狂舞漫卷
            CinematicSnowCanvas(
                flakeMultiplier = 1.90f,
                speedMultiplier = 1.46f,
                windDriftDp = 64f,
                atmosphereAlpha = 0.20f,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.SLEET -> {
            // 雨夹雪：冷雨与湿雪协同渲染（仅雨层负责天幕渐变，避免双重叠压）
            CinematicRainCanvas(
                densityMultiplier = 0.78f,
                speedMultiplier = 0.96f,
                lengthMultiplier = 0.86f,
                strokeMultiplier = 0.92f,
                splashRate = 0.18f,
                atmosphereAlpha = 0.14f,
                squallAlpha = 0.03f,
                windBaseSlope = -0.14f,
                windVariation = 0.035f,
                enableAtmosphere = true,
                isDarkBackdrop = isDarkBackdrop,
                boundedToMap = boundedToMap,
                icyPalette = true,
            )
            CinematicSnowCanvas(
                flakeMultiplier = 0.62f,
                speedMultiplier = 0.92f,
                windDriftDp = 26f,
                atmosphereAlpha = 0f,
                enableAtmosphere = false,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.LIGHT_FOG -> {
            CinematicMistCanvas(
                ribbonAlpha = 0.24f,
                ambientAlpha = 0.07f,
                isHaze = false,
                intensity = 0.45f,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.MODERATE_FOG -> {
            CinematicMistCanvas(
                ribbonAlpha = 0.40f,
                ambientAlpha = 0.14f,
                isHaze = false,
                intensity = 0.72f,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.HEAVY_FOG -> {
            CinematicMistCanvas(
                ribbonAlpha = 0.56f,
                ambientAlpha = 0.22f,
                isHaze = false,
                intensity = 1.0f,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.LIGHT_HAZE -> {
            CinematicMistCanvas(
                ribbonAlpha = 0.22f,
                ambientAlpha = 0.08f,
                isHaze = true,
                intensity = 0.45f,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.MODERATE_HAZE -> {
            CinematicMistCanvas(
                ribbonAlpha = 0.36f,
                ambientAlpha = 0.15f,
                isHaze = true,
                intensity = 0.72f,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.HEAVY_HAZE -> {
            CinematicMistCanvas(
                ribbonAlpha = 0.50f,
                ambientAlpha = 0.22f,
                isHaze = true,
                intensity = 1.0f,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.DUST -> {
            CinematicSandstormCanvas(
                isDust = true,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.SAND -> {
            CinematicSandstormCanvas(
                isDust = false,
                isDarkBackdrop = isDarkBackdrop,
            )
        }

        WeatherCondition.UNKNOWN -> Unit
    }
}

/* ========================================================================= */
/*                     1. 电影级雨天与雷阵雨粒子渲染系统                     */
/* ========================================================================= */

private class RainDrop(
    var x: Float,
    var y: Float,
    val initXFrac: Float,
    val initYFrac: Float,
    val length: Float,
    val speed: Float,
    val strokeWidth: Float,
    val alpha: Float,
    val layer: Int,
    val angleJitter: Float,
)

private class RainSplash(
    var x: Float = 0f,
    var y: Float = 0f,
    var progress: Float = 1f,
    var maxRadius: Float = 16f,
    var peakAlpha: Float = 0.45f,
    var active: Boolean = false,
)

private class RainSimState(
    var viewportInitialized: Boolean = false,
    var splashCooldown: Float = 0f,
    var globalTimeSeconds: Float = 0f,
    var lightningAlpha: Float = 0f,
)

private class SimpleSimState(
    var viewportInitialized: Boolean = false,
    var elapsedSeconds: Float = 0f,
)
private class LightningBoltState {
    var originXFrac: Float = 0.72f
    val mainPointsX = FloatArray(8)
    val mainPointsY = FloatArray(8)
    val forkStartIndex = IntArray(2)
    val forkEndX = FloatArray(2)
    val forkEndY = FloatArray(2)
    val mainPath = Path()
    val forkPath = Path()

    fun regenerate(rnd: Random) {
        originXFrac = 0.18f + rnd.nextFloat() * 0.64f
        var cx = originXFrac
        var cy = -0.02f
        mainPointsX[0] = cx
        mainPointsY[0] = cy
        val totalDepth = 0.26f + rnd.nextFloat() * 0.16f
        val stepY = totalDepth / 7f
        for (i in 1..7) {
            cx += (rnd.nextFloat() - 0.5f) * 0.085f
            cy += stepY * (0.75f + rnd.nextFloat() * 0.5f)
            mainPointsX[i] = cx.coerceIn(0.06f, 0.94f)
            mainPointsY[i] = cy
        }
        // 生成 2 道细腻侧枝电弧
        forkStartIndex[0] = 2 + rnd.nextInt(2)
        val dir0 = if (rnd.nextBoolean()) 1f else -1f
        forkEndX[0] = (mainPointsX[forkStartIndex[0]] + dir0 * (0.06f + rnd.nextFloat() * 0.07f)).coerceIn(0.05f, 0.95f)
        forkEndY[0] = mainPointsY[forkStartIndex[0]] + 0.07f + rnd.nextFloat() * 0.06f

        forkStartIndex[1] = 4 + rnd.nextInt(2)
        val dir1 = -dir0
        forkEndX[1] = (mainPointsX[forkStartIndex[1]] + dir1 * (0.045f + rnd.nextFloat() * 0.06f)).coerceIn(0.05f, 0.95f)
        forkEndY[1] = mainPointsY[forkStartIndex[1]] + 0.055f + rnd.nextFloat() * 0.05f
    }

    fun buildPaths(w: Float, h: Float) {
        mainPath.reset()
        mainPath.moveTo(mainPointsX[0] * w, mainPointsY[0] * h)
        for (i in 1..7) {
            mainPath.lineTo(mainPointsX[i] * w, mainPointsY[i] * h)
        }
        forkPath.reset()
        for (f in 0..1) {
            val idx = forkStartIndex[f]
            val sx = mainPointsX[idx] * w
            val sy = mainPointsY[idx] * h
            val ex = forkEndX[f] * w
            val ey = forkEndY[f] * h
            val mx = (sx + ex) * 0.5f + (ey - sy) * 0.12f
            val my = (sy + ey) * 0.5f
            forkPath.moveTo(sx, sy)
            forkPath.lineTo(mx, my)
            forkPath.lineTo(ex, ey)
        }
    }
}

@Composable
private fun CinematicRainCanvas(
    densityMultiplier: Float = 1.0f,
    speedMultiplier: Float = 1.0f,
    lengthMultiplier: Float = 1.0f,
    strokeMultiplier: Float = 1.0f,
    splashRate: Float = 0.25f,
    atmosphereAlpha: Float = 0.16f,
    squallAlpha: Float = 0f,
    windBaseSlope: Float = -0.16f,
    windVariation: Float = 0.04f,
    enableLightning: Boolean = false,
    enableAtmosphere: Boolean = true,
    isDarkBackdrop: Boolean = false,
    boundedToMap: Boolean = false,
    icyPalette: Boolean = false,
) {
    val density = LocalDensity.current
    val bgCount = (34 * densityMultiplier).toInt().coerceAtLeast(10)
    val midCount = (26 * densityMultiplier).toInt().coerceAtLeast(8)
    val fgCount = (9 * densityMultiplier).toInt().coerceAtLeast(3)
    val totalDrops = bgCount + midCount + fgCount

    val drops = remember(densityMultiplier, speedMultiplier, lengthMultiplier, strokeMultiplier, density.density) {
        val rnd = Random(1013 + (densityMultiplier * 100).toInt())
        val list = ArrayList<RainDrop>(totalDrops)
        var dropIndex = 0

        fun createDrop(
            layer: Int,
            lengthMin: Float,
            lengthMax: Float,
            speedMin: Float,
            speedMax: Float,
            strokeWidth: Float,
            alphaBase: Float,
            alphaSpread: Float,
        ): RainDrop {
            // 分层均匀打散初始水平位置，确保任意屏幕宽度下均无条纹聚团
            val stratFrac = (dropIndex.toFloat() / totalDrops.coerceAtLeast(1))
            val jitterFrac = (rnd.nextFloat() - 0.5f) * 0.09f
            dropIndex++

            return RainDrop(
                x = -1f,
                y = -1f,
                initXFrac = stratFrac + jitterFrac,
                initYFrac = rnd.nextFloat() * 1.35f - 0.25f,
                length = (rnd.nextFloat() * (lengthMax - lengthMin) + lengthMin) * lengthMultiplier * density.density,
                speed = (rnd.nextFloat() * (speedMax - speedMin) + speedMin) * speedMultiplier * density.density,
                strokeWidth = strokeWidth * strokeMultiplier * density.density,
                alpha = rnd.nextFloat() * alphaSpread + alphaBase,
                layer = layer,
                angleJitter = (rnd.nextFloat() - 0.5f) * 0.024f,
            )
        }

        repeat(bgCount) { list.add(createDrop(0, 12f, 22f, 680f, 1280f, 0.72f, 0.22f, 0.16f)) }
        repeat(midCount) { list.add(createDrop(1, 18f, 36f, 840f, 1780f, 1.12f, 0.38f, 0.24f)) }
        repeat(fgCount) { list.add(createDrop(2, 26f, 52f, 1020f, 2380f, 1.58f, 0.56f, 0.26f)) }
        list.shuffle(rnd)
        list
    }

    val splashes = remember { List(16) { RainSplash() } }
    val lightningBolt = remember { LightningBoltState() }
    val simRandom = remember { Random(314159) }
    val simState = remember(drops) { RainSimState() }

    var frameTicker by remember { mutableLongStateOf(0L) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val splashOuterStroke = remember(density.density) { Stroke(width = 1.5f * density.density) }
    val splashInnerStroke = remember(density.density) { Stroke(width = 1.0f * density.density) }
    val boltHaloStroke = remember(density.density) {
        Stroke(width = 7.5f * density.density, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    val boltMidStroke = remember(density.density) {
        Stroke(width = 2.8f * density.density, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    val boltCoreStroke = remember(density.density) {
        Stroke(width = 1.15f * density.density, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    val forkCoreStroke = remember(density.density) {
        Stroke(width = 0.85f * density.density, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }

    LaunchedEffect(lifecycleOwner, drops, enableLightning, windBaseSlope, windVariation) {
        var nextLightningNanos = System.nanoTime() + simRandom.nextLong(5_500_000_000L, 11_000_000_000L)
        var boltGeneratedForStrike = false
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastFrameNanos = 0L
            while (isActive) {
                withFrameNanos { nowNanos ->
                    if (lastFrameNanos == 0L) {
                        lastFrameNanos = nowNanos
                        return@withFrameNanos
                    }
                    val deltaSeconds = ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastFrameNanos = nowNanos
                    simState.globalTimeSeconds += deltaSeconds
                    simState.splashCooldown = (simState.splashCooldown - deltaSeconds).coerceAtLeast(0f)

                    val windSlope = windBaseSlope +
                        sin(simState.globalTimeSeconds * 0.45f) * windVariation +
                        sin(simState.globalTimeSeconds * 1.15f) * windVariation * 0.35f

                    if (simState.viewportInitialized) {
                        for (d in drops) {
                            d.y += d.speed * deltaSeconds
                            d.x += (d.speed * (windSlope + d.angleJitter)) * deltaSeconds
                        }
                    }

                    for (s in splashes) {
                        if (s.active) {
                            s.progress += deltaSeconds * 2.15f
                            if (s.progress >= 1f) {
                                s.active = false
                            }
                        }
                    }

                    if (enableLightning) {
                        if (nowNanos > nextLightningNanos) {
                            if (!boltGeneratedForStrike) {
                                lightningBolt.regenerate(simRandom)
                                boltGeneratedForStrike = true
                            }
                            val elapsed = (nowNanos - nextLightningNanos) / 1_000_000L
                            simState.lightningAlpha = when {
                                elapsed < 45L -> 0.24f
                                elapsed < 95L -> 0.06f
                                elapsed < 185L -> 0.44f
                                elapsed < 360L -> 0.26f * (1f - (elapsed - 185L) / 175f)
                                else -> {
                                    nextLightningNanos = nowNanos + simRandom.nextLong(7_500_000_000L, 15_500_000_000L)
                                    boltGeneratedForStrike = false
                                    0f
                                }
                            }
                        } else {
                            simState.lightningAlpha = 0f
                        }
                    } else {
                        simState.lightningAlpha = 0f
                    }

                    frameTicker = nowNanos
                }
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        if (frameTicker < 0) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 首次拿到真实视口尺寸后，按百分比均匀铺开所有雨滴
        if (!simState.viewportInitialized) {
            val windMargin = (h * abs(windBaseSlope)).coerceAtLeast(160f)
            for (d in drops) {
                d.x = d.initXFrac * (w + windMargin * 1.4f) - windMargin * 0.3f
                d.y = d.initYFrac * h
            }
            simState.viewportInitialized = true
        }

        val dpx = density.density
        val globalTimeSeconds = simState.globalTimeSeconds
        val lightningAlpha = simState.lightningAlpha

        // 1. 低气压阴雨天幕渐变（浅色/深色背景分别校准）
        if (enableAtmosphere && atmosphereAlpha > 0.01f) {
            val topTint = if (isDarkBackdrop) {
                Color(0xFF0A1929).copy(alpha = (atmosphereAlpha * 0.85f).coerceAtMost(0.32f))
            } else {
                Color(0xFF263238).copy(alpha = atmosphereAlpha)
            }
            val midTint = if (isDarkBackdrop) {
                Color(0xFF102A43).copy(alpha = (atmosphereAlpha * 0.42f).coerceAtMost(0.16f))
            } else {
                Color(0xFF37474F).copy(alpha = atmosphereAlpha * 0.48f)
            }
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(topTint, midTint, Color.Transparent),
                    startY = 0f,
                    endY = h * 0.52f,
                ),
                size = size,
            )
        }

        // 2. 大雨/暴雨斜飘雨雾幕墙（极柔和风切水雾，增强空间纵深）
        if (squallAlpha > 0.005f) {
            val squallColor = if (isDarkBackdrop) Color(0xFF90CAF9) else Color(0xFFCFD8DC)
            val effectiveSquall = if (isDarkBackdrop) squallAlpha * 0.55f else squallAlpha
            val span = w * 1.9f
            for (i in 0..1) {
                val speed = (58f + i * 26f) * dpx
                val phase = i * span * 0.52f
                val cx = w + w * 0.45f - ((globalTimeSeconds * speed + phase) % span)
                val cy = h * (0.20f + i * 0.19f)
                val r = h * (0.22f + i * 0.05f)
                withTransform({
                    rotate(degrees = -14f, pivot = Offset(cx, cy))
                    scale(scaleX = 2.6f, scaleY = 0.65f, pivot = Offset(cx, cy))
                }) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to squallColor.copy(alpha = effectiveSquall),
                            0.55f to squallColor.copy(alpha = effectiveSquall * 0.35f),
                            1.0f to Color.Transparent,
                            center = Offset(cx, cy),
                            radius = r,
                        ),
                        radius = r,
                        center = Offset(cx, cy),
                    )
                }
            }
        }

        // 3. 雷阵雨：高空分叉闪电与同步天际闪光
        if (lightningAlpha > 0.01f) {
            val lAlpha = lightningAlpha.coerceIn(0f, 0.48f)
            val flashOrigin = Offset(w * lightningBolt.originXFrac, h * 0.06f)

            // 广域云层电光闪耀
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFE1F5FE).copy(alpha = lAlpha * 0.92f),
                        Color(0xFF81D4FA).copy(alpha = lAlpha * 0.48f),
                        Color.White.copy(alpha = lAlpha * 0.16f),
                        Color.Transparent,
                    ),
                    center = flashOrigin,
                    radius = w * 1.15f,
                ),
                size = size,
            )

            // 仅在强闪脉冲阶段勾勒分叉雷电剪影
            if (lAlpha > 0.10f) {
                val boltIntensity = ((lAlpha - 0.08f) / 0.36f).coerceIn(0f, 1f)
                lightningBolt.buildPaths(w, h)
                drawPath(
                    path = lightningBolt.mainPath,
                    color = Color(0xFF4FC3F7).copy(alpha = boltIntensity * 0.28f),
                    style = boltHaloStroke,
                )
                drawPath(
                    path = lightningBolt.mainPath,
                    color = Color(0xFFB3E5FC).copy(alpha = boltIntensity * 0.62f),
                    style = boltMidStroke,
                )
                drawPath(
                    path = lightningBolt.mainPath,
                    color = Color.White.copy(alpha = boltIntensity * 0.92f),
                    style = boltCoreStroke,
                )
                drawPath(
                    path = lightningBolt.forkPath,
                    color = Color(0xFFE1F5FE).copy(alpha = boltIntensity * 0.65f),
                    style = forkCoreStroke,
                )
            }
        }

        // 4. 地表可见双环同心雨滴涟漪（均匀分布在可视地图表面，而非藏在底部按钮下）
        if (splashRate > 0.01f && simState.splashCooldown <= 0f) {
            val freeSplash = splashes.firstOrNull { !it.active }
            if (freeSplash != null && simRandom.nextFloat() < splashRate * 0.55f) {
                val minYFrac = if (boundedToMap) 0.16f else 0.20f
                val maxYFrac = if (boundedToMap) 0.52f else 0.76f
                freeSplash.x = w * (0.08f + simRandom.nextFloat() * 0.84f)
                freeSplash.y = h * (minYFrac + simRandom.nextFloat() * (maxYFrac - minYFrac))
                freeSplash.progress = 0f
                freeSplash.maxRadius = (11f + simRandom.nextFloat() * 11f) * dpx
                freeSplash.peakAlpha = if (isDarkBackdrop) 0.42f else 0.50f
                freeSplash.active = true
                simState.splashCooldown = (0.16f / splashRate.coerceAtLeast(0.12f)).coerceIn(0.06f, 0.42f)
            }
        }

        val rippleOuterColor = when {
            isDarkBackdrop -> Color(0xFF4FC3F7)
            icyPalette -> Color(0xFF0288D1)
            else -> Color(0xFF0277BD)
        }
        val rippleHighlightColor = if (isDarkBackdrop) Color(0xFFE0F7FA) else Color.White

        for (s in splashes) {
            if (s.active && s.progress < 1f) {
                // 缓出扩散曲线
                val eased = 1f - (1f - s.progress) * (1f - s.progress)
                val fade = (1f - s.progress).coerceIn(0f, 1f)
                val outerR = 2.5f * dpx + eased * s.maxRadius
                drawOval(
                    color = rippleOuterColor.copy(alpha = fade * s.peakAlpha * 0.55f),
                    topLeft = Offset(s.x - outerR, s.y - outerR * 0.36f),
                    size = Size(outerR * 2f, outerR * 0.72f),
                    style = splashOuterStroke,
                )
                // 内圈二次余波
                val innerProgress = ((s.progress - 0.14f) / 0.86f).coerceIn(0f, 1f)
                if (innerProgress > 0f) {
                    val innerR = 1.5f * dpx + innerProgress * s.maxRadius * 0.62f
                    val innerFade = (1f - innerProgress) * fade
                    drawOval(
                        color = rippleHighlightColor.copy(alpha = innerFade * s.peakAlpha * 0.75f),
                        topLeft = Offset(s.x - innerR, s.y - innerR * 0.36f),
                        size = Size(innerR * 2f, innerR * 0.72f),
                        style = splashInnerStroke,
                    )
                }
            }
        }

        // 5. 三层景深雨丝（零着色器分配双段绘制，流畅 60fps，移除不自然横向蛇形抖动）
        val windSlope = windBaseSlope +
            sin(globalTimeSeconds * 0.45f) * windVariation +
            sin(globalTimeSeconds * 1.15f) * windVariation * 0.35f
        val windDriftSpan = (h * abs(windSlope)).coerceAtLeast(180f)

        val shadowRainColor = when {
            isDarkBackdrop && icyPalette -> Color(0xFF4DD0E1)
            isDarkBackdrop -> Color(0xFF4FC3F7)
            icyPalette -> Color(0xFF00838F)
            else -> Color(0xFF0277BD)
        }
        val lightRainColor = when {
            isDarkBackdrop -> Color(0xFFE0F7FA)
            icyPalette -> Color(0xFFF0FDFA)
            else -> Color(0xFFE1F5FE)
        }
        val shadowAlphaFactor = if (isDarkBackdrop) 0.24f else 0.32f
        val lightAlphaFactor = if (isDarkBackdrop) 0.56f else 0.66f

        for (d in drops) {
            if (d.y > h + d.length) {
                d.y = -d.length - simRandom.nextFloat() * (h * 0.32f + 100f)
                d.x = simRandom.nextFloat() * (w + windDriftSpan * 1.5f) - windDriftSpan * 0.35f
            }

            if (d.x < -windDriftSpan * 0.5f - 80f) {
                d.x = w + simRandom.nextFloat() * (windDriftSpan + 100f)
                d.y = simRandom.nextFloat() * (h * 0.72f) - d.length
            } else if (d.x > w + windDriftSpan + 120f) {
                d.x = -simRandom.nextFloat() * 100f
                d.y = simRandom.nextFloat() * (h * 0.72f) - d.length
            }

            val dropSlope = windSlope + d.angleJitter
            val slantX = d.length * dropSlope
            val startOffset = Offset(d.x - slantX, d.y - d.length)
            val midOffset = Offset(d.x - slantX * 0.46f, d.y - d.length * 0.46f)
            val endOffset = Offset(d.x, d.y)

            drawLine(
                color = shadowRainColor.copy(alpha = d.alpha * shadowAlphaFactor),
                start = startOffset,
                end = endOffset,
                strokeWidth = d.strokeWidth * 1.08f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = lightRainColor.copy(alpha = d.alpha * lightAlphaFactor),
                start = midOffset,
                end = endOffset,
                strokeWidth = d.strokeWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

/* ========================================================================= */
/*                     2. 晶莹三层雪花与六角冰晶系统 (❄️ SNOW)                */
/* ========================================================================= */

private class SnowFlake(
    var x: Float,
    var y: Float,
    val initXFrac: Float,
    val initYFrac: Float,
    val radius: Float,
    val speed: Float,
    val windScale: Float,
    val alpha: Float,
    val layer: Int,
    val swaySpeed1: Float,
    val swayRadius1: Float,
    val swayPhase1: Float,
    val swaySpeed2: Float,
    val swayRadius2: Float,
    val swayPhase2: Float,
    var rotation: Float,
    val rotationSpeed: Float,
    val glintSpeed: Float,
    val glintPhase: Float,
)

@Composable
private fun CinematicSnowCanvas(
    flakeMultiplier: Float = 1.0f,
    speedMultiplier: Float = 1.0f,
    windDriftDp: Float = 16f,
    atmosphereAlpha: Float = 0.10f,
    enableAtmosphere: Boolean = true,
    isDarkBackdrop: Boolean = false,
) {
    val density = LocalDensity.current
    val bgCount = (52 * flakeMultiplier).toInt().coerceAtLeast(14)
    val midCount = (36 * flakeMultiplier).toInt().coerceAtLeast(10)
    val fgCount = (14 * flakeMultiplier).toInt().coerceAtLeast(5)
    val totalFlakes = bgCount + midCount + fgCount

    val flakes = remember(flakeMultiplier, speedMultiplier, density.density) {
        val rnd = Random(2026 + (flakeMultiplier * 100).toInt())
        val dpx = density.density
        val list = ArrayList<SnowFlake>(totalFlakes)

        fun createFlake(
            layer: Int,
            rMin: Float,
            rMax: Float,
            speedMin: Float,
            speedMax: Float,
            windScale: Float,
            alphaMin: Float,
            alphaSpread: Float,
            sway1Max: Float,
            sway2Max: Float,
        ): SnowFlake = SnowFlake(
            x = -1f,
            y = -1f,
            initXFrac = rnd.nextFloat(),
            initYFrac = rnd.nextFloat() * 1.15f - 0.10f,
            radius = (rnd.nextFloat() * (rMax - rMin) + rMin) * dpx,
            speed = (rnd.nextFloat() * (speedMax - speedMin) + speedMin) * speedMultiplier * dpx,
            windScale = windScale * (0.80f + rnd.nextFloat() * 0.40f),
            alpha = rnd.nextFloat() * alphaSpread + alphaMin,
            layer = layer,
            swaySpeed1 = rnd.nextFloat() * 0.9f + 0.65f,
            swayRadius1 = (rnd.nextFloat() * sway1Max + 4f) * dpx,
            swayPhase1 = rnd.nextFloat() * (2f * PI.toFloat()),
            swaySpeed2 = rnd.nextFloat() * 1.6f + 1.2f,
            swayRadius2 = (rnd.nextFloat() * sway2Max + 2f) * dpx,
            swayPhase2 = rnd.nextFloat() * (2f * PI.toFloat()),
            rotation = rnd.nextFloat() * (2f * PI.toFloat()),
            rotationSpeed = (rnd.nextFloat() - 0.5f) * 1.4f,
            glintSpeed = rnd.nextFloat() * 2.4f + 1.5f,
            glintPhase = rnd.nextFloat() * (2f * PI.toFloat()),
        )

        // 远景微晶粉雪（0.7 ~ 1.2dp）
        repeat(bgCount) { list.add(createFlake(0, 0.7f, 1.2f, 36f, 66f, 0.55f, 0.40f, 0.28f, 7f, 3f)) }
        // 中景自然细雪（1.2 ~ 1.9dp）
        repeat(midCount) { list.add(createFlake(1, 1.2f, 1.9f, 56f, 96f, 0.88f, 0.55f, 0.30f, 12f, 5f)) }
        // 近景六角微晶雪花（2.0 ~ 2.8dp，旋转闪耀，精致通透不臃肿）
        repeat(fgCount) { list.add(createFlake(2, 2.0f, 2.8f, 76f, 124f, 1.18f, 0.68f, 0.26f, 15f, 6f)) }
        list
    }

    val simRandom = remember { Random(8881) }
    val simState = remember(flakes) { SimpleSimState() }
    var frameTicker by remember { mutableLongStateOf(0L) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner, flakes, windDriftDp) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastFrameNanos = 0L
            while (isActive) {
                withFrameNanos { nowNanos ->
                    if (lastFrameNanos == 0L) {
                        lastFrameNanos = nowNanos
                        return@withFrameNanos
                    }
                    val deltaSeconds = ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastFrameNanos = nowNanos
                    simState.elapsedSeconds += deltaSeconds

                    if (simState.viewportInitialized) {
                        val windPxPerSec = -windDriftDp * density.density *
                            (0.85f + sin(simState.elapsedSeconds * 0.55f) * 0.25f)
                        for (f in flakes) {
                            f.y += f.speed * deltaSeconds
                            f.x += windPxPerSec * f.windScale * deltaSeconds
                            if (f.layer == 2) {
                                f.rotation += f.rotationSpeed * deltaSeconds
                            }
                        }
                    }
                    frameTicker = nowNanos
                }
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        if (frameTicker < 0) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        if (!simState.viewportInitialized) {
            for (f in flakes) {
                f.x = f.initXFrac * w
                f.y = f.initYFrac * h
            }
            simState.viewportInitialized = true
        }

        val totalElapsedSeconds = simState.elapsedSeconds

        val dpx = density.density

        // 1. 寒冬冰蓝天幕微韵
        if (enableAtmosphere && atmosphereAlpha > 0.005f) {
            val topColor = if (isDarkBackdrop) {
                Color(0xFF0D2137).copy(alpha = atmosphereAlpha * 1.1f)
            } else {
                Color(0xFFB2DFDB).copy(alpha = atmosphereAlpha)
            }
            val midColor = if (isDarkBackdrop) {
                Color(0xFF132F4C).copy(alpha = atmosphereAlpha * 0.5f)
            } else {
                Color(0xFFE0F7FA).copy(alpha = atmosphereAlpha * 0.55f)
            }
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(topColor, midColor, Color.Transparent),
                    startY = 0f,
                    endY = h * 0.38f,
                ),
                size = size,
            )
        }

        val coreWhite = Color.White
        val shadowRim = if (isDarkBackdrop) Color(0xFF80DEEA) else Color(0xFF455A64)
        val shadowRimAlphaFactor = if (isDarkBackdrop) 0.16f else 0.22f
        val rimBlue = Color(0xFF81D4FA)
        val crystalStrokeWidth = 0.70f * dpx

        for (f in flakes) {
            if (f.y > h + f.radius * 3f) {
                f.y = -f.radius * 3f - simRandom.nextFloat() * 36f * dpx
                f.x = simRandom.nextFloat() * (w + 160f * dpx) - 40f * dpx
            }
            if (f.x < -48f * dpx) {
                f.x = w + 32f * dpx
            } else if (f.x > w + 48f * dpx) {
                f.x = -32f * dpx
            }

            val swayX = sin(totalElapsedSeconds * f.swaySpeed1 + f.swayPhase1) * f.swayRadius1 +
                cos(totalElapsedSeconds * f.swaySpeed2 + f.swayPhase2) * f.swayRadius2
            val currentX = f.x + swayX
            val center = Offset(currentX, f.y)
            val glint = 0.80f + 0.20f * sin(totalElapsedSeconds * f.glintSpeed + f.glintPhase)
            val effAlpha = (f.alpha * glint).coerceIn(0f, 1f)

            // 底层反差微晕（浅色纸图显轮廓、深色图呈冰蓝柔辉）
            drawCircle(
                color = shadowRim.copy(alpha = effAlpha * shadowRimAlphaFactor),
                radius = f.radius + (if (isDarkBackdrop) 1.0f else 0.45f) * dpx,
                center = center,
            )
            // 晶莹浅冰蓝折射晕
            drawCircle(
                color = rimBlue.copy(alpha = effAlpha * 0.20f),
                radius = f.radius * 1.18f,
                center = center,
            )

            if (f.layer == 2) {
                // 近景英雄雪花：细腻旋转六角冰晶星芒 + 柔白核心
                val armLen = f.radius * 1.42f
                val crystalAlpha = effAlpha * 0.88f
                for (branch in 0..2) {
                    val angle = f.rotation + branch * (PI.toFloat() / 3f)
                    val dx = cos(angle) * armLen
                    val dy = sin(angle) * armLen
                    drawLine(
                        color = coreWhite.copy(alpha = crystalAlpha),
                        start = Offset(currentX - dx, f.y - dy),
                        end = Offset(currentX + dx, f.y + dy),
                        strokeWidth = crystalStrokeWidth,
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(
                    color = coreWhite.copy(alpha = effAlpha),
                    radius = f.radius * 0.72f,
                    center = center,
                )
            } else {
                drawCircle(
                    color = coreWhite.copy(alpha = effAlpha),
                    radius = f.radius,
                    center = center,
                )
            }
        }
    }
}

/* ========================================================================= */
/*                     3. 晴日天光与柔羽日晕光学系统 (☀️ CLEAR DAY)           */
/* ========================================================================= */

private data class SunBeamSpec(
    val baseDeg: Float,
    val scaleX: Float,
    val lengthFactor: Float,
    val phaseOffset: Float,
)

private val SUN_BEAM_SPECS = listOf(
    SunBeamSpec(baseDeg = 26f, scaleX = 0.21f, lengthFactor = 1.32f, phaseOffset = 0.0f),
    SunBeamSpec(baseDeg = 42f, scaleX = 0.26f, lengthFactor = 1.56f, phaseOffset = 1.7f),
    SunBeamSpec(baseDeg = 57f, scaleX = 0.19f, lengthFactor = 1.24f, phaseOffset = 3.2f),
)

private data class SunMoteSpec(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val driftSpeed: Float,
    val driftRadiusDp: Float,
    val twinkleSpeed: Float,
    val phase: Float,
)

@Composable
private fun CinematicSunbeamCanvas(isDarkSurface: Boolean = false) {
    val timeState = rememberAtmosphericTime(targetFps = 24)
    val motes = remember {
        val rnd = Random(5150)
        List(14) {
            SunMoteSpec(
                xFrac = 0.36f + rnd.nextFloat() * 0.60f,
                yFrac = 0.05f + rnd.nextFloat() * 0.46f,
                radiusDp = 1.1f + rnd.nextFloat() * 1.5f,
                driftSpeed = 0.35f + rnd.nextFloat() * 0.45f,
                driftRadiusDp = 6f + rnd.nextFloat() * 10f,
                twinkleSpeed = 0.9f + rnd.nextFloat() * 1.4f,
                phase = rnd.nextFloat() * (2f * PI.toFloat()),
            )
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val timeSeconds = timeState.value
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val dpx = density
        val sunOrigin = Offset(w * 0.88f, h * 0.055f)
        val screenCenter = Offset(w * 0.5f, h * 0.5f)
        val breath = (sin(timeSeconds * 0.65f) + 1f) * 0.5f
        val toneScale = if (isDarkSurface) 0.72f else 1.0f

        // 1. 太阳核心金辉与广域暖阳天幕（100% 连续径向渐变，杜绝任何圆环线条与硬边）
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color.White.copy(alpha = (0.40f + breath * 0.07f) * toneScale),
                0.18f to Color(0xFFFFFDE7).copy(alpha = (0.30f + breath * 0.05f) * toneScale),
                0.42f to Color(0xFFFFE082).copy(alpha = (0.14f + breath * 0.04f) * toneScale),
                0.72f to Color(0xFFFFCA28).copy(alpha = (0.035f + breath * 0.015f) * toneScale),
                1.0f to Color.Transparent,
                center = sunOrigin,
                radius = w * 0.62f,
            ),
            radius = w * 0.62f,
            center = sunOrigin,
        )

        // 2. 丝滑羽化 22° 彩虹日晕（纯连续多色标径向渐变，完全不使用 Stroke 描边，彻底杜绝可见线条）
        val coronaRadius = w * (0.64f + breath * 0.025f)
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color.Transparent,
                0.42f to Color.Transparent,
                0.56f to Color(0xFFFFECB3).copy(alpha = (0.045f + breath * 0.02f) * toneScale),
                0.65f to Color(0xFFE0F7FA).copy(alpha = (0.030f + breath * 0.015f) * toneScale),
                0.76f to Color(0xFFFFE082).copy(alpha = (0.035f + breath * 0.015f) * toneScale),
                0.90f to Color(0xFFFFCA28).copy(alpha = 0.010f * toneScale),
                1.0f to Color.Transparent,
                center = sunOrigin,
                radius = coronaRadius,
            ),
            radius = coronaRadius,
            center = sunOrigin,
        )

        // 3. 柔和羽化丁达尔天光（椭圆径向渐变，四周全向平滑归零，绝无几何直线或梯形切边）
        for (i in SUN_BEAM_SPECS.indices) {
            val spec = SUN_BEAM_SPECS[i]
            val angleDeg = spec.baseDeg + sin(timeSeconds * 0.26f + spec.phaseOffset) * 2.0f
            val rayAlpha = (0.070f + breath * 0.030f + sin(timeSeconds * 0.52f + spec.phaseOffset) * 0.014f)
                .coerceIn(0.028f, 0.115f) * toneScale
            val beamRadius = w * 0.56f * spec.lengthFactor
            val beamCenter = Offset(sunOrigin.x, sunOrigin.y + beamRadius * 0.42f)

            withTransform({
                rotate(degrees = angleDeg, pivot = sunOrigin)
                scale(scaleX = spec.scaleX, scaleY = 1.45f, pivot = sunOrigin)
            }) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color(0xFFFFF9C4).copy(alpha = rayAlpha * 1.18f),
                        0.36f to Color(0xFFFFE082).copy(alpha = rayAlpha * 0.62f),
                        0.70f to Color(0xFFFFD54F).copy(alpha = rayAlpha * 0.18f),
                        1.0f to Color.Transparent,
                        center = beamCenter,
                        radius = beamRadius,
                    ),
                    radius = beamRadius,
                    center = beamCenter,
                )
            }
        }

        // 4. 沿光学轴线的轻盈镜头散焦光斑
        val flareVector = screenCenter - sunOrigin
        val flarePos1 = sunOrigin + flareVector * (0.40f + breath * 0.02f)
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color(0xFFFFF59D).copy(alpha = 0.10f * toneScale),
                0.55f to Color(0xFF80DEEA).copy(alpha = 0.045f * toneScale),
                1.0f to Color.Transparent,
                center = flarePos1,
                radius = 30f * dpx,
            ),
            radius = 30f * dpx,
            center = flarePos1,
        )

        val flarePos2 = sunOrigin + flareVector * (0.76f - breath * 0.02f)
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color(0xFFFFE082).copy(alpha = (0.06f + breath * 0.025f) * toneScale),
                0.58f to Color(0xFFB2EBF2).copy(alpha = 0.025f * toneScale),
                1.0f to Color.Transparent,
                center = flarePos2,
                radius = 66f * dpx,
            ),
            radius = 66f * dpx,
            center = flarePos2,
        )

        // 5. 暖阳浮光微尘（轻盈飘荡在阳光区内的金色光点，营造惬意午后旅途感）
        for (m in motes) {
            val mx = m.xFrac * w + cos(timeSeconds * m.driftSpeed + m.phase) * m.driftRadiusDp * dpx
            val my = m.yFrac * h + sin(timeSeconds * m.driftSpeed * 0.8f + m.phase) * m.driftRadiusDp * 0.7f * dpx
            val shimmer = (sin(timeSeconds * m.twinkleSpeed + m.phase) + 1f) * 0.5f
            val moteAlpha = (0.08f + shimmer * 0.24f) * toneScale
            val r = m.radiusDp * dpx

            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color(0xFFFFFDE7).copy(alpha = moteAlpha),
                    0.50f to Color(0xFFFFE082).copy(alpha = moteAlpha * 0.45f),
                    1.0f to Color.Transparent,
                    center = Offset(mx, my),
                    radius = r * 2.8f,
                ),
                radius = r * 2.8f,
                center = Offset(mx, my),
            )
        }
    }
}

/* ========================================================================= */
/*                     3.1 晴夜明月、星芒与偶发流星系统 (🌙 CLEAR NIGHT)       */
/* ========================================================================= */

private data class NightStarSpec(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val blinkSpeed: Float,
    val phase: Float,
    val isHero: Boolean,
)

@Composable
private fun CinematicMoonlightCanvas(isDarkSurface: Boolean = true) {
    val timeState = rememberAtmosphericTime(targetFps = 24)

    val stars = remember {
        val rnd = Random(7079)
        List(32) { idx ->
            NightStarSpec(
                xFrac = 0.04f + rnd.nextFloat() * 0.92f,
                yFrac = 0.03f + rnd.nextFloat() * 0.58f,
                radiusDp = if (idx < 7) 1.35f + rnd.nextFloat() * 0.45f else 0.70f + rnd.nextFloat() * 0.55f,
                blinkSpeed = 1.1f + rnd.nextFloat() * 2.2f,
                phase = rnd.nextFloat() * (2f * PI.toFloat()),
                isHero = idx < 7,
            )
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val timeSeconds = timeState.value
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val dpx = density
        val moonOrigin = Offset(w * 0.855f, h * 0.085f)
        val breath = (sin(timeSeconds * 0.45f) + 1f) * 0.5f

        // 1. 静谧深蓝夜空顶幕微韵（在深色地图上克制柔和，在浅色夜间地图上衬托星月）
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF0A1633).copy(alpha = if (isDarkSurface) 0.14f else 0.24f),
                    Color(0xFF132248).copy(alpha = if (isDarkSurface) 0.05f else 0.10f),
                    Color.Transparent,
                ),
                startY = 0f,
                endY = h * 0.48f,
            ),
            size = size,
        )

        // 2. 疏落繁星与主星细腻十字星芒
        val starBoost = if (isDarkSurface) 1.15f else 0.95f
        for (s in stars) {
            val sx = s.xFrac * w
            val sy = s.yFrac * h
            val distToMoon = (Offset(sx, sy) - moonOrigin).getDistance()
            if (distToMoon > w * 0.24f) {
                val twinkle = (sin(timeSeconds * s.blinkSpeed + s.phase) + 1f) * 0.5f
                val starAlpha = ((0.14f + twinkle * 0.42f) * starBoost).coerceIn(0f, 0.68f)
                val r = s.radiusDp * dpx

                // 星辉柔晕
                drawCircle(
                    color = Color(0xFF80DEEA).copy(alpha = starAlpha * 0.28f),
                    radius = r * 2.4f,
                    center = Offset(sx, sy),
                )
                drawCircle(
                    color = Color(0xFFE0F7FA).copy(alpha = starAlpha),
                    radius = r,
                    center = Offset(sx, sy),
                )

                // 最亮主星在闪耀峰值呈现极细腻十字星芒
                if (s.isHero && twinkle > 0.35f) {
                    val crossAlpha = ((twinkle - 0.35f) / 0.65f) * starAlpha * 0.85f
                    val arm = r * (3.0f + twinkle * 1.8f)
                    val strokeW = 0.75f * dpx
                    drawLine(
                        color = Color.White.copy(alpha = crossAlpha),
                        start = Offset(sx - arm, sy),
                        end = Offset(sx + arm, sy),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color.White.copy(alpha = crossAlpha),
                        start = Offset(sx, sy - arm),
                        end = Offset(sx, sy + arm),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        // 3. 偶发静谧流星（每 ~13 秒轻掠夜空一次，诗意克制）
        val meteorCycle = 13.5f
        val meteorDuration = 1.15f
        val cycleIndex = (timeSeconds / meteorCycle).toInt()
        val cycleLocalTime = timeSeconds - cycleIndex * meteorCycle
        if (cycleLocalTime in 2.0f..(2.0f + meteorDuration)) {
            val p = ((cycleLocalTime - 2.0f) / meteorDuration).coerceIn(0f, 1f)
            // 平滑淡入淡出包络
            val envelope = sin(p * PI.toFloat()).coerceIn(0f, 1f)
            // 根据周期序号在左上至中上天际变化起落位置
            val startX = w * (0.58f - (cycleIndex % 3) * 0.14f)
            val startY = h * (0.07f + (cycleIndex % 2) * 0.08f)
            val travelX = -w * 0.34f
            val travelY = h * 0.15f

            val headX = startX + travelX * p
            val headY = startY + travelY * p
            val tailLen = 0.24f * (0.5f + 0.5f * envelope)
            val tailX = headX - travelX * tailLen
            val tailY = headY - travelY * tailLen

            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.82f * envelope),
                        Color(0xFF80DEEA).copy(alpha = 0.36f * envelope),
                        Color.Transparent,
                    ),
                    start = Offset(headX, headY),
                    end = Offset(tailX, tailY),
                ),
                start = Offset(headX, headY),
                end = Offset(tailX, tailY),
                strokeWidth = 1.6f * dpx,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.90f * envelope),
                radius = 1.9f * dpx,
                center = Offset(headX, headY),
            )
        }

        // 4. 明月清辉与连续柔羽月晕（零 Stroke 描边，柔和无硬圈）
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color.White.copy(alpha = 0.52f + breath * 0.08f),
                0.16f to Color(0xFFE0F7FA).copy(alpha = 0.32f + breath * 0.06f),
                0.42f to Color(0xFF80DEEA).copy(alpha = 0.12f + breath * 0.03f),
                0.72f to Color(0xFF283593).copy(alpha = 0.035f),
                1.0f to Color.Transparent,
                center = moonOrigin,
                radius = w * 0.54f,
            ),
            radius = w * 0.54f,
            center = moonOrigin,
        )

        val lunarCoronaRadius = w * (0.56f + breath * 0.02f)
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color.Transparent,
                0.46f to Color.Transparent,
                0.60f to Color(0xFFE0F7FA).copy(alpha = 0.048f + breath * 0.018f),
                0.72f to Color(0xFF80DEEA).copy(alpha = 0.030f + breath * 0.012f),
                0.86f to Color(0xFFB2EBF2).copy(alpha = 0.015f),
                1.0f to Color.Transparent,
                center = moonOrigin,
                radius = lunarCoronaRadius,
            ),
            radius = lunarCoronaRadius,
            center = moonOrigin,
        )

        // 5. 柔和皎洁月盘（柔和珠光玉轮）
        val moonDiscRadius = 15.5f * dpx
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color(0xFFFFFDE7).copy(alpha = 0.92f),
                0.68f to Color(0xFFE0F7FA).copy(alpha = 0.80f),
                0.92f to Color(0xFFB2EBF2).copy(alpha = 0.36f),
                1.0f to Color.Transparent,
                center = moonOrigin,
                radius = moonDiscRadius,
            ),
            radius = moonDiscRadius,
            center = moonOrigin,
        )

        // 6. 轴线冷调光学散焦微斑
        val screenCenter = Offset(w * 0.5f, h * 0.5f)
        val flareVector = screenCenter - moonOrigin
        val moonFlare1 = moonOrigin + flareVector * (0.38f + breath * 0.02f)
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color(0xFF80DEEA).copy(alpha = 0.085f),
                0.55f to Color(0xFFE0F7FA).copy(alpha = 0.035f),
                1.0f to Color.Transparent,
                center = moonFlare1,
                radius = 28f * dpx,
            ),
            radius = 28f * dpx,
            center = moonFlare1,
        )
    }
}

/* ========================================================================= */
/*                     4. 多云：立体双色积云、地表云影与破云天光 (⛅ CLOUDY)    */
/* ========================================================================= */

private data class CloudPuffDef(
    val dx: Float,
    val dy: Float,
    val radiusFraction: Float,
    val scaleX: Float,
    val scaleY: Float,
    val alphaFactor: Float,
    val isUnderside: Boolean = false,
)

private val VOLUMETRIC_CLOUD_PUFFS = listOf(
    // 柔暗云底（奠定云团在浅色纸感地图上的立体层次与空间感）
    CloudPuffDef(-0.08f, 0.22f, 0.36f, 3.1f, 0.72f, 0.76f, isUnderside = true),
    CloudPuffDef(0.16f, 0.20f, 0.34f, 3.0f, 0.72f, 0.72f, isUnderside = true),
    // 受光丰盈云冠
    CloudPuffDef(0.0f, 0.0f, 0.43f, 2.7f, 0.95f, 1.0f),
    CloudPuffDef(-0.19f, -0.21f, 0.35f, 2.3f, 1.08f, 0.94f),
    CloudPuffDef(0.17f, -0.19f, 0.37f, 2.4f, 1.04f, 0.96f),
    CloudPuffDef(0.02f, -0.29f, 0.29f, 2.2f, 1.00f, 0.90f),
    CloudPuffDef(-0.36f, 0.02f, 0.31f, 2.8f, 0.84f, 0.80f),
    CloudPuffDef(0.38f, 0.04f, 0.33f, 2.9f, 0.80f, 0.78f),
)

private val OVERCAST_CLOUD_PUFFS = listOf(
    CloudPuffDef(-0.10f, 0.18f, 0.35f, 3.2f, 0.74f, 0.82f, isUnderside = true),
    CloudPuffDef(0.15f, 0.16f, 0.33f, 3.1f, 0.74f, 0.78f, isUnderside = true),
    CloudPuffDef(0.0f, 0.0f, 0.42f, 2.8f, 0.92f, 1.0f),
    CloudPuffDef(-0.17f, -0.19f, 0.34f, 2.4f, 1.02f, 0.88f),
    CloudPuffDef(0.18f, -0.17f, 0.36f, 2.5f, 0.98f, 0.90f),
    CloudPuffDef(-0.36f, 0.02f, 0.30f, 2.9f, 0.84f, 0.76f),
    CloudPuffDef(0.38f, 0.04f, 0.32f, 3.0f, 0.80f, 0.74f),
)

/**
 * 绘制立体双色羽化云团：云底呈柔和冷灰/青灰阴影，云冠受光盈润白皙（夜间/深色模式自动转为静谧银蓝云层）。
 */
private fun DrawScope.drawVolumetricCloudCluster(
    centerX: Float,
    centerY: Float,
    baseWidth: Float,
    baseHeight: Float,
    alpha: Float,
    time: Float,
    morphOffset: Float = 0f,
    isDarkBackdrop: Boolean = false,
    drawGroundShadow: Boolean = false,
    puffs: List<CloudPuffDef> = VOLUMETRIC_CLOUD_PUFFS,
) {
    if (alpha <= 0.005f) return

    val breathe = sin(time * 0.42f + morphOffset) * 0.07f
    val puffWidth = baseWidth * (1f + breathe)
    val puffHeight = baseHeight * (1f - breathe * 0.35f)

    // 日间浅色地图：在云团斜下方投射极柔和的地表流动云影，模拟高空俯瞰大地的纵深感
    if (drawGroundShadow && !isDarkBackdrop) {
        val shadowCx = centerX - puffWidth * 0.06f
        val shadowCy = centerY + puffHeight * 0.68f
        val shadowR = puffHeight * 0.46f
        withTransform({
            scale(scaleX = 3.2f, scaleY = 0.72f, pivot = Offset(shadowCx, shadowCy))
        }) {
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color(0xFF37474F).copy(alpha = alpha * 0.065f),
                    0.55f to Color(0xFF455A64).copy(alpha = alpha * 0.025f),
                    1.0f to Color.Transparent,
                    center = Offset(shadowCx, shadowCy),
                    radius = shadowR,
                ),
                radius = shadowR,
                center = Offset(shadowCx, shadowCy),
            )
        }
    }

    val effectiveAlpha = (if (isDarkBackdrop) alpha * 0.46f else alpha * 0.82f).coerceIn(0f, 1f)

    val crownCore = if (isDarkBackdrop) Color(0xFFB0BEC5) else Color.White
    val crownMid = if (isDarkBackdrop) Color(0xFF78909C) else Color(0xFFFFFDF8)
    val crownEdge = if (isDarkBackdrop) Color(0xFF455A64) else Color(0xFFECEFF1)

    val underCore = if (isDarkBackdrop) Color(0xFF37474F) else Color(0xFFCFD8DC)
    val underMid = if (isDarkBackdrop) Color(0xFF263238) else Color(0xFFB0BEC5)

    for (p in puffs) {
        val px = centerX + p.dx * puffWidth
        val py = centerY + p.dy * puffHeight
        val radius = puffHeight * p.radiusFraction
        val currentAlpha = (effectiveAlpha * p.alphaFactor).coerceIn(0f, 1f)

        withTransform({
            scale(scaleX = p.scaleX, scaleY = p.scaleY, pivot = Offset(px, py))
        }) {
            if (p.isUnderside) {
                val underAlpha = if (isDarkBackdrop) currentAlpha * 0.85f else currentAlpha * 0.56f
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to underCore.copy(alpha = underAlpha),
                        0.48f to underMid.copy(alpha = underAlpha * 0.58f),
                        0.82f to underMid.copy(alpha = underAlpha * 0.14f),
                        1.0f to Color.Transparent,
                        center = Offset(px, py),
                        radius = radius,
                    ),
                    radius = radius,
                    center = Offset(px, py),
                )
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to crownCore.copy(alpha = currentAlpha),
                        0.34f to crownMid.copy(alpha = currentAlpha * 0.84f),
                        0.66f to crownEdge.copy(alpha = currentAlpha * 0.38f),
                        0.86f to crownCore.copy(alpha = currentAlpha * 0.08f),
                        1.0f to Color.Transparent,
                        center = Offset(px, py),
                        radius = radius,
                    ),
                    radius = radius,
                    center = Offset(px, py),
                )
            }
        }
    }
}

private data class CloudLayerSpec(
    val widthFrac: Float,
    val yFrac: Float,
    val heightDp: Float,
    val speedDp: Float,
    val phaseFrac: Float,
    val alpha: Float,
    val morphOffset: Float,
    val castShadow: Boolean,
)

private val CLOUDY_LAYER_SPECS = listOf(
    CloudLayerSpec(0.82f, 0.08f, 92f, 22f, 0.86f, 0.44f, 3.1f, false),
    CloudLayerSpec(1.08f, 0.18f, 148f, 16f, 0.28f, 0.60f, 0.0f, true),
    CloudLayerSpec(1.02f, 0.34f, 140f, 20f, 0.72f, 0.54f, 2.4f, true),
    CloudLayerSpec(0.92f, 0.50f, 126f, 18f, 0.12f, 0.48f, 4.1f, true),
    CloudLayerSpec(0.84f, 0.65f, 108f, 24f, 0.52f, 0.40f, 1.6f, false),
)

@Composable
private fun CinematicCloudyCanvas(
    isNight: Boolean = false,
    isDarkBackdrop: Boolean = false,
) {
    val timeState = rememberAtmosphericTime(targetFps = 24)
    val peekStars = remember {
        val rnd = Random(3031)
        List(10) { Offset(0.08f + rnd.nextFloat() * 0.68f, 0.04f + rnd.nextFloat() * 0.34f) }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val timeSeconds = timeState.value
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val dpx = density

        if (!isNight) {
            // 1. 日间：右上天际破云暖阳与柔羽透光晕（纯径向渐变椭圆，绝无硬边线）
            val sunCenter = Offset(w * 0.88f, h * 0.065f)
            val breath = (sin(timeSeconds * 0.5f) + 1f) * 0.5f
            val toneScale = if (isDarkBackdrop) 0.68f else 1.0f

            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color(0xFFFFF9C4).copy(alpha = (0.36f + breath * 0.08f) * toneScale),
                    0.38f to Color(0xFFFFECB3).copy(alpha = (0.18f + breath * 0.05f) * toneScale),
                    0.72f to Color(0xFFFFE082).copy(alpha = (0.06f + breath * 0.025f) * toneScale),
                    1.0f to Color.Transparent,
                    center = sunCenter,
                    radius = w * 0.68f,
                ),
                radius = w * 0.68f,
                center = sunCenter,
            )

            val godRayAlpha = (0.12f + breath * 0.04f).coerceIn(0f, 0.17f) * toneScale
            for (rayIndex in 0..1) {
                val deg = if (rayIndex == 0) 41f else 21f
                val beamRadius = w * (if (rayIndex == 0) 0.70f else 0.58f)
                val beamCenter = Offset(sunCenter.x, sunCenter.y + beamRadius * 0.43f)
                withTransform({
                    rotate(degrees = deg + sin(timeSeconds * 0.25f + rayIndex) * 1.5f, pivot = sunCenter)
                    scale(scaleX = if (rayIndex == 0) 0.23f else 0.25f, scaleY = 1.42f, pivot = sunCenter)
                }) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to Color(0xFFFFFDE7).copy(alpha = godRayAlpha * (1f - rayIndex * 0.15f)),
                            0.40f to Color(0xFFFFF9C4).copy(alpha = godRayAlpha * 0.52f),
                            0.74f to Color(0xFFFFECB3).copy(alpha = godRayAlpha * 0.14f),
                            1.0f to Color.Transparent,
                            center = beamCenter,
                            radius = beamRadius,
                        ),
                        radius = beamRadius,
                        center = beamCenter,
                    )
                }
            }
        } else {
            // 夜间多云：静谧云间月华 + 零星透云星光
            val moonCenter = Offset(w * 0.86f, h * 0.08f)
            val breath = (sin(timeSeconds * 0.45f) + 1f) * 0.5f

            for (i in peekStars.indices) {
                val pt = peekStars[i]
                val sAlpha = (0.10f + sin(timeSeconds * (1.2f + i * 0.2f) + i) * 0.14f).coerceIn(0f, 0.28f)
                drawCircle(
                    color = Color(0xFFE0F7FA).copy(alpha = sAlpha),
                    radius = (0.8f + (i % 2) * 0.4f) * dpx,
                    center = Offset(pt.x * w, pt.y * h),
                )
            }

            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color(0xFFE0F7FA).copy(alpha = 0.24f + breath * 0.06f),
                    0.42f to Color(0xFF80DEEA).copy(alpha = 0.09f + breath * 0.025f),
                    0.75f to Color(0xFF283593).copy(alpha = 0.025f),
                    1.0f to Color.Transparent,
                    center = moonCenter,
                    radius = w * 0.48f,
                ),
                radius = w * 0.48f,
                center = moonCenter,
            )
        }

        // 2. 多层次响应屏幕高度的立体浮云漫步
        for (layer in CLOUDY_LAYER_SPECS) {
            val cWidth = w * layer.widthFrac
            val period = w + cWidth + 160f * dpx
            val cx = ((timeSeconds * layer.speedDp * dpx + period * layer.phaseFrac) % period) - cWidth * 0.5f
            val cy = h * layer.yFrac
            drawVolumetricCloudCluster(
                centerX = cx,
                centerY = cy,
                baseWidth = cWidth,
                baseHeight = layer.heightDp * dpx,
                alpha = layer.alpha,
                time = timeSeconds,
                morphOffset = layer.morphOffset,
                isDarkBackdrop = isDarkBackdrop,
                drawGroundShadow = layer.castShadow,
            )
        }
    }
}

/* ========================================================================= */
/*                     5. 阴天：沉稳低气压层积云天幕系统 (☁️ OVERCAST)        */
/* ========================================================================= */

private val OVERCAST_LAYER_SPECS = listOf(
    CloudLayerSpec(1.18f, 0.11f, 152f, 8.0f, 0.22f, 0.48f, 0.0f, false),
    CloudLayerSpec(1.10f, 0.24f, 144f, 10.5f, 0.68f, 0.42f, 1.9f, false),
    CloudLayerSpec(0.98f, 0.39f, 124f, 13.0f, 0.06f, 0.34f, 3.6f, false),
    CloudLayerSpec(0.88f, 0.54f, 108f, 15.5f, 0.48f, 0.26f, 5.1f, false),
)

@Composable
private fun CinematicOvercastAtmosphereCanvas(isDarkBackdrop: Boolean = false) {
    val timeState = rememberAtmosphericTime(targetFps = 24)

    Canvas(modifier = Modifier.fillMaxSize()) {
        val timeSeconds = timeState.value
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val dpx = density
        val breath = (sin(timeSeconds * 0.32f) + 1f) * 0.5f

        // 1. 阴天低气压全域漫射天幕（浅色/深色主题双校准，零突兀硬边界）
        val topWash = if (isDarkBackdrop) {
            Color(0xFF0D1B2A).copy(alpha = 0.22f + breath * 0.04f)
        } else {
            Color(0xFF37474F).copy(alpha = 0.11f + breath * 0.025f)
        }
        val midWash = if (isDarkBackdrop) {
            Color(0xFF1B263B).copy(alpha = 0.10f)
        } else {
            Color(0xFF546E7A).copy(alpha = 0.045f)
        }
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(topWash, midWash, Color.Transparent),
                startY = 0f,
                endY = h * 0.72f,
            ),
            size = size,
        )

        // 2. 四层舒缓流淌的厚重层积云
        for (layer in OVERCAST_LAYER_SPECS) {
            val cWidth = w * layer.widthFrac
            val period = w + cWidth + 180f * dpx
            val cx = ((timeSeconds * layer.speedDp * dpx + period * layer.phaseFrac) % period) - cWidth * 0.5f
            val cy = h * layer.yFrac
            drawOvercastCloudCluster(
                centerX = cx,
                centerY = cy,
                baseWidth = cWidth,
                baseHeight = layer.heightDp * dpx,
                alpha = layer.alpha,
                time = timeSeconds + layer.morphOffset * 4f,
                isDarkBackdrop = isDarkBackdrop,
            )
        }
    }
}

private fun DrawScope.drawOvercastCloudCluster(
    centerX: Float,
    centerY: Float,
    baseWidth: Float,
    baseHeight: Float,
    alpha: Float,
    time: Float,
    isDarkBackdrop: Boolean,
) {
    if (alpha <= 0.005f) return

    val breathe = sin(time * 0.28f) * 0.05f
    val puffWidth = baseWidth * (1f + breathe)
    val puffHeight = baseHeight * (1f - breathe * 0.3f)

    val effectiveAlpha = (if (isDarkBackdrop) alpha * 0.55f else alpha).coerceIn(0f, 1f)
    val coreTop = if (isDarkBackdrop) Color(0xFF607D8B) else Color(0xFFECEFF1)
    val midTop = if (isDarkBackdrop) Color(0xFF455A64) else Color(0xFFCFD8DC)
    val edgeTop = if (isDarkBackdrop) Color(0xFF263238) else Color(0xFFB0BEC5)
    val underCol = if (isDarkBackdrop) Color(0xFF1C2733) else Color(0xFF90A4AE)

    for (p in OVERCAST_CLOUD_PUFFS) {
        val px = centerX + p.dx * puffWidth
        val py = centerY + p.dy * puffHeight
        val radius = puffHeight * p.radiusFraction
        val currentAlpha = (effectiveAlpha * p.alphaFactor).coerceIn(0f, 1f)

        withTransform({
            scale(scaleX = p.scaleX, scaleY = p.scaleY, pivot = Offset(px, py))
        }) {
            if (p.isUnderside) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to underCol.copy(alpha = currentAlpha * 0.62f),
                        0.56f to underCol.copy(alpha = currentAlpha * 0.26f),
                        1.0f to Color.Transparent,
                        center = Offset(px, py),
                        radius = radius,
                    ),
                    radius = radius,
                    center = Offset(px, py),
                )
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to coreTop.copy(alpha = currentAlpha),
                        0.38f to midTop.copy(alpha = currentAlpha * 0.78f),
                        0.68f to edgeTop.copy(alpha = currentAlpha * 0.36f),
                        0.88f to coreTop.copy(alpha = currentAlpha * 0.08f),
                        1.0f to Color.Transparent,
                        center = Offset(px, py),
                        radius = radius,
                    ),
                    radius = radius,
                    center = Offset(px, py),
                )
            }
        }
    }
}

/* ========================================================================= */
/*                     6. 平流山岚大雾与悬浮微尘轻霾系统 (🌫️ FOG / HAZE)      */
/* ========================================================================= */

private data class MistRibbonSpec(
    val yFrac: Float,
    val widthFrac: Float,
    val heightDp: Float,
    val speedDp: Float,
    val phaseFrac: Float,
    val alphaFactor: Float,
    val wavePhase: Float,
)

private val MIST_RIBBON_SPECS = listOf(
    MistRibbonSpec(0.14f, 1.75f, 118f, 11.5f, 0.24f, 0.88f, 0.0f),
    MistRibbonSpec(0.30f, 2.05f, 152f, 8.2f, 0.70f, 1.00f, 6.5f),
    MistRibbonSpec(0.47f, 1.85f, 142f, 14.2f, 0.42f, 0.90f, 13.0f),
    MistRibbonSpec(0.62f, 1.65f, 120f, 10.0f, 0.88f, 0.72f, 19.5f),
)

private data class HazeMoteSpec(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val speedDp: Float,
    val alpha: Float,
    val phase: Float,
)

@Composable
private fun CinematicMistCanvas(
    ribbonAlpha: Float = 0.35f,
    ambientAlpha: Float = 0.12f,
    isHaze: Boolean = false,
    intensity: Float = 0.7f,
    isDarkBackdrop: Boolean = false,
) {
    val timeState = rememberAtmosphericTime(targetFps = 24)

    val hazeMotes = remember(isHaze) {
        if (!isHaze) {
            emptyList()
        } else {
            val rnd = Random(6421)
            List(22) {
                HazeMoteSpec(
                    xFrac = rnd.nextFloat(),
                    yFrac = 0.06f + rnd.nextFloat() * 0.74f,
                    radiusDp = 1.1f + rnd.nextFloat() * 1.4f,
                    speedDp = 5f + rnd.nextFloat() * 9f,
                    alpha = 0.14f + rnd.nextFloat() * 0.18f,
                    phase = rnd.nextFloat() * (2f * PI.toFloat()),
                )
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val timeSeconds = timeState.value
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val dpx = density

        // 区分【山野冷调雾】与【干燥暖灰霾】，并自动适配深色/夜间地图
        val coreMistColor: Color
        val midMistColor: Color
        val outerMistColor: Color
        val alphaMultiplier: Float

        if (isHaze) {
            if (isDarkBackdrop) {
                coreMistColor = Color(0xFF9C8A78)
                midMistColor = Color(0xFF756556)
                outerMistColor = Color(0xFF4E4238)
                alphaMultiplier = 0.56f
            } else {
                coreMistColor = Color(0xFFF6F1E9)
                midMistColor = Color(0xFFE0D4C8)
                outerMistColor = Color(0xFFC2B2A3)
                alphaMultiplier = 0.96f
            }
        } else {
            if (isDarkBackdrop) {
                coreMistColor = Color(0xFF90A4AE)
                midMistColor = Color(0xFF607D8B)
                outerMistColor = Color(0xFF37474F)
                alphaMultiplier = 0.54f
            } else {
                coreMistColor = Color.White
                midMistColor = Color(0xFFF3F8FA)
                outerMistColor = Color(0xFFCFD8DC)
                alphaMultiplier = 1.0f
            }
        }

        // 1. 全局柔和薄雾/烟霭漫射层（轻透呼吸感，完全无色块边缘）
        val breath = (sin(timeSeconds * 0.38f) + 1f) * 0.5f
        val currentAmbient = (ambientAlpha * alphaMultiplier * (0.72f + breath * 0.24f)).coerceIn(0f, 0.28f)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    outerMistColor.copy(alpha = currentAmbient),
                    midMistColor.copy(alpha = currentAmbient * 0.62f),
                    outerMistColor.copy(alpha = currentAmbient * 0.18f),
                    Color.Transparent,
                ),
                startY = 0f,
                endY = h * 0.84f,
            ),
            size = size,
        )

        // 2. 多道平流羽化雾带（横向真实拉伸、四向平滑淡出）
        for (spec in MIST_RIBBON_SPECS) {
            val ribbonW = w * spec.widthFrac
            val period = w + ribbonW * 0.9f
            val cx = ((timeSeconds * spec.speedDp * dpx + period * spec.phaseFrac) % period) - ribbonW * 0.35f
            val cy = h * spec.yFrac
            drawMistRibbon(
                centerX = cx,
                centerY = cy,
                width = ribbonW,
                height = spec.heightDp * dpx,
                alpha = (ribbonAlpha * spec.alphaFactor * alphaMultiplier).coerceIn(0f, 0.65f),
                coreColor = coreMistColor,
                midColor = midMistColor,
                outerColor = outerMistColor,
                time = timeSeconds + spec.wavePhase,
            )
        }

        // 3. 霾天气专属：慢速飘浮的微弱暖灰气溶胶浮尘光点（与清冷山雾形成一眼可辨的质感区分）
        if (isHaze && hazeMotes.isNotEmpty()) {
            val moteColor = if (isDarkBackdrop) Color(0xFFD7CCC8) else Color(0xFFA1887F)
            val moteScale = intensity.coerceIn(0.4f, 1.0f) * (if (isDarkBackdrop) 0.72f else 0.92f)
            for (m in hazeMotes) {
                val mx = ((m.xFrac * w + timeSeconds * m.speedDp * dpx) % (w + 32f * dpx)) - 16f * dpx
                val my = m.yFrac * h + sin(timeSeconds * 0.65f + m.phase) * 7f * dpx
                val pulse = 0.65f + 0.35f * sin(timeSeconds * 1.1f + m.phase)
                drawCircle(
                    color = moteColor.copy(alpha = m.alpha * moteScale * pulse),
                    radius = m.radiusDp * dpx,
                    center = Offset(mx, my),
                )
            }
        }
    }
}

private fun DrawScope.drawMistRibbon(
    centerX: Float,
    centerY: Float,
    width: Float,
    height: Float,
    alpha: Float,
    coreColor: Color,
    midColor: Color,
    outerColor: Color,
    time: Float,
) {
    if (alpha <= 0.005f || height <= 0f) return

    val wave = sin(time * 0.42f) * height * 0.09f
    val actualY = centerY + wave
    val radius = height * 0.65f
    val scaleX = (width / (radius * 2f)).coerceIn(2.2f, 4.8f)

    withTransform({
        scale(scaleX = scaleX, scaleY = 0.84f, pivot = Offset(centerX, actualY))
    }) {
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to coreColor.copy(alpha = alpha * 0.72f),
                0.35f to midColor.copy(alpha = alpha * 0.56f),
                0.66f to outerColor.copy(alpha = alpha * 0.24f),
                0.88f to outerColor.copy(alpha = alpha * 0.04f),
                1.0f to Color.Transparent,
                center = Offset(centerX, actualY),
                radius = radius,
            ),
            radius = radius,
            center = Offset(centerX, actualY),
        )
    }
}

/* ========================================================================= */
/*                     7. 沙尘暴与浮尘风沙幕墙系统 (🌪️ SAND / DUST)           */
/* ========================================================================= */

private class SandParticle(
    var x: Float,
    var y: Float,
    val initXFrac: Float,
    val initYFrac: Float,
    val length: Float,
    val radius: Float,
    val speed: Float,
    val alpha: Float,
    val isGrit: Boolean,
)

@Composable
private fun CinematicSandstormCanvas(
    isDust: Boolean = false,
    isDarkBackdrop: Boolean = false,
) {
    val density = LocalDensity.current
    val streakCount = if (isDust) 24 else 42
    val gritCount = if (isDust) 18 else 28
    val speedScale = if (isDust) 0.62f else 1.22f

    val particles = remember(isDust, density.density) {
        val rnd = Random(9401 + if (isDust) 1 else 2)
        val dpx = density.density
        val list = ArrayList<SandParticle>(streakCount + gritCount)
        repeat(streakCount) {
            list.add(
                SandParticle(
                    x = -1f,
                    y = -1f,
                    initXFrac = rnd.nextFloat(),
                    initYFrac = rnd.nextFloat(),
                    length = (rnd.nextFloat() * (if (isDust) 10f else 18f) + 7f) * dpx,
                    radius = (if (isDust) 1.15f else 1.45f) * dpx,
                    speed = (rnd.nextFloat() * 540f + 460f) * speedScale * dpx,
                    alpha = rnd.nextFloat() * (if (isDust) 0.24f else 0.36f) + 0.16f,
                    isGrit = false,
                )
            )
        }
        repeat(gritCount) {
            list.add(
                SandParticle(
                    x = -1f,
                    y = -1f,
                    initXFrac = rnd.nextFloat(),
                    initYFrac = rnd.nextFloat(),
                    length = 0f,
                    radius = (0.9f + rnd.nextFloat() * 1.1f) * dpx,
                    speed = (rnd.nextFloat() * 340f + 260f) * speedScale * dpx,
                    alpha = rnd.nextFloat() * (if (isDust) 0.22f else 0.32f) + 0.14f,
                    isGrit = true,
                )
            )
        }
        list
    }

    val simRandom = remember { Random(4419) }
    val simState = remember(particles) { SimpleSimState() }
    var frameTicker by remember { mutableLongStateOf(0L) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner, particles) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastFrameNanos = 0L
            while (isActive) {
                withFrameNanos { nowNanos ->
                    if (lastFrameNanos == 0L) {
                        lastFrameNanos = nowNanos
                        return@withFrameNanos
                    }
                    val delta = ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastFrameNanos = nowNanos
                    simState.elapsedSeconds += delta

                    if (simState.viewportInitialized) {
                        val gust = 1.0f + sin(simState.elapsedSeconds * 1.1f) * 0.20f
                        for (s in particles) {
                            s.x += s.speed * 1.32f * gust * delta
                            s.y += s.speed * 0.30f * delta
                        }
                    }
                    frameTicker = nowNanos
                }
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        if (frameTicker < 0) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        if (!simState.viewportInitialized) {
            for (s in particles) {
                s.x = s.initXFrac * w
                s.y = s.initYFrac * h
            }
            simState.viewportInitialized = true
        }

        val elapsedSeconds = simState.elapsedSeconds

        val dpx = density.density
        val washColor = when {
            isDarkBackdrop && isDust -> Color(0xFF5D4037)
            isDarkBackdrop -> Color(0xFF8D5524)
            isDust -> Color(0xFFBCAAA4)
            else -> Color(0xFFFFB74D)
        }
        val veilColor = when {
            isDarkBackdrop && isDust -> Color(0xFF8D6E63)
            isDarkBackdrop -> Color(0xFFD49A6A)
            isDust -> Color(0xFFD7CCC8)
            else -> Color(0xFFFFCC80)
        }
        val streakColor = when {
            isDarkBackdrop && isDust -> Color(0xFFBCAAA4)
            isDarkBackdrop -> Color(0xFFFFCC80)
            isDust -> Color(0xFFA1887F)
            else -> Color(0xFFE69A3A)
        }
        val washAlpha = (if (isDust) 0.09f else 0.15f) * (if (isDarkBackdrop) 0.85f else 1.0f)

        // 1. 沙尘/浮尘渐层暖黄低气压幕墙
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    washColor.copy(alpha = washAlpha),
                    washColor.copy(alpha = washAlpha * 0.58f),
                    washColor.copy(alpha = washAlpha * 0.16f),
                ),
                startY = 0f,
                endY = h,
            ),
            size = size,
        )

        // 2. 两道疾掠风沙尘幕带（增强大风卷沙质感）
        val veilAlpha = (if (isDust) 0.12f else 0.22f) * (if (isDarkBackdrop) 0.65f else 1.0f)
        val veilSpan = w * 2.1f
        for (i in 0..1) {
            val speed = (if (isDust) 34f else 68f) * (1f + i * 0.35f) * dpx
            val cx = ((elapsedSeconds * speed + veilSpan * (0.25f + i * 0.48f)) % veilSpan) - w * 0.55f
            val cy = h * (0.24f + i * 0.28f)
            val r = h * (0.17f + i * 0.04f)
            withTransform({
                rotate(degrees = 10f, pivot = Offset(cx, cy))
                scale(scaleX = 3.2f, scaleY = 0.68f, pivot = Offset(cx, cy))
            }) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to veilColor.copy(alpha = veilAlpha),
                        0.52f to veilColor.copy(alpha = veilAlpha * 0.42f),
                        1.0f to Color.Transparent,
                        center = Offset(cx, cy),
                        radius = r,
                    ),
                    radius = r,
                    center = Offset(cx, cy),
                )
            }
        }

        // 3. 风切沙线与悬浮砂砾微粒（零着色器分配）
        val particleBoost = if (isDarkBackdrop) 0.85f else 1.0f
        for (s in particles) {
            if (s.x > w + s.length + 24f * dpx) {
                s.x = -s.length - simRandom.nextFloat() * 64f * dpx
                s.y = simRandom.nextFloat() * h
            }
            if (s.y > h + 16f * dpx) {
                s.y = -12f * dpx
            }

            val effAlpha = (s.alpha * particleBoost).coerceIn(0f, 0.72f)
            if (s.isGrit) {
                drawCircle(
                    color = streakColor.copy(alpha = effAlpha),
                    radius = s.radius,
                    center = Offset(s.x, s.y),
                )
            } else {
                drawLine(
                    color = streakColor.copy(alpha = effAlpha),
                    start = Offset(s.x, s.y),
                    end = Offset(s.x + s.length * 1.32f, s.y + s.length * 0.30f),
                    strokeWidth = s.radius,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}
