package com.hsr.railfocus.ui.components.weather

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.domain.model.isNightNow
import com.hsr.railfocus.domain.service.WeatherManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import javax.inject.Inject

@HiltViewModel
internal class MapWeatherViewModel @Inject constructor(manager: WeatherManager) : ViewModel() {
    val activeWeather = manager.activeWeather
    val condition = manager.activeCondition
    val coordinates = manager.activeCoordinates
}

/** 地图上的天气在操作控件下方。 */
@Composable
internal fun MapWeatherLayer(
    visible: Boolean = true,
    boundedToMap: Boolean = false,
    viewModel: MapWeatherViewModel = hiltViewModel(),
) {
    val condition by viewModel.condition.collectAsStateWithLifecycle()
    val active = if (visible) condition else null
    val isNight = when (active) {
        WeatherCondition.CLEAR, WeatherCondition.CLOUDY -> {
            val coordinates by viewModel.coordinates.collectAsStateWithLifecycle()
            rememberNightAt(coordinates)
        }
        else -> false
    }

    WeatherAnimationOverlay(
        condition = active,
        isNight = isNight,
        boundedToMap = boundedToMap,
        visible = visible,
    )
}

/** 只包住次级内容，不改变布局或接收点击。主按钮、弹窗和车票独立绘制在外面。 */
@Composable
internal fun WeatherPanel(
    condition: WeatherCondition? = hiltViewModel<MapWeatherViewModel>().condition.collectAsStateWithLifecycle().value,
    fillSheet: Boolean = false,
    visible: Boolean = true,
    paused: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box {
        content()
        if (!visible) return@Box
        // 地图上的日光、星空不重复绘制。没有面板天气时也不创建空的全屏透明层。
        when (condition) {
            null, WeatherCondition.UNKNOWN, WeatherCondition.CLEAR,
            WeatherCondition.CLOUDY, WeatherCondition.OVERCAST -> return@Box
            else -> Unit
        }
        // 首页抽屉按整窗高度布局，正文上方还有把手和动态状态栏留白。
        // 天气与正文底部对齐，向上延伸到抽屉圆角内，不改变正文的测量或手势区。
        val coverage = if (fillSheet) {
            val height = LocalWindowInfo.current.containerSize.height
            Modifier.wrapContentHeight(Alignment.Bottom, unbounded = true)
                .height(with(LocalDensity.current) { height.toDp() })
        } else Modifier
        CompositionLocalProvider(LocalWeatherPaused provides paused) {
            WeatherAnimationOverlay(
                condition = condition,
                isNight = false,
                modifier = Modifier.matchParentSize().then(coverage).graphicsLayer {
                    // 抽屉变形已有合成层，天气按绘制指令衰减即可，避免再申请整窗离屏缓冲。
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = 0.42f
                    clip = true
                },
            )
        }
    }
}

@Composable
internal fun rememberNightAt(coordinates: Pair<Double, Double>): Boolean {
    val owner = LocalLifecycleOwner.current
    val initial = remember { isNightNow(coordinates.first, coordinates.second) }
    return produceState(initialValue = initial, key1 = owner, key2 = coordinates) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = isNightNow(coordinates.first, coordinates.second)
                delay(60_000L)
            }
        }
    }.value
}
