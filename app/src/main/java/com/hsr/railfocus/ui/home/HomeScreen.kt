package com.hsr.railfocus.ui.home

import android.Manifest
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.withContext
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.service.FocusTimerService
import com.hsr.railfocus.ui.annual.AnnualSummaryEntry
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.MapLibreView
import com.hsr.railfocus.ui.components.MapViewport
import com.hsr.railfocus.ui.components.UpdateAvailableDialog
import com.hsr.railfocus.ui.components.preloadLeatherNormalBitmap
import com.hsr.railfocus.ui.components.weather.MapWeatherLayer
import com.hsr.railfocus.ui.focus.CarriageMode
import com.hsr.railfocus.ui.focus.FocusMapInsets
import com.hsr.railfocus.ui.focus.FocusSessionScreen
import com.hsr.railfocus.ui.focus.FocusSessionViewModel
import com.hsr.railfocus.ui.focus.FocusTypeSelectionPopup
import com.hsr.railfocus.ui.focus.TicketCheckInScreen
import com.hsr.railfocus.ui.focus.rememberCarriageMode
import com.hsr.railfocus.ui.theme.pressScale
import com.hsr.railfocus.util.TicketFeedbackHelper
import com.hsr.railfocus.ui.home.components.DataBottomSheet
import com.hsr.railfocus.ui.home.components.LocationHeader
import com.hsr.railfocus.ui.home.components.MyJourneysBottomSheet
import com.hsr.railfocus.ui.home.components.preloadBrushedMetal
import com.hsr.railfocus.ui.journeys.AllJourneysOverlay
import com.hsr.railfocus.ui.journeys.AllJourneysViewModel
import com.hsr.railfocus.ui.journeys.JourneyOverviewCenter
import com.hsr.railfocus.ui.journeys.JourneyOverviewZoom
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailColors
import com.hsr.railfocus.ui.timeselection.TimeSelectionViewModel
import com.hsr.railfocus.ui.timeselection.components.JourneySelectionContent
import org.maplibre.android.geometry.LatLng

/**
 * 首页
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HomeScreen(
    onSettingsClick: () -> Unit,
    onFocusTypeSettingsClick: () -> Unit = {},
    onAnnualSummaryClick: () -> Unit = {},
    onAccountClick: (isLoggedIn: Boolean) -> Unit = {},
    offerCompanionsIntro: Boolean = false,
    onShowCompanionsIntro: () -> Unit = {},
    initialSavedLocation: com.hsr.railfocus.data.preferences.SavedLocation? = null,
    isSplashReady: Boolean = true,
    onMapRendered: () -> Unit = {},
    onWeatherSettled: () -> Unit = {},
    sharedTransitionScope: SharedTransitionScope,
    viewModel: HomeViewModel = hiltViewModel(),
    focusSessionViewModel: FocusSessionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusUiState by focusSessionViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.syncCloudFactsOnStart() }

    LaunchedEffect(uiState.isWeatherSettled) {
        if (uiState.isWeatherSettled) {
            onWeatherSettled()
        }
    }

    // 首屏就绪后在后台准备「我的」卡面，避免开面板时生成拉丝纹理和解码皮革贴图。
    LaunchedEffect(isSplashReady) {
        if (isSplashReady) {
            withContext(Dispatchers.Default) {
                preloadBrushedMetal()
                preloadLeatherNormalBitmap(context)
            }
        }
    }

    var phase by rememberSaveable { mutableStateOf(HomePhase.None) }
    val startedIdle by focusSessionViewModel.startedIdle.collectAsStateWithLifecycle()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val homeResumed = lifecycleState == Lifecycle.State.RESUMED
    // 等恢复检查和开屏结束。通知唤起的旅程、到站车票及其他页面优先。
    val openCompanionsIntro = offerCompanionsIntro && startedIdle && homeResumed && isSplashReady &&
        phase == HomePhase.None && !focusUiState.isRestored && !focusUiState.isCompleted
    LaunchedEffect(openCompanionsIntro) {
        if (openCompanionsIntro) onShowCompanionsIntro()
    }
    // 抽屉收起时地图已在运动，等抽屉自身的退场结束再移除它。
    var closingData by remember { mutableStateOf(false) }
    val overviewVisible = phase == HomePhase.Overview
    val overviewActive = overviewVisible || phase == HomePhase.ReturningFromOverview
    // 在数据抽屉打开时预取线路，进入、返回全程保持同一个订阅。
    val overviewState = if (phase == HomePhase.Data || overviewActive) {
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
    var showFocusTypePopup by remember { mutableStateOf(false) }
    var pendingFocusType by remember { mutableStateOf<com.hsr.railfocus.ui.focus.FocusType?>(null) }
    var pendingSeatNumber by remember { mutableStateOf<String?>(null) }
    var pendingCarriageNumber by remember { mutableStateOf<String?>(null) }

    val timeSelectionViewModel: TimeSelectionViewModel = hiltViewModel()
    val timeSelectionUiState by timeSelectionViewModel.uiState.collectAsStateWithLifecycle()
    val searchQuery by timeSelectionViewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by timeSelectionViewModel.searchResults.collectAsStateWithLifecycle()

    // 进入路线选择时把时长重置回最小值，保证每次进入都默认是最少时间。
    // 返回首页时的重置挪到退出转场结束之后（见下面回到首页稳定后的重置）：
    // 在离开的那一刻重置会把目的地列表整表换掉，退出动画的路线来源随之改变。
    LaunchedEffect(phase) {
        when {
            // 进入专注页不重置，保持选中项与正在进行的旅程一致；
            // 若当前已处于最小时长且有默认目的地，避免入场瞬间重复触发异步重算导致相机二次抖动
            phase == HomePhase.JourneySelection -> {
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
        initialSavedLocation?.let { LatLng(it.latitude, it.longitude) } ?: uiState.currentLocation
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
        // 进入路线选择时稍微加快（400ms），退出时保持原有的舒适节奏（600ms）
        animationSpec = if (isRoutePerspective) {
            tween(400, easing = FastOutSlowInEasing)
        } else {
            tween(600, easing = FastOutSlowInEasing)
        },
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
    var lastFocusSegments by remember { mutableStateOf<List<List<com.hsr.railfocus.util.GeoPoint>>>(emptyList()) }
    LaunchedEffect(phase, focusUiState.path, focusUiState.routeSegments) {
        if (phase == HomePhase.FocusSession) {
            focusUiState.path?.path?.let { lastFocusPath = it }
            if (focusUiState.routeSegments.isNotEmpty()) {
                lastFocusSegments = focusUiState.routeSegments
            }
        }
    }

    var lastRouteStations by remember { mutableStateOf<List<Station>?>(null) }
    var lastRouteSegments by remember { mutableStateOf<List<List<com.hsr.railfocus.util.GeoPoint>>>(emptyList()) }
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
    PredictiveBackHandler(enabled = phase != HomePhase.None && phase != HomePhase.FocusSession) { progressFlow ->
        try {
            progressFlow.collect { _ -> }
            phase = when (phase) {
                HomePhase.CheckIn -> HomePhase.JourneySelection
                HomePhase.Overview, HomePhase.ReturningFromOverview -> HomePhase.ReturningFromOverview
                else -> HomePhase.None
            }
        } catch (_: Exception) {}
    }

    // 首次进入用实测高度一次框选，后续进入复用上次的测量值。
    var bottomPanelHeightWithMargin by remember { mutableIntStateOf(0) }
    var focusMapInsets by remember { mutableStateOf(FocusMapInsets()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val inFocus = phase == HomePhase.FocusSession
        val carriageMode = if (inFocus) rememberCarriageMode(focusUiState) else CarriageMode()
        val phaseTransition = updateTransition(phase, label = "home_phase_content")
        // 全屏车厢用自己的窗景，跳过背后的地图取景和天气动画。
        if (!carriageMode.landscape) {
            val cameraState = computeCameraState(
                isExiting = viewport == MapViewport.LeavingRoute,
                homeTarget = homeTarget,
                selectedDestination = timeSelectionUiState.selectedDestination,
                selectedRouteSegments = timeSelectionUiState.selectedRouteSegments,
                phase = phase,
                justGoStartStation = pendingDestination?.takeIf { it.isJustGo }?.let {
                    it.pathStations.firstOrNull() ?: it.station
                },
                focusPath = if (phase == HomePhase.FocusSession) focusUiState.path?.path else lastFocusPath,
                focusSegments = if (phase == HomePhase.FocusSession) focusUiState.routeSegments else lastFocusSegments,
                exitRouteStations = lastRouteStations,
                exitRouteSegments = lastRouteSegments,
            )

            MapLibreView(
                modifier = Modifier.fillMaxSize(),
                initialPosition = homeTarget,
                // 路线选择中手动搜索换了起点时，“我的位置”标记临时放到起点站；
                // 返回后传回 null，标记恢复到家基地（首次为真实定位，之后为最近到达的站点）。
                locationMarkerPosition = if (phase == HomePhase.JourneySelection) {
                    timeSelectionUiState.startStation.let { LatLng(it.lat, it.lng) }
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
                    HomePhase.JourneySelection, HomePhase.CheckIn -> bottomPanelHeightWithMargin
                },
                showLocationMarker = !overviewActive && phase != HomePhase.FocusSession && isLocationKnown,
                basemapLabelOpacity = if (phase == HomePhase.FocusSession) 0.45f else 1.0f,
                isInitialPositionReady = isLocationKnown,
                onMapFullyRendered = onMapRendered,
            )

            // 活地图效果层：基于当地真实日出日落的昼夜色温 + 当前站呼吸环
            if (phase == HomePhase.None) {
                com.hsr.railfocus.ui.components.map.LivingMapEffects(
                    currentStationScreenPos = null, // TODO: 从 MapLibre 投影当前站屏幕坐标
                    lat = homeTarget.latitude,
                    lng = homeTarget.longitude,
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

        val isPanelActive = phase == HomePhase.MyJourneys || phase == HomePhase.Data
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
                    !overviewActive -> fadeOut(tween(HOME_LAYER_FADE_MS))
                    reduceMotion -> ExitTransition.None
                    else -> fadeOut(tween(160))
                },
                modifier = Modifier.fillMaxSize(),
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
                    onAnnualSummaryClick = onAnnualSummaryClick,
                    onStartJourney = { phase = HomePhase.JourneySelection },
                    onMyJourneysClick = { phase = HomePhase.MyJourneys },
                    onDataClick = { phase = HomePhase.Data },
                    onSettingsClick = {
                        phase = HomePhase.None
                        onSettingsClick()
                    },
                )
            }

            phaseTransition.AnimatedContent(
                transitionSpec = {
                    when {
                        initialState == HomePhase.JourneySelection && targetState == HomePhase.CheckIn ->
                            fadeIn(tween(180)) togetherWith fadeOut(tween(190))
                        initialState == HomePhase.CheckIn && targetState == HomePhase.FocusSession ->
                            EnterTransition.None togetherWith fadeOut(tween(220))
                        initialState == HomePhase.CheckIn && targetState == HomePhase.JourneySelection ->
                            fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                        else ->
                            fadeIn(tween(300)) togetherWith fadeOut(tween(300))
                    }
                },
            ) { targetPhase ->
                when (targetPhase) {
                    HomePhase.JourneySelection -> {
                        RouteSelectionState(
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = this@AnimatedContent,
                            timeSelectionViewModel = timeSelectionViewModel,
                            timeSelectionUiState = timeSelectionUiState,
                            searchQuery = searchQuery,
                            searchResults = searchResults,
                            onDismiss = { phase = HomePhase.None },
                            onStartJourney = { destination: DestinationOption ->
                                // 退出时共享按钮仍在淡出，不能从首页误开选座。
                                if (phase == HomePhase.JourneySelection) {
                                    pendingDestination = destination
                                    showFocusTypePopup = true
                                }
                            },
                            onBottomPanelHeightChanged = { height: Int ->
                                bottomPanelHeightWithMargin = height
                            },
                        )
                    }
                                        HomePhase.CheckIn -> {
                        pendingDestination?.let { destination ->
                            TicketCheckInScreen(
                                destination = destination,
                                focusType = pendingFocusType,
                                seatNumber = pendingSeatNumber,
                                initialCarriageNumber = pendingCarriageNumber,
                                handoffFromSeatPicker = true,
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
                            onNavigateToAuth = { onAccountClick(false) },
                            viewModel = focusSessionViewModel,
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
            // RailGraph 全量路网加载与 Dijkstra 抢占 MapLibre 首帧瓦片解码和动画帧预算。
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

            if (phase == HomePhase.MyJourneys) {
                MyJourneysBottomSheet(
                    onDismiss = { phase = HomePhase.None },
                    onSettingsClick = {
                        phase = HomePhase.None
                        onSettingsClick()
                    },
                    onFocusTypeSettingsClick = {
                        phase = HomePhase.None
                        onFocusTypeSettingsClick()
                    },
                    onAccountClick = { isLoggedIn ->
                        phase = HomePhase.None
                        onAccountClick(isLoggedIn)
                    },
                )
            }
            if (overviewState != null) {
                AllJourneysOverlay(
                    uiState = overviewState,
                    visible = overviewVisible,
                    onBack = {
                        if (phase == HomePhase.Overview) phase = HomePhase.ReturningFromOverview
                    },
                )
            }
            if (phase == HomePhase.Data || closingData) {
                DataBottomSheet(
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

            val focusTypes by viewModel.focusTypes.collectAsStateWithLifecycle()
            val membershipTier by viewModel.membershipTier.collectAsStateWithLifecycle()

            LaunchedEffect(showFocusTypePopup) {
                if (showFocusTypePopup) {
                    TicketFeedbackHelper.preload(context)
                }
            }

            if (showFocusTypePopup && pendingDestination != null) {
                FocusTypeSelectionPopup(
                    focusTypes = focusTypes,
                    destination = pendingDestination,
                    membershipTier = membershipTier,
                    onFocusTypeSelected = { focusType, seatNumber, carriageNumber ->
                        pendingDestination?.let {
                            pendingFocusType = focusType
                            pendingSeatNumber = seatNumber
                            pendingCarriageNumber = carriageNumber
                            phase = HomePhase.CheckIn
                        }
                    },
                    onExitFinished = {
                        showFocusTypePopup = false
                    },
                    onDismiss = {
                        showFocusTypePopup = false
                        pendingDestination = null
                        pendingCarriageNumber = null
                    }
                )
            }

            // 启动时自动检查更新：发现新版本弹出提示，忽略同一版本后不再打扰
            val pendingUpdate by viewModel.pendingUpdate.collectAsStateWithLifecycle()
            var dismissedUpdateVersion by remember { mutableStateOf<String?>(null) }
            pendingUpdate?.let { updateInfo ->
                if (homeResumed && !offerCompanionsIntro && dismissedUpdateVersion != updateInfo.version) {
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
    None, MyJourneys, Data, Overview, ReturningFromOverview, JourneySelection, CheckIn, FocusSession;

    val showsRoute get() = this == JourneySelection || this == CheckIn || this == FocusSession
}

private data class CameraState(
    val position: LatLng,
    val zoom: Double,
    val targetBounds: List<LatLng> = emptyList(),
    val routeStations: List<Station> = emptyList(),
    val routeSegments: List<List<com.hsr.railfocus.util.GeoPoint>> = emptyList(),
)

@Composable
private fun computeCameraState(
    isExiting: Boolean,
    homeTarget: LatLng,
    selectedDestination: DestinationOption?,
    selectedRouteSegments: List<List<com.hsr.railfocus.util.GeoPoint>>,
    phase: HomePhase,
    justGoStartStation: Station? = null,
    focusPath: List<Station>?,
    focusSegments: List<List<com.hsr.railfocus.util.GeoPoint>>,
    exitRouteStations: List<Station>?,
    exitRouteSegments: List<List<com.hsr.railfocus.util.GeoPoint>>,
): CameraState {
    // Just Go 检票阶段只保留出发站，清除选线页留下的旧线路避免剧透
    if (phase == HomePhase.CheckIn && justGoStartStation != null) {
        val origin = listOf(justGoStartStation)
        val bounds = remember(justGoStartStation) { listOf(LatLng(justGoStartStation.lat, justGoStartStation.lng)) }
        return CameraState(homeTarget, 4.0, bounds, origin, emptyList())
    }

    // 关键修正：即便 phase 已经切换回 None，但在退出动画 (isExiting) 期间，
    // 我们必须继续提供之前的路线数据，否则地图层会瞬间变空导致“消失”感。
    val currentRoute = if (phase == HomePhase.FocusSession) {
        focusPath
    } else if (phase == HomePhase.JourneySelection || phase == HomePhase.CheckIn) {
        selectedDestination?.pathStations
    } else if (isExiting) {
        // 退出阶段：使用离开路线时留下的路线快照供地图参考（用于退出动画）
        focusPath ?: exitRouteStations
    } else null

    val currentSegments = if (phase == HomePhase.FocusSession) {
        focusSegments
    } else if (phase == HomePhase.JourneySelection || phase == HomePhase.CheckIn) {
        selectedRouteSegments
    } else if (isExiting) {
        focusSegments.ifEmpty { exitRouteSegments }
    } else emptyList()

    if (currentRoute.isNullOrEmpty()) {
        return CameraState(homeTarget, 4.0)
    }

    val bounds = remember(currentRoute) { currentRoute.map { LatLng(it.lat, it.lng) } }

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
    onAnnualSummaryClick: () -> Unit,
    onStartJourney: () -> Unit,
    onMyJourneysClick: () -> Unit,
    onDataClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    // 按当前所在站点经纬度每分钟实时刷新当地天文日出日落，保证跨日落瞬间“下午好+太阳”同步变为“晚上好+月亮”
    val headerLifecycleOwner = LocalLifecycleOwner.current
    val locLat = uiState.currentLocation.latitude
    val locLng = uiState.currentLocation.longitude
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
                onStartJourney = onStartJourney,
                onMyJourneysClick = onMyJourneysClick,
                onDataClick = onDataClick,
                onSettingsClick = onSettingsClick,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope
            )
        }
    }
}

@Composable
private fun HomeMenuContent(
    onStartJourney: () -> Unit,
    onMyJourneysClick: () -> Unit,
    onDataClick: () -> Unit,
    onSettingsClick: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope?,
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val startInteractionSource = remember { MutableInteractionSource() }
    val myJourneysInteractionSource = remember { MutableInteractionSource() }
    val dataInteractionSource = remember { MutableInteractionSource() }

    val startPressed by startInteractionSource.collectIsPressedAsState()
    val myPressed by myJourneysInteractionSource.collectIsPressedAsState()
    val dataPressed by dataInteractionSource.collectIsPressedAsState()

    val startRadius by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (startPressed) 20.dp else 32.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
        label = "home_start_radius",
    )
    val myRadius by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (myPressed) 16.dp else 28.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
        label = "home_my_radius",
    )
    val dataRadius by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (dataPressed) 16.dp else 28.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
        label = "home_data_radius",
    )


    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 18.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 核心主操作：“开始旅程”大胶囊（全宽、居中、视觉中心）
            with(sharedTransitionScope) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        onStartJourney()
                    },
                    interactionSource = startInteractionSource,
                    modifier = (if (animatedVisibilityScope != null) {
                        Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .sharedBounds(
                                rememberSharedContentState(key = "start-journey-button"),
                                animatedVisibilityScope = animatedVisibilityScope,
                                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(),
                                boundsTransform = { _, _ -> spring(stiffness = 300f, dampingRatio = 0.8f) }
                            )
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                    }).pressScale(startInteractionSource),
                    shape = RoundedCornerShape(startRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 6.dp,
                        pressedElevation = 2.dp
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        BulletTrainIcon(
                            contentDescription = null,
                            size = 28.dp,
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.home_start_journey),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // 下方：双子并排入口卡片（轻量优雅，去列表分割线）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左侧：“我的”色调胶囊按钮（与主按钮完全同构的次级填充样式，去边框）
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        onMyJourneysClick()
                    },
                    interactionSource = myJourneysInteractionSource,
                    shape = RoundedCornerShape(myRadius),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .pressScale(myJourneysInteractionSource)
                ) {
                    BulletTrainIcon(
                        contentDescription = null,
                        size = 22.dp,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.home_my_journeys),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 右侧：“数据”色调胶囊按钮（与主按钮完全同构的次级填充样式，去边框）
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        onDataClick()
                    },
                    interactionSource = dataInteractionSource,
                    shape = RoundedCornerShape(dataRadius),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .pressScale(dataInteractionSource)
                ) {
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.home_data),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteSelectionState(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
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
        onBottomPanelHeightChanged = onBottomPanelHeightChanged,
    )
}
