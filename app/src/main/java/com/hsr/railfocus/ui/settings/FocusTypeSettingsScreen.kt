package com.hsr.railfocus.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PhoneCallback
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.FocusName
import com.hsr.railfocus.domain.model.PassengerActivityMapper
import com.hsr.railfocus.domain.model.PermissionStatus
import com.hsr.railfocus.domain.model.PermissionType
import com.hsr.railfocus.ui.focus.*
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.pressScale
import com.hsr.railfocus.ui.theme.railPress
import java.util.UUID

private val SCENE_PRESET_COLORS = listOf(
    Color(0xFF2E7D32), // 铁路绿
    Color(0xFF1565C0), // 晴空蓝
    Color(0xFF6A1B9A), // 墨紫
    Color(0xFFAD1457), // 绛红
    Color(0xFFE65100), // 暖橙
)

/**
 * 专注场景管理页面 — Material 3 Expressive 风格
 *
 * 设计原则：
 * - 克制的色调层级（Calm Tonal Hierarchy）：列表卡片统一使用柔和中性容器，场景主题色聚焦于图标徽章与选中态，避免花哨杂乱；
 * - 零嵌套边框（Zero Box-in-Box）：编辑面板采用宽敞的底部弹层与无边框分组卡片，分组清晰、一屏易扫；
 * - 弹性微动效（Spring Tactility）：胶囊分段选择、颜色切换与触感反馈自然顺滑。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusTypeSettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel,
) {
    val focusTypes by viewModel.focusTypes.collectAsState()
    val permissions by viewModel.permissionStates.collectAsState()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshPermissions() }
    val missing = listOf(PermissionType.USAGE_STATS, PermissionType.SYSTEM_ALERT_WINDOW).filter { permission ->
        permissions.none { it.type == permission && it.status == PermissionStatus.GRANTED }
    }
    var showAddDialog by remember { mutableStateOf(false) }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_focus_management),
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5).sp,
                    )
                },
                navigationIcon = {
                    val backSource = remember { MutableInteractionSource() }
                    FilledTonalIconButton(
                        onClick = onBack,
                        interactionSource = backSource,
                        shape = CircleShape,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .railPress(backSource, CircleShape),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.selection_back),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        floatingActionButton = {
            val fabSource = remember { MutableInteractionSource() }
            val fabShape = RailSmoothShape(24.dp)
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                interactionSource = fabSource,
                modifier = Modifier.railPress(fabSource, fabShape),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = fabShape,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = {
                    Text(
                        text = stringResource(R.string.settings_add_scene),
                        fontWeight = FontWeight.ExtraBold,
                    )
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        val removableFocusTypes = focusTypes.filter { it.isRemovable }
        var typeToDelete by remember { mutableStateOf<FocusType?>(null) }
        var editingId by rememberSaveable { mutableStateOf<String?>(null) }

        if (removableFocusTypes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(60.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Lightbulb,
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_no_custom_scenes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(removableFocusTypes, key = { it.id }) { type ->
                    FocusTypeItem(
                        type = type,
                        modifier = Modifier.animateItem(),
                        onEdit = { editingId = type.id },
                        onDelete = { typeToDelete = type },
                    )
                }
            }
        }

        focusTypes.firstOrNull { it.id == editingId }?.let { type ->
            EditFocusTypeSheet(
                focusType = type,
                missingPermissions = missing,
                onGrant = viewModel::requestPausePermission,
                onDismiss = { editingId = null },
                onSave = { updated ->
                    viewModel.addFocusType(updated)
                    editingId = null
                },
            )
        }

        typeToDelete?.let { type ->
            AlertDialog(
                onDismissRequest = { typeToDelete = null },
                shape = RoundedCornerShape(28.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = {
                    Text(
                        text = stringResource(R.string.settings_delete),
                        fontWeight = FontWeight.ExtraBold,
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.settings_delete_scene_confirm, type.displayName),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deleteFocusType(type.id)
                            typeToDelete = null
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(stringResource(R.string.action_confirm), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { typeToDelete = null }) {
                        Text(stringResource(R.string.settings_cancel))
                    }
                },
            )
        }
    }

    if (showAddDialog) {
        AddFocusTypeDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, iconName, color ->
                val id = UUID.randomUUID().toString()
                val containerColor = color.copy(alpha = 0.2f)
                val newType = FocusType(
                    id = id,
                    displayName = name,
                    icon = FocusType.ICON_MAP[iconName] ?: Icons.Default.Lightbulb,
                    iconName = iconName,
                    color = color,
                    containerColor = containerColor,
                )
                viewModel.addFocusType(newType)
                showAddDialog = false
            },
        )
    }
}

/**
 * 简洁有序的场景卡片：统一中性色调底板 + 场景主题色方圆图标徽章，点击整卡即进入编辑。
 */
@Composable
internal fun FocusTypeItem(
    type: FocusType,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val deleteSource = remember { MutableInteractionSource() }
    val cardShape = RailSmoothShape(28.dp)

    Surface(
        onClick = onEdit,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .railPress(interactionSource, cardShape),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 主题色方圆图标徽章（清晰区分场景，画面干净不杂乱）
            Surface(
                modifier = Modifier.size(48.dp),
                shape = RailSmoothShape(16.dp),
                color = type.color.copy(alpha = 0.14f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = type.icon,
                        contentDescription = null,
                        tint = type.color,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = type.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                ScenePreferenceIcons(type)
            }

            if (type.isRemovable) {
                IconButton(
                    onClick = onDelete,
                    interactionSource = deleteSource,
                    modifier = Modifier
                        .size(48.dp)
                        .railPress(deleteSource, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.settings_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.settings_edit_scene),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/* ========================================================================= */
/*                Material 3 Expressive 专注场景编辑底部弹层                  */
/* ========================================================================= */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditFocusTypeSheet(
    focusType: FocusType,
    missingPermissions: List<PermissionType>,
    onGrant: (PermissionType) -> Unit,
    onDismiss: () -> Unit,
    onSave: (FocusType) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current

    var displayName by remember(focusType.id) { mutableStateOf(focusType.displayName) }
    var selectedIconName by remember(focusType.id) { mutableStateOf(focusType.iconName) }
    var selectedColor by remember(focusType.id) { mutableStateOf(focusType.color) }

    var allowNotifications by remember(focusType.id) { mutableStateOf(focusType.allowNotifications) }
    var muteNotificationPreview by remember(focusType.id) { mutableStateOf(focusType.muteNotificationPreview) }
    var dndMode by remember(focusType.id) { mutableStateOf(focusType.dndMode) }
    var callFilter by remember(focusType.id) { mutableStateOf(focusType.callFilter) }
    var allowRepeatedCalls by remember(focusType.id) { mutableStateOf(focusType.allowRepeatedCalls) }
    var autoReplySms by remember(focusType.id) { mutableStateOf(focusType.autoReplySms) }
    var keepScreenOn by remember(focusType.id) { mutableStateOf(focusType.keepScreenOn) }

    var selectedAppPackages by rememberSaveable(focusType.id) {
        mutableStateOf(
            focusType.allowedAppPackages
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
        )
    }

    var showAppPicker by remember { mutableStateOf(false) }
    var showPausePicker by remember { mutableStateOf(false) }
    var pausedApps by rememberSaveable(focusType.id) { mutableStateOf(focusType.pausedAppPackages) }
    var showIconPicker by remember { mutableStateOf(false) }
    var showFullColorPicker by remember { mutableStateOf(false) }

    val animatedAccent by animateColorAsState(
        targetValue = selectedColor,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 500f),
        label = "edit_scene_accent",
    )

    val unchanged = displayName == focusType.displayName
    val canSave = FocusName.isValid(displayName) || (unchanged && displayName.isNotBlank())

    if (showPausePicker) {
        AppPickerDialog(
            initialSelectedPackages = pausedApps,
            themeColor = animatedAccent,
            forPause = true,
            onDismiss = { showPausePicker = false },
            onConfirm = {
                pausedApps = it
                showPausePicker = false
            },
        )
    }

    if (showAppPicker) {
        AppPickerDialog(
            initialSelectedPackages = selectedAppPackages,
            themeColor = animatedAccent,
            onDismiss = { showAppPicker = false },
            onConfirm = { updatedSet ->
                selectedAppPackages = updatedSet
                showAppPicker = false
            },
        )
    }

    if (showIconPicker) {
        IconPickerSheet(
            selectedIconName = selectedIconName,
            tintColor = animatedAccent,
            onDismiss = { showIconPicker = false },
            onIconSelected = { iconName ->
                selectedIconName = iconName
                showIconPicker = false
            },
        )
    }

    if (showFullColorPicker) {
        FullColorPickerDialog(
            initialColor = selectedColor,
            onDismiss = { showFullColorPicker = false },
            onColorSelected = { color ->
                selectedColor = color
                showFullColorPicker = false
            },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding(),
        ) {
            // 1. 极简顶栏：主标题 + 圆形关闭按钮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 20.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.settings_edit_scene_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.4).sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                val closeSource = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = onDismiss,
                    interactionSource = closeSource,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(38.dp)
                        .pressScale(closeSource),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.settings_cancel),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // 2. 主滚动内容区：四段极简无边框分组卡片，呼吸感充足
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState(), overscrollEffect = null)
                    .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // ====== 分组 1：外观与名称（直接可改图标、名称、主题色） ======
                ExpressiveGroupCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val iconSource = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .pressScale(iconSource)
                                .clickable(
                                    interactionSource = iconSource,
                                    indication = null,
                                    onClick = { showIconPicker = true },
                                ),
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(18.dp),
                                color = animatedAccent,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = FocusTypeIcons.ICON_MAP[selectedIconName] ?: Icons.Default.Lightbulb,
                                        contentDescription = stringResource(R.string.fts_change_icon_cd),
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .offset(x = 3.dp, y = 3.dp)
                                    .size(20.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                shadowElevation = 2.dp,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(11.dp),
                                    )
                                }
                            }
                        }

                        // 简洁圆角名称输入槽
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp),
                            shape = RailSmoothShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (displayName.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.fts_name_placeholder),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                    )
                                }
                                BasicTextField(
                                    value = displayName,
                                    onValueChange = { displayName = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    singleLine = true,
                                    cursorBrush = SolidColor(animatedAccent),
                                )
                            }
                        }
                    }

                    FocusNameHint(displayName, selectedIconName, focusType.id, unchanged)
                    Spacer(modifier = Modifier.height(14.dp))

                    // 紧凑一行主题色圆点 + 完整调色盘入口
                    ColorSwatchRow(
                        selectedColor = selectedColor,
                        onColorSelected = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedColor = it
                        },
                        onOpenFullPicker = { showFullColorPicker = true },
                    )
                }

                ExpressiveGroupCard {
                    SceneAppsEditor(
                        title = stringResource(R.string.scene_pause_apps),
                        summary = if (pausedApps.isEmpty()) {
                            stringResource(R.string.scene_pause_empty)
                        } else {
                            stringResource(R.string.scene_pause_count, pausedApps.size)
                        },
                        icon = Icons.Default.PauseCircle,
                        packages = pausedApps,
                        accent = animatedAccent,
                        onClick = { showPausePicker = true },
                    )
                    if (pausedApps.isNotEmpty() && missingPermissions.isNotEmpty()) {
                        EditorInsetDivider()
                        Text(
                            stringResource(R.string.scene_pause_permission_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        for (permission in missingPermissions) {
                            TextButton(onClick = { onGrant(permission) }) {
                                Text(stringResource(permission.titleRes))
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                            }
                        }
                    }
                }

                // ====== 分组 2：勿扰与通知 ======
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorSectionLabel(text = "勿扰与通知")
                    ExpressiveGroupCard {
                        Text(
                            text = stringResource(R.string.settings_dnd_mode_label),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        ExpressiveOptionGrid(
                            options = dndChoices,
                            selectedKey = dndMode,
                            accentColor = animatedAccent,
                            onSelect = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                dndMode = it
                            },
                        )

                        EditorInsetDivider()

                        EditorSwitchRow(
                            icon = notificationIcon(allowNotifications, selectedAppPackages.isNotEmpty()),
                            title = stringResource(R.string.settings_allow_notif),
                            subtitle = stringResource(R.string.settings_allow_notif_desc),
                            checked = allowNotifications,
                            accentColor = animatedAccent,
                            onCheckedChange = { allowNotifications = it },
                        )

                        // 开启允许通知后平滑展开子选项（扁平同层，无嵌套边框卡片）
                        AnimatedVisibility(
                            visible = allowNotifications,
                            enter = expandVertically(spring(dampingRatio = 1f, stiffness = 420f)) + fadeIn(),
                            exit = shrinkVertically(spring(dampingRatio = 1f, stiffness = 460f)) + fadeOut(),
                        ) {
                            Column {
                                EditorInsetDivider()

                                SceneAppsEditor(
                                    title = stringResource(R.string.settings_app_whitelist_card_title),
                                    summary = if (selectedAppPackages.isEmpty()) {
                                        stringResource(R.string.settings_app_whitelist_all_apps)
                                    } else {
                                        stringResource(R.string.settings_app_whitelist_selected_count, selectedAppPackages.size)
                                    },
                                    icon = Icons.Default.Apps,
                                    packages = selectedAppPackages,
                                    accent = animatedAccent,
                                    onClick = { showAppPicker = true },
                                )

                                EditorInsetDivider()

                                EditorSwitchRow(
                                    icon = Icons.Default.VisibilityOff,
                                    title = stringResource(R.string.settings_mute_preview),
                                    subtitle = stringResource(R.string.settings_mute_preview_desc),
                                    checked = muteNotificationPreview,
                                    accentColor = animatedAccent,
                                    onCheckedChange = { muteNotificationPreview = it },
                                )
                            }
                        }
                    }
                }

                // ====== 分组 3：通话过滤 ======
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorSectionLabel(text = stringResource(R.string.settings_call_section))
                    ExpressiveGroupCard {
                        Text(
                            text = stringResource(R.string.settings_call_filter_label),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        ExpressiveOptionGrid(
                            options = callChoices,
                            selectedKey = callFilter,
                            accentColor = animatedAccent,
                            onSelect = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                callFilter = it
                            },
                        )

                        EditorInsetDivider()

                        EditorSwitchRow(
                            icon = Icons.AutoMirrored.Filled.PhoneCallback,
                            title = stringResource(R.string.settings_call_repeat),
                            subtitle = stringResource(R.string.settings_call_repeat_desc),
                            checked = allowRepeatedCalls,
                            accentColor = animatedAccent,
                            onCheckedChange = { allowRepeatedCalls = it },
                        )

                        EditorInsetDivider()

                        EditorSwitchRow(
                            icon = Icons.Default.Sms,
                            title = stringResource(R.string.settings_auto_reply_sms),
                            subtitle = stringResource(R.string.settings_auto_reply_sms_desc),
                            checked = autoReplySms,
                            accentColor = animatedAccent,
                            onCheckedChange = { autoReplySms = it },
                        )
                    }
                }

                // ====== 分组 4：屏幕显示 ======
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorSectionLabel(text = "屏幕显示")
                    ExpressiveGroupCard {
                        EditorSwitchRow(
                            icon = Icons.Default.BrightnessHigh,
                            title = stringResource(R.string.settings_keep_screen_on_label),
                            subtitle = stringResource(R.string.settings_keep_screen_on_desc),
                            checked = keepScreenOn,
                            accentColor = animatedAccent,
                            onCheckedChange = { keepScreenOn = it },
                        )
                    }
                }
            }

            // 3. 底部固定胶囊操作栏（大圆角高触感，单手易达）
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val cancelSource = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = onDismiss,
                        interactionSource = cancelSource,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .railPress(cancelSource, CircleShape),
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_cancel),
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    val saveSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            if (canSave) {
                                val trimmed = if (unchanged) displayName else FocusName.clean(displayName)
                                val updated = focusType.copy(
                                    displayName = trimmed,
                                    iconName = selectedIconName,
                                    colorHex = selectedColor.toArgb(),
                                    containerColorHex = selectedColor.copy(alpha = 0.2f).toArgb(),
                                    allowNotifications = allowNotifications,
                                    muteNotificationPreview = muteNotificationPreview,
                                    dndMode = dndMode,
                                    callFilter = callFilter,
                                    allowRepeatedCalls = allowRepeatedCalls,
                                    autoReplySms = autoReplySms,
                                    keepScreenOn = keepScreenOn,
                                    allowedAppPackages = selectedAppPackages.joinToString(","),
                                    pausedAppPackages = pausedApps,
                                )
                                onSave(updated)
                            }
                        },
                        enabled = canSave,
                        interactionSource = saveSource,
                        modifier = Modifier
                            .weight(1.5f)
                            .heightIn(min = 52.dp)
                            .railPress(saveSource, CircleShape),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_save_settings),
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }
    }
}

/* ========================================================================= */
/*                Material 3 Expressive 编辑器通用原子组件                    */
/* ========================================================================= */

@Composable
private fun EditorSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp),
    )
}

/** 扁平无边框色调分组卡片（彻底消除多层嵌套描边与视觉杂乱） */
@Composable
private fun ExpressiveGroupCard(
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RailSmoothShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            content = content,
        )
    }
}

@Composable
private fun EditorInsetDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
        thickness = 0.75.dp,
        modifier = Modifier.padding(vertical = 12.dp),
    )
}

@Composable
private fun EditorSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accentColor,
            ),
        )
    }
}

/**
 * M3E 2×2 无边框弹性胶囊选择器：
 * 未选中采用柔和圆角矩形，选中后弹变为饱满全胶囊，填充主题色与白色粗体字，干脆利落。
 */
@Composable
private fun ExpressiveOptionGrid(
    options: List<PreferenceChoice>,
    selectedKey: String,
    accentColor: Color,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.chunked(2).forEach { rowOptions ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowOptions.forEach { (key, label, icon) ->
                    val isSelected = selectedKey == key
                    val interactionSource = remember { MutableInteractionSource() }
                    val bgColor by animateColorAsState(
                        targetValue = if (isSelected) accentColor else MaterialTheme.colorScheme.surfaceContainerHigh,
                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 600f),
                        label = "opt_bg",
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 600f),
                        label = "opt_fg",
                    )
                    val cornerRadius by animateDpAsState(
                        targetValue = if (isSelected) 22.dp else 14.dp,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
                        label = "opt_corner",
                    )

                    Surface(
                        selected = isSelected,
                        onClick = { onSelect(key) },
                        interactionSource = interactionSource,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 48.dp)
                            .pressScale(interactionSource, pressedScale = 0.96f),
                        shape = RoundedCornerShape(cornerRadius),
                        color = bgColor,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = textColor,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = textColor,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 复用主题色圆点选择条（5 种精选配色 + 彩虹调色盘入口） */
@Composable
private fun ColorSwatchRow(
    selectedColor: Color,
    onColorSelected: (Color) -> Unit,
    onOpenFullPicker: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SCENE_PRESET_COLORS.forEach { color ->
            val isSelected = (selectedColor == color)
            val source = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .pressScale(source, pressedScale = 0.9f)
                        .border(
                            width = if (isSelected) 2.5.dp else 0.dp,
                            color = if (isSelected) color else Color.Transparent,
                            shape = CircleShape,
                        )
                        .padding(if (isSelected) 3.5.dp else 2.dp)
                        .clip(CircleShape)
                        .background(color)
                        .clickable(
                            interactionSource = source,
                            indication = null,
                            onClick = { onColorSelected(color) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        val paletteSource = remember { MutableInteractionSource() }
        val isCustomSelected = SCENE_PRESET_COLORS.none { it == selectedColor }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .pressScale(paletteSource, pressedScale = 0.9f)
                    .border(
                        width = if (isCustomSelected) 2.5.dp else 0.dp,
                        color = if (isCustomSelected) selectedColor else Color.Transparent,
                        shape = CircleShape,
                    )
                    .padding(if (isCustomSelected) 3.5.dp else 2.dp)
                    .clip(CircleShape)
                    .background(
                        brush = Brush.sweepGradient(
                            listOf(
                                Color(0xFFFF3B30),
                                Color(0xFFFF9500),
                                Color(0xFFFFCC00),
                                Color(0xFF34C759),
                                Color(0xFF007AFF),
                                Color(0xFF5856D6),
                                Color(0xFFFF2D55),
                                Color(0xFFFF3B30),
                            )
                        )
                    )
                    .clickable(
                        interactionSource = paletteSource,
                        indication = null,
                        onClick = onOpenFullPicker,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = stringResource(R.string.fts_palette_open_cd),
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/* ========================================================================= */
/*                添加专注场景弹窗 — Material 3 Expressive 精简三段式          */
/* ========================================================================= */

@Composable
internal fun AddFocusTypeDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, Color) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var name by remember { mutableStateOf("") }
    var selectedIconName by remember { mutableStateOf("Add") }
    var selectedColor by remember { mutableStateOf(SCENE_PRESET_COLORS.first()) }
    var showIconPicker by remember { mutableStateOf(false) }
    var showTemplateDialog by remember { mutableStateOf(false) }
    var showFullColorPicker by remember { mutableStateOf(false) }

    val animatedColor by animateColorAsState(
        targetValue = selectedColor,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 500f),
        label = "selectedColor",
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(34.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 顶部栏：关闭 + 标题 + 模板胶囊
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val closeSource = remember { MutableInteractionSource() }
                        FilledTonalIconButton(
                            onClick = onDismiss,
                            interactionSource = closeSource,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(38.dp)
                                .pressScale(closeSource),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.settings_cancel),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = stringResource(R.string.fts_dialog_add),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    val templateSource = remember { MutableInteractionSource() }
                    Surface(
                        onClick = { showTemplateDialog = true },
                        interactionSource = templateSource,
                        modifier = Modifier.pressScale(templateSource),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.fts_template),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // 第一段：大尺寸触感图标焦点（带轻微按压缩放）
                val heroIconSource = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(132.dp)
                        .pressScale(heroIconSource, pressedScale = 0.93f)
                        .shadow(10.dp, RoundedCornerShape(42.dp))
                        .clip(RoundedCornerShape(42.dp))
                        .background(animatedColor)
                        .clickable(
                            interactionSource = heroIconSource,
                            indication = null,
                            onClick = { showIconPicker = true },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val currentIcon = if (selectedIconName == "Add") {
                        Icons.Default.Add
                    } else {
                        FocusTypeIcons.ICON_MAP[selectedIconName] ?: Icons.Default.Add
                    }
                    Icon(
                        imageVector = currentIcon,
                        contentDescription = stringResource(R.string.fts_change_icon_cd),
                        modifier = Modifier.size(56.dp),
                        tint = Color.White,
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // 第二段：居中圆角名称输入栏
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp),
                    shape = RailSmoothShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (name.isEmpty()) {
                            Text(
                                text = stringResource(R.string.fts_name_placeholder),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        BasicTextField(
                            value = name,
                            onValueChange = { name = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Bold,
                            ),
                            singleLine = true,
                            cursorBrush = SolidColor(animatedColor),
                        )
                    }
                }

                FocusNameHint(name, selectedIconName)
                Spacer(modifier = Modifier.height(16.dp))

                // 第三段：精选主题色排 + 调色盘
                ColorSwatchRow(
                    selectedColor = selectedColor,
                    onColorSelected = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedColor = it
                    },
                    onOpenFullPicker = { showFullColorPicker = true },
                )

                Spacer(modifier = Modifier.height(26.dp))

                // 底部全宽完成胶囊按钮
                val doneSource = remember { MutableInteractionSource() }
                Button(
                    onClick = {
                        if (FocusName.isValid(name)) {
                            val actualIcon = if (selectedIconName == "Add") "Lightbulb" else selectedIconName
                            onConfirm(FocusName.clean(name), actualIcon, selectedColor)
                        }
                    },
                    enabled = FocusName.isValid(name),
                    interactionSource = doneSource,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .railPress(doneSource, CircleShape),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = animatedColor,
                        contentColor = Color.White,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.action_done),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }

    if (showIconPicker) {
        IconPickerSheet(
            selectedIconName = selectedIconName,
            tintColor = animatedColor,
            onDismiss = { showIconPicker = false },
            onIconSelected = { iconName ->
                selectedIconName = iconName
                showIconPicker = false
            },
        )
    }

    if (showTemplateDialog) {
        TemplateSelectionDialog(
            onDismiss = { showTemplateDialog = false },
            onTemplateSelected = { tName, tIcon, tColor ->
                name = tName
                selectedIconName = tIcon
                selectedColor = tColor
                showTemplateDialog = false
            },
        )
    }

    if (showFullColorPicker) {
        FullColorPickerDialog(
            initialColor = selectedColor,
            onDismiss = { showFullColorPicker = false },
            onColorSelected = { color ->
                selectedColor = color
                showFullColorPicker = false
            },
        )
    }
}

/**
 * 图标选择器弹窗：三列清爽网格（无文字干扰）
 */
@Composable
private fun IconPickerSheet(
    selectedIconName: String,
    tintColor: Color,
    onDismiss: () -> Unit,
    onIconSelected: (String) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.72f),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.fts_icon_section),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val allIcons = FocusTypeIcons.ICON_MAP.keys.toList()
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 6.dp),
                ) {
                    items(allIcons) { iconName ->
                        val isSelected = (selectedIconName == iconName)
                        val icon = FocusTypeIcons.ICON_MAP[iconName] ?: Icons.Default.Lightbulb
                        val source = remember { MutableInteractionSource() }
                        Surface(
                            onClick = { onIconSelected(iconName) },
                            interactionSource = source,
                            shape = RoundedCornerShape(if (isSelected) 24.dp else 18.dp),
                            color = if (isSelected) tintColor else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .pressScale(source, pressedScale = 0.94f),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = iconName,
                                    modifier = Modifier.size(30.dp),
                                    tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 完整调色盘组件（Full Color Picker）
 */
@Composable
private fun FullColorPickerDialog(
    initialColor: Color,
    onDismiss: () -> Unit,
    onColorSelected: (Color) -> Unit,
) {
    val initialHsv = remember(initialColor) {
        val hsv = FloatArray(3)
        val argb = android.graphics.Color.argb(
            255,
            (initialColor.red * 255).toInt(),
            (initialColor.green * 255).toInt(),
            (initialColor.blue * 255).toInt(),
        )
        android.graphics.Color.colorToHSV(argb, hsv)
        hsv
    }

    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2].coerceAtLeast(0.1f)) }

    val currentColor = remember(hue, saturation, value) {
        Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value)))
    }

    val hexCode = remember(currentColor) {
        val r = (currentColor.red * 255).toInt().coerceIn(0, 255)
        val g = (currentColor.green * 255).toInt().coerceIn(0, 255)
        val b = (currentColor.blue * 255).toInt().coerceIn(0, 255)
        String.format("#%02X%02X%02X", r, g, b)
    }

    val palettePresets = listOf(
        Color(0xFFFF3B30), Color(0xFFFF9500), Color(0xFFFFCC00), Color(0xFF34C759),
        Color(0xFF00C7BE), Color(0xFF30B0C7), Color(0xFF32ADE6), Color(0xFF007AFF),
        Color(0xFF5856D6), Color(0xFFAF52DE), Color(0xFFFF2D55), Color(0xFFA2845E),
        Color(0xFF8E8E93), Color(0xFF636366), Color(0xFF48484A), Color(0xFF1C1C1E),
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
            shadowElevation = 14.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.fts_palette_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                    )
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .shadow(4.dp, CircleShape)
                                .clip(CircleShape)
                                .background(currentColor),
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.fts_current_color),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = hexCode,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Button(
                            onClick = { onColorSelected(currentColor) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = currentColor),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_confirm),
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = stringResource(R.string.fts_hue_label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFFFF0000),
                                    Color(0xFFFFFF00),
                                    Color(0xFF00FF00),
                                    Color(0xFF00FFFF),
                                    Color(0xFF0000FF),
                                    Color(0xFFFF00FF),
                                    Color(0xFFFF0000),
                                )
                            )
                        ),
                )
                Slider(
                    value = hue,
                    onValueChange = { hue = it },
                    valueRange = 0f..360f,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = stringResource(R.string.fts_saturation_label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = saturation,
                    onValueChange = { saturation = it },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = stringResource(R.string.fts_brightness_label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    valueRange = 0.1f..1f,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.fts_preset_matrix),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(8),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(palettePresets) { pColor ->
                        val isPicked = (currentColor == pColor)
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(pColor)
                                .border(
                                    width = if (isPicked) 2.5.dp else 0.dp,
                                    color = if (isPicked) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    val newHsv = FloatArray(3)
                                    val argb = android.graphics.Color.argb(
                                        255,
                                        (pColor.red * 255).toInt(),
                                        (pColor.green * 255).toInt(),
                                        (pColor.blue * 255).toInt(),
                                    )
                                    android.graphics.Color.colorToHSV(argb, newHsv)
                                    hue = newHsv[0]
                                    saturation = newHsv[1]
                                    value = newHsv[2]
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isPicked) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// 保留输入法的拼音组合串，超限时即时提示并禁用保存。
@Composable
private fun FocusNameHint(name: String, iconName: String, id: String = "", unchanged: Boolean = false) {
    val count = FocusName.length(name)
    val max = FocusName.MAX_LENGTH
    val overLimit = count > max
    val color = if (overLimit && !unchanged) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = when {
                overLimit && unchanged -> stringResource(R.string.focus_name_legacy_hint, max)
                overLimit -> stringResource(R.string.focus_name_too_long, max)
                else -> stringResource(R.string.focus_name_visibility)
            },
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = color,
        )
        Text(
            text = stringResource(R.string.focus_name_length, count, max),
            style = MaterialTheme.typography.labelMedium,
            color = color,
        )
    }
    if (count in 1..max || unchanged && overLimit) {
        val activity = remember(name, iconName, id) { PassengerActivityMapper.match(name, iconName, id) }
        Text(
            text = stringResource(R.string.focus_scene_activity, activity.label),
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/**
 * 模板快捷选择器
 */
@Composable
private fun TemplateSelectionDialog(
    onDismiss: () -> Unit,
    onTemplateSelected: (String, String, Color) -> Unit,
) {
    val templates = listOf(
        Triple("编程", "Code", Color(0xFFAD1457)),
        Triple("学习", "Learn", Color(0xFF2E7D32)),
        Triple("工作", "Work", Color(0xFF1565C0)),
        Triple("阅读", "Read", Color(0xFF33691E)),
        Triple("深度研究", "Research", Color(0xFF4527A0)),
        Triple("写作随笔", "Pen", Color(0xFFE65100)),
        Triple("运动健身", "Fitness", Color(0xFF0097A7)),
        Triple("休闲时光", "Coffee", Color(0xFF8D6E63)),
        Triple("随手画画", "Palette", Color(0xFF804D9D)),
        Triple("喝咖啡", "Coffee", Color(0xFF8D5944)),
        Triple("吃便当", "Food", Color(0xFFBF501F)),
        Triple("刷手机", "Smartphone", Color(0xFF176C89)),
        Triple("小睡", "Yoga", Color(0xFF4F5D98)),
        Triple("听音乐", "Music", Color(0xFF16796E)),
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth(0.90f),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.fts_choose_template),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                    )
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.heightIn(max = 320.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(templates) { (name, iconName, color) ->
                        val icon = FocusTypeIcons.ICON_MAP[iconName] ?: Icons.Default.Lightbulb
                        val source = remember { MutableInteractionSource() }
                        Surface(
                            onClick = { onTemplateSelected(name, iconName, color) },
                            interactionSource = source,
                            modifier = Modifier.pressScale(source, pressedScale = 0.96f),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    modifier = Modifier.size(36.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = color.copy(alpha = 0.14f),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            icon,
                                            contentDescription = null,
                                            tint = color,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
