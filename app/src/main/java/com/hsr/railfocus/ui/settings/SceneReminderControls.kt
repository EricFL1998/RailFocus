package com.hsr.railfocus.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railAction
import com.hsr.railfocus.ui.theme.railPress
import com.hsr.railfocus.ui.theme.railPressShape
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

@Composable
internal fun DndLevelSelector(level: String, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val reduced = LocalReduceMotion.current
    val index = dndChoices.indexOfFirst { it.key == level }.coerceAtLeast(0)
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    val select by rememberUpdatedState<(Int) -> Unit> { next ->
        if (next != index) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelect(dndChoices[next].key)
        }
    }
    val position = animateFloatAsState(
        targetValue = dragPosition ?: index.toFloat(),
        animationSpec = if (reduced || dragPosition != null) snap() else Motion.expressiveSpatial,
        label = "dnd_level",
    )
    // 横拖只移动滑块。松手才切换规则，纵向滚动或手势取消都不改草稿。
    val shape = RailSmoothShape(20.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .padding(3.dp)
            .pointerInput(direction) {
                fun levelAt(x: Float): Float {
                    val fraction = x / size.width.coerceAtLeast(1)
                    val start = if (direction > 0f) fraction else 1f - fraction
                    return (start * dndChoices.size - 0.5f).coerceIn(0f, dndChoices.lastIndex.toFloat())
                }
                detectHorizontalDragGestures(
                    onDragStart = { dragPosition = levelAt(it.x) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragPosition = levelAt(change.position.x)
                    },
                    onDragCancel = { dragPosition = null },
                    onDragEnd = {
                        dragPosition?.let { select(it.roundToInt()) }
                        dragPosition = null
                    },
                )
            },
    ) {
        Box(Modifier.matchParentSize()) {
            Box(
                Modifier
                    .fillMaxWidth(1f / dndChoices.size)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val offset = dragPosition ?: position.value
                        translationX = offset * size.width * direction
                        val travel = if (reduced) 0f else (offset - index).absoluteValue.coerceAtMost(1f)
                        scaleX = 1f + 0.08f * travel
                        scaleY = 1f - 0.06f * travel
                    }
                    .background(colors.primaryContainer, RailSmoothShape(17.dp)),
            )
        }
        Row(Modifier.fillMaxWidth().selectableGroup().height(IntrinsicSize.Min)) {
            dndChoices.forEachIndexed { i, choice ->
                val active = i == (dragPosition?.roundToInt() ?: index)
                val source = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 48.dp)
                        .railPress(source, shape, pressedScale = 0.94f)
                        .selectable(
                            selected = i == index,
                            role = Role.RadioButton,
                            interactionSource = source,
                            indication = null,
                            onClick = { select(i) },
                        )
                        .padding(horizontal = 3.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(choice.label),
                        color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
internal fun PriorityRulesHeader(
    draft: FocusType,
    appCount: Int,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val rotation = animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (LocalReduceMotion.current) snap() else Motion.expressiveSpatial,
        label = "priority_rules_arrow",
    )
    val notifications = when {
        !draft.allowNotifications -> stringResource(R.string.settings_notifications_muted)
        appCount > 0 -> stringResource(R.string.scene_summary_apps, appCount)
        else -> stringResource(R.string.settings_app_whitelist_all_apps)
    }
    val calls = callChoices.firstOrNull { it.key == draft.callFilter } ?: callChoices.first()
    val state = stringResource(if (expanded) R.string.scene_rules_expanded else R.string.scene_rules_collapsed)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { stateDescription = state }
            .railAction(onClick, radius = 14.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Default.Tune, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.scene_priority_rules),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                listOf(notifications, stringResource(R.string.settings_call_summary, stringResource(calls.label)))
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Default.ExpandMore,
            contentDescription = null,
            modifier = Modifier.graphicsLayer { rotationZ = rotation.value },
        )
    }
}

@Composable
internal fun CallFilterGrid(selectedKey: String, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        callChoices.chunked(2).forEach { rowOptions ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowOptions.forEach { (key, label, icon) ->
                    val selected = selectedKey == key
                    val source = remember { MutableInteractionSource() }
                    val shape = railPressShape(source, if (selected) 22.dp else 14.dp)
                    val background by animateColorAsState(
                        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.9f, stiffness = 600f),
                        label = "scene_option",
                    )
                    Surface(
                        selected = selected,
                        onClick = {
                            if (!selected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(key)
                            }
                        },
                        interactionSource = source,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 48.dp)
                            .railPress(source, shape, pressedScale = 0.96f),
                        shape = shape,
                        color = background,
                        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        ) {
                            Icon(
                                imageVector = if (selected) Icons.Default.Check else icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}
