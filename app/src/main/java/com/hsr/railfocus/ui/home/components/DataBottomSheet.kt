package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import com.hsr.railfocus.data.preferences.DailyGoalState
import androidx.compose.runtime.LaunchedEffect
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.weather.WeatherPanel
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.history.HistoryViewModel
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * 数据 内容面板（纯粹的运行与专注数据报表）
 *
 * 展示总里程、近期旅程热力图、统计数据及热门目的地。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DataContent(
    uiState: HistoryUiState,
    dailyGoal: DailyGoalState = DailyGoalState(45, 0),
    onGoalSelected: (Int) -> Unit = {},
    onAllJourneysClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // 数据统计只计入完成的旅程；取消的未完成车票不参与统计
    val stats = remember(uiState.tickets) {
        calculateDataStats(uiState.tickets.filter { it.isCompleted }.map { it.record })
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 2.dp, start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.data_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        // 1. 总里程与总旅程地图主卡
        TotalDistanceCard(
            totalDistanceKm = stats.totalDistanceKm,
            onAllJourneysClick = onAllJourneysClick,
        )

        // 2. 月度旅程热力图（GitHub 风格，按月展示、颜色深浅随旅行时长变化，新到省份在方块内标简称）
        MonthlyJourneyHeatmapCard(
            heatmapByMonth = stats.monthlyHeatmap,
            modifier = Modifier.fillMaxWidth(),
        )

        DataStatsPanels(stats = stats, modifier = Modifier.fillMaxWidth())

        Spacer(
            modifier = Modifier
                .navigationBarsPadding()
                .height(24.dp),
        )
    }
}

/**
 * 数据 底部弹出面板
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataBottomSheet(
    onDismiss: () -> Unit,
    onAllJourneysClick: () -> Unit = {},
    closing: Boolean = false,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = false,
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val dailyGoal by viewModel.dailyGoalState.collectAsStateWithLifecycle()

    // 底层地图入场时，让仍在独立窗口里的数据面板同步滑出。
    val reduceMotion = LocalReduceMotion.current
    LaunchedEffect(closing) {
        if (closing) {
            try {
                if (!reduceMotion) {
                    // 等新页面覆盖首页再收起，面板下沿不会露出首页按钮。
                    delay(Motion.Instant.toLong())
                    sheetState.hide()
                }
            } finally {
                onDismiss()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.fillMaxHeight(),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outlineVariant)
        },
    ) {
        WeatherPanel {
            DataContent(
                uiState = uiState,
                dailyGoal = dailyGoal,
                onGoalSelected = viewModel::setDailyGoal,
                onAllJourneysClick = onAllJourneysClick,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun DailyGoalCard(
    dailyGoal: DailyGoalState,
    onGoalSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val targetProgress = (dailyGoal.todayFocusMin.toFloat() / dailyGoal.goalMin).coerceIn(0f, 1f)
    val goalAchieved = dailyGoal.todayFocusMin >= dailyGoal.goalMin
    val animProgress = remember { Animatable(0f) }

    LaunchedEffect(targetProgress) {
        animProgress.animateTo(
            targetValue = targetProgress,
            animationSpec = tween(900, easing = FastOutSlowInEasing)
        )
    }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // 环形进度
                Box(
                    modifier = Modifier.size(84.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val ringColor = if (goalAchieved) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    }
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 8.dp.toPx()
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(stroke / 2, stroke / 2),
                            size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke),
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * animProgress.value,
                            useCenter = false,
                            topLeft = Offset(stroke / 2, stroke / 2),
                            size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = dailyGoal.todayFocusMin.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = if (goalAchieved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "/ " + dailyGoal.goalMin.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (goalAchieved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (goalAchieved) {
                                stringResource(R.string.data_daily_goal_done)
                            } else {
                                stringResource(R.string.data_daily_goal)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                }
            }

            // 目标档位：四档等宽排布，不会再换行
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(30, 45, 60, 90).forEach { goal ->
                    val selected = goal == dailyGoal.goalMin
                    Surface(
                        onClick = { onGoalSelected(goal) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    ) {
                        Text(
                            text = goal.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

private val HEATMAP_WEEKDAYS = listOf("一", "二", "三", "四", "五", "六", "日")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyJourneyHeatmapCard(
    heatmapByMonth: Map<YearMonth, MonthlyHeatmapMonth>,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val today = remember { LocalDate.now() }
    val currentMonth = remember(today) { YearMonth.from(today) }
    var selectedMonth by remember { mutableStateOf(currentMonth) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }

    val canGoNext = selectedMonth < currentMonth

    val emptyColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val primaryColor = MaterialTheme.colorScheme.primary
    val levelColors = remember(emptyColor, primaryColor) {
        listOf(
            emptyColor,
            lerp(emptyColor, primaryColor, 0.24f),
            lerp(emptyColor, primaryColor, 0.48f),
            lerp(emptyColor, primaryColor, 0.74f),
            primaryColor,
        )
    }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 标题栏 + 月份切换胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(34.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.data_recent_focus),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }

                // 月份切换器：< 2026年12月 >
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedMonth = selectedMonth.minusMonths(1)
                                    selectedDate = null
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.data_heatmap_prev_month),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Text(
                            text = stringResource(
                                R.string.data_heatmap_month_label,
                                selectedMonth.year,
                                selectedMonth.monthValue,
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(enabled = selectedMonth != currentMonth) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedMonth = currentMonth
                                    selectedDate = null
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )

                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable(enabled = canGoNext) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedMonth = selectedMonth.plusMonths(1)
                                    selectedDate = null
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.data_heatmap_next_month),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                    alpha = if (canGoNext) 1f else 0.3f,
                                ),
                            )
                        }
                    }
                }
            }

            // 星期表头（周一 ~ 周日）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HEATMAP_WEEKDAYS.forEach { dayName ->
                    Text(
                        text = dayName,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            // 月度 GitHub 风格热力方块网格（含 1.35s 逐格落入弹性动画）+ 丝滑展开/收起的日期详情条
            // 将网格与详情条包进无 spacedBy 的子 Column，并将顶距放进 AnimatedVisibility 内部，
            // 同时缓存最后选中的日期，彻底消除收起瞬间高度归零与间距突变导致的抽搐。
            Column(modifier = Modifier.fillMaxWidth()) {
            AnimatedContent(
                targetState = selectedMonth,
                transitionSpec = {
                    val forward = targetState > initialState
                    val enterSlide = slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) {
                        if (forward) it / 4 else -it / 4
                    } + fadeIn(tween(200))
                    val exitSlide = slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) {
                        if (forward) -it / 4 else it / 4
                    } + fadeOut(tween(150))
                    enterSlide togetherWith exitSlide
                },
                label = "monthly_heatmap_switch",
            ) { displayMonth ->
                val displayData = heatmapByMonth[displayMonth]
                val daysInMonth = displayMonth.lengthOfMonth()
                val leadingEmpty = displayMonth.atDay(1).dayOfWeek.value - 1
                val totalSlots = ((leadingEmpty + daysInMonth + 6) / 7) * 7
                val rowCount = totalSlots / 7

                // 单个线性驱动进度，在绘制阶段按日序错峰弹出全部方块（总时长 1.35s，无每帧重组开销）
                val revealProgress = remember(displayMonth, reduceMotion) {
                    Animatable(if (reduceMotion) 1f else 0f)
                }
                LaunchedEffect(displayMonth, reduceMotion) {
                    if (reduceMotion) {
                        revealProgress.snapTo(1f)
                    } else {
                        revealProgress.snapTo(0f)
                        revealProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 1350, easing = LinearEasing),
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (row in 0 until rowCount) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (col in 0 until 7) {
                                val slot = row * 7 + col
                                val dayOfMonth = slot - leadingEmpty + 1
                                if (dayOfMonth in 1..daysInMonth) {
                                    val dayIndex = dayOfMonth - 1
                                    val date = displayMonth.atDay(dayOfMonth)
                                    val dayInfo = displayData?.days?.get(date)
                                    val level = (dayInfo?.intensityLevel ?: 0).coerceIn(0, 4)
                                    val tileColor = levelColors[level]
                                    val isToday = date == today
                                    val isSelected = date == selectedDate
                                    val newProvinces = dayInfo?.newlyArrivedProvinces.orEmpty()
                                    val provinceBadgeText = newProvinces.firstOrNull()?.shortCode
                                    val badgeContentColor = if (tileColor.luminance() > 0.48f) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onPrimary
                                    }
                                    val tileShape = RoundedCornerShape(9.dp)

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .graphicsLayer {
                                                val progress = revealProgress.value
                                                if (progress < 1f) {
                                                    val tileWindow = 0.24f
                                                    val maxIndex = (daysInMonth - 1).coerceAtLeast(1)
                                                    val start = (dayIndex.toFloat() / maxIndex) * (1f - tileWindow)
                                                    val localT = ((progress - start) / tileWindow).coerceIn(0f, 1f)
                                                    val u = localT - 1f
                                                    val tension = 1.6f
                                                    val pop = u * u * ((tension + 1f) * u + tension) + 1f
                                                    val tileScale = 0.58f + 0.42f * pop
                                                    scaleX = tileScale
                                                    scaleY = tileScale
                                                    translationY = (1f - pop.coerceAtMost(1.06f)) * -8.dp.toPx()
                                                    alpha = (localT * 1.6f).coerceIn(0f, 1f)
                                                }
                                            }
                                            .clip(tileShape)
                                            .background(tileColor, tileShape)
                                            .then(
                                                when {
                                                    isSelected -> Modifier.border(
                                                        width = 2.dp,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                                        shape = tileShape,
                                                    )
                                                    isToday -> Modifier.border(
                                                        width = 1.5.dp,
                                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                                        shape = tileShape,
                                                    )
                                                    else -> Modifier
                                                },
                                            )
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedDate = if (selectedDate == date) null else date
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (provinceBadgeText != null) {
                                            Text(
                                                text = provinceBadgeText,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontSize = 14.sp,
                                                    lineHeight = 16.sp,
                                                ),
                                                fontWeight = FontWeight.Black,
                                                color = badgeContentColor,
                                                maxLines = 1,
                                            )
                                            if (newProvinces.size > 1) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(3.5.dp)
                                                        .size(4.dp)
                                                        .background(badgeContentColor.copy(alpha = 0.85f), CircleShape),
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 点选日期详情条（点击任意方块丝滑展开/收起）
            val activeSelectedDate = selectedDate?.takeIf { YearMonth.from(it) == selectedMonth }
            var displayedSelectedDate by remember { mutableStateOf<LocalDate?>(null) }
            if (activeSelectedDate != null) {
                displayedSelectedDate = activeSelectedDate
            }
            AnimatedVisibility(
                visible = activeSelectedDate != null,
                enter = expandVertically(
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.Top,
                ) + fadeIn(tween(180)),
                exit = shrinkVertically(
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(tween(140)),
            ) {
                displayedSelectedDate?.let { date ->
                    val dayInfo = heatmapByMonth[YearMonth.from(date)]?.days?.get(date)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = if (dayInfo == null || dayInfo.journeyCount == 0) {
                                    stringResource(
                                        R.string.data_heatmap_day_empty,
                                        date.monthValue,
                                        date.dayOfMonth,
                                    )
                                } else {
                                    stringResource(
                                        R.string.data_heatmap_day_summary,
                                        date.monthValue,
                                        date.dayOfMonth,
                                        dayInfo.journeyCount,
                                        dayInfo.totalMinutes,
                                        dayInfo.totalDistanceKm.toInt(),
                                    )
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )

                            val unlocked = dayInfo?.newlyArrivedProvinces.orEmpty()
                            if (unlocked.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    unlocked.forEach { province ->
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    R.string.data_heatmap_day_new_province,
                                                    province.fullName,
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

/** 卡片内的空状态占位：图标 + 说明文字 */
@Composable
private fun EmptyHint(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    hint: String? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(28.dp)
                    .padding(bottom = 2.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
        )
        if (hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

data class DataStats(
    val totalJourneys: Int,
    val totalFocusMinutes: Int,
    val totalDistanceKm: Double,
    val uniqueCities: Int,
    val longestJourneyKm: Double,
    val shortestJourneyKm: Double,
    val equatorLoops: Double,
    val chinaCrossings: Double,
    val averageFocusMinutes: Int,
    val streakDays: Int,
    val monthlyHeatmap: Map<YearMonth, MonthlyHeatmapMonth>,
    val topDestinations: List<Pair<String, Int>>,
)

private fun calculateDataStats(records: List<com.hsr.railfocus.domain.model.JourneyRecord>): DataStats {
    val totalJourneys = records.size
    val totalFocusMinutes = records.sumOf { it.actualDurationMin }
    val totalDistanceKm = records.sumOf { it.path.totalDistanceKm }
    val uniqueCities = records.map { it.endStation.city }.distinct().size
    val longestJourneyKm = records.maxOfOrNull { it.path.totalDistanceKm } ?: 0.0
    val shortestJourneyKm = records.minOfOrNull { it.path.totalDistanceKm } ?: 0.0
    val averageFocusMinutes = if (totalJourneys > 0) totalFocusMinutes / totalJourneys else 0
    val equatorLoops = if (totalDistanceKm > 0) totalDistanceKm / 40075.0 else 0.0
    val chinaCrossings = if (totalDistanceKm > 0) totalDistanceKm / 5500.0 else 0.0

    val monthlyHeatmap = buildHeatmapByMonth(records)

    val topDestinations = records
        .groupingBy { it.endStation.city }
        .eachCount()
        .toList()
        .asSequence()
        .sortedByDescending { it.second }
        .take(3)
        .toList()

    val dayFmt = java.text.SimpleDateFormat("yyyyMMdd", Locale.CHINA)
    val daySet = records.map { dayFmt.format(java.util.Date(it.completedAt ?: it.createdAt)) }.toSet()
    fun dayStr(backDays: Int): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, -backDays)
        return dayFmt.format(cal.time)
    }
    var streakDays = 0
    var back = if (daySet.contains(dayStr(0))) 0 else 1
    if (daySet.contains(dayStr(back))) {
        while (daySet.contains(dayStr(back))) {
            streakDays++
            back++
        }
    }

    return DataStats(
        totalJourneys = totalJourneys,
        totalFocusMinutes = totalFocusMinutes,
        totalDistanceKm = totalDistanceKm,
        uniqueCities = uniqueCities,
        longestJourneyKm = longestJourneyKm,
        shortestJourneyKm = shortestJourneyKm,
        equatorLoops = equatorLoops,
        chinaCrossings = chinaCrossings,
        averageFocusMinutes = averageFocusMinutes,
        streakDays = streakDays,
        monthlyHeatmap = monthlyHeatmap,
        topDestinations = topDestinations,
    )
}
