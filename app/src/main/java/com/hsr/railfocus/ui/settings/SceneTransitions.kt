package com.hsr.railfocus.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.hsr.railfocus.ui.components.RailModalBottomSheet
import com.hsr.railfocus.ui.components.RailMotionWindow
import com.hsr.railfocus.ui.components.RailSheetAnchor
import com.hsr.railfocus.ui.components.RailTransitionContent
import com.hsr.railfocus.ui.components.railContainerTransform
import com.hsr.railfocus.ui.theme.LocalReduceMotion

internal val SceneWindowProperties = DialogProperties(
    usePlatformDefaultWidth = false,
    decorFitsSystemWindows = false,
    dismissOnBackPress = false,
    dismissOnClickOutside = false,
)

/** 「我的」和管理页处在不同的窗口，使用屏幕坐标，让原来的抽屉始终留在原地。 */
@Composable
internal fun FocusScenesFromMy(
    origin: Rect,
    onDismiss: () -> Unit,
    content: @Composable (back: () -> Unit) -> Unit,
) {
    RailMotionWindow()
    var position by remember { mutableStateOf(Offset.Zero) }
    var closing by remember { mutableStateOf(false) }
    val reduced = LocalReduceMotion.current || origin.isEmpty
    val expansion = remember { Animatable(if (reduced) 1f else 0f) }
    val back = { closing = true }
    BackHandler(onBack = back)
    LaunchedEffect(closing, reduced) {
        val target = if (closing) 0f else 1f
        if (reduced) expansion.snapTo(target) else expansion.animateTo(
            target,
            spring(dampingRatio = 0.86f, stiffness = if (closing) 350f else 240f, visibilityThreshold = 0.001f),
        )
        if (closing) onDismiss()
    }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { position = it.positionOnScreen() }
            .railContainerTransform(
                origin = origin.translate(-position),
                radius = 32.dp,
                from = MaterialTheme.colorScheme.primaryContainer,
                to = MaterialTheme.colorScheme.background,
                progress = { expansion.value },
            ),
    ) {
        content(back)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SceneEditorSheet(
    origin: Rect,
    creating: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    content: @Composable (cancel: () -> Unit, save: () -> Unit) -> Unit,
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
            content(cancel) {
                if (!closing) {
                    closing = true
                    onSave()
                }
            }
        }
    }
}
