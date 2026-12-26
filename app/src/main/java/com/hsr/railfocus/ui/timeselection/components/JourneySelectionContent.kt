package com.hsr.railfocus.ui.timeselection.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.weather.MapWeatherLayer
import com.hsr.railfocus.ui.components.weather.WeatherPanel
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailColors
import com.hsr.railfocus.ui.theme.pressScale
import com.hsr.railfocus.ui.timeselection.TimeSelectionUiState
import kotlinx.coroutines.delay
import org.maplibre.android.geometry.LatLng
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 旅程选择内容
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun JourneySelectionContent(
    uiState: TimeSelectionUiState,
    searchQuery: String,
    searchResults: List<Station>,
    onBack: () -> Unit,
    onStartFocus: (DestinationOption) -> Unit,
    onStartJustGo: (() -> Unit)? = null,
    onShowStationSearch: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onStationSelected: (Station) -> Unit,
    onDurationSelected: (Int) -> Unit,
    onDestinationSelected: (Int) -> Unit,
    showMap: Boolean = true,
    showBackArrow: Boolean = true,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    onBottomPanelHeightChanged: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    var bottomPanelHeightWithMargin by remember { mutableIntStateOf(8) }
    var topPanelHeightWithMargin by remember { mutableIntStateOf(8) }
    
    // 搜索状态管理
    var isSearchActive by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    // 监听返回键收起搜索
    androidx.activity.compose.BackHandler(enabled = isSearchActive) {
        isSearchActive = false
        onSearchQueryChanged("")
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. 地图背景
        if (showMap) {
            val startLatLng = LatLng(uiState.startStation.lat, uiState.startStation.lng)
            val routeStations = uiState.selectedDestination?.pathStations ?: emptyList()
            val cameraTargetBounds = routeStations.map { LatLng(it.lat, it.lng) }
            val sideInsetDp = 24

            com.hsr.railfocus.ui.components.MapLibreView(
                modifier = Modifier.fillMaxSize(),
                initialPosition = startLatLng,
                initialZoom = 7.0,
                minZoom = 5.0,
                maxZoom = 12.0,
                stations = routeStations.drop(1),
                cameraTargetBounds = cameraTargetBounds,
                routeStations = routeStations,
                routeSegments = uiState.selectedRouteSegments,
                cameraInsetLeftDp = sideInsetDp,
                cameraInsetTopDp = topPanelHeightWithMargin,
                cameraInsetRightDp = sideInsetDp,
                cameraInsetBottomDp = bottomPanelHeightWithMargin,
            )
            MapWeatherLayer()
        }

        // 2. 顶部搜索栏与操作区
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(16.dp)
                .onSizeChanged { size ->
                    if (showMap) topPanelHeightWithMargin = with(density) { size.height.toDp().value.toInt() } + 8
                },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                // 动画搜索框
                AnimatedContent(
                    targetState = isSearchActive,
                    transitionSpec = {
                        // 关键修正：从右向左展开 (expandFrom = Alignment.End)
                        // 这样动画会从搜索按钮所在的右侧位置“长出来”
                        (fadeIn(tween(300)) + 
                         expandHorizontally(
                             expandFrom = Alignment.End,
                             animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.8f)
                         )) togetherWith 
                        (fadeOut(tween(200)) + 
                         shrinkHorizontally(
                             shrinkTowards = Alignment.End,
                             animationSpec = tween(250)
                         ))
                    },
                    label = "search_bar_anim"
                ) { active ->
                    if (active) {
                        // 展开状态的搜索框
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChanged,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                            placeholder = { Text(stringResource(R.string.selection_search_placeholder), style = MaterialTheme.typography.bodyLarge) },
                            leadingIcon = {
                                IconButton(onClick = { isSearchActive = false; onSearchQueryChanged("") }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.selection_cancel_search))
                                }
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChanged("") }) {
                                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.selection_clear))
                                    }
                                }
                            },
                            shape = RoundedCornerShape(30.dp),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                cursorColor = MaterialTheme.colorScheme.primary,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() })
                        )
                        LaunchedEffect(Unit) {
                            focusRequester.requestFocus()
                        }
                    } else {
                        // 初始状态：返回按钮 + 搜索图标
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showBackArrow) {
                                FilledTonalIconButton(
                                    onClick = onBack,
                                    shape = CircleShape,
                                    modifier = Modifier.size(48.dp),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.selection_back),
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(48.dp))
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            val searchBtnSource = remember { MutableInteractionSource() }
                            Surface(
                                onClick = { isSearchActive = true },
                                interactionSource = searchBtnSource,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                tonalElevation = 3.dp,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .size(50.dp)
                                    .pressScale(searchBtnSource)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = stringResource(R.string.search_expand_cd),
                                        modifier = Modifier.size(24.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 联想结果列表 (仅在搜索激活且输入了内容时展开显示，无输入时完全隐藏下方空白)
            AnimatedVisibility(
                visible = isSearchActive && searchQuery.isNotEmpty(),
                enter = fadeIn(tween(200)) + expandVertically(animationSpec = tween(250)),
                exit = fadeOut(tween(150)) + shrinkVertically(animationSpec = tween(200)),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    tonalElevation = 4.dp,
                    shadowElevation = 8.dp
                ) {
                    if (searchResults.isEmpty()) {
                        Box(
                            modifier = Modifier.padding(32.dp).fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.search_no_result),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(searchResults, key = { it.id }) { station ->
                                StationCard(
                                    station = station,
                                    onClick = {
                                        onStationSelected(station)
                                        isSearchActive = false
                                        focusManager.clearFocus()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. 底部面板
        AnimatedVisibility(
            visible = !isSearchActive,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        if (size.height > 0) {
                            val height = with(density) { size.height.toDp().value.toInt() } + 8
                            if (showMap) bottomPanelHeightWithMargin = height
                            onBottomPanelHeightChanged?.invoke(height)
                        }
                    }
                    .padding(bottom = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (onStartJustGo != null) {
                    JustGoSlantedEdgeTab(
                        onClick = onStartJustGo,
                        modifier = Modifier.align(Alignment.End),
                    )
                }

                WeatherPanel {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TimeDurationPicker(
                            minDuration = uiState.minDuration,
                            maxDuration = uiState.maxDuration,
                            selectedDuration = uiState.selectedDuration,
                            onDurationSelected = onDurationSelected,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        DestinationList(
                            destinations = uiState.destinations,
                            selectedIndex = uiState.selectedDestinationIndex,
                            isLoading = uiState.isCalculating,
                            onDestinationSelected = onDestinationSelected,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp),
                        )
                    }
                }

                val startBtnSource = remember { MutableInteractionSource() }
                val startBtnPressed by startBtnSource.collectIsPressedAsState()
                val startBtnRadius by animateDpAsState(
                    targetValue = if (startBtnPressed) 18.dp else 30.dp,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
                    label = "selection_start_radius",
                )

                Button(
                    onClick = {
                        val selected = uiState.selectedDestination
                        if (selected != null) {
                            onStartFocus(selected)
                        }
                    },
                    interactionSource = startBtnSource,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(60.dp)
                        .then(
                            if (sharedTransitionScope != null && animatedVisibilityScope != null) {
                                with(sharedTransitionScope) {
                                    Modifier.sharedBounds(
                                        rememberSharedContentState(key = "start-journey-button"),
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds()
                                    )
                                }
                            } else {
                                Modifier
                            }
                        )
                        .pressScale(startBtnSource),
                    enabled = uiState.selectedDuration != null && uiState.selectedDestination != null,
                    shape = RoundedCornerShape(startBtnRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 4.dp,
                        pressedElevation = 1.dp,
                    )
                ) {
                    BulletTrainIcon(
                        contentDescription = null,
                        size = 24.dp,
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.home_start_journey),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

/**
 * 贴合屏幕右缘的复兴号斜角边缘弹出按钮（「说走就走」）
 *
 * - 左侧采用 18dp 前倾斜切角 + 信号金涂装斜线，右侧紧贴屏幕边缘并预留回弹溢出血边；
 * - 从首页进入路线选择时，以弹性过冲动画从屏幕右缘内部弹出。
 */
@Composable
private fun JustGoSlantedEdgeTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressOffsetDp by animateDpAsState(
        targetValue = if (isPressed) 6.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 560f),
        label = "just_go_edge_press",
    )

    // 1f = 完整藏在右边缘内部，0f = 弹出停靠态（弹簧过冲时可微幅小于 0，由右侧 22dp 溢出血边无缝承接）
    val popProgress = remember { Animatable(if (reduceMotion) 0f else 1f) }
    var measuredWidthPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            popProgress.snapTo(0f)
        } else {
            delay(170L)
            popProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.56f,
                    stiffness = 320f,
                ),
            )
        }
    }

    val slantDp = 18.dp
    val cornerRadiusDp = 10.dp
    val rightBleedDp = 22.dp
    val tabShape = remember(slantDp, cornerRadiusDp) {
        SlantedEdgeTabShape(slant = slantDp, cornerRadius = cornerRadiusDp)
    }

    val containerColor = if (isDark) Color(0xFF233227) else Color(0xFF1D2B22)
    val accentGold = RailColors.SignalYellow
    val titleColor = Color(0xFFFDFBF6)
    val subtitleColor = accentGold.copy(alpha = 0.92f)

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        shape = tabShape,
        color = containerColor,
        contentColor = titleColor,
        shadowElevation = 8.dp,
        tonalElevation = 0.dp,
        modifier = modifier
            .onSizeChanged { measuredWidthPx = it.width }
            .offset {
                val widthPx = if (measuredWidthPx > 0) measuredWidthPx.toFloat() else with(density) { 180.dp.toPx() }
                val bleedPx = with(density) { rightBleedDp.toPx() }
                val pressPx = with(density) { pressOffsetDp.toPx() }
                // 正常停靠时把 22dp 右侧出血藏在屏外，确保弹簧左冲回弹时绝不与屏幕右缘脱节
                val tx = bleedPx + popProgress.value * widthPx + pressPx
                IntOffset(tx.roundToInt(), 0)
            }
            .graphicsLayer {
                alpha = (1f - popProgress.value.coerceIn(0f, 1f) * 0.9f).coerceIn(0f, 1f)
            }
            .height(54.dp),
    ) {
        Row(
            modifier = Modifier
                .drawWithContent {
                    drawContent()
                    // 沿左侧斜切边绘制一抹信号金高铁涂装斜线
                    val slantPx = slantDp.toPx()
                    val insetPx = 7.dp.toPx()
                    val strokePx = 3.2.dp.toPx()
                    val topY = 8.dp.toPx()
                    val bottomY = size.height - 8.dp.toPx()
                    val slopeXPerY = slantPx / size.height.coerceAtLeast(1f)
                    val topX = slantPx - topY * slopeXPerY + insetPx
                    val bottomX = slantPx - bottomY * slopeXPerY + insetPx
                    drawLine(
                        color = accentGold,
                        start = Offset(topX, topY),
                        end = Offset(bottomX, bottomY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round,
                    )
                }
                .padding(start = 28.dp, end = 16.dp + rightBleedDp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Explore,
                contentDescription = null,
                tint = accentGold,
                modifier = Modifier.size(20.dp),
            )
            Column(
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(R.string.selection_just_go),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Black,
                    color = titleColor,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.selection_just_go_subtitle),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        letterSpacing = 0.6.sp,
                    ),
                    fontWeight = FontWeight.Bold,
                    color = subtitleColor,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 右侧贴边、左侧前倾斜切角（带柔润圆角拐点）的高铁边签造型。
 */
private class SlantedEdgeTabShape(
    private val slant: Dp,
    private val cornerRadius: Dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        val s = with(density) { slant.toPx() }.coerceIn(0f, w * 0.4f)
        val r = with(density) { cornerRadius.toPx() }.coerceIn(0f, minOf(h * 0.35f, w * 0.2f))
        val diagLen = hypot(s, h).coerceAtLeast(1f)
        val ux = -s / diagLen
        val uy = h / diagLen

        val path = Path().apply {
            // 顶部水平边 -> 右侧贴边直线 -> 底部水平边
            moveTo(s + r, 0f)
            lineTo(w, 0f)
            lineTo(w, h)
            lineTo(r, h)
            // 左下柔和斜角拐点
            quadraticTo(0f, h, -ux * r, h - uy * r)
            // 左侧斜切主边
            lineTo(s + ux * r, uy * r)
            // 左上柔和斜角拐点
            quadraticTo(s, 0f, s + r, 0f)
            close()
        }
        return Outline.Generic(path)
    }
}
