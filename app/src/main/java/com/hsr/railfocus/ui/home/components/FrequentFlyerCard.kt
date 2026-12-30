package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.domain.model.FrequentFlyerState
import com.hsr.railfocus.domain.model.MembershipTier
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/** ISO/IEC 7810 ID-1 实体金属卡标准比例 (85.60mm × 53.98mm) */
internal const val CardAspectRatio = 1.586f
internal val CardContentInset = 22.dp
internal val CardCornerRadius = 16.dp
internal val CardShape = RoundedCornerShape(CardCornerRadius)

internal const val MaxCardTiltYDeg = 28f
internal const val MaxCardTiltXDeg = 22f
internal const val MaxCardRollZDeg = 2.6f
private const val HoldEngageMillis = 120L

/**
 * 3D 拖拽姿态快照：纯数学计算，无 Android 依赖，便于单测验证方向与阻尼曲线。
 */
internal data class CardDragPose(
    val tiltXDeg: Float,
    val tiltYDeg: Float,
    val rollZDeg: Float,
    val offsetXPx: Float,
    val offsetYPx: Float,
)

/**
 * 根据按压点与累计拖拽位移计算弹性 3D 倾斜角与浮空跟随位移。
 *
 * Android graphicsLayer 约定：
 * - rotationY > 0：右侧退入屏幕、左侧朝向观众（向右拖拽时卡面朝右转向）
 * - rotationX < 0：底边退入屏幕、顶边朝向观众（向下拖拽时卡面朝下俯倾）
 */
internal fun computeCardDragPose(
    dragX: Float,
    dragY: Float,
    touchNormX: Float,
    touchNormY: Float,
    cardWidthPx: Float,
    cardHeightPx: Float,
    maxOffsetXPx: Float,
    maxOffsetYPx: Float,
): CardDragPose {
    val safeW = cardWidthPx.coerceAtLeast(1f)
    val safeH = cardHeightPx.coerceAtLeast(1f)
    val clampedNormX = touchNormX.coerceIn(-1f, 1f)
    val clampedNormY = touchNormY.coerceIn(-1f, 1f)

    val leverX = clampedNormX * (safeW * 0.14f)
    val leverY = clampedNormY * (safeH * 0.14f)

    val tiltY = MaxCardTiltYDeg * tanh(((dragX + leverX) / (safeW * 0.40f)).toDouble()).toFloat()
    val tiltX = -MaxCardTiltXDeg * tanh(((dragY + leverY) / (safeH * 0.42f)).toDouble()).toFloat()
    val rollZ = MaxCardRollZDeg * tanh(((dragX * clampedNormY - dragY * clampedNormX) / (safeW * 0.85f)).toDouble()).toFloat()

    val offsetX = maxOffsetXPx * tanh((dragX / (safeW * 0.46f)).toDouble()).toFloat()
    val offsetY = maxOffsetYPx * tanh((dragY / (safeH * 0.50f)).toDouble()).toFloat()

    return CardDragPose(
        tiltXDeg = tiltX,
        tiltYDeg = tiltY,
        rollZDeg = rollZ,
        offsetXPx = offsetX,
        offsetYPx = offsetY,
    )
}

/** 计算立体金属卡芯（厚度侧边）相对卡面的偏移像素。 */
internal fun computeCardSlabOffset(
    tiltXDeg: Float,
    tiltYDeg: Float,
    thicknessPx: Float,
): Offset {
    val radY = Math.toRadians(tiltYDeg.toDouble())
    val radX = Math.toRadians(tiltXDeg.toDouble())
    return Offset(
        x = -thicknessPx * sin(radY).toFloat(),
        y = thicknessPx * sin(radX).toFloat(),
    )
}

/** 同一光源在卡面、蚀刻纹、烫印和倒角上的投影。中心为卡片内的相对坐标。 */
internal data class CardReflection(
    val center: Offset,
    val slope: Float,
    val strength: Float,
    val grazing: Float,
)

internal fun computeCardReflection(
    tiltXDeg: Float,
    tiltYDeg: Float,
    liftProgress: Float,
    idleDrift: Float = 0f,
): CardReflection {
    // 抬升量两端的斜率为零，松手落下时滤掉倾角弹簧越过零点的余振。
    val lift = liftProgress.coerceIn(0f, 1f)
    val weight = lift * lift * (3f - 2f * lift)
    val nx = (tiltYDeg / MaxCardTiltYDeg).coerceIn(-1f, 1f) * weight
    val ny = (tiltXDeg / MaxCardTiltXDeg).coerceIn(-1f, 1f) * weight
    val drift = idleDrift.coerceIn(-1f, 1f) * (1f - weight)
    return CardReflection(
        center = Offset(
            x = 0.61f - 0.47f * nx + 0.09f * drift,
            y = 0.40f + 0.43f * ny - 0.03f * drift,
        ),
        slope = 0.48f + 0.27f * ny - 0.08f * nx,
        strength = weight,
        grazing = (nx * nx + ny * ny).coerceAtMost(1f),
    )
}

private enum class CardGestureOutcome {
    ReleasedBeforeEngage,
    Drag3DHold,
    Drag3DHorizontal,
    YieldToScroll,
    Cancelled,
}

/**
 * 金属常客卡。按住或横向滑动后跟随手指倾斜，松手时回弹，纵向滚动交给父容器。
 */
@Composable
fun FrequentFlyerCard(
    flyerState: FrequentFlyerState,
    modifier: Modifier = Modifier,
    animateSheen: Boolean = true,
    onInteractionActiveChanged: (Boolean) -> Unit = {},
) {
    val tier = flyerState.tier
    val style = remember(tier) { metalCardStyleFor(tier) }
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // 全部 3D 动画状态仅在 graphicsLayer 与 draw 阶段读取，拖拽期间零重组
    val tiltX = remember { Animatable(0f) }
    val tiltY = remember { Animatable(0f) }
    val rollZ = remember { Animatable(0f) }
    val dragOffsetX = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }

    var isActivelyDragging by remember { mutableStateOf(false) }

    val rawTargets = remember { DragTargetHolder() }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(isActivelyDragging, reduceMotion) {
        if (!isActivelyDragging) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            val factor = withFrameNanos { now ->
                val dtSec = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now
                if (reduceMotion) 1f else 1f - exp(-dtSec * 26f)
            }
            tiltX.snapTo(tiltX.value + (rawTargets.tiltX - tiltX.value) * factor)
            tiltY.snapTo(tiltY.value + (rawTargets.tiltY - tiltY.value) * factor)
            rollZ.snapTo(rollZ.value + (rawTargets.rollZ - rollZ.value) * factor)
            dragOffsetX.snapTo(dragOffsetX.value + (rawTargets.offsetX - dragOffsetX.value) * factor)
            dragOffsetY.snapTo(dragOffsetY.value + (rawTargets.offsetY - dragOffsetY.value) * factor)
        }
    }

    // 从静态卡面的中点起步。票夹盖住卡片时只保存相位，返回后沿原方向继续。
    var pausedPhase by remember { mutableFloatStateOf(0f) }
    val idlePhase = if (reduceMotion || !animateSheen) {
        null
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "card_idle_sheen")
        val phase = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(13_600, easing = LinearEasing)),
            label = "idle_sheen_phase",
        )
        DisposableEffect(phase) {
            onDispose { pausedPhase = (pausedPhase + phase.value) % 1f }
        }
        phase
    }

    fun releaseDragToOrigin() {
        isActivelyDragging = false
        settleJob?.cancel()
        settleJob = scope.launch {
            val settleSpec = if (reduceMotion) {
                tween<Float>(160)
            } else {
                spring(dampingRatio = 0.56f, stiffness = 340f)
            }
            val liftSpec = if (reduceMotion) {
                tween<Float>(140)
            } else {
                spring(dampingRatio = 0.74f, stiffness = 420f)
            }
            val j1 = launch { tiltX.animateTo(0f, settleSpec) }
            val j2 = launch { tiltY.animateTo(0f, settleSpec) }
            val j3 = launch { rollZ.animateTo(0f, settleSpec) }
            val j4 = launch { dragOffsetX.animateTo(0f, settleSpec) }
            val j5 = launch { dragOffsetY.animateTo(0f, settleSpec) }
            val j6 = launch { lift.animateTo(0f, liftSpec) }
            j1.join(); j2.join(); j3.join(); j4.join(); j5.join(); j6.join()
            if (!isActivelyDragging) onInteractionActiveChanged(false)
        }
    }

    val tierTitleText = stringResource(tier.titleRes)
    val maxOffsetXPx = with(density) { 12.dp.toPx() }
    val maxOffsetYPx = with(density) { 16.dp.toPx() }
    val slabThicknessPx = with(density) { 3.5.dp.toPx() }
    val cameraDistancePx = 14f * density.density
    val reflection = remember(idlePhase) {
        {
            val phase = pausedPhase + (idlePhase?.value ?: 0f)
            computeCardReflection(tiltX.value, tiltY.value, lift.value, sin(2f * PI.toFloat() * phase))
        }
    }

    // 外层容器保持静止几何边界承接触摸坐标，防止 3D 变换干扰手指采样
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(CardAspectRatio)
            .semantics {
                contentDescription = tierTitleText
            }
            .pointerInput(reduceMotion, maxOffsetXPx, maxOffsetYPx) {
                val touchSlop = viewConfiguration.touchSlop

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val downPos = down.position
                    val cardW = size.width.toFloat().coerceAtLeast(1f)
                    val cardH = size.height.toFloat().coerceAtLeast(1f)
                    val touchNormX = ((downPos.x / cardW) * 2f - 1f).coerceIn(-1f, 1f)
                    val touchNormY = ((downPos.y / cardH) * 2f - 1f).coerceIn(-1f, 1f)

                    var currentPos = downPos

                    // 阶段 1：120ms 内分辨纵向滚动让出、横向立即拖拽或按住进入 3D 拖拽（短点不翻页）
                    val outcome = withTimeoutOrNull(HoldEngageMillis) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId }
                                ?: return@withTimeoutOrNull CardGestureOutcome.Cancelled
                            if (!change.pressed) {
                                return@withTimeoutOrNull CardGestureOutcome.ReleasedBeforeEngage
                            }
                            currentPos = change.position
                            val delta = currentPos - downPos
                            if (delta.getDistance() > touchSlop) {
                                return@withTimeoutOrNull if (abs(delta.x) > abs(delta.y) * 1.15f) {
                                    change.consume()
                                    CardGestureOutcome.Drag3DHorizontal
                                } else {
                                    CardGestureOutcome.YieldToScroll
                                }
                            }
                        }
                    } ?: CardGestureOutcome.Drag3DHold

                    when (outcome) {
                        CardGestureOutcome.ReleasedBeforeEngage,
                        CardGestureOutcome.YieldToScroll,
                        CardGestureOutcome.Cancelled,
                        -> return@awaitEachGesture

                        CardGestureOutcome.Drag3DHold, CardGestureOutcome.Drag3DHorizontal -> {
                            settleJob?.cancel()
                            onInteractionActiveChanged(true)
                            haptic.performHapticFeedback(
                                if (outcome == CardGestureOutcome.Drag3DHold) {
                                    HapticFeedbackType.LongPress
                                } else {
                                    HapticFeedbackType.TextHandleMove
                                },
                            )

                            val initialDelta = currentPos - downPos
                            val initialPose = computeCardDragPose(
                                dragX = initialDelta.x,
                                dragY = initialDelta.y,
                                touchNormX = touchNormX,
                                touchNormY = touchNormY,
                                cardWidthPx = cardW,
                                cardHeightPx = cardH,
                                maxOffsetXPx = maxOffsetXPx,
                                maxOffsetYPx = maxOffsetYPx,
                            )
                            rawTargets.set(initialPose)
                            isActivelyDragging = true
                            scope.launch {
                                lift.animateTo(
                                    1f,
                                    if (reduceMotion) tween(100) else spring(dampingRatio = 0.62f, stiffness = 520f),
                                )
                            }

                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                change.consume()
                                currentPos = change.position
                                val delta = currentPos - downPos
                                val pose = computeCardDragPose(
                                    dragX = delta.x,
                                    dragY = delta.y,
                                    touchNormX = touchNormX,
                                    touchNormY = touchNormY,
                                    cardWidthPx = cardW,
                                    cardHeightPx = cardH,
                                    maxOffsetXPx = maxOffsetXPx,
                                    maxOffsetYPx = maxOffsetYPx,
                                )
                                rawTargets.set(pose)
                            }

                            releaseDragToOrigin()
                        }
                    }
                }
            },
    ) {
        // 接触阴影留在近侧，抬高后让更宽、更柔和的投影接管。
        CardShadows(cameraDistancePx) {
            CardShadowPose(
                lift.value.coerceIn(0f, 1f), tiltX.value, tiltY.value, rollZ.value,
                dragOffsetX.value, dragOffsetY.value,
            )
        }

        // 倾斜时在近侧露出卡芯的金属切面。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scale = 1f + 0.038f * lift.value
                    val slab = computeCardSlabOffset(tiltX.value, tiltY.value, slabThicknessPx)
                    cameraDistance = cameraDistancePx
                    rotationX = tiltX.value
                    rotationY = tiltY.value
                    rotationZ = rollZ.value
                    translationX = dragOffsetX.value + slab.x
                    translationY = dragOffsetY.value + slab.y
                    scaleX = scale
                    scaleY = scale
                    shape = CardShape
                    clip = true
                }
                .drawWithContent {
                    // 平放时卡芯完全被卡面遮住，无需跟着反光动画逐帧重画。
                    if (tiltX.value != 0f || tiltY.value != 0f) drawContent()
                }
                .metalEdge(style, reflection),
        )

        // 卡面与内容共用透视变换。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scale = 1f + 0.038f * lift.value
                    cameraDistance = cameraDistancePx
                    rotationX = tiltX.value
                    rotationY = tiltY.value
                    rotationZ = rollZ.value
                    translationX = dragOffsetX.value
                    translationY = dragOffsetY.value
                    scaleX = scale
                    scaleY = scale
                    shape = CardShape
                    clip = true
                },
        ) {
            MinimalMetalCardFace(flyerState, style, reflection)
        }
    }
}

private class DragTargetHolder {
    var tiltX: Float = 0f
    var tiltY: Float = 0f
    var rollZ: Float = 0f
    var offsetX: Float = 0f
    var offsetY: Float = 0f

    fun set(pose: CardDragPose) {
        tiltX = pose.tiltXDeg
        tiltY = pose.tiltYDeg
        rollZ = pose.rollZDeg
        offsetX = pose.offsetXPx
        offsetY = pose.offsetYPx
    }
}

/**
 * 与原版一致的极简卡面排版：
 * - 右上：列车标志 + Rail Focus Club
 * - 中部：金属压印等级标题 + 有效期提示
 * - 底部：累计时长 + 升级所需时长 + 金属微槽进度条
 */
@Composable
private fun MinimalMetalCardFace(
    flyerState: FrequentFlyerState,
    style: MetalCardStyle,
    reflection: () -> CardReflection,
) {
    val tier = flyerState.tier
    val nextTier = tier.nextTier
    val progress = remember(flyerState.totalFocusMinutes, tier) {
        if (nextTier != null) {
            val tierSpan = (nextTier.requiredMinutes - tier.requiredMinutes).coerceAtLeast(1)
            val currentInTier = (flyerState.totalFocusMinutes - tier.requiredMinutes).coerceAtLeast(0)
            (currentInTier.toFloat() / tierSpan).coerceIn(0f, 1f)
        } else {
            1f
        }
    }
    val foilBrush = remember(style) { Brush.verticalGradient(style.foilColors) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .metalCardSurface(style, reflection),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = CardContentInset, vertical = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // 顶部右侧：品牌标（与原版保持完全简洁的留白）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_bullet_train),
                        contentDescription = null,
                        tint = style.accent,
                        modifier = Modifier.size(19.dp),
                    )
                    Text(
                        text = stringResource(R.string.club_brand_name),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = style.text.copy(alpha = 0.84f),
                            letterSpacing = 1.sp,
                            shadow = style.letterShadow,
                        ),
                    )
                }
            }

            // 中部：等级标题 + 有效期提示
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(tier.titleRes),
                    modifier = Modifier.fillMaxWidth().foilStamp(style, reflection),
                    style = MaterialTheme.typography.displaySmall.copy(
                        brush = foilBrush,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp,
                        shadow = style.letterShadow,
                    ),
                )

                val validityHint = when {
                    tier == MembershipTier.CLASSIC -> stringResource(R.string.club_validity_permanent)
                    flyerState.isDowngradeWarning -> stringResource(R.string.club_validity_warning, flyerState.daysUntilDowngrade)
                    else -> stringResource(R.string.club_validity_remaining, flyerState.daysUntilDowngrade)
                }
                Text(
                    text = validityHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (flyerState.isDowngradeWarning) style.warning else style.text.copy(alpha = 0.88f),
                )
            }

            // 底部：累计时长 + 升级进度条
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.club_total_focus_minutes, flyerState.totalFocusMinutes),
                        modifier = Modifier.railNumberMotion(flyerState.totalFocusMinutes),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = style.text.copy(alpha = 0.92f),
                            letterSpacing = 0.8.sp,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    if (nextTier != null) {
                        val remaining = (nextTier.requiredMinutes - flyerState.totalFocusMinutes).coerceAtLeast(0)
                        Text(
                            text = stringResource(R.string.club_upgrade_required, remaining),
                            modifier = Modifier.railNumberMotion(remaining),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = style.accent,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.club_max_tier_reached),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = style.accent,
                            ),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.5.dp)
                        .clip(RoundedCornerShape(2.5.dp))
                        .background(style.groove),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(style.accent.copy(alpha = 0.82f), style.foilColors.first()),
                                ),
                            ),
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun FrequentFlyerCardGoldPreview() {
    RailFocusTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            FrequentFlyerCard(
                flyerState = FrequentFlyerState(
                    tier = MembershipTier.GOLD,
                    totalFocusMinutes = 6840,
                    daysUntilDowngrade = 42,
                    isDowngradeWarning = false,
                ),
                animateSheen = false,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun FrequentFlyerCardDiamondPreview() {
    RailFocusTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(16.dp)) {
            FrequentFlyerCard(
                flyerState = FrequentFlyerState(
                    tier = MembershipTier.DIAMOND,
                    totalFocusMinutes = 34200,
                    daysUntilDowngrade = 310,
                    isDowngradeWarning = false,
                ),
                animateSheen = false,
            )
        }
    }
}
