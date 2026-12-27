package com.hsr.railfocus.ui.focus

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

private const val ROOF = WINDOW_TOP - 8f
private const val FLOOR = WINDOW_BOTTOM + 8f
private const val CURB = 124f
private const val BAY = SCENERY_WIDTH / 3f

// 拱顶过渡到竖直侧壁。每环的背光端淡入同一块底色，画布两端也能无缝衔接。
private val segment = Path().apply {
    moveTo(0f, CURB)
    lineTo(0f, 77f)
    cubicTo(0f, 52f, 17f, 33f, 42f, ROOF)
    lineTo(BAY - 10f, ROOF)
    lineTo(BAY - 10f, CURB)
    close()
}
private val wallLight = Brush.horizontalGradient(
    listOf(Color(0x593F638A), Color(0x003F638A)), 0f, BAY - 10f,
)
private val lampGlow = Brush.radialGradient(
    0f to Color(0x7DFFD08A),
    0.34f to Color(0x43FFBF71),
    1f to Color(0x00FFAE65),
    center = Offset.Zero,
    radius = 1f,
)

/** 衬砌覆盖整块画布，左右各多盖一点，避免卷轴取整后从拼缝漏出雨雪和天光。 */
internal fun DrawScope.tunnel(sky: WindowScenery) {
    val roof = sky.tone(Color(0xFF142337), Color(0xFF0D192B))
    val wall = sky.tone(Color(0xFF23384F), Color(0xFF162842))
    val base = sky.tone(Color(0xFF152539), Color(0xFF0F1A2B))
    panel(base, -1f, ROOF, SCENERY_WIDTH + 2f, FLOOR - ROOF)
    drawRect(
        Brush.verticalGradient(listOf(roof, wall), ROOF, 88f),
        Offset(-1f, ROOF), Size(SCENERY_WIDTH + 2f, CURB - ROOF),
    )
    repeat(3) { i ->
        translate(left = 8f + i * BAY) { drawPath(segment, wallLight) }
        // 首尾各留半个灯距，出洞画稿镜像后间距仍然连续。
        translate((i + 0.5f) * BAY, 67f) {
            scale(54f, 32f, Offset.Zero) { drawCircle(lampGlow, 1f, Offset.Zero) }
            panel(Color(0xFFFFBE62), -16f, -2f, 32f, 4f, 2f)
            panel(Color(0xFFFFE49C), -15.4f, -1.6f, 30.8f, 3.2f, 1.6f)
        }
    }
}

/** 两道线槽跨过整片洞壁。检修箱更靠近列车，在相邻图块中沿用同一相位。 */
internal fun DrawScope.drawTunnelServices(cabin: CarriageLayout, left: Float) {
    val rail = Color(0xFF0C192A)
    panel(rail, 0f, 102f, cabin.width, 4.2f)
    panel(rail, 0f, 110f, cabin.width, 4.2f)
    val interval = SCENERY_WIDTH * 2f
    var x = -(left * 1.5f - 380f).mod(interval)
    while (x < cabin.width) {
        val casing = Color(0xFF354F6D)
        panel(casing, x, 88f, 31f, 28f, 6f)
        panel(casing, x, 104f, 31f, CURB - 104f)
        panel(Color(0xFF88E4C4), x + 10.5f, 94f, 10f, 2.8f, 1.4f)
        x += interval
    }
}

/** 灯影固定在玻璃上，由洞壁范围裁掉露天部分。 */
internal fun DrawScope.drawTunnelReflection(cabin: CarriageLayout) {
    for (x in cabin.windowStarts) {
        val w = cabin.windowWidth(x)
        panel(Color(0x0CF9F3E3), x + w * 0.20f, 39f, w * 0.60f, 2.8f, 1.4f)
    }
}
