package com.hsr.railfocus.ui.home.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.components.RailInlineSheet
import com.hsr.railfocus.ui.components.RailModalBottomSheet
import com.hsr.railfocus.ui.components.RailSheetAnchor
import com.hsr.railfocus.ui.components.RailTransitionContent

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
    inPlace: Boolean = false,
    content: @Composable () -> Unit,
) {
    val anchor = RailSheetAnchor(origin, 28.dp, MaterialTheme.colorScheme.secondaryContainer)
    val body: @Composable () -> Unit = {
        CompositionLocalProvider(LocalHomeSheet provides sheetState) {
            RailTransitionContent(enabled = !origin.isEmpty, content = content)
        }
    }
    if (inPlace) {
        var closing by remember { mutableStateOf(false) }
        RailInlineSheet(
            modifier = modifier,
            sheet = sheetState,
            halfHeight = true,
            anchor = anchor,
            closing = closing,
            onClose = { closing = true },
            onDismiss = onDismiss,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            handleColor = MaterialTheme.colorScheme.outlineVariant,
            expandedRadius = 28.dp,
            content = body,
        )
        return
    }
    RailModalBottomSheet(
        sheetState = sheetState,
        onDismiss = onDismiss,
        modifier = modifier.fillMaxHeight(),
        anchor = anchor,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        handleColor = MaterialTheme.colorScheme.outlineVariant,
        // 原生抽屉会扣掉距屏顶的偏移，半屏不留空，全屏时把手避开状态栏。
        contentWindowInsets = { WindowInsets.statusBars },
        content = body,
    )
}
