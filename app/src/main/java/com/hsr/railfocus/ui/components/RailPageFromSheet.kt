package com.hsr.railfocus.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import kotlinx.coroutines.awaitCancellation

/** 返回沿同一轮廓收起，动画期间仍拦截触摸，避免点到抽屉。 */
@Composable
internal fun RailPageFromSheet(
    anchor: RailSheetAnchor,
    onDismiss: () -> Unit,
    active: Boolean = true,
    content: @Composable (back: () -> Unit) -> Unit,
) {
    var position by remember { mutableStateOf(Offset.Zero) }
    var closing by remember { mutableStateOf(false) }
    val reduced = LocalReduceMotion.current || anchor.bounds.isEmpty
    val expansion = remember { Animatable(if (active && reduced) 1f else 0f) }
    val back = { closing = true }
    BackHandler(enabled = active, onBack = back)
    if (active) LaunchedEffect(closing, reduced) {
        val target = if (closing) 0f else 1f
        if (reduced) expansion.snapTo(target) else expansion.animateTo(
            target,
            spring(dampingRatio = 0.86f, stiffness = if (closing) 350f else 240f, visibilityThreshold = 0.001f),
        )
        if (closing) onDismiss()
    }
    val transform = if (active) {
        Modifier
            .pointerInput(Unit) { awaitCancellation() }
            .onGloballyPositioned { position = it.positionOnScreen() }
            .railContainerTransform(
                origin = anchor.bounds.translate(-position),
                radius = anchor.radius,
                from = anchor.color,
                to = MaterialTheme.colorScheme.background,
                progress = { expansion.value },
            )
    } else Modifier
    Box(Modifier.fillMaxSize().then(transform)) {
        content(back)
    }
}
