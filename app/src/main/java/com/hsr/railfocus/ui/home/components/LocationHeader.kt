package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.WeatherInfo
import com.hsr.railfocus.domain.model.weatherConditionIcon
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.ui.theme.LocalReduceMotion

/**
 * 首页左上角位置信息头部组件
 *
 * 显示问候语、城市名称、车站名称，以及可选的右侧实时天气与气温
 * Material 3 Expressive 风格：圆角 Surface、半透明背景、投影
 */
@Composable
fun LocationHeader(
    greeting: String,
    cityName: String,
    stationName: String,
    weatherInfo: WeatherInfo? = null,
    isNight: Boolean = com.hsr.railfocus.domain.model.isNightNow(),
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current

    val radius = 30.dp
    val inset = 12.dp
    Surface(
        modifier = modifier,
        shape = RailSmoothShape(radius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = inset, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val primaryColor = MaterialTheme.colorScheme.primary
            val beaconContainer = MaterialTheme.colorScheme.primaryContainer

            // 车站定位信标动画（尊重减弱动效/省电模式，并在 drawBehind 阶段重绘消除重组）
            val pulse = if (reduceMotion) {
                null
            } else {
                val infiniteTransition = rememberInfiniteTransition(label = "beacon")
                infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(2600, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "beacon_pulse"
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .drawBehind {
                        val maxRadius = size.minDimension / 2f
                        if (pulse != null) {
                            val pulseProgress = pulse.value
                            val currentRadius = maxRadius * (0.45f + 0.55f * pulseProgress)
                            val alpha = ((1f - pulseProgress) * 0.42f).coerceIn(0f, 0.42f)
                            drawCircle(
                                color = primaryColor.copy(alpha = alpha),
                                radius = currentRadius,
                            )
                        }
                        drawCircle(
                            color = beaconContainer,
                            radius = maxRadius * 0.72f,
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // 问候语：Expressive 加粗字重
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                // 长站名和大字号时整组换行，右侧天气仍保留自然宽度。
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = cityName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    BaselineAlignedIcon(
                        painterResId = R.drawable.ic_bullet_train,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        size = 15.dp,
                    )
                    Text(
                        text = stationName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 右侧天气模块：独立色调小胶囊，视觉层次更立体
            if (weatherInfo != null) {
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    shape = RailSmoothShape(radius - inset),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            imageVector = weatherConditionIcon(weatherInfo.condition, isNight = isNight),
                            contentDescription = weatherInfo.condition.label,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "${weatherInfo.temperatureC.toInt()}°",
                            modifier = Modifier.railNumberMotion(weatherInfo.temperatureC.toInt(), tapFeedback = true),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 将图标包裹在提供 FirstBaseline 对齐线的 Layout 中，
 * 使其与相邻文字基线对齐。
 */
@Composable
private fun BaselineAlignedIcon(
    painterResId: Int,
    contentDescription: String?,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Layout(
        modifier = modifier.size(size),
        content = {
            Image(
                painter = painterResource(id = painterResId),
                contentDescription = contentDescription,
                colorFilter = ColorFilter.tint(tint),
                modifier = Modifier.fillMaxSize(),
            )
        },
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(constraints)
        layout(
            placeable.width,
            placeable.height,
            alignmentLines = mapOf(FirstBaseline to placeable.height),
        ) {
            placeable.placeRelative(0, 0)
        }
    }
}


