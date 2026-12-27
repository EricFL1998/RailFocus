package com.hsr.railfocus.ui.timeselection.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.weather.MapWeatherLayer
import com.hsr.railfocus.ui.components.weather.WeatherPanel
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railPress
import com.hsr.railfocus.ui.timeselection.TimeSelectionUiState
import org.maplibre.android.geometry.LatLng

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
    val reduceMotion = LocalReduceMotion.current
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
                .imePadding()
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
                        if (reduceMotion) {
                            (EnterTransition.None togetherWith ExitTransition.None).using(null)
                        } else {
                            (fadeIn(tween(160)) + expandHorizontally(
                                expandFrom = Alignment.End,
                                animationSpec = spring(stiffness = 520f, dampingRatio = 0.85f),
                            )) togetherWith (fadeOut(tween(120)) + shrinkHorizontally(
                                shrinkTowards = Alignment.End,
                                animationSpec = tween(180),
                            ))
                        }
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
                            shape = RailSmoothShape(28.dp),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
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
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                tonalElevation = 3.dp,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .size(50.dp)
                                    .railPress(searchBtnSource, CircleShape)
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
                enter = if (reduceMotion) EnterTransition.None else fadeIn() + expandVertically(),
                exit = if (reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically(),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                    shape = RailSmoothShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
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
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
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
            enter = if (reduceMotion) EnterTransition.None else slideInVertically { it } + fadeIn(),
            exit = if (reduceMotion) ExitTransition.None else slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .statusBarsPadding()
                .padding(top = 84.dp)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        if (size.height > 0) {
                            val height = with(density) { size.height.toDp().value.toInt() } + 8
                            if (showMap) bottomPanelHeightWithMargin = height
                            onBottomPanelHeightChanged?.invoke(height)
                        }
                    }
                    .padding(bottom = 16.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 横向刻度和车站共用一张实色面板。短屏或大字时仅滚动选择区，主操作常驻。
                Surface(
                    modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                    shape = RailSmoothShape(32.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shadowElevation = 2.dp,
                ) {
                    WeatherPanel {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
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
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                val startBtnSource = remember { MutableInteractionSource() }
                val startBtnPressed by startBtnSource.collectIsPressedAsState()
                val startBtnRadius by animateDpAsState(
                    targetValue = if (startBtnPressed && !reduceMotion) 20.dp else 30.dp,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
                    label = "selection_start_radius",
                )

                val startShape = RailSmoothShape(startBtnRadius)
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
                        .heightIn(min = 60.dp)
                        .then(
                            if (!reduceMotion && sharedTransitionScope != null && animatedVisibilityScope != null) {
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
                        .railPress(startBtnSource, startShape),
                    enabled = uiState.selectedDuration != null && uiState.selectedDestination != null,
                    shape = startShape,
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
                        tint = LocalContentColor.current,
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
