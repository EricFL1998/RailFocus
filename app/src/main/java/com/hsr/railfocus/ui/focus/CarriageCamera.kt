package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// x 沿车厢，y 向下（地板为 0），z 朝向观察者。门和窗在同一面墙上。
internal const val AISLE_HALF = 24f
internal const val REAR_Z = -134f
internal const val NEAR_Z = 90f
internal const val AISLE_Z = 0f

// 行李架上沿距画面顶部约 24 个车厢单位。侧视时为固定尺寸的控件留白。
internal fun carriageTopInset(unit: Dp) = (42.dp / unit - 24f).coerceIn(0f, 40f)

/** 局部坐标轴也保留齐次坐标 w，最后一步才做透视除法。 */
internal class Projection(val u: Float, val v: Float, val w: Float) {
    operator fun times(k: Float) = Projection(u * k, v * k, w * k)
    operator fun plus(b: Projection) = Projection(u + b.u, v + b.v, w + b.w)
}

/**
 * 从侧视进入观察视角后，左右绕过道转动，上下独立调节俯仰。
 * reveal 表示从侧视进入俯视的进度，绕行时保持展开，靠近初始视角时合拢。
 */
internal class CarriageCamera(
    private val center: Float,
    tilt: Offset,
    val reveal: Float = CarriageOrbit(tilt).lift,
    private val viewWidth: Float = 424f,
    val wallZ: Float = REAR_Z - 30f,
    topInset: Float = 0f,
    seatBackTrays: Boolean = false,
) {
    // 普通座间距短，斜俯视时减弱两端的透视和偏航，避免头枕遮住后一排的桌面。
    private val maxYaw = if (seatBackTrays) 0.18f else 0.34f
    private val yaw = tilt.x * reveal * maxYaw * minOf(1f, 572f / viewWidth)
    private val pitch = 0.066f + (0.97f + tilt.y * 0.12f) * reveal
    private val sy = sin(yaw)
    private val cy = cos(yaw)
    private val sp = sin(pitch)
    private val cp = cos(pitch)
    private val inverseDistance = reveal / (if (seatBackTrays) 2_600f else 685f)
    // 观察点在车厢长轴上的投影。即使没有偏航，俯视时画面两端的遮挡关系也相反。
    val eyeX = if (inverseDistance > 0f) center - cp * sy / inverseDistance else center
    // 三种席别共用同一个视口，浅车厢不必像 3+2 那样拉远。
    private val depth = ((-wallZ - 88f) / 76f).coerceIn(0f, 1f)
    val zoom = 1f - (0.13f + 0.065f * depth + 0.095f * abs(tilt.x)) * reveal
    val figureScale = 1f - 0.145f * reveal
    private val pivotY = 161f + topInset * (1f - reveal) - reveal * (44f - 38f * depth) + tilt.y * 3f

    val along = Projection(zoom * cy, -zoom * sp * sy, inverseDistance * cp * sy)
    val vertical = Projection(0f, zoom * cp, inverseDistance * sp)
    val across = Projection(zoom * sy, zoom * sp * cy, -inverseDistance * cp * cy)

    fun origin(x: Float, y: Float, z: Float): Projection {
        val dx = x - center
        val dy = y + 62f
        return Projection(
            along.u * dx + across.u * z,
            along.v * dx + vertical.v * dy + across.v * z,
            1f + along.w * dx + vertical.w * dy + across.w * z,
        )
    }

    fun project(u: Float, v: Float, w: Float) = Offset(center + u / w, pivotY + v / w)

    // 长车厢只绘制取景框内和边缘可能露出的模型。
    fun visible(x: Float, z: Float, margin: Float = 54f): Boolean {
        val p = origin(x, -40f, z)
        return p.w > 0f && abs(p.u) < (viewWidth * 0.5f + margin) * p.w
    }

    fun point(x: Float, y: Float, z: Float): Offset {
        val p = origin(x, y, z)
        return project(p.u, p.v, p.w)
    }

    // 车窗图层已经是物理像素，其余画布使用车厢单位。
    fun plane(o: Projection, first: Projection, second: Projection, pixels: Float = 1f): Matrix = Matrix().apply {
        this[0, 0] = first.u + center * first.w
        this[0, 1] = first.v + pivotY * first.w
        this[0, 3] = first.w / pixels
        this[1, 0] = second.u + center * second.w
        this[1, 1] = second.v + pivotY * second.w
        this[1, 3] = second.w / pixels
        this[3, 0] = (o.u + center * o.w) * pixels
        this[3, 1] = (o.v + pivotY * o.w) * pixels
        this[3, 3] = o.w
    }

    fun wall(pixels: Float) = plane(origin(0f, -DOOR_BOTTOM, wallZ), along, vertical, pixels)
    fun horizontal(y: Float) = plane(origin(0f, y, 0f), along, across)
}

internal inline fun DrawScope.onPlane(matrix: Matrix, draw: DrawScope.() -> Unit) {
    withTransform({ transform(matrix) }, draw)
}
