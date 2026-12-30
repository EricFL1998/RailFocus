package com.hsr.railfocus.ui.journal

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.ui.components.RailPrint
import com.hsr.railfocus.ui.components.bookPaper
import com.hsr.railfocus.ui.components.drawPageShadow
import com.hsr.railfocus.ui.components.drawPaperSheen
import com.hsr.railfocus.ui.components.railEngraving
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val MaxPreviewEntries = 3
private val LeafEasing = CubicBezierEasing(0.31f, 0f, 0.36f, 1f)

internal class JournalPreview(val entries: List<JourneyJournal>, val finish: () -> Unit)

@Composable
internal fun rememberJournalPreview(
    cover: State<Float>,
    previousJournals: List<JourneyJournal>,
): JournalPreview? {
    var started by rememberSaveable { mutableStateOf(false) }
    var preview by remember { mutableStateOf<JournalPreview?>(null) }
    val latest by rememberUpdatedState(previousJournals)
    // 封面仍遮住纸面时只取一次快照。迟到的旧页可以左滑查看，不能打断书写。
    LaunchedEffect(cover) {
        if (started) return@LaunchedEffect
        started = true
        snapshotFlow { latest.isNotEmpty() || cover.value >= 0.38f }.first { it }
        if (cover.value < 0.38f && latest.isNotEmpty()) {
            preview = JournalPreview(latest.take(MaxPreviewEntries).asReversed()) { preview = null }
        }
    }
    return preview
}

/**
 * 封面带起扉页，旧纸由早到晚依次落下。本趟编辑器始终留在第 0 页，
 * 预览不改变草稿、附件或手势翻页的顺序。
 */
@Composable
internal fun JournalOpening(
    cover: State<Float>,
    preview: JournalPreview,
    grain: ImageBitmap,
    shape: RoundedCornerShape,
    spread: Boolean,
    modifier: Modifier,
) {
    val entries = preview.entries
    val elapsed = remember { Animatable(0f) }
    val lastStart = 340 + (entries.size - 1) * 176
    val duration = lastStart + 440
    LaunchedEffect(cover, duration) {
        snapshotFlow { cover.value }.first { it >= 0.57f }
        elapsed.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing))
        preview.finish()
    }
    Box(modifier.testTag("journal-opening").clearAndSetSemantics {}) {
        // 扉页和旧纸的起落交错，最近一次的笔迹多停留一会儿再翻到空白页。
        for (index in 0..entries.size) {
            val last = index == entries.size
            val start = when {
                index == 0 -> 0
                last -> lastStart
                else -> 206 + (index - 1) * 176
            }
            val turn = remember(index, start, last) {
                derivedStateOf {
                    val t = (elapsed.value - start) / if (last) 440f else 348f
                    LeafEasing.transform(t.coerceIn(0f, 1f))
                }
            }
            val back by remember(turn) { derivedStateOf { turn.value >= 0.5f } }
            val order = if (back) index.toFloat() else -index.toFloat()
            Box(Modifier.matchParentSize().zIndex(order).turningSheet(turn).clip(shape)) {
                if (index == 0 || back) {
                    Box(Modifier.fillMaxSize().bookPaper(grain, Paper, page = 1)) {
                        if (!back || (last && spread)) {
                            Spacer(
                                Modifier.align(Alignment.Center).fillMaxWidth(0.78f).aspectRatio(2.76f)
                                    .graphicsLayer { scaleX = if (back) -1f else 1f }
                                    .railEngraving(RailPrint.Frontispiece),
                            )
                        }
                    }
                } else {
                    val page = entries.size - index + 1
                    Column(Modifier.fillMaxSize().bookPaper(grain, Paper, page).journalContent()) {
                        PreviousJournalPage(entries[index - 1], active = false)
                    }
                }
            }
        }
        // 轻触即可略过。纸面上的相片和录音在飞翻时不接收点击。
        Spacer(Modifier.matchParentSize().zIndex(entries.size + 1f).pointerInput(Unit) {
            detectTapGestures(onPress = { preview.finish() })
        })
    }
}

private fun Modifier.turningSheet(turn: State<Float>) = drawBehind {
    val angle = turn.value * PI
    val lift = sin(angle).toFloat()
    val edge = cos(angle).toFloat()
    if (edge > 0f) drawPageShadow(size.width * edge, size.width * 0.16f, lift * (edge * 5f).coerceAtMost(1f))
}.graphicsLayer {
    val t = turn.value
    transformOrigin = TransformOrigin(0f, 0.5f)
    cameraDistance = size.width * 6f
    rotationY = -180f * t
    // 正面沿缝线起纸，背面贴回正中书脊；最后一张在落定的同一帧交给左页。
    translationX = -size.width * 0.0125f * t
}.drawWithContent {
    drawContent()
    val angle = turn.value * PI
    drawPaperSheen(abs(cos(angle)).toFloat(), sin(angle).toFloat())
}
