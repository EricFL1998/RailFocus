package com.hsr.railfocus.ui.focus

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.StationFactsProvider
import com.hsr.railfocus.domain.model.journey.JourneyProgress
import com.hsr.railfocus.domain.service.DestinationCalculator
import com.hsr.railfocus.domain.service.DestinationOption
import com.hsr.railfocus.domain.service.JourneyTimerService
import com.hsr.railfocus.domain.service.JourneyEndRequests
import com.hsr.railfocus.domain.usecase.CancelJourneyUseCase
import com.hsr.railfocus.domain.usecase.CompleteJourneyUseCase
import com.hsr.railfocus.domain.usecase.StartJourneyUseCase
import com.hsr.railfocus.domain.usecase.GetMemoryRecallUseCase
import com.hsr.railfocus.domain.usecase.GetWindowSceneryUseCase
import android.content.Context
import android.content.Intent
import com.hsr.railfocus.service.FocusTimerService
import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.data.repository.FocusTypeRepository
import com.hsr.railfocus.data.repository.JourneyRepository
import com.hsr.railfocus.data.repository.JournalRepository
import com.hsr.railfocus.data.repository.PassengerSyncCoordinator
import com.hsr.railfocus.domain.model.PassengerSyncState
import com.hsr.railfocus.util.JournalImageManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

// 恢复旅程和计时器更新沿用同一份区间信息，保证站名、位置和行驶状态同步。
private fun FocusSessionUiState.withJourneyProgress(progress: JourneyProgress?) = copy(
    overallProgress = progress?.overallProgress ?: 0f,
    // 停站时计时器可能已切到下一区间，界面仍显示刚走完的进度。
    legProgress = if (progress?.isDwelling == true) 1f else progress?.progressInSegment ?: 0f,
    legDistanceKm = progress?.currentSegmentTotalDistance ?: 0f,
    lastStationIndex = progress?.completedStations?.lastIndex?.coerceAtLeast(0) ?: 0,
    currentStation = progress?.currentSegmentStartStation,
    nextStation = progress?.nextStation,
    currentSpeed = progress?.currentSpeed ?: 0f,
    distanceTraveledKm = progress?.distanceTraveled ?: 0f,
    isApproachingStation = progress?.isApproachingStation == true,
    isDwelling = progress?.isDwelling == true,
)

/**
 * 专注页面 ViewModel
 *
 * 负责：
 * 1. 从导航参数恢复目的地和路径信息
 * 2. 启动/暂停/恢复/停止专注计时器
 * 3. 收集计时器状态、进度、到站事件并更新 UI
 * 4. 完成或停止时持久化旅程记录
 */
@HiltViewModel
class FocusSessionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @param:ApplicationContext private val context: Context,
    private val timerService: JourneyTimerService,
    private val startJourneyUseCase: StartJourneyUseCase,
    private val completeJourneyUseCase: CompleteJourneyUseCase,
    private val cancelJourneyUseCase: CancelJourneyUseCase,
    private val journeyRepository: JourneyRepository,
    private val journalRepository: JournalRepository,
    private val focusTypeRepository: FocusTypeRepository,
    private val getMemoryRecallUseCase: GetMemoryRecallUseCase,
    private val preferencesRepository: com.hsr.railfocus.data.preferences.UserPreferencesRepository,
    private val railGraph: RailGraph,
    private val passengerSyncCoordinator: PassengerSyncCoordinator,
    private val destinationCalculator: DestinationCalculator,
    getWindowScenery: GetWindowSceneryUseCase,
    endRequests: JourneyEndRequests,
) : ViewModel() {

    companion object {
        const val ARG_DESTINATION_JSON = "destinationJson"
        private const val LEGACY_ARG_DESTINATION_JSON = "destination_json"
    }

    private val _uiState = MutableStateFlow(FocusSessionUiState())
    val uiState: StateFlow<FocusSessionUiState> = _uiState.asStateFlow()

    // 初始空状态不代表旅程恢复检查已结束。
    private val _startedIdle = MutableStateFlow(false)
    val startedIdle: StateFlow<Boolean> = _startedIdle.asStateFlow()

    internal val windowScenery = uiState
        .map { it.windowRoute() }
        .distinctUntilChanged()
        .map { stops ->
            withContext(Dispatchers.Default) {
                val legs = stops.zipWithNext().ifEmpty { listOf(stops.first() to null) }
                WindowRoute(legs, legs.map { (from, to) -> getWindowScenery(from, to) })
            }
        }
        .combine(uiState) { route, state -> route.position(state) }
        .filterNotNull()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), null)

    /** 同车乘客异步同步状态（强制登录门禁；断网优雅降级，不影响本地计时） */
    val passengerSyncState: StateFlow<PassengerSyncState> = passengerSyncCoordinator.syncState

    suspend fun watchCarriage() = passengerSyncCoordinator.watchCarriage()

    fun refreshCompanionRoom() {
        passengerSyncCoordinator.requestImmediateSync()
    }

    val hasJournalEntries = journalRepository.observeHasEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val focusDensity: StateFlow<String> = preferencesRepository.focusDensity
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "standard")

    val keepScreenOnEnabled: StateFlow<Boolean> = preferencesRepository.keepScreenOnEnabled
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = true,
        )

    val ambientSoundEnabled: StateFlow<Boolean> = preferencesRepository.ambientSoundEnabled
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = false,
        )

    fun toggleAmbientSound() {
        viewModelScope.launch {
            val current = preferencesRepository.ambientSoundEnabled.first()
            preferencesRepository.setAmbientSoundEnabled(!current)
        }
    }

    /** 防止完成/取消被重复处理（StateFlow 重放、多次点击等） */
    private var hasFinished: Boolean = false

    /** 上次写入检查点的剩余秒数（常规模式）或已行进秒数（Just Go 模式） */
    private var lastCheckpointRemaining: Int = -1
    private var lastCheckpointStationCount: Int = 0

    init {
        addCloseable(endRequests.bind { end ->
            val current = _uiState.value
            if (current.journeyId != end.journeyId || hasFinished || current.isCompleted || current.isStopped) {
                return@bind false
            }
            hasFinished = true
            if (end.alighting != null) {
                showJustGoTicket(end.alighting)
            } else {
                passengerSyncCoordinator.stopSession()
                _uiState.update {
                    it.copy(
                        isStopped = true, isPaused = false, delayMinutes = end.delayMinutes,
                        elapsedSeconds = end.elapsedSeconds,
                        remainingSeconds = (it.totalSeconds - end.elapsedSeconds).coerceAtLeast(0),
                    )
                }
            }
            true
        })
        viewModelScope.launch {
            // 1. 优先恢复数据库中记录为 ACTIVE 的旅程（进程被杀后的恢复）
            val active = journeyRepository.getActiveJourney()
            if (active != null) {
                restoreFromRecord(active)
                return@launch
            }

            // 2. 检查是否刚刚在后台完成了旅程，恢复已完成状态以展示完成卡片
            if (timerService.state.value is JourneyTimerService.TimerState.Completed) {
                recoverCompletedSession()
                return@launch
            }

            // 3. Recover from SavedStateHandle if present (supports both typed route & legacy key)
            val destination: DestinationOption? = (
                savedStateHandle.get<String>(ARG_DESTINATION_JSON)
                    ?: savedStateHandle.get<String>(LEGACY_ARG_DESTINATION_JSON)
                )?.let { DestinationOption.fromJson(it) }

            if (destination != null) {
                startJourney(destination)
            } else if (timerService.state.value !is JourneyTimerService.TimerState.Idle) {
                // 3. Check if timer service is already running (e.g. returning to Home while session is active)
                recoverExistingSession()
            } else {
                _startedIdle.value = true
            }
        }
        observeTimer()
        observeStationFacts()
        observeStationMemories()
    }

    /**
     * Start a new journey journey
     */
    fun startJourney(
        destination: DestinationOption,
        focusType: FocusType? = null,
        seatNumber: String? = null,
        carriageNumber: String? = null,
        scheduledStartEpochMs: Long? = null,
        reservedJourneyId: String? = null,
    ) {
        if (destination.isJustGo) {
            startJustGoJourney(
                startStation = destination.pathStations.firstOrNull() ?: destination.station,
                focusType = focusType,
                seatNumber = seatNumber,
                carriageNumber = carriageNumber,
            )
            return
        }

        val path = PathResult(
            path = destination.pathStations,
            totalDurationMin = destination.travelTimeMinutes,
            totalDistanceKm = destination.distance,
            edges = destination.pathEdges,
        )

        val totalSeconds = destination.travelTimeMinutes * 60
        val assignedCarriage = carriageNumber ?: randomCarriageForCoach(HsrCoachClass.SECOND).toString()
        val nowMillis = System.currentTimeMillis()
        val localStart = scheduledStartEpochMs ?: nowMillis
        val elapsedAtStart = ((nowMillis - localStart).coerceAtLeast(0L) / 1000L)
            .coerceAtMost(totalSeconds.toLong()).toInt()

        _uiState.update {
            it.copy(
                journeyId = null,
                isRestored = false,
                restoredDestinationJson = "",
                startStation = destination.pathStations.firstOrNull() ?: Station.DEFAULT,
                endStation = destination.station,
                path = path,
                routeSegments = emptyList(),
                remainingSeconds = totalSeconds - elapsedAtStart,
                totalSeconds = totalSeconds,
                elapsedSeconds = elapsedAtStart,
                isJustGo = false,
                legProgress = 0f,
                legDistanceKm = 0f,
                lastStationIndex = 0,
                isDwelling = false,
                reachedStations = emptyList(),
                distanceTraveledKm = 0f,
                isApproachingStation = false,
                sessionStartTimeMillis = localStart,
                isCompleted = false,
                companions = null,
                stationFact = null,
                stationMemories = null,
                journal = null,
                isStopped = false,
                focusType = focusType,
                seatNumber = seatNumber,
                carriageNumber = assignedCarriage,
                error = null,
            )
        }
        hasFinished = false
        lastCheckpointRemaining = -1
        lastCheckpointStationCount = 0

        if (elapsedAtStart > 0) {
            timerService.restoreProgress(path, totalSeconds, totalSeconds - elapsedAtStart, viewModelScope)
        } else timerService.startWithProgress(path, totalSeconds, viewModelScope)

        val startStn = destination.pathStations.firstOrNull() ?: Station.DEFAULT
        passengerSyncCoordinator.startSession(
            seatClass = _uiState.value.coach.seatClass,
            startStationName = startStn.name,
            endStationName = destination.station.name,
            currentStationName = startStn.name,
            nextStationName = destination.pathStations.getOrNull(1)?.name ?: destination.station.name,
            lineKey = path.edges.firstOrNull()?.lineName,
            focusType = focusType,
        )

        // 按需异步加载真实铁路物理折线（< 1ms），同步更新地图渲染与跨城天气插值
        if (path.path.size >= 2) {
            viewModelScope.launch {
                val segments = runCatching { railGraph.getRouteSegmentGeometries(path.path) }
                    .getOrDefault(emptyList())
                if (segments.isNotEmpty() && _uiState.value.path == path) {
                    _uiState.update { it.copy(routeSegments = segments) }
                    timerService.updateSegmentGeometries(segments)
                }
            }
        }

        // 立即以 ACTIVE 状态落库，作为进程被杀后的恢复依据
        viewModelScope.launch {
            try {
                val record = startJourneyUseCase(
                    startStation = destination.pathStations.firstOrNull() ?: Station.DEFAULT,
                    endStation = destination.station,
                    path = path,
                    plannedDurationMin = totalSeconds / 60,
                    actualDurationMin = 0,
                    status = com.hsr.railfocus.domain.model.JourneyStatus.ACTIVE,
                    focusType = focusType?.displayName,
                    seatNumber = seatNumber,
                    carriageNumber = assignedCarriage,
                    completedAt = null,
                    reservedJourneyId = reservedJourneyId,
                    startedAtMs = scheduledStartEpochMs,
                )
                _uiState.update { it.copy(journeyId = record.id) }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message) }
            }
        }
    }

    private fun startJustGoJourney(
        startStation: Station,
        focusType: FocusType?,
        seatNumber: String?,
        carriageNumber: String?,
    ) {
        val assignedCarriage = carriageNumber ?: randomCarriageForCoach(HsrCoachClass.SECOND).toString()
        val nowMillis = System.currentTimeMillis()
        val initialPath = PathResult(
            path = listOf(startStation),
            totalDurationMin = 0,
            totalDistanceKm = 0.0,
            edges = emptyList(),
        )

        _uiState.update {
            it.copy(
                journeyId = null,
                isRestored = false,
                restoredDestinationJson = "",
                startStation = startStation,
                endStation = startStation,
                path = initialPath,
                routeSegments = emptyList(),
                remainingSeconds = 0,
                totalSeconds = 0,
                elapsedSeconds = 0,
                isJustGo = true,
                legProgress = 0f,
                legDistanceKm = 0f,
                lastStationIndex = 0,
                reachedStations = emptyList(),
                distanceTraveledKm = 0f,
                isApproachingStation = false,
                sessionStartTimeMillis = nowMillis,
                isCompleted = false,
                companions = null,
                stationFact = null,
                stationMemories = null,
                journal = null,
                isStopped = false,
                isPaused = false,
                isDwelling = false,
                focusType = focusType,
                seatNumber = seatNumber,
                carriageNumber = assignedCarriage,
                error = null,
            )
        }
        hasFinished = false
        lastCheckpointRemaining = -1
        lastCheckpointStationCount = 0

        timerService.startOpenEnded(startStation = startStation, scope = viewModelScope)

        passengerSyncCoordinator.startSession(
            seatClass = _uiState.value.coach.seatClass,
            startStationName = startStation.name,
            endStationName = "???",
            currentStationName = startStation.name,
            nextStationName = "???",
            lineKey = null,
            focusType = focusType,
        )

        // plannedDurationMin = 0 标识 Just Go 开放式进行中旅程，便于进程被杀后恢复
        viewModelScope.launch {
            try {
                val record = startJourneyUseCase(
                    startStation = startStation,
                    endStation = startStation,
                    path = initialPath,
                    plannedDurationMin = 0,
                    actualDurationMin = 0,
                    status = com.hsr.railfocus.domain.model.JourneyStatus.ACTIVE,
                    focusType = focusType?.displayName,
                    seatNumber = seatNumber,
                    carriageNumber = assignedCarriage,
                    completedAt = null,
                )
                _uiState.update { it.copy(journeyId = record.id) }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message) }
            }
        }
    }

    /**
     * 从数据库记录恢复进行中的旅程。
     */
    private suspend fun restoreFromRecord(record: com.hsr.railfocus.domain.model.JourneyRecord) {
        val restoredFocusType = resolveFocusTypeByName(record.focusType)
        val restoredSegments = if (record.path.path.size >= 2) {
            runCatching { railGraph.getRouteSegmentGeometries(record.path.path) }.getOrDefault(emptyList())
        } else emptyList()
        // 进程仍在运行时，重复恢复相同进度不会触发 StateFlow 再次发送。
        val progress = timerService.progress.value?.takeIf { timerService.getCurrentPath() == record.path }

        if (record.plannedDurationMin == 0) {
            val elapsed = (record.remainingSec ?: 0).coerceAtLeast(0)
            val destination = DestinationOption.justGo(record.startStation)
            _uiState.update {
                it.copy(
                    journeyId = record.id,
                    isRestored = true,
                    restoredDestinationJson = destination.toJson(),
                    startStation = record.startStation,
                    endStation = record.endStation,
                    path = record.path,
                    routeSegments = restoredSegments,
                    remainingSeconds = 0,
                    totalSeconds = 0,
                    elapsedSeconds = elapsed,
                    isJustGo = true,
                    reachedStations = progress?.completedStations?.drop(1).orEmpty(),
                    sessionStartTimeMillis = record.createdAt,
                    isCompleted = false,
                    isStopped = false,
                    isPaused = false,
                    focusType = restoredFocusType,
                    seatNumber = record.seatNumber,
                    carriageNumber = record.carriageNumber,
                    error = null,
                ).withJourneyProgress(progress)
            }
            hasFinished = false
            lastCheckpointRemaining = elapsed
            lastCheckpointStationCount = record.path.path.size
            timerService.restoreOpenEnded(record.path, elapsed, viewModelScope, restoredSegments)
            passengerSyncCoordinator.startSession(
                seatClass = _uiState.value.coach.seatClass,
                startStationName = record.startStation.name,
                endStationName = "???",
                currentStationName = record.startStation.name,
                nextStationName = record.path.path.lastOrNull()?.name ?: "???",
                lineKey = record.path.edges.lastOrNull()?.lineName,
                focusType = restoredFocusType,
            )
            return
        }

        val totalSeconds = record.plannedDurationMin * 60
        val remaining = (record.remainingSec ?: totalSeconds).coerceIn(0, totalSeconds)
        val destination = DestinationOption(
            station = record.endStation,
            travelTimeMinutes = record.plannedDurationMin,
            distance = record.path.totalDistanceKm,
            recommendationScore = 0.0,
            pathEdges = record.path.edges,
            pathStations = record.path.path,
            isVisited = false,
        )

        _uiState.update {
            it.copy(
                journeyId = record.id,
                isRestored = true,
                restoredDestinationJson = destination.toJson(),
                startStation = record.startStation,
                endStation = record.endStation,
                path = record.path,
                routeSegments = restoredSegments,
                remainingSeconds = remaining,
                totalSeconds = totalSeconds,
                elapsedSeconds = (totalSeconds - remaining).coerceAtLeast(0),
                isJustGo = false,
                sessionStartTimeMillis = record.createdAt,
                isCompleted = false,
                companions = null,
                isStopped = false,
                isPaused = false,
                focusType = restoredFocusType,
                seatNumber = record.seatNumber,
                carriageNumber = record.carriageNumber,
                error = null,
            ).withJourneyProgress(progress)
        }
        hasFinished = false
        lastCheckpointRemaining = remaining
        lastCheckpointStationCount = record.path.path.size

        timerService.restoreProgress(record.path, totalSeconds, remaining, viewModelScope, restoredSegments)
        passengerSyncCoordinator.startSession(
            seatClass = _uiState.value.coach.seatClass,
            startStationName = record.startStation.name,
            endStationName = record.endStation.name,
            currentStationName = record.startStation.name,
            nextStationName = record.path.path.getOrNull(1)?.name ?: record.endStation.name,
            lineKey = record.path.edges.firstOrNull()?.lineName,
            focusType = restoredFocusType,
        )
    }

    private fun recoverExistingSession() {
        val progress = timerService.progress.value ?: return
        val remaining = timerService.getRemainingSeconds()

        // We don't have the full DestinationOption here, but we can reconstruct enough for UI
        // In a real app, we might want to persist the destination JSON in the service or a DB
        _uiState.update {
            it.copy(
                startStation = progress.currentSegmentStartStation ?: Station.DEFAULT,
                endStation = progress.nextStation ?: Station.DEFAULT,
                path = null, // Path might be missing if we don't persist it
                remainingSeconds = remaining,
                totalSeconds = remaining, // Approximation
                isRestored = true
            ).withJourneyProgress(progress)
        }
        val curName = progress.currentSegmentStartStation?.name.orEmpty()
        val nextName = progress.nextStation?.name.orEmpty()
        if (curName.isNotBlank() || nextName.isNotBlank()) {
            passengerSyncCoordinator.startSession(
                seatClass = _uiState.value.coach.seatClass,
                startStationName = curName.ifBlank { nextName },
                endStationName = nextName.ifBlank { curName },
                currentStationName = curName,
                nextStationName = nextName,
                lineKey = null,
                focusType = _uiState.value.focusType,
            )
        }
    }

    private suspend fun recoverCompletedSession() {
        val path = timerService.getCurrentPath()
        val history = journeyRepository.getJourneyHistoryFlow().first()
        val latest = history.firstOrNull()
        val startStation = path?.path?.firstOrNull() ?: latest?.startStation ?: Station.DEFAULT
        val endStation = path?.path?.lastOrNull() ?: latest?.endStation ?: Station.DEFAULT
        val totalSec = latest?.let { it.plannedDurationMin * 60 } ?: 0
        val existingJournal = latest?.id?.let { journalRepository.getByJourneyId(it) }
        val resolvedFocusType = resolveFocusTypeByName(latest?.focusType)
        val resolvedPath = path ?: latest?.path
        val completedSegments = if (resolvedPath != null && resolvedPath.path.size >= 2) {
            runCatching { railGraph.getRouteSegmentGeometries(resolvedPath.path) }.getOrDefault(emptyList())
        } else emptyList()

        _uiState.update {
            it.copy(
                journeyId = latest?.id,
                isRestored = true,
                startStation = startStation,
                endStation = endStation,
                path = resolvedPath,
                routeSegments = completedSegments,
                remainingSeconds = 0,
                totalSeconds = totalSec,
                sessionStartTimeMillis = latest?.createdAt ?: System.currentTimeMillis(),
                isCompleted = true,
                delayMinutes = latest?.delayMinutes ?: timerService.delayMinutes,
                focusType = resolvedFocusType,
                seatNumber = latest?.seatNumber,
                carriageNumber = latest?.carriageNumber,
                journal = existingJournal,
            )
        }
    }

    private suspend fun resolveFocusTypeByName(displayName: String?): FocusType? {
        if (displayName.isNullOrBlank()) return null
        val allTypes = runCatching { focusTypeRepository.getFocusTypesFlow().first() }
            .getOrDefault(FocusType.DEFAULT_LIST)
        return allTypes.find { it.displayName == displayName }
            ?: FocusType.DEFAULT_LIST.find { it.displayName == displayName }
    }

    /** 常规到站、漫游下车和恢复完成页都等旅程 ID 确定后再读取本站手账。 */
    private fun observeStationMemories() {
        viewModelScope.launch {
            uiState.map { state ->
                if (state.isCompleted && state.journeyId != null) state.journeyId to state.endStation.id else null
            }.distinctUntilChanged().collectLatest { arrival ->
                val (journeyId, stationId) = arrival ?: return@collectLatest
                val memories = try {
                    withContext(Dispatchers.Default) { getMemoryRecallUseCase(stationId, journeyId) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // 读取旧页失败不影响本趟书写。
                    return@collectLatest
                }
                _uiState.update {
                    if (it.isCompleted && it.journeyId == journeyId && it.endStation.id == stationId) {
                        it.copy(stationMemories = memories)
                    } else it
                }
            }
        }
    }

    private fun observeTimer() {
        timerService.state
            .onEach { state ->
                when (state) {
                    is JourneyTimerService.TimerState.Running -> {
                        if (state.isOpenEnded) {
                            _uiState.update {
                                it.copy(
                                    remainingSeconds = state.remainingSeconds,
                                    elapsedSeconds = state.elapsedSeconds,
                                    isJustGo = true,
                                    isPaused = false,
                                    isCompleted = false,
                                )
                            }
                            checkpointOpenEnded(state.elapsedSeconds)
                        } else {
                            _uiState.update {
                                it.copy(
                                    remainingSeconds = state.remainingSeconds,
                                    elapsedSeconds = state.elapsedSeconds,
                                    isPaused = false,
                                    isCompleted = false,
                                )
                            }
                            checkpointRemaining(state.remainingSeconds)
                        }
                    }
                    is JourneyTimerService.TimerState.Paused -> {
                        _uiState.update { it.copy(isPaused = true) }
                        if (_uiState.value.isJustGo) {
                            checkpointOpenEnded(_uiState.value.elapsedSeconds, force = true)
                        } else {
                            checkpointRemaining(_uiState.value.remainingSeconds)
                        }
                    }
                    is JourneyTimerService.TimerState.Completed -> {
                        // Just Go 模式由 completeJustGo() 显式结算并展示揭晓车票，不重复走倒计时自动完结流程
                        if (_uiState.value.isJustGo) return@onEach
                        val startedAt = _uiState.value.sessionStartTimeMillis
                        val currentDelay = timerService.delayMinutes
                        _uiState.update { it.copy(isCompleted = true, delayMinutes = currentDelay) }
                        passengerSyncCoordinator.stopSession { companions ->
                            _uiState.update {
                                if (it.isCompleted && it.sessionStartTimeMillis == startedAt) {
                                    it.copy(companions = companions)
                                } else it
                            }
                        }
                        finishJourney(com.hsr.railfocus.domain.model.JourneyStatus.COMPLETED)
                        saveLastLocation()
                        if (FocusTimerService.isUserViewingApp(context)) {
                            // 仅在应用位于前台且已解锁展示完成卡片时撤掉"已到达"通知并停止服务；
                            // 锁屏/后台场景交由 FocusTimerService 弹出到站通知后自行结束，避免提前终止服务吞掉通知。
                            dismissCompletionNotification()
                            context.stopService(Intent(context, FocusTimerService::class.java))
                        }
                    }
                    else -> { /* Idle */ }
                }
            }
            .launchIn(viewModelScope)

        timerService.progress
            .onEach { progress ->
                if (progress != null) {
                    _uiState.update { it.withJourneyProgress(progress) }
                    val curStation = progress.currentSegmentStartStation
                    val nextStation = progress.nextStation
                    val currentLine = _uiState.value.path?.edges?.firstOrNull { edge ->
                        (curStation != null && edge.from.id == curStation.id) &&
                            (nextStation == null || edge.to.id == nextStation.id)
                    }?.lineName
                    passengerSyncCoordinator.updateProgress(
                        currentStationName = curStation?.name,
                        nextStationName = nextStation?.name,
                        lineKey = currentLine,
                        isPaused = _uiState.value.isPaused,
                    )
                } else {
                    _uiState.update { it.copy(legDistanceKm = 0f) }
                }
            }
            .launchIn(viewModelScope)

        timerService.livePath
            .onEach { path ->
                if (path != null && _uiState.value.isJustGo && !_uiState.value.isCompleted) {
                    _uiState.update { it.copy(path = path) }
                }
            }
            .launchIn(viewModelScope)

        timerService.liveSegmentGeometries
            .onEach { segments ->
                if (segments.isNotEmpty() && _uiState.value.isJustGo && !_uiState.value.isCompleted) {
                    _uiState.update { it.copy(routeSegments = segments) }
                }
            }
            .launchIn(viewModelScope)

        timerService.reachedStations
            .onEach { reached ->
                if (_uiState.value.isJustGo && !_uiState.value.isCompleted) {
                    _uiState.update { it.copy(reachedStations = reached) }
                }
            }
            .launchIn(viewModelScope)
    }

    /**
     * Just Go 模式检查点：每 10 秒或新延伸出站次时把动态路径与已专注秒数持久化。
     */
    private fun checkpointOpenEnded(elapsedSeconds: Int, force: Boolean = false) {
        val state = _uiState.value
        val journeyId = state.journeyId ?: return
        val path = state.path ?: return
        val stationCount = path.path.size
        val enoughTime = lastCheckpointRemaining < 0 || (elapsedSeconds - lastCheckpointRemaining) >= 10
        val routeGrew = stationCount != lastCheckpointStationCount
        if (!force && !enoughTime && !routeGrew) return
        lastCheckpointRemaining = elapsedSeconds
        lastCheckpointStationCount = stationCount
        val endId = path.path.lastOrNull()?.id ?: state.startStation.id
        viewModelScope.launch {
            try {
                journeyRepository.updateActiveOpenEndedRoute(
                    journeyId = journeyId,
                    endStationId = endId,
                    path = path,
                    elapsedSec = elapsedSeconds,
                )
            } catch (_: Exception) {
                // 检查点写入失败不影响计时
            }
        }
    }

    /**
     * 以节流的频率把剩余时间写入数据库检查点（约每 10 秒一次），
     * 避免每秒一次的数据库写入。
     */
    private fun checkpointRemaining(remainingSeconds: Int) {
        val journeyId = _uiState.value.journeyId ?: return
        if (lastCheckpointRemaining >= 0 && (lastCheckpointRemaining - remainingSeconds) < 10) return
        lastCheckpointRemaining = remainingSeconds
        viewModelScope.launch {
            try {
                journeyRepository.updateRemaining(journeyId, remainingSeconds)
            } catch (_: Exception) {
                // 检查点写入失败不影响计时
            }
        }
    }

    /**
     * 结束旅程：完成走 CompleteJourneyUseCase（更新 ACTIVE 记录），
     * 取消走 CancelJourneyUseCase；仅在无法找到 ACTIVE 记录时
     * 退化为插入一条终态记录，保证历史不丢。
     */
    private fun finishJourney(status: com.hsr.railfocus.domain.model.JourneyStatus) {
        if (hasFinished) return
        hasFinished = true
        val state = _uiState.value
        val path = state.path ?: return
        val actualDurationMin = if (state.isJustGo) {
            (state.elapsedSeconds / 60).coerceAtLeast(0)
        } else {
            ((state.totalSeconds - state.remainingSeconds) / 60).coerceAtLeast(0)
        }
        val delayMinutes = timerService.delayMinutes

        viewModelScope.launch {
            try {
                val tierToRecord = preferencesRepository.frequentFlyerState.first().tier.name
                val journeyId = state.journeyId
                if (journeyId != null) {
                    when (status) {
                        com.hsr.railfocus.domain.model.JourneyStatus.COMPLETED -> {
                            val completed = completeJourneyUseCase(journeyId, actualDurationMin.coerceAtLeast(1), delayMinutes, tierToRecord)
                            if (completed != null) {
                                preferencesRepository.recordFocusMinutes(actualDurationMin.coerceAtLeast(1))
                            }
                        }
                        else ->
                            cancelJourneyUseCase(journeyId, actualDurationMin, delayMinutes)
                    }
                } else {
                    val record = startJourneyUseCase(
                        startStation = state.startStation,
                        endStation = state.endStation,
                        path = path,
                        plannedDurationMin = state.totalSeconds / 60,
                        actualDurationMin = actualDurationMin,
                        status = status,
                        focusType = state.focusType?.displayName,
                        seatNumber = state.seatNumber,
                        carriageNumber = state.carriageNumber,
                        completedAt = System.currentTimeMillis(),
                        delayMinutes = delayMinutes,
                        earnedTier = tierToRecord,
                    )
                    _uiState.update { it.copy(journeyId = record.id) }
                    if (status == com.hsr.railfocus.domain.model.JourneyStatus.COMPLETED) {
                        preferencesRepository.recordFocusMinutes(actualDurationMin.coerceAtLeast(1))
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message) }
            }
        }
    }

    private fun saveLastLocation() {
        val endStation = _uiState.value.endStation
        viewModelScope.launch {
            preferencesRepository.saveLastLocation(
                com.hsr.railfocus.data.preferences.SavedLocation(
                    latitude = endStation.lat,
                    longitude = endStation.lng,
                    stationId = endStation.id,
                    stationName = endStation.name,
                    city = endStation.city
                )
            )
        }
    }

    /**
     * 取消"已到达"完成通知；仅在应用已展示完成卡片时调用，
     * 锁屏/后台场景保留通知供用户点击回到应用
     */
    fun dismissCompletionNotification() {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as android.app.NotificationManager
            manager.cancel(FocusTimerService.NOTIFICATION_ID_COMPLETED)
        } catch (_: Exception) {}
    }

    /** 手机和手表下车共用车票揭晓界面，已由手表请求保存的旅程无需再次结算。 */
    private fun showJustGoTicket(result: JourneyTimerService.OpenEndedCompletionResult) {
        val startedAt = _uiState.value.sessionStartTimeMillis

        _uiState.update {
            it.copy(
                endStation = result.endStation,
                path = result.completedPath,
                routeSegments = result.completedSegments,
                elapsedSeconds = result.elapsedSeconds,
                totalSeconds = result.elapsedSeconds,
                remainingSeconds = 0,
                overallProgress = 1f,
                legProgress = 1f,
                isDwelling = false,
                isPaused = false,
                isCompleted = true,
                delayMinutes = result.delayMinutes,
            )
        }

        passengerSyncCoordinator.stopSession { companions ->
            _uiState.update {
                if (it.isCompleted && it.sessionStartTimeMillis == startedAt) {
                    it.copy(companions = companions)
                } else it
            }
        }

        dismissCompletionNotification()
    }

    fun completeJustGo() {
        val state = _uiState.value
        if (!state.isJustGo || hasFinished) return
        val result = timerService.completeOpenEnded() ?: return
        hasFinished = true
        showJustGoTicket(result)
        val completedAt = System.currentTimeMillis()
        val actualDurationMin = (result.elapsedSeconds / 60).coerceAtLeast(1)
        viewModelScope.launch {
            try {
                val tierToRecord = preferencesRepository.frequentFlyerState.first().tier.name
                val journeyId = state.journeyId
                if (journeyId != null) {
                    val completed = completeJourneyUseCase.completeJustGo(
                        journeyId = journeyId,
                        endStation = result.endStation,
                        completedPath = result.completedPath,
                        actualDurationMin = actualDurationMin,
                        completedAt = completedAt,
                        delayMinutes = result.delayMinutes,
                        earnedTier = tierToRecord,
                    )
                    if (completed != null) {
                        preferencesRepository.recordFocusMinutes(actualDurationMin)
                    }
                } else {
                    val record = startJourneyUseCase(
                        startStation = state.startStation,
                        endStation = result.endStation,
                        path = result.completedPath,
                        plannedDurationMin = actualDurationMin,
                        actualDurationMin = actualDurationMin,
                        status = com.hsr.railfocus.domain.model.JourneyStatus.COMPLETED,
                        focusType = state.focusType?.displayName,
                        seatNumber = state.seatNumber,
                        carriageNumber = state.carriageNumber,
                        completedAt = completedAt,
                        delayMinutes = result.delayMinutes,
                        earnedTier = tierToRecord,
                    )
                    _uiState.update { it.copy(journeyId = record.id) }
                    preferencesRepository.recordFocusMinutes(actualDurationMin)
                }
                destinationCalculator.clearCache()
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message) }
            }
        }

        saveLastLocation()
        context.stopService(Intent(context, FocusTimerService::class.java))
    }

    fun pause() {
        timerService.pause()
        passengerSyncCoordinator.updateProgress(
            currentStationName = _uiState.value.currentStation?.name,
            nextStationName = _uiState.value.nextStation?.name,
            isPaused = true,
        )
    }

    fun resume() {
        timerService.resume(viewModelScope)
        passengerSyncCoordinator.updateProgress(
            currentStationName = _uiState.value.currentStation?.name,
            nextStationName = _uiState.value.nextStation?.name,
            isPaused = false,
        )
    }

   fun stop() {
       if (_uiState.value.isStopped) return
        passengerSyncCoordinator.stopSession()
        val currentDelay = timerService.delayMinutes
       timerService.stop()
        _uiState.update { it.copy(isStopped = true, delayMinutes = currentDelay, legDistanceKm = 0f) }
       finishJourney(com.hsr.railfocus.domain.model.JourneyStatus.CANCELLED)

        // Stop the foreground service to dismiss notification
        context.stopService(Intent(context, FocusTimerService::class.java))
    }

    /** 所有附件落盘且手账写入成功后，界面才合本。失败时保留临时录音供重试。 */
    fun saveJournal(
        content: String,
        images: List<android.net.Uri>,
        audioPath: String?,
        audioDurationSec: Int,
    ) {
        val state = _uiState.value
        if (state.isSavingJournal) return
        _uiState.update { it.copy(isSavingJournal = true) }
        viewModelScope.launch {
            val created = mutableListOf<java.io.File>()
            try {
                val journeyId = checkNotNull(state.journeyId)
                val (photos, audio) = withContext(Dispatchers.IO) {
                    val photos = images.map { uri ->
                        val path = checkNotNull(JournalImageManager.saveImageFromUri(context, journeyId, uri))
                        if (path != uri.path) created += java.io.File(path)
                        path
                    }
                    val audio = audioPath?.let { path ->
                        val source = java.io.File(path)
                        check(source.isFile && source.length() > 0)
                        if (source.parentFile == context.cacheDir) {
                            val target = java.io.File(context.filesDir, "journals/$journeyId/audio_${source.name}")
                            target.parentFile?.mkdirs()
                            created += target
                            source.copyTo(target).absolutePath
                        } else path
                    }
                    photos to audio
                }
                val saved = journalRepository.saveJournal(
                    journeyId = journeyId,
                    stationId = state.endStation.id,
                    stationName = state.endStation.name,
                    content = content,
                    imagePaths = photos,
                    audioPath = audio,
                    audioDurationSec = audioDurationSec,
                )
                _uiState.update { it.copy(journal = saved, isSavingJournal = false) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                withContext(Dispatchers.IO) { created.forEach { it.delete() } }
                val error = context.getString(com.hsr.railfocus.R.string.journal_save_failed)
                _uiState.update { it.copy(isSavingJournal = false, error = error) }
            }
        }
    }

    fun resetSession() {
        passengerSyncCoordinator.stopSession()
        timerService.stop()
        _uiState.value = FocusSessionUiState()
        hasFinished = false
        lastCheckpointRemaining = -1
        lastCheckpointStationCount = 0
        context.stopService(Intent(context, FocusTimerService::class.java))
    }

    fun dismissError() {
        _uiState.update { it.copy(error = null) }
    }

    /** 仅在到站期间跟随知识修订。退出完成卡或开始新旅程时结束旧订阅。 */
    private fun observeStationFacts() {
        viewModelScope.launch {
            uiState.map { state ->
                if (state.isCompleted) state.sessionStartTimeMillis to state.endStation.city.trim() else null
            }.distinctUntilChanged().collectLatest { arrival ->
                val (startedAt, city) = arrival ?: return@collectLatest
                StationFactsProvider.load(context)
                StationFactsProvider.observeArrivalFact(city).collect { fact ->
                    try {
                        preferencesRepository.unlockCityFact(city, fact.content, fact.factKey)
                    } catch (_: IOException) {
                        // 本地偏好暂时无法写入时，仍展示到站知识。
                    }
                    _uiState.update {
                        if (it.isCompleted && it.sessionStartTimeMillis == startedAt) it.copy(stationFact = fact)
                        else it
                    }
                }
            }
        }
    }
}
