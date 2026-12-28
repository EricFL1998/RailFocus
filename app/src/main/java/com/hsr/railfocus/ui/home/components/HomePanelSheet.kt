package com.hsr.railfocus.ui.home.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hsr.railfocus.ui.components.RailModalBottomSheet
import com.hsr.railfocus.ui.components.RailSheetAnchor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomePanelSheet(
    sheetState: SheetState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: RailSheetAnchor? = null,
    content: @Composable () -> Unit,
) {
    RailModalBottomSheet(
        sheetState = sheetState,
        onDismiss = onDismiss,
        modifier = modifier.fillMaxHeight(),
        anchor = anchor,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        handleColor = MaterialTheme.colorScheme.outlineVariant,
        // 原生抽屉会扣掉距屏顶的偏移，半屏不留空，全屏时把手避开状态栏。
        contentWindowInsets = { WindowInsets.statusBars },
        content = content,
    )
}
