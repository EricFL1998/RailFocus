package com.hsr.railfocus.ui.history.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.ui.history.TrainTicketModel
import com.hsr.railfocus.ui.history.TrainSeries
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.theme.RailColors
import com.hsr.railfocus.ui.theme.RailFocusTheme

private val TicketDashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
private val TicketBadgeShape = RoundedCornerShape(12.dp)
private val TicketStampShape = RoundedCornerShape(10.dp)

/**
 * 极简飞行日志/卡包风格火车票
 */
@Composable
fun TrainTicketCard(
    ticket: TrainTicketModel,
    modifier: Modifier = Modifier,
    forceDarkTheme: Boolean? = null,
    isPunched: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    detailsModifier: Modifier = Modifier,
    pocketInset: Dp = 0.dp,
    animateRevealFields: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    // 平时滚动/展开不分配 GraphicsLayer；仅长按触发分享时临时创建并录制单帧后立即释放
    var shareRequested by remember { mutableStateOf(false) }
    val captureModifier = if (shareRequested) {
        val captureLayer = rememberGraphicsLayer()
        val ready = remember { CompletableDeferred<Unit>() }
        LaunchedEffect(ready) {
            withTimeoutOrNull(1_000L) { ready.await() }
            shareTicket(context, captureLayer, ticket)
            shareRequested = false
        }
        Modifier.drawWithContent {
            if (!ready.isCompleted) {
                captureLayer.record { this@drawWithContent.drawContent() }
                drawLayer(captureLayer)
                ready.complete(Unit)
            } else {
                drawContent()
            }
        }
    } else {
        Modifier
    }
    val interactions = captureModifier.combinedClickable(
        interactionSource = interactionSource,
        indication = null,
        onClick = { onClick?.invoke() },
        onLongClick = {
            if (ticket.isCompleted && !shareRequested) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                shareRequested = true
            }
        }
    )
    TrainTicketFace(
        ticket = ticket,
        modifier = modifier,
        forceDarkTheme = forceDarkTheme,
        isPunched = isPunched,
        interactions = interactions,
        detailsModifier = detailsModifier,
        pocketInset = pocketInset,
        animateRevealFields = animateRevealFields,
    )
}

// 后排只排版实际露出的票头，共用票面材质、会员边框与状态，不创建分享图层或点击区域。
@Composable
internal fun TrainTicketHeader(ticket: TrainTicketModel, modifier: Modifier = Modifier) {
    TrainTicketFace(ticket, modifier, isPunched = false, headerOnly = true)
}

@Composable
private fun TrainTicketFace(
    ticket: TrainTicketModel,
    modifier: Modifier,
    isPunched: Boolean,
    forceDarkTheme: Boolean? = null,
    interactions: Modifier = Modifier,
    detailsModifier: Modifier = Modifier,
    pocketInset: Dp = 0.dp,
    headerOnly: Boolean = false,
    animateRevealFields: Boolean = false,
) {

    // 自动适配深色模式（根据主题背景明度），也可通过 forceDarkTheme 显式指定
    val isDark = forceDarkTheme ?: (MaterialTheme.colorScheme.surface.luminance() < 0.5f)

    val statusPending = stringResource(R.string.ticket_status_pending_checkin)
    val statusCheckedIn = stringResource(R.string.ticket_status_checked_in)

    val displayStatus = ticket.completionStatus.ifBlank {
        if (ticket.isCompleted) stringResource(R.string.history_status_completed)
        else stringResource(R.string.history_status_cancelled)
    }

    val statusColor = when (displayStatus) {
        statusPending -> if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
        statusCheckedIn -> if (isDark) Color(0xFF81C784) else Color(0xFF388E3C)
        else -> if (isDark) {
            if (ticket.isCompleted) Color(0xFF81C784) else Color(0xFFEF5350)
        } else {
            if (ticket.isCompleted) Color(0xFF4CAF50) else Color(0xFFF44336)
        }
    }

    // 依据不同车型（C/D/G/动卧）定制票面质感与边框，并在深色模式下保持低饱和舒适度
    val (containerColor, baseBorder, seriesBadgeBg, seriesBadgeColor, seriesLabel) = when (ticket.trainSeries) {
        TrainSeries.C_SERIES -> {
            if (isDark) {
                tuple5(Color(0xFF13201B), BorderStroke(1.dp, Color(0xFF233830)), Color(0xFF004D40).copy(alpha = 0.45f), Color(0xFF80CBC4), stringResource(R.string.train_series_intercity))
            } else {
                tuple5(Color(0xFFFBFDFB), BorderStroke(1.dp, Color(0xFFE0F2F1)), Color(0xFFE0F2F1), Color(0xFF00796B), stringResource(R.string.train_series_intercity))
            }
        }
        TrainSeries.D_SERIES -> {
            if (isDark) {
                tuple5(Color(0xFF131D28), BorderStroke(1.dp, Color(0xFF223547)), Color(0xFF0D47A1).copy(alpha = 0.45f), Color(0xFF90CAF9), stringResource(R.string.train_series_harmony))
            } else {
                tuple5(Color(0xFFF9FBFE), BorderStroke(1.dp, Color(0xFFE3F2FD)), Color(0xFFE3F2FD), Color(0xFF1976D2), stringResource(R.string.train_series_harmony))
            }
        }
        TrainSeries.G_SERIES -> {
            if (isDark) {
                tuple5(Color(0xFF211A14), BorderStroke(1.dp, Color(0xFF3D2F22)), Color(0xFF5D4037).copy(alpha = 0.5f), Color(0xFFFFD54F), stringResource(R.string.train_series_fuxing))
            } else {
                tuple5(Color(0xFFFFFDF8), BorderStroke(1.dp, Color(0xFFE6E2D9)), Color(0xFFFFF8E1), Color(0xFFC67D00), stringResource(R.string.train_series_fuxing))
            }
        }
        TrainSeries.SLEEPER -> {
            if (isDark) {
                tuple5(Color(0xFF0C101D), BorderStroke(1.dp, Color(0xFF222D4A)), Color(0xFF1E284E), Color(0xFF9FA8DA), stringResource(R.string.train_series_sleeper))
            } else {
                tuple5(Color(0xFF131A30), BorderStroke(1.dp, Color(0xFF2D3B62)), Color(0xFF232F55), Color(0xFFBAC7FF), stringResource(R.string.train_series_sleeper))
            }
        }
    }

    // 完成该次旅程时所拥有的常客会员等级为车票赋予专属新样式
    val cardBorder = when (ticket.memberTierName) {
        "SILVER" -> BorderStroke(1.5.dp, if (isDark) Color(0xFFCBD5E0) else Color(0xFF94A3B8))
        "GOLD" -> BorderStroke(2.dp, if (isDark) Color(0xFFF6E05E) else Color(0xFFD97706))
        "PLATINUM" -> BorderStroke(2.dp, if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7))
        "DIAMOND" -> BorderStroke(2.5.dp, if (isDark) Color(0xFFA78BFA) else Color(0xFF7C3AED))
        else -> baseBorder
    }
    val cardElevation = if (isDark) 3.dp else 2.dp
    val ticketShape = remember(isPunched, pocketInset) {
        TrainTicketShape(isPunched = isPunched, pocketInset = pocketInset)
    }

    val isSleeper = ticket.trainSeries == TrainSeries.SLEEPER
    val primaryTextColor = if (isDark || isSleeper) Color(0xFFF1F5F2) else Color.Black
    val secondaryTextColor = if (isDark || isSleeper) Color(0xFF9EABA2) else Color.Gray
    val labelTextColor = if (isDark || isSleeper) Color(0xFF88988E) else Color.LightGray
    val trackLineColor = if (isDark || isSleeper) Color(0xFF384A5D) else Color.LightGray
    val dividerColor = if (isDark || isSleeper) Color(0xFF25314D) else Color(0xFFEEEEEE)
    val trainIconTint = if (isDark) {
        if (ticket.isCompleted) seriesBadgeColor else Color(0xFF88988E)
    } else {
        seriesBadgeColor.copy(alpha = 0.7f)
    }

    val seatClassContainer = if (isDark) {
        Color(0xFF1B5E20).copy(alpha = 0.45f)
    } else {
        RailColors.Primary.copy(alpha = 0.1f)
    }
    val seatClassTextColor = if (isDark) Color(0xFF81C784) else RailColors.Primary

    val seatInfoContainer = if (isDark) Color(0xFF253328) else MaterialTheme.colorScheme.surfaceVariant
    val seatInfoTextColor = if (isDark) Color(0xFFD4DDD6) else MaterialTheme.colorScheme.onSurfaceVariant

    val arrivalTextColor = if (ticket.isCompleted || ticket.isMysteryDestination) {
        primaryTextColor
    } else {
        if (isDark) Color(0xFF5A6960) else Color.LightGray
    }

    val shareButtonBg = if (isDark) Color(0xFF253328) else Color(0xFFF5F5F5)
    val shareButtonTint = if (isDark) Color(0xFFD4DDD6) else Color.DarkGray

    val pageBgColor = if (ticket.completionStatus == statusPending || ticket.completionStatus == statusCheckedIn) Color(0xFF0B111A) else MaterialTheme.colorScheme.background

    Box(modifier = modifier) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .then(interactions),
            shape = ticketShape,
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = cardBorder,
            elevation = CardDefaults.cardElevation(defaultElevation = cardElevation),
        ) {
            // 将票面内部（纸纹/星空/渐变/虚线/印章/文字）缓存为独立 GPU 纹理；
            // Card 投影与边框留在外层避免裁切，展开后滑动仅做纹理平移。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
            ) {
                Spacer(
                    modifier = Modifier
                        .matchParentSize()
                        .drawWithCache {
                            val grainPoints = if (!isDark && !isSleeper) {
                                val paperRandom = java.util.Random(ticket.record.id.hashCode().toLong())
                                List(52) {
                                    Offset(
                                        paperRandom.nextFloat() * size.width,
                                        paperRandom.nextFloat() * size.height,
                                    )
                                }
                            } else emptyList()
                            val grainColor = Color(
                                if (ticket.trainSeries == TrainSeries.G_SERIES) 0xFF8D6E63 else 0xFF64748B,
                            ).copy(alpha = 0.022f)
                            val grainRadius = 0.55.dp.toPx()

                            val stars = if (isSleeper) {
                                val random = java.util.Random(ticket.record.id.hashCode().toLong())
                                List(38) { i ->
                                    val x = random.nextFloat() * size.width
                                    val y = random.nextFloat() * size.height
                                    val r = 0.8f + random.nextFloat() * 1.5f
                                    val alpha = 0.25f + random.nextFloat() * 0.65f
                                    val color = if (i % 5 == 0) Color(0xFFFFE082).copy(alpha = alpha) else Color(0xFFE8EAF6).copy(alpha = alpha)
                                    Triple(Offset(x, y), r, color)
                                }
                            } else emptyList()
                            val sleeperAuroraCenter = Offset(size.width * 0.85f, size.height * 0.15f)
                            val sleeperAuroraRadius = (size.width * 0.6f).coerceAtLeast(1f)
                            val sleeperAuroraBrush = if (isSleeper) {
                                Brush.radialGradient(
                                    colors = listOf(Color(0xFF3F51B5).copy(alpha = 0.18f), Color.Transparent),
                                    center = sleeperAuroraCenter,
                                    radius = sleeperAuroraRadius,
                                )
                            } else null

                            val tierLinearBrush = when (ticket.memberTierName) {
                                "GOLD" -> Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFFF59E0B).copy(alpha = if (isDark) 0.18f else 0.14f),
                                        Color.Transparent,
                                        Color(0xFFD97706).copy(alpha = if (isDark) 0.12f else 0.08f),
                                    ),
                                    start = Offset.Zero,
                                    end = Offset(size.width, size.height),
                                )
                                "PLATINUM" -> Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF0284C7).copy(alpha = if (isDark) 0.22f else 0.16f),
                                        Color(0xFF38BDF8).copy(alpha = if (isDark) 0.14f else 0.09f),
                                        Color.Transparent,
                                        Color(0xFF0EA5E9).copy(alpha = if (isDark) 0.16f else 0.12f),
                                    ),
                                    start = Offset(0f, size.height),
                                    end = Offset(size.width, 0f),
                                )
                                "DIAMOND" -> Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF7C3AED).copy(alpha = if (isDark) 0.26f else 0.18f),
                                        Color(0xFF2563EB).copy(alpha = if (isDark) 0.18f else 0.12f),
                                        Color.Transparent,
                                    ),
                                    start = Offset.Zero,
                                    end = Offset(size.width, size.height),
                                )
                                else -> null
                            }

                            val tierGlowCenter = when (ticket.memberTierName) {
                                "SILVER" -> Offset(size.width * 0.9f, 0f)
                                "GOLD" -> Offset(size.width * 0.85f, 20f)
                                "PLATINUM" -> Offset(size.width * 0.88f, 20f)
                                "DIAMOND" -> Offset(size.width * 0.85f, 20f)
                                else -> Offset.Zero
                            }
                            val tierGlowRadius = when (ticket.memberTierName) {
                                "SILVER", "PLATINUM" -> (size.width * 0.55f).coerceAtLeast(1f)
                                "GOLD" -> (size.width * 0.5f).coerceAtLeast(1f)
                                "DIAMOND" -> (size.width * 0.6f).coerceAtLeast(1f)
                                else -> 1f
                            }
                            val tierGlowBrush = when (ticket.memberTierName) {
                                "SILVER" -> Brush.radialGradient(
                                    colors = listOf(Color(0xFFCBD5E0).copy(alpha = if (isDark) 0.22f else 0.35f), Color.Transparent),
                                    center = tierGlowCenter,
                                    radius = tierGlowRadius,
                                )
                                "GOLD" -> Brush.radialGradient(
                                    colors = listOf(Color(0xFFFBBF24).copy(alpha = if (isDark) 0.28f else 0.2f), Color.Transparent),
                                    center = tierGlowCenter,
                                    radius = tierGlowRadius,
                                )
                                "PLATINUM" -> Brush.radialGradient(
                                    colors = listOf(Color(0xFF38BDF8).copy(alpha = if (isDark) 0.3f else 0.22f), Color.Transparent),
                                    center = tierGlowCenter,
                                    radius = tierGlowRadius,
                                )
                                "DIAMOND" -> Brush.radialGradient(
                                    colors = listOf(Color(0xFFA78BFA).copy(alpha = if (isDark) 0.35f else 0.25f), Color.Transparent),
                                    center = tierGlowCenter,
                                    radius = tierGlowRadius,
                                )
                                else -> null
                            }

                            onDrawBehind {
                                for (pt in grainPoints) {
                                    drawCircle(color = grainColor, radius = grainRadius, center = pt)
                                }
                                for ((pt, r, color) in stars) {
                                    drawCircle(color = color, radius = r, center = pt)
                                }
                                sleeperAuroraBrush?.let {
                                    drawCircle(brush = it, radius = sleeperAuroraRadius, center = sleeperAuroraCenter)
                                }
                                tierLinearBrush?.let { drawRect(brush = it) }
                                tierGlowBrush?.let {
                                    drawCircle(brush = it, radius = tierGlowRadius, center = tierGlowCenter)
                                }
                            }
                        },
                )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .padding(bottom = pocketInset),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = ticket.ticketDate,
                    style = MaterialTheme.typography.labelMedium,
                    color = secondaryTextColor,
                )
                Text(
                    text = displayStatus,
                    style = MaterialTheme.typography.labelLarge,
                    color = statusColor,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (headerOnly) {
                // 下沿藏在前一张票的圆角后面。
                Spacer(Modifier.height(40.dp))
                return@Column
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 中间：车站、线路与图标
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // 左侧车站
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    BasicText(
                        text = ticket.record.startStation.name,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            color = primaryTextColor,
                            fontWeight = FontWeight.Black,
                        ),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(12.sp, 32.sp, 2.sp),
                    )
                    Text(
                        text = ticket.record.startStation.city,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor
                    )
                }

                // 中间虚线 + 图标 + 时长（自适应剩余宽度）
                Column(
                    modifier = Modifier
                        .weight(0.88f)
                        .padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Canvas(modifier = Modifier.weight(1f).height(1.dp)) {
                            drawLine(
                                color = trackLineColor,
                                start = Offset.Zero,
                                end = Offset(size.width, 0f),
                                pathEffect = TicketDashEffect
                            )
                        }
                        BulletTrainIcon(
                            contentDescription = null,
                            size = 18.dp,
                            tint = trainIconTint,
                        )
                        Canvas(modifier = Modifier.weight(1f).height(1.dp)) {
                            drawLine(
                                color = trackLineColor,
                                start = Offset.Zero,
                                end = Offset(size.width, 0f),
                                pathEffect = TicketDashEffect
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                    }
                   Row(
                       verticalAlignment = Alignment.CenterVertically,
                       horizontalArrangement = Arrangement.spacedBy(4.dp),
                       modifier = Modifier.padding(top = 2.dp)
                   ) {
                       if (animateRevealFields) {
                           AnimatedContent(
                               targetState = ticket.trainNumber,
                               transitionSpec = {
                                   (slideInVertically(tween(340, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(260))) togetherWith
                                       (slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { -it / 2 } + fadeOut(tween(180)))
                               },
                               label = "ticket_reveal_train_number",
                           ) { number ->
                               Text(
                                   text = number,
                                   style = MaterialTheme.typography.labelSmall,
                                   fontWeight = FontWeight.Bold,
                                   color = primaryTextColor
                               )
                           }
                       } else {
                           Text(
                               text = ticket.trainNumber,
                               style = MaterialTheme.typography.labelSmall,
                               fontWeight = FontWeight.Bold,
                               color = primaryTextColor
                           )
                       }
                   }
                }

                // 右侧车站
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    if (animateRevealFields) {
                        AnimatedContent(
                            targetState = ticket.record.endStation.name to ticket.record.endStation.city,
                            transitionSpec = {
                                (slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(320))) togetherWith
                                    (slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { -it / 2 } + fadeOut(tween(180)))
                            },
                            label = "ticket_reveal_destination",
                        ) { (stationName, stationCity) ->
                            Column(horizontalAlignment = Alignment.End) {
                                BasicText(
                                    text = stationName,
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        color = primaryTextColor,
                                        fontWeight = FontWeight.Black,
                                    ),
                                    maxLines = 1,
                                    autoSize = TextAutoSize.StepBased(12.sp, 32.sp, 2.sp),
                                )
                                Text(
                                    text = stationCity,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = secondaryTextColor
                                )
                            }
                        }
                    } else {
                        BasicText(
                            text = ticket.record.endStation.name,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                color = primaryTextColor,
                                fontWeight = FontWeight.Black,
                            ),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(12.sp, 32.sp, 2.sp),
                        )
                        Text(
                            text = ticket.record.endStation.city,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryTextColor
                        )
                    }
                }
            }

            // 车型标签 / 专注类型 / 座位信息（用轻量 Text+background 取代多层 Surface，大幅降低列表滚动组合耗时）
            FlowRow(
                modifier = detailsModifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = seriesLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = seriesBadgeColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(seriesBadgeBg, TicketBadgeShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
                Text(
                    text = ticket.seatClass,
                    style = MaterialTheme.typography.labelSmall,
                    color = seatClassTextColor,
                    modifier = Modifier
                        .background(seatClassContainer, TicketBadgeShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
                Text(
                    text = ticket.seatInfo,
                    style = MaterialTheme.typography.labelSmall,
                    color = seatInfoTextColor,
                    modifier = Modifier
                        .background(seatInfoContainer, TicketBadgeShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
                if (ticket.delayMinutes > 0) {
                    Text(
                        text = stringResource(R.string.history_status_delayed, ticket.delayMinutes),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDark) Color(0xFFEF5350) else Color(0xFFD32F2F),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background((if (isDark) Color(0xFFEF5350) else Color(0xFFF44336)).copy(alpha = 0.15f), TicketBadgeShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                } else if (ticket.isCompleted && ticket.completionStatus != statusCheckedIn && ticket.completionStatus != statusPending) {
                    Text(
                        text = stringResource(R.string.history_status_on_time),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDark) Color(0xFF81C784) else Color(0xFF388E3C),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background((if (isDark) Color(0xFF81C784) else Color(0xFF4CAF50)).copy(alpha = 0.15f), TicketBadgeShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            val showStamp = ticket.completionStatus != statusPending && ticket.completionStatus != statusCheckedIn
            // Keep the stamp in its own row so it cannot cover the arrival time.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (showStamp) 6.dp else 20.dp),
                contentAlignment = Alignment.Center
            ) {
                DashedDivider(
                    color = dividerColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )
                if (showStamp) {
                    JourneyStatusStamp(
                        ticket = ticket,
                        isDark = isDark,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .graphicsLayer { rotationZ = -10f },
                    )
                }
            }

            // 底部：详细时间与距离
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    Text(stringResource(R.string.history_departure), style = MaterialTheme.typography.labelSmall, color = labelTextColor)
                    Text(ticket.departureTime, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = primaryTextColor)
                }

                val distanceText = ticket.distanceOverride
                    ?: ("${ticket.record.path.totalDistanceKm.toInt()} " + stringResource(R.string.history_unit_km))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.history_distance), style = MaterialTheme.typography.labelSmall, color = labelTextColor)
                    if (animateRevealFields) {
                        AnimatedContent(
                            targetState = distanceText,
                            transitionSpec = {
                                (slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(280))) togetherWith
                                    (slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { -it / 2 } + fadeOut(tween(180)))
                            },
                            label = "ticket_reveal_distance",
                        ) { text ->
                            Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = primaryTextColor)
                        }
                    } else {
                        Text(distanceText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = primaryTextColor)
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.history_arrival), style = MaterialTheme.typography.labelSmall, color = labelTextColor)
                    if (animateRevealFields) {
                        AnimatedContent(
                            targetState = ticket.arrivalTime,
                            transitionSpec = {
                                (slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(320))) togetherWith
                                    (slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { -it / 2 } + fadeOut(tween(180)))
                            },
                            label = "ticket_reveal_arrival",
                        ) { time ->
                            Text(
                                time,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = arrivalTextColor
                            )
                        }
                    } else {
                        Text(
                            ticket.arrivalTime,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = arrivalTextColor
                        )
                    }
                }
            }
        }

        }
        }


    }
}

/**
 * 旅程结束后的票面印章，正点或晚点信息由座席旁的标签展示。
 */
@Composable
private fun JourneyStatusStamp(
    ticket: TrainTicketModel,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val isCompleted = ticket.isCompleted
    val stampColor = if (isCompleted) {
        if (isDark) Color(0xFFEF5350).copy(alpha = 0.82f) else Color(0xFFD32F2F).copy(alpha = 0.85f)
    } else {
        if (isDark) Color(0xFF90A4AE).copy(alpha = 0.7f) else Color(0xFF78909C).copy(alpha = 0.75f)
    }
    val titleText = if (isCompleted) "中国铁路" else "客票作废"
    val mainText = if (isCompleted) stringResource(R.string.history_status_completed) else "已终止"
    val subText = if (isCompleted) ticket.focusState else "未达成"

    Column(
        modifier = modifier
            .border(1.5.dp, stampColor, TicketStampShape)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = titleText,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
            color = stampColor,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Text(
            text = mainText,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 14.sp),
            color = stampColor,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp
        )
        Text(
            text = subText,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp, lineHeight = 9.sp),
            color = stampColor,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * 将车票渲染为 PNG 后通过系统分享面板发出
 */
private suspend fun shareTicket(
    context: android.content.Context,
    layer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    ticket: TrainTicketModel,
) {
    runCatching {
        val bitmap = withContext(Dispatchers.Default) {
            layer.toImageBitmap().asAndroidBitmap()
        }
        val file = withContext(Dispatchers.IO) {
            val dir = java.io.File(context.cacheDir, "tickets").apply { mkdirs() }
            val outFile = java.io.File(dir, "ticket_" + ticket.record.id + ".png")
            java.io.FileOutputStream(outFile).use { out ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
            outFile
        }
        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file,
        )
        val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(android.content.Intent.createChooser(sendIntent, null))
    }
}

@Composable
private fun DashedDivider(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFEEEEEE),
) {
    Canvas(modifier = modifier.height(1.dp)) {
        drawLine(
            color = color,
            start = Offset.Zero,
            end = Offset(size.width, 0f),
            pathEffect = TicketDashEffect,
            strokeWidth = 2f
        )
    }
}

class TrainTicketShape(
    val notchSize: Dp = 10.dp,
    val cornerRadius: Dp = 24.dp,
    val isPunched: Boolean = true,
    val pocketInset: Dp = 0.dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val notchRadius = with(density) { notchSize.toPx() }
        val corner = with(density) { cornerRadius.toPx() }
        val width = size.width
        val height = size.height
        val notchY = height - with(density) { (50.dp + pocketInset).toPx() }

        val path = Path().apply {
            moveTo(corner, 0f)
            lineTo(width - corner, 0f)
            quadraticTo(width, 0f, width, corner)
            if (isPunched) {
                lineTo(width, notchY - notchRadius)
                arcTo(
                    rect = Rect(
                        left = width - notchRadius,
                        top = notchY - notchRadius,
                        right = width + notchRadius,
                        bottom = notchY + notchRadius,
                    ),
                    startAngleDegrees = -90f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false,
                )
            }
            lineTo(width, height - corner)
            quadraticTo(width, height, width - corner, height)
            lineTo(corner, height)
            quadraticTo(0f, height, 0f, height - corner)
            if (isPunched) {
                lineTo(0f, notchY + notchRadius)
                arcTo(
                    rect = Rect(
                        left = -notchRadius,
                        top = notchY - notchRadius,
                        right = notchRadius,
                        bottom = notchY + notchRadius,
                    ),
                    startAngleDegrees = 90f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false,
                )
            }
            lineTo(0f, corner)
            quadraticTo(0f, 0f, corner, 0f)
            close()
        }
        return Outline.Generic(path)
    }
}

private val PreviewSampleTicket = TrainTicketModel(
    record = JourneyRecord(
        id = "preview-id",
        startStation = Station.DEFAULT.copy(name = "南京南"),
        endStation = Station.DEFAULT.copy(name = "北京南"),
        plannedDurationMin = 120,
        actualDurationMin = 118,
        path = PathResult(
            path = listOf(Station.DEFAULT, Station.DEFAULT),
            totalDurationMin = 120,
            totalDistanceKm = 1024.0,
            edges = emptyList()
        ),
        createdAt = System.currentTimeMillis(),
        completedAt = System.currentTimeMillis()
    ),
    ticketDate = "2026年7月3日",
    departureTime = "10:25",
    arrivalTime = "12:25",
    trainNumber = "G124",
    seatInfo = "11车13A号",
    seatClass = "二等座",
    focusMinutes = 118,
    plannedMinutes = 30,
    stationCount = 2,
    isCompleted = true,
    completionStatus = "已完成",
    focusState = "专注达成",
    delayMinutes = 0
)

@Preview(name = "Light Mode Ticket", showBackground = true, backgroundColor = 0xFFF5F5F5)
@Composable
private fun TrainTicketCardLightPreview() {
    RailFocusTheme(darkTheme = false) {
        Box(modifier = Modifier.padding(16.dp)) {
            TrainTicketCard(ticket = PreviewSampleTicket)
        }
    }
}

@Preview(name = "Dark Mode Ticket", showBackground = true, backgroundColor = 0xFF0D130F)
@Composable
private fun TrainTicketCardDarkPreview() {
    RailFocusTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(16.dp)) {
            TrainTicketCard(ticket = PreviewSampleTicket)
        }
    }
}

private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
private fun <A, B, C, D, E> tuple5(a: A, b: B, c: C, d: D, e: E) = Tuple5(a, b, c, d, e)
