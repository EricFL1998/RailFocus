package com.hsr.railfocus.ui.home.components

import android.content.res.Resources
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.components.weather.WeatherPanel
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.history.HistoryViewModel
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.RailSmoothShape
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.ui.theme.railPress
import java.time.LocalDate
import java.time.YearMonth
import java.text.NumberFormat
import java.util.Locale

/**
 * 数据 内容面板（纯粹的运行与专注数据报表）
 *
 * 展示总里程、近期旅程热力图、统计数据及热门目的地。
 */
@Composable
fun DataContent(
    uiState: HistoryUiState,
    onAllJourneysClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    mapButtonModifier: Modifier = Modifier,
    onShowDay: () -> Unit = {},
) {
    val stats = uiState.dataStats
    val panelName = stringResource(R.string.data_title)

    Column(
        modifier = modifier
            .fillMaxSize()
            .semantics { paneTitle = panelName }
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. 总里程与总旅程地图主卡
        TotalDistanceCard(
            totalDistanceKm = stats.totalDistanceKm,
            totalFocusMinutes = stats.totalFocusMinutes,
            totalJourneys = stats.totalJourneys,
            onAllJourneysClick = onAllJourneysClick,
            mapButtonModifier = mapButtonModifier,
        )

        // 2. 月度旅程热力图（GitHub 风格，按月展示、颜色深浅随旅行时长变化，新到省份在方块内标简称）
        MonthlyJourneyHeatmapCard(
            heatmapByMonth = stats.monthlyHeatmap,
            onShowDay = onShowDay,
            modifier = Modifier.fillMaxWidth(),
        )

        HomePanelSection {
            DataStatsPanels(stats = stats, modifier = Modifier.fillMaxWidth())
        }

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
@Composable
fun DataBottomSheet(
    onDismiss: () -> Unit,
    onAllJourneysClick: () -> Unit = {},
    closing: Boolean = false,
    origin: Rect = Rect.Zero,
    viewModel: HistoryViewModel = hiltViewModel(),
    onOpened: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DataPanelSheet(origin, closing, onDismiss, onOpened) { mapButton, expand ->
        WeatherPanel(fillSheet = true, visible = LocalPanelPreparation.current == null) {
            DataContent(
                uiState = uiState,
                onAllJourneysClick = onAllJourneysClick,
                mapButtonModifier = mapButton,
                onShowDay = expand,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private val HEATMAP_WEEKDAYS = listOf("一", "二", "三", "四", "五", "六", "日")

@Composable
private fun Modifier.monthAction(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    return this
        .railPress(source, CircleShape, pressedScale = 0.94f)
        .clip(CircleShape)
        .clickable(interactionSource = source, enabled = enabled, role = Role.Button, onClick = onClick)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyJourneyHeatmapCard(
    heatmapByMonth: Map<YearMonth, MonthlyHeatmapMonth>,
    onShowDay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val preparing = LocalPanelPreparation.current != null
    val today = remember(preparing) { LocalDate.now() }
    val currentMonth = remember(today) { YearMonth.from(today) }
    var selectedMonth by remember(currentMonth) { mutableStateOf(currentMonth) }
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
        shape = RailSmoothShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        val fontScale = LocalDensity.current.fontScale
        BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp)) {
        val showProvinceLabel = (maxWidth - 36.dp) / 7f >= 32.dp * fontScale
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Calendar identity and a single native control for the actual month.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.data_recent_focus),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )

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
                                .monthAction {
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
                                .monthAction(enabled = selectedMonth != currentMonth) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedMonth = currentMonth
                                    selectedDate = null
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .railNumberMotion(selectedMonth),
                        )

                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .monthAction(enabled = canGoNext) {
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

            // 网格和详情共用一列，收起时连同详情上方的间距一起回收。
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedContent(
                    targetState = selectedMonth,
                    transitionSpec = {
                        if (reduceMotion) {
                            (EnterTransition.None togetherWith ExitTransition.None).using(null)
                        } else {
                            val direction = if (targetState > initialState) 1 else -1
                            val enter = slideInHorizontally(spring(dampingRatio = 0.72f, stiffness = 520f)) {
                                direction * it / 6
                            } + fadeIn(tween(Motion.Fast))
                            val exit = slideOutHorizontally(tween(Motion.Fast)) { -direction * it / 6 } +
                                fadeOut(tween(130))
                            enter togetherWith exit
                        }
                    },
                    label = "monthly_heatmap_switch",
                ) { displayMonth ->
                    val displayData = heatmapByMonth[displayMonth]
                    val daysInMonth = displayMonth.lengthOfMonth()
                    val leadingEmpty = displayMonth.atDay(1).dayOfWeek.value - 1
                    val totalSlots = ((leadingEmpty + daysInMonth + 6) / 7) * 7
                    val rowCount = totalSlots / 7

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
                                        val date = displayMonth.atDay(dayOfMonth)
                                        val dayInfo = displayData?.days?.get(date)
                                        val level = (dayInfo?.intensityLevel ?: 0).coerceIn(0, 4)
                                        HeatmapDay(
                                            date = date,
                                            dayInfo = dayInfo,
                                            tileColor = levelColors[level],
                                            isToday = date == today,
                                            isSelected = date == selectedDate,
                                            showProvinceLabel = showProvinceLabel,
                                            modifier = Modifier.weight(1f).aspectRatio(1f),
                                            onClick = {
                                                if (selectedMonth == displayMonth) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (selectedDate == date) {
                                                        selectedDate = null
                                                    } else {
                                                        selectedDate = date
                                                        onShowDay()
                                                    }
                                                }
                                            },
                                        )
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

                if ((heatmapByMonth[selectedMonth]?.totalJourneys ?: 0) == 0 && selectedDate == null) {
                    Text(stringResource(R.string.data_recent_focus_empty),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center)
                }

                // 点选日期详情条（点击任意方块丝滑展开/收起）
                val activeSelectedDate = selectedDate?.takeIf { YearMonth.from(it) == selectedMonth }
                var displayedSelectedDate by remember { mutableStateOf<LocalDate?>(null) }
                if (activeSelectedDate != null) {
                    displayedSelectedDate = activeSelectedDate
                }
                val detail = remember { BringIntoViewRequester() }
                val dayColumn = (displayedSelectedDate?.dayOfWeek?.value ?: 4) - 1
                val center = (dayColumn + 0.5f) / 7f
                val pivot = TransformOrigin(if (LocalLayoutDirection.current == LayoutDirection.Ltr) center else 1f - center, 0f)
                AnimatedVisibility(
                    visible = activeSelectedDate != null,
                    enter = if (reduceMotion) EnterTransition.None else expandVertically(
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
                        expandFrom = Alignment.Top,
                    ) + scaleIn(Motion.expressiveSpatial, initialScale = 0.76f, transformOrigin = pivot) +
                        fadeIn(tween(Motion.Fast)),
                    exit = if (reduceMotion) ExitTransition.None else shrinkVertically(
                        animationSpec = spring(dampingRatio = 1f, stiffness = 540f),
                        shrinkTowards = Alignment.Top,
                    ) + scaleOut(tween(Motion.Fast), targetScale = 0.84f, transformOrigin = pivot) +
                        fadeOut(tween(Motion.Instant)),
                ) {
                    LaunchedEffect(activeSelectedDate, transition.currentState) {
                        if (!reduceMotion && activeSelectedDate != null && transition.currentState == EnterExitState.Visible) {
                            withFrameNanos { }
                            detail.bringIntoView()
                        }
                    }
                    displayedSelectedDate?.let { date ->
                        val dayInfo = heatmapByMonth[YearMonth.from(date)]?.days?.get(date)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .bringIntoViewRequester(detail)
                                .animateContentSize(if (reduceMotion) snap() else spring(dampingRatio = 0.86f, stiffness = 540f)),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                DayJourneyDetail(date, dayInfo)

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

// 日期详情是现有三项读数的票根式排版。切换日期只让数字反馈，保持
// 热力图、日期选择与详情高度过渡不变，也不在日历里添加额外入口。
@Composable
internal fun DayJourneyDetail(date: LocalDate, dayInfo: HeatmapDayData?) {
    val colors = MaterialTheme.colorScheme
    val resources = LocalResources.current
    if (dayInfo == null || dayInfo.journeyCount == 0) {
        Text(
            text = resources.heatmapDaySummary(date, dayInfo),
            modifier = Modifier.railNumberMotion(date).testTag("day-journey-detail"),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
        )
        return
    }
    val format = remember { NumberFormat.getIntegerInstance(Locale.CHINA) }
    Column(
        Modifier.fillMaxWidth().testTag("day-journey-detail"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "${date.monthValue}月${date.dayOfMonth}日",
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = colors.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stack = maxWidth / LocalDensity.current.fontScale < 244.dp
            val layout: @Composable () -> Unit = {
                DayJourneyMetric(
                    stringResource(R.string.data_fact_completed), format.format(dayInfo.journeyCount), "趟",
                    Modifier.testTag("day-trips"),
                )
                DayJourneyMetric(
                    stringResource(R.string.data_stat_total_time), format.format(dayInfo.totalMinutes),
                    stringResource(R.string.data_unit_minutes), Modifier.testTag("day-minutes"),
                )
                DayJourneyMetric(
                    stringResource(R.string.data_total_distance), format.format(dayInfo.totalDistanceKm.toInt()),
                    stringResource(R.string.history_unit_km), Modifier.testTag("day-distance"),
                )
            }
            if (stack) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) { layout() }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) { layout() }
            }
        }
    }
}

@Composable
private fun DayJourneyMetric(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                value, modifier = Modifier.alignByBaseline().railNumberMotion(value),
                color = colors.onSurface, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            )
            Text(unit, modifier = Modifier.alignByBaseline(), color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun Resources.heatmapDaySummary(date: LocalDate, dayInfo: HeatmapDayData?): String =
    if (dayInfo == null || dayInfo.journeyCount == 0) {
        getString(R.string.data_heatmap_day_empty, date.monthValue, date.dayOfMonth)
    } else {
        getString(
            R.string.data_heatmap_day_summary,
            date.monthValue,
            date.dayOfMonth,
            dayInfo.journeyCount,
            dayInfo.totalMinutes,
            dayInfo.totalDistanceKm.toInt(),
        )
    }

@Composable
private fun HeatmapDay(
    date: LocalDate,
    dayInfo: HeatmapDayData?,
    tileColor: Color,
    isToday: Boolean,
    isSelected: Boolean,
    showProvinceLabel: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    // Keep the data readable immediately; only the actual month and selected detail move.
    val tileShape = RailSmoothShape(if (isSelected) 12.dp else 10.dp)
    val colors = MaterialTheme.colorScheme
    val resources = LocalResources.current
    val provinces = dayInfo?.newlyArrivedProvinces.orEmpty()
    // Select a real theme tint with sufficient contrast on every heat level/day & night.
    fun contrast(foreground: Color): Float {
        val a = foreground.luminance()
        val b = tileColor.luminance()
        return (maxOf(a,b) + 0.05f) / (minOf(a,b) + 0.05f)
    }
    val preferred = listOf(colors.onSurface, colors.onPrimary, colors.onPrimaryContainer).maxBy(::contrast)
    val tint = if (contrast(preferred) >= 4.5f) preferred
        else if (tileColor.luminance() > 0.179f) Color.Black else Color.White
    Box(
        modifier = modifier
            .clip(tileShape)
            .background(tileColor)
            .then(
                when {
                    isSelected -> Modifier.border(2.dp, colors.onSurface.copy(alpha = 0.78f), tileShape)
                    isToday -> Modifier.border(1.5.dp, colors.primary.copy(alpha = 0.65f), tileShape)
                    else -> Modifier
                },
            )
            .testTag("heatmap-day-${date}")
            .semantics {
                contentDescription = resources.heatmapDaySummary(date, dayInfo)
                selected = isSelected
                if (provinces.isNotEmpty()) stateDescription = provinces.joinToString("、") { it.fullName }
            }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum", lineHeight = 16.sp),
                fontWeight = if (isSelected || dayInfo != null) FontWeight.Bold else FontWeight.Medium,
                color = tint,
                maxLines = 1,
            )
            if (provinces.isNotEmpty() && showProvinceLabel) {
                Text(text = provinces.first().shortCode, color = tint,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                    maxLines = 1)
            }
        }
        if (provinces.isNotEmpty() && (!showProvinceLabel || provinces.size > 1)) {
            Box(Modifier.align(Alignment.TopEnd).padding(3.5.dp)
                .size(4.dp).background(tint, CircleShape))
        }
    }
}
