package com.hsr.railfocus.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * 只改变绘制层。排版、读屏、单位和点击目标始终使用最新的真实数值。
 * 独立读数可响应轻点，不消费触摸事件，也不为纯文本增加按钮语义。
 */
@Composable
internal fun Modifier.railNumberMotion(value: Any? = null, tapFeedback: Boolean = false): Modifier {
    if (LocalReduceMotion.current || (value == null && !tapFeedback)) return this
    val pulse = remember { Animatable(0f) }
    if (value != null) {
        val latest by rememberUpdatedState(value)
        LaunchedEffect(pulse) {
            snapshotFlow { latest }.drop(1).collectLatest { pulse.rebound() }
        }
    }
    val target = if (tapFeedback) {
        pointerInput(pulse) {
            coroutineScope {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                    if (up.id == down.id && (up.position - down.position).getDistance() <= viewConfiguration.touchSlop) {
                        launch { pulse.rebound() }
                    }
                }
            }
        }
    } else this
    return target.graphicsLayer {
        val amount = pulse.value
        scaleX = 1f + minOf(0.035f, 3.dp.toPx() / size.width.coerceAtLeast(1f)) * amount
        scaleY = 1f - 0.12f * amount
        translationY = minOf(1.dp.toPx(), size.height * 0.03f) * amount
    }
}
