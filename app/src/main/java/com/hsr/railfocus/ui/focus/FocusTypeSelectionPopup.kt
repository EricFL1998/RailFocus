package com.hsr.railfocus.ui.focus

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Path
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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

@Composable
fun FocusTypeSelectionPopup(
    focusTypes: List<FocusType>,
    destination: DestinationOption? = null,
    membershipTier: MembershipTier = MembershipTier.CLASSIC,
    onFocusTypeSelected: (FocusType, String, String) -> Unit,
    onExitFinished: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val coachClass = remember(membershipTier) { coachClassForTier(membershipTier) }
    val assignedCarriageNum = remember(coachClass) { randomCarriageForCoach(coachClass) }
    val displayCarriage = remember(assignedCarriageNum) { "%02d".format(assignedCarriageNum) }
    val shortCarriage = remember(assignedCarriageNum) { assignedCarriageNum.toString() }
    var selectedSeat by remember { mutableStateOf<SelectedSeat?>(null) }
    var selectedSeatAnchor by remember { mutableStateOf(SeatAnchor()) }
    var containerOffset by remember { mutableStateOf(Offset.Zero) }
    var popupSize by remember { mutableStateOf(IntSize.Zero) }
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
    val slide = remember { Animatable(if (reduceMotion) 0f else 1f) }
    val sheetScale = remember { Animatable(1f) }
    var sheetHeight by remember { mutableFloatStateOf(1f) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var dismissing by remember { mutableStateOf(false) }
    fun fraction() = (dragFraction ?: slide.value).coerceIn(0f, 1f)

    LaunchedEffect(Unit) {
        if (!reduceMotion) slide.animateTo(0f, Motion.settle)
    }

    fun dismissSmoothly(velocity: Float = 0f) {
        if (isProceedingToSession || dismissing) return
        dismissing = true
        scope.launch {
            if (!reduceMotion) {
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
            selectedSeat = null
        } else {
            dismissSmoothly()
        }
    }

    val contentScroll = rememberScrollState()
    val closeSheet by rememberUpdatedState(::dismissSmoothly)
    val sheetScroll = remember(contentScroll, density, reduceMotion) {
        object : NestedScrollConnection {
            // 内容仍能向下拖时优先滚列表。到顶后才把剩余手势交给面板，反向时先复位。
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || selectedSeat != null ||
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
                    closeSheet(velocity)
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.38f * (1f - fraction())) }
            .onGloballyPositioned { containerOffset = it.positionInRoot() }
            .clickable(
                enabled = !isProceedingToSession,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissSmoothly() },
            ),
    ) {
        val statusBarTopPx = WindowInsets.statusBars.getTop(density)
        val screenWidthPx = constraints.maxWidth
        val screenHeightPx = constraints.maxHeight
        val stackTrainDetails = maxWidth < 312.dp * density.fontScale

        // 底部高铁选座抽屉
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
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
                .nestedScroll(sheetScroll)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = RailSmoothShape(36.dp, topOnly = true),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(
                        animationSpec = if (reduceMotion) tween(Motion.Instant) else SizeSettleSpec,
                    )
                    .verticalScroll(contentScroll, overscrollEffect = null)
                    .padding(horizontal = 22.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                // M3E 底部抽屉手柄
                Box(
                    modifier = Modifier
                        .size(38.dp, 4.dp)
                        .background(
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                            CircleShape,
                        ),
                )

                Spacer(modifier = Modifier.height(18.dp))

                BoardingHeader(
                    routeSummary = routeSummary,
                    displayCarriage = displayCarriage,
                    stackDetails = stackTrainDetails,
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 核心视觉：高铁车厢平面选座图（按常客等级自动升舱并随机分配编组车厢）
                HsrCabinMap(
                    coachClass = coachClass,
                    selectedSeat = selectedSeat,
                    onSeatSelected = { seat, anchor ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedSeat = seat
                        selectedSeatAnchor = anchor
                    },
                )
            }
        }

        // --- 锚定在选中座位正上方的专注场景浮层（置于 Surface 外部防止裁剪） ---
        val seatRelX = selectedSeatAnchor.positionInRoot.x - containerOffset.x
        val seatCenterX = seatRelX + selectedSeatAnchor.size.width / 2f
        val pivotFractionX = if (screenWidthPx > 0) {
            (seatCenterX / screenWidthPx.toFloat()).coerceIn(0.18f, 0.82f)
        } else {
            0.5f
        }

        // 透明外点关闭层（无额外遮罩）
        if (selectedSeat != null && !isProceedingToSession) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { selectedSeat = null },
                    ),
            )
        }

        AnimatedVisibility(
            visible = selectedSeat != null && !isProceedingToSession,
            enter = if (reduceMotion) {
                fadeIn(tween(Motion.Instant))
            } else {
                fadeIn(tween(150)) + scaleIn(
                    initialScale = 0.82f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
                    transformOrigin = TransformOrigin(pivotFractionX, 1f),
                )
            },
            exit = if (reduceMotion) {
                fadeOut(tween(Motion.Instant))
            } else {
                fadeOut(tween(110)) + scaleOut(
                    targetScale = 0.90f,
                    transformOrigin = TransformOrigin(pivotFractionX, 1f),
                )
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            selectedSeat?.let { seat ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val horizontalPadPx = with(density) { 20.dp.roundToPx() }
                    val gapAboveSeatPx = with(density) { 12.dp.roundToPx() }
                    val minTopPx = statusBarTopPx + with(density) { 16.dp.roundToPx() }
                    val fallbackPopupH = with(density) { 268.dp.roundToPx() }

                    Box(
                        modifier = Modifier
                            .offset {
                                val actualH = if (popupSize.height > 0) popupSize.height else fallbackPopupH
                                val seatTopRelY = selectedSeatAnchor.positionInRoot.y - containerOffset.y
                                val desiredY = (seatTopRelY - actualH - gapAboveSeatPx).roundToInt()
                                val maxBottomY = (screenHeightPx - actualH - with(density) { 24.dp.roundToPx() })
                                    .coerceAtLeast(minTopPx)
                                val clampedY = desiredY.coerceIn(minTopPx, maxBottomY)
                                IntOffset(0, clampedY)
                            }
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .onSizeChanged { popupSize = it },
                        contentAlignment = Alignment.Center,
                    ) {
                        val pointerOffsetX = (seatCenterX - horizontalPadPx).coerceAtLeast(0f)
                        FocusSceneAnchoredPopup(
                            coachClass = coachClass,
                            displayCarriage = displayCarriage,
                            seat = seat,
                            focusTypes = focusTypes,
                            pointerXInCardPx = pointerOffsetX,
                            onTypeSelected = { type ->
                                if (isProceedingToSession) return@FocusSceneAnchoredPopup
                                isProceedingToSession = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                // 立刻通知外层切换至 CheckIn，使车票在选座抽屉退场半程时顺势弹起，
                                // 遮罩同步淡出与车票遮罩互补，彻底消除闪烁和空场。
                                onFocusTypeSelected(type, seat.code, shortCarriage)
                                scope.launch {
                                    if (!reduceMotion) {
                                        launch { sheetScale.animateTo(0.95f, tween(200, easing = FastOutSlowInEasing)) }
                                        slide.animateTo(
                                            1f,
                                            tween(230, easing = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0f, 0.2f, 1f)),
                                        )
                                    }
                                    onExitFinished()
                                }
                            },
                        )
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
) {
    val carriage = stringResource(R.string.seat_cabin_number, displayCarriage)
    val detailStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    val detailColor = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.seat_pick_title),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.8).sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = routeSummary?.second ?: stringResource(R.string.seat_pick_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.width(12.dp))
        if (routeSummary != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
        } else {
            Text(carriage, style = detailStyle, color = detailColor)
        }
    }
}

private val WindowWidth = 16.dp

@Composable
private fun HsrCabinMap(
    coachClass: HsrCoachClass,
    selectedSeat: SelectedSeat?,
    onSeatSelected: (SelectedSeat, SeatAnchor) -> Unit,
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

    // 5 列各 48dp，另留 36dp 过道、两侧车窗和内边距，宽屏上也保持纵向车厢比例。
    val cabinMaxWidth = 328.dp
    val cabinShape = RailSmoothShape(28.dp)

    Column(
        modifier = Modifier
            .widthIn(max = cabinMaxWidth)
            .fillMaxWidth()
            .clip(cabinShape)
            .background(hullColor, cabinShape)
            .padding(horizontal = 10.dp, vertical = 16.dp),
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
                                .widthIn(min = 36.dp)
                                .padding(horizontal = 3.dp)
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
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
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
@Composable
private fun HsrSeatTile(
    label: String,
    seatCode: String,
    coachClass: HsrCoachClass,
    idleColor: Color,
    isSelected: Boolean,
    onClick: (SeatAnchor) -> Unit,
    modifier: Modifier = Modifier,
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
            .padding(horizontal = 4.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = coachClass.seatHeightDp + if (business) 12.dp else 4.dp)
                .fillMaxSize()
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

/**
 * 锚定在选中座位正上方的 M3E 专注场景浮层，底部带柔和小尖角指向所选座位。
 */
@Composable
private fun FocusSceneAnchoredPopup(
    coachClass: HsrCoachClass,
    displayCarriage: String,
    seat: SelectedSeat,
    focusTypes: List<FocusType>,
    pointerXInCardPx: Float,
    onTypeSelected: (FocusType) -> Unit,
) {
    val isBusiness = coachClass == HsrCoachClass.BUSINESS
    val badgeBg = if (isBusiness) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer
    val badgeFg = if (isBusiness) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
    val cardColor = MaterialTheme.colorScheme.surfaceContainerHigh

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = RailSmoothShape(30.dp),
            color = cardColor,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = badgeBg,
                        contentColor = badgeFg,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            BulletTrainIcon(size = 13.dp, tint = badgeFg)
                            Text(
                                text = stringResource(
                                    R.string.ticket_seat_format,
                                    displayCarriage,
                                    seat.code,
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }

                    Text(
                        text = stringResource(coachClass.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.scene_pick_title),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Text(
                    text = stringResource(R.string.focus_name_visibility),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))

                val chunkedTypes = focusTypes.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    chunkedTypes.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEach { type ->
                                Box(modifier = Modifier.weight(1f)) {
                                    ExpressiveTypeChip(
                                        type = type,
                                        onClick = { onTypeSelected(type) },
                                    )
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // 柔和圆角小指示角：对准所点座位的水平中心
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .drawBehind {
                    val safeMargin = 38.dp.toPx()
                    val cx = pointerXInCardPx.coerceIn(safeMargin, (size.width - safeMargin).coerceAtLeast(safeMargin))
                    val halfW = 10.dp.toPx()
                    val tipY = size.height
                    val pointerPath = Path().apply {
                        moveTo(cx - halfW, 0f)
                        quadraticTo(cx - halfW * 0.35f, 0f, cx - 2.dp.toPx(), tipY - 2.dp.toPx())
                        quadraticTo(cx, tipY, cx + 2.dp.toPx(), tipY - 2.dp.toPx())
                        quadraticTo(cx + halfW * 0.35f, 0f, cx + halfW, 0f)
                        close()
                    }
                    drawPath(path = pointerPath, color = cardColor)
                },
        )
    }
}

@Composable
private fun ExpressiveTypeChip(
    type: FocusType,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
