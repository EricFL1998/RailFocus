package com.hsr.railfocus.ui.passport

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser

private const val EmblemSide = 48f
private val contour = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val detail = Stroke(width = 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun String.toStampPath(): Path? = if (isEmpty()) null else {
    PathParser().parsePathString(this).toPath().apply { fillType = PathFillType.EvenOdd }
}

/** 封面、印章和城市详情共用同一块印版。只在换图案时解析路径，反白章的镂空处透出底色。 */
@Composable
fun CityStampEmblem(
    emblem: StampEmblemType,
    inkColor: Color,
    modifier: Modifier = Modifier,
) {
    val outline = remember(emblem) { emblem.outline.toStampPath() }
    val lines = remember(emblem) { emblem.lines.toStampPath() }
    val solid = remember(emblem) { emblem.solid.toStampPath() }
    Canvas(modifier = modifier) {
        val side = size.minDimension
        val scale = side / EmblemSide
        withTransform({
            translate((size.width - side) / 2, (size.height - side) / 2)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            outline?.let {
                drawPath(it, inkColor.copy(alpha = inkColor.alpha * 0.16f))
                drawPath(it, inkColor, style = contour)
            }
            lines?.let { drawPath(it, inkColor, style = detail) }
            solid?.let { drawPath(it, inkColor) }
        }
    }
}
