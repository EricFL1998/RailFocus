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
        Column(Modifier.fillMaxSize().verticalScroll(scroll), content = content)
    }
}

internal fun Modifier.journalMargin() = drawWithCache {
    val margin = 17.dp.toPx()
    onDrawBehind {
        drawLine(Color(0x32708F80), Offset(margin, 0f), Offset(margin, size.height), 0.65.dp.toPx())
    }
}

/** 邮戳只用站名和座位信息旁边的空白。长站名、窄屏或大字体都优先让给文字。 */
@Composable
internal fun JourneyLetterhead(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), content = content)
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
