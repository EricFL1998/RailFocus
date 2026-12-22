package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.history.HistoryViewModel
import com.hsr.railfocus.ui.history.TrainTicketModel
import com.hsr.railfocus.ui.history.components.TrainTicketCard
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.pressScale

/**
 * 我的 内容面板 - 卡包风格
 */
@Composable
fun MyJourneysContent(
    uiState: HistoryUiState,
    onSettingsClick: () -> Unit,
    onFocusTypeSettingsClick: () -> Unit,
    onStatusFilter: (JourneyStatus?) -> Unit,
    onFocusTypeFilter: (String?) -> Unit,
    onSortOrder: (Boolean) -> Unit,
    isFullyExpanded: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 头部：Material 3 Expressive 醒目标题 + 色调圆形设置按钮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface
            )
            val settingsSource = remember { MutableInteractionSource() }
            FilledTonalIconButton(
                onClick = onSettingsClick,
                interactionSource = settingsSource,
                shape = CircleShape,
                modifier = Modifier
                    .size(44.dp)
                    .pressScale(settingsSource),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.home_settings),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 专注场景管理卡片：置顶在我的旅程面板最上面
        FocusManagementCard(
            onClick = onFocusTypeSettingsClick,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        // 筛选栏 - 仅在有数据时显示
        if (!uiState.isEmpty) {
            FilterBar(
                selectedStatus = uiState.selectedStatus,
                selectedFocusType = uiState.selectedFocusType,
                availableFocusTypes = uiState.availableFocusTypes,
                isSortedByDateDesc = uiState.isSortedByDateDesc,
                onStatusFilter = onStatusFilter,
                onFocusTypeFilter = onFocusTypeFilter,
                onSortOrder = onSortOrder
            )
        }

        if (uiState.isEmpty) {
            // 空数据态：半高时保持 48dp 舒适间距稍微下移，全展开时自适应平滑扩展至 140dp 居中显示
            val emptyTopPadding by animateDpAsState(
                targetValue = if (isFullyExpanded) 140.dp else 48.dp,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "empty_top_padding",
            )
            EmptyJourneysState(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = emptyTopPadding, bottom = 28.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                } else if (uiState.filteredTickets.isEmpty()) {
                    val filteredTopPadding by animateDpAsState(
                        targetValue = if (isFullyExpanded) 120.dp else 42.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "filtered_top_padding",
                    )
                    EmptyJourneysState(
                        title = stringResource(R.string.history_filter_empty_title),
                        desc = stringResource(R.string.history_filter_empty_desc),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = filteredTopPadding, bottom = 28.dp),
                    )
                } else {
                    CardStack(tickets = uiState.filteredTickets)
                }
            }
        }
    }
}

@Composable
private fun FilterBar(
    selectedStatus: JourneyStatus?,
    selectedFocusType: String?,
    availableFocusTypes: List<String>,
    isSortedByDateDesc: Boolean,
    onStatusFilter: (JourneyStatus?) -> Unit,
    onFocusTypeFilter: (String?) -> Unit,
    onSortOrder: (Boolean) -> Unit
) {
    var statusMenuExpanded by remember { mutableStateOf(false) }
    var focusTypeMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            Box {
                FilterChip(
                    label = stringResource(R.string.history_filter_status),
                    selected = selectedStatus != null,
                    onClick = { statusMenuExpanded = true },
                    value = when(selectedStatus) {
                        JourneyStatus.COMPLETED -> stringResource(R.string.history_status_completed)
                        JourneyStatus.CANCELLED -> stringResource(R.string.history_status_cancelled)
                        else -> null
                    }
                )
                DropdownMenu(
                    expanded = statusMenuExpanded,
                    onDismissRequest = { statusMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_filter_all_status)) },
                        onClick = { onStatusFilter(null); statusMenuExpanded = false }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_status_completed)) },
                        onClick = { onStatusFilter(JourneyStatus.COMPLETED); statusMenuExpanded = false }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_status_cancelled)) },
                        onClick = { onStatusFilter(JourneyStatus.CANCELLED); statusMenuExpanded = false }
                    )
                }
            }
        }
        
        item {
            Box {
                FilterChip(
                    label = stringResource(R.string.history_filter_scene),
                    selected = selectedFocusType != null,
                    onClick = { focusTypeMenuExpanded = true },
                    value = selectedFocusType
                )
                DropdownMenu(
                    expanded = focusTypeMenuExpanded,
                    onDismissRequest = { focusTypeMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_filter_all_scenes)) },
                        onClick = { onFocusTypeFilter(null); focusTypeMenuExpanded = false }
                    )
                    availableFocusTypes.forEach { type ->
                        DropdownMenuItem(
                            text = { Text(type) },
                            onClick = { onFocusTypeFilter(type); focusTypeMenuExpanded = false }
                        )
                    }
                }
            }
        }

        item {
            Box {
                FilterChip(
                    label = stringResource(R.string.history_filter_sort),
                    selected = !isSortedByDateDesc,
                    onClick = { sortMenuExpanded = true },
                    value = if (isSortedByDateDesc) stringResource(R.string.history_sort_latest) else stringResource(R.string.history_sort_earliest)
                )
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_sort_latest_first)) },
                        onClick = { onSortOrder(true); sortMenuExpanded = false }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_sort_earliest_first)) },
                        onClick = { onSortOrder(false); sortMenuExpanded = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    value: String? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = spring(dampingRatio = 1f, stiffness = 800f),
        label = "filter_chip_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(dampingRatio = 1f, stiffness = 800f),
        label = "filter_chip_fg",
    )
    // Material 3 Expressive：未选中胶囊 -> 选中态微收圆角为 12dp 方圆
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 12.dp else 22.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
        label = "filter_chip_radius",
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier.pressScale(interactionSource),
        color = containerColor,
        shape = RoundedCornerShape(cornerRadius),
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        shadowElevation = if (selected) 2.dp else 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = value ?: label,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun CardStack(
    tickets: List<TrainTicketModel>
) {
    var expandedTicketId by remember { mutableStateOf<String?>(null) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 40.dp, start = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy((-15).dp) // 轻微重叠，保持边缘重叠但核心内容（文字）不被遮挡
    ) {
        itemsIndexed(
            items = tickets,
            key = { _, ticket -> ticket.record.id }
        ) { index, ticket ->
            val isExpanded = expandedTicketId == ticket.record.id
            val cardInteractionSource = remember { MutableInteractionSource() }
            val defaultRotation = when (index % 4) {
                0 -> -1.5f
                1 -> 1.0f
                2 -> -0.8f
                else -> 1.2f
            }
            val rotationAnim = animateFloatAsState(
                targetValue = if (isExpanded) 0f else defaultRotation,
                animationSpec = Motion.expressiveSpatial,
                label = "ticket_rotation"
            )
            val scaleAnim = animateFloatAsState(
                targetValue = if (isExpanded) 1.035f else 1f,
                animationSpec = Motion.expressiveSpatial,
                label = "ticket_scale"
            )
            val liftAnim = animateDpAsState(
                targetValue = if (isExpanded) (-8).dp else 0.dp,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
                label = "ticket_lift"
            )

            TrainTicketCard(
                ticket = ticket,
                interactionSource = cardInteractionSource,
                onClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    expandedTicketId = if (isExpanded) null else ticket.record.id
                },
                modifier = Modifier
                    .animateItem()
                    .pressScale(cardInteractionSource, pressedScale = 0.975f)
                    .graphicsLayer {
                        // 将动画状态读取下沉至 graphicsLayer lambda 内部，完全规避展开/收起时的全列表重组
                        rotationZ = rotationAnim.value
                        scaleX = scaleAnim.value
                        scaleY = scaleAnim.value
                        translationY = liftAnim.value.toPx()
                    }
                    .zIndex(if (isExpanded) 100f else index.toFloat())
            )
        }
    }
}

/**
 * 我的 底部弹出面板
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyJourneysBottomSheet(
    onDismiss: () -> Unit,
    onSettingsClick: () -> Unit,
    onFocusTypeSettingsClick: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = false,
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSheetFullyExpanded = sheetState.targetValue == SheetValue.Expanded

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.fillMaxHeight(),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outlineVariant)
        },
    ) {
        MyJourneysContent(
            uiState = uiState,
            onSettingsClick = onSettingsClick,
            onFocusTypeSettingsClick = onFocusTypeSettingsClick,
            isFullyExpanded = isSheetFullyExpanded,
            onStatusFilter = viewModel::setStatusFilter,
            onFocusTypeFilter = viewModel::setFocusTypeFilter,
            onSortOrder = viewModel::setSortOrder,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun FocusManagementCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Brush,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.settings_focus_management),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = stringResource(R.string.settings_scene_custom_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f),
            )
        }
    }
}

@Composable
private fun EmptyJourneysState(
    title: String = stringResource(R.string.history_empty_title),
    desc: String = stringResource(R.string.history_empty_desc),
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        com.hsr.railfocus.ui.components.BulletTrainIcon(
            contentDescription = null,
            modifier = Modifier.padding(bottom = 8.dp),
            size = 46.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = desc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
