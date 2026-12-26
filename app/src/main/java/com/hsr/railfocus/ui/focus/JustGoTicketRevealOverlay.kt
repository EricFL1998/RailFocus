package com.hsr.railfocus.ui.focus

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.ui.history.TrainTicketHelper
import com.hsr.railfocus.ui.history.TrainTicketModel
import com.hsr.railfocus.ui.history.components.TrainTicketCard
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.RailColors
import com.hsr.railfocus.ui.theme.pressScale
import com.hsr.railfocus.util.TicketFeedbackHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date

/**
 * 「Just Go」到站下车后的车票揭晓覆盖层：
 * 先展示出发时的「???」未知终点与到达时间车票，随后平滑翻牌揭晓真实到达站名、车次、里程与到达时刻。
 */
@Composable
fun JustGoTicketRevealOverlay(
    startStation: Station,
    endStation: Station,
    path: PathResult,
    sessionStartTimeMillis: Long,
    completedAtMillis: Long,
    actualDurationMin: Int,
    delayMinutes: Int,
    focusType: FocusType?,
    seatNumber: String?,
    carriageNumber: String?,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current

    val unknownMark = stringResource(R.string.just_go_unknown_mark)
    val unknownCity = stringResource(R.string.just_go_unknown_city)
    val unknownTrain = stringResource(R.string.just_go_unknown_train)
    val kmUnit = stringResource(R.string.history_unit_km)
    val statusCheckedIn = stringResource(R.string.ticket_status_checked_in)
    val statusCompleted = stringResource(R.string.ticket_status_completed)
    val focusAchieved = stringResource(R.string.ticket_focus_achieved)
    val stateWaiting = stringResource(R.string.ticket_focus_state_waiting)
    val defaultSeatClass = stringResource(R.string.ticket_seat_class_second)

    val effectiveStartMs = remember(sessionStartTimeMillis) {
        if (sessionStartTimeMillis > 0L) sessionStartTimeMillis else System.currentTimeMillis() - actualDurationMin * 60_000L
    }
    val effectiveEndMs = remember(completedAtMillis) {
        if (completedAtMillis > 0L) completedAtMillis else System.currentTimeMillis()
    }
    val ticketDate = remember(effectiveStartMs) { TrainTicketHelper.DATE_FORMAT.format(Date(effectiveStartMs)) }
    val departureTime = remember(effectiveStartMs) { TrainTicketHelper.TIME_FORMAT.format(Date(effectiveStartMs)) }
    val actualArrivalTime = remember(effectiveEndMs) { TrainTicketHelper.TIME_FORMAT.format(Date(effectiveEndMs)) }

    val safeCarriage = remember(carriageNumber) {
        carriageNumber?.trim()?.trimStart('0')?.takeIf { it.isNotEmpty() } ?: "1"
    }
    val seatClean = remember(seatNumber) {
        seatNumber?.replace("号", "")?.replace(Regex("^[0-9]+车"), "") ?: "01A"
    }
    val seatInfo = stringResource(R.string.ticket_seat_format, safeCarriage, seatClean)
    val seatClass = focusType?.displayName ?: defaultSeatClass

    val safeDurationMin = actualDurationMin.coerceAtLeast(1)
    val (actualSeries, prefix, actualMaxSpeed) = remember(safeDurationMin, focusType) {
        TrainTicketHelper.determineTrainSeries(safeDurationMin, focusType = focusType?.displayName)
    }
    val actualTrainNumber = remember(prefix, startStation, endStation, safeDurationMin) {
        TrainTicketHelper.synthesizeTrainNumber(prefix, startStation, endStation, safeDurationMin)
    }
    val (mysterySeries, _, mysteryMaxSpeed) = remember(focusType) {
        TrainTicketHelper.determineTrainSeries(60, focusType = focusType?.displayName)
    }

    var isRevealed by remember { mutableStateOf(reduceMotion) }
    val enterAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val revealPulse = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        TicketFeedbackHelper.preload(context)
        if (reduceMotion) {
            enterAnim.snapTo(1f)
            isRevealed = true
        } else {
            enterAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.74f, stiffness = 360f),
            )
            delay(360L)
            isRevealed = true
            TicketFeedbackHelper.performPunchHaptic(context)
            launch {
                revealPulse.animateTo(1.03f, tween(130, easing = FastOutSlowInEasing))
                revealPulse.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 460f))
            }
        }
    }

    val mysteryEndStation = remember(startStation, unknownMark, unknownCity) {
        startStation.copy(name = unknownMark, displayName = unknownMark, city = unknownCity)
    }

    val displayTicket = remember(isRevealed, startStation, endStation, path, actualArrivalTime, actualTrainNumber) {
        val displayedEnd = if (isRevealed) endStation else mysteryEndStation
        val record = JourneyRecord(
            id = "just-go-reveal-$effectiveEndMs",
            startStation = startStation,
            endStation = displayedEnd,
            plannedDurationMin = safeDurationMin,
            actualDurationMin = safeDurationMin,
            path = path,
            createdAt = effectiveStartMs,
            completedAt = if (isRevealed) effectiveEndMs else null,
            status = if (isRevealed) JourneyStatus.COMPLETED else JourneyStatus.ACTIVE,
            focusType = focusType?.displayName,
            seatNumber = seatNumber,
            carriageNumber = safeCarriage,
            delayMinutes = delayMinutes,
        )
        TrainTicketModel(
            record = record,
            ticketDate = ticketDate,
            departureTime = departureTime,
            arrivalTime = if (isRevealed) actualArrivalTime else unknownMark,
            trainNumber = if (isRevealed) actualTrainNumber else unknownTrain,
            trainSeries = if (isRevealed) actualSeries else mysterySeries,
            maxSpeed = if (isRevealed) actualMaxSpeed else mysteryMaxSpeed,
            seatInfo = seatInfo,
            seatClass = seatClass,
            focusMinutes = safeDurationMin,
            plannedMinutes = safeDurationMin,
            stationCount = path.path.size,
            isCompleted = isRevealed,
            completionStatus = if (isRevealed) statusCompleted else statusCheckedIn,
            focusState = if (isRevealed) focusAchieved else stateWaiting,
            delayMinutes = delayMinutes,
            distanceOverride = if (isRevealed) null else "$unknownMark $kmUnit",
            isMysteryDestination = !isRevealed,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(RailColors.Scrim),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val t = enterAnim.value
                        translationY = (1f - t) * 48.dp.toPx()
                        val scale = (0.90f + 0.10f * t) * revealPulse.value
                        scaleX = scale
                        scaleY = scale
                        alpha = t.coerceIn(0f, 1f)
                    },
            ) {
                TrainTicketCard(
                    ticket = displayTicket,
                    isPunched = true,
                    forceDarkTheme = false,
                    animateRevealFields = !reduceMotion,
                    onClick = { if (isRevealed) onContinue() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            AnimatedVisibility(
                visible = isRevealed,
                enter = fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 2 },
            ) {
                val continueSource = remember { MutableInteractionSource() }
                Button(
                    onClick = onContinue,
                    interactionSource = continueSource,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .pressScale(continueSource),
                    shape = RoundedCornerShape(27.dp),
                ) {
                    Text(
                        text = stringResource(R.string.just_go_reveal_continue),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}
