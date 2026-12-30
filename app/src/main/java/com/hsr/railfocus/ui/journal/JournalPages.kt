package com.hsr.railfocus.ui.journal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.ui.components.RailIconButton
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** 第 0 页始终是本趟。草稿和录音器由编辑器持有，翻过多页也不会随页面回收。 */
@Composable
internal fun JournalPages(
    previousJournals: List<JourneyJournal>,
    canTurn: Boolean,
    currentPage: @Composable ColumnScope.(active: Boolean, showHistory: () -> Unit) -> Unit,
) {
    val pager = rememberPagerState { previousJournals.size + 1 }
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current

    fun turnTo(page: Int) {
        if (!canTurn || page !in 0 until pager.pageCount) return
        focus.clearFocus()
        scope.launch {
            if (reduceMotion || abs(page - pager.currentPage) > 1) pager.scrollToPage(page)
            else pager.animateScrollToPage(page)
        }
    }

    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage > 0) focus.clearFocus()
    }
    BackHandler(enabled = pager.currentPage > 0) { turnTo(0) }
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize().testTag("journal-pages"),
        key = { if (it == 0) "current" else previousJournals[it - 1].id },
        userScrollEnabled = canTurn && previousJournals.isNotEmpty(),
        flingBehavior = PagerDefaults.flingBehavior(state = pager, snapPositionalThreshold = 0.25f),
    ) { page ->
        val active = pager.currentPage == page
        Column(
            Modifier.fillMaxSize()
                .then(if (active) Modifier else Modifier.clearAndSetSemantics {})
                .then(if (reduceMotion) Modifier else Modifier.pageEdge(pager, page))
                .padding(start = 25.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        ) {
            if (page == 0) {
                currentPage(active) { turnTo(1) }
            } else {
                PreviousJournalPage(
                    journal = previousJournals[page - 1],
                    page = page,
                    count = previousJournals.size,
                    active = active,
                    onTurn = ::turnTo,
                )
            }
        }
    }
}

// 纸边与投影只跟随手势重绘，装订线和皮面留在原处。
private fun Modifier.pageEdge(pager: PagerState, page: Int) = drawWithCache {
    val edge = Brush.horizontalGradient(
        colors = listOf(Color.Transparent, Color(0x26A07747), Color(0xBFFFFFFA), Color(0x99634021)),
        startX = size.width - 12.dp.toPx(),
    )
    val shadow = Brush.horizontalGradient(
        colors = listOf(Color(0x70533417), Color.Transparent),
        endX = 28.dp.toPx(),
    )
    onDrawWithContent {
        drawContent()
        val offset = pager.getOffsetDistanceInPages(page)
        val alpha = (minOf(abs(offset), 1f - abs(offset)) * 8f).coerceIn(0f, 1f)
        if (alpha > 0f) drawRect(if (offset < 0f) edge else shadow, alpha = alpha)
    }
}

@Composable
private fun ColumnScope.PreviousJournalPage(
    journal: JourneyJournal,
    page: Int,
    count: Int,
    active: Boolean,
    onTurn: (Int) -> Unit,
) {
    val scroll = rememberScrollState()
    val date = remember(journal.createdAt) {
        SimpleDateFormat("yyyy.MM.dd  HH:mm", Locale.getDefault()).format(Date(journal.createdAt))
    }
    val photos = remember(journal.imagePaths) { journal.photoUris() }
    val voice = journal.audioPath?.takeIf { it.isNotBlank() }
    Column(Modifier.weight(1f).verticalScroll(scroll)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                journal.stationName, modifier = Modifier.weight(1f), color = JournalInk,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.journal_history_position, page, count),
                color = Pencil, style = MaterialTheme.typography.labelMedium,
            )
        }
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
    HorizontalDivider(color = JournalInk.copy(alpha = 0.25f))
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RailTextButton(
            onClick = { onTurn(0) },
            colors = ButtonDefaults.textButtonColors(contentColor = JournalInk),
            contentPadding = PaddingValues(horizontal = 6.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.journal_return_current))
        }
        if (count > 1) {
            Spacer(Modifier.weight(1f))
            val colors = IconButtonDefaults.iconButtonColors(
                contentColor = JournalInk, disabledContentColor = Pencil.copy(alpha = 0.35f),
            )
            RailIconButton(onClick = { onTurn(page - 1) }, enabled = page > 1, colors = colors) {
                Icon(Icons.Default.ChevronLeft, stringResource(R.string.journal_newer_page))
            }
            RailIconButton(onClick = { onTurn(page + 1) }, enabled = page < count, colors = colors) {
                Icon(Icons.Default.ChevronRight, stringResource(R.string.journal_older_page))
            }
        }
    }
}
