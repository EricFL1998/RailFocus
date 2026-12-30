package com.hsr.railfocus.ui.focus

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.hsr.railfocus.R
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.domain.model.PassengerDeltaEvent
import com.hsr.railfocus.domain.model.PassengerPeer
import com.hsr.railfocus.domain.model.PassengerSyncState
import com.hsr.railfocus.domain.model.TrainRoomSnapshot
import com.hsr.railfocus.domain.model.WeatherCondition
import com.hsr.railfocus.domain.model.journey.TrainSpeedModel
import com.hsr.railfocus.ui.components.SpiritAppearance
import com.hsr.railfocus.ui.components.SpiritPose
import com.hsr.railfocus.ui.theme.LocalReduceMotion
import com.hsr.railfocus.ui.theme.Motion
import com.hsr.railfocus.ui.theme.RailDarkColorScheme
import com.hsr.railfocus.ui.theme.pressScale
import com.hsr.railfocus.ui.theme.railNumberMotion
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 车门批量上车/下车自适应变速计划：
 * 无论同时上车 1 人还是 20 人，总进站落座时长始终控制在 [MAX_TOTAL_BOARDING_MS] 内。
 */
data class BoardingTimingPlan(
    val walkDurationMs: Long,
    val staggerMs: Long,
    val totalWindowMs: Long,
)

private const val DOOR_TRAVEL_MS = 300

object CarriageBoardingScheduler {
    const val MAX_TOTAL_BOARDING_MS: Long = 4_200L
    const val SINGLE_WALK_MS: Long = 1_800L
    const val MIN_WALK_MS: Long = 520L

    fun computePlan(passengerCount: Int, preparationMs: Long = 0L): BoardingTimingPlan {
        if (passengerCount <= 0) {
            return BoardingTimingPlan(0L, 0L, 0L)
        }
        if (passengerCount == 1) {
            return BoardingTimingPlan(
                walkDurationMs = SINGLE_WALK_MS,
                staggerMs = 0L,
                totalWindowMs = SINGLE_WALK_MS,
            )
        }
        val walkMs = (SINGLE_WALK_MS / sqrt(passengerCount.toFloat()))
            .toLong()
            .coerceIn(MIN_WALK_MS, 1_450L)
        // 人数多时也先让门完全打开，避免第一位乘客穿过门板。
        val waitMs = maxOf(DOOR_TRAVEL_MS.toLong(), preparationMs)
        val remainingBudget = (MAX_TOTAL_BOARDING_MS - waitMs - walkMs).coerceAtLeast(0L)
        val staggerMs = (remainingBudget / (passengerCount - 1)).coerceIn(0L, 480L)
        val totalMs = staggerMs * (passengerCount - 1) + walkMs
        return BoardingTimingPlan(
            walkDurationMs = walkMs,
            staggerMs = staggerMs,
            totalWindowMs = totalMs,
        )
    }
}

private const val WALKER_SCALE = 1.06f

/** 只累计就座专注的时间。单人间隔 5–9 分钟，多人轮流散步，每次至少间隔 75 秒。 */
internal class CarriageStrollTimer(private val random: Random = Random.Default) {
    private val maxRate = 4
    private var remainingMs = nextInterval()

    private fun nextInterval() = random.nextLong(300_000L, 540_001L)

    fun advance(elapsedMs: Long, seatedCount: Int): Boolean {
        remainingMs -= elapsedMs * seatedCount.coerceIn(0, maxRate)
        if (remainingMs > 0L) return false
        remainingMs = nextInterval()
        return true
    }

    fun deferAfterInspection() {
        remainingMs = maxOf(remainingMs, 2_200L * maxRate)
    }
}

internal data class DoorTransitAnimation(
    val peer: PassengerPeer,
    val seatIndex: Int,
    val isBoarding: Boolean,
    val startMs: Long,
    val durationMs: Long,
    val fromSeatIndex: Int? = null,
    val departure: SeatDeparture? = null,
) {
    // 上车时从车门开始随身携带桌面物品。换座、下车沿用离座时实际拿走的那件。
    val carriedActivity: PassengerActivity?
        get() = if (isBoarding) {
            peer.activity.takeIf { it.item.onTable }
        } else departure?.carriedActivity
}

private data class AisleStrollAnimation(
    val sessionId: String,
    val seatIndex: Int,
    val targetRow: Int,
    val startMs: Long,
    val walkOutMs: Long = 1_500L,
    val pauseMs: Long = 2_100L,
    val walkBackMs: Long = 1_500L,
) {
    val endMs: Long get() = startMs + walkOutMs + pauseMs + walkBackMs
}

/** 车窗向后滚动，方向由整个车厢的镜像统一处理。各景深层按整数倍速共用同一周期。 */
internal fun advanceScenery(phase: Float, dtMillis: Long, speedKmh: Float): Float {
    if (!speedKmh.isFinite() || speedKmh <= 0f) return phase
    return phase + dtMillis * 0.000024f * (speedKmh / TrainSpeedModel.MAX_SPEED)
}

/** 停站时两端开门，单独上下车时只打开对应的移门。车内补位不触发开门。 */
@Composable
internal fun FocusCarriageDiorama(
    syncState: PassengerSyncState,
    isDwelling: Boolean,
    isRunning: Boolean,
    weather: WeatherCondition?,
    isNight: Boolean,
    onNavigateToAuth: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    previewDoorOpen: Float? = null,
    previewWalkerSessionId: String? = null,
    platform: CarriagePlatform? = null,
    windowPosition: WindowPosition? = null,
    zodiac: SpringZodiac? = null,
    firework: Int? = null,
    speedKmh: Float = 0f,
    leftward: Boolean = false,
    coach: HsrCoachClass = HsrCoachClass.SECOND,
    seatNumber: String? = null,
    ownFocusName: String? = null,
    seating: CarriageSeating = remember(coach, seatNumber) { CarriageSeating(coach, seatNumber) },
    landscape: Boolean = false,
    onRotate: () -> Unit = {},
    mapPanel: (@Composable (Boolean) -> Unit)? = null,
    previewSeats: ((CarriageLayout) -> Map<String, Int>)? = null,
    exitLabel: String? = null,
    journeyPanel: (@Composable () -> Unit)? = null,
) {
    val reduceMotion = LocalReduceMotion.current
    val snapshot: TrainRoomSnapshot? = when (syncState) {
        is PassengerSyncState.Active -> syncState.snapshot
        is PassengerSyncState.Offline -> syncState.lastSnapshot
        else -> null
    }
    val latestDelta: PassengerDeltaEvent? = (syncState as? PassengerSyncState.Active)?.latestDelta

    // 名单和票面座号同时更新，避免收到下车通知时先画出一帧空座。
    var seatAssignments by remember(seating) { mutableStateOf(emptyMap<PassengerPeer, Int>()) }
    val seatAdjustments = remember(seating) { mutableMapOf<Int, SeatAdjustment>() }
    val activePeers = remember(snapshot?.peers, coach) {
        snapshot?.peers?.filter { it.seatClass == coach.seatClass }.orEmpty()
    }
    val strollCandidates = remember(activePeers) {
        activePeers.filterNot { it.activity.item.onTable }
    }
    val reclining = if (previewSeats != null) {
        remember(coach, activePeers) { coach.recliningPassengers(activePeers) }
    } else seating.businessMotion?.reclining.orEmpty()

    // 帧时钟（驱动呼吸、眨眼、车窗云移、车门进出与偶发散步）
    var clockMs by remember { mutableLongStateOf(0L) }
    // 使用单调帧时间安排偶发转头，收起再展开不会重播刚才的动作。
    var headClockMs by remember { mutableLongStateOf(android.os.SystemClock.uptimeMillis()) }
    var doorTransits by remember { mutableStateOf<List<DoorTransitAnimation>>(emptyList()) }
    var activeStroll by remember { mutableStateOf<AisleStrollAnimation?>(null) }
    val strollTimer = remember(seating) { CarriageStrollTimer() }
    var inspecting by remember { mutableStateOf(false) }
    var strollRotationIdx by remember { mutableStateOf(0) }
    var lastHandledDeltaAt by remember { mutableLongStateOf(-1L) }

    // 末排有人离车时，等动画结束再缩短车厢。
    val lastSeat = maxOf(
        seatAssignments.values.maxOrNull() ?: seating.ownSeat,
        doorTransits.maxOfOrNull { maxOf(it.seatIndex, it.fromSeatIndex ?: -1) } ?: -1,
        activeStroll?.seatIndex ?: -1,
        activePeers.lastIndex,
    )
    // 普通座收紧排距后车尾多留一排，空位只用于车厢取景，票面座号不变。
    val minimumRows = if (coach == HsrCoachClass.BUSINESS) coach.rows else coach.rows + 1
    val rowCount = maxOf(minimumRows, lastSeat / seating.lanes.size + 1)
    val baseCabin = remember(rowCount, coach, leftward) { CarriageLayout(rowCount, coach, leftward = leftward) }
    val rackBags by animateFloatAsState(
        targetValue = baseCabin.rackBagCount(activePeers.size).toFloat(),
        animationSpec = tween(if (reduceMotion) 0 else Motion.Base),
        label = "carriage_luggage",
    )
    val suitcases by animateFloatAsState(
        targetValue = baseCabin.suitcaseCount(activePeers.size).toFloat(),
        animationSpec = tween(if (reduceMotion) 0 else Motion.Base),
        label = "carriage_suitcases",
    )

    LaunchedEffect(seating, activePeers, latestDelta, reduceMotion, previewSeats) {
        // 试乘车厢只按屏幕宽度摆放乘客，不分配真实座号或参与上下车调度。
        if (previewSeats != null) return@LaunchedEffect
        val before = seatAssignments.mapKeys { it.key.sessionId }
        val assigned = seating.assign(activePeers)
        seatAssignments = activePeers.associateWith { assigned.getValue(it.sessionId) }

        if (reduceMotion) {
            activeStroll = null
            doorTransits = emptyList()
            latestDelta?.let { lastHandledDeltaAt = it.atMs }
            return@LaunchedEffect
        }
        activeStroll?.let { stroll ->
            if (assigned[stroll.sessionId] != stroll.seatIndex ||
                strollCandidates.none { it.sessionId == stroll.sessionId }
            ) activeStroll = null
        }
        val delta = latestDelta ?: return@LaunchedEffect
        if (delta.atMs == lastHandledDeltaAt) return@LaunchedEffect
        lastHandledDeltaAt = delta.atMs
        val leaving = when (delta) {
            is PassengerDeltaEvent.Alighted -> delta.peers
            is PassengerDeltaEvent.Exchanged -> delta.alighted
            else -> emptyList()
        }.filter { it.sessionId in before }
        val arriving = when (delta) {
            is PassengerDeltaEvent.Boarded -> delta.peers
            is PassengerDeltaEvent.Exchanged -> delta.boarded
            else -> emptyList()
        }.filter { it.sessionId in assigned }
        if (leaving.isEmpty() && arriving.isEmpty()) return@LaunchedEffect
        fun prepare(peer: PassengerPeer): SeatDeparture? {
            val chair = seatAdjustments[before[peer.sessionId]] ?: return null
            return SeatDeparture(
                clockMs, chair.currentActivity ?: peer.activity, chair.recline, chair.tray,
                chair.packed, chair.lower,
            )
        }
        // 同站下车的人同时开始收拾，留足走道错峰时间。补位和新上车的人要等原座腾空。
        val departures = leaving.associateWith { prepare(it) }
        val passengers = leaving.sortedBy { departures[it]?.readyAtMs } + arriving
        val ready = departures.values.filterNotNull().maxOfOrNull { it.readyAtMs } ?: clockMs
        val plan = CarriageBoardingScheduler.computePlan(passengers.size, ready - clockMs)
        var nextStep = clockMs + DOOR_TRAVEL_MS
        val newItems = passengers.mapIndexed { idx, peer ->
            val boarding = idx >= leaving.size
            val assignments = if (boarding) assigned else before
            val departure = departures[peer]
            val firstStep = maxOf(nextStep, departure?.readyAtMs ?: 0L)
            nextStep = firstStep + plan.staggerMs
            DoorTransitAnimation(
                peer = peer,
                seatIndex = assignments.getValue(peer.sessionId),
                isBoarding = boarding,
                startMs = firstStep,
                durationMs = plan.walkDurationMs,
                departure = departure,
            )
        }
        // 补位者已经在车上，直接从原座经走道进入空位，不重复进门或计数。
        val transfers = activePeers.mapNotNull { peer ->
            val from = before[peer.sessionId] ?: return@mapNotNull null
            val to = assigned.getValue(peer.sessionId)
            if (from == to) return@mapNotNull null
            val departure = newItems.firstOrNull { !it.isBoarding && it.seatIndex == to }
            val preparation = prepare(peer)
            val clearAt = (departure?.startMs ?: clockMs) + plan.walkDurationMs / 5L
            val start = maxOf(clearAt, preparation?.readyAtMs ?: 0L)
            DoorTransitAnimation(
                peer = peer,
                seatIndex = to,
                isBoarding = false,
                startMs = start,
                durationMs = minOf(1_300L, clockMs + CarriageBoardingScheduler.MAX_TOTAL_BOARDING_MS - start),
                fromSeatIndex = from,
                departure = preparation,
            )
        }
        val updated = newItems + transfers
        val replaced = updated.mapTo(mutableSetOf()) { it.peer.sessionId }
        doorTransits = doorTransits.filterNot { it.peer.sessionId in replaced } + updated
        activeStroll = null
    }

    // 帧循环（仅在车厢面板展开且未开启减弱动效时运行）
    val parked = isDwelling || (!isRunning && platform?.phase == 0f)
    var sceneryScroll by remember(windowPosition?.track, reduceMotion, parked) {
        mutableFloatStateOf(windowPosition?.phase ?: 0f)
    }
    val stillPhase = when {
        parked -> windowPosition?.phase
        reduceMotion -> windowPosition?.let { it.track.stationaryPhase(it.phase) }
        else -> null
    }
    val routePhase by rememberUpdatedState(windowPosition?.phase)
    val scenerySpeed by rememberUpdatedState(speedKmh)
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val animate = !reduceMotion && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(animate, isRunning, isDwelling, activePeers, baseCabin, previewWalkerSessionId, strollTimer, windowPosition?.track) {
        if (!animate) return@LaunchedEffect
        var prevFrame = -1L
        while (true) {
            withFrameMillis { frameMs ->
                val dt = if (prevFrame < 0L) 16L else (frameMs - prevFrame).coerceIn(0L, 64L)
                prevFrame = frameMs
                clockMs += dt
                headClockMs = frameMs

                if (isRunning && !isDwelling && scenerySpeed.isFinite() && scenerySpeed > 0f) {
                    // 用速度补齐秒级进度之间的帧，逐步修正积分误差。恢复到较远位置时直接定位。
                    val target = routePhase ?: sceneryScroll
                    val predicted = advanceScenery(sceneryScroll, dt, scenerySpeed)
                    sceneryScroll = if (abs(target - sceneryScroll) > 0.25f) target else {
                        maxOf(sceneryScroll, predicted + (target - predicted) * dt / 2_500f)
                    }
                }

                // 清理已完成的车门进出动画
                if (doorTransits.any { clockMs >= it.startMs + it.durationMs }) {
                    doorTransits = doorTransits.filter { clockMs < it.startMs + it.durationMs }
                }

                // 清理已完成的过道散步
                val stroll = activeStroll
                if (stroll != null && clockMs >= stroll.endMs) {
                    activeStroll = null
                }

                // 暂停、停站、上下车和拖动观察时都不安排调座或散步。
                if (!isRunning || isDwelling || inspecting || previewWalkerSessionId != null ||
                    activeStroll != null || doorTransits.isNotEmpty() || strollCandidates.isEmpty() ||
                    seatAssignments.isEmpty()
                ) return@withFrameMillis
                if (strollTimer.advance(dt, strollCandidates.size)) {
                    val candidate = strollCandidates[strollRotationIdx % strollCandidates.size]
                    strollRotationIdx += 1
                    val slotIdx = seatAssignments[candidate]
                    if (slotIdx != null) {
                        val row = slotIdx / seating.lanes.size
                        activeStroll = AisleStrollAnimation(
                            sessionId = candidate.sessionId,
                            seatIndex = slotIdx,
                            targetRow = if (row + 1 < baseCabin.columnCount) row + 1 else row - 1,
                            startMs = clockMs,
                        )
                    }
                } else {
                    seating.businessMotion?.advance(dt)
                }
            }
        }
    }

    val frontOpen = isDwelling || doorTransits.any { it.isBoarding }
    val rearOpen = isDwelling || doorTransits.any { !it.isBoarding && it.fromSeatIndex == null }
    val doorMotion = tween<Float>(durationMillis = if (reduceMotion) 0 else DOOR_TRAVEL_MS)
    val frontDoorOpen by animateFloatAsState(
        targetValue = if (frontOpen) 1f else 0f,
        animationSpec = doorMotion,
        label = "carriage_front_door",
    )
    val rearDoorOpen by animateFloatAsState(
        targetValue = if (rearOpen) 1f else 0f,
        animationSpec = doorMotion,
        label = "carriage_rear_door",
    )
    // 侧视时第三层气泡略微压住站牌下沿，俯视时仍可看全每位乘客的状态。
    val platformReveal by animateFloatAsState(
        targetValue = if (platform?.signVisible == true) 1f else 0f,
        animationSpec = tween(if (reduceMotion) 0 else Motion.Base),
        label = "carriage_platform_labels",
    )
    // 日落或使用深色主题时开启车内照明，窗外的昼夜仍由当地日照决定。
    val colors = if (isNight) RailDarkColorScheme else MaterialTheme.colorScheme
    val header = if (landscape) journeyPanel else null
    val sheltered = platform?.signVisible == true || isDwelling
    val inTunnel by remember(windowPosition?.track, parked, reduceMotion, stillPhase, sheltered) {
        derivedStateOf { !sheltered && windowPosition?.track?.isTunnelAt(stillPhase ?: sceneryScroll) == true }
    }
    val tunnel by animateFloatAsState(
        if (inTunnel) 1f else 0f, tween(if (reduceMotion) 0 else 460), label = "cabin_tunnel",
    )
    val embedded = header != null
    val palette = remember(colors, tunnel, weather, embedded, platformReveal, coach) {
        CarriagePalette(colors, tunnel, weather, embedded, platformReveal, coach)
    }
    val transitIds = remember(doorTransits) { doorTransits.map { it.peer.sessionId }.toSet() }
    val walkingId = activeStroll?.sessionId ?: previewWalkerSessionId

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        CarriageViewport(
            baseCabin, palette, reduceMotion, Modifier.fillMaxWidth(),
            ownColumn = seating.ownColumn,
            landscape = landscape,
            journeyPanel = header,
            mapPanel = mapPanel?.let { panel -> { panel(inTunnel) } },
            counter = { if (snapshot != null && previewSeats == null) TrainCounter(snapshot.totalCount, palette) },
            rotateButton = {
                val interaction = remember { MutableInteractionSource() }
                // 让经过图标下方的车顶灯光渐隐，不额外加一层按钮底板。
                val fade = remember(palette) {
                    Brush.radialGradient(0.55f to palette.wall, 1f to palette.wall.copy(alpha = 0f))
                }
                IconButton(
                    onClick = onRotate,
                    interactionSource = interaction,
                    modifier = Modifier.size(48.dp)
                        .then(if (header == null) Modifier.background(fade) else Modifier)
                        .pressScale(interaction),
                ) {
                    Icon(
                        imageVector = if (landscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = exitLabel ?: stringResource(
                            if (landscape) R.string.companion_rotate_portrait else R.string.companion_rotate_landscape,
                        ),
                        tint = palette.bubbleText,
                        modifier = Modifier.size(28.dp),
                    )
                }
            },
            onInspecting = { held ->
                inspecting = held
                // 松手后稍等再安排散步，避免观察中的乘客突然离座。
                if (!held) strollTimer.deferAfterInspection()
            },
        ) { orbit, travel, viewWidth, cabin ->
            val seated = remember(cabin, previewSeats, seatAssignments, activePeers) {
                val preview = previewSeats?.invoke(cabin)
                if (preview != null) activePeers.associateBy { preview[it.sessionId] }
                else seatAssignments.entries.associate { cabin.seatForTicket(it.value).index to it.key }
            }
            val preparing by remember(cabin, doorTransits) {
                derivedStateOf {
                    doorTransits.filter { it.departure != null && clockMs < it.startMs }
                        .associateBy { cabin.seatForTicket(it.fromSeatIndex ?: it.seatIndex).index }
                }
            }
            val seats = cabin.slots.mapIndexed { index, slot ->
                val occupant = seated[index]?.takeUnless { it.sessionId in transitIds || it.sessionId == walkingId }
                slot to (preparing[index]?.peer ?: occupant)
            }
            // 进出车厢和换座期间不提前摆出桌板。票面排号和字母不随镜头、横竖屏变化。
            val business = coach == HsrCoachClass.BUSINESS
            val adjustments = seats.map { (slot, peer) ->
                val ticket = cabin.ticketForSeat(slot.index)
                key(ticket) {
                    val adjustment = seatAdjustments.getOrPut(ticket) { SeatAdjustment() }
                    val leaving = slot.index in preparing
                    val needsTable = peer?.activity?.requiresUprightSeat == true
                    val relax = business && peer != null && !needsTable && peer.sessionId in reclining
                    LaunchedEffect(adjustment, peer?.sessionId, peer?.activity, relax, leaving, reduceMotion) {
                        // 下车时由离座时间线接管，原椅复位，下一位乘客不继承之前的姿势。
                        if (leaving) adjustment.adjust(null, null, false, reduced = true)
                        else adjustment.adjust(peer?.sessionId, peer?.activity, relax, reduceMotion)
                    }
                    adjustment
                }
            }
            fun reclineOf(index: Int) = preparing[index]?.departure?.reclineAt(clockMs)
                ?: adjustments[index].recline
            val unit = maxWidth / cabin.width
            val topInset = if (header == null) carriageTopInset(unit) else 0f
            val camera by remember(orbit, travel, viewWidth, topInset, cabin.wallZ, business) {
                derivedStateOf {
                    val view = orbit()
                    CarriageCamera(
                        viewWidth / 2f + travel(), view.tilt, view.lift, viewWidth, cabin.wallZ, topInset,
                        seatBackTrays = !business,
                    )
                }
            }
            CarriageCanvas(cabin) { drawFloor(palette, cabin, camera) }
            // 门、窗框、灯和窗外的裁剪路径都在同一块竖直墙面上。
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    onPlane(camera.wall(size.width / cabin.width)) { this@drawWithContent.drawContent() }
                },
            ) {
                CarriageWindows(
                    cabin, weather, isNight, palette.dark, { orbit().tilt }, travel,
                    scroll = { stillPhase ?: sceneryScroll },
                    clock = { if (reduceMotion) 0L else clockMs },
                    track = windowPosition?.track,
                    zodiac = zodiac,
                    firework = firework,
                    anchor = cabin.rowXFromHead(seating.ownColumn),
                    platform = platform,
                    isRunning = isRunning,
                    leftward = leftward,
                )
                CarriageCanvas(cabin) {
                    drawCabinShell(palette, cabin)
                    if (zodiac != null) drawFestivalKnots(cabin, palette.dark)
                }
                CarriageCanvas(cabin) {
                    val preview = previewDoorOpen?.coerceIn(0f, 1f)
                    drawCabinDoor(cabin.rearDoorX, preview ?: rearDoorOpen, palette)
                    drawCabinDoor(cabin.frontDoorX, preview ?: frontDoorOpen, palette)
                }
            }

            CarriageCanvas(cabin) {
                if (!embedded) drawLuggageRack(palette, cabin, camera, rackBags.coerceAtMost(2f * cabin.columnCount))
                drawCabinLuggage(palette, cabin, camera, if (previewSeats == null) suitcases else 1f)
            }

            // 座椅始终按深度从窗侧画到近侧，落座和起身只改变乘客的遮挡。
            val groups = seats.chunked(cabin.lanes.size)
            val primary = groups.map { group ->
                group.firstOrNull { it.second?.isSelf == true } ?: group.lastOrNull { it.second != null }
            }
            for ((laneIndex, row) in cabin.lanes.withIndex()) {
                val rowSeats = groups.map { it[laneIndex] }
                val outerEdge = cabin.lanes.getOrNull(laneIndex - 1)?.rear != row.rear
                val nextZ = cabin.lanes.getOrNull(laneIndex + 1)?.z ?: Float.POSITIVE_INFINITY
                CarriageCanvas(cabin) {
                    val view = camera
                    val now = clockMs
                    // 同排从两端往观察点画，左右转动时前排的头枕不能被远处的道具盖住。
                    var left = 0
                    var right = rowSeats.lastIndex
                    val nearest = laneIndex == cabin.lanes.lastIndex
                    val reveal = (view.reveal * 10f).coerceIn(0f, 1f)
                    val canvas = drawContext.canvas.nativeCanvas
                    // 进出过道的最后几帧也已是坐姿，和静止乘客共用侧视下的近侧坐垫。
                    fun atSeatDepth(position: CarriagePosition): CarriagePosition {
                        if (reveal == 1f || position.pose != SpiritPose.SEATED) return position
                        val near = cabin.lanes.last()
                        return position.copy(
                            z = lerp(near.z, position.z, reveal),
                            scale = lerp(near.scale, position.scale, reveal),
                        )
                    }
                    fun beginChairLayer(center: Offset, fade: Float) {
                        canvas.saveLayerAlpha(
                            center.x - (if (business) 76f else 46f), center.y - 48f,
                            center.x + (if (business) 46f else cabin.pitch), center.y + 49f,
                            (fade * 255).toInt(),
                        )
                    }
                    while (left <= right) {
                        val mid = (rowSeats[left].first.x + rowSeats[right].first.x) * 0.5f
                        val (slot, peer) = rowSeats[if (view.eyeX >= mid) left++ else right--]
                        val departure = preparing[slot.index]?.departure
                        val adjustment = if (departure == null) adjustments[slot.index] else null
                        val recline = reclineOf(slot.index)
                        val focus = primary[slot.column]?.first
                        // 侧视时主乘客、桌板和椅子共用同一深度。抬高视角再回到各自的票面位置。
                        val foreground = if (focus != null) focus == slot else nearest
                        val fade = if (foreground) 1f else reveal
                        if (fade == 0f) continue
                        val position = if (foreground && !nearest) atSeatDepth(slot.seated) else slot.seated
                        val seatBack = !business && slot.column < cabin.columnCount - 1
                        if (!view.visible(slot.x, position.z, if (seatBack) cabin.pitch else 54f + 22f * recline)) continue
                        val scale = position.scale * view.figureScale
                        val chair = model(
                            view, slot.x, 0f, position.z, scale,
                            depthScale = row.depthScale,
                        )
                        // 侧视时只保留最近座位的落影，拉高视角后再逐渐分开。
                        val shadowAlpha = if (foreground) 0.65f else view.reveal
                        if (shadowAlpha > 0f) onPlane(view.horizontal(0f)) {
                            val radius = 24f * view.figureScale
                            drawOval(
                                palette.shadow, Offset(slot.x - radius, position.z - radius),
                                Size(radius * 2f, radius * 2f), alpha = shadowAlpha,
                            )
                        }
                        val own = peer?.isSelf == true
                        val deferBack = peer != null && chair.backrestFacesViewer(recline)
                        // 只在侧视展开的最初几帧对整张椅子合成透明度，避免透出内部的面。
                        val fading = fade > 0f && fade < 1f
                        val center = if (fading) view.point(slot.x, -38f * scale, position.z) else null
                        if (center != null) beginChairLayer(center, fade)
                        val extension = departure?.trayAt(now) ?: adjustment?.tray ?: 0f
                        val carried = departure?.carriedActivity ?: adjustment?.currentActivity
                        // 新乘客入座的首帧早于调节协程，仍沿用过道中的握姿。
                        val boarding = carried == null && departure == null && peer?.activity?.item?.onTable == true
                        val packed = if (boarding) 1f else departure?.packedAt(now) ?: adjustment?.packed ?: 0f
                        val tray = if (!business || extension > 0f) {
                            SeatTrayTable(
                                chair, palette, extension, leftward,
                                body = if (extension > 0f && peer != null) SpiritAppearance.fromSeed(peer.avatarSeed).body else null,
                                packed = packed, laptop = carried?.usesLaptop == true,
                                seatBackPitch = if (seatBack) cabin.pitch / scale else null,
                            )
                        } else null
                        chair.drawSeat(palette, row.rear, own, outerEdge, deferBack, recline, leftward, tray)
                        if (peer != null) {
                            // 侧视时只裁剪会遮住本人的前景乘客，后排乘客先露出头部。
                            val top = if (focus != null && row.z > focus.row.z && view.reveal < 0.85f) {
                                view.point(slot.x, 0f, row.z).y + 20f - (view.reveal - 0.12f) * 178f
                            } else 0f
                            val bottom = if (focus != slot && view.reveal < 0.45f) {
                                val cutoff = -41.5f * (1f - view.reveal / 0.45f)
                                view.point(slot.x, cutoff, row.z).y
                            } else CABIN_HEIGHT
                            if (top < bottom) {
                                clipRect(top = top, bottom = bottom, right = cabin.width) {
                                    drawPassenger(
                                        view, peer, position, now, reduceMotion, headClockMs,
                                        isNight = palette.dark, recline = recline, tray = tray?.takeIf { extension > 0f },
                                        packed = packed, carriedActivity = if (boarding) peer.activity else carried,
                                        lower = departure?.lowerAt(now) ?: adjustment?.lower ?: 0f,
                                        rightArmFar = leftward,
                                    )
                                }
                            }
                        }
                        if (deferBack) chair.drawBackrest(palette, row.rear, own, recline)
                        chair.drawArmrest(palette, own = own, leftward = leftward, tray = tray)
                        if (fading) canvas.restore()
                    }

                    if (doorTransits.isEmpty() && walkingId == null) return@CarriageCanvas
                    fun drawWalker(peer: PassengerPeer, transit: CarriagePosition, carried: PassengerActivity? = null) {
                        val position = atSeatDepth(transit)
                        if ((laneIndex > 0 && position.z < row.z) || position.z >= nextZ) return
                        drawPassenger(view, peer, position, now, reduceMotion, headClockMs, isNight = palette.dark,
                            packed = if (carried != null) 1f else 0f, carriedActivity = carried, rightArmFar = leftward)
                        if (position.pose == SpiritPose.SEATED && (nearest || reveal > 0f)) {
                            val chair = model(
                                view, position.x, 0f, position.z, position.scale * view.figureScale,
                                depthScale = row.depthScale,
                            )
                            if (chair.backrestFacesViewer()) chair.drawBackrest(palette, row.rear, peer.isSelf)
                            chair.drawArmrest(palette, own = peer.isSelf, leftward = leftward)
                        }
                    }
                    for (transit in doorTransits) {
                        drawWalker(transit.peer, transit.position(now, cabin) ?: continue, transit.carriedActivity)
                    }
                    activePeers.firstOrNull { it.sessionId == walkingId }?.let { walker ->
                        val position = activeStroll?.let { evaluateStrollPosition(it, now, cabin) }
                            ?: CarriagePosition(cabin.seatCenter(1) - 12f, AISLE_Z, WALKER_SCALE, SpiritPose.WALKING, 0.22f)
                        drawWalker(walker, position)
                    }
                }
            }

            // 侧视时后排气泡像一摞对话，俯视时每一条都回到自己头顶。
            if (previewSeats == null) for (i in groups.indices) {
                val main = primary[i]?.first ?: continue
                val group = groups[i].filter { it.second != null }
                val others = group.filterNot { it.first == main }
                val far = group.first().first
                for ((index, pair) in (others + group.first { it.first == main }).withIndex()) {
                    val (slot, passenger) = pair
                    val peer = passenger ?: continue
                    val depth = others.size - index
                    val labelWidth = if (depth == 0) 59f else 55f
                    val insideBank = slot.row != cabin.lanes.first { it.rear == slot.row.rear }
                    PassengerLabel(
                        peer = peer,
                        ownFocusName = ownFocusName,
                        palette = palette,
                        tailDirection = {
                            if (!insideBank) 0f else if (leftward) camera.reveal else -camera.reveal
                        },
                        modifier = Modifier
                            .offset(unit * (slot.x - labelWidth / 2f), unit * 100f)
                            .size(unit * labelWidth, unit * 24f)
                            .graphicsLayer {
                                val view = camera
                                val lift = view.reveal
                                val recline = reclineOf(slot.index)
                                val scale = slot.row.scale * view.figureScale
                                val headX = slot.x - 23f * recline * scale
                                val head = view.point(headX, -78f * scale, slot.row.z)
                                val next = view.point(headX + cabin.pitch, -78f * scale, slot.row.z)
                                val projected = ((next.x - head.x) / cabin.pitch).coerceIn(0.57f, 0.68f)
                                val shrink = lerp(1f - 0.035f * depth, projected, lift)
                                scaleX = if (leftward) -shrink else shrink
                                scaleY = shrink
                                val front = groups[i].last().first
                                val stackTip = if (business) front.headTop(view) else minOf(main.headTop(view), far.headTop(view))
                                val stackX = if (business) {
                                    val shift = 23f * reclineOf(main.index) * view.figureScale
                                    view.point(front.x - shift, -78f * view.figureScale, front.row.z).x
                                } else head.x
                                // 前景压住第二颗气泡的下缘，越往后越紧凑，斜拖后完全分开。
                                val rise = if (business) 20f * depth else when (depth) {
                                    0 -> 0f
                                    1 -> 16f
                                    2 -> 28f + 5f * platformReveal
                                    3 -> 39.5f
                                    else -> 50.5f
                                }
                                val stagger = when (depth) {
                                    0 -> 0f
                                    1 -> 9f
                                    2 -> -7f
                                    3 -> 10f
                                    else -> -5f
                                }
                                // 内侧气泡指向本人的膝盖。普通座排距更短，避免跨过桌面指到前排。
                                val anchor = if (insideBank) {
                                    val offset = if (business) 37f else 12f
                                    view.point(headX + offset, -64f * scale, slot.row.z)
                                } else {
                                    Offset(head.x, slot.headTop(view) + 2f)
                                }
                                val tip = lerp(stackTip - rise, anchor.y, lift)
                                val x = lerp(stackX + stagger, anchor.x, lift)
                                val top = 2f
                                translationX = (x - slot.x) * unit.toPx()
                                translationY = (tip.coerceAtLeast(top + 24f * shrink) - 12f * shrink - 112f) * unit.toPx()
                                val visibility = if (depth < 3) 1f else 1f - platformReveal * (1f - lift)
                                alpha = visibility * (1f - depth * 0.07f * (1f - lift))
                            },
                    )
                }
            }
        }


        // 未登录和断网时，保留原来的入口。
        when (syncState) {
            is PassengerSyncState.RequiresLogin -> {
                val interaction = remember { MutableInteractionSource() }
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .pressScale(interaction)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = onNavigateToAuth,
                        ),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shadowElevation = 3.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.companion_login_prompt),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            is PassengerSyncState.Offline -> {
                if (syncState.lastSnapshot == null) {
                    val interaction = remember { MutableInteractionSource() }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .pressScale(interaction)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = onRetry,
                            ),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                        shadowElevation = 2.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.companion_offline),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            else -> Unit
        }
    }
}

@Composable
private fun TrainCounter(total: Int, palette: CarriagePalette) {
    Surface(
        shape = CircleShape,
        color = palette.bubble.copy(alpha = 0.94f),
        contentColor = palette.bubbleText,
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Default.Groups, null, Modifier.size(15.dp))
            Text(
                stringResource(R.string.companion_train_total, total),
                modifier = Modifier.railNumberMotion(total),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun PassengerLabel(
    peer: PassengerPeer,
    ownFocusName: String?,
    palette: CarriagePalette,
    modifier: Modifier,
    tailDirection: () -> Float,
) {
    val color = if (peer.isSelf) palette.selfBubble else palette.bubble
    // 仅本人的气泡使用本机旅程中的原名，其余乘客始终显示固定类别。
    val label = if (peer.isSelf && !ownFocusName.isNullOrBlank()) ownFocusName else peer.groupNickname ?: peer.activity.label
    val longName = peer.isSelf && label.length > 6
    BoxWithConstraints(modifier, contentAlignment = Alignment.BottomCenter) {
        val unit = maxWidth / 60f
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = CircleShape, color = color) {
                Box(
                    Modifier.widthIn(max = unit * 60f).height(unit * 20f).padding(horizontal = unit * 6f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.testTag("passenger-label-${peer.sessionId}").then(
                            if (longName && !LocalReduceMotion.current) Modifier.basicMarquee() else Modifier,
                        ),
                        color = if (peer.isSelf) palette.selfText else palette.bubbleText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            lineHeight = TextUnit.Unspecified,
                            letterSpacing = 0.sp,
                        ),
                        autoSize = TextAutoSize.StepBased(4.sp, 10.5.sp, 0.5.sp),
                        maxLines = if (longName && LocalReduceMotion.current) 2 else 1,
                    )
                }
            }
            BubbleTip(Modifier.size(unit * 8f, unit * 3.5f), color, tailDirection)
        }
    }
}

@Composable
private fun BubbleTip(modifier: Modifier, color: Color, direction: () -> Float) {
    Canvas(modifier) {
        val shift = direction() * size.width
        val tip = Path().apply {
            moveTo(shift, -1f)
            lineTo(size.width + shift, -1f)
            quadraticTo(size.width * 0.5f + shift * 2.15f, size.height * 1.8f, shift, -1f)
            close()
        }
        drawPath(tip, color)
    }
}

internal data class CarriagePosition(
    val x: Float,
    val z: Float,
    val scale: Float,
    val pose: SpiritPose,
    val walkPhase: Float = 0f,
    val leftward: Boolean = false,
)

private fun CarriageSeatSlot.headTop(view: CarriageCamera): Float {
    val scale = row.scale * view.figureScale
    val center = view.point(x, -78f * scale, row.z)
    val edge = view.point(x - 23f * scale, -75f * scale, row.z - 19f * scale)
    return minOf(center.y - 3f, edge.y - 1f)
}

private fun CarriageSeatSlot.approach(fraction: Float, phase: Float): CarriagePosition {
    val t = fraction.coerceIn(0f, 1f)
    return CarriagePosition(
        x = x,
        z = lerp(AISLE_Z, row.z, t),
        scale = lerp(WALKER_SCALE, row.scale, t),
        pose = if (t > 0.78f) SpiritPose.SEATED else SpiritPose.WALKING,
        walkPhase = phase,
    )
}

internal fun DoorTransitAnimation.position(now: Long, cabin: CarriageLayout): CarriagePosition? {
    val seatSlot = cabin.seatForTicket(seatIndex)
    val fromSeat = fromSeatIndex?.let(cabin::seatForTicket)
    val elapsed = now - startMs
    // 尚在原座收拾的乘客只由座椅层绘制，不能再叠一位已经坐直的乘客。
    if (departure != null && elapsed < 0L) return null
    if (fromSeat != null) {
        if (elapsed <= 0L) return fromSeat.seated
        val fraction = (elapsed.toFloat() / durationMs).coerceIn(0f, 1f)
        val phase = fraction * 4f
        return when {
            fraction < 0.23f -> fromSeat.approach(1f - fraction / 0.23f, phase)
            fraction > 0.77f -> seatSlot.approach((fraction - 0.77f) / 0.23f, phase)
            else -> CarriagePosition(
                lerp(fromSeat.x, seatSlot.x, (fraction - 0.23f) / 0.54f),
                AISLE_Z, WALKER_SCALE, SpiritPose.WALKING, phase, leftward = seatSlot.x < fromSeat.x,
            )
        }
    }
    if (elapsed < 0L) return if (isBoarding) null else seatSlot.seated
    if (elapsed >= durationMs) return if (isBoarding) seatSlot.seated else null
    val progress = elapsed.toFloat() / durationMs
    val t = if (isBoarding) progress else 1f - progress
    val phase = progress * 4.5f
    // 前门到座位、座位到后门都沿 -x 走。车门不随座距拉伸，先把座位映射到实景再插值。
    val doorX = if (isBoarding) cabin.frontDoorX else cabin.rearDoorX
    val aisleX = doorX + if (isBoarding) -19f else 19f
    return when {
        t < 0.16f -> {
            val step = t / 0.16f
            CarriagePosition(
                lerp(doorX, aisleX, step), lerp(cabin.wallZ, AISLE_Z, step),
                lerp(0.82f, WALKER_SCALE, step), SpiritPose.WALKING, phase, leftward = true,
            )
        }
        t < 0.8f -> CarriagePosition(
            lerp(aisleX, seatSlot.x, (t - 0.16f) / 0.64f), AISLE_Z, WALKER_SCALE,
            SpiritPose.WALKING, phase, leftward = true,
        )
        else -> seatSlot.approach((t - 0.8f) / 0.2f, phase)
    }
}

private fun evaluateStrollPosition(stroll: AisleStrollAnimation, nowMs: Long, cabin: CarriageLayout): CarriagePosition {
    val seatSlot = cabin.seatForTicket(stroll.seatIndex)
    val targetX = cabin.rowXFromHead(stroll.targetRow.coerceAtMost(cabin.columnCount - 1)) + 15f
    val elapsed = (nowMs - stroll.startMs).coerceAtLeast(0L)
    val returnAt = stroll.walkOutMs + stroll.pauseMs
    val t = when {
        elapsed < stroll.walkOutMs -> elapsed.toFloat() / stroll.walkOutMs
        elapsed < returnAt -> return CarriagePosition(targetX, AISLE_Z, WALKER_SCALE, SpiritPose.STANDING)
        else -> 1f - (elapsed - returnAt).toFloat() / stroll.walkBackMs
    }
    if (t < 0.28f) return seatSlot.approach(1f - t / 0.28f, t * 4f)
    return CarriagePosition(
        lerp(seatSlot.x, targetX, (t - 0.28f) / 0.72f),
        AISLE_Z, WALKER_SCALE, SpiritPose.WALKING, t * 4f,
        leftward = (targetX < seatSlot.x) != (elapsed >= returnAt),
    )
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
