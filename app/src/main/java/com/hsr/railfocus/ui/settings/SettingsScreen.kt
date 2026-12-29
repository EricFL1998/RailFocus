package com.hsr.railfocus.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hsr.railfocus.BuildConfig
import com.hsr.railfocus.R
import com.hsr.railfocus.data.preferences.MapChoice
import com.hsr.railfocus.data.repository.FactsSyncStatus
import com.hsr.railfocus.data.repository.UpdateCheckResult
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.PermissionState
import com.hsr.railfocus.domain.model.PermissionStatus
import com.hsr.railfocus.domain.model.PermissionType
import com.hsr.railfocus.ui.account.UserAvatar
import com.hsr.railfocus.ui.components.RailExpand
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.components.RailTransitionContent
import com.hsr.railfocus.ui.components.UpdateAvailableDialog
import com.hsr.railfocus.ui.components.map.LocalMapChoice
import com.hsr.railfocus.ui.components.map.LocalSelectMap
import com.hsr.railfocus.ui.components.map.MapConsentDialog
import com.hsr.railfocus.ui.components.rememberOpeningItems
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railAction
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.ui.theme.railPress
import com.hsr.railfocus.ui.theme.railPressShape
import com.hsr.railfocus.ui.theme.railToggle
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/**
 * 设置页面
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onNavigateToFocusTypeSettings: (() -> Unit)? = null,
    onNavigateToAuth: (() -> Unit)? = null,
    onNavigateToAccountSettings: (() -> Unit)? = null,
    active: Boolean = true,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val authState by viewModel.authState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    // 供启动器回调等非 Composable 上下文使用的文案模板，需在 composable 中提前求值
    val exportFailedTemplate = stringResource(R.string.settings_export_failed)
    val importFailedTemplate = stringResource(R.string.settings_import_failed_with_reason)
    var showClearDataDialog by remember { mutableStateOf(false) }
    val updateCheck by viewModel.updateCheckState.collectAsState()
    val pendingUpdate by viewModel.pendingUpdate.collectAsState()
    val scope = rememberCoroutineScope()

    val appVersion = BuildConfig.VERSION_NAME
    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.let { stream ->
                    viewModel.exportData(stream, appVersion) { success, msg ->
                        scope.launch {
                            snackbarHostState.showSnackbar(msg)
                        }
                    }
                }
            } catch (e: Exception) {
                scope.launch {
                    snackbarHostState.showSnackbar(exportFailedTemplate.format(e.message))
                }
            }
        }
    }

    // 导入备份：先确认，再读取文件
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
        }
    }

    // 打开设置页时自动静默检查一次更新，并同步最新账号资料
    if (active) LaunchedEffect(Unit) {
        viewModel.checkForUpdate(appVersion, silent = true)
        viewModel.refreshAccountIfLoggedIn()
    }

    // 手动检查的结果通过 snackbar 反馈（有新版本时走弹窗，不在这里提示）
    val msgUpToDate = stringResource(R.string.settings_update_up_to_date)
    val msgNoRelease = stringResource(R.string.settings_update_no_release)
    val msgCheckFailed = stringResource(R.string.settings_update_failed)
    LaunchedEffect(updateCheck) {
        val result = (updateCheck as? UpdateCheckState.Done)?.result ?: return@LaunchedEffect
        val message = when (result) {
            is UpdateCheckResult.UpToDate -> msgUpToDate
            is UpdateCheckResult.NoRelease -> msgNoRelease
            is UpdateCheckResult.Failure -> msgCheckFailed
            is UpdateCheckResult.UpdateAvailable -> null
        }
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.resetUpdateCheck()
        }
    }

    // 预排版时只读本机权限，提前确定首屏行数。真正进入时复查，以免沿用过期状态。
    val permissionStates by viewModel.permissionStates.collectAsState()
    LaunchedEffect(active) {
        viewModel.refreshPermissions()
    }

    // 普通运行时权限（定位/通知/录音）请求结果
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshPermissions()
    }

    // 特殊权限（悬浮窗/勿扰/使用统计）从系统设置页返回后刷新
    val specialPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshPermissions()
    }

    val onRequestPermission: (PermissionType) -> Unit = { type ->
        when (type) {
            PermissionType.LOCATION -> permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            )
            PermissionType.NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                }
            }
            PermissionType.RECORD_AUDIO -> {
                permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            }
            PermissionType.SYSTEM_ALERT_WINDOW -> specialPermissionLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    "package:${context.packageName}".toUri(),
                )
            )
            PermissionType.DO_NOT_DISTURB -> specialPermissionLauncher.launch(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            )
            PermissionType.USAGE_STATS -> specialPermissionLauncher.launch(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            )
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        fontWeight = FontWeight.Black,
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        SettingsList(
            authState = authState,
            onAccountClick = {
                if (authState is AuthState.LoggedIn) {
                    onNavigateToAccountSettings?.invoke()
                } else {
                    onNavigateToAuth?.invoke()
                }
            },
            permissionStates = permissionStates,
            onRequestPermission = onRequestPermission,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            firstOptions = {
                item("appearance") {
                    SettingsChoiceSection(
                        title = stringResource(R.string.settings_section_appearance),
                        icon = Icons.Default.Brush,
                        options = themeChoices,
                        selectedKey = uiState.themeMode,
                        onSelect = viewModel::setThemeMode,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                onNavigateToFocusTypeSettings?.let { openScenes ->
                    item("scenes") {
                        SettingsSection(modifier = Modifier.padding(horizontal = 16.dp)) {
                            SettingsClickableItem(
                                icon = Icons.Default.Tune,
                                title = stringResource(R.string.settings_focus_management),
                                summary = stringResource(R.string.settings_scene_preferences),
                                onClick = openScenes,
                            )
                        }
                    }
                }
            },
        ) {
            item("preferences") {
                val ambientEnabled by viewModel.ambientSoundEnabled.collectAsStateWithLifecycle()
                val ambientVolume by viewModel.ambientSoundVolume.collectAsStateWithLifecycle()
                val stationAnnouncementEnabled by viewModel.stationAnnouncementEnabled.collectAsStateWithLifecycle()
                val keepScreenOnEnabled by viewModel.keepScreenOnEnabled.collectAsStateWithLifecycle()
                val passengerSyncEnabled by viewModel.passengerSyncEnabled.collectAsStateWithLifecycle()
                SettingsSection(modifier = Modifier.padding(horizontal = 16.dp)) {
                    val mapChoice = LocalMapChoice.current
                    if (mapChoice != MapChoice.Unavailable && mapChoice != MapChoice.Loading) {
                        var prompt by rememberSaveable { mutableStateOf(false) }
                        val selectMap = LocalSelectMap.current
                        if (prompt) MapConsentDialog { prompt = false }
                        SettingsToggleRow(
                            icon = Icons.Default.Map,
                            title = stringResource(R.string.amap_setting),
                            summary = stringResource(R.string.amap_setting_summary),
                            checked = mapChoice == MapChoice.Amap,
                            onToggle = { if (it) prompt = true else selectMap(false) },
                        )
                    }
                    SettingsToggleRow(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        title = stringResource(R.string.settings_ambient_sound),
                        summary = stringResource(R.string.settings_ambient_sound_summary),
                        checked = ambientEnabled,
                        onToggle = viewModel::setAmbientSoundEnabled,
                    )
                    RailExpand(visible = ambientEnabled) {
                        AmbientVolumeSlider(ambientVolume, viewModel::setAmbientSoundVolume)
                    }
                    SettingsToggleRow(
                        icon = Icons.Default.Notifications,
                        title = stringResource(R.string.settings_station_announcement),
                        summary = stringResource(R.string.settings_station_announcement_summary),
                        checked = stationAnnouncementEnabled,
                        onToggle = viewModel::setStationAnnouncementEnabled,
                    )
                    SettingsToggleRow(
                        icon = Icons.Default.BrightnessHigh,
                        title = stringResource(R.string.settings_keep_screen_on),
                        summary = stringResource(R.string.settings_keep_screen_on_summary),
                        checked = keepScreenOnEnabled,
                        onToggle = viewModel::setKeepScreenOnEnabled,
                    )
                    PassengerSyncSection(
                        isLoggedIn = authState is AuthState.LoggedIn,
                        enabled = passengerSyncEnabled,
                        onToggle = viewModel::setPassengerSyncEnabled,
                    )
                }
            }

            item("density") {
                // 专注页密度设置
                SettingsChoiceSection(
                    title = stringResource(R.string.settings_focus_density),
                    icon = Icons.Default.CenterFocusStrong,
                    options = densityChoices,
                    selectedKey = viewModel.focusDensity.collectAsState().value,
                    onSelect = viewModel::setFocusDensity,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            item("facts") {
                FactsSyncSection(
                    status = viewModel.factsSyncStatus.collectAsStateWithLifecycle().value,
                    feedback = viewModel.factsSyncFeedback.collectAsStateWithLifecycle().value,
                    onSync = viewModel::syncFacts,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            item("about") {
                SettingsSection(
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    val checkingUpdate = updateCheck is UpdateCheckState.Checking
                    val updateAvailable = pendingUpdate != null
                    SettingsClickableItem(
                        icon = Icons.Default.SystemUpdateAlt,
                        title = stringResource(R.string.settings_check_update),
                        summary = when {
                            checkingUpdate -> stringResource(R.string.settings_checking_update)
                            updateAvailable -> stringResource(
                                R.string.settings_update_found,
                                pendingUpdate!!.version,
                            )
                            else -> stringResource(R.string.settings_current_version, appVersion)
                        },
                        summaryColor = if (updateAvailable) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        onClick = { viewModel.checkForUpdate(appVersion) },
                    )
                    SettingsClickableItem(
                        icon = Icons.Default.Description,
                        title = stringResource(R.string.legal_terms),
                        summary = stringResource(R.string.legal_terms_summary),
                        onClick = onOpenTerms,
                    )
                    SettingsClickableItem(
                        icon = Icons.Default.Policy,
                        title = stringResource(R.string.settings_privacy),
                        summary = stringResource(R.string.legal_privacy_summary),
                        onClick = onOpenPrivacy,
                    )
                }
            }

            item("backup") {
                // 数据备份：导出全部数据
                SettingsSection(
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    SettingsClickableItem(
                        icon = Icons.Default.FileDownload,
                        title = stringResource(R.string.settings_export_data),
                        summary = stringResource(R.string.settings_export_data_summary),
                        onClick = {
                            val timeStr = java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.getDefault()).format(java.util.Date())
                            createDocLauncher.launch("rail_focus_backup_$timeStr.zip")
                        },
                    )
                    SettingsClickableItem(
                        icon = Icons.Default.FileUpload,
                        title = stringResource(R.string.settings_import_data),
                        summary = stringResource(R.string.settings_import_data_summary),
                        onClick = {
                            openDocLauncher.launch(arrayOf("application/zip", "application/octet-stream", "application/json", "*/*"))
                        },
                    )
                }
            }

            item("clear") {
                // 清除数据：警告色、独立
                ClearDataSection(
                    onClearClick = { showClearDataDialog = true },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        if (showClearDataDialog) {
            AlertDialog(
                shape = SettingsGroupShape,
                onDismissRequest = { showClearDataDialog = false },
                title = { Text(stringResource(R.string.settings_clear_data)) },
                text = { Text(stringResource(R.string.settings_clear_data_confirm)) },
                confirmButton = {
                    RailTextButton(
                        onClick = {
                            viewModel.clearAllData()
                            showClearDataDialog = false
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text(stringResource(R.string.settings_confirm_clear))
                    }
                },
                dismissButton = {
                    RailTextButton(onClick = { showClearDataDialog = false }) {
                        Text(stringResource(R.string.settings_cancel))
                    }
                }
            )
        }

        pendingImportUri?.let { uri ->
            AlertDialog(
                shape = SettingsGroupShape,
                onDismissRequest = { pendingImportUri = null },
                title = { Text(stringResource(R.string.settings_import_data)) },
                text = { Text(stringResource(R.string.settings_import_data_summary)) },
                confirmButton = {
                    RailTextButton(
                        onClick = {
                            pendingImportUri = null
                            try {
                                context.contentResolver.openInputStream(uri)?.let { stream ->
                                    viewModel.importData(stream) { success, msg ->
                                        scope.launch {
                                            snackbarHostState.showSnackbar(msg)
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                scope.launch {
                                    snackbarHostState.showSnackbar(importFailedTemplate.format(e.message))
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.action_import))
                    }
                },
                dismissButton = {
                    RailTextButton(onClick = { pendingImportUri = null }) {
                        Text(stringResource(R.string.settings_cancel))
                    }
                }
            )
        }

        val updateInfo =
            ((updateCheck as? UpdateCheckState.Done)?.result as? UpdateCheckResult.UpdateAvailable)?.info
        var dismissedUpdateVersion by remember { mutableStateOf<String?>(null) }
        if (updateInfo != null && dismissedUpdateVersion != updateInfo.version) {
            UpdateAvailableDialog(
                info = updateInfo,
                onDismissed = {
                    dismissedUpdateVersion = updateInfo.version
                    viewModel.dismissPendingUpdate()
                },
            )
        }
    }
}

@Composable
internal fun SettingsList(
    authState: AuthState,
    onAccountClick: () -> Unit,
    permissionStates: List<PermissionState>,
    onRequestPermission: (PermissionType) -> Unit,
    modifier: Modifier = Modifier,
    firstOptions: LazyListScope.() -> Unit,
    content: LazyListScope.() -> Unit,
) {
    // 列表和顶栏一起建立，账户卡分帧组合。首次排版后才开始添加权限行，返回时保留滚动位置。
    val reduced = LocalReduceMotion.current
    var accountReady by rememberSaveable { mutableStateOf(reduced) }
    var showPreferences by rememberSaveable { mutableStateOf(reduced) }
    val missingPermissions = remember(permissionStates) {
        permissionStates.filter { it.status != PermissionStatus.GRANTED }
    }
    val visiblePermissions = when {
        !accountReady -> emptyList()
        showPreferences || missingPermissions.isEmpty() -> missingPermissions
        else -> rememberPermissionRows(missingPermissions)
    }
    val optionsReady = accountReady && visiblePermissions.size == missingPermissions.size
    // 权限全部开启时首屏还会容纳多组开关，避免和外观、场景选项在同一帧测量。
    if (optionsReady && !showPreferences) {
        LaunchedEffect(Unit) { withFrameNanos { showPreferences = true } }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(top = 8.dp, bottom = 38.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item("account") {
            RailTransitionContent(enabled = !accountReady) {
                SettingsAccountCard(
                    authState = authState,
                    onClick = onAccountClick,
                    modifier = Modifier.padding(horizontal = 16.dp).onSizeChanged { accountReady = true },
                )
            }
        }
        if (visiblePermissions.isNotEmpty()) {
            item("permissions") {
                PermissionsReminderSection(
                    missingPermissions = visiblePermissions,
                    onRequestPermission = onRequestPermission,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        if (optionsReady) firstOptions()
        if (showPreferences) content()
    }
}

@Composable
internal fun rememberPermissionRows(permissions: List<PermissionState>): List<PermissionState> =
    rememberOpeningItems(permissions, batchSize = 2, initialCount = 1)

@Composable
internal fun PermissionsReminderSection(
    missingPermissions: List<PermissionState>,
    onRequestPermission: (PermissionType) -> Unit,
    modifier: Modifier = Modifier
) {
    SettingsSection(modifier) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Default.GppMaybe,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = stringResource(R.string.settings_permissions_missing_hint),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        // 每个未开启的权限单独一行，点按即发起对应的开启流程
        missingPermissions.forEach { state ->
            PermissionReminderRow(
                state = state,
                onClick = { onRequestPermission(state.type) },
            )
        }
    }
}

@Composable
private fun PermissionReminderRow(
    state: PermissionState,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .railAction(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = permissionIcon(state.type.icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = stringResource(state.type.titleRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(state.type.descriptionRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = stringResource(R.string.perm_state_grant),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/** PermissionType.icon 字符串名到 Material 图标的映射 */
private fun permissionIcon(name: String): ImageVector = when (name) {
    "notifications" -> Icons.Default.Notifications
    "picture_in_picture" -> Icons.Default.PictureInPicture
    "do_not_disturb" -> Icons.Default.DoNotDisturb
    "bar_chart" -> Icons.Default.BarChart
    "record_voice_over" -> Icons.Default.RecordVoiceOver
    "location_on" -> Icons.Default.LocationOn
    else -> Icons.Default.GppMaybe
}

private val SettingsGroupShape = RailSmoothShape(28.dp)

@Composable
private fun SettingsIcon(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
}

@Composable
private fun ClearDataSection(
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = railPressShape(interactionSource, 28.dp)
    Card(
        onClick = onClearClick,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .railPress(interactionSource, shape, pressedScale = 0.98f),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsIcon(Icons.Default.DeleteForever, tint = MaterialTheme.colorScheme.onErrorContainer)
            Text(
                text = stringResource(R.string.settings_clear_data),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun AmbientVolumeSlider(ambientVolume: Int, onVolumeChange: (Int) -> Unit) {
    val label = stringResource(R.string.settings_ambient_volume)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 58.dp, end = 20.dp, bottom = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${ambientVolume}%",
                modifier = Modifier.railNumberMotion(ambientVolume),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = ambientVolume.toFloat(),
            onValueChange = { onVolumeChange(it.toInt()) },
            valueRange = 0f..100f,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
    }
}

@Composable
internal fun PassengerSyncSection(
    isLoggedIn: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsToggleRow(
        icon = Icons.Default.Groups,
        title = stringResource(R.string.settings_passenger_sync_title),
        summary = stringResource(
            if (isLoggedIn) R.string.settings_passenger_sync_summary
            else R.string.settings_passenger_sync_need_login,
        ),
        checked = enabled,
        onToggle = if (isLoggedIn) onToggle else null,
        modifier = modifier,
    )
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    summary: String,
    checked: Boolean,
    onToggle: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val rowModifier = if (onToggle != null) {
        modifier.railToggle(checked, onToggle)
    } else {
        modifier
    }
    SettingsRow(icon, title, summary, rowModifier) {
        if (onToggle != null) {
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

private val themeChoices = listOf(
    PreferenceChoice("auto", R.string.settings_theme_auto, Icons.Default.BrightnessAuto),
    PreferenceChoice("light", R.string.settings_theme_light, Icons.Default.LightMode),
    PreferenceChoice("dark", R.string.settings_theme_dark, Icons.Default.DarkMode),
)

private val densityChoices = listOf(
    PreferenceChoice("pure", R.string.focus_density_pure, Icons.Default.CropSquare),
    PreferenceChoice("standard", R.string.focus_density_standard, Icons.Default.ViewAgenda),
    PreferenceChoice("full", R.string.focus_density_full, Icons.Default.Dashboard),
)

@Composable
private fun SettingsChoiceSection(
    title: String,
    icon: ImageVector,
    options: List<PreferenceChoice>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsSection(modifier = modifier) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SettingsIcon(icon = icon)
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Row(
                modifier = Modifier.fillMaxWidth().selectableGroup().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                options.forEach { (key, label, optionIcon) ->
                    val selected = key == selectedKey
                    val source = remember { MutableInteractionSource() }
                    val shape = railPressShape(source, if (selected) 20.dp else 16.dp)
                    Surface(
                        selected = selected,
                        onClick = { onSelect(key) },
                        interactionSource = source,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .railPress(source, shape, pressedScale = 0.965f),
                        shape = shape,
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                        ) {
                            Icon(
                                imageVector = if (selected) Icons.Default.Check else optionIcon,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(label),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FactsSyncSection(
    status: FactsSyncStatus,
    feedback: FactsSyncFeedback,
    onSync: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val syncing = status.syncing || feedback == FactsSyncFeedback.Syncing
    val failed = feedback == FactsSyncFeedback.Failed
    val action = when {
        syncing -> R.string.facts_sync_in_progress
        status.hasMore -> R.string.facts_sync_continue
        failed -> R.string.facts_sync_retry
        else -> R.string.facts_sync_now
    }
    val message = when {
        syncing -> null
        failed -> R.string.facts_sync_failed
        status.hasMore -> R.string.facts_sync_partial
        feedback == FactsSyncFeedback.Synced -> R.string.facts_sync_success
        feedback == FactsSyncFeedback.UpToDate -> R.string.facts_sync_up_to_date
        else -> null
    }
    val lastCheck = remember(status.lastSyncAtMs) {
        if (status.lastSyncAtMs > 0L) {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(status.lastSyncAtMs))
        } else null
    }
    SettingsSection(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsIcon(icon = Icons.Default.Lightbulb)
            Column(modifier = Modifier.weight(1f)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.facts_sync_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.facts_sync_cached, status.activeCloudCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (lastCheck == null) {
                                stringResource(R.string.facts_sync_never_checked)
                            } else {
                                stringResource(R.string.facts_sync_last_check, lastCheck)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val syncSource = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = onSync,
                        interactionSource = syncSource,
                        modifier = Modifier.railPress(syncSource, CircleShape, pressedScale = 0.97f),
                        enabled = !syncing,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        if (syncing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(stringResource(action))
                    }
                }
                if (message != null) {
                    Text(
                        text = stringResource(message),
                        modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = SettingsGroupShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingsClickableItem(
    icon: ImageVector,
    title: String,
    summary: String,
    summaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit
) {
    SettingsRow(
        icon = icon,
        title = title,
        summary = summary,
        modifier = Modifier.railAction(onClick = onClick),
        summaryColor = summaryColor,
    ) {
        SettingsChevron()
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    summaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SettingsIcon(icon)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (summary.isNotBlank() && summary != title) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = summaryColor,
                )
            }
        }
        trailing()
    }
}

@Composable
private fun SettingsChevron() {
    Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
    )
}

@Composable
internal fun SettingsAccountCard(
    authState: AuthState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val user = (authState as? AuthState.LoggedIn)?.user
    val interactionSource = remember { MutableInteractionSource() }
    val shape = railPressShape(interactionSource, 28.dp)
    Card(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .railPress(interactionSource, shape, pressedScale = 0.98f),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            UserAvatar(user = user, size = 52.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (user != null) {
                    FlowRow(
                        itemVerticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        if (user.isPro()) {
                            Surface(
                                shape = RailSmoothShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = stringResource(
                                        if (user.proExpiresAt == null) {
                                            R.string.account_tier_pro_lifetime
                                        } else {
                                            R.string.account_tier_pro
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = user.email.ifBlank { stringResource(R.string.account_uid_format, user.uid) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.account_not_logged_in),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = stringResource(R.string.account_not_logged_in_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
                    )
                }
            }
            SettingsChevron()
        }
    }
}
