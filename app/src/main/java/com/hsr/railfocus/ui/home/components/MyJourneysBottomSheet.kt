package com.hsr.railfocus.ui.home.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.layout.Layout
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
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
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.PI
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
    onUnfoldWallet: () -> Unit = {},
    onFoldWallet: () -> Unit = {},
    onFoldedWalletHeight: (Dp) -> Unit = {},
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
    var walletExpanded by remember { mutableStateOf(false) }
    var foldedBackingHeight by remember { mutableStateOf<Dp?>(null) }
    val walletMotion = animateFloatAsState(
        if (walletExpanded) 1f else 0f,
        if (reduceMotion) snap() else spring(dampingRatio = 0.82f, stiffness = 450f),
        label = "travel-wallet-unfold",
    )
    val walletReady = walletExpanded && walletMotion.value >= 0.995f

    // 车票夹一镜到底展开/回收状态
    var deckStage by remember { mutableStateOf(DeckStage.Closed) }
    val isDeckMounted = deckStage != DeckStage.Closed
    val deckExpandAnim = remember { Animatable(0f) }
    val shelfScrollState = rememberScrollState()
    val pageActions = LocalMyPageActions.current ?: remember { MyPageActions() }
    // 抽屉展开或用户操作卡片、护照、票夹时，暂停尚未完成的子页面排版。
    val opening = isSheetOpening && LocalPanelPreparation.current == null
    val busy = opening || isDeckMounted || showPassport || isClubCardInteracting ||
        walletMotion.value in 0.001f..0.999f || shelfScrollState.isScrollInProgress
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
    var holderFront by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val anchorTopInViewportPx = remember { mutableFloatStateOf(0f) }
    val filterHeightPx = remember { mutableFloatStateOf(0f) }

    val density = LocalDensity.current
    val pouchInDeck = isDeckMounted && uiState.filteredTickets.isNotEmpty()
    fun holderStartTopPx() = anchorTopInViewportPx.floatValue - filterHeightPx.floatValue

    fun expandHolderSmoothly() {
        if (isDeckMounted || uiState.tickets.isEmpty()) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val parent = viewport?.takeIf { it.isAttached } ?: return
        val slot = holder?.takeIf { it.isAttached } ?: return
        val frontTop = holderFront?.takeIf { it.isAttached }?.positionInRoot()?.y
            ?: (slot.positionInRoot().y + with(density) { stack.top(0).toPx() })
        anchorTopInViewportPx.floatValue = frontTop - parent.positionInRoot().y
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

    BackHandler(enabled = walletExpanded && !isDeckMounted && !showPassport) {
        walletExpanded = false
        onFoldWallet()
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                // Same three physical objects are always composed. One material
                // wallet unfolds by moving their actual measured surfaces apart.
                val walletShape = RailSmoothShape(28.dp)
                val openWallet = stringResource(R.string.wallet_open_action)
                val closeWallet = stringResource(R.string.wallet_close_action)
                Box(
                    Modifier.fillMaxWidth().testTag("personal-travel-wallet")
                        .onSizeChanged { size ->
                            if (!walletExpanded && walletMotion.value < 0.01f) {
                                val h = with(density) { size.height.toDp() }
                                foldedBackingHeight = h
                                onFoldedWalletHeight(h)
                            }
                        }
                        .then(if (walletReady) Modifier.semantics {
                            customActions = listOf(CustomAccessibilityAction(closeWallet) {
                                walletExpanded = false
                                onFoldWallet()
                                true
                            })
                        } else Modifier),
                ) {
                    Box((foldedBackingHeight?.let { Modifier.fillMaxWidth().height(it) } ?: Modifier.matchParentSize())
                        .graphicsLayer {
                            // The compact backing never stretches into a new
                            // background panel as the three real cards unfold.
                            alpha = (1f - walletMotion.value * 2.1f).coerceIn(0f, 1f)
                        }.background(MaterialTheme.colorScheme.surfaceContainerHighest, walletShape))
                    WalletObjectLayout(
                        progress = walletMotion,
                        modifier = Modifier.fillMaxWidth().then(
                            if (!walletReady) Modifier.clearAndSetSemantics {} else Modifier),
                    ) {
                        Box(Modifier.fillMaxWidth().testTag("wallet-member-slot").padding(top = 8.dp)) {
                            FrequentFlyerCard(
                                flyerState = frequentFlyer,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                                animateSheen = false,
                                onInteractionActiveChanged = { isClubCardInteracting = it },
                            )
                        }
                        if (uiState.isLoading) {
                            Box(Modifier.fillMaxWidth().height(64.dp).testTag("wallet-ticket-slot"),
                                contentAlignment = Alignment.Center) {
                                if (LocalPanelPreparation.current == null) CircularProgressIndicator()
                            }
                        } else if (uiState.isEmpty) {
                            Column(Modifier.fillMaxWidth().testTag("wallet-ticket-slot")) {
                                Spacer(Modifier.height(24.dp))
                                TicketHolderPouchVisual(0, Modifier.fillMaxWidth())
                            }
                        } else {
                            TicketHolderSlot(
                                stack = stack,
                                pouchInDeck = pouchInDeck,
                                detailed = !isSheetOpening || deckReady,
                                onPositioned = { holder = it },
                                onFrontPositioned = { holderFront = it },
                                onPress = { if (walletReady) deckReady = true },
                                onClick = { if (walletReady) expandHolderSmoothly() },
                                modifier = Modifier.fillMaxWidth().testTag("wallet-ticket-slot"),
                                integrated = false,
                            )
                        }
                        // The record book remains the actual pull-out cover, not a
                        // synthetic replacement preview, at every animation frame.
                        RailfanPassportPocketCard(
                            litProvinceCount = litProvinces.size,
                            cityStampCount = visitedCityStamps.size,
                            latestStamp = visitedCityStamps.lastOrNull(),
                            isPulledOut = { hideEmbeddedPassport },
                            onClick = { anchor ->
                                if (walletReady && !showPassport) {
                                    passportAnchor = anchor
                                    hideEmbeddedPassport = reduceMotion
                                    showPassport = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("wallet-record-slot"),
                            integrated = false,
                            showPocketTitle = false,
                        )
                    }
                    if (!walletReady) {
                        // Intercept taps before child controls while folded. Only
                        // the whole object is actionable, no hidden sibling controls.
                        Box(Modifier.matchParentSize().testTag("wallet-open")
                            .semantics { contentDescription = openWallet }
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
                                role = Role.Button, onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                walletExpanded = true
                                onUnfoldWallet()
                            }))
                    }
                }
                Spacer(Modifier.navigationBarsPadding().height(if (walletExpanded) 28.dp else 8.dp))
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
                            holderStartTopPx = ::holderStartTopPx,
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

/** Animate the measured objects themselves, without duplicate composables/crossfade. */
@Composable
private fun WalletObjectLayout(progress: State<Float>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val children = measurables.map { it.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)) }
        val fraction = progress.value.coerceIn(0f, 1f)
        val width = constraints.maxWidth
        val camera = 28f * density
        val expandedGap = 12.dp.roundToPx()
        val foldedStep = 22.dp.roundToPx()
        var expandedTop = 0
        val placements = children.mapIndexed { i, child ->
            // Show the genuine book first behind the ticket and membership card.
            // All three exposed upper edges identify the folded wallet before tapping.
            val foldedTop = 6.dp.roundToPx() + (children.lastIndex - i) * foldedStep
            val y = lerpF(foldedTop.toFloat(), expandedTop.toFloat(), fraction).roundToInt()
            expandedTop += child.height + expandedGap
            y
        }
        val height = children.indices.maxOfOrNull { placements[it] + children[it].height } ?: 0
        layout(width, height.coerceAtLeast(0)) {
            children.forEachIndexed { i, child ->
                child.placeWithLayer(0, placements[i], zIndex = (children.size - i).toFloat()) {
                    val folded = 1f - fraction
                    val hinge = sin(PI.toFloat() * fraction)
                    scaleX = (1f - (0.035f + i * 0.025f) * folded) * (1f - 0.055f * hinge)
                    scaleY = scaleX
                    // The same three cards articulate in depth around alternating
                    // hinge edges. Endpoint planes remain flat; the middle is a
                    // genuine projected flip, not merely a translate or fade.
                    rotationX = when (i) { 0 -> -61f * hinge; 1 -> 48f * hinge; else -> 36f * hinge }
                    rotationY = when (i) { 0 -> -6f * hinge; 1 -> 7f * hinge; else -> -5f * hinge }
                    rotationZ = when (i) { 1 -> -1.5f * folded; 2 -> 1.5f * folded; else -> 0f }
                    cameraDistance = camera
                    transformOrigin = TransformOrigin(0.5f, if (i == 0) 1f else 0f)
                }
            }
        }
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
    onFrontPositioned: (LayoutCoordinates) -> Unit,
    onPress: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    integrated: Boolean = false,
) {
    val latest = stack.visible.firstOrNull() ?: return
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPocketPress(interaction)
    val stackTop = stack.top(0)
    Box(
        modifier = modifier.onPlaced(onPositioned)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPress()
                }
            }
            .clickable(enabled = !pouchInDeck, interactionSource = interaction,
                indication = null, role = Role.Button, onClick = onClick),
    ) {
        // Exposed real neighboring ticket edges, no thick green pouch or faux leather.
        for (depth in stack.visible.lastIndex downTo 1) {
            TrainTicketHeader(
                ticket = stack.visible[depth],
                modifier = Modifier.fillMaxWidth().padding(top = stack.top(depth))
                    .clearAndSetSemantics {}
                    .pocketTicket { rotationZ = stack.tilt(depth) },
            )
        }
        TrainTicketCard(
            ticket = latest, onClick = onClick, interactionSource = interaction,
            pocketPreview = true,
            pocketCaption = stringResource(R.string.history_ticket_holder_count, stack.total),
            modifier = Modifier.fillMaxWidth().padding(top = stackTop)
                .testTag("ticket-pocket-front").onPlaced(onFrontPositioned).pocketTicket {
                    rotationZ = stack.tilt(0) + press.value
                    translationY = -5.dp.toPx() * press.value
                },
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
 * Real paper stack, one readable foreground ticket. A native horizontal pager
 * drives the active ticket; nearby distinct records contribute exposed paper
 * edges, while the existing sharing/lift action and filters stay on real data.
 */
@Composable
private fun TicketHolderDeck(
    tickets: List<TrainTicketModel>,
    stack: TicketStack,
    stage: DeckStage,
    expandState: State<Float>,
    holderStartTopPx: () -> Float,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tickets.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val reduced = LocalReduceMotion.current
    key(tickets.map { it.record.id }) {
        val pager = rememberPagerState { tickets.size }
        // A complete quick drag is still exactly one physical ticket flip. Native
        // pager fling start may already have crossed the midpoint of the adjacent
        // ticket; bound the destination by the last actually settled page.
        val oneTicket = remember(pager) {
            object : PagerSnapDistance {
                override fun calculateTargetPage(startPage: Int, suggestedTargetPage: Int,
                    velocity: Float, pageSize: Int, pageSpacing: Int): Int =
                    suggestedTargetPage.coerceIn(
                        (pager.settledPage - 1).coerceAtLeast(0),
                        (pager.settledPage + 1).coerceAtMost(pager.pageCount - 1),
                    )
            }
        }
        var liftedId by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(pager.settledPage) { liftedId = null }
        // The shelf remains mounted to prepare the next native transition, but
        // reopening the physical wallet should begin with the front/latest ticket.
        LaunchedEffect(stage) {
            if (stage == DeckStage.Closed) {
                liftedId = null
                pager.scrollToPage(0)
            }
        }
        val progress = expandState.value
        val open = stage == DeckStage.Open
        Column(
            modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalPager(
                state = pager,
                flingBehavior = PagerDefaults.flingBehavior(pager, pagerSnapDistance = oneTicket),
                key = { tickets[it].record.id },
                // Full viewport is one gesture distance. Inset the paper within
                // a page, not the page itself: a full-width swipe must not cross
                // one page and start snapping toward a second.
                pageSpacing = 0.dp,
                userScrollEnabled = open && tickets.size > 1,
                modifier = Modifier.fillMaxWidth().weight(1f).testTag("ticket-stack-pager"),
            ) { index ->
                val ticket = tickets[index]
                val active = pager.currentPage == index
                val isLifted = liftedId == ticket.record.id
                val interaction = remember { MutableInteractionSource() }
                val lift = animateFloatAsState(if (isLifted) 1f else 0f,
                    if (reduced) snap() else Motion.expressiveSpatial, label = "ticket-lift")
                val rear = ((index + 1 until tickets.size).take(2) +
                    (index - 1 downTo 0).take(2)).take(2)
                val scroll = rememberScrollState()
                val groupTopPx = remember { mutableFloatStateOf(0f) }
                val countHeightPx = remember { mutableFloatStateOf(0f) }
                // Use the remaining native viewport, not screen-specific fixed heights.
                // On short screens or large text the measured group is taller and
                // naturally scrolls; larger screens place it slightly above center.
                BoxWithConstraints(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 12.dp)) {
                    val availableHeight = maxHeight
                    Layout(
                        modifier = Modifier.fillMaxWidth().verticalScroll(scroll)
                            .padding(horizontal = PocketSideInset),
                        content = {
                            Column(
                                Modifier.fillMaxWidth()
                                    .then(if (!active) Modifier.clearAndSetSemantics {} else Modifier)
                                    .graphicsLayer {
                                        val t = deckProgress(expandState.value)
                                        // Subtract the measured placement when moving from the
                                        // actual holder. Count stays attached to this group.
                                        val exposedTop = if (rear.isEmpty()) 8.dp else 24.dp
                                        translationY = (1f - t) * (holderStartTopPx() -
                                            groupTopPx.floatValue - countHeightPx.floatValue - exposedTop.toPx() + scroll.value)
                                        alpha = (t * 4f).coerceIn(0f, 1f)
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    stringResource(R.string.ticket_stack_position, index + 1, tickets.size),
                                    modifier = Modifier.onSizeChanged { countHeightPx.floatValue = it.height.toFloat() }
                                        .padding(top = 4.dp, bottom = 10.dp)
                                        .graphicsLayer { alpha = progress }.testTag("ticket-stack-position"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Box(Modifier.fillMaxWidth()) {
                                    // An actual neighboring ticket's paper head, clipped to
                                    // the narrow edge exposed behind the front card.
                                    rear.reversed().forEachIndexed { depth, neighbor ->
                                        val shift = (depth * 7 + 3).dp
                                        TrainTicketHeader(
                                            ticket = tickets[neighbor],
                                            modifier = Modifier.fillMaxWidth()
                                                .padding(horizontal = (6 + depth * 4).dp)
                                                .padding(top = shift).heightIn(max = 36.dp).clipToBounds()
                                                .clearAndSetSemantics {}
                                                .graphicsLayer {
                                                    rotationZ = if (depth % 2 == 0) -1.7f else 1.6f
                                                },
                                        )
                                    }
                                    TrainTicketCard(
                                        ticket = ticket,
                                        interactionSource = interaction,
                                        onClick = {
                                            if (open && active) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                liftedId = if (isLifted) null else ticket.record.id
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().padding(top = if (rear.isEmpty()) 8.dp else 24.dp)
                                            .pocketTicket {
                                                val t = deckProgress(expandState.value)
                                                val raised = lift.value
                                                val rise = 14.dp.toPx()
                                                val magnification = minOf(0.025f, rise / size.height.coerceAtLeast(1f))
                                                scaleX = PocketTicketScale + magnification * raised * t
                                                scaleY = scaleX
                                                rotationZ = (if (index % 2 == 0) -0.6f else 0.6f) * (1f - raised)
                                                translationY = -rise * raised * t
                                            }
                                            .testTag("ticket-lift-${ticket.record.id}")
                                            .semantics { selected = isLifted }
                                            .railPress(interaction, TrainTicketShape(), pressedScale = 0.99f),
                                    )
                                }
                            }
                        },
                    ) { measurables, constraints ->
                        val group = measurables.single().measure(
                            constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
                        )
                        val height = maxOf(group.height, availableHeight.roundToPx())
                        val y = ((height - group.height) * 0.43f).roundToInt()
                        groupTopPx.floatValue = y.toFloat()
                        layout(constraints.maxWidth, height) {
                            group.placeRelative(0, y)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TicketHolderPouchVisual(
    totalTicketCount: Int,
    modifier: Modifier = Modifier,
    detailed: Boolean = true,
) {
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RailSmoothShape(20.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.history_ticket_holder_title), style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.history_ticket_holder_count, totalTicketCount),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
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
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    val screenWidth = with(density) { window.width.toDp() }
    val screenHeight = with(density) { window.height.toDp() }
    var foldedHeight by remember { mutableStateOf<Dp?>(null) }
    val bottomInset = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    // Only the measured folded card pack plus its actual native toolbar (64dp),
    // drag handle (48dp), small shelf margins and navigation safe area.
    val peek = ((foldedHeight ?: (screenWidth * 0.63f)) + 126.dp + bottomInset)
        .coerceIn(screenHeight * 0.37f, screenHeight * 0.72f)
    val opening by remember(sheetState) { derivedStateOf { sheetState.currentValue == SheetValue.Hidden } }
    val unlockedFacts = if (opening) emptySet() else viewModel.unlockedCityFacts.collectAsStateWithLifecycle().value

    val accountEntry = if (authState is AuthState.LoggedIn) MyPageEntry.ACCOUNT else MyPageEntry.AUTH
    MyPanelPages(prepareAccount = accountEntry) { covered, open ->
        HomePanelSheet(
            sheetState = sheetState,
            onDismiss = onDismiss,
            origin = origin,
            preferredPeekHeight = peek,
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
                    onUnfoldWallet = { scope.launch { sheetState.expand() } },
                    onFoldWallet = { if (sheetState.hasPartiallyExpandedState) scope.launch { sheetState.partialExpand() } },
                    onFoldedWalletHeight = { foldedHeight = it },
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
