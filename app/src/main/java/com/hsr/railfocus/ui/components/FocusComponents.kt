package com.hsr.railfocus.ui.components

import kotlinx.coroutines.launch

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LocalMall
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.StationFact
import com.hsr.railfocus.domain.model.MemoryRecall
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.ui.journal.CompletionJournalCard
import com.hsr.railfocus.ui.journal.MemoryRecallCard
import com.hsr.railfocus.ui.focus.*
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailColors
import com.hsr.railfocus.ui.theme.pressScale

/**
 * 高铁车厢经由路线示意条 (Route Progression Strip)
 *
 * 采用 Material 3 Expressive 色调表面（surfaceContainerHigh），
 * 仅在停靠且未开启减弱动效时启动脉冲动效，并在 drawBehind 阶段绘制避免整条重排。
 */
@Composable
fun RouteProgressionStrip(
    stations: List<Station>,
    currentStation: Station?,
    nextStation: Station?,
    progressPercent: Int,
    isDwelling: Boolean,
    modifier: Modifier = Modifier
) {
    if (stations.size < 2) return

    val reduceMotion = LocalReduceMotion.current
    val currentStationIndex = remember(stations, currentStation) {
        val idx = stations.indexOfFirst { it.id == currentStation?.id }
        if (idx >= 0) idx else 0
    }
    val clampedPercent = progressPercent.coerceIn(0, 100)
    val scrollState = rememberScrollState()

    // 当站点较多时，自动随进度平滑滚动居中当前车站
    LaunchedEffect(currentStationIndex) {
        if (stations.size > 5) {
            val targetScroll = (scrollState.maxValue * (currentStationIndex.toFloat() / (stations.size - 1))).toInt()
            scrollState.animateScrollTo(targetScroll)
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 2.dp,
        shadowElevation = 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 头部标题与进度百分比
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BulletTrainIcon(
                        size = 15.dp,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.focus_route_progress_title),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isDwelling) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.focus_dwelling_label),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "$clampedPercent%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val isCompact = stations.size <= 5
            val contentModifier = if (isCompact) {
                Modifier.fillMaxWidth()
            } else {
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
            }

            Row(
                modifier = contentModifier.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isCompact) Arrangement.SpaceBetween else Arrangement.spacedBy(0.dp)
            ) {
                stations.forEachIndexed { index, station ->
                    val isEnd = index == stations.size - 1
                    val isPassed = index < currentStationIndex
                    val isCurrent = index == currentStationIndex

                    val itemWidth = if (isCompact) Modifier.weight(1f, fill = false) else Modifier.widthIn(min = 68.dp)

                    Column(
                        modifier = itemWidth,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // 节点图标
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(22.dp)
                        ) {
                            when {
                                isPassed -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Done,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(2.dp)
                                        )
                                    }
                                }
                                isCurrent -> {
                                    if (isDwelling) {
                                        DwellingStationNode(
                                            primaryColor = MaterialTheme.colorScheme.primary,
                                            reduceMotion = reduceMotion,
                                        )
                                    } else {
                                        BulletTrainIcon(
                                            size = 20.dp,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                else -> {
                                    Surface(
                                        shape = CircleShape,
                                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        modifier = Modifier.size(12.dp)
                                    ) {}
                                }
                            }
                        }

                        // 站名
                        Text(
                            text = station.name,
                            style = if (isCurrent) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
                            fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Medium,
                            color = when {
                                isCurrent -> MaterialTheme.colorScheme.primary
                                isPassed -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }

                    // 站与站之间的连线
                    if (!isEnd) {
                        val isSegmentPassed = index < currentStationIndex
                        val isSegmentCurrent = index == currentStationIndex
                        val lineColor = when {
                            isSegmentPassed -> MaterialTheme.colorScheme.primary
                            isSegmentCurrent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        }

                        val lineModifier = if (isCompact) {
                            Modifier
                                .weight(1f)
                                .height(3.dp)
                                .padding(horizontal = 2.dp)
                                .offset(y = (-11).dp)
                                .background(lineColor, CircleShape)
                        } else {
                            Modifier
                                .width(32.dp)
                                .height(3.dp)
                                .offset(y = (-11).dp)
                                .background(lineColor, CircleShape)
                        }

                        Box(modifier = lineModifier)
                    }
                }
            }
        }
    }
}

@Composable
private fun DwellingStationNode(
    primaryColor: Color,
    reduceMotion: Boolean,
) {
    if (reduceMotion) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .drawBehind {
                    drawCircle(color = primaryColor.copy(alpha = 0.28f))
                },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = primaryColor,
                modifier = Modifier.size(12.dp),
            ) {}
        }
        return
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse_train")
    val pulseAlphaState = infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_train_alpha",
    )

    Box(
        modifier = Modifier
            .size(20.dp)
            .drawBehind {
                drawCircle(color = primaryColor.copy(alpha = pulseAlphaState.value))
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = primaryColor,
            modifier = Modifier.size(12.dp),
        ) {}
    }
}

@Composable
fun CompletionOverlay(
    startStation: String,
    endStation: String,
    city: String,
    duration: Int,
    focusType: FocusType?,
    stationFact: StationFact?,
    completed: Boolean = true,
    delayMinutes: Int = 0,
    journal: JourneyJournal? = null,
    hasJournal: Boolean = (journal != null),
    memoryRecall: MemoryRecall? = null,
    onWriteJournal: (() -> Unit)? = null,
    onBackHome: () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val scaleAnim = remember { Animatable(if (reduceMotion) 1f else 0.9f) }
    val alphaAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val offsetYAnim = remember { Animatable(if (reduceMotion) 0f else 70f) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            alphaAnim.snapTo(1f)
            offsetYAnim.snapTo(0f)
            scaleAnim.snapTo(1f)
        } else {
            kotlinx.coroutines.coroutineScope {
                launch {
                    alphaAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(260, easing = LinearOutSlowInEasing)
                    )
                }
                launch {
                    offsetYAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
                launch {
                    scaleAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(RailColors.Scrim)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .heightIn(max = (maxHeight - 64.dp))
                .graphicsLayer {
                    alpha = alphaAnim.value
                    scaleX = scaleAnim.value
                    scaleY = scaleAnim.value
                    translationY = offsetYAnim.value
                }
        ) {
                val cardScrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                        .verticalScroll(cardScrollState),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(56.dp),
                            shape = CircleShape,
                            color = if (completed) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            }
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_bullet_train),
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(12.dp)
                                    .size(32.dp),
                                tint = if (completed) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                        // 去噪：去掉 dots_orbit 无限动画，保留静态光环
                        val orbitColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)
                        Canvas(modifier = Modifier.size(80.dp)) {
                            val orbitRadius = 36.dp.toPx()
                            val dotRadius = 4.dp.toPx()
                            for (i in 0 until 6) {
                                val rad = Math.toRadians((i * 60f).toDouble())
                                val x = center.x + (orbitRadius * kotlin.math.cos(rad)).toFloat()
                                val y = center.y + (orbitRadius * kotlin.math.sin(rad)).toFloat()
                                drawCircle(color = orbitColor, radius = dotRadius, center = Offset(x, y))
                            }
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (completed) {
                            Text(
                                text = stringResource(R.string.completion_welcome),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                            PlatformStationSign(
                                stationName = endStation,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                            Text(
                                text = city,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.completion_journey_ended),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                            Text(
                                text = endStation,
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = startStation,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = endStation,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                thickness = 0.5.dp
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val formattedDuration = if (duration >= 60) {
                                    val h = duration / 60
                                    val m = duration % 60
                                    if (m > 0) stringResource(R.string.selection_duration_hours_mins, h, m) else stringResource(R.string.selection_duration_hours, h)
                                } else {
                                    stringResource(R.string.selection_duration_minutes, duration)
                                }

                                InfoItem(
                                    label = stringResource(R.string.completion_duration_label),
                                    value = formattedDuration
                                )
                                InfoItem(
                                    label = stringResource(R.string.completion_type_label),
                                    value = focusType?.displayName ?: stringResource(R.string.completion_type_default),
                                    icon = focusType?.icon
                                )
                                InfoItem(
                                    label = stringResource(R.string.completion_delay_label),
                                    value = if (delayMinutes > 0) {
                                        stringResource(R.string.completion_delayed, delayMinutes)
                                    } else {
                                        stringResource(R.string.completion_on_time)
                                    }
                                )
                            }
                        }
                    }
                        if (completed) {
                            val arrivalStampScale = remember { Animatable(if (reduceMotion) 1f else 1.55f) }
                            LaunchedEffect(reduceMotion) {
                                if (reduceMotion) {
                                    arrivalStampScale.snapTo(1f)
                                } else {
                                    arrivalStampScale.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = 0.58f,
                                            stiffness = Spring.StiffnessMedium
                                        ),
                                    )
                                }
                            }
                            val isDelayed = delayMinutes > 0
                            val stampColor = if (isDelayed) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                            val stampText = if (isDelayed) {
                                stringResource(R.string.completion_stamp_delayed)
                            } else {
                                stringResource(R.string.completion_stamp_arrived)
                            }
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 10.dp, y = (-10).dp)
                                    .graphicsLayer {
                                        scaleX = arrivalStampScale.value
                                        scaleY = arrivalStampScale.value
                                        rotationZ = -12f
                                    },
                                shape = RoundedCornerShape(8.dp),
                                color = androidx.compose.ui.graphics.Color.Transparent,
                                border = BorderStroke(2.dp, stampColor),
                            ) {
                                Text(
                                    text = stampText,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Black,
                                    color = stampColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        } else {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 10.dp, y = (-10).dp)
                                    .graphicsLayer { rotationZ = -12f },
                                shape = RoundedCornerShape(8.dp),
                                color = androidx.compose.ui.graphics.Color.Transparent,
                                border = BorderStroke(2.dp, MaterialTheme.colorScheme.error),
                            ) {
                                Text(
                                    text = stringResource(R.string.completion_not_completed),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // 那年今日 / 车站旧忆：再次抵达时，直接展示当年/上次的手账内容
                    if (completed && memoryRecall != null) {
                        MemoryRecallCard(
                            recall = memoryRecall,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (completed && stationFact != null) {
                        val categoryIcon = when (stationFact.category) {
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

                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(36.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = categoryIcon,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stationFact.category,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Black
                                    )
                                    Text(
                                        text = stationFact.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        lineHeight = 20.sp
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (completed) {
                            if (hasJournal) {
                                val sealedSource = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = { onWriteJournal?.invoke() },
                                    interactionSource = sealedSource,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .pressScale(sealedSource),
                                    shape = RoundedCornerShape(25.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Done,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.completion_journal_sealed),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                val journalBtnSource = remember { MutableInteractionSource() }
                                Button(
                                    onClick = { onWriteJournal?.invoke() },
                                    interactionSource = journalBtnSource,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .pressScale(journalBtnSource),
                                    shape = RoundedCornerShape(27.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(if (memoryRecall != null) R.string.completion_write_new_journal else R.string.completion_write_journal),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }

                        if (completed) {
                            val finishSource = remember { MutableInteractionSource() }
                            FilledTonalButton(
                                onClick = onBackHome,
                                interactionSource = finishSource,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .pressScale(finishSource),
                                shape = RoundedCornerShape(26.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.completion_finish),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        } else {
                            val backHomeSource = remember { MutableInteractionSource() }
                            Button(
                                onClick = onBackHome,
                                interactionSource = backHomeSource,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .pressScale(backHomeSource),
                                shape = RoundedCornerShape(28.dp),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.completion_back_home),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }
}

@Composable
fun InfoItem(
    label: String,
    value: String,
    icon: ImageVector? = null
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * 经典中国铁路站台站名牌 (国铁蓝底白字)
 */
@Composable
fun PlatformStationSign(
    stationName: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF103A70), // 经典国铁站牌钴蓝
        border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
        shadowElevation = 3.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "◀",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.65f)
            )
            Text(
                text = stationName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = Color.White,
                letterSpacing = 2.sp
            )
            Text(
                text = "▶",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.65f)
            )
        }
    }
}
