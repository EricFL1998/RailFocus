package com.hsr.railfocus.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.RailSmoothShape

/** 保留系统拖动和吸附，圆角跟随展开状态变化，把手在停稳时回弹。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RailModalBottomSheet(
    sheetState: SheetState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    expandedRadius: Dp = 28.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    handleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    content: @Composable () -> Unit,
) {
    val reduced = LocalReduceMotion.current
    val target = sheetState.targetValue
    val radius by animateDpAsState(
        targetValue = when (target) {
            SheetValue.Hidden -> expandedRadius + 20.dp
            SheetValue.PartiallyExpanded -> expandedRadius + 8.dp
            SheetValue.Expanded -> expandedRadius
        },
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.62f, stiffness = 380f),
        label = "rail_sheet_radius",
    )
    // 原生把手外层是矩形点击区，只替换该区域的水波纹，抽屉内容沿用原配置。
    val contentRipple = LocalRippleConfiguration.current
    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            modifier = modifier,
            shape = RailSmoothShape(radius, topOnly = true),
            containerColor = containerColor,
            contentWindowInsets = contentWindowInsets,
            dragHandle = { RailSheetHandle(moving = sheetState.currentValue != target, color = handleColor) },
        ) {
            CompositionLocalProvider(LocalRippleConfiguration provides contentRipple, content = content)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RailSheetHandle(moving: Boolean, color: Color) {
    val reduced = LocalReduceMotion.current
    val stretch = animateFloatAsState(
        targetValue = if (moving && !reduced) 1f else 0f,
        animationSpec = when {
            reduced -> snap()
            moving -> Motion.expressiveEffect
            else -> Motion.press
        },
        label = "rail_sheet_handle",
    )
    BottomSheetDefaults.DragHandle(
        modifier = Modifier.graphicsLayer {
            scaleX = 1f + 0.22f * stretch.value
            scaleY = 1f - 0.12f * stretch.value
        },
        color = color,
    )
}
