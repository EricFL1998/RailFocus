package com.hsr.railfocus.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sin

/**
 * 复兴号像素小机宝 · 独立可替换头饰/配饰槽位
 *
 * 与本体（[SpiritBody]）完全解耦，可任意混搭；
 * 后续新增节日限定 / 城市解锁 / 权益头饰只需在此枚举补充条目并在 [drawSpiritHeadwear] 增加绘制分支。
 */
enum class SpiritHeadwear(
    val id: Int,
    val displayName: String,
    val hidesSideEarStuds: Boolean = false,
) {
    NONE(0, "无头饰"),
    FLOWER(1, "樱花发饰"),
    HEADSET(2, "降噪耳麦", hidesSideEarStuds = true),
    SCARF(3, "红格围巾"),
    RAIL_CAP(4, "铁路大檐帽"),
    BOW(5, "珊瑚蝴蝶结"),
    ANTENNA(6, "信号天线"),
    TOP_HAT(7, "红带礼帽"),
    CROWN(8, "宝石皇冠"),
    ;

    companion object {
        fun fromId(id: Int): SpiritHeadwear = entries.firstOrNull { it.id == id } ?: NONE
    }
}

/**
 * 风挡玻璃内的发光像素 LED 表情
 */
enum class SpiritMood {
    HAPPY_ARC,
    SPARKLE_DOT,
    CHILL_CAT,
    WINK_PROUD,
    CHEERFUL_OPEN,
    STAR_EYES,
    MONOCLE_CALM,
    WIDE_SPARKLE,
}

/**
 * 复兴号像素小机宝 · 8 款基础机身涂装（平顶方圆机甲头 + 独立躯干 + 连接式双臂 + 短靴）
 */
enum class SpiritBody(
    val id: Int,
    val displayName: String,
    val colorTag: String,
    val facing: Int,
    val defaultHeadwear: SpiritHeadwear,
    val mood: SpiritMood,
    val extrude: Color,
    val headRamp: List<Color>,
    val bodyRamp: List<Color>,
    val stripe: Color,
    val led: Color,
    val blush: Color,
    val boot: Color,
    val bootHi: Color,
    val avatarBackdrop: Color,
) {
    GREEN(
        id = 0,
        displayName = "绿野号",
        colorTag = "铁道绿",
        facing = 1,
        defaultHeadwear = SpiritHeadwear.FLOWER,
        mood = SpiritMood.HAPPY_ARC,
        extrude = Color(0xFF104526),
        headRamp = listOf(Color(0xFF13532D), Color(0xFF186C3B), Color(0xFF1F8A4C), Color(0xFF3FAD6C), Color(0xFF5FCF8B)),
        bodyRamp = listOf(Color(0xFF145730), Color(0xFF1B7440), Color(0xFF299656), Color(0xFF4EC07D)),
        stripe = Color(0xFFF2C14E),
        led = Color(0xFF8EF7B4),
        blush = Color(0xFFFF8FA3),
        boot = Color(0xFF113D23),
        bootHi = Color(0xFF5FCF8B),
        avatarBackdrop = Color(0xFFD5EEDB),
    ),
    COBALT(
        id = 1,
        displayName = "钴蓝号",
        colorTag = "钴蓝",
        facing = -1,
        defaultHeadwear = SpiritHeadwear.HEADSET,
        mood = SpiritMood.SPARKLE_DOT,
        extrude = Color(0xFF003269),
        headRamp = listOf(Color(0xFF003B7D), Color(0xFF004DA3), Color(0xFF0063D1), Color(0xFF4693E8), Color(0xFF8CC3FF)),
        bodyRamp = listOf(Color(0xFF1E293B), Color(0xFF2A3952), Color(0xFF3B5073), Color(0xFF526D99)),
        stripe = Color(0xFF60A5FA),
        led = Color(0xFF7EE8FF),
        blush = Color(0xFFFF8FA3),
        boot = Color(0xFF0F172A),
        bootHi = Color(0xFF60A5FA),
        avatarBackdrop = Color(0xFFD6E7FF),
    ),
    CHARCOAL(
        id = 2,
        displayName = "晨雾号",
        colorTag = "炭灰",
        facing = 1,
        defaultHeadwear = SpiritHeadwear.SCARF,
        mood = SpiritMood.CHILL_CAT,
        extrude = Color(0xFF222220),
        headRamp = listOf(Color(0xFF2B2B29), Color(0xFF3A3A37), Color(0xFF4D4D49), Color(0xFF72726E), Color(0xFF9A9A95)),
        bodyRamp = listOf(Color(0xFF262624), Color(0xFF363633), Color(0xFF4A4A46), Color(0xFF666661)),
        stripe = Color(0xFFD0473C),
        led = Color(0xFFFFD166),
        blush = Color(0xFFFF758F),
        boot = Color(0xFF191918),
        bootHi = Color(0xFFD0473C),
        avatarBackdrop = Color(0xFFE5E6E1),
    ),
    AMBER(
        id = 3,
        displayName = "复兴金号",
        colorTag = "琥珀金",
        facing = -1,
        defaultHeadwear = SpiritHeadwear.RAIL_CAP,
        mood = SpiritMood.WINK_PROUD,
        extrude = Color(0xFF603F06),
        headRamp = listOf(Color(0xFF734B07), Color(0xFF966209), Color(0xFFC07D0B), Color(0xFFDAA034), Color(0xFFF3C25C)),
        bodyRamp = listOf(Color(0xFF18263A), Color(0xFF223552), Color(0xFF304A70), Color(0xFF456594)),
        stripe = Color(0xFFF2C14E),
        led = Color(0xFFFFF3B0),
        blush = Color(0xFFFF8566),
        boot = Color(0xFF131E2E),
        bootHi = Color(0xFFF3C25C),
        avatarBackdrop = Color(0xFFFBEDC6),
    ),
    TEAL(
        id = 4,
        displayName = "青碧号",
        colorTag = "青碧",
        facing = 1,
        defaultHeadwear = SpiritHeadwear.BOW,
        mood = SpiritMood.CHEERFUL_OPEN,
        extrude = Color(0xFF084843),
        headRamp = listOf(Color(0xFF095650), Color(0xFF0C7069), Color(0xFF0F8F86), Color(0xFF2EB0A3), Color(0xFF4CD0C0)),
        bodyRamp = listOf(Color(0xFF0B5953), Color(0xFF0E756D), Color(0xFF18968C), Color(0xFF3EC2B5)),
        stripe = Color(0xFFEC6F9A),
        led = Color(0xFF9EF7EB),
        blush = Color(0xFFFF8FB1),
        boot = Color(0xFF0F2E30),
        bootHi = Color(0xFFEC6F9A),
        avatarBackdrop = Color(0xFFCFF3EE),
    ),
    VIOLET(
        id = 5,
        displayName = "暮紫号",
        colorTag = "暮紫",
        facing = -1,
        defaultHeadwear = SpiritHeadwear.ANTENNA,
        mood = SpiritMood.STAR_EYES,
        extrude = Color(0xFF372369),
        headRamp = listOf(Color(0xFF422A7D), Color(0xFF5636A3), Color(0xFF6E45D1), Color(0xFF8E69E4), Color(0xFFAE8CF7)),
        bodyRamp = listOf(Color(0xFF2D1D54), Color(0xFF3F2975), Color(0xFF56389C), Color(0xFF7452C2)),
        stripe = Color(0xFFFF6B5E),
        led = Color(0xFFD8C4FF),
        blush = Color(0xFFFF7A8A),
        boot = Color(0xFF1E1438),
        bootHi = Color(0xFFFF6B5E),
        avatarBackdrop = Color(0xFFE7DEFD),
    ),
    SLATE(
        id = 6,
        displayName = "夜行号",
        colorTag = "曜石灰",
        facing = 1,
        defaultHeadwear = SpiritHeadwear.TOP_HAT,
        mood = SpiritMood.MONOCLE_CALM,
        extrude = Color(0xFF1C2430),
        headRamp = listOf(Color(0xFF263140), Color(0xFF354459), Color(0xFF495D78), Color(0xFF6B82A3), Color(0xFF94ABC9)),
        bodyRamp = listOf(Color(0xFF1A212E), Color(0xFF263042), Color(0xFF35435C), Color(0xFF4C5E80)),
        stripe = Color(0xFFD0473C),
        led = Color(0xFFFFE082),
        blush = Color(0xFFF48FB1),
        boot = Color(0xFF131720),
        bootHi = Color(0xFFD0473C),
        avatarBackdrop = Color(0xFFDFE5EE),
    ),
    INDIGO(
        id = 7,
        displayName = "靛蓝号",
        colorTag = "靛蓝",
        facing = -1,
        defaultHeadwear = SpiritHeadwear.CROWN,
        mood = SpiritMood.WIDE_SPARKLE,
        extrude = Color(0xFF20286B),
        headRamp = listOf(Color(0xFF263080), Color(0xFF313EA7), Color(0xFF3F4FD6), Color(0xFF5E6DEB), Color(0xFF7D8BFF)),
        bodyRamp = listOf(Color(0xFF1E2666), Color(0xFF2B378F), Color(0xFF3B4CC2), Color(0xFF5C6EE3)),
        stripe = Color(0xFFF2C14E),
        led = Color(0xFFB8D0FF),
        blush = Color(0xFFFF8FA3),
        boot = Color(0xFF171D4D),
        bootHi = Color(0xFFF2C14E),
        avatarBackdrop = Color(0xFFDBE0FF),
    ),
    ;

    val armRamp: List<Color> by lazy {
        listOf(extrude, bodyRamp[1], bodyRamp[2], bodyRamp[3])
    }

    internal val headDitherCells: List<DitherCell> by lazy {
        buildDitherCells(
            x0 = 4.6f, y0 = 6.9f, x1 = 21.4f, y1 = 20.0f,
            ramp = headRamp,
            gradBiasX = if (facing >= 0) 0.42f else -0.42f,
        )
    }

    internal val torsoDitherCells: List<DitherCell> by lazy {
        buildDitherCells(
            x0 = 7.8f, y0 = 20.1f, x1 = 18.2f, y1 = 29.7f,
            ramp = bodyRamp,
            gradBiasX = if (facing >= 0) 0.38f else -0.38f,
        )
    }

    internal val leftArmBounds: ArmBounds = if (facing >= 0) {
        ArmBounds(5.2f, 7.6f, 5.2f, 7.0f)
    } else {
        ArmBounds(5.9f, 8.2f, 5.9f, 7.8f)
    }

    internal val rightArmBounds: ArmBounds = if (facing >= 0) {
        ArmBounds(17.8f, 20.1f, 18.2f, 20.1f)
    } else {
        ArmBounds(18.4f, 20.8f, 19.0f, 20.8f)
    }

    internal val leftArmCells: List<DitherCell> by lazy {
        buildDitherCells(
            x0 = leftArmBounds.x0, y0 = 21.3f, x1 = leftArmBounds.x1, y1 = 28.1f,
            ramp = armRamp,
            gradBiasX = if (facing >= 0) 0.35f else -0.35f,
        )
    }

    internal val rightArmCells: List<DitherCell> by lazy {
        buildDitherCells(
            x0 = rightArmBounds.x0, y0 = 21.3f, x1 = rightArmBounds.x1, y1 = 28.1f,
            ramp = armRamp,
            gradBiasX = if (facing >= 0) 0.35f else -0.35f,
        )
    }

    companion object {
        fun fromId(id: Int): SpiritBody {
            val size = entries.size
            val idx = ((id % size) + size) % size
            return entries[idx]
        }
    }
}

internal data class ArmBounds(
    val x0: Float,
    val x1: Float,
    val visX0: Float,
    val visX1: Float,
)

internal data class DitherCell(
    val gx: Int,
    val gy: Int,
    val color: Color,
)

/**
 * 角色完整外观组合 = 基础机身（[SpiritBody]）+ 独立可替换头饰（[SpiritHeadwear]）。
 *
 * 与服务端整型 `avatarSeed` 兼容打包规则（0..65535）：
 * - 旧版/默认预设 `0..15`：自动映射为对应基础机身 + 默认招牌头饰；
 * - 独立混搭编码 `0x1000 | (headwearId shl 4) | bodyId`：最多支持 16 款基础机身 × 256 款独立头饰。
 */
data class SpiritAppearance(
    val body: SpiritBody,
    val headwear: SpiritHeadwear,
) {
    fun encodeSeed(): Int =
        PACKED_FLAG or ((headwear.id and 0xFF) shl 4) or (body.id and 0x0F)

    companion object {
        const val PACKED_FLAG: Int = 0x1000

        fun fromSeed(seed: Int): SpiritAppearance {
            val safe = seed and 0xFFFF
            return if ((safe and PACKED_FLAG) != 0) {
                val body = SpiritBody.fromId(safe and 0x0F)
                val headwear = SpiritHeadwear.fromId((safe shr 4) and 0xFF)
                SpiritAppearance(body = body, headwear = headwear)
            } else {
                val body = SpiritBody.fromId(safe)
                SpiritAppearance(body = body, headwear = body.defaultHeadwear)
            }
        }
    }
}

private val BAYER_4X4 = arrayOf(
    intArrayOf(0, 8, 2, 10),
    intArrayOf(12, 4, 14, 6),
    intArrayOf(3, 11, 1, 9),
    intArrayOf(15, 7, 13, 5),
)

private fun ditherColor(ramp: List<Color>, t: Float, gx: Int, gy: Int): Color {
    val n = ramp.lastIndex
    val scaled = t.coerceIn(0f, 1f) * n
    val idx = floor(scaled).toInt()
    if (idx >= n) return ramp.last()
    val frac = scaled - idx
    val threshold = (BAYER_4X4[gy and 3][gx and 3] + 0.5f) / 16f
    return if (frac > threshold) ramp[idx + 1] else ramp[idx]
}

private fun buildDitherCells(
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    ramp: List<Color>,
    gradBiasX: Float,
): List<DitherCell> {
    val gxStart = (floor(x0).toInt() - 1).coerceAtLeast(0)
    val gxEnd = ceil(x1).toInt() + 1
    val gyStart = (floor(y0).toInt() - 1).coerceAtLeast(0)
    val gyEnd = ceil(y1).toInt() + 1
    val spanX = (x1 - x0).coerceAtLeast(1f)
    val spanY = (y1 - y0).coerceAtLeast(1f)
    val cells = ArrayList<DitherCell>((gxEnd - gxStart) * (gyEnd - gyStart))
    for (gy in gyStart until gyEnd) {
        for (gx in gxStart until gxEnd) {
            val nx = (gx + 0.5f - x0) / spanX
            val ny = (gy + 0.5f - y0) / spanY
            val light = 1f - (ny * 0.78f + (nx - 0.15f) * gradBiasX)
            cells.add(DitherCell(gx, gy, ditherColor(ramp, light, gx, gy)))
        }
    }
    return cells
}

/**
 * 小机宝姿态：站立（默认展示）、就座（车厢座位）、行走（进出车门/过道散步）。
 */
enum class SpiritPose {
    STANDING,
    SEATED,
    WALKING,
}

/**
 * 全身复兴号像素小机宝（逻辑网格 26 × 38）。
 *
 * - 支持柔和的待机呼吸浮动与错峰风挡 LED 眨眼；
 * - 支持 [pose]（站立 / 就座 / 行走）与 [walkPhase] 迈步动画；
 * - 预留 [activityCode] 扩展槽位，方便后续挂载 `code`/`video`/`game` 专属小道具与动作帧。
 */
@Composable
fun HsrPixelSpiritFullBody(
    appearance: SpiritAppearance,
    modifier: Modifier = Modifier,
    height: Dp = 88.dp,
    animate: Boolean = true,
    animSeed: Int = 0,
    pose: SpiritPose = SpiritPose.STANDING,
    walkPhase: Float = 0f,
    activityCode: String? = null,
) {
    val reduceMotion = LocalReduceMotion.current
    val shouldAnimate = animate && !reduceMotion
    val width = height * (26f / 38f)

    val breathOffsetU = if (shouldAnimate) {
        val infiniteTransition = rememberInfiniteTransition(label = "spirit_breath")
        val phaseMs = 1550 + ((animSeed and 7) * 140)
        val raw by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = phaseMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "breath_y",
        )
        -0.45f * raw
    } else {
        0f
    }

    var isBlinking by remember(animSeed, shouldAnimate) { mutableStateOf(false) }
    LaunchedEffect(animSeed, shouldAnimate) {
        if (!shouldAnimate) {
            isBlinking = false
            return@LaunchedEffect
        }
        // 按 animSeed 错开眨眼节奏，避免多人车厢齐刷刷同时眨眼
        delay(1200L + ((animSeed and 15) * 290L))
        while (true) {
            isBlinking = true
            delay(130L)
            isBlinking = false
            delay(3200L + ((animSeed and 7) * 430L))
        }
    }

    Canvas(modifier = modifier.size(width = width, height = height)) {
        val unit = minOf(size.width / 26f, size.height / 38f)
        val ox = (size.width - 26f * unit) * 0.5f
        val oy = (size.height - 38f * unit) * 0.5f

        withTransform({ translate(left = ox, top = oy) }) {
            drawHsrPixelSpirit(
                appearance = appearance,
                unit = unit,
                breathOffsetU = breathOffsetU,
                isBlinking = isBlinking,
                pose = pose,
                walkPhase = walkPhase,
                activityCode = activityCode,
            )
        }
    }
}

/**
 * 圆形头像特写版（仅聚焦头部 + 独立头饰，不含身体，按头饰高度自适应居中）。
 */
@Composable
fun HsrPixelSpiritHeadPortrait(
    appearance: SpiritAppearance,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val (viewSpan, centerY) = when (appearance.headwear) {
            SpiritHeadwear.NONE -> 20.8f to 13.0f
            SpiritHeadwear.FLOWER, SpiritHeadwear.BOW -> 21.6f to 12.1f
            SpiritHeadwear.HEADSET -> 22.0f to 12.4f
            SpiritHeadwear.SCARF -> 22.0f to 14.0f
            SpiritHeadwear.RAIL_CAP,
            SpiritHeadwear.ANTENNA,
            SpiritHeadwear.TOP_HAT,
            SpiritHeadwear.CROWN,
            -> 22.2f to 11.2f
        }
        val unit = minOf(this.size.width, this.size.height) / viewSpan
        val ox = this.size.width * 0.5f - 13.0f * unit
        val oy = this.size.height * 0.5f - centerY * unit

        withTransform({ translate(left = ox, top = oy) }) {
            drawSpiritHeadAndHeadwear(
                appearance = appearance,
                unit = unit,
                isBlinking = false,
            )
        }
    }
}

/** 专注胶囊和到站卡都只显示最多三位旅客。 */
@Composable
internal fun CompanionAvatars(seeds: List<Int>, size: Dp) {
    val shown = seeds.take(3)
    if (shown.isEmpty()) return
    val step = size * 0.6f
    Box(Modifier.size(size + step * (shown.size - 1), size)) {
        shown.forEachIndexed { index, seed ->
            val appearance = remember(seed) { SpiritAppearance.fromSeed(seed) }
            Box(
                Modifier.offset(x = step * index).size(size).background(appearance.body.avatarBackdrop, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                HsrPixelSpiritHeadPortrait(appearance, size = size * 0.9f)
            }
        }
    }
}

/**
 * 独立头饰预览组件（用于账户设置中单独挑选可替换头饰）。
 */
@Composable
fun SpiritHeadwearIcon(
    headwear: SpiritHeadwear,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val (viewW, viewH, offsetX, offsetY) = when (headwear) {
            SpiritHeadwear.NONE -> Quad(16f, 16f, 0f, 0f)
            SpiritHeadwear.FLOWER -> Quad(9f, 9f, -14.8f, -1.3f)
            SpiritHeadwear.HEADSET -> Quad(22f, 19f, -2.0f, -2.5f)
            SpiritHeadwear.SCARF -> Quad(19f, 14f, -3.5f, -16.5f)
            SpiritHeadwear.RAIL_CAP -> Quad(18f, 11f, -4.0f, 0.5f)
            SpiritHeadwear.BOW -> Quad(11f, 9f, -13.9f, -1.0f)
            SpiritHeadwear.ANTENNA -> Quad(10f, 10f, -8.0f, 0.4f)
            SpiritHeadwear.TOP_HAT -> Quad(16f, 11f, -5.0f, 0.5f)
            SpiritHeadwear.CROWN -> Quad(14f, 10f, -6.0f, 0.0f)
        }
        val unit = minOf(this.size.width / viewW, this.size.height / viewH)
        val ox = (this.size.width - viewW * unit) * 0.5f + offsetX * unit
        val oy = (this.size.height - viewH * unit) * 0.5f + offsetY * unit

        if (headwear == SpiritHeadwear.NONE) {
            // 绘制简洁虚线斜杠表示“不戴头饰”
            val pad = this.size.minDimension * 0.28f
            drawCircle(
                color = Color(0xFF7A857D).copy(alpha = 0.25f),
                radius = this.size.minDimension * 0.26f,
                center = Offset(this.size.width * 0.5f, this.size.height * 0.5f),
            )
            drawLine(
                color = Color(0xFF6B756E),
                start = Offset(pad, this.size.height - pad),
                end = Offset(this.size.width - pad, pad),
                strokeWidth = this.size.minDimension * 0.075f,
            )
        } else {
            withTransform({ translate(left = ox, top = oy) }) {
                drawSpiritHeadwear(headwear = headwear, unit = unit)
            }
        }
    }
}

private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)

// ============================================================================
// Core Layer 1: Base Spirit Body (Shadow, Legs, Connected Arms, Torso, Head)
// ============================================================================

internal fun DrawScope.drawHsrPixelSpirit(
    appearance: SpiritAppearance,
    unit: Float,
    breathOffsetU: Float = 0f,
    isBlinking: Boolean = false,
    pose: SpiritPose = SpiritPose.STANDING,
    walkPhase: Float = 0f,
    activityCode: String? = null,
) {
    val body = appearance.body
    val f = body.facing
    val exDx = if (f >= 0) -1.15f else 1.15f

    val stride = if (pose == SpiritPose.WALKING) sin(walkPhase * 2f * PI.toFloat()) else 0f
    val walkBounceU = if (pose == SpiritPose.WALKING) -abs(stride) * 0.85f else 0f
    val seatedDropU = if (pose == SpiritPose.SEATED) 1.7f else 0f

    // 0) Soft ground shadow (omitted in SEATED pose because seat cushion hosts the character)
    if (pose != SpiritPose.SEATED) {
        val shadowExpand = if (pose == SpiritPose.WALKING) abs(stride) * 0.7f else 0f
        drawOval(
            color = Color(0x2E101C16),
            topLeft = Offset((6.8f - shadowExpand * 0.5f) * unit, 34.8f * unit),
            size = Size((12.4f + shadowExpand) * unit, 2.2f * unit),
        )
    }

    // 1) Legs & pixel boots adapted to pose
    when (pose) {
        SpiritPose.STANDING -> {
            for (lx in floatArrayOf(8.8f, 13.9f)) {
                drawStandingLeg(body, lx, 0f, 0f, f, unit)
            }
        }
        SpiritPose.WALKING -> {
            // Left and right legs alternate cleanly in stride
            drawStandingLeg(body, 8.8f, dxU = stride * 0.9f, dyU = (-stride).coerceAtMost(0f) * 1.4f, f = f, unit = unit)
            drawStandingLeg(body, 13.9f, dxU = -stride * 0.9f, dyU = stride.coerceAtMost(0f) * 1.4f, f = f, unit = unit)
        }
        SpiritPose.SEATED -> {
            // Compact tucked seated thighs + forward-facing boots resting near cushion edge
            for (lx in floatArrayOf(8.4f, 14.2f)) {
                drawSolidRoundedU(
                    x0 = lx, y0 = 30.2f, x1 = lx + 3.4f, y1 = 33.4f,
                    rTl = 0.95f, rTr = 0.95f, rBr = 1.15f, rBl = 1.15f,
                    color = body.boot, unit = unit,
                )
                drawPxU(lx + 0.85f, 31.4f, 1.7f, 0.9f, body.bootHi, unit)
            }
        }
    }

    // Upper body breathes gently while feet stay grounded (or bounces gently while walking)
    val upperShiftU = breathOffsetU + walkBounceU + seatedDropU
    withTransform({ translate(top = upperShiftU * unit) }) {
        // 2) Connected articulated arms + shoulder axle (zero gap on both sides)
        val shoulderX0 = if (f >= 0) 6.2f else 7.0f
        val shoulderX1 = if (f >= 0) 19.0f else 19.8f
        drawSolidRoundedU(
            x0 = shoulderX0, y0 = 21.6f, x1 = shoulderX1, y1 = 24.0f,
            rTl = 0.85f, rTr = 0.85f, rBr = 0.85f, rBl = 0.85f,
            color = body.extrude, unit = unit,
        )

        val leftArmDy = if (pose == SpiritPose.WALKING) stride * 0.85f else 0f
        val rightArmDy = if (pose == SpiritPose.WALKING) -stride * 0.85f else 0f
        withTransform({ translate(top = leftArmDy * unit) }) {
            drawArm(body, body.leftArmBounds, body.leftArmCells, exDx, unit)
        }
        withTransform({ translate(top = rightArmDy * unit) }) {
            drawArm(body, body.rightArmBounds, body.rightArmCells, exDx, unit)
        }

        // 3) Balanced Chassis Torso (10.4 x 9.6)
        drawDitheredShapeU(
            x0 = 7.8f, y0 = 20.1f, x1 = 18.2f, y1 = 29.7f,
            rTl = 1.95f, rTr = 1.95f, rBr = 2.3f, rBl = 2.3f,
            cells = body.torsoDitherCells,
            extrudeDx = exDx * 0.70f,
            extrudeDy = -0.25f,
            extrudeColor = body.extrude,
            unit = unit,
        )
        // Neck connector seam
        drawPxU(9.2f, 19.9f, 7.6f, 0.95f, Color(0xAA141A21), unit)
        // HSR speed stripe + chest headlight core
        drawPxU(8.0f, 23.6f, 10.0f, 1.25f, body.stripe, unit)
        drawSolidRoundedU(
            x0 = 11.4f, y0 = 26.0f, x1 = 14.6f, y1 = 27.6f,
            rTl = 0.75f, rTr = 0.75f, rBr = 0.75f, rBl = 0.75f,
            color = Color.White.copy(alpha = 0.75f), unit = unit,
        )
        drawPxU(12.1f, 26.4f, 1.8f, 0.8f, body.led, unit)
        // Lower belt trim
        drawPxU(8.3f, 28.5f, 9.4f, 0.65f, body.extrude.copy(alpha = 0.57f), unit)

        // 4..8) Head + Visor + LED Face + Decoupled Headwear Layer
        drawSpiritHeadAndHeadwear(
            appearance = appearance,
            unit = unit,
            isBlinking = isBlinking,
        )

        // Reserved activity prop hook (future code/video/game micro-props can render here)
        drawActivityMicroPropSlot(activityCode = activityCode, unit = unit)
    }
}

private fun DrawScope.drawStandingLeg(
    body: SpiritBody,
    lx: Float,
    dxU: Float,
    dyU: Float,
    f: Int,
    unit: Float,
) {
    val x = lx + dxU
    val y = dyU
    drawSolidRoundedU(
        x0 = x + 0.15f, y0 = 29.2f + y, x1 = x + 3.15f, y1 = 33.2f + y,
        rTl = 0.7f, rTr = 0.7f, rBr = 0.7f, rBl = 0.7f,
        color = body.extrude, unit = unit,
    )
    drawPxU(x + 0.55f, 29.8f + y, 1.0f, 2.5f, body.bodyRamp[2].copy(alpha = 0.59f), unit)
    drawSolidRoundedU(
        x0 = x - 0.1f, y0 = 32.3f + y, x1 = x + 3.4f, y1 = 35.6f + y,
        rTl = 0.9f, rTr = 0.9f, rBr = 1.25f, rBl = 1.25f,
        color = body.boot, unit = unit,
    )
    drawPxU(x + if (f >= 0) 1.5f else 0.45f, 34.0f + y, 1.4f, 0.85f, body.bootHi, unit)
}

private fun DrawScope.drawArm(
    body: SpiritBody,
    bounds: ArmBounds,
    cells: List<DitherCell>,
    exDx: Float,
    unit: Float,
) {
    drawDitheredShapeU(
        x0 = bounds.x0, y0 = 21.3f, x1 = bounds.x1, y1 = 28.1f,
        rTl = 0.95f, rTr = 0.95f, rBr = 0.95f, rBl = 0.95f,
        cells = cells,
        extrudeDx = exDx * 0.25f,
        extrudeDy = -0.18f,
        extrudeColor = body.extrude,
        unit = unit,
    )
    val visCx = (bounds.visX0 + bounds.visX1) * 0.5f
    drawPxU(bounds.visX0 + 0.1f, 25.9f, (bounds.visX1 - bounds.visX0) - 0.2f, 0.75f, body.stripe, unit)
    drawSolidRoundedU(
        x0 = visCx - 0.78f, y0 = 26.7f, x1 = visCx + 0.78f, y1 = 28.3f,
        rTl = 0.7f, rTr = 0.7f, rBr = 0.7f, rBl = 0.7f,
        color = body.headRamp[4], unit = unit,
    )
}

internal fun DrawScope.drawSpiritHeadAndHeadwear(
    appearance: SpiritAppearance,
    unit: Float,
    isBlinking: Boolean,
    profile: Float = 0f,
) {
    val body = appearance.body
    val f = body.facing
    val exDx = if (f >= 0) -1.15f else 1.15f

    // 4) Side signal ear-studs (automatically hidden when wearing headset)
    if (!appearance.headwear.hidesSideEarStuds && profile < 0.45f) {
        drawSolidRoundedU(3.6f, 12.0f, 5.2f, 15.6f, 0.7f, 0.7f, 0.7f, 0.7f, body.extrude, unit)
        drawPxU(3.9f, 12.9f, 0.7f, 1.8f, body.stripe, unit)
        drawSolidRoundedU(20.8f, 12.0f, 22.4f, 15.6f, 0.7f, 0.7f, 0.7f, 0.7f, body.extrude, unit)
        drawPxU(21.4f, 12.9f, 0.7f, 1.8f, body.stripe, unit)
    }

    // 5) Signature flat-top squircle head
    val rBr = if (f >= 0) 2.8f else 2.1f
    val rBl = if (f >= 0) 2.1f else 2.8f
    drawDitheredShapeU(
        x0 = 4.6f, y0 = 6.9f, x1 = 21.4f, y1 = 20.0f,
        rTl = 3.1f, rTr = 3.1f, rBr = rBr, rBl = rBl,
        cells = body.headDitherCells,
        extrudeDx = exDx,
        extrudeDy = -0.85f,
        extrudeColor = body.extrude,
        unit = unit,
    )
    drawPxU(8.0f, 7.4f, 6.2f, 0.6f, Color.White.copy(alpha = 0.25f), unit)

    // 6) Wide obsidian HSR windshield visor
    val shift = if (f >= 0) 0.35f else -0.35f
    // 侧脸时把弧形风挡转向车头，露出靠过道一侧的耳机和机身。
    val vx0 = (6.3f + shift) * (1f - profile) + 11.4f * profile
    val vx1 = (19.7f + shift) * (1f - profile) + 21.7f * profile
    val vy0 = 9.4f
    val vy1 = 17.5f
    drawSolidRoundedU(vx0 - 0.35f, vy0 - 0.35f, vx1 + 0.35f, vy1 + 0.35f, 2.2f, 2.2f, 2.0f, 2.0f, body.extrude, unit)
    drawSolidRoundedU(vx0, vy0, vx1, vy1, 1.9f, 1.9f, 1.7f, 1.7f, Color(0xFF131920), unit)
    drawPxU(vx0 + 1.0f, vy0 + 0.75f, 2.6f, 0.6f, Color.White.copy(alpha = 0.23f), unit)
    drawPxU(vx0 + 0.7f, vy0 + 1.45f, 1.3f, 0.5f, Color.White.copy(alpha = 0.15f), unit)

    // 7) Glowing pixel LED face
    val faceLeft = vx0 + profile * 0.25f
    val faceRight = vx1 + profile * 1.6f
    clipRect(left = vx0 * unit, top = vy0 * unit, right = vx1 * unit, bottom = vy1 * unit) {
        drawPixelVisorFace(
            vx0 = faceLeft, vy0 = vy0, vx1 = faceRight,
            mood = body.mood,
            led = body.led,
            blush = body.blush,
            isBlinking = isBlinking,
            unit = unit,
        )
    }

    if (profile > 0.45f) {
        val ear = 4f + 2.6f * profile
        val headphones = appearance.headwear == SpiritHeadwear.HEADSET
        val shell = if (headphones) Color(0xFF202938) else body.extrude
        val trim = if (headphones) Color(0xFF74C3FF) else body.stripe
        if (headphones) {
            drawPxU(ear + 1f, 5.8f, 7f, 1.3f, shell, unit)
            drawPxU(ear + 0.5f, 6.5f, 1.4f, 6f, shell, unit)
        }
        drawSolidRoundedU(
            ear - 1f, 10.8f, ear + 3.4f, 16.8f, 1f, 1f, 1f, 1f, shell, unit,
        )
        drawPxU(ear, 12f, 2.2f, 3.3f, trim, unit)
        drawPxU(ear, 12f, 1f, 1f, Color.White, unit)
        if (headphones) return
    }
    drawSpiritHeadwear(headwear = appearance.headwear, unit = unit)
}

internal fun DrawScope.drawPixelVisorFace(
    vx0: Float,
    vy0: Float,
    vx1: Float,
    mood: SpiritMood,
    led: Color,
    blush: Color,
    isBlinking: Boolean,
    unit: Float,
    eyeOffset: Offset = Offset.Zero,
) {
    val cx = (vx0 + vx1) * 0.5f
    val eyeX = cx + eyeOffset.x
    val eyeY = vy0 + eyeOffset.y
    // Cheek LED blush bars
    drawPxU(cx - 4.7f, vy0 + 5.1f, 1.4f, 0.75f, blush.copy(alpha = 0.86f), unit)
    drawPxU(cx + 3.3f, vy0 + 5.1f, 1.4f, 0.75f, blush.copy(alpha = 0.86f), unit)

    if (isBlinking) {
        drawPxU(eyeX - 3.6f, eyeY + 3.4f, 2.1f, 0.75f, led, unit)
        drawPxU(eyeX + 1.5f, eyeY + 3.4f, 2.1f, 0.75f, led, unit)
        drawPxU(cx - 0.8f, vy0 + 5.3f, 1.6f, 0.7f, led, unit)
        return
    }

    when (mood) {
        SpiritMood.HAPPY_ARC -> {
            for (ex in floatArrayOf(eyeX - 3.7f, eyeX + 1.5f)) {
                drawPxU(ex, eyeY + 3.5f, 0.75f, 0.85f, led, unit)
                drawPxU(ex + 0.65f, eyeY + 2.6f, 0.9f, 0.9f, led, unit)
                drawPxU(ex + 1.45f, eyeY + 3.5f, 0.75f, 0.85f, led, unit)
            }
            drawPxU(cx - 0.8f, vy0 + 5.2f, 1.6f, 0.75f, led, unit)
        }
        SpiritMood.SPARKLE_DOT -> {
            for (ex in floatArrayOf(eyeX - 3.5f, eyeX + 1.5f)) {
                drawPxU(ex, eyeY + 2.3f, 2.0f, 2.5f, led, unit)
                drawPxU(ex, eyeY + 2.3f, 0.85f, 0.85f, Color.White, unit)
            }
            drawPxU(cx - 0.9f, vy0 + 5.4f, 1.8f, 0.7f, led, unit)
        }
        SpiritMood.CHILL_CAT -> {
            for (ex in floatArrayOf(eyeX - 3.7f, eyeX + 1.5f)) {
                drawPxU(ex, eyeY + 3.1f, 2.2f, 0.85f, led, unit)
                drawPxU(ex + 0.5f, eyeY + 3.95f, 1.2f, 0.65f, led, unit)
            }
            drawPxU(cx - 1.1f, vy0 + 5.3f, 0.75f, 0.65f, led, unit)
            drawPxU(cx - 0.35f, vy0 + 4.8f, 0.7f, 0.65f, led, unit)
            drawPxU(cx + 0.35f, vy0 + 5.3f, 0.75f, 0.65f, led, unit)
        }
        SpiritMood.WINK_PROUD -> {
            drawPxU(eyeX - 3.5f, eyeY + 2.4f, 2.0f, 2.3f, led, unit)
            drawPxU(eyeX - 3.5f, eyeY + 2.4f, 0.8f, 0.8f, Color.White, unit)
            drawPxU(eyeX + 1.5f, eyeY + 2.5f, 0.85f, 0.75f, led, unit)
            drawPxU(eyeX + 2.35f, eyeY + 3.2f, 0.85f, 0.75f, led, unit)
            drawPxU(eyeX + 1.5f, eyeY + 3.9f, 0.85f, 0.75f, led, unit)
            drawPxU(cx - 0.9f, vy0 + 5.3f, 1.8f, 0.75f, led, unit)
        }
        SpiritMood.CHEERFUL_OPEN -> {
            for (ex in floatArrayOf(eyeX - 3.5f, eyeX + 1.6f)) {
                drawPxU(ex, eyeY + 2.4f, 1.9f, 2.2f, led, unit)
                drawPxU(ex + 0.2f, eyeY + 2.5f, 0.7f, 0.7f, Color.White, unit)
            }
            drawPxU(cx - 1.0f, vy0 + 5.0f, 2.0f, 0.65f, led, unit)
            drawPxU(cx - 0.65f, vy0 + 5.65f, 1.3f, 0.6f, led, unit)
        }
        SpiritMood.STAR_EYES -> {
            for (ex in floatArrayOf(eyeX - 3.6f, eyeX + 1.4f)) {
                drawPxU(ex + 0.75f, eyeY + 2.0f, 0.8f, 2.7f, led, unit)
                drawPxU(ex, eyeY + 2.9f, 2.3f, 0.9f, led, unit)
                drawPxU(ex + 0.75f, eyeY + 2.9f, 0.8f, 0.9f, Color.White, unit)
            }
            drawPxU(cx - 0.7f, vy0 + 5.4f, 1.4f, 0.65f, led, unit)
        }
        SpiritMood.MONOCLE_CALM -> {
            drawPxU(eyeX - 3.5f, eyeY + 2.6f, 1.9f, 2.1f, led, unit)
            drawPxU(eyeX - 3.5f, eyeY + 2.6f, 0.75f, 0.75f, Color.White, unit)
            val gold = Color(0xFFF2C14E)
            drawPxU(eyeX + 1.1f, eyeY + 2.0f, 2.8f, 0.6f, gold, unit)
            drawPxU(eyeX + 1.1f, eyeY + 4.6f, 2.8f, 0.6f, gold, unit)
            drawPxU(eyeX + 1.1f, eyeY + 2.0f, 0.6f, 3.2f, gold, unit)
            drawPxU(eyeX + 3.3f, eyeY + 2.0f, 0.6f, 3.2f, gold, unit)
            drawPxU(eyeX + 2.0f, eyeY + 3.0f, 1.0f, 1.2f, led, unit)
            drawPxU(cx - 0.8f, vy0 + 5.4f, 1.6f, 0.65f, led, unit)
        }
        SpiritMood.WIDE_SPARKLE -> {
            for (ex in floatArrayOf(eyeX - 3.7f, eyeX + 1.5f)) {
                drawPxU(ex, eyeY + 2.1f, 2.2f, 2.7f, led, unit)
                drawPxU(ex, eyeY + 2.1f, 0.9f, 0.9f, Color.White, unit)
                drawPxU(ex + 1.4f, eyeY + 4.0f, 0.65f, 0.65f, Color.White, unit)
            }
            drawPxU(cx - 0.8f, vy0 + 5.3f, 1.6f, 0.7f, led, unit)
        }
    }
}

// ============================================================================
// Core Layer 2: Modular Replaceable Headwear / Accessory Layer
// ============================================================================

private fun DrawScope.drawSpiritHeadwear(headwear: SpiritHeadwear, unit: Float) {
    when (headwear) {
        SpiritHeadwear.NONE -> Unit

        SpiritHeadwear.FLOWER -> {
            val fx = 16.8f
            val fy = 3.3f
            val pink = Color(0xFFF7C9DA)
            val gold = Color(0xFFF2C14E)
            drawPxU(fx + 2f, fy + 0f, 1f, 1f, pink, unit)
            drawPxU(fx + 2f, fy + 1f, 1f, 1f, gold, unit)
            drawPxU(fx + 0f, fy + 2f, 1f, 1f, pink, unit)
            drawPxU(fx + 1f, fy + 2f, 3f, 1f, gold, unit)
            drawPxU(fx + 4f, fy + 2f, 1f, 1f, pink, unit)
            drawPxU(fx + 0f, fy + 3f, 2f, 1f, Color.White, unit)
            drawPxU(fx + 2f, fy + 3f, 1f, 1f, gold, unit)
            drawPxU(fx + 3f, fy + 3f, 2f, 1f, Color.White, unit)
            drawPxU(fx + 1f, fy + 4f, 1f, 1f, Color.White, unit)
            drawPxU(fx + 2f, fy + 4f, 1f, 1f, pink, unit)
            drawPxU(fx + 3f, fy + 4f, 1f, 1f, Color.White, unit)
        }

        SpiritHeadwear.HEADSET -> {
            val band = Color(0xFF232833)
            val cup = Color(0xFF151921)
            val accent = Color(0xFF60A5FA)
            val mic = Color(0xFF2B3240)
            drawPxU(6.4f, 4.7f, 13.2f, 1.15f, band, unit)
            drawPxU(8.6f, 4.7f, 8.8f, 0.5f, accent, unit)
            drawPxU(4.8f, 5.7f, 1.8f, 1.2f, band, unit)
            drawPxU(19.4f, 5.7f, 1.8f, 1.2f, band, unit)
            drawPxU(3.8f, 6.9f, 1.2f, 4.6f, band, unit)
            drawPxU(21.0f, 6.9f, 1.2f, 4.6f, band, unit)
            drawPxU(2.8f, 10.9f, 2.4f, 5.2f, cup, unit)
            drawPxU(3.4f, 11.9f, 1.0f, 3.2f, accent, unit)
            drawPxU(3.8f, 16.1f, 1.0f, 1.8f, mic, unit)
            drawPxU(4.8f, 17.5f, 2.4f, 0.9f, mic, unit)
            drawPxU(7.2f, 17.5f, 1.5f, 0.9f, Color(0xFF7EE8FF), unit)
            drawPxU(20.8f, 10.9f, 2.4f, 5.2f, cup, unit)
            drawPxU(21.6f, 11.9f, 1.0f, 3.2f, accent, unit)
        }

        SpiritHeadwear.SCARF -> {
            val sy = 18.8f
            val red = Color(0xFFD0473C)
            val darkRed = Color(0xFF9E3029)
            for (col in 0 until 15) {
                val gx = 5.5f + col
                drawPxU(gx, sy, 1f, 1f, if (col % 2 == 0) red else darkRed, unit)
                drawPxU(gx, sy + 1f, 1f, 1f, red, unit)
                drawPxU(gx, sy + 2f, 1f, 1f, if (col % 2 == 0) darkRed else red, unit)
            }
            drawPxU(20.5f, sy + 0.8f, 1.2f, 1.8f, red, unit)
            drawPxU(15.6f, sy + 3.0f, 2.9f, 3.3f, red, unit)
            drawPxU(16.6f, sy + 3.4f, 1.0f, 1.2f, darkRed, unit)
            drawPxU(15.6f, sy + 6.3f, 0.95f, 1.4f, red, unit)
            drawPxU(17.55f, sy + 6.3f, 0.95f, 1.4f, red, unit)
        }

        SpiritHeadwear.RAIL_CAP -> {
            drawPxU(5.2f, 5.9f, 15.6f, 1.2f, Color(0xFF0F1724), unit)
            drawPxU(7.6f, 5.9f, 6.0f, 0.5f, Color(0xFF334B6E), unit)
            drawPxU(6.6f, 4.8f, 12.8f, 1.1f, Color(0xFFF2C14E), unit)
            drawPxU(6.0f, 2.2f, 14.0f, 2.6f, Color(0xFF1D2F4A), unit)
            drawPxU(7.4f, 1.6f, 11.2f, 0.8f, Color(0xFF334E75), unit)
            drawPxU(11.2f, 2.9f, 3.6f, 1.3f, Color(0xFFF2C14E), unit)
            drawPxU(12.4f, 3.2f, 1.2f, 0.75f, Color(0xFFD0473C), unit)
        }

        SpiritHeadwear.BOW -> {
            val bx = 15.6f
            val by = 3.5f
            val coral = Color(0xFFEC6F9A)
            val knot = Color(0xFFB53C66)
            drawPxU(bx + 0f, by + 0f, 2.2f, 4.0f, coral, unit)
            drawPxU(bx + 2.2f, by + 0.9f, 1.0f, 2.2f, coral, unit)
            drawPxU(bx + 3.2f, by + 1.3f, 1.1f, 1.4f, knot, unit)
            drawPxU(bx + 4.3f, by + 0.9f, 1.0f, 2.2f, coral, unit)
            drawPxU(bx + 5.3f, by + 0f, 2.2f, 4.0f, coral, unit)
        }

        SpiritHeadwear.ANTENNA -> {
            drawPxU(10.6f, 6.0f, 4.8f, 1.0f, Color(0xFF1D1D1B), unit)
            drawPxU(12.0f, 3.3f, 2.0f, 2.7f, Color(0xFF3A3A37), unit)
            drawPxU(12.0f, 1.1f, 2.0f, 2.2f, Color(0xFFFF6B5E), unit)
            drawPxU(10.8f, 1.7f, 4.4f, 1.0f, Color(0xFFFF6B5E), unit)
            drawPxU(12.4f, 1.7f, 1.2f, 1.0f, Color(0xFFFFD6D1), unit)
        }

        SpiritHeadwear.TOP_HAT -> {
            val hat = Color(0xFF191B20)
            drawPxU(6.4f, 5.9f, 13.2f, 1.15f, hat, unit)
            drawPxU(8.2f, 1.7f, 9.6f, 4.2f, hat, unit)
            drawPxU(8.2f, 4.7f, 9.6f, 1.2f, Color(0xFFD0473C), unit)
            drawPxU(9.6f, 2.4f, 1.3f, 2.0f, Color(0xFF474D5C), unit)
        }

        SpiritHeadwear.CROWN -> {
            val cx = 8.0f
            val cy = 2.1f
            val gold = Color(0xFFF2C14E)
            val baseGold = Color(0xFFC99A2E)
            drawPxU(cx + 0.0f, cy + 3.6f, 10.0f, 1.1f, baseGold, unit)
            drawPxU(cx + 0.0f, cy + 1.8f, 10.0f, 1.8f, gold, unit)
            drawPxU(cx + 0.0f, cy + 0.0f, 1.9f, 1.8f, gold, unit)
            drawPxU(cx + 4.05f, cy + 0.0f, 1.9f, 1.8f, gold, unit)
            drawPxU(cx + 8.1f, cy + 0.0f, 1.9f, 1.8f, gold, unit)
            drawPxU(cx + 2.6f, cy + 2.2f, 1.2f, 1.2f, Color(0xFFD0473C), unit)
            drawPxU(cx + 6.2f, cy + 2.2f, 1.2f, 1.2f, Color(0xFF3B82F6), unit)
        }
    }
}

/**
 * 预留动作/道具扩展槽位（当前保持清爽，后续可在手部叠加敲代码键盘、游戏手柄、视频平板等像素动画帧）。
 */
@Suppress("UNUSED_PARAMETER")
private fun DrawScope.drawActivityMicroPropSlot(
    activityCode: String?,
    unit: Float,
) {
    // Intentionally left clean until V2 activity animations (code/video/game) are designed.
}

// ============================================================================
// Low-level Pixel & Rounded-Dither Drawing Primitives
// ============================================================================

private fun buildRoundedRectPath(
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    rTl: Float,
    rTr: Float,
    rBr: Float,
    rBl: Float,
    unit: Float,
): Path = Path().apply {
    addRoundRect(
        RoundRect(
            rect = Rect(x0 * unit, y0 * unit, x1 * unit, y1 * unit),
            topLeft = CornerRadius(rTl * unit, rTl * unit),
            topRight = CornerRadius(rTr * unit, rTr * unit),
            bottomRight = CornerRadius(rBr * unit, rBr * unit),
            bottomLeft = CornerRadius(rBl * unit, rBl * unit),
        ),
    )
}

private fun DrawScope.drawSolidRoundedU(
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    rTl: Float,
    rTr: Float,
    rBr: Float,
    rBl: Float,
    color: Color,
    unit: Float,
) {
    val path = buildRoundedRectPath(x0, y0, x1, y1, rTl, rTr, rBr, rBl, unit)
    drawPath(path = path, color = color)
}

private fun DrawScope.drawDitheredShapeU(
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    rTl: Float,
    rTr: Float,
    rBr: Float,
    rBl: Float,
    cells: List<DitherCell>,
    extrudeDx: Float,
    extrudeDy: Float,
    extrudeColor: Color?,
    unit: Float,
) {
    if (extrudeColor != null) {
        val exPath = buildRoundedRectPath(
            x0 = x0 + extrudeDx,
            y0 = y0 + extrudeDy,
            x1 = x1 + extrudeDx,
            y1 = y1 + extrudeDy,
            rTl = rTl,
            rTr = rTr,
            rBr = rBr,
            rBl = rBl,
            unit = unit,
        )
        drawPath(path = exPath, color = extrudeColor)
    }

    val frontPath = buildRoundedRectPath(x0, y0, x1, y1, rTl, rTr, rBr, rBl, unit)
    clipPath(frontPath) {
        // Overlap cells by +0.5px to prevent hairline subpixel seams on arbitrary DPI scaling
        val cellSize = Size(unit + 0.5f, unit + 0.5f)
        for (i in cells.indices) {
            val cell = cells[i]
            drawRect(
                color = cell.color,
                topLeft = Offset(cell.gx * unit, cell.gy * unit),
                size = cellSize,
            )
        }
    }
}

private fun DrawScope.drawPxU(
    gx: Float,
    gy: Float,
    gw: Float,
    gh: Float,
    color: Color,
    unit: Float,
) {
    drawRect(
        color = color,
        topLeft = Offset(gx * unit, gy * unit),
        size = Size(gw * unit, gh * unit),
    )
}
