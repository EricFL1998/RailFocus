package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.components.RailSheetAnchor
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DataPanelSheet(
    origin: Rect,
    openingMap: Boolean,
    onDismiss: () -> Unit,
    content: @Composable (mapButton: Modifier, expand: () -> Unit) -> Unit,
) {
    val sheet = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    val reduced = LocalReduceMotion.current
    var button by remember { mutableStateOf(Rect.Zero) }
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(openingMap, reduced) {
        if (openingMap) {
            if (!reduced && !button.isEmpty) reveal.animateTo(1f, tween(Motion.Base))
            onDismiss()
        }
    }
    // 直接露出底下正在拉远的同一张地图，不再同时播放抽屉下滑。
    val aperture = if (openingMap && !reduced) Modifier.drawWithCache {
        val path = Path()
        onDrawWithContent {
            val p = reveal.value
            val frame = lerp(button, size.toRect(), p)
            path.reset()
            path.addRoundRect(RoundRect(frame, CornerRadius(button.height * 0.5f * (1f - p))))
            clipPath(path, ClipOp.Difference) { this@onDrawWithContent.drawContent() }
        }
    } else Modifier
    HomePanelSheet(
        sheetState = sheet,
        onDismiss = onDismiss,
        modifier = aperture,
        anchor = RailSheetAnchor(origin, 28.dp, MaterialTheme.colorScheme.secondaryContainer),
    ) {
        content(Modifier.onGloballyPositioned { button = it.boundsInWindow() }) {
            if (sheet.targetValue == SheetValue.PartiallyExpanded) scope.launch { sheet.expand() }
        }
    }
}
