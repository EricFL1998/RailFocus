package com.hsr.railfocus.ui.settings

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.ui.components.RailModalBottomSheet
import com.hsr.railfocus.ui.components.RailPageFromSheet
import com.hsr.railfocus.ui.components.RailSheetAnchor
import com.hsr.railfocus.ui.components.RailTransitionContent

@Composable
internal fun FocusScenesFromMy(
    origin: Rect,
    onDismiss: () -> Unit,
    content: @Composable (back: () -> Unit) -> Unit,
) {
    RailPageFromSheet(
        anchor = RailSheetAnchor(origin, 22.dp, MaterialTheme.colorScheme.primaryContainer),
        onDismiss = onDismiss,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SceneEditorSheet(
    origin: Rect,
    creating: Boolean,
    onDismiss: () -> Unit,
    onSave: (FocusType) -> Unit,
    content: @Composable (cancel: () -> Unit, save: (FocusType) -> Unit) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var closing by remember { mutableStateOf(false) }
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val cancel = { closing = true }
    RailModalBottomSheet(
        onDismiss = onDismiss,
        sheetState = sheet,
        expandedRadius = 36.dp,
        handleColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        anchor = RailSheetAnchor(
            origin,
            if (creating) 24.dp else 28.dp,
            if (creating) MaterialTheme.colorScheme.primary else surface,
        ),
        closing = closing,
    ) {
        RailTransitionContent(Modifier.fillMaxHeight(0.88f), enabled = !origin.isEmpty) {
            content(cancel) { draft ->
                if (!closing) {
                    closing = true
                    onSave(draft)
                }
            }
        }
    }
}
