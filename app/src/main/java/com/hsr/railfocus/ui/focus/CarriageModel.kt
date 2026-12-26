package com.hsr.railfocus.ui.focus

import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.cos
import kotlin.math.sin

/**
 * 车厢中一个局部坐标系。转动头、手上的物品时，网格和面上的像素细节一起旋转。
 * x 向车头，y 向下，z 朝外。乘客保留头像的 26 × 38 逻辑网格。
 */
internal class CarriageModel(
    private val scope: DrawScope,
    private val camera: CarriageCamera,
    private val origin: Projection,
    private val xAxis: Projection = camera.along,
    private val yAxis: Projection = camera.vertical,
    private val zAxis: Projection = camera.across,
    private val mirrored: Boolean = false,
    private val scale: Float = 1f,
    private val brush: Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeJoin = Paint.Join.ROUND
    },
    private val path: Path = Path(),
) {
    fun turned(x: Float, y: Float, roll: Float, yaw: Float = 0f): CarriageModel {
        val c = cos(roll)
        val s = sin(roll)
        val tilted = xAxis * c + yAxis * s
        val v = yAxis * c + xAxis * -s
        val u = tilted * cos(yaw) + zAxis * -sin(yaw)
        val w = tilted * sin(yaw) + zAxis * cos(yaw)
        val pivot = origin + xAxis * x + yAxis * y
        return CarriageModel(scope, camera, pivot + u * -x + v * -y, u, v, w, mirrored, scale, brush, path)
    }

    fun point(x: Float, y: Float, z: Float) = camera.project(
        origin.u + xAxis.u * x + yAxis.u * y + zAxis.u * z,
        origin.v + xAxis.v * x + yAxis.v * y + zAxis.v * z,
        origin.w + xAxis.w * x + yAxis.w * y + zAxis.w * z,
    )

    fun front(z: Float, draw: DrawScope.() -> Unit) {
        val a = point(0f, 0f, z)
        val b = point(1f, 0f, z)
        val c = point(1f, 1f, z)
        val cross = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
        if ((cross < 0f) != mirrored || cross == 0f) return
        scope.onPlane(camera.plane(origin + zAxis * z, xAxis, yAxis), draw)
    }

    fun top(y: Float, draw: DrawScope.() -> Unit) {
        scope.onPlane(camera.plane(origin + yAxis * y, xAxis, zAxis), draw)
    }

    // 按视角判断局部 -x 面是否朝向镜头，反向车也使用同一套遮挡顺序。
    fun leftFacesViewer(x: Float): Boolean {
        val a = point(x, 0f, 0f)
        val b = point(x, 0f, 1f) - a
        val c = point(x, 1f, 0f) - a
        return (b.x * c.y - b.y * c.x > 0f) != mirrored
    }

    // 书页和显示屏的法线朝向局部 -x，转到背面时不能穿透外壳。
    fun inside(x: Float, draw: DrawScope.() -> Unit) {
        if (leftFacesViewer(x)) {
            scope.onPlane(camera.plane(origin + xAxis * x, zAxis, yAxis), draw)
        }
    }

    // 按投影后的绕序选面，转过正侧视时，两端的可见性自动交换。
    private fun face(a: Offset, b: Offset, c: Offset, d: Offset, color: Color) {
        val cross = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
        if ((cross < 0f) != mirrored || cross == 0f) return
        path.rewind()
        path.moveTo(a.x, a.y)
        path.lineTo(b.x, b.y)
        path.lineTo(c.x, c.y)
        path.lineTo(d.x, d.y)
        path.close()
        brush.color = color.toArgb()
        scope.drawContext.canvas.nativeCanvas.drawPath(path, brush)
    }

    /** 八个角点共享六个面。圆角内缩后再沿投影边缘扫圆，避免各面接缝和悬空的顶面。 */
    fun block(
        left: Float, top: Float, right: Float, bottom: Float,
        far: Float, near: Float, color: Color, radius: Float,
        cap: Color = lerp(color, Color.White, 0.24f),
        end: Color = lerp(color, Color.Black, 0.25f),
        lean: Float = 0f,
    ) {
        val r = minOf(radius, (right - left) * 0.48f, (bottom - top) * 0.48f, (near - far) * 0.48f)
        val x0 = left + r
        val x1 = right - r
        val y0 = top + r
        val y1 = bottom - r
        val a = point(x0 + lean, y0, near - r)
        val b = point(x1 + lean, y0, near - r)
        val c = point(x1, y1, near - r)
        val d = point(x0, y1, near - r)
        val e = point(x0 + lean, y0, far + r)
        val f = point(x1 + lean, y0, far + r)
        val g = point(x1, y1, far + r)
        val h = point(x0, y1, far + r)
        brush.strokeWidth = 2f * r * camera.zoom * scale / origin.w
        face(e, h, g, f, color)
        face(d, c, g, h, end)
        face(e, a, d, h, end)
        face(b, f, g, c, end)
        face(e, f, b, a, cap)
        face(a, b, c, d, color)
    }
}

internal fun DrawScope.model(
    camera: CarriageCamera, x: Float, y: Float, z: Float, scale: Float, mirrored: Boolean = false,
    depthScale: Float = scale,
) = CarriageModel(
    this, camera, camera.origin(x, y, z), camera.along * (if (mirrored) -scale else scale),
    camera.vertical * scale, camera.across * depthScale, mirrored, scale,
)
