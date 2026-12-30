package com.hsr.railfocus.ui.focus

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.MembershipTier
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.history.TrainTicketHelper
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railPress
import com.hsr.railfocus.ui.theme.pressScale
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 高铁车厢席别配置：按常客会员等级自动匹配中国高铁真实排布与对应编组车厢池。
 */
internal enum class HsrCoachClass(
    @StringRes val labelRes: Int,
    val carriagePool: List<Int>,
    val rows: Int,
    val leftColumns: List<String>,
    val rightColumns: List<String>,
    val seatHeightDp: Dp,
) {
    SECOND(
        labelRes = R.string.seat_coach_second,
        carriagePool = listOf(3, 4, 5, 6, 9, 10, 11, 12, 13, 14),
        rows = 5,
        leftColumns = listOf("A", "B", "C"),
        rightColumns = listOf("D", "F"),
        seatHeightDp = 46.dp,
    ),
    FIRST(
        labelRes = R.string.seat_coach_first,
        carriagePool = listOf(2, 7, 15),
        rows = 5,
        leftColumns = listOf("A", "C"),
        rightColumns = listOf("D", "F"),
        seatHeightDp = 48.dp,
    ),
    BUSINESS(
        labelRes = R.string.seat_coach_business,
        carriagePool = listOf(1, 8, 16),
        rows = 4,
        leftColumns = listOf("A"),
        rightColumns = listOf("C", "F"),
        seatHeightDp = 54.dp,
    ),
}

internal fun coachClassForTier(tier: MembershipTier): HsrCoachClass = when (tier) {
    MembershipTier.CLASSIC, MembershipTier.SILVER -> HsrCoachClass.SECOND
    MembershipTier.GOLD -> HsrCoachClass.FIRST
    MembershipTier.PLATINUM, MembershipTier.DIAMOND -> HsrCoachClass.BUSINESS
}

internal fun randomCarriageForCoach(
    coachClass: HsrCoachClass,
    random: kotlin.random.Random = kotlin.random.Random.Default,
): Int = coachClass.carriagePool[random.nextInt(coachClass.carriagePool.size)]

private val ColorEffectSpec = spring<Color>(dampingRatio = 1f, stiffness = 800f)
private val SizeSettleSpec = spring<IntSize>(dampingRatio = 0.78f, stiffness = 420f)

private data class SelectedSeat(
    val row: Int,
    val column: String,
) {
    val rowText: String get() = "%02d".format(row)
    val code: String get() = "$rowText$column"
}

private data class SeatAnchor(
    val positionInRoot: Offset = Offset.Zero,
    val size: IntSize = IntSize.Zero,
)

private fun seatPositionRes(column: String): Int = when (column.uppercase()) {
    "A", "F" -> R.string.seat_pos_window
    "C", "D" -> R.string.seat_pos_aisle
    else -> R.string.seat_pos_middle
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FocusTypeSelectionPopup(
    focusTypes: List<FocusType>,
    destination: DestinationOption? = null,
    membershipTier: MembershipTier = MembershipTier.CLASSIC,
    onFocusTypeSelected: (FocusType, String, String) -> Unit,
    onExitFinished: () -> Unit = {},
    onDismiss: () -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val hero = sharedTransitionScope != null && animatedVisibilityScope != null
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val coachClass = remember(membershipTier) { coachClassForTier(membershipTier) }
    val assignedCarriageNum = rememberSaveable(coachClass.name) { randomCarriageForCoach(coachClass) }
    val displayCarriage = remember(assignedCarriageNum) { "%02d".format(assignedCarriageNum) }
    val shortCarriage = remember(assignedCarriageNum) { assignedCarriageNum.toString() }
    var selectedSeatCode by rememberSaveable(coachClass.name) { mutableStateOf<String?>(null) }
    val selectedSeat by remember(coachClass.name) {
        derivedStateOf {
            selectedSeatCode?.let { code ->
                code.dropLast(1).toIntOrNull()?.let { row -> SelectedSeat(row, code.takeLast(1)) }
            }
        }
    }
    var selectedSeatAnchor by remember { mutableStateOf(SeatAnchor()) }
    var containerOffset by remember { mutableStateOf(Offset.Zero) }
    var isProceedingToSession by remember { mutableStateOf(false) }

    val unknownMark = stringResource(R.string.just_go_unknown_mark)
    val unknownTrain = stringResource(R.string.just_go_unknown_train)
    val routeSummary = remember(destination, unknownMark, unknownTrain) {
        destination?.let { dest ->
            val start = dest.pathStations.firstOrNull() ?: Station.DEFAULT
            if (dest.isJustGo) {
                Triple(unknownTrain, "${start.name} → $unknownMark", 0)
            } else {
                val end = dest.station
                val (_, prefix, _) = TrainTicketHelper.determineTrainSeries(dest.travelTimeMinutes)
                val trainNumber = TrainTicketHelper.synthesizeTrainNumber(
                    prefix = prefix,
                    startStation = start,
                    endStation = end,
                    plannedDurationMin = dest.travelTimeMinutes,
                )
                Triple(trainNumber, "${start.name} → ${end.name}", dest.travelTimeMinutes)
            }
        }
    }

    // 面板自身高度为一个完整行程。拖动时同步更新位置，松手后才交给弹簧。
    val slide = remember { Animatable(if (reduceMotion || hero) 0f else 1f) }
    val sheetScale = remember { Animatable(1f) }
    var sheetHeight by remember { mutableFloatStateOf(1f) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var dismissing by remember { mutableStateOf(false) }
    fun fraction() = (dragFraction ?: slide.value).coerceIn(0f, 1f)

    LaunchedEffect(Unit) {
        if (!reduceMotion && !hero) slide.animateTo(0f, Motion.settle)
    }

    fun dismissSmoothly(velocity: Float = 0f) {
        if (isProceedingToSession || dismissing) return
        dismissing = true
        scope.launch {
            if (!reduceMotion && !hero) {
                slide.snapTo(fraction())
                dragFraction = null
                slide.animateTo(
                    1f,
                    spring(dampingRatio = 1f, stiffness = 520f, visibilityThreshold = 0.002f),
                    initialVelocity = velocity / sheetHeight,
                )
            }
            onDismiss()
        }
    }

    BackHandler(enabled = !isProceedingToSession) {
        if (selectedSeat != null) {
            selectedSeatCode = null
        } else {
            dismissSmoothly()
        }
    }

    val contentScroll = rememberScrollState()
    val hasSeat = selectedSeat != null
    // The compact sheet changes stages rather than layering a popup over the cabin.
    // Always show the beginning of the next stage even if the chosen seat was scrolled off top.
    LaunchedEffect(hasSeat) {
        contentScroll.scrollTo(0)
    }
    val closeSheet by rememberUpdatedState(::dismissSmoothly)
    val sheetScroll = remember(contentScroll, density, reduceMotion) {
        object : NestedScrollConnection {
            // 内容仍能向下拖时优先滚列表。到顶后才把剩余手势交给面板，反向时先复位。
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput ||
                    dismissing || isProceedingToSession || contentScroll.canScrollBackward
                ) return Offset.Zero
                val current = fraction()
                val next = (current + available.y / sheetHeight).coerceIn(0f, 1f)
                if (next == current) return Offset.Zero
                dragFraction = next
                return Offset(0f, (next - current) * sheetHeight)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val position = dragFraction ?: return Velocity.Zero
                if (dismissing || isProceedingToSession) return Velocity.Zero
                val velocity = available.y
                val fling = with(density) { 650.dp.toPx() }
                if (position > 0f && (velocity > fling || (position > 0.30f && velocity > -fling))) {
                    if (selectedSeat != null) {
                        // A downward gesture from the scene stage goes back one step, not out of the booking.
                        selectedSeatCode = null
                        slide.snapTo(if (reduceMotion) 0f else position)
                        dragFraction = null
                        if (!reduceMotion) slide.animateTo(0f, Motion.settle, initialVelocity = velocity / sheetHeight)
                    } else closeSheet(velocity)
                } else {
                    slide.snapTo(if (reduceMotion) 0f else position)
                    dragFraction = null
                    if (position == 0f) return Velocity.Zero
                    if (!reduceMotion) slide.animateTo(0f, Motion.settle, initialVelocity = velocity / sheetHeight)
                }
                return Velocity(0f, velocity)
            }
        }
    }

    val changeSeat = {
        if (!isProceedingToSession) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            selectedSeatCode = null
        }
    }
    val cabinSelected: (SelectedSeat, SeatAnchor) -> Unit = { seat, anchor ->
        if (!isProceedingToSession && !dismissing) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            selectedSeatAnchor = anchor
            selectedSeatCode = seat.code
        }
    }
    val chooseType: (FocusType, SelectedSeat) -> Unit = { type, seat ->
        if (!isProceedingToSession) {
            isProceedingToSession = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            // Preserve the existing boarding-to-check-in overlap and service handoff.
            onFocusTypeSelected(type, seat.code, shortCarriage)
            scope.launch {
                if (!reduceMotion && !hero) {
                    launch { sheetScale.animateTo(0.95f, tween(200, easing = FastOutSlowInEasing)) }
                    slide.animateTo(
                        1f,
                        tween(230, easing = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0f, 0.2f, 1f)),
                    )
                }
                onExitFinished()
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().onGloballyPositioned { containerOffset = it.positionInRoot() },
    ) {
        // One modal layer. The scrim is a sibling, so neither a no-op clickable nor a
        // transparent second modal traps TalkBack actions inside the actual sheet.
        Box(
            Modifier.fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = 0.38f * (1f - fraction())) }
                .clickable(
                    enabled = !isProceedingToSession,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (selectedSeat != null) changeSeat() else dismissSmoothly() },
                )
                .clearAndSetSemantics {},
        )
        val wide = maxWidth >= 720.dp && density.fontScale < 1.35f
        val stackTrainDetails = maxWidth < 350.dp * density.fontScale
        val screenWidthPx = constraints.maxWidth
        val seatCenterX = selectedSeatAnchor.positionInRoot.x - containerOffset.x + selectedSeatAnchor.size.width / 2f
        val pivotFractionX = if (screenWidthPx > 0 && selectedSeatAnchor.size.width > 0) {
            (seatCenterX / screenWidthPx.toFloat()).coerceIn(0.15f, 0.85f)
        } else 0.5f
        val panelTitle = stringResource(if (hasSeat && !wide) R.string.scene_pick_title else R.string.seat_pick_title)

        val surfaceProgress = heroSurfaceProgress(animatedVisibilityScope)
        val surfaceContentAlpha = heroContentOpacity(animatedVisibilityScope)
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = when {
                    wide && hasSeat -> 860.dp
                    !hasSeat -> 460.dp // Keep a wide single-coach panel proportionate to the actual seats.
                    else -> 560.dp
                })
                .fillMaxWidth()
                .wrapContentHeight()
                .heightIn(max = maxHeight * 0.90f)
                .onSizeChanged { sheetHeight = it.height.coerceAtLeast(1).toFloat() }
                .offset { IntOffset(0, (fraction() * sheetHeight).roundToInt()) }
                .graphicsLayer {
                    scaleX = sheetScale.value
                    scaleY = sheetScale.value
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .journeyHeroBounds(sharedTransitionScope, animatedVisibilityScope, "start-journey-button")
                .nestedScroll(sheetScroll)
                // Consume taps on the modal's background, but expose only real controls to accessibility.
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .semantics { paneTitle = panelTitle }
                .testTag("boarding-sheet"),
            shape = if (hero) HeroBoardingShape(surfaceProgress) else RailSmoothShape(36.dp, topOnly = true),
            color = if (hero) lerp(
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.surfaceContainerLow,
                surfaceProgress,
            ) else MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(contentScroll, overscrollEffect = null)
                    .graphicsLayer { alpha = surfaceContentAlpha }
                    // Seat map uses 12dp gutters; preserve the established 20dp header
                    // and scene controls separately, so changing stage never shifts them.
                    .padding(horizontal = 12.dp)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(38.dp, 4.dp).background(
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f), CircleShape,
                    ))
                    if (!hasSeat) {
                        IconButton(
                            onClick = { dismissSmoothly() },
                            modifier = Modifier.align(Alignment.CenterEnd).size(48.dp),
                        ) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                }

                BoardingHeader(
                    routeSummary = routeSummary,
                    displayCarriage = displayCarriage,
                    stackDetails = stackTrainDetails,
                    showTrainPill = !hasSeat || wide,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )

                if (wide && hasSeat) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .padding(top = 16.dp, bottom = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                            HsrCabinMap(coachClass, selectedSeat, cabinSelected)
                        }
                        Box(Modifier.weight(1f)) {
                            selectedSeat?.let { seat ->
                                SceneSelectionContent(
                                    coachClass, displayCarriage, seat, focusTypes,
                                    onChangeSeat = changeSeat,
                                    heroScope = sharedTransitionScope, heroVisibility = animatedVisibilityScope,
                                    onTypeSelected = { chooseType(it, seat) },
                                )
                            }
                        }
                    }
                } else {
                    SharedTransitionLayout(Modifier.fillMaxWidth()) {
                    val seatScope = this
                    AnimatedContent(
                        targetState = selectedSeat,
                        modifier = Modifier.fillMaxWidth(),
                        transitionSpec = {
                            if (reduceMotion) {
                                (fadeIn(snap()) togetherWith fadeOut(snap())).using(null)
                            } else {
                                // Keep the one opaque sheet and the selected-seat shared element.
                                // Finish fading the old grid before revealing scene controls to prevent
                                // their labels from drawing on top of each other.
                                val pivot = TransformOrigin(pivotFractionX, 1f)
                                (fadeIn(tween(150, delayMillis = 110)) + scaleIn(
                                    initialScale = 0.96f,
                                    animationSpec = tween(150, delayMillis = 110, easing = FastOutSlowInEasing),
                                    transformOrigin = pivot,
                                ) togetherWith (fadeOut(tween(90)) + scaleOut(
                                    targetScale = 0.985f, transformOrigin = pivot,
                                ))).using(SizeTransform(clip = true) { _, _ -> SizeSettleSpec })
                            }
                        },
                        contentAlignment = Alignment.TopCenter,
                        label = "boarding-stage",
                    ) { seat ->
                        if (seat == null) {
                            HsrCabinMap(coachClass, selectedSeat, cabinSelected, seatScope, this@AnimatedContent,
                                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
                        } else {
                            SceneSelectionContent(
                                coachClass, displayCarriage, seat, focusTypes,
                                onChangeSeat = changeSeat,
                                heroScope = sharedTransitionScope, heroVisibility = animatedVisibilityScope,
                                seatScope = seatScope, seatVisibility = this@AnimatedContent,
                                modifier = Modifier.padding(horizontal = 8.dp).padding(top = 16.dp, bottom = 20.dp),
                                onTypeSelected = { if (selectedSeat == seat) chooseType(it, seat) },
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardingHeader(
    routeSummary: Triple<String, String, Int>?,
    displayCarriage: String,
    stackDetails: Boolean,
    showTrainPill: Boolean,
    modifier: Modifier = Modifier,
) {
    val carriage = stringResource(R.string.seat_cabin_number, displayCarriage)
    val detailStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    val detailColor = MaterialTheme.colorScheme.onSurfaceVariant
    // The actual route, not another screen title, anchors seat selection opposite the train.
    val prominentRoute = showTrainPill && routeSummary != null
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = routeSummary?.second ?: stringResource(R.string.seat_pick_subtitle),
                style = if (prominentRoute) {
                    // Large-font narrow windows already stack train details. Keep the
                    // actual text scaled, but use Material's next role and balanced wrapping
                    // to avoid stranding one ideograph on its own line.
                    val role = if (stackDetails) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium
                    role.copy(fontWeight = FontWeight.SemiBold, lineBreak = LineBreak.Heading)
                } else MaterialTheme.typography.bodyMedium,
                color = if (prominentRoute) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("boarding-route-identity"),
            )
        }

        if (showTrainPill) {
            Spacer(modifier = Modifier.width(12.dp))
        }
        if (showTrainPill && routeSummary != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.testTag("boarding-train-identity"),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        BulletTrainIcon(
                            size = 14.dp,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = routeSummary.first,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Black,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    val duration = if (routeSummary.third > 0) {
                        stringResource(R.string.seat_route_duration, routeSummary.third)
                    } else {
                        stringResource(R.string.just_go_unknown_mark)
                    }
                    Text(
                        text = if (stackDetails) "$carriage\n$duration" else "$carriage · $duration",
                        style = detailStyle,
                        color = detailColor,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else if (showTrainPill) {
            Text(carriage, style = detailStyle, color = detailColor)
        }
    }
}

private val WindowWidth = 10.dp

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun HsrCabinMap(
    coachClass: HsrCoachClass,
    selectedSeat: SelectedSeat?,
    onSeatSelected: (SelectedSeat, SeatAnchor) -> Unit,
    seatScope: SharedTransitionScope? = null,
    seatVisibility: AnimatedVisibilityScope? = null,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val isBusiness = coachClass == HsrCoachClass.BUSINESS
    val accentColor = if (isBusiness) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val accentContainer = if (isBusiness) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer
    val onAccentContainer = if (isBusiness) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer

    val night = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val hullColor = if (night) CabinLight.copy(alpha = 0.035f).compositeOver(surface) else surface
    val aisleBackground = if (night) {
        // 柔光跟随排号列，绘制在两侧座位下方，避免改变座位填色。
        Modifier
            .zIndex(-1f)
            .dropShadow(CircleShape, Shadow(radius = 14.dp, color = AisleLight.copy(alpha = 0.13f)))
    } else {
        Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.82f), CircleShape)
    }
    val rowLabel = MaterialTheme.colorScheme.onSurfaceVariant
    val rowLabelColor = if (night) lerp(rowLabel, AisleLight, 0.4f) else rowLabel

    // 夜间车窗位置显示整排的常亮阅读灯，选座时保留暖色。
    val windowSelection = if (night) null else selectedSeat
    val windowIdleColor = if (night) {
        CabinLight.copy(alpha = 0.68f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }
    val upholstery = lerp(MaterialTheme.colorScheme.surfaceContainerHighest, accentColor, 0.09f)
    val idleSeatColor = if (night) CabinLight.copy(alpha = 0.055f).compositeOver(upholstery) else upholstery

    // Use the room in the actual boarding sheet, not a small second card surrounded by
    // margins. Cap only genuinely wide layouts to retain believable coach proportions.
    val cabinMaxWidth = when (coachClass) {
        HsrCoachClass.SECOND -> 400.dp
        HsrCoachClass.FIRST -> 390.dp
        HsrCoachClass.BUSINESS -> 360.dp
    }
    val cabinShape = RailSmoothShape(18.dp)

    Column(
        modifier = modifier
            .widthIn(max = cabinMaxWidth)
            .fillMaxWidth()
            .testTag("boarding-cabin-grid")
            // The normal sheet is the surface; the night carriage keeps its warm physical glow.
            .then(if (night) Modifier.clip(cabinShape).background(hullColor, cabinShape) else Modifier)
            .padding(horizontal = 1.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 切换席别时车厢排布柔和过渡（3+2 <-> 2+2 <-> 1+2）
        AnimatedContent(
            targetState = coachClass,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(tween(Motion.Instant)) togetherWith fadeOut(tween(Motion.Instant))
                } else {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                }
            },
            label = "coach_layout_switch",
        ) { activeCoach ->
            val columns = activeCoach.leftColumns + activeCoach.rightColumns
            val rowHeight = activeCoach.seatHeightDp + 12.dp

            // 车窗、过道按实际宽度排版，左右所有座位列均分剩余宽度。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (night) Modifier.readingLights(activeCoach.rows) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WindowColumn(activeCoach, columns.first(), windowSelection, accentColor, windowIdleColor, rowHeight)
                columns.forEachIndexed { index, column ->
                    if (index == activeCoach.leftColumns.size) {
                        Column(
                            modifier = Modifier
                                .widthIn(min = 30.dp)
                                .padding(horizontal = 2.dp)
                                .then(aisleBackground),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            for (row in 1..activeCoach.rows) {
                                val active = selectedSeat?.row == row
                                val pillColor by animateColorAsState(
                                    targetValue = if (active) accentContainer else Color.Transparent,
                                    animationSpec = if (reduceMotion) tween(Motion.Instant) else ColorEffectSpec,
                                    label = "row_pill_bg",
                                )
                                Box(
                                    modifier = Modifier.height(rowHeight),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = remember(row) { "%02d".format(row) },
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = if (active) FontWeight.Black else FontWeight.Medium,
                                        color = if (active) onAccentContainer else rowLabelColor,
                                        modifier = Modifier
                                            .background(pillColor, CircleShape)
                                            .padding(horizontal = 3.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        for (row in 1..activeCoach.rows) {
                            val seat = remember(row, column) { SelectedSeat(row, column) }
                            HsrSeatTile(
                                label = column,
                                seatCode = seat.code,
                                coachClass = activeCoach,
                                idleColor = idleSeatColor,
                                isSelected = selectedSeat == seat,
                                onClick = { anchor -> onSeatSelected(seat, anchor) },
                                modifier = Modifier.fillMaxWidth().height(rowHeight),
                                seatScope = seatScope, seatVisibility = seatVisibility,
                            )
                        }
                    }
                }
                WindowColumn(activeCoach, columns.last(), windowSelection, accentColor, windowIdleColor, rowHeight)
            }
        }
    }
}

/** 复用同一束暖光，画在每排两侧的座位下层，保持字母和选中色清晰。 */
private fun Modifier.readingLights(rows: Int) = drawWithCache {
    val rowHeight = size.height / rows
    val inset = WindowWidth.toPx() / 2
    val radius = rowHeight * 0.58f
    val glow = Brush.radialGradient(
        0f to CabinLight.copy(alpha = 0.24f),
        0.45f to CabinLight.copy(alpha = 0.085f),
        1f to CabinLight.copy(alpha = 0f),
        center = Offset.Zero,
        radius = radius,
    )
    onDrawBehind {
        repeat(rows) { row ->
            val y = (row + 0.5f) * rowHeight
            translate(inset, y) { drawCircle(glow, radius, Offset.Zero) }
            translate(size.width - inset, y) { drawCircle(glow, radius, Offset.Zero) }
        }
    }
}

@Composable
private fun WindowColumn(
    coach: HsrCoachClass,
    column: String,
    selectedSeat: SelectedSeat?,
    accentColor: Color,
    idleColor: Color,
    rowHeight: Dp,
) {
    Column {
        for (row in 1..coach.rows) {
            val active = selectedSeat?.row == row
            CabinWindowTick(
                isWindowSeatSelected = active && selectedSeat.column == column,
                isRowSelected = active,
                accentColor = accentColor,
                idleColor = idleColor,
                modifier = Modifier.size(WindowWidth, rowHeight),
            )
        }
    }
}

@Composable
private fun CabinWindowTick(
    isWindowSeatSelected: Boolean,
    isRowSelected: Boolean,
    accentColor: Color,
    idleColor: Color,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val tickColor by animateColorAsState(
        targetValue = when {
            isWindowSeatSelected -> accentColor
            isRowSelected -> accentColor.copy(alpha = 0.32f)
            else -> idleColor
        },
        animationSpec = if (reduceMotion) tween(Motion.Instant) else ColorEffectSpec,
        label = "window_tick_color",
    )
    val tickHeight by animateDpAsState(
        targetValue = if (isWindowSeatSelected) 30.dp else 22.dp,
        animationSpec = if (reduceMotion) tween(Motion.Instant) else spring(dampingRatio = 0.68f, stiffness = 500f),
        label = "window_tick_height",
    )
    val tickWidth by animateDpAsState(
        targetValue = if (isWindowSeatSelected) 5.dp else 3.5.dp,
        animationSpec = if (reduceMotion) tween(Motion.Instant) else spring(dampingRatio = 0.68f, stiffness = 500f),
        label = "window_tick_width",
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = tickWidth, height = tickHeight)
                .background(tickColor, CircleShape),
        )
    }
}

/** 整格可点，按压只缩放座位色块。 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun HsrSeatTile(
    label: String,
    seatCode: String,
    coachClass: HsrCoachClass,
    idleColor: Color,
    isSelected: Boolean,
    onClick: (SeatAnchor) -> Unit,
    modifier: Modifier = Modifier,
    seatScope: SharedTransitionScope? = null,
    seatVisibility: AnimatedVisibilityScope? = null,
) {
    val colors = MaterialTheme.colorScheme
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val business = coachClass == HsrCoachClass.BUSINESS
    var currentAnchor by remember { mutableStateOf(SeatAnchor()) }

    val accent = if (business) colors.tertiary else colors.primary
    val seatColor by animateColorAsState(
        targetValue = if (isSelected) accent else idleColor,
        animationSpec = if (reduceMotion) tween(Motion.Instant) else ColorEffectSpec,
        label = "seat_fill",
    )
    val labelColor by animateColorAsState(
        targetValue = when {
            !isSelected -> colors.onSurface
            business -> colors.onTertiary
            else -> colors.onPrimary
        },
        animationSpec = if (reduceMotion) tween(Motion.Instant) else ColorEffectSpec,
        label = "seat_letter",
    )
    val seatDesc = stringResource(R.string.seat_label, seatCode)
    val posDesc = stringResource(seatPositionRes(label))

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                currentAnchor = SeatAnchor(coords.positionInRoot(), coords.size)
            }
            .semantics {
                selected = isSelected
                contentDescription = "$seatDesc $posDesc"
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = { onClick(currentAnchor) },
            )
            .padding(horizontal = 2.5.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("boarding-seat-face-${seatCode}")
                .journeyHeroBounds(seatScope, seatVisibility, "boarding-seat-${seatCode}")
                .pressScale(interactionSource, pressedScale = 0.93f)
                .background(seatColor, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
                color = labelColor,
            )
        }
    }
}

/** Scene choices are content of the current boarding surface, never a second popup. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SceneSelectionContent(
    coachClass: HsrCoachClass,
    displayCarriage: String,
    seat: SelectedSeat,
    focusTypes: List<FocusType>,
    onChangeSeat: () -> Unit,
    onTypeSelected: (FocusType) -> Unit,
    heroScope: SharedTransitionScope? = null,
    heroVisibility: AnimatedVisibilityScope? = null,
    seatScope: SharedTransitionScope? = null,
    seatVisibility: AnimatedVisibilityScope? = null,
    modifier: Modifier = Modifier,
) {
    val isBusiness = coachClass == HsrCoachClass.BUSINESS
    val badgeBg = if (isBusiness) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer
    val badgeFg = if (isBusiness) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
    val density = LocalDensity.current
    Column(
        modifier = modifier.fillMaxWidth().testTag("boarding-scene-content"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // The selected seat remains a readable anchor, even after the seat map is no longer shown.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 310.dp * density.fontScale
            val badge: @Composable () -> Unit = {
                Surface(
                    shape = RailSmoothShape(20.dp),
                    color = badgeBg,
                    contentColor = badgeFg,
                    modifier = Modifier.testTag("boarding-seat-badge")
                        .journeyHeroBounds(seatScope, seatVisibility, "boarding-seat-${seat.code}")
                        .journeyHeroBounds(heroScope, heroVisibility, "journey-hero-seat", 1f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BulletTrainIcon(size = 20.dp, tint = badgeFg)
                        Column {
                            Text(
                                stringResource(R.string.ticket_seat_format, displayCarriage, seat.code),
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Black,
                            )
                            Text(stringResource(coachClass.labelRes), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            val swapButton: @Composable () -> Unit = {
                FilledTonalButton(onClick = onChangeSeat, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.boarding_change_seat))
                }
            }
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    badge()
                    swapButton()
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    badge()
                    swapButton()
                }
            }
        }
        Text(
            text = stringResource(R.string.focus_name_visibility),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth < 280.dp * density.fontScale) 1 else 2
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                focusTypes.chunked(columns).forEach { group ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        group.forEach { type ->
                            Box(Modifier.weight(1f)) {
                                ExpressiveTypeChip(type = type, onClick = { onTypeSelected(type) },
                                    modifier = Modifier.journeyHeroBounds(heroScope, heroVisibility, "journey-hero-mode-${type.id}", 1f))
                            }
                        }
                        repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpressiveTypeChip(
    type: FocusType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .railPress(interactionSource, RailSmoothShape(20.dp)),
        shape = RailSmoothShape(20.dp),
        // 专注场景保留各自原始配色，纯色调表面无多余边框
        color = type.containerColor,
        contentColor = type.color,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = type.icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = type.color,
            )
            Text(
                text = type.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = type.color,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
