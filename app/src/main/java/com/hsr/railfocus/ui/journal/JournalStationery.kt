package com.hsr.railfocus.ui.journal

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.components.RailPrint
import com.hsr.railfocus.ui.components.railEngraving

// 不在书签、贴纸或正文上叠底纹。短窗口里水印随可用纸面缩小。
@Composable
internal fun ColumnScope.JournalWritingArea(scroll: ScrollState, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.weight(1f)) {
        Spacer(
            Modifier.align(Alignment.BottomEnd)
                .padding(bottom = 6.dp)
                .size(206.dp, 76.dp)
                .railEngraving(RailPrint.Watermark),
        )
        Column(Modifier.fillMaxSize().verticalScroll(scroll), content = content)
    }
}

internal fun Modifier.journalMargin() = drawWithCache {
    val marginInk = Brush.verticalGradient(
        0f to Color.Transparent, 0.04f to Color(0x77B96951),
        0.96f to Color(0x77B96951), 1f to Color.Transparent,
    )
    val margin = 17.dp.toPx()
    val count = (size.height / 92.dp.toPx()).toInt().coerceIn(2, 8)
    val pitch = size.height / count
    val x = 4.dp.toPx()
    val end = minOf(9.dp.toPx(), pitch * 0.22f)
    val thread = Path().apply {
        moveTo(x, -end)
        quadraticTo(x * 0.75f, 0f, x, end)
    }
    val recess = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)
    val cotton = Stroke(0.85.dp.toPx(), cap = StrokeCap.Round)
    onDrawBehind {
        drawLine(marginInk, Offset(margin, 0f), Offset(margin, size.height), 0.65.dp.toPx())
        repeat(count) { index ->
            translate(top = (index + 0.5f) * pitch) {
                drawCircle(Color(0x96634625), 1.08.dp.toPx(), Offset(x, -end))
                drawCircle(Color(0x96634625), 1.08.dp.toPx(), Offset(x, end))
                drawPath(thread, Color(0x72553921), style = recess)
                translate(left = -0.32.dp.toPx()) { drawPath(thread, Color(0xE1FFF2D6), style = cotton) }
            }
        }
    }
}

/** 邮戳只用站名和座位信息旁边的空白。长站名、窄屏或大字体都优先让给文字。 */
@Composable
internal fun JourneyLetterhead(content: @Composable ColumnScope.() -> Unit) {
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            Column(content = content)
            val ink = Color(0xB4A34332)
            Box(
                Modifier.size(46.dp).graphicsLayer { rotationZ = -12f }.drawWithCache {
                    val r = size.width * 0.46f
                    val rim = Stroke(1.35.dp.toPx())
                    val inner = Stroke(0.6.dp.toPx())
                    val wave = Path().apply {
                        moveTo(-r * 1.45f, size.height / 2f)
                        relativeCubicTo(r * 0.45f, -r * 0.36f, r * 0.75f, r * 0.36f, r * 1.4f, 0f)
                    }
                    onDrawBehind {
                        drawArc(
                            ink, 9f, 348f, false, Offset(center.x - r, center.y - r),
                            size * 0.92f, style = rim,
                        )
                        drawCircle(ink, r * 0.83f, style = inner)
                        for (i in -1..1) {
                            translate(top = 4.dp.toPx() * i) { drawPath(wave, ink, style = inner) }
                        }
                    }
                },
                contentAlignment = Alignment.Center,
            ) { BulletTrainIcon(size = 23.dp, tint = ink) }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0)
        val route = measurables.first().measure(loose)
        val stamp = measurables.last().measure(loose)
        layout(constraints.maxWidth, route.height) {
            route.placeRelative(0, 0)
            if (route.width + 96.dp.roundToPx() <= constraints.maxWidth && stamp.height <= route.height) {
                stamp.place(constraints.maxWidth - stamp.width - 7.dp.roundToPx(), 0)
            }
        }
    }
}

@Composable
internal fun JournalPerforation() {
    Spacer(Modifier.fillMaxWidth().height(2.dp).drawWithCache {
        val perforation = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
        onDrawBehind {
            drawLine(
                JournalInk.copy(alpha = 0.38f), Offset(0f, center.y), Offset(size.width, center.y),
                strokeWidth = 0.8.dp.toPx(), cap = StrokeCap.Round, pathEffect = perforation,
            )
        }
    })
}
