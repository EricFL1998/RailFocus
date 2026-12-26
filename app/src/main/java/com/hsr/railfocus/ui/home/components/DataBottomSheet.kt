package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import com.hsr.railfocus.data.preferences.DailyGoalState
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.runtime.LaunchedEffect
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.weather.WeatherPanel
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.history.HistoryViewModel
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.pressScale
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * 数据 内容面板（纯粹的运行与专注数据报表）
 *
 * 展示总里程与总旅程地图入口、近期专注曲线、详细统计指标网格及常去目的地排行。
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
            totalJourneys = stats.totalJourneys,
            averageFocusMinutes = stats.averageFocusMinutes,
            onAllJourneysClick = onAllJourneysClick,
        )

        // 2. 月度旅程热力图（GitHub 风格，按月展示、颜色深浅随旅行时长变化，新到省份在方块内标简称）
        MonthlyJourneyHeatmapCard(
            heatmapByMonth = stats.monthlyHeatmap,
            modifier = Modifier.fillMaxWidth(),
        )

        // 3. 详细统计数据网格（精简后的「数据」页空间充裕，默认展开一目了然）
        StatsSection(
            stats = stats,
            modifier = Modifier.fillMaxWidth(),
        )

        // 4. 常去目的地排行
        TopDestinationsSection(
            destinations = stats.topDestinations,
            modifier = Modifier.fillMaxWidth(),
        )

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
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = false,
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val dailyGoal by viewModel.dailyGoalState.collectAsStateWithLifecycle()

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

/** 比例尺阶梯：总里程越大，可解锁的参考尺度越大 */
private data class DistanceScale(val thresholdKm: Double, val formatRes: Int)

/** 解锁提前量：达到下一级门槛的 0.75 倍即开始显示下一级，数值落在 0.75~1.3 的顺眼区间 */
private const val UNLOCK_RATIO = 0.75

private val DISTANCE_SCALES = listOf(
    DistanceScale(1318.0, R.string.data_distance_equiv),   // 京沪高铁 N 趟
    DistanceScale(2298.0, R.string.scale_jingguang),       // 京广高铁 N 趟
    DistanceScale(6300.0, R.string.scale_yangtze),         // 长江 N 倍
    DistanceScale(21196.0, R.string.scale_greatwall),      // 长城 N 倍
    DistanceScale(40075.0, R.string.scale_equator),        // 绕地球赤道 N 圈
    DistanceScale(139820.0, R.string.scale_jupiter),       // 木星直径 N 倍
    DistanceScale(384400.0, R.string.scale_moon),          // 地月距离 N 倍
    DistanceScale(1392700.0, R.string.scale_sundiameter),  // 太阳直径 N 倍
    DistanceScale(6900000.0, R.string.scale_parker),      // 帕克探测器近日点 N 倍
    DistanceScale(38000000.0, R.string.scale_venus),       // 金星到地球 N 倍
    DistanceScale(54600000.0, R.string.scale_mars),        // 火星到地球 N 倍
    DistanceScale(77000000.0, R.string.scale_mercury),     // 水星到地球 N 倍
)

/**
 * 总里程换算：按阶梯显示当前已解锁的比例尺。
 * 默认展示最新解锁的一级；点一下在已解锁的几级之间切换固定；每解锁新的一级都会自动刷新为最新。
 */
@Composable
private fun DistanceScaleEquivalence(totalDistanceKm: Double) {
    if (totalDistanceKm <= 0) return
    val unlocked = DISTANCE_SCALES.filter { totalDistanceKm >= it.thresholdKm * UNLOCK_RATIO }
        .ifEmpty { DISTANCE_SCALES.take(1) }

    var selectedIndex by remember { mutableStateOf(unlocked.size - 1) }
    LaunchedEffect(unlocked.size) {
        selectedIndex = unlocked.size - 1
    }
    val index = selectedIndex.coerceIn(0, unlocked.size - 1)
    val scale = unlocked[index]
    val times = totalDistanceKm / scale.thresholdKm

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.clickable {
            if (unlocked.size > 1) selectedIndex = (index + 1) % unlocked.size
        },
    ) {
        Text(
            text = stringResource(scale.formatRes, String.format(Locale.CHINA, "%.1f", times)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
        )
        if (unlocked.size > 1) {
            Icon(
                imageVector = Icons.Default.SwapHoriz,
                contentDescription = stringResource(R.string.action_switch_scale),
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.4f),
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun TotalDistanceCard(
    totalDistanceKm: Double,
    totalJourneys: Int,
    averageFocusMinutes: Int,
    onAllJourneysClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animDistanceKm by animateFloatAsState(
        targetValue = totalDistanceKm.toFloat(),
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "roll_distance"
    )
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_bullet_train),
                    contentDescription = null,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(10.dp),
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimary),
                )
                Text(
                    text = stringResource(R.string.data_total_distance),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = NumberFormat.getNumberInstance(Locale.CHINA).format(animDistanceKm.toLong()) + " " + stringResource(R.string.history_unit_km),
                    style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                DistanceScaleEquivalence(totalDistanceKm = totalDistanceKm)
            }

            // 总旅程视图入口：进入只展示已完成旅程线路的地图
            val allJourneysSource = remember { MutableInteractionSource() }
            FilledTonalButton(
                onClick = onAllJourneysClick,
                interactionSource = allJourneysSource,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .pressScale(allJourneysSource),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    imageVector = Icons.Default.Route,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.data_all_journeys_entry),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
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

    val monthData = heatmapByMonth[selectedMonth]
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

            // 月度 GitHub 风格热力方块网格（含 1.35s 逐格落入弹性动画）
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

            // 点选日期详情条（点击任意方块展开/收起）
            val activeSelectedDate = selectedDate?.takeIf { YearMonth.from(it) == selectedMonth }
            AnimatedVisibility(visible = activeSelectedDate != null) {
                activeSelectedDate?.let { date ->
                    val dayInfo = monthData?.days?.get(date)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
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

            // 底部：本月汇总 + GitHub 风格色阶图例
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val monthJourneys = monthData?.totalJourneys ?: 0
                    val monthMinutes = monthData?.totalMinutes ?: 0
                    val monthNewProvinces = monthData?.newlyUnlockedCount ?: 0
                    Text(
                        text = if (monthJourneys == 0) {
                            stringResource(R.string.data_recent_focus_empty)
                        } else {
                            val base = stringResource(
                                R.string.data_heatmap_month_summary,
                                monthJourneys,
                                monthMinutes,
                            )
                            if (monthNewProvinces > 0) {
                                base + stringResource(R.string.data_heatmap_month_new_provinces, monthNewProvinces)
                            } else {
                                base
                            }
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.data_heatmap_legend_less),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    )
                    levelColors.forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(color),
                        )
                    }
                    Text(
                        text = stringResource(R.string.data_heatmap_legend_more),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    )
                }
            }
        }
    }
}

/** 统计数据：把原来的「相当于」与「统计数据」合并成一张紧凑网格，默认折叠 */
@Composable
private fun StatsSection(
    stats: DataStats,
    modifier: Modifier = Modifier,
) {
    val tiles = listOf(
        StatTileData(
            icon = Icons.Default.Schedule,
            label = stringResource(R.string.data_stat_total_time),
            value = stats.totalFocusMinutes.toString(),
            unit = stringResource(R.string.data_unit_minutes),
        ),
        StatTileData(
            icon = Icons.Default.Timer,
            label = stringResource(R.string.data_fact_avg_focus),
            value = stats.averageFocusMinutes.toString(),
            unit = stringResource(R.string.data_unit_minutes),
        ),
        StatTileData(
            icon = Icons.Default.Place,
            label = stringResource(R.string.data_stat_cities),
            value = stats.uniqueCities.toString(),
            unit = stringResource(R.string.data_unit_cities),
        ),
        StatTileData(
            icon = Icons.Default.Train,
            label = stringResource(R.string.data_fact_completed),
            value = stats.totalJourneys.toString(),
            unit = stringResource(R.string.data_unit_times),
        ),
        StatTileData(
            icon = Icons.AutoMirrored.Filled.TrendingUp,
            label = stringResource(R.string.data_stat_max_dist),
            value = stats.longestJourneyKm.toInt().toString(),
            unit = stringResource(R.string.history_unit_km),
        ),
        StatTileData(
            icon = Icons.AutoMirrored.Filled.TrendingDown,
            label = stringResource(R.string.data_stat_min_dist),
            value = stats.shortestJourneyKm.toInt().toString(),
            unit = stringResource(R.string.history_unit_km),
        ),
        StatTileData(
            icon = Icons.Default.Public,
            label = stringResource(R.string.data_fact_equator),
            value = String.format(Locale.CHINA, "%.2f", stats.equatorLoops),
            unit = stringResource(R.string.data_unit_loops),
        ),
        StatTileData(
            icon = Icons.Default.SwapVert,
            label = stringResource(R.string.data_fact_china),
            value = String.format(Locale.CHINA, "%.2f", stats.chinaCrossings),
            unit = stringResource(R.string.data_unit_times),
        ),
        StatTileData(
            icon = Icons.Default.Whatshot,
            label = stringResource(R.string.data_stat_streak),
            value = stats.streakDays.toString(),
            unit = stringResource(R.string.data_unit_days),
        ),
    )

    ExpandableSection(
        title = stringResource(R.string.data_stats_grid),
        summary = stringResource(R.string.data_stats_summary, stats.totalFocusMinutes, stats.uniqueCities),
        icon = Icons.Default.Schedule,
        initialExpanded = true,
        modifier = modifier,
    ) {
        tiles.chunked(2).forEach { rowTiles ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowTiles.forEach { tile ->
                    CompactStatTile(
                        icon = tile.icon,
                        label = tile.label,
                        value = tile.value,
                        unit = tile.unit,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowTiles.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** 单条统计数据的展示内容 */
private data class StatTileData(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val unit: String,
)

/** 紧凑统计块：两列排布，比原来的大卡片省一半高度 */
@Composable
private fun CompactStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
        }
    }
}

/**
 * 可折叠的数据板块：折叠时只占一行（图标 + 标题 + 摘要），展开后显示明细。
 * 数据面板板块较多，默认折叠可以让整页保持精简。
 */
@Composable
private fun ExpandableSection(
    title: String,
    summary: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    initialExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by remember { mutableStateOf(initialExpanded) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = Motion.expressiveSpatial,
        label = "section_chevron",
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = RoundedCornerShape(13.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = chevronRotation },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun TopDestinationsSection(
    destinations: List<Pair<String, Int>>,
    modifier: Modifier = Modifier,
) {
    val summary = if (destinations.isEmpty()) {
        stringResource(R.string.data_no_data)
    } else {
        stringResource(
            R.string.data_top_destinations_summary,
            destinations.first().first,
            destinations.size,
        )
    }

    ExpandableSection(
        title = stringResource(R.string.data_top_destinations),
        summary = summary,
        icon = Icons.Default.Place,
        modifier = modifier,
    ) {
        if (destinations.isEmpty()) {
            Text(
                text = stringResource(R.string.data_top_destinations_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        } else {
            val maxCount = destinations.firstOrNull()?.second ?: 1
            destinations.forEachIndexed { index, (city, count) ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            Surface(
                                modifier = Modifier.size(24.dp),
                                shape = CircleShape,
                                color = if (index == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = (index + 1).toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (index == 0) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Text(
                                text = city,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = stringResource(R.string.data_arrival_count, count),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                    }
                    LinearProgressIndicator(
                        progress = { count.toFloat() / maxCount },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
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
