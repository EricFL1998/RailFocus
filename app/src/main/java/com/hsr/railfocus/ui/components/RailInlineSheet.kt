package com.hsr.railfocus.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.RailSmoothShape
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 将面板放在已有窗口中，拖动、嵌套滚动和吸附仍由 Material 处理。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RailInlineSheet(
    anchor: RailSheetAnchor,
    closing: Boolean,
    onClose: () -> Unit,
    onDismiss: () -> Unit,
    containerColor: Color,
    handleColor: Color,
    expandedRadius: Dp,
    modifier: Modifier = Modifier,
    sheet: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    halfHeight: Boolean = false,
    preferredPeekHeight: Dp? = null,
    dismissOnExpandedTap: Boolean = false,
    active: Boolean = true,
    swipeEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val heightPx = LocalWindowInfo.current.containerSize.height
    val density = LocalDensity.current
    val statusBars = WindowInsets.statusBars
    // 只有把手真正进入状态栏区域才改变正文高度。半屏开合过程中不随每帧偏移重新测量整张抽屉。
    val handleInset by remember(sheet, halfHeight, statusBars, density) {
        derivedStateOf {
            if (halfHeight && sheet.hasExpandedState) {
                (statusBars.getTop(density) - sheet.requireOffset().toInt().coerceAtLeast(0)).coerceAtLeast(0)
            } else 0
        }
    }
    val scaffold = rememberBottomSheetScaffoldState(sheet)
    var opening by remember(sheet) { mutableStateOf(halfHeight && !sheet.isVisible) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val finish by rememberUpdatedState(onDismiss)
    val isClosing by rememberUpdatedState(closing)
    val expanded = sheet.currentValue == SheetValue.Expanded
    val partial = sheet.hasPartiallyExpandedState
    val toggle: () -> Unit = {
        when {
            !expanded -> scope.launch { sheet.expand() }
            partial -> scope.launch { sheet.partialExpand() }
            else -> onClose()
        }
    }
    BackHandler(enabled = active) {
        if (expanded && partial) scope.launch { sheet.partialExpand() } else onClose()
    }
    if (active) LaunchedEffect(sheet) {
        snapshotFlow { sheet.hasExpandedState }.first { it }
        try {
            if (!sheet.isVisible) sheet.show()
        } finally {
            // 吸附完成或被手势打断后，立即交还给可拖动的原生面板。
            opening = false
        }
    }
    if (active) LaunchedEffect(sheet) {
        snapshotFlow { sheet.targetValue }.first { it != SheetValue.Hidden }
        snapshotFlow { sheet.currentValue == SheetValue.Hidden && sheet.targetValue == SheetValue.Hidden }
            .first { it }
        if (!isClosing) finish()
    }
    val transform = if (active) {
        Modifier.railSheetTransform(anchor, sheet, closing, onDismiss, containerColor, expandedRadius, size) { opening }
    } else Modifier
    BottomSheetScaffold(
        scaffoldState = scaffold,
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .then(transform),
        containerColor = Color.Transparent,
        sheetContainerColor = containerColor,
        sheetShape = RailSmoothShape(expandedRadius, topOnly = true),
        sheetPeekHeight = if (halfHeight) preferredPeekHeight ?: with(density) { (heightPx / 2).toDp() } else 0.dp,
        sheetDragHandle = null,
        sheetSwipeEnabled = swipeEnabled,
        sheetContent = {
            Column(Modifier.fillMaxWidth().onSizeChanged { size = it }) {
                Box(
                    Modifier.fillMaxWidth()
                        .layout { measurable, constraints ->
                            val handle = measurable.measure(constraints)
                            val top = handleInset
                            layout(handle.width, handle.height + top) { handle.place(0, top) }
                        }
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = if (expanded && dismissOnExpandedTap) onClose else toggle,
                        )
                        .semantics {
                            dismiss {
                                onClose()
                                true
                            }
                            if (expanded && partial) collapse {
                                toggle()
                                true
                            }
                            if (!expanded) expand {
                                toggle()
                                true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    RailSheetHandle(moving = sheet.currentValue != sheet.targetValue, color = handleColor)
                }
                content()
            }
        },
    ) {
        Box(
            Modifier.fillMaxSize().clickable(
                interactionSource = null,
                indication = null,
                onClickLabel = stringResource(R.string.action_close),
                onClick = onClose,
            ),
        )
    }
}
