package com.hsr.railfocus.ui.home.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.FrequentFlyerState
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.weather.WeatherPanel
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.history.HistoryViewModel
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.rotate
import com.hsr.railfocus.ui.history.TrainSeries
import com.hsr.railfocus.ui.history.TrainTicketModel
import com.hsr.railfocus.ui.history.components.TrainTicketCard
import com.hsr.railfocus.ui.passport.PassportPocketAnchor
import com.hsr.railfocus.ui.passport.RailfanPassportOverlay
import com.hsr.railfocus.ui.passport.RailfanPassportPocketCard
import com.hsr.railfocus.ui.passport.VisitedCityStamp
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.pressScale
import com.hsr.railfocus.util.ProvinceFormatter
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random

/**
 * 「我的」内容面板 —— 随身铁路票证包（金属会员卡 · 护照记录本 · 皮质车票夹 · 专注场景管理）
 */
@Composable
fun MyJourneysContent(
    uiState: HistoryUiState,
    frequentFlyer: FrequentFlyerState = FrequentFlyerState(),
    unlockedFacts: Set<String> = emptySet(),
    onSettingsClick: () -> Unit,
    onFocusTypeSettingsClick: () -> Unit,
    onStatusFilter: (JourneyStatus?) -> Unit,
    onFocusTypeFilter: (String?) -> Unit,
    onSortOrder: (Boolean) -> Unit,
    isFullyExpanded: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    // 从已完成车票提取记录本所需的点亮省份与城市首到盖章清单
    val (litProvinces, visitedCityStamps) = remember(uiState.tickets) {
        val completed = uiState.tickets.filter { it.isCompleted }.map { it.record }
        val provinces = completed
            .asSequence()
            .flatMap { it.path.path.asSequence() }
            .map { ProvinceFormatter.format(it.province) }
            .filter { it.isNotEmpty() }
            .toSet()
        val stamps = completed
            .filter { it.endStation.city.isNotBlank() }
            .groupBy { it.endStation.city.trim() }
            .map { (city, cityRecords) ->
                val firstRecord = cityRecords.minBy { it.completedAt ?: it.createdAt }
                VisitedCityStamp(
                    city = city,
                    province = ProvinceFormatter.format(firstRecord.endStation.province, city),
                    firstArrivalTimeMillis = firstRecord.completedAt ?: firstRecord.createdAt,
                    visitCount = cityRecords.size,
                    firstStationName = firstRecord.endStation.name,
                )
            }
            .sortedBy { it.firstArrivalTimeMillis }
        provinces to stamps
    }

    // 护照记录本抽出状态
    var showPassport by remember { mutableStateOf(false) }
    var hideEmbeddedPassport by remember { mutableStateOf(false) }
    var passportAnchor by remember { mutableStateOf<PassportPocketAnchor?>(null) }

    // 车票夹一镜到底展开/回收状态
    var isHolderExpanded by remember { mutableStateOf(false) }
    var isDeckMounted by remember { mutableStateOf(false) }
    var isAnimatingHolder by remember { mutableStateOf(false) }
    val deckExpandAnim = remember { Animatable(0f) }
    val listState = rememberLazyListState()
    val shelfScrollState = rememberScrollState()

    // 精准追踪车票夹在视口中的实时 Y 坐标，确保无论滚动到哪都能从原位一镜到底展开与收回
    val viewportTopInRoot = remember { mutableFloatStateOf(0f) }
    val holderSlotTopInRoot = remember { mutableFloatStateOf(0f) }
    val anchorTopInViewportPx = remember { mutableFloatStateOf(0f) }

    fun expandHolderSmoothly() {
        if (isHolderExpanded || isAnimatingHolder || uiState.tickets.isEmpty()) return
        isAnimatingHolder = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val liveTop = (holderSlotTopInRoot.floatValue - viewportTopInRoot.floatValue).coerceAtLeast(0f)
        anchorTopInViewportPx.floatValue = liveTop
        isDeckMounted = true
        isHolderExpanded = true
        scope.launch {
            if (reduceMotion) {
                deckExpandAnim.snapTo(1f)
            } else {
                deckExpandAnim.snapTo(0f)
                deckExpandAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 340f),
                )
            }
            isAnimatingHolder = false
        }
    }

    fun collapseHolderSmoothly() {
        if (!isHolderExpanded || isAnimatingHolder) return
        isAnimatingHolder = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.animateScrollToItem(0)
            }
            isHolderExpanded = false
            if (reduceMotion) {
                deckExpandAnim.snapTo(0f)
            } else {
                deckExpandAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                )
            }
            isDeckMounted = false
            isAnimatingHolder = false
        }
    }

    BackHandler(enabled = isHolderExpanded) {
        collapseHolderSmoothly()
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 头部：「我的」醒目标题 + 右上角设置按钮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.home_my_journeys),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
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
                ),
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.home_settings),
                )
            }
        }

        // 筛选栏：仅在车票夹展开阅读全部车票时平滑出现，附带「收起」快捷入口
        AnimatedVisibility(
            visible = !uiState.isEmpty && isHolderExpanded,
            enter = fadeIn(tween(220)) + expandVertically(spring(dampingRatio = 0.80f, stiffness = 400f)),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(190)),
        ) {
            FilterBar(
                selectedStatus = uiState.selectedStatus,
                selectedFocusType = uiState.selectedFocusType,
                availableFocusTypes = uiState.availableFocusTypes,
                isSortedByDateDesc = uiState.isSortedByDateDesc,
                onCollapseHolder = { collapseHolderSmoothly() },
                onStatusFilter = onStatusFilter,
                onFocusTypeFilter = onFocusTypeFilter,
                onSortOrder = onSortOrder,
            )
        }

        // 主内容视口：底层为可滚动的「卡 · 本 · 票 · 场景」随身票证架，展开车票夹时一镜到底全视口铺开
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { coords ->
                    viewportTopInRoot.floatValue = coords.positionInRoot().y
                },
        ) {
            // 1. 随身铁路票证架（金属会员卡 -> 护照记录本 -> 皮质车票夹 -> 轻量专注场景管理）
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(shelfScrollState, enabled = !isDeckMounted)
                    .padding(horizontal = 16.dp)
                    .graphicsLayer {
                        val t = deckExpandAnim.value.coerceIn(0f, 1f)
                        alpha = (1f - t * 2.2f).coerceIn(0f, 1f)
                        val s = lerpF(1f, 0.965f, t)
                        scaleX = s
                        scaleY = s
                    },
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Spacer(modifier = Modifier.height(2.dp))

                // 1) 专注场景管理：置顶最显眼入口
                FocusManagementCard(
                    onClick = onFocusTypeSettingsClick,
                    modifier = Modifier.fillMaxWidth(),
                )

                // 2) 金属常客会员卡
                FrequentFlyerCard(
                    flyerState = frequentFlyer,
                    modifier = Modifier.fillMaxWidth(),
                )

                // 3) 硬壳金属压条「车票夹」（位于记录本之前，点击一镜到底展开全部车票）
                if (uiState.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (uiState.isEmpty) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        EmptyJourneysState(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp, horizontal = 20.dp),
                        )
                    }
                } else {
                    TicketHolderSlot(
                        tickets = uiState.tickets,
                        hiddenForTransition = isDeckMounted,
                        onPositionedInRoot = { topY -> holderSlotTopInRoot.floatValue = topY },
                        onClick = { expandHolderSmoothly() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // 4) 暖栗鞍革斜切「记录本」
                RailfanPassportPocketCard(
                    litProvinceCount = litProvinces.size,
                    cityStampCount = visitedCityStamps.size,
                    isPulledOut = hideEmbeddedPassport,
                    onAnchorChanged = { if (passportAnchor != it) passportAnchor = it },
                    onClick = { showPassport = true },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .height(20.dp),
                )
            }

            // 2. 一镜到底展开态车票层（从车票夹原位顺滑展开至占满视口，收回时原路归位并卸载）
            if (isDeckMounted) {
                if (isHolderExpanded && !isAnimatingHolder && uiState.filteredTickets.isEmpty()) {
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
                    TicketHolderDeck(
                        tickets = if (isHolderExpanded) uiState.filteredTickets else uiState.tickets,
                        totalTicketCount = uiState.tickets.size,
                        isExpanded = isHolderExpanded,
                        expandState = deckExpandAnim.asState(),
                        holderStartTopPx = anchorTopInViewportPx.floatValue,
                        listState = listState,
                        onExpand = { expandHolderSmoothly() },
                        onCollapse = { collapseHolderSmoothly() },
                    )
                }
            }
        }
    }

    if (showPassport) {
        RailfanPassportOverlay(
            litProvinces = litProvinces,
            cityStamps = visitedCityStamps,
            unlockedFacts = unlockedFacts,
            pocketAnchor = passportAnchor,
            onOverlayReady = { hideEmbeddedPassport = true },
            onDismiss = {
                hideEmbeddedPassport = false
                showPassport = false
            },
        )
    }
}

/**
 * 计算车票夹内前 3 张实票的纵向起始位置（车票越多，整体排布更紧凑厚实，给后方多层厚叠票边留出纵深空间）。
 */
private fun collapsedTicketLocalTopDp(index: Int, totalCount: Int): androidx.compose.ui.unit.Dp {
    val previewCount = minOf(3, totalCount)
    val hasThickBackStack = totalCount > 3
    return when {
        previewCount <= 1 -> 34.dp
        previewCount == 2 -> if (index == 0) 46.dp else 16.dp
        !hasThickBackStack -> when (index) {
            0 -> 52.dp
            1 -> 30.dp
            else -> 8.dp
        }
        else -> when (index) {
            0 -> 66.dp
            1 -> 50.dp
            2 -> 36.dp
            else -> 144.dp
        }
    }
}

/**
 * 绘制第 4 张及以后（最多额外显示 9 层，共 12 层厚叠感）的车票顶部厚叠纸边：
 * 单次 Canvas 零重组绘制，按每张车票真实车型（G/D/C/动卧）着色并带微妙随机倾角与纸缘高光，
 * 让车票数量多起来后呈现「厚厚一沓塞满票夹」的实体收藏满足感。
 */
@Composable
private fun TicketBackStackLayers(
    tickets: List<TrainTicketModel>,
    modifier: Modifier = Modifier,
) {
    if (tickets.size <= 3) return
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val backTickets = remember(tickets) { tickets.drop(3).take(9) }

    Canvas(modifier = modifier) {
        val count = backTickets.size
        if (count == 0) return@Canvas
        val w = size.width
        val cardCorner = 22.dp.toPx()
        // 从最靠后的顶边（10.dp）一直向下排到第 3 张实票后方（34.dp）
        val minTop = 10.dp.toPx()
        val maxTop = 33.dp.toPx()

        for (i in (count - 1) downTo 0) {
            val ticket = backTickets[i]
            // i = 0 紧贴第 3 张实票背后（最低最宽），i = count-1 在最里层（最高略窄）
            val depthFrac = if (count == 1) 0.5f else i.toFloat() / (count - 1).toFloat()
            val topY = lerpF(maxTop, minTop, depthFrac)
            val widthFrac = lerpF(0.82f, 0.72f, depthFrac)
            val cardW = w * widthFrac
            val cardLeft = (w - cardW) * 0.5f
            val cardH = 128.dp.toPx()

            val rng = Random(ticket.record.id.hashCode() * 17 + i * 131)
            val tiltDeg = (rng.nextFloat() * 4.4f) - 2.2f
            val jitterX = (rng.nextFloat() * 6f - 3f).dp.toPx()

            val baseColor = when (ticket.trainSeries) {
                TrainSeries.C_SERIES -> if (isDark) Color(0xFF162822) else Color(0xFFF4FAF6)
                TrainSeries.D_SERIES -> if (isDark) Color(0xFF162331) else Color(0xFFF1F7FD)
                TrainSeries.G_SERIES -> if (isDark) Color(0xFF281F17) else Color(0xFFFFFBF0)
                TrainSeries.SLEEPER -> Color(0xFF141C34)
            }
            val borderColor = when (ticket.trainSeries) {
                TrainSeries.C_SERIES -> if (isDark) Color(0xFF335447) else Color(0xFFC8E6DE)
                TrainSeries.D_SERIES -> if (isDark) Color(0xFF2D4863) else Color(0xFFBBDEFB)
                TrainSeries.G_SERIES -> if (isDark) Color(0xFF54412F) else Color(0xFFE6DAC1)
                TrainSeries.SLEEPER -> Color(0xFF334475)
            }
            val layerAlpha = lerpF(0.92f, 0.62f, depthFrac)

            rotate(degrees = tiltDeg, pivot = Offset(w * 0.5f, topY)) {
                // 层间微投影（衬出每张纸票的独立厚度）
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.28f * layerAlpha),
                    topLeft = Offset(cardLeft + jitterX, topY - 1.5.dp.toPx()),
                    size = Size(cardW, cardH),
                    cornerRadius = CornerRadius(cardCorner),
                )
                // 纸票本体边缘
                drawRoundRect(
                    color = baseColor.copy(alpha = layerAlpha),
                    topLeft = Offset(cardLeft + jitterX, topY),
                    size = Size(cardW, cardH),
                    cornerRadius = CornerRadius(cardCorner),
                )
                // 纸票顶边切口高光描边（真实厚叠纸张的关键质感）
                drawRoundRect(
                    color = borderColor.copy(alpha = (layerAlpha * 0.95f).coerceAtMost(1f)),
                    topLeft = Offset(cardLeft + jitterX, topY),
                    size = Size(cardW, cardH),
                    cornerRadius = CornerRadius(cardCorner),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }
    }
}

/**
 * 随身票证架上的静态皮质车票夹占位（与展开态 `TicketHolderDeck` t=0 帧几何完全一致，一镜到底无缝接管）。
 */
@Composable
private fun TicketHolderSlot(
    tickets: List<TrainTicketModel>,
    hiddenForTransition: Boolean,
    onPositionedInRoot: (Float) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val previewTickets = remember(tickets) { tickets.take(3) }
    val previewCount = previewTickets.size
    val totalCount = tickets.size

    Box(
        modifier = modifier
            .height(276.dp)
            .onGloballyPositioned { coords ->
                onPositionedInRoot(coords.positionInRoot().y)
            }
            .graphicsLayer { alpha = if (hiddenForTransition) 0f else 1f }
            .pressScale(interactionSource, pressedScale = 0.985f)
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF0E1A15))
            .clickable(
                enabled = !hiddenForTransition,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        // 3D 深邃硬质票匣内腔（顶部阴影倒角 + 左右侧壁反光，营造车票深插在硬壳票夹里的立体景深）
        TicketHolderBackCavity(modifier = Modifier.fillMaxSize())

        // 当车票超过 3 张时，在后方叠加多层真实车型配色的厚叠票边（最多 12 层厚厚实感）
        TicketBackStackLayers(
            tickets = tickets,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(2f),
        )

        // 最新 3 张真实车票错落插在最前方，最新一张（index = 0）最靠前探出袋口
        for (index in (previewCount - 1) downTo 0) {
            val ticket = previewTickets[index]
            val topDp = collapsedTicketLocalTopDp(index, totalCount)
            val scale = when (previewCount) {
                1 -> 0.92f
                2 -> if (index == 0) 0.93f else 0.87f
                else -> when (index) {
                    0 -> 0.94f
                    1 -> 0.89f
                    else -> 0.84f
                }
            }
            val tilt = when (previewCount) {
                1 -> -0.6f
                2 -> if (index == 0) -0.6f else 1.5f
                else -> when (index) {
                    0 -> -0.6f
                    1 -> 1.5f
                    else -> -1.9f
                }
            }
            val cardAlpha = when (index) {
                0 -> 1f
                1 -> 0.95f
                else -> 0.88f
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topDp)
                    .fillMaxWidth()
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        scaleX = scale
                        scaleY = scale
                        rotationZ = tilt
                        alpha = cardAlpha
                    }
                    .zIndex((10 - index).toFloat()),
            ) {
                TrainTicketCard(
                    ticket = ticket,
                    onClick = onClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 前景立体金属压条铁路票夹（与上方暖棕鞍革斜切记录本截然不同的硬壳铆钉工业风格）
        TicketHolderPouchVisual(
            totalTicketCount = tickets.size,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(128.dp)
                .zIndex(20f),
        )
    }
}

@Composable
private fun FilterBar(
    selectedStatus: JourneyStatus?,
    selectedFocusType: String?,
    availableFocusTypes: List<String>,
    isSortedByDateDesc: Boolean,
    onCollapseHolder: () -> Unit,
    onStatusFilter: (JourneyStatus?) -> Unit,
    onFocusTypeFilter: (String?) -> Unit,
    onSortOrder: (Boolean) -> Unit,
) {
    var statusMenuExpanded by remember { mutableStateOf(false) }
    var focusTypeMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item {
            val collapseSource = remember { MutableInteractionSource() }
            Surface(
                onClick = onCollapseHolder,
                interactionSource = collapseSource,
                modifier = Modifier.pressScale(collapseSource),
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = CircleShape,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.history_ticket_holder_collapse),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        item {
            Box {
                FilterChip(
                    label = stringResource(R.string.history_filter_status),
                    selected = selectedStatus != null,
                    onClick = { statusMenuExpanded = true },
                    value = when (selectedStatus) {
                        JourneyStatus.COMPLETED -> stringResource(R.string.history_status_completed)
                        JourneyStatus.CANCELLED -> stringResource(R.string.history_status_cancelled)
                        else -> null
                    },
                )
                DropdownMenu(
                    expanded = statusMenuExpanded,
                    onDismissRequest = { statusMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_filter_all_status)) },
                        onClick = { onStatusFilter(null); statusMenuExpanded = false },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_status_completed)) },
                        onClick = { onStatusFilter(JourneyStatus.COMPLETED); statusMenuExpanded = false },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_status_cancelled)) },
                        onClick = { onStatusFilter(JourneyStatus.CANCELLED); statusMenuExpanded = false },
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
                    value = selectedFocusType,
                )
                DropdownMenu(
                    expanded = focusTypeMenuExpanded,
                    onDismissRequest = { focusTypeMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_filter_all_scenes)) },
                        onClick = { onFocusTypeFilter(null); focusTypeMenuExpanded = false },
                    )
                    availableFocusTypes.forEach { type ->
                        DropdownMenuItem(
                            text = { Text(type) },
                            onClick = { onFocusTypeFilter(type); focusTypeMenuExpanded = false },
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
                    value = if (isSortedByDateDesc) stringResource(R.string.history_sort_latest) else stringResource(R.string.history_sort_earliest),
                )
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_sort_latest_first)) },
                        onClick = { onSortOrder(true); sortMenuExpanded = false },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_sort_earliest_first)) },
                        onClick = { onSortOrder(false); sortMenuExpanded = false },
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
    onClick: () -> Unit,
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
        shadowElevation = if (selected) 2.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = value ?: label,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

private fun lerpF(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

/**
 * 一镜到底「车票夹 ↔ 全视口紧凑堆叠车票列表」（零重组 60~120fps）：
 * - 从随身架中车票夹的实时 `holderStartTopPx` 原位顺滑展开至占满整个视口；
 * - 最新车票始终置最前，展开后车票微随机错落堆叠，皮质车票夹紧贴全部车票最末尾且车票永不穿透；
 * - 点击末尾车票夹 / 收起 / 返回键时原路一镜到底收回随身架原位。
 */
@Composable
private fun TicketHolderDeck(
    tickets: List<TrainTicketModel>,
    totalTicketCount: Int,
    isExpanded: Boolean,
    expandState: State<Float>,
    holderStartTopPx: Float,
    listState: LazyListState,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var liftedTicketId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(isExpanded) {
        if (!isExpanded) liftedTicketId = null
    }

    val measuredTicketHeightPx = remember { mutableFloatStateOf(with(density) { 236.dp.toPx() }) }
    val containerHeightPx = remember { mutableFloatStateOf(with(density) { 640.dp.toPx() }) }

    val holderHeightPx = with(density) { 276.dp.toPx() }
    val pouchHeightDp = 128.dp
    val pouchHeightPx = with(density) { pouchHeightDp.toPx() }
    val holderPouchTopPx = holderStartTopPx + holderHeightPx - pouchHeightPx
    val navBarBottomDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val pouchClipShape = remember { RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp) }
    val overlapPx = with(density) { 38.dp.toPx() }
    val listTopPadPx = with(density) { 16.dp.toPx() }
    val minStepPx = with(density) { 120.dp.toPx() }
    val pouchFooterNudgePx = with(density) { 14.dp.toPx() }
    val offscreenPouchExtraPx = with(density) { 48.dp.toPx() }

    val previewCount = minOf(3, tickets.size)
    val holderPressSource = remember { MutableInteractionSource() }

    fun computeCurrentPouchTopPx(t: Float): Float {
        val footerInfo = listState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == "ticket_holder_footer_anchor" }
        val expandedPouchY = if (footerInfo != null) {
            footerInfo.offset.toFloat() + pouchFooterNudgePx
        } else {
            containerHeightPx.floatValue + offscreenPouchExtraPx
        }
        return lerpF(holderPouchTopPx, expandedPouchY, t)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val h = coords.size.height.toFloat()
                if (h > 100f && abs(h - containerHeightPx.floatValue) > 2f) {
                    containerHeightPx.floatValue = h
                }
            },
    ) {
        // 1. 底层硬质票匣背板、3D 凹槽及后方厚叠票边（收起/起始帧与静态卡位严丝合缝，展开时平滑隐去）
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(276.dp)
                .graphicsLayer {
                    val t = expandState.value.coerceIn(0f, 1f)
                    translationY = holderStartTopPx
                    alpha = (1f - t * 2.2f).coerceIn(0f, 1f)
                }
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF0E1A15))
                .zIndex(0f),
        ) {
            TicketHolderBackCavity(modifier = Modifier.fillMaxSize())
            TicketBackStackLayers(
                tickets = tickets,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 2. 唯一车票层：底边实时以当前帧皮质车票夹下沿做 GPU clipRect 裁剪，杜绝任何穿透
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(5f)
                .drawWithContent {
                    val t = expandState.value.coerceIn(0f, 1f)
                    val pouchTop = computeCurrentPouchTopPx(t)
                    val clipBottom = (pouchTop + pouchHeightPx - 6.dp.toPx()).coerceIn(0f, size.height)
                    clipRect(left = 0f, top = 0f, right = size.width, bottom = clipBottom) {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            LazyColumn(
                state = listState,
                userScrollEnabled = isExpanded,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 16.dp,
                    bottom = 28.dp + navBarBottomDp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy((-38).dp),
            ) {
                itemsIndexed(
                    items = tickets,
                    key = { _, ticket -> ticket.record.id },
                ) { index, ticket ->
                    val isLifted = isExpanded && liftedTicketId == ticket.record.id
                    val cardInteractionSource = remember { MutableInteractionSource() }

                    val (expandedRotation, expandedOffsetXDp, expandedJitterYDp) = remember(ticket.record.id) {
                        val rng = Random(ticket.record.id.hashCode() * 31 + 0x5f3759df)
                        val rawRot = (rng.nextFloat() * 5.2f) - 2.6f
                        val rot = if (abs(rawRot) < 0.45f) {
                            if (rawRot >= 0f) 0.75f else -0.75f
                        } else {
                            rawRot
                        }
                        val offsetX = (rng.nextFloat() * 10f) - 5f
                        val jitterY = (rng.nextFloat() * 7f) - 3f
                        Triple(rot, offsetX, jitterY)
                    }

                    val collapsedLocalTopDp = collapsedTicketLocalTopDp(index, tickets.size)
                    val collapsedScale = when (previewCount) {
                        1 -> 0.92f
                        2 -> if (index == 0) 0.93f else 0.87f
                        else -> when (index) {
                            0 -> 0.94f
                            1 -> 0.89f
                            2 -> 0.84f
                            else -> 0.85f
                        }
                    }
                    val collapsedTilt = when (previewCount) {
                        1 -> -0.6f
                        2 -> if (index == 0) -0.6f else 1.5f
                        else -> when (index) {
                            0 -> -0.6f
                            1 -> 1.5f
                            2 -> -1.9f
                            else -> 0f
                        }
                    }
                    val collapsedAlpha = when {
                        index < previewCount -> when (index) {
                            0 -> 1f
                            1 -> 0.95f
                            else -> 0.88f
                        }
                        else -> 0f
                    }

                    val collapsedTopPx = holderStartTopPx + with(density) { collapsedLocalTopDp.toPx() }
                    val expandedOffsetXPx = with(density) { expandedOffsetXDp.dp.toPx() }
                    val expandedJitterYPx = with(density) { expandedJitterYDp.dp.toPx() }

                    val liftedRotState = animateFloatAsState(
                        targetValue = if (isLifted) 0f else expandedRotation,
                        animationSpec = Motion.expressiveSpatial,
                        label = "ticket_rotation",
                    )
                    val liftedScaleState = animateFloatAsState(
                        targetValue = if (isLifted) 1.035f else 1f,
                        animationSpec = Motion.expressiveSpatial,
                        label = "ticket_scale",
                    )
                    val liftedOffsetState = animateDpAsState(
                        targetValue = if (isLifted) (-14).dp else 0.dp,
                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 500f),
                        label = "ticket_lift",
                    )
                    val liftedOffsetXState = animateFloatAsState(
                        targetValue = if (isLifted) 0f else expandedOffsetXPx,
                        animationSpec = Motion.expressiveSpatial,
                        label = "ticket_offset_x",
                    )

                    TrainTicketCard(
                        ticket = ticket,
                        interactionSource = cardInteractionSource,
                        onClick = {
                            if (!isExpanded) {
                                onExpand()
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                liftedTicketId = if (isLifted) null else ticket.record.id
                            }
                        },
                        modifier = Modifier
                            .then(
                                if (index == 0) {
                                    Modifier.onGloballyPositioned { coords ->
                                        val h = coords.size.height.toFloat()
                                        if (h > 100f && abs(h - measuredTicketHeightPx.floatValue) > 2f) {
                                            measuredTicketHeightPx.floatValue = h
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .pressScale(cardInteractionSource, pressedScale = 0.975f)
                            .graphicsLayer {
                                val t = expandState.value.coerceIn(0f, 1f)
                                val stepY = (measuredTicketHeightPx.floatValue - overlapPx).coerceAtLeast(minStepPx)
                                val naturalTopPx = listTopPadPx + index * stepY
                                val collapseDeltaY = collapsedTopPx - naturalTopPx

                                transformOrigin = TransformOrigin(0.5f, 0f)
                                val baseScale = lerpF(collapsedScale, liftedScaleState.value, t)
                                scaleX = baseScale
                                scaleY = baseScale
                                rotationZ = lerpF(collapsedTilt, liftedRotState.value, t)
                                translationX = liftedOffsetXState.value * t
                                translationY = collapseDeltaY * (1f - t) + (expandedJitterYPx + liftedOffsetState.value.toPx()) * t
                                alpha = if (index < previewCount) {
                                    lerpF(collapsedAlpha, 1f, t)
                                } else {
                                    ((t - 0.14f) / 0.40f).coerceIn(0f, 1f)
                                }
                            }
                            .zIndex(if (isLifted) 2000f else (1000 - index).toFloat()),
                    )
                }

                // 末尾锚点：展开后皮质车票夹直接精准贴合在全部车票最末尾
                item(key = "ticket_holder_footer_anchor") {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(pouchHeightDp + 16.dp),
                    )
                }
            }
        }

        // 3. 前景铁路墨绿皮质车票夹（一镜到底从原位跟随至全部车票最末尾，点一下平滑收回）
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(pouchHeightDp)
                .zIndex(2500f)
                .graphicsLayer {
                    val t = expandState.value.coerceIn(0f, 1f)
                    translationY = computeCurrentPouchTopPx(t)
                    shadowElevation = lerpF(4.dp.toPx(), 10.dp.toPx(), t)
                    shape = pouchClipShape
                    clip = true
                }
                .pressScale(holderPressSource, pressedScale = 0.985f)
                .clickable(
                    interactionSource = holderPressSource,
                    indication = null,
                    onClick = {
                        if (isExpanded) onCollapse() else onExpand()
                    },
                ),
        ) {
            TicketHolderPouchVisual(
                totalTicketCount = totalTicketCount,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 硬质票匣深凹 3D 内腔（顶沿内阴影 + 金属边微反光，衬托插入其中的多层车票立体纵深）。
 */
@Composable
private fun TicketHolderBackCavity(
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        // 外框暗绿金属底
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF1A2E25), Color(0xFF101F19), Color(0xFF0A1410)),
            ),
        )
        // 外框顶部微弱受光边
        drawLine(
            color = Color(0xFF7CA692).copy(alpha = 0.25f),
            start = Offset(24.dp.toPx(), 1.dp.toPx()),
            end = Offset(size.width - 24.dp.toPx(), 1.dp.toPx()),
            strokeWidth = 1.2.dp.toPx(),
        )
        // 深凹票槽内壁
        val padH = 12.dp.toPx()
        val padTop = 10.dp.toPx()
        val cavityW = size.width - padH * 2f
        val cavityH = 164.dp.toPx()
        val corner = 20.dp.toPx()
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF060C09), Color(0xFF0D1712)),
                startY = padTop,
                endY = padTop + cavityH,
            ),
            topLeft = Offset(padH, padTop),
            size = Size(cavityW, cavityH),
            cornerRadius = CornerRadius(corner),
        )
        // 内壁顶部深度环境遮蔽阴影
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Black.copy(alpha = 0.68f), Color.Transparent),
                startY = padTop,
                endY = padTop + 20.dp.toPx(),
            ),
            topLeft = Offset(padH, padTop),
            size = Size(cavityW, 22.dp.toPx()),
            cornerRadius = CornerRadius(corner),
        )
        drawRoundRect(
            color = Color(0xFF3E6150).copy(alpha = 0.35f),
            topLeft = Offset(padH, padTop),
            size = Size(cavityW, cavityH),
            cornerRadius = CornerRadius(corner),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

/**
 * 复用的复古铁道「黄铜压条硬壳车票夹」前景（平直拉丝黄铜顶轨 + 中央立式拉扣 + 双端球面铆钉 + 3D 肋纹壳体）：
 * 与上方暖棕鞍革斜切「记录本」截然不同，呈现扎实立体的工业铁路检票匣质感。
 */
@Composable
private fun TicketHolderPouchVisual(
    totalTicketCount: Int,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val railTopY = 14.dp.toPx()
            val railHeight = 11.dp.toPx()
            val bodyTopY = railTopY + railHeight

            // 1. 金属压条上方投射在车票表面的强烈 3D 阴影
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.56f)),
                    startY = 0f,
                    endY = railTopY + 2.dp.toPx(),
                ),
                size = Size(w, railTopY + 2.dp.toPx()),
            )

            // 2. 深墨绿硬壳立体机身（斜向受光渐变 + 细密竖向工业筋纹）
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF284839),
                        Color(0xFF1A3327),
                        Color(0xFF10221A),
                        Color(0xFF0A1711),
                    ),
                    start = Offset(0f, bodyTopY),
                    end = Offset(w, h),
                ),
                topLeft = Offset(0f, bodyTopY),
                size = Size(w, h - bodyTopY),
            )
            // 细微纵向拉丝/压筋质感（低对比度不喧宾夺主）
            val ribStep = 8.dp.toPx()
            var rx = ribStep
            while (rx < w - ribStep) {
                drawLine(
                    color = Color.White.copy(alpha = 0.025f),
                    start = Offset(rx, bodyTopY + 6.dp.toPx()),
                    end = Offset(rx, h - 8.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
                rx += ribStep
            }
            // 金属压条下方投在墨绿机身上的深邃接触阴影
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
                    startY = bodyTopY,
                    endY = bodyTopY + 14.dp.toPx(),
                ),
                topLeft = Offset(0f, bodyTopY),
                size = Size(w, 14.dp.toPx()),
            )

            // 3. 贯穿顶沿的 3D 拉丝黄铜金属包边压条（多段高光模拟真实圆柱金属折光）
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFF2CB),
                        Color(0xFFE0B866),
                        Color(0xFFA67B2E),
                        Color(0xFF5D4014),
                    ),
                    startY = railTopY,
                    endY = bodyTopY,
                ),
                topLeft = Offset(0f, railTopY),
                size = Size(w, railHeight),
            )
            // 顶沿锐利金属高光线
            drawLine(
                color = Color(0xFFFFFAE6).copy(alpha = 0.85f),
                start = Offset(0f, railTopY + 0.8.dp.toPx()),
                end = Offset(w, railTopY + 0.8.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )

            // 4. 中央立体黄铜卡扣提手（像真铁道票夹上的金属推扣）
            val gripW = 46.dp.toPx()
            val gripH = 15.dp.toPx()
            val gripLeft = (w - gripW) * 0.5f
            val gripTop = railTopY - 2.dp.toPx()
            // 卡扣阴影
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.48f),
                topLeft = Offset(gripLeft, gripTop + 3.dp.toPx()),
                size = Size(gripW, gripH),
                cornerRadius = CornerRadius(6.dp.toPx()),
            )
            // 卡扣金属立体块
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFF4D2),
                        Color(0xFFE5BC6C),
                        Color(0xFF9C7228),
                    ),
                    startY = gripTop,
                    endY = gripTop + gripH,
                ),
                topLeft = Offset(gripLeft, gripTop),
                size = Size(gripW, gripH),
                cornerRadius = CornerRadius(5.dp.toPx()),
            )
            // 卡扣上三道防滑防指纹细刻槽
            val grooveY = gripTop + gripH * 0.5f
            for (g in -1..1) {
                val gx = w * 0.5f + g * 7.dp.toPx()
                drawLine(
                    color = Color(0xFF5D4014).copy(alpha = 0.7f),
                    start = Offset(gx, grooveY - 3.dp.toPx()),
                    end = Offset(gx, grooveY + 3.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx(),
                )
            }

            // 5. 压条左右双端 3D 球面黄铜铆钉
            val rivetR = 3.6.dp.toPx()
            val rivetY = railTopY + railHeight * 0.5f
            listOf(20.dp.toPx(), w - 20.dp.toPx()).forEach { rivetX ->
                drawCircle(
                    color = Color(0xFF3E290A),
                    radius = rivetR + 0.8.dp.toPx(),
                    center = Offset(rivetX, rivetY + 0.6.dp.toPx()),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFF7DC), Color(0xFFD6A84E), Color(0xFF704E18)),
                        center = Offset(rivetX - rivetR * 0.3f, rivetY - rivetR * 0.3f),
                        radius = rivetR * 1.4f,
                    ),
                    radius = rivetR,
                    center = Offset(rivetX, rivetY),
                )
            }

            // 6. 底部立体反光倒角线
            drawLine(
                color = Color(0xFF6B9982).copy(alpha = 0.22f),
                start = Offset(20.dp.toPx(), h - 1.dp.toPx()),
                end = Offset(w - 20.dp.toPx(), h - 1.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.history_ticket_holder_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFF6EFE0),
                    letterSpacing = 1.sp,
                )
                Text(
                    text = stringResource(R.string.history_ticket_holder_count, totalTicketCount),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = Color(0xFFE5C682).copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // 右下角 3D 凹陷金属徽章圆牌
            Surface(
                modifier = Modifier.size(38.dp),
                shape = CircleShape,
                color = Color(0xFF0C1A14),
                border = BorderStroke(1.2.dp, Color(0xFFE0BA6C).copy(alpha = 0.55f)),
                shadowElevation = 2.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    BulletTrainIcon(
                        contentDescription = null,
                        size = 20.dp,
                        tint = Color(0xFFE8C87D),
                    )
                }
            }
        }
    }
}

/**
 * 「我的」底部弹出面板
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
    val frequentFlyer by viewModel.frequentFlyerState.collectAsStateWithLifecycle()
    val unlockedFacts by viewModel.unlockedCityFacts.collectAsStateWithLifecycle()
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
        WeatherPanel {
            MyJourneysContent(
                uiState = uiState,
                frequentFlyer = frequentFlyer,
                unlockedFacts = unlockedFacts,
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
}

/**
 * 醒目主色调「专注场景管理」卡片：置顶在「我的」面板最前方，便于随时编辑专注场景与通知过滤。
 */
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
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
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
        BulletTrainIcon(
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
