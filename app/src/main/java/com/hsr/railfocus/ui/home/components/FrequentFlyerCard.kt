package com.hsr.railfocus.ui.home.components

import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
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
import com.hsr.railfocus.domain.model.FrequentFlyerState
import com.hsr.railfocus.domain.model.MembershipTier
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailFocusTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/** ISO/IEC 7810 ID-1 实体金属卡标准比例 (85.60mm × 53.98mm) */
internal const val CardAspectRatio = 1.586f
private val CardCornerRadius = 16.dp
private val CardShape = RoundedCornerShape(CardCornerRadius)

internal const val MaxCardTiltYDeg = 28f
internal const val MaxCardTiltXDeg = 22f
internal const val MaxCardRollZDeg = 2.6f
private const val HoldEngageMillis = 120L
private const val FullRimTiltDeg = 12f
private val restingRimDirection = Offset(cos(-PI * 0.72).toFloat(), sin(-PI * 0.72).toFloat())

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

/** 计算由当前 3D 倾斜驱动的金属高光中心（归一化坐标 0..1）。 */
internal fun computeSpecularCenter(
    tiltXDeg: Float,
    tiltYDeg: Float,
): Offset {
    val nx = (tiltYDeg / MaxCardTiltYDeg).coerceIn(-1.2f, 1.2f)
    val ny = (tiltXDeg / MaxCardTiltXDeg).coerceIn(-1.2f, 1.2f)
    return Offset(
        x = (0.5f - nx * 0.42f).coerceIn(-0.15f, 1.15f),
        y = (0.36f + ny * 0.44f).coerceIn(-0.15f, 1.15f),
    )
}

/** 回正时逐渐减弱倾斜光。弹簧越过零点时，已经落下的卡片不会突然亮起另一侧。 */
internal fun computeRimTiltWeight(tiltDegrees: Float, liftProgress: Float): Float {
    val t = (tiltDegrees / FullRimTiltDeg).coerceIn(0f, 1f) * liftProgress.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private enum class CardGestureOutcome {
    ReleasedBeforeEngage,
    Drag3DHold,
    Drag3DHorizontal,
    YieldToScroll,
    Cancelled,
}

/**
 * 极简实体金属铁路常客会员卡：
 * - 保持原先克制简洁的三段式卡面信息（右上品牌标、中部等级与有效期、底部累计里程与升级进度）
 * - 采用 ISO 7810 ID-1 真实卡片比例、实体物理圆角、拉丝金属表面、立体金属厚度侧边与同透视柔和投影
 * - 支持按住（或横向滑动）自由拖拽 3D 倾斜与随角金属扫光，松手后按物理弹簧平滑回归初始位置；轻点不翻页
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

    val idleSheenPhase = if (reduceMotion || !animateSheen) {
        null
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "card_idle_sheen")
        infiniteTransition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(6800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "idle_sheen_phase",
        )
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

    val contactShadowPaint = remember(density) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            maskFilter = BlurMaskFilter(with(density) { 10.dp.toPx() }, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val floatingShadowPaint = remember(density) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            maskFilter = BlurMaskFilter(with(density) { 24.dp.toPx() }, BlurMaskFilter.Blur.NORMAL)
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
        // 1) 同透视双层硬件高斯投影：不触发离屏矩形裁切，随 3D 倾斜同步透视变形
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val liftProgress = lift.value.coerceIn(0f, 1.2f)
                    cameraDistance = cameraDistancePx
                    rotationX = tiltX.value * 0.90f
                    rotationY = tiltY.value * 0.90f
                    rotationZ = rollZ.value * 0.90f
                    scaleX = 0.965f - 0.015f * liftProgress
                    scaleY = 0.965f - 0.015f * liftProgress
                    translationX = dragOffsetX.value * 0.62f - tiltY.value * 0.55.dp.toPx()
                    translationY = (5.dp + 12.dp * liftProgress).toPx() +
                        dragOffsetY.value * 0.62f + tiltX.value * 0.55.dp.toPx()
                }
                .drawBehind {
                    val liftProgress = lift.value.coerceIn(0f, 1.2f)
                    val cornerPx = CardCornerRadius.toPx()
                    val nativeCanvas = drawContext.canvas.nativeCanvas

                    val contactAlpha = ((0.24f - 0.14f * liftProgress).coerceIn(0.05f, 0.26f) * 255f).toInt()
                    contactShadowPaint.alpha = contactAlpha
                    nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, cornerPx, cornerPx, contactShadowPaint)

                    val floatAlpha = ((0.10f + 0.24f * liftProgress).coerceIn(0.08f, 0.36f) * 255f).toInt()
                    floatingShadowPaint.alpha = floatAlpha
                    nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, cornerPx, cornerPx, floatingShadowPaint)
                },
        )

        // 2) 立体金属卡芯厚度层：倾斜拖拽时露出拉丝金属侧边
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
                .drawBehind {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                style.edgeDark,
                                style.edgeCore,
                                style.edgeHighlight,
                                style.edgeCore,
                                style.edgeDark,
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height),
                        ),
                    )
                },
        )

        // 3) 实体金属卡主体（简洁原版信息布局 + 拉丝金属基底 + 随角实时扫光与倒角金属边）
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
            MinimalMetalCardFace(
                flyerState = flyerState,
                style = style,
            )
            DynamicMetalLightingOverlay(
                style = style,
                tiltXProvider = { tiltX.value },
                tiltYProvider = { tiltY.value },
                liftProvider = { lift.value },
                idleSheenProvider = { idleSheenPhase?.value },
            )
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
    val foilBrush = remember(style) {
        Brush.linearGradient(colors = style.foilColors)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .metalCardSurface(style = style),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 18.dp),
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
                            shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), 1.5f),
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
                    style = MaterialTheme.typography.displaySmall.copy(
                        brush = foilBrush,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.6f),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 2.5f,
                        ),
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
                    color = if (flyerState.isDowngradeWarning) Color(0xFFFF6B6B) else style.text.copy(alpha = 0.68f),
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
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = style.text.copy(alpha = 0.76f),
                            letterSpacing = 0.8.sp,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    if (nextTier != null) {
                        val remaining = (nextTier.requiredMinutes - flyerState.totalFocusMinutes).coerceAtLeast(0)
                        Text(
                            text = stringResource(R.string.club_upgrade_required, remaining),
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
                        .background(Color.Black.copy(alpha = 0.40f)),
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

/**
 * 极简拉丝金属基底材质层（缓存于 drawWithCache）：
 * - 多段阳极氧化金属渐变 + 微弱四角暗角
 * - 细密横向金属拉丝纹理
 * - 星空黑卡专属克制微光星尘
 */
private fun Modifier.metalCardSurface(
    style: MetalCardStyle,
): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val baseGradient = Brush.linearGradient(
        colors = style.baseColors,
        start = Offset(0f, 0f),
        end = Offset(w, h),
    )
    val vignette = Brush.radialGradient(
        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.26f)),
        center = Offset(w * 0.42f, h * 0.35f),
        radius = maxOf(w, h) * 0.92f,
    )

    val brushLines = List(56) { i ->
        val y = h * (i + 0.5f) / 56f
        val hash = ((i * 2654435761L) and 0xFFFFL) / 65535f
        val isLight = i % 3 != 0
        val alpha = if (isLight) 0.014f + hash * 0.028f else 0.018f + hash * 0.032f
        Triple(y, isLight, alpha)
    }

    val starPoints = if (style.hasStarlight) {
        val random = java.util.Random(330_2026L)
        List(24) { i ->
            val x = if (i % 2 == 0) w * (0.48f + random.nextFloat() * 0.48f) else random.nextFloat() * w
            val y = random.nextFloat() * h * 0.62f
            val r = (0.5f + random.nextFloat() * 0.8f).dp.toPx()
            val alpha = 0.12f + random.nextFloat() * 0.28f
            val tint = if (i % 4 == 0) Color(0xFFFDE68A) else Color(0xFFE9D5FF)
            Triple(Offset(x, y), r, tint.copy(alpha = alpha))
        }
    } else {
        emptyList()
    }

    val grainStroke = 0.75.dp.toPx()

    onDrawBehind {
        drawRect(baseGradient)
        drawRect(vignette)

        for ((y, isLight, alpha) in brushLines) {
            drawLine(
                color = if (isLight) Color.White.copy(alpha = alpha) else Color.Black.copy(alpha = alpha),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = grainStroke,
            )
        }

        for ((pos, r, color) in starPoints) {
            drawCircle(color = color, radius = r, center = pos)
        }
    }
}

/**
 * 随 3D 倾斜角度实时变化的物理金属高光、扫光带与游走金属倒角边。
 * 全部读取发生在 draw 阶段，拖拽 120fps 零重组。
 */
@Composable
private fun DynamicMetalLightingOverlay(
    style: MetalCardStyle,
    tiltXProvider: () -> Float,
    tiltYProvider: () -> Float,
    liftProvider: () -> Float,
    idleSheenProvider: () -> Float?,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val tx = tiltXProvider()
        val ty = tiltYProvider()
        val liftProgress = liftProvider().coerceIn(0f, 1.2f)
        val tiltMagnitude = (abs(tx) / MaxCardTiltXDeg + abs(ty) / MaxCardTiltYDeg).coerceIn(0f, 1.4f)

        val specCenter = computeSpecularCenter(tx, ty)
        val lightX = w * specCenter.x
        val lightY = h * specCenter.y

        // 1) 广域拉丝金属漫反射光斑
        val spotIntensity = 0.10f + 0.16f * tiltMagnitude.coerceAtMost(1f) + 0.05f * liftProgress
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    style.sheenTint.copy(alpha = spotIntensity),
                    style.accent.copy(alpha = spotIntensity * 0.35f),
                    Color.Transparent,
                ),
                center = Offset(lightX, lightY),
                radius = maxOf(w, h) * 0.72f,
            ),
            blendMode = BlendMode.Screen,
        )

        // 2) 斜切各向异性金属扫光带：拖拽时由倾斜角主导，静止时柔和叠入微弱环境漂移光
        val activeWeight = (liftProgress + tiltMagnitude * 1.4f).coerceIn(0f, 1f)
        val beamWidth = w * 0.34f
        val idlePhase = idleSheenProvider()
        if (idlePhase != null && activeWeight < 0.99f) {
            val idleX = w * idlePhase
            val idleAlpha = 0.085f * (1f - activeWeight)
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        style.sheenTint.copy(alpha = idleAlpha),
                        Color.White.copy(alpha = idleAlpha * 0.6f),
                        Color.Transparent,
                    ),
                    start = Offset(idleX - beamWidth, 0f),
                    end = Offset(idleX + beamWidth, h),
                ),
                blendMode = BlendMode.Screen,
            )
        }

        val tiltBeamX = w * (0.48f - (ty / MaxCardTiltYDeg) * 0.72f + (tx / MaxCardTiltXDeg) * 0.24f)
        val tiltBeamAlpha = 0.06f + 0.20f * activeWeight
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    style.sheenTint.copy(alpha = tiltBeamAlpha),
                    Color.White.copy(alpha = tiltBeamAlpha * 0.65f),
                    style.accent.copy(alpha = tiltBeamAlpha * 0.45f),
                    Color.Transparent,
                ),
                start = Offset(tiltBeamX - beamWidth, 0f),
                end = Offset(tiltBeamX + beamWidth, h),
            ),
            blendMode = BlendMode.Screen,
        )

        // 3) 游走金属倒角外框高光
        val strokePx = 1.25.dp.toPx()
        val inset = strokePx * 0.5f
        val cornerPx = (CardCornerRadius.toPx() - inset).coerceAtLeast(0f)

        drawRoundRect(
            brush = style.rimBrush(size, Offset(-ty, tx), liftProgress),
            topLeft = Offset(inset, inset),
            size = Size(w - strokePx, h - strokePx),
            cornerRadius = CornerRadius(cornerPx),
            style = Stroke(width = strokePx),
        )
    }
}

private fun MetalCardStyle.rimBrush(size: Size, tilt: Offset, liftProgress: Float): Brush {
    val center = Offset(size.width / 2f, size.height / 2f)
    fun gradient(direction: Offset, weight: Float): Brush {
        val span = Offset(direction.x * size.width, direction.y * size.height) * 0.55f
        return Brush.linearGradient(
            colors = listOf(
                edgeHighlight.copy(alpha = (0.78f + 0.18f * liftProgress.coerceAtMost(1f)) * weight),
                edgeCore.copy(alpha = 0.36f * weight),
                edgeDark.copy(alpha = 0.42f * weight),
                edgeCore.copy(alpha = 0.45f * weight),
            ),
            start = center - span,
            end = center + span,
        )
    }

    val degrees = tilt.getDistance()
    val weight = computeRimTiltWeight(degrees, liftProgress)
    if (weight <= 0f) return gradient(restingRimDirection, 1f)
    val moving = gradient(tilt / degrees, weight)
    if (weight >= 1f) return moving

    // 混合两束光而非插值方向，避免相反方向抵消成零向量。只描边一次，保持亮度和边宽稳定。
    return Brush.composite(gradient(restingRimDirection, 1f - weight), moving, BlendMode.Plus)
}

private data class MetalCardStyle(
    val baseColors: List<Color>,
    val foilColors: List<Color>,
    val edgeHighlight: Color,
    val edgeCore: Color,
    val edgeDark: Color,
    val text: Color,
    val accent: Color,
    val sheenTint: Color,
    val hasStarlight: Boolean = false,
)

private fun metalCardStyleFor(tier: MembershipTier): MetalCardStyle = when (tier) {
    MembershipTier.CLASSIC -> MetalCardStyle(
        baseColors = listOf(Color(0xFF3A414E), Color(0xFF232833), Color(0xFF151921), Color(0xFF2A303B)),
        foilColors = listOf(Color(0xFFF8FAFC), Color(0xFFCBD5E1), Color(0xFFE2E8F0)),
        edgeHighlight = Color(0xFFE2E8F0),
        edgeCore = Color(0xFF6B7788),
        edgeDark = Color(0xFF222832),
        text = Color(0xFFF1F5F9),
        accent = Color(0xFFAEC0D6),
        sheenTint = Color(0xFFE2E8F0),
    )

    MembershipTier.SILVER -> MetalCardStyle(
        baseColors = listOf(Color(0xFF607084), Color(0xFF394657), Color(0xFF1F2835), Color(0xFF4B5B70)),
        foilColors = listOf(Color(0xFFFFFFFF), Color(0xFFD8E2EE), Color(0xFFF8FAFC)),
        edgeHighlight = Color(0xFFFFFFFF),
        edgeCore = Color(0xFFC0CEDE),
        edgeDark = Color(0xFF3C495B),
        text = Color(0xFFF8FAFC),
        accent = Color(0xFFD8E4F2),
        sheenTint = Color(0xFFFFFFFF),
    )

    MembershipTier.GOLD -> MetalCardStyle(
        baseColors = listOf(Color(0xFF5F4314), Color(0xFF382608), Color(0xFF1E1303), Color(0xFF4C340E)),
        foilColors = listOf(Color(0xFFFFF7DB), Color(0xFFF3C35F), Color(0xFFFDE7A6)),
        edgeHighlight = Color(0xFFFFF1BD),
        edgeCore = Color(0xFFD9A641),
        edgeDark = Color(0xFF53390D),
        text = Color(0xFFFFFBEB),
        accent = Color(0xFFF6C654),
        sheenTint = Color(0xFFFDE68A),
    )

    MembershipTier.PLATINUM -> MetalCardStyle(
        baseColors = listOf(Color(0xFF144267), Color(0xFF0A243C), Color(0xFF04111D), Color(0xFF113556)),
        foilColors = listOf(Color(0xFFF0F9FF), Color(0xFF8BD4FA), Color(0xFFE0F2FE)),
        edgeHighlight = Color(0xFFD6F1FF),
        edgeCore = Color(0xFF5BB6E6),
        edgeDark = Color(0xFF0B2A45),
        text = Color(0xFFF0F9FF),
        accent = Color(0xFF63CCFA),
        sheenTint = Color(0xFFBAE6FD),
    )

    MembershipTier.DIAMOND -> MetalCardStyle(
        baseColors = listOf(Color(0xFF25183C), Color(0xFF120B20), Color(0xFF07040E), Color(0xFF1D1233)),
        foilColors = listOf(Color(0xFFFFF9EC), Color(0xFFE1C4FF), Color(0xFFF5D491)),
        edgeHighlight = Color(0xFFF2E2FF),
        edgeCore = Color(0xFFB384F7),
        edgeDark = Color(0xFF2C174E),
        text = Color(0xFFFAF5FF),
        accent = Color(0xFFD5A8FF),
        sheenTint = Color(0xFFE9D5FF),
        hasStarlight = true,
    )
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
