package com.hsr.railfocus.ui.annual

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hsr.railfocus.domain.model.AnnualSummary
import com.hsr.railfocus.ui.theme.pressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * 年度旅程总结页面 — Material 3 Expressive 故事式年度报告
 * 支持左右翻页回顾全年里程、足迹、专注习惯、旅行手账，以及生成纪念海报一键分享/保存相册。
 */
@Composable
fun AnnualSummaryScreen(
    onBack: () -> Unit,
    viewModel: AnnualSummaryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        when (val state = uiState) {
            is AnnualSummaryUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            is AnnualSummaryUiState.Ready -> {
                AnnualSummaryPagerContent(
                    summary = state.summary,
                    snackbarHostState = snackbarHostState,
                    onBack = onBack,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnnualSummaryPagerContent(
    summary: AnnualSummary,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalPages = if (summary.hasJourneys) 6 else 2
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { totalPages })
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val posterLayer = rememberGraphicsLayer()
    var isSharing by remember { mutableStateOf(false) }

    val pageAuraColor by animateColorAsState(
        targetValue = when (pagerState.currentPage % 4) {
            0 -> MaterialTheme.colorScheme.primaryContainer
            1 -> MaterialTheme.colorScheme.secondaryContainer
            2 -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = tween(550),
        label = "annual_page_aura",
    )

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.background),
    ) {
        // 顶部沉浸氛围色晕
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to pageAuraColor.copy(alpha = 0.50f),
                    0.55f to pageAuraColor.copy(alpha = 0.14f),
                    1.0f to Color.Transparent,
                    center = Offset(size.width * 0.5f, size.height * 0.12f),
                    radius = size.width * 0.95f,
                ),
                radius = size.width * 0.95f,
                center = Offset(size.width * 0.5f, size.height * 0.12f),
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // 1. 顶部故事进度条
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(totalPages) { idx ->
                    val fillFraction by animateFloatAsState(
                        targetValue = when {
                            idx <= pagerState.currentPage -> 1f
                            else -> 0f
                        },
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                        label = "story_bar_$idx",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            .clickable {
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fillFraction)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }

            // 2. 顶部操作行：返回 + 年份限时标签 + 快捷分享
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val closeSource = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = onBack,
                    interactionSource = closeSource,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(40.dp)
                        .pressScale(closeSource),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "关闭",
                        modifier = Modifier.size(19.dp),
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (summary.daysRemaining > 0) {
                                "${summary.year} 年度限定 · 余 ${summary.daysRemaining} 天"
                            } else {
                                "${summary.year} 年度旅程"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }

                val shareTopSource = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (pagerState.currentPage == totalPages - 1) {
                            scope.launch {
                                isSharing = true
                                val ok = shareAnnualPoster(context, posterLayer, summary)
                                isSharing = false
                                if (!ok) {
                                    shareAnnualText(context, summary)
                                }
                            }
                        } else {
                            scope.launch {
                                pagerState.animateScrollToPage(totalPages - 1)
                            }
                        }
                    },
                    interactionSource = shareTopSource,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(40.dp)
                        .pressScale(shareTopSource),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "分享年度总结",
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            // 3. 故事翻页主体
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
            ) { page ->
                if (!summary.hasJourneys) {
                    when (page) {
                        0 -> AnnualCoverSlide(summary = summary)
                        else -> AnnualPosterFinaleSlide(
                            summary = summary,
                            posterLayer = posterLayer,
                            isSharing = isSharing,
                            onSharePoster = {
                                scope.launch {
                                    isSharing = true
                                    val ok = shareAnnualPoster(context, posterLayer, summary)
                                    isSharing = false
                                    if (!ok) {
                                        snackbarHostState.showSnackbar("海报生成失败，已切换文字分享")
                                        shareAnnualText(context, summary)
                                    }
                                }
                            },
                            onSavePoster = {
                                scope.launch {
                                    isSharing = true
                                    val saved = saveAnnualPosterToGallery(context, posterLayer, summary.year)
                                    isSharing = false
                                    snackbarHostState.showSnackbar(
                                        if (saved) "年度纪念海报已保存到相册" else "保存失败，请改用分享功能"
                                    )
                                }
                            },
                            onShareText = { shareAnnualText(context, summary) },
                        )
                    }
                } else {
                    when (page) {
                        0 -> AnnualCoverSlide(summary = summary)
                        1 -> AnnualDistanceAndMonthlySlide(summary = summary)
                        2 -> AnnualFootprintSlide(summary = summary)
                        3 -> AnnualRhythmAndJournalSlide(summary = summary)
                        4 -> AnnualFunFactsSlide(summary = summary)
                        else -> AnnualPosterFinaleSlide(
                            summary = summary,
                            posterLayer = posterLayer,
                            isSharing = isSharing,
                            onSharePoster = {
                                scope.launch {
                                    isSharing = true
                                    val ok = shareAnnualPoster(context, posterLayer, summary)
                                    isSharing = false
                                    if (!ok) {
                                        snackbarHostState.showSnackbar("海报生成失败，已切换文字分享")
                                        shareAnnualText(context, summary)
                                    }
                                }
                            },
                            onSavePoster = {
                                scope.launch {
                                    isSharing = true
                                    val saved = saveAnnualPosterToGallery(context, posterLayer, summary.year)
                                    isSharing = false
                                    snackbarHostState.showSnackbar(
                                        if (saved) "年度纪念海报已保存到相册" else "保存失败，请改用分享功能"
                                    )
                                }
                            },
                            onShareText = { shareAnnualText(context, summary) },
                        )
                    }
                }
            }

            // 4. 底部导航栏（非末页显示上下页切换；末页已在卡片下方提供完整分享动作栏）
            if (pagerState.currentPage < totalPages - 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pagerState.currentPage > 0) {
                        val prevSource = remember { MutableInteractionSource() }
                        FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                            },
                            interactionSource = prevSource,
                            shape = CircleShape,
                            modifier = Modifier
                                .height(48.dp)
                                .pressScale(prevSource),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("上一页", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(
                            text = "左滑翻阅车票",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val nextSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        },
                        interactionSource = nextSource,
                        shape = CircleShape,
                        modifier = Modifier
                            .height(50.dp)
                            .pressScale(nextSource),
                        contentPadding = PaddingValues(horizontal = 24.dp),
                    ) {
                        Text(
                            text = if (pagerState.currentPage == totalPages - 2) "生成年度海报" else "下一页",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/* ========================================================================= */
/*                           Slide 1: 年度启程封面                             */
/* ========================================================================= */

@Composable
private fun AnnualCoverSlide(summary: AnnualSummary) {
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val tertiaryContainer = MaterialTheme.colorScheme.tertiaryContainer

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // 纪念年份大徽章
        Box(
            modifier = Modifier.size(168.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val cx = size.width / 2f
                val cy = size.height / 2f
                drawCircle(color = primaryContainer.copy(alpha = 0.45f), radius = r)
                drawCircle(
                    color = primary.copy(alpha = 0.22f),
                    radius = r * 0.86f,
                    style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))),
                )
                drawCircle(color = tertiaryContainer.copy(alpha = 0.42f), radius = r * 0.66f)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.Train,
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(34.dp),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = summary.year.toString(),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFeatureSettings = "tnum",
                        letterSpacing = (-1.5).sp,
                    ),
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = "${summary.year} 高铁专注年度报告",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.5).sp,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = if (summary.hasJourneys) {
                "这一年，你一共踏上了 ${summary.totalJourneys} 段专注旅程，在 ${summary.activeDaysCount} 个日子里与自己并肩前行。"
            } else {
                "铁轨已经铺向远方，虽然 ${summary.year} 还未留下已完成车票，但随时可以发车开启新旅程。"
            },
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        )

        Spacer(modifier = Modifier.height(26.dp))

        // 旅人称号预告胶囊
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier.size(46.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "你的年度旅人称号",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = summary.travelerTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/* ========================================================================= */
/*                           Slide 2: 里程与月度趋势                           */
/* ========================================================================= */

@Composable
private fun AnnualDistanceAndMonthlySlide(summary: AnnualSummary) {
    val beijingShanghaiTrips = summary.totalDistanceKm / 1318.0
    val distanceComparison = when {
        beijingShanghaiTrips >= 1.0 -> "≈ 跑完京沪高铁 ${String.format("%.1f", beijingShanghaiTrips)} 趟"
        summary.totalDistanceKm >= 100.0 -> "≈ 跨越 ${summary.totalDistanceKm.roundToInt()} 公里山河风景"
        else -> "每一公里，都是专注留下的坐标"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AnnualSlideHeader(
            overline = "里程与时光",
            title = "这一年，你跑过了",
        )

        // 大数字核心里程卡片
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = formatKm(summary.totalDistanceKm),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontFeatureSettings = "tnum",
                            letterSpacing = (-2).sp,
                        ),
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "km",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = distanceComparison,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MiniMetricBlock(
                        label = "累计专注",
                        value = formatMinutes(summary.totalDurationMin),
                        modifier = Modifier.weight(1f),
                    )
                    MiniMetricBlock(
                        label = "准点抵达",
                        value = "${summary.totalJourneys} 趟",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 12 个月专注柱状天际线
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "全年专注月度曲线",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    summary.peakMonth?.let { pm ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "巅峰 ${pm}月 · ${formatMinutes(summary.peakMonthMinutes)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                MonthlySkylineChart(
                    monthlyMinutes = summary.monthlyMinutes,
                    peakMonth = summary.peakMonth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp),
                )
            }
        }
    }
}

@Composable
private fun MonthlySkylineChart(
    monthlyMinutes: List<Int>,
    peakMonth: Int?,
    modifier: Modifier = Modifier,
) {
    val maxVal = (monthlyMinutes.maxOrNull() ?: 1).coerceAtLeast(1)
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.primaryContainer
    val mutedTrack = MaterialTheme.colorScheme.surfaceContainerHigh

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val count = 12
            val gap = 6.dp.toPx()
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4f)
            val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

            for (i in 0 until count) {
                val mins = monthlyMinutes.getOrElse(i) { 0 }
                val x = i * (barWidth + gap)
                // 背景微槽
                drawRoundRect(
                    color = mutedTrack,
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = corner,
                )
                if (mins > 0) {
                    val ratio = (mins.toFloat() / maxVal.toFloat()).coerceIn(0.10f, 1f)
                    val h = size.height * ratio
                    val isPeak = (i + 1) == peakMonth
                    drawRoundRect(
                        color = if (isPeak) primary else secondary,
                        topLeft = Offset(x, size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = corner,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            for (m in 1..12) {
                val isPeak = m == peakMonth
                Text(
                    text = "$m",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                        fontSize = 10.sp,
                    ),
                    fontWeight = if (isPeak) FontWeight.Black else FontWeight.Medium,
                    color = if (isPeak) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/* ========================================================================= */
/*                           Slide 3: 足迹与偏爱车站                           */
/* ========================================================================= */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnnualFootprintSlide(summary: AnnualSummary) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AnnualSlideHeader(
            overline = "铁道足迹",
            title = "你点亮了 ${summary.visitedCitiesCount} 座城市",
        )

        // 最偏爱的目的地
        summary.topDestinationStation?.let { station ->
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(54.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "年度最偏爱站点",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                        )
                        Text(
                            text = station,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = "今年共奔赴这里 ${summary.topDestinationCount} 次",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
                        )
                    }
                }
            }
        }

        // 年度最远单程车票卡片
        summary.longestJourney?.let { longest ->
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "年度最远单程",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = longest.dateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = longest.startStationName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                        Text(
                            text = longest.endStationName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = "${formatKm(longest.distanceKm)} km",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = formatMinutes(longest.durationMin),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }

        // 点亮省份云
        if (summary.visitedProvinces.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "已点亮 ${summary.visitedProvincesCount} 个省级行政区",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        summary.visitedProvinces.take(16).forEach { prov ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = prov,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ========================================================================= */
/*                           Slide 4: 专注节奏与手账                           */
/* ========================================================================= */

@Composable
private fun AnnualRhythmAndJournalSlide(summary: AnnualSummary) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AnnualSlideHeader(
            overline = "专注节奏",
            title = summary.favoriteTimePeriodTitle,
        )

        Text(
            text = summary.favoriteTimePeriodDesc,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // 双卡并排：最长连胜 + 旅行手账
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalFireDepartment,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = "${summary.longestStreakDays} 天",
                        style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Text(
                        text = "最长连续专注",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Book,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = "${summary.journalCount} 篇",
                        style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = if (summary.voiceJournalCount > 0) {
                            "含 ${summary.voiceJournalCount} 段原声留念"
                        } else {
                            "旅行手账封存"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    )
                }
            }
        }

        // 年度最常开启的专注场景
        if (summary.focusTypeBreakdown.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "年度高频专注场景",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    val topCount = summary.focusTypeBreakdown.first().second.coerceAtLeast(1)
                    summary.focusTypeBreakdown.forEachIndexed { idx, (scene, count) ->
                        val ratio = (count.toFloat() / topCount.toFloat()).coerceIn(0.12f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = scene,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (idx == 0) FontWeight.ExtraBold else FontWeight.SemiBold,
                                )
                                Text(
                                    text = "$count 趟",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = if (idx == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(ratio)
                                        .clip(CircleShape)
                                        .background(
                                            if (idx == 0) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ========================================================================= */
/*                       Slide 5: 年度趣味铁道彩蛋数据                          */
/* ========================================================================= */

@Composable
private fun AnnualFunFactsSlide(summary: AnnualSummary) {
    val facts = summary.funFacts

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AnnualSlideHeader(
            overline = "趣味彩蛋",
            title = "一些藏在车票里的好玩细节",
        )

        // 1. 选座人格卡片（高铁 A/F 靠窗 vs C/D 过道）
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier.size(52.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.EventSeat,
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = facts.seatPersonality,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        facts.favoriteSeat?.let { seat ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = "最爱 $seat",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = facts.seatPersonalityDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.84f),
                    )
                }
            }
        }

        // 2. 年度最拼的一天 + 准点率/途经站次双卡
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "最拼的一天",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f),
                    )
                    Text(
                        text = facts.busiestDayLabel ?: "—",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Text(
                        text = "${facts.busiestDayTrips} 趟 · ${formatMinutes(facts.busiestDayMinutes)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "列车准点率",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                    )
                    Text(
                        text = "${facts.onTimeRatePercent}%",
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = "共掠过 ${facts.totalStationsPassed} 站次 · ${facts.weekRhythmLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 3. 年度最早班车 & 最晚夜班车
        if (facts.earliestDepartureLabel != null && facts.latestDepartureLabel != null) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FunTimeRow(
                        icon = Icons.Default.WbTwilight,
                        title = "最早发车 · ${facts.earliestDepartureLabel}",
                        subtitle = facts.earliestRouteLabel.orEmpty(),
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                        thickness = 0.75.dp,
                    )
                    FunTimeRow(
                        icon = Icons.Default.NightsStay,
                        title = "最晚发车 · ${facts.latestDepartureLabel}",
                        subtitle = facts.latestRouteLabel.orEmpty(),
                    )
                }
            }
        }

        // 4. 脑洞趣味换算（咖啡 / 电影 / 减碳种树 / 奔月进度）
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "把你的努力换算成奇妙尺度",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                )
                FunScaleItem(
                    emoji = "☕",
                    text = if (facts.equivalentMovies > 0) {
                        "专注时长约等于慢品 ${facts.equivalentCoffees} 杯手冲咖啡，或看完 ${facts.equivalentMovies} 部电影"
                    } else {
                        "专注时长约等于慢品 ${facts.equivalentCoffees} 杯手冲咖啡的静心时光"
                    },
                )
                FunScaleItem(
                    emoji = "🌲",
                    text = "绿色高铁出行相当于减少约 ${facts.co2SavedKg} kg 碳排放，约等于种下 ${facts.equivalentTrees} 棵树",
                )
                FunScaleItem(
                    emoji = "🌙",
                    text = "如果把铁轨铺向月球，你今年已经完成了 ${String.format("%.3f", facts.moonProgressPercent)}% 的奔月航程",
                )
            }
        }
    }
}

@Composable
private fun FunTimeRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            modifier = Modifier.size(38.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FunScaleItem(emoji: String, text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text = emoji, fontSize = 16.sp)
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/* ========================================================================= */
/*                     Slide 6: 可分享的年度纪念车票海报                       */
/* ========================================================================= */

@Composable
private fun AnnualPosterFinaleSlide(
    summary: AnnualSummary,
    posterLayer: GraphicsLayer,
    isSharing: Boolean,
    onSharePoster: () -> Unit,
    onSavePoster: () -> Unit,
    onShareText: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 可直接离屏截图导出的 M3E 年度纪念通票海报
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    posterLayer.record {
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(posterLayer)
                },
        ) {
            AnnualRailPassPosterCard(summary = summary)
        }

        // 分享与保存操作组
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val shareSource = remember { MutableInteractionSource() }
            Button(
                onClick = onSharePoster,
                enabled = !isSharing,
                interactionSource = shareSource,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .pressScale(shareSource),
            ) {
                if (isSharing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("正在生成高清海报…", fontWeight = FontWeight.ExtraBold)
                } else {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "分享 ${summary.year} 年度海报",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val saveSource = remember { MutableInteractionSource() }
                FilledTonalButton(
                    onClick = onSavePoster,
                    enabled = !isSharing,
                    interactionSource = saveSource,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(saveSource),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("保存相册", fontWeight = FontWeight.Bold)
                }

                val textSource = remember { MutableInteractionSource() }
                FilledTonalButton(
                    onClick = onShareText,
                    interactionSource = textSource,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(textSource),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.TextSnippet,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("文字战报", fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

/**
 * Material 3 Expressive 典藏版年度高铁长海报：
 * - 明快 M3E 多色块 Bento 排版（深翠顶冠 + 柔薄荷宣纸底板 + 暖阳金/天青/柔绿质感色块）
 * - 完整收纳里程、12月曲线、最远单程、选座人格、最拼一天、早晚班车与脑洞趣味换算
 * - 全部中文徽章强制单行不折行，彻底避免文字竖排错位
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnnualRailPassPosterCard(summary: AnnualSummary) {
    val facts = summary.funFacts
    val paperCanvas = Color(0xFFEFF7F0)
    val heroDeepGreen = Color(0xFF124729)
    val heroEmerald = Color(0xFF1F6E40)
    val warmIvory = Color(0xFFFAF8F2)
    val champagneGold = Color(0xFFF6D57E)
    val mintCard = Color(0xFFCCEED3)
    val deepInk = Color(0xFF0E331E)
    val mutedInk = Color(0xFF3E5E4B)
    val butterGoldCard = Color(0xFFFCE9B5)
    val bronzeInk = Color(0xFF5A3D00)
    val skyTealCard = Color(0xFFD2EFEA)
    val tealInk = Color(0xFF0E4A44)
    val cardWhite = Color(0xFFFFFFFF)

    val beijingShanghaiTrips = summary.totalDistanceKm / 1318.0
    val distanceComparison = when {
        beijingShanghaiTrips >= 1.0 -> "≈ 跑完京沪高铁 ${String.format("%.1f", beijingShanghaiTrips)} 趟"
        summary.totalDistanceKm >= 100.0 -> "≈ 跨越 ${summary.totalDistanceKm.roundToInt()} 公里山河风景"
        summary.totalDistanceKm > 0.0 -> "每一公里，都是专注留下的坐标"
        else -> "下一班专注列车随时为你发车"
    }

    Surface(
        shape = RoundedCornerShape(34.dp),
        color = paperCanvas,
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // ===== 1. M3E 深翠顶冠主视觉区 =====
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(heroEmerald, heroDeepGreen, Color(0xFF0C321D))
                        )
                    ),
            ) {
                // 柔和 M3E 装饰轨道弧线与暖阳光晕
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to champagneGold.copy(alpha = 0.28f),
                            0.65f to champagneGold.copy(alpha = 0.06f),
                            1.0f to Color.Transparent,
                            center = Offset(size.width * 0.88f, size.height * 0.16f),
                            radius = size.width * 0.56f,
                        ),
                        radius = size.width * 0.56f,
                        center = Offset(size.width * 0.88f, size.height * 0.16f),
                    )
                    val track = Path().apply {
                        moveTo(-16f, size.height * 0.78f)
                        quadraticTo(size.width * 0.50f, size.height * 0.52f, size.width + 16f, size.height * 0.84f)
                    }
                    drawPath(
                        path = track,
                        color = champagneGold.copy(alpha = 0.18f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // 顶行：左侧弹性占宽 + 右侧强制单行中文徽章（绝不竖排错位）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Surface(
                                modifier = Modifier.size(26.dp),
                                shape = RoundedCornerShape(9.dp),
                                color = champagneGold.copy(alpha = 0.20f),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Train,
                                        contentDescription = null,
                                        tint = champagneGold,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            Text(
                                text = "RAIL FOCUS · ${summary.year}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 1.0.sp,
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = champagneGold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = champagneGold,
                        ) {
                            Text(
                                text = "年度纪念通票",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF2B2100),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                            )
                        }
                    }

                    // 旅人称号大标题 + 标语
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = summary.travelerTitle,
                            style = MaterialTheme.typography.headlineLarge.copy(letterSpacing = (-0.6).sp),
                            fontWeight = FontWeight.Black,
                            color = warmIvory,
                        )
                        Text(
                            text = summary.travelerTagline,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = warmIvory.copy(alpha = 0.84f),
                        )
                    }

                    // 时段与节奏胶囊组（使用 FlowRow 确保长场景名也不会挤压变形）
                    if (summary.hasJourneys) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PosterHeaderPill(
                                text = summary.favoriteTimePeriodTitle,
                                bg = Color.White.copy(alpha = 0.16f),
                                fg = warmIvory,
                            )
                            PosterHeaderPill(
                                text = facts.weekRhythmLabel,
                                bg = champagneGold.copy(alpha = 0.20f),
                                fg = champagneGold,
                            )
                            summary.topFocusType?.let { scene ->
                                PosterHeaderPill(
                                    text = "最爱「$scene」",
                                    bg = Color.White.copy(alpha = 0.14f),
                                    fg = warmIvory,
                                )
                            }
                        }
                    }
                }
            }

            // ===== 2. 主体 M3E Bento 数据画廊（丰富长海报） =====
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 2.1 醒目薄荷色总里程主卡
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = mintCard,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "全年专注总里程",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = mutedInk,
                            )
                            Surface(
                                shape = CircleShape,
                                color = heroDeepGreen.copy(alpha = 0.12f),
                            ) {
                                Text(
                                    text = "${summary.totalJourneys} 趟 · ${summary.activeDaysCount} 天",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = deepInk,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = formatKm(summary.totalDistanceKm),
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontFeatureSettings = "tnum",
                                    letterSpacing = (-1.5).sp,
                                ),
                                fontWeight = FontWeight.Black,
                                color = deepInk,
                            )
                            Text(
                                text = "km",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = deepInk.copy(alpha = 0.75f),
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "累计专注",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = mutedInk,
                                )
                                Text(
                                    text = formatMinutes(summary.totalDurationMin),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Black,
                                    color = deepInk,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        Text(
                            text = distanceComparison,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = deepInk.copy(alpha = 0.80f),
                        )
                    }
                }

                // 2.2 三列清雅白底指标胶囊（足迹 / 准点 / 连胜）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PosterLightMiniCard(
                        label = "点亮足迹",
                        value = "${summary.visitedCitiesCount}城·${summary.visitedProvincesCount}省",
                        bg = cardWhite,
                        ink = deepInk,
                        muted = mutedInk,
                        modifier = Modifier.weight(1f),
                    )
                    PosterLightMiniCard(
                        label = "列车准点率",
                        value = "${facts.onTimeRatePercent}%",
                        bg = cardWhite,
                        ink = deepInk,
                        muted = mutedInk,
                        modifier = Modifier.weight(1f),
                    )
                    PosterLightMiniCard(
                        label = "最长连胜",
                        value = "${summary.longestStreakDays} 天",
                        bg = cardWhite,
                        ink = deepInk,
                        muted = mutedInk,
                        modifier = Modifier.weight(1f),
                    )
                }

                // 2.3 年度最远单程 + 12 个月迷你天际线卡片
                if (summary.hasJourneys) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = cardWhite,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            summary.longestJourney?.let { longest ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "年度最远单程",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = heroEmerald,
                                    )
                                    Text(
                                        text = "${longest.dateLabel} · ${formatKm(longest.distanceKm)} km · ${formatMinutes(longest.durationMin)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = mutedInk,
                                        maxLines = 1,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = longest.startStationName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Black,
                                        color = deepInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = heroEmerald,
                                        modifier = Modifier
                                            .padding(horizontal = 8.dp)
                                            .size(18.dp),
                                    )
                                    Text(
                                        text = longest.endStationName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Black,
                                        color = deepInk,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                HorizontalDivider(
                                    color = Color(0xFFE3ECE5),
                                    thickness = 0.8.dp,
                                )
                            }

                            // 迷你 12 月专注曲线
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "12 个月专注律动",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = mutedInk,
                                )
                                summary.peakMonth?.let { pm ->
                                    Text(
                                        text = "巅峰 ${pm}月 · ${formatMinutes(summary.peakMonthMinutes)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = heroEmerald,
                                    )
                                }
                            }
                            PosterMiniSkyline(
                                monthlyMinutes = summary.monthlyMinutes,
                                peakMonth = summary.peakMonth,
                                peakColor = heroEmerald,
                                normalColor = Color(0xFFA8DFB4),
                                trackColor = Color(0xFFEBF3EC),
                            )
                        }
                    }

                    // 2.4 M3E 双色趣味彩蛋卡：暖阳金选座人格 + 天青最拼一天
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = butterGoldCard,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "选座人格",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = bronzeInk.copy(alpha = 0.78f),
                                )
                                Text(
                                    text = facts.seatPersonality,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    color = bronzeInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = facts.favoriteSeat?.let {
                                        if (facts.favoriteSeatCount > 1) "最爱 $it · 坐过 ${facts.favoriteSeatCount} 次"
                                        else "专属座位 $it"
                                    } ?: "最常奔赴 ${summary.topDestinationStation ?: "远方"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = bronzeInk.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = skyTealCard,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "最拼一天",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tealInk.copy(alpha = 0.78f),
                                )
                                Text(
                                    text = facts.busiestDayLabel ?: "—",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    color = tealInk,
                                    maxLines = 1,
                                )
                                Text(
                                    text = "${facts.busiestDayTrips}趟 ${formatMinutes(facts.busiestDayMinutes)} · 过${facts.totalStationsPassed}站",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = tealInk.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // 2.5 早晚班车 & 脑洞趣味尺度白卡（把前面的好玩细节全部写进海报！）
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = cardWhite,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "藏在车票里的趣味彩蛋",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = heroEmerald,
                            )

                            if (facts.earliestDepartureLabel != null && facts.latestDepartureLabel != null) {
                                val (earlyTime, earlyDate) = splitTimeAndDate(facts.earliestDepartureLabel)
                                val (lateTime, lateDate) = splitTimeAndDate(facts.latestDepartureLabel)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    PosterTimeChip(
                                        emoji = "🌅",
                                        label = "最早发车",
                                        timeText = earlyTime,
                                        dateText = earlyDate,
                                        bg = paperCanvas,
                                        ink = deepInk,
                                        muted = mutedInk,
                                        modifier = Modifier.weight(1f),
                                    )
                                    PosterTimeChip(
                                        emoji = "🌙",
                                        label = "最晚发车",
                                        timeText = lateTime,
                                        dateText = lateDate,
                                        bg = paperCanvas,
                                        ink = deepInk,
                                        muted = mutedInk,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            PosterFunFactRow(
                                emoji = "☕",
                                text = if (facts.equivalentMovies > 0) {
                                    "专注时长 ≈ 慢品 ${facts.equivalentCoffees} 杯手冲咖啡 / 看完 ${facts.equivalentMovies} 部电影"
                                } else {
                                    "专注时长 ≈ 慢品 ${facts.equivalentCoffees} 杯手冲咖啡的静心时光"
                                },
                                ink = deepInk,
                            )
                            PosterFunFactRow(
                                emoji = "🌲",
                                text = "绿色高铁出行 ≈ 减碳 ${facts.co2SavedKg} kg，相当于种下 ${facts.equivalentTrees} 棵树",
                                ink = deepInk,
                            )
                            PosterFunFactRow(
                                emoji = "🚀",
                                text = "如果把铁轨铺向月球，你已完成 ${String.format("%.3f", facts.moonProgressPercent)}% 航程",
                                ink = deepInk,
                            )
                            if (summary.journalCount > 0) {
                                PosterFunFactRow(
                                    emoji = "📓",
                                    text = "全年共封存 ${summary.journalCount} 篇旅行手账" +
                                        if (summary.voiceJournalCount > 0) "（含 ${summary.voiceJournalCount} 段原声留念）" else "",
                                    ink = deepInk,
                                )
                            }
                        }
                    }
                }
            }

            // ===== 3. 车票撕口虚线与典藏落款 =====
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val notchR = 10.dp.toPx()
                    drawCircle(
                        color = Color(0xFFD5E6DA),
                        radius = notchR,
                        center = Offset(0f, size.height / 2f),
                    )
                    drawCircle(
                        color = Color(0xFFD5E6DA),
                        radius = notchR,
                        center = Offset(size.width, size.height / 2f),
                    )
                    drawLine(
                        color = Color(0xFFB7D1BE),
                        start = Offset(notchR + 8.dp.toPx(), size.height / 2f),
                        end = Offset(size.width - notchR - 8.dp.toPx(), size.height / 2f),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 9f)),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Rail Focus · 专注如同乘坐高铁",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = deepInk,
                    )
                    Text(
                        text = "一路向前，直达目标",
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedInk,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = heroDeepGreen,
                ) {
                    Text(
                        text = "NO.${summary.year}1221",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        color = champagneGold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PosterHeaderPill(text: String, bg: Color, fg: Color) {
    Surface(
        shape = CircleShape,
        color = bg,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun PosterLightMiniCard(
    label: String,
    value: String,
    bg: Color,
    ink: Color,
    muted: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = bg,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = muted,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Black,
                color = ink,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun PosterMiniSkyline(
    monthlyMinutes: List<Int>,
    peakMonth: Int?,
    peakColor: Color,
    normalColor: Color,
    trackColor: Color,
) {
    val maxVal = (monthlyMinutes.maxOrNull() ?: 1).coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            val count = 12
            val gap = 5.dp.toPx()
            val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(3f)
            val corner = CornerRadius(barW / 2f, barW / 2f)
            for (i in 0 until count) {
                val mins = monthlyMinutes.getOrElse(i) { 0 }
                val x = i * (barW + gap)
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(x, 0f),
                    size = Size(barW, size.height),
                    cornerRadius = corner,
                )
                if (mins > 0) {
                    val ratio = (mins.toFloat() / maxVal.toFloat()).coerceIn(0.16f, 1f)
                    val bh = size.height * ratio
                    drawRoundRect(
                        color = if ((i + 1) == peakMonth) peakColor else normalColor,
                        topLeft = Offset(x, size.height - bh),
                        size = Size(barW, bh),
                        cornerRadius = corner,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            for (m in 1..12) {
                Text(
                    text = "$m",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                        fontSize = 9.sp,
                    ),
                    fontWeight = if (m == peakMonth) FontWeight.Black else FontWeight.Medium,
                    color = if (m == peakMonth) peakColor else Color(0xFF6B8574),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun splitTimeAndDate(combined: String): Pair<String, String> {
    val parts = combined.split("·").map { it.trim() }
    return if (parts.size >= 2) parts[0] to parts[1] else combined to ""
}

@Composable
private fun PosterTimeChip(
    emoji: String,
    label: String,
    timeText: String,
    dateText: String,
    bg: Color,
    ink: Color,
    muted: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "$emoji $label",
                style = MaterialTheme.typography.labelSmall,
                color = muted,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = timeText,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Black,
                color = ink,
                maxLines = 1,
                softWrap = false,
            )
            if (dateText.isNotBlank()) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = muted,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun PosterFunFactRow(emoji: String, text: String, ink: Color) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = emoji, fontSize = 14.sp)
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
            fontWeight = FontWeight.Medium,
            color = ink.copy(alpha = 0.88f),
        )
    }
}

@Composable
private fun AnnualSlideHeader(
    overline: String,
    title: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = overline,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.5).sp,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun MiniMetricBlock(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/* ========================================================================= */
/*                           格式化与分享/保存工具                             */
/* ========================================================================= */

private fun formatKm(km: Double): String {
    return if (km >= 100.0) {
        km.roundToInt().toString()
    } else if (km > 0.0) {
        String.format("%.1f", km)
    } else {
        "0"
    }
}

private fun formatMinutes(minutes: Int): String {
    if (minutes <= 0) return "0 分钟"
    val hours = minutes / 60
    val rem = minutes % 60
    return when {
        hours > 0 && rem > 0 -> "${hours}小时${rem}分"
        hours > 0 -> "${hours}小时"
        else -> "${rem}分钟"
    }
}

private fun buildShareSummaryText(summary: AnnualSummary): String {
    return buildString {
        appendLine("🚄 我的 ${summary.year} Rail Focus 高铁专注年度总结")
        appendLine("🏅 年度称号：${summary.travelerTitle}")
        if (summary.hasJourneys) {
            appendLine("📍 总专注里程：${formatKm(summary.totalDistanceKm)} km")
            appendLine("⏱️ 累计专注时长：${formatMinutes(summary.totalDurationMin)}（共 ${summary.totalJourneys} 趟）")
            appendLine("🗺️ 点亮足迹：${summary.visitedCitiesCount} 座城市 · ${summary.visitedProvincesCount} 个省份")
            summary.topDestinationStation?.let { appendLine("❤️ 最偏爱车站：$it（前往 ${summary.topDestinationCount} 次）") }
            appendLine("💺 选座人格：${summary.funFacts.seatPersonality}${summary.funFacts.favoriteSeat?.let { "（最爱 $it）" } ?: ""}")
            summary.funFacts.busiestDayLabel?.let {
                appendLine("⚡ 最拼一天：$it（${summary.funFacts.busiestDayTrips} 趟 · ${formatMinutes(summary.funFacts.busiestDayMinutes)}）")
            }
            if (summary.funFacts.co2SavedKg > 0) {
                appendLine("🌲 绿色减碳：约 ${summary.funFacts.co2SavedKg} kg（≈ 种下 ${summary.funFacts.equivalentTrees} 棵树）")
            }
            if (summary.longestStreakDays > 1) appendLine("🔥 最长连续专注：${summary.longestStreakDays} 天")
            if (summary.journalCount > 0) appendLine("📓 封存旅行手账：${summary.journalCount} 篇")
        } else {
            appendLine("铁轨已铺就，准备好踏上全新的专注旅程！")
        }
        append("—— Rail Focus · 专注如同乘坐高铁")
    }
}

private fun shareAnnualText(context: Context, summary: AnnualSummary) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "${summary.year} Rail Focus 年度总结")
        putExtra(Intent.EXTRA_TEXT, buildShareSummaryText(summary))
    }
    context.startActivity(Intent.createChooser(intent, "分享年度文字战报"))
}

private suspend fun shareAnnualPoster(
    context: Context,
    layer: GraphicsLayer,
    summary: AnnualSummary,
): Boolean = runCatching {
    val bitmap = withContext(Dispatchers.Default) {
        layer.toImageBitmap().asAndroidBitmap()
    }
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shares").apply { mkdirs() }
        val outFile = File(dir, "railfocus_annual_${summary.year}.png")
        FileOutputStream(outFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        outFile
    }
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, buildShareSummaryText(summary))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(sendIntent, "分享 ${summary.year} 年度海报"))
    true
}.getOrDefault(false)

private suspend fun saveAnnualPosterToGallery(
    context: Context,
    layer: GraphicsLayer,
    year: Int,
): Boolean = runCatching {
    val bitmap = withContext(Dispatchers.Default) {
        layer.toImageBitmap().asAndroidBitmap()
    }
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val fileName = "RailFocus_${year}_AnnualPass_${System.currentTimeMillis()}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/RailFocus")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@withContext false
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: return@withContext false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        true
    }
}.getOrDefault(false)
