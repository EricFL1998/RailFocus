package com.hsr.railfocus.ui.home.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.FrequentFlyerState
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.ui.account.UserAvatarButton
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.PocketFront
import com.hsr.railfocus.ui.components.PocketLining
import com.hsr.railfocus.ui.components.PocketStyle
import com.hsr.railfocus.ui.components.rememberOpeningItems
import com.hsr.railfocus.ui.components.rememberPocketPress
import com.hsr.railfocus.ui.components.weather.WeatherPanel
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.history.HistoryViewModel
import com.hsr.railfocus.ui.history.TrainTicketModel
import com.hsr.railfocus.ui.history.components.TrainTicketCard
import com.hsr.railfocus.ui.history.components.TrainTicketHeader
import com.hsr.railfocus.ui.history.components.TrainTicketShape
import com.hsr.railfocus.ui.navigation.LocalMyPageActions
import com.hsr.railfocus.ui.navigation.MyPageActions
import com.hsr.railfocus.ui.navigation.MyPageEntry
import com.hsr.railfocus.ui.navigation.MyPanelPages
import com.hsr.railfocus.ui.passport.PassportPocketAnchor
import com.hsr.railfocus.ui.passport.RailfanPassportOverlay
import com.hsr.railfocus.ui.passport.RailfanPassportPocketCard
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railPress
import com.hsr.railfocus.ui.theme.railPressShape
import kotlinx.coroutines.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

// 保存布局引用，点击时才换算到屏幕坐标，拖动抽屉时不逐帧写入状态。
private fun LayoutCoordinates?.buttonBounds(): Rect =
    if (this != null && isAttached) Rect(positionOnScreen(), size.toSize()) else Rect.Zero

/**
 * 「我的」内容面板 —— 随身铁路票证包（金属会员卡 · 护照记录本 · 皮质车票夹 · 专注场景管理）
 */
@Composable
fun MyJourneysContent(
    uiState: HistoryUiState,
    authState: AuthState = AuthState.LoggedOut,
    frequentFlyer: FrequentFlyerState = FrequentFlyerState(),
    unlockedFacts: Set<String> = emptySet(),
    onSettingsClick: (Rect) -> Unit,
    onAccountClick: (Rect) -> Unit = {},
    onFocusTypeSettingsClick: (Rect) -> Unit,
    onStatusFilter: (JourneyStatus?) -> Unit,
    onFocusTypeFilter: (String?) -> Unit,
    onSortOrder: (Boolean) -> Unit,
    isFullyExpanded: () -> Boolean = { false },
    isSheetOpening: Boolean = false,
    covered: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current

    val litProvinces = uiState.litProvinces
    val visitedCityStamps = uiState.visitedCityStamps

    // 护照记录本抽出状态
    var showPassport by remember { mutableStateOf(false) }
    var hideEmbeddedPassport by remember { mutableStateOf(false) }
    var passportAnchor by remember { mutableStateOf<PassportPocketAnchor?>(null) }

    // 实体常客卡处于 3D 拖拽态时提升层级，浮于相邻卡片之上
    var isClubCardInteracting by remember { mutableStateOf(false) }

    // 车票夹一镜到底展开/回收状态
    var deckStage by remember { mutableStateOf(DeckStage.Closed) }
    val isDeckMounted = deckStage != DeckStage.Closed
    val deckExpandAnim = remember { Animatable(0f) }
    val shelfScrollState = rememberScrollState()
    val pageActions = LocalMyPageActions.current ?: remember { MyPageActions() }
    // 抽屉展开或用户操作卡片、护照、票夹时，暂停尚未完成的子页面排版。
    val opening = isSheetOpening && LocalPanelPreparation.current == null
    val busy = opening || isDeckMounted || showPassport || isClubCardInteracting || shelfScrollState.isScrollInProgress
    SideEffect { pageActions.busy = busy }

    // 票夹展示全部收藏；列表未筛掉车票时，预览也跟随当前排序。
    val stack = rememberTicketStack(
        if (uiState.filteredTickets.size == uiState.tickets.size) uiState.filteredTickets else uiState.tickets,
    )
    // 只在触碰票夹时准备筛选栏和内页，避免每次拉到全屏都排版整套隐藏车票。
    var deckReady by remember(uiState.tickets.isNotEmpty()) { mutableStateOf(false) }

    // 抽屉和票夹一起移动，点击时才计算两者之间的偏移。
    var viewport by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var holder by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val anchorTopInViewportPx = remember { mutableFloatStateOf(0f) }
    val filterHeightPx = remember { mutableFloatStateOf(0f) }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val pouchInDeck = isDeckMounted && uiState.filteredTickets.isNotEmpty()

    fun holderStartTopPx() = anchorTopInViewportPx.floatValue - filterHeightPx.floatValue

    // 相对于筛选栏下方的列表，供背板、票面裁剪和前袋共同使用。
    fun pouchTopPx() = stack.pouchTopPx(
        listState, uiState.filteredTickets.lastIndex, holderStartTopPx(), deckExpandAnim.value, density,
    )

    // 展开后滚动列表中段时（末尾袋口尚未进入视口），背板/裁剪层/前袋均跳过 layoutInfo 追踪，消除逐像素失效。
    val isTailNearViewportState = remember(listState, uiState.filteredTickets.size) {
        val lastIdx = uiState.filteredTickets.lastIndex
        derivedStateOf {
            if (deckExpandAnim.value < 1f) return@derivedStateOf true
            val tail = listState.layoutInfo.visibleItemsInfo.lastOrNull()
            tail?.key == TicketFooterKey || tail?.index == lastIdx
        }
    }

    fun expandHolderSmoothly() {
        if (isDeckMounted || uiState.tickets.isEmpty()) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val parent = viewport?.takeIf { it.isAttached } ?: return
        val slot = holder?.takeIf { it.isAttached } ?: return
        anchorTopInViewportPx.floatValue = slot.positionInRoot().y - parent.positionInRoot().y
        deckReady = true
        deckStage = DeckStage.Opening
    }

    fun collapseHolderSmoothly() {
        if (deckStage == DeckStage.Closed || deckStage == DeckStage.Closing) return
        deckStage = DeckStage.Closing
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // 改变方向时取消上次动画，沿当前进度返回，剩多少行程就用多少时间。
    LaunchedEffect(deckStage, reduceMotion) {
        val start = deckStage
        val opening = when (start) {
            DeckStage.Opening -> true
            DeckStage.Closing -> false
            else -> return@LaunchedEffect
        }
        val target = if (opening) 1f else 0f
        val duration = if (opening) DeckOpenMillis else DeckCloseMillis
        val remaining = (duration * abs(target - deckExpandAnim.value)).roundToInt()
        if (reduceMotion || remaining == 0) deckExpandAnim.snapTo(target)
        else deckExpandAnim.animateTo(target, tween(remaining, easing = LinearEasing))
        if (deckStage == start) deckStage = if (opening) DeckStage.Open else DeckStage.Closed
    }

    // 返回手势直接驱动原票夹的展开进度。取消时保留列表位置与已提起的车票。
    PredictiveBackHandler(enabled = isDeckMounted) { events ->
        try {
            events.collect { event ->
                if (!reduceMotion && deckStage == DeckStage.Open) deckStage = DeckStage.Preview
                if (deckStage == DeckStage.Preview) {
                    deckExpandAnim.snapTo(1f - event.progress.coerceIn(0f, 1f))
                }
            }
            // 三键导航没有预览帧，直接从当前进度收起。
            collapseHolderSmoothly()
        } catch (cancelled: CancellationException) {
            if (deckStage == DeckStage.Preview) deckStage = DeckStage.Opening
            throw cancelled
        }
    }

    val blankTap = if (isDeckMounted) Modifier.onBlankTap { collapseHolderSmoothly() } else Modifier
    val panelName = stringResource(R.string.home_my_journeys)

    Column(
        modifier = modifier.fillMaxSize().semantics { paneTitle = panelName },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 三个入口固定在票证架上方，滚动内容时仍可编辑场景。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(blankTap)
                .padding(horizontal = PocketSideInset, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            var scene by remember { mutableStateOf<LayoutCoordinates?>(null) }
            FocusManagementButton(
                onClick = { onFocusTypeSettingsClick(scene.buttonBounds()) },
                modifier = Modifier.weight(1f).onPlaced { scene = it },
            )
            val settingsSource = pageActions.settings
            var settings by remember { mutableStateOf<LayoutCoordinates?>(null) }
            var avatar by remember { mutableStateOf<LayoutCoordinates?>(null) }
            FilledTonalIconButton(
                onClick = { onSettingsClick(settings.buttonBounds()) },
                interactionSource = settingsSource,
                shape = CircleShape,
                modifier = Modifier
                    .size(44.dp)
                    .onPlaced { settings = it }
                    .railPress(settingsSource, CircleShape, pressedScale = 0.965f),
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
            UserAvatarButton(
                authState = authState,
                contentDescriptionText = stringResource(R.string.account_avatar_cd),
                onClick = { onAccountClick(avatar.buttonBounds()) },
                modifier = Modifier.onPlaced { avatar = it },
                interactionSource = pageActions.avatar,
                size = 44.dp,
            )
        }

        // 展开车票夹时，车票和筛选栏铺满下方视口。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .onPlaced { viewport = it },
        ) {
            // 从列表末尾收回时，架上的预览票先露出来，背板必须在两组车票下方。
            // 随 deckReady 提前挂载并只在 pouchInDeck 时放置，避免点击展开第 0 帧现建皮纹背板引起掉帧。
            if (deckReady) {
                PocketLining(
                    PocketStyle.Ticket,
                    Modifier
                        .padding(horizontal = PocketSideInset)
                        .fillMaxWidth()
                        .wrapContentHeight(align = Alignment.Top, unbounded = true)
                        .height(stack.liningRise + ticketFrontHeight())
                        .layout { measurable, constraints ->
                            val lining = measurable.measure(constraints)
                            layout(lining.width, lining.height) {
                                if (pouchInDeck) lining.place(0, 0)
                            }
                        }
                        .graphicsLayer {
                            if (isTailNearViewportState.value) {
                                alpha = 1f
                                translationY = filterHeightPx.floatValue + pouchTopPx() - stack.liningRise.roundToPx()
                            } else {
                                alpha = 0f
                            }
                        },
                )
            }

            // 随身铁路票证架（会员卡、车票夹、记录本）
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isDeckMounted) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val t = deckProgress(deckExpandAnim.value)
                        alpha = (1f - t * 2.2f).coerceIn(0f, 1f)
                        val s = lerpF(1f, 0.965f, t)
                        scaleX = s
                        scaleY = s
                    }
                    .verticalScroll(shelfScrollState, enabled = !isDeckMounted)
                    .padding(start = PocketSideInset, end = PocketSideInset, top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) shelf@{
                // 一个真实旅行钱包，共享封皮、三个插槽。对象仍是原可操作会员卡、
                // 实际票堆及可抽出的记录本，绝不另包三个通用内容卡。
                val walletShape = RailSmoothShape(28.dp)
                Column(
                    Modifier.fillMaxWidth().testTag("personal-travel-wallet")
                        .background(PocketStyle.Ticket.lining, walletShape)
                        .drawWithCache {
                            val outline = walletShape.createOutline(size, layoutDirection, this)
                            onDrawWithContent {
                                drawContent()
                                drawOutline(outline, PocketStyle.Ticket.thread.copy(alpha = 0.24f),
                                    style = Stroke(1.dp.toPx()))
                            }
                        },
                ) wallet@{
                    Box(Modifier.fillMaxWidth().testTag("wallet-member-slot")
                        .zIndex(if (isClubCardInteracting) 10f else 0f).padding(top = 12.dp)) {
                        FrequentFlyerCard(
                            flyerState = frequentFlyer,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                            // Calm satin material; retain the existing pause/resume and held-card reflection.
                            animateSheen = !covered && !isSheetOpening && !isDeckMounted && !showPassport &&
                                LocalWindowInfo.current.isWindowFocused,
                            onInteractionActiveChanged = { isClubCardInteracting = it },
                        )
                    }
                    // The rear slot lip belongs to the common wallet, not a new button.
                    Box(
                        Modifier.fillMaxWidth().height(14.dp).drawWithCache {
                            val edge = androidx.compose.ui.graphics.Path().apply {
                                moveTo(0f, 0f)
                                quadraticTo(size.width / 2f, size.height * 0.55f, size.width, 0f)
                                lineTo(size.width, size.height)
                                lineTo(0f, size.height)
                                close()
                            }
                            onDrawBehind {
                                drawPath(edge, PocketStyle.Ticket.mid)
                            }
                        },
                    )

                    if (uiState.isLoading) {
                        Box(
                            Modifier.fillMaxWidth().height(64.dp).testTag("wallet-ticket-slot"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (LocalPanelPreparation.current == null) CircularProgressIndicator()
                        }
                    } else if (uiState.isEmpty) {
                        // Real empty compartment: no invented ticket and no dead detail button.
                        Column(Modifier.fillMaxWidth().testTag("wallet-ticket-slot")) {
                            Spacer(Modifier.height(24.dp))
                            TicketHolderPouchVisual(totalTicketCount = 0,
                                modifier = Modifier.fillMaxWidth())
                        }
                    } else {
                        TicketHolderSlot(
                            stack = stack,
                            pouchInDeck = pouchInDeck,
                            detailed = !isSheetOpening || deckReady,
                            onPositioned = { holder = it },
                            onPress = { deckReady = true },
                            onClick = { expandHolderSmoothly() },
                            modifier = Modifier.fillMaxWidth().testTag("wallet-ticket-slot"),
                            integrated = true,
                        )
                    }

                    if (isSheetOpening) return@wallet
                    RailfanPassportPocketCard(
                        litProvinceCount = litProvinces.size,
                        cityStampCount = visitedCityStamps.size,
                        latestStamp = visitedCityStamps.lastOrNull(),
                        isPulledOut = { hideEmbeddedPassport },
                        onClick = { anchor ->
                            if (!showPassport) {
                                passportAnchor = anchor
                                hideEmbeddedPassport = reduceMotion
                                showPassport = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("wallet-record-slot"),
                        integrated = true,
                    )
                }
                Spacer(Modifier.navigationBarsPadding().height(28.dp))
            }

            if (deckReady) {
                Column(
                    Modifier.fillMaxSize()
                        .then(if (isDeckMounted) blankTap else Modifier.clearAndSetSemantics {})
                        .layout { measurable, constraints ->
                            val deck = measurable.measure(constraints)
                            layout(deck.width, deck.height) {
                                if (isDeckMounted) deck.place(0, 0)
                            }
                        },
                ) {
                    // 筛选栏只在车票层占位，展开过程中底下的皮夹不会被挤动。
                    Box(
                        Modifier
                            .onSizeChanged { filterHeightPx.floatValue = it.height.toFloat() }
                            .graphicsLayer {
                                val t = ((deckProgress(deckExpandAnim.value) - 0.30f) / 0.70f).coerceIn(0f, 1f)
                                alpha = t
                                translationY = -size.height * 0.30f * (1f - t)
                            },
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
                    if (uiState.filteredTickets.isEmpty()) {
                        val filteredTopPadding by animateDpAsState(
                            targetValue = if (isFullyExpanded()) 120.dp else 42.dp,
                            animationSpec = if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                            label = "filtered_top_padding",
                        )
                        EmptyJourneysState(
                            title = stringResource(R.string.history_filter_empty_title),
                            desc = stringResource(R.string.history_filter_empty_desc),
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer { alpha = deckProgress(deckExpandAnim.value) }
                                .padding(top = filteredTopPadding, bottom = 28.dp),
                        )
                    } else {
                        TicketHolderDeck(
                            tickets = uiState.filteredTickets,
                            stack = stack,
                            stage = deckStage,
                            expandState = deckExpandAnim.asState(),
                            listState = listState,
                            holderStartTopPx = ::holderStartTopPx,
                            pouchTopPx = ::pouchTopPx,
                            isTailNearViewportState = isTailNearViewportState,
                            onCollapse = { collapseHolderSmoothly() },
                        )
                    }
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
            onPulledOutChange = { hideEmbeddedPassport = it },
            onDismiss = { showPassport = false },
        )
    }
}

// 子组件先处理车票、筛选和设置，只接收没有被消费的短按。
private fun Modifier.onBlankTap(onTap: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        if (up.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis &&
            (up.position - down.position).getDistance() <= viewConfiguration.touchSlop
        ) {
            up.consume()
            onTap()
        }
    }
}

private enum class DeckStage { Closed, Opening, Open, Preview, Closing }

private const val DeckOpenMillis = 280
private const val DeckCloseMillis = 220
private const val DeckStaggerMillis = 14
private val DeckEasing = CubicBezierEasing(0.28f, 0.10f, 0.56f, 0.92f)

// 展开时错开起步、同时落定，反向收起时每张票都能从第一帧开始移动。
private fun deckProgress(fraction: Float, index: Int = 0): Float {
    val delay = index.coerceIn(0, 3) * DeckStaggerMillis
    return DeckEasing.transform(((fraction * DeckOpenMillis - delay) / (DeckOpenMillis - delay)).coerceIn(0f, 1f))
}

private const val MaxStackSize = 5

private const val PocketTicketScale = 0.90f
internal val PocketSideInset = 16.dp
private val LiningTopInset = 30.dp
private val DeckTopPadding = 16.dp
// 末票多留一截空白纸，即使提起时也盖过弧形袋口，时间行仍然可见。
private val TicketPocketInset = 40.dp
private val TicketTuck = TicketPocketInset * PocketTicketScale
private const val TicketFooterKey = "ticket_holder_footer_anchor"

// 夹内、展开和提起共用同一张纸的尺寸。列表按缩放后的实际高度排版，袋口也以此定位。
private fun Modifier.pocketTicket(pose: GraphicsLayerScope.() -> Unit) = layout { measurable, constraints ->
    val ticket = measurable.measure(constraints)
    layout(ticket.width, (ticket.height * PocketTicketScale).roundToInt()) {
        ticket.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0.5f, 0f)
            scaleX = PocketTicketScale
            scaleY = PocketTicketScale
            pose()
        }
    }
}

// 后排共享一段逐渐收窄的高度，沿用真实票头，由前一张自然遮挡文字。
private class TicketStack(tickets: List<TrainTicketModel>, header: Dp, route: Dp) {
    val total = tickets.size
    val visible = tickets.take(MaxStackSize)
    private val rearCount = visible.lastIndex.coerceAtLeast(0)
    private val spread = 3f / (total + 1).coerceAtLeast(3)
    private val step = (14.dp + 22.dp * spread) / rearCount.coerceAtLeast(1)
    val lipTop = top(0) + (54.dp + header + route) * PocketTicketScale
    val liningRise = lipTop - LiningTopInset
    // 盖到下一张票日期行与车站名之间的留白，避免斜放时露出半行字。
    val overlap = (20.dp + header + 8.dp) * PocketTicketScale

    fun top(depth: Int) = 10.dp + step * (rearCount - depth).coerceAtLeast(0)

    fun pouchTopPx(
        listState: LazyListState,
        lastIndex: Int,
        startTop: Float,
        fraction: Float,
        density: Density,
    ): Float = with(density) {
        val depth = (lastIndex - listState.firstVisibleItemIndex).coerceAtLeast(0)
        val layout = listState.layoutInfo
        val tail = layout.visibleItemsInfo.lastOrNull()
        // 背板顶部先于袋口进入视口，末票可见时即按它的底边定位。
        val bottom = when {
            tail?.key == TicketFooterKey -> tail.offset + overlap.roundToPx()
            tail?.index == lastIndex -> tail.offset + tail.size
            else -> null
        }
        val expanded = if (bottom != null) {
            (layout.beforeContentPadding + bottom - TicketTuck.roundToPx()).toFloat()
        } else {
            layout.viewportSize.height + liningRise.toPx() + 16.dp.toPx()
        }
        lerpF(startTop + lipTop.toPx(), expanded, deckProgress(fraction, depth))
    }

    fun tilt(depth: Int): Float {
        val angle = if (depth % 2 == 1) 0.75f else -0.65f
        return if (depth == 0) -0.85f else lerpF(-0.85f, angle, spread)
    }
}

@Composable
private fun rememberTicketStack(tickets: List<TrainTicketModel>): TicketStack = with(LocalDensity.current) {
    val type = MaterialTheme.typography
    val header = maxOf(type.labelLarge.lineHeight.toDp(), type.labelMedium.lineHeight.toDp())
    val route = type.headlineLarge.lineHeight.toDp() + type.bodySmall.lineHeight.toDp()
    remember(tickets, header, route) {
        TicketStack(tickets, header, route)
    }
}

@Composable
internal fun ticketFrontHeight() = with(LocalDensity.current) {
    val type = MaterialTheme.typography
    53.dp + type.titleLarge.lineHeight.toDp() + type.labelMedium.lineHeight.toDp()
}

@Composable
private fun TicketPocketBack(
    stack: TicketStack,
    pouchInDeck: Boolean,
    detailed: Boolean,
    modifier: Modifier = Modifier,
    integrated: Boolean = false,
) {
    Box(modifier) {
        PocketLining(
            PocketStyle.Ticket,
            Modifier
                .matchParentSize()
                .padding(top = LiningTopInset)
                .graphicsLayer { alpha = if (pouchInDeck) 0f else 1f },
            detailed = detailed,
            integrated = integrated,
        )
        for (depth in stack.visible.lastIndex downTo 1) {
            TrainTicketHeader(
                ticket = stack.visible[depth],
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = stack.top(depth))
                    .then(if (stack.total > 2) Modifier.clearAndSetSemantics {} else Modifier)
                    .pocketTicket {
                        rotationZ = stack.tilt(depth)
                    },
            )
        }
    }
}

private fun Modifier.ticketFinish(sheenAlpha: State<Float>? = null) = drawWithCache {
    val corner = CornerRadius(23.dp.toPx())
    val sheen = Brush.linearGradient(
        listOf(Color(0x34C9E8FF), Color(0x11C9E8FF), Color.Transparent),
        end = Offset(size.width * 0.64f, size.height * 0.32f),
    )
    val edge = Brush.verticalGradient(
        listOf(Color(0x90FFFFFF), Color.Transparent),
        endY = 28.dp.toPx(),
    )
    val line = Stroke(1.dp.toPx())
    onDrawWithContent {
        drawContent()
        val amount = sheenAlpha?.value ?: 1f
        if (amount > 0f) {
            drawRoundRect(sheen, cornerRadius = corner, alpha = amount)
            drawRoundRect(edge, cornerRadius = corner, style = line, alpha = amount)
        }
    }
}

// 被提起的纸票短暂显露纸边和柔和反光；分享仍只捕获真正的票面。
private fun Modifier.liftedTicketSheen(shape: androidx.compose.ui.graphics.Shape, amount: State<Float>) = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val reflection = Brush.linearGradient(
        listOf(Color.White.copy(alpha = 0.025f), Color.White.copy(alpha = 0.12f), Color.Transparent),
        start = Offset.Zero, end = Offset(size.width, size.height * 0.5f),
    )
    onDrawWithContent {
        drawContent()
        val current = amount.value
        if (current > 0f) {
            drawOutline(outline, reflection, alpha = current)
            drawOutline(outline, Color.White.copy(alpha = 0.3f * current), style = Stroke(1.dp.toPx()))
        }
    }
}

@Composable
private fun TicketHolderSlot(
    stack: TicketStack,
    pouchInDeck: Boolean,
    detailed: Boolean,
    onPositioned: (LayoutCoordinates) -> Unit,
    onPress: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    integrated: Boolean = false,
) {
    val latest = stack.visible.firstOrNull() ?: return
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPocketPress(interaction)
    val stackTop = stack.top(0)
    val lipTop = stack.lipTop
    val frontHeight = ticketFrontHeight()
    Box(
        modifier = modifier
            .height(lipTop + frontHeight)
            .onPlaced(onPositioned)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPress()
                }
            }
            .clickable(
                enabled = !pouchInDeck,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        TicketPocketBack(stack, pouchInDeck, detailed, Modifier.matchParentSize(), integrated)
        TrainTicketCard(
            ticket = latest,
            onClick = onClick,
            interactionSource = interaction,
            detailsModifier = Modifier.padding(top = 42.dp),
            pocketPreview = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = stackTop)
                .drawWithContent {
                    val cutoff = (lipTop - stackTop + PocketStyle.Ticket.lipDepth + 2.dp).toPx()
                    clipRect(top = -stackTop.toPx(), bottom = cutoff) { this@drawWithContent.drawContent() }
                }
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .pocketTicket {
                    rotationZ = stack.tilt(0) + press.value
                    translationY = -5.dp.toPx() * press.value
                }
                .ticketFinish(),
        )
        TicketHolderPouchVisual(
            totalTicketCount = stack.total,
            detailed = detailed,
            modifier = Modifier.align(Alignment.BottomCenter).height(frontHeight)
                .graphicsLayer { alpha = if (pouchInDeck) 0f else 1f },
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
                modifier = Modifier.railPress(collapseSource, CircleShape, pressedScale = 0.97f),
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
                    shape = RailSmoothShape(22.dp),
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
                    shape = RailSmoothShape(22.dp),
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
                    shape = RailSmoothShape(22.dp),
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
    val shape = railPressShape(interactionSource, if (selected) 12.dp else 22.dp)
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier.railPress(interactionSource, shape, pressedScale = 0.97f),
        color = containerColor,
        shape = shape,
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
 * 车票夹与全视口堆叠车票列表共用同一组尺寸和起始角度。
 * - 从随身架中车票夹的实时 `holderStartTopPx` 原位顺滑展开至占满整个视口；
 * - 最新车票始终置最前，展开后车票微随机错落堆叠，皮质车票夹紧贴全部车票最末尾且车票永不穿透；
 * - 点击末尾车票夹 / 收起 / 返回键时原路一镜到底收回随身架原位。
 */
@Composable
private fun TicketHolderDeck(
    tickets: List<TrainTicketModel>,
    stack: TicketStack,
    stage: DeckStage,
    expandState: State<Float>,
    listState: LazyListState,
    holderStartTopPx: () -> Float,
    pouchTopPx: () -> Float,
    isTailNearViewportState: State<Boolean>,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current

    // 收起过程中保留可见票的位置和层级，完全隐藏后再准备下次的首屏。
    var liftedTicketId by remember { mutableStateOf<String?>(null) }
    val canLift by rememberUpdatedState(stage == DeckStage.Open)
    LaunchedEffect(stage) {
        when (stage) {
            DeckStage.Preview, DeckStage.Closing -> listState.stopScroll()
            DeckStage.Closed -> {
                liftedTicketId = null
                if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                    listState.requestScrollToItem(0)
                }
            }
            else -> Unit
        }
    }

    val pouchHeightDp = ticketFrontHeight()
    val insidePocketPx = with(density) { (stack.lipTop + PocketStyle.Ticket.lipDepth + 12.dp).toPx() }
    val navBarBottomDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val listTopPadPx = with(density) { DeckTopPadding.roundToPx() }
    val holderPressSource = remember { MutableInteractionSource() }
    val leadSheenAlpha = remember(expandState) {
        derivedStateOf { (1f - deckProgress(expandState.value) * 3f).coerceIn(0f, 1f) }
    }
    val isTailNearViewport by isTailNearViewportState

    // 未打开的票夹每帧预排一张。提前点开时直接交还 LazyColumn 决定首屏张数。
    val visibleTickets = rememberOpeningItems(tickets, batchSize = 1, enabled = stage == DeckStage.Closed)

    fun visibleDepth(index: Int) = (index - listState.firstVisibleItemIndex).coerceAtLeast(0)

    Box(modifier = modifier.fillMaxSize()) {
        // 2. 唯一车票层：仅在动画期或末尾袋口进入视口时按袋口下沿做 GPU clipRect 裁剪，杜绝穿透同时避免列表滚动期逐像素失效
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(5f)
                .drawWithContent {
                    if (!isTailNearViewport) {
                        drawContent()
                    } else {
                        val pouchTop = pouchTopPx()
                        val clipBottom = (pouchTop + PocketStyle.Ticket.lipDepth.toPx() + 2.dp.toPx()).coerceIn(0f, size.height)
                        if (clipBottom >= size.height) {
                            drawContent()
                        } else {
                            clipRect(left = 0f, top = 0f, right = size.width, bottom = clipBottom) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    }
                },
        ) {
            LazyColumn(
                state = listState,
                userScrollEnabled = stage == DeckStage.Open,
                // 裁剪线在外层移动，票面只需要更新各自的变换。
                modifier = Modifier.fillMaxSize().graphicsLayer(),
                contentPadding = PaddingValues(
                    top = DeckTopPadding,
                    bottom = 28.dp + navBarBottomDp,
                    start = PocketSideInset,
                    end = PocketSideInset,
                ),
                verticalArrangement = Arrangement.spacedBy(-stack.overlap),
            ) {
                itemsIndexed(
                    items = visibleTickets,
                    key = { _, ticket -> ticket.record.id },
                    contentType = { index, _ -> if (index == tickets.lastIndex) "tail_ticket" else "ticket" },
                ) { index, ticket ->
                    val isLifted = liftedTicketId == ticket.record.id
                    val lastInPocket = index == tickets.lastIndex
                    val inStack = stack.visible.getOrNull(index)?.record?.id == ticket.record.id
                    val cardInteractionSource = remember { MutableInteractionSource() }
                    val inset = if (lastInPocket) TicketPocketInset else 0.dp
                    val ticketShape = remember(inset) { TrainTicketShape(pocketInset = inset) }

                    val (expandedRotation, expandedOffsetXDp, expandedJitterYDp) = remember(ticket.record.id) {
                        val rng = Random(ticket.record.id.hashCode() * 31 + 0x5f3759df)
                        val rawRot = (rng.nextFloat() * 3f) - 1.5f
                        val rot = if (abs(rawRot) < 0.45f) {
                            if (rawRot >= 0f) 0.75f else -0.75f
                        } else {
                            rawRot
                        }
                        val offsetX = (rng.nextFloat() * 10f) - 5f
                        val jitterY = (rng.nextFloat() * 3f) - 1.5f
                        Triple(rot, offsetX, jitterY)
                    }

                    val expandedOffsetXPx = with(density) { expandedOffsetXDp.dp.toPx() }
                    val expandedJitterYPx = with(density) { expandedJitterYDp.dp.toPx() }

                    val lift = animateFloatAsState(
                        targetValue = if (isLifted) 1f else 0f,
                        animationSpec = if (reduceMotion) snap() else Motion.expressiveSpatial,
                        label = "ticket_lift",
                    )

                    val liftFinish = remember(lift, expandState) {
                        derivedStateOf { (lift.value * expandState.value).coerceIn(0f, 1f) }
                    }

                    TrainTicketCard(
                        ticket = ticket,
                        interactionSource = cardInteractionSource,
                        pocketInset = inset,
                        detailsModifier = Modifier.padding(top = 8.dp).graphicsLayer {
                            // 展开完成后不再读取 firstVisibleItemIndex，避免滚动跨越行边界时触发全部可见车票重绘
                            val raw = expandState.value
                            alpha = if (raw >= 1f) 1f else (deckProgress(raw, visibleDepth(index)) * 3f).coerceIn(0f, 1f)
                        },
                        onClick = {
                            if (canLift) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                liftedTicketId = if (isLifted) null else ticket.record.id
                            }
                        },
                        modifier = Modifier
                            .pocketTicket {
                                val raw = expandState.value
                                val raised = lift.value
                                // 从原来的纸边提起，收回时恢复到口袋内的预览尺寸。
                                // 放大量不超过提起高度，以免末票的时间被袋口遮住。
                                val rise = 14.dp.toPx()
                                val magnification = minOf(0.025f, rise / size.height.coerceAtLeast(1f))
                                scaleX = PocketTicketScale + magnification * raised * deckProgress(raw)
                                scaleY = scaleX
                                val angle = if (lastInPocket) expandedRotation * 0.25f else expandedRotation
                                if (raw >= 1f) {
                                    // 展开态快速路径：零 layoutInfo / firstVisibleItemIndex 读取，滚动帧零图层失效
                                    rotationZ = angle * (1f - raised)
                                    translationX = if (lastInPocket) 0f else expandedOffsetXPx * (1f - raised)
                                    translationY = expandedJitterYPx - rise * raised
                                    alpha = 1f
                                } else {
                                    val depth = visibleDepth(index)
                                    val t = deckProgress(raw, depth)
                                    val matchesPreview = inStack && listState.firstVisibleItemIndex == 0
                                    // 使用实测排版位置，混合票高和大字体下也从对应的纸边抽出。
                                    val localTopPx = if (matchesPreview) {
                                        stack.top(depth).toPx()
                                    } else {
                                        insidePocketPx
                                    }
                                    val offset = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == index }?.offset ?: 0
                                    val collapseDeltaY = holderStartTopPx() + localTopPx - listTopPadPx - offset

                                    rotationZ = lerpF(stack.tilt(depth), angle * (1f - raised), t)
                                    translationX = if (lastInPocket) 0f else expandedOffsetXPx * (1f - raised) * t
                                    translationY = lerpF(collapseDeltaY, expandedJitterYPx - rise * raised, t)
                                    alpha = if (matchesPreview || depth == 0) 1f else (t / 0.14f).coerceIn(0f, 1f)
                                }
                            }
                            .then(if (index == 0) Modifier.ticketFinish(leadSheenAlpha).graphicsLayer() else Modifier)
                            .liftedTicketSheen(ticketShape, liftFinish)
                            .testTag("ticket-lift-${ticket.record.id}")
                            .semantics { selected = isLifted }
                            // 触点高光位于票面分享图层之外，仅作用于浏览中的车票。
                            .railPress(cardInteractionSource, ticketShape, pressedScale = 0.99f)
                            .zIndex(if (isLifted) 2000f else (1000 - index).toFloat()),
                    )
                }

                // 预排首帧可能还没有车票。若先放入袋口，LazyColumn 会以它为首项，
                // 后续插入车票时会跟着袋口滚到末尾。等车票齐了再加入尾部占位。
                if (visibleTickets.size < tickets.size) return@LazyColumn

                // 末尾锚点：展开后皮质车票夹直接精准贴合在全部车票最末尾
                item(key = TicketFooterKey, contentType = "footer") {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(pouchHeightDp + stack.overlap - TicketTuck),
                    )
                }
            }
        }

        // 3. 前景铁路墨绿皮质车票夹（仅在动画期或末尾进入视口时显示并跟随，中段滚动零离屏合成开销）
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = PocketSideInset)
                .fillMaxWidth()
                .height(pouchHeightDp)
                .zIndex(2500f)
                .graphicsLayer {
                    if (isTailNearViewport) {
                        alpha = 1f
                        translationY = pouchTopPx()
                    } else {
                        alpha = 0f
                    }
                }
                .clickable(
                    enabled = isTailNearViewport,
                    interactionSource = holderPressSource,
                    indication = null,
                    onClick = onCollapse,
                ),
        ) {
            TicketHolderPouchVisual(
                totalTicketCount = stack.total,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun TicketHolderPouchVisual(
    totalTicketCount: Int,
    modifier: Modifier = Modifier,
    detailed: Boolean = true,
) {
    PocketFront(
        style = PocketStyle.Ticket,
        title = stringResource(R.string.history_ticket_holder_title),
        summary = stringResource(R.string.history_ticket_holder_count, totalTicketCount),
        modifier = modifier,
        detailed = detailed,
    )
}

/**
 * 「我的」底部弹出面板
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyJourneysBottomSheet(
    frequentFlyer: FrequentFlyerState,
    onDismiss: () -> Unit,
    origin: Rect = Rect.Zero,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = false,
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val opening by remember(sheetState) { derivedStateOf { sheetState.currentValue == SheetValue.Hidden } }
    val unlockedFacts = if (opening) emptySet() else viewModel.unlockedCityFacts.collectAsStateWithLifecycle().value

    val accountEntry = if (authState is AuthState.LoggedIn) MyPageEntry.ACCOUNT else MyPageEntry.AUTH
    MyPanelPages(prepareAccount = accountEntry) { covered, open ->
        HomePanelSheet(
            sheetState = sheetState,
            onDismiss = onDismiss,
            origin = origin,
        ) {
            WeatherPanel(fillSheet = true, visible = LocalPanelPreparation.current == null, paused = covered) {
                MyJourneysContent(
                    uiState = uiState,
                    authState = authState,
                    frequentFlyer = frequentFlyer,
                    unlockedFacts = unlockedFacts,
                    onSettingsClick = { open(MyPageEntry.SETTINGS, it) },
                    onAccountClick = { bounds -> open(accountEntry, bounds) },
                    onFocusTypeSettingsClick = { open(MyPageEntry.SCENES, it) },
                    covered = covered,
                    isFullyExpanded = { sheetState.currentValue == SheetValue.Expanded },
                    isSheetOpening = opening,
                    onStatusFilter = viewModel::setStatusFilter,
                    onFocusTypeFilter = viewModel::setFocusTypeFilter,
                    onSortOrder = viewModel::setSortOrder,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
internal fun FocusManagementButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    val shape = railPressShape(source, 22.dp)
    val contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    Row(
        modifier = modifier
            .railPress(source, shape, pressedScale = 0.98f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClickLabel = stringResource(R.string.settings_scene_custom_desc),
                onClick = onClick,
            )
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Brush,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.settings_focus_management),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            textAlign = TextAlign.Center,
        )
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
