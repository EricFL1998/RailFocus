package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.RailSmoothShape

/** 两个首页抽屉共用原生拖动和吸附，圆角随展开程度变化，停稳时把手回弹。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomePanelSheet(
    sheetState: SheetState,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val reduced = LocalReduceMotion.current
    val target = sheetState.targetValue
    val radius by animateDpAsState(
        targetValue = when (target) {
            SheetValue.Hidden -> 48.dp
            SheetValue.PartiallyExpanded -> 36.dp
            SheetValue.Expanded -> 28.dp
        },
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.62f, stiffness = 380f),
        label = "home_sheet_radius",
    )
    // 原生把手外层是矩形点击区，只替换该区域的水波纹，抽屉内容沿用原配置。
    val contentRipple = LocalRippleConfiguration.current
    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            modifier = Modifier.fillMaxHeight(),
            shape = RailSmoothShape(radius, topOnly = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            // 原生抽屉会扣掉距屏顶的偏移，半屏不留空，全屏时把手避开状态栏。
            contentWindowInsets = { WindowInsets.statusBars },
            dragHandle = { HomePanelHandle(moving = sheetState.currentValue != target) },
        ) {
            CompositionLocalProvider(LocalRippleConfiguration provides contentRipple, content = content)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomePanelHandle(moving: Boolean) {
    val reduced = LocalReduceMotion.current
    val stretch = animateFloatAsState(
        targetValue = if (moving && !reduced) 1f else 0f,
        animationSpec = when {
            reduced -> snap()
            moving -> Motion.expressiveEffect
            else -> Motion.press
        },
        label = "home_sheet_handle",
    )
    BottomSheetDefaults.DragHandle(
        modifier = Modifier.graphicsLayer {
            scaleX = 1f + 0.22f * stretch.value
            scaleY = 1f - 0.12f * stretch.value
        },
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
internal fun homeCardShape(source: InteractionSource, radius: Dp): RailSmoothShape {
    val pressed by source.collectIsPressedAsState()
    val reduced = LocalReduceMotion.current
    val corner by animateDpAsState(
        targetValue = if (pressed && !reduced) radius * 0.7f else radius,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.62f, stiffness = 590f),
        label = "home_card_radius",
    )
    return RailSmoothShape(corner)
}
