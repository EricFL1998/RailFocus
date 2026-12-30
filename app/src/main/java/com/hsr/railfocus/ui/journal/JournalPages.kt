package com.hsr.railfocus.ui.journal

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.ui.components.PageProjection
import com.hsr.railfocus.ui.components.bookPaper
import com.hsr.railfocus.ui.components.drawPageShadow
import com.hsr.railfocus.ui.components.drawPaperSheen
import com.hsr.railfocus.ui.components.rememberBookPaper
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.sqrt

private val PageTurn = tween<Float>(350, easing = CubicBezierEasing(0.3f, 0f, 0.24f, 1f))
internal val JournalAccent = JournalInk.copy(alpha = 0.10f)

/** 第 0 页始终是本趟。草稿和录音器由编辑器持有，翻过多页也不会随页面回收。 */
@Composable
internal fun JournalPages(
    previousJournals: List<JourneyJournal>,
    canTurn: Boolean,
    toolbarVisible: Boolean,
    toolbar: @Composable (active: Boolean) -> Unit,
    currentPage: @Composable ColumnScope.(active: Boolean) -> Unit,
) {
    val grain = rememberBookPaper()
    val pager = rememberPagerState { previousJournals.size + 1 }
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current

    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage > 0) focus.clearFocus()
    }
    BackHandler(enabled = pager.currentPage > 0 && canTurn) {
        scope.launch {
            if (reduceMotion || pager.currentPage > 1) pager.scrollToPage(0)
            else pager.animateScrollToPage(0, animationSpec = PageTurn)
        }
    }
    var toolbarHeightPx by remember { mutableIntStateOf(0) }
    val toolbarInset = with(LocalDensity.current) { toolbarHeightPx.toDp() }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize().testTag("journal-pages"),
            key = { if (it == 0) "current" else previousJournals[it - 1].id },
            userScrollEnabled = canTurn && previousJournals.isNotEmpty(),
            flingBehavior = PagerDefaults.flingBehavior(
                state = pager,
                snapPositionalThreshold = 0.25f,
                snapAnimationSpec = if (reduceMotion) snap() else Motion.expressiveEffect,
            ),
        ) { page ->
            val active = pager.currentPage == page
            Column(
                Modifier.fillMaxSize()
                    .then(if (active) Modifier else Modifier.clearAndSetSemantics {})
                    .then(if (reduceMotion) Modifier else Modifier.journalLeaf(pager, page))
                    .bookPaper(grain, Paper, page)
                    .journalContent()
                    // 浮动工具不遮挡正文及附件。
                    .padding(bottom = if (toolbarVisible) toolbarInset + 8.dp else 0.dp),
            ) {
                if (page == 0) currentPage(active)
                else PreviousJournalPage(previousJournals[page - 1], active)
            }
        }
        if (toolbarVisible) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp)
                    .padding(bottom = 8.dp)
                    .onSizeChanged { toolbarHeightPx = it.height }
                    .testTag("journal-floating-tools"),
                contentAlignment = Alignment.Center,
            ) { toolbar(pager.currentPage == 0) }
        }
    }
}

// Pager 仍负责滚动、焦点和回收。抵消它的整页平移后，底页只露出未被上页覆盖的部分。
// 投影和裁剪共用同一个像素边界，反向拖动或越过半页时不换纸。
internal fun Modifier.journalLeaf(pager: PagerState, page: Int) = drawWithCache {
    val w = size.width
    val projection = PageProjection(size)
    val rtl = layoutDirection == LayoutDirection.Rtl
    val rim = Brush.horizontalGradient(
        0f to Color.Transparent, 0.62f to Color(0x16A67A44),
        0.92f to Color(0xBFFFFDF4), 1f to Color(0x99634021),
        startX = w - 16.dp.toPx(),
    )
    val light = Brush.horizontalGradient(
        0f to Color(0x25A57C4F), 0.45f to Color(0x12FFEDBC), 0.88f to Color(0x49FFFEFA), 1f to Color.Transparent,
    )
    onDrawWithContent {
        val dx = round(pager.getOffsetDistanceInPages(page) * w)
        if (dx == 0f || rtl) {
            drawContent()
            return@onDrawWithContent
        }
        if (abs(dx) >= w) return@onDrawWithContent
        val edge = if (dx > 0f) dx else w + dx
        val width = edge / w
        val lift = sqrt(1f - width * width)
        if (dx > 0f) {
            clipRect(right = w - dx) {
                translate(left = -dx) { this@onDrawWithContent.drawContent() }
                val contact = (edge / 28.dp.toPx()).coerceAtMost(1f)
                drawPageShadow(0f, w * (0.03f + 0.15f * lift), lift * contact)
            }
        } else if (projection.update(edge, minOf(size.height * 0.025f, 8.dp.toPx()) * lift)) {
            val canvas = drawContext.canvas
            canvas.save()
            canvas.translate(-dx, 0f)
            canvas.nativeCanvas.concat(projection.matrix)
            drawContent()
            // 接近侧视时让纸面高光盖住压缩的笔迹。
            if (width < 0.36f) drawRect(Paper, alpha = 1f - width / 0.36f)
            drawRect(light, alpha = lift)
            drawPaperSheen(width, lift)
            drawRect(rim, alpha = lift)
            canvas.restore()
        }
    }
}.graphicsLayer()

internal fun Modifier.journalContent() = journalMargin()
    .padding(start = 25.dp, end = 12.dp, top = 10.dp, bottom = 8.dp)

@Composable
internal fun ColumnScope.PreviousJournalPage(journal: JourneyJournal, active: Boolean) {
    val scroll = rememberScrollState()
    val date = remember(journal.createdAt) {
        SimpleDateFormat("yyyy.MM.dd  HH:mm", Locale.getDefault()).format(Date(journal.createdAt))
    }
    val photos = remember(journal.imagePaths) { journal.photoUris() }
    val voice = journal.audioPath?.takeIf { it.isNotBlank() }
    JournalWritingArea(scroll) {
        Text(
            journal.stationName, color = JournalInk, modifier = Modifier.padding(vertical = 10.dp),
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
        )
        Text(date, color = Pencil, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 14.dp))
        HorizontalDivider(color = JournalInk.copy(alpha = 0.42f))
        Column(Modifier.padding(top = 6.dp).wholeLines()) {
            RuledNote(
                text = journal.content, enabled = false, viewportHeight = scroll.viewportSize,
                hasAttachments = photos.isNotEmpty() || voice != null,
            )
            if (photos.isNotEmpty()) PinnedPhotos(photos)
        }
        if (voice != null) {
            VoicePlayPill(
                audioPath = voice, durationSec = journal.audioDurationSec, compact = true, enabled = active,
                modifier = Modifier.height(LocalDensity.current.journalLineHeight),
            )
        }
    }
}
