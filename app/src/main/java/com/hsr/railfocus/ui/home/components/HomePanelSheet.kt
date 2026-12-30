package com.hsr.railfocus.ui.home.components

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.components.RailInlineSheet
import com.hsr.railfocus.ui.components.RailSheetAnchor
import com.hsr.railfocus.ui.components.RailTransitionContent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

// 仅隐藏的面板提供空闲判断，显示时为 null。
internal val LocalPanelPreparation = compositionLocalOf<(() -> Boolean)?> { null }

/** 按钮和展开动画共享同一组逻辑圆角，内侧小圆角不会在按下后突然变大。 */
internal enum class HomePanel(val startRadius: Dp, val endRadius: Dp) {
    MyJourneys(28.dp, 10.dp),
    Data(10.dp, 28.dp);

    val buttonShape = RoundedCornerShape(startRadius, endRadius, endRadius, startRadius)
}

/**
 * 地图就绪后错开两个面板的首屏排版。仅测量，不放置、绘制或接收输入。
 * 按下入口时提前准备，仍由点击决定是否打开。关闭即丢弃本次交互状态，下一次从半屏开始。
 */
@Composable
internal fun HomePanelSlot(
    open: Boolean,
    prepareWhen: () -> Boolean,
    delayMillis: Long,
    trigger: InteractionSource,
    content: @Composable () -> Unit,
) {
    var prepared by remember { mutableStateOf(false) }
    if (!open && !prepared) {
        if (prepareWhen()) LaunchedEffect(trigger, delayMillis) {
            withTimeoutOrNull(delayMillis) { trigger.interactions.first { it is PressInteraction.Press } }
            if (prepareWhen()) prepared = true
        }
        return
    }
    if (open && prepared) SideEffect { prepared = false }
    Layout(
        modifier = if (open) Modifier else Modifier.clearAndSetSemantics {},
        content = {
            CompositionLocalProvider(LocalPanelPreparation provides if (open) null else prepareWhen) {
                Box { content() }
            }
        },
    ) { children, constraints ->
        val panel = children.single().measure(constraints)
        layout(if (open) panel.width else constraints.minWidth, if (open) panel.height else constraints.minHeight) {
            if (open) panel.place(0, 0)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private val LocalHomeSheet = compositionLocalOf<SheetState?> { null }

/** 半屏以下的部分等上拉时再排版。长屏上若已露出一角则立即加载，收回半屏保留状态。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomePanelSection(content: @Composable () -> Unit) {
    val sheet = LocalHomeSheet.current
    if (sheet == null) {
        content()
        return
    }
    var visible by remember { mutableStateOf(false) }
    if (visible || sheet.targetValue == SheetValue.Expanded) {
        if (!visible) SideEffect { visible = true }
        RailTransitionContent(content = content)
    } else {
        Spacer(Modifier.fillMaxWidth().height(1.dp).onVisibilityChanged { if (it) visible = true })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomePanelSheet(
    sheetState: SheetState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    origin: Rect = Rect.Zero,
    panel: HomePanel = HomePanel.MyJourneys,
    preferredPeekHeight: Dp? = null,
    swipeEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val anchor = RailSheetAnchor(origin, panel.startRadius, MaterialTheme.colorScheme.secondaryContainer, panel.endRadius)
    val preparation = LocalPanelPreparation.current
    var closing by remember { mutableStateOf(false) }
    RailInlineSheet(
        modifier = modifier,
        sheet = sheetState,
        active = preparation == null,
        halfHeight = true,
        preferredPeekHeight = preferredPeekHeight,
        swipeEnabled = swipeEnabled,
        dismissOnExpandedTap = panel == HomePanel.Data,
        anchor = anchor,
        closing = closing,
        onClose = { closing = true },
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        handleColor = MaterialTheme.colorScheme.outlineVariant,
        expandedRadius = 28.dp,
    ) {
        CompositionLocalProvider(LocalHomeSheet provides sheetState) {
            RailTransitionContent(
                enabled = preparation != null || !origin.isEmpty,
                prepareWhen = preparation,
                content = content,
            )
        }
    }
}
