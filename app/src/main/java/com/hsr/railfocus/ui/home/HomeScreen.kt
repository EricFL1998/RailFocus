package com.hsr.railfocus.ui.home

import android.Manifest
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import com.hsr.railfocus.R
import com.hsr.railfocus.data.preferences.MapChoice
import com.hsr.railfocus.data.remote.nearby.NearbyRole
import com.hsr.railfocus.ui.social.NearbyJourneyViewModel
import com.hsr.railfocus.ui.social.NearbyEntry
import com.hsr.railfocus.ui.social.NearbyDialogs
import com.hsr.railfocus.ui.social.GroupBoardingPanel
import com.hsr.railfocus.ui.social.boardingActions
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.service.FocusTimerService
import com.hsr.railfocus.ui.annual.AnnualSummaryEntry
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.MapViewport
import com.hsr.railfocus.ui.components.ROUTE_TRANSITION_MS
import com.hsr.railfocus.ui.components.RailMap
import com.hsr.railfocus.ui.components.UpdateAvailableDialog
import com.hsr.railfocus.ui.components.map.LocalMapChoice
import com.hsr.railfocus.ui.components.map.MapConsentDialog
import com.hsr.railfocus.ui.components.weather.MapWeatherLayer
import com.hsr.railfocus.ui.focus.CarriageMode
import com.hsr.railfocus.ui.focus.FocusMapInsets
import com.hsr.railfocus.ui.focus.FocusSessionScreen
import com.hsr.railfocus.ui.focus.FocusSessionViewModel
import com.hsr.railfocus.ui.focus.FocusTypeSelectionPopup
import com.hsr.railfocus.ui.focus.TicketCheckInScreen
import com.hsr.railfocus.ui.focus.rememberCarriageMode
import com.hsr.railfocus.ui.focus.journeyHeroBounds
import com.hsr.railfocus.ui.focus.heroContentOpacity
import com.hsr.railfocus.ui.history.HistoryViewModel
import com.hsr.railfocus.ui.home.components.DataBottomSheet
import com.hsr.railfocus.ui.home.components.HomePanel
import com.hsr.railfocus.ui.home.components.HomePanelSlot
import com.hsr.railfocus.ui.home.components.LocationHeader
import com.hsr.railfocus.ui.home.components.MyJourneysBottomSheet
import com.hsr.railfocus.ui.home.components.WithShelfSurfaces
import com.hsr.railfocus.ui.journeys.AllJourneysOverlay
import com.hsr.railfocus.ui.journeys.AllJourneysViewModel
import com.hsr.railfocus.ui.journeys.JourneyOverviewCenter
import com.hsr.railfocus.ui.journeys.JourneyOverviewZoom
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.RailColors
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railPress
import com.hsr.railfocus.ui.timeselection.TimeSelectionViewModel
import com.hsr.railfocus.ui.timeselection.components.JourneySelectionContent
import com.hsr.railfocus.util.GeoPoint
import com.hsr.railfocus.util.TicketFeedbackHelper
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/**
 * 首页
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HomeScreen(
    onAnnualSummaryClick: () -> Unit = {},
    onNavigateToAuth: () -> Unit,
    offerWelcome: Boolean = false,
    onShowWelcome: () -> Unit = {},
    initialSavedLocation: com.hsr.railfocus.data.preferences.SavedLocation? = null,
    isSplashReady: Boolean = true,
    onMapRendered: () -> Unit = {},
    onWeatherSettled: () -> Unit = {},
    sharedTransitionScope: SharedTransitionScope,
    viewModel: HomeViewModel = hiltViewModel(),
    focusSessionViewModel: FocusSessionViewModel = hiltViewModel(),
    nearbyViewModel: NearbyJourneyViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusUiState by focusSessionViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val nearby by nearbyViewModel.state.collectAsStateWithLifecycle()
    var showNearbyFriends by remember { mutableStateOf(false) }
    var hostSeatStage by remember { mutableStateOf(true) }
    var guestBoarding by remember { mutableStateOf(false) }
    val nearbyPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        if (permissions.values.all { it }) nearbyViewModel.setEnabled(true)
    }
    val requestNearbyPermission = {
        val required = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        if (required.all { ContextCompat.checkSelfPermission(context, it) == android.content.pm.PackageManager.PERMISSION_GRANTED }) {
            nearbyViewModel.setEnabled(true)
        } else nearbyPermissionLauncher.launch(required)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.syncCloudFactsOnStart() }

    LaunchedEffect(uiState.isWeatherSettled) {
        if (uiState.isWeatherSettled) {
            onWeatherSettled()
        }
    }

    var phase by rememberSaveable { mutableStateOf(HomePhase.None) }
    val startedIdle by focusSessionViewModel.startedIdle.collectAsStateWithLifecycle()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val homeResumed = lifecycleState == Lifecycle.State.RESUMED
    // 等恢复检查和开屏结束。通知唤起的旅程、到站车票及其他页面优先。
    val openWelcome = offerWelcome && startedIdle && homeResumed && isSplashReady &&
        phase == HomePhase.None && !focusUiState.isRestored && !focusUiState.isCompleted
    LaunchedEffect(openWelcome) {
        if (openWelcome) onShowWelcome()
    }
    val askForMap = !offerWelcome && startedIdle && homeResumed && isSplashReady &&
        phase == HomePhase.None && !focusUiState.isRestored && !focusUiState.isCompleted &&
        LocalMapChoice.current == MapChoice.Ask
    if (askForMap) MapConsentDialog()
    // 抽屉收起时地图已在运动，等抽屉自身的退场结束再移除它。
    var closingData by remember { mutableStateOf(false) }
    var myOrigin by remember { mutableStateOf(Rect.Zero) }
    var dataOrigin by remember { mutableStateOf(Rect.Zero) }
    val overviewVisible = phase == HomePhase.Overview
    val overviewActive = overviewVisible || phase == HomePhase.ReturningFromOverview
    // 让出数据面板的入场帧，停稳后再预取全量线路。直接点总旅程仍会立即订阅。
    var dataSettled by remember(phase) { mutableStateOf(false) }
    val overviewState = if (overviewActive || (phase == HomePhase.Data && dataSettled)) {
        hiltViewModel<AllJourneysViewModel>().uiState.collectAsStateWithLifecycle().value
    } else null
    val reduceMotion = LocalReduceMotion.current
    val overviewReady = overviewVisible && overviewState?.isLoading == false
    val overviewOpacity = animateFloatAsState(
        targetValue = if (overviewReady) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(if (overviewReady) 560 else 300),
        label = "journey_routes",
    )
    var activeDestinationJson by rememberSaveable { mutableStateOf("") }
    var pendingDestination by remember { mutableStateOf<DestinationOption?>(null) }
    var pendingFocusType by remember { mutableStateOf<com.hsr.railfocus.ui.focus.FocusType?>(null) }
    var pendingSeatNumber by remember { mutableStateOf<String?>(null) }
    var pendingCarriageNumber by remember { mutableStateOf<String?>(null) }

    val nearRole = when {
        phase == HomePhase.None && !offerWelcome && !askForMap && isSplashReady && startedIdle -> NearbyRole.GUEST
        phase == HomePhase.Boarding && (hostSeatStage || nearby.inGroup) && nearby.room?.isHost != false -> NearbyRole.HOST
        else -> null
    }
    LaunchedEffect(homeResumed, nearRole, pendingDestination) {
        nearbyViewModel.configure(homeResumed, nearRole, if (nearRole == NearbyRole.HOST) pendingDestination else null)
    }
    DisposableEffect(Unit) { onDispose { nearbyViewModel.configure(false, null, null) } }
    LaunchedEffect(nearby.inGroup) { if (nearby.inGroup) showNearbyFriends = false }
    LaunchedEffect(nearby.room?.journeyCode, nearby.room?.revision, nearby.inGroup, startedIdle) {
        val joined = nearby.room?.takeIf { nearby.inGroup && nearbyViewModel.shouldEnterPlanning() }
        val route = joined?.route
        if (route != null && phase == HomePhase.None && startedIdle && !focusUiState.isRestored) {
            pendingDestination = DestinationOption(route.path.last(), route.totalDurationMin, route.totalDistanceKm,
                0.0, route.edges, route.path)
            hostSeatStage = joined?.isHost == true
            guestBoarding = joined?.isHost == false
            phase = HomePhase.Boarding
        }
        if (nearby.room == null && phase == HomePhase.Boarding && guestBoarding) {
            // A kicked/leaving guest must not fall through to solo using the host's route.
            pendingDestination = null
            guestBoarding = false
            phase = HomePhase.None
        }
    }
    LaunchedEffect(nearby.room?.startAtMs, nearby.localMode, homeResumed, phase) {
        val start = nearby.room?.startAtMs ?: return@LaunchedEffect
        if (!homeResumed || phase != HomePhase.Boarding) return@LaunchedEffect
        kotlinx.coroutines.delay((start - nearby.serverOffsetMs - System.currentTimeMillis()).coerceAtLeast(0L))
        val departure = nearbyViewModel.departure() ?: return@LaunchedEffect
        if (focusUiState.isRunning && phase == HomePhase.FocusSession) return@LaunchedEffect
        pendingDestination = departure.destination
        pendingFocusType = departure.mode
        pendingSeatNumber = departure.seat
        pendingCarriageNumber = departure.carriage
        activeDestinationJson = departure.destination.toJson()
        focusSessionViewModel.startJourney(departure.destination, departure.mode, departure.seat, departure.carriage,
            scheduledStartEpochMs = departure.localStartAtMs, reservedJourneyId = departure.journeyId)
        try { context.startForegroundService(FocusTimerService.createStartIntent(context, activeDestinationJson, departure.mode.id)) }
        catch (_: Exception) {}
        phase = HomePhase.FocusSession
    }

    val timeSelectionViewModel: TimeSelectionViewModel = hiltViewModel()
    val timeSelectionUiState by timeSelectionViewModel.uiState.collectAsStateWithLifecycle()
    val searchQuery by timeSelectionViewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by timeSelectionViewModel.searchResults.collectAsStateWithLifecycle()

    // 进入路线选择时把时长重置回最小值，保证每次进入都默认是最少时间。
    // 返回首页时的重置挪到退出转场结束之后（见下面回到首页稳定后的重置）：
    // 在离开的那一刻重置会把目的地列表整表换掉，退出动画的路线来源随之改变。
    var previousPlanningPhase by remember { mutableStateOf(phase) }
    LaunchedEffect(phase) {
        val previousPhase = previousPlanningPhase
        previousPlanningPhase = phase
        when {
            // 进入专注页不重置，保持选中项与正在进行的旅程一致；
            // 若当前已处于最小时长且有默认目的地，避免入场瞬间重复触发异步重算导致相机二次抖动
            phase == HomePhase.JourneySelection && previousPhase == HomePhase.None -> {
                val cur = timeSelectionUiState
                if (cur.selectedDuration != cur.minDuration || cur.selectedDestination == null) {
                    timeSelectionViewModel.resetToMinimum()
                }
            }
        }
    }

    // 冷启动首帧直接复用引导期快照中的上次位置，避免 MapView 先用默认南京坐标初始化再等待 HomeViewModel
    val homeTarget = if (!uiState.isLoading) {
        uiState.currentLocation
    } else {
        initialSavedLocation?.let { GeoPoint(it.latitude, it.longitude) } ?: uiState.currentLocation
    }
    val isLocationKnown = !uiState.isLoading || initialSavedLocation != null
    val effectiveUiState = if (!uiState.isLoading || initialSavedLocation == null) {
        uiState
    } else {
        uiState.copy(
            currentLocation = homeTarget,
            currentStationName = initialSavedLocation.city.ifBlank { uiState.currentStationName },
            currentStationDisplayName = initialSavedLocation.stationName.ifBlank { uiState.currentStationDisplayName },
        )
    }
    val isRoutePerspective = phase.showsRoute
    val routeOpacity = animateFloatAsState(
        // 只有路线相关阶段才驱动转场进度；打开"我的/数据"面板时进度保持 0，
        // 避免相机把上次遗留的路线数据当作"进入路线"来框选。
        targetValue = if (isRoutePerspective) 1f else 0f,
        // 进出选站时，路线和面板同步收尾，避免回到首页后线路还在淡出。
        animationSpec = if (reduceMotion) snap() else tween(ROUTE_TRANSITION_MS, easing = FastOutSlowInEasing),
        label = "phase_transition"
    )
    // 首页和相机只关心转场方向及端点，逐帧的透明度由地图图层单独消费。
    val viewport by remember {
        derivedStateOf {
            when {
                phase == HomePhase.Overview -> MapViewport.Overview
                phase == HomePhase.ReturningFromOverview -> MapViewport.LeavingOverview
                phase.showsRoute -> if (routeOpacity.value >= 1f) MapViewport.Route else MapViewport.EnteringRoute
                routeOpacity.value > 0f -> MapViewport.LeavingRoute
                else -> MapViewport.Home
            }
        }
    }

    var lastFocusPath by remember { mutableStateOf<List<Station>?>(null) }
    var lastFocusSegments by remember { mutableStateOf<List<List<GeoPoint>>>(emptyList()) }
    LaunchedEffect(phase, focusUiState.path, focusUiState.routeSegments) {
        if (phase == HomePhase.FocusSession) {
            focusUiState.path?.path?.let { lastFocusPath = it }
            if (focusUiState.routeSegments.isNotEmpty()) {
                lastFocusSegments = focusUiState.routeSegments
            }
        }
    }

    var lastRouteStations by remember { mutableStateOf<List<Station>?>(null) }
    var lastRouteSegments by remember { mutableStateOf<List<List<GeoPoint>>>(emptyList()) }
    LaunchedEffect(phase, timeSelectionUiState.selectedDestination, timeSelectionUiState.selectedRouteSegments) {
        if (phase == HomePhase.JourneySelection) {
            val dest = timeSelectionUiState.selectedDestination
            dest?.pathStations?.let { lastRouteStations = it }
            if (dest?.isJustGo == true) {
                lastRouteSegments = emptyList()
            } else if (timeSelectionUiState.selectedRouteSegments.isNotEmpty()) {
                lastRouteSegments = timeSelectionUiState.selectedRouteSegments
            }
        }
    }

    // 稳定回到首页（退出转场结束）后才丢弃快照并重置时长，使用 snapshotFlow 避免每帧重启协程
    LaunchedEffect(Unit) {
        snapshotFlow { phase == HomePhase.None && viewport == MapViewport.Home }
            .distinctUntilChanged()
            .filter { it }
            .collect {
                lastFocusPath = null
                lastFocusSegments = emptyList()
                lastRouteStations = null
                lastRouteSegments = emptyList()
                timeSelectionViewModel.resetToMinimum()
            }
    }

    // FocusSession 阶段交由 FocusSessionScreen 内部的 PredictiveBackHandler 弹出确认框，避免误滑直接终止旅程
    PredictiveBackHandler(enabled = phase != HomePhase.None && phase != HomePhase.FocusSession &&
        phase != HomePhase.Boarding && phase != HomePhase.CheckIn) { progressFlow ->
        try {
            progressFlow.collect { _ -> }
            phase = when (phase) {
                HomePhase.Boarding, HomePhase.CheckIn -> HomePhase.JourneySelection
                HomePhase.Overview, HomePhase.ReturningFromOverview -> HomePhase.ReturningFromOverview
                else -> HomePhase.None
            }
        } catch (_: Exception) {}
    }

    // 首次进入用实测高度一次框选，后续进入复用上次的测量值。
    var bottomPanelHeightWithMargin by remember { mutableIntStateOf(0) }
    var focusMapInsets by remember { mutableStateOf(FocusMapInsets()) }
    val touchingMap = remember { mutableStateOf(false) }
    val panelActions = remember { HomePanelActions() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val inFocus = phase == HomePhase.FocusSession
        val isPanelActive = phase == HomePhase.MyJourneys || phase == HomePhase.Data
        val homeLayer = if (isPanelActive || closingData) {
            Modifier.fillMaxSize().clearAndSetSemantics {}
        } else Modifier.fillMaxSize()
        val carriageMode = if (inFocus) rememberCarriageMode(focusUiState) else CarriageMode()
        // 两个抽屉在首页窗口内自行展开，下面的空白占位无需再交叉淡入淡出。
        val phaseTransition = updateTransition(if (isPanelActive) HomePhase.None else phase, label = "home_phase_content")
        // 全屏车厢用自己的窗景，跳过背后的地图取景和天气动画。
        if (!carriageMode.landscape) {
            val cameraState = computeCameraState(
                isExiting = viewport == MapViewport.LeavingRoute,
                homeTarget = homeTarget,
                selectedDestination = if (nearby.inGroup && phase == HomePhase.Boarding) pendingDestination else timeSelectionUiState.selectedDestination,
                selectedRouteSegments = if (nearby.inGroup && phase == HomePhase.Boarding && guestBoarding) emptyList() else timeSelectionUiState.selectedRouteSegments,
                phase = phase,
                justGoStartStation = pendingDestination?.takeIf { it.isJustGo }?.let {
                    it.pathStations.firstOrNull() ?: it.station
                },
                focusPath = if (phase == HomePhase.FocusSession) focusUiState.path?.path else lastFocusPath,
                focusSegments = if (phase == HomePhase.FocusSession) focusUiState.routeSegments else lastFocusSegments,
                exitRouteStations = lastRouteStations,
                exitRouteSegments = lastRouteSegments,
            )

            RailMap(
                // 只观察触点，拖动、缩放仍完全由地图处理。手指离开后再安排面板的预排版。
                modifier = homeLayer.pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        touchingMap.value = true
                        try {
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                            } while (event.changes.any { it.pressed })
                        } finally {
                            touchingMap.value = false
                        }
                    }
                },
                initialPosition = homeTarget,
                // 路线选择中手动搜索换了起点时，“我的位置”标记临时放到起点站；
                // 返回后传回 null，标记恢复到家基地（首次为真实定位，之后为最近到达的站点）。
                locationMarkerPosition = if (phase == HomePhase.JourneySelection || phase == HomePhase.Boarding) {
                    (if (guestBoarding && phase == HomePhase.Boarding) pendingDestination?.pathStations?.firstOrNull() else null)
                        ?.let { GeoPoint(it.lat, it.lng) } ?: timeSelectionUiState.startStation.let { GeoPoint(it.lat, it.lng) }
                } else null,
                initialZoom = 4.0,
                viewport = viewport,
                routeOpacity = if (overviewActive) overviewOpacity else routeOpacity,
                overlayRoutes = overviewState?.routes.orEmpty(),
                overviewCamera = if (overviewReady) {
                    (overviewState.cameraCenter ?: JourneyOverviewCenter) to JourneyOverviewZoom
                } else null,
                onOverviewReturned = {
                    if (phase == HomePhase.ReturningFromOverview) phase = HomePhase.None
                },
                stations = emptyList(),
                showStationMarkers = !overviewActive,
                cameraTargetBounds = if (phase == HomePhase.JourneySelection && bottomPanelHeightWithMargin == 0) {
                    emptyList()
                } else cameraState.targetBounds,
                routeStations = cameraState.routeStations,
                routeSegments = cameraState.routeSegments,
                trainProgress = focusUiState.overallProgress,
                showTrainMarker = (phase == HomePhase.FocusSession),
                enableGestures = phase == HomePhase.None || phase == HomePhase.JourneySelection || overviewReady,
                cameraInsetLeftDp = 32,
                cameraInsetTopDp = if (phase == HomePhase.FocusSession) focusMapInsets.topDp else 100,
                cameraInsetRightDp = 32,
                cameraInsetBottomDp = when (phase) {
                    HomePhase.None, HomePhase.MyJourneys, HomePhase.Data,
                    HomePhase.Overview, HomePhase.ReturningFromOverview -> 168
                    HomePhase.FocusSession -> focusMapInsets.bottomDp
                    HomePhase.JourneySelection, HomePhase.Boarding, HomePhase.CheckIn -> bottomPanelHeightWithMargin
                },
                showLocationMarker = !overviewActive && phase != HomePhase.FocusSession && isLocationKnown,
                basemapLabelOpacity = if (phase == HomePhase.FocusSession) 0.45f else 1.0f,
                isInitialPositionReady = isLocationKnown,
                onMapSettled = onMapRendered,
            )

            // 活地图效果层：基于当地真实日出日落的昼夜色温 + 当前站呼吸环
            if (phase == HomePhase.None) {
                com.hsr.railfocus.ui.components.map.LivingMapEffects(
                    currentStationScreenPos = null, // TODO: 从高德地图投影当前站屏幕坐标
                    lat = homeTarget.lat,
                    lng = homeTarget.lng,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // 返回首页时会先重置旅程状态，待车票退出动画结束再恢复天气。
            val leavingFocus = phaseTransition.currentState == HomePhase.FocusSession && !inFocus
            MapWeatherLayer(
                // 等首次天气加载落定后再挂载天气动效层，使 Crossfade 首帧即处于目标天气，
                // 避免开屏淡出后再播放 680ms 从无到有的延迟渐显。
                visible = uiState.isWeatherSettled && !overviewActive && phase != HomePhase.CheckIn && !leavingFocus &&
                    !(inFocus && (focusUiState.isCompleted || focusUiState.isStopped)),
                boundedToMap = inFocus,
            )
        }

            // 首页层不能一离开 HomePhase.None 就退出组合：那样 location-header /
            // start-journey-button / menu-panel 的 sharedBounds 会瞬间失去形变起点，
            // 只剩一张空地图，路线面板随后才淡入，观感上就是闪现。
            // 包进 AnimatedVisibility 后它会全程参与布局并同步淡出，
            // 共享元素才能像退出时那样从首页位置连续形变到路线面板位置。
            AnimatedVisibility(
                visible = phase == HomePhase.None || isPanelActive || phase == HomePhase.ReturningFromOverview,
                enter = if (phase == HomePhase.ReturningFromOverview && !reduceMotion) {
                    fadeIn(tween(300, delayMillis = 320))
                } else EnterTransition.None,
                exit = when {
                    reduceMotion -> ExitTransition.None
                    phase == HomePhase.JourneySelection -> fadeOut(tween(ROUTE_TRANSITION_MS))
                    !overviewActive -> fadeOut(tween(HOME_LAYER_FADE_MS))
                    else -> fadeOut(tween(160))
                },
                modifier = homeLayer,
            ) {
                HomeState(
                    sharedTransitionScope = sharedTransitionScope,
                    // 必须用这层自己的 scope：共享元素只在该 scope 参与转场时才交给共享
                    // 元素层绘制；沿用外层的导航 scope 会留下一份内联副本，与形变中的
                    // 按钮叠在一起，看起来是重影。
                    animatedVisibilityScope = this,
                    uiState = effectiveUiState,
                    showAnnualBanner = phase == HomePhase.None,
                    showMenu = !overviewVisible,
                    panelActions = panelActions,
                    onAnnualSummaryClick = onAnnualSummaryClick,
                    onStartJourney = { phase = HomePhase.JourneySelection },
                    onMyJourneysClick = { bounds ->
                        myOrigin = bounds
                        phase = HomePhase.MyJourneys
                    },
                    onDataClick = { bounds ->
                        dataOrigin = bounds
                        phase = HomePhase.Data
                    },
                )
            }

            // 空闲时量好时间尺和目的地列表，进入时把同一份内容移入转场，避免重新创建两个 Pager。
            val selectionContent = remember(sharedTransitionScope, timeSelectionViewModel) {
                movableContentOf { scope: AnimatedVisibilityScope? ->
                    RouteSelectionState(
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = scope,
                        heroFromBoarding = phaseTransition.currentState == HomePhase.Boarding || phaseTransition.currentState == HomePhase.CheckIn,
                        timeSelectionViewModel = timeSelectionViewModel,
                        timeSelectionUiState = timeSelectionUiState,
                        searchQuery = searchQuery,
                        searchResults = searchResults,
                        onDismiss = { phase = HomePhase.None },
                        onStartJourney = { destination: DestinationOption ->
                            // 退出时共享按钮仍在淡出，不能从首页误开选座。
                            if (phase == HomePhase.JourneySelection) {
                                pendingDestination = destination
                                hostSeatStage = true
                                guestBoarding = false
                                phase = HomePhase.Boarding
                            }
                        },
                        onBottomPanelHeightChanged = { height: Int ->
                            bottomPanelHeightWithMargin = height
                        },
                    )
                }
            }
            val frequentFlyer by viewModel.frequentFlyerState.collectAsStateWithLifecycle()
            val focusTypes by viewModel.focusTypes.collectAsStateWithLifecycle()
            phaseTransition.AnimatedContent(
                transitionSpec = {
                    when {
                        (initialState == HomePhase.None && targetState == HomePhase.JourneySelection) ||
                            (initialState == HomePhase.JourneySelection && targetState == HomePhase.None) ->
                            if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None
                            else fadeIn(tween(ROUTE_TRANSITION_MS)) togetherWith fadeOut(tween(ROUTE_TRANSITION_MS))
                        (initialState == HomePhase.JourneySelection && targetState == HomePhase.Boarding) ||
                            (initialState == HomePhase.Boarding && targetState == HomePhase.JourneySelection) ||
                            (initialState == HomePhase.Boarding && targetState == HomePhase.CheckIn) ||
                            (initialState == HomePhase.CheckIn && targetState == HomePhase.JourneySelection) ->
                            if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None
                            else fadeIn(tween(110)) togetherWith fadeOut(tween(90))
                        initialState == HomePhase.CheckIn && targetState == HomePhase.FocusSession ->
                            EnterTransition.None togetherWith fadeOut(tween(220))
                        else ->
                            fadeIn(tween(300)) togetherWith fadeOut(tween(300))
                    }
                },
            ) { targetPhase ->
                when (targetPhase) {
                    HomePhase.JourneySelection -> selectionContent(this@AnimatedContent)
                    HomePhase.Boarding -> {
                        val destination = pendingDestination
                        if (nearby.inGroup && nearby.room != null) {
                            Box(Modifier.fillMaxSize()) {
                                GroupBoardingPanel(nearby, focusTypes, frequentFlyer.tier, nearbyViewModel.boardingActions(),
                                    onOpenFriends = { nearbyViewModel.refreshFriends(); showNearbyFriends = true },
                                    onSizeChanged = { bottomPanelHeightWithMargin = it },
                                    modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp))
                            }
                        } else if (destination == null) {
                            LaunchedEffect(Unit) { phase = HomePhase.JourneySelection }
                        } else {
                            LaunchedEffect(Unit) { TicketFeedbackHelper.preload(context) }
                            FocusTypeSelectionPopup(
                                focusTypes = focusTypes,
                                destination = destination,
                                membershipTier = frequentFlyer.tier,
                                onSeatStageChanged = { hostSeatStage = it },
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = this@AnimatedContent,
                                onFocusTypeSelected = { type, seat, carriage ->
                                    if (phase == HomePhase.Boarding) {
                                        pendingFocusType = type
                                        pendingSeatNumber = seat
                                        pendingCarriageNumber = carriage
                                        phase = HomePhase.CheckIn
                                    }
                                },
                                onDismiss = { if (phase == HomePhase.Boarding) phase = HomePhase.JourneySelection },
                            )
                        }
                    }
                    HomePhase.CheckIn -> {
                        pendingDestination?.let { destination ->
                            TicketCheckInScreen(
                                destination = destination,
                                focusType = pendingFocusType,
                                seatNumber = pendingSeatNumber,
                                initialCarriageNumber = pendingCarriageNumber,
                                handoffFromSeatPicker = true,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = this@AnimatedContent,
                                onDepartStart = { carriageNumber ->
                                    // 车票收入动画期间并行完成重活（前台服务 + 旅程初始化），
                                    // 动画结束切页时专注界面即为轻量组合，消除转场卡顿。
                                    activeDestinationJson = destination.toJson()
                                    try {
                                        context.startForegroundService(
                                            FocusTimerService.createStartIntent(context, activeDestinationJson, pendingFocusType?.id)
                                        )
                                    } catch (_: Exception) {}

                                    focusSessionViewModel.startJourney(
                                        destination = destination,
                                        focusType = pendingFocusType,
                                        seatNumber = pendingSeatNumber,
                                        carriageNumber = carriageNumber,
                                    )
                                },
                                onCheckInComplete = {
                                    phase = HomePhase.FocusSession
                                },
                                onCancel = {
                                    phase = HomePhase.JourneySelection
                                }
                            )
                        } ?: LaunchedEffect(Unit) {
                            phase = HomePhase.None
                        }
                    }
                    HomePhase.FocusSession -> {
                        FocusSessionScreen(
                            onBackHome = {
                                phase = HomePhase.None
                                activeDestinationJson = ""
                                pendingDestination = null
                                pendingFocusType = null
                                pendingSeatNumber = null
                                pendingCarriageNumber = null
                                nearbyViewModel.finishLocalSession()
                                guestBoarding = false
                                if (focusUiState.isCompleted) {
                                    focusSessionViewModel.resetSession()
                                } else {
                                    focusSessionViewModel.stop()
                                }
                            },
                            destinationJson = if (activeDestinationJson.isNotEmpty()) activeDestinationJson
                                else (pendingDestination?.toJson() ?: focusUiState.restoredDestinationJson),
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = this@AnimatedContent,
                            showMap = false,
                            onNavigateToAuth = onNavigateToAuth,
                            viewModel = focusSessionViewModel,
                            groupRoom = nearby.room?.takeIf { it.isStarted && nearby.inGroup },
                            groupUid = nearby.uid,
                            carriageMode = carriageMode,
                            onMapInsetsChanged = { focusMapInsets = it },
                        )
                    }
                    else -> Box(Modifier.fillMaxSize())
                }
            }

            LaunchedEffect(phase) {
                // 只要是从 None 切换到 JourneySelection，就触发更新。
                // 内部的 updateStartStation 会处理缓存逻辑。
                if (phase == HomePhase.JourneySelection) {
                    timeSelectionViewModel.updateStartStation(uiState.currentStation)
                }
            }

            // 等开屏淡出后再在后台预计算当前车站默认时长的目的地，避免冷启动阶段
            // RailGraph 全量路网加载与 Dijkstra 抢占 地图首帧渲染和动画帧预算。
            LaunchedEffect(uiState.currentStation, uiState.isLoading, isSplashReady) {
                if (phase == HomePhase.None && !uiState.isLoading && isSplashReady) {
                    kotlinx.coroutines.delay(350)
                    timeSelectionViewModel.updateStartStation(uiState.currentStation)
                }
            }

            // 进程被杀后恢复 或 后台锁屏旅程完成：自动回到专注页展示进行中进度或完成卡片
            LaunchedEffect(focusUiState.isRestored, focusUiState.isCompleted) {
                if ((focusUiState.isRestored || focusUiState.isCompleted) && phase == HomePhase.None) {
                    phase = HomePhase.FocusSession
                }
            }

            // 首页就绪即在后台制票，点击「我的」时直接读取同一份历史，首页无需订阅整张列表。
            val preparePanels = {
                isSplashReady && homeResumed && phase == HomePhase.None && !uiState.isLoading && !touchingMap.value
            }
            // 退出仍由 AnimatedContent 持有页面。完全回到首页且默认路线就绪后才准备下一次。
            if (phase == HomePhase.None && phaseTransition.currentState == HomePhase.None &&
                !phaseTransition.isRunning && timeSelectionUiState.selectedDestination != null
            ) {
                HomePanelSlot(
                    open = false,
                    prepareWhen = preparePanels,
                    delayMillis = 1_500,
                    trigger = panelActions.startJourney,
                ) { selectionContent(null) }
            }
            if (isSplashReady || isPanelActive) {
                val history = hiltViewModel<HistoryViewModel>()
                WithShelfSurfaces(frequentFlyer.tier) {
                    if (!phase.showsRoute && !overviewActive) HomePanelSlot(
                        open = phase == HomePhase.MyJourneys,
                        prepareWhen = preparePanels,
                        delayMillis = 500,
                        trigger = panelActions.myJourneys,
                    ) {
                        MyJourneysBottomSheet(
                            viewModel = history,
                            frequentFlyer = frequentFlyer,
                            origin = myOrigin,
                            onDismiss = { phase = HomePhase.None },
                        )
                    }
                }
            }
            if (overviewActive && overviewState != null) {
                AllJourneysOverlay(
                    uiState = overviewState,
                    visible = overviewVisible,
                    onBack = {
                        if (phase == HomePhase.Overview) phase = HomePhase.ReturningFromOverview
                    },
                )
            }
            if (!phase.showsRoute && (!overviewActive || closingData)) HomePanelSlot(
                open = phase == HomePhase.Data || closingData,
                prepareWhen = preparePanels,
                delayMillis = 1_000,
                trigger = panelActions.data,
            ) {
                DataBottomSheet(
                    origin = dataOrigin,
                    overview = overviewState,
                    onOpened = { dataSettled = true },
                    onDismiss = {
                        closingData = false
                        if (phase == HomePhase.Data) phase = HomePhase.None
                    },
                    onAllJourneysClick = {
                        if (phase == HomePhase.Data) {
                            closingData = true
                            phase = HomePhase.Overview
                        }
                    },
                    closing = closingData,
                )
            }

            if ((phase == HomePhase.None || (phase == HomePhase.Boarding && !nearby.inGroup && hostSeatStage)) &&
                isSplashReady && !offerWelcome && !askForMap) {
                NearbyEntry(nearby.enabled, onClick = {
                    nearbyViewModel.refreshFriends()
                    if (phase == HomePhase.Boarding) nearbyViewModel.prepareForInvites()
                    showNearbyFriends = true
                }, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(14.dp).size(48.dp))
            }
            if (homeResumed && isSplashReady && (phase == HomePhase.None || phase == HomePhase.Boarding) && !offerWelcome && !askForMap) {
                NearbyDialogs(nearby, nearbyViewModel, showNearbyFriends,
                    onDismissFriends = { showNearbyFriends = false },
                    onRequestPermission = requestNearbyPermission, onLogin = onNavigateToAuth)
            }

            // 启动时自动检查更新：发现新版本弹出提示，忽略同一版本后不再打扰
            val pendingUpdate by viewModel.pendingUpdate.collectAsStateWithLifecycle()
            var dismissedUpdateVersion by remember { mutableStateOf<String?>(null) }
            pendingUpdate?.let { updateInfo ->
                if (homeResumed && !offerWelcome && !askForMap && dismissedUpdateVersion != updateInfo.version) {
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
}

private const val HOME_LAYER_FADE_MS = 300

private enum class HomePhase {
    None, MyJourneys, Data, Overview, ReturningFromOverview, JourneySelection, Boarding, CheckIn, FocusSession;

    val showsRoute get() = this == JourneySelection || this == Boarding || this == CheckIn || this == FocusSession
}

private data class CameraState(
    val position: GeoPoint,
    val zoom: Double,
    val targetBounds: List<GeoPoint> = emptyList(),
    val routeStations: List<Station> = emptyList(),
    val routeSegments: List<List<GeoPoint>> = emptyList(),
)

@Composable
private fun computeCameraState(
    isExiting: Boolean,
    homeTarget: GeoPoint,
    selectedDestination: DestinationOption?,
    selectedRouteSegments: List<List<GeoPoint>>,
    phase: HomePhase,
    justGoStartStation: Station? = null,
    focusPath: List<Station>?,
    focusSegments: List<List<GeoPoint>>,
    exitRouteStations: List<Station>?,
    exitRouteSegments: List<List<GeoPoint>>,
): CameraState {
    // Just Go 检票阶段只保留出发站，清除选线页留下的旧线路避免剧透
    if (phase == HomePhase.CheckIn && justGoStartStation != null) {
        val origin = listOf(justGoStartStation)
        val bounds = remember(justGoStartStation) { listOf(GeoPoint(justGoStartStation.lat, justGoStartStation.lng)) }
        return CameraState(homeTarget, 4.0, bounds, origin, emptyList())
    }

    // 关键修正：即便 phase 已经切换回 None，但在退出动画 (isExiting) 期间，
    // 我们必须继续提供之前的路线数据，否则地图层会瞬间变空导致“消失”感。
    val currentRoute = if (phase == HomePhase.FocusSession) {
        focusPath
    } else if (phase == HomePhase.JourneySelection || phase == HomePhase.Boarding || phase == HomePhase.CheckIn) {
        selectedDestination?.pathStations
    } else if (isExiting) {
        // 退出阶段：使用离开路线时留下的路线快照供地图参考（用于退出动画）
        focusPath ?: exitRouteStations
    } else null

    val currentSegments = if (phase == HomePhase.FocusSession) {
        focusSegments
    } else if (phase == HomePhase.JourneySelection || phase == HomePhase.Boarding || phase == HomePhase.CheckIn) {
        selectedRouteSegments
    } else if (isExiting) {
        focusSegments.ifEmpty { exitRouteSegments }
    } else emptyList()

    if (currentRoute.isNullOrEmpty()) {
        return CameraState(homeTarget, 4.0)
    }

    val bounds = remember(currentRoute) { currentRoute.map { GeoPoint(it.lat, it.lng) } }

    // 注意：始终以 homeTarget 为基准位置，地图组件内部会根据 bounds 自动切换视角
    return CameraState(homeTarget, 4.0, bounds, currentRoute, currentSegments)
}

@Composable
private fun HomeState(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    uiState: HomeUiState,
    showAnnualBanner: Boolean,
    showMenu: Boolean,
    panelActions: HomePanelActions,
    onAnnualSummaryClick: () -> Unit,
    onStartJourney: () -> Unit,
    onMyJourneysClick: (Rect) -> Unit,
    onDataClick: (Rect) -> Unit,
) {
    // 按当前所在站点经纬度每分钟实时刷新当地天文日出日落，保证跨日落瞬间“下午好+太阳”同步变为“晚上好+月亮”
    val headerLifecycleOwner = LocalLifecycleOwner.current
    val locLat = uiState.currentLocation.lat
    val locLng = uiState.currentLocation.lng
    val solarHeaderState by produceState(
        initialValue = com.hsr.railfocus.util.SolarTimeCalculator.greetingKey(locLat, locLng) to
            com.hsr.railfocus.util.SolarTimeCalculator.isNight(locLat, locLng),
        key1 = headerLifecycleOwner,
        key2 = locLat to locLng,
    ) {
        headerLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = com.hsr.railfocus.util.SolarTimeCalculator.greetingKey(locLat, locLng) to
                    com.hsr.railfocus.util.SolarTimeCalculator.isNight(locLat, locLng)
                kotlinx.coroutines.delay(60_000L)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            with(sharedTransitionScope) {
                LocationHeader(
                    greeting = when (solarHeaderState.first) {
                        "home_greeting_morning" -> stringResource(R.string.home_greeting_morning)
                        "home_greeting_afternoon" -> stringResource(R.string.home_greeting_afternoon)
                        "home_greeting_evening" -> stringResource(R.string.home_greeting_evening)
                        else -> stringResource(R.string.home_greeting_default)
                    },
                    cityName = if (uiState.currentStationName == "南京") stringResource(R.string.home_city_placeholder) else uiState.currentStationName,
                    stationName = if (uiState.currentStationDisplayName == "南京南站") stringResource(R.string.home_location_placeholder) else uiState.currentStationDisplayName,
                    weatherInfo = uiState.weatherInfo,
                    isNight = solarHeaderState.second,
                    modifier = Modifier.then(
                        if (animatedVisibilityScope != null) {
                            Modifier.sharedBounds(
                                rememberSharedContentState(key = "location-header"),
                                animatedVisibilityScope = animatedVisibilityScope
                            )
                        } else Modifier
                    )
                )
            }

            AnnualSummaryEntry(visible = showAnnualBanner, onClick = onAnnualSummaryClick)
        }

        // 抽屉后面的菜单原本就不可见，收起时直接移除，避免它在淡出途中露出一帧。
        if (showMenu) {
            HomeMenuContent(
                panelActions = panelActions,
                onStartJourney = onStartJourney,
                onMyJourneysClick = onMyJourneysClick,
                onDataClick = onDataClick,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope
            )
        }
    }
}

internal class HomePanelActions {
    val startJourney = MutableInteractionSource()
    val myJourneys = MutableInteractionSource()
    val data = MutableInteractionSource()
}

@Composable
internal fun HomeMenuContent(
    onStartJourney: () -> Unit,
    onMyJourneysClick: (Rect) -> Unit,
    onDataClick: (Rect) -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    panelActions: HomePanelActions = remember { HomePanelActions() },
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val startInteractionSource = panelActions.startJourney

    val startPressed by startInteractionSource.collectIsPressedAsState()
    val myPressed by panelActions.myJourneys.collectIsPressedAsState()
    val dataPressed by panelActions.data.collectIsPressedAsState()

    val reduceMotion = LocalReduceMotion.current
    val startRadius by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (startPressed && !reduceMotion) 20.dp else 32.dp,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.74f, stiffness = 560f),
        label = "home_start_radius",
    )
    val startShape = RailSmoothShape(startRadius)
    // 两个次入口共用一行宽度，按住时只调整内侧边界，外沿始终与主操作对齐。
    val balance by animateFloatAsState(
        targetValue = when {
            reduceMotion || myPressed == dataPressed -> 0f
            myPressed -> 0.055f
            else -> -0.055f
        },
        animationSpec = if (reduceMotion) snap() else Motion.settle,
        label = "home_action_balance",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 18.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 核心主操作：“开始旅程”大胶囊（全宽、居中、视觉中心）
            val heroContentOpacityHome = heroContentOpacity(animatedVisibilityScope)
            with(sharedTransitionScope) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        onStartJourney()
                    },
                    interactionSource = startInteractionSource,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .then(
                            if (animatedVisibilityScope != null && !reduceMotion) {
                                Modifier.journeyHeroBounds(sharedTransitionScope, animatedVisibilityScope, "start-journey-button")
                            } else Modifier
                        )
                        .railPress(startInteractionSource, startShape),
                    shape = startShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 4.dp,
                        pressedElevation = 1.dp
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = heroContentOpacityHome },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BulletTrainIcon(
                            contentDescription = null,
                            size = 28.dp,
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                        Text(
                            text = stringResource(R.string.home_start_journey),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                HomeSecondaryAction(
                    label = stringResource(R.string.home_my_journeys),
                    icon = Icons.Default.ConfirmationNumber,
                    source = panelActions.myJourneys,
                    shape = HomePanel.MyJourneys.buttonShape,
                    modifier = Modifier.weight(1f + balance),
                    onClick = onMyJourneysClick,
                )
                HomeSecondaryAction(
                    label = stringResource(R.string.home_data),
                    icon = Icons.Default.QueryStats,
                    source = panelActions.data,
                    shape = HomePanel.Data.buttonShape,
                    modifier = Modifier.weight(1f - balance),
                    onClick = onDataClick,
                )
            }
        }
    }
}

@Composable
private fun HomeSecondaryAction(
    label: String,
    icon: ImageVector,
    source: MutableInteractionSource,
    shape: Shape,
    modifier: Modifier,
    onClick: (Rect) -> Unit,
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    FilledTonalButton(
        onClick = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            onClick(bounds)
        },
        interactionSource = source,
        shape = shape,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 54.dp).fillMaxHeight()
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .railPress(source, shape),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun RouteSelectionState(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    heroFromBoarding: Boolean,
    timeSelectionViewModel: TimeSelectionViewModel,
    timeSelectionUiState: com.hsr.railfocus.ui.timeselection.TimeSelectionUiState,
    searchQuery: String,
    searchResults: List<Station>,
    onDismiss: () -> Unit,
    onStartJourney: (DestinationOption) -> Unit,
    onBottomPanelHeightChanged: (Int) -> Unit,
) {
    JourneySelectionContent(
        uiState = timeSelectionUiState,
        searchQuery = searchQuery,
        searchResults = searchResults,
        onBack = onDismiss,
        onStartFocus = onStartJourney,
        onShowStationSearch = { },
        onSearchQueryChanged = timeSelectionViewModel::onSearchQueryChanged,
        onStationSelected = { station -> timeSelectionViewModel.updateStartStation(station) },
        onDurationSelected = timeSelectionViewModel::onDurationSelected,
        onDestinationSelected = timeSelectionViewModel::onDestinationSelected,
        showMap = false,
        showBackArrow = false,
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedVisibilityScope,
        heroFromBoarding = heroFromBoarding,
        onBottomPanelHeightChanged = onBottomPanelHeightChanged,
    )
}
