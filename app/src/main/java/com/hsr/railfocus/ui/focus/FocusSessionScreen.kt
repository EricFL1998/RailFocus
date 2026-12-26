package com.hsr.railfocus.ui.focus

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.hsr.railfocus.R
import com.hsr.railfocus.service.FocusTimerService
import com.hsr.railfocus.ui.components.CompletionOverlay
import com.hsr.railfocus.ui.components.MapLibreView
import com.hsr.railfocus.ui.components.RouteProgressionStrip
import com.hsr.railfocus.ui.components.weather.MapWeatherLayer
import com.hsr.railfocus.ui.components.weather.MapWeatherViewModel
import com.hsr.railfocus.ui.components.weather.rememberNightAt
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.android.geometry.LatLng
import kotlin.math.roundToInt

/**
 * 专注旅程页面（Material 3 Expressive 重构版）
 *
 * - 地图与动态列车占据屏幕上半区，保持视觉静谧与空间推进感；
 * - 顶部：语境状态胶囊（场景/停靠/暂停/临近提示），支持一键展开站序条；
 * - 底部：Material 3 Expressive 高圆角色调卡片（倒计时 + 动态波浪进度条 + 起终点时刻）
 *   + 拇指热区悬浮工具栏（白噪音、形态变形暂停/继续、纯净模式、结束旅程）；
 * - 托管于 HomeScreen 时通过 [showMap] = false 复用外层单一 MapLibreView，消除双 GL 上下文开销。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FocusSessionScreen(
    onBackHome: () -> Unit,
    destinationJson: String,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    showMap: Boolean = true,
    onNavigateToAuth: () -> Unit = {},
    viewModel: FocusSessionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val passengerSyncState by viewModel.passengerSyncState.collectAsStateWithLifecycle()
    val hasJournalEntries by viewModel.hasJournalEntries.collectAsStateWithLifecycle()
    val keepScreenOnEnabled by viewModel.keepScreenOnEnabled.collectAsStateWithLifecycle()
    val ambientEnabled by viewModel.ambientSoundEnabled.collectAsStateWithLifecycle()
    val focusDensity by viewModel.focusDensity.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current

    var showStopConfirm by remember { mutableStateOf(false) }
    var pureModeOverride by remember { mutableStateOf<Boolean?>(null) }
    var carriageExpanded by remember { mutableStateOf(false) }
    var chromeAlpha by remember { mutableFloatStateOf(1f) }

    val reduceMotion = LocalReduceMotion.current
    // 车票进闸后专注页错峰入场编排：顶栏自上而下弹落，主卡片与工具栏依次自下而上弹性升起
    val topEnter = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val hudEnter = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val toolbarEnter = remember { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            launch {
                delay(20L)
                topEnter.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 420f))
            }
            launch {
                delay(75L)
                hudEnter.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 380f))
            }
            launch {
                delay(135L)
                toolbarEnter.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 400f))
            }
        }
    }

    val isPureMode = pureModeOverride ?: (focusDensity == "pure")
    val isFullDensity = focusDensity == "full"
    val isCarriageSyncDisabled = passengerSyncState is com.hsr.railfocus.domain.model.PassengerSyncState.Disabled
    val isTopPanelExpanded = carriageExpanded

    // 屏幕常亮（同时尊重全局设置与专注场景配置）
    val shouldKeepScreenOn = (keepScreenOnEnabled && (uiState.focusType?.keepScreenOn ?: true)) && uiState.isRunning
    DisposableEffect(shouldKeepScreenOn) {
        view.keepScreenOn = shouldKeepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    // 从检查点恢复时没有检票动画，和独立导航入口一样需要重新托管计时及应用限制。
    LaunchedEffect(showMap, destinationJson, uiState.isRestored, uiState.focusType?.id) {
        if ((showMap || uiState.isRestored) && destinationJson.isNotBlank() && uiState.isRunning) {
            runCatching {
                context.startForegroundService(
                    FocusTimerService.createStartIntent(context, destinationJson, uiState.focusType?.id),
                )
            }
        }
    }

    // 锁屏或后台完成旅程后保留到站通知，待用户解锁回到完成卡片时再清除。
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(uiState.isCompleted, lifecycleOwner) {
        if (uiState.isCompleted) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (FocusTimerService.isUserViewingApp(context)) {
                    viewModel.dismissCompletionNotification()
                }
            }
        }
    }

    // 预测性返回：Just Go 停靠车站时直接下车完成且无提示；其余专注中拦截并弹出确认框
    PredictiveBackHandler { progressFlow ->
        try {
            progressFlow.collect { _ -> }
            if (uiState.isCompleted || uiState.isStopped) {
                onBackHome()
            } else if (uiState.canAlightAtStation) {
                viewModel.completeJustGo()
            } else {
                showStopConfirm = true
            }
        } catch (_: Exception) {
            // 手势取消
        }
    }

    val routeStations = uiState.path?.path ?: emptyList()

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. 独立路由模式才挂载地图；HomeScreen 托管时直接复用外层单一 MapLibreView
        if (showMap) {
            val startLatLng = remember(uiState.startStation.id) {
                LatLng(uiState.startStation.lat, uiState.startStation.lng)
            }
            val cameraTargetBounds = remember(startLatLng, routeStations) {
                buildList(routeStations.size + 1) {
                    add(startLatLng)
                    routeStations.forEach { add(LatLng(it.lat, it.lng)) }
                }
            }

            MapLibreView(
                modifier = Modifier.fillMaxSize(),
                initialPosition = startLatLng,
                initialZoom = 4.0,
                stations = emptyList(),
                showStationMarkers = false,
                cameraTargetBounds = cameraTargetBounds,
                routeStations = routeStations,
                routeSegments = uiState.routeSegments,
                trainProgress = uiState.overallProgress,
                showTrainMarker = (routeStations.size >= 2),
                enableGestures = false,
                cameraInsetLeftDp = 32,
                cameraInsetTopDp = 112,
                cameraInsetRightDp = 32,
                cameraInsetBottomDp = if (isPureMode) 170 else 290,
                showLocationMarker = false,
                basemapLabelOpacity = 0.45f,
            )
            MapWeatherLayer(
                visible = !uiState.isCompleted && !uiState.isStopped,
                boundedToMap = true,
            )
        }

        // 2. 全屏双击纯净切换 + 30s 静默柔和监听（不阻挡子控件点击）
        if (!uiState.isCompleted && !uiState.isStopped) {
            FocusInteractionObserver(
                isPureMode = isPureMode,
                onDoubleTap = { pureModeOverride = !isPureMode },
                onChromeAlphaChanged = { chromeAlpha = it },
            )
        }

        // 3. 顶部语境状态胶囊 + 可折叠站序示意条
        AnimatedVisibility(
            visible = !isPureMode && !uiState.isCompleted && !uiState.isStopped,
            enter = fadeIn(tween(Motion.Base)) + slideInVertically(tween(Motion.Base)) { -it / 2 },
            exit = fadeOut(tween(Motion.Fast)) + slideOutVertically(tween(Motion.Fast)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                .graphicsLayer {
                    val t = topEnter.value
                    translationY = (1f - t) * -36.dp.toPx()
                    val s = 0.92f + 0.08f * t
                    scaleX = s
                    scaleY = s
                    alpha = t.coerceIn(0f, 1f)
                },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val seating = remember(uiState.journeyId, uiState.coach, uiState.seatNumber) {
                    CarriageSeating(uiState.coach, uiState.seatNumber)
                }
                val companionAvatarSeeds = when (val s = passengerSyncState) {
                    is com.hsr.railfocus.domain.model.PassengerSyncState.Active ->
                        s.snapshot.peers.sortedByDescending { it.isSelf }.take(3).map { it.avatarSeed }
                    is com.hsr.railfocus.domain.model.PassengerSyncState.Offline ->
                        s.lastSnapshot?.peers?.sortedByDescending { it.isSelf }?.take(3)?.map { it.avatarSeed }.orEmpty()
                    else -> emptyList()
                }
                val canToggleTopPanel = !isCarriageSyncDisabled || routeStations.size >= 2

                FocusTopStatusPill(
                    state = uiState,
                    showRouteToggle = canToggleTopPanel,
                    isRouteExpanded = isTopPanelExpanded,
                    onToggleRouteExpanded = {
                        val next = !carriageExpanded
                        carriageExpanded = next
                        if (next && !isCarriageSyncDisabled) {
                            viewModel.refreshCompanionRoom()
                        }
                    },
                    companionAvatarSeeds = companionAvatarSeeds,
                    modifier = Modifier.graphicsLayer { alpha = chromeAlpha },
                )

                // 关闭同车同步时，顶部胶囊降级展开站序条；开启时直接展开纯净高铁车厢视图
                if (isCarriageSyncDisabled) {
                    AnimatedVisibility(
                        visible = isTopPanelExpanded && routeStations.size >= 2,
                        enter = fadeIn(tween(Motion.Base)) + expandVertically(tween(Motion.Base)),
                        exit = fadeOut(tween(Motion.Fast)) + shrinkVertically(tween(Motion.Fast)),
                    ) {
                        RouteProgressionStrip(
                            stations = routeStations,
                            currentStation = uiState.currentStation,
                            nextStation = uiState.nextStation,
                            progressPercent = (uiState.overallProgress.coerceIn(0f, 1f) * 100f).roundToInt(),
                            isDwelling = uiState.isDwelling,
                            isJustGo = uiState.isJustGo,
                            reachedCount = uiState.reachedStations.size,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    AnimatedVisibility(
                        visible = isTopPanelExpanded,
                        enter = fadeIn(tween(Motion.Base)) + expandVertically(tween(Motion.Base)),
                        exit = fadeOut(tween(Motion.Fast)) + shrinkVertically(tween(Motion.Fast)),
                    ) {
                        val lifecycle = LocalLifecycleOwner.current.lifecycle
                        LaunchedEffect(viewModel, lifecycle) {
                            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watchCarriage() }
                        }
                        val weather = hiltViewModel<MapWeatherViewModel>()
                        val condition by weather.condition.collectAsStateWithLifecycle()
                        val coordinates by weather.coordinates.collectAsStateWithLifecycle()
                        FocusCarriageDiorama(
                            syncState = passengerSyncState,
                            coach = uiState.coach,
                            seating = seating,
                            seatNumber = uiState.seatNumber,
                            leftward = uiState.isCarriageLeftward,
                            isDwelling = uiState.isDwelling,
                            isRunning = uiState.isRunning,
                            weather = condition,
                            isNight = rememberNightAt(coordinates),
                            onNavigateToAuth = onNavigateToAuth,
                            onRetry = viewModel::refreshCompanionRoom,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // 4. 底部纯净模式胶囊
        AnimatedVisibility(
            visible = isPureMode && !uiState.isCompleted && !uiState.isStopped,
            enter = fadeIn(tween(Motion.Base)) + slideInVertically(tween(Motion.Base)) { it / 2 },
            exit = fadeOut(tween(Motion.Fast)) + slideOutVertically(tween(Motion.Fast)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .graphicsLayer {
                    val t = hudEnter.value
                    translationY = (1f - t) * 48.dp.toPx()
                    val s = 0.94f + 0.06f * t
                    scaleX = s
                    scaleY = s
                    alpha = t.coerceIn(0f, 1f)
                },
        ) {
            PureFocusHud(
                remainingSeconds = if (uiState.isJustGo) uiState.elapsedSeconds else uiState.remainingSeconds,
                progress = if (uiState.isJustGo) uiState.legProgress else uiState.overallProgress,
                isPaused = uiState.isPaused,
                onExitPureMode = { pureModeOverride = false },
            )
        }

        // 5. 底部标准 / 全量 Material 3 Expressive 主卡片 + 拇指区悬浮工具栏
        AnimatedVisibility(
            visible = !isPureMode && !uiState.isCompleted && !uiState.isStopped,
            enter = fadeIn(tween(Motion.Base)) + slideInVertically(tween(Motion.Base)) { it / 3 },
            exit = fadeOut(tween(Motion.Fast)) + slideOutVertically(tween(Motion.Fast)) { it / 3 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FocusHud(
                    state = uiState,
                    showFullMetrics = isFullDensity,
                    modifier = Modifier.graphicsLayer {
                        val t = hudEnter.value
                        translationY = (1f - t) * 60.dp.toPx()
                        val s = 0.94f + 0.06f * t
                        scaleX = s
                        scaleY = s
                        alpha = t.coerceIn(0f, 1f)
                    },
                )

                FocusExpressiveToolbar(
                    isPaused = uiState.isPaused,
                    ambientEnabled = ambientEnabled,
                    canAlightNow = uiState.canAlightAtStation,
                    onPauseToggle = { if (uiState.isPaused) viewModel.resume() else viewModel.pause() },
                    onToggleAmbient = viewModel::toggleAmbientSound,
                    onEnterPureMode = { pureModeOverride = true },
                    onStop = {
                        if (uiState.canAlightAtStation) {
                            viewModel.completeJustGo()
                        } else {
                            showStopConfirm = true
                        }
                    },
                    modifier = Modifier.graphicsLayer {
                        val t = toolbarEnter.value
                        translationY = (1f - t) * 44.dp.toPx()
                        val s = 0.94f + 0.06f * t
                        scaleX = s
                        scaleY = s
                        alpha = chromeAlpha * t.coerceIn(0f, 1f)
                    },
                )
            }
        }

        // 完成覆盖层（Just Go 先展示车票 ??? -> 实际终点与时间 揭晓动画，再进入总结卡）
        if (uiState.isCompleted) {
            val completedPath = uiState.path
            if (uiState.showJustGoTicketReveal && completedPath != null) {
                JustGoTicketRevealOverlay(
                    startStation = uiState.startStation,
                    endStation = uiState.endStation,
                    path = completedPath,
                    sessionStartTimeMillis = uiState.sessionStartTimeMillis,
                    completedAtMillis = uiState.completedAtMillis,
                    actualDurationMin = (uiState.elapsedSeconds / 60).coerceAtLeast(1),
                    delayMinutes = uiState.delayMinutes,
                    focusType = uiState.focusType,
                    seatNumber = uiState.seatNumber,
                    carriageNumber = uiState.carriageNumber,
                    onContinue = viewModel::dismissJustGoTicketReveal,
                )
            } else {
                CompletionOverlay(
                    startStation = uiState.startStation.name,
                    endStation = uiState.endStation.name,
                    city = uiState.endStation.city,
                    duration = if (uiState.isJustGo) {
                        (uiState.elapsedSeconds / 60).coerceAtLeast(1)
                    } else {
                        uiState.totalSeconds / 60
                    },
                    focusType = uiState.focusType,
                    stationFact = uiState.stationFact,
                    companions = uiState.companions,
                    journeyStartMs = uiState.sessionStartTimeMillis,
                    delayMinutes = uiState.delayMinutes,
                    journal = uiState.journal,
                    hasJournalEntries = hasJournalEntries,
                    memoryRecall = uiState.memoryRecall,
                    seatNumber = uiState.seatNumber,
                    carriageNumber = uiState.carriageNumber,
                    isSavingJournal = uiState.isSavingJournal,
                    onSaveJournal = viewModel::saveJournal,
                    onBackHome = onBackHome,
                )
            }
        }


        // 取消后的"未完成"车票
        if (uiState.isStopped && !uiState.isCompleted) {
            val unknownMark = stringResource(R.string.just_go_unknown_mark)
            CompletionOverlay(
                startStation = uiState.startStation.name,
                endStation = if (uiState.isJustGo) unknownMark else uiState.endStation.name,
                city = if (uiState.isJustGo) stringResource(R.string.just_go_unknown_city) else uiState.endStation.city,
                duration = if (uiState.isJustGo) {
                    (uiState.elapsedSeconds / 60).coerceAtLeast(1)
                } else {
                    ((uiState.totalSeconds - uiState.remainingSeconds) / 60).coerceAtLeast(1)
                },
                focusType = uiState.focusType,
                stationFact = null,
                completed = false,
                delayMinutes = uiState.delayMinutes,
                onBackHome = onBackHome,
            )
        }

        // 错误提示
        uiState.error?.let { error ->
            AlertDialog(
                onDismissRequest = viewModel::dismissError,
                confirmButton = {
                    TextButton(onClick = viewModel::dismissError) {
                        Text(stringResource(R.string.focus_ok))
                    }
                },
                title = { Text(stringResource(R.string.focus_error_title)) },
                text = { Text(error) },
            )
        }

        // 取消旅程确认弹窗（Just Go 在中途下车提示作废；停靠车站时不会进入此弹窗）
        if (showStopConfirm) {
            val isJustGo = uiState.isJustGo
            AlertDialog(
                onDismissRequest = { showStopConfirm = false },
                title = {
                    Text(
                        stringResource(
                            if (isJustGo) R.string.just_go_midway_stop_title else R.string.focus_stop_confirm_title
                        )
                    )
                },
                text = {
                    Text(
                        stringResource(
                            if (isJustGo) R.string.just_go_midway_stop_text else R.string.focus_stop_confirm_text
                        )
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showStopConfirm = false
                            viewModel.stop()
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(
                            stringResource(
                                if (isJustGo) R.string.just_go_midway_stop_confirm else R.string.focus_stop_confirm
                            )
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showStopConfirm = false }) {
                        Text(
                            stringResource(
                                if (isJustGo) R.string.just_go_keep_riding_btn else R.string.focus_stop_keep
                            )
                        )
                    }
                },
            )
        }
    }
}
