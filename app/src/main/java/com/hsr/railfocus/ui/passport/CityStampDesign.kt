package com.hsr.railfocus.ui.passport

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal const val StampSide = 160f

/** 各项为印版上相对于左上角的中心坐标，刻线、底色与印文共用一个坐标系。 */
internal data class StampImprintLayout(
    val headerY: Int = 32,
    val emblemY: Int = 60,
    val emblemSize: Int = 39,
    val cityY: Int = 92,
    val motifY: Int = 110,
    val dateY: Int = 130,
    val emblemX: Int = 80,
    val cityX: Int = 80,
    val cityWidth: Int = 116,
    val headerX: Int = 80,
    val motifX: Int = 80,
    val dateX: Int = 80,
    val reverseEmblem: Boolean = false,
    val reverseHeader: Boolean = false,
    val reverseCity: Boolean = false,
    val reverseDate: Boolean = false,
)

internal fun StampShapeStyle.imprintLayout(longName: Boolean): StampImprintLayout = when (this) {
    StampShapeStyle.ROUND, StampShapeStyle.OCTAGON -> StampImprintLayout()
    StampShapeStyle.TICKET_RECT -> StampImprintLayout(
        headerY = 23, emblemY = 59, emblemSize = 44, motifY = 112, dateY = 137,
    )
    StampShapeStyle.POSTAGE -> StampImprintLayout(
        headerY = 24, emblemY = 61, emblemSize = 51, cityY = 101, motifY = 123, dateY = 137,
        reverseCity = true,
    )
    StampShapeStyle.STATION_ARCH -> StampImprintLayout(
        headerY = 35, emblemY = 65, emblemSize = 43, cityY = 99, motifY = 117, dateY = 138,
        reverseDate = true,
    )
    StampShapeStyle.SHIELD -> StampImprintLayout(
        headerY = 29, emblemY = 65, emblemSize = 40, cityY = 96, motifY = 113, dateY = 130,
        cityWidth = 104, reverseHeader = true,
    )
    StampShapeStyle.ROSETTE -> StampImprintLayout(dateY = 129, cityWidth = 106)
    StampShapeStyle.RAIL_SIGN -> StampImprintLayout(
        headerY = 27, emblemY = 56, emblemSize = 40, cityY = 91, motifY = 116, dateY = 134,
        reverseCity = true,
    )
    StampShapeStyle.OVAL -> StampImprintLayout(
        headerY = 35, emblemY = 59, emblemSize = 34, cityY = 87, motifY = 104, dateY = 122,
        reverseDate = true,
    )
    // 票根采用左右分栏，长地名与上方通栏的铁路印记交换位置。
    StampShapeStyle.TICKET_STUB -> StampImprintLayout(
        headerX = if (longName) 107 else 80, headerY = if (longName) 66 else 34,
        emblemX = 40, emblemY = 77, emblemSize = 51,
        cityX = if (longName) 80 else 107, cityY = if (longName) 34 else 66,
        cityWidth = if (longName) 124 else 74, motifX = 107, motifY = 90, dateY = 125,
    )
    StampShapeStyle.STATION_PLATE -> StampImprintLayout(
        emblemX = 33, emblemY = 69, emblemSize = 47, reverseEmblem = true,
        headerX = 107, headerY = 55, cityX = 107, cityY = 81, cityWidth = 87,
        motifX = 35, motifY = 111, dateX = 110, dateY = 111,
    )
}

private val stampCenter = Offset(80f, 80f)
private val rim = Stroke(3.5f, join = StrokeJoin.Round)
private val fine = Stroke(1.65f)
private val perforation = Stroke(1.7f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.2f, 2f)))

private fun plate(left: Float, top: Float, right: Float, bottom: Float, radius: Float = 0f) =
    Path().apply { addRoundRect(RoundRect(Rect(left, top, right, bottom), CornerRadius(radius))) }

internal fun DrawScope.drawStampFrame(style: StampShapeStyle, ink: Color, seed: Int) {
    scale(size.minDimension / StampSide, pivot = Offset.Zero) {
        val faded = ink.copy(alpha = 0.66f)
        val wash = ink.copy(alpha = 0.065f)
        val solid = ink.copy(alpha = 0.98f)
        fun frame(path: Path) {
            drawPath(path, wash)
            drawPath(path, ink, style = rim)
        }
        fun rule(y: Float, left: Float, right: Float) {
            drawLine(faded, Offset(left, y), Offset(right, y), fine.width)
        }
        fun wings(y: Float, gap: Float, span: Float) {
            repeat(3) { i ->
                val dy = y + i * 5f
                val dx = span - i * 5f
                rule(dy, 80f - dx, 80f - gap)
                rule(dy, 80f + gap, 80f + dx)
            }
        }
        when (style) {
            StampShapeStyle.ROUND -> {
                drawCircle(wash, 75f, stampCenter)
                drawCircle(ink, 75f, stampCenter, style = rim)
                drawCircle(faded, 67f, stampCenter, style = perforation)
                rule(120f, 33f, 127f)
            }
            StampShapeStyle.TICKET_RECT -> {
                frame(plate(5f, 5f, 155f, 155f, 22f))
                drawPath(plate(13f, 13f, 147f, 147f, 16f), faded, style = fine)
                rule(34f, 16f, 144f)
                rule(126f, 16f, 144f)
            }
            StampShapeStyle.OCTAGON -> {
                val edge = Path().apply {
                    moveTo(52f, 12f)
                    lineTo(108f, 12f)
                    lineTo(148f, 52f)
                    lineTo(148f, 108f)
                    lineTo(108f, 148f)
                    lineTo(52f, 148f)
                    lineTo(12f, 108f)
                    lineTo(12f, 52f)
                    close()
                }
                frame(edge)
                scale(0.89f, stampCenter) { drawPath(edge, faded, style = fine) }
                rule(120f, 36f, 124f)
            }
            StampShapeStyle.POSTAGE -> {
                // 每一边都是真正内凹的齿孔，保留纸张纹理。
                val edge = Path().apply {
                    moveTo(10f, 5f)
                    for (x in 10 until 150 step 10) quadraticTo(x + 5f, 12f, x + 10f, 5f)
                    quadraticTo(150f, 10f, 155f, 10f)
                    for (y in 10 until 150 step 10) quadraticTo(148f, y + 5f, 155f, y + 10f)
                    quadraticTo(150f, 150f, 150f, 155f)
                    for (x in 150 downTo 20 step 10) quadraticTo(x - 5f, 148f, x - 10f, 155f)
                    quadraticTo(10f, 150f, 5f, 150f)
                    for (y in 150 downTo 20 step 10) quadraticTo(12f, y - 5f, 5f, y - 10f)
                    quadraticTo(10f, 10f, 10f, 5f)
                    close()
                }
                frame(edge)
                drawPath(plate(14f, 14f, 146f, 146f), faded, style = fine)
                rule(34f, 14f, 146f)
                for (x in listOf(34f, 126f)) {
                    drawCircle(faded, 3f, Offset(x, 60f))
                    rule(69f, x - 10f, x + 10f)
                    rule(74f, x - 6f, x + 6f)
                }
                drawPath(plate(14f, 88f, 146f, 114f), solid)
            }
            StampShapeStyle.STATION_ARCH -> {
                val arch = Path().apply {
                    moveTo(7f, 152f)
                    arcTo(Rect(7f, 5f, 153f, 151f), 180f, 180f, false)
                    lineTo(153f, 152f)
                    close()
                }
                frame(arch)
                scale(0.91f, stampCenter) { drawPath(arch, faded, style = fine) }
                for (i in -5..5) {
                    val angle = i * PI / 12
                    val dir = Offset(sin(angle).toFloat(), -cos(angle).toFloat())
                    val origin = Offset(80f, 78f)
                    drawLine(faded, origin + dir * 58f, origin + dir * 66f, 2f)
                }
                rule(88f, 22f, 138f)
                drawPath(plate(13f, 128f, 147f, 146f), solid)
            }
            StampShapeStyle.SHIELD -> {
                val shield = Path().apply {
                    moveTo(80f, 5f)
                    quadraticTo(111f, 19f, 148f, 15f)
                    lineTo(148f, 73f)
                    cubicTo(148f, 127f, 138f, 136f, 80f, 155f)
                    cubicTo(22f, 136f, 12f, 127f, 12f, 73f)
                    lineTo(12f, 15f)
                    quadraticTo(49f, 19f, 80f, 5f)
                    close()
                }
                frame(shield)
                scale(0.91f, stampCenter) { drawPath(shield, faded, style = fine) }
                clipPath(shield) { drawPath(plate(12f, 5f, 148f, 42f), solid) }
                wings(59f, 25f, 52f)
                rule(122f, 43f, 117f)
            }
            StampShapeStyle.ROSETTE -> {
                val flower = Path().apply {
                    for (i in 0..192) {
                        val theta = i * PI / 96.0
                        val radius = 73f + 3.4f * cos(16 * theta).toFloat()
                        val x = 80f + radius * cos(theta).toFloat()
                        val y = 80f + radius * sin(theta).toFloat()
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                frame(flower)
                drawCircle(faded, 65f, stampCenter, style = fine)
                for (i in 0 until 16) {
                    val theta = i * PI / 8
                    val dir = Offset(cos(theta).toFloat(), sin(theta).toFloat())
                    drawCircle(ink, 1.65f, stampCenter + dir * 70f)
                }
                for (x in listOf(36f, 124f)) {
                    drawCircle(ink, 3f, Offset(x, 67f))
                    drawCircle(faded, 1.6f, Offset(x, 59f))
                    drawCircle(faded, 1.6f, Offset(x, 75f))
                }
                rule(120f, 43f, 117f)
            }
            StampShapeStyle.RAIL_SIGN -> {
                val sign = Path().apply {
                    moveTo(42f, 12f)
                    lineTo(118f, 12f)
                    lineTo(155f, 80f)
                    lineTo(118f, 148f)
                    lineTo(42f, 148f)
                    lineTo(5f, 80f)
                    close()
                }
                frame(sign)
                wings(55f, 23f, 49f)
                drawPath(plate(4f, 78f, 156f, 105f, 3f), solid)
                for (x in listOf(13f, 147f)) drawCircle(PassportPalette.PaperBase, 2f, Offset(x, 91f))
                rule(125f, 40f, 120f)
            }
            StampShapeStyle.OVAL -> {
                frame(Path().apply { addOval(Rect(4f, 13f, 156f, 147f)) })
                drawOval(faded, Offset(11f, 20f), Size(138f, 120f), style = fine)
                for (y in listOf(55f, 62f, 69f)) {
                    val waves = Path().apply {
                        moveTo(30f, y)
                        relativeQuadraticTo(5f, -4f, 10f, 0f)
                        relativeQuadraticTo(5f, 4f, 10f, 0f)
                    }
                    drawPath(waves, faded, style = fine)
                    scale(-1f, 1f, stampCenter) { drawPath(waves, faded, style = fine) }
                }
                drawPath(plate(43f, 114f, 117f, 130f, 8f), solid)
            }
            StampShapeStyle.TICKET_STUB -> {
                val ticket = Path().apply {
                    moveTo(13f, 20f)
                    lineTo(147f, 20f)
                    quadraticTo(156f, 20f, 156f, 29f)
                    lineTo(156f, 102f)
                    arcTo(Rect(148f, 102f, 164f, 118f), -90f, -180f, false)
                    lineTo(156f, 131f)
                    quadraticTo(156f, 140f, 147f, 140f)
                    lineTo(13f, 140f)
                    quadraticTo(4f, 140f, 4f, 131f)
                    lineTo(4f, 118f)
                    arcTo(Rect(-4f, 102f, 12f, 118f), 90f, -180f, false)
                    lineTo(4f, 29f)
                    quadraticTo(4f, 20f, 13f, 20f)
                    close()
                }
                frame(ticket)
                rule(47f, 4f, 156f)
                drawLine(faded, Offset(68f, 53f), Offset(68f, 104f), fine.width)
                drawLine(ink, Offset(15f, 110f), Offset(145f, 110f), 1.8f, pathEffect = perforation.pathEffect)
                for (x in listOf(25f, 135f)) drawCircle(ink, 3f, Offset(x, 125f))
            }
            StampShapeStyle.STATION_PLATE -> {
                frame(plate(4f, 39f, 156f, 121f))
                drawPath(plate(4f, 39f, 61f, 100f), solid)
                rule(65f, 69f, 147f)
                rule(100f, 5f, 155f)
                drawLine(faded, Offset(61f, 100f), Offset(61f, 121f), fine.width)
                for (x in listOf(72f, 148f)) drawCircle(ink, 1.5f, Offset(x, 111f))
            }
        }

        // 固定的漏墨点在印版坐标中绘制，缩放、旋转时和印面一起移动。
        val random = Random(seed)
        repeat(12) {
            val theta = random.nextDouble() * 2.0 * PI
            val dir = Offset(cos(theta).toFloat(), sin(theta).toFloat())
            val location = stampCenter + dir * (57f + random.nextFloat() * 19f)
            if (style == StampShapeStyle.STATION_PLATE && location.y !in 40f..120f) return@repeat
            drawCircle(PassportPalette.PaperBase.copy(alpha = 0.45f), 0.35f + random.nextFloat() * 0.5f, location)
        }
    }
}
