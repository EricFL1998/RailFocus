package com.hsr.railfocus.ui.history.components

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
private val RearTicketShape = RoundedCornerShape(24.dp)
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
    pocketPreview: Boolean = false,
    pocketCaption: String? = null,
    seatInfoModifier: Modifier = Modifier,
    seatClassModifier: Modifier = Modifier,
    heroSurfaceProgress: Float = 1f,
    heroContentAlpha: Float = 1f,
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
        onLongClickLabel = if (ticket.isCompleted) stringResource(R.string.ticket_share) else null,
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
        isPunched = isPunched && (!pocketPreview || shareRequested),
        routeOnly = pocketPreview && !shareRequested,
        pocketCaption = pocketCaption,
        interactions = interactions,
        detailsModifier = detailsModifier,
        pocketInset = pocketInset,
        seatInfoModifier = seatInfoModifier,
        seatClassModifier = seatClassModifier,
        heroSurfaceProgress = heroSurfaceProgress,
        heroContentAlpha = heroContentAlpha,
    )
}

// 后排只露出票头，和首张车票共用日期、状态、底色与会员边框。
@Composable
internal fun TrainTicketHeader(ticket: TrainTicketModel, modifier: Modifier = Modifier) {
    TrainTicketFace(ticket, modifier, isPunched = false, headerOnly = true)
}

@Composable
private fun TicketHeading(date: String, dateColor: Color, status: String, statusColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = date,
            modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            color = dateColor,
        )
        Text(
            text = status,
            style = MaterialTheme.typography.labelLarge,
            color = statusColor,
            fontWeight = FontWeight.Bold,
        )
    }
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
    routeOnly: Boolean = false,
    pocketCaption: String? = null,
    seatInfoModifier: Modifier = Modifier,
    seatClassModifier: Modifier = Modifier,
    heroSurfaceProgress: Float = 1f,
    heroContentAlpha: Float = 1f,
) {

    // 自动适配深色模式（根据主题背景明度），也可通过 forceDarkTheme 显式指定
    val isDark = forceDarkTheme ?: (MaterialTheme.colorScheme.surface.luminance() < 0.5f)

    val statusPending = stringResource(R.string.ticket_status_pending_checkin)
    val statusCheckedIn = stringResource(R.string.ticket_status_checked_in)

    val displayStatus = ticket.completionStatus.ifBlank {
        if (ticket.isCompleted) stringResource(R.string.history_status_completed)
        else stringResource(R.string.history_status_cancelled)
    }

    val isSleeper = ticket.trainSeries == TrainSeries.SLEEPER
    val darkPaper = isDark || isSleeper
    val statusColor = when (displayStatus) {
        statusPending -> if (darkPaper) Color(0xFF38BDF8) else Color(0xFF026EAA)
        statusCheckedIn -> if (darkPaper) Color(0xFF81C784) else Color(0xFF2E7039)
        else -> if (darkPaper) {
            if (ticket.isCompleted) Color(0xFF81C784) else Color(0xFFFF8981)
        } else {
            if (ticket.isCompleted) Color(0xFF2E7039) else Color(0xFFC62828)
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
        "SILVER" -> BorderStroke(1.dp, if (isDark) Color(0xFFCBD5E0) else Color(0xFF94A3B8))
        "GOLD" -> BorderStroke(1.dp, if (isDark) Color(0xFFF6E05E) else Color(0xFFD97706))
        "PLATINUM" -> BorderStroke(1.dp, if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7))
        "DIAMOND" -> BorderStroke(1.dp, if (isDark) Color(0xFFA78BFA) else Color(0xFF7C3AED))
        else -> baseBorder
    }
    val secondaryTextColor = if (darkPaper) Color(0xFFB1BFB7) else Color(0xFF536159)
    if (headerOnly) {
        // 后排下沿藏在前票后面，直接画圆角纸边，省去每张票独立的纹理图层和投影。
        Box(
            modifier
                .background(containerColor, RearTicketShape)
                .border(cardBorder, RearTicketShape)
                .padding(start = 24.dp, top = 20.dp, end = 24.dp, bottom = 60.dp),
        ) {
            TicketHeading(ticket.ticketDate, secondaryTextColor, displayStatus, statusColor)
        }
        return
    }

    val cardElevation = if (ticket.completionStatus == statusPending || ticket.completionStatus == statusCheckedIn) 1.dp else 0.dp
    val morphProgress = heroSurfaceProgress.coerceIn(0f, 1f)
    val movingPaperColor = if (morphProgress >= 1f) containerColor else lerp(
        MaterialTheme.colorScheme.surfaceContainerLow, containerColor, morphProgress,
    )
    val ticketShape = remember(isPunched, pocketInset, morphProgress) {
        TrainTicketShape(
            cornerRadius = (36f - 12f * morphProgress).dp,
            bottomCornerRadius = (24f * morphProgress).dp,
            isPunched = isPunched, pocketInset = pocketInset,
        )
    }

    val primaryTextColor = if (darkPaper) Color(0xFFF1F5F2) else Color.Black
    val labelTextColor = if (darkPaper) Color(0xFFA2B2A8) else Color(0xFF616D65)
    val trackLineColor = if (darkPaper) Color(0xFF384A5D) else Color.LightGray
    val dividerColor = if (darkPaper) Color(0xFF25314D) else Color(0xFFEEEEEE)
    val trainIconTint = if (darkPaper) {
        if (ticket.isCompleted) seriesBadgeColor else Color(0xFF88988E)
    } else {
        seriesBadgeColor.copy(alpha = 0.7f)
    }

    val seatClassContainer = if (darkPaper) {
        Color(0xFF1B5E20).copy(alpha = 0.45f)
    } else {
        RailColors.Primary.copy(alpha = 0.1f)
    }
    val seatClassTextColor = if (darkPaper) Color(0xFF81C784) else RailColors.Primary

    val seatInfoContainer = if (darkPaper) Color(0xFF253328) else MaterialTheme.colorScheme.surfaceVariant
    val seatInfoTextColor = if (darkPaper) Color(0xFFD4DDD6) else MaterialTheme.colorScheme.onSurfaceVariant

    val arrivalTextColor = if (ticket.isCompleted || ticket.isMysteryDestination) {
        primaryTextColor
    } else {
        secondaryTextColor
    }

    Box(modifier = modifier) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .then(interactions),
            shape = ticketShape,
            colors = CardDefaults.cardColors(containerColor = movingPaperColor),
            border = cardBorder,
            elevation = CardDefaults.cardElevation(defaultElevation = cardElevation),
        ) {
            // 票夹只露出票面上沿，直接绘制可跳过被裁掉的部分。展开后为滑动中的完整车票缓存纹理。
            val paper = Modifier.fillMaxWidth()
            Box(
                modifier = if (routeOnly) paper else paper.graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                },
            ) {
                // Flat real digital paper; the series/tier identity is still
                // represented by its original semantic labels and tonal colors.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .padding(horizontal = if (routeOnly) 14.dp else 24.dp, vertical = if (routeOnly) 14.dp else 20.dp)
                .padding(bottom = pocketInset)
                .graphicsLayer { alpha = heroContentAlpha },
        ) {
            if (routeOnly && pocketCaption != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(ticket.ticketDate, style = MaterialTheme.typography.labelSmall, color = secondaryTextColor,
                        modifier = Modifier.weight(1f))
                    Text(pocketCaption, style = MaterialTheme.typography.labelSmall, color = secondaryTextColor)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(ticket.record.startStation.name, modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium, color = primaryTextColor,
                        fontWeight = FontWeight.Bold, maxLines = 2)
                    Text("→", color = secondaryTextColor, style = MaterialTheme.typography.titleMedium)
                    Text(ticket.record.endStation.name, modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium, color = primaryTextColor,
                        fontWeight = FontWeight.Bold, maxLines = 2)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(ticket.trainNumber, style = MaterialTheme.typography.labelMedium, color = primaryTextColor,
                        fontWeight = FontWeight.SemiBold)
                    Text(displayStatus, style = MaterialTheme.typography.labelMedium, color = statusColor)
                }
                return@Column
            }
            TicketHeading(ticket.ticketDate, secondaryTextColor, displayStatus, statusColor)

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
                       Text(
                           text = ticket.trainNumber,
                           style = MaterialTheme.typography.labelSmall,
                           fontWeight = FontWeight.Bold,
                           color = primaryTextColor
                       )
                   }
                }

                // 右侧车站
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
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

            // 票夹只露出票头和路线。长按分享时才排版下方的座位、印章和行程详情。
            if (routeOnly) {
                if (pocketCaption != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(pocketCaption, modifier = Modifier.align(Alignment.End),
                        style = MaterialTheme.typography.labelMedium, color = secondaryTextColor)
                } else Spacer(Modifier.height(56.dp))
                return@Column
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
                    modifier = seatClassModifier
                        .background(seatClassContainer, TicketBadgeShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
                Text(
                    text = ticket.seatInfo,
                    style = MaterialTheme.typography.labelSmall,
                    color = seatInfoTextColor,
                    modifier = seatInfoModifier
                        .background(seatInfoContainer, TicketBadgeShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
                if (ticket.delayMinutes > 0) {
                    Text(
                        text = stringResource(R.string.history_status_delayed, ticket.delayMinutes),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (darkPaper) Color(0xFFFF8981) else Color(0xFFAD2424),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background((if (darkPaper) Color(0xFFEF5350) else Color(0xFFF44336)).copy(alpha = 0.15f), TicketBadgeShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                } else if (ticket.isCompleted && ticket.completionStatus != statusCheckedIn && ticket.completionStatus != statusPending) {
                    Text(
                        text = stringResource(R.string.history_status_on_time),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (darkPaper) Color(0xFF81C784) else Color(0xFF276335),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background((if (darkPaper) Color(0xFF81C784) else Color(0xFF4CAF50)).copy(alpha = 0.15f), TicketBadgeShape)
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
                        isDark = darkPaper,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }

            // 底部：详细时间与距离
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text(stringResource(R.string.history_departure), style = MaterialTheme.typography.labelSmall, color = labelTextColor)
                    Text(ticket.departureTime, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = primaryTextColor)
                }

                val distanceText = ticket.distanceOverride
                    ?: ("${ticket.record.path.totalDistanceKm.toInt()} " + stringResource(R.string.history_unit_km))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.history_distance), style = MaterialTheme.typography.labelSmall, color = labelTextColor)
                    Text(distanceText, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = primaryTextColor)
                }

                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.history_arrival), style = MaterialTheme.typography.labelSmall, color = labelTextColor)
                    Text(
                        ticket.arrivalTime,
                        textAlign = TextAlign.End,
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
    val ink = if (isCompleted) {
        if (isDark) Color(0xFF9BD9AE) else Color(0xFF235F3B)
    } else {
        if (isDark) Color(0xFFF3AAA3) else Color(0xFFA33830)
    }
    // Heading already identifies completion/cancellation. Keep only the actual
    // focus outcome here, in a compact digital status rather than a fake seal.
    val outcome = if (isCompleted) ticket.focusState else "未达成"
    if (outcome.isBlank()) return
    Text(outcome, modifier = modifier
        .background(ink.copy(alpha = if (isDark) 0.16f else 0.09f), TicketBadgeShape)
        .padding(horizontal = 10.dp, vertical = 5.dp),
        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = ink)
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
    val bottomCornerRadius: Dp = cornerRadius,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val notchRadius = with(density) { notchSize.toPx() }
        val width = size.width
        val height = size.height
        val corner = minOf(with(density) { cornerRadius.toPx() }, width / 2, height / 2)
        val bottomCorner = minOf(with(density) { bottomCornerRadius.toPx() }, width / 2, height / 2)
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
            lineTo(width, height - bottomCorner)
            quadraticTo(width, height, width - bottomCorner, height)
            lineTo(bottomCorner, height)
            quadraticTo(0f, height, 0f, height - bottomCorner)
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
