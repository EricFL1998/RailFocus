package com.hsr.railfocus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.hsr.railfocus.ui.navigation.Screen
import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.domain.model.isNightNow
import com.hsr.railfocus.domain.service.WeatherManager
import com.hsr.railfocus.ui.components.weather.WeatherAnimationOverlay
import com.hsr.railfocus.ui.navigation.RailFocusNavGraph
import com.hsr.railfocus.service.FocusTimerService
import com.hsr.railfocus.ui.theme.RailFocusTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    @Inject
    lateinit var weatherManager: WeatherManager

    @OptIn(ExperimentalSharedTransitionApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by userPreferencesRepository.themeMode.collectAsStateWithLifecycle(initialValue = "auto")
            val darkTheme = when (themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            RailFocusTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val activeWeatherCondition by weatherManager.activeCondition.collectAsStateWithLifecycle()
                    val navController = rememberNavController()
                    val currentBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentDestination = currentBackStackEntry?.destination
                    var focusPhase by remember { mutableStateOf("None") }
                    var seatSelectionVisible by remember { mutableStateOf(false) }

                    // 生命周期感知的当地天文昼夜状态（按当前车站经纬度计算真实日出/日落，每分钟刷新）
                    val activeCoordinates by weatherManager.activeCoordinates.collectAsStateWithLifecycle()
                    val lifecycleOwner = LocalLifecycleOwner.current
                    val isNight by produceState(
                        initialValue = isNightNow(activeCoordinates.first, activeCoordinates.second),
                        key1 = lifecycleOwner,
                        key2 = activeCoordinates,
                    ) {
                        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                            while (true) {
                                value = isNightNow(activeCoordinates.first, activeCoordinates.second)
                                delay(60_000L)
                            }
                        }
                    }

                    // 设置、专注场景管理、总旅程视图与年度总结页不覆盖动态天气粒子
                    val isWeatherExcluded = currentDestination?.let { dest ->
                        dest.hasRoute<Screen.Settings>() ||
                            dest.hasRoute<Screen.FocusTypeSettings>() ||
                            dest.hasRoute<Screen.AllJourneys>() ||
                            dest.hasRoute<Screen.Onboarding>() ||
                            dest.hasRoute<Screen.AnnualSummary>()
                    } ?: false

                    Box(modifier = Modifier.fillMaxSize()) {
                        SharedTransitionLayout {
                            RailFocusNavGraph(
                                navController = navController,
                                sharedTransitionScope = this,
                                onHomePhaseChanged = { focusPhase = it },
                                onSeatSelectionVisibilityChanged = { seatSelectionVisible = it },
                            )
                        }

                        // 全局动态天气动画浮层（下雨、下雪、雷雨、沙尘等，完全透传触摸交互）
                        // 在专注页限定在地图可视区域上方柔和渐隐，避免遮挡底部 Material 3 Expressive 专注卡片
                        WeatherAnimationOverlay(
                            condition = if (!isWeatherExcluded && focusPhase != "CheckIn" && !seatSelectionVisible) activeWeatherCondition else null,
                            isNight = isNight,
                            boundedToMap = focusPhase == "FocusSession",
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 服务据此判断应用是否在前台：前台完成旅程时不再弹"已到达"通知
        FocusTimerService.isAppInForeground = true
    }

    override fun onPause() {
        super.onPause()
        FocusTimerService.isAppInForeground = false
    }
}
