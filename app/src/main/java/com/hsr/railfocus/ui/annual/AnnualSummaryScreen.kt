package com.hsr.railfocus.ui.annual

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hsr.railfocus.domain.model.AnnualSummary
import com.hsr.railfocus.ui.components.RailIconButton
import com.hsr.railfocus.ui.components.RailTextButton
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.pressScale
import com.hsr.railfocus.ui.theme.railNumberMotion
import kotlinx.coroutines.launch

@Composable
fun AnnualSummaryScreen(
    onBack: () -> Unit,
    viewModel: AnnualSummaryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val saved = rememberSaveableStateHolder()
    when (val current = state) {
        is AnnualSummaryUiState.Ready -> saved.SaveableStateProvider(current.summary.year) {
            AnnualStory(current.summary, onBack)
        }
        else -> Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                when (current) {
                    AnnualSummaryUiState.Closed -> {
                        Icon(Icons.Default.ConfirmationNumber, null, Modifier.size(40.dp))
                        Text("年度总结每年 12 月 21 日至 31 日开放")
                    }
                    AnnualSummaryUiState.Failed -> {
                        Text("暂时没能读到旅程记录")
                        val retrySource = remember { MutableInteractionSource() }
                        Button(
                            onClick = viewModel::retry,
                            interactionSource = retrySource,
                            modifier = Modifier.pressScale(retrySource),
                        ) { Text("重新加载") }
                    }
                    else -> CircularProgressIndicator()
                }
                RailTextButton(onClick = onBack) { Text("返回首页") }
            }
        }
    }
}

private enum class Chapter(val title: String) {
    Cover("年度总结"), Months("十二个月"), Places("沿途足迹"),
    Rhythm("专注节奏"), Details("车票背面"), Ticket("年度纪念票"),
}

@Composable
internal fun AnnualStory(summary: AnnualSummary, onBack: () -> Unit) {
    val chapters = if (summary.hasJourneys) Chapter.entries else listOf(Chapter.Cover, Chapter.Ticket)
    val pager = rememberPagerState { chapters.size }
    val index = pager.currentPage.coerceIn(chapters.indices)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val messages = remember { SnackbarHostState() }
    fun goTo(target: Int) {
        if (target !in chapters.indices || index == target) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            if (reduceMotion) pager.scrollToPage(target)
            else pager.animateScrollToPage(target, animationSpec = Motion.settle)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(messages) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StoryHeader(chapters, index, onBack, ::goTo)
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                key = { chapters[it].name },
            ) { page ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        when (chapters[page]) {
                            Chapter.Cover -> AnnualCover(summary)
                            Chapter.Months -> MonthlyChapter(summary)
                            Chapter.Places -> FootprintChapter(summary)
                            Chapter.Rhythm -> RhythmChapter(summary)
                            Chapter.Details -> DetailsChapter(summary)
                            Chapter.Ticket -> AnnualPoster(summary, messages)
                        }
                    }
                }
            }
            StoryNavigation(chapters, index, position = { pager.currentPage + pager.currentPageOffsetFraction }, goTo = ::goTo)
        }
    }
}

@Composable
private fun StoryHeader(chapters: List<Chapter>, index: Int, onBack: () -> Unit, goTo: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier.widthIn(max = 540.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RailIconButton(onClick = onBack) { Icon(Icons.Default.Close, "关闭年度总结") }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            RailTextButton(onClick = { expanded = true }) {
                Text(
                    chapters[index].title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                )
                Icon(Icons.Default.KeyboardArrowDown, "选择章节", Modifier.size(18.dp))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                chapters.forEachIndexed { target, chapter ->
                    DropdownMenuItem(
                        text = { Text(chapter.title) },
                        leadingIcon = { Text("0${target + 1}", color = MaterialTheme.colorScheme.primary) },
                        trailingIcon = { if (index == target) Icon(Icons.Default.Check, "当前章节") },
                        onClick = {
                            expanded = false
                            goTo(target)
                        },
                    )
                }
            }
        }
        if (index != chapters.lastIndex) {
            RailIconButton(onClick = { goTo(chapters.lastIndex) }) {
                Icon(Icons.Default.IosShare, "预览纪念票")
            }
        } else Spacer(Modifier.size(48.dp))
    }
}

@Composable
private fun StoryNavigation(chapters: List<Chapter>, index: Int, position: () -> Float, goTo: (Int) -> Unit) {
    val last = index == chapters.lastIndex
    val next = if (last) 0 else index + 1
    val colors = MaterialTheme.colorScheme
    val reduced = LocalReduceMotion.current
    Row(
        Modifier.widthIn(max = 540.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (index > 0) {
            val prevSource = remember { MutableInteractionSource() }
            FilledTonalIconButton(
                onClick = { goTo(index - 1) },
                interactionSource = prevSource,
                modifier = Modifier.size(48.dp).pressScale(prevSource),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "上一站")
            }
        }
        Row(
            Modifier.weight(1f).semantics { contentDescription = "第 ${index + 1} 页，共 ${chapters.size} 页" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "${index + 1} / ${chapters.size}",
                modifier = Modifier.railNumberMotion(index),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onSurfaceVariant,
            )
            Canvas(Modifier.weight(1f).height(18.dp)) {
                if (size.width < 10.dp.toPx() * chapters.size) return@Canvas
                // 车站进度与页本身共用位置；拖动、取消、程序跳页不再滞后一拍。
                val traveled = if (reduced) index.toFloat() else position().coerceIn(0f, chapters.lastIndex.toFloat())
                val step = (size.width - 12.dp.toPx()) / chapters.lastIndex
                fun stop(page: Float): Offset {
                    val x = 6.dp.toPx() + page * step
                    return Offset(if (layoutDirection == LayoutDirection.Ltr) x else size.width - x, center.y)
                }
                drawLine(colors.outlineVariant, stop(0f), stop(chapters.lastIndex.toFloat()), 2.dp.toPx())
                drawLine(colors.primary, stop(0f), stop(traveled), 2.dp.toPx(), StrokeCap.Round)
                chapters.indices.forEach {
                    drawCircle(if (it <= traveled) colors.primary else colors.outlineVariant, 3.dp.toPx(), stop(it.toFloat()))
                }
                drawCircle(colors.primary, 6.dp.toPx(), stop(traveled))
                drawCircle(colors.onPrimary, 2.dp.toPx(), stop(traveled))
            }
        }
        val nextSource = remember { MutableInteractionSource() }
        Button(
            onClick = { goTo(next) },
            interactionSource = nextSource,
            modifier = Modifier.heightIn(min = 50.dp).pressScale(nextSource).semantics {
                contentDescription = if (last) "回到开头" else "下一站"
            },
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        ) {
            if (LocalDensity.current.fontScale < 1.4f) {
                Text(if (last) "回到开头" else chapters[next].title, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
            }
            Icon(
                if (last) Icons.Default.Replay else Icons.AutoMirrored.Filled.ArrowForward,
                null, Modifier.size(18.dp),
            )
        }
    }
}
