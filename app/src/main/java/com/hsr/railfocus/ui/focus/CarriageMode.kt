package com.hsr.railfocus.ui.focus

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.OrientationEventListener
import android.view.Surface.ROTATION_270
import android.view.Surface.ROTATION_90
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.hsr.railfocus.ui.theme.RailDarkColorScheme
import kotlinx.coroutines.delay
import kotlin.math.abs

internal class CarriageMode(
    val landscape: Boolean = false,
    val rotateInPlace: Boolean = false,
    val onRotate: () -> Unit = {},
)

/** 仅在专注期间跟随手机。手动旋转后，等手机也转到目标方向再交还给传感器。 */
@Composable
internal fun rememberCarriageMode(state: FocusSessionUiState): CarriageMode {
    if (state.isCompleted || state.isStopped) return CarriageMode()

    val config = LocalConfiguration.current
    val landscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    val activity = LocalActivity.current
    // 分屏和大屏窗口可能不接受方向请求。仍可展开或退出，避免返回键被困在车厢中。
    if (activity == null || activity.isInMultiWindowMode || config.smallestScreenWidthDp >= 600) {
        var expanded by remember(landscape) { mutableStateOf(landscape) }
        return CarriageMode(expanded, rotateInPlace = expanded && !landscape) { expanded = !expanded }
    }

    val originalOrientation = rememberSaveable { activity.requestedOrientation }
    var manualLandscape by rememberSaveable { mutableStateOf<Boolean?>(null) }

    DisposableEffect(activity) {
        onDispose {
            if (!activity.isChangingConfigurations) {
                activity.requestedOrientation = originalOrientation
            }
        }
    }

    LaunchedEffect(activity, manualLandscape) {
        val target = when (manualLandscape) {
            true -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            false -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            null -> ActivityInfo.SCREEN_ORIENTATION_SENSOR
        }
        if (activity.requestedOrientation != target) activity.requestedOrientation = target
    }

    if (manualLandscape == landscape) {
        var aligned by remember { mutableStateOf(false) }
        LifecycleResumeEffect(activity, landscape) {
            val listener = object : OrientationEventListener(activity) {
                override fun onOrientationChanged(orientation: Int) {
                    // 传感器角度以设备的自然方向为基准，横向原生屏也按当前显示轴判断。
                    val rotation = activity.display?.rotation ?: return
                    val quarterTurn = rotation == ROTATION_90 || rotation == ROTATION_270
                    val angleFromSide = abs(orientation % 180 - 90)
                    val deviation = if (quarterTurn) angleFromSide else 90 - angleFromSide
                    aligned = orientation != ORIENTATION_UNKNOWN && deviation <= 20
                }
            }
            if (listener.canDetectOrientation()) listener.enable()
            onPauseOrDispose {
                listener.disable()
                aligned = false
            }
        }
        LaunchedEffect(aligned) {
            if (aligned) {
                // 等系统方向判定稳定，避免刚转正又跳回之前的方向。
                delay(400L)
                manualLandscape = null
            }
        }
    }
    return CarriageMode(landscape) { manualLandscape = !landscape }
}

internal val LocalCarriageRotatedInPlace = staticCompositionLocalOf { false }

@Composable
internal fun LandscapeCarriage(mode: CarriageMode, isNight: Boolean, content: @Composable () -> Unit) {
    ImmersiveCarriageEffect()
    val colors = if (isNight) RailDarkColorScheme else MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.surfaceContainerLow) {
        Box(
            modifier = if (mode.rotateInPlace) Modifier.rotateCarriageInPlace() else Modifier,
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalCarriageRotatedInPlace provides mode.rotateInPlace) {
                MaterialTheme(colorScheme = colors, content = content)
            }
        }
    }
}

/** 窗口本身不能旋转时，先交换可用宽高，再连同车厢控件和手势一起转动。 */
private fun Modifier.rotateCarriageInPlace() = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val child = measurable.measure(Constraints.fixed(height, width))
    layout(width, height) {
        child.placeWithLayer((width - height) / 2, (height - width) / 2) { rotationZ = 90f }
    }
}

/** 横屏时为车窗腾出高度，边缘轻扫仍可暂时唤出系统栏。 */
@Composable
private fun ImmersiveCarriageEffect() {
    val controller = LocalActivity.current?.window?.insetsController ?: return
    DisposableEffect(controller) {
        val behavior = controller.systemBarsBehavior
        val bars = WindowInsets.Type.systemBars()
        controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(bars)
        onDispose {
            controller.systemBarsBehavior = behavior
            controller.show(bars)
        }
    }
}
