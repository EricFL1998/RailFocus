package com.hsr.railfocus.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.filled.DoNotDisturbOff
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.FocusName
import com.hsr.railfocus.domain.model.PassengerActivityMapper
import com.hsr.railfocus.domain.model.PermissionType
import com.hsr.railfocus.ui.components.RailExpand
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.components.RailTransitionContent
import com.hsr.railfocus.ui.components.rememberOpeningItems
import com.hsr.railfocus.ui.focus.*
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.ui.theme.railPress
import com.hsr.railfocus.ui.theme.railPressShape
import com.hsr.railfocus.ui.theme.railToggle
import java.util.UUID

private val SCENE_PRESET_COLORS = listOf(
    Color(0xFF2E7D32) to R.string.fts_color_green,
    Color(0xFF1565C0) to R.string.fts_color_blue,
    Color(0xFF6A1B9A) to R.string.fts_color_purple,
    Color(0xFFAD1457) to R.string.fts_color_red,
    Color(0xFFE65100) to R.string.fts_color_orange,
)

@Composable
fun FocusTypeSettingsScreen(
    onBack: () -> Unit,
    viewModel: FocusTypeSettingsViewModel,
) {
    val focusTypes by viewModel.focusTypes.collectAsStateWithLifecycle()
    val missing by viewModel.missingPermissions.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshPermissions() }
    FocusTypeSettingsContent(
        focusTypes = focusTypes.orEmpty(),
        loading = focusTypes == null,
        missingPermissions = missing,
        onBack = onBack,
        onGrant = viewModel::requestPausePermission,
        onSave = viewModel::saveFocusType,
        onDelete = viewModel::deleteFocusType,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FocusTypeSettingsContent(
    focusTypes: List<FocusType>,
    missingPermissions: List<PermissionType>,
    onBack: () -> Unit,
    onGrant: (PermissionType) -> Unit,
    onSave: (FocusType) -> Unit,
    onDelete: (String) -> Unit,
    loading: Boolean = false,
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    // 仅保存本次点击的窗口坐标，旋转、重建后不复用旧屏幕的位置。
    var origin by remember { mutableStateOf(Rect.Zero) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    // 首帧优先提供导航，避免用户快速返回时等待列表和悬浮按钮的布局。
    val reduced = LocalReduceMotion.current
    var ready by rememberSaveable { mutableStateOf(reduced) }
    LaunchedEffect(Unit) {
        if (!ready) withFrameNanos { ready = true }
    }

    val editing = focusTypes.firstOrNull { it.id == editingId }
    val showEditor = creating || editing != null
    Scaffold(
        modifier = Modifier
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .then(if (showEditor) Modifier.clearAndSetSemantics {} else Modifier),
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
                            .railPress(backSource, CircleShape, pressedScale = 0.965f),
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
        floatingActionButton = fab@{
            if (!ready) return@fab
            val fabSource = remember { MutableInteractionSource() }
            val fabShape = railPressShape(fabSource, 24.dp)
            var anchor by remember { mutableStateOf<LayoutCoordinates?>(null) }
            ExtendedFloatingActionButton(
                onClick = {
                    origin = anchor?.takeIf { it.isAttached }?.boundsInWindow() ?: Rect.Zero
                    creating = true
                },
                interactionSource = fabSource,
                modifier = Modifier
                    .onPlaced { anchor = it }
                    .railPress(fabSource, fabShape, pressedScale = 0.97f),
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
        val removableFocusTypes = remember(focusTypes) { focusTypes.filter { it.isRemovable } }
        var typeToDelete by remember { mutableStateOf<FocusType?>(null) }

        if (loading || !ready) {
            Spacer(Modifier.fillMaxSize())
        } else if (removableFocusTypes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RailSmoothShape(32.dp),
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
                            shape = RailSmoothShape(20.dp),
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
            // 第一行随新建按钮出现，其余逐帧排版。只在点击时计算展开位置。
            val rows = rememberOpeningItems(removableFocusTypes, batchSize = 1, initialCount = 1)
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(rows, key = { it.id }) { type ->
                    var anchor by remember { mutableStateOf<LayoutCoordinates?>(null) }
                    FocusTypeItem(
                        type = type,
                        modifier = Modifier
                            .animateItem(fadeInSpec = null)
                            .onPlaced { anchor = it },
                        onEdit = {
                            origin = anchor?.takeIf { it.isAttached }?.boundsInWindow() ?: Rect.Zero
                            editingId = type.id
                        },
                        onDelete = { typeToDelete = type },
                    )
                }
            }
        }

        typeToDelete?.let { type ->
            AlertDialog(
                onDismissRequest = { typeToDelete = null },
                shape = RailSmoothShape(28.dp),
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
                    val confirmSource = remember { MutableInteractionSource() }
                    Button(
                        interactionSource = confirmSource,
                        modifier = Modifier.railPress(confirmSource, CircleShape, pressedScale = 0.97f),
                        onClick = {
                            onDelete(type.id)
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
                    RailTextButton(onClick = { typeToDelete = null }) {
                        Text(stringResource(R.string.settings_cancel))
                    }
                },
            )
        }
    }

    if (showEditor) {
        fun closeEditor() {
            creating = false
            editingId = null
        }
        EditFocusTypeSheet(
            focusType = editing,
            origin = origin,
            missingPermissions = missingPermissions,
            onGrant = onGrant,
            onDismiss = ::closeEditor,
            onSave = onSave,
        )
    }
}

@Composable
internal fun FocusTypeItem(
    type: FocusType,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val deleteSource = remember { MutableInteractionSource() }
    val cardShape = railPressShape(interactionSource, 28.dp)

    Surface(
        onClick = onEdit,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .railPress(interactionSource, cardShape, pressedScale = 0.98f),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = RailSmoothShape(16.dp),
                    color = type.color.copy(alpha = 1f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = type.icon,
                            contentDescription = null,
                            tint = type.color.sceneForeground(),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = type.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val mode = dndChoices.firstOrNull { it.key == type.dndMode }
                    Text(
                        stringResource(mode?.label ?: R.string.settings_dnd_off),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (type.isRemovable) {
                    FilledTonalIconButton(
                        onClick = onDelete,
                        interactionSource = deleteSource,
                        modifier = Modifier.railPress(deleteSource, CircleShape, pressedScale = 0.965f),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.settings_delete),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.settings_edit_scene),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            ScenePreferenceSummary(type)
        }
    }
}

/** 新建和编辑共用同一份表单，只有新建会初始化场景。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditFocusTypeSheet(
    focusType: FocusType?,
    missingPermissions: List<PermissionType>,
    onGrant: (PermissionType) -> Unit,
    onDismiss: () -> Unit,
    onSave: (FocusType) -> Unit,
    origin: Rect = Rect.Zero,
) {
    val creating = focusType == null
    // 窗口只负责展开和关闭，草稿随表单分帧创建。输入时也只更新表单。
    SceneEditorSheet(origin, creating, onDismiss, onSave) { cancel, save ->
        val haptic = LocalHapticFeedback.current

        val initial = focusType ?: run {
            val id = rememberSaveable { UUID.randomUUID().toString() }
            remember(id) {
                val color = SCENE_PRESET_COLORS.first().first
                FocusType(
                    id = id,
                    displayName = "",
                    iconName = "Lightbulb",
                    colorHex = color.toArgb(),
                    containerColorHex = color.copy(alpha = 0.2f).toArgb(),
                    dndMode = DND_OFF,
                )
            }
        }
        var displayName by rememberSaveable(initial.id) { mutableStateOf(initial.displayName) }
        var selectedIconName by rememberSaveable(initial.id) { mutableStateOf(initial.iconName) }
        var colorHex by rememberSaveable(initial.id) { mutableIntStateOf(initial.colorHex) }
        val selectedColor = Color(colorHex)
        var keepScreenOn by rememberSaveable(initial.id) { mutableStateOf(initial.keepScreenOn) }
        var pausedApps by rememberSaveable(initial.id) { mutableStateOf(initial.pausedAppPackages) }

        // 收起规则时只改变显示状态，旧版的来电、通知和名单设置保留到下次展开。
        var dndMode by rememberSaveable(initial.id) { mutableStateOf(initial.dndMode) }
        var lastLevel by rememberSaveable(initial.id) { mutableStateOf(DND_PRIORITY) }
        val activeLevel = dndChoices.firstOrNull { it.key == dndMode }
        val dndEnabled = activeLevel != null
        var allowNotifications by rememberSaveable(initial.id) { mutableStateOf(initial.allowNotifications) }
        var muteNotificationPreview by rememberSaveable(initial.id) { mutableStateOf(initial.muteNotificationPreview) }
        var callFilter by rememberSaveable(initial.id) { mutableStateOf(initial.callFilter) }
        var allowRepeatedCalls by rememberSaveable(initial.id) { mutableStateOf(initial.allowRepeatedCalls) }
        var autoReplySms by rememberSaveable(initial.id) { mutableStateOf(initial.autoReplySms) }
        var allowedAppPackages by rememberSaveable(initial.id) { mutableStateOf(initial.allowedAppPackages) }
        val selectedAppPackages = remember(allowedAppPackages) {
            allowedAppPackages.notificationPackages()
        }

        var showAppPicker by rememberSaveable { mutableStateOf(false) }
        var showPausePicker by rememberSaveable { mutableStateOf(false) }
        var showIconPicker by rememberSaveable { mutableStateOf(false) }
        var showColors by rememberSaveable(initial.id) { mutableStateOf(creating) }
        var showFullColorPicker by rememberSaveable { mutableStateOf(false) }
        var showTemplateDialog by rememberSaveable { mutableStateOf(false) }
        val unchanged = !creating && displayName == initial.displayName
        val draft = initial.copy(
            displayName = if (unchanged) displayName else FocusName.clean(displayName),
            iconName = selectedIconName,
            colorHex = colorHex,
            containerColorHex = if (colorHex == initial.colorHex) {
                initial.containerColorHex
            } else {
                selectedColor.copy(alpha = 0.2f).toArgb()
            },
            allowNotifications = allowNotifications,
            muteNotificationPreview = muteNotificationPreview,
            dndMode = dndMode,
            callFilter = callFilter,
            allowRepeatedCalls = allowRepeatedCalls,
            autoReplySms = autoReplySms,
            keepScreenOn = keepScreenOn,
            allowedAppPackages = allowedAppPackages,
            pausedAppPackages = pausedApps,
        )
        val canSave = draft != initial && (FocusName.isValid(displayName) || (unchanged && displayName.isNotBlank()))
        var openRule by rememberSaveable(initial.id) { mutableStateOf<PriorityRule?>(null) }
        val reduced = LocalReduceMotion.current
        val levelRequester = remember { BringIntoViewRequester() }
        var revealLevel by remember { mutableStateOf(false) }

        fun toggleRule(rule: PriorityRule) {
            openRule = if (openRule == rule) null else rule
        }

        fun changeDndMode(mode: String) {
            if (mode == DND_OFF) lastLevel = dndMode
            dndMode = mode
            openRule = null
            revealLevel = mode != DND_OFF && !reduced
        }

        if (showTemplateDialog) {
            TemplateSelectionDialog(
                onDismiss = { showTemplateDialog = false },
                onTemplateSelected = { name, iconName, color ->
                    displayName = name
                    selectedIconName = iconName
                    colorHex = color.toArgb()
                    showTemplateDialog = false
                },
            )
        }

        if (showPausePicker) {
            AppPickerDialog(
                initialSelectedPackages = pausedApps,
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
                onDismiss = { showAppPicker = false },
                onConfirm = { updatedSet ->
                    if (updatedSet != selectedAppPackages) allowedAppPackages = updatedSet.joinToString(",")
                    showAppPicker = false
                },
            )
        }

        if (showIconPicker) {
            IconPickerSheet(
                selectedIconName = selectedIconName,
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
                    colorHex = color.toArgb()
                    showFullColorPicker = false
                },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 20.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(if (creating) R.string.settings_add_scene else R.string.settings_edit_scene_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (creating) {
                    RailTextButton(onClick = { showTemplateDialog = true }) {
                        Text(stringResource(R.string.fts_template))
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                PickerCloseButton(cancel)
            }

            val sceneIdentity: @Composable () -> Unit = {
                ExpressiveGroupCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SceneIconButton(selectedIconName, selectedColor, onClick = { showIconPicker = true })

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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                )
                            }
                        }
                        FilledTonalIconToggleButton(
                            checked = showColors,
                            onCheckedChange = { showColors = it },
                        ) {
                            Icon(Icons.Default.Palette, contentDescription = stringResource(R.string.scene_choose_color))
                        }
                    }

                    FocusNameHint(displayName, selectedIconName, initial.id, unchanged)
                    RailExpand(visible = showColors) {
                        Column {
                            Spacer(Modifier.height(8.dp))
                            ColorSwatchRow(
                                selectedColor = selectedColor,
                                onColorSelected = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    colorHex = it.toArgb()
                                },
                                onOpenFullPicker = { showFullColorPicker = true },
                            )
                        }
                    }
                }
            }

            SceneEditorFields(animate = !origin.isEmpty, header = sceneIdentity) {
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
                            RailTextButton(onClick = { onGrant(permission) }) {
                                Text(stringResource(permission.titleRes))
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                            }
                        }
                    }
                    EditorInsetDivider()
                    EditorSwitchRow(
                        icon = Icons.Default.BrightnessHigh,
                        title = stringResource(R.string.settings_keep_screen_on_label),
                        checked = keepScreenOn,
                        onCheckedChange = { keepScreenOn = it },
                    )
                }

                ExpressiveGroupCard {
                    EditorSwitchRow(
                        icon = activeLevel?.icon ?: Icons.Default.DoNotDisturbOff,
                        title = stringResource(R.string.settings_dnd_section),
                        subtitle = stringResource(R.string.settings_dnd_hint),
                        checked = dndEnabled,
                        onCheckedChange = { changeDndMode(if (it) lastLevel else DND_OFF) },
                    )
                    RailExpand(visible = dndEnabled) {
                        val level = if (dndEnabled) dndMode else lastLevel
                        // 打开旧场景不滚动。用户开启勿扰时，等展开完成再按实际高度定位。
                        LaunchedEffect(level, transition.currentState) {
                            if (revealLevel && transition.currentState == EnterExitState.Visible) {
                                revealLevel = false
                                withFrameNanos { }
                                levelRequester.bringIntoView()
                            }
                        }
                        Column(
                            Modifier
                                .animateContentSize(
                                    animationSpec = if (reduced) snap() else spring(dampingRatio = 0.86f, stiffness = 490f),
                                )
                                .bringIntoViewRequester(levelRequester),
                        ) {
                            Spacer(Modifier.height(10.dp))
                            DndLevelSelector(level = level, onSelect = ::changeDndMode)
                            if (level == DND_PRIORITY) {
                                Spacer(Modifier.height(4.dp))
                                PriorityRuleRow(
                                    status = draft.notificationStatus(selectedAppPackages.size),
                                    expanded = openRule == PriorityRule.NOTIFICATIONS,
                                    onClick = { toggleRule(PriorityRule.NOTIFICATIONS) },
                                    expandedAction = {
                                        val label = stringResource(R.string.settings_allow_notif)
                                        Switch(
                                            modifier = Modifier.semantics { contentDescription = label },
                                            checked = allowNotifications,
                                            onCheckedChange = { allowNotifications = it },
                                        )
                                    },
                                ) {
                                    RailExpand(visible = allowNotifications) {
                                        Column {
                                            SceneAppsEditor(
                                                title = stringResource(R.string.settings_app_whitelist_card_title),
                                                summary = if (selectedAppPackages.isEmpty()) {
                                                    stringResource(R.string.settings_app_whitelist_all_apps)
                                                } else {
                                                    stringResource(R.string.settings_app_whitelist_selected_count, selectedAppPackages.size)
                                                },
                                                icon = Icons.Default.Apps,
                                                packages = selectedAppPackages,
                                                onClick = { showAppPicker = true },
                                            )
                                            EditorInsetDivider()
                                            EditorSwitchRow(
                                                icon = Icons.Default.VisibilityOff,
                                                title = stringResource(R.string.settings_mute_preview),
                                                checked = muteNotificationPreview,
                                                onCheckedChange = { muteNotificationPreview = it },
                                            )
                                        }
                                    }
                                }
                                EditorInsetDivider()
                                PriorityRuleRow(
                                    status = draft.callStatus(),
                                    expanded = openRule == PriorityRule.CALLS,
                                    onClick = { toggleRule(PriorityRule.CALLS) },
                                ) {
                                    Spacer(Modifier.height(4.dp))
                                    CallFilterGrid(selectedKey = callFilter, onSelect = { callFilter = it })
                                    RailExpand(visible = allowsRepeatOverride(callFilter)) {
                                        Column {
                                            EditorInsetDivider()
                                            EditorSwitchRow(
                                                icon = Icons.AutoMirrored.Filled.PhoneCallback,
                                                title = stringResource(R.string.settings_call_repeat),
                                                subtitle = stringResource(R.string.settings_call_repeat_desc),
                                                checked = allowRepeatedCalls,
                                                onCheckedChange = { allowRepeatedCalls = it },
                                            )
                                        }
                                    }
                                    RailExpand(visible = callFilter != "EVERYONE") {
                                        Column {
                                            EditorInsetDivider()
                                            EditorSwitchRow(
                                                icon = Icons.Default.Sms,
                                                title = stringResource(R.string.settings_auto_reply_sms),
                                                subtitle = stringResource(R.string.settings_auto_reply_sms_desc),
                                                checked = autoReplySms,
                                                onCheckedChange = { autoReplySms = it },
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = stringResource(
                                        if (level == DND_ALARMS) R.string.settings_dnd_alarms_hint
                                        else R.string.settings_dnd_silence_hint,
                                    ),
                                    modifier = Modifier.padding(top = 12.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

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
                        onClick = cancel,
                        interactionSource = cancelSource,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .railPress(cancelSource, CircleShape, pressedScale = 0.97f),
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
                        onClick = { save(draft) },
                        enabled = canSave,
                        interactionSource = saveSource,
                        modifier = Modifier
                            .weight(1.5f)
                            .heightIn(min = 52.dp)
                            .railPress(saveSource, CircleShape, pressedScale = 0.97f),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(
                            text = stringResource(if (creating) R.string.action_done else R.string.settings_save_settings),
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.SceneEditorFields(
    animate: Boolean,
    header: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 名称、图标和颜色随标题一起就位，应用和勿扰规则不阻塞输入框。
    val spacing = Arrangement.spacedBy(12.dp)
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
            .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = spacing,
    ) {
        header()
        RailTransitionContent(enabled = animate) {
            Column(verticalArrangement = spacing, content = content)
        }
    }
}

@Composable
private fun ExpressiveGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RailSmoothShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            content = content,
        )
    }
}

@Composable
private fun EditorInsetDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
        thickness = 0.75.dp,
        modifier = Modifier.padding(vertical = 3.dp),
    )
}

@Composable
private fun EditorSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .railToggle(checked, onCheckedChange, radius = 14.dp)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}

@Composable
private fun SceneIconButton(iconName: String, color: Color, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val shape = railPressShape(source, 18.dp)
    val reduced = LocalReduceMotion.current
    val background by animateColorAsState(
        targetValue = color.copy(alpha = 1f),
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.9f, stiffness = 500f),
        label = "scene_icon_color",
    )
    Box(
        modifier = Modifier
            .size(56.dp)
            .railPress(source, shape, pressedScale = 0.955f)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), shape = shape, color = background) {
            AnimatedContent(
                modifier = Modifier.wrapContentSize(),
                targetState = iconName,
                contentAlignment = Alignment.Center,
                transitionSpec = {
                    if (reduced) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (scaleIn(animationSpec = Motion.press, initialScale = 0.72f) + fadeIn(tween(Motion.Fast))) togetherWith
                            fadeOut(tween(Motion.Instant))
                    }
                },
                label = "scene_icon",
            ) { name ->
                Icon(
                    imageVector = FocusTypeIcons.ICON_MAP[name] ?: Icons.Default.Lightbulb,
                    contentDescription = stringResource(R.string.fts_change_icon_cd),
                    tint = background.sceneForeground(),
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Surface(
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 3.dp, y = 3.dp).size(20.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shadowElevation = 2.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(11.dp))
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(
    selectedColor: Color,
    onColorSelected: (Color) -> Unit,
    onOpenFullPicker: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SCENE_PRESET_COLORS.forEach { (color, label) ->
            val description = stringResource(label)
            val isSelected = (selectedColor == color)
            val source = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .sizeIn(maxWidth = 46.dp, maxHeight = 46.dp)
                        .aspectRatio(1f)
                        .semantics { contentDescription = description }
                        .selectable(
                            selected = isSelected,
                            interactionSource = source,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { onColorSelected(color) },
                        )
                        .padding(4.dp)
                        .railPress(source, CircleShape, pressedScale = 0.9f)
                        .border(
                            width = if (isSelected) 2.5.dp else 0.dp,
                            color = if (isSelected) color else Color.Transparent,
                            shape = CircleShape,
                        )
                        .padding(if (isSelected) 3.5.dp else 2.dp)
                        .clip(CircleShape)
                        .background(color),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = color.sceneForeground(),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        val paletteSource = remember { MutableInteractionSource() }
        val isCustomSelected = SCENE_PRESET_COLORS.none { it.first == selectedColor }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .sizeIn(maxWidth = 46.dp, maxHeight = 46.dp)
                    .aspectRatio(1f)
                    .semantics { selected = isCustomSelected }
                    .clickable(
                        interactionSource = paletteSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onOpenFullPicker,
                    )
                    .padding(4.dp)
                    .railPress(paletteSource, CircleShape, pressedScale = 0.9f)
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
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(if (isCustomSelected) selectedColor else MaterialTheme.colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isCustomSelected) Icons.Default.Check else Icons.Default.Palette,
                        contentDescription = stringResource(R.string.fts_palette_open_cd),
                        modifier = Modifier.size(12.dp),
                        tint = if (isCustomSelected) selectedColor.sceneForeground() else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerCloseButton(onDismiss: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    FilledTonalIconButton(
        onClick = onDismiss,
        interactionSource = source,
        shape = CircleShape,
        modifier = Modifier.size(36.dp).railPress(source, CircleShape, pressedScale = 0.965f),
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

/** 图标选择器弹窗 */
@Composable
private fun IconPickerSheet(
    selectedIconName: String,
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
            shape = RailSmoothShape(32.dp),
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
                    PickerCloseButton(onDismiss)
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
                        val shape = railPressShape(source, if (isSelected) 24.dp else 18.dp)
                        Surface(
                            selected = isSelected,
                            onClick = { onIconSelected(iconName) },
                            interactionSource = source,
                            shape = shape,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .railPress(source, shape, pressedScale = 0.94f),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = iconName,
                                    modifier = Modifier.size(30.dp),
                                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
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
            shape = RailSmoothShape(32.dp),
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
                    PickerCloseButton(onDismiss)
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RailSmoothShape(22.dp),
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

                        val confirmSource = remember { MutableInteractionSource() }
                        Button(
                            onClick = { onColorSelected(currentColor) },
                            interactionSource = confirmSource,
                            modifier = Modifier.railPress(confirmSource, CircleShape, pressedScale = 0.97f),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_confirm),
                                fontWeight = FontWeight.ExtraBold,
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
                        val source = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .railPress(source, CircleShape, pressedScale = 0.9f)
                                .clip(CircleShape)
                                .background(pColor)
                                .border(
                                    width = if (isPicked) 2.5.dp else 0.dp,
                                    color = if (isPicked) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable(interactionSource = source) {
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
                                    tint = pColor.sceneForeground(),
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
                else -> stringResource(R.string.scene_name_visibility)
            },
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = color,
        )
        Text(
            text = stringResource(R.string.focus_name_length, count, max),
            modifier = Modifier.railNumberMotion(count),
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
            shape = RailSmoothShape(32.dp),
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
                    PickerCloseButton(onDismiss)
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
                        val shape = railPressShape(source, 20.dp)
                        Surface(
                            onClick = { onTemplateSelected(name, iconName, color) },
                            interactionSource = source,
                            modifier = Modifier.railPress(source, shape, pressedScale = 0.96f),
                            shape = shape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    modifier = Modifier.size(36.dp),
                                    shape = RailSmoothShape(12.dp),
                                    color = color,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            icon,
                                            contentDescription = null,
                                            tint = color.sceneForeground(),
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
