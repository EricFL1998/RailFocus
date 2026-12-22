package com.hsr.railfocus.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.os.PowerManager
import android.provider.Settings

/**
 * Rail Focus 统一动效 token（Material 3 Expressive 弹性物理体系）。
 */
object Motion {
    const val Instant = 90
    const val Fast = 160
    const val Base = 240
    const val Scene = 480
    const val Stagger = 28

    /** 按压回弹：带轻微过冲，手感弹而不软 */
    val press = spring<Float>(dampingRatio = 0.55f, stiffness = 900f)

    /** 吸附归位：卡片、滑块、列表项 */
    val settle = spring<Float>(dampingRatio = 0.78f, stiffness = 420f)

    /** Material 3 Expressive 空间变形弹簧（容器形状/尺寸变化） */
    val expressiveSpatial = spring<Float>(dampingRatio = 0.68f, stiffness = 500f)

    /** Material 3 Expressive 视觉属性过渡（颜色/透明度） */
    val expressiveEffect = spring<Float>(dampingRatio = 1f, stiffness = 800f)

    /** 呼吸、怠速、跟随 */
    val float = spring<Float>(dampingRatio = 0.9f, stiffness = 180f)

    fun <T> enter() = tween<T>(Base, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
    fun <T> scene() = tween<T>(Scene, easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f))
}

/** 系统「移除动画」或省电模式开关。true 时装饰动画应降级为静态或极短淡入。 */
val LocalReduceMotion = compositionLocalOf { false }

@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val reduced = remember { androidx.compose.runtime.mutableStateOf(shouldReduceMotion(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                reduced.value = shouldReduceMotion(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        reduced.value = shouldReduceMotion(context)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return reduced.value
}

private fun shouldReduceMotion(context: Context): Boolean {
    val animatorScale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )
    if (animatorScale == 0f) return true
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    return powerManager?.isPowerSaveMode == true
}

/**
 * 统一按压反馈：0.965 缩放 + 过冲回弹。
 * 替换各组件散落的 scale 逻辑。
 */
fun Modifier.pressScale(
    source: MutableInteractionSource,
    pressedScale: Float = 0.965f,
): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (reduceMotion) tween(Motion.Instant) else Motion.press,
        label = "press_scale",
    )
    graphicsLayer { scaleX = scale; scaleY = scale }
}
