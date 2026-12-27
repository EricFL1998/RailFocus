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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.PassengerSyncState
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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.maplibre.android.geometry.LatLng
import kotlin.math.roundToInt

// 首帧按标准面板预留空间，排版后采用包含系统栏的实测值。
data class FocusMapInsets(val topDp: Int = 112, val bottomDp: Int = 200)

/**
 * 专注旅程页面（Material 3 Expressive 重构版）
 *
 * - 地图与动态列车占据屏幕上半区，保持视觉静谧与空间推进感；
 * - 顶部：语境状态胶囊（场景/停靠/暂停/临近提示），支持一键展开站序条；
 * - 右上角收纳白噪音与纯净模式，底部旅程卡片容纳计时器、进度和旅程主控；
 * - 托管于 HomeScreen 时通过 [showMap] = false 复用外层单一 MapLibreView，消除双 GL 上下文开销。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun FocusSessionScreen(
    onBackHome: () -> Unit,
    destinationJson: String,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    showMap: Boolean = true,
    onNavigateToAuth: () -> Unit = {},
    viewModel: FocusSessionViewModel = hiltViewModel(),
    carriageMode: CarriageMode? = null,
    onMapInsetsChanged: (FocusMapInsets) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val passengerSyncState by viewModel.passengerSyncState.collectAsStateWithLifecycle()
    val hasJournalEntries by viewModel.hasJournalEntries.collectAsStateWithLifecycle()
    val keepScreenOnEnabled by viewModel.keepScreenOnEnabled.collectAsStateWithLifecycle()
    val ambientEnabled by viewModel.ambientSoundEnabled.collectAsStateWithLifecycle()
    val focusDensity by viewModel.focusDensity.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current

    val canStopEarly = !uiState.isCompleted && !uiState.isStopped && !uiState.canAlightAtStation
    var showStopConfirm by rememberSaveable(canStopEarly) { mutableStateOf(false) }
    var pureModeOverride by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var carriageExpanded by rememberSaveable { mutableStateOf(false) }
    var chromeAlpha by remember { mutableFloatStateOf(1f) }

    val reduceMotion = LocalReduceMotion.current
    // 车票进闸后专注页错峰入场编排：顶栏自上而下弹落，旅程卡片自下而上弹性升起
    val topEnter = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val hudEnter = remember { Animatable(if (reduceMotion) 1f else 0f) }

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
        }
        // 入场动画结束后在后台预热手账本皮革与纸纹贴图，到站卡片与首次翻开手账本均零主线程解码
        launch(kotlinx.coroutines.Dispatchers.IO) {
            delay(600L)
            com.hsr.railfocus.ui.journal.preloadJournalTextures(context)
        }
    }

    val isPureMode = pureModeOverride ?: (focusDensity == "pure")
    val isFullDensity = focusDensity == "full"
    val isCarriageSyncDisabled = passengerSyncState is PassengerSyncState.Disabled
    val mode = carriageMode ?: rememberCarriageMode(uiState)

    // 站序条和副信息展开/收起稳定后再调整取景，避免逐帧移动地图。
    val density = LocalDensity.current
    val statusBarPx = WindowInsets.statusBars.getTop(density)
    var measuredTopDp by remember { mutableIntStateOf(0) }
    var measuredBottomDp by remember { mutableIntStateOf(0) }
    var mapInsets by remember { mutableStateOf(FocusMapInsets()) }
    val reportInsets by rememberUpdatedState(onMapInsetsChanged)
    LaunchedEffect(isPureMode, showMap, statusBarPx, density) {
        snapshotFlow {
            val top = if (isPureMode) with(density) { statusBarPx.toDp().value.roundToInt() } else measuredTopDp
            // 终点站名显示在图钉上方，除地图内置的 24dp 留白外再留出站名高度。
            FocusMapInsets(topDp = top + 36, bottomDp = measuredBottomDp)
        }.collectLatest { insets ->
            if (insets.bottomDp <= 0) return@collectLatest
            delay(Motion.Fast.toLong())
            if (showMap) mapInsets = insets else reportInsets(insets)
        }
    }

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
            if (mode.landscape) {
                mode.onRotate()
            } else if (uiState.isCompleted || uiState.isStopped) {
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
    val seating = remember(uiState.journeyId, uiState.coach, uiState.seatNumber) {
        CarriageSeating(uiState.coach, uiState.seatNumber)
    }
    val weather = hiltViewModel<MapWeatherViewModel>()
    val coordinates by weather.coordinates.collectAsStateWithLifecycle()
    val isNight = rememberNightAt(coordinates)
    val platform = uiState.carriagePlatform()
    val platformSignVisible = platform?.signVisible == true &&
        (mode.landscape || (carriageExpanded && !isCarriageSyncDisabled))
    val carriage: @Composable () -> Unit = {
        if (!isCarriageSyncDisabled) {
            LaunchedEffect(viewModel, lifecycleOwner) {
                lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watchCarriage() }
            }
        }
        val condition by weather.condition.collectAsStateWithLifecycle()
        val scenery by viewModel.windowScenery.collectAsStateWithLifecycle()
        val zodiac = rememberSpringFestival()
        FocusCarriageDiorama(
            syncState = passengerSyncState,
            coach = uiState.coach,
            seating = seating,
            seatNumber = uiState.seatNumber,
            leftward = uiState.isCarriageLeftward,
            platform = platform,
            windowPosition = scenery,
            zodiac = zodiac,
            firework = rememberFirework(uiState, zodiac != null),
            speedKmh = uiState.currentSpeed,
            isDwelling = uiState.isDwelling,
            isRunning = uiState.isRunning,
            weather = condition,
            isNight = isNight,
            onNavigateToAuth = onNavigateToAuth,
            onRetry = viewModel::refreshCompanionRoom,
            landscape = mode.landscape,
            onRotate = mode.onRotate,
            mapPanel = { tunnel -> CabinRouteMap(uiState, tunnel) },
            journeyPanel = {
                FocusHud(
                    state = uiState,
                    showFullMetrics = isFullDensity,
                    compact = true,
                    platformSignVisible = platformSignVisible,
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 横放时直接进入车厢，不改变竖屏的面板展开状态和纯净模式。
        if (mode.landscape) {
            LandscapeCarriage(mode, isNight, carriage)
            return@Box
        }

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
                cameraInsetTopDp = mapInsets.topDp,
                cameraInsetRightDp = 32,
                cameraInsetBottomDp = mapInsets.bottomDp,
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
                .onSizeChanged { size ->
                    measuredTopDp = with(density) { size.height.toDp().value.roundToInt() }
                }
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
                val companionAvatarSeeds = when (val s = passengerSyncState) {
                    is PassengerSyncState.Active ->
                        s.snapshot.peers.sortedByDescending { it.isSelf }.take(3).map { it.avatarSeed }
                    is PassengerSyncState.Offline ->
                        s.lastSnapshot?.peers?.sortedByDescending { it.isSelf }?.take(3)?.map { it.avatarSeed }.orEmpty()
                    else -> emptyList()
                }
                val canToggleTopPanel = !isCarriageSyncDisabled || routeStations.size >= 2

                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = chromeAlpha },
                    contentAlignment = Alignment.Center,
                ) {
                    // 窄屏或大字模式让站名借用左侧空间，右侧仍给菜单留出完整触控区。
                    val centerPill = companionAvatarSeeds.isEmpty() && maxWidth >= 320.dp && density.fontScale <= 1.15f
                    FocusTopStatusPill(
                        state = uiState,
                        platformSignVisible = platformSignVisible,
                        showRouteToggle = canToggleTopPanel,
                        isRouteExpanded = carriageExpanded,
                        onToggleRouteExpanded = {
                            val next = !carriageExpanded
                            carriageExpanded = next
                            if (next && !isCarriageSyncDisabled) {
                                viewModel.refreshCompanionRoom()
                            }
                        },
                        companionAvatarSeeds = companionAvatarSeeds,
                        modifier = Modifier.padding(start = if (centerPill) 54.dp else 0.dp, end = 54.dp),
                    )
                    FocusOptionsMenu(
                        ambientEnabled = ambientEnabled,
                        onToggleAmbient = viewModel::toggleAmbientSound,
                        onEnterPureMode = { pureModeOverride = true },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }

                // 关闭同车同步时，顶部胶囊降级展开站序条；开启时直接展开纯净高铁车厢视图
                if (isCarriageSyncDisabled) {
                    AnimatedVisibility(
                        visible = carriageExpanded && routeStations.size >= 2,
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
                        visible = carriageExpanded,
                        enter = fadeIn(tween(Motion.Base)) + expandVertically(tween(Motion.Base)),
                        exit = fadeOut(tween(Motion.Fast)) + shrinkVertically(tween(Motion.Fast)),
                    ) {
                        carriage()
                    }
                }
            }
        }

        val panelModifier = Modifier
            .align(Alignment.BottomCenter)
            .onSizeChanged { size ->
                measuredBottomDp = with(density) { size.height.toDp().value.roundToInt() }
            }
            .navigationBarsPadding()

        // 4. 底部纯净模式胶囊
        AnimatedVisibility(
            visible = isPureMode && !uiState.isCompleted && !uiState.isStopped,
            enter = fadeIn(tween(Motion.Base)) + slideInVertically(tween(Motion.Base)) { it / 2 },
            exit = fadeOut(tween(Motion.Fast)) + slideOutVertically(tween(Motion.Fast)) { it / 2 },
            modifier = panelModifier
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
                countingUp = uiState.isJustGo,
                remainingSeconds = if (uiState.isJustGo) uiState.elapsedSeconds else uiState.remainingSeconds,
                progress = if (uiState.isJustGo) uiState.legProgress else uiState.overallProgress,
                isPaused = uiState.isPaused,
                onExitPureMode = { pureModeOverride = false },
            )
        }

        // 5. 标准 / 全量模式只保留一张旅程面板
        AnimatedVisibility(
            visible = !isPureMode && !uiState.isCompleted && !uiState.isStopped,
            enter = fadeIn(tween(Motion.Base)) + slideInVertically(tween(Motion.Base)) { it / 3 },
            exit = fadeOut(tween(Motion.Fast)) + slideOutVertically(tween(Motion.Fast)) { it / 3 },
            modifier = panelModifier
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        ) {
            FocusHud(
                state = uiState,
                platformSignVisible = platformSignVisible,
                showFullMetrics = isFullDensity,
                modifier = Modifier.graphicsLayer {
                    val t = hudEnter.value
                    translationY = (1f - t) * 60.dp.toPx()
                    val s = 0.94f + 0.06f * t
                    scaleX = s
                    scaleY = s
                    alpha = t.coerceIn(0f, 1f)
                },
            ) {
                FocusJourneyControls(
                    isPaused = uiState.isPaused,
                    canAlightNow = uiState.canAlightAtStation,
                    onPauseToggle = { if (uiState.isPaused) viewModel.resume() else viewModel.pause() },
                    onRequestStop = { showStopConfirm = true },
                    onAlight = viewModel::completeJustGo,
                )
            }
        }

        // 完成覆盖层
        if (uiState.isCompleted) {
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
    if (showStopConfirm && canStopEarly) {
        FocusStopDialog(
            isJustGo = uiState.isJustGo,
            onDismiss = { showStopConfirm = false },
            onConfirm = {
                showStopConfirm = false
                viewModel.stop()
            },
        )
    }
}

@Composable
internal fun FocusStopDialog(
    isJustGo: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (isJustGo) R.string.just_go_midway_stop_title else R.string.focus_stop_confirm_title
                ),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Text(
                text = stringResource(
                    if (isJustGo) R.string.just_go_midway_stop_text else R.string.focus_stop_confirm_text
                ),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
            )
        },
        confirmButton = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(if (isJustGo) R.string.just_go_keep_riding_btn else R.string.focus_stop_keep),
                        textAlign = TextAlign.Center,
                    )
                }
                TextButton(
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(
                        stringResource(if (isJustGo) R.string.just_go_midway_stop_confirm else R.string.focus_stop_confirm),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
    )
}
