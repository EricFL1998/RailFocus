package com.hsr.railfocus.ui.focus

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.JourneyRecord
import com.hsr.railfocus.domain.model.JourneyStatus
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.ui.components.BulletTrainIcon
import com.hsr.railfocus.ui.history.TrainTicketHelper
import com.hsr.railfocus.ui.history.TrainTicketModel
import com.hsr.railfocus.ui.history.components.TrainTicketCard
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.util.TicketFeedbackHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date
import kotlin.math.cos
import kotlin.math.sin

/**
 * 发车前：车票悬浮检票页面
 *
 * 悬浮于地图路线之上，车票样式与历史票夹 (TrainTicketCard) 完全一致；
 * 用户轻触车票直接打孔验票并触发清脆音效与触感震动，随后平滑推入专注旅程。
 */
@Composable
fun TicketCheckInScreen(
    destination: DestinationOption,
    focusType: FocusType?,
    seatNumber: String?,
    onDepartStart: (carriageNumber: String) -> Unit,
    onCheckInComplete: (carriageNumber: String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val startStation = destination.pathStations.firstOrNull() ?: Station.DEFAULT
    val endStation = destination.station
    val plannedMinutes = destination.travelTimeMinutes

    // 分配车厢与生成车次编号
    val carriageNumber = remember { (1..16).random().toString() }
    val (trainSeries, prefix, maxSpeed) = remember(plannedMinutes, focusType) {
        TrainTicketHelper.determineTrainSeries(plannedMinutes, focusType = focusType?.displayName)
    }
    val trainSeriesName = when (trainSeries) {
        com.hsr.railfocus.ui.history.TrainSeries.G_SERIES -> "复兴号"
        com.hsr.railfocus.ui.history.TrainSeries.D_SERIES -> "和谐号"
        com.hsr.railfocus.ui.history.TrainSeries.C_SERIES -> "城际"
        com.hsr.railfocus.ui.history.TrainSeries.SLEEPER -> "动卧"
    }
    val trainNumber = remember(prefix, startStation, endStation, plannedMinutes) {
        com.hsr.railfocus.ui.history.TrainTicketHelper.synthesizeTrainNumber(
            prefix,
            startStation,
            endStation,
            plannedMinutes
        )
    }
    val now = remember { System.currentTimeMillis() }
    val arrivalMillis = remember(now, plannedMinutes) { now + plannedMinutes * 60 * 1000 }
    val ticketDate = remember(now) { TrainTicketHelper.DATE_FORMAT.format(Date(now)) }
    val departureTime = remember(now) { TrainTicketHelper.TIME_FORMAT.format(Date(now)) }
    val arrivalTime = remember(arrivalMillis) { TrainTicketHelper.TIME_FORMAT.format(Date(arrivalMillis)) }
    val defaultSeatClass = stringResource(R.string.ticket_seat_class_second)
    val statusPending = stringResource(R.string.ticket_status_pending_checkin)
    val statusCheckedIn = stringResource(R.string.ticket_status_checked_in)
    val stateWaiting = stringResource(R.string.ticket_focus_state_waiting)
    val stateShowTicket = stringResource(R.string.ticket_focus_state_show_ticket)

    val seatClean = remember(seatNumber) {
        seatNumber?.replace("号", "")?.replace(Regex("^[0-9]+车"), "") ?: "01A"
    }
    val seatInfo = stringResource(R.string.ticket_seat_format, carriageNumber, seatClean)
    val seatClass = focusType?.displayName ?: defaultSeatClass

    // 动画状态定义
    var isPunched by remember { mutableStateOf(false) }
    var isPunchingInProgress by remember { mutableStateOf(false) }
    var isCompleted by remember { mutableStateOf(false) }
    var showInactivityGuide by remember { mutableStateOf(false) }

    // 用户超过 10 秒未点击时触发动画手势引导
    LaunchedEffect(isPunchingInProgress) {
        if (!isPunchingInProgress) {
            delay(10_000L)
            showInactivityGuide = true
        } else {
            showInactivityGuide = false
        }
    }

    // 构建与历史车票完全一致的数据模型
    val ticketModel = remember(destination, focusType, seatNumber, carriageNumber, isPunched) {
        val record = JourneyRecord(
            id = "pending-checkin",
            startStation = startStation,
            endStation = endStation,
            plannedDurationMin = plannedMinutes,
            actualDurationMin = 0,
            path = PathResult(
                path = destination.pathStations,
                totalDurationMin = plannedMinutes,
                totalDistanceKm = destination.distance,
                edges = destination.pathEdges,
            ),
            createdAt = now,
            completedAt = null,
            status = JourneyStatus.ACTIVE,
            focusType = focusType?.displayName,
            seatNumber = seatNumber,
            carriageNumber = carriageNumber,
        )
        TrainTicketModel(
            record = record,
            ticketDate = ticketDate,
            departureTime = departureTime,
            arrivalTime = arrivalTime,
            trainNumber = trainNumber,
            trainSeries = trainSeries,
            maxSpeed = maxSpeed,
            seatInfo = seatInfo,
            seatClass = seatClass,
            focusMinutes = 0,
            plannedMinutes = plannedMinutes,
            stationCount = destination.pathStations.size,
            isCompleted = false,
            completionStatus = if (isPunched) statusCheckedIn else statusPending,
            focusState = if (isPunched) stateWaiting else stateShowTicket,
            delayMinutes = 0,
        )
    }

    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current

    // Material 3 Expressive 物理动效编排：
    // 1. 背景柔和遮罩淡入/淡出
    val scrimAlphaAnim = remember { Animatable(if (reduceMotion) 0.42f else 0f) }
    // 2. 车票弹性入场（带微仰角与过冲回弹）
    val ticketEnterAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    // 3. 点击打孔时的瞬间冲击压缩与回弹（scale + 扭转微倾）
    val punchRecoilScale = remember { Animatable(1f) }
    val punchTiltDeg = remember { Animatable(0f) }
    // 4. 车票发车离场（微蓄力下沉 -> 弹性上推滑出）
    val ticketDepartAnim = remember { Animatable(0f) }
    // 5. 打孔缺口纸屑抛落 + 6 粒色调礼花微爆
    val scrapAnim = remember { Animatable(0f) }
    // 6. 上下悬浮胶囊的错峰入场
    var chromeEntered by remember { mutableStateOf(reduceMotion) }

    // 实时按压交互态：手指按下即刻获得 Expressive 弹性下压与轻微倾斜反馈
    val ticketInteractionSource = remember { MutableInteractionSource() }
    val isTicketPressed by ticketInteractionSource.collectIsPressedAsState()
    val livePressScale by animateFloatAsState(
        targetValue = if (isTicketPressed && !isPunchingInProgress) 0.955f else 1f,
        animationSpec = if (reduceMotion) tween(Motion.Instant) else Motion.press,
        label = "ticket_live_press_scale",
    )
    val livePressTilt by animateFloatAsState(
        targetValue = if (isTicketPressed && !isPunchingInProgress) -1.2f else 0f,
        animationSpec = if (reduceMotion) tween(Motion.Instant) else Motion.press,
        label = "ticket_live_press_tilt",
    )

    // 预加载音效资源 + Expressive 弹簧入场编排
    LaunchedEffect(Unit) {
        TicketFeedbackHelper.preload(context)
        if (reduceMotion) {
            scrimAlphaAnim.snapTo(0.42f)
            ticketEnterAnim.snapTo(1f)
            chromeEntered = true
        } else {
            launch { scrimAlphaAnim.animateTo(0.42f, tween(260, easing = FastOutSlowInEasing)) }
            launch {
                ticketEnterAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.66f, stiffness = 430f),
                )
            }
            delay(90)
            chromeEntered = true
        }
    }

    // 核心点击车票打孔交互：弹性冲击回弹 + 纸屑礼花微爆 + 红章压印 + 蓄力上推发车
    val handleTicketClick = {
        if (!isPunchingInProgress && !isCompleted) {
            showInactivityGuide = false
            isPunchingInProgress = true
            scope.launch {
                isPunched = true
                TicketFeedbackHelper.playPunchSound(context)
                TicketFeedbackHelper.performPunchHaptic(context)

                if (!reduceMotion) {
                    // 瞬间弹性冲击：压缩至 0.925 -> 过冲弹至 1.03 -> 归位 1.0
                    launch {
                        punchRecoilScale.animateTo(0.925f, tween(65, easing = FastOutSlowInEasing))
                        punchRecoilScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.45f, stiffness = 620f),
                        )
                    }
                    // 伴随微弱扭转回弹（像真正被检票钳咬住一瞬）
                    launch {
                        punchTiltDeg.animateTo(-2.4f, tween(65, easing = FastOutSlowInEasing))
                        punchTiltDeg.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.5f, stiffness = 550f),
                        )
                    }
                    launch {
                        scrapAnim.animateTo(1f, tween(460, easing = LinearOutSlowInEasing))
                    }
                } else {
                    scrapAnim.snapTo(1f)
                }

                // 停顿 230ms 完整欣赏打孔、礼花与验讫红章弹性落印
                delay(if (reduceMotion) 120L else 230L)

                // 先派发重活，再执行蓄力上推离场
                isCompleted = true
                onDepartStart(carriageNumber)
                if (reduceMotion) {
                    ticketDepartAnim.animateTo(1f, tween(160))
                    scrimAlphaAnim.animateTo(0f, tween(160))
                } else {
                    launch { scrimAlphaAnim.animateTo(0f, tween(340, easing = FastOutSlowInEasing)) }
                    // 极短下沉蓄力 (-0.06f) 后高速丝滑上推离场
                    ticketDepartAnim.animateTo(-0.055f, tween(80, easing = FastOutSlowInEasing))
                    ticketDepartAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(360, easing = CubicBezierEasing(0.32f, 0f, 0.2f, 1f)),
                    )
                }
                onCheckInComplete(carriageNumber)
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    // 悬浮层：动态淡入遮罩浮于地图上方，点击空白可取消（检票后锁定防竞态）
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { }
            .background(Color.Black.copy(alpha = scrimAlphaAnim.value))
            .clickable(
                enabled = !isPunchingInProgress && !isCompleted,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    scope.launch {
                        if (!reduceMotion) {
                            launch { scrimAlphaAnim.animateTo(0f, tween(180)) }
                            ticketEnterAnim.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                        }
                        onCancel()
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    val enter = ticketEnterAnim.value
                    val depart = ticketDepartAnim.value
                    val enterOffsetY = (1f - enter) * 240f
                    val enterScale = 0.86f + 0.14f * enter
                    val enterRotX = (1f - enter) * 14f
                    val enterRotZ = (1f - enter) * -3.5f

                    val departOffsetY = -depart * 520f
                    val departAlpha = (1f - depart.coerceAtLeast(0f) * 0.92f).coerceIn(0f, 1f)
                    val departScale = 1f - depart.coerceAtLeast(0f) * 0.12f
                    val departRotX = -depart.coerceAtLeast(0f) * 10f

                    val combinedScale = enterScale * departScale * livePressScale * punchRecoilScale.value
                    translationY = enterOffsetY + departOffsetY
                    alpha = enter.coerceIn(0f, 1f) * departAlpha
                    scaleX = combinedScale
                    scaleY = combinedScale
                    rotationX = enterRotX + departRotX
                    rotationZ = enterRotZ + livePressTilt + punchTiltDeg.value
                    cameraDistance = 14f * density.density
                }
                .fillMaxWidth()
                .wrapContentHeight()
                .clickable(
                    interactionSource = ticketInteractionSource,
                    indication = null,
                    onClick = handleTicketClick
                )
        ) {
            // 直接复用历史车票组件，强制浅色模式以呈现经典纸质票面；透传 interactionSource 以驱动实时弹性按压
            TrainTicketCard(
                ticket = ticketModel,
                isPunched = isPunched,
                forceDarkTheme = false,
                interactionSource = ticketInteractionSource,
                onClick = handleTicketClick,
                modifier = Modifier.fillMaxWidth()
            )

            // 顶部登机前确认胶囊：Material 3 Expressive surfaceContainerHigh 悬浮药丸（错峰弹性入场）
            AnimatedVisibility(
                visible = chromeEntered && !isPunched,
                enter = fadeIn(tween(220)) +
                    slideInVertically(spring(dampingRatio = 0.7f, stiffness = 480f)) { -it / 2 } +
                    scaleIn(spring(dampingRatio = 0.7f, stiffness = 480f), initialScale = 0.9f),
                exit = fadeOut(tween(150)) +
                    slideOutVertically(tween(180)) { -it / 3 } +
                    scaleOut(tween(150), targetScale = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-68).dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    tonalElevation = 4.dp,
                    shadowElevation = 8.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(32.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                BulletTrainIcon(
                                    size = 16.dp,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.checkin_train_info, trainSeriesName, trainNumber, focusType?.displayName ?: ""),
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.checkin_seat_info, seatInfo),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 打孔切落的纸屑抛落 + Material 3 Expressive 色调粒子微爆（Canvas 单层零分配）
            if (isPunched && !reduceMotion && scrapAnim.value > 0f && scrapAnim.value < 1f) {
                Canvas(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 12.dp, y = (-32).dp)
                        .size(120.dp)
                ) {
                    val t = scrapAnim.value
                    val origin = Offset(size.width * 0.72f, size.height * 0.32f)

                    // 1. 6 粒主题色礼花微点径向绽放
                    val sparkColors = listOf(primaryColor, tertiaryColor, secondaryColor)
                    for (i in 0 until 6) {
                        val angleRad = Math.toRadians((i * 55 - 110).toDouble())
                        val dist = (14.dp.toPx() + 42.dp.toPx() * t)
                        val sx = origin.x + (cos(angleRad) * dist).toFloat()
                        val sy = origin.y + (sin(angleRad) * dist).toFloat() + 18.dp.toPx() * t * t
                        val r = (3.6.dp.toPx() * (1f - t * 0.75f)).coerceAtLeast(0.5f)
                        val alpha = (1f - t).coerceIn(0f, 1f) * 0.9f
                        drawCircle(
                            color = sparkColors[i % sparkColors.size].copy(alpha = alpha),
                            radius = r,
                            center = Offset(sx, sy),
                        )
                    }

                    // 2. 咬落的票纸圆屑：抛物线重力坠落
                    val discX = origin.x + 26.dp.toPx() * t
                    val discY = origin.y - 10.dp.toPx() * t + 95.dp.toPx() * t * t
                    val discAlpha = (1f - t * 0.9f).coerceIn(0f, 1f)
                    val discR = 6.dp.toPx() * (1f - t * 0.2f)
                    drawCircle(
                        color = Color(0xFFFFFDF8).copy(alpha = discAlpha),
                        radius = discR,
                        center = Offset(discX, discY),
                    )
                    drawCircle(
                        color = Color(0xFFCBD5E1).copy(alpha = discAlpha),
                        radius = discR,
                        center = Offset(discX, discY),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx()),
                    )
                }
            }

            // 检票打孔时的官方红章压印动效（带强弹性过冲缩放与转角冲击）
            if (isPunched) {
                val stampScale = remember { Animatable(if (reduceMotion) 1f else 1.85f) }
                val stampAlpha = remember { Animatable(if (reduceMotion) 0.95f else 0f) }
                val stampRot = remember { Animatable(if (reduceMotion) -13f else -24f) }
                LaunchedEffect(Unit) {
                    if (!reduceMotion) {
                        launch {
                            stampScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(dampingRatio = 0.46f, stiffness = 540f),
                            )
                        }
                        launch {
                            stampRot.animateTo(
                                targetValue = -13f,
                                animationSpec = spring(dampingRatio = 0.54f, stiffness = 500f),
                            )
                        }
                        launch {
                            stampAlpha.animateTo(0.95f, tween(110))
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-16).dp, y = 26.dp)
                        .graphicsLayer {
                            scaleX = stampScale.value
                            scaleY = stampScale.value
                            alpha = stampAlpha.value
                            rotationZ = stampRot.value
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFD32F2F).copy(alpha = 0.06f),
                    border = BorderStroke(2.4.dp, Color(0xFFD32F2F))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.checkin_ticket_punch_mark),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFD32F2F)
                        )
                        Text(
                            text = departureTime,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFD32F2F)
                        )
                    }
                }
            }

            // 底部轻触引导提示胶囊：Material 3 Expressive primaryContainer 悬浮药丸
            AnimatedVisibility(
                visible = chromeEntered && !isPunchingInProgress && !isCompleted,
                enter = fadeIn(tween(240)) +
                    slideInVertically(spring(dampingRatio = 0.7f, stiffness = 480f)) { it / 2 } +
                    scaleIn(spring(dampingRatio = 0.7f, stiffness = 480f), initialScale = 0.9f),
                exit = fadeOut(tween(140)) +
                    slideOutVertically(tween(160)) { it / 3 } +
                    scaleOut(tween(140), targetScale = 0.9f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 56.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.checkin_tap_prompt),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            // 用户超过10秒未点击时出现的动画手势与波纹引导
            AnimatedVisibility(
                visible = showInactivityGuide && !isPunchingInProgress,
                enter = fadeIn(tween(400)) + scaleIn(spring(dampingRatio = 0.68f, stiffness = 460f)),
                exit = fadeOut(tween(180)) + scaleOut(tween(150), targetScale = 0.85f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                InactivityTapGuide()
            }
        }
    }
}


/**
 * 超过 10 秒未操作时的动态手势引导组件
 * 模拟手指下压动作与同心水波纹涟漪扩散，优雅引导用户触碰车票
 */
@Composable
private fun InactivityTapGuide(
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "inactivity_tap")

    // 手指按压点击动效：1f -> 0.82f -> 1f
    val tapScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.82f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tap_scale"
    )

    // 水波纹扩散动画
    val rippleScale by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 2.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple_scale"
    )
    val rippleAlpha by infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple_alpha"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(80.dp)
    ) {
        // 外圈扩散水波纹
        Box(
            modifier = Modifier
                .size(48.dp)
                .graphicsLayer {
                    scaleX = rippleScale
                    scaleY = rippleScale
                    alpha = rippleAlpha
                }
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        )

        // 触摸点半透明高亮底圈
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
            modifier = Modifier.size(54.dp)
        ) {}

        // 点击手势图标
        Icon(
            imageVector = Icons.Default.TouchApp,
            contentDescription = null,
            modifier = Modifier
                .size(40.dp)
                .graphicsLayer {
                    scaleX = tapScale
                    scaleY = tapScale
                    rotationZ = -6f
                },
            tint = MaterialTheme.colorScheme.primary
        )
    }
}
