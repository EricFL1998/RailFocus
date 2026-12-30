package com.hsr.railfocus.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.hsr.railfocus.ui.theme.RailSmoothShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.domain.model.JourneyCompanions
import com.hsr.railfocus.domain.model.JourneyJournal
import com.hsr.railfocus.domain.model.RecallType
import com.hsr.railfocus.domain.model.StationFact
import com.hsr.railfocus.domain.model.StationMemories
import com.hsr.railfocus.ui.focus.icon
import com.hsr.railfocus.ui.journal.JournalEditDialog
import com.hsr.railfocus.ui.journal.JournalTab
import com.hsr.railfocus.ui.journal.MemoryRecallCard
import com.hsr.railfocus.ui.journal.preloadJournalTextures
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.RailColors
import com.hsr.railfocus.ui.theme.railNumberMotion
import com.hsr.railfocus.ui.theme.railPress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    hasJournalEntries: Boolean = false,
    stationMemories: StationMemories? = null,
    seatNumber: String? = null,
    carriageNumber: String? = null,
    isSavingJournal: Boolean = false,
    onSaveJournal: ((String, List<android.net.Uri>, String?, Int) -> Unit)? = null,
    companions: JourneyCompanions? = null,
    journeyStartMs: Long = 0L,
    onBackHome: () -> Unit,
) {
    val memoryRecall = stationMemories?.recall
    val reduceMotion = LocalReduceMotion.current
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var editing by rememberSaveable(journeyStartMs) { mutableStateOf(false) }
    var tabBounds by remember { mutableStateOf(Rect.Zero) }
    val notebook = remember { Animatable(0f) }
    val scrimAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val cardAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val cardLift = remember { Animatable(if (reduceMotion) 1f else 0f) }

    // 兜底在后台预热手账本皮革与纸纹贴图，确保首次点击手账本零主线程解码卡顿
    LaunchedEffect(completed, onSaveJournal) {
        if (completed && onSaveJournal != null) {
            withContext(Dispatchers.IO) {
                preloadJournalTextures(context)
            }
        }
    }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            scrimAnim.snapTo(1f)
            cardAlpha.snapTo(1f)
            cardLift.snapTo(1f)
        } else {
            // 等首帧完成布局提交后再启动入场编排：遮罩先柔和淡入，卡片错峰弹性升起放大
            withFrameNanos { }
            coroutineScope {
                launch {
                    scrimAnim.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
                }
                launch {
                    delay(70L)
                    launch {
                        cardAlpha.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
                    }
                    launch {
                        cardLift.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.74f, stiffness = 320f),
                        )
                    }
                }
            }
        }
    }

    Box(
        Modifier.fillMaxSize().drawBehind { drawRect(RailColors.Scrim, alpha = scrimAnim.value) },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 448.dp)
                .fillMaxWidth()
                .then(if (editing) Modifier.clearAndSetSemantics {} else Modifier)
                .graphicsLayer {
                    val t = cardLift.value
                    alpha = cardAlpha.value
                    scaleX = 0.88f + 0.12f * t
                    scaleY = scaleX
                    translationY = (1f - t) * 72.dp.toPx()
                },
            color = colors.surfaceContainerLow,
            shape = RailSmoothShape(36.dp),
        ) {
            Column {
                // 长站名、大字体和展开的手账都只滚动正文，底部操作保持可见。
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    val showJournal = completed && onSaveJournal != null
                    Box(Modifier.fillMaxWidth().background(lerp(colors.surface, colors.primaryContainer, 0.46f))) {
                        Column(Modifier.fillMaxWidth()) {
                            ArrivalTitle(startStation, endStation, completed, delayMinutes, showJournal)
                            if (completed) ArrivalLandscape() else Spacer(Modifier.height(20.dp))
                        }
                        if (showJournal) {
                            JournalTab(
                                saved = journal != null,
                                progress = notebook.asState(),
                                onPositioned = { tabBounds = it },
                                onClick = { editing = true },
                                modifier = Modifier.align(Alignment.TopEnd).offset(x = (-17).dp, y = 16.dp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.padding(horizontal = 22.dp).padding(top = 18.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FocusResult(duration, focusType)
                        if (completed) {
                            ArrivalMessage(companions, journeyStartMs)
                            if (memoryRecall != null || stationFact != null) {
                                Column(Modifier.padding(top = 6.dp)) {
                                    if (memoryRecall != null) {
                                        val title = if (memoryRecall.type == RecallType.SAME_DAY_YEARS_AGO) {
                                            R.string.recall_card_title
                                        } else R.string.completion_memory
                                        ArrivalDetail(stringResource(title), Icons.Default.History) {
                                            MemoryRecallCard(memoryRecall)
                                        }
                                    }
                                    if (stationFact != null) {
                                        ArrivalDetail(
                                            stringResource(R.string.completion_city_fact, city.ifBlank { endStation }),
                                            Icons.Outlined.Lightbulb,
                                            collapsible = false,
                                        ) {
                                            Text(
                                                text = stationFact.content,
                                                color = colors.onSurfaceVariant,
                                                style = MaterialTheme.typography.bodyMedium,
                                                lineHeight = 22.sp,
                                                modifier = Modifier.padding(bottom = 8.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val source = remember { MutableInteractionSource() }
                Button(
                    onClick = onBackHome,
                    interactionSource = source,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                        .fillMaxWidth().heightIn(min = 54.dp).railPress(source, CircleShape),
                    shape = CircleShape,
                ) {
                    Text(
                        stringResource(if (completed) R.string.completion_finish else R.string.completion_back_home),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        if (editing && completed && onSaveJournal != null) {
            JournalEditDialog(
                startStation = startStation,
                endStation = endStation,
                seatNumber = seatNumber,
                carriageNumber = carriageNumber,
                journal = journal,
                previousJournals = stationMemories?.previousJournals.orEmpty(),
                hasJournalEntries = hasJournalEntries,
                isSaving = isSavingJournal,
                tabBounds = tabBounds,
                progress = notebook,
                onDismiss = { editing = false },
                onSave = onSaveJournal,
            )
        }
    }
}

@Composable
private fun ArrivalTitle(from: String, to: String, completed: Boolean, delay: Int, hasNotebook: Boolean) {
    val colors = MaterialTheme.colorScheme
    val status = when {
        !completed -> stringResource(R.string.completion_not_completed)
        delay > 0 -> stringResource(R.string.completion_delayed, delay)
        else -> stringResource(R.string.completion_on_time)
    }
    Column(
        Modifier.padding(start = 24.dp, end = if (hasNotebook) 90.dp else 24.dp, top = 24.dp)
            .heightIn(min = if (hasNotebook) 80.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (completed) {
                Icon(
                    if (delay > 0) Icons.Default.Schedule else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = if (delay > 0) colors.tertiary else colors.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                stringResource(R.string.completion_arrival, stringResource(R.string.completion_from, from), status),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
            )
        }
        Text(
            to,
            style = MaterialTheme.typography.headlineLarge.copy(lineHeight = 1.2.em),
            fontWeight = FontWeight.Black,
            color = colors.onSurface,
            autoSize = TextAutoSize.StepBased(minFontSize = 22.sp, maxFontSize = 36.sp, stepSize = 1.sp),
            maxLines = 2,
        )
    }
}

@Composable
private fun FocusResult(minutes: Int, type: FocusType?) {
    val colors = MaterialTheme.colorScheme
    val unitStyle = SpanStyle(fontSize = 0.43.em, fontWeight = FontWeight.SemiBold)
    val hoursLabel = stringResource(R.string.completion_hours)
    val minutesLabel = stringResource(R.string.completion_minutes)
    val duration = buildAnnotatedString {
        if (minutes >= 60) {
            append((minutes / 60).toString())
            withStyle(unitStyle) { append(" $hoursLabel") }
        }
        if (minutes % 60 != 0 || minutes == 0) {
            if (minutes >= 60) append(" ")
            append((minutes % 60).toString())
            withStyle(unitStyle) { append(" $minutesLabel") }
        }
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            duration,
            modifier = Modifier.railNumberMotion(minutes, tapFeedback = true),
            color = colors.primary,
            style = MaterialTheme.typography.displaySmall.copy(lineHeight = 1.18.em),
            fontWeight = FontWeight.ExtraBold,
            autoSize = TextAutoSize.StepBased(26.sp, 40.sp, 1.sp),
        )
        Row(
            Modifier.background(colors.secondaryContainer, RoundedCornerShape(16.dp))
                .padding(horizontal = 13.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (type != null) {
                Icon(type.icon, null, Modifier.size(18.dp), tint = colors.onSecondaryContainer)
            }
            Text(
                type?.displayName ?: stringResource(R.string.completion_type_default),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSecondaryContainer,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun ArrivalMessage(companions: JourneyCompanions?, startedAt: Long) {
    val activeCompanions = companions?.takeIf { it.count > 0 }
    val options = stringArrayResource(
        if (activeCompanions != null) R.array.completion_companions else R.array.completion_greetings,
    )
    // 同一段旅程在打开手账和重组时保持同一句。
    val line = options[(startedAt / 1000L).mod(options.size)]
    Row(
        Modifier.fillMaxWidth().heightIn(min = 30.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (activeCompanions != null) {
            if (activeCompanions.avatarSeeds.isEmpty()) {
                Icon(Icons.Default.Groups, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            } else {
                CompanionAvatars(activeCompanions.avatarSeeds, size = 28.dp)
            }
        }
        Text(
            if (activeCompanions != null) line.format(activeCompanions.count) else line,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ArrivalDetail(
    title: String,
    icon: ImageVector,
    collapsible: Boolean = true,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val toggle = if (collapsible) {
        val label = stringResource(if (expanded) R.string.completion_collapse else R.string.completion_expand)
        val source = remember { MutableInteractionSource() }
        Modifier.semantics { stateDescription = label }
            .railPress(source, RailSmoothShape(16.dp))
            .clickable(interactionSource = source, role = Role.Button, onClickLabel = label) { expanded = !expanded }
    } else Modifier
    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.56f))
    Column(if (collapsible && !LocalReduceMotion.current) Modifier.animateContentSize() else Modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (collapsible) 50.dp else 42.dp).then(toggle),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, null, Modifier.size(20.dp), tint = colors.primary)
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (collapsible) {
                val rotation = animateFloatAsState(
                    targetValue = if (expanded) 180f else 0f,
                    animationSpec = if (LocalReduceMotion.current) snap() else Motion.expressiveSpatial,
                    label = "arrival_chevron",
                )
                Icon(
                    Icons.Default.KeyboardArrowDown, null,
                    Modifier.size(22.dp).graphicsLayer { rotationZ = rotation.value },
                    tint = colors.onSurfaceVariant,
                )
            }
        }
        if (!collapsible || expanded) content()
    }
}
