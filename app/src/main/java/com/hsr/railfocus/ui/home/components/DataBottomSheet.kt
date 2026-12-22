package com.hsr.railfocus.ui.home.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.hsr.railfocus.domain.model.FrequentFlyerState
import com.hsr.railfocus.domain.model.MembershipTier
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalMall
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.hsr.railfocus.domain.model.StationFact
import com.hsr.railfocus.domain.model.StationFactsProvider
import com.hsr.railfocus.R
import com.hsr.railfocus.ui.history.HistoryUiState
import com.hsr.railfocus.ui.history.HistoryViewModel
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.pressScale
import com.hsr.railfocus.util.ProvinceFormatter
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 数据 内容面板
 *
 * 顶部展示专注目标、总里程与近期专注曲线，其余统计板块折叠成一行摘要，点开即可查看明细。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DataContent(
    uiState: HistoryUiState,
    dailyGoal: DailyGoalState = DailyGoalState(45, 0),
    frequentFlyer: FrequentFlyerState = FrequentFlyerState(),
    unlockedFacts: Set<String> = emptySet(),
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

        // 专注目标与总里程：页面顶部的两张主卡
        FrequentFlyerCard(
            flyerState = frequentFlyer,
            modifier = Modifier.fillMaxWidth(),
        )

        TotalDistanceCard(
            totalDistanceKm = stats.totalDistanceKm,
            totalJourneys = stats.totalJourneys,
            averageFocusMinutes = stats.averageFocusMinutes,
            onAllJourneysClick = onAllJourneysClick,
        )

        WeeklyFocusChart(
            data = stats.weeklyFocus,
            modifier = Modifier.fillMaxWidth(),
        )

        // 其余数据板块默认折叠成一行摘要，可随时展开查看明细
        StatsSection(
            stats = stats,
            modifier = Modifier.fillMaxWidth(),
        )

        ProvincesSection(
            litProvinces = stats.visitedProvinces,
            modifier = Modifier.fillMaxWidth(),
        )

        CityAlbumSection(
            visitedCities = stats.visitedCities,
            unlockedFacts = unlockedFacts,
            modifier = Modifier.fillMaxWidth(),
        )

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
    val frequentFlyer by viewModel.frequentFlyerState.collectAsStateWithLifecycle()
    val unlockedFacts by viewModel.unlockedCityFacts.collectAsStateWithLifecycle()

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
        DataContent(
            uiState = uiState,
            dailyGoal = dailyGoal,
            frequentFlyer = frequentFlyer,
        unlockedFacts = unlockedFacts,
            onGoalSelected = viewModel::setDailyGoal,
            onAllJourneysClick = onAllJourneysClick,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun FrequentFlyerCard(
    flyerState: FrequentFlyerState,
    modifier: Modifier = Modifier,
) {
    val tier = flyerState.tier
    val nextTier = tier.nextTier
    val progress = if (nextTier != null) {
        val tierSpan = (nextTier.requiredMinutes - tier.requiredMinutes).coerceAtLeast(1)
        val currentInTier = (flyerState.totalFocusMinutes - tier.requiredMinutes).coerceAtLeast(0)
        (currentInTier.toFloat() / tierSpan).coerceIn(0f, 1f)
    } else 1f

    val style = when (tier) {
        MembershipTier.CLASSIC -> MetalCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF333842), Color(0xFF1E222A), Color(0xFF14171E))),
            sheen = Brush.linearGradient(listOf(Color(0xFFE2E8F0).copy(alpha = 0.12f), Color.Transparent, Color(0xFF94A3B8).copy(alpha = 0.08f))),
            border = BorderStroke(1.dp, Color(0xFF64748B).copy(alpha = 0.5f)),
            text = Color(0xFFF1F5F9),
            accent = Color(0xFF94A3B8),
            isGoldChip = false
        )
        MembershipTier.SILVER -> MetalCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF475569), Color(0xFF1E293B), Color(0xFF0F172A))),
            sheen = Brush.linearGradient(listOf(Color(0xFFFFFFFF).copy(alpha = 0.22f), Color.Transparent, Color(0xFFCBD5E1).copy(alpha = 0.15f))),
            border = BorderStroke(1.2.dp, Color(0xFFE2E8F0).copy(alpha = 0.8f)),
            text = Color(0xFFF8FAFC),
            accent = Color(0xFFCBD5E1),
            isGoldChip = false
        )
        MembershipTier.GOLD -> MetalCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF452E07), Color(0xFF261903), Color(0xFF170F02))),
            sheen = Brush.linearGradient(listOf(Color(0xFFFDE68A).copy(alpha = 0.28f), Color.Transparent, Color(0xFFF59E0B).copy(alpha = 0.15f))),
            border = BorderStroke(1.5.dp, Color(0xFFF59E0B).copy(alpha = 0.85f)),
            text = Color(0xFFFFFBEB),
            accent = Color(0xFFFBBF24),
            isGoldChip = true
        )
        MembershipTier.PLATINUM -> MetalCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF0C2B45), Color(0xFF061826), Color(0xFF020B12))),
            sheen = Brush.linearGradient(listOf(Color(0xFF7DD3FC).copy(alpha = 0.25f), Color.Transparent, Color(0xFF0284C7).copy(alpha = 0.16f))),
            border = BorderStroke(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.85f)),
            text = Color(0xFFF0F9FF),
            accent = Color(0xFF38BDF8),
            isGoldChip = false
        )
        MembershipTier.DIAMOND -> MetalCardStyle(
            bg = Brush.linearGradient(listOf(Color(0xFF1E1035), Color(0xFF0F071D), Color(0xFF05020A))),
            sheen = Brush.linearGradient(listOf(Color(0xFFC084FC).copy(alpha = 0.3f), Color.Transparent, Color(0xFF6366F1).copy(alpha = 0.2f))),
            border = BorderStroke(1.5.dp, Color(0xFFA855F7).copy(alpha = 0.9f)),
            text = Color(0xFFFAF5FF),
            accent = Color(0xFFC084FC),
            isGoldChip = true
        )
    }

    val reduceMotion = LocalReduceMotion.current

    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(208.dp),
        shape = RoundedCornerShape(28.dp),
        border = style.border,
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(style.bg)
        ) {
            val sheenOffset = if (reduceMotion) {
                0.25f
            } else {
                val infiniteTransition = rememberInfiniteTransition(label = "metal_sheen")
                infiniteTransition.animateFloat(
                    initialValue = -0.5f,
                    targetValue = 1.5f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(4000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "sheen_offset"
                ).value
            }

            // 1. 金属拉丝斜切全息反光层与动态扫光（尊重减弱动效/省电模式）
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(style.sheen)
                if (!reduceMotion) {
                    val sheenX = size.width * sheenOffset
                    val sheenW = size.width * 0.35f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                style.accent.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            start = Offset(sheenX, 0f),
                            end = Offset(sheenX + sheenW, size.height)
                        )
                    )
                }
                // 实体物理卡顶部的微光高光边缘线
                drawLine(
                    color = Color.White.copy(alpha = 0.25f),
                    start = Offset(0f, 1f),
                    end = Offset(size.width, 1f),
                    strokeWidth = 1.5f
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 顶部：俱乐部Logo与物理芯片 (EMV Chip)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_bullet_train),
                            contentDescription = null,
                            tint = style.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.club_brand_name),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = style.text.copy(alpha = 0.8f),
                            letterSpacing = 1.sp
                        )
                    }


                }

                // 中部：卡名与有效期居左排布
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(tier.titleRes),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Black,
                        color = style.text,
                        letterSpacing = 1.2.sp
                    )

                    val validityHint = when {
                        tier == MembershipTier.CLASSIC -> stringResource(R.string.club_validity_permanent)
                        flyerState.isDowngradeWarning -> stringResource(R.string.club_validity_warning, flyerState.daysUntilDowngrade)
                        else -> stringResource(R.string.club_validity_remaining, flyerState.daysUntilDowngrade)
                    }
                    Text(
                        text = validityHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (flyerState.isDowngradeWarning) Color(0xFFEF5350) else style.text.copy(alpha = 0.65f)
                    )
                }

                // 底部：压印卡号、定级里程与流光进度条
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.club_total_focus_minutes, flyerState.totalFocusMinutes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = style.text.copy(alpha = 0.75f),
                            letterSpacing = 1.sp
                        )
                        if (nextTier != null) {
                            val remaining = (nextTier.requiredMinutes - flyerState.totalFocusMinutes).coerceAtLeast(0)
                            Text(
                                text = stringResource(R.string.club_upgrade_required, stringResource(nextTier.titleRes), remaining),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = style.accent,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.club_max_tier_reached),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = style.accent,
                            )
                        }
                    }

                    // 进度条（内嵌凹槽质感）
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.5.dp))
                                .background(style.accent)
                        )
                    }
                }
            }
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

@Composable
private fun WeeklyFocusChart(
    data: List<Pair<String, Int>>,
    modifier: Modifier = Modifier,
) {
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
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
                            imageVector = Icons.Default.Insights,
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

            if (data.isEmpty()) {
                EmptyHint(
                    text = stringResource(R.string.data_no_data),
                    icon = Icons.Default.Insights,
                    hint = stringResource(R.string.data_recent_focus_empty),
                )
            } else {
                val maxMinutes = (data.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
                val barColor = MaterialTheme.colorScheme.primary
                val guideColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                val animRatio = remember(data) { Animatable(0f) }
                LaunchedEffect(data) {
                    animRatio.animateTo(1f, animationSpec = tween(650, easing = FastOutSlowInEasing))
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(144.dp),
                    ) {
                        val width = size.width
                        val height = size.height
                        val spacing = width / data.size
                        // 上下预留安全边距，数据点与光晕不会贴边裁切
                        val topPad = 14.dp.toPx()
                        val baseline = height - 6.dp.toPx()
                        val usableHeight = (baseline - topPad).coerceAtLeast(1f)
                        val currentRatio = animRatio.value

                        // 柔和水平参考线，让单点与多点趋势都有清晰视觉基准
                        for (step in 0..2) {
                            val gy = topPad + usableHeight * (step / 2f)
                            drawLine(
                                color = guideColor,
                                start = Offset(0f, gy),
                                end = Offset(width, gy),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }

                        val points = data.mapIndexed { index, (_, value) ->
                            val x = index * spacing + spacing / 2f
                            val ratio = (value.toFloat() / maxMinutes).coerceIn(0f, 1f)
                            val y = baseline - (ratio * usableHeight * currentRatio)
                            Offset(x, y)
                        }

                        if (points.size >= 2) {
                            // 多点：平滑三次贝塞尔曲线 + 渐变面积填充
                            val curvePath = Path().apply {
                                moveTo(points.first().x, points.first().y)
                                for (i in 0 until points.lastIndex) {
                                    val p0 = points[i]
                                    val p1 = points[i + 1]
                                    val midX = (p0.x + p1.x) * 0.5f
                                    cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                                }
                            }
                            val areaPath = Path().apply {
                                addPath(curvePath)
                                lineTo(points.last().x, baseline)
                                lineTo(points.first().x, baseline)
                                close()
                            }

                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        barColor.copy(alpha = 0.28f),
                                        barColor.copy(alpha = 0.02f)
                                    ),
                                    startY = topPad,
                                    endY = baseline
                                )
                            )

                            drawPath(
                                path = curvePath,
                                color = barColor,
                                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                                alpha = 0.92f
                            )

                            points.forEach { point ->
                                drawCircle(
                                    color = Color.White,
                                    radius = 4.5.dp.toPx(),
                                    center = point
                                )
                                drawCircle(
                                    color = barColor,
                                    radius = 4.5.dp.toPx(),
                                    center = point,
                                    style = Stroke(width = 2.2.dp.toPx())
                                )
                            }
                        } else if (points.size == 1) {
                            // 单次旅程态：绘制 Material 3 Expressive 渐变圆角立柱 + 柔光高亮点，避免画布空白
                            val pt = points.first()
                            val barWidth = 34.dp.toPx()
                            val barHeight = (baseline - pt.y).coerceAtLeast(8.dp.toPx())
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        barColor.copy(alpha = 0.34f),
                                        barColor.copy(alpha = 0.06f),
                                    ),
                                    startY = pt.y,
                                    endY = baseline,
                                ),
                                topLeft = Offset(pt.x - barWidth / 2f, pt.y),
                                size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f, barWidth / 2f),
                            )
                            drawLine(
                                color = barColor.copy(alpha = 0.55f),
                                start = Offset(pt.x, pt.y),
                                end = Offset(pt.x, baseline),
                                strokeWidth = 3.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            drawCircle(
                                color = barColor.copy(alpha = 0.22f),
                                radius = 12.dp.toPx(),
                                center = pt,
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 5.5.dp.toPx(),
                                center = pt,
                            )
                            drawCircle(
                                color = barColor,
                                radius = 5.5.dp.toPx(),
                                center = pt,
                                style = Stroke(width = 2.5.dp.toPx()),
                            )
                        }
                    }

                    // X 轴标签：日期 + 时长（等宽数字），单点与多点均直观可读
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround,
                    ) {
                        data.forEach { (label, minutes) ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "${minutes}m",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                )
                            }
                        }
                    }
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
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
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

/** 省份打卡：33 个省级行政区，按地理分区陈列（不含台湾） */
private val PROVINCE_REGIONS: List<Pair<String, List<String>>> = listOf(
    "华北" to listOf("北京市", "天津市", "河北省", "山西省", "内蒙古自治区"),
    "东北" to listOf("辽宁省", "吉林省", "黑龙江省"),
    "华东" to listOf("上海市", "江苏省", "浙江省", "安徽省", "福建省", "江西省", "山东省"),
    "华中" to listOf("河南省", "湖北省", "湖南省"),
    "华南" to listOf("广东省", "广西壮族自治区", "海南省", "香港特别行政区", "澳门特别行政区"),
    "西南" to listOf("重庆市", "四川省", "贵州省", "云南省", "西藏自治区"),
    "西北" to listOf("陕西省", "甘肃省", "青海省", "宁夏回族自治区", "新疆维吾尔自治区"),
)

/** 全部可点亮的省份 */
private val ALL_PROVINCES: List<String> = PROVINCE_REGIONS.flatMap { it.second }

@Composable
private fun ProvincesSection(
    litProvinces: List<String>,
    modifier: Modifier = Modifier,
) {
    val lit = litProvinces.toSet()
    val total = ALL_PROVINCES.size
    val litCount = ALL_PROVINCES.count { lit.contains(it) }
    val progress = if (total == 0) 0f else litCount.toFloat() / total

    ExpandableSection(
        title = stringResource(R.string.data_provinces_title),
        summary = stringResource(
            R.string.data_provinces_summary,
            litCount,
            total,
            (progress * 100).roundToInt(),
        ),
        icon = Icons.Default.Check,
        modifier = modifier,
    ) {
        // 打卡总进度
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.data_provinces_progress, litCount, total),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.data_provinces_percent, (progress * 100).roundToInt()),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            if (litCount == 0) {
                Text(
                    text = stringResource(R.string.data_provinces_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                )
            }
        }

        // 分区打卡
        PROVINCE_REGIONS.forEach { (region, provinces) ->
            val regionLit = provinces.count { lit.contains(it) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = region,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                    Text(
                        text = regionLit.toString() + "/" + provinces.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (regionLit > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    provinces.forEach { province ->
                        ProvinceChip(name = province, lit = lit.contains(province))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProvinceChip(
    name: String,
    lit: Boolean,
) {
    Surface(
        shape = CircleShape,
        color = if (lit) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (lit) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (lit) FontWeight.Bold else FontWeight.Medium,
                color = if (lit) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                },
            )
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
    val visitedProvinces: List<String>,
    val uniqueCities: Int,
    val longestJourneyKm: Double,
    val shortestJourneyKm: Double,
    val equatorLoops: Double,
    val chinaCrossings: Double,
    val averageFocusMinutes: Int,
    val streakDays: Int,
    val visitedCities: List<String>,
    val weeklyFocus: List<Pair<String, Int>>,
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

    val weeklyFocus = records
        .asSequence()
        .sortedByDescending { it.completedAt ?: it.createdAt }
        .take(7)
        .toList()
        .reversed()
        .map { record ->
            val date = java.text.SimpleDateFormat("MM/dd", Locale.CHINA)
                .format(java.util.Date(record.completedAt ?: record.createdAt))
            date to record.actualDurationMin
        }

    val visitedProvinces = records
        .asSequence()
        .flatMap { it.path.path.asSequence() }
        .map { ProvinceFormatter.format(it.province) }
        .filter { it.isNotEmpty() }
        .distinct()
        .toList()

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
    val visitedCities = records.map { it.endStation.city }.filter { it.isNotBlank() }.distinct().sorted()

    return DataStats(
        totalJourneys = totalJourneys,
        totalFocusMinutes = totalFocusMinutes,
        totalDistanceKm = totalDistanceKm,
        visitedProvinces = visitedProvinces,
        uniqueCities = uniqueCities,
        longestJourneyKm = longestJourneyKm,
        shortestJourneyKm = shortestJourneyKm,
        equatorLoops = equatorLoops,
        chinaCrossings = chinaCrossings,
        averageFocusMinutes = averageFocusMinutes,
        streakDays = streakDays,
        visitedCities = visitedCities,
        weeklyFocus = weeklyFocus,
        topDestinations = topDestinations,
    )
}

private fun albumFactIcon(category: String): ImageVector = when (category) {
    "美食" -> Icons.Default.Restaurant
    "历史" -> Icons.Default.HistoryEdu
    "地理" -> Icons.Default.Public
    "人文" -> Icons.Default.Palette
    "铁路" -> Icons.Default.Train
    "地标" -> Icons.Default.Place
    "趣闻" -> Icons.Default.AutoAwesome
    "风物" -> Icons.Default.LocalMall
    "漫游" -> Icons.Default.TravelExplore
    else -> Icons.Default.Lightbulb
}



/** 城市图鉴：完成旅程到过的城市会点亮，点开可看该城的小知识 */
@Composable
private fun CityAlbumSection(
    visitedCities: List<String>,
    unlockedFacts: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var openCity by remember { mutableStateOf<String?>(null) }
    var facts by remember { mutableStateOf<List<StationFact>>(emptyList()) }

    LaunchedEffect(openCity, unlockedFacts) {
        val c = openCity
        facts = emptyList()
        if (c != null) {
            StationFactsProvider.load(context)
            facts = StationFactsProvider.getFactsForCity(c).filter { (c + "|" + it.content) in unlockedFacts }
        }
    }

    ExpandableSection(
        title = stringResource(R.string.data_album_title),
        summary = stringResource(R.string.data_album_summary, visitedCities.size),
        icon = Icons.Default.EmojiEvents,
        modifier = modifier,
    ) {
        if (visitedCities.isEmpty()) {
            Text(
                text = stringResource(R.string.data_album_empty),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        } else {
            Text(
                text = stringResource(R.string.data_album_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                visitedCities.forEach { city ->
                    Surface(
                        onClick = { openCity = city },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Text(
                            text = city,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }

    val opened = openCity
    if (opened != null) {
        AlertDialog(
            onDismissRequest = { openCity = null },
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Place,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(9.dp),
                        )
                    }
                    Column {
                        Text(
                            text = opened,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.album_unlocked_count, facts.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            text = {
                if (facts.isEmpty()) {
                    Text(
                        text = stringResource(R.string.album_no_unlocked),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        facts.forEach { f ->
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = albumFactIcon(f.category),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = f.category,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = f.content,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            lineHeight = 20.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { openCity = null }) {
                    Text(text = stringResource(R.string.album_dialog_close), fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

private data class MetalCardStyle(
    val bg: Brush,
    val sheen: Brush,
    val border: BorderStroke,
    val text: Color,
    val accent: Color,
    val isGoldChip: Boolean
)
